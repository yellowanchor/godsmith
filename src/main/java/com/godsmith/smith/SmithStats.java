package com.godsmith.smith;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 模块：锻造师体系 —— 玩家的锻造记录。
 * <p>
 * 为什么放「附件（Attachment）」而不是物品栏里的物品：
 * 这些数据属于玩家而不是属于某件装备，死亡、换维度、下线都应该跟着人走；
 * NeoForge 的 attachment 天生支持「随玩家存档 + 可选跨死亡保留」。
 * <p>
 * 为什么是 record：每次修改都产生一个新实例，
 * 写回时是一次原子替换，不会出现「加了一半点经验」的中间状态。
 * 修改一律走 {@link SmithService}，不要在别处直接 new。
 */
public record SmithStats(int equipmentForged, int materialForged,
                         int enhanceTotal, int enhanceSuccess, int enhanceFail,
                         int exp, boolean hammerGranted) {

    /** 初始值：全 0，且还没领过锻造锤。 */
    public static final SmithStats EMPTY = new SmithStats(0, 0, 0, 0, 0, 0, false);

    public static final Codec<SmithStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("equipment_forged", 0).forGetter(SmithStats::equipmentForged),
            Codec.INT.optionalFieldOf("material_forged", 0).forGetter(SmithStats::materialForged),
            Codec.INT.optionalFieldOf("enhance_total", 0).forGetter(SmithStats::enhanceTotal),
            Codec.INT.optionalFieldOf("enhance_success", 0).forGetter(SmithStats::enhanceSuccess),
            Codec.INT.optionalFieldOf("enhance_fail", 0).forGetter(SmithStats::enhanceFail),
            Codec.INT.optionalFieldOf("exp", 0).forGetter(SmithStats::exp),
            Codec.BOOL.optionalFieldOf("hammer_granted", false).forGetter(SmithStats::hammerGranted)
    ).apply(instance, SmithStats::new));

    public SmithRank rank() {
        return SmithRank.rankFor(this.exp);
    }

    /* ------------------------------------------------------------------
     * 下面全是「产生新实例」的纯函数：不修改 this，方便在事件里比较前后差异。
     * 每个方法都保留原有字段，只改关心的那一个 —— 漏字段会导致统计被清零，
     * 所以统一用这个私有构造助手收口。
     * ------------------------------------------------------------------ */

    private SmithStats copy(int equipment, int material, int total, int success, int fail,
                            int newExp, boolean hammer) {
        return new SmithStats(equipment, material, total, success, fail,
                Math.min(SmithRank.MAX_EXP, Math.max(0, newExp)), hammer);
    }

    public SmithStats withExp(int delta) {
        return copy(this.equipmentForged, this.materialForged, this.enhanceTotal,
                this.enhanceSuccess, this.enhanceFail, this.exp + Math.max(0, delta), this.hammerGranted);
    }

    public SmithStats withEquipmentForged(int count, int expGain) {
        return copy(this.equipmentForged + count, this.materialForged, this.enhanceTotal,
                this.enhanceSuccess, this.enhanceFail, this.exp + Math.max(0, expGain), this.hammerGranted);
    }

    public SmithStats withMaterialForged(int count, int expGain) {
        return copy(this.equipmentForged, this.materialForged + count, this.enhanceTotal,
                this.enhanceSuccess, this.enhanceFail, this.exp + Math.max(0, expGain), this.hammerGranted);
    }

    /** 记一次强化：总数 +1，成功或失败各自 +1，并按装备品质加经验。 */
    public SmithStats withEnhance(boolean success, int expGain) {
        return copy(this.equipmentForged, this.materialForged, this.enhanceTotal + 1,
                this.enhanceSuccess + (success ? 1 : 0), this.enhanceFail + (success ? 0 : 1),
                this.exp + Math.max(0, expGain), this.hammerGranted);
    }

    /** 标记「已经发过锻造锤」，保证每个玩家一生只有一把。 */
    public SmithStats withHammerGranted() {
        return copy(this.equipmentForged, this.materialForged, this.enhanceTotal,
                this.enhanceSuccess, this.enhanceFail, this.exp, true);
    }

    /** 打包成 int 数组发给客户端（顺序必须与 {@code SmithStatsPayload} 一致）。 */
    public int[] pack() {
        return new int[]{this.equipmentForged, this.materialForged, this.enhanceTotal,
                this.enhanceSuccess, this.enhanceFail, this.exp, this.hammerGranted ? 1 : 0};
    }
}
