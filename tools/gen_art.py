"""
【已停用】神匠第二阶段贴图旧脚本。

`item/affix_template`、`item/protection_charm`、`block/tabletop_top`、`block/tabletop_bottom`
现在全部由 `tools/gen_textures.py` 生成（含 UI 用的强化台三面）。保留这个文件只是为了让
「历史提交里的路径」还能对上，**不要再运行它**：它画的是旧版像素，跑一次就会把
gen_textures 的新版覆盖回去（同一个文件两处生成 = 谁后跑谁赢，这是踩过的坑）。

要改这几张贴图：改 `tools/gen_textures.py` 里对应的函数，然后
`python tools/gen_textures.py`。
"""


def main() -> None:
    print("gen_art.py 已停用：贴图请用 python tools/gen_textures.py")


if __name__ == "__main__":
    main()
