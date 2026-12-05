package com.godsmith.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 强化石物品：五档共用这一个类，行为差异全部来自 {@link StoneTier}。
 * <p>
 * 三处差别：
 * <ul>
 *   <li>{@link #getName} —— 名字按档次染色（下品灰 / 中品绿 / 上品蓝 / 极品紫 / 终极红）；</li>
 *   <li>{@link #isFoil} —— 终极档常驻附魔光效；</li>
 *   <li>{@link #appendHoverText} —— 提示里写明「强化成功率 +N%」。</li>
 * </ul>
 */
public class ReinforcementStoneItem extends Item {
    private final StoneTier tier;

    public ReinforcementStoneItem(StoneTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public StoneTier tier() {
        return this.tier;
    }

    /**
     * 名字染色。
     * <p>
     * 这里盖的是 {@code Item#getName}，所以背包、HUD、tooltip 三处会一起变色，
     * 不用再额外写 {@code CUSTOM_NAME} 组件（也就不会和强化等级改名打架）。
     */
    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(this.tier.color());
    }

    /** 终极强化石自带附魔光效。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return this.tier == StoneTier.ULTIMATE || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.godsmith.stone_value", this.tier.value())
                .withStyle(ChatFormatting.GRAY));
        if (this.tier == StoneTier.ULTIMATE) {
            tooltip.add(Component.translatable("tooltip.godsmith.stone_ultimate")
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
