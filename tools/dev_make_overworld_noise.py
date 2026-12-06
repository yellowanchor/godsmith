"""DEV ONLY：把测试存档的主世界生成器从 superflat 改成 noise。

为什么需要：`run/saves/New World` 当初是当测试场地建的，主世界是 `minecraft:flat`
（bedrock×1 + dirt×2 + grass×1，且 `features: false`）——这种世界里连石头都几乎没有，
**任何矿石世界生成都不可能验证**。nether / end 是正常 noise，所以之前只有下界钴矿扫到了。

做法：直接在 level.dat 的 NBT 字节里替换主世界 dimension 的 `generator` 复合标签。
NBT 的复合标签没有长度前缀（只有 list 有），所以字节级替换不会破坏上层结构。
备份文件：level.dat.bak-superflat（已存在就不覆盖）。

跑法：python tools/dev_make_overworld_noise.py "run/saves/New World/level.dat"
"""
import gzip
import pathlib
import sys


def s(text: str) -> bytes:
    """NBT 的 TAG_String 负载：2 字节长度 + UTF-8。"""
    data = text.encode("utf-8")
    return len(data).to_bytes(2, "big") + data


def main() -> int:
    path = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "run/saves/New World/level.dat")
    raw = gzip.decompress(path.read_bytes())

    marker = b"\n\x00\x09generator"
    start = raw.find(marker)
    if start < 0:
        print("找不到 generator 标签")
        return 1

    # generator 复合体的结束位置 = 后面紧跟的 dimension type 字符串标签
    tail = b"\x08\x00\x04type" + s("minecraft:overworld")
    end = raw.find(tail, start)
    if end < 0:
        print("找不到 dimension type（minecraft:overworld）")
        return 1

    old = raw[start:end]
    if b"minecraft:flat" not in old:
        print("主世界已经不是 flat 了，什么都没做")
        return 0

    new = (
        marker
        + b"\x08\x00\x04type" + s("minecraft:noise")
        + b"\x08\x00\x08settings" + s("minecraft:overworld")
        + b"\n\x00\x0cbiome_source"
        + b"\x08\x00\x04type" + s("minecraft:multi_noise")
        + b"\x08\x00\x06preset" + s("minecraft:overworld")
        + b"\x00"   # end biome_source
        + b"\x00"   # end generator
    )

    backup = path.with_name(path.name + ".bak-superflat")
    if not backup.exists():
        backup.write_bytes(path.read_bytes())

    patched = raw[:start] + new + raw[end:]
    path.write_bytes(gzip.compress(patched))

    text = gzip.decompress(path.read_bytes())
    ok = b"minecraft:noise" in text and b"minecraft:flat" not in text
    print(f"主世界生成器 -> noise：{'成功' if ok else '失败'}；备份 {backup.name}")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
