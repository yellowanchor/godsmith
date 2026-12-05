"""把 21 个锻造锤模型渲染成一张对照表，检查「档位换色 + 造型」是否真的不一样。

只做等距剪影 + 面平均色（真正的像素细节在图集里），用来快速比对形状与配色。
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/godsmith"
OUT = ROOT / "build/preview/forge_hammers_sheet.png"

SHAPES = {0: "方头战锤", 1: "圆头锤", 2: "巨锤"}
TIERS = 7


def face_color(atlas, uv):
    u0, v0, u1, v1 = uv
    w, h = atlas.size
    box = atlas.crop((int(u0 / 16 * w), int(v0 / 16 * h), max(1, int(u1 / 16 * w)), max(1, int(v1 / 16 * h))))
    px = [p for p in box.convert("RGBA").getdata() if p[3] > 0] or [(128, 128, 128, 255)]
    n = len(px)
    return tuple(sum(p[i] for p in px) // n for i in range(3))


def render(model, atlas, size=150):
    elements = model["elements"]
    pts = []
    for el in elements:
        for x in (el["from"][0], el["to"][0]):
            for y in (el["from"][1], el["to"][1]):
                for z in (el["from"][2], el["to"][2]):
                    pts.append((x - z) * math.cos(math.pi / 6) * 9 + (x + z) * 0.5 * 0)
    proj = lambda x, y, z: ((x - z) * math.cos(math.pi / 6), (x + z) * 0.5 - y)
    pts = [proj(*p) for p in [(el["from"][0], el["from"][1], el["from"][2]) for el in elements]] + \
          [proj(*p) for p in [(el["to"][0], el["to"][1], el["to"][2]) for el in elements]] + \
          [proj(*p) for p in [(el["from"][0], el["to"][1], el["to"][2]) for el in elements]] + \
          [proj(*p) for p in [(el["to"][0], el["from"][1], el["from"][2]) for el in elements]]
    min_x = min(p[0] for p in pts)
    max_x = max(p[0] for p in pts)
    min_y = min(p[1] for p in pts)
    max_y = max(p[1] for p in pts)
    scale = (size - 24) / max(max_x - min_x, max_y - min_y)
    img = Image.new("RGBA", (size, size), (26, 26, 32, 255))
    d = ImageDraw.Draw(img)

    def to_screen(p):
        return ((p[0] - min_x) * scale + 12, (p[1] - min_y) * scale + 12)

    polys = []
    for el in elements:
        x0, y0, z0 = el["from"]
        x1, y1, z1 = el["to"]
        faces = el["faces"]
        # 南面（朝向观察者的近侧）
        polys.append((z1, [to_screen(proj(x0, y1, z1)), to_screen(proj(x1, y1, z1)),
                           to_screen(proj(x1, y0, z1)), to_screen(proj(x0, y0, z1))],
                      face_color(atlas, faces["south"]["uv"]), 0.75))
        polys.append((x1, [to_screen(proj(x1, y1, z0)), to_screen(proj(x1, y1, z1)),
                           to_screen(proj(x1, y0, z1)), to_screen(proj(x1, y0, z0))],
                      face_color(atlas, faces["east"]["uv"]), 0.88))
        polys.append((y1 + 100, [to_screen(proj(x0, y1, z1)), to_screen(proj(x1, y1, z1)),
                                 to_screen(proj(x1, y1, z0)), to_screen(proj(x0, y1, z0))],
                      face_color(atlas, faces["up"]["uv"]), 1.0))
    polys.sort(key=lambda p: p[0])
    for _, quad, color, k in polys:
        rgb = tuple(min(255, int(c * k)) for c in color)
        d.polygon(quad, fill=rgb + (255,))
    return img


def main():
    cell = 150
    label_w = 76
    sheet = Image.new("RGBA", (label_w + cell * TIERS, cell * len(SHAPES)), (26, 26, 32, 255))
    d = ImageDraw.Draw(sheet)
    for row, (shape, name) in enumerate(SHAPES.items()):
        d.text((6, row * cell + cell // 2), name, fill=(210, 210, 220, 255))
        for tier in range(TIERS):
            mp = ASSETS / f"models/item/forging_hammer_s{shape}_t{tier}.json"
            atlas = Image.open(ASSETS / f"textures/item/forging_hammer_t{tier}.png").convert("RGBA")
            model = json.loads(mp.read_text(encoding="utf-8"))
            sheet.alpha_composite(render(model, atlas, cell), (label_w + tier * cell, row * cell))
            d.text((label_w + tier * cell + 6, row * cell + 6), f"T{tier}", fill=(150, 150, 160, 255))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT)
    print("wrote", OUT, sheet.size)


main()
