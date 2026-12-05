package com.godsmith.affix;

import com.godsmith.Godsmith;
import com.godsmith.config.GodsmithConfig;
import com.godsmith.registry.ModDataComponents;
import com.godsmith.smith.SmithQuality;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 强化等级与词条的读写、属性重算、随机掷骰。
 * <p>
 * 核心思路：物品的 ATTRIBUTE_MODIFIERS 每次都由「原始值 + 强化 + 词条」重新构建，
 * 原始值第一次修改前存进 BASE_ATTRIBUTES 组件，这样反复强化不会叠加出错。
 */
public final class AffixManager {
/** 纯工具类：全部方法都是 static，不允许实例化。 */
    private AffixManager() {
    }

/**
     * 词条注册表键。
     * <p>
     * 数据包里的 JSON 必须放在 {@code data/<包命名空间>/godsmith/affix/} 下——注意是「双层」命名空间，
     * 只写 {@code data/godsmith/affix/} 会静默不加载（不报错，但词条表是空的）。
     */
    public static final ResourceKey<Registry<Affix>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(Godsmith.id("affix"));

    /** 每级强化的加成比例，0.08 表示原始属性的 8%。 */
    public static final double REFINEMENT_BONUS_PER_LEVEL = 0.08D;

    /** 强化上限。 */
    public static final int MAX_REFINEMENT = 20;

    /** 名字不染色时的返回值。 */
    public static final int COLOR_DEFAULT = -1;

    /** 词条解释文字的深灰色（与 ChatFormatting.DARK_GRAY 同值），要求见 docs/内容清单.md §4.1。 */
    public static final int COLOR_DESCRIPTION = 0x555555;

    /** 一件装备最多能带几条词条。 */
    public static final int MAX_AFFIXES = 3;

    /** 工作台合成时附词条的概率（0.35 = 35%）。 */
    public static final float CRAFT_AFFIX_CHANCE = 0.35F;

    /** 锻造台用模板刷新词条的成功率（0.8 = 80%），失败只消耗材料、不加词条。 */
    public static final float SMITHING_AFFIX_CHANCE = 0.8F;

    /** 可附词条的物品标签，数据包 data/godsmith/tags/item/affixable.json。 */
    public static final TagKey<Item> AFFIXABLE = ItemTags.create(Godsmith.id("affixable"));

    /**
     * 按装备品质决定「该掷几条词条」（docs/内容清单.md §4.2）。
     * <p>
     * 为什么用区间而不是定值：同一档装备也要有运气差别——劣质可能一条都没有，
     * 史诗可能是 2 条也可能是 3 条，玩家才会反复锻造同一件装备。
     *
     * @param quality 装备品质
     * @param random  随机源（服务端）
     * @return 本次应该掷几条
     */
    public static int affixCountFor(SmithQuality quality, RandomSource random) {
        return switch (quality) {
            // 劣质：0~1 条（有概率空手，体现「便宜货」）
            case POOR -> random.nextInt(2);
            // 普通：稳定 1 条
            case COMMON -> 1;
            // 耐用：1~2 条
            case DURABLE -> 1 + random.nextInt(2);
            // 优品、精良：稳定 2 条
            case GOOD, FINE -> 2;
            // 史诗：2~3 条
            case EPIC -> 2 + random.nextInt(2);
            // 传说、匠心之作：满 3 条
            case LEGENDARY, MASTERWORK -> MAX_AFFIXES;
        };
    }

    /**
     * 强化等级对应的名字颜色（RGB）。0 级不染色。
     * <p>
     * 1-4 绿、5-9 蓝、10-15 紫、16-18 橙、18 以上红——和用户给的分档一致。
     */
    public static int nameColor(int level) {
        if (level <= 0) {
            return COLOR_DEFAULT;
        }
        if (level <= 4) {
            return 0x55FF55;
        }
        if (level <= 9) {
            return 0x5555FF;
        }
        if (level <= 15) {
            return 0xFF55FF;
        }
        if (level <= 18) {
            return 0xFFAA00;
        }
        return 0xFF5555;
    }

    // ---------------------------------------------------------------- 读写

/** 读强化等级，没有强化过就是 0。 */
    public static int getRefinement(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.REFINEMENT.get(), 0);
    }

/** 写强化等级；<=0 时直接移除组件，省得背包里一堆「+0」。 */
    public static void setRefinement(ItemStack stack, int level) {
        syncBaseName(stack);
        stack.set(ModDataComponents.REFINEMENT.get(), Math.max(0, level));
        applyRefinedName(stack);
    }

    /**
     * 把「强化等级」写进物品名：{@code 钻石剑 +3}，并按等级染色。
     * <p>
     * 用的是原版 {@code custom_name} 组件，所以背包里、快捷栏、手上 HUD 名、掉落物名牌
     * 显示的都是同一个名字、同一个颜色——不需要每个界面各画一遍。
     * 原名存在 {@code base_name} 组件里，反复改写不会套娃；等级回到 0 就把组件撤掉。
     */
    public static void applyRefinedName(ItemStack stack) {
        int level = getRefinement(stack);
        Component base = stack.get(ModDataComponents.BASE_NAME.get());
        if (base == null) {
            base = Component.literal(stripRefinement(stack.getHoverName().getString()));
            stack.set(ModDataComponents.BASE_NAME.get(), base);
        }
        // 玩家用铁砧改过名（基础名≠物品默认名）时，0 级也要保留自定义名
        boolean renamed = !base.getString().equals(
                Component.translatable(stack.getItem().getDescriptionId(stack)).getString());
        if (level <= 0 && !renamed) {
            stack.remove(DataComponents.CUSTOM_NAME);
            stack.remove(ModDataComponents.BASE_NAME.get());
            return;
        }
        Style style = level > 0
                ? Style.EMPTY.withColor(nameColor(level)).withItalic(false)
                : stack.getRarity().getStyleModifier().apply(Style.EMPTY);
        net.minecraft.network.chat.MutableComponent name = Component.empty().append(base);
        if (level > 0) {
            name = name.append(Component.literal(" +" + level));
        }
        stack.set(DataComponents.CUSTOM_NAME, name.copy().withStyle(style));
    }

    /** 去掉名字末尾的「 +N」。 */
    public static String stripRefinement(String name) {
        return name.replaceAll("\\s*\\+\\d+$", "");
    }

    /**
     * 让基础名跟上玩家当前看到的名字：铁砧改名后 {@code custom_name} 变成新名字，
     * 这里把「去掉 +N 的新名字」写回 base_name，再把 +N 与颜色重新套上，
     * 于是改过名的装备继续强化时不会退回原来的物品名，颜色也保持等级色。
     */
    public static void syncBaseName(ItemStack stack) {
        if (!stack.has(DataComponents.CUSTOM_NAME)) {
            return;
        }
        String stripped = stripRefinement(stack.getHoverName().getString());
        Component base = stack.get(ModDataComponents.BASE_NAME.get());
        if (base != null && base.getString().equals(stripped)) {
            return;
        }
        stack.set(ModDataComponents.BASE_NAME.get(), Component.literal(stripped));
        applyRefinedName(stack);
    }

/** 读词条 ID 列表，没附过词条返回空列表。 */
    public static List<ResourceLocation> getAffixes(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.AFFIXES.get(), List.of());
    }

/** 写词条列表；空列表就移除组件。 */
    public static void setAffixes(ItemStack stack, List<ResourceLocation> affixes) {
        if (affixes.isEmpty()) {
            stack.remove(ModDataComponents.AFFIXES.get());
        } else {
            stack.set(ModDataComponents.AFFIXES.get(), List.copyOf(affixes));
        }
    }

// ---------------------------------------------------------------- 词条等级（特殊词条强化）

    public enum UpgradeResult {
        /** 装备上没有可强化的特殊词条 */
        NO_TARGET,
        /** 已经在最高级 */
        MAXED,
        /** 掷骰成功，等级 +1 */
        SUCCESS,
        /** 掷骰失败：等级不变，但言灵照样消耗 */
        FAILED
    }

    /** 特殊词条的最高等级（config 可改，但组件 codec 只接受 1~3）。 */
    public static final int MAX_SPECIAL_LEVEL = 3;

    /** 这条词条当前等级（没记录过就是 1 级，所以老物品不需要迁移）。 */
    public static int getAffixLevel(ItemStack stack, ResourceLocation affix) {
        Map<ResourceLocation, Integer> levels = stack.get(ModDataComponents.AFFIX_LEVELS.get());
        if (levels == null) {
            return 1;
        }
        return levels.getOrDefault(affix, 1);
    }

    /** 写等级；等级 ≤1 就把记录删掉，避免组件里堆一堆「1 级」的空条目。 */
    public static void setAffixLevel(ItemStack stack, ResourceLocation affix, int level) {
        Map<ResourceLocation, Integer> levels = new HashMap<>(
                stack.getOrDefault(ModDataComponents.AFFIX_LEVELS.get(), Map.of()));
        if (level <= 1) {
            levels.remove(affix);
        } else {
            levels.put(affix, level);
        }
        if (levels.isEmpty()) {
            stack.remove(ModDataComponents.AFFIX_LEVELS.get());
        } else {
            stack.set(ModDataComponents.AFFIX_LEVELS.get(), Map.copyOf(levels));
        }
    }

    /**
     * 挑出「下一本要强化的词条」：所有特殊词条里等级最低的那条。
     * <p>
     * 【为什么按等级最低挑，而不是让玩家选】
     * 强化台是「交互式、无 GUI」的方块（格子 + 右键），没有地方放一个按钮列表。
     * 按最低等级轮转的好处是「连点几下就把所有特殊词条都推到 3 级」，
     * 玩家不需要额外的选择界面；想先练某一条，就先把带其他特殊词条的装备取下来。
     */
    public static ResourceLocation nextUpgradable(ItemStack stack, HolderLookup.Provider registries) {
        ResourceLocation best = null;
        int bestLevel = Integer.MAX_VALUE;
        for (ResourceLocation id : getAffixes(stack)) {
            Affix affix = lookup(registries, id);
            if (affix == null || affix.rarity() != AffixRarity.SPECIAL) {
                continue;
            }
            int level = getAffixLevel(stack, id);
            if (level >= MAX_SPECIAL_LEVEL) {
                continue;
            }
            if (level < bestLevel) {
                best = id;
                bestLevel = level;
            }
        }
        return best;
    }

    /**
     * 强化一次：掷骰决定成败。
     * <p>
     * 成功概率按「当前等级 → 下一级」取 config 的两个档位（默认 90% / 75%）。
     * 失败**不掉级**，只损失言灵——失败惩罚太重就没人敢冲 3 级。
     */
    public static UpgradeResult upgradeSpecial(ItemStack stack, HolderLookup.Provider registries, RandomSource random) {
        ResourceLocation target = nextUpgradable(stack, registries);
        if (target == null) {
            // 「没有特殊词条」与「特殊词条全满级」要分开报：
            // 前者提示「这件装备没有可强化的词条」，后者提示「已到最高级」。
            return hasSpecialAffix(stack, registries) ? UpgradeResult.MAXED : UpgradeResult.NO_TARGET;
        }
        int level = getAffixLevel(stack, target);
        int chance = level <= 1
                ? GodsmithConfig.AFFIX_UPGRADE_CHANCE_1.get()
                : GodsmithConfig.AFFIX_UPGRADE_CHANCE_2.get();
        if (random.nextInt(100) >= chance) {
            return UpgradeResult.FAILED;
        }
        setAffixLevel(stack, target, level + 1);
        refreshAttributes(stack, registries);
        return UpgradeResult.SUCCESS;
    }

    /** 装备上是否至少有一条特殊档词条（用来区分 NO_TARGET 与 MAXED）。 */
    private static boolean hasSpecialAffix(ItemStack stack, HolderLookup.Provider registries) {
        for (ResourceLocation id : getAffixes(stack)) {
            Affix affix = lookup(registries, id);
            if (affix != null && affix.rarity() == AffixRarity.SPECIAL) {
                return true;
            }
        }
        return false;
    }
    /** 按 id 取词条定义，取不到返回 null（数据包被删/拼错时不要炸）。 */
    private static Affix lookup(HolderLookup.Provider registries, ResourceLocation id) {
        return registries.lookupOrThrow(REGISTRY_KEY)
                .get(ResourceKey.create(REGISTRY_KEY, id))
                .map(Holder.Reference::value)
                .orElse(null);
    }

    /** 等级对效果的放大倍率（与 AffixCombatEvents 里的算法保持一致：1 → 1.0、2 → 1.5、3 → 2.0）。 */
    public static String levelFactor(int level) {
        return switch (level) {
            case 2 -> "1.5";
            case 3 -> "2.0";
            default -> "1.0";
        };
    }
    /** 罗马数字，用于 tooltip 上的等级（1 级不显示）。 */
    public static String roman(int level) {
        return switch (level) {
            case 2 -> "II";
            case 3 -> "III";
            default -> "";
        };
    }

    /** 追加一条词条（去重、最多 MAX_AFFIXES 条），满员或重复返回 false。 */
    public static void addAffix(ItemStack stack, ResourceLocation affix) {
        if (getAffixes(stack).contains(affix)) {
            return;
        }
        List<ResourceLocation> list = new ArrayList<>(getAffixes(stack));
        list.add(affix);
        setAffixes(stack, list);
    }

/** 这件物品是否已经带了这条词条。 */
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
        // 只看标签：锻造锤是无限耐久件，不能再用 isDamageableItem 当门槛
        return !stack.isEmpty() && stack.is(AFFIXABLE);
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
     * 物品刚进玩家背包时的「天生词条」：没有词条且没处理过的装备，随机附 1~3 条。
     * <p>
     * 用 {@code AFFIX_SCANNED} 标记只处理一次，避免反复重掷。
     *
     * @return 是否真的改动过物品（用来决定要不要同步给客户端）
     */
    public static boolean applyInitialAffixes(ItemStack stack, HolderLookup.Provider registries, RandomSource random) {
        if (!isAffixable(stack)
                || stack.getOrDefault(ModDataComponents.AFFIX_SCANNED.get(), false)
                || !getAffixes(stack).isEmpty()) {
            return false;
        }
        stack.set(ModDataComponents.AFFIX_SCANNED.get(), true);
        // 条数按装备品质走（劣质 0~1 … 传说/匠心 3），取代原来「固定 1~3 随机」
        int count = affixCountFor(SmithQuality.of(stack), random);
        rollAffixesInto(stack, registries, random, count);
        return true;
    }

    /**
     * 服务端结算「待掷骰」标记：真正抽词条并清掉标记。
     * <p>
     * 这里带成功率：失败把 {@code AFFIX_BACKUP} 里的原词条还回去，
     * 只消耗模板与材料，装备本身不损坏。
     *
     * @return 是否真的结算了东西（用来决定要不要刷新容器/发提示）
     */
    public static boolean resolvePending(ItemStack stack, net.minecraft.world.level.Level level) {
        return resolvePending(stack, level, 0);
    }

    /**
     * 结算「待重铸」标记。
     *
     * @param affixBonus 锻造师等级的词条刷新加成（百分点），0~15
     */
    public static boolean resolvePending(ItemStack stack, net.minecraft.world.level.Level level, int affixBonus) {
        if (level.isClientSide || !stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())) {
            return false;
        }
        stack.remove(ModDataComponents.PENDING_AFFIX_ROLL.get());
        List<ResourceLocation> backup = stack.getOrDefault(ModDataComponents.AFFIX_BACKUP.get(), List.of());
        stack.remove(ModDataComponents.AFFIX_BACKUP.get());
        if (!isAffixable(stack)) {
            return true;
        }
        float chance = Math.min(0.95F, SMITHING_AFFIX_CHANCE + affixBonus / 100.0F);
        if (level.getRandom().nextFloat() >= chance) {
            // 失败：把重铸前的词条还回去
            setAffixes(stack, backup);
            refreshAttributes(stack, level.registryAccess());
            return true;
        }
        // 重铸同样按品质给条数（同一件装备的「上限」由品质决定，重铸只是重抽）
        int count = affixCountFor(SmithQuality.of(stack), level.getRandom());
        rollAffixesInto(stack, level.registryAccess(), level.getRandom(), count);
        return true;
    }

    /**
     * 往 tooltip 里按「词条 → 强化等级」的顺序追加信息，样式对齐用户要求：
     * <pre>
     * 下界合金剑
     * 锋利 +2.0
     * 强化 +3
     * </pre>
     */
    public static void appendTooltip(ItemStack stack, HolderLookup.Provider registries, java.util.List<Component> tooltip) {
        int level = getRefinement(stack);
        int color = nameColor(level);

        // 1) 名字行：强化等级已经写进 custom_name（「钻石剑 +3」），这里只兜底染色
        if (!tooltip.isEmpty() && color != COLOR_DEFAULT) {
            Component name = tooltip.get(0);
            tooltip.set(0, name.copy().withStyle(style -> style.withColor(color)));
        }

        // 2) 词条：紧贴名字下方
        java.util.List<Component> affixLines = new java.util.ArrayList<>();
        java.util.List<ResourceLocation> affixes = getAffixes(stack);
        if (!affixes.isEmpty()) {
            HolderLookup.RegistryLookup<Affix> lookup = registries.lookupOrThrow(REGISTRY_KEY);
            for (ResourceLocation id : affixes) {
                Affix affix = lookup.get(ResourceKey.create(REGISTRY_KEY, id))
                        .map(Holder.Reference::value)
                        .orElse(null);
                if (affix == null) {
                    continue;
                }
                // 词条行只显示名字（数值已经在下面属性明细里），颜色按词条稀有度走：
                // common 白 / rare 青 / precious 翠绿 / epic 紫 / legendary 金 / special 红
                // 等级 >1 时在名字后缀罗马数字（吸血 II）——强化过的词条要一眼看得出来
                int affixLevel = getAffixLevel(stack, id);
                Component affixName = affix.displayName().copy();
                if (affixLevel > 1) {
                    affixName = affixName.copy().append(Component.literal(" " + roman(affixLevel)));
                }
                affixLines.add(affixName.copy()
                        .withStyle(style -> style.withColor(affix.rarity().color())));
                // 名字下面跟一行深灰解释：告诉玩家「这条词条到底做什么」。
                // 用深灰（0x555555）而不是稀有度色，是为了让文字退到背景里——
                // 名字要醒目，解释只要读得清，两者抢视觉焦点会让 tooltip 很花。
                // 等级 >1 时补一句放大倍率：解释文案是「1 级数值」，
                // 不补的话玩家会看到「说明写 5%、实际回 10%」，以为数值写错了。
                Component descriptionLine = Component.translatable(affix.descriptionKey()).copy();
                if (affixLevel > 1) {
                    descriptionLine = descriptionLine.copy().append(Component.literal(
                            "（" + roman(affixLevel) + " 级 · 数值 ×" + levelFactor(affixLevel) + "）"));
                }
                affixLines.add(descriptionLine.copy()
                        .withStyle(style -> style.withColor(COLOR_DESCRIPTION)));
            }
        }
        // 名字行存在时词条插在它下面；某些调用方（如 /godsmith test）传进来的是空列表
        tooltip.addAll(tooltip.isEmpty() ? 0 : 1, affixLines);

        if (stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())) {
            tooltip.add(Component.translatable("tooltip.godsmith.pending").withStyle(ChatFormatting.GOLD));
        }
    }

/** 显示用数字：整数不带小数点，小数保留两位（0.04 不能显示成 +0.0）。 */
    private static String formatAmount(double amount) {
        // 整数（攻击力 2.0、护甲 3.0）显示成 +2、+3；小数（移速 0.04）保留两位
        if (Math.abs(amount - Math.rint(amount)) < 1.0E-9D) {
            return String.format("%+.0f", amount);
        }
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
/** 按稀有度权重抽 count 条不重复的词条写进物品（不重算属性，由调用方决定）。 */
    public static List<ResourceLocation> rollAffixes(ItemStack stack, HolderLookup.Provider registries,
                                                     RandomSource random, int count) {
        List<Holder.Reference<Affix>> pool = new ArrayList<>();
        // 特殊档（special）默认不进掷骰池：吸血/处决这类词条只能从 boss 掉落等固定途径拿到，
        // 否则掷骰次数一多就会泛滥（开关见 config affix.specialFromRoll）
        boolean allowSpecial = com.godsmith.config.GodsmithConfig.AFFIX_SPECIAL_FROM_ROLL.get();
        for (Holder.Reference<Affix> holder : registries.lookupOrThrow(REGISTRY_KEY).listElements().toList()) {
            if (!holder.value().target().matches(stack)) {
                continue;
            }
            if (!allowSpecial && holder.value().rarity() == AffixRarity.SPECIAL) {
                continue;
            }
            pool.add(holder);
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
/**
     * 重算属性组件：先取「原始属性快照」，再叠加强化与词条。
     * <p>
     * 必须先有快照再算，否则每次刷新都在上一次结果上继续加，数值会指数膨胀。
     */
    public static void refreshAttributes(ItemStack stack, HolderLookup.Provider registries) {
        ItemAttributeModifiers base = stack.get(ModDataComponents.BASE_ATTRIBUTES.get());
        if (base == null) {
            // 注意：这里必须用 getAttributeModifiers() 而不是读 ATTRIBUTE_MODIFIERS 组件。
            // 原版护甲的属性不在组件里（组件为空，靠 Item#getDefaultAttributeModifiers 现给），
            // 直接读组件会拿到 EMPTY，导致护甲的强化/词条把自己的护甲值覆盖没了。
            base = stack.getAttributeModifiers();
            stack.set(ModDataComponents.BASE_ATTRIBUTES.get(), base);
        }

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry entry : base.modifiers()) {
            builder.add(entry.attribute(), entry.modifier(), entry.slot());
        }

        // 强化：按「这件装备自己的攻击/护甲数值」乘算，再以 ADD_VALUE 加上去。
        // 不能用 ADD_MULTIPLIED_BASE —— 那个乘的是玩家的基础攻击力（1.0），
        // 强化 5 级也才 +0.4，工具提示里几乎看不出来（用户实测反馈过这个问题）。
        int level = getRefinement(stack);
        if (level > 0) {
            Holder<Attribute> attribute = isArmor(stack) ? Attributes.ARMOR : Attributes.ATTACK_DAMAGE;
            double ownValue = 0.0D;
            for (ItemAttributeModifiers.Entry entry : base.modifiers()) {
                if (entry.attribute().value() == attribute.value()
                        && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                    ownValue += entry.modifier().amount();
                }
            }
            if (ownValue <= 0.0D) {
                // 没有对应属性的装备（比如护甲以外的杂项）退化成固定 1 点收益
                ownValue = 1.0D;
            }
            AttributeModifier modifier = new AttributeModifier(
                    Godsmith.id("refinement"),
                    ownValue * REFINEMENT_BONUS_PER_LEVEL * level,
                    AttributeModifier.Operation.ADD_VALUE);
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
        // 顺手补一次名字：读档、指令直接给等级的物品也能马上显示「+n」
        applyRefinedName(stack);
    }
}
