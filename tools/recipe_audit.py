"""合成 / 锻造 / 战利品清单审计器（日程第 5 条）。

用法：
    python tools/recipe_audit.py            # 审计 + 重写 docs/合成锻造清单.md
    python tools/recipe_audit.py --check    # 只审计，不给任何物品「无来源」时退出码 0

它回答一个问题：**每个已经实装、玩家能看到的模组物品，玩家到底怎么拿到？**

判据（四类来源，缺一即「无来源」）：
  1. 配方产物  —— data/godsmith/recipe/**.json、material_furnace/**.json 里的 result / id
  2. 方块掉落  —— data/godsmith/loot_table/blocks/**.json 里的掉落物
  3. 战利品修饰 —— data/godsmith/loot_table/chests/**.json（经 loot_modifiers 注入原版箱子）
  4. 代码产出  —— 下面 CODE_SOURCED 白名单（方块实体/物品行为直接给的，没有 JSON 可查）

白名单里每一条都必须写清「谁产出、为什么不是配方」——这是防止「某个物品悄悄变成拿不到」的
唯一保险，也是这份清单比手写表格可靠的原因。
"""

from __future__ import annotations

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
DOC = ROOT / "docs/合成锻造清单.md"

# 代码产出（有 Java 逻辑直接给物品，数据侧查不到）。键支持 fnmatch 通配。
CODE_SOURCED = {
    "slag": "回炉失败产出（`MaterialFurnaceCoreBlockEntity`，概率 `forge.slagChance`）",
    "word_spirit": "回炉成功时附带，概率 `forge.essenceChance`（默认 20%）",
    "true_fire_lava_bucket": "真火熔岩流体装桶（`BucketItem`，不可合成）",
    "masterwork_everfrost": "Boss 首杀掉落 / 匠心灵铸（M2-C 实装，日程第 10 条）",
    "masterwork_emberheart": "同上",
    "masterwork_earthroot": "同上",
    "masterwork_windstride": "同上",
    "masterwork_mountain": "同上",
}
SPECIAL_CODEX_REASON = "特殊档书灵：只从 Boss 掉落 / 灵铸出，不进合成（设计见内容清单 §4.1）"


def mod_items() -> dict[str, str]:
    """lang 里的物品名键 = 玩家能看到的物品（不含 .desc 描述键）。返回 id → 中文名。"""
    zh = json.loads((RES / "assets/godsmith/lang/zh_cn.json").read_text(encoding="utf-8"))
    out = {}
    for key, name in zh.items():
        # 只收物品键：方块物品（block.godsmith.*）的「能不能拿到」属于方块体系，
        # 由 tools/report_art_assets.py 与 BlockSetSelfTest 覆盖，混进来会把「矿石块」也算成待补配方。
        if not key.startswith("item.godsmith.") or key.endswith(".desc"):
            continue
        out[key.split(".")[-1]] = name
    return out


def java_items() -> set[str]:
    """Java 里注册的物品 id（表驱动的也算）。"""
    ids: set[str] = set()
    for f in (ROOT / "src/main/java").rglob("*.java"):
        txt = f.read_text(encoding="utf-8", errors="ignore")
        for pat in (r'ITEMS\.register(?:Item|SimpleBlockItem|BlockItem)?\(\s*"([a-z0-9_]+)"',
                    r'material\(\s*"([a-z0-9_]+)"',
                    r'registerSimpleBlockItem\(\s*"([a-z0-9_]+)"'):
            ids.update(m.group(1) for m in re.finditer(pat, txt))
    return ids


def recipe_sources() -> dict[str, str]:
    """配方产物 → 来源说明（文件名 + 类型）。"""
    out: dict[str, str] = {}
    for p in (RES / "data/godsmith/recipe").rglob("*.json"):
        try:
            d = json.loads(p.read_text(encoding="utf-8"))
        except Exception:
            continue
        rtype = d.get("type", "?")
        result = d.get("result")
        target = None
        if isinstance(result, dict):
            target = result.get("id") or result.get("item")
        elif isinstance(result, str):
            target = result
        if not target:
            continue
        short = target.split(":", 1)[-1]
        # 归类别只看目录名：原版 smelting/blasting 也落在 recipe/ 根下，
        # 一律报「合成」会让「粗矿→锭」看起来像工作台配方（实测第一版就这样误导过）。
        kind = ("熔炉" if "material_furnace" in p.parts else
                "锻造台" if "smithing" in rtype else
                "熔炼" if rtype in ("minecraft:smelting", "minecraft:blasting", "minecraft:campfire_cooking", "minecraft:smoking") else
                "合成")
        # 用 as_posix()：Windows 反斜杠在 Markdown 行内代码里会被当成转义，读起来也突兀
        rel = p.relative_to(RES / 'data/godsmith/recipe').as_posix()
        out.setdefault(short, f"{kind}（`{rel}`）")
    return out


def loot_sources() -> dict[str, str]:
    """方块掉落 + 战利品箱子 → 来源说明。"""
    out: dict[str, str] = {}
    for p in (RES / "data/godsmith/loot_table").rglob("*.json"):
        s = p.read_text(encoding="utf-8")
        where = "方块掉落" if "blocks" in p.parts else "战利品箱"
        for m in re.finditer(r'"name"\s*:\s*"godsmith:([a-z0-9_]+)"', s):
            out.setdefault(m.group(1), f"{where}（`{p.relative_to(RES / 'data/godsmith/loot_table')}`）")
    return out


def main() -> int:
    items = mod_items()
    items_registered = java_items()
    # 表驱动注册里会出现模板前缀（例如 `material("raw_" + metal, ...)` 抽出 `raw_`），
    # 它不是一个真实 id，跳过；真实动态 id（raw_zinc…）由矿方块掉落表覆盖。
    all_ids = sorted(i for i in (set(items) | items_registered) if not i.endswith("_"))
    recipes = recipe_sources()
    loots = loot_sources()

    rows = []
    missing = []
    for i in all_ids:
        name = items.get(i, "（无 lang）")
        source = recipes.get(i) or loots.get(i) or CODE_SOURCED.get(i)
        if source is None and i.endswith("_codex"):
            source = SPECIAL_CODEX_REASON if i.split("_codex")[0] in SPECIAL_AFFIXES else None
        if source is None:
            missing.append((i, name))
            source = "**无来源（缺口）**"
        rows.append((i, name, source))

    if "--check" not in sys.argv:
        write_doc(rows, len(all_ids), len(missing))

    print(f"items={len(all_ids)} 有来源={len(all_ids) - len(missing)} 缺口={len(missing)}")
    for i, name in missing:
        print(f"  MISSING {i}  {name}")
    return 1 if missing else 0


def special_affixes() -> set[str]:
    out = set()
    d = RES / "data/godsmith/godsmith/affix"
    for p in d.glob("*.json"):
        try:
            if json.loads(p.read_text(encoding="utf-8")).get("rarity") == "special":
                out.add(p.stem)
        except Exception:
            pass
    return out


SPECIAL_AFFIXES = special_affixes()


def write_doc(rows, total: int, missing: int) -> None:
    # 「有中文名的物品」才是玩家真正在背包里认得出的那些；方块物品没 item.* 名字，
    # 只有 block.* 名字，单独计数并在表下说明，避免「统计 121 / 表里 101 行」看起来像漏数据。
    named = sum(1 for _i, name, _s in rows if name != "（无 lang）")
    lines = [
        "# 合成 / 锻造 / 战利品清单",
        "",
        "> **这份文件由 `tools/recipe_audit.py` 生成，不要手改。**",
        "> 改配方就改 `tools/gen_data.py`（合成）或配方 JSON（熔炉），然后跑：",
        "> `python tools/gen_data.py && python tools/recipe_audit.py`。",
        "",
        f"统计：模组物品 **{total}** 个，有获取路径 **{total - missing}** 个，"
        f"缺口 **{missing}** 个；下表列出其中 **{named}** 个有中文名的物品。",
        "",
        f"> 另外 {total - named} 个是**方块物品**（灯 / 栅栏 / 晶簇等，lang 键在 `block.godsmith.*`）："
        "挖方块就能拿到，其可得性由 `BlockSetSelfTest` 与战利品表覆盖，不在这里重复列。",
        "",
        "## 一、物品 → 获取路径",
        "",
        "| 物品 id | 中文名 | 怎么拿到 |",
        "| --- | --- | --- |",
    ]
    for i, name, source in rows:
        # 只列「有中文名的物品」。方块物品（灯/栅栏等）没有 item.godsmith.* 名字，
        # 它们的可得性由 BlockSetSelfTest + 战利品表覆盖，混进来只会让清单变成方块列表。
        if name == "（无 lang）":
            continue
        lines.append(f"| `{i}` | {name} | {source} |")
    lines += [
        "",
        "## 二、说明",
        "",
        "- 「合成」= `data/godsmith/recipe/*.json`（原版工作台）；「熔炉」= 材料熔炉（多方块）配方；",
        "  「锻造台」= 自定义 smithing 配方；「方块掉落」= 挖方块；「战利品箱」= 原版箱子注入。",
        "- 缺口为 0 表示：**每个玩家能看到的物品都有明确来源**。新增物品忘了给来源时，",
        "  跑一次这个脚本就会掉出来（退出码 1，可直接接进构建流程）。",
        "- 尚未实装的 15 件装备（青铜剑 / 钢甲 / 秘银镐…）不在本表 —— 它们还没有物品 id，",
        "  属于「装备贴图与 3D 建模」那条日程（用户日程第 3 条）。",
    ]
    DOC.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"已写入 {DOC.relative_to(ROOT)}")


if __name__ == "__main__":
    raise SystemExit(main())




