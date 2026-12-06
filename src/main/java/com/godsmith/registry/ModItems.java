package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.affix.AffixCodexTable;
import com.godsmith.item.AffixCodexItem;
import com.godsmith.item.ColoredNameItem;
import com.godsmith.item.DescribedItem;
import com.godsmith.item.ForgingHammerItem;
import com.godsmith.item.MasterworkArmorItem;
import com.godsmith.item.MasterworkWeaponItem;
import com.godsmith.item.ReinforcementStoneItem;
import com.godsmith.item.SlagItem;
import com.godsmith.item.StoneTier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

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

    /*
     * ---------------- 匠心之作：四件护甲 + 一把武器 ----------------
     *
     * 定位：独立装备（不吃通用品质档位），数值写死、名字固定金色。
     * 四件护甲穿满触发「匠心·躯」，再手持匠心武器触发「匠心·大成」
     * （判定在 com.godsmith.smith.SetBonusService，标签 #godsmith:masterwork_armor / masterwork_weapon）。
     *
     * 材质借用原版下界合金：它只负责装备音效、附魔能力、耐久倍率与「穿戴时的外观」；
     * 真正的护甲/韧性/击退抗/额外生命都写进属性组件（MasterworkArmorItem.buildAttributes）。
     * 自定义穿戴贴图（textures/models/armor/*）留到美术批次，届时换掉材质即可。
     */

    /** 匠心·霜寂（头盔）：护甲 16 / 韧性 6 / 击退抗 0.3。 */
    public static final DeferredItem<MasterworkArmorItem> MASTERWORK_EVERFROST =
            ITEMS.registerItem("masterwork_everfrost",
                    properties -> new MasterworkArmorItem(ArmorMaterials.NETHERITE, ArmorItem.Type.HELMET,
                            properties
                                    .durability(ArmorItem.Type.HELMET.getDurability(37))
                                    .rarity(Rarity.EPIC)
                                    .attributes(MasterworkArmorItem.buildAttributes(
                                            ArmorItem.Type.HELMET, 16.0, 6.0, 0.3, 0.0, 0.0))),
                    new Item.Properties());

    /** 匠心·熔心（胸甲）：护甲 24 / 韧性 8 / 击退抗 0.3。 */
    public static final DeferredItem<MasterworkArmorItem> MASTERWORK_EMBERHEART =
            ITEMS.registerItem("masterwork_emberheart",
                    properties -> new MasterworkArmorItem(ArmorMaterials.NETHERITE, ArmorItem.Type.CHESTPLATE,
                            properties
                                    .durability(ArmorItem.Type.CHESTPLATE.getDurability(37))
                                    .rarity(Rarity.EPIC)
                                    .attributes(MasterworkArmorItem.buildAttributes(
                                            ArmorItem.Type.CHESTPLATE, 24.0, 8.0, 0.3, 0.0, 0.0))),
                    new Item.Properties());

    /** 匠心·地脉（护腿）：护甲 20 / 韧性 6 / 击退抗 0.3 / 最大生命 +6 / 移速 +3%（套装主动效果在 SetBonusService）。 */
    public static final DeferredItem<MasterworkArmorItem> MASTERWORK_EARTHROOT =
            ITEMS.registerItem("masterwork_earthroot",
                    properties -> new MasterworkArmorItem(ArmorMaterials.NETHERITE, ArmorItem.Type.LEGGINGS,
                            properties
                                    .durability(ArmorItem.Type.LEGGINGS.getDurability(37))
                                    .rarity(Rarity.EPIC)
                                    .attributes(MasterworkArmorItem.buildAttributes(
                                            ArmorItem.Type.LEGGINGS, 20.0, 6.0, 0.3, 6.0, 0.003))),
                    new Item.Properties());

    /** 匠心·疾风（靴子）：护甲 14 / 韧性 5 / 击退抗 0.2 / 移速 +5%。 */
    public static final DeferredItem<MasterworkArmorItem> MASTERWORK_WINDSTRIDE =
            ITEMS.registerItem("masterwork_windstride",
                    properties -> new MasterworkArmorItem(ArmorMaterials.NETHERITE, ArmorItem.Type.BOOTS,
                            properties
                                    .durability(ArmorItem.Type.BOOTS.getDurability(37))
                                    .rarity(Rarity.EPIC)
                                    .attributes(MasterworkArmorItem.buildAttributes(
                                            ArmorItem.Type.BOOTS, 14.0, 5.0, 0.2, 0.0, 0.005))),
                    new Item.Properties());

    /** 匠心·山岳（大锤）：伤害 12.0 / 攻速 -3.2，是第二档共鸣的「钥匙」。 */
    public static final DeferredItem<MasterworkWeaponItem> MASTERWORK_MOUNTAIN =
            ITEMS.registerItem("masterwork_mountain", MasterworkWeaponItem::new,
                    new Item.Properties()
                            .stacksTo(1)
                            .rarity(Rarity.EPIC)
                            .attributes(MasterworkWeaponItem.createAttributes()));

    /** 言灵：词条强化材料（原「词条精华」，用户 2026-12-05 改名为言灵）。 */
    public static final DeferredItem<DescribedItem> WORD_SPIRIT =
            ITEMS.registerItem("word_spirit",
                    properties -> new DescribedItem("tooltip.godsmith.word_spirit", properties),
                    new Item.Properties().rarity(Rarity.RARE));

    /**
     * 真火碎片（True Fire Shard）：天地造物之一，只在下界顶部基岩层下的「真火团」挖到，
     * 不吃时运、固定掉 1 个；用来合成真火岩浆块、四级炉的燃料「真火熔岩」。
     */
    /** 真火碎片的名字用亮橙色（#FF8C1A）：暖色一眼能认出「这是真火」，不必读字。 */
    /**
     * 真火熔岩桶：四级材料熔炉的燃料。
     * <p>
     * 燃烧时长不写在代码里，而是数据包数据图
     * {@code data/neoforge/data_maps/item/furnace_fuels.json}（burn_time = 2,000,000 刻 = 10000 件物品），
     * 改数值不用重新编译。
     */
    public static final DeferredItem<net.minecraft.world.item.BucketItem> TRUE_FIRE_LAVA_BUCKET =
            ITEMS.registerItem("true_fire_lava_bucket",
                    properties -> new net.minecraft.world.item.BucketItem(ModFluids.TRUE_FIRE_LAVA.get(), properties),
                    new Item.Properties().stacksTo(1).craftRemainder(net.minecraft.world.item.Items.BUCKET));

    public static final DeferredItem<ColoredNameItem> TRUE_FIRE_SHARD =
            ITEMS.registerItem("true_fire_shard", properties -> new ColoredNameItem(0xFF8C1A, properties),
                    // fireResistant：原版判定链是 ItemEntity#fireImmune → Entity#lavaHurt 直接短路，
                    // 所以掉进岩浆不会被烧掉（水本来就不销毁掉落物），不需要自定义 ItemEntity
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant());

    /**
     * 炉渣：回炉失败的产物。能吃（10 饱食 + 中毒/头晕/失明），也能当骨粉直接催熟作物。
     * <p>
     * 饱食度 10、饱和度系数 0.6 由 {@code slag.foodNutrition} 决定的设计值写死在这里——
     * 食物组件是「物品创建时」的常量，config 值改不了它；要可调就得整件物品重建，
     * 所以这两个数只在文档里标为定稿值。
     */
    public static final DeferredItem<SlagItem> SLAG =
            ITEMS.registerItem("slag", SlagItem::new, new Item.Properties()
                    .rarity(Rarity.UNCOMMON)
                    .food(new net.minecraft.world.food.FoodProperties.Builder()
                            .nutrition(10)
                            .saturationModifier(0.6F)
                            .effect(new net.minecraft.world.effect.MobEffectInstance(
                                    net.minecraft.world.effect.MobEffects.POISON, 600, 0), 1.0F)
                            .effect(new net.minecraft.world.effect.MobEffectInstance(
                                    net.minecraft.world.effect.MobEffects.CONFUSION, 600, 0), 1.0F)
                            .effect(new net.minecraft.world.effect.MobEffectInstance(
                                    net.minecraft.world.effect.MobEffects.BLINDNESS, 200, 0), 1.0F)
                            .build()));

    /*
     * 12 种可炼材料（炼制链第一步的产物）。
     * 【为什么先只注册不写行为】
     * 材料的价值在与「档位 + 特性」参与铁砧保底与词条匹配（MaterialProfile 数据包注册表），
     * 那一层还没实装；先把物品与配方落地，玩家能走通「工作台 → 成品」，
     * 后面接 MaterialProfile 时只加 JSON，不动物品注册。
     * 稀有度只影响名字颜色（下品白 / 中品绿 / 上品蓝 / 极品·史诗紫）。
     */
    public static final DeferredItem<Item> IRON_BILLET = material("iron_billet", Rarity.COMMON);
    public static final DeferredItem<Item> COPPER_BILLET = material("copper_billet", Rarity.COMMON);
    public static final DeferredItem<Item> TIN_INGOT = material("tin_ingot", Rarity.COMMON);
    public static final DeferredItem<Item> BRONZE_INGOT = material("bronze_ingot", Rarity.UNCOMMON);
    public static final DeferredItem<Item> STEEL_INGOT = material("steel_ingot", Rarity.UNCOMMON);
    public static final DeferredItem<Item> REFINED_IRON_INGOT = material("refined_iron_ingot", Rarity.RARE);
    public static final DeferredItem<Item> OBSIDIAN_INGOT = material("obsidian_ingot", Rarity.RARE);
    public static final DeferredItem<Item> MITHRIL_INGOT = material("mithril_ingot", Rarity.EPIC);
    public static final DeferredItem<Item> NETHERITE_BILLET = material("netherite_billet", Rarity.EPIC);
    public static final DeferredItem<Item> STARMETAL_INGOT = material("starmetal_ingot", Rarity.EPIC);
    public static final DeferredItem<Item> ORICHALCUM_INGOT = material("orichalcum_ingot", Rarity.EPIC);
    public static final DeferredItem<Item> PRIMORDIAL_METAL = material("primordial_metal", Rarity.EPIC);

    private static DeferredItem<Item> material(String name, Rarity rarity) {
        return ITEMS.registerSimpleItem(name, new Item.Properties().rarity(rarity));
    }

    /*
     * 13 种扩展金属（M2-A 矿石与世界生成）。
     * 【为什么用 Map + 循环，而不是 13×2 个字段】
     * 这 26 个物品只是「名字 + 稀有度」不同，行为全是普通 Item；字段式写法要抄 26 行，
     * 而且外部（创造页签、配方生成、命令）都需要「按金属名取锭/粗矿」，Map 正好给出这个入口。
     * 【稀有度映射（docs/内容清单.md §二·G 的档位）】
     * 下品=COMMON、中品=UNCOMMON、上品=RARE、极品=RARE、史诗=EPIC —— 与 12 种主材料保持同一口径。
     * 【为什么锭叫 <metal>_ingot、粗矿叫 raw_<metal>】
     * 原版命名约定（raw_iron → iron_ingot）；锭的后缀已经由 docs 定稿（§二·G）。
     */
    public static final Map<String, DeferredItem<Item>> METAL_INGOTS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<Item>> RAW_ORES = new LinkedHashMap<>();

    static {
        // 金属名 → 稀有度。顺序就是创造模式页签里的显示顺序（由下品到史诗）。
        Map<String, Rarity> metals = new LinkedHashMap<>();
        metals.put("aluminium", Rarity.COMMON);
        metals.put("magnesium", Rarity.COMMON);
        metals.put("zinc", Rarity.COMMON);
        metals.put("lead", Rarity.UNCOMMON);
        metals.put("silver", Rarity.UNCOMMON);
        metals.put("nickel", Rarity.UNCOMMON);
        metals.put("cobalt", Rarity.RARE);
        metals.put("chromium", Rarity.RARE);
        metals.put("osmium", Rarity.RARE);
        metals.put("titanium", Rarity.RARE);
        metals.put("tungsten", Rarity.EPIC);
        metals.put("platinum", Rarity.EPIC);
        metals.put("iridium", Rarity.EPIC);
        for (Map.Entry<String, Rarity> entry : metals.entrySet()) {
            String metal = entry.getKey();
            Rarity rarity = entry.getValue();
            METAL_INGOTS.put(metal, material(metal + "_ingot", rarity));
            RAW_ORES.put(metal, material("raw_" + metal, rarity));
        }
    }

    /*
     * 12 种传说材料（2026-12-06 日程第 4 条，docs/内容清单.md 二·B3）。
     * 【为什么是 Map 而不是 12 个字段】和 METAL_INGOTS 同理：创造页签、自检、以后的配方都要
     * 「按 id 取锭」，Map 直接给出这个入口；12 个字段只会变成 12 行重复代码。
     * 【稀有度为什么统一 EPIC】原版 Rarity 只有 COMMON/UNCOMMON/RARE/EPIC 四档，
     * 「传说」在本模组是材料档位（MaterialQuality.LEGENDARY = 2000 经验），不是物品稀有度。
     * 视觉上靠 tooltip 的品级行（金色）表达，而不是名字颜色 —— 山铜锭也是 EPIC，口径一致。
     * 【顺序】就是 docs 二·B3 的编号 1~12，也就是创造页签里的显示顺序。
     */
    public static final Map<String, DeferredItem<Item>> LEGENDARY_INGOTS = new LinkedHashMap<>();

    static {
        // 12 个 id 与 tools/gen_data.py 的 _LEGENDARY_MATERIALS、gen_legendary_materials.py 的
        // LEGENDARY_TINTS 三处必须保持一致：改名就是三处一起改。
        String[] ids = {
                "astral_ingot", "pyric_ingot", "abyssal_ingot", "fulgur_ingot",
                "chrono_ingot", "terrene_ingot", "titansteel_ingot", "stainless_ingot",
                "crucible_steel_ingot", "osmiridium_ingot", "cobalt_chrome_ingot", "platiniridium_ingot"
        };
        for (String id : ids) {
            LEGENDARY_INGOTS.put(id, material(id, Rarity.EPIC));
        }
    }

    /** 按 id 取传说锭（自检/命令用）；找不到返回 null。 */
    public static DeferredItem<Item> legendaryIngot(String id) {
        return LEGENDARY_INGOTS.get(id);
    }

    /** 按金属名取锭（配方/命令/自检用）；找不到返回 null。 */
    public static DeferredItem<Item> metalIngot(String metal) {
        return METAL_INGOTS.get(metal);
    }

    /** 按金属名取粗矿；找不到返回 null。 */
    public static DeferredItem<Item> rawOre(String metal) {
        return RAW_ORES.get(metal);
    }

    /**
     * 掌中星辰：天地造物之一，只在末地外岛的「星辰矿」挖到，固定 1 个、不吃时运。
     * 掉落物会悬浮上浮（A4 实装），所以它不是普通材料，单独一个字段。
     */
    public static final DeferredItem<Item> PALM_STAR = material("palm_star", Rarity.EPIC);

    /**
     * 地脉之核：天地造物之一，主世界深板岩层的「地脉矿」挖到，单块、固定 1 个、不吃时运。
     */
    public static final DeferredItem<Item> EARTH_VEIN = material("earth_vein", Rarity.EPIC);

    /*
     * 32 个书灵（每种词条一个）。
     * 【为什么用循环而不是写 32 个字段】
     * 书灵之间只有「记载哪条词条」不同，写 32 个字段等于抄 32 遍同一行代码。
     * 循环注册在 DeferredRegister 里是合法的：注册的是名字与构造器，不是「实例」，
     * 真正的物品实例仍然在注册表事件里按需创建。
     * 外部要按词条取书灵用 {@link #affixCodex}。
     */
    public static final Map<String, DeferredItem<AffixCodexItem>> AFFIX_CODEXES = new LinkedHashMap<>();

    static {
        for (AffixCodexTable.Entry entry : AffixCodexTable.ALL) {
            // 名字颜色沿用词条的稀有度（普通=白、传说=金、特殊=红），与词条行一致，玩家一眼能对上
            Rarity rarity = switch (entry.rarity()) {
                case COMMON -> Rarity.COMMON;
                case RARE -> Rarity.UNCOMMON;
                case PRECIOUS, EPIC -> Rarity.RARE;
                case LEGENDARY, SPECIAL -> Rarity.EPIC;
            };
            AFFIX_CODEXES.put(entry.path(), ITEMS.register(entry.path() + "_codex",
                    () -> new AffixCodexItem(Godsmith.id(entry.path()), entry.rarity().color(),
                            new Item.Properties().stacksTo(16).rarity(rarity))));
        }
    }

    /** 按词条路径取书灵，找不到返回 null（供命令与掉落表用）。 */
    public static DeferredItem<AffixCodexItem> affixCodex(String affixPath) {
        return AFFIX_CODEXES.get(affixPath);
    }
}
