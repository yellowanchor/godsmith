package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.menu.MaterialFurnaceMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 菜单类型注册表（打开 GUI 时客户端要靠它找到对应的 Screen）。 */
public final class ModMenus {
    private ModMenus() {
    }

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Godsmith.MODID);

    /**
     * 材料熔炉界面。
     * <p>
     * {@link IMenuTypeExtension#create} 提供的是「带额外数据」的工厂：客户端打开时只拿到方块坐标，
     * 服务端则直接拿着方块实体构造，两边槽位与数据槽必须一一对应。
     */
    public static final Supplier<MenuType<MaterialFurnaceMenu>> MATERIAL_FURNACE =
            MENUS.register("material_furnace", () -> IMenuTypeExtension.create(MaterialFurnaceMenu::new));
}
