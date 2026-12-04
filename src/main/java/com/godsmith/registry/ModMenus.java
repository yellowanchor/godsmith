package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.menu.EnhancementMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 菜单（GUI 容器）注册表。 */
public final class ModMenus {
    private ModMenus() {
    }

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Godsmith.MODID);

    public static final Supplier<MenuType<EnhancementMenu>> ENHANCEMENT_TABLE =
            MENUS.register("enhancement_table",
                    () -> IMenuTypeExtension.create((windowId, inventory, data) ->
                            new EnhancementMenu(windowId, inventory)));
}
