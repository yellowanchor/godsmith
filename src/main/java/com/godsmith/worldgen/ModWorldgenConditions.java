package com.godsmith.worldgen;

import com.godsmith.Godsmith;
import com.godsmith.config.GodsmithConfig;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;

/**
 * 模块：注册「世界生成条件」{@code godsmith:tin_ore_worldgen}，并在服务端启动时打印一次兼容状态。
 * <p>
 * 为什么要注册一个自定义条件：{@code neoforge:mod_loaded} 只能表达「某个模组在不在」，
 * 表达不了「玩家在配置里把锡矿关了」——条件里读 config 才能让 {@code compat.tinOreWorldgen} 真正生效。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class ModWorldgenConditions {

    private ModWorldgenConditions() {
    }

    /** 条件序列化器注册表：键是 {@code NeoForgeRegistries.Keys.CONDITION_CODECS}。 */
    public static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Godsmith.MODID);

    public static final DeferredHolder<MapCodec<? extends ICondition>, MapCodec<TinOreCondition>> TIN_ORE =
            CONDITIONS.register("tin_ore_worldgen", () -> TinOreCondition.CODEC);

    /** 只打一次：数据包重载会重新求值条件，但日志不需要重复刷。 */
    private static boolean logged;

    /**
     * 启动日志：把「配置值 + 结论 + 检测到的外部锡来源」一并打出来。
     * 这一行就是「三层兼容」里的第三层——玩家能自己核对为什么岛上没有/有锡矿。
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (logged) {
            return;
        }
        logged = true;

        List<String> loadedTinMods = TinOreCondition.TIN_MODS.stream()
                .filter(id -> net.neoforged.fml.ModList.get().isLoaded(id))
                .toList();
        boolean willGenerate = switch (GodsmithConfig.TIN_ORE_WORLDGEN.get()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case AUTO -> loadedTinMods.isEmpty();
        };

        Godsmith.LOGGER.info("[锡矿兼容] 配置 compat.tinOreWorldgen={} 外部锡模组={} 本次生效={}",
                GodsmithConfig.TIN_ORE_WORLDGEN.get(), loadedTinMods, willGenerate);
        Godsmith.LOGGER.info("[锡矿兼容] 提醒：世界生成在**新建世界时**烘死，老存档不会补锡矿；"
                + "改配置只对新世界/新生成区块生效");

        // 顺便列一遍注册表里已有的锡锭来源，方便整合包作者判断「是不是已经有人提供了」
        BuiltInRegistries.ITEM.getTagNames()
                .filter(tag -> tag.location().getPath().equals("ingots/tin"))
                .forEach(tag -> Godsmith.LOGGER.info("[锡矿兼容] 已存在的 tin 标签：{}", tag.location()));
        ResourceLocation ourTin = ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, "tin_ingot");
        Godsmith.LOGGER.info("[锡矿兼容] 本模组锡锭={} 已注册={}",
                ourTin, BuiltInRegistries.ITEM.containsKey(ourTin));
    }
}
