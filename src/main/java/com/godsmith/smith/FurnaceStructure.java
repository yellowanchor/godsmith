package com.godsmith.smith;

import com.godsmith.Godsmith;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 模块：多方块 —— 材料熔炉的成型判定。
 * <p>
 * 判定规则（四级共用一套，只是尺寸不同）：
 * <ul>
 *   <li>核心方块位于**正面最下层的中间**，玩家站在正面就能右键到它；</li>
 *   <li>结构是一个「空心盒子」：外壳每一格必须是 {@code #godsmith:furnace_casing}（石砖 / 耐火砖），
 *       内部可以是空气，不检查；</li>
 *   <li>逐级扩建不拆重建：外层壳补满就自动升到能匹配的最高等级。</li>
 * </ul>
 *
 * <p>为什么只检查「外壳」而不检查内部：内部要放燃料与料，玩家必然在里面摆东西；
 * 一旦把内部也写成条件，玩家往里放个箱子结构就散了 —— 这是多方块机器最常见的坑。
 */
public final class FurnaceStructure {
    private FurnaceStructure() {
    }

    /** 外壳允许的方块：石砖系列 + 本模组耐火砖（后续方块体系落地后再补）。 */
    public static final TagKey<Block> CASING = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            Godsmith.id("furnace_casing"));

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

    /** 给提示用：返回某一级的「宽×高×宽」描述。 */
    public static String describe(int tier) {
        if (tier < 1 || tier > SIZES.length) {
            return "?";
        }
        int[] size = SIZES[tier - 1];
        return size[0] + "×" + size[1] + "×" + size[0];
    }

    /**
     * 找出当前结构能匹配的最高等级。
     *
     * @return 1~4；0 表示一格外壳都不满足（还没搭）
     */
    public static int detectTier(Level level, BlockPos core) {
        for (int tier = SIZES.length; tier >= 1; tier--) {
            if (matches(level, core, tier)) {
                return tier;
            }
        }
        return 0;
    }

    /**
     * 逐格检查某一级的外壳。
     *
     * @param level 世界
     * @param core  核心方块位置（也就是正面底层中间那一格）
     * @param tier  1~4
     */
    public static boolean matches(Level level, BlockPos core, int tier) {
        if (tier < 1 || tier > SIZES.length) {
            return false;
        }
        int[] size = SIZES[tier - 1];
        int radius = (size[0] - 1) / 2;
        int height = size[1];

        // 核心自己站在正面底层中间：z 从 0（正面）到 2r（背面），y 从 0（底）到 h-1（顶）
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < height; dy++) {
            for (int dz = 0; dz <= 2 * radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    boolean shell = dy == 0 || dy == height - 1
                            || dx == -radius || dx == radius
                            || dz == 0 || dz == 2 * radius;
                    if (!shell) {
                        continue; // 内部不检查
                    }
                    cursor.set(core.getX() + dx, core.getY() + dy, core.getZ() + dz);
                    if (cursor.equals(core)) {
                        continue; // 核心那一格当然不是外壳方块
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (!state.is(CASING)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * 缺料提示：返回第一处不满足的坐标与应该放的方块，便于玩家照着补。
     *
     * @return 例如 {@code "缺外壳（12, 64, -3）"}；全部满足时返回 {@code null}
     */
    public static String firstMissing(Level level, BlockPos core, int tier) {
        if (tier < 1 || tier > SIZES.length) {
            return null;
        }
        int[] size = SIZES[tier - 1];
        int radius = (size[0] - 1) / 2;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < size[1]; dy++) {
            for (int dz = 0; dz <= 2 * radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    boolean shell = dy == 0 || dy == size[1] - 1
                            || dx == -radius || dx == radius
                            || dz == 0 || dz == 2 * radius;
                    if (!shell) {
                        continue;
                    }
                    cursor.set(core.getX() + dx, core.getY() + dy, core.getZ() + dz);
                    if (cursor.equals(core)) {
                        continue;
                    }
                    if (!level.getBlockState(cursor).is(CASING)) {
                        return cursor.getX() + ", " + cursor.getY() + ", " + cursor.getZ();
                    }
                }
            }
        }
        return null;
    }
}
