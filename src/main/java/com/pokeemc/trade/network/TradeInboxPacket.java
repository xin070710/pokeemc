package com.pokeemc.trade.network;

import com.pokeemc.PokeEMC;
import com.pokeemc.trade.service.InboxLine;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** S2C：本人未领取收件箱列表。 */
public record TradeInboxPacket(UUID requestId, List<InboxLine> lines) implements CustomPacketPayload {

    public static final int MAX_LINES = 64;

    public static final Type<TradeInboxPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PokeEMC.MODID, "trade_inbox"));

    public static final StreamCodec<ByteBuf, TradeInboxPacket> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                TradePayloadCodecs.UUID_CODEC.encode(buf, p.requestId());
                int n = Math.min(p.lines().size(), MAX_LINES);
                buf.writeByte(n);
                for (int i = 0; i < n; i++) {
                    InboxLine line = p.lines().get(i);
                    TradePayloadCodecs.UUID_CODEC.encode(buf, line.entryId());
                    TradePayloadCodecs.SHORT_STRING.encode(buf, line.kind());
                    TradePayloadCodecs.SHORT_STRING.encode(buf, line.label());
                    TradePayloadCodecs.SHORT_STRING.encode(buf, line.state());
                }
            },
            buf -> {
                UUID requestId = TradePayloadCodecs.UUID_CODEC.decode(buf);
                int n = buf.readUnsignedByte();
                if (n > MAX_LINES) {
                    throw new io.netty.handler.codec.CorruptedFrameException("inbox too large");
                }
                List<InboxLine> lines = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    lines.add(new InboxLine(
                            TradePayloadCodecs.UUID_CODEC.decode(buf),
                            TradePayloadCodecs.SHORT_STRING.decode(buf),
                            TradePayloadCodecs.SHORT_STRING.decode(buf),
                            TradePayloadCodecs.SHORT_STRING.decode(buf)));
                }
                return new TradeInboxPacket(requestId, List.copyOf(lines));
            });

    @Override
    public Type<TradeInboxPacket> type() {
        return TYPE;
    }
}
