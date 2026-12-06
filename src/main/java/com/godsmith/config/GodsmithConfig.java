package com.godsmith.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 模块：配置 —— 让玩家/整合包作者能改数值而不动代码。
 * <p>
 * 全部放在 COMMON 配置里（服务端读、客户端不需要）：
 * 概率、上限、经验这类东西只影响逻辑，单机时由内置服务端读取即可。
 * <p>
 * 文件位置：{@code config/godsmith-common.toml}，改完重启生效。
 * <p>
 * 取值约定：概率统一用 <b>百分数</b>（35 表示 35%），避免 0.35 这种小数在 toml 里难核对。
 */
public final class GodsmithConfig {
    private GodsmithConfig() {
    }

    public static final ModConfigSpec SPEC;

    /* ---------------- 强化 ---------------- */
    public static final ModConfigSpec.IntValue MAX_REFINEMENT;
    public static final ModConfigSpec.IntValue ENHANCE_BASE_EXP;
    public static final ModConfigSpec.IntValue ENHANCE_EXP_PER_LEVEL;
    public static final ModConfigSpec.IntValue SUCCESS_CAP;
    public static final ModConfigSpec.IntValue SUCCESS_FLOOR;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends Integer>> BREAK_CHANCES;

    /* ---------------- 词条 ---------------- */
    public static final ModConfigSpec.IntValue AUTO_AFFIX_CHANCE;
    public static final ModConfigSpec.IntValue SMITHING_AFFIX_CHANCE;
    public static final ModConfigSpec.IntValue AFFIX_SUCCESS_CAP;
    public static final ModConfigSpec.BooleanValue AFFIX_SPECIAL_FROM_ROLL;
    public static final ModConfigSpec.IntValue AFFIX_UPGRADE_CHANCE_1;
    public static final ModConfigSpec.IntValue AFFIX_UPGRADE_CHANCE_2;
    public static final ModConfigSpec.IntValue AFFIX_MAX_SPECIAL_LEVEL;

    /* ---------------- 锻造锤 ---------------- */
    public static final ModConfigSpec.BooleanValue HAMMER_SOULBOUND;

    /* ---------------- 匠心套装共鸣 ---------------- */
    public static final ModConfigSpec.BooleanValue SET_BONUS_ENABLED;
    public static final ModConfigSpec.BooleanValue SET_BONUS_CREATIVE_FLIGHT;
    public static final ModConfigSpec.IntValue SET_BONUS_REGEN_TICKS;
    public static final ModConfigSpec.IntValue TRUEFIRE_LAVA_USES;
    public static final ModConfigSpec.IntValue SLAG_CHANCE;
    public static final ModConfigSpec.IntValue REFINE_ADDITIVE_BONUS;
    /** 回炉成功时附带产出言灵的概率（%）；言灵 = 词条强化的唯一货币。 */
    public static final ModConfigSpec.IntValue ESSENCE_CHANCE;

    /* 装备锻造台（铁砧） */
    public static final ModConfigSpec.IntValue FORGE_ANVIL_CHANCE;
    public static final ModConfigSpec.IntValue FORGE_FLOOR_UP_1;
    public static final ModConfigSpec.IntValue FORGE_FLOOR_UP_2;
    public static final ModConfigSpec.IntValue FORGE_DOUBLE_MATCH_BONUS;
    public static final ModConfigSpec.IntValue FORGE_MISMATCH_PENALTY;
    public static final ModConfigSpec.IntValue FORGE_MAX_ADDITIVES;
    public static final ModConfigSpec.BooleanValue FORGE_CONSUME_ON_FAIL;

    /* 兼容 */
    public static final ModConfigSpec.EnumValue<TinOreMode> TIN_ORE_WORLDGEN;

    /** 锡矿世界生成的三种策略（见 {@code worldgen/TinOreCondition}）。 */
    public enum TinOreMode {
        /** 不管别人有没有锡，都生成我们的锡矿。 */
        ALWAYS,
        /** 装了已知自带锡的模组就不生成，否则生成（默认）。 */
        AUTO,
        /** 永不生成（整合包作者自己安排锡的来源）。 */
        NEVER
    }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("强化相关").push("enhance");
        MAX_REFINEMENT = b
                .comment("强化等级上限")
                .defineInRange("maxRefinement", 20, 1, 100);
        ENHANCE_BASE_EXP = b
                .comment("每件装备一次强化的基础经验")
                .defineInRange("baseExp", 10, 0, 10000);
        ENHANCE_EXP_PER_LEVEL = b
                .comment("强化等级每高 1 级，额外加的经验（失败时减半）")
                .defineInRange("expPerLevel", 5, 0, 1000);
        SUCCESS_CAP = b
                .comment("成功率上限（百分数），留 5 表示永远有 5% 失败")
                .defineInRange("successCap", 95, 1, 100);
        SUCCESS_FLOOR = b
                .comment("成功率下限（百分数）")
                .defineInRange("successFloor", 5, 0, 100);
        BREAK_CHANCES = b
                .comment("各强化等级的损坏率（百分数，索引=当前等级，超出按最后一个算）",
                        "默认：0-9 级 0%，10-15 级 30%，16 级以上 50%")
                .defineListAllowEmpty("breakChances", () -> java.util.List.of(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                        30, 30, 30, 30, 30, 30,
                        50, 50, 50, 50, 50), () -> 0, o -> o instanceof Integer);
        b.pop();

        b.comment("词条相关").push("affix");
        AUTO_AFFIX_CHANCE = b
                .comment("装备进入背包时自动获得词条的概率（百分数）")
                .defineInRange("autoAffixChance", 35, 0, 100);
        SMITHING_AFFIX_CHANCE = b
                .comment("锻造台重铸词条的基础成功率（百分数）")
                .defineInRange("smithingAffixChance", 80, 0, 100);
        AFFIX_SUCCESS_CAP = b
                .comment("重铸成功率上限（百分数）")
                .defineInRange("affixSuccessCap", 95, 1, 100);
        AFFIX_SPECIAL_FROM_ROLL = b
                .comment("特殊词条（special，红色）是否允许常规掷骰抽到",
                        "默认 false：特殊词条只能从 boss 掉落 / 匠心灵铸这类固定途径拿到，",
                        "否则「吸血 / 处决」会因为掷骰次数多而泛滥")
                .define("specialFromRoll", false);
    AFFIX_UPGRADE_CHANCE_1 = b
            .comment("特殊词条 1 级 → 2 级的成功率（%）")
            .defineInRange("upgradeChance1", 90, 1, 100);
    AFFIX_UPGRADE_CHANCE_2 = b
            .comment("特殊词条 2 级 → 3 级的成功率（%）")
            .defineInRange("upgradeChance2", 75, 1, 100);
    AFFIX_MAX_SPECIAL_LEVEL = b
            .comment("特殊词条的最高等级（1~3）")
            .defineInRange("maxSpecialLevel", 3, 1, 3);
        b.pop();

        b.comment("锻造铁砧 / 回炉（docs/内容清单.md §二·C）").push("forge");
        SLAG_CHANCE = b
                .comment("回炉失败率（%）：失败时坯与添加剂一起消失，只产出炉渣")
                .defineInRange("slagChance", 8, 0, 100);
        REFINE_ADDITIVE_BONUS = b
                .comment("回炉时每一点「共享特性」降低多少个百分点失败率（最多计 2 点）")
                .defineInRange("refineAdditiveBonus", 6, 0, 100);
        ESSENCE_CHANCE = b
                .comment("回炉成功时附带产出 1 个言灵（word_spirit）的概率（%）：言灵是词条强化的唯一货币",
                        "0 = 关闭这条获取路径（此时言灵只能靠创造模式或数据包获得）",
                        "回炉失败（出的是炉渣）不产出言灵")
                .defineInRange("essenceChance", 20, 0, 100);

        b.comment("材料熔炉（docs/多方块结构.md §二·A）").push("furnace");
        TRUEFIRE_LAVA_USES = b
                .comment("四级炉一池真火熔岩能炼多少件物品（默认 10000，对应桶的 2,000,000 刻燃烧时长）")
                .defineInRange("truefireLavaUses", 10000, 1, 1000000);
        b.pop();

        b.comment("锻造锤").push("hammer");
        HAMMER_SOULBOUND = b
                .comment("是否启用灵魂绑定（关掉后锤子会正常掉落）")
                .define("soulbound", true);
        b.pop();

        b.comment("匠心套装共鸣（docs/内容清单.md §五·B）").push("setBonus");
        SET_BONUS_ENABLED = b
                .comment("总开关：关掉后即使穿满一套也没有任何共鸣效果")
                .define("enabled", true);
        SET_BONUS_CREATIVE_FLIGHT = b
                .comment("第二档「匠心·大成」是否给创造飞行",
                        "整合包作者如果觉得飞行太强，可以关掉它、只保留生命恢复 II + 抗性 II")
                .define("creativeFlight", true);
        SET_BONUS_REGEN_TICKS = b
                .comment("第一档「匠心·躯」生命恢复 I 的回血间隔（tick），50 = 每 2.5 秒回 1 点")
                .defineInRange("regenTicks", 50, 10, 400);
        b.pop();

        b.comment("装备锻造台（铁砧）：敲 5 下结算品质（docs/内容清单.md §二·C）").push("forge");
        FORGE_ANVIL_CHANCE = b
                .comment("基础成功率（%），2 份匹配添加剂再 + doubleMatchBonus，错配 − mismatchPenalty")
                .defineInRange("anvilChance", 90, 5, 100);
        FORGE_FLOOR_UP_1 = b
                .comment("保底之上浮 1 档的概率（%）")
                .defineInRange("floorUpChance", 25, 0, 100);
        FORGE_FLOOR_UP_2 = b
                .comment("保底之上浮 2 档的概率（%），与 floorUpChance 是互斥区间：0~5 → +2，5~30 → +1")
                .defineInRange("floorUp2Chance", 5, 0, 100);
        FORGE_DOUBLE_MATCH_BONUS = b
                .comment("添加剂与主料共享 2 个以上特性家族时的额外成功率（%）")
                .defineInRange("doubleMatchBonus", 5, 0, 50);
        FORGE_MISMATCH_PENALTY = b
                .comment("添加剂与主料一个特性家族都不共享时扣的成功率（%），且不加保底")
                .defineInRange("mismatchPenalty", 10, 0, 100);
        FORGE_MAX_ADDITIVES = b
                .comment("最多算几份添加剂（铁砧上那两格之外多放的不算）")
                .defineInRange("maxAdditives", 2, 0, 2);
        FORGE_CONSUME_ON_FAIL = b
                .comment("锻造失败时是否连主料一起消失（false = 只损失添加剂，主料留下）")
                .define("consumeOnFail", false);
        b.pop();

        b.comment("与其他模组的兼容（docs/内容清单.md §二·E）").push("compat");
        TIN_ORE_WORLDGEN = b
                .comment("锡矿世界生成策略：",
                        "auto   = 装了已知自带锡的模组（热力/通用机械/沉浸工程/匠魂/IC2/星光物语）就不生成我们自己的锡矿",
                        "always = 总是生成（整合包里想要双份锡 / 只有我们提供锡时用）",
                        "never  = 永不生成（锡由整合包自己安排）",
                        "注意：世界生成在新建世界时烘死，老存档改了也不会补锡矿")
                .defineEnum("tinOreWorldgen", TinOreMode.AUTO);
        b.pop();

        SPEC = b.build();
    }
}
