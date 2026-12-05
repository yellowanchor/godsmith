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
 *   <li>0–6 刻：抬锤（右臂向后上方翻起，锤头举到肩后）；</li>
 *   <li>6–10 刻：落锤（用平方加速下砸，10 刻时最靠下）；</li>
 *   <li>10–20 刻：移锤复位（带回一点点回弹）。</li>
 * </ul>
 * 进度用「世界刻」而不是墙钟：渲染帧率与墙钟不同步时，按毫秒算会把抬锤的前几帧整段跳过，
 * 表现就是「手几乎没抬起来、只剩后面两个动作」。
 */
public final class HammerSwing {

    /** 一次锤打的总刻数（与强化台的冷却保持一致）。 */
    public static final int LENGTH = 20;

    /** 实体 id → 动画开始的世界刻。 */
    private static final Map<Integer, Long> START_TICK = new HashMap<>();

    /** 上一锤的起始刻，用来在客户端限速（同一秒内连点不重播动画）。 */
    private static long LAST_START_TICK = -100L;

    /** 诊断日志节流（临时，动画确认后删）。 */
    private static long LAST_LOG_MS = 0L;

    private HammerSwing() {
    }

    /**
     * 开始播放一次锤打。
     *
     * @return 是否真的起了动画（冷却期内重复点击会被忽略）
     */
    public static boolean start(int entityId) {
        long now = gameTime();
        if (now - LAST_START_TICK < LENGTH) {
            return false;
        }
        LAST_START_TICK = now;
        START_TICK.put(entityId, now);
        return true;
    }

    /** 每个客户端刻清理一次已播完的动画（渲染路径里也会清，这里只是兜底）。 */
    public static void tick() {
        long now = gameTime();
        START_TICK.entrySet().removeIf(entry -> now - entry.getValue() > LENGTH);
    }

    /** 这个实体现在是否在锤打。 */
    public static boolean isSwinging(Entity entity) {
        if (!(entity instanceof Player)) {
            return false;
        }
        Long startTick = START_TICK.get(entity.getId());
        return startTick != null && gameTime() - startTick <= LENGTH;
    }

    /**
     * 当前动作进度。
     *
     * @return -0.9…+0.45 的曲线值；-1.0 表示「不在播放」
     */
    public static float strikeProgress(Entity entity) {
        Long startTick = START_TICK.get(entity.getId());
        if (startTick == null) {
            return -1.0F;
        }
        float elapsed = gameTime() - startTick;
        if (elapsed > LENGTH) {
            START_TICK.remove(entity.getId());
            return -1.0F;
        }
        float value = valueOf(elapsed);
        long nowMs = System.currentTimeMillis();
        if (nowMs - LAST_LOG_MS > 400L) {
            LAST_LOG_MS = nowMs;
            com.godsmith.Godsmith.LOGGER.info("[swing-progress] elapsed={} progress={}",
                    String.format("%.2f", elapsed), String.format("%.2f", value));
        }
        return value;
    }

    /** 纯曲线：给定已过去的刻数，返回动作进度（负 = 抬起，正 = 砸下）。 */
    public static float valueOf(float elapsed) {
        if (elapsed <= 6.0F) {
            // 抬锤：0 → -0.9
            return -0.9F * Mth.sin(elapsed / 6.0F * (float) Math.PI * 0.5F);
        }
        if (elapsed <= 10.0F) {
            // 落锤：-0.9 → +0.45，t² 让末段更快
            float t = (elapsed - 6.0F) / 4.0F;
            return -0.9F + 1.35F * t * t;
        }
        // 复位：+0.45 线性回到 0，尾部一点回弹
        float t = Math.min(1.0F, (elapsed - 10.0F) / 10.0F);
        float base = 0.45F * (1.0F - t);
        return base * (1.0F - 0.18F * Mth.sin(t * (float) Math.PI));
    }

    /** 调试用：清空全部动画。 */
    public static void clear() {
        START_TICK.clear();
    }

    /** 当前客户端世界刻；没进世界时返回 0。 */
    private static long gameTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }
}
