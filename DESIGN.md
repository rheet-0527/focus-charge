# 《焦点冲锋》设计与落地规划 v1.0

> 结论先行：独立工程落在 `C:/Users/t0120/Documents/aigcode/focus-charge/`，采用 **Android 原生 Kotlin + Jetpack Compose**，完整保留原规范的「核心代码不变、内容与素材全部外挂」架构和全部 JSON Schema，把 Cocos/Unity 式目录语义映射为本机已验证的 Gradle 工程。V1.0 做单端 Android 骨架版，9 个阶段一次规划到位，每阶段均以「全部测试 + README + DESIGN 实现补充」收尾。
> 原始规范归档：`docs/焦点冲锋_工程目录与配置表_v1.0.md`（本规划中所有对原表的修订均列在 §2，不改原 Schema 字段名）。

## 1. 范围与决策摘要

| 项 | 决策 |
| --- | --- |
| 工程目录 | `C:/Users/t0120/Documents/aigcode/focus-charge/` |
| App 名称 / 包名 | 焦点冲锋 / `com.myhome.focuscharge` |
| 技术栈 | Kotlin 1.9.22 + Jetpack Compose BOM 2024.02.00 + AGP 8.3.2 + Gradle 8.5 + JDK 17 |
| minSdk / targetSdk / compileSdk | 26 / 34 / 34（复用 `speech-coach` 已缓存依赖，避免联网下新包） |
| 版本唯一来源 | `app/build.gradle.kts` 的 `versionName`；`app_config.json.app_version` 降为只读镜像，由 `tools/sync_version.py` 生成并纳入校验 |
| V1.0 交付形态 | 可安装 debug/release APK + 零依赖配置校验工具 + 自动化端到端脚本 |
| 核心玩法 | 记住目标顺序 → 在打乱的棋盘里按序点击；可叠加烟雾/炮弹/闪光/抖动，计时、失误统计、星级结算 |
| 非目标（V1.0） | iOS、内购、远程按需下载包、云同步、非序列类玩法、用户自编题库 |

## 2. 原规范审查：12 项缺口与修订决策

原文档是合格的「内容外挂 + 冻结 Schema」设计，但直接照搬有 12 处会卡住落地，逐条定死处理方式：

| # | 原规范内容 | 问题（含实测数据） | V1.0 决策 |
| --- | --- | --- | --- |
| 1 | `.prefab` / `.preset` / `scenes/` / `scripts/` / `dp` | 典型的 Cocos Creator / Unity 工程约定；本机无游戏引擎编辑器，agent 无法自动化构建与端到端验证 | 改用 Compose；`.prefab` 用 `assets/particle/*.json` 参数化预设替代，`scenes/` → Composable 页面，`scripts/*` → Kotlin package；目录语义与配置表 1:1 保留 |
| 2 | `max_board_rows/cols=8`、`min_cell_dp=44`、`card_gap_dp=8` | 360dp 宽屏 8×8 每格仅 `(360-32-56)/8=34.0dp`；7×7 为 40.0dp；412dp 屏 8×8 为 40.5dp，全部低于 44dp | 保留阈值，运行时自适应降级：先收 gap 8→4dp，仍不足则棋盘区纵向滚动以保证每格 ≥ 44dp；不静默缩小可点击热区。横屏高度不足同理 |
| 3 | 文字模式 `items` 仅 3～8 条，但棋盘定义在 `difficulty_config` 为 12～64 格 | 未定义「目标之外的格子放什么」，这是核心玩法的空白 | 统一抽象：`targetSequence: List<CardItem>` + `board: shuffle(targetSequence + distractors)`。文字模式干扰卡按优先级取同包其他 sequence 的 items → 同 category 包 → `icon_lib`，校验保证与 target 不重复；干扰卡数 = `rows*cols - items.size` |
| 4 | `preview_sec_default=4` + `preview_sec_reminder=true`（3-2-1 倒数）；`warmup.preview_sec=3` | 3 秒预览叠加 3 秒倒数会把展示时间压成 0 | 倒数叠加在预览最后 3 秒，不额外加时；运行时 `previewTotal = max(configured, 4)`，warmup 自动钳制为 4 秒并记录日志 |
| 5 | `a11y.min_text_contrast=4.5`，但 `card_done_text` 实测不达标 | `default_dark` 3.39:1、`default_light` 1.83:1、`ink` 2.09:1（均对 `card_done` 底） | 4.5 仅约束未点击态；可选扩展 `a11y.done_text_contrast_min: 3.0` 约束完成态。修订 3 个完成态字色：`#9BA8B8`(5.13)、`#63707E`(4.16)、`#6F6658`(3.75) |
| 6 | `records` 里出现 `avg_time_last10`，但存档结构无最近 10 次明细 | 字段无法由现有数据算出，属于假指标 | `profile.json` 增加 `recent_runs`（每 key 最多 10 条 `{time_sec, errors, stars, at}`），`avg_time_last10` 由其派生 |
| 7 | `unlock.type=purchase`、`sku` | V1.0 无商店接入，界面展示会变成假开关（违背 §6.2） | Schema 保留枚举值，V1.0 校验器与 UI 只认 `free / clear_count / stars_total`；出现 `purchase` 时按未解锁处理且不打日志报错 |
| 8 | `content_registry.json` 是唯一入口；SOP 6.1 又说「放目录 + 注册一条」 | 两条入口并存容易导致新增包忘了注册或注册了缺目录 | registry 仍是唯一加载入口，提供 `tools/sync_registry.py` 扫描 `pack_*/manifest.json` 生成 registry；新增包 = 放文件 + 跑一条命令 + 跑校验 |
| 9 | `app_version` 在 `app_config.json`，Android 还会在 Manifest / Gradle 写版本号 | 版本号多处来源，升级必漏改 | 唯一来源 `app/build.gradle.kts.versionName`；`app_config.json.app_version` 由同步脚本生成，单测断言三者一致 |
| 10 | 星级只看 `star_time`，但失误只统计不参与评级 | 失误对结果零影响，与「专注力训练」目标脱节 | `effective_time = elapsed_sec + errors * 2.0` 用于星级判定；结算同时展示原始用时、失误数与有效用时，2 秒惩罚系数进 `difficulty_config.time_penalty_sec`（可选字段，默认 2.0） |
| 11 | 音效要求 `.ogg` 另备 `.caf`/`.wav` 给 iOS | V1.0 单端 Android，`.caf` 用不上 | 只产 `.ogg`；Android `SoundPool` 原生支持，无转码依赖 |
| 12 | `orientation: auto`、干扰层「不得误盖死数字」 | 旋屏会丢对局进度；粒子层可能吃掉点击事件 | Activity 声明 `configChanges` + ViewModel/rememberSaveable 保状态；粒子绘制在独立 `Canvas` 且 `Modifier.pointerEvents(PassThrough)`，命中判定只走核心层；`A11yGuard` 统一强制烟雾并发覆盖 ≤ 2 未点击卡片、透明度 ≤ 0.5、炮弹单发穿过 |

## 3. 技术选型与本机工具链

不选 Cocos/Unity 的理由：本机没有安装编辑器，`.prefab`/`scenes` 资产无法由 agent 生成与验证；Compose 的 `Canvas` + 原生动画足以实现 8×8 网格和烟雾/炮弹/闪光/抖动四类轻量特效，APK 体积更小，且能用 MuMu + adb 做全自动点击与截图验收。

| 组件 | 版本 / 路径 | 来源 |
| --- | --- | --- |
| JDK 17 | `C:\Users\t0120\AppData\Local\Android\jdk-17.0.20.1+1` | `CODING-HABITS.md` §17.2 |
| Android SDK | `C:\Users\t0120\AppData\Local\Android\Sdk` | 同上 |
| Gradle 8.5 | `~/.gradle/wrapper/dists/gradle-8.5-bin/5hry6tgzq0wontdz18qo6fdj9/gradle-8.5/bin/gradle.bat` | 同上；**不要**让 wrapper 下载 8.10.2（Tencent mirror 解压会坏） |
| AGP / Kotlin | 8.3.2 / 1.9.22 | AGP 8.3.2 是 Gradle 8.5 可支持的最高版本 |
| Compose | BOM 2024.02.00、compiler 1.5.8 | 与 `speech-coach` 一致，本机依赖已缓存 |
| 测试依赖 | `junit:junit:4.13.2`（仅 testImplementation） | 核心层纯函数单测；不引 Mockito/Robolectric |
| 校验与 E2E | Python 3.12 标准库 + MuMu `adb.exe` | 零第三方依赖 |

Gradle OOM 预案：先 `Stop-Process MuMuNxDevice`，再设 `JAVA_TOOL_OPTIONS=-Xmx1536m -XX:+UseSerialGC`；打包/编译用 Bash 直调，PowerShell 工具沙箱会拒。

## 4. 目录结构与映射

```
focus-charge/
├─ README.md                      # 使用者：能力、构建、校验、测试、边界
├─ DESIGN.md                      # 本文件：设计、接线、阶段、验收、风险
├─ CHANGELOG.md                   # 版本变更（顶部留 [未发布]）
├─ docs/焦点冲锋_工程目录与配置表_v1.0.md   # 原规范归档
├─ settings.gradle.kts / build.gradle.kts / gradle.properties / local.properties
├─ gradle/wrapper/gradle-wrapper.properties   # 固定 gradle-8.5-bin
├─ app/
│  ├─ build.gradle.kts            # versionName 唯一来源
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml   # portrait 默认，configChanges 保状态
│     │  ├─ assets/               # 只读外挂资源，对应原工程 assets/ + config/
│     │  │  ├─ config/            # app_config / content_registry / difficulty / disturb /
│     │  │  │                     # theme / achievement / ui_config + schema/*.json
│     │  │  ├─ content_packs/     # pack_*/manifest.json + sequences.json
│     │  │  ├─ theme/             # {theme_id}/{preview.json,bg.png,card_*.png,preview_thumb.png}
│     │  │  ├─ particle/          # smoke_puff.json / shell_fly.json / explosion_flash.json
│     │  │  │                     # / spark_drift.json / screen_shake.json
│     │  │  ├─ sound/             # click_ok.ogg 等 8 个音效
│     │  │  ├─ font/              # 思源黑体（免费商用）
│     │  │  ├─ ui/                # common / page(home,game,result) / icon
│     │  │  └─ icon_lib/          # animal / space / lab / life + index.json
│     │  └─ java/com/myhome/focuscharge/
│     │     ├─ utils/             # Timer, Haptics, SoundPlayer, ScreenAdapt, JsonCodec
│     │     ├─ data/              # ProfileStore, Profile, Settings, Records, Checkin
│     │     ├─ content/           # ContentRegistry, PackManifest, SequenceLoader,
│     │     │                     # DistractorPicker, Shuffle, NumberGenerator
│     │     ├─ core/              # CardItem, Board, GameEngine(状态机), ClickValidator,
│     │     │                     # StarRating, DifficultyMapper, UnlockEvaluator, modes/
│     │     ├─ disturb/           # DisturbScheduler, A11yGuard, Smoke/Shell/Flash/Shake
│     │     ├─ theme/             # ThemeLoader, Palette, ColorKeys
│     │     └─ ui/                # MainActivity, HomeScreen, PackSelectScreen, GameScreen,
│     │                           # ResultScreen, RecordScreen, SettingScreen, components/
│     └─ test/java/com/myhome/focuscharge/  # 核心层纯函数单测
└─ tools/
   ├─ validate_content.py         # 零依赖：JSON/字段/Schema/引用/内容硬约束/对比度校验
   ├─ sync_registry.py            # 扫描 content_packs 生成 content_registry.json
   ├─ sync_version.py             # 从 build.gradle.kts 同步 app_config.app_version
   └─ e2e_mumu.py                 # MuMu + adb 自动装包/点击/截图/结果比对
```

`save/` 运行时存档映射为 Android `context.filesDir/save/profile.json`（只写应用私有目录，不进 APK、不进版本管理）；`scenes/` 映射为 `ui/*Screen.kt`；`scripts/` 严格按 7 层单向依赖落到 Kotlin package。

## 5. 核心模型与单向接线

### 5.1 统一数据模型（数字模式与文字模式共用一套引擎）

```
CardItem(id: String, text: String, imagePath: String?, kind: TARGET | DISTRACTOR, orderIndex: Int)
targetSequence: List<CardItem>   // 数字模式为 1..N；文字模式为 sequence.items
board: List<CardItem>            // targetSequence + distractors 的 Fisher-Yates 洗牌
GameSnapshot(phase, targetSequence, board, targetIndex, elapsedSec, errors,
             hintsLeft, occupiedCellIds, levelId, packId, disturbProfile)
```

- 点击校验只做一件事：`clicked.id == targetSequence[targetIndex].id`，命中则 `targetIndex++`，否则 `errors++` 并播 `click_error`；全部命中进入 `RESULT`。
- 文字模式干扰卡按 §2-3 priority 选取，保证 `board` 内 id 唯一且不包含重复文本。
- 星级：`effective_time = elapsed_sec + errors * time_penalty_sec`，与 `star_time[0/1]` 比较得 3/2/1 星；`hint` 使用次数单独统计并写入 `recent_runs`（不额外扣星，避免双惩罚）。

### 5.2 分层与数据流（禁止反向调用）

```
ui/  ──intent──▶  GameViewModel  ──▶  core/GameEngine（纯函数状态机，不碰 Android API）
 ▲                                          │
 ├── StateFlow<GameSnapshot> ◀──────────────┘
 │                                          ▼
 │                                   data/ProfileStore（原子写 profile.json）
 │
 ├── disturb/DisturbScheduler ◀── 只读 GameSnapshot + disturb_config.json
 │        └─ 产出 DisturbFrame（粒子参数列表）→ ui 层 Canvas 绘制，pointerEvents=PassThrough
 └── theme/ThemeLoader ◀── theme_config.json → Palette(ColorKey) → ui 只按 key 取色
```

| 层 | 允许依赖 | 硬约束 |
| --- | --- | --- |
| `utils` | 无 | 只做计时、震动、音效、屏幕适配、JSON 读写 |
| `data` | utils | 唯一碰 `filesDir` 的层；写文件用临时文件 + `renameTo` 原子替换；损坏回退默认并记日志 |
| `content` | utils | 单包加载失败只跳过该包并记日志，不阻塞启动；`min_app_version` 用语义比较 |
| `core` | content, data, utils | **纯 Kotlin 逻辑，不引用 `android.*`**，可在 JVM 上直接单测 |
| `disturb` | utils | 不持有卡片节点引用，不直接改核心状态；所有强度 = `ratio(profile) × quality[档位]` |
| `theme` | utils | UI 只读 `colors` key 白名单，不写死色值 |
| `ui` | core, data, theme, disturb, content | 只订阅 `GameSnapshot` 与存档，禁止直接改核心状态 |

`A11yGuard` 在 `DisturbScheduler` 出口强制三条：`smoke.opacity ≤ a11y.smoke_max_opacity_limit(0.5)`、烟雾同时在 unclicked cells 上的覆盖数 ≤ `avoid_cover_cells(2)`、屏幕上炮弹实例 ≤ 1 且不改变命中判定；设置里关闭干扰 = profile 切 `none`，零粒子零震动。

### 5.3 存档与解锁

`profile.json` 在 §4.8 原结构基础上补 `recent_runs`；记录 key 仍为 `{pack_id}:{level_id | sequence_id}`。`unlock` 由 `UnlockEvaluator` 统一评估 `free / clear_count / stars_total`，与主题、内容包共用同一结构；未解锁项在列表中显示锁定态且不加载题库。打卡 `checkin.days / last_date / streak` 按本地日期推进：同日重复不计、隔日 `streak+1`、断签归 1；`rest_reminder_min=5` 从对局开始计时，退出对局清零。

## 6. 分阶段实施路线

每阶段收尾三件事（硬性）：跑全部测试贴真实数字、更新 README 能力/命令表、在 DESIGN.md 追加「实现补充 + 已知边界」（旧章节不改）。

| 阶段 | 任务 | 产出 | 验收命令 |
| --- | --- | --- | --- |
| P1 | 目录骨架 + 7 张配置表 + 3 份 Schema + 校验脚本 | 可编译空壳、配置校验全绿 | `python tools/validate_content.py` + `gradle assembleDebug` |
| P2 | `utils` + `data`：计时、震动、音效、适配、`ProfileStore` | 能读写存档，损坏回退默认 | JUnit：存档往返/原子写/损坏回退/打卡推进 |
| P3 | `core`：棋盘生成、预览、校验、星级、难度映射 | 数字模式 6 档可玩 | JUnit：棋盘全覆盖无重复、点击序列、星级阈值、失误惩罚、44dp 降级 |
| P4 | `disturb`：烟雾、炮弹、闪光、抖动、档位 + `A11yGuard` | 干扰模式可玩 | JUnit：遮挡 ≤ 2、透明度上限、炮弹单发、关闭干扰零产出 |
| P5 | `content`：registry/manifest/sequences 解析、洗牌、干扰卡、生成器 | 能读第一条文字题 | `tools/sync_registry.py` + JUnit：单包损坏不阻塞、干扰卡无重复 |
| P6 | `ui`：首页/选包/对局/结算/记录/设置 + 旋屏保全 | 完整闭环 | `tools/e2e_mumu.py` 全流程截图断言 |
| P7 | `theme` + 音效 + 成就 + 打卡 + 休息提醒 | 体验完善 | JUnit：成就条件求值；E2E：主题切换生效 |
| P8 | 内容包接入：数字、图标序列、语文、英语 | 验证扩展性 | 新增一包零代码改动，校验 + E2E 列表出现 |
| P9 | 性能优化 + 全量回归 + 发版产物 | 可发版 APK | `dumpsys gfxinfo` 帧率、全测试、版本一致性、release 安装实跑 |

## 7. 自动化验收矩阵

**一条命令跑全测试**：`bash tools/run_all_checks.sh`（依次跑配置校验 → Gradle 单测 → MuMu E2E → 报告汇总）。不依赖手工点击。

| 类别 | 检查项 | 通过标准 |
| --- | --- | --- |
| 配置校验 | 全部 JSON 解析 + 字段类型 | 0 错误；含 `config/schema/*.json` 规则 |
| 配置校验 | `content_registry` 与 `pack_*/manifest.json` 双向一致、`pack_id` 唯一 | 0 孤儿包、0 缺失目录 |
| 配置校验 | `sequences[].id` 包内唯一；`items` 3～8、无重复、单条 ≤ 12 汉字 / 英文 ≤ 30 字符 | 0 违规 |
| 配置校验 | theme 目录、成就图标、unlock 引用的 `pack_id` 存在 | 0 悬空引用 |
| 配置校验 | 对比度：未点击 ≥ 4.5、完成态 ≥ 3.0；`app_version` 与 `versionName` 一致 | 0 违规 |
| 单测 | 核心层纯函数：洗牌、点击校验、星级、预览钳制、解锁、打卡、存档迁移 | 全绿，具体条数在阶段收尾贴出 |
| 单测 | 每个修过的 bug 对应新增一条断言 | 回归用例数只增不减 |
| E2E（MuMu） | 竖屏启动 → 选包 → 预览 → 按序点完 → 结算 → 退出重进记录保留 | debug 入口导出确定性棋盘坐标，`adb shell input tap` 驱动，截图比对 |
| E2E（MuMu） | 切横屏棋盘重排不重叠；关闭干扰后粒子产物为 0 | 截图 + `logcat` 断言 |
| 感知/性能 | 低/中/高特效下帧率 | `adb shell dumpsys gfxinfo com.myhome.focuscharge framestats` ≥ 50 FPS |
| 对应原 7.2 | 7 项功能验收全部覆盖，另加异常包容错、存档兼容、旋转保全 3 项 | 10 项全绿 |

## 8. 风险登记册

| 风险 | 等级 | 影响 | 缓解 |
| --- | --- | --- | --- |
| 8×8 在小屏低于 `min_cell_dp` | 高 | 误触、违反无障碍约束 | §2-2 自适应 gap→滚动降级；在 360dp/412dp 两种分辨率各跑一次 E2E |
| 文字模式干扰卡语义噪声 | 高 | 出题歧义、知识点误导 | 严格按同包→同类目→icon_lib 优先级，校验拒绝与目标文本重复；干扰卡不计入 `hint` |
| 烟雾遮挡目标导致不可读 | 高 | 玩法不公平 | `A11yGuard` 硬限并发 2 格 + 透明度 ≤ 0.5；粒子层 `PassThrough` 不影响命中 |
| 预览与倒数时间冲突 | 中 | warmup 无法看清顺序 | 运行时钳制 `max(configured, 4)` 并打日志；单测覆盖全部 6 档 |
| 配置表热改导致包间不一致 | 中 | 启动崩溃或空白包 | 单包失败隔离 skipping + 启动全量校验；`config_version` 比对，升级走深度合并默认值 |
| 存档结构演进损坏 | 中 | 用户记录丢失 | `schema_version` + 临时文件原子替换 + 解析失败回退默认并保留损坏文件副本 |
| Gradle Windows OOM / 依赖下载卡 | 中 | 构建失败 | 复用 §3 缓存版本；OOM 先停 MuMuNxDevice 再串行 GC；`JAVA_TOOL_OPTIONS` |
| 内容包数量增长 | 低 | 首屏加载慢 | `content_registry.order` 排序 + 非 builtin 包延后解析（按需加载留到 V1.1） |
| 成就/主题解锁数值失衡 | 低 | 早期无目标感 | 阈值全在 `achievement_config.json` / `theme_config.json`，E2E 模拟存档验证边界值 |

## 9. 已知边界（V1.0 明确不做）

1. 仅 Android（minSdk 26）；不产出 iOS 工程与 `.caf` 音效。
2. `unlock.type=purchase` 仅保留 Schema 枚举，无真实支付接入；锁定的付费包在 V1.0 一律不可解锁。
3. `builtin=false` 的扩展包只做本地目录预留，不做远程下载与版本回滚目录切换。
4. 仅实现「序列点击」单一玩法控制器；找茬、限时竞速等需新增 `core/modes/`。
5. 不提供用户自建/编辑题库的界面，题库由内容录入人员按 SOP 改 JSON 后跑校验。
6. 无账号、云同步、排行榜；存档仅本机应用私有目录，卸载即丢。
7. 8×8 地狱档在 360dp 竖屏下需要纵向滚动棋盘，非一屏全展示。

## 10. 下一步执行入口

本轮产物：`focus-charge/` 目录、`DESIGN.md`（本规划）、`README.md`、`CHANGELOG.md`、`docs/焦点冲锋_工程目录与配置表_v1.0.md` 原始规范归档。

说「开始」即从 P1 执行：创建 Gradle 工程骨架与 7 张配置表/3 份 Schema，跑通 `python tools/validate_content.py` 与 `gradle assembleDebug`，产出可编译空壳后再逐阶段推进。

## 11. P1 实现补充（2026-12-30）

### 11.1 与原设计的差异

| 项 | 设计 | 实际 | 原因 |
| --- | --- | --- | --- |
| AGP 版本 | 8.3.2 | **8.2.0** | 与 `speech-coach` 完全同栈，本机插件与依赖已缓存，避免联网下新包；Gradle 8.5 + JDK 17 兼容 |
| `theme_config` 主题数 | 3 个 | **7 个**（补齐 lab/tech/history/forest） | 9 个内容包的 `default_theme` 指向后 4 个主题；不补齐会产生悬空引用 |
| 成就图标 | 未指定产出阶段 | P1 生成 6 个 1×1 透明 PNG 占位 | 让 §7「图标都存在」从 P1 起即真通过，P7 替换正式图标 |
| 示例题库 | P8 接入 | P1 先放原规范 3 条真实示例（语文/七年级/九年级） | 让 Schema 与校验器对真实 sequence 生效；其余 5 个静态包 `sequences: []` |
| 可选扩展字段 | 规划提及 | 已落地 `time_penalty_sec`、`text_mapping`、`done_text_contrast_min` | 均为可选字段，不改变原 Schema 任何已有字段名 |
| 校验器 Schema 实现 | 引用 `config/schema/*.json` | 自研 draft-07 子集校验（`type/required/properties/enum/pattern/min|max*/items/anyOf`） | 保持零第三方依赖，不引 `jsonschema` |
| 启动页 | 空壳 | 读取 `app_config.json` 与 `content_registry.json` 并显示版本/包数 | 让 adb 截图直接验证 assets 打包路径与 JSON 解析 |

### 11.2 实测数据

| 检查 | 结果 |
| --- | --- |
| `python tools/validate_content.py` | JSON 40 个、序列 3 条、错误 0、警告 5（5 个空题库待 P8） |
| 校验器回归测试（`unittest`） | 6 项全绿，耗时 5.46s |
| JVM 单测（JUnit 4） | 4 项全绿（2 个测试类） |
| `gradle testDebugUnitTest assembleDebug` | `BUILD SUCCESSFUL`，1m13s，APK 15,470,901 bytes |
| MuMu 实跑（Android 15，adb 127.0.0.1:16384） | 安装成功；`Displayed +1s907ms`；logcat 无 FATAL；截图 `tools/p1_launch_check.png` 显示「配置版本：1.0.0 / 注册表内容包：9」 |

### 11.3 踩坑与根因

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 启动页显示「注册表内容包：Success(9)」 | Kotlin `Result<Int>` 直接字符串插值会输出 `Success(...)` | 抽出纯函数 `SummaryFormatter.format()` 用 `getOrDefault(0)`，并补 2 条 JUnit 回归测试 |
| 全盘递归查 `adb.exe` 超时 2 分钟 | 扫描 `D:\` 与用户目录海量文件 | 从卸载注册表 `HKLM\...\Uninstall` 取 InstallLocation 定位 `C:\Program Files\Netease\MuMu`，`mumu-cli info -v 0` 拿 `adb_port=16384` |
| `mumu-cli control -v 0 launch` 返回 `-502 mainnx request failed` | 主程序未起时 RPC 瞬时失败，但启动实际已异步触发 | 用 `mumu-cli info -v 0` 复查状态确认 `is_android_started=true` 后再连 adb，无需重复 launch |
| `sync_registry.py --check` 误报不一致 | 手写 JSON 的 pack 条目为单行紧凑格式，与 `json.dumps(indent=2)` 文本不同 | `--check` 改为比较解析后的字典对象，而非原始文本 |
| stderr 出现 `xargs: environment is too large for exec` | Gradle 单-use Daemon 在 Git Bash 大环境变量下派生的告警 | 未影响编译与测试（`BUILD SUCCESSFUL`）；后续若干扰构建，可清空多余环境变量再调 gradle |
| 首次截图只有启动过渡帧 | `am start` 后立即 `screencap`，Activity 尚未绘制完成 | `am start` 后等待 2 秒再截图；P6 的 `e2e_mumu.py` 统一内置等待 |

### 11.4 已知边界（P1）

1. 仅骨架：无玩法引擎、无干扰特效、无存档与 UI 页面，启动页为临时验证页（P2–P6 替换）。
2. 5 个静态内容包题库为空，校验器以 5 条 WARN 提示，P8 填充后归零。
3. 6 个成就图标为 1×1 透明占位图，P7 替换正式美术。
4. `assets/particle/*.json` 已建参数骨架，但无渲染实现；`assets/sound/`、`assets/font/`、`assets/ui/`、`assets/icon_lib/` 仅有目录，P7/P8 填资源。
5. MuMu 实跑仅覆盖单一分辨率 1220×2664（竖屏）；360dp/412dp 与横屏重排在 P6 的 E2E 中补测。
6. Gradle 仍打印 `android.overridePathCheck=true` 实验性警告，不影响构建，P2 起可清理该行。

## 12. P2 实现补充（2026-12-30）

### 12.1 落地清单与关键决策

| 层 | 新增文件 | 职责与约束 |
| --- | --- | --- |
| `utils` | `MiniJson.kt` | 自研零依赖 JSON 编解码（递归下降，限深 32，支持转义/Unicode/紧凑与缩进输出）。原因：JVM 单测下 `org.json` 被 android.jar stub 拦截，且项目坚持零第三方依赖 |
| `utils` | `GameTimer.kt` | 可注入 `Clock` 的单调计时器；生产用 `SystemClock.elapsedRealtime()`，单测用 `FakeClock`；暂停不计入用时 |
| `utils` | `ScreenAdapt.kt` | 纯函数 `compute`：360dp 8×8 先收 gap 8→4dp，仍超宽则 `needsScroll=true` 且 cell 恒 ≥ `min_cell_dp` |
| `utils` | `Haptics.kt` / `SoundPlayer.kt` | `HapticFeedback`、`SoundSink` 接口 + Android 实现 + Noop；API31+ 用 `VibratorManager`；音效资源缺失时 `Log.w` 具体文件名，不阻塞启动 |
| `data` | `Profile.kt` / `ProfileCodec.kt` | 存档数据类与编解码；`schema_version >= 1` 前向兼容（只增不改），字段类型错误逐项回退默认，致命损坏由 Store 备份 |
| `data` | `ProfileLogic.kt` | `mergeRun`、`advanceCheckin`、`withSettings`、`unlockTheme/Pack` 纯函数；`java.time.LocalDate`（minSdk 26 原生支持） |
| `data` | `ProfileStore.kt` | 唯一触碰 `filesDir/save/profile.json` 的层；首次 load 自动落盘；临时文件 + `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)` |

关键口径决策：`Record.bestTime` 存**有效用时**（含失误惩罚，用于评星与最佳成绩比较），`Record.bestErrors` 取最佳用时那局的失误，`bestStars` 取历史最高星级；`avgTimeLast10` 与 `recent_runs`（最多 10 条）存**原始用时**，避免惩罚系数变化时历史均值口径漂移。

Windows 原子写坑：`File.renameTo()` 在目标已存在时返回 false，不能用于覆盖写；改用 `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`，不支持 ATOMIC_MOVE 的文件系统回退 `REPLACE_EXISTING`。

### 12.2 实测数据

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 40 个、序列 3 条、错误 0、警告 5 |
| 校验器 `unittest` | 6 项全绿，4.22s |
| JVM JUnit（8 个测试类） | **26 项全绿**（P1 4 项 + P2 22 项）：MiniJson 5、GameTimer 1、ScreenAdapt 3、ProfileCodec 5、ProfileLogic 4、ProfileStore 3、SummaryFormatter 3、ConfigConsistency 2 |
| Gradle | `BUILD SUCCESSFUL`，50s，Kotlin 编译 0 警告，APK 15,503,602 bytes |
| MuMu 实跑（Android 15，adb root） | 安装启动成功；`tools/p2_launch_check.png` 显示「配置版本 1.0.0 / 注册表内容包 9 / 本地存档 schema v1 · 打卡 0 天」；`files/save/profile.json` 落盘经 Python `json.loads` 交叉验证 9 个字段齐全 |
| 真机损坏回退 | 注入 `{broken` → 重启后生成 `profile.json.corrupt-1798616462831` 备份，`profile.json` 恢复默认，Python 解析通过 |

### 12.3 踩坑与根因

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| `SoundPlayer.kt:57 Unclosed comment` | 块注释 `/** ... assets/sound/*.ogg ... */` 中的 `/*` 触发 Kotlin 嵌套块注释，导致未闭合 | 注释改为「assets/sound 下的 ogg 文件」；后续写注释避免 `/*` 字面量 |
| `MiniJson` 编译报 `Expecting function type` / `Unresolved reference: it` | `value as? Map<*, *>?.mapNotNull { ... }` 中 `as?` 与扩展调用优先级混淆 | 加括号 `(value as? Map<*, *>)?.mapNotNull { (k, v) -> ... }`；`writeString((k as? String) ?: "", sb)` |
| `ProfileLogic` 编译报 `Only safe calls allowed on Record?` | 用布尔变量 `isBetter` 承载非空判断，Kotlin 无法据此对 `existing` 做 smart cast | 显式 `existing?.bestTime ?: ...` 兜底 |
| `MiniJsonTest` 紧凑模式断言失败（多出空格） | `indent=0` 分支仍输出 `": "` | 分隔符按 `indent > 0` 切换 `": "` / `":"` |
| `ProfileCodec` 编译警告 `more than one label with such a name` | 嵌套 `mapNotNull` 都使用隐式 `return@mapNotNull` | 外层加标签 `recentRuns@` 与 `return@recentRuns` |
| `VIBRATOR_SERVICE` 弃用警告 | compileSdk 34 下 API31+ 推荐 `VibratorManager` | 按 `Build.VERSION.SDK_INT >= 31` 分支，低版本保留 `@Suppress("DEPRECATION")` |
| MuMu `run-as` 写应用私有目录 `Permission denied` | 该模拟器 `run-as` 只开放读、不放行 shell 写入 | 用 `adb root` 直接写 `/data/data/...` 注入损坏存档完成真机验证，验证后恢复 adb 非 root 并关闭模拟器 |

### 12.4 已知边界（P2）

1. `Haptics` / `SoundPlayer` 尚未接入对局和设置页；`assets/sound/` 为空，触发 `Log.w` 提示属预期，P7 补音效资源。
2. `ProfileLogic.advanceCheckin` / `mergeRun` 未提供 UI 入口，P3 起在对局结算调用，P6/P7 在设置与记录页展示。
3. 存档损坏时只保留最近一个 `.corrupt-<millis>` 副本策略为每损坏一次新增一个，长期积累需 P6 清理或限制保留数。
4. 真机验证仅覆盖 MuMu Android 15、1220×2664 竖屏与首次启动/损坏恢复；真实低端机帧率与 360dp/412dp 在 P6 端到端补测。

## 13. P3 实现补充（2026-12-30）

### 13.1 落地清单与关键决策

| 层 | 新增文件 | 职责与约束 |
| --- | --- | --- |
| `core` | `GameModels.kt` | `CardItem` / `CardKind` / `GamePhase(IDLE,PREVIEW,COUNTDOWN,PLAYING,PAUSED,RESULT)` / `GameEvent` / `GameSnapshot` / `LevelConfig` / `UnlockRule`，纯 Kotlin 不可变模型 |
| `core` | `DifficultyMapper.kt` | 用 `MiniJson` 解析 `difficulty_config.json`，6 档 + `time_penalty_sec` + `text_mapping` |
| `core` | `BoardGenerator.kt` | `numberTargets(1..N)` 与 Fisher-Yates `buildBoard(targets, distractors, random)`；id 唯一、拒绝干扰卡与目标文本重复；支持 `seed` 复现棋盘 |
| `core` | `ClickValidator.kt` / `StarCalculator.kt` | 仅判 `clicked.id == targetSequence[targetIndex].id`；`effective = elapsed + errors × 2.0`，阈值含边界 |
| `core` | `UnlockEvaluator.kt` | `free / clear_count(支持 pack_id) / stars_total`；`purchase` 与未知类型 V1.0 恒未解锁 |
| `core` | `GameEngine.kt` | 纯 Kotlin 状态机，依赖 `utils.Clock` 接口，不碰 `android.*`；预览总时长 `max(configured, 4)`、倒数叠加末 3 秒、计时从 `PLAYING` 起（预览与倒数不计成绩用时）、暂停不计用时、提示高亮当前目标且不扣星 |
| `ui` | `GameViewModel.kt` / `GameHostScreen.kt` / `UiPalette.kt` | 唯一协调者：UI 只发意图与订阅 `StateFlow`；`UiPalette` 按 `theme_config.json` 颜色 key 取色（P7 由 `theme/ThemeLoader` 接管）；结算一次性写档；debug 构建输出 `FC_BOARD` 卡片像素坐标供 adb E2E 点击 |
| `tools` | `e2e_mumu.py` | 零依赖端到端：自动拉起模拟器、隔离 MuMu 商店弹窗与自动旋转、uiautomator 定位档位、解析 `FC_BOARD` 按序 tap、断言 FINISH/无 FATAL/写档/重启保留 |

§2-2 原决策写「棋盘区纵向滚动」，实测 360dp 8×8 宽度 `8×44+7×4=380dp > 328dp` 会横向溢出 52dp，因此落地为**横向+纵向双向滚动容器**（cell 恒 ≥ 44dp，不裁掉最右列）；MuMu 465dp 宽屏下 8×8 用 47dp 格 + 8dp 间距一屏全展示。

`app/build.gradle.kts` 打开 `buildConfig = true`（AGP 8 默认关闭），仅 debug 构建输出 `FC_BOARD` / `FC_EVENT` 日志；`AndroidManifest.xml` 补 `VIBRATE` normal 权限。

### 13.2 实测数据

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 40 个、序列 3 条、错误 0、警告 5 |
| 校验器 `unittest` | 6 项全绿，4.338s |
| JVM JUnit（15 个测试类） | **53 项全绿**（P1 4 + P2 22 + P3 27：DifficultyMapper 2、BoardGenerator 5、ClickValidator 3、StarCalculator 3、GameEngine 7、BoardLayoutAcrossLevels 3、UnlockEvaluator 4） |
| Gradle | `BUILD SUCCESSFUL`，44s，Kotlin 编译 0 警告，APK 15,616,236 bytes |
| `python tools/e2e_mumu.py` | 21.7s 全绿：12 格按序全命中 → FINISH → 3★ / 0 失误 / 4.841s → `records` / `recent_runs` / 打卡 1 天写入 → 重启存档一致；无 FATAL |
| 8×8 真机 | 64 格、8 列唯一 x 坐标、步距 144px（对应 47dp 格 + 8dp 间距） |
| 截图 | `tools/p3_select_screen.png`、`tools/p3_result_screen.png`、`tools/p3_hell_board.png`、`tools/e2e_result.png` |

### 13.3 踩坑与根因

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 真机首次命中卡片后 App 崩溃，后续 tap 点到桌面其他 App | `AndroidManifest.xml` 缺 `VIBRATE` 权限，`VibratorManagerService.vibrateWithPermissionCheck` 抛 `SecurityException`（跨进程表现为 `RemoteException`） | 补 `VIBRATE` 权限；`AndroidHaptics.vibrate()` 加 `runCatching` 防御，绝不让反馈打断对局；E2E 增加无 FATAL 断言 |
| `FC_EVENT type=FINISH` 已到达但 `profile.json` 的 `records` 为空 | `saveResultIfNeeded` 与 `dispatchFeedback` 共用 `dispatchedEventSeq` 判重，进入时必然早退 | 拆出独立 `savedEventSeq`，`startLevel` / `backToIdle` 一并重置；E2E 断言 `play_count` 递增与 `recent_runs` 追加 |
| `Unresolved reference: BuildConfig` | AGP 8 默认不再生成 BuildConfig 类 | `buildFeatures { buildConfig = true }` |
| `Unresolved reference: positionInWindow` / `weight` | Compose 1.6 无 `positionInWindow`；`Modifier.weight` 仅在 `RowScope` / `ColumnScope` 可用 | 改用 `coords.localToWindow(Offset.Zero) + coords.size / 2`；`linearProgressLike` 加 `RowScope` receiver |
| 点击过程中前台被 MuMu 商店、Chromium WebApp、NAS Home 抢占 | MuMu 自动旋转 + 定时推广弹窗，且崩溃后桌面图标被误触 | E2E 临时关闭自动旋转并 `pm disable-user com.mumu.store`，验证后恢复原状态；根因仍是上面的震动崩溃 |
| `BoardLayoutAcrossLevelsTest` 期望 72dp 实得 76dp | 360dp 下 3×4 每格 `(328 - 3×8)/4 = 76dp`，手算有误 | 修正断言为 76dp |

### 13.4 已知边界（P3）

1. 仅数字模式 6 档可玩；干扰层（P4）、内容包与文字模式（P5/P8）尚未接入，`disturbProfile` 只透传在快照中。
2. 无提示按钮 UI 入口（`GameEngine.useHint` 与单测已就绪），P6 在对局栏接入。
3. `GameHostScreen` 为 P3 临时宿主页，P6 替换成首页/选包/对局/结算/记录/设置完整导航与旋屏保全流程。
4. `assets/sound/` 仍为空，命中与失误会打印具体音效文件名缺失警告；P7 补 ogg 后自动生效。
5. 真机 E2E 仅覆盖 MuMu Android 15 / 1220×2664（约 465dp 宽）热身档闭环与地狱档棋盘展示；360dp/412dp 滚动与横屏重排由 JUnit + P6 E2E 补齐。

## 14. P4 实现补充（干扰层 + 暖色不规则 UI 重做，2026-12-30）

### 14.1 视觉重做提示词与决策

用户诉求「形状不要规则的，ui 重新做，背景颜色也要暖色」已优化为独立规格 `docs/UI_REDESIGN_PROMPT.md`，并作为 §2 原规范视觉部分的修订：

| 项 | 落地 |
| --- | --- |
| 默认主题 | 新增 `warm_terracotta`（暖陶手作）：`bg #EFDCC2`、`bg_highlight #F8EDD9`、`bg_deep #E5CBA8`、`card_normal #FFF8EC`、`card_stroke #D8B994`、`card_text #3A2718`（13.41:1）、`card_done #E8D3B6` + `card_done_text #7A6049`（4.01:1）、`target_highlight #D96B38`、`accent #B8532A`；`theme_config.default` 与 3 个内置包 `default_theme` 切至该主题，原 7 套保留 |
| 不规则形状 | `OrganicGeometry.vertices(id, width, height, warpRatio)` 以 id 哈希沿圆角矩形周长生成 16 顶点（4 角各自独立半径、22% 概率切角 + 4 边中点起伏），`OrganicShapes.organicShape` 以二次贝塞尔中点平滑；`ui_config.shape.warp_ratio=0.13` |
| 形状/热区解耦 | 仅绘制轮廓不规则，`Modifier.size(cellDp.dp)` 点击热区、`onGloballyPositioned` 中心与 `FC_BOARD` 日志完全不变，cell 恒 ≥ 44dp |
| 背景与层次 | `WarmBackdrop` 暖色径向渐变 + 5 个确定性柔光斑；描边 1.5dp + `shadowElevation 3.dp`，暖底暖卡不糊 |

### 14.2 `disturb` 纯逻辑层与接线

- `disturb/DisturbModels.kt`：`DisturbConfig.parse()` 类型化镜像 `disturb_config.json`，`DisturbIntensity = profile × quality`；`SmokePuff` 锚定 `cellId`，`ShellProjectile` / `DriftMote` 归一化坐标，`FlashPulse`、`ShakeOffset`、`DisturbFrame`。
- `disturb/A11yGuard.kt`：出口硬限——烟雾 opacity ≤ min(`opacity_max`, `a11y.smoke_max_opacity_limit`=0.5)、不同未点击卡覆盖 ≤ `avoid_cover_cells`(2)、炮弹 ≤ 1 发、闪光 ≤ `flash.alpha`、抖动 ≤ `shake_amplitude`、`profile=none` 零产出。
- `disturb/DisturbScheduler.kt`：可注入 `Random`，只在 `PLAYING` 推进；按 `profile × quality` 缩放生成间隔与强度，炮弹抵达后触发抖动，**抖动只施加于背景与粒子，不移动卡片热区**。
- 接线：`GameViewModel` 持有 `DisturbScheduler` 与 `StateFlow<DisturbFrame>`，`tick()` 同步推进（50ms 一帧），debug 下每 0.5s 输出 `FC_DISTURB` 供 E2E 断言；`toggleDisturb()` 将主开关写回 `settings.disturb_enabled`；`ui/DisturbLayer` 独立 Canvas 不注册 `pointerInput`（Compose 1.6 无 `Modifier.pointerEvents`），事件自然穿透。

### 14.3 实测与踩坑

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 3 条、0 错误、5 警告（空题库 P8 填）；校验器 `unittest` 6 项全绿 |
| JVM JUnit | **66 项全绿**（P4 新增 13 项：A11yGuard 4、DisturbScheduler 5、OrganicGeometry 3、默认暖色主题 1） |
| Gradle | `BUILD SUCCESSFUL`，Kotlin 0 警告，APK 15,678,083 bytes |
| MuMu E2E | easy(light) `--verify-disturb-off --expect-disturb`、hell(heavy) 64 格、warmup(none) 三组全绿：关干扰零粒子、开干扰有 `FC_DISTURB`、按序点完 3★/0 失误、写档且重启保留、无 FATAL |
| 截图 | `tools/e2e_select.png`、`tools/e2e_board.png`（可见炮弹拖尾与烟雾）、`tools/e2e_result.png` |

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 首版宽卡片呈细长椭圆、左侧文字被裁 | 按极角在椭圆上取 7～9 顶点，中点平滑把长边两端大幅内切 | 改为沿圆角矩形周长取 16 顶点，四角独立半径 + 边中点起伏，完整保留内边距 |
| `Unresolved reference: GenericShape / PointerEvents / quadraticTo` | Compose 1.6 中 `GenericShape` 属 `foundation.shape`，无 `Modifier.pointerEvents`，`Path` 方法为 `quadraticBezierTo` | 修正 import 与方法名；粒子/背景 Canvas 不注册 pointerInput 实现事件穿透 |
| `test_theme_contrast` 负例失效 | 负例硬编码改 `themes[0]`，新默认主题已排首位且原色值 `#2C3542` 在暖底上对比度达标 | 改为按 id 找到 `warm_terracotta` 并把 `card_done_text` 设成与 `card_done` 同色 |
| JUnit 浮点越界与主题数量断言 | `width*0.97f` 与字面量 `93.12f` 末位不等；`FREE_THEMES` 从 2 增至 3 | 单测按公式推导边界（±0.001f），解锁主题数期望同步为 4 |

### 14.4 已知边界（P4）

1. 干扰主开关仅通过选关页芯片切换，完整设置页待 P6；`quality` 随 `settings.quality` 生效但尚无 UI 入口。
2. 烟雾/炮弹/闪光/飘尘均为纯 Compose Canvas 参数化绘制，无位图粒子；`assets/particle/*.json` 仍为 P1 参数骨架，P7 对齐资源口径。
3. 干扰层只在 `PLAYING` 生效，预览与倒数阶段保持零粒子以确保记序公平。
4. 主题选择 UI 待 P7；当前所有界面固定使用 `warm_terracotta`。

## 15. P5 实现补充：`content` 层与第一条文字题（2026-12-30）

### 15.1 `content` 纯逻辑层

| 文件 | 实现 |
| --- | --- |
| `content/ContentModels.kt` | `AssetSource`（资源读取抽象）、`LoadIssue`、`PackManifest`、`SequenceDef`、`SequenceItem`、`BoardOverride`、`GeneratorSpec`、`LoadedPack`、`IconEntry` / `IconLibrary`、`DistractorCandidate` |
| `content/SemVer.kt` | 按点分数字段逐段比较（缺失补 0，忽略 `-`/`+` 后缀），供 `min_app_version` 判定 |
| `content/ContentRepository.kt` | 唯一入口 `config/content_registry.json`，按 `order` 加载；manifest 必填字段与 `pack_id` 一致性校验；生成包校验 `generator.name`（V1.0 支持 `schulte_number`）与 `min_app_version`；静态包校验 `sequences.pack_id`，逐条解析 sequence（3～8 项、文本不重复、difficulty 1～5、board_override 1～8 且格数 ≥ items）；**单包/单序列失败只跳过该项并记入 `issues`，不阻塞启动**；同时解析 `icon_lib/index.json` |
| `content/DistractorPicker.kt` | 严格三级优先级：同包其他 sequence → 同 `category` 其他包 → `icon_lib` 图标名（`imagePath=icon_lib/<file>`）；剔除目标文本与重复文本；池不足返回全部可用项；可注入 `Random` 复现 |

字段规则补充：`unlock` 缺失默认 `free`；`item` 支持字符串或 `{text, image}`；`preview_sec` 仅接受 3～30，`support_disturb` 缺省 `true`；`generator` 缺失/未知生成器的包跳过并记问题。

### 15.2 `core` 文字回合构造与数字生成器

- `core/SequenceRoundBuilder.kt`：`levelFor(sequence, mapper)` 用 `difficulty_config.text_mapping` 的档位作为基准（`items` 数量 → warmup/normal/hard/expert），再叠加 `board_override` 行列、`preview_sec`、`support_disturb=false → disturb_profile=none`；`LevelConfig.id=sequence.id`、`name=sequence.title` 使记录 key 落在 `{pack_id}:{sequence_id}`。`build(...)` 生成目标卡 `t1..tN`（`CardKind.TARGET`，`orderIndex=0..n-1`）与干扰卡 `x1..xM`（`CardKind.DISTRACTOR`），`TextRound.shortfall` 记录因池不足留空的格数。保留 `t` 前缀使 P3/P4 的 `FC_BOARD` 解析与点击顺序无需改动。
- `core/BoardGenerator.kt`：`numberTargets` 增加 `start/step/descending` 可选参数（默认仍为 1..N，`id` 恒 `t1..tN`）。
- `core/NumberGenerator.kt`：读取 `pack_number.manifest.generator`（`start/step/order`）；无配置、非 `schulte_number` 或非法参数回退安全值（1..N、step ≥ 1）。

### 15.3 UI 接入（临时宿主页）

- `GameViewModel`：启动时 `ContentRepository.load(AssetSource, BuildConfig.VERSION_NAME)`，`issues` 逐条 `Log.w`；新增 `startSequence(packId, sequenceId, seed)`、`restart()`（按 `Launch.Number/Text` 分派，替换原重来/再来一局只支持数字档位）、`isPackUnlocked(packId, profile)`（走 `UnlockEvaluator` 评估 manifest.unlock，未注册包视为未解锁）；数字模式目标改由 `NumberGenerator` 生成；文字题开局限流日志 `FC_ROUND`（items/distractors/cells）。
- `GameHostScreen`：选关页在 6 档后新增「文字题」区——免费且有题的包列出 sequence 卡片（标题/步数/映射棋盘/副标题/最佳成绩），锁定包显示解锁条件（`stars_total` / `clear_count` / 暂未开放），空题库包显示「题库准备中」；结算浮层按 `{packId}:{levelId}` 取最佳记录并展示文字题 `hint`；棋盘卡片非纯数字时使用 `BoardTextMetrics.fontSizeSp(text, cellDp)` 自适应字号（按字符数决定目标行数与基础字号，再受格子宽高约束，下限 9sp；纯数字仍用 `titleLarge`）。
- `content_packs/pack_chinese/sequences.json`：补入《春晓》《登鹳雀楼》两首 4 句古诗，使《静夜思》的 8 张干扰卡全部来自同包其他题（3×4 棋盘满格）。

### 15.4 校验器与 E2E 增强

- `tools/validate_content.py` 新增 `check_distractor_pools`：按 `text_mapping`/`board_override` 计算每条文字题所需干扰卡数，汇总同包其他题 + 同 category 包 + icon_lib 名称（剔除目标文本）预算池大小，不足只 `warn`（不阻断，运行时留空并打日志）。`test_validator.py` 增 `test_distractor_pool_warning`。
- `tools/e2e_mumu.py`：新增 `--pack`（记录 key = `pack:level`）与 `--verify-replay`（结算后点「再来一局」，断言重新产出同规格目标棋盘且未完成不误写存档），可用于文字题与数字模式。

### 15.5 实测与踩坑

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 5 条、0 错误、7 警告（5 空题库；七年级缺 20 张、九年级缺 42 张干扰卡）；校验器 `unittest` 7 项全绿 |
| JVM JUnit | **98 项全绿**（P5 新增 32 项：ContentRepository 9、DistractorPicker 5、SemVer 3、SequenceRoundBuilder 6、NumberGenerator 4、BoardTextMetrics 5） |
| Gradle | `BUILD SUCCESSFUL` 40s，Kotlin 0 警告，APK 15,664,419 bytes |
| MuMu 文字题 E2E | 干净存档 → 选关点「静夜思」→ `FC_ROUND items=4 distractors=8 cells=12` → 4 目标卡按序点完 → 3★/0 失误/约 8s → 提示展示 → `pack_chinese:cn_poem_jingyesi_001` 写档并重启保留；`--verify-replay` 通过；无 FATAL |
| MuMu 数字回归 | warmup `--verify-disturb-off --verify-replay` 通过：关干扰零粒子、12 格通关写档、再来一局 12 格复现 |
| 截图 | `tools/p5_text_select.png`、`tools/p5_text_board.png`（3×4 共 12 张诗句卡）、`tools/p5_text_result.png`（3★+提示） |

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| Gradle 单测进程 `Native memory allocation (malloc) failed` | 上轮残留 `MuMuNxDevice` 占用约 1.6GB，测试 worker 分配本机内存失败 | 结束残留 `MuMuNxDevice` 并清 `app/hs_err_pid*.log`，设 `JAVA_TOOL_OPTIONS="-Xmx1536m -XX:+UseSerialGC"` 后重跑通过 |
| 单测断言 `30` 与解析值 `30.0` 不等、`shortfall` 写错 21 | `MiniJson` 数字统一解析为 `Double`；手算 `25-5=20` 误写成 21 | 断言统一 `(value as Number).toInt()`；修正为 20；`NumberGeneratorTest` 用同种子两次洗牌结果对比而非与原序对比 |
| 文字题点选关卡片依赖文案可见 | 选关页变长后 `uiautomator dump` 只能定位已组合节点 | 现 3 首诗卡片在 MuMu 一屏内可见；P6 完整导航将加入滚动定位辅助 |

### 15.6 已知边界（P5）

1. 选关页仍是临时宿主页，文字题与数字档位平铺；首页/选包/记录/设置、旋屏保状态待 P6。
2. 干扰卡池不足时只留空 + 日志/校验告警，不生成程序化假干扰卡，避免语义噪声；七年级/九年级占位题需 P8 补题后满足棋盘格数。
3. `icon_lib` 仍为空索引，第三优先级选卡与图标卡片渲染仅在单测用合成图标验证；P8 补图标素材。
4. 文字题按 `items` 数量映射到 12/25/36/49 格档位，干扰卡需求较大（尤其 expert 需 41 张），P8 扩题时需按校验器告警补同包或同类目题量。
5. 英语、小学科学、七年级、八年级、九年级、AI 通识、图标序列题库仍为空或占位；锁定包已按 `UnlockEvaluator` 真实判断，但尚无解锁动效/提示页。

## 16. P6 实现补充：完整 UI 导航与闭环（2026-12-30）

### 16.1 落地清单

| 文件 | 实现 |
| --- | --- |
| `ui/AppNavigation.kt` | `sealed interface AppScreen`：`Home` / `Packs` / `PackDetail(packId)` / `Records` / `Settings`；`NavState(current, backStack, canGoBack)`；`AppNavigator.open`（同页幂等，把当前页压栈）、`back`（根页返回原状态）、`home()`。纯数据与纯函数，不依赖 `android.*`。 |
| `ui/ProfilePresentation.kt` | 展示用纯函数：`totalStars` / `totalRuns`（按 `records` 的 `bestStars` / `playCount` 累加）、`unlockHint`（`stars_total`→累计星数条件、`clear_count`→通关数条件、其余「暂未开放」）、`recordTitle`（记录 key → 「包名 · 关卡名」）、`recordViews` / `recentRunViews`（按 `updatedAt` / `at` 倒序，最近上限 10）、`latestRun`、`packProgress`（`played/total`）、`formatSeconds`、`formatRunAt`。 |
| `ui/Components.kt` | 暖陶通用组件（均 `internal`）：`OrganicChip`、`OrganicProgress`、`OrganicCard`、`OrganicButton`、`ScreenHeader`、`SectionTitle`、`HintCard`；统一走 `OrganicGeometry` 有机轮廓与 `UiPalette` 语义色。 |
| `ui/HomeScreen.kt` | 标题「焦点冲锋」、副标题「记住顺序 · 专注点击」、三项统计（累计星数 / 完成局数 / 打卡天数）+ 连续打卡与最近打卡日期、最近训练卡或空态提示、「开始训练」「记录」「设置」入口、底部 `v版本 · 内容包 N 个`。 |
| `ui/PackSelectScreen.kt` | 标题「选择训练内容包」、`已解锁 x / N 个内容包`；列出注册表全部 9 包：未解锁显示「未解锁 · 解锁条件」、空包显示「题库准备中 · 待补充」、可玩包显示「N 档训练 / N 道题 · 已玩 played/total」；点击进入 `PackDetail`。 |
| `ui/PackDetailScreen.kt` | 返回选包；顶部 `共 N 档 / N 道题 · 已玩 played/total`；生成包列 6 档（行列、预览秒数、干扰档、三星/二星时限、最佳成绩）、静态包列题目（步数/映射棋盘/副标题/最佳成绩），空包显示「题库准备中」；底部说明失误 +2s 计入有效用时；点击关卡调用 `startLevel` / `startSequence`。 |
| `ui/RecordScreen.kt` | 累计数据（累计星数 / 完成局数 / 打卡天数 / 连续打卡 + 最近打卡日期）、最佳记录（`bestStars`、最佳有效用时、最少失误、总局数、最近 10 局均时、更新时间）、最近训练；空态各有提示卡。 |
| `ui/SettingsScreen.kt` | 对局开关「音效」「震动」「干扰特效」（点击芯片即时落盘）、「特效档位」低/中/高（`setQuality`）、「旋转策略」竖屏/自动/横屏（`setOrientation`）、关于（版本、内容包数、存档位置说明）。 |
| `ui/ActiveGameScreen.kt` | 从旧宿主拆出的对局页：顶栏「提示 N / 暂停 / 重来 / 退出」（按钮行可横向滚动）；`PausedOverlay`（已暂停 / 继续训练 / 重新开始 / 退出对局）；`ResultOverlay`（3★/0 失误/用时/最佳/提示、「再来一局」「返回选关」）；`BOARD_CHROME_RESERVE_DP = 230` 固定顶栏+预览条高度预算，棋盘格尺寸不随阶段与旋屏抖动；棋盘区带横/纵滚动并在关卡或屏幕变化时归零；`FC_LAYOUT` 日志在此输出。 |
| `ui/GameHostScreen.kt` | 全局 `BackHandler`：PLAYING → `pause()`；PAUSED → `resume()`；其他非 IDLE → `backToIdle()`；`nav.canGoBack` → `navigateBack()`；否则 `onExit()` 退出应用；`snapshot.phase != IDLE` 显示 `ActiveGameScreen`，否则按 `nav.current` 显示五页之一；`WarmBackdrop` 与 `DisturbLayer` 仍覆盖全局。 |
| `ui/GameViewModel.kt` | 新增 `nav: StateFlow<NavState>`、`navigateTo` / `navigateBack(): Boolean`、`updateSettings(transform)`（合并 → `store.save` 原子落盘 → 刷新 `_profile` → 重算 `_disturbFrame`）、`toggleSound/toggleVibration/toggleDisturb`、`setQuality`（白名单 low/mid/high）、`setOrientation`（白名单 portrait/landscape/auto）、`appVersion`。 |
| `ui/MainActivity.kt` | `applyOrientation(mode)`：`auto → SCREEN_ORIENTATION_UNSPECIFIED`、`landscape → SCREEN_ORIENTATION_LANDSCAPE`、其余 `PORTRAIT`；`lifecycleScope + repeatOnLifecycle(STARTED)` 收集 `profile.settings.orientation` 的 `distinctUntilChanged` 跟随设置变化；`onStop()` 调 `vm.pause()`（引擎只在 PLAYING 时转 PAUSED）。 |
| `androidManifest.xml` | `screenOrientation="unspecified"`；`configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"`，旋屏在 Activity 内消化，ViewModel 与导航栈不丢。 |
| `utils/ScreenAdapt.kt` | `compute` 新增可选 `screenHeightDp` 与 `reservedHeightDp`：可用高度 `h - reserved` 与宽度约束共同决定 `cellDp`（取较小者），仍保底 `minCellDp`；`BoardLayout` 新增 `needsVerticalScroll`；不传高度时行为与 P3 一致。 |
| `tools/e2e_mumu.py` | 见 16.3。 |

### 16.2 关键决策

1. **对局不占导航栈**：`AppScreen` 只描述静态页面；对局/暂停/结算由 `GameSnapshot.phase` 驱动。从包详情开局后栈仍停在包详情，`backToIdle()` 自然回到关卡列表；避免「退出对局」还要手工弹栈、旋屏或进程重建后栈错位。
2. **导航纯函数化**：`AppNavigator` 与 `ProfilePresentation` 不引用 `android.*`，直接 JVM 单测断言页面跳转、返回与展示口径，不依赖仪器测试。
3. **对局页高度预算固定**：`reservedHeightDp = 230` 让 `cellDp` 在预览/倒数/对局/暂停/结算间恒定；旋屏只由宽高变化驱动重排，并输出 `FC_LAYOUT` 便于 E2E 断言。
4. **设置写入单入口**：所有设置变更走 `updateSettings`，先比较是否真的有变化，再落盘、更新 `StateFlow`、重算干扰帧；避免多处 `copy()` 漏落盘或干扰层不刷新。
5. **旋屏在 Activity 内消化**：Manifest `configChanges` + `screenOrientation="unspecified"` + 运行时 `requestedOrientation`；`auto` 让系统按传感器旋转，`portrait`/`landscape` 锁定，E2E 用 `settings put system user_rotation` 在 `auto` 下触发真实旋屏。
6. **切后台自动暂停**：`onStop` 调 `pause()`（引擎仅 PLAYING 转 PAUSED），防止计时与干扰在后台偷跑；回到前台由用户点「继续训练」。
7. **棋盘滚动复位**：关卡（`levelId`）或可用尺寸变化后横/纵滚动归零，避免横屏转回竖屏后停在旧滚动位置。
8. **结算文案保持**：结算浮层「返回选关」沿用旧 id `back-btn`（实际行为 `backToIdle` 回到包详情）；顶栏原「选关」芯片改名「退出」，语义是退出对局回详情。

### 16.3 E2E 脚本重写

- 参数：`--flow full|single`（默认 `full`）；`single` 保留 `--pack` / `--level` / `--level-label` / `--expect-disturb` / `--board-shot-wait` / `--verify-disturb-off` / `--verify-replay`；新增 `--pack-name` / `--keep-emulator`。`single` 改为经首页 → 选包 → 包详情开局，干扰开关在设置页切换。
- `full`（12 项断言，清空应用数据后冷启动）：首页标题/统计/入口 → 设置页音效/震动/干扰开关往返、档位低→高→中、旋转策略自动并读档校验落盘 → 首次记录空态 → 选包页 9 包、锁定条件、空包「题库准备中」、已解锁 4/9 → `数字冲锋·热身` 暂停/继续 → 12 格按序通关 → 3★/0 失误 → 写档+打卡+`recent_runs` → 再来一局不误写 → 退出回包详情 → 记录页与首页最近训练刷新 → `语文·静夜思` 4 目标 + 8 干扰卡通关并展示提示 → `auto` 方向下对局中点完 t1/t2 后 `settings put system user_rotation 1` 切横屏：`FC_LAYOUT cell=73dp gap=8 boardH=235`、`FC_BOARD` 重出、续点 t3..t12 通关且无 `type=ERROR` → 转回竖屏 `cell=102dp` 且状态保持 → 设置恢复竖屏 → `force-stop` 重启后存档（记录/设置/打卡）完全一致、无 FATAL；各步截图 `tools/p6_*.png`。
- 辅助函数：`ensure_emulator()` 返回 `(port, started_by_me)` 并轮询 `get-state=device`、`sys.boot_completed=1`、`pm path android`；`launch_fresh(clear_data=)` 读档失败重试至 20s；`dump_tree` 用 `uiautomator dump`，仅当输出含 `dumped to` 才 `exec-out cat /sdcard/window.xml` 读回（不落本地文件），否则重试最多 6 次；`tap_and_expect` 导航点击最多 3 次重试，`tap_text` 后等 0.55s；`locate` 先直接找、屏幕外按方向滑动、再下扫、回顶下扫；`set_rotation` / `wait_screen_landscape` / `toggle_setting` / `wait_profile` / `wait_layout` / `wait_board`。

### 16.4 实测

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 5 条、0 错误、7 警告（与 P5 一致）；校验器 `unittest` 7 项全绿 |
| JVM JUnit | **117 项全绿**（27 个测试类；P6 新增 19 项：`AppNavigatorTest` 6、`ScreenAdaptHeightTest` 4、`ProfilePresentationTest` 9） |
| 全量脚本 | `bash tools/run_all_checks.sh` → `ALL CHECKS PASSED` |
| Gradle | `BUILD SUCCESSFUL`（30s），Kotlin 0 警告，APK 15,760,567 bytes |
| MuMu 全流程 E2E | `--flow full` 两次通过（加固前后各 12 项 PASS，约 8 分钟）；竖屏热身 `FC_LAYOUT cell=102dp`，横屏 `rows=3 cols=4 cell=73 gap=8 boardW=316 boardH=235 w=1016 h=465 landscape=true`，转回竖屏恢复 `cell=102dp`；重启后 `profile.json` 完全一致、无 FATAL |
| MuMu 单局回归 | `--flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` 冷启动通过 |
| 截图 | `p6_home / p6_settings / p6_settings_auto / p6_records / p6_records_after / p6_packs / p6_packs_bottom / p6_pack_number / p6_pack_chinese / p6_board / p6_result / p6_text_board / p6_text_result / p6_landscape_board / p6_landscape_result / p6_home_final`（`tools/`） |

### 16.5 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 全流程 E2E 首跑超时后被沙箱拦截 `SAFE_DELETE_BULK_CONFIRM_REQUIRED` | 旧 `dump_tree` 每次 `uiautomator dump` 后 `unlink` 本地 `tools/e2e_uia.xml`，单轮数百次删除触发批量删除保护 | 改为 `exec-out cat /sdcard/window.xml` 直接读回，不再产生本地临时文件 |
| 模拟器重启后 `adb` 报 `device offline` | 上轮中断后模拟器被关；`mumu-cli` 报 `is_android_started=true` 时 adb/包管理尚未就绪 | `ensure_emulator` 轮询 `get-state`、`sys.boot_completed`、`pm path android`（最长 120s） |
| 冷启动后 `tap("开始训练")` 偶发未生效 | 冷启动卡顿，点击落在页面首帧前 | 导航点击改 `tap_and_expect`（最多 3 次重试），`tap_text` 等待增至 0.55s |
| 再来一局后点「退出」失败、点到结算页坐标 | 对局计时动画导致 `uiautomator dump` 偶发 `could not get idle state`，旧脚本继续 `cat` 了设备上残留的上一屏 `window.xml` | 仅当 dump 输出含 `dumped to` 才读 XML，否则重试最多 6 次，失败抛错 |
| 横屏续点不能用竖屏坐标 | 旋屏后棋盘按新宽高重排，卡片像素坐标整体变化 | 每次进入 PLAYING 及布局/旋屏变化都重出 `FC_LAYOUT` 与 `FC_BOARD`，E2E 等到横屏新尺寸日志后再续点 t3..t12 |
| 单元测试 `ScreenAdapt.compute` 旧断言仍按无高度参数 | 新参数可选、默认保持旧行为 | 旧用例不改，新增 `ScreenAdaptHeightTest` 覆盖高度约束、保底与 `needsVerticalScroll` |
| 旧脚本依赖「选关页档位卡平铺」定位 | P6 改为首页 → 选包 → 包详情三层 | E2E 改为点击文案导航并走包详情卡片，`single` 同步改道设置页切干扰 |

### 16.6 已知边界（P6）

1. 主题切换仍待 P7：7 套主题预览固定沿用 `warm_terracotta`，设置页「关于」无主题入口；成就列表、休息提醒未做。
2. 特效档位（low/mid/high）只在设置页写入并驱动 `DisturbScheduler`，E2E 只断言落盘与档位切换，未对不同档做粒子数量数值断言。
3. `BOARD_CHROME_RESERVE_DP = 230` 为 MuMu 1220×2664 竖屏与横向实测的经验值；其他屏幕比例（折叠屏、平板横屏）是否会出现多余滚动未逐一验证。
4. 对局进度只在内存中跨旋屏保留；进程被系统杀死后只保留已结算的存档，不恢复未完成对局（与 P1「存档仅 profile.json」一致）。
5. 横屏运行 `--flow full` 时会因 `auto` 方向切到横屏，截图 `p6_landscape_*.png` 的像素尺寸与竖屏不同；其他页面未单独做横屏布局巡检。
6. 全流程 E2E 含多次冷启动与 `force-stop` 重启，冷启动受模拟器就绪速度影响，单次约 4–8 分钟；`tools/e2e_uia.xml` 为旧脚本遗留文件，现行脚本不再生成。
7. 颜色对比度、UI 重做规范仍遵循 `docs/UI_REDESIGN_PROMPT.md`；新页面抽样截图人工核对（ViewImage）无裁切，但未对 7 套主题做逐一对比度回归。

## 17. P7 实现补充：主题 + 音效 + 成就 + 打卡 + 休息提醒（2026-12-30）

### 17.1 落地清单

| 文件 | 实现 |
| --- | --- |
| `theme/ThemeCatalog.kt` | 新增 `theme` 层（纯 Kotlin，只依赖 `data.Profile` 与 `utils.MiniJson`）：`ThemeDef(id,name,colors,unlock,preview)`、`ThemeOption(id,name,unlocked,selected,unlockHint,swatches)`、`ThemeCatalog(themes, defaultId)` 的 `find` / `isUnlocked`（存档 `unlocked_themes` 命中，或 `free` / `stars_total` / `clear_count` 条件满足）/ `unlockedIds` / `newlyUnlocked` / `resolve(profile)`（所选已解锁 → 默认 → 首个已解锁 → 首个 → 内置 `FALLBACK`）/ `options(profile)` / `parse(jsonText)`；`unlockHint` 输出「累计 N 星解锁」「累计通关 N 局解锁」「暂未开放」。 |
| `ui/UiPalette.kt` | 新增 `fromTheme(theme, disturbColors)`，直接复用 `fromColors(theme.colors, …)`；`MainActivity` 按 `vm.theme` 生成 `UiPalette`，主题切换时整棵树重组换色。 |
| `core/AchievementEvaluator.kt` | `AchievementDef(id,name,desc,icon,condition)`、`RunOutcome(packId,levelId,cellCount,stars,errors,disturbProfile,disturbEnabled)`；`parse`、`isSatisfied`、`evaluate(profile,defs,outcome,packTotals)` 只返回本次新解锁；`progress(defs,profile)`。条件类型：`clear_count` / `stars_total` / `streak_days` / `zero_mistake`（`min_level` 映射 `LEVEL_CELLS` 12/20/25/36/49/64）/ `level_clear`（`pack_number:<level>`）/ `pack_clear`（`packTotals[pack] > 0` 且全部 `packId:*` 有记录）/ `disturb_clear`（默认 `min_profile=medium`，要求本次开启干扰且档位 rank ≥ 阈值）。 |
| `core/RestReminder.kt` | `tick(nowMs, active): Boolean` 仅在 `active` 期间累计，非活跃断链不补扣，单次间隔钳制 2000ms，达到阈值只触发一次；`reset()` 清零并允许下一轮重新计时；对外暴露 `elapsedSec`。 |
| `utils` 音效资源 | `tools/gen_sounds.py` 合成 9 个 ogg 到 `assets/sound/`：`click_ok`/`click_error`/`countdown_tick`/`game_start`/`game_end`/`star_1`/`star_2`/`star_3`/`shell_pass`（约 4–7KB）；`GameViewModel.dispatchFeedback` 补 PREVIEW_START→GAME_START、FINISH→GAME_END + 按星数 STAR_3/2/1；`tick()` 检测炮弹上一帧有、本帧无且仍 PLAYING 且音效/干扰开启时播 SHELL_PASS。 |
| 成就图标资源 | `tools/gen_icons.py`（3× 超采样光栅化 + zlib PNG，零第三方依赖）生成 `assets/ui/icon/ach_*.png` 6 张 96×96 RGBA：`first` 靶心、`zero` 对勾、`hell` 星芒、`streak7` 七点环+星、`g9` 叠书、`ai` 节点网络。 |
| `ui/ThemesScreen.kt` | `ScreenHeader`（「主题皮肤」「返回设置」、副标题「共 N 套 · 已解锁 M 套」）；每套一张 `OrganicCard(id="theme-${id}")`：左侧 4 色 swatch（`parseHexColor`），中间名称，右侧「使用中 / 点击使用 / 已锁定」；锁定卡显示「未解锁 · ${unlockHint}」且 `onClick = null`；切换调用 `vm.setTheme(option.id)`；底部说明主题色值来自 `theme_config.json`。 |
| `ui/AchievementsScreen.kt` | `ScreenHeader`（「成就」「返回首页」、副标题「已解锁 N / M 枚徽章」）；每项 `OrganicCard(id="achievement-${id}")` + `AchievementIcon`（从 assets 读 PNG 转 `ImageBitmap`；未解锁 alpha 0.45 并置灰饱和度 0；读取失败回退文字「徽」），显示 `unlockedAt 达成` 或「未达成」；底部说明条件来自 `achievement_config.json`。 |
| `ui/GameViewModel.kt` | 构造新增 `restOverrideSec: Int? = null`；新增 `theme: StateFlow<ThemeDef>`、`newAchievements: StateFlow<List<AchievementDef>>`、`restReminder: StateFlow<String?>`、`setTheme(themeId): Boolean`、`syncTheme(profile)`（变化时打 `FC_THEME id=…`）、`dismissRestReminder()`；`restReminderText` 取 `ui_config.texts.rest_reminder`，阈值取 `restOverrideSec ?: app_config.rest_reminder_min × 60`；`restTracker.reset()` 在 `applyStarted` 与 `backToIdle` 调用；`tick()` 以快照是否处于 PREVIEW/COUNTDOWN/PLAYING 计算 `active`；`saveResultIfNeeded` 结算后写入新解锁主题到 `unlocked_themes`（`FC_THEME_UNLOCK ids=…`）并调用 `AchievementEvaluator.evaluate` 写 `achievements[id]=today`（`FC_ACH unlock=…`）；debug 新增 `FC_START` / `FC_RESTART` / `FC_IDLE` / `FC_REST` 日志。 |
| `ui/GameHostScreen.kt` | 收集 `restReminder`；`when(nav.current)` 增加 `Themes` / `Achievements` 两页；`DisturbLayer` 之后渲染 `RestReminderOverlay`（顶层覆盖，点「知道了」→ `vm.dismissRestReminder()`）。 |
| `ui/ActiveGameScreen.kt` | `ResultOverlay` 读取 `vm.newAchievements`，在提示下方显示「新成就：…」；文件末尾新增 `RestReminderOverlay`（`rest-panel` / `rest-ok-btn`，标题「休息一下」、消息、主按钮「知道了」）。 |
| `ui/HomeScreen.kt` | 第二行入口改为三个等宽按钮：`home-records`「记录」/ `home-achievements`「成就」/ `home-settings`「设置」。 |
| `ui/SettingsScreen.kt` | 「关于」之前新增「外观」分区与 `setting-theme` 卡（「主题皮肤」「当前：X · 共 8 套」「›」），点击 `vm.navigateTo(AppScreen.Themes)`。 |
| `ui/ProfilePresentation.kt` | 新增 `AchievementView(id,name,desc,icon,unlockedAt)`、`achievementViews(profile, defs)`、`unlockedAchievementCount(profile, defs)`。 |
| `ui/MainActivity.kt` | `setContent` 内 `val theme by vm.theme.collectAsState()`、`val palette = remember(theme.id) { UiPalette.fromTheme(theme, vm.disturbColors) }`；debug 包读取 `intent` 额外参数 `fc_rest_sec`（`EXTRA_REST_SEC`，>0 才生效）传入 `restOverrideSec`。 |
| `tools/validate_content.py` | 新增 `REQUIRED_SOUNDS`（9 个 ogg 必须存在且 ≥500 bytes）、成就条件白名单与必填字段（`level_clear` 的 `level_id` 必须在档位内、`zero_mistake` 的 `min_level` 在 6 档内、`stars_total/clear_count/streak_days` 需正整数 `value`、`disturb_clear` 的 `min_profile` 白名单、`pack_clear` 需 `pack_id`）、成就图标必须存在且 `_png_size` ≥32×32（拒绝占位图）。 |
| `tools/test_validator.py` | 新增 3 项（占位图报错、坏条件报错、缺失音效报错），共 10 项。 |
| `tools/e2e_mumu.py` | 见 17.3。 |

### 17.2 关键决策

1. **`ThemeCatalog` 放在 `theme` 层而非 `core`**：主题只服务 UI 展示且要读 `Profile`，放 `theme` 避免 `core` 反向依赖 `data`；解析与解锁判断仍为纯 Kotlin，JVM 可测。
2. **「解锁」是持久化 + 条件双轨**：星数达标时结算即把主题 id 写入 `unlocked_themes`（以后星数变化不会回锁），`isUnlocked` 同时接受存档命中与条件即时满足，保证旧档或测试直接构造 `Profile` 也能解锁。
3. **主题解析兜底链**：存档里的 `settings.theme` 可能指向未解锁或已删除的 id，`resolve` 依次回退默认主题 → 首个已解锁 → 首个主题 → 内置 `FALLBACK`，保证任何时候都有可用色板。
4. **成就求值放在结算写档同一事务**：`saveResultIfNeeded` 先合并记录/打卡，再评估主题解锁与成就，最后只 `store.save` 一次，避免出现「记录写了、成就没写」的半成品存档；`packTotals` 启动时由内容仓库一次算好（生成包 = 档位数，静态包 = 题数），`pack_clear` 不依赖额外的目录扫描。
5. **音效、图标全部脚本生成并入库**：音效与成就图标不是手绘/外部素材，`gen_sounds.py` / `gen_icons.py` 保证可重现、零第三方依赖；校验器校验「文件存在 + 体积/尺寸下限」，防止占位空文件混入。
6. **休息提醒是纯状态机 + 倒计时驱动**：不引入新的定时器/通知，挂在既有 50ms `tick()` 上；只在活跃阶段计时、非活跃断链，去掉「切后台回来补扣」的歧义；`fc_rest_sec` 只影响 debug 构建，E2E 不用真等 5 分钟，也不污染正式行为。
7. **`backToIdle` 必须同时复位引擎**：对局退出是「快照 + 引擎」两处状态，之前只改快照导致残留 tick 写回旧对局（详见 17.5）。修复后 `Engine.reset()` 是唯一退出语义，`vm.tick()` 在 IDLE 时直接早退作为第二道防线。

### 17.3 校验器与 E2E 扩展

- `validate_content.py`：`check_achievements(achievement_cfg, difficulty)` 增强条件校验；新增 `_png_size(path)`（读 PNG IHDR 宽高，非 PNG 或无 IHDR 视为无效）与 `check_sounds()`；`run()` 汇总输出保持「JSON 41 个，序列 5 条；错误 0，警告 7」。
- `e2e_mumu.py --flow full`（14 项断言）：
  - 首页断言「成就」入口并截图 `p7_home.png`。
  - 设置页切到自动方向后进入主题页（`tap_and_expect("主题皮肤", "共 8 套 · 已解锁 3 套")`，`p7_themes.png`）：滑动收集直到出现「森林」，断言「水墨国风」「未解锁 · 累计 10 星解锁」「未解锁 · 累计 80 星解锁」（`p7_themes_bottom.png`）；点锁定「水墨国风」后存档仍为 `warm_terracotta`；点「护眼深色」→ `wait_profile(theme==default_dark)` + `wait_log_contains("FC_THEME id=default_dark")` + `p7_theme_dark.png`；点「暖陶手作」切回并出现 `FC_THEME id=warm_terracotta`；返回设置。
  - 热身通关后断言 `FC_ACH unlock=first_clear`、`achievements["first_clear"] == checkin.last_date`、结算浮层文案「新成就：初次专注」。
  - 记录页之后进入成就页（`tap_and_expect("成就", "已解锁 1 / 6 枚徽章")`）：断言「初次专注」「完成第一局训练」、达成日期前缀「20」、「未达成」，截图 `p7_achievements.png`。
  - 第 9 步后新增休息提醒：`force-stop` → `am start -n ACTIVITY --ei fc_rest_sec 5` → 进热身 → 16s 内出现「休息一下」与「已经练了 5 分钟，休息一下眼睛吧」+ `FC_REST` 日志 → 截图 `p7_rest.png` → 点「知道了」断言浮层消失 → 等 2.6s 断言 `debug_log().count("FC_REST") == 1` → 点「退出」回到包详情 → 重进热身等 2.2s 断言无新 `FC_REST` → 退出回选包 → 返回首页。
  - 收尾文案改「P7 全流程通过」。

### 17.4 实测

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 5 条、0 错误、7 警告（与 P5 一致）；校验器 `unittest` **10 项全绿** |
| JVM JUnit | **150 项全绿**（31 个测试类；P7 新增 33 项：`ThemeCatalogTest` 9、`AchievementEvaluatorTest` 12、`RestReminderTest` 6、`AchievementPresentationTest` 3、`AppNavigatorTest` +1、`GameEngineTest` +2） |
| 全量脚本 | `bash tools/run_all_checks.sh` → `ALL CHECKS PASSED` |
| Gradle | `BUILD SUCCESSFUL`（3m18s，含单测），Kotlin 编译 0 警告，APK **15,858,410 bytes** |
| MuMu 全流程 E2E | `--flow full` 通过，14 项断言 PASS（含收尾汇总 15 行 `[PASS]`，历时 19m44s）；主题页 8 套/已解锁 3 套、`FC_THEME id=default_dark`、`FC_ACH unlock=first_clear`、成就页 1/6、休息提醒 `FC_REST` 一次且退出清零、重启保档一致、无 FATAL |
| MuMu 单局回归 | `--flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` 冷启动通过（4m22s） |
| 截图 | `tools/p7_home.png`、`p7_themes.png`、`p7_themes_bottom.png`、`p7_theme_dark.png`、`p7_achievements.png`、`p7_rest.png`（均 ViewImage 抽检：主题页 8 张有机卡与 4 色 swatch、锁定态文案、深色主题全局换色、成就徽章解锁/置灰对比、休息浮层半透明遮罩均正常） |

### 17.5 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 休息提醒 E2E 在点「退出」后失败：`FC_IDLE` 已打出，但 5.0s 后又出现 `FC_REST sec=5.0 triggered`、界面回到「热身 3×4 / 用时 274s」，且没有新的 `FC_START` | `backToIdle()` 只把 `_snapshot` 设为 IDLE，`GameEngine` 内部 `phase/level` 仍是 PLAYING；`GameHostScreen` 的 50ms tick 协程在 phase 变更取消前再跑一次 `vm.tick()`，`engine.tick()` 把残留 PLAYING 快照写回 `_snapshot`，对局「回弹」并重新累计休息计时 | `GameEngine.reset()` 清档位/棋盘/计时/最后事件回到 IDLE；`tick()` 在 IDLE 或 level 为空时早退；`vm.backToIdle()` 改调 `engine.reset()`；`vm.tick()` 快照已 IDLE 时直接 return；补 2 条 `GameEngineTest` |
| `ThemeCatalogTest` 断言 `unlock["value"] == 10` 失败 | `MiniJson` 把数字统一解析为 `Double` | 改为 `(ink.unlock["value"] as Number).toInt()` |
| `AchievementEvaluatorTest` 编译失败 | 调用 `evaluate` 时多传了一个 `"2026-12-30"` 参数 | 删除该实参（日期由 `evaluate` 内部取当天） |
| 调试脚本复用已启动模拟器时 `ensure_emulator` 报启动超时 | 复现阶段 `player_state` 非 `start_finished` 而 adb 已就绪，脚本只等 `start_finished` | 调试时直接复用已启动模拟器并 `adb connect`；正式脚本逻辑未改 |
| Bash 调 adb 时 `/sdcard/...` 被 Git Bash 改写成 `C:/.../sdcard` | MSYS 路径自动转换 | 手动调试加 `MSYS_NO_PATHCONV=1`；Python 脚本内调用无此问题 |

### 17.6 已知边界（P7）

1. 主题切换已实现 8 套并落盘，但 E2E 只实测 3 套免费主题的切换与 2 套锁定主题不可点；5 套星数解锁（10/20/40/60/80★）仅由 `ThemeCatalogTest` 单测覆盖，未逐一做 UI 截图与对比度回归。
2. 成就 6 项条件求值由 12 条单测覆盖全部类型；E2E 只实测「初次专注」，其余成就需打通对应关卡（如地狱 8×8、连续打卡 7 天、九年级/ AI 包全通）才能触发，无捷径参数。
3. 音效仅验证资源存在、体积下限与代码调用路径；MuMu 模拟器静音环境无法验证实际听感与音量平衡，`gen_sounds.py` 依赖系统 ffmpeg 的 libvorbis 编码器（未安装时脚本报错退出）。
4. 休息提醒只在应用内对局活跃期计时（预览/倒数/对局），不注册系统通知、不后台计时；「5 分钟」为 `app_config.rest_reminder_min` 默认值，未提供设置页调节入口；E2E 通过 debug 额外参数 `fc_rest_sec` 缩短等待。
5. 成就图标为脚本生成的美术占位级图形，满足 96×96 与校验器 ≥32×32 的下限；正式美术与 `icon_lib`、图标序列题渲染一并留待 P8。
6. 主题切换即时生效但切换瞬间正在进行的对局仍会重建配色（棋盘进度保留），未单独验证横屏/结算浮层状态下切换主题的逐像素效果。
7. `themes_bottom.png` 与 `themes.png` 内容一致：MuMu 1220×2664 屏一屏可容纳全部 8 张主题卡，脚本的「滑动收集」未发生滚动，属正常现象而非截图失败。

## 18. P8 实现补充：内容包接入（题库 + icon_lib + 图标渲染 + 包解锁）（2026-12-31）

### 18.1 落地清单

| 文件 / 资源 | 实现 |
| --- | --- |
| `assets/content_packs/pack_english/sequences.json` | 10 道英语短句排序题（`en_daily_routine_001` My Morning、`en_school_library_001`、`en_weekend_park_001`、`en_seasons_order_001` Four Seasons、`en_healthy_habits_001`、`en_asking_way_001`、`en_protect_earth_001`、`en_story_book_001`、`en_dream_job_001`、`en_mid_autumn_001`），每题 4 项，`skin_tag warm_terracotta`。 |
| `assets/content_packs/pack_science_primary/sequences.json` | 8 道小学科学顺序题：青蛙生命周期 6 项、蝴蝶生命周期 4 项、植物生长 5 项、草地食物链 4 项、海洋食物链 5 项、家蚕生命周期 5 项、鸡蛋孵化 4 项、水循环 5 项，`skin_tag forest`。 |
| `assets/content_packs/pack_grade7/sequences.json` | 保留 `bio7_microscope_001`（5 项），新增 `bio7_slide_make_001`、`bio7_seed_germ_001`、`geo7_map_reading_001`、`geo7_contour_reading_001`、`his7_qin_unify_001`（6 项）、`his7_silkroad_route_001`、`pol7_conflict_solve_001`，共 8 题。 |
| `assets/content_packs/pack_grade8/sequences.json` | 8 题：`phy8_plane_mirror_001`、`phy8_convex_lens_001`、`phy8_boil_water_001`、`phy8_density_measure_001`、`bio8_leaf_starch_001`（6 项）、`his8_long_march_001`（6 项）、`his8_reform_open_001`、`his8_xinhai_revolution_001`。 |
| `assets/content_packs/pack_grade9/sequences.json` | 保留 `chem9_oxygen_prepare_001`（7 项），新增 `chem9_co2_prepare_001`、`chem9_solution_prepare_001`、`chem9_iron_smelt_001`、`chem9_water_electro_001`、`chem9_neutralize_001`、`phy9_ohm_law_001`（6 项）、`phy9_power_measure_001`、`math9_quadratic_001`、`his9_modern_events_001`，共 10 题。 |
| `assets/content_packs/pack_ai/sequences.json` | 20 道 AI 通识题，知识点取自 `llm-radar/core/knowledge.py` 的 15 个方向（每方向至少 1 题，rag / tuning / knowledge / agent / eval 各 2 题），题干为知识流程顺序（4–6 项），`source` 标注 `llm-radar 知识点：<node ids>`，`tags` 为「AI 通识」+ 方向 `domain_label`，`skin_tag tech`。id 从 `ai_fund_llm_pipeline_001` 到 `ai_eval_hallucination_001`（含 `ai_rag_pipeline_001` RAG 全流程、`ai_rag_rerank_001`、`ai_tune_lora_001`、`ai_stab_incident_001`、`ai_agent_loop_001` 等）。 |
| `assets/content_packs/pack_icon_seq/sequences.json` | 4 道图标序列题（`item_type: "image"`，每项 `{"text": 中文名, "image": "icon_lib/<group>/<file>.png"}`）：`icon_life_plant_001` 植物生长顺序（5 项）、`icon_life_butterfly_001` 蝴蝶的一生（4 项）、`icon_nature_water_001` 水循环顺序（5 项）、`icon_space_moon_001` 月相变化顺序（4 项），`skin_tag warm_terracotta`。 |
| `assets/icon_lib/` + `tools/gen_icon_lib.py` | 新增脚本（复用 `gen_icons.py` 的 Canvas 与形状函数：circle/ellipse/ring/round_seg/round_rect/polygon/union/minus/not_/badge，3× 超采样光栅化 + zlib PNG）生成 27 个 96×96 RGBA 图标到 `assets/icon_lib/<group>/<name>.png`，并写 `icon_lib/index.json`（`version/groups[group_id,group_name,icons[id,name,file]]`）：life 9（seed/sprout/seedling/flower/fruit/egg/caterpillar/pupa/butterfly）、nature 6（sun/cloud/rain/river/sea/tree）、space 6（moon_new/moon_first/moon_full/moon_last/earth/rocket）、lab 6（beaker/flask/microscope/magnet/battery/thermometer）；图标 id 形如 `life_seed`。 |
| `core/UnlockEvaluator.kt` | 新增 `isPackUnlocked(packId, rule, profile) = packId in profile.unlockedPacks \|\| isUnlocked(rule, profile)`。 |
| `ui/GameViewModel.kt` | 构造新增 `debugUnlockPacks: List<String> = emptyList()`；`init` 中 `BuildConfig.DEBUG` 且非空时合并进 `unlocked_packs` 并 `store.save`，打 `FC_PACK_UNLOCK debug=…`；`isPackUnlocked` 改调 `UnlockEvaluator.isPackUnlocked`；`saveResultIfNeeded` 在主题/成就之后把本次新满足条件的包写入 `unlocked_packs`（只增不减）并打 `FC_PACK_UNLOCK ids=…`，与记录、打卡、成就同一次 `store.save`。 |
| `ui/MainActivity.kt` | debug 包读取 `intent` 字符串参数 `fc_unlock_packs`（逗号分隔，`EXTRA_UNLOCK_PACKS`）转 `List<String>` 传入 `GameViewModel`。 |
| `ui/ActiveGameScreen.kt` | 新增 `rememberAssetBitmap(path)`（`context.assets.open(path)` → `BitmapFactory.decodeStream` → `asImageBitmap`，`runCatching` 失败返回 null）；预览条：`targetSequence` 全部带 `imagePath` 时逐项显示 28dp 图标 + `→`（否则回退文本横幅）；`OrganicBoardCard` 新增 `imagePath` 参数，有图标时 Column 布局（图标边长 `sizeDp*0.40`，标签字号 `(sizeDp*0.14).coerceIn(11f, 15f)`、`maxLines=2`），无图标时保持原 Text 居中；调用处传 `imagePath = card.imagePath`。 |
| `tools/validate_content.py` | 静态包空题库从告警升级为错误；`check_sequences` 新增：每项 `image` 文件必须存在且为 ≥32×32 的真实 PNG、`item_type=image` 要求每项带 image、`mixed` 至少一项带 image、未知 `item_type` 报错；`check_particles`（icon_lib）新增：图标库为空报错、每个图标文件存在且 PNG ≥32×32、名称不重复。 |
| `tools/test_validator.py` | 新增 5 项：空静态包报错、icon_lib 缺文件、icon_lib 占位图、序列 item.image 缺失、image 类型必须带图；`test_positive` 断言 71 序列 0 警告；`test_distractor_pool_warning` 先清空 `icon_lib/index.json`（否则池已有 27 图标不告警）。共 15 项。 |
| `app/src/test/.../content/ContentAssetsTest.kt` | 新增 5 项：正式资产 9 包零 issues 且 icon_lib 27 图标 4 组且文件存在；所有静态包非空且合计 71 题、`pack_ai` 20 题；AI 题覆盖 15 方向且 `source` 以 `llm-radar 知识点` 开头、4..6 项、id 唯一；图标序列每项都有 icon_lib 图片且 `icon_life_plant_001` 轮次 5 目标 / 25 格 / 0 shortfall / 20 张干扰卡全带 imagePath；全部 71 题 `SequenceRoundBuilder.build` 0 shortfall、格数 = 目标 + 干扰、文本与 id 唯一。 |
| `UnlockEvaluatorTest.kt` / `ContentRepositoryTest.kt` | `UnlockEvaluatorTest` 新增 1 项（存档命中与规则即时满足都算解锁，共 5 项）；`ContentRepositoryTest` 旧断言「英语包为空」改为断言 10 题首题 `en_daily_routine_001` / `My Morning` 且 `iconLibrary.icons.size == 27`。 |
| `tools/e2e_mumu.py` | 见 18.3。 |

### 18.2 关键决策

1. **AI 通识题库以 `llm-radar` 知识点为纲**：`llm-radar/core/knowledge.py` 的 `NODES`（83 个节点，其中 68 个真实节点按 15 个方向组织，含 `PREREQS` 前置关系）与 `domain_label` 直接作为出题蓝图——每个方向至少 1 道「按流程顺序点击」的题，每道题 `source` 记录所用 node id，`tags` 带「AI 通识」与方向中文名；单测 `ContentAssetsTest` 强制校验 15 方向全覆盖，后续加题不会漏方向。
2. **题量由干扰卡池预算反推**：按 `text_mapping`，5 项及以下走 25 格、6 项走 36 格、8 项走 49 格（需 41 张干扰卡）。为保证每包 0 告警，各包定为 4–10 题、单题 4–6 项，避免 8 项题在小题量包里抽不满干扰卡。
3. **图标题复用文本题管线**：`item.image` 只增加展示字段，`item.text` 仍是唯一标签与去重依据；`icon_lib` 同时作为文本题干扰卡的第三优先级来源，`DistractorPicker` 给出的图标卡带 `imagePath="icon_lib/<file>"`，`SequenceRoundBuilder` 透传到 `CardItem.imagePath`，所以图标序列题与文本题的干扰卡可以同屏混排且都能渲染图标。
4. **包解锁与主题解锁同构（双轨持久化）**：星数达标时结算即把包 id 写入 `unlocked_packs`（以后不会回锁），`isPackUnlocked` 同时接受存档命中与规则即时满足，旧档或单测构造的 `Profile` 都能正确解锁；`fc_unlock_packs` 仅在 debug 构建生效，避免跳过正式解锁条件。
5. **资源路径容错**：`rememberAssetBitmap` 对不存在/损坏的图片返回 null，图标卡回退为居中文字、预览条回退为文本横幅，不因单个坏图标崩溃；校验器在构建前拦截缺图/占位图。
6. **空静态题库升级为错误**：P7 时锁定的 5 个包显示「题库准备中」，P8 填满后校验器把空题库判错，防止以后回退成空壳包。

### 18.3 校验器与 E2E 扩展

- `validate_content.py`：`check_sequences` 支持 `item_type` 白名单与 `item.image` 校验；`check_particles` 扩展到 `icon_lib/index.json` 的文件存在性、唯一名称、PNG ≥32×32；空静态题库报错。全量输出：JSON 41 个、序列 71 条、错误 0、警告 0。
- `test_validator.py`：15 项（P1 6 + P5 1 + P7 3 + P8 5）。
- `e2e_mumu.py --flow full` 新增 / 调整：
  - 选包页断言：仍列出 9 个内容包、锁定包显示 15★/30★/45★/60★ 条件、**不再出现「题库准备中」**、文案「已解锁 4 / 9 个内容包」。
  - 9c-英语：选包页进「英语」→ `共 10 道题`、`My Morning`（`p8_pack_english.png`）→ 开局 4 张目标卡（`p8_english_board.png`）→ 按序点完 `type=FINISH` → 「完成！」→ `play_count +1` → 返回选包。
  - 9c-图标序列：「图标序列」→ `共 4 道题`、`植物生长顺序`（`p8_pack_icon.png`）→ 5 张图标目标卡（`p8_icon_board.png`）→ 通关写档；若当前总星数 ≥15 则断言 `pack_science_primary in unlocked_packs`。
  - 9c-AI 通识：`force-stop` → `am start -n ACTIVITY --es fc_unlock_packs pack_ai` → 断言 `FC_PACK_UNLOCK debug=pack_ai` 与存档含 `pack_ai` → 按当前星数与 `unlocked_packs` 计算并断言「已解锁 N / 9 个内容包」（`p8_packs_unlocked.png`）→ 进「AI 通识」→ `共 20 道题`、`RAG 全流程`（`p8_ai_detail.png`）→ 5 张目标卡（`p8_ai_board.png`）→ 通关结算（`p8_ai_result.png`）→ 写档 `pack_ai:ai_rag_pipeline_001`。
  - 收尾文案改「P8 全流程通过」。

### 18.4 实测

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 71 条、0 错误、0 警告；校验器 `unittest` **15 项全绿** |
| JVM JUnit | **156 项全绿**（32 个测试类；P8 新增 6 项：`ContentAssetsTest` 5、`UnlockEvaluatorTest` 1） |
| 全量脚本 | `bash tools/run_all_checks.sh` → `ALL CHECKS PASSED` |
| Gradle | `BUILD SUCCESSFUL`，Kotlin 编译 0 警告，APK **15,873,608 bytes** |
| MuMu 全流程 E2E | `--flow full` 通过，**17 项断言 PASS**（含收尾汇总 18 行 `[PASS]`，历时 14m16s）：选包页 9 包全部列出、无「题库准备中」、已解锁 4/9 → 英语 10 题 `My Morning` 4 目标通关写档 → 图标序列 4 题 `植物生长顺序` 5 图标目标卡通关写档 → `--es fc_unlock_packs pack_ai` 后选包页「已解锁 5 / 9 个内容包」→ AI 通识 20 题 `RAG 全流程` 5 目标通关写档（5.3s / 0 失误 / 3★）→ 重启保档一致、无 FATAL |
| MuMu 单局回归 | `--flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` 冷启动通过（2m08s）：关干扰零粒子、恢复后 12 格 3★/0 失误写档、再来一局不误写、重启保档一致 |
| 截图 | `tools/p8_pack_english.png`、`p8_english_board.png`、`p8_pack_icon.png`、`p8_icon_board.png`、`p8_packs_unlocked.png`、`p8_ai_detail.png`、`p8_ai_board.png`、`p8_ai_result.png`（均 ViewImage 抽检：图标序列 5×5 棋盘 25 张卡全部带 96×96 图标+中文标签、图标干扰卡（烧瓶/电池/显微镜/磁铁/温度计等）正常渲染；英语 12 格短句；AI 棋盘 5×5 文本流程卡；AI 结算 3★ 与提示；选包页已解锁 5/9 与 15/30/45/60★ 锁定条件均正常） |

### 18.5 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| `ContentAssetsTest`「所有静态包非空且合计 71 道题」失败 | 误断言每包 ≥4 题，而语文包只有 3 首古诗 | 改为 `isNotEmpty()`，题量总数单独断言 71 |
| `ContentRepositoryTest` 失败：断言 `pack_english` 为空 | P8 已填入 10 道英语题 | 改为断言 10 题首题 `en_daily_routine_001` / `My Morning`，并加 `iconLibrary.icons.size == 27` |
| `icon_river.png` 出现白边与方形边框 | 初版在 `badge` 圆角矩形外直接画多边形，越出遮罩 | 改为在 `badge` mask 内绘制后单独重生成 `river.png`，ViewImage 抽检 27 图标总览通过 |
| `test_distractor_pool_warning` 不再告警 | 干扰池增加了 icon_lib 的 27 个名称，占位题池已足够 | 该测试先清空 `icon_lib/index.json` 再断言告警 |
| P8 全流程 E2E 休息提醒步骤偶发「未出现预期文案: 休息一下」 | 对局中 50ms tick 让 `uiautomator dump` 每次要等约 10s 空闲超时，`expect_text(timeout=16)` 只够 1–2 次 dump，模拟器变慢时漏采到浮层（日志里 `FC_REST triggered` 实际已打出） | 先 `wait_log_contains("FC_REST", timeout=16)` 确认触发，再 `expect_text("休息一下", timeout=40)`、`expect_text("已经练了 5 分钟，休息一下眼睛吧", timeout=20)` |
| P8 全流程 E2E 图标序列对局点了目标卡却无 `type=FINISH` | 9b 休息提醒用 `--ei fc_rest_sec 5` 启动，阈值随进程保留；9c 的对局超过 5 秒就弹「休息一下」浮层挡住后续点击（英语 4 项在 5 秒内点完侥幸通过，图标 5 项被挡） | 9c 开头 `force-stop` 后不带参数重启，回到默认 5 分钟阈值 |

### 18.6 已知边界（P8）

1. AI 通识 20 题取自 `llm-radar` 15 个方向的关键流程（共 4–6 项/题），未覆盖 `NODES` 中全部 68 个真实节点；知识点映射靠人工摘取，未做与 `llm-radar` 题目的自动同步。
2. `icon_lib` 27 个图标与 4 道图标序列题均为 `gen_icon_lib.py` 生成的极简扁平图形（96×96），美术精度有限；图标序列题仅 4 道。
3. 包解锁自动落盘（`FC_PACK_UNLOCK ids=…`）E2E 只在星数达标时断言；AI 通识包在 E2E 中通过 debug `--es fc_unlock_packs pack_ai` 预置解锁，未实际打满 30★；`fc_unlock_packs` 仅 debug 构建生效。
4. 图标渲染仅在 MuMu 1220×2664 竖屏下截图抽检（图标序列棋盘、AI 棋盘），未对低分辨率、横屏、深色主题逐项回归对比度。
5. 干扰卡随机抽取的分布未逐包统计；校验器只保证池容量足够（0 告警）与名称/路径合法。
6. 题库随 APK 资源打包，不支持远程热更新（沿用 v1.0 边界）。

## 19. P9 实现补充：性能优化 + 全量回归 + 发版产物（2026-12-31）

### 19.1 落地清单

| 文件 | 改动 |
| --- | --- |
| `ui/GameHostScreen.kt` | 对局 tick 从 `LaunchedEffect` 内 `delay(50)`（20Hz）改为 `withFrameNanos { }` 帧驱动（约 60Hz，`LaunchedEffect(phase)` 仅在 PREVIEW/COUNTDOWN/PLAYING 循环）；宿主只订阅低频状态：`snapshot.map { it.phase }.distinctUntilChanged()` 与 `snapshot.map { it.levelId }.distinctUntilChanged()` 经 `collectAsState(initial = …)`；拆出 `GameBackdrop`（只取 `disturbFrame.shake`）与 `DisturbOverlay`（独立订阅 `disturbFrame`），`ActiveGameScreen` 自行订阅完整快照。 |
| `ui/ActiveGameScreen.kt` | 新增 `@Immutable BoardUi(board, rows, cols, occupied, hintTargetId, playing, cellDp, gapDp, boardWidthDp)`，用 `remember(board, rows, cols, occupiedCellIds, hintTargetId, phase, layout.cellDp, layout.gapDp, layout.boardWidthDp)` 复用后传给 `BoardGrid`（整棵棋盘可跳过）；`GameHeader` 入参改为稳定值（`elapsedInt`、`errors`、`hintsLeft`、`progressDone/Total`、`playing`）；`@Stable BoardCallbacks(onCardClick, onCardPositioned)` 整局复用，卡片不再每帧新建 lambda 列表；chip 回调用 `remember(vm)` 固定。 |
| `ui/OrganicShapes.kt` | `organicShape(id, warpRatio)` 加 `ConcurrentHashMap<String, Shape>` 缓存（key `"$id@$warpRatio"`），避免每次重组重新构造 `GenericShape`。 |
| `ui/UiPalette.kt` | 加 `@Immutable` 注解，允许 Compose 跳过使用调色板的组合。 |
| `ui/DisturbLayer.kt` / `ui/WarmBackdrop.kt` | Canvas 加 `.graphicsLayer()`，把粒子/背景绘制隔离到独立硬件层，不随棋盘重组重绘。 |
| `ui/GameViewModel.kt` | 干扰调试日志节流 `% 10` → `% DISTURB_LOG_EVERY_TICKS`（`30`，帧驱动约 0.5s 一条）；`tick()` 仍每帧调用 `restTracker.tick` 与 `computeDisturb`，其余逻辑不变。 |
| `tools/perf_gfxinfo.py`（新增） | 零依赖帧率采集：复用 `e2e_mumu.py`（`ensure_emulator/adb/expect_text/tap_and_expect/wait_board/dump_tree/parse_nodes`）→ 安装并清数据 → 设置页选特效档位 → 进数字冲锋关卡 → 等预览结束 → `dumpsys gfxinfo <pkg> reset` → 按序点击最多 `count-2` 张保持 PLAYING → `dumpsys gfxinfo <pkg> framestats` → 解析 `---PROFILEDATA---` CSV 输出 `frames/wall_fps/vsync_fps/janky/frame_ms p50/p90/p99/max/gfx_ms/missed_vsync/slow_ui/slow_draw`；`--apk debug|release --level warmup..hell --quality low|mid|high --duration --interval --keep-emulator --json`。release 包无 `FC_BOARD`，用 `_release_cells`（uiautomator 数字文本坐标）。 |
| `tools/test_perf.py`（新增） | `parse_framestats` 6 项单元测试（60fps 节奏、20fps、仅 summary 无 profile、未完成帧忽略、单帧 fps=0、垃圾输入抛 `ValueError`）。 |
| `tools/e2e_mumu.py` | 新增 `install_apk()`（校验 `Success` 且无 `Failure`，签名冲突 `INSTALL_FAILED_UPDATE_INCOMPATIBLE` 时卸载重装）；`--flow release` + `_launch_release()`（安装后 `dumpsys package` 断言无 `DEBUGGABLE`）+ `_release_digits()`（uiautomator 取数字卡中心坐标）+ `flow_release` 七步：首页 → 设置/主题页 → 记录页空态 → 忽略 `--es fc_unlock_packs` 且选包 9 包/已解锁 4/9/锁定包不可进 → 数字热身 12 格按序点完（`完成！/再来一局/新成就：初次专注`）→ 首页最近训练/统计 → 重启保档 + 无 FATAL + 全程无 `FC_` 日志。 |
| `app/build.gradle.kts` | release 开启 `isMinifyEnabled = true` + `isShrinkResources = true`（`proguard-android-optimize.txt` + `proguard-rules.pro`）；`signingConfigs` 用环境变量 `FC_KEYSTORE_FILE / FC_KEYSTORE_PASSWORD / FC_KEY_ALIAS / FC_KEY_PASSWORD`（或 `-P fc.keystore.file` 等属性）在 Gradle 内完成签名，未提供时回退 debug 签名（禁止分发）。`keystore.properties` 含口令的方案已弃用删除。 |
| `release/focus-charge-release.jks`（新增） | 本地自签 keystore（alias `focuscharge`，RSA 2048，有效期 10000 天，DN `CN=FocusCharge, OU=Personal, O=MyHome, L=Local, ST=Local, C=CN`）；口令不入库，构建时环境变量注入。 |
| `dist/focus-charge-1.0.0-release.apk`（新增） | 正式发布产物（`app-release.apk` 副本，1,268,353 bytes）。 |

### 19.2 性能问题与根因

P9 基线（优化前 debug 包，MuMu x86_64 1220×2664，数字冲锋地狱 8×8 = 64 格、高特效、10s 窗口 `dumpsys gfxinfo framestats`）：

| 指标 | 优化前基线 | 门槛 |
| --- | --- | --- |
| frames / 窗口 | 248 / ~9.9s | — |
| wall_fps | **25.1** | ≥ 50 |
| vsync_fps / janky | 25.3 / 242 帧（97.58%） | — |
| frame_ms p50 / p90 / p99 / max | 42.5 / 232.7 / 337.9 / 360.1 | — |
| slow_ui / slow_draw | 132 / 242 | — |

根因：①`GameHostScreen` 直接 `collectAsState(vm.snapshot)`，tick 每 50ms 更新快照 → **整棵页面树每 tick 重组**；②tick 用 `delay(50)` 只有 20Hz，帧驱动与游戏节拍错位；③每帧重组都重建棋盘卡片 lambda、列表与 `GenericShape`；④`UiPalette` 未标 `@Immutable`，使用它的组合无法被跳过；⑤背景/粒子 Canvas 与棋盘在同一层重绘。

### 19.3 优化手段与关键决策

1. **帧驱动 tick**：`withFrameNanos` 跟随 vsync（约 60Hz）调用 `vm.tick()`，既把状态更新对齐到帧节奏，也让逐帧动画（干扰粒子/烟雾）不再靠 50ms 定时器抖动。
2. **订阅分层**：宿主只关心 `phase` 与 `levelId`（`map + distinctUntilChanged`）；对局页自行订阅快照；背景只订阅 `shake`；粒子层独立订阅 `disturbFrame`。快照变化只剩对局页内部可按稳定入参跳过子树。
3. **稳定入参 + 可跳过子树**：`BoardUi`（`@Immutable`）+ `remember` 使棋盘只在棋盘/布局真正变化时更新；`GameHeader` 用 `elapsedInt` 等稳定值；`BoardCallbacks`（`@Stable`）与 chip 回调整局复用，避免每帧新建 lambda 触发重组。
4. **形状缓存与调色板标记**：`organicShape` 按 `id@warpRatio` 缓存；`UiPalette` 标 `@Immutable`。
5. **绘制层隔离**：`DisturbLayer`、`WarmBackdrop` 的 Canvas 加 `graphicsLayer()` 独立硬件层，粒子/背景动画不带动棋盘重绘。
6. **日志节流**：干扰调试日志按 30 帧（约 0.5s）输出一条，避免高频 `Log.d` 与字符串拼接拖慢 debug 测量；release 无 `FC_` 日志。
7. **测量口径**：门槛按 `wall_fps = frames / 窗口秒数`（`dumpsys gfxinfo` 总帧数）判定 ≥50；`vsync_fps` 为帧间隔推导的刷新节奏参考；`janky`、`frame_ms` 分位（IntendedVsync→FrameCompleted）与 `gfx_ms` 分位（Draw+Prepare+Process+Execute）作为辅助。窗口内按序点击 `count-2` 张（留 2 张不点）保持 PLAYING，确保测量覆盖真实对局而非结算停止 tick。

### 19.4 实测

**性能矩阵**（同一 MuMu，数字冲锋地狱 64 格，10s 采样窗口，正式 release 包 vs 最终 debug 包）：

| APK / 特效 | frames | wall_fps | vsync_fps | janky | frame_ms p50 / p90 / p99 / max | gfx_ms p50 / p90 / p99 | missed_vsync / slow_ui / slow_draw |
| --- | --- | --- | --- | --- | --- | --- | --- |
| debug 优化前（高） | 248 | 25.1 | 25.3 | 242（97.58%） | 42.5 / 232.7 / 337.9 / 360.1 | — | — / 132 / 242 |
| debug 最终（高） | 554 | **56.0** | 53.7 | 53（9.57%） | 42.3 / 55.2 / 69.1 / 73.6 | 22 / 34 / 48 | 8 / 21 / 53 |
| **release（高）** | 570 | **58.0** | 55.8 | 33（5.79%） | 24.8 / 46.3 / 57.4 / 61.4 | 19 / 30 / 40 | 2 / 9 / 33 |
| **release（中）** | 573 | **58.4** | 55.3 | 32（5.58%） | 32.0 / 48.2 / 54.8 / 57.7 | 19 / 28 / 44 | 5 / 12 / 32 |
| **release（低）** | 567 | **57.8** | 51.7 | 39（6.88%） | 32.1 / 63.9 / 68.7 / 71.9 | 18 / 32 / 46 | 7 / 15 / 39 |

结论：release 三档特效均 ≥57.8 fps（门槛 ≥50），janky 5.6%–6.9%，p99 ≤ 68.7ms；相较基线 25.1 fps 提升约 2.3 倍；release 比 debug 同场景再快 2 fps 且 p50 低 17.5ms（R8 与脱去调试日志）。

**release 构建与产物校验**：

| 项目 | 结果 |
| --- | --- |
| 构建 | `gradle assembleRelease --no-daemon` → `BUILD SUCCESSFUL`（1m52s）；`app-release.apk` 1,268,353 bytes（debug 16,067,501 bytes，体积降到 7.9%） |
| badging | `package name='com.myhome.focuscharge' versionCode='1' versionName='1.0.0'`，minSdk 26 / targetSdk 34，label 焦点冲锋 |
| assets | config 10 / content_packs 17 / dexopt 2 / icon_lib 28 / particle 5 / sound 9 / theme 8 / ui 6；json/png/ogg 共 83 个（R8 未误删资源） |
| 签名 | `apksigner verify --verbose --print-certs` → `Verifies`，v2 scheme = true；Signer DN `CN=FocusCharge, OU=Personal, O=MyHome, L=Local, ST=Local, C=CN`；证书 SHA-256 `f623bcedd2024fd2591459033ad39465d45dadd7c2165ecf105a33b514f18079` |
| 版本一致 | `python tools/sync_version.py --check` → 版本号一致：1.0.0 |
| 发布产物 | `dist/focus-charge-1.0.0-release.apk`，SHA-256 `25ca4cf297b1890524980985673a7a99bb453d7cea9a28d5f39760226c24db3f` |

**全量回归**（`bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`，58.7s）：

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 71 条、错误 0、警告 0 |
| 校验器 + 性能解析 `unittest` | **21 项全绿**（原 15 + `test_perf.py` 6） |
| 版本/注册表一致性 | 通过 |
| JVM JUnit | **156 项全绿**（32 个测试类，0 失败 0 跳过） |
| Gradle | `BUILD SUCCESSFUL`，Kotlin 编译 0 警告；debug APK 16,067,501 bytes |
| MuMu `--flow release` | **7 行 PASS 全通过**（186.9s）：首页（含「v1.0.0 · 内容包 9 个」）→ 设置/主题页（8 套/已解锁 3 套/使用中）→ 记录页空态 → 选包 9 包/已解锁 4/9/锁定包显示 30★ 且不可进、`--es fc_unlock_packs pack_ai` 被忽略 → 数字热身 12 格通关（`完成！/再来一局/新成就：初次专注`）→ 首页最近训练/3 星/1 局/1 天打卡 → 重启保档 + 无 FATAL + 全程无 `FC_` 日志。截图 `tools/p9_release_*.png`（home / settings / packs / board / result / home_after / records） |
| MuMu `--flow full`（debug 回归） | **17 项断言 PASS**（18 行 `[PASS]`，10m47s）：首页 → 设置三开关/低中高档位/方向自动 → 主题页 8 套/3 已解锁/深色切换落盘/切回暖陶 → 记录空态 → 选包 9 包/锁定 15·30·45·60★/无准备中/4 已解锁 → 热身 12 格暂停继续 3★/0 失误/新成就/再来一局不误写 → 记录刷新 → 成就 1/6 → 静夜思 4+8 干扰卡 → 横屏 `cell=73dp` 续点通关 → 转竖屏 `cell=102dp` → 休息提醒 `fc_rest_sec=5` 弹出/一次/退出清零 → 英语 My Morning → 图标序列植物生长顺序 + 星数达标解锁包落盘 → AI 通识 20 题 RAG 全流程 → 重启存档一致、无 FATAL |
| MuMu `--flow single`（debug 回归） | 通过（124.1s）：`--pack pack_number --level warmup --verify-disturb-off --verify-replay`：关干扰零粒子 → 12 格 3★/0 失误写档 → 再来一局不误写 → 重启保档一致 |

回归结论：性能重构（帧驱动 tick、订阅分层、`BoardUi`/`BoardCallbacks`/`GameHeader`）未引入功能回归——debug 全流程 17 项与单局回归全部通过；release 实跑 7 行 PASS，行为与 debug 一致且 `FC_*` 日志与 `--es fc_*` 调试参数均不生效。

### 19.5 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 优化后首次跑 `perf_gfxinfo.py` 报「未捕获到 hell 的 FC_BOARD」 | `GameHostScreen` 用 `derivedStateOf { vm.snapshot.value.phase }` 监听非 Compose 状态 `StateFlow`，快照更新不会触发 `derivedStateOf` 重算，`phase` 永远 IDLE 不渲染对局（日志只有 `FC_START`） | 改用 `vm.snapshot.map { it.phase }.distinctUntilChanged().collectAsState(initial = …)`；`GameBackdrop` 同样改 `disturbFrame.collectAsState()` 取 `shake` |
| release 首轮测量「53.4 fps」与后两轮 53.5/56.0 可疑地接近 debug | MuMu 的 adb 在签名冲突时会**先打印假的 `Success: streamed …` 再打印 `Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]`**，`install -r` 实际失败、设备上仍是 debug 包 | `install_apk()` 先判定 `Failure/INSTALL_FAILED` 再认 `Success`，冲突时 `uninstall` 后重装；`_launch_release()` 安装后查 `dumpsys package` 必须无 `DEBUGGABLE`；之后重测得到真 release 58.0/58.4/57.8 fps |
| release E2E 点完 12 张数字卡未出现「完成！」 | `_release_digits()` 在 4s 预览倒计时期间就返回了数字卡（预览也会显示 1..12），随后的 12 次点击落在预览期被忽略 | 进关后先 `time.sleep(5.0)` 等进入 PLAYING 再取数字卡坐标并点击 |
| release E2E `expect_text("最近打卡")` 失败 | 首页打卡行是单个 `Text("连续打卡 X 天 · 最近打卡 YYYY-MM-DD")`，`locate` 只做精确匹配 | 改用 `visible_texts(dump_tree())` 断言存在 `startswith("连续打卡") and "最近打卡" in t`；统计数字改用节点列表计数（`visible_texts` 是集合，`count("1")` 恒 ≤1） |
| release 无法 `run-as` 读存档、无 `FC_*` 日志 | release 不可调试且所有调试日志受 `BuildConfig.DEBUG` 门禁 | `--flow release` 全部断言改走 uiautomator 文案与界面（选包已解锁数、锁定包不可进、数字卡坐标、完成浮层、首页最近训练/统计、记录页），并用「`--es fc_unlock_packs` 后仍是 4/9」验证 debug 参数在 release 无效 |
| `keystore.properties` 含口令导致编辑器多次敏感审批超时 | 文件内明文口令触发敏感内容拦截 | 删除该文件，改由环境变量在构建命令中注入；文档不记录口令 |
| Gradle 构建 release 无额外 ProGuard 规则也通过 | 项目零反射（Compose/MiniJson 均无反射）、assets 自动保留 | `proguard-rules.pro` 保持说明性注释，实测 release 冷启动/对局/主题/选包/保存均正常 |

### 19.6 已知边界（P9）

1. 性能数据仅在 MuMu x86_64 1220×2664（宿主 PC 渲染）上采集：地狱 64 格、10s 窗口、每种配置单次采样，`wall_fps` 存在 ±3 帧波动（release 三档 57.8–58.4）；未在真机 arm64 上测，也未测不同关卡/分辨率/横屏的帧率。
2. 热身档（12 格）未计入帧率门槛：其 p50 仅 11.9–12.8ms（约 60Hz 满帧），慢帧集中在冷启动与转场（`uiautomator dump` 自身也会拖慢采集）；`dumpsys gfxinfo` 的 `janky` 5.6%–6.9% 仍主要来自结算/弹层/转场首帧。
3. 未引入 Baseline Profile / Macrobenchmark / R8 full mode / ABI 拆分（release 仍同时含 arm64-v8a 与 x86_64，1.27MB）；冷启动时间未优化、未测量。
4. `release/focus-charge-release.jks` 为本地自签密钥（RSA 2048、10000 天），口令只在构建环境变量中，不进仓库与文档；换机器需携带该 keystore，丢失后无法覆盖升级已装版本；未接 Play App Signing。
5. release E2E（`--flow release`）只覆盖：冷启动首页、设置开关往返、主题页、记录页空态、选包页与 debug 参数无效、数字热身 12 格通关与成就提示、首页统计/最近训练、重启保档、无 FATAL、无 `FC_` 日志；文字题/图标题/旋屏/休息提醒在 release 未逐一实跑（由 debug `--flow full` 覆盖）。
6. 未提供签名环境变量时 release 会回退 debug 签名（仅用于本地验证构建，不可分发）；`dist/` 产物对应上面列出的 SHA-256，重建若改代码需重新记录。
7. `tools/e2e_mumu.py` 的 `--flow full` / `--flow single` 仍只针对 debug 包（依赖 `FC_*` 日志与 `run-as` 读档）；`--flow release` 只针对 release 包。`tools/perf_gfxinfo.py --apk release` 依赖 `app/build/outputs/apk/release/app-release.apk` 存在。
8. 本次只产出 debug + release 两个 APK，未产出 AAB、未上传任何应用商店。

---

## 20. P10 实现补充：应用内在线升级（GitHub Releases 通道）v1.1.1（2026-12-31）

方案 1「自建更新通道」：代码与发布包托管在公开仓库 `https://github.com/rheet-0527/focus-charge`；每个版本的 GitHub Release 同时挂 `version.json`（清单）与 `focus-charge-<ver>-release.apk`。App 固定从 `https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json` 检查更新，下载 APK 校验 `size_bytes` + `sha256`，再经 FileProvider 交给系统安装器覆盖安装（同签名、versionCode 递增、存档保留）。零新增依赖：网络用 `HttpURLConnection`、清单解析用既有 `MiniJson`、哈希用 `MessageDigest`。

### 20.1 落地清单

| 模块 | 文件 | 说明 |
| --- | --- | --- |
| 清单与解析 | `update/UpdateManifest.kt` | `UpdateManifest(versionCode, versionName, apkUrl, sha256, sizeBytes, notes)`；`parse` 中文报错（非对象 / 缺 version_code / version_name 非法 / 缺 apk_url / sha256 非 64 位十六进制 / 缺 size_bytes，sha256 统一小写）；`resolveApkUrl` 把相对 `apk_url` 解析到清单同目录（`.../latest/download/<文件名>`），绝对 http/https 原样使用 |
| 偏好 | `update/UpdatePrefs.kt` | `UpdatePrefsState(lastCheckMs=0, skippedVersionCode=0)` 存 `filesDir/update_state.json`（`MiniJson`，损坏/缺失回退默认） |
| 网络 | `update/UpdateFetcher.kt`、`update/UpdateDownloader.kt` | `HttpUpdateFetcher`：`HttpURLConnection` 自动跟随 302（GitHub `latest/download` → 302 → `release-assets.githubusercontent.com` → 200），`Accept: application/json` + `Cache-Control: no-cache`，非 2xx 抛 `UpdateHttpException(code)`；`HttpUpdateDownloader`：流式 16KB 缓冲写 `File.createTempFile("update-", ".part", dir)` 后 `renameTo`，异常删临时文件再抛 |
| 校验与格式 | `update/Sha256.kt`、`update/UpdateFormat.kt` | 文件 SHA-256；`formatBytes`、`percent` |
| 控制器 | `update/UpdateController.kt` | `StateFlow<UpdateState>`：`Idle / Checking / UpToDate(versionName) / Available(manifest) / Downloading(manifest, downloaded, total) / Ready(manifest, apkPath, needsPermission) / Failed(message, manifest?)`；`checkOnLaunch / checkManual / download / install / onAppResume / cancelDownload / dismiss / retry`；构造可注入 fetcher/downloader/installer/prefs/nowMs/ioDispatcher/logger（JVM 全可测） |
| 安装器 | `update/UpdateInstaller.kt`、`update/AndroidUpdateInstaller.kt` | `FileProvider.getUriForFile(ctx, "$pkg.fileprovider", apk)` + `ACTION_VIEW` + `FLAG_GRANT_READ_URI_PERMISSION or FLAG_ACTIVITY_NEW_TASK`；未授权跳 `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` |
| Android 接入 | `app/src/main/AndroidManifest.xml`、`res/xml/file_paths.xml`、`app/src/debug/AndroidManifest.xml` | 增 `INTERNET`、`REQUEST_INSTALL_PACKAGES` 权限与 `androidx.core.content.FileProvider`（`authorities=${applicationId}.fileprovider`，仅暴露 `<cache-path name="update" path="update/" />`）；debug 单独 `usesCleartextTraffic="true"`（仅 E2E 本机 HTTP 用），release 不合并、只走 HTTPS |
| UI | `ui/UpdateOverlay.kt`、`ui/GameHostScreen.kt`、`ui/SettingsScreen.kt`、`ui/GameViewModel.kt`、`ui/MainActivity.kt` | 仅 `phase == IDLE` 时挂更新浮层（七态文案：发现新版本 vX / 安装包已就绪 / 去开启安装权限 / 立即安装 / 正在下载 N% / 已是最新版本「当前版本 vX，已是最新。」/ 检查更新失败或更新失败 / 知道了·重试·重新检查·取消下载·稍后·关闭）；设置页「关于」卡下新增「检查更新」卡（`updateSummary` 状态副标题）；`MainActivity.onResume()` → `vm.onAppResumed()`；debug `--es fc_update_url <url>` 覆盖清单地址（`BuildConfig.DEBUG` 门禁） |
| 配置 | `assets/config/app_config.json` + `assets/config/schema/app_config.schema.json` | 新增 `update_manifest_url`（可选，`^https://`） |
| 工具链 | `tools/make_update_manifest.py`、`tools/test_update_manifest.py` | 零依赖生成/校验 `version.json`（版本号读 `build.gradle.kts`，`apk_url` 只写文件名，`--check` 忽略 notes 比对 version_code/version_name/apk_url/sha256/size_bytes）；5 项单测；`test_validator.py` +2 项（`update_manifest_url` 必须 https、可选） |
| E2E | `tools/e2e_mumu.py` | `--flow update`（debug：本机 `ThreadingHTTPServer` + `adb reverse`，旧版 1.1.0 debug → 当前源码 9 步）；`--flow upgrade`（release：`dist/focus-charge-1.1.0-release.apk` → GitHub 最新 Release，真实网络）；`--flow release` 增「检查更新 → 已是最新」；新增 `complete_system_install` / `clean_installer_task` / `set_install_permission` / `package_version` / `UpdateServer` |

### 20.2 关键设计

- **清单与 APK 同源**：`version.json` 的 `apk_url` 只写文件名，App 相对清单目录解析，GitHub `releases/latest/download/` 下清单与 APK 由同一次 Release 指向同一个 tag，避免「清单已更新、APK 还是旧版」的错配。
- **检查节流与打扰策略**：静默检查成功后写 `last_check_ms`，`minSilentIntervalMs = 6h` 内再启动直接跳过；静默「已是最新」不改状态、不弹窗；静默失败只在 debug 日志记 `FC_UPDATE check failed`、不打断用户；用户点「稍后」记 `skipped_version_code`，静默不再提示同一版本（手动检查、更高版本不受影响）；手动检查不受节流/跳过限制，总是请求并展示结果（发现新版、已是最新、失败含中文原因）。
- **下载与校验**：缓存路径 `cacheDir/update/update-<versionCode>.apk`；进入 `download` 时若缓存已存在且大小、SHA-256 匹配直接 `Ready`；进度回调节流到 50 步（`percent` 变化才更新状态）；`downloadGeneration` 递增 + 状态双重拦截，取消后旧协程的回调不再改状态；下载完成校验 `size_bytes` 与 `sha256`，不符删文件进 `Failed`（「安装包校验失败（SHA-256 不一致）」），HTTP 错误映射「服务器返回 HTTP N」，网络错误映射中文原因。
- **安装门**：`install()` 先复核文件存在且 SHA-256 仍匹配（「安装包已失效，请重新下载」）；`canRequestPackageInstalls()` 为 false 时打开系统授权页并停在 `Ready(needsPermission=true)` → 浮层按钮「去开启安装权限」；用户返回后 `onAppResumed()` 调 `onAppResume()` 刷新权限，按钮自动变「立即安装」。
- **状态机与日志（仅 debug）**：`check start source=launch|manual`、`check skipped`、`available version=… code=…`、`up_to_date current=… silent=…`、`check failed msg=…`、`download start/failed`、`ready version=… needsPermission=…`、`install need_permission`、`install permission granted`、`install launched version=…`、`download cancelled`、`dismissed`，统一 `Log.d("FocusChargeE2E", "FC_UPDATE …")`，release 受 `BuildConfig.DEBUG` 门禁不输出。
- **版本链**：`1.0.0`（code 1）无更新逻辑，已装 1.0.0 的设备只能手动安装 1.1.0 一次；`1.1.0`（code 2）是首个带在线升级的版本（GitHub Release v1.1.0，`focus-charge-1.1.0-release.apk` 1,286,713 bytes + `version.json` 774 bytes）；`1.1.1`（code 3，本次提交 `1e4fbf1`，tag `v1.1.1`）为在线升级目标版本，相对 1.1.0 应用代码仅版本号变化（清单与 E2E 改动在工具侧）。
- **发版流程**：`sync_version.py` 同步 `app_version` → `gradle assembleRelease`（环境变量注入签名）→ 复制 `dist/focus-charge-<ver>-release.apk` → `python tools/make_update_manifest.py --apk … --notes-file … --out dist/version-<ver>.json` → 创建 GitHub Release 并上传 APK 与**必须命名为 `version.json`** 的清单 → `curl -L .../releases/latest/download/version.json` 自检 302→200。

### 20.3 实测结果

**工具 / 单测**（`bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`，55.0s）：

| 检查 | 结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 71 条、错误 0、警告 0（含 `update_manifest_url` schema 校验） |
| Python `unittest` | **28 项全绿**（`test_validator.py` 17 = 原 15 + `update_manifest_url` 2；`test_perf.py` 6；`test_update_manifest.py` 5） |
| 一致性 | `sync_version --check` → 版本号一致：1.1.1；`sync_registry --check` → 9 个内容包 |
| JVM 单测 | **187 项全绿**（36 个测试类，0 失败 0 跳过）：新增 `UpdateManifestParserTest` 5、`UpdatePrefsTest` 2、`UpdateControllerTest` 18、`HttpUpdateTest` 6（`ServerSocket` 自写 `MiniHttpServer`，覆盖 200/302/404/500、流式下载、.part 清理、SHA-256 已知向量 `abc`） |
| Gradle | `BUILD SUCCESSFUL`，`assembleDebug` 与 `testDebugUnitTest` 通过 |

**debug 全在线升级链路**（`py -3 tools/e2e_mumu.py --flow update --keep-emulator`，250.3s，**9 步 / 10 行 PASS**）：

1. 旧版 v1.1.0（code 2）debug 清数据、dead_url 冷启动、热身 12 格通关写档（`records["pack_number:warmup"]` 存在）
2. 本机更新服务发布 v1.1.1 → 冷启动静默检查弹「发现新版本 v1.1.1」（含说明/大小/立即更新/稍后，日志 `FC_UPDATE available version=1.1.1`）
3. 未授权「安装未知应用」：立即更新 → 下载校验 → `Ready(needsPermission=true)`「安装包已就绪 / 去开启安装权限」→ 跳系统授权页（App 退后台）→ 模拟用户开权限返回 → 变「立即安装」（`FC_UPDATE install permission granted`）
4. 点立即安装 → 系统安装器自动完成升级（`tapped []`）→ `dumpsys package` v1.1.1/code 3 → 冷启动首页「v1.1.1 · 内容包 9 个」→ `records / checkin / recent_runs / achievements / unlocked_packs / unlocked_themes` 与升级前完全一致，无 FATAL
5. 手动检查更新（服务端 v1.9.9）：发现 → 下载 → 授权门往返 → 立即安装 → 稍后关闭（`FC_UPDATE dismissed`）
6. SHA-256 置全 0：显示「更新失败 / 安装包校验失败（SHA-256 不一致）」并清理残留，关闭回设置页
7. 服务端 HTTP 500：「检查更新失败 / 服务器返回 HTTP 500」→ 服务恢复后「重新检查」发现新版本
8. 服务端 v1.1.1：「已是最新版本 / 当前版本 v1.1.1，已是最新。」→ 知道了关闭
9. 稍后 + 6 小时节流：清数据首启弹窗 → 稍后 → 再冷启动不弹（无 `FC_UPDATE available`）且手动检查仍可发现新版本
截图 `tools/p10_update_*.png`（available / ready_permission / ready / upgraded / manual / sha_failed / http500 / uptodate）。

**release 跨版本在线升级**（`--flow upgrade`，181.0s，真实 GitHub 网络 + 系统安装器）：卸包 → 装 `dist/focus-charge-1.1.0-release.apk`（无 `DEBUGGABLE`）→ 清数据冷启动即被旧版自带静默检查发现 v1.1.1（点稍后）→ 热身留档 → 设置 → 检查更新（真实 `latest/download/version.json`）→ 下载 → 校验 → 「安装包已就绪」→ 立即安装 → 系统安装器完成升级 → 新版本首页「v1.1.1 · 内容包 9 个」+「最近训练 / 数字冲锋 · 热身」保留 → 再查「已是最新版本 / 当前版本 v1.1.1，已是最新。」；无 FATAL、全程无 `FC_` 日志。

**release 全流程实跑**（`--flow release`，218.7s，**8 行 PASS**）：首页（含「v1.1.1 · 内容包 9 个」）→ 设置页音效开关往返 + 主题页 → 记录页空态 → 选包页 9 包 / 4/9 / `fc_unlock_packs` 无效 → 数字热身 12 格通关 → 设置「检查更新」真实 GitHub → 「已是最新版本」→ 知道了 → 重启保档、无 FATAL、无 `FC_`。

**GitHub 发布**：

| 项 | v1.1.0 | v1.1.1 |
| --- | --- | --- |
| 源码 commit / tag | `eb9cb0a` / `v1.1.0` | `1e4fbf1` / `v1.1.1`（tag 在 E2E 工具微调之前） |
| Release id | 504801467 | 504826462 |
| APK 资产 | `focus-charge-1.1.0-release.apk` 1,286,713 bytes，SHA-256 `88ac9111…06ca18` | `focus-charge-1.1.1-release.apk` 1,286,709 bytes，SHA-256 `12906e18954e84b2e34c3de08a2984eff5262fe336fc16d890c88e62d17acfa6` |
| version.json 资产 | `version.json` 774 bytes（version_code 2） | `version.json` 549 bytes（version_code 3） |
| 签名 | v2，证书 SHA-256 `f623bced…18079`（与 1.0.0 同证书，DN `CN=FocusCharge, OU=Personal, O=MyHome, L=Local, ST=Local, C=CN`） | 同上 |
| `latest/download/version.json` | 302 → 200 | 302 → 200（返回 version_code 3 / 1.1.1） |

**回归**：`--flow full`（debug）**18 行 PASS**（17 项断言 + 汇总，10m57s）：首页 → 设置页三开关/档位/方向（新增「检查更新」卡不影响滚动定位）→ 主题页 → 记录页 → 选包 → 数字热身 → 成就 → 静夜思 → 横屏重排/旋屏保状态 → 休息提醒 → 英语 → 图标序列 → AI 通识 → 重启保档，无 FATAL；`--flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` 通过（123.9s）：关干扰零粒子 → 12 格 3★/0 失误 → 再来一局不误写 → 重启保档。

### 20.4 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| `HttpUpdateTest` 编译报 `Unresolved reference: sun` | Android JVM 单测的 JDK 模块里没有 `com.sun.net.httpserver` | 测试内用 `ServerSocket` 自写 `MiniHttpServer`（路由 `status/body/headers`，302 带 `Location` + `Content-Length: 0`） |
| `UpdateControllerTest` 15 项失败：静默检查直接 `Skipped` | `lastCheckMs` 默认 0 与「刚检查过」混淆：`(now - 0) < 6h` 在测试时钟 `now=1_000_000L` 下被判为节流中 | 测试基准时钟改 `BASE_NOW = 2_000_000_000_000L`（生产设备时间远大于 6h）；边界记入 20.5 |
| 静默检查「已是最新」把状态写成 `UpToDate` 导致启动弹「已是最新」浮层 | `fetchOutcome` 未区分静默 | `if (!silent) _state.value = UpdateState.UpToDate(currentVersionName)` |
| `processDebugMainManifest FAILED: Error parsing debug/AndroidManifest.xml` | XML 注释里写了 `--` | debug 清单注释改写，去掉双连字符 |
| `--flow update` 找不到「发现新版本 v1.9.9」/「设置」 | `appops set PKG REQUEST_INSTALL_PACKAGES default` 会杀进程（`ActivityManager: Killing … : REQUEST_INSTALL_PACKAGES changed`） | 改权限前先 `am force-stop PKG`，改完再冷启动；节流靠已完成检查写入的 `last_check_ms`（用 `manifest_url` 冷启动而非 dead_url） |
| 更新浮层出现后 `expect_text("开始训练")` 失败 | 浮层全屏遮住首页，底层文案不在无障碍树 | 浮层态直接断言「发现新版本 v…」「立即更新」等浮层文案，点「稍后」后再断言「开始训练」 |
| 系统安装器显示「已安装应用。」但 `dumpsys package` 仍是 1.1.0 / code 2、`tapped []` | MuMu（OPPO Android 15 底包）定制安装器：上一次失败诊断留下的 `InstallSuccess` 任务还在后台，新 `ACTION_VIEW` intent 被投递到旧任务并立即返回（`START … result code=2 START_DELIVERED_TO_TOP`，`realActivity=InstallStart` 但 `topActivity=InstallSuccess`），根本没创建安装会话（`/data/system/install_sessions.xml` 22 字节未变、`/data/system/packages.xml` 10:27 未动） | `clean_installer_task()`：每次调起安装器前与安装成功后 `am force-stop com.android.packageinstaller`；清掉残留任务后重跑，系统走 `MuMuInstallStaging` 真实安装，版本变为 1.1.1 |
| 第 8 步「当前版本 v1.1.1」找不到 | 浮层正文是单节点「当前版本 v1.1.1，已是最新。」，`locate` 只做精确匹配 | 断言改为完整正文 `当前版本 v{ver}，已是最新。`（`--flow release` / `upgrade` 同步改） |
| `--flow upgrade` 装旧版 1.1.0 release 冷启动后等不到「开始训练」 | 1.1.0 本身就带启动静默检查，清数据后 `last_check_ms=0` 立即从真实 GitHub 发现 v1.1.1 并弹浮层 | 流程改为：等「发现新版本 v1.1.1」→ 点「稍后」→ 首页断言 → 热身 → 设置里再手动检查（手动不受跳过影响） |
| MuMu 上 API 35 的安装确认 | 应用调起 `ACTION_VIEW` 后系统安装器直接自动完成安装，没有「安装/更新」按钮可点（`tapped []`） | `complete_system_install` 轮询 `dumpsys package` 版本号；按需点击「继续安装/安装/更新/确定/Install/Update」兼容需要确认的镜像 |

### 20.5 已知边界（P10）

1. **不能静默安装**：Android 平台限制，最终仍由系统安装器弹确认（Android 8+ 首次需在系统页允许「安装未知应用」）；MuMu API 35 镜像自动完成安装只是该镜像行为，真机通常还要点一次「更新/安装」。`InstallSuccess` 之后应用被系统重启，升级前未保存的对局内进度不保留（存档已落盘的不受影响）。
2. **依赖 GitHub 可达**：清单与 APK 都在 `github.com` / `release-assets.githubusercontent.com`；网络不可达、被限流或超时会进入 `Failed` 并给中文原因，需用户重试；无断点续传、无后台下载、无自动重试退避；下载中进程被杀只留下 `.part` 临时文件（下次下载另建临时文件，不续传）。
3. **更新清单未做签名**：依赖 HTTPS（GitHub）与 APK 的 SHA-256 校验保证传输一致与包完整；清单本身无额外数字签名，仓库或 GitHub 账号被控时可发布恶意版本（同签名才能覆盖安装，但 keystore 也在本机 `release/`）。
4. **同签名同包名**：更新包必须用同一 keystore（证书 SHA-256 `f623bced…18079`）签名且 `versionCode` 大于当前；keystore 丢失则已装用户无法在线升级，只能卸载重装（丢存档）。
5. **1.0.0 无法在线升级**：1.0.0 没有 `INTERNET` 权限与更新逻辑，只能手动安装 1.1.0 及以后版本一次；之后才能在线升级。
6. **静默检查时钟边界**：`last_check_ms=0` 表示从未检查，但若设备时钟早于 1970-01-01 06:00（或回拨到 `last_check_ms` 之前/6 小时内异常区间），静默检查会被当成节流中而跳过；手动检查始终可用。清应用数据或重装会重置节流与跳过记录。
7. **release 只走 HTTPS**：`usesCleartextTraffic` 只在 debug 清单开启（供 E2E 本机 `http://127.0.0.1` 服务用），release 清单强制 `^https://` 的 `update_manifest_url`；把清单换到非 HTTPS 地址会被 schema 校验与解析拒绝。
8. **公开仓库**：仓库、源码、Release APK 与清单对所有人公开；不含 keystore 与口令（`release/` 在 `.gitignore`）。
9. **E2E 只在 MuMu（Android 15 / API 35，x86_64）实测**：`--flow update` 依赖本机 HTTP 服务 + `adb reverse` + debug `--es fc_update_url`；`--flow upgrade` 依赖模拟器可访问 GitHub 与 `appops` 授权；真机 arm64 的安装确认交互与国产 ROM 安装器拦截（如「安全检测/纯净模式」）未实测。
10. **`apk_url` 解析规则**：只支持「startsWith http/https 原样」或「相对清单目录」两种；CDN 跳转由 `HttpURLConnection` 自动跟随；下载大小上限未设（按清单 `size_bytes` 校验），不校验 APK 签名证书（依赖系统安装器按同签名覆盖规则校验）。

## 21. P11 实现补充：AI 通识扩充「存储与内存生态」（v1.1.2，2026-12-31）

### 21.1 需求与方案

- **需求**：把 AI 通识课讲义《存储与内存生态》（工作区 `ai-general-course/存储与内存生态/`，含 557 行讲义与一页纸速查卡）同步进 App。
- **约束**：App 没有长文阅读页，知识只以「顺序点击题 + hint」呈现；题库在 APK 的 `assets/content_packs/` 内，没有服务端热更新 → 唯一可行通道是**题目化 → 升 versionCode → 重新发版**，由 P10 的 GitHub Releases 在线升级发给老用户。
- **方案**：向已有 `pack_ai` 追加 10 道 `ai_storage_*` 题（5–6 项），保留原 20 题与其 15 方向覆盖；不新建内容包（9 包、AI 包 30★ 解锁、首页「内容包 9 个」与小包断言均不变）；`pack_version 1.0.0 → 1.1.0`；版本升到 `1.1.2 (versionCode 4)`。

### 21.2 落地清单

| 文件 | 变更 |
| --- | --- |
| `app/src/main/assets/content_packs/pack_ai/sequences.json` | 追加 10 道 `ai_storage_*`（`tags=["AI 通识","存储与内存"]`、`source="AI 通识课·存储与内存生态：…"`、`skin_tag=tech`、`support_disturb=true`），`updated_at=2026-12-31`；20 → 30 题 |
| `app/src/main/assets/content_packs/pack_ai/manifest.json` | `pack_version 1.0.0 → 1.1.0`；`description` 改为「AI 通识 30 题：大模型、RAG、Agent 与存储内存生态」 |
| `app/src/test/.../ContentAssetsTest.kt` | 合计 71 → 81、`pack_ai` 20 → 30；来源断言分段：`llm-radar 知识点` 20 题 + `AI 通识课·存储与内存生态` 10 题（且带「存储与内存」标签） |
| `tools/test_validator.py` | `test_positive` 的 `sequence_count` 71 → 81 |
| `tools/e2e_mumu.py` | `--flow full` 断言「共 30 道题」+ 新题「存储并购时间线」可见；`--flow upgrade` 等「安装包已就绪」超时 60s → 300s |
| `app/build.gradle.kts` / `app_config.json` | `versionCode 4` / `versionName 1.1.2`；`sync_version.py` 同步 `app_version` |
| `dist/focus-charge-1.1.2-release.apk` / `dist/version-1.1.2.json` / `dist/release-notes-1.1.2.txt` | 发布产物与更新清单（上传 GitHub 时清单改名 `version.json`） |

**新增 10 题（全部 4–6 项、单项 ≤12 汉字）**

| id | 标题 | 项数 | 对应讲义知识点 |
| --- | --- | --- | --- |
| `ai_storage_hierarchy_001` | 存储层次由快到慢 | 6 | 寄存器缓存 → HBM 显存 → 系统内存 → 固态硬盘 → 机械硬盘 → 磁带归档 |
| `ai_storage_chain_001` | 存储产业链五层 | 5 | 原厂造晶圆 → 主控与固件 → 封测与模组 → 品牌与渠道 → 终端应用 |
| `ai_storage_hbm_001` | HBM 制造封装流程 | 5 | DRAM 裸片 → TSV 打孔 → 多层堆叠 → 先进封装 → 与 GPU 合封 |
| `ai_storage_ram_001` | DDR5 内存条组成 | 6 | DRAM 颗粒 → SPD → RCD → PMIC → PCB 贴片组装 → 老化与测试 |
| `ai_storage_ssd_001` | 一块 SSD 的组成 | 5 | NAND 颗粒 → 主控 → 固件 FTL → DRAM 缓存 → PCIe 接口 |
| `ai_storage_ssd_write_001` | SSD 写入与回收流程 | 6 | 主控接收写入 → 地址映射 → 写空闲页 → ECC 校验 → 垃圾回收搬移 → 整块擦除 |
| `ai_storage_data_flow_001` | AI 训练数据搬运链路 | 6 | 语料归档 HDD → 对象存储冷层 → SSD 缓存预热 → 系统内存解压 → HBM 显存加载 → GPU 计算消费 |
| `ai_storage_ssd_pick_001` | 企业级 SSD 选型步骤 | 5 | 确认 NVMe 接口 → 核对 DWPD → 检查掉电保护 → 看稳定延迟 → 匹配 TLC 或 QLC |
| `ai_storage_history_001` | 存储并购时间线 | 5 | 尔必达并入美光 → 东芝存储变铠侠 → 英特尔出售 NAND → Solidigm 成立 → 闪迪从西数分拆 |
| `ai_storage_brand_001` | 从品牌追溯到原厂 | 5 | 看颗粒丝印 → 查主控型号 → 查固件方案 → 核对批次评测 → 判断原厂归属 |

### 21.3 关键决策

- **追加到 `pack_ai` 而非新建包**：新建包会牵动 `content_registry.json`、选包页「9 包」、首页「内容包 9 个」、解锁规则与 E2E 多处断言；追加到已有包只需改题量断言，且与原 20 题同属「AI 通识」，在包详情里自然排在后面。
- **来源与标签**：新题不蹭 `llm-radar 知识点`（原测试要求每条 `source` 以该前缀开头）；改为 `source` 前缀 `AI 通识课·存储与内存生态`、`tags` 增加「存储与内存」，并把测试改成两段断言（旧 20 题保持 llm-radar 前缀，新 10 题检查新前缀与标签）。原 15 方向覆盖测试不受影响。
- **题目形态由校验器约束决定**：单项 ≤12 汉字 / ≤30 字符、AI 包 4–6 项，所以讲义被拆成「流程/排序」型短句题，年份与解释性数字（2012、2019、2025-02、1024/2048 位、1.2TB/s）全部放进 `hint`。
- **版本号**：内容扩充按 patch 升 `1.1.2`（`versionCode 4`），同签名同包名，1.1.0 / 1.1.1 均可直接在线升级。
- **验证分工**：release 包不能解锁 AI 包（`fc_unlock_packs` 仅 debug 生效），所以「30 题可见 + 能进新题」由 debug `--flow full` 验证；release 侧用 `--flow release`（首页版本、检查更新已是最新）与 `--flow upgrade`（真实 GitHub 1.1.0 → 1.1.2、留档）验证发布链路。

### 21.4 实测（2026-12-31，MuMu Android 15 / API 35）

| 项目 | 结果 |
| --- | --- |
| `bash tools/run_all_checks.sh` | `ALL CHECKS PASSED`（112.8s）：JSON 41 / 序列 **81** / 0 错 0 警；unittest **28**；`sync_version --check` → 1.1.2；注册表 9 包一致；Gradle `BUILD SUCCESSFUL` |
| JVM 单测 | **187 项 / 36 类**，0 失败 0 跳过 |
| debug APK | `app-debug.apk` 15,921,110 bytes；包内 `pack_ai` 30 题、`pack_version 1.1.0`、10 道 `ai_storage_*` |
| release 构建 | `BUILD SUCCESSFUL`（2m25s），1,288,433 bytes；`versionCode=4 versionName=1.1.2`；`apksigner verify` → `Verifies`（v2 true），证书 SHA-256 `f623bced…f18079`；APK SHA-256 `553b94bc0240ec5ec02b238daa329d34659d063bed64c11b2e71c8478f35ee0b` |
| `--flow upgrade`（release，真实 GitHub） | **PASS**（232.1s）：1.1.0 → 1.1.2，下载约 3–4 分钟（模拟器到 GitHub CDN 仅几 KB/s），系统安装器升级，首页 v1.1.2 保留「最近训练 / 数字冲锋 · 热身」，再查「当前版本 v1.1.2，已是最新。」；无 FATAL、无 `FC_` |
| `--flow release`（1.1.2 release） | **8 行 PASS**（211.7s）：「v1.1.2 · 内容包 9 个」、设置/主题/记录/选包、数字热身 12 格、真实 GitHub 已是最新 v1.1.2、重启保档、无 FATAL / 无 `FC_` |
| `--flow full`（debug） | **18 行 PASS**（11m16s）：原全流程零回归；AI 通识「共 30 道题」、包详情可见「存储并购时间线」、RAG 全流程 5 目标通关写档；重启保档一致、无 FATAL |
| GitHub Release v1.1.2 | id 505040203；资产 `focus-charge-1.1.2-release.apk` 1,288,433 bytes + `version.json` 735 bytes；`releases/latest/download/version.json` 302 → 200 返回 version_code 4 / 1.1.2 |

### 21.5 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| `test_positive` 失败：`sequence_count` 期望 71 | 题量硬编码散落三处：`test_validator.py`、`ContentAssetsTest`、`e2e_mumu.py`（「共 20 道题」） | 三处同步改 81 / 30 / 30 道题，并把来源断言分段 |
| E2E `ensure_emulator` 超时「MuMu adb 未就绪」 | 模拟器同时暴露 `127.0.0.1:16384` 与 `emulator-5554`，脚本 `adb get-state` 不带 `-s` 报 `error: more than one device/emulator` | 运行时加 `ANDROID_SERIAL=127.0.0.1:16384`（环境变量对脚本内所有 adb 调用生效） |
| 首次拉起模拟器时 sandbox 拦截 `sc.exe`（MuMu 服务控制），随后模拟器自行完成启动 | 启动期间等待 120s 超时，脚本报错退出 | 等 `mumu-cli info` 显示 `is_android_started=true` 后重跑（不再触发启动路径） |
| `--flow upgrade` 等「安装包已就绪」60s 超时（界面停在「已下载 72% · 909 KB / 1.2 MB」） | 模拟器到 `release-assets.githubusercontent.com` 只有几 KB/s，1.2MB 需 3–4 分钟 | 该等待超时 60s → 300s；App 的 `readTimeoutMs=20s` 是单次读超时，慢而不断流不受影响 |

### 21.6 已知边界（P11）

1. **题库不能热更新**：题目随 APK 的 `assets` 打包，改题/加题必须升 `versionCode` 发新版；`pack_version` 只是包内容版本标记，不参与更新判断。
2. **题目形态受限**：校验器约束单项 ≤12 汉字 / ≤30 字符、AI 包测试要求 4–6 项，讲义只能题目化成「步骤排序」，无法把整段解释搬进题干；完整知识仍在 `hint` 与外部讲义里。
3. **讲义与 App 可能漂移**：讲义/速查卡在工作区 `ai-general-course/存储与内存生态/`，不在 App 仓库；后续改讲义需手动同步为 `ai_storage_*` 题目并再发版。
4. **AI 包仍需 30★ 解锁**：新题不会降低门槛，普通用户要累计 30★；E2E 用 debug `--fc_unlock_packs pack_ai` 预置解锁，release 未实际打满 30★。
5. **网络慢时下载耗时长**：GitHub 资产 CDN 在模拟器网络下波动大（1.2MB 用 3–4 分钟）；无断点续传，失败需用户点重试；E2E 就绪等待已放宽到 300s。
6. **新题未逐题开局**：E2E 只验证了包详情「共 30 道题」与「存储并购时间线」可见，以及 RAG 全流程通关；10 道 `ai_storage_*` 的棋盘铺设与干扰卡唯一性由 `ContentAssetsTest` 的 81 题全量 `build` 检查覆盖（随机种子 42）。

## 22. P12 实现补充：休息提醒造型轮换 + 题库同步 Runbook（v1.1.3，2026-12-31）

### 22.1 需求

- 用户反馈：「提醒可以变花样啊。譬如弄成圆形的，或其他形状的组合，而不是一直都是正方形这种」。
- 原实现（P7）：`ActiveGameScreen.kt` 里的 `RestReminderOverlay` 是一张 `organicShape("rest-panel", 0.06f)` 近方形卡片 + 通栏 `OrganicButton("知道了")`，每次弹出外观完全相同。
- 目标：造型随触发次数变化（圆形 → 花瓣 → 六边形 → 卵石），每次都是「主体造型 + 同形轮廓 + 环绕圆点 + 胶囊按钮」的组合；文案、阈值、关闭与退出清零规则保持不变，配色跟随当前主题。

### 22.2 落地清单

| 文件 | 变更 |
| --- | --- |
| `core/RestReminderStyle.kt`（新） | `enum RestReminderStyle(label)`：`CIRCLE 圆形 / BLOSSOM 花瓣 / HEX 六边形 / PEBBLE 卵石`；`count`、`forIndex(index)` 取模回绕（负数安全）。纯 Kotlin |
| `ui/RestReminderOverlay.kt`（新） | `data class RestReminderUi(message, style)`；`RestReminderOverlay(message, palette, style, onDismiss)` 重写；`restReminderShape(style)` 形状缓存；五瓣花/圆角六边形路径生成；`RestReminderDots` 环绕圆点 Canvas |
| `ui/ActiveGameScreen.kt` | 删除旧的 `RestReminderOverlay`（原 591–633 行） |
| `ui/GameViewModel.kt` | `_restReminder` / `restReminder` 由 `String?` 改为 `RestReminderUi?`；新增 `restReminderCount`，触发时 `RestReminderStyle.forIndex(restReminderCount++)`；`FC_REST` 日志追加 `style=<NAME>` |
| `ui/GameHostScreen.kt` | 浮层调用改传 `reminder.message` 与 `reminder.style` |
| `core/RestReminderStyleTest.kt`（新） | 3 项：四造型循环、负数/超大序号回绕、标签非空且唯一 |
| `tools/e2e_mumu.py` | 新增 `--flow rest`；`--flow full` 休息提醒「知道了」`scroll=False`、AI 结算改返回键；`--flow release` 热身点击合并为一条 shell 命令、按结算实际星数校验首页统计 |
| `docs/题库同步步骤.md`（新） | 题库同步到 APK 的 10 步 Runbook（改题 → 断言 → 升版 → 全量检查 → release 验包 → 清单 → 推送 → GitHub Release → 实测 → 收尾 + 常见问题） |
| `dist/focus-charge-1.1.3-release.apk` / `dist/version-1.1.3.json` / `dist/release-notes-1.1.3.txt` | 发布产物（清单上传 GitHub 时改名 `version.json`） |
| `tools/p12_rest_{circle,blossom,hex,pebble}.png` | 四种造型实测截图；`tools/p7_rest.png` 更新为首次弹出（圆形） |

### 22.3 关键设计

- **轮换而非随机**：`RestReminderStyle.forIndex(restReminderCount++)` 在同一进程内按第 1/2/3/4 次触发依次给 圆形/花瓣/六边形/卵石，再循环；确定性使 E2E 可按 `FC_REST … style=<NAME>` 精确断言并逐张截图；计数只在真正触发时递增（4 秒内退出对局不算一次）。
- **形状几何**（`R = min(w,h)/2 * 0.985`，坐标居中）：
  - 圆形：`CircleShape`。
  - 五瓣花：极坐标采样 240 点，`r(t) = R * (0.68 + 0.32 * cos²(2.5 * (t - 3π/2)))`，峰 1.0R、谷 0.68R，正上方对着一片花瓣；瓣尖圆润无尖刺。
  - 圆角六边形：顶点朝上（`-π/2` 起步），每条边在顶点两侧各切 20% 后以顶点为控制点做 `quadraticBezierTo` 磨圆（`cornerFraction=0.20`）。
  - 卵石：沿用 `organicShape("rest-pebble", 0.14f)`（`OrganicGeometry` 的 warp 上限 0.15）。
- **组合装饰**：同 `Shape` 叠两圈透明 `Surface` 细边框（`side` 与 `side*0.90`，`accent` alpha 0.14 / 0.28）；Canvas 画环绕圆点（`ring = 0.465*side`，`startDeg = 270°` 朝上，数量 圆 8 / 花瓣 5 / 六边形 6 / 卵石 3，卵石点半径 0.022·side 其余 0.015·side，alpha 0.5）；主体面板 `0.80*side`；「知道了」改为 `RoundedCornerShape(50)` 胶囊按钮（`minWidth 104dp`、高 50dp），不再是通栏长条。
- **尺寸自适应**：`BoxWithConstraints` → `side = min(300.dp, min(maxWidth, maxHeight) * 0.84f)`；MuMu 竖屏 `side=300dp`、主体 240dp（内容宽约 180dp，标题 + 两行正文 + 按钮纵向居中）；横屏/小屏等比缩小。
- **不加动画/音效**：60Hz 对局下 uiautomator dump 本就等待空闲，无限动画会进一步拖慢截图与 E2E；确定性静态组合已满足「变花样」。
- **兼容性**：浮层仍挂 `GameHostScreen` 的 `restReminder?.let{}`，文本「休息一下」与 `rest_reminder` 配置文案原样保留；`BoxWithConstraints` 背景仍为 `palette.bg.copy(alpha=0.84f)`，不拦截点击（与旧版一致）。

### 22.4 实测（2026-12-31，MuMu Android 15 / API 35）

| 项目 | 结果 |
| --- | --- |
| `bash tools/run_all_checks.sh` | `ALL CHECKS PASSED`（251.8s）：JSON 41 / 序列 81 / 0 错 0 警；`unittest` **28**；`sync_version --check` → 1.1.3；注册表 9 包一致；Gradle `BUILD SUCCESSFUL` |
| JVM 单测 | **190 项 / 37 类**（0 失败 0 跳过；新增 `RestReminderStyleTest` 3 项） |
| debug APK | 15,930,402 bytes（v1.1.3） |
| `--flow rest`（debug） | **5 行 PASS**（317.8s）：同一进程连续 4 局依次 `style=CIRCLE` → `BLOSSOM` → `HEX` → `PEBBLE`，每局断言文案、`FC_REST` 仅 1 次、知道了关闭浮层并截图 `p12_rest_*.png` |
| `--flow upgrade`（release） | **PASS**（451.2s，真实 GitHub）：`dist/focus-charge-1.1.0-release.apk` → 1.1.3，下载 1.3MB（CDN 慢）→ 系统安装器升级 → 首页 v1.1.3 且「最近训练 / 数字冲锋 · 热身」保留 → 再查「当前版本 v1.1.3，已是最新。」；无 FATAL、无 `FC_` |
| `--flow release`（1.1.3） | **8 行 PASS**（588.5s）：首页「v1.1.3 · 内容包 9 个」、设置/主题/记录/选包（9 包、4/9、`fc_unlock_packs` 无效）、数字热身 12 格通关（本次 2★，见 22.5）、首页「2★ / 1 局 / 1 天」与最近训练、真实 GitHub 检查更新「已是最新版本 v1.1.3」、重启保档、无 FATAL / 无 `FC_` |
| `--flow full`（debug） | **18 行 PASS**（780s，exit=0）：首页 → 主题 → 设置 → 记录 → 选包 → 数字冲锋·热身 → 记录刷新 → 成就 → 语文·静夜思 → 横屏/旋屏/回竖屏 → 休息提醒（`fc_rest_sec=5`，圆形造型，知道了关闭、不复发、退出清零）→ 英语 10 题 → 图标序列 4 题 → AI 通识 30 题（RAG 全流程 5 目标，结算系统返回键退出）→ 重启保档 → 汇总；无 FATAL |
| release 构建（1.1.3） | `app-release.apk` **1,301,889 bytes**；`aapt2 dump badging`：`versionCode='5' versionName='1.1.3'`、minSdk 26 / targetSdk 34；`apksigner verify --print-certs` → exit=0、证书 SHA-256 `f623bced…18079`（与 1.0.0–1.1.2 同证书）；`dist/focus-charge-1.1.3-release.apk` SHA-256 `2fb9d38f1412b743cebf29da4ad8da00a3c5dddbad034da905072711f99590d2` |
| GitHub Release v1.1.3 | id 505383766；资产 `focus-charge-1.1.3-release.apk` 1,301,889 bytes + `version.json` 813 bytes；`releases/latest/download/version.json` 302 → 200 返回 version_code 5 / 1.1.3 |

### 22.5 踩坑

| 现象 | 根因 | 修复 |
| --- | --- | --- |
| 编译报 `'public' property exposes its 'internal' type argument RestReminderUi` | `GameViewModel.restReminder` 是 public，数据类初版写了 `internal` | `RestReminderUi` 改 public `data class` |
| `mumu-cli control -v 0 start` 不启动模拟器 | 该版本 CLI 的子命令是 `launch` | 用 `mumu-cli control -v 0 launch`；沙箱拦其内部 `sc.exe` 但模拟器仍自行完成启动，等 `info` 显示 `is_android_started=true` 再跑 |
| `--flow rest` 报「日志中未出现: style=CIRCLE」 | 新流程忘记 `install_apk(APK)`，设备上仍是 1.1.2 的旧浮层（`FC_REST` 无 `style=`） | 流程开头加 `install_apk(APK)` 再 `pm clear` |
| `--flow rest` / `--flow full` 里 `tap_text("知道了")` 300s 找不到文案（或浮层莫名 dismissed 后误判） | `tap_text` 默认 `scroll=True`，在对局 60Hz 刷新时 `locate` 每次 dump 都要等空闲超时，错过首屏后连续 20+ 次滑动找节点，耗时几分钟 | 浮层元素一律 `scroll=False`（始终居中，无需滚动） |
| `--flow full` 在 AI 结算 `tap_and_expect("返回选关", "返回选包")` 偶发触发 `FC_RESTART`（进了新一局），随后报找不到「返回选关」 | 结算浮层两枚小芯片相邻（再来一局 / 返回选关），一次 uiautomator 定位/点击落到了「再来一局」；实测两枚节点 bounds 正确（返回选关 clickable `[626,1643][807,1769]`）且手动点击正常 | AI 结算改发系统返回键（`input keyevent 4`，BackHandler → `backToIdle()`，等价返回选关）；点芯片路径由 release/其它步骤继续覆盖 |
| `--flow release` 首通只拿 2★，`首页统计（3 星 / 1 局 / 1 天）` 断言失败 | 模拟器较慢：`tap_text("热身")` 后 5s 睡眠 + `_release_digits` 的 uiautomator dump（等空闲约 6–10s）+ 截图，实际用时被拉到 18–23.5s，超过 3★ 阈值 | 12 次 `input tap` 合并为一条 shell 命令；断言改为从结算浮层读实际星数（`★★☆`），按该星数校验首页「累计星数 / 最近训练」；3★ 阈值未改 |
| `--flow full` 点「AI 通识」后偶发直接进了「大模型一次生成流程」对局（实测 `FC_START level=ai_fund_llm_pipeline_001`），随后 `expect_prefix("共 30 道题")` 失败 | 慢模拟器 uiautomator dump 单次 2.5–10s，选包页单击后「点击生效→导航」与 dump 交错，`tap_and_expect` 未看到「返回选包」就盲目再点一次，落点漂到下一屏的关卡卡上 | 新增 `enter_pack_detail(name, prefix)`：单击前先看当前屏（已在详情页直接过；对局中先点「退出」回详情；选包页才单击），点击后轮询详情页题量前缀，不再盲目重点；AI 通识步骤改用它 |
| `git push` / Release API 多次 504；`--flow upgrade` 首次 `expect_text("发现新版本 v1.1.3", 30s)` 超时 | 本机到 GitHub 代理波动；模拟器手动检查更新显示「连接更新服务器超时」 | 循环重试推送/API；等宿主 `curl latest/download/version.json` 恢复 200 后重跑 `--flow upgrade` 通过 |

### 22.6 已知边界（P12）

1. 造型固定四种、按触发序号轮换，不随主题/关卡/文案变化，也不可配置；加新造型需改枚举、形状表、圆点表与 `RestReminderStyleTest`。
2. 轮换计数只在进程内存中，杀进程/重启后从圆形重新开始，不落盘。
3. 浮层为静态图形（无呼吸/缩放动画、无音效/震动）。
4. 四种造型只在 MuMu 1220×2664 竖屏实测；横屏/小屏仅由 `BoxWithConstraints` 等比缩小保证居中不溢出，未截图回归。
5. 点击热区为胶囊「知道了」按钮与文案节点；外环轮廓、圆点均为纯装饰层，不参与点击。
6. 若某局在 4s 休息阈值内退出，不消耗造型序号（计数只在 `RestTracker.tick` 首次跨阈值时递增）。
7. `--flow full` 的 AI 结算改用系统返回键退出（与「返回选关」等价）；直接点结算芯片的路径由 release 流程与其它关卡步骤覆盖。
8. `--flow release` 的探索性 dump 会拉长实际用时，模拟器慢时首通可能为 2★；首页统计断言按实际星数校验，不代表评分规则变化。

## 23. P13/P14 实现补充：对局棋盘不规则拼圆 + 数字块形状（v1.1.4，2026-12-31）

### 23.1 需求

用户三次澄清后确认的最终诉求：

1. 「不是结果变成别的图案，而是里面的可以点击的数字、选项，整体可以不一定是正方形」→ 对局内棋盘数字块可点击，形状不必是正方形。
2. 「点进去游戏里面的你才是要随机改变形状。外边的正常按钮、按键要正常设计」→ **只有对局内棋盘数字块随主题变形状/排布；游戏外的首页/选关/设置等正常按钮保持原样**。
3. 贴参考图（舒尔特表）：「不规则多边形紧密拼接成一个大圆，每块大小不一、边缘弯曲，数字嵌在块里，目标高亮」→ 最终采用**有机 Voronoi 拼圆**。

### 23.2 落地清单

- `core/ShapeStyle.kt`：数字块形状风格枚举 `SQUARE / CIRCLE / HEX / BLOSSOM / PEBBLE`，`forIndex` 回绕 + `bind(themeId)` 主题绑定。
- `core/BoardLayoutStyle.kt`：棋盘排布风格枚举 `GRID / RING / HONEYCOMB / PETAL / VORONOI`，`forIndex` + `bind(themeId)`。
- `core/VoronoiGeometry.kt`：**有机 Voronoi 拼圆**——Bridson 泊松盘采样撒点（均匀蓝色噪声）+ 网格最近邻分割 + 极角多边形，纯 Kotlin、确定性、可单测。
- `ui/ShapeGeometry.kt`：复用 P12 的五瓣花 / 圆角多边形路径为 `shapeFor(style, id, warp)`。
- `ui/BoardAnchors.kt`：方阵 / 圆环 / 蜂巢 / 花瓣的锚点几何（VORONOI 走独立渲染分支）。
- `ui/ActiveGameScreen.kt`：`BoardGrid` 分流——`VORONOI` 走 `VoronoiBoardGrid`（统一大 Canvas 画所有块多边形 + 形心放数字 + 透明正方形热区），其余走锚点放置。
- `ui/RestReminderOverlay.kt`：删除与 `ShapeGeometry` 重复的几何，改为复用。
- `GameViewModel`：暴露 `shapeStyle` / `boardLayoutStyle`（由 `_theme.value.id` 绑定）。

### 23.3 关键设计

1. **判定零改动**：点击判定只认「卡片 id + `onGloballyPositioned` 上报的中心坐标」，与几何无关；拼圆/锚点布局下每块仍上报形心坐标，E2E 与判定自动适配（实测点击数字 1 正确命中、进度前进）。
2. **热区保持正方形**（⚠️ 已被 §24 修正）：拼圆下每块用一个「形心为中心的正方形」透明 Box 承接点击（`size(hotSize)` + `offset` 到形心），视觉多边形只负责「画」。v1.1.5 实测发现 12 块时这些正方形热区相互重叠、命中取决于绘制顺序，已改为按「点落在哪块多边形内」统一判定（`VoronoiHitTest`），见 §24.3。
3. **统一大画布渲染**：所有块的多边形画在同一个 `diameter×diameter` 的 `Canvas` 上（绝对坐标，`scale = size/diameter`），避免「每块独立 Surface + GenericShape + BorderStroke」在尺寸为 0 时 `drawGenericBorder` 崩溃（见踩坑表）。
4. **泊松盘采样均匀撒点**：`bridsonPoissonDisk` 生成间距均匀、无簇拥的种子点，Voronoi 单元大小更接近，避免中心大、边缘碎；圆直径取屏幕短边 0.78 倍，整圆完整落在屏内。
5. **主题联动**：护眼深色/浅色 → 拼圆 + 圆形块；实验室/科技 → 蜂巢 + 六边形/花瓣块；水墨/古风 → 花瓣 + 卵石块；暖陶及未知主题 → 方阵 + 有机圆角。
6. **外部 UI 隔离**：`Components.kt` 组件 `style: ShapeStyle = SQUARE` 默认参数，外部屏幕不传即保持有机圆角；只有棋盘显式传 `vm.shapeStyle`。

### 23.4 实测

| 项目 | 结果 |
| --- | --- |
| JVM 单测 | **207 项全绿**（新增 `ShapeStyleTest` 4、`BoardLayoutStyleTest` 4、`BoardAnchorsTest` 5、`VoronoiGeometryTest` 5） |
| `run_all_checks.sh` | `ALL CHECKS PASSED` |
| MuMu 竖屏·护眼深色 | 不规则拼圆 + 数字块清晰居中、点击判定正常（截图 `tools/p13_board_voronoi.png`） |
| MuMu 竖屏·点击 | 点数字 1 正确命中（变灰标记完成）、进度前进到 2（当时只点 1 块未暴露热区重叠，v1.1.5 已改多边形命中并回归 12 格连点） |
| MuMu 竖屏·首页 | 外部按钮保持正常圆角矩形 |

### 23.5 踩坑表

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 首页/设置卡片被 `CircleShape` 拉成「胶囊椭圆」 | 宽 >> 高的矩形容器用 `CircleShape` 会横向拉伸；几何均以 `minDimension` 内切 | 明确「只有正方形数字块受益于真实几何」，外部矩形按钮回退有机圆角（`style` 默认 `SQUARE`） |
| Voronoi 块 `Surface(shape=GenericShape, border=...)` 崩溃 `width and height must be > 0` | Compose `BorderModifierNode.drawGenericBorder` 对 GenericShape 用 bitmap 渲染描边，尺寸为 0 时崩 | 改用统一 `Canvas.drawPath`（fill + stroke），绕开 Surface.border；底衬也用 Canvas.drawCircle |
| `BoxWithConstraints` 在 `horizontalScroll/verticalScroll` 里 `maxWidth/maxHeight = Infinity` → `Cannot round NaN` | 滚动容器给子元素无限约束 | 改用 `LocalConfiguration` 取屏幕短边 × 0.78 定圆直径 |
| 纯随机撒点 + 最小距离排斥导致中心块大、边缘碎、个别块挤在一起 | 朴素蓝噪声采样分布不均 | 改用 Bridson 泊松盘采样（间距均匀蓝色噪声），块大小更均匀 |
| 需求理解两度偏差（先做全局单个形状，又只改单个格子） | 用户澄清「整体布局」「游戏里才随机变形状，外面正常」+ 参考图 | 范围收敛为「仅对局内棋盘数字块的形状 + 排布」，并升级为不规则拼圆 |

### 23.6 已知边界（P13/P14）

1. 形状与排布各自按主题绑定，同一主题组合固定（如 tech = 蜂巢 + 花瓣）；不能单独指定任意组合，加组合需改 `ShapeStyle.bind` / `BoardLayoutStyle.bind`。
2. 花瓣排布在格数不能被整除时剩余格方阵式补在中心附近；格数 < 7 时花瓣退化为圆环。
3. 不规则拼圆 / 圆环 / 蜂巢 / 花瓣仅在 MuMu 1220×2664 竖屏实测；横屏、小屏、大格数（7×7、8×8 的 49/64 块）未截图回归，几何已单测但视觉留待后续。
4. 拼圆的种子点用泊松盘采样，格数很多（如 8×8=64）时最小间距变小、块更密，数字字号可能需进一步收敛（当前固定 `titleLarge`）。
5. 排布风格只随「主题」变化、不随「关卡」变化；同一主题下所有关卡棋盘造型一致。
6. 外部正常按钮（首页/选关/设置/结算/暂停）不随主题变形状，保持历史有机圆角设计——刻意的范围划分，非缺陷。
7. `FC_LAYOUT` 日志仍输出行列与方阵 cell 尺寸，E2E 点击坐标来自 `onGloballyPositioned` 上报的实际形心，未依赖方阵推算；拼圆下坐标来自形心热区 Box 上报。

---

## 24. P15 实现补充：方阵 → 拼圆过渡动画 + 拼圆点击命中修正（v1.1.5，2027-01-01）

### 24.1 需求

用户：「给方阵到拼圆加个动画过渡」。实测过程中同时暴露 P14 遗留缺陷：拼圆的正方形热区在 12 块时相互重叠，按 `FC_BOARD` 坐标连点 12 格全部失误，本次一并修复。

### 24.2 落地清单

- `core/VoronoiMorph.kt`（新增）：`gridLayout(rows, cols, cell, gap, diameter)` 把方阵居中放进圆容器（超出直径时 cell/gap 等比缩小）；`polarOf(cell)` 预计算每块相对形心的极坐标顶点（cos/sin/半径）；`vertices(polar, fromCenter, square, t)` 按进度插值顶点；`center(polar, fromCenter, t)` 插值块中心。
- `core/VoronoiHitTest.kt`（新增）：`contains(polygon, x, y)` 射线法；`find(cells, x, y, maxDistance)` 先找包含该点的多边形，找不到时退化为 `maxDistance`（24dp）内最近形心，未命中返回 -1。
- `ui/ActiveGameScreen.kt`：
  - `VoronoiBoardGrid` 顶部 `Animatable(0f)` + `LaunchedEffect(Unit) { snapTo(0f); animateTo(1f, tween(620, FastOutSlowInEasing)) }`（`MORPH_DURATION_MS = 620`）；Canvas 用 `VoronoiMorph.vertices` 画插值后的多边形，圆底衬 `alpha * progress` 淡入，数字与坐标 Box 的 `offset` 与上报坐标取 `VoronoiMorph.center`。
  - 圆容器 `Box` 加 `pointerInput(voronoi) { detectTapGestures { … } }`：坐标 `/ density` 转 dp 后调 `VoronoiHitTest.find`，命中且未完成才回调 `onCardClick`；移除每块 `.clickable` 的正方形热区，`rememberUpdatedState` 读最新 `ui`/`callbacks` 避免重启手势协程。
- 测试：`VoronoiMorphTest` 6 项（起点居中、超直径等比缩放不越界、t=1 等于原多边形、t=0 落在正方形边界、中心线性插值、进度越界钳制）、`VoronoiHitTestTest` 5 项（形心命中本块、块内点命中本块、圆外不命中、射线法边界用例、缝隙阈值）。

### 24.3 关键设计

1. **插值模型**：位置线性插值（方阵格中心 → Voronoi 形心）+ 形状按极角方向做半径插值（正方形边界半径 `half / max(|cos|,|sin|)` → 多边形半径 `radii[i]`）。Voronoi 块为凸多边形、顶点按极角排序，t=0 时每顶点落在同一正方形边界上且绕满一周，恰为边长 `grid.cell` 的正方形；t=1 时精确回到原多边形。中间态像方块被融化聚拢。
2. **起点居中且缩放**：`gridLayout` 的坐标系即 `diameter × diameter` 圆容器；方阵按 `scale = min(1, diameter / w, diameter / h)` 整体缩放，保证起点不越界。
3. **动画时机**：在 `VoronoiBoardGrid` 首次进入组合时播放（选关进入对局 / 主题切到护眼深浅色等拼圆主题）；点击、计时等重组不重播；旋屏导致的尺寸变化也不重播。最短预览 4s，动画 620ms 在预览阶段播完，`FC_BOARD` 的 150ms 延时读到的已是终态坐标，判定与 E2E 不受影响。
4. **命中判定修正**：`diameter * 0.42` 的正方形热区远大于单块（12 块时块直径约 `diameter / 3.5`），重叠后命中由绘制顺序决定、后绘制的块抢占点击。改为容器级 `detectTapGestures`：多边形包含优先，缝隙退化为最近形心；点击只认卡片 id 的判定链不变。

### 24.4 实测

| 项目 | 结果 |
| --- | --- |
| JVM 单测 | **218 项全绿**（新增 `VoronoiMorphTest` 6、`VoronoiHitTestTest` 5） |
| `run_all_checks.sh` | `ALL CHECKS PASSED` |
| MuMu 录屏抽帧（30fps） | 方阵（3×4 小方块居中）→ 变形聚拢 → 拼圆；过渡 620ms 落在预览阶段（`tools/p15_morph_strip.png`） |
| MuMu 护眼深色·热身 | 12 格按序点击全中，`FINISH` / 0 失误 / 3★（修复前同样操作 12 失误） |
| MuMu release 实测 | 见 §24.4 补充（发版时记录） |

### 24.5 踩坑表

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 热身 12 格按序点击全部失误（结算前「失误 12」） | 拼圆正方形热区 `diameter * 0.42` 相互重叠，命中由绘制顺序而非几何决定 | 改容器级 `detectTapGestures` + 多边形包含命中（`VoronoiHitTest`） |
| 首版连拍 5 张只截到选包页与终态 | `input tap` 与 `screencap` 都是异步命令，首张截在切屏前、其余已过 620ms | 改 `screenrecord` 录屏 + `ffmpeg` 30fps 抽帧才能看到过渡帧 |
| 过渡帧块之间有短暂重叠 | 顶点按极角半径插值，各块从正方形向多边形收拢过程中边界交错 | 仅中间态视觉过程，t=1 精确回到无缝拼圆，保留效果 |
| `Animatable(1f)` 初值导致首帧闪终态再回方阵 | `LaunchedEffect` 在首帧后才 `snapTo(0f)` | 初值直接 `Animatable(0f)`，首次渲染即为方阵起点 |

### 24.6 已知边界

1. 过渡只在「拼圆棋盘首次出现」时播放（进入对局 / 主题切到拼圆）；同一局内「重来」不重播，避免重复动画干扰计时。
2. 动画曲线固定 `FastOutSlowInEasing` 620ms，未提供设置项开关。
3. 其余布局（方阵 / 圆环 / 蜂巢 / 花瓣）之间切换无过渡动画。
4. 8×8=64 块等大格数下未做过渡录屏回归（几何已单测，块更密时中间态重叠会更明显）。


---

## 26. P16 修复默认主题方阵 + 学习类点击开始（v1.1.6）

### 26.1 需求与根因

1. 用户反馈 1.1.5 进对局"都是正方形，没有圆形或者其他风格"。
   - 根因：`BoardLayoutStyle.bind` / `ShapeStyle.bind` 未覆盖默认主题 id `warm_terracotta`（`theme_config.json.default`，存档默认值也是它），回退到了 `GRID + SQUARE`，于是 P13/P14 的拼圆与异形只在护眼/实验室/科技/水墨等主题生效。
   - 修复：映射改为 暖陶默认 → `VORONOI + PEBBLE`，森林 → `HONEYCOMB + HEX`；护眼深色/浅色 → `VORONOI + CIRCLE`，实验室 → `HONEYCOMB + HEX`，科技 → `HONEYCOMB + BLOSSOM`，水墨/古风 → `PETAL + PEBBLE`。
2. 学习类题目（`SequenceRoundBuilder` 生成的所有静态序列题包：语文 / 英语 / 图标序列 / 小学科学 / 七至九年级 / AI 通识）"不要倒计时，要点击开始"。
   - `LevelConfig.manualStart: Boolean = false`，`SequenceRoundBuilder.levelFor` 置 `true`；数字冲锋（`DifficultyMapper`）保持 `false`。
   - `GameEngine`：`manualStart` 关卡在 PREVIEW 阶段 `tick()` 原地不动、不进 COUNTDOWN；新增 `startPlaying()` 从 PREVIEW 切到 PLAYING 并 `timer.start()`、发 `PLAY_START`。
   - `GameSnapshot.manualStart` 暴露给 UI；`ActiveGameScreen` 预览条下用「看完顺序后点击开始」+ 主按钮「开始」替换倒计时数字与「预览剩余 Ns」。
   - `GameHostScreen` 在手动预览阶段不启动帧驱动循环；点开始、`phase` 变 PLAYING 后循环自动接管计时/干扰。
   - `GameViewModel.startPlaying()` 写回快照并派发事件；`restart()` 仍走原开局流程（学习类重新显示预览与「开始」）。
3. 顺带修复拼圆下学习类长文本的排版：按多边形内切圆直径估算块尺寸，调用 `BoardTextMetrics.fontSizeSp` 自适应字号（数字仍 20sp）；图标卡显示图标 + 小标签（此前拼圆只绘制文字）。

### 26.2 改动文件

| 文件 | 改动 |
| --- | --- |
| `core/ShapeStyle.kt` / `core/BoardLayoutStyle.kt` | 补 `warm_terracotta`、`forest` 映射 |
| `core/GameModels.kt` | `LevelConfig.manualStart`、`GameSnapshot.manualStart` |
| `core/SequenceRoundBuilder.kt` | 序列题 `manualStart = true` |
| `core/GameEngine.kt` | 手动开始关卡 tick 停驻、`startPlaying()` |
| `ui/GameViewModel.kt` | `startPlaying()` |
| `ui/GameHostScreen.kt` | 手动预览不启动帧循环 |
| `ui/ActiveGameScreen.kt` | 预览「开始」按钮；拼圆文本按内切圆自适应、图标卡渲染 |
| `tools/e2e_mumu.py` | `start_manual_round()`，文字/图标/AI 关卡先点「开始」 |
| 测试 | `ShapeStyleTest` / `BoardLayoutStyleTest` 更新，`GameEngineTest` 新增手动开始 2 项，`SequenceRoundBuilderTest` 适配 |

### 26.3 实测

| 项目 | 结果 |
| --- | --- |
| JVM 单测 | **220 项全绿**（0 失败 0 错误） |
| `run_all_checks.sh` | `ALL CHECKS PASSED` |
| MuMu 默认主题·静夜思 | 默认暖陶主题即为拼圆，长文本按块收缩不溢出；预览显示「看完顺序后点击开始」+「开始」，无倒计时；点开始后进入 PLAYING（`FC_BOARD` 输出）→ 4 格按序通关 3★ / 0 失误 |
| MuMu 图标序列 | 拼圆棋盘上图标 + 标签正常，5 格通关 3★ |
| MuMu 数字热身 | 仍为 4 秒预览 + 倒计时自动开始，12 格通关 3★ |

### 26.4 已知边界

1. 手动「开始」只作用于序列题包；数字冲锋保留倒计时自动开始。
2. 学习类预览区仍会展示目标顺序，只是移除倒计时；如不想看顺序可退出重进（当前无跳过预览开关）。
3. 拼圆下长文本按内切圆自适应，极端长文本（>12 字）最多 3 行，极小块的标签可能偏小（下限 9sp）。


---

## 27. P17 修复「检查更新」闪退（v1.1.7）

### 27.1 现象与根因

- 现象：1.1.5 手机上点设置页「检查更新」立即闪退（1.1.6 源码同样受影响，只是 1.1.6 自查返回「已是最新」，不展示长说明，没暴露）。
- 根因链：
  1. `UpdateController` 拉到 GitHub latest 清单 → 1.1.6 的 `notes` 是完整发布说明（约 25 行）；
  2. `UpdateOverlay` 面板 `Column` 不可滚动，也没有高度约束；机型较矮 / 字体放大时内容超过一屏；
  3. Compose `Column` 把剩余高度逐步扣到 0，后面的 `OrganicButton`（`Surface(shape = organicShape(...), border = ...)`）被量成 0 高度；
  4. 绘制时 `organicShape` 的 `GenericShape` 回调调用 `OrganicGeometry.vertices(id, 0f, height)` → `require(width > 0 && height > 0)` 抛 `IllegalArgumentException: 宽高必须为正` → 主线程崩溃。
- 复现：MuMu 上把系统字体调到 `font_scale 1.35`，启动 debug 包并把更新地址指向返回 1.1.6 说明的本地服务 → 首次尝试（字体 1.0）正常（竖高屏还能放下），1.35 立刻稳定复现 `FATAL EXCEPTION: main`，堆栈 `OrganicGeometry.vertices(OrganicGeometry.kt:28) ← OrganicShapes.kt:19 ← BackgroundNode.drawOutline`。

### 27.2 修复

| 文件 | 改动 |
| --- | --- |
| `ui/OrganicShapes.kt` | `organicShape` 的 `GenericShape` 回调加零/负尺寸保护：`size.width <= 0f || size.height <= 0f` 直接返回（空路径），绘制阶段永不抛异常 |
| `ui/UpdateOverlay.kt` | 面板 `Column` 加 `verticalScroll`，内容再多也先按需测量、可滚动；新增 `OverlayBody(scrollable = true)`：`heightIn(max = 220.dp)` + 内部滚动，用于 `AvailableContent` 的更新说明，保证「立即更新 / 稍后」始终在屏内可见 |

### 27.3 实测（MuMu）

| 场景 | 结果 |
| --- | --- |
| 字体 1.35 + 长说明（1.1.6 原文）+ 静默检查弹层 | 不闪退；标题/说明显示；`立即更新`（y 1694–1777）与 `稍后`（y 1867–1950）均在屏内；点「稍后」回首页 |
| 字体 1.35 + 设置页手动「检查更新」 | 浮层显示、不闪退（`logcat` 无 FATAL） |
| 字体 1.0 + 同一长说明（静默 / 手动两条路径） | 不闪退，按钮位置正常（y 1657–1883） |

### 27.4 旧版兼容注意（发布约束）

- 1.1.0–1.1.5 的旧客户端遇到长 `notes` 仍会崩，所以**线上 `version.json` 的 `notes` 必须保持简短**（建议 ≤ 3 行 / ≤ 120 字，完整说明放 GitHub Release 正文与 `release-notes-*.txt`）；等用户普遍升级到 1.1.7+ 后才可以再放长说明。
- 其余接口（version_code / apk_url / sha256 / size_bytes）与旧版解析逻辑完全兼容。

## 28. P18 等面积蜂窝拼圆（v1.1.8）

### 28.1 问题与量化根因

用户反馈：「点进去之后要以蜂窝状进行显示，或者圆形以及其他形状。目前虽是圆形，但是有的太小了，点击之后容易点到旁边的，不均匀。你弄成均匀的、平均的。」

旧版 `VoronoiGeometry.partition` 用 Bridson 泊松盘撒点，取前 `n` 个时直接 `removeAt` 截断尾部，再以 `diameter/96` 网格采样归最近种子，边界被圆裁出大量碎块。用同算法 Python 复现量化（diameter=400）：

| 块数 n | 最大/最小面积比 | 最小内切半径 / 等面积圆半径 | 最小内切半径 |
| --- | --- | --- | --- |
| 12 | 10.28 | 0.284 | 16.4 dp |
| 25 | 47.11 | 0.223 | 8.9 dp |
| 49 | 147.33 | 0.052 | 1.5 dp |
| 64 | 278.50 | 0.039 | 1.0 dp |

小块内切半径小到 1dp，点击几乎必然误触邻块。

### 28.2 方案：全等正六边形晶格簇

重写 `core/VoronoiGeometry.kt`（保留 `VoronoiCell / VoronoiBoard / partition(n, diameter, seed, gridStep)` 对外签名）：

1. 平顶正六边形晶格（归一化相邻中心距 = 1，外接圆半径 = 1/√3，内切半径 = 0.5），相邻六边形恰好共边；
2. `bestHexPatch(n, seed)`：枚举晶格原点偏移 `(0, 0.25, 0.5)²` × 6 个旋转角，取「36 条射线圆形覆盖率 = 2×最小覆盖率 + 平均覆盖率」最高的 `n` 个最近格心，使轮廓尽量圆润紧凑；`seed` 决定最终整体旋转角；
3. 以簇外接矩形中心居中，等比缩放到 `0.97 × 圆半径`，统一内缩 `0.008 × 直径` 形成细缝；
4. 单块 `n=1` 仍退化为完整 72 边形圆，保持历史契约。

结果：所有规格面积比 **1.000**，最小内切半径 / 等面积圆半径 ≥ **0.519**（n=3）～**0.758**（n=49），最小内切半径 ≥ 15.6dp（n=64）/ 36.0dp（n=12）。

### 28.3 配套改动

| 文件 | 改动 |
| --- | --- |
| `ui/ActiveGameScreen.kt` | 去掉露出空 crescent 的硬圆形底衬，改为柔和圆形底晕；点击兜底距离 `diameterDp * 0.16f`；块内文本框与图标限制在六边形内切圆内 |
| `core/BoardLayoutStyle.kt` | 更新 `VORONOI` 注释为等面积正六边形蜂窝拼圆 |
| `app/src/test/.../VoronoiGeometryTest.kt` | 新增 5 项 P18 断言：全规格面积比 ≤ 1.02、内切半径一致且 ≥ 0.50×等面积圆半径、顶点在画布内、采样点唯一命中无重叠、细缝退化到最近形心 |
| `tools/e2e_mumu.py` | `adb()` 绑定 `127.0.0.1:<adb_port>`，避免本机出现其它 emulator 时 `more than one device` |

### 28.4 验证

- `run_all_checks.sh → ALL CHECKS PASSED`（225 项单测全绿）。
- MuMu 实跑：数字热身 12 格、进阶 36 格、语文静夜思 12 格长文本，均 3★ / 0 失误；截图 `tools/e2e_board.png`。
