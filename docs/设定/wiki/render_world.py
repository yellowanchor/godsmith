# -*- coding: utf-8 -*-
"""生成世界观区的主视觉图：三层世界（冷壳 / 砧面 / 炉膛）的剖面。

原则和 render_item3d.py 一致：**只用游戏里真实存在的 16x16 贴图**，最近邻放大后拼贴，
不手绘、不加噪点——颜色全来自模组与客户端 jar，改贴图后重跑即可同步。

剖面不是三条直线横带：分界线按 8px 台阶起伏（世界被锻打过、边界是断口），
炉膛一侧从缝里透出暖光，三层各自压暗，让文字压上去也读得清。

    python docs/设定/wiki/render_world.py    # -> docs/设定/wiki/img/world_layers.png
"""
import io
import zipfile
from pathlib import Path

from PIL import Image, ImageEnhance

W, H = 1200, 420
TILE = 64                 # 每块贴图放大后的边长（16px × 4）
STEP = 8                  # 分界线的最小台阶


def find_root():
    here = Path(__file__).resolve()
    for p in [here.parent, *here.parents]:
        if (p / "src/main/resources/assets/godsmith").is_dir():
            return p
    raise SystemExit("找不到仓库根（需要 src/main/resources/assets/godsmith）")


ROOT = find_root()
TEX = ROOT / "src/main/resources/assets/godsmith/textures"


def _vanilla_zip():
    cands = sorted((ROOT / "build/moddev/artifacts").glob("*client-extra*.jar"))
    return zipfile.ZipFile(cands[0]) if cands else None


_VZ = _vanilla_zip()


def tex(name):
    """取贴图：模组贴图写 `frost_stone`，原版写 `minecraft:block/stone`。"""
    if name.startswith("minecraft:"):
        rel = name.split(":", 1)[1]
        if _VZ is None:
            raise SystemExit("需要 build/moddev/artifacts/*client-extra*.jar 才能读原版贴图")
        return Image.open(io.BytesIO(_VZ.read("assets/minecraft/textures/%s.png" % rel))).convert("RGBA")
    p = TEX / "block" / (name + ".png")
    if not p.is_file():
        p = TEX / "item" / (name + ".png")
    return Image.open(p).convert("RGBA")


def cell(name, shade=1.0, size=TILE):
    img = tex(name).resize((size, size), Image.NEAREST)
    if shade == 1.0:
        return img
    return ImageEnhance.Brightness(img).enhance(shade)


# ---------------------------------------------------------------- 分界线
# 固定的台阶表：读起来像断口，且每次重跑结果一致（禁随机，否则 git 每次脏）
EDGE_SHELL = [0, 1, 0, 2, 1, 0, 1, 3, 2, 0, 1, 1, 0, 2, 1, 0, 0, 1, 2, 0]
EDGE_ANVIL = [0, 0, 1, 2, 1, 0, 2, 3, 1, 0, 2, 1, 0, 1, 3, 2, 0, 1, 0, 1]


def edge(x, base, table):
    """第 x 列的分界线 y（台阶化到 STEP）。"""
    return base + STEP * table[(x // TILE) % len(table)]


canvas = Image.new("RGBA", (W, H), (12, 10, 9, 255))

# ---------------------------------------------------------------- 三层铺砖
# 冷壳：末地石为底、虚空石压暗，整体往下压两档亮度（末地是「冷壳」，不该发亮）
shell_base = cell("void_stone", 0.34)
shell_alt = cell("minecraft:block/end_stone", 0.40)
anvil_base = cell("minecraft:block/stone", 0.50)
anvil_alt = cell("minecraft:block/deepslate", 0.42)
furn_base = cell("minecraft:block/netherrack", 0.80)
furn_alt = cell("minecraft:block/netherrack", 0.68)


def pick(col, row):
    """格子级的确定性伪随机（禁 random，否则 git 每次脏）。"""
    return (col * 7 + row * 13 + (col * row) % 5) % 100


for x in range(0, W, TILE):
    ys = edge(x, 96, EDGE_SHELL)
    ya = edge(x, 240, EDGE_ANVIL)
    col = x // TILE
    for y in range(0, H, TILE):
        row = y // TILE
        r = pick(col, row)
        if y < ys:
            img = shell_alt if r < 24 else shell_base
        elif y < ya:
            img = anvil_alt if r < 34 else anvil_base
        else:
            img = furn_alt if r < 40 else furn_base
        canvas.alpha_composite(img, (x, y))
        # 跨界的格子：让下层压在上面，边界自然错开一格
        if ys - TILE < y < ys:
            canvas.alpha_composite(anvil_alt if pick(col, row + 1) < 34 else anvil_base, (x, y))
        if ya - TILE < y < ya:
            canvas.alpha_composite(furn_alt if pick(col, row + 2) < 40 else furn_base, (x, y))

# 冷壳压一层紫（末地是冷壳，不是草地）
for x in range(0, W, STEP):
    ys = edge(x, 96, EDGE_SHELL)
    canvas.alpha_composite(Image.new("RGBA", (STEP, ys), (104, 88, 178, 26)), (x, 0))

# ---------------------------------------------------------------- 缝与光
# 冷壳 / 砧面之间：一道冷暗缝（上面是壳，下面是挨锤的面）
# 砧面 / 炉膛之间：一道烧红的缝 + 向上透出的暖光
for x in range(0, W, STEP):
    ys = edge(x, 96, EDGE_SHELL)
    ya = edge(x, 240, EDGE_ANVIL)
    canvas.alpha_composite(Image.new("RGBA", (STEP, 2), (22, 18, 26, 255)), (x, ys))
    canvas.alpha_composite(Image.new("RGBA", (STEP, 1), (255, 138, 26, 235)), (x, ya - 1))
    canvas.alpha_composite(Image.new("RGBA", (STEP, 1), (255, 196, 92, 190)), (x, ya - 2))
    for i in range(1, 7):                     # 暖光往上渗：越远越淡
        a = int(52 * (1 - i / 7.0))
        canvas.alpha_composite(Image.new("RGBA", (STEP, 1), (255, 120, 30, a)), (x, ya - 2 - i))

# ---------------------------------------------------------------- 点缀
def put(img, x, y, scale=2):
    canvas.alpha_composite(img.resize((16 * scale, 16 * scale), Image.NEAREST), (x, y))


for ore, spots in (("earth_vein_ore", [(300, 150), (860, 176)]),
                   ("deepslate_tin_ore", [(520, 196)]),
                   ("deepslate_silver_ore", [(1080, 160)])):
    try:
        for x, y in spots:
            put(ImageEnhance.Brightness(tex(ore)).enhance(0.72), x, y, 2)
    except (FileNotFoundError, KeyError):
        pass

put(ImageEnhance.Brightness(tex("primordial_ore")).enhance(0.86), 360, 196)
put(ImageEnhance.Brightness(tex("truefire_magma_block")).enhance(0.95), 800, 316)
put(ImageEnhance.Brightness(tex("void_stone")).enhance(0.6), 620, 40)
put(ImageEnhance.Brightness(tex("starfall_rock")).enhance(0.72), 980, 52)

# ---------------------------------------------------------------- 摆件
core = tex("material_furnace_core_front").resize((16 * 6, 16 * 6), Image.NEAREST)
cx = 150
cy = edge(cx, 240, EDGE_ANVIL) - core.height + 6
# 炉子底下的暖光
for i in range(10):
    a = int(60 * (1 - i / 10.0))
    canvas.alpha_composite(Image.new("RGBA", (110, 2), (255, 140, 40, a)), (cx - 15, cy + core.height - 4 + i * 2))
canvas.alpha_composite(core, (cx, cy))

hammer_path = ROOT / "docs/设定/wiki/render/forging_hammer.png"
if hammer_path.is_file():
    hammer = Image.open(hammer_path).convert("RGBA").resize((132, 132), Image.LANCZOS)
    canvas.alpha_composite(hammer, (cx + core.width + 18, cy - 44))

# 整体压暗一层（文字要压在上面；只留缝里的光）
canvas.alpha_composite(Image.new("RGBA", (W, H), (12, 9, 8, 108)))
for x in range(0, W, STEP):
    ya = edge(x, 240, EDGE_ANVIL)
    canvas.alpha_composite(Image.new("RGBA", (STEP, 1), (255, 138, 26, 230)), (x, ya - 1))
    canvas.alpha_composite(Image.new("RGBA", (STEP, 1), (255, 200, 104, 170)), (x, ya - 2))
    for i in range(1, 8):
        a = int(64 * (1 - i / 8.0))
        canvas.alpha_composite(Image.new("RGBA", (STEP, 1), (255, 118, 28, a)), (x, ya - 2 - i))

# ---------------------------------------------------------------- 压边
for i in range(56):
    a = int(150 * (1 - i / 56.0))
    canvas.alpha_composite(Image.new("RGBA", (W, 1), (10, 8, 7, a)), (0, i))
    canvas.alpha_composite(Image.new("RGBA", (W, 1), (8, 6, 6, a)), (0, H - 1 - i))
for i in range(70):
    a = int(110 * (1 - i / 70.0))
    canvas.alpha_composite(Image.new("RGBA", (1, H), (10, 8, 7, a)), (i, 0))
    canvas.alpha_composite(Image.new("RGBA", (1, H), (10, 8, 7, a)), (W - 1 - i, 0))

out = ROOT / "docs/设定/wiki/img/world_layers.png"
out.parent.mkdir(parents=True, exist_ok=True)
canvas.convert("RGB").save(out, optimize=True)
print("[world] %s (%dx%d, %d bytes)" % (out.relative_to(ROOT).as_posix(), W, H, out.stat().st_size))
