package com.godsmith.menu;

import com.godsmith.block.MaterialFurnaceCoreBlockEntity;
import com.godsmith.registry.ModBlocks;
import com.godsmith.registry.ModMenus;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;

/**
 * 模块：菜单 —— 材料熔炉界面（原料槽 + 产物槽 + 进度条）。
 * <p>
 * 槽位坐标写死成和贴图里挖好的凹槽对齐：原料 (56,35)、产物 (116,35)，
 * 玩家背包 3×9 从 (8,84) 起、快捷栏 (8,142)。改坐标必须同时改贴图，否则物品会浮在框外。
 */
public class MaterialFurnaceMenu extends AbstractContainerMenu {
    private static final int SLOT_INPUT = 0;
    private static final int SLOT_CATALYST = 1;
    private static final int SLOT_OUTPUT = 2;
    private static final int PLAYER_INV_START = 3;
    private static final int PLAYER_INV_END = 3 + 36;

    private final Container container;
    /** 数据槽数量必须与服务端 ContainerData.getCount() 一致：进度 / 总量 / 炉级 / 燃料源。 */
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** 服务端构造：直接拿方块实体当容器。 */
    public MaterialFurnaceMenu(int containerId, Inventory playerInventory, MaterialFurnaceCoreBlockEntity furnace) {
        this(containerId, playerInventory, furnace, furnace.getData(),
                ContainerLevelAccess.create(furnace.getLevel(), furnace.getBlockPos()));
    }

    /** 客户端构造：只拿到坐标，槽位内容由服务端同步下来（和原版熔炉一样）。 */
    public MaterialFurnaceMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, new SimpleContainer(MaterialFurnaceCoreBlockEntity.SLOT_COUNT),
                new SimpleContainerData(5), ContainerLevelAccess.NULL);
    }

    private MaterialFurnaceMenu(int containerId, Inventory playerInventory, Container container,
                                ContainerData data, ContainerLevelAccess access) {
        super(ModMenus.MATERIAL_FURNACE.get(), containerId);
        this.container = container;
        this.data = data;
        this.access = access;

        // 原料槽：只能放本炉能烧的东西（canPlaceItem 在方块实体里判断）
        this.addSlot(new Slot(container, SLOT_INPUT, 56, 35) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return container.canPlaceItem(SLOT_INPUT, stack);
            }
        });
        // 催化剂槽：原料槽下方。放错东西不报错，只是炉子不推进（配方说了才算数）
        this.addSlot(new Slot(container, SLOT_CATALYST, 56, 57) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return container.canPlaceItem(SLOT_CATALYST, stack);
            }
        });
        // 产物槽：只出不进；取走时把炉内攒的经验结算给玩家（和原版熔炉一致）
        this.addSlot(new Slot(container, SLOT_OUTPUT, 116, 35) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                // 服务端才有真正的方块实体；客户端这里是 SimpleContainer，不进这个分支
                if (container instanceof MaterialFurnaceCoreBlockEntity furnace) {
                    int experience = furnace.takeExperience();
                    if (experience > 0) {
                        player.giveExperiencePoints(experience);
                    }
                }
                super.onTake(player, stack);
            }
        });

        // 玩家背包 3×9 + 快捷栏
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, 9 + row * 9 + col, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }

        this.addDataSlots(data);
    }

    public int getProgress() {
        return this.data.get(MaterialFurnaceCoreBlockEntity.DATA_PROGRESS);
    }

    public int getTotalTicks() {
        return Math.max(1, this.data.get(MaterialFurnaceCoreBlockEntity.DATA_TOTAL));
    }

    /** 燃料源是否就位（岩浆 / 真火熔岩），界面用它决定箭头画不画岩浆。 */
    public boolean getFueled() {
        return this.data.get(MaterialFurnaceCoreBlockEntity.DATA_FUELED) != 0;
    }

    public int getTier() {
        return this.data.get(MaterialFurnaceCoreBlockEntity.DATA_TIER);
    }

    /** 当前模式：0 = 熔炼，1 = 回炉。 */
    public int getMode() {
        return this.data.get(MaterialFurnaceCoreBlockEntity.DATA_MODE);
    }

    /**
     * GUI 上的「熔炼 ⇄ 回炉」按钮。
     * <p>
     * 走原版现成的按钮点击通道：客户端 {@code gameMode.handleInventoryButtonClick(containerId, id)}，
     * 服务端在 {@link #clickMenuButton} 里处理 —— 不用自己发自定义包。
     */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == 0 && this.container instanceof MaterialFurnaceCoreBlockEntity furnace) {
            furnace.toggleMode();
            this.broadcastChanges();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return copy;
        }
        ItemStack stack = slot.getItem();
        copy = stack.copy();

        if (index == SLOT_OUTPUT) {
            // 产物 → 背包
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickCraft(stack, copy);
        } else if (index == SLOT_INPUT || index == SLOT_CATALYST) {
            // 原料/催化剂 → 背包
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 背包里 Shift 点：能烧的进原料槽，其余在背包内互换
            if (this.container.canPlaceItem(SLOT_INPUT, stack)) {
                if (!this.moveItemStackTo(stack, SLOT_INPUT, SLOT_INPUT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index < PLAYER_INV_START + 27) {
                if (!this.moveItemStackTo(stack, PLAYER_INV_START + 27, PLAYER_INV_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_START + 27, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, ModBlocks.MATERIAL_FURNACE_CORE.get());
    }
}
