package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.block.MaterialFurnaceCoreBlock;
import com.godsmith.block.MaterialFurnaceCoreBlockEntity;
import com.godsmith.registry.ModBlocks;
import com.godsmith.smith.FurnaceStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 模块：开发自检 —— 材料熔炉的成型判定与熔炼闭环。
 * <p>
 * 为什么用代码自检而不是手动摆：多方块结构「差一格就散」，
 * 手动搭完再猜是哪一格错，比让代码直接打印「缺哪个坐标」慢十倍。
 * 这个自检会在玩家旁边实搭一座一级炉、投入 3 个粗铁、跑满 3 个熔炼周期、再把锭取出来数一遍。
 * <p>
 * 只在 {@link TestMode} 打开（开发环境默认开）时执行，正式服不会跑。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class FurnaceSelfTest {
    private static final int TICK = 200;
    private static boolean done;

    private FurnaceSelfTest() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isEnabled()) {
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
        // 清出一块空地，避免地形干扰外壳
        for (int dy = 0; dy < 3; dy++) {
            for (int dz = 0; dz < 3; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    level.setBlockAndUpdate(core.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(core, ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState());

        // 先不围外壳：应当检测不到结构
        int beforeShell = FurnaceStructure.detectTier(level, core);

        // 按一级炉（3×3×3，核心在正面底层中间）围外壳：外壳 = 除核心外的所有边界
        int radius = 1;
        int placed = 0;
        for (int dy = 0; dy < 3; dy++) {
            for (int dz = 0; dz <= 2 * radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    boolean shell = dy == 0 || dy == 2 || dx == -radius || dx == radius || dz == 0 || dz == 2;
                    if (!shell) {
                        continue;
                    }
                    BlockPos pos = core.offset(dx, dy, dz);
                    if (pos.equals(core)) {
                        continue;
                    }
                    level.setBlockAndUpdate(pos, Blocks.STONE_BRICKS.defaultBlockState());
                    placed++;
                }
            }
        }

        int detected = FurnaceStructure.detectTier(level, core);
        String missing = FurnaceStructure.firstMissing(level, core, 1);

        // 走一遍玩家真实路径：潜行 + 空手右键核心（方块自己的 useWithoutItem 逻辑）
        String viaBlock;
        try {
            player.setShiftKeyDown(true);
            ItemStack emptyHand = ItemStack.EMPTY;
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, emptyHand);
            net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
                    net.minecraft.world.phys.Vec3.atCenterOf(core.above()),
                    net.minecraft.core.Direction.UP, core, false);
            level.getBlockState(core).useWithoutItem(level, player, hit);
            player.setShiftKeyDown(false);
            viaBlock = "core-tier=" + level.getBlockState(core).getValue(MaterialFurnaceCoreBlock.TIER);
        } catch (Exception exception) {
            player.setShiftKeyDown(false);
            viaBlock = "右键路径异常:" + exception.getClass().getSimpleName();
        }
        level.setBlockAndUpdate(core, level.getBlockState(core)
                .setValue(MaterialFurnaceCoreBlock.TIER, Math.max(0, detected)));
        if (level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            furnace.setTier(detected);
            furnace.insertInput(player, new ItemStack(Items.RAW_IRON, 3));

            // 手动推进：每 200 刻出 1 个锭，跑 3 轮再多给一点余量
            for (int i = 0; i < 200 * 3 + 20; i++) {
                furnace.serverTick();
            }
            int before = countIron(player);
            furnace.takeOutput(player);
            int after = countIron(player);
            Godsmith.LOGGER.info("[熔炉自检] 外壳方块={} 成型前检测={} 成型后检测={} 缺料={} 右键成型={} 取出后铁锭 {}→{}",
                    placed, beforeShell, detected, missing == null ? "无" : missing, viaBlock, before, after);
        } else {
            Godsmith.LOGGER.warn("[熔炉自检] 核心方块实体没创建出来，检测={}", detected);
        }

        // 收尾：炉子**留在原地**，方便玩家走过去肉眼确认贴图与发光（0 级不亮、1 级亮 8）
        Godsmith.LOGGER.info("[熔炉自检] 测试炉保留在 {}, {}, {}（可以走过去看，挖掉不影响存档）",
                core.getX(), core.getY(), core.getZ());
    }

    private static int countIron(ServerPlayer player) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.IRON_INGOT)) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
