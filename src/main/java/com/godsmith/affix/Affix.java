package com.godsmith.affix;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.List;

/**
 * 一个词条定义，来自数据包 data/godsmith/affix/*.json。
 *
 * @param name      翻译键，例如 affix.godsmith.sharp
 * @param rarity    稀有度
 * @param target    能落在哪类装备上，JSON 里可省略（默认 any）
 * @param modifiers 属性加成列表
 */
public record Affix(String name, AffixRarity rarity, AffixTarget target, List<AffixModifier> modifiers) {
    /*
     * 【类说明】词条定义。
     * 这是一个 record（不可变数据类），字段顺序就是 JSON 的字段：
     *   name / rarity / target / modifiers
     * CODEC 负责把 JSON 解析成对象；target 用 optionalFieldOf 是为了让老数据包不写也能用。
     */

    public static final Codec<Affix> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(Affix::name),
            AffixRarity.CODEC.fieldOf("rarity").forGetter(Affix::rarity),
            AffixTarget.CODEC.optionalFieldOf("target", AffixTarget.ANY).forGetter(Affix::target),
            AffixModifier.CODEC.listOf().fieldOf("modifiers").forGetter(Affix::modifiers)
    ).apply(instance, Affix::new));

    /** 带稀有度颜色的显示名。 */
    public Component displayName() {
        return Component.translatable(this.name).withStyle(Style.EMPTY.withColor(this.rarity.color()));
    }
}
