package com.godsmith.block;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 黄铜管：竖放/横放跟原版原木一个语义——<b>顶部朝哪由玩家视线决定</b>。
 *
 * <p>原版 {@link RotatedPillarBlock#getStateForPlacement} 用「点击到的面」定轴：在地上点一下就竖直、
 * 在墙面上点一下就水平，但玩家站在墙边往地面看时，轴会忽然变成水平，手感很怪。
 * 这里改用 {@link BlockPlaceContext#getNearestLookingDirection()}()——视线朝下就是竖管、朝平就是横管，
 * 与「原木顶部跟着人物走」的直觉一致。</p>
 */
public class PipeBlock extends RotatedPillarBlock {
    public PipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getNearestLookingDirection().getAxis());
    }
}
