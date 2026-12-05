package com.godsmith.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 炉渣：回炉失败的产物。能吃（吃了难受），也能当肥料。
 * <p>
 * 【为什么能吃】
 * 用户定稿：「炉渣设为食物，回复 10 点饱食度但伴随中毒/头晕/失明，且能用来施肥」。
 * 吃得下、但吃了会难受 —— 这是让玩家在「扔掉」与「吃下去顶一顿」之间做选择，
 * 而不是设计成一个纯粹的垃圾物品。
 * <p>
 * 【为什么施肥是「直接催熟」】
 * 用户 2026-12-05 明确要求直接催熟，不要原版骨粉那种「推一阶段」。
 * 这里循环调用 {@link BoneMealItem#applyBonemeal} 直到不再变化或达到上限，
 * 用现有的骨粉逻辑覆盖所有作物（含模组作物），不自己重写生长规则。
 */
public class SlagItem extends Item {

    /** 单次施肥最多催熟几次，防止某些方块「每次都说成功」导致死循环。 */
    private static final int MAX_GROW_STEPS = 16;

    public SlagItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();

        // 只有「能施骨粉」的方块才处理，其余情况交回给默认逻辑（比如当作普通方块点击）
        if (!(state.getBlock() instanceof BonemealableBlock)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            // 客户端只回 SUCCESS，让手感立刻有反馈；真正的生长在服务端
            return InteractionResult.SUCCESS;
        }

        int steps = 0;
        while (steps < MAX_GROW_STEPS) {
            // 传一份只有 1 个的假骨粉：applyBonemeal 只读它是否为空，不会真的消耗
            ItemStack fake = new ItemStack(net.minecraft.world.item.Items.BONE_MEAL);
            if (!BoneMealItem.applyBonemeal(fake, level, pos, player)) {
                break;
            }
            steps++;
        }
        if (steps == 0) {
            return InteractionResult.PASS;
        }

        // 施肥的特效与音效（照抄原版骨粉的手感）
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.levelEvent(1505, pos, 15);
        }
        level.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);

        // 消耗一个（创造模式不消耗）
        if (player == null || !player.getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
