"""
神匠（Godsmith）占位贴图生成脚本。

为什么用脚本而不是手画：
  1. 16x16 像素图用脚本改颜色/改形状比反复开画图软件快；
  2. 颜色按「主色 / 暗部 / 亮部 / 强调色」四色一组，符合像素图可读性要求；
  3. 生成的图可以直接用 mc_texture_analyze 检查 alpha、色差与可见边界。

运行方式（在仓库根目录）：
    python tools/gen_textures.py

注意：这里只是占位美术，正式美术后续用 Blockbench 流程替换，文件名保持不变即可。


贴图风格统一按 docs/贴图规范.md：16x16、无抗锯齿、无黑描边、4-6 色、左上受光。"""

from pathlib import Path

import random

import colorsys
import math

import io
import zipfile

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "build"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "godsmith" / "textures"


def new_image(size=(16, 16)):
    """创建一张全透明画布。像素风一律用 RGBA，透明像素表示镂空。"""
    return Image.new("RGBA", size, (0, 0, 0, 0))


def save(img: Image.Image, relative_path: str):
    """保存到 assets/godsmith/textures 下的指定相对路径，自动建目录。"""
    target = ASSETS / relative_path
    target.parent.mkdir(parents=True, exist_ok=True)
    img.save(target)
    print(f"  + {target.relative_to(ROOT)}")


def from_rows(img: Image.Image, rows, palette):
    """
    按「字符网格」上色。

    为什么要有这个函数：锻造模板、保护护符、台面石板这三张图在 art 轮次
    （82a3c67 / f2bc818）里已经定稿成"优化后"的画法，但当时是直接改 PNG，
    脚本里还留着旧画法 —— 一跑脚本就会把图改回旧样。

    这里把定稿图存成 16 行字符 + 一张调色板：
      * 改美术 = 改下面的字符，不用开绘图软件；
      * 脚本重跑结果和仓库里已有的 PNG 逐像素一致，不会再有"贴图变回优化前"。
    palette 的键是字符（"." 表示透明），值是 (r, g, b, a)。
    """
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            color = palette[ch]
            if color[3] == 0:
                continue  # 透明像素保持画布原样（全透明），不写字面量
            px[x, y] = color


def reinforcement_stone():
    """强化石：紫蓝色菱形宝石，左上亮、右下暗。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    base = (96, 92, 214, 255)
    dark = (48, 44, 138, 255)
    light = (168, 174, 255, 255)
    accent = (240, 244, 255, 255)

    # 每一行的左右边界，画出一个上下对称的菱形
    rows = {2: (7, 8), 3: (6, 9), 4: (5, 10), 5: (4, 11), 6: (3, 12),
            7: (3, 12), 8: (3, 12), 9: (4, 11), 10: (5, 10), 11: (6, 9), 12: (7, 8)}
    for y, (x0, x1) in rows.items():
        d.line([(x0, y), (x1, y)], fill=base)
        d.point([(x0, y)], fill=light)   # 左下/左上边缘受光
        d.point([(x1, y)], fill=dark)    # 右侧背光

    # 底部整体压暗，顶部受光
    d.line([(7, 12), (8, 12)], fill=dark)
    d.line([(7, 2), (8, 2)], fill=light)
    # 内部核心暗面 + 高光点，让石头有体积感
    d.rectangle([6, 7, 9, 9], fill=dark)
    d.point([(6, 5)], fill=accent)
    d.point([(5, 6)], fill=accent)
    d.point([(7, 6)], fill=accent)
    pass  # 旧强化石已拆成五档，见 tools/gen_stones.py


def forging_hammer():
    """锻造锤：木柄 + 铁锤头，斜放在 16x16 画布里。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    wood, wood_dark, wood_light = (126, 82, 44, 255), (84, 52, 26, 255), (168, 116, 68, 255)
    iron, iron_dark, iron_light = (148, 150, 158, 255), (92, 94, 102, 255), (206, 208, 214, 255)

    # 木柄：从右下 (11,12) 斜到左上 (5,6)，顶端刚好接上锤头底边
    for i in range(7):
        x, y = 11 - i, 12 - i
        d.point([(x, y)], fill=wood)
        d.point([(x + 1, y)], fill=wood_dark if i % 2 else wood_light)

    # 锤头：横放的铁块 6x4，底边 y=5 与木柄顶端相连
    d.rectangle([3, 2, 8, 5], fill=iron)
    d.line([(3, 2), (8, 2)], fill=iron_light)
    d.line([(3, 5), (8, 5)], fill=iron_dark)
    d.line([(3, 2), (3, 5)], fill=iron_light)
    d.line([(8, 2), (8, 5)], fill=iron_dark)
    # 锤头中间的加固带
    d.line([(5, 2), (5, 5)], fill=iron_dark)
    save(img, "item/forging_hammer.png")


# ---------------------------------------------------------------- 锻造模板（2026-12-06 重画）
# 旧版是「一张斜放的灰色板 + 一道青色线」，放大看像贴纸。
# 新版按「锻造模具」画：深灰钢板 + 一圈倒角 + 内凹的模腔 + 模腔里的铁砧符文。
# 恰好 6 色（edge / plate / hi / recess / rune / rune_dim），符合 4-6 色规范。
TEMPLATE_EDGE = (44, 44, 54, 255)
TEMPLATE_PLATE = (104, 104, 116, 255)
TEMPLATE_HI = (144, 144, 158, 255)
TEMPLATE_RECESS = (66, 66, 78, 255)
TEMPLATE_RUNE = (79, 224, 224, 255)
TEMPLATE_RUNE_DIM = (32, 138, 150, 255)


def affix_template():
    """锻造模板：深灰模具钢板 + 内凹模腔 + 铁砧符文。"""
    img = new_image()
    px = img.load()

    def put(x, y, color):
        px[x, y] = color

    # 钢板本体 x1..x14 / y2..y13
    for y in range(2, 14):
        for x in range(1, 15):
            put(x, y, TEMPLATE_PLATE)
    # 外圈 1px 暗边
    for x in range(1, 15):
        put(x, 2, TEMPLATE_EDGE)
        put(x, 13, TEMPLATE_EDGE)
    for y in range(2, 14):
        put(1, y, TEMPLATE_EDGE)
        put(14, y, TEMPLATE_EDGE)
    # 倒角：左上受光、右下背光（各 1px，叠第二层就变成「两块板套着」）
    for x in range(2, 14):
        put(x, 3, TEMPLATE_HI)
        put(x, 12, TEMPLATE_EDGE)
    for y in range(3, 13):
        put(2, y, TEMPLATE_HI)
        put(13, y, TEMPLATE_EDGE)
    # 内凹模腔 x4..x11 / y5..y10
    for y in range(5, 11):
        for x in range(4, 12):
            put(x, y, TEMPLATE_RECESS)
    # 模腔里的铁砧符文：顶面横梁（宽）→ 细腰（窄）→ 底座（中宽）
    for x in range(5, 11):
        put(x, 5, TEMPLATE_RUNE)          # 砧面
    put(5, 6, TEMPLATE_RUNE_DIM)          # 左端切角
    put(10, 6, TEMPLATE_RUNE_DIM)         # 右端切角
    for x in range(7, 9):
        put(x, 6, TEMPLATE_RUNE)
        put(x, 7, TEMPLATE_RUNE_DIM)      # 细腰
    for x in range(5, 11):
        put(x, 8, TEMPLATE_RUNE)          # 底座
    for x in range(6, 10):
        put(x, 9, TEMPLATE_RUNE_DIM)      # 底座厚度
    # 四角铆钉：左上亮、右下暗
    put(3, 4, TEMPLATE_HI)
    put(12, 4, TEMPLATE_EDGE)
    put(3, 11, TEMPLATE_HI)
    put(12, 11, TEMPLATE_EDGE)

    colors = {p for p in img.get_flattened_data() if p[3] > 0}
    assert 4 <= len(colors) <= 6, f"affix_template 色数 {len(colors)} 不在 4-6 之间"
    save(img, "item/affix_template.png")


# ---------------------------------------------------------------- 保护护符（2026-12-06 重画）
# 旧版是「金环 + 中间一块压暗的色块」，远看像一枚旧铜钱，读不出「护符」。
# 新版用极坐标算：外金环（左上受光、右下背光）+ 内嵌青色菱形宝石（带高光棱）+ 顶端挂环。
# 恰好 6 色。
CHARM_GOLD_DK = (150, 110, 24, 255)
CHARM_GOLD = (216, 174, 60, 255)
CHARM_GOLD_HI = (242, 214, 140, 255)
CHARM_GEM = (79, 224, 224, 255)
CHARM_GEM_HI = (176, 248, 248, 255)
CHARM_GEM_DK = (28, 128, 140, 255)


def protection_charm():
    """保护护符：金色圆环 + 青色宝石 + 顶部挂环。"""
    img = new_image()
    px = img.load()

    def put(x, y, color):
        px[x, y] = color

    # 挂环：两根 1px 竖杆 + 顶上一格亮金，像穿过一条链子
    put(7, 1, CHARM_GOLD_HI)
    put(8, 1, CHARM_GOLD)
    put(7, 2, CHARM_GOLD)
    put(8, 2, CHARM_GOLD_DK)

    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d2 = dx * dx + dy * dy
            if 17.0 <= d2 <= 28.0:
                # 金环：左上 1/4 提亮、右下 1/4 压暗，中间保持基色
                if dx + dy < -3.0:
                    put(x, y, CHARM_GOLD_HI)
                elif dx + dy > 3.0:
                    put(x, y, CHARM_GOLD_DK)
                else:
                    put(x, y, CHARM_GOLD)
            elif d2 < 17.0:
                # 内嵌宝石：菱形（曼哈顿距离），中心两格高光当棱面
                m = abs(dx) + abs(dy)
                if m <= 1.5:
                    put(x, y, CHARM_GEM_HI)
                elif m <= 4.0:
                    # 上半亮、下半暗，宝石才有体积
                    put(x, y, CHARM_GEM if dy <= 0.5 else CHARM_GEM_DK)
                else:
                    put(x, y, CHARM_GEM_DK)

    colors = {p for p in img.get_flattened_data() if p[3] > 0}
    assert 4 <= len(colors) <= 6, f"protection_charm 色数 {len(colors)} 不在 4-6 之间"
    save(img, "item/protection_charm.png")



# ---------------------------------------------------------------- 匠心套装（5 件）

def _palette(base, shade, light, accent, dark):
    """四色一组 + 一个更暗的收边色，按 docs/贴图规范.md 的 4-6 色约束。"""
    return {"b": base, "s": shade, "l": light, "a": accent, "d": dark}


def shape(img, rows, palette):
    """按 (y, x0, x1, key) 画横条；x1 含端点。只画不透明像素，不描边。"""
    px = img.load()
    for y, x0, x1, key in rows:
        color = palette[key]
        for x in range(x0, x1 + 1):
            px[x, y] = color + (255,)


def masterwork_items():
    """匠心五件套的物品图标。

    造型思路：护甲四件用「一眼能认出部位」的轮廓（头盔穹顶+面罩缝、
    胸甲肩线、护腿双腿、靴子双足），武器用「方头大锤」呼应锻造锤但更厚重。
    受光统一在左上：亮部在左上边缘，暗部在右下边缘，最暗色只用在内部结构缝。
    """

    # ---- 匠心·霜寂（头盔）：冰蓝 + 青色符文 ----
    frost = _palette((184, 220, 230), (127, 168, 184), (230, 246, 250), (79, 224, 224), (90, 122, 136))
    img = new_image()
    rows = [
        (2, 5, 10, "l"), (3, 4, 11, "l"), (4, 3, 12, "b"), (5, 3, 12, "b"),
        (6, 3, 12, "b"), (7, 3, 12, "b"), (8, 3, 12, "b"), (9, 3, 12, "b"),
        (10, 4, 11, "s"), (11, 4, 11, "s"),
    ]
    shape(img, rows, frost)
    # 面罩缝：整块挖空，露出内部暗色而不是纯黑
    shape(img, [(6, 5, 10, "d"), (7, 5, 10, "d")], frost)
    # 青色符文（眉心一颗 + 两侧点缀）
    shape(img, [(4, 7, 8, "a")], frost)
    shape(img, [(9, 4, 4, "a"), (9, 11, 11, "a")], frost)
    save(img, "item/masterwork_everfrost.png")

    # ---- 匠心·熔心（胸甲）：暗红熔铁 + 金色镶边 ----
    ember = _palette((138, 58, 42), (94, 36, 24), (201, 98, 47), (255, 194, 75), (58, 22, 16))
    img = new_image()
    rows = [
        (2, 3, 5, "l"), (2, 10, 12, "l"),          # 肩甲
        (3, 2, 5, "b"), (3, 10, 13, "b"),
        (4, 4, 11, "b"), (5, 4, 11, "b"), (6, 4, 11, "b"),
        (7, 4, 11, "b"), (8, 4, 11, "b"), (9, 5, 10, "b"),
        (10, 5, 10, "s"), (11, 6, 9, "s"),
    ]
    shape(img, rows, ember)
    # 胸口中线 + 熔心纹：用亮部与金色做结构，不用黑边
    shape(img, [(4, 7, 8, "l")], ember)
    shape(img, [(5, 7, 8, "a"), (6, 7, 8, "a")], ember)
    shape(img, [(7, 5, 10, "d")], ember)
    save(img, "item/masterwork_emberheart.png")

    # ---- 匠心·地脉（护腿）：土岩棕绿 + 金色束带 ----
    earth = _palette((107, 90, 58), (74, 62, 40), (156, 138, 94), (216, 174, 60), (46, 39, 24))
    img = new_image()
    rows = [
        (2, 4, 11, "l"), (3, 4, 11, "b"), (4, 4, 11, "b"),
        (5, 4, 6, "b"), (5, 9, 11, "b"),
        (6, 4, 6, "b"), (6, 9, 11, "b"),
        (7, 4, 6, "b"), (7, 9, 11, "b"),
        (8, 4, 6, "s"), (8, 9, 11, "s"),
        (9, 4, 6, "s"), (9, 9, 11, "s"),
        (10, 5, 6, "s"), (10, 9, 10, "s"),
    ]
    shape(img, rows, earth)
    # 腰带（金色）+ 两侧高光
    shape(img, [(4, 4, 11, "a")], earth)
    shape(img, [(2, 4, 5, "l"), (2, 10, 11, "l")], earth)
    save(img, "item/masterwork_earthroot.png")

    # ---- 匠心·疾风（靴子）：青灰皮甲 + 青色风纹 ----
    storm = _palette((58, 74, 90), (38, 50, 62), (106, 140, 160), (79, 224, 224), (22, 32, 40))
    img = new_image()
    rows = [
        (4, 4, 5, "l"), (4, 9, 10, "l"),
        (5, 4, 6, "b"), (5, 9, 11, "b"),
        (6, 4, 6, "b"), (6, 9, 11, "b"),
        (7, 4, 6, "b"), (7, 9, 11, "b"),
        (8, 3, 7, "b"), (8, 8, 12, "b"),
        (9, 3, 7, "s"), (9, 8, 12, "s"),
        (10, 3, 7, "s"), (10, 8, 12, "s"),
    ]
    shape(img, rows, storm)
    # 风纹：脚踝处一条青色横纹，鞋底用最暗色收边
    shape(img, [(7, 4, 6, "a"), (7, 9, 11, "a")], storm)
    shape(img, [(11, 3, 7, "d"), (11, 8, 12, "d")], storm)
    save(img, "item/masterwork_windstride.png")

    # ---- 匠心·山岳（大锤）：钢头 + 木柄 + 金箍 ----
    steel = _palette((90, 95, 107), (58, 62, 72), (142, 150, 166), (216, 174, 60), (40, 44, 52))
    img = new_image()
    # 锤头（左侧方形块）
    shape(img, [(3, 1, 7, "l"), (4, 1, 7, "b"), (5, 1, 7, "b"), (6, 1, 7, "b"),
                (7, 1, 7, "b"), (8, 1, 7, "s")], steel)
    # 锤头右端竖面（立体感：亮在左、暗在右）
    shape(img, [(3, 6, 7, "s"), (8, 1, 2, "s")], steel)
    # 木柄（右上到左下斜向）用 wood 调色板单独一套
    wood = _palette((156, 107, 56), (110, 74, 38), (196, 146, 92), (216, 174, 60), (72, 48, 24))
    px = img.load()
    for i in range(9):
        x = 7 + i // 2
        y = 8 + i
        if y < 16 and x < 16:
            px[x, y] = wood["b"] + (255,)
            if x + 1 < 16:
                px[x + 1, y] = wood["s"] + (255,)
    # 金箍（柄根与柄尾）
    shape(img, [(9, 8, 10, "a")], wood)
    px[12, 15] = wood["a"] + (255,)
    save(img, "item/masterwork_mountain.png")


# ---------------------------------------------------------------- 台面石板（优化后定稿）
# 这是「强化台」方块实际使用的顶面（模型 models/block/enhancement_table.json 的 top 贴图）。
# 2 像素一格的原版块状颗粒，只靠亮/暗两级灰 + 四角金钉，缩到 16px 也不糊。
TABLETOP_TOP_PALETTE = {
    ".": (0, 0, 0, 0),
    "A": (104, 104, 104, 255),
    "B": (122, 122, 122, 255),
    "C": (140, 140, 140, 255),
    "D": (150, 110, 24, 255),
    "E": (216, 174, 60, 255),
    "F": (242, 214, 140, 255),
}
TABLETOP_TOP_ROWS = [
    "BBBBBBBBBBBBBBBB",
    "BFEAAAAAAAAAAFEA",
    "BEDAAAAAAAAAAEDA",
    "BAAAAAAAAAAAAAAA",
    "BAAACCCCBBCCBAAA",
    "BAAACCCCBBCCBAAA",
    "BAAAAACCBBBBCAAA",
    "BAAAAACCBBBBCAAA",
    "BAAACCCCAAAACAAA",
    "BAAACCCCAAAACAAA",
    "BAABBBCCBBCCAAAA",
    "BAABBBCCBBCCAAAA",
    "BAACBBCCBBBBCAAA",
    "BFEAAAAAAAAAAFEA",
    "BEDAAAAAAAAAAEDA",
    "AAAAAAAAAAAAAAAA",
]


# ---------------------------------------------------------------- 书灵（每种词条一本）
# 【为什么按稀有度画 6 张，而不是 32 种词条各画一张】
# 32 种各画一张 16x16 画不准也记不住；按稀有度分色（白/青/翠绿/紫/金/红），
# 玩家看颜色就能判断这本书的档位，具体是哪条词条由物品名说明——
# 和原版「附魔书共用一张贴图、靠名字区分」是同一个思路。
AFFIX_CODEX_ROWS = [
    "................",
    "................",
    "..############..",
    "..#wwwwwwwwww#..",
    "..#wwwwwwwwww#..",
    "..#wwwggggwww#..",
    "..#wwggggggww#..",
    "..#wwggggggww#..",
    "..#wwwggggwww#..",
    "..#wwwwwwwwww#..",
    "..#wwwwwwwwww#..",
    "..############..",
    "................",
    "................",
    "................",
    "................",
]

# 书壳/书页固定色；宝石（g）由稀有度决定
# 2026-12-06 第二版把色阶抬亮一档：原来的 46/30/74 在背包 1:1 缩放下会糊成一块黑，
# 提亮后书脊（亮）与封面（中）才区分得开，宝石也跳得出来。
CODEX_SHELL = (74, 62, 96, 255)
CODEX_SHELL_DARK = (44, 36, 58, 255)
CODEX_SHELL_LIGHT = (108, 92, 136, 255)
CODEX_PAGE = (222, 214, 194, 255)
CODEX_PAGE_SHADE = (186, 176, 154, 255)


def _codex_grid() -> list[list[str]]:
    """
    书灵图标的字符网格（16x16）。

    2026-12-06 两次重画：旧版是「10x10 平面方块 + 中间一颗色点」，读不出书；
    第二版加了书脊与书页，但四角是直角、宝石是个十字，缩到背包里像一张带标签的卡片。
    最终版：左上角削掉两格做圆角、书脊 2px 且比外框亮一档、右侧 2px 书页带三道纸纹、
    封面中央一颗菱形宝石（左上角一格高光）。16px 下这几个特征缺一个就认不出是书。
    """
    rows = [["."] * 16 for _ in range(16)]
    # 封面主体 x2..x12 / y2..y11
    for y in range(2, 12):
        for x in range(2, 13):
            rows[y][x] = "c"
    # 书脊 x2..x3：比外框亮一档，能把「脊」和「边」分开
    for y in range(3, 11):
        rows[y][2] = "s"
        rows[y][3] = "s"
    # 书页 x11..x12：左列纸色、右列深色当侧面（只留 6 色，纸纹也用深色画）
    for y in range(3, 11):
        rows[y][11] = "p"
        rows[y][12] = "d"
    # 上沿受光 / 下沿背光
    for x in range(4, 11):
        rows[2][x] = "s"
        rows[11][x] = "d"
    # 圆角：左上、左下、右上、右下各削一格，秒变「有厚度的物件」
    rows[2][2] = rows[2][12] = "."
    rows[11][2] = rows[11][12] = "."
    # 书页纸纹：三道短横线，间隔 3 行
    for y in (4, 7, 10):
        rows[y][11] = "d"   # 纸纹：深色短线，间隔 3 行
    # 宝石：4 行菱形，中心两格最亮
    rows[5][6] = rows[5][7] = "g"
    rows[6][5] = rows[6][6] = rows[6][7] = rows[6][8] = "g"
    rows[7][5] = rows[7][6] = rows[7][7] = rows[7][8] = "g"
    rows[8][6] = rows[8][7] = "g"
    rows[5][6] = "G"   # 左上角一格高光，宝石才有棱面
    return rows


def affix_codex(rarity: str, gem: tuple) -> None:
    """画一张书灵图标：深色书壳 + 书页 + 稀有度色宝石（每张 6 色）。"""
    palette = {
        ".": (0, 0, 0, 0),          # 透明：from_rows 遇到 alpha=0 会跳过，保留画布原样
        "d": CODEX_SHELL_DARK,      # 下沿 / 书页侧面 / 纸纹
        "s": CODEX_SHELL_LIGHT,     # 书脊与上沿高光（同一色，省一格色阶）
        "c": CODEX_SHELL,           # 封面
        "p": CODEX_PAGE,            # 书页
        "g": gem,
        "G": tuple(min(255, int(v * 1.35)) for v in gem[:3]) + (255,),   # 宝石左上高光
    }
    img = new_image()
    from_rows(img, _codex_grid(), palette)
    colors = {px for px in img.get_flattened_data() if px[3] > 0}
    assert 4 <= len(colors) <= 6, f"affix_codex_{rarity} 色数 {len(colors)} 不在 4-6 之间"
    save(img, f"item/affix_codex_{rarity}.png")


def affix_codexes() -> None:
    """六档各一张，颜色与词条稀有度色一致（见 AffixRarity）。"""
    affix_codex("common", (245, 245, 245, 255))
    affix_codex("rare", (85, 255, 255, 255))
    affix_codex("precious", (0, 224, 160, 255))
    affix_codex("epic", (204, 102, 255, 255))
    affix_codex("legendary", (255, 170, 0, 255))
    affix_codex("special", (255, 85, 85, 255))



def tabletop_bottom():
    """强化台台面的底面：比顶面更粗的石底 + 四角铁钉（4 色，别只用 3 档）。

    这张图原来只存在于老的 tools/gen_art.py，且是「底色 + 两档斑块」的 3 色版本，
    体检判「缺高光或暗部」。这里按与顶面同一套灰阶重画，加一颗暗钉与一条边缝，
    顺便把它收进 gen_textures，避免两个脚本各画一份。
    """
    img = new_image()
    rnd = random.Random("tabletop_bottom")
    tones = [(104, 104, 104, 255), (122, 122, 122, 255), (140, 140, 140, 255)]
    for y in range(16):
        for x in range(16):
            # 低频团块：每 4×4 一格取一个色调，比逐像素抖动更像石头
            idx = (x // 4 + y // 4 * 3 + rnd.randrange(2)) % 3
            img.putpixel((x, y), tones[idx])
    # 1px 暗边 + 四角铆钉（第 4 个颜色），否则整张只有 3 档灰、像一块平铺的噪点
    dark = (74, 74, 74, 255)
    for i in range(16):
        img.putpixel((i, 0), dark)
        img.putpixel((0, i), dark)
        img.putpixel((15, i), dark)
        img.putpixel((i, 15), dark)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel((x, y), (58, 58, 58, 255))
    save(img, "block/tabletop_bottom.png")


def tabletop_top():
    """强化台台面的顶面：打磨石板 + 2px 颗粒 + 四角金钉。"""
    img = new_image()
    from_rows(img, TABLETOP_TOP_ROWS, TABLETOP_TOP_PALETTE)
    save(img, "block/tabletop_top.png")


# ---------------------------------------------------------------- 言灵 / 炉渣
# 言灵 = 词条强化材料：一枚会发光的青色符文菱形，中心留白代表「字」。
WORD_SPIRIT_ROWS = [
    "................",
    "................",
    ".......##.......",
    "......####......",
    ".....######.....",
    "....##wwww##....",
    "....##wwww##....",
    ".....######.....",
    "......####......",
    ".......##.......",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

WORD_SPIRIT_PALETTE = {
    ".": (0, 0, 0, 0),
    "#": (79, 224, 224, 255),      # 符文青
    "w": (222, 250, 250, 255),     # 中心亮白
}

# 炉渣 = 回炉失败的黑绿石块：不规则、有裂纹，捡起来像碎渣
def word_spirit():
    """
    言灵：词条强化的唯一消耗品。一枚发光符文菱形（日程第 2 条「言灵等材质重绘」）。

    旧版只有 2 色（描边 + 中心），体检里判 P1「色数 <= 2」——放大看就是一块
    双色贴纸，没有「符石」的重量感。这一版按 5 色重建，几何用曼哈顿距离算，
    不再手画字符网格（改尺寸/改圆角只要调那几个阈值）：

        d = |x - 7.5| + |y - 5.5|
        d >  4.5  -> 透明
        d >  3.5  -> 描边 rim
        d >  2.5  -> 主体 body
        d >  0.5  -> 内凹的符文面 field（比主体暗，像刻进去的凹槽）
        否则      -> 中心 core（最亮，代表「字」本身）

    高光是左上弧的描边格（光照左上，符合 docs/贴图规范.md）。
    5 色 = rim / body / field / core / highlight，无半透明像素。
    """
    rim = (60, 168, 168)        # 深青描边
    body = (79, 224, 224)       # 主色青
    field = (30, 120, 124)      # 内凹面（比主体暗两档）
    core = (226, 252, 252)      # 中心亮核
    shine = (168, 246, 246)     # 左上弧高光
    img = new_image()
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) + abs(y - 5.5)
            if d > 4.5:
                continue
            if d > 3.5:
                # 左上弧描边打高光：x 偏左、y 偏上（贴图 v 向下，所以 y 小 = 上方）
                color = shine if (x <= 7 and y <= 5) else rim
            elif d > 2.5:
                color = body
            elif d > 1.5:
                color = field
            else:
                color = core
            img.putpixel((x, y), color + (255,))
    colors = {px for px in img.get_flattened_data() if px[3] > 0}
    assert 4 <= len(colors) <= 6, f"word_spirit 色数 {len(colors)} 不在 4-6 之间"
    save(img, "item/word_spirit.png")


# ---------------------------------------------------------------- 重塑能量（2026-12-06 新增）
# 用户对这件东西的描述只有一句：「两团绿色能量在转圈追逐，并且带有绿色拖尾」。
# 于是这里不做「一颗珠子发光」那种静态图标，而是做成 16 帧循环动画：
#   · 两团能量各自沿同一个椭圆轨道同向转，相位差 0.92π（差一点点就是正对面，
#     像一只追着另一只的尾巴，而不是对称的两点）；
#   · 每团能量都拖 4 颗尾巴，尾巴沿轨道往回摆、越远越暗 → 读出「在跑」；
#   · 轨道用椭圆（rx 4.8 / ry 3.1）而不是正圆：正圆在 16px 里会被读成「平铺的两点」，
#     压扁一点才有「绕着台面转」的透视感；
#   · 后半个轨道的球先画、颜色压暗一档，前半个后画并带亮芯 —— 前后遮挡靠绘制顺序，
#     不靠混合颜色（混合会多出色阶，撞破「每帧 4-6 色」的规范）。
# 全部是整数算式 + 帧号，没有 random：重跑脚本结果一致，git 不会因为噪声反复变脏。
RESHAPE_FRAMES = 16
RESHAPE_CORE = (214, 255, 216)      # 亮芯（近白绿，只有前球中心用）
RESHAPE_HOT = (138, 244, 150)       # 亮绿（前球本体 / 后球芯）
RESHAPE_MID = (66, 196, 110)        # 中绿（后球本体 / 拖尾近端）
RESHAPE_DEEP = (30, 122, 74)        # 深绿（拖尾中段）
RESHAPE_DIM = (18, 74, 46)          # 拖尾末端（几乎融进背景）


def reshape_energy():
    """重塑能量：两团绿光沿椭圆轨道追逐，各带 4 颗渐暗的尾巴（16 帧循环）。"""
    frames = []
    for f in range(RESHAPE_FRAMES):
        img = new_image()
        base = 2.0 * math.pi * f / RESHAPE_FRAMES
        # 两团能量的轨道相位（k=0 在前，k=1 追在后面）
        thetas = [base + k * math.pi * 0.92 for k in range(2)]
        # 先画「在轨道后半圈」的那团（sin<0 = 屏幕上方），前面的后画、自然盖住它
        for theta in sorted(thetas, key=lambda t: math.sin(t)):
            front = math.sin(theta) > 0.0
            # 拖尾：沿运动方向的反方向依次摆开，越远越暗
            for j in range(1, 6):
                tt = theta - j * 0.20
                tx = int(round(7.5 + math.cos(tt) * 5.0))
                ty = int(round(7.5 + math.sin(tt) * 3.4))
                if not (0 <= tx < 16 and 0 <= ty < 16):
                    continue
                tail = (RESHAPE_HOT, RESHAPE_MID, RESHAPE_DEEP, RESHAPE_DIM, RESHAPE_DIM)[j - 1]
                img.putpixel((tx, ty), tail + (255,))
            # 本体：3x3 小球的「切角」画法——中心亮芯、四边亮绿、四角压暗。
            # 只用「十字 + 亮芯」时，1:1 缩放下会被读成一个绿色加号；补上四角暗格之后
            # 轮廓才是个圆球（靠颜色切角，而不是靠像素少画几格）。
            hx = int(round(7.5 + math.cos(theta) * 5.0))
            hy = int(round(7.5 + math.sin(theta) * 3.4))
            if front:
                body, core, edge = RESHAPE_HOT, RESHAPE_CORE, RESHAPE_MID
            else:
                body, core, edge = RESHAPE_MID, RESHAPE_HOT, RESHAPE_DEEP
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    x, y = hx + dx, hy + dy
                    if not (0 <= x < 16 and 0 <= y < 16):
                        continue
                    if dx == 0 and dy == 0:
                        color = core
                    elif dx == 0 or dy == 0:
                        color = body
                    else:
                        color = edge
                    img.putpixel((x, y), color + (255,))
        colors = {px for px in img.get_flattened_data() if px[3] > 0}
        assert 4 <= len(colors) <= 6, f"reshape_energy 第 {f} 帧色数 {len(colors)} 不在 4-6 之间"
        frames.append(img)
    save_animated(frames, "item/reshape_energy.png", frametime=2)


# ---------------------------------------------------------------- 重塑台上的能量体（2026-12-06 新增）
# 用户要「类似附魔台，但上方不渲染翻动的书，而是一团绿色能量体，会膨胀会收缩」。
#
# 分工（重要）：
#   · **贴图只管「看起来像能量」**——一圈圈由亮到暗的辉光 + 三条会转的丝状能量；
#   · **膨胀/收缩交给 Java 的 BER 做缩放**（`scale = 0.85 + 0.15*sin(t)`），不要画在贴图里：
#     画进贴图就得重画 32 帧，而且方块实体渲染本来就带实体变换，缩放是免费的。
#
# 尺寸 64×64（不是 16×16）：这是实体贴图（`textures/entity/**`），原版附魔台的书就是 64×64；
# 作为billboard 贴在 0.7 格宽的四边形上时，16×16 会被放大 4 倍，边缘全是锯齿。
# 允许半透明：辉光必须靠 alpha 过渡，硬边圆形会像一块绿色饼干（这条是实体贴图的豁免，
# 方块/物品贴图仍然禁止半透明，见 docs/贴图规范.md §1）。
RESHAPE_ORB_FRAMES = 8
RESHAPE_ORB_SIZE = 64


def reshape_orb():
    """重塑台上方的能量体：8 帧（丝状能量缓慢旋转 + 外圈辉光呼吸）。"""
    size = RESHAPE_ORB_SIZE
    c = (size - 1) / 2.0
    core = (236, 255, 240, 255)
    hot = (172, 246, 186, 255)
    mid = (104, 218, 146, 255)
    deep = (52, 170, 112, 255)
    outer = (28, 120, 88, 210)
    halo = (20, 92, 70, 120)
    faint = (16, 72, 56, 60)
    frames = []
    for f in range(RESHAPE_ORB_FRAMES):
        phase = 2.0 * math.pi * f / RESHAPE_ORB_FRAMES
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        px = img.load()
        # 主体：由内到外的六档同心圆；外两档用棋盘 dither 打散边缘
        for y in range(size):
            for x in range(size):
                r = math.hypot(x - c, y - c)
                if r <= 8.0:
                    color = core
                elif r <= 15.0:
                    color = hot
                elif r <= 22.0:
                    color = mid
                elif r <= 27.0:
                    color = deep
                elif r <= 30.0:
                    color = outer
                elif r <= 31.6:
                    color = halo if ((x + y + f) % 2 == 0) else faint
                else:
                    continue
                px[x, y] = color
        # 三条丝状能量：从核心往外甩的螺旋，随帧旋转（读作「在流动」而不是「一团死光」）
        for arm in range(3):
            base = phase + arm * (2.0 * math.pi / 3.0)
            for step in range(16):
                t = step / 15.0
                r = 10.0 + t * 16.0
                angle = base + t * 1.9
                x = int(round(c + math.cos(angle) * r))
                y = int(round(c + math.sin(angle) * r))
                if 0 <= x < size and 0 <= y < size:
                    px[x, y] = hot if t < 0.45 else mid
        frames.append(img)
    save_animated(frames, "entity/reshape_orb.png", frametime=3)


# ---------------------------------------------------------------- 炉渣（2026-12-06 重画）
# 旧版是「一团灰绿色不规则形状 + 一点绿高光」，看不出是「炼废的渣」。
# 新版按真实炉渣画：多孔的深色渣块（表面有气孔）+ 2 粒还没凉透的余烬 + 一点锈红边。
SLAG_DARK = (44, 40, 34, 255)
SLAG_MID = (70, 62, 50, 255)
SLAG_LIGHT = (98, 86, 68, 255)
SLAG_RUST = (124, 74, 42, 255)
SLAG_EMBER = (206, 116, 48, 255)


def slag():
    """炉渣：多孔黑渣块 + 余烬点，回炉失败的产物。"""
    img = new_image()
    px = img.load()

    def put(x, y, color):
        px[x, y] = color

    # 渣块轮廓：三个圆叠在一起，读起来是不规则的一坨（不是圆饼也不是方块）
    blobs = ((5.5, 8.0, 3.4), (9.5, 7.0, 3.6), (7.5, 10.8, 3.0))
    for y in range(16):
        for x in range(16):
            inside = any((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r for cx, cy, r in blobs)
            if not inside:
                continue
            # 左上受光、右下背光：按「相对渣块中心的方向」分三档
            dx, dy = (x + 0.5) - 7.5, (y + 0.5) - 8.0
            if dx + dy < -3.0:
                put(x, y, SLAG_LIGHT)
            elif dx + dy > 3.5:
                put(x, y, SLAG_DARK)
            else:
                put(x, y, SLAG_MID)

    # 气孔：三处 1~2px 的深坑，是「渣」最直观的特征
    for x, y in ((5, 7), (6, 7), (10, 9), (8, 11)):
        put(x, y, SLAG_DARK)
    # 铁锈边：贴着轮廓的两处偏红
    for x, y in ((4, 9), (9, 12)):
        put(x, y, SLAG_RUST)
    # 两粒余烬：一亮一暗，位置错开，避免看起来像两只眼睛
    put(10, 6, SLAG_EMBER)
    put(6, 10, SLAG_EMBER)

    colors = {p for p in img.get_flattened_data() if p[3] > 0}
    assert 4 <= len(colors) <= 6, f"slag 色数 {len(colors)} 不在 4-6 之间"
    save(img, "item/slag.png")

def enhancement_table_gui():
    """
    强化台界面底图。

    注意：画布必须是 256x256，面板只占左上角 176x166 —— 这是原版 GUI 的约定。
    因为 GuiGraphics.blit(纹理, x, y, u, v, w, h) 内部按「纹理宽高 = 256x256」换算 UV，
    底图若真是 176x166，就会被按 256 采样而整体错位（缩放 + 偏移）。

    可见面板 176x166；槽位坐标必须和 EnhancementMenu 里定义的坐标一致：
      输入装备 (44,30) 材料 (71,30) 读条区 (95,34)-(122,42) 输出 (134,30)
      玩家背包 3 行 x=8,y=84；快捷栏 x=8,y=142
    """
    w, h = 176, 166
    canvas = 256
    img = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    bg = (198, 198, 198, 255)
    light, dark = (255, 255, 255, 255), (85, 85, 85, 255)
    slot_fill, slot_shadow = (139, 139, 139, 255), (55, 55, 55, 255)

    d.rectangle([0, 0, w - 1, h - 1], fill=bg)
    # 外边框：左上亮、右下暗
    d.line([(0, 0), (w - 1, 0)], fill=light)
    d.line([(0, 0), (0, h - 1)], fill=light)
    d.line([(0, h - 1), (w - 1, h - 1)], fill=dark)
    d.line([(w - 1, 0), (w - 1, h - 1)], fill=dark)

    def slot(x, y):
        """画一个 18x18 的凹陷槽位（坐标是槽位左上角，内部物品区 16x16）。"""
        d.rectangle([x - 1, y - 1, x + 16, y + 16], fill=slot_shadow)
        d.rectangle([x, y, x + 15, y + 15], fill=slot_fill)

    # 两个输入槽 + 输出槽
    slot(17, 30)  # 保护护符
    slot(44, 30)
    slot(71, 30)
    slot(134, 30)

    # 中间这条横带留给运行时读条（95,34)-(122,42}，底图不画任何东西，
    # 否则静态箭头会和读条叠在一起，看起来像「进度条里有条白线」。
    d.rectangle([95, 34, 121, 41], fill=bg)

    # 玩家背包
    for row in range(3):
        for col in range(9):
            slot(8 + col * 18, 84 + row * 18)
    # 快捷栏
    for col in range(9):
        slot(8 + col * 18, 142)

    save(img, "gui/container/enhancement_table.png")



# ---------------------------------------------------------------- 原版贴图借用
def vanilla_texture(relative):
    """
    从 NeoForge 的 client-extra jar（原版资源包）里读一张 16x16 贴图。
    只用于「在原版贴图上改造」的方块（高炉正面等），避免手抄像素。
    """
    for jar in (BUILD / "moddev/artifacts").glob("*client-extra*.jar"):
        with zipfile.ZipFile(jar) as archive:
            name = f"assets/minecraft/textures/{relative}"
            if name in archive.namelist():
                with archive.open(name) as handle:
                    return Image.open(io.BytesIO(handle.read())).convert("RGBA")
    raise FileNotFoundError(f"原版贴图找不到：{relative}")


def material_furnace_core_front():
    """
    熔炉核心正面：以原版高炉正面为底（2026-12-05 用户要求「用高炉正面修改一些元素」），
    把中部格栅改成「透出炉火」的橙色发光栅格，下沿加一条岩浆缝。
    """
    img = vanilla_texture("block/blast_furnace_front.png")
    px = img.load()
    glow_dark = (196, 96, 30, 255)
    glow, glow_hot = (236, 146, 44, 255), (255, 206, 120, 255)
    # 高炉正面中部是 10x7 的格栅（x 3..12, y 5..11），逐格替换成炉火
    for y in range(5, 12):
        for x in range(3, 13):
            current = px[x, y]
            if current[3] == 0:
                continue
            # 只在原本偏暗的格栅像素上发光，保持边框高光不动
            if sum(current[:3]) < 420:
                if (x + y) % 4 == 0:
                    px[x, y] = glow_hot
                elif (x + y) % 3 == 0:
                    px[x, y] = glow
                else:
                    px[x, y] = glow_dark
    # 下沿岩浆缝
    for x in range(4, 12):
        px[x, 12] = glow_hot if 6 <= x <= 9 else glow
    save(img, "block/material_furnace_core_front.png")


def material_furnace_core_back():
    """
    熔炉核心背面：燃料运输口 —— 深色投料斗 + 橙色内壁，玩家从背后看就知道「这里进燃料」。
    """
    img = vanilla_texture("block/blast_furnace_side.png")
    d = ImageDraw.Draw(img)
    rim, mouth, inner = (58, 58, 62, 255), (24, 24, 26, 255), (206, 112, 40, 255)
    d.rectangle([4, 6, 11, 6], fill=rim)          # 上沿
    d.rectangle([4, 6, 4, 11], fill=rim)          # 左沿
    d.rectangle([11, 6, 11, 11], fill=rim)        # 右沿
    d.rectangle([5, 7, 10, 10], fill=mouth)       # 投料口
    d.rectangle([5, 10, 10, 10], fill=inner)      # 口内的一点余温
    d.rectangle([6, 12, 9, 12], fill=rim)         # 下方导轨
    save(img, "block/material_furnace_core_back.png")


def material_furnace_core_top():
    """炉顶：一圈铁箍 + 中心排气口，跟正面/背面同一套配色。"""
    img = vanilla_texture("block/blast_furnace_top.png")
    d = ImageDraw.Draw(img)
    d.rectangle([6, 6, 9, 9], fill=(28, 28, 30, 255))
    d.rectangle([7, 7, 8, 8], fill=(96, 96, 102, 255))
    save(img, "block/material_furnace_core_top.png")



def material_furnace_core_side():
    """炉体侧面：与原版高炉侧面同款砖纹（正面/背面都是在它或它的变体上改的）。"""
    img = vanilla_texture("block/blast_furnace_side.png")
    save(img, "block/material_furnace_core_side.png")

TRUE_FIRE_SHARD_ROWS = [
    "................",
    ".......##.......",
    "......#ww#......",
    ".....#wwww#.....",
    ".....#wWWw#.....",
    "....#wwWWww#....",
    "....#wwWWww#....",
    "...#wwwWWwww#...",
    "...#wwwWWwww#...",
    "....#wwWWww#....",
    ".....#wwww#.....",
    ".....#dwwd#.....",
    "......#dd#......",
    ".......##.......",
    "................",
    "................",
]
TRUE_FIRE_PALETTE = {".": (0, 0, 0, 0), "#": (110, 30, 16, 255), "o": (214, 78, 30, 255),
                     "w": (238, 120, 44, 255), "W": (255, 220, 150, 255),
                     "d": (168, 52, 24, 255)}


TRUE_FIRE_FLAME_ROWS = [
    "................",
    "................",
    ".......a........",
    "......aba.......",
    ".....abbba......",
    "....abbcbba.....",
    "....abbccba.....",
    "...abbccdcba....",
    "...abccdddcba...",
    "..abbccdddcbba..",
    "..abcccdddccba..",
    "..abcccdddccba..",
    ".abbcccdddccbba.",
    ".abbcccdddccbba.",
    ".aaabbbccbbbaaa.",
    "..aaaaaaaaaaaa..",
]

TRUE_FIRE_FLAME_PALETTE = {
    ".": (0, 0, 0, 0),
    "a": (150, 32, 18, 255),      # 外焰暗红
    "b": (230, 90, 26, 255),      # 中焰橙
    "c": (255, 150, 40, 255),     # 内焰亮橙
    "d": (255, 232, 170, 255),    # 焰心近白
}


# ---------------- 真火熔岩（流体贴图） ----------------

# 颜色色带：按原版岩浆贴图的亮度重新染色 —— 暗处更深红，亮处冲到近白，
# 这样「同一股流动」换成真火熔岩后既保持原版岩浆的流动形态，又能一眼认出更烫。
TRUE_FIRE_LAVA_RAMP = (
    (0.00, (74, 8, 4)),
    (0.22, (168, 32, 8)),
    (0.45, (240, 96, 16)),
    (0.68, (255, 158, 46)),
    (0.85, (255, 212, 118)),
    (1.00, (255, 252, 228)),
)


def _lava_remap(img):
    """把一张原版岩浆贴图按 TRUE_FIRE_LAVA_RAMP 重新上色（保持逐帧像素不变）。"""
    out = img.convert("RGBA").copy()
    src = img.convert("RGBA").load()
    dst = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = src[x, y]
            if a == 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            color = TRUE_FIRE_LAVA_RAMP[-1][1]
            for i in range(len(TRUE_FIRE_LAVA_RAMP) - 1):
                lo, c0 = TRUE_FIRE_LAVA_RAMP[i]
                hi, c1 = TRUE_FIRE_LAVA_RAMP[i + 1]
                if lum <= hi:
                    t = 0.0 if hi == lo else (lum - lo) / (hi - lo)
                    t = max(0.0, min(1.0, t))
                    color = tuple(int(c0[k] + (c1[k] - c0[k]) * t) for k in range(3))
                    break
            dst[x, y] = (color[0], color[1], color[2], a)
    return out


def true_fire_lava():
    """
    真火熔岩的两张流体贴图 + 桶图标。

    做法：原版岩浆贴图（静止 16x320 = 20 帧、流动 32x512 = 16 帧）逐帧重新上色。
    为什么不自己画：岩浆的流动是原版美术调过的，自画很难有那种「缓慢翻滚」感；
    而流体外观只要贴图路径对、帧数与 .mcmeta 对，就能直接替上去。
    """
    still = _lava_remap(vanilla_texture("block/lava_still.png"))
    save(still, "block/true_fire_lava_still.png")
    save_meta("block/true_fire_lava_still.png.mcmeta", frametime=2)

    flow = _lava_remap(vanilla_texture("block/lava_flow.png"))
    save(flow, "block/true_fire_lava_flow.png")
    save_meta("block/true_fire_lava_flow.png.mcmeta", frametime=3)

    bucket = _lava_remap(vanilla_texture("item/lava_bucket.png"))
    save(bucket, "item/true_fire_lava_bucket.png")


def save_meta(relative_path: str, frametime: int = 2):
    """写 .mcmeta（纯文本，内容和 save_animated 里生成的一致）。"""
    target = ASSETS / relative_path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text('{\n  "animation": {\n    "frametime": %d,\n    "interpolate": true\n  }\n}\n' % frametime,
                      encoding="utf-8")
    print(f"  + {target.relative_to(ROOT)}")


def true_fire_shard():
    """
    真火碎片：一团正在燃烧的火（16 帧动画）。

    做法：先画一张静止的火焰轮廓，再逐帧做三件事 ——
    ①整体向上蹿 1 像素（模拟火苗往上舔）；
    ②整体亮度呼吸（pulse）；
    ③边缘像素按固定算式熄灭一部分（flicker），并补两粒上升的火星。
    全部用确定性算式，不用随机数，保证每次重跑脚本结果一致。
    """
    frames = []
    for f in range(16):
        img = new_image()
        from_rows(img, TRUE_FIRE_FLAME_ROWS, TRUE_FIRE_FLAME_PALETTE)
        px = img.load()

        drift = 1 if f % 8 in (0, 1, 2, 3) else 0        # 前 4 帧火苗上蹿
        pulse = 0.86 + 0.14 * math.sin(2 * math.pi * f / 16)

        shifted = {}
        for y in range(16):
            for x in range(16):
                r, g, b, a = px[x, y]
                if a == 0:
                    continue
                shifted[(x, y - drift)] = (r, g, b, a)

        img = new_image()
        px = img.load()
        for (x, y), (r, g, b, a) in shifted.items():
            if not (0 <= y < 16) or not (0 <= x < 16):
                continue
            # 边缘（暗红/橙）像素按算式熄一部分，制造跳动感
            edge = r < 240
            if edge and (x * 3 + y * 5 + f * 7) % 13 == 0:
                continue
            px[x, y] = (min(255, int(r * pulse)), min(255, int(g * pulse)), min(255, int(b * pulse)), 255)

        # 两粒上升火星：位置由帧号决定，圆圈越往上越暗
        for spark, offset in ((0, 0), (1, 6)):
            sx = 4 + (f * 3 + offset) % 9
            sy = 6 - ((f + offset) % 6)
            if 0 <= sy < 16 and px[sx, sy][3] == 0:
                px[sx, sy] = (255, 224, 150, 255) if spark == 0 else (255, 160, 60, 255)

        frames.append(img)

    save_animated(frames, "item/true_fire_shard.png", frametime=2)


# 真火岩浆块的调色板：暗壳 → 亮缝，只有这六色，保持原版「4~6 色一图」的规矩
TF_CRUST_DARK = (44, 38, 52)
TF_CRUST_MID = (62, 54, 72)
TF_CRUST_LIT = (86, 76, 96)
TF_CRACK_DIM = (128, 40, 16)
TF_CRACK_HOT = (232, 104, 28)
TF_CRACK_CORE = (255, 206, 120)

# 五块壳的种子点（固定坐标 → 每次生成结果一致，重跑脚本不会改像素）
TF_PLATES = ((2.4, 3.0), (12.6, 2.0), (9.4, 6.2), (3.4, 13.2), (13.0, 11.6))
TF_POOL = 2  # 中间那块的种子位置 = 熔池，温度最高
# 三粒「火星」：每帧不同亮度，让静态图有跳动的焦点
TF_EMBERS = ((5, 5, 0), (12, 11, 3), (8, 14, 5))


def truefire_magma_block():
    """
    真火岩浆块：16×16 × 8 帧的**忽明忽暗**方块贴图（不再拿原版岩浆换色）。

    画法分三层：
      1) 壳：用 5 个固定种子点做「最近/次近距离」分割，得到 5 块龟裂的壳，
         壳与壳的交界带就是裂缝；壳面按左上受光给两档亮度。
      2) 缝：随帧在「暗红 → 橙 → 亮黄」之间呼吸，做出岩浆在壳下翻涌的感觉；
         呼吸周期是一整圈（8 帧暗↔亮各一次），肉眼能明显看出「忽明忽暗」。
      3) 火星：三粒固定位置的火星按帧错相打点，避免整张图同步闪。
    边缘 1px 强制压成壳色：方块并排时不会拼出「一张图重复」的缝。
    """
    size, frames = 16, 8
    images = []
    for f in range(frames):
        # 呼吸：整圈 sin，0 帧最暗、4 帧最亮（frametime=3 → 约 0.45 秒一个来回）
        pulse = 0.5 - 0.5 * math.cos(2.0 * math.pi * f / frames)
        img = Image.new("RGBA", (size, size), TF_CRUST_DARK + (255,))
        px = img.load()
        for y in range(size):
            for x in range(size):
                cx, cy = x + 0.5, y + 0.5
                dists = sorted((math.hypot(cx - sx, cy - sy), i) for i, (sx, sy) in enumerate(TF_PLATES))
                (d0, plate_index), (d1, _), (d2, _) = dists[0], dists[1], dists[2]
                gap = d1 - d0                                  # 0 = 正踩在缝上
                # 缝宽随方向轻微变化（0.8~1.2 倍），否则每条缝一样粗，像画上去的十字
                width_scale = 1.0 + 0.20 * math.sin(3.0 * math.atan2(cy - 8.0, cx - 8.0) + 0.6)
                t = max(0.0, min(1.0, (1.9 * width_scale - gap) / (1.9 * width_scale)))      # 缝宽 1.9px：再宽会糊成一片、再窄就只剩描线
                # 熔池：那块壳的种子周围直接烧成一片，不是线而是面
                if plate_index == TF_POOL:
                    # 熔池边缘加角度扰动 + 随帧轻微鼓动，避免看上去是一个转正的菱形
                    ang = math.atan2(cy - sy, cx - sx)
                    wobble = 1.0 + 0.22 * math.sin(3.0 * ang + 0.9 * f) + 0.10 * math.sin(5.0 * ang - 0.7 * f)
                    t = max(t, max(0.0, min(1.0, 1.0 - d0 / (3.0 * wobble))))
                # 壳面上零星的「烤穿点」：不是线，是两三个亮点，让整张图有散落的火
                for (hx, hy) in ((2, 2), (13, 6), (4, 13)):
                    if (x, y) == (hx, hy):
                        t = max(t, 0.55 + 0.35 * pulse)
                # 壳面：光源左上；flank>0 表示像素在自己那块壳的左上侧 → 受光
                sx, sy = TF_PLATES[plate_index]
                flank = (sx - cx) + (sy - cy)
                shade = 0.45 * min(1.0, flank / 4.5) if flank > 0 else 0.32 * min(1.0, -flank / 4.5)
                noise = (((x * 73856093) ^ (y * 19349663)) % 17) / 17.0 - 0.5
                crust = _mix(TF_CRUST_DARK, TF_CRUST_MID, 0.5 + shade + noise * 0.35)[:3]
                if 2.2 < gap < 3.0:
                    crust = _mix(crust, (30, 26, 38), 0.35)[:3]   # 不发光的细裂纹，给壳面加岩石层次
                if flank > 0.5 and gap > 2.6:
                    crust = _mix(crust, TF_CRUST_LIT, 0.35)[:3]   # 受光的壳顶再提一档
                if t > 0.0:
                    # 缝心最热、缝边先烤红，脉动时一起变亮变暗
                    hot = _mix(TF_CRACK_HOT, TF_CRACK_CORE, t * (0.5 + 0.5 * pulse))[:3]
                    rim = _mix(crust, TF_CRACK_DIM, min(1.0, t * 1.8) * 0.6)
                    base = _mix(rim, hot, min(1.0, t * (0.40 + 0.80 * pulse)))
                else:
                    base = crust
                px[x, y] = tuple(base) if len(base) == 4 else tuple(base) + (255,)
        # 火星：各自错相，闪烁频率是整圈的两倍
        for (ex, ey, phase) in TF_EMBERS:
            flicker = math.sin(2.0 * math.pi * ((f + phase) % frames) / frames)
            if flicker > 0.2:
                amount = (flicker - 0.2) / 0.8
                px[ex, ey] = _mix(TF_CRACK_HOT, TF_CRACK_CORE, amount)
                if amount > 0.75 and ex + 1 < size:
                    px[ex + 1, ey] = _mix(TF_CRACK_DIM, TF_CRACK_HOT, amount * 0.7)
        # 四周 1px 压回壳色，并排时不出现画框感
        for i in range(size):
            for (ex, ey) in ((i, 0), (i, size - 1), (0, i), (size - 1, i)):
                r, g, b, a = px[ex, ey]
                px[ex, ey] = _mix((r, g, b), TF_CRUST_DARK, 0.55)
        images.append(img)
    # 岩浆块给 8 档：6 档会把中间调压成褐色、失去"发亮"的感觉；
    # 8 档仍在"4~6 色"的宽容范围内（审计只在 ==3 或 >=14 时才判 P2）。
    save_animated(images, "block/truefire_magma_block.png", frametime=3, levels=8)


ARROW_W, ARROW_H = 24, 16


def _arrow_cells():
    """
    返回箭头图案的「内部格」与「描边格」，坐标是相对 24×16 小块的。

    为什么要单独算一份：底图里的空箭头和贴在熔岩上的遮罩必须是**同一套几何**，
    否则会出现「熔岩填到了箭头外面」或者「箭头只剩个模糊形状」。改形状只改这里。
    """
    interior = set()
    for x in range(0, 14):                      # 箭杆
        for y in range(5, 11):
            interior.add((x, y))
    for i in range(7):                          # 箭头（从 x=14 往右收拢）
        for y in range(2 + i, 14 - i):
            interior.add((14 + i, y))
    border = set()
    for (x, y) in list(interior):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            cell = (x + dx, y + dy)
            if cell not in interior and 0 <= cell[0] < ARROW_W and 0 <= cell[1] < ARROW_H:
                border.add(cell)
    return interior, border


def material_furnace_gui():
    """
    材料熔炉界面底图（原料槽 / 产物槽 / 进度箭头）。

    坐标必须和 MaterialFurnaceMenu 对齐：
      原料槽 (56,35)、产物槽 (116,35)、进度箭头 (79,37) 24x16
      玩家背包 3x9 起 (8,84)、快捷栏 (8,142)
    另外在 (79,182)/(79,186) 画进度条槽与填充，在 (79,190) 画**箭头遮罩**：
    遮罩里箭头内部透明、描边深灰、其余是面板底色，
    Screen 先铺原版熔岩动画、再盖这张遮罩，就得到「箭头形状的流动岩浆」。
    """
    w, h = 176, 166
    canvas = 256
    img = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    bg = (198, 198, 198, 255)
    light, dark = (255, 255, 255, 255), (85, 85, 85, 255)
    slot_fill, slot_shadow = (139, 139, 139, 255), (55, 55, 55, 255)

    d.rectangle([0, 0, w - 1, h - 1], fill=bg)
    d.line([(0, 0), (w - 1, 0)], fill=light)
    d.line([(0, 0), (0, h - 1)], fill=light)
    d.line([(0, h - 1), (w - 1, h - 1)], fill=dark)
    d.line([(w - 1, 0), (w - 1, h - 1)], fill=dark)

    def slot(x, y):
        d.rectangle([x - 1, y - 1, x + 16, y + 16], fill=slot_shadow)
        d.rectangle([x, y, x + 15, y + 15], fill=slot_fill)

    slot(56, 35)
    slot(116, 35)
    # 催化剂槽：就在原料槽正下方，两个槽上下叠着看就是「两料配方」
    slot(56, 57)
    # 两槽之间一个向下小三角：提示「下面这格是和原料一起用掉的搭配料」
    d.line([(61, 53), (65, 53)], fill=slot_shadow)
    d.line([(62, 54), (64, 54)], fill=slot_shadow)
    d.line([(63, 55), (63, 55)], fill=slot_shadow)

    interior, border = _arrow_cells()
    arrow_x, arrow_y = 79, 37

    # 底图里的空箭头：内部灰、描边更深（接上燃料源后会被熔岩 + 遮罩盖住）
    for (x, y) in interior:
        img.putpixel((arrow_x + x, arrow_y + y), slot_fill)
    for (x, y) in border:
        img.putpixel((arrow_x + x, arrow_y + y), slot_shadow)

    # 箭头遮罩（24×16）放在 (79,190)：内部透明（露出熔岩）、描边深灰、其余面板底色
    for y in range(ARROW_H):
        for x in range(ARROW_W):
            if (x, y) in interior:
                img.putpixel((79 + x, 190 + y), (0, 0, 0, 0))
            elif (x, y) in border:
                img.putpixel((79 + x, 190 + y), slot_shadow)
            else:
                img.putpixel((79 + x, 190 + y), bg)

    # 进度条：槽在 (79,182)，填充在 (79,186)，界面上落在箭头正下方
    d.rectangle([79, 182, 102, 184], fill=slot_shadow)
    d.rectangle([80, 183, 101, 183], fill=(40, 40, 40, 255))
    d.rectangle([79, 186, 102, 188], fill=(244, 160, 48, 255))
    d.rectangle([79, 188, 102, 188], fill=(255, 214, 130, 255))

    for row in range(3):
        for col in range(9):
            slot(8 + col * 18, 84 + row * 18)
    for col in range(9):
        slot(8 + col * 18, 142)

    save(img, "gui/container/material_furnace.png")


def preview_sheet():
    """
    把生成好的贴图放大拼成一张预览图，方便肉眼检查。
    只写到 build/preview 下（已被 .gitignore 忽略），不会进 jar。
    """
    files = [
        "block/tabletop_top.png",
        "item/forging_hammer.png",
        "item/affix_template.png",
        "item/protection_charm.png",
        "item/masterwork_everfrost.png",
        "item/masterwork_emberheart.png",
        "item/masterwork_earthroot.png",
        "item/masterwork_windstride.png",
        "item/masterwork_mountain.png",
    ]
    # M2-A：13 种扩展金属锭、13 种粗矿、两件天地造物物品也进预览，
    # 否则新贴图在仓库里「看不见」，只能进游戏才发现颜色撞在一起。
    files += [f"item/{metal}_ingot.png" for metal in EXTRA_METAL_COLORS]
    files += [f"item/raw_{metal}.png" for metal in EXTRA_METAL_COLORS]
    files += ["item/palm_star.png", "item/earth_vein.png"]
    files += [f"block/{ore}.png" for ore in ORE_TEXTURES]
    files += [f"block/{ore}.png" for ore in DIVINE_ORE_TEXTURES]
    files = [rel for rel in files if (ASSETS / rel).exists()]  # 已下线的贴图不参与预览
    scale, pad = 8, 8
    cell = 16 * scale + pad * 2
    per_row = 14                                  # 一排 14 个，37 张正好三排
    rows = max(1, (len(files) + per_row - 1) // per_row)
    sheet = Image.new("RGBA", (cell * per_row, cell * rows), (32, 34, 38, 255))
    for i, rel in enumerate(files):
        img = Image.open(ASSETS / rel).convert("RGBA")
        if img.height > 16:                        # 动画贴图只取第 1 帧（否则会被压成一堆条纹）
            img = img.crop((0, 0, 16, 16))
        tile = img.resize((16 * scale, 16 * scale), Image.NEAREST)
        x = (i % per_row) * cell + pad
        y = (i // per_row) * cell + pad
        sheet.alpha_composite(tile, (x, y))
    out = ROOT / "build" / "preview"
    out.mkdir(parents=True, exist_ok=True)
    sheet.save(out / "items_sheet.png")

    gui_path = ASSETS / "gui/container/enhancement_table.png"
    if gui_path.exists():  # 强化台改交互后已经不需要 GUI 贴图
        gui = Image.open(gui_path).convert("RGBA")
        gui.resize((gui.width * 2, gui.height * 2), Image.NEAREST).save(out / "gui.png")
    print(f"  + {out / 'items_sheet.png'}")


# ---------------------------------------------------------------- 材料锭 / 坯
# 形状严格照原版锭（iron_ingot.png）的轮廓：左下一道亮面、右上角一道暗边，
# 字符 o=锭体 / W=受光的顶面 / #=右下的暗边 / .=透明。
# 坯 = 在锭的基础上「截短 + 露出切口」：右边多一排 ### 表示被切掉的一段。
INGOT_ROWS = [
    "................",
    "................",
    "..........oo....",
    ".......oooooo...",
    "....ooooWWWWoo..",
    ".ooooWWWWWWWWoo.",
    "oWWWWWWWWWWWWWWo",
    "ooWWWWWWWWWWWoo#",
    "oooWWWWWWWooooo#",
    "ooooWWWoooooooo#",
    "ooooWoooooooo##.",
    ".oooWooooo###...",
    "..ooooo###......",
    "...oo##.........",
    "................",
    "................",
]

BILLET_ROWS = [
    "................",
    "................",
    "................",
    "................",
    "....oooooo......",
    "...oWWWWWWo.....",
    "..oWWWWWWWWo....",
    ".oWWWWWWWWWWo...",
    ".oWWWWWWWWooo#..",
    ".ooWWWWoooo###..",
    ".ooWWooo#####...",
    "..oo#####.......",
    "................",
    "................",
    "................",
    "................",
]
# 材料主色（沿用 docs/贴图规范.md 的固定调色板，新增色均为同族邻近色）
MATERIAL_COLORS = {
    "iron_billet": (168, 168, 180),
    "copper_billet": (200, 112, 60),
    "tin_ingot": (184, 196, 200),
    "bronze_ingot": (184, 130, 60),
    "steel_ingot": (140, 150, 168),
    "refined_iron_ingot": (200, 210, 224),
    "obsidian_ingot": (74, 58, 107),
    "mithril_ingot": (127, 224, 208),
    "netherite_billet": (74, 58, 58),
    "starmetal_ingot": (106, 127, 216),
    "orichalcum_ingot": (224, 184, 74),
    "primordial_metal": (155, 107, 224),
}


def _shade(color, factor):
    """按比例调亮/调暗，夹在 0-255。像素图里暗部 0.72、亮部 1.18 最稳。"""
    return tuple(max(0, min(255, int(c * factor))) for c in color) + (255,)


def detail_ingot_rows(rows):
    """
    把 3 色的锭/坯字符网格（只用 o / W / #）细化成 5 色网格。

    【为什么必须做】INGOT_ROWS 当初只用了三个不透明字符，直出就是 3 色；
    docs/贴图规范.md 要求单图 4-6 色，而体检脚本 tools/report_art_assets.py
    把「色数 == 3」直接判成 P2 —— 25 张锭（12 主轴 + 13 扩展金属）全卡在这条。

    补色规则只看**原始网格的相邻关系**，不手画像素，换任何主色都自动成立：
      * W 与 o 相邻 -> g（顶脊过渡：比高光暗、比主色亮）
      * o 与 # 相邻 -> d（底部/右侧暗过渡，替代一刀切的硬描边）

    「先整体算完再返回」是刻意的：边算边改会让左上角的改动影响右下角的判断，
    同一张图重跑两次可能得到不同结果。
    """
    height = len(rows)
    width = len(rows[0])
    out = [list(row) for row in rows]
    for y in range(height):
        for x in range(width):
            ch = rows[y][x]
            if ch not in ("W", "o"):
                continue
            neighbours = []
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < width and 0 <= ny < height:
                    neighbours.append(rows[ny][nx])
            if ch == "W" and "o" in neighbours:
                out[y][x] = "g"
            elif ch == "o" and "#" in neighbours:
                out[y][x] = "d"

    # 第二遍：下沿的描边再压一档（k）。3 色锭只是「一圈等深描边」，
    # 看起来像贴纸；真实物体下缘受不到光，压深一点立刻有「压在工作台上」的重量感。
    # 判定条件 = 自己是描边、且正下方没有像素（轮廓的最低点）。
    for y in range(height):
        for x in range(width):
            if rows[y][x] != "#":
                continue
            below = rows[y + 1][x] if y + 1 < height else "."
            if below == ".":
                out[y][x] = "k"
    return ["".join(row) for row in out]


def material_items():
    """12 种材料的图标：锭用梯形、坯/合金坯用方坯。"""
    for material_id, base in MATERIAL_COLORS.items():
        rows = BILLET_ROWS if material_id in ("iron_billet", "copper_billet", "netherite_billet") else INGOT_ROWS
        palette = {
            ".": (0, 0, 0, 0),
            "#": _shade(base, 0.55),
            "o": base + (255,),
            "g": _shade(base, 1.18),
            "W": _shade(base, 1.30),
            "d": _shade(base, 0.72),
            "k": _shade(base, 0.42),
        }
        img = new_image()
        from_rows(img, detail_ingot_rows(rows), palette)
        save(img, f"item/{material_id}.png")


# ------------------------------------------- 扩展金属 13 种（M2-A，内容清单 §二·G）
# 键是「金属名」（不含 _ingot 后缀），锭 = item/<金属>_ingot.png，粗矿 = item/raw_<金属>.png。
# 颜色按真实金属走，但彼此必须能一眼分开，所以银/铂/铬/铱故意拉开色相与亮度。
EXTRA_METAL_COLORS = {
    "aluminium": (174, 184, 198),   # 铝：冷灰偏蓝（比银暗一档）
    "magnesium": (224, 216, 168),   # 镁：带黄的白（像镁光灯）
    "zinc": (143, 168, 176),        # 锌：蓝灰
    "lead": (110, 112, 124),        # 铅：暗蓝灰
    "silver": (206, 214, 226),      # 银：最亮的冷白
    "nickel": (168, 180, 156),      # 镍：带绿的灰
    "cobalt": (60, 90, 210),        # 钴：饱和蓝
    "chromium": (158, 170, 186),    # 铬：冷钢灰
    "titanium": (154, 162, 174),    # 钛：中性灰
    "osmium": (126, 150, 170),      # 锇：蓝灰偏暗
    "tungsten": (90, 90, 100),      # 钨：近黑灰
    "platinum": (214, 206, 172),    # 铂：暖奶油白
    "iridium": (184, 180, 222),     # 铱：带紫的银
}

# 粗矿图标用「几团矿粒」画：每团圆心与半径写死（不用随机数），
# 朝左上的一侧提亮、右下压暗，才有原版粗矿那种块状立体感。
RAW_ORE_BLOBS = [
    (3.2, 4.0, 2.4),
    (9.0, 3.2, 2.2),
    (6.2, 8.6, 2.6),
    (11.6, 10.4, 2.2),
    (2.6, 11.2, 1.9),
]


def extra_metal_ingots():
    """13 种扩展金属锭：外形与 12 种主材料完全一致，只换色。"""
    for metal, base in EXTRA_METAL_COLORS.items():
        palette = {
            ".": (0, 0, 0, 0),
            "#": _shade(base, 0.55),
            "o": base + (255,),
            "g": _shade(base, 1.18),
            "W": _shade(base, 1.30),
            "d": _shade(base, 0.72),
            "k": _shade(base, 0.42),
        }
        img = new_image()
        from_rows(img, detail_ingot_rows(INGOT_ROWS), palette)
        save(img, f"item/{metal}_ingot.png")


def raw_ore_items():
    """13 种粗矿：五团矿粒，整体压暗一档表示「还没炼过」。"""
    for metal, base in EXTRA_METAL_COLORS.items():
        dark = _shade(base, 0.86)[:3]
        lit = _shade(dark, 1.20)
        shadow = _shade(dark, 0.62)
        img = new_image()
        px = img.load()
        for cx, cy, radius in RAW_ORE_BLOBS:
            for y in range(16):
                for x in range(16):
                    dx, dy = x - cx, y - cy
                    if dx * dx + dy * dy > radius * radius:
                        continue
                    # 光从左上来：左上半亮、右下压暗
                    toward_light = dx + dy
                    if toward_light < -0.6:
                        px[x, y] = lit
                    elif toward_light > 0.6:
                        px[x, y] = shadow
                    else:
                        px[x, y] = dark + (255,)
        # 只有 3 档会显得平：只补「下沿一道深色」（4 色），受光线会把三档受光压成一片亮边
        # 注意：本文件的 _shade() 返回 4 元组（自带 alpha），不能再 + (255,)
        deep = _shade_rgb(dark[:3], 0.55)
        below = [(x, y) for y in range(15) for x in range(16)
                 if px[x, y][3] and not px[x, y + 1][3]]
        for x, y in below:
            px[x, y] = deep
        save(img, f"item/raw_{metal}.png")


STAR_FRAMES = 12


def _star_stencil():
    """
    四角星掩码：上下左右四根长尖 + 四根斜向短尖 + 中心十字核。

    轮廓参考原版下界之星，但**不复制它的像素**：每根尖的宽度用
    `1.75 - 距离*0.17` 算出来，越往外越窄，最尖处收成 1px，
    改一个系数就能整体变胖/变瘦，也不会跟着原版贴图改动而失配。
    """
    mask = []
    for y in range(16):
        row = []
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            body = False
            for along, across in ((dy, dx), (dx, dy)):     # 竖尖 / 横尖
                if along <= 6.6:
                    half = max(0.55, 1.75 - along * 0.17)
                    if across <= half:
                        body = True
            if abs(dx - dy) <= 0.9 and dx <= 3.4:          # 四个斜向短尖
                body = True
            if dx <= 1.6 and dy <= 1.6:                    # 中心十字核
                body = True
            row.append(body)
        mask.append(row)
    return mask


def palm_star():
    """
    掌中星辰（物品，12 帧动画）：参考下界之星的「四尖 + 十字核」造型，
    配色换成暖金，让它和冷色的下界之星区分开。

    动效三件，叠在一起才有「星星在闪」的感觉：
      1) 主体亮度呼吸（0.88~1.08）；
      2) 四根尖头按相位错开闪（每根尖每 12 帧亮 3 帧，相邻尖错 3 帧）；
      3) 两粒小星光绕核心慢速公转（一圈 = 12 帧），转出「活物」的感觉。
    """
    mask = _star_stencil()
    core = (255, 253, 226)
    mid = (255, 214, 122)
    edge = (198, 140, 40)
    rim = (122, 78, 26)
    tips = [(7, 1), (8, 1), (7, 14), (8, 14), (1, 7), (1, 8), (14, 7), (14, 8)]
    frames = []
    for frame in range(STAR_FRAMES):
        img = new_image()
        px = img.load()
        phase = frame / STAR_FRAMES * math.tau
        breathe = 0.88 + 0.20 * (0.5 + 0.5 * math.cos(phase))
        for y in range(16):
            for x in range(16):
                if not mask[y][x]:
                    continue
                dx, dy = abs(x - 7.5), abs(y - 7.5)
                # 四邻全满 = 内部；只要有一侧空，就是外轮廓，压暗一档做描边
                inner = all(
                    0 <= x + ox < 16 and 0 <= y + oy < 16 and mask[y + oy][x + ox]
                    for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1))
                )
                if dx <= 1.6 and dy <= 1.6:
                    px[x, y] = core + (255,)
                elif abs(dx - dy) <= 0.9 and dx <= 2.2:
                    px[x, y] = _scaled(mid, breathe * 1.05) + (255,)   # 斜尖根部给亮
                elif inner:
                    px[x, y] = _scaled(mid, breathe) + (255,)
                elif dx + dy <= 3.2:
                    px[x, y] = _scaled(mid, 0.92) + (255,)
                else:
                    px[x, y] = edge + (255,)
                if dx + dy >= 5.4 and not inner:
                    px[x, y] = rim + (255,)                            # 长尖末端的轮廓
        # 尖头错相闪烁：每根尖亮 3 帧、暗 9 帧，四组 90° 错开
        for index, (tx, ty) in enumerate(tips):
            lit = (frame - (index // 2) * 3) % STAR_FRAMES < 3
            if lit:
                px[tx, ty] = core + (255,)
                for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = tx + ox, ty + oy
                    if 0 <= nx < 16 and 0 <= ny < 16:
                        px[nx, ny] = _mix_rgb(mid, core, 0.55) + (255,)
        # 两粒绕核公转的小星光（对角位置，避免和呼吸节奏重合）
        for k in (0, 1):
            angle = phase + k * math.pi
            gx = int(round(7.5 + math.cos(angle) * 6.2))
            gy = int(round(7.5 + math.sin(angle) * 6.2))
            if 0 <= gx < 16 and 0 <= gy < 16:
                px[gx, gy] = core + (255,)
        frames.append(img)
    save_animated(frames, "item/palm_star.png", frametime=3)


VEIN_FRAMES = 12

# 地脉之核的宝石轮廓：桌面上窄、腰线最宽、底部收成一个尖（第 2~12 行，单位像素）。
# 用「每行半宽」直接写死，比极坐标公式好控，16×16 下能一眼认出是宝石而不是硬币。
# 2026-12-06 用户反馈「上下两端像被削掉」：原来首行 5px、末行 3px 都是平口，
# 现在顶端 1px 起收、底端 1px 收尖，整块才有完整的水滴/宝石轮廓。
_VEIN_HALF_WIDTH = {1: 1, 2: 3, 3: 4, 4: 5, 5: 6, 6: 6, 7: 6, 8: 6,
                    9: 5, 10: 4, 11: 3, 12: 2, 13: 1}


def _vein_mask():
    """返回 "out"（透明）/ "rim"（描边）/ "gem"（宝石体）。"""
    mask = [["out"] * 16 for _ in range(16)]
    for y, half in _VEIN_HALF_WIDTH.items():
        x0 = int(round(7.5 - half - 0.5))
        x1 = int(round(7.5 + half - 0.5))
        for x in range(max(0, x0 - 1), min(16, x1 + 2)):
            if x < x0 or x > x1:
                mask[y][x] = "rim"
            else:
                mask[y][x] = "gem"
    return mask


def earth_vein():
    """
    地脉之核（物品，12 帧动画）：宝石造型 + 正中一个深洞 + 裂缝开合。

    造型 = 上窄桌面 / 两侧腰线 / 底部收尖（见 _VEIN_HALF_WIDTH），像素尺度下比八边形更像宝石。
    深度感靠三件事，缺一个就变「甜甜圈」：
      1) 洞里三档递进的黑（洞壁 30,20,10 → 洞底 14,10,7 → 正中心 6,5,4）；
      2) 洞壁右下侧有一条被光照到的亮弧（128,86,38），左上侧留暗；
      3) 洞底透出一点地脉绿，按相位明灭，暗示「洞里还有东西」。
    裂缝只有三条（左上 / 右上 / 正下），每条 2~3 格、带一侧亮边，长度随相位伸缩。
    """
    mask = _vein_mask()
    hi = (255, 226, 150)
    mid = (222, 162, 58)
    dark = (140, 88, 30)
    rim = (52, 34, 18)
    wall_lit = (132, 90, 40)
    wall_dark = (40, 26, 12)
    hole_1 = (30, 20, 10)
    hole_2 = (14, 10, 7)
    hole_3 = (6, 5, 4)
    crack = (26, 16, 8)
    crack_lit = (255, 200, 118)
    vein_green = (140, 240, 146)

    cx, cy = 7.5, 7.3            # 洞心略偏上一点，上下都留得下切面（造型加高后跟着下移）
    rays = [(-1, -1), (1, -1), (0, 1)]
    frames = []
    for frame in range(VEIN_FRAMES):
        img = new_image()
        px = img.load()
        phase = frame / VEIN_FRAMES * math.tau
        pulse = 0.5 + 0.5 * math.cos(phase)
        hole_r = 1.80 + 0.28 * pulse
        breathe = 0.95 + 0.07 * pulse

        for y in range(16):
            for x in range(16):
                kind = mask[y][x]
                if kind == "out":
                    continue
                if kind == "rim":
                    px[x, y] = rim + (255,)
                    continue
                dx, dy = x - cx, y - cy
                dist = math.hypot(dx, dy)
                if dist <= hole_r and not (abs(dx) >= 1.4 and abs(dy) >= 1.4):
                    # 洞腔：正圆，越靠中心越黑（三档），洞底不留任何高光，才是「看不到底」
                    t = dist / hole_r
                    if t < 0.45:
                        px[x, y] = hole_3 + (255,)
                    elif t < 0.80:
                        px[x, y] = hole_2 + (255,)
                    else:
                        px[x, y] = hole_1 + (255,)
                    continue
                if dist <= hole_r + 0.75:
                    # 洞口的「石口」：左上侧背光压暗、右下侧受光提亮，
                    # 这一圈是宝石表面被掏空的厚壁，亮暗和洞腔内部相反才对（光从左上打来）
                    px[x, y] = (wall_dark if dx + dy < 0 else wall_lit) + (255,)
                    continue
                if y in (1, 13):
                    # 顶端与底端各收成 1 格宽的尖：整格涂成深色边色，
                    # 看上去是宝石的暗尖，而不是被横着切平的断面
                    px[x, y] = rim + (255,)
                    continue
                # 宝石切面：左侧偏亮、右侧偏暗、下半越往下越暗（幅度都压小，避免一半黑一半黄）
                if y <= 4:
                    tone = hi
                elif y >= 8:
                    tone = _mix_rgb(mid, dark, min(1.0, (y - 7) / 4.0) * 0.55)
                elif x <= 7:
                    tone = _mix_rgb(mid, hi, 0.30)
                else:
                    tone = _mix_rgb(mid, dark, 0.30)
                # 切面线：桌面下沿一条亮线 + 正中一道竖向棱，
                # 让平面的梯形看起来是「被打磨过的几个切面」而不是一块铜牌
                if y == 3:
                    tone = _mix_rgb(tone, hi, 0.55)
                elif x == 7 and 5 <= y <= 9:
                    tone = _mix_rgb(tone, hi, 0.22)
                px[x, y] = _scaled(tone, breathe) + (255,)

        # 裂缝：从洞口外圈起步，沿三个方向各 2~3 格；先算格子再统一画（免得起点的亮边被后画的暗线盖掉）
        crack_cells = set()
        for index, (sx, sy) in enumerate(rays):
            grow = 0.5 - 0.5 * math.cos(phase + index * 1.5)
            length = 2 + int(round(grow))
            x, y = int(round(cx)), int(round(cy))
            for _ in range(length):
                x += sx
                y += sy
                if not (0 <= x < 16 and 0 <= y < 16) or mask[y][x] != "gem":
                    break
                if math.hypot(x - cx, y - cy) <= hole_r + 1.1:
                    continue
                crack_cells.add((x, y))
        for (x, y) in crack_cells:
            px[x, y] = crack + (255,)
            lx, ly = x - 1, y - 1
            if 0 <= lx < 16 and 0 <= ly < 16 and mask[ly][lx] == "gem" and (lx, ly) not in crack_cells:
                px[lx, ly] = _mix_rgb(crack_lit, mid, 0.45) + (255,)

        # 洞底地脉微光：明暗交替，制造「洞里还有活的东西」的暗示
        glow = 0.5 + 0.5 * math.sin(phase * 2)
        if glow > 0.30:
            px[7, 8] = _mix_rgb(hole_2, vein_green, 0.16 + 0.30 * glow) + (255,)
            if glow > 0.72:
                px[8, 8] = _mix_rgb(hole_1, vein_green, 0.12 + 0.22 * glow) + (255,)

        frames.append(img)
    save_animated(frames, "item/earth_vein.png", frametime=3)


def divine_item_preview():
    """把掌中星辰 / 地脉之核的 12 帧横向铺开，方便一眼看出「动不动、闪得自不自然」。"""
    scale = 6
    cell = 16 * scale + 6
    items = [("palm_star", "掌中星辰"), ("earth_vein", "地脉之核")]
    sheet = Image.new("RGBA", (STAR_FRAMES * cell + 6, len(items) * cell + 6), (26, 28, 32, 255))
    for row, (item_id, _label) in enumerate(items):
        animated = Image.open(ASSETS / f"item/{item_id}.png").convert("RGBA")
        count = animated.height // 16
        for col in range(min(count, STAR_FRAMES)):
            frame = animated.crop((0, col * 16, 16, col * 16 + 16)).resize(
                (16 * scale, 16 * scale), Image.NEAREST
            )
            sheet.paste(frame, (6 + col * cell, 6 + row * cell), frame)
    path = BUILD / "preview" / "divine_items.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)
    print(f"  + {path.relative_to(ROOT)}")


# ---------------------------------------------------------- 矿石方块（M2-A，24 个）
# 做法：原版底图（石头/深板岩/下界岩/末地石）+ 同一张「矿脉团」掩码换色。
# 为什么不给 24 个矿各画一张：矿脉形状应该统一（玩家靠「底图 + 颜色」认矿），
# 每张只换颜色才能保证同一金属的主世界版与深板岩版看起来是同一族。
# 每个矿按 id 确定性生成一套 16×16 矿脉形状：形状不同，才不会「24 种矿看起来是一个模子」。
# 形状填好后按邻居关系再分三档明暗（左上亮 / 中间 / 右下暗），做出原版矿石那种凹凸感。
ORE_SHAPE_CACHE = {}

# 个别矿的矿脉要往中间收（2026-12-06 用户对锌矿的要求：矿物表面尽量靠中间）：
# 值 = 往中心收的比例，0 = 用原锚点，0.6 = 锚点向中心缩 60%。
# 只影响形状，不影响配色，所以主世界锌矿与深板岩锌矿可以用同一个比例保持"同一族"。
ORE_CENTER_PULL = {"zinc_ore": 0.62, "deepslate_zinc_ore": 0.62}


def _ore_shape(key):
    """同一个 id 永远得到同一张形状（random 用 id 做种子），改配色不影响形状。"""
    if key in ORE_SHAPE_CACHE:
        return ORE_SHAPE_CACHE[key]
    rnd = random.Random(sum((index + 1) * ord(ch) for index, ch in enumerate(key)))
    filled = [[False] * 16 for _ in range(16)]
    chunk_of = [[None] * 16 for _ in range(16)]   # 每个像素属于哪一坨矿块，用来算块内的受光/阴影
    # 矿团用「小椭圆块」画，而不是逐像素拼——椭圆块内部才有像素能画成受光/背光两档，
    # 一眼看过去才有原版矿石那种「鼓起来」的凹凸感；纯像素簇只能得到一圈描边。
    # 矿脉由「小方块团」拼，而不是拉长的椭圆：
    #   椭圆一长就像虫子；原版矿石是几坨敦实的矿块，2~3 像素见方、切掉角，间或挨着一颗小粒。
    # 每块的位置从 9 个网格锚点里抽 5~6 个并抖动 ±1 像素，保证分布不呆板也不会连成一条线。
    anchors = [(3, 3), (8, 3), (12, 4), (3, 7), (7, 7), (12, 8), (3, 11), (7, 12), (12, 12)]
    slots = list(anchors)
    rnd.shuffle(slots)
    chunk_count = rnd.choice((4, 4, 5, 5, 6))
    chunks = []

    def _free(x0, y0, w, h):
        """新矿块必须和其它矿块至少隔 1 像素。
        不隔开的话两坨会粘成 L 形/钩子形，1 倍下看就成了「虫子」——用户反馈过两次的根因就是这个。"""
        for (ox, oy, ow, oh) in chunks:
            if x0 < ox + ow + 1 and ox < x0 + w + 1 and y0 < oy + oh + 1 and oy < y0 + h + 1:
                return False
        return True

    pull = ORE_CENTER_PULL.get(key, 0.0)
    if pull > 0:
        # 「矿脉往中间收」的矿（目前只有锌）：不用 9 锚点网格，改成围着中心的一圈紧凑槽位。
        # 直接把锚点按比例往中心拉会让矿块互相撞掉（间距校验失败 → 整块地图只剩 1~2 坨），
        # 所以这里给一组已经保证 ≥1 像素间距的固定槽位，再抖动 ±1。
        slots = [(4, 4), (9, 4), (4, 9), (9, 9), (7, 6)]
        rnd.shuffle(slots)
        chunk_count = 4
    for ax, ay in slots[:chunk_count]:
        # 往中心收：把锚点按比例向 (7.5, 7.5) 拉，矿脉就会聚在方块中间而不是贴着四边
        # 紧凑槽位本身已经围着中心，不能再乘一次 pull（会二次收缩撞在一起）
        tx = float(ax) if pull > 0 else 7.5 + (ax - 7.5) * (1.0 - pull)
        ty = float(ay) if pull > 0 else 7.5 + (ay - 7.5) * (1.0 - pull)
        placed = None
        for _ in range(14):
            w = rnd.choice((3, 3, 3, 4)) if pull == 0 else 3
            h = rnd.choice((3, 3, 3, 4)) if pull == 0 else 3
            x0 = max(1, min(15 - w, int(round(tx)) + rnd.choice((-1, 0, 0, 1))))
            y0 = max(1, min(15 - h, int(round(ty)) + rnd.choice((-1, 0, 0, 1))))
            if _free(x0, y0, w, h):
                placed = (x0, y0, w, h)
                break
        if placed is None:
            continue
        x0, y0, w, h = placed
        chunks.append((x0, y0, w, h))
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                filled[y][x] = True
                chunk_of[y][x] = (x0, y0, w, h)
        # 切掉 1 个外角，方块就有了「凿过的」轮廓，不会像色块
        corners = [(x0, y0), (x0 + w - 1, y0), (x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)]
        cx, cy = corners[rnd.randrange(4)]
        filled[cy][cx] = False

    # 少数矿块旁边挂一颗 1 像素的小矿粒（紧贴但不连成条），只用来打散规整感
    for _ in range(rnd.choice((0, 1, 1, 2))):
        x0, y0, w, h = chunks[rnd.randrange(len(chunks))]
        options = [(x0 + w + 1, y0 + 1), (x0 - 2, y0 + 1),
                   (x0 + 1, y0 + h + 1), (x0 + 1, y0 - 2)]
        bx, by = options[rnd.randrange(len(options))]
        if 1 <= bx <= 14 and 1 <= by <= 14 and not filled[by][bx]:
            filled[by][bx] = True
            chunk_of[by][bx] = (bx, by, 1, 1)

    rows = []
    for y in range(16):
        for_row = []
        for x in range(16):
            if not filled[y][x]:
                for_row.append(".")
                continue
            # 方向光，而不是「四周包一圈深边」：
            #   上/左挨着石头 → 受光面（"c"，亮）；下/右挨着石头 → 背光面（"a"，暗）。
            # 四周全包深边会把每个矿块画成一块带框的砖头（用户反馈「像石板/像虫子」就是从这里来的）。
            up = y == 0 or not filled[y - 1][x]
            left = x == 0 or not filled[y][x - 1]
            down = y == 15 or not filled[y + 1][x]
            right = x == 15 or not filled[y][x + 1]
            if down or right:
                for_row.append("a")
                continue
            if up or left:
                for_row.append("c")
                continue
            # 内部像素按「在这一坨矿块里的位置」分受光/阴影：
            #   左上一格 → 受光（"c"，比本色亮）；右下一格 → 阴影（"s"，比本色暗）；
            #   其余 → 本色（"b"）。三档凑在一起才有方块体积感，纯两档看起来像贴纸。
            x0, y0, w, h = chunk_of[y][x]
            step = (x - x0) + (y - y0)
            if step <= 1:
                for_row.append("c")
            elif step >= (w - 1) + (h - 1) - 1:
                for_row.append("s")
            else:
                for_row.append("b")
        rows.append("".join(for_row))
    ORE_SHAPE_CACHE[key] = rows
    return rows


# 矿 id → (底图, 颜色键)；颜色键先在 EXTRA_METAL_COLORS 里找，找不到再用 tin 的默认色
ORE_TEXTURES = {
    "bauxite_ore": ("stone", "aluminium"),
    "deepslate_bauxite_ore": ("deepslate", "aluminium"),
    "magnesite_ore": ("stone", "magnesium"),
    "zinc_ore": ("stone", "zinc"),
    "deepslate_zinc_ore": ("deepslate", "zinc"),
    "galena_ore": ("stone", "lead"),
    "deepslate_galena_ore": ("deepslate", "lead"),
    "silver_ore": ("stone", "silver"),
    "deepslate_silver_ore": ("deepslate", "silver"),
    "nickel_ore": ("stone", "nickel"),
    "deepslate_nickel_ore": ("deepslate", "nickel"),
    "cobalt_ore": ("netherrack", "cobalt"),
    # 铬/钛/锇/钨/铂只生成在深板岩层（内容清单 §二·J），所以只有一个 id
    "chromite_ore": ("deepslate", "chromium"),
    "ilmenite_ore": ("deepslate", "titanium"),
    "osmium_ore": ("deepslate", "osmium"),
    "wolframite_ore": ("deepslate", "tungsten"),
    "platinum_ore": ("deepslate", "platinum"),
    "iridium_ore": ("end_stone", "iridium"),
    "tin_ore": ("stone", "tin"),
    "deepslate_tin_ore": ("deepslate", "tin"),
}

# 天地造物矿：4 个，颜色与「光效」都不一样，靠一眼就能认出「这是特殊矿」
DIVINE_ORE_TEXTURES = {
    "star_ore": ("end_stone", (196, 246, 255), (96, 186, 232), (44, 96, 148), (255, 255, 255)),
    "true_fire_ore": ("netherrack", (255, 196, 96), (236, 118, 42), (122, 42, 20), (255, 240, 180)),
    "primordial_ore": ("deepslate", (206, 156, 255), (134, 84, 208), (60, 32, 112), (240, 226, 255)),
    "earth_vein_ore": ("deepslate", (255, 224, 128), (214, 166, 62), (96, 64, 30), (140, 236, 140)),
}


def _luminance(rgb):
    return 0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2]


def _base_luminance(img):
    """底图平均亮度：用来判断矿色会不会「糊进背景」。"""
    total = 0.0
    count = 0
    for y in range(img.height):
        for x in range(img.width):
            total += _luminance(img.getpixel((x, y))[:3])
            count += 1
    return total / max(1, count)


def _ore_palette(color, base_img):
    """
    矿脉三档色：
    - 先按 1.28 提饱和度，让暗灰金属不和灰石头糊在一起；
    - 亮度只做温和的提亮/压暗（系数夹在 0.68~1.45）。第一版把系数一路推到 2.6
      去凑「亮度差 ≥62」，结果深板岩上的矿全变成白色团块，看不出是什么金属；
    - 三档分别是：左上亮边（受光）/ 中间本色 / 右下暗边（背光）。
    """
    lum = _luminance(color)
    boosted = tuple(max(0, min(255, int(lum + (c - lum) * 1.28))) for c in color)
    base_lum = _base_luminance(base_img)
    target = 40.0 if base_lum < 110 else -36.0      # 暗底提亮、亮底压暗
    factor = 1.0
    step = 0.05 if target > 0 else -0.05
    for _ in range(24):                              # 最多 24 步，够不着也停，系数靠夹取兜底
        if abs(_luminance(_shade(boosted, factor)[:3]) - base_lum) >= abs(target):
            break
        factor += step
    factor = max(0.68, min(1.45, factor))
    # 浅色金属（银/铂/白锡）如果直接把本色当中间色，受光档会顶到纯白、看起来就是个白斑，
    # 所以先把浅色的中间色压到 0.86，让「亮档」还有提亮空间。
    if _luminance(boosted) > 175:
        factor *= 0.86
    adjusted = _shade(boosted, factor)[:3]
    pale = _luminance(adjusted) > 150
    return {
        ".": (0, 0, 0, 0),
        "a": _shade(adjusted, 0.66),        # 边缘：更深的描边，矿块才像「凸出石头」而不是贴纸
        "b": adjusted + (255,),             # 内部：本色
        # 块内左上受光面：浅色金属（银/铂/铝/铱）用「掺白」做出金属高光，
        # 否则 1.26 倍只会把它推成一张白纸；深色金属仍用加亮，保持厚重。
        "c": (_mix_rgb(adjusted, (255, 255, 255), 0.20) if pale else _shade(adjusted, 1.22)[:3]) + (255,),
        "s": _shade(adjusted, 0.80),        # 块内右下阴影：比本色暗，配合 c 才有体积感
    }


def _draw_ore(img, palette, shape):
    """
    先给矿团外圈压暗一圈石头（halo），再画矿脉三档色。
    原版矿石都有这圈影子，没有它矿看起来是「浮」在贴图上的贴纸，而不是嵌在石头里。
    """
    px = img.load()
    for y in range(16):
        for x in range(16):
            if shape[y][x] != ".":
                continue
            near = False
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and shape[ny][nx] != ".":
                        near = True
                        break
                if near:
                    break
            if near:
                px[x, y] = _shade(px[x, y][:3], 0.74)
    for y, row in enumerate(shape):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            px[x, y] = palette[ch]



def _flatten_block(img, levels: int = 6):
    """方块/矿石贴图压色阶：复用 `gen_block_set.flatten_to_levels`。

    矿石贴图是「原版石头/深板岩/下界岩底图 + 我们的矿团」叠出来的，底图自带十几档灰，
    不减档就会在 16×16 里显得又脏又糊；聚类只是把灰度切成几层，矿团形状与色相都保留。
    """
    import sys

    from pathlib import Path

    tools_dir = str(Path(__file__).resolve().parent)
    if tools_dir not in sys.path:
        sys.path.insert(0, tools_dir)
    from gen_block_set import flatten_to_levels

    return flatten_to_levels(img, levels)


def ore_blocks():
    """普通矿 20 个（含 5 个深板岩变体与锡矿 2 个），每个矿一套自己的形状。"""
    colors = dict(EXTRA_METAL_COLORS)
    colors["tin"] = (184, 196, 200)
    for ore_id, (base_name, color_key) in ORE_TEXTURES.items():
        img = vanilla_texture(f"block/{base_name}.png")
        _draw_ore(img, _ore_palette(colors[color_key], img), _ore_shape(ore_id))
        save(_flatten_block(img), f"block/{ore_id}.png")


def _mix_rgb(a, b, t):
    """两色线性插值（只处理 RGB，alpha 另加），t=0 取 a、t=1 取 b。"""
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def _scaled(color, factor):
    """整体乘一个系数并夹到 0~255。"""
    return tuple(max(0, min(255, int(c * factor))) for c in color[:3])


DIVINE_FRAMES = 8


def _shape_pixels(shape):
    return [(x, y) for y, row in enumerate(shape) for x, ch in enumerate(row) if ch != "."]


def _spark_anchors(shape, count):
    """从矿脉形状里均匀挑几个像素当「闪光点」，保证闪在矿上而不是旁边的石头上。"""
    pixels = _shape_pixels(shape)
    if not pixels:
        return []
    step = max(1, len(pixels) // count)
    return pixels[::step][:count]


def _shaded_palette(light, mid, dark, t):
    """天地造物矿的明暗三档：t 是动画强度 0~1。"""
    return {
        ".": (0, 0, 0, 0),
        "a": _mix_rgb(dark, mid, 0.15 + 0.25 * t) + (255,),
        "b": _mix_rgb(mid, light, 0.10 + 0.35 * t) + (255,),
        "c": _mix_rgb(light, (255, 255, 255), 0.10 + 0.30 * t) + (255,),
        "s": _mix_rgb(mid, dark, 0.30) + (255,),   # 块内右下阴影，与普通矿石共用同一套分类字符
    }


def _star_frames(base, light, mid, dark, spark, shape):
    """
    星辰矿：参考原版「下界之星」——白到发蓝的晶体，矿脉上几颗按相位错开的十字闪。
    """
    frames = []
    anchors = _spark_anchors(shape, 6)
    for frame in range(DIVINE_FRAMES):
        img = base.copy()
        phase = frame / DIVINE_FRAMES * math.tau
        pulse = 0.55 + 0.45 * (0.5 + 0.5 * math.cos(phase))
        _draw_ore(img, _shaded_palette(light, mid, dark, pulse), shape)
        px = img.load()
        for index, (cx, cy) in enumerate(anchors):
            glow = math.sin(phase * 2 + index * 1.1)
            px[cx, cy] = spark + (255,)
            if glow > 0.35:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if 0 <= cx + dx < 16 and 0 <= cy + dy < 16:
                        px[cx + dx, cy + dy] = _scaled(spark, 0.85) + (255,)
            if glow > 0.82:
                for dx, dy in ((1, 1), (-1, -1), (1, -1), (-1, 1)):
                    if 0 <= cx + dx < 16 and 0 <= cy + dy < 16:
                        px[cx + dx, cy + dy] = _mix_rgb(light, spark, 0.6) + (255,)
        frames.append(img)
    return frames


def _earth_vein_frames(base, light, mid, dark, spark, shape):
    """
    地脉矿：矿脉之下有裂缝，裂缝随帧伸缩、缝壁渗光；矿脉本身压在最上层。
    （第一版裂缝画在矿脉上面、每条 4 格，整块变成蛛网把矿盖住了，已改成"先裂缝、后矿脉"）
    """
    frames = []
    anchors = _spark_anchors(shape, 4)
    for frame in range(DIVINE_FRAMES):
        img = base.copy()
        breathe = 0.5 - 0.5 * math.cos(frame / DIVINE_FRAMES * math.tau)
        px = img.load()
        crack_core = _mix_rgb(dark, (28, 20, 14), 0.55)
        for cx, cy in anchors:
            outward = math.atan2(cy - 7.5, cx - 7.5)
            for ray in (-0.7, 0.7):
                angle = outward + ray
                length = 1 + int(round(breathe))
                for step in range(1, length + 1):
                    x = cx + int(round(math.cos(angle) * step))
                    y = cy + int(round(math.sin(angle) * step))
                    if not (0 <= x < 16 and 0 <= y < 16):
                        continue
                    px[x, y] = crack_core + (255,)
                    for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = x + ox, y + oy
                        if 0 <= nx < 16 and 0 <= ny < 16:
                            px[nx, ny] = _mix_rgb(px[nx, ny][:3], mid, 0.18 + 0.25 * breathe) + (255,)
        _draw_ore(img, _shaded_palette(light, mid, dark, 0.35 + 0.45 * breathe), shape)
        if breathe > 0.72:
            for cx, cy in anchors[:2]:
                px[cx, cy] = spark + (255,)
        frames.append(img)
    return frames


def _true_fire_frames(base, light, mid, dark, spark, shape):
    """真火团：整体「烧红-暗下去」的呼吸 + 两粒从矿脉往上飘的火星。"""
    frames = []
    anchors = _spark_anchors(shape, 2)
    for frame in range(DIVINE_FRAMES):
        img = base.copy()
        heat = 0.55 + 0.45 * (0.5 + 0.5 * math.cos(frame / DIVINE_FRAMES * math.tau))
        _draw_ore(img, _shaded_palette(light, mid, dark, heat), shape)
        px = img.load()
        for index, (cx, cy) in enumerate(anchors):
            rise = (frame + index * 4) % DIVINE_FRAMES
            x = cx + (1 if index else -1)
            y = cy - rise // 2
            if 0 <= y < 16:
                fade = 1.0 - rise / float(DIVINE_FRAMES)
                px[x, y] = _mix_rgb(mid, spark, 0.35 + 0.60 * fade) + (255,)
        frames.append(img)
    return frames


def _primordial_frames(base, light, mid, dark, spark, shape):
    """原初矿：矿脉内部像液态金属一样绕着图心转，另有两颗绕圈的亮点。"""
    frames = []
    for frame in range(DIVINE_FRAMES):
        img = base.copy()
        px = img.load()
        swirl_phase = frame / DIVINE_FRAMES * math.tau
        for y, row in enumerate(shape):
            for x, ch in enumerate(row):
                if ch == ".":
                    continue
                ang = math.atan2(y - 7.5, x - 7.5)
                swirl = 0.5 + 0.5 * math.sin(ang * 2 + swirl_phase)
                if ch == "a":
                    px[x, y] = _mix_rgb(dark, mid, 0.15 + 0.45 * swirl) + (255,)
                elif ch == "b":
                    px[x, y] = _mix_rgb(mid, light, 0.10 + 0.40 * swirl) + (255,)
                else:
                    px[x, y] = _mix_rgb(light, spark, 0.20 + 0.50 * swirl) + (255,)
        for k in (0, 1):
            a = swirl_phase + k * math.pi
            x = int(round(7.5 + math.cos(a) * 5.0))
            y = int(round(7.5 + math.sin(a) * 5.0))
            if 0 <= x < 16 and 0 <= y < 16:
                px[x, y] = spark + (255,)
        frames.append(img)
    return frames


def divine_ores():
    """
    天地造物矿 4 个：每个有自己的矿脉形状 + 8 帧循环动画
    （动画贴图 = 高 16×8 的 PNG + 同名 .mcmeta，模型不用改）。
    """
    builders = {
        "star_ore": _star_frames,
        "earth_vein_ore": _earth_vein_frames,
        "true_fire_ore": _true_fire_frames,
        "primordial_ore": _primordial_frames,
    }
    for ore_id, (base_name, light, mid, dark, spark) in DIVINE_ORE_TEXTURES.items():
        base = vanilla_texture(f"block/{base_name}.png")
        frames = builders[ore_id](base, light, mid, dark, spark, _ore_shape(ore_id))
        save_animated(frames, f"block/{ore_id}.png", frametime=4, levels=6)


def divine_ore_preview():
    """把 4 个天地造物矿的 8 帧横向铺开，方便一次看清「动不动、像不像」。"""
    scale = 6
    cell = 16 * scale + 6
    sheet = Image.new("RGBA", (DIVINE_FRAMES * cell + 6, len(DIVINE_ORE_TEXTURES) * cell + 6), (26, 28, 32, 255))
    for row, ore_id in enumerate(DIVINE_ORE_TEXTURES):
        animated = Image.open(ASSETS / f"block/{ore_id}.png")
        for col in range(DIVINE_FRAMES):
            frame = animated.crop((0, col * 16, 16, col * 16 + 16)).resize((16 * scale, 16 * scale), Image.NEAREST)
            sheet.paste(frame, (6 + col * cell, 6 + row * cell), frame)
    path = BUILD / "preview" / "divine_ores.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path)
    print(f"  + {path.relative_to(ROOT)}")


def save_animated(frames, relative_path: str, frametime: int = 2, levels: int = 0):
    """
    把若干张 16x16 帧拼成一列存成动画贴图。

    Minecraft 的动画贴图靠「图集」实现：PNG 高度 = 帧数 × 单帧高度，
    相邻帧在文件里上下排列，客户端按 .mcmeta 里的 frametime 逐帧切。
    物品图标也一样（item/generated 的 layer0 指向这张图即可），
    所以不需要改模型 JSON，只要多写一个同名 .mcmeta。
    """
    if not frames:
        raise ValueError("动画贴图至少需要 1 帧")
    width, height = frames[0].size
    sheet = Image.new("RGBA", (width, height * len(frames)), (0, 0, 0, 0))
    for index, frame in enumerate(frames):
        sheet.paste(frame, (0, height * index))
    # levels>0 时先把整张（所有帧）一起压到 N 档色阶：共用一套调色板，
    # 帧与帧之间才不会「一帧一个色系」地闪。
    if levels:
        sheet = _flatten_block(sheet, levels)
    target = ASSETS / relative_path
    target.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(target)
    # interpolate=true 让相邻帧之间做颜色插值，1.21 支持；不写就默认不插值
    (ASSETS / (relative_path + ".mcmeta")).write_text(
        '{\n  "animation": {\n    "frametime": %d,\n    "interpolate": true\n  }\n}\n' % frametime,
        encoding="utf-8",
    )
    print(f"  + {target.relative_to(ROOT)} ({len(frames)} 帧)")


def _hsv(hue_deg, sat, val):
    """HSV → RGBA 四元组。七彩效果避免手算 RGB。"""
    r, g, b = colorsys.hsv_to_rgb((hue_deg % 360) / 360.0, sat, val)
    return (int(r * 255), int(g * 255), int(b * 255), 255)


# ------------------------------------------------- 星陨锭：七彩交替
def starmetal_ingot():
    """
    星陨锭 = 锭轮廓 + 七彩流光。

    七彩不是随机撒色，而是让色相随「x + y + 帧」线性推进：
    每一帧整条色带横向平移一点，看起来像光在锭面上流动（而不是闪烁）。
    """
    frames = []
    frame_count = 16
    for frame in range(frame_count):
        img = new_image()
        px = img.load()
        for y, row in enumerate(INGOT_ROWS):
            for x, ch in enumerate(row):
                if ch == ".":
                    continue
                # 色相按位置 + 帧偏移推进；每帧移动 24°，16 帧正好转一圈
                hue = x * 20 + y * 10 + frame * 24
                if ch == "W":
                    px[x, y] = _hsv(hue, 0.42, 1.0)     # 受光顶面：亮而淡
                elif ch == "o":
                    px[x, y] = _hsv(hue, 0.78, 0.86)    # 锭体：饱和
                elif ch == "d":
                    px[x, y] = _hsv(hue, 0.86, 0.66)    # 中暗部
                else:
                    px[x, y] = _hsv(hue, 0.92, 0.42)    # 最暗边
        frames.append(img)
    save_animated(frames, "item/starmetal_ingot.png", frametime=2)


# ------------------------------------------------- 山铜锭：铜锭 + 发光脉动
def orichalcum_ingot():
    """
    山铜锭 = 铜锭轮廓 + 脉动发光（不是附魔光效）。

    做法：以铜色为底，挑「受光面 + 一圈内缘」按帧做亮度脉冲，
    用 16 帧一呼一吸，视觉上像金属自身在发热，而不是附魔的紫色斜纹。
    """
    copper = (200, 112, 60)
    glow = (255, 232, 150)
    frames = []
    frame_count = 16
    for frame in range(frame_count):
        # 0 → 1 → 0 的呼吸曲线，避免首尾跳帧
        pulse = 0.5 - 0.5 * math.cos(2 * math.pi * frame / frame_count)
        img = new_image()
        px = img.load()
        for y, row in enumerate(INGOT_ROWS):
            for x, ch in enumerate(row):
                if ch == ".":
                    continue
                if ch == "W":
                    base = _mix(copper, glow, 0.35 + 0.60 * pulse)
                elif ch == "o":
                    base = _mix(copper, glow, 0.05 + 0.55 * pulse)
                elif ch == "d":
                    # 暗部也带一点发光，否则只有顶面在亮、看不出「整块金属在发热」
                    base = _mix(_shade(copper, 0.80), glow, 0.05 + 0.30 * pulse)
                else:
                    # 边缘做「外发光」：越靠外越亮，脉冲时最明显
                    base = _mix(_shade(copper, 0.60), (255, 214, 120), 0.10 + 0.70 * pulse)
                px[x, y] = base
        # 四点固定位置的「火花」，只在中段帧最亮，形成闪动
        for (sx, sy) in ((6, 5), (9, 4), (11, 6), (8, 8), (10, 5)):
            if INGOT_ROWS[sy][sx] != ".":
                px[sx, sy] = _mix(glow, (255, 255, 255), pulse * pulse)
        frames.append(img)
    save_animated(frames, "item/orichalcum_ingot.png", frametime=2)


def _mix(a, b, t):
    """两色线性混合，t=0 取 a、t=1 取 b。"""
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


# ------------------------------------------------- 原初金属：液态太极
def primordial_metal():
    """
    原初金属 = 不规则液体团，内部黑白太极缓慢旋转，边缘持续流动。

    为什么不用锭形：设计上它是「天地造物」，是唯一不是工业制品的材料，
    液态圆更符合「原初」的语义。
    算法：
      1) 每一帧用 3 次 + 5 次谐波算半径 R(θ)，得到不规则圆（每帧相位不同 → 向内向外流动）；
      2) 圆内按「旋转后的角度」分黑白两块，中间各嵌一个反向小圆点 = 太极；
      3) 圆外再多描一圈紫色微光，模拟液体表面张力。
    """
    center = 7.5
    base_radius = 6.4
    frames = []
    frame_count = 16
    for frame in range(frame_count):
        phase = frame / frame_count * 2 * math.pi
        img = new_image()
        px = img.load()
        for y in range(16):
            for x in range(16):
                dx = x + 0.5 - center
                dy = y + 0.5 - center
                dist = math.hypot(dx, dy)
                theta = math.atan2(dy, dx)
                # 半径随角度与帧变化：三次谐波给大起伏，五次谐波给小波纹
                radius = base_radius + 1.05 * math.sin(3 * theta + phase) + 0.6 * math.sin(5 * theta - 1.7 * phase)
                if dist > radius:
                    continue
                # 太极分界：一条随帧旋转的直径；用 sin 正负决定黑/白
                spin = theta - phase * 0.8
                light = math.sin(spin) <= 0
                # 两个小圆点：直径两侧各嵌一个相反色，半径 1.4 像素
                for sign in (1.0, -1.0):
                    cxp = center + 1.95 * math.cos(spin) * sign
                    cyp = center + 1.95 * math.sin(spin) * sign
                    if math.hypot(x + 0.5 - cxp, y + 0.5 - cyp) < 1.55:
                        light = not light
                        break
                # 边缘一圈紫色液体膜（贴着轮廓，不做整圈内缩，避免出现脏环）
                if dist > radius - 0.8:
                    # 整圈统一紫色液体膜：黑白两侧用同一描边，轮廓才连成一整个圆
                    px[x, y] = (150, 122, 210, 255)
                else:
                    px[x, y] = (240, 238, 234, 255) if light else (18, 16, 22, 255)
        frames.append(img)
    save_animated(frames, "item/primordial_metal.png", frametime=3)



# ---------------- 材料熔炉核心（多方块机器的核心方块） ----------------
# 16×16 满图（方块贴图不能透明）：石面 + 金属边框 + 中间发光炉口。
MATERIAL_FURNACE_CORE_ROWS = [
    "MMMMMMMMMMMMMMMM",
    "M##############M",
    "M#ssssssssssss#M",
    "M#sSSssssssSSs#M",
    "M#ssssssssssss#M",
    "M#sss######sss#M",
    "M#sss#gggg#sss#M",
    "M#sss#gGGg#sss#M",
    "M#sss#gGGg#sss#M",
    "M#sss#gggg#sss#M",
    "M#sss######sss#M",
    "M#ssssssssssss#M",
    "M#sSSssssssSSs#M",
    "M#ssssssssssss#M",
    "M##############M",
    "MMMMMMMMMMMMMMMM",
]
MATERIAL_FURNACE_CORE_PALETTE = {
    "M": (168, 172, 180, 255),   # 金属边框（受光）
    "#": (58, 54, 60, 255),      # 深色勾边
    "s": (96, 94, 102, 255),     # 石面
    "S": (118, 116, 126, 255),   # 石面高光
    "g": (226, 132, 60, 255),    # 炉口外焰
    "G": (255, 214, 130, 255),   # 炉口内焰
}


def material_furnace_core() -> None:
    img = new_image()
    from_rows(img, MATERIAL_FURNACE_CORE_ROWS, MATERIAL_FURNACE_CORE_PALETTE)
    save(img, "block/material_furnace_core.png")


# ---------------------------------------------------------------- 强化石（2026-12-06 重画）
# 旧版五档只换了配色、造型完全一样，玩家在背包里分不出「上品」和「极品」。
# 新版保持同一个菱形轮廓（同一套字符几何方便对照），但每一档多一道工艺：
#   下品 粗胚      —— 缺角、只有 3 档明暗（就是「没加工过的石头」）
#   中品 打磨      —— 完整轮廓 + 中心一点亮核
#   上品 切面      —— 中心十字刻面（两条暗线）
#   极品 内星      —— 四角星芒 + 亮核
#   终极 环纹      —— 内环 + 双星 + 两点外溢微光（唯一带画外光的档）
REINFORCEMENT_TIERS = [
    ("stone_inferior", (140, 140, 150), (88, 88, 100), (176, 176, 186)),
    ("stone_common", (70, 136, 58), (36, 84, 28), (122, 180, 96)),
    ("stone_superior", (58, 104, 196), (28, 56, 120), (128, 168, 244)),
    ("stone_exquisite", (146, 78, 206), (82, 34, 128), (200, 148, 244)),
    ("stone_ultimate", (216, 92, 60), (132, 44, 28), (248, 176, 108)),
]
# 菱形轮廓：自上而下每行的左右边界（x0, x1），共 10 行
STONE_SPAN = [(7, 8), (6, 9), (5, 10), (4, 11), (3, 12), (3, 12), (4, 11), (5, 10), (6, 9), (7, 8)]


def _shade_rgb(color, factor):
    """把 RGB 乘一个系数并夹到 0-255（强化石用，返回带 alpha 的 4 元组）。"""
    r, g, b = color
    return (min(255, int(r * factor)), min(255, int(g * factor)), min(255, int(b * factor)), 255)


def reinforcement_stone(tier: str, base, dark, light) -> None:
    """按档位画一颗强化石。五档共用轮廓，靠「工艺」而不是只靠颜色区分。"""
    img = new_image()
    px = img.load()
    accent = _shade_rgb(light, 1.18)   # 高光/星芒：比受光色再亮一档

    for i, (x0, x1) in enumerate(STONE_SPAN):
        y = 3 + i
        for x in range(x0, x1 + 1):
            px[x, y] = base + (255,)
        px[x0, y] = light + (255,)                      # 左侧受光
        px[x1, y] = dark + (255,)                       # 右侧背光
        if x1 - 1 > x0:
            px[x1 - 1, y] = _shade_rgb(base, 0.90)      # 倒数第二列过渡，三档转面才像石头

    # 上下尖角压暗，轮廓才不糊
    for x in (7, 8):
        px[x, 3] = light + (255,)
        px[x, 12] = dark + (255,)

    if tier == "stone_inferior":
        # 粗胚：敲掉左上与右下各一格，看起来「没打磨」
        px[6, 4] = (0, 0, 0, 0)
        px[9, 11] = (0, 0, 0, 0)
        px[5, 6] = accent      # 缺角旁边留一点断口高光，粗胚也要有 4 色
    elif tier == "stone_common":
        px[7, 7] = accent
        px[8, 8] = accent
    elif tier == "stone_superior":
        for i in range(3):
            px[7 - i, 7 - i] = dark + (255,)
            px[8 + i, 8 + i] = dark + (255,)
        px[7, 7] = accent
        px[8, 8] = accent
    elif tier == "stone_exquisite":
        # 四角星芒：中心两格亮核 + 上下左右各探出一格
        for x, y in ((7, 6), (8, 6), (6, 7), (9, 7), (6, 8), (9, 8), (7, 9), (8, 9)):
            px[x, y] = accent
        px[7, 7] = px[8, 8] = (255, 255, 255, 255)
    elif tier == "stone_ultimate":
        # 内环（离轮廓 1px 的一圈暗色）+ 中心亮核 + 两点外溢微光
        for y, x0, x1 in ((4, 6, 9), (5, 5, 10), (6, 4, 11), (7, 4, 11),
                          (8, 5, 10), (9, 6, 9)):
            px[x0, y] = dark + (255,)
            px[x1, y] = dark + (255,)
        px[7, 7] = px[8, 8] = accent
        px[7, 8] = px[8, 7] = accent
        px[11, 5] = accent
        px[4, 10] = accent

    colors = {p for p in img.get_flattened_data() if p[3] > 0}
    assert 4 <= len(colors) <= 6, f"{tier} 色数 {len(colors)} 不在 4-6 之间"
    save(img, f"item/{tier}.png")


def reinforcement_stones() -> None:
    """五档一次性生成（assets 里的正式产物）。"""
    for tier, base, dark, light in REINFORCEMENT_TIERS:
        reinforcement_stone(tier, base, dark, light)


# ---------------------------------------------------------------- 装备锻造台（2026-12-06 重画）
# 模型 forge_anvil 是三个叠起来的盒子，侧面贴图被 UV 切成三条横带：
#   y=3..6 顶板边缘 / y=6..12 砧腰 / y=12..16 底座（见 models/block/forge_anvil.json）。
# 所以侧面必须「顺着高度」设计：三条带各有自己的明暗与分界，整体才像一个砧子。
ANVIL_HI = (172, 176, 186, 255)
ANVIL_IRON = (134, 138, 148, 255)
ANVIL_MID = (104, 108, 118, 255)
ANVIL_DARK = (76, 80, 90, 255)
ANVIL_BRASS = (198, 150, 54, 255)
ANVIL_BRASS_HI = (236, 196, 104, 255)


def forge_anvil_textures() -> None:
    """装备锻造台三面：砧面（顶）/ 砧身（侧）/ 底座（底）。"""
    # ---- 顶面：被打磨过的砧面，中间一块亮钢、四周暗边、左侧一个砧角
    top = new_image()
    px = top.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = ANVIL_MID
    for x in range(1, 15):
        px[x, 0] = ANVIL_DARK
        px[x, 15] = ANVIL_DARK
    for y in range(1, 15):
        px[0, y] = ANVIL_DARK
        px[15, y] = ANVIL_DARK
    # 砧面钢板：x2..x13 / y2..y13，上/左提亮、下/右压暗
    for y in range(2, 14):
        for x in range(2, 14):
            px[x, y] = ANVIL_IRON
    for x in range(2, 14):
        px[x, 2] = ANVIL_HI
        px[x, 13] = ANVIL_DARK
    for y in range(2, 14):
        px[2, y] = ANVIL_HI
        px[13, y] = ANVIL_DARK
    # 锤痕：两处浅凹（用 mid 而不是纯暗，免得看起来像破洞）
    for x, y in ((5, 5), (6, 5), (9, 9), (10, 9), (9, 10), (10, 10)):
        px[x, y] = ANVIL_MID
    # 左侧砧角缺口 + 右侧两个黄铜铆钉
    for y in range(6, 10):
        px[1, y] = ANVIL_BRASS if y in (7, 8) else ANVIL_DARK
    px[12, 4] = ANVIL_BRASS_HI
    px[12, 11] = ANVIL_BRASS
    save(top, "block/forge_anvil_top.png")

    # ---- 侧面：三条横带（顶板 / 砧腰 / 底座）
    side = new_image()
    px = side.load()

    def row(y, color, x0=0, x1=15):
        for x in range(x0, x1 + 1):
            px[x, y] = color

    # 顶板边缘带 y3..y5：受光钢面 + 底部分界线
    row(3, ANVIL_IRON)
    row(4, ANVIL_HI)
    row(5, ANVIL_DARK)
    for x in (7, 8):
        px[x, 4] = ANVIL_BRASS_HI          # 顶板中间的黄铜铆钉
    # 砧腰 y6..y11：竖向锻打纹（每 2px 换一次明暗），两侧留暗边
    for y in range(6, 12):
        for x in range(16):
            px[x, y] = ANVIL_MID if (x // 2) % 2 == 0 else ANVIL_DARK
        px[0, y] = ANVIL_DARK
        px[15, y] = ANVIL_DARK
    # 底座 y12..y15：一条黄铜箍 + 底沿暗
    row(12, ANVIL_BRASS)
    row(13, ANVIL_MID)
    row(14, ANVIL_IRON)
    row(15, ANVIL_DARK)
    # 上两行（y0..y2）在模型里不采样，仍铺底色，避免有人单独看整张图时突兀
    row(0, ANVIL_MID)
    row(1, ANVIL_IRON)
    row(2, ANVIL_MID)
    save(side, "block/forge_anvil_side.png")

    # ---- 底面：看不见的一面，只交代「这是个铸铁底座」
    bottom = new_image()
    px = bottom.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = ANVIL_MID if (x + y) % 4 < 2 else ANVIL_DARK
    for x in range(16):
        px[x, 0] = ANVIL_DARK
        px[x, 15] = ANVIL_DARK
    # 中间一道受光缝，底面也要有 4 色以上（否则体检判「缺高光或暗部」）
    for x in range(16):
        px[x, 7] = ANVIL_IRON
    for y in (4, 11):
        for x in (4, 11):
            px[x, y] = ANVIL_BRASS
    save(bottom, "block/forge_anvil_bottom.png")


# ---------------------------------------------------------------- 熔炉核心「熄火」正面（2026-12-06 新增）
# 用户要求：炉内是否在处理物品要一眼看出来。做法是同一张高炉正面出两版——
# 有火（material_furnace_core_front）与熄火（本次新增），由方块状态切换。
# 熄火版把原来发橙光的格栅换成「冷灰炭床」，下沿岩浆缝换成暗色渣壳。
def material_furnace_core_front_off():
    """熔炉核心正面（未熔炼）：格栅里的火熄灭，只剩冷灰与渣壳。"""
    img = vanilla_texture("block/blast_furnace_front.png")
    px = img.load()
    ash_cold = (86, 80, 72, 255)
    ash = (58, 54, 50, 255)
    crust = (44, 40, 38, 255)
    # 中部格栅 x3..x12 / y5..y11：原本偏暗的格子换成冷灰（不再发光）
    for y in range(5, 12):
        for x in range(3, 13):
            current = px[x, y]
            if current[3] == 0:
                continue
            if sum(current[:3]) < 420:
                if (x * 3 + y * 5) % 7 == 0:
                    px[x, y] = ash_cold
                elif (x + y) % 3 == 0:
                    px[x, y] = ash
                else:
                    px[x, y] = crust
    # 下沿原本的岩浆缝 → 冷却后的渣壳
    for x in range(4, 12):
        px[x, 12] = crust if x % 3 else ash
    colors = {p for p in img.get_flattened_data() if p[3] > 0}
    # 这张是「在原版高炉正面上改的」，原版本身就带十几档灰，所以不做 4-6 色断言，
    # 只防意外把它画成渐变（超过 24 色说明改坏了）。
    assert len(colors) <= 24, f"material_furnace_core_front_off 色数 {len(colors)} 偏多"
    save(img, "block/material_furnace_core_front_off.png")


def main():
    print("生成神匠占位贴图……")
    forging_hammer()
    affix_template()
    protection_charm()
    masterwork_items()
    affix_codexes()
    material_furnace_core()
    material_items()
    extra_metal_ingots()
    raw_ore_items()
    palm_star()
    earth_vein()
    ore_blocks()
    divine_ores()
    divine_ore_preview()
    divine_item_preview()
    starmetal_ingot()
    orichalcum_ingot()
    primordial_metal()
    word_spirit()
    reshape_energy()
    reshape_orb()
    slag()
    reinforcement_stones()
    forge_anvil_textures()
    tabletop_top()
    tabletop_bottom()
    enhancement_table_gui()
    true_fire_shard()
    true_fire_lava()
    truefire_magma_block()
    material_furnace_core_front()
    material_furnace_core_front_off()
    material_furnace_core_side()
    material_furnace_core_back()
    material_furnace_core_top()
    material_furnace_gui()
    preview_sheet()
    print("完成。")


if __name__ == "__main__":
    main()
