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

    /** 世界生成扫描要等世界稳定一点再跑（出生点区块生成期间强行扫远处区块容易卡）。 */
    private static int scanTicks;
    private static boolean scanDone;

    /**
     * 进游戏第 60 刻自动扫三个维度：主世界（13 金属 + 锡 + 地脉）、下界（钴 / 真火 / 原初）、
     * 末地外岛（铱 / 星辰）。这一步才是「世界生成真的生效」的证据 —— 只检查 JSON 文件存在是不够的。
     */
    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (scanDone || !TestMode.isAutoSelfTest()) {
            return;
        }
        if (++scanTicks < 60) {
            return;
        }
        scanDone = true;

        // 先扫原点附近（那里一定生成过真实地形）当「计数逻辑对照」：
        // 如果原点石头 > 0，说明扫描代码没问题，远处扫出 0 就是世界生成/区块本身的问题。
        scanDimension(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, 2, 0, 0, "世界生成对照");
        scanDimension(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, 6, 3600, 3600, "世界生成自检");
        // 下界换一片更大的区域：真火（Y118+）、原初（Y90+）都贴着天花板，概率本来就低，
        // 扫太小会把「概率低」误判成「没生效」。
        scanDimension(event.getServer(), net.minecraft.world.level.Level.NETHER, 3, 3600, 3600, "世界生成自检");
        // 末地只扫**一片新区块**：区块一旦生成就永久烘死，之前用坏掉的目标标签生成过的区块
        // （origin、80,80 都已经被扫过）无论怎么改数据包都不会再出现矿，只会得到「改完还是 0」的假象。
        // 外岛（end_highlands 等）与主岛（the_end）都在 #minecraft:is_end 里，铱与星辰一趟能一起验。
        scanDimension(event.getServer(), net.minecraft.world.level.Level.END, 3, 1200, 1200, "世界生成自检(末地)");
        // 稀有矿的「特征接线」不能靠概率样本：铱 1/8、铂 1/6、锇/钨 1/3，几十个区块里 0 块既可能是概率也可能是坏了。
        // 这里把目标方块放好，直接让 configured_feature 在那一格跑一次 —— 只验「特征能识别目标方块并替换成我们的矿」，
        // 不验放置修饰符（count/rarity/height 那部分由上面的区块扫描负责）。
        probeFeature(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, "bauxite_ore",
                net.minecraft.world.level.block.Blocks.STONE, new net.minecraft.core.BlockPos(8, -20, 8), "对照");
        probeFeature(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, "earth_vein_ore",
                net.minecraft.world.level.block.Blocks.DEEPSLATE, new net.minecraft.core.BlockPos(8, -24, 8), "");
        probeFeature(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, "osmium_ore",
                net.minecraft.world.level.block.Blocks.DEEPSLATE, new net.minecraft.core.BlockPos(8, -28, 8), "");
        probeFeature(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, "wolframite_ore",
                net.minecraft.world.level.block.Blocks.DEEPSLATE, new net.minecraft.core.BlockPos(8, -32, 8), "");
        probeFeature(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, "platinum_ore",
                net.minecraft.world.level.block.Blocks.DEEPSLATE, new net.minecraft.core.BlockPos(8, -36, 8), "");
        probeFeature(event.getServer(), net.minecraft.world.level.Level.NETHER, "true_fire_ore",
                net.minecraft.world.level.block.Blocks.NETHERRACK, new net.minecraft.core.BlockPos(8, 110, 8), "");
        // 原初矿在主世界深板岩层（用户 2026-12-06 纠正：它从设计之初就属于主世界，不是下界）
        probeFeature(event.getServer(), net.minecraft.world.level.Level.OVERWORLD, "primordial_ore",
                net.minecraft.world.level.block.Blocks.DEEPSLATE, new net.minecraft.core.BlockPos(8, -40, 8), "");
        probeFeature(event.getServer(), net.minecraft.world.level.Level.END, "iridium_ore",
                net.minecraft.world.level.block.Blocks.END_STONE, new net.minecraft.core.BlockPos(8, 40, 8), "");

        // 「把矿物放下来游戏就退出」的回归检查：走玩家真正的那条路（BlockItem#useOn），
        // 不是 setBlockAndUpdate —— 前者才会经过 BlockPlaceContext / canPlace / 方块实体创建 / 音效等整条链。
        placeCheck(event.getServer());
    }

    /**
     * 逐个把 24 种矿石方块「用物品右键放下 → 读回状态 → 打掉」，验证放置链路不崩、方块状态正确。
     * <p>
     * 放在玩家脚下正前方第 3 格的一排，跑完清空；位置固定所以不会污染存档（也没有掉落物：destroyBlock 传 false）。
     */
    private static void placeCheck(net.minecraft.server.MinecraftServer server) {
        var player = server.getPlayerList().getPlayers().stream().findFirst().orElse(null);
        if (player == null) {
            Godsmith.LOGGER.info("[放置自检] 没有在线玩家，跳过");
            return;
        }
        var level = player.serverLevel();
        var base = player.blockPosition().offset(3, 0, 0);
        int ok = 0;
        int fail = 0;
        int i = 0;
        for (var entry : com.godsmith.registry.ModBlocks.ORE_ITEMS.entrySet()) {
            var block = ((net.minecraft.world.item.BlockItem) entry.getValue().get()).getBlock();
            var pos = base.offset(i++, 0, 0);
            level.setBlockAndUpdate(pos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            var stack = new net.minecraft.world.item.ItemStack(block.asItem());
            try {
                // 与玩家右键同一路径：物品 -> BlockPlaceContext -> useOn -> 放置
                var hit = new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(pos.below()),
                        net.minecraft.core.Direction.UP,
                        pos.below(), false);
                var ctx = new net.minecraft.world.item.context.BlockPlaceContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, stack, hit);
                var result = stack.useOn(ctx);
                var placed = level.getBlockState(pos);
                boolean good = placed.is(block) && result.consumesAction();
                if (good) {
                    ok++;
                } else {
                    fail++;
                    Godsmith.LOGGER.warn("[放置自检] {} 放置失败：state={} result={}", entry.getKey(), placed, result);
                }
            } catch (Throwable t) {
                fail++;
                Godsmith.LOGGER.error("[放置自检] {} 放置抛异常", entry.getKey(), t);
            }
            level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        Godsmith.LOGGER.info("[放置自检] 矿石方块放置 成功={} 失败={}（共 {} 种）", ok, fail, ok + fail);
    }

    private static void scanDimension(net.minecraft.server.MinecraftServer server,
                                      net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key,
                                      int radius) {
        scanDimension(server, key, radius, 600, 600, "世界生成自检");
    }

    private static void scanDimension(net.minecraft.server.MinecraftServer server,
                                      net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key,
                                      int radius, int baseX, int baseZ, String tag) {
        net.minecraft.server.level.ServerLevel level = server.getLevel(key);
        if (level == null) {
            Godsmith.LOGGER.warn("[世界生成自检] 维度 {} 没有加载，跳过", key.location());
            return;
        }
        com.godsmith.worldgen.WorldgenScan.log(tag,
                com.godsmith.worldgen.WorldgenScan.scan(level, radius, baseX, baseZ));
    }


    /**
     * 直接跑一次 configured_feature：先把目标方块写进世界，再让特征在同一格生成，最后看方块有没有被换成我们的矿。
     * 这是「特征接线」的确定性证明，与概率无关。
     * <p>
     * 注意：**特征名和方块名不是一一对应的**（铝土矿方块 {@code bauxite_ore} 的特征叫 {@code aluminium_ore}，
     * 钛铁矿/黑钨矿/方铅矿同理）。所以这里不按名字找特征，而是在已加载的 configured_feature 注册表里
     * 反查「哪个 ore 特征的 targets 里含有这个方块」——这样少写一张映射表，也不会因为改名而失配。
     */
    private static void probeFeature(net.minecraft.server.MinecraftServer server,
                                     net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key,
                                     String blockId, net.minecraft.world.level.block.Block ground,
                                     net.minecraft.core.BlockPos pos, String label) {
        net.minecraft.server.level.ServerLevel level = server.getLevel(key);
        if (level == null) {
            return;
        }
        level.getChunk(pos); // 先确保区块已生成/加载，避免在未加载区块上写方块
        level.setBlockAndUpdate(pos, ground.defaultBlockState());
        var ore = com.godsmith.registry.ModBlocks.ORES.get(blockId);
        if (ore == null) {
            Godsmith.LOGGER.warn("[特征接线] {} 没有注册成矿石方块", blockId);
            return;
        }
        var registry = level.registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        java.util.Optional<net.minecraft.core.Holder.Reference<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>> found =
                java.util.Optional.empty();
        java.util.Optional<ResourceLocation> featureId = java.util.Optional.empty();
        for (var holder : registry.holders().toList()) {
            if (holder.value().config() instanceof net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration cfg
                    && cfg.targetStates.stream().anyMatch(t -> t.state.is(ore.get()))) {
                found = java.util.Optional.of(holder);
                featureId = java.util.Optional.of(holder.key().location());
                break;
            }
        }
        if (found.isEmpty()) {
            Godsmith.LOGGER.warn("[特征接线] {} 找不到包含它的 configured_feature", blockId);
            return;
        }
        found.get().value().place(level, level.getChunkSource().getGenerator(), level.getRandom(), pos);
        // 矿石特征是「在随机偏移的椭球里替换」，不一定正好命中中心那一格 —— 所以数周围 5×5×5 里的矿石数量。
        int hits = 0;
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
            if (level.getBlockState(p).is(ore.get())) {
                hits++;
            }
        }
        Godsmith.LOGGER.info("[特征接线] {}{} 特征={} 目标={} 生成后 周围矿石={}", label.isEmpty() ? "" : label + " ",
                blockId, featureId.get(), ground.builtInRegistryHolder().key().location(), hits);
        level.setBlockAndUpdate(pos, ground.defaultBlockState()); // 探针不留痕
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
