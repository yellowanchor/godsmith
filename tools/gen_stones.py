# -*- coding: utf-8 -*-
"""
「强化石」五档贴图入口（薄封装 + 预览）。

历史：这个脚本原来只把图写到 `build/preview/stones/`，assets 里的五张 `stone_*.png` 是
从预览里手工拷过去的 —— 也就是「脚本复现不了已定稿的图」，违反了 `docs/贴图规范.md` §5.1。
2026-12-06 起重画逻辑搬进 `gen_textures.reinforcement_stone()`（唯一实现，直接写 assets），
这里只负责：①调它生成正式产物 ②在 build/preview/stones/ 出一张放大对照图方便看。

五档的差异不再是「只换颜色」，而是每档多一道工艺（见 gen_textures.REINFORCEMENT_TIERS 注释）。
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

import gen_textures as gt  # noqa: E402

OUT = ROOT / "build/preview/stones"
TEX = ROOT / "src/main/resources/assets/godsmith/textures/item"


def sheet(scale: int = 10, gap: int = 8) -> Image.Image:
    cell = 16 * scale
    ids = [t[0] for t in gt.REINFORCEMENT_TIERS]
    canvas = Image.new("RGBA", (len(ids) * (cell + gap) + gap, cell + 2 * gap), (26, 26, 30, 255))
    for i, name in enumerate(ids):
        img = Image.open(TEX / f"{name}.png").convert("RGBA")
        tile = img.resize((cell, cell), Image.NEAREST)
        canvas.paste(tile, (gap + i * (cell + gap), gap), tile)
    return canvas


def main():
    gt.reinforcement_stones()          # 正式产物直接写进 assets
    OUT.mkdir(parents=True, exist_ok=True)
    sheet(10).save(OUT / "stones_sheet.png")
    sheet(24).save(OUT / "stones_sheet_big.png")
    print("wrote", OUT / "stones_sheet.png")
    for tier, *_ in gt.REINFORCEMENT_TIERS:
        print(" ", tier)


if __name__ == "__main__":
    main()
