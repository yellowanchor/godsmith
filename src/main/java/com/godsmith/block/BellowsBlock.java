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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 风箱：给材料熔炉加速（多方块可选件，玩法在 M2-C）。
 * <p>
 * 外形 = 木箱本体 + 正面一根铜嘴，整体不满格，所以和 {@link KeyholeBlock} 一样是
 * 「{@code noOcclusion} + 薄外形 + {@code useShapeForLightOcclusion}」三件套。
 * <p>
 * 朝向语义容易搞反，这里定死：<b>FACING = 铜嘴指向的那一侧</b>。
 * 放置时取 {@code context.getHorizontalDirection()}（玩家视线的水平方向，也就是「背对玩家」），
 * 于是把风箱放在熔炉前面对着熔炉放下，铜嘴就正好插进炉膛。
 */
public class BellowsBlock extends HorizontalDirectionalBlock {

    /** 箱体（1..15 × 2..14 × 3..15）与铜嘴（6..10 × 6..10 × 0..3）的并集。 */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(1, 2, 3, 15, 14, 15),
            Block.box(6, 6, 0, 10, 10, 3));

    public BellowsBlock(Properties properties) {
        super(properties);
        // 同 KeyholeBlock：FACING 要自己登记进 stateDefinition，否则 setValue 会抛
        // IllegalArgumentException（表现为放置瞬间服务端 tick 崩溃）。
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected MapCodec<? extends BellowsBlock> codec() {
        return simpleCodec(BellowsBlock::new);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // 铜嘴朝玩家视线方向：放在熔炉前面时，嘴对着炉子
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    /** 供自检断言「不是满格方块」：满格会返回 1.0。 */
    public static double heightRatio() {
        return SHAPE.max(Direction.Axis.Y);
    }
}
