package com.godsmith.test;

import com.godsmith.Godsmith;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/**
 * 客户端探针：材料 tooltip 的三行能不能真的翻译出来。
 * <p>
 * 为什么不靠「截图看 tooltip」：截图要鼠标悬停、窗口有焦点，自动化不稳；
 * 这里直接调 tooltip 用的同一个方法，把三行的「翻译后字符串」打出来——
 * 只要不等于翻译键、且长度合理，就说明 lang 词条真的加载了。
 * <p>
 * 日志仍走 ASCII 前缀 {@code [M2A]}：日志文件里的中文会被控制台编码替换成 U+FFFD。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class MaterialTooltipProbe {

    private static int ticks;
    private static boolean done;

    private MaterialTooltipProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        if (++ticks < 120) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        done = true;
        try {
            ItemStack iron = new ItemStack(Items.IRON_INGOT);
            List<Component> lines = com.godsmith.event.ModEvents.materialPanel(
                    minecraft.player.registryAccess(), iron);
            Godsmith.LOGGER.info("[M2A] tooltip lines={} tierResolved={} descResolved={}",
                    lines.size(),
                    lines.isEmpty() ? false : !lines.get(0).getString().equals("tooltip.godsmith.material.tier"),
                    lines.size() < 3 ? false : !lines.get(2).getString().startsWith("material.godsmith."));
            // 标签过滤谓词：F3+H 下的 "Item Tags:" / "Block Tags:" / 中文「方块标签」都要认成标题，
            // 普通说明文字（比如我们的「特性：…」）不能被误判掉
            Godsmith.LOGGER.info("[M2A] tag-filter item={} block={} zh={} entity={} lore={}",
                    com.godsmith.client.TooltipTagFilter.isTagHeader("Item Tags:"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("Block Tags:"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("方块标签"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("Entity Tags:"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("特性：可渗碳"));
            ItemStack stone = new ItemStack(Items.STONE);
            Godsmith.LOGGER.info("[M2A] tooltip stone lines={}",
                    com.godsmith.event.ModEvents.materialPanel(
                            minecraft.player.registryAccess(), stone).size());
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M2A] tooltip probe crashed", t);
        }
    }
}
