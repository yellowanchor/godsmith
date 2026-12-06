package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 钥匙孔：贴在封印块正面的薄面板，插「锈蚀钥匙」解除封印（玩法在 M2-C）。
 * <p>
 * 用 {@link HorizontalDirectionalBlock} 拿到 {@code FACING} 四向状态，模型是 2px 厚的贴片，
 * 所以三件事必须同时成立，少一件就有可见 bug：
 * <ol>
 *   <li>注册时 {@code noOcclusion()} —— 否则贴着它的方块面会被剔除，面板四周出现黑边；</li>
 *   <li>本类的 {@code getShape} 返回薄盒 —— 射线/碰撞都按它算，否则点不到面板本体；</li>
 *   <li>{@code useShapeForLightOcclusion() = true} —— 光照按形状走，墙上不会多出一格方影。</li>
 * </ol>
 * 放置朝向取 {@code getOpposite()}：玩家面对墙放，面板正面朝向玩家，才看得见锁孔。
 */
public class KeyholeBlock extends HorizontalDirectionalBlock {

    /** 2px 厚的正面贴片（朝北的那一面在 z=0）。 */
    private static final VoxelShape SHAPE = Block.box(3, 3, 0, 13, 13, 2);

    public KeyholeBlock(Properties properties) {
        super(properties);
        // HorizontalDirectionalBlock 只声明了 FACING 属性，**不往 stateDefinition 里加**，
        // 必须自己加一遍，否则 defaultBlockState().setValue(FACING, …) 会抛
        // IllegalArgumentException: Cannot set property … as it does not exist in Block{godsmith:keyhole}
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected MapCodec<? extends KeyholeBlock> codec() {
        // 必须是本类的 MapCodec（写 MapCodec<? extends Block> 会报「未覆盖 codec()」）
        return simpleCodec(KeyholeBlock::new);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // 正面朝向玩家：玩家看到的是锁孔那一面，而不是背面
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    /** 供自检读取「面板有多薄」，断言单位是方块空间（1.0 = 16px）。 */
    public static double thickness() {
        return SHAPE.max(Direction.Axis.Z) - SHAPE.min(Direction.Axis.Z);
    }
}
