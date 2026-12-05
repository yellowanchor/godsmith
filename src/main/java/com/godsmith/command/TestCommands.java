package com.godsmith.command;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import com.godsmith.client.ClientReloader;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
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
                                .executes(context -> reload(context.getSource()))));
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
}
