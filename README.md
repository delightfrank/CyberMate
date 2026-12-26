# CyberMate（赛博搭子）

> 安卓原生「手机版 OpenClaw + 赛博活体搭子 + 动态用户画像」个人 Agent 应用。

## 仓库地址（双源同步）
- **GitHub 主仓库**：`https://github.com/delightfrank/CyberMate.git`
- **Gitee 国内镜像（App 默认更新源）**：`https://gitee.com/struggle2025/CyberMate.git`

## 核心特性
- **OpenClaw Agent 内核**：兼容任意 OpenAI 格式 API（DeepSeek / 通义千问 / 硅基流动 / OpenAI），支持 Function Calling。
- **10 个原生工具**：查设备状态、网页正文抓取、通用 HTTP 请求、长期记忆、动态用户画像、打开手机 App、调音量、发通知、创建/查看自动化规则。
- **赛博活体搭子 & 桌面小组件**：联动手机电量/充电/时间，支持相册导入自定义角色头像。
- **应用内在线更新**：默认从 **Gitee Releases (`struggle2025/CyberMate`)** 拉取最新版本并支持覆盖安装，也可一键切换为 **GitHub Releases (`delightfrank/CyberMate`)**。

## 本地构建
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
编译产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

## Gitflow 与双边同步说明
本仓库遵循 **Gitflow** 分支规范（详见 [CONTRIBUTING.md](CONTRIBUTING.md)）：
- `main`：稳定发布分支，每次发版均打 `vX.Y.Z` 标签。
- `develop`：日常开发集成分支。
- **本地双边同步推送**：
  ```powershell
  git push origin main develop --tags
  git push gitee main develop --tags
  ```
- **全自动云端同步（推荐）**：
  在 GitHub 仓库 `Settings → Secrets and variables → Actions` 中添加名为 `GITEE_TOKEN` 的 Gitee 私人令牌（需勾选 `projects` 权限）后：
  1. 每次推送 `main` / `develop` / `v*` 标签，`.github/workflows/sync-gitee.yml` 会自动将代码与标签同步到 Gitee；
  2. 每次推送 `v*` 标签，`.github/workflows/release.yml` 会自动编译 APK、创建 GitHub Release，并在 Gitee 创建同版本 Release 及上传 `.apk` 附件，使 App 内检查更新直接可用。
- **注意**：安卓覆盖安装要求新旧 APK 使用**同一套签名密钥**（例如均由 GitHub Actions Debug 签名或同一 Release Keystore 编译）。
