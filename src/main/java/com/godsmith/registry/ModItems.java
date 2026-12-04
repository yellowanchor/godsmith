package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.item.ForgingHammerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 本 mod 的物品注册表。 */
public final class ModItems {
    private ModItems() {
    }

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Godsmith.MODID);

    /** 强化石：强化台消耗的材料。 */
    public static final DeferredItem<Item> REINFORCEMENT_STONE =
            ITEMS.registerSimpleItem("reinforcement_stone", new Item.Properties());

    /** 神匠锻造模板：放进原版锻造台的模板槽，用于给装备随机附词条。 */
    public static final DeferredItem<Item> AFFIX_TEMPLATE =
            ITEMS.registerSimpleItem("affix_template", new Item.Properties().rarity(Rarity.UNCOMMON));

    /** 锻造锤：右键打开原版锻造台界面。 */
    public static final DeferredItem<ForgingHammerItem> FORGING_HAMMER =
            ITEMS.registerItem("forging_hammer", ForgingHammerItem::new,
                    new Item.Properties().durability(250).rarity(Rarity.UNCOMMON));
}
