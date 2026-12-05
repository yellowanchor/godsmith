package com.godsmith.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * 锻造锤的 7 个等级。
 * <p>
 * 为什么用枚举而不是 int 常量表：
 * 等级要同时带「名字、颜色、升级所需材料名」三样东西，枚举天然把它们绑在一起，
 * 以后加「每级加成」也只改这里一处。
 * <p>
 * 升级材料暂时只作为展示与后续配方生成的锚点（用户要求最后统一设计合成表），
 * 所以 {@link #materialHint()} 只返回一个 lang 键。
 */
public enum HammerTier {
    BEGINNER("beginner", "初级", ChatFormatting.GRAY, "material.godsmith.inferior"),
    INTERMEDIATE("intermediate", "中级", ChatFormatting.WHITE, "material.godsmith.common"),
    ADVANCED("advanced", "高级", ChatFormatting.GREEN, "material.godsmith.superior"),
    EXPERT("expert", "特级", ChatFormatting.AQUA, "material.godsmith.exquisite"),
    MASTER("master", "大师级", ChatFormatting.BLUE, "material.godsmith.epic"),
    GRANDMASTER("grandmaster", "宗师级", ChatFormatting.LIGHT_PURPLE, "material.godsmith.world"),
    DIVINE("divine", "神级", ChatFormatting.GOLD, "material.godsmith.world");

    private final String id;
    private final String zhName;
    private final ChatFormatting color;
    private final String materialHint;

    HammerTier(String id, String zhName, ChatFormatting color, String materialHint) {
        this.id = id;
        this.zhName = zhName;
        this.color = color;
        this.materialHint = materialHint;
    }

    public String id() {
        return this.id;
    }

    /** 名称走 lang 键，保留中英双语扩展空间。 */
    public Component displayName() {
        return Component.translatable("hammer_tier.godsmith." + this.id);
    }

    /** 中文名（lang 缺失时的兜底），也用于日志。 */
    public String zhName() {
        return this.zhName;
    }

    public ChatFormatting color() {
        return this.color;
    }

    /** 升级到下一级所需材料的 lang 键（合成表最后统一设计，这里只做展示锚点）。 */
    public String materialHint() {
        return this.materialHint;
    }

    public static HammerTier byIndex(int index) {
        HammerTier[] values = values();
        return values[Math.max(0, Math.min(values.length - 1, index))];
    }

    /** 是否已经是最高级。 */
    public boolean isMax() {
        return this.ordinal() == values().length - 1;
    }

    public HammerTier next() {
        return byIndex(this.ordinal() + 1);
    }
}
