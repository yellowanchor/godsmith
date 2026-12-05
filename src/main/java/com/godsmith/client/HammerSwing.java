package com.godsmith.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * 锻造锤「锤打」动画的客户端状态机。
 * <p>
 * 一次完整锤打 20 刻（1 秒），分三段：
 * <ul>
 *   <li>0–6 刻：抬锤（手臂抬起、锤头向后上举）；</li>
 *   <li>6–10 刻：落锤（快速下砸，10 刻时最靠下）；</li>
 *   <li>10–20 刻：移锤复位（带回一点点回弹）。</li>
 * </ul>
 * 关键帧数值来自 {@code art/hammer_swing.bbmodel}，两边保持一致；
 * 这里只存剩余刻数，渲染时按进度插值，不占用实体数据。
 */
public final class HammerSwing {

    /** 一次锤打的总刻数。 */
    public static final int LENGTH = 20;

    /** 实体 id → 剩余刻数。 */
    private static final Map<Integer, Integer> TICKS = new HashMap<>();

    private HammerSwing() {
    }

    /** 收到服务端通知，开始播放。 */
    public static void start(int entityId) {
        com.godsmith.Godsmith.LOGGER.info("[swing] 客户端收到播放请求 entityId={}", entityId);
        TICKS.put(entityId, LENGTH);
    }

    /** 每个客户端刻推进一次；播放完自动移除。 */
    public static void tick() {
        if (TICKS.isEmpty()) {
            return;
        }
        TICKS.entrySet().removeIf(entry -> {
            int left = entry.getValue() - 1;
            entry.setValue(left);
            return left <= 0;
        });
    }

    /** 这个实体现在是否在锤打。 */
    public static boolean isSwinging(Entity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        // 第一人称的本地玩家不靠 id 判断，直接看服务端有没有发过（本地玩家也会收到同一条包）
        return TICKS.containsKey(player.getId());
    }

    /**
     * 当前动画进度：0 = 举起最高，1 = 砸到最低。
     * <p>用剩余刻数反推已经过去的刻数，再按段映射。
     */
    public static float strikeProgress(Entity entity) {
        Integer left = TICKS.get(entity.getId());
        if (left == null) {
            return -1.0F;
        }
        float elapsed = (float) (LENGTH - left);
        if (elapsed <= 6.0F) {
            // 抬锤：0 → 1
            return -0.9F * Mth.sin(elapsed / 6.0F * (float) Math.PI * 0.5F);
        }
        if (elapsed <= 10.0F) {
            // 落锤：从最高一路砸到最低，用平方加速表现「砸」的力度
            float t = (elapsed - 6.0F) / 4.0F;
            return -0.9F + 1.35F * t * t;
        }
        // 复位：线性回到 0，尾部加一点回弹
        float t = (elapsed - 10.0F) / 10.0F;
        float base = 0.45F * (1.0F - t);
        return base * (1.0F - 0.18F * Mth.sin(t * (float) Math.PI));
    }

    /** 调试用：清空全部动画。 */
    public static void clear() {
        TICKS.clear();
    }

    /** 当前渲染的玩家实体（客户端）。 */
    public static Entity lookup(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : mc.level.getEntity(entityId);
    }
}
