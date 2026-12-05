package com.godsmith.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 带一行灰色说明的普通物品：省掉每个物品写一遍 appendHoverText。
 * <p>
 * 用法：{@code new DescribedItem("tooltip.godsmith.word_spirit", properties)}，
 * 翻译键写在 lang 里，副标题颜色统一深灰（与词条解释行同一套视觉规则）。
 */
public class DescribedItem extends Item {

    private final String tooltipKey;

    public DescribedItem(String tooltipKey, Properties properties) {
        super(properties);
        this.tooltipKey = tooltipKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(this.tooltipKey).withStyle(ChatFormatting.GRAY));
    }
}
