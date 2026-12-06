"""
传说材料（12 种）的锭贴图生成器 —— 2026-12-06 日程第 4 条。

【为什么单独一个文件，而不是往 tools/gen_textures.py 里加】
`gen_textures.py` 归美术会话（见 docs/协作约定.md §二）。这个脚本只**读取**它导出的
`INGOT_ROWS` / `_shade()` / `from_rows()` / `save()`，一行都不改它 ——
所以两边谁跑都不会覆盖对方，也不会因为美术调整基础锭形时把我们这 12 张图弄丢。

【配色规则：山铜金 + 催化剂色 按 0.55 混合】
传说分支的设定是「山铜 + 催化剂分化」，贴图也照这个逻辑走：
所有传说锭都是同一种「暖金底 + 催化剂染色」，所以玩家一眼能看出它们同族，
又能靠色相分辨是哪一条分支（紫=星穹、橙红=焚天、青=渊冥、红=雷殛…）。
12 种颜色两两之间做了最小距离校验，避免「两块几乎一样的锭」。

跑法：`python tools/gen_legendary_materials.py`
产出：12 张 assets/godsmith/textures/item/<id>.png + build/preview/legendary_ingots.png
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

from PIL import Image                                    # noqa: E402  (Pillow，工程已有的依赖)

import gen_textures as gt                                 # noqa: E402  只借用基础锭形与存图函数

# 山铜金：传说锭的统一底色（与 orichalcum_ingot 的 (224,184,74) 同族）
ORICHALCUM_GOLD = (224, 184, 74)

# id -> (催化剂名, 锭的最终主色)。顺序 = 创造栏顺序 = docs/内容清单.md 二·B3 的编号。
#
# 【为什么这里直接写最终色，而不是「山铜金 + 催化剂色混合」】
# 第一版就是按 0.55 混合算的，结果 7~12 号全是灰金属（钛/铬/钨/锇/铂本身就近灰），
# 混完山铜金后两两色距只有 8.3 —— 在背包里看起来就是同一块锭。
# 改成手工挑色：前 6 种跟着催化剂色相走（紫／橙／青／红／天蓝／暗紫），
# 后 6 种按真实金属的「冷灰到近白」拉开亮度，保证 12 块两两可辨。
LEGENDARY_TINTS = [
    ("astral_ingot", "紫水晶碎片", (156, 132, 214)),
    ("pyric_ingot", "烈焰粉", (232, 128, 52)),
    ("abyssal_ingot", "海晶灯结晶", (72, 190, 176)),
    ("fulgur_ingot", "红石", (208, 62, 66)),
    ("chrono_ingot", "回响碎片", (96, 178, 206)),
    ("terrene_ingot", "黑曜石", (96, 78, 120)),
    ("titansteel_ingot", "钛锭", (196, 188, 152)),
    ("stainless_ingot", "铬锭", (146, 166, 190)),
    ("crucible_steel_ingot", "钨锭", (150, 132, 104)),
    ("osmiridium_ingot", "锇锭", (108, 132, 158)),
    ("cobalt_chrome_ingot", "钴锭", (74, 102, 206)),
    ("platiniridium_ingot", "铂锭", (226, 222, 206)),
]

# 两两最小色距（RGB 欧氏距离）。低于这个值就报警，说明两块锭远看一样。
MIN_DISTANCE = 34.0


def mix(a, b, t):
    """按 t 混合两个 RGB，结果夹在 0-255。"""
    return tuple(max(0, min(255, int(round(a[i] * (1 - t) + b[i] * t)))) for i in range(3))


def palette_for(base):
    """
    锭形用 5 个色阶，和 gen_textures.material_items() 完全一致：
    # 最暗描边 0.55 / o 主色 / g 亮 1.18 / W 高光 1.30 / d 暗 0.72。
    单图正好 5 色 + 透明，符合 docs/贴图规范.md 的「4-6 色」。
    """
    return {
        ".": (0, 0, 0, 0),
        "#": gt._shade(base, 0.55),
        "o": base + (255,),
        "g": gt._shade(base, 1.18),
        "W": gt._shade(base, 1.30),
        "d": gt._shade(base, 0.72),
    }


def detailed_rows(rows):
    """
    把 gen_textures 的 3 色锭形（o / W / #）细化成 5 色网格。

    【为什么必须细化】`gen_textures.INGOT_ROWS` 只用了三个不透明字符，直出就只有 3 色；
    `docs/贴图规范.md` 要求单图 4-6 色，而审计脚本（tools/report_art_assets.py）
    把「色数==3」直接判成 P2（现存 13 张扩展金属锭就卡在这条）。
    这里按**边缘相邻**规则补两个中间色，不手画像素、换任何主色都自动成立：

      * ``W`` 与 ``o`` 相邻的那一圈 → ``g``（顶脊过渡，比高光暗、比主色亮）
      * ``o`` 与 ``#`` 相邻的那一圈 → ``d``（底部/右侧的暗过渡，替代硬描边）

    判定只读原始网格（先整体算完再返回），不会出现「先改的像素影响后改的像素」的抖动。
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
    return ["".join(row) for row in out]


def main():
    rows = detailed_rows(gt.INGOT_ROWS)
    bases = {}
    for material_id, _catalyst_name, tint in LEGENDARY_TINTS:
        base = tint
        bases[material_id] = base
        img = gt.new_image()
        gt.from_rows(img, rows, palette_for(base))
        colors = {px for px in img.getdata() if px[3] > 0}
        # 自己的验收：4-6 色（规范）+ 无半透明像素。写死在脚本里，避免以后有人改色阶又退回 3 色。
        assert 4 <= len(colors) <= 6, f"{material_id} 色数 {len(colors)} 不在 4-6 之间"
        assert all(px[3] == 255 for px in colors), f"{material_id} 出现半透明像素"
        gt.save(img, f"item/{material_id}.png")
    print(f"  锭形 {len(rows)} 行，5 色阶（W/g/o/d/#），12 张全部 4-6 色")

    # 色距校验：两块锭的颜色太接近，玩家在背包里就分不出来
    ids = list(bases)
    worst = (999.0, "", "")
    for i, a in enumerate(ids):
        for b in ids[i + 1:]:
            d = sum((bases[a][k] - bases[b][k]) ** 2 for k in range(3)) ** 0.5
            if d < worst[0]:
                worst = (d, a, b)
    print(f"  closest pair: {worst[1]} vs {worst[2]} = {worst[0]:.1f}")
    if worst[0] < MIN_DISTANCE:
        print(f"  [警告] 最小色距低于 {MIN_DISTANCE}，这两块锭在背包里会看着一样")
    else:
        print("  配色检查：12 种两两可分")

    # 预览图：4 列 × 3 行，8 倍放大（和 material_items 的预览同一个尺度）
    scale, cols = 8, 4
    cell = 16 * scale
    rows = (len(LEGENDARY_TINTS) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell, rows * cell), (26, 26, 30, 255))
    for index, (material_id, _n, _t) in enumerate(LEGENDARY_TINTS):
        icon = Image.open(gt.ASSETS / f"item/{material_id}.png").convert("RGBA")
        sheet.paste(icon.resize((cell, cell), Image.NEAREST),
                    ((index % cols) * cell, (index // cols) * cell))
    preview = ROOT / "build/preview/legendary_ingots.png"
    preview.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(preview)
    print(f"  + {preview.relative_to(ROOT)}")
    print("完成。")


if __name__ == "__main__":
    main()


