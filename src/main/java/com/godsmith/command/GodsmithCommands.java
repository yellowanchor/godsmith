package com.godsmith.command;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixManager;
import com.godsmith.registry.ModItems;
import com.godsmith.smith.SetBonusService;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
/** 注册 /godsmith 命令树：test（自检）、give（发测试装备）。 */
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("godsmith")
                        .then(Commands.literal("test")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> selfTest(context.getSource())))
                        .then(Commands.literal("give")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> giveTestItem(context.getSource())))
                        // 发锻造锤：每个玩家一生一把，等级用参数选（0=初级 … 6=神级）
                        .then(Commands.literal("hammer")
                                .requires(source -> source.hasPermission(0))
                                .executes(context -> giveHammer(context.getSource(), 0, -1))
                                .then(Commands.argument("tier", IntegerArgumentType.integer(0, 6))
                                        .executes(context -> giveHammer(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "tier"), -1))
                                        // 外形：0 方头战锤 / 1 圆头锤 / 2 巨锤
                                        .then(Commands.argument("style", IntegerArgumentType.integer(0, 2))
                                                .executes(context -> giveHammer(context.getSource(),
                                                        IntegerArgumentType.getInteger(context, "tier"),
                                                        IntegerArgumentType.getInteger(context, "style"))))))
                        // 只换外形（不换档位），用于已有锤子
                        .then(Commands.literal("style")
                                .requires(source -> source.hasPermission(0))
                                .then(Commands.argument("style", IntegerArgumentType.integer(0, 2))
                                        .executes(context -> setHammerStyle(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "style")))))
                        // 外观主题（A 方案预设库）：0-7 选配色，auto 回到跟随档位
                        .then(Commands.literal("theme")
                                .requires(source -> source.hasPermission(0))
                                .then(Commands.literal("auto")
                                        .executes(context -> setHammerTheme(context.getSource(), -1)))
                                .then(Commands.argument("theme", IntegerArgumentType.integer(0, 7))
                                        .executes(context -> setHammerTheme(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "theme")))))
                        // 套装共鸣：自动穿上四件匠心护甲 + 手持匠心·山岳，立刻自检一次
                        .then(Commands.literal("masterwork")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> tryMasterwork(context.getSource())))
                        // 打印当前共鸣状态（等级 / 飞行 / 药水 / 最大生命）
                        .then(Commands.literal("setbonus")
                                .requires(source -> source.hasPermission(0))
                                .executes(context -> reportSetBonus(context.getSource())))
                        // 世界生成自检：强制生成一块「新区域」并统计 24 种矿各生成多少
                        .then(Commands.literal("worldgen")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> scanWorldgen(context.getSource(), 4))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 12))
                                        .executes(context -> scanWorldgen(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "radius")))))
                        // 清理自检遗留：把周围 32 格内所有材料熔炉核心连同外壳清成空气。
                        // 自检从 2026-12-06 起会自己收尾，这条命令是给「已经留下的旧存档」用的。
                        .then(Commands.literal("cleanup")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> cleanupTestLeftovers(context.getSource()))));

        // 测试模式才注册 /gs（热重载等开发期命令）；正式环境里这条命令不存在。
        if (com.godsmith.test.TestMode.isEnabled()) {
            TestCommands.register(event.getDispatcher());
        }
    }

    /** 锻造锤：走 {@code SmithService.grantHammer}，保证「一生一把」的规则不被绕过。 */
    private static int giveHammer(CommandSourceStack source, int tierIndex, int style) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        boolean granted = com.godsmith.smith.SmithService.grantHammer(
                player, com.godsmith.item.HammerTier.byIndex(tierIndex));
        if (granted && style >= 0) {
            applyStyleToOwnedHammer(player, style);
        }
        return granted ? Command.SINGLE_SUCCESS : 0;
    }

    /** 只换外形：在背包里找到自己的锤子改 custom_model_data。 */
    private static int setHammerStyle(CommandSourceStack source, int style) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return applyStyleToOwnedHammer(player, style) ? Command.SINGLE_SUCCESS : 0;
    }

    /** 换外观主题：-1 = 跟随档位。 */
    private static int setHammerTheme(CommandSourceStack source, int theme) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int changed = 0;
        for (net.minecraft.world.item.ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof com.godsmith.item.ForgingHammerItem) {
                com.godsmith.item.ForgingHammerItem.setTheme(stack, theme);
                changed++;
            }
        }
        if (changed == 0) {
            player.displayClientMessage(
                    Component.translatable("message.godsmith.no_hammer").withStyle(net.minecraft.ChatFormatting.RED), true);
            return 0;
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(
                Component.translatable("message.godsmith.theme_changed",
                        Component.translatable(theme < 0
                                ? "hammer_theme.godsmith.auto"
                                : "hammer_theme.godsmith." + theme))
                        .withStyle(net.minecraft.ChatFormatting.GOLD), false);
        return Command.SINGLE_SUCCESS;
    }

    private static boolean applyStyleToOwnedHammer(ServerPlayer player, int style) {
        int changed = 0;
        for (net.minecraft.world.item.ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof com.godsmith.item.ForgingHammerItem) {
                com.godsmith.item.ForgingHammerItem.setStyle(stack, style);
                changed++;
            }
        }
        if (changed == 0) {
            player.displayClientMessage(
                    Component.translatable("message.godsmith.no_hammer").withStyle(net.minecraft.ChatFormatting.RED), true);
            return false;
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(
                Component.translatable("message.godsmith.style_changed",
                        Component.translatable("hammer_style.godsmith." + Math.max(0, Math.min(2, style))))
                        .withStyle(net.minecraft.ChatFormatting.GOLD), false);
        return true;
    }

    /**
     * 开发期取物：直接拿到一把「锋利 + 迅捷，强化 +2」的下界合金剑。
     * <p>
     * 用户手测词条/强化效果时不用靠随机概率碰运气，一条命令就能看到最终长什么样。
     */
    private static int giveTestItem(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        AffixManager.addAffix(sword, Godsmith.id("sharp"));
        AffixManager.addAffix(sword, Godsmith.id("swift"));
        AffixManager.setRefinement(sword, 2);
        AffixManager.refreshAttributes(sword, player.level().registryAccess());
        if (!player.getInventory().add(sword)) {
            player.drop(sword, false);
        }
        player.displayClientMessage(Component.translatable("command.godsmith.give"), false);
        return Command.SINGLE_SUCCESS;
    }

/** 自检主流程：造一把剑和一件胸甲，各跑一遍「掷词条 + 强化 + 重算属性 + tooltip」。 */
    private static int selfTest(CommandSourceStack source) {
        ServerLevel level = source.getLevel();

        // 剑（weapon 类）和胸甲（armor 类）各测一遍，确认词条按 target 过滤
        testOne(source, level, new ItemStack(Items.DIAMOND_SWORD));
        testOne(source, level, new ItemStack(Items.DIAMOND_CHESTPLATE));
        // 空词条装备走「进背包自动附词条」的入口，确认能一口气掷出 1~3 条
        ItemStack fresh = new ItemStack(Items.DIAMOND_HELMET);
        boolean applied = AffixManager.applyInitialAffixes(fresh, level.registryAccess(), level.getRandom());
        source.sendSuccess(() -> Component.literal(
                "[自检] 天生词条 applied=" + applied
                        + " 词条=" + AffixManager.getAffixes(fresh)
                        + " 护甲值=" + AffixManager.getRefinement(fresh)), false);
        return Command.SINGLE_SUCCESS;
    }

/** 对单个物品跑自检，并把属性组件与 tooltip 打印到日志。 */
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

        // 模拟游戏里悬停：第一行永远是物品名，后面才是词条与强化等级
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(stack.getHoverName());
        AffixManager.appendTooltip(stack, level.registryAccess(), tooltip);
        for (Component line : tooltip) {
            String color = line.getStyle().getColor() == null
                    ? "default"
                    : String.format("#%06X", line.getStyle().getColor().getValue());
            source.sendSuccess(() -> Component.literal("[自检] tooltip: " + line.getString() + "  [" + color + "]"), false);
        }
    }

    /**
     * 套装共鸣自检：把四件匠心护甲直接穿到玩家身上、手里换成匠心·山岳，
     * 然后立刻调一次 {@link SetBonusService#refresh} 并打印结果。
     * <p>
     * 为什么要穿到身上而不是塞背包：共鸣是按「穿戴的装备」判定的，
     * 塞进背包等于没穿，测不出东西。
     */
    private static int tryMasterwork(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();

        // 四件护甲：按槽位写死，免得玩家自己拖半天
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.MASTERWORK_EVERFROST.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.MASTERWORK_EMBERHEART.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.MASTERWORK_EARTHROOT.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.MASTERWORK_WINDSTRIDE.get()));
        // 武器：放主手（第二档共鸣的钥匙）
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.MASTERWORK_MOUNTAIN.get()));

        // 命令里手动跑一次，界面立刻就该有变化（正常是每 10 刻由 tick 事件跑）
        SetBonusService.refresh(player);

        source.sendSuccess(() -> Component.literal(
                "[套装] 已穿上四件匠心护甲 + 手持匠心·山岳，当前档位=" + SetBonusService.tierOf(player)), false);
        reportSetBonus(source);
        return Command.SINGLE_SUCCESS;
    }

    /**
     * 打印套装共鸣的实时状态：档位、最大生命、飞行能力、两项药水效果。
     * <p>
     * 这段输出就是「进游戏验证」的证据来源：它走的是玩家真实属性与能力，不是内部变量。
     */
    private static int reportSetBonus(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int tier = SetBonusService.tierOf(player);
        double maxHealth = player.getAttributeValue(Attributes.MAX_HEALTH);
        double armor = player.getAttributeValue(Attributes.ARMOR);
        String mayfly = player.getAbilities().mayfly + "/飞行中=" + player.getAbilities().flying;
        String regen = describe(player.getEffect(MobEffects.REGENERATION));
        String resistance = describe(player.getEffect(MobEffects.DAMAGE_RESISTANCE));

        source.sendSuccess(() -> Component.literal("[套装] 档位=" + tier
                + " 护甲=" + armor
                + " 最大生命=" + maxHealth
                + " mayfly=" + mayfly
                + " 生命恢复=" + regen
                + " 抗性提升=" + resistance), false);
        return Command.SINGLE_SUCCESS;
    }

    /** 把药水效果格式化成「等级/剩余刻」，没有就给 none。 */
    private static String describe(MobEffectInstance effect) {
        return effect == null ? "none" : (effect.getAmplifier() + 1) + "级/" + effect.getDuration() + "刻";
    }

    /**
     * 世界生成自检：强制生成远处区块并统计 24 种矿的出现次数。
     * <p>
     * 为什么不用 {@code /place feature}：那条命令只能证明「特征本身能放」，
     * 证明不了「biome_modifier 把特征加进了生物群系、且维度/高度写对了」。
     * 第三件事才是世界生成环节最容易静默失效的部分（JSON 路径写错游戏根本不报错）。
     */
    /**
     * 清掉自检遗留的测试熔炉。
     *
     * <p>自检会用 {@code setBlockAndUpdate} 在玩家旁边搭一座炉子；旧版本没有收尾，
     * 于是正常进游戏时会看到「凭空多出来的一级/二级熔炉」。这里按方块类型扫，
     * 找到核心就把核心周围 4 格半径内的方块清成空气（炉子最大 9×6×9，4 格足够，
     * 又不会把远处的建筑扫掉）。</p>
     */
    private static int cleanupTestLeftovers(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        int radius = 32;
        int removed = 0;
        String dimension = level.dimension().location().toString();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -16, -radius),
                center.offset(radius, 16, radius))) {
            if (!(level.getBlockState(pos).getBlock() instanceof com.godsmith.block.MaterialFurnaceCoreBlock)) {
                continue;
            }
            BlockPos core = pos.immutable();
            for (BlockPos cell : BlockPos.betweenClosed(core.offset(-4, -1, -4), core.offset(4, 5, 4))) {
                level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState());
            }
            removed++;
        }
        final int count = removed;
        source.sendSuccess(() -> Component.literal("[清理] 维度=" + dimension + " 半径=" + radius
                + " 移除测试熔炉=" + count + " 座"), false);
        com.godsmith.Godsmith.LOGGER.info("[清理] dimension={} radius={} removed={}", dimension, radius, count);
        return count;
    }

    private static int scanWorldgen(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        com.godsmith.worldgen.WorldgenScan.Result result =
                com.godsmith.worldgen.WorldgenScan.scan(level, radius);
        com.godsmith.worldgen.WorldgenScan.log("世界生成自检", result);

        int total = result.total();
        int missing = result.missingKinds();
        long chunks = result.chunks();
        source.sendSuccess(() -> Component.literal("[世界生成自检] 区块=" + chunks
                + " 矿石总数=" + total + " 缺失种类=" + missing + "（详情见日志）"), false);
        return Command.SINGLE_SUCCESS;
    }
}
