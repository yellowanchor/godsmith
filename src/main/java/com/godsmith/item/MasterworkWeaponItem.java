package com.godsmith.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.List;

/**
 * 模块：物品 —— 匠心武器（目前是「匠心·山岳」大锤）。
 * <p>
 * 继承 {@link SwordItem}：原版剑已经处理好「主手伤害 / 攻速 / 横扫 / 挖掘加速」，
 * 我们只换数值，不重写攻击逻辑。
 * <p>
 * 数值定位：本 mod 的匠心武器是「数值膨胀」的顶配，
 * 原版下界合金剑是 8.0 伤害 / -2.4 攻速，山岳给 12.0 / -3.2（更重更慢），
 * 配合套装共鸣（抗性 + 生命上限）形成「慢而狠」的手感。
 */
public class MasterworkWeaponItem extends SwordItem {

    /** 主手伤害加成（下界合金剑是 8.0）。 */
    public static final float ATTACK_DAMAGE = 12.0F;
    /** 攻速修正（下界合金剑是 -2.4；锤比剑更慢）。 */
    public static final float ATTACK_SPEED = -3.2F;

    public MasterworkWeaponItem(Properties properties) {
        super(Tiers.NETHERITE, properties);
    }

    /** 注册时用：把攻击力/攻速写进物品属性组件。 */
    public static ItemAttributeModifiers createAttributes() {
        return SwordItem.createAttributes(Tiers.NETHERITE, ATTACK_DAMAGE, ATTACK_SPEED);
    }

    /** 名字固定金色。 */
    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(ChatFormatting.GOLD);
    }

    /** 自带附魔光效。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.godsmith.masterwork").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.godsmith.masterwork_weapon_hint").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
