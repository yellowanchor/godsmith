package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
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
    public static final DeferredBlock<Block> OBSIDIAN_BLOCK = stoneBlock("obsidian_block");
    public static final DeferredBlock<Block> OBSIDIAN_BRICKS = stoneBlock("obsidian_bricks");
    public static final DeferredBlock<Block> OBSIDIAN_TILES = stoneBlock("obsidian_tiles");
    public static final DeferredBlock<Block> OBSIDIAN_CHISELED = stoneBlock("obsidian_chiseled");
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> OBSIDIAN_PILLAR =
            BLOCKS.registerBlock("obsidian_pillar",
                    net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .requiresCorrectToolForDrops()
                            .strength(50.0F, 1200.0F)
                            .sound(SoundType.DEEPSLATE));
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> OBSIDIAN_SLAB =
            stoneSlab("obsidian_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> OBSIDIAN_STAIRS =
            stoneStairs("obsidian_stairs", OBSIDIAN_BLOCK);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> OBSIDIAN_WALL =
            stoneWall("obsidian_wall");
    // 砖面变体：砖块与瓦片也能做台阶/楼梯/墙（用户要求「每种砖的各种变体」）
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> OBSIDIAN_BRICKS_SLAB =
            stoneSlab("obsidian_bricks_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> OBSIDIAN_BRICKS_STAIRS =
            stoneStairs("obsidian_bricks_stairs", OBSIDIAN_BRICKS);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> OBSIDIAN_BRICKS_WALL =
            stoneWall("obsidian_bricks_wall");
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> OBSIDIAN_TILES_SLAB =
            stoneSlab("obsidian_tiles_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> OBSIDIAN_TILES_STAIRS =
            stoneStairs("obsidian_tiles_stairs", OBSIDIAN_TILES);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> OBSIDIAN_TILES_WALL =
            stoneWall("obsidian_tiles_wall");
    // ---- M2-B 批 1：truefire 家族（8 形状） ----
    public static final DeferredBlock<Block> TRUEFIRE_BLOCK = stoneBlock("truefire_block");
    public static final DeferredBlock<Block> TRUEFIRE_BRICKS = stoneBlock("truefire_bricks");
    public static final DeferredBlock<Block> TRUEFIRE_TILES = stoneBlock("truefire_tiles");
    public static final DeferredBlock<Block> TRUEFIRE_CHISELED = stoneBlock("truefire_chiseled");
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> TRUEFIRE_PILLAR =
            BLOCKS.registerBlock("truefire_pillar",
                    net.minecraft.world.level.block.RotatedPillarBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .requiresCorrectToolForDrops()
                            .strength(4.5F, 12.0F)
                            .sound(SoundType.DEEPSLATE));
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> TRUEFIRE_SLAB =
            stoneSlab("truefire_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> TRUEFIRE_STAIRS =
            stoneStairs("truefire_stairs", TRUEFIRE_BLOCK);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> TRUEFIRE_WALL =
            stoneWall("truefire_wall");
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> TRUEFIRE_BRICKS_SLAB =
            stoneSlab("truefire_bricks_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> TRUEFIRE_BRICKS_STAIRS =
            stoneStairs("truefire_bricks_stairs", TRUEFIRE_BRICKS);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> TRUEFIRE_BRICKS_WALL =
            stoneWall("truefire_bricks_wall");
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> TRUEFIRE_TILES_SLAB =
            stoneSlab("truefire_tiles_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> TRUEFIRE_TILES_STAIRS =
            stoneStairs("truefire_tiles_stairs", TRUEFIRE_TILES);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> TRUEFIRE_TILES_WALL =
            stoneWall("truefire_tiles_wall");

    /**
     * M2-B 方块家族里的「整块」形状（block / bricks / tiles / chiseled）。
     * <p>
     * 四个形状的方块行为完全一样，只有贴图不同，所以共用这一个工厂方法；
     * 玄石家族用 {@code strength(50, 1200)}（和黑曜石齐平），真火石家族是普通石头的硬度。
     */
    private static DeferredBlock<Block> stoneBlock(String id) {
        return BLOCKS.registerBlock(id, Block::new, stoneProps(id));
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
            String id, DeferredBlock<Block> base) {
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
        boolean obsidian = id.startsWith("obsidian");
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.DEEPSLATE)
                .requiresCorrectToolForDrops()
                .strength(obsidian ? 50.0F : 4.5F, obsidian ? 1200.0F : 12.0F)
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

    // ---- 批 2：锈铁家族（与玄石/真火石同构，14 个方块） ----
    public static final DeferredBlock<Block> RUSTED_IRON_BLOCK = stoneBlock("rusted_iron_block");
    public static final DeferredBlock<Block> RUSTED_IRON_BRICKS = stoneBlock("rusted_iron_bricks");
    public static final DeferredBlock<Block> RUSTED_IRON_TILES = stoneBlock("rusted_iron_tiles");
    public static final DeferredBlock<Block> RUSTED_IRON_CHISELED = stoneBlock("rusted_iron_chiseled");
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> RUSTED_IRON_PILLAR =
            BLOCKS.registerBlock("rusted_iron_pillar",
                    net.minecraft.world.level.block.RotatedPillarBlock::new, stoneProps("rusted_iron_pillar"));
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> RUSTED_IRON_SLAB =
            stoneSlab("rusted_iron_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> RUSTED_IRON_STAIRS =
            stoneStairs("rusted_iron_stairs", RUSTED_IRON_BLOCK);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> RUSTED_IRON_WALL =
            stoneWall("rusted_iron_wall");
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> RUSTED_IRON_BRICKS_SLAB =
            stoneSlab("rusted_iron_bricks_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> RUSTED_IRON_BRICKS_STAIRS =
            stoneStairs("rusted_iron_bricks_stairs", RUSTED_IRON_BRICKS);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> RUSTED_IRON_BRICKS_WALL =
            stoneWall("rusted_iron_bricks_wall");
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> RUSTED_IRON_TILES_SLAB =
            stoneSlab("rusted_iron_tiles_slab");
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> RUSTED_IRON_TILES_STAIRS =
            stoneStairs("rusted_iron_tiles_stairs", RUSTED_IRON_TILES);
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> RUSTED_IRON_TILES_WALL =
            stoneWall("rusted_iron_tiles_wall");

    // ---- 批 2：六盏灯（光等级 5/7/10/15） ----
    public static final DeferredBlock<Block> STAR_LANTERN = lampBlock("star_lantern", 10);
    /**
     * 火盆不是满格方块：四条腿 + 桶身 + 翻边，碰撞盒按形状算。
     * 见 {@link com.godsmith.block.EmberBrazierBlock} 与 {@code models/block/ember_brazier.json}。
     */
    public static final DeferredBlock<Block> EMBER_BRAZIER = BLOCKS.registerBlock("ember_brazier",
            com.godsmith.block.EmberBrazierBlock::new, lampProps(15).noOcclusion());
    public static final DeferredBlock<Block> FROST_LAMP = lampBlock("frost_lamp", 7);
    public static final DeferredBlock<Block> SEA_LAMP = lampBlock("sea_lamp", 10);
    public static final DeferredBlock<Block> ARC_LAMP = lampBlock("arc_lamp", 15);
    public static final DeferredBlock<Block> VOID_LAMP = lampBlock("void_lamp", 5);

    // ---- 批 2：神匠祭坛（一 id + boss 0..6 七态） ----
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
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_block", OBSIDIAN_BLOCK);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_bricks", OBSIDIAN_BRICKS);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_tiles", OBSIDIAN_TILES);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_pillar", OBSIDIAN_PILLAR);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_chiseled", OBSIDIAN_CHISELED);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_slab", OBSIDIAN_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_stairs", OBSIDIAN_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_wall", OBSIDIAN_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_block", TRUEFIRE_BLOCK);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_bricks", TRUEFIRE_BRICKS);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_tiles", TRUEFIRE_TILES);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_pillar", TRUEFIRE_PILLAR);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_chiseled", TRUEFIRE_CHISELED);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_slab", TRUEFIRE_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_stairs", TRUEFIRE_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_wall", TRUEFIRE_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_bricks_slab", OBSIDIAN_BRICKS_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_bricks_stairs", OBSIDIAN_BRICKS_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_bricks_wall", OBSIDIAN_BRICKS_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_tiles_slab", OBSIDIAN_TILES_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_tiles_stairs", OBSIDIAN_TILES_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("obsidian_tiles_wall", OBSIDIAN_TILES_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_bricks_slab", TRUEFIRE_BRICKS_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_bricks_stairs", TRUEFIRE_BRICKS_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_bricks_wall", TRUEFIRE_BRICKS_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_tiles_slab", TRUEFIRE_TILES_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_tiles_stairs", TRUEFIRE_TILES_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("truefire_tiles_wall", TRUEFIRE_TILES_WALL);
            // 批 2：锈铁家族 14 个
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_block", RUSTED_IRON_BLOCK);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_bricks", RUSTED_IRON_BRICKS);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_tiles", RUSTED_IRON_TILES);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_pillar", RUSTED_IRON_PILLAR);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_chiseled", RUSTED_IRON_CHISELED);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_slab", RUSTED_IRON_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_stairs", RUSTED_IRON_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_wall", RUSTED_IRON_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_bricks_slab", RUSTED_IRON_BRICKS_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_bricks_stairs", RUSTED_IRON_BRICKS_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_bricks_wall", RUSTED_IRON_BRICKS_WALL);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_tiles_slab", RUSTED_IRON_TILES_SLAB);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_tiles_stairs", RUSTED_IRON_TILES_STAIRS);
            ModItems.ITEMS.registerSimpleBlockItem("rusted_iron_tiles_wall", RUSTED_IRON_TILES_WALL);
            // 批 2：六盏灯 + 祭坛
            ModItems.ITEMS.registerSimpleBlockItem("star_lantern", STAR_LANTERN);
            ModItems.ITEMS.registerSimpleBlockItem("ember_brazier", EMBER_BRAZIER);
            ModItems.ITEMS.registerSimpleBlockItem("frost_lamp", FROST_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("sea_lamp", SEA_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("arc_lamp", ARC_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("void_lamp", VOID_LAMP);
            ModItems.ITEMS.registerSimpleBlockItem("forge_altar", FORGE_ALTAR);
    }
}
