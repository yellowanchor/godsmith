package com.godsmith.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 模块：方块 —— 装备锻造台（单方块，铁砧造型）。
 * <p>
 * 为什么做「三段铁砧」而不是满方块：
 * <ul>
 *   <li>现实里的铁砧是「宽底座 + 细腰 + 宽砧面」，照抄一眼就能认出来；</li>
 *   <li>体积小，能贴着工作台摆一排，不挡视线。</li>
 * </ul>
 * 交互一律走 {@link #useWithoutItem}：锻造锤目前没有特殊 use 行为，
 * 原版在物品没有 use 时会回落到这个入口，所以「空手 / 拿材料 / 拿锤子」都能进同一个方法，
 * 由方块实体按手里拿的东西分流。
 */
public class ForgeAnvilBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** 朝向：砧角朝哪边，纯装饰，方便玩家摆出方向感。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** 三段拼出铁砧剪影：底座 12×4、腰 8×6、砧面 14×3。 */
    private static final VoxelShape BASE = Block.box(2, 0, 2, 14, 4, 14);
    private static final VoxelShape WAIST = Block.box(4, 4, 4, 12, 10, 12);
    private static final VoxelShape TOP = Block.box(1, 10, 1, 15, 13, 15);
    private static final VoxelShape SHAPE = Shapes.or(BASE, WAIST, TOP);

    public ForgeAnvilBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** 1.21.1 的方块必须给 codec（存档/网络序列化用），朝向方块用 simpleCodec 即可。 */
    public static final com.mojang.serialization.MapCodec<ForgeAnvilBlock> CODEC =
            simpleCodec(ForgeAnvilBlock::new);

    @Override
    public com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ForgeAnvilBlockEntity(pos, state);
    }

    /**
     * 右键入口：空手/材料/锤子都进这里，交给方块实体分流。
     * <p>
     * 客户端直接返回 SUCCESS 是为了「抬手动画即时播放」，真正的判定只在服务端做。
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) {
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            return anvil.onUse(player, player.getItemInHand(InteractionHand.MAIN_HAND));
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) {
            anvil.dropContents();
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
