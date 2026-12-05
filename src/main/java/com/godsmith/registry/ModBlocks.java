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

    /** 强化台的方块物品，放进创造模式物品栏。 */
    /** 方块物品。没有这一行，强化台只能靠 /setblock 放，物品栏和合成表都拿不到它。 */

    public static final DeferredItem<BlockItem> ENHANCEMENT_TABLE_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("enhancement_table", ENHANCEMENT_TABLE);
}
