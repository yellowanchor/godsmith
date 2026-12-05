package com.godsmith.affix;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

/**
 * 行为型词条的「效果描述」，来自词条 JSON 的 {@code effects} 数组。
 * <p>
 * 属性型词条只需要 {@code modifiers}（加多少攻击力），一条数据就够了；
 * 但「吸血」「15% 概率暴击」这类效果要写代码，所以拆成
 * 「type = 用哪段代码」+「params = 给这段代码的参数」，
 * 这样以后加新效果只要在事件处理器里加一个 case，JSON 不用改结构。
 *
 * <pre>
 * {
 *   "type": "lifesteal",
 *   "params": { "ratio": 0.05 }
 * }
 * </pre>
 *
 * @param type   效果类型，例如 lifesteal / crit / armor_pierce
 * @param params 参数表，键自己定；没写的键用代码里的默认值
 */
public record AffixEffect(String type, Map<String, Double> params) {
    /**
     * 【类说明】效果定义。
     * <p>
     * {@code Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)} 表示「任意字符串键 → 小数」，
     * 对应 JSON 里的 {@code "params": {"ratio": 0.05}}；
     * {@code optionalFieldOf("params", Map.of())} 让只写 type 也能加载（走默认参数）。
     */
    public static final Codec<AffixEffect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("type").forGetter(AffixEffect::type),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)
                    .optionalFieldOf("params", Map.of())
                    .forGetter(AffixEffect::params)
    ).apply(instance, AffixEffect::new));

    /**
     * 读一个参数，没写就返回默认值。
     *
     * @param key      参数名（JSON 里的键）
     * @param fallback 数据包没写这个键时用的值
     */
    public double param(String key, double fallback) {
        return this.params.getOrDefault(key, fallback);
    }

    /** 这些键是「时长」（秒 / 刻），等级强化时不该被放大。 */
    private static final java.util.Set<String> DURATION_KEYS =
            java.util.Set.of("seconds", "ticks", "duration", "amplifier", "maxTargets");

    /**
     * 按词条等级放大数值型参数（3 级吸血 = 初始值的 2 倍）。
     * <p>
     * 只放大「比例 / 阈值 / 概率」这类无单位数值；时长与目标数保持原样，
     * 否则升一级就变成「着火 8 秒、连锁 6 个目标」，手感会失控。
     */
    public AffixEffect scaled(double factor) {
        java.util.Map<String, Double> scaledParams = new java.util.HashMap<>();
        this.params.forEach((key, value) ->
                scaledParams.put(key, DURATION_KEYS.contains(key) ? value : value * factor));
        return new AffixEffect(this.type, java.util.Map.copyOf(scaledParams));
    }
}
