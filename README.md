# FufuLauncher Android

[FufuLauncher-Standalone](https://github.com/Liu-Nian-0L0/FufuLauncher-Standalone) 的 Android 移植版，Kotlin + Jetpack Compose 重写 UI，沿用原版视觉资源、端点定义、加签算法与数据格式。与米哈游、HoYoverse 及原开发团队均无官方隶属关系。

## 已移植的核心功能

| 模块 | 实现 | 对应原版 |
|---|---|---|
| 首页轮播 / 官方公告 / 兑换码 | `services/FeedService.kt`、`ui/HomeScreen.kt` | `hyp-api` / `hk4e-ann-api` / `ApiEndpoints.cs` |
| 固定白名单拉起手机游戏 | `data/GamePackages.kt`、`services/ShizukuBridge.kt`、`ui/GameScreen.kt` | `GameLauncherService`（exe → 包名）；可选目标仅 `com.miHoYo.Yuanshen`（原神本体）与 `com.miHoYo.cloudgames.ys`（云·原神） |
| 精确游玩时长统计 | `services/GameWatchService.kt`、`data/PlayTimeStore.kt` | `GamePlayTimeStore`（Windows 进程轮询 → 无障碍窗口事件确认前台游戏，UTC 时段合并，写入 `game_play_time.json` 兼容格式） |
| 米游社网页登录 / Cookie | `ui/LoginWebView.kt`、`data/Preferences.kt` | `LoginQrWindow` / `AccountManager` |
| 社区签到 + 游戏签到 | `services/AccountServices.kt` | `Services/Checkin/*` |
| 便笺（树脂/委托/派遣） | `services/AccountServices.kt` | `Services/MiHoYo/DailyNote/*` |
| 祈愿静默截取分析与本地导入 | `services/GachaCapture.kt`、`services/GachaService.kt`、`ui/GachaScreen.kt` | ADB logcat 捕获游戏自身打印的临时 `authkey` 链接 → 官方 `getGachaLog` 全量分页去重统计；另支持 UIGF v2/v3/v4（含 `hk4e` 结构）JSON / CSV 导入，带解析进度 |
| DS 加签与请求头 | `data/BbsSigner.kt` | `DynamicSecretProvider.cs` / `HeaderSalts.cs` |
| 主题、图标与许可声明 | `ui/Theme.kt`、`res/font/`、`res/raw/notices.md` | 按《Android 版素材替换清单与许可声明》迁移 |
| 120 帧教程与设备自检 | `ui/TutorialScreen.kt`、`services/DeviceCheck.kt` | 新增：刷新率 / SoC / Root / Bootloader / 模块检测，按品牌给出解锁步骤，模块下载与国内镜像测速 |
| 检查更新（启动器 + 原神） | `services/UpdateChecker.kt`、`ui/UpdateDialogs.kt` | 新增：请求 `fufu.111240.xyz/app-update.json`，比较 versionCode 与原神版本号，有新版弹窗并可跳下载页；设置页可手动检查 |

**未移植（原版中已显式隔离）**：云同步、商城兑换、社区论坛、遥测、开发者门户、MCP、游戏注入。

## 检查更新（fufu.111240.xyz/app-update.json）

- 清单地址：`https://fufu.111240.xyz/app-update.json`（GitHub Pages 静态托管，仓库根目录同名文件部署而来；`gh.111240.xyz` 只是下载转发，不能放 JSON）。
- 结构：`{"launcher": {"versionCode": 10, "versionName": "0.1.9-android", "url": "...", "notes": [...]}, "genshin": {"version": "7.3.0", "url": "..."}, "updatedAt": "..."}`。
- 客户端：`services/UpdateChecker.kt` 请求清单（带 `?t=` 绕过 Pages 的 10 分钟缓存）→ `versionCode` 大于本机则提示启动器新版本；已安装原神版本（`versionName` 的 x.y.z）小于 `genshin.version` 则提示游戏新版本。启动后自动检查（24 小时一次、同版本只弹一次、失败静默），设置页可手动「检查更新」。
- 维护：发布新版本时更新根目录 `app-update.json`（versionCode / versionName / notes）。`.github/workflows/app-update.yml` 每天 09:20（北京时间）及 Release 发布后自动执行 `.github/scripts/update_manifest.py`：从 `app/build.gradle.kts` 读版本号、从最新 Release 取说明、从 HoYoPlay 公开接口取 `hk4e_cn` 当前版本号，有变化才提交。无需任何服务器或后端配置。

## 设置页免责声明

设置页最底部以较大字号固定显示「免责声明与使用须知」：本应用为第三方非官方工具、与米哈游无隶属关系；不引导添加个人账户 / 输入密码 / 解包游戏客户端；Root、Bootloader 解锁、模块、无障碍、Shizuku 等能力均为用户自愿开启并自行承担风险；数据仅存本机。

## 界面与屏幕方向

- 固定横屏（`sensorLandscape`），对应原版 1360×768 宽屏窗口布局。
- 全屏使用上游 `Assets/bg.png` 背景图 + 半透明遮罩，左侧 NavigationView 风格侧边栏，首页为轮播 Banner + 快捷启动 + 官方资讯双栏，卡片沿用原版 Acrylic 半透明配色。
- 全局字体 MiSans（小米官方许可协议见 `res/raw/misans_license.pdf`）。

## 「教程」页：120 帧解锁

- 「教程」页内置《原神手机端 120 帧解锁教程（Root 方案）》，进入时自动读取本机：屏幕当前 / 最高刷新率（是否 ≥120Hz）、SoC 与内存、分辨率、架构、Android / MIUI 版本、Root 状态（su / Magisk / KernelSU / APatch）、Bootloader 锁定状态、LSPosed / 沃沃头 / 原神安装情况，并给出「能不能开 120 帧」的结论。
- 解锁 Bootloader 的步骤按当前品牌动态显示（小米 / Redmi 的 Mi Unlock 与 168 小时等待、一加 / Pixel 的 `fastboot flashing unlock`、荣耀 / 华为与 vivo 官方不支持等）。
- 模块下载区列出 Magisk、LSPosed、沃沃头 vovotool（原神专用，推荐）、UnityFPSUnlocker、iUnlocker GLTool 的 GitHub 地址与镜像下载；国内镜像区首选自建反代 `gh.111240.xyz`，并列出 gh-proxy 系列公共线路，可在应用内实测延迟后自动选最快的一条。

## Shizuku / Axeron / 无线 ADB 授权（计时必需）

Android 沙盒不允许普通 App 读取其他 App 进程，因此计时与可靠拉起依赖 shell 身份；应用已声明 `moe.shizuku.manager.permission.API_V23`（Shizuku-API 与 AxManager 的连接前提）。

**使用 Axeron（AxManager）接管：**
1. Axeron 中开启「设置 → AX-权限接管」，并确保服务以 ADB/shell 或 root 运行中。
2. 在 Axeron「特权」页允许「芙芙启动器」（`com.fufu.launcher`）；若开启 **AX-Stealth Mode**，未允许的应用完全拿不到 binder 也不会弹窗，必须在此手动允许。
3. Axeron 3.0 的授权绑定到**签名证书**：更换签名或以新密钥重装后需要重新允许；后续同证书覆盖升级无需再授权。
4. 授权弹窗请选择「**始终允许**」；若选「仅此一次」，应用重启后授权即失效，会出现「Binder 已连接但仍显示未授权」。启动时若检测到 Binder 已连但未授权，会自动拉起一次授权请求。
5. 也可在「设置」页查看连接诊断（版本 / uid / 授权状态）或点击「请求授权」。

**使用 Shizuku：** 开启「开发者选项 → 无线调试」，在 Shizuku 中授权本应用即可；无线调试在手机重启后通常需要重新配对。

时长统计采用**无障碍窗口事件**驱动（`GameWatchService`，只读前台包名，不读取页面内容）：
- 只有《原神》或《云·原神》位于前台时才开始计时，并在计时期间显示一条低优先级通知（「正在统计《原神》游玩时长」）；
- 离开游戏、关闭「启用游玩时长统计」开关或退出应用时，立即结束计时并撤掉通知；从未进入游戏时不会出现任何通知；
- 在「游戏管理」页可看到「前台监测：已开启 / 未开启」；未开启时点「去开启无障碍」手动开启，已授权 Shizuku 时可点「Shizuku 一键开启」；
- 已授权 Shizuku 时，每 5 秒用 `dumpsys activity activities` 复核前台包名，防止漏事件；未授权时仅靠无障碍事件判断，仍可统计。

## 构建与正式签名

```bash
# 需要 JDK 17+、Android SDK 35（build-tools 35.0.0）、Gradle 8.9
export ANDROID_HOME=/path/to/android-sdk
gradle assembleDebug     # 调试包：app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease   # 正式包：app/build/outputs/apk/release/app-release.apk
```

### 签名证书校验

正式包统一使用本应用专用签名密钥，**V1（JAR）+ V2 + V3** 三方案签署，自 v0.1.0-android 起所有版本沿用同一证书：

| 项目 | 值 |
|---|---|
| 包名 | `com.fufu.launcher` |
| keystore / alias | `FufuLauncher-Android.jks` / `fufulauncher_android` |
| 密钥算法 | 2048-bit RSA，SHA256withRSA |
| 证书 DN | `CN=FufuLauncher Android, OU=Android, O=whr0115, L=Shenzhen, ST=Guangdong, C=CN` |
| 有效期 | 2026-12-27 至 2054-05-14（10000 天） |
| 证书 SHA-256 | `AA:A1:2F:A4:F7:65:A3:16:60:00:39:62:6B:E1:2A:BB:AC:66:23:F4:86:3F:FB:DF:FB:4E:B3:A1:95:0A:11:18` |
| 证书 SHA-1 | `CC:4D:C6:47:C7:EA:04:95:A6:C8:0F:B7:D6:B5:3E:09:D2:16:1B:C3` |
| 公钥 SHA-256 | `DC:18:E1:50:A5:FD:0F:E9:00:CC:48:AF:64:A7:3A:76:AC:2D:3D:A7:C3:52:F5:36:2E:7A:AA:B2:89:39:9D:DF` |

校验下载包：

```bash
apksigner verify --verbose --min-sdk-version 23 FufuLauncher-Android-v0.1.2.apk
# v1 / v2 / v3 均应为 true，证书 SHA-256 与上表一致
```

- 密钥 `FufuLauncher-Android.jks` 与配套口令文件 `FufuLauncher-Android key.txt` 仅存于私有仓库 `whr0115/signature-key`，与其他应用签名完全独立，不提交到本公开仓库。
- 本地构建时在 `local.properties`（已 gitignore）配置 `FUFU_STORE_FILE`、`FUFU_STORE_PASSWORD`、`FUFU_KEY_ALIAS`、`FUFU_KEY_PASSWORD`、`FUFU_APKSIGNER`、`FUFU_ZIPALIGN`；`app/build.gradle.kts` 的 `signingConfigs.release` 与 `signReleaseV1V2V3` 任务会自动完成 zipalign 与 V1+V2+V3 重签。
- 升级规则：同证书版本可直接覆盖安装；从旧 debug 签名版迁移需先卸载。Axeron 授权绑定签名证书，换证书后需在 Axeron「特权」页重新允许本应用。

## 许可与署名

- 代码移植自 FufuLauncher-Standalone，依据 MIT License：`Copyright (c) 2025 Dev. CodeCubist`、`Copyright (c) FufuLauncher Dev Team. All rights reserved.`（见 `LICENSE` 与 `app/src/main/res/raw/notices.md`）。
- 米游社签名/请求构造参考 TeyvatGuide（MIT, BTMuli），见 `res/raw/teyvat_guide.txt`。
- 字体：MiSans（小米官方协议全文见 `res/raw/misans_license.pdf`）、Fluent System Icons（MIT）、Noto Sans SC（SIL OFL 1.1，全文见 `res/raw/ofl_1_1.txt`）。
- 4 个不可分发原字体（`SegoeFluentIcons.ttf`、`icomoon.ttf`、`zh-cn.ttf`、`zh-cn-l.ttf`）已排除在 APK 之外。
- 游戏角色、图标美术、数据文案沿用上游原文件，分发前请按上游 `docs/THIRD_PARTY.md` 复核。

## ADB / Shizuku 掉线与后台保活

- 新增 `Shizuku.addBinderDeadListener` / `addBinderReceivedListener` 监听：Binder 断开/恢复时写诊断日志（「ADB / Shizuku 连接断开（Binder 丢失）」），并刷新主界面顶部状态（「● ADB 已连接 / ○ ADB 未授权 / ○ ADB 已断开」）。
- `ShizukuBridge.keepAlive()` 会通过 shell 把本应用、Shizuku（`moe.shizuku.privileged.api`）、Axeron 及可选游戏包加入 `deviceidle` 白名单、`appops RUN_IN_BACKGROUND allow`、`standby-bucket active`；「启动游戏」前自动执行一次，设置页与游戏页也有手动「后台保活」按钮。
- MIUI 等系统在拉起大型游戏时会清理后台，导致 Shizuku 被杀（打开《原神》后 ADB 掉线、祈愿历史「接不住」）。除上面的白名单外，还需把 Shizuku 与本应用的省电策略设为「无限制」并在最近任务里锁定；设置页有「系统应用设置」按钮直达应用详情。
- 无障碍监测（`GameWatchService`）在 Shizuku 掉线时仍按窗口事件计时；`GachaCapture` 每 5 秒轮询会自动感知 Shizuku 恢复并继续抓取。

## 日志与连接诊断

「设置」页提供 ADB / Shizuku / Axeron 连接诊断（Binder、服务版本与 uid、授权检查、`id` Shell 试探）、应用内日志查看与一键复制诊断报告，以及「重启本应用」按钮（用于 Axeron 允许后让新进程重新接收 binder）。日志文件为本应用私有目录下的 `fufu_diag.log`，同时输出到 logcat 标签 `FufuDiag`。

## 已知限制

- 账号类接口（登录、签到、便笺）依赖真实 Cookie 与官方风控，需在真机 + 真实账号上验证。
- 国产 ROM 后台保活表现因机型而异，已通过 `cmd appops` 与 `deviceidle whitelist` 尽量改善。
## 启动目标与祈愿记录

- 启动目标固定为两项：`com.miHoYo.Yuanshen`（原神本体）与 `com.miHoYo.cloudgames.ys`（云·原神）；不支持自定义包名或选择其他应用。
- 祈愿记录由常驻线程静默监听 logcat（由应用启动及无障碍服务连接时拉起）：在游戏内打开「祈愿 → 历史记录」时，客户端会自行输出带只读临时 `authkey` 的官方链接；应用捕获后分页请求 `getGachaLog`（卡池 100/200/301/302/400/500），去重合并存入本机私有目录 `gacha_records.json`，全程不弹提示、不读游戏私有目录、不修改游戏数据。
- 本地尚无记录时，进入「祈愿」页只显示「请打开程序」；抓到后自动展示总览、各卡池统计与最近记录，也可点「导入记录」手动导入。
- 导入在后台线程执行并逐阶段提示：「正在读取文件…」→「正在解析：已读取 N 条记录…」→「正在合并去重…」→「导入完成：读取 X 条，新增 Y 条，当前共 Z 条」。
- 导入支持 UIGF v4.x（`{info, hk4e:[{uid, list}]}`）、UIGF v2/v3（顶层 `list`）、官方 `getGachaLog` JSON、裸数组与 CSV；记录按 `id` 去重（十连里同一种三星不会误合并），旧的无 `id` 记录按指纹计数兼容。
- 记录抓取/导入失败（如 Shizuku 断开）会写一条「静默同步暂停」日志，便于排查掉线时间。
- 抓取依赖已授权的 ADB/Shell 与游戏日志中确实出现 `authkey=` 链接；具体机型/客户端版本是否打印需真机验证，可在「设置」的诊断日志中查看 `[GACHA]` 条目。
