# 发布清单

每次发布新版本，必须同时更新个人 GitHub 仓库和 Xposed 官方仓库。

## 版本与产物

1. 同步修改以下版本号：
   - `app/build.gradle.kts` 的 `versionName` / `versionCode`
   - `app/src/main/java/io/github/pangy94/hypervolume/xposed/Bridge.java` 的 `MODULE_VERSION`
   - `tools/build_apk.py` 的 `VERSION_NAME` / `VERSION_CODE`
   - `README.md` 的“当前版本”
   - `CHANGELOG.md`
2. 构建 APK：
   ```powershell
   py -3 tools\build_apk.py
   ```
3. 确认 `dist/HyperVolume-<version>.apk` 生成，计算并保存 SHA256 到 `dist/SHA256-<version>.txt`。
4. 编写 `dist/RELEASE_NOTES-<version>.md`，包含版本说明和 SHA256。

## 个人 GitHub 仓库

在 `https://github.com/pangy94/HyperVolume/releases/new` 创建 release：

- Tag：`v<version>`（例如 `v3.5.8`）
- Title：`v<version>` 或 `<version>`
- 正文：`dist/RELEASE_NOTES-<version>.md`
- 附件：`HyperVolume-<version>.apk` 与 `SHA256-<version>.txt`
- 标记为 Latest

## Xposed 官方仓库

在 `https://github.com/Xposed-Modules-Repo/io.github.pangy94.hypervolume/releases/new` 创建 release：

- Tag：`<versionCode>-<versionName>`（例如 `87-3.5.8`，不能带 `v`）
- Title：`<versionName>`（例如 `3.5.8`）
- 正文：与个人仓库相同的 `dist/RELEASE_NOTES-<version>.md`
- 附件：同一份 `HyperVolume-<version>.apk` 与 `SHA256-<version>.txt`
- 标记为 Latest

发布后等待 Xposed 官方索引刷新，访问
`https://modules.lsposed.org/module/io.github.pangy94.hypervolume/`
确认显示新版本（索引有延迟，可强制刷新；LSPosed Manager 使用同一索引）。

## 注意

- 只修改说明或 README 时不要升级版本号，只更新对应 release 正文和 README。
- 两个仓库的 APK 必须一致，发布后用 API 或页面核对 SHA256 / digest。
