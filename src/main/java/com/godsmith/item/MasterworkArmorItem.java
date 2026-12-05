package com.godsmith.item;

import com.godsmith.Godsmith;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.List;

/**
 * 模块：物品 —— 匠心套装护甲。
 * <p>
 * 为什么单独一个类而不是直接 new ArmorItem：
 * <ol>
 *   <li>匠心之作是「独立装备」，名字要固定金色 + 带一行说明，用原版 ArmorItem 做不到；</li>
 *   <li>匠心护甲的护甲值远高于原版（20 以上），而 {@link ArmorItem} 的默认属性是从
 *       {@link ArmorMaterial#getDefense} 读的，原版材质表最大只有下界合金；</li>
 *   <li>所以这里统一在 {@code Item.Properties#attributes} 里写死一份属性组件
 *       （原版读组件优先于物品默认值），材质只负责「装备音效 / 附魔能力 / 耐久 / 穿戴贴图」。</li>
 * </ol>
 */
public class MasterworkArmorItem extends ArmorItem {

    /*
     * 【为什么属性要在这里拼，而不是注册一份自定义 ArmorMaterial】
     * 自定义 ArmorMaterial 要进 BuiltInRegistries.ARMOR_MATERIAL，还要配一整套
     * textures/models/armor/*_layer_1.png、_layer_2.png 的穿戴贴图；
     * 本次只需要「护甲值/韧性/击退抗/额外生命」这几项数值，
     * 用属性组件直接写死更短、更好调，也不会和词条系统重算属性的逻辑打架
     * （词条系统读的是 getAttributeModifiers()，正好能读到组件里的这份）。
     */

    /** 装备部位（决定槽位组：只有穿在身上才生效）。 */
    private final ArmorItem.Type slotType;

    public MasterworkArmorItem(Holder<ArmorMaterial> material, ArmorItem.Type type, Item.Properties properties) {
        super(material, type, properties);
        this.slotType = type;
    }

    /** 取部位，供套装判定 / 自检命令用。 */
    public ArmorItem.Type slotType() {
        return this.slotType;
    }

    /**
     * 拼一份「护甲 + 韧性 + 击退抗 + 额外生命/移速」的属性组件。
     * <p>
     * 三条基础 modifier 用同一个 id 是允许的（不同属性各自独立），
     * 但同一属性上挂两条就必须用不同 id，否则摘装备时会一起被删掉 ——
     * 所以最大生命、移速各自带一段独立 id。
     *
     * @param type       部位
     * @param armor      护甲值（ADD_VALUE）
     * @param toughness  盔甲韧性（ADD_VALUE）
     * @param knockback  击退抗性（ADD_VALUE，0~1）
     * @param extraHealth 额外最大生命（0 = 不给）
     * @param extraSpeed  额外移速（0 = 不给；注意玩家基础移速是 0.1，+3% 要写 0.003）
     */
    public static ItemAttributeModifiers buildAttributes(ArmorItem.Type type, double armor, double toughness,
                                                        double knockback, double extraHealth, double extraSpeed) {
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        // 槽位组 = 只有穿在对应部位时才生效，摘下来属性立刻消失
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        // id 带上部位名，保证四件护甲的修饰符互不覆盖
        ResourceLocation id = Godsmith.id("masterwork/" + type.getName());

        builder.add(Attributes.ARMOR,
                new AttributeModifier(id, armor, AttributeModifier.Operation.ADD_VALUE), group);
        builder.add(Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(id, toughness, AttributeModifier.Operation.ADD_VALUE), group);
        if (knockback > 0) {
            builder.add(Attributes.KNOCKBACK_RESISTANCE,
                    new AttributeModifier(id, knockback, AttributeModifier.Operation.ADD_VALUE), group);
        }
        if (extraHealth != 0) {
            builder.add(Attributes.MAX_HEALTH,
                    new AttributeModifier(Godsmith.id("masterwork/" + type.getName() + "/health"), extraHealth,
                            AttributeModifier.Operation.ADD_VALUE), group);
        }
        if (extraSpeed != 0) {
            builder.add(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(Godsmith.id("masterwork/" + type.getName() + "/speed"), extraSpeed,
                            AttributeModifier.Operation.ADD_VALUE), group);
        }
        return builder.build();
    }

    /** 名字固定金色：匠心之作是「独立装备」，不参与通用品质染色。 */
    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(ChatFormatting.GOLD);
    }

    /** 自带附魔光效，一眼能看出不是普通装备。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    /** 不可在附魔台附魔（数值已写死，避免附魔叠加破坏平衡）。 */
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    /** 铁砧也不给敲书。 */
    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.godsmith.masterwork").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.godsmith.masterwork_set").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
