package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.affix.Affix;
import com.godsmith.affix.AffixManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

import java.util.List;

/**
 * 玩法事件的挂载点。
 * <p>
 * 这里干三件事：
 * <ol>
 *   <li>工作台合成完成 → 有概率给成品附 1 条词条；</li>
 *   <li>每 10 tick 扫一遍背包，把锻造台产物上的「待掷骰」结算成真词条；</li>
 *   <li>鼠标悬停时显示强化等级和词条。</li>
 * </ol>
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class ModEvents {
    private ModEvents() {
    }

    /**
     * 把「词条」注册成一个数据包注册表。
     * <p>
     * 不做这一步的话 data/godsmith/affix/*.json 不会被读取——1.21 的数据驱动注册表必须在这里显式登记。
     * 第三个参数是网络同步用的 StreamCodec，客户端要靠它拿到同款词条表。
     */
    @SubscribeEvent
    public static void onNewDataPackRegistry(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(AffixManager.REGISTRY_KEY, Affix.CODEC, Affix.CODEC);
    }

    /** 服务器起来时打一行日志，方便确认词条表真的读到了。 */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        var lookup = event.getServer().registryAccess().lookup(AffixManager.REGISTRY_KEY);
        long count = lookup.map(registry -> registry.listElements().count()).orElse(0L);
        Godsmith.LOGGER.info("已加载 {} 条词条", count);
    }

    /** 合成台取出成品时触发（只有工作台的 ResultSlot 会发这个事件）。 */
    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        ItemStack crafted = event.getCrafting();
        if (!AffixManager.canRollAffixes(crafted)) {
            return;
        }
        if (player.getRandom().nextFloat() >= AffixManager.CRAFT_AFFIX_CHANCE) {
            return;
        }
        AffixManager.rollAffixesInto(crafted, player.level().registryAccess(), player.getRandom(), 1);
        AffixManager.refreshAttributes(crafted, player.level().registryAccess());
    }

    /** 定期结算待掷骰的物品（锻造台产物被拿走之后可能会在背包、手里、快捷栏）。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % 10 != 0) {
            return;
        }
        boolean changed = resolve(player.getInventory().items, player);
        changed |= resolve(player.getInventory().armor, player);
        changed |= resolve(player.getInventory().offhand, player);
        if (changed) {
            player.getInventory().setChanged();
        }
    }

    private static boolean resolve(List<ItemStack> stacks, Player player) {
        boolean changed = false;
        for (ItemStack stack : stacks) {
            if (AffixManager.resolvePending(stack, player.level())) {
                changed = true;
            }
        }
        if (AffixManager.resolvePending(player.containerMenu.getCarried(), player.level())) {
            changed = true;
        }
        return changed;
    }

    /** 物品悬停提示：追加强化等级与词条。 */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        AffixManager.appendTooltip(event.getItemStack(), event.getContext().registries(), event.getToolTip());
    }
}
