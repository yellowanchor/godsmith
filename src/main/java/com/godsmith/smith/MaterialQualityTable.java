package com.godsmith.smith;

import com.godsmith.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 模块：锻造 —— 材料档案（档位 + 特性家族）。
 * <p>
 * 为什么需要这张表：铁砧要算「保底档」和「添加剂是否匹配」，
 * 这两件事都依赖「这个物品是什么材料、有什么特性」。
 * 设计文档里这些数据最终会走数据包注册表（{@code data/godsmith/godsmith/material/*.json}），
 * 但那个注册表还没落地，所以先在这里用静态表顶上——
 * 只覆盖本模组已注册的 12 种材料 + 常用原版物品，**不是最终形态**，加新材料时要同步这张表。
 * <p>
 * 8 个特性家族（与《内容清单》§二·C2 一致）：
 * 渗碳 hardenable / 淬冷 quenching / 增韧 tough / 导魔 arcane /
 * 耐热 heatproof / 导电 conductive / 致密 dense / 抗腐蚀 corrosion_resistant。
 */
public final class MaterialQualityTable {
    /** 特性家族常量，避免到处写字符串拼错。 */
    public static final String HARDENABLE = "hardenable";
    public static final String QUENCHING = "quenching";
    public static final String TOUGH = "tough";
    public static final String ARCANE = "arcane";
    public static final String HEATPROOF = "heatproof";
    public static final String CONDUCTIVE = "conductive";
    public static final String DENSE = "dense";
    public static final String CORROSION_RESISTANT = "corrosion_resistant";

    /** 物品 → 材料档位（LinkedHashMap 只是让报错/日志顺序稳定）。 */
    private static final Map<net.minecraft.world.item.Item, MaterialQuality> QUALITY = new LinkedHashMap<>();
    /** 物品 → 特性家族集合。 */
    private static final Map<net.minecraft.world.item.Item, Set<String>> TRAITS = new LinkedHashMap<>();
    /** 材料档位 → 保底品质（错开一格：天地造物才保底传说）。 */
    private static final Map<MaterialQuality, SmithQuality> FLOOR = new EnumMap<>(MaterialQuality.class);

    static {
        put(ModItems.IRON_BILLET.get(), MaterialQuality.INFERIOR, HARDENABLE, TOUGH);
        put(ModItems.COPPER_BILLET.get(), MaterialQuality.INFERIOR, CONDUCTIVE, TOUGH);
        put(ModItems.TIN_INGOT.get(), MaterialQuality.INFERIOR, TOUGH);
        put(ModItems.BRONZE_INGOT.get(), MaterialQuality.COMMON, HARDENABLE, TOUGH);
        put(ModItems.STEEL_INGOT.get(), MaterialQuality.COMMON, HARDENABLE, TOUGH, DENSE);
        put(ModItems.REFINED_IRON_INGOT.get(), MaterialQuality.SUPERIOR, HARDENABLE, TOUGH, CORROSION_RESISTANT);
        put(ModItems.OBSIDIAN_INGOT.get(), MaterialQuality.SUPERIOR, QUENCHING, DENSE);
        put(ModItems.MITHRIL_INGOT.get(), MaterialQuality.EXQUISITE, ARCANE, TOUGH);
        put(ModItems.NETHERITE_BILLET.get(), MaterialQuality.EPIC, HEATPROOF, DENSE);
        put(ModItems.STARMETAL_INGOT.get(), MaterialQuality.EPIC, ARCANE, QUENCHING);
        put(ModItems.ORICHALCUM_INGOT.get(), MaterialQuality.LEGENDARY, ARCANE, TOUGH, DENSE);
        put(ModItems.PRIMORDIAL_METAL.get(), MaterialQuality.WORLD, HEATPROOF, TOUGH, DENSE, CONDUCTIVE);

        // 原版常见料：让玩家在没炼出本模组材料前也能试手，也让「煤/黑曜石」这类添加剂有特性。
        put(Items.IRON_INGOT, MaterialQuality.COMMON, HARDENABLE, TOUGH);
        put(Items.COPPER_INGOT, MaterialQuality.INFERIOR, CONDUCTIVE, TOUGH);
        put(Items.GOLD_INGOT, MaterialQuality.SUPERIOR, ARCANE, CORROSION_RESISTANT);
        put(Items.NETHERITE_INGOT, MaterialQuality.EPIC, HEATPROOF, DENSE, TOUGH);
        put(Items.DIAMOND, MaterialQuality.EPIC, ARCANE, DENSE);
        put(Items.COAL, MaterialQuality.INFERIOR, HARDENABLE);
        put(Items.CHARCOAL, MaterialQuality.INFERIOR, HARDENABLE);
        put(Items.OBSIDIAN, MaterialQuality.SUPERIOR, QUENCHING, DENSE);
        put(Items.AMETHYST_SHARD, MaterialQuality.EXQUISITE, ARCANE);
        put(Items.LAPIS_LAZULI, MaterialQuality.COMMON, ARCANE);
        put(Items.BLAZE_POWDER, MaterialQuality.SUPERIOR, HEATPROOF);
        put(Items.MAGMA_CREAM, MaterialQuality.SUPERIOR, HEATPROOF);
        put(Items.REDSTONE, MaterialQuality.INFERIOR, CONDUCTIVE);
        put(Items.GLOWSTONE_DUST, MaterialQuality.COMMON, ARCANE);
        put(Items.BLUE_ICE, MaterialQuality.EPIC, QUENCHING);
        put(Items.LEATHER, MaterialQuality.INFERIOR, TOUGH);
        put(Items.STRING, MaterialQuality.INFERIOR, TOUGH);

        FLOOR.put(MaterialQuality.INFERIOR, SmithQuality.POOR);
        FLOOR.put(MaterialQuality.COMMON, SmithQuality.COMMON);
        FLOOR.put(MaterialQuality.SUPERIOR, SmithQuality.DURABLE);
        FLOOR.put(MaterialQuality.EXQUISITE, SmithQuality.GOOD);
        FLOOR.put(MaterialQuality.EPIC, SmithQuality.FINE);
        FLOOR.put(MaterialQuality.LEGENDARY, SmithQuality.EPIC);
        FLOOR.put(MaterialQuality.WORLD, SmithQuality.LEGENDARY);
    }

    private MaterialQualityTable() {
    }

    private static void put(net.minecraft.world.item.Item item, MaterialQuality quality, String... traits) {
        QUALITY.put(item, quality);
        Set<String> set = new LinkedHashSet<>();
        for (String trait : traits) {
            set.add(trait);
        }
        TRAITS.put(item, set);
    }

    /** 这个物品算几档材料；不认识的物品返回 null（调用方要当「不是材料」处理）。 */
    public static MaterialQuality qualityOf(ItemStack stack) {
        return stack.isEmpty() ? null : QUALITY.get(stack.getItem());
    }

    /**
     * 数据包优先版：先查 {@code godsmith:material} 注册表（整合包/新加的料），查不到再回退静态表。
     * <p>
     * 静态表（12 种本模组材料 + 17 种原版物品）是过渡实现；注册表是唯一可扩展的入口。
     * 调用方拿不到 {@link HolderLookup.Provider}（比如早期启动阶段）时继续用上面那个无参版本即可。
     */
    public static MaterialQuality qualityOf(ItemStack stack, HolderLookup.Provider registries) {
        var profile = com.godsmith.material.MaterialProfiles.find(registries, stack);
        return profile.map(h -> h.value().tier()).orElseGet(() -> qualityOf(stack));
    }

    /** 这个物品的特性家族；不认识的物品返回空集（= 不匹配任何主料）。 */
    public static Set<String> traitsOf(ItemStack stack) {
        return stack.isEmpty() ? Set.of() : TRAITS.getOrDefault(stack.getItem(), Set.of());
    }

    /** 数据包优先版：注册表里有档案就用档案的特性，否则回退静态表。 */
    public static Set<String> traitsOf(ItemStack stack, HolderLookup.Provider registries) {
        var profile = com.godsmith.material.MaterialProfiles.find(registries, stack);
        return profile.map(h -> (Set<String>) new LinkedHashSet<>(h.value().traits()))
                .orElseGet(() -> traitsOf(stack));
    }

    /** 材料档位对应的品质保底；null 时按劣质算（不认识的料不该白送高品质）。 */
    public static SmithQuality floorOf(MaterialQuality quality) {
        return quality == null ? SmithQuality.POOR : FLOOR.getOrDefault(quality, SmithQuality.POOR);
    }

    /**
     * 品质 → 大致对应的材料档位（反推用）。
     * 用途：主料是「成品装备」时没有 MaterialQuality，只能拿它的品质反推一个基准档，
     * 再判断添加剂是不是「更高档的料」。
     */
    public static MaterialQuality fromSmithQuality(SmithQuality quality) {
        return switch (quality) {
            case POOR -> MaterialQuality.INFERIOR;
            case COMMON -> MaterialQuality.COMMON;
            case DURABLE -> MaterialQuality.SUPERIOR;
            case GOOD -> MaterialQuality.EXQUISITE;
            case FINE -> MaterialQuality.EPIC;
            case EPIC, LEGENDARY, MASTERWORK -> MaterialQuality.WORLD;
        };
    }
    /** 两个物品共享几个特性家族（0 = 完全不匹配）。 */
    public static int sharedTraits(ItemStack main, ItemStack additive) {
        return sharedTraits(main, additive, null);
    }

    /**
     * 数据包优先版的共享特性计数：{@code registries} 为 null 时退化成纯静态表。
     * 铁砧/回炉每次结算都会调一次，注册表查找只在悬停/结算这种低频路径上，不做缓存。
     */
    public static int sharedTraits(ItemStack main, ItemStack additive, HolderLookup.Provider registries) {
        Set<String> a = registries == null ? traitsOf(main) : traitsOf(main, registries);
        Set<String> b = registries == null ? traitsOf(additive) : traitsOf(additive, registries);
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (String trait : b) {
            if (a.contains(trait)) {
                count++;
            }
        }
        return count;
    }
}
