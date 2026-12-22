---
name: antigravity-android-zh
description: Manage, update, customize, build, and release the Google Antigravity Android Chinese localization APK (com.antigravity.zh — LSPosed 5-layer lossless hook + No-Root Accessibility overlay). Use whenever the user asks to sync Windows MIT Chinese dictionaries, add or fix Android Chinese translations, rebuild the signed APK, check untranslated strings, or publish a new version/Release to GitHub.
---

# Antigravity Android ZH — 安卓版汉化助手技能

本技能用于一键维护、更新词库、补齐未译英文、编译签名并发布 **Antigravity 汉化助手**（`com.antigravity.zh`，支持 Root + LSPosed 5 层无损 Hook 与免 Root 无障碍悬浮双模式，目标包名 `com.google.android.apps.antigravity`）。

## 项目与仓库位置

- **GitHub 仓库**：`guguqede859-cloud/antigravity-android-zh`
- **APK 直链**：`https://github.com/guguqede859-cloud/antigravity-android-zh/raw/main/releases/Antigravity-Android-ZH-v1.0.0.apk`
- **本地工作路径**（若当前未克隆，先 `gh repo clone guguqede859-cloud/antigravity-android-zh` 或 `git clone`）：`/home/antigravity/antigravity-android-zh`

## 常用工作流

### 1. 同步最新 Windows 社区 MIT 词库并重打 APK

当上游 `antigravity-cn-community/Antigravity-Chinese-Localization` 更新新版本词条时：

```bash
cd /home/antigravity/antigravity-android-zh
node tools/sync-windows-corpus.mjs
```

> **合规红线**：仅从上游 MIT 源码（`LICENSE`、`package.json`、`src/dictionary.js`、`src/dom-translator.js`）同步，严禁拉取或打包任何闭源 `extracted/` 或 `app.asar.ready`。

### 2. 新增或修正安卓端中文译文

- **静态词条**：编辑 `app/src/main/assets/dict/mobile-zh-CN.json`（优先级高于 Windows 基础词库，默认全英文翻译）。
- **动态正则规则**：在 `tools/sync-windows-corpus.mjs` 中的安卓规则区补充并重新运行同步，确保通过 Java `Pattern.compile` 校验与防极性反转检查（Allow/Approve 不可译为拒绝，Deny/Reject 不可译为允许）。
- **用户抓词日志导入**：若用户粘贴了 `[AG-ZH][MISS]` 日志或未译词条列表，整理为 `"English": "中文"` 写入 `mobile-zh-CN.json`。

### 3. 运行核心引擎单元测试（必做）

```bash
cd /home/antigravity/antigravity-android-zh
mkdir -p build/test-classes
javac --release 17 -Xlint:all -Werror -d build/test-classes \
  app/src/main/java/com/antigravity/zh/common/ModuleConstants.java \
  app/src/main/java/com/antigravity/zh/common/ModuleStatus.java \
  app/src/main/java/com/antigravity/zh/common/CaptureStore.java \
  app/src/main/java/com/antigravity/zh/engine/*.java \
  tests/java/com/antigravity/zh/EngineTestRunner.java
java -cp build/test-classes com.antigravity.zh.EngineTestRunner --assets-dir app/src/main/assets/dict
```

### 4. 编译并校验签名 APK

```bash
cd /home/antigravity/antigravity-android-zh
# 如升级版本，先同步更新 ModuleConstants.java / AndroidManifest.xml / build.sh 中的 VERSION_NAME 与 VERSION_CODE
./build.sh
```

`build.sh` 会自动完成：
1. 编译仅编译期使用的 `xposed-stubs/`（通过 `dexdump` 强制验证 `classes.dex` 中 **0 个 `de/robv/android/xposed/*` 桩类泄漏**）。
2. 使用 Android SDK `aapt2` / `javac --release 17` / `d8 --min-api 29` / `zipalign` / `apksigner` 生成并校验 v2/v3 RSA-2048 签名 APK（`dist/Antigravity-Android-ZH-v<VERSION>.apk`）。

### 5. 发布新版本到 GitHub（生成手机直链）

1. 将签名 APK 与 `SHA256SUMS.txt` 复制到 `releases/` 目录（**切勿提交 `keystore/` 私有密钥**）。
2. 提交并推送到 `main` 分支：
   ```bash
   git add -A
   git commit -m "release: publish Antigravity-Android-ZH v<VERSION>"
   git push origin main
   ```
3. 使用 `gh release create v<VERSION> -R guguqede859-cloud/antigravity-android-zh --target main --title "..." --notes "..."` 创建 Release，并在说明中附上 `https://github.com/guguqede859-cloud/antigravity-android-zh/raw/main/releases/Antigravity-Android-ZH-v<VERSION>.apk` 直链。

## 用户手机端安装指引速查

- **免 Root 无障碍悬浮模式**：安装 APK → Android 13–17 先到「系统设置 → 应用 → Antigravity 汉化助手 → 右上角 `⋮` → **允许受限设置**」→ App 总览页开启无障碍悬浮并授予系统无障碍权限。
- **Root + LSPosed 无损模式（推荐）**：安装 APK → LSPosed 启用模块并勾选 `Google Antigravity` → 强行停止并重开官方 Antigravity（无需开启无障碍）。
- **未译新词条**：App 内「抓词」页开启抓词 → 逛一遍未译页面 → 回来点「添加译文」即时生效，或把词条发给本技能合入新版 APK。
