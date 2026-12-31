# 焦点冲锋（focus-charge）

专注力训练 Android App：记住目标顺序，在打乱的棋盘里按序点击，可叠加烟雾、炮弹、闪光、抖动干扰，带计时、失误统计与星级结算。内容与素材全部外挂，新增学科题库、主题皮肤只需加资源文件和配置项，不改核心代码。

## 当前状态

**P11 AI 通识扩充「存储与内存生态」已完成并发布 v1.1.2**（2026-12-31）。把 AI 通识课讲义《存储与内存生态》拆成 10 道顺序点击题，随新版 APK 写入 `pack_ai`（`ai_storage_*`：存储层次、五层产业链、HBM 封装、DDR5 内存条、SSD 组成、写入回收、AI 数据搬运、企业级 SSD 选型、并购时间线、品牌溯源；`tags = AI 通识 + 存储与内存`，`source = AI 通识课·存储与内存生态…`），AI 通识包由 20 题 → **30 题**（`pack_version 1.1.0`），已装 1.1.0/1.1.1 的用户经 GitHub Release 在线升级获得。实测：配置校验 41 JSON / **81 序列** / 0 错 0 警；Python `unittest` **28 项全绿**、JVM 单测 **187 项全绿**（36 类）；release 跨版本升级 `--flow upgrade` 用真实 GitHub 完成 **1.1.0 → 1.1.2** 并保留存档（232.1s）；release `--flow release` **8 行 PASS**（211.7s，含「已是最新版本 v1.1.2」）；debug `--flow full` **18 行 PASS**（11m16s，AI 通识 30 题与新题「存储并购时间线」可见）。发布产物 `dist/focus-charge-1.1.2-release.apk`（1,288,433 bytes，SHA-256 `553b94bc…ee0b`）。

| 文件 / 产物 | 说明 |
| --- | --- |
| `docs/UI_REDESIGN_PROMPT.md` | 优化后的 UI 重做提示词：暖色色板、有机轮廓生成契约、禁用项与不变量 |
| `DESIGN.md` | 完整规划 + §11 P1 … §19 P9（性能实测、发版与回归）+ §20 P10（在线升级设计、实测、踩坑与边界）+ §21 P11（题库扩充为 30 题与 v1.1.2 发布）实现补充与已知边界 |
| `docs/焦点冲锋_工程目录与配置表_v1.0.md` | 原始《工程目录与配置表 v1.0》归档 |
| `CHANGELOG.md` | 版本变更记录 |
| `dist/focus-charge-1.1.2-release.apk` | **P11 最新发布包**（1,288,433 bytes，SHA-256 `553b94bc…ee0b`，v2 签名，GitHub Release v1.1.2 资产，含 `pack_ai` 30 题；已实跑 `--flow release`、`--flow upgrade` 目标） |
| `dist/focus-charge-1.1.1-release.apk` | P10 在线升级验证包（1,286,709 bytes，SHA-256 `12906e18…cfa6`，GitHub Release v1.1.1 资产） |
| `dist/focus-charge-1.1.0-release.apk` | P10 首个带在线升级的发布包（1,286,713 bytes，SHA-256 `88ac9111…ca18`，GitHub Release v1.1.0 资产，`--flow upgrade` 旧版） |
| `dist/version-1.1.2.json` / `dist/version-1.1.1.json` / `dist/version-1.1.0.json` | 更新清单（`make_update_manifest.py` 生成；上传 GitHub 时资产名必须为 `version.json`） |
| `tools/p10_update_*.png` | P10 debug 在线升级实测截图：发现新版本 / 未授权就绪 / 立即安装 / 升级后首页 / 手动检查 / SHA 失败 / HTTP 500 / 已是最新 |
| `tools/p10_upgrade_*.png` / `tools/p10_release_update.png` | P10 release 实跑截图：升级可用 / 就绪 / 升级完成 / release 检查更新已是最新 |
| `dist/focus-charge-1.0.0-release.apk` | P9 正式发布包（1,268,353 bytes，R8 压缩 + v2 签名，已装 MuMu 实跑 `--flow release`；无在线升级逻辑） |
| `app/build/outputs/apk/release/app-release.apk` | 同上的 Gradle 构建原产物（`gradle assembleRelease`） |
| `release/focus-charge-release.jks` | 本地自签 keystore（alias `focuscharge`，口令构建时用环境变量注入，不入库） |
| `app/build/outputs/apk/debug/app-debug.apk` | P9 debug 验证包（16,067,501 bytes，E2E full/single 与 debug 性能对比用） |
| `tools/p9_release_home.png` / `p9_release_packs.png` / `p9_release_board.png` | release 实跑截图：首页（v1.0.0 · 9 包）/ 选包页（已解锁 4/9）/ 热身 12 格棋盘 |
| `tools/p9_release_result.png` / `p9_release_home_after.png` / `p9_release_records.png` | release 实跑截图：结算（新成就：初次专注）/ 首页最近训练与统计 / 记录页 |
| `tools/p8_pack_english.png` / `tools/p8_english_board.png` | 英语包详情（共 10 道题、My Morning 等短句题）与 4 目标 + 干扰卡棋盘 |
| `tools/p8_pack_icon.png` / `tools/p8_icon_board.png` | 图标序列包详情（共 4 道题、植物生长顺序）与 5 张图标卡 + 图标干扰卡棋盘 |
| `tools/p8_packs_unlocked.png` / `tools/p8_ai_detail.png` | 解锁后选包页（已解锁数更新、无「题库准备中」）与 AI 通识包详情（P11 更新为共 30 道题：RAG 全流程 … 存储并购时间线） |
| `tools/p8_ai_board.png` / `tools/p8_ai_result.png` | AI 通识 RAG 全流程 5 目标棋盘与结算浮层 |
| `tools/p7_home.png` / `tools/p7_themes.png` / `tools/p7_theme_dark.png` | 首页（记录/成就/设置三入口）、主题页（8 套 / 3 套已解锁 / 锁定星数条件）、切到护眼深色后全局换色 |
| `tools/p7_achievements.png` / `tools/p7_rest.png` | 成就页（已解锁 1/6，初次专注带日期，其余置灰）、对局中休息提醒浮层 |
| `tools/p6_home.png` / `tools/p6_packs.png` / `tools/p6_packs_bottom.png` | 首页（标题、三项统计、最近训练、入口）、选包页（9 包 / 锁定条件 / 空包 / 已解锁 4/9） |
| `tools/p6_settings.png` / `tools/p6_settings_auto.png` / `tools/p6_records.png` / `tools/p6_records_after.png` | 设置页（三开关 + 档位 + 旋转策略）、记录页（空态→写入后） |
| `tools/p6_pack_number.png` / `tools/p6_pack_chinese.png` / `tools/p6_text_board.png` / `tools/p6_text_result.png` | 包详情（6 档 / 诗文列表）、3×4 诗句棋盘与结算提示 |
| `tools/p6_board.png` / `tools/p6_result.png` / `tools/p6_home_final.png` | 数字热身对局、结算浮层、重启后首页最近训练 |
| `tools/p6_landscape_board.png` / `tools/p6_landscape_result.png` | 旋屏横屏对局（cell=73dp）与横屏结算 |
| `tools/p5_text_select.png` / `tools/p5_text_board.png` / `tools/p5_text_result.png` | P5 文字题阶段截图 |

## 命令表

| 阶段 | 能力 | 命令 | 状态 |
| --- | --- | --- | --- |
| P1 | 一条命令跑全量检查（配置→单测→一致性→APK） | `bash tools/run_all_checks.sh` | 可用 |
| P1 | 配置与内容校验（空题库/缺图/占位图报错，干扰卡池不足告警） | `python tools/validate_content.py` | 可用 |
| P1 | 校验器 + 性能解析器 + 更新清单回归测试（28 项） | `python -m unittest discover -s tools -p "test_*.py" -t tools` | 可用 |
| P1 | 扫描内容包生成注册表 | `python tools/sync_registry.py`（`--check` 只检查） | 可用 |
| P1 | 同步版本号镜像 | `python tools/sync_version.py`（`--check` 只检查） | 可用 |
| P1–P9 | 编译 debug APK / JVM 单测 | `gradle assembleDebug` / `gradle testDebugUnitTest` | 可用 |
| P9 | 性能解析器单测（6 项） | `python -m unittest tools.test_perf -v` | 可用 |
| P9 | 帧率采集（`dumpsys gfxinfo framestats`，可选 debug/release、关卡、低/中/高特效） | `python tools/perf_gfxinfo.py --apk release --level hell --quality high --duration 10 --interval 0.3` | 可用 |
| P9 | 构建正式 release（R8 + 资源收缩 + v2 自签；口令用环境变量注入） | `FC_KEYSTORE_FILE=release/focus-charge-release.jks FC_KEY_ALIAS=focuscharge FC_KEYSTORE_PASSWORD=... FC_KEY_PASSWORD=... gradle assembleRelease --no-daemon` | 可用 |
| P9 | release 包端到端（不可调试：全走 uiautomator 文案，无 `run-as`/`FC_` 日志） | `python tools/e2e_mumu.py --flow release` | 可用 |
| P10 | 生成 / 校验更新清单 `version.json`（版本号取自 `build.gradle.kts`，`apk_url` 只写文件名） | `python tools/make_update_manifest.py --apk dist/focus-charge-1.1.2-release.apk --notes-file dist/release-notes-1.1.2.txt --out dist/version-1.1.2.json`（`--check` 只校验） | 可用 |
| P10 | 发布新版本到 GitHub Releases | 构建 release → 复制 `dist/focus-charge-<ver>-release.apk` → 生成 `dist/version-<ver>.json` → 创建 Release 并上传 APK 与**改名 `version.json`** 的清单（见下方「在线升级与发版」） | 可用 |
| P10 | debug 在线升级全链路 E2E（本机 HTTP 服务 + `adb reverse`，9 步） | `python tools/e2e_mumu.py --flow update`（需 `.e2e/update-target/app-debug-1.1.0.apk` 与 `app-debug-<当前版本>.apk`） | 可用 |
| P10 | release 跨版本在线升级 E2E（真实 GitHub Release + 系统安装器） | `python tools/e2e_mumu.py --flow upgrade`（需 `dist/focus-charge-1.1.0-release.apk`，且 GitHub 最新 Release 为当前源码版本） | 可用 |
| P7 | 重新生成成就图标 PNG / 对局音效 ogg（零第三方依赖，音效编码用系统 ffmpeg） | `python tools/gen_icons.py` / `python tools/gen_sounds.py` | 可用 |
| P8 | 重新生成 `icon_lib` 27 个图标（4 组）与 `icon_lib/index.json`（零第三方依赖，约 2 分钟） | `python tools/gen_icon_lib.py` | 可用 |
| P8 | 全流程端到端（清数据重启 → 首页/主题/设置/记录/选包/包详情/数字对局/成就/语文/旋屏/休息提醒/英语/图标序列/AI 通识/重启保档） | `python tools/e2e_mumu.py`（默认 `--flow full`） | 可用 |
| P8 | 单局回归端到端：数字 6 档或文字/图标题，可带干扰/重玩断言 | `python tools/e2e_mumu.py --flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` | 可用 |
| P5 | 单局端到端：语文包《静夜思》12 格含干扰卡、结算提示、再来一局 | `python tools/e2e_mumu.py --flow single --pack pack_chinese --level cn_poem_jingyesi_001 --level-label 静夜思 --board-shot-wait 3 --verify-replay` | 可用 |
| P7 | 调短休息提醒阈值（仅 debug 包生效，正式包忽略） | `adb shell am start -n com.myhome.focuscharge/.ui.MainActivity --ei fc_rest_sec 5` | 可用 |
| P8 | debug 预置已解锁内容包（逗号分隔，仅 debug 包生效，E2E 用来免打 30★ 验证 AI 通识） | `adb shell am start -n com.myhome.focuscharge/.ui.MainActivity --es fc_unlock_packs pack_ai` | 可用 |

构建环境（本机已验证）：

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Android\jdk-17.0.20.1+1"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:PATH = "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.5-bin\5hry6tgzq0wontdz18qo6fdj9\gradle-8.5\bin;$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:PATH"
gradle assembleDebug
# 产物: app\build\outputs\apk\debug\app-debug.apk

# release（R8 压缩 + 资源收缩 + v2 自签；口令用环境变量注入，不写进仓库/文档）
$env:FC_KEYSTORE_FILE = "release/focus-charge-release.jks"
$env:FC_KEY_ALIAS = "focuscharge"
$env:FC_KEYSTORE_PASSWORD = "<keystore 口令>"
$env:FC_KEY_PASSWORD = "<key 口令>"
gradle assembleRelease --no-daemon
# 产物: app\build\outputs\apk\release\app-release.apk（再复制为 dist\focus-charge-<ver>-release.apk）
```

若 Gradle 报 `insufficient memory`，先结束残留的 `MuMuNxDevice` 进程，再以 `JAVA_TOOL_OPTIONS="-Xmx1536m -XX:+UseSerialGC"` 重跑。

## 在线升级与发版

- **更新通道**：GitHub 公开仓库 `https://github.com/rheet-0527/focus-charge`；App 内清单地址 = `app_config.update_manifest_url` = `https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json`。
- **`version.json` 字段**：`version_code / version_name / apk_url / sha256 / size_bytes / notes`（可选 `published_at`）；`apk_url` 只写文件名，App 解析到清单同目录（同一 Release 的 `latest/download/<文件名>`），保证清单与 APK 同源。
- **发版步骤**：
  1. 升 `app/build.gradle.kts` 的 `versionCode`（必须递增）与 `versionName`，`python tools/sync_version.py` 同步 `app_config.json`。
  2. 构建 release（口令环境变量注入）→ 复制为 `dist/focus-charge-<ver>-release.apk`。
  3. 写更新说明 `dist/release-notes-<ver>.txt` → `python tools/make_update_manifest.py --apk dist/focus-charge-<ver>-release.apk --notes-file dist/release-notes-<ver>.txt --out dist/version-<ver>.json`。
  4. 打 tag `v<ver>` 并 push；创建 GitHub Release，上传 APK 与清单（资产名必须是 `version.json`）。
  5. `curl -L https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json` 自检 version_code / version_name。
- **升级约束**：同包名、同 keystore 签名（证书 SHA-256 `f623bced…18079`）、`versionCode` 递增；首次需在系统页允许「安装未知应用」；1.0.0 无更新逻辑，只能手动安装 1.1.0+ 一次。
- **版本链**：1.0.0（code 1，无更新）→ 1.1.0（code 2，Release v1.1.0，首个带在线升级）→ 1.1.1（code 3，Release v1.1.1）→ 1.1.2（code 4，Release v1.1.2，AI 通识 30 题，当前最新）。
- **题库如何“同步”到 APK**：题库是 APK 的 `assets`（`app/src/main/assets/content_packs/pack_ai/sequences.json`），Gradle 构建时打进包内——**没有服务端内容热更新**，改题必须改 assets、升 `versionCode` 重新构建并按上面步骤发 Release，老用户经在线升级拿到。若新增内容包目录，还要跑 `python tools/sync_registry.py` 更新 `config/content_registry.json`（本次只向已有 `pack_ai` 追加题目，注册表未变，仍为 9 包）。App 内知识只以「顺序点击题 + hint」呈现，没有长文阅读页。题目文本受校验器约束：单题 4–6 项（schema 3–8）、每项 ≤12 汉字且 ≤30 字符、项内不重复。
- debug E2E 用 `--es fc_update_url <url>` 覆盖清单地址（仅 debug 生效）；release 只用 `app_config.update_manifest_url`（schema 强制 `^https://`）。

## 目录速查

```
focus-charge/
├─ DESIGN.md / README.md / CHANGELOG.md / docs/
├─ app/src/main/assets/config/     # 全部 JSON 配置表 + schema/
├─ app/src/main/assets/content_packs/  # pack_*/manifest.json + sequences.json（8 个静态包共 81 题 + 数字生成包；AI 通识 30 题）
├─ app/src/main/assets/icon_lib/   # P8：27 个 96×96 图标（life/nature/space/lab 4 组）+ index.json（tools/gen_icon_lib.py 生成）
├─ app/src/main/assets/sound/      # P7：9 个 ogg 音效（tools/gen_sounds.py 生成）
├─ app/src/main/assets/ui/icon/    # P7：6 张成就徽章 ach_*.png（tools/gen_icons.py 生成）
├─ app/src/main/java/com/myhome/focuscharge/
│  ├─ utils/                      # MiniJson / GameTimer / ScreenAdapt / Haptics / SoundPlayer
│  ├─ data/                       # Profile / ProfileCodec / ProfileLogic / ProfileStore
│  ├─ content/                    # ContentModels / SemVer / ContentRepository / DistractorPicker
│  ├─ core/                       # GameEngine / GameModels / DifficultyMapper / BoardGenerator / ClickValidator / StarCalculator / UnlockEvaluator / SequenceRoundBuilder / NumberGenerator / AchievementEvaluator / RestReminder
│  ├─ disturb/                    # DisturbModels / A11yGuard / DisturbScheduler
│  ├─ theme/                      # ThemeCatalog（8 套主题解析 / 解锁 / 当前主题，纯 Kotlin）
│  ├─ update/                     # P10：UpdateController / UpdateManifest / UpdatePrefs / UpdateFetcher / UpdateDownloader / UpdateInstaller / AndroidUpdateInstaller / Sha256 / UpdateFormat
│  ├─ ui/                         # MainActivity / GameHostScreen / ActiveGameScreen / AppNavigation / GameViewModel / ProfilePresentation / Components / HomeScreen / PackSelectScreen / PackDetailScreen / RecordScreen / SettingsScreen / ThemesScreen / AchievementsScreen / UpdateOverlay / UiPalette / OrganicGeometry / OrganicShapes / WarmBackdrop / DisturbLayer / BoardTextMetrics / SummaryFormatter
├─ app/src/test/java/...           # 187 项 JVM 纯函数单测（36 个测试类，含 ContentAssetsTest 校验正式资产、update/ 31 项）
├─ dist/focus-charge-1.1.2-release.apk  # P11 最新发布包（GitHub Release v1.1.2 资产，AI 通识 30 题）
├─ dist/focus-charge-1.1.1-release.apk  # P10 发布包（GitHub Release v1.1.1 资产）
├─ dist/focus-charge-1.1.0-release.apk  # P10 首个带在线升级的发布包（GitHub Release v1.1.0 资产）
├─ dist/focus-charge-1.0.0-release.apk  # P9 发布包（无在线升级逻辑）
├─ dist/version-1.1.2.json / version-1.1.1.json / version-1.1.0.json  # 更新清单（上传时改名为 version.json）
├─ release/focus-charge-release.jks     # 自签 keystore（口令环境变量注入，不入库）
├─ tools/                          # 校验、注册表/版本同步、make_update_manifest.py、gen_icons.py / gen_icon_lib.py / gen_sounds.py、perf_gfxinfo.py、test_perf.py、test_update_manifest.py、e2e_mumu.py（--flow full|single|release|update|upgrade）
```

运行时存档：`context.filesDir/save/profile.json`（应用私有，不进版本管理）；记录 key 统一为 `{pack_id}:{level_id | sequence_id}`。

## 测试说明与 P11 实测结果

`bash tools/run_all_checks.sh` + `python tools/e2e_mumu.py --flow upgrade` + `python tools/e2e_mumu.py --flow release` + `python tools/e2e_mumu.py`（默认全流程）+ `python tools/e2e_mumu.py --flow single ...`（P10 加入的 debug `--flow update` 与 P9 性能 `perf_gfxinfo.py` 见下方 P10/P9 行与 `DESIGN.md` §19/§20）跑完，2026-12-31 实测：

| 检查 | 实测结果 |
| --- | --- |
| 配置与内容校验 | JSON 41 个、序列 **81** 条、错误 0、警告 0（8 个静态包全部填满、干扰卡池均够用；`pack_ai` 30 题含 10 道存储与内存生态） |
| 校验器 + 性能解析 + 更新清单回归（`unittest`） | **28 项全绿**（`test_validator.py` 17、`test_perf.py` 6、`test_update_manifest.py` 5；`test_positive` 序列数断言更新为 81） |
| JVM 单元测试（JUnit 4） | **187 项全绿**（36 个测试类，0 失败 0 跳过；`ContentAssetsTest` 更新为 81 题 / `pack_ai` 30 题 / 来源断言分段：`llm-radar 知识点` 20 题 + `AI 通识课·存储与内存生态` 10 题且带「存储与内存」标签） |
| Gradle 构建（debug） | `BUILD SUCCESSFUL`，Kotlin 编译 0 警告，APK 15,921,110 bytes（v1.1.2 debug）；`unzip` 包内 `pack_ai` 30 题、`pack_version 1.1.0` |
| P11 release 跨版本升级（`--flow upgrade`） | **PASS**（232.1s，真实 GitHub 网络）：装 `dist/focus-charge-1.1.0-release.apk` → 旧版首启静默发现 v1.1.2（稍后）→ 热身留档 → 设置「检查更新」→ 下载 1.1.2（模拟器到 GitHub CDN 仅几 KB/s，约 3–4 分钟）→ 就绪 → 系统安装器升级 → 1.1.2 首页「最近训练 / 数字冲锋 · 热身」保留 → 再查「当前版本 v1.1.2，已是最新。」；无 FATAL、无 `FC_` |
| P11 release 实跑（`--flow release`） | **8 行 PASS**（211.7s）：首页「v1.1.2 · 内容包 9 个」→ 设置音效开关往返 + 主题页 8 套/3 已解锁 → 记录空态 → 选包 9 包/4 已解锁/`fc_unlock_packs` 无效 → 数字热身 12 格通关 → 设置「检查更新」真实 GitHub → 已是最新 v1.1.2 → 知道了 → 重启保档、无 FATAL、无 `FC_`；截图 `tools/p9_release_*.png`、`tools/p10_release_update.png` |
| P11 Release 构建（1.1.2） | `BUILD SUCCESSFUL`（2m25s），`app-release.apk` **1,288,433 bytes**；`aapt2 dump badging`：`versionCode='4' versionName='1.1.2'`、minSdk 26 / targetSdk 34；`apksigner verify --print-certs` → `Verifies`（v2 scheme true）、证书 SHA-256 `f623bcedd2024fd2591459033ad39465d45dadd7c2165ecf105a33b514f18079`（与 1.0.0/1.1.0/1.1.1 同证书）；`dist/focus-charge-1.1.2-release.apk` SHA-256 `553b94bc0240ec5ec02b238daa329d34659d063bed64c11b2e71c8478f35ee0b` |
| P10 debug 在线升级（`--flow update`，1.1.0 → 1.1.1 时实测） | **9 步 / 10 行 PASS**（250.3s）：旧版 debug 1.1.0 清数据热身写档 → 本机清单发布 1.1.1 → 启动静默检查弹「发现新版本 v1.1.1」→ 未授权「安装未知应用」时下载校验后跳系统授权页，返回变「立即安装」→ 系统安装器升级到 1.1.1，首页「v1.1.1 · 内容包 9 个」，`records/checkin/recent_runs/achievements/unlocked_packs/unlocked_themes` 与升级前完全一致 → 手动检查 v1.9.9 下载/授权往返/稍后 → SHA-256 不一致「安装包校验失败（SHA-256 不一致）」并清理 → HTTP 500「服务器返回 HTTP 500」→ 恢复后重新检查成功 → 「已是最新版本 / 当前版本 v1.1.1，已是最新。」→ 稍后 + 6h 节流：再冷启动不弹但手动可发现；无 FATAL |
| P9 Release 构建（1.0.0 基线） | `BUILD SUCCESSFUL`（1m52s），`app-release.apk` **1,268,353 bytes**；`aapt2 dump badging`：`versionCode=1 versionName=1.0.0`、minSdk 26 / targetSdk 34、label 焦点冲锋；assets config 10 / content_packs 17 / dexopt 2 / icon_lib 28 / particle 5 / sound 9 / theme 8 / ui 6（json/png/ogg 共 83）；`apksigner verify` → `Verifies`（v2 scheme true）；`dist/focus-charge-1.0.0-release.apk` SHA-256 `25ca4cf2…26db3f`（无在线升级逻辑） |
| 性能（`dumpsys gfxinfo framestats`，MuMu，地狱 8×8 64 格，10s 窗口） | 优化前 debug 高特效 **25.1 fps**（janky 242 帧 / 97.58%，p50 42.5ms，p99 337.9ms，slow_draw 242）→ debug 最终高特效 **56.0 fps**（janky 9.57%，p50 42.3 / p90 55.2 / p99 69.1ms）→ **release 高 58.0 fps**（janky 5.79%，p50 24.8 / p90 46.3 / p99 57.4 / max 61.4ms，gfx p50 19 / p90 30 / p99 40ms，missed_vsync 2 / slow_ui 9 / slow_draw 33）、**中 58.4 fps**（janky 5.58%）、**低 57.8 fps**（janky 6.88%）——三档均 ≥50 fps 门槛 |
| 全流程端到端（`--flow full`，debug） | 通过，**18 行 PASS**（17 项断言 + 汇总，历时 11m16s）：首页 → 设置页三开关/低中高档位/方向自动 → 主题页 8 套/已解锁 3 套/深色切换落盘/切回暖陶 → 记录页空态 → 选包页 9 包全部列出、锁定包 15/30/45/60★、无「题库准备中」、已解锁 4/9 → 数字热身 12 格暂停/继续 3★/0 失误/新成就：初次专注/再来一局未误写 → 记录页与首页刷新 → 成就页 1/6 → 语文《静夜思》4 目标+8 干扰卡 → 横屏 `cell=73dp` 续点通关 → 转回竖屏 `cell=102dp` → 休息提醒（`--ei fc_rest_sec 5` 弹出/`FC_REST` 一次/知道了关闭/退出清零）→ 英语 10 题 My Morning → 图标序列植物生长顺序 5 图标卡 + 星数达标解锁包落盘 → `--es fc_unlock_packs pack_ai` 后 AI 通识**共 30 道题**、详情可见新题「存储并购时间线」→ RAG 全流程 5 目标通关写档 → force-stop 重启存档完全一致、无 FATAL |
| 单局回归端到端（`--flow single --verify-disturb-off --verify-replay`，debug） | 通过（P10 时实测 123.9s；P11 仅改题库与断言，未动对局逻辑）：首页→选包→数字冲锋热身，关干扰后零粒子（无 `FC_DISTURB`），恢复后 12 格按序点完 3★/0 失误、写档+打卡+最近局、`再来一局` 重新生成 12 格且不误写、重启保档一致 |

**P11 回归结论**：本次只扩充 `pack_ai` 题库（20 → 30 题）并升版本，未改任何 Kotlin 业务代码/对局逻辑/存档结构；debug 全流程 `--flow full` 覆盖新题可见性（「共 30 道题」「存储并购时间线」）、原有 14 个方向题与六类存档；release `--flow release` 8 行 PASS（首页「v1.1.2 · 内容包 9 个」、「已是最新版本 v1.1.2」），`--flow upgrade` 完成真实 GitHub 1.1.0 → 1.1.2 跨版本升级并保留存档。P10 的 debug 在线升级细节（静默发现/授权门/SHA 失败/HTTP 500/节流）未重复跑，见 `DESIGN.md` §20。

**P10 结论**：加入在线升级（设置页「检查更新」卡、首页 IDLE 阶段更新浮层、新权限与 `update_state.json`）后，debug 全流程 18 行 PASS 与单局回归通过，未破坏原有玩法与存档；release 包行为与 debug 一致且 `FC_*` 日志与 debug 参数均不生效。

**P9 基线**：性能优化与 1.0.0 发版实测见 `DESIGN.md` §19（全流程 17 项断言 10m47s、单局 124.1s、release 7 行 PASS 186.9s、地狱 64 格高特效 release 58.0 fps）——P10/P11 未改动对局/性能路径。

- 配置校验：零第三方依赖 Python 脚本，覆盖 JSON、Schema、id 唯一、items 长度/字数、资源引用、对比度、版本一致性，并为每条文字题预算干扰卡池（不足只告警，运行时留空并记日志）；P7 追加 9 个音效 ogg 必须存在且 ≥500 bytes、成就条件字段白名单、成就图标必须为 ≥32×32 的真实 PNG（拒绝占位图）；P8 追加空静态题库报错、序列 `item.image` 必须存在且为 ≥32×32 PNG、`item_type`（`text`/`image`/`mixed`）校验、`icon_lib/index.json` 图标文件存在 / 名称不重复 / 非占位图；P10 追加 `app_config.update_manifest_url` 可选且必须 `^https://`。
- 单元测试：`content` / `core` / `ui` / `theme` 的纯函数（`AppNavigator`、`ProfilePresentation`、`ThemeCatalog`、`AchievementEvaluator`、`RestReminder`、`GameEngine`、`UnlockEvaluator` 等）均不引用 `android.*`，JUnit 4 在 JVM 上秒级跑完；`ContentAssetsTest` 直接读取 `app/src/main/assets` 校验正式题库与 `icon_lib`（9 包零 issues、71 题全部铺满棋盘 0 shortfall、AI 题覆盖 15 方向且标注 `llm-radar 知识点`、图标序列 20 张干扰卡全带 imagePath）。P10 新增 `update/` 4 个测试类 31 项：清单解析与相对 URL、偏好读写与损坏回退、控制器 18 个状态迁移（静默节流/稍后跳过/缓存复用/进度节流/校验失败/授权门/取消/错误映射）、HTTP 200/302/404/500 与 `.part` 清理（`ServerSocket` 自写 `MiniHttpServer`，因 Android 单测 classpath 无 `com.sun.net.httpserver`）。
- 端到端：MuMu 模拟器 + adb 自动装包；debug 构建输出 `FC_ROUND` / `FC_LAYOUT` / `FC_BOARD` / `FC_DISTURB` / `FC_START` / `FC_RESTART` / `FC_IDLE` / `FC_THEME` / `FC_THEME_UNLOCK` / `FC_ACH` / `FC_REST` / `FC_PACK_UNLOCK`，`input tap` 确定性点击，`uiautomator dump` 定位页面文案，`settings put user_rotation` 触发真实旋屏，最后 `force-stop` 重启比对 `profile.json`，全程截图与 logcat/存档断言，不需要手工点。模拟器同时暴露 `127.0.0.1:16384` 与 `emulator-5554` 两个 adb 设备时 `adb get-state` 会报 `more than one device/emulator`，跑 E2E 时加 `ANDROID_SERIAL=127.0.0.1:16384`（P11 实测方式）；若 MuMu 未启动，脚本会自行拉起并最多等 120s，冷启动慢时等 `mumu-cli info` 显示 `is_android_started=true` 后重跑。
- release 端到端（`--flow release`）：release 不可调试（无 `run-as`、无 `FC_*` 日志），全程以 uiautomator 文案/节点坐标断言；`install_apk()` 对 debug/release 签名冲突自动 `uninstall` 重装并校验 `dumpsys package` 无 `DEBUGGABLE`（防 MuMu adb 假 `Success` 导致误测 debug 包）；数字关卡的点击坐标来自 uiautomator 数字文本中心，等 4s 预览结束后再取。
- 在线升级端到端（`--flow update` / `--flow upgrade`）：`--flow update` 用本机 `ThreadingHTTPServer`（`/version.json` 可切版本/错误码/sha、`/focus-charge-test.apk` 返回调试新包）+ `adb reverse tcp:<port>`，旧版 debug 1.1.0 → 当前源码 1.1.1 走完 9 步（静默发现/授权门/系统安装器/存档比对/手动检查/校验失败/HTTP 500/已是最新/稍后+节流）；`--flow upgrade` 用 `dist/focus-charge-1.1.0-release.apk` → 真实 GitHub 最新 Release；系统安装器由 `complete_system_install()` 轮询 `dumpsys package` 版本号并在需要时点「安装/更新」，每次调起前先 `clean_installer_task()` 清 `com.android.packageinstaller` 残留任务（MuMu 定制安装器旧 `InstallSuccess` 任务会吞掉新安装 intent）。
- 性能测量（`perf_gfxinfo.py`）：安装清数据 → 设置页点低/中/高 → 进关卡等预览 → `dumpsys gfxinfo <pkg> reset` → 按序点击最多 `count-2` 张保持 PLAYING → 10s 后 `dumpsys gfxinfo <pkg> framestats`，解析 `---PROFILEDATA---` CSV 得出帧率/分位；`test_perf.py` 用合成帧数据锁定解析口径。

## 已知边界

1. 仅 Android（minSdk 26），无 iOS 产物。
2. V1.0 无内购、云同步、远程扩展包下载、用户自编题库、非序列类玩法。
3. 8×8 地狱档在 360dp/412dp 竖屏下需棋盘区横向+纵向滚动以保证卡片 ≥ 44dp（MuMu 465dp 宽屏可一屏全展示）；横屏高度不足同样由滚动承接。棋盘高度预算 `BOARD_CHROME_RESERVE_DP = 230` 为经验值，仅在 MuMu 1220×2664 竖屏与横向实测，其他分辨率未逐一验证。
4. 存档仅本机应用私有目录，卸载即丢。
5. 音效已补齐 9 个 ogg（开始 / 倒计时 / 命中 / 失误 / 炮弹掠过 / 结算 / 1–3 星），由 `tools/gen_sounds.py` 合成并经系统 ffmpeg libvorbis 编码；`SoundPlayer` 仍保持缺失文件只打警告不崩溃。MuMu 模拟器静音环境下无听感验证，音效播放仅通过代码路径与日志间接确认。
6. 主题切换已生效：8 套主题（暖陶手作 / 护眼深色 / 护眼浅色免费，水墨国风 10★、实验室 20★、科技数据流 40★、古风卷轴 60★、森林 80★）；累计星数达标后结算时自动写入 `unlocked_themes` 并打 `FC_THEME_UNLOCK`，E2E 仅实测免费主题切换与锁定主题不可选，5 套星数解锁靠单测（`ThemeCatalogTest`）覆盖；未对 8 套主题逐一做对比度回归。
7. 6 项成就按 `achievement_config.json` 条件求值；「地狱挑战者」「零失误大师」等需手动打完对应关卡才能解锁，E2E 实测仅覆盖「初次专注」（首局通关）；成就图标仍为脚本光栅化美术（`gen_icons.py`）。
8. 休息提醒为对局内浮层（基于 `RestReminder` 累计活跃时长，默认 5 分钟，来自 `app_config.rest_reminder_min`），仅在应用内预览/倒数/对局阶段计时，暂停、退出对局、切后台即清零；关闭后本轮不再弹，不支持真系统通知/后台提醒；`fc_rest_sec` 仅 debug 包有效。
9. 设置页「音效/震动/干扰特效」开关、特效档位（低/中/高）与旋转策略（竖屏/自动/横屏）已落盘并生效；特效档位只影响干扰粒子数量与幅度、不改变棋盘与判定，尚无 E2E 数值断言。
10. 可玩内容：数字模式 6 档 + 8 个静态包共 81 题（语文 3、英语 10、图标序列 4、小学科学 8、七年级 8、八年级 8、九年级 10、AI 通识 30，其中 10 道为存储与内存生态）。扩展包按 `UnlockEvaluator.isPackUnlocked`（存档 `unlocked_packs` 命中或规则即时满足）解锁：图标序列 / 英语 / 语文 / 数字免费，小学科学 15★、七年级 30★、AI 通识 30★、八年级 45★、九年级 60★；星数达标后由结算写盘并在选包页即时生效。
11. 文字题干扰卡严格按「同包其他题 → 同 category 包 → icon_lib（27 个图标名称，带 `imagePath`）」选取；全部 81 题干扰池均足够（校验 0 告警），但随机抽取分布未逐包量化统计。
12. 对局在系统返回键/切后台（`onStop` 且处于 PLAYING）时自动暂停保留进度；进程被杀后的对局内进度不恢复（仅存档保留）。
13. 图标渲染已接入（`ActiveGameScreen.rememberAssetBitmap` + 图标卡 / 图标预览条，解码失败回退文字）；`icon_lib` 27 个图标与 4 道图标序列题为脚本生成的极简扁平图形，仅在 MuMu 1220×2664 竖屏截图抽检，未对低分辨率/横屏/深色主题逐一回归。
14. AI 通识 30 题：前 20 题覆盖 `llm-radar` 的 15 个知识方向（每方向 1–2 题、4–6 项，`source` 为人工摘取的 node id 标注，无自动同步）；P11 新增 10 题（`ai_storage_*`，4–6 项）取材自 AI 通识课《存储与内存生态》讲义，覆盖存储层次、产业链、HBM、内存条、SSD 组成/写入回收、AI 数据搬运、企业级 SSD 选型、并购时间线与品牌溯源；受题目字数限制（单项 ≤12 汉字），讲义里的数字/年份只保留在 `hint` 中。包解锁自动落盘 E2E 仅在星数达标时断言，AI 包在 E2E 中用 debug `--es fc_unlock_packs pack_ai` 预置（仅 debug 生效），未实际打满 30★。
15. 全流程 E2E 冷启动受模拟器就绪速度影响耗时较长（P7 起约 15–20 分钟，P8 增加英语 / 图标序列 / AI 通识三步）；`tools/e2e_uia.xml` 为旧脚本遗留，现行脚本不落本地文件。
16. 性能数据只在 MuMu x86_64 1220×2664（宿主 PC 渲染）采集：地狱 64 格、10s 窗口、每种配置单次采样，release 三档 57.8–58.4 fps 存在 ±3 帧波动；未在真机 arm64、其他分辨率/横屏/文字题上测；热身 12 格档未计入（p50 11.9–12.8ms 约 60Hz 满帧，慢帧集中在冷启动/转场）。
17. 未做 Baseline Profile / Macrobenchmark / R8 full mode / ABI 拆分（release 仍含 arm64-v8a + x86_64，1.27MB）；冷启动未优化；janky 5.6%–6.9% 仍主要来自结算/弹层/转场。
18. 签名为本地自签 keystore（有效 10000 天，口令仅构建时环境变量注入，不入库/文档）；丢失 keystore 无法覆盖升级已装版本；未接 Play App Signing，未产出 AAB / 上架。未提供签名环境变量时 release 回退 debug 签名（仅供本地验证，不可分发）。
19. release 实跑（`--flow release`）只覆盖首页、设置开关往返、主题页、记录空态、选包与 debug 参数无效、数字热身 12 格通关+成就提示、首页统计、重启保档、无 FATAL、无 `FC_` 日志；文字题/图标题/旋屏/休息提醒在 release 未逐一实跑（由 debug `--flow full` 覆盖）。
20. 在线升级**不能静默安装**：最终由系统安装器确认（首次需在系统页允许「安装未知应用」）；MuMu Android 15 镜像自动完成安装无需点按钮，真机确认交互未实测；升级时应用被系统重启，未落盘的对局内进度不保留（已保存存档不受影响）。
21. 在线升级依赖 GitHub（`github.com` / `release-assets.githubusercontent.com`）可达；无断点续传、无后台下载、无自动重试退避，失败需用户重试；下载中进程被杀会遗留 `.part` 临时文件；公开仓库任何人可下载源码与 APK，`version.json` 本身无数字签名（依赖 HTTPS 与 APK 的 SHA-256 校验）。
22. 更新包必须同包名、同 keystore 签名（证书 SHA-256 `f623bced…18079`）且 `versionCode` 递增；keystore 丢失则已装用户无法在线升级（只能卸载重装、丢存档）；1.0.0 无更新逻辑，只能手动安装 1.1.0 及以后版本一次。
23. 静默检查 6 小时节流存 `filesDir/update_state.json`：清数据/重装后重置；设备时钟早于 1970-01-01 06:00 或异常回拨时静默检查可能被当成节流跳过（手动检查不受影响）。
24. 在线升级 E2E 只在 MuMu（Android 15 / API 35，x86_64）实测：`--flow update` 依赖本机 HTTP 服务 + `adb reverse` + debug `--es fc_update_url`；`--flow upgrade` 依赖模拟器能访问 GitHub 与 `appops` 授权；真机 arm64 与国产 ROM 安装器拦截（安全检测/纯净模式）未验证。
25. 未做增量更新、渠道灰度、强制更新、版本回滚或 A/B；每次升级整包下载（约 1.2MB）。
26. 题库随 APK 打包（`assets/content_packs`），**无服务端内容热更新**：改题/加题必须升 `versionCode` 重新构建并发 Release，老用户经在线升级或手动装包才能拿到；`pack_version` 仅作内容版本标记，不参与更新判断；App 内无长文阅读页，课程讲义只在外部文档中使用。题库变长会影响包详情页列表滚动与 E2E「共 N 道题」等断言，需同步更新测试与文档（本次 71→81、20→30）。
27. P11 新增的 10 道存储与内存题在模拟器里只验证了「包详情可见（共 30 道题、存储并购时间线）」与 RAG 全流程通关，**未逐题实际开局**；10 道新题的棋盘可铺满、干扰卡不重复由 JVM `ContentAssetsTest` 对全部 81 题的 `SequenceRoundBuilder.build` 断言覆盖。

完整边界与风险见 `DESIGN.md` §8、§9、§17、§18、§19、§20、§21。
