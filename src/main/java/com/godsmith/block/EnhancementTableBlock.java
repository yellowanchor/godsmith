package com.godsmith.block;

import com.godsmith.affix.AffixManager;
import com.godsmith.item.ReinforcementStoneItem;
import com.godsmith.registry.ModBlockEntities;
import com.godsmith.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 强化台方块：整个「放料 / 锤打 / 取回」全靠右键交互，没有 GUI。
 *
 * <h2>交互表</h2>
 * <pre>
 * 手持装备       右键 → 放进装备格
 * 手持强化石     右键 → 放进强化石格
 * 手持保护护符   右键 → 放进护符格
 * 手持锻造锤     右键 → 锤击一次（敲满 5 次结算），人物同步挥手
 * 空手           右键 → 取回装备
 * 潜行 + 空手    右键 → 三格全部取回
 * </pre>
 */
public class EnhancementTableBlock extends BaseEntityBlock {
    public static final MapCodec<EnhancementTableBlock> CODEC = simpleCodec(EnhancementTableBlock::new);

    public EnhancementTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnhancementTableBlockEntity(pos, state);
    }

    /**
     * 手持物品右键：锤子 → 锤打；装备/强化石/护符 → 放进对应格子。
     */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // 视觉上是 8 像素厚的台子，碰撞与准星也要跟着变矮，否则会在空气里点到它
        return SHAPE;
    }

    /** 台面高 8 像素。 */
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 8.0D, 16.0D);

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        // 只有服务端需要 tick：用来把「第 5 锤」的结算延后到落锤动画落地那一刻
        if (level.isClientSide) {
            return null;
        }
        return (tickLevel, tickPos, tickState, blockEntity) ->
                EnhancementTableBlockEntity.serverTick(tickLevel, tickPos, tickState,
                        (EnhancementTableBlockEntity) blockEntity);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                             Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof EnhancementTableBlockEntity table)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 锻造锤：锤打一次
        if (stack.is(ModItems.FORGING_HAMMER.get())) {
            // 客户端：点击当帧就起动画（等网络包会丢掉抬锤的前几帧，看起来「没抬手」）。
            // 空台 / 蓄力期一律不播动画——用户要求「空敲不做任何动作」。
            if (level.isClientSide) {
                boolean canStrike = table.isBusy() == false
                        && !table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT).isEmpty();
                if (canStrike) {
                    com.godsmith.client.HammerSwing.start(player.getId());
                }
                return ItemInteractionResult.CONSUME;
            }
            if (level instanceof ServerLevel serverLevel) {
                EnhancementTableBlockEntity.StrikeResult result = table.strike(serverLevel, player);
                // 冷却中什么都不做：既不发动画也不发提示，否则连续点击会刷屏、动画也会被不断重启
                // 空敲 / 冷却 / 蓄力期都保持静默：不广播动画、不弹提示（准星提示已经说明下一步做什么）
                if (result == EnhancementTableBlockEntity.StrikeResult.SUCCESS) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(
                            player, new com.godsmith.network.HammerSwingPayload(player.getId()));
                }
            }
            // CONSUME 表示「这次点击已被处理」，客户端不会再去播原版挥手动画
            return ItemInteractionResult.CONSUME;
        }

        // 言灵 + 潜行右键：强化装备上的特殊词条（任务 1：词条强化）
        // 【为什么不占用普通右键】普通右键要留给「把材料放上桌」，
        // 潜行是原版里表达「对这个方块做另一件事」的既有手势，玩家不用学新操作。
        if (stack.is(ModItems.WORD_SPIRIT.get())) {
            return useWordSpirit(stack, table, level, pos, player);
        }

        // 其它物品：按类型放进对应格子
        int slot = slotFor(stack);
        if (slot < 0) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel serverLevel) {
            if (table.insert(slot, stack)) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                serverLevel.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6F, 1.2F);
            } else {
                player.displayClientMessage(Component.translatable("message.godsmith.slot_occupied"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 言灵强化：把台上装备的「特殊」词条升一级。
     * <p>
     * 规则（用户 2026-12-05 定稿）：
     * <ul>
     *   <li>只有特殊档（红色，吸血/暴击/斩杀…）能升，属性型词条不可升；</li>
     *   <li>1→2 级成功率 90%、2→3 级 75%（config）；</li>
     *   <li>失败不掉级，但**言灵照样消耗**（已投入的成本不退）。</li>
     * </ul>
     * 全部判定在服务端：概率与等级都是服务端权威数据。
     */
    private ItemInteractionResult useWordSpirit(ItemStack spirit, EnhancementTableBlockEntity table,
                                                Level level, BlockPos pos, Player player) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return ItemInteractionResult.CONSUME;
        }
        // 没潜行：告诉玩家「要潜行」而不是静默失败（静默会让玩家以为物品坏了）
        if (!player.isShiftKeyDown()) {
            player.displayClientMessage(Component.translatable("message.godsmith.affix_upgrade_hint")
                    .withStyle(ChatFormatting.GRAY), true);
            return ItemInteractionResult.CONSUME;
        }

        ItemStack equipment = table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT);
        if (equipment.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.godsmith.affix_upgrade_no_equipment")
                    .withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }

        AffixManager.UpgradeResult result = AffixManager.upgradeSpecial(
                equipment, serverLevel.registryAccess(), serverLevel.random);

        Component message = switch (result) {
            case SUCCESS -> Component.translatable("message.godsmith.affix_upgrade_success")
                    .withStyle(ChatFormatting.GREEN);
            case FAILED -> Component.translatable("message.godsmith.affix_upgrade_failed")
                    .withStyle(ChatFormatting.RED);
            case MAXED -> Component.translatable("message.godsmith.affix_upgrade_maxed")
                    .withStyle(ChatFormatting.YELLOW);
            case NO_TARGET -> Component.translatable("message.godsmith.affix_upgrade_no_target")
                    .withStyle(ChatFormatting.YELLOW);
        };
        player.displayClientMessage(message, true);

        // 只有真的掷过骰（成功/失败）才消耗言灵
        if ((result == AffixManager.UpgradeResult.SUCCESS || result == AffixManager.UpgradeResult.FAILED)
                && !player.getAbilities().instabuild) {
            spirit.shrink(1);
        }
        if (result == AffixManager.UpgradeResult.SUCCESS) {
            serverLevel.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.5F, 1.6F);
            // 装备属性变了，通知台上格子的方块实体与客户端同步
            table.setChanged();
        } else if (result == AffixManager.UpgradeResult.FAILED) {
            serverLevel.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.4F, 0.8F);
        }
        return ItemInteractionResult.CONSUME;
    }

    /** 空手右键：取回装备；潜行则全部取回。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof EnhancementTableBlockEntity table)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel) {
            if (player.isShiftKeyDown()) {
                for (int slot = 0; slot < EnhancementTableBlockEntity.SIZE; slot++) {
                    giveOrDrop(player, table.take(slot));
                }
            } else {
                giveOrDrop(player, table.take(EnhancementTableBlockEntity.SLOT_EQUIPMENT));
            }
            serverLevel.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** 物品该进哪一格；返回 -1 表示这个物品跟强化台无关。 */
    private static int slotFor(ItemStack stack) {
        if (stack.getItem() instanceof ReinforcementStoneItem) {
            return EnhancementTableBlockEntity.SLOT_STONE;
        }
        if (stack.is(ModItems.PROTECTION_CHARM.get())) {
            return EnhancementTableBlockEntity.SLOT_CHARM;
        }
        if (AffixManager.isAffixable(stack)) {
            return EnhancementTableBlockEntity.SLOT_EQUIPMENT;
        }
        return -1;
    }

    private static void giveOrDrop(Player player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** 拆掉方块时把里面三格的东西吐出来，别吞物品。 */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof EnhancementTableBlockEntity table) {
                for (int slot = 0; slot < EnhancementTableBlockEntity.SIZE; slot++) {
                    ItemStack stack = table.take(slot);
                    if (!stack.isEmpty()) {
                        Block.popResource(level, pos, stack);
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
