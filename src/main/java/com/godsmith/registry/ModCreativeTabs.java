package com.godsmith.registry;

import com.godsmith.Godsmith;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 创造模式物品栏分页。 */
public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    /*
     * 【类说明】创造模式物品栏分页。
     * displayItems 里一个个 accept 的物品才会出现在「神匠」页签里；
     * 新加物品时记得也在这里加一行，否则创造模式找不到（合成表仍然可用）。
     */

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Godsmith.MODID);

    public static final Supplier<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.godsmith"))
            .icon(() -> new ItemStack(ModItems.FORGING_HAMMER.get()))
            .displayItems((params, output) -> {
                output.accept(ModItems.STONE_INFERIOR.get());
                output.accept(ModItems.STONE_COMMON.get());
                output.accept(ModItems.STONE_SUPERIOR.get());
                output.accept(ModItems.STONE_EXQUISITE.get());
                output.accept(ModItems.STONE_ULTIMATE.get());
                output.accept(ModItems.AFFIX_TEMPLATE.get());
                output.accept(ModItems.FORGING_HAMMER.get());
                output.accept(ModBlocks.ENHANCEMENT_TABLE_ITEM.get());
            })
            .build());
}
