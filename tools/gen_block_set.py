"""M2-B 方块体系生成器（批 1：obsidian 玄石 / truefire 真火石）。

设计原则（和 tools/gen_textures.py 一致）：
- 一切可脚本复现：贴图由调色板 + 程序化笔刷生成，blockstate/模型/战利品/标签/lang 由家族表生成；
- 每个家族只画 6 张底图（block / bricks / tiles / pillar_side / pillar_top / chiseled），
  台阶/楼梯/墙直接引用同一张底图的调色板，不给 72 个方块手画；
- 重跑幂等：生成的 JSON 与 PNG 内容固定（随机数按 (家族, 形状) 播种，不用全局 random）。

用法：
    python tools/gen_block_set.py            # 生成批 1
    python tools/gen_block_set.py --preview  # 额外输出 build/preview/blocks_<family>.png
"""
from __future__ import annotations

import io
import json  # noqa: E402
import zipfile
import math
import random
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "godsmith"
DATA = ROOT / "src" / "main" / "resources" / "data"
PREVIEW = ROOT / "build" / "preview"


# ---------------------------------------------------------------------------
# 家族表
# ---------------------------------------------------------------------------
# palette 六色：deep 最暗（缝隙）、dark 暗面、mid 主色、light 亮面、accent 点缀、grout 勾缝
FAMILIES = {
    "obsidian": {
        "zh": "玄石",
        "en": "Obsidian",
        # 原版 obsidian 是「近黑底 + 一点点紫」，不是鲜艳紫水晶：
        # deep 只管缝隙、dark/mid/light 是主体三档、accent 只在极少数点位出现。
        "palette": {
            "deep": (9, 8, 14),
            "dark": (18, 15, 27),
            "mid": (27, 23, 40),
            "light": (43, 36, 60),
            "accent": (74, 58, 110),
            "grout": (11, 9, 17),
        },
        "hardness": 50.0,
        "resistance": 1200.0,
        "light": 0,
        "diamond_tool": True,
        "sound": "deepslate",
    },
    "truefire": {
        "zh": "真火石",
        "en": "Truefire",
        # 参考 magma 块：暗红岩底 + 少量橙红缝，而不是整片橙。
        "palette": {
            "deep": (26, 9, 6),
            "dark": (48, 17, 10),
            "mid": (68, 25, 13),
            "light": (96, 36, 19),
            "accent": (176, 74, 24),
            "grout": (20, 6, 4),
        },
        "hardness": 4.5,
        "resistance": 12.0,
        "light": 0,
        "diamond_tool": False,
        "sound": "stone",
    },
    "rusted_iron": {
        "zh": "锈铁",
        "en": "Rusted Iron",
        # 参考原版 copper 的氧化色调：暗褐底 + 橙锈斑，不发光。
        # 底色是「氧化的铁」而不是「土」：灰铁做主调，锈只出现在锈斑里。
        # deep/mid 之间差 3~4 档是给噪声留层次，别拉太开（拉太开会变成花斑布）。
        "palette": {
            "deep": (38, 37, 40),
            "dark": (54, 53, 58),
            "mid": (70, 69, 74),
            "light": (88, 87, 92),
            "accent": (120, 84, 58),
            "grout": (28, 27, 31),
            # 锈斑三档：暗锈打边、中锈铺面、亮锈点高光
            "rust": {
                "dark": (92, 44, 22),
                "mid": (128, 66, 30),
                "light": (166, 96, 46),
            },
        },
        "hardness": 5.0,
        "resistance": 6.0,
        "light": 0,
        "diamond_tool": False,
        "sound": "copper",
    },
    # ---- 批 3：其余六个建筑家族（2026-12-06 用户要求「开始下一步其他家族」）----
    "brass": {
        "zh": "黄铜", "en": "Brass",
        "palette": {
            "deep": (58, 42, 16), "dark": (92, 68, 24), "mid": (132, 100, 36),
            "light": (170, 134, 54), "accent": (214, 178, 96), "grout": (40, 28, 12),
        },
        "hardness": 4.0, "resistance": 6.0, "light": 0, "diamond_tool": False, "sound": "copper",
    },
    "starfall": {
        "zh": "星陨石", "en": "Starfall Rock",
        "palette": {
            "deep": (22, 20, 34), "dark": (38, 34, 56), "mid": (58, 52, 82),
            "light": (82, 74, 112), "accent": (140, 140, 220), "grout": (16, 14, 26),
        },
        "hardness": 6.0, "resistance": 18.0, "light": 0, "diamond_tool": False, "sound": "deepslate",
    },
    "frost": {
        "zh": "霜石", "en": "Frost Stone",
        "palette": {
            "deep": (70, 100, 116), "dark": (104, 140, 158), "mid": (140, 176, 192),
            "light": (176, 206, 218), "accent": (226, 246, 252), "grout": (52, 76, 92),
        },
        "hardness": 3.5, "resistance": 8.0, "light": 0, "diamond_tool": False, "sound": "calcite",
    },
    "abyss": {
        "zh": "海渊石", "en": "Abyss Stone",
        "palette": {
            "deep": (12, 40, 44), "dark": (22, 62, 66), "mid": (36, 86, 90),
            "light": (56, 112, 116), "accent": (96, 180, 178), "grout": (8, 28, 30),
        },
        "hardness": 4.5, "resistance": 12.0, "light": 0, "diamond_tool": False, "sound": "prismarine",
    },
    "void": {
        "zh": "虚空石", "en": "Void Stone",
        "palette": {
            "deep": (14, 10, 22), "dark": (26, 18, 38), "mid": (40, 28, 56),
            "light": (58, 42, 80), "accent": (122, 74, 168), "grout": (8, 6, 14),
        },
        "hardness": 6.0, "resistance": 24.0, "light": 0, "diamond_tool": False, "sound": "deepslate",
    },
    "bone": {
        "zh": "骨石", "en": "Bone Stone",
        "palette": {
            "deep": (96, 88, 72), "dark": (130, 120, 100), "mid": (164, 154, 132),
            "light": (196, 186, 164), "accent": (232, 226, 208), "grout": (74, 68, 56),
        },
        "hardness": 2.5, "resistance": 4.0, "light": 0, "diamond_tool": False, "sound": "bone",
    },
}

# ---------------------------------------------------------------------------
# 批 2：装饰方块（6 盏灯 + 7 态祭坛）
# ---------------------------------------------------------------------------
# 灯：id -> (中文, 英文, 光等级, 主色, 芯色)
LAMPS = {
    "star_lantern": ("星辉灯", "Starlight Lantern", 10, (196, 172, 96), (255, 246, 196)),
    "ember_lantern": ("余烬灯", "Ember Lantern", 15, (150, 62, 26), (255, 196, 96)),
    "ember_brazier": ("余烬火盆", "Ember Brazier", 15, (150, 62, 26), (255, 196, 96)),
    "frost_lamp": ("霜光灯", "Frost Lamp", 7, (112, 176, 196), (214, 246, 252)),
    "sea_lamp": ("海光灯", "Sea Lamp", 10, (58, 148, 140), (176, 244, 232)),
    "arc_lamp": ("弧光灯", "Arc Lamp", 15, (108, 116, 208), (226, 232, 255)),
    "void_lamp": ("虚空灯", "Void Lamp", 5, (78, 52, 104), (168, 122, 216)),
}

# 灯面动效参数：5 帧 / frametime 5 / 不插值 —— 与原版海晶灯 `sea_lantern.png` 完全一致
# （原版 16×80 = 5 帧，mcmeta 里只有 frametime 5）。海晶灯是原版唯一会「闪」的照明方块，
# 玩家对「灯面在动」的预期就是它，照抄参数最不容易做出奇怪节奏。
LAMP_FRAMES = 5
LAMP_FRAMETIME = 5
# 火盆不是灯（它的火是独立的 8 帧火焰面 ember_brazier_fire），这张灯面图没人引用，不写 mcmeta
LAMP_TEXTURE_IDS = tuple(k for k in LAMPS if k != "ember_brazier")

# 祭坛 7 态：顺序与 Boss 一致（0 锈蚀守卫 … 6 虚空吞噬者）
ALTAR_BOSSES = [
    ("rust_guardian", "锈蚀守卫", "Rust Guardian", (172, 92, 48)),
    ("mechanical_pioneer", "机械先驱", "Mechanical Pioneer", (198, 150, 52)),
    ("frost_queen", "霜寂女皇", "Frost Queen", (146, 216, 240)),
    ("molten_colossus", "熔心巨像", "Molten Colossus", (226, 88, 30)),
    ("tide_lord", "潮汐之主", "Tide Lord", (58, 188, 178)),
    ("storm_weaver", "风暴织者", "Storm Weaver", (146, 196, 255)),
    ("void_devourer", "虚空吞噬者", "Void Devourer", (150, 78, 200)),
]

# 8 种形状：(后缀, 中文后缀, 英文后缀, 类型)
SHAPES = [
    ("block", "", "Block", "cube"),   # 中文不加「石」：玄石 / 真火石 / 锈铁（用户 2026-12-06 定）
    ("bricks", "砖", "Bricks", "cube"),
    ("tiles", "瓦", "Tiles", "cube"),
    ("pillar", "柱", "Pillar", "pillar"),
    ("chiseled", "嵌纹", "Chiseled", "cube"),
    ("slab", "台阶", "Slab", "slab"),
    ("stairs", "楼梯", "Stairs", "stairs"),
    ("wall", "墙", "Wall", "wall"),
]


def dump(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# 贴图
# ---------------------------------------------------------------------------
def _img() -> Image.Image:
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def _shade(color, factor: float):
    return tuple(max(0, min(255, int(round(c * factor)))) for c in color[:3])


def _mix(a, b, t: float):
    """线性混色：t=0 取 a，t=1 取 b。原版贴图里大量用「两色之间取一点」，很少用纯色跳变。"""
    return tuple(max(0, min(255, int(round(a[i] + (b[i] - a[i]) * t)))) for i in range(3))


def _rng(*parts) -> random.Random:
    return random.Random(":".join(str(p) for p in parts))


# ---------------------------------------------------------------- 压色阶（quantize）
#
# 为什么需要它：噪声、`_mix` 连续插值、径向渐变都会在 16×16 里造出几十上百档中间色
# （体检里 stardust_cluster 161 色、太阳灯 21 色），肉眼看是「脏」，规范要求单图 4–6 色。
# 做法不是重画每一张，而是**画完再量化**：把所有不透明像素按亮度聚成 N 档，
# 每档取该档像素的平均 RGB 当代表色，再把每个像素替换成最近的代表色。
# 这样结构（砖缝、晶棱、光晕分层）完全保留，只是把连续渐变压成几层色阶。
#
# 关键：聚类只用亮度（1D），代表色用 RGB 均值 —— 既保证「亮的还是亮的」，
# 又不会把有色相的东西（橙铜/青晶）压成灰色。全程无随机数，重跑结果一致。

# 默认把所有方块贴图压到 6 档；个别贴图可单独改档（5 档更干净的灯/晶簇），
# 原版改造贴图直接跳过（它们要沿用原版调色板，见 docs/贴图规范.md §1 豁免表）。
_FLATTEN_SKIP = {
    "material_furnace_core_front",
    "material_furnace_core_front_off",
    "material_furnace_core_back",
    "material_furnace_core_side",
    "material_furnace_core_top",
    "true_fire_lava_still",
    "true_fire_lava_flow",
}
_FLATTEN_LEVELS = {
    # 灯是 6 色（框亮 / 框暗 / 面 / 亮带 / 灯火 / 芯白），压到 5 会把「亮带」和「面」
    # 合成一色 → 5 帧动画看起来一动不动。这里必须留 6 档。
    "star_lantern": 6,
    "ember_lantern": 6,
    "frost_lamp": 6,
    "sea_lamp": 6,
    "arc_lamp": 6,
    "void_lamp": 6,
    "stardust_cluster": 5,
    "thunder_crystal": 5,
    "void_crystal": 5,
    "bone_crystal": 5,
    "ice_crystal": 5,
    "sea_crystal": 5,
}
_FLATTEN_DEFAULT = 6


def _post(name: str, img: Image.Image) -> Image.Image:
    """落盘前统一出口：方块贴图压色阶（动画图整张一起压，保证帧间调色板一致）。"""
    if name in _FLATTEN_SKIP:
        return img
    levels = _FLATTEN_LEVELS.get(name, _FLATTEN_DEFAULT)
    return _flatten(img, levels) if levels else img


def _flatten(img: Image.Image, levels: int) -> Image.Image:
    """把不透明像素压成 `levels` 档色阶；透明像素原样保留。"""
    px = img.load()
    opaque = [
        (x, y, px[x, y][:3])
        for y in range(img.height)
        for x in range(img.width)
        if px[x, y][3] >= 250
    ]
    if not opaque:
        return img
    uniq = {c for _, _, c in opaque}
    if len(uniq) <= levels:
        return img

    def luma(c) -> float:
        return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]

    ordered = sorted(uniq, key=luma)
    # 初始中心：按亮度分位取，避免所有中心挤在中间调
    centers = [luma(ordered[min(len(ordered) - 1, int((i + 0.5) / levels * len(ordered)))]) for i in range(levels)]
    for _ in range(12):
        buckets = [[] for _ in range(levels)]
        for c in uniq:
            v = luma(c)
            best = min(range(levels), key=lambda i: abs(centers[i] - v))
            buckets[best].append(c)
        moved = False
        for i, bucket in enumerate(buckets):
            if not bucket:
                continue
            mean = sum(luma(c) for c in bucket) / len(bucket)
            if abs(mean - centers[i]) > 1e-6:
                centers[i] = mean
                moved = True
        if not moved:
            break

    # 代表色 = 该档里出现次数最多的原色（众数），空档用相邻中心凑一个。
    # 不用 RGB 均值：均值会把同亮度的两种东西（深灰石头 + 暗紫矿体）平均成一块灰紫泥，
    # 取众数能保证调色板里的每个颜色都真实存在于原图，色相不被平均掉。
    counts: dict[tuple[int, int, int], int] = {}
    for _, _, c in opaque:
        counts[c] = counts.get(c, 0) + 1
    palette: list[tuple[int, int, int]] = []
    for i, bucket in enumerate(buckets):
        if bucket:
            best = max(bucket, key=lambda c: (counts.get(c, 0), luma(c)))
            palette.append(tuple(best))
        else:
            base = ordered[min(len(ordered) - 1, int((i + 0.5) / levels * len(ordered)))]
            palette.append(tuple(base))

    for x, y, c in opaque:
        idx = min(
            range(levels),
            key=lambda i: (palette[i][0] - c[0]) ** 2 + (palette[i][1] - c[1]) ** 2 + (palette[i][2] - c[2]) ** 2,
        )
        px[x, y] = palette[idx] + (px[x, y][3],)
    return img


# 供 tools/gen_textures.py 复用（那边画矿石/粗矿时也要压色阶，别维护第二份聚类代码）。
flatten_to_levels = _flatten


def _value_noise(rnd: random.Random, cells: int = 4, size: int = 16) -> list[list[float]]:
    """值噪声：在 cells+1 的格点上取随机值，双线性 + smoothstep 插值成 size×size 的平滑场。

    这是「团块感」的来源——原版石头/黑曜石都是一片一片的深浅，而不是每像素独立随机。
    """
    grid = [[rnd.random() for _ in range(cells + 1)] for _ in range(cells + 1)]
    step = size / cells
    field = [[0.0] * size for _ in range(size)]
    for y in range(size):
        for x in range(size):
            gx, gy = x / step, y / step
            x0, y0 = int(gx), int(gy)
            fx, fy = gx - x0, gy - y0
            sx = fx * fx * (3 - 2 * fx)
            sy = fy * fy * (3 - 2 * fy)
            top = grid[y0][x0] + (grid[y0][x0 + 1] - grid[y0][x0]) * sx
            bot = grid[y0 + 1][x0] + (grid[y0 + 1][x0 + 1] - grid[y0 + 1][x0]) * sx
            field[y][x] = top + (bot - top) * sy
    return field


def _noise_field(rnd: random.Random) -> list[list[float]]:
    """双频噪声：粗团块定大形，细噪声只负责打散边缘（权重 0.35）。"""
    coarse = _value_noise(rnd, cells=4)
    fine = _value_noise(rnd, cells=8)
    return [[coarse[y][x] * 0.65 + fine[y][x] * 0.35 for x in range(16)] for y in range(16)]


def _tone(v: float, pal) -> tuple:
    """把一个 0~1 的噪声值映射成三档颜色：原版单张图基本只有 3 档，很少 4 档以上。"""
    if v < 0.40:
        return pal["dark"]
    if v < 0.76:
        return pal["mid"]
    return pal["light"]


def _fill_rusted(img: Image.Image, pal, rnd: random.Random) -> None:
    """锈铁底：灰铁噪声 + 粗噪声遮罩的锈斑（锈斑边缘加深，斑内再分亮/中/暗）。"""
    iron = _noise_field(rnd)
    rust_mask = _value_noise(_rng("rust", pal["mid"]), cells=3)
    for y in range(16):
        for x in range(16):
            base = _tone(iron[y][x], pal)
            if rust_mask[y][x] > 0.56:
                # 斑内按「离斑心多远」分档：越靠内越亮，边缘偏暗，
                # 这样一坨锈看起来是鼓起来的，而不是平涂的一层色。
                inner = (rust_mask[y][x] - 0.56) / 0.44
                if inner > 0.62:
                    base = _mix(pal["rust"]["mid"], pal["rust"]["light"], 0.45)
                else:
                    base = pal["rust"]["mid"]
                # 斑边缘：四邻里只要有还没锈到的，就压成暗锈
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx2, ny2 = x + dx, y + dy
                    if 0 <= nx2 < 16 and 0 <= ny2 < 16 and rust_mask[ny2][nx2] <= 0.56:
                        base = pal["rust"]["dark"]
                        break
            img.putpixel((x, y), base + (255,))
    # 少量深色凹坑：铁被蚀穿的针孔
    for _ in range(4):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), _shade(pal["deep"], 0.7) + (255,))


def _fill_base(img: Image.Image, pal, rnd: random.Random) -> None:
    """石质底：双频噪声 → 三档 + 少量深色小坑。

    调色板里带 `rust` 的家族（锈铁）额外叠一层锈斑：锈斑用**粗**噪声（cells=3）取遮罩，
    边缘 1px 压成暗锈，这样锈是「贴在铁上的一块块」，而不是把整张图染成橙色。
    """
    if "rust" in pal:
        _fill_rusted(img, pal, rnd)
        return
    """石质底：双频噪声 → 三档，再点 3 个极暗的小坑（原版石头的「脏点」）。"""
    field = _noise_field(rnd)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), _tone(field[y][x], pal) + (255,))
    for _ in range(3):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), pal["deep"] + (255,))
    # 噪声最高处渗一点 accent：石头里的「矿点」应该长在纹理上，而不是随机撒在别处
    for y in range(16):
        for x in range(16):
            if field[y][x] > 0.965:
                img.putpixel((x, y), _mix(pal["accent"], pal["mid"], 0.55) + (255,))


def _bricks(img: Image.Image, pal, rnd: random.Random, brick_h: int = 4) -> None:
    """砖：横缝 1px（砖高 4）、竖缝每 8px 且隔行错开 4，行末留半砖。

    和原版 bricks / nether_bricks 的差别全在三处：
      1) 缝只是「比砖暗一档」（mix(grout, mid, 0.35)），不是纯黑；
      2) 每块砖的亮度来自噪声采样，不是逐块拍脑袋，相邻砖只差一档；
      3) 砖面有 1px 上沿受光、1px 下沿压暗，砖才「凸」出来。
    """
    brick_w = 8
    field = _noise_field(rnd)
    mortar = _mix(pal["grout"], pal["mid"], 0.55)
    brick_rng = _rng("bricks", pal["mid"])
    tone_cache: dict = {}
    for y in range(16):
        row = y // brick_h
        offset = (brick_w // 2) * (row % 2)
        for x in range(16):
            y_in = y % brick_h
            x_in = (x + offset) % brick_w
            if y_in == 0 or x_in == 0:
                img.putpixel((x, y), mortar + (255,))
                continue
            if x_in == brick_w - 1:
                # 行末半砖：单独压暗一点，破掉「每行都刚好两块整砖」的僵硬感
                img.putpixel((x, y), _shade(pal["mid"], 0.9) + (255,))
                continue
            # 每块砖**一次**决定明暗（不是每像素抽一次，否则砖面又变成噪点）
            key = (y // brick_h, (x + offset) // brick_w)
            if key not in tone_cache:
                r = brick_rng.random()
                tone = pal["mid"] if r < 0.62 else _mix(pal["mid"], pal["light"], 0.55)
                if "rust" in pal:
                    # 每块砖的锈蚀程度不同：0.15 轻微、0.55 明显、0.9 几乎整块锈
                    rust_amount = (abs(hash(key)) % 100) / 100.0
                    tone = _mix(tone, pal["rust"]["mid"], 0.15 + 0.65 * rust_amount)
                    if rust_amount > 0.75:
                        tone = _mix(tone, pal["rust"]["light"], 0.30)
                tone_cache[key] = tone
            tone = tone_cache[key]
            if y_in == 1:
                tone = _mix(tone, pal["light"], 0.45)      # 上沿受光
            elif y_in == brick_h - 1:
                tone = _shade(tone, 0.86)                   # 下沿背光
            img.putpixel((x, y), tone + (255,))


def _tiles(img: Image.Image, pal, rnd: random.Random) -> None:
    """瓦：4×4 一格、缝 1px（比砖缝更细更浅），格内左上角 1px 受光。

    原版 deepslate_tiles 就是「细缝 + 弱明暗」，不做棋盘格对立明暗 —— 那会变成地毯花纹。
    """
    field = _noise_field(rnd)
    seam = _mix(pal["grout"], pal["mid"], 0.62)
    for y in range(16):
        for x in range(16):
            if x % 4 == 0 or y % 4 == 0:
                img.putpixel((x, y), seam + (255,))
                continue
            sample = field[(y // 4) * 4 % 16][(x // 4) * 4 % 16]
            tone = pal["mid"] if sample < 0.72 else _mix(pal["mid"], pal["light"], 0.75)
            if "rust" in pal:
                tile_rust = (abs(hash(((x // 4), (y // 4)))) % 100) / 100.0
                tone = _mix(tone, pal["rust"]["mid"], 0.10 + 0.45 * tile_rust)
            if x % 4 == 1 or y % 4 == 1:
                tone = _mix(tone, pal["light"], 0.35)
            if x % 4 == 3 or y % 4 == 3:
                tone = _shade(tone, 0.9)
            img.putpixel((x, y), tone + (255,))


def _pillar_side(img: Image.Image, pal, rnd: random.Random) -> None:
    """柱侧：两道竖槽（左缘受光、槽心暗、右缘过渡），上下各一条横棱。

    槽心用 mix(deep, mid, 0.25) 而不是纯 deep —— 纯黑槽在原版里几乎只出现在门缝上。
    """
    _fill_base(img, pal, rnd)
    groove = _mix(pal["deep"], pal["mid"], 0.22)
    for y in range(16):
        for x, tone in ((3, _mix(pal["mid"], pal["light"], 0.5)), (4, groove), (5, _mix(groove, pal["mid"], 0.5)), (6, pal["mid"]),
                        (9, _mix(pal["mid"], pal["light"], 0.5)), (10, groove), (11, _mix(groove, pal["mid"], 0.5)), (12, pal["mid"])):
            img.putpixel((x, y), tone + (255,))
    for y in (0, 15):
        for x in range(16):
            img.putpixel((x, y), _shade(pal["dark"], 0.92) + (255,))
    for x in range(16):
        img.putpixel((x, 1), _mix(pal["mid"], pal["light"], 0.35) + (255,))


def _pillar_top(img: Image.Image, pal, rnd: random.Random) -> None:
    """柱顶：同心方框，只用两档 + 中心亮面，不做纯黑框。"""
    _fill_base(img, pal, rnd)
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 6.5:
                img.putpixel((x, y), _shade(pal["dark"], 0.9) + (255,))
            elif d > 4.4:
                img.putpixel((x, y), _mix(pal["mid"], pal["light"], 0.25) + (255,))
            elif d > 2.4:
                img.putpixel((x, y), pal["dark"] + (255,))


def _chiseled(img: Image.Image, pal, rnd: random.Random) -> None:
    """嵌纹：外框一圈暗边 → 内圈上/左受光、下/右背光 → 中心一枚菱形符文。

    原版 chiseled_* 的立体感来自「外框 + 内凹斜面 + 中心凸起」三段，而不是一个平面 X。
    """
    _fill_base(img, pal, rnd)
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            if edge == 0:
                img.putpixel((x, y), _shade(pal["dark"], 0.9) + (255,))
            elif edge == 1:
                lit = x <= 1 or y <= 1
                img.putpixel((x, y), (_mix(pal["mid"], pal["light"], 0.45) if lit else _shade(pal["dark"], 0.95)) + (255,))
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) + abs(y - 7.5)
            if d < 1.2:
                img.putpixel((x, y), pal["accent"] + (255,))
            elif d < 2.6:
                img.putpixel((x, y), _mix(pal["mid"], pal["light"], 0.55) + (255,))
            elif d < 3.6:
                img.putpixel((x, y), _shade(pal["dark"], 0.92) + (255,))
    for cx, cy in ((3, 3), (12, 3), (3, 12), (12, 12)):
        img.putpixel((cx, cy), _mix(pal["accent"], pal["mid"], 0.45) + (255,))


def _speckle(img: Image.Image, pal, rnd: random.Random, count: int = 2) -> None:
    """极少量点缀（玄石紫光 / 真火余烬）：混进主色，不跳成纯 accent。"""
    for _ in range(count):
        x, y = rnd.randrange(1, 15), rnd.randrange(1, 15)
        img.putpixel((x, y), _mix(pal["accent"], pal["mid"], 0.3) + (255,))


def make_textures() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    for fam, spec in FAMILIES.items():
        pal = spec["palette"]
        block = _img()
        _fill_base(block, pal, _rng(fam, "block"))
        _speckle(block, pal, _rng(fam, "speckle"))
        out[f"{fam}_block"] = block

        bricks = _img()
        _bricks(bricks, pal, _rng(fam, "bricks"))
        out[f"{fam}_bricks"] = bricks

        tiles = _img()
        _tiles(tiles, pal, _rng(fam, "tiles"))
        out[f"{fam}_tiles"] = tiles

        side = _img()
        _pillar_side(side, pal, _rng(fam, "pillar_side"))
        out[f"{fam}_pillar_side"] = side

        top = _img()
        _pillar_top(top, pal, _rng(fam, "pillar_top"))
        out[f"{fam}_pillar_top"] = top

        chis = _img()
        _chiseled(chis, pal, _rng(fam, "chiseled"))
        out[f"{fam}_chiseled"] = chis
    return out


# ---------------------------------------------------------------------------
# 方块状态
# ---------------------------------------------------------------------------
FACING_Y = {"east": 0, "south": 90, "west": 180, "north": 270}

# 楼梯（与 vanilla oak_stairs 同一套映射，抄错就会朝向乱）
STAIRS = {
    ("bottom", "straight"): {"east": 0, "north": 270, "south": 90, "west": 180},
    ("top", "straight"): {"east": 180, "north": 90, "south": 270, "west": 0},
    ("bottom", "inner_left"): {"east": 270, "north": 180, "south": 0, "west": 90},
    ("top", "inner_left"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("bottom", "inner_right"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("top", "inner_right"): {"east": 270, "north": 180, "south": 0, "west": 90},
    ("bottom", "outer_left"): {"east": 270, "north": 180, "south": 0, "west": 90},
    ("top", "outer_left"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("bottom", "outer_right"): {"east": 90, "north": 0, "south": 180, "west": 270},
    ("top", "outer_right"): {"east": 270, "north": 180, "south": 0, "west": 90},
}
STAIRS_MODEL = {
    "straight": "stairs",
    "inner_left": "stairs_inner",
    "inner_right": "stairs_inner",
    "outer_left": "stairs_outer",
    "outer_right": "stairs_outer",
}


CLIENT_JAR = sorted((ROOT / "build/moddev/artifacts").glob("*client-extra*.jar"))[0]


def _lamp_texture(pal, core, rnd: random.Random, frames: int = 5) -> Image.Image:
    """灯：1px 铁框 + 14×14 发光面，5 帧闪烁（对齐原版海晶灯：5 帧 / frametime 5 / 不插值）。

    三个要点：
    - **框只有 1px**。上/左受光、下/右背光就够立体，多画一圈深边会变成「一块厚框里嵌着一点光」。
    - 灯面不做径向渐变：16px 上「按距离衰减」必然得到同心方环，像靶心。
    - 动效是一圈**向外扩散的光环**：半径随帧从核心走到框边，5 帧走完一轮；
      亮度差只有一档，远看只觉得「灯在呼吸」，不会注意到花纹。
    """
    # 框是深色的金属细边（1px）：受光侧只是「没那么黑」，不是发亮的金边——
    # 发亮的框贴着亮面会一起糊掉，看起来像「没有框」。下/右再压一档做出棱。
    frame_light = _mix(pal, (26, 20, 16), 0.40)
    frame_dark = _mix(pal, (10, 8, 6), 0.62)
    pane = _mix(core, pal, 0.34)
    # 亮带只比面亮一档（0.34 → 0.24）。差距拉大就会变成「斜条纹布」，原版海晶灯的动效
    # 实际上非常含蓄：一层几乎看不见的环在慢慢转，玩家只觉得「灯是活的」而不会注意到花纹。
    pane_hi = _mix(core, pal, 0.24)
    # 贴着框的一圈要压暗：亮面直接顶到框上会显得「平」，一道内阴影才有镶嵌的厚度感。
    bezel = _mix(core, pal, 0.58)
    core_ring = _mix(core, pal, 0.14)
    hot = _mix(core, pal, 0.04)

    sheet = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 0))
    for f in range(frames):
        img = _img()
        # 一圈向外扩散的光环：半径随帧增大，一个循环正好走到框边
        radius = 2.5 + f * 1.3
        for y in range(16):
            for x in range(16):
                if x == 0 or y == 0:                    # 上/左：受光的框（只有 1px）
                    img.putpixel((x, y), frame_light + (255,))
                    continue
                if x == 15 or y == 15:                  # 下/右：背光的框
                    img.putpixel((x, y), frame_dark + (255,))
                    continue
                d = abs(x - 7.5) + abs(y - 7.5)
                if d <= 1.5:
                    color = hot
                elif d <= 2.5:
                    color = core_ring
                elif abs(d - radius) < 0.75:            # 光环经过的那一格
                    color = pane_hi
                elif d > 7.5:
                    color = bezel                      # 贴框的内阴影，给镶嵌一点厚度
                else:
                    color = pane
                img.putpixel((x, y), color + (255,))
        sheet.paste(img, (0, f * 16), img)
    return sheet


def _altar_side(pal, rnd: random.Random) -> Image.Image:
    """祭坛侧面：石块 + 一条横向符文槽 + 三颗铆钉（不发光的那一面）。"""
    img = _img()
    _fill_base(img, pal, _rng("altar_side"))
    band = _mix(pal["dark"], pal["deep"], 0.35)
    for x in range(16):
        img.putpixel((x, 7), band + (255,))
        img.putpixel((x, 8), _mix(band, pal["accent"], 0.35) + (255,))
    for x in (3, 8, 13):
        img.putpixel((x, 2), _mix(pal["light"], pal["accent"], 0.5) + (255,))
    return img


def _altar_top(color, rnd: random.Random) -> Image.Image:
    """祭坛顶面：石环 + 该 Boss 的主题色符文环 + 八道刻线 + 中心菱形。"""
    pal = FAMILIES["obsidian"]["palette"]
    img = _img()
    _fill_base(img, pal, rnd)
    cx = cy = 7.5
    dark = _mix(color, (10, 8, 12), 0.55)
    mid = _mix(color, (10, 8, 12), 0.22)
    for y in range(16):
        for x in range(16):
            dist = math.hypot(x - cx, y - cy)
            if dist > 7.6:
                continue
            if dist > 6.6:
                img.putpixel((x, y), _mix(pal["dark"], color, 0.25) + (255,))
            elif dist > 5.4:
                img.putpixel((x, y), mid + (255,))
            elif dist > 4.6:
                img.putpixel((x, y), dark + (255,))
            elif abs(x - cx) + abs(y - cy) < 2.2:
                img.putpixel((x, y), _mix(color, (255, 255, 255), 0.35) + (255,))
            elif dist < 2.0:
                img.putpixel((x, y), _mix(dark, color, 0.45) + (255,))
    # 八道刻线：从符文环向外
    for i in range(8):
        angle = i * math.pi / 4
        for r in (5.0, 5.9):
            x = int(round(cx + math.cos(angle) * r))
            y = int(round(cy + math.sin(angle) * r))
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), _mix(color, (255, 255, 255), 0.55) + (255,))
    return img


def _brazier_side(pal, rnd: random.Random) -> Image.Image:
    """盆壁侧面：亮铁盆 + 上下两道箍 + 竖向铆钉。

    第一版用了「整面暗铁 + 1px 深色描边」，配合整块实心方块，看起来像地上挖了个洞。
    这里改成：底色偏亮、箍与铆钉是更亮的铁色、最外圈不描黑边，只在上下各压一道暗边。
    """
    img = _img()
    iron_dark = (44, 38, 33)
    iron_mid = (78, 64, 52)
    iron_light = (112, 92, 72)
    for y in range(16):
        for x in range(16):
            # 竖向铁板：每 4 格一道 1px 接缝（4/9/14 列），其余是板面
            seam = x % 5 == 4
            band = y < 2 or y > 13          # 上下两道箍
            if band:
                base = iron_light if y in (2, 13) else iron_mid
            elif seam:
                base = _mix(iron_dark, iron_mid, 0.35)
            else:
                base = _mix(iron_mid, iron_light, 0.45 + 0.25 * ((x * 7 + y * 3) % 5) / 5.0)
            # 铆钉：箍上每 5 格一颗
            if band and x % 5 == 2:
                base = iron_light
            img.putpixel((x, y), base + (255,))
    return img


def _brazier_top(pal, rnd: random.Random) -> Image.Image:
    """盆内：炭床。中心因为余温略亮，炭块之间散着橙红炭火，四边一圈铁沿。

    这里不要用 2×2 的 value noise——那会得到一整块浅色方块，看上去像「盆里放了个木箱」。
    炭的正确画法是「深色底 + 少量高亮颗粒」，颗粒用确定性哈希撒点，重跑脚本结果一致。
    """
    img = _img()
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            if edge == 0:
                img.putpixel((x, y), pal["deep"] + (255,))
                continue
            if edge == 1:
                img.putpixel((x, y), _mix(pal["dark"], pal["accent"], 0.25) + (255,))
                continue
            # 离中心越近越热：炭床中心有一点暗红余温，但整体仍然是黑炭
            heat = max(0.0, 1.0 - (abs(x - 7.5) + abs(y - 7.5)) / 12.0)
            base = _mix((30, 20, 14), (72, 34, 20), heat * 0.7)
            h = (x * 73 + y * 151 + (x * y) * 17) % 97
            if h < 7:
                base = _mix(base, pal["accent"], 0.75)      # 亮炭
            elif h < 16:
                base = _mix(base, (198, 96, 30), 0.40)      # 暗炭
            img.putpixel((x, y), _shade(base, 0.9 + 0.2 * ((x + y) % 2)) + (255,))
    return img


def _brazier_fire() -> list[Image.Image]:
    """火焰：16×16 透明底上的三簇火苗，8 帧循环（每帧上提 1px + 亮度呼吸 + 边缘抖动）。"""
    frames: list[Image.Image] = []
    base_rows = [
        "................",
        "................",
        ".......b........",
        "......bcb.......",
        "....b.bcb.b.....",
        "...bcbababcb....",
        "...bcbababcb....",
        "..bcbabbababcb..",
        "..bcbabababacb..",
        "..bcbababacbcb..",
        "...bcbababc b...",
        "...bcbababc b...",
        "....bcbabcb.....",
        "......bbb.......",
        "................",
        "................",
    ]
    pal = {"b": (214, 108, 34), "c": (255, 196, 96), "a": (255, 240, 190)}
    for f in range(8):
        img = _img()
        lift = (1, 1, 0, 0, -1, 0, 1, 0)[f]
        breathe = 0.86 + 0.14 * math.sin(f / 8 * math.tau)
        for y, row in enumerate(base_rows):
            for x, ch in enumerate(row):
                if ch not in pal:   # "." 与空格都是空白
                    continue
                dy = y + lift
                if not (0 <= dy < 16):
                    continue
                # 边缘抖动：同一像素在不同帧里明灭，火才像在烧
                if (x * 5 + y * 3 + f * 7) % 11 == 0:
                    continue
                color = pal[ch]
                img.putpixel((x, dy), _shade(color, breathe) + (255,))
        frames.append(img)
    return frames


def make_decor_textures() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    for lamp_id, (zh, en, light, pal, core) in LAMPS.items():
        out[lamp_id] = _lamp_texture(pal, core, _rng(lamp_id), LAMP_FRAMES)
    rust = FAMILIES["rusted_iron"]["palette"]
    out["ember_brazier_side"] = _brazier_side(rust, _rng("brazier_side"))
    out["ember_brazier_top"] = _brazier_top(rust, _rng("brazier_top"))
    out["forge_altar_side"] = _altar_side(FAMILIES["obsidian"]["palette"], _rng("altar_side"))
    for index, (boss_id, zh, en, color) in enumerate(ALTAR_BOSSES):
        out[f"forge_altar_top_{index}"] = _altar_top(color, _rng("altar_top", index))
    return out


# ---------------------------------------------------------------- 重塑台（2026-12-06 新增）
# 「重塑能量 / 重塑台」是刷新装备词条的那套物件（玩法见 key 记忆与 docs/内容清单.md）。
# 这里**只出贴图**：方块还没有在 Java 里注册，所以不写 blockstate、不写模型 ——
# 写了 blockstate 会让体检器把 `reshape_table` 当成「已存在的方块」，然后报缺 lang / 缺模型
# （会把我一直保持的 P0=0 打破）。代码侧接线时再补 blockstate + 模型即可，贴图路径已按约定起好。
#
# 配色刻意与现有机器分开：熔炉核心是原版高炉改的铁灰 + 炉火橙、锻造台是钢灰 + 黄铜，
# 重塑台用「深板岩 + 玉绿」，和重塑能量的绿光同源，玩家一眼能认出「这两个是一套的」。
RESHAPE_STONE_DARK = (44, 46, 54)
RESHAPE_STONE_MID = (72, 76, 88)
RESHAPE_STONE_LIGHT = (104, 110, 124)
RESHAPE_JADE_DIM = (30, 96, 66)
RESHAPE_JADE = (68, 178, 116)
RESHAPE_JADE_HOT = (156, 244, 178)


def _reshape_top() -> Image.Image:
    """重塑台顶面：石台 + 中央符文圆盘（两段弧形缺口 = 「重掷一圈」）+ 四角铆钉。

    圆盘用同心环而不是渐变：16px 上按距离做连续插值，量化后必然是一圈圈方环（像靶心），
    这一点在做灯面时已经踩过，这里直接用 5 档离散环。
    """
    img = _img()
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), RESHAPE_STONE_MID + (255,))
    # 台面厚度：上/左提亮、下/右压暗，最外一圈仍是石色（不描黑边，和家族方块保持一致）
    for i in range(16):
        img.putpixel((i, 0), RESHAPE_STONE_LIGHT + (255,))
        img.putpixel((0, i), RESHAPE_STONE_LIGHT + (255,))
        img.putpixel((i, 15), RESHAPE_STONE_DARK + (255,))
        img.putpixel((15, i), RESHAPE_STONE_DARK + (255,))
    # 四角铆钉（受光的浅色，深色铆钉压在中间灰上根本看不见）
    for (cx, cy) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel((cx, cy), RESHAPE_STONE_LIGHT + (255,))
    # 中央符文圆盘：不做「一层层同心环」（那是靶心），改成
    # 凹槽 → 受光盘沿 → 玉绿环 → 内凹暗坑 → 亮核，再在环上打四个方向的刻痕。
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 6.2:
                continue
            if d > 5.4:
                color = RESHAPE_STONE_DARK          # 外沿凹槽
            elif d > 4.4:
                color = RESHAPE_STONE_LIGHT         # 盘沿受光
            elif d > 3.2:
                color = RESHAPE_JADE                # 玉绿符文环
            elif d > 1.6:
                color = RESHAPE_STONE_DARK          # 环内暗坑
            else:
                color = RESHAPE_JADE_HOT            # 亮核
            img.putpixel((x, y), color + (255,))
    # 盘沿不加任何刻痕：试过「四个方向两道刻痕」，跨过玉绿环时会连成一个大加号，
    # 读起来像医疗包/准星而不是符文盘。干净的一圈玉绿 + 亮核已经足够表达「仪式感」。
    return img


def _reshape_side() -> Image.Image:
    """重塑台侧面：横向层带 + 竖向锻打纹 + 一条玉绿能量槽。

    **UV 约定**：模型照抄原版附魔台（`block/enchanting_table` → 一个 16×12×16 的方块），
    侧面 uv 是 `[0, 4, 16, 16]`，也就是**只采样贴图下 12 行**（y=4..15），上面 4 行不显示。
    所以分层要落在 y=4 起：受光边 4、分界凹槽 7、竖向锻打纹 8..12、能量槽 13..14、底座 15。
    画在上 4 行里的东西不会出现，第一次就踩过这个坑（把槽画在 y=11，结果整条看不见）。
    """
    img = _img()
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), RESHAPE_STONE_MID + (255,))
    for x in range(16):
        img.putpixel((x, 4), RESHAPE_STONE_LIGHT + (255,))     # 台面正下方的受光边
        img.putpixel((x, 7), RESHAPE_STONE_DARK + (255,))      # 台面与箱体的分界凹槽
        img.putpixel((x, 13), RESHAPE_JADE + (255,))           # 能量槽（亮线）
        img.putpixel((x, 14), RESHAPE_JADE_DIM + (255,))       # 槽下阴影
        img.putpixel((x, 15), RESHAPE_STONE_DARK + (255,))     # 底座
    # 竖向锻打纹：只在 y8..12，避免把能量槽压花
    for x in (3, 7, 11):
        for y in range(8, 13):
            img.putpixel((x, y), RESHAPE_STONE_DARK + (255,))
    # 两侧压暗一格：多个台子并排时有缝
    for y in range(16):
        img.putpixel((0, y), RESHAPE_STONE_DARK + (255,))
        img.putpixel((15, y), RESHAPE_STONE_DARK + (255,))
    return img


def _reshape_bottom() -> Image.Image:
    """重塑台底面：深色石板 + 一圈玉绿封印环 + 四角铆钉（平时看不到，但不能是一片死黑）。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), RESHAPE_STONE_DARK + (255,))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if 5.2 < d <= 6.0:
                img.putpixel((x, y), RESHAPE_JADE_DIM + (255,))
            elif d <= 1.6:
                img.putpixel((x, y), RESHAPE_JADE_DIM + (255,))
    for (cx, cy) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel((cx, cy), RESHAPE_STONE_MID + (255,))
    # 一条受光边：底面也要有 4 色以上，否则体检判「色数 3、缺一道过渡色」
    for i in range(16):
        img.putpixel((i, 0), RESHAPE_STONE_LIGHT + (255,))
    return img


def reshape_table_textures() -> dict[str, Image.Image]:
    """重塑台三面贴图（顶 / 侧 / 底），按原版附魔台的几何对齐。

    几何（照抄 `block/enchanting_table`）：单个 element `[0,0,0] → [16,12,16]`，
    侧面 uv `[0,4,16,16]`、顶/底 uv 取全图。所以这里只要三张 16×16，不要 `_front`：
    附魔台这种台子四面对称、没有朝向。
    """
    return {
        "reshape_table_top": _reshape_top(),
        "reshape_table_side": _reshape_side(),
        "reshape_table_bottom": _reshape_bottom(),
    }


def vanilla_model(name: str) -> dict:
    """从原版资源 jar 里读一个 block 模型 JSON（用来复刻 chain 这种复杂几何）。"""
    with zipfile.ZipFile(CLIENT_JAR) as jar:
        data = jar.read(f"assets/minecraft/models/block/{name}.json")
    return json.loads(data.decode("utf-8"))


def vanilla_blockstate(name: str) -> dict:
    """从原版资源 jar 读 blockstate 模板（不打网络、不手抄旋转表）。"""
    with zipfile.ZipFile(CLIENT_JAR) as jar:
        return json.loads(jar.read(f"assets/minecraft/blockstates/{name}.json"))


def vanilla_texture(name: str) -> Image.Image:
    """从原版资源 jar 读一张贴图（`block/chain.png` 这种相对路径）。

    用途：某些贴图的**像素布局**本身是契约（链子只占 x=0..5 的窄条、模型 UV 只采那两条带），
    自己从零画必然画到模型采不到的位置 → 游戏里看不见。照抄布局、只换颜色才是稳的。
    """
    with zipfile.ZipFile(CLIENT_JAR) as jar:
        data = jar.read(f"assets/minecraft/textures/{name}")
    return Image.open(io.BytesIO(data)).convert("RGBA")


def retarget(obj, mapping: dict[str, str]):
    """递归把 `minecraft:block/<原版名>` 换成本家族的模型名。

    直接对解析后的对象做替换，而不是对 JSON 文本做字符串替换——
    文本替换会连引号一起吃掉（第一次就写出 `""@@MODEL0@@""` 把 JSON 弄坏）。
    """
    if isinstance(obj, dict):
        return {k: retarget(v, mapping) for k, v in obj.items()}
    if isinstance(obj, list):
        return [retarget(v, mapping) for v in obj]
    # mapping 的键允许带或不带 `minecraft:block/` 前缀——之前栅栏/锁链就是带了前缀，
    # 而这里按裸名查，结果一条都没命中、blockstate 原样指向橡木栅栏和原版锁链。
    norm = {k.split("/")[-1]: v.split("/")[-1] for k, v in mapping.items()}
    if isinstance(obj, str) and obj.startswith("minecraft:block/"):
        name = obj[len("minecraft:block/"):]
        if name in norm:
            return f"godsmith:block/{norm[name]}"
    return obj


# 哪些形状需要「砖面变体」：材质 → 贴图后缀
SHAPE_MATERIALS = {
    "slab": ("block", "bricks", "tiles"),
    "stairs": ("block", "bricks", "tiles"),
    "wall": ("block", "bricks", "tiles"),
}


def rid_for(fam: str, shape: str, material: str = "block") -> str:
    """id 规则：材质是 block 时沿用 `<fam>_<shape>`，否则 `<fam>_<material>_<shape>`。"""
    return f"{fam}_{shape}" if material == "block" else f"{fam}_{material}_{shape}"


def blockstate(fam: str, shape: str, material: str = "block") -> dict:
    rid = rid_for(fam, shape, material)
    block = f"godsmith:block/{rid}"
    if shape in ("block", "bricks", "tiles", "chiseled"):
        return {"variants": {"": {"model": block}}}
    if shape == "pillar":
        return {"variants": {
            "axis=y": {"model": block},
            "axis=z": {"model": block, "x": 90},
            "axis=x": {"model": block, "x": 90, "y": 90},
        }}
    if shape == "slab":
        # double 态指向该材质的整块方块（bricks 台阶双击后变成 bricks 方块）
        return retarget(vanilla_blockstate("cobblestone_slab"), {
            "cobblestone_slab_top": f"{rid}_top",
            "cobblestone_slab": rid,
            "cobblestone": f"{fam}_{material}",
        })
    if shape == "stairs":
        return retarget(vanilla_blockstate("cobblestone_stairs"), {
            "cobblestone_stairs_inner": f"{rid}_inner",
            "cobblestone_stairs_outer": f"{rid}_outer",
            "cobblestone_stairs": rid,
        })
    if shape == "wall":
        return retarget(vanilla_blockstate("cobblestone_wall"), {
            "cobblestone_wall_post": f"{rid}_post",
            "cobblestone_wall_side_tall": f"{rid}_side_tall",
            "cobblestone_wall_side": f"{rid}_side",
        })
    raise ValueError(shape)


def models(fam: str, shape: str, material: str = "block") -> dict[str, dict]:
    rid = rid_for(fam, shape, material)
    tex = f"godsmith:block/{fam}"
    out: dict[str, dict] = {}
    if shape in ("block", "bricks", "tiles", "chiseled"):
        out[f"block/{rid}"] = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{tex}_{shape}"}}
    elif shape == "pillar":
        out[f"block/{rid}"] = {"parent": "minecraft:block/cube_column",
                               "textures": {"side": f"{tex}_pillar_side", "end": f"{tex}_pillar_top"}}
    elif shape in ("slab", "stairs", "wall"):
        surface = f"{tex}_{material}"
        if shape == "slab":
            textures = {"bottom": surface, "top": surface, "side": surface}
            out[f"block/{rid}"] = {"parent": "minecraft:block/slab", "textures": textures}
            out[f"block/{rid}_top"] = {"parent": "minecraft:block/slab_top", "textures": textures}
        elif shape == "stairs":
            textures = {"bottom": surface, "top": surface, "side": surface}
            out[f"block/{rid}"] = {"parent": "minecraft:block/stairs", "textures": textures}
            stair_base = rid[: -len("_stairs")]
            out[f"block/{stair_base}_stairs_inner"] = {"parent": "minecraft:block/inner_stairs", "textures": textures}
            out[f"block/{stair_base}_stairs_outer"] = {"parent": "minecraft:block/outer_stairs", "textures": textures}
        else:
            wall = {"wall": surface}
            out[f"block/{rid}_post"] = {"parent": "minecraft:block/template_wall_post", "textures": wall}
            out[f"block/{rid}_side"] = {"parent": "minecraft:block/template_wall_side", "textures": wall}
            out[f"block/{rid}_side_tall"] = {"parent": "minecraft:block/template_wall_side_tall", "textures": wall}
            out[f"block/{rid}_inventory"] = {"parent": "minecraft:block/wall_inventory", "textures": wall}
    return out


def item_model(fam: str, shape: str, material: str = "block") -> dict:
    rid = rid_for(fam, shape, material)
    if shape == "wall":
        return {"parent": f"godsmith:block/{rid}_inventory"}
    return {"parent": f"godsmith:block/{rid}"}


def loot_table(fam: str, shape: str, material: str = "block") -> dict:
    rid = rid_for(fam, shape, material)
    entry: dict = {"type": "minecraft:item", "name": f"godsmith:{rid}"}
    if shape == "slab":
        entry["functions"] = [{
            "function": "minecraft:set_count",
            "count": 2,
            "conditions": [{"condition": "minecraft:block_state_property", "block": f"godsmith:{rid}",
                            "properties": {"type": "double"}}],
        }, {"function": "minecraft:explosion_decay"}]
    else:
        entry["functions"] = [{"function": "minecraft:explosion_decay"}]
    return {
        "type": "minecraft:block",
        "pools": [{"rolls": 1.0, "bonus_rolls": 0.0, "entries": [entry]}],
        "random_sequence": f"godsmith:blocks/{rid}",
    }


# ---------------------------------------------------------------------------
# lang（追加式，幂等）
# ---------------------------------------------------------------------------
ZH: dict[str, str] = {}
EN: dict[str, str] = {}
MATERIAL_ZH = {"block": "", "bricks": "砖", "tiles": "瓦"}
MATERIAL_EN = {"block": "", "bricks": "Brick", "tiles": "Tile"}


def add_lang(fam: str, shape: str, material: str = "block") -> None:
    spec = FAMILIES[fam]
    shape_zh = dict((s[0], s[1]) for s in SHAPES)[shape]
    shape_en = dict((s[0], s[2]) for s in SHAPES)[shape]
    rid = rid_for(fam, shape, material)
    ZH[f"block.godsmith.{rid}"] = f"{spec['zh']}{MATERIAL_ZH[material]}{shape_zh}"
    EN[f"block.godsmith.{rid}"] = f"{spec['en']} {MATERIAL_EN[material]} {shape_en}".replace("  ", " ")


ALTAR_ID = "forge_altar"


BRAZIER_MODEL = {
    # NeoForge 1.21.1 的 ExtendedBlockModelDeserializer 认这个字段（原版 1.21.4 才并入），
    # 写在模型根节点上；火焰贴图四周是透明的，必须走 cutout，否则透明像素被画成黑块。
    "render_type": "minecraft:cutout",
    "textures": {
        "particle": "godsmith:block/ember_brazier_side",
        "side": "godsmith:block/ember_brazier_side",
        "top": "godsmith:block/ember_brazier_top",
        "fire": "godsmith:block/ember_brazier_fire",
    },
    "elements": [
        # 四条腿：外圈 2..4 / 12..14，高 0..6。腿细、留空多，侧面才看得出是「架子」
        {"from": [2, 0, 2], "to": [4, 6, 4], "faces": {"up": {"uv": [0, 0, 2, 2], "texture": "#side"}, "down": {"uv": [0, 0, 2, 2], "texture": "#side"}, "north": {"uv": [0, 0, 2, 6], "texture": "#side"}, "south": {"uv": [14, 0, 16, 6], "texture": "#side"}, "east": {"uv": [14, 0, 16, 6], "texture": "#side"}, "west": {"uv": [0, 0, 2, 6], "texture": "#side"}}},
        {"from": [12, 0, 2], "to": [14, 6, 4], "faces": {"up": {"uv": [14, 0, 16, 2], "texture": "#side"}, "down": {"uv": [14, 0, 16, 2], "texture": "#side"}, "north": {"uv": [14, 0, 16, 6], "texture": "#side"}, "south": {"uv": [0, 0, 2, 6], "texture": "#side"}, "east": {"uv": [0, 0, 2, 6], "texture": "#side"}, "west": {"uv": [14, 0, 16, 6], "texture": "#side"}}},
        {"from": [2, 0, 12], "to": [4, 6, 14], "faces": {"up": {"uv": [0, 14, 2, 16], "texture": "#side"}, "down": {"uv": [0, 14, 2, 16], "texture": "#side"}, "north": {"uv": [0, 0, 2, 6], "texture": "#side"}, "south": {"uv": [14, 0, 16, 6], "texture": "#side"}, "east": {"uv": [14, 0, 16, 6], "texture": "#side"}, "west": {"uv": [0, 0, 2, 6], "texture": "#side"}}},
        {"from": [12, 0, 12], "to": [14, 6, 14], "faces": {"up": {"uv": [14, 14, 16, 16], "texture": "#side"}, "down": {"uv": [14, 14, 16, 16], "texture": "#side"}, "north": {"uv": [14, 0, 16, 6], "texture": "#side"}, "south": {"uv": [0, 0, 2, 6], "texture": "#side"}, "east": {"uv": [0, 0, 2, 6], "texture": "#side"}, "west": {"uv": [14, 0, 16, 6], "texture": "#side"}}},
        # 盆体下段：4..12 宽，6..9 高（比翻边窄 2px，形成收腰）
        {"from": [4, 6, 4], "to": [12, 9, 12], "faces": {"up": {"uv": [4, 4, 12, 12], "texture": "#top"}, "down": {"uv": [0, 0, 16, 16], "texture": "#side"}, "north": {"uv": [0, 0, 16, 6], "texture": "#side"}, "south": {"uv": [0, 0, 16, 6], "texture": "#side"}, "east": {"uv": [0, 0, 16, 6], "texture": "#side"}, "west": {"uv": [0, 0, 16, 6], "texture": "#side"}}},
        # 盆体上段：3..13 宽，9..10 高，比下段宽一圈
        {"from": [3, 9, 3], "to": [13, 10, 13], "faces": {"up": {"uv": [3, 3, 13, 13], "texture": "#top"}, "down": {"uv": [0, 0, 16, 16], "texture": "#side"}, "north": {"uv": [0, 0, 16, 4], "texture": "#side"}, "south": {"uv": [0, 0, 16, 4], "texture": "#side"}, "east": {"uv": [0, 0, 16, 4], "texture": "#side"}, "west": {"uv": [0, 0, 16, 4], "texture": "#side"}}},
        # 外翻边：2..14 的四条框，高 10..11，向外凸出 1px
        {"from": [2, 10, 2], "to": [14, 11, 4], "faces": {"up": {"uv": [0, 0, 16, 2], "texture": "#side"}, "down": {"uv": [0, 0, 16, 2], "texture": "#side"}, "north": {"uv": [0, 0, 16, 4], "texture": "#side"}, "south": {"uv": [0, 0, 16, 4], "texture": "#side"}}},
        {"from": [2, 10, 12], "to": [14, 11, 14], "faces": {"up": {"uv": [0, 14, 16, 16], "texture": "#side"}, "down": {"uv": [0, 14, 16, 16], "texture": "#side"}, "north": {"uv": [0, 0, 16, 4], "texture": "#side"}, "south": {"uv": [0, 0, 16, 4], "texture": "#side"}}},
        {"from": [2, 10, 4], "to": [4, 11, 12], "faces": {"up": {"uv": [0, 0, 2, 16], "texture": "#side"}, "down": {"uv": [0, 0, 2, 16], "texture": "#side"}, "east": {"uv": [0, 0, 16, 4], "texture": "#side"}, "west": {"uv": [0, 0, 16, 4], "texture": "#side"}}},
        {"from": [12, 10, 4], "to": [14, 11, 12], "faces": {"up": {"uv": [14, 0, 16, 16], "texture": "#side"}, "down": {"uv": [14, 0, 16, 16], "texture": "#side"}, "east": {"uv": [0, 0, 16, 4], "texture": "#side"}, "west": {"uv": [0, 0, 16, 4], "texture": "#side"}}},
        # 炭床：4..12，顶面用炭贴图，坐在盆体上段里
        {"from": [4, 10, 4], "to": [12, 11, 12], "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#top"}, "down": {"uv": [0, 0, 16, 16], "texture": "#top"}}},
        # 火舌：两张零厚度平面，从炭面（y=11）烧到 15
        {"from": [4, 11, 8], "to": [12, 15, 8], "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#fire"}, "south": {"uv": [0, 0, 16, 16], "texture": "#fire"}}},
        {"from": [8, 11, 4], "to": [8, 15, 12], "faces": {"east": {"uv": [0, 0, 16, 16], "texture": "#fire"}, "west": {"uv": [0, 0, 16, 16], "texture": "#fire"}}},
    ],
}



# --------------------------------------------------------------------------
# 自然方块（M2-B 批 4）
# --------------------------------------------------------------------------

# 石材 12：id -> (中文, 英文, 底色, 斑点色, 可选高光色, 是否露于表面)
STONES = {
    "starfall_rock": ("星陨岩", "Starfall Rock", (52, 48, 66), (86, 78, 112), (150, 214, 226)),
    "truefire_rock": ("真火岩", "Truefire Rock", (46, 30, 26), (86, 40, 26), (206, 96, 34)),
    "frost_stone": ("霜岩", "Frost Stone", (150, 162, 176), (196, 208, 220), (232, 244, 252)),
    "deepslate_frost_stone": ("深层霜岩", "Deepslate Frost Stone", (74, 80, 92), (104, 114, 128), (168, 190, 204)),
    "abyss_stone": ("海渊岩", "Abyss Stone", (34, 66, 70), (52, 96, 98), (110, 178, 168)),
    "deepslate_abyss_stone": ("深层海渊岩", "Deepslate Abyss Stone", (34, 46, 50), (50, 70, 72), (78, 124, 118)),
    "ember_stone": ("烬岩", "Ember Stone", (46, 42, 40), (68, 58, 54), (120, 52, 34)),
    "deepslate_ember_stone": ("深层烬岩", "Deepslate Ember Stone", (40, 36, 36), (58, 52, 50), (96, 44, 30)),
    "void_stone": ("虚空岩", "Void Stone", (36, 30, 46), (56, 44, 70), (128, 96, 168)),
    "bone_stone": ("骨岩", "Bone Stone", (204, 196, 176), (226, 218, 200), (168, 156, 132)),
    "deepslate_bone_stone": ("深层骨岩", "Deepslate Bone Stone", (86, 82, 76), (112, 106, 96), (150, 140, 124)),
    "obsidian_rock": ("玄石岩", "Obsidian Rock", (26, 22, 38), (44, 36, 60), (96, 74, 140)),
}

# 土壤 4：(中文, 英文, 底色, 颗粒色)
SOILS = {
    "stardust_sand": ("星尘沙", "Stardust Sand", (198, 190, 176), (232, 228, 216)),
    "ember_ash": ("烬灰土", "Ember Ash", (62, 52, 48), (96, 74, 62), ),
    "frost_soil": ("霜原土", "Frost Soil", (120, 128, 138), (168, 178, 190)),
    "abyss_sand": ("海渊砂", "Abyss Sand", (66, 84, 84), (96, 116, 112)),
}

# 晶簇 6：id -> (中文, 英文, 光照, 晶体主色, 高光色, 掉落描述)
CLUSTERS = {
    "stardust_cluster": ("星尘晶簇", "Stardust Cluster", 10, (128, 190, 214), (236, 250, 255)),
    "ice_crystal": ("冰晶簇", "Ice Crystal", 7, (150, 206, 232), (240, 252, 255)),
    "sea_crystal": ("海晶簇", "Sea Crystal", 8, (86, 176, 158), (200, 246, 232)),
    "thunder_crystal": ("雷晶簇", "Thunder Crystal", 12, (150, 138, 220), (238, 232, 255)),
    "void_crystal": ("虚空晶簇", "Void Crystal", 6, (96, 62, 128), (176, 128, 226)),
    "bone_crystal": ("骨晶簇", "Bone Crystal", 5, (198, 190, 172), (244, 240, 228)),
}

# 植物 6：(中文, 英文, 光照, 主色, 高光色)
PLANTS = {
    "stardust_moss": ("星屑苔", "Stardust Moss", 0, (96, 150, 128), (176, 232, 208)),
    "frost_grass": ("冰刺草", "Frost Grass", 0, (150, 190, 206), (226, 246, 252)),
    "sea_tendril": ("海须", "Sea Tendril", 0, (66, 150, 132), (150, 224, 200)),
    "thunder_vine": ("雷纹藤", "Thunder Vine", 0, (128, 118, 176), (216, 206, 246)),
    "void_mycelium": ("虚空菌丝", "Void Mycelium", 3, (86, 62, 116), (150, 108, 200)),
    "ember_bloom": ("烬火花", "Ember Bloom", 5, (150, 62, 40), (246, 160, 74)),
}

# 晶簇的 5 根晶体（elements）：(x0,y0,z0, x1,y1,z1, 宽度影响 UV 缩放)
CLUSTER_SHARDS = [
    (4.0, 0.0, 5.0, 7.0, 8.0, 8.0),
    (9.0, 0.0, 8.0, 12.0, 6.0, 11.0),
    (6.0, 0.0, 9.0, 9.0, 4.0, 12.0),
    (8.0, 0.0, 3.5, 11.0, 5.0, 6.5),
    (3.0, 0.0, 8.5, 5.5, 3.0, 11.0),
]


def _stone_texture(base, spot, accent, rnd: random.Random) -> Image.Image:
    """石头：低频噪声 + 少量斑点 + 淡色高光粒，故意保持「有块面但不花」。"""
    img = _img()
    field = _value_noise(rnd, cells=3)
    for y in range(16):
        for x in range(16):
            v = field[y][x]
            if v > 0.72:
                color = _mix(base, spot, 0.55)
            elif v < 0.3:
                color = _shade(base, 0.82)
            else:
                color = base
            img.putpixel((x, y), color + (255,))
    # 斑纹：几条 2~3 格短纹，位置由 rnd 决定，重跑一致
    for _ in range(5):
        x, y = rnd.randrange(1, 15), rnd.randrange(1, 15)
        for _ in range(rnd.randint(2, 3)):
            img.putpixel((x % 16, y % 16), _mix(spot, base, 0.35) + (255,))
            x += rnd.choice((0, 1))
            y += rnd.choice((0, 1))
    # 高光粒：只点 3 颗，避免像矿
    for _ in range(3):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), _mix(accent, base, 0.45) + (255,))
    return img


def _soil_texture(base, grain, rnd: random.Random) -> Image.Image:
    """土壤：细颗粒（逐像素轻微抖动）+ 十几颗小石子，比石头更碎。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            jitter = rnd.uniform(-0.12, 0.12)
            img.putpixel((x, y), _shade(base, 1.0 + jitter) + (255,))
    for _ in range(14):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), _mix(grain, base, 0.35) + (255,))
    return img


def _cluster_texture(main, light, rnd: random.Random) -> Image.Image:
    """晶体：竖向切面条纹 + 亮边，用于 elements 模型的正/侧面。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        # 每一列一个基础亮度，制造「晶体棱」的竖条纹
        tone = _mix(main, light, 0.15 + 0.55 * abs(math.sin(x * 0.7 + 0.4)))
        for y in range(16):
            if 0 <= x <= 15 and 0 <= y <= 15:
                shade = 1.0 + 0.10 * math.sin(y * 0.9 + x * 0.5)
                img.putpixel((x, y), _shade(tone, shade) + (255,))
    for _ in range(6):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), light + (255,))
    return img


def _plant_texture(main, light, rnd: random.Random, tall: bool = False) -> Image.Image:
    """十字植物：一丛从底部向上斜长的叶片（不是一根横条的梯子）。

    第一版每片叶都画在同一行的左右两侧，16px 下看起来像「梯子」；正版草是「几根从根部长出去、
    向上收尖的叶片」，所以这里按「起点在 y=14 附近、每步 x±1 / y−1」画斜线，末端点亮。
    """
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base_x = 7.5
    fronds = rnd.randint(6, 8)
    for i in range(fronds):
        x = base_x + rnd.choice((-1.0, -0.5, 0.5, 1.0))
        y = 14.0
        direction = -1.0 if i % 2 == 0 else 1.0
        length = rnd.randint(4, 7) if not tall else rnd.randint(6, 9)
        for step in range(length):
            px, py = int(round(x)), int(round(y))
            if 0 <= px < 16 and 0 <= py < 16:
                t = step / max(1, length - 1)
                img.putpixel((px, py), _mix(_shade(main, 0.8), light, 0.15 + 0.55 * t) + (255,))
            # 越往上越往侧边倒：前 20% 直着长，之后每步横移 1
            if step > length * 0.2:
                x += direction * 0.9
            if step % 3 == 2:
                x -= direction * 0.35   # 轻微回摆，避免一条死直
            y -= 1.0
    # 根部一小撮深色，视觉上「扎在土里」
    for dx in (-1, 0, 1):
        if 0 <= int(base_x) + dx < 16:
            img.putpixel((int(base_x) + dx, 14), _shade(main, 0.6) + (255,))
    return img


def merge_tag_file(relative: str, values: list[str]) -> None:
    """把 values 合并进 `data/<relative>` 标签文件（读旧 + 去重 + 写回）。

    注意 main() 里的 merge_tag 是**局部函数**，模块级的生成函数（gen_natural）拿不到它，
    所以这里单独放一个模块级版本，两处逻辑保持一致。
    """
    path = DATA / relative
    existing = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
    merged = list(dict.fromkeys(list(existing.get("values", [])) + values))
    dump(path, {"replace": False, "values": merged})


def gen_natural() -> list[str]:
    """生成自然方块的贴图、模型、blockstate、战利品、lang、标签，返回 id 列表。"""
    ids: list[str] = []

    # ---- 石材 ----
    for sid, (zh, en, base, spot, accent) in STONES.items():
        rnd = _rng("stone", sid)
        img = _stone_texture(base, spot, accent, rnd)
        _post(sid, img).save(ASSETS / f"textures/block/{sid}.png")
        dump(ASSETS / f"models/block/{sid}.json",
             {"parent": "minecraft:block/cube_all", "textures": {"all": f"godsmith:block/{sid}"}})
        dump(ASSETS / f"models/item/{sid}.json", {"parent": f"godsmith:block/{sid}"})
        dump(ASSETS / f"blockstates/{sid}.json", {"variants": {"": {"model": f"godsmith:block/{sid}"}}})
        dump(DATA / f"godsmith/loot_table/blocks/{sid}.json",
             {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "conditions": [
                 {"condition": "minecraft:survives_explosion"}], "entries": [{"type": "minecraft:item", "name": f"godsmith:{sid}"}]}]})
        add_natural_lang(sid, zh, en)
        ids.append(sid)

    # ---- 土壤 ----
    for sid, (zh, en, base, grain) in SOILS.items():
        rnd = _rng("soil", sid)
        _post(sid, _soil_texture(base, grain, rnd)).save(ASSETS / f"textures/block/{sid}.png")
        dump(ASSETS / f"models/block/{sid}.json",
             {"parent": "minecraft:block/cube_all", "textures": {"all": f"godsmith:block/{sid}"}})
        dump(ASSETS / f"models/item/{sid}.json", {"parent": f"godsmith:block/{sid}"})
        dump(ASSETS / f"blockstates/{sid}.json", {"variants": {"": {"model": f"godsmith:block/{sid}"}}})
        dump(DATA / f"godsmith/loot_table/blocks/{sid}.json",
             {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "conditions": [
                 {"condition": "minecraft:survives_explosion"}], "entries": [{"type": "minecraft:item", "name": f"godsmith:{sid}"}]}]})
        add_natural_lang(sid, zh, en)
        ids.append(sid)

    # ---- 晶簇（elements 模型 + cutout）----
    for sid, (zh, en, light, main, hi) in CLUSTERS.items():
        rnd = _rng("cluster", sid)
        tex = _cluster_texture(main, hi, rnd)
        _post(sid, tex).save(ASSETS / f"textures/block/{sid}.png")
        elements = []
        for (x0, y0, z0, x1, y1, z1) in CLUSTER_SHARDS:
            elements.append({
                "from": [x0, y0, z0], "to": [x1, y1, z1],
                "faces": {face: {"uv": [0, 0, 16, 16], "texture": "#all"} for face in
                          ("north", "east", "south", "west", "up", "down")},
            })
        dump(ASSETS / f"models/block/{sid}.json",
             {"render_type": "minecraft:cutout", "textures": {"particle": f"godsmith:block/{sid}", "all": f"godsmith:block/{sid}"},
              "elements": elements})
        dump(ASSETS / f"models/item/{sid}.json", {"parent": f"godsmith:block/{sid}"})
        dump(ASSETS / f"blockstates/{sid}.json", {"variants": {"": {"model": f"godsmith:block/{sid}"}}})
        dump(DATA / f"godsmith/loot_table/blocks/{sid}.json", _cluster_loot(sid))
        add_natural_lang(sid, zh, en)
        ids.append(sid)

    # ---- 植物（十字模型）----
    for sid, (zh, en, light, main, hi) in PLANTS.items():
        rnd = _rng("plant", sid)
        _post(sid, _plant_texture(main, hi, rnd, tall=(sid == "thunder_vine"))).save(ASSETS / f"textures/block/{sid}.png")
        dump(ASSETS / f"models/block/{sid}.json",
             {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
              "textures": {"cross": f"godsmith:block/{sid}"}})
        dump(ASSETS / f"models/item/{sid}.json", {"parent": "minecraft:item/generated",
                                                  "textures": {"layer0": f"godsmith:block/{sid}"}})
        dump(ASSETS / f"blockstates/{sid}.json", {"variants": {"": {"model": f"godsmith:block/{sid}"}}})
        dump(DATA / f"godsmith/loot_table/blocks/{sid}.json",
             {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "conditions": [
                 {"condition": "minecraft:survives_explosion"}], "entries": [{"type": "minecraft:item", "name": f"godsmith:{sid}"}]}]})
        add_natural_lang(sid, zh, en)
        ids.append(sid)

    # 挖掘标签：石头/晶簇要镐；土壤/植物归到 shovel / hoe 由原版默认（不写标签也能挖，只是慢）
    merge_tag_file("minecraft/tags/block/mineable/pickaxe.json", [f"godsmith:{x}" for x in ids if x in STONES or x in CLUSTERS])
    merge_tag_file("minecraft/tags/block/mineable/shovel.json", [f"godsmith:{x}" for x in ids if x in SOILS])
    merge_tag_file("minecraft/tags/block/needs_diamond_tool.json",
                   ["godsmith:void_stone", "godsmith:starfall_rock"])
    return ids


def _cluster_loot(sid: str) -> dict:
    """晶簇掉落：全部不写 apply_bonus（=不吃时运）。"""
    def item(name, lo, hi):
        return {"type": "minecraft:item", "name": name,
                "functions": [{"function": "minecraft:set_count",
                               "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}
    pools = []
    if sid == "stardust_cluster":
        pools.append({"rolls": 1, "entries": [{"type": "minecraft:item", "name": "godsmith:palm_star"}]})
    elif sid == "ice_crystal":
        pools.append({"rolls": 1, "entries": [item("minecraft:blue_ice", 1, 2)]})
    elif sid == "sea_crystal":
        pools.append({"rolls": 1, "entries": [item("minecraft:prismarine_shard", 2, 4)]})
    elif sid == "bone_crystal":
        pools.append({"rolls": 1, "entries": [item("minecraft:bone_meal", 3, 3)]})
    elif sid == "thunder_crystal":
        pools.append({"rolls": 1, "entries": [{"type": "minecraft:item", "name": "godsmith:thunder_core"}]})
        pools[-1]["conditions"] = [{"condition": "minecraft:random_chance", "chance": 0.01}]
    elif sid == "void_crystal":
        pools.append({"rolls": 1, "entries": [{"type": "minecraft:item", "name": "godsmith:abyss_eye"}]})
        pools[-1]["conditions"] = [{"condition": "minecraft:random_chance", "chance": 0.01}]
    return {"type": "minecraft:block", "pools": pools}


def add_natural_lang(sid: str, zh: str, en: str) -> None:
    ZH[f"block.godsmith.{sid}"] = zh
    EN[f"block.godsmith.{sid}"] = en



# --------------------------------------------------------------------------
# 装饰方块（M2-B 批 5）
# --------------------------------------------------------------------------

# id -> (中文, 英文, kind, 主色, 次色, 自发光)
DECOR_SPECS = {
    "rusted_chain": ("锈铁链", "Rusted Chain", "chain", (78, 62, 48), (128, 96, 62), 0),
    "brass_pipe": ("黄铜管", "Brass Pipe", "pillar", (168, 132, 52), (206, 168, 74), 0),
    "iron_grate": ("铁格栅", "Iron Grate", "grate", (120, 122, 128), (86, 88, 94), 0),
    "bone_fence": ("骨栅栏", "Bone Fence", "fence", (198, 190, 168), (150, 140, 118), 0),
    "rune_plate_forge": ("锻造符文板", "Forge Rune Plate", "plate", (72, 62, 56), (232, 140, 62), 7),
    "rune_plate_ward": ("守护符文板", "Ward Rune Plate", "plate", (62, 66, 74), (120, 200, 255), 5),
    "rune_plate_storm": ("风暴符文板", "Storm Rune Plate", "plate", (58, 58, 70), (186, 150, 255), 9),
    "rune_plate_void": ("虚空符文板", "Void Rune Plate", "plate", (48, 42, 56), (160, 96, 220), 4),
    "forge_banner": ("熔炉旗", "Forge Banner", "plate", (96, 40, 34), (224, 176, 80), 0),
    "mold_rack": ("模具架", "Mold Rack", "stand", (120, 86, 52), (86, 60, 36), 0),
    "quenching_basin": ("淬火池", "Quenching Basin", "low", (78, 82, 88), (86, 150, 190), 0),
    "anvil_stand": ("铁砧座", "Anvil Stand", "stand", (92, 88, 84), (56, 54, 52), 0),
    "coal_pile": ("煤堆", "Coal Pile", "low", (42, 40, 42), (18, 18, 20), 0),
    "slag_heap": ("矿渣堆", "Slag Heap", "low", (72, 66, 60), (110, 96, 80), 0),
    "cracked_tile": ("裂瓦", "Cracked Tile", "plate", (86, 82, 78), (44, 42, 40), 0),
    "rubble": ("碎石", "Rubble", "low", (108, 104, 98), (72, 70, 66), 0),
}

# 矮方块的高度（像素），其余 kind 固定
DECOR_HEIGHTS = {
    "quenching_basin": 10.0,
    "coal_pile": 8.0,
    "slag_heap": 7.0,
    "rubble": 5.0,
}


def _chain_texture(main, light, rnd: random.Random) -> Image.Image:
    """链环：竖着排的三个椭圆环，背景透明（靠 cutout 渲染层）。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for cy in (2, 8, 14):
        for x in range(16):
            for y in range(16):
                dx = abs(x - 7.5) / 3.0
                dy = abs(y - cy) / 2.6
                d = dx * dx + dy * dy
                if d <= 1.0:
                    shade = 1.0 + 0.25 * (0.5 - dy) - 0.2 * dx
                    img.putpixel((x, y), _shade(_mix(main, light, 0.25), shade) + (255,))
    for _ in range(4):
        x, y = rnd.randrange(16), rnd.randrange(16)
        if img.getpixel((x, y))[3] > 0:
            img.putpixel((x, y), light + (255,))
    return img


def _pipe_texture(main, light, rnd: random.Random) -> Image.Image:
    """铜管：横向两道箍 + 竖向拉丝 + 高光边。"""
    img = _img()
    for y in range(16):
        base = main if 2 <= y <= 13 else _shade(main, 0.78)
        if y in (4, 5, 10, 11):
            base = _mix(main, light, 0.55)
        for x in range(16):
            jitter = 0.04 * math.sin(x * 0.8 + y * 0.3)
            img.putpixel((x, y), _shade(base, 1.0 + jitter) + (255,))
    for x in (0, 15):
        for y in range(16):
            img.putpixel((x, y), _shade(main, 0.7) + (255,))
    for y in range(2, 14):
        img.putpixel((2, y), light + (255,))
    return img


def _grate_texture(main, dark, rnd: random.Random) -> Image.Image:
    """铁格栅：整齐的方孔 + 孔内壁阴影 + 金属条高光。背景透明（cutout）。"""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for gy in range(0, 16, 5):
        for gx in range(0, 16, 5):
            for y in range(gy, min(gy + 5, 16)):
                for x in range(gx, min(gx + 5, 16)):
                    lx, ly = x - gx, y - gy
                    # 5×5 一格：中间 3×3 是孔，四周 1px 是金属条
                    if 1 <= lx <= 3 and 1 <= ly <= 3:
                        continue
                    if lx == 0 or ly == 0:
                        color = _mix(main, (255, 255, 255), 0.22)   # 左上受光
                    elif lx == 4 or ly == 4:
                        color = _shade(dark, 1.05)                  # 右下背光
                    else:
                        color = main
                    img.putpixel((x, y), color + (255,))
            # 孔的内壁：上/左暗、下/右亮，看起来是"有厚度"的镂空
            for i in range(1, 4):
                if gx + 1 < 16 and gy + i < 16:
                    img.putpixel((gx + 1, gy + i), _shade(dark, 0.8) + (255,))
                if gx + 4 < 16 and gy + i < 16:
                    img.putpixel((gx + 4, gy + i), _shade(main, 0.9) + (255,))
            for i in range(1, 4):
                if gy + 1 < 16 and gx + i < 16:
                    img.putpixel((gx + i, gy + 1), _shade(dark, 0.85) + (255,))
                if gy + 4 < 16 and gx + i < 16:
                    img.putpixel((gx + i, gy + 4), _shade(main, 0.95) + (255,))
    return img


def _pipe_texture(main, light, rnd: random.Random) -> Image.Image:
    """铜管侧面：竖向拉丝 + 两道箍，左右两侧各 2px 暗边，保证相邻管拼接不出竖缝。"""
    img = _img()
    for y in range(16):
        base = main
        if y in (1, 2, 13, 14):
            base = _mix(main, light, 0.45)          # 箍
        for x in range(16):
            jitter = 0.05 * math.sin(x * 0.7 + y * 0.35)
            img.putpixel((x, y), _shade(base, 1.0 + jitter) + (255,))
    for x in (0, 1, 14, 15):
        for y in range(16):
            img.putpixel((x, y), _shade(main, 0.82 + 0.04 * (x in (0, 15))) + (255,))
    return img


def _pipe_top(main, light, rnd: random.Random) -> Image.Image:
    """铜管端面：同心环（内孔 + 三圈铜壁），与侧面的箍在亮度上对齐，拼起来不像"两截"。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d <= 2.2:
                img.putpixel((x, y), _shade(main, 0.55) + (255,))       # 内孔暗
            elif d <= 3.4:
                img.putpixel((x, y), _shade(main, 0.78) + (255,))
            elif d <= 7.6:
                tone = _mix(main, light, 0.30 if (x + y) % 7 < 3 else 0.10)
                img.putpixel((x, y), _shade(tone, 1.0 + 0.05 * math.sin(d * 2.0)) + (255,))
            else:
                img.putpixel((x, y), _shade(main, 0.85) + (255,))
    for i in range(16):
        img.putpixel((i, 0), _shade(main, 0.7) + (255,))
        img.putpixel((0, i), _shade(main, 0.7) + (255,))
    return img


def _basin_texture(stone, water, rnd: random.Random) -> Image.Image:
    """淬火池：外圈石沿（受光/背光）+ 内壁一圈暗影 + 水面。石与水之间要有过渡，不能一刀切。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            if x < 2 or x > 13 or y < 2 or y > 13:
                # 石沿：左上亮、右下暗
                shade = 1.06 if (x + y) < 16 else 0.9
                img.putpixel((x, y), _shade(stone, shade * rnd.uniform(0.97, 1.03)) + (255,))
            elif x in (2, 13) or y in (2, 13):
                img.putpixel((x, y), _shade(stone, 0.72) + (255,))      # 池壁阴影
            else:
                depth = math.hypot(x - 7.5, y - 7.5) / 6.0
                color = _mix(_mix(stone, water, 0.35), water, min(1.0, depth * 1.4))
                img.putpixel((x, y), color + (255,))
    for x in range(4, 12):
        img.putpixel((x, 4), _shade(water, 1.35) + (255,))              # 水面高光条
    return img


def _plate_texture(main, glow, rnd: random.Random, kind: str) -> Image.Image:
    """符文板 / 旗帜 / 裂瓦：满格底面 + 中央符号。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            jitter = rnd.uniform(-0.05, 0.05)
            img.putpixel((x, y), _shade(main, 1.0 + jitter) + (255,))
    if kind == "rune":
        # 外框 + 中央符文（八向刻线），四个类型用不同的符号，别让它们长得一样
        for i in range(2, 14):
            img.putpixel((i, 2), _shade(main, 1.35) + (255,))
            img.putpixel((i, 13), _shade(main, 0.75) + (255,))
            img.putpixel((2, i), _shade(main, 1.2) + (255,))
            img.putpixel((13, i), _shade(main, 0.8) + (255,))
        for (x, y) in ((7, 5), (8, 5), (7, 6), (8, 6), (7, 9), (8, 9), (7, 10), (8, 10),
                       (5, 7), (5, 8), (10, 7), (10, 8)):
            img.putpixel((x, y), glow + (255,))
    elif kind == "banner":
        for y in range(3, 15):
            for x in range(4, 12):
                img.putpixel((x, y), _shade(main, 1.05) + (255,))
        for (x, y) in ((7, 5), (8, 5), (7, 6), (8, 6), (6, 7), (9, 7), (7, 8), (8, 8),
                       (6, 9), (9, 9), (7, 10), (8, 10), (7, 11), (8, 11)):
            img.putpixel((x, y), glow + (255,))
        for x in range(4, 12):
            img.putpixel((x, 2), glow + (255,))
    elif kind == "cracked":
        # 裂瓦：几条从中心散开的暗缝
        cx, cy = 7, 7
        for angle in (0.6, 2.2, 3.9, 5.4):
            x, y = float(cx), float(cy)
            for _ in range(6):
                x += math.cos(angle)
                y += math.sin(angle)
                px, py = int(round(x)), int(round(y))
                if 1 <= px <= 14 and 1 <= py <= 14:
                    img.putpixel((px, py), glow + (255,))
    return img


def _heap_texture(main, dark, rnd: random.Random) -> Image.Image:
    """堆状物（煤堆/矿渣/碎石）：不规则石粒 + 暗缝隙。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), _shade(main, rnd.uniform(0.85, 1.12)) + (255,))
    for _ in range(22):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), dark + (255,))
    for _ in range(10):
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), _shade(main, 1.25) + (255,))
    return img


def _basin_texture(stone, water, rnd: random.Random) -> Image.Image:
    """淬火池：外圈石台 + 内部水面（水面用两层蓝 + 一条高光，别用噪点）。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            if x < 2 or x > 13 or y < 2 or y > 13:
                img.putpixel((x, y), _shade(stone, rnd.uniform(0.9, 1.1)) + (255,))
            else:
                depth = (x - 2) / 11.0
                color = _mix(_shade(water, 0.8), _shade(water, 1.15), depth)
                img.putpixel((x, y), color + (255,))
    for x in range(3, 13):
        img.putpixel((x, 3), _shade(water, 1.4) + (255,))
        img.putpixel((x, 12), _shade(stone, 1.05) + (255,))
    return img


def _chain_texture_rust() -> Image.Image:
    """锈铁链贴图 = 原版 chain.png 的**像素布局** + 锈色重染。

    原版链贴图只在 x=0..5 的窄条里有像素，其余全透明——因为模型的两张面对
    UV 只取 `[3,0,0,16]` 与 `[0,0,3,16]` 这两条窄带。第一版自己画了一条居中的竖条，
    结果模型采样到的是透明区，链子在游戏里「看不见 / 只剩一点点影子」。
    所以这里直接读原版贴图，按亮度映射到锈色，布局 100% 保持原样。
    """
    base = vanilla_texture("block/chain.png")
    # 原版链贴图只用 3 档亮度（暗/中/亮），4 档锈色重染后实际只剩 3 色 —— 体检判「缺高光」。
    # 改成 5 档并按 5 档分桶：暗坑 / 主体 / 亮边 / 高光，另有一档更深的接缝色给内侧。
    ramp = [(44, 22, 12), (86, 44, 22), (126, 68, 32), (172, 108, 56), (206, 148, 96)]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            r, g, b, a = base.getpixel((x, y))
            if a == 0:
                continue
            lum = (r * 0.299 + g * 0.587 + b * 0.114) / 255.0
            index = min(4, max(0, int(lum * 5)))
            color = ramp[index]
            # 稀稀落落地压几个暗坑，读起来是「锈蚀」，不是「一块铁」
            if (x * 7 + y * 11) % 23 == 0:
                color = tuple(max(0, c - 22) for c in color)
            img.putpixel((x, y), color + (255,))
    return img


def _bone_texture(main, second, rnd: random.Random) -> Image.Image:
    """骨栅栏：光滑象牙面 + 极轻的骨纹与颗粒（不能像之前那样满屏噪点）。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            grain = 0.04 * math.sin(y * 2.1 + x * 0.6) + 0.03 * math.sin(x * 1.3 - y * 0.9)
            img.putpixel((x, y), _shade(main, 1.0 + grain) + (255,))
    # 三处极淡的骨孔，位置固定，避免"脏"
    for (x, y) in ((4, 5), (11, 9), (7, 13)):
        img.putpixel((x, y), _shade(second, 1.05) + (255,))
    return img


def _rack_texture(main, second, rnd: random.Random) -> Image.Image:
    """模具架：木框 + 三个深色模具槽，槽口左上受光。"""
    img = _fill_wood(main, second, rnd)
    frame = _shade(second, 0.8)
    for x in range(16):
        for y in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            if edge == 0:
                img.putpixel((x, y), frame + (255,))
            elif edge == 1:
                img.putpixel((x, y), _shade(main, 1.12) + (255,))
    for slot_y in (4, 8, 12):
        for x in range(4, 12):
            img.putpixel((x, slot_y + 1), _shade(second, 0.45) + (255,))
            img.putpixel((x, slot_y), _shade(second, 0.75) + (255,))
    return img


def _anvil_stand_texture(main, second, rnd: random.Random) -> Image.Image:
    """铁砧座：平滑铁面 + 上沿高光 + 四角铆钉，不要满屏噪点。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            # 纵向极缓的明暗，模拟铁块受光
            shade = 1.0 + 0.10 * math.cos((x - 7.5) / 8.0) - 0.04 * (y / 16.0)
            img.putpixel((x, y), _shade(main, shade) + (255,))
    for x in range(16):
        img.putpixel((x, 1), _shade(main, 1.22) + (255,))
        img.putpixel((x, 14), _shade(second, 0.9) + (255,))
    for (x, y) in ((3, 4), (12, 4), (3, 11), (12, 11)):
        img.putpixel((x, y), _shade(second, 1.35) + (255,))
    return img


def _chain_item_texture() -> Image.Image:
    """物品栏用的链子图标：照原版 item/chain.png 的布局重染锈色（居中、细长，14 格高）。"""
    base = vanilla_texture("item/chain.png")
    ramp = [(52, 26, 14), (92, 46, 22), (130, 70, 32), (170, 106, 54)]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            r, g, b, a = base.getpixel((x, y))
            if a == 0:
                continue
            lum = (r * 0.299 + g * 0.587 + b * 0.114) / 255.0
            index = 0 if lum < 0.30 else (1 if lum < 0.55 else (2 if lum < 0.80 else 3))
            img.putpixel((x, y), ramp[index] + (255,))
    return img


def _decor_textures() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    for did, (zh, en, kind, main, second, light) in DECOR_SPECS.items():
        rnd = _rng("decor", did)
        if kind == "chain":
            img = _chain_texture_rust()
        elif kind == "pillar":
            img = _pipe_texture(main, second, rnd)
            out[did + "_top"] = _pipe_top(main, second, _rng("decor_top", did))
        elif kind == "grate":
            img = _grate_texture(main, second, rnd)
        elif kind == "fence":
            img = _bone_texture(main, second, rnd) if did == "bone_fence" else _fill_wood(main, second, rnd)
        elif kind == "plate":
            if did == "cracked_tile":
                img = _plate_texture(main, second, rnd, "cracked")
            elif did == "forge_banner":
                img = _plate_texture(main, second, rnd, "banner")
            else:
                img = _plate_texture(main, second, rnd, "rune")
        elif did == "quenching_basin":
            img = _basin_texture(main, second, rnd)
        elif did == "mold_rack":
            img = _rack_texture(main, second, rnd)
        elif did == "anvil_stand":
            img = _anvil_stand_texture(main, second, rnd)
        else:  # low
            img = _heap_texture(main, second, rnd)
        out[did] = img
    return out


def _fill_wood(main, second, rnd: random.Random) -> Image.Image:
    """骨栅栏用的木纹（横向纹理 + 两端结疤）。"""
    img = _img()
    for y in range(16):
        for x in range(16):
            stripe = 0.06 * math.sin(y * 1.7 + x * 0.15)
            img.putpixel((x, y), _shade(main, 1.0 + stripe) + (255,))
    for y in (3, 11):
        for x in range(3, 13):
            img.putpixel((x, y), second + (255,))
    return img


def _decor_model(did: str) -> dict:
    """按 kind 生成 block 模型。"""
    zh, en, kind, main, second, light = DECOR_SPECS[did]
    tex = f"godsmith:block/{did}"
    if kind == "chain":
        # 直接复刻原版 chain 的几何：两条 45° 旋转的薄片，纵向贯穿整格
        model = vanilla_model("chain")
        model = retarget(model, {"minecraft:block/chain": f"godsmith:block/{did}"})
        model["textures"] = {"particle": tex, "all": tex}
        model["render_type"] = "minecraft:cutout"
        return model
    if kind == "pillar":
        return {"parent": "minecraft:block/cube_column",
                "textures": {"side": tex, "end": f"godsmith:block/{did}_top"}}
    if kind == "grate":
        return {"render_type": "minecraft:cutout", "parent": "minecraft:block/cube_all",
                "textures": {"all": tex}}
    if kind == "plate":
        return {"parent": "minecraft:block/cube_all", "textures": {"all": tex}}
    if kind == "stand":
        return {"render_type": "minecraft:cutout", "textures": {"particle": tex, "all": tex},
                "elements": [
                    {"from": [1, 0, 1], "to": [3, 14, 3], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all"} for f in ("north", "east", "south", "west", "up", "down")}},
                    {"from": [13, 0, 1], "to": [15, 14, 3], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all"} for f in ("north", "east", "south", "west", "up", "down")}},
                    {"from": [1, 0, 13], "to": [3, 14, 15], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all"} for f in ("north", "east", "south", "west", "up", "down")}},
                    {"from": [13, 0, 13], "to": [15, 14, 15], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all"} for f in ("north", "east", "south", "west", "up", "down")}},
                    {"from": [1, 11, 1], "to": [15, 13, 15], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#all"} for f in ("north", "east", "south", "west", "up", "down")}},
                ]}
    # low：真正的矮方块 —— 模型只到 height 像素，侧面 UV 按高度裁（顶部占 1/4，余下是侧面）
    height = DECOR_HEIGHTS.get(did, 8.0)
    v_side = min(16.0, round(height))          # 侧面在贴图里占多少行
    return {"textures": {"particle": tex, "side": tex, "top": tex, "bottom": tex},
            "elements": [{
                "from": [0, 0, 0], "to": [16, height, 16],
                "faces": {
                    "north": {"uv": [0, 16 - v_side, 16, 16], "texture": "#side"},
                    "south": {"uv": [0, 16 - v_side, 16, 16], "texture": "#side"},
                    "east": {"uv": [0, 16 - v_side, 16, 16], "texture": "#side"},
                    "west": {"uv": [0, 16 - v_side, 16, 16], "texture": "#side"},
                    "up": {"uv": [0, 0, 16, 16], "texture": "#top"},
                    "down": {"uv": [0, 0, 16, 16], "texture": "#bottom"},
                },
            }]}


def gen_decor_batch5() -> list[str]:
    """生成 16 个装饰方块的贴图、模型、blockstate、战利品、lang、标签。"""
    ids: list[str] = []
    textures = _decor_textures()
    for name, img in textures.items():
        _post(name, img).save(ASSETS / f"textures/block/{name}.png")

    for did, (zh, en, kind, main, second, light) in DECOR_SPECS.items():
        dump(ASSETS / f"models/block/{did}.json", _decor_model(did))
        if kind == "fence":
            # 栅栏用原版的 post/side/inventory 三件套
            for suffix, parent in (("_post", "minecraft:block/fence_post"),
                                   ("_side", "minecraft:block/fence_side"),
                                   ("_inventory", "minecraft:block/fence_inventory")):
                dump(ASSETS / f"models/block/{did}{suffix}.json",
                     {"parent": parent, "textures": {"texture": f"godsmith:block/{did}"}})
            dump(ASSETS / f"models/item/{did}.json", {"parent": f"godsmith:block/{did}_inventory"})
            mapping = {
                "minecraft:block/oak_fence_post": f"godsmith:block/{did}_post",
                "minecraft:block/oak_fence_side": f"godsmith:block/{did}_side",
                "minecraft:block/oak_fence_inventory": f"godsmith:block/{did}_inventory",
            }
            dump(ASSETS / f"blockstates/{did}.json", retarget(vanilla_blockstate("oak_fence"), mapping))
        elif kind == "chain":
            # 原版 chain 的旋转不是 x:90/y:90，直接抄它的 blockstate 再换模型名。
            # 物品图标不能用方块贴图：方块贴图的像素只在 x=0..5 的窄条里（模型 UV 只采那两条带），
            # 直接当 layer0 会得到「左边一条竖线」。要单独生成一张居中的 item 贴图。
            dump(ASSETS / f"models/item/{did}.json", {"parent": "minecraft:item/generated",
                                                      "textures": {"layer0": f"godsmith:item/{did}"}})
            dump(ASSETS / f"blockstates/{did}.json",
                 retarget(vanilla_blockstate("chain"), {"minecraft:block/chain": f"godsmith:block/{did}"}))
        elif kind == "pillar":
            dump(ASSETS / f"models/item/{did}.json", {"parent": f"godsmith:block/{did}"})
            variants = {}
            # 与原版 oak_log 一致：cube_column 是竖着的，转到 x 轴要 x:90 + y:90，转到 z 轴只要 x:90。
            for axis, rot in (("y", {}), ("x", {"x": 90, "y": 90}), ("z", {"x": 90})):
                entry = {"model": f"godsmith:block/{did}"}
                entry.update(rot)
                variants[f"axis={axis}"] = entry
            dump(ASSETS / f"blockstates/{did}.json", {"variants": variants})
        else:
            dump(ASSETS / f"models/item/{did}.json", {"parent": f"godsmith:block/{did}"})
            dump(ASSETS / f"blockstates/{did}.json",
                 {"variants": {"": {"model": f"godsmith:block/{did}"}}})

        dump(DATA / f"godsmith/loot_table/blocks/{did}.json",
             {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0,
              "conditions": [{"condition": "minecraft:survives_explosion"}],
              "entries": [{"type": "minecraft:item", "name": f"godsmith:{did}"}]}]})
        ZH[f"block.godsmith.{did}"] = zh
        EN[f"block.godsmith.{did}"] = en
        ids.append(did)

    stone_ids = [f"godsmith:{d}" for d in ids if d not in ("bone_fence", "coal_pile", "slag_heap", "rubble")]
    merge_tag_file("minecraft/tags/block/mineable/pickaxe.json", stone_ids)
    merge_tag_file("minecraft/tags/block/mineable/axe.json",
                   [f"godsmith:{d}" for d in ("bone_fence", "mold_rack")])
    # FenceBlock#isSameFence 判的是 BlockTags.FENCES；缺这条，骨栅栏谁也不连
    merge_tag_file("minecraft/tags/block/fences.json", ["godsmith:bone_fence"])
    merge_tag_file("minecraft/tags/item/fences.json", ["godsmith:bone_fence"])
    return ids


def gen_decor() -> list[str]:
    """生成 6 盏灯与 7 态祭坛的资源，返回它们的方块 id 列表（供标签/自检使用）。"""
    ids: list[str] = []
    for (lamp_id, (zh, en, light, pal, core)) in LAMPS.items():
        dump(ASSETS / "blockstates" / f"{lamp_id}.json", {"variants": {"": {"model": f"godsmith:block/{lamp_id}"}}})
        if lamp_id == "ember_brazier":
            # 火盆是「真正的火盆」：四条腿 + 盆体 + 盆沿 + 交叉火焰面，不是满格方块
            dump(ASSETS / "models" / "block" / f"{lamp_id}.json", BRAZIER_MODEL)
        else:
            dump(ASSETS / "models" / "block" / f"{lamp_id}.json",
                 {"parent": "minecraft:block/cube_all", "textures": {"all": f"godsmith:block/{lamp_id}"}})
        dump(ASSETS / "models" / "item" / f"{lamp_id}.json", {"parent": f"godsmith:block/{lamp_id}"})
        dump(DATA / "godsmith" / "loot_table" / "blocks" / f"{lamp_id}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1.0, "bonus_rolls": 0.0, "entries": [{
                "type": "minecraft:item", "name": f"godsmith:{lamp_id}",
                "functions": [{"function": "minecraft:explosion_decay"}],
            }]}],
            "random_sequence": f"godsmith:blocks/{lamp_id}",
        })
        ZH[f"block.godsmith.{lamp_id}"] = zh
        EN[f"block.godsmith.{lamp_id}"] = en
        ids.append(lamp_id)

    # 祭坛：一个 id + boss=0..6 七个变体，模型只换顶面贴图
    variants = {f"boss={i}": {"model": f"godsmith:block/{ALTAR_ID}_{i}"} for i in range(len(ALTAR_BOSSES))}
    dump(ASSETS / "blockstates" / f"{ALTAR_ID}.json", {"variants": variants})
    for i, (boss_id, zh, en, color) in enumerate(ALTAR_BOSSES):
        dump(ASSETS / "models" / "block" / f"{ALTAR_ID}_{i}.json", {
            "parent": "minecraft:block/cube_bottom_top",
            "textures": {
                "side": "godsmith:block/forge_altar_side",
                "top": f"godsmith:block/forge_altar_top_{i}",
                "bottom": "godsmith:block/forge_altar_side",
            },
        })
    dump(ASSETS / "models" / "item" / f"{ALTAR_ID}.json", {"parent": f"godsmith:block/{ALTAR_ID}_0"})
    dump(DATA / "godsmith" / "loot_table" / "blocks" / f"{ALTAR_ID}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1.0, "bonus_rolls": 0.0, "entries": [{
            "type": "minecraft:item", "name": f"godsmith:{ALTAR_ID}",
            "functions": [{"function": "minecraft:explosion_decay"}],
        }]}],
        "random_sequence": f"godsmith:blocks/{ALTAR_ID}",
    })
    ZH[f"block.godsmith.{ALTAR_ID}"] = "神匠祭坛"
    EN[f"block.godsmith.{ALTAR_ID}"] = "Godsmith Altar"
    for i, (boss_id, zh, en, color) in enumerate(ALTAR_BOSSES):
        ZH[f"altar.godsmith.{boss_id}"] = zh
        EN[f"altar.godsmith.{boss_id}"] = en
    ids.append(ALTAR_ID)
    return ids


def merge_lang() -> None:
    for name, table in (("zh_cn", ZH), ("en_us", EN)):
        path = ASSETS / "lang" / f"{name}.json"
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
        data.update(table)
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# 预览
# ---------------------------------------------------------------------------
def preview(textures: dict[str, Image.Image]) -> None:
    names = sorted(textures)
    scale = 6
    cell = 16 * scale + 6
    cols = 6
    rows = math.ceil(len(names) / cols)
    sheet = Image.new("RGBA", (cols * cell + 6, rows * cell + 6), (32, 34, 38, 255))
    for i, name in enumerate(names):
        img = textures[name].resize((16 * scale, 16 * scale), Image.NEAREST)
        sheet.paste(img, ((i % cols) * cell + 6, (i // cols) * cell + 6), img)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    sheet.save(PREVIEW / "blocks_batch1.png")
    print(f"  + {PREVIEW / 'blocks_batch1.png'}")


# ---------------------------------------------------------------------------
def cleanup_stale() -> None:
    """删掉改名后遗留的旧模型（例如曾经的 <fam>_stairs_stairs_inner）。

    旧 JSON 留在包里不会报错，只会在某个朝向的楼梯上显示成缺失模型（紫黑格），
    很难和「模型写错」区分，所以生成前统一清一遍。
    """
    models = ROOT / "src/main/resources/assets/godsmith/models/block"
    for path in sorted(models.glob("*_stairs_stairs*.json")):
        path.unlink()
        print(f"  - removed stale model {path.name}")


# ==========================================================================
# 功能方块（M2-B 批 6）：封印块 / 钥匙孔 / 战旗柱 / 风箱
# --------------------------------------------------------------------------
# 这一批只做「外观 + 状态」，不带玩法逻辑（破坏解封印、给熔炉加速等都属 M2-C）。
# 但**状态属性现在就要定下来**：封印块的 locked、钥匙孔/风箱的 facing、战旗柱的 axis，
# 少一个后期就要改 blockstate 变体数，等于把已经摆好的结构全打乱。
# ==========================================================================

# id -> (中文, 英文, kind, 主色, 次色, 自发光)
FUNCTION_SPECS = {
    "seal_block": ("封印块", "Seal Block", "seal", (76, 60, 82), (168, 96, 200), 0),
    "keyhole": ("钥匙孔", "Keyhole", "keyhole", (126, 96, 56), (46, 40, 34), 0),
    "arena_banner_core": ("战旗柱", "Arena Banner Core", "banner", (58, 34, 40), (222, 176, 72), 4),
    "forge_bellows": ("风箱", "Forge Bellows", "bellows", (108, 74, 44), (168, 132, 52), 0),
}


def _function_seal(main, rune, open_state: bool) -> Image.Image:
    """封印块：暗紫铜底 + 中央符文方框，四角铆钉。

    open_state=True 时符文熄灭、方框变成一道横线 —— 「已解封」要能一眼看出来，
    否则玩家只能靠 tooltip 猜这块封印还锁着没有。

    色数口径（贴图规范 4~6 色）：底色 dk/md/lt + 符文 fr/cr = **5 色**，两态同底色、
    只有符文两档不同。刻意不用值噪声——连续明暗会把色数顶到 9~10，而这块是
    「人造金属板」，要的是干净斜面而不是石头那种团块感。
    """
    img = _img()
    # 底色 3 档（暗边 / 板面 / 左上斜面）
    dk = _shade(main, 0.62)
    md = main
    lt = _shade(main, 1.30)
    # 符文 2 档：上锁=亮紫（芯更亮），解封=灰紫刻痕（残火略亮一点，读作「刚熄」）
    if open_state:
        fr = _mix(main, rune, 0.20)
        cr = _mix(main, rune, 0.38)
    else:
        fr = rune
        cr = _shade(rune, 1.32)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), md + (255,))
    # 1px 暗边（原版方块习惯：四边压一档，看起来像一块有厚度的板）
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            img.putpixel((x, y), dk + (255,))
    # 左上 1px 高光斜面（光源约定左上）；右下不再另加暗，暗边已经够厚
    for i in range(1, 15):
        img.putpixel((i, 1), lt + (255,))
        img.putpixel((1, i), lt + (255,))
    # 四角铆钉：左上两颗吃光、右下两颗背光——同一块板上的球面受光
    for (x, y, c) in ((2, 2, lt), (13, 2, lt), (2, 13, dk), (13, 13, dk)):
        img.putpixel((x, y), c + (255,))
    # 中央符文阵：外圈 8×8 环 + 内圈 4×4 环（同心方环，切角）+ 中心亮芯
    for i in range(5, 11):
        img.putpixel((i, 4), fr + (255,))
        img.putpixel((i, 11), fr + (255,))
        img.putpixel((4, i), fr + (255,))
        img.putpixel((11, i), fr + (255,))
    if open_state:
        # 解封：内圈消失，只剩外圈 + 中心一道熄灭的横线（4×2 比 1px 更读得出「断了」）
        for x in range(6, 10):
            img.putpixel((x, 7), cr + (255,))
            img.putpixel((x, 8), cr + (255,))
    else:
        # 上锁：内圈（4×4 方环）+ 2×2 亮芯 —— 两层环 + 亮芯才有「法阵在运转」的感觉；
        # 用 2px 十字填满 8×8 内腔会把外圈吃掉，远看只剩一个大加号（第一版实测）
        for i in range(6, 10):
            img.putpixel((i, 6), fr + (255,))
            img.putpixel((i, 9), fr + (255,))
            img.putpixel((6, i), fr + (255,))
            img.putpixel((9, i), fr + (255,))
        for (x, y) in ((7, 7), (8, 7), (7, 8), (8, 8)):
            img.putpixel((x, y), cr + (255,))
    return img


# ---------------- 钥匙孔：真开孔几何（模型 / 碰撞 / 贴图同源） ----------------
# 面板范围与锁孔形状都写在这里，四个函数共用：
#   keyhole_cells()      → 锁孔占据的像素格（既没有面、也没有碰撞）
#   keyhole_bars()       → 「面板减锁孔」的矩形分解（6 根边框条）
#   _function_keyhole()  → 按同一套格子画贴图
#   _function_model()    → 按同一套矩形生成 elements
# 坐标单位 = 贴图像素 = 方块 1/16，所以正面 uv 可以 1:1 取样、不会缩放。
KEYHOLE_PLATE = (3, 3, 13, 13)      # 面板 x1,y1,x2,y2（半开区间，即占 3..12 共 10 格）
KEYHOLE_SHAFT = (7, 5, 9, 8)        # 锁杆槽：2 宽 × 3 高
KEYHOLE_HEAD = (6, 8, 10, 11)       # 钥匙圆头：4 宽 × 3 高（比槽宽 2 格，做出「钥匙孔」剪影）


def keyhole_cells() -> set[tuple[int, int]]:
    """锁孔占据的像素格。这些格子**不生成任何面**，所以孔是真的通的。"""
    cells: set[tuple[int, int]] = set()
    for (x1, y1, x2, y2) in (KEYHOLE_SHAFT, KEYHOLE_HEAD):
        for y in range(y1, y2):
            for x in range(x1, x2):
                cells.add((x, y))
    return cells


def keyhole_bars() -> list[tuple[int, int, int, int]]:
    """「面板减锁孔」的矩形分解：逐行找连续实心段，上下两行段完全一致就合并。

    T 形锁孔会得到 6 根条：底边 / 锁杆左 / 锁杆右 / 圆头左 / 圆头右 / 顶边。
    用分解而不是手写 6 组坐标，是为了改 KEYHOLE_SHAFT/HEAD 时模型与碰撞自动跟着变。
    """
    px1, py1, px2, py2 = KEYHOLE_PLATE
    hole = keyhole_cells()
    rows: list[list[tuple[int, int]]] = []
    for y in range(py1, py2):
        segs: list[tuple[int, int]] = []
        start = None
        for x in range(px1, px2 + 1):
            solid = x < px2 and (x, y) not in hole
            if solid and start is None:
                start = x
            elif not solid and start is not None:
                segs.append((start, x))
                start = None
        rows.append(segs)
    bars: list[tuple[int, int, int, int]] = []
    prev: list[tuple[tuple[int, int], int]] = []   # [(该行第 i 段的起止, bars 里的下标)]
    for y, segs in zip(range(py1, py2), rows):
        cur: list[tuple[tuple[int, int], int]] = []
        for i, (a, b) in enumerate(segs):
            # 上一行同序号的那一段如果起止完全一致，就把那根条往下延长一行
            if i < len(prev) and prev[i][0] == (a, b):
                bi = prev[i][1]
                bars[bi] = (a, bars[bi][1], b, y + 1)
            else:
                bars.append((a, y, b, y + 1))
                bi = len(bars) - 1
            cur.append(((a, b), bi))
        prev = cur
    return bars


def _function_keyhole(main, hole) -> Image.Image:
    """钥匙孔面板：铜板 3 档 + **真开孔**（锁孔位置没有面、也没有碰撞）。

    孔不是画出来的：模型 elements 与 Java `KeyholeBlock.SHAPE` 都来自 `keyhole_bars()`，
    贴图只是「按同一套格子铺色」。孔内仍然涂成暗色，只为了粒子取样与「万一以后改回平面
    模型」时不露馅——正常渲染时没有任何面会采样孔里的像素。

    【y 轴方向】几何用模型坐标（y 向上，3..13），贴图 PNG 的 v 向下，两者差一个
    `16 - y` 的镜像（见 `_function_model` 里 uv 的 `v` 翻转说明）。所以这里所有坐标都
    先在模型空间算，最后统一 `py = 16 - y` 落到 PNG —— 直接拿模型 y 当 PNG 行号写，
    贴图会上下颠倒（第一版就是这样：钥匙圆头跑到了下面）。

    色数口径：板面 md / 左上斜面 lt / 外框暗 dk / 孔沿高光 hl / 孔内 bore = **5 色**。
    """
    px1, py1, px2, py2 = KEYHOLE_PLATE
    img = _img()
    dk = _shade(main, 0.55)
    md = main
    lt = _shade(main, 1.26)
    hl = _shade(main, 1.55)          # 孔沿高光：比板面亮两档，才看得出「挖进去」
    bore = hole                      # 孔内：粒子取样 / 平面回退用
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), md + (255,))

    def px(xm: int, ym: int, color) -> None:
        """模型坐标 → PNG 行列：v 轴与 y 轴反向，所以行号取 16 - y。"""
        img.putpixel((xm, 16 - ym), color + (255,))

    # 面板外框：外沿 1px 压暗。模型所有侧面都取这一格做 uv，所以「侧壁色 = 外沿色」，
    # 板子从任何角度看都是一块厚度均匀的铜板。
    for i in range(px1, px2 + 1):
        px(i, py1, dk)
        px(i, py2, dk)
    for j in range(py1, py2 + 1):
        px(px1, j, dk)
        px(px2, j, dk)
    # 左上斜面：外框内侧 1px（光源左上：模型里「上」是 y 大，所以取 py2 - 1）
    for i in range(px1 + 1, px2):
        px(i, py2 - 1, lt)
    for j in range(py1 + 1, py2):
        px(px1 + 1, j, lt)
    # 锁孔 + 孔沿：孔的上/左邻格打高光、下/右邻格压暗（模型空间里上 = y+1、左 = x-1）。
    # 孔形改了孔沿自动跟着走，不用手抄坐标（第一版就是手抄，改孔形就脱节）。
    hole_px = keyhole_cells()
    lit, shade = set(), set()
    for (hx, hy) in hole_px:
        for (dx, dy) in ((-1, 0), (0, 1), (-1, 1)):
            p = (hx + dx, hy + dy)
            if p not in hole_px and px1 < p[0] < px2 and py1 < p[1] < py2:
                lit.add(p)
        for (dx, dy) in ((1, 0), (0, -1), (1, -1)):
            p = (hx + dx, hy + dy)
            if p not in hole_px and px1 < p[0] < px2 and py1 < p[1] < py2:
                shade.add(p)
    for (x, y) in lit:
        px(x, y, hl)
    for (x, y) in shade - lit:
        px(x, y, dk)
    for (x, y) in hole_px:
        px(x, y, bore)
    return img


def _function_banner_side(main, gold) -> Image.Image:
    """战旗柱侧面：布面竖褶（3 档）+ 上下金箍 + 两侧金边 + 中央金色菱形纹章。

    色数口径：布 cd/cm/cl + 金 gd/gm/gl = **6 色**。
    第一版布面用 `sin(y*0.9)` 做连续明暗、金条用棋盘格，色数顶到 17（P2）；
    现在布褶按「列 % 4」取档、织纹按「行 % 3」点暗，6 色就能表达褶皱与编织感。
    """
    img = _img()
    cd = _shade(main, 0.72)
    cm = main
    cl = _shade(main, 1.34)
    gd = _shade(gold, 0.70)
    gm = gold
    gl = _shade(gold, 1.26)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), cm + (255,))
    # 布面竖褶：每 4 列一个循环（高光 / 布 / 暗褶 / 布），再叠 3 行一次的横向织纹暗点
    for y in range(2, 14):
        for x in range(16):
            m = x % 4
            color = cl if m == 1 else (cd if m == 3 else cm)
            if y % 3 == 2 and m == 0:
                color = cd          # 纬线压暗：让竖褶之间有横向编织感
            img.putpixel((x, y), color + (255,))
    # 上下金箍（上亮下暗 = 卷起来的杆头）
    for x in range(16):
        img.putpixel((x, 0), gl + (255,))
        img.putpixel((x, 1), gm + (255,))
        img.putpixel((x, 14), gm + (255,))
        img.putpixel((x, 15), gd + (255,))
    # 两侧金边（右列压暗一档 = 金边也有厚度）
    for y in range(2, 14):
        img.putpixel((1, y), gm + (255,))
        img.putpixel((14, y), gd + (255,))
    # 中央纹章：菱形（曼哈顿距离 2 的实心 + 距离 3 的暗描边）
    for (x, y) in ((7, 5), (8, 5), (6, 6), (7, 6), (8, 6), (9, 6),
                   (5, 7), (6, 7), (7, 7), (8, 7), (9, 7), (10, 7),
                   (6, 8), (7, 8), (8, 8), (9, 8), (7, 9), (8, 9)):
        img.putpixel((x, y), gl + (255,))
    for (x, y) in ((7, 4), (8, 4), (6, 5), (9, 5), (5, 6), (10, 6),
                   (4, 7), (11, 7), (5, 8), (10, 8), (6, 9), (9, 9),
                   (7, 10), (8, 10)):
        img.putpixel((x, y), gd + (255,))
    return img


def _function_banner_top(main, gold) -> Image.Image:
    """战旗柱顶面：木圈（3 档）+ 内嵌金板（外沿暗 / 左上亮 / 四角铆钉）。

    色数口径：木 wd/wm/wl + 金 gd/gm/gl = **6 色**。第一版只有 4 色、
    且金板是一整块平色（远看像贴了张黄纸），这一版给金板加了斜面。
    """
    img = _img()
    wd = _shade(main, 0.60)
    wm = main
    wl = _shade(main, 1.28)
    gd = _shade(gold, 0.78)
    gm = gold
    gl = _shade(gold, 1.22)
    for y in range(16):
        for x in range(16):
            if 4 <= x <= 11 and 4 <= y <= 11:
                # 金板：外沿压暗、左上两行/列提亮、中心平金
                if x in (4, 11) or y in (4, 11):
                    color = gd
                elif x == 5 or y == 5:
                    color = gl
                else:
                    color = gm
            elif x in (0, 15) or y in (0, 15):
                color = wd                       # 木圈外框
            elif x <= 2 and y <= 2:
                color = wl                       # 左上角吃光
            else:
                color = wm
            img.putpixel((x, y), color + (255,))
    # 四角铆钉（金板上，不是木圈上）
    for (x, y) in ((5, 5), (10, 5), (5, 10), (10, 10)):
        img.putpixel((x, y), gl + (255,))
    return img


def _function_bellows_side(main, nozzle) -> Image.Image:
    """风箱侧/顶面：上下两块木板（3 档）+ 中间皮革褶（2 档）+ 四枚铜钉。

    色数口径：木 wd/wm/wl + 皮 ld/lm + 铜钉 stud = **6 色**。
    第一版用 `sin(plank*2.3 + x*0.2)` 做逐像素明暗、皮革又用 _shade 现调，
    色数 23（P2），远看像一块脏木板；现在木板按行取档、皮革按列交错出手风琴褶。
    """
    img = _img()
    wd = _shade(main, 0.62)
    wm = main
    wl = _shade(main, 1.26)
    ld = (54, 36, 22)          # 皮革暗褶
    lm = (82, 56, 32)          # 皮革面
    stud = _shade(nozzle, 0.92)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), wm + (255,))
    # 上板 y0..3 / 下板 y9..15：板缝压暗、板上沿给 1px 高光
    for x in range(16):
        img.putpixel((x, 0), wl + (255,))
        img.putpixel((x, 3), wd + (255,))
        img.putpixel((x, 8), wd + (255,))
        img.putpixel((x, 9), wl + (255,))
        img.putpixel((x, 15), wd + (255,))
    # 皮革带 y4..7：3px 一道褶（暗褶 + 2px 皮面）+ 上沿高光 + 下沿阴影。
    # 第一版是逐列两档交错、且横跨整条带，在 16px 里读起来像「金属格栅」；
    # 改成斜向褶（(x+y) 取模）——手风琴折出来的褶本来就是斜的，也不会连成栅栏。
    for y in range(4, 8):
        for x in range(16):
            img.putpixel((x, y), (ld if (x + y) % 4 == 0 else lm) + (255,))
    for x in range(16):
        img.putpixel((x, 4), lm + (255,))
        img.putpixel((x, 7), ld + (255,))
    # 铜钉：钉在上下木板上（不在皮革上），四角各一枚
    for (x, y) in ((2, 1), (13, 1), (2, 13), (13, 13)):
        img.putpixel((x, y), stud + (255,))
    # 1px 外框压暗，让方块边界利落
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            img.putpixel((x, y), wd + (255,))
    return img


def _function_bellows_front(main, nozzle) -> Image.Image:
    """风箱正面：木板底（板缝压暗）+ 中央铜嘴（外亮内暗 3 圈 + 中心透气黑孔）。

    色数口径：木 wd/wm + 铜 bd/bm/bl + 孔 hole = **6 色**。
    这面只给 north 用（见 `_function_model`），铜嘴做 3 圈是因为第一版只有
    2 圈 + 一圈平板，远看像一朵金色小花而不是风箱嘴。
    """
    img = _img()
    wd = _shade(main, 0.62)
    wm = main
    bd = _shade(nozzle, 0.68)
    bm = nozzle
    bl = _shade(nozzle, 1.28)
    hole = (26, 22, 20)
    for y in range(16):
        for x in range(16):
            # 横向板缝：每 5 行压一档（风箱正面正面看得到几块拼板）
            img.putpixel((x, y), (wd if y % 5 == 4 else wm) + (255,))
    # 铜嘴：同心方环 3 圈（切角成八边形）+ 中心 2×2 黑孔。
    # 用欧氏距离画圆在 16px 上会出 8 个凸点，远看像一朵金色小花（第一版实测），
    # 切比雪夫距离 + 切角才是「机械法兰」的方硬感。
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            r = max(dx, dy)
            if r > 3.5 or dx + dy > 5.5:
                continue                      # 5.5 切角：8×8 方环削掉四角，成八边形法兰
            if r <= 0.5:
                color = hole
            elif r <= 1.5:
                color = bd
            elif r <= 2.5:
                color = bm
            else:
                color = bl
            img.putpixel((x, y), color + (255,))
    # 固定铜嘴的 4 颗螺栓（在木板上，别压在铜嘴上）
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel((x, y), bl + (255,))
    # 1px 外框压暗
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            img.putpixel((x, y), wd + (255,))
    return img


def _function_textures() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    seal_main, seal_rune = FUNCTION_SPECS["seal_block"][3], FUNCTION_SPECS["seal_block"][4]
    out["seal_block"] = _function_seal(seal_main, seal_rune, False)
    out["seal_block_open"] = _function_seal(seal_main, seal_rune, True)
    key_main, key_hole = FUNCTION_SPECS["keyhole"][3], FUNCTION_SPECS["keyhole"][4]
    out["keyhole"] = _function_keyhole(key_main, key_hole)
    ban_main, ban_gold = FUNCTION_SPECS["arena_banner_core"][3], FUNCTION_SPECS["arena_banner_core"][4]
    out["arena_banner_core_side"] = _function_banner_side(ban_main, ban_gold)
    out["arena_banner_core_top"] = _function_banner_top(ban_main, ban_gold)
    bel_main, bel_nozzle = FUNCTION_SPECS["forge_bellows"][3], FUNCTION_SPECS["forge_bellows"][4]
    out["forge_bellows_side"] = _function_bellows_side(bel_main, bel_nozzle)
    out["forge_bellows_front"] = _function_bellows_front(bel_main, bel_nozzle)
    return out


def _function_model(did: str) -> dict:
    if did == "seal_block":
        return {"parent": "minecraft:block/cube_all", "textures": {"all": "godsmith:block/seal_block"}}
    if did == "keyhole":
        # 真开孔面板：elements 由 keyhole_bars() 生成，和 Java KeyholeBlock.SHAPE 同源。
        # 正面 uv 用「同一套像素坐标」1:1 取样（面板 3..13 → 贴图第 3..13 像素），
        # 所以相邻边框条之间没有接缝、也不会把 16×16 压进 10×10；
        # 侧面统一取面板外沿那一格（暗色），整块板从任何角度看都是同一种厚度感。
        sw = [KEYHOLE_PLATE[0], KEYHOLE_PLATE[1], KEYHOLE_PLATE[0] + 1, KEYHOLE_PLATE[1] + 1]
        elements = []
        for (x1, y1, x2, y2) in keyhole_bars():
            # uv 的 v 必须镜像：FaceBakery 里 NORTH/SOUTH 面「模型顶边(y2)取 v1、底边(y1)取 v2」
            # （FaceInfo.NORTH 的首顶点是 MAX_X,MAX_Y → BlockFaceUV.getV(0)=uvs[1]），
            # 而模型 y 向上、贴图 v 向下 —— 不翻的话整块贴图上下颠倒（钥匙圆头会跑到下面）。
            uv = [x1, 16 - y2, x2, 16 - y1]
            elements.append({
                "from": [x1, y1, 0], "to": [x2, y2, 2],
                "faces": {
                    "north": {"uv": list(uv), "texture": "#all"},
                    "south": {"uv": list(uv), "texture": "#all"},
                    "east": {"uv": list(sw), "texture": "#all"},
                    "west": {"uv": list(sw), "texture": "#all"},
                    "up": {"uv": list(sw), "texture": "#all"},
                    "down": {"uv": list(sw), "texture": "#all"},
                },
            })
        return {"textures": {"particle": "godsmith:block/keyhole", "all": "godsmith:block/keyhole"},
                "elements": elements}
    if did == "arena_banner_core":
        return {"parent": "minecraft:block/cube_column",
                "textures": {"side": "godsmith:block/arena_banner_core_side",
                             "end": "godsmith:block/arena_banner_core_top"}}
    # 风箱：木箱本体 + 正面铜嘴（z 更小 = 朝北 = 吹嘴方向）
    return {"textures": {"particle": "godsmith:block/forge_bellows_side",
                         "side": "godsmith:block/forge_bellows_side",
                         "front": "godsmith:block/forge_bellows_front"},
            "elements": [
                {"from": [1, 2, 3], "to": [15, 14, 15],
                 "faces": {
                     "north": {"uv": [0, 0, 16, 16], "texture": "#front"},
                     "south": {"uv": [0, 0, 16, 16], "texture": "#side"},
                     "east": {"uv": [0, 0, 16, 16], "texture": "#side"},
                     "west": {"uv": [0, 0, 16, 16], "texture": "#side"},
                     "up": {"uv": [0, 0, 16, 16], "texture": "#side"},
                     "down": {"uv": [0, 0, 16, 16], "texture": "#side"},
                 }},
                {"from": [6, 6, 0], "to": [10, 10, 3],
                 "faces": {
                     "north": {"uv": [0, 0, 16, 16], "texture": "#front"},
                     "east": {"uv": [0, 0, 4, 4], "texture": "#front"},
                     "west": {"uv": [0, 0, 4, 4], "texture": "#front"},
                     "up": {"uv": [0, 0, 4, 4], "texture": "#front"},
                     "down": {"uv": [0, 0, 4, 4], "texture": "#front"},
                 }},
            ]}


def gen_function() -> list[str]:
    """生成 4 个功能方块的贴图 / 模型 / blockstate / 战利品 / lang / 标签。

    blockstate 里的状态名必须和 Java 侧属性名逐字一致（locked / facing / axis），
    写错的表现不是报错，而是「方块放下去变成紫黑」，很难和模型写错区分。
    """
    ids: list[str] = []
    for name, img in _function_textures().items():
        path = ASSETS / "textures" / "block" / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        _post(name, img).save(path)
        print(f"  + {path.relative_to(ROOT)}")

    # 模型：封印块要两张（locked / 已解封），其余各一张
    dump(ASSETS / "models/block/seal_block.json", _function_model("seal_block"))
    dump(ASSETS / "models/block/seal_block_open.json",
         {"parent": "minecraft:block/cube_all", "textures": {"all": "godsmith:block/seal_block_open"}})
    dump(ASSETS / "models/block/keyhole.json", _function_model("keyhole"))
    dump(ASSETS / "models/block/arena_banner_core.json", _function_model("arena_banner_core"))
    dump(ASSETS / "models/block/forge_bellows.json", _function_model("forge_bellows"))

    # 物品模型：keyhole 是 2px 薄片，物品栏里用方块模型会看成一条缝 → 单独一张 2D 图标
    dump(ASSETS / "models/item/seal_block.json", {"parent": "godsmith:block/seal_block"})
    dump(ASSETS / "models/item/keyhole.json", {"parent": "minecraft:item/generated",
                                               "textures": {"layer0": "godsmith:block/keyhole"}})
    dump(ASSETS / "models/item/arena_banner_core.json", {"parent": "godsmith:block/arena_banner_core"})
    dump(ASSETS / "models/item/forge_bellows.json", {"parent": "godsmith:block/forge_bellows"})

    # blockstate
    dump(ASSETS / "blockstates/seal_block.json", {"variants": {
        "locked=true": {"model": "godsmith:block/seal_block"},
        "locked=false": {"model": "godsmith:block/seal_block_open"},
    }})
    dump(ASSETS / "blockstates/keyhole.json", {"variants": {
        "facing=north": {"model": "godsmith:block/keyhole"},
        "facing=east": {"model": "godsmith:block/keyhole", "y": 90},
        "facing=south": {"model": "godsmith:block/keyhole", "y": 180},
        "facing=west": {"model": "godsmith:block/keyhole", "y": 270},
    }})
    dump(ASSETS / "blockstates/arena_banner_core.json", {"variants": {
        "axis=y": {"model": "godsmith:block/arena_banner_core"},
        "axis=x": {"model": "godsmith:block/arena_banner_core", "x": 90, "y": 90},
        "axis=z": {"model": "godsmith:block/arena_banner_core", "x": 90},
    }})
    dump(ASSETS / "blockstates/forge_bellows.json", {"variants": {
        "facing=north": {"model": "godsmith:block/forge_bellows"},
        "facing=east": {"model": "godsmith:block/forge_bellows", "y": 90},
        "facing=south": {"model": "godsmith:block/forge_bellows", "y": 180},
        "facing=west": {"model": "godsmith:block/forge_bellows", "y": 270},
    }})

    for did, (zh, en, kind, main, second, light) in FUNCTION_SPECS.items():
        dump(DATA / f"godsmith/loot_table/blocks/{did}.json",
             {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0,
              "conditions": [{"condition": "minecraft:survives_explosion"}],
              "entries": [{"type": "minecraft:item", "name": f"godsmith:{did}"}]}]})
        ZH[f"block.godsmith.{did}"] = zh
        EN[f"block.godsmith.{did}"] = en
        ids.append(did)

    # 风箱是木头 → 斧头挖；其余三件是金属/石件 → 镐
    merge_tag_file("minecraft/tags/block/mineable/axe.json", ["godsmith:forge_bellows"])
    return ids


def main() -> None:
    cleanup_stale()
    want_preview = "--preview" in sys.argv
    textures = make_textures()
    for name, img in textures.items():
        path = ASSETS / "textures" / "block" / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        _post(name, img).save(path)
        print(f"  + {path.relative_to(ROOT)}")

    # 装饰方块贴图（6 盏灯 + 祭坛侧/7 张顶面）：与家族贴图一起落盘，否则模型引用不到文件
    decor_textures = make_decor_textures()
    # 火盆的火焰是 8 帧动画（PNG 高 = 16×8 + 同名 mcmeta），与物品动画同一套约定
    brazier_fire = _brazier_fire()
    for name, img in decor_textures.items():
        path = ASSETS / "textures" / "block" / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        _post(name, img).save(path)
        print(f"  + {path.relative_to(ROOT)}")

    # 重塑台：方块尚未在 Java 里注册，这里只出三面贴图（代码侧接线时直接引用）
    for name, img in reshape_table_textures().items():
        path = ASSETS / "textures" / "block" / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        _post(name, img).save(path)
        print(f"  + {path.relative_to(ROOT)}")

    # 6 盏灯的贴图是 5 帧动画面（PNG 高 = 16×5），缺 mcmeta 不会报错、只会永远停在第 1 帧
    for lamp_id in LAMP_TEXTURE_IDS:
        meta_path = ASSETS / "textures" / "block" / f"{lamp_id}.png.mcmeta"
        meta_path.write_text(
            json.dumps({"animation": {"frametime": LAMP_FRAMETIME}}, indent=2) + "\n", encoding="utf-8")
    print(f"  + lamp mcmeta x{len(LAMP_TEXTURE_IDS)} (frames={LAMP_FRAMES} frametime={LAMP_FRAMETIME})")

    # 锈铁链的物品图标单独一张（方块贴图只在左边一条窄带里，当 layer0 会变成一条竖线）
    chain_item = ASSETS / "textures" / "item" / "rusted_chain.png"
    chain_item.parent.mkdir(parents=True, exist_ok=True)
    _chain_item_texture().save(chain_item)
    print(f"  + {chain_item.relative_to(ROOT)}")

    fire_path = ASSETS / "textures" / "block" / "ember_brazier_fire.png"
    sheet = Image.new("RGBA", (16, 16 * len(brazier_fire)), (0, 0, 0, 0))
    for index, frame in enumerate(brazier_fire):
        sheet.paste(frame, (0, index * 16), frame)
    _post("ember_brazier_fire", sheet).save(fire_path)
    (fire_path.parent / "ember_brazier_fire.png.mcmeta").write_text(
        json.dumps({"animation": {"frametime": 2, "interpolate": True}}, indent=2) + "\n", encoding="utf-8")
    print(f"  + {fire_path.relative_to(ROOT)} (fire {len(brazier_fire)} frames)")

    # 逐家族 × 逐形状生成；slab/stairs/wall 再按砖面材质（block/bricks/tiles）各出一套。
    # 统一走 `ids_for(fam)`，标签、自检与 Java 注册都按同一份清单，避免三处手写漂移。
    for fam in FAMILIES:
        for shape, *_ in SHAPES:
            for material in SHAPE_MATERIALS.get(shape, ("block",)):
                rid = rid_for(fam, shape, material)
                dump(ASSETS / "blockstates" / f"{rid}.json", blockstate(fam, shape, material))
                for key, model in models(fam, shape, material).items():
                    dump(ASSETS / "models" / f"{key}.json", model)
                dump(ASSETS / "models" / "item" / f"{rid}.json", item_model(fam, shape, material))
                dump(DATA / "godsmith" / "loot_table" / "blocks" / f"{rid}.json", loot_table(fam, shape, material))
                add_lang(fam, shape, material)

    decor_ids = gen_decor()
    natural_ids = gen_natural()
    decor5_ids = gen_decor_batch5()
    function_ids = gen_function()
    merge_lang()

    # 所有方块 id（生成器与 Java 侧 registry 必须一致，这里是唯一事实来源）
    all_ids = [rid_for(fam, shape, material)
               for fam in FAMILIES for shape, *_ in SHAPES
               for material in SHAPE_MATERIALS.get(shape, ("block",))] + decor_ids + natural_ids + decor5_ids + function_ids

    # 挖掘标签：**必须与已有内容合并**，不能整文件覆盖
    # —— data/minecraft/tags/... 这些文件是 gen_data.py 也在写的（矿石、熔炉外壳），
    # 直接 dump 会把别的条目一起冲掉，表现为「矿石突然挖不动了」。
    def merge_tag(relative: str, values: list[str]) -> None:
        path = DATA / relative
        existing = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
        merged = list(dict.fromkeys(list(existing.get("values", [])) + values))
        dump(path, {"replace": False, "values": merged})

    # 风箱是木件，走 axe（gen_function 里已写），这里不要把它塞进 pickaxe
    merge_tag("minecraft/tags/block/mineable/pickaxe.json",
              [f"godsmith:{rid}" for rid in all_ids if rid != "forge_bellows"])
    merge_tag("minecraft/tags/block/needs_diamond_tool.json",
              [f"godsmith:{rid}" for fam, spec in FAMILIES.items() if spec["diamond_tool"]
               for shape, *_ in SHAPES for material in SHAPE_MATERIALS.get(shape, ("block",))
               for rid in [rid_for(fam, shape, material)]])
    wall_ids = [rid_for(fam, "wall", material) for fam in FAMILIES for material in SHAPE_MATERIALS["wall"]]
    merge_tag("minecraft/tags/item/walls.json", [f"godsmith:{rid}" for rid in wall_ids])
    # **方块**标签 minecraft:walls 也必须加：WallBlock#connectsTo 用 BlockTags.WALLS 判断
    # 「墙连墙」，缺这条时相邻两堵墙永远 east=none / west=none —— 看上去像「墙没有连接模型」，
    # 实际是标签没写（只写 item 标签没用，那只影响创造栏分类）。
    merge_tag("minecraft/tags/block/walls.json", [f"godsmith:{rid}" for rid in wall_ids])

    if want_preview:
        preview({**textures, **decor_textures})
    print(f"方块家族生成完毕：{len(all_ids)} 个方块 = {len(FAMILIES)} 家族 × "
          f"({len(SHAPES)} 形状，其中 slab/stairs/wall 各 3 种砖面)")


if __name__ == "__main__":
    main()
