package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import com.godsmith.smith.ForgeAnvilService;
import com.godsmith.smith.SmithQuality;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 模块：开发自检 —— 铁砧结算（保底 + 上浮 + 成功率）是否符合设计。
 * <p>
 * 为什么要跑统计而不是看单次：上浮只有 5%/25% 两档，
 * 单次测试掷出什么都不能说明问题；跑 400 次看直方图才知道分布对不对。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class ForgeAnvilSelfTest {
    private ForgeAnvilSelfTest() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!TestMode.isAutoSelfTest()) {
            return;
        }
        var registries = event.getServer().registryAccess();
        RandomSource random = RandomSource.create(20251205L);

        // ① 钻石剑 + 无添加剂：保底=精良(FINE)，400 次应主要是 精良/史诗，偶尔传说
        report("钻石剑无添加剂", new ItemStack(Items.DIAMOND_SWORD), List.of(), registries, random);

        // ② 钻石剑 + 一片匹配添加剂（比主料更高档的下界合金坯）：保底 +1 = 史诗
        report("钻石剑+下界合金坯", new ItemStack(Items.DIAMOND_SWORD),
                List.of(new ItemStack(ModItems.NETHERITE_BILLET.get())), registries, random);

        // ③ 钻石剑 + 两片：保底 +2 = 传说（封顶），成功率提到 90+5
        report("钻石剑+2高档料", new ItemStack(Items.DIAMOND_SWORD),
                List.of(new ItemStack(ModItems.NETHERITE_BILLET.get()),
                        new ItemStack(ModItems.STARMETAL_INGOT.get())), registries, random);

        // ④ 错配：铁坯主料 + 蓝冰（无共通特性、档位更低）→ 不加保底且成功率 -10
        report("铁坯+蓝冰(错配)", new ItemStack(ModItems.IRON_BILLET.get()),
                List.of(new ItemStack(Items.BLUE_ICE)), registries, random);

        // ⑤ 山铜锭主料：材料档 传说 → 保底史诗，+2 匹配可到传说
        report("山铜锭+2匹配", new ItemStack(ModItems.ORICHALCUM_INGOT.get()),
                List.of(new ItemStack(ModItems.STARMETAL_INGOT.get()),
                        new ItemStack(ModItems.MITHRIL_INGOT.get())), registries, random);
    }

    /** 跑 400 次统计成败与品质分布。 */
    private static void report(String label, ItemStack main, List<ItemStack> additives,
                               net.minecraft.core.HolderLookup.Provider registries, RandomSource random) {
        int attempts = 400;
        int success = 0;
        Map<SmithQuality, Integer> histogram = new TreeMap<>();
        int chance = 0;
        for (int i = 0; i < attempts; i++) {
            ItemStack copy = main.copy();
            ForgeAnvilService.Result result = ForgeAnvilService.forge(copy, additives, random, registries);
            chance = result.chance();
            if (result.success()) {
                success++;
                histogram.merge(result.quality(), 1, Integer::sum);
            }
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<SmithQuality, Integer> entry : histogram.entrySet()) {
            parts.add(entry.getKey().cnName() + "=" + entry.getValue());
        }
        Godsmith.LOGGER.info("[铁砧自检] {} 成功率 {}%（期望 {}%）分布 {}", label, success / 4, chance, parts);
    }
}
