package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.material.MaterialProfile;
import com.godsmith.material.MaterialProfiles;
import com.godsmith.recipe.MaterialFurnaceRecipe;
import com.godsmith.registry.ModItems;
import com.godsmith.registry.ModRecipeTypes;
import com.godsmith.smith.MaterialQuality;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * 模块：开发自检 —— 日程第 4 条「传说材料 12 种」的四项验收。
 * <p>
 * 为什么这四项一起查：传说材料是「物品 + 配方 + 材料档案 + 贴图」四件套，
 * 少任何一件都不会崩，只会静默地变成「炼不出来 / 面板不显示 / 紫黑方块」这类问题，
 * 靠肉眼在创造页签里翻很难发现。所以做成一次性全查：
 * <ol>
 *   <li><b>物品</b>：12 个 id 都注册进了 {@code BuiltInRegistries.ITEM}，且栈非空。</li>
 *   <li><b>配方</b>：材料熔炉配方里恰好有 12 条产出是它们，每条都是
 *       {@code input = 山铜锭}、{@code tier = 4}、{@code ticks = 240}、{@code mode = melt}，
 *       且<b>催化剂两两不同</b>（催化剂撞了等于两条分支其实是一条）。</li>
 *   <li><b>材料档案</b>：数据包注册表 {@code godsmith:material} 里每条都是 {@code legendary} 档、
 *       至少 2 个特性、描述键非空（否则 tooltip 第三行会显示原始键名）。</li>
 *   <li><b>资源</b>：模型与贴图文件真的在 jar/classpath 里（服务端也能看 classpath，
 *       所以这条不需要客户端探针）。</li>
 * </ol>
 * 日志一律 {@code [M4]} 纯 ASCII 前缀：控制台编码会把中文替换成 U+FFFD，只有 ASCII 能稳定 grep。
 * 只读，不改世界，但仍挂在 {@link TestMode#isAutoSelfTest()} 后面（正常启动不跑）。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class LegendaryMaterialSelfTest {

    private LegendaryMaterialSelfTest() {
    }

    private static boolean done;

    /** 期望的 12 个 id 与催化剂：和 docs/内容清单.md 二·B3 的编号一一对应（也等于生成器里的顺序）。 */
    private static final String[][] EXPECTED = {
            {"astral_ingot", "minecraft:amethyst_shard"},
            {"pyric_ingot", "minecraft:blaze_powder"},
            {"abyssal_ingot", "minecraft:prismarine_crystals"},
            {"fulgur_ingot", "minecraft:redstone"},
            {"chrono_ingot", "minecraft:echo_shard"},
            {"terrene_ingot", "minecraft:obsidian"},
            {"titansteel_ingot", "godsmith:titanium_ingot"},
            {"stainless_ingot", "godsmith:chromium_ingot"},
            {"crucible_steel_ingot", "godsmith:tungsten_ingot"},
            {"osmiridium_ingot", "godsmith:osmium_ingot"},
            {"cobalt_chrome_ingot", "godsmith:cobalt_ingot"},
            {"platiniridium_ingot", "godsmith:platinum_ingot"},
    };

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        MinecraftServer server = event.getServer();
        // 晚于 M2A(160) / M2B 的批次，避免几条自检挤在同一刻抢 CPU
        if (server.getTickCount() < 240) {
            return;
        }
        done = true;
        try {
            int items = checkItems();
            int recipes = checkRecipes(server);
            int profiles = checkProfiles(server);
            int assets = checkAssets();
            boolean ok = items == EXPECTED.length && recipes == EXPECTED.length
                    && profiles == EXPECTED.length && assets == EXPECTED.length;
            Godsmith.LOGGER.info("[M4] legendary result ok={} items={} recipes={} profiles={} assets={}",
                    ok, items, recipes, profiles, assets);
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M4] legendary crashed", t);
        }
    }

    // ------------------------------------------------------------------ 1) 物品

    private static int checkItems() {
        int ok = 0;
        for (String[] row : EXPECTED) {
            String id = row[0];
            ResourceLocation key = ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, id);
            boolean registered = BuiltInRegistries.ITEM.containsKey(key);
            Item item = registered ? BuiltInRegistries.ITEM.get(key) : null;
            ItemStack stack = item == null ? ItemStack.EMPTY : new ItemStack(item);
            boolean good = registered && !stack.isEmpty();
            // 同时核对 Java 侧的 map 与实际注册一致（漏写 map 会导致创造页签里没有它）
            boolean inMap = ModItems.legendaryIngot(id) != null;
            if (!good || !inMap) {
                Godsmith.LOGGER.warn("[M4] legendary item id={} registered={} inMap={} ok=false",
                        id, registered, inMap);
            } else {
                ok++;
            }
        }
        Godsmith.LOGGER.info("[M4] legendary items ok={} total={}", ok, EXPECTED.length);
        return ok;
    }

    // ------------------------------------------------------------------ 2) 配方

    private static int checkRecipes(MinecraftServer server) {
        Set<String> seenCatalysts = new LinkedHashSet<>();
        int ok = 0;
        for (var holder : server.getRecipeManager().getAllRecipesFor(ModRecipeTypes.MATERIAL_FURNACE.get())) {
            MaterialFurnaceRecipe recipe = holder.value();
            ResourceLocation outId = BuiltInRegistries.ITEM.getKey(recipe.result().getItem());
            if (!Godsmith.MODID.equals(outId.getNamespace())) {
                continue;
            }
            Optional<String[]> expected = findExpected(outId.getPath());
            if (expected.isEmpty()) {
                continue;   // 不是传说分支（粗矿→锭、回炉等），跳过
            }
            String catalystId = recipe.catalyst().isEmpty()
                    ? ""
                    : String.valueOf(recipe.catalyst().getItems()[0].getItem().builtInRegistryHolder().key().location());
            boolean good = recipe.input().test(new ItemStack(ModItems.ORICHALCUM_INGOT.get()))
                    && catalystId.equals(expected.get()[1])
                    && recipe.tier() == 4
                    && recipe.ticks() == 240
                    && !recipe.isRefine();
            seenCatalysts.add(catalystId);
            Godsmith.LOGGER.info("[M4] legendary recipe id={} catalyst={} tier={} ticks={} mode={} ok={}",
                    outId.getPath(), catalystId, recipe.tier(), recipe.ticks(),
                    recipe.isRefine() ? MaterialFurnaceRecipe.MODE_REFINE : MaterialFurnaceRecipe.MODE_MELT, good);
            if (good) {
                ok++;
            }
        }
        Godsmith.LOGGER.info("[M4] legendary recipes ok={} total={} distinct_catalysts={}",
                ok, EXPECTED.length, seenCatalysts.size());
        return ok;
    }

    private static Optional<String[]> findExpected(String path) {
        for (String[] row : EXPECTED) {
            if (row[0].equals(path)) {
                return Optional.of(row);
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ 3) 材料档案

    private static int checkProfiles(MinecraftServer server) {
        int ok = 0;
        for (String[] row : EXPECTED) {
            String id = row[0];
            Item item = ModItems.legendaryIngot(id) == null ? null : ModItems.legendaryIngot(id).get();
            if (item == null) {
                Godsmith.LOGGER.warn("[M4] legendary profile id={} item_missing=true", id);
                continue;
            }
            Optional<Holder.Reference<MaterialProfile>> found =
                    MaterialProfiles.find(server.registryAccess(), new ItemStack(item));
            boolean good = found.isPresent()
                    && found.get().value().tier() == MaterialQuality.LEGENDARY
                    && found.get().value().traits().size() >= 2
                    && !found.get().value().note().orElse("").isBlank();
            if (good) {
                ok++;
                Godsmith.LOGGER.info("[M4] legendary profile id={} tier={} traits={} ok=true",
                        id, found.get().value().tier().name().toLowerCase(),
                        String.join("+", found.get().value().traits()));
            } else {
                Godsmith.LOGGER.warn("[M4] legendary profile id={} found={} tier={} ok=false",
                        id, found.isPresent(),
                        found.map(p -> p.value().tier().name()).orElse("none"));
            }
        }
        Godsmith.LOGGER.info("[M4] legendary profiles ok={} total={}", ok, EXPECTED.length);
        return ok;
    }

    // ------------------------------------------------------------------ 4) 模型与贴图

    private static int checkAssets() {
        int ok = 0;
        for (String[] row : EXPECTED) {
            String id = row[0];
            boolean model = resourceExists("/assets/godsmith/models/item/" + id + ".json");
            boolean texture = resourceExists("/assets/godsmith/textures/item/" + id + ".png");
            if (model && texture) {
                ok++;
            } else {
                Godsmith.LOGGER.warn("[M4] legendary asset id={} model={} texture={} ok=false",
                        id, model, texture);
            }
        }
        Godsmith.LOGGER.info("[M4] legendary assets ok={} total={}", ok, EXPECTED.length);
        return ok;
    }

    /** 在 classpath 上找资源（dev 环境 = build/resources/main，发布后 = jar 内）。 */
    private static boolean resourceExists(String path) {
        try (var stream = LegendaryMaterialSelfTest.class.getResourceAsStream(path)) {
            return stream != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** 自检用：把 12 个 id 打一遍，方便手动触发时看清单。 */
    public static void dump() {
        for (String[] row : EXPECTED) {
            Godsmith.LOGGER.info("[M4] legendary id={} catalyst={}", row[0], row[1]);
        }
    }
}

