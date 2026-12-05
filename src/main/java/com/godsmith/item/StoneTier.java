package com.godsmith.item;

import net.minecraft.ChatFormatting;

/**
 * 强化石档次。
 * <p>
 * 五档共用一个<span>物品类</span>，靠这个枚举区分颜色、数值和「是否吃等级衰减」。
 * 数值含义：<b>加到成功率上的百分数</b>，例如 30 表示 +30%。
 * <p>
 * 成功率公式在 {@code RefineMath.successChance}：
 * {@code 阶段基础值 + 强化石数值 × 阶段系数}，终极强化石不吃衰减系数。
 */
public enum StoneTier {
    /** 下品：浅灰，+10%。 */
    INFERIOR("inferior", 10, ChatFormatting.GRAY, false),
    /** 中品：绿色，+30%。 */
    COMMON("common", 30, ChatFormatting.GREEN, false),
    /** 上品：蓝色，+50%。 */
    SUPERIOR("superior", 50, ChatFormatting.BLUE, false),
    /** 极品：紫色，+60%。 */
    EXQUISITE("exquisite", 60, ChatFormatting.LIGHT_PURPLE, false),
    /** 终极：红色，+100%，而且不受等级衰减影响。 */
    ULTIMATE("ultimate", 100, ChatFormatting.RED, true);

    private final String id;
    private final int value;
    private final ChatFormatting color;
    private final boolean ignoresPenalty;

    StoneTier(String id, int value, ChatFormatting color, boolean ignoresPenalty) {
        this.id = id;
        this.value = value;
        this.color = color;
        this.ignoresPenalty = ignoresPenalty;
    }

    /** 物品 id 后缀，例如 {@code stone_inferior}。 */
    public String id() {
        return "stone_" + this.id;
    }

    /** 加到成功率上的百分数。 */
    public int value() {
        return this.value;
    }

    /** 名字颜色。 */
    public ChatFormatting color() {
        return this.color;
    }

    /** 终极档不吃「等级越高、强化石越不顶用」的衰减系数。 */
    public boolean ignoresPenalty() {
        return this.ignoresPenalty;
    }
}
