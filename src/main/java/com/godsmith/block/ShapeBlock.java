package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 「不是满格」的装饰方块：矮堆、架子、柜台这类。
 * <p>
 * 只做一件事——把碰撞/射线形状换成构造时给的那个盒子，其余全部走原版 {@link Block}。
 * 配合注册时的 {@code noOcclusion()} + 模型的 {@code render_type: cutout} 使用。
 * <p>
 * 注意 {@code codec()}：1.21.1 里方块要能被序列化（结构方块、战利品等场景会用到），
 * 这里用 {@code simpleCodec} 并退化成整格形状——运行期真正用的是构造时传进来的形状。
 */
public class ShapeBlock extends Block {

    private final VoxelShape shape;

    public ShapeBlock(Properties properties, VoxelShape shape) {
        super(properties);
        this.shape = shape;
    }

    @Override
    protected MapCodec<? extends ShapeBlock> codec() {
        return simpleCodec(properties -> new ShapeBlock(properties, box(0, 0, 0, 16, 16, 16)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }
}
