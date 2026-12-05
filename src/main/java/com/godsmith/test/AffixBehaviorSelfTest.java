package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;

/**
 * 模块：开发自检 —— 行为型词条真的会触发吗？
 * <p>
 * 为什么要这一步：属性型词条「加多少攻击力」看 tooltip 就能验，
 * 但吸血、点燃这类必须真的打一下才有结果。这里用一个临时僵尸当靶子，
 * 玩家拿一把「吸血 + 引燃」的钻石剑平砍一下，日志里给出
 * 「打了多少 / 回了多少血 / 目标烧了几刻」，三组数字都能复核。
 * <p>
 * 只在测试模式跑，且只跑一次；用完把僵尸与玩家手里的物品恢复原样。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class AffixBehaviorSelfTest {
    private AffixBehaviorSelfTest() {
    }

    /** 等存档加载完、玩家进服之后再打（200 刻 ≈ 10 秒）。 */
    private static final int TICK_RUN = 200;

    private static boolean done;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() < TICK_RUN) {
            return;
        }
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;                       // 玩家还没进来，等下一 tick
        }
        done = true;
        run(server.getPlayerList().getPlayers().get(0));
    }

    private static void run(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        // 1) 记下玩家原主手物品，测完还回去
        ItemStack original = player.getMainHandItem().copy();

        // 2) 造一把「吸血 5% + 引燃 4 秒」的钻石剑：直接写词条 id，再重算属性
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        AffixManager.setAffixes(sword, List.of(
                ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, "lifesteal"),
                ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, "ignite")));
        AffixManager.refreshAttributes(sword, level.registryAccess());
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);

        // 3) 造一个靶子僵尸，并把玩家血量压低到 10（留出回血空间）
        Mob zombie = EntityType.ZOMBIE.create(level);
        if (zombie == null) {
            Godsmith.LOGGER.warn("[词条自检] 僵尸创建失败，行为型词条未验证");
            player.setItemSlot(EquipmentSlot.MAINHAND, original);
            return;
        }
        zombie.moveTo(player.getX() + 1.5D, player.getY(), player.getZ(), 0.0F, 0.0F);
        level.addFreshEntity(zombie);
        float zombieHealthBefore = zombie.getHealth();
        player.setHealth(10.0F);
        float playerBefore = player.getHealth();

        // 4) 平砍一下：走真实的 hurt 流程，才会触发 LivingIncomingDamage/Post 事件
        zombie.hurt(level.damageSources().playerAttack(player), 10.0F);

        float dealt = zombieHealthBefore - zombie.getHealth();
        float healed = player.getHealth() - playerBefore;
        int fireTicks = zombie.getRemainingFireTicks();
        Godsmith.LOGGER.info("[词条自检] 行为词条：伤害={} 吸血回血={}（期望≈伤害×5%）目标着火刻数={}（期望 80）",
                String.format("%.2f", dealt), String.format("%.2f", healed), fireTicks);

        // 5) 收尾：删靶子、把玩家物品与血量还原
        zombie.discard();
        player.setItemSlot(EquipmentSlot.MAINHAND, original);
        player.setHealth(player.getMaxHealth());
    }
}
