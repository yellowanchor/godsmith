# -*- coding: utf-8 -*-
"""
「装备锻造台」贴图入口（薄封装）。

历史：这里原来有一套自己的 `anvil_top/side/bottom` 画法（2×2 块状颗粒 + 亮带），
和 `gen_textures.py` 里的版本各写一份，谁后跑谁覆盖谁 —— 就是「脚本与产物漂移」的经典形态。
2026-12-06 起唯一的实现是 `gen_textures.forge_anvil_textures()`（它按模型的三条 UV 横带设计：
y3..6 顶板边缘 / y6..12 砧腰 / y12..16 底座），这里只做转发，保证两个入口产出完全一致。
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

import gen_textures as gt  # noqa: E402


def main():
    gt.forge_anvil_textures()
    print("wrote forge_anvil_top / _side / _bottom （由 gen_textures.forge_anvil_textures 生成）")


if __name__ == "__main__":
    main()
