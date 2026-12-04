package com.godsmith.affix;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.ArrayList;
import java.util.List;

/**
 * 强化等级与词条的读写、属性重算、随机掷骰。
 * <p>
 * 核心思路：物品的 ATTRIBUTE_MODIFIERS 每次都由「原始值 + 强化 + 词条」重新构建，
 * 原始值第一次修改前存进 BASE_ATTRIBUTES 组件，这样反复强化不会叠加出错。
 */
public final class AffixManager {
    private AffixManager() {
    }

    public static final ResourceKey<Registry<Affix>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(Godsmith.id("affix"));

    /** 每级强化的加成比例，0.08 表示原始属性的 8%。 */
    public static final double REFINEMENT_BONUS_PER_LEVEL = 0.08D;

    /** 强化上限。 */
    public static final int MAX_REFINEMENT = 5;

    /** 一件装备最多能带几条词条。 */
    public static final int MAX_AFFIXES = 3;

    /** 工作台合成时附词条的概率（0.35 = 35%）。 */
    public static final float CRAFT_AFFIX_CHANCE = 0.35F;

    /** 可附词条的物品标签，数据包 data/godsmith/tags/item/affixable.json。 */
    public static final TagKey<Item> AFFIXABLE = ItemTags.create(Godsmith.id("affixable"));

    // ---------------------------------------------------------------- 读写

    public static int getRefinement(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.REFINEMENT.get(), 0);
    }

    public static void setRefinement(ItemStack stack, int level) {
        stack.set(ModDataComponents.REFINEMENT.get(), Math.max(0, level));
    }

    public static List<ResourceLocation> getAffixes(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.AFFIXES.get(), List.of());
    }

    public static void setAffixes(ItemStack stack, List<ResourceLocation> affixes) {
        if (affixes.isEmpty()) {
            stack.remove(ModDataComponents.AFFIXES.get());
        } else {
            stack.set(ModDataComponents.AFFIXES.get(), List.copyOf(affixes));
        }
    }

    public static void addAffix(ItemStack stack, ResourceLocation affix) {
        if (getAffixes(stack).contains(affix)) {
            return;
        }
        List<ResourceLocation> list = new ArrayList<>(getAffixes(stack));
        list.add(affix);
        setAffixes(stack, list);
    }

    public static boolean hasAffix(ItemStack stack, ResourceLocation affix) {
        return getAffixes(stack).contains(affix);
    }

    /** 判断这件装备是护甲还是武器，决定强化加成加到护甲值还是攻击伤害上。 */
    public static boolean isArmor(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem;
    }

    // ---------------------------------------------------------------- 词条

    /** 有耐久、且在 affixable 标签里的东西才配吃词条（剑、镐、护甲……）。 */
    public static boolean isAffixable(ItemStack stack) {
        return stack.is(AFFIXABLE) && stack.isDamageableItem() && !stack.isEmpty();
    }

    /** 还能不能再附词条：没满、没有待掷骰标记、且物品本身合格。 */
    public static boolean canRollAffixes(ItemStack stack) {
        return isAffixable(stack)
                && !stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())
                && getAffixes(stack).size() < MAX_AFFIXES;
    }

    /** 抽 count 条词条写进物品，并立刻重算属性。 */
    public static void rollAffixesInto(ItemStack stack, HolderLookup.Provider registries, RandomSource random, int count) {
        int room = MAX_AFFIXES - getAffixes(stack).size();
        int amount = Math.min(count, room);
        if (amount <= 0) {
            return;
        }
        for (ResourceLocation id : rollAffixes(stack, registries, random, amount)) {
            addAffix(stack, id);
        }
        refreshAttributes(stack, registries);
    }

    /**
     * 服务端结算「待掷骰」标记：真正抽词条并清掉标记。
     *
     * @return 是否真的结算了东西（用来决定要不要刷新容器）
     */
    public static boolean resolvePending(ItemStack stack, net.minecraft.world.level.Level level) {
        if (level.isClientSide || !stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())) {
            return false;
        }
        stack.remove(ModDataComponents.PENDING_AFFIX_ROLL.get());
        if (!isAffixable(stack)) {
            return true;
        }
        rollAffixesInto(stack, level.registryAccess(), level.getRandom(), 1);
        return true;
    }

    /** 往 tooltip 里追加「强化等级 + 词条 + 待掷骰提示」。 */
    public static void appendTooltip(ItemStack stack, HolderLookup.Provider registries, java.util.List<Component> tooltip) {
        int level = getRefinement(stack);
        if (level > 0) {
            tooltip.add(Component.translatable("tooltip.godsmith.refinement", level)
                    .withStyle(ChatFormatting.AQUA));
        }

        java.util.List<ResourceLocation> affixes = getAffixes(stack);
        if (!affixes.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.godsmith.affix_header").withStyle(ChatFormatting.DARK_GRAY));
            HolderLookup.RegistryLookup<Affix> lookup = registries.lookupOrThrow(REGISTRY_KEY);
            for (ResourceLocation id : affixes) {
                Affix affix = lookup.get(ResourceKey.create(REGISTRY_KEY, id))
                        .map(Holder.Reference::value)
                        .orElse(null);
                if (affix == null) {
                    continue;
                }
                tooltip.add(affix.displayName());
                for (AffixModifier modifier : affix.modifiers()) {
                    tooltip.add(Component.translatable("tooltip.godsmith.affix_line",
                                    formatAmount(modifier.amount()),
                                    Component.translatable(modifier.attributeKey()))
                            .withStyle(ChatFormatting.GRAY));
                }
            }
        }

        if (stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())) {
            tooltip.add(Component.translatable("tooltip.godsmith.pending").withStyle(ChatFormatting.GOLD));
        }
    }

    /**
     * 把数值格式化成适合 tooltip 的写法。
     * <p>
     * 小数值（移速、攻速这类）必须保留两位小数，否则 0.04 会显示成 +0.0，看着像没生效。
     */
    private static String formatAmount(double amount) {
        if (Math.abs(amount) >= 1.0D) {
            return String.format("%+.1f", amount);
        }
        return String.format("%+.2f", amount);
    }

    // ---------------------------------------------------------------- 掷骰

    /**
     * 从数据包里的词条池中按权重随机抽取，且不重复。
     * <p>
     * 会先按 {@link AffixTarget} 过滤：护甲类物品抽不到「只给武器」的词条，反之亦然。
     *
     * @param stack 词条要落上去的物品（用来判断护甲/武器）
     * @param count 想抽几个，词条池不够时返回全部
     */
    public static List<ResourceLocation> rollAffixes(ItemStack stack, HolderLookup.Provider registries,
                                                     RandomSource random, int count) {
        List<Holder.Reference<Affix>> pool = new ArrayList<>();
        for (Holder.Reference<Affix> holder : registries.lookupOrThrow(REGISTRY_KEY).listElements().toList()) {
            if (holder.value().target().matches(stack)) {
                pool.add(holder);
            }
        }
        List<ResourceLocation> result = new ArrayList<>();
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            int total = pool.stream().mapToInt(holder -> holder.value().rarity().weight()).sum();
            if (total <= 0) {
                break;
            }
            int roll = random.nextInt(total);
            int cursor = 0;
            for (int j = 0; j < pool.size(); j++) {
                cursor += pool.get(j).value().rarity().weight();
                if (roll < cursor) {
                    result.add(pool.get(j).key().location());
                    pool.remove(j);
                    break;
                }
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- 属性

    /**
     * 重新计算物品的属性修饰符：原始值 + 强化加成 + 全部词条。
     */
    public static void refreshAttributes(ItemStack stack, HolderLookup.Provider registries) {
        ItemAttributeModifiers base = stack.get(ModDataComponents.BASE_ATTRIBUTES.get());
        if (base == null) {
            base = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            stack.set(ModDataComponents.BASE_ATTRIBUTES.get(), base);
        }

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry entry : base.modifiers()) {
            builder.add(entry.attribute(), entry.modifier(), entry.slot());
        }

        // 强化：按原始值乘算，所以用 ADD_MULTIPLIED_BASE 就不需要知道原始数值是多少
        int level = getRefinement(stack);
        if (level > 0) {
            Holder<Attribute> attribute = isArmor(stack) ? Attributes.ARMOR : Attributes.ATTACK_DAMAGE;
            AttributeModifier modifier = new AttributeModifier(
                    Godsmith.id("refinement"),
                    REFINEMENT_BONUS_PER_LEVEL * level,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            builder.add(attribute, modifier, EquipmentSlotGroup.ANY);
        }

        // 词条
        List<ResourceLocation> affixes = getAffixes(stack);
        for (int i = 0; i < affixes.size(); i++) {
            ResourceLocation id = affixes.get(i);
            ResourceKey<Affix> key = ResourceKey.create(REGISTRY_KEY, id);
            Affix affix = registries.lookupOrThrow(REGISTRY_KEY).get(key).map(Holder.Reference::value).orElse(null);
            if (affix == null) {
                continue;
            }
            for (int j = 0; j < affix.modifiers().size(); j++) {
                AffixModifier modifier = affix.modifiers().get(j);
                AttributeModifier attributeModifier = new AttributeModifier(
                        Godsmith.id("affix_" + i + "_" + j),
                        modifier.amount(),
                        AttributeModifier.Operation.ADD_VALUE);
                builder.add(modifier.attribute(), attributeModifier, EquipmentSlotGroup.ANY);
            }
        }

        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
    }
}
