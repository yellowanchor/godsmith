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

    /**
     * 实体 id → 动画开始时刻（毫秒）。
     * <p>
     * 用真实时间而不是「剩余刻数」：刻回调依赖 ClientTickEvent 注册，万一没接上动画就会冻在第一帧；
     * 时间驱动不依赖任何回调，只要渲染时读一次就能算出进度。
     */
    private static final Map<Integer, Long> START_MS = new HashMap<>();

    /** 每刻的毫秒数（20 刻 = 1 秒）。 */
    private static final float MS_PER_TICK = 50.0F;

    /** 诊断日志节流。 */
    private static long LAST_LOG_MS = 0L;

    private HammerSwing() {
    }

    /** 收到服务端通知，开始播放。 */
    public static void start(int entityId) {
        long now = System.currentTimeMillis();
        START_MS.put(entityId, now);
    }

    /** 每个客户端刻推进一次；播放完自动移除。 */
    /** 清理已经播完的动画（渲染时也会自动清理，这里只是兜底）。 */
    public static void tick() {
        long now = System.currentTimeMillis();
        START_MS.entrySet().removeIf(entry -> (now - entry.getValue()) > LENGTH * MS_PER_TICK);
    }

    /** 这个实体现在是否在锤打。 */
    public static boolean isSwinging(Entity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        return strikeProgress(player) > -0.5F;
    }

    /**
     * 当前动画进度：0 = 举起最高，1 = 砸到最低。
     * <p>用剩余刻数反推已经过去的刻数，再按段映射。
     */
    public static float strikeProgress(Entity entity) {
        Long startMs = START_MS.get(entity.getId());
        if (startMs == null) {
            return -1.0F;
        }
        float elapsed = (System.currentTimeMillis() - startMs) / MS_PER_TICK;
        // 临时诊断：每次锤打只打一条，确认渲染侧真的读到了进度
        long nowMs = System.currentTimeMillis();
        if (nowMs - LAST_LOG_MS > 400L) {
            LAST_LOG_MS = nowMs;
            com.godsmith.Godsmith.LOGGER.info("[swing-progress] elapsed={} progress={}",
                    String.format("%.2f", elapsed), String.format("%.2f", elapsed));
        }
        if (elapsed > LENGTH) {
            START_MS.remove(entity.getId());
            return -1.0F;
        }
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
        START_MS.clear();
    }

    /** 当前渲染的玩家实体（客户端）。 */
    public static Entity lookup(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : mc.level.getEntity(entityId);
    }
}
