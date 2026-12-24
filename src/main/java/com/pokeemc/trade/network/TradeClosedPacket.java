package com.pokeemc.trade.network;

import com.pokeemc.PokeEMC;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * S2C：交易已结束。客户端清空本地快照，并提示玩家检查收件箱。
 */
public record TradeClosedPacket(UUID tradeId, byte reason) implements CustomPacketPayload {

    public static final byte REASON_ENDED = 0;
    public static final byte REASON_CANCELLED = 1;
    public static final byte REASON_COMPLETED = 2;

    public static final Type<TradeClosedPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PokeEMC.MODID, "trade_closed"));

    public static final StreamCodec<ByteBuf, TradeClosedPacket> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                TradePayloadCodecs.UUID_CODEC.encode(buf, p.tradeId());
                buf.writeByte(p.reason());
            },
            buf -> new TradeClosedPacket(TradePayloadCodecs.UUID_CODEC.decode(buf), buf.readByte()));

    public TradeClosedPacket(UUID tradeId) {
        this(tradeId, REASON_ENDED);
    }

    @Override
    public Type<TradeClosedPacket> type() {
        return TYPE;
    }
}
