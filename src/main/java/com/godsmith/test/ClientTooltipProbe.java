package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 模块：开发自检（客户端）—— 词条解释行真的翻译出来了吗、颜色是不是深灰？
 * <p>
 * 【为什么必须在客户端验】
 * 服务端拿不到语言文件，{@code Component.getString()} 只会返回翻译键。
 * 只有客户端才有 Language 表，也只有在客户端才能读到 style 里真正的颜色值。
 * 这里在进游戏后第 100 个客户端 tick 打一次日志：
 * 「锋利」「攻击伤害 +2」「#555555」三样都在，才算 tooltip 达标。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class ClientTooltipProbe {
    private ClientTooltipProbe() {
    }

    private static final int TICK_RUN = 100;

    private static boolean done;

    /** 客户端自己数 tick：Minecraft 没有 getTickCount()，用本地计数器最省事。 */
    private static int ticks;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (++ticks < TICK_RUN) {
            return;
        }
        done = true;

        // 一把带「锋利（普通）+ 吸血（特殊）」的钻石剑：一条属性型、一条行为型
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        AffixManager.setAffixes(sword, List.of(Godsmith.id("sharp"), Godsmith.id("lifesteal")));
        AffixManager.refreshAttributes(sword, mc.level.registryAccess());

        List<Component> lines = new ArrayList<>();
        AffixManager.appendTooltip(sword, mc.level.registryAccess(), lines);
        for (Component line : lines) {
            // withColor(int) 存进 style，color 可能是 null（默认白），这里一起打出来
            Integer color = line.getStyle().getColor() == null ? null : line.getStyle().getColor().getValue();
            Godsmith.LOGGER.info("[客户端 tooltip] {} color={}", line.getString(),
                    color == null ? "默认" : String.format("#%06X", color));
        }

        // 书灵自身的 tooltip：应有三行（词条名 / 说明 / 用法），说明行必须是深灰 #555555
        ItemStack codex = new ItemStack(com.godsmith.registry.ModItems.affixCodex("lifesteal").get());
        List<Component> codexLines = new ArrayList<>();
        codex.getItem().appendHoverText(codex, net.minecraft.world.item.Item.TooltipContext.EMPTY,
                codexLines, net.minecraft.world.item.TooltipFlag.NORMAL);
        for (Component line : codexLines) {
            Integer color = line.getStyle().getColor() == null ? null : line.getStyle().getColor().getValue();
            Godsmith.LOGGER.info("[客户端 书灵] {} color={}", line.getString(),
                    color == null ? "默认" : String.format("#%06X", color));
        }
    }
}
