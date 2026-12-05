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


def tabletop_top():
    """台面：外圈打磨石 + 内凹工作区 + 四角铁钉。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], fill=STONE_MID)
    d.rectangle([1, 1, 14, 14], fill=STONE)
    # 内凹工作区
    d.rectangle([3, 3, 12, 12], fill=STONE_DK)
    d.line([(3, 3), (12, 3)], fill=STONE_DEEP)
    d.line([(3, 3), (3, 12)], fill=STONE_DEEP)
    d.line([(3, 12), (12, 12)], fill=STONE_MID)
    # 凿痕：几道 1px 亮/暗线，暗示这块是被锤过的
    d.line([(5, 6), (9, 6)], fill=STONE)
    d.line([(6, 7), (8, 7)], fill=STONE_DEEP)
    d.line([(5, 9), (8, 9)], fill=STONE)
    d.point([(10, 8)], fill=STONE_DEEP)
    # 外圈受光/压暗
    d.line([(0, 0), (15, 0)], fill=STONE_HI)
    d.line([(0, 0), (0, 15)], fill=STONE_HI)
    d.line([(0, 15), (15, 15)], fill=STONE_DEEP)
    d.line([(15, 0), (15, 15)], fill=STONE_DEEP)
    # 四角铁钉
    for (x, y) in [(1, 1), (14, 1), (1, 14), (14, 14)]:
        d.point([(x, y)], fill=STONE_HI)
    return img


def tabletop_side():
    """台面侧边：方块高 8 像素，模型只取贴图上半部分。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], fill=STONE_DK)
    d.line([(0, 0), (15, 0)], fill=STONE_HI)
    d.line([(0, 1), (15, 1)], fill=STONE)
    # 石缝
    for x in (4, 9, 13):
        d.line([(x, 2), (x, 5)], fill=STONE_DEEP)
    d.line([(0, 2), (15, 2)], fill=STONE_MID)
    d.line([(0, 5), (15, 5)], fill=STONE_DEEP)
    d.rectangle([0, 6, 15, 7], fill=STONE_DEEP)
    return img


def tabletop_bottom():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], fill=STONE_DEEP)
    for (x, y) in [(4, 4), (11, 5), (6, 11), (12, 11), (3, 8)]:
        d.point([(x, y)], fill=STONE_DK)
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
