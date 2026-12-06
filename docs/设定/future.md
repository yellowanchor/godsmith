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

> 上面三件「通用部位」**已改为挂 Curios 槽**（护腕 → `hands`、腰带 → `belt`、披风 → `back`），不再扩原版护甲槽；详见 §八 表 F-13 / F-15。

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

## 六、装备形制（武器与防具不再只有原版那几种）

形制就是**一句问法**：同一块铁，被问成剑就答「快」，被问成锤就答「重」。所以形制决定三件事——基础手感、能长哪些词条、有没有专属动作。品质（七档）叠在形制之上，材料决定保底，三者不互替代。

<p align="center"><strong>表 F-9 · 形制总表</strong></p>

| 形制 | 问什么 | 基础手感 | 词条 target（现有 / 新增） | 专属动作 |
|---|---|---|---|---|
| 剑 sword | 快 | 伤害中、攻速中 | WEAPON | 无（基准） |
| 斧 axe | 劈 | 伤害高、攻速慢 | WEAPON | 破甲：命中护甲目标时削减 1 点护甲值 5 秒 |
| 锤 mace | 重 | 伤害最高、攻速最慢 | WEAPON | 蓄力重击：满蓄力击退 3 格 |
| 匕首 dagger | 近 | 伤害低、攻速最高 | **DAGGER**（新） | 背刺 ×2、连击第三下必暴 |
| 长枪 spear | 远 | 伤害中、够得远 | **SPEAR**（新） | 攻击距离 +2（靠 `ENTITY_INTERACTION_RANGE`）、突刺前冲 1 格 |
| 战镰 scythe | 收 | 伤害中、横扫 | **SCYTHE**（新） | 一次扫 3 个目标；对植物类方块一击清一片 |
| 铁鞭 whip | 够 | 伤害低、距离 4 格 | **WHIP**（新） | 拉拽：把目标拉近 1 格；对掉落物可「捡回」 |
| 护手 gauntlet | 贴 | 空手伤害、攻速高 | **GAUNTLET**（新） | 空手连击；格挡 0.5 秒减伤 50% |
| 盾 shield | 挡 | 无伤害 | SHIELD | 挡下的伤害记一笔（呼应匠心·锈守） |
| 弓 bow | 蓄 | 拉满才准 | BOW | 见 §七 |
| 弩 crossbow | 等 | 蓄满必发、穿透 | **CROSSBOW**（新） | 见 §七 |
| 投掷 thrown | 脱手 | 一次一把、可回收 | **THROWN**（新） | 见 §七 |

<p align="center"><strong>表 F-10 · 新形制的通用装备（材料 × 品质，不消耗天地造物）</strong></p>

| id | 名称 | 类型 | 来源 / 材料 | 一句话 | English |
|---|---|---|---|---|---|
| `smith_spear` | 匠造·长枪 | 长枪 | 铁坯 → 精铁锭 → 山铜锭 | 它记得自己被举直的那一次，所以够得着更远的地方 | It remembers being held straight, so it reaches further than your arm. |
| `smith_scythe` | 匠造·战镰 | 战镰 | 铁坯 → 钢锭 | 镰不问敌人的名字，只问这一片是不是都该收 | A scythe never asks names, only whether this whole patch is ready to be cut. |
| `smith_dagger` | 匠造·短匕 | 匕首 | 铜坯 → 精铁锭 | 它太短了，所以只记得一件事：贴上去 | Too short to remember more than one thing: get close. |
| `smith_greathammer` | 匠造·重锤 | 锤 | 铁坯 → 玄石锭 | 一次只答一句，但那一句很重 | It answers once, but the answer is heavy. |
| `smith_whip` | 匠造·铁鞭 | 铁鞭 | 皮革 + 精铁锭 | 它不打算杀你，它打算把你叫回来 | It is not trying to kill you. It is trying to call you back. |
| `smith_gauntlet` | 匠造·护手 | 护手 | 皮革 + 钢锭 | 空手也是一种问法：直接问 | A bare hand is also a question, just a blunter one. |
| `smith_plate_heavy` | 匠造·重甲（胸） | 重甲 | 铁块 ×5 + 皮革 | 穿上它，你会慢下来——它把你的反应也一起记住了 | Wear it and you slow down: it remembers your reflexes too. |
| `smith_plate_light` | 匠造·轻甲（胸） | 轻甲 | 皮革 ×4 + 精铁锭 | 它只管一件事：让你比对方的锤子先到 | It only cares about one thing: arriving before the other hammer. |
| `smith_greaves` | 匠造·胫甲（腿） | 腿甲 | 铁块 ×3 + 皮革 | 走远路的人，腿先学会记住地形 | Long roads teach the legs the terrain first. |
| `smith_treads` | 匠造·钉靴（脚） | 靴子 | 皮革 + 铁锭 | 踩下去要留痕，不然回来找不到路 | Leave a mark, or you will not find the way back. |

## 七、远程（弓、弩、投掷与弹药）

<p align="center"><strong>表 F-11 · 远程形制（五件，通用装备）</strong></p>

| id | 名称 | 类型 | 来源 / 材料 | 一句话 | English |
|---|---|---|---|---|---|
| `smith_longbow` | 匠造·长弓 | 弓 | 木 + 精铁锭 | 拉得越久它想得越清楚，所以慢就是准 | The longer you draw, the clearer it thinks: slow is accurate. |
| `smith_crossbow` | 匠造·弩 | 弩 | 木 + 钢锭 + 铁锭 | 它替你等，所以你得先装好 | It does the waiting for you, so you must load it first. |
| `smith_repeater` | 匠造·连弩 | 弩 | 钢锭 + 铁锭 + 红石 | 三发连着问同一个问题，直到对面回答 | Three questions in a row until the other side answers. |
| `smith_javelin` | 匠造·标枪 | 投掷 | 精铁锭 + 木 | 扔出去的那一下，是它唯一记得的姿势 | The throw is the only posture it remembers. |
| `smith_sling` | 匠造·投石索 | 投掷 | 皮革 + 圆石 | 穷人的炮：它只记得石头有多沉 | The poor man's artillery: it only remembers how heavy the stone was. |

<p align="center"><strong>表 F-12 · 弹药（四种，消耗品，不吃品质）</strong></p>

| id | 名称 | 类型 | 配方 | 一句话 | English |
|---|---|---|---|---|---|
| `bolt_memory` | 记忆箭 | 弹药 | 箭 + 掌中星辰粉（少量） | 钉住的地方会被记住：之后打那里更疼 | What it pins stays remembered: hits there hurt more afterwards. |
| `bolt_rime` | 霜箭 | 弹药 | 箭 + 霜核粉 | 它不降温，它让对面忘记怎么跑 | It does not cool them; it makes them forget how to run. |
| `bolt_thunder` | 雷箭 | 弹药 | 箭 + 雷殛玻璃碎 | 雨天射出去，天上会替你补一记 | Loose it in rain and the sky finishes the sentence. |
| `bolt_hollow` | 空箭 | 弹药 | 箭 + 炉渣玻璃屑 | 它什么都不带，所以什么都挡不住它 | It carries nothing, so nothing stops it. |

## 八、饰品（Curios 前置）

饰品不走「装备 × 品质」那套：它们**不值钱、不能强化、不掷词条**，每件只改一条规则或给一个小能力。理由很实在——护甲值有原版上限 30，靠堆数值的饰品迟早撞墙；而「规则」不会撞墙。

<p align="center"><strong>表 F-13 · 槽位（由数据包定义，具体槽名以接入的 Curios 版本为准）</strong></p>

| 槽位 | 数量 | 放在哪 | 主题 |
|---|---|---|---|
| necklace · 项链 | 1 | 脖子上 | 信息与感知：指路、看得见概率 |
| ring · 戒指 | 2 | 左右手各一 | 成对才有意义：元素、共鸣 |
| belt · 腰带 | 1 | 腰上 | 资源与消耗：炉渣、言灵、堆叠 |
| hands · 手 | 1 | 手上 | 做工：锻造与强化的手感 |
| back · 背 | 1 | 背上 | 保命：摔落、虚空、工地 |
| charm · 徽记 | 1 | 挂饰位 | 立场：竞技场、编号、账簿 |

<p align="center"><strong>表 F-14 · 饰品（十九件）</strong></p>

| id | 名称 | 类型 | 来源 / 材料 | 一句话 | English |
|---|---|---|---|---|---|
| `charm_forge_ledger` | 工坊账簿 | 饰品·徽记 | 纸 + 皮革 + 铁粒 | 把「这次会不会失败」写在你眼前：概率第一次变成看得见的东西 | Writes the odds where you can see them: probability becomes visible for the first time. |
| `charm_banner_shard` | 战旗碎片 | 饰品·徽记 | 竞技场战旗柱 + 铁锭 | 半截旗子也算编号：在自己那块台面上，你少挨一下 | Half a banner is still a number: on your own ground, one blow lands softer. |
| `charm_draft_zero` | 第零块 | 饰品·徽记 | 第零稿残片（极少） | 它让你多长一条习性，但那条永远长不完 | It grants one extra habit, and that habit is never finished. |
| `neck_star_compass` | 星指 | 饰品·项链 | 星砂 + 铁锭 | 它不指北，只指最近的初忆——冷却一分钟，指一次 | It points at no north, only the nearest first-memory: once a minute. |
| `neck_word_locket` | 言灵匣 | 饰品·项链 | 铁锭 + 言灵 | 把听来的那句话收在匣子里，用的时候再放出来 | Keeps the word you overheard in a box, and lets it out when needed. |
| `neck_quench_charm` | 淬心坠 | 饰品·项链 | 蓝冰 + 铁链 | 炉边站久了会热，它替你记着凉 | Standing by the forge is hot; it remembers the cold for you. |
| `ring_ember` | 熔心戒 | 饰品·戒指 | 熔心赤核碎 + 金锭 | 火在你手上先熄一次，再点着对面 | Fire goes out on you first, then lights on them. |
| `ring_rime` | 霜痕戒 | 饰品·戒指 | 永冻晶核碎 + 银锭 | 一碰就留一道凉印子，走两步才想起来 | One touch leaves a cold mark; they remember it two steps later. |
| `ring_twin_a` | 双生戒·左 | 饰品·戒指 | 一对铸出来的银戒 | 单独戴只是枚戒指；和另一只戴上，习性会互相认得 | Alone it is a ring. With its twin, habits recognise each other. |
| `ring_twin_b` | 双生戒·右 | 饰品·戒指 | 同上（同一炉出） | 它们是同一句话的两种写法 | Two spellings of one sentence. |
| `ring_echo` | 回声戒 | 饰品·戒指 | 回声锭 + 铁锭 | 你做过的事会轻轻重复一遍，只有一遍 | What you did repeats once, softly. |
| `belt_slag_buckle` | 忘铁扣 | 饰品·腰带 | 炉渣 + 铁锭 | 忘铁咬人，扣子替你咬住它 | Forget-iron bites; the buckle bites it back for you. |
| `belt_essence_loop` | 言灵扣 | 饰品·腰带 | 皮革 + 金锭 | 言灵不再散在炉前，它会自己滚进你腰上 | Word-spirits no longer scatter by the forge; they roll to your belt. |
| `belt_deep_pouch` | 深袋 | 饰品·腰带 | 皮革 ×3 + 线 | 它不装更多，只让东西更快堆到一起去 | It does not hold more, only lets things stack sooner. |
| `hands_quench_gloves` | 淬火手套 | 饰品·手 | 皮革 + 水桶（淬火用） | 手感是练出来的，它只是替你把水端稳 | Touch is trained; it only holds the water steady. |
| `hands_ash_grip` | 灰手 | 饰品·手 | 炉渣 + 皮革 | 空手也能当铁器使：你握住的东西都算有柄 | Bare hands count as iron: whatever you grip has a handle. |
| `back_forge_apron` | 工坊围裙 | 饰品·背 | 皮革 ×2 + 铁链 | 站在炉边八格内，它替你挡一点失手 | Within eight blocks of the forge, it takes a little of the mis-hit. |
| `back_void_cloak` | 断口披风 | 饰品·背 | 末地石 + 皮革 | 掉下去的时候，它只做一件事：把你放回岸上，一次 | When you fall, it does one thing: sets you back on the edge. Once. |
| `feet_anchor` | 沉锚 | 饰品·脚 | 铅锭 + 皮革 | 站住了就别被推走，跳起来也别摔死 | Stand still and stop being shoved; jump and stop dying of it. |

<p align="center"><strong>表 F-15 · 饰品和现有四套系统的关系</strong></p>

| 现有系统 | 饰品怎么接 | 为什么这么定 |
|---|---|---|
| 词条（32 条 / 六档） | **不掷词条**，只带固定效果；只有「双生戒」能改写一条已有词条的等级 | 饰品若也掷词条，词条池会被稀释，且「只有 special 能强化」的规则会被绕过 |
| 品质七档 | 不吃品质，一律「普通档外观 + 固定效果」 | 品质是「这块铁被问到多深」，饰品不是被问出来的东西，是捡来/做来的小物件 |
| 重塑台 | 饰品放进重塑台只显示「没有可刷新的习性」 | 保持「重塑 = 重新问一遍」的语义不被滥用 |
| 三件通用部位（表 F-3 后三行） | **改由 Curios 承载**：护腕 → `hands`、腰带 → `belt`、披风 → `back` | 不再动原版护甲四件套，省掉一次护甲槽位改造 |

## 九、这些要落地，得先答应三件事

<p align="center"><strong>表 F-16 · 落地条件（给代码会话看的提案，不是排期）</strong></p>

| # | 提案 | 成本 | 备注 |
|---|---|---|---|
| 1 | `Affix.target` 由单值扩成**列表**（保留单值兼容），新增 `DAGGER / SPEAR / SCYTHE / WHIP / GAUNTLET / CROSSBOW / THROWN` | 枚举 + 数据包 `optionalFieldOf("targets", List.of())` | 老词条 JSON 不改也能加载；先加枚举再加数据 |
| 2 | 新形制用**一张表**驱动（伤害/攻速/耐久/攻击距离/动作 id），不写死十二个 Item 类 | 中等：一个 `SmithForm` 表 + 一个通用 `FormedItem` | 参照 `ModBlocks.FAMILIES` 的做法，加形制就是加一行 |
| 3 | 长枪的「够得远」走原版属性 `minecraft:entity_interaction_range` | 低 | 不要自建命中检测，原版已经有这个属性 |
| 4 | 饰品先接 **Curios 9.5.1+1.21.1**（无 NeoForge 版本要求） | 低-中：软依赖 + 数据包槽位 | 9.6.x 要求 NeoForge ≥21.1.265，本工程是 21.1.209，升工具链另立项 |
| 5 | 弹药走原版合成（一次出 4），不做新配方类型 | 低 | 与「粗矿→锭走原版 smelting」同一个思路 |

## 十、怎么从这张表变成实装

<p align="center"><strong>表 F-8 · 落地顺序建议</strong></p>

| 顺序 | 做什么 | 依赖 | 说明 |
|---|---|---|---|
| 1 | 四条设定（表 F-1） | 无 | 纯文案，进 wiki 与《天工录》书页即可 |
| 2 | 词条共鸣（表 F-5） | `Affix.traits` 已存在 | 成本最低、玩法影响最大，建议第一个做 |
| 3 | 三个新通用部位（表 F-3 后三行） | 需新模具 + 护甲槽位扩展 | 会动装备体系，等 M2-C 之后 |
| 4 | 八种新材料（表 F-2） | 熔炉配方（一输入一催化） | 每种一条 `material_furnace` 配方即可，不用新机器 |
| 5 | 八条新词条（表 F-4） | 数据包 affix JSON | 属性型直接可用；行为型要新 effect type（`echo_strike` / `star_step` / `last_word`） |
| 6 | 三位新 Boss（表 F-6） | 复用 M2-C 的 Boss 框架 | 只在竞技场生成一次，工地复用现有结构 |
| 7 | 新形制（表 F-9 / F-10） | 表驱动 `SmithForm` + `Affix.target` 扩成列表 | 先做长枪与战镰两种试手感，其余照表加行 |
| 8 | 远程与弹药（表 F-11 / F-12） | 原版 `BowItem` / `CrossbowItem` 子类 + 原版合成 | 弹药先做霜箭与空箭（不依赖天气与 boss 掉落） |
| 9 | 饰品（表 F-13 / F-14） | **Curios 9.5.1+1.21.1** 软依赖 + 数据包槽位 | 先做 `charm_forge_ledger`（纯信息）与 `back_void_cloak`（纯保命），这两件不碰战斗数值 |
