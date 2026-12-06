# 未验证 · 后续更新

<p align="center"><strong>表 F-0 · 这份文件是什么</strong></p>

| 项 | 说明 |
|---|---|
| 状态 | **未验证**：还没写进代码、没有配方、没有贴图。写在这里的东西**可以改、可以删**，不进交接清单，代码会话不按它排期 |
| 用途 | 让世界继续往前长：先有名字与一句话，等哪天真要做了，再从这里挑 |
| 规矩 | ①不新增系统，只往现有六个容器里加（材料 / 装备 / 词条 / Boss / 设定 / 场地）；②每条都必须能挂到一个已有机制上，挂不上的不写；③id 先占位，真落地时可以改 |
| wiki 显示 | 统一进「未验证」分区，图标是**黑底黄问号**，卡片带「未验证」角标 |

## 一、设定（新的世界条目）

<p align="center"><strong>表 F-1 · 四条新设定</strong></p>

| id | 名称 | 一句话 | English |
|---|---|---|---|
| `lore.draft_zero` | 第零稿 | 七稿之前还有一次开工，什么也没留下——只有工坊底下那层夯土，比别处硬 | Before the seven drafts there was a first attempt. Nothing of it remains except the packed earth under the workshop, harder than anywhere else. |
| `lore.furnace_voice` | 炉语 | 炉子成型那一刻铁栏杆会响：金属在回答「行」——那是唯一一次它主动说话 | When the furnace forms, the iron bars ring: the metal answering "yes". The only time it speaks first. |
| `lore.cold_shell` | 冷壳纪 | 末地是唯一没被锤过的地方，所以那里的时间不往前推——虚空边缘是它拒绝被问的地方 | The End is the one place never hammered, so time there does not advance. The void edge is where it refused the question. |
| `lore.copyist` | 补录人 | 抄本扉页每代抄本者署自己的名；宋应星是第三稿，你是第五稿 | Every copyist signs the flyleaf. Song Yingxing was the third hand; you are the fifth. |

## 二、材料（八种）

<p align="center"><strong>表 F-2 · 新材料与档位</strong></p>

| id | 名称 | 档位 | 特性 | 一句话 | English |
|---|---|---|---|---|---|
| `rust_essence` | 铁锈精 | 下品 | 抗腐蚀 · 有毒 | 锈记得自己是铁——把锈刮下来，它还认得出原来的形状 | Rust remembers it was iron: scrape it off and it still knows the shape it had. |
| `slag_glass` | 炉渣玻璃 | 中品 | 淬冷 · 轻量 | 忘铁被烧到透明：它什么都不记得了，所以怎么弯都行 | Forget-iron burned clear: it remembers nothing, so it bends any way you like. |
| `star_sand` | 星砂 | 上品 | 导魔 · 轻量 | 冷壳上磨下来的砂，握久了手心发凉 | Sand ground off the cold shell; hold it long enough and your palm goes cold. |
| `abyss_salt` | 深渊盐 | 上品 | 抗腐蚀 · 有毒 | 海底结晶的盐，腌过的东西不会烂，也不会再长 | Salt crystallised on the sea floor: what it cures never rots, and never grows either. |
| `thunder_glass` | 雷殛玻璃 | 极品 | 导电 · 易碎 | 雷落地那一点烧成的玻璃，敲一下会嗡 | Glass fused where lightning landed; tap it and it hums. |
| `frost_dust` | 霜核粉 | 极品 | 淬冷 · 耐热 | 把「冷」磨成粉：它不降温，它只是让东西忘记热 | Cold, ground to powder. It does not cool things; it makes them forget heat. |
| `echo_ingot` | 回声锭 | 传说 | 导魔 · 弹性 | 回声也能铸成锭，所以它便宜——它答得快，但没有一句是新的 | Echo can be cast into ingots too, which is why it is cheap: it answers fast and says nothing new. |
| `proto_shard` | 第零稿残片 | 天地造物 | 致密 · 初忆 | 第零稿唯一留下的东西：一块不该有形状却有了形状的金属 | All that is left of draft zero: metal that should have had no shape, and has one. |

## 三、装备（六个）

<p align="center"><strong>表 F-3 · 新装备与通用部位</strong></p>

| id | 名称 | 类型 | 来源 / 材料 | 一句话 | English |
|---|---|---|---|---|---|
| `masterwork_rustward` | 匠心·锈守 | 盾 | 铁锈精 + 锈蚀守卫模具 | 第一稿守住了门，所以它只能当盾——挡下来的东西都被它记住了 | Draft one held the door, so it can only be a shield: whatever it blocks, it remembers. |
| `masterwork_echo` | 匠心·回声 | 剑 | 回声锭 + 龙蛋模具 | 每一剑都像上一剑的回声：连击第三下比第一下重 | Every strike echoes the last: the third hit lands heavier than the first. |
| `masterwork_starwheel` | 匠心·星轨 | 镐 | 星砂 + 掌中星辰模具 | 挖下去的地方会亮一小会儿，像有人替你举着灯 | What it digs stays lit for a while, as if someone held the lamp for you. |
| `bracer_slot` | 护腕（通用部位） | 护腕 | 任意主料 + 模具 | 新部位：护腕只吃属性型词条，是「稳定」的那一格 | New slot: bracers only take attribute affixes — the steady one. |
| `belt_slot` | 腰带（通用部位） | 腰带 | 任意主料 + 模具 | 腰带只吃行为型词条，是「会做事」的那一格 | New slot: belts only take behaviour affixes — the one that acts. |
| `cloak_slot` | 披风（通用部位） | 披风 | 任意主料 + 模具 | 披风不提供数值，只提供一次「重来」：掉进虚空时回岸 | Cloaks give no numbers, only one "again": fall into the void, come back to the edge. |

## 四、词条（八条）

<p align="center"><strong>表 F-4 · 新词条与一条新机制</strong></p>

| id | 名称 | 档位 | 类型 | 效果 | English |
|---|---|---|---|---|---|
| `swift_dig` | 利凿 | 普通 | 属性型 | 挖掘速度 +8%/级（不可强化） | Mining speed +8% per tier (not upgradable) |
| `keen_eye` | 识材 | 稀有 | 属性型 | 拆解/回炉时多 5% 概率掉言灵 | +5% chance of a word-spirit when salvaging or re-refining |
| `true_shot` | 定弦 | 稀有 | 属性型 | 弓箭伤害 +10% | Bow damage +10% |
| `stout` | 沉肩 | 珍稀 | 属性型 | 击退抗性 +0.1 | +0.1 knockback resistance |
| `echo_strike` | 回响 | 史诗 | 行为型 | 5% 概率把这次伤害再打一次（不触发词条） | 5% chance to repeat the hit (affixes do not re-trigger) |
| `rust_bite` | 蚀骨 | 史诗 | 行为型 | 命中降低目标 10% 护甲，叠 3 层，10 秒 | Hits strip 10% armour, up to 3 stacks, 10s |
| `star_step` | 星移 | 传说 | 行为型 | 受击时 8% 概率后撤 2 格（不掉进虚空） | On being hit, 8% chance to step back 2 blocks (never into the void) |
| `last_word` | 遗言 | 特殊 | 行为型 | 死亡时把身上一条行为型词条刻进掉落物 | On death, carve one behaviour affix into your dropped gear |

<p align="center"><strong>表 F-5 · 新机制：词条共鸣（未验证）</strong></p>

| 项 | 内容 | English |
|---|---|---|
| 规则 | 同一件装备上 3 条词条共享同一个特性家族时，额外触发一次「共鸣」：从该家族的固定小效果里抽一条 | When 3 affixes on one item share a trait family, roll one extra "resonance" effect from that family |
| 家族效果 | 渗碳＝额外耐久；淬冷＝受击短暂无敌帧；增韧＝减伤 5%；导魔＝经验 +10%；耐热＝着火时间减半；导电＝攻速 +5%；致密＝击退抗性；抗腐蚀＝装备不掉耐久 | hardenable: +durability; quenching: brief i-frames; tough: -5% damage; arcane: +10% XP; heatproof: half burn time; conductive: +5% attack speed; dense: knockback resist; corrosion_resistant: no durability loss |
| 为什么它能成立 | 词条本来就是「金属的习性」，同一家族的三条习性叠在一起会互相认出来——这是设定里唯一一次金属主动帮你 | Affixes are habits; three habits from one family recognise each other. The only time the metal helps on its own. |
| 落地成本 | 只需要给 `Affix` 加家族字段（已有 `traits` 字段可复用），不改装备与配方 | Only needs the family on `Affix` (the `traits` field already exists); no new items or recipes |

## 五、Boss（三位，第八 ~ 第十稿）

<p align="center"><strong>表 F-6 · 后三稿</strong></p>

| id | 名称 | 稿次 | 血量 | 工地 | 初忆 | 匠心之作 | 一句话 | English |
|---|---|---|---|---|---|---|---|---|
| `ash_scribe` | 灰烬抄工 | 第八稿 | 2200 | 末地城书库（抄本堆成的塔） | 回声锭 | 匠心·回声 | 它只写不答：把你说过的话抄下来，抄完了你就说不下去了 | It writes but never answers: once it has copied what you say, you cannot say it again. |
| `mirror_warden` | 镜守 | 第九稿 | 2600 | 冰刺之地下的镜厅 | 炉渣玻璃 | 匠心·锈守 | 它把你的动作照下来还给你，包括你打偏的那一下 | It mirrors your moves back at you, including the one you missed. |
| `draft_zero` | 第零稿 | 第十稿（未完成） | 3200 | 废弃工坊最底层（夯土之下） | 第零稿残片 | 匠心·星轨 | 它没有形状，所以打不到它；你能打到的只是它记得自己该是什么样子 | It has no shape, so you cannot hit it — only the shape it remembers it should have. |

<p align="center"><strong>表 F-7 · 三条与现有规则的关系</strong></p>

| 规则 | 怎么套用 | English |
|---|---|---|
| 一稿一初忆一件匠心 | 三位各带一种初忆、一件匠心之作、一个专属模具；第八稿只有「回声锭」（可复制、便宜），对应「抄工只能抄不能造」 | Each draft brings one first-memory, one masterwork, one mould. Draft eight only has echo ingots — a copyist can copy, not create |
| 工地只生成一次且 ≤10000 格 | 末地城书库与镜厅都是「已有结构 + 一处改造」，不新增结构类型；第零稿在废弃工坊原有结构的最底层，等于给老玩家一处回头路 | All three reuse existing structures; draft zero sits under the workshop you already know |
| 越晚越强 | 2200 → 2600 → 3200，接着 2000 往上排；第十稿「未完成」所以它不是最强的敌人，是最难打的 | 2200 → 2600 → 3200; draft ten is unfinished, so it is not the strongest — only the hardest to hit |

## 六、怎么从这张表变成实装

<p align="center"><strong>表 F-8 · 落地顺序建议</strong></p>

| 顺序 | 做什么 | 依赖 | 说明 |
|---|---|---|---|
| 1 | 四条设定（表 F-1） | 无 | 纯文案，进 wiki 与《天工录》书页即可 |
| 2 | 词条共鸣（表 F-5） | `Affix.traits` 已存在 | 成本最低、玩法影响最大，建议第一个做 |
| 3 | 三个新通用部位（表 F-3 后三行） | 需新模具 + 护甲槽位扩展 | 会动装备体系，等 M2-C 之后 |
| 4 | 八种新材料（表 F-2） | 熔炉配方（一输入一催化） | 每种一条 `material_furnace` 配方即可，不用新机器 |
| 5 | 八条新词条（表 F-4） | 数据包 affix JSON | 属性型直接可用；行为型要新 effect type（`echo_strike` / `star_step` / `last_word`） |
| 6 | 三位新 Boss（表 F-6） | 复用 M2-C 的 Boss 框架 | 只在竞技场生成一次，工地复用现有结构 |
