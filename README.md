# Antigravity Android ZH — Google Antigravity 安卓版无损中文汉化助手

专为 Google 官方安卓版 **Google Antigravity**（包名 `com.google.android.apps.antigravity`，Android 14+）打造的**双模式中文汉化包**，完整移植自 Windows 社区 MIT 汉化项目 [`antigravity-cn-community/Antigravity-Chinese-Localization`](https://github.com/antigravity-cn-community/Antigravity-Chinese-Localization)（v2.42.0），并针对移动端界面进行了全量英文汉化扩展。

> **为什么不提供修改官方 APK 重签名的“直装汉化版”？**  
> Google 官方安卓版通过 Google Play Services（GMS）校验包名与 Google 官方签名证书 SHA-1。反编译重签名会直接导致 **Google 账号登录失败**、Play Integrity 失效、App Links 断链及无法通过商店更新。本项目全程**不改动官方 APK 一字节**，彻底保留官方签名与登录能力。

---

## 核心特性

- **双模式合体（同一个 324 KB 轻量签名 APK）**
  - **模式一：LSPosed / Xposed 无损运行时 Hook（有 Root，推荐）**
    - 5 层独立 Hook 引擎（均可单独开关、独立异常隔离，绝不拖垮主程序）：
      1. `Resources` 资源层（`getString` / `getText` / `getQuantityString` / `getStringArray`，内置格式化占位符 `%s`/`%1$s`/`%d` 完整性校验与非 UI 资源名过滤）
      2. `TextView` / `Toolbar` 经典视图层（跳过 `EditText` 输入正文与等宽代码字体，仅翻译提示语 `hint` 与 UI 控件）
      3. Jetpack Compose 防 R8 混淆布局层（Hook AOSP `StaticLayout.Builder.obtain` / `BoringLayout.make` + 可选 `AnnotatedString`，自带全范围 Span 校验，避开代码高亮与富文本片段，杜绝越界崩溃）
      4. 系统通知层（翻译锁屏与通知栏的 `Needs you` / `Finished runs` 及 `Approve` / `Deny` 快捷审批按钮）
      5. `WebView` 白名单层（默认关闭，按需开启；严格白名单限定 `antigravity.google`，**绝对不侵入** `localhost` / HTML / SVG 预览页）
  - **模式二：免 Root 无障碍悬浮汉化（无 Root 手机直接可用）**
    - 仅监听 `com.google.android.apps.antigravity` 窗口事件，使用非触摸拦截 `TYPE_ACCESSIBILITY_OVERLAY` 绘制中文覆盖层。
    - 滚动时立即隐藏防拖影、停稳后自动重绘；支持 Jetpack Compose 合并节点按行拆译，提供「覆盖贴合」与「紧凑胶囊」两种样式及透明度调节。
- **全量中文词库（默认“翻译全部英文”）**
  - 同步自 Windows MIT 词库：**6,887 条**基础静态词典
  - 专属安卓移动端与全英文补全：**832 条**（含 `Request Review → 请求审核`、`Turbo → 极速自动`、`Needs you → 需要处理`、`Remote Agents → 远程代理`、`Remote Control → 远程控制`、`All devices → 全部设备`、`Review Changes → 审查更改`、`Connected · Direct → 已连接 · 局域网直连` 等）
  - 动态正则规则：**781 条**（采用 Windows 同款首词前缀分桶 + 双指针保序归并引擎，全部通过 Java `Pattern.compile` 校验与极性防反转审计）
  - 核心词与全英文复合短语翻译：**698 条**安全 UI 核心词 + 分隔符拆段组合译器（100% 命中门禁，拒绝半生不熟中英夹杂）
  - 内置 **代码与对话防误译护盾**：自动跳过 URL、路径、代码片段、邮箱、哈希、驼峰/下划线标识符与长段 AI 正文回复。
- **内置可视化控制面板（4 标签页）**
  - **总览**：LSPosed 激活自检、无障碍状态检测、官方 Antigravity 版本识别、总开关与各层开关
  - **词库**：自定义 `English = 中文` 覆盖规则（兼容 `custom-translations.txt` 语法，单行写英文表示强制保留原文）
  - **测试**：输入任意英文实时查看译文、命中层级与微秒级耗时
  - **抓词**：开启未汉化词条抓词，自动记录官方移动端新增未译英文，支持一键转为自定义词条或导出模板

---

## 安装与使用指南

编译成品位于：[`dist/Antigravity-Android-ZH-v1.0.0.apk`](dist/Antigravity-Android-ZH-v1.0.0.apk)

### 方式 A：Root + LSPosed 无损模式（推荐，体验最接近原生）
1. 在手机上安装官方 **Google Antigravity**（Google Play，包名 `com.google.android.apps.antigravity`）。
2. 安装本项目的 `Antigravity-Android-ZH-v1.0.0.apk`。
3. 打开 **LSPosed Manager** → 模块 → 启用 **Antigravity 汉化助手** → 作用域保持默认勾选 **`Google Antigravity`**（无需勾选系统框架）。
4. 强行停止并重新打开 **Google Antigravity** 即可生效；打开 **Antigravity 汉化助手** 首页可确认 LSPosed 状态为「已激活」。

### 方式 B：免 Root 无障碍悬浮模式（无需 Root）
1. 安装 `Antigravity-Android-ZH-v1.0.0.apk`。
2. **Android 13–17 侧载重要提示**：系统默认限制侧载 App 开启无障碍服务，请先进入手机「系统设置 → 应用 → Antigravity 汉化助手 → 右上角 `⋮` 菜单 → **允许受限设置**」。
3. 打开 **Antigravity 汉化助手** → 总览页开启「免 Root 无障碍悬浮汉化」→ 点击「打开系统无障碍设置」并启用 **Antigravity 汉化助手**。
4. 切换到官方 **Google Antigravity** 即可自动叠加中文界面；可在控制面板随时切换「覆盖贴合 / 紧凑胶囊」样式与透明度。

### 发现新增未译英文怎么办？
官方安卓版刚刚上线（2026-12-21），若遇到新界面词条未覆盖：
1. 在控制面板「抓词」页开启 **未汉化词条抓词**，操作一遍目标页面。
2. 返回「抓词」页即可查看自动捕获的英文词条（LSPosed 模式也可从剪贴板导入 `adb logcat | grep AG-ZH` 日志或目标应用外部目录 `ag_zh_debug/ag_zh_untranslated.tsv`）。
3. 点击「添加译文」一键写入自定义词库，立即生效（LSPosed 模式 3 秒内自动热重载，无需重启手机）。

---

## 同步最新 Windows 词库与本地编译

本项目内置零依赖同步脚本与确定性 APK 打包脚本，当上游 Windows 汉化包随官方版本更新时，只需两行命令即可同步词库并重打最新 APK：

```bash
# 1. 从上游 MIT 仓库拉取最新词典与动态规则，并合并安卓端词库
node tools/sync-windows-corpus.mjs

# 2. 运行纯 JVM 核心引擎单元测试（验证真实词库与防误译护盾）
mkdir -p build/test-classes
javac --release 17 -Xlint:all -Werror -d build/test-classes \
  app/src/main/java/com/antigravity/zh/common/ModuleConstants.java \
  app/src/main/java/com/antigravity/zh/common/ModuleStatus.java \
  app/src/main/java/com/antigravity/zh/common/CaptureStore.java \
  app/src/main/java/com/antigravity/zh/engine/*.java \
  tests/java/com/antigravity/zh/EngineTestRunner.java
java -cp build/test-classes com.antigravity.zh.EngineTestRunner --assets-dir app/src/main/assets/dict

# 3. 编译并签名输出 dist/Antigravity-Android-ZH-v1.0.0.apk
./build.sh
```

> 也提供了标准 Android Gradle 工程文件（`settings.gradle.kts` / `build.gradle.kts` / `app/build.gradle.kts`），可直接在 Android Studio 中导入。

---

## 开源许可与合规声明

- 本项目核心词库衍生自 MIT 协议项目 [`antigravity-cn-community/Antigravity-Chinese-Localization`](https://github.com/antigravity-cn-community/Antigravity-Chinese-Localization)（详见 [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md)）。
- 同步脚本严格仅读取上游 MIT 开源源码（`LICENSE`、`package.json`、`src/dictionary.js`、`src/dom-translator.js`），绝不包含任何专有二进制或未授权资源。
- `xposed-stubs/` 仅用于编译期链接，构建脚本在打包前会通过 `dexdump` 强制断言 `classes.dex` 中不包含任何 `de.robv.android.xposed.*` 类定义。
