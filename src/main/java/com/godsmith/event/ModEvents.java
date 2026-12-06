package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.affix.Affix;
import com.godsmith.affix.AffixManager;
import com.godsmith.registry.ModDataComponents;
import com.godsmith.menu.GodsmithSmithingMenu;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

import java.util.List;

/**
 * 玩法事件的挂载点。
 * <p>
 * 这里干三件事：
 * <ol>
 *   <li>每 10 tick 扫一遍背包：没有词条的装备自动随机附 1~3 条（天生词条）；</li>
 *   <li>同一轮扫描里把锻造台产物上的「待掷骰」结算成真词条（带成功率）；</li>
 *   <li>鼠标悬停时显示词条与强化等级。</li>
 * </ol>
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class ModEvents {
    /**
     * 兜底扫描间隔（tick）：40 tick = 2 秒。
     * <p>
     * 真正的触发点都是事件（铁砧改名走 AnvilUpdateEvent、锻造台产物走 PENDING 标记），
     * 这一轮扫描只是给「命令刷物品、其它模组塞物品」这类没有事件的途径兜底，
     * 因此没必要每 10 tick 跑一次。
     */
    private static final int SCAN_INTERVAL = 40;

    private ModEvents() {
    }

    /**
     * 把「词条」注册成一个数据包注册表。
     * <p>
     * 不做这一步的话 data/godsmith/affix/*.json 不会被读取——1.21 的数据驱动注册表必须在这里显式登记。
     * 第三个参数是网络同步用的 Codec，客户端要靠它拿到同款词条表。
     */
    @SubscribeEvent
    public static void onNewDataPackRegistry(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(AffixManager.REGISTRY_KEY, Affix.CODEC, Affix.CODEC);
        // 材料档案：data/godsmith/godsmith/material/*.json（双层命名空间）
        event.dataPackRegistry(com.godsmith.material.MaterialProfiles.REGISTRY_KEY,
                com.godsmith.material.MaterialProfile.CODEC, com.godsmith.material.MaterialProfile.CODEC);
    }

    /** 服务器起来时打一行日志，方便确认词条表真的读到了。 */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        var lookup = event.getServer().registryAccess().lookup(AffixManager.REGISTRY_KEY);
        long count = lookup.map(registry -> registry.listElements().count()).orElse(0L);
        Godsmith.LOGGER.info("已加载 {} 条词条", count);
    }

    /**
     * 定期扫描玩家身上的物品。
     * <p>
     * 两件事共用一次遍历：先结算锻造台的待掷骰标记，再给「还没有词条」的装备附上天生词条。
     * 之所以按 tick 扫描而不是监听合成事件：物品来源太多（工作台、箱子、怪物掉落、/give），
     * 统一按「进了背包就算数」处理最省心，也正好符合需求。
     */
    /**
     * 铁砧改名：原版只把 CUSTOM_NAME 换成新名字，会把「 +N」和等级色一起冲掉。
     * <p>
     * AnvilUpdateEvent 在「算出输出格物品」时触发，我们在把输出交出去之前就修好：
     * 把去掉「 +N」的新名字写进 base_name，再重新套上后缀与颜色。
     * 这样玩家一拿出铁砧就是「新名字 +N」，完全不需要轮询背包。
     */
    @SubscribeEvent
    public static void onAnvilUpdate(net.neoforged.neoforge.event.AnvilUpdateEvent event) {
        ItemStack output = event.getOutput();
        if (output.isEmpty() || !output.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            return;
        }
        AffixManager.syncBaseName(output);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % SCAN_INTERVAL != 0) {
            return;
        }
        boolean changed = process(player.getInventory().items, player);
        changed |= process(player.getInventory().armor, player);
        changed |= process(player.getInventory().offhand, player);
        changed |= processOne(player.containerMenu.getCarried(), player);
        if (changed) {
            player.getInventory().setChanged();
            // 组件是原地改的，必须让菜单把槽位重新同步给客户端，否则客户端看到的还是旧物品
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
        }
    }

/** 扫一组槽位，返回是否真有物品被改动（用来决定要不要同步背包）。 */
    private static boolean process(List<ItemStack> stacks, Player player) {
        boolean changed = false;
        for (ItemStack stack : stacks) {
            if (processOne(stack, player)) {
                changed = true;
            }
        }
        return changed;
    }

/** 处理单个槽位：先结算锻造台的待掷骰，再补「天生词条」。 */
    private static boolean processOne(ItemStack stack, Player player) {
        if (stack.isEmpty()) {
            return false;
        }
        // 先做一次廉价判断：既没有名字工作也没有词条工作，就直接跳过，
        // 避免对整背包做 getHoverName() 这类会产生对象的操作
        boolean nameWork = stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                || stack.has(com.godsmith.registry.ModDataComponents.BASE_NAME.get());
        boolean affixWork = stack.has(com.godsmith.registry.ModDataComponents.PENDING_AFFIX_ROLL.get())
                || (!stack.has(com.godsmith.registry.ModDataComponents.AFFIX_SCANNED.get())
                        && AffixManager.isAffixable(stack));
        if (!nameWork && !affixWork) {
            return false;
        }
        boolean changed = resolvePending(stack, player);
        changed |= applyInitial(stack, player);
        // 铁砧改名后把新名字同步进 base_name，并把「 +N」与等级色重新套上
        if (stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                || stack.has(com.godsmith.registry.ModDataComponents.BASE_NAME.get())) {
            AffixManager.syncBaseName(stack);
            changed = true;
        }
        return changed;
    }

    /** 结算锻造台产物上的「待掷骰」标记，并按结果给玩家一句提示。 */
    private static boolean resolvePending(ItemStack stack, Player player) {
        if (!stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())) {
            return false;
        }
        int before = AffixManager.getAffixes(stack).size();
        int affixBonus = player instanceof net.minecraft.server.level.ServerPlayer sp
                ? com.godsmith.smith.SmithService.stats(sp).rank().affixBonus() : 0;
        if (!AffixManager.resolvePending(stack, player.level(), affixBonus)) {
            return false;
        }
        if (AffixManager.getAffixes(stack).size() == before) {
            player.displayClientMessage(Component.translatable("message.godsmith.affix_failed"), true);
        } else {
            player.displayClientMessage(Component.translatable("message.godsmith.affix_success"), true);
        }
        return true;
    }

    /** 还没有词条的装备，第一次进背包时随机附 1~3 条。 */
    private static boolean applyInitial(ItemStack stack, Player player) {
        if (!AffixManager.isAffixable(stack)
                || stack.getOrDefault(ModDataComponents.AFFIX_SCANNED.get(), false)
                || !AffixManager.getAffixes(stack).isEmpty()) {
            return false;
        }
        boolean changed = AffixManager.applyInitialAffixes(stack, player.level().registryAccess(), player.getRandom());
        if (changed) {
            player.displayClientMessage(Component.translatable("message.godsmith.affix_gained",
                    AffixManager.getAffixes(stack).size()), true);
        }
        return changed;
    }

    /** 物品悬停提示：追加词条与强化等级 + 材料档案（品级 / 特性 / 描述）。 */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        AffixManager.appendTooltip(event.getItemStack(), event.getContext().registries(), event.getToolTip());
        appendMaterialPanel(event);
    }

    /**
     * 材料面板：任何原版 / 本模组物品只要在 {@code godsmith:material} 注册表里有档案，就在 tooltip 里插入
     * 「品级 / 特性 / 描述」三行。
     * <p>
     * 为什么放 tooltip 而不是做独立 GUI：材料有 80+ 种，玩家是在背包里、铁砧槽里看它们的；
     * tooltip 是唯一「不用打开任何界面就能读」的位置。
     * <p>
     * <b>位置固定在物品名正下方（index 1）</b>，不能直接 {@code addAll} 到末尾：原版会在玩家开启
     * F3+H 时把「物品 id / N 个组件 / 标签列表」这些调试信息插在名字后面，直接追加会得到
     * 「名字 → N 个组件 → 我们的面板」这种反直觉顺序。index 0 永远是物品名，所以插在 1 就等价于
     * 「名字下面第一行」。
     */
    private static void appendMaterialPanel(ItemTooltipEvent event) {
        List<Component> lines = materialPanel(event.getContext().registries(), event.getItemStack());
        if (lines.isEmpty()) {
            return;
        }
        List<Component> tip = event.getToolTip();
        if (tip.isEmpty()) {
            tip.addAll(lines);
        } else {
            tip.addAll(1, lines);
        }
    }

    /**
     * 组装材料面板的三行（品级 / 特性 / 描述）。
     * <p>
     * 抽成公开方法不是为了让外部乱用，而是让客户端探针 {@code MaterialTooltipProbe} 能拿到
     * 「真正会被渲染的那三行」——另写一套字符串很容易和正式代码走偏，验了等于没验。
     *
     * @return 空列表 = 这个物品没有材料档案（石头、工具、方块都不会显示面板）
     */
    public static List<Component> materialPanel(HolderLookup.Provider registries, ItemStack stack) {
        List<Component> lines = new ArrayList<>();
        var profile = com.godsmith.material.MaterialProfiles.find(registries, stack);
        if (profile.isEmpty()) {
            return lines;
        }
        var value = profile.get().value();

        // 品级行：颜色随档位，一眼能分出「下品灰 / 传说金 / 天地造物红」
        lines.add(Component.translatable("tooltip.godsmith.material.tier",
                        Component.translatable(value.tier().translationKey())
                                .withStyle(Style.EMPTY.withColor(value.tier().tooltipColor())))
                .withStyle(Style.EMPTY.withColor(0xAAAAAA)));

        // 特性行：多个特性用「 · 」连起来；没有特性就不占一行
        if (!value.traits().isEmpty()) {
            MutableComponent traits = Component.empty();
            for (int i = 0; i < value.traits().size(); i++) {
                if (i > 0) {
                    traits.append(Component.literal(" · ").withStyle(Style.EMPTY.withColor(0x777777)));
                }
                traits.append(Component.translatable("trait.godsmith." + value.traits().get(i))
                        .withStyle(Style.EMPTY.withColor(0x8FD9C0)));
            }
            lines.add(Component.translatable("tooltip.godsmith.material.traits", traits)
                    .withStyle(Style.EMPTY.withColor(0xAAAAAA)));
        }

        // 描述行：暗灰斜体，最后一行，作为「这是什么材料」的一句话解释
        lines.add(Component.translatable(value.noteKey(profile.get().key().location()))
                .withStyle(Style.EMPTY.withColor(0x888888).withItalic(true)));
        return lines;
    }

    /**
     * 右键原版锻造台时，改开神匠版锻造台菜单。
     * <p>
     * 目的：原版锻造台取物会一次扣掉模板、装备、催化剂三格各 1 个；
     * 换成 {@link GodsmithSmithingMenu} 后，神匠模板配方只扣模板（装备以新词条的形式回到手里），
     * 催化剂暂时不消耗。其它配方（原版盔甲纹饰）行为不变。
     * <p>
     * 潜行右键不拦截，避免影响「对着锻造台放方块」之类的操作。
     */
    @SubscribeEvent
    public static void onRightClickSmithingTable(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().isShiftKeyDown()) {
            return;
        }
        if (!event.getLevel().getBlockState(event.getPos()).is(Blocks.SMITHING_TABLE)) {
            return;
        }
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        if (!event.getLevel().isClientSide) {
            Player player = event.getEntity();
            player.openMenu(new SimpleMenuProvider(
                    (windowId, inventory, p) -> new GodsmithSmithingMenu(windowId, inventory,
                            ContainerLevelAccess.create(event.getLevel(), event.getPos())),
                    Component.translatable("container.godsmith.smithing_table")));
        }
    }

}
