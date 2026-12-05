package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.LootTableLoadEvent;

import java.util.Set;

/**
 * 终极强化石只从战利品表出：往原版几个结构箱子表里追加一个低权重池。
 * <p>
 * 没有合成表，也不能靠打怪掉——只能开箱子碰运气。改掉这里就能调整掉落范围与概率。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class LootEvents {
    private LootEvents() {
    }

    /** 会追加终极强化石的箱子表。 */
    private static final Set<net.minecraft.resources.ResourceLocation> TABLES = Set.of(
            BuiltInLootTables.SIMPLE_DUNGEON.location(),
            BuiltInLootTables.ABANDONED_MINESHAFT.location(),
            BuiltInLootTables.STRONGHOLD_CORRIDOR.location(),
            BuiltInLootTables.ANCIENT_CITY.location(),
            BuiltInLootTables.END_CITY_TREASURE.location(),
            BuiltInLootTables.NETHER_BRIDGE.location(),
            BuiltInLootTables.BASTION_TREASURE.location());

    @SubscribeEvent
    public static void onLootTableLoad(LootTableLoadEvent event) {
        if (!TABLES.contains(event.getName())) {
            return;
        }
        event.getTable().addPool(LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                // 权重 1：箱子表里绝大多数池子都是十几到几十的权重，这里刻意压得很低
                .add(LootItem.lootTableItem(ModItems.STONE_ULTIMATE.get()).setWeight(1))
                .build());
    }
}
