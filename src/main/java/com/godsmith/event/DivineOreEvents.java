package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 模块：天地造物矿的掉落物行为（目前是掌中星辰的「悬浮不落」）。
 * <p>
 * 设计意图（docs/内容清单.md §二·A4）：星辰矿长在末地外岛的高处，掉落物如果正常下落
 * 会直接掉进虚空消失——玩家挖到也拿不到。所以掌中星辰一旦作为掉落物存在，
 * 就关掉重力、缓慢上浮并悬停在固定高度，让玩家能捡到。
 * <p>
 * 实现要点：
 * <ul>
 *   <li>只处理 {@link ItemEntity} 且物品是掌中星辰；每刻都要检查（玩家丢出的也一样）；</li>
 *   <li>上浮速度写死很小（0.02）并在 120 格高度以上停止，避免物品一路飘到世界顶被删；</li>
 *   <li>服务端判定 + 客户端由实体同步跟进，不在客户端改物理，避免两边位置打架。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class DivineOreEvents {

    private DivineOreEvents() {
    }

    /** 悬停高度：末地外岛地表大约 50~80，悬到 120 足够玩家看见又不会撞世界顶。 */
    private static final double HOVER_Y = 120.0D;

    private static boolean isPalmStar(ItemEntity item) {
        return item.getItem().is(ModItems.PALM_STAR.get());
    }

    /** 实体一进世界就关重力：否则从掉落那一刻起就开始往下掉，玩家来不及捡。 */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity item)) {
            return;
        }
        if (isPalmStar(item) && !item.isNoGravity()) {
            item.setNoGravity(true);
        }
    }

    /**
     * 每刻缓慢上浮。用 {@link EntityTickEvent.Post} 而不是自定义实体：
     * 掉落物是原版 {@link ItemEntity}，没必要为了一个行为新增实体类型。
     */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || item.level().isClientSide()) {
            return;
        }
        if (!isPalmStar(item)) {
            return;
        }
        if (!item.isNoGravity()) {
            item.setNoGravity(true);
        }
        if (item.getY() >= HOVER_Y) {
            return; // 到高度就悬停，别一路飘到世界顶
        }
        var motion = item.getDeltaMovement();
        // 只补一个很小的向上速度，并限制上限：堆叠/被推动时不会越飘越快
        double up = Math.min(motion.y + 0.02D, 0.08D);
        item.setDeltaMovement(motion.x * 0.9D, up, motion.z * 0.9D);
    }
}
