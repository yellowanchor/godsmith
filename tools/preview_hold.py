"""离线预览：把模型按给定的 display 旋转/位移/缩放画出来，用来判断「拿在手上」的朝向。

只做正交投影 + 面片平均色，不追求光影，目的是看朝向对不对：
锤头该在上方、锤柄该朝下伸进手里。
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
MODEL = ROOT / "src/main/resources/assets/godsmith/models/item/forging_hammer.json"
ATLAS = ROOT / "src/main/resources/assets/godsmith/textures/item/forging_hammer_3d.png"
OUT = ROOT / "build/preview"

PALETTE = [  # 与生成器一致的固定色，用于给面上色
    (0xD8, 0xD8, 0xE0), (0xA8, 0xA8, 0xB4), (0x8A, 0x8A, 0x9A), (0x6E, 0x6E, 0x7E),
    (0xB8, 0x7E, 0x45), (0x9C, 0x6B, 0x38), (0x6B, 0x47, 0x22), (0x4A, 0x36, 0x24),
    (0xEF, 0xCB, 0x6A), (0xD8, 0xAE, 0x3C), (0xA0, 0x7A, 0x20),
]


def face_color(model, face):
    """按 UV 到图集里取平均色。"""
    atlas = Image.open(ATLAS).convert("RGBA")
    u0, v0, u1, v1 = face["uv"]
    w, h = atlas.size
    x0, y0 = int(u0 / 16 * w), int(v0 / 16 * h)
    x1, y1 = max(x0 + 1, int(u1 / 16 * w)), max(y0 + 1, int(v1 / 16 * h))
    box = atlas.crop((x0, y0, x1, y1))
    px = [p for p in box.getdata() if p[3] > 0] or [(128, 128, 128, 255)]
    n = len(px)
    return tuple(sum(p[i] for p in px) // n for i in range(3))


def rotate(p, deg):
    """绕 Z 轴旋转（第三人称手持主要就是这一下倾斜）。"""
    a = math.radians(deg)
    x, y, z = p
    return (x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a), z)


def load():
    return json.loads(MODEL.read_text(encoding="utf-8"))


def render(slot, tilt, out_name):
    model = load()
    disp = model["display"][slot]
    rot = disp.get("rotation", [0, 0, 0])
    scale = disp.get("scale", [1, 1, 1])

    pts, faces = [], []
    for el in model["elements"]:
        f, t = el["from"], el["to"]
        corners = [(x, y, z) for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])]
        idx = {c: i for i, c in enumerate(corners)}
        for direction, face in el["faces"].items():
            # 每个方向的 4 个顶点（模型坐标）
            x0, y0, z0 = f
            x1, y1, z1 = t
            quad = {
                "north": [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)],
                "south": [(x1, y0, z1), (x0, y0, z1), (x0, y1, z1), (x1, y1, z1)],
                "west": [(x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1)],
                "east": [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)],
                "up": [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)],
                "down": [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
            }[direction]
            faces.append((quad, face_color(model, face)))

    # 居中 + 缩放 + 只绕 Z 倾斜（第三人称视角近似）
    W = H = 220
    img = Image.new("RGBA", (W, H), (0x1B, 0x1B, 0x20, 255))
    draw = ImageDraw.Draw(img)
    scale_px = 10.0
    polys = []
    for quad, color in faces:
        pts2 = []
        for (x, y, z) in quad:
            x, y, z = x - 8, y - 8, z - 8
            x *= scale[0]; y *= scale[1]; z *= scale[2]
            x, y, z = rotate((x, y, z), tilt)
            # 正交投影：屏幕 x = x，屏幕 y = -y（世界 Y 向上）
            pts2.append((W / 2 + x * scale_px, H / 2 - y * scale_px))
        polys.append((sum(p[2] for p in quad) / 4, pts2, color))
    polys.sort(key=lambda p: p[0])  # 远到近
    for _, pts2, color in polys:
        draw.polygon(pts2, fill=color + (255,), outline=(30, 30, 36, 255))
    OUT.mkdir(parents=True, exist_ok=True)
    img.save(OUT / out_name)
    print("wrote", OUT / out_name, "tilt=", tilt)


if __name__ == "__main__":
    render("thirdperson_righthand", 55, "hold_try_055.png")
    render("thirdperson_righthand", -55, "hold_try_m055.png")
    render("thirdperson_righthand", 0, "hold_try_000.png")
