package com.godsmith.recipe;

import com.godsmith.registry.ModRecipeTypes;
import com.godsmith.registry.ModRecipes;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * 模块：配方 —— 材料熔炉的熔炼配方（矿石/粗矿 → 锭）。
 * <p>
 * 为什么自己写一个配方类型，而不是直接用 {@code minecraft:smelting}：
 * <ul>
 *   <li>原版熔炼配方是给「原版熔炉方块」用的，机器必须是 {@code AbstractFurnaceBlockEntity} 才认；</li>
 *   <li>我们的多方块熔炉是自建方块实体，需要「炉级（tier）」与「耗时」这两个原版没有的字段；</li>
 *   <li>写成数据包后，加一条配方 = 加一个 JSON，不用改 Java。</li>
 * </ul>
 *
 * <p>JSON 长这样（放在 {@code data/godsmith/recipe/material_furnace/} 下，子目录会被递归扫描）：
 * <pre>{@code
 * {
 *   "type": "godsmith:material_furnace",
 *   "input":  { "item": "minecraft:raw_iron" },
 *   "result": { "id": "minecraft:iron_ingot", "count": 1 },
 *   "ticks":  200,
 *   "tier":   1,
 *   "experience": 0.1
 * }
 * }</pre>
 *
 * @param input  投入的原料（支持标签，例如 {@code #c:raw_materials/iron}）
 * @param result 产出物品（带数量）
 * @param ticks  熔炼耗时（刻）；1 秒 = 20 刻
 * @param tier   需要的最低炉级（1~4）
 * @param experience 每熔炼 1 个原料给的经验；像原版熔炉一样先存在炉里，取产物时才发给玩家。
 *                   （原版铁矿 = 0.7，这里默认 0.1，可以通过配方 JSON 单独调，属于数值改动不进 Java）
 */
public record MaterialFurnaceRecipe(Ingredient input, Ingredient catalyst, ItemStack result, int ticks, int tier,
                                    double experience)
        implements Recipe<SingleRecipeInput> {

    /** 默认耗时：文档里定的是 200 刻（10 秒）。 */
    public static final int DEFAULT_TICKS = 200;

    /** 默认每个原料给的经验：0.1（比原版铁矿 0.7 保守，因为我们是脚本化量产）。 */
    public static final double DEFAULT_EXPERIENCE = 0.1D;

    /**
     * 存档/数据包用的编码器。
     * {@code optionalFieldOf} 让 ticks / tier 可以不写，缺省 200 刻、1 级炉。
     */
    public static final MapCodec<MaterialFurnaceRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Ingredient.CODEC.fieldOf("input").forGetter(MaterialFurnaceRecipe::input),
            // 催化剂可选：不写就是「单料熔炼」（粗矿 → 锭），写了就要第二格放对应物品
            Ingredient.CODEC.optionalFieldOf("catalyst", Ingredient.EMPTY).forGetter(MaterialFurnaceRecipe::catalyst),
            ItemStack.CODEC.fieldOf("result").forGetter(MaterialFurnaceRecipe::result),
            com.mojang.serialization.Codec.INT.optionalFieldOf("ticks", DEFAULT_TICKS)
                    .forGetter(MaterialFurnaceRecipe::ticks),
            com.mojang.serialization.Codec.INT.optionalFieldOf("tier", 1).forGetter(MaterialFurnaceRecipe::tier),
            com.mojang.serialization.Codec.DOUBLE.optionalFieldOf("experience", DEFAULT_EXPERIENCE)
                    .forGetter(MaterialFurnaceRecipe::experience)
    ).apply(instance, MaterialFurnaceRecipe::new));

    /** 网络同步用的流编码器：客户端要能拿到配方做预览/查表。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, MaterialFurnaceRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, MaterialFurnaceRecipe::input,
                    Ingredient.CONTENTS_STREAM_CODEC, MaterialFurnaceRecipe::catalyst,
                    ItemStack.STREAM_CODEC, MaterialFurnaceRecipe::result,
                    ByteBufCodecs.VAR_INT, MaterialFurnaceRecipe::ticks,
                    ByteBufCodecs.VAR_INT, MaterialFurnaceRecipe::tier,
                    ByteBufCodecs.DOUBLE, MaterialFurnaceRecipe::experience,
                    MaterialFurnaceRecipe::new);

    /** 这条配方要不要催化剂（JSON 里写了 catalyst 就要）。 */
    public boolean needsCatalyst() {
        return !this.catalyst.isEmpty();
    }

    /** 催化剂格子里放的东西对不对。 */
    public boolean testCatalyst(ItemStack stack) {
        return !this.needsCatalyst() || this.catalyst.test(stack);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        // 只比较物品本身；「机器有没有成型、炉级够不够」由方块实体判断，塞进配方会导致
        // 客户端预览与服务端判定不一致（老坑：配方里放会变化的条件，取物时二次校验会失败）。
        return this.input.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return this.result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return this.result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.MATERIAL_FURNACE.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipeTypes.MATERIAL_FURNACE.get();
    }
}
