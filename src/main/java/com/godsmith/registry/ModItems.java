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

    /*
     * 【类说明】物品注册表。
     * registerSimpleItem = 不需要自定义行为的物品（强化石、模板、护符）；
     * registerItem = 有自定义类（锻造锤）。
     */

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Godsmith.MODID);

    /** 强化石：强化台消耗的材料。 */
    public static final DeferredItem<Item> REINFORCEMENT_STONE =
            ITEMS.registerSimpleItem("reinforcement_stone", new Item.Properties());

    /** 神匠锻造模板：放进原版锻造台的模板槽，用于给装备随机附词条。 */
    public static final DeferredItem<Item> AFFIX_TEMPLATE =
            ITEMS.registerSimpleItem("affix_template", new Item.Properties().rarity(Rarity.UNCOMMON));

    /** 保护护符：强化失败导致装备碎裂时，替装备挡一次（消耗 1 个）。 */
    public static final DeferredItem<Item> PROTECTION_CHARM =
            ITEMS.registerSimpleItem("protection_charm",
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    /** 锻造锤：当钝器用的武器（伤害 5.0 / 攻速 -2.9），将来也做锻造动画的敲击工具。 */
    public static final DeferredItem<ForgingHammerItem> FORGING_HAMMER =
            ITEMS.registerItem("forging_hammer", ForgingHammerItem::new,
                    new Item.Properties()
                            .durability(250)
                            .rarity(Rarity.UNCOMMON)
                            .attributes(ForgingHammerItem.createAttributes()));
}
