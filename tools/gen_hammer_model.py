"""生成锻造锤的 3D 手持模型与调色板贴图。

为什么不用纯 16x16 图标：
    锻造锤是「工具感」很强的物品，2D 图标拿在手里像张纸；
    这里的做法和原版工具一样，用 elements 拼出立体模型，
    再用一张 32x32 的调色板贴图给每个面上色（8px 一个色块 = UV 空间的 4 个单位）。

产物：
    assets/godsmith/textures/item/forging_hammer_3d.png   (32x32 调色板)
    assets/godsmith/models/item/forging_hammer.json       (带 elements 的 3D 模型)
    build/preview/forging_hammer_3d.png                   (预览用大图)
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/godsmith"
PREVIEW = ROOT / "build/preview"

# ---------------------------------------------------------------- 调色板
PALETTE = {
    "iron_light": (0xD8, 0xD8, 0xE0),
    "iron": (0xA8, 0xA8, 0xB4),
    "iron_dark": (0x6E, 0x6E, 0x7E),
    "steel": (0x8A, 0x8A, 0x9A),
    "wood": (0x9C, 0x6B, 0x38),
    "wood_dark": (0x6B, 0x47, 0x22),
    "grip": (0x4A, 0x36, 0x24),
    "gold": (0xD8, 0xAE, 0x3C),
    "gold_dark": (0xA0, 0x7A, 0x20),
    "rune": (0x4F, 0xE0, 0xE0),
    "rune_dark": (0x1F, 0x8A, 0x8A),
    "shadow": (0x55, 0x55, 0x60),
}

# 每个色块 8px，UV 空间 16 个单位 → 8px = 4 个单位
SWATCHES = {
    "iron_light": (0, 0), "iron": (1, 0), "iron_dark": (2, 0), "steel": (3, 0),
    "wood": (0, 1), "wood_dark": (1, 1), "grip": (2, 1), "shadow": (3, 1),
    "gold": (0, 2), "gold_dark": (1, 2), "rune": (2, 2), "rune_dark": (3, 2),
}


def build_texture() -> Image.Image:
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()
    for name, (col, row) in SWATCHES.items():
        r, g, b = PALETTE[name]
        for y in range(row * 8, row * 8 + 8):
            for x in range(col * 8, col * 8 + 8):
                # 轻微的棋盘噪点，避免大面积死板纯色
                shade = 0 if (x + y) % 4 else 6
                px[x, y] = (max(0, r - shade), max(0, g - shade), max(0, b - shade), 255)
    return img


def uv_of(name: str):
    col, row = SWATCHES[name]
    x1, y1 = col * 4.0, row * 4.0
    return [x1, y1, x1 + 4.0, y1 + 4.0]


# ---------------------------------------------------------------- 几何
# 每个部件: (名字, from, to, 侧面色块, 上下色块, 单面覆盖)
PARTS = [
    ("handle", (7.0, 1.0, 7.5), (9.0, 12.5, 8.5), "wood", "wood_dark", {}),
    ("grip", (6.8, 1.2, 7.3), (9.2, 4.2, 8.7), "grip", "grip", {}),
    ("head", (3.0, 11.6, 6.0), (13.0, 14.9, 10.0), "iron", "steel",
     {"north": "rune", "south": "rune"}),
    ("head_top", (3.4, 14.9, 6.4), (12.6, 15.4, 9.6), "steel", "iron_light", {}),
    ("strike_west", (2.4, 11.9, 6.2), (3.0, 14.6, 9.8), "iron_light", "iron_light", {}),
    ("strike_east", (13.0, 11.9, 6.2), (13.6, 14.6, 9.8), "iron_light", "iron_light", {}),
    ("collar", (6.6, 10.8, 7.1), (9.4, 11.6, 8.9), "gold", "gold_dark", {}),
    ("pommel", (7.1, 0.0, 7.1), (8.9, 1.0, 8.9), "gold", "gold_dark", {}),
]

SIDE_FACES = ("north", "south", "east", "west")


def java_element(from_, to, side, ends, overrides):
    faces = {}
    for face in SIDE_FACES:
        faces[face] = {"uv": uv_of(overrides.get(face, side)), "texture": "#0"}
    faces["up"] = {"uv": uv_of(ends), "texture": "#0"}
    faces["down"] = {"uv": uv_of(ends), "texture": "#0"}
    return {"from": list(from_), "to": list(to), "faces": faces}


def build_model():
    return {
        "parent": "minecraft:item/handheld",
        "gui_light": "front",
        "textures": {"0": "godsmith:item/forging_hammer_3d", "particle": "godsmith:item/forging_hammer_3d"},
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
        },
        "elements": [java_element(f, t, s, e, o) for _, f, t, s, e, o in PARTS],
    }


def build_bbmodel():
    """给 Blockbench 预览用的最小工程（只保留几何 + 贴图引用）。"""
    cubes = []
    for name, f, t, side, ends, overrides in PARTS:
        cubes.append({
            "name": name,
            "from": list(f),
            "to": list(t),
            "origin": [8, 8, 8],
            "uv_offset": [0, 0],
            "box_uv": True,
        })
    return {
        "meta": {"format_version": "4.10", "model_format": "bedrock", "box_uv": True},
        "name": "forging_hammer",
        "resolution": {"width": 32, "height": 32},
        "elements": cubes,
        "outliner": [c["name"] for c in cubes],
        "textures": [],
    }


def main():
    ASSETS.mkdir(parents=True, exist_ok=True)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    tex = build_texture()
    tex_path = ASSETS / "textures/item/forging_hammer_3d.png"
    tex_path.parent.mkdir(parents=True, exist_ok=True)
    tex.save(tex_path)

    import json
    model = build_model()
    (ASSETS / "models/item/forging_hammer.json").write_text(
        json.dumps(model, ensure_ascii=False, indent=2), encoding="utf-8")

    tex.resize((256, 256), Image.NEAREST).save(PREVIEW / "forging_hammer_3d.png")
    print("wrote", tex_path)


if __name__ == "__main__":
    main()
