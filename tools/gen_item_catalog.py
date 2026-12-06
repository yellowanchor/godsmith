"""生成《物品图鉴》：每个物品的名称、贴图、用处、获取方式，工作台/熔炉配方画成图标网格。

为什么要有这个脚本：
- 模组物品已经 100+，手写文档一定会过期；图鉴必须能「跑一条命令重出」。
- 玩家要的是「这东西干什么用、怎么拿到」，所以每个物品卡片固定四块：贴图 + 名字/品级、
  用处（材料档案描述 + 它作为材料被谁用掉）、获取（配方/掉落/战利品）、配方图（工作台 3×3 或熔炉）。

输出：docs/物品图鉴.html（单文件、贴图内联 base64，双击就能看，也可以直接打印成 PDF）。
入口：python tools/gen_item_catalog.py
"""

from __future__ import annotations

import base64
import html
import io
import json
import pathlib
import re
import sys
import zipfile

from PIL import Image

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import recipe_audit as ra  # 复用「物品清单 + 来源」的唯一事实来源

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
OUT = ROOT / "docs/物品图鉴.html"

JAR = None
for _cand in sorted((ROOT / "build/moddev/artifacts").glob("*client-extra*")):
    try:
        JAR = zipfile.ZipFile(_cand)
        break
    except Exception:
        JAR = None

_ICON_CACHE: dict[str, str | None] = {}
_ICON_FRAMES: dict[str, int] = {}   # 每个图标来自几帧的动画贴图（1 = 静态）
LOOT_INDEX: dict[str, str] = {}   # 由 build() 填充：物品 id → 战利品来源
LANG_ZH: dict[str, str] = {}


# ---------------------------------------------------------------- 基础资源访问

def lang() -> dict[str, str]:
    global LANG_ZH
    if not LANG_ZH:
        LANG_ZH = json.loads((RES / "assets/godsmith/lang/zh_cn.json").read_text(encoding="utf-8"))
    return LANG_ZH


def tex_bytes(ns: str, path: str) -> bytes | None:
    """读一张贴图的原始字节：godsmith 走源码树，minecraft 走 client-extra jar。"""
    if ns == "godsmith":
        p = RES / "assets/godsmith/textures" / f"{path}.png"
        return p.read_bytes() if p.exists() else None
    if JAR is None:
        return None
    try:
        return JAR.read(f"assets/{ns}/textures/{path}.png")
    except KeyError:
        return None


def model_json(ns: str, kind: str, path: str) -> dict | None:
    if ns == "godsmith":
        p = RES / f"assets/godsmith/models/{kind}/{path}.json"
        if p.exists():
            try:
                return json.loads(p.read_text(encoding="utf-8"))
            except Exception:
                return None
        return None
    if JAR is None:
        return None
    try:
        return json.loads(JAR.read(f"assets/{ns}/models/{kind}/{path}.json").decode("utf-8"))
    except KeyError:
        return None
    except Exception:
        return None


def split_id(item_id: str) -> tuple[str, str]:
    return item_id.split(":", 1) if ":" in item_id else ("godsmith", item_id)


def model_textures(ns: str, kind: str, path: str, depth: int = 0) -> list[str]:
    """沿 parent 链收集模型里出现过的贴图引用（值本身可能是 'godsmith:block/x'）。"""
    if depth > 6:
        return []
    data = model_json(ns, kind, path)
    if not data:
        return []
    out: list[str] = []
    for value in (data.get("textures") or {}).values():
        if isinstance(value, str) and not value.startswith("#"):
            out.append(value)
    parent = data.get("parent")
    if isinstance(parent, str):
        pns, ppath = split_id(parent)
        pkind = "block" if ppath.startswith("block/") else kind
        if ppath.startswith("block/"):
            ppath = ppath[len("block/"):]
        elif ppath.startswith("item/"):
            ppath = ppath[len("item/"):]
        out += model_textures(pns, pkind, ppath, depth + 1)
    return out


def single_frame(raw: bytes) -> tuple[bytes, int]:
    """动画贴图 = 宽 16、高 16×N（再配一个同名 .mcmeta）。

    整张直接塞进正方形 <img> 会被压成一条竖线，看上去「图标糊成一团」——
    所以这里只裁一帧出来。挑哪一帧？取**与第 1 帧差异处于中位**的那帧：
    取第 1 帧常常正好是「特效还没出现」的素模，取差异最大的那帧又常常是
    最夸张的一瞬（星陨锭的色相循环会变成一条彩虹、灯面会整片发白）。
    中位帧最接近「这物品平时看起来的样子」，同时特效也看得见。
    帧数留给页面角标提示。
    """
    try:
        img = Image.open(io.BytesIO(raw))
        img.load()
    except Exception:
        return raw, 1
    w, h = img.size
    if w <= 0 or h <= w or h % w:
        return raw, 1
    frames = h // w
    if frames < 2:
        return raw, 1
    base = img.crop((0, 0, w, w)).convert("RGBA").tobytes()
    devs: list[tuple[int, int]] = []
    for i in range(1, frames):
        px = img.crop((0, i * w, w, (i + 1) * w)).convert("RGBA").tobytes()
        # 逐字节比：RGBA 的 alpha 恒 255、差值恒 0，所以等价于只比 RGB
        devs.append((sum(abs(a - b) for a, b in zip(px, base)), i))
    devs.sort()
    best_idx = devs[len(devs) // 2][1]
    pick = img.crop((0, best_idx * w, w, (best_idx + 1) * w)).convert("RGBA")
    buf = io.BytesIO()
    pick.save(buf, "PNG")
    return buf.getvalue(), frames


def icon_b64(item_id: str) -> str | None:
    """物品图标：先找 item 贴图，再顺着模型链找，最后退回同名 block 贴图。"""
    if item_id in _ICON_CACHE:
        return _ICON_CACHE[item_id]
    ns, path = split_id(item_id)
    raw = tex_bytes(ns, f"item/{path}")
    if raw is None:
        for ref in model_textures(ns, "item", path):
            rns, rpath = split_id(ref)
            raw = tex_bytes(rns, rpath)
            if raw is not None:
                break
    if raw is None:
        raw = tex_bytes(ns, f"block/{path}") or tex_bytes("godsmith", f"block/{path}")
    frames = 1
    if raw:
        raw, frames = single_frame(raw)
    b64 = "data:image/png;base64," + base64.b64encode(raw).decode("ascii") if raw else None
    _ICON_CACHE[item_id] = b64
    _ICON_FRAMES[item_id] = frames
    return b64


def icon_tag(item_id: str, size: int = 32, title: str = "") -> str:
    b64 = icon_b64(item_id)
    label = html.escape(title or display_name(item_id))
    frames = _ICON_FRAMES.get(item_id, 1)
    # 悬停提示对所有尺寸都说明「这是动图」，否则读者会以为游戏里也不动
    tip = label if frames <= 1 else f"{label}｜动画贴图 {frames} 帧（此处显示其中一帧）"
    if not b64:
        return f'<span class="ph" title="{tip}">?</span>'
    img = (f'<img class="ico" src="{b64}" width="{size}" height="{size}"'
           f' alt="{label}" title="{tip}">')
    if frames > 1 and size >= 34:
        # 角标只给卡片头部的大图标：配方里 32px 的小图标加角标会糊成一团
        return (f'<span class="ico-wrap">{img}'
                f'<span class="anim" title="{tip}">{frames}帧</span></span>')
    return img


def display_name(item_id: str) -> str:
    ns, path = split_id(item_id)
    if ns == "godsmith":
        return lang().get(f"item.godsmith.{path}") or lang().get(f"block.godsmith.{path}") or path
    key = f"{ns}.{path}"
    return {"minecraft": path.replace("_", " ")}.get(ns, key)


# ---------------------------------------------------------------- 标签解析

TAG_CACHE: dict[str, list[str]] = {}


def tag_members(tag: str) -> list[str]:
    """把 #ns:path 展开成物品 id 列表（先查本模组资源，再查原版 jar）。"""
    if tag in TAG_CACHE:
        return TAG_CACHE[tag]
    ns, path = split_id(tag.lstrip("#"))
    out: list[str] = []
    sources: list[str] = []
    p = RES / f"data/{ns}/tags/item/{path}.json"
    if p.exists():
        sources.append(p.read_text(encoding="utf-8"))
    if JAR is not None:
        try:
            sources.append(JAR.read(f"data/{ns}/tags/item/{path}.json").decode("utf-8"))
        except KeyError:
            pass
    for s in sources:
        try:
            data = json.loads(s)
        except Exception:
            continue
        for v in data.get("values", []):
            name = v if isinstance(v, str) else v.get("id", "")
            if name.startswith("#"):
                out += tag_members(name)
            elif name:
                out.append(name)
        if out:
            break
    TAG_CACHE[tag] = out
    return out


def representative(ingredient: dict) -> str | None:
    """从一个 ingredient 取一个「代表物品」画图标。"""
    if "item" in ingredient:
        return ingredient["item"]
    if "tag" in ingredient:
        members = tag_members(ingredient["tag"])
        return members[0] if members else None
    return None


def ingredient_label(ingredient: dict) -> str:
    if "item" in ingredient:
        return display_name(ingredient["item"])
    if "tag" in ingredient:
        return ingredient["tag"]
    return "?"


# ---------------------------------------------------------------- 配方收集

class Recipe:
    def __init__(self, kind: str, file: pathlib.Path, data: dict):
        self.kind = kind          # 合成 / 熔炉 / 熔炼 / 锻造台
        self.file = file.relative_to(RES / "data/godsmith/recipe").as_posix()
        self.data = data
        self.result = self._result()

    def _result(self) -> tuple[str, int] | None:
        r = self.data.get("result")
        if isinstance(r, dict):
            rid = r.get("id") or r.get("item")
            return (rid, r.get("count", 1)) if rid else None
        if isinstance(r, str):
            return (r, 1)
        return None

    # ---- 工作台：3×3 网格 ----
    def grid(self) -> list[list[dict | None]] | None:
        if self.data.get("type") != "minecraft:crafting_shaped":
            return None
        pattern = self.data.get("pattern") or []
        key = self.data.get("key") or {}
        cells = [[None] * 3 for _ in range(3)]
        for y, row in enumerate(pattern[:3]):
            for x, ch in enumerate(row[:3]):
                if ch != " " and ch in key:
                    cells[y][x] = key[ch]
        return cells

    def shapeless(self) -> list[dict] | None:
        if self.data.get("type") != "minecraft:crafting_shapeless":
            return None
        return list(self.data.get("ingredients") or [])

    def furnace(self) -> dict | None:
        if "material_furnace" not in self.data.get("type", ""):
            return None
        return {
            "input": self.data.get("input") or {},
            "catalyst": self.data.get("catalyst") or {},
            "tier": self.data.get("tier", 1),
            "ticks": self.data.get("ticks", 200),
            "experience": self.data.get("experience"),
            "mode": self.data.get("mode", "melt"),
        }

    def smelting(self) -> dict | None:
        if self.data.get("type") not in ("minecraft:smelting", "minecraft:blasting",
                                        "minecraft:campfire_cooking", "minecraft:smoking"):
            return None
        ing = self.data.get("ingredient") or {}
        return {"input": ing, "experience": self.data.get("experience"), "ticks": self.data.get("cookingtime")}

    def smithing(self) -> dict | None:
        if "smithing" not in self.data.get("type", ""):
            return None
        return {
            "template": self.data.get("template") or {},
            "base": self.data.get("base") or {},
            "addition": self.data.get("addition") or {},
        }

    def ingredients(self) -> list[dict]:
        out: list[dict] = []
        g = self.grid()
        if g:
            for row in g:
                out += [c for c in row if c]
        for key in ("shapeless",):
            if getattr(self, key)():
                out += self.shapeless() or []
        for fn in (self.furnace, self.smelting):
            d = fn()
            if d:
                out += [d["input"]]
                if d.get("catalyst") and representative(d["catalyst"]):
                    out.append(d["catalyst"])
        if self.smithing():
            d = self.smithing()
            out += [d["base"], d["addition"]]
        return out


def collect_recipes() -> dict[str, list[Recipe]]:
    by_result: dict[str, list[Recipe]] = {}
    for p in sorted((RES / "data/godsmith/recipe").rglob("*.json")):
        try:
            data = json.loads(p.read_text(encoding="utf-8"))
        except Exception:
            continue
        rtype = data.get("type", "?")
        kind = ("熔炉" if "material_furnace" in rtype else
                "锻造台" if "smithing" in rtype else
                "熔炼" if rtype.startswith("minecraft:") and "smelt" in rtype or rtype in ("minecraft:blasting", "minecraft:campfire_cooking", "minecraft:smoking") else
                "合成")
        rec = Recipe(kind, p, data)
        if rec.result:
            by_result.setdefault(rec.result[0], []).append(rec)
    return by_result


# ---------------------------------------------------------------- 材料档案 / 品级

TIER_ZH = {
    "inferior": ("下品", "#9E9E9E"), "common": ("中品", "#FFFFFF"), "superior": ("上品", "#55FF55"),
    "exquisite": ("极品", "#55FFFF"), "epic": ("史诗", "#CC66FF"), "legendary": ("传说", "#FFAA00"),
    "world": ("天地造物", "#FF5555"),
}


def material_profiles() -> dict[str, dict]:
    out: dict[str, dict] = {}
    for p in (RES / "data/godsmith/godsmith/material").rglob("*.json"):
        try:
            d = json.loads(p.read_text(encoding="utf-8"))
        except Exception:
            continue
        if "item" in d:
            out[split_id(d["item"])[1]] = d
    return out


# ---------------------------------------------------------------- 分类

def category(item_id: str, is_block: bool) -> str:
    path = split_id(item_id)[1]
    if path.endswith("_codex"):
        return "书灵（词条书）"
    if path.startswith("raw_"):
        return "粗矿"
    if path.endswith("_billet"):
        return "坯料（下品）"
    if path.endswith("_ingot"):
        return "锭材"
    if path in ("primordial_metal", "palm_star", "earth_vein", "true_fire_shard"):
        return "天地造物 · 矿料"
    if path.startswith("stone_"):
        return "强化石"
    if path.startswith("masterwork_"):
        return "匠心之作"
    if is_block:
        return "方块与家具"
    return "工具 · 装置"


CATEGORY_ORDER = ["锭材", "坯料（下品）", "粗矿", "天地造物 · 矿料", "强化石", "书灵（词条书）",
                  "匠心之作", "工具 · 装置", "方块与家具"]

# 非材料类物品的「用处」必须人工维护：材料有数据包档案（material.godsmith.*.desc）自动带出来，
# 但锤子、机器、钥匙孔这些没有档案。改了玩法记得同步这张表，否则图鉴会写错。
USAGE = {
    "forging_hammer": "锻造锤。对着材料锻造台/铁砧锤打，把主料做成装备（锻造流程的起手工具）。",
    "material_furnace_core": "材料熔炉核心（多方块）。手持外壳砖右键逐块补墙、倒岩浆/真火熔岩灌池、投料、空手取产物；潜行+空手检测成型。",
    "forge_anvil": "锻造铁砧。主料 + 添加剂 A/B + 模具 → 掷装备品质与词条；匹配添加剂抬高保底。",
    "enhancement_table": "强化台。装备强化（消耗材料提升属性）与「词条强化」两种模式，潜行+手持言灵切换。",
    "affix_template": "词条模板。锻造时把指定词条固定写进成品（一次性消耗）。",
    "protection_charm": "护身符。免疫辐射（精神宝石类材料的负面效果）；带在身上生效。",
    "word_spirit": "言灵。词条强化的唯一货币（把 special 档词条升到 2/3 级）；回炉成功时按概率掉落。",
    "slag": "炉渣。回炉失败的副产物：能吃（带中毒/头晕/失明）、能当骨粉直接催熟作物、可堆肥、与黏土合成耐火砖。",
    "true_fire_lava_bucket": "真火熔岩桶。四级材料熔炉的燃料（一桶约炼 10000 件），也可当方块倒出来。",
    "truefire_magma_block": "真火岩浆块。踩上去灼伤并点燃（10 点 + 80 刻）；由三级材料熔炉用真火碎片+岩浆块炼成。",
    "seal_block": "封印块。有 locked 状态：封印/解封两套外观，用于封印遗迹与竞技场入口（玩法属 M2-C）。",
    "keyhole": "钥匙孔。插入 Boss 竞技场钥匙开启入口（玩法属 M2-C）；锁孔是真开孔，模型与碰撞同一张表。",
    "arena_banner_core": "战旗柱。竞技场中心旗帜，自带 4 级光照（Boss 战氛围，玩法属 M2-C）。",
    "forge_bellows": "风箱。贴在材料熔炉上给它鼓风加速（计划 −10% 熔炼时间，属 M2-C）。",
    "arc_lamp": "装饰照明：黄铜电弧灯，亮度 15。",
    "ember_brazier": "装饰照明：火盆，亮度 15，火焰是 8 帧动画。",
    "star_lantern": "装饰照明：星辉灯，亮度 10。",
    "frost_lamp": "装饰照明：霜石灯，亮度 7。",
    "sea_lamp": "装饰照明：海渊灯，亮度 10 的 5 帧光环动效。",
    "void_lamp": "装饰照明：虚空灯，亮度 5。",
    "rusted_chain": "装饰：锈铁链，可水平挂（照抄原版锁链的细柱碰撞）。",
    "brass_pipe": "装饰：黄铜管，柱形可三向放置，顶面朝人物方向。",
    "iron_grate": "装饰：铁格栅，带镂空厚度的高光/背光。",
    "bone_fence": "装饰：骨栅栏，能连自己（已进 fences 标签）。",
}


def usage_text(item_id: str) -> str:
    path = split_id(item_id)[1]
    if item_id in USAGE:
        return USAGE[item_id]
    if path.endswith("_codex"):
        affix = path[: -len("_codex")]
        name = lang().get(f"affix.godsmith.{affix}") or affix
        if affix in ra.SPECIAL_AFFIXES:
            return f"书灵：给装备附加「{name}」词条（特殊档，只能从 Boss 掉落 / 灵铸获得）"
        return f"书灵：给装备附加「{name}」词条（一次性消耗品）"
    if path.startswith("stone_"):
        return "强化石：合成书灵的必需材料，也直接用于强化台；从探索战利品箱获得。"
    if path.startswith("raw_"):
        return f"粗{display_name(item_id)}：放普通熔炉/高炉熔炼成对应锭，再进材料熔炉加工。"
    if path.startswith("masterwork_"):
        return "匠心之作：Boss 首杀掉落的专属装备（M2-C 实装），带固定词条与套装共鸣。"
    return ""


def trait_name(trait: str) -> str:
    return lang().get(f"trait.godsmith.{trait}") or trait


# ---------------------------------------------------------------- 渲染

CSS = """
:root { --ink:#1b1b1f; --sub:#5b5b66; --line:#d8d8e0; --bg:#ffffff; --chip:#f4f4f8; }
* { box-sizing: border-box; }
body { margin:0; padding:28px 32px 60px; background:var(--bg); color:var(--ink);
  font:14px/1.6 "Microsoft YaHei","PingFang SC",system-ui,sans-serif; }
h1 { font-size:30px; margin:0 0 6px; }
h2 { font-size:21px; margin:34px 0 12px; padding-bottom:6px; border-bottom:2px solid var(--ink); }
h3 { font-size:15px; margin:0 0 8px; }
.lead { color:var(--sub); margin:0 0 18px; }
.ico { image-rendering: pixelated; vertical-align:middle; }
.ico-wrap { position:relative; display:inline-block; line-height:0; }
.anim { position:absolute; right:-6px; bottom:-5px; font-size:8px; line-height:10px;
        padding:0 2px; border-radius:2px; background:#2f6fb3; color:#fff;
        font-family:ui-monospace,Consolas,monospace; }
.ph { display:inline-block; width:32px; height:32px; line-height:32px; text-align:center;
  background:var(--chip); color:var(--sub); border-radius:4px; font-size:12px; }
.cards { display:grid; grid-template-columns:repeat(auto-fill,minmax(290px,1fr)); gap:14px; }
.card { border:1px solid var(--line); border-radius:10px; padding:12px 14px; break-inside:avoid; }
.head { display:flex; align-items:center; gap:10px; margin-bottom:8px; }
.name { font-weight:700; font-size:15px; }
.id { color:var(--sub); font-size:11px; font-family:Consolas,monospace; }
.chip { display:inline-block; padding:1px 7px; border-radius:999px; background:var(--chip);
  font-size:11px; color:var(--sub); margin-left:6px; }
.tier { font-weight:700; }
.row { margin:5px 0; overflow-wrap:anywhere; }
.k { color:var(--sub); }
.grid3 { display:grid; grid-template-columns:repeat(3,38px); gap:3px; }
.cell { width:38px; height:38px; border:1px solid var(--line); border-radius:4px;
  display:flex; align-items:center; justify-content:center; background:#fbfbfd; }
.cell.empty { background:#f0f0f4; }
.arrow { font-size:18px; color:var(--sub); padding:0 8px; align-self:center; }
.flow { display:flex; align-items:center; gap:6px; flex-wrap:wrap; }
.slot { width:38px; height:38px; border:1px solid var(--line); border-radius:4px;
  display:flex; align-items:center; justify-content:center; background:#fbfbfd; }
.lines { display:flex; gap:18px; flex-wrap:wrap; margin-top:8px; }
table { border-collapse:collapse; width:100%; font-size:13px; }
th,td { border-bottom:1px solid var(--line); padding:6px 8px; text-align:left; vertical-align:middle; overflow-wrap:anywhere; }
th { background:var(--chip); font-weight:600; }
td.n { color:var(--sub); font-family:Consolas,monospace; font-size:11px; }
@media print { body { padding:0; } .card { border-color:#bbb; } h2 { break-after:avoid; } }
"""


def render_recipe(rec: Recipe) -> str:
    """一条配方 → 可视化（工作台 3×3 / 熔炉 / 锻造台）。"""
    parts: list[str] = []
    grid = rec.grid()
    if grid:
        cells = []
        for row in grid:
            for ing in row:
                if not ing:
                    cells.append('<div class="cell empty"></div>')
                    continue
                rep = representative(ing)
                cells.append(f'<div class="cell">{icon_tag(rep, 32, ingredient_label(ing)) if rep else "<span class=ph>?</span>"}</div>')
        parts.append('<div class="grid3">' + "".join(cells) + "</div>")
    elif rec.shapeless():
        items = rec.shapeless()
        parts.append('<div class="grid3">' + "".join(
            f'<div class="cell">{(icon_tag(representative(i), 32, ingredient_label(i)) if representative(i) else "<span class=ph>?</span>")}</div>'
            for i in items[:9]) + "</div>")
    elif rec.furnace():
        d = rec.furnace()
        ins = icon_tag(representative(d["input"]), 32, ingredient_label(d["input"])) if representative(d["input"]) else '<span class="ph">?</span>'
        cat = (icon_tag(representative(d["catalyst"]), 32, ingredient_label(d["catalyst"]))
               if d["catalyst"] and representative(d["catalyst"]) else "")
        parts.append(
            f'<div class="flow">{ins}{("<span class=k>+</span>" + cat) if cat else ""}'
            f'<span class="arrow">→</span><span class="k">熔炉 Lv.{d["tier"]}</span>'
            f'<span class="arrow">→</span>{icon_tag(rec.result[0], 32)}</div>')
        parts.append(f'<div class="k" style="font-size:12px">{d["ticks"]} 刻 · '
                     f'{"回炉（有炉渣风险）" if d["mode"] == "refine" else "熔炼"}</div>')
    elif rec.smelting():
        d = rec.smelting()
        parts.append(f'<div class="flow">{icon_tag(representative(d["input"]), 32, ingredient_label(d["input"]))}'
                     f'<span class="arrow">→</span><span class="k">熔炉/高炉</span>'
                     f'<span class="arrow">→</span>{icon_tag(rec.result[0], 32)}</div>')
    elif rec.smithing():
        d = rec.smithing()
        parts.append(f'<div class="flow">{icon_tag(representative(d["template"]), 32, "模板")}'
                     f'<span class="k">+</span>{icon_tag(representative(d["base"]), 32, "基底")}'
                     f'<span class="k">+</span>{icon_tag(representative(d["addition"]), 32, "材料")}'
                     f'<span class="arrow">→</span>{icon_tag(rec.result[0], 32)}</div>')
    else:
        parts.append('<div class="k">（该配方类型暂不画图）</div>')
    return "".join(parts)


def render_card(item_id: str, name: str, recipes: list[Recipe], profiles: dict[str, dict],
                used_by: dict[str, list[str]], sources: dict[str, str]) -> str:
    prof = profiles.get(item_id)
    tier_html = ""
    if prof:
        zh, color = TIER_ZH.get(prof.get("tier", ""), ("", "#000"))
        tiers = "".join(f'<span class="chip">{html.escape(trait_name(t))}</span>' for t in prof.get("traits", [])[:4])
        tier_html = f'<span class="tier" style="color:{color}">〔{zh}〕</span>{tiers}'
    desc = (lang().get(f"material.godsmith.{split_id(item_id)[1]}.desc")
            or lang().get(f"item.godsmith.{split_id(item_id)[1]}.desc") or "")
    users = used_by.get(item_id, [])
    use_bits = []
    curated = usage_text(item_id)
    if curated:
        use_bits.append(html.escape(curated))
    if desc:
        use_bits.append(html.escape(desc))
    if users:
        shown = "、".join(html.escape(u) for u in users[:6])
        more = f" 等 {len(users)} 项" if len(users) > 6 else ""
        use_bits.append(f"作为材料，用于炼制/合成：{shown}{more}")
    if not use_bits:
        use_bits.append("（暂无文字说明；见右侧配方与获取方式）")

    # 「熔炉/高炉」两条配方产物与输入相同，画两次只是噪音 → 按 (种类 + 输入 + 产物) 去重
    unique: list[Recipe] = []
    seen: set[tuple] = set()
    for r in recipes:
        sig = (r.kind, r.result[0], tuple(sorted(ingredient_label(i) for i in r.ingredients())))
        if sig in seen:
            continue
        seen.add(sig)
        unique.append(r)
    recipe_html = "".join(f'<div class="row">{render_recipe(r)}</div>' for r in unique[:3])
    if not recipes:
        recipe_html = '<div class="row k">无合成/熔炼配方（靠掉落、战利品或特殊途径获得）</div>'

    # 获取方式：只写「怎么拿到」，文件路径塞进 title（开发要看、玩家不用看，长路径还会把卡片撑破）
    acq: list[str] = []
    if recipes:
        acq.append("、".join(dict.fromkeys(r.kind for r in recipes)))
    if item_id in LOOT_INDEX:
        acq.append("战利品箱")
    if item_id in ra.CODE_SOURCED:
        acq.append(ra.CODE_SOURCED[item_id])
    if not acq and sources.get(item_id):
        acq.append(re.sub(r"（.*）$", "", sources[item_id]))
    acq_html = html.escape("；".join(acq)) if acq else "未登记"
    detail = html.escape((sources.get(item_id, "") or "").replace("\\", "/"))
    return f"""<div class="card">
  <div class="head">{icon_tag(item_id, 38)}<div><div class="name">{html.escape(name)}{tier_html}</div>
  <div class="id">{html.escape(item_id)}</div></div></div>
  <div class="row"><span class="k">用处：</span>{'；'.join(use_bits)}</div>
  <div class="row" title="{detail}"><span class="k">获取：</span>{acq_html}</div>
  <div class="lines">{recipe_html}</div>
</div>"""


def build() -> str:
    lang()  # 预热
    profiles = material_profiles()
    by_result = {split_id(k)[1]: v for k, v in collect_recipes().items()}
    items = ra.mod_items()
    java_ids = ra.java_items()
    all_ids = sorted(i for i in (set(items) | java_ids) if not i.endswith("_"))
    base_sources = ra.recipe_sources()
    loot_sources = ra.loot_sources()
    global LOOT_INDEX
    LOOT_INDEX = loot_sources

    # 「被谁用掉」索引
    used_by: dict[str, list[str]] = {}
    for rid, recs in by_result.items():
        for rec in recs:
            for ing in rec.ingredients():
                for member in ([representative(ing)] if "item" in ing else tag_members(ing.get("tag", ""))):
                    if not member:
                        continue
                    used_by.setdefault(split_id(member)[1], [])
                    nm = display_name(rid)
                    if nm not in used_by[split_id(member)[1]]:
                        used_by[split_id(member)[1]].append(nm)

    sources = dict(base_sources)
    for k, v in loot_sources.items():
        sources.setdefault(k, v)
    for k, v in ra.CODE_SOURCED.items():
        sources.setdefault(k, v)
    for i in all_ids:
        if i.endswith("_codex") and i not in sources and i.split("_codex")[0] in ra.SPECIAL_AFFIXES:
            sources[i] = ra.SPECIAL_CODEX_REASON

    grouped: dict[str, list[str]] = {}
    for i in all_ids:
        grouped.setdefault(category(i, False), []).append(i)

    # true_fire_lava 是流体方块（没有物品形态），不进「方块物品」表
    blocks = sorted({k.split(".", 2)[-1] for k in lang() if k.startswith("block.godsmith.")} - {"true_fire_lava"})

    sections = []
    total_cards = 0
    for cat in CATEGORY_ORDER:
        ids = grouped.get(cat)
        if not ids:
            continue
        cards = "".join(render_card(i, display_name(i), by_result.get(i, []), profiles, used_by, sources)
                        for i in ids)
        total_cards += len(ids)
        sections.append(f'<h2>{html.escape(cat)}<span class="chip">{len(ids)} 项</span></h2>'
                        f'<div class="cards">{cards}</div>')

    # 方块：只列表格（数量太大，且它们没有工作台配方图可画）
    rows = []
    for bid in blocks:
        rid = f"godsmith:{bid}"
        src = sources.get(bid, "")
        if not src:
            src = loot_sources.get(bid, "方块掉落 / 世界生成")
        rows.append(f'<tr><td>{icon_tag(rid, 28)}</td><td>{html.escape(display_name(rid))}</td>'
                    f'<td class="n">godsmith:{html.escape(bid)}</td><td>{html.escape(src)}</td></tr>')
    block_table = ("<h2>方块物品<span class='chip'>" + str(len(blocks)) + " 项</span></h2>"
                   "<p class='lead'>方块物品由方块体系生成（家族 9×14 + 自然 28 + 装饰 + 功能方块），"
                   "挖掉即得，战利品与配方见 <code>docs/合成锻造清单.md</code>。</p>"
                   "<table><tr><th>图标</th><th>名称</th><th>ID</th><th>获取</th></tr>"
                   + "".join(rows) + "</table>")

    return f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<title>神匠 Godsmith · 物品图鉴</title><style>{CSS}</style></head><body>
<h1>神匠 Godsmith · 物品图鉴</h1>
<p class="lead">共 {total_cards} 个物品（含配方图）+ {len(blocks)} 个方块物品 ·
本页由 <code>python tools/gen_item_catalog.py</code> 生成，不要手改 ·
贴图已内联，可离线打开，也可用浏览器「打印 → 另存为 PDF」。</p>
{''.join(sections)}
{block_table}
</body></html>"""


def main() -> int:
    if JAR is None:
        print("警告：找不到 build/moddev/artifacts/*client-extra*.jar，原版贴图将显示为 ?")
    doc = build()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(doc, encoding="utf-8")
    imgs = doc.count('src="data:image/png;base64,')
    print(f"写出 {OUT.relative_to(ROOT)}  大小={OUT.stat().st_size // 1024} KB  内联贴图={imgs} 张")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())








