package com.godsmith.block;

import com.godsmith.affix.AffixManager;
import com.godsmith.item.ReinforcementStoneItem;
import com.godsmith.item.StoneTier;
import com.godsmith.refine.RefineMath;
import com.godsmith.registry.ModBlockEntities;
import com.godsmith.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.NonNullList;

/**
 * 强化台的方块实体：三格（装备 / 强化石 / 护符）+ 锤击计数。
 * <p>
 * 强化不再是「打开界面 → 点按钮 → 读条」，而是<b>手持锻造锤右键敲五下</b>：
 * <ol>
 *   <li>右键放入装备、强化石、可选护符（每次一格）；</li>
 *   <li>手持锻造锤右键，{@link #strike} 计一次锤击，敲满 {@link #HITS_REQUIRED} 下判定；</li>
 *   <li>判定结果直接改「装备格里的那件装备」，成功 +1 级、失败不变、命中损坏率则碎掉；</li>
 *   <li>空手右键把装备取回，潜行 + 右键把三格全部取回。</li>
 * </ol>
 * 因为状态全部在方块实体里，关掉任何界面都不会丢进度，也不需要 ticker。
 */
public class EnhancementTableBlockEntity extends BlockEntity {
    /** 装备槽。 */
    public static final int SLOT_EQUIPMENT = 0;
    /** 强化石槽。 */
    public static final int SLOT_STONE = 1;
    /** 保护护符槽。 */
    public static final int SLOT_CHARM = 2;
    /** 槽位总数。 */
    public static final int SIZE = 3;
    /** 敲满几下才结算。 */
    public static final int HITS_REQUIRED = 5;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int hits;

    public EnhancementTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENHANCEMENT_TABLE.get(), pos, state);
    }

    public ItemStack getItem(int slot) {
        return this.items.get(slot);
    }

    public void setItem(int slot, ItemStack stack) {
        this.items.set(slot, stack);
        this.setChanged();
    }

    public boolean isEmpty() {
        for (ItemStack stack : this.items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** 当前锤击次数（渲染层用来抖一下锤子）。 */
    public int getHits() {
        return this.hits;
    }

    /** 往某一格放一个物品；格子已被占用或类型不对返回 false。 */
    public boolean insert(int slot, ItemStack stack) {
        if (stack.isEmpty() || !this.items.get(slot).isEmpty()) {
            return false;
        }
        this.items.set(slot, stack.copyWithCount(1));
        this.setChanged();
        return true;
    }

    /** 取走一格（给空手右键 / 潜行右键用）。 */
    public ItemStack take(int slot) {
        ItemStack stack = this.items.get(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        this.items.set(slot, ItemStack.EMPTY);
        this.setChanged();
        return stack;
    }

    /**
     * 锤击一次。
     *
     * @return 是否真的敲到了（装备在、没到上限）
     */
    public boolean strike(ServerLevel level, Player player) {
        ItemStack equipment = this.items.get(SLOT_EQUIPMENT);
        if (equipment.isEmpty() || !AffixManager.isAffixable(equipment)) {
            return false;
        }
        if (AffixManager.getRefinement(equipment) >= AffixManager.MAX_REFINEMENT) {
            return false;
        }

        this.hits++;
        this.setChanged();
        level.playSound(null, this.worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.9F, 1.0F);
        level.sendParticles(ParticleTypes.CRIT,
                this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.1, this.worldPosition.getZ() + 0.5,
                4, 0.2, 0.05, 0.2, 0.02);

        if (this.hits >= HITS_REQUIRED) {
            this.hits = 0;
            this.evaluate(level, player, equipment);
        }
        return true;
    }

    /** 五下敲完后的结算：成功 +1 级、失败不变、按损坏率碎装备；护符可挡一次。 */
    private void evaluate(ServerLevel level, Player player, ItemStack equipment) {
        StoneTier tier = this.items.get(SLOT_STONE).getItem() instanceof ReinforcementStoneItem stone ? stone.tier() : null;
        int currentLevel = AffixManager.getRefinement(equipment);
        float chance = RefineMath.successChance(currentLevel, tier);

        // 强化石不管成没成功都会被吃掉（一次强化消耗一颗）
        if (!this.items.get(SLOT_STONE).isEmpty()) {
            this.items.get(SLOT_STONE).shrink(1);
        }

        if (level.getRandom().nextFloat() < chance) {
            AffixManager.setRefinement(equipment, currentLevel + 1);
            AffixManager.refreshAttributes(equipment, level.registryAccess());
            this.setChanged();
            player.displayClientMessage(
                    Component.translatable("message.godsmith.refine_success", currentLevel + 1), true);
            // 「等级升级满五」= 原版经验升级音效
            level.playSound(null, this.worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.2, this.worldPosition.getZ() + 0.5,
                    10, 0.3, 0.2, 0.3, 0.02);
            return;
        }

        // 失败：先播「东西被烧掉」的音效，再判损坏
        level.playSound(null, this.worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.9F);
        if (level.getRandom().nextFloat() < RefineMath.breakChance(currentLevel)) {
            if (this.items.get(SLOT_CHARM).is(ModItems.PROTECTION_CHARM.get())) {
                this.items.get(SLOT_CHARM).shrink(1);
                this.setChanged();
                player.displayClientMessage(Component.translatable("message.godsmith.charm_used"), true);
                return;
            }
            this.items.set(SLOT_EQUIPMENT, ItemStack.EMPTY);
            this.setChanged();
            player.displayClientMessage(Component.translatable("message.godsmith.refine_broken"), true);
            level.sendParticles(ParticleTypes.LARGE_SMOKE,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.1, this.worldPosition.getZ() + 0.5,
                    12, 0.2, 0.2, 0.2, 0.02);
            return;
        }
        player.displayClientMessage(
                Component.translatable("message.godsmith.refine_failed", Math.round(chance * 100.0F)), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, this.items, registries);
        tag.putInt("Hits", this.hits);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.clear();
        ContainerHelper.loadAllItems(tag, this.items, registries);
        this.hits = tag.getInt("Hits");
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
    }
}
