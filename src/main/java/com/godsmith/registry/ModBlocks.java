package com.godsmith.registry;

import com.godsmith.block.BellowsBlock;
import com.godsmith.block.CrystalClusterBlock;
import com.godsmith.block.KeyholeBlock;
import com.godsmith.block.NaturalPlantBlock;
import com.godsmith.block.PipeBlock;
import com.godsmith.block.SealBlock;
import com.godsmith.block.ShapeBlock;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 本 mod 的方块注册表。 */
public final class ModBlocks {
    private ModBlocks() {
    }

    /*
     * 【类说明】方块注册表。
     * DeferredRegister 是「先登记、后实例化」的延迟注册：现在只是把工厂方法交上去，
     * 真正 new 出方块对象要等游戏加载到注册阶段。
     */

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Godsmith.MODID);

    /** 强化台：放入装备 + 强化石，逐级强化。 */
    public static final DeferredBlock<EnhancementTableBlock> ENHANCEMENT_TABLE =
            BLOCKS.registerBlock("enhancement_table", EnhancementTableBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.STONE)
                            .strength(3.5F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE));

    /** 装备锻造台：单方块铁砧造型。 */
    public static final DeferredBlock<com.godsmith.block.ForgeAnvilBlock> FORGE_ANVIL =
            BLOCKS.registerBlock("forge_anvil", com.godsmith.block.ForgeAnvilBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(4.0F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion());

    public static final DeferredItem<BlockItem> FORGE_ANVIL_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("forge_anvil", FORGE_ANVIL);

    /** 强化台的方块物品，放进创造模式物品栏。 */
    /** 方块物品。没有这一行，强化台只能靠 /setblock 放，物品栏和合成表都拿不到它。 */

    public static final DeferredItem<BlockItem> ENHANCEMENT_TABLE_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("enhancement_table", ENHANCEMENT_TABLE);

    /**
     * 材料熔炉核心：多方块机器只放这一格，tier 用 blockstate 表示 0（未成型）/1~4。
     * 硬度给高一点（4.5 / 6.0）：它是整台机器的「命门」，被随手挖掉会很烦。
     */
    public static final DeferredBlock<com.godsmith.block.MaterialFurnaceCoreBlock> MATERIAL_FURNACE_CORE =
            BLOCKS.registerBlock("material_furnace_core", com.godsmith.block.MaterialFurnaceCoreBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.STONE)
                            .strength(4.5F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE)
                            .lightLevel(state -> state.getValue(com.godsmith.block.MaterialFurnaceCoreBlock.TIER) > 0 ? 8 : 0));

    /**
     * 真火岩浆块：真火碎片 + 岩浆块的产物。继承岩浆块特性，但潜行也会被烫（每次 10 点）。
     */
    public static final DeferredBlock<com.godsmith.block.TruefireMagmaBlock> TRUEFIRE_MAGMA_BLOCK =
            BLOCKS.registerBlock("truefire_magma_block", com.godsmith.block.TruefireMagmaBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_ORANGE)
                            // 亮度 15：真火地砖在黑暗中自己发亮，是四级炉/竞技场的照明来源
                            .lightLevel(state -> 15)
                            .strength(2.0F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .randomTicks());

    public static final DeferredItem<BlockItem> TRUEFIRE_MAGMA_BLOCK_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("truefire_magma_block", TRUEFIRE_MAGMA_BLOCK);

    public static final DeferredItem<BlockItem> MATERIAL_FURNACE_CORE_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("material_furnace_core", MATERIAL_FURNACE_CORE);

    /**
     * 矿石方块（M2-A 矿石与世界生成）。
     * <p>
     * 【为什么用 Map + 循环】
     * 24 个矿只有「底图 / 亮度」不同，属性必须按底图成组给（石头矿 3.0 硬度、
     * 深板岩矿 4.5 硬度、下界岩/末地石矿各自的声音），写 24 份 Properties 只会让
     * 「某个矿忘了 requiresCorrectToolForDrops」这种错误藏起来。
     * <p>
     * 【挖掘等级不写在 Properties 里】
     * 「石镐能挖 / 要铁镐 / 要钻石镐」由数据包方块标签
     * {@code minecraft:needs_stone_tool / needs_iron_tool / needs_diamond_tool} 决定，
     * 见 tools/gen_data.py 的 ORE_SPECS；代码这边只声明「必须正确工具才掉东西」。
     */
    public static final java.util.Map<String, DeferredBlock<net.minecraft.world.level.block.Block>> ORES =
            new java.util.LinkedHashMap<>();
    public static final java.util.Map<String, DeferredItem<BlockItem>> ORE_ITEMS =
            new java.util.LinkedHashMap<>();

    /** 矿石的「底图族」：决定地图色、硬度、脚步声。 */
    private enum OreBase {
        STONE(MapColor.STONE, 3.0F, SoundType.STONE),
        DEEPSLATE(MapColor.DEEPSLATE, 4.5F, SoundType.STONE),
        NETHER(MapColor.NETHER, 3.0F, SoundType.NETHERRACK),
        END(MapColor.SAND, 3.0F, SoundType.STONE);

        private final MapColor mapColor;
        private final float hardness;
        private final SoundType sound;

        OreBase(MapColor mapColor, float hardness, SoundType sound) {
            this.mapColor = mapColor;
            this.hardness = hardness;
            this.sound = sound;
        }
    }

    private static void registerOre(String id, OreBase base, int light) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .mapColor(base.mapColor)
                .strength(base.hardness, 3.0F)
                .requiresCorrectToolForDrops()
                .sound(base.sound);
        if (light > 0) {
            properties = properties.lightLevel(state -> light);
        }
        DeferredBlock<net.minecraft.world.level.block.Block> block =
                BLOCKS.registerBlock(id, net.minecraft.world.level.block.Block::new, properties);
        ORES.put(id, block);
        ORE_ITEMS.put(id, ModItems.ITEMS.registerSimpleBlockItem(id, block));
    }

    static {
        // 普通金属矿：主世界石头层（有深板岩变体的成对出现）
        registerOre("bauxite_ore", OreBase.STONE, 0);
        registerOre("deepslate_bauxite_ore", OreBase.DEEPSLATE, 0);
        registerOre("magnesite_ore", OreBase.STONE, 0);
        registerOre("zinc_ore", OreBase.STONE, 0);
        registerOre("deepslate_zinc_ore", OreBase.DEEPSLATE, 0);
        registerOre("galena_ore", OreBase.STONE, 0);
        registerOre("deepslate_galena_ore", OreBase.DEEPSLATE, 0);
        registerOre("silver_ore", OreBase.STONE, 0);
        registerOre("deepslate_silver_ore", OreBase.DEEPSLATE, 0);
        registerOre("nickel_ore", OreBase.STONE, 0);
        registerOre("deepslate_nickel_ore", OreBase.DEEPSLATE, 0);
        // 下界 / 只出深板岩层 / 末地外岛
        registerOre("cobalt_ore", OreBase.NETHER, 0);
        registerOre("chromite_ore", OreBase.DEEPSLATE, 0);
        registerOre("ilmenite_ore", OreBase.DEEPSLATE, 0);
        registerOre("osmium_ore", OreBase.DEEPSLATE, 0);
        registerOre("wolframite_ore", OreBase.DEEPSLATE, 0);
        registerOre("platinum_ore", OreBase.DEEPSLATE, 0);
        registerOre("iridium_ore", OreBase.END, 0);
        // 锡矿（§二·E）：给「没有装别的产锡模组」的玩家补上锡
        registerOre("tin_ore", OreBase.STONE, 0);
        registerOre("deepslate_tin_ore", OreBase.DEEPSLATE, 0);
        // 天地造物矿：会自己发光，黑矿洞里也能看见（亮度 7，不刺眼但足够显眼）
        registerOre("star_ore", OreBase.END, 7);
        registerOre("true_fire_ore", OreBase.NETHER, 7);
        registerOre("primordial_ore", OreBase.DEEPSLATE, 7);
        registerOre("earth_vein_ore", OreBase.DEEPSLATE, 7);
    }

    // ---- M2-B 批 1：obsidian 家族（8 形状） ----
    /**
     * 建筑家族的家族名清单（注册顺序 = 创造栏顺序）。
     * <p>
     * 9 个家族：玄石 / 真火石 / 锈铁 / 黄铜 / 星陨石 / 霜石 / 海渊石 / 虚空石 / 骨石。
     * 家族名就是方块 id 的前缀，{@link #stoneProps(String)} 靠前缀决定硬度与音效。
     */
    public static final java.util.List<String> FAMILIES = java.util.List.of(
            "obsidian", "truefire", "rusted_iron", "brass", "starfall", "frost", "abyss", "void", "bone");

    /** 每个家族的 14 个形状：8 个基础形状 + 砖/瓦各 3 种台阶楼梯墙。 */
    public static final java.util.List<String> FAMILY_SHAPES = java.util.List.of(
            "block", "bricks", "tiles", "pillar", "chiseled",
            "slab", "stairs", "wall",
            "bricks_slab", "bricks_stairs", "bricks_wall",
            "tiles_slab", "tiles_stairs", "tiles_wall");

    /**
     * 全部家族方块，key 是 {@code <家族>_<形状>}（例如 {@code obsidian_bricks_slab}）。
     * <p>
     * 用 map 而不是 126 个字段：创造栏、自检、战利品表都按这张表遍历，
     * 新增一个家族只要往 {@link #FAMILIES} 加一行、跑了生成器就有资源。
     */
    public static final java.util.Map<String, DeferredBlock<? extends Block>> FAMILY_BLOCKS =
            new java.util.LinkedHashMap<>();

    static {
        // 第一遍：整块与台阶（楼梯要引用它们的 defaultBlockState，必须先把它们建出来）。
        for (String family : FAMILIES) {
            for (String shape : FAMILY_SHAPES) {
                if (shape.endsWith("stairs")) continue;
                String id = family + "_" + shape;
                DeferredBlock<? extends Block> block = shape.endsWith("slab") ? stoneSlab(id)
                        : shape.endsWith("wall") ? stoneWall(id)
                        : shape.equals("pillar") ? stonePillar(id) : stoneBlock(id);
                FAMILY_BLOCKS.put(id, block);
                ModItems.ITEMS.registerSimpleBlockItem(id, block);
            }
        }
        // 第二遍：楼梯。砖面楼梯用 bricks 整块当 base，瓦面用 tiles，基础楼梯用 block。
        for (String family : FAMILIES) {
            for (String shape : FAMILY_SHAPES) {
                if (!shape.endsWith("stairs")) continue;
                String id = family + "_" + shape;
                String baseName = shape.startsWith("bricks") ? family + "_bricks"
                        : shape.startsWith("tiles") ? family + "_tiles" : family + "_block";
                DeferredBlock<? extends Block> block = stoneStairs(id, FAMILY_BLOCKS.get(baseName));
                FAMILY_BLOCKS.put(id, block);
                ModItems.ITEMS.registerSimpleBlockItem(id, block);
            }
        }
    }

    /** 墙：14 个形状里的 {@code *_wall} 用同一套属性。 */

    /**
     * M2-B 方块家族里的「整块」形状（block / bricks / tiles / chiseled）。
     * <p>
     * 四个形状的方块行为完全一样，只有贴图不同，所以共用这一个工厂方法；
     * 玄石家族用 {@code strength(50, 1200)}（和黑曜石齐平），真火石家族是普通石头的硬度。
     */
    private static DeferredBlock<Block> stoneBlock(String id) {
        return BLOCKS.registerBlock(id, Block::new, stoneProps(id));
    }

    /** 柱：三轴朝向的 RotatedPillarBlock（blockstate 里 axis=x/y/z 三态）。 */
    private static DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> stonePillar(String id) {
        return BLOCKS.registerBlock(id,
                net.minecraft.world.level.block.RotatedPillarBlock::new, stoneProps(id));
    }

    /** 台阶：三个工厂共用同一份方块属性，靠 id 前缀区分玄石/真火石。 */
    private static DeferredBlock<net.minecraft.world.level.block.SlabBlock> stoneSlab(String id) {
        return BLOCKS.registerBlock(id, net.minecraft.world.level.block.SlabBlock::new, stoneProps(id));
    }

    /**
     * 楼梯：{@code base} 决定踩坏/爆炸时参照的方块状态（原版楼梯都这么构造）。
     * 注意 base 必须是「同材质的整块」——砖面楼梯用 bricks，瓦面楼梯用 tiles。
     */
    private static DeferredBlock<net.minecraft.world.level.block.StairBlock> stoneStairs(
            String id, DeferredBlock<? extends Block> base) {
        return BLOCKS.registerBlock(id,
                props -> new net.minecraft.world.level.block.StairBlock(base.get().defaultBlockState(), props),
                stoneProps(id));
    }

    private static DeferredBlock<net.minecraft.world.level.block.WallBlock> stoneWall(String id) {
        return BLOCKS.registerBlock(id, net.minecraft.world.level.block.WallBlock::new, stoneProps(id));
    }

    private static BlockBehaviour.Properties stoneProps(String id) {
        // 三个家族走同一套工厂，靠 id 前缀区分手感：
        // 玄石 = 黑曜石级（50 / 1200，深板岩音），真火石 = 普通石头（4.5 / 12），
        // 锈铁 = 金属（5 / 6、铜音、陶土色地图色），按下去应该像敲铁而不是敲石头。
        if (id.startsWith("rusted_iron")) {
            return BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .requiresCorrectToolForDrops()
                    .strength(5.0F, 6.0F)
                    .sound(SoundType.COPPER);
        }
        if (id.startsWith("brass")) {
            // 黄铜：金属手感，比锈铁软一点
            return BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD)
                    .requiresCorrectToolForDrops()
                    .strength(4.0F, 6.0F)
                    .sound(SoundType.COPPER);
        }
        if (id.startsWith("frost")) {
            // 霜石：脆，像方解石/冰
            return BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND)
                    .requiresCorrectToolForDrops()
                    .strength(3.5F, 8.0F)
                    .sound(SoundType.CALCITE);
        }
        if (id.startsWith("abyss")) {
            // 海渊石：潮湿的石头，带一点海晶石的回声感
            return BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WARPED_NYLIUM)
                    .requiresCorrectToolForDrops()
                    .strength(4.5F, 12.0F)
                    .sound(SoundType.CORAL_BLOCK);
        }
        if (id.startsWith("bone")) {
            // 骨石：轻、脆，音效像骨头
            return BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .requiresCorrectToolForDrops()
                    .strength(2.5F, 4.0F)
                    .sound(SoundType.BONE_BLOCK);
        }
        boolean obsidian = id.startsWith("obsidian");
        boolean starfall = id.startsWith("starfall");
        boolean voidStone = id.startsWith("void");
        float hardness = obsidian ? 50.0F : starfall ? 6.0F : voidStone ? 6.0F : 4.5F;
        float resistance = obsidian ? 1200.0F : starfall ? 18.0F : voidStone ? 24.0F : 12.0F;
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.DEEPSLATE)
                .requiresCorrectToolForDrops()
                .strength(hardness, resistance)
                .sound(SoundType.DEEPSLATE);
    }

    /** 灯：六盏灯只有「光等级 + 贴图」不同，工厂收光等级，避免六段重复属性。 */
    private static DeferredBlock<Block> lampBlock(String id, int light) {
        return BLOCKS.registerBlock(id, Block::new, lampProps(light));
    }

    /** 灯的公共属性（火盆换成自定义方块时复用这套，保证亮度/硬度/音效完全一致）。 */
    private static BlockBehaviour.Properties lampProps(int light) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.GOLD)
                .strength(0.6F, 0.6F)
                .lightLevel(state -> light)
                .sound(SoundType.LANTERN);
    }


    // ---- 批 2：六盏灯（光等级 5/7/10/15） ----
    public static final DeferredBlock<Block> STAR_LANTERN = lampBlock("star_lantern", 10);
    /**
     * 火盆不是满格方块：四条腿 + 桶身 + 翻边，碰撞盒按形状算。
     * 见 {@link com.godsmith.block.EmberBrazierBlock} 与 {@code models/block/ember_brazier.json}。
     */
    public static final DeferredBlock<Block> EMBER_BRAZIER = BLOCKS.registerBlock("ember_brazier",
            com.godsmith.block.EmberBrazierBlock::new, lampProps(15).noOcclusion());
    /**
     * 余烬灯：原来的「立方体灯」形态（2026-12-06 用户要求把灯的形态加回来；火盆另做三维版）。
     * 亮 15，模型走普通 cube_all，不参与 BRAZIER_MODEL。
     */
    public static final DeferredBlock<Block> EMBER_LANTERN = lampBlock("ember_lantern", 15);
    public static final DeferredBlock<Block> FROST_LAMP = lampBlock("frost_lamp", 7);
    public static final DeferredBlock<Block> SEA_LAMP = lampBlock("sea_lamp", 10);
    public static final DeferredBlock<Block> ARC_LAMP = lampBlock("arc_lamp", 15);
    public static final DeferredBlock<Block> VOID_LAMP = lampBlock("void_lamp", 5);

    // ---- 批 2：神匠祭坛（一 id + boss 0..6 七态） ----
    // ---------------- 装饰方块（M2-B 批 5）----------------
    /** 装饰 id -> 方块，创造栏/自检共用。 */
    public static final java.util.Map<String, DeferredBlock<? extends Block>> DECOR_BLOCKS = new java.util.LinkedHashMap<>();

    /** 符文板 / 旗帜的发光值（0 = 不发光）。 */
    private static final java.util.Map<String, Integer> DECOR_LIGHT = java.util.Map.of(
            "rune_plate_forge", 7, "rune_plate_ward", 5, "rune_plate_storm", 9,
            "rune_plate_void", 4, "forge_banner", 0, "cracked_tile", 0);

    /** 矮方块与架子：碰撞盒高度（像素）与类型。 */
    private static final java.util.Map<String, double[]> DECOR_BOXES = java.util.Map.of(
            "quenching_basin", new double[]{0, 0, 0, 16, 10, 16},
            "coal_pile", new double[]{1, 0, 1, 15, 8, 15},
            "slag_heap", new double[]{1, 0, 1, 15, 7, 15},
            "rubble", new double[]{0, 0, 0, 16, 5, 16},
            "mold_rack", new double[]{1, 0, 1, 15, 13, 15},
            "anvil_stand", new double[]{1, 0, 1, 15, 13, 15});

    // ---------------- 自然方块（M2-B 批 4）----------------
    /** 自然方块 id -> 方块，创造栏与自检共用这一张表。 */
    public static final java.util.Map<String, DeferredBlock<? extends Block>> NATURAL_BLOCKS = new java.util.LinkedHashMap<>();

    /** 石材（12）：普通方块，硬度和所需镐由 id 决定。 */
    private static final java.util.List<String> NATURAL_STONES = java.util.List.of(
            "starfall_rock", "truefire_rock", "frost_stone", "deepslate_frost_stone",
            "abyss_stone", "deepslate_abyss_stone", "ember_stone", "deepslate_ember_stone",
            "void_stone", "bone_stone", "deepslate_bone_stone", "obsidian_rock");

    /** 土壤（4）：用锹挖，比石头软。 */
    private static final java.util.List<String> NATURAL_SOILS = java.util.List.of(
            "stardust_sand", "ember_ash", "frost_soil", "abyss_sand");

    /** 晶簇（6）：小碰撞盒 + 自发光，id -> 亮度。 */
    private static final java.util.Map<String, Integer> NATURAL_CLUSTERS = java.util.Map.of(
            "stardust_cluster", 10, "ice_crystal", 7, "sea_crystal", 8,
            "thunder_crystal", 12, "void_crystal", 6, "bone_crystal", 5);

    /** 植物（6）：id -> 自发光亮度（0 = 不发光）。 */
    private static final java.util.Map<String, Integer> NATURAL_PLANTS = java.util.Map.of(
            "stardust_moss", 0, "frost_grass", 0, "sea_tendril", 0,
            "thunder_vine", 0, "void_mycelium", 3, "ember_bloom", 5);

    public static final DeferredBlock<com.godsmith.block.ForgeAltarBlock> FORGE_ALTAR =
            BLOCKS.registerBlock("forge_altar", com.godsmith.block.ForgeAltarBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .requiresCorrectToolForDrops()
                            .strength(8.0F, 30.0F)
                            .lightLevel(state -> 7)
                            .sound(SoundType.DEEPSLATE));

    /**
     * 真火熔岩（流体方块）。
     * <p>
     * 直接用原版 {@link net.minecraft.world.level.block.LiquidBlock}，属性照抄 {@code Blocks.LAVA}：
     * 可替换、无碰撞、满亮度、液体、无掉落物。差别是强化版 —— 更烫、自带 15 亮度。
     */
    public static final DeferredBlock<net.minecraft.world.level.block.LiquidBlock> TRUE_FIRE_LAVA_BLOCK =
            BLOCKS.register("true_fire_lava",
                    () -> new net.minecraft.world.level.block.LiquidBlock(ModFluids.TRUE_FIRE_LAVA.get(),
                            BlockBehaviour.Properties.of()
                            .mapColor(MapColor.FIRE)
                            .replaceable()
                            .noCollission()
                            .randomTicks()
                            .strength(100.0F)
                            .lightLevel(state -> 15)
                            .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                            .noLootTable()
                            .liquid()
                            .sound(SoundType.EMPTY)));

    // M2-B 批 1 的方块物品：必须在 static 块里注册，类体里不能直接写语句
    static {
            // 批 2：锈铁家族 14 个
            // 批 2：六盏灯 + 祭坛
            ModItems.ITEMS.registerSimpleBlockItem("star_lantern", STAR_LANTERN);
        ModItems.ITEMS.registerSimpleBlockItem("ember_lantern", EMBER_LANTERN);
            ModItems.ITEMS.registerSimpleBlockItem("ember_brazier", EMBER_BRAZIER);
            ModItems.ITEMS.registerSimpleBlockItem("frost_lamp", FROST_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("sea_lamp", SEA_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("arc_lamp", ARC_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("void_lamp", VOID_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("forge_altar", FORGE_ALTAR);
    }

    static {
        // 自然方块按「石材 → 土壤 → 晶簇 → 植物」的顺序注册：
        // 植物要引用石材/土壤的方块实例做「能长在什么上面」，顺序反了会拿到 null。
        for (String id : NATURAL_STONES) {
            DeferredBlock<Block> block = BLOCKS.registerBlock(id, Block::new, stoneProps(id));
            NATURAL_BLOCKS.put(id, block);
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
        }
        for (String id : NATURAL_SOILS) {
            DeferredBlock<Block> block = BLOCKS.registerBlock(id, Block::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.6F)
                            .sound(SoundType.SOUL_SAND).requiresCorrectToolForDrops());
            NATURAL_BLOCKS.put(id, block);
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
        }
        for (var entry : NATURAL_CLUSTERS.entrySet()) {
            DeferredBlock<CrystalClusterBlock> block = BLOCKS.registerBlock(entry.getKey(),
                    CrystalClusterBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN)
                            .strength(1.5F, 3.0F).sound(SoundType.AMETHYST_CLUSTER)
                            .lightLevel(state -> entry.getValue())
                            .noOcclusion().requiresCorrectToolForDrops());
            NATURAL_BLOCKS.put(entry.getKey(), block);
            ModItems.ITEMS.registerSimpleBlockItem(entry.getKey(), block);
        }
        // 植物：底座集合按文档给的「长在什么上」。
        // 这里**只记 id、不 get()**：static 块执行时 DeferredBlock 还没绑定，取 .get() 会抛
        // 「Trying to access unbound value」→ 整个模组加载失败（已踩）。
        java.util.Map<String, java.util.List<String>> soil = new java.util.LinkedHashMap<>();
        soil.put("stardust_moss", java.util.List.of("starfall_rock"));
        soil.put("frost_grass", java.util.List.of("frost_stone", "deepslate_frost_stone", "frost_soil"));
        soil.put("sea_tendril", java.util.List.of("abyss_stone", "deepslate_abyss_stone", "abyss_sand"));
        soil.put("thunder_vine", java.util.List.of("thunder_crystal", "starfall_rock"));
        soil.put("void_mycelium", java.util.List.of("void_stone"));
        soil.put("ember_bloom", java.util.List.of("ember_stone", "deepslate_ember_stone", "ember_ash"));

        for (var entry : NATURAL_PLANTS.entrySet()) {
            int light = entry.getValue();
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.PLANT)
                    .instabreak().noCollission().noOcclusion()
                    .sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY);
            if (light > 0) {
                props = props.lightLevel(state -> light);
            }
            var baseIds = soil.get(entry.getKey());
            DeferredBlock<NaturalPlantBlock> block = BLOCKS.registerBlock(entry.getKey(),
                    p2 -> new NaturalPlantBlock(p2, () -> baseIds.stream()
                            .map(NATURAL_BLOCKS::get)
                            .filter(java.util.Objects::nonNull)
                            .map(DeferredBlock::get)
                            .collect(java.util.stream.Collectors.toSet())), props);
            NATURAL_BLOCKS.put(entry.getKey(), block);
            ModItems.ITEMS.registerSimpleBlockItem(entry.getKey(), block);
        }
    }

    static {
        // 装饰方块：锁链用原版 ChainBlock（细柱碰撞 + 可横放 + 可含水），铜管用自定义 PipeBlock（轴跟随视线）
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN)
                    .strength(3.0F, 6.0F).sound(SoundType.CHAIN)
                    .noOcclusion().requiresCorrectToolForDrops();
            DeferredBlock<net.minecraft.world.level.block.ChainBlock> block = BLOCKS.registerBlock("rusted_chain",
                    net.minecraft.world.level.block.ChainBlock::new, props);
            DECOR_BLOCKS.put("rusted_chain", block);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_chain", block);
        }
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.GOLD)
                    .strength(3.0F, 6.0F).sound(SoundType.COPPER)
                    .noOcclusion().requiresCorrectToolForDrops();
            DeferredBlock<PipeBlock> block = BLOCKS.registerBlock("brass_pipe", PipeBlock::new, props);
            DECOR_BLOCKS.put("brass_pipe", block);
            ModItems.ITEMS.registerSimpleBlockItem("brass_pipe", block);
        }
        // 铁格栅：满格但镂空
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(4.0F, 8.0F).sound(SoundType.METAL)
                    .noOcclusion().requiresCorrectToolForDrops();
            DeferredBlock<Block> block = BLOCKS.registerBlock("iron_grate", Block::new, props);
            DECOR_BLOCKS.put("iron_grate", block);
            ModItems.ITEMS.registerSimpleBlockItem("iron_grate", block);
        }
        // 骨栅栏：FenceBlock（连接逻辑全在原版里）
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.SAND)
                    .strength(2.0F, 3.0F).sound(SoundType.BONE_BLOCK);
            DeferredBlock<net.minecraft.world.level.block.FenceBlock> block = BLOCKS.registerBlock("bone_fence",
                    net.minecraft.world.level.block.FenceBlock::new, props);
            DECOR_BLOCKS.put("bone_fence", block);
            ModItems.ITEMS.registerSimpleBlockItem("bone_fence", block);
        }
        // 符文板 / 旗帜：满格 +（可选）自发光
        for (var entry : DECOR_LIGHT.entrySet()) {
            int light = entry.getValue();
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(3.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops();
            if (light > 0) {
                props = props.lightLevel(state -> light);
            }
            DeferredBlock<Block> block = BLOCKS.registerBlock(entry.getKey(), Block::new, props);
            DECOR_BLOCKS.put(entry.getKey(), block);
            ModItems.ITEMS.registerSimpleBlockItem(entry.getKey(), block);
        }
        // 矮堆 / 架子：自定义碰撞盒
        for (var entry : DECOR_BOXES.entrySet()) {
            double[] b = entry.getValue();
            var shape = Block.box(b[0], b[1], b[2], b[3], b[4], b[5]);
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(2.0F, 4.0F).sound(SoundType.STONE).noOcclusion();
            DeferredBlock<ShapeBlock> block = BLOCKS.registerBlock(entry.getKey(),
                    p2 -> new ShapeBlock(p2, shape), props);
            DECOR_BLOCKS.put(entry.getKey(), block);
            ModItems.ITEMS.registerSimpleBlockItem(entry.getKey(), block);
        }
    }

    /*
     * 功能方块（M2-B 批 6）：封印块 / 钥匙孔 / 战旗柱 / 风箱。
     * 本批只做「外观 + 状态」，玩法（破坏解封印、boss 血条、给熔炉加速）留给 M2-C。
     * 单独一张表而不是塞进 DECOR_BLOCKS：装饰件是「像不像」的问题，功能件以后会挂方块实体与交互，
     * 分表以后加逻辑时不会牵动装饰方块的注册顺序。
     */
    public static final java.util.Map<String, DeferredBlock<? extends Block>> FUNCTION_BLOCKS =
            new java.util.LinkedHashMap<>();

    static {
        // 封印块：紫铜质地，很硬（破坏它就是解封印，不能一镐就碎）
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                    .strength(5.0F, 1200.0F).sound(SoundType.COPPER).requiresCorrectToolForDrops();
            DeferredBlock<SealBlock> block = BLOCKS.registerBlock("seal_block", SealBlock::new, props);
            FUNCTION_BLOCKS.put("seal_block", block);
            ModItems.ITEMS.registerSimpleBlockItem("seal_block", block);
        }
        // 钥匙孔：2px 薄面板，必须 noOcclusion，否则贴着它的方块面被剔除、面板四周发黑
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE)
                    .strength(3.0F, 6.0F).sound(SoundType.COPPER)
                    .noOcclusion().requiresCorrectToolForDrops();
            DeferredBlock<KeyholeBlock> block = BLOCKS.registerBlock("keyhole", KeyholeBlock::new, props);
            FUNCTION_BLOCKS.put("keyhole", block);
            ModItems.ITEMS.registerSimpleBlockItem("keyhole", block);
        }
        // 战旗柱：RotatedPillarBlock 直接给三轴状态，不用自己写
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED)
                    .strength(3.0F, 6.0F).sound(SoundType.WOOD).lightLevel(state -> 4);
            DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> block =
                    BLOCKS.registerBlock("arena_banner_core",
                            net.minecraft.world.level.block.RotatedPillarBlock::new, props);
            FUNCTION_BLOCKS.put("arena_banner_core", block);
            ModItems.ITEMS.registerSimpleBlockItem("arena_banner_core", block);
        }
        // 风箱：木件，不满格（铜嘴伸出 3px），同样要 noOcclusion
        {
            var props = BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F).sound(SoundType.WOOD).noOcclusion();
            DeferredBlock<BellowsBlock> block = BLOCKS.registerBlock("forge_bellows", BellowsBlock::new, props);
            FUNCTION_BLOCKS.put("forge_bellows", block);
            ModItems.ITEMS.registerSimpleBlockItem("forge_bellows", block);
        }
    }
}
