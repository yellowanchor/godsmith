package com.godsmith.smith;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * 模块：锻造师体系 —— 锻造师等级。
 * <p>
 * 等级共 8 档，经验门槛按「累计经验」算（不是每级清零）：
 * <pre>
 *   锻造学徒     0
 *   初级锻造师   10
 *   中级锻造师   100
 *   高级锻造师   1000
 *   特级锻造师   5000
 *   锻造大师     10000
 *   锻造宗师     20000
 *   神匠         30000   （封顶 50000，满经验后不再涨）
 * </pre>
 * 之所以用累计值：玩家看「我攒了多少经验」比看「这一级还差多少」更直观，
 * 而且存档里只存一个 int，升级时不需要迁移数据。
 */
public enum SmithRank implements StringRepresentable {
    APPRENTICE("apprentice", "锻造学徒", 0, 0, 0, 0, 1.0F),
    JUNIOR("junior", "初级锻造师", 10, 2, 1, 2, 1.0F),
    INTERMEDIATE("intermediate", "中级锻造师", 100, 4, 2, 4, 1.0F),
    SENIOR("senior", "高级锻造师", 1_000, 7, 4, 7, 0.9F),
    EXPERT("expert", "特级锻造师", 5_000, 10, 6, 10, 0.9F),
    MASTER("master", "锻造大师", 10_000, 14, 8, 14, 0.8F),
    GRAND_MASTER("grand_master", "锻造宗师", 20_000, 18, 10, 18, 0.8F),
    GODSMITH("godsmith", "神匠", 30_000, 25, 15, 25, 0.7F);

    /** 神匠之后的封顶经验，再往上不再升级，但经验仍然会显示。 */
    public static final int MAX_EXP = 50_000;

    private final String id;
    private final String cnName;
    private final int requiredExp;
    /** 强化成功率加成（百分点）。 */
    private final int enhanceBonus;
    /** 词条刷新成功率加成（百分点）。 */
    private final int affixBonus;
    /** 锻造成功率加成（百分点）。 */
    private final int forgeBonus;
    /** 损坏率倍率（越低越安全）。 */
    private final float breakMultiplier;

    SmithRank(String id, String cnName, int requiredExp,
              int enhanceBonus, int affixBonus, int forgeBonus, float breakMultiplier) {
        this.id = id;
        this.cnName = cnName;
        this.requiredExp = requiredExp;
        this.enhanceBonus = enhanceBonus;
        this.affixBonus = affixBonus;
        this.forgeBonus = forgeBonus;
        this.breakMultiplier = breakMultiplier;
    }

    public int enhanceBonus() {
        return this.enhanceBonus;
    }

    public int affixBonus() {
        return this.affixBonus;
    }

    public int forgeBonus() {
        return this.forgeBonus;
    }

    public float breakMultiplier() {
        return this.breakMultiplier;
    }

    public String cnName() {
        return this.cnName;
    }

    public int requiredExp() {
        return this.requiredExp;
    }

    /** 升到下一档需要的累计经验；神匠返回 {@link #MAX_EXP}。 */
    public int nextThreshold() {
        SmithRank[] all = values();
        return this.ordinal() + 1 < all.length ? all[this.ordinal() + 1].requiredExp : MAX_EXP;
    }

    /** 当前档位的经验区间：{@code [requiredExp, nextThreshold)}。 */
    public int levelProgress(int exp) {
        int span = Math.max(1, nextThreshold() - requiredExp());
        return Math.max(0, Math.min(span, exp - requiredExp()));
    }

    public int levelSpan() {
        return Math.max(1, nextThreshold() - requiredExp());
    }

    public static SmithRank rankFor(int exp) {
        SmithRank result = APPRENTICE;
        for (SmithRank rank : values()) {
            if (exp >= rank.requiredExp) {
                result = rank;
            }
        }
        return result;
    }

    public Component displayName() {
        return Component.translatable("rank.godsmith." + this.id);
    }

    @Override
    public String getSerializedName() {
        return this.id;
    }
}
