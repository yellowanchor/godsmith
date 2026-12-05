package com.godsmith.refine;

import com.godsmith.item.StoneTier;

/**
 * 强化数值计算：成功率与损坏率都收在这一个类里，界面、方块实体、命令都调这里，
 * 避免同一套公式散落在多处后互相算错。
 *
 * <h2>成功率</h2>
 * <pre>
 * 成功率(%) = 阶段基础值 + 强化石数值 × 阶段系数      （上限 100，终极强化石不吃系数）
 *
 * 等级段      基础值   系数
 * 0 - 4        80      ×1.0
 * 5 - 9        60      ×0.8
 * 10 - 15      20      ×0.5
 * 16 +         10      ×0.2
 * </pre>
 *
 * <h2>损坏率（强化失败的额外判定，命中则装备碎裂）</h2>
 * <pre>
 * 0 - 9    → 0%
 * 10 - 15  → 30%
 * 16 +     → 50%
 * </pre>
 */
public final class RefineMath {
    private RefineMath() {
    }

    /** 每个等级段的基础成功率（百分数）。 */
    public static int baseChance(int level) {
        if (level <= 4) {
            return 80;
        }
        if (level <= 9) {
            return 60;
        }
        if (level <= 15) {
            return 20;
        }
        return 10;
    }

    /** 每个等级段对强化石数值的倍率：等级越高，石头越不顶用。 */
    public static double stoneMultiplier(int level) {
        if (level <= 4) {
            return 1.0D;
        }
        if (level <= 9) {
            return 0.8D;
        }
        if (level <= 15) {
            return 0.5D;
        }
        return 0.2D;
    }

    /** 最终成功率（0.0 ~ 1.0）。{@code tier} 为 null 表示没放强化石，只吃基础值。 */
    public static float successChance(int level, StoneTier tier) {
        int percent = baseChance(level);
        if (tier != null) {
            double multiplier = tier.ignoresPenalty() ? 1.0D : stoneMultiplier(level);
            percent += (int) Math.round(tier.value() * multiplier);
        }
        return Math.max(0.0F, Math.min(1.0F, percent / 100.0F));
    }

    /** 失败后装备碎裂的概率（0.0 ~ 1.0）。 */
    public static float breakChance(int level) {
        if (level <= 9) {
            return 0.0F;
        }
        if (level <= 15) {
            return 0.3F;
        }
        return 0.5F;
    }

    /** 把成功率显示成百分数（给提示文字用）。 */
    public static int percent(int level, StoneTier tier) {
        return Math.round(successChance(level, tier) * 100.0F);
    }
}
