package com.godsmith.network;

import com.godsmith.Godsmith;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 模组的网络通道。
 * <p>
 * 目前只有一条：服务端 → 客户端 的「锤子挥动」通知。
 * 版本号写在 registrar 里，后续加字段时改它可以让旧客户端直接握手失败而不是解析崩溃。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class ModNetwork {

    private ModNetwork() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                HammerSwingPayload.TYPE,
                HammerSwingPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.godsmith.client.HammerSwing.start(payload.entityId())));
    }
}
