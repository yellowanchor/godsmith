# 神匠 · Godsmith

Minecraft 1.21.1 / NeoForge 的装备养成模组：装备锻造与强化、随机词条与套装共鸣，以及一条从矿石开始、经过熔炼 / 制坯 / 回炉 / 传说分化的完整材料技艺链。

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62B47A)
![NeoForge](https://img.shields.io/badge/NeoForge-21.1.209-D7742F)
![License](https://img.shields.io/badge/License-MIT-blue)
![Version](https://img.shields.io/badge/version-0.1.0-yellow)
![Blocks](https://img.shields.io/badge/blocks-211-8B7355)
![Affixes](https://img.shields.io/badge/affixes-32-CC66FF)

装备的成长分三条互相独立的线：强化等级给稳定的基础属性，随机词条决定这件装备适合什么打法，套装共鸣在凑齐整套时给一次质变。材料不靠掉落表，而是采矿、熔炼、制坯、回炉一路炼出来的，所以一件传说装备的价值主要来自之前的积累。

材料线现在是完整的七档阶梯：粗矿 → 锭 → 坯 → 精料，再到「山铜锭 + 催化剂」分化出的 12 种传说锭。方块体系、矿石世界生成、物品图鉴与配方清单已经落地；Boss 与竞技场只有设计稿。

## 内容一览

<p align="center"><strong>表 1 · 当前仓库里的实际内容</strong></p>

| 类别 | 数量 | 说明 |
| --- | --- | --- |
| 材料 | 100 份档案 | 主轴材料、扩展金属与粗矿、12 种传说锭、天地造物、原版常用材料 |
| 物品 | 121 个 | 每个都有贴图、用处、获取方式与配方图，全部可在《[物品图鉴](docs/物品图鉴.html)》里查到 |
| 方块 | 211 个（210 个方块物品） | 9 个建筑家族 × 14 形状、自然方块、装饰与功能方块；流体方块没有物品形态 |
| 词条 | 32 条 | 25 条属性型 + 7 条行为型，6 档稀有度 |
| 配方 | 113 条 | 材料熔炉 57 条（熔炼 / 回炉），其余 56 条为原版熔炼 / 高炉与合成 |
| 贴图 | 257 张 | 其中 32 张是动画贴图（16 宽 × 16×N 高的竖条 + `.mcmeta`） |

## 特性

- **装备锻造**：四槽锻造台（主料 / 催化剂 ×2 / 模具），锤打 5 下按「材料保底 + 随机上浮」结算品质，并在成功瞬间写定词条。
- **强化**：交互式强化台，放装备 + 强化石后锤打 5 下结算，每级提升装备自身基础属性的 8%；强化石五档，影响成功率与损坏率。
- **词条**：6 档共 32 条，25 条属性型 + 7 条行为型（吸血、暴击、破甲、连锁闪电、霜噬、引燃、斩杀）。装备品质决定词条条数，提示框里每条词条带一行实际数值说明。
- **词条强化**：特殊档词条可强化到 3 级（倍率 1.0 / 1.5 / 2.0），消耗言灵，失败不掉级。
- **书灵**：对应词条的书灵，主手持书灵、副手放装备右键，可以直接打上指定词条；特殊档书灵只从 Boss 与灵铸产出。
- **匠心套装**：5 件专属装备。穿齐四件护甲触发第一档共鸣（生命恢复、抗性、生命上限、免疫摔落），再手持匠心武器触发第二档（创造飞行等）。
- **锻造锤**：自定义 3D 模型（不是 2D 图标），7 个档位 × 8 套装扮主题，用 `custom_model_data` 切换；无限耐久、不可附魔，死亡或丢弃会自动回到背包。
- **材料熔炉**：四级多方块，手持外壳方块连点核心可自动搭建，成型条件是铁栏杆观察窗 + 岩浆槽；一~三级烧岩浆，四级烧自研的真火熔岩。同一台炉子兼熔炼与回炉两种模式，一次处理一组，烧炼经验按原版数值结算并随炉级翻倍。
- **回炉与炉渣**：坯 + 催化剂 → 精料，基线 8% 概率失败只留炉渣（匹配的添加剂能压低失败率）。炉渣可食用（附带负面效果），也可当骨粉直接催熟作物。
- **传说分化**：山铜锭 + 一种稀有催化剂，在四级炉里分化出 12 种传说锭（星穹、焚天、渊冥、雷殛、刹那、山岳、泰坦钢、不锈、坩埚钢、锇铱、钴铬、铂铱），每种带不同特性组合。
- **材料面板**：任意材料在提示框里显示品级、特性与一句用途说明，数据来自数据包档案而非硬编码。

## 环境要求

- Minecraft 1.21.1
- NeoForge 21.1.209 或更高的 21.1.x
- Java 21
- 无前置模组（Boss 阶段需要骨骼动画，GeckoLib 与 Spark 的对比尚未定论，定下来之前不引入依赖）

属性计算与随机判定都在服务端完成，所以客户端和服务端都要装。

## 安装

1. 安装 Minecraft 1.21.1 与对应版本的 NeoForge。
2. 将 `godsmith-0.1.0.jar` 放入 `mods/`。
3. 客户端与服务端都放同一份 jar。

## 从源码构建

```bash
./gradlew build --offline      # 产物：build/libs/godsmith-0.1.0.jar
./gradlew runClient            # 开发环境客户端
./gradlew runServer            # 开发环境服务端
```

需要 JDK 21（仓库在 `gradle.properties` 里写死了 `org.gradle.java.home`）。依赖托管在 `maven.neoforged.net`，国内直连通常拉不动，建议先挂代理；Windows 下仓库带 `build.cmd`，会探测本机 `7897` / `7890` 端口后调用 gradlew。

改了 `src/main/resources` 下的东西后，开发环境读的是 `build/resources/main`，所以要先跑一次 `./gradlew processResources --offline`（或重启客户端），否则会以为「改了没生效」。

## 开发

贴图、模型、方块、配方、标签和语言文件都由脚本生成，**不要手改 `src/main/resources` 下的产物**，否则下次生成会被覆盖。连跑所有生成器后 `git status` 应当是干净的。

<p align="center"><strong>表 2 · 生成与检查脚本</strong></p>

| 脚本 | 产出 |
| --- | --- |
| `python tools/gen_textures.py` | 物品 / 方块贴图（16×16，含动画竖条）、GUI 底图（256×256 画布） |
| `python tools/gen_block_set.py` | 方块家族与自然 / 装饰 / 功能方块：贴图、blockstate、模型、战利品表、部分标签 |
| `python tools/gen_data.py` | 物品模型、配方、词条与材料档案、世界生成、语言文件 |
| `python tools/gen_legendary_materials.py` | 12 种传说锭的贴图与档位动效 |
| `python tools/gen_hammer_model.py` | 锻造锤 3D 模型（7 档 × 8 主题，调色板 UV 写法） |
| `python tools/gen_item_catalog.py` | 《物品图鉴》HTML + PDF（贴图内联，可离线打开 / 打印） |
| `python tools/recipe_audit.py` | 《合成锻造清单》并校验每个物品都有可达来源（有缺口时退出码 1） |
| `python tools/report_art_assets.py` | 资产体检报告：缺模型 / 缺 lang / 色数不合格 / 动画缺 mcmeta |
| `python tools/check_assets.py` | 资源自检：JSON 解析、贴图与模型引用、翻译键 |

改资源后游戏内按 `F3+T` 或执行 `/gs reload` 即可重载，改 Java 必须重启客户端。

## 调试与自检

自检默认关闭，需要看验证输出时用环境变量启动：

```powershell
$env:GODSMITH_SELFTEST='true'
powershell -NoProfile -ExecutionPolicy Bypass -File tools\start-client-hidden.ps1
# 日志：C:\tmp\mcclient.log
```

日常起客户端用 `启动测试游戏(无窗口).vbs`，会直接进入测试存档且不弹控制台。自检日志全部是 ASCII 锚点（`[M2A]` / `[M2B]` / `[M4]` / `[M5]` / `[M6]` / `[SCAN]` / `[CLEANUP]`），因为中文经控制台编码会变成 U+FFFD。

<p align="center"><strong>表 3 · 调试命令</strong></p>

| 命令 | 说明 |
| --- | --- |
| `/gs reload` | 重载数据包与客户端资源 |
| `/gs selftest on` / `off` | 运行时开关自检 |
| `/gs setup` / `/gs reset` | 发一套带词条与强化的测试装备 / 清掉背包里的本模组物品 |
| `/godsmith test` | 打印一件带词条装备的属性与提示框行 |
| `/godsmith hammer [tier] [shape]` | 发锻造锤（0 初级 … 6 神级；0 方头 / 1 圆头 / 2 巨锤） |
| `/godsmith masterwork` / `setbonus` | 穿齐匠心装备并打印共鸣状态 |
| `/godsmith worldgen [radius]` | 扫描周围区块统计矿物，核对世界生成 |
| `/godsmith cleanup` | 清掉周围残留的测试熔炉 |

## 数据包

词条、材料档案、配方与世界生成都是数据驱动的，扩展内容不必改代码。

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

熔炉配方在 `data/godsmith/recipe/material_furnace/`，`mode` 区分熔炼与回炉：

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

注意两个路径约定：自定义注册表在 `data/godsmith/godsmith/<registry>/`（**双层命名空间**，少一层不报错、只静默不加载）；`minecraft:` 命名空间下的方块标签要**合并写**而不是整文件覆盖，否则会吃掉别的生成器写入的条目。

## 文档

- [开发交接](docs/开发交接.md) — 项目地图、环境、命令、数据驱动规则、当前主线
- [交接文档](docs/交接文档.md) — 主线表、日程、停车场
- [物品图鉴（网页版）](docs/物品图鉴.html) / [物品图鉴（PDF）](docs/物品图鉴.pdf) — 每个物品的贴图、用处、获取方式与配方图
- [合成锻造清单](docs/合成锻造清单.md) — 每个物品的来源（熔炼 / 锻造 / 合成 / 掉落 / 战利品箱）
- [内容清单](docs/内容清单.md) — 材料、装备、词条、方块、Boss 的完整设计
- [设计文档](docs/设计文档.md) — 各系统的实现决定与取舍
- [多方块结构](docs/多方块结构.md) — 材料熔炉的结构与交互规则
- [贴图规范](docs/贴图规范.md) — 贴图与生成脚本的约定（含判定豁免）
- [踩坑记录](docs/踩坑记录.md) — 按现象索引的问题与解法（74 条）
- [自定义结构教程](docs/自定义结构教程.md) — 如何设计竞技场等多方块结构
- [测试环境](docs/测试环境.md) / [版本与兼容](docs/版本与兼容.md) — 开发环境搭建与版本边界
- [协作约定](docs/协作约定.md) — 多会话并行开发时的文件归属与占用登记
- [美术交接](docs/美术交接.md) — 贴图 / 模型的脚本化产出与验收流程

## 路线图

已完成：强化台与五档强化石、词条系统（32 条 + 书灵 + 词条强化）、匠心套装与两档共鸣、锻造锤 3D 模型与 8 套外观主题、锻造师面板、装备锻造台、材料线与七档阶梯、材料熔炉一至四级（含界面、回炉、真火熔岩、12 种传说分化）、矿石与宝箱世界生成、211 个方块、《物品图鉴》与《合成锻造清单》。

待做：M2-C 七个 Boss 与竞技场、装备本体与 3D 建模、UI 重构、四级熔炉核心的专属设计与动画方案选型（GeckoLib vs Spark）、模组内教程书《天工录》。

## 许可

MIT
