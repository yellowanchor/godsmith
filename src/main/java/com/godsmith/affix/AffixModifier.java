package com.godsmith.affix;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.Attribute;

/**
 * 单条属性加成，例如「攻击伤害 +2」。
 *
 * @param attribute 属性（1.21.1 里是 Holder，因为属性本身也是注册表对象）
 * @param amount    加多少，对应 {@link net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation#ADD_VALUE}
 */
public record AffixModifier(Holder<Attribute> attribute, double amount) {
    /*
     * 【类说明】单条属性加成。
     * attribute 存 Holder 而不是 Attribute：1.21.1 里属性本身是注册表对象，
     * 数据包引用它必须用 holderByNameCodec（按 id 查表）。
     */

    public static final Codec<AffixModifier> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.ATTRIBUTE.holderByNameCodec().fieldOf("attribute").forGetter(AffixModifier::attribute),
            Codec.DOUBLE.fieldOf("amount").forGetter(AffixModifier::amount)
    ).apply(instance, AffixModifier::new));

    /** 属性在 lang 文件里的翻译键，例如 attribute.name.generic.attack_damage。 */
    public String attributeKey() {
        return this.attribute.value().getDescriptionId();
    }
}
