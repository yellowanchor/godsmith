package com.godsmith.menu;

import com.godsmith.affix.AffixManager;
import com.godsmith.registry.ModItems;
import com.godsmith.registry.ModMenus;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 强化台界面。
 * <p>
 * 布局：护符(17,30) 装备(44,30) 强化石(71,30) → 箭头读条(95,32) → 成品(134,30)，成品下方是「开始强化」按钮。
 * <p>
 * 规则：
 * <ul>
 *   <li>点「开始强化」才开跑，两格都放好后读条 5 秒（100 tick）；</li>
 *   <li>成功率随等级递减，失败不涨级；从 +9 开始失败还可能把装备打碎；</li>
 *   <li>护符槽里放保护护符，碎裂时先消耗护符保装备；护符槽空着也能强化；</li>
 *   <li>成品是「服务端掷完骰子」之后写进结果槽的真实物品，客户端只收同步。</li>
 * </ul>
 */
public class EnhancementMenu extends AbstractContainerMenu {
/** 槽位序号：0 = 装备，1 = 强化石，2 = 保护护符，3 = 成品（只读结果槽）。 */
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL = 1;
    public static final int SLOT_CHARM = 2;
    public static final int SLOT_RESULT = 3;

    /** 界面按钮编号：开始强化。 */
    public static final int BUTTON_START = 0;

    /** 强化读条时长：100 tick = 5 秒。 */
    public static final int REFINE_TICKS = 100;

    /** 各等级成功率，下标是当前等级。 */
    private static final float[] REFINE_CHANCE = {
            1.0F, 0.9F, 0.8F, 0.65F, 0.5F,
            0.45F, 0.4F, 0.35F, 0.3F, 0.25F,
            0.22F, 0.2F, 0.18F, 0.16F, 0.14F,
            0.12F, 0.1F, 0.09F, 0.08F, 0.07F};

    /** 从 +9 开始，强化失败有概率直接把装备打碎。 */
    public static final int BREAK_FROM_LEVEL = 9;

    /** 各等级「失败后碎裂」概率，下标是当前等级。 */
    private static final float[] BREAK_CHANCE = {
            0.0F, 0.0F, 0.0F, 0.0F, 0.0F,
            0.0F, 0.0F, 0.0F, 0.0F, 0.10F,
            0.12F, 0.15F, 0.18F, 0.22F, 0.26F,
            0.30F, 0.35F, 0.40F, 0.50F, 0.60F};

/** 玩家背包在 slots 列表里的范围 [4, 40)，shift 点击搬运用。 */
    private static final int PLAYER_INV_START = 4;
    private static final int PLAYER_INV_END = 40;

/** 打开界面的玩家：掷骰、发提示都要用。 */
    private final Player player;
/** 方块实体容器（3 格）或测试命令用的临时容器。 */
    private final Container container;
    /** 结果槽背后的容器：只在服务端掷骰完成后写入。 */
    private final SimpleContainer resultSlots = new SimpleContainer(1);
/** 方块位置访问器；临时容器用 ContainerLevelAccess.NULL。 */
    private final ContainerLevelAccess access;
    /** 临时容器（锻造锤/测试命令打开的）关闭时要掉落物品，方块实体容器则不用。 */
    private final boolean dropOnClose;

/** 当前读条进度（tick），由 tick() 推进。 */
    private int progress;
/** 是否正在读条：点「开始强化」后为 true，结算或条件失效后回 false。 */
    private boolean refining;

    /** 数据槽：0 = 进度，1 = 总时长，2 = 是否强化中。 */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> EnhancementMenu.this.progress;
                case 1 -> REFINE_TICKS;
                default -> EnhancementMenu.this.refining ? 1 : 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> EnhancementMenu.this.progress = value;
                case 2 -> EnhancementMenu.this.refining = value != 0;
                default -> {
                }
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    /** 客户端构造：内容由服务端同步。 */
/** 客户端构造：只建槽位与数据槽，真实内容由服务端同步过来。 */
    public EnhancementMenu(int windowId, Inventory playerInventory) {
        this(windowId, playerInventory, new SimpleContainer(3), ContainerLevelAccess.NULL, true);
    }

    public EnhancementMenu(int windowId, Inventory playerInventory, Container container,
                           ContainerLevelAccess access, boolean dropOnClose) {
        super(ModMenus.ENHANCEMENT_TABLE.get(), windowId);
        this.player = playerInventory.player;
        this.container = container;
        this.access = access;
        this.dropOnClose = dropOnClose;

        this.addSlot(new Slot(container, SLOT_EQUIPMENT, 44, 30));
        this.addSlot(new Slot(container, SLOT_MATERIAL, 71, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.REINFORCEMENT_STONE.get());
            }
        });
        this.addSlot(new Slot(container, SLOT_CHARM, 17, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.PROTECTION_CHARM.get());
            }
        });
        this.addSlot(new Slot(this.resultSlots, 0, 134, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return EnhancementMenu.this.isReady();
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                EnhancementMenu.this.finishTake();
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

        this.addDataSlots(this.data);
    }

    @Override
/** 服务端每 tick 由 ServerPlayer 调：推进读条、结算、再同步槽位。 */
    public void broadcastChanges() {
        if (!this.player.level().isClientSide) {
            this.tick();
        }
        super.broadcastChanges();
    }

    /** 服务端每 tick：条件不满足就归零；强化中才推进读条，走满就结算。 */
    private void tick() {
        if (!this.canUpgrade()) {
            if (this.refining || this.progress != 0) {
                this.refining = false;
                this.progress = 0;
                this.clearResult();
            }
            return;
        }
        if (!this.refining) {
            return;
        }
        if (this.progress < REFINE_TICKS) {
            this.progress++;
        }
        if (this.progress >= REFINE_TICKS) {
            this.refining = false;
            this.evaluate();
        }
    }

    /** 是否正在读条（给界面画按钮文字用）。 */
    public boolean isRefining() {
        return this.refining;
    }

    /** 结果槽里是否已经有成品。 */
    public boolean isReady() {
        return !this.resultSlots.getItem(0).isEmpty();
    }

/** 给界面画读条用：当前进度 tick 数。 */
    public int getProgress() {
        return this.progress;
    }

/** 给界面画读条用：总时长 tick 数。 */
    public int getProgressMax() {
        return REFINE_TICKS;
    }

    /** 点「开始强化」之前要满足：装备在、强化石在、没到上限、没在强化、结果槽是空的。 */
    public boolean canStart() {
        return !this.refining && this.canUpgrade() && !this.isReady();
    }

    /** 装备还在、强化石够、且没到上限时才能开始强化。 */
    public boolean canUpgrade() {
        ItemStack equipment = this.container.getItem(SLOT_EQUIPMENT);
        ItemStack material = this.container.getItem(SLOT_MATERIAL);
        return !equipment.isEmpty()
                && material.is(ModItems.REINFORCEMENT_STONE.get())
                && AffixManager.getRefinement(equipment) < AffixManager.MAX_REFINEMENT;
    }

    public static float refineChance(int currentLevel) {
        int index = Math.max(0, Math.min(REFINE_CHANCE.length - 1, currentLevel));
        return REFINE_CHANCE[index];
    }

    /** 当前等级失败后碎裂的概率（未到 9 级恒为 0）。 */
    public static float breakChance(int currentLevel) {
        if (currentLevel < BREAK_FROM_LEVEL) {
            return 0.0F;
        }
        int index = Math.min(BREAK_CHANCE.length - 1, currentLevel);
        return BREAK_CHANCE[index];
    }

    /** 界面上的按钮被点：只有「开始强化」一个按钮，所有判定都在服务端再做一遍。 */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_START && !player.level().isClientSide && this.canStart()) {
            this.refining = true;
            this.progress = 0;
            this.clearResult();
            this.broadcastChanges();
            return true;
        }
        return false;
    }

    /** 服务端：读条走完掷一次骰，成功 +1、失败不变、9 级后还可能碎裂。 */
    private void evaluate() {
        ItemStack equipment = this.container.getItem(SLOT_EQUIPMENT);
        if (equipment.isEmpty()) {
            return;
        }
        ItemStack result = equipment.copyWithCount(1);
        int level = AffixManager.getRefinement(equipment);

        if (this.player.getRandom().nextFloat() < refineChance(level)) {
            AffixManager.setRefinement(result, level + 1);
            Level world = this.player.level();
            AffixManager.refreshAttributes(result, world.registryAccess());
            this.player.displayClientMessage(
                    Component.translatable("message.godsmith.refine_success", level + 1), true);
        } else {
            this.player.displayClientMessage(
                    Component.translatable("message.godsmith.refine_failed",
                            Math.round(refineChance(level) * 100.0F)), true);
            if (this.player.getRandom().nextFloat() < breakChance(level)) {
                if (this.container.getItem(SLOT_CHARM).is(ModItems.PROTECTION_CHARM.get())) {
                    this.container.removeItem(SLOT_CHARM, 1);
                    this.container.setChanged();
                    this.player.displayClientMessage(
                            Component.translatable("message.godsmith.charm_used"), true);
                } else {
                    this.container.removeItem(SLOT_EQUIPMENT, 1);
                    this.container.setChanged();
                    this.progress = 0;
                    this.player.displayClientMessage(
                            Component.translatable("message.godsmith.refine_broken"), true);
                    this.clearResult();
                    return;
                }
            }
        }
        this.resultSlots.setItem(0, result);
        this.resultSlots.setChanged();
    }

    private void clearResult() {
        if (!this.resultSlots.getItem(0).isEmpty()) {
            this.resultSlots.setItem(0, ItemStack.EMPTY);
        }
    }

    /** 取走成品后的收尾：扣装备与强化石、清结果槽、读条归零。 */
    private void finishTake() {
        this.container.removeItem(SLOT_EQUIPMENT, 1);
        this.container.removeItem(SLOT_MATERIAL, 1);
        this.container.setChanged();
        this.clearResult();
        this.progress = 0;
        this.refining = false;
        if (!this.player.level().isClientSide) {
            this.broadcastChanges();
        }
    }

    /** 关界面时把东西还给玩家，绝不吞物品。 */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player.level().isClientSide) {
            return;
        }
        dropStack(this.resultSlots.removeItemNoUpdate(0));
        if (this.dropOnClose) {
            for (int i = 0; i < this.container.getContainerSize(); i++) {
                dropStack(this.container.removeItemNoUpdate(i));
            }
            this.container.setChanged();
        }
    }

    private void dropStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!this.player.getInventory().add(stack)) {
            this.player.drop(stack, false);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        if (index == SLOT_RESULT) {
            ItemStack result = slot.getItem().copy();
            if (!this.moveItemStackTo(slot.getItem(), PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
            if (!this.resultSlots.getItem(0).isEmpty()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, result);
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        if (index < SLOT_RESULT) {
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, SLOT_EQUIPMENT, SLOT_CHARM + 1, false)) {
            int from = index >= 31 ? 4 : 31;
            int to = index >= 31 ? 31 : PLAYER_INV_END;
            if (!this.moveItemStackTo(stack, from, to, index < 31)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, com.godsmith.registry.ModBlocks.ENHANCEMENT_TABLE.get());
    }
}
