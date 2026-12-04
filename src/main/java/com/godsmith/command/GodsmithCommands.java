package com.godsmith.command;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import com.mojang.brigadier.Command;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 开发期自检命令：{@code /godsmith test}。
 * <p>
 * 为什么需要它：词条掷骰、强化等级、属性重算这三件事都在服务端跑，靠开客户端手动点很难稳定复现。
 * 这个命令在服务端造一把钻石剑，直接把「掷 2 条词条 + 强化到 2 级」跑一遍，
 * 再把物品属性组件和 tooltip 打印到日志，用来确认逻辑链路是通的。
 * <p>
 * 正式发布前可以删掉整个类，不影响玩法。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class GodsmithCommands {
    private GodsmithCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("godsmith")
                        .then(Commands.literal("test")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> selfTest(context.getSource()))));
    }

    private static int selfTest(CommandSourceStack source) {
        ServerLevel level = source.getLevel();

        // 剑（weapon 类）和胸甲（armor 类）各测一遍，确认词条按 target 过滤
        testOne(source, level, new ItemStack(Items.DIAMOND_SWORD));
        testOne(source, level, new ItemStack(Items.DIAMOND_CHESTPLATE));
        return Command.SINGLE_SUCCESS;
    }

    private static void testOne(CommandSourceStack source, ServerLevel level, ItemStack stack) {
        // 先掷两条词条，再强化到 2 级，最后统一重算属性
        AffixManager.rollAffixesInto(stack, level.registryAccess(), level.getRandom(), 2);
        AffixManager.setRefinement(stack, 2);
        AffixManager.refreshAttributes(stack, level.registryAccess());

        source.sendSuccess(() -> Component.literal(
                "[自检] " + stack.getItem().toString()
                        + " 强化等级=" + AffixManager.getRefinement(stack)
                        + " 词条=" + AffixManager.getAffixes(stack)), false);

        ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers == null) {
            source.sendSuccess(() -> Component.literal("[自检] 属性组件为 null（异常）"), false);
        } else {
            for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
                source.sendSuccess(() -> Component.literal("[自检] 属性 "
                        + entry.attribute().getRegisteredName()
                        + " = " + entry.modifier().amount()
                        + " (" + entry.modifier().operation() + ")"), false);
            }
        }

        List<Component> tooltip = new ArrayList<>();
        AffixManager.appendTooltip(stack, level.registryAccess(), tooltip);
        for (Component line : tooltip) {
            source.sendSuccess(() -> Component.literal("[自检] tooltip: " + line.getString()), false);
        }
    }
}
