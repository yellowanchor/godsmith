package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.config.GodsmithConfig;
import com.godsmith.registry.ModBlocks;
import com.godsmith.worldgen.TinOreCondition;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 模块：开发自检 —— M2-A 收尾的三项验收（时运 / 炉级倍数 / 锡矿兼容）。
 * <p>
 * 三项都只能在服务端拿到真数据，所以走 {@link ServerTickEvent.Post}：
 * <ol>
 *   <li><b>时运</b>：直接调原版 {@code Block#getDrops}（玩家挖矿走的同一条 loot 路径），
 *       对同一块矿各掷 300 次「无时运 / 时运 III」，比较平均掉落。
 *       这比「读 JSON 看有没有 apply_bonus」强一档：它真的执行了原版加成公式。</li>
 *   <li><b>炉级倍数</b>：读 {@code raw_<metal>_to_<metal>_ingot.json} 的 {@code input_count}/{@code tier}，
 *       铅/钛/钨/铂 应为 2、铱 3，并核对炉级（铅 1、钛/钨 3、铂/铱 4）。</li>
 *   <li><b>锡矿兼容</b>：打印 config 档位、外部锡模组是否加载、条件编解码器是否注册、
 *       以及 biome modifier 文件里是否真的挂了 {@code godsmith:tin_ore_worldgen}。</li>
 * </ol>
 * 日志一律纯 ASCII（{@code [M2A]} 前缀）：控制台编码会把中文变成 U+FFFD，只有 ASCII 能稳定 grep。
 * 只读世界（挖矿测试会临时放一块矿再还原），所以放在自检开关后面，正常启动不跑。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class M2ACloseoutSelfTest {

    private M2ACloseoutSelfTest() {
    }

    private static boolean done;
    /** 每种矿每种工具的掷骰次数：300 次足够让时运 III 的 +20%~+120% 拉开统计差距，又不会卡顿。 */
    private static final int ROLLS = 300;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() < 160) {
            return;
        }
        done = true;
        try {
            ServerPlayer player = firstPlayer(server);
            if (player == null) {
                Godsmith.LOGGER.warn("[M2A] closeout skipped: no player");
                return;
            }
            checkFurnaceRatios();
            checkFortune(player);
            checkTinCompat(server);
            checkMaterialProfiles(server);
            Godsmith.LOGGER.info("[M2A] closeout done");
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M2A] closeout crashed", t);
        }
    }

    private static ServerPlayer firstPlayer(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    // ------------------------------------------------------------------ 炉级倍数

    /** 金属 -> {input_count, tier}，与内容清单 §二·J 的「按熔点分炉级」一致。 */
    private static final String[][] RECIPE_EXPECT = {
            {"lead", "2", "1"},
            {"titanium", "2", "3"},
            {"tungsten", "2", "3"},
            {"platinum", "2", "4"},
            {"iridium", "3", "4"},
    };

    private static void checkFurnaceRatios() {
        for (String[] expect : RECIPE_EXPECT) {
            String metal = expect[0];
            String path = "/data/godsmith/recipe/material_furnace/raw_" + metal + "_to_" + metal + "_ingot.json";
            JsonObject json = readJson(path);
            int input = json == null ? -1 : intOf(json, "input_count", 1);
            int tier = json == null ? -1 : intOf(json, "tier", 1);
            boolean ok = json != null && input == Integer.parseInt(expect[1]) && tier == Integer.parseInt(expect[2]);
            Godsmith.LOGGER.info("[M2A] furnace metal={} input={} tier={} expect_input={} expect_tier={} ok={}",
                    metal, input, tier, expect[1], expect[2], ok);
        }
    }

    // ------------------------------------------------------------------ 时运

    /** 普通矿：时运要明显提高掉落；天地造物矿：时运完全无效。 */
    private static void checkFortune(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ItemStack plain = new ItemStack(Items.IRON_PICKAXE);
        ItemStack fortune = new ItemStack(Items.DIAMOND_PICKAXE);
        fortune.enchant(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), 3);

        checkFortuneOre(level, player, ModBlocks.ORES.get("zinc_ore").get(), plain, fortune, true);
        checkFortuneOre(level, player, ModBlocks.ORES.get("deepslate_silver_ore").get(), plain, fortune, true);
        checkFortuneOre(level, player, ModBlocks.ORES.get("earth_vein_ore").get(), plain, fortune, false);
        checkFortuneOre(level, player, ModBlocks.ORES.get("star_ore").get(), plain, fortune, false);
    }

    private static void checkFortuneOre(ServerLevel level, ServerPlayer player, Block block,
                                        ItemStack plain, ItemStack fortune, boolean shouldScale) {
        BlockPos pos = player.blockPosition().above(4);
        BlockState old = level.getBlockState(pos);
        double plainAvg = averageDrops(level, player, block, plain, pos);
        double fortuneAvg = averageDrops(level, player, block, fortune, pos);
        level.setBlockAndUpdate(pos, old);

        boolean ok = shouldScale ? fortuneAvg > plainAvg * 1.05 : Math.abs(fortuneAvg - plainAvg) < 0.02;
        Godsmith.LOGGER.info("[M2A] fortune ore={} plain={} fortune3={} scales={} ok={}",
                block.builtInRegistryHolder().key().location(), String.format("%.3f", plainAvg),
                String.format("%.3f", fortuneAvg), shouldScale, ok);
    }

    private static double averageDrops(ServerLevel level, ServerPlayer player, Block block,
                                       ItemStack tool, BlockPos pos) {
        BlockState state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        long total = 0;
        for (int i = 0; i < ROLLS; i++) {
            List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, tool);
            for (ItemStack drop : drops) {
                total += drop.getCount();
            }
        }
        return (double) total / ROLLS;
    }

    // ------------------------------------------------------------------ 锡矿兼容

    // ------------------------------------------------------------ 材料档案（M2-A 之后追加）

    /**
     * 材料档案自检：注册表里一共有多少份档案、几个代表物品能查到什么档位与特性。
     * <p>
     * 只用 ASCII 输出：`C:\tmp\mcclient.log` 里的中文会被控制台编码替换成 U+FFFD，
     * 带中文的日志等于没法 grep。
     */
    private static void checkMaterialProfiles(MinecraftServer server) {
        var access = server.registryAccess();
        int total = com.godsmith.material.MaterialProfiles.all(access).size();
        Godsmith.LOGGER.info("[M2A] material profiles={}", total);

        String[][] samples = {
                {"minecraft:iron_ingot", "iron_ingot"},
                {"minecraft:diamond", "diamond"},
                {"godsmith:steel_ingot", "steel_ingot"},
                {"godsmith:palm_star", "palm_star"},
                {"godsmith:tungsten_ingot", "tungsten_ingot"},
                // 2026-12-06 扩容：粒 / 木棍 / 烈焰棒 / 下界之星 / 龙蛋 / 真火碎片 / 竹子 都要有档案
                {"minecraft:iron_nugget", "iron_nugget"},
                {"minecraft:gold_nugget", "gold_nugget"},
                {"minecraft:stick", "stick"},
                {"minecraft:bamboo", "bamboo"},
                {"minecraft:blaze_rod", "blaze_rod"},
                {"minecraft:nether_star", "nether_star"},
                {"minecraft:dragon_egg", "dragon_egg"},
                // 第三批：旋风棒 / 沉重核心 / 海洋之心 / 兔子皮 / 犰狳鳞甲 / 潜影壳
                {"minecraft:breeze_rod", "breeze_rod"},
                {"minecraft:heavy_core", "heavy_core"},
                {"minecraft:heart_of_the_sea", "heart_of_the_sea"},
                {"minecraft:rabbit_hide", "rabbit_hide"},
                {"minecraft:armadillo_scute", "armadillo_scute"},
                {"minecraft:shulker_shell", "shulker_shell"},
                {"godsmith:true_fire_shard", "true_fire_shard"},
        };
        for (String[] sample : samples) {
            var id = net.minecraft.resources.ResourceLocation.parse(sample[0]);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
            var stack = new net.minecraft.world.item.ItemStack(item);
            var profile = com.godsmith.material.MaterialProfiles.find(access, stack);
            Godsmith.LOGGER.info("[M2A] material id={} found={} tier={} traits={}",
                    sample[0], profile.isPresent(),
                    profile.map(h -> h.value().tier().id()).orElse("-"),
                    profile.map(h -> String.join("|", h.value().traits())).orElse("-"));
        }
        // 石头不是材料：查不到档案才算「没把整个物品表都当材料」
        var stone = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE);
        Godsmith.LOGGER.info("[M2A] material stone found={}",
                com.godsmith.material.MaterialProfiles.find(access, stone).isPresent());
    }

    private static void checkTinCompat(MinecraftServer server) {
        List<String> loaded = new ArrayList<>();
        for (String mod : TinOreCondition.TIN_MODS) {
            if (ModList.get().isLoaded(mod)) {
                loaded.add(mod);
            }
        }
        // 条件编解码器注册在 NeoForge 的 CONDITION_CODECS 注册表里，要从 registryAccess 拿实例再查
        ResourceLocation conditionId = ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, "tin_ore_worldgen");
        boolean conditionRegistered = server.registryAccess()
                .registry(NeoForgeRegistries.Keys.CONDITION_CODECS)
                .map(registry -> registry.containsKey(conditionId))
                .orElse(false);
        JsonObject modifier = readJson("/data/godsmith/neoforge/biome_modifier/ore_overworld_tin.json");
        boolean fileHasCondition = modifier != null
                && modifier.toString().contains("godsmith:tin_ore_worldgen")
                && modifier.toString().contains("godsmith:tin_ore");
        boolean autoWouldGenerate = loaded.isEmpty();
        Godsmith.LOGGER.info(
                "[M2A] tin mode={} external={} autoWouldGenerate={} conditionRegistered={} modifierFileOk={}",
                GodsmithConfig.TIN_ORE_WORLDGEN.get(), loaded, autoWouldGenerate, conditionRegistered, fileHasCondition);
        // 三态判定表：一次跑完把 ALWAYS / AUTO / NEVER 都算一遍（不需要改配置重启三次）
        for (GodsmithConfig.TinOreMode mode : GodsmithConfig.TinOreMode.values()) {
            boolean withExternal = TinOreCondition.decide(mode, id -> true);
            boolean withoutExternal = TinOreCondition.decide(mode, id -> false);
            Godsmith.LOGGER.info("[M2A] tin-decision mode={} withExternalTin={} withoutExternalTin={}",
                    mode, withExternal, withoutExternal);
        }
    }

    // ------------------------------------------------------------------ 小工具

    private static JsonObject readJson(String classpath) {
        try (InputStream in = M2ACloseoutSelfTest.class.getResourceAsStream(classpath)) {
            if (in == null) {
                return null;
            }
            JsonElement element = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (Exception e) {
            Godsmith.LOGGER.warn("[M2A] read {} failed: {}", classpath, e.toString());
            return null;
        }
    }

    private static int intOf(JsonObject json, String key, int fallback) {
        return json.has(key) ? json.get(key).getAsInt() : fallback;
    }
}
