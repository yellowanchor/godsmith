package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 真正的火盆：四条腿 + 桶身 + 翻边，外形由 {@code models/block/ember_brazier.json} 的 elements 决定。
 *
 * <p>贴图那版是满格方块（16×16×16 立方体），用户的原话是「不一定要局限于方块，火盆可以设计为一个真正的火盆」，
 * 于是把它改成 14 宽、11 高、四条腿撑起的小火盆——脚下一个方块只能占一部分空间。</p>
 *
 * <p>三点必须成对做，少一个就会出现「看得见摸不到」或「人卡在同一格里」：</p>
 * <ol>
 *   <li>{@link #getShape} 返回非满格形状：射线检测与碰撞都用它，站在盆沿上会掉下去，走到盆里会被腿挡住；</li>
 *   <li>{@link #noOcclusion()}：否则相邻方块的接触面会被剔除，火盆旁边会出现黑面；</li>
 *   <li>{@code useShapeForLightOcclusion}：让光照按形状算，火盆不会在地面投下一整块方形阴影。</li>
 * </ol>
 */
public class EmberBrazierBlock extends Block {

    /** 腿 + 桶身：3..13 宽、0..11 高（模型里腿在四角，这层取包住腿和桶的最小盒）。 */
    private static final VoxelShape LEGS_AND_BOWL = Shapes.box(2.0, 0.0, 2.0, 14.0, 11.0, 14.0);
    /** 翻边：比桶身宽一圈、厚 1 像素。 */
    private static final VoxelShape RIM = Shapes.box(1.0, 10.0, 1.0, 15.0, 11.0, 15.0);
    private static final VoxelShape SHAPE = Shapes.or(LEGS_AND_BOWL, RIM);

    public EmberBrazierBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(EmberBrazierBlock::new);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 光照与遮挡按形状算，不按整格方块算。 */
    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }
}
