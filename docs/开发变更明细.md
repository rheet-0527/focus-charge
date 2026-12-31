# Changelog

所有显著变更记录在此，格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)。

## [未发布]

### 新增（P12 休息提醒造型轮换 + 题库同步 Runbook，2026-12-31，v1.1.3）
- **休息提醒不再固定为方形卡片**：四种造型按触发序号轮换（圆形 → 五瓣花 → 圆角六边形 → 卵石），每次弹出是「造型主体 + 两圈同形细轮廓 + 环绕圆点 + 胶囊按钮」的组合。
  - `core/RestReminderStyle.kt`：造型枚举（`CIRCLE / BLOSSOM / HEX / PEBBLE`，`label` 中文名），`forIndex(index)` 取模回绕（负数安全），纯 Kotlin，JVM 可测。
  - `ui/RestReminderOverlay.kt`（从 `ActiveGameScreen.kt` 拆出重写）：主体 `CircleShape` / 五瓣花（极坐标 240 点，半径 0.68R–1.0R 的余弦平方，正上方对着一片花瓣）/ 圆角六边形（顶点沿边切 20% + 二次贝塞尔磨圆）/ 卵石（`organicShape("rest-pebble", 0.14f)`）；装饰为同造型两圈轮廓（`side` 与 `side*0.90`）+ Canvas 环绕圆点（圆 8 / 花瓣 5 / 六边形 6 / 卵石 3）+ 高 50dp 的胶囊圆角「知道了」按钮；尺寸 `side = min(300dp, min(maxW, maxH) * 0.84)`、主体 `side * 0.80`，竖屏横屏都居中；配色全部取当前主题 `UiPalette`。
  - 文案（「休息一下」/ `rest_reminder` 配置文案）、触发规则（`RestReminder` 累计活跃时间到阈值弹一次）、关闭行为（点「知道了」本轮不再弹、退出对局清零）均未变。
  - `ui/GameViewModel.kt`：`restReminder` 改为 `StateFlow<RestReminderUi?>`（`message + style`），`restReminderCount` 每次触发递增选造型；debug 日志 `FC_REST sec=… triggered style=<NAME>`。
  - `ui/GameHostScreen.kt`：向浮层传 `style`；`ui/ActiveGameScreen.kt` 移除旧 24dp 通栏卡片的 `RestReminderOverlay`。
- **题库同步 Runbook**：新增 `docs/题库同步步骤.md`（改 `sequences.json`/`manifest.json` → 同步三处硬编码题量断言 → 升 `versionCode`/`sync_version.py` → `run_all_checks.sh` → `assembleRelease` 验包 → `make_update_manifest.py` → 提交打 tag → GitHub Release 上传 APK 与 `version.json` → `--flow upgrade/--flow release/--flow full` 实测 → 文档收尾，附常见问题表）。
- 版本与发布：`versionCode 5 / versionName 1.1.3`，`app_config.app_version` 同步；GitHub Release **v1.1.3**（id 505383766）资产 `focus-charge-1.1.3-release.apk`（1,301,889 bytes，SHA-256 `2fb9d38f1412b743cebf29da4ad8da00a3c5dddbad034da905072711f99590d2`）与 `version.json`（813 bytes，version_code 5）；`latest/download/version.json` 实测 302 → 200 返回 1.1.3。
- E2E（`tools/e2e_mumu.py`）：新增 `--flow rest`（清数据 + `fc_rest_sec 4`，同一进程连续 4 局依次断言 `style=CIRCLE/BLOSSOM/HEX/PEBBLE`、截图 `p12_rest_circle/blossom/hex/pebble.png`、每局只弹一次、知道了关闭）；`--flow full` 的「知道了」改 `scroll=False`、AI 结算改系统返回键退出、进入 AI 通识详情改用 `enter_pack_detail`（单击前先判断当前屏，误入对局则点「退出」恢复，不盲目重点）；`--flow release` 热身 12 次点击合并为一条 shell 命令并按结算实际星数校验首页统计。

### 测试（P12）
- `bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`（251.8s）：配置校验 JSON 41 / 序列 81 / 0 错误 0 警告；`unittest` **28 项全绿**；`sync_version --check` → 1.1.3；注册表 9 包一致；Gradle `BUILD SUCCESSFUL`。
- JVM 单测 **190 项全绿**（37 个测试类，0 失败 0 跳过；新增 `RestReminderStyleTest` 3 项：四种造型循环轮换 / 负数与超大序号回绕 / 标签非空且不重复）；debug APK **15,930,402 bytes**。
- 休息提醒造型轮换 `--flow rest`：**5 行 PASS**（317.8s）——第 1 局 `CIRCLE`、第 2 局 `BLOSSOM`、第 3 局 `HEX`、第 4 局 `PEBBLE`，每次均断言文案「休息一下」「已经练了 5 分钟，休息一下眼睛吧」、`FC_REST` 只打一次、点「知道了」浮层关闭；截图 `tools/p12_rest_*.png`。
- release 跨版本升级 `--flow upgrade`：**PASS**（451.2s，真实 GitHub 网络）——`dist/focus-charge-1.1.0-release.apk` → 旧版静默发现 v1.1.3（稍后）→ 热身留档 → 设置「检查更新」→ 下载 1.3MB（模拟器到 GitHub CDN 慢）→ 系统安装器升级 → 首页 v1.1.3 且「最近训练 / 数字冲锋 · 热身」保留 → 再查「当前版本 v1.1.3，已是最新。」；无 FATAL、无 `FC_`。
- release 实跑 `--flow release`：**8 行 PASS**（588.5s）——首页「v1.1.3 · 内容包 9 个」、设置音效开关往返、主题页 8 套/3 已解锁、记录空态、选包 9 包/4 已解锁/`fc_unlock_packs` 无效、数字热身 12 格通关（本次结算 2★：模拟器慢，uiautomator dump 等待拉长用时，已改为按结算实际星数校验首页「2★ / 1 局 / 1 天」与最近训练）、真实 GitHub 检查更新「已是最新版本 v1.1.3」、重启保档、无 FATAL / 无 `FC_`。
- debug 全流程 `--flow full`：**18 行 PASS**（780s，exit=0）——休息提醒圆形造型（第 9b 步 `FC_REST sec=5.0 triggered style=CIRCLE`、`知道了` 用 `scroll=False` 关闭且不复发）、AI 通识 30 题（RAG 全流程 5 目标通关，结算改用系统返回键退出）、重启保档一致。
- release 构建（1.1.3）：`app-release.apk` **1,301,889 bytes**；`aapt2 dump badging`：`versionCode='5' versionName='1.1.3'`、minSdk 26 / targetSdk 34；`apksigner verify --print-certs` → `exit=0`，证书 SHA-256 `f623bcedd2024fd2591459033ad39465d45dadd7c2165ecf105a33b514f18079`（与 1.0.0–1.1.2 同证书）。
- 坑：`RestReminderUi` 声明 `internal` 再暴露到 public `StateFlow` 编译报错（改 public data class）；MuMu 要用 `mumu-cli control -v 0 launch` 启动（`start` 无效），沙箱会拦其内部 `sc.exe` 但模拟器仍自行启动；`--flow rest` 首版漏 `install_apk(APK)` 跑到设备上的旧 1.1.2（无 `style=` 日志）；浮层「知道了」用 `scroll=True` 定位会在 60Hz 对局里连续滑动 20+ 次、300s 找不到（改 `scroll=False`）；`--flow full` 点「返回选关」偶发命中相邻「再来一局」（改系统返回键退出结算）、点「AI 通识」偶发误入首个关卡（慢 dump 下 `tap_and_expect` 重试重点，落点漂到关卡卡上；改 `enter_pack_detail` 单次点击 + 按当前屏恢复）；GitHub 网络波动时 `git push` 多次 504、`--flow upgrade` 曾因模拟器「连接更新服务器超时」失败，恢复后重跑通过。

### 产物（P12）
- `dist/focus-charge-1.1.3-release.apk`、`dist/version-1.1.3.json`、`dist/release-notes-1.1.3.txt`；`tools/p12_rest_circle.png` / `p12_rest_blossom.png` / `p12_rest_hex.png` / `p12_rest_pebble.png`；`docs/题库同步步骤.md`；`tools/p7_rest.png` 更新为新圆形造型。

### 新增（P11 AI 通识扩充「存储与内存生态」10 题 + v1.1.2 发版，2026-12-31）
- 内容：`pack_ai` 由 20 题扩到 **30 题**，新增 `ai_storage_*` 10 题，`tags = ["AI 通识", "存储与内存"]`、`source = "AI 通识课·存储与内存生态：…"`：
  - `ai_storage_hierarchy_001` 存储层次由快到慢（寄存器缓存 → HBM 显存 → 系统内存 → 固态硬盘 → 机械硬盘 → 磁带归档）
  - `ai_storage_chain_001` 存储产业链五层（原厂造晶圆 → 主控与固件 → 封测与模组 → 品牌与渠道 → 终端应用）
  - `ai_storage_hbm_001` HBM 制造封装流程（DRAM 裸片 → TSV 打孔 → 多层堆叠 → 先进封装 → 与 GPU 合封）
  - `ai_storage_ram_001` DDR5 内存条组成（DRAM 颗粒 → SPD 参数芯片 → RCD 时钟驱动 → PMIC 电源管理 → PCB 贴片组装 → 老化与测试）
  - `ai_storage_ssd_001` 一块 SSD 的组成（NAND 颗粒 → 主控芯片 → 固件 FTL → DRAM 缓存 → PCIe 接口）
  - `ai_storage_ssd_write_001` SSD 写入与回收流程（主控接收写入 → 映射逻辑地址 → 写入空闲页 → 读回校验 ECC → 垃圾回收搬移 → 整块擦除）
  - `ai_storage_data_flow_001` AI 训练数据搬运链路（语料归档 HDD → 对象存储冷层 → SSD 缓存预热 → 系统内存解压 → HBM 显存加载 → GPU 计算消费）
  - `ai_storage_ssd_pick_001` 企业级 SSD 选型步骤（确认 NVMe 接口 → 核对 DWPD 寿命 → 检查掉电保护 → 看稳定延迟 → 匹配 TLC 或 QLC）
  - `ai_storage_history_001` 存储并购时间线（尔必达并入美光 → 东芝存储变铠侠 → 英特尔出售 NAND → Solidigm 成立 → 闪迪从西数分拆）
  - `ai_storage_brand_001` 从品牌追溯到原厂（看颗粒丝印 → 查主控型号 → 查固件方案 → 核对批次评测 → 判断原厂归属）
  - `pack_ai/manifest.json`：`pack_version 1.0.0 → 1.1.0`、`description` 改为「AI 通识 30 题：大模型、RAG、Agent 与存储内存生态」；`sequences.json.updated_at = 2026-12-31`。全部 4–6 项、单项 ≤12 汉字 / ≤30 字符。
  - 内容来源：`ai-general-course/存储与内存生态/` 讲义与一页纸速查卡（工作区课程文档，不随 App 仓库发布）。
- 版本与发布：`versionCode 4 / versionName 1.1.2`，`app_config.app_version` 同步；GitHub Release **v1.1.2**（id 505040203）资产 `focus-charge-1.1.2-release.apk`（1,288,433 bytes，SHA-256 `553b94bc0240ec5ec02b238daa329d34659d063bed64c11b2e71c8478f35ee0b`）与 `version.json`（735 bytes，version_code 4）；`latest/download/version.json` 实测 302 → 200 返回 1.1.2。
- 测试适配：`ContentAssetsTest` 合计 71→81 题、`pack_ai` 20→30 题，来源断言分段（`llm-radar 知识点` 20 题 + `AI 通识课·存储与内存生态` 10 题且带「存储与内存」标签）；`test_validator.py` `sequence_count` 71→81；`e2e_mumu.py` `--flow full` 改「共 30 道题」并断言新题「存储并购时间线」可见、`--flow upgrade` 就绪等待 60s→300s。

### 测试（P11）
- `bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`（112.8s）：配置校验 JSON 41 / 序列 **81** / 0 错误 0 警告；`unittest` **28 项全绿**；`sync_version --check` → 1.1.2；注册表 9 包一致；Gradle `BUILD SUCCESSFUL`。
- JVM 单测 **187 项全绿**（36 个测试类，0 失败 0 跳过）；debug APK **15,921,110 bytes**，包内 `pack_ai` 30 题 / `pack_version 1.1.0` / 10 道 `ai_storage_*`。
- release 跨版本升级 `--flow upgrade`：**PASS**（232.1s，真实 GitHub 网络）——`dist/focus-charge-1.1.0-release.apk` → 下载 1.1.2（模拟器到 GitHub CDN 约 3–4 分钟）→ 系统安装器升级 → 首页 v1.1.2 且「最近训练 / 数字冲锋 · 热身」保留 → 再查「当前版本 v1.1.2，已是最新。」；无 FATAL、无 `FC_`。
- release 实跑 `--flow release`：**8 行 PASS**（211.7s）：「v1.1.2 · 内容包 9 个」、设置/主题/记录/选包（9 包、4/9、`fc_unlock_packs` 无效）、数字热身 12 格、真实 GitHub「已是最新版本 v1.1.2」、重启保档、无 FATAL / 无 `FC_`。
- debug 全流程 `--flow full`：**18 行 PASS**（17 项断言 + 汇总，11m16s）：原全流程零回归；`--es fc_unlock_packs pack_ai` 后 AI 通识「共 30 道题」、包详情可见「存储并购时间线」、RAG 全流程 5 目标通关写档；重启保档一致、无 FATAL。
- release 构建（1.1.2）：`BUILD SUCCESSFUL`（2m25s），`app-release.apk` **1,288,433 bytes**；`aapt2 dump badging`：`versionCode='4' versionName='1.1.2'`、minSdk 26 / targetSdk 34；`apksigner verify` → `Verifies`（v2 scheme true），证书 SHA-256 `f623bcedd2024fd2591459033ad39465d45dadd7c2165ecf105a33b514f18079`（与 1.0.0/1.1.0/1.1.1 相同）。
- 坑：模拟器同时暴露 `127.0.0.1:16384` 与 `emulator-5554` 时 `adb get-state` 报 `more than one device/emulator`，E2E 需带 `ANDROID_SERIAL=127.0.0.1:16384`；MuMu 冷启动超出脚本 120s 等待会直接报「MuMu adb 未就绪」，等模拟器真正起来后重跑即可。

### 产物（P11）
- `dist/focus-charge-1.1.2-release.apk`、`dist/version-1.1.2.json`、`dist/release-notes-1.1.2.txt`；`tools/p8_ai_detail.png` 更新为 30 道题截图。

### 新增（P10 应用内在线升级 + GitHub Releases 发版，2026-12-31，v1.1.0 / v1.1.1）
- **应用内在线升级（方案 1：自建更新通道）**：代码与更新包托管在 GitHub 公开仓库 `rheet-0527/focus-charge`，每个 Release 同时挂 `version.json` 清单与 `focus-charge-<ver>-release.apk`；App 固定从 `https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json` 检查更新（`app_config.update_manifest_url`）。
  - `update/UpdateManifest.kt`：清单解析（`version_code / version_name / apk_url / sha256 / size_bytes / notes`，中文错误提示）与相对 `apk_url` 解析（解析到清单同目录，保证清单与 APK 同一次发布）。
  - `update/UpdatePrefs.kt`：`filesDir/update_state.json` 记 `last_check_ms` 与 `skipped_version_code`；`update/UpdateFetcher.kt` / `UpdateDownloader.kt`：`HttpURLConnection`（自动跟随 GitHub 302），非 2xx 抛 `UpdateHttpException(code)`；下载写 `.part` 临时文件后 rename，16KB 流式缓冲；`update/Sha256.kt` / `UpdateFormat.kt`：SHA-256、字节/百分比格式化。
  - `update/UpdateController.kt`：`StateFlow<UpdateState>` 七态（`Idle / Checking / UpToDate / Available / Downloading / Ready / Failed`）；启动静默检查 6 小时节流、静默「已是最新/失败」不打扰、点「稍后」静默不再提示同版本、手动检查始终请求；下载前缓存复用（同 `versionCode` 且 size+sha256 匹配直接 `Ready`）、进度节流 50 步、`downloadGeneration` 防取消后旧任务改状态、失败清理与中文原因；`install()` 复核 SHA-256、未授权先跳 `ACTION_MANAGE_UNKNOWN_APP_SOURCES` 并保持 `Ready(needsPermission=true)`，`onAppResume()` 刷新。debug 日志 `FC_UPDATE check start / available / up_to_date / check skipped / check failed / download start / download failed / ready / install need_permission / install permission granted / install launched / download cancelled / dismissed`。
  - Android 接入：`AndroidManifest.xml` 增 `INTERNET`、`REQUEST_INSTALL_PACKAGES` 与 `androidx.core.content.FileProvider`（`res/xml/file_paths.xml` 只暴露 `cache-path update/`）；`update/AndroidUpdateInstaller.kt` 用 FileProvider URI + `ACTION_VIEW` + `FLAG_GRANT_READ_URI_PERMISSION|FLAG_ACTIVITY_NEW_TASK`；`src/debug/AndroidManifest.xml` 仅 debug 允许明文 HTTP（E2E 本机服务用），release 只走 HTTPS。
  - UI：`ui/UpdateOverlay.kt` 七态浮层（仅首页 `IDLE` 阶段挂载）；`SettingsScreen`「关于」卡下新增「检查更新」卡（状态副标题 `updateSummary`）；`GameViewModel` 暴露 `updateState` 与 `checkUpdateManual / startUpdateDownload / installUpdate / cancelUpdateDownload / dismissUpdate / retryUpdate / onAppResumed`；`MainActivity.onResume()` 刷新授权；debug `--es fc_update_url <url>` 覆盖清单地址（`BuildConfig.DEBUG` 门禁）。
- 配置：`app_config.json` 新增 `update_manifest_url`，schema 约束可选且必须 `^https://`；`versionCode 2 / versionName 1.1.0`（P10 首个带在线升级的版本）→ `versionCode 3 / versionName 1.1.1`（在线升级目标版本）。
- 工具链：`tools/make_update_manifest.py`（零依赖生成/校验 `version.json`，版本号取自 `build.gradle.kts`，`apk_url` 只写文件名，`--check` 忽略 notes 比对五项）；`tools/test_update_manifest.py` 5 项；`test_validator.py` +2 项（`update_manifest_url` 必填为 https / 可选）。
- E2E（`tools/e2e_mumu.py`）：`--flow update`（debug，本机 `ThreadingHTTPServer` + `adb reverse`，旧版 debug 1.1.0 → 当前源码 9 步）；`--flow upgrade`（release，`dist/focus-charge-1.1.0-release.apk` → GitHub 最新 Release，真实网络）；`--flow release` 增第 8 步「检查更新 → 已是最新」；新增 `complete_system_install`、`clean_installer_task`（清 `com.android.packageinstaller` 残留任务）、`set_install_permission`（appops）、`package_version`、`UpdateServer`。
- GitHub 发布：仓库 `https://github.com/rheet-0527/focus-charge`（main + tag `v1.1.0` / `v1.1.1`）；Release v1.1.0（id 504801467）资产 `focus-charge-1.1.0-release.apk` 1,286,713 bytes + `version.json` 774 bytes；Release v1.1.1（id 504826462）资产 `focus-charge-1.1.1-release.apk` 1,286,709 bytes（SHA-256 `12906e18954e84b2e34c3de08a2984eff5262fe336fc16d890c88e62d17acfa6`）+ `version.json` 549 bytes（version_code 3）。

### 修复（P10）
- `--flow update` 系统安装器显示「已安装应用。」但版本号不变：MuMu 定制安装器上次留下的 `InstallSuccess` 任务还在后台时，新的 `ACTION_VIEW` 安装 intent 被投递到旧任务立即返回（`START_DELIVERED_TO_TOP`），不创建安装会话 → 新增 `clean_installer_task()` 在调起安装器前与安装成功后 `am force-stop com.android.packageinstaller`。
- `appops set … REQUEST_INSTALL_PACKAGES default` 会被系统杀进程 → E2E 改权限前先 `am force-stop` 再改，改完冷启动。
- `--flow upgrade` 旧版 1.1.0 release 首启清数据后会立即触发自带静默检查并弹「发现新版本 v1.1.1」→ 流程改为先等浮层、点「稍后」再进首页与热身。
- 「已是最新」断言精确匹配失败：浮层正文为单节点「当前版本 vX，已是最新。」→ 三处 `expect_text` 改完整正文。

### 测试（P10）
- `bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`（55.0s）：配置校验 JSON 41 / 序列 71 / 0 错误 0 警告；`unittest` **28 项全绿**（`test_validator.py` 17 + `test_perf.py` 6 + `test_update_manifest.py` 5）；`sync_version --check` → 1.1.1；注册表 9 包；Gradle `BUILD SUCCESSFUL`。
- JVM 单测 **187 项全绿**（36 个测试类，0 失败 0 跳过；新增 `UpdateManifestParserTest` 5、`UpdatePrefsTest` 2、`UpdateControllerTest` 18、`HttpUpdateTest` 6）。
- debug 在线升级 `--flow update`：**9 步 / 10 行 PASS**（250.3s）：旧版 1.1.0 写档 → 启动静默检查发现 v1.1.1 → 未授权下载校验跳授权页返回变「立即安装」→ 系统安装器升级到 1.1.1 且六类存档完全一致 → 手动检查 v1.9.9 下载/授权往返/稍后 → SHA-256 不一致拒绝并清理 → HTTP 500 中文错误 → 恢复后重新检查 → 已是最新 → 稍后 + 6 小时节流再启不弹但手动可发现。
- release 跨版本升级 `--flow upgrade`：**PASS**（181.0s）：旧版 release 1.1.0（首启静默发现 v1.1.1 → 稍后）→ 热身留档 → 设置检查更新（真实 GitHub）→ 下载 → 校验 → 就绪 → 系统安装器升级 → 1.1.1 首页且「最近训练 / 数字冲锋 · 热身」保留 → 再查已是最新；无 FATAL、无 `FC_`。
- release 实跑 `--flow release`：**8 行 PASS**（218.7s，含真实 GitHub「检查更新 → 已是最新版本 v1.1.1」）。
- 回归：`--flow full`（debug）**18 行 PASS**（10m57s）；`--flow single --verify-disturb-off --verify-replay` 通过（123.9s）。

### 产物（P10）
- `dist/focus-charge-1.1.1-release.apk`（1,286,709 bytes，SHA-256 `12906e18…cfa6`，v2 签名，证书 SHA-256 `f623bced…18079` 与 1.0.0 相同）；`dist/focus-charge-1.1.0-release.apk`（1,286,713 bytes，SHA-256 `88ac9111…ca18`）；`dist/version-1.1.0.json`、`dist/version-1.1.1.json`；debug 旧/新包 `.e2e/update-target/app-debug-1.1.0.apk`（15,919,222 bytes，未入库）与 `app-debug-1.1.1.apk`（15,919,218 bytes，未入库）。
- 截图 `tools/p10_update_*.png`（available / ready_permission / ready / upgraded / manual / sha_failed / http500 / uptodate）、`tools/p10_smoke.png`、`tools/p10_release_update.png`、`tools/p10_upgrade_available.png` / `p10_upgrade_ready.png` / `p10_upgrade_done.png`。
- `.gitignore`（Gradle/build/keystore/dist/apk/.e2e 等不入库）；`DESIGN.md` 追加 §20。

### 新增（P9 性能优化 + 全量回归 + 发版产物，2026-12-31）
- 性能优化（MuMu 数字冲锋地狱 8×8 64 格高特效 `wall_fps` 25.1 → release 58.0 / debug 56.0）：
  - `GameHostScreen`：tick 从 `delay(50)`（20Hz）改为 `withFrameNanos` 帧驱动（约 60Hz）；宿主只订阅 `snapshot.map { it.phase }` 与 `snapshot.map { it.levelId }`（`distinctUntilChanged` + `collectAsState(initial = …)`）；拆出 `GameBackdrop`（只取 `disturbFrame.shake`）与 `DisturbOverlay`（独立订阅 `disturbFrame`）。
  - `ActiveGameScreen`：`@Immutable BoardUi` + `remember(...)` 包裹棋盘入参、`BoardGrid` 整棵可跳过；`GameHeader` 使用 `elapsedInt` 等稳定值；`@Stable BoardCallbacks` 与 chip 回调整局复用，不再每帧新建 lambda/列表。
  - `OrganicShapes.organicShape` 加 `ConcurrentHashMap` 缓存（`id@warpRatio`）；`UiPalette` 标 `@Immutable`；`DisturbLayer` / `WarmBackdrop` Canvas 加 `graphicsLayer()` 独立绘制层。
  - `GameViewModel`：干扰调试日志节流 `% 10` → `% DISTURB_LOG_EVERY_TICKS`（30 帧约 0.5s 一条）。
- 性能测量：`tools/perf_gfxinfo.py`（`dumpsys gfxinfo framestats` 解析 frames / wall_fps / vsync_fps / janky / frame_ms p50·p90·p99·max / gfx_ms 分位 / missed_vsync / slow_ui / slow_draw；支持 `--apk debug|release --level warmup..hell --quality low|mid|high --duration --interval --keep-emulator --json`，release 用 uiautomator 数字卡坐标代替 `FC_BOARD`）；`tools/test_perf.py` 6 项解析器单测。
- Release 发版：`app/build.gradle.kts` release 开启 `isMinifyEnabled` + `isShrinkResources`（`proguard-android-optimize.txt` + `proguard-rules.pro`），经环境变量 `FC_KEYSTORE_FILE / FC_KEYSTORE_PASSWORD / FC_KEY_ALIAS / FC_KEY_PASSWORD`（或 `-P fc.keystore.*`）在 Gradle 内完成 v2 自签，未提供时回退 debug 签名；新增本地 keystore `release/focus-charge-release.jks`（alias `focuscharge`）与发布产物 `dist/focus-charge-1.0.0-release.apk`（1,268,353 bytes，debug 16,067,501 bytes，体积降到 7.9%）。
- `tools/e2e_mumu.py`：新增 `install_apk()`（识别签名冲突并卸载重装）、`--flow release`（`_launch_release` 安装后校验无 `DEBUGGABLE`、`_release_digits` 从 uiautomator 数字卡中心坐标点击）七步断言：首页（含「v1.0.0 · 内容包 9 个」）→ 设置音效开关往返 + 主题页 8 套/已解锁 3 套/使用中 → 记录页空态 → 选包 9 包/已解锁 4/9/锁定包 30★ 不可进、`--es fc_unlock_packs pack_ai` 在 release 无效 → 数字热身 12 格通关（`完成！/再来一局/新成就：初次专注`）→ 首页最近训练/3 星/1 局/1 天 → 重启保档 + 无 FATAL + 全程无 `FC_` 日志。

### 修复
- **release 测量实际测到的是 debug 包**：MuMu 的 adb 在签名冲突时会先打印假的 `Success: streamed …` 再打印 `Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]`，`install -r` 静默失败、设备上仍是 debug 包（首轮「release 53.4 fps」实为 debug）。修复：`install_apk()` 先排除 `Failure/INSTALL_FAILED` 再认 `Success`，冲突时 `uninstall` 重装；`_launch_release()` 安装后查 `dumpsys package` 必须无 `DEBUGGABLE`；重测真 release 高/中/低 = 58.0 / 58.4 / 57.8 fps。
- **优化后对局不渲染（phase 永远 IDLE）**：`derivedStateOf { vm.snapshot.value.phase }` 监听非 Compose 状态 `StateFlow` 不会重算，改为 `snapshot.map { … }.distinctUntilChanged().collectAsState(initial = …)`（`GameBackdrop` 同理改 `disturbFrame.collectAsState()`）。
- **release E2E 热身未通关**：`_release_digits()` 在 4s 预览期就取到数字卡，随后的点击被忽略 → 进关后先 `time.sleep(5.0)` 再取坐标点击。
- **release E2E 首页「最近打卡」匹配失败**：打卡行是单个 `Text("连续打卡 X 天 · 最近打卡 …")`，`locate` 只做精确匹配；统计数字需按节点列表计数（`visible_texts` 为集合）→ 改 `visible_texts` 子串断言 + `parse_nodes` 计数。
- 删除含明文口令的 `keystore.properties`，统一改为构建命令环境变量注入（文档不记录口令）。

### 性能
- 同一 MuMu x86_64 1220×2664，数字冲锋地狱 64 格，10s 采样窗口（`dumpsys gfxinfo framestats`）：

| APK / 特效 | frames | wall_fps | vsync_fps | janky | frame_ms p50/p90/p99/max | gfx_ms p50/p90/p99 |
| --- | --- | --- | --- | --- | --- | --- |
| debug 优化前（高） | 248 | 25.1 | 25.3 | 97.58% | 42.5 / 232.7 / 337.9 / 360.1 | — |
| debug 最终（高） | 554 | 56.0 | 53.7 | 9.57% | 42.3 / 55.2 / 69.1 / 73.6 | 22 / 34 / 48 |
| release（高） | 570 | 58.0 | 55.8 | 5.79% | 24.8 / 46.3 / 57.4 / 61.4 | 19 / 30 / 40 |
| release（中） | 573 | 58.4 | 55.3 | 5.58% | 32.0 / 48.2 / 54.8 / 57.7 | 19 / 28 / 44 |
| release（低） | 567 | 57.8 | 51.7 | 6.88% | 32.1 / 63.9 / 68.7 / 71.9 | 18 / 32 / 46 |

### 测试
- 配置校验：JSON 41 / 序列 71 / 0 错误 / 0 警告；校验器 + 性能解析 `unittest` **21 项全绿**（原 15 + `test_perf.py` 6）。
- JVM JUnit **156 项全绿**（32 个测试类，0 失败 0 跳过）。
- Gradle：`bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`；debug APK 16,067,501 bytes。
- Release E2E `--flow release`：MuMu 实跑 **7 行 PASS**（186.9s），无 FATAL、无 `FC_` 日志，`--es fc_unlock_packs` 无效；截图 `tools/p9_release_*.png`。
- MuMu `--flow full`（debug 回归）：**17 项断言 PASS**（18 行 `[PASS]`，10m47s），首页/设置/主题/记录/选包/热身/成就/静夜思/横屏重排/旋屏保状态/休息提醒/英语/图标序列/AI 通识/重启保档全部通过，无 FATAL。
- MuMu `--flow single --verify-disturb-off --verify-replay`（debug 回归）：通过（124.1s），关干扰零粒子、12 格 3★/0 失误、再来一局不误写、重启保档一致。

### 产物
- `dist/focus-charge-1.0.0-release.apk`（1,268,353 bytes，SHA-256 `25ca4cf297b1890524980985673a7a99bb453d7cea9a28d5f39760226c24db3f`，v2 签名，DN `CN=FocusCharge, OU=Personal, O=MyHome, L=Local, ST=Local, C=CN`，证书 SHA-256 `f623bcedd2024fd2591459033ad39465d45dadd7c2165ecf105a33b514f18079`）。
- `app/build/outputs/apk/debug/app-debug.apk`（16,067,501 bytes）；截图 `tools/p9_release_home.png`、`p9_release_settings.png`、`p9_release_board.png`、`p9_release_result.png`、`p9_release_home_after.png`、`p9_release_records.png`；`DESIGN.md` 追加 §19。

### 新增（P8 内容包接入：题库 + icon_lib + 图标渲染 + 包解锁，2026-12-31）
- 题库补齐（6 个静态包 66 道新题，全部静态题合计 **71 道**）：
  - `pack_english` 10 题（My Morning、In the Library、Weekend in the Park、Four Seasons、Healthy Habits、Asking the Way、Protect the Earth、A Story Book、Dream Job、Mid-Autumn Festival，均 4 项短句排序）；
  - `pack_science_primary` 8 题（青蛙生命周期 6、蝴蝶生命周期 4、植物生长 5、草地食物链 4、海洋食物链 5、家蚕生命周期 5、鸡蛋孵化 4、水循环 5）；
  - `pack_grade7` 8 题（保留 `bio7_microscope_001`，新增制作临时装片、种子萌发、地图判读、等高线判读、秦统一 6 项、丝绸之路、冲突解决）；
  - `pack_grade8` 8 题（平面镜成像、凸透镜成像、水的沸腾、测密度、绿叶淀粉 6 项、长征 6 项、改革开放、辛亥革命）；
  - `pack_grade9` 10 题（保留 `chem9_oxygen_prepare_001`，新增制 CO₂、配制溶液、炼铁、电解水、中和反应、欧姆定律 6 项、测电功率、一元二次方程、中国近代史事件）；
  - `pack_icon_seq` 4 题（`item_type: "image"`）：植物生长顺序 5 项、蝴蝶的一生 4 项、水循环顺序 5 项、月相变化顺序 4 项。
- `pack_ai` **20 道 AI 通识题**：知识点取自 `llm-radar/core/knowledge.py` 的 15 个方向（大模型基础、显存与硬件、部署架构、算子优化、并发与容量、模型调优、稳定性排障、数据处理实战、RAG 与检索实战、知识库与推理、提示词工程、Agent 与智能体、多模态、推荐系统、评估与监控），每方向至少 1 题（rag / tuning / knowledge / agent / eval 各 2 题），每题 4–6 个流程步骤，`source` 标注 `llm-radar 知识点：<node ids>`，`tags` 为「AI 通识」+ 方向名，`skin_tag tech`。
- `tools/gen_icon_lib.py`（零第三方依赖，复用 `gen_icons.py` 的光栅化与形状函数）：生成 `assets/icon_lib/<group>/<name>.png` 共 **27 个 96×96 RGBA 图标**（life 9：种子/嫩芽/幼苗/花朵/果实/卵/毛毛虫/蛹/蝴蝶；nature 6：太阳/云/雨/河流/大海/树；space 6：新月/上弦月/满月/下弦月/地球/火箭；lab 6：烧杯/烧瓶/显微镜/磁铁/电池/温度计）与 `icon_lib/index.json`（id 形如 `life_seed`）。
- 图标渲染：`ActiveGameScreen` 新增 `rememberAssetBitmap(path)`（assets → `BitmapFactory` → `ImageBitmap`，失败返回 null）；图标序列题预览条逐项显示 28dp 图标 + `→`；`OrganicBoardCard` 支持 `imagePath`（Column：图标 `sizeDp*0.40` + 标签 `coerceIn(11f,15f)`、`maxLines=2`），`SequenceRoundBuilder` 的 `CardItem.imagePath` 透传到棋盘。
- 包解锁：`UnlockEvaluator.isPackUnlocked(packId, rule, profile)`（存档 `unlocked_packs` 命中或规则即时满足）；`GameViewModel` 结算时把新解锁的包写入 `unlocked_packs`（`FC_PACK_UNLOCK ids=…`，与记录/主题/成就同一次 `store.save`）；debug 构造参数 `debugUnlockPacks` 与 `MainActivity` 的 `--es fc_unlock_packs pack_ai`（逗号分隔，仅 debug 生效，打 `FC_PACK_UNLOCK debug=…`）。
- 校验器：`validate_content.py` 空静态题库改为错误；序列项 `image` 必须存在且为 ≥32×32 PNG；`item_type` 白名单（`text`/`image`/`mixed`）与 image 必填校验；`icon_lib/index.json` 校验文件存在、名称不重复、PNG ≥32×32、库为空报错。`test_validator.py` 新增 5 项（共 15 项）；`test_distractor_pool_warning` 先清空 `icon_lib/index.json` 以保持「池不足告警」可测。
- 单测：新增 `content/ContentAssetsTest`（5 项：正式资产 9 包零 issues + icon_lib 27 图标 / 静态包非空合计 71 题 / AI 题覆盖 15 方向且 `source` 以 `llm-radar 知识点` 开头 / 图标序列每项有图且 `icon_life_plant_001` 25 格 20 张干扰卡全带 imagePath / 71 题全部铺满棋盘 0 shortfall）；`UnlockEvaluatorTest` +1（共 5 项）；`ContentRepositoryTest` 更新英语包与 icon_lib 断言。
- `tools/e2e_mumu.py`：选包页断言无「题库准备中」；新增 9c 三步（英语 10 题 My Morning 4 目标通关写档 / 图标序列植物生长顺序 5 图标卡通关写档并在 ≥15★ 时断言小学科学落盘 / `--es fc_unlock_packs pack_ai` 后进入 AI 通识 20 题并通关 RAG 全流程 5 目标）；休息提醒步骤改为先用日志等 `FC_REST` 再宽限 40s 等文案（见修复）。

### 修复
- **P8 E2E 休息提醒步骤偶发「未出现预期文案: 休息一下」**：对局中 50ms tick 让 `uiautomator dump` 每次都要等约 10s 空闲超时，16s 等待只够 1–2 次 dump，模拟器变慢时漏采到浮层（日志里 `FC_REST triggered` 实际已打出）。修复：先 `wait_log_contains("FC_REST", timeout=16)` 确认弹窗已触发，再 `expect_text("休息一下", timeout=40)` 与 `expect_text("已经练了 5 分钟，休息一下眼睛吧", timeout=20)`。
- P8 单测/校验器：`ContentAssetsTest` 误断言每包 ≥4 题（语文包仅 3 首古诗）→ 改 `isNotEmpty()`；`ContentRepositoryTest` 旧断言「英语包为空」→ 改为 10 题首题与 icon_lib 27；`gen_icon_lib.py` 的 `icon_river` 初版越出圆角遮罩 → 改在 `badge` mask 内绘制并重生成。

### 测试
- 配置校验：JSON 41 / 序列 71 / 0 错误 / 0 警告；校验器 `unittest` **15 项全绿**。
- JVM JUnit **156 项全绿**（32 个测试类；P8 新增 6 项：ContentAssetsTest 5、UnlockEvaluatorTest 1）。
- Gradle：`BUILD SUCCESSFUL`，Kotlin 编译 0 警告；`bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`。
- MuMu E2E `--flow full` 通过（**17 项断言 PASS**，含收尾汇总 18 行 `[PASS]`，历时 14m16s）：选包页 9 包全部列出、无「题库准备中」、已解锁 4/9；英语 10 题 `My Morning` 4 目标通关写档；图标序列 4 题 `植物生长顺序` 5 图标目标卡通关写档；`--es fc_unlock_packs pack_ai` 后选包页「已解锁 5 / 9 个内容包」、AI 通识 20 题 `RAG 全流程` 5 目标通关写档（5.3s / 0 失误 / 3★）；其余 P6/P7 断言（主题、设置、记录、成就、静夜思、横屏重排、旋屏保状态、休息提醒、重启保档）全部保持通过，无 FATAL。
- MuMu E2E `--flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` 冷启动通过（2m08s）。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,873,608 bytes）；截图 `tools/p8_pack_english.png`、`p8_english_board.png`、`p8_pack_icon.png`、`p8_icon_board.png`、`p8_packs_unlocked.png`、`p8_ai_detail.png`、`p8_ai_board.png`、`p8_ai_result.png`；`DESIGN.md` 追加 §18。

### 新增（P7 主题 + 音效 + 成就 + 打卡 + 休息提醒，2026-12-30）
- `theme/ThemeCatalog.kt`（纯 Kotlin，仅依赖 `data.Profile` 与 `utils.MiniJson`）：解析 `theme_config.json` 8 套主题（`warm_terracotta`/`default_dark`/`default_light` 免费，`ink` 10★、`lab` 20★、`tech` 40★、`history` 60★、`forest` 80★）；`isUnlocked`（存档 `unlocked_themes` 命中或累计星数条件满足）、`newlyUnlocked`、`resolve(profile)`（所选已解锁→默认→首个已解锁→内置兜底）、`options(profile)`→`ThemeOption(id,name,unlocked,selected,unlockHint,swatches)`；`UiPalette.fromTheme(theme, disturbColors)`；`MainActivity` 按 `vm.theme` 动态取色，切换打 `FC_THEME id=…`。
- `core/AchievementEvaluator.kt`：`AchievementDef` / `RunOutcome(packId, levelId, cellCount, stars, errors, disturbProfile, disturbEnabled)` / `parse` / `isSatisfied` / `evaluate(profile, defs, outcome, packTotals)`（只返回新解锁）、`progress`；覆盖 `clear_count`、`stars_total`、`streak_days`、`zero_mistake`（按 `min_level` 映射到 `LEVEL_CELLS` 12/20/25/36/49/64）、`level_clear`、`pack_clear`、`disturb_clear`（默认 `min_profile=medium`，需开启干扰且档位 ≥ 阈值）。结算写 `achievements[id]=today`，浮层显示「新成就：…」，debug 打 `FC_ACH unlock=…`。
- `core/RestReminder.kt`：`tick(nowMs, active)` 只在活跃期累计、非活跃断链不补扣、单次间隔钳制 2000ms、阈值只触发一次、`reset()` 清零；`GameViewModel` 阈值取 debug 额外参数 `fc_rest_sec` 或 `app_config.rest_reminder_min × 60`（默认 5 分钟），文案取 `ui_config.texts.rest_reminder`。
- 音效：`tools/gen_sounds.py`（标准库合成 PCM + 系统 ffmpeg libvorbis `-q:a 4`）生成 9 个 ogg 到 `assets/sound/`：`click_ok`/`click_error`/`countdown_tick`/`game_start`/`game_end`/`star_1`/`star_2`/`star_3`/`shell_pass`；`GameViewModel.dispatchFeedback` 接入 PREVIEW_START→GAME_START、FINISH→GAME_END + STAR_n、炮弹消失→SHELL_PASS。
- 成就图标：`tools/gen_icons.py`（纯 Python 3× 超采样光栅化 + zlib PNG 写出，96×96 RGBA）生成 `assets/ui/icon/ach_*.png` 6 张（first 靶心、zero 对勾、hell 星芒、streak7 七点环+星、g9 叠书、ai 节点网络）。
- 页面：`ui/ThemesScreen.kt`（8 套主题卡、4 色 swatch、使用中/点击使用/已锁定 + 解锁条件）、`ui/AchievementsScreen.kt`（6 枚徽章、已解锁日期/未达成、未解锁置灰）、`HomeScreen` 第二行改为记录/成就/设置三入口、`SettingsScreen` 新增「外观 · 主题皮肤 / 当前：X · 共 8 套」卡、`ActiveGameScreen` 结算浮层新增「新成就：…」并在文件末尾新增 `RestReminderOverlay`（「休息一下 / 知道了」）、`GameHostScreen` 顶层渲染休息浮层；`AppNavigator` 新增 `AppScreen.Themes`、`AppScreen.Achievements`。
- `GameViewModel`：新增 `theme` / `newAchievements` / `restReminder` StateFlow、`setTheme`（未解锁/未知返回 false）、`syncTheme`、`dismissRestReminder()`、`restOverrideSec` 构造参数；`applyStarted`/`backToIdle` 复位休息计时与成就提示；`saveResultIfNeeded` 结算后写入新解锁主题 `unlocked_themes`（打 `FC_THEME_UNLOCK`）与成就。
- `ProfilePresentation`：新增 `AchievementView`、`achievementViews(profile, defs)`、`unlockedAchievementCount(profile, defs)`。
- 校验器：`validate_content.py` 新增 9 个音效 ogg 必需且 ≥500 bytes、成就条件类型枚举与必填字段白名单、成就图标必须存在且为 ≥32×32 的真实 PNG（拒绝占位图）；`test_validator.py` 新增 3 项（共 10 项）；`e2e_mumu.py` 扩展主题页、成就页、休息提醒三步断言（`--flow full` 14 项断言）。

### 修复
- **退出对局后对局「回弹」且休息提醒重复触发**：`GameViewModel.backToIdle()` 只把 `_snapshot` 置为 IDLE，从未复位 `GameEngine` 内部 `phase/level`；`GameHostScreen` 的 50ms tick 循环在 phase 切换瞬间再调一次 `vm.tick()`，`engine.tick()` 把残留的 PLAYING 快照写回 `_snapshot`，界面弹回对局、休息计时从 0 重新累计到 5s 再弹提醒（日志显示 `FC_IDLE` 后 5.0s 再 `FC_REST` 且无新 `FC_START`）。修复：`GameEngine` 新增 `reset()`（清档位/棋盘/计时/最后事件，回到 IDLE），`tick()` 在 IDLE 或 level 为空时早退；`GameViewModel.backToIdle()` 改调 `engine.reset()`，`tick()` 在快照已 IDLE 时直接 return。补 2 条 `GameEngineTest` 回归。
- P7 单测编译/断言：`AchievementEvaluatorTest` 多传一个日期参数 → 删除；`ThemeCatalogTest` 的 `unlock.value` 由 `MiniJson` 解析为 Double，断言改 `(Number).toInt()`。

### 测试
- 配置校验：41 JSON / 5 序列 / 0 错误 / 7 警告（与 P5 一致）；校验器 `unittest` **10 项全绿**。
- JVM JUnit **150 项全绿**（31 个测试类；P7 新增 33 项：`ThemeCatalogTest` 9、`AchievementEvaluatorTest` 12、`RestReminderTest` 6、`AchievementPresentationTest` 3、`AppNavigatorTest` +1、`GameEngineTest` +2）。
- Gradle：`BUILD SUCCESSFUL`，Kotlin 编译 0 警告；`bash tools/run_all_checks.sh` → `ALL CHECKS PASSED`。
- MuMu E2E `--flow full` 通过（14 项断言，约 20 分钟）：主题页 8 套/已解锁 3 套、锁定主题（水墨国风 10★、森林 80★）点击无效、护眼深色切换 `FC_THEME id=default_dark` 并落盘、切回暖陶手作；首局通关写档 + 结算「新成就：初次专注」+ `FC_ACH unlock=first_clear` + 达成日期与打卡同日；成就页 1/6、其余置灰；休息提醒 `fc_rest_sec=5` 弹出/`FC_REST`/「知道了」只触发一次/退出清零重进不再触发；其余 P6 断言（选包、静夜思、横屏重排、旋屏保状态、重启保档）全部保持通过。
- MuMu E2E `--flow single --pack pack_number --level warmup --level-label 热身 --verify-disturb-off --verify-replay` 冷启动通过（约 4 分 22 秒）。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,858,410 bytes）；截图 `tools/p7_home.png`、`p7_themes.png`、`p7_themes_bottom.png`、`p7_theme_dark.png`、`p7_achievements.png`、`p7_rest.png`；`DESIGN.md` 追加 §17。

### 新增（P6 完整 UI 导航与闭环，2026-12-30）
- `ui` 导航：`AppNavigation.kt`（`AppScreen.Home/Packs/PackDetail(packId)/Records/Settings`、`NavState(current, backStack)`、`AppNavigator.open/back/home` 纯函数）；对局由 `GameSnapshot.phase` 驱动、不占导航栈，从包详情开局退出后自然回到包详情；`GameHostScreen` 用 `BackHandler` 分派（PLAYING→pause、PAUSED→resume、其他非 IDLE→backToIdle、canGoBack→navigateBack、否则退出应用）。
- 新页面：`HomeScreen`（标题、三项统计、最近训练、开始训练/记录/设置入口、版本与包数）、`PackSelectScreen`（9 包列表、锁定条件文案、空包「题库准备中」、已开场次 `played/total`、「已解锁 x / 9 个内容包」）、`PackDetailScreen`（数字包 6 档、文字包题目列表、点击开局）、`RecordScreen`（累计数据、最佳记录、最近训练）、`SettingsScreen`（音效/震动/干扰开关、特效档位低/中/高、旋转策略竖屏/自动/横屏、关于）；全部沿用暖陶有机轮廓。
- 通用组件 `Components.kt`：`OrganicChip`、`OrganicProgress`、`OrganicCard`、`OrganicButton`、`ScreenHeader`、`SectionTitle`、`HintCard`。
- 展示纯函数 `ProfilePresentation.kt`：`totalStars/totalRuns/unlockHint/recordTitle/recordViews/recentRunViews/latestRun/packProgress/formatSeconds/formatRunAt`，记录 key 仍为 `{pack_id}:{level_id|sequence_id}`。
- `GameViewModel`：`nav` StateFlow、`navigateTo/navigateBack`、`updateSettings(transform)`（合并→落盘→刷新→干扰帧重算）、`toggleSound/toggleVibration/toggleDisturb`、`setQuality`、`setOrientation`、`appVersion`。
- 对局页 `ActiveGameScreen.kt`（从旧宿主拆出）：顶栏新增「暂停」与 `PausedOverlay`（已暂停 / 继续训练 / 重新开始 / 退出对局），原「选关」文案改为「退出」；`BOARD_CHROME_RESERVE_DP = 230` 固定顶栏与预览条高度预算避免格尺寸跳变；棋盘支持横/纵滚动并在关卡或屏幕变化时归零；顶栏按钮行可横向滚动。
- 旋屏保全：`AndroidManifest.xml` 改 `screenOrientation="unspecified"` 并在 `configChanges` 补 `smallestScreenSize`；`MainActivity` 按 `profile.settings.orientation`（portrait/landscape/auto）经 `requestedOrientation` 应用方向并用 `lifecycleScope + repeatOnLifecycle(STARTED)` 跟随设置变化；`onStop` 且处于 PLAYING 时自动 `pause()`。
- `utils/ScreenAdapt.compute` 增加可选 `screenHeightDp` 与 `reservedHeightDp`，取宽高约束较小值并保底 `minCellDp`，新增 `BoardLayout.needsVerticalScroll`；不传高度时保持旧行为。
- debug 日志：`FC_LAYOUT rows= cols= cell= gap= boardW= boardH= w= h= landscape=`（进入 PLAYING 及布局/旋屏变化时输出）；`FC_BOARD` 重出；`FC_ROUND/FC_EVENT/FC_DISTURB` 不变。
- `tools/e2e_mumu.py` 重写为双流程：`--flow full`（默认）清空应用数据跑全流程 12 项断言；`--flow single` 保留原有单局参数（`--pack/--level/--verify-disturb-off/--verify-replay/--expect-disturb/--board-shot-wait`）并改为经首页→选包→包详情开局、设置页切干扰；新增 `tap_and_expect`/`locate`/`wait_profile`/`set_rotation`/`toggle_setting` 等辅助，`dump_tree` 改为 `exec-out cat` 读回，不再落本地临时文件。

### 修复
- 冷启动 E2E 点击偶发不生效 → 导航点击改用 `tap_and_expect` 重试，`tap_text` 等待增至 0.55s；`ensure_emulator` 轮询 `get-state=device`、`sys.boot_completed=1`、`pm path android`；`launch_fresh` 读档失败重试至 20s。
- 对局计时动画导致 `uiautomator dump` 偶发 `could not get idle state` 并读到设备残留上一屏 XML → 仅在输出含 `dumped to` 时读回，否则重试（最多 6 次），失败抛错。

### 测试
- 配置校验：41 JSON / 5 序列 / 0 错误 / 7 警告（与 P5 一致）；校验器 `unittest` 7 项全绿。
- JVM JUnit **117 项全绿**（27 个测试类；P6 新增 19 项：AppNavigatorTest 6、ScreenAdaptHeightTest 4、ProfilePresentationTest 9）。
- Gradle：`BUILD SUCCESSFUL`（30s），Kotlin 编译 0 警告；`bash tools/run_all_checks.sh` `ALL CHECKS PASSED`。
- MuMu E2E `--flow full` 两次通过（加固前后各 12 项 PASS，约 8 分钟）：首页/设置写入、记录空态、选包 9 包锁定与空包文案、数字热身暂停/继续与通关写档、再来一局不误写、记录与首页刷新、静夜思 4+8 干扰卡、横屏重排 `cell=73dp gap=8 boardH=235`（竖屏 102dp）、已点 t1/t2 进度保留续点通关、转回竖屏恢复、重启后存档完全一致、无 FATAL。
- MuMu E2E `--flow single --verify-disturb-off --verify-replay` 冷启动通过。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,760,567 bytes）；截图 `tools/p6_home.png`、`p6_packs.png`、`p6_packs_bottom.png`、`p6_settings.png`、`p6_settings_auto.png`、`p6_records.png`、`p6_records_after.png`、`p6_pack_number.png`、`p6_pack_chinese.png`、`p6_board.png`、`p6_result.png`、`p6_text_board.png`、`p6_text_result.png`、`p6_landscape_board.png`、`p6_landscape_result.png`、`p6_home_final.png`，另刷新 `e2e_select.png`、`e2e_result.png`；`DESIGN.md` 追加 §16。

### 新增（P5 content 层与文字题，2026-12-30）
- `content`：`ContentModels` / `SemVer` / `ContentRepository` / `DistractorPicker` —— 以 `content_registry.json` 为唯一入口按 `order` 加载 manifest 与 sequences，单包/单序列损坏只跳过并记 `issues`；`min_app_version` 语义比较；生成包生成器名校验；`icon_lib` 解析；干扰卡严格按「同包其他题 → 同 category 包 → icon_lib」选卡并剔除目标/重复文本，池不足返回可用项。
- `core`：`SequenceRoundBuilder`（items 数量映射档位 + `board_override`/`preview_sec`/`support_disturb`，目标 `t1..tN` + 干扰 `x1..xM`，`shortfall` 缺口）；`NumberGenerator`（读 `pack_number.generator` 的 `start/step/order`，回退 1..N）；`BoardGenerator.numberTargets` 支持 `start/step/descending`。
- `ui`：`GameViewModel` 接入 `ContentRepository`、`startSequence`、`restart`（数字/文字分派）、`isPackUnlocked`（统一 `UnlockEvaluator`）；选关页新增「文字题」区（已解锁题卡、锁定包解锁条件、空包提示）；结算展示文字题 `hint` 并按 `{packId}:{levelId}` 取最佳记录；`BoardTextMetrics` 让文字卡片字号随字符数与格子自适应（数字保持原字号）。
- 内容：`pack_chinese` 补入《春晓》《登鹳雀楼》，使《静夜思》3×4 棋盘 8 张干扰卡全部来自同包。
- 工具：`validate_content.py` 新增文字题干扰卡池预算告警；`test_validator.py` 新增对应回归（共 7 项）；`e2e_mumu.py` 新增 `--pack` 与 `--verify-replay`。
- `DESIGN.md` 追加 §15 P5 实现补充与已知边界；`README.md` 更新命令表、目录与实测数据。

### 测试与产物
- 配置校验：41 JSON / 5 序列 / 0 错误 / 7 警告（5 空题库 + 2 条占位题干扰卡池不足）；校验器 `unittest` 7 项全绿。
- JVM JUnit **98 项全绿**（P5 新增 32 项：ContentRepository 9、DistractorPicker 5、SemVer 3、SequenceRoundBuilder 6、NumberGenerator 4、BoardTextMetrics 5）；APK 15,664,419 bytes，Kotlin 编译 0 警告。
- MuMu E2E：`pack_chinese:cn_poem_jingyesi_001` 12 格（4 目标 + 8 干扰）按序点完 3★/0 失误，结算提示展示、存档重启保留、「再来一局」通过；warmup 数字回归含关干扰零粒子与「再来一局」通过。
- 截图：`tools/p5_text_select.png`、`tools/p5_text_board.png`、`tools/p5_text_result.png`。

### 修复与踩坑
- Gradle 单测 worker `Native memory allocation (malloc) failed`：残留 `MuMuNxDevice` 占内存，结束该进程并以 `JAVA_TOOL_OPTIONS="-Xmx1536m -XX:+UseSerialGC"` 重跑通过。
- 单测数字断言统一 `(Number).toInt()`（`MiniJson` 解析为 `Double`）；修正 `SequenceRoundBuilderTest` 的 `shortfall` 手算错误与 `NumberGeneratorTest` 的同种子对比方式。

### 新增（P4 干扰层 + 暖色不规则 UI 重做，2026-12-30）
- `docs/UI_REDESIGN_PROMPT.md`：把「形状不要规则、UI 重做、背景暖色」优化为可执行视觉规格（暖陶色板、有机轮廓生成契约、对比度与不变量、验收清单）。
- `disturb`：DisturbModels / A11yGuard / DisturbScheduler；烟雾、炮弹、闪光、抖动、飘尘按 `profile × quality` 调度，出口硬限烟雾 ≤0.5、遮挡未点击卡 ≤2、炮弹单发、关闭干扰零产出；抖动只作用于背景与粒子，不移动卡片热区。
- `ui`：新增 `OrganicGeometry` / `OrganicShapes` / `WarmBackdrop` / `DisturbLayer`，重塑选关、棋盘、进度、预览、芯片按钮与结算浮层为暖色手作有机轮廓；默认主题切 `warm_terracotta`（`#EFDCC2` 暖底，未点击 13.41:1 / 完成态 4.01:1），原 7 套主题保留。
- `GameViewModel` 接入 `DisturbScheduler` 与 `toggleDisturb()`；debug 输出 `FC_DISTURB` 供端到端断言；`e2e_mumu.py` 增加 `--expect-disturb` / `--verify-disturb-off` / `--board-shot-wait`。

### 修复
- 宽卡片初版按极角椭圆取点导致中点平滑大幅内切、裁掉左侧文字 → 改为沿圆角矩形周长生成 16 顶点（四角独立半径 + 切角概率 + 边中点起伏），绘制不规则而点击热区仍规则。
- Compose 1.6 API 差异：`GenericShape` 在 `androidx.compose.foundation.shape`，`Path` 用 `quadraticBezierTo`，粒子层靠不注册 pointerInput 实现事件穿透。
- `test_validator.py::test_theme_contrast` 负例按 id 定位新默认主题，避免主题顺序变化后失效。

### 测试
- 配置校验：41 JSON / 3 序列 / 0 错误 / 5 警告；校验器 `unittest` 6 项全绿。
- JVM JUnit **66 项全绿**（P4 新增 13 项）；`gradle assembleDebug` Kotlin 0 警告，APK 15,678,083 bytes。
- MuMu E2E 三组全绿：easy(light) 关干扰零粒子 + 开干扰通关 20 格、hell(heavy) 64 格在炮弹拖尾与烟雾下 3★/0 失误、warmup(none) 12 格基线；均写档且重启保留、无 FATAL。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,678,083 bytes）、`tools/e2e_select.png`、`tools/e2e_board.png`、`tools/e2e_result.png`；`DESIGN.md` 追加 §14。

### 新增（P3 核心状态机与数字模式，2026-12-30）
- `core`：GameModels / DifficultyMapper / BoardGenerator / ClickValidator / StarCalculator / UnlockEvaluator / GameEngine；纯 Kotlin 状态机，不碰 `android.*`，预览钳制 ≥4s、倒数叠加末 3 秒、计时从 PLAYING 起、失误 2s 惩罚、提示不扣星。
- `ui`：GameViewModel / GameHostScreen / UiPalette；6 档选关、预览倒数、44dp 自适应双向滚动棋盘、结算写档（记录/最近 10 局/打卡）、震动与音效反馈；debug 构建输出 `FC_BOARD` 确定性卡片坐标。
- `tools/e2e_mumu.py`：MuMu + adb 零依赖端到端脚本，自动装包、uiautomator 定位档位、按序 tap、断言 FINISH/无 FATAL/写档/重启保留。
- `DESIGN.md` 追加 §13 P3 实现补充；`README.md` 更新实测数据与命令表。

### 修复
- `AndroidManifest.xml` 补 `VIBRATE` 权限，`AndroidHaptics.vibrate()` 加 `runCatching`：修复首次命中卡片时系统拒绝震动导致主线程崩溃。
- `GameViewModel.saveResultIfNeeded` 拆出独立 `savedEventSeq`：修复 FINISH 已到达但结算不写档。
- `app/build.gradle.kts` 开启 `buildConfig = true`；Compose 坐标采集改用 `localToWindow(Offset.Zero)`；`linearProgressLike` 加 `RowScope` receiver。

### 测试
- 配置校验：40 JSON / 3 序列 / 0 错误 / 5 警告；校验器 `unittest` 6 项全绿。
- JVM JUnit **53 项全绿**（15 个测试类；P1 4 + P2 22 + P3 27）；`gradle testDebugUnitTest assembleDebug` 成功（44s，Kotlin 0 警告）。
- MuMu 端到端 `python tools/e2e_mumu.py` 21.7s 全绿：12 格按序点完 → 3★ / 0 失误 / 4.841s → `records`/`recent_runs`/打卡写入且重启保留；8×8 地狱档 64 格坐标验证通过。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,616,236 bytes）、`tools/p3_select_screen.png`、`tools/p3_result_screen.png`、`tools/p3_hell_board.png`、`tools/e2e_result.png`。

### 新增（P2 基础层，2026-12-30）
- `utils`：MiniJson（零依赖 JSON 编解码）、GameTimer（可注入时钟）、ScreenAdapt（min_cell_dp 降级/滚动判定）、Haptics、SoundPlayer。
- `data`：Profile / ProfileCodec / ProfileLogic / ProfileStore；存档往返、缺字段合并、损坏备份回退、原子写、`mergeRun` 与最近 10 局均值、本地打卡推进。
- 启动页接入 ProfileStore 做真机落盘验证；`DESIGN.md` 追加 §12 P2 实现补充；`README.md` 更新实测数据。

### 修复
- MiniJson `indent=0` 紧凑输出多余空格、Map 类型强转括号优先级、嵌套 `mapNotNull` 标签冲突。
- `SoundPlayer` 块注释含 `/*.ogg` 触发 Kotlin 嵌套注释未闭合；`Haptics` API31+ 改用 `VibratorManager` 消除弃用警告。
- `ProfileLogic` 用 `existing?.` 兜底替代布尔变量 smart cast。

### 测试
- 配置校验：40 JSON / 3 序列 / 0 错误 / 5 警告；校验器 `unittest` 6 项全绿。
- JVM JUnit **26 项全绿**（P1 4 项 + P2 22 项，8 个测试类）；`gradle testDebugUnitTest assembleDebug` 成功（50s，Kotlin 0 警告）。
- MuMu 真机：存档 `files/save/profile.json` 落盘经 Python `json.loads` 交叉验证；注入损坏 `{broken` 后生成 `profile.json.corrupt-*` 备份并恢复默认。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,503,602 bytes）、`tools/p2_launch_check.png`。

### 新增（P1 工程骨架，2026-12-30）
- Gradle 8.5 / AGP 8.2.0 / Kotlin 1.9.22 / Compose BOM 2024.02.00 工程骨架、Manifest、焦点准星图标与 P1 配置验证启动页。
- 7 张外挂配置表 + 3 份 JSON Schema + 9 个内容包骨架 + 7 套主题骨架 + 5 份粒子参数预设 + 6 个成就占位图标；`app_config.app_version` 镜像版本唯一来源。
- 零依赖工具：`tools/validate_content.py`、`sync_registry.py`、`sync_version.py`、`run_all_checks.sh`、`test_validator.py`。
- 独立工程目录 `C:/Users/t0120/Documents/aigcode/focus-charge/`。
- `DESIGN.md` v1.0 完整规划：选型、原规范 12 项缺口修订、目录映射、统一数据模型与单向接线、9 阶段路线、自动化验收矩阵、风险登记册、已知边界，并追加 §11 P1 实现补充。
- 原始《焦点冲锋_工程目录与配置表_v1.0.md》归档到 `docs/`。
- `README.md` 使用说明与 P1 实测结果。

### 修复
- `SummaryFormatter` 避免 `Result<Int>` 直接插值显示 `Success(9)`，补 2 条 JUnit 回归测试。
- `sync_registry.py --check` 改为比较解析后字典，避免缩进格式造成假阳性。

### 测试
- 配置校验：40 JSON / 3 序列 / 0 错误 / 5 警告（空题库待 P8）。
- 校验器回归 `unittest` 6 项全绿；JVM JUnit 4 项全绿；`gradle assembleDebug` 成功（15 MB APK）。
- MuMu 实跑：安装启动成功，`Displayed +1s907ms`，截图 `tools/p1_launch_check.png` 确认配置版本 1.0.0 与注册表 9 个包。

### 产物
- `app/build/outputs/apk/debug/app-debug.apk`（15,470,901 bytes）。

## [1.0.0] - 待实现

### 计划
- P1 目录骨架与配置表 → P9 性能优化与发版产物，按 `DESIGN.md` §6 推进。
