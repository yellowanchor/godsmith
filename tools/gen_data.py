"""生成神匠 mod 的语言文件、模型、方块状态、配方、词条数据与标签。

运行：python tools/gen_data.py
所有输出都是 UTF-8、无 BOM，2 空格缩进，方便 git diff。
"""

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/godsmith"
DATA = ROOT / "src/main/resources/data"


def dump(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------- 语言文件
ZH = {
    "itemGroup.godsmith": "神匠",
    "block.godsmith.enhancement_table": "强化台",
    "container.godsmith.enhancement_table": "强化台",
    "container.godsmith.forging_hammer": "锻造锤",
    "container.godsmith.smithing_table": "神匠锻造台",
    "item.godsmith.stone_inferior": "下品强化石",
    "item.godsmith.stone_common": "中品强化石",
    "item.godsmith.stone_superior": "上品强化石",
    "item.godsmith.stone_exquisite": "极品强化石",
    "item.godsmith.stone_ultimate": "终极强化石",
    "tooltip.godsmith.stone_value": "强化成功率 +%s%%",
    "tooltip.godsmith.stone_ultimate": "不受强化等级衰减影响",
    "message.godsmith.refine_need_equipment": "需要先放入可强化的装备",
    "message.godsmith.slot_occupied": "这一格已经有东西了",
    "item.godsmith.affix_template": "神匠锻造模板",
    "item.godsmith.forging_hammer": "锻造锤",
    "item.godsmith.protection_charm": "保护护符",
    "tooltip.godsmith.protection_charm": "强化失败时替装备挡下一次碎裂（消耗 1 个）",
    "tooltip.godsmith.forging_hammer": "沉重的锻打工具，挥起来比剑慢",
    "tooltip.godsmith.refinement": "强化等级 +%s",
    "tooltip.godsmith.affix_header": "词条：",
    "tooltip.godsmith.affix_line": "%1$s %2$s",
    "tooltip.godsmith.affix_extra": "  %1$s %2$s",
    "tooltip.godsmith.pending": "◇ 神匠之力正在成形，拿在手上即可激活",
    "message.godsmith.refine_success": "强化成功：+%s",
    "message.godsmith.refine_failed": "强化失败（成功率 %s%%），装备未受损",
    "message.godsmith.refine_broken": "强化失败，装备碎掉了！",
    "message.godsmith.charm_used": "保护护符替你挡下了这次碎裂",
    "message.godsmith.affix_failed": "词条重铸失败，原词条已保留",
    "message.godsmith.affix_success": "词条重铸成功",
    "message.godsmith.affix_gained": "这件装备天生带有 %s 条词条",
    "message.godsmith.reload_started": "正在热重载数据包……",
    "message.godsmith.reload_done": "热重载完成：词条/配方已更新，刷新了 %s 个物品的属性",
    "message.godsmith.reload_failed": "热重载失败：%s",
    "command.godsmith.give": "已获得测试用神匠装备",
    "command.godsmith.test_setup": "测试环境就绪：%s 件物品 + 1 个假人（/gs test reset 清理）",
    "command.godsmith.test_setup_nodummy": "测试环境就绪：%s 件物品（未装 MmmMmmMmmMmm，跳过假人）",
    "message.godsmith.refine_cooldown": "锻造锤还没抬起来，再等一下",
    "message.godsmith.refine_max_level": "已经强化到上限了",
    "hint.godsmith.need_equipment": "手持装备右键强化台，把装备放上去",
    "hint.godsmith.need_stone": "手持强化石右键，放一颗强化石",
    "hint.godsmith.ready": "手持锻造锤，右键连敲 5 下开始强化",
    "hint.godsmith.progress": "继续敲！还要 %s 下",
    "command.godsmith.test_reset": "已清理 %s 件神匠物品、%s 个测试假人",
    "gui.godsmith.start": "开始强化",
    "gui.godsmith.status.success": "强化成功 +%s",
    "gui.godsmith.status.failed": "强化失败（成功率 %s%%）",
    "gui.godsmith.status.broken": "装备碎裂！",
    "gui.godsmith.status.charm": "保护护符挡下了碎裂",
    "gui.godsmith.refining": "强化中…",
    "gui.godsmith.slot.charm": "护符",
    "gui.godsmith.slot.equipment": "装备",
    "gui.godsmith.slot.stone": "强化石",
    "gui.godsmith.slot.result": "成品",
    "affix.godsmith.vitality": "活力",
    "affix.godsmith.toughness": "坚韧",
    "affix.godsmith.luck": "幸运",
    "affix.godsmith.reach": "延展",
    "affix.godsmith.sharp": "锋利",
    "affix.godsmith.warding": "守护",
    "affix.godsmith.swift": "迅捷",
    "attribute.name.generic.attack_damage": "攻击伤害",
    "attribute.name.generic.armor": "护甲值",
    "attribute.name.generic.movement_speed": "移动速度",
}

EN = {
    "itemGroup.godsmith": "Godsmith",
    "block.godsmith.enhancement_table": "Enhancement Table",
    "container.godsmith.enhancement_table": "Enhancement Table",
    "container.godsmith.forging_hammer": "Forging Hammer",
    "container.godsmith.smithing_table": "Godsmith Forge",
    "item.godsmith.stone_inferior": "Inferior Reinforcement Stone",
    "item.godsmith.stone_common": "Common Reinforcement Stone",
    "item.godsmith.stone_superior": "Superior Reinforcement Stone",
    "item.godsmith.stone_exquisite": "Exquisite Reinforcement Stone",
    "item.godsmith.stone_ultimate": "Ultimate Reinforcement Stone",
    "tooltip.godsmith.stone_value": "Refinement success rate +%s%%",
    "tooltip.godsmith.stone_ultimate": "Ignores refinement level decay",
    "message.godsmith.refine_need_equipment": "Put an upgradeable item on the table first",
    "message.godsmith.slot_occupied": "That slot is already occupied",
    "item.godsmith.affix_template": "Godsmith Affix Template",
    "item.godsmith.forging_hammer": "Forging Hammer",
    "item.godsmith.protection_charm": "Protection Charm",
    "tooltip.godsmith.protection_charm": "Saves your gear from breaking once on a failed refinement (consumed)",
    "tooltip.godsmith.forging_hammer": "A heavy forging tool, slower than a sword",
    "tooltip.godsmith.refinement": "Refinement Level +%s",
    "tooltip.godsmith.affix_header": "Affixes:",
    "tooltip.godsmith.affix_line": "%1$s %2$s",
    "tooltip.godsmith.affix_extra": "  %1$s %2$s",
    "tooltip.godsmith.pending": "◇ Godsmith power is forming — hold it to awaken",
    "message.godsmith.refine_success": "Refinement success: +%s",
    "message.godsmith.refine_failed": "Refinement failed (%s%% chance), item intact",
    "message.godsmith.refine_broken": "Refinement failed - your gear shattered!",
    "message.godsmith.charm_used": "Your Protection Charm absorbed the break",
    "message.godsmith.affix_failed": "Reroll failed — old affixes kept",
    "message.godsmith.affix_success": "Affixes rerolled",
    "message.godsmith.affix_gained": "This item was born with %s affix(es)",
    "message.godsmith.reload_started": "Hot-reloading datapacks...",
    "message.godsmith.reload_done": "Hot reload done: affixes/recipes updated, %s item stacks refreshed",
    "message.godsmith.reload_failed": "Hot reload failed: %s",
    "command.godsmith.give": "Gave a test Godsmith item",
    "command.godsmith.test_setup": "Test kit ready: %s stacks + 1 dummy (/gs test reset to clean up)",
    "command.godsmith.test_setup_nodummy": "Test kit ready: %s stacks (MmmMmmMmmMmm missing, no dummy)",
    "message.godsmith.refine_cooldown": "锻造锤还没抬起来，再等一下",
    "message.godsmith.refine_max_level": "已经强化到上限了",
    "hint.godsmith.need_equipment": "手持装备右键强化台，把装备放上去",
    "hint.godsmith.need_stone": "手持强化石右键，放一颗强化石",
    "hint.godsmith.ready": "手持锻造锤，右键连敲 5 下开始强化",
    "hint.godsmith.progress": "继续敲！还要 %s 下",
    "command.godsmith.test_reset": "Removed %s Godsmith stacks and %s test dummies",
    "gui.godsmith.start": "Start",
    "gui.godsmith.status.success": "Refined to +%s",
    "gui.godsmith.status.failed": "Failed (%s%% chance)",
    "gui.godsmith.status.broken": "The item shattered!",
    "gui.godsmith.status.charm": "Protection charm saved it",
    "gui.godsmith.refining": "Refining...",
    "gui.godsmith.slot.charm": "Charm",
    "gui.godsmith.slot.equipment": "Gear",
    "gui.godsmith.slot.stone": "Stone",
    "gui.godsmith.slot.result": "Result",
    "affix.godsmith.vitality": "Vitality",
    "affix.godsmith.toughness": "Toughness",
    "affix.godsmith.luck": "Luck",
    "affix.godsmith.reach": "Reach",
    "affix.godsmith.sharp": "Sharp",
    "affix.godsmith.warding": "Warding",
    "affix.godsmith.swift": "Swift",
    "attribute.name.generic.attack_damage": "Attack Damage",
    "attribute.name.generic.armor": "Armor",
    "attribute.name.generic.movement_speed": "Movement Speed",
}

dump(ASSETS / "lang/zh_cn.json", ZH)
dump(ASSETS / "lang/en_us.json", EN)

# ---------------------------------------------------------------- 物品模型
# 锻造锤是 3D 元素模型，由 tools/gen_hammer_model.py 生成，这里不能覆盖它
for item in ("stone_inferior", "stone_common", "stone_superior", "stone_exquisite", "stone_ultimate",
             "affix_template", "protection_charm"):
    dump(ASSETS / f"models/item/{item}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"godsmith:item/{item}"},
    })

dump(ASSETS / "models/item/enhancement_table.json", {"parent": "godsmith:block/enhancement_table"})

# ---------------------------------------------------------------- 方块模型与状态
dump(ASSETS / "models/block/enhancement_table.json", {
    "parent": "minecraft:block/cube_bottom_top",
    "textures": {
        "top": "godsmith:block/enhancement_table_top",
        "bottom": "godsmith:block/enhancement_table_bottom",
        "side": "godsmith:block/enhancement_table_side",
    },
})
dump(ASSETS / "blockstates/enhancement_table.json", {
    "variants": {"": {"model": "godsmith:block/enhancement_table"}},
})

# ---------------------------------------------------------------- 配方
dump(DATA / "godsmith/recipe/enhancement_table.json", {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "pattern": ["III", "SSS", "PPP"],
    "key": {
        "I": {"item": "minecraft:iron_ingot"},
        "S": {"item": "minecraft:stone"},
        "P": {"item": "minecraft:oak_planks"},
    },
    "result": {"id": "godsmith:enhancement_table", "count": 1},
})

dump(DATA / "godsmith/recipe/affix_template.json", {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "pattern": ["DDD", "DPD", "DDD"],
    "key": {"D": {"item": "minecraft:diamond"}, "P": {"item": "minecraft:paper"}},
    "result": {"id": "godsmith:affix_template", "count": 1},
})

dump(DATA / "godsmith/recipe/forging_hammer.json", {
    "type": "minecraft:crafting_shaped",
    "category": "equipment",
    "pattern": ["III", "III", " S "],
    "key": {"I": {"item": "minecraft:iron_ingot"}, "S": {"item": "minecraft:stick"}},
    "result": {"id": "godsmith:forging_hammer", "count": 1},
})

# 我们自己注册的锻造台配方（类型名就是注册名 godsmith:affix_smithing）
dump(DATA / "godsmith/recipe/affix_smithing.json", {
    "type": "godsmith:affix_smithing",
    "template": {"item": "godsmith:affix_template"},
    "base": {"tag": "godsmith:affixable"},
    "addition": {"tag": "godsmith:affix_catalysts"},
})

# ---------------------------------------------------------------- 词条数据
AFFIXES = {
    "sharp": {"name": "affix.godsmith.sharp", "rarity": "common", "target": "weapon",
              "modifiers": [{"attribute": "minecraft:generic.attack_damage", "amount": 2.0}]},
    "warding": {"name": "affix.godsmith.warding", "rarity": "rare", "target": "armor",
                "modifiers": [{"attribute": "minecraft:generic.armor", "amount": 3.0}]},
    "swift": {"name": "affix.godsmith.swift", "rarity": "epic", "target": "any",
              "modifiers": [{"attribute": "minecraft:generic.movement_speed", "amount": 0.04}]},
    "vitality": {"name": "affix.godsmith.vitality", "rarity": "rare", "target": "armor",
                 "modifiers": [{"attribute": "minecraft:generic.max_health", "amount": 4.0}]},
    "toughness": {"name": "affix.godsmith.toughness", "rarity": "common", "target": "armor",
                  "modifiers": [{"attribute": "minecraft:generic.armor_toughness", "amount": 2.0}]},
    "luck": {"name": "affix.godsmith.luck", "rarity": "epic", "target": "any",
             "modifiers": [{"attribute": "minecraft:generic.luck", "amount": 2.0}]},
    "reach": {"name": "affix.godsmith.reach", "rarity": "rare", "target": "any",
              "modifiers": [{"attribute": "minecraft:player.entity_interaction_range", "amount": 0.5}]},
}
for affix_id, body in AFFIXES.items():
    dump(DATA / f"godsmith/godsmith/affix/{affix_id}.json", body)

# ---------------------------------------------------------------- 标签
SWORDS = [
    "wooden_sword", "stone_sword", "iron_sword", "golden_sword",
    "diamond_sword", "netherite_sword",
]
TOOLS = [
    "wooden_pickaxe", "stone_pickaxe", "iron_pickaxe", "golden_pickaxe", "diamond_pickaxe", "netherite_pickaxe",
    "wooden_axe", "stone_axe", "iron_axe", "golden_axe", "diamond_axe", "netherite_axe",
    "wooden_shovel", "stone_shovel", "iron_shovel", "golden_shovel", "diamond_shovel", "netherite_shovel",
    "wooden_hoe", "stone_hoe", "iron_hoe", "golden_hoe", "diamond_hoe", "netherite_hoe",
]
MATERIALS = ["leather", "chainmail", "iron", "golden", "diamond", "netherite"]
ARMOR = [f"{m}_{slot}" for m in MATERIALS
         for slot in ("helmet", "chestplate", "leggings", "boots")]
AFFIXABLE = ["minecraft:" + n for n in SWORDS + TOOLS + ARMOR] + [
    "minecraft:bow", "minecraft:crossbow", "minecraft:trident", "minecraft:shield", "minecraft:elytra",
    "minecraft:mace",              # 原版重锤
    "godsmith:forging_hammer",     # 神匠锻造锤（手写在本模组命名空间里）
]
dump(DATA / "godsmith/tags/item/affixable.json", {"values": AFFIXABLE})

dump(DATA / "godsmith/tags/item/affix_catalysts.json", {
    "values": [
        "minecraft:amethyst_shard",
        "minecraft:lapis_lazuli",
        "minecraft:glowstone_dust",
        "minecraft:redstone",
        "minecraft:quartz",
    ],
})

dump(DATA / "minecraft/tags/block/mineable/pickaxe.json", {
    "values": ["godsmith:enhancement_table"],
})

print("数据文件生成完毕")
