package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 模块：开发自检 —— M2-A 矿石与世界生成的「物品层」。
 * <p>
 * 为什么用 ServerStartedEvent + 类路径读文件，而不是进游戏敲命令：
 * <ol>
 *   <li>命令要靠窗口焦点，实测会丢键（见 docs/踩坑记录.md 第 35 条）；</li>
 *   <li>语言文件与贴图是**资源包**内容，服务端注册表里看不到，
 *       但 dev 环境与正式 jar 里它们都在类路径上（{@code assets/godsmith/...}），
 *       所以这里直接按类路径检查「模型/lang/贴图」有没有漏生成 —— 这是脚本漏写的唯一早期信号。</li>
 * </ol>
 * 只读，不改世界、不给物品，因此可以放心在自检模式里跑。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class WorldgenSelfTest {

    private WorldgenSelfTest() {
    }

    /** 只跑一次：数据包重载 / 换维度不重复刷日志。 */
    private static boolean done;

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        done = true;

        Godsmith.LOGGER.info("[矿石自检] 扩展金属 锭={} 粗矿={}（期望 13/13）",
                ModItems.METAL_INGOTS.size(), ModItems.RAW_ORES.size());

        JsonObject zh = readLang("zh_cn");
        JsonObject en = readLang("en_us");
        int missing = 0;

        for (Map.Entry<String, ? extends net.neoforged.neoforge.registries.DeferredItem<Item>> entry
                : ModItems.METAL_INGOTS.entrySet()) {
            String metal = entry.getKey();
            ResourceLocation ingotId = entry.getValue().getId();
            ResourceLocation rawId = ModItems.RAW_ORES.get(metal).getId();
            // 注册名必须真的能查到物品实例：DeferredItem#get() 拿到的是注册表里的对象，
            // 如果注册名拼错（比如多写一个 godsmith: 前缀），这里会直接抛异常而不是静默为空气
            boolean ingotOk = BuiltInRegistries.ITEM.get(ingotId) != null;
            boolean rawOk = BuiltInRegistries.ITEM.get(rawId) != null;
            boolean zhOk = hasName(zh, ingotId) && hasName(zh, rawId);
            boolean enOk = hasName(en, ingotId) && hasName(en, rawId);
            boolean texOk = hasTexture(ingotId) && hasTexture(rawId);
            if (!(ingotOk && rawOk && zhOk && enOk && texOk)) {
                missing++;
            }
            Rarity rarity = entry.getValue().get().getDefaultInstance().getRarity();
            Godsmith.LOGGER.info("[矿石自检] {} 锭={} 粗矿={} 稀有度={} 注册={}/{} 名字zh={} en={} 贴图={}",
                    metal, ingotId, rawId, rarity, ingotOk, rawOk, zhOk, enOk, texOk);
        }

        for (Map.Entry<String, ? extends net.neoforged.neoforge.registries.DeferredItem<Item>> entry
                : Map.of("palm_star", ModItems.PALM_STAR, "earth_vein", ModItems.EARTH_VEIN).entrySet()) {
            ResourceLocation id = entry.getValue().getId();
            boolean ok = BuiltInRegistries.ITEM.get(id) != null && hasName(zh, id) && hasName(en, id) && hasTexture(id);
            if (!ok) {
                missing++;
            }
            Godsmith.LOGGER.info("[矿石自检] 天地造物 {} = {}（注册+名字+贴图={}）", entry.getKey(), id, ok);
        }

        Godsmith.LOGGER.info("[矿石自检] 物品层结论：缺失 {} 项（0 = 全部就绪）", missing);

        checkOreBlocks(zh, en);
    }

    /**
     * 方块层：24 个矿的注册名、资源（blockstate/模型/贴图/掉落表）、语言、镐标签，以及
     * 「普通矿必须有时运、天地造物矿必须没有时运」这条语义 —— 掉落表是 JSON，
     * 写错 apply_bonus 不会报错，只会让某类矿偷偷多掉或少掉。
     */
    private static void checkOreBlocks(JsonObject zh, JsonObject en) {
        // 天地造物矿（不吃时运）与普通矿的分界，用掉落表里有没有 apply_bonus 来验证
        java.util.Set<String> noFortune = java.util.Set.of(
                "star_ore", "true_fire_ore", "primordial_ore", "earth_vein_ore");
        int blockMissing = 0;

        for (Map.Entry<String, ? extends net.neoforged.neoforge.registries.DeferredBlock<net.minecraft.world.level.block.Block>>
                entry : com.godsmith.registry.ModBlocks.ORES.entrySet()) {
            String id = entry.getKey();
            ResourceLocation rl = entry.getValue().getId();
            var state = entry.getValue().get().defaultBlockState();

            boolean registered = BuiltInRegistries.BLOCK.get(rl) != null;
            boolean resources = hasClasspath("/assets/godsmith/blockstates/" + id + ".json")
                    && hasClasspath("/assets/godsmith/models/block/" + id + ".json")
                    && hasClasspath("/assets/godsmith/models/item/" + id + ".json")
                    && hasClasspath("/assets/godsmith/textures/block/" + id + ".png");
            boolean loot = hasClasspath("/data/godsmith/loot_table/blocks/" + id + ".json");
            boolean names = zh.has("block.godsmith." + id) && en.has("block.godsmith." + id);
            // 镐标签必须在服务端启动后才绑定（ServerStartedEvent 里 tag 已加载）
            boolean pickaxe = state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE);
            boolean fortuneAsExpected = loot && lootHasFortuneBonus(id) == !noFortune.contains(id);

            if (!(registered && resources && loot && names && pickaxe && fortuneAsExpected)) {
                blockMissing++;
            }
            Godsmith.LOGGER.info("[矿石自检] 方块 {} 注册={} 资源={} 掉落表={} 名字={} 镐标签={} 时运符合预期={}",
                    rl, registered, resources, loot, names, pickaxe, fortuneAsExpected);
        }

        Godsmith.LOGGER.info("[矿石自检] 方块层结论：共 {} 个矿，缺失 {} 项（0 = 全部就绪）",
                com.godsmith.registry.ModBlocks.ORES.size(), blockMissing);
    }

    /** 类路径上有没有这个文件（dev 的 run 目录与正式 jar 里都是同一套路径）。 */
    private static boolean hasClasspath(String path) {
        return WorldgenSelfTest.class.getResource(path) != null;
    }

    /** 掉落表里是否写了时运函数（{@code minecraft:apply_bonus}）。 */
    private static boolean lootHasFortuneBonus(String id) {
        String path = "/data/godsmith/loot_table/blocks/" + id + ".json";
        try (InputStream in = WorldgenSelfTest.class.getResourceAsStream(path)) {
            if (in == null) {
                return false;
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return text.contains("minecraft:apply_bonus");
        } catch (Exception e) {
            Godsmith.LOGGER.warn("[矿石自检] 读掉落表失败 {}：{}", path, e.toString());
            return false;
        }
    }

    /** 读类路径上的语言文件；读不到就返回空对象（后面的检查会全部记为缺失）。 */
    private static JsonObject readLang(String locale) {
        String path = "/assets/godsmith/lang/" + locale + ".json";
        try (InputStream in = WorldgenSelfTest.class.getResourceAsStream(path)) {
            if (in == null) {
                Godsmith.LOGGER.warn("[矿石自检] 找不到语言文件 {}", path);
                return new JsonObject();
            }
            JsonElement root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return root.isJsonObject() ? root.getAsJsonObject() : new JsonObject();
        } catch (Exception e) {
            Godsmith.LOGGER.warn("[矿石自检] 读语言文件失败 {}：{}", path, e.toString());
            return new JsonObject();
        }
    }

    /** 语言文件里必须有 {@code item.godsmith.<path>} 这一条，否则游戏里显示成原始 key。 */
    private static boolean hasName(JsonObject lang, ResourceLocation id) {
        return lang.has("item." + id.getNamespace() + "." + id.getPath());
    }

    /** 贴图是否被打进资源包（只证明文件存在，不证明画得好看）。 */
    private static boolean hasTexture(ResourceLocation id) {
        String path = "/assets/" + id.getNamespace() + "/textures/item/" + id.getPath() + ".png";
        return WorldgenSelfTest.class.getResource(path) != null;
    }
}
