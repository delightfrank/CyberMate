# 贡献与 Gitflow 规范

本仓库严格采用 **Gitflow** 工作流，并维护 GitHub (`origin`) 与 Gitee (`gitee`) 双远程仓库同步：

## 分支说明
- `main`：生产/稳定发布分支，仅接受来自 `release/*` 或 `hotfix/*` 的合并，每次合并均需打语义化标签（如 `v0.1.2`）。
- `develop`：日常开发主分支，所有新功能从此分支切出并合并回此分支。
- `feature/<name>`：新功能分支，从 `develop` 切出，完成后使用 `git merge --no-ff` 合并回 `develop`。
- `release/<version>`：预发布分支，从 `develop` 切出，测试通过后合并至 `main` 并打标签 `v<version>`，同时合回 `develop`。
- `hotfix/<name>`：线上紧急修复分支，从 `main` 切出，修复后同时合并至 `main`（打补丁标签）与 `develop`。

## 提交规范（Conventional Commits）
- `feat:` 新功能
- `fix:` 修复问题
- `docs:` 文档更新
- `refactor:` 代码重构
- `chore:` 构建/配置/工程杂项

## 发版与双端同步流程
1. 更新 `app/build.gradle.kts` 中的 `versionCode` 与 `versionName`。
2. 通过 `release/X.Y.Z` 合并到 `main` 并打标签 `git tag -a vX.Y.Z -m "Release vX.Y.Z"`，再同步合回 `develop`。
3. 推送分支与标签到双端：
   ```powershell
   git push origin main develop --tags
   git push gitee main develop --tags
   ```
4. 推送标签后，GitHub Actions 会自动编译 APK、创建 GitHub Release；若已配置 `GITEE_TOKEN` Secret，还会自动创建 Gitee Release 并上传 APK 附件。
