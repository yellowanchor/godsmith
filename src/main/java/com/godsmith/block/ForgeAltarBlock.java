package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

/**
 * 神匠祭坛：一个方块 id，用 {@code boss=0..6} 区分七位 Boss 的召唤形态。
 *
 * <p>为什么不注册七个 id：七个 Boss 的祭坛行为（右键召唤、仪式进度、掉落判定）完全相同，
 * 只有顶面符文颜色不同；拆成七个 id 会让配方、掉落表、标签、音效各写七份，
 * 后续改一次召唤逻辑要改七处（原版「床」用颜色属性而不是七种床，就是这个道理）。
 *
 * <p>本批只落地「方块与外观」：召唤逻辑属于 M2-C，等 Boss 实体做完再补，
 * 现在右键没有任何反应是预期行为。
 */
public class ForgeAltarBlock extends Block {

    /** 祭坛形态：0 锈蚀守卫 / 1 机械先驱 / 2 霜寂女皇 / 3 熔心巨像 / 4 潮汐之主 / 5 风暴织者 / 6 虚空吞噬者。 */
    public static final IntegerProperty BOSS = IntegerProperty.create("boss", 0, 6);

    public ForgeAltarBlock(Properties properties) {
        super(properties);
        // 默认形态 = 0 号（锈蚀守卫），否则 blockstate 缺少默认值，放置时会崩
        registerDefaultState(stateDefinition.any().setValue(BOSS, 0));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(ForgeAltarBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BOSS);
    }

    /**
     * 放置时按玩家朝向决定朝向的祭坛更适合 Boss 战，但本批不需要朝向，
     * 这里只保留「沿用放置者身上的 boss 形态（如果有）」的钩子，默认 0。
     */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BOSS, 0);
    }

    /** 祭坛是「仪式中心」，不参与朝向推导：这里只是占位方法，避免子类再写一遍。 */
    protected Direction facingForPlacement(BlockPlaceContext context) {
        return context.getHorizontalDirection().getOpposite();
    }
}
