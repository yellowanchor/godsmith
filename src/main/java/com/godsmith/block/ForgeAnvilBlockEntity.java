package com.godsmith.block;

import com.godsmith.item.ForgingHammerItem;
import com.godsmith.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.NonNullList;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 模块：方块实体 —— 装备锻造台（铁砧）。
 * <p>
 * 现在只做「放料 + 锤打 + 提示」三件事，真正的锻造配方等《内容清单.md》定稿后接。
 * 为什么先立这个类：装备锻造和强化共用同一套「敲 N 下结算」的交互语言，
 * 提前把容器与锤打入口搭好，后面填配方时不用再改方块层。
 */
public class ForgeAnvilBlockEntity extends BlockEntity implements Container {
    /**
     * 砧面 4 格：0 = 主料，1 = 添加剂 A，2 = 添加剂 B，3 = 模具（匠心之作才用）。
     * 顺序就是结算顺序，见 docs/内容清单.md §二·C。
     */
    public static final int SIZE = 4;
    public static final int SLOT_MAIN = 0;
    public static final int SLOT_ADDITIVE_A = 1;
    public static final int SLOT_ADDITIVE_B = 2;
    public static final int SLOT_MOLD = 3;
    /** 需要敲几下才结算（与强化台一致，形成统一的节奏感）。 */
    public static final int HITS_REQUIRED = 5;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int hits;

    public ForgeAnvilBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FORGE_ANVIL.get(), pos, state);
    }

    /* ---------------- 交互 ---------------- */

    /**
     * 右键分流：空手拿回东西、拿锤子敲、拿其它料放上去。
     */
    public InteractionResult onUse(Player player, ItemStack held) {
        if (this.level == null || this.level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (held.getItem() instanceof ForgingHammerItem) {
            return this.strike(player);
        }
        if (held.isEmpty()) {
            return this.takeOne(player);
        }
        return this.insert(player, held);
    }

    private InteractionResult insert(Player player, ItemStack held) {
        for (int i = 0; i < SIZE; i++) {
            if (this.items.get(i).isEmpty()) {
                this.items.set(i, held.copyWithCount(1));
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                this.sync();
                player.displayClientMessage(Component.translatable("message.godsmith.anvil_placed"), true);
                return InteractionResult.SUCCESS;
            }
        }
        player.displayClientMessage(Component.translatable("message.godsmith.anvil_full"), true);
        return InteractionResult.SUCCESS;
    }

    private InteractionResult takeOne(Player player) {
        for (int i = SIZE - 1; i >= 0; i--) {
            ItemStack stack = this.items.get(i);
            if (!stack.isEmpty()) {
                this.items.set(i, ItemStack.EMPTY);
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
                this.sync();
                return InteractionResult.SUCCESS;
            }
        }
        player.displayClientMessage(Component.translatable("message.godsmith.anvil_empty"), true);
        return InteractionResult.SUCCESS;
    }

    /**
     * 锤打一下：播铁砧声 + 溅火花，凑满 {@link #HITS_REQUIRED} 下结算。
     * <p>
     * 结算目前只做「把料原样还给你 + 提示配方未开放」，
     * 这样测试时不会因为「东西消失」误以为出 bug。
     */
    private InteractionResult strike(Player player) {
        if (this.items.get(0).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.godsmith.anvil_need_material"), true);
            return InteractionResult.SUCCESS;
        }
        this.hits++;
        Level level = this.level;
        level.playSound(null, this.worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.95, this.worldPosition.getZ() + 0.5,
                    6, 0.2, 0.1, 0.2, 0.02);
        }
        if (this.hits >= HITS_REQUIRED) {
            this.hits = 0;
            level.playSound(null, this.worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 1.0F);
            this.resolve(player);
        }
        this.sync();
        return InteractionResult.SUCCESS;
    }

    /**
     * 敲满 5 下的结算：掷品质 → 写组件 → 掷词条 → 刷新属性 → 消耗材料。
     * <p>
     * 随机必须在这里（服务端）一次掷完：客户端没有权威，自己再算一次必然与服务器不一致，
     * 表现就是「看着成功、拿起来是另一档」。
     */
    private void resolve(Player player) {
        Level level = this.level;
        if (level == null || level.isClientSide()) {
            return;
        }
        ItemStack main = this.items.get(SLOT_MAIN);
        if (main.isEmpty()) {
            return;
        }
        // 成品是主料的副本：原主料留在槽里当「模板」，结算成功才替换掉，
        // 这样玩家能看见自己放的是什么，也能在失败时原样拿回。
        ItemStack result = main.copy();
        var additives = com.godsmith.smith.ForgeAnvilService.collectAdditives(
                this.items.get(SLOT_ADDITIVE_A), this.items.get(SLOT_ADDITIVE_B));
        var outcome = com.godsmith.smith.ForgeAnvilService.forge(result, additives,
                level.getRandom(), level.registryAccess());

        if (!outcome.success()) {
            player.displayClientMessage(Component.translatable("message.godsmith.anvil_failed",
                    outcome.floorText(), outcome.chance()), false);
            // 失败默认只损失添加剂（config forge.consumeOnFail = true 时连主料一起没），
            // 主料消失是最劝退的惩罚，默认不给。
            this.consumeAdditives(com.godsmith.config.GodsmithConfig.FORGE_CONSUME_ON_FAIL.get());
            this.sync();
            return;
        }

        this.items.set(SLOT_MAIN, result);
        this.consumeAdditives(true);
        this.sync();
        player.displayClientMessage(Component.translatable("message.godsmith.anvil_forged",
                result.getHoverName(), outcome.quality().cnName(), outcome.floorText()), false);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.0, this.worldPosition.getZ() + 0.5,
                    18, 0.3, 0.4, 0.3, 0.5);
        }
    }

    /** 清掉两格添加剂；模具（第 4 格）永远不消耗——它是「一次性图纸」的替代品。 */
    private void consumeAdditives(boolean alsoMain) {
        this.items.set(SLOT_ADDITIVE_A, ItemStack.EMPTY);
        this.items.set(SLOT_ADDITIVE_B, ItemStack.EMPTY);
        if (alsoMain) {
            this.items.set(SLOT_MAIN, ItemStack.EMPTY);
        }
    }

    public void dropContents() {
        if (this.level == null) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(this.worldPosition);
        for (ItemStack stack : this.items) {
            if (!stack.isEmpty()) {
                Block.popResource(this.level, this.worldPosition, stack);
            }
        }
        this.items.clear();
    }

    private void sync() {
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    /* ---------------- 容器实现（后续配方要读） ---------------- */

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public boolean isEmpty() {
        return this.items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack result = ContainerHelper.removeItem(this.items, slot, amount);
        if (!result.isEmpty()) {
            this.sync();
        }
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(this.items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        this.items.set(slot, stack);
        this.sync();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.level != null
                && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(Vec3.atCenterOf(this.worldPosition)) <= 64.0D;
    }

    @Override
    public void clearContent() {
        this.items.clear();
    }

    /* ---------------- 存档 ---------------- */

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, this.items, registries);
        tag.putInt("Hits", this.hits);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, this.items, registries);
        this.hits = tag.getInt("Hits");
    }
}
