package com.godsmith.affix;

import java.util.List;

/**
 * 32 个书灵（每种词条一个）的注册表：词条 id + 稀有度。
 * <p>
 * 【为什么要有这张表】
 * 书灵是「物品」，物品必须在注册阶段就有确定的名字（id），不能等数据包加载完再生。
 * 数据包里的 32 条词条 JSON 是运行期才读的，所以这里保留一份「静态清单」，
 * 它只决定「注册哪个 id、用哪个稀有度的贴图」，具体数值仍然只由 JSON 决定。
 * <p>
 * 【改这里必须同步】{@code tools/gen_data.py} 里的 {@code AFFIXES}（生成词条 JSON 与贴图名），
 * 以及 {@code docs/内容清单.md} §四。三处不一致的典型症状：书灵存在但 tooltip 显示翻译键。
 */
public final class AffixCodexTable {

    /** 一条书灵登记：词条路径（不带命名空间）+ 稀有度。 */
    public record Entry(String path, AffixRarity rarity) {
    }

    /** 32 条，顺序与 {@code docs/内容清单.md} §四 的属性型/行为型分组一致。 */
    public static final List<Entry> ALL = List.of(
            // ---- 普通：基础数值 ----
            new Entry("sharp", AffixRarity.COMMON),
            new Entry("toughness", AffixRarity.COMMON),
            new Entry("swiftstrike", AffixRarity.COMMON),
            new Entry("sturdy", AffixRarity.COMMON),
            new Entry("keen", AffixRarity.COMMON),
            new Entry("lightfoot", AffixRarity.COMMON),
            // ---- 稀有：防护与功能 ----
            new Entry("warding", AffixRarity.RARE),
            new Entry("vitality", AffixRarity.RARE),
            new Entry("reach", AffixRarity.RARE),
            new Entry("steadfast", AffixRarity.RARE),
            new Entry("sure_grip", AffixRarity.RARE),
            // ---- 珍稀：战斗辅助 ----
            new Entry("accurate", AffixRarity.PRECIOUS),
            new Entry("bulwark", AffixRarity.PRECIOUS),
            new Entry("fleet", AffixRarity.PRECIOUS),
            new Entry("scavenger", AffixRarity.PRECIOUS),
            new Entry("tenacious", AffixRarity.PRECIOUS),
            // ---- 史诗 ----
            new Entry("swift", AffixRarity.EPIC),
            new Entry("luck", AffixRarity.EPIC),
            new Entry("juggernaut", AffixRarity.EPIC),
            new Entry("executioner", AffixRarity.EPIC),
            new Entry("tempered", AffixRarity.EPIC),
            // ---- 传说 ----
            new Entry("titan", AffixRarity.LEGENDARY),
            new Entry("colossus", AffixRarity.LEGENDARY),
            new Entry("tempest", AffixRarity.LEGENDARY),
            new Entry("ward_of_gods", AffixRarity.LEGENDARY),
            // ---- 特殊：行为型（只能靠书灵/掉落获得）----
            new Entry("lifesteal", AffixRarity.SPECIAL),
            new Entry("crit", AffixRarity.SPECIAL),
            new Entry("armor_pierce", AffixRarity.SPECIAL),
            new Entry("chain_lightning", AffixRarity.SPECIAL),
            new Entry("frostbite", AffixRarity.SPECIAL),
            new Entry("ignite", AffixRarity.SPECIAL),
            new Entry("execute", AffixRarity.SPECIAL)
    );

    private AffixCodexTable() {
    }
}
