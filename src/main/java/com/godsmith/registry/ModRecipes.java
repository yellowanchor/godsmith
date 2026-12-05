package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.recipe.AffixSmithingRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 自定义配方序列化器注册表。 */
public final class ModRecipes {
    private ModRecipes() {
    }

    /*
     * 【类说明】配方序列化器注册表。
     * 只有自定义配方类型才需要注册；配方数据本身仍然写在 data/<ns>/recipe/*.json 里。
     */

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Godsmith.MODID);

    /**
     * 锻造台随机词条配方。
     * <p>
     * 类型仍然是原版 {@link net.minecraft.world.item.crafting.RecipeType#SMITHING}，
     * 所以它会出现在原版锻造台里，不需要另外造一台机器。
     */
    public static final Supplier<RecipeSerializer<AffixSmithingRecipe>> AFFIX_SMITHING =
            SERIALIZERS.register("affix_smithing", AffixSmithingRecipe.Serializer::new);
}
