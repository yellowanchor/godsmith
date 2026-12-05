package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlock;
import net.minecraft.world.item.BlockItem;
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
}
