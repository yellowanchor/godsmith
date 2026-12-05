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

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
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


def affix_template():
    """锻造模板：深色金属板 + 金色描边 + 青色符文。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    plate, plate_dark = (74, 82, 92, 255), (44, 50, 58, 255)
    gold, gold_dark = (214, 176, 74, 255), (150, 118, 40, 255)
    rune = (108, 224, 236, 255)

    d.rounded_rectangle([1, 1, 14, 14], radius=2, fill=plate, outline=gold)
    d.line([(2, 13), (13, 13)], fill=gold_dark)
    d.line([(13, 2), (13, 13)], fill=gold_dark)
    # 中间符文：一个小十字 + 上下点
    d.line([(7, 4), (7, 11)], fill=rune)
    d.line([(4, 7), (11, 7)], fill=rune)
    d.rectangle([6, 3, 8, 4], fill=plate_dark)
    d.rectangle([6, 11, 8, 12], fill=plate_dark)
    save(img, "item/affix_template.png")


def protection_charm():
    """保护护符：青铜圆牌 + 青色宝石 + 短链子，读起来像「护身符」。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    bronze = (196, 132, 62)
    bronze_dark = (120, 74, 30)
    bronze_light = (246, 200, 128)
    gem = (96, 224, 236)
    gem_dark = (36, 150, 176)
    gem_light = (198, 250, 255)

    # 圆牌：8x8 的圆角方块
    d.rectangle([4, 6, 11, 13], fill=bronze)
    for x, y in ((3, 7), (3, 8), (3, 9), (3, 10), (3, 11), (3, 12),
                 (12, 7), (12, 8), (12, 9), (12, 10), (12, 11), (12, 12),
                 (4, 5), (5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (11, 5),
                 (4, 14), (5, 14), (6, 14), (7, 14), (8, 14), (9, 14), (10, 14), (11, 14)):
        d.point([(x, y)], fill=bronze)
    # 左上受光
    d.line([(4, 6), (6, 6), (4, 8)], fill=bronze_light)
    d.line([(11, 13), (9, 13), (11, 11)], fill=bronze_dark)
    # 中央宝石
    d.rectangle([7, 8, 9, 11], fill=gem)
    d.point([(8, 8), (7, 8)], fill=gem_light)
    d.point([(8, 11), (9, 11)], fill=gem_dark)
    # 顶上的挂环
    d.point([(7, 3), (8, 3), (7, 4), (8, 4)], fill=bronze_dark)
    save(img, "item/protection_charm.png")


def enhancement_table_top():
    """强化台顶面：深色石面 + 金属环 + 中央青色符文。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    stone, stone_dark, stone_light = (92, 96, 104, 255), (64, 68, 76, 255), (124, 130, 140, 255)
    metal, metal_dark = (156, 160, 168, 255), (104, 108, 116, 255)
    rune = (96, 216, 232, 255)

    d.rectangle([0, 0, 15, 15], fill=stone)
    # 石面噪点（左右上下对称，避免看起来脏）
    for x, y in [(2, 3), (5, 2), (11, 4), (13, 8), (3, 11), (9, 13), (6, 9), (10, 10)]:
        d.point([(x, y)], fill=stone_dark)
        d.point([(15 - x, y)], fill=stone_dark)
    # 外框金属
    d.rectangle([0, 0, 15, 15], outline=metal, width=1)
    d.line([(1, 15), (14, 15)], fill=metal_dark)
    d.line([(15, 1), (15, 14)], fill=metal_dark)
    # 中央符文环
    d.rectangle([4, 4, 11, 11], outline=metal, width=1)
    d.line([(7, 5), (7, 10)], fill=rune)
    d.line([(5, 8), (10, 8)], fill=rune)
    save(img, "block/enhancement_table_top.png")

    # ---------- 台面（薄石台）的顶面：打磨石板，只做轻微颗粒与倒角 ----------
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    base = (172, 172, 184, 255)
    dark = (140, 140, 152, 255)
    darker = (112, 112, 124, 255)
    light = (196, 196, 208, 255)
    d.rectangle([0, 0, 15, 15], fill=base)
    # 稀疏单像素颗粒（固定种子），只用来打破纯色，不形成块状图案
    rng = random.Random(11)
    for _ in range(14):
        x, y = rng.randrange(2, 14), rng.randrange(2, 14)
        d.point([(x, y)], fill=rng.choice([light, dark]))
    # 倒角：上/左受光，下/右压暗
    d.line([(0, 0), (15, 0)], fill=light)
    d.line([(0, 0), (0, 15)], fill=light)
    d.line([(0, 15), (15, 15)], fill=darker)
    d.line([(15, 0), (15, 15)], fill=darker)
    # 外圈 1px 深色描边，让方块边界清楚
    d.rectangle([0, 0, 15, 15], outline=darker)
    save(img, "block/tabletop_top.png")


def enhancement_table_side():
    """强化台侧面：石砖 + 中部金属带。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    stone, stone_dark, stone_light = (92, 96, 104, 255), (64, 68, 76, 255), (124, 130, 140, 255)
    metal, metal_dark = (156, 160, 168, 255), (104, 108, 116, 255)

    d.rectangle([0, 0, 15, 15], fill=stone)
    # 砖缝
    d.line([(0, 5), (15, 5)], fill=stone_dark)
    d.line([(0, 10), (15, 10)], fill=stone_dark)
    d.line([(7, 0), (7, 5)], fill=stone_dark)
    d.line([(4, 5), (4, 10)], fill=stone_dark)
    d.line([(11, 10), (11, 15)], fill=stone_dark)
    # 顶部受光、底部压暗
    d.line([(0, 0), (15, 0)], fill=stone_light)
    d.line([(0, 15), (15, 15)], fill=stone_dark)
    # 中部金属带
    d.rectangle([0, 6, 15, 8], fill=metal)
    d.line([(0, 8), (15, 8)], fill=metal_dark)
    save(img, "block/enhancement_table_side.png")


def enhancement_table_bottom():
    """强化台底面：纯深色石面。"""
    img = new_image()
    d = ImageDraw.Draw(img)
    stone, stone_dark = (78, 82, 90, 255), (54, 58, 66, 255)
    d.rectangle([0, 0, 15, 15], fill=stone)
    for x, y in [(3, 3), (8, 5), (12, 9), (5, 12), (10, 12)]:
        d.point([(x, y)], fill=stone_dark)
    d.rectangle([0, 0, 15, 15], outline=stone_dark)
    save(img, "block/enhancement_table_bottom.png")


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


def preview_sheet():
    """
    把生成好的贴图放大拼成一张预览图，方便肉眼检查。
    只写到 build/preview 下（已被 .gitignore 忽略），不会进 jar。
    """
    files = [
        "block/tabletop_top.png",
        "item/forging_hammer.png",
        "item/affix_template.png",
        "block/enhancement_table_top.png",
        "block/enhancement_table_side.png",
        "block/enhancement_table_bottom.png",
    ]
    scale, pad = 8, 8
    cell = 16 * scale + pad * 2
    sheet = Image.new("RGBA", (cell * len(files), cell), (32, 34, 38, 255))
    for i, rel in enumerate(files):
        if not (ASSETS / rel).exists():
            continue  # 已下线的贴图不参与预览
        tile = Image.open(ASSETS / rel).convert("RGBA").resize((16 * scale, 16 * scale), Image.NEAREST)
        sheet.alpha_composite(tile, (i * cell + pad, pad))
    out = ROOT / "build" / "preview"
    out.mkdir(parents=True, exist_ok=True)
    sheet.save(out / "items_sheet.png")

    gui_path = ASSETS / "gui/container/enhancement_table.png"
    if gui_path.exists():  # 强化台改交互后已经不需要 GUI 贴图
        gui = Image.open(gui_path).convert("RGBA")
        gui.resize((gui.width * 2, gui.height * 2), Image.NEAREST).save(out / "gui.png")
    print(f"  + {out / 'items_sheet.png'}")


def main():
    print("生成神匠占位贴图……")
    reinforcement_stone()
    forging_hammer()
    affix_template()
    protection_charm()
    enhancement_table_top()
    enhancement_table_side()
    enhancement_table_bottom()
    enhancement_table_gui()
    preview_sheet()
    print("完成。")


if __name__ == "__main__":
    main()
