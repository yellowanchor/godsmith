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
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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

    /** 第 5 锤之后延迟这么多刻再结算——正好等于落锤动画砸到台面的时刻。 */
    public static final int SETTLE_DELAY = 10;

    /** 两次锤击之间的最小间隔（刻）：1 秒。 */
    public static final int STRIKE_COOLDOWN = 20;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int hits;

    /** 上一次锤击的游戏刻，用来把锤打速率限制在 1 秒一下。 */
    private long lastStrikeTick = -100L;

    /** 等待结算的世界刻；-1 表示当前没有等待中的结算。 */
    private long pendingAt = -1L;

    public EnhancementTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENHANCEMENT_TABLE.get(), pos, state);
    }

    public ItemStack getItem(int slot) {
        return this.items.get(slot);
    }

    public void setItem(int slot, ItemStack stack) {
        this.items.set(slot, stack);
        this.sync();
    }

    public boolean isEmpty() {
        for (ItemStack stack : this.items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 保存并把内容推给客户端。
     * <p>
     * 强化台没有界面（没有菜单容器在同步），方块实体里的东西必须靠
     * 「方块更新包 + getUpdateTag」才能出现在客户端渲染器里，
     * 否则客户端这一侧永远是空的 —— 表现就是「放进去的装备看不见」。
     */
    private void sync() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    /** 客户端加入世界/收到更新包时要读到的内容。 */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        this.saveAdditional(tag, registries);
        return tag;
    }

    /** 让服务端在内容变化时主动发一个更新包给周围客户端。 */
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 当前锤击次数（渲染层用来抖一下锤子）。 */
    public int getHits() {
        return this.hits;
    }

    /** 往某一格放一个物品；强化石可以堆叠，其它格子一格只放一件。 */
    public boolean insert(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ItemStack current = this.items.get(slot);
        if (current.isEmpty()) {
            this.items.set(slot, stack.copyWithCount(1));
            this.sync();
            return true;
        }
        // 同一格只允许同种强化石继续叠上去（装备/护符只放一件）
        if (slot == SLOT_STONE && ItemStack.isSameItemSameComponents(current, stack)
                && current.getCount() < current.getMaxStackSize()) {
            current.grow(1);
            this.sync();
            return true;
        }
        return false;
    }

    /** 取走一格（给空手右键 / 潜行右键用）。 */
    public ItemStack take(int slot) {
        ItemStack stack = this.items.get(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        this.items.set(slot, ItemStack.EMPTY);
        this.sync();
        return stack;
    }

    /** 一次锤击的结果，界面/提示要靠它区分「没放东西」和「敲太快」。 */
    public enum StrikeResult {
        /** 正常敲到了（可能触发结算）。 */
        SUCCESS,
        /** 还在 1 秒冷却里。 */
        COOLDOWN,
        /** 台面上没有可强化的装备。 */
        NO_EQUIPMENT,
        /** 已经到强化上限。 */
        MAX_LEVEL,
        /** 第 5 锤敲完，正在等落锤动画落地后结算。 */
        BUSY
    }

    /**
     * 锤击一次。
     *
     * @return 敲击结果；调用方据此决定给玩家什么提示
     */
    public StrikeResult strike(ServerLevel level, Player player) {
        long now = level.getGameTime();
        // 第 5 锤落下后到结算之间是「动画蓄力期」：完全静默，既不重播动画也不提示
        if (this.pendingAt >= 0) {
            return StrikeResult.BUSY;
        }
        // 再判冷却：空台 / 满级时也要限速，否则按住右键每 4 刻就会重播一次动画
        if (now - this.lastStrikeTick < STRIKE_COOLDOWN) {
            return StrikeResult.COOLDOWN;
        }
        this.lastStrikeTick = now;

        ItemStack equipment = this.items.get(SLOT_EQUIPMENT);
        if (equipment.isEmpty() || !AffixManager.isAffixable(equipment)) {
            return StrikeResult.NO_EQUIPMENT;
        }
        if (AffixManager.getRefinement(equipment) >= AffixManager.MAX_REFINEMENT) {
            return StrikeResult.MAX_LEVEL;
        }

        this.hits++;
        this.sync();
        level.playSound(null, this.worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.9F, 1.0F);
        level.sendParticles(ParticleTypes.CRIT,
                this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.1, this.worldPosition.getZ() + 0.5,
                4, 0.2, 0.05, 0.2, 0.02);

        if (this.hits >= HITS_REQUIRED) {
            // 不立刻结算：等 SETTLE_DELAY 刻后落锤动画砸到台面时再结算，
            // 否则会出现「动画还没播完，强化结果已经出来了」。
            this.hits = 0;
            this.pendingAt = now + SETTLE_DELAY;
            this.sync();
        }
        return StrikeResult.SUCCESS;
    }

    /** 五下敲完后的结算：成功 +1 级、失败不变、按损坏率碎装备；护符可挡一次。 */
    private void evaluate(ServerLevel level, Player player, ItemStack equipment) {
        StoneTier tier = this.items.get(SLOT_STONE).getItem() instanceof ReinforcementStoneItem stone ? stone.tier() : null;
        int currentLevel = AffixManager.getRefinement(equipment);
        // 锻造师等级会加成功率、并削减损坏率（等级越高越稳）
        com.godsmith.smith.SmithRank rank = player instanceof net.minecraft.server.level.ServerPlayer sp
                ? com.godsmith.smith.SmithService.stats(sp).rank()
                : com.godsmith.smith.SmithRank.APPRENTICE;
        float chance = RefineMath.successChance(currentLevel, tier, rank.enhanceBonus());

        // 强化石不管成没成功都会被吃掉（一次强化消耗一颗）
        if (!this.items.get(SLOT_STONE).isEmpty()) {
            this.items.get(SLOT_STONE).shrink(1);
        }

        if (level.getRandom().nextFloat() < chance) {
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                com.godsmith.smith.SmithService.awardEnhance(serverPlayer, equipment, true, currentLevel);
            }
            AffixManager.setRefinement(equipment, currentLevel + 1);
            AffixManager.refreshAttributes(equipment, level.registryAccess());
            this.sync();
            notify(player, Component.translatable("message.godsmith.refine_success", currentLevel + 1));
            // 「等级升级满五」= 原版经验升级音效
            level.playSound(null, this.worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.2, this.worldPosition.getZ() + 0.5,
                    10, 0.3, 0.2, 0.3, 0.02);
            return;
        }

        // 失败：先记一次失败统计（护符保住装备也算失败一次），再判损坏
        if (player instanceof net.minecraft.server.level.ServerPlayer failedPlayer) {
            com.godsmith.smith.SmithService.awardEnhance(failedPlayer, equipment, false, currentLevel);
        }

        // 失败：先判损坏。碎裂时只播铁砧碎裂音（两个音叠在一起会被熄灭音盖掉）
        if (level.getRandom().nextFloat() < RefineMath.breakChance(currentLevel, rank.breakMultiplier())) {
            if (this.items.get(SLOT_CHARM).is(ModItems.PROTECTION_CHARM.get())) {
                this.items.get(SLOT_CHARM).shrink(1);
                this.sync();
                notify(player, Component.translatable("message.godsmith.charm_used"));
                return;
            }
            this.items.set(SLOT_EQUIPMENT, ItemStack.EMPTY);
            this.sync();
            // 装备碎掉：用「方块被破坏」的音效（石头碎裂），不是铁砧被用坏的那个
            level.playSound(null, this.worldPosition, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.2F, 0.7F);
            notify(player, Component.translatable("message.godsmith.refine_broken"));
            level.sendParticles(ParticleTypes.LARGE_SMOKE,
                    this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.1, this.worldPosition.getZ() + 0.5,
                    12, 0.2, 0.2, 0.2, 0.02);
            return;
        }
        // 没碎：才是「东西被烧掉」的熄灭音
        level.playSound(null, this.worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.9F);
        notify(player, Component.translatable("message.godsmith.refine_failed", Math.round(chance * 100.0F)));
    }

    /** 服务端每刻：等待中的结算到点就执行。 */
    public static void serverTick(Level level, BlockPos pos, BlockState state, EnhancementTableBlockEntity table) {
        if (table.pendingAt < 0 || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (serverLevel.getGameTime() < table.pendingAt) {
            return;
        }
        table.pendingAt = -1L;
        Player owner = serverLevel.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8.0, false);
        table.evaluate(serverLevel, owner, table.items.get(SLOT_EQUIPMENT));
        table.sync();
    }

    /** 结算可能没有玩家在附近（例如玩家走开了），提示要允许 player 为 null。 */
    private static void notify(Player player, Component message) {
        if (player != null) {
            player.displayClientMessage(message, true);
        }
    }

    /** 第 5 锤之后、结算之前的「蓄力期」。 */
    public boolean isBusy() {
        return this.pendingAt >= 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, this.items, registries);
        tag.putInt("Hits", this.hits);
        tag.putLong("PendingAt", this.pendingAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.clear();
        ContainerHelper.loadAllItems(tag, this.items, registries);
        this.hits = tag.getInt("Hits");
        this.pendingAt = tag.getLong("PendingAt");
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
    }
}
