package com.godsmith.block;

import com.godsmith.affix.AffixManager;
import com.godsmith.menu.EnhancementMenu;
import com.godsmith.registry.ModBlockEntities;
import com.godsmith.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 强化台的方块实体：真正存放 4 个槽位、读条进度和结果状态的地方。
 * <p>
 * 为什么强化逻辑必须放在这里而不是菜单里：菜单（{@link EnhancementMenu}）是「玩家打开界面」
 * 才存在的对象，玩家一关界面它就被丢弃。以前进度和成品都放在菜单里，于是「关掉界面强化就没了」、
 * 「成品还留在装备槽」。改成方块实体持有状态之后：
 * <ul>
 *   <li>关界面只是关掉视图，读条继续跑，再打开还能看到进度；</li>
 *   <li>强化完成时立刻把装备和强化石消耗掉，成品写进结果槽，逻辑上不可能出现两份；</li>
 *   <li>方块被拆时 {@code Containers.dropContents} 会把结果一起吐出来，不吞物品。</li>
 * </ul>
 */
public class EnhancementTableBlockEntity extends BlockEntity implements Container {
    /** 槽位下标：装备 / 强化石 / 保护护符 / 成品。 */
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL = 1;
    public static final int SLOT_CHARM = 2;
    public static final int SLOT_RESULT = 3;
    public static final int SIZE = 4;

    /** 界面状态码：没结果 / 成功 / 失败 / 碎裂 / 护符挡下。 */
    public static final int STATUS_NONE = 0;
    public static final int STATUS_SUCCESS = 1;
    public static final int STATUS_FAILED = 2;
    public static final int STATUS_BROKEN = 3;
    public static final int STATUS_CHARM = 4;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    /** 当前读条进度（0 ~ EnhancementMenu.REFINE_TICKS）。 */
    private int progress;
    /** 是否正在读条。 */
    private boolean refining;
    /** 上一次强化的结果，界面用它显示提示文字。 */
    private int status = STATUS_NONE;
    /** 结果附带数值：成功=新等级，失败=成功率百分比，碎裂/护符=原等级。 */
    private int statusLevel;

    /** 每结算一次 +1，界面靠它判断「又出了一次结果」。 */
    private int statusSeq;

    public EnhancementTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENHANCEMENT_TABLE.get(), pos, state);
    }

    // ------------------------------------------------------------ 读条与结算

    /** 方块实体 tick：由 {@link EnhancementTableBlock#getTicker} 注册到服务端。 */
    public static void serverTick(Level level, BlockPos pos, BlockState state, EnhancementTableBlockEntity table) {
        if (!table.refining) {
            return;
        }
        // 玩家在读条过程中把装备/强化石拿走 → 直接取消，不消耗任何东西
        if (!table.canUpgrade()) {
            table.refining = false;
            table.progress = 0;
            table.status = STATUS_NONE;
            table.setChanged();
            return;
        }
        table.progress++;
        if (table.progress < EnhancementMenu.REFINE_TICKS) {
            return;
        }
        table.progress = 0;
        table.refining = false;
        table.evaluate(level);
        table.setChanged();
    }

    /** 读条走完：掷一次成功率；成功 +1 级，失败可能碎裂（护符可挡）。 */
    private void evaluate(Level level) {
        ItemStack equipment = this.items.get(SLOT_EQUIPMENT);
        if (equipment.isEmpty()) {
            return;
        }
        int currentLevel = AffixManager.getRefinement(equipment);
        ItemStack result = equipment.copyWithCount(1);
        // 序号 +1：界面看到它变了才会弹一次提示（连续两次同样结果也能各弹一次）
        this.statusSeq++;

        if (level.getRandom().nextFloat() < EnhancementMenu.refineChance(currentLevel)) {
            AffixManager.setRefinement(result, currentLevel + 1);
            AffixManager.refreshAttributes(result, level.registryAccess());
            this.status = STATUS_SUCCESS;
            this.statusLevel = currentLevel + 1;
        } else {
            float chance = EnhancementMenu.refineChance(currentLevel);
            if (level.getRandom().nextFloat() < EnhancementMenu.breakChance(currentLevel)) {
                if (this.items.get(SLOT_CHARM).is(ModItems.PROTECTION_CHARM.get())) {
                    this.removeItem(SLOT_CHARM, 1);
                    this.status = STATUS_CHARM;
                    this.statusLevel = currentLevel;
                } else {
                    // 碎裂：只毁掉装备，强化石留在原格（玩家会立刻发现「石头被吞了」）
                    this.items.set(SLOT_EQUIPMENT, ItemStack.EMPTY);
                    this.items.set(SLOT_RESULT, ItemStack.EMPTY);
                    this.status = STATUS_BROKEN;
                    this.statusLevel = currentLevel;
                    return;
                }
            } else {
                this.status = STATUS_FAILED;
                this.statusLevel = Math.round(chance * 100.0F);
            }
        }

        // 不管成功失败，装备与强化石在「强化完成」这一刻就被吃掉，只剩结果槽里的成品
        this.items.set(SLOT_EQUIPMENT, ItemStack.EMPTY);
        this.removeItem(SLOT_MATERIAL, 1);
        this.items.set(SLOT_RESULT, result);
    }

    /**
     * 玩家打开界面时调用：把「上一次强化结果」清掉。
     * <p>
     * 不清的话，重开界面时客户端会把那条旧状态当成新结果再播一遍提示。
     * 只重置状态，不动进度/成品/强化中标记。
     */
    public void clearStatus() {
        if (this.status == STATUS_NONE && this.statusLevel == 0) {
            return;
        }
        this.status = STATUS_NONE;
        this.statusLevel = 0;
        this.setChanged();
    }

    /** 点「开始强化」：清空上一次的结果并开始读条。 */
    public boolean startRefining() {
        if (this.refining || !this.canUpgrade() || !this.items.get(SLOT_RESULT).isEmpty()) {
            return false;
        }
        this.refining = true;
        this.progress = 0;
        this.status = STATUS_NONE;
        this.setChanged();
        return true;
    }

    /** 装备在、强化石够、且没到强化上限。 */
    public boolean canUpgrade() {
        ItemStack equipment = this.items.get(SLOT_EQUIPMENT);
        ItemStack material = this.items.get(SLOT_MATERIAL);
        return !equipment.isEmpty()
                && material.is(ModItems.REINFORCEMENT_STONE.get())
                && AffixManager.getRefinement(equipment) < AffixManager.MAX_REFINEMENT;
    }

    public boolean isRefining() {
        return this.refining;
    }

    public int getProgress() {
        return this.progress;
    }

    public int getStatus() {
        return this.status;
    }

    public int getStatusSeq() {
        return this.statusSeq;
    }

    public int getStatusLevel() {
        return this.statusLevel;
    }

    // ------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, this.items, registries);
        tag.putInt("Progress", this.progress);
        tag.putBoolean("Refining", this.refining);
        tag.putInt("Status", this.status);
        tag.putInt("StatusLevel", this.statusLevel);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.clear();
        ContainerHelper.loadAllItems(tag, this.items, registries);
        this.progress = tag.getInt("Progress");
        this.refining = tag.getBoolean("Refining");
        this.status = tag.getInt("Status");
        this.statusLevel = tag.getInt("StatusLevel");
    }

    // ------------------------------------------------------------ Container

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : this.items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = ContainerHelper.removeItem(this.items, slot, amount);
        if (!stack.isEmpty()) {
            this.setChanged();
        }
        return stack;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(this.items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        this.items.set(slot, stack);
        this.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.level != null
                && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(this.worldPosition.getX() + 0.5,
                this.worldPosition.getY() + 0.5, this.worldPosition.getZ() + 0.5) <= 64.0;
    }

    @Override
    public void clearContent() {
        this.items.clear();
    }
}
