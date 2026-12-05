package com.godsmith.block;

import com.godsmith.menu.EnhancementMenu;
import com.godsmith.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.Containers;
import org.jetbrains.annotations.Nullable;

/** 强化台方块：右键打开强化界面。 */
public class EnhancementTableBlock extends BaseEntityBlock {
    /*
     * 【类说明】强化台方块。
     * 继承 BaseEntityBlock 是因为它要带方块实体（存 3 个槽位）；方块本身只负责
     * 「右键开界面」和「被拆掉时把里面的东西吐出来」两件事。
     */

    public static final MapCodec<EnhancementTableBlock> CODEC = simpleCodec(EnhancementTableBlock::new);

    public EnhancementTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    /** 每个强化台方块位置对应一个方块实体实例，槽位数据就存在里面。 */

    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnhancementTableBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof EnhancementTableBlockEntity table) {
            MenuProvider provider = new SimpleMenuProvider(
                    (windowId, inventory, p) -> new EnhancementMenu(windowId, inventory, table,
                            ContainerLevelAccess.create(level, pos), false),
                    Component.translatable("container.godsmith.enhancement_table"));
            player.openMenu(provider);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 注册服务端 tick：强化读条和结算都跑在方块实体里，所以必须给方块实体一个 ticker。
     * 客户端不跑（界面只读同步过来的状态），省得两端各算一次。
     */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return createTickerHelper(type, ModBlockEntities.ENHANCEMENT_TABLE.get(),
                EnhancementTableBlockEntity::serverTick);
    }

    @Override
    /**
     * 方块被拆/被替换时调用。
     * 必须判断 block != newState.block：否则「同一方块换状态」（比如放水）也会掉落内容物，造成刷物品。
     */

    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (state.getBlock() != newState.getBlock()
                && level.getBlockEntity(pos) instanceof EnhancementTableBlockEntity table) {
            Containers.dropContents(level, pos, table);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
