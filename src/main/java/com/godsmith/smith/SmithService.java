package com.godsmith.smith;

import com.godsmith.Godsmith;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * 模块：锻造师体系 —— 统一入口。
 * <p>
 * 所有「改玩家锻造数据」的动作都从这里走，好处：
 * <ul>
 *   <li>经验公式、升级提示、成就音效只有一处实现；</li>
 *   <li>以后加「锻造台」「材料炼制」时，只要调这里的方法就能自动记账。</li>
 * </ul>
 */
public final class SmithService {
    private SmithService() {
    }

    /** 读当前数据；没有就返回初始值（附件默认值本身也是 EMPTY，这里只是兜底）。 */
    public static SmithStats stats(ServerPlayer player) {
        return player.getData(com.godsmith.registry.ModAttachments.SMITH_STATS);
    }

    private static void write(ServerPlayer player, SmithStats before, SmithStats after) {
        player.setData(com.godsmith.registry.ModAttachments.SMITH_STATS, after);
        SmithRank oldRank = before.rank();
        SmithRank newRank = after.rank();
        if (newRank != oldRank && newRank.ordinal() > oldRank.ordinal()) {
            // 升级：金色提示 + 原版升级音效，让玩家立刻知道「我变强了」
            player.displayClientMessage(
                    Component.translatable("message.godsmith.rank_up", newRank.displayName())
                            .withStyle(ChatFormatting.GOLD), false);
            player.level().playSound(null, player.blockPosition(),
                    net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        Godsmith.LOGGER.debug("[smith] {} → exp={} rank={}", player.getName().getString(), after.exp(), newRank.cnName());
    }

    /** 锻造出一件装备：计数 +1，按品质给经验。 */
    public static void awardForgeEquipment(ServerPlayer player, ItemStack equipment) {
        SmithStats before = stats(player);
        SmithQuality quality = SmithQuality.of(equipment);
        write(player, before, before.withEquipmentForged(1, quality.exp()));
    }

    /** 炼制/锻造出一份材料：计数 +1，经验由调用方给（材料的等级经验表见 {@link MaterialQuality}）。 */
    public static void awardForgeMaterial(ServerPlayer player, MaterialQuality quality) {
        SmithStats before = stats(player);
        write(player, before, before.withMaterialForged(1, quality.exp()));
    }

    /**
     * 记一次强化结算。
     * <p>
     * 经验不按装备品质给 —— 那会把「一件下界合金剑强化一次」算成上千点，
     * 几下就冲到神匠。改成按「当前强化等级」给：等级越高越难，给的也越多，
     * 失败只给一半，保证「练级」是磨出来的而不是刷出来的。
     */
    public static void awardEnhance(ServerPlayer player, ItemStack equipment, boolean success, int currentLevel) {
        SmithStats before = stats(player);
        int gain = enhanceExp(currentLevel);
        if (!success) {
            gain = Math.max(1, gain / 2);
        }
        write(player, before, before.withEnhance(success, gain));
    }

    /** 强化一次的基础经验：10 + 5 × 当前等级（0 级 10，19 级 105）。 */
    /** 一次强化给的经验：基础值 + 每级增量，两个数都能在配置里改。 */
    public static int enhanceExp(int currentLevel) {
        return com.godsmith.config.GodsmithConfig.ENHANCE_BASE_EXP.get()
                + com.godsmith.config.GodsmithConfig.ENHANCE_EXP_PER_LEVEL.get() * Math.max(0, currentLevel);
    }

    /** 给界面用：7 个数字，顺序必须和 {@code SmithStatsPayload} 一致。 */
    public static int[] pack(SmithStats stats) {
        return stats.pack();
    }

    /**
     * 发一把灵魂绑定的锻造锤。
     * <p>
     * 每个玩家一生只有一把：用 {@code hammerGranted} 标记，发过就不再发。
     * 合成表最后统一设计，所以这条路径现在只由命令/测试入口触发。
     *
     * @return 真正发出去才返回 true
     */
    public static boolean grantHammer(ServerPlayer player, com.godsmith.item.HammerTier tier) {
        SmithStats before = stats(player);
        if (before.hammerGranted()) {
            player.displayClientMessage(
                    Component.translatable("message.godsmith.hammer_already_owned")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ItemStack hammer = new ItemStack(com.godsmith.registry.ModItems.FORGING_HAMMER.get());
        com.godsmith.item.ForgingHammerItem.setStyle(hammer, 0);
        com.godsmith.item.ForgingHammerItem.setTier(hammer, tier);
        com.godsmith.item.ForgingHammerItem.bindTo(hammer, player);
        if (!player.getInventory().add(hammer)) {
            player.drop(hammer, false);
        }
        write(player, before, before.withHammerGranted());
        player.displayClientMessage(
                Component.translatable("message.godsmith.hammer_granted")
                        .withStyle(ChatFormatting.GOLD), false);
        return true;
    }
}
