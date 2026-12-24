package com.pokeemc.trade.network;

import com.pokeemc.trade.client.TradeClientState;
import com.pokeemc.trade.model.TradeError;
import com.pokeemc.trade.model.TradeId;
import com.pokeemc.trade.service.TradeResult;
import com.pokeemc.trade.service.TradeService;
import com.pokeemc.trade.service.TradeSnapshot;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.Optional;
import java.util.UUID;

/**
 * 同进程双端交易驱动：把 C2S 包先按线格式编解码，再走与 handler 相同的边界检查、
 * requestId 去重和服务调用，最后把快照投影进两个客户端状态。
 * 用于自动化替代真人双客户端；不发送真实网络帧。
 */
public final class TradePacketDriver {

    private final TradeService service;
    private final TradeRequestCache cache = new TradeRequestCache();
    private final TradeClientState clientA;
    private final TradeClientState clientB;
    private final UUID playerA;
    private final UUID playerB;
    private boolean holdClientB;
    private TradeSnapshotPacket heldSnapshotB;
    private TradeClosedPacket heldCloseB;

    public TradePacketDriver(TradeService service, UUID playerA, UUID playerB,
                             TradeClientState clientA, TradeClientState clientB) {
        this.service = service;
        this.playerA = playerA;
        this.playerB = playerB;
        this.clientA = clientA;
        this.clientB = clientB;
    }

    public TradeResult create(UUID actor, UUID target) {
        CreateTradePacket packet = roundTrip(CreateTradePacket.STREAM_CODEC,
                new CreateTradePacket(UUID.randomUUID(), target));
        return mutate(actor, packet.requestId(), TradePacketBoundaries.checkCreate(packet),
                () -> service.invite(actor, packet.targetPlayerId()));
    }

    public TradeResult accept(UUID actor, UUID tradeId, long revision) {
        AcceptTradePacket packet = roundTrip(AcceptTradePacket.STREAM_CODEC,
                new AcceptTradePacket(UUID.randomUUID(), tradeId, revision));
        return mutate(actor, packet.requestId(), TradeError.NONE,
                () -> service.accept(actor, new TradeId(packet.tradeId()), packet.expectedRevision()));
    }

    public TradeResult offerItem(UUID actor, UUID tradeId, long revision, int slot, int count) {
        OfferItemPacket packet = roundTrip(OfferItemPacket.STREAM_CODEC,
                new OfferItemPacket(UUID.randomUUID(), tradeId, revision, slot, count));
        return mutate(actor, packet.requestId(), TradePacketBoundaries.checkOfferItem(packet),
                () -> service.offerItem(actor, new TradeId(packet.tradeId()), packet.expectedRevision(),
                        packet.inventorySlot(), packet.count()));
    }

    public TradeResult offerPkm(UUID actor, UUID tradeId, long revision, long amount) {
        OfferPkmPacket packet = roundTrip(OfferPkmPacket.STREAM_CODEC,
                new OfferPkmPacket(UUID.randomUUID(), tradeId, revision, amount));
        return mutate(actor, packet.requestId(), TradePacketBoundaries.checkOfferPkm(packet),
                () -> service.offerPkm(actor, new TradeId(packet.tradeId()), packet.expectedRevision(),
                        packet.amount()));
    }

    public TradeResult confirm(UUID actor, UUID tradeId, long revision) {
        ConfirmTradePacket packet = roundTrip(ConfirmTradePacket.STREAM_CODEC,
                new ConfirmTradePacket(UUID.randomUUID(), tradeId, revision));
        return mutate(actor, packet.requestId(), TradeError.NONE,
                () -> service.confirm(actor, new TradeId(packet.tradeId()), packet.expectedRevision()));
    }

    public TradeResult setPreference(UUID actor, UUID tradeId, long revision,
                                    com.pokeemc.trade.model.DeliveryPreference preference) {
        SetDeliveryPreferencePacket packet = roundTrip(SetDeliveryPreferencePacket.STREAM_CODEC,
                new SetDeliveryPreferencePacket(UUID.randomUUID(), tradeId, revision, preference));
        return mutate(actor, packet.requestId(), TradePacketBoundaries.checkSetPreference(packet),
                () -> service.setDeliveryPreference(actor, new TradeId(packet.tradeId()),
                        packet.expectedRevision(), packet.preference()));
    }

    public TradeResult cancel(UUID actor, UUID tradeId, long revision) {
        CancelTradePacket packet = roundTrip(CancelTradePacket.STREAM_CODEC,
                new CancelTradePacket(UUID.randomUUID(), tradeId, revision));
        return mutate(actor, packet.requestId(), TradeError.NONE,
                () -> service.cancel(actor, new TradeId(packet.tradeId()), packet.expectedRevision()));
    }

    /** 用同一个 requestId 重放确认包，断言去重不会二次锁定或二次提交。 */
    public TradeResult replayConfirm(UUID actor, UUID requestId, UUID tradeId, long revision) {
        ConfirmTradePacket packet = roundTrip(ConfirmTradePacket.STREAM_CODEC,
                new ConfirmTradePacket(requestId, tradeId, revision));
        return mutate(actor, packet.requestId(), TradeError.NONE,
                () -> service.confirm(actor, new TradeId(packet.tradeId()), packet.expectedRevision()));
    }

    /** 用同一个 requestId 重放取消包，断言去重不会二次归还。 */
    public TradeResult replayCancel(UUID actor, UUID requestId, UUID tradeId, long revision) {
        CancelTradePacket packet = roundTrip(CancelTradePacket.STREAM_CODEC,
                new CancelTradePacket(requestId, tradeId, revision));
        return mutate(actor, packet.requestId(), TradeError.NONE,
                () -> service.cancel(actor, new TradeId(packet.tradeId()), packet.expectedRevision()));
    }

    /** 用同一个 requestId 重放报价包，断言去重不会二次托管。 */
    public TradeResult replayOfferItem(UUID actor, UUID requestId, UUID tradeId, long revision, int slot, int count) {
        OfferItemPacket packet = roundTrip(OfferItemPacket.STREAM_CODEC,
                new OfferItemPacket(requestId, tradeId, revision, slot, count));
        return mutate(actor, packet.requestId(), TradePacketBoundaries.checkOfferItem(packet),
                () -> service.offerItem(actor, new TradeId(packet.tradeId()), packet.expectedRevision(),
                        packet.inventorySlot(), packet.count()));
    }

    public void requestInbox(UUID actor, com.pokeemc.trade.client.TradeClientState client) {
        RequestTradeInboxPacket request = roundTrip(RequestTradeInboxPacket.STREAM_CODEC,
                new RequestTradeInboxPacket(UUID.randomUUID()));
        TradeInboxPacket response = roundTrip(TradeInboxPacket.STREAM_CODEC,
                new TradeInboxPacket(request.requestId(), service.pendingInbox(actor)));
        client.onInbox(response);
    }

    public void syncClients() {
        syncOne(playerA, clientA, "A", "B", false);
        syncOne(playerB, clientB, "B", "A", holdClientB);
    }

    /** 模拟 B 端网络延迟：后续快照先扣住，界面暂时停在旧状态。 */
    public void holdClientB() {
        holdClientB = true;
    }

    /** 把扣住的快照或关闭包按线格式交给 B，模拟延迟包终于到达。 */
    public void releaseClientB() {
        holdClientB = false;
        if (heldSnapshotB != null) {
            clientB.onSnapshot(heldSnapshotB);
            heldSnapshotB = null;
        }
        if (heldCloseB != null) {
            clientB.onClosed(heldCloseB.tradeId(), heldCloseB.reason());
            heldCloseB = null;
        }
    }

    /** 把一份已经编解码的旧快照直接交给客户端，用来模拟乱序到达。 */
    public void deliverSnapshot(TradeClientState client, TradeSnapshotPacket packet) {
        client.onSnapshot(roundTrip(TradeSnapshotPacket.STREAM_CODEC, packet));
    }

    private void syncOne(UUID playerId, TradeClientState client, String selfName, String otherName, boolean hold) {
        Optional<TradeSnapshot> snap = service.snapshot(playerId);
        if (snap.isPresent()) {
            TradeSnapshotPacket projected = roundTrip(TradeSnapshotPacket.STREAM_CODEC,
                    TradeSnapshotProjection.project(snap.get(), selfName, otherName));
            if (hold) {
                heldSnapshotB = projected;
                return;
            }
            client.onSnapshot(projected);
            return;
        }
        client.snapshot().ifPresent(current -> {
            TradeClosedPacket closed = roundTrip(TradeClosedPacket.STREAM_CODEC,
                    new TradeClosedPacket(current.tradeId(), service.closeReason(current.tradeId())));
            if (hold) {
                heldCloseB = closed;
                return;
            }
            client.onClosed(closed.tradeId(), closed.reason());
        });
    }

    private TradeResult mutate(UUID actor, UUID requestId, TradeError boundary,
                               java.util.function.Supplier<TradeResult> call) {
        Optional<TradeRequestCache.CachedResult> cached = cache.get(requestId);
        if (cached.isPresent()) {
            TradeRequestCache.CachedResult hit = cached.get();
            syncClients();
            return hit.success()
                    ? TradeResult.ok(hit.tradeId() == null ? null : new TradeId(hit.tradeId()), hit.revision())
                    : TradeResult.fail(hit.tradeId() == null ? null : new TradeId(hit.tradeId()), hit.error());
        }
        if (boundary != TradeError.NONE) {
            cache.remember(requestId, TradeRequestCache.CachedResult.fail(boundary));
            return TradeResult.fail(boundary);
        }
        TradeResult result = call.get();
        cache.remember(requestId, result.success()
                ? TradeRequestCache.CachedResult.ok(result.tradeId() == null ? null : result.tradeId().value(), result.revision())
                : TradeRequestCache.CachedResult.fail(result.error()));
        syncClients();
        return result;
    }

    private static <T extends CustomPacketPayload> T roundTrip(StreamCodec<ByteBuf, T> codec, T packet) {
        ByteBuf buf = Unpooled.buffer();
        try {
            codec.encode(buf, packet);
            return codec.decode(buf);
        } finally {
            buf.release();
        }
    }
}
