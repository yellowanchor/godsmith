package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.block.MaterialFurnaceCoreBlock;
import com.godsmith.block.MaterialFurnaceCoreBlockEntity;
import com.godsmith.menu.MaterialFurnaceMenu;
import com.godsmith.registry.ModBlocks;
import com.godsmith.smith.FurnaceStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 模块：开发自检 —— 材料熔炉。
 * <p>
 * 走的是**玩家的真实操作路径**，不是直接改方块状态：
 * <ol>
 *   <li>放核心，手持石砖连点右键 → 应当一格一格自动补齐 26 格外壳；</li>
 *   <li>手持岩浆桶右键 → 炉心正下方那格灌岩浆，这一刻应该成型（tier=1）；</li>
 *   <li>空手右键 → 打开 GUI（自检里只验证菜单对象建出来了，界面渲染由肉眼确认）；</li>
 *   <li>投 3 个粗铁、跑满 3 个周期 → 产物槽应有 3 个铁锭。</li>
 * </ol>
 * 只在 {@link TestMode} 打开（开发环境默认开）时执行。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class FurnaceSelfTest {
    private static final int TICK = 200;
    private static boolean done;

    private FurnaceSelfTest() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        if (event.getServer().getTickCount() < TICK) {
            return;
        }
        ServerPlayer player = event.getServer().getPlayerList().getPlayers().stream().findFirst().orElse(null);
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        done = true;
        try {
            run(level, player);
        } catch (Exception exception) {
            Godsmith.LOGGER.error("[熔炉自检] 抛异常", exception);
        }
    }

    private static void run(ServerLevel level, ServerPlayer player) {
        BlockPos core = player.blockPosition().offset(4, 0, 4);
        // 清场与垫地板都按「核心朝向 EAST」的局部坐标算，和后续搭建用同一套换算，
        // 否则清出来的空地和炉子实际占的格子会错位（表现为「放下 N 块 < 应放块数」）
        net.minecraft.core.Direction testFacing = net.minecraft.core.Direction.EAST;
        for (int dy = 0; dy < 4; dy++) {
            for (int dz = 0; dz <= 2; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    level.setBlockAndUpdate(FurnaceStructure.at(core, testFacing, dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        // 地面垫一层石头（炉子要有地板，否则底下是草方块，看着像悬空）
        for (int dz = 0; dz <= 2; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                level.setBlockAndUpdate(FurnaceStructure.at(core, testFacing, dx, -1, dz), Blocks.STONE.defaultBlockState());
            }
        }
        // 故意朝东放核心：验证「岩浆槽/观察窗按核心正反面换算」，而不是按世界 +z 硬算
        level.setBlockAndUpdate(core, ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState()
                .setValue(MaterialFurnaceCoreBlock.FACING, testFacing));

        int beforeShell = FurnaceStructure.detectTier(level, core);

        // ① 手持石砖连点右键：一格一格自动搭（碰到正面中层的观察窗会拒绝并提示要铁栏杆）
        ItemStack bricks = new ItemStack(Items.STONE_BRICKS, 64);
        int clicks = 0;
        int placed = 0;
        for (int i = 0; i < 40; i++) {
            clicks++;
            int before = 64 - bricks.getCount();
            boolean ok = MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, bricks);
            if (64 - bricks.getCount() > before) {
                placed++;
            } else if (!ok) {
                break; // 卡在观察窗 / 岩浆槽：换手持物品，模拟玩家的正常操作
            }
        }

        // ② 手持铁栏杆补正面中层的观察窗
        ItemStack bars = new ItemStack(Items.IRON_BARS, 8);
        int barsBefore = bars.getCount();
        MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, bars);
        boolean barsPlaced = bars.getCount() < barsBefore;

        // ③ 手持岩浆桶右键：往底层中心倒岩浆 → 这一刻成型
        ItemStack bucket = new ItemStack(Items.LAVA_BUCKET);
        boolean lavaPlaced = MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, bucket);
        Godsmith.LOGGER.info("[熔炉自检] 石砖 {} 次 / 放下 {} 块｜铁栏杆={}｜岩浆={}",
                clicks, placed, barsPlaced, lavaPlaced);

        int tier = level.getBlockState(core).getValue(MaterialFurnaceCoreBlock.TIER);
        int detected = FurnaceStructure.detectTier(level, core);
        String missing = FurnaceStructure.firstMissing(level, core, 1);

        // ③ 空手右键：应当打开菜单
        ItemStack emptyHand = ItemStack.EMPTY;
        player.setItemInHand(InteractionHand.MAIN_HAND, emptyHand);
        String menu = "-";
        if (level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            player.openMenu(furnace, core);
            menu = player.containerMenu instanceof MaterialFurnaceMenu
                    ? "MaterialFurnaceMenu(ok)" : player.containerMenu.getClass().getSimpleName();
            player.closeContainer();

            // ④ 投料并跑满 3 个周期
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(Items.RAW_IRON, 3));
            for (int i = 0; i < 200 * 3 + 40; i++) {
                furnace.serverTick();
            }
        } else {
            menu = "核心方块实体缺失";
        }
        int produced = 0;
        if (level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            produced = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT).getCount();
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, ItemStack.EMPTY);
        }

        // ⑤ 正面贴图随「烧 / 不烧」切换（ACTIVE 方块状态 → 两个模型）
        //    只验「放得下」没用：属性存在、能翻、资源在、blockstate 覆盖两种变体，四件事都要过，
        //    否则玩家会看到「炉子在烧，正面却是熄的」或者一块紫黑缺失模型。
        boolean idleAtStart = false;
        boolean litWhileMelting = false;
        boolean backToIdle = false;
        boolean assetsOk = false;
        boolean stateCoversBoth = false;
        if (level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            BlockState st = level.getBlockState(core);
            idleAtStart = st.hasProperty(MaterialFurnaceCoreBlock.ACTIVE)
                    && !st.getValue(MaterialFurnaceCoreBlock.ACTIVE);
            // 投料 → 跑几刻：应当切成「工作中」
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(Items.RAW_IRON, 3));
            for (int i = 0; i < 5; i++) {
                furnace.serverTick();
            }
            litWhileMelting = level.getBlockState(core).getValue(MaterialFurnaceCoreBlock.ACTIVE);
            // 抽走原料 → 再跑一刻：应当回到「空闲」
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, ItemStack.EMPTY);
            furnace.serverTick();
            backToIdle = !level.getBlockState(core).getValue(MaterialFurnaceCoreBlock.ACTIVE);
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
            assetsOk = resourceExists("/assets/godsmith/models/block/material_furnace_core_off.json")
                    && resourceExists("/assets/godsmith/textures/block/material_furnace_core_front_off.png")
                    && resourceExists("/assets/godsmith/textures/block/material_furnace_core_front.png");
            String blockstate = readResource("/assets/godsmith/blockstates/material_furnace_core.json");
            stateCoversBoth = blockstate.contains("active=false")
                    && blockstate.contains("active=true")
                    && blockstate.contains("material_furnace_core_off");
        }
        Godsmith.LOGGER.info(
                "[M5] furnace front idle={} lit={} back_idle={} assets={} state_covers_active={} ok={}",
                idleAtStart, litWhileMelting, backToIdle, assetsOk, stateCoversBoth,
                idleAtStart && litWhileMelting && backToIdle && assetsOk && stateCoversBoth);

        Godsmith.LOGGER.info(
                "[熔炉自检] 自动搭建：右键 {} 次、放下 {} 块（应 {}）｜岩浆={}｜成型前 tier={} 成型后 tier={} 检测={} 缺料={}｜菜单={}｜产物铁锭={}",
                clicks, placed, FurnaceStructure.shellCount(1) - FurnaceStructure.poolCells(1).size(), lavaPlaced, beforeShell, tier, detected,
                missing == null ? "无" : missing, menu, produced);

        // 收尾：炉子留在原地，方便肉眼确认外观与发光
        var formed = level.getBlockState(core);
        var barsState = level.getBlockState(FurnaceStructure.at(core, formed.getValue(MaterialFurnaceCoreBlock.FACING),
                0, FurnaceStructure.windowOffset(1).getY(), 0));
        var lavaPos = FurnaceStructure.at(core, formed.getValue(MaterialFurnaceCoreBlock.FACING), 0, 0, 1);
        Godsmith.LOGGER.info("[熔炉自检] 朝向=EAST 时：观察窗 {} 连接[n={} s={} e={} w={}]｜岩浆槽 {} 是岩浆={}",
                barsState.getBlock().getName().getString(),
                barsState.getValue(net.minecraft.world.level.block.IronBarsBlock.NORTH),
                barsState.getValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH),
                barsState.getValue(net.minecraft.world.level.block.IronBarsBlock.EAST),
                barsState.getValue(net.minecraft.world.level.block.IronBarsBlock.WEST),
                lavaPos, level.getBlockState(lavaPos).is(net.minecraft.world.level.block.Blocks.LAVA));
        var formedFurnace = level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity be ? be : null;
        Godsmith.LOGGER.info("[熔炉自检] 核心朝向 facing={} tier={}｜界面数据 燃料源={} 进度={}/{}",
                formed.getValue(MaterialFurnaceCoreBlock.FACING),
                formed.getValue(MaterialFurnaceCoreBlock.TIER),
                formedFurnace != null && formedFurnace.isFueled(),
                formedFurnace != null ? formedFurnace.getProgress() : -1,
                formedFurnace != null ? formedFurnace.getTotalTicks() : -1);
        // 收尾：把测试炉拆掉。自检会改世界，就必须自己收拾干净——
        // 否则下一次正常进游戏会在出生点旁边看到一座莫名其妙的熔炉（用户 2026-12-06 反馈过）。
        clearBox(level, core, formed.getValue(MaterialFurnaceCoreBlock.FACING), 3);
        // ASCII 前缀：日志里的中文会被控制台编码吃成乱码，好不好清理只能靠这行布尔值说话
        Godsmith.LOGGER.info("[CLEANUP] tier=1 core_air={} at={},{},{}",
                level.getBlockState(core).isAir(), core.getX(), core.getY(), core.getZ());

        runTier2(level, player);
    }

    /**
     * 二级炉用例：验证「每一级重新建造」的三件事。
     * <ol>
     *   <li>手持二级外壳（下界砖）点核心 → 目标等级记成 2，并且**拿一级石砖继续点会被拒绝**；</li>
     *   <li>二级是 5×4×5、燃料池 2×2 —— 搭完应该 `matches(tier=2)` 为真、`tier=1` 为假；</li>
     *   <li>一桶岩浆灌满 2×2 池（`poolCells(2).size() == 4`）。</li>
     * </ol>
     */
    private static void runTier2(ServerLevel level, ServerPlayer player) {
        BlockPos core = player.blockPosition().offset(-8, 0, 4);
        net.minecraft.core.Direction facing = net.minecraft.core.Direction.EAST;
        // 清场 + 垫地板（5×4×5 的体量，多留一圈余量）
        for (int dy = -1; dy <= 5; dy++) {
            for (int dz = -3; dz <= 4; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    BlockPos pos = FurnaceStructure.at(core, facing, dx, dy, dz);
                    level.setBlockAndUpdate(pos, dy == -1 ? Blocks.STONE.defaultBlockState()
                                                          : Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(core, ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState()
                .setValue(MaterialFurnaceCoreBlock.FACING, facing));

        // ① 先拿二级材料点一下：目标等级应当变成 2
        ItemStack nether = new ItemStack(Items.NETHER_BRICKS, 128);
        MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, nether);
        int buildTier = level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity be ? be.getBuildTier() : -1;

        // ② 故意用一级石砖再点一次：应当被拒绝（材料等级不符），且不消耗
        ItemStack wrong = new ItemStack(Items.STONE_BRICKS, 8);
        int wrongBefore = wrong.getCount();
        MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, wrong);
        boolean rejected = wrong.getCount() == wrongBefore;

        // ③ 继续用二级材料把外壳补完（上面那次成功点击已经放下 1 块，先记上）
        int placed = 1;
        for (int i = 0; i < 200; i++) {
            int before = nether.getCount();
            MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, nether);
            if (nether.getCount() < before) {
                placed++;
            }
        }
        // ④ 铁栏杆 + 岩浆（一桶灌满 2×2 池）
        ItemStack bars = new ItemStack(Items.IRON_BARS, 8);
        MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, bars);
        ItemStack bucket = new ItemStack(Items.LAVA_BUCKET);
        boolean fueled = MaterialFurnaceCoreBlock.rightClickWithItem(level, core, player, bucket);

        int tier = level.getBlockState(core).getValue(MaterialFurnaceCoreBlock.TIER);
        int cells = FurnaceStructure.poolCells(2).size();
        boolean match2 = FurnaceStructure.matches(level, core, 2);
        boolean match1 = FurnaceStructure.matches(level, core, 1);
        String missing = FurnaceStructure.firstMissing(level, core, 2);
        Godsmith.LOGGER.info(
                "[熔炉自检] 二级炉：目标等级={} 石砖被拒={} 放下={} 块（应 {}）｜燃料={}｜tier={} 池格={} matches(2)={} matches(1)={} 缺料={}",
                buildTier, rejected, placed,
                FurnaceStructure.shellCount(2) - FurnaceStructure.poolCells(2).size() - 1, fueled, tier, cells,
                match2, match1, missing == null ? "无" : missing);
        clearBox(level, core, facing, 4);
        Godsmith.LOGGER.info("[CLEANUP] tier=2 core_air={} at={},{},{}",
                level.getBlockState(core).isAir(), core.getX(), core.getY(), core.getZ());
    }

    /**
     * 把核心周围 (2*size+1)³ 的范围清成空气。
     *
     * <p>局部坐标统一走 {@link FurnaceStructure#at}，和学习搭建时同一套换算，
     * 否则会拆歪——朝东放的炉子拆成朝北，就会留下一半残骸。</p>
     */
    private static void clearBox(ServerLevel level, BlockPos core, net.minecraft.core.Direction facing, int size) {
        for (int dy = -1; dy <= size; dy++) {
            for (int dz = -size; dz <= size; dz++) {
                for (int dx = -size; dx <= size; dx++) {
                    level.setBlockAndUpdate(FurnaceStructure.at(core, facing, dx, dy, dz),
                            Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(core, Blocks.AIR.defaultBlockState());
    }

    /** 资源在不在（服务端也能查 classpath：资源包产物会被打进 mod jar）。 */
    private static boolean resourceExists(String path) {
        return FurnaceSelfTest.class.getResource(path) != null;
    }

    /** 读一份 JSON 文本（自检里用来确认 blockstate 真的覆盖了两种 active 变体）。 */
    private static String readResource(String path) {
        try (var in = FurnaceSelfTest.class.getResourceAsStream(path)) {
            return in == null ? "" : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return "";
        }
    }
}
