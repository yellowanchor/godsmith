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
 * @param effects   行为效果列表（吸血、暴击等），纯属性词条留空
 */
public record Affix(String name, AffixRarity rarity, AffixTarget target, List<AffixModifier> modifiers,
                    List<AffixEffect> effects) {
    /*
     * 【类说明】词条定义。
     * 这是一个 record（不可变数据类），字段顺序就是 JSON 的字段：
     *   name / rarity / target / modifiers / effects
     * CODEC 负责把 JSON 解析成对象；target 和 effects 都用 optionalFieldOf，
     * 是为了让老数据包（只有 name/rarity/modifiers）不用改也能继续加载。
     */

    public static final Codec<Affix> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(Affix::name),
            AffixRarity.CODEC.fieldOf("rarity").forGetter(Affix::rarity),
            AffixTarget.CODEC.optionalFieldOf("target", AffixTarget.ANY).forGetter(Affix::target),
            AffixModifier.CODEC.listOf().fieldOf("modifiers").forGetter(Affix::modifiers),
            // 老 JSON 没写 effects 时给空列表：属性型词条本来就不需要它
            AffixEffect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Affix::effects)
    ).apply(instance, Affix::new));

    /** 带稀有度颜色的显示名。 */
    public Component displayName() {
        return Component.translatable(this.name).withStyle(Style.EMPTY.withColor(this.rarity.color()));
    }
}
