package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.item.ForgingHammerItem;
import com.godsmith.item.HammerTier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * 模块：注册 —— 创造模式物品栏。
 * <p>
 * 按用户要求拆成三个独立页签：装备 / 材料 / 方块。
 * 为什么不用一个页签：材料类有 5 档强化石 + 6 档材料 + 模板，方块单独一类，
 * 混在一起找东西很痛苦；原版也是按「建筑方块 / 工具 / 材料」分页的。
 */
public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Godsmith.MODID);

    /** 装备：锻造锤（七档各一个，方便直接拿高级锤测试）。 */
    public static final Supplier<CreativeModeTab> EQUIPMENT = TABS.register("equipment",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.godsmith.equipment"))
                    .icon(() -> new ItemStack(ModItems.FORGING_HAMMER.get()))
                    .displayItems((params, output) -> {
                        for (HammerTier tier : HammerTier.values()) {
                            ItemStack hammer = new ItemStack(ModItems.FORGING_HAMMER.get());
                            ForgingHammerItem.setTier(hammer, tier);
                            output.accept(hammer);
                        }
                        output.accept(ModItems.PROTECTION_CHARM.get());
                        // 匠心套装：4 件护甲 + 1 件武器，方便直接穿上测共鸣
                        output.accept(ModItems.MASTERWORK_EVERFROST.get());
                        output.accept(ModItems.MASTERWORK_EMBERHEART.get());
                        output.accept(ModItems.MASTERWORK_EARTHROOT.get());
                        output.accept(ModItems.MASTERWORK_WINDSTRIDE.get());
                        output.accept(ModItems.MASTERWORK_MOUNTAIN.get());
                        // 32 个书灵：每种词条一本，右键把它打进副手装备
                        ModItems.AFFIX_CODEXES.values().forEach(codex -> output.accept(codex.get()));
                    })
                    .build());

    /** 材料：五档强化石 + 词条模板。 */
    public static final Supplier<CreativeModeTab> MATERIALS = TABS.register("materials",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.godsmith.materials"))
                    .icon(() -> new ItemStack(ModItems.STONE_EXQUISITE.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.STONE_INFERIOR.get());
                        output.accept(ModItems.STONE_COMMON.get());
                        output.accept(ModItems.STONE_SUPERIOR.get());
                        output.accept(ModItems.STONE_EXQUISITE.get());
                        output.accept(ModItems.STONE_ULTIMATE.get());
                        output.accept(ModItems.AFFIX_TEMPLATE.get());
                        output.accept(ModItems.WORD_SPIRIT.get());
                        output.accept(ModItems.SLAG.get());
            output.accept(ModItems.TRUE_FIRE_SHARD.get());
            output.accept(ModItems.TRUE_FIRE_LAVA_BUCKET.get());
            // 12 种可炼材料（炼制链产物，按档位从低到高）
            output.accept(ModItems.IRON_BILLET.get());
            output.accept(ModItems.COPPER_BILLET.get());
            output.accept(ModItems.TIN_INGOT.get());
            output.accept(ModItems.BRONZE_INGOT.get());
            output.accept(ModItems.STEEL_INGOT.get());
            output.accept(ModItems.REFINED_IRON_INGOT.get());
            output.accept(ModItems.OBSIDIAN_INGOT.get());
            output.accept(ModItems.MITHRIL_INGOT.get());
            output.accept(ModItems.NETHERITE_BILLET.get());
            output.accept(ModItems.STARMETAL_INGOT.get());
            output.accept(ModItems.ORICHALCUM_INGOT.get());
            output.accept(ModItems.PRIMORDIAL_METAL.get());
            // 天地造物（A1）：掌中星辰、地脉之核
            output.accept(ModItems.PALM_STAR.get());
            output.accept(ModItems.EARTH_VEIN.get());
            // 13 种扩展金属：锭与粗矿成对出现（锭在前、粗矿在后），对应「挖矿 → 烧炼」的链路
            ModItems.METAL_INGOTS.values().forEach(ingot -> output.accept(ingot.get()));
            ModItems.RAW_ORES.values().forEach(raw -> output.accept(raw.get()));
                    })
                    .build());

    /** 方块：强化台。 */
    public static final Supplier<CreativeModeTab> BLOCKS = TABS.register("blocks",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.godsmith.blocks"))
                    .icon(() -> new ItemStack(ModBlocks.ENHANCEMENT_TABLE_ITEM.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModBlocks.ENHANCEMENT_TABLE_ITEM.get());
                        output.accept(ModBlocks.FORGE_ANVIL_ITEM.get());
                        output.accept(ModBlocks.MATERIAL_FURNACE_CORE_ITEM.get());
            output.accept(ModBlocks.TRUEFIRE_MAGMA_BLOCK_ITEM.get());
            // 24 个矿石方块（M2-A）：顺序与 ModBlocks 的注册顺序一致，方便对照
            ModBlocks.ORE_ITEMS.values().forEach(ore -> output.accept(ore.get()));
        output.accept(ModBlocks.OBSIDIAN_BLOCK.get());
        output.accept(ModBlocks.OBSIDIAN_BRICKS.get());
        output.accept(ModBlocks.OBSIDIAN_TILES.get());
        output.accept(ModBlocks.OBSIDIAN_PILLAR.get());
        output.accept(ModBlocks.OBSIDIAN_CHISELED.get());
        output.accept(ModBlocks.OBSIDIAN_SLAB.get());
        output.accept(ModBlocks.OBSIDIAN_STAIRS.get());
        output.accept(ModBlocks.OBSIDIAN_WALL.get());
        // 砖面变体：砖块/瓦片各有台阶、楼梯、墙
        output.accept(ModBlocks.OBSIDIAN_BRICKS_SLAB.get());
        output.accept(ModBlocks.OBSIDIAN_BRICKS_STAIRS.get());
        output.accept(ModBlocks.OBSIDIAN_BRICKS_WALL.get());
        output.accept(ModBlocks.OBSIDIAN_TILES_SLAB.get());
        output.accept(ModBlocks.OBSIDIAN_TILES_STAIRS.get());
        output.accept(ModBlocks.OBSIDIAN_TILES_WALL.get());
        output.accept(ModBlocks.TRUEFIRE_BLOCK.get());
        output.accept(ModBlocks.TRUEFIRE_BRICKS.get());
        output.accept(ModBlocks.TRUEFIRE_TILES.get());
        output.accept(ModBlocks.TRUEFIRE_PILLAR.get());
        output.accept(ModBlocks.TRUEFIRE_CHISELED.get());
        output.accept(ModBlocks.TRUEFIRE_SLAB.get());
        output.accept(ModBlocks.TRUEFIRE_STAIRS.get());
        output.accept(ModBlocks.TRUEFIRE_WALL.get());
        output.accept(ModBlocks.TRUEFIRE_BRICKS_SLAB.get());
        output.accept(ModBlocks.TRUEFIRE_BRICKS_STAIRS.get());
        output.accept(ModBlocks.TRUEFIRE_BRICKS_WALL.get());
        output.accept(ModBlocks.TRUEFIRE_TILES_SLAB.get());
        output.accept(ModBlocks.TRUEFIRE_TILES_STAIRS.get());
        output.accept(ModBlocks.TRUEFIRE_TILES_WALL.get());
        output.accept(ModBlocks.RUSTED_IRON_BLOCK.get());
        output.accept(ModBlocks.RUSTED_IRON_BRICKS.get());
        output.accept(ModBlocks.RUSTED_IRON_TILES.get());
        output.accept(ModBlocks.RUSTED_IRON_CHISELED.get());
        output.accept(ModBlocks.RUSTED_IRON_PILLAR.get());
        output.accept(ModBlocks.RUSTED_IRON_SLAB.get());
        output.accept(ModBlocks.RUSTED_IRON_STAIRS.get());
        output.accept(ModBlocks.RUSTED_IRON_WALL.get());
        output.accept(ModBlocks.RUSTED_IRON_BRICKS_SLAB.get());
        output.accept(ModBlocks.RUSTED_IRON_BRICKS_STAIRS.get());
        output.accept(ModBlocks.RUSTED_IRON_BRICKS_WALL.get());
        output.accept(ModBlocks.RUSTED_IRON_TILES_SLAB.get());
        output.accept(ModBlocks.RUSTED_IRON_TILES_STAIRS.get());
        output.accept(ModBlocks.RUSTED_IRON_TILES_WALL.get());
        output.accept(ModBlocks.STAR_LANTERN.get());
        output.accept(ModBlocks.EMBER_BRAZIER.get());
        output.accept(ModBlocks.FROST_LAMP.get());
        output.accept(ModBlocks.SEA_LAMP.get());
        output.accept(ModBlocks.ARC_LAMP.get());
        output.accept(ModBlocks.VOID_LAMP.get());
        output.accept(ModBlocks.FORGE_ALTAR.get());
                    })
                    .build());
}
