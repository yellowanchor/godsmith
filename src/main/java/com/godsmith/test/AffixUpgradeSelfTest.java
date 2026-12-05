package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import com.godsmith.smith.SmithQuality;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 模块：开发自检 —— 词条强化（特殊词条 1→3 级）是否按设计工作。
 * <p>
 * 验四件事：
 * 1. 只有 SPECIAL 档能升，属性型（sharp）永远是 1 级；
 * 2. 1→2、2→3 的成功率大致符合 config（用 400 次统计，而不是看单次）；
 * 3. 升到 3 级后返回 MAXED，不会无限升；
 * 4. tooltip 名字行出现罗马数字（吸血 II / III）。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class AffixUpgradeSelfTest {
    private AffixUpgradeSelfTest() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!TestMode.isAutoSelfTest()) {
            return;
        }
        var registries = event.getServer().registryAccess();
        RandomSource random = RandomSource.create(20251205L);

        // ① 属性型词条不能强化
        ItemStack plain = new ItemStack(Items.DIAMOND_SWORD);
        AffixManager.setAffixes(plain, List.of(Godsmith.id("sharp")));
        AffixManager.refreshAttributes(plain, registries);
        AffixManager.UpgradeResult plainResult = AffixManager.upgradeSpecial(plain, registries, random);
        Godsmith.LOGGER.info("[强化自检] 属性型词条 sharp 的结果={}（应为 NO_TARGET）", plainResult);

        // ② 一条吸血升到 3 级，再升应返回 MAXED
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        AffixManager.setAffixes(sword, List.of(Godsmith.id("lifesteal")));
        AffixManager.refreshAttributes(sword, registries);
        for (int i = 0; i < 3; i++) {
            AffixManager.UpgradeResult result = AffixManager.upgradeSpecial(sword, registries, random);
            Godsmith.LOGGER.info("[强化自检] 第 {} 次强化 结果={} 当前等级={}",
                    i + 1, result, AffixManager.getAffixLevel(sword, Godsmith.id("lifesteal")));
        }
        Godsmith.LOGGER.info("[强化自检] 3 级后再升={}（应为 MAXED）",
                AffixManager.upgradeSpecial(sword, registries, random));

        // ③ 成功率统计：1→2 与 2→3 各 400 次
        int[] success = new int[2];
        for (int round = 0; round < 400; round++) {
            ItemStack test = new ItemStack(Items.DIAMOND_SWORD);
            AffixManager.setAffixes(test, List.of(Godsmith.id("lifesteal")));
            if (AffixManager.upgradeSpecial(test, registries, random) == AffixManager.UpgradeResult.SUCCESS) {
                success[0]++;
                if (AffixManager.upgradeSpecial(test, registries, random) == AffixManager.UpgradeResult.SUCCESS) {
                    success[1]++;
                }
            }
        }
        Godsmith.LOGGER.info("[强化自检] 400 次统计：1→2 成功 {} 次（config {}%），2→3 成功 {} 次（config {}%）",
                success[0], com.godsmith.config.GodsmithConfig.AFFIX_UPGRADE_CHANCE_1.get(),
                success[1], com.godsmith.config.GodsmithConfig.AFFIX_UPGRADE_CHANCE_2.get());

        // ④ tooltip 名字行带罗马数字
        List<Component> lines = new ArrayList<>();
        AffixManager.appendTooltip(sword, registries, lines);
        for (Component line : lines) {
            Godsmith.LOGGER.info("[强化自检] tooltip: {}", line.getString());
        }
        Godsmith.LOGGER.info("[强化自检] 品质推导={}（物品只是钻石剑，用于对照）", SmithQuality.of(sword));
        Godsmith.LOGGER.info("[强化自检] 是否带等级组件={}", sword.has(com.godsmith.registry.ModDataComponents.AFFIX_LEVELS.get()));
        Godsmith.LOGGER.info("[强化自检] 名字组件={}", sword.get(DataComponents.CUSTOM_NAME) == null ? "无" : "有");
    }
}
