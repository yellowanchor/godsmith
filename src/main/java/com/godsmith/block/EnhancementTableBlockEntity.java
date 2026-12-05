package com.godsmith.block;

import com.godsmith.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 强化台的方块实体：只存两个槽位（装备、强化石）。
 * <p>
 * 输出槽由菜单动态算出，不落盘。
 */
public class EnhancementTableBlockEntity extends BlockEntity implements Container {
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL = 1;
    /** 0 = 装备，1 = 强化石，2 = 保护护符。 */
    public static final int SIZE = 3;

/** 三个槽的实际内容：0 装备、1 强化石、2 保护护符。 */
    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

/** 方块实体构造：由原版在放置方块时调用。 */
    public EnhancementTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENHANCEMENT_TABLE.get(), pos, state);
    }

    // ------------------------------------------------------------------ 存盘

    @Override
/** 存盘：把三个槽写进方块实体的 NBT。 */
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, this.items, registries);
    }

    @Override
/** 读盘：从 NBT 还原三个槽。 */
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.clear();
        ContainerHelper.loadAllItems(tag, this.items, registries);
    }

    // ------------------------------------------------------------------ 容器

    @Override
/** 容器固定 3 格（装备、强化石、护符）。 */
    public int getContainerSize() {
        return SIZE;
    }

    @Override
/** 三格都空才算空容器。 */
    public boolean isEmpty() {
        return this.items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
/** 读槽位内容；越界返回空，避免异常。 */
    public ItemStack getItem(int slot) {
        return this.items.get(slot);
    }

    @Override
/** 取走物品：先复制再扣数量，返回被取走的那一份。 */
    public ItemStack removeItem(int slot, int amount) {
        ItemStack result = ContainerHelper.removeItem(this.items, slot, amount);
        if (!result.isEmpty()) {
            this.setChanged();
        }
        return result;
    }

    @Override
/** 取走但不标脏（读盘阶段用）。 */
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(this.items, slot);
    }

    @Override
/** 写入槽位并标脏（客户端就知道要重画）。 */
    public void setItem(int slot, ItemStack stack) {
        this.items.set(slot, stack);
        this.setChanged();
    }

    @Override
/** 玩家离方块超过 8 格（平方 64）就关界面。 */
    public boolean stillValid(Player player) {
        if (this.level == null || this.level.getBlockEntity(this.worldPosition) != this) {
            return false;
        }
        return player.distanceToSqr(this.worldPosition.getX() + 0.5D, this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
/** 清空三格（方块被拆除时由原版调用）。 */
    public void clearContent() {
        this.items.clear();
    }
}
