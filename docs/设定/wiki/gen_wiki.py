# -*- coding: utf-8 -*-
"""生成 docs/设定/wiki/index.html —— 神匠设定 wiki（单文件、可离线、熔炉风格）。

只读仓库数据，不写游戏资源：
  - 物品/方块名与材料描述：assets/godsmith/lang/zh_cn.json
  - 材料品级与特性：src/main/resources/data/godsmith/godsmith/material/*.json
  - 图标：assets/godsmith/textures/{item,block}/*.png（动画贴图取中位帧）
用法：python docs/设定/wiki/gen_wiki.py（从哪里跑都行，脚本自己找仓库根）
"""
import base64
import io
import json
import zipfile
import re
from pathlib import Path

def _find_root(start):
    """从脚本位置往上找仓库根（含 src/main/resources 的那一层）。"""
    for p in [start] + list(start.parents):
        if (p / "src/main/resources/assets/godsmith").is_dir():
            return p
    raise SystemExit("找不到仓库根：请把本脚本放在仓库内")

ROOT = _find_root(Path(__file__).resolve().parent)
LANG = ROOT / "src/main/resources/assets/godsmith/lang/zh_cn.json"
MAT = ROOT / "src/main/resources/data/godsmith/godsmith/material"
TEX = ROOT / "src/main/resources/assets/godsmith/textures"
# 3D（elements）物品的预渲染图，由 render_item3d.py 生成；有图就优先用它
RENDER = ROOT / "docs/设定/wiki/render"
RENDERED = []   # 本次用到了哪些 3D 预渲染图（用于给卡片加「3D」角标）
ANIMATED = []   # 本次用了哪些动态竖条（用于统计与角标）
OUT = ROOT / "docs/设定/wiki/index.html"

lang = json.loads(io.open(LANG, encoding="utf-8").read())
profiles = {}
for f in sorted(MAT.glob("*.json")):
    d = json.loads(io.open(f, encoding="utf-8").read())
    key = (d.get("item") or "").split(":")[-1] or f.stem
    profiles[key] = d

def t(key, default=None):
    return lang.get(key, default if default is not None else key)


# ---- 语言切换：生成两份页面（index.html 中文 / index-en.html 英文），右上角互链 ----
CUR = "zh"          # 当前渲染语言
_EN_PATH = ROOT / "src/main/resources/assets/godsmith/lang/en_us.json"
EN_LANG = json.loads(io.open(_EN_PATH, encoding="utf-8").read()) if _EN_PATH.exists() else {}


def t2(key, default=None):
    """渲染期按当前语言取 lang 值。"""
    d = EN_LANG if CUR == "en" else lang
    return d.get(key, default if default is not None else key)


def tr(text):
    """手写文案的英译：查表，查不到原样返回（中文页永远原样）。"""
    if CUR != "en" or not text:
        return text
    return TXT.get(text, text)

TIERS = {
    "inferior": ("下品", "#9e9e9e"),
    "common": ("中品", "#ffffff"),
    "superior": ("上品", "#55ff55"),
    "exquisite": ("极品", "#55ffff"),
    "epic": ("史诗", "#cc66ff"),
    "legendary": ("传说", "#ffaa00"),
    "world": ("天地造物", "#ff5555"),
}

# ---------- 图标 ----------
def _open(png_path):
    from PIL import Image
    return Image.open(png_path).convert("RGBA")


def _frames_of(png_path):
    """动画贴图 = 宽 16 × 高 16N 的竖条；返回 (整张图, 帧数)。"""
    im = _open(png_path)
    w, h = im.size
    if h > w and h % w == 0:
        return im, h // w
    return im, 1


def _frametime_ticks(png_path):
    """读同名 .mcmeta 的 frametime（单位：刻，默认 1）。没有 mcmeta 就不算动画。"""
    meta = Path(str(png_path) + ".mcmeta")
    if not meta.is_file():
        return 0
    try:
        data = json.loads(meta.read_text(encoding="utf-8"))
    except Exception:
        return 0
    anim = data.get("animation", {}) if isinstance(data, dict) else {}
    return int(anim.get("frametime", 1) or 1)


def _median_frame(png_path):
    """动画贴图取与首帧差异居中的那一帧，避免彩虹/全白瞬间。"""
    im, n = _frames_of(png_path)
    if n == 1:
        return im
    w = im.width
    frames = [im.crop((0, i * w, w, (i + 1) * w)) for i in range(n)]
    base = frames[0].tobytes()
    scored = sorted(((sum(abs(a - b) for a, b in zip(f.tobytes(), base)), i) for i, f in enumerate(frames)))
    return frames[scored[len(scored) // 2][1]]


def _median_index(png_path):
    im, n = _frames_of(png_path)
    if n == 1:
        return 0
    w = im.width
    frames = [im.crop((0, i * w, w, (i + 1) * w)) for i in range(n)]
    base = frames[0].tobytes()
    scored = sorted(((sum(abs(a - b) for a, b in zip(f.tobytes(), base)), i) for i, f in enumerate(frames)))
    return scored[len(scored) // 2][1]


def _png_uri(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")


def _data_uri(path):
    """单帧 data URI（动画贴图取中位帧）。"""
    return _png_uri(_median_frame(path))


# 贴图解析顺序：3D 预渲染 > 模组物品贴图 > 模组方块贴图 > 方块分面贴图 > **原版 jar**
# 原版贴图（下界之星、龙蛋、钻石、煤炭…）不在模组资源里，从
# build/moddev/artifacts/*client-extra*.jar 取；没有这个 jar 时自动跳过、退回占位符。
_VANILLA = None


def _vanilla_zip():
    global _VANILLA
    if _VANILLA is None:
        cands = sorted((ROOT / "build/moddev/artifacts").glob("*client-extra*.jar"))
        _VANILLA = zipfile.ZipFile(cands[0]) if cands else False
    return _VANILLA or None


def _vanilla_entry(names):
    """在客户 jar 里找 assets/minecraft/textures/{item,block}/<name>.png。"""
    z = _vanilla_zip()
    if not z:
        return None
    have = set(z.namelist())
    for n in names:
        for sub in ("item", "block"):
            p = "assets/minecraft/textures/%s/%s.png" % (sub, n)
            if p in have:
                return p
    return None


def _vanilla_image(entry):
    from PIL import Image
    return Image.open(io.BytesIO(_vanilla_zip().read(entry))).convert("RGBA")


def _frames_of_image(im):
    w, h = im.size
    if h > w and h % w == 0:
        return im, h // w
    return im, 1


def _median_of_image(im):
    """整图里挑「与首帧差异居中」的那一帧（原版也有动画贴图，别让它们只显示第一帧）。"""
    im2, n = _frames_of_image(im)
    if n == 1:
        return im2
    w = im2.width
    frames = [im2.crop((0, i * w, w, (i + 1) * w)) for i in range(n)]
    base = frames[0].tobytes()
    scored = sorted(((sum(abs(a - b) for a, b in zip(f.tobytes(), base)), i) for i, f in enumerate(frames)))
    return frames[scored[len(scored) // 2][1]]


def _resolve(kind, ident):
    """返回 (来源, 引用)：('render', Path) / ('file', Path) / ('vanilla', 条目名) / (None, None)。"""
    if not ident:
        return None, None
    if kind == "item":
        rp = RENDER / (ident + ".png")
        if rp.is_file():
            return "render", rp
    names = [ident, ident + "_side", ident + "_front", ident + "_top", ident + "_bottom"]
    for n in names:
        if kind == "item":
            p = TEX / "item" / (n + ".png")
            if p.is_file():
                return "file", p
        p = TEX / "block" / (n + ".png")
        if p.is_file():
            return "file", p
    entry = _vanilla_entry(names)
    if entry:
        return "vanilla", entry
    return None, None


def has_icon(kind, ident):
    src, _ = _resolve(kind, ident)
    return src is not None


def ico_inner(kind, ident):
    """返回 .ico 里的 HTML：3D 渲染图 / 动态竖条 / 静态图 / 占位符。"""
    src, ref = _resolve(kind, ident)
    if src is None:
        return '<img src="%s" alt="" loading="lazy">' % PLACEHOLDER
    if src == "render":
        RENDERED.append(ident)
        return '<img class="smooth" src="%s" alt="" loading="lazy">' % _data_uri(ref)
    if src == "vanilla":
        # 原版贴图直接出单帧（多数是静态图；遇到原版动画贴图也取中位帧，不会只显示第一帧）
        return '<img src="%s" alt="" loading="lazy">' % _png_uri(_median_of_image(_vanilla_image(ref)))
    im, n = _frames_of(ref)
    ticks = _frametime_ticks(ref) if n > 1 else 0
    if n > 1 and ticks:
        dur = n * ticks / 20.0
        mid = _median_index(ref)
        ANIMATED.append(ident)
        return ('<span class="spr" style="--n:%d;--dur:%.2fs;--mid:%d" title="动画贴图 %d 帧">'
                '<img src="%s" alt=""><i class="frm">动</i></span>'
                % (n, dur, mid, n, _png_uri(im)))
    return '<img src="%s" alt="" loading="lazy">' % _data_uri(ref)



_QROWS = [
    ".######.",
    "##....##",
    "......##",
    ".....##.",
    "....##..",
    "....##..",
    "........",
    "....##..",
]


def _placeholder():
    """未验证 / 缺贴图的统一占位符：黑底 + 黄色大问号（用户 2026-12-06 指定）。"""
    rects = ["<rect width='16' height='16' fill='%23000000'/>",
             "<rect x='0.5' y='0.5' width='15' height='15' fill='none' stroke='%233a2a20'/>"]
    for y, row in enumerate(_QROWS):
        x = 0
        while x < len(row):
            if row[x] == "#":
                run = 1
                while x + run < len(row) and row[x + run] == "#":
                    run += 1
                rects.append("<rect x='" + str(4 + x) + "' y='" + str(3 + y)
                             + "' width='" + str(run) + "' height='1' fill='%23ffd21a'/>")
                x += run
            else:
                x += 1
    return ("data:image/svg+xml;utf8,"
            + "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 16 16' shape-rendering='crispEdges'>"
            + "".join(rects) + "</svg>")


PLACEHOLDER = _placeholder()

# ---------- 条目 ----------
def card(name, desc, tags=(), meta="", kind="item", ident=None, tier=None, note="", glyph=None):
    if kind == "block" and ident in BLOCK_LORE:
        desc = BLOCK_LORE[ident]
    # 标签去重且保持顺序：「天地造物」可能既是品级又是分组标签，不该出现两枚
    uniq = []
    for tg in tags:
        if tg and tg not in uniq:
            uniq.append(tg)
    return dict(name=name, desc=desc, tags=uniq, meta=meta, kind=kind, ident=ident, tier=tier,
                note=note, glyph=glyph)

BLOCK_LORE = {}


def load_block_lore():
    """从 docs/设定/blocks.md 读「id | 名称 | 一句话来历」，方块卡优先用它。"""
    path = ROOT / "docs" / "设定" / "blocks.md"
    if not path.exists():
        return
    for line in io.open(path, encoding="utf-8"):
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 3:
            continue
        m = re.fullmatch(r"`([a-z0-9_]+)`", cells[0])
        if not m:
            continue
        BLOCK_LORE[m.group(1)] = cells[2]


MATERIAL_NOTES = {}


def load_material_notes():
    """docs/设定/materials.md 是材料描述的单一事实来源：解析它的表，覆盖游戏 lang 里的旧文案。"""
    path = ROOT / "docs" / "设定" / "materials.md"
    if not path.exists():
        return
    for line in io.open(path, encoding="utf-8").read().splitlines():
        if not line.startswith("| `"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 3:
            continue
        ident = cells[0].strip("` ")
        note = cells[-1]
        if ident and note and not note.startswith("---"):
            MATERIAL_NOTES[ident] = note


load_material_notes()
load_block_lore()


# ---------------------------------------------------------------- 未验证蓝图（future.md）
FUTURE = {"lore": [], "material": [], "equip": [], "affix": [], "boss": [], "mech": []}
FUTURE_LEDE_KEYS = {"lore": "lore", "材料": "material", "装备": "equip",
                    "词条": "affix", "机械": "mech", "boss": "boss"}


def load_future():
    """docs/设定/future.md：未验证条目（zh + en 两列）。解析失败不影响其它分区。"""
    path = ROOT / "docs" / "设定" / "future.md"
    if not path.exists():
        return
    group = None
    for line in io.open(path, encoding="utf-8").read().splitlines():
        if line.startswith("## "):
            head = line[3:].strip()
            if "设定" in head:
                group = "lore"
            elif "材料" in head:
                group = "material"
            elif any(k in head for k in ("装备", "形制", "远程", "弹药", "饰品")):
                group = "equip"
            elif "词条" in head:
                group = "affix"
            elif "Boss" in head or "boss" in head:
                group = "boss"
            else:
                group = None
            continue
        if group is None or not line.startswith("| `"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 3:
            continue
        ident = cells[0].strip("` ")
        name = cells[1]
        if group == "lore":
            desc, en = cells[2], cells[3] if len(cells) > 3 else ""
            tags = ["未验证", "设定"]
        elif group == "material":
            desc = cells[4] if len(cells) > 4 else ""
            en = cells[5] if len(cells) > 5 else ""
            tags = ["未验证", "材料", cells[2], cells[3]]
        elif group == "equip":
            desc = cells[4] if len(cells) > 4 else ""
            en = cells[5] if len(cells) > 5 else ""
            tags = ["未验证", "装备", cells[2]]
        elif group == "affix":
            desc = cells[4] if len(cells) > 4 else ""
            en = cells[5] if len(cells) > 5 else ""
            tags = ["未验证", "词条", cells[2]]
        else:
            desc = cells[7] if len(cells) > 7 else ""
            en = cells[8] if len(cells) > 8 else ""
            tags = ["未验证", "Boss", cells[2], "血量 " + cells[3]]
        FUTURE[group].append(dict(name=name, desc=desc, en_desc=en, tags=[t for t in tags if t],
                                  meta=ident))


load_future()

# ---------------------------------------------------------------- 英文手写文案
TXT = {
    # 区块标题与小注
    "世界观": "The World",
    "一张剖面图，一段整体描述。要查具体的词、器物、工序，去「名词」区。":
        "One cross-section, one continuous account. For specific words, objects and processes, see Glossary.",
    "名词": "Glossary",
    "世界律、器物与工序的名字——正文里第一次出现的词都收在这里。":
        "Names for the laws, objects and processes — every term appears here the first time it is used.",
    "装备与器物": "Gear & Implements",
    "工具、匠心之作、书灵。品质、保底这些概念在「名词」，机器在「工作方块」。":
        "Tools, masterworks, book-spirits. Quality and floors live in Glossary; machines in Work Blocks.",
    "材料": "Materials",
    "品级与特性取自游戏数据（material 注册表）；描述取自 docs/设定/materials.md，与将在游戏里显示的那句同源。":
        "Tier and traits come straight from the game's material registry; descriptions come from docs/设定/materials.md, the same sentence the tooltip will show.",
    "方块": "Blocks",
    "自然生成、九家族建材、灯与装饰。会干活的那批在下一页「工作方块」。":
        "Worldgen, nine building families, lamps and decoration. The working ones are under Work Blocks.",
    "工作方块": "Work Blocks",
    "能右键、能放东西、会干活的那一类：机器、祭坛、台面、封印。":
        "The kind you right-click, feed, and that does something: machines, altars, benches, seals.",
    "七位半成品": "The Seven Half-finished",
    "同一件作品的七份草稿：越晚越强，新稿只会更晚更强。每处工地世界里只生成一座，全部在出生点外一万格之内。图标暂用各处的工地建材。":
        "Seven drafts of one object: later means stronger, and new drafts only come later. Each site generates once per world, all within 10000 blocks of spawn. Icons borrow each site's building blocks.",
    "未验证 · 后续更新": "Unverified · Coming Later",
    "还没写进代码的东西：可以改、可以删，代码会话不按它排期。黑底黄问号 = 未验证。":
        "Not in the code yet: open to change, open to deletion, and not scheduled. Black tile with a yellow question mark means unverified.",
    # 名词卡
    "金属有记性": "Metal Remembers",
    "熔炼让它忘掉「矿石」，只留下「我是铁」；锻造让它记住形状。这个世界里，金属会记得自己被怎么打过。":
        "Smelting makes it forget the ore and keep only “I am iron”; forging makes it remember a shape. In this world, metal remembers how it was struck.",
    "记痕与习性（词条）": "Habit (Affixes)",
    "每一锤是一句问话。问出来的痕迹冷却后就长成习性——界面上，它叫词条。同一句问话在别的金属上长不成一样的东西。":
        "Each blow is a question. The mark it leaves cools into a habit — the interface calls it an affix. The same question grows differently on different metals.",
    "忘铁（炉渣）": "Forget-iron (Slag)",
    "忘过头的金属：什么都记得一点，什么都做不成。所以匠人不埋它——撒在田里它还记得自己是矿，烧进砖里它记得自己被烧过。":
        "Metal that forgot too much: it remembers a little of everything and can do nothing. Smiths do not bury it — scattered on a field it still knows it was ore; fired into brick it remembers being burned.",
    "初忆（天地造物）": "First Memory (Worldstuff)",
    "还没被问过的金属。熔炉问它「你想成为什么」，它答不出——所以不可熔炼、不吃时运、不能替代。一块只够回答一次。":
        "Metal never asked anything. The furnace asks what it wants to become and it cannot answer — so it cannot be smelted, ignores Fortune, and has no substitute. One piece answers once.",
    "七位半成品": "The Seven Half-finished",
    "世界只试过一次把自己锻成一件器物：试了七次，七次都停在半成品上。它们不结盟，也不需要——它们本来就是同一个东西。":
        "The world tried once to forge itself into a single object: seven attempts, all left half-finished. They do not ally and do not need to — they are the same thing.",
    "三层世界": "Three Layers",
    "下界是炉膛，还在烧；主世界（含深板岩）是砧面，挨锤的地方；末地是冷壳——铸件外面那层硬壳，轻、空。越往下越热，越往上越薄。":
        "The Nether is the firebox, still burning; the Overworld (deepslate included) is the anvil face, where the blows land; the End is the cold shell — the crust outside a casting, light and hollow. Hotter downward, thinner upward.",
    "七处工地": "Seven Sites",
    "竞技场不是七个群系，是七处工地。世界每换一次地方开工，就在那儿留一座台面：一处只生成一次，全部在出生点外一万格之内。":
        "The arenas are not seven biomes but seven work sites. Each time the world moved its bench, it left one behind: one per site per world, all within 10000 blocks of spawn.",
    "言灵与书灵": "Word-spirit & Book-spirit",
    "言灵是金属自己说出的那句话；书灵是前人写下的一句话——一页一句，直接附一条词条。一个在里，一个在外，成对。":
        "A word-spirit is the sentence the metal says itself; a book-spirit is a sentence someone wrote down — one page, one affix. One inside, one outside, in pairs.",
    "天工录": "Tian Gong Lu",
    "人类世界给方块世界的一份资助：方法、火和锤。署宋应星（笔）、祝融（火）、欧冶子（锤）；执笔抄的是「抄言灵的人」。":
        "The human world's grant to the block world: method, fire and hammer. Signed Song Yingxing (brush), Zhurong (fire), Ouyezi (hammer); the hand that copies is “the one who copies word-spirits”.",
    "装备品质七档": "Seven Qualities",
    "劣质 → 普通 → 耐用 → 优品 → 精良 → 史诗 → 传说。品质只决定两件事：容得下几条习性（词条）、保底从哪一档起。":
        "Poor → Common → Durable → Good → Fine → Epic → Legendary. Quality decides two things only: how many habits an item holds, and where its floor starts.",
    "灵铸": "Soul-casting",
    "匠人自己把一句问话写进金属里——它答得出、也答得贵，所以灵铸出来的东西天生带一条特殊词条。":
        "The smith writes a question into the metal personally. It answers, and answers expensively — so soul-cast items are born with one special affix.",
    # Boss
    "锈蚀守卫": "Rust Guardian", "机械先驱": "Mechanical Pioneer", "霜寂女皇": "Frost Queen",
    "熔心巨像": "Molten Colossus", "潮汐之主": "Tide Lord", "风暴织者": "Storm Weaver",
    "虚空吞噬者": "Void Devourer",
    "它守着一扇自己锁上的门，门后面什么也没有。": "It guards a door it locked itself; behind the door there is nothing.",
    "它造出了工坊，却造不出第二件别的东西。": "It built the workshop, and could not build a second different thing.",
    "她把自己的那一瞬冻住了，连自己一起。": "She froze her own instant, and herself with it.",
    "它烧不完，所以从来没有成形。": "It never finishes burning, so it never took a shape.",
    "它一直在动，所以从来没有停下成为形状。": "It never stops moving, so it never stopped long enough to become a shape.",
    "它快到只落地过一次——就在那座云台上。": "It was fast enough to land only once — on that cloud platform.",
    "它装得下一切，包括「没答完」；于是它成了一个洞。": "It holds everything, including “unfinished”; so it became a hole.",
    # 界面
    "神匠 · 设定 wiki": "Godsmith · Compendium",
    "目录": "Contents",
    "搜条目 / 材料 / 特性 / 场地…（按 / 聚焦）": "Search entries / materials / traits / sites… (press /)",
    "三层世界剖面：上面是冷壳，中间是砧面，下面是还在烧的炉膛。":
        "A cross-section of the three layers: cold shell on top, anvil face in the middle, the firebox still burning below.",
    "《天工录》抄本 · 宋应星 笔 / 祝融 火 / 欧冶子 锤":
        "A copy of Tian Gong Lu · Song Yingxing (brush) / Zhurong (fire) / Ouyezi (hammer)",
    "图标为占位符的条目表示游戏内还没有对应贴图；带「动」角标的是游戏里的动画贴图，页面上按原速循环播放（系统开了「减少动态效果」时停在代表帧）。材料品级 / 特性 / 描述直接取自 <code>material</code> 注册表与 lang，与游戏内 tooltip 同源。":
        "A placeholder icon means the item has no texture in game yet; a “动” badge means an animated texture, looping at game speed (it holds a representative frame under reduced motion). Tier, traits and descriptions come from the <code>material</code> registry and lang — the same source as the in-game tooltip.",
}

WORLD_ARTICLE_EN = [
    '<p class="lead">This world is a thing that <b>was struck</b>. Not made — struck. That is why it is covered in hammer marks, '
    'and why it remembers every one of them. What you have to do, in the end, is keep asking.</p>',
    '<h3>One law: metal remembers</h3>',
    '<p>Smelting makes it forget the ore and keep only “I am iron”; forging makes it remember a shape — every blow is a question, '
    'and the mark it leaves cools into a <b>habit</b>, which the interface calls an <b>affix</b>. The same question grows differently '
    'on iron and on copper. Refining runs the other way: you ask it to forget its shape. If it forgets just enough you get fine stock; '
    'if it forgets too much you get <b>forget-iron</b> — and smiths do not bury it: scattered on a field it still knows it was ore.</p>',
    '<h3>Seven drafts: the world tried once</h3>',
    '<p>The world tried once to forge itself into a single object, and tried seven times; all seven stopped half-finished. '
    'The later the draft, the closer it got, so the stronger it is — from the <b>Rust Guardian</b> holding a door it locked itself, '
    'to the <b>Void Devourer</b> that swallowed even “unfinished”. They do not ally and do not need to: they are seven drafts of one thing.</p>',
    '<h3>Three layers: firebox, anvil, cold shell</h3>',
    '<p>The Nether is the <b>firebox</b>, still burning; the Overworld (deepslate included) is the <b>anvil face</b>, where blows land; '
    'the End is the <b>cold shell</b> — the crust outside a casting, light and hollow. Hotter downward, thinner upward: the furnace at the '
    'bottom, the shell at the top. Build your furnace on the anvil face: build it in the firebox and you are asking your question into the '
    'fire, which will answer for the metal; the cold shell never warms at all. '
    '<b>Primordial metal</b> lies under the anvil seat, where no hammer ever reached — not in the firebox, because anything '
    'that has been through the fire is already an answer. Each tier takes its stone from deeper in the firebox, '
    'so every tier means rebuilding — not stacking another ring on top.</p>',
    '<h3>First memory and echo</h3>',
    '<p>Worldstuff is metal that has never been asked anything. Scholars call it a <b>first memory</b>: the furnace asks what it wants to '
    'become, it cannot answer, so it cannot be smelted and ignores Fortune. Its value is not hardness but whether a second piece exists — '
    'what cannot be had twice (worldgrown, or held by the seven half-finished) is dearest; what the world will grow again is an '
    '<b>echo</b> (nether star, dragon egg): it answers fast and can be mass-produced, so it is cheap.</p>',
    '<h3>The smith: the one who keeps asking</h3>',
    '<p>The sentence the metal says itself is a <b>word-spirit</b>, copied down when refining succeeds; a sentence someone wrote down is a '
    '<b>book-spirit</b> — one page, one affix. One inside, one outside, in pairs. And Tian Gong Lu is not a secret manual: it is the human '
    'world’s <b>grant</b> to the block world — method, fire, and what it ought to grow into.</p>',
    '<div class="pull">“Forget-iron is not buried. It is left by the furnace.”</div>',
]

WORK_LEDE_EN = (
    '<p class="lede">There are no seven machines in this world, only <b>one furnace asking different questions from different places</b>. '
    'So everything here falls into three groups: ask it (material furnace, forge anvil, reshape table), call it back (forge altar, keyhole, '
    'banner post, seal block), and the benches that hold those acts up (catalyst basin, bellows, mould rack, quenching basin, anvil stand, '
    'display pedestal, workshop banner). Nothing exists to add “one more machine” — each one answers a sentence already written into the lore.</p>')


def _card_view(c):
    """按当前语言给卡片换名字与描述；游戏物件优先用 en_us 里的键。"""
    if CUR != "en":
        return c
    d = dict(c)
    if c.get("en_desc"):
        d["desc"] = c["en_desc"]
    ident, kind = c.get("ident"), c.get("kind")
    if ident and kind in ("item", "block"):
        ns = "item.godsmith." if kind == "item" else "block.godsmith."
        nm = EN_LANG.get(ns + ident)
        if nm:
            d["name"] = nm
        note = EN_LANG.get("material.godsmith.%s.desc" % ident)
        if note and c.get("mat"):
            d["desc"] = note
    else:
        d["name"] = tr(c["name"])
        d["desc"] = tr(c["desc"])
    d["note"] = tr(c["note"])
    return d


def mat_card(ident, extra_tags=(), desc=None, name=None):
    p = profiles.get(ident, {})
    tier = p.get("tier")
    traits = p.get("traits", [])
    tiers = [TIERS[x][0] for x in [tier] if x in TIERS]
    tname = [t("trait.godsmith." + tr, tr) for tr in traits]
    if desc is not None:
        d = desc
    else:
        d = MATERIAL_NOTES.get(ident) or t(p.get("note") or ("material.godsmith.%s.desc" % ident), "")
    nm = name or t("item.godsmith." + ident, ident)
    for pre in (nm + "：", nm + ":"):
        if d.startswith(pre):
            d = d[len(pre):]
            break
    c = card(nm, d, tags=list(extra_tags) + tiers + tname, kind="item", ident=ident, tier=tier)
    c["mat"] = True
    return c

# ===== 一、世界观 =====
NAMES = [
    card("金属有记性", "熔炼让它忘掉「矿石」，只留下「我是铁」；锻造让它记住形状。这个世界里，金属会记得自己被怎么打过。",
         ["总纲", "世界律"], meta="docs/设定集.md §一"),
    card("记痕与习性（词条）", "每一锤是一句问话。问出来的痕迹冷却后就长成习性——界面上，它叫词条。同一句问话在别的金属上长不成一样的东西。",
         ["词条", "记性"], meta="§三·A", glyph="痕"),
    card("忘铁（炉渣）", "忘过头的金属：什么都记得一点，什么都做不成。所以匠人不埋它——撒在田里它还记得自己是矿，烧进砖里它记得自己被烧过。",
         ["炉渣", "催熟", "耐火砖"], kind="item", ident="slag", meta="§三·B"),
    card("初忆（天地造物）", "还没被问过的金属。熔炉问它「你想成为什么」，它答不出——所以不可熔炼、不吃时运、不能替代。一块只够回答一次。",
         ["天地造物", "16 种"], kind="item", ident="palm_star", meta="§三·C"),
    card("七位半成品", "世界只试过一次把自己锻成一件器物：试了七次，七次都停在半成品上。它们不结盟，也不需要——它们本来就是同一个东西。",
         ["Boss", "七稿"], meta="docs/设定/boss.md", glyph="稿"),
    card("三层世界", "下界是炉膛，还在烧；主世界（含深板岩）是砧面，挨锤的地方；末地是冷壳——铸件外面那层硬壳，轻、空。越往下越热，越往上越薄。",
         ["地理"], meta="docs/设定/geography.md", glyph="层"),
    card("七处工地", "竞技场不是七个群系，是七处工地。世界每换一次地方开工，就在那儿留一座台面：一处只生成一次，全部在出生点外一万格之内。",
         ["竞技场", "唯一", "≤10000 格"], meta="boss.md §五 / geography.md §七", glyph="场"),
    card("言灵与书灵", "言灵是金属自己说出的那句话；书灵是前人写下的一句话——一页一句，直接附一条词条。一个在里，一个在外，成对。",
         ["词条强化", "书灵"], kind="item", ident="word_spirit", meta="§三·A·5–6"),
    card("天工录", "人类世界给方块世界的一份资助：方法、火和锤。署宋应星（笔）、祝融（火）、欧冶子（锤）；执笔抄的是「抄言灵的人」。",
         ["教程书", "资助"], meta="docs/设定/tian-gong-lu.md", glyph="录"),
]

# ===== 二、装备 =====
MASTERWORK = [
    ("masterwork_starshine", "匠心·星辉", "下界之星", "最便宜的一件：比钻石剑略强。它证明的是「你能做出来」，不是「你变强了」。怎么用：当把手使，别指望它救场。"),
    ("masterwork_emberfall", "匠心·焚天", "真火碎片", "命中即点燃，对已经着火的东西多五成伤害——它只信「继续烧」这一件事。怎么用：先点一次，再捅第二刀。"),
    ("masterwork_moment", "匠心·刹那", "时之砂", "攻速 2.5，每次命中叠一层「加速」：它给的是一瞬间，不是一直强。怎么用：贴身连击，别停手。"),
    ("masterwork_abyss", "匠心·深渊", "深渊之瞳", "看得见暗处，也替暗处看着。怎么用：持在手里自带夜视；从背后捅进去的东西翻倍。"),
    ("masterwork_thunder", "匠心·雷狱", "雷霆之核", "雷不是它放的，是它把天上的引了下来。怎么用：战锤蓄力，落雷落在你砸的地方。"),
    ("masterwork_moonslash", "匠心·斩月", "掌中星辰", "它记得月亮：夜里多五成伤害，白天只剩一把好剑。怎么用：白天收着，入夜再拔。"),
    ("masterwork_mountain", "匠心·山岳", "原初金属", "还没被问过、也没有形状可以给的那块铁，直接保底传说。怎么用：大锤蓄力，一锤就是一座山压下来，挥得慢是代价。"),
    ("masterwork_dragon", "匠心·龙魂", "龙蛋", "用一块回声打出来的巨剑：它记得所有被问过的问题，所以样样都会一点，没有一样是新的。怎么用：对飞行生物多两成半伤害——它记得自己曾经会飞。"),
    ("masterwork_godsight", "匠心·神射", "智慧核心", "第二稿装满了「怎么造」，装不下一句「造什么」。它给出的答案是一支终于不是它缩小版的箭。怎么用：八刻满蓄力，箭自己找视野里的目标。"),
    ("masterwork_emberheart", "匠心·熔心", "熔心赤核", "第四稿烧不完，所以从来没有成形；穿上它的人替它挨了那一锤。怎么用：火焰与岩浆不再伤你，谁打你谁自己被烫。"),
    ("masterwork_everfrost", "匠心·霜寂", "永冻晶核", "第三稿把自己那一瞬冻住了，连自己一起。它的遗产只能是「不让时间碰到我」——只能戴在头上。怎么用：不减速、冰上不打滑、水下能呼吸。"),
    ("masterwork_earthroot", "匠心·地脉", "地脉之核", "深板岩那一层被锤得最实的地方结出来的东西，它管的是「站得住」。怎么用：站着就在回血，站着就在扛。"),
    ("masterwork_tidecaller", "匠心·潮汐", "深海之心", "第五稿一直在动，从没停下成为形状；这份遗产也是「一直在动」。怎么用：水里比岸上快，扔出去会自己回到手里。"),
    ("masterwork_voidpierce", "匠心·虚空", "虚空之核", "第七稿连「没答完」也装了进去。它送给你的是一把能穿过边境的匕首。怎么用：无视一半护甲，背刺翻倍——它找的是边界上的那道缝。"),
    ("masterwork_windstride", "匠心·疾风", "风暴之羽", "第六稿快到只落地过一次。鞋底记住的是那一次落地之前的形。怎么用：二段跳、不摔伤，落地带一圈冲击。"),
    ("masterwork_gearforge", "匠心·齿轮", "远古齿轮", "第一稿造出了能守住自己的东西，却答不出门后放什么。这是它留下的那枚齿轮。怎么用：挖得跟效率五一样快，还一次挖九个格。"),
]

CODEX = [
    ("affix_codex_common", "普通书灵", "白色 · 权重 100", "最常见的一句话：锋利、坚韧、轻足这类。拾到就能用。"),
    ("affix_codex_rare", "稀有书灵", "青色 · 权重 35", "少见一点的问法，能附到大多数装备上。"),
    ("affix_codex_precious", "珍稀书灵", "青绿 · 权重 15", "前人写得更用力的一句，只认特定部位。"),
    ("affix_codex_epic", "史诗书灵", "紫色 · 权重 6", "书里最贵的那几页之一。"),
    ("affix_codex_legendary", "传说书灵", "金色 · 权重 2", "整部《天工录》里也只出现一次的句子。"),
    ("affix_codex_special", "特殊书灵", "红色 · 只在掉落与灵铸里出现", "行为型：吸血、处决、连锁闪电、霜噬、引燃。不进常规掷骰，只能从半成品身上拿。"),
]

MACHINE = [
    ("forge_anvil", "锻造铁砧", "落锤的地方：主料 + 两份匹配添加剂 + 模具，掷品质与词条。", ["核心机器"]),
    ("material_furnace_core", "材料熔炉（核心）", "四级奇观，每级重砌。熔炼、回炉、词条强化都在同一台炉子里换模式。", ["核心机器", "四级"]),
    ("reshape_table", "重塑台", "回到岔路口：条数不变，材料只负责「推方向」。", ["词条", "史诗"]),
    ("forge_altar", "锻造祭坛", "按着半成品失败那一刻的条件把它叫回来。七态对应七稿。", ["召唤", "竞技场"]),
    ("keyhole", "钥匙孔", "插「锈蚀钥匙」开封印门——那扇门是第一稿自己锁上的。", ["竞技场"]),
    ("arena_banner_core", "战旗柱", "这一稿的编号牌：插旗，世界才知道有人在打，血条才出现。", ["竞技场"]),
]

# ===== 三、材料 =====
MAIN_METALS = ["iron_billet", "copper_billet", "bronze_ingot", "steel_ingot", "refined_iron_ingot",
               "obsidian_ingot", "mithril_ingot", "netherite_billet", "starmetal_ingot",
               "orichalcum_ingot", "primordial_metal"]
LEGENDARY = [("astral_ingot", "紫水晶碎片"), ("pyric_ingot", "烈焰粉"), ("abyssal_ingot", "海晶灯结晶"),
             ("fulgur_ingot", "红石"), ("chrono_ingot", "回响碎片"), ("terrene_ingot", "黑曜石"),
             ("titansteel_ingot", "钛锭"), ("stainless_ingot", "铬锭"), ("crucible_steel_ingot", "钨锭"),
             ("osmiridium_ingot", "锇锭"), ("cobalt_chrome_ingot", "钴锭"), ("platiniridium_ingot", "铂铱" )]
LEGENDARY[-1] = ("platiniridium_ingot", "铂锭")
EXT_METALS = ["aluminium_ingot", "magnesium_ingot", "zinc_ingot", "lead_ingot", "silver_ingot",
              "nickel_ingot", "cobalt_ingot", "chromium_ingot", "titanium_ingot", "osmium_ingot",
              "tungsten_ingot", "platinum_ingot", "iridium_ingot"]
RAW = ["raw_aluminium", "raw_magnesium", "raw_zinc", "raw_lead", "raw_silver", "raw_nickel",
       "raw_cobalt", "raw_chromium", "raw_titanium", "raw_osmium", "raw_tungsten", "raw_platinum",
       "raw_iridium"]
WORLD = [
    ("true_fire_shard", "下界炉膛还在烧的那一圈结出来的火种；火焰免疫，掉进岩浆也不化。"),
    ("primordial_metal", "压在砧座底下、锤一次也没够到的那块还没被问过的铁。不可熔炼，保底直接传说。"),
    ("earth_vein", "深板岩那一层——砧面被锤得最实的地方——结出的脉。"),
    ("palm_star", "末地冷壳上碎出来的渣，握在手里还在缓慢上浮。"),
    ("nether_star", "被凋灵拿去当心脏烧过一遍的初忆；答案被答过一次，只剩残缺记性。"),
    ("dragon_egg", "还在长的那块初忆——最强，也最难拿。"),
    ("abyss_eye", "被古人锁进远古城市的眼睛，监守者替它看着。"),
    ("time_sand", "被锁进城市里的一小段「还没发生」。"),
    ("thunder_core", "雷暴天被引雷针钉住的一瞬。"),
    ("ancient_gear", "锈蚀守卫身上那枚齿轮：第一稿唯一造出来的零件。"),
    ("wisdom_core", "机械先驱的核心：装满了「怎么造」。"),
    ("everfrost", "霜寂女皇的晶核：她把自己那一瞬冻住时结的。"),
    ("emberheart", "熔心巨像的赤核：它烧不完，也从不降温。"),
    ("abyssal_heart", "潮汐之主的心：一直在动，从不散开。"),
    ("storm_feather", "风暴织者的羽毛：它唯一落地那次留下的。"),
    ("void_core", "虚空吞噬者的核：装下了「没答完」。"),
]
EXTRA = [
    ("word_spirit", "言灵", "回炉成功时从金属嘴里抄下来的那句话。用来把行为型词条从 1 级推到 3 级。"),
    ("slag", "炉渣（忘铁）", "忘过头的金属。能吃（会中毒），也能直接催熟作物、烧成耐火砖。"),
    ("reshape_energy", "重塑能量", "给重塑台用的那一份「回到岔路口」的力气。"),
    ("stone_inferior", "下品强化石", "锻造模板的基料；越高的档给越高的保底。"),
    ("stone_common", "中品强化石", "同上。"),
    ("stone_superior", "上品强化石", "同上。"),
    ("stone_exquisite", "极品强化石", "同上。"),
    ("stone_ultimate", "终极强化石", "同上，最高一档。"),
    ("affix_template", "神匠锻造模板", "锻造时的「问法」载体：模板决定你能问出哪一类词条。"),
    ("forging_hammer", "锻造锤", "真正的工具：落锤即问话。"),
    ("protection_charm", "保护护符", "抵一次辐射。"),
    ("true_fire_lava_bucket", "真火熔岩桶", "四级炉的燃料：一池能炼一万件。"),
]

# ===== 四、方块 =====
FAMILIES = [
    ("rusted_iron", "锈铁", "废弃工坊（第一、二稿的家）", "全锈透的旧铁件：门、格栅、链子、煤堆。玩家把这儿的墙拆回去建自己的炉。"),
    ("brass", "黄铜", "机械先驱的核心室", "第二稿的建材：管、轴、铆钉、法兰。它造得比自己更精细，也更小。"),
    ("starfall", "星陨石", "高空云台（Y>180）", "六稿唯一落地的那块台子——大气最薄处凝出来的青灰石。"),
    ("truefire", "真火石", "下界熔池平台", "炉膛的壁：一直在烧，所以看上去像结了一层焦壳。"),
    ("frost", "霜石", "霜之回廊（冰刺之地）", "三稿的工地：水想往上长时被冻住的那个形状，成了砖。"),
    ("abyss", "海渊石", "深海遗迹", "五稿路过的痕迹，被水流泡成了神殿的样子。"),
    ("void", "虚空石", "末地断口", "世界被甩出去那一下的断面：看着像石头，摸上去是空的。"),
    ("obsidian", "玄石", "材料熔炉本体", "最先被造出来的东西——炉子自己的石头：黑、硬、凉。"),
    ("bone", "骨石", "远古城市（古人的库房）", "被锁进库房的抄本与遗骸，压成了石。"),
]
LAMPS = [("star_lantern", "星光灯笼", "10"), ("ember_brazier", "余烬火盆", "15"), ("frost_lamp", "霜光灯", "7"),
         ("sea_lamp", "海渊灯", "10"), ("arc_lamp", "电弧灯", "15"), ("void_lamp", "虚空灯", "5")]
DECOR = [("rusted_chain", "锈铁链", "第一稿挂在工坊门后的链子——它锁过门，后来锁住了自己。"),
         ("brass_pipe", "黄铜管", "第二稿的血管。"),
         ("iron_grate", "铁格栅", "工坊地面上的漏灰网。"),
         ("bone_fence", "骨栅栏", "古人的围栏：连自己也在用来挡风。"),
         ("rune_plate_forge", "锻造符文板", "刻着一个「问」字的板子。"),
         ("rune_plate_ward", "守护符文板", "刻着一个「别过来」的板子。"),
         ("rune_plate_storm", "风暴符文板", "刻着一个「向上」的板子。"),
         ("rune_plate_void", "虚空符文板", "刻着一个「空」的板子。"),
         ("mold_rack", "模具架", "一格一副问法。"),
         ("quenching_basin", "淬火池", "水在这里替金属记住冷。"),
         ("anvil_stand", "铁砧座", "砧面需要有东西垫着。"),
         ("coal_pile", "煤堆", "渗碳用的：让铁记住碳。"),
         ("slag_heap", "炉渣堆", "忘铁的堆处。"),
         ("cracked_tile", "裂瓦", "烧过头的瓦。"),
         ("rubble", "碎石", "工坊塌下来以后剩下的东西。"),
         ("seal_block", "封印块", "把门封死的那块石——封条是第一稿自己加的。"),
         ("display_pedestal", "展示台", "把做好的东西架起来给人看。"),
         ("catalyst_basin", "催化池", "熔炉旁边那个小池子：催化剂在这儿被量。"),
         ("forge_bellows", "风箱", "给火送气的家伙。"),
         ("forge_banner", "工坊旗", "挂起来的意思是：这里有人开工。")]
NATURE = [("star_ore", "星辰矿", "末地外岛 Y50–78 · 掌中星辰", "block"),
          ("true_fire_ore", "真火矿", "下界 Y28–40 · 真火碎片", "block"),
          ("primordial_ore", "原初矿", "主世界 Y−60~−32 · 原初金属", "block"),
          ("earth_vein_ore", "地脉矿", "深板岩 Y−32~−8 · 地脉之核", "block"),
          ("stardust_cluster", "星尘晶簇", "末地 · 掌中星辰", "block"),
          ("thunder_crystal", "雷晶", "高空 · 雷霆之核 1%", "block"),
          ("void_crystal", "虚空晶", "末地 · 深渊之瞳 1%", "block"),
          ("ice_crystal", "冰晶", "冰刺之地 · 霜石伴生", "block"),
          ("sea_crystal", "海晶", "深海 · 海渊石伴生", "block"),
          ("bone_crystal", "骨晶", "远古城市 · 骨石伴生", "block"),
          ("stardust_moss", "星尘苔", "末地地表", "block"),
          ("frost_grass", "霜草", "冰刺之地地表", "block"),
          ("sea_tendril", "海须", "深海海底", "block"),
          ("thunder_vine", "雷藤", "高空云台", "block"),
          ("void_mycelium", "虚空菌丝", "末地断口", "block"),
          ("ember_bloom", "余烬花", "下界熔池", "block"),
          ("stardust_sand", "星尘沙", "末地", "block"),
          ("ember_ash", "余烬灰", "沙漠/下界", "block"),
          ("frost_soil", "霜土", "冰刺之地", "block"),
          ("abyss_sand", "海渊沙", "深海海底", "block")]

BOSSES = [
    ("rust_guardian", "锈蚀守卫", "第一稿", "400", "废弃工坊一层", "rusted_iron",
     "它守着一扇自己锁上的门，门后面什么也没有。", "远古齿轮 → 匠心·齿轮"),
    ("mechanical_pioneer", "机械先驱", "第二稿", "800", "工坊核心室", "brass",
     "它造出了工坊，却造不出第二件别的东西。", "智慧核心 → 匠心·神射"),
    ("frost_queen", "霜寂女皇", "第三稿", "1000", "霜之回廊", "frost",
     "她把自己的那一瞬冻住了，连自己一起。", "永冻晶核 → 匠心·霜寂"),
    ("molten_colossus", "熔心巨像", "第四稿", "1200", "下界熔池平台", "truefire",
     "它烧不完，所以从来没有成形。", "熔心赤核 → 匠心·熔心"),
    ("tide_lord", "潮汐之主", "第五稿", "1200", "深海遗迹", "abyss",
     "它一直在动，所以从来没有停下成为形状。", "深海之心 → 匠心·潮汐"),
    ("storm_weaver", "风暴织者", "第六稿", "1500", "高空云台（Y>180）", "starfall",
     "它快到只落地过一次——就在那座云台上。", "风暴之羽 → 匠心·疾风"),
    ("void_devourer", "虚空吞噬者", "第七稿", "2000", "末地虚空边缘", "void",
     "它装得下一切，包括「没答完」；于是它成了一个洞。", "虚空之核 → 匠心·虚空"),
]

SECTIONS = []

def add(sid, title, sub, cards=None, article=None, hero=None, lede=""):
    """article 非空 = 图文长文分区（不渲染卡片网格）；hero = (图片路径, 图注)。"""
    SECTIONS.append(dict(id=sid, title=title, sub=sub,
                         cards=[c for c in (cards or []) if c],
                         article=article, hero=hero, lede=lede))

NAMES.append(card("装备品质七档",
                   "劣质 → 普通 → 耐用 → 优品 → 精良 → 史诗 → 传说。品质只决定两件事：容得下几条习性（词条）、保底从哪一档起。",
                   ["品质", "保底"], meta="§三·A·2–3", glyph="档"))
NAMES.append(card("灵铸",
                   "匠人自己把一句问话写进金属里——它答得出、也答得贵，所以灵铸出来的东西天生带一条特殊词条。",
                   ["词条", "来源"], meta="§三·A·3", glyph="铸"))

WORLD_ARTICLE = [
    '<p class="lead">这个世界是一件<b>被打过</b>的东西。不是被造成的，是被打过的——所以它身上到处是锤印，'
    '而且它记得每一锤。你要做的事，说到底是接着往下问。</p>',

    '<h3>一条律：金属有记性</h3>',
    '<p>熔炼让它忘掉「矿石」，只留下「我是铁」；锻造让它记住形状——每一锤是一句问话，问出来的痕迹冷却后就长成'
    '<b>习性</b>，界面上叫它<b>词条</b>。所以同一句问话，在铁上和在铜上长不出一样的东西。'
    '回炉是反过来的：请它忘掉形状。忘得掉就出精料，忘过头就成了<b>忘铁</b>——匠人不埋它，'
    '撒在田里它还记得自己是矿，烧进砖里它记得自己被烧过。</p>',

    '<h3>七稿：世界试过一次，没成</h3>',
    '<p>世界只试过一次把自己锻成一件器物，试了七次，七次都停在半成品上。'
    '越晚的那一稿越接近完成，所以也越强——从守着一扇自己锁上的门的<b>锈蚀守卫</b>，到连「没答完」也装了进去的'
    '<b>虚空吞噬者</b>。它们彼此不结盟，也不需要：它们本来就是同一个东西的七份草稿。</p>',

    '<h3>三层：炉膛、砧面、冷壳</h3>',
    '<p>下界是<b>炉膛</b>，还在烧；主世界（含深板岩）是<b>砧面</b>，挨锤的地方；末地是<b>冷壳</b>，铸件外面那层硬壳，'
    '轻、空。越往下越热，越往上越薄——最下面是炉，最上面是壳。你的炉子要砌在砧面上：'
    '在炉膛里砌炉，等于把问题问进火里，炉膛会替金属回答；冷壳根本不升温。'
    '而<b>原初金属</b>压在砧座底下、锤一次也没够到的地方——它不在炉膛里，因为进过火的料就已经是答案了。'
    '四级炉子一级比一级更深地从炉膛取石，所以每换一级就得重砌一座，而不是往上叠。</p>',

    '<h3>初忆与回声</h3>',
    '<p>天地造物是还没被问过的金属，学界叫它<b>初忆</b>：熔炉问它「你想成为什么」，它答不出，所以不可熔炼、'
    '不吃时运。它贵不贵不看硬度，只看还能不能拿到第二份——拿完就没有的（世界结出来的、七位半成品怀里抱着的）'
    '最贵；会被世界再结出来的叫<b>回声</b>（下界之星、龙蛋），答得快、能量产，所以便宜。</p>',

    '<h3>匠人：接下去问的人</h3>',
    '<p>金属自己说出口的那句话叫<b>言灵</b>，回炉成功时匠人把它抄下来；前人写下的那一句话叫<b>书灵</b>，'
    '一页一句，直接附一条词条。一个在里，一个在外，成对。而《天工录》不是谁写的秘籍，'
    '是人间对方块世界的一份<b>资助</b>——资助的是方法、火，和「该长成什么样」。</p>',

    '<div class="pull">「忘铁不埋，埋在炉边。」</div>',
]

add("world", "世界观",
    "一张剖面图，一段整体描述。要查具体的词、器物、工序，去「名词」区。",
    article=WORLD_ARTICLE, hero=("img/world_layers.png", "三层世界剖面：上面是冷壳，中间是砧面，下面是还在烧的炉膛。"))
add("names", "名词", "世界律、器物与工序的名字——正文里第一次出现的词都收在这里。", cards=NAMES)

gear = [card(t("item.godsmith.forging_hammer", "锻造锤"),
              "落锤即问话。锤的次数、落点与时机，决定金属往哪个方向长。"
              "图标是按模型 JSON 等轴测渲染的立体造型；45 个等级/强化变体共用同一套几何，只换调色板。",
              ["工具"], kind="item", ident="forging_hammer")]
gear += [card(nm, d, ["匠心之作", mat], kind="item", ident=i) for i, nm, mat, d in MASTERWORK]
gear += [card(nm, d, ["书灵", w], kind="item", ident=i) for i, nm, w, d in CODEX]
add("gear", "装备与器物", "工具、匠心之作、书灵。品质、保底这些概念在「名词」，机器在「工作方块」。", gear)

mats = [mat_card(i, ["金属·主轴"]) for i in MAIN_METALS]
mats += [mat_card(i, ["金属·传说", "山铜 + " + c]) for i, c in LEGENDARY]
mats += [mat_card(i, ["金属·扩展"]) for i in EXT_METALS]
mats += [mat_card(i, ["原始矿"]) for i in RAW]
# 天地造物 12 件的名字：abyss_eye 等 10 件还没有 item.godsmith.* 名字键（M2-C 实装时补），
# nether_star / dragon_egg 走原版键，但原版 lang 不在本地 jar 里，所以这里统一写死中文名。
WORLD_NAMES = {
    "nether_star": "下界之星", "dragon_egg": "龙蛋", "abyss_eye": "深渊之瞳",
    "time_sand": "时之砂", "thunder_core": "雷霆之核", "ancient_gear": "远古齿轮",
    "wisdom_core": "智慧核心", "everfrost": "永冻晶核", "emberheart": "熔心赤核",
    "abyssal_heart": "深海之心", "storm_feather": "风暴之羽", "void_core": "虚空之核",
}
# 能被世界反复结出来的两块 = 「回声」：答得快、能量产，所以最不值钱（设定集 §三·C·3·补）
ECHO = {"nether_star", "dragon_egg"}
WORLD_DESC = {
    "dragon_egg": "一块回声：末影龙每被打死一次，世界就再结一颗。答得快，也只够答一次——所以它不是最贵的那块。",
    "nether_star": "被凋灵拿去当心脏烧过一遍；凋灵还能再召唤，所以它也是回声。答案是别人答过的，只剩残缺的记性。",
}
world_cards = []
for i, d in WORLD:
    tags = ["天地造物", "初忆"] + (["回声 · 能再结"] if i in ECHO else ["不可复制"])
    world_cards.append(mat_card(i, tags, desc=WORLD_DESC.get(i, d), name=WORLD_NAMES.get(i)))
mats += world_cards
mats += [card(nm, d, ["辅料"], kind="item", ident=i) for i, nm, d in EXTRA]
add("material", "材料", "品级与特性取自游戏数据（material 注册表）；描述取自 docs/设定/materials.md，与将在游戏里显示的那句同源。", mats)

blocks = [card("真火熔岩", "四级炉的燃料：真火碎片 + 八桶岩浆。一池能炼一万件。", ["燃料"], kind="block", ident="true_fire_lava_still"),
          card("真火岩浆块", "三级炉炼制。走上去 10 点伤害并点燃——比原版岩浆块更不讲道理。", ["危险"], kind="block", ident="truefire_magma_block")]
blocks += [card(nm + "家族", BLOCK_LORE.get(f, d), ["家族", "工地"], kind="block", ident=f + "_bricks", note=site)
           for f, nm, site, d in FAMILIES]
blocks += [card(nm, "光照 " + lv + "。灯面有动效：一圈光从中心往外走。", ["灯", "光 " + lv], kind="block", ident=i) for i, nm, lv in LAMPS]
# 会干活 / 能右键的那批装饰归「工作方块」（见下），这里只留纯装饰
WORK_DECOR = {"seal_block", "display_pedestal", "catalyst_basin", "forge_bellows",
              "mold_rack", "quenching_basin", "anvil_stand", "forge_banner"}
blocks += [card(nm, d, ["装饰"], kind="block", ident=i) for i, nm, d in DECOR if i not in WORK_DECOR]
NATURE_LORE = {
    "star_ore": "冷壳里那块初忆的矿脉：挖开它，里面是一颗会往上飘的星。",
    "true_fire_ore": "炉膛里没熄的那口火结成了矿——它还记得自己烧过什么。",
    "primordial_ore": "世界成形之前就在的那块铁：被压在砧座底下，火也够不到，所以谁也问不动它。",
    "earth_vein_ore": "砧面被压了几十亿年的那一层，压出了一条还在跳的脉。",
    "stardust_cluster": "冷壳上结的星尘，敲碎时掉下来的就是掌中星辰。",
    "thunder_crystal": "雷暴天被引雷针钉住的电，在石头上结了晶。",
    "void_crystal": "断口里长出来的晶体——看一眼，像是被什么看回来。",
    "ice_crystal": "冰刺之地里，水想往上长的那一下被冻住，成了晶。",
    "sea_crystal": "深海石缝里长出的结晶，像被水泡软了的光。",
    "bone_crystal": "远古城市库房里的抄本与遗骸，压了几百年，结成了晶。",
    "stardust_moss": "铺在冷壳上的薄苔，踩一脚会浮起细碎的星点。",
    "frost_grass": "冰刺之地唯一还活着的东西，一夜长一寸，天亮就冻住。",
    "sea_tendril": "深海海底随水流摆动的须状植物，摸上去是暖的。",
    "thunder_vine": "攀着云台往上长的藤，雷雨天会自己亮起来。",
    "void_mycelium": "断口边缘爬着的菌丝：碰到它，你会忘记自己刚才要去哪儿。",
    "ember_bloom": "熔池边上开的花，花瓣是还没冷透的灰。",
    "stardust_sand": "冷壳风化成的沙，抓一把会漏出星点。",
    "ember_ash": "烧过头的灰，握在手里还有一点温。",
    "frost_soil": "冻了几百年的土，挖开下面还是冰。",
    "abyss_sand": "深海的沙，压得很实，踩上去没有声音。",
}
blocks += [card(nm, NATURE_LORE.get(i, where), ["自然", "世界生成"], kind="block", ident=i, note=where)
           for i, nm, where, kind in NATURE]
add("block", "方块", "自然生成、九家族建材、灯与装饰。会干活的那批在下一页「工作方块」。", blocks)

# ===== 工作方块：机器、祭坛、台面 =====
WORK_TAGS = {
    "material_furnace_core": ["核心机器", "四级", "岩浆池"],
    "forge_anvil": ["核心机器", "锻造"],
    "reshape_table": ["词条", "史诗"],
    "forge_altar": ["召唤", "竞技场"],
    "keyhole": ["竞技场", "封印"],
    "arena_banner_core": ["竞技场"],
    "seal_block": ["封印"],
    "display_pedestal": ["展示"],
    "catalyst_basin": ["熔炉"],
    "forge_bellows": ["熔炉"],
    "mold_rack": ["模具"],
    "quenching_basin": ["工序"],
    "anvil_stand": ["工序"],
    "forge_banner": ["装饰"],
}
WORK_DESC = {
    "material_furnace_core": "四级奇观：一级 3×3×3、二级 5×4×5、三级 7×5×7、四级 9×6×9。"
                             "每级重新建造——问法换了就得重砌一座；熔炼、回炉、词条强化在同一台炉子里换模式。",
    "forge_anvil": "落锤的地方：主料 + 两份匹配添加剂 + 模具，掷品质与词条。",
    "reshape_table": "回到岔路口：条数不变，材料只负责「推方向」。",
    "forge_altar": "按着半成品失败那一刻的条件把它叫回来。七态对应七稿。",
    "keyhole": "插「锈蚀钥匙」开封印门——那扇门是第一稿自己锁上的。",
    "arena_banner_core": "这一稿的编号牌：插旗，世界才知道有人在打，血条才出现。",
    "seal_block": "把门封死的那块石——封条是第一稿自己加的。",
    "display_pedestal": "把做好的东西架起来给人看。",
    "catalyst_basin": "熔炉旁边那个小池子：催化剂在这儿被量。",
    "forge_bellows": "给火送气的家伙。",
    "mold_rack": "一格一副问法。",
    "quenching_basin": "水在这里替金属记住冷。",
    "anvil_stand": "砧面需要有东西垫着。",
    "forge_banner": "挂起来的意思是：这里有人开工。",
}
work = []
for i, nm, d, _tags in MACHINE:
    work.append(card(nm, WORK_DESC.get(i, d), WORK_TAGS.get(i, []), kind="block", ident=i))
for i, nm, d in DECOR:
    if i in WORK_DECOR:
        work.append(card(nm, WORK_DESC.get(i, d), WORK_TAGS.get(i, ["工序"]), kind="block", ident=i))
WORK_LEDE = (
    '<p class="lede">世界里没有七台机器，只有<b>同一个炉子在不同位置上换问法</b>。所以这里的东西按用途分三组：'
    '问它（材料熔炉、锻造铁砧、重塑台）、把它叫回来（锻造祭坛、钥匙孔、战旗柱、封印块），'
    '以及给这些事垫场子的台面（催化池、风箱、模具架、淬火池、铁砧座、展示台、工坊旗）。'
    '没有一样是为「多一个机器」而存在的——每一样都对应一句已经写进设定的话。</p>')
add("work", "工作方块", "能右键、能放东西、会干活的那一类：机器、祭坛、台面、封印。", work, lede=WORK_LEDE)

bosses = [card(nm, d, [fan, "血量 " + hp, site], kind="block", ident=fam + "_bricks", note=drop) for _, nm, fan, hp, site, fam, d, drop in BOSSES]
add("boss", "七位半成品", "同一件作品的七份草稿：越晚越强，新稿只会更晚更强。每处工地世界里只生成一座，全部在出生点外一万格之内。图标暂用各处的工地建材。", bosses)

# ===== 八、未验证（docs/设定/future.md）=====
_fut_cards = []
for _grp in ("lore", "material", "equip", "affix", "boss"):
    for _c in FUTURE.get(_grp, []):
        _cc = card(_c["name"], _c["desc"], _c["tags"], meta=_c["meta"])
        _cc["en_name"] = _c["name"]
        _cc["en_desc"] = _c["en_desc"] or ""
        _cc["unverified"] = True
        _fut_cards.append(_cc)
if _fut_cards:
    add("future", "未验证 · 后续更新",
        "还没写进代码的东西：可以改、可以删，代码会话不按它排期。黑底黄问号 = 未验证。", _fut_cards)

# ---------- 渲染 ----------
def esc(s):
    return (s or "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

def chip(text, cls=""):
    return '<span class="chip %s">%s</span>' % (cls, esc(text))

def render_card(c):
    c = _card_view(c)
    if c.get("unverified"):
        # 未验证条目：黑底 + 黄色大问号（用户 2026-12-06 指定）
        inner = '<img src="%s" alt="">' % PLACEHOLDER
    elif not c["ident"]:
        # 概念卡没有贴图，用一枚字牌当图标（比「占位图」像设计、也一眼分得清名词与实物）
        g = c.get("glyph") or (c["name"][0] if c["name"] else "?")
        inner = '<span class="term">%s</span>' % esc(g)
    else:
        inner = ico_inner(c["kind"], c["ident"])
    tier_cls = " tier-" + c["tier"] if c["tier"] else ""
    tcol = (' style="--tc:%s"' % TIERS[c["tier"]][1]) if c["tier"] in TIERS else ""
    chips = "".join(chip(x, "tier" if x in [v[0] for v in TIERS.values()]
                          else ("uv" if x == "未验证" else "")) for x in c["tags"])
    if c.get("unverified"):
        pass
    elif not c["ident"]:
        pass
    elif "image/svg+xml" in inner:
        chips = '<span class="chip ph">占位图</span>' + chips
    elif c["ident"] and c["ident"] in RENDERED:
        chips = '<span class="chip d3d">3D 模型</span>' + chips
    meta = ('<div class="meta">%s</div>' % esc(c["meta"])) if c["meta"] else ""
    note = ('<div class="note">%s</div>' % esc(c["note"])) if c["note"] else ""
    desc = ('<p class="desc">%s</p>' % esc(c["desc"])) if c["desc"] else ""
    data = esc(c["name"] + " " + " ".join(c["tags"]) + " " + c["desc"])
    return ('<article class="card%s" data-s="%s"%s>'
            '<div class="ico">%s</div>'
            '<div class="body"><h3>%s</h3>%s%s%s%s</div></article>'
            % (tier_cls, data, tcol, inner,
               esc(c["name"]), chips and '<div class="chips">%s</div>' % chips, desc, meta, note))

# ---------- 去重（只针对材料条目） ----------
# primordial_metal 既是「主轴材料」又在「天地造物」清单里被列了一次，会画两张卡。
# 注意：别的分区（世界观 / 装备 / 方块）的卡片只是「借某个 id 的图标」，
# 不能按 ident 全局去重，否则「忘铁（炉渣）」「七位半成品」这类概念卡会被误删。
DUPLICATES = []
for sec in SECTIONS:
    if sec["id"] != "material":
        continue
    seen = {}
    kept = []
    for c in sec["cards"]:
        if c.get("mat") and c["ident"] in seen:
            first = seen[c["ident"]]
            for tg in c["tags"]:
                if tg not in first["tags"]:
                    first["tags"].append(tg)
            DUPLICATES.append(c["ident"])
            continue
        if c.get("mat"):
            seen[c["ident"]] = c
        kept.append(c)
    sec["cards"] = kept

HTML = """<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>神匠 · 设定 wiki</title>
<style>
:root{
  --bg:#14100e; --bg2:#1b1512; --panel:#221a15; --panel2:#2a201a;
  --line:#4a3527; --line2:#6b4a33; --ink:#f0dcc2; --dim:#bda78f; --dim2:#8d7a66;
  --ember:#ff8c1a; --lava:#ffb347; --ash:#8a7a6c;
}
*{box-sizing:border-box}
html{scroll-behavior:smooth}
body{
  margin:0; color:var(--ink); background:var(--bg);
  font:15px/1.75 "PingFang SC","Microsoft YaHei","Noto Sans SC",system-ui,sans-serif;
  background-image:
    radial-gradient(1200px 600px at 20% -10%, #3a1d0d55, transparent 70%),
    radial-gradient(900px 500px at 90% 10%, #2a120844, transparent 70%),
    repeating-linear-gradient(0deg,#00000018 0 2px,transparent 2px 4px),
    repeating-linear-gradient(90deg,#00000010 0 3px,transparent 3px 7px);
}
a{color:var(--lava);text-decoration:none}
.wrap{max-width:1360px;margin:0 auto;padding:0 20px 80px}

/* ===== 头部：熔炉口 ===== */
header.top{position:relative;padding:54px 0 34px;text-align:center;overflow:hidden;border-bottom:1px solid var(--line)}
header.top:before{
  content:"";position:absolute;inset:auto 0 0 0;height:3px;
  background:linear-gradient(90deg,transparent,#8a2d0a,var(--ember),#8a2d0a,transparent);
  box-shadow:0 0 22px #ff6a0088;animation:breathe 5s ease-in-out infinite;
}
@keyframes breathe{0%,100%{opacity:.55}50%{opacity:1}}
h1{margin:0;font-size:40px;letter-spacing:.14em;font-weight:700;
   background:linear-gradient(180deg,#ffe3b8,#ffb347 45%,#c2571a);
   -webkit-background-clip:text;background-clip:text;color:transparent;
   text-shadow:0 0 28px #ff7a1a33}
.sub{margin:10px 0 0;color:var(--dim);letter-spacing:.25em;font-size:12px;text-transform:uppercase}
.oath{max-width:760px;margin:22px auto 0;padding:14px 20px;border-left:3px solid var(--ember);
  background:linear-gradient(90deg,#2a1a1055,transparent);color:#e9d3b6;font-size:15px;text-align:left}
.oath b{color:var(--lava)}
a.lang{position:absolute;right:0;top:18px;font-size:12px;letter-spacing:.18em;
  padding:6px 12px;border:1px solid var(--line2);border-radius:2px;color:var(--lava);
  background:#1d1613cc;text-decoration:none}
a.lang:hover{border-color:var(--ember);box-shadow:0 0 12px #ff8c1a33}

/* ===== 工具条 ===== */
.toolbar{position:sticky;top:0;z-index:20;display:flex;gap:12px;align-items:center;flex-wrap:wrap;
  padding:12px 0;background:linear-gradient(180deg,#15100dee,#15100dcc);backdrop-filter:blur(6px);
  border-bottom:1px solid #2a1f19}
.search{flex:1;min-width:220px;position:relative}
.search input{width:100%;padding:10px 14px 10px 36px;color:var(--ink);background:#1d1613;
  border:1px solid var(--line);border-radius:2px;outline:none;font-size:14px}
.search input:focus{border-color:var(--ember);box-shadow:0 0 0 2px #ff8c1a22 inset,0 0 14px #ff8c1a22}
.search:before{content:"";position:absolute;left:12px;top:11px;width:12px;height:12px;
  border:2px solid var(--line2);border-radius:50%;box-sizing:border-box}
.search:after{content:"";position:absolute;left:22px;top:21px;width:6px;height:2px;
  background:var(--line2);transform:rotate(45deg)}
.count{color:var(--dim2);font-size:12px;white-space:nowrap}

/* ===== 侧边导航 ===== */
.layout{display:grid;grid-template-columns:210px 1fr;gap:28px;margin-top:26px;align-items:start}
nav.side{position:sticky;top:64px;padding:14px;border:1px solid var(--line);
  background:linear-gradient(180deg,var(--panel),#1b1410);border-radius:3px;
  background-image:radial-gradient(circle at 6px 6px,#6b4a33 1.4px,transparent 1.6px),
                   radial-gradient(circle at calc(100% - 6px) 6px,#6b4a33 1.4px,transparent 1.6px),
                   radial-gradient(circle at 6px calc(100% - 6px),#6b4a33 1.4px,transparent 1.6px),
                   radial-gradient(circle at calc(100% - 6px) calc(100% - 6px),#6b4a33 1.4px,transparent 1.6px);
}
nav.side .ttl{font-size:11px;letter-spacing:.3em;color:var(--dim2);margin:2px 0 12px;text-transform:uppercase}
nav.side a{display:flex;justify-content:space-between;padding:8px 10px;margin-bottom:4px;color:var(--dim);
  border-left:2px solid transparent;border-radius:2px;font-size:14px}
nav.side a:hover{background:#2e211a;color:var(--ink);border-left-color:var(--ember)}
nav.side a i{font-style:normal;color:var(--dim2);font-size:12px}

/* ===== 分区 ===== */
section{margin:42px 0 0;scroll-margin-top:70px}
header.sec h2{margin:0;font-size:24px;letter-spacing:.1em;color:#ffd9a8;display:inline-block}
header.sec h2:after{content:"";display:block;height:2px;margin-top:8px;
  background:linear-gradient(90deg,var(--ember),#ff6a0022);box-shadow:0 0 10px #ff6a0055}
header.sec p{margin:10px 0 20px;color:var(--dim2);font-size:13px}

/* ===== 卡片 ===== */
/* ===== 世界观长文 ===== */
figure.hero{margin:0 0 34px;border:1px solid var(--line);background:#0b0908;position:relative;overflow:hidden}
figure.hero img{display:block;width:100%;height:auto}
figure.hero:after{content:"";position:absolute;inset:0;box-shadow:inset 0 0 110px #000000d0;pointer-events:none}
figure.hero figcaption{padding:10px 16px;font-size:12.5px;color:var(--dim2);border-top:1px solid var(--line);letter-spacing:.05em}
.prose{max-width:78ch;margin:0 auto}
.prose p{margin:0 0 22px;font-size:16.5px;line-height:1.95;color:#e9d6be}
.prose p.lead{font-size:18.5px;color:#f9ead6}
.prose h3{margin:34px 0 14px;font-size:15px;letter-spacing:.16em;color:var(--lava);font-weight:600}
.prose h3:before{content:"§ ";color:var(--line2)}
.prose b{color:#ffcf9a;font-weight:600}
.prose .pull{margin:40px auto 6px;max-width:52ch;text-align:center;font-size:19px;letter-spacing:.08em;
  color:#ffcf9a;padding:20px 0;border-top:1px solid var(--line);border-bottom:1px solid var(--line)}

.lede-wrap{max-width:88ch;margin:0 0 30px;padding:18px 22px;border-left:2px solid var(--line2);
  background:linear-gradient(90deg,#2a1a1044,transparent 85%)}
.lede-wrap .lede{margin:0;font-size:15.5px;line-height:1.9;color:#d8c4ac}
.lede-wrap b{color:#ffcf9a;font-weight:600}

.term{display:flex;align-items:center;justify-content:center;width:48px;height:48px;
  font-size:26px;line-height:1;color:#ffcf9a;letter-spacing:0;
  background:radial-gradient(circle at 50% 45%,#5a2a10 0%,#2a1810 62%,#1b120d 100%);
  border:1px solid #6b4a33;box-shadow:inset 0 0 0 1px #00000060,inset 0 -6px 12px #00000055;
  font-family:"Songti SC","SimSun","Noto Serif SC",serif}

.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(300px,1fr));gap:14px}
.card{display:flex;gap:14px;padding:14px;border:1px solid var(--line);border-radius:3px;
  background:linear-gradient(160deg,var(--panel2),#1c1510 65%);
  box-shadow:inset 0 1px 0 #ffffff0d, 0 2px 0 #00000055;
  background-image:radial-gradient(circle at 7px 7px,#5a4030 1.3px,transparent 1.5px),
                   radial-gradient(circle at calc(100% - 7px) calc(100% - 7px),#5a4030 1.3px,transparent 1.5px);
  transition:border-color .15s,transform .15s,box-shadow .15s}
.card:hover{border-color:var(--line2);transform:translateY(-2px);
  box-shadow:inset 0 1px 0 #ffffff12,0 6px 18px #00000066,0 0 0 1px #ff8c1a22}
.card .ico{flex:0 0 56px;height:56px;display:grid;place-items:center;border:1px solid #3a2a20;
  background:radial-gradient(circle at 50% 40%,#3a2a20,#20181450);border-radius:2px;position:relative}
.card .ico:after{content:"";position:absolute;inset:0;box-shadow:inset 0 0 18px #ff7a1a18;pointer-events:none}
.card .ico img{width:48px;height:48px;image-rendering:pixelated}
.card .ico img.smooth{image-rendering:auto}   /* 3D 等轴测渲染图：平滑缩放 */
/* 动画贴图：把 16×16N 的竖条当成雪碧图逐帧滚动（steps 的跳变刚好等于一帧高） */
.card .ico .spr{display:block;position:relative;width:48px;height:48px;overflow:hidden}
.card .ico .spr img{position:absolute;left:0;top:0;width:48px;height:calc(48px * var(--n));
  image-rendering:pixelated;animation:spr var(--dur) steps(var(--n)) infinite}
.card .ico .spr .frm{position:absolute;right:-2px;bottom:-2px;font-size:9px;line-height:1;
  font-style:normal;padding:1px 2px;border-radius:2px;color:#ffd9a0;background:#000000aa;
  border:1px solid #7a5322;letter-spacing:0}
@keyframes spr{to{transform:translateY(-100%)}}
@media (prefers-reduced-motion:reduce){
  /* 减少动效时停在「中位帧」——和以前静态图看到的是同一帧 */
  .card .ico .spr img{animation:none;transform:translateY(calc(-100% * var(--mid) / var(--n)))}
}
.card .body{min-width:0;flex:1}
.card h3{margin:0 0 6px;font-size:16px;color:#ffe0b8;letter-spacing:.03em}
.chips{display:flex;flex-wrap:wrap;gap:5px;margin:0 0 8px}
.chip{font-size:11px;line-height:1.6;padding:1px 7px;border:1px solid #4a3527;border-radius:10px;
  color:#d8b186;background:#2e2118}
.chip.tier{color:var(--tc,#d8b186);border-color:currentColor;background:#00000022}
.chip.ph{color:#8d7a66;border-style:dashed;background:#00000033}
.chip.d3d{color:#ffd9a0;border-color:#7a5322;background:#2a1c10}
.chip.uv{color:#ffd21a;border-color:#8a6a12;background:#241d05}
.card .desc{margin:0;color:var(--dim);font-size:13px;line-height:1.72}
.card .meta{margin-top:7px;font-size:11px;color:#7d6a58;letter-spacing:.04em}
.card .note{margin-top:6px;font-size:11px;color:#a9855c;font-style:italic}
.card[data-s*=""]{}

/* ===== 尾 ===== */
footer{margin-top:70px;padding-top:22px;border-top:1px solid var(--line);color:var(--dim2);font-size:12px;
  display:flex;justify-content:space-between;gap:14px;flex-wrap:wrap}
footer .sig{color:#7d6a58}
@media (max-width:860px){.layout{grid-template-columns:1fr}nav.side{display:none}h1{font-size:28px}}
</style></head><body>
<div class="wrap">
<header class="top">
  <h1>神匠 · 设定 wiki</h1>
  <div class="sub">Godsmith · World Compendium</div>
  <a class="lang" href="__LANGHREF__" title="switch language">__LANGTEXT__</a>
  <div class="oath"><b>世界是一条律：金属有记性。</b>火是问，锤是句读。它试过把自己锻成一件器物，七次都停在半成品上——你就是那个接着问下去的人。</div>
</header>

<div class="toolbar">
  <div class="search"><input id="q" type="search" placeholder="搜条目 / 材料 / 特性 / 场地…（按 / 聚焦）" autocomplete="off"></div>
  <div class="count" id="count"></div>
</div>

<div class="layout">
  <nav class="side"><div class="ttl">目录</div>__NAV__</nav>
  <main>__BODY__</main>
</div>

<footer>
  <div>图标为占位符的条目表示游戏内还没有对应贴图；带「动」角标的是游戏里的动画贴图，页面上按原速循环播放（系统开了「减少动态效果」时停在代表帧）。材料品级 / 特性 / 描述直接取自 <code>material</code> 注册表与 lang，与游戏内 tooltip 同源。</div>
  <div class="sig">《天工录》抄本 · 宋应星 笔 / 祝融 火 / 欧冶子 锤</div>
</footer>
</div>
<script>
const q=document.getElementById('q'),cards=[...document.querySelectorAll('.card')],
      secs=[...document.querySelectorAll('section')],cnt=document.getElementById('count');
function apply(){
  const k=q.value.trim().toLowerCase();let n=0;
  cards.forEach(c=>{
    const hit=!k||(c.dataset.s||'').toLowerCase().includes(k);
    c.style.display=hit?'':'none';if(hit)n++;
  });
  secs.forEach(s=>{
    if(s.classList.contains('art')){
      s.style.display=(!k||(s.dataset.s||'').toLowerCase().includes(k))?'':'none';return;
    }
    const vis=[...s.querySelectorAll('.card')].some(c=>c.style.display!=='none');
    s.style.display=vis?'':'none';});
  cnt.textContent=k?(n+' / '+cards.length+' 条'):(cards.length+' 条');
}
q.addEventListener('input',apply);
document.addEventListener('keydown',e=>{
  if(e.key==='/'&&document.activeElement!==q){e.preventDefault();q.focus();}
  if(e.key==='Escape'){q.value='';apply();q.blur();}
});
apply();
</script>
</body></html>"""

CHROME_EN = [
    ("神匠 · 设定 wiki", "Godsmith · Compendium"),
    ("Godsmith · World Compendium", "A world that remembers every blow"),
    ("世界是一条律：金属有记性。", "One law holds this world: <b>metal remembers</b>. "),
    ("火是问，锤是句读。它试过把自己锻成一件器物，七次都停在半成品上——你就是那个接着问下去的人。",
     " Fire is the question, the hammer the punctuation. It tried to forge itself into one object, and stopped half-finished seven times — you are the one who keeps asking."),
    ("搜条目 / 材料 / 特性 / 场地…（按 / 聚焦）", "Search entries / materials / traits / sites… (press /)"),
    ("<div class=\"ttl\">目录</div>", "<div class=\"ttl\">Contents</div>"),
    ("图标为占位符的条目表示游戏内还没有对应贴图；带「动」角标的是游戏里的动画贴图，页面上按原速循环播放（系统开了「减少动态效果」时停在代表帧）。材料品级 / 特性 / 描述直接取自 <code>material</code> 注册表与 lang，与游戏内 tooltip 同源。",
     "A placeholder icon means no in-game texture yet; a “动” badge means an animated texture looping at game speed (held on a representative frame under reduced motion). Tier, traits and descriptions come from the <code>material</code> registry and lang — the same source as the tooltip."),
    ("《天工录》抄本 · 宋应星 笔 / 祝融 火 / 欧冶子 锤",
     "A copy of Tian Gong Lu · Song Yingxing (brush) / Zhurong (fire) / Ouyezi (hammer)"),
    ("条", "entries"),
]


def build(lang_code):
    """生成一份页面；lang_code = 'zh' / 'en'。"""
    global CUR
    CUR = lang_code
    nav = "".join('<a href="#%s">%s%s</a>'
                  % (x["id"], esc(tr(x["title"])),
                     "" if x.get("article") else "<i>%d</i>" % len(x["cards"])) for x in SECTIONS)
    body = []
    for x in SECTIONS:
        head = '<header class="sec"><h2>%s</h2><p>%s</p></header>' % (esc(tr(x["title"])), esc(tr(x["sub"])))
        lede = x.get("lede") or ""
        if lang_code == "en" and x["id"] == "work":
            lede = WORK_LEDE_EN
        if lede:
            head += '<div class="lede-wrap">%s</div>' % lede
        if x.get("article"):
            art = x.get("article_en") if lang_code == "en" and x.get("article_en") else x["article"]
            src, cap = x["hero"]
            cap_t = tr(cap)
            hero = ('<figure class="hero"><img src="%s" alt="%s"><figcaption>%s</figcaption></figure>'
                    % (_data_uri(ROOT / "docs/设定/wiki" / src), esc(cap_t), esc(cap_t)))
            plain = re.sub(r"<[^>]+>", " ", "".join(art))
            body.append('<section id="%s" class="art" data-s="%s">%s%s<div class="prose">%s</div></section>'
                        % (x["id"], esc(tr(x["title"]) + " " + tr(x["sub"]) + " " + plain), head, hero,
                           "".join(art)))
        else:
            body.append('<section id="%s">%s<div class="grid">%s</div></section>'
                        % (x["id"], head, "".join(render_card(c) for c in x["cards"])))

    tpl = HTML
    if lang_code == "en":
        tpl = tpl.replace('<html lang="zh-CN">', '<html lang="en">')
        for a, b in CHROME_EN:
            tpl = tpl.replace(a, b)
    tpl = tpl.replace("__LANGHREF__", "index-en.html" if lang_code == "zh" else "index.html")
    tpl = tpl.replace("__LANGTEXT__", "EN" if lang_code == "zh" else "中文")
    html = tpl.replace("__NAV__", nav).replace("__BODY__", "\n".join(body))
    out = ROOT / ("docs/设定/wiki/index.html" if lang_code == "zh" else "docs/设定/wiki/index-en.html")
    out.parent.mkdir(parents=True, exist_ok=True)
    io.open(out, "w", encoding="utf-8", newline="\n").write(html)
    return html, out


html, OUT = build("zh")
html_en, OUT_EN = build("en")
CUR = "zh"

icons = sum(1 for s_ in SECTIONS for c in s_["cards"] if has_icon(c["kind"], c["ident"]))
total = sum(len(s_["cards"]) for s_ in SECTIONS)
verify = sum(1 for s_ in SECTIONS for c in s_["cards"] if c.get("unverified"))
print("SECTIONS=%d CARDS=%d ICONS=%d PLACEHOLDER=%d ANIM=%d UNVERIFIED=%d" %
      (len(SECTIONS), total, icons, total - icons, len(ANIMATED), verify))
print("BYTES zh=%d en=%d" % (len(html.encode("utf-8")), len(html_en.encode("utf-8"))))
if DUPLICATES:
    print("DEDUP=" + ",".join(DUPLICATES))
print("OUT=" + str(OUT.relative_to(ROOT)).replace("\\", "/") + " / " + str(OUT_EN.relative_to(ROOT)).replace("\\", "/"))
