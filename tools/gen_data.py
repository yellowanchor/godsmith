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


def merge_tag(path: Path, values: list[str]) -> None:
    """把 values 并进已有标签文件（读旧 → 去重 → 写回）。

    为什么不能直接 dump：`tools/gen_block_set.py` 也会往同一批标签里写方块，
    谁后跑谁覆盖的话，后跑的那个会把前一个的条目整段吃掉（矿石挖了不掉、方块不掉落，且不报错）。
    """
    existing: list[str] = []
    data: dict = {}
    if path.exists():
        data = json.loads(path.read_text(encoding="utf-8"))
        existing = list(data.get("values", []))
    merged = dict(data)
    merged["values"] = list(dict.fromkeys(existing + values))
    dump(path, merged)


def merge_lang(path: Path, table: dict[str, str]) -> None:
    """把 table 并进已有 lang（读旧 → update → 写回），避免覆盖别的生成器写过的词条。"""
    existing = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    existing.update(table)
    dump(path, existing)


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
    "item.godsmith.word_spirit": "言灵",
    "tooltip.godsmith.word_spirit": "词条强化材料：让特殊词条再长一级",
    "item.godsmith.slag": "炉渣",
    "tooltip.godsmith.slag": "回炉失败的产物：能吃，也能当骨粉直接催熟作物",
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
    "hammer_style.godsmith.0": "方头战锤",
    "hammer_style.godsmith.1": "圆头锤",
    "hammer_style.godsmith.2": "巨锤",
    "message.godsmith.style_changed": "锻造锤外形已换成：%s",
    "hammer_theme.godsmith.auto": "跟随档位",
    "hammer_theme.godsmith.0": "铁匠本色",
    "hammer_theme.godsmith.1": "淬火钢青",
    "hammer_theme.godsmith.2": "青铜古器",
    "hammer_theme.godsmith.3": "苍翠矿脉",
    "hammer_theme.godsmith.4": "湛蓝石英",
    "hammer_theme.godsmith.5": "紫电下界",
    "hammer_theme.godsmith.6": "神金圣辉",
    "hammer_theme.godsmith.7": "赤炎锻火",
    "message.godsmith.theme_changed": "锻造锤外观已换成：%s",
    "block.godsmith.forge_anvil": "装备锻造台",
    "block.godsmith.material_furnace_core": "材料熔炉核心",
    "item.godsmith.true_fire_shard": "真火碎片",
    "block.godsmith.truefire_magma_block": "真火岩浆块",
    "block.godsmith.true_fire_lava": "真火熔岩",
    "fluid_type.godsmith.true_fire_lava": "真火熔岩",
    "item.godsmith.true_fire_lava_bucket": "真火熔岩桶",
    "item.godsmith.true_fire_lava_bucket.desc": "可作燃料（烧 10000 件）；也能倒出来当更烫的岩浆",
    "message.godsmith.anvil_placed": "已放上砧面（空手右键可取回）",
    "message.godsmith.anvil_full": "砧面已经摆满了",
    "message.godsmith.anvil_empty": "砧面上没有东西",
    "message.godsmith.anvil_need_material": "先放材料到砧面上",
    "message.godsmith.anvil_not_ready": "锻造配方还没开放，材料先还给你",
    "message.godsmith.anvil_failed": "锻造失败——保底 %1$s 档，成功率 %2$s%%，添加剂已消耗",
    "message.godsmith.anvil_forged": "锻造成功：%1$s · %2$s 档（保底 %3$s）",
    "message.godsmith.anvil_no_material_quality": "这块主料没有材料档案，不确定能锻出什么",
    "message.godsmith.no_hammer": "背包里没有你的锻造锤",
    "hammer_tier.godsmith.beginner": "初级",
    "hammer_tier.godsmith.intermediate": "中级",
    "hammer_tier.godsmith.advanced": "高级",
    "hammer_tier.godsmith.expert": "特级",
    "hammer_tier.godsmith.master": "大师级",
    "hammer_tier.godsmith.grandmaster": "宗师级",
    "hammer_tier.godsmith.divine": "神级",
    "tooltip.godsmith.hammer_tier": "锻造锤等级：%s",
    "tooltip.godsmith.hammer_next": "升级需要：%s × %s",
    "tooltip.godsmith.hammer_max": "已达到最高等级",
    "tooltip.godsmith.hammer_soulbound": "灵魂绑定：永不丢失",
    "message.godsmith.hammer_granted": "你获得了属于自己的锻造锤",
    "message.godsmith.hammer_already_owned": "每个锻造师一生只有一把锻造锤",
    "gui.godsmith.slot.result": "成品",
    "gui.godsmith.smith.title": "锻造师",
    "gui.godsmith.smith.rank": "锻造师等级：%s",
    "gui.godsmith.smith.bonus": "强化 +%s%% / 词条 +%s%% / 锻造 +%s%%",
    "gui.godsmith.smith.exp": "锻造经验 %s / %s",
    "gui.godsmith.smith.equipment_forged": "锻造过的装备",
    "gui.godsmith.smith.material_forged": "锻造过的材料",
    "gui.godsmith.smith.enhance_total": "强化总次数",
    "gui.godsmith.smith.enhance_success": "强化成功次数",
    "gui.godsmith.smith.enhance_fail": "强化失败次数",
    "gui.godsmith.smith.hint": "按 G 打开 / 关闭",
    "rank.godsmith.apprentice": "锻造学徒",
    "rank.godsmith.junior": "初级锻造师",
    "rank.godsmith.intermediate": "中级锻造师",
    "rank.godsmith.senior": "高级锻造师",
    "rank.godsmith.expert": "特级锻造师",
    "rank.godsmith.master": "锻造大师",
    "rank.godsmith.grand_master": "锻造宗师",
    "rank.godsmith.godsmith": "神匠",
    "quality.godsmith.poor": "劣质",
    "quality.godsmith.common": "普通",
    "quality.godsmith.durable": "耐用",
    "quality.godsmith.good": "优品",
    "quality.godsmith.fine": "精良",
    "quality.godsmith.epic": "史诗",
    "quality.godsmith.legendary": "传说",
    "quality.godsmith.masterwork": "匠心之作",
    "material.godsmith.inferior": "下品",
    "material.godsmith.common": "中品",
    "material.godsmith.superior": "上品",
    "material.godsmith.exquisite": "极品",
    "material.godsmith.epic": "史诗",
    "material.godsmith.world": "天地造物",
    "message.godsmith.rank_up": "锻造师等级提升：%s",
    "itemGroup.godsmith.equipment": "神匠 · 装备",
    "itemGroup.godsmith.materials": "神匠 · 材料",
    "itemGroup.godsmith.blocks": "神匠 · 方块",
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
    "item.godsmith.word_spirit": "Word Spirit",
    "tooltip.godsmith.word_spirit": "Upgrade material for special affixes",
    "item.godsmith.slag": "Slag",
    "tooltip.godsmith.slag": "Refining failure: edible, and works as instant bone meal",
    "tooltip.godsmith.protection_charm": "Saves your gear from breaking once on a failed refinement (consumed)",
    "item.godsmith.masterwork_everfrost": "Masterwork: Everfrost",
    "item.godsmith.masterwork_emberheart": "Masterwork: Emberheart",
    "item.godsmith.masterwork_earthroot": "Masterwork: Earthroot",
    "item.godsmith.masterwork_windstride": "Masterwork: Windstride",
    "item.godsmith.masterwork_mountain": "Masterwork: Mountain",
    "tooltip.godsmith.masterwork": "Masterwork",
    "tooltip.godsmith.masterwork_set": "Four armor pieces trigger Masterwork Body; add a masterwork weapon for Masterwork Ascension",
    "tooltip.godsmith.masterwork_weapon_hint": "Hold it while wearing all four masterwork armor pieces to trigger Masterwork Ascension",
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
    "hammer_style.godsmith.0": "Block Hammer",
    "hammer_style.godsmith.1": "Round Hammer",
    "hammer_style.godsmith.2": "Great Hammer",
    "message.godsmith.style_changed": "Hammer style changed to: %s",
    "hammer_theme.godsmith.auto": "Tier default",
    "hammer_theme.godsmith.0": "Smith's Steel",
    "hammer_theme.godsmith.1": "Quenched Steel",
    "hammer_theme.godsmith.2": "Bronze Relic",
    "hammer_theme.godsmith.3": "Verdant Ore",
    "hammer_theme.godsmith.4": "Azure Quartz",
    "hammer_theme.godsmith.5": "Nether Violet",
    "hammer_theme.godsmith.6": "Divine Gold",
    "hammer_theme.godsmith.7": "Ember Forge",
    "message.godsmith.theme_changed": "Hammer theme changed to: %s",
    "block.godsmith.forge_anvil": "Forge Anvil",
    "block.godsmith.material_furnace_core": "Material Furnace Core",
    "item.godsmith.true_fire_shard": "True Fire Shard",
    "block.godsmith.truefire_magma_block": "Truefire Magma Block",
    "block.godsmith.true_fire_lava": "True Fire Lava",
    "fluid_type.godsmith.true_fire_lava": "True Fire Lava",
    "item.godsmith.true_fire_lava_bucket": "True Fire Lava Bucket",
    "item.godsmith.true_fire_lava_bucket.desc": "Fuel for 10000 items; pours as hotter lava",
    "message.godsmith.anvil_placed": "Placed on the anvil (empty hand to take back)",
    "message.godsmith.anvil_full": "The anvil is full",
    "message.godsmith.anvil_empty": "Nothing on the anvil",
    "message.godsmith.anvil_need_material": "Put materials on the anvil first",
    "message.godsmith.anvil_not_ready": "Forging recipes are not ready yet; materials returned",
    "message.godsmith.furnace_formed": "Furnace formed: %s (tier %s)",
    "message.godsmith.furnace_no_structure": "Incomplete structure: the casing must be a hollow box of stone bricks",
    "message.godsmith.furnace_wrong_item": "This item cannot be smelted here",
    "message.godsmith.furnace_input_full": "The furnace already holds another material",
    "message.godsmith.furnace_inserted": "Inserted %s ×%s",
    "message.godsmith.furnace_taken": "Took %s ×%s",
    "message.godsmith.furnace_progress": "Smelting… %s%%",
    "message.godsmith.furnace_not_formed": "Furnace is not formed (sneak + empty hand to check)",
    "message.godsmith.furnace_no_input": "The furnace is empty; insert some ore",
    "message.godsmith.anvil_failed": "Forge failed - floor %1$s, %2$s%% chance, additives consumed",
    "message.godsmith.anvil_forged": "Forged: %1$s - %2$s (floor %3$s)",
    "message.godsmith.anvil_no_material_quality": "This material has no profile; its base quality is unknown",
    "message.godsmith.no_hammer": "You have no forging hammer in your inventory",
    "hammer_tier.godsmith.beginner": "Basic",
    "hammer_tier.godsmith.intermediate": "Intermediate",
    "hammer_tier.godsmith.advanced": "Advanced",
    "hammer_tier.godsmith.expert": "Expert",
    "hammer_tier.godsmith.master": "Master",
    "hammer_tier.godsmith.grandmaster": "Grandmaster",
    "hammer_tier.godsmith.divine": "Divine",
    "tooltip.godsmith.hammer_tier": "Hammer tier: %s",
    "tooltip.godsmith.hammer_next": "Upgrade requires: %s x %s",
    "tooltip.godsmith.hammer_max": "Already at max tier",
    "tooltip.godsmith.hammer_soulbound": "Soulbound: never lost",
    "message.godsmith.hammer_granted": "You received your own forging hammer",
    "message.godsmith.hammer_already_owned": "A smith owns only one hammer in a lifetime",
    "gui.godsmith.slot.result": "Result",
    "gui.godsmith.smith.title": "Blacksmith",
    "gui.godsmith.smith.rank": "Rank: %s",
    "gui.godsmith.smith.exp": "Crafting EXP %s / %s",
    "gui.godsmith.smith.equipment_forged": "Items forged",
    "gui.godsmith.smith.material_forged": "Materials forged",
    "gui.godsmith.smith.enhance_total": "Enhancements",
    "gui.godsmith.smith.enhance_success": "Enhance successes",
    "gui.godsmith.smith.enhance_fail": "Enhance failures",
    "gui.godsmith.smith.hint": "Press G to open / close",
    "rank.godsmith.apprentice": "Apprentice",
    "rank.godsmith.junior": "Journeyman",
    "rank.godsmith.intermediate": "Adept",
    "rank.godsmith.senior": "Expert Smith",
    "rank.godsmith.expert": "Master Smith",
    "rank.godsmith.master": "Grand Smith",
    "rank.godsmith.grand_master": "Forgemaster",
    "rank.godsmith.godsmith": "Godsmith",
    "quality.godsmith.poor": "Crude",
    "quality.godsmith.common": "Common",
    "quality.godsmith.durable": "Sturdy",
    "quality.godsmith.good": "Good",
    "quality.godsmith.fine": "Fine",
    "quality.godsmith.epic": "Epic",
    "quality.godsmith.legendary": "Legendary",
    "quality.godsmith.masterwork": "Masterwork",
    "material.godsmith.inferior": "Low-grade",
    "material.godsmith.common": "Mid-grade",
    "material.godsmith.superior": "High-grade",
    "material.godsmith.exquisite": "Exquisite",
    "material.godsmith.epic": "Epic",
    "material.godsmith.world": "World-forged",
    "message.godsmith.rank_up": "Blacksmith rank up: %s",
    "itemGroup.godsmith.equipment": "Godsmith · Equipment",
    "itemGroup.godsmith.materials": "Godsmith · Materials",
    "itemGroup.godsmith.blocks": "Godsmith · Blocks",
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

ZH.update({
    "container.godsmith.material_furnace": "材料熔炉",
    # 五件匠心之作的中文名（英文名在 EN 字典里早已存在，中文侧漏了 → 游戏里显示原始键名）
    "item.godsmith.masterwork_everfrost": "匠心·霜寂",
    "item.godsmith.masterwork_emberheart": "匠心·熔心",
    "item.godsmith.masterwork_earthroot": "匠心·地脉",
    "item.godsmith.masterwork_windstride": "匠心·疾风",
    "item.godsmith.masterwork_mountain": "匠心·山岳",
    "message.godsmith.furnace_formed": "材料熔炉成型：%1$s（Lv.%2$s）",
    "message.godsmith.furnace_missing": "结构不完整，还缺：%1$s",
    "message.godsmith.furnace_input_full": "原料槽已满",
    "message.godsmith.furnace_casing_done": "外壳已经补齐，下一步在正面中层放铁栏杆、然后倒燃料",
    "message.godsmith.furnace_pick_tier": "先手持想搭的那一级的外壳方块（石砖=一级、下界砖=二级…）再点核心",
    "message.godsmith.furnace_slot_blocked": "还有格子被别的方块占着，先挖掉再继续搭建",
    "gui.godsmith.furnace.mode.melt": "熔炼",
    "gui.godsmith.furnace.mode.refine": "回炉",
    "message.godsmith.furnace_wrong_casing": "这一级的外壳要用 %1$s 对应的材料，手里的不对",
    "message.godsmith.furnace_need_casing": "先把外壳补齐，再倒岩浆",
    "message.godsmith.furnace_need_true_fire": "四级熔炉要「真火熔岩」：用真火熔岩桶往燃料槽里倒",
    "message.godsmith.furnace_need_lava": "这一格是岩浆槽：手持岩浆桶右键往这里倒",
    "message.godsmith.furnace_need_true_fire": "四级熔炉要真火熔岩：用真火熔岩桶往燃料槽里倒",
    "message.godsmith.furnace_need_bars": "正面中层要放铁栏杆（观察窗），其余缺格继续用外壳补齐",
    "message.godsmith.furnace_lava_done": "岩浆已就位，熔炉开始工作",
})
EN.update({
    "container.godsmith.material_furnace": "Material Furnace",
    "message.godsmith.furnace_formed": "Material furnace formed: %1$s (Lv.%2$s)",
    "message.godsmith.furnace_missing": "Structure incomplete, missing: %1$s",
    "message.godsmith.furnace_input_full": "Input slot is full",
    "message.godsmith.furnace_casing_done": "Casing complete - next place iron bars in the front middle, then pour fuel",
    "message.godsmith.furnace_pick_tier": "Hold the casing for the tier you want (stone bricks = I, nether bricks = II...) and click the core",
    "message.godsmith.furnace_slot_blocked": "Some slots are occupied by other blocks - clear them first",
    "gui.godsmith.furnace.mode.melt": "Smelting",
    "gui.godsmith.furnace.mode.refine": "Refining",
    "message.godsmith.furnace_wrong_casing": "This tier needs %1$s casing - the block in your hand is wrong",
    "message.godsmith.furnace_need_casing": "Complete the casing before pouring lava",
    "message.godsmith.furnace_need_lava": "This slot is the lava basin: right-click it with a full lava bucket",
    "message.godsmith.furnace_need_true_fire": "Tier 4 furnace needs True Fire Lava: pour it with a True Fire Lava bucket",
    "message.godsmith.furnace_need_bars": "The front middle needs iron bars as a viewing window",
    "message.godsmith.furnace_lava_done": "Lava in place, furnace is running",
})

# ---------------------------------------------------------------- 物品模型
# 锻造锤是 3D 元素模型，由 tools/gen_hammer_model.py 生成，这里不能覆盖它
MASTERWORK_ITEMS = ("masterwork_everfrost", "masterwork_emberheart", "masterwork_earthroot",
                    "masterwork_windstride", "masterwork_mountain")
for item in ("stone_inferior", "stone_common", "stone_superior", "stone_exquisite", "stone_ultimate",
             "affix_template", "protection_charm", "word_spirit", "slag",
             "true_fire_shard") + MASTERWORK_ITEMS:
    dump(ASSETS / f"models/item/{item}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"godsmith:item/{item}"},
    })

dump(ASSETS / "models/item/enhancement_table.json", {"parent": "godsmith:block/enhancement_table"})

# ---------------------------------------------------------------- 方块模型与状态
# 注意：强化台的方块模型是「8px 薄台 + 自定义 elements」，由手工维护，
# 不能让本脚本再生成 cube_bottom_top —— 否则每次跑 gen_data 都会把它覆盖回满方块，
# 台上的装备会被埋进方块里看不见。这里只校验文件存在，不重写。
if not (ASSETS / "models/block/enhancement_table.json").exists():
    raise SystemExit("缺少 models/block/enhancement_table.json（薄台模型），请先恢复该文件")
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

# ---------------------------------------------------------------- 材料（炼制链第一步：12 种可炼材料）
# 档位（下品~天地造物）只用于 tooltip 显示与铁砧保底计算，这里用物品稀有度粗对应。
MATERIAL_ITEMS = [
    # id, 中文名, 英文名, 稀有度（游戏内显示色）
    ("iron_billet", "铁坯", "Iron Billet", "common"),
    ("copper_billet", "铜坯", "Copper Billet", "common"),
    ("tin_ingot", "锡锭", "Tin Ingot", "common"),
    ("bronze_ingot", "青铜锭", "Bronze Ingot", "uncommon"),
    ("steel_ingot", "钢锭", "Steel Ingot", "uncommon"),
    ("refined_iron_ingot", "精铁锭", "Refined Iron Ingot", "rare"),
    ("obsidian_ingot", "玄石锭", "Obsidian Ingot", "rare"),
    ("mithril_ingot", "秘银锭", "Mithril Ingot", "epic"),
    ("netherite_billet", "下界合金坯", "Netherite Billet", "epic"),
    ("starmetal_ingot", "星陨锭", "Starmetal Ingot", "epic"),
    ("orichalcum_ingot", "山铜锭", "Orichalcum Ingot", "epic"),
    ("primordial_metal", "原初金属", "Primordial Metal", "epic"),
]

for _id, _zh, _en, _rarity in MATERIAL_ITEMS:
    dump(ASSETS / f"models/item/{_id}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"godsmith:item/{_id}"},
    })
    ZH[f"item.godsmith.{_id}"] = _zh
    EN[f"item.godsmith.{_id}"] = _en

# ---------------------------------------------------------------- 传说材料分支 12 种（2026-12-06）
# 【设计口径（docs/内容清单.md 二·B3）】
# 传说档不是「12 条独立合金链」，而是「山铜锭 + 一种催化剂」的分化：
# 玩家只要记住一句「先炼山铜，再拿催化剂去分化」，就不用背 40 个配方。
# 催化剂决定特性 —— 先想好要做什么装备，再决定炼哪种传说料，这才是玩法。
# 【字段顺序】id, 中文名, 英文名, 催化剂物品 id, 特性元组, 中文描述, 英文描述
_LEGENDARY_MATERIALS = [
    ("astral_ingot", "星穹锭", "Astral Ingot", "minecraft:amethyst_shard", ("arcane", "quenching"),
     "星穹锭：紫水晶的晶格被熔进山铜里，金属内部有星光在缓慢游动。",
     "Astral Ingot. Amethyst lattice fused into orichalcum; starlight drifts inside the metal."),
    ("pyric_ingot", "焚天锭", "Pyric Ingot", "minecraft:blaze_powder", ("heatproof", "blast"),
     "焚天锭：把下界之火锁进金属，锭身常年暗红，靠近能听见细碎的爆响。",
     "Pyric Ingot. Nether fire locked inside the metal; it stays dull red and crackles."),
    ("abyssal_ingot", "渊冥锭", "Abyssal Ingot", "minecraft:prismarine_crystals", ("corrosion_resistant", "arcane"),
     "渊冥锭：深海结晶与山铜的合金，海水泡上百年也不会起蚀斑。",
     "Abyssal Ingot. Deep-sea crystal alloyed with orichalcum; centuries of seawater leave no pit."),
    ("fulgur_ingot", "雷殛锭", "Fulgur Ingot", "minecraft:redstone", ("conductive", "blast"),
     "雷殛锭：导雷的金属，雷雨天握在手里会微微发麻。",
     "Fulgur Ingot. A thunder-conducting metal that tingles in your hand during storms."),
    ("chrono_ingot", "刹那锭", "Chrono Ingot", "minecraft:echo_shard", ("light", "elastic", "arcane"),
     "刹那锭：回响碎片让金属记住「被锻打的那一刻」，轻、弹，回弹快得反常。",
     "Chrono Ingot. Echo shards make the metal remember the instant it was struck: light, springy."),
    ("terrene_ingot", "山岳锭", "Terrene Ingot", "minecraft:obsidian", ("tough", "dense"),
     "山岳锭：黑曜石的玻璃质被炼进山铜，重得像一小块山体。",
     "Terrene Ingot. Vitreous obsidian smelted into orichalcum; heavy as a piece of a mountain."),
    ("titansteel_ingot", "泰坦钢锭", "Titansteel Ingot", "godsmith:titanium_ingot", ("light", "tough", "heatproof"),
     "泰坦钢锭：钛与山铜的复合，轻、韧、耐热三项都不偏科。",
     "Titansteel Ingot. Titanium and orichalcum combined: light, tough, heatproof, no weak spot."),
    ("stainless_ingot", "不锈锭", "Stainless Ingot", "godsmith:chromium_ingot", ("corrosion_resistant", "hardenable", "tough"),
     "不锈锭：铬在表面结成一层看不见的钝化膜，磨掉还会自己长回来。",
     "Stainless Ingot. Chromium grows an invisible passive film that regrows after it is scratched."),
    ("crucible_steel_ingot", "坩埚钢锭", "Crucible Steel Ingot", "godsmith:tungsten_ingot", ("hardenable", "dense", "heatproof"),
     "坩埚钢锭：钨让它在坩埚里烧到发白也不软，杂质被高温逼得干干净净。",
     "Crucible Steel Ingot. Tungsten keeps it hard even at white heat; impurities burn away."),
    ("osmiridium_ingot", "锇铱锭", "Osmiridium Ingot", "godsmith:osmium_ingot", ("dense", "wear_resistant", "corrosion_resistant"),
     "锇铱锭：真实存在的锇铱矿合金，硬到能当表轴，几乎磨不动。",
     "Osmiridium Ingot. The real osmium-iridium alloy: hard enough for watch pivots, nearly unwearable."),
    ("cobalt_chrome_ingot", "钴铬锭", "Cobalt-Chrome Ingot", "godsmith:cobalt_ingot", ("heatproof", "wear_resistant", "tough"),
     "钴铬锭：牙科植入与涡轮叶片用的合金，耐热又耐磨。",
     "Cobalt-Chrome Ingot. The alloy of dental implants and turbine blades: heatproof and wear-resistant."),
    ("platiniridium_ingot", "铂铱锭", "Platiniridium Ingot", "godsmith:platinum_ingot", ("corrosion_resistant", "arcane", "dense"),
     "铂铱锭：1889 年国际千克原器就是这个合金——「标准器」三个字由此而来。",
     "Platiniridium Ingot. The 1889 international prototype kilogram was made of it: the standard itself."),
]

for _id, _zh, _en, _catalyst, _traits, _zh_note, _en_note in _LEGENDARY_MATERIALS:
    # 物品模型：锭（梯形轮廓），与 12 种主材料同一套 item/generated 写法定
    dump(ASSETS / f"models/item/{_id}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"godsmith:item/{_id}"},
    })
    ZH[f"item.godsmith.{_id}"] = _zh
    EN[f"item.godsmith.{_id}"] = _en
    # 熔炼配方：山铜锭 + 催化剂 → 传说锭。mode=melt（不回炉、不掷炉渣），四级炉、240 刻。
    # 文件名前缀 melt_ 与「回炉 refine_」分开，看文件名就知道会不会出炉渣。
    dump(DATA / f"godsmith/recipe/material_furnace/melt_{_id}_from_orichalcum.json", {
        "type": "godsmith:material_furnace",
        "input": {"item": "godsmith:orichalcum_ingot"},
        "catalyst": {"item": _catalyst},
        "result": {"id": f"godsmith:{_id}", "count": 1},
        "ticks": 240,
        "tier": 4,
        "experience": 2.0,
        "mode": "melt",
    })

# ---------------------------------------------------------------- 13 种扩展金属（M2-A）
# 每种金属产出两件物品：粗矿（矿石掉落、吃时运）与锭（材料熔炉按熔点炼）。
# 命名规则跟原版一致：raw_<metal> → <metal>_ingot；中文是「粗X」/「X锭」。
# 稀有度只影响名字颜色，与 Java 的 ModItems.METAL_INGOTS 一一对应（改一处必须同步另一处）。
EXTRA_METALS = [
    # 金属名, 中文名, 英文名, 稀有度
    ("aluminium", "铝", "Aluminium", "common"),
    ("magnesium", "镁", "Magnesium", "common"),
    ("zinc", "锌", "Zinc", "common"),
    ("lead", "铅", "Lead", "uncommon"),
    ("silver", "银", "Silver", "uncommon"),
    ("nickel", "镍", "Nickel", "uncommon"),
    ("cobalt", "钴", "Cobalt", "rare"),
    ("chromium", "铬", "Chromium", "rare"),
    ("osmium", "锇", "Osmium", "rare"),
    ("titanium", "钛", "Titanium", "rare"),
    ("tungsten", "钨", "Tungsten", "epic"),
    ("platinum", "铂", "Platinum", "epic"),
    ("iridium", "铱", "Iridium", "epic"),
]

for _metal, _zh_name, _en_name, _rarity in EXTRA_METALS:
    for _id, _zh, _en in ((f"{_metal}_ingot", f"{_zh_name}锭", f"{_en_name} Ingot"),
                          (f"raw_{_metal}", f"粗{_zh_name}", f"Raw {_en_name}")):
        dump(ASSETS / f"models/item/{_id}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"godsmith:item/{_id}"},
        })
        ZH[f"item.godsmith.{_id}"] = _zh
        EN[f"item.godsmith.{_id}"] = _en

# 天地造物两件新物品（掌中星辰 = 星辰矿掉落，地脉之核 = 地脉矿掉落）
# 【为什么要单独写】它们不是「金属 + 形态」的派生 id，命名没有规律可套，只能逐条列。
for _id, _zh, _en in (("palm_star", "掌中星辰", "Palm Star"),
                      ("earth_vein", "地脉之核", "Earth Vein")):
    dump(ASSETS / f"models/item/{_id}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"godsmith:item/{_id}"},
    })
    ZH[f"item.godsmith.{_id}"] = _zh
    EN[f"item.godsmith.{_id}"] = _en

# 炼制链的**临时配方**：全部走原版工作台，等材料锻造台多方块实装后整体迁移。
# 之所以先给配方：玩家现在就能玩到整条线，迁移时只换 recipe 文件的 type，产物与材料不变。
def _shapeless(ingredients, result, count=1):
    return {
        "type": "minecraft:crafting_shapeless",
        "category": "misc",
        "ingredients": ingredients,
        "result": {"id": result, "count": count},
    }

_MATERIAL_RECIPES = {
    "iron_billet": _shapeless([{"item": "minecraft:iron_ingot"}, {"item": "minecraft:iron_ingot"}],
                              "godsmith:iron_billet"),
    "copper_billet": _shapeless([{"item": "minecraft:copper_ingot"}, {"item": "minecraft:copper_ingot"}],
                                "godsmith:copper_billet"),
    # 没装别的模组时用铁坯代锡（文档 §二·E 的兼容策略），有锡矿后换成 #c:ingots/tin
    "bronze_ingot": _shapeless([{"item": "godsmith:copper_billet"}, {"item": "godsmith:copper_billet"},
                                {"item": "godsmith:iron_billet"}], "godsmith:bronze_ingot"),
    "steel_ingot": _shapeless([{"item": "godsmith:iron_billet"}, {"item": "godsmith:iron_billet"},
                               {"item": "minecraft:coal"}], "godsmith:steel_ingot"),
    "refined_iron_ingot": _shapeless([{"item": "godsmith:steel_ingot"}, {"item": "godsmith:steel_ingot"}],
                                     "godsmith:refined_iron_ingot"),
    "obsidian_ingot": _shapeless([{"item": "godsmith:steel_ingot"}, {"item": "minecraft:obsidian"},
                                  {"item": "minecraft:obsidian"}], "godsmith:obsidian_ingot"),
    "mithril_ingot": _shapeless([{"item": "godsmith:refined_iron_ingot"}, {"item": "godsmith:refined_iron_ingot"},
                                 {"item": "minecraft:amethyst_shard"}, {"item": "minecraft:amethyst_shard"}],
                                "godsmith:mithril_ingot"),
    "netherite_billet": _shapeless([{"item": "godsmith:obsidian_ingot"}, {"item": "minecraft:netherite_ingot"}],
                                   "godsmith:netherite_billet"),
    "starmetal_ingot": _shapeless([{"item": "godsmith:mithril_ingot"}, {"item": "godsmith:netherite_billet"}],
                                  "godsmith:starmetal_ingot"),
    "orichalcum_ingot": _shapeless([{"item": "godsmith:starmetal_ingot"}, {"item": "godsmith:starmetal_ingot"},
                                    {"item": "godsmith:mithril_ingot"}, {"item": "minecraft:blaze_powder"}],
                                   "godsmith:orichalcum_ingot"),
    # 原初金属 = 天地造物，只能世界生成/boss/宝箱，没有配方；锡锭要有锡矿才炼，暂不给配方
}

for _id, _recipe in _MATERIAL_RECIPES.items():
    dump(DATA / f"godsmith/recipe/{_id}.json", _recipe)
# ---------------------------------------------------------------- 词条数据
# 六档：common / rare / precious / epic / legendary / special
# 属性型只需要 modifiers；行为型（special）额外写 effects，由 AffixCombatEvents 结算。
# 注意：这个 dict 是「第二份定义」，Java 那边 Affix 是数据包注册表 —— 改词条两边要一起改。
_AD = "minecraft:generic.attack_damage"
_AS = "minecraft:generic.attack_speed"
_AR = "minecraft:generic.armor"
_AT = "minecraft:generic.armor_toughness"
_HP = "minecraft:generic.max_health"
_MS = "minecraft:generic.movement_speed"
_KB = "minecraft:generic.knockback_resistance"
_LK = "minecraft:generic.luck"
_RG = "minecraft:player.entity_interaction_range"

AFFIXES = {
    # ---------------- 普通 common（权重 100）----------------
    "sharp": {"name": "affix.godsmith.sharp", "rarity": "common", "target": "weapon",
              "modifiers": [{"attribute": _AD, "amount": 2.0}]},
    "toughness": {"name": "affix.godsmith.toughness", "rarity": "common", "target": "armor",
                  "modifiers": [{"attribute": _AT, "amount": 2.0}]},
    "swiftstrike": {"name": "affix.godsmith.swiftstrike", "rarity": "common", "target": "weapon",
                    "modifiers": [{"attribute": _AS, "amount": 0.08}]},
    "sturdy": {"name": "affix.godsmith.sturdy", "rarity": "common", "target": "armor",
               "modifiers": [{"attribute": _AR, "amount": 1.0}]},
    "keen": {"name": "affix.godsmith.keen", "rarity": "common", "target": "weapon",
             "modifiers": [{"attribute": _AD, "amount": 1.0}]},
    "lightfoot": {"name": "affix.godsmith.lightfoot", "rarity": "common", "target": "armor",
                  "modifiers": [{"attribute": _MS, "amount": 0.02}]},
    # ---------------- 稀有 rare（权重 35）----------------
    "warding": {"name": "affix.godsmith.warding", "rarity": "rare", "target": "armor",
                "modifiers": [{"attribute": _AR, "amount": 3.0}]},
    "vitality": {"name": "affix.godsmith.vitality", "rarity": "rare", "target": "armor",
                 "modifiers": [{"attribute": _HP, "amount": 4.0}]},
    "reach": {"name": "affix.godsmith.reach", "rarity": "rare", "target": "any",
              "modifiers": [{"attribute": _RG, "amount": 0.5}]},
    "steadfast": {"name": "affix.godsmith.steadfast", "rarity": "rare", "target": "armor",
                  "modifiers": [{"attribute": _KB, "amount": 0.1}]},
    "sure_grip": {"name": "affix.godsmith.sure_grip", "rarity": "rare", "target": "weapon",
                  "modifiers": [{"attribute": _AS, "amount": 0.12}]},
    # ---------------- 珍稀 precious（权重 15）----------------
    "accurate": {"name": "affix.godsmith.accurate", "rarity": "precious", "target": "weapon",
                 "modifiers": [{"attribute": _AD, "amount": 3.0}]},
    "bulwark": {"name": "affix.godsmith.bulwark", "rarity": "precious", "target": "armor",
                "modifiers": [{"attribute": _AR, "amount": 4.0}]},
    "fleet": {"name": "affix.godsmith.fleet", "rarity": "precious", "target": "armor",
              "modifiers": [{"attribute": _MS, "amount": 0.03}]},
    "scavenger": {"name": "affix.godsmith.scavenger", "rarity": "precious", "target": "any",
                  "modifiers": [{"attribute": _LK, "amount": 1.0}]},
    "tenacious": {"name": "affix.godsmith.tenacious", "rarity": "precious", "target": "armor",
                  "modifiers": [{"attribute": _KB, "amount": 0.15}]},
    # ---------------- 史诗 epic（权重 6）----------------
    "swift": {"name": "affix.godsmith.swift", "rarity": "epic", "target": "any",
              "modifiers": [{"attribute": _MS, "amount": 0.04}]},
    "luck": {"name": "affix.godsmith.luck", "rarity": "epic", "target": "any",
             "modifiers": [{"attribute": _LK, "amount": 2.0}]},
    "juggernaut": {"name": "affix.godsmith.juggernaut", "rarity": "epic", "target": "armor",
                   "modifiers": [{"attribute": _HP, "amount": 6.0}]},
    "executioner": {"name": "affix.godsmith.executioner", "rarity": "epic", "target": "weapon",
                    "modifiers": [{"attribute": _AD, "amount": 4.0}]},
    "tempered": {"name": "affix.godsmith.tempered", "rarity": "epic", "target": "armor",
                 "modifiers": [{"attribute": _AT, "amount": 3.0}]},
    # ---------------- 传说 legendary（权重 2）----------------
    "titan": {"name": "affix.godsmith.titan", "rarity": "legendary", "target": "armor",
              "modifiers": [{"attribute": _HP, "amount": 10.0}]},
    "colossus": {"name": "affix.godsmith.colossus", "rarity": "legendary", "target": "weapon",
                 "modifiers": [{"attribute": _AD, "amount": 6.0}]},
    "tempest": {"name": "affix.godsmith.tempest", "rarity": "legendary", "target": "any",
                "modifiers": [{"attribute": _MS, "amount": 0.08}]},
    "ward_of_gods": {"name": "affix.godsmith.ward_of_gods", "rarity": "legendary", "target": "armor",
                     "modifiers": [{"attribute": _AR, "amount": 6.0}]},
    # ---------------- 特殊 special（权重 1，默认不进掷骰池）----------------
    "lifesteal": {"name": "affix.godsmith.lifesteal", "rarity": "special", "target": "weapon",
                  "modifiers": [], "effects": [{"type": "lifesteal", "params": {"ratio": 0.05}}]},
    "crit": {"name": "affix.godsmith.crit", "rarity": "special", "target": "weapon",
             "modifiers": [], "effects": [{"type": "crit", "params": {"chance": 15.0, "multiplier": 2.0}}]},
    "armor_pierce": {"name": "affix.godsmith.armor_pierce", "rarity": "special", "target": "weapon",
                     "modifiers": [], "effects": [{"type": "armor_pierce", "params": {"pierce": 0.3}}]},
    "chain_lightning": {"name": "affix.godsmith.chain_lightning", "rarity": "special", "target": "weapon",
                        "modifiers": [], "effects": [{"type": "chain_lightning",
                                                      "params": {"chance": 30.0, "maxTargets": 2.0,
                                                                 "radius": 4.0, "ratio": 0.3}}]},
    "frostbite": {"name": "affix.godsmith.frostbite", "rarity": "special", "target": "weapon",
                  "modifiers": [], "effects": [{"type": "frostbite", "params": {"chance": 100.0, "ticks": 40.0}}]},
    "ignite": {"name": "affix.godsmith.ignite", "rarity": "special", "target": "weapon",
               "modifiers": [], "effects": [{"type": "ignite", "params": {"chance": 100.0, "seconds": 4.0}}]},
    "execute": {"name": "affix.godsmith.execute", "rarity": "special", "target": "weapon",
                "modifiers": [], "effects": [{"type": "execute", "params": {"threshold": 0.04}}]},
}
for affix_id, body in AFFIXES.items():
    dump(DATA / f"godsmith/godsmith/affix/{affix_id}.json", body)

# 词条名（中英）：键和上面 AFFIXES 的 name 一一对应
AFFIX_NAMES = {
    "sharp": ("锋利", "Sharp"), "toughness": ("坚韧", "Toughness"),
    "swiftstrike": ("疾击", "Swift Strike"), "sturdy": ("坚固", "Sturdy"),
    "keen": ("锐利", "Keen"), "lightfoot": ("轻足", "Lightfoot"),
    "warding": ("守护", "Warding"), "vitality": ("生机", "Vitality"),
    "reach": ("长臂", "Reach"), "steadfast": ("抗退", "Steadfast"),
    "sure_grip": ("稳握", "Sure Grip"),
    "accurate": ("精准", "Accurate"), "bulwark": ("壁垒", "Bulwark"),
    "fleet": ("迅捷步", "Fleet"), "scavenger": ("拾荒", "Scavenger"),
    "tenacious": ("顽强", "Tenacious"),
    "swift": ("迅捷", "Swift"), "luck": ("幸运", "Luck"),
    "juggernaut": ("巨力", "Juggernaut"), "executioner": ("处刑", "Executioner"),
    "tempered": ("淬火", "Tempered"),
    "titan": ("泰坦", "Titan"), "colossus": ("巨像", "Colossus"),
    "tempest": ("风暴", "Tempest"), "ward_of_gods": ("神佑", "Ward of Gods"),
    "lifesteal": ("吸血", "Lifesteal"), "crit": ("致命", "Critical"),
    "armor_pierce": ("破甲", "Armor Pierce"),
    "chain_lightning": ("连锁闪电", "Chain Lightning"),
    "frostbite": ("霜噬", "Frostbite"), "ignite": ("引燃", "Ignite"),
    "execute": ("处决", "Execute"),
}

# 词条名并入语言文件：ZH/EN 上面已经 dump 过一次，这里覆盖写一份带词条名的完整版。
# （旧 7 条的译名以本表为准：vitality 生机、reach 长臂）
for affix_id, (zh_name, en_name) in AFFIX_NAMES.items():
    ZH[f"affix.godsmith.{affix_id}"] = zh_name
    EN[f"affix.godsmith.{affix_id}"] = en_name

# ---------------------------------------------------------------- 词条解释（tooltip 深灰第二行）
# 【为什么用生成而不是手写 32 条】
# 解释必须和 JSON 里的数值一致。手写解释在改数值时一定会漂：词条从 +2 改成 +3，
# 解释还写着 +2，玩家就会觉得数据错了。这里从 AFFIXES 的 modifiers/effects 直接反推文案。
ATTR_ZH = {
    _AD: ("攻击伤害", "+{}"), _AS: ("攻击速度", "+{}"), _AR: ("护甲", "+{}"),
    _AT: ("护甲韧性", "+{}"), _HP: ("最大生命", "+{}"), _MS: ("移动速度", "+{}%"),
    _KB: ("击退抗性", "+{}"), _LK: ("幸运", "+{}"), _RG: ("交互距离", "+{}"),
}
# 移动速度是小数（0.02 = 2%），显示时乘 100
ATTR_PERCENT = {_MS}

EFFECT_ZH = {
    "lifesteal": "命中时回复造成伤害 {ratio:.0%} 的生命",
    "crit": "{chance:.0%} 概率打出 {multiplier:g} 倍伤害",
    "armor_pierce": "无视目标 {pierce:.0%} 的护甲",
    "chain_lightning": "{chance:.0%} 概率召唤闪电，弹射 {maxTargets:g} 个 {radius:g} 格内的敌人",
    "frostbite": "命中使目标减速 {slow:.0%}，持续 {seconds:g} 秒",
    "ignite": "命中点燃目标 {seconds:g} 秒",
    "execute": "目标生命低于 {threshold:.0%} 时直接斩杀",
}


def fmt_num(value) -> str:
    """数字去掉无意义的小数：2.0 → 2，0.08 → 0.08（tooltip 里「+2.0」很外行）。"""
    if isinstance(value, (int, float)) and float(value).is_integer():
        return str(int(value))
    return f"{value:g}"


def affix_desc(affix_id: str, body: dict) -> str:
    """把一条词条的 modifiers / effects 翻成一句人话，给 tooltip 的深灰行用。"""
    parts = []
    for mod in body.get("modifiers", []):
        attr = mod["attribute"]
        label, fmt = ATTR_ZH.get(attr, (attr, "+{}"))
        amount = mod["amount"]
        if attr in ATTR_PERCENT:
            amount = round(amount * 100, 2)
        parts.append(label + " " + fmt.format(fmt_num(amount)))
    for eff in body.get("effects", []):
        etype = eff["type"]
        params = eff.get("params", {})
        template = EFFECT_ZH.get(etype)
        if template is None:
            continue
        # 用 dict 里给的默认值兜底，缺参数时也不抛异常
        safe = {"ratio": params.get("ratio", 0.05), "chance": params.get("chance", 0.3),
                "multiplier": params.get("multiplier", 2.0), "pierce": params.get("pierce", 0.3),
                "maxTargets": params.get("maxTargets", 2), "radius": params.get("radius", 4),
                "slow": params.get("slow", 0.4), "seconds": params.get("seconds", 4),
                "threshold": params.get("threshold", 0.04)}
        parts.append(template.format(**safe))
    return "，".join(parts)


for affix_id, body in AFFIXES.items():
    ZH[f"affix.godsmith.{affix_id}.desc"] = affix_desc(affix_id, body)
    EN[f"affix.godsmith.{affix_id}.desc"] = affix_desc(affix_id, body)

# ---------------------------------------------------------------- 书灵（每种词条一个）
# 贴图按稀有度共用（6 张），所以模型里的 layer0 是 affix_codex_<rarity>
AFFIX_RARITY = {affix_id: body["rarity"] for affix_id, body in AFFIXES.items()}
for affix_id, rarity in AFFIX_RARITY.items():
    dump(ASSETS / f"models/item/{affix_id}_codex.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"godsmith:item/affix_codex_{rarity}"},
    })
    zh_name, en_name = AFFIX_NAMES[affix_id]
    ZH[f"item.godsmith.{affix_id}_codex"] = f"{zh_name}书灵"
    EN[f"item.godsmith.{affix_id}_codex"] = f"Codex of {en_name}"

# 书灵的通用提示（物品类里统一引用）
ZH["tooltip.godsmith.codex.hint"] = "右键：把这条词条打进副手的装备"
EN["tooltip.godsmith.codex.hint"] = "Right-click: apply to the item in your off hand"
ZH["message.godsmith.codex.no_target"] = "副手要拿着要打词条的装备"
EN["message.godsmith.codex.no_target"] = "Hold the target equipment in your off hand"
ZH["message.godsmith.codex.not_affixable"] = "这件物品不能附带词条"
EN["message.godsmith.codex.not_affixable"] = "This item cannot carry affixes"
ZH["message.godsmith.codex.duplicate"] = "这件装备已经带有该词条"
EN["message.godsmith.codex.duplicate"] = "This equipment already has that affix"
ZH["message.godsmith.codex.full"] = "词条已满（最多 3 条）"
EN["message.godsmith.codex.full"] = "Affix slots are full (max 3)"

# 词条强化（特殊词条升级，消耗言灵）
ZH["message.godsmith.affix_upgrade_hint"] = "潜行 + 右键：用言灵强化这件装备的特殊词条"
EN["message.godsmith.affix_upgrade_hint"] = "Sneak + right-click to upgrade the special affix with a Word Spirit"
ZH["message.godsmith.affix_upgrade_no_equipment"] = "台上没有装备"
EN["message.godsmith.affix_upgrade_no_equipment"] = "No equipment on the table"
ZH["message.godsmith.affix_upgrade_success"] = "词条强化成功！"
EN["message.godsmith.affix_upgrade_success"] = "Affix upgraded!"
ZH["message.godsmith.affix_upgrade_failed"] = "词条强化失败，等级不变（言灵已消耗）"
EN["message.godsmith.affix_upgrade_failed"] = "Upgrade failed, level unchanged (Word Spirit consumed)"
ZH["message.godsmith.affix_upgrade_maxed"] = "特殊词条已到最高级（III）"
EN["message.godsmith.affix_upgrade_maxed"] = "Special affix already at max level (III)"
ZH["message.godsmith.affix_upgrade_no_target"] = "这件装备没有可强化的特殊词条（只有特殊词条能强化）"
EN["message.godsmith.affix_upgrade_no_target"] = "No upgradable special affix on this item"
ZH["message.godsmith.codex.applied"] = "书灵化为言灵，写入了「%s」"
EN["message.godsmith.codex.applied"] = "The codex speaks, granting %s"

# ---------------------------------------------------------------- 合成配方（日程第 5 条，2026-12-06）
# 口径：只给「已经实装的物品」补配方；尚未实装的 15 件装备（青铜剑/钢甲…）留给装备那条日程，
# 清单里标「待实装」，不在这里凭空生成 —— 否则会生成指向不存在物品的配方（数据包报错、配方表静默丢条）。
#
# 三个机器方块：都要求「已有对应原版件 + 本模组材料」，让玩家先玩到原版再升级
dump(DATA / "godsmith/recipe/material_furnace_core.json", {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "pattern": ["SSS", "SFS", "SBS"],
    "key": {
        "S": {"item": "minecraft:stone_bricks"},
        "F": {"item": "minecraft:furnace"},
        # 铁栏杆 = 成型后的观察窗，让配方本身就在提示「这台机器需要一扇能看火的窗」
        "B": {"item": "minecraft:iron_bars"},
    },
    "result": {"id": "godsmith:material_furnace_core", "count": 1},
})

dump(DATA / "godsmith/recipe/forge_anvil.json", {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "pattern": ["III", " A ", "SSS"],
    "key": {
        "I": {"item": "minecraft:iron_block"},
        # 原版铁砧是「入门砧」：用它在工作台上改造成带四槽的装备锻造台
        "A": {"item": "minecraft:anvil"},
        "S": {"item": "minecraft:stone_bricks"},
    },
    "result": {"id": "godsmith:forge_anvil", "count": 1},
})

dump(DATA / "godsmith/recipe/protection_charm.json", {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "pattern": ["GAG", "ALA", "GAG"],
    "key": {
        "G": {"item": "minecraft:gold_ingot"},
        "A": {"item": "minecraft:amethyst_shard"},
        "L": {"item": "minecraft:leather"},
    },
    "result": {"id": "godsmith:protection_charm", "count": 1},
})

# 书灵：书 + 纸×2 + 一颗对应档位的强化石（「把强化石的力量写成文字」）。
# 特殊档（special，7 条）故意不给配方 —— 按设计只能从 boss 掉落 / 灵铸出（M2-C）。
_CODEX_STONE = {
    "common": "godsmith:stone_inferior",
    "rare": "godsmith:stone_common",
    "precious": "godsmith:stone_superior",
    "epic": "godsmith:stone_exquisite",
    "legendary": "godsmith:stone_ultimate",
}
_codex_recipes = 0
for affix_id, rarity in sorted(AFFIX_RARITY.items()):
    stone = _CODEX_STONE.get(rarity)
    if stone is None:
        continue  # special：boss 掉落，不合成
    dump(DATA / f"godsmith/recipe/{affix_id}_codex.json", _shapeless([
        {"item": "minecraft:book"},
        {"item": "minecraft:paper"},
        {"item": "minecraft:paper"},
        {"item": stone},
    ], f"godsmith:{affix_id}_codex"))
    _codex_recipes += 1

# ---------------------------------------------------------------- 强化石战利品（日程第 5 条）
# 设计口径（docs/内容清单.md §二 材料表）：强化石是「战利品」，不是合成品 —— 所以做成
# NeoForge 全局战利品修饰器：往原版箱子表里追加一张「强化石抽奖表」，权重按档位递减。
# 注意：AddTableLootModifier 的 `table` 是 ResourceKey<Registries.LOOT_TABLE>；
# 条件 LootTableIdCondition 只接受**单个** loot_table_id（不是数组），所以一个箱子表一个修饰器文件。
dump(DATA / "godsmith/loot_table/chests/stone_loot.json", {
    "type": "minecraft:chest",
    "pools": [{
        "rolls": 1,
        "entries": [
            {"type": "minecraft:item", "name": "godsmith:stone_inferior", "weight": 40},
            {"type": "minecraft:item", "name": "godsmith:stone_common", "weight": 26},
            {"type": "minecraft:item", "name": "godsmith:stone_superior", "weight": 14},
            {"type": "minecraft:item", "name": "godsmith:stone_exquisite", "weight": 5},
            {"type": "minecraft:item", "name": "godsmith:stone_ultimate", "weight": 1},
        ],
    }],
})
_STONE_CHESTS = {
    "simple_dungeon": "地牢",
    "abandoned_mineshaft": "废弃矿井",
    "stronghold_library": "要塞图书馆",
    "wooden_mansion": "林地府邸",
    "ancient_city": "远古城市",
    "end_city_treasure": "末地城",
}
for _chest in _STONE_CHESTS:
    dump(DATA / f"godsmith/loot_modifiers/stone_loot_{_chest}.json", {
        "type": "neoforge:add_table",
        "conditions": [{
            "condition": "neoforge:loot_table_id",
            "loot_table_id": f"minecraft:chests/{_chest}",
        }],
        "table": "godsmith:chests/stone_loot",
    })
# 全局登记表：别的模组也可能往这里加条目，所以读旧 → 合并去重 → 写回（踩坑记录第 70 条）
_glm_path = DATA / "neoforge/loot_modifiers/global_loot_modifiers.json"
try:
    _glm = json.loads(_glm_path.read_text(encoding="utf-8"))
except Exception:
    _glm = {"replace": False, "entries": []}
_glm.setdefault("replace", False)
_glm["entries"] = list(dict.fromkeys(
    list(_glm.get("entries", [])) + [f"godsmith:stone_loot_{c}" for c in _STONE_CHESTS]))
dump(_glm_path, _glm)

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
# 匠心套装标签：SetBonusService 靠这两个标签判定共鸣档位，加新匠心装备只要往这里加一行
MASTERWORK_ARMOR = [f"godsmith:{n}" for n in (
    "masterwork_everfrost", "masterwork_emberheart", "masterwork_earthroot", "masterwork_windstride",
)]
MASTERWORK_WEAPON = ["godsmith:masterwork_mountain"]
dump(DATA / "godsmith/tags/item/masterwork_armor.json", {"values": MASTERWORK_ARMOR})
dump(DATA / "godsmith/tags/item/masterwork_weapon.json", {"values": MASTERWORK_WEAPON})

AFFIXABLE = ["minecraft:" + n for n in SWORDS + TOOLS + ARMOR] + [
    "minecraft:bow", "minecraft:crossbow", "minecraft:trident", "minecraft:shield", "minecraft:elytra",
    "minecraft:mace",              # 原版重锤
    "godsmith:forging_hammer",     # 神匠锻造锤（手写在本模组命名空间里）
] + MASTERWORK_ARMOR + MASTERWORK_WEAPON   # 匠心五件套同样可以附词条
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


# ---------------------------------------------------------------- 矿石（M2-A）
# 一张表驱动 24 个矿的全部文件：方块状态/模型/物品模型/掉落表/语言/标签/熔炼配方。
# 为什么用表：24 个矿只有「底图、掉落物、挖掘等级、炉级、原料比」不同，
# 手写 24×7 个文件必然漏一处（漏了不会报错，只会「挖了没东西」或「模型变成紫黑方块」）。
# 字段：矿 id, 中文, 英文, 挖掘等级(stone/iron/diamond), 掉落物, 是否吃时运
ORE_SPECS = [
    ("bauxite_ore", "铝土矿", "Bauxite Ore", "stone", "godsmith:raw_aluminium", True),
    ("deepslate_bauxite_ore", "深层铝土矿", "Deepslate Bauxite Ore", "stone", "godsmith:raw_aluminium", True),
    ("magnesite_ore", "菱镁矿", "Magnesite Ore", "stone", "godsmith:raw_magnesium", True),
    ("zinc_ore", "锌矿", "Zinc Ore", "stone", "godsmith:raw_zinc", True),
    ("deepslate_zinc_ore", "深层锌矿", "Deepslate Zinc Ore", "stone", "godsmith:raw_zinc", True),
    ("galena_ore", "方铅矿", "Galena Ore", "iron", "godsmith:raw_lead", True),
    ("deepslate_galena_ore", "深层方铅矿", "Deepslate Galena Ore", "iron", "godsmith:raw_lead", True),
    ("silver_ore", "银矿", "Silver Ore", "iron", "godsmith:raw_silver", True),
    ("deepslate_silver_ore", "深层银矿", "Deepslate Silver Ore", "iron", "godsmith:raw_silver", True),
    ("nickel_ore", "镍矿", "Nickel Ore", "iron", "godsmith:raw_nickel", True),
    ("deepslate_nickel_ore", "深层镍矿", "Deepslate Nickel Ore", "iron", "godsmith:raw_nickel", True),
    ("cobalt_ore", "钴矿", "Cobalt Ore", "diamond", "godsmith:raw_cobalt", True),
    ("chromite_ore", "铬铁矿", "Chromite Ore", "diamond", "godsmith:raw_chromium", True),
    ("ilmenite_ore", "钛铁矿", "Ilmenite Ore", "diamond", "godsmith:raw_titanium", True),
    ("osmium_ore", "锇矿", "Osmium Ore", "diamond", "godsmith:raw_osmium", True),
    ("wolframite_ore", "黑钨矿", "Wolframite Ore", "diamond", "godsmith:raw_tungsten", True),
    ("platinum_ore", "铂矿", "Platinum Ore", "diamond", "godsmith:raw_platinum", True),
    ("iridium_ore", "铱矿", "Iridium Ore", "diamond", "godsmith:raw_iridium", True),
    # 锡：本模组直接掉锭（没有 raw_tin），所以它走「吃时运的普通矿」但掉落物是锭
    ("tin_ore", "锡矿", "Tin Ore", "stone", "godsmith:tin_ingot", True),
    ("deepslate_tin_ore", "深层锡矿", "Deepslate Tin Ore", "stone", "godsmith:tin_ingot", True),
    # 天地造物矿：固定掉 1 个、不吃时运（掉落表里不写 apply_bonus，时运自然无效）
    ("star_ore", "星辰矿", "Star Ore", "diamond", "godsmith:palm_star", False),
    ("true_fire_ore", "真火团", "True Fire Ore", "diamond", "godsmith:true_fire_shard", False),
    ("primordial_ore", "原初矿", "Primordial Ore", "diamond", "godsmith:primordial_metal", False),
    ("earth_vein_ore", "地脉矿", "Earth Vein Ore", "diamond", "godsmith:earth_vein", False),
]

ORE_IDS = [spec[0] for spec in ORE_SPECS]

# 每种矿「挖掘等级 → 需要哪把镐」的标签文件（原版就是这样表达「石镐/铁镐/钻石镐」的）
_NEEDS_TAG = {
    "stone": "minecraft:needs_stone_tool",
    "iron": "minecraft:needs_iron_tool",
    "diamond": "minecraft:needs_diamond_tool",
}

_ORE_BY_TOOL = {"stone": [], "iron": [], "diamond": []}
_ORE_IDS_FOR_PICKAXE = []

# 石镐能挖的矿用不到 needs_stone_tool（原版只给「木镐挖不动」的东西加），但显式写出更清楚：
# needs_* 标签 = 「低于这把镐就挖不出东西」，所以石镐矿也要写 needs_stone_tool。
for _ore_id, _zh, _en, _tool, _drop, _fortune in ORE_SPECS:
    # 1) 方块状态 + 模型（六面同图，与原版矿一致）
    dump(ASSETS / f"blockstates/{_ore_id}.json",
         {"variants": {"": {"model": f"godsmith:block/{_ore_id}"}}})
    dump(ASSETS / f"models/block/{_ore_id}.json",
         {"parent": "minecraft:block/cube_all",
          "textures": {"all": f"godsmith:block/{_ore_id}"}})
    dump(ASSETS / f"models/item/{_ore_id}.json", {"parent": f"godsmith:block/{_ore_id}"})

    # 2) 掉落表：精准采集 → 方块本身；否则 → 掉落物（普通矿再叠时运与爆炸衰减）
    _silk = {
        "type": "minecraft:item",
        "name": f"godsmith:{_ore_id}",
        "conditions": [{
            "condition": "minecraft:match_tool",
            "predicate": {"predicates": {"minecraft:enchantments": [{
                "enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}},
        }],
    }
    _normal_functions = []
    if _fortune:
        _normal_functions.append({"function": "minecraft:apply_bonus",
                                  "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"})
    _normal_functions.append({"function": "minecraft:explosion_decay"})
    _normal = {"type": "minecraft:item", "name": _drop, "functions": _normal_functions}
    dump(DATA / f"godsmith/loot_table/blocks/{_ore_id}.json", {
        "type": "minecraft:block",
        "random_sequence": f"godsmith:blocks/{_ore_id}",
        "pools": [{
            "rolls": 1,
            "bonus_rolls": 0,
            "entries": [{"type": "minecraft:alternatives", "children": [_silk, _normal]}],
        }],
    })

    # 3) 语言文件与挖掘标签
    ZH[f"block.godsmith.{_ore_id}"] = _zh
    EN[f"block.godsmith.{_ore_id}"] = _en
    _ORE_BY_TOOL[_tool].append(f"godsmith:{_ore_id}")
    _ORE_IDS_FOR_PICKAXE.append(f"godsmith:{_ore_id}")

for _tool, _values in _ORE_BY_TOOL.items():
    # 用 merge 而不是 dump：needs_* 标签里还有 gen_block_set.py 写的方块条目，
    # 直接 dump 会把它们整段吃掉（那几个方块就变成「木镐也能挖」，而且不报错）。
    merge_tag(DATA / f"minecraft/tags/block/{_NEEDS_TAG[_tool].split(':')[1]}.json", _values)

# 4) 常见标签（c:ores / c:raw_materials / c:ingots）：别的模组/配方靠这些标签找我们的矿，
#    写错命名空间会静默不生效，所以这里统一用 data/c/tags/... 而不是 data/godsmith/tags/...
_METAL_ORES = {
    "aluminium": ["bauxite_ore", "deepslate_bauxite_ore"],
    "magnesium": ["magnesite_ore"],
    "zinc": ["zinc_ore", "deepslate_zinc_ore"],
    "lead": ["galena_ore", "deepslate_galena_ore"],
    "silver": ["silver_ore", "deepslate_silver_ore"],
    "nickel": ["nickel_ore", "deepslate_nickel_ore"],
    "cobalt": ["cobalt_ore"],
    "chromium": ["chromite_ore"],
    "titanium": ["ilmenite_ore"],
    "osmium": ["osmium_ore"],
    "tungsten": ["wolframite_ore"],
    "platinum": ["platinum_ore"],
    "iridium": ["iridium_ore"],
    "tin": ["tin_ore", "deepslate_tin_ore"],
}
for _metal, _ores in _METAL_ORES.items():
    _block_values = [f"godsmith:{ore}" for ore in _ores]
    dump(DATA / f"c/tags/block/ores/{_metal}.json", {"values": _block_values})
    dump(DATA / f"c/tags/item/ores/{_metal}.json", {"values": _block_values})
    dump(DATA / f"c/tags/item/ingots/{_metal}.json", {"values": [f"godsmith:{_metal}_ingot"]})
    if f"godsmith:raw_{_metal}" in [spec[4] for spec in ORE_SPECS]:
        dump(DATA / f"c/tags/item/raw_materials/{_metal}.json", {"values": [f"godsmith:raw_{_metal}"]})

dump(DATA / "c/tags/block/ores.json",
     {"values": [f"#c:ores/{metal}" for metal in _METAL_ORES]})

# 5) 熔炼：粗矿 → 锭（材料熔炉按熔点定炉级与原料比；1:1 的金属同时给原版熔炉/高炉配方）
#    炉级/原料比来自 docs/内容清单.md §二·J 的熔点表。
METAL_SMELTING = {
    # 金属: (材料熔炉炉级, 每 1 锭消耗的粗矿数)
    "aluminium": (1, 1),
    "magnesium": (1, 1),
    "zinc": (1, 1),
    "lead": (1, 2),
    "silver": (2, 1),
    "nickel": (2, 1),
    "cobalt": (3, 1),
    "chromium": (3, 1),
    "titanium": (3, 2),
    "osmium": (3, 2),
    "tungsten": (3, 2),
    "platinum": (4, 2),
    "iridium": (4, 3),
}

for _metal, (_tier, _ratio) in METAL_SMELTING.items():
    # 材料熔炉：粗矿 → 锭（200 刻）
    dump(DATA / f"godsmith/recipe/material_furnace/raw_{_metal}_to_{_metal}_ingot.json", {
        "type": "godsmith:material_furnace",
        "input": {"item": f"godsmith:raw_{_metal}"},
        "result": {"id": f"godsmith:{_metal}_ingot", "count": 1},
        "ticks": 200,
        "tier": _tier,
        "input_count": _ratio,
        "experience": 0.7,
    })
    # 矿石直接进材料熔炉（400 刻，懒得磨粗矿时的替代路径；深板岩版同炉级）
    for _ore in _METAL_ORES[_metal]:
        dump(DATA / f"godsmith/recipe/material_furnace/{_ore}_to_{_metal}_ingot.json", {
            "type": "godsmith:material_furnace",
            "input": {"item": f"godsmith:{_ore}"},
            "result": {"id": f"godsmith:{_metal}_ingot", "count": 1},
            "ticks": 400,
            "tier": _tier,
            "input_count": _ratio,
            "experience": 0.7,
        })
    # 1:1 的金属额外支持原版熔炉（200 刻）与高炉（100 刻）——原版熔炉不给 input_count，
    # 2:1/3:1 的金属只能走材料熔炉，否则会出现「一份粗矿凭空变一锭」的资源漏洞
    if _ratio == 1:
        dump(DATA / f"godsmith/recipe/{_metal}_ingot_from_smelting.json", {
            "type": "minecraft:smelting",
            "category": "misc",
            "ingredient": {"item": f"godsmith:raw_{_metal}"},
            "result": {"id": f"godsmith:{_metal}_ingot", "count": 1},
            "experience": 0.7,
            "cookingtime": 200,
        })
        dump(DATA / f"godsmith/recipe/{_metal}_ingot_from_blasting.json", {
            "type": "minecraft:blasting",
            "category": "misc",
            "ingredient": {"item": f"godsmith:raw_{_metal}"},
            "result": {"id": f"godsmith:{_metal}_ingot", "count": 1},
            "experience": 0.7,
            "cookingtime": 100,
        })

# ---------------------------------------------------------------- 材料熔炉核心（多方块机器的唯一核心方块）
# 方块状态用 tier 0~4 表示「未成型 / 一~四级」；四个变体共用同一个模型，
# 后续要按等级换材质时，只要在这里指向不同模型即可，Java 侧不用改。
dump(ASSETS / "models/item/material_furnace_core.json",
     {"parent": "godsmith:block/material_furnace_core"})
# 六面各自贴图：北面 = 炉口正面（高炉格栅改造 + 炉火），南面 = 燃料运输口
# 正面有两张：front = 工作中（炉火通明），front_off = 空闲（熄火）。
# 两张图由 tools/gen_textures.py 的 vanilla_texture 从原版高炉正面改造而来（美术会话产出）。
_FURNACE_CORE_TEXTURES = {
    "particle": "godsmith:block/material_furnace_core",
    "south": "godsmith:block/material_furnace_core_back",
    "east": "godsmith:block/material_furnace_core_side",
    "west": "godsmith:block/material_furnace_core_side",
    "up": "godsmith:block/material_furnace_core_top",
    "down": "godsmith:block/material_furnace_core_top",
}
dump(ASSETS / "models/block/material_furnace_core.json",
     {"parent": "minecraft:block/cube",
      "textures": {**_FURNACE_CORE_TEXTURES,
                   "north": "godsmith:block/material_furnace_core_front"}})
# 空闲版：只换北面。
# 为什么不给方块实体做动态贴图？模型只能由 blockstate 选，方块实体改不了「这一面用哪张图」；
# 所以「烧着 vs 熄火」必须落成两个模型 + 一个 boolean 方块状态（ACTIVE）。
dump(ASSETS / "models/block/material_furnace_core_off.json",
     {"parent": "minecraft:block/cube",
      "textures": {**_FURNACE_CORE_TEXTURES,
                   "north": "godsmith:block/material_furnace_core_front_off"}})
# blockstate：tier 0~4 × facing 4，facing 决定北面（炉口）转到哪一侧
# ---- 真火岩浆块：六面同图（用户要求「继承岩浆块特性」，视觉上就是烫红的岩浆块） ----
dump(ASSETS / "models/block/truefire_magma_block.json",
     {"parent": "minecraft:block/cube_all",
      "textures": {"all": "godsmith:block/truefire_magma_block"}})
dump(ASSETS / "models/item/truefire_magma_block.json",
     {"parent": "godsmith:block/truefire_magma_block"})
dump(ASSETS / "blockstates/truefire_magma_block.json",
     {"variants": {"": {"model": "godsmith:block/truefire_magma_block"}}})
dump(DATA / "godsmith/loot_table/blocks/truefire_magma_block.json", {
    "type": "minecraft:block",
    "pools": [{
        "rolls": 1,
        "entries": [{"type": "minecraft:item", "name": "godsmith:truefire_magma_block"}],
        "conditions": [{"condition": "minecraft:survives_explosion"}],
    }],
})

# ---- 真火碎片 / 真火岩浆块配方：真火碎片 + 岩浆块 无序合成 ----
# 注：用户希望「三级熔炉炼制」，但现有 material_furnace 配方只有单输入 input;
# 要两个材料进炉必须先给配方加 catalyst 字段 + 菜单第三个槽，留到下一步。
# 真火岩浆块：三级材料熔炉、真火碎片 + 岩浆块（催化剂槽） —— 原来是无序合成，按用户要求改成熔炉炼制
dump(DATA / "godsmith/recipe/material_furnace/truefire_magma_block.json", {
    "type": "godsmith:material_furnace",
    "input": {"item": "godsmith:true_fire_shard"},
    "catalyst": {"item": "minecraft:magma_block"},
    "result": {"id": "godsmith:truefire_magma_block", "count": 1},
    "ticks": 200,
    "tier": 3,
    "experience": 1.0,
})

dump(ASSETS / "blockstates/material_furnace_core.json", {
    "variants": {
        # 组合 = tier(0~4) × facing(4) × active(2) = 40 个变体。
        # 变体必须**全覆盖**：漏掉任何一个 combo，游戏里就变成紫黑缺失模型，
        # 而「active 只在熔炼中为 true」意味着玩家绝大多数时间看到的是 false 那半边。
        f"facing={facing},tier={tier},active={'true' if active else 'false'}":
            {"model": "godsmith:block/material_furnace_core" if active
                      else "godsmith:block/material_furnace_core_off", "y": yaw}
        for tier in range(5)
        for facing, yaw in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
        for active in (False, True)
    },
})

# 外壳标签：四级各一套（用户 2026-12-06 定的「每一级重新建造」：
# 外壳材料随级变化，玩家拿哪一级的砖点核心就搭哪一级）。
# 现在用原版方块占位，等 134 方块体系落地后只改这里的清单，Java 代码不用动。
_FURNACE_CASING = {
    "tier1": [
        "minecraft:stone_bricks",
        "minecraft:cracked_stone_bricks",
        "minecraft:mossy_stone_bricks",
        "minecraft:chiseled_stone_bricks",
        "minecraft:bricks",
    ],
    # 二级：耐火砖系（占位用下界砖）
    "tier2": [
        "minecraft:nether_bricks",
        "minecraft:red_nether_bricks",
        "minecraft:cracked_nether_bricks",
        "minecraft:chiseled_nether_bricks",
    ],
    # 三级：玄石砖系（占位用深板岩瓦 + 黑石砖）
    "tier3": [
        "minecraft:polished_blackstone_bricks",
        "minecraft:cracked_polished_blackstone_bricks",
        "minecraft:deepslate_tiles",
        "minecraft:cracked_deepslate_tiles",
    ],
    # 四级：下界合金砖系（占位用黑石 / 镀金黑石）
    "tier4": [
        "minecraft:blackstone",
        "minecraft:polished_blackstone",
        "minecraft:gilded_blackstone",
    ],
}

for _tier, _values in _FURNACE_CASING.items():
    dump(DATA / f"godsmith/tags/block/furnace_casing/{_tier}.json", {"values": _values})

# 联合标签：任何一级的外壳都算（判断「手里这东西能不能搭炉子」用）
dump(DATA / "godsmith/tags/block/furnace_casing.json", {
    "values": [f"#godsmith:furnace_casing/{tier}" for tier in _FURNACE_CASING]
})

# 熔炼配方：粗矿 → 锭（200 刻）；矿石直接炼（400 刻，作为懒得挖粗矿时的替代路径）
_MATERIAL_FURNACE_RECIPES = {
    "raw_iron_to_iron_ingot": ("minecraft:raw_iron", "minecraft:iron_ingot", 200, 1),
    "raw_copper_to_copper_ingot": ("minecraft:raw_copper", "minecraft:copper_ingot", 200, 1),
    "raw_gold_to_gold_ingot": ("minecraft:raw_gold", "minecraft:gold_ingot", 200, 1),
    "iron_ore_to_iron_ingot": ("minecraft:iron_ore", "minecraft:iron_ingot", 400, 1),
    "deepslate_iron_ore_to_iron_ingot": ("minecraft:deepslate_iron_ore", "minecraft:iron_ingot", 400, 1),
    "copper_ore_to_copper_ingot": ("minecraft:copper_ore", "minecraft:copper_ingot", 400, 1),
    "gold_ore_to_gold_ingot": ("minecraft:gold_ore", "minecraft:gold_ingot", 400, 1),
}
for _id, (_in, _out, _ticks, _tier) in _MATERIAL_FURNACE_RECIPES.items():
    dump(DATA / f"godsmith/recipe/material_furnace/{_id}.json", {
        "type": "godsmith:material_furnace",
        "input": {"item": _in},
        "result": {"id": _out, "count": 1},
        "ticks": _ticks,
        "tier": _tier,
    })

# 回炉配方（mode=refine）：坯/锭 + 催化剂（可选）+ 160 刻，8% 概率出炉渣（forge.slagChance）
_REFINE_RECIPES = {
    "refine_iron_billet_to_steel_ingot": ("godsmith:iron_billet", "minecraft:coal", "godsmith:steel_ingot", 160, 1),
    "refine_copper_billet_to_bronze_ingot": ("godsmith:copper_billet", "minecraft:iron_ingot", "godsmith:bronze_ingot", 160, 1),
    "refine_steel_ingot_to_refined_iron": ("godsmith:steel_ingot", "minecraft:coal", "godsmith:refined_iron_ingot", 160, 2),
    "refine_refined_iron_to_obsidian": ("godsmith:refined_iron_ingot", "minecraft:obsidian", "godsmith:obsidian_ingot", 160, 3),
    "refine_obsidian_to_netherite": ("godsmith:obsidian_ingot", "minecraft:blaze_powder", "godsmith:netherite_billet", 160, 3),
    "refine_mithril_to_starmetal": ("godsmith:mithril_ingot", "minecraft:amethyst_shard", "godsmith:starmetal_ingot", 160, 4),
}
for _rid, (_in, _cat, _out, _ticks, _tier) in _REFINE_RECIPES.items():
    dump(DATA / f"godsmith/recipe/material_furnace/{_rid}.json", {
        "type": "godsmith:material_furnace",
        "input": {"item": _in},
        "catalyst": {"item": _cat},
        "result": {"id": _out, "count": 1},
        "ticks": _ticks,
        "tier": _tier,
        "experience": 0.7,
        "mode": "refine",
    })

merge_tag(DATA / "minecraft/tags/block/mineable/pickaxe.json",
          ["godsmith:enhancement_table", "godsmith:material_furnace_core",
           "godsmith:truefire_magma_block"]
          + [f"godsmith:{ore}" for ore in ORE_IDS])

# ---- 真火熔岩：流体方块 + 桶 ----
# 流体方块不给方块模型，只给 particle 贴图（原版 block/lava.json 也是这么写的），
# 真正的流动外观由 FluidRenderer 按 FluidType 的客户端扩展贴图来画
dump(ASSETS / "blockstates/true_fire_lava.json",
     {"variants": {"": {"model": "godsmith:block/true_fire_lava"}}})
dump(ASSETS / "models/block/true_fire_lava.json",
     {"textures": {"particle": "godsmith:block/true_fire_lava_still"}})
dump(ASSETS / "models/item/true_fire_lava_bucket.json",
     {"parent": "minecraft:item/generated",
      "textures": {"layer0": "godsmith:item/true_fire_lava_bucket"}})

# 燃料时长走 NeoForge 数据包数据图：2,000,000 刻 = 10000 件物品（原版岩浆桶 = 20000 刻 = 100 件）
dump(DATA / "neoforge/data_maps/item/furnace_fuels.json", {
    "values": {
        "godsmith:true_fire_lava_bucket": {"burn_time": 2000000},
    },
})
# ---------------------------------------------------------------- 世界生成（M2-A / A3）
# 三件套：configured_feature（长什么样）→ placed_feature（长在哪）→ biome_modifier（加进哪些群系）。
# 三者缺一：游戏不报错、矿就是不生成 —— 所以每个矿都用同一张表生成，避免手抄漏字段。
#
# 关于「原版 tag 会连带替换别的方块」：stone_ore_replaceables 含 stone/granite/diorite/andesite，
# deepslate_ore_replaceables 含 deepslate/tuff。跟着原版走的好处是玩家在花岗岩里也能挖到矿，
# 和原版体验一致；所以这里刻意**不**改成只匹配 stone。
_STONE = {"predicate_type": "minecraft:tag_match", "tag": "minecraft:stone_ore_replaceables"}
_DEEPSLATE = {"predicate_type": "minecraft:tag_match", "tag": "minecraft:deepslate_ore_replaceables"}
_NETHER = {"predicate_type": "minecraft:tag_match", "tag": "minecraft:base_stone_nether"}
# 注意：原版**没有** end_stone_ore_replaceables 这个标签（只有 stone_ / deepslate_ 两个 ore_replaceables），
# 写成 tag_match 会解析成空集合 → 特征一块都放不出来且不报错（末地 0 矿就是这么来的）。
# 所以末地必须用 block_match 精确匹配末地石。
_END = {"predicate_type": "minecraft:block_match", "block": "minecraft:end_stone"}

# (feature_id, [(矿方块 id, 替换目标)], 矿脉大小, 每区块次数, y_min, y_max, 稀有度分母, 维度)
# 稀有度分母 1 = 每区块都尝试；>1 表示「平均每 N 个区块才尝试一次」（原版 rarity_filter）
#
# 数量口径（2026-12-06 用户要求「普通矿更广泛，参考原版铁/铜/金与 Mek/AE2」）：
#   原版 iron_upper 是 count=90 / size=9（Y80~384），copper 是 count=16 / size=9，gold 是 count=4 / size=9；
#   所以「每区块 3~5 次、size 5」在 1.21 里是非常贫的。这里把每种金属都拆成「浅层大脉 + 深层小脉」两档，
#   count 取 6~14（原版铜的 0.4~0.9 倍），size 取 4~9，稀有金属再把稀有度分母压到 2~3（原来 3/6/8 基本等于不刷）。
#   需要注意：矿石总量还受「可替换方块体积」限制，Y 区间越窄、能放下的矿脉越少。
# 改过 feature id 之后，旧的 configured_feature/placed_feature JSON 不会自动消失，
# 会留在数据包里造成「明明改了却没生效」的错觉；生成前先清掉我们自己的三个目录。
for _dir in ("configured_feature", "placed_feature"):
    for _old in (DATA / f"godsmith/worldgen/{_dir}").glob("*.json"):
        _old.unlink()
for _old in (DATA / "godsmith/neoforge/biome_modifier").glob("ore_*.json"):
    _old.unlink()

ORE_WORLDGEN = [
    # ---- 主世界：常见金属（浅层 + 深层两档，和原版 iron_upper/iron_middle 同一思路）----
    ("aluminium_ore_upper", [("bauxite_ore", _STONE), ("deepslate_bauxite_ore", _DEEPSLATE)], 9, 14, 40, 140, 1, "overworld"),
    ("aluminium_ore_lower", [("bauxite_ore", _STONE), ("deepslate_bauxite_ore", _DEEPSLATE)], 8, 8, -32, 40, 1, "overworld"),
    ("magnesium_ore", [("magnesite_ore", _STONE)], 8, 12, -16, 120, 1, "overworld"),
    ("zinc_ore", [("zinc_ore", _STONE), ("deepslate_zinc_ore", _DEEPSLATE)], 9, 14, -24, 110, 1, "overworld"),
    ("zinc_ore_deep", [("deepslate_zinc_ore", _DEEPSLATE)], 7, 8, -60, -24, 1, "overworld"),
    ("lead_ore", [("galena_ore", _STONE), ("deepslate_galena_ore", _DEEPSLATE)], 8, 10, -48, 72, 1, "overworld"),
    ("lead_ore_deep", [("deepslate_galena_ore", _DEEPSLATE)], 6, 6, -64, -40, 1, "overworld"),
    ("silver_ore", [("silver_ore", _STONE), ("deepslate_silver_ore", _DEEPSLATE)], 7, 8, -32, 80, 1, "overworld"),
    ("silver_ore_deep", [("deepslate_silver_ore", _DEEPSLATE)], 6, 5, -64, -32, 1, "overworld"),
    ("nickel_ore", [("nickel_ore", _STONE), ("deepslate_nickel_ore", _DEEPSLATE)], 7, 8, -56, 56, 1, "overworld"),
    # ---- 稀有金属：稀有度从 3/6/8 压到 2~3，否则新区块里几乎碰不到 ----
    ("chromium_ore", [("chromite_ore", _DEEPSLATE)], 6, 8, -60, -16, 1, "overworld"),
    ("chromium_ore_shallow", [("chromite_ore", _DEEPSLATE)], 4, 3, -40, 10, 2, "overworld"),
    ("titanium_ore", [("ilmenite_ore", _DEEPSLATE)], 6, 8, -60, -20, 1, "overworld"),
    ("titanium_ore_shallow", [("ilmenite_ore", _DEEPSLATE)], 4, 3, -32, 4, 2, "overworld"),
    ("osmium_ore", [("osmium_ore", _DEEPSLATE)], 5, 6, -60, -24, 2, "overworld"),
    ("tungsten_ore", [("wolframite_ore", _DEEPSLATE)], 5, 6, -60, -28, 2, "overworld"),
    ("platinum_ore", [("platinum_ore", _DEEPSLATE)], 4, 4, -60, -24, 3, "overworld"),
    # ---- 下界 / 末地 ----
    ("cobalt_ore", [("cobalt_ore", _NETHER)], 6, 8, 8, 64, 1, "nether"),
    ("cobalt_ore_high", [("cobalt_ore", _NETHER)], 4, 5, 64, 110, 1, "nether"),
    # 铱在末地：主岛也要有（否则玩家得先跑外岛），稀有度 3
    ("iridium_ore", [("iridium_ore", _END)], 4, 4, 20, 72, 3, "end"),
    # ---- 锡矿：单独 biome_modifier（带兼容条件），别的模组已有锡时整条不加载 ----
    ("tin_ore", [("tin_ore", _STONE), ("deepslate_tin_ore", _DEEPSLATE)], 8, 12, -16, 110, 1, "overworld_tin"),
    ("tin_ore_deep", [("deepslate_tin_ore", _DEEPSLATE)], 6, 7, -56, -16, 1, "overworld_tin"),
    # ---- 天地造物矿（保持稀有：它们是「一件匠心之作对应一种」的，不能像普通矿那样铺）----
    # 末地外岛实际地形高度约 y50~80，原设计写的 Y100–140 会落在空气里（生成不到任何东西），
    # 这里按真实地形改成 50~78，并把群系限制到外岛（主岛不含，避免刷在出生岛）。
    # count 用 IntProvider 的 uniform 形态：min/max 必须在对象**顶层**，嵌套一层 value 会解析失败
    # （报错长这样：Failed to parse either. First: Not a number ... Second: No key max_inclusive in Map）。
    ("star_ore", [("star_ore", _END)], 3, {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 4}, 50, 78, 1, "end_outer"),
    ("true_fire_ore", [("true_fire_ore", _NETHER)], 4, 2, 28, 40, 1, "nether"),
    # 原初矿 = **主世界**深板岩层（用户 2026-12-06 纠正：这条矿从一开始就设定在主世界，
    # 上一版误放到下界了）。位置取砧面最下层 y −60…−32，只替换深板岩；
    # 稀有度用 rarity_filter=4，即约四分之一区块才有一处、每处 2 块 ——
    # 天地造物里最稀的一档（地脉矿在主世界 −40…0、3 次/区块，两者不会挤在同一层）。
    ("primordial_ore", [("primordial_ore", _DEEPSLATE)], 2, 1, -60, -32, 4, "overworld"),
    ("earth_vein_ore", [("earth_vein_ore", _DEEPSLATE)], 3, 3, -40, 0, 1, "overworld"),
]

# 维度 → (biome modifier 的 biomes 字段, 收集哪些 placed feature)
_ORE_BY_DIMENSION = {"overworld": [], "nether": [], "end": [], "end_outer": [], "overworld_tin": []}

for _fid, _targets, _size, _count, _ymin, _ymax, _rarity, _dim in ORE_WORLDGEN:
    # 1) configured_feature：矿脉长什么样（size + 替换目标列表）
    dump(DATA / f"godsmith/worldgen/configured_feature/{_fid}.json", {
        "type": "minecraft:ore",
        "config": {
            "discard_chance_on_air_exposure": 0.0,
            "size": _size,
            "targets": [{"state": {"Name": f"godsmith:{ore}"}, "target": target}
                        for ore, target in _targets],
        },
    })

    # 2) placed_feature：每区块试几次、在哪个高度、哪个群系（biome 过滤器必须放最后）
    _placement = [{"type": "minecraft:count", "count": _count}]
    if _rarity > 1:
        _placement.append({"type": "minecraft:rarity_filter", "chance": _rarity})
    _placement += [
        {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {
            "type": "minecraft:uniform",
            "min_inclusive": {"absolute": _ymin},
            "max_inclusive": {"absolute": _ymax},
        }},
        {"type": "minecraft:biome"},
    ]
    dump(DATA / f"godsmith/worldgen/placed_feature/{_fid}.json", {
        "feature": f"godsmith:{_fid}",
        "placement": _placement,
    })
    _ORE_BY_DIMENSION[_dim].append(f"godsmith:{_fid}")

# 3) biome_modifier：把 placed feature 加进对应维度的群系
#    路径必须是 data/<ns>/neoforge/biome_modifier/（写成 worldgen/biome_modifier 会静默不加载）
_BIOME_TARGET = {
    "overworld": "#minecraft:is_overworld",
    # 锡矿与主世界共用群系，但它是**单独一个** modifier，好挂兼容条件
    "overworld_tin": "#minecraft:is_overworld",
    "nether": "#minecraft:is_nether",
    "end": "#minecraft:is_end",
    # 末地外岛：主岛（the_end）不在列表里，避免星辰矿刷在出生岛
    "end_outer": ["minecraft:end_highlands", "minecraft:end_midlands",
                  "minecraft:end_barrens", "minecraft:small_end_islands"],
}
for _dim, _features in _ORE_BY_DIMENSION.items():
    if not _features:
        continue
    _modifier = {
        "type": "neoforge:add_features",
        "biomes": _BIOME_TARGET[_dim],
        "features": _features,
        "step": "underground_ores",
    }
    if _dim == "overworld_tin":
        # 数据包条目顶层的条件数组：条件不满足时这条 biome_modifier 整条不加载（log 里是 debug 级）
        _modifier["neoforge:conditions"] = [{"type": "godsmith:tin_ore_worldgen"}]
    dump(DATA / f"godsmith/neoforge/biome_modifier/ore_{_dim}.json", _modifier)

# ===== 材料档案：数据包注册表 godsmith:material =====
# 路径是 data/godsmith/godsmith/material/<id>.json（**双层 godsmith/**，和词条同一个坑：
# 少一层会落到 data/godsmith/material/，游戏不报错也不加载）。
# 这里描述「哪种物品算材料、几档、有哪些特性家族、一句话说明」，
# tooltip 的「品级 / 特性 / 描述」三行全部读这份数据，Java 里不写死任何材料名。

_MAT_TIER_ZH = {
    "inferior": "下品", "common": "中品", "superior": "上品", "exquisite": "极品",
    "epic": "史诗", "legendary": "传说", "world": "天地造物",
}
_MAT_TIER_EN = {
    "inferior": "Inferior", "common": "Common", "superior": "Superior", "exquisite": "Exquisite",
    "epic": "Epic", "legendary": "Legendary", "world": "Worldborn",
}
_TRAITS_ZH = {
    "hardenable": "可渗碳", "quenching": "可淬冷", "tough": "增韧", "arcane": "导魔",
    "heatproof": "耐热", "conductive": "导电", "dense": "致密", "corrosion_resistant": "抗腐蚀",
    "light": "轻量", "brittle": "脆", "heavy": "沉重", "toxic": "带毒", "bane": "杀伤",
    "wear_resistant": "耐磨", "flammable": "易燃", "elastic": "弹性", "fibrous": "纤维",
    "rot_resistant": "防腐", "blast": "爆裂", "dragon": "龙威", "star": "星辉",
    "gale": "疾风",
}
_TRAITS_EN = {
    "hardenable": "Case-hardenable", "quenching": "Quenchable", "tough": "Toughening",
    "arcane": "Arcane", "heatproof": "Heatproof", "conductive": "Conductive",
    "dense": "Dense", "corrosion_resistant": "Corrosion-resistant", "light": "Light",
    "brittle": "Brittle", "heavy": "Heavy", "toxic": "Toxic", "bane": "Bane",
    "wear_resistant": "Wear-resistant", "flammable": "Flammable", "elastic": "Elastic",
    "fibrous": "Fibrous", "rot_resistant": "Rot-resistant", "blast": "Blast",
    "dragon": "Dragon's Might", "star": "Starlight", "gale": "Gale",
}
for _k, _v in _MAT_TIER_ZH.items():
    ZH[f"material.godsmith.{_k}"] = _v
for _k, _v in _MAT_TIER_EN.items():
    EN[f"material.godsmith.{_k}"] = _v
for _k, _v in _TRAITS_ZH.items():
    ZH[f"trait.godsmith.{_k}"] = _v
for _k, _v in _TRAITS_EN.items():
    EN[f"trait.godsmith.{_k}"] = _v
ZH["tooltip.godsmith.material.tier"] = "品级：%s"
EN["tooltip.godsmith.material.tier"] = "Grade: %s"
ZH["tooltip.godsmith.material.traits"] = "特性：%s"
EN["tooltip.godsmith.material.traits"] = "Traits: %s"


def _material_profile(pid, target, tier, traits, zh_note, en_note, kind="item"):
    """写一份材料档案 JSON，并把三行 tooltip 需要的 lang 词条塞进 ZH/EN。"""
    entry = {kind: target, "tier": tier, "traits": list(traits),
             "note": f"material.godsmith.{pid}.desc"}
    dump(DATA / f"godsmith/godsmith/material/{pid}.json", entry)
    ZH[f"material.godsmith.{pid}.desc"] = zh_note
    EN[f"material.godsmith.{pid}.desc"] = en_note


# --- 主轴 12 种（本模组炼出来的锭/坯）---
_MAIN_MATERIALS = [
    ("iron_billet", "godsmith:iron_billet", "inferior", ("hardenable", "tough"),
     "未经渗碳的熟铁坯，含碳低、软，是所有铁基合金的起点。",
     "Low-carbon wrought iron. Soft, and the starting point of every iron alloy."),
    ("copper_billet", "godsmith:copper_billet", "inferior", ("conductive", "corrosion_resistant"),
     "纯铜坯，导电性极好，但太软，只能当底料或配青铜。",
     "Pure copper. Excellent conductor, too soft to hold an edge on its own."),
    ("tin_ingot", "godsmith:tin_ingot", "inferior", ("conductive",),
     "锡锭。单独用几乎没有强度，与铜坯按比例熔合才是青铜。",
     "Tin. Nearly useless alone; alloyed with copper it becomes bronze."),
    ("bronze_ingot", "godsmith:bronze_ingot", "common", ("tough", "corrosion_resistant"),
     "铜锡合金：比纯铜硬、比铁耐腐蚀，古代兵器的标准料。",
     "Copper-tin alloy. Harder than copper, more corrosion-resistant than iron."),
    ("steel_ingot", "godsmith:steel_ingot", "common", ("hardenable", "dense"),
     "渗碳后的钢锭，能淬硬，是通用武器与护甲的主力材料。",
     "Case-hardened steel. Takes a quench and holds an edge; the workhorse material."),
    ("refined_iron_ingot", "godsmith:refined_iron_ingot", "superior", ("hardenable", "tough"),
     "反复折叠锻打除去杂质的精铁，韧性与硬度都上了一档。",
     "Refined by repeated folding and forging. Noticeably tougher than plain steel."),
    ("obsidian_ingot", "godsmith:obsidian_ingot", "superior", ("tough", "heatproof"),
     "玄石熔铸的锭，极耐热、极难折断，敲上去像敲在石头上。",
     "Cast from obsidian. Extremely heatproof and hard to break."),
    ("mithril_ingot", "godsmith:mithril_ingot", "exquisite", ("arcane", "tough"),
     "秘银：轻、韧、能导魔，符文工艺的首选载体。",
     "Mithril. Light, tough, and highly arcane-conductive; the runesmith's favourite."),
    ("netherite_billet", "godsmith:netherite_billet", "epic", ("heatproof", "dense"),
     "下界合金坯，来自下界深处的高温高压，几乎不怕火与岩浆。",
     "Netherite billet. Forged under hellish heat; nearly immune to fire and lava."),
    ("starmetal_ingot", "godsmith:starmetal_ingot", "epic", ("quenching", "arcane"),
     "星陨锭，天外坠落时自带急冷，内部应力极不均匀，淬火效果惊人。",
     "Starmetal. Quenched by its own fall from the sky; quenches other metals superbly."),
    ("orichalcum_ingot", "godsmith:orichalcum_ingot", "legendary", ("arcane", "dense"),
     "山铜（精金）：传说中失传的合金，常温下泛着不自然的光泽。",
     "Orichalcum. A lost legendary alloy with an unnatural sheen."),
    ("primordial_metal", "godsmith:primordial_metal", "world", ("arcane", "heatproof", "dense"),
     "原初金属：世界成形之前就存在的物质，无法炼制，只能从原初矿里取出。",
     "Primordial metal. Predates the world itself; cannot be smelted, only mined."),
]
for _pid, _target, _tier, _traits, _zh, _en in _MAIN_MATERIALS:
    _material_profile(_pid, _target, _tier, _traits, _zh, _en)

# --- 传说材料分支 12 种（2026-12-06）：档位一律 legendary、特性来自上面那张表 ---
for _id, _zh, _en, _catalyst, _traits, _zh_note, _en_note in _LEGENDARY_MATERIALS:
    _material_profile(_id, f"godsmith:{_id}", "legendary", _traits, _zh_note, _en_note)

# --- 扩展金属 13 种（M2-A 落地）：只当主料/添加剂，不单独出装备 ---
_EXTRA_METAL_TRAITS = {
    "aluminium": ("inferior", ("light", "tough"), "轻而韧，做轻量化主料", "Light and tough; a lightweight base."),
    "magnesium": ("inferior", ("light", "flammable"), "极轻，但一遇高温就烧起来", "Very light, but burns readily."),
    "zinc": ("inferior", ("brittle",), "常温下脆，主要用来给铜或钢做镀层", "Brittle; mostly used to coat copper or steel."),
    "lead": ("common", ("heavy", "toxic"), "软而沉重，挡辐射、配重都靠它", "Soft and heavy; shielding and counterweights."),
    "silver": ("common", ("bane", "corrosion_resistant"), "对不死生物有额外杀伤，且几乎不锈", "Deadly to the undead and nearly rustproof."),
    "nickel": ("common", ("corrosion_resistant", "tough"), "耐蚀又韧，是不锈钢与白铜的关键", "Corrosion-resistant and tough; key to stainless steel."),
    "cobalt": ("superior", ("heatproof", "conductive"), "耐高温的蓝色金属，常见于下界", "Heatproof blue metal found in the Nether."),
    "chromium": ("superior", ("corrosion_resistant", "hardenable"), "让钢「不锈」的那一味，也能提高淬透性", "What makes steel stainless, and improves hardening."),
    "titanium": ("exquisite", ("light", "tough"), "又轻又强，航空级主料", "Light and strong; aerospace-grade base."),
    "osmium": ("exquisite", ("dense", "wear_resistant"), "密度极高、极耐磨，做重甲与刃口", "Extremely dense and wear-resistant; armour and edges."),
    "tungsten": ("epic", ("heatproof", "dense"), "熔点最高的金属之一，耐热主料", "One of the highest melting points; a heatproof base."),
    "platinum": ("epic", ("arcane", "corrosion_resistant"), "贵金属，导魔且永不腐蚀", "Precious, arcane-conductive, and never corrodes."),
    "iridium": ("epic", ("dense", "heatproof"), "最耐蚀的金属，几乎不与任何东西反应", "The most corrosion-proof metal known."),
}
for _metal, (_tier, _traits, _zh, _en) in _EXTRA_METAL_TRAITS.items():
    _material_profile(f"{_metal}_ingot", f"godsmith:{_metal}_ingot", _tier, _traits,
                      f"{_zh}（{_metal} 锭）。", f"{_en} ({_metal.title()} Ingot).")
    # 粗矿比锭低一档：还没经过熔炼提纯，特性相同但强度打折
    _raw_tier = {"common": "inferior", "superior": "common", "exquisite": "superior",
                 "epic": "exquisite"}.get(_tier, "inferior")
    _material_profile(f"raw_{_metal}", f"godsmith:raw_{_metal}", _raw_tier, _traits,
                      f"未提纯的{_metal}粗矿，只含少量金属，需要熔炼成锭。",
                      f"Unrefined {_metal} ore. Must be smelted into an ingot first.")

# --- 天地造物（可作材料的两种）---
_material_profile("palm_star", "godsmith:palm_star", "world", ("arcane", "dense"),
                  "掌中星辰：一小块被压缩的星空，握在手里仍在缓慢上浮。",
                  "A Palm Star: a compressed scrap of night sky that still drifts upward.")
_material_profile("true_fire_shard", "godsmith:true_fire_shard", "world", ("heatproof", "blast"),
                  "真火碎片：一小团不会熄灭的火，靠近就烫手。",
                  "A True Fire Shard: a scrap of flame that never goes out.")
_material_profile("earth_vein", "godsmith:earth_vein", "world", ("tough", "conductive"),
                  "地脉之核：大地脉络交汇处凝成的一颗核，裂缝里有东西在流动。",
                  "An Earth Vein core: the knot where ley lines meet, still flowing inside.")

# --- 原版物品：让「铁锭/钻石/煤」这些也能进铁砧的匹配逻辑，并在 tooltip 里有档位 ---
_VANILLA_MATERIALS = [
    ("iron_ingot", "common", ("hardenable", "tough"), "原版铁锭：含碳量低，可渗碳成钢。", "Vanilla iron ingot. Low carbon; can be case-hardened into steel."),
    ("copper_ingot", "inferior", ("conductive",), "原版铜锭：导电好、偏软。", "Vanilla copper ingot. Conductive but soft."),
    ("gold_ingot", "common", ("arcane", "corrosion_resistant"), "原版金锭：导魔、不锈，但太软。", "Vanilla gold ingot. Arcane and rustproof, but soft."),
    ("netherite_ingot", "epic", ("heatproof", "dense"), "原版下界合金锭：耐热致密。", "Vanilla netherite ingot. Heatproof and dense."),
    ("diamond", "epic", ("brittle", "arcane"), "钻石：极硬但脆，受力方向不对就崩。", "Diamond. Extremely hard but brittle; it chips under the wrong stress."),
    ("coal", "inferior", ("hardenable",), "煤：渗碳用的碳源。", "Coal. A carbon source for case-hardening."),
    ("charcoal", "inferior", ("hardenable",), "木炭：比煤更纯的渗碳碳源。", "Charcoal. A cleaner carbon source than coal."),
    ("obsidian", "superior", ("tough", "heatproof"), "黑曜石：耐热、难碎。", "Obsidian. Heatproof and hard to shatter."),
    ("amethyst_shard", "inferior", ("quenching", "arcane"), "紫水晶碎片：淬冷与导魔都能用。", "Amethyst shard. Useful for quenching and arcane work."),
    ("lapis_lazuli", "inferior", ("arcane",), "青金石：传统的导魔材料。", "Lapis lazuli. A traditional arcane material."),
    ("blaze_powder", "common", ("heatproof",), "烈焰粉：耐热添加剂。", "Blaze powder. A heatproof additive."),
    ("magma_cream", "common", ("heatproof",), "岩浆膏：黏稠耐热，常用于下界合金。", "Magma cream. Viscous and heatproof."),
    ("redstone", "common", ("conductive",), "红石：最强的导魔/导电粉末。", "Redstone. The strongest conductive powder."),
    ("glowstone_dust", "superior", ("arcane", "flammable"), "荧石粉：导魔，但怕火。", "Glowstone dust. Arcane, but burns."),
    ("blue_ice", "superior", ("quenching",), "蓝冰：淬冷首选，降温又快又匀。", "Blue ice. The best quenchant; cools fast and evenly."),
    ("leather", "inferior", ("tough",), "皮革：增韧、包柄用。", "Leather. For toughening and wrapping grips."),
    ("string", "inferior", ("tough",), "线：纤维增韧。", "String. Fibrous toughening."),
]
for _pid, _tier, _traits, _zh, _en in _VANILLA_MATERIALS:
    _material_profile(_pid, f"minecraft:{_pid}", _tier, _traits, _zh, _en)

# --- 第二批：只要有当材料用的可能就给档案（粒、木棍、烈焰棒、下界之星、龙蛋……）---
# 规则同 §二·A3：档位表示「当主料时能顶到哪一档」，特性决定它能给谁当添加剂。
_EXTRA_MATERIALS = [
    # 金属粒：比锭低两档，专门当「少量添加剂」用
    ("iron_nugget", "inferior", ("hardenable",), "铁粒：一小撮熟铁，渗碳试验的最小单位。", "Iron nugget. The smallest unit of wrought iron."),
    ("gold_nugget", "inferior", ("arcane", "corrosion_resistant"), "金粒：导魔添加剂，制符与纹饰常见。", "Gold nugget. A common arcane additive."),
    # 木与纤维
    ("stick", "inferior", ("fibrous", "flammable"), "木棍：纤维料，缠柄增韧最常见的选择。", "Stick. Fibrous and cheap; the usual choice for wrapping a grip."),
    ("bamboo", "inferior", ("fibrous", "flammable"), "竹子：中空纤维，轻但不耐烧。", "Bamboo. Hollow fibre: light, but it burns."),
    # 骨与皮革
    ("bone", "inferior", ("tough",), "骨头：煅烧后可做骨炭，也能磨粉增韧。", "Bone. Calcines into bone char, or grinds down for toughening."),
    ("scute", "common", ("tough",), "海龟鳞甲：天然甲片，耐冲击。", "Scute. Natural plating, impact-resistant."),
    ("phantom_membrane", "common", ("elastic", "light"), "幻翼膜：极轻且有弹性，做轻甲内衬。", "Phantom membrane. Light and elastic."),
    ("feather", "inferior", ("light",), "羽毛：轻量化添加剂。", "Feather. A lightweight additive."),
    ("slime_ball", "inferior", ("elastic",), "黏液球：弹性来源，也能当黏合剂。", "Slimeball. Elasticity, and a decent binder."),
    ("honeycomb", "inferior", ("tough",), "蜜脾：蜡质纤维，防水防腐。", "Honeycomb. Waxy fibre; waterproof and rot-resistant."),
    ("rotten_flesh", "inferior", ("rot_resistant", "toxic"), "腐肉：脏料，防腐但带毒，成功率会掉。", "Rotten flesh. Cheap and toxic: preserves, but costs success rate."),
    # 火与热
    ("blaze_rod", "superior", ("heatproof", "conductive"), "烈焰棒：耐高温又导电，下界合金的关键助熔剂。", "Blaze rod. Heatproof and conductive; key to netherite work."),
    ("quartz", "superior", ("heatproof",), "下界石英：耐高温的白色填料。", "Nether quartz. A heatproof white filler."),
    ("clay_ball", "inferior", ("heatproof",), "黏土球：烧成耐火砖的原料，退火时也能包覆。", "Clay ball. Fired into firebrick, or used to pack a piece for annealing."),
    ("flint", "inferior", ("brittle",), "燧石：硬而脆，开刃时用来刮削。", "Flint. Hard and brittle; used to scrape an edge."),
    # 宝石与魔法
    ("emerald", "superior", ("tough", "arcane"), "绿宝石：坚韧又导魔，通用添加剂。", "Emerald. Tough and arcane; a general-purpose additive."),
    ("echo_shard", "epic", ("arcane", "dense"), "回响碎片：远古城市的残响凝成，导魔极强。", "Echo shard. Condensed resonance from the ancient city."),
    ("ender_pearl", "common", ("arcane",), "末影珍珠：空间系导魔材料。", "Ender pearl. Spatial arcana."),
    ("ghast_tear", "superior", ("quenching", "arcane"), "恶魂之泪：淬冷与导魔兼具。", "Ghast tear. Both a quenchant and an arcane reagent."),
    ("prismarine_shard", "superior", ("tough",), "海晶碎片：海水凝成的硬质结晶。", "Prismarine shard. Hard crystal grown in seawater."),
    ("prismarine_crystals", "superior", ("arcane", "conductive"), "海晶灯结晶：导魔兼导电。", "Prismarine crystals. Arcane and conductive."),
    ("nautilus_shell", "common", ("tough",), "鹦鹉螺壳：天然螺旋结构，抗压。", "Nautilus shell. A natural spiral that resists pressure."),
    # 天地造物（原版两种）
    ("nether_star", "world", ("blast", "arcane"), "下界之星：最便宜的天地造物，爆裂而不稳。", "Nether star. The cheapest Worldborn relic: explosive and unstable."),
    ("dragon_egg", "world", ("dragon", "arcane"), "龙蛋：最强的天地造物，龙威凝于壳内。", "Dragon egg. The strongest Worldborn relic, holding a dragon's might."),
    # 第三批：1.21 新增与「生物掉落」里适合当材料的几件
    ("breeze_rod", "superior", ("light", "gale"), "旋风棒：风核凝成，极轻且带风压，做轻甲与飞行件最合适。", "Breeze rod. A condensed wind core: very light, and it carries a gale."),
    ("heavy_core", "epic", ("dense", "tough"), "沉重核心：试炼密室的守护块心，密度高到能改变重心。", "Heavy core. The heart of a trial-chamber guardian; dense enough to shift a blade's balance."),
    ("heart_of_the_sea", "epic", ("arcane", "quenching"), "海洋之心：深海祭坛的核心，导魔极强，也能当淬冷介质。", "Heart of the sea. An arcane core from the ocean monument, and a fine quenchant."),
    ("rabbit_hide", "inferior", ("fibrous", "elastic"), "兔子皮：薄而有弹性，做内衬与缠绳。", "Rabbit hide. Thin and elastic; good for lining and wrapping."),
    ("armadillo_scute", "common", ("tough", "dense"), "犰狳鳞甲：层叠甲片，轻而抗冲击。", "Armadillo scute. Layered plating: light, and it soaks impact."),
    ("shulker_shell", "superior", ("dense", "arcane"), "潜影壳：空间折叠的外壳，致密且导魔。", "Shulker shell. A folded-space shell: dense and arcane."),
]
for _pid, _tier, _traits, _zh, _en in _EXTRA_MATERIALS:
    _material_profile(_pid, f"minecraft:{_pid}", _tier, _traits, _zh, _en)


# 语言文件必须最后统一落盘：前面每一段都是往 ZH/EN 里 add 词条，
# 分散 dump 会让「后面才 add 的词条」静默丢失（矿石方块名曾因此全为空 = 游戏里显示 block.godsmith.xxx）
merge_lang(ASSETS / "lang/zh_cn.json", ZH)
merge_lang(ASSETS / "lang/en_us.json", EN)

print("数据文件生成完毕")
