package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.block.MaterialFurnaceCoreBlockEntity;
import com.godsmith.registry.ModBlocks;
import com.godsmith.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 模块：开发自检 —— 一次熔炼一组 + 真火岩浆块伤害。
 * <p>
 * 这两个特性都属于「看着对、实际没生效」的类型，必须用真实方块实体与真实实体跑一遍：
 * <ol>
 *   <li>批量熔炼：投 64 个粗铁，一个周期后产物槽应当是 <b>64 个铁锭</b>（不是 1 个）；</li>
 *   <li>真火岩浆块：僵尸站在上面每次受 <b>10 点</b>伤害，并且<b>潜行不能免疫</b>
 *       （原版岩浆块潜行是 0 伤害，这里是 10）。</li>
 * </ol>
 * 只在 {@link TestMode} 打开自检时执行（默认关闭，用 {@code /gs selftest on} 打开）。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class TruefireSelfTest {

    /** 批量熔炼自检的世界刻。 */
    private static final long TICK_BATCH = 260L;
    /** 真火岩浆块自检的世界刻。 */
    private static final long TICK_MAGMA = 340L;
    /** 催化剂槽自检的世界刻。 */
    private static final long TICK_CATALYST = 420L;
    /** 真火熔岩流体自检的世界刻。 */
    private static final long TICK_FLUID = 480L;
    private static final long TICK_REFINE = 540L;

    private static boolean batchDone;
    private static boolean magmaDone;
    private static boolean catalystDone;
    private static boolean fluidDone;
    private static boolean refineDone;

    private TruefireSelfTest() {
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (!TestMode.isAutoSelfTest()
                || (batchDone && magmaDone && catalystDone && fluidDone && refineDone)) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        long now = level.getGameTime();
        if (now < TICK_BATCH) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayers().stream().findFirst().orElse(null);
        if (player == null) {
            return;
        }

        if (!batchDone && now >= TICK_BATCH) {
            batchDone = true;
            testBatch(level, player);
        }
        if (!magmaDone && now >= TICK_MAGMA) {
            magmaDone = true;
            testMagma(level, player);
        }
        if (!catalystDone && now >= TICK_CATALYST) {
            catalystDone = true;
            testCatalyst(level, player);
        }
        if (!fluidDone && now >= TICK_FLUID) {
            fluidDone = true;
            testFluid(level, player);
        }
        if (!refineDone && now >= TICK_REFINE) {
            refineDone = true;
            testRefine(level, player);
        }
    }

    /** 一次炼一组的验证：直接驱动方块实体跑一个完整周期，避免自检还去搭一座炉子。 */
    private static void testBatch(ServerLevel level, ServerPlayer player) {
        BlockPos pos = player.blockPosition().offset(6, 0, 0);
        level.setBlockAndUpdate(pos, ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
            Godsmith.LOGGER.warn("[批量熔炼] 方块实体没建出来，跳过");
            return;
        }
        // 关键：单独放下的核心 tier=0（未成型），serverTick 会直接 return —— 自检里手动标成一级炉
        furnace.setTier(1);
        // 先清空两个槽：上一次跑完残留的 64 锭会把产物槽占满，导致本次「暂停但不消耗」，
        // 表现为「产出=64、剩余原料=64」——看起来像批量熔炼坏了，其实是产物槽满。
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, ItemStack.EMPTY);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(Items.RAW_IRON, 64));
        float before1 = furnace.getStoredExperience();

        // 先跑 1 刻让方块实体自己按配方把 totalTicks 填好，再跑满整个周期
        furnace.serverTick();
        int total = furnace.getTotalTicks();
        for (int i = 0; i < total + 2; i++) {
            furnace.serverTick();
        }

        ItemStack out = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT);
        int left = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT).getCount();
        Godsmith.LOGGER.info("[批量熔炼] 投入=64 粗铁 周期={} 刻｜产出={}×{}｜剩余原料={}",
                total, out.getCount(), out.isEmpty() ? "空" : out.getHoverName().getString(), left);
        if (out.getCount() != 64 || left != 0) {
            Godsmith.LOGGER.warn("[批量熔炼] 与期望不符（期望 64×铁锭、剩余 0）");
        }

        // 经验 = 原版熔炼经验 × 数量 × 炉级。64 个粗铁：原版 0.7/个，一级炉 → 44.8。
        // 用「增量」比较而不是绝对值：方块实体的真实 ticker 也会推进进度，
        // 绝对值里可能混进半炉的余数，看起来像倍率不对（实测差过 0.8）。
        float tier1 = furnace.getStoredExperience() - before1;
        Godsmith.LOGGER.info("[熔炉经验] 一级炉 64 个粗铁 本次增加={}（原版 0.7×64×1=44.8）", tier1);
        furnace.takeExperience();

        float before4 = furnace.getStoredExperience();
        furnace.setTier(4);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(Items.RAW_IRON, 64));
        furnace.serverTick();
        int total4 = furnace.getTotalTicks();
        for (int i = 0; i < total4 + 2; i++) {
            furnace.serverTick();
        }
        float tier4 = furnace.getStoredExperience() - before4;
        Godsmith.LOGGER.info("[熔炉经验] 四级炉 64 个粗铁 本次增加={}（应是一级炉的 4 倍={}）",
                tier4, tier1 * 4.0F);
        if (Math.abs(tier4 - tier1 * 4.0F) > 0.05F) {
            Godsmith.LOGGER.warn("[熔炉经验] 倍率与期望不符（一级 {} / 四级 {}）", tier1, tier4);
        }
        furnace.takeExperience();
    }

    /**
     * 催化剂槽：真火碎片 + 岩浆块（催化剂）→ 真火岩浆块，必须三级炉。
     * 同时验证「放错催化剂」不会偷偷推进。
     */
    private static void testCatalyst(ServerLevel level, ServerPlayer player) {
        BlockPos pos = player.blockPosition().offset(-6, 0, 0);
        level.setBlockAndUpdate(pos, ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
            Godsmith.LOGGER.warn("[催化剂自检] 方块实体没建出来，跳过");
            return;
        }
        furnace.setTier(3);
        furnace.clearContent();
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(ModItems.TRUE_FIRE_SHARD.get(), 4));
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, new ItemStack(Items.MAGMA_BLOCK, 4));

        furnace.serverTick();
        int total = furnace.getTotalTicks();
        for (int i = 0; i < total + 2; i++) {
            furnace.serverTick();
        }
        ItemStack out = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT);
        int leftShard = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT).getCount();
        int leftCatalyst = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST).getCount();
        Godsmith.LOGGER.info("[催化剂自检] 三级炉 真火碎片4+岩浆块4 周期={} 刻｜产出={}×{}｜剩余碎片={} 剩余催化剂={}",
                total, out.getCount(), out.isEmpty() ? "空" : out.getHoverName().getString(), leftShard, leftCatalyst);
        if (out.getCount() != 4 || leftShard != 0 || leftCatalyst != 0) {
            Godsmith.LOGGER.warn("[催化剂自检] 与期望不符（期望 4×真火岩浆块、两槽都空）");
        }

        // 放错催化剂（圆石）应当完全不推进
        furnace.clearContent();
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(ModItems.TRUE_FIRE_SHARD.get(), 2));
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, new ItemStack(Items.COBBLESTONE, 2));
        for (int i = 0; i < total + 2; i++) {
            furnace.serverTick();
        }
        Godsmith.LOGGER.info("[催化剂自检] 放错催化剂(圆石) 进度={} 产出={}",
                furnace.getProgress(), furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT).getCount());
    }

    /** 真火岩浆块：僵尸站在上面，潜行与否都应受 10 点伤害。 */
    private static void testMagma(ServerLevel level, ServerPlayer player) {
        BlockPos pos = player.blockPosition().offset(10, 0, 0);
        level.setBlockAndUpdate(pos, ModBlocks.TRUEFIRE_MAGMA_BLOCK.get().defaultBlockState());

        for (boolean sneaking : new boolean[]{false, true}) {
            Mob zombie = EntityType.ZOMBIE.create(level);
            if (zombie == null) {
                return;
            }
            zombie.moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 0.0F, 0.0F);
            zombie.setNoAi(true);
            zombie.setPersistenceRequired();
            zombie.setShiftKeyDown(sneaking);
            level.addFreshEntity(zombie);

            float before = zombie.getHealth();
            // 直接调用方块自己的 stepOn：测的就是我们的实现，而不是别处补的伤害
            level.getBlockState(pos).getBlock().stepOn(level, pos, level.getBlockState(pos), zombie);
            Godsmith.LOGGER.info("[真火岩浆块] 潜行={} 伤害={}（期望 10）剩余血量={} 着火刻数={}",
                    sneaking, before - zombie.getHealth(), zombie.getHealth(), zombie.getRemainingFireTicks());

            zombie.discard();
        }

        // 名字颜色：亮橙 0xFF8C1A 的十进制是 16747546；拿到这个数说明 ColoredNameItem 生效
        ItemStack shard = new ItemStack(ModItems.TRUE_FIRE_SHARD.get());
        TextColor color = shard.getHoverName().getStyle().getColor();
        Godsmith.LOGGER.info("[真火碎片] 名字={} 颜色={}（期望 FF8C1A / 16747546）",
                shard.getHoverName().getString(), color == null ? "无" : String.format("#%06X", color.getValue()));
    }

    /**
     * 真火熔岩自检：注册名、方块流体源、桶、燃料时长四件事。
     * <p>
     * 这里不真的「倒」流体（需要玩家手持 + 复杂上下文），而是直接放方块读 {@code FluidState}，
     * 再读桶的燃料时长 —— 两项能覆盖「注册对了」「数据图生效了」这两个最容易静默失败的点。
     */
    /**
     * 回炉模式验证：切到 refine 后，坯 + 添加剂应当产出精料，并有概率出炉渣。
     * <p>
     * 跑 40 炉（每炉 1 个铁坯 + 1 份煤），统计产物里精料/炉渣的比例（8% 期望约 3 个炉渣）；
     * 再把模式切回熔炼，验证同一份铁坯**不会**被回炉配方吃掉（mode 过滤真的生效）。
     */
    private static void testRefine(ServerLevel level, ServerPlayer player) {
        BlockPos pos = player.blockPosition().offset(10, 0, 0);
        level.setBlockAndUpdate(pos, ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
            Godsmith.LOGGER.warn("[回炉自检] 方块实体没建出来，跳过");
            return;
        }
        furnace.setTier(4); // 四级才能炼玄石→下界合金坯
        furnace.setMode(1); // 回炉

        // A 组：铁坯 + 煤炭（共享 hardenable → 失败率从 8% 降到 2%）
        int aProducts = 0;
        int aSlags = 0;
        for (int round = 0; round < 200; round++) {
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(ModItems.IRON_BILLET.get(), 1));
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, new ItemStack(Items.COAL, 1));
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
            for (int i = 0; i < 170; i++) {
                furnace.serverTick();
            }
            ItemStack out = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT);
            if (out.is(ModItems.SLAG.get())) {
                aSlags += out.getCount();
            } else {
                aProducts += out.getCount();
            }
        }

        // B 组：玄石锭 + 烈焰粉（无共享特性 → 基线 8%）
        int bProducts = 0;
        int bSlags = 0;
        for (int round = 0; round < 200; round++) {
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(ModItems.OBSIDIAN_INGOT.get(), 1));
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, new ItemStack(Items.BLAZE_POWDER, 1));
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
            for (int i = 0; i < 170; i++) {
                furnace.serverTick();
            }
            ItemStack out = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT);
            if (out.is(ModItems.SLAG.get())) {
                bSlags += out.getCount();
            } else {
                bProducts += out.getCount();
            }
        }

        // 切回熔炼：铁坯不是熔炼原料，应当不推进、不产出（验证 mode 过滤生效）
        furnace.setMode(0);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, new ItemStack(ModItems.IRON_BILLET.get(), 1));
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, ItemStack.EMPTY);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT, ItemStack.EMPTY);
        for (int i = 0; i < 170; i++) {
            furnace.serverTick();
        }
        boolean meltIgnoresBillet = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT).isEmpty();
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, ItemStack.EMPTY);
        furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, ItemStack.EMPTY);
        level.removeBlock(pos, false);
        Godsmith.LOGGER.info(
                "[回炉自检] A 组 铁坯+煤炭(共享1→2%)：精料={} 炉渣={}（期望≈4）｜B 组 玄石锭+烈焰粉(基线8%)：精料={} 炉渣={}（期望≈16）｜熔炼模式忽略铁坯={}",
                aProducts, aSlags, bProducts, bSlags, meltIgnoresBillet);
    }

    private static void testFluid(ServerLevel level, ServerPlayer player) {
        var key = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(
                com.godsmith.registry.ModFluids.TRUE_FIRE_LAVA.get());
        Godsmith.LOGGER.info("[真火熔岩] 流体注册名={}", key);

        BlockPos pos = player.blockPosition().offset(-6, 1, 0);
        level.setBlockAndUpdate(pos, ModBlocks.TRUE_FIRE_LAVA_BLOCK.get().defaultBlockState());
        var state = level.getBlockState(pos);
        var fluid = state.getFluidState();
        Godsmith.LOGGER.info("[真火熔岩] 放置后 方块={} 是流体源={} 流体类型={} 燃烧自燃={}",
                state.getBlock(), fluid.isSource(),
                net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getType()),
                level.getFluidState(pos).is(net.minecraft.tags.FluidTags.LAVA));

        ItemStack bucket = new ItemStack(ModItems.TRUE_FIRE_LAVA_BUCKET.get());
        int burn = bucket.getBurnTime(net.minecraft.world.item.crafting.RecipeType.SMELTING);
        Godsmith.LOGGER.info("[真火熔岩] 桶={} 燃烧时长={} 刻（期望 2000000 = 10000 件）",
                bucket.getHoverName().getString(), burn);
        // 燃料等级门槛：一~三级只认岩浆、四级只认真火熔岩（倒错了桶会被拒绝且不消耗）
        Godsmith.LOGGER.info("[真火熔岩] 燃料门槛 三级+岩浆={} 四级+岩浆={} 四级+真火熔岩={}",
                com.godsmith.smith.FurnaceStructure.isFuelBlock(
                        net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 3),
                com.godsmith.smith.FurnaceStructure.isFuelBlock(
                        net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 4),
                com.godsmith.smith.FurnaceStructure.isFuelBlock(
                        ModBlocks.TRUE_FIRE_LAVA_BLOCK.get().defaultBlockState(), 4));
        // 清掉，别在玩家身边留一池真火熔岩
        level.removeBlock(pos, false);
    }
}
