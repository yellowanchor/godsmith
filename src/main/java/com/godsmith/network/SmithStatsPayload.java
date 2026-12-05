package com.godsmith.network;

import com.godsmith.Godsmith;
import com.godsmith.smith.SmithStats;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 服务端 → 客户端：把玩家的锻造数据整包同步过去。
 * <p>
 * 为什么用 {@code int[]} 而不是 7 个独立字段：
 * {@code StreamCodec.composite} 只支持到 8 个参数，而且每加一个统计项都要改三处代码；
 * 用一个长度固定的数组，字段顺序由 {@link SmithStats#pack()} 统一维护，
 * 以后加字段只改那一处 + 客户端的下标常量。
 */
public record SmithStatsPayload(int[] values) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SmithStatsPayload> TYPE =
            new CustomPacketPayload.Type<>(Godsmith.id("smith_stats"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SmithStatsPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()),
                    payload -> java.util.Arrays.stream(payload.values()).boxed().toList(),
                    list -> new SmithStatsPayload(list.stream().mapToInt(Integer::intValue).toArray()));

    @Override
    public CustomPacketPayload.Type<SmithStatsPayload> type() {
        return TYPE;
    }

    /** 方便服务端直接发一个 stats 对象。 */
    public static SmithStatsPayload of(SmithStats stats) {
        return new SmithStatsPayload(stats.pack());
    }
}
