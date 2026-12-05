package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlockEntity;
import com.godsmith.block.ForgeAnvilBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 方块实体注册表。 */
public final class ModBlockEntities {
    private ModBlockEntities() {
    }

    /*
     * 【类说明】方块实体注册表。
     * 方块实体（BlockEntity）是「方块身上的数据容器」，强化台的 3 个槽位就存在这里。
     * Builder.of(构造器, 方块...) 把方块类型和实体类型绑定起来。
     */

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Godsmith.MODID);

    public static final Supplier<BlockEntityType<EnhancementTableBlockEntity>> ENHANCEMENT_TABLE =
            BLOCK_ENTITIES.register("enhancement_table", () -> BlockEntityType.Builder
                    .of(EnhancementTableBlockEntity::new, ModBlocks.ENHANCEMENT_TABLE.get())
                    .build(null));

    /** 材料熔炉核心的方块实体（一炉一料的熔炼逻辑）。 */
    public static final Supplier<BlockEntityType<com.godsmith.block.MaterialFurnaceCoreBlockEntity>> MATERIAL_FURNACE_CORE =
            BLOCK_ENTITIES.register("material_furnace_core", () -> BlockEntityType.Builder
                    .of(com.godsmith.block.MaterialFurnaceCoreBlockEntity::new, ModBlocks.MATERIAL_FURNACE_CORE.get())
                    .build(null));

    /** 装备锻造台（铁砧）的方块实体。 */
    public static final Supplier<BlockEntityType<ForgeAnvilBlockEntity>> FORGE_ANVIL =
            BLOCK_ENTITIES.register("forge_anvil", () -> BlockEntityType.Builder
                    .of(ForgeAnvilBlockEntity::new, ModBlocks.FORGE_ANVIL.get())
                    .build(null));
}
