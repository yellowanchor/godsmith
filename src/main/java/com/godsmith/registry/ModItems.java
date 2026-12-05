package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.item.ForgingHammerItem;
import com.godsmith.item.ReinforcementStoneItem;
import com.godsmith.item.StoneTier;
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

    /*
     * 五档强化石：同一个类、同一套贴图造型，只是颜色与成功率不同。
     * 终极档没有合成表，只能从战利品表或创造物品栏获取。
     */
    /** 下品强化石（灰，+10%）。 */
    public static final DeferredItem<ReinforcementStoneItem> STONE_INFERIOR =
            ITEMS.registerItem(StoneTier.INFERIOR.id(),
                    properties -> new ReinforcementStoneItem(StoneTier.INFERIOR, properties), new Item.Properties());
    /** 中品强化石（绿，+30%）。 */
    public static final DeferredItem<ReinforcementStoneItem> STONE_COMMON =
            ITEMS.registerItem(StoneTier.COMMON.id(),
                    properties -> new ReinforcementStoneItem(StoneTier.COMMON, properties), new Item.Properties());
    /** 上品强化石（蓝，+50%）。 */
    public static final DeferredItem<ReinforcementStoneItem> STONE_SUPERIOR =
            ITEMS.registerItem(StoneTier.SUPERIOR.id(),
                    properties -> new ReinforcementStoneItem(StoneTier.SUPERIOR, properties), new Item.Properties());
    /** 极品强化石（紫，+60%）。 */
    public static final DeferredItem<ReinforcementStoneItem> STONE_EXQUISITE =
            ITEMS.registerItem(StoneTier.EXQUISITE.id(),
                    properties -> new ReinforcementStoneItem(StoneTier.EXQUISITE, properties), new Item.Properties());
    /** 终极强化石（红，+100% 且不吃等级衰减；只有战利品与创造）。 */
    public static final DeferredItem<ReinforcementStoneItem> STONE_ULTIMATE =
            ITEMS.registerItem(StoneTier.ULTIMATE.id(),
                    properties -> new ReinforcementStoneItem(StoneTier.ULTIMATE, properties), new Item.Properties());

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
                            // 无限耐久：不给 MAX_DAMAGE 组件就不可损坏；同时不可堆叠
                            .stacksTo(1)
                            .rarity(Rarity.UNCOMMON)
                            .attributes(ForgingHammerItem.createAttributes()));
}
