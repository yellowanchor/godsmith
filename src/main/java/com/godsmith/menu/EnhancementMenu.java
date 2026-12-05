package com.godsmith.menu;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import com.godsmith.block.EnhancementTableBlockEntity;
import com.godsmith.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 强化台菜单：只负责「视图 + 按钮 + 把方块实体的状态同步给客户端」。
 * <p>
 * 强化本身的状态（进度、是否在读条、结果、结果状态码）全部存在
 * {@link EnhancementTableBlockEntity} 里，所以关掉界面再打开，读条还在跑、成品还在。
 * 菜单不再持有任何"会被丢弃的业务状态"。
 */
public class EnhancementMenu extends AbstractContainerMenu {
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL = 1;
    public static final int SLOT_CHARM = 2;
    public static final int SLOT_RESULT = 3;

    /** 「开始强化」按钮的 id。 */
    public static final int BUTTON_START = 0;

    /** 强化一次要读条多少 tick（100 tick = 5 秒）。 */
    public static final int REFINE_TICKS = 100;

    /** 各等级的成功率：+0→+1 必成，越往上越低。 */
    private static final float[] REFINE_CHANCE = {
            1.0F, 0.9F, 0.8F, 0.65F, 0.5F, 0.45F, 0.4F, 0.35F, 0.3F, 0.25F,
            0.22F, 0.2F, 0.18F, 0.16F, 0.14F, 0.12F, 0.1F, 0.09F, 0.08F, 0.07F
    };

    /** 从这一级开始，强化失败会有碎裂风险。 */
    public static final int BREAK_FROM_LEVEL = 9;

    /** 各等级的碎裂概率（失败之后再判定一次）。 */
    private static final float[] BREAK_CHANCE = {
            0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.10F,
            0.12F, 0.15F, 0.18F, 0.22F, 0.26F, 0.30F, 0.35F, 0.40F, 0.50F, 0.60F
    };

    /** 玩家背包在 slots 里的范围：4 个机器槽之后。 */
    public static final int PLAYER_INV_START = 4;
    public static final int PLAYER_INV_END = 40;

    private final Container container;
    private final ContainerLevelAccess access;
    private final boolean dropOnClose;
    private final Player player;

    /** 同步给客户端的数据槽：进度 / 总时长 / 状态 / 状态数值 / 是否在读条。 */
    private final ContainerData data;

    /**
     * 客户端专用的简化构造器：由 {@code ModMenus} 的菜单工厂调用。
     * <p>
     * 客户端不持有方块实体，槽位内容由原版同步包填进来，所以这里只给一个同尺寸的空容器占位。
     */
    public EnhancementMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(EnhancementTableBlockEntity.SIZE),
                ContainerLevelAccess.NULL, false);
    }

    /**
     * @param container   正常游戏里是强化台的方块实体；{@code /godsmith menu} 测试时是临时容器
     * @param dropOnClose 关界面时是否把容器里的东西都还给玩家（临时容器必须 true，否则会丢）
     */
    public EnhancementMenu(int containerId, Inventory inventory, Container container,
                           ContainerLevelAccess access, boolean dropOnClose) {
        // 必须带上自己的 MenuType：服务端要靠它告诉客户端「该开哪个界面」，
        // 传 null 会在客户端抛 UnsupportedOperationException: Unable to construct this menu by type
        super(com.godsmith.registry.ModMenus.ENHANCEMENT_TABLE.get(), containerId);
        this.container = container;
        this.access = access;
        this.dropOnClose = dropOnClose;
        this.player = inventory.player;

        // 装备槽
        this.addSlot(new Slot(container, SLOT_EQUIPMENT, 44, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return AffixManager.isAffixable(stack);
            }
        });
        // 强化石槽：只收强化石
        this.addSlot(new Slot(container, SLOT_MATERIAL, 71, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.REINFORCEMENT_STONE.get());
            }
        });
        // 保护护符槽
        this.addSlot(new Slot(container, SLOT_CHARM, 17, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.PROTECTION_CHARM.get());
            }
        });
        // 成品槽：只能取不能放，内容是方块实体算好的真实成品
        this.addSlot(new Slot(container, SLOT_RESULT, 134, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        // 玩家背包 3x9
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        // 快捷栏
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }

        this.data = new ContainerData() {
            /** 客户端缓存：由原版同步包通过 set() 写进来。 */
            private final int[] clientCache = new int[7];

            @Override
            public int get(int index) {
                if (EnhancementMenu.this.player.level().isClientSide) {
                    return this.clientCache[index];
                }
                EnhancementTableBlockEntity table = EnhancementMenu.this.be();
                return switch (index) {
                    case 0 -> table == null ? 0 : table.getProgress();
                    case 1 -> REFINE_TICKS;
                    case 2 -> table == null ? 0 : table.getStatus();
                    case 3 -> table == null ? 0 : table.getStatusLevel();
                    case 4 -> table != null && table.isRefining() ? 1 : 0;
                    // 5 = 现在能不能点「开始强化」（客户端没有方块实体，只能靠这个同步值）
                    case 5 -> table != null && !table.isRefining() && table.canUpgrade()
                            && table.getItem(SLOT_RESULT).isEmpty() ? 1 : 0;
                    // 6 = 状态序号：客户端靠它判断「又出了一次结果」，用于浮现提示
                    case 6 -> table == null ? 0 : table.getStatusSeq();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                this.clientCache[index] = value;
            }

            @Override
            public int getCount() {
                return 7;
            }
        };
        this.addDataSlots(this.data);

        // 服务端：打开界面就把上一次的强化结果清掉，避免客户端重开时重播旧提示
        EnhancementTableBlockEntity table = this.be();
        if (table != null && !player.level().isClientSide) {
            table.clearStatus();
        }
    }

    /** 只有真正的方块实体才有强化状态；测试容器返回 null。 */
    private EnhancementTableBlockEntity be() {
        return this.container instanceof EnhancementTableBlockEntity table ? table : null;
    }

    /**
     * 点按钮：交给方块实体开始读条。
     * <p>
     * 客户端也会走一次这个方法（返回 false 不影响），真正开始读条的是服务端那一份。
     */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_START) {
            EnhancementTableBlockEntity table = this.be();
            if (table == null) {
                Godsmith.LOGGER.warn("[enhance] 收到开始强化按钮，但找不到方块实体（客户端或测试容器）");
                return false;
            }
            boolean started = table.startRefining();
            Godsmith.LOGGER.info("[enhance] 开始强化 started={} 装备={}", started,
                    table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT).getItem());
            return started;
        }
        return false;
    }

    /**
     * 界面上能不能点「开始强化」。
     * <p>
     * 注意必须读数据槽而不是直接问方块实体：客户端那份菜单里容器只是个占位
     * {@code SimpleContainer}，{@code be()} 永远是 null，直接判断会一直返回 false，
     * 表现就是「按钮点不动」（之前就踩过）。
     */
    public boolean canStart() {
        return this.data.get(5) != 0;
    }

    public boolean isRefining() {
        return this.data.get(4) != 0;
    }

    public boolean isReady() {
        return !this.container.getItem(SLOT_RESULT).isEmpty();
    }

    public int getProgress() {
        return this.data.get(0);
    }

    public int getProgressMax() {
        return REFINE_TICKS;
    }

    public int getStatus() {
        return this.data.get(2);
    }

    public int getStatusLevel() {
        return this.data.get(3);
    }

    /** 状态序号：每结算一次 +1，客户端据此触发一次浮现提示。 */
    public int getStatusSeq() {
        return this.data.get(6);
    }

    /** 结果槽被取走的回调（原版取物本来就会从容器里移走，这里只用来同步一次）。 */
    @Override
    public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType clickType, Player player) {
        super.clicked(slotId, button, clickType, player);
        if (!player.level().isClientSide) {
            this.broadcastChanges();
        }
    }

    public static float refineChance(int currentLevel) {
        int index = Math.max(0, Math.min(REFINE_CHANCE.length - 1, currentLevel));
        return REFINE_CHANCE[index];
    }

    public static float breakChance(int currentLevel) {
        if (currentLevel < BREAK_FROM_LEVEL) {
            return 0.0F;
        }
        int index = Math.max(0, Math.min(BREAK_CHANCE.length - 1, currentLevel));
        return BREAK_CHANCE[index];
    }

    /**
     * 关界面：机器槽（装备/强化石/护符/成品）留在方块实体里不丢，下次打开还在；
     * 只有测试用的临时容器才把东西还给玩家。
     */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player.level().isClientSide) {
            return;
        }
        if (this.dropOnClose) {
            for (int i = 0; i < this.container.getContainerSize(); i++) {
                ItemStack stack = this.container.removeItemNoUpdate(i);
                if (!stack.isEmpty()) {
                    if (!player.getInventory().add(stack)) {
                        player.drop(stack, false);
                    }
                }
            }
            this.container.setChanged();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < PLAYER_INV_START) {
            // 机器槽 → 玩家背包
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, SLOT_EQUIPMENT, SLOT_RESULT, false)) {
            // 玩家背包 → 机器槽放不下时在背包内互换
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

    /** 测试用：造一个临时容器，方便 {@code /godsmith menu} 直接开界面看排版。 */
    public static SimpleContainer createTestContainer() {
        return new SimpleContainer(EnhancementTableBlockEntity.SIZE);
    }
}
