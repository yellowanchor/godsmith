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
 * 关掉高级提示框（F3+H）里那段 {@code Item Tags:} 列表。
 * <p>
 * 为什么要在渲染阶段拦：这段内容不是 {@code ItemStack#getTooltipLines} 加的，
 * 也不在我们能控制的 {@code ItemTooltipEvent} 里，它是渲染前才拼进 tooltip 元素列表的，
 * 所以只能在 {@link RenderTooltipEvent.GatherComponents} 里把它连同后面的行一起裁掉。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class TooltipTagFilter {

    /** 这段列表的标题行，英文客户端是 "Item Tags:"，中文是「物品标签:」。 */
    private static final String HEADER_EN = "Item Tags:";
    private static final String HEADER_ZH = "物品标签";

    private TooltipTagFilter() {
    }

    @SubscribeEvent
    public static void onGatherComponents(RenderTooltipEvent.GatherComponents event) {
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        int headerIndex = -1;
        for (int i = 0; i < elements.size(); i++) {
            String line = plainText(elements.get(i));
            if (line == null) {
                continue;
            }
            if (line.startsWith(HEADER_EN) || line.startsWith(HEADER_ZH)) {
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

    /** 取出一个 tooltip 元素里的纯文本；不是文字元素（比如图片/物品堆）就返回 null。 */
    private static String plainText(Either<FormattedText, TooltipComponent> element) {
        FormattedText text = element.left().orElse(null);
        return text == null ? null : text.getString();
    }
}
