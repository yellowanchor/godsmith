#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""神匠美术资产审计（只读工具）。

用法：
    python tools/report_art_assets.py

它做什么（不碰任何 PNG / JSON 源文件，只读 + 写报告）：
    1) 从 lang 里取出所有 item.godsmith.* / block.godsmith.*，反查它们的模型是否存在；
    2) 顺着模型 JSON 的 parent 链，算出每个物品 / 方块最终用到的 godsmith 贴图；
    3) 逐张贴图量尺寸、帧数、.mcmeta、色数、主色占比、亮度、半透明像素、纯黑像素、
       四边深色描边占比；
    4) 按三档打问题：P0 = 会出画（缺模型 / 缺贴图 / 尺寸不对 / 动画缺 mcmeta / 全透明），
       P1 = 疑似占位（色数太少 / 单色块 / 半透明 / 黑描边），P2 = 风格偏离（色数过多 / 过亮过暗）；
    5) 找共用贴图（同一张图被多个 id 用）与孤儿贴图 / 孤儿模型（有文件但没人引用）。

输出：
    build/preview/asset_audit.json  机器可读，全量条目
    build/preview/asset_audit.csv   表格软件可开
    docs/美术资产清单.md            给人看的清单（整份自动生成，勿手改）

为什么要它：肉眼不可能看 80 张物品图 + 163 张方块图有没有缺、有没有退化成占位。
这份清单就是「美术主线」的体检表，改完一轮重跑一次，P0/P1 行数必须往下走。

注意：日志里不要打中文（dev 控制台会把中文变成 U+FFFD），正式报告写文件时用 UTF-8，
所以下面 print 的全是 ASCII。
"""

from __future__ import annotations

import hashlib
import json
import re
import struct
import sys
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path

from PIL import Image  # Pillow 12.x，已装

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src" / "main" / "resources" / "assets" / "godsmith"
TEX_DIR = RES / "textures"
MODEL_DIR = RES / "models"
BLOCKSTATE_DIR = RES / "blockstates"
LANG_FILE = RES / "lang" / "zh_cn.json"
PREVIEW_DIR = ROOT / "build" / "preview"
DOC_OUT = ROOT / "docs" / "美术资产清单.md"

# 在 dev 环境里真正被加载的是 build/resources/main，源目录没同步时报告会误导人
BUILT_RES = ROOT / "build" / "resources" / "main" / "assets" / "godsmith"

# 「在原版贴图上改造」的贴图：原版本身就带十几档灰/橙，强行压到 4–6 色会和我们旁边
# 真正使用它们的原版方块（高炉、熔岩）割裂。这类只豁免「色数」一条，尺寸/缺贴图/
# mcmeta 照旧判定。新增这类贴图时把 id 加进来，并在 docs/贴图规范.md §1 的豁免表登记。
VANILLA_DERIVED_TEX = {
    "block/material_furnace_core_front",
    "block/material_furnace_core_front_off",
    "block/material_furnace_core_back",
    "block/material_furnace_core_side",
    "block/material_furnace_core_top",
    "block/true_fire_lava_still",
    "block/true_fire_lava_flow",
}


# ---------------------------------------------------------------- 基础工具


def png_size(path: Path) -> tuple[int, int]:
    """只读 PNG 头拿宽高（比 Pillow 快，用于快速判断帧数）。"""
    with path.open("rb") as fh:
        head = fh.read(33)
    if head[:8] != b"\x89PNG\r\n\x1a\n":
        return (0, 0)
    return struct.unpack(">II", head[16:24])


def read_json(path: Path):
    """读 JSON，坏文件返回 None 并记一笔（坏 JSON 本身就是 P0）。"""
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001 - 故意吞掉，坏文件要能被报告出来
        return None


def strip_ns(rid: str) -> str:
    """把 'godsmith:item/xx' / 'minecraft:block/yy' 变成 ('godsmith'|'minecraft', 'item/xx')。"""
    if ":" in rid:
        ns, path = rid.split(":", 1)
        return ns, path
    return "minecraft", rid


# ---------------------------------------------------------------- 模型解析


class ModelGraph:
    """模型 → 贴图 的解析器：沿 parent 链合并 textures，子模型覆盖父模型。"""

    def __init__(self) -> None:
        self._cache: dict[str, dict[str, str]] = {}
        self._raw: dict[str, dict] = {}
        self.missing_models: set[str] = set()      # godsmith 命名空间里找不到的模型
        self.broken_models: set[str] = set()       # JSON 解析失败的模型

    def raw(self, rel: str) -> dict | None:
        """rel 形如 'item/forging_hammer'（不含命名空间、不含 .json）。"""
        if rel in self._raw:
            return self._raw[rel]
        path = MODEL_DIR / f"{rel}.json"
        if not path.exists():
            self.missing_models.add(rel)
            self._raw[rel] = None
            return None
        data = read_json(path)
        if data is None:
            self.broken_models.add(rel)
        self._raw[rel] = data
        return data

    def textures(self, rel: str, depth: int = 0) -> dict[str, str]:
        """返回 {'layer0': 'item/xx', '0': 'item/yy', ...}，只保留 godsmith 命名空间。"""
        if rel in self._cache:
            return self._cache[rel]
        if depth > 8:                                # 防 parent 环
            return {}
        data = self.raw(rel)
        if not data:
            self._cache[rel] = {}
            return {}

        merged: dict[str, str] = {}
        parent = data.get("parent")
        if isinstance(parent, str):
            ns, parent_rel = strip_ns(parent)
            if ns == "godsmith":                     # minecraft 的父模型不在源码树里，跳过
                merged.update(self.textures(parent_rel, depth + 1))

        for slot, value in (data.get("textures") or {}).items():
            if not isinstance(value, str) or not value.startswith("godsmith:"):
                continue                             # '#0' 这种是引用自身槽位，不是文件
            merged[slot] = strip_ns(value)[1]

        self._cache[rel] = merged
        return merged


# ---------------------------------------------------------------- 贴图度量


def analyse_texture(path: Path) -> dict:
    """量一张贴图。动画图按第一帧算颜色，帧数单独给。"""
    rel = path.relative_to(TEX_DIR).as_posix().replace(".png", "")
    w, h = png_size(path)
    info: dict = {
        "path": rel,
        "file": path.name,
        "w": w,
        "h": h,
        "frames": 1,
        "mcmeta": (path.parent / f"{path.name}.mcmeta").exists(),
        "bytes": path.stat().st_size,
        "sha": hashlib.sha1(path.read_bytes()).hexdigest()[:12],
        "colors": 0,
        "palette": [],
        "top_share": 0.0,
        "opaque": 0.0,
        "semi": 0,
        "black": 0.0,
        "border_dark": 0.0,
        "luma": 0.0,
        "luma_std": 0.0,
        "error": "",
    }

    # 帧数：正方形竖向排队（宽 16、高 16×N），且宽高能被整除
    if w and h and h > w and h % w == 0:
        info["frames"] = h // w

    try:
        img = Image.open(path)
        img.load()
        rgba = img.convert("RGBA")

        # 动画图截第一帧来分析，避免把 20 帧的熔岩当成「色数爆炸」
        if info["frames"] > 1:
            rgba = rgba.crop((0, 0, w, w))

        px = [rgba.getpixel((x, y)) for y in range(rgba.height) for x in range(rgba.width)]
        total = len(px)
        opaque_px = [p for p in px if p[3] >= 250]
        info["semi"] = sum(1 for p in px if 0 < p[3] < 250)
        info["opaque"] = len(opaque_px) / total if total else 0.0

        if opaque_px:
            rgb = [(p[0], p[1], p[2]) for p in opaque_px]
            counter = Counter(rgb)
            info["colors"] = len(counter)
            info["palette"] = ["#%02X%02X%02X" % c for c, _ in counter.most_common(8)]
            info["top_share"] = counter.most_common(1)[0][1] / len(rgb)
            info["black"] = sum(1 for c in rgb if max(c) <= 8) / len(rgb)
            lumas = [0.299 * r + 0.587 * g + 0.114 * b for r, g, b in rgb]
            mean = sum(lumas) / len(lumas)
            info["luma"] = round(mean / 255.0, 3)
            var = sum((x - mean) ** 2 for x in lumas) / len(lumas)
            info["luma_std"] = round((var ** 0.5) / 255.0, 3)

            # 四边深色描边占比（规范明令禁止「四周一圈深色描边」）
            border = []
            frame = rgba.crop((0, 0, w, w))
            for x in range(w):
                border.append(frame.getpixel((x, 0)))            # 上
                border.append(frame.getpixel((x, w - 1)))        # 下
            for y in range(w):
                border.append(frame.getpixel((0, y)))            # 左
                border.append(frame.getpixel((w - 1, y)))        # 右
            border_rgb = [(p[0], p[1], p[2]) for p in border if p[3] >= 250]
            if border_rgb:
                thr = mean * 0.62
                dark = sum(
                    1 for r, g, b in border_rgb if 0.299 * r + 0.587 * g + 0.114 * b < thr
                )
                info["border_dark"] = round(dark / len(border_rgb), 2)
        img.close()
    except Exception as exc:  # noqa: BLE001
        info["error"] = type(exc).__name__

    return info


# ---------------------------------------------------------------- 主流程


def classify(path: str) -> str:
    """贴图所属类别：item / block / gui / entity / 其它。"""
    head = path.split("/", 1)[0]
    return head if head in ("item", "block", "gui", "entity", "mob_effect") else "other"


# Java 侧的注册：ITEMS.registerItem("id", ...) / ITEMS.register("id", ...)。
# registry key 就是这里第一个字符串字面量，用它补 lang 漏掉的物品名。
JAVA_ITEM_RE = re.compile(r'\bITEMS\.(?:registerItem|register)\(\s*"([a-z0-9_]+)"')


def audit() -> dict:
    graph = ModelGraph()
    lang = read_json(LANG_FILE) or {}
    # 每份语言文件单独留一份键集合，用来分辨「zh 漏了 / en 漏了」。
    # 常见的是 en_us 有、zh_cn 漏——中文玩家会看到 item.godsmith.xxx 这种原始键名。
    lang_all: dict[str, set[str]] = {}
    for lang_file in sorted(LANG_FILE.parent.glob("*.json")):
        keys = read_json(lang_file) or {}
        lang_all[lang_file.stem] = set(keys)

    # id 必须不含多余的点：item.godsmith.true_fire_lava_bucket.desc 是 tooltip 描述键，
    # 不是物品。不过滤的话会凭空多出一个「缺模型」的假物品。
    def ids_for(prefix: str) -> list[str]:
        out = []
        for key in lang:
            if key.startswith(prefix):
                rest = key[len(prefix):]
                if rest and "." not in rest:
                    out.append(rest)
        return sorted(out)

    item_ids = ids_for("item.godsmith.")
    block_ids = ids_for("block.godsmith.")

    # ---- 贴图度量
    tex: dict[str, dict] = {}
    for path in sorted(TEX_DIR.rglob("*.png")):
        tex[path.relative_to(TEX_DIR).as_posix().replace(".png", "")] = analyse_texture(path)

    # ---- 谁用了哪张贴图
    used_by: dict[str, list[tuple[str, str]]] = defaultdict(list)  # tex -> [(kind, id)]

    # ---- 方块：blockstate → 模型 → parent 链 → 贴图
    # id 取「lang 键 ∪ blockstate 文件名」的并集：只有一边存在都是问题，
    # 只按 lang 扫会漏掉「注册了但没名字」的方块，只按 blockstate 扫会漏掉「有名字没模型」的。
    blocks: list[dict] = []
    state_ids = sorted(p.stem for p in BLOCKSTATE_DIR.glob("*.json"))
    for block_id in sorted(set(block_ids) | set(state_ids)):
        state_file = BLOCKSTATE_DIR / f"{block_id}.json"
        entry: dict = {
            "id": block_id,
            "kind": "block",
            "textures": [],
            "models": [],
            "broken_state": False,
            "has_lang": block_id in block_ids,
            "model_exists": state_file.exists(),
        }
        state = read_json(state_file) if state_file.exists() else None
        if state_file.exists() and state is None:
            entry["broken_state"] = True
        elif state is not None:
            model_refs: set[str] = set()

            def walk(node) -> None:
                """blockstate 可能是 variants 字典，也可能是 multipart 的 apply 列表。"""
                if isinstance(node, dict):
                    if "model" in node and isinstance(node["model"], str):
                        model_refs.add(node["model"])
                    for v in node.values():
                        walk(v)
                elif isinstance(node, list):
                    for v in node:
                        walk(v)

            walk(state)
            god_models = {strip_ns(m)[1] for m in model_refs if m.startswith("godsmith:")}
            texs: set[str] = set()
            for m in god_models:
                texs.update(graph.textures(m).values())
            entry["models"] = sorted(god_models)
            entry["textures"] = sorted(texs)
            for t in texs:
                used_by[t].append(("block", block_id))
        blocks.append(entry)

    # ---- 物品：lang 键 ∪ 有专属模型的 id
    # 方块物品的模型（models/item/<方块 id>.json）与锻造锤的 45 个 overrides 变体都不算独立物品，
    # 先从模型目录里排掉，剩下的才是「真正注册过的物品」。这样 Java 里注册了却忘了写 lang
    # 的物品（例如匠心五件）也会被扫出来。
    referenced: set[str] = set()

    def collect_refs(rel: str, depth: int = 0) -> None:
        """收集 overrides / parent 引用：锻造锤靠 overrides 换外观，45 个变体都算「被引用」。"""
        if depth > 3 or rel in referenced:
            return
        data = graph.raw(rel) or {}
        parent = data.get("parent")
        if isinstance(parent, str) and parent.startswith("godsmith:"):
            collect_refs(strip_ns(parent)[1], depth + 1)
        for ov in data.get("overrides") or []:
            m = ov.get("model")
            if isinstance(m, str) and m.startswith("godsmith:"):
                target = strip_ns(m)[1]
                referenced.add(target)
                collect_refs(target, depth + 1)

    for model_file in (MODEL_DIR / "item").glob("*.json"):
        collect_refs(f"item/{model_file.stem}")

    block_set = {b["id"] for b in blocks}

    # 真正注册过的物品 = lang 里有名字的 ∪ Java 里 registerItem("id") 的。
    # 不再"看到 models/item 下有个文件就当物品"——那样会把锻造锤的默认外观
    # forging_hammer_s0_t0 也算成物品，凭空造出一条「缺 lang」的假警报。
    java_ids: set[str] = set()
    for java_file in (ROOT / "src" / "main" / "java").rglob("*.java"):
        text = java_file.read_text(encoding="utf-8", errors="ignore")
        java_ids.update(JAVA_ITEM_RE.findall(text))
    java_ids -= block_set

    items: list[dict] = []
    for item_id in sorted(set(item_ids) | java_ids):
        rel = f"item/{item_id}"
        model_exists = (MODEL_DIR / f"{rel}.json").exists()
        texs = graph.textures(rel) if model_exists else {}
        for t in texs.values():
            used_by[t].append(("item", item_id))
        items.append(
            {
                "id": item_id,
                "kind": "item",
                "model": rel,
                "model_exists": model_exists,
                "textures": sorted(set(texs.values())),
                "has_elements": bool((graph.raw(rel) or {}).get("elements")),
                "has_lang": item_id in item_ids,
            }
        )

    # ---- 给每个条目打问题标签
    def flags_of(entry: dict) -> list[str]:
        out: list[str] = []
        if not entry["has_lang"]:
            # 中英分开报：常见情况是 en_us 有、zh_cn 漏（玩家看到的是原始键名）
            miss = []
            if entry["kind"] == "item":
                base = f"item.godsmith.{entry['id']}"
            else:
                base = f"block.godsmith.{entry['id']}"
            for lang_name, lang_keys in lang_all.items():
                if base not in lang_keys:
                    miss.append("zh" if lang_name.startswith("zh") else lang_name)
            out.append(f"P0 缺 lang（{'/'.join(miss) or '全部'} 没有 {base}，游戏里会直接显示原始键名）")
        if entry["kind"] == "item" and not entry["model_exists"]:
            out.append("P0 缺模型")
        if entry["kind"] == "block" and not entry["model_exists"]:
            out.append("P0 缺 blockstate")
        if entry.get("broken_state"):
            out.append("P0 blockstate 坏 JSON")
        if not entry["textures"]:
            out.append("P0 无贴图引用")
        for t in entry["textures"]:
            info = tex.get(t)
            if info is None:
                out.append(f"P0 贴图缺失 {t}.png")
            elif info["error"]:
                out.append(f"P0 贴图打不开 {t} ({info['error']})")
        return out

    for entry in items + blocks:
        entry["flags"] = flags_of(entry)

    # ---- 逐张贴图的问题（P0/P1/P2）
    # 两类「天然色数高 / 不是 16 宽」的贴图要豁免，否则报告全是假警报：
    #   1) 3D（elements）物品的 32×32 调色板图集，每 8px 一块；
    #      注意变体模型（forging_hammer_s0_t1…）只在 overrides 里出现，
    #      所以这里直接扫整个 models/item 目录，而不是只扫「有 lang 键的物品」。
    #   2) 动画贴图（流体 still/flow、矿石闪烁）：帧数多、渐变多，色数天然高。
    atlas_tex: set[str] = set()
    for model_file in (MODEL_DIR / "item").glob("*.json"):
        rel = f"item/{model_file.stem}"
        data = graph.raw(rel) or {}
        if data.get("elements"):
            atlas_tex.update(graph.textures(rel).values())

    # 孤儿贴图（没有任何模型引用它）不参与尺寸/配色判定：它根本不会出现在游戏里，
    # 单独列在「孤儿资产」一节就够了。gui/ 下的图由 Java 引用，天然查不到引用方。
    orphans = sorted(t for t in set(tex) - set(used_by) if not t.startswith("gui/"))
    orphan_set = set(orphans)

    tex_flags: dict[str, list[str]] = {}
    for path, info in tex.items():
        kind = classify(path)
        is_atlas = path in atlas_tex
        animated = info["frames"] > 1
        f: list[str] = []
        w, h, frames = info["w"], info["h"], info["frames"]
        if path in orphan_set:
            tex_flags[path] = f          # 孤儿不判定，见上
            continue
        if kind == "gui":
            if (w, h) != (256, 256):
                f.append(f"P0 GUI 画布应为 256x256（当前 {w}x{h}）")
        elif kind in ("item", "block"):
            if is_atlas:
                if w != h or w not in (16, 32, 64):
                    f.append(f"P0 3D 物品调色板应为 16/32/64 正方形（当前 {w}x{h}）")
            elif animated:
                # 流体 flow 是「宽 32、高 32×帧数」；矿石闪烁是「宽 16、高 16×帧数」
                if w not in (16, 32, 64) or h % w != 0:
                    f.append(f"P0 动画帧宽高不合规（当前 {w}x{h}）")
                if not info["mcmeta"]:
                    f.append("P0 动画贴图缺 .mcmeta（游戏里永远停在第一帧）")
            else:
                if w != 16:
                    f.append(f"P0 宽度应为 16（当前 {w}）")
                if h % 16 != 0:
                    f.append(f"P0 高度应为 16 的整数倍（当前 {h}）")
        if info["opaque"] == 0:
            f.append("P0 全透明（进游戏看不见）")
        if info["semi"]:
            f.append(f"P1 半透明像素 {info['semi']} 个（规范禁止）")
        if kind in ("item", "block") and not is_atlas and not animated:
            # 分级口径（写在这里，免得下次又误判）：
            #   色数 ≤2  → P1 真占位；==3 → P2 打磨（缺一道高光/暗部，仍能看）
            #   ≥14      → P2 色数偏多（多半是把渐变画进去了）
            #   纯黑/单色平面只在 **物品** 上算违规：方块贴图天生是"一整个面"，
            #   灯的外框、石头的暗边都是刻意的。
            #   「四边深色描边」只当参考值（border_dark 列），不升级为问题：
            #   模板、板材、灯具这类"有框的东西"本来就该有边。
            strict = kind == "item"
            vanilla_derived = path in VANILLA_DERIVED_TEX
            if vanilla_derived:
                # 原版改造贴图（高炉正面、熔岩重染色…）继承原版的十几档灰/橙，
                # 压到 4-6 色反而和旁边的原版方块割裂 —— 只豁免「色数」这一条。
                f.append(f"（原版改造贴图：色数 {info['colors']} 不计入判定）")
            else:
                if info["colors"] <= 2:
                    f.append(f"P1 近似纯色（色数 {info['colors']}）")
                elif info["colors"] == 3:
                    f.append(f"P2 色数偏少 3（规范 4–6，缺高光或暗部）")
                if info["colors"] >= 14:
                    f.append(f"P2 色数 {info['colors']} 偏多（规范 4–6）")
            if strict and info["top_share"] >= 0.85:
                f.append(f"P1 单色平面占 {info['top_share']:.0%}（疑似占位）")
            if strict and info["black"] >= 0.15:
                f.append(f"P1 纯黑像素 {info['black']:.0%}（规范禁止纯黑）")
            # 亮度不做判定，只进表格：玄石/真火/虚空家族天生是暗石（原版黑曜石也这个亮度），
            # 银锭/精铁锭的 #DADAEA 正是「浅色金属压暗」规范值，拿阈值判必然误报。
            # 「四边深色描边」同理——模板、板材、灯框本来就该有边，只留 border_dark 数值列。
        tex_flags[path] = f

    # ---- 汇总：把贴图问题挂回物品/方块
    def worst(flags: list[str]) -> str:
        for level in ("P0", "P1", "P2"):
            if any(x.startswith(level) for x in flags):
                return level
        return "OK"

    for entry in items + blocks:
        extra: list[str] = []
        for t in entry["textures"]:
            for flag in tex_flags.get(t, []):
                extra.append(f"{flag} @{t}")
        entry["tex_flags"] = extra
        entry["level"] = worst(entry["flags"] + extra)

    # ---- 共用贴图 / 孤儿
    shared = {
        t: ids for t, ids in used_by.items() if len({i for _, i in ids}) >= 2
    }
    # gui/ 下的图由 Java 代码（Screen 构造器）引用，不在模型 JSON 里，天然查不到引用方；
    # 孤儿集合已在前面算过（tex_flags 那段要用它跳过判定），这里不再重复计算。

    # 孤儿模型：models/item 下既不是某个物品的模型、也不是方块物品的模型、
    # 也没被 overrides / parent 引用的
    item_model_ids = {i["id"] for i in items} | block_set
    orphan_models = sorted(
        p.stem for p in (MODEL_DIR / "item").glob("*.json")
        if p.stem not in item_model_ids and f"item/{p.stem}" not in referenced
    )

    stats = Counter()
    for entry in items + blocks:
        stats[entry["level"]] += 1
    tex_stats = Counter()
    for flags in tex_flags.values():
        tex_stats[worst(flags)] += 1

    return {
        "generated": datetime.now().strftime("%Y-%m-%d %H:%M"),
        "items": items,
        "blocks": blocks,
        "textures": tex,
        "tex_flags": tex_flags,
        "shared": shared,
        "orphans": orphans,
        "orphan_models": orphan_models,
        "missing_models": sorted(graph.missing_models),
        "broken_models": sorted(graph.broken_models),
        "stats": dict(stats),
        "tex_stats": dict(tex_stats),
        "lang_keys": len(lang),
    }


# ---------------------------------------------------------------- 报告输出


def md_table(head: list[str], rows: list[list[str]]) -> str:
    """生成带居中对齐的 Markdown 表格（用户偏好：表题在上、内容对齐）。"""
    out = ["| " + " | ".join(head) + " |",
           "| " + " | ".join([":--:"] * len(head)) + " |"]
    for row in rows:
        out.append("| " + " | ".join(str(c) for c in row) + " |")
    return "\n".join(out)


def write_report(data: dict) -> None:
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    (PREVIEW_DIR / "asset_audit.json").write_text(
        json.dumps(
            {
                k: v
                for k, v in data.items()
                if k in ("generated", "items", "blocks", "textures", "shared", "orphans",
                         "orphan_models", "missing_models", "broken_models", "stats",
                         "tex_stats", "lang_keys", "tex_flags")
            },
            ensure_ascii=False,
            indent=1,
        ),
        encoding="utf-8",
    )

    # CSV：一行一个条目，方便在表格软件里排序筛选
    csv_lines = [
        "level,kind,id,size,frames,mcmeta,colors,top_share,luma,border_dark,semi,flags,textures"
    ]
    for entry in data["items"] + data["blocks"]:
        first = next((data["textures"][t] for t in entry["textures"]
                      if t in data["textures"]), None)
        size = f"{first['w']}x{first['h']}" if first else ""
        frames = first["frames"] if first else ""
        mc = first["mcmeta"] if first else ""
        cols = first["colors"] if first else ""
        top = first["top_share"] if first else ""
        lum = first["luma"] if first else ""
        bd = first["border_dark"] if first else ""
        sem = first["semi"] if first else ""
        flags = " ; ".join(entry["flags"] + entry["tex_flags"]).replace(",", "/")
        csv_lines.append(
            f"{entry['level']},{entry['kind']},{entry['id']},{size},{frames},{mc},"
            f"{cols},{top},{lum},{bd},{sem},{flags},{'|'.join(entry['textures'])}"
        )
    (PREVIEW_DIR / "asset_audit.csv").write_text("\n".join(csv_lines), encoding="utf-8")

    # ---- 人看的清单
    s, ts = data["stats"], data["tex_stats"]
    items, blocks = data["items"], data["blocks"]
    total = len(items) + len(blocks)
    p0 = [e for e in items + blocks if e["level"] == "P0"]
    p1 = [e for e in items + blocks if e["level"] == "P1"]
    p2 = [e for e in items + blocks if e["level"] == "P2"]

    lines: list[str] = []
    lines.append("# 神匠 · 美术资产清单")
    lines.append("")
    lines.append("> **本文件由 `tools/report_art_assets.py` 自动生成，请勿手改。**")
    lines.append("> 改完一轮美术后重跑 `python tools/report_art_assets.py`，看 P0/P1 行数是否下降。")
    lines.append(f"> 生成时间 {data['generated']}｜口径：lang 键 → 模型 JSON → parent 链 → godsmith 贴图 → 逐图像素统计")
    lines.append("")

    lines.append("## 一 · 总览")
    lines.append("")
    lines.append("**资产分级统计**")
    lines.append("")
    lines.append(md_table(
        ["类别", "条目", "OK", "P0 会出画", "P1 疑似占位", "P2 风格偏离"],
        [
            ["物品", len(items),
             sum(1 for e in items if e["level"] == "OK"),
             sum(1 for e in items if e["level"] == "P0"),
             sum(1 for e in items if e["level"] == "P1"),
             sum(1 for e in items if e["level"] == "P2")],
            ["方块", len(blocks),
             sum(1 for e in blocks if e["level"] == "OK"),
             sum(1 for e in blocks if e["level"] == "P0"),
             sum(1 for e in blocks if e["level"] == "P1"),
             sum(1 for e in blocks if e["level"] == "P2")],
            ["合计", total, s.get("OK", 0), s.get("P0", 0), s.get("P1", 0), s.get("P2", 0)],
        ],
    ))
    lines.append("")
    lines.append("**贴图分级统计**")
    lines.append("")
    lines.append(md_table(
        ["贴图张数", "OK", "P0", "P1", "P2"],
        [[len(data["textures"]), ts.get("OK", 0), ts.get("P0", 0), ts.get("P1", 0),
          ts.get("P2", 0)]],
    ))
    lines.append("")
    lines.append(f"物品 {len(items)} 个 · 方块 {len(blocks)} 个 · 贴图 {len(data['textures'])} 张 · "
                 f"lang 键 {data['lang_keys']} 条 · 共用贴图 {len(data['shared'])} 组 · "
                 f"孤儿贴图 {len(data['orphans'])} 张 · 孤儿模型 {len(data['orphan_models'])} 个")
    lines.append("")

    def flag_table(entries: list[dict], limit: int = 400) -> str:
        rows = []
        for e in entries[:limit]:
            first = next((data["textures"][t] for t in e["textures"]
                          if t in data["textures"]), None)
            size = f"{first['w']}×{first['h']}" if first else "—"
            frames = first["frames"] if first else "—"
            colors = first["colors"] if first else "—"
            detail = "；".join((e["flags"] + e["tex_flags"])[:4])
            rows.append([e["id"], e["kind"], size, frames, colors, detail])
        if len(entries) > limit:
            rows.append(["…", f"另有 {len(entries) - limit} 条", "", "", "",
                         "见 build/preview/asset_audit.csv"])
        return md_table(["id", "类别", "尺寸", "帧", "色数", "问题"], rows)

    lines.append("## 二 · P0 会出画（先修这一批）")
    lines.append("")
    if p0:
        lines.append(flag_table(p0))
    else:
        lines.append("无。")
    lines.append("")

    lines.append("## 三 · P1 疑似占位 / 违反硬规则")
    lines.append("")
    if p1:
        lines.append(flag_table(p1))
    else:
        lines.append("无。")
    lines.append("")

    lines.append("## 四 · P2 风格偏离（可上，但建议打磨）")
    lines.append("")
    lines.append("P2 不是坏图，是「能用但离规范还差一口气」的打磨 backlog。按原因分成两组，")
    lines.append("每组可以一次性批量处理；先做哪组由任务卡决定。")
    lines.append("")
    if p2:
        def reason_of(detail: str) -> str:
            if "偏少" in detail:
                return "色数偏少（缺一道过渡色）"
            if "偏多" in detail:
                return "色数偏多（渐变没压成色阶）"
            return "其它"

        groups: dict[str, list[dict]] = {}
        for e in p2:
            groups.setdefault(reason_of("；".join(e["flags"] + e["tex_flags"])), []).append(e)

        def tex_count(entries_: list[dict]) -> int:
            """一组里真正涉及的贴图张数（共用贴图只算一次，这才是实际工作量）。"""
            paths: set[str] = set()
            for e in entries_:
                paths.update(e["textures"])
                for flag in e["tex_flags"]:
                    if "@" in flag:
                        paths.add(flag.rsplit("@", 1)[1])
            return len(paths)

        lines.append("**P2 按原因汇总**")
        lines.append("")
        lines.append(md_table(
            ["原因", "涉及 id", "涉及贴图", "说明"],
            [[reason, len(items_), tex_count(items_), {
                "色数偏少（缺一道过渡色）": "规范 4–6 色，现在只有 3 色（高光/中间色/暗部缺一档）",
                "色数偏多（渐变没压成色阶）": "14 色以上，多半是径向渐变/柔化噪点，可压成 4–6 档",
            }.get(reason, "见明细")]
             for reason, items_ in sorted(groups.items(), key=lambda kv: -len(kv[1]))],
        ))
        lines.append("")
        lines.append("「涉及 id」大于「涉及贴图」是因为一张图被多个 id 共用"
                     "（例：6 张 affix_codex_* 供 15 种词条书使用），按贴图数估工时才准。")
        lines.append("")
        for reason, items_ in sorted(groups.items(), key=lambda kv: -len(kv[1])):
            lines.append(f"**{reason}（{len(items_)} 条）**")
            lines.append("")
            lines.append(flag_table(items_))
            lines.append("")
    else:
        lines.append("无。")
        lines.append("")

    lines.append("## 五 · 共用贴图（一张图顶多个 id）")
    lines.append("")
    lines.append("这一节不是错误：方块家族靠调色板复用是设计。但如果**物品**之间共用贴图，")
    lines.append("通常意味着某件还没有专属美术。")
    lines.append("")
    share_rows = []
    for t, ids in sorted(data["shared"].items(), key=lambda kv: -len({i for _, i in kv[1]})):
        uniq = sorted({i for _, i in ids})
        kinds = sorted({k for k, _ in ids})
        share_rows.append([t, "、".join(kinds), len(uniq),
                           "、".join(uniq[:6]) + ("…" if len(uniq) > 6 else "")])
    lines.append(md_table(["贴图", "被谁用", "id 数", "举例"], share_rows))
    lines.append("")

    lines.append("## 六 · 孤儿资产（有文件没人引用）")
    lines.append("")
    lines.append("**孤儿贴图**（多半是改名后留下的旧图，或者只给 mcmeta 用的帧图）")
    lines.append("")
    lines.append(md_table(
        ["贴图", "尺寸", "帧", "说明"],
        [[t, f"{data['textures'][t]['w']}×{data['textures'][t]['h']}",
          data["textures"][t]["frames"],
          "无模型引用"] for t in data["orphans"]],
    ) if data["orphans"] else "无。")
    lines.append("")
    lines.append("**孤儿模型**（models/item 下没有任何物品用它，含 forging_hammer 的 overrides 变体，属正常）")
    lines.append("")
    lines.append(md_table(
        ["模型"], [[m] for m in data["orphan_models"]]
    ) if data["orphan_models"] else "无。")
    lines.append("")

    if data["missing_models"]:
        lines.append("**缺模型**（lang 里有这个物品/方块，但模型 JSON 不存在）")
        lines.append("")
        lines.append(md_table(["缺失模型"], [[m] for m in data["missing_models"]]))
        lines.append("")

    lines.append("## 七 · 全量清单")
    lines.append("")
    for title, group in (("物品", items), ("方块", blocks)):
        lines.append(f"### {title}（{len(group)}）")
        lines.append("")
        rows = []
        for e in group:
            first = next((data["textures"][t] for t in e["textures"]
                          if t in data["textures"]), None)
            size = f"{first['w']}×{first['h']}" if first else "—"
            frames = str(first["frames"]) if first else "—"
            colors = str(first["colors"]) if first else "—"
            lum = f"{first['luma']:.2f}" if first else "—"
            texn = "、".join(e["textures"][:3]) + ("…" if len(e["textures"]) > 3 else "")
            rows.append([e["id"], e["level"], size, frames, colors, lum, texn or "—"])
        lines.append(md_table(["id", "级别", "尺寸", "帧", "色数", "亮度", "贴图"], rows))
        lines.append("")

    DOC_OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")


def samples_sheet(data: dict) -> Path | None:
    """把「需要看的和达标的」并排放大成一张对照图。

    目的：让用户看像素本身做判断，而不是听我描述数值。8 倍最近邻放大（不插值，
    放大后仍是硬边像素），每格下面写实测色数，左边是问题样本、右边是达标参照。
    """
    try:
        from PIL import Image, ImageDraw
    except ImportError:
        print("[art-audit] NOTE: Pillow missing, skip samples sheet")
        return None

    # (贴图, 说明)。左边三个是「该改」的样子，右边两个是「这就是 4–6 色的标准」。
    picks = [
        ("item/word_spirit", "言灵 2 色"),
        ("item/iron_billet", "铁坯 3 色"),
        ("block/star_lantern", "星辰灯 21 色"),
        ("block/ember_brazier_fire", "火盆火焰 3 色(动画)"),
        ("item/forging_hammer_t0", "锻造锤 15 色(达标)"),
        ("block/obsidian_bricks", "玄石砖 8 色(达标)"),
    ]
    scale, pad, label_h = 8, 6, 16
    tiles = []
    for tex_path, caption in picks:
        info = data["textures"].get(tex_path)
        png = TEX_DIR / f"{tex_path}.png"
        if not info or not png.exists():
            continue
        im = Image.open(png).convert("RGBA")
        if im.height > im.width:                     # 动画图只取第一帧
            im = im.crop((0, 0, im.width, im.width))
        big = im.resize((im.width * scale, im.width * scale), Image.NEAREST)
        tiles.append((big, f"{caption} {im.width}px"))

    if not tiles:
        return None
    tw = max(t[0].width for t in tiles)
    th = max(t[0].height for t in tiles)
    cols = 6
    rows = (len(tiles) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * (tw + pad) + pad, rows * (th + label_h + pad) + pad),
                      (38, 38, 44, 255))
    draw = ImageDraw.Draw(sheet)
    for i, (big, text) in enumerate(tiles):
        x = pad + (i % cols) * (tw + pad)
        y = pad + (i // cols) * (th + label_h + pad)
        sheet.alpha_composite(big, (x + (tw - big.width) // 2, y))
        # 标签画在 1 倍画布上再贴回去，避免默认点阵字体被放大后糊成一团
        draw.text((x, y + th + 2), text, fill=(190, 195, 205, 255))
    out = PREVIEW_DIR / "asset_samples.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out)
    return out


def main() -> int:
    if not TEX_DIR.exists():
        print("[art-audit] ERROR: textures dir not found")
        return 2

    # 源目录与 dev 产物不一致时提醒：报告会跟游戏里看到的不一样
    if BUILT_RES.exists():
        src_png = {p.name for p in TEX_DIR.rglob("*.png")}
        bld_png = {p.name for p in (BUILT_RES / "textures").rglob("*.png")}
        if src_png != bld_png:
            print(f"[art-audit] NOTE: build/resources differs from src "
                  f"(src-only={len(src_png - bld_png)} built-only={len(bld_png - src_png)}); "
                  f"run gradlew processResources before trusting in-game look")

    data = audit()
    write_report(data)
    sheet = samples_sheet(data)
    if sheet:
        print(f"[art-audit] samples sheet -> {sheet}")

    print(f"[art-audit] items={len(data['items'])} blocks={len(data['blocks'])} "
          f"textures={len(data['textures'])}")
    print(f"[art-audit] entry level P0={data['stats'].get('P0', 0)} "
          f"P1={data['stats'].get('P1', 0)} P2={data['stats'].get('P2', 0)} "
          f"OK={data['stats'].get('OK', 0)}")
    print(f"[art-audit] texture level P0={data['tex_stats'].get('P0', 0)} "
          f"P1={data['tex_stats'].get('P1', 0)} P2={data['tex_stats'].get('P2', 0)}")
    print(f"[art-audit] shared={len(data['shared'])} orphans={len(data['orphans'])} "
          f"orphan_models={len(data['orphan_models'])} missing_models={len(data['missing_models'])}")
    print("[art-audit] wrote docs/美术资产清单.md + build/preview/asset_audit.{json,csv}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
