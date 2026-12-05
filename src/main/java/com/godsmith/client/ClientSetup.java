package com.godsmith.client;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端专用注册：菜单类型 → 界面类。 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    /*
     * 【类说明】客户端注册入口。
     * 注意 value = Dist.CLIENT：这个类在专用服务端根本不会被加载，
     * 所以里面可以直接引用 Screen 这类客户端专属类而不会崩服务端。
     */

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.ENHANCEMENT_TABLE.get(), EnhancementTableScreen::new);
    }
}
