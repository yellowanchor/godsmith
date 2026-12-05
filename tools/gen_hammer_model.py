"""生成锻造锤的 3D 手持模型：细节贴图 + 立方体几何 + 离线等距预览。

和上一版的区别：
    上一版每个面只铺一个 8x8 纯色块，拿在手里像塑料玩具，用户反馈「没有细节、大面积同色」。
    这一版把贴图拆成 16x16 的手绘小块（铆钉、倒角、木纹、缠皮、金箍、符文），
    每个面 UV 指向对应小块，效果接近原版工具。

产物：
    assets/godsmith/textures/item/forging_hammer_3d.png   32x32 图集（4x4 个 8px 小块，原版颗粒度）
    assets/godsmith/models/item/forging_hammer.json       带 elements 的 3D 模型
    build/preview/forging_hammer_3d.png                   离线等距预览（只为自查，不进游戏）
"""
from pathlib import Path

import random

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

TILE = 8  # 每个小块 8x8 像素：图集 32x32，颗粒度和原版物品贴图一致
ATLAS_COLS = 4
ATLAS_SIZE = TILE * ATLAS_COLS  # 32


def new_tile():
    return Image.new("RGBA", (TILE, TILE), (0, 0, 0, 0))


def put(img, x, y, color):
    if 0 <= x < TILE and 0 <= y < TILE:
        img.putpixel((x, y), C[color] + (255,))


def rect(img, x0, y0, x1, y1, color):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(img, x, y, color)


def grain(img, shades, weights, seed):
    """用同一色系的近色随机铺，制造材质颗粒感（避免整片同色）。"""
    rnd = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            put(img, x, y, rnd.choices(shades, weights)[0])


def bevel(img, hi, mid, dark):
    """左上受光、右下压暗的 1 像素倒角。"""
    rect(img, 0, 0, TILE - 1, 0, hi)
    rect(img, 0, 0, 0, TILE - 1, hi)
    rect(img, 0, TILE - 1, TILE - 1, TILE - 1, dark)
    rect(img, TILE - 1, 0, TILE - 1, TILE - 1, mid)


# ---------------------------------------------------------------- 各个小块（8x8）
def tile_iron():
    """锤头侧面：近色颗粒 + 倒角 + 四角铆钉 + 两道锻痕。"""
    img = new_tile()
    grain(img, ["iron", "iron_mid", "iron_hi"], [6, 3, 2], 11)
    bevel(img, "iron_hi", "iron_mid", "iron_dark")
    for cx, cy in ((1, 1), (5, 1), (1, 5), (5, 5)):
        put(img, cx, cy, "iron_hi")
        put(img, cx + 1, cy + 1, "iron_dark")
    put(img, 2, 3, "iron_mid")
    put(img, 3, 3, "iron_mid")
    put(img, 4, 5, "iron_mid")
    put(img, 5, 5, "iron_mid")
    return img


def tile_rune():
    """锤面：近色颗粒 + 内凹边框 + 青色符文（带暗绿描边）。"""
    img = new_tile()
    grain(img, ["iron_mid", "iron", "iron_dark"], [5, 3, 2], 12)
    rect(img, 0, 0, TILE - 1, 0, "shadow")
    rect(img, 0, 0, 0, TILE - 1, "shadow")
    rect(img, 0, TILE - 1, TILE - 1, TILE - 1, "iron_dark")
    rect(img, TILE - 1, 0, TILE - 1, TILE - 1, "iron_dark")
    rect(img, 1, 1, 6, 1, "iron_hi")
    rect(img, 1, 1, 1, 6, "iron_hi")
    # 符文：十字带勾
    rect(img, 3, 2, 4, 6, "rune_dark")
    rect(img, 2, 4, 6, 4, "rune_dark")
    rect(img, 3, 3, 3, 5, "rune")
    rect(img, 3, 4, 5, 4, "rune")
    put(img, 4, 6, "rune")
    return img


def tile_iron_top():
    """锤头顶面：更亮的近色颗粒 + 交叉磨痕，像被反复敲打过的钢面。"""
    img = new_tile()
    grain(img, ["iron_hi", "iron", "iron_mid"], [5, 3, 2], 13)
    bevel(img, "iron_hi", "iron", "iron_mid")
    for i in (1, 3, 5):
        put(img, i, i, "iron_mid")
        put(img, TILE - 1 - i, i, "iron")
    put(img, 2, 4, "iron_mid")
    return img


def tile_steel():
    """打击面：整块被砸亮的镜面，亮部用近白、暗部用铁灰。"""
    img = new_tile()
    grain(img, ["iron_hi", "iron", "iron_mid"], [7, 3, 1], 14)
    rect(img, 0, 0, TILE - 1, 0, "iron_hi")
    rect(img, 0, 0, 0, TILE - 1, "iron_hi")
    rect(img, 0, TILE - 1, TILE - 1, TILE - 1, "iron_mid")
    for i in range(TILE):
        if i % 3 == 0:
            put(img, i, TILE - 1 - i, "iron")
    return img


def tile_wood():
    """木柄：竖向木纹（三种近色交替）+ 一个木节 + 上下压暗。"""
    img = new_tile()
    for x in range(TILE):
        shade = ("wood_hi", "wood", "wood", "wood_dark")[(x * 3 + 1) % 4]
        rect(img, x, 0, x, TILE - 1, shade)
    rect(img, 3, 3, 4, 4, "wood_dark")
    put(img, 3, 3, "shadow")
    rect(img, 0, 0, TILE - 1, 0, "wood_hi")
    rect(img, 0, TILE - 1, TILE - 1, TILE - 1, "shadow")
    return img


def tile_grip():
    """握把：斜向缠皮，明暗交替，两端压暗。"""
    img = new_tile()
    for y in range(TILE):
        for x in range(TILE):
            band = (x + y) % 4
            color = "grip_hi" if band == 0 else ("grip" if band in (1, 2) else "shadow")
            put(img, x, y, color)
    rect(img, 0, 0, 0, TILE - 1, "shadow")
    rect(img, TILE - 1, 0, TILE - 1, TILE - 1, "shadow")
    return img


def tile_gold():
    """金箍：近色颗粒 + 上下压边 + 竖向高光。"""
    img = new_tile()
    grain(img, ["gold", "gold_hi", "gold_dark"], [5, 2, 2], 15)
    rect(img, 0, 0, TILE - 1, 0, "gold_hi")
    rect(img, 0, TILE - 1, TILE - 1, TILE - 1, "gold_dark")
    rect(img, 1, 1, 1, 5, "gold_hi")
    rect(img, 5, 1, 5, 5, "gold_dark")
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


# 绕 Y 轴 90° 的「面名」映射：向量 (x,y,z) 旋转后 x'=z, z'=-x，
# 所以 北(-Z)->西(-X)，南(+Z)->东(+X)，东(+X)->北(-Z)，西(-X)->南(+Z)，上下不变。
FACE_ROT90 = {"north": "west", "west": "south", "south": "east", "east": "north",
              "up": "up", "down": "down"}


ROT_Y_DEG = 0.0  # 几何绕 Y 轴预旋转角度：0 = 锤头长边留在 X 轴（屏幕水平方向）


def rot_y(el, deg):
    """把元素绕 Y 轴转 90°（以模型中心 8 为轴），把锤头长边从 X 换到 Z。

    为什么要转：原版工具的手持变换 [0,-90,55] 会把模型 +X 转到屏幕 -Z。
    锤头长边若留在 X 上，一转就变成「对着镜头的一摞」，看着像横在手臂上；
    先把长边转到 Z，转完正好落在屏幕水平方向，才是「锤头横着、锤柄穿过手朝上」。
    """
    if abs(deg) < 1e-6:
        return el
    import math
    a = math.radians(deg)
    ca, sa = math.cos(a), math.sin(a)
    (x0, y0, z0), (x1, y1, z1) = el["from"], el["to"]
    xs, zs = [], []
    for x in (x0, x1):
        for z in (z0, z1):
            dx, dz = x - 8, z - 8
            xs.append(8 + dx * ca + dz * sa)
            zs.append(8 - dx * sa + dz * ca)
    el["from"] = [min(xs), y0, min(zs)]
    el["to"] = [max(xs), y1, max(zs)]
    if abs(deg - 90) < 1e-6:
        el["faces"] = {FACE_ROT90[d]: f for d, f in el["faces"].items()}
    return el


def build_model(parts=None, atlas_name="forging_hammer_3d"):
    parts = parts if parts is not None else PARTS
    elements = []
    for name, f, t, side, rune in parts:
        faces = {}
        mapping = faces_of(side, rune)
        for face, tile in mapping.items():
            faces[face] = {"uv": uv(tile), "texture": "#0"}
        elements.append(rot_y({"name": name, "from": list(f), "to": list(t), "faces": faces}, ROT_Y_DEG))

    return {
        # 注意：绝不能继承 item/handheld 或 item/generated——它们的根模型是 builtin/generated，
        # 1.21.1 遇到该根模型会走「按 layer0 重新生成」的快捷路径，把我们写的 elements 全部丢掉，
        # 结果就是物品渲染成空白。用 block/block 作为根即可沿用我们自己的 elements 与 display。
        "parent": "minecraft:block/block",
        "gui_light": "front",
        "textures": {"0": f"godsmith:item/{atlas_name}",
                     "particle": f"godsmith:item/{atlas_name}"},
        "elements": elements,
        # 手持姿势：不能照抄原版重锤的 [0,-90,55]。
        # 重锤是 2D 贴图（薄片），绕 Y 转 -90 只是让薄片侧过来；
        # 我们的锤子是真实 3D 方块，锤头在 X 方向宽 9.6，绕 Y 一转就把
        # 这个宽度转进了 Z（对着镜头），看起来就成了「横在手臂上、锤头朝下」。
        # 所以第三人称只保留 Z 轴的倾斜（把锤子斜插进手里，锤头朝上偏左），
        # 不再做 Y 轴旋转；第一人称同理，倾斜小一点。
        "display": {
            # 完全照抄原版 item/handheld（剑就是这样拿的）：绕 Y 转 -90 把锤头宽度转到前后方向，
            # 再绕 Z 倾斜 55 度，于是锤头在前上方、锤柄顺着拳心朝下。
            "thirdperson_righthand": {"rotation": [50, -90, 55], "translation": [0, 1.5, 2.0], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 2.0, 0.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [-80, 90, 25], "translation": [1.13, 2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 8.0, 1.13], "scale": [0.68, 0.68, 0.68]},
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


# ---------------------------------------------------------------- 造型预设与档位配色
# 造型只改「从哪里到哪里、用哪块贴图」，贴图本身共用同一套小块，
# 所以 7 档 × 3 造型只需要 7 张图集 + 21 个模型文件。
SHAPES = {
    # 0：方头战锤（默认，最稳）
    0: PARTS,
    # 1：圆头锤（锤头更窄更高，两端外凸，像砸金属用的小锤）
    1: [
        ("handle", (7.2, 2.0, 7.6), (8.8, 11.4, 8.4), "wood", False),
        ("grip", (7.0, 2.0, 7.4), (9.0, 5.8, 8.6), "grip", False),
        ("pommel", (7.0, 0.4, 7.4), (9.0, 2.0, 8.6), "gold", False),
        ("collar", (6.8, 9.6, 7.3), (9.2, 10.8, 8.7), "gold", False),
        ("head", (4.6, 10.8, 6.8), (11.4, 14.2, 9.2), "iron", True),
        ("head_top", (5.6, 14.2, 7.0), (10.4, 15.0, 9.0), "iron_top", False),
        ("strike_west", (4.0, 11.2, 7.0), (4.6, 13.8, 9.0), "steel", False),
        ("strike_east", (11.4, 11.2, 7.0), (12.0, 13.8, 9.0), "steel", False),
    ],
    # 2：巨锤（锤头更宽更厚、柄更长，重击感）
    2: [
        ("handle", (7.1, 1.6, 7.5), (8.9, 12.0, 8.5), "wood", False),
        ("grip", (6.8, 1.6, 7.2), (9.2, 5.6, 8.8), "grip", False),
        ("pommel", (6.8, 0.2, 7.2), (9.2, 1.6, 8.8), "gold", False),
        ("collar", (6.4, 10.6, 7.0), (9.6, 11.8, 9.0), "gold", False),
        ("head", (2.0, 11.6, 5.6), (14.0, 15.6, 10.4), "iron", True),
        ("head_top", (2.4, 15.6, 6.0), (13.6, 16.4, 10.0), "iron_top", False),
        ("strike_west", (1.2, 11.8, 6.2), (2.0, 15.4, 9.8), "steel", False),
        ("strike_east", (14.0, 11.8, 6.2), (14.8, 15.4, 9.8), "steel", False),
    ],
}

# 每档只换金属色与符文色，木柄、缠皮保持不变（保持「同一把锤子被强化」的观感）
TIER_RECOLOR = {
    0: {},  # 初级：原始铁色
    1: {"iron_hi": (0xCB, 0xD6, 0xE6), "iron": (0x9F, 0xAE, 0xC2), "iron_mid": (0x7E, 0x8C, 0xA0),
        "iron_dark": (0x5F, 0x6B, 0x7C), "shadow": (0x4A, 0x54, 0x62)},
    2: {"iron_hi": (0xE8, 0xCF, 0x9A), "iron": (0xC9, 0xA0, 0x63), "iron_mid": (0xA8, 0x80, 0x40),
        "iron_dark": (0x7E, 0x5D, 0x2C), "shadow": (0x5E, 0x45, 0x20)},
    3: {"iron_hi": (0xD6, 0xEF, 0xD2), "iron": (0xA8, 0xD0, 0xA0), "iron_mid": (0x7F, 0xA9, 0x7A),
        "iron_dark": (0x5C, 0x7E, 0x58), "shadow": (0x44, 0x5C, 0x42), "rune": (0x7C, 0xF0, 0x7C)},
    4: {"iron_hi": (0xCB, 0xD9, 0xF5), "iron": (0x93, 0xAE, 0xE0), "iron_mid": (0x6C, 0x86, 0xB8),
        "iron_dark": (0x4C, 0x61, 0x8C), "shadow": (0x38, 0x47, 0x64), "rune": (0x8F, 0xC8, 0xFF)},
    5: {"iron_hi": (0xDC, 0xCB, 0xF5), "iron": (0xB0, 0x92, 0xE0), "iron_mid": (0x8A, 0x6B, 0xB8),
        "iron_dark": (0x63, 0x48, 0x8C), "shadow": (0x49, 0x34, 0x64), "rune": (0xD9, 0x9C, 0xFF)},
    6: {"iron_hi": (0xFF, 0xE9, 0xA8), "iron": (0xF2, 0xC7, 0x4E), "iron_mid": (0xC9, 0x9A, 0x2E),
        "iron_dark": (0x96, 0x70, 0x1C), "shadow": (0x6E, 0x52, 0x14), "rune": (0xFF, 0xF2, 0xB0)},
}


# 外观主题：玩家可以不管档位，直接选一套配色（0=铁、1=钢、2=青铜、3=苍绿、4=湛蓝、5=紫电、6=神金、7=赤炎）
THEME_RECOLOR = [
    {},
    TIER_RECOLOR[1],
    TIER_RECOLOR[2],
    TIER_RECOLOR[3],
    TIER_RECOLOR[4],
    TIER_RECOLOR[5],
    TIER_RECOLOR[6],
    {"iron_hi": (0xF0, 0xC8, 0xC0), "iron": (0xC0, 0x6A, 0x5A), "iron_mid": (0x9C, 0x4A, 0x3E),
     "iron_dark": (0x74, 0x32, 0x28), "shadow": (0x54, 0x22, 0x1C), "rune": (0xFF, 0xB0, 0x70)},
]


def recolored_atlas(tier):
    """把基础图集按档位换色：逐像素查表，命中基础色就替换。"""
    base = build_atlas()
    mapping = TIER_RECOLOR.get(tier, {})
    if not mapping:
        return base
    table = {}
    for key, new in mapping.items():
        if key in C:
            table[C[key]] = new
    px = base.load()
    for y in range(base.height):
        for x in range(base.width):
            r, g, b, a = px[x, y]
            new = table.get((r, g, b))
            if new is not None:
                px[x, y] = (new[0], new[1], new[2], a)
    return base


def recolored_by(mapping):
    """按给定色表重映射整张图集。"""
    base = build_atlas()
    table = {C[k]: v for k, v in mapping.items() if k in C}
    if not table:
        return base
    px = base.load()
    for y in range(base.height):
        for x in range(base.width):
            r, g, b, a = px[x, y]
            new = table.get((r, g, b))
            if new is not None:
                px[x, y] = (new[0], new[1], new[2], a)
    return base


def main():
    import json

    PREVIEW.mkdir(parents=True, exist_ok=True)
    written = []
    for tier in range(7):
        atlas_name = f"forging_hammer_t{tier}"
        recolored_atlas(tier).save(ASSETS / f"textures/item/{atlas_name}.png")
        for shape, parts in SHAPES.items():
            model = build_model(parts, atlas_name)
            out = ASSETS / f"models/item/forging_hammer_s{shape}_t{tier}.json"
            out.write_text(json.dumps(model, ensure_ascii=False, indent=2), encoding="utf-8")
            written.append(out.name)

    # 外观主题（A 方案）：8 套配色 × 3 造型，玩家可任选，与档位脱钩
    for theme in range(len(THEME_RECOLOR)):
        atlas_name = f"forging_hammer_th{theme}"
        recolored_by(THEME_RECOLOR[theme]).save(ASSETS / f"textures/item/{atlas_name}.png")
        for shape, parts in SHAPES.items():
            model = build_model(parts, atlas_name)
            out = ASSETS / f"models/item/forging_hammer_s{shape}_th{theme}.json"
            out.write_text(json.dumps(model, ensure_ascii=False, indent=2), encoding="utf-8")

    # 物品总模型：默认样子 + 按 custom_model_data 切换
    #   0..20  = 造型*7 + 档位（跟随档位配色）
    #   21..44 = 21 + 造型*8 + 主题（玩家自选配色）
    base_model = build_model(SHAPES[0], "forging_hammer_t0")
    overrides = []
    for shape in SHAPES:
        for tier in range(7):
            index = shape * 7 + tier
            if index == 0:
                continue
            overrides.append({
                "predicate": {"custom_model_data": index},
                "model": f"godsmith:item/forging_hammer_s{shape}_t{tier}",
            })
    for shape in SHAPES:
        for theme in range(len(THEME_RECOLOR)):
            overrides.append({
                "predicate": {"custom_model_data": 21 + shape * 8 + theme},
                "model": f"godsmith:item/forging_hammer_s{shape}_th{theme}",
            })
    base_model["overrides"] = overrides
    (ASSETS / "models/item/forging_hammer.json").write_text(
        json.dumps(base_model, ensure_ascii=False, indent=2), encoding="utf-8")

    render_preview(PREVIEW / "forging_hammer_3d.png")
    print(f"档位图集 7 张 + 主题图集 {len(THEME_RECOLOR)} 张 / 模型 {len(written) + 24} 个 / overrides {len(overrides)} 条")


if __name__ == "__main__":
    main()
