package com.godsmith.worldgen;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 模块：世界生成自检器（强制生成远处区块并统计本模组 24 种矿各出现多少块）。
 * <p>
 * 为什么单独抽成一个类：命令（{@code /godsmith worldgen scan}）与自动自检
 * （{@code test/WorldgenSelfTest}）要走**同一段代码**，否则「命令能扫出矿、自检扫不出」
 * 这种不一致会浪费一整轮排查时间。
 * <p>
 * 为什么偏移到区块 (200,200)：存档原点附近的区块早就生成完了，数据包新加的矿只影响
 * **之后**生成的区块；在原点扫描等于永远看不到新矿，很容易被误判成「世界生成没生效」。
 */
public final class WorldgenScan {

    private WorldgenScan() {
    }

    // 注意：这个坐标是「一次性」的——扫过一次就等于把那片区域生成完了，
    // 下次再扫同一片区域拿到的当然是老地形（里面没有后来才加的数据包改动）。
    // 所以每轮验证要挪一个没扫过的起点（200 → 400 → 600…），并把坐标写进提交说明。
    private static final int BASE_CHUNK_X = 800;
    private static final int BASE_CHUNK_Z = 800;

    /**
     * 扫描结果：每个矿方块 id → 出现次数。没出现的矿不在 map 里（调用方用 getOrDefault 补 0）。
     * <p>
     * {@code stone} / {@code coal} 是「对照物」：如果石头有、原版煤矿有，而我们的矿是 0，
     * 说明 biome modifier 没生效；如果连石头都是 0，说明区块根本没生成（扫描逻辑/区块源有问题）。
     */
    public record Result(ResourceLocation dimension, long chunks, long millis,
                         Map<ResourceLocation, Integer> counts, long stone, long coal, long deepslate,
                         String firstChunkStatus, int nonEmptySections, long[] bands) {

        public int count(ResourceLocation id) {
            return counts.getOrDefault(id, 0);
        }

        public int total() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }

        /** 24 种矿里「一块都没生成」的矿数量（0 = 世界生成完全生效）。 */
        public int missingKinds() {
            int missing = 0;
            for (var block : ModBlocks.ORES.values()) {
                if (count(block.getId()) == 0) {
                    missing++;
                }
            }
            return missing;
        }
    }

    /**
     * 在 {@code radius × radius} 个区块（以 (200,200) 为起点）上强制生成并统计。
     *
     * @param radius 1–12；4 大约 16 个区块，dev 环境耗时通常 &lt; 1 秒
     */
    public static Result scan(ServerLevel level, int radius) {
        return scan(level, radius, BASE_CHUNK_X, BASE_CHUNK_Z);
    }

    /**
     * 指定起点版本：自检用它换一片没扫过的区域做「重试扫描」。
     * 同一片区域扫第二次拿到的永远是第一次生成的地形，看不出数据包改动。
     */
    public static Result scan(ServerLevel level, int radius, int baseX, int baseZ) {
        // 只保留本模组的矿方块，避免把调色板里成千上万的原版方块也计入统计
        Set<Block> ours = new HashSet<>();
        ModBlocks.ORES.values().forEach(ore -> ours.add(ore.get()));

        Map<ResourceLocation, Integer> counts = new TreeMap<>();
        long start = System.nanoTime();
        long chunkCount = 0;
        long stone = 0;
        long[] bands = new long[20];
        long deepslate = 0;
        long coal = 0;
        int nonEmpty = 0;
        String firstStatus = "";

        for (int dx = 0; dx < radius; dx++) {
            for (int dz = 0; dz < radius; dz++) {
                // getChunk(x, z) 会自动把区块生成到 FULL 状态，等价于「玩家走到这里」
                LevelChunk chunk = level.getChunk(baseX + dx, baseZ + dz);
                chunkCount++;
                if (firstStatus.isEmpty()) {
                    firstStatus = chunk.getPersistedStatus().getName();
                }
                LevelChunkSection[] sections = chunk.getSections();
                for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
                    LevelChunkSection section = sections[sectionIndex];
                    if (section == null || section.hasOnlyAir()) {
                        continue; // 全空气区段占绝大多数，先跳过能省掉大部分扫描
                    }
                    // 段的世界 Y = 维度最低段 + 段下标（1.21.1 的 LevelChunkSection 没有 getSectionY）。
                    int sectionBaseY = (level.getMinSection() + sectionIndex) * 16;
                    nonEmpty++;
                    for (int y = 0; y < 16; y++) {
                        for (int x = 0; x < 16; x++) {
                            for (int z = 0; z < 16; z++) {
                                BlockState state = section.getBlockState(x, y, z);
                                Block block = state.getBlock();
                                if (block == Blocks.STONE) {
                                    stone++;
                                } else if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE) {
                                    coal++;
                                } else if (block == Blocks.DEEPSLATE) {
                                    deepslate++;
                                } else if (block == Blocks.NETHERRACK) {
                                    // 下界没有石头/煤：用「地面方块」计数代表「地形里确实有可替换的基岩层」，
                                    // 否则分不清「没生成」和「目标方块本来就不在这个高度」。
                                    stone++;
                                    bands[Math.min(19, Math.max(0, (sectionBaseY + y + 64) / 10))]++;
                                } else if (block == Blocks.END_STONE) {
                                    stone++;
                                }
                                if (!ours.contains(block)) {
                                    continue;
                                }
                                counts.merge(BuiltInRegistries.BLOCK.getKey(block), 1, Integer::sum);
                            }
                        }
                    }
                }
            }
        }

        long millis = (System.nanoTime() - start) / 1_000_000L;
        return new Result(level.dimension().location(), chunkCount, millis, counts, stone, coal, deepslate,
                firstStatus, nonEmpty, bands);
    }

    /** 把一次扫描结果写成日志（命令与自检共用同一种格式，方便 grep）。 */
    public static void log(String tag, Result result) {
        Godsmith.LOGGER.info("[{}] 维度={} 区块={} 耗时={}ms 矿石总数={}",
                tag, result.dimension(), result.chunks(), result.millis(), result.total());
        // 对照物：判断「区块没生成」还是「biome modifier 没生效」
        Godsmith.LOGGER.info("[{}] 对照：石头={} 原版煤矿={} 首区块状态={} 非空区段={}",
                tag, result.stone(), result.coal(), result.firstChunkStatus(), result.nonEmptySections());
        Godsmith.LOGGER.info("[{}] 对照2：深板岩={}（深板岩层有料，稀有深板岩矿才有机会出现）", tag, result.deepslate());
        long bandTotal = 0L;
        for (long b : result.bands()) {
            bandTotal += b;
        }
        if (bandTotal > 0L) {
            // 下界高度定位：原初（Y90+）与真火（Y118+）都贴着天花板，先看下界岩到底堆在哪一层，
            // 免得把「那一层本来就是空的」误判成「特征没生效」。
            StringBuilder bands = new StringBuilder();
            for (int i = 0; i < result.bands().length; i++) {
                if (result.bands()[i] > 0L) {
                    bands.append(i * 10 - 64).append('~').append(i * 10 - 55).append('=').append(result.bands()[i]).append(' ');
                }
            }
            Godsmith.LOGGER.info("[{}] 下界岩按Y段：{}", tag, bands.toString().trim());
        }
        for (var entry : ModBlocks.ORES.entrySet()) {
            ResourceLocation id = entry.getValue().getId();
            Godsmith.LOGGER.info("[{}] {} 生成数量={}", tag, id, result.count(id));
            Godsmith.LOGGER.info("[SCAN] ore={} n={}", id, result.count(id));
        }
        Godsmith.LOGGER.info("[{}] 结论：{} / {} 种矿出现（缺失={}）",
                tag, ModBlocks.ORES.size() - result.missingKinds(), ModBlocks.ORES.size(),
                result.missingKinds());
        // 纯 ASCII 摘要行：中文日志在 C:\tmp\mcclient*.log 里会变成 U+FFFD，
        // 只留 ASCII 字段（dim/chunks/ores/stone/coal/missing）才能被脚本稳定解析。
        Godsmith.LOGGER.info("[SCAN] dim={} chunks={} ores={} stone={} coal={} nonEmpty={} missing={} ms={}",
                result.dimension(), result.chunks(),
                result.counts().values().stream().mapToInt(Integer::intValue).sum(),
                result.stone(), result.coal(), result.nonEmptySections(), result.missingKinds(), result.millis());
    }
}
