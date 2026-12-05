package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.affix.Affix;
import com.godsmith.affix.AffixManager;
import com.godsmith.affix.AffixRarity;
import com.godsmith.smith.SmithQuality;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * 模块：开发自检 —— 词条第二部（六档 + 条数按品质 + 特殊档不进掷骰池）。
 * <p>
 * 为什么放在 ServerStartedEvent（数据包已经加载、但没有玩家参与）：
 * 词条注册表只有服务端启动后才完整，这里抽查的是「真实注册表 + 真实掷骰逻辑」，
 * 比聊天命令可靠（命令要靠窗口焦点，实测会丢键）。
 * <p>
 * 检查内容：
 * <ol>
 *   <li>注册表总数与六档分布（确认 32 条都加载了、没有静默丢失）；</li>
 *   <li>同品质抽 200 次，条数是否落在该品质的区间里（普通=1、精良=2、传说=3）；</li>
 *   <li>200 次掷骰里是否出现了 special 档（默认必须为 0，否则说明过滤失效）。</li>
 * </ol>
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class AffixSelfTest {
    private AffixSelfTest() {
    }

    /** 每个品质抽多少次（200 次足够看出区间与 special 泄漏）。 */
    private static final int SAMPLES = 200;

    /** 只跑一次：数据包重载不重复刷日志。 */
    private static boolean done;

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        done = true;
        ServerLevel level = event.getServer().overworld();
        RandomSource random = level.getRandom();

        // ---------- 1) 注册表总量与六档分布 ----------
        Map<AffixRarity, Integer> byRarity = new EnumMap<>(AffixRarity.class);
        int total = 0;
        for (Holder.Reference<Affix> holder : level.registryAccess()
                .lookupOrThrow(AffixManager.REGISTRY_KEY).listElements().toList()) {
            byRarity.merge(holder.value().rarity(), 1, Integer::sum);
            total++;
        }
        Godsmith.LOGGER.info("[词条自检] 注册表总量={} 分布={}", total, byRarity);
        if (total < 32) {
            Godsmith.LOGGER.warn("[词条自检] 词条数量偏少（期望 32），检查 data/godsmith/godsmith/affix/ 是否漏写");
        }

        // ---------- 2) 条数按品质走 ----------
        // 用三档代表性物品：木剑=普通(1 条)、钻石剑=精良(2 条)、下界合金剑=史诗(2~3 条)
        // 档位来自 SmithQuality.of 的「稀有度 + 原版材质」推导，日志里会打印实际档位便于核对
        checkCount("木剑(普通)", new ItemStack(Items.WOODEN_SWORD), 1, 1, random, level);
        checkCount("钻石剑(精良)", new ItemStack(Items.DIAMOND_SWORD), 2, 2, random, level);
        checkCount("下界合金剑(史诗)", new ItemStack(Items.NETHERITE_SWORD), 2, 3, random, level);

        // ---------- 3) special 是否泄漏进掷骰池 ----------
        int specialHits = 0;
        for (int i = 0; i < SAMPLES; i++) {
            ItemStack probe = new ItemStack(Items.DIAMOND_SWORD);
            AffixManager.applyInitialAffixes(probe, level.registryAccess(), random);
            for (var id : AffixManager.getAffixes(probe)) {
                Affix affix = level.registryAccess().lookupOrThrow(AffixManager.REGISTRY_KEY)
                        .get(net.minecraft.resources.ResourceKey.create(AffixManager.REGISTRY_KEY, id))
                        .map(Holder.Reference::value).orElse(null);
                if (affix != null && affix.rarity() == AffixRarity.SPECIAL) {
                    specialHits++;
                }
            }
        }
        Godsmith.LOGGER.info("[词条自检] 特殊档泄漏检查：{} 次掷骰命中 special {} 次（期望 0）", SAMPLES, specialHits);
    }

    /**
     * 抽 SAMPLES 次，统计实际条数分布，并和该品质的期望区间对比。
     *
     * @param label  日志标签
     * @param sample 每次抽词条用的新物品（必须是可附词条的）
     * @param min    期望最少几条
     * @param max    期望最多几条
     */
    private static void checkCount(String label, ItemStack sample, int min, int max, RandomSource random, ServerLevel level) {
        Map<Integer, Integer> histogram = new java.util.TreeMap<>();
        for (int i = 0; i < SAMPLES; i++) {
            ItemStack probe = sample.copy();
            probe.setCount(1);
            AffixManager.applyInitialAffixes(probe, level.registryAccess(), random);
            histogram.merge(AffixManager.getAffixes(probe).size(), 1, Integer::sum);
        }
        boolean ok = histogram.keySet().stream().allMatch(n -> n >= min && n <= max);
        String quality = SmithQuality.of(sample).name();
        Godsmith.LOGGER.info("[词条自检] {} 品质={} 条数分布={} 期望[{}~{}] {}",
                label, quality, histogram, min, max, ok ? "OK" : "不符合预期");
    }
}
