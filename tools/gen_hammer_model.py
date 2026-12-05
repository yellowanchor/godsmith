"""生成锻造锤的 3D 手持模型：细节贴图 + 立方体几何 + 离线等距预览。

和上一版的区别：
    上一版每个面只铺一个 8x8 纯色块，拿在手里像塑料玩具，用户反馈「没有细节、大面积同色」。
    这一版把贴图拆成 16x16 的手绘小块（铆钉、倒角、木纹、缠皮、金箍、符文），
    每个面 UV 指向对应小块，效果接近原版工具。

产物：
    assets/godsmith/textures/item/forging_hammer_3d.png   64x64 图集（4x4 个 16px 小块）
    assets/godsmith/models/item/forging_hammer.json       带 elements 的 3D 模型
    build/preview/forging_hammer_3d.png                   离线等距预览（只为自查，不进游戏）
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/godsmith"
PREVIEW = ROOT / "build/preview"

# ---------------------------------------------------------------- 调色板
# 全部取原版常见色，不引入高饱和纯色（规则见 docs/贴图规范.md）
C = {
    "iron_hi": (0xD8, 0xD8, 0xE0),
    "iron": (0xA8, 0xA8, 0xB4),
    "iron_mid": (0x8A, 0x8A, 0x9A),
    "iron_dark": (0x6E, 0x6E, 0x7E),
    "shadow": (0x55, 0x55, 0x60),
    "wood_hi": (0xB8, 0x7E, 0x45),
    "wood": (0x9C, 0x6B, 0x38),
    "wood_dark": (0x6B, 0x47, 0x22),
    "grip": (0x4A, 0x36, 0x24),
    "grip_hi": (0x5C, 0x45, 0x30),
    "gold_hi": (0xEF, 0xCB, 0x6A),
    "gold": (0xD8, 0xAE, 0x3C),
    "gold_dark": (0xA0, 0x7A, 0x20),
    "rune": (0x4F, 0xE0, 0xE0),
    "rune_dark": (0x1F, 0x8A, 0x8A),
}

TILE = 16  # 每个小块 16x16 像素
ATLAS_COLS = 4
ATLAS_SIZE = TILE * ATLAS_COLS  # 64


def new_tile():
    return Image.new("RGBA", (TILE, TILE), (0, 0, 0, 0))


def fill(img, color):
    img.paste(Image.new("RGBA", img.size, C[color] + (255,)), (0, 0))


def put(img, x, y, color):
    if 0 <= x < TILE and 0 <= y < TILE:
        img.putpixel((x, y), C[color] + (255,))


def rect(img, x0, y0, x1, y1, color):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(img, x, y, color)


# ---------------------------------------------------------------- 各个小块
def tile_iron():
    """锤头侧面：上下倒角 + 四角铆钉 + 横向锻打痕。"""
    img = new_tile()
    fill(img, "iron")
    rect(img, 0, 0, 15, 0, "iron_hi")       # 上沿高光
    rect(img, 0, 15, 15, 15, "iron_dark")   # 下沿暗部
    rect(img, 0, 0, 0, 15, "iron_hi")       # 左沿高光
    rect(img, 15, 0, 15, 15, "iron_mid")    # 右沿渐暗
    for x in range(2, 15, 4):               # 锻打留下的横向细纹
        put(img, x, 5, "iron_mid")
        put(img, x + 1, 9, "iron_mid")
    for cx, cy in ((3, 3), (11, 3), (3, 11), (11, 11)):  # 铆钉
        rect(img, cx, cy, cx + 1, cy + 1, "iron_hi")
        put(img, cx + 1, cy + 1, "iron_dark")
    return img


def tile_rune():
    """锤面：倒角 + 青色符文，符文带暗色描边，像原版附魔符号。"""
    img = new_tile()
    fill(img, "iron_mid")
    rect(img, 0, 0, 15, 0, "iron_hi")
    rect(img, 0, 0, 0, 15, "iron_hi")
    rect(img, 0, 15, 15, 15, "shadow")
    rect(img, 15, 0, 15, 15, "iron_dark")
    rect(img, 1, 1, 14, 14, "iron")
    # 符文：竖笔 + 两道横笔 + 底部小勾
    rect(img, 8, 4, 9, 12, "rune_dark")
    rect(img, 7, 4, 8, 11, "rune")
    rect(img, 4, 6, 11, 7, "rune_dark")
    rect(img, 3, 6, 10, 6, "rune")
    rect(img, 4, 10, 10, 11, "rune_dark")
    rect(img, 4, 9, 9, 10, "rune")
    rect(img, 6, 12, 9, 13, "rune_dark")
    rect(img, 6, 12, 8, 12, "rune")
    return img


def tile_iron_top():
    """锤头顶面：更亮的钢色 + 交叉磨痕。"""
    img = new_tile()
    fill(img, "iron_hi")
    for y in range(0, TILE, 2):
        for x in range(0, TILE, 2):
            if (x + y) % 8 == 0:
                put(img, x, y, "iron")
                put(img, x + 1, y, "iron")
    rect(img, 0, 0, 15, 0, "iron_hi")
    rect(img, 0, 15, 15, 15, "iron_mid")
    rect(img, 15, 0, 15, 15, "iron_mid")
    for i in range(2, 14, 4):
        put(img, i, i, "iron_mid")
        put(img, 15 - i, i, "iron")
    return img


def tile_wood():
    """木柄侧面：竖向木纹 + 一个木节 + 两侧压暗。"""
    img = new_tile()
    fill(img, "wood")
    for x in range(TILE):
        shade = (x * 5) % 3
        color = "wood_hi" if shade == 0 else ("wood_dark" if shade == 2 else "wood")
        rect(img, x, 1, x, 14, color)
    rect(img, 0, 0, 0, 15, "wood_dark")
    rect(img, 15, 0, 15, 15, "wood_dark")
    rect(img, 0, 0, 15, 0, "wood_hi")
    rect(img, 0, 15, 15, 15, "wood_dark")
    # 木节
    rect(img, 6, 5, 9, 8, "wood_dark")
    rect(img, 7, 6, 8, 7, "shadow")
    put(img, 6, 4, "wood_hi")
    return img


def tile_grip():
    """握把：斜向缠皮，明暗交替。"""
    img = new_tile()
    fill(img, "grip")
    for y in range(TILE):
        for x in range(TILE):
            band = (x - y) % 6
            if band in (0, 1):
                put(img, x, y, "grip_hi")
            elif band == 2:
                put(img, x, y, "shadow")
    rect(img, 0, 0, 0, 15, "shadow")
    rect(img, 15, 0, 15, 15, "shadow")
    return img


def tile_gold():
    """金箍：上下压边 + 中间亮线 + 左亮右暗。"""
    img = new_tile()
    fill(img, "gold")
    rect(img, 0, 0, 15, 0, "gold_hi")
    rect(img, 0, 1, 15, 1, "gold_hi")
    rect(img, 0, 14, 15, 15, "gold_dark")
    rect(img, 0, 0, 0, 15, "gold_hi")
    rect(img, 15, 0, 15, 15, "gold_dark")
    for x in range(2, 15, 3):
        put(img, x, 7, "gold_hi")
        put(img, x + 1, 8, "gold_dark")
    return img


def tile_steel():
    """打击面：镜面高光块，体现被砸亮的金属。"""
    img = new_tile()
    fill(img, "iron_hi")
    rect(img, 0, 0, 15, 1, (0xEF, 0xEF, 0xF4) if False else "iron_hi")
    rect(img, 0, 14, 15, 15, "iron_mid")
    rect(img, 14, 0, 15, 15, "iron_mid")
    for i in range(0, TILE, 3):
        rect(img, i, i, i + 1, i, "iron_mid")
    return img


TILES = {
    # 名字: (列, 行, 画图函数)
    "iron": (0, 0, tile_iron),
    "rune": (1, 0, tile_rune),
    "iron_top": (2, 0, tile_iron_top),
    "steel": (3, 0, tile_steel),
    "wood": (0, 1, tile_wood),
    "grip": (1, 1, tile_grip),
    "gold": (2, 1, tile_gold),
}


def build_atlas():
    atlas = Image.new("RGBA", (ATLAS_SIZE, ATLAS_SIZE), (0, 0, 0, 0))
    for name, (col, row, fn) in TILES.items():
        atlas.paste(fn(), (col * TILE, row * TILE))
    return atlas


def uv(name):
    """小块在图集里的 UV 范围（MC 的 UV 空间是 0-16，与图片像素无关）。"""
    col, row, _ = TILES[name]
    step = 16.0 / ATLAS_COLS
    return [col * step, row * step, col * step + step, row * step + step]


# ---------------------------------------------------------------- 几何
# (名字, from, to, {面: 小块名})，没写的面用 side 小块
PARTS = [
    # (名字, from, to, 侧面小块, 是否画符文面)
    ("handle", (7.0, 2.0, 7.5), (9.0, 11.2, 8.5), "wood", False),
    ("grip", (6.8, 2.0, 7.3), (9.2, 5.6, 8.7), "grip", False),
    ("pommel", (6.9, 0.4, 7.4), (9.1, 2.0, 8.6), "gold", False),
    ("collar", (6.6, 9.4, 7.1), (9.4, 10.8, 8.9), "gold", False),
    ("head", (3.2, 10.8, 6.4), (12.8, 14.6, 9.6), "iron", True),
    ("head_top", (3.4, 14.6, 6.6), (12.6, 15.4, 9.4), "iron_top", False),
    ("strike_west", (2.4, 11.0, 6.6), (3.2, 14.4, 9.4), "steel", False),
    ("strike_east", (12.8, 11.0, 6.6), (13.6, 14.4, 9.4), "steel", False),
]


def faces_of(side, rune):
    """决定每个面用哪块贴图：只有锤头正反面嵌符文，其余用各自的侧面小块。"""
    front = "rune" if rune else side
    top = "iron_top" if rune else side
    return {
        "north": front,
        "south": front,
        "east": side,
        "west": side,
        "up": top,
        "down": side,
    }


def build_model():
    elements = []
    for name, f, t, side, rune in PARTS:
        faces = {}
        mapping = faces_of(side, rune)
        for face, tile in mapping.items():
            faces[face] = {"uv": uv(tile), "texture": "#0"}
        elements.append({"name": name, "from": list(f), "to": list(t), "faces": faces})

    return {
        # 注意：绝不能继承 item/handheld 或 item/generated——它们的根模型是 builtin/generated，
        # 1.21.1 遇到该根模型会走「按 layer0 重新生成」的快捷路径，把我们写的 elements 全部丢掉，
        # 结果就是物品渲染成空白。用 block/block 作为根即可沿用我们自己的 elements 与 display。
        "parent": "minecraft:block/block",
        "gui_light": "front",
        "textures": {"0": "godsmith:item/forging_hammer_3d",
                     "particle": "godsmith:item/forging_hammer_3d"},
        "elements": elements,
        # 手持姿势：直接沿用原版 item/handheld 的变换（剑/斧/镐都是这套），
        # 这样第三人称、第一人称的握持角度和挥动动作都与武器一致；
        # 若继承 block/block 的默认 display，会变成「捧着方块」的姿势。
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.5, 0.5, 0.5]},
            "gui": {"rotation": [30, 225, 0], "scale": [0.625, 0.625, 0.625]}
        },
    }


# ---------------------------------------------------------------- 离线等距预览
def tile_avg(tile_name):
    """取小块的平均色，用于画剪影预览（真正的像素细节在图集里看）。"""
    img = TILES[tile_name][2]().convert("RGBA")
    px = [p for p in img.getdata() if p[3] > 0]
    n = len(px)
    return (sum(p[0] for p in px) // n, sum(p[1] for p in px) // n, sum(p[2] for p in px) // n)


def render_preview(path, scale=16, pad=14):
    """等距剪影预览：只用平均色填多边形，验证部件位置与比例。

    像素纹理细节不在预览里体现（图集本身就是细节），这里只看形状对不对。
    """
    import math
    from PIL import ImageDraw

    def project(x, y, z):
        return ((x - z) * math.cos(math.pi / 6), (x + z) * 0.5 - y)

    pts = []
    for _, f, t, _, _2 in PARTS:
        for x in (f[0], t[0]):
            for y in (f[1], t[1]):
                for z in (f[2], t[2]):
                    pts.append(project(x, y, z))
    min_x, max_x = min(p[0] for p in pts), max(p[0] for p in pts)
    min_y, max_y = min(p[1] for p in pts), max(p[1] for p in pts)
    w = int((max_x - min_x) * scale) + pad * 2
    h = int((max_y - min_y) * scale) + pad * 2
    img = Image.new("RGBA", (w, h), (0x1B, 0x1B, 0x20, 255))
    draw = ImageDraw.Draw(img)

    def to_screen(p):
        return ((p[0] - min_x) * scale + pad, (p[1] - min_y) * scale + pad)

    def shade(color, k):
        return tuple(min(255, int(c * k)) for c in color)

    for name, f, t, side, rune in sorted(PARTS, key=lambda p: (p[1][0] + p[2][0]) / 2):
        faces = faces_of(side, rune)
        x0, y0, z0 = f
        x1, y1, z1 = t
        draw.polygon([to_screen(project(*c)) for c in
                      [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)]],
                     fill=shade(tile_avg(faces["south"]), 0.72))
        draw.polygon([to_screen(project(*c)) for c in
                      [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)]],
                     fill=shade(tile_avg(faces["east"]), 0.86))
        draw.polygon([to_screen(project(*c)) for c in
                      [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)]],
                     fill=shade(tile_avg(faces["up"]), 1.0))

    img.save(path)
    return img.size


def main():
    PREVIEW.mkdir(parents=True, exist_ok=True)
    atlas = build_atlas()
    atlas.save(ASSETS / "textures/item/forging_hammer_3d.png")
    model = build_model()
    import json
    (ASSETS / "models/item/forging_hammer.json").write_text(
        json.dumps(model, ensure_ascii=False, indent=2), encoding="utf-8")
    size = render_preview(PREVIEW / "forging_hammer_3d.png")
    print(f"atlas {atlas.size} / elements {len(model['elements'])} / preview {size}")


main()
