package com.godsmith.block;

import com.godsmith.menu.MaterialFurnaceMenu;
import com.godsmith.registry.ModBlocks;
import com.godsmith.registry.ModItems;
import com.godsmith.smith.FurnaceStructure;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.item.BlockItem;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 模块：方块 —— 材料熔炉核心。
 *
 * <p>交互设计（**右键核心就能把整台炉子搭起来**，不需要玩家自己数格子）：
 * <ol>
 *   <li>手持**某一级的外壳方块**右键：先按材料判定「要搭几级」（耐火砖→二级、玄石砖→三级…），
 *       再在「下一个缺口」补一格并消耗手里那块；</li>
 *   <li>手持**铁栏杆**右键：补正面中层的观察窗；</li>
 *   <li>手持**燃料桶**右键：把整块燃料池灌满（一~三级岩浆、四级真火熔岩），一桶灌满一池；</li>
 *   <li>结构齐了自动成型（tier 写进 blockstate），此时空手右键 = 打开 GUI；</li>
 *   <li>潜行 + 空手 = 重新检测结构（拆过/被炸过之后用）。</li>
 * </ol>
 *
 * <p>「手持材料就知道搭几级」是 2026-12-06 定下的口径：四级是**每级重新建造**，
 * 外壳材料与燃料池大小都不同，与其让玩家在界面里选等级，不如让手里的砖头说话。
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
    /**
     * 工作状态：true = 正在熔炼（正面用「炉火通明」的贴图），false = 空闲（正面用熄灭的贴图）。
     * <p>
     * 为什么要单独一个方块状态，而不是让客户端自己算进度：贴图属于模型，模型只能由
     * blockstate 选；界面上的进度条到不了世界里的方块。所以服务端每刻把「这一刻有没有推进」
     * 写进这个属性，客户端只管按变体画图。状态只有两个值，同步量可以忽略。
     */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public static final MapCodec<MaterialFurnaceCoreBlock> CODEC =
            simpleCodec(MaterialFurnaceCoreBlock::new);

    public MaterialFurnaceCoreBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(TIER, 0)
                .setValue(ACTIVE, Boolean.FALSE));
    }

    @Override
    public MapCodec<MaterialFurnaceCoreBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TIER, ACTIVE);
    }

    /**
     * 把「工作中 / 空闲」写进方块状态（只有变化时才写）。
     * <p>
     * 用 {@link Block#UPDATE_CLIENTS} 而不是默认的三参 {@code setBlock}：这里只是换一张正面贴图，
     * 不需要惊动六个邻居去做形状更新 —— 熔炉每秒都可能翻转一次，邻居更新纯属浪费。
     *
     * @return 状态是否真的变了（给自检打日志用）
     */
    public static boolean setActive(Level level, BlockPos pos, boolean active) {
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(ACTIVE) || state.getValue(ACTIVE) == active) {
            return false;
        }
        level.setBlock(pos, state.setValue(ACTIVE, active), Block.UPDATE_CLIENTS);
        return true;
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

        // ① 手持某一级的外壳方块 → 记住「要搭几级」并补一格
        //    已经登记过目标等级时，换别的等级的材料一律拒绝：
        //    否则第二次右键会把目标等级改掉，一格一级地互相覆盖，最后谁也没搭完。
        int heldTier = tierOfCasingItem(stack);
        if (heldTier > 0) {
            int wanted = furnace.getBuildTier();
            if (wanted > 0 && wanted != heldTier) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_wrong_casing",
                        FurnaceStructure.describe(wanted)).withStyle(ChatFormatting.RED), true);
                return ItemInteractionResult.SUCCESS;
            }
            furnace.setBuildTier(heldTier);
            return placeNext(level, pos, player, stack, furnace, heldTier)
                    ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // ② 手持铁栏杆 → 补观察窗（等级沿用之前拿外壳材料定下的目标等级）
        if (stack.is(Items.IRON_BARS)) {
            int tier = resolveBuildTier(furnace, state);
            if (tier <= 0) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_pick_tier")
                        .withStyle(ChatFormatting.YELLOW), true);
                return ItemInteractionResult.SUCCESS;
            }
            return placeNext(level, pos, player, stack, furnace, tier)
                    ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // ③ 手持燃料桶 → 灌满整块燃料池（外壳没齐时会漏，先拦住）
        //    一~三级用原版岩浆桶，四级要本模组的真火熔岩桶
        if (stack.is(Items.LAVA_BUCKET) || stack.is(ModItems.TRUE_FIRE_LAVA_BUCKET.get())) {
            int tier = resolveBuildTier(furnace, state);
            return fillFuel(level, pos, player, stack, furnace, tier)
                    ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // ④ 手持原料 → 投料（满了就提示）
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

    /**
     * 手里的东西属于哪一级的外壳材料；不属于任何一级返回 0。
     * <p>
     * 这就是「拿砖头决定搭几级」的判据 —— 标签由 `tools/gen_data.py` 生成，
     * 方块体系落地后只改 JSON。
     */
    public static int tierOfCasingItem(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
            return 0;
        }
        return FurnaceStructure.tierOfCasing(blockItem.getBlock().defaultBlockState());
    }

    /** 手里的东西能不能当外壳（任意一级）。 */
    public static boolean isCasingItem(ItemStack stack) {
        return tierOfCasingItem(stack) > 0;
    }

    /** 目标等级：先看这次建造登记的目标，再看成型等级，都没有就 0（要求玩家先拿外壳材料点一下）。 */
    private static int resolveBuildTier(MaterialFurnaceCoreBlockEntity furnace, BlockState state) {
        int tier = furnace.getBuildTier();
        if (tier <= 0) {
            tier = state.getValue(TIER);
        }
        return Math.max(0, Math.min(FurnaceStructure.maxTier(), tier));
    }

    /** 在下一个缺口放一格（外壳 / 观察窗）；成功返回 true。 */
    private boolean placeNext(Level level, BlockPos core, Player player, ItemStack held,
                              MaterialFurnaceCoreBlockEntity furnace, int tier) {
        BlockPos target = FurnaceStructure.nextToBuild(level, core, tier);
        if (target == null) {
            // 还有缺口但没有可放的空格 = 被别的方块占了，得让玩家自己挖
            boolean complete = FurnaceStructure.matches(level, core, tier);
            player.displayClientMessage(Component.translatable(complete
                    ? "message.godsmith.furnace_casing_done"
                    : "message.godsmith.furnace_slot_blocked").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        Direction facing = FurnaceStructure.facingOf(level, core);

        // 缺的是燃料池：这时候放方块会把池子糊死，提示玩家去倒燃料
        for (int[] cell : FurnaceStructure.poolCells(tier)) {
            if (target.equals(FurnaceStructure.at(core, facing, cell[0], 0, cell[1]))) {
                player.displayClientMessage(Component.translatable(
                        tier >= 4 ? "message.godsmith.furnace_need_true_fire"
                                  : "message.godsmith.furnace_need_lava").withStyle(ChatFormatting.GOLD), true);
                return false;
            }
        }

        // 缺的是观察窗：只接受铁栏杆
        if (target.equals(FurnaceStructure.at(core, facing, 0,
                FurnaceStructure.windowOffset(tier).getY(), 0))) {
            if (!held.is(Items.IRON_BARS)) {
                player.displayClientMessage(Component.translatable("message.godsmith.furnace_need_bars")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            // 铁栏杆必须按邻居算出连接状态：直接放 defaultBlockState() 会是一根「不与任何方块相连」的竖条
            level.setBlock(target,
                    Block.updateFromNeighbourShapes(Blocks.IRON_BARS.defaultBlockState(), level, target),
                    Block.UPDATE_ALL);
            level.playSound(null, target, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
            if (!player.isCreative()) {
                held.shrink(1);
            }
            tryForm(level, core, player, furnace, tier);
            furnace.setChanged();
            return true;
        }

        // 外壳格：手里必须是「该级」的材料（拿一级石砖去搭二级炉会被拒绝，并说明原因）
        if (!isCasingItem(held)) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_need_casing")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (tierOfCasingItem(held) != tier) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_wrong_casing",
                    FurnaceStructure.describe(tier)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!level.getBlockState(target).canBeReplaced()) {
            return false; // 缺口被人占了（别的东西），不强行覆盖
        }
        level.setBlock(target, ((BlockItem) held.getItem()).getBlock().defaultBlockState(),
                Block.UPDATE_ALL);
        level.playSound(null, target, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        if (!player.isCreative()) {
            held.shrink(1);
        }
        // 每补一格都试一次成型：补齐最后一格的瞬间就亮起来
        tryForm(level, core, player, furnace, tier);
        furnace.setChanged();
        return true;
    }

    /** 灌燃料：外壳 + 观察窗必须已经齐全，否则流体会烧到玩家。一桶灌满整块池子。 */
    private boolean fillFuel(Level level, BlockPos core, Player player, ItemStack held,
                             MaterialFurnaceCoreBlockEntity furnace, int tier) {
        if (tier <= 0) {
            player.displayClientMessage(Component.translatable("message.godsmith.furnace_pick_tier")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        String missing = FurnaceStructure.firstMissing(level, core, tier);
        if (missing != null && (missing.startsWith("外壳") || missing.startsWith("铁栏杆"))) {
            // 外壳或观察窗还没齐：燃料会顺着缺口流出去，先拦住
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
        Direction facing = FurnaceStructure.facingOf(level, core);
        if (FurnaceStructure.hasFuel(level, core, tier)) {
            return false; // 池子已经灌满了
        }
        BlockState fuelState = trueFire
                ? ModBlocks.TRUE_FIRE_LAVA_BLOCK.get().defaultBlockState()
                : Blocks.LAVA.defaultBlockState();
        for (int[] cell : FurnaceStructure.poolCells(tier)) {
            BlockPos pos = FurnaceStructure.at(core, facing, cell[0], 0, cell[1]);
            if (!FurnaceStructure.isFuelBlock(level.getBlockState(pos), tier)) {
                level.setBlock(pos, fuelState, Block.UPDATE_ALL);
            }
        }
        level.playSound(null, core, trueFire ? SoundEvents.FIRECHARGE_USE : SoundEvents.BUCKET_EMPTY_LAVA,
                SoundSource.BLOCKS, 1.0F, 1.0F);
        if (!player.isCreative()) {
            held.shrink(1);
            ItemStack empty = new ItemStack(Items.BUCKET);
            if (!player.getInventory().add(empty)) {
                player.drop(empty, false);
            }
        }
        // 四级是一池真火熔岩烧 10000 件：灌满就重置计数
        if (tier >= 4) {
            furnace.resetFuelUses();
        }
        tryForm(level, core, player, furnace, tier);
        return true;
    }

    /** 检查这一级是否已搭好；搭好就写 blockstate、发粒子、播报。 */
    private void tryForm(Level level, BlockPos core, Player player,
                         MaterialFurnaceCoreBlockEntity furnace, int tier) {
        if (tier <= 0 || !FurnaceStructure.matches(level, core, tier)) {
            return;
        }
        BlockState state = level.getBlockState(core);
        if (state.getValue(TIER) == tier) {
            furnace.setTier(tier);
            return;
        }
        level.setBlock(core, state.setValue(TIER, tier), Block.UPDATE_ALL);
        furnace.setTier(tier);
        if (tier >= 4) {
            furnace.resetFuelUses();
        }
        level.playSound(null, core, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.9F, 0.7F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.LAVA, core.getX() + 0.5, core.getY() + 1.2, core.getZ() + 0.5,
                    16, 0.4, 0.3, 0.4, 0.02);
        }
        player.displayClientMessage(Component.translatable("message.godsmith.furnace_formed",
                FurnaceStructure.describe(tier), tier).withStyle(ChatFormatting.GREEN), false);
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
                int tier = Math.max(1, Math.max(state.getValue(TIER), furnace.getBuildTier()));
                String missing = FurnaceStructure.firstMissing(level, pos, tier);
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
            int target = Math.max(1, furnace.getBuildTier());
            String missing = FurnaceStructure.firstMissing(level, pos, target);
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
                Direction.UP, pos, false);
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
