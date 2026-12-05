package com.godsmith.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 模块：物品 —— 用固定颜色显示名字的通用物品。
 * <p>
 * 为什么需要它：原版物品名颜色只有一个来源 —— {@link net.minecraft.world.item.Rarity}，
 * 而 Rarity 是枚举，颜色写死在 {@code ChatFormatting} 里（史诗紫、传说金…）。
 * 想要「亮橙色」这种枚举里没有的颜色，只能覆盖 {@link Item#getName(ItemStack)}：
 * 它同时供背包、掉落物名牌、tooltip 首行使用，所以改一处三处都对。
 * <p>
 * 注意：颜色只影响名字，不影响物品边框（边框仍由 rarity 决定），这是刻意的——
 * 玩家既能从边框看出稀有度，又能一眼认出「这是真火碎片」。
 */
public class ColoredNameItem extends Item {
    private final int nameColor;

    /**
     * @param nameColor 名字颜色，形如 {@code 0xFF8C1A}（不透明，别带 alpha）
     * @param properties 物品属性（rarity、fireResistant 等照常传）
     */
    public ColoredNameItem(int nameColor, Properties properties) {
        super(properties);
        this.nameColor = nameColor;
    }

    /**
     * 覆盖名字：保留翻译键（这样中英文都能正常切换），只把颜色换成构造时给的亮橙。
     * <p>
     * 用 {@code withStyle(style -> style.withColor(int))} 而不是 {@code withStyle(ChatFormatting.X)}，
     * 因为前者接受任意 RGB，后者只有 16 个固定色。
     */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(this.getDescriptionId(stack))
                .withStyle(style -> style.withColor(this.nameColor));
    }
}
