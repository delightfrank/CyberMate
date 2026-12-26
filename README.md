# CyberMate（赛博搭子）

> 安卓原生「手机版 OpenClaw + 赛博活体搭子 + 动态用户画像」个人 Agent 应用。

## 核心特性
- **OpenClaw Agent 内核**：兼容任意 OpenAI 格式 API（DeepSeek / 通义千问 / 硅基流动 / OpenAI），支持 Function Calling。
- **10 个原生工具**：查设备状态、网页正文抓取、通用 HTTP 请求、长期记忆、动态用户画像、打开手机 App、调音量、发通知、创建/查看自动化规则。
- **赛博活体搭子 & 桌面小组件**：联动手机电量/充电/时间，支持相册导入自定义角色头像。
- **应用内在线更新**：默认从 **Gitee Releases** 拉取最新版本并支持覆盖安装，也可切换为 GitHub Releases。

## 本地构建
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
编译产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

## Gitflow 与 Gitee 同步说明
本仓库遵循 **Gitflow** 分支规范（详见 [CONTRIBUTING.md](CONTRIBUTING.md)）：
- `main`：稳定发布分支，每次发版均打 `vX.Y.Z` 标签。
- `develop`：日常开发集成分支。
- 推送 `v*` 标签到 GitHub 时，GitHub Actions 会自动编译 `CyberMate-vX.Y.Z.apk` 并创建 GitHub Release。
- **同步到 Gitee**：在 Gitee 导入/镜像本仓库后，只需将对应版本的 `CyberMate-vX.Y.Z.apk` 上传到 Gitee Release，App 内「设置 → 版本与在线更新」即可直接从 Gitee 拉取并覆盖安装。
- **注意**：安卓覆盖安装要求新旧 APK 使用**同一套签名密钥**（例如均使用同一 Debug 签名或同一 Release Keystore）。
