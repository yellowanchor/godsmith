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

    /* ---------------- 锻造锤 ---------------- */
    public static final ModConfigSpec.BooleanValue HAMMER_SOULBOUND;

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
        b.pop();

        b.comment("锻造锤").push("hammer");
        HAMMER_SOULBOUND = b
                .comment("是否启用灵魂绑定（关掉后锤子会正常掉落）")
                .define("soulbound", true);
        b.pop();

        SPEC = b.build();
    }
}
