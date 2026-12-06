"""M2-B 方块体系生成器（批 1：obsidian 玄石 / truefire 真火石）。

设计原则（和 tools/gen_textures.py 一致）：
- 一切可脚本复现：贴图由调色板 + 程序化笔刷生成，blockstate/模型/战利品/标签/lang 由家族表生成；
- 每个家族只画 6 张底图（block / bricks / tiles / pillar_side / pillar_top / chiseled），
  台阶/楼梯/墙直接引用同一张底图的调色板，不给 72 个方块手画；
- 重跑幂等：生成的 JSON 与 PNG 内容固定（随机数按 (家族, 形状) 播种，不用全局 random）。

用法：
    python tools/gen_block_set.py            # 生成批 1
    python tools/gen_block_set.py --preview  # 额外输出 build/preview/blocks_<family>.png
"""
from __future__ import annotations

import json
import math
import random
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "godsmith"
DATA = ROOT / "src" / "main" / "resources" / "data"
PREVIEW = ROOT / "build" / "preview"


# ---------------------------------------------------------------------------
# 家族表
# ---------------------------------------------------------------------------
# palette 六色：deep 最暗（缝隙）、dark 暗面、mid 主色、light 亮面、accent 点缀、grout 勾缝
FAMILIES = {
    "obsidian": {
        "zh": "玄石",
        "en": "Obsidian",
        "palette": {
            "deep": (18, 15, 30),
            "dark": (36, 27, 54),
            "mid": (51, 36, 77),
            "light": (75, 58, 107),
            "accent": (122, 91, 192),
            "grout": (12, 10, 20),
        },
        "hardness": 50.0,
        "resistance": 1200.0,
        "light": 0,
        "diamond_tool": True,
        "sound": "deepslate",
    },
    "truefire": {
        "zh": "真火石",
        "en": "Truefire",
        "palette": {
            "deep": (42, 12, 6),
            "dark": (74, 22, 8),
            "mid": (110, 36, 16),
            "light": (156, 58, 22),
            "accent": (224, 112, 30),
            "grout": (26, 8, 5),
        },
        "hardness": 4.5,
        "resistance": 12.0,
        "light": 0,
        "diamond_tool": False,
        "sound": "stone",
    },
}

# 8 种形状：(后缀, 中文后缀, 英文后缀, 类型)
SHAPES = [
    ("block", "石", "Block", "cube"),
    ("bricks", "砖", "Bricks", "cube"),
    ("tiles", "瓦", "Tiles", "cube"),
    ("pillar", "柱", "Pillar", "pillar"),
    ("chiseled", "嵌纹", "Chiseled", "cube"),
    ("slab", "台阶", "Slab", "slab"),
    ("stairs", "楼梯", "Stairs", "stairs"),
    ("wall", "墙", "Wall", "wall"),
]


def dump(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# 贴图
# ---------------------------------------------------------------------------
def _img() -> Image.Image:
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def _shade(color, factor: float):
    return tuple(max(0, min(255, int(round(c * factor)))) for c in color[:3])


def _rng(*parts) -> random.Random:
    return random.Random(":".join(str(p) for p in parts))


def _fill_base(img: Image.Image, pal, rnd: random.Random) -> None:
    """石质底：以 mid 为基调，按 2×2 小簇做深浅抖动，避免整片死板。"""
    for y in range(16):
        for x in range(16):
            n = rnd.random()
            color = pal["mid"] if n < 0.56 else (pal["light"] if n < 0.78 else pal["dark"])
            img.putpixel((x, y), color + (255,))


def _bricks(img: Image.Image, pal, rnd: random.Random, brick_h: int = 4) -> None:
    """砖：横缝 + 交错竖缝，缝用 grout，砖块主体按行错开做明暗。"""
    brick_w = 8 if brick_h == 4 else 5
    for y in range(16):
        for x in range(16):
            row = y // brick_h
            offset = (brick_w // 2) * (row % 2)
            in_mortar = (y % brick_h == 0) or ((x + offset) % brick_w == 0)
            if in_mortar:
                img.putpixel((x, y), pal["grout"] + (255,))
                continue
            # 每块砖一个自己的明暗，上沿亮一点、下沿暗一点
            block_seed = (y // brick_h) * 31 + ((x + offset) // brick_w) * 17
            tone = pal["mid"] if block_seed % 3 else pal["light"]
            if y % brick_h == 1:
                tone = pal["light"]
            if y % brick_h == brick_h - 1:
                tone = _shade(tone, 0.82)
            img.putpixel((x, y), tone + (255,))


def _tiles(img: Image.Image, pal, rnd: random.Random) -> None:
    """瓦：4×4 方格，格内留一条亮边、右下压暗，像叠瓦。"""
    for y in range(16):
        for x in range(16):
            if x % 4 == 0 or y % 4 == 0:
                img.putpixel((x, y), pal["grout"] + (255,))
                continue
            tone = pal["mid"] if (x // 4 + y // 4) % 2 else pal["light"]
            if x % 4 == 1 or y % 4 == 1:
                tone = pal["light"]
            if x % 4 == 3 or y % 4 == 3:
                tone = _shade(tone, 0.84)
            img.putpixel((x, y), tone + (255,))


def _pillar_side(img: Image.Image, pal, rnd: random.Random) -> None:
    """柱侧：两条竖向凹槽 + 顶部/底部各一条横棱。"""
    _fill_base(img, pal, rnd)
    for y in range(16):
        for x in (4, 5, 10, 11):
            img.putpixel((x, y), pal["deep"] + (255,))
        for x in (3, 6, 9, 12):
            img.putpixel((x, y), pal["light"] + (255,))
    for y in (0, 1, 14, 15):
        for x in range(16):
            img.putpixel((x, y), pal["grout"] + (255,))


def _pillar_top(img: Image.Image, pal, rnd: random.Random) -> None:
    """柱顶：同心方框，中心留一块亮面。"""
    _fill_base(img, pal, rnd)
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 7:
                continue
            if d > 6:
                img.putpixel((x, y), pal["grout"] + (255,))
            elif d > 4.5:
                img.putpixel((x, y), pal["dark"] + (255,))
            elif d > 2.5:
                img.putpixel((x, y), pal["light"] + (255,))


def _chiseled(img: Image.Image, pal, rnd: random.Random) -> None:
    """嵌纹：中间一个菱形符文，四角各一颗小钉。"""
    _fill_base(img, pal, rnd)
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) + abs(y - 7.5)
            if d < 1.6:
                img.putpixel((x, y), pal["accent"] + (255,))
            elif d < 3.2:
                img.putpixel((x, y), pal["deep"] + (255,))
            elif d < 4.0:
                img.putpixel((x, y), pal["light"] + (255,))
    for cx, cy in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel((cx, cy), pal["accent"] + (255,))


def _speckle(img: Image.Image, pal, rnd: random.Random, count: int = 6) -> None:
    """在图上撒几颗 accent 亮点（玄石紫光 / 真火余烬）。"""
    for _ in range(count):
        x, y = rnd.randrange(1, 15), rnd.randrange(1, 15)
        img.putpixel((x, y), pal["accent"] + (255,))


def make_textures() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    for fam, spec in FAMILIES.items():
        pal = spec["palette"]
        block = _img()
        _fill_base(block, pal, _rng(fam, "block"))
        _speckle(block, pal, _rng(fam, "speckle"))
        out[f"{fam}_block"] = block

        bricks = _img()
        _bricks(bricks, pal, _rng(fam, "bricks"))
        out[f"{fam}_bricks"] = bricks

        tiles = _img()
        _tiles(tiles, pal, _rng(fam, "tiles"))
        out[f"{fam}_tiles"] = tiles

        side = _img()
        _pillar_side(side, pal, _rng(fam, "pillar_side"))
        out[f"{fam}_pillar_side"] = side

        top = _img()
        _pillar_top(top, pal, _rng(fam, "pillar_top"))
        out[f"{fam}_pillar_top"] = top

        chis = _img()
        _chiseled(chis, pal, _rng(fam, "chiseled"))
        out[f"{fam}_chiseled"] = chis
    return out


# ---------------------------------------------------------------------------
# 方块状态
# ---------------------------------------------------------------------------
FACING_Y = {"east": 0, "south": 90, "west": 180, "north": 270}

# 楼梯（与 vanilla oak_stairs 同一套映射，抄错就会朝向乱）
STAIRS = {
    ("bottom", "straight"): {"east": 0, "north": 270, "south": 90, "west": 180},
    ("top", "straight"): {"east": 180, "north": 90, "south": 270, "west": 0},
    ("bottom", "inner_left"): {"east": 270, "north": 180, "south": 0, "west": 90},
    ("top", "inner_left"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("bottom", "inner_right"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("top", "inner_right"): {"east": 270, "north": 180, "south": 0, "west": 90},
    ("bottom", "outer_left"): {"east": 270, "north": 180, "south": 0, "west": 90},
    ("top", "outer_left"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("bottom", "outer_right"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("top", "outer_right"): {"east": 270, "north": 180, "south": 0, "west": 90},
}
STAIRS_MODEL = {
    "straight": "stairs",
    "inner_left": "stairs_inner",
    "inner_right": "stairs_inner",
    "outer_left": "stairs_outer",
    "outer_right": "stairs_outer",
}


def blockstate(fam: str, shape: str) -> dict:
    rid = f"{fam}_{shape}"
    block = f"godsmith:block/{rid}"
    if shape in ("block", "bricks", "tiles", "chiseled"):
        return {"variants": {"": {"model": block}}}
    if shape == "pillar":
        return {"variants": {
            "axis=y": {"model": block},
            "axis=z": {"model": block, "x": 90},
            "axis=x": {"model": block, "x": 90, "y": 90},
        }}
    if shape == "slab":
        return {"variants": {
            "type=bottom": {"model": block},
            "type=top": {"model": f"{block}_top"},
            "type=double": {"model": f"godsmith:block/{fam}_block"},
        }}
    if shape == "stairs":
        # rid 已经是 <fam>_stairs，拼变体模型前先去掉 _stairs，否则得到 obsidian_stairs_stairs
        stair_base = rid[: -len("_stairs")]
        variants = {}
        for (half, kind), rotations in STAIRS.items():
            for facing, y in rotations.items():
                entry = {"model": f"godsmith:block/{stair_base}_{STAIRS_MODEL[kind]}"}
                if STAIRS_MODEL[kind] != "stairs":
                    entry = {"model": f"godsmith:block/{stair_base}_{STAIRS_MODEL[kind]}", "y": y}
                    if half == "top":
                        entry["x"] = 180
                else:
                    entry["y"] = y
                    if half == "top":
                        entry["x"] = 180
                variants[f"facing={facing},half={half},shape={kind}"] = entry
        return {"variants": variants}
    if shape == "wall":
        parts = [{"when": {"up": "true"}, "apply": {"model": f"godsmith:block/{rid}_post"}}]
        for side, y in (("north", 270), ("east", 0), ("south", 90), ("west", 180)):
            parts.append({"when": {"up": "false", side: "low"},
                          "apply": {"model": f"godsmith:block/{rid}_side", "y": y, "uvlock": True}})
            parts.append({"when": {"up": "false", side: "tall"},
                          "apply": {"model": f"godsmith:block/{rid}_side_tall", "y": y, "uvlock": True}})
        return {"multipart": parts}
    raise ValueError(shape)


def models(fam: str, shape: str) -> dict[str, dict]:
    rid = f"{fam}_{shape}"
    tex = f"godsmith:block/{fam}"
    out: dict[str, dict] = {}
    if shape in ("block", "bricks", "tiles", "chiseled"):
        out[f"block/{rid}"] = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{tex}_{shape}"}}
    elif shape == "pillar":
        out[f"block/{rid}"] = {"parent": "minecraft:block/cube_column",
                               "textures": {"side": f"{tex}_pillar_side", "end": f"{tex}_pillar_top"}}
    elif shape == "slab":
        textures = {"bottom": f"{tex}_block", "top": f"{tex}_block", "side": f"{tex}_block"}
        out[f"block/{rid}"] = {"parent": "minecraft:block/slab", "textures": textures}
        out[f"block/{rid}_top"] = {"parent": "minecraft:block/slab_top", "textures": textures}
    elif shape == "stairs":
        textures = {"bottom": f"{tex}_block", "top": f"{tex}_block", "side": f"{tex}_block"}
        out[f"block/{rid}"] = {"parent": "minecraft:block/stairs", "textures": textures}
        stair_base = rid[: -len("_stairs")]
        out[f"block/{stair_base}_stairs_inner"] = {"parent": "minecraft:block/stairs_inner", "textures": textures}
        out[f"block/{stair_base}_stairs_outer"] = {"parent": "minecraft:block/stairs_outer", "textures": textures}
    elif shape == "wall":
        wall = {"wall": f"{tex}_bricks"}
        out[f"block/{rid}_post"] = {"parent": "minecraft:block/template_wall_post", "textures": wall}
        out[f"block/{rid}_side"] = {"parent": "minecraft:block/template_wall_side", "textures": wall}
        out[f"block/{rid}_side_tall"] = {"parent": "minecraft:block/template_wall_side_tall", "textures": wall}
        out[f"block/{rid}_inventory"] = {"parent": "minecraft:block/wall_inventory", "textures": wall}
    return out


def item_model(fam: str, shape: str) -> dict:
    rid = f"{fam}_{shape}"
    if shape == "pillar":
        return {"parent": f"godsmith:block/{rid}"}
    if shape == "wall":
        return {"parent": f"godsmith:block/{rid}_inventory"}
    return {"parent": f"godsmith:block/{rid}"}


def loot_table(fam: str, shape: str) -> dict:
    rid = f"{fam}_{shape}"
    entry: dict = {"type": "minecraft:item", "name": f"godsmith:{rid}"}
    if shape == "slab":
        entry["functions"] = [{
            "function": "minecraft:set_count",
            "count": 2,
            "conditions": [{"condition": "minecraft:block_state_property", "block": f"godsmith:{rid}",
                            "properties": {"type": "double"}}],
        }, {"function": "minecraft:explosion_decay"}]
    else:
        entry["functions"] = [{"function": "minecraft:explosion_decay"}]
    return {
        "type": "minecraft:block",
        "pools": [{"rolls": 1.0, "bonus_rolls": 0.0, "entries": [entry]}],
        "random_sequence": f"godsmith:blocks/{rid}",
    }


# ---------------------------------------------------------------------------
# lang（追加式，幂等）
# ---------------------------------------------------------------------------
ZH: dict[str, str] = {}
EN: dict[str, str] = {}


def add_lang(fam: str, shape: str) -> None:
    spec = FAMILIES[fam]
    shape_zh = dict((s[0], s[1]) for s in SHAPES)[shape]
    shape_en = dict((s[0], s[2]) for s in SHAPES)[shape]
    ZH[f"block.godsmith.{fam}_{shape}"] = f"{spec['zh']}{shape_zh}"
    EN[f"block.godsmith.{fam}_{shape}"] = f"{spec['en']} {shape_en}"


def merge_lang() -> None:
    for name, table in (("zh_cn", ZH), ("en_us", EN)):
        path = ASSETS / "lang" / f"{name}.json"
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        data.update(table)
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# 预览
# ---------------------------------------------------------------------------
def preview(textures: dict[str, Image.Image]) -> None:
    names = sorted(textures)
    scale = 6
    cell = 16 * scale + 6
    cols = 6
    rows = math.ceil(len(names) / cols)
    sheet = Image.new("RGBA", (cols * cell + 6, rows * cell + 6), (32, 34, 38, 255))
    for i, name in enumerate(names):
        img = textures[name].resize((16 * scale, 16 * scale), Image.NEAREST)
        sheet.paste(img, ((i % cols) * cell + 6, (i // cols) * cell + 6), img)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    sheet.save(PREVIEW / "blocks_batch1.png")
    print(f"  + {PREVIEW / 'blocks_batch1.png'}")


# ---------------------------------------------------------------------------
def cleanup_stale() -> None:
    """删掉改名后遗留的旧模型（例如曾经的 <fam>_stairs_stairs_inner）。

    旧 JSON 留在包里不会报错，只会在某个朝向的楼梯上显示成缺失模型（紫黑格），
    很难和「模型写错」区分，所以生成前统一清一遍。
    """
    models = ROOT / "src/main/resources/assets/godsmith/models/block"
    for path in sorted(models.glob("*_stairs_stairs*.json")):
        path.unlink()
        print(f"  - removed stale model {path.name}")


def main() -> None:
    cleanup_stale()
    want_preview = "--preview" in sys.argv
    textures = make_textures()
    for name, img in textures.items():
        path = ASSETS / "textures" / "block" / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path)
        print(f"  + {path.relative_to(ROOT)}")

    for fam in FAMILIES:
        for shape, *_ in SHAPES:
            rid = f"{fam}_{shape}"
            dump(ASSETS / "blockstates" / f"{rid}.json", blockstate(fam, shape))
            for key, model in models(fam, shape).items():
                dump(ASSETS / "models" / f"{key}.json", model)
            dump(ASSETS / "models" / "item" / f"{rid}.json", item_model(fam, shape))
            dump(DATA / "godsmith" / "loot_table" / "blocks" / f"{rid}.json", loot_table(fam, shape))
            add_lang(fam, shape)

    merge_lang()

    # 挖掘标签：**必须与已有内容合并**，不能整文件覆盖
    # —— data/minecraft/tags/... 这些文件是 gen_data.py 也在写的（矿石、熔炉外壳），
    # 直接 dump 会把别的条目一起冲掉，表现为「矿石突然挖不动了」。
    def merge_tag(relative: str, values: list[str]) -> None:
        path = DATA / relative
        existing = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
        merged = list(dict.fromkeys(list(existing.get("values", [])) + values))
        dump(path, {"replace": False, "values": merged})

    merge_tag("minecraft/tags/block/mineable/pickaxe.json",
              [f"godsmith:{fam}_{shape}" for fam in FAMILIES for shape, *_ in SHAPES])
    merge_tag("minecraft/tags/block/needs_diamond_tool.json",
              [f"godsmith:{fam}_{shape}" for fam, spec in FAMILIES.items() if spec["diamond_tool"]
               for shape, *_ in SHAPES])
    merge_tag("minecraft/tags/item/walls.json",
              [f"godsmith:{fam}_wall" for fam in FAMILIES])

    if want_preview:
        preview(textures)
    print(f"方块家族生成完毕：{len(FAMILIES)} 家族 × {len(SHAPES)} 形状 = {len(FAMILIES) * len(SHAPES)} 个方块")


if __name__ == "__main__":
    main()
