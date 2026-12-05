"""
神匠（Godsmith）第二阶段贴图：模板 / 护符 / 强化台。

设计约束（docs/贴图规范.md）：
  16x16、4~6 色、光源在左上、无抗锯齿、无纯黑描边、无半透明像素。
模板造型参照原版锻造模板（斜放的薄石板 + 青色嵌纹）。
"""
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/godsmith/textures"
PREVIEW = ROOT / "build/preview"

# 固定调色板
STONE_HI = (186, 186, 198, 255)
STONE = (160, 160, 172, 255)
STONE_MID = (132, 132, 144, 255)
STONE_DK = (104, 104, 116, 255)
STONE_DEEP = (78, 78, 90, 255)
RUN_HI = (150, 245, 246, 255)
RUN = (79, 224, 224, 255)
RUN_DK = (32, 138, 150, 255)
GOLD_HI = (242, 214, 140, 255)
GOLD = (216, 174, 60, 255)
GOLD_DK = (150, 110, 24, 255)


def bevel_polygon(d, pts, fill, hi, dk):
    """画一个多边形并沿边做左上亮、右下暗的倒角。"""
    d.polygon(pts, fill=fill)
    n = len(pts)
    for i in range(n):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % n]
        going_right = x2 > x1
        going_down = y2 > y1
        color = hi if (going_right and not going_down) or (going_down and x2 <= x1) else dk
        d.line([(x1, y1), (x2, y2)], fill=color)


def affix_template():
    """斜放的薄石板 + 青色锤形嵌纹，构图参照原版锻造模板。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # 石板：上窄下宽，整体向右下倾斜
    body = [(6, 1), (13, 3), (13, 11), (5, 14)]
    d.polygon(body, fill=STONE)
    # 左上受光边
    d.line([(6, 1), (13, 3)], fill=STONE_HI)
    d.line([(6, 1), (5, 14)], fill=STONE_HI)
    # 右侧厚度与底部阴影
    d.polygon([(13, 3), (14, 4), (14, 12), (13, 11)], fill=STONE_DK)
    d.line([(5, 14), (13, 11)], fill=STONE_MID)
    d.polygon([(5, 14), (13, 11), (14, 12), (6, 15)], fill=STONE_DEEP)

    # 嵌纹：锤子（横头 3px 高 + 1px 竖柄），外面一圈暗色蚀刻槽
    for y in (5, 6, 7):
        for x in range(6, 12):
            d.point([(x, y)], fill=RUN_DK if y == 7 else RUN)
    d.line([(6, 5), (11, 5)], fill=RUN_HI)
    d.point([(6, 5)], fill=RUN_HI)
    # 锤头两端压暗
    d.point([(11, 6)], fill=RUN_DK)
    d.point([(11, 7)], fill=RUN_DK)
    # 竖柄
    for y in range(8, 13):
        d.point([(8, y)], fill=RUN)
        d.point([(9, y)], fill=RUN_DK)
    d.point([(7, 12)], fill=RUN_DK)
    # 匠人印记
    d.point([(10, 10)], fill=GOLD)
    d.point([(11, 10)], fill=GOLD_DK)
    return img


def protection_charm():
    """护符：金环圆盘 + 中央青宝石 + 顶部挂环（圆形在小尺寸下比盾牌更易辨识）。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # 挂环
    d.rectangle([7, 0, 8, 1], fill=GOLD)
    d.point([(7, 0)], fill=GOLD_HI)
    d.point([(8, 1)], fill=GOLD_DK)

    # 圆盘外环：逐行给出左右边界（半径 5.6，圆心 (7.5, 8.5)）
    rows = {3: (7, 8), 4: (5, 10), 5: (4, 11), 6: (3, 12), 7: (3, 12),
            8: (3, 12), 9: (3, 12), 10: (4, 11), 11: (5, 10), 12: (6, 9)}
    for y, (x0, x1) in rows.items():
        d.line([(x0, y), (x1, y)], fill=GOLD)
    # 环的厚度：内圈留 1px 金边
    for y, (x0, x1) in rows.items():
        if x1 - x0 >= 4:
            d.line([(x0 + 1, y), (x1 - 1, y)], fill=STONE_DEEP)

    # 受光（左上）与压暗（右下）
    d.line([(5, 4), (10, 4)], fill=GOLD_HI)
    d.line([(4, 5), (4, 9)], fill=GOLD_HI)
    d.point([(11, 10)], fill=GOLD_DK)
    d.point([(10, 11)], fill=GOLD_DK)
    d.point([(9, 12)], fill=GOLD_DK)

    # 中央宝石：菱形
    d.rectangle([7, 6, 8, 7], fill=RUN)
    d.point([(7, 6)], fill=RUN_HI)
    d.point([(8, 7)], fill=RUN_DK)
    d.point([(7, 8)], fill=RUN)
    d.point([(7, 7)], fill=RUN_HI)
    return img


# 原版风格石头：只有 4 阶灰，靠 2x2 的块状深浅做出颗粒感
V0 = (140, 140, 140, 255)
V1 = (122, 122, 122, 255)
V2 = (104, 104, 104, 255)
V3 = (86, 86, 86, 255)


def blotch(d, x0, y0, x1, y1, tones, seed):
    """按 2x2 的块随机铺色，模仿原版方块「块状颗粒」而不是细腻噪声。"""
    import random
    rng = random.Random(seed)
    for y in range(y0, y1, 2):
        for x in range(x0, x1, 2):
            tone = rng.choice(tones)
            d.rectangle([x, y, min(x + 1, x1), min(y + 1, y1)], fill=tone)


def tabletop_top():
    """台面：原版风格的石质台面，外圈金属框 + 四角金铆钉（参照切石机顶部）。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # 外圈金属框
    d.rectangle([0, 0, 15, 15], fill=V2)
    d.line([(0, 0), (15, 0)], fill=V1)
    d.line([(0, 0), (0, 15)], fill=V1)
    d.line([(0, 15), (15, 15)], fill=V2)
    # 台面石芯
    d.rectangle([2, 2, 13, 13], fill=V1)
    blotch(d, 2, 2, 14, 14, [V1, V2, V0], seed=3)
    # 台面边缘压暗，形成凹陷感
    d.rectangle([2, 2, 13, 13], outline=V2)
    d.line([(3, 3), (12, 3)], fill=V2)
    # 四角金铆钉
    for (x, y) in [(1, 1), (13, 1), (1, 13), (13, 13)]:
        d.rectangle([x, y, x + 1, y + 1], fill=GOLD)
        d.point([(x, y)], fill=GOLD_HI)
        d.point([(x + 1, y + 1)], fill=GOLD_DK)
    return img


def tabletop_side():
    """侧面：方块只有 8px 高，模型只取这张图上半 8 行，所以细节全挤在顶部。

    结构（自上而下）：亮边 → 石体（块状颗粒 + 竖石缝）→ 铁腰线（亮/暗）→ 底座深石
    """
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # 底座先整块铺深石，保证 8px 以下不会出现透明
    blotch(d, 0, 0, 16, 16, [V2, V3, V1], seed=23)

    # 1) 台面亮边（顶部 1px）
    d.line([(0, 0), (15, 0)], fill=V0)
    d.line([(0, 1), (15, 1)], fill=V1)

    # 2) 台面下方石体：2 行块状颗粒（2x2 块，固定模式避免随机成噪点）
    for y in (2, 3):
        for x in range(0, 16, 2):
            tone = [V1, V2, V1, V3][((x // 2) + y) % 4]
            d.rectangle([x, y, x + 1, y], fill=tone)

    # 3) 竖石缝：三道固定位置，读起来像石砌
    for x in (4, 9, 14):
        d.line([(x, 2), (x, 3)], fill=V3)

    # 4) 铁腰线：亮线 + 暗线，把台面与底座分开
    d.line([(0, 4), (15, 4)], fill=V1)
    d.line([(0, 5), (15, 5)], fill=V3)
    for x in (2, 7, 12):
        d.point([(x, 4)], fill=GOLD_DK)

    # 5) 底座两行深石 + 底部再压暗
    for y in (6, 7):
        for x in range(0, 16, 2):
            tone = [V2, V3, V3, V2][((x // 2) + y) % 4]
            d.rectangle([x, y, x + 1, y], fill=tone)
    d.line([(0, 8), (15, 8)], fill=V3)

    # 6) 左右收边，避免与相邻方块糊在一起
    d.line([(0, 0), (0, 7)], fill=V2)
    d.line([(15, 0), (15, 7)], fill=V3)
    return img


def tabletop_bottom():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], fill=V2)
    blotch(d, 0, 0, 16, 16, [V2, V1, V3], seed=17)
    return img


def preview(items):
    sheet = Image.new("RGBA", (len(items) * 18 + 2, 20), (30, 30, 36, 255))
    for i, (_, img) in enumerate(items):
        sheet.alpha_composite(img, (2 + i * 18, 2))
    PREVIEW.mkdir(parents=True, exist_ok=True)
    sheet.resize((sheet.width * 14, sheet.height * 14), Image.NEAREST).save(PREVIEW / "art_sheet_big.png")


if __name__ == "__main__":
    arts = [
        ("item/affix_template", affix_template()),
        ("item/protection_charm", protection_charm()),
        ("block/tabletop_top", tabletop_top()),
        ("block/enhancement_table_side", tabletop_side()),
        ("block/enhancement_table_bottom", tabletop_bottom()),
    ]
    for rel, img in arts:
        out = TEX / f"{rel}.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        img.save(out)
        print("wrote", out)
    preview(arts)
    print("preview ->", PREVIEW / "art_sheet_big.png")
