package com.pokeemc.trade.network;

import com.pokeemc.PokeEMC;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * S2C：交易已结束（取消、成交完成或掉线取消）。客户端据此清空本地快照，
 * 避免界面继续显示已经不存在的报价。
 */
public record TradeClosedPacket(UUID tradeId) implements CustomPacketPayload {

    public static final Type<TradeClosedPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PokeEMC.MODID, "trade_closed"));

    public static final StreamCodec<ByteBuf, TradeClosedPacket> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> TradePayloadCodecs.UUID_CODEC.encode(buf, p.tradeId()),
            buf -> new TradeClosedPacket(TradePayloadCodecs.UUID_CODEC.decode(buf)));

    @Override
    public Type<TradeClosedPacket> type() {
        return TYPE;
    }
}
