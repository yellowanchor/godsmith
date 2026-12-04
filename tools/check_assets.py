"""资源自检：把「贴图/模型/翻译键」这类只在进游戏后才会暴露的问题提前到命令行发现。

用法：
    python tools/check_assets.py

检查 4 件事：
1. src/main/resources 下所有 JSON 是否都能解析；
2. 模型里引用的 godsmith 贴图文件是否真实存在；
3. blockstate 里引用的模型文件是否真实存在；
4. Java 代码里出现的翻译键在 zh_cn / en_us 里是否都有。

有任何问题会打印出来并以退出码 1 结束，方便挂到 CI 上。
"""

import json
import pathlib
import re
import sys

RES = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = RES / "assets/godsmith"


def check_json_parse(problems):
    for path in RES.rglob("*.json"):
        try:
            json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001 - 这里就是要抓任意解析错误
            problems.append(f"JSON 解析失败 {path}: {exc}")


def texture_exists(name):
    namespace, path = name.split(":", 1) if ":" in name else ("minecraft", name)
    return (RES / "assets" / namespace / "textures" / f"{path}.png").exists()


def check_model_textures(problems):
    for path in (ASSETS / "models").rglob("*.json"):
        data = json.loads(path.read_text(encoding="utf-8"))
        for texture in (data.get("textures") or {}).values():
            if not isinstance(texture, str):
                continue
            if texture.startswith("#") or ":" not in texture:
                continue
            if texture.startswith("godsmith:") and not texture_exists(texture):
                problems.append(f"缺贴图 {texture}（来自 {path}）")


def check_blockstates(problems):
    for path in (ASSETS / "blockstates").rglob("*.json"):
        data = json.loads(path.read_text(encoding="utf-8"))

        def walk(node):
            if isinstance(node, dict):
                for key, value in node.items():
                    if key == "model" and isinstance(value, str) and value.startswith("godsmith:"):
                        model_path = ASSETS / "models" / f"{value.split(':', 1)[1]}.json"
                        if not model_path.exists():
                            problems.append(f"缺模型 {value}（来自 {path}）")
                    else:
                        walk(value)
            elif isinstance(node, list):
                for item in node:
                    walk(item)

        walk(data)


def used_translation_keys():
    keys = set()
    for path in pathlib.Path(__file__).resolve().parent.parent.joinpath("src/main/java").rglob("*.java"):
        source = path.read_text(encoding="utf-8")
        keys.update(re.findall(r'translatable\("([a-z0-9_.]+)"', source))
        keys.update(re.findall(r'"(tooltip\.godsmith\.[a-z_]+)"', source))
    return keys


def check_lang(problems):
    keys = used_translation_keys()
    for lang in ("zh_cn", "en_us"):
        table = json.loads((ASSETS / f"lang/{lang}.json").read_text(encoding="utf-8"))
        for key in sorted(keys):
            if key not in table:
                problems.append(f"lang/{lang}.json 缺键 {key}")


def main():
    # MSYS/Git Bash 的控制台按 UTF-8 解码，Windows 默认 cp936 会让中文变乱码
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except AttributeError:
        pass

    problems = []
    check_json_parse(problems)
    check_model_textures(problems)
    check_blockstates(problems)
    check_lang(problems)

    if problems:
        print(f"发现 {len(problems)} 个问题：")
        for problem in problems:
            print(" -", problem)
        return 1
    print("资源自检通过：JSON 可解析、贴图/模型齐全、翻译键完整。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
