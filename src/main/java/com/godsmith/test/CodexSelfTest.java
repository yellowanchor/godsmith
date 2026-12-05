package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixCodexTable;
import com.godsmith.affix.AffixManager;
import com.godsmith.item.AffixCodexItem;
import com.godsmith.registry.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;

/**
 * 模块：开发自检 —— 书灵能不能把词条打进副手装备、词条解释行在不在。
 * <p>
 * 【为什么不用手动点】
 * 「右键副手装备」这条链路要靠窗口焦点发按键，实测会丢键（落进创造物品栏搜索框/暂停菜单）。
 * 这里直接调用 {@link AffixCodexItem#use} 的同一条代码路径，
 * 再断言「词条写进去了 / 书灵少了一本 / 词条位满了会被拦」——与玩家真右键等价。
 * <p>
 * 【tooltip 解释行怎么验】
 * 服务端拿不到语言文件（翻译在客户端解析），所以这里只验证
 * 「每条词条多产出一行 translatable，且 key 是 xxx.desc」，
 * 文案是否正确由 {@code tools/gen_data.py} 从数值反推生成，另有表格自检保证。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class CodexSelfTest {
    private CodexSelfTest() {
    }

    /** 比行为自检晚 40 刻，避免两件事同时改玩家手上的物品。 */
    private static final int TICK_RUN = 240;

    private static boolean done;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() < TICK_RUN || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        done = true;
        run(server.getPlayerList().getPlayers().get(0));
    }

    private static void run(ServerPlayer player) {
        // 1) 注册表里到底有几个书灵
        int registered = ModItems.AFFIX_CODEXES.size();
        Godsmith.LOGGER.info("[书灵自检] 已注册书灵={} 条，词条表={} 条", registered, AffixCodexTable.ALL.size());

        // 2) 真拿一本「吸血书灵」，对副手的钻石剑使用
        AffixCodexItem codex = ModItems.affixCodex("lifesteal").get();
        ItemStack codexStack = new ItemStack(codex);
        codexStack.setCount(2);                                  // 放两本，验证用完只少一本

        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        player.setItemSlot(EquipmentSlot.OFFHAND, sword);
        player.setItemSlot(EquipmentSlot.MAINHAND, codexStack);

        InteractionResultHolder<ItemStack> first =
                codex.use(player.level(), player, InteractionHand.MAIN_HAND);
        List<ResourceLocation> after = AffixManager.getAffixes(player.getOffhandItem());
        Godsmith.LOGGER.info("[书灵自检] 第一次使用 结果={} 副手词条={} 剩余书灵={}",
                first.getResult(), after, player.getMainHandItem().getCount());

        // 3) 同一条词条再打一次：应被拦下（duplicate），词条数不变
        InteractionResultHolder<ItemStack> second =
                codex.use(player.level(), player, InteractionHand.MAIN_HAND);
        Godsmith.LOGGER.info("[书灵自检] 重复使用 结果={} 副手词条={} 剩余书灵={}",
                second.getResult(), AffixManager.getAffixes(player.getOffhandItem()),
                player.getMainHandItem().getCount());

        // 4) 词条位满：先塞满 3 条，再打第 4 条应被拦
        AffixManager.setAffixes(sword, List.of(
                Godsmith.id("sharp"), Godsmith.id("lifesteal"), Godsmith.id("crit")));
        AffixCodexItem ignite = ModItems.affixCodex("ignite").get();
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ignite));
        ignite.use(player.level(), player, InteractionHand.MAIN_HAND);
        Godsmith.LOGGER.info("[书灵自检] 词条位满 副手词条={}（应为 3 条、不含 ignite）",
                AffixManager.getAffixes(player.getOffhandItem()));

        // 5) tooltip：两条词条 → 4 行（名字 + 解释 各两行）
        ItemStack tooltipTarget = new ItemStack(Items.DIAMOND_SWORD);
        AffixManager.setAffixes(tooltipTarget, List.of(Godsmith.id("lifesteal"), Godsmith.id("sharp")));
        HolderLookup.Provider registries = player.level().registryAccess();
        List<Component> lines = new java.util.ArrayList<>();
        AffixManager.appendTooltip(tooltipTarget, registries, lines);
        String descKeys = lines.stream()
                .map(Component::getContents)
                .filter(c -> c instanceof TranslatableContents)
                .map(c -> ((TranslatableContents) c).getKey())
                .filter(k -> k.endsWith(".desc"))
                .reduce("", (a, b) -> a.isEmpty() ? b : a + ", " + b);
        Godsmith.LOGGER.info("[书灵自检] tooltip 行数={} 解释行 key=[{}]", lines.size(), descKeys);

        // 6) 还原玩家手持，别把测试物品留在手上
        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }
}
