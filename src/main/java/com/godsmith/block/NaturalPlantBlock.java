package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.function.Supplier;

/**
 * 自然植物（十字模型）：只能长在指定的几块「土」上，挖掉后按掉落表掉自己。
 * <p>
 * 继承 {@link BushBlock} 是为了白拿三件事：十字形状、{@code canSurvive} 的「下面得有土」判定、
 * 以及 {@code getShape} 的默认形态。我们只需要把「能长在什么上面」换成自己的集合。
 * <p>
 * 注意：1.21.1 的 {@code mayPlaceOn} 签名是 {@code (BlockState, BlockGetter, BlockPos)}，
 * 少写 BlockPos 会「方法不会覆盖」编译失败。
 */
public class NaturalPlantBlock extends BushBlock {

    /**
     * 允许的底座方块。**必须是 Supplier**：注册这套方块时 {@code DeferredBlock#get()} 还没绑定，
     * 在 static 块里直接取值会抛 {@code Trying to access unbound value}（启动直接失败）。
     */
    private final Supplier<Set<net.minecraft.world.level.block.Block>> mayPlaceOn;

    public NaturalPlantBlock(Properties properties, Supplier<Set<net.minecraft.world.level.block.Block>> mayPlaceOn) {
        super(properties);
        this.mayPlaceOn = mayPlaceOn;
    }

    @Override
    protected MapCodec<? extends NaturalPlantBlock> codec() {
        return simpleCodec(properties -> new NaturalPlantBlock(properties, Set::of));
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        // 集合为空时退回原版判定（泥土/草方块/耕地），避免注册漏传导致「哪儿都种不下」
        Set<net.minecraft.world.level.block.Block> allowed = mayPlaceOn.get();
        return allowed.isEmpty() ? super.mayPlaceOn(state, level, pos) : allowed.contains(state.getBlock());
    }
}
