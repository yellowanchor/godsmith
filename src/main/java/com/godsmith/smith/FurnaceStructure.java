package com.godsmith.smith;

import com.godsmith.Godsmith;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import com.godsmith.registry.ModBlocks;
import net.minecraft.world.level.Level;
import com.godsmith.block.MaterialFurnaceCoreBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 模块：多方块 —— 材料熔炉的成型判定与「缺哪一格」的自动建造顺序。
 * <p>
 * 判定规则（四级共用）：
 * <ul>
 *   <li>核心方块位于**正面最下层中间**，玩家站在正面就能右键到它；</li>
 *   <li>外壳每一格必须是 {@code #godsmith:furnace_casing}（石砖系 / 红砖）；</li>
 *   <li>**内部中心那一格必须是岩浆**（不烧燃料，靠岩浆提供热量）；</li>
 *   <li>内部其它格子随意，玩家往里放东西不会导致结构失效。</li>
 * </ul>
 *
 * <p>坐标约定（相对核心，核对自己是 (0,0,0)）：
 * <pre>
 *   dx ∈ [-r, r]   左右
 *   dy ∈ [0, h-1]  从地面到屋顶
 *   dz ∈ [0, 2r]   从正面(z=0)到背面(z=2r)
 * </pre>
 */
public final class FurnaceStructure {
    private FurnaceStructure() {
    }

    /** 外壳允许的方块：石砖系列 + 红砖（后续方块体系落地后再补耐火砖）。 */
    public static final TagKey<Block> CASING = TagKey.create(Registries.BLOCK, Godsmith.id("furnace_casing"));

    /** 每一级的尺寸：{宽, 高}，宽 = 深（正方体底面）。 */
    private static final int[][] SIZES = {
            {3, 3},  // 一级：学徒熔炉
            {5, 4},  // 二级：匠人熔炉
            {7, 5},  // 三级：宗师熔炉
            {9, 6},  // 四级：神匠熔炉
    };

    public static int maxTier() {
        return SIZES.length;
    }

    public static String describe(int tier) {
        if (tier < 1 || tier > SIZES.length) {
            return "?";
        }
        int[] size = SIZES[tier - 1];
        return size[0] + "×" + size[1] + "×" + size[0];
    }


    /**
     * 把「以核心为原点、+z 指向炉子背面」的局部坐标换算成世界坐标。
     * <p>
     * 为什么不直接用 {@code core.offset(dx, dy, dz)}：核心是有朝向的方块（正面朝玩家），
     * 玩家从东边放核心时，炉子的背面是西边 —— 局部 +z 必须跟着 {@code facing} 旋转，
     * 否则岩浆槽会跑到玩家这一侧（看上去就是「炉子反了」）。
     */
    public static BlockPos at(BlockPos core, Direction facing, int dx, int dy, int dz) {
        Direction back = facing.getOpposite();
        Direction right = back.getCounterClockWise();
        return core.offset(
                right.getStepX() * dx + back.getStepX() * dz,
                dy,
                right.getStepZ() * dx + back.getStepZ() * dz);
    }

    /** 读核心当前朝向；方块不是熔炉核心时退回 NORTH（只可能是测试代码或坏存档）。 */
    public static Direction facingOf(Level level, BlockPos core) {
        BlockState state = level.getBlockState(core);
        return state.hasProperty(MaterialFurnaceCoreBlock.FACING)
                ? state.getValue(MaterialFurnaceCoreBlock.FACING)
                : Direction.NORTH;
    }

    /** 水平半径：3 宽 → 1，5 宽 → 2，7 宽 → 3，9 宽 → 4。 */
    public static int radiusOf(int tier) {
        return (SIZES[tier - 1][0] - 1) / 2;
    }

    public static int heightOf(int tier) {
        return SIZES[tier - 1][1];
    }

    /**
     * 岩浆槽：底层、核心正后方那一格（用户 2026-12-05 给的布局：
     * 底层「石砖 石砖 石砖／石砖 岩浆 石砖／石砖 核心 石砖」）。
     * 它在底面内部，不属于外壳，必须单独灌岩浆。
     */
    public static BlockPos lavaOffset(int tier) {
        return new BlockPos(0, 0, radiusOf(tier));
    }

    /**
     * 观察窗：中间层正面中间那一格，结构要求是铁栏杆（用户布局里写的「铁栏杆」）。
     * 铁栏杆不挡视线，玩家能透过它看到里面的岩浆，所以它既是外壳位置又要单独判定。
     */
    public static BlockPos windowOffset(int tier) {
        return new BlockPos(0, Math.min(1, heightOf(tier) - 2), 0);
    }

    /** 某一格是不是岩浆槽（不算外壳）。 */
    public static boolean isLavaSlot(int dx, int dy, int dz, int tier) {
        return dx == 0 && dy == 0 && dz == radiusOf(tier);
    }

    /** 某一格是不是观察窗（不算普通外壳）。 */
    public static boolean isWindowSlot(int dx, int dy, int dz, int tier) {
        return dx == 0 && dy == windowOffset(tier).getY() && dz == 0;
    }

    /**
     * 某一格是否属于结构外壳（要放外壳方块）。
     * 核心自己虽然是外壳位置，但由核心方块占据，调用方要跳过。
     */
    public static boolean isShell(int dx, int dy, int dz, int tier) {
        if (isLavaSlot(dx, dy, dz, tier) || isWindowSlot(dx, dy, dz, tier)) {
            return false;
        }
        int radius = radiusOf(tier);
        int height = heightOf(tier);
        return dy == 0 || dy == height - 1
                || dx == -radius || dx == radius
                || dz == 0 || dz == 2 * radius;
    }

    /** 找当前结构能匹配的最高等级；0 = 还没搭。 */
    public static int detectTier(Level level, BlockPos core) {
        for (int tier = SIZES.length; tier >= 1; tier--) {
            if (matches(level, core, tier)) {
                return tier;
            }
        }
        return 0;
    }

    /** 逐格检查外壳与岩浆。 */

    /**
     * 燃料源是否就位：一级~三级看炉心那格是不是岩浆（四级以后换成真火熔岩，另行判定）。
     * <p>
     * 只查一格、不扫整个多方块 —— 每 20 刻被方块实体调用一次，必须便宜。
     */
    public static boolean hasFuel(Level level, BlockPos core, int tier) {
        if (tier <= 0 || tier > maxTier()) {
            return false;
        }
        return isFuelBlock(level.getBlockState(at(core, facingOf(level, core), 0, 0, radiusOf(tier))), tier);
    }

    /**
     * 这一格方块能不能当该级熔炉的燃料源。
     * <p>
     * 一~三级是岩浆（原版 {@code minecraft:lava}）；<b>四级要「真火熔岩」</b>——
     * 用户定的口径：四级是最终形态，得用本模组的
     * {@code godsmith:true_fire_lava}（{@code godsmith:true_fire_lava_bucket} 倒出来），
     * 一桶能烧 10000 件物品。低级燃料糊弄不了四级。
     */
    public static boolean isFuelBlock(BlockState state, int tier) {
        if (tier >= 4) {
            return state.is(ModBlocks.TRUE_FIRE_LAVA_BLOCK.get());
        }
        return state.is(Blocks.LAVA);
    }

    public static boolean matches(Level level, BlockPos core, int tier) {
        if (tier < 1 || tier > SIZES.length) {
            return false;
        }
        int radius = radiusOf(tier);
        int height = heightOf(tier);
        Direction facing = facingOf(level, core);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < height; dy++) {
            for (int dz = 0; dz <= 2 * radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (!isShell(dx, dy, dz, tier)) {
                        continue;
                    }
                    cursor.set(at(core, facing, dx, dy, dz));
                    if (cursor.equals(core)) {
                        continue;
                    }
                    if (!level.getBlockState(cursor).is(CASING)) {
                        return false;
                    }
                }
            }
        }
        // 观察窗（正面中层）必须是铁栏杆
        if (!level.getBlockState(at(core, facing, 0, windowOffset(tier).getY(), 0)).is(Blocks.IRON_BARS)) {
            return false;
        }
        // 燃料槽（底层中心后方）必须有对应燃料：一~三级岩浆、四级真火熔岩，都不烧固体燃料
        return isFuelBlock(level.getBlockState(at(core, facingOf(level, core), 0, 0, radiusOf(tier))), tier);
    }

    /**
     * 自动建造：返回**下一格**要补的外壳位置；外壳都齐了就返回缺岩浆的位置；全齐返回 null。
     * <p>
     * 顺序固定为「从地面往上、从正面向后、从左到右」，
     * 这样玩家连点右键时炉子是从地基一层层长起来的，不会出现半空悬着的方块。
     */
    public static BlockPos nextToBuild(Level level, BlockPos core, int tier) {
        int radius = radiusOf(tier);
        int height = heightOf(tier);
        Direction facing = facingOf(level, core);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < height; dy++) {
            for (int dz = 0; dz <= 2 * radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (!isShell(dx, dy, dz, tier)) {
                        continue;
                    }
                    cursor.set(at(core, facing, dx, dy, dz));
                    if (cursor.equals(core)) {
                        continue;
                    }
                    if (!level.getBlockState(cursor).is(CASING)) {
                        return cursor.immutable();
                    }
                }
            }
        }
        BlockPos window = at(core, facing, 0, windowOffset(tier).getY(), 0);
        if (!level.getBlockState(window).is(Blocks.IRON_BARS)) {
            return window;
        }
        BlockPos lava = at(core, facing, 0, 0, radiusOf(tier));
        if (!level.getBlockState(lava).is(Blocks.LAVA)) {
            return lava;
        }
        return null;
    }

    /** 自动建造的顺序位（用于提示「还差多少块」）。 */
    public static int shellCount(int tier) {
        int radius = radiusOf(tier);
        int height = heightOf(tier);
        int total = 0;
        for (int dy = 0; dy < height; dy++) {
            for (int dz = 0; dz <= 2 * radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (isShell(dx, dy, dz, tier)) {
                        total++;
                    }
                }
            }
        }
        return total - 1; // 扣掉核心自己占的那一格
    }

    /** 缺料提示：返回第一处不满足的坐标；全部满足返回 null。 */
    public static String firstMissing(Level level, BlockPos core, int tier) {
        BlockPos next = nextToBuild(level, core, tier);
        if (next == null) {
            return null;
        }
        Direction facing = facingOf(level, core);
        String what = next.equals(at(core, facing, 0, 0, radiusOf(tier))) ? "岩浆"
                : (next.equals(at(core, facing, 0, windowOffset(tier).getY(), 0)) ? "铁栏杆" : "外壳");
        return what + "（" + next.getX() + ", " + next.getY() + ", " + next.getZ() + "）";
    }
}
