"""画五档强化石（同款造型、不同配色），并生成确认用的预览图与 Blockbench 工程。

只输出到 build/preview/stones/，确认后才写进 assets 并接进代码。

造型沿用原来的菱形矿石：左上受光、右下背光、中间一颗亮核。
五档配色：
    下品  浅灰   中品  绿   上品  蓝   极品  紫   终极  红（额外带星芒）
"""
import base64
import json
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "build/preview/stones"

# (id, 中文名, base, dark, light, accent)
TIERS = [
    # (id, 中文名, 主色, 暗部, 亮部, 高光核) —— 第二版再压暗：亮面不再接近纯白
    ("stone_inferior", "下品强化石", (140, 140, 150), (88, 88, 100), (172, 172, 182), (204, 204, 212)),
    ("stone_common", "中品强化石", (70, 136, 58), (36, 84, 28), (110, 168, 96), (172, 204, 160)),
    ("stone_superior", "上品强化石", (66, 100, 164), (28, 54, 110), (110, 140, 196), (180, 196, 228)),
    ("stone_exquisite", "极品强化石", (124, 74, 164), (68, 30, 102), (158, 116, 196), (204, 186, 226)),
    ("stone_ultimate", "终极强化石", (168, 56, 56), (100, 20, 20), (204, 110, 110), (232, 190, 190)),
]

# 菱形每一行的左右边界（与原来的强化石完全一致，保证造型统一）
ROWS = {1: (7, 8), 2: (6, 9), 3: (5, 10), 4: (4, 11), 5: (3, 12),
        6: (3, 12), 7: (3, 12), 8: (3, 12), 9: (4, 11), 10: (5, 10),
        11: (6, 9), 12: (7, 8)}


def rgba(c):
    return (c[0], c[1], c[2], 255)


def draw_stone(tier):
    """同款菱形矿石：沿 45° 对角线切成「受光面 / 中间面 / 背光面」三块。"""
    _, _, base, dark, light, accent = tier
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    for y, (x0, x1) in ROWS.items():
        for x in range(x0, x1 + 1):
            # 以宝石中心 (7.5, 7) 为原点，沿对角线判断属于哪一面
            along = (x - 7.5) + (y - 7.0)
            if along <= -3.5:
                color = light
            elif along >= 3.0:
                color = dark
            else:
                color = base
            d.point([(x, y)], fill=rgba(color))

    # 高光核：左上 2x2
    d.rectangle([6, 4, 7, 5], fill=rgba(accent))
    # 内核暗面：右下 2x2，压出宝石的厚度
    d.rectangle([8, 8, 9, 9], fill=rgba(dark))
    # 底面收边
    d.line([(7, 12), (8, 12)], fill=rgba(dark))
    return img


def sheet(images, scale=10, gap=6):
    w = len(images) * 16 * scale + (len(images) - 1) * gap
    h = 16 * scale
    out = Image.new("RGBA", (w, h), (24, 24, 28, 255))
    for i, img in enumerate(images):
        big = img.resize((16 * scale, 16 * scale), Image.NEAREST)
        out.alpha_composite(big, (i * (16 * scale + gap), 0))
    return out


def bbmodel(images):
    textures = []
    elements = []
    for i, (tier, img) in enumerate(zip(TIERS, images)):
        buf = OUT / f"{tier[0]}.png"
        img.save(buf)
        data = base64.b64encode(buf.read_bytes()).decode("ascii")
        textures.append({"name": tier[1], "source": f"data:image/png;base64,{data}"})
        x = i * 20
        elements.append({
            "name": tier[1],
            "from": [x, 0, 0],
            "to": [x + 16, 16, 0.02],
            "faces": {k: {"uv": [0, 0, 16, 16], "texture": i} for k in ("north", "south")},
            "type": "cube",
        })
    model = {
        "meta": {"format_version": "4.10", "model_format": "java_block"},
        "name": "强化石五档",
        "resolution": {"width": 16, "height": 16},
        "elements": elements,
        "outliner": [],
        "textures": textures,
    }
    path = OUT / "stones.bbmodel"
    path.write_text(json.dumps(model, ensure_ascii=False), encoding="utf-8")
    return path


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    images = [draw_stone(t) for t in TIERS]

    for tier, img in zip(TIERS, images):
        img.save(OUT / f"{tier[0]}.png")
        img.resize((16 * 12, 16 * 12), Image.NEAREST).save(OUT / f"{tier[0]}_big.png")

    sheet(images, scale=10, gap=6).save(OUT / "stones_sheet.png")
    sheet(images, scale=24, gap=10).save(OUT / "stones_sheet_big.png")
    model = bbmodel(images)
    print("wrote", OUT / "stones_sheet.png")
    print("wrote", model)
    for tier in TIERS:
        print(" ", tier[0], tier[1])


if __name__ == "__main__":
    main()
