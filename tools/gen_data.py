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
    "item.godsmith.reinforcement_stone": "强化石",
    "item.godsmith.affix_template": "神匠锻造模板",
    "item.godsmith.forging_hammer": "锻造锤",
    "tooltip.godsmith.forging_hammer": "右键：打开锻造台",
    "tooltip.godsmith.refinement": "强化 +%s",
    "tooltip.godsmith.affix_header": "词条：",
    "tooltip.godsmith.affix_line": "  %s %s",
    "tooltip.godsmith.pending": "◇ 神匠之力正在成形，拿在手上即可激活",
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
    "item.godsmith.reinforcement_stone": "Reinforcement Stone",
    "item.godsmith.affix_template": "Godsmith Affix Template",
    "item.godsmith.forging_hammer": "Forging Hammer",
    "tooltip.godsmith.forging_hammer": "Right-click: open smithing table",
    "tooltip.godsmith.refinement": "Refinement +%s",
    "tooltip.godsmith.affix_header": "Affixes:",
    "tooltip.godsmith.affix_line": "  %s %s",
    "tooltip.godsmith.pending": "◇ Godsmith power is forming — hold it to awaken",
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
for item in ("reinforcement_stone", "affix_template", "forging_hammer"):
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

dump(DATA / "godsmith/recipe/reinforcement_stone.json", {
    "type": "minecraft:crafting_shapeless",
    "category": "misc",
    "ingredients": [
        {"item": "minecraft:amethyst_shard"},
        {"item": "minecraft:gold_ingot"},
        {"item": "minecraft:glowstone_dust"},
    ],
    "result": {"id": "godsmith:reinforcement_stone", "count": 2},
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
