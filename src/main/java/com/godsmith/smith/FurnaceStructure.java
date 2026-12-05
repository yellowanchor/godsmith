package com.godsmith.smith;

import com.godsmith.Godsmith;
import com.godsmith.block.MaterialFurnaceCoreBlock;
import com.godsmith.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 模块：多方块 —— 材料熔炉的成型判定与「缺哪一格」的自动建造顺序。
 *
 * <p>四级共用同一套判定框架，差别只在三个参数：**尺寸**、**外壳材料**、**燃料池大小**：
 *
 * <table border="1">
 *   <caption>炉级参数（docs/多方块结构.md §二·A）</caption>
 *   <tr><th>等级</th><th>尺寸</th><th>外壳</th><th>燃料池</th><th>燃料</th></tr>
 *   <tr><td>一级</td><td>3×3×3</td><td>{@code #godsmith:furnace_casing/tier1}</td><td>1×1</td><td>岩浆</td></tr>
 *   <tr><td>二级</td><td>5×4×5</td><td>{@code .../tier2}</td><td>2×2</td><td>岩浆</td></tr>
 *   <tr><td>三级</td><td>7×5×7</td><td>{@code .../tier3}</td><td>3×3</td><td>岩浆</td></tr>
 *   <tr><td>四级</td><td>9×6×9</td><td>{@code .../tier4}</td><td>3×3</td><td>真火熔岩</td></tr>
 * </table>
 *
 * <p>为什么要按级分标签：用户定的规则是「**每一级都重新建造**」（外壳材料不同、池子大小不同）。
 * 分标签之后，「手持材料就知道玩家想搭几级」—— 拿耐火砖点核心就是二级，拿玄石砖就是三级，
 * 不需要先在界面上选等级；等方块体系（134 个方块）落地，只改标签 JSON，这段代码不用动。
 *
 * <p>坐标约定（相对核心，核心自己是 (0,0,0)）：
 * <pre>
 *   dx ∈ [-r, r]   左右
 *   dy ∈ [0, h-1]  从地面到屋顶
 *   dz ∈ [0, 2r]   从正面(z=0)到背面(z=2r)
 * </pre>
 */
public final class FurnaceStructure {
    private FurnaceStructure() {
    }

    /** 任意一级的外壳（用于「这东西能不能当外壳」这类不关心等级的判断）。 */
    public static final TagKey<Block> CASING = tag("furnace_casing");

    /** 分级外壳标签：tier1 ~ tier4。 */
    private static final TagKey<Block>[] CASING_BY_TIER = new TagKey[]{
            tag("furnace_casing/tier1"),
            tag("furnace_casing/tier2"),
            tag("furnace_casing/tier3"),
            tag("furnace_casing/tier4"),
    };

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, Godsmith.id(path));
    }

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

    /** 该级的外壳标签。 */
    public static TagKey<Block> casingTag(int tier) {
        int index = Math.max(1, Math.min(SIZES.length, tier)) - 1;
        return CASING_BY_TIER[index];
    }

    /** 这一格方块是不是该级的外壳材料。 */
    public static boolean isCasing(BlockState state, int tier) {
        return state.is(casingTag(tier));
    }

    /**
     * 这格方块属于哪一级的外壳材料；不属于任何一级返回 0。
     * <p>
     * 用途：玩家手持材料右键核心时，用它反推「想搭几级炉」。
     */
    public static int tierOfCasing(BlockState state) {
        for (int tier = SIZES.length; tier >= 1; tier--) {
            if (state.is(casingTag(tier))) {
                return tier;
            }
        }
        return 0;
    }

    /**
     * 把「以核心为原点、+z 指向炉子背面」的局部坐标换算成世界坐标。
     * <p>
     * 为什么不直接用 {@code core.offset(dx, dy, dz)}：核心是有朝向的方块（正面朝玩家），
     * 玩家从东边放核心时，炉子的背面是西边 —— 局部 +z 必须跟着 {@code facing} 旋转，
     * 否则燃料池会跑到玩家这一侧（看上去就是「炉子反了」）。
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

    /** 燃料池边长：一级 1、二级 2、三四级 3。 */
    public static int poolSize(int tier) {
        return switch (tier) {
            case 1 -> 1;
            case 2 -> 2;
            default -> 3;
        };
    }

    /** 燃料池在水平方向上的起始偏移（偶数边长时取 0，即从中心往 +x/+z 铺）。 */
    public static int poolStart(int tier) {
        return -((poolSize(tier) - 1) / 2);
    }

    /** 燃料池的每一格（相对核心的 dx/dz，dy 恒为 0）。 */
    public static List<int[]> poolCells(int tier) {
        int size = poolSize(tier);
        int start = poolStart(tier);
        int radius = radiusOf(tier);
        List<int[]> cells = new ArrayList<>(size * size);
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                cells.add(new int[]{start + i, radius + start + j});
            }
        }
        return cells;
    }

    /** 燃料池中第一格的世界坐标（提示/自检用）。 */
    public static BlockPos poolOrigin(int tier) {
        int[] first = poolCells(tier).get(0);
        return new BlockPos(first[0], 0, first[1]);
    }

    /** 观察窗：中间层正面中间那一格，结构要求是铁栏杆。 */
    public static BlockPos windowOffset(int tier) {
        return new BlockPos(0, Math.min(1, heightOf(tier) - 2), 0);
    }

    /** 某一格是不是燃料池（不算外壳）。 */
    public static boolean isPoolSlot(int dx, int dy, int dz, int tier) {
        if (dy != 0) {
            return false;
        }
        int size = poolSize(tier);
        int start = poolStart(tier);
        int radius = radiusOf(tier);
        return dx >= start && dx < start + size
                && dz >= radius + start && dz < radius + start + size;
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
        if (isPoolSlot(dx, dy, dz, tier) || isWindowSlot(dx, dy, dz, tier)) {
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

    /**
     * 燃料源是否就位：池子里每一格都必须是该级允许的燃料。
     * <p>
     * 池子只有 1~9 格，每 20 刻扫一次可以接受；不扫整个多方块。
     */
    public static boolean hasFuel(Level level, BlockPos core, int tier) {
        if (tier <= 0 || tier > maxTier()) {
            return false;
        }
        Direction facing = facingOf(level, core);
        for (int[] cell : poolCells(tier)) {
            BlockPos pos = at(core, facing, cell[0], 0, cell[1]);
            if (!isFuelBlock(level.getBlockState(pos), tier)) {
                return false;
            }
        }
        return true;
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
                    if (!isCasing(level.getBlockState(cursor), tier)) {
                        return false;
                    }
                }
            }
        }
        // 观察窗（正面中层）必须是铁栏杆
        if (!level.getBlockState(at(core, facing, 0, windowOffset(tier).getY(), 0)).is(Blocks.IRON_BARS)) {
            return false;
        }
        // 燃料池：每格都要是燃料（一~三级岩浆、四级真火熔岩）
        return hasFuel(level, core, tier);
    }

    /**
     * 自动建造：返回**下一格**要补的外壳位置；外壳都齐了就返回观察窗 / 燃料池的缺口；全齐返回 null。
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
                    BlockState here = level.getBlockState(cursor);
                    if (!isCasing(here, tier) && here.canBeReplaced()) {
                        // 只挑「空的」格子：被箱子/火把等占住的格子跳过，
                        // 否则自动搭建会卡在同一格无限空点（玩家看到的是「一直点没反应」）
                        return cursor.immutable();
                    }
                }
            }
        }
        BlockPos window = at(core, facing, 0, windowOffset(tier).getY(), 0);
        BlockState windowState = level.getBlockState(window);
        if (!windowState.is(Blocks.IRON_BARS) && windowState.canBeReplaced()) {
            return window;
        }
        for (int[] cell : poolCells(tier)) {
            BlockPos pos = at(core, facing, cell[0], 0, cell[1]);
            BlockState here = level.getBlockState(pos);
            if (!isFuelBlock(here, tier) && here.canBeReplaced()) {
                return pos;
            }
        }
        return null;
    }

    /** 自动建造的方块总数（外壳 + 观察窗 + 燃料池，扣掉核心自己）。 */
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
        return total - 1 + 1 + poolCells(tier).size(); // 扣核心、加铁栏杆、加燃料池
    }

    /** 缺料提示：返回第一处不满足的坐标；全部满足返回 null。 */
    public static String firstMissing(Level level, BlockPos core, int tier) {
        BlockPos next = nextToBuild(level, core, tier);
        if (next == null) {
            return null;
        }
        Direction facing = facingOf(level, core);
        int radius = radiusOf(tier);
        String what;
        if (next.equals(at(core, facing, 0, windowOffset(tier).getY(), 0))) {
            what = "铁栏杆";
        } else if (next.getY() == core.getY() && isInsidePool(level, core, facing, next, tier)) {
            what = tier >= 4 ? "真火熔岩" : "岩浆";
        } else {
            what = "外壳";
        }
        return what + "（" + next.getX() + ", " + next.getY() + ", " + next.getZ() + "）";
    }

    /** next 这一格是不是本级的燃料池格子。 */
    private static boolean isInsidePool(Level level, BlockPos core, Direction facing, BlockPos next, int tier) {
        for (int[] cell : poolCells(tier)) {
            if (at(core, facing, cell[0], 0, cell[1]).equals(next)) {
                return true;
            }
        }
        return false;
    }
}
