package com.godsmith.client;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 准星下方的「下一步该做什么」提示。
 * <p>
 * 强化台已经完全改成交互式（没有界面），所以玩家盯着它的时候必须在准星下面说清楚：
 * 现在缺装备、缺强化石，还是可以直接抡锤子了。
 * <p>
 * 只做客户端：每 5 刻检查一次视线命中的方块是不是强化台，是就写一条 actionbar 文本。
 * 不写服务端是因为这个提示纯属表现层，没必要占用同步带宽。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class TableHintOverlay {
    /** 玩家离方块最远多少格还显示提示（原版交互距离约 4.5 格）。 */
    private static final double MAX_DISTANCE_SQR = 5.0D * 5.0D;

    /** 当前 actionbar 上那条提示是不是我们写的（不是就别去清别人的）。 */
    private static boolean thisHintVisible;

    private TableHintOverlay() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            return;
        }
        EnhancementTableBlockEntity table = lookingAt(mc, player);
        if (table == null) {
            // 准星一离开就立刻清掉：actionbar 默认会挂 60 刻，不清就会一直留在屏幕上
            if (thisHintVisible) {
                mc.gui.setOverlayMessage(Component.empty(), false);
                thisHintVisible = false;
            }
            return;
        }
        Component hint = hintFor(table);
        if (hint == null) {
            // 蓄力期（第 5 锤已落下、等结算）不显示任何提示，并把自己写过的那条清掉
            if (thisHintVisible) {
                mc.gui.setOverlayMessage(Component.empty(), false);
                thisHintVisible = false;
            }
            return;
        }
        mc.gui.setOverlayMessage(hint, false);
        thisHintVisible = true;
    }

    /** 视线命中强化台且在交互距离内时返回它，否则 null。 */
    private static EnhancementTableBlockEntity lookingAt(Minecraft mc, Player player) {
        HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit)) {
            return null;
        }
        if (!(mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof EnhancementTableBlockEntity table)) {
            return null;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(blockHit.getBlockPos())) > MAX_DISTANCE_SQR) {
            return null;
        }
        return table;
    }

    /** 根据台面上现有的东西，给出下一步提示。 */
    private static Component hintFor(EnhancementTableBlockEntity table) {
        if (table.isBusy()) {
            // 第 5 锤已落下、正在等结算：这一段不显示任何提示，避免「正在强化中」刷屏
            return null;
        }
        boolean hasEquipment = !table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT).isEmpty();
        boolean hasStone = !table.getItem(EnhancementTableBlockEntity.SLOT_STONE).isEmpty();

        if (!hasEquipment) {
            return Component.translatable("hint.godsmith.need_equipment").withStyle(ChatFormatting.GRAY);
        }
        if (!hasStone) {
            return Component.translatable("hint.godsmith.need_stone").withStyle(ChatFormatting.GRAY);
        }
        int hits = table.getHits();
        if (hits <= 0) {
            return Component.translatable("hint.godsmith.ready").withStyle(ChatFormatting.AQUA);
        }
        return Component.translatable("hint.godsmith.progress",
                EnhancementTableBlockEntity.HITS_REQUIRED - hits).withStyle(ChatFormatting.AQUA);
    }
}
