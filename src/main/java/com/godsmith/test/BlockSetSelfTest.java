package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * M2-B 方块体系自检：把每个新方块真的放到世界里，再读回来确认。
 *
 * <p>为什么不用「看一眼创造栏有没有图」：方块能被注册、贴图能加载，但 blockstate / 模型写错时
 * 依然会「物品能拿到、放下去是隐形方块」或者「放下就崩」。只有走一遍
 * {@code level.setBlockAndUpdate} + {@code getBlockState().is()} 才能确认这三段都通。</p>
 *
 * <p>墙和楼梯还额外验「连接」：这两者的连接不是模型问题，而是 blockstate 的邻居状态
 * （{@link WallBlock#EAST_WALL} 等、{@link StairBlock#SHAPE}）。测试走**玩家放置那条路径**
 * （{@code Block#getStateForPlacement}），因为连接正是在那里算出来的。</p>
 *
 * <p>门控同其他自检：{@code TestMode.isAutoSelfTest()}，只有 {@code GODSMITH_SELFTEST=true} 才跑。</p>
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class BlockSetSelfTest {

    private static boolean done;

    private BlockSetSelfTest() {
    }

    private static Map<String, DeferredBlock<? extends Block>> blocks() {
        Map<String, DeferredBlock<? extends Block>> map = new LinkedHashMap<>();
        map.put("obsidian_block", ModBlocks.OBSIDIAN_BLOCK);
        map.put("obsidian_bricks", ModBlocks.OBSIDIAN_BRICKS);
        map.put("obsidian_tiles", ModBlocks.OBSIDIAN_TILES);
        map.put("obsidian_pillar", ModBlocks.OBSIDIAN_PILLAR);
        map.put("obsidian_chiseled", ModBlocks.OBSIDIAN_CHISELED);
        map.put("obsidian_slab", ModBlocks.OBSIDIAN_SLAB);
        map.put("obsidian_stairs", ModBlocks.OBSIDIAN_STAIRS);
        map.put("obsidian_wall", ModBlocks.OBSIDIAN_WALL);
        map.put("truefire_block", ModBlocks.TRUEFIRE_BLOCK);
        map.put("truefire_bricks", ModBlocks.TRUEFIRE_BRICKS);
        map.put("truefire_tiles", ModBlocks.TRUEFIRE_TILES);
        map.put("truefire_pillar", ModBlocks.TRUEFIRE_PILLAR);
        map.put("truefire_chiseled", ModBlocks.TRUEFIRE_CHISELED);
        map.put("truefire_slab", ModBlocks.TRUEFIRE_SLAB);
        map.put("truefire_stairs", ModBlocks.TRUEFIRE_STAIRS);
        map.put("truefire_wall", ModBlocks.TRUEFIRE_WALL);
        map.put("obsidian_bricks_slab", ModBlocks.OBSIDIAN_BRICKS_SLAB);
        map.put("obsidian_bricks_stairs", ModBlocks.OBSIDIAN_BRICKS_STAIRS);
        map.put("obsidian_bricks_wall", ModBlocks.OBSIDIAN_BRICKS_WALL);
        map.put("obsidian_tiles_slab", ModBlocks.OBSIDIAN_TILES_SLAB);
        map.put("obsidian_tiles_stairs", ModBlocks.OBSIDIAN_TILES_STAIRS);
        map.put("obsidian_tiles_wall", ModBlocks.OBSIDIAN_TILES_WALL);
        map.put("truefire_bricks_slab", ModBlocks.TRUEFIRE_BRICKS_SLAB);
        map.put("truefire_bricks_stairs", ModBlocks.TRUEFIRE_BRICKS_STAIRS);
        map.put("truefire_bricks_wall", ModBlocks.TRUEFIRE_BRICKS_WALL);
        map.put("truefire_tiles_slab", ModBlocks.TRUEFIRE_TILES_SLAB);
        map.put("truefire_tiles_stairs", ModBlocks.TRUEFIRE_TILES_STAIRS);
        map.put("truefire_tiles_wall", ModBlocks.TRUEFIRE_TILES_WALL);
        map.put("rusted_iron_block", ModBlocks.RUSTED_IRON_BLOCK);
        map.put("rusted_iron_bricks", ModBlocks.RUSTED_IRON_BRICKS);
        map.put("rusted_iron_tiles", ModBlocks.RUSTED_IRON_TILES);
        map.put("rusted_iron_chiseled", ModBlocks.RUSTED_IRON_CHISELED);
        map.put("rusted_iron_pillar", ModBlocks.RUSTED_IRON_PILLAR);
        map.put("rusted_iron_slab", ModBlocks.RUSTED_IRON_SLAB);
        map.put("rusted_iron_stairs", ModBlocks.RUSTED_IRON_STAIRS);
        map.put("rusted_iron_wall", ModBlocks.RUSTED_IRON_WALL);
        map.put("rusted_iron_bricks_slab", ModBlocks.RUSTED_IRON_BRICKS_SLAB);
        map.put("rusted_iron_bricks_stairs", ModBlocks.RUSTED_IRON_BRICKS_STAIRS);
        map.put("rusted_iron_bricks_wall", ModBlocks.RUSTED_IRON_BRICKS_WALL);
        map.put("rusted_iron_tiles_slab", ModBlocks.RUSTED_IRON_TILES_SLAB);
        map.put("rusted_iron_tiles_stairs", ModBlocks.RUSTED_IRON_TILES_STAIRS);
        map.put("rusted_iron_tiles_wall", ModBlocks.RUSTED_IRON_TILES_WALL);
        map.put("star_lantern", ModBlocks.STAR_LANTERN);
        map.put("ember_brazier", ModBlocks.EMBER_BRAZIER);
        map.put("frost_lamp", ModBlocks.FROST_LAMP);
        map.put("sea_lamp", ModBlocks.SEA_LAMP);
        map.put("arc_lamp", ModBlocks.ARC_LAMP);
        map.put("void_lamp", ModBlocks.VOID_LAMP);
        map.put("forge_altar", ModBlocks.FORGE_ALTAR);
        return map;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        if (event.getServer().getTickCount() != 140) {
            return;
        }
        done = true;

        ServerPlayer player = event.getServer().getPlayerList().getPlayers().stream().findFirst().orElse(null);
        if (player == null) {
            Godsmith.LOGGER.warn("[M2B] no player, skip block set self test");
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        BlockPos base = player.blockPosition().offset(4, 0, 0);

        int ok = 0;
        int total = 0;
        for (Map.Entry<String, DeferredBlock<? extends Block>> entry : blocks().entrySet()) {
            total++;
            Block block = entry.getValue().get();
            BlockPos pos = base.offset(0, 0, total - 1);
            ItemStack stack = new ItemStack(block.asItem());
            boolean hasItem = !stack.isEmpty();
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            boolean placed = level.getBlockState(pos).is(block);
            if (placed && hasItem) {
                ok++;
            }
            Godsmith.LOGGER.info("[M2B] block id={} item={} placed={} state={}",
                    entry.getKey(), hasItem, placed, level.getBlockState(pos));
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        Godsmith.LOGGER.info("[M2B] block set result ok={} total={}", ok, total);

        checkLampsAndAltar(level, player, base);
        checkConnections(level, player, base);
    }

    /**
     * 灯的亮度与祭坛的七态：这两件事光「能放下」看不出来。
     *
     * <p>灯要读 {@code BlockState#getLightEmission}，祭坛要逐个 {@code setValue(BOSS, i)} 写进去再读回来，
     * 否则 blockstate 少写一个变体、或 lightLevel 忘了接，日志里全是 placed=true 但实际是暗的/只有一种形态。
     */
    private static void checkLampsAndAltar(ServerLevel level, ServerPlayer player, BlockPos base) {
        Map<String, Integer> lamps = new java.util.LinkedHashMap<>();
        lamps.put("star_lantern", 10);
        lamps.put("ember_brazier", 15);
        lamps.put("frost_lamp", 7);
        lamps.put("sea_lamp", 10);
        lamps.put("arc_lamp", 15);
        lamps.put("void_lamp", 5);
        int lampOk = 0;
        int row = 0;
        for (Map.Entry<String, Integer> entry : lamps.entrySet()) {
            BlockPos pos = base.offset(2, 1, row++);
            Block block = ModBlocks.BLOCKS.getEntries().stream()
                    .filter(d -> d.getId().getPath().equals(entry.getKey()))
                    .findFirst().map(d -> (Block) d.get()).orElse(null);
            if (block == null) {
                Godsmith.LOGGER.warn("[M2B] lamp id={} missing", entry.getKey());
                continue;
            }
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            int light = level.getBlockState(pos).getLightEmission(level, pos);
            boolean lampPass = light == entry.getValue();
            if (lampPass) {
                lampOk++;
            }
            Godsmith.LOGGER.info("[M2B] lamp id={} light={} expect={} ok={}",
                    entry.getKey(), light, entry.getValue(), lampPass);
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        Godsmith.LOGGER.info("[M2B] lamp result ok={} total={}", lampOk, lamps.size());

        // 火盆是「非满格方块」：光等级对还不够，还要确认碰撞形状真的不是整格、也不是空的。
        // 这两个布尔值合起来才说明「模型改了、方块类也改了」；只改模型不改类会拿到满格碰撞盒，
        // 只改类不改模型会看得见摸不到（方块宽 14 像素，站在盆沿上会直接掉下去）。
        BlockPos brazierPos = base.offset(4, 1, 0);
        level.setBlockAndUpdate(brazierPos, ModBlocks.EMBER_BRAZIER.get().defaultBlockState());
        BlockState brazierState = level.getBlockState(brazierPos);
        var brazierShape = brazierState.getShape(level, brazierPos);
        boolean brazierFull = brazierState.isCollisionShapeFullBlock(level, brazierPos);
        boolean brazierShapeOk = !brazierShape.isEmpty() && !brazierShape.equals(Shapes.block());
        Godsmith.LOGGER.info("[M2B] brazier full_block={} shape_empty={} shape_ok={} height={}",
                brazierFull, brazierShape.isEmpty(), brazierShapeOk, brazierShape.max(net.minecraft.core.Direction.Axis.Y));
        level.setBlockAndUpdate(brazierPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

        int altarOk = 0;
        for (int boss = 0; boss <= 6; boss++) {
            BlockPos pos = base.offset(3, 1, boss);
            BlockState state = ModBlocks.FORGE_ALTAR.get().defaultBlockState()
                    .setValue(com.godsmith.block.ForgeAltarBlock.BOSS, boss);
            level.setBlockAndUpdate(pos, state);
            boolean pass = level.getBlockState(pos).is(ModBlocks.FORGE_ALTAR.get())
                    && level.getBlockState(pos).getValue(com.godsmith.block.ForgeAltarBlock.BOSS) == boss;
            if (pass) {
                altarOk++;
            }
            Godsmith.LOGGER.info("[M2B] altar boss={} placed={}", boss, pass);
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        Godsmith.LOGGER.info("[M2B] altar result ok={} total=7", altarOk);
    }

    /**
     * 墙与楼梯的「连接」是 blockstate 的邻居状态，必须按玩家放置路径来验。
     *
     * <p>注意：不要用 {@code setBlockAndUpdate(pos, defaultBlockState())} 之后指望邻居自己刷新——
     * 那样放出来的墙永远 {@code east=none}、楼梯永远 {@code shape=straight}，
     * 看起来像「连接坏了」，其实只是没走 {@code getStateForPlacement} 那条算连接的路径。</p>
     */
    private static void checkConnections(ServerLevel level, ServerPlayer player, BlockPos base) {
        // 先清出一片空气：测试点若落在山体里，setBlock 会失败，同样会得到假失败
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 0; dy <= 8; dy++) {
                    level.setBlockAndUpdate(base.offset(dx, dy, dz),
                            net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            }
        }

        ItemStack wallStack = new ItemStack(ModBlocks.OBSIDIAN_WALL.get());
        BlockPos wallA = base.offset(0, 3, 0);
        BlockPos wallB = wallA.east();
        BlockState wallBState = placement(level, player, wallB, wallStack, 0.0F);
        level.setBlockAndUpdate(wallB, wallBState);
        BlockState wallAState = placement(level, player, wallA, wallStack, 0.0F);
        level.setBlockAndUpdate(wallA, wallAState);
        boolean linkedEast = wallAState.getValue(WallBlock.EAST_WALL) != WallSide.NONE;
        boolean neighbourInWallsTag = level.getBlockState(wallB).is(net.minecraft.tags.BlockTags.WALLS);
        boolean selfInWallsTag = ModBlocks.OBSIDIAN_WALL.get().defaultBlockState().is(net.minecraft.tags.BlockTags.WALLS);

        // 叠第二层：同层两个都要叠，否则上面那层东侧本来就没有邻居，连不上是正确行为。
        // 旧 blockstate（侧面条件多了 up=false）在这一步会断：叠起来后只剩 post。
        level.setBlockAndUpdate(wallB.above(), placement(level, player, wallB.above(), wallStack, 0.0F));
        level.setBlockAndUpdate(wallA.above(), placement(level, player, wallA.above(), wallStack, 0.0F));
        BlockState stacked = level.getBlockState(wallA.above());
        boolean stackedLinked = stacked.getValue(WallBlock.EAST_WALL) != WallSide.NONE && stacked.getValue(WallBlock.UP);

        ItemStack stairStack = new ItemStack(ModBlocks.OBSIDIAN_STAIRS.get());
        BlockPos stairA = base.offset(0, 6, 0);
        BlockPos stairB = stairA.east();
        // 玩家朝东放 B（B 的正面朝西），于是 B 的背面贴住 A 的东侧 = 一个左/右转角
        level.setBlockAndUpdate(stairB, placement(level, player, stairB, stairStack, 90.0F));
        BlockState stairAState = placement(level, player, stairA, stairStack, 180.0F);
        level.setBlockAndUpdate(stairA, stairAState);
        // 楼梯的 SHAPE 只由「朝向轴上的邻居」决定：A 朝北时，东侧的 B 不参与 A 的形状计算，
        // 反而是 B（朝西、A 在它北侧）会变成 outer/inner。断言要落在真正该变形的那一个上。
        StairsShape corner = level.getBlockState(stairB).getValue(StairBlock.SHAPE);
        boolean cornerOk = corner != StairsShape.STRAIGHT;

        Godsmith.LOGGER.info("[M2B] wall linked_east={} neighbour_tag={} self_tag={} state={} neighbour={}",
                linkedEast, neighbourInWallsTag, selfInWallsTag, wallAState, level.getBlockState(wallB));
        Godsmith.LOGGER.info("[M2B] wall stacked_linked={} state={}", stackedLinked, stacked);
        Godsmith.LOGGER.info("[M2B] stairs corner_shape={} corner_ok={} corner={} straight={}",
                corner, cornerOk, level.getBlockState(stairB), stairAState);

        for (BlockPos pos : new BlockPos[]{wallA, wallA.above(), wallB, wallB.above(), stairA, stairB}) {
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
    }

    /** 按「玩家站在该位置、朝 yaw 看、手里拿着 stack」算出来的放置状态（连接属性都在这一步算）。 */
    private static BlockState placement(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack stack, float yaw) {
        float oldYaw = player.getYRot();
        float oldHead = player.getYHeadRot();
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        try {
            // 命中点必须是**目标格本身**：写成 pos.below() 会让 getClickedPos() 指向下面那格，
            // 算出来的是「下面那格放墙」的连接状态，于是永远 east=none（曾为此白跑两轮自检）。
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
            BlockState state = ((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock().getStateForPlacement(context);
            if (state != null) {
                return state;
            }
            return level.getBlockState(pos);
        } finally {
            player.setYRot(oldYaw);
            player.setYHeadRot(oldHead);
        }
    }
}
