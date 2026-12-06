"""
传说材料（12 种）的锭贴图生成器 —— 2026-12-06 日程第 4 条。

【为什么单独一个文件，而不是往 tools/gen_textures.py 里加】
`gen_textures.py` 归美术会话（见 docs/协作约定.md §二）。这个脚本只**读取**它导出的
`INGOT_ROWS` / `_shade()` / `from_rows()` / `save_animated()`，不改它 ——
所以两边谁跑都不会覆盖对方，也不会因为美术调整基础锭形时把我们这 12 张图弄丢。

【配色规则：山铜金族底 + 催化剂染色】
传说分支的设定是「山铜 + 催化剂分化」，贴图也照这个逻辑走：
所有传说锭都是同一种「暖金底 + 催化剂染色」，玩家一眼能看出它们同族，
又能靠色相分辨是哪一条分支（紫=星穹、橙红=焚天、青=渊冥、红=雷殛…）。
12 种颜色两两之间做了最小距离校验，避免「两块几乎一样的锭」。

【动效规则：每个锭一个专属「能量形态」】
光靠配色区分 12 块锭不够 —— 背包里都是 16x16 的小图，色差很容易被忽略。
所以每块锭都叠一层 12 帧循环动效，动效的**形态**对应它的材料特性：

    星穹=星点轮流闪 / 焚天=余烬上浮 / 渊冥=横向幽光带 / 雷殛=细碎电弧跳
    刹那=斜向时间流 / 山岳=岩层底部呼吸 / 泰坦钢=竖向冷钢扫光
    不锈=快速抛光反光 / 坩埚钢=暗红余温 / 锇铱=稀疏致密微闪
    钴铬=蓝白光泽流转 / 铂铱=白金缓慢流动

实现上只有 7 个「内核」（band_h / band_v / rise / twinkle / crackle / diag / pulse），
每个锭只是换内核 + 换参数 + 换高光色（见下面的 ANIM 表）。
**全部是确定性算式（帧号 f 与像素坐标的整数运算），不含 random**：
同一份脚本跑两遍必须得到逐字节相同的 PNG，否则 git 每次都会脏。

跑法：`python tools/gen_legendary_materials.py`
产出：12 张 assets/godsmith/textures/item/<id>.png（16x16 x 12 帧）+ 同名 .mcmeta
      + build/preview/legendary_ingots.png（静态对照）+ build/preview/legendary_ingots_anim.png（四帧胶片）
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

# 动效帧：12 帧 × frametime 3（每帧约 150ms，一轮约 1.8 秒）。
ANIM_FRAMES = 12
ANIM_FRAMETIME = 3

# id -> 动效规格（内核名、高光色、内核参数）。
#
# 只有 7 个内核，12 块锭靠「内核 + 参数 + 高光色」区分：
#   band_h  横向亮带沿 x 流动（period=绕一圈用的列数，width=带宽，speed=每帧走几列）
#   band_v  竖向亮带沿 y 流动（同上，方向换成上下）
#   rise    火星从底部往上冒（count=几粒，xs=固定列，span=上升总高）
#   twinkle 指定的几个点轮流亮（points=坐标列表，on=每点亮几帧）
#   crackle 细碎乱闪（mod/step 控制稀疏度，数字越大越稀）
#   diag    斜向亮线扫过（period/width/speed，x+y 方向）
#   pulse   指定区域整体呼吸（rows=从第几行往下算热点，on=每轮亮几帧）
ANIM = {
    # 紫水晶 → 星穹：三颗星点轮流闪，像夜空里的星座
    "astral_ingot": dict(kind="twinkle", accent=(240, 234, 255),
                         points=[(4, 5), (7, 3), (10, 5), (5, 8), (8, 6), (11, 8)], on=4),
    # 烈焰粉 → 焚天：两粒余烬从底部升起、循环
    "pyric_ingot": dict(kind="rise", accent=(255, 236, 170),
                        count=3, xs=[4, 8, 11], span=9),
    # 海晶灯结晶 → 渊冥：幽蓝光带横向流过，像深水里的磷光
    "abyssal_ingot": dict(kind="band_h", accent=(150, 246, 236),
                          period=14, width=2, speed=2),
    # 红石 → 雷殛：细碎电弧随机跳（确定性伪随机）
    "fulgur_ingot": dict(kind="crackle", accent=(255, 244, 214),
                         mod=21, step=11),
    # 回响碎片 → 刹那：斜向亮线扫过，像时间在锭上流动
    "chrono_ingot": dict(kind="diag", accent=(198, 232, 248),
                         period=18, width=2, speed=3),
    # 黑曜石 → 山岳：岩层底部呼吸，幅度小（沉稳）
    "terrene_ingot": dict(kind="pulse", accent=(170, 152, 200),
                          rows=9, on=4),
    # 钛锭 → 泰坦钢：竖向冷钢扫光（从下往上，缓慢）
    "titansteel_ingot": dict(kind="band_v", accent=(242, 238, 216),
                             period=12, width=2, speed=1),
    # 铬锭 → 不锈：快速抛光反光带（比泰坦钢快，方向横向）
    "stainless_ingot": dict(kind="band_h", accent=(234, 244, 252),
                            period=8, width=2, speed=3),
    # 钨锭 → 坩埚钢：暗红余温在锭身下缘脉动
    "crucible_steel_ingot": dict(kind="pulse", accent=(206, 98, 66),
                                 rows=10, on=5),
    # 锇锭 → 锇铱：极其稀疏的致密微闪（密度大、光少）
    "osmiridium_ingot": dict(kind="crackle", accent=(198, 216, 238),
                             mod=29, step=17),
    # 钴锭 → 钴铬：蓝白光泽横向流转
    "cobalt_chrome_ingot": dict(kind="band_h", accent=(152, 182, 255),
                                period=12, width=2, speed=2),
    # 铂锭 → 铂铱：白金缓慢流动（带最宽、最慢）
    "platiniridium_ingot": dict(kind="band_h", paint="d",
                                period=20, width=3, speed=1),
}


def mix(a, b, t):
    """按 t 混合两个 RGB，结果夹在 0-255。"""
    return tuple(max(0, min(255, int(round(a[i] * (1 - t) + b[i] * t)))) for i in range(3))


def palette_for(base, accent):
    """
    锭形用 5 个色阶，和 gen_textures.material_items() 完全一致：
    最暗描边 0.55 / o 主色 / d 暗 0.72 / g 亮 1.18 / W 高光 1.30；
    动效帧额外用 S = 该锭的专属高光（accent）。
    单帧正好 6 色 + 透明，符合 docs/贴图规范.md 的「4-6 色」。
    """
    return {
        ".": (0, 0, 0, 0),
        "#": gt._shade(base, 0.55),
        "o": base + (255,),
        "g": gt._shade(base, 1.18),
        "W": gt._shade(base, 1.30),
        "d": gt._shade(base, 0.72),
        "S": accent + (255,),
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
    gen_textures 里也有一份同名实现（美术会话的 material_items 用），
    两边刻意各留一份：谁的脚本都不 import 对方的私有函数，改坏了不会互相拖累。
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


# ------------------------------------------------------------------ 动效内核
# 每个内核收 (solid_cells, spec, f) 返回一组要涂成 S 的坐标。
# 约定：只点亮**本来就有像素**的格子（. 是透明，不能凭空长出一块光），
# 所以内核拿到的是 solid 集合，返回值再被调用方过滤一次。

def _kernel_band(cells, spec, f, axis):
    """沿 x（或 y）流动的亮带：带宽 width 格，每帧前进 speed 格，绕 period 循环。"""
    period = spec["period"]
    width = spec["width"]
    phase = (f * spec["speed"]) % period
    out = set()
    for (x, y) in cells:
        pos = x if axis == "x" else y
        if ((pos - phase) % period) < width:
            out.add((x, y))
    return out


def _kernel_rise(cells, spec, f):
    """火星从底部往上冒：第 k 粒在第 f 帧的高度 = (f + k*step) % span，落到实体格才点亮。"""
    span = spec["span"]
    out = set()
    for k, x in enumerate(spec["xs"]):
        # 每粒之间错开 span/count 帧，让它们看起来是先后升起
        offset = (f + k * (span // max(1, spec["count"]))) % span
        y = 13 - offset
        for (cx, cy) in cells:
            if cx == x and cy == y:
                out.add((cx, cy))
    return out


def _kernel_twinkle(cells, spec, f):
    """
    指定点轮流亮：第 k 个点在 ((f + k * step) % period) < on 的帧上亮。

    第一版把 period 写成「点数 x on」，结果 6 个点 x 4 帧 = 24 的周期比 12 帧还长，
    一整轮只有前几帧有点亮、后面全暗（预览图里几乎看不出在闪）。
    现在 period 与帧数同一量级（默认 12），step 控制相位差，星光才会真的转起来。
    """
    on = spec["on"]
    period = spec.get("period", ANIM_FRAMES)
    step = spec.get("step", 2)
    solid = set(cells)
    out = set()
    for k, point in enumerate(spec["points"]):
        if ((f + k * step) % period) < on and point in solid:
            out.add(point)
    return out


def _kernel_crackle(cells, spec, f):
    """细碎乱闪：用 (x*7 + y*11 + f*step) % mod == 0 选点，无 random，重跑一致。"""
    mod = spec["mod"]
    step = spec["step"]
    return {(x, y) for (x, y) in cells if (x * 7 + y * 11 + f * step) % mod == 0}


def _kernel_diag(cells, spec, f):
    """斜向亮线：按 x+y 的位置绕着扫，像时间从左上流到右下。"""
    period = spec["period"]
    width = spec["width"]
    phase = (f * spec["speed"]) % period
    return {(x, y) for (x, y) in cells if ((x + y - phase) % period) < width}


def _kernel_pulse(cells, spec, f):
    """指定行以下整体呼吸：每 period 帧亮 on 帧。"""
    on = spec["on"]
    period = ANIM_FRAMES
    if (f % period) >= on:
        return set()
    return {(x, y) for (x, y) in cells if y >= spec["rows"]}


_KERNELS = {
    "band_h": lambda cells, spec, f: _kernel_band(cells, spec, f, "x"),
    "band_v": lambda cells, spec, f: _kernel_band(cells, spec, f, "y"),
    "rise": _kernel_rise,
    "twinkle": _kernel_twinkle,
    "crackle": _kernel_crackle,
    "diag": _kernel_diag,
    "pulse": _kernel_pulse,
}


def solid_cells(rows):
    """所有不透明格子的坐标（字符不是 . 的都算）。"""
    return [(x, y) for y, row in enumerate(rows) for x, ch in enumerate(row) if ch != "."]


def frame_grid(rows, spec, f):
    """第 f 帧的字符网格：在细化过的静帧上，把内核选中的格子改成 S。"""
    cells = solid_cells(rows)
    lit = _KERNELS[spec["kind"]](cells, spec, f)
    paint = spec.get("paint", "S")     # 近白色的锭用 "#"（暗影扫过）才看得见
    grid = [list(row) for row in rows]
    for (x, y) in lit:
        grid[y][x] = paint
    return ["".join(row) for row in grid]


def main():
    rows = detailed_rows(gt.INGOT_ROWS)

    # 1) 静帧 + 12 帧动效，一次生成。静帧同时给预览用，也是动效第 0 帧的底。
    bases = {}
    for material_id, _catalyst_name, tint in LEGENDARY_TINTS:
        spec = ANIM[material_id]
        accent = spec.get("accent", (255, 255, 255))   # 用暗影扫过的锭没有高光色
        palette = palette_for(tint, accent)
        bases[material_id] = tint

        frames = []
        for f in range(ANIM_FRAMES):
            img = gt.new_image()
            gt.from_rows(img, frame_grid(rows, spec, f), palette)
            # 自己的验收：4-6 色（+ 高光 S 最多 6）且无半透明像素
            colors = {px for px in img.get_flattened_data() if px[3] > 0}
            assert 4 <= len(colors) <= 6, f"{material_id} 第 {f} 帧色数 {len(colors)} 不在 4-6 之间"
            assert all(px[3] == 255 for px in colors), f"{material_id} 第 {f} 帧出现半透明像素"
            frames.append(img)
        gt.save_animated(frames, f"item/{material_id}.png", ANIM_FRAMETIME)
    print(f"  锭形 {len(rows)} 行，5 色阶 + 1 专属高光，12 张 x {ANIM_FRAMES} 帧（{len(_KERNELS)} 种内核）")

    # 2) 色距校验：两块锭的颜色太接近，玩家在背包里就分不出来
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

    # 3) 预览一：静帧（4 列 x 3 行，8 倍放大，和 material_items 的预览同一个尺度）
    scale, cols = 8, 4
    cell = 16 * scale
    rows_n = (len(LEGENDARY_TINTS) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell, rows_n * cell), (26, 26, 30, 255))
    for index, (material_id, _n, _t) in enumerate(LEGENDARY_TINTS):
        icon = Image.open(gt.ASSETS / f"item/{material_id}.png").convert("RGBA")
        # 动效贴图是竖排 12 帧，预览只取第 0 帧
        icon = icon.crop((0, 0, 16, 16))
        sheet.paste(icon.resize((cell, cell), Image.NEAREST),
                    ((index % cols) * cell, (index // cols) * cell))
    preview = ROOT / "build/preview/legendary_ingots.png"
    preview.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(preview)
    print(f"  + {preview.relative_to(ROOT)}")

    # 4) 预览二：四帧胶片（每行一块锭，取第 0/3/6/9 帧），一眼看出动效形态
    film_scale, film_frames = 6, 4
    fcell = 16 * film_scale
    film = Image.new("RGBA", (film_frames * fcell, len(LEGENDARY_TINTS) * fcell), (26, 26, 30, 255))
    for row_index, (material_id, _n, _t) in enumerate(LEGENDARY_TINTS):
        atlas = Image.open(gt.ASSETS / f"item/{material_id}.png").convert("RGBA")
        for col_index in range(film_frames):
            frame_index = col_index * (ANIM_FRAMES // film_frames)   # 0/3/6/9 帧
            frame = atlas.crop((0, 16 * frame_index, 16, 16 * frame_index + 16))
            film.paste(frame.resize((fcell, fcell), Image.NEAREST),
                       (col_index * fcell, row_index * fcell))
    anim_preview = ROOT / "build/preview/legendary_ingots_anim.png"
    film.save(anim_preview)
    print(f"  + {anim_preview.relative_to(ROOT)}")
    print("完成。")


if __name__ == "__main__":
    main()
