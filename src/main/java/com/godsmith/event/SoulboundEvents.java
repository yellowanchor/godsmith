package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.item.ForgingHammerItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.UUID;

/**
 * 灵魂绑定：绑定的锻造锤永远不会离开主人。
 * <p>
 * 实现方式选的是「拦掉落物」而不是「死亡时改背包」：
 * <ul>
 *   <li>玩家死亡、主动丢出（Q）、被漏斗/发射器吐出，最终都会生成 {@link ItemEntity}，
 *       在这一层拦一次就覆盖了全部情况；</li>
 *   <li>如果在 {@code LivingDeathEvent} 里改背包，还得应付「死亡不掉落」规则、
 *       以及后来才被丢出的场景，反而更容易漏。</li>
 * </ul>
 * 拦截后直接把物品塞回主人背包；主人不在线就让它原地躺着（重新上线后仍可拾取）。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class SoulboundEvents {
    private SoulboundEvents() {
    }

    @SubscribeEvent
    public static void onItemEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof ItemEntity itemEntity)) {
            return;
        }
        ItemStack stack = itemEntity.getItem();
        if (!(stack.getItem() instanceof ForgingHammerItem)) {
            return;
        }
        UUID owner = ForgingHammerItem.ownerOf(stack);
        if (owner == null) {
            return;
        }
        ServerPlayer player = event.getLevel().getServer() == null
                ? null
                : event.getLevel().getServer().getPlayerList().getPlayer(owner);
        if (player == null) {
            // 主人不在线：留在原地，等它回来捡
            return;
        }
        // 取消这次生成，把锤子直接放回背包；背包满了就丢在玩家脚下
        event.setCanceled(true);
        ItemStack copy = stack.copy();
        if (!player.getInventory().add(copy)) {
            player.drop(copy, false);
        }
        player.containerMenu.broadcastChanges();
        Godsmith.LOGGER.debug("[soulbound] 锻造锤已回到 {} 的背包", player.getGameProfile().getName());
    }
}
