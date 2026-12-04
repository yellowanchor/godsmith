package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** 方块实体注册表。 */
public final class ModBlockEntities {
    private ModBlockEntities() {
    }

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Godsmith.MODID);

    public static final Supplier<BlockEntityType<EnhancementTableBlockEntity>> ENHANCEMENT_TABLE =
            BLOCK_ENTITIES.register("enhancement_table", () -> BlockEntityType.Builder
                    .of(EnhancementTableBlockEntity::new, ModBlocks.ENHANCEMENT_TABLE.get())
                    .build(null));
}
