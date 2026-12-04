package com.godsmith.menu;

import com.godsmith.affix.AffixManager;
import com.godsmith.registry.ModItems;
import com.godsmith.registry.ModMenus;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 强化台界面：左边放装备、中间放强化石、右边是强化后的成品。
 * <p>
 * 成品槽只是个「预览 + 按钮」：点它就会消耗 1 个强化石，并把左边的装备替换成强化 +1 的版本。
 */
public class EnhancementMenu extends AbstractContainerMenu {
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL = 1;
    public static final int SLOT_RESULT = 2;

    private static final int PLAYER_INV_START = 3;
    private static final int PLAYER_INV_END = 39;

    private final Player player;
    private final net.minecraft.world.Container container;
    private final SimpleContainer resultContainer = new SimpleContainer(1);
    private final ContainerLevelAccess access;

    /** 客户端构造：容器内容由服务端同步，这边给个空壳就行。 */
    public EnhancementMenu(int windowId, Inventory playerInventory) {
        this(windowId, playerInventory, new SimpleContainer(2), ContainerLevelAccess.NULL);
    }

    public EnhancementMenu(int windowId, Inventory playerInventory, net.minecraft.world.Container container,
                           ContainerLevelAccess access) {
        super(ModMenus.ENHANCEMENT_TABLE.get(), windowId);
        this.player = playerInventory.player;
        this.container = container;
        this.access = access;

        this.addSlot(new Slot(container, SLOT_EQUIPMENT, 44, 30));
        this.addSlot(new Slot(container, SLOT_MATERIAL, 71, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.REINFORCEMENT_STONE.get());
            }
        });
        this.addSlot(new Slot(this.resultContainer, 0, 134, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return EnhancementMenu.this.canUpgrade();
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                EnhancementMenu.this.container.removeItem(SLOT_EQUIPMENT, 1);
                EnhancementMenu.this.container.removeItem(SLOT_MATERIAL, 1);
                EnhancementMenu.this.container.setChanged();
                EnhancementMenu.this.updateResult();
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }

        this.updateResult();
    }

    /** 装备还在、强化石够、且没到上限时才能取出成品。 */
    public boolean canUpgrade() {
        ItemStack equipment = this.container.getItem(SLOT_EQUIPMENT);
        ItemStack material = this.container.getItem(SLOT_MATERIAL);
        return !equipment.isEmpty()
                && material.is(ModItems.REINFORCEMENT_STONE.get())
                && AffixManager.getRefinement(equipment) < AffixManager.MAX_REFINEMENT;
    }

    /** 重新计算右侧预览。 */
    private void updateResult() {
        if (!this.canUpgrade()) {
            this.resultContainer.setItem(0, ItemStack.EMPTY);
            return;
        }
        ItemStack preview = this.container.getItem(SLOT_EQUIPMENT).copyWithCount(1);
        AffixManager.setRefinement(preview, AffixManager.getRefinement(preview) + 1);
        Level level = this.player.level();
        if (level != null) {
            AffixManager.refreshAttributes(preview, level.registryAccess());
        }
        this.resultContainer.setItem(0, preview);
    }

    @Override
    public void slotsChanged(net.minecraft.world.Container container) {
        super.slotsChanged(container);
        this.updateResult();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == SLOT_RESULT) {
                if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, result);
            } else if (index == SLOT_EQUIPMENT || index == SLOT_MATERIAL) {
                if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (stack.is(ModItems.REINFORCEMENT_STONE.get())) {
                if (!this.moveItemStackTo(stack, SLOT_MATERIAL, SLOT_MATERIAL + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, SLOT_EQUIPMENT, SLOT_EQUIPMENT + 1, false)) {
                return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player) && this.access.evaluate(
                (level, pos) -> player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D,
                true);
    }
}
