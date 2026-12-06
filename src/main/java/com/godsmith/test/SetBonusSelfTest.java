package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import com.godsmith.smith.SetBonusService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 模块：开发自检 —— 套装共鸣按固定刻度自动跑一遍，把真实状态写进日志。
 * <p>
 * 为什么不用聊天命令：命令要靠窗口焦点，自动化时焦点经常被别的窗口抢走（实测两次都丢键）。
 * 这里的做法是「服务端 tick 走到某个刻度就顺手做一步」，日志里的每一行都是
 * 玩家真实的属性 / 能力 / 药水状态，等于把 in-game 验证固化成可重跑的脚本。
 * <p>
 * 检查顺序（刻度）：穿装备 → 等 5 秒看效果是否被 tick 维持 → 摘胸甲 → 等 3 秒看是否收回
 * → 扣血看回血 → 恢复创造模式。只在 {@link TestMode#isEnabled()} 为真时运行。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class SetBonusSelfTest {
    private SetBonusSelfTest() {
    }

    /** 各检查点刻度（20 刻 = 1 秒）。 */
    private static final int TICK_EQUIP = 120;    // 穿装备
    private static final int TICK_STABLE = 220;   // 5 秒后：效果应被 tick 维持
    private static final int TICK_STRIP = 320;    // 摘胸甲
    private static final int TICK_AFTER_STRIP = 400;  // 4 秒后：效果与飞行应收回
    private static final int TICK_HURT = 460;     // 扣血，测回血
    private static final int TICK_HEALED = 560;   // 5 秒后：血应回上来
    private static final int TICK_RESTORE = 620;  // 恢复创造模式

    /** 流程走到第几步；0 = 未开始。 */
    private static int step;
    /** 自检开始前的原状态：结束时要一模一样还原，否则玩家会莫名其妙变成创造模式、穿着测试装备。 */
    private static GameType previousMode = GameType.SURVIVAL;
    private static final EquipmentSlot[] TOUCHED = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    private static final ItemStack[] SNAPSHOT = new ItemStack[TOUCHED.length];

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!TestMode.isAutoSelfTest()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        int tick = server.getTickCount();

        if (step < 1 && tick >= TICK_EQUIP) {
            step = 1;
            // 先记下原样：模式 + 五格装备，结束时逐格放回（用户 2026-12-06 反馈「进游戏身上自动穿套装」）
            previousMode = player.gameMode.getGameModeForPlayer();
            for (int i = 0; i < TOUCHED.length; i++) {
                SNAPSHOT[i] = player.getItemBySlot(TOUCHED[i]).copy();
            }
            // 切到生存：创造模式本来就能飞，测不出「共鸣给的飞行」
            player.setGameMode(GameType.SURVIVAL);
            player.setHealth(player.getMaxHealth());
            equipMasterwork(player);
            SetBonusService.refresh(player);
            Godsmith.LOGGER.info("[套装自检] ① 生存模式穿上五件 → {}", describe(player));
        } else if (step < 2 && tick >= TICK_STABLE) {
            step = 2;
            Godsmith.LOGGER.info("[套装自检] ② 5 秒后（应由 tick 维持）→ {}", describe(player));
        } else if (step < 3 && tick >= TICK_STRIP) {
            step = 3;
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            Godsmith.LOGGER.info("[套装自检] ③ 摘下胸甲 → {}", describe(player));
        } else if (step < 4 && tick >= TICK_AFTER_STRIP) {
            step = 4;
            Godsmith.LOGGER.info("[套装自检] ④ 摘下 4 秒后（飞行/效果应收回）→ {}", describe(player));
        } else if (step < 5 && tick >= TICK_HURT) {
            step = 5;
            // 扣 6 点血：接下来该由「生命恢复 + 地脉护腿被动」慢慢回上来
            player.setHealth(player.getMaxHealth() - 6.0F);
            Godsmith.LOGGER.info("[套装自检] ⑤ 扣掉 6 点血 → {}", describe(player));
        } else if (step < 6 && tick >= TICK_HEALED) {
            step = 6;
            Godsmith.LOGGER.info("[套装自检] ⑥ 5 秒后（应回血）→ {}", describe(player));
        } else if (step < 7 && tick >= TICK_RESTORE) {
            step = 7;
            for (int i = 0; i < TOUCHED.length; i++) {
                player.setItemSlot(TOUCHED[i], SNAPSHOT[i] == null ? ItemStack.EMPTY : SNAPSHOT[i]);
            }
            player.setGameMode(previousMode);
            player.setHealth(player.getMaxHealth());
            SetBonusService.refresh(player);
            Godsmith.LOGGER.info("[套装自检] ⑦ 还原装备与模式（{}），自检结束 → {}",
                    previousMode, describe(player));
        }
    }

    /** 给玩家穿上四件护甲 + 把匠心·山岳放主手。 */
    private static void equipMasterwork(ServerPlayer player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.MASTERWORK_EVERFROST.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MASTERWORK_EMBERHEART.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.MASTERWORK_EARTHROOT.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.MASTERWORK_WINDSTRIDE.get()));
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.MASTERWORK_MOUNTAIN.get()));
    }

    /**
     * 把「判定用的真实状态」拼成一行。
     * 生命加成会把 MAX_HEALTH 上每个 modifier 都列出来，方便排查「摘了装备血量没回落」。
     */
    private static String describe(ServerPlayer player) {
        StringBuilder modifiers = new StringBuilder();
        var maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            for (var modifier : maxHealth.getModifiers()) {
                modifiers.append(modifier.id()).append('=').append(modifier.amount()).append(' ');
            }
        }
        return "档位=" + SetBonusService.tierOf(player)
                + " 模式=" + player.gameMode.getGameModeForPlayer()
                + " 生命加成[" + modifiers.toString().trim() + "]"
                + " 护甲=" + player.getAttributeValue(Attributes.ARMOR)
                + " 最大生命=" + player.getAttributeValue(Attributes.MAX_HEALTH)
                + " 当前生命=" + player.getHealth()
                + " mayfly=" + player.getAbilities().mayfly
                + " 摔落免疫=" + SetBonusService.isFallImmune(player)
                + " 生命恢复=" + text(player.getEffect(MobEffects.REGENERATION))
                + " 抗性提升=" + text(player.getEffect(MobEffects.DAMAGE_RESISTANCE));
    }

    private static String text(MobEffectInstance effect) {
        return effect == null ? "无" : (effect.getAmplifier() + 1) + "级/" + effect.getDuration() + "刻";
    }
}
