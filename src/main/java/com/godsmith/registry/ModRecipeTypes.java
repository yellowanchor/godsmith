package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.recipe.MaterialFurnaceRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * 模块：注册 —— 自定义配方类型。
 * <p>
 * {@link RecipeType} 只是「这一类配方叫什么」的标识，真正的数据在
 * {@code data/godsmith/recipe/<子目录>/*.json} 里，由游戏启动时扫描加载。
 */
public final class ModRecipeTypes {
    private ModRecipeTypes() {
    }

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Godsmith.MODID);

    /** 材料熔炉：矿石/粗矿 → 锭。 */
    public static final Supplier<RecipeType<MaterialFurnaceRecipe>> MATERIAL_FURNACE =
            RECIPE_TYPES.register("material_furnace", () -> RecipeType.simple(Godsmith.id("material_furnace")));
}
