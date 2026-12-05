package com.godsmith.block;

import com.godsmith.affix.AffixManager;
import com.godsmith.item.ReinforcementStoneItem;
import com.godsmith.registry.ModBlockEntities;
import com.godsmith.registry.ModItems;
import com.mojang.serialization.MapCodec;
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                             Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof EnhancementTableBlockEntity table)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 锻造锤：锤打一次
        if (stack.is(ModItems.FORGING_HAMMER.get())) {
            if (level instanceof ServerLevel serverLevel) {
                EnhancementTableBlockEntity.StrikeResult result = table.strike(serverLevel, player);
                // 原版挥手会和自定义动画打架，所以只在「真的敲到了」时发动画通知
                if (result == EnhancementTableBlockEntity.StrikeResult.SUCCESS) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                            player, new com.godsmith.network.HammerSwingPayload(player.getId()));
                }
                Component note = switch (result) {
                    case NO_EQUIPMENT -> Component.translatable("message.godsmith.refine_need_equipment");
                    case COOLDOWN -> Component.translatable("message.godsmith.refine_cooldown");
                    case MAX_LEVEL -> Component.translatable("message.godsmith.refine_max_level");
                    case SUCCESS -> null;
                };
                if (note != null) {
                    player.displayClientMessage(note, true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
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
