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

    private TableHintOverlay() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            return;
        }
        // 每 5 刻刷新一次就够，既不闪烁也不浪费
        if (mc.level.getGameTime() % 5L != 0L) {
            return;
        }

        HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit)) {
            return;
        }
        if (!(mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof EnhancementTableBlockEntity table)) {
            return;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(blockHit.getBlockPos())) > MAX_DISTANCE_SQR) {
            return;
        }

        mc.gui.setOverlayMessage(hintFor(table), false);
    }

    /** 根据台面上现有的东西，给出下一步提示。 */
    private static Component hintFor(EnhancementTableBlockEntity table) {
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
