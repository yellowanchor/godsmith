package com.godsmith.block;

import com.godsmith.Godsmith;
import com.godsmith.recipe.MaterialFurnaceRecipe;
import com.godsmith.registry.ModBlockEntities;
import com.godsmith.smith.FurnaceStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * 模块：方块实体 —— 材料熔炉。
 * <p>
 * 槽位只有两个：0 = 原料、1 = 产物。**没有燃料槽**：热量由结构内部那格岩浆提供，
 * 玩家只要保证熔炉中心有岩浆就能一直烧（岩浆不会被消耗）。
 *
 * <p>状态机（每刻一次，只在服务端跑）：
 * <pre>
 *   tier = 0（未成型）        → 不动
 *   没有原料 / 找不到配方      → 进度归零
 *   配方要求更高炉级           → 不动（不清原料，玩家升级炉子后可继续）
 *   产物槽装不下               → 暂停，保留进度
 *   正常                        → 进度+1，到点消耗 1 原料、产 1 份
 * </pre>
 */
public class MaterialFurnaceCoreBlockEntity extends BlockEntity implements Container, MenuProvider {
    public static final int SLOT_INPUT = 0;
    /** 催化剂槽（二级：真火碎片 + 岩浆块 → 真火岩浆块 这类「两料」配方用）。 */
    public static final int SLOT_CATALYST = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SLOT_COUNT = 3;
    /** 一炉最多处理多少原料：一组。 */
    public static final int MAX_BATCH = 64;

    /** 数据槽下标（菜单用 ContainerData 同步）。 */
    public static final int DATA_PROGRESS = 0;
    public static final int DATA_TOTAL = 1;
    public static final int DATA_TIER = 2;
    /** 是否已接入燃料源（岩浆 / 真火熔岩）。界面靠它决定箭头画岩浆还是空箭头。 */
    public static final int DATA_FUELED = 3;
    /** 工作模式：0 = 熔炼（矿石/粗矿 → 锭），1 = 回炉（坯/锭 + 添加剂 → 精料）。 */
    public static final int DATA_MODE = 4;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int progress;
    private int totalTicks = MaterialFurnaceRecipe.DEFAULT_TICKS;
    private int tier;
    /** 缓存「燃料源是否就位」，每 20 刻重算一次，避免每 tick 扫多方块。 */
    private boolean fueled;
    /**
     * 本刻有没有真的推进进度（不落盘，纯运行时）。
     * <p>
     * 用途只有一个：决定正面贴图是「炉火」还是「熄灭」。不写成 NBT 是刻意的 ——
     * 重新加载存档时它先是 false，下一 tick 若还在烧会自动翻回 true，不需要额外序列化。
     */
    private boolean advancedThisTick;

    /**
     * 工作模式：0 = 熔炼，1 = 回炉。
     * <p>
     * 两种模式共用同一台炉子与同一组槽位（不新做机器），靠配方 JSON 的 {@code mode} 字段分流：
     * 熔炼吃矿石/粗矿出锭，回炉吃坯/锭 + 添加剂出精料，回炉有概率出炉渣。
     */
    private int mode;

    /**
     * 玩家正在搭的**目标等级**：手持某一级外壳材料右键核心时登记。
     * <p>
     * 为什么放在方块实体里：未成型的核心 blockstate 的 tier 还是 0，
     * 而「补哪一格的缺口」必须先知道要搭几级（二级的外壳和一级完全不在一个位置）。
     * 方块实体跟着核心走，拆下来再放会重建，不会把旧等级带过去。
     */
    private int buildTier;

    /**
     * 四级炉剩余还能炼多少件（一池真火熔岩 10000 件）。
     * <p>
     * 一~三级不消耗岩浆，这个值一直是 0（不参与判定）；四级灌满一池时重置。
     */
    private int fuelUses;

    /**
     * 炉子里暂存的经验（像原版熔炉）：
     * 烧完一批就累加，**不立刻给玩家**，等玩家从产物槽取走东西时才发。
     * 好处是「谁取谁拿经验」，和原版手感一致。
     */
    private float storedExperience;

    /** 菜单同步用的只读数据槽。 */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case DATA_PROGRESS -> MaterialFurnaceCoreBlockEntity.this.progress;
                case DATA_TOTAL -> MaterialFurnaceCoreBlockEntity.this.totalTicks;
                case DATA_TIER -> MaterialFurnaceCoreBlockEntity.this.tier;
                case DATA_FUELED -> MaterialFurnaceCoreBlockEntity.this.fueled ? 1 : 0;
                case DATA_MODE -> MaterialFurnaceCoreBlockEntity.this.mode;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // 客户端不需要写回，全部由服务端算
        }

        @Override
        public int getCount() {
            return 5;
        }
    };

    public MaterialFurnaceCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATERIAL_FURNACE_CORE.get(), pos, state);
        this.tier = state.getValue(MaterialFurnaceCoreBlock.TIER);
    }

    public ContainerData getData() {
        return this.data;
    }

    public void setTier(int newTier) {
        this.tier = newTier;
        this.progress = 0;
        // 成型/换级的瞬间就把燃料源状态算出来，否则界面要等下一个 20 刻才会亮
        if (this.level != null) {
            this.fueled = FurnaceStructure.hasFuel(this.level, this.worldPosition, newTier);
        }
        this.setChanged();
    }

    public int getTier() {
        return this.tier;
    }

    public int getBuildTier() {
        return this.buildTier;
    }

    public void setBuildTier(int tier) {
        if (tier != this.buildTier) {
            this.buildTier = tier;
            this.setChanged();
        }
    }

    public int getMode() {
        return this.mode;
    }

    public void setMode(int mode) {
        int clamped = Math.max(0, Math.min(1, mode));
        if (clamped != this.mode) {
            this.mode = clamped;
            this.progress = 0; // 换模式等于换了一套配方，进度必须归零
            this.setChanged();
        }
    }

    /** GUI 按钮：熔炼 ⇄ 回炉。 */
    public void toggleMode() {
        this.setMode(this.mode == 0 ? 1 : 0);
    }

    /** 四级炉剩余熔炼次数（一~三级恒为 0，不参与判定）。 */
    public int getFuelUses() {
        return this.fuelUses;
    }

    /** 灌满一池真火熔岩时调用：把剩余次数重置成配置值（默认 10000）。 */
    public void resetFuelUses() {
        this.fuelUses = this.tier >= 4 ? com.godsmith.config.GodsmithConfig.TRUEFIRE_LAVA_USES.get() : 0;
        this.setChanged();
    }

    /** 燃料源（岩浆 / 真火熔岩）是否就位。 */
    /**
     * 取走炉内已攒的整点经验，余数（0~0.99）留在炉子里等下次。
     * 取产物时由菜单调用，避免 0.9 点这种零头被四舍五入吞掉。
     */
    public int takeExperience() {
        int whole = (int) Math.floor(this.storedExperience);
        if (whole <= 0) {
            return 0;
        }
        this.storedExperience -= whole;
        this.setChanged();
        return whole;
    }

    /** 只读：当前攒了多少经验（自检用）。 */
    public float getStoredExperience() {
        return this.storedExperience;
    }

    public boolean isFueled() {
        return this.fueled;
    }

    public int getProgress() {
        return this.progress;
    }

    public int getTotalTicks() {
        return this.totalTicks;
    }

    /** 服务端每刻：推进熔炼，并把「工作中 / 空闲」写进方块状态（决定正面贴图）。 */
    public void serverTick() {
        this.advancedThisTick = false;
        tickSmelt();
        Level level = this.level;
        if (level != null) {
            // 只有「这一刻真的推进了进度」才算工作中。被卡住的情况（没原料 / 没燃料 /
            // 产物满 / 催化剂放错）一律算空闲：正面贴图熄掉，玩家一眼就知道炉子停了。
            MaterialFurnaceCoreBlock.setActive(level, this.worldPosition, this.advancedThisTick);
        }
    }

    private void tickSmelt() {
        Level level = this.level;
        if (level == null || level.isClientSide() || this.tier <= 0) {
            return;
        }
        // 每 20 刻重算一次燃料源状态：结构可能被拆、岩浆可能被抽走
        if (level.getGameTime() % 20L == 0L) {
            boolean nowFueled = FurnaceStructure.hasFuel(level, this.worldPosition, this.tier);
            if (nowFueled != this.fueled) {
                this.fueled = nowFueled;
                this.setChanged();
            }
        }
        // 四级是一池真火熔岩烧 10000 件：烧完就不动了（fueled 也跟着变 false，界面箭头熄灭）
        if (this.tier >= 4 && this.fuelUses <= 0 && this.fueled) {
            this.fueled = false;
            this.setChanged();
        }
        ItemStack input = this.items.get(SLOT_INPUT);
        if (input.isEmpty()) {
            this.progress = 0;
            return;
        }
        Optional<RecipeHolder<MaterialFurnaceRecipe>> found = findRecipe(input);
        if (found.isEmpty()) {
            this.progress = 0;
            return;
        }
        MaterialFurnaceRecipe recipe = found.get().value();
        if (recipe.tier() > this.tier) {
            this.progress = 0;
            return;
        }
        this.totalTicks = Math.max(1, recipe.ticks());

        // 一次炼一整组：投进去多少（最多 64）这一炉就处理多少，
        // 周期仍按配方 ticks 算 —— 材料熔炉的定位是「后期量产」，逐件 200 刻没人受得了
        // input_count：有的金属「2 个粗矿才出 1 锭」（铅/钛/钨/铂 2:1、铱 3:1），
        // 所以这里先按「原料数 / 每个成品要几个」算能出几件，不能直接用 input.getCount()
        int perCraft = Math.max(1, recipe.inputCount());
        int batch = Math.min(input.getCount() / perCraft, MAX_BATCH);
        if (batch <= 0) {
            this.progress = 0; // 原料还不够做一件：停在原地，不消耗
            return;
        }
        ItemStack catalyst = this.items.get(SLOT_CATALYST);
        if (recipe.needsCatalyst()) {
            if (!recipe.testCatalyst(catalyst)) {
                this.progress = 0; // 催化剂没放/放错：不推进，也不消耗
                return;
            }
            // 催化剂按「每产出 1 个消耗 1 个」算，同时限制这一批的产量
            batch = Math.min(batch, catalyst.getCount());
        }
        ItemStack output = this.items.get(SLOT_OUTPUT);
        if (!canAcceptBatch(output, recipe.result(), batch)) {
            return; // 产物装不下就停下来，进度不清零
        }

        this.progress++;
        this.advancedThisTick = true; // 本刻确实在烧：正面贴图用「炉火」那张
        if (this.progress < this.totalTicks) {
            return;
        }
        this.progress = 0;
        // 实际消耗的原料个数（2:1 的配方消耗 batch×2 个）；经验按「消耗了几个原料」算，与原版一致
        int consumed = batch * perCraft;
        // 经验必须在 input.shrink 之前算：查原版熔炼配方要拿「原料本身」，
        // 先扣数量的话拿到的是空栈，永远查不到 → 悄悄退回配方里的 0.1，看起来就像「经验被吞了」
        double perItem = this.vanillaExperience(input, recipe);
        // 经验 = 原版同种原料的熔炼经验 × 消耗数量 × 炉级
        // （一级炉和原版一致，二级 ×2、三级 ×3、四级 ×4；原版查不到才退回配方里写的 experience）
        this.storedExperience += (float) (perItem * consumed * Math.max(1, this.tier));
        Godsmith.LOGGER.info("[熔炉经验] 原料={} 每份={} 消耗数量={} 产出={} 炉级={} → 本次+{}",
                input.getHoverName().getString(), perItem, consumed, batch, this.tier,
                (float) (perItem * consumed * Math.max(1, this.tier)));
        // 回炉有概率出货失败 → 变成炉渣（坯与添加剂一起消失，只留炉渣；用户 2026-12-05 定的口径）
        // 匹配的添加剂能压低失败率：每点共享特性 -forge.refineAdditiveBonus%
        ItemStack made = recipe.result().copy();
        boolean slagged = false;
        if (recipe.isRefine()) {
            int chance = com.godsmith.config.GodsmithConfig.SLAG_CHANCE.get();
            int shared = com.godsmith.smith.MaterialQualityTable.sharedTraits(input, catalyst,
                this.level instanceof net.minecraft.server.level.ServerLevel sl ? sl.registryAccess() : null);
            chance -= Math.min(2, shared) * com.godsmith.config.GodsmithConfig.REFINE_ADDITIVE_BONUS.get();
            chance = Math.max(0, chance);
            slagged = this.level.random.nextInt(100) < chance;
            if (slagged) {
                made = new ItemStack(com.godsmith.registry.ModItems.SLAG.get());
            }
            Godsmith.LOGGER.info("[回炉] 原料={} 添加剂={} 共享特性={} 炉渣概率={}% 结果={}",
                    input.getHoverName().getString(),
                    catalyst.isEmpty() ? "无" : catalyst.getHoverName().getString(),
                    shared, chance, slagged ? "炉渣" : "精料");
        }
        input.shrink(consumed);
        if (recipe.needsCatalyst()) {
            catalyst.shrink(batch);
            if (catalyst.isEmpty()) {
                this.items.set(SLOT_CATALYST, ItemStack.EMPTY);
            }
        }
        if (this.tier >= 4) {
            this.fuelUses = Math.max(0, this.fuelUses - batch);
        }
        made.setCount(made.getCount() * batch);
        if (output.isEmpty()) {
            this.items.set(SLOT_OUTPUT, made);
        } else {
            output.grow(made.getCount());
        }
        this.setChanged();
        // 回炉成功时按概率附带 1 个言灵（词条强化的唯一货币，设计见 docs/内容清单.md §4.7）。
        // 为什么「掉在炉前」而不是塞产物槽：产物槽里这时正躺着回炉出来的精料，
        // 一个槽塞不了两种物品。掉出来同时解决三件事——不覆盖产物、能看见「火花里蹦出言灵」、
        // 不用处理「槽满了要不要丢」的边缘情况。
        if (recipe.isRefine() && !slagged) {
            int essenceChance = com.godsmith.config.GodsmithConfig.ESSENCE_CHANCE.get();
            boolean gotEssence = essenceChance > 0 && this.level.random.nextInt(100) < essenceChance;
            if (gotEssence && this.level instanceof ServerLevel dropLevel) {
                ItemEntity drop = new ItemEntity(dropLevel,
                        this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.2,
                        this.worldPosition.getZ() + 0.5,
                        new ItemStack(com.godsmith.registry.ModItems.WORD_SPIRIT.get()));
                drop.setDeltaMovement(0.0, 0.18, 0.0); // 轻轻蹦一下，不和精料叠在同一点
                dropLevel.addFreshEntity(drop);
                this.setChanged();
            }
            Godsmith.LOGGER.info("[回炉] 附带言灵={} 概率={}%", gotEssence, essenceChance);
        }
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FLAME,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.5, this.worldPosition.getZ() + 0.5,
                    4, 0.25, 0.1, 0.25, 0.01);
            serverLevel.playSound(null, this.worldPosition, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS,
                    0.5F, 1.0F);
        }
    }

    private Optional<RecipeHolder<MaterialFurnaceRecipe>> findRecipe(ItemStack stack) {
        return this.findRecipe(stack, this.mode);
    }

    /**
     * 按「物品 + 模式」找配方。
     * <p>
     * 不能用 {@code getRecipeFor}：它只返回**第一条**匹配的配方，而熔炼/回炉的输入可能撞车
     * （铁坯既是回炉原料，也可能被某条熔炼配方收），那样切模式就没效果了。
     * 这里自己遍历一遍，先按模式筛，再按物品匹配。
     */
    private Optional<RecipeHolder<MaterialFurnaceRecipe>> findRecipe(ItemStack stack, int wantMode) {
        if (this.level == null || stack.isEmpty()) {
            return Optional.empty();
        }
        SingleRecipeInput input = new SingleRecipeInput(stack);
        for (RecipeHolder<MaterialFurnaceRecipe> holder
                : this.level.getRecipeManager().getAllRecipesFor(com.godsmith.registry.ModRecipeTypes.MATERIAL_FURNACE.get())) {
            MaterialFurnaceRecipe recipe = holder.value();
            if (recipe.modeMatches(wantMode) && recipe.matches(input, this.level)) {
                return Optional.of(holder);
            }
        }
        return Optional.empty();
    }

    /** 批量产出时产物槽放不放得下（一次炼一组）。 */
    /**
     * 原版熔炉烧同一个东西给多少经验。
     * <p>
     * 为什么现查而不是把 0.7 写进配方：原版的 0.7（铁矿）/ 1.0（金矿）以后可能被 mojang 调整，
     * 玩家的其它模组也可能给同一原料注册不同的熔炼配方 —— 现查永远跟当前版本一致。
     * 只有原版压根没有这条熔炼时（自造材料），才退回我们的配方字段。
     */
    private double vanillaExperience(ItemStack input, MaterialFurnaceRecipe recipe) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return recipe.experience();
        }
        SingleRecipeInput probe = new SingleRecipeInput(input.copyWithCount(1));
        return serverLevel.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, probe, serverLevel)
                .map(holder -> (double) holder.value().getExperience())
                .orElse((double) recipe.experience());
    }

    private static boolean canAcceptBatch(ItemStack current, ItemStack result, int batch) {
        int amount = result.getCount() * batch;
        if (current.isEmpty()) {
            return result.getMaxStackSize() >= 1 && amount <= result.getMaxStackSize();
        }
        if (!ItemStack.isSameItemSameComponents(current, result)) {
            return false;
        }
        return current.getCount() + amount <= current.getMaxStackSize();
    }

    private static boolean canAccept(ItemStack current, ItemStack result) {
        if (current.isEmpty()) {
            return true;
        }
        if (!ItemStack.isSameItemSameComponents(current, result)) {
            return false;
        }
        return current.getCount() + result.getCount() <= current.getMaxStackSize();
    }

    /** 这个物品是不是本炉能烧的（给方块右键提示与自动投放用）。 */
    public boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && findRecipe(stack).isPresent();
    }

    /** 换个模式后还能不能烧（GUI 切模式时提示用）。 */
    public boolean acceptsInMode(ItemStack stack, int wantMode) {
        return !stack.isEmpty() && findRecipe(stack, wantMode).isPresent();
    }

    /** 方块被拆时把料吐出来。 */
    public void dropContents() {
        Level level = this.level;
        if (level == null) {
            return;
        }
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack stack = this.items.get(slot);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, this.worldPosition.getX(), this.worldPosition.getY(),
                        this.worldPosition.getZ(), stack);
                this.items.set(slot, ItemStack.EMPTY);
            }
        }
        this.setChanged();
    }

    /** 结构提示用：给玩家播报当前还差什么。 */
    public void reportStructure(Player player, Level level) {
        int detected = FurnaceStructure.detectTier(level, this.worldPosition);
        if (detected > 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component
                    .translatable("message.godsmith.furnace_formed", FurnaceStructure.describe(detected), detected)
                    .withStyle(net.minecraft.ChatFormatting.GREEN), true);
            return;
        }
        String missing = FurnaceStructure.firstMissing(level, this.worldPosition, Math.max(1, this.tier));
        player.displayClientMessage(net.minecraft.network.chat.Component
                .translatable("message.godsmith.furnace_missing", missing == null ? "-" : missing)
                .withStyle(net.minecraft.ChatFormatting.RED), true);
    }

    // ---------------- MenuProvider ----------------

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.godsmith.material_furnace");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new com.godsmith.menu.MaterialFurnaceMenu(containerId, playerInventory, this);
    }

    // ---------------- Container ----------------

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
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
        ItemStack stack = net.minecraft.world.ContainerHelper.removeItem(this.items, slot, amount);
        if (!stack.isEmpty()) {
            this.setChanged();
        }
        return stack;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = net.minecraft.world.ContainerHelper.takeItem(this.items, slot);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        this.items.set(slot, stack);
        if (stack.getCount() > this.getMaxStackSize()) {
            stack.setCount(this.getMaxStackSize());
        }
        this.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.level != null && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5,
                this.worldPosition.getZ() + 0.5) <= 64.0D;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == SLOT_OUTPUT) {
            return false; // 产物槽只出不进
        }
        if (slot == SLOT_CATALYST) {
            return true; // 催化剂种类由配方决定，这里放什么都要允许（放错只是不推进）
        }
        return this.accepts(stack);
    }

    @Override
    public void clearContent() {
        this.items.clear();
        this.setChanged();
    }

    // ---------------- 存档 ----------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Tier", this.tier);
        tag.putInt("Progress", this.progress);
        tag.putInt("TotalTicks", this.totalTicks);
        tag.putFloat("StoredExperience", this.storedExperience);
        tag.putInt("Mode", this.mode);
        tag.putInt("BuildTier", this.buildTier);
        tag.putInt("FuelUses", this.fuelUses);
        net.minecraft.world.ContainerHelper.saveAllItems(tag, this.items, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.tier = tag.getInt("Tier");
        this.progress = tag.getInt("Progress");
        this.totalTicks = tag.contains("TotalTicks") ? tag.getInt("TotalTicks") : MaterialFurnaceRecipe.DEFAULT_TICKS;
        this.storedExperience = tag.getFloat("StoredExperience");
        this.mode = tag.getInt("Mode");
        this.buildTier = tag.getInt("BuildTier");
        this.fuelUses = tag.getInt("FuelUses");
        this.items.clear();
        net.minecraft.world.ContainerHelper.loadAllItems(tag, this.items, registries);
    }
}
