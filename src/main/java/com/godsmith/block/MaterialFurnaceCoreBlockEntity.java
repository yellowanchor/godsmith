package com.godsmith.block;

import com.godsmith.recipe.MaterialFurnaceRecipe;
import com.godsmith.registry.ModRecipeTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * 模块：方块实体 —— 材料熔炉的「一炉一料」熔炼逻辑。
 * <p>
 * 为什么没有 GUI：整个模组的机器都是「右键操作」的手感（强化台、铁砧都是），
 * 一炉只烧一种料、一个产物槽，用右键完全够用；做 GUI 反而要处理
 * 槽位同步、快速移动、Shift 一键转移一堆原版细节，收益不划算。
 *
 * <p>状态机（每刻执行一次）：
 * <pre>
 *   未成型(tier=0)               → 什么都不做
 *   没有原料 / 找不到配方        → progress 归零
 *   产物槽放不下新产物           → 暂停（不丢进度的原料，玩家取走就能继续）
 *   正常                          → progress++，到点消耗 1 个原料、产出 1 份
 * </pre>
 */
public class MaterialFurnaceCoreBlockEntity extends BlockEntity {
    /** 原料槽（只存一种，同类可堆到 64）。 */
    private ItemStack input = ItemStack.EMPTY;
    /** 产物槽（同类合并，最多 64）。 */
    private ItemStack output = ItemStack.EMPTY;
    /** 当前进度（刻）。 */
    private int progress;
    /** 当前配方所需总刻数，用于播报与百分比。 */
    private int totalTicks = MaterialFurnaceRecipe.DEFAULT_TICKS;
    /** 成型等级，0 = 未成型。与方块状态的 TIER 保持同步，方便逻辑直接读。 */
    private int tier;

    public MaterialFurnaceCoreBlockEntity(BlockPos pos, BlockState state) {
        super(com.godsmith.registry.ModBlockEntities.MATERIAL_FURNACE_CORE.get(), pos, state);
        this.tier = state.getValue(MaterialFurnaceCoreBlock.TIER);
    }

    /** 结构检测通过后由方块调用：记住新等级并清空进度。 */
    public void setTier(int newTier) {
        this.tier = newTier;
        this.progress = 0;
        this.setChanged();
    }

    public int getTier() {
        return this.tier;
    }

    /** 服务端每刻：推进熔炼。 */
    public void serverTick() {
        Level level = this.level;
        if (level == null || level.isClientSide()) {
            return;
        }
        if (this.tier <= 0) {
            return; // 还没成型
        }
        if (this.input.isEmpty()) {
            this.progress = 0;
            return;
        }

        Optional<RecipeHolder<MaterialFurnaceRecipe>> found = this.findRecipe(this.input);
        if (found.isEmpty()) {
            this.progress = 0;
            return;
        }
        MaterialFurnaceRecipe recipe = found.get().value();

        // 炉级不够：配方要求 3 级而炉子只有 1 级时，不烧也不清空原料，只是不推进
        if (recipe.tier() > this.tier) {
            this.progress = 0;
            return;
        }
        this.totalTicks = Math.max(1, recipe.ticks());

        // 产物槽已满或装了别的东西 → 暂停，不清进度（玩家取走产物后继续烧）
        if (!canAccept(this.output, recipe.result())) {
            return;
        }

        this.progress++;
        if (this.progress < this.totalTicks) {
            return;
        }

        // 到点结算：消耗 1 个原料，产出 1 份
        this.progress = 0;
        this.input.shrink(1);
        if (this.output.isEmpty()) {
            this.output = recipe.result().copy();
        } else {
            this.output.grow(recipe.result().getCount());
        }
        this.setChanged();

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FLAME,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.05, this.worldPosition.getZ() + 0.5,
                    4, 0.25, 0.1, 0.25, 0.01);
            serverLevel.playSound(null, this.worldPosition, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS,
                    0.5F, 1.0F);
        }
    }

    /** 找配方：一条原料 → 一条配方，找不到返回 empty。 */
    private Optional<RecipeHolder<MaterialFurnaceRecipe>> findRecipe(ItemStack stack) {
        if (this.level == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return this.level.getRecipeManager()
                .getRecipeFor(ModRecipeTypes.MATERIAL_FURNACE.get(), new SingleRecipeInput(stack), this.level);
    }

    /** 产物槽能否再装一份 result：空槽可以；同物品且没到 64 也可以。 */
    private static boolean canAccept(ItemStack current, ItemStack result) {
        if (current.isEmpty()) {
            return true;
        }
        if (!ItemStack.isSameItemSameComponents(current, result)) {
            return false;
        }
        return current.getCount() + result.getCount() <= current.getMaxStackSize();
    }

    /** 玩家手持原料右键：投入原料。 */
    public InteractionResult insertInput(Player player, ItemStack held) {
        ItemStack probe = held.copyWithCount(1);
        if (this.findRecipe(probe).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_wrong_item")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        if (!this.input.isEmpty() && !ItemStack.isSameItemSameComponents(this.input, probe)) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_input_full")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        int room = 64 - this.input.getCount();
        if (room <= 0) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_input_full")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        int moved = Math.min(room, held.getCount());
        if (this.input.isEmpty()) {
            this.input = probe.copyWithCount(moved);
        } else {
            this.input.grow(moved);
        }
        if (!player.getAbilities().instabuild) {
            held.shrink(moved);
        }
        this.setChanged();
        player.displayClientMessage(Component.translatable("message.godsmith.furnace_inserted",
                this.input.getHoverName(), this.input.getCount()).withStyle(ChatFormatting.YELLOW), true);
        return InteractionResult.SUCCESS;
    }

    /** 玩家空手右键：取产物；没有产物就播报进度。 */
    public InteractionResult takeOutput(Player player) {
        if (this.output.isEmpty()) {
            if (this.tier <= 0) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_not_formed")
                        .withStyle(ChatFormatting.RED), true);
            } else if (this.input.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_no_input")
                        .withStyle(ChatFormatting.GRAY), true);
            } else {
                int percent = (int) (100L * this.progress / Math.max(1, this.totalTicks));
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_progress", percent)
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.SUCCESS;
        }
        ItemStack give = this.output.copy();
        if (!player.getInventory().add(give)) {
            player.drop(give, false);
        }
        this.output = ItemStack.EMPTY;
        this.setChanged();
        player.displayClientMessage(Component.translatable("message.godsmith.furnace_taken", give.getHoverName(),
                give.getCount()).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.SUCCESS;
    }

    /** 方块被拆时把原料与产物吐出来，避免吞物品。 */
    public void dropContents() {
        Level level = this.level;
        if (level == null) {
            return;
        }
        if (!this.input.isEmpty()) {
            Containers.dropItemStack(level, this.worldPosition.getX(), this.worldPosition.getY(),
                    this.worldPosition.getZ(), this.input);
            this.input = ItemStack.EMPTY;
        }
        if (!this.output.isEmpty()) {
            Containers.dropItemStack(level, this.worldPosition.getX(), this.worldPosition.getY(),
                    this.worldPosition.getZ(), this.output);
            this.output = ItemStack.EMPTY;
        }
        this.setChanged();
    }

    // ---------------- 存档 ----------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Tier", this.tier);
        tag.putInt("Progress", this.progress);
        tag.putInt("TotalTicks", this.totalTicks);
        if (!this.input.isEmpty()) {
            tag.put("Input", this.input.save(registries));
        }
        if (!this.output.isEmpty()) {
            tag.put("Output", this.output.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.tier = tag.getInt("Tier");
        this.progress = tag.getInt("Progress");
        this.totalTicks = tag.contains("TotalTicks") ? tag.getInt("TotalTicks") : MaterialFurnaceRecipe.DEFAULT_TICKS;
        this.input = tag.contains("Input") ? ItemStack.parseOptional(registries, tag.getCompound("Input")) : ItemStack.EMPTY;
        this.output = tag.contains("Output") ? ItemStack.parseOptional(registries, tag.getCompound("Output")) : ItemStack.EMPTY;
    }
}
