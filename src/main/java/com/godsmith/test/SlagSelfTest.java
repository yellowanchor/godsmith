package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 模块：开发自检 —— 炉渣能不能「直接催熟」、食物属性是不是 10 饱食 + 三个负面效果。
 * <p>
 * 为什么要写：炉渣的卖点是「一键催熟 + 吃了难受」，
 * 光看代码不能确认 {@code BoneMealItem.applyBonemeal} 循环真的把作物推到最高阶段，
 * 也不能确认食物组件挂上了三个 MobEffect。这里在玩家脚下摆一块耕地 + 小麦，就地验证。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class SlagSelfTest {
    private SlagSelfTest() {
    }

    private static final int TICK_RUN = 280;

    private static boolean done;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() < TICK_RUN || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        done = true;
        run(server.getPlayerList().getPlayers().get(0));
    }

    private static void run(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }

        // 1) 食物属性：饱食 10、饱和度系数 0.6、三个效果
        ItemStack slag = new ItemStack(ModItems.SLAG.get());
        FoodProperties food = slag.get(DataComponents.FOOD);
        Godsmith.LOGGER.info("[炉渣自检] 食物属性 nutrition={} saturation={} effects={}",
                food == null ? "无" : food.nutrition(),
                food == null ? "无" : food.saturation(),
                food == null ? "无" : food.effects().size());

        // 2) 在玩家脚边搭一块耕地 + 一株刚种下的小麦（age=0）
        BlockPos soil = player.blockPosition().offset(3, 0, 0);
        level.setBlockAndUpdate(soil.below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(soil, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(soil.above(), Blocks.WHEAT.defaultBlockState());
        int before = cropAge(level, soil.above());

        // 3) 右键施肥：手上有 2 个炉渣，验证只消耗 1 个
        ItemStack stack = new ItemStack(ModItems.SLAG.get(), 2);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack);
        UseOnContext ctx = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(soil.above()), Direction.UP, soil.above(), false));
        var result = ModItems.SLAG.get().useOn(ctx);

        int after = cropAge(level, soil.above());
        Godsmith.LOGGER.info("[炉渣自检] 施肥 结果={} 作物年龄 {} → {} 剩余炉渣={}",
                result, before, after, player.getMainHandItem().getCount());

        // 4) 清理现场
        level.removeBlock(soil.above(), false);
        level.removeBlock(soil, false);
        level.setBlockAndUpdate(soil.below(), Blocks.STONE.defaultBlockState());
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    private static int cropAge(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        // 1.21.1 的 CropBlock#getAgeProperty() 是 protected，这里直接读 CropBlock.AGE 属性
        return state.hasProperty(CropBlock.AGE) ? state.getValue(CropBlock.AGE) : -1;
    }
}
