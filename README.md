<div align="center">
  <img width="112" height="112" src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Legado Sandbox" />

# 阅读 Sandbox

**Legado 的一个个人分叉，主线是界面层与架构重写。**

[gedoor/legado](https://github.com/gedoor/legado) → [Legado Sigma](https://github.com/Luoyacheng/legado-E) → [Legado Max](https://github.com/Suml-1/Legado_Max) → **本仓库**

独立包名 `io.legado.app.sandbox`，可与官方版、Max 版共存安装

![min Android 10 (API 29)](https://img.shields.io/badge/min-Android%2010%20%28API%2029%29-blue)
![target Android 17 (API 37)](https://img.shields.io/badge/target-Android%2017%20%28API%2037%29-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.10-7f52ff)
![Compose](https://img.shields.io/badge/Compose-BOM%202026.08.00-4285f4)
![License](https://img.shields.io/badge/License-GPL%203.0-green)

</div>

---

## 这是什么

阅读 Sandbox 是一个 Android 电子书阅读器，继承 Legado 系的核心能力（自定义书源、RSS 订阅、本地 TXT/EPUB、WebDAV 备份、脚本语音朗读、换源、离线缓存、内置 HTTP/WebSocket 与 MCP 服务……），在此基础上**重建界面层**。

界面层基于 **Material 3 原生 Compose**：业务页面直接使用 `androidx.compose.material3` 原语，配色取 `MaterialTheme.colorScheme`，排版取 `MaterialTheme.typography`，形状取 `MaterialTheme.shapes`，图标取 `Icons.*`。

页面统一采用「**Activity 宿主 + Screen + Controller + Actions**」四件套：Activity 只保留必须在平台侧完成的事（launcher、`setResult`、系统回调），其余在 Compose 中完成。少数没有 Compose 等价物的控件（代码编辑器 `CodeView`、`WebView`、`PhotoView`、图片裁剪叠层等）用 `AndroidView(factory = { container })` 复用实例，只把宿主、顶栏、菜单与弹窗迁到 Compose。

> 英文说明见 [English.md](English.md)。

## 这个分支在做什么

### 1. Material 3 原生界面

- **业务直用 M3**：新页面与新组件直接依赖 Material 3；确需自绘时先确认 M3 没有等价能力。
- **容器分层**：M3 无法直接表达、又承载项目主题能力的容器放在 `ui/widget/components/`（`M3Card`、`M3Dialog`、`M3TopBar`、`M3Select`、`ScrollArea` 等），业务组装件放在 `ui/shwidget/`；组件不反向依赖页面。
- **用足 M3 特性**：角色色分级、`Surface` 状态层、语义化排版与形状、`TopAppBar` 滚动收起、`SnackbarHost`、`ModalBottomSheet`、按窗口宽度切换的 `NavigationBar` / `NavigationRail` / `ModalNavigationDrawer`。

### 2. 主题与令牌

- `MaterialTheme.colorScheme` 由当前主题的 M3 角色色经官方 `lightColorScheme()` / `darkColorScheme()` 生成，不读取系统动态色；主题编辑器的角色色同时驱动 Compose 与存量 View 页面，两侧同源。
- 所有 Compose 内容位于 `LegadoTheme` 内；页面不自行创建 `MaterialTheme(colorScheme = ...)` 绕过统一入口。
- 字体由 `rememberAppTypography()` 注入 M3 排版档位（标题 / 正文 / 等宽三族）；间距走 `AppSpacing`（4dp 栅格）与 `AppDimens` 令牌，不在 Composable 里写魔法数字。

### 3. MCP 服务

内置原生 MCP（Model Context Protocol）服务继承自上游并已落地：JSON-RPC 2.0 协议内核与模块工具分离，书架、标签、发现、订阅源与设置等工具按模块开关生效；前台服务持有 HTTP 服务并提供保活悬浮球，管理页在「精准管理」入口。

- 接口明细见 [MCP_API.md](docs/MCP_API.md)，分层与数据流见 [MCP服务架构.md](docs/architecture/MCP服务架构.md)。

### 4. 脚本语音引擎

朗读链路在本分支做了能力替换：上游的 HTTP 在线朗读规则与系统 TTS 入口已移除，朗读统一走脚本语音引擎。脚本决定请求方式、音色列表与音频数据，`options()` / `voices()` / `synthesize()` 分别提供表单配置、音色目录与合成请求；音频支持直链、JSON/base64、SSE 流式与 WebSocket 会话。

- **入口**：我的 → 服务与系统 → 语音配置；也可从朗读页引擎胶囊或「朗读设置 → 朗读引擎」进入。
- **引擎来源**：`assets/defaultData/tts/` 下的内置脚本；自定义引擎以脚本头 `@uuid`、`@name`、`@url` 等字段描述，目前没有界面导入入口。
- **可配置项**：启用或停用引擎；按 `options()` 生成的输入框、下拉框与开关填写 API 参数；从 `voices()` 返回的列表中选择音色。
- **保存方式**：改动先留在界面上，点「确认」才统一写入，点「取消」或按返回丢弃本次改动。
- **保存范围**：引擎选择与参数保存在应用配置和本地数据库，不写入旧的 `httpTTS.json` 备份文件。

### 5. 工程门禁

提交时会自动跑：

- `prettier`（Markdown）+ `commitlint`（Conventional Commits）；
- `scripts/help-doc-sync.mjs` —— 改了受管代码区域却没同步对应帮助文档，直接拦提交；
- CI 跑单元测试、Android Lint 与 debug 打包。

写代码前的强制规范在 [docs/project-rules/](docs/project-rules/README.md)（协程、数据层、事件总线、Compose 结构 / 状态 / 主题 / 性能 / 导航 / 无障碍 / 测试 / 迁移审查、API 兼容等级、更新日志规则……），开工前按索引对照。

## 主要功能

以下能力继承自上游，仅朗读链路替换为脚本语音引擎：

- **自定义书源**：Jsoup 选择器 + Rhino JS 规则，运行时求值，支持调试与导入导出；
- **订阅（RSS）**：订阅源、阅读、全文抓取；
- **本地阅读**：TXT / EPUB，本地书目扫描与缓存；
- **阅读体验**：换源、目录规则、正文净化与替换规则、段落气泡、高亮规则、脚本语音朗读、听书；
- **书架与数据**：分组、标签、阅读记录、书签、WebDAV / 本地备份与恢复；
- **内置服务**：HTTP / WebSocket 服务 + Vue 3 前端，可从电脑浏览器传书、改书源、看书架；MCP 服务沿用上游实现，按模块暴露书架 / 订阅 / 设置等工具；
- **主题**：M3 角色配色、圆角、字号、背景图、顶栏与导航栏样式，可整包导入导出。

## 构建

需要 **JDK 17** 与 Android SDK 37。唯一 flavor 为 `appSandbox`。

```bash
# 首次构建前必须下载 Cronet 原生库，否则网络层缺 so
./gradlew app:downloadCronet

./gradlew assembleDebug              # 构建 debug APK
./gradlew installAppSandboxDebug     # 装到已连接设备
./gradlew test                       # 单元测试
./gradlew lint                       # Android Lint（本地最后一道门禁）
```

> Windows 下用 `gradlew.bat`；完整构建矩阵与说明见 [docs/project-rules/build-commands.md](docs/project-rules/build-commands.md)。

内置 Web 服务的前端在 `modules/web/`（Vue 3 + Vite，独立 pnpm 工程，不是 Gradle 模块），单独构建需要 **Node ≥ 20、pnpm ≥ 9**：

```bash
cd modules/web && pnpm install && pnpm build
```

## 项目结构

```
app/                   主模块：Kotlin + Compose + Room（KSP）
  src/main/java/io/legado/app/
    ui/widget/components/  M3 公共封装与容器
    ui/shwidget/           按页面形态组装的复用件
    ui/<feature>/          业务页（Activity 宿主 + Screen + Controller）
    model/                 领域逻辑：书源解析、规则引擎、阅读状态单例
    data/                  Room 数据库、DAO、实体
    help/                  主题 / 配置 / 网络 / 协程等基础设施
    help/tts/              脚本语音引擎：引擎仓库、协议客户端、流式音频
    web/ api/              内置 HTTP/WebSocket 服务与路由
    web/mcp/               MCP 协议内核、工具目录与模块工具
    service/               McpService 等前台服务
modules/book/             EPUB 解析（epublib 分叉，包名 me.ag2s.epublib）
modules/rhino/            HtmlUnit core-js（Rhino 分叉），运行时求值书源规则
modules/web/              内置 Web 服务前端（Vue 3 + Vite，独立 pnpm 工程）
docs/                     规范（project-rules）、架构（architecture）、决策（adr）、归档（archive）
scripts/                  提交门禁与文档同步脚本
Structure/                架构专题：启动流程、书源解析、数据库、事件总线…
```

## 文档地图

| 想知道什么                                                          | 看哪里                                                                             |
| ------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| 工程规则、构建命令、编码约定（含 AI 协作规则）                      | [CLAUDE.md](CLAUDE.md)                                                             |
| 强制规范库（协程 / 数据层 / 事件总线 / Compose / 测试 / API 兼容…） | [docs/project-rules/README.md](docs/project-rules/README.md)                       |
| 现行 Compose / Material 3 界面规范                                  | [compose/material3.md](docs/project-rules/compose/material3.md)                    |
| 某模块现在是怎么设计的                                              | [docs/architecture/README.md](docs/architecture/README.md)                         |
| 内置 MCP 服务架构与接口                                             | [MCP服务架构.md](docs/architecture/MCP服务架构.md) · [MCP_API.md](docs/MCP_API.md) |
| 架构专题（启动、书源、数据库、事件总线）                            | [Structure/](Structure/)                                                           |
| 脚本语音引擎的入口、协议与配置保存                                  | [ttsEngineHelp.md](app/src/main/assets/web/help/md/ttsEngineHelp.md)               |
| 内置 Web 服务 API                                                   | [api.md](api.md)                                                                   |
| 用户可见改动记录                                                    | [updateLog.md](app/src/main/assets/web/help/md/updateLog.md)                       |
| 怎么参与                                                            | [CONTRIBUTING.md](CONTRIBUTING.md)                                                 |

文档只记录某一时刻的状态，**代码永远比文档准确**；发现不符以代码为准，并顺手修正文档。

## ⚠️ 重要声明

1. **本软件不提供任何内容**，只是阅读工具。书源、订阅源需自行导入，内容来源与本项目无关。
2. **开发背景**：本分支由开发者在 AI 编程工具辅助下完成；开发者非计算机专业背景，未系统学习 Kotlin / Java 及计算机组成原理等基础学科。
3. **代码质量**：鉴于上述背景，架构设计、规范性与性能优化方面可能存在不足，请知悉。
4. **使用须知**：本项目为个人自用阅读器，开源仅供学习与技术交流。开发者不对使用体验、数据安全、设备兼容性作任何保证；如对代码质量有较高要求，或介意上述情况，请谨慎评估后再使用。
5. **升级前请备份**：这是分叉版本，跨版本升级存在数据格式不兼容的可能，**务必先备份书架与书源**（WebDAV 或本地备份）。

## 许可与致谢

以 [GPL-3.0](LICENSE) 授权，与上游一致。

感谢 [gedoor](https://github.com/gedoor/legado) 的 Legado 原版、[Luoyacheng](https://github.com/Luoyacheng/legado-E) 的 Sigma 版、[Suml-1](https://github.com/Suml-1/Legado_Max) 与 [youfengknight](https://github.com/youfengknight/Legado_Max) 的 Max 版，以及 epublib、Rhino、NanoHTTPD 等开源项目；本项目在 [JetBrains 开源许可](https://jb.gg/OpenSourceSupport) 下使用其 IDE。
