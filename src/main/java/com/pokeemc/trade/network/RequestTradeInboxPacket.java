package com.pokeemc.trade.network;

import com.pokeemc.PokeEMC;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S：请求本人未领取收件箱列表。 */
public record RequestTradeInboxPacket(UUID requestId) implements CustomPacketPayload {

    public static final Type<RequestTradeInboxPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PokeEMC.MODID, "trade_inbox_req"));

    public static final StreamCodec<ByteBuf, RequestTradeInboxPacket> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> TradePayloadCodecs.UUID_CODEC.encode(buf, p.requestId()),
            buf -> new RequestTradeInboxPacket(TradePayloadCodecs.UUID_CODEC.decode(buf)));

    @Override
    public Type<RequestTradeInboxPacket> type() {
        return TYPE;
    }

    public static void handle(RequestTradeInboxPacket packet, IPayloadContext context) {
        TradeNetworkHandlers.onInbox(packet, context);
    }
}
