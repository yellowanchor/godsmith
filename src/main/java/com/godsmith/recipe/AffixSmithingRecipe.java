package com.godsmith.recipe;

import com.godsmith.affix.AffixManager;
import com.godsmith.registry.ModDataComponents;
import com.godsmith.registry.ModRecipes;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.stream.Stream;

/**
 * 锻造台随机词条配方：模板 + 可附词条的装备 + 催化材料 → 一件「待掷骰」的装备副本。
 * <p>
 * 为什么结果里只写标记、不直接掷骰？
 * {@code assemble} 在客户端算预览时也会执行，而客户端没有服务端的随机种子。
 * 所以这里只打一个「待掷骰」标记（结果是确定的，两端一致），
 * 真正的随机抽取放在服务端把物品交到玩家手里的那一刻（见 ModEvents）。
 */
public class AffixSmithingRecipe implements SmithingRecipe {
/** 三个原料：模板、被重铸的装备、催化材料。 */
    private final Ingredient template;
    private final Ingredient base;
    private final Ingredient addition;

/** 由 JSON 反序列化时传进来的三原料。 */
    public AffixSmithingRecipe(Ingredient template, Ingredient base, Ingredient addition) {
        this.template = template;
        this.base = base;
        this.addition = addition;
    }

    @Override
/** 只比对三个原料，不做任何「会随物品状态变化」的判断（原版取物时会二次调用它）。 */
    public boolean matches(SmithingRecipeInput input, Level level) {
        // 注意：这里只判断材料，不判断「装备还能不能吃词条」。
        // 原版锻造台取物时会再次调用 matches 做校验，条件越多越容易出现
        // 「显示有结果但点不动、只能 shift 点」的诡异情况，所以把限制挪到 assemble 里。
        return this.template.test(input.template())
                && this.base.test(input.base())
                && this.addition.test(input.addition());
    }

    @Override
/** 生成「待掷骰」副本：先备份旧词条再清空，真正掷骰留到服务端结算。 */
    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider registries) {
        ItemStack result = input.base().copyWithCount(1);
        // 重铸：先把旧词条备份起来并清空，真正掷骰交给服务端（见 AffixManager#resolvePending）。
        // 失败会把备份原样还回去，所以这里清空是安全的。
        result.set(ModDataComponents.AFFIX_BACKUP.get(), AffixManager.getAffixes(input.base()));
        AffixManager.setAffixes(result, List.of());
        result.set(ModDataComponents.AFFIX_SCANNED.get(), true);
        result.set(ModDataComponents.PENDING_AFFIX_ROLL.get(), 1);
        return result;
    }

    @Override
/** 界面预览用的占位结果：拿到手之前是空的。 */
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isTemplateIngredient(ItemStack stack) {
        return this.template.test(stack);
    }

    @Override
    public boolean isBaseIngredient(ItemStack stack) {
        return this.base.test(stack);
    }

    @Override
    public boolean isAdditionIngredient(ItemStack stack) {
        return this.addition.test(stack);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.AFFIX_SMITHING.get();
    }

    @Override
    public boolean isIncomplete() {
        return Stream.of(this.template, this.base, this.addition).anyMatch(Ingredient::hasNoItems);
    }

    /** 配方序列化器：JSON 里写 template / base / addition 三个原料。 */
    public static class Serializer implements RecipeSerializer<AffixSmithingRecipe> {
        private static final MapCodec<AffixSmithingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC.fieldOf("template").forGetter(recipe -> recipe.template),
                Ingredient.CODEC.fieldOf("base").forGetter(recipe -> recipe.base),
                Ingredient.CODEC.fieldOf("addition").forGetter(recipe -> recipe.addition)
        ).apply(instance, AffixSmithingRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, AffixSmithingRecipe> STREAM_CODEC =
                StreamCodec.of(Serializer::toNetwork, Serializer::fromNetwork);

        @Override
        public MapCodec<AffixSmithingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AffixSmithingRecipe> streamCodec() {
            return STREAM_CODEC;
        }

        private static AffixSmithingRecipe fromNetwork(RegistryFriendlyByteBuf buffer) {
            Ingredient template = Ingredient.CONTENTS_STREAM_CODEC.decode(buffer);
            Ingredient base = Ingredient.CONTENTS_STREAM_CODEC.decode(buffer);
            Ingredient addition = Ingredient.CONTENTS_STREAM_CODEC.decode(buffer);
            return new AffixSmithingRecipe(template, base, addition);
        }

        private static void toNetwork(RegistryFriendlyByteBuf buffer, AffixSmithingRecipe recipe) {
            Ingredient.CONTENTS_STREAM_CODEC.encode(buffer, recipe.template);
            Ingredient.CONTENTS_STREAM_CODEC.encode(buffer, recipe.base);
            Ingredient.CONTENTS_STREAM_CODEC.encode(buffer, recipe.addition);
        }
    }
}
