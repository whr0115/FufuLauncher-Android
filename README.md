# FufuLauncher Android

[FufuLauncher-Standalone](https://github.com/Liu-Nian-0L0/FufuLauncher-Standalone) 的 Android 移植版，Kotlin + Jetpack Compose 重写 UI，沿用原版视觉资源、端点定义、加签算法与数据格式。与米哈游、HoYoverse 及原开发团队均无官方隶属关系。

## 已移植的核心功能

| 模块 | 实现 | 对应原版 |
|---|---|---|
| 首页轮播 / 官方公告 / 兑换码 | `services/FeedService.kt`、`ui/HomeScreen.kt` | `hyp-api` / `hk4e-ann-api` / `ApiEndpoints.cs` |
| 按包名拉起手机游戏 | `services/ShizukuBridge.kt`、`ui/GameScreen.kt` | `GameLauncherService`（exe → 包名） |
| 精确游玩时长统计 | `services/PlayTimeService.kt`、`data/PlayTimeStore.kt` | `GamePlayTimeStore`（Windows 进程轮询 → `dumpsys` 前台检测，UTC 时段合并，写入 `game_play_time.json` 兼容格式） |
| 米游社网页登录 / Cookie | `ui/LoginWebView.kt`、`data/Preferences.kt` | `LoginQrWindow` / `AccountManager` |
| 社区签到 + 游戏签到 | `services/AccountServices.kt` | `Services/Checkin/*` |
| 便笺（树脂/委托/派遣） | `services/AccountServices.kt` | `Services/MiHoYo/DailyNote/*` |
| 祈愿本地导入与统计 | `services/GachaService.kt`、`ui/GachaScreen.kt` | UIGF / 手动导入统计 |
| DS 加签与请求头 | `data/BbsSigner.kt` | `DynamicSecretProvider.cs` / `HeaderSalts.cs` |
| 主题、图标与许可声明 | `ui/Theme.kt`、`res/font/`、`res/raw/notices.md` | 按《Android 版素材替换清单与许可声明》迁移 |

**未移植（原版中已显式隔离）**：云同步、商城兑换、社区论坛、在线更新、遥测、开发者门户、MCP、游戏注入。

## Shizuku / 无线 ADB 授权（计时必需）

Android 沙盒不允许普通 App 读取其他 App 进程，因此计时与可靠拉起依赖 Shizuku 借用 shell 身份：

1. 手机开启「开发者选项 → 无线调试」。
2. 安装并打开 Shizuku，通过「无线调试」启动并按提示授权。
3. 在本应用「游戏」页点击「请求 Shizuku 授权」，随后可点击「后台保活」。
4. 选择游戏包名后点「启动游戏」，前台服务会每 5 秒用 `dumpsys activity activities` 验证前台包名，只累计可证实的时段。

无线调试授权在手机重启后通常需要重新配对。不授权时启动与界面仍可用，但无法自动统计时长。

## 构建与正式签名

```bash
# 需要 JDK 17+、Android SDK 35（build-tools 35.0.0）、Gradle 8.9
export ANDROID_HOME=/path/to/android-sdk
gradle assembleDebug     # 调试包：app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease   # 正式包：app/build/outputs/apk/release/app-release.apk
```

正式包统一使用本应用专用签名密钥 **V1（JAR）+ V2 + V3** 三方案签署：

- 密钥 `FufuLauncher-Android.jks` 与配套口令文件 `FufuLauncher-Android key.txt` 仅存于私有仓库 `whr0115/signature-key`，与其他应用签名完全独立，不提交到本公开仓库。
- 本地构建时在 `local.properties`（已 gitignore）配置 `FUFU_STORE_FILE`、`FUFU_STORE_PASSWORD`、`FUFU_KEY_ALIAS`、`FUFU_KEY_PASSWORD`、`FUFU_APKSIGNER`、`FUFU_ZIPALIGN`；`app/build.gradle.kts` 的 `signingConfigs.release` 与 `signReleaseV1V2V3` 任务会自动完成 zipalign 与 V1+V2+V3 重签。
- 自 v0.1.0-android 正式签名版起，已安装旧 debug 签名版本的用户需先卸载再安装；以后本应用所有发布包沿用同一证书，可正常覆盖升级。

## 许可与署名

- 代码移植自 FufuLauncher-Standalone，依据 MIT License：`Copyright (c) 2025 Dev. CodeCubist`、`Copyright (c) FufuLauncher Dev Team. All rights reserved.`（见 `LICENSE` 与 `app/src/main/res/raw/notices.md`）。
- 米游社签名/请求构造参考 TeyvatGuide（MIT, BTMuli），见 `res/raw/teyvat_guide.txt`。
- 字体：MiSans（小米官方协议全文见 `res/raw/misans_license.pdf`）、Fluent System Icons（MIT）、Noto Sans SC（SIL OFL 1.1，全文见 `res/raw/ofl_1_1.txt`）。
- 4 个不可分发原字体（`SegoeFluentIcons.ttf`、`icomoon.ttf`、`zh-cn.ttf`、`zh-cn-l.ttf`）已排除在 APK 之外。
- 游戏角色、图标美术、数据文案沿用上游原文件，分发前请按上游 `docs/THIRD_PARTY.md` 复核。

## 已知限制

- 账号类接口（登录、签到、便笺）依赖真实 Cookie 与官方风控，需在真机 + 真实账号上验证。
- 国产 ROM 后台保活表现因机型而异，已通过 `cmd appops` 与 `deviceidle whitelist` 尽量改善。
- 祈愿分析仅限本地导入（UIGF JSON / CSV），未内置外部抓取程序。
