package com.godsmith.command;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import com.godsmith.client.ClientReloader;
import com.godsmith.test.TestMode;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

/**
 * 测试模式专用命令树 {@code /gs ...}（只有 {@link com.godsmith.test.TestMode} 开启时才注册）。
 * <p>
 * 目前只有一条：{@code /gs reload} —— 在游戏里热重载，省掉改资源就要重启客户端的时间。
 * <p>
 * 它做两件事：
 * <ol>
 *   <li><b>服务端</b>：重载数据包（配方、标签、词条 JSON、战利品表…），
 *       然后按新的注册表把所有玩家背包里的装备属性重算一遍（否则词条改了但数值还是旧的）；</li>
 *   <li><b>客户端</b>（仅单人/客户端有渲染时）：重载资源包，等价 F3+T——
 *       贴图、模型、语言文件立刻生效。</li>
 * </ol>
 * 注意：改 Java 代码不在热重载范围内，仍然要重启游戏。
 */
public final class TestCommands {

    private TestCommands() {
    }

    /** 把 /gs 挂到命令分发器上（由 GodsmithCommands 调用）。 */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("gs")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("reload")
                                .executes(context -> reload(context.getSource())))
                        .then(Commands.literal("selftest")
                                .then(Commands.literal("on")
                                        .executes(context -> toggleSelfTest(context.getSource(), true)))
                                .then(Commands.literal("off")
                                        .executes(context -> toggleSelfTest(context.getSource(), false))))
                        .then(Commands.literal("test")
                                .then(Commands.literal("setup")
                                        .executes(context -> testSetup(context.getSource())))
                                .then(Commands.literal("reset")
                                        .executes(context -> testReset(context.getSource())))));
    }

    /**
     * 开关「进游戏自动跑自检」。
     * <p>
     * 默认关闭：那些自检会切生存、穿脱装备、扣血、改方块、留测试炉，
     * 正常玩的时候不该自己跑。想看证据时在游戏里手动打开。
     */
    private static int toggleSelfTest(CommandSourceStack source, boolean on) {
        TestMode.setAutoSelfTest(on);
        source.sendSuccess(() -> Component.literal(
                on ? "[Godsmith] 自动自检已开启（重新进世界后仍会按刻度跑）"
                   : "[Godsmith] 自动自检已关闭"), false);
        return 1;
    }

    /**
     * 执行热重载。
     * <p>
     * 顺序很重要：先等服务端数据包重载完成，再重算属性，最后才动客户端资源；
     * 反过来会出现「客户端已经换了贴图，但服务端还在读旧词条」的错位帧。
     */
    private static int reload(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        ServerPlayer player = source.getPlayer(); // 控制台/RCON 调用时为 null

        Godsmith.LOGGER.info("[test] /gs reload：开始重载数据包");
        source.sendSuccess(() -> Component.translatable("message.godsmith.reload_started"), false);

        server.reloadResources(server.getPackRepository().getSelectedIds())
                .thenRun(() -> server.execute(() -> afterDataReload(server, player)))
                .exceptionally(throwable -> {
                    Godsmith.LOGGER.error("[test] 数据包重载失败", throwable);
                    server.execute(() -> {
                        Component msg = Component.translatable("message.godsmith.reload_failed",
                                String.valueOf(throwable.getMessage()));
                        if (player != null) {
                            player.sendSystemMessage(msg);
                        } else {
                            server.getPlayerList().broadcastSystemMessage(msg, false);
                        }
                    });
                    return null;
                });

        return Command.SINGLE_SUCCESS;
    }

    /** 数据包换完之后：刷新玩家手上的装备属性 + 触发客户端资源重载。 */
    private static void afterDataReload(MinecraftServer server, ServerPlayer player) {
        int refreshed = refreshAllInventories(server);

        if (FMLEnvironment.dist == Dist.CLIENT && !server.isDedicatedServer()) {
            try {
                ClientReloader.requestResourceReload();
            } catch (Throwable t) {
                Godsmith.LOGGER.warn("[test] 客户端资源重载请求失败：{}", t.toString());
            }
        }

        Godsmith.LOGGER.info("[test] 重载完成：刷新了 {} 个物品的属性", refreshed);
        Component msg = Component.translatable("message.godsmith.reload_done", refreshed);
        if (player != null && player.connection != null) {
            player.sendSystemMessage(msg);
        } else {
            server.getPlayerList().broadcastSystemMessage(msg, false);
        }
    }

    /**
     * 把所有在线玩家背包里的装备按「新词条注册表」重算属性。
     * <p>
     * 为什么必须做：词条数值存在 {@code godsmith:base_attributes} 快照 + 修饰符里，
     * 数据包重载只换了 {@code Affix} 定义，已经附着在物品上的修饰符不会自动变。
     */
    private static int refreshAllInventories(MinecraftServer server) {
        int count = 0;
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            List<ItemStack> containers = new java.util.ArrayList<>();
            containers.addAll(target.getInventory().items);
            containers.addAll(target.getInventory().armor);
            containers.addAll(target.getInventory().offhand);
            containers.add(target.containerMenu.getCarried());
            for (ItemStack stack : containers) {
                if (stack.isEmpty()) {
                    continue;
                }
                if (AffixManager.getRefinement(stack) <= 0 && AffixManager.getAffixes(stack).isEmpty()) {
                    continue;
                }
                AffixManager.refreshAttributes(stack, server.registryAccess());
                count++;
            }
            target.containerMenu.broadcastChanges();
            target.getInventory().setChanged();
        }
        return count;
    }

    /** 测试假人的实体 id（装了 MmmMmmMmmMmm 才有）。 */
    private static final ResourceLocation TARGET_DUMMY = ResourceLocation.parse("dummmmmmy:target_dummy");

    /**
     * {@code /gs test setup}：一键把「测强化台 / 测锻造台 / 测词条」要用的东西全给到玩家，
     * 并在面前放一个假人（没装 MmmMmmMmmMmm 就跳过，不报错）。
     */
    private static int testSetup(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int given = 0;

        // 两件不同部位、不同等级的成品：直接能看到「+N」与词条行
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        AffixManager.addAffix(sword, Godsmith.id("sharp"));
        AffixManager.addAffix(sword, Godsmith.id("swift"));
        AffixManager.setRefinement(sword, 2);
        AffixManager.refreshAttributes(sword, player.level().registryAccess());
        given += give(player, sword);

        ItemStack chestplate = new ItemStack(Items.NETHERITE_CHESTPLATE);
        AffixManager.addAffix(chestplate, Godsmith.id("warding"));
        AffixManager.addAffix(chestplate, Godsmith.id("toughness"));
        AffixManager.setRefinement(chestplate, 3);
        AffixManager.refreshAttributes(chestplate, player.level().registryAccess());
        given += give(player, chestplate);

        // 消耗品与工具：强化石、护符、锻造模板、强化台、锻造锤
        given += give(player, new ItemStack(com.godsmith.registry.ModItems.STONE_COMMON.get(), 32));
        given += give(player, new ItemStack(com.godsmith.registry.ModItems.PROTECTION_CHARM.get(), 4));
        given += give(player, new ItemStack(com.godsmith.registry.ModItems.AFFIX_TEMPLATE.get(), 8));
        given += give(player, new ItemStack(com.godsmith.registry.ModBlocks.ENHANCEMENT_TABLE.get().asItem(), 1));
        given += give(player, new ItemStack(com.godsmith.registry.ModItems.FORGING_HAMMER.get(), 1));

        boolean dummy = spawnDummy(player);
        int total = given;
        Godsmith.LOGGER.info("[test] /gs test setup：给了 {} 件物品，假人={}", total, dummy);
        source.sendSuccess(() -> Component.translatable(dummy
                ? "command.godsmith.test_setup"
                : "command.godsmith.test_setup_nodummy", total), false);
        return Command.SINGLE_SUCCESS;
    }

    /**
     * {@code /gs test reset}：清掉背包里的神匠物品、并清掉周围的测试假人，
     * 方便反复跑同一套测试而不被上一轮的残留干扰。
     */
    private static int testReset(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int removedItems = 0;
        for (List<ItemStack> container : List.of(player.getInventory().items, player.getInventory().armor, player.getInventory().offhand)) {
            for (ItemStack stack : container) {
                if (!stack.isEmpty() && isGodsmithItem(stack)) {
                    stack.setCount(0);
                    removedItems++;
                }
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (!carried.isEmpty() && isGodsmithItem(carried)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            removedItems++;
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();

        int removedDummies = 0;
        for (Entity entity : player.level().getEntitiesOfClass(Entity.class, player.getBoundingBox().inflate(48.0))) {
            if (entity.getType().builtInRegistryHolder().key().location().equals(TARGET_DUMMY)) {
                entity.discard();
                removedDummies++;
            }
        }

        Godsmith.LOGGER.info("[test] /gs test reset：清掉 {} 件物品、{} 个假人", removedItems, removedDummies);
        int items = removedItems;
        int dummies = removedDummies;
        source.sendSuccess(() -> Component.translatable("command.godsmith.test_reset", items, dummies), false);
        return Command.SINGLE_SUCCESS;
    }

    /** 物品的命名空间是不是 godsmith（用于 reset 时清理）。 */
    private static boolean isGodsmithItem(ItemStack stack) {
        return stack.getItem().builtInRegistryHolder().key().location().getNamespace().equals(Godsmith.MODID);
    }

    /** 把物品塞进背包，塞不下就掉在脚下。 */
    private static int give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        return 1;
    }

    /** 在玩家正前方 3 格放一个假人；没装对应模组就返回 false。 */
    private static boolean spawnDummy(ServerPlayer player) {
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(TARGET_DUMMY)) {
            return false;
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(TARGET_DUMMY);
        Entity entity = type.create(player.level());
        if (entity == null) {
            return false;
        }
        var pos = player.position();
        var look = player.getLookAngle();
        entity.moveTo(pos.x + look.x * 3.0, pos.y, pos.z + look.z * 3.0, player.getYRot(), 0.0F);
        return player.level().addFreshEntity(entity);
    }
}
