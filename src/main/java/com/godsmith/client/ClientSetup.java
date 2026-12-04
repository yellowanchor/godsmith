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

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.ENHANCEMENT_TABLE.get(), EnhancementTableScreen::new);
    }
}
