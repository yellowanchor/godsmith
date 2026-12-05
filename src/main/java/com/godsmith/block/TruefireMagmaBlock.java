package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 真火岩浆块：继承原版岩浆块的**全部特性**（踩到会烫、泡在水里会冒出上升气泡柱），
 * 但两处更狠：①**潜行也会被烫**，②每次固定 **10 点伤害**（原版 1 点）。
 * <p>
 * 为什么不是 {@code extends MagmaBlock}：原版 {@code MagmaBlock#codec()} 的返回类型被钉死成
 * {@code MapCodec<MagmaBlock>}，子类没法把自己的 {@code MapCodec<TruefireMagmaBlock>} 覆盖上去
 * （编译报「codec() 无法覆盖」）。所以直接继承 {@link Block}，把岩浆块那几段行为（stepOn /
 * 水面调度 / 气泡柱）原样搬过来，只改伤害与潜行判断。
 */
public class TruefireMagmaBlock extends Block {

    public static final MapCodec<TruefireMagmaBlock> CODEC = simpleCodec(TruefireMagmaBlock::new);

    /** 每次踩踏伤害：用户 2026-12-05 指定「每次造成 10 伤害」。 */
    public static final float STEP_DAMAGE = 10.0F;
    /** 附带点燃时长（刻）：4 秒，跳上去会被烧着。 */
    public static final int STEP_FIRE_TICKS = 80;

    public TruefireMagmaBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<TruefireMagmaBlock> codec() {
        return CODEC;
    }

    /**
     * 踩踏回调。原版写的是 {@code if (!entity.isSteppingCarefully() && ...)}——潜行就不烫；
     * 这里**故意去掉潜行判断**，只要踩到就扣 10 点并点燃。
     */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        // 只在服务端结算：客户端自己算会与服务端各扣一次，表现成「踩一下掉 20 血」
        if (!level.isClientSide && entity instanceof LivingEntity living && living.isAlive()) {
            living.hurt(level.damageSources().hotFloor(), STEP_DAMAGE);
            if (living.isAlive()) {
                living.setRemainingFireTicks(Math.max(living.getRemainingFireTicks(), STEP_FIRE_TICKS));
            }
        }
        // 不调 super.stepOn：父类不再按原版规则补 1 点，否则会出现「踩一下 11 点、潜行 0 点」
    }

    // ---- 以下三段原样搬自原版 MagmaBlock，保留「水面下方形成上升气泡柱」的特性 ----

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BubbleColumnBlock.updateColumn(level, pos.above(), state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.UP && neighborState.is(net.minecraft.world.level.block.Blocks.WATER)) {
            level.scheduleTick(pos, this, 20);
        }

        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        level.scheduleTick(pos, this, 20);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        // 与岩浆块一致：落在上面不会额外摔伤（烫伤已经够疼了）
        entity.causeFallDamage(fallDistance, 0.5F, level.damageSources().hotFloor());
    }

}
