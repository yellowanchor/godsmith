package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.recipe.AffixSmithingRecipe;
import com.godsmith.recipe.MaterialFurnaceRecipe;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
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

    /** 材料熔炉：矿石/粗矿 → 锭，带「炉级」与「耗时」两个原版没有的字段。 */
    public static final Supplier<RecipeSerializer<MaterialFurnaceRecipe>> MATERIAL_FURNACE =
            SERIALIZERS.register("material_furnace", () -> new RecipeSerializer<>() {
                @Override
                public MapCodec<MaterialFurnaceRecipe> codec() {
                    return MaterialFurnaceRecipe.CODEC;
                }

                @Override
                public StreamCodec<RegistryFriendlyByteBuf, MaterialFurnaceRecipe> streamCodec() {
                    return MaterialFurnaceRecipe.STREAM_CODEC;
                }
            });
}
