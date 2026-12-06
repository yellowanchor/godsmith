package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 晶簇方块：像原版紫水晶簇那样「一丛晶体立在方块上」。
 * <p>
 * 和普通方块的区别只有三点（少一个就会出可见 bug）：
 * 1) 碰撞/射线用一个小盒子（不是整格），否则站上去像站在空气上、点选范围也不对；
 * 2) {@code noOcclusion()}，否则挨着它的方块那面会被剔除成黑面；
 * 3) {@code useShapeForLightOcclusion}，否则地上会投出一整格方影。
 * <p>
 * 发光由注册时给的 {@code lightLevel} 提供，掉落表在 {@code data/godsmith/loot_table/blocks/}。
 */
public class CrystalClusterBlock extends Block {

    /** 晶体只占方块中间一小块：宽 10 格、高 8 格（模型 5 根柱子最高到 y=8）。 */
    private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 8.0, 13.0);

    public CrystalClusterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends CrystalClusterBlock> codec() {
        return simpleCodec(CrystalClusterBlock::new);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }
}
