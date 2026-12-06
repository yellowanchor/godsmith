"""把 elements（3D）物品模型渲染成一张等轴测 PNG，给设定 wiki 当图标用。

为什么需要它：wiki 之前直接拿 textures/item/<id>.png 当图标，但锻造锤这类物品
的贴图是一张 32x32 的「调色板图集」（每个 8px 方块一块颜色），真正在游戏里看到
的形状来自 models/item/<id>.json 里的 elements。直接贴图 = 一堆色块拼贴画。

用法：
    python docs/设定/wiki/render_item3d.py forging_hammer
    python docs/设定/wiki/render_item3d.py forging_hammer --size 128 --view gui

输出：docs/设定/wiki/render/<模型名>.png（透明背景，可直接 <img> 引用）

几何约定（1.21.1）：模型坐标 0..16、y 向上、+z 朝向观察者（南）。
每个面的四个角按原版 FaceBakery 的顺序给出，uv 取值范围恒为 0..16
（无论贴图多少像素，0..16 都铺满整张贴图）。
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image

# ---------------------------------------------------------------------------
# 路径：脚本放在 <仓库>/docs/设定/wiki/，向上找含 src/main/resources 的那一层
# ---------------------------------------------------------------------------


def find_root(start: Path) -> Path:
    for p in [start] + list(start.parents):
        if (p / "src/main/resources/assets/godsmith").is_dir():
            return p
    raise SystemExit("找不到仓库根（应包含 src/main/resources/assets/godsmith）")


ROOT = find_root(Path(__file__).resolve().parent)
ASSETS = ROOT / "src/main/resources/assets/godsmith"
OUT_DIR = Path(__file__).resolve().parent / "render"

# 原版贴图（方块/物品）在 dev 环境的 client-extra jar 里，需要时现读
VANILLA_JARS = sorted((ROOT / "build/moddev/artifacts").glob("*client-extra*.jar"))

# 每个方向取哪三个坐标轴当 (u, v)。None 表示该轴固定。
# 顺序与 net/minecraft/client/renderer/block/model/FaceBakery 一致：
# 每个面给出 4 个角，依次对应 uv 的 (u1,v1) (u2,v1) (u2,v2) (u1,v2)
FACES = {
    # 方向: (固定轴, 固定取值 'lo'/'hi', 沿 u 的轴, u 的 lo/hi, 沿 v 的轴, v 的 lo/hi)
    "down":  ("y", "lo", "x", "lo", "z", "hi"),
    "up":    ("y", "hi", "x", "hi", "z", "hi"),
    "north": ("z", "lo", "x", "hi", "y", "hi"),
    "south": ("z", "hi", "x", "lo", "y", "hi"),
    "west":  ("x", "lo", "z", "hi", "y", "hi"),
    "east":  ("x", "hi", "z", "lo", "y", "hi"),
}
# 每个方向的法线（模型空间）
NORMALS = {
    "down": (0, -1, 0), "up": (0, 1, 0),
    "north": (0, 0, -1), "south": (0, 0, 1),
    "west": (-1, 0, 0), "east": (1, 0, 0),
}


def _corners(el: dict, direction: str) -> list[tuple[float, float, float]]:
    fx, fy, fz = (float(v) for v in el["from"])
    tx, ty, tz = (float(v) for v in el["to"])
    X = {"lo": fx, "hi": tx}
    Y = {"lo": fy, "hi": ty}
    Z = {"lo": fz, "hi": tz}
    table = {
        # 四个角依次是 uv 的 (0,0) (1,0) (1,1) (0,1)，值与 FaceBakery 对齐
        "down":  [(fx, fy, tz), (fx, fy, fz), (tx, fy, fz), (tx, fy, tz)],
        "up":    [(tx, ty, tz), (tx, ty, fz), (fx, ty, fz), (fx, ty, tz)],
        "north": [(tx, ty, fz), (tx, fy, fz), (fx, fy, fz), (fx, ty, fz)],
        "south": [(fx, ty, tz), (fx, fy, tz), (tx, fy, tz), (tx, ty, tz)],
        "west":  [(fx, ty, tz), (fx, fy, tz), (fx, fy, fz), (fx, ty, fz)],
        "east":  [(tx, ty, fz), (tx, fy, fz), (tx, fy, tz), (tx, ty, tz)],
    }
    return [(float(p[0]), float(p[1]), float(p[2])) for p in table[direction]]


# ---------------------------------------------------------------------------
# 模型与贴图加载
# ---------------------------------------------------------------------------


def load_model(model_id: str) -> dict:
    """读 models/item/<name>.json，顺着 parent 链补 elements/textures。"""
    name = model_id.split(":")[-1].split("/")[-1]
    path = ASSETS / "models/item" / (name + ".json")
    if not path.is_file():
        raise SystemExit("找不到模型：" + str(path))
    data = json.loads(path.read_text(encoding="utf-8"))
    textures = dict(data.get("textures", {}))
    parent = data.get("parent")
    elements = data.get("elements")
    display = dict(data.get("display", {}))
    # 只跟 godsmith 自己的父模型；父模型是 minecraft:block/block 时不需要跟
    seen = set()
    while elements is None and parent and parent not in seen:
        seen.add(parent)
        pname = parent.split(":")[-1].split("/")[-1]
        ppath = ASSETS / "models/item" / (pname + ".json")
        if not ppath.is_file():
            break
        pdata = json.loads(ppath.read_text(encoding="utf-8"))
        for k, v in pdata.get("textures", {}).items():
            textures.setdefault(k, v)
        for k, v in pdata.get("display", {}).items():
            display.setdefault(k, v)
        elements = pdata.get("elements")
        parent = pdata.get("parent")
    if not elements:
        raise SystemExit("这个模型没有 elements（是 2D 贴图物品）：" + model_id)
    data["textures"] = textures
    data["elements"] = elements
    data["display"] = display
    return data


def load_texture(ref: str) -> Image.Image:
    ns, _, path = ref.partition(":")
    rel = path if "/" in path else "item/" + path
    if ns == "godsmith":
        p = ASSETS / "textures" / (rel + ".png")
        if p.is_file():
            return Image.open(p).convert("RGBA")
    else:
        for jar in VANILLA_JARS:
            with ZipFile(jar) as z:
                inner = "assets/%s/textures/%s.png" % (ns, rel)
                if inner in z.namelist():
                    import io
                    return Image.open(io.BytesIO(z.read(inner))).convert("RGBA")
    raise SystemExit("找不到贴图：" + ref)


# ---------------------------------------------------------------------------
# 变换：模型空间 -> 视图空间
# ---------------------------------------------------------------------------


def rotation_matrix(axis: str, deg: float) -> np.ndarray:
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def view_matrix(model: dict, view: str) -> np.ndarray:
    """取 display[view] 的欧拉角，按原版顺序 X -> Y -> Z 组合（先 X 后 Y 后 Z）。"""
    d = model.get("display", {}).get(view) or {}
    rx, ry, rz = (d.get("rotation") or [0, 0, 0])[:3]
    # 原版 ItemTransform：mulPose(XP) -> mulPose(YP) -> mulPose(ZP)，后乘即左乘组合
    return rotation_matrix("x", rx) @ rotation_matrix("y", ry) @ rotation_matrix("z", rz)


def element_rotation(el: dict) -> tuple[np.ndarray, np.ndarray, float]:
    r = el.get("rotation")
    if not r:
        return np.eye(3), np.zeros(3), 1.0
    origin = np.array(r.get("origin", [8, 8, 8]), dtype=float)
    deg = float(r.get("angle", 0.0))
    rescale = float(r.get("rescale", 1.0)) if r.get("rescale") else 1.0
    return rotation_matrix(r["axis"], deg), origin, rescale


# ---------------------------------------------------------------------------
# 光栅化
# ---------------------------------------------------------------------------


def shade_for(direction: str, n_view: np.ndarray) -> float:
    """简易三点光：主要来自左上前方，朝向越正越亮。"""
    light = np.array([-0.45, 0.62, 0.65])
    light /= np.linalg.norm(light)
    lam = max(0.0, float(np.dot(n_view, light)))
    base = 0.62 + 0.38 * lam
    if direction == "down":
        base *= 0.92
    return base


def render(model_id: str, size: int = 128, view: str = "gui", ss: int = 4) -> Image.Image:
    model = load_model(model_id)
    V = view_matrix(model, view)

    # 1) 收集所有面的三个角 + uv + 贴图 + 亮度
    tris = []
    tex_cache: dict[str, np.ndarray] = {}
    for el in model["elements"]:
        erot, eorg, erescale = element_rotation(el)
        for direction, face in (el.get("faces") or {}).items():
            if direction not in FACES:
                continue
            uv = face.get("uv") or [0, 0, 16, 16]
            u1, v1, u2, v2 = (float(x) for x in uv)
            tex_ref = face.get("texture") or el.get("texture") or "#missing"
            if tex_ref.startswith("#"):
                tex_ref = model["textures"].get(tex_ref[1:], "")
            if not tex_ref:
                continue
            if tex_ref not in tex_cache:
                img = load_texture(tex_ref)
                tex_cache[tex_ref] = np.asarray(img, dtype=np.float32) / 255.0
            tex = tex_cache[tex_ref]
            th, tw = tex.shape[:2]

            pts = _corners(el, direction)
            pts = [np.array(p) for p in pts]
            if el.get("rotation"):
                pts = [((erot @ (p - eorg)) * erescale) + eorg for p in pts]
            pts = [(p - np.array([8.0, 8.0, 8.0])) / 16.0 for p in pts]
            vpts = [V @ p for p in pts]

            n = np.array(NORMALS[direction], dtype=float)
            if el.get("rotation"):
                n = erot @ n
            n_view = V @ n
            if n_view[2] <= 0.02:            # 背面剔除（正交相机朝 -z 看）
                continue
            bright = shade_for(direction, n_view / (np.linalg.norm(n_view) or 1.0))

            # 纹理坐标（uv 恒为 0..16 铺满整张贴图）
            uvs = np.array([
                [u1 / 16 * tw, v1 / 16 * th],
                [u2 / 16 * tw, v1 / 16 * th],
                [u2 / 16 * tw, v2 / 16 * th],
                [u1 / 16 * tw, v2 / 16 * th],
            ], dtype=np.float32)
            for a, b, c in ((0, 1, 2), (0, 2, 3)):
                tris.append((vpts[a], vpts[b], vpts[c],
                             uvs[a], uvs[b], uvs[c], tex, bright))

    # 2) 视图空间 -> 屏幕像素（留 8% 边距）
    xs = np.array([p[0] for t in tris for p in t[:3]])
    ys = np.array([p[1] for t in tris for p in t[:3]])
    span = max(xs.max() - xs.min(), ys.max() - ys.min())
    scale = (size * ss) * 0.96 / span
    cx = (xs.max() + xs.min()) / 2
    cy = (ys.max() + ys.min()) / 2

    def project(p):
        # y 轴翻转：模型 +y 向上，屏幕像素向下
        return np.array([(p[0] - cx) * scale + size * ss / 2,
                         -(p[1] - cy) * scale + size * ss / 2])

    W = H = size * ss
    color = np.zeros((H, W, 3), dtype=np.float32)
    alpha = np.zeros((H, W), dtype=np.float32)
    depth = np.full((H, W), -1e9, dtype=np.float32)

    for pa, pb, pc, ua, ub, uc, tex, bright in tris:
        za, zb, zc = pa[2], pb[2], pc[2]
        A, B, C = project(pa), project(pb), project(pc)
        minx = max(0, int(math.floor(min(A[0], B[0], C[0]))))
        maxx = min(W - 1, int(math.ceil(max(A[0], B[0], C[0]))))
        miny = max(0, int(math.floor(min(A[1], B[1], C[1]))))
        maxy = min(H - 1, int(math.ceil(max(A[1], B[1], C[1]))))
        if minx > maxx or miny > maxy:
            continue
        xs_pix, ys_pix = np.meshgrid(
            np.arange(minx, maxx + 1, dtype=np.float32) + 0.5,
            np.arange(miny, maxy + 1, dtype=np.float32) + 0.5)
        # 重心坐标
        d = (B[1] - C[1]) * (A[0] - C[0]) + (C[0] - B[0]) * (A[1] - C[1])
        if abs(d) < 1e-9:
            continue
        w0 = ((B[1] - C[1]) * (xs_pix - C[0]) + (C[0] - B[0]) * (ys_pix - C[1])) / d
        w1 = ((C[1] - A[1]) * (xs_pix - C[0]) + (A[0] - C[0]) * (ys_pix - C[1])) / d
        w2 = 1.0 - w0 - w1
        inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
        if not inside.any():
            continue
        z = w0 * za + w1 * zb + w2 * zc
        tu = w0 * ua[0] + w1 * ub[0] + w2 * uc[0]
        tv = w0 * ua[1] + w1 * ub[1] + w2 * uc[1]
        ti = np.clip(tu.astype(np.int32), 0, tex.shape[1] - 1)
        tj = np.clip(tv.astype(np.int32), 0, tex.shape[0] - 1)
        texel = tex[tj, ti]
        sub_y = slice(miny, maxy + 1)
        sub_x = slice(minx, maxx + 1)
        dsub = depth[sub_y, sub_x]
        mask = inside & (z > dsub)
        if not mask.any():
            continue
        rgb = texel[..., :3] * bright
        a = texel[..., 3]
        dst_rgb = color[sub_y, sub_x]
        dst_a = alpha[sub_y, sub_x]
        m = mask
        # 预乘 alpha 合成
        src_a = np.where(m, a, 0.0)
        out_a = src_a + dst_a * (1 - src_a)
        safe = np.maximum(out_a, 1e-6)
        out_rgb = np.where(m[..., None],
                           (rgb * src_a[..., None] + dst_rgb * dst_a[..., None] * (1 - src_a[..., None])) / safe[..., None],
                           dst_rgb)
        color[sub_y, sub_x] = out_rgb
        alpha[sub_y, sub_x] = out_a
        dsub[m] = z[m]

    rgba = np.concatenate([np.clip(color, 0, 1), alpha[..., None]], axis=2)
    img = Image.fromarray((rgba * 255).astype(np.uint8), "RGBA")
    return img.resize((size, size), Image.LANCZOS)


def main(argv: list[str]) -> None:
    args = [a for a in argv[1:] if not a.startswith("--")]
    size = 128
    view = "gui"
    for a in argv[1:]:
        if a.startswith("--size="):
            size = int(a.split("=", 1)[1])
        if a.startswith("--view="):
            view = a.split("=", 1)[1]
    if not args:
        raise SystemExit("用法：python render_item3d.py <模型名> [--size=128] [--view=gui]")
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for name in args:
        img = render(name, size=size, view=view)
        out = OUT_DIR / (name.split(":")[-1].split("/")[-1] + ".png")
        img.save(out)
        print("[3d] %s -> %s (%dx%d)" % (name, out.relative_to(ROOT).as_posix(), size, size))


if __name__ == "__main__":
    main(sys.argv)
