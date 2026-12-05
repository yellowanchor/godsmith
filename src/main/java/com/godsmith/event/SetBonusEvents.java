package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.smith.SetBonusService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 模块：事件 —— 匠心套装共鸣的挂载点。
 * <p>
 * 只做三件事：
 * <ol>
 *   <li>每 10 tick 让 {@link SetBonusService} 重算一遍套装效果（穿脱装备、手持武器变化都会体现在下一次重算里）；</li>
 *   <li>第一档的「免疫摔落伤害」——摔落伤害是 LivingFallEvent，必须在事件里拦，属性没法表达；</li>
 *   <li>重生 / 换维度后立刻重算一次（能力面板 abilities 会跟着玩家对象走，重算一次最保险）。</li>
 * </ol>
 * 注意：只在服务端算。客户端拿不到标签判定结果，也不需要——效果与能力都会由服务端同步下去。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class SetBonusEvents {

    private SetBonusEvents() {
    }

    /**
     * 每 10 tick 重算一次。
     * <p>
     * 为什么不用「装备变化事件」：穿装备走的是背包槽位赋值，原版没有统一事件；
     * 再加上死亡重生、跨维度、被别的模组清背包等情况，按 tick 重算最不容易漏。
     * 一次重算是 4 次物品 tag 查询 + 2 次手持判定，开销可以忽略。
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        // 客户端也发这个事件，但套装逻辑只在服务端跑（避免双份效果、双份属性）
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (player.tickCount % SetBonusService.REFRESH_INTERVAL != 0) {
            return;
        }
        SetBonusService.refresh(player);
    }

    /**
     * 摔落免疫：第一档「匠心·躯」就给。
     * <p>
     * 这里用 cancel 而不是把距离设成 0：原版摔落还会算「落地音效/粒子/摔落伤害倍率」，
     * 直接取消整次摔落最干净。只有玩家会触发套装判定，其它生物照常受伤。
     */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SetBonusService.isFallImmune(player)) {
            event.setCanceled(true);
        }
    }

    /** 死亡重生（Clone）：新玩家对象的能力面板是新的，立刻重算一次，避免重生后还能飞/掉血上限错乱。 */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SetBonusService.refresh(player);
        }
    }

    /** 换维度：能力面板会重置，同样立刻重算。 */
    @SubscribeEvent
    public static void onChangedDimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SetBonusService.refresh(player);
        }
    }

    /**
     * 退出登录时把飞行能力收掉。
     * <p>
     * 不这么做的话，玩家穿着套装飞行时下线，下次进来 abilities 里还留着 mayfly，
     * 一旦换了套装备，客户端会在若干 tick 内处于「能飞」的假状态。
     */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        if (player instanceof ServerPlayer sp && !sp.isCreative() && !sp.isSpectator()) {
            var abilities = sp.getAbilities();
            if (abilities.mayfly) {
                abilities.mayfly = false;
                abilities.flying = false;
                // 玩家已经下线，这里只需要改数据，不需要 onUpdateAbilities 同步
            }
        }
    }
}
