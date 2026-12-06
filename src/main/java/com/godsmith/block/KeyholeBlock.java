package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 钥匙孔：贴在封印块正面的铜面板，插「锈蚀钥匙」解除封印（玩法在 M2-C）。
 * <p>
 * 面板上的锁孔是**真的开孔**——模型六根边框条围出一个 T 形缺口，中间没有面、也没有碰撞，
 * 所以按 F3+B 看到的碰撞盒与模型完全重合，透过孔能看到后面的封印块。
 * 边框条的坐标只有一份来源：{@code tools/gen_block_set.py} 的 {@code keyhole_bars()}
 * （脚本运行时会打印下面这段 {@code Block.box} 供核对），改锁孔形状只改那里。
 * <p>
 * 用 {@link HorizontalDirectionalBlock} 拿到 {@code FACING} 四向状态，另有三件事
 * 必须同时成立，少一件就有可见 bug：
 * <ol>
 *   <li>注册时 {@code noOcclusion()} —— 否则贴着它的方块面会被剔除，透过孔看到黑洞，面板四周也发黑；</li>
 *   <li>本类的 {@code getShape} 返回边框条的并集 —— 射线/碰撞都按它算，孔里能穿过箭矢；</li>
 *   <li>{@code useShapeForLightOcclusion() = true} —— 光照按形状走，墙上不会多出一格方影。</li>
 * </ol>
 * 放置朝向取 {@code getOpposite()}：玩家面对墙放，面板正面朝向玩家，才看得见锁孔。
 */
public class KeyholeBlock extends HorizontalDirectionalBlock {

    /**
     * 面板（x,y 3..13，z 0..2）减去 T 形锁孔后剩下的六根边框条。
     * 顺序与 {@code keyhole_bars()} 一致：底边 / 槽左 / 槽右 / 头左 / 头右 / 顶边。
     */
    private static final VoxelShape[] BARS = {
            Block.box(3, 3, 0, 13, 5, 2),      // 底边
            Block.box(3, 5, 0, 7, 8, 2),       // 锁杆左
            Block.box(9, 5, 0, 13, 8, 2),      // 锁杆右
            Block.box(3, 8, 0, 6, 11, 2),      // 圆头左
            Block.box(10, 8, 0, 13, 11, 2),    // 圆头右
            Block.box(3, 11, 0, 13, 13, 2),    // 顶边
    };

    /** 六根条合并成一个形状：孔的位置不在里面，所以孔是真的通的。 */
    private static final VoxelShape SHAPE = Shapes.or(BARS[0], BARS[1], BARS[2], BARS[3], BARS[4], BARS[5]);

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

    /**
     * 供自检核对「模型与碰撞同源」：返回六根边框条。
     * 长度必须是 6（= {@code tools/gen_block_set.py} 的 {@code keyhole_bars()} 的条数）；
     * 有人只改模型不改这里、或只改这里不改模型，自检就会在这里对不上。
     */
    public static VoxelShape[] bars() {
        return BARS.clone();
    }

    /**
     * 孔是不是通的：把 (x, y) 点拿去逐条比边框条的盒子，落在任何一条里就是实心。
     * 锁孔中心（7.5, 9.5）应为 {@code false}，面板四角（3.5, 3.5）应为 {@code true}。
     * <p>
     * 用 {@code toAabbs()} 逐盒判定而不是 {@code SHAPE.clip(...)}：1.21.1 的
     * {@code VoxelShape.clip} 只有 {@code (Vec3, Vec3, BlockPos)} 一个重载，传 AABB 会报
     * 「实际参数列表与形式参数列表长度不同」。逐盒比点既没有射线方向问题，也不依赖裁剪语义。
     */
    public static boolean solidAt(double x, double y) {
        for (AABB box : SHAPE.toAabbs()) {
            if (x >= box.minX && x <= box.maxX && y >= box.minY && y <= box.maxY) {
                return true;
            }
        }
        return false;
    }
}
