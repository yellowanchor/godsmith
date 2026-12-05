package com.godsmith.block;

import com.godsmith.menu.MaterialFurnaceMenu;
import com.godsmith.registry.ModBlocks;
import com.godsmith.registry.ModItems;
import com.godsmith.smith.FurnaceStructure;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 模块：方块 —— 材料熔炉核心。
 *
 * <p>交互设计（**右键核心就能把整台炉子搭起来**，不需要玩家自己数格子）：
 * <ol>
 *   <li>手持外壳方块（石砖 / 红砖）右键：在「下一个缺口」自动补一格，并把手里那块消耗掉；</li>
 *   <li>外壳补完后手持**岩浆桶**右键：往炉心正下方那格倒岩浆（消耗桶，还空桶）；</li>
 *   <li>结构齐了会自动成型（tier 由 blockstate 记录），此时空手右键 = 打开 GUI；</li>
 *   <li>潜行 + 空手 = 重新检测结构（拆过/被炸过之后用）。</li>
 * </ol>
 *
 * <p>为什么不做「一次性搭好」：玩家常在地形不平的地方放核心（比如山坡、矿洞），
 * 一次性把 26 格全填下去会大面积覆盖地形；逐格补更接近原版手感，也能让玩家随时停手。
 */
public class MaterialFurnaceCoreBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** 炉级：0 = 未成型，1~4 = 一级到四级。 */
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 0, 4);
    /**
     * 朝向：NORTH 面是**炉口正面**（高炉格栅 + 炉火），SOUTH 面是燃料运输口。
     * <p>
     * 玩家放下核心时朝向自己（{@code getOpposite()}），所以站在哪边放，
     * 正面就朝谁 —— 与观察窗（正面中层那格铁栏杆）的方向天然一致。
     */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public static final MapCodec<MaterialFurnaceCoreBlock> CODEC =
            simpleCodec(MaterialFurnaceCoreBlock::new);

    public MaterialFurnaceCoreBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(TIER, 0));
    }

    @Override
    public MapCodec<MaterialFurnaceCoreBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TIER);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MaterialFurnaceCoreBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null; // 熔炼只在服务端跑
        }
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (blockEntity instanceof MaterialFurnaceCoreBlockEntity furnace) {
                furnace.serverTick();
            }
        };
    }

    // ---------------- 手持物品右键 ----------------

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS; // 抬手反馈，判定都在服务端
        }

        // ① 手持外壳方块 → 自动补一格
        // 外壳方块或铁栏杆（观察窗）都走「补齐下一个缺口」这条路径
        if (isCasingItem(stack) || stack.is(Items.IRON_BARS)) {
            return placeNextCasing(level, pos, player, stack, state, furnace)
                    ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // ② 手持燃料桶 → 往燃料槽灌（外壳已齐时才允许，避免流体漏出去）
        //    一~三级用原版岩浆桶，四级要本模组的真火熔岩桶
        if (stack.is(Items.LAVA_BUCKET) || stack.is(ModItems.TRUE_FIRE_LAVA_BUCKET.get())) {
            return fillLava(level, pos, player, stack, state) ? ItemInteractionResult.SUCCESS
                    : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // ③ 手持原料 → 投料（满了就提示）
        if (furnace.accepts(stack) && furnace.getTier() > 0) {
            if (insertInput(furnace, stack, player)) {
                return ItemInteractionResult.SUCCESS;
            }
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_input_full")
                    .withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.SUCCESS;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** 手里的东西能不能当外壳：方块物品且方块本身在 #godsmith:furnace_casing 标签里。 */
    public static boolean isCasingItem(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
                && blockItem.getBlock().defaultBlockState().is(FurnaceStructure.CASING);
    }

    /** 在下一个缺口放一格外壳；成功返回 true。 */
    private boolean placeNextCasing(Level level, BlockPos core, Player player, ItemStack held,
                                    BlockState state, MaterialFurnaceCoreBlockEntity furnace) {
        // 先按当前 blockstate 的等级找缺口；未成型时按一级找
        int tier = Math.max(1, state.getValue(TIER));
        BlockPos target = FurnaceStructure.nextToBuild(level, core, tier);
        if (target == null) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_casing_done")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        // 缺的是岩浆槽：这时候放方块会把炉心糊死，提示玩家去倒岩浆
        if (target.equals(FurnaceStructure.at(core, state.getValue(FACING), 0, 0,
                FurnaceStructure.radiusOf(tier)))) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_need_lava")
                    .withStyle(ChatFormatting.GOLD), true);
            return false;
        }
        // 缺的是观察窗：只接受铁栏杆（用户布局里正面中层那格）
        if (target.equals(FurnaceStructure.at(core, state.getValue(FACING), 0,
                FurnaceStructure.windowOffset(tier).getY(), 0))) {
            if (!held.is(Items.IRON_BARS)) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_need_bars")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            // 铁栏杆必须按邻居算出连接状态：直接放 defaultBlockState() 会是一根「不与任何方块相连」的竖条，
            // 视觉上像悬在窗口里的一根柱子（用户 2026-12-05 反馈的问题）
            level.setBlock(target,
                    Block.updateFromNeighbourShapes(Blocks.IRON_BARS.defaultBlockState(), level, target),
                    Block.UPDATE_ALL);
            level.playSound(null, target, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
            if (!player.isCreative()) {
                held.shrink(1);
            }
            tryForm(level, core, player, state);
            furnace.setChanged();
            return true;
        }
        if (!isCasingItem(held)) {
            // 缺的是外壳格子，但手里拿的是别的东西（比如铁栏杆已经放完了）
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_need_casing")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (!level.getBlockState(target).canBeReplaced()) {
            return false; // 缺口被人占了（别的东西），不强行覆盖
        }
        level.setBlock(target, ((net.minecraft.world.item.BlockItem) held.getItem()).getBlock().defaultBlockState(),
                Block.UPDATE_ALL);
        level.playSound(null, target, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        if (!player.isCreative()) {
            held.shrink(1);
        }
        // 每补一格都试一次成型：补齐最后一格的瞬间就亮起来
        tryForm(level, core, player, state);
        furnace.setChanged();
        return true;
    }

    /** 灌燃料：外壳必须已经补齐，否则流体会烧到玩家。四级要真火熔岩，低级要岩浆。 */
    private boolean fillLava(Level level, BlockPos core, Player player, ItemStack held, BlockState state) {
        int tier = Math.max(1, state.getValue(TIER));
        BlockPos target = FurnaceStructure.at(core, state.getValue(FACING), 0, 0,
                FurnaceStructure.radiusOf(tier));
        String missing = FurnaceStructure.firstMissing(level, core, tier);
        if (missing != null && !missing.startsWith("岩浆")) {
            // 外壳或铁栏杆还没齐：岩浆会顺着缺口流出去，先拦住
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_need_casing")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean trueFire = held.is(ModItems.TRUE_FIRE_LAVA_BUCKET.get());
        // 四级炉只喝真火熔岩；一~三级只喝岩浆 —— 倒错了不消耗桶，直接提示
        if (trueFire != (tier >= 4)) {
            player.displayClientMessage(Component.translatable(
                    tier >= 4 ? "message.godsmith.furnace_need_true_fire"
                              : "message.godsmith.furnace_need_lava").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (FurnaceStructure.isFuelBlock(level.getBlockState(target), tier)) {
            return false;
        }
        BlockState fuelState = trueFire
                ? ModBlocks.TRUE_FIRE_LAVA_BLOCK.get().defaultBlockState()
                : Blocks.LAVA.defaultBlockState();
        level.setBlock(target, fuelState, Block.UPDATE_ALL);
        level.playSound(null, target, trueFire ? SoundEvents.FIRECHARGE_USE : SoundEvents.BUCKET_EMPTY_LAVA,
                SoundSource.BLOCKS, 1.0F, 1.0F);
        if (!player.isCreative()) {
            held.shrink(1);
            ItemStack empty = new ItemStack(Items.BUCKET);
            if (!player.getInventory().add(empty)) {
                player.drop(empty, false);
            }
        }
        tryForm(level, core, player, state);
        return true;
    }

    /** 检查一次结构，成型就写 blockstate、发粒子、播报等级。 */
    private void tryForm(Level level, BlockPos core, Player player, BlockState state) {
        int detected = FurnaceStructure.detectTier(level, core);
        int current = state.getValue(TIER);
        if (detected <= 0 || detected == current) {
            return;
        }
        level.setBlock(core, state.setValue(TIER, detected), Block.UPDATE_ALL);
        if (level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            furnace.setTier(detected);
        }
        level.playSound(null, core, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.9F, 0.7F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.LAVA, core.getX() + 0.5, core.getY() + 1.2, core.getZ() + 0.5,
                    16, 0.4, 0.3, 0.4, 0.02);
        }
        player.displayClientMessage(Component.translatable("message.godsmith.furnace_formed",
                FurnaceStructure.describe(detected), detected).withStyle(ChatFormatting.GREEN), false);
    }

    /** 投料：空槽直接放，同物品且没满就叠加。 */
    private boolean insertInput(MaterialFurnaceCoreBlockEntity furnace, ItemStack held, Player player) {
        ItemStack current = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT);
        if (current.isEmpty()) {
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, held.copy());
            held.setCount(0);
            return true;
        }
        if (!ItemStack.isSameItemSameComponents(current, held)) {
            return false;
        }
        int room = current.getMaxStackSize() - current.getCount();
        if (room <= 0) {
            return false;
        }
        int moved = Math.min(room, held.getCount());
        current.grow(moved);
        held.shrink(moved);
        furnace.setChanged();
        return true;
    }

    // ---------------- 空手右键 ----------------

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        // ① 潜行 + 空手 = 重新检测结构
        if (player.isShiftKeyDown()) {
            int detected = FurnaceStructure.detectTier(level, pos);
            if (detected <= 0) {
                String missing = FurnaceStructure.firstMissing(level, pos, Math.max(1, state.getValue(TIER)));
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_missing",
                        missing == null ? "-" : missing).withStyle(ChatFormatting.RED), false);
                return InteractionResult.SUCCESS;
            }
            level.setBlock(pos, state.setValue(TIER, detected), Block.UPDATE_ALL);
            furnace.setTier(detected);
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_formed",
                    FurnaceStructure.describe(detected), detected).withStyle(ChatFormatting.GREEN), false);
            return InteractionResult.SUCCESS;
        }

        // ② 没成型：告诉玩家差什么，而不是默默没反应
        int tier = state.getValue(TIER);
        if (tier <= 0) {
            String missing = FurnaceStructure.firstMissing(level, pos, 1);
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_missing",
                    missing == null ? "-" : missing).withStyle(ChatFormatting.RED), false);
            return InteractionResult.SUCCESS;
        }

        // ③ 成型 + 空手 = 打开界面
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(furnace, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 自检专用入口：模拟「玩家手持某物品右键核心」。
     * <p>
     * {@code useItemOn} 是 protected 的，游戏里由 {@code ServerPlayerGameMode#useItemOn} 触发，
     * 测试代码拿不到；这里提供一个薄封装，保证自检走的是**和玩家完全同一条**代码路径。
     */
    public static boolean rightClickWithItem(Level level, BlockPos pos, Player player, ItemStack held) {
        BlockHitResult hit = new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        return level.getBlockState(pos).useItemOn(held, level, player, InteractionHand.MAIN_HAND, hit)
                .consumesAction();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MaterialFurnaceCoreBlockEntity furnace) {
            furnace.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * 放置时：朝向玩家（正面朝自己），tier 归零（防止把成型的核心挖下来再放变成「幽灵成型」）。
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
