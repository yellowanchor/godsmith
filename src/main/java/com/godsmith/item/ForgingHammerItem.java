package com.godsmith.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.List;

/**
 * 模块：物品 —— 锻造锤。
 * <p>
 * 定位：<b>武器/工具</b>，不是「便携锻造台」。
 * <ul>
 *   <li>用法一（当前）：当钝器用。伤害比铁剑高、攻速比铁剑慢，挥起来有分量。</li>
 *   <li>用法二（规划）：锻造动画里的敲击工具。将来做「对着装备或锻造台敲」的动画时，
 *       由这个类提供挥击判定（{@code FORGING_HAMMER = true} 的标记 + 动画钩子）。</li>
 * </ul>
 * 之所以继承 {@link SwordItem} 而不是 {@link Item}：原版剑已经把「主手攻击力、攻速、
 * 横扫、蛛网挖掘加速」这些逻辑写好了，继承过来只改数值，不用自己拼属性组件。
 */
public class ForgingHammerItem extends SwordItem {
    /** 基础攻击力加成：铁剑是 4.0，锤子重一点给 5.0。 */
    public static final float ATTACK_DAMAGE = 5.0F;
    /** 攻击速度修正：铁剑是 -2.4，锤子更慢给 -2.9（数值越小攻速越低）。 */
    public static final float ATTACK_SPEED = -2.9F;

    public ForgingHammerItem(Properties properties) {
        super(Tiers.IRON, properties);
    }

    /** 注册时用：把攻击力/攻速写进物品属性组件。 */
    public static ItemAttributeModifiers createAttributes() {
        return SwordItem.createAttributes(Tiers.IRON, ATTACK_DAMAGE, ATTACK_SPEED);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.godsmith.forging_hammer").withStyle(ChatFormatting.GRAY));
    }
}
