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
import net.minecraft.world.level.block.Blocks;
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

    /**
     * 检查「id 里的形状」与「Java 方块类」是否一致。
     * <p>
     * 只看「放得下」是不够的：方块类错了，服务端 setBlock 依然成功、{@code is(block)} 依然为 true，
     * 但客户端按 blockstate 里的 multipart（墙的 up/north/...）找属性找不到 → 整片紫黑。
     * 这里按 id 后缀断言类，能在一秒内抓出这种错。
     */
    private static void checkShapeClasses() {
        int ok = 0;
        int total = 0;
        for (var entry : ModBlocks.FAMILY_BLOCKS.entrySet()) {
            String id = entry.getKey();
            Block block = entry.getValue().get();
            String expect = id.endsWith("_wall") ? "WallBlock"
                    : id.endsWith("_slab") ? "SlabBlock"
                    : id.endsWith("_stairs") ? "StairBlock"
                    : id.endsWith("_pillar") ? "RotatedPillarBlock"
                    : "Block";
            String actual = block.getClass().getSimpleName();
            boolean match = actual.equals(expect) || (expect.equals("Block") && actual.equals("Block"));
            if (!match) {
                Godsmith.LOGGER.error("[M2B] shape-class id={} expect={} actual={}", id, expect, actual);
            }
            if (match) ok++;
            total++;
        }
        Godsmith.LOGGER.info("[M2B] shape-class ok={} total={}", ok, total);
    }

    /** 自然方块 28 的专项检查（石材标签 / 晶簇亮度与形状 / 植物底座判定）。 */
    private static void checkNatural(ServerLevel level, ServerPlayer player, BlockPos base) {
        int ok = 0;
        int total = 0;
        // 1) 石材：这两个必须需要下界合金镐
        for (String id : new String[]{"void_stone", "starfall_rock"}) {
            var block = ModBlocks.NATURAL_BLOCKS.get(id).get();
            boolean needsDiamond = block.defaultBlockState().is(
                    net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL);
            Godsmith.LOGGER.info("[M2B] natural-stone id={} needs_diamond={}", id, needsDiamond);
            total++;
            if (needsDiamond) ok++;
        }
        // 2) 晶簇：亮度对、形状不是整格
        var clusters = Map.of("stardust_cluster", 10, "ice_crystal", 7, "sea_crystal", 8,
                "thunder_crystal", 12, "void_crystal", 6, "bone_crystal", 5);
        int slot = 0;
        for (var entry : clusters.entrySet()) {
            BlockPos pos = base.offset(2 + slot, 1, 6);
            Block block = ModBlocks.NATURAL_BLOCKS.get(entry.getKey()).get();
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var state = level.getBlockState(pos);
            int light = state.getLightEmission(level, pos);
            double shapeTop = state.getShape(level, pos).max(net.minecraft.core.Direction.Axis.Y);
            boolean lightOk = light == entry.getValue();
            boolean shapeOk = shapeTop > 0 && shapeTop < 1.0;
            Godsmith.LOGGER.info("[M2B] natural-cluster id={} light={} expect={} shape_top={} ok={}",
                    entry.getKey(), light, entry.getValue(), shapeTop, lightOk && shapeOk);
            total++;
            if (lightOk && shapeOk) ok++;
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            slot++;
        }
        // 3) 植物：合法底座 vs 草方块
        var plants = Map.of(
                "stardust_moss", "starfall_rock",
                "frost_grass", "frost_stone",
                "sea_tendril", "abyss_stone",
                "thunder_vine", "thunder_crystal",
                "void_mycelium", "void_stone",
                "ember_bloom", "ember_stone");
        int index = 0;
        for (var entry : plants.entrySet()) {
            BlockPos basePos = base.offset(-2, 1, 6 + index);
            BlockPos pos = basePos.above();
            Block soil = ModBlocks.NATURAL_BLOCKS.get(entry.getValue()).get();
            Block plant = ModBlocks.NATURAL_BLOCKS.get(entry.getKey()).get();
            level.setBlockAndUpdate(basePos, soil.defaultBlockState());
            boolean onSoil = plant.defaultBlockState().canSurvive(level, pos);
            level.setBlockAndUpdate(basePos, Blocks.GRASS_BLOCK.defaultBlockState());
            boolean onGrass = plant.defaultBlockState().canSurvive(level, pos);
            boolean plantOk = plant instanceof com.godsmith.block.NaturalPlantBlock;
            boolean pass = onSoil && !onGrass && plantOk;
            Godsmith.LOGGER.info("[M2B] natural-plant id={} base={} on_soil={} on_grass={} class_ok={} ok={}",
                    entry.getKey(), entry.getValue(), onSoil, onGrass, plantOk, pass);
            total++;
            if (pass) ok++;
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(basePos, Blocks.AIR.defaultBlockState());
            index++;
        }
        Godsmith.LOGGER.info("[M2B] natural result ok={} total={}", ok, total);
    }

    /** 骨栅栏连接检查：放两段相邻，读 blockstate 的 east 属性是否为 true。 */
    private static void checkFence(ServerLevel level, BlockPos base) {
        Block fence = ModBlocks.DECOR_BLOCKS.get("bone_fence").get();
        BlockPos a = base.offset(-4, 1, 8);
        BlockPos b = a.east();
        level.setBlockAndUpdate(a, fence.defaultBlockState());
        level.setBlockAndUpdate(b, fence.defaultBlockState());
        // 邻居变化后要让它重算连接（setBlockAndUpdate 会调 updateShape，这里再读一次状态）
        var stateA = level.getBlockState(a);
        boolean tagged = stateA.is(net.minecraft.tags.BlockTags.FENCES);
        boolean east = stateA.hasProperty(net.minecraft.world.level.block.FenceBlock.EAST)
                && stateA.getValue(net.minecraft.world.level.block.FenceBlock.EAST);
        Godsmith.LOGGER.info("[M2B] fence tagged={} connected_east={} state={}", tagged, east, stateA);
        level.setBlockAndUpdate(a, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
        Godsmith.LOGGER.info("[M2B] fence result ok={}", tagged && east);
    }

    private static Map<String, DeferredBlock<? extends Block>> blocks() {
        Map<String, DeferredBlock<? extends Block>> map = new LinkedHashMap<>();
        // 家族方块统一走 ModBlocks.FAMILY_BLOCKS（9 家族 × 14 形状），自检不再逐条复制清单
        map.putAll(ModBlocks.FAMILY_BLOCKS);
        map.putAll(ModBlocks.NATURAL_BLOCKS);
        map.putAll(ModBlocks.DECOR_BLOCKS);
        map.putAll(ModBlocks.FUNCTION_BLOCKS);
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
            boolean placed = false;
            try {
                level.setBlockAndUpdate(pos, block.defaultBlockState());
                placed = level.getBlockState(pos).is(block);
            } catch (RuntimeException e) {
                // 例如方块忘了把属性加进 stateDefinition：setValue 会抛 IllegalArgumentException
                Godsmith.LOGGER.error("[M2B] block id={} place failed: {}", entry.getKey(), e.toString());
            }
            if (placed && hasItem) {
                ok++;
            }
            Godsmith.LOGGER.info("[M2B] block id={} item={} placed={} state={}",
                    entry.getKey(), hasItem, placed, level.getBlockState(pos));
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        Godsmith.LOGGER.info("[M2B] block set result ok={} total={}", ok, total);

        checkShapeClasses();
        checkNatural(level, player, base);
        checkFence(level, base);
        checkChainAndPipe(level, base);
        // 每段单独 try/catch：某件方块自己的 bug 只该让这一段变红，不能把整个客户端带崩。
        // 2026-12-06 实测教训：forge_bellows 少了 FACING 属性，setValue 抛 IllegalArgumentException，
        // 异常从 ServerTickEvent 一路抛到主循环 → 客户端直接 BUILD FAILED 退出，看起来像「模组崩了」。
        guard("functional", () -> checkFunctional(level, player, base));
        guard("lamps", () -> checkLampsAndAltar(level, player, base));
        guard("connections", () -> checkConnections(level, player, base));
    }

    /** 跑一段自检并把异常拦在这一段内，日志留 ASCII 锚点方便 grep。 */
    private static void guard(String name, Runnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M2B] selftest section={} crashed: {}", name, t.toString(), t);
        }
    }

    /**
     * 灯的亮度与祭坛的七态：这两件事光「能放下」看不出来。
     *
     * <p>灯要读 {@code BlockState#getLightEmission}，祭坛要逐个 {@code setValue(BOSS, i)} 写进去再读回来，
     * 否则 blockstate 少写一个变体、或 lightLevel 忘了接，日志里全是 placed=true 但实际是暗的/只有一种形态。
     */
    /** 锁链要细、要能横放；铜管要能用三个轴。两件事都只能从方块状态/碰撞盒验，不能靠"放得下"。 */
    private static void checkChainAndPipe(ServerLevel level, BlockPos base) {
        BlockPos chainPos = base.offset(0, 0, 6);
        BlockState chainState = com.godsmith.registry.ModBlocks.DECOR_BLOCKS.get("rusted_chain").get().defaultBlockState();
        level.setBlockAndUpdate(chainPos, chainState);
        BlockState placed = level.getBlockState(chainPos);
        boolean waterlogged = placed.hasProperty(net.minecraft.world.level.block.ChainBlock.WATERLOGGED);
        boolean axis = placed.hasProperty(net.minecraft.world.level.block.ChainBlock.AXIS);
        net.minecraft.world.phys.shapes.VoxelShape shape = placed.getShape(level, chainPos);
        double width = shape.isEmpty() ? 16.0 : (shape.max(net.minecraft.core.Direction.Axis.X) - shape.min(net.minecraft.core.Direction.Axis.X)) * 16.0;
        boolean thin = width <= 4.0;
        Godsmith.LOGGER.info("[M2B] chain axis_prop={} waterlogged_prop={} width_px={} thin={}",
                axis, waterlogged, String.format("%.2f", width), thin);

        BlockState pipeState = com.godsmith.registry.ModBlocks.DECOR_BLOCKS.get("brass_pipe").get().defaultBlockState();
        boolean pipeAxis = pipeState.hasProperty(net.minecraft.world.level.block.RotatedPillarBlock.AXIS);
        String cls = pipeState.getBlock().getClass().getSimpleName();
        Godsmith.LOGGER.info("[M2B] pipe axis_prop={} class={} ok={}", pipeAxis, cls, pipeAxis && "PipeBlock".equals(cls));
        level.setBlockAndUpdate(chainPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
    }

    /**
     * 功能方块四件（封印块 / 钥匙孔 / 战旗柱 / 风箱）：验的是「状态与形状」，不是「能放下」。
     *
     * <p>这一批最容易犯的错是 <b>blockstate 与 Java 属性不同名</b>（资源里写 locked、代码里写 sealed），
     * 服务端照样能放置成功，客户端却渲染成紫黑缺失模型 —— 所以每条都断言属性存在、并且 setValue 不抛异常。
     * 另外薄片/不满格的方块要量厚度：满格碰撞盒会让「贴着墙的钥匙孔」挡路、风箱看起来像整块木头。
     */
    private static void checkFunctional(ServerLevel level, ServerPlayer player, BlockPos base) {
        int ok = 0;
        int total = 0;

        // 1) 封印块：locked 属性 + 默认上锁 + 解封状态可切换
        {
            total++;
            BlockState state = ModBlocks.FUNCTION_BLOCKS.get("seal_block").get().defaultBlockState();
            String cls = state.getBlock().getClass().getSimpleName();
            boolean hasLocked = state.hasProperty(com.godsmith.block.SealBlock.LOCKED);
            boolean defaultLocked = hasLocked && state.getValue(com.godsmith.block.SealBlock.LOCKED);
            boolean toggles = false;
            if (hasLocked) {
                try {
                    toggles = !state.setValue(com.godsmith.block.SealBlock.LOCKED, false)
                            .getValue(com.godsmith.block.SealBlock.LOCKED);
                } catch (IllegalArgumentException e) {
                    toggles = false;
                }
            }
            boolean pass = "SealBlock".equals(cls) && hasLocked && defaultLocked && toggles;
            if (pass) {
                ok++;
            }
            Godsmith.LOGGER.info("[M2B] functional id=seal_block class={} locked_prop={} default_locked={} toggles={} ok={}",
                    cls, hasLocked, defaultLocked, toggles, pass);
        }

        // 2) 钥匙孔：facing 属性 + 面板厚度 2px（0.125 格）
        {
            total++;
            BlockState state = ModBlocks.FUNCTION_BLOCKS.get("keyhole").get().defaultBlockState();
            String cls = state.getBlock().getClass().getSimpleName();
            boolean hasFacing = state.hasProperty(
                    net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            double thickness = com.godsmith.block.KeyholeBlock.thickness();
            boolean thin = Math.abs(thickness - 2.0 / 16.0) < 1e-6;
            boolean pass = "KeyholeBlock".equals(cls) && hasFacing && thin;
            if (pass) {
                ok++;
            }
            Godsmith.LOGGER.info("[M2B] functional id=keyhole class={} facing_prop={} thickness_px={} ok={}",
                    cls, hasFacing, String.format("%.2f", thickness * 16.0), pass);
        }

        // 3) 战旗柱：三轴状态 + 发光 4（竞技场主柱是「微光」，不是灯）
        {
            total++;
            BlockState state = ModBlocks.FUNCTION_BLOCKS.get("arena_banner_core").get().defaultBlockState();
            String cls = state.getBlock().getClass().getSimpleName();
            boolean hasAxis = state.hasProperty(net.minecraft.world.level.block.RotatedPillarBlock.AXIS);
            BlockPos pos = base.offset(6, 1, 0);
            level.setBlockAndUpdate(pos, state);
            int light = level.getBlockState(pos).getLightEmission(level, pos);
            boolean pass = "RotatedPillarBlock".equals(cls) && hasAxis && light == 4;
            if (pass) {
                ok++;
            }
            Godsmith.LOGGER.info("[M2B] functional id=arena_banner_core class={} axis_prop={} light={} ok={}",
                    cls, hasAxis, light, pass);
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }

        // 4) 风箱：facing 属性 + 不满格（箱体只到 14px，顶部留 2px）
        {
            total++;
            BlockState state = ModBlocks.FUNCTION_BLOCKS.get("forge_bellows").get().defaultBlockState();
            String cls = state.getBlock().getClass().getSimpleName();
            boolean hasFacing = state.hasProperty(
                    net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            double height = com.godsmith.block.BellowsBlock.heightRatio();
            boolean notFull = height < 1.0 - 1e-6;
            boolean pass = "BellowsBlock".equals(cls) && hasFacing && notFull;
            if (pass) {
                ok++;
            }
            Godsmith.LOGGER.info("[M2B] functional id=forge_bellows class={} facing_prop={} height_px={} not_full={} ok={}",
                    cls, hasFacing, String.format("%.2f", height * 16.0), notFull, pass);
        }

        Godsmith.LOGGER.info("[M2B] functional result ok={} total={}", ok, total);
    }

    private static void checkLampsAndAltar(ServerLevel level, ServerPlayer player, BlockPos base) {
        Map<String, Integer> lamps = new java.util.LinkedHashMap<>();
        lamps.put("star_lantern", 10);
        lamps.put("ember_brazier", 15);
        lamps.put("ember_lantern", 15);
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

        ItemStack wallStack = new ItemStack(ModBlocks.FAMILY_BLOCKS.get("obsidian_wall").get());
        BlockPos wallA = base.offset(0, 3, 0);
        BlockPos wallB = wallA.east();
        BlockState wallBState = placement(level, player, wallB, wallStack, 0.0F);
        level.setBlockAndUpdate(wallB, wallBState);
        BlockState wallAState = placement(level, player, wallA, wallStack, 0.0F);
        level.setBlockAndUpdate(wallA, wallAState);
        boolean linkedEast = wallAState.getValue(WallBlock.EAST_WALL) != WallSide.NONE;
        boolean neighbourInWallsTag = level.getBlockState(wallB).is(net.minecraft.tags.BlockTags.WALLS);
        boolean selfInWallsTag = ModBlocks.FAMILY_BLOCKS.get("obsidian_wall").get().defaultBlockState().is(net.minecraft.tags.BlockTags.WALLS);

        // 叠第二层：同层两个都要叠，否则上面那层东侧本来就没有邻居，连不上是正确行为。
        // 旧 blockstate（侧面条件多了 up=false）在这一步会断：叠起来后只剩 post。
        level.setBlockAndUpdate(wallB.above(), placement(level, player, wallB.above(), wallStack, 0.0F));
        level.setBlockAndUpdate(wallA.above(), placement(level, player, wallA.above(), wallStack, 0.0F));
        BlockState stacked = level.getBlockState(wallA.above());
        boolean stackedLinked = stacked.getValue(WallBlock.EAST_WALL) != WallSide.NONE && stacked.getValue(WallBlock.UP);

        ItemStack stairStack = new ItemStack(ModBlocks.FAMILY_BLOCKS.get("obsidian_stairs").get());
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
