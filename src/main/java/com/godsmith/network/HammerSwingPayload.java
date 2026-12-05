package com.godsmith.network;

import com.godsmith.Godsmith;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 「锻造锤挥了一下」的客户端通知。
 * <p>
 * 服务端敲台子成功后发一条，客户端据此播放 1 秒的抬锤/落锤/移锤动画。
 * 只带实体 id：动画时长与曲线都由客户端固定表决定，不需要同步更多数据。
 */
public record HammerSwingPayload(int entityId) implements CustomPacketPayload {

    /** 载荷类型标识，注册时要用它。 */
    public static final CustomPacketPayload.Type<HammerSwingPayload> TYPE =
            new CustomPacketPayload.Type<>(Godsmith.id("hammer_swing"));

    /** 网络编解码：一个 varint 就够了。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, HammerSwingPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, HammerSwingPayload::entityId,
                    HammerSwingPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
