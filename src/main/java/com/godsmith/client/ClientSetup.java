package com.godsmith.client;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModBlockEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 客户端专用注册：方块实体渲染器。 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    /*
     * 【类说明】客户端注册入口。
     * 强化台已经改成纯交互（没有 GUI），所以这里不再注册界面，
     * 只把「方块实体 → 渲染器」接上，让放进去的装备、强化石和护符能悬浮显示出来。
     * 注意 value = Dist.CLIENT：这个类在专用服务端根本不会被加载。
     */

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.ENHANCEMENT_TABLE.get(), EnhancementTableRenderer::new);
        Godsmith.LOGGER.info("[client] 强化台渲染器已注册");
    }
}
