package com.godsmith.client;

import com.godsmith.Godsmith;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

import java.util.List;

/**
 * 关掉高级提示框（F3+H）里那段标签列表：{@code Item Tags:}、{@code Block Tags:}，以及中文本地化的「物品标签 / 方块标签」。
 * <p>
 * 为什么要在渲染阶段拦：这段内容不是 {@code ItemStack#getTooltipLines} 加的，
 * 也不在我们能控制的 {@code ItemTooltipEvent} 里，它是渲染前才拼进 tooltip 元素列表的，
 * 所以只能在 {@link RenderTooltipEvent.GatherComponents} 里把它连同后面的行一起裁掉。
 * <p>
 * 判定不写死「Item Tags:」一个词：原版对不同东西用的是不同标题（物品 / 方块 / 实体 / 流体），
 * 模组还可能自己再加，所以统一按「以 Tags: 结尾的短语」+「中文 XXX标签」两种形态识别。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class TooltipTagFilter {

    /** 标题行最长长度：标签标题都是短词（"Block Tags:"），超过这个长度的行不可能是标题。 */
    private static final int MAX_HEADER_LENGTH = 40;

    private TooltipTagFilter() {
    }

    @SubscribeEvent
    public static void onGatherComponents(RenderTooltipEvent.GatherComponents event) {
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        int headerIndex = -1;
        for (int i = 0; i < elements.size(); i++) {
            if (isTagHeader(plainText(elements.get(i)))) {
                headerIndex = i;
                break;
            }
        }
        if (headerIndex < 0) {
            return;
        }
        // 从列表末尾往回删到标题位置（含标题），剩下的就是玩家真正想看的内容
        while (elements.size() > headerIndex) {
            elements.remove(elements.size() - 1);
        }
    }

    /**
     * 是不是「标签列表」的标题行。
     * <p>
     * 认两种形态：英文 {@code xxx Tags:}（不区分大小写）与中文 {@code 物品标签} / {@code 方块标签}。
     * 缩进与末尾空白先裁掉，避免某些版本在标题前加空格导致漏判。
     */
    public static boolean isTagHeader(String raw) {
        if (raw == null) {
            return false;
        }
        String line = raw.strip();
        if (line.isEmpty() || line.length() > MAX_HEADER_LENGTH) {
            return false;
        }
        String lower = line.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith("tags:") || lower.endsWith("tags：")) {
            return true;
        }
        return line.startsWith("物品标签") || line.startsWith("方块标签")
                || line.startsWith("实体标签") || line.startsWith("流体标签");
    }

    /** 取出一个 tooltip 元素里的纯文本；不是文字元素（比如图片/物品堆）就返回 null。 */
    private static String plainText(Either<FormattedText, TooltipComponent> element) {
        FormattedText text = element.left().orElse(null);
        return text == null ? null : text.getString();
    }
}
