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
 * @param inputCount 每产出 1 个成品要消耗几个原料（默认 1）。铅/钛/钨/铂是 2、铱是 3，
 *                   数值来自 docs/内容清单.md §二·J 的「2 矿 → 1 锭」。
 * @param mode   熔炼 melt / 回炉 refine
 */
public record MaterialFurnaceRecipe(Ingredient input, Ingredient catalyst, ItemStack result, int ticks, int tier,
                                    double experience, int inputCount, String mode)
        implements Recipe<SingleRecipeInput> {

    /** 默认耗时：文档里定的是 200 刻（10 秒）。 */
    public static final int DEFAULT_TICKS = 200;

    /** 熔炼模式（矿石/粗矿 → 锭）。 */
    public static final String MODE_MELT = "melt";
    /** 回炉模式（坯/锭 + 添加剂 → 精料，有概率出炉渣）。 */
    public static final String MODE_REFINE = "refine";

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
                    .forGetter(MaterialFurnaceRecipe::experience),
            // 每产出 1 个要消耗几个原料（默认 1）；铅/钛/钨/铂写 2、铱写 3
            com.mojang.serialization.Codec.INT.optionalFieldOf("input_count", 1)
                    .forGetter(MaterialFurnaceRecipe::inputCount),
            // 模式：不写就是 melt（熔炼）。refine = 回炉（坯/锭 + 添加剂 → 精料，可能出炉渣）
            com.mojang.serialization.Codec.STRING.optionalFieldOf("mode", MODE_MELT)
                    .forGetter(MaterialFurnaceRecipe::mode)
    ).apply(instance, MaterialFurnaceRecipe::new));

    /**
     * 网络同步用的流编码器。
     * <p>
     * 不用 {@code StreamCodec.composite}：它最多只提供到 6 组参数的重载，而这条记录有 8 个字段
     * （input / catalyst / result / ticks / tier / experience / inputCount / mode）。手写一遍更直观，
     * 顺序必须与 CODEC 一致，改字段时两处一起改。
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, MaterialFurnaceRecipe> STREAM_CODEC =
            StreamCodec.of(
                    (buf, recipe) -> {
                        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, recipe.input());
                        Ingredient.CONTENTS_STREAM_CODEC.encode(buf, recipe.catalyst());
                        ItemStack.STREAM_CODEC.encode(buf, recipe.result());
                        buf.writeVarInt(recipe.ticks());
                        buf.writeVarInt(recipe.tier());
                        buf.writeDouble(recipe.experience());
                        buf.writeVarInt(recipe.inputCount());
                        buf.writeUtf(recipe.mode());
                    },
                    buf -> new MaterialFurnaceRecipe(
                            Ingredient.CONTENTS_STREAM_CODEC.decode(buf),
                            Ingredient.CONTENTS_STREAM_CODEC.decode(buf),
                            ItemStack.STREAM_CODEC.decode(buf),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readDouble(),
                            buf.readVarInt(),
                            buf.readUtf()));

    /** 是不是回炉配方。 */
    public boolean isRefine() {
        return MODE_REFINE.equals(this.mode);
    }

    /** 这条配方在当前炉子模式下用不用得上（0=熔炼，1=回炉）。 */
    public boolean modeMatches(int furnaceMode) {
        return this.isRefine() == (furnaceMode == 1);
    }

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
