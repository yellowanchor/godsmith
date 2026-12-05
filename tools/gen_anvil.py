"""铁砧造型「装备锻造台」的贴图：顶面 / 侧面 / 底面。

风格要求：原版块状颗粒，不用细腻噪点；主色是锻铁的深灰，砧面更亮，砧腰更暗。
"""
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/godsmith/textures/block"

# 铁砧配色：比石台更冷、更暗，靠高光区分出「被打磨过的砧面」
IRON_HI = (176, 180, 190, 255)
IRON = (140, 144, 154, 255)
IRON_MID = (112, 116, 126, 255)
IRON_DK = (84, 88, 98, 255)
IRON_DEEP = (60, 64, 72, 255)


def blotch(d, x0, y0, x1, y1, tones, seed):
    """2×2 块状颗粒：模仿原版石/铁方块那种粗颗粒。"""
    rng = random.Random(seed)
    for y in range(y0, y1, 2):
        for x in range(x0, x1, 2):
            d.rectangle([x, y, min(x + 1, x1), min(y + 1, y1)], fill=rng.choice(tones))


def anvil_top():
    """砧面：中间一条被打亮的工作带，两侧略暗，四角有固定铆钉。"""
    img = Image.new("RGBA", (16, 16), IRON)
    d = ImageDraw.Draw(img)
    blotch(d, 0, 0, 16, 16, [IRON, IRON_MID, IRON_HI], 3)
    # 打磨过的砧面（水平亮带）
    d.rectangle([1, 6, 14, 9], fill=IRON_HI)
    blotch(d, 1, 6, 15, 10, [IRON_HI, IRON], 5)
    # 边缘压暗，做出厚度
    d.line([(0, 0), (15, 0)], fill=IRON_DK)
    d.line([(0, 15), (15, 15)], fill=IRON_DEEP)
    d.line([(0, 0), (0, 15)], fill=IRON_DK)
    d.line([(15, 0), (15, 15)], fill=IRON_DEEP)
    # 四角铆钉
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        d.point([(x, y)], fill=IRON_HI)
        d.point([(x + 1, y + 1)], fill=IRON_DEEP)
    return img


def anvil_side():
    """侧面：上沿亮（砧面）、腰部内收（暗）、底座横带。"""
    img = Image.new("RGBA", (16, 16), IRON)
    d = ImageDraw.Draw(img)
    blotch(d, 0, 0, 16, 16, [IRON, IRON_MID, IRON_DK], 11)
    # 上沿 = 砧面厚度
    d.rectangle([0, 0, 15, 2], fill=IRON_HI)
    d.line([(0, 3), (15, 3)], fill=IRON_DEEP)
    # 腰部收进去
    d.rectangle([3, 4, 12, 9], fill=IRON_MID)
    d.line([(3, 4), (12, 4)], fill=IRON_HI)
    d.line([(3, 9), (12, 9)], fill=IRON_DEEP)
    # 底座
    d.rectangle([0, 10, 15, 15], fill=IRON_DK)
    blotch(d, 0, 10, 16, 16, [IRON_DK, IRON_MID, IRON_DEEP], 13)
    d.line([(0, 10), (15, 10)], fill=IRON_HI)
    return img


def anvil_bottom():
    img = Image.new("RGBA", (16, 16), IRON_DK)
    d = ImageDraw.Draw(img)
    blotch(d, 0, 0, 16, 16, [IRON_DK, IRON_DEEP, IRON_MID], 17)
    d.rectangle([0, 0, 15, 15], outline=IRON_DEEP)
    return img


def main():
    TEX.mkdir(parents=True, exist_ok=True)
    for name, img in (("forge_anvil_top.png", anvil_top()),
                      ("forge_anvil_side.png", anvil_side()),
                      ("forge_anvil_bottom.png", anvil_bottom())):
        img.save(TEX / name)
        print("wrote", TEX / name)


main()
