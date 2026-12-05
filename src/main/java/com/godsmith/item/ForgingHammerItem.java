package com.godsmith.item;

import com.godsmith.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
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

    /* ---------------- 等级 ---------------- */

    /** 读锤子等级（没有组件时按初级算）。 */
    public static HammerTier tierOf(ItemStack stack) {
        return HammerTier.byIndex(stack.getOrDefault(ModDataComponents.HAMMER_TIER.get(), 0));
    }

    /** 写锤子等级，同时刷新模型（每档贴图不一样）。 */
    public static void setTier(ItemStack stack, HammerTier tier) {
        stack.set(ModDataComponents.HAMMER_TIER.get(), tier.ordinal());
        refreshModel(stack);
    }

    /** 读外形（0=方头战锤 / 1=圆头锤 / 2=巨锤）。 */
    public static int styleOf(ItemStack stack) {
        return Math.max(0, Math.min(2, stack.getOrDefault(ModDataComponents.HAMMER_STYLE.get(), 0)));
    }

    /** 换外形。 */
    public static void setStyle(ItemStack stack, int style) {
        stack.set(ModDataComponents.HAMMER_STYLE.get(), Math.max(0, Math.min(2, style)));
        refreshModel(stack);
    }

    /**
     * 把「外形 + 档位」写进 {@code custom_model_data}，由物品模型的 overrides 选出对应 JSON。
     * <p>
     * 为什么用 custom_model_data 而不是给每个档位注册一个物品：
     * 物品 id 一旦变化，玩家已有的锤子、灵魂绑定 UUID、词条都会对不上；
     * 而 custom_model_data 只是渲染层的一个数字，换档位是纯外观变化。
     */
    public static void refreshModel(ItemStack stack) {
        // 编号规则与 tools/gen_hammer_model.py 的 overrides 一一对应：
        //   0..20  = 造型 * 7 + 档位（跟随档位配色）
        //   21..44 = 21 + 造型 * 8 + 主题（玩家自选配色）
        int theme = themeOf(stack);
        int index = theme < 0
                ? styleOf(stack) * 7 + tierOf(stack).ordinal()
                : 21 + styleOf(stack) * 8 + Math.min(theme, 7);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(index));
    }

    /* ---------------- 外观主题（A 方案：预设外观库） ---------------- */

    /** 玩家自选的外观主题；-1 表示跟随档位配色。 */
    public static int themeOf(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.HAMMER_THEME.get(), -1);
    }

    /** 设置外观主题；传 -1 清除，回到跟随档位。 */
    public static void setTheme(ItemStack stack, int theme) {
        if (theme < 0) {
            stack.remove(ModDataComponents.HAMMER_THEME.get());
        } else {
            stack.set(ModDataComponents.HAMMER_THEME.get(), Math.min(theme, 7));
        }
        refreshModel(stack);
    }

    /* ---------------- 灵魂绑定 ---------------- */

    /**
     * 把锤子绑定到玩家。
     * <p>
     * 存 UUID 字符串而不是 Player 引用：玩家下线重连、换维度之后 UUID 仍然稳定，
     * 而引用会随实体卸载失效。
     */
    public static void bindTo(ItemStack stack, Player player) {
        stack.set(ModDataComponents.HAMMER_OWNER.get(), player.getUUID().toString());
    }

    /** 取出绑定主人 UUID；没有绑定时返回 null。 */
    public static java.util.UUID ownerOf(ItemStack stack) {
        String raw = stack.get(ModDataComponents.HAMMER_OWNER.get());
        if (raw == null) {
            return null;
        }
        try {
            return java.util.UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /* ---------------- 原版行为覆盖 ---------------- */

    /** 名字按等级染色，和装备的「名字 +N」保持同一套视觉语言。 */
    @Override
    public Component getName(ItemStack stack) {
        HammerTier tier = tierOf(stack);
        return super.getName(stack).copy().withStyle(tier.color());
    }

    /** 神级锤自带附魔光效，暗示它不是普通工具。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return tierOf(stack) == HammerTier.DIVINE || super.isFoil(stack);
    }

    /** 不可附魔：附魔台不给附。 */
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    /** 不可附魔：铁砧也不给敲书。 */
    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        HammerTier tier = tierOf(stack);
        tooltip.add(Component.translatable("tooltip.godsmith.hammer_tier", tier.displayName())
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.godsmith.forging_hammer").withStyle(ChatFormatting.DARK_GRAY));
        if (tier.isMax()) {
            tooltip.add(Component.translatable("tooltip.godsmith.hammer_max").withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.translatable("tooltip.godsmith.hammer_next",
                    tier.next().displayName(),
                    Component.translatable(tier.materialHint())).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (ownerOf(stack) != null) {
            tooltip.add(Component.translatable("tooltip.godsmith.hammer_soulbound")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }
}
