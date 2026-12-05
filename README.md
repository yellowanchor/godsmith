# 神匠 · Godsmith

Minecraft 1.21.1 / NeoForge 的装备养成模组：强化、随机词条、套装共鸣，以及从矿石开始的材料炼制链。

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62B47A)
![NeoForge](https://img.shields.io/badge/NeoForge-21.1.209-D7742F)
![License](https://img.shields.io/badge/License-MIT-blue)
![Version](https://img.shields.io/badge/version-0.1.0-yellow)

装备的成长分三条互相独立的线：强化等级给稳定的基础属性，随机词条决定这件装备适合什么打法，套装共鸣在凑齐整套时给一次质变。材料不靠掉落表，而是采矿、熔炼、制坯、回炉一路炼出来的，所以一件传说装备的价值主要来自之前的积累。

目前装备线和材料线都能正常游玩，方块体系、矿石生成与 Boss 只有设计稿。

## 特性

- **强化**：交互式强化台，无 GUI，放装备 + 强化石后锤打 5 下结算，每级提升装备自身基础属性的 8%；强化石五档，影响成功率与损坏率。
- **词条**：6 档共 32 条，25 条属性型 + 7 条行为型（吸血、暴击、破甲、连锁闪电、霜噬、引燃、斩杀）。装备品质决定词条条数，提示框里每条词条带一行实际数值说明。
- **锻造锤**：自定义 3D 模型（不是 2D 图标），7 个档位 × 8 套装扮主题，用 `custom_model_data` 切换；无限耐久、不可附魔，死亡或丢弃会自动回到背包。
- **书灵**：32 个对应词条的书灵，主手持书灵、副手放装备右键，可以直接打上指定词条。
- **词条强化**：特殊档词条可强化到 3 级（倍率 1.0 / 1.5 / 2.0），消耗言灵，失败不掉级。
- **匠心套装**：5 件专属装备。穿齐四件护甲触发第一档共鸣（生命恢复、抗性、生命上限、免疫摔落），再手持匠心武器触发第二档（创造飞行等）。
- **材料熔炉**：四级多方块，手持外壳方块连点核心可自动搭建，燃料为岩浆（四级为自研的真火熔岩）。同一台炉子兼熔炼与回炉两种模式，一次处理一组，烧炼经验按原版结算并随炉级翻倍。
- **回炉与炉渣**：坯 + 催化剂 → 精料，8% 概率失败只留炉渣。炉渣可食用（附带负面效果），也可当骨粉直接催熟作物。
- **装备锻造台**：四槽（主料 / 催化剂 ×2 / 模具），锤打 5 下按保底 + 随机上浮结算品质，并当场写定词条。

## 环境要求

- Minecraft 1.21.1
- NeoForge 21.1.209 或更高的 21.1.x
- Java 21
- 无前置模组（Boss 阶段计划引入 GeckoLib 做生物骨骼动画，届时会标注为前置）

属性计算与随机判定都在服务端完成，所以客户端和服务端都要装。

## 安装

1. 安装 Minecraft 1.21.1 与对应版本的 NeoForge。
2. 将 `godsmith-0.1.0.jar` 放入 `mods/`。
3. 客户端与服务端都放同一份 jar。

## 从源码构建

```bash
./gradlew build      # 产物：build/libs/godsmith-0.1.0.jar
./gradlew runClient  # 开发环境客户端
./gradlew runServer  # 开发环境服务端
```

需要 JDK 21。依赖托管在 `maven.neoforged.net`，国内直连通常拉不动，建议先挂代理；Windows 下仓库带 `build.cmd`，会探测本机 `7897` / `7890` 端口后调用 gradlew。

## 开发

贴图、模型、配方、标签和语言文件都由脚本生成，不要手改 `src/main/resources` 下的产物，否则下次生成会被覆盖。

```bash
python tools/gen_textures.py   # 贴图：16×16 物品/方块，GUI 为 256×256 画布
python tools/gen_data.py       # 模型、配方、标签、语言
python tools/gen_hammer_model.py  # 锻造锤 3D 模型：7 档图集 + 8 套主题 + custom_model_data
python tools/check_assets.py   # 资源自检：JSON 解析、贴图与模型引用、翻译键
```

改资源后游戏内按 `F3+T` 或执行 `/gs reload` 即可重载，改 Java 必须重启客户端。

调试自检默认关闭，需要看验证输出时用环境变量启动：

```powershell
$env:GODSMITH_SELFTEST='true'
powershell -NoProfile -ExecutionPolicy Bypass -File tools\start-client-hidden.ps1
# 日志：C:\tmp\mcclient.log
```

日常起客户端用 `启动测试游戏(无窗口).vbs`，会直接进入测试存档，且不弹控制台窗口。

调试命令仅在测试模式注册：

| 命令 | 说明 |
| --- | --- |
| `/gs reload` | 重载数据包与客户端资源 |
| `/gs selftest on` / `off` | 运行时开关自检 |
| `/godsmith test` | 生成带词条与强化的装备并打印属性 |
| `/godsmith masterwork` | 穿上五件匠心装备并打印共鸣状态 |

## 数据包

词条、材料档案与配方都是数据驱动的，扩展内容不必改代码。

```jsonc
// data/godsmith/godsmith/affix/sharp.json   属性型
{
  "name": "sharp",
  "rarity": "common",
  "target": "weapon",
  "modifiers": [{ "attribute": "minecraft:generic.attack_damage", "amount": 2.0 }]
}

// data/godsmith/godsmith/affix/lifesteal.json   行为型
{
  "name": "lifesteal",
  "rarity": "special",
  "target": "weapon",
  "modifiers": [],
  "effects": [{ "type": "lifesteal", "params": { "ratio": 0.05 } }]
}
```

熔炉配方在 `data/godsmith/recipe/material_furnace/`：

```json
{
  "type": "godsmith:material_furnace",
  "input": { "item": "minecraft:raw_iron" },
  "catalyst": { "item": "minecraft:coal" },
  "result": { "id": "godsmith:steel_ingot", "count": 1 },
  "ticks": 200,
  "tier": 1,
  "mode": "melt",
  "experience": 0.7
}
```

路径是双层命名空间 `data/godsmith/godsmith/`，少一层不会报错，只会静默不加载。

## 进度

已完成：强化台与五档强化石、词条系统（32 条、书灵、词条强化）、匠心套装与两档共鸣、锻造锤 3D 模型与 8 套外观主题、锻造师面板、装备锻造台、材料物品与炼制链、材料熔炉一至四级（含界面、回炉、真火熔岩）。

设计完成、未实现：134 个方块体系、矿石与世界生成、七个 Boss 与竞技场。人物与 Boss 的骨骼动画还没有开始，计划以 GeckoLib 作为前置实现。

## 文档

- [交接文档](docs/交接文档.md) — 环境、命令、模块状态、当前待办
- [内容清单](docs/内容清单.md) — 材料、装备、词条、方块、Boss 的完整设计
- [设计文档](docs/设计文档.md) — 各系统的实现决定与取舍
- [多方块结构](docs/多方块结构.md) — 材料熔炉的结构与交互规则
- [贴图规范](docs/贴图规范.md) — 贴图与生成脚本的约定
- [踩坑记录](docs/踩坑记录.md) — 按报错关键词整理的问题与解法
- [自定义结构教程](docs/自定义结构教程.md) — 如何设计竞技场等多方块结构

## 许可

MIT
