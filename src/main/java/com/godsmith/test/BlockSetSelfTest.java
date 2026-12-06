package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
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
    }
}
