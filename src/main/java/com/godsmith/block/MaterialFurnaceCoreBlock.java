package com.godsmith.block;

import com.godsmith.smith.FurnaceStructure;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 模块：方块 —— 材料熔炉的核心（多方块机器唯一需要放置的那一格）。
 * <p>
 * 为什么一个方块承载四个等级：{@code tier} 做成 blockstate（0 = 未成型，1~4 = 已成型的炉级），
 * 而不是注册 4 个方块。好处是：
 * <ul>
 *   <li>升级只是把 blockstate 从 1 改成 2，玩家不用把核心拆下来重放；</li>
 *   <li>物品栏里也只有一件「熔炉核心」，不会出现四个长得一样、玩家分不清的方块；</li>
 *   <li>后续贴图按 tier 换材质，blockstate 本来就支持。</li>
 * </ul>
 *
 * <p>交互（无 GUI，全部右键完成，和强化台/铁砧一致的手感）：
 * <ul>
 *   <li>潜行 + 空手：检测多方块结构；</li>
 *   <li>手持可熔炼的原料：投入原料；</li>
 *   <li>空手（不潜行）：取出产物，没产物就播报进度。</li>
 * </ul>
 */
public class MaterialFurnaceCoreBlock extends Block implements EntityBlock {
    /** 炉级：0 = 未成型，1~4 = 一级到四级。 */
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 0, 4);

    public static final MapCodec<MaterialFurnaceCoreBlock> CODEC = simpleCodec(MaterialFurnaceCoreBlock::new);

    public MaterialFurnaceCoreBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(TIER, 0));
    }

    @Override
    public MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIER);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MaterialFurnaceCoreBlockEntity(pos, state);
    }

    /**
     * 让方块实体每刻被调用（熔炼进度就是在这里推进的）。
     * 没有这一行，方块实体里写的 tick 永远不会执行 —— 是自建机器最常见的「没反应」原因。
     */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null; // 逻辑只在服务端跑，客户端不接受同步数据、也不推进进度
        }
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (blockEntity instanceof MaterialFurnaceCoreBlockEntity furnace) {
                furnace.serverTick();
            }
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level.isClientSide()) {
            // 客户端直接返回 SUCCESS：抬手动画立刻有反馈，真正的判定只在服务端做
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);

        // ① 潜行 + 空手 = 检测结构
        if (player.isShiftKeyDown() && held.isEmpty()) {
            int tier = FurnaceStructure.detectTier(level, pos);
            if (tier <= 0) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_no_structure")
                        .withStyle(ChatFormatting.RED), false);
                return InteractionResult.SUCCESS;
            }
            furnace.setTier(tier);
            level.setBlock(pos, state.setValue(TIER, tier), Block.UPDATE_CLIENTS);
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_formed",
                    FurnaceStructure.describe(tier), tier).withStyle(ChatFormatting.GREEN), false);
            level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8F, 0.7F);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                        12, 0.3, 0.2, 0.3, 0.02);
            }
            return InteractionResult.SUCCESS;
        }

        // ② 空手 = 取产物（没有产物就播报进度）
        if (held.isEmpty()) {
            return furnace.takeOutput(player);
        }

        // ③ 手持物品 = 尝试投入
        return furnace.insertInput(player, held);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            furnace.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
