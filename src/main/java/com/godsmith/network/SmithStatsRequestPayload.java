package com.godsmith.network;

import com.godsmith.Godsmith;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端 → 服务端：我要看自己的锻造师面板。
 * <p>
 * 空载荷（没有字段），服务端收到后回一条 {@link SmithStatsPayload}。
 * 之所以不常驻同步：次数/经验只在打开面板时需要，常驻 sync 会白白占带宽。
 */
public record SmithStatsRequestPayload() implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SmithStatsRequestPayload> TYPE =
            new CustomPacketPayload.Type<>(Godsmith.id("smith_stats_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SmithStatsRequestPayload> STREAM_CODEC =
            StreamCodec.unit(new SmithStatsRequestPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
