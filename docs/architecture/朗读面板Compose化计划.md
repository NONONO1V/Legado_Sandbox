# 阅读菜单「朗读」面板 Compose 化计划

> **适用范围**：阅读页菜单里点「朗读」弹出的**底部控制面板**（`ReadAloudDialog` + `dialog_read_aloud.xml`）。
> **不适用于**独立朗读页 `ReadAloudActivity`（`activity_read_aloud.xml`，那个是整页沉浸式界面，另一件事）、
> `ReadAloudConfigDialog`（朗读设置）、`SpeakEngineDialog`（引擎选择）——三者都是 View 弹窗，本次不动。
>
> **状态**：**已实施，待装机验收**（2026-10-24）。阶段 1~4 全部落地，旧 `ReadAloudDialog` +
> `dialog_read_aloud.xml` 已删除。落地与计划的差异见 §7。验收通过后按 `CLAUDE.md` 的
> 「计划文档收尾」归档到 `docs/archive/`。

## 0. 结论先行

一句话：**新增 `ReadBookDialogState.ReadAloud` 一个分支，用 `ReadAloudPanelRoute`（`ShSheet`）替换 `ReadAloudDialog` + 452 行 XML；挂在已有的 `readMenu` ComposeView → `ReadBookDialogHost` 通道上，不新建 DialogFragment、不新建 ComposeView。**

三个关键决策：

| 决策   | 选择                                                                                                              | 依据                                                                                                                                                                                                                                                                                  |
| ------ | ----------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 挂载点 | 复用 `ReadBookDialogHost`（`ui/book/read/dialog/ReadBookDialogs.kt`）                                             | 该通道已成立：`readBookDialog` 是 Activity 的 `mutableStateOf`，与 `ReadMenuRoute` 共用同一个 ComposeView；`Dialog` 是独立窗口，菜单收起（`readMenu` GONE）不影响弹层显示——代码里已有注释说明这一点。用它就不用再和 Fragment 生命周期、`childFragmentManager`、`onDismiss` 时序打交道 |
| 形态   | `ShSheet`，并给 `ShDrawer` 补一个 `scrimColor` 参数                                                               | 旧面板 `dimAmount = 0`（**无遮罩**，正文看得见），而 `ShSheet` 固定画 `Color.Black.copy(alpha = 0.4f)`。加参数（默认值保持 0.4 黑）是项目既有做法：`Sh*` 加 `xxx: T? = null` 供调用方覆盖，不回退自绘                                                                                 |
| 状态   | 状态 `ReadAloudPanelState` 由 `ReadAloudPanelController` 持有，事件订阅仍留在 `ReadBookActivity.observeLiveBus()` | 面板数据全部来自 `BaseReadAloudService` 静态字段 + `AppConfig` + LiveBus，没有 DB 可观察；Compose 侧直读静态单例违反「UI 不读 `ReadBook` / `AppConfig`」的分层。Controller 持 `mutableStateOf`、Activity 喂事件，与 `TocController` 同构                                              |

**需要拍板的 2 处外观差异**（其余按 1:1 迁移）：

1. **顶部圆角**：旧面板贴底通宽、直角；`ShSheet` 走 `drawerShape(side, tokens.radius)`，顶部会跟主题圆角。
2. **下拉收起手势**：旧面板只能点外部/返回键关；`ShSheet` 自带下拉过阈值收起（`AppDimens.sheetDismissThreshold` = 96dp）。

两处都是「新弹层统一到 Sh\*」的收益，不是 bug。不接受圆角就在阶段 2 给 `ShDrawer` 再加 `panelShape`，会增加一个参数。

## 1. 现状摸底

### 1.1 文件与规模

| 文件                                           | 行数 | 角色                                                                           |
| ---------------------------------------------- | ---- | ------------------------------------------------------------------------------ |
| `ui/book/read/config/ReadAloudDialog.kt`       | 367  | `BaseDialogFragment(R.layout.dialog_read_aloud)`，`SpeakEngineDialog.CallBack` |
| `res/layout/dialog_read_aloud.xml`             | 452  | 全部 UI；背景 `@color/background_menu`，根 padding 16/6/16/6                   |
| `ui/book/read/config/ReadAloudConfigDialog.kt` | 259  | 子弹窗：朗读设置（不动）                                                       |
| `ui/book/read/config/SpeakEngineDialog`        | —    | 子弹窗：引擎选择（不动）                                                       |
| `BaseReadAloudService.kt`                      | 1183 | 静态状态源（`isRun` / `pause` / `timeMinute` / `chapterCount`）                |
| `ui/book/read/menu/*`                          | 1678 | 阅读菜单，**已经是 Compose**（`readMenu` ComposeView 宿主）                    |
| `ui/book/read/dialog/ReadBookDialogs.kt`       | 174  | 已成立的声明式弹层通道（`ReadBookDialogState` + `ReadBookDialogHost`）         |

### 1.2 面板结构（六块，逐值）

| 块           | 内容                                                                        | 旧实现规格                                                                                                   |
| ------------ | --------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| ① 引擎行     | 音量图标 + 引擎名 + 下拉箭头                                                | 高 42dp，paddingStart 12 / paddingEnd 8，图标 20dp，文字 14sp 单行 ellipsis，箭头 22dp                       |
| ② 章节切换行 | 「上一章」文本 / 上一段图标 / 播放暂停 / 停止 / 下一段图标 / 「下一章」文本 | 图标统一 30dp，左右 margin 8dp；两端文本 14sp、上下 padding 10dp；中间用两个 `weight=1` 的 `View` 抢占       |
| ③ 定时行     | 定时图标 + 滑块 + 定时文本                                                  | 行 padding 6dp，图标 30dp，`ThemeSeekBar` max = 180                                                          |
| ④ 语速区     | 「朗读速度」+ 当前值 + 「跟随系统」开关；下一行是 减 / 滑块 / 加            | 首行 padding 8dp、文字 14sp；滑块 max = 45；数值显示 `(value + 5) / 10f`；跟随系统时整组禁用并显示系统默认值 |
| ⑤ 底栏四宫格 | 目录 / 主菜单 / 退到后台 / 设置                                             | 每项宽 60dp，图标 `maxHeight` 20dp，文字 12sp，项内 paddingBottom 7dp，项间 `weight=2` 撑开                  |

### 1.3 状态与数据来源

| 面板要显示/操作的东西 | 来源                                                                                                       | 备注                                                                                |
| --------------------- | ---------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| 播放还是暂停          | `BaseReadAloudService.pause` / `isRun`                                                                     | `ALOUD_STATE` 事件触发刷新                                                          |
| 定时剩余              | `BaseReadAloudService.timeMinute`、`chapterCount`                                                          | 文本：`chapterCount > 0` → `R.string.timer_chapter`，否则 `R.string.timer_m`        |
| 语速                  | `AppConfig.ttsSpeechRate`（0..45）、`AppConfig.ttsFlowSys`、`AppConfig.defaultSpeechRate`                  | 改完要 `ReadAloud.upTtsSpeechRate()`，运行中先 `pause()` 再 `resume()` 让当前段重读 |
| 上/下按钮语义         | `getPrefBoolean("mediaButtonPerNext", false)`                                                              | false = 上/下一段；true = 上/下一章                                                 |
| 引擎名                | `ReadAloud.ttsEngine`：数字 → `appDb.httpTTSDao.getName(long)`；JSON → `SelectItem.title`；null → 系统 TTS | 有 DB 查询，不能在 Composable 里做                                                  |
| 定时滑块进度          | `EventBus.READ_ALOUD_DS`                                                                                   | 事件里带分钟数，回写滑块                                                            |

### 1.4 已存在的 Compose 通道（这次不用 Fragment 的原因）

- `activity_book_read.xml` 里 `read_menu` 是**全屏** ComposeView，`android:visibility="gone"`，菜单展开时 `visible()`、收起时 `invisible()`。
- `setContent` 里并列两件事：`ReadMenuRoute(...)` 与 `ReadBookDialogHost(state = readBookDialog, onDismiss = { readBookDialog = null })`。
- `ReadBookDialogState` 已有 7 个分支（确认类 6 个 + `ShChoiceDialog` 单选 1 个），都是「纯数据 + 回调字段」。
- **`Dialog` 是独立窗口**，所以 `ReadBookDialogHost` 挂在 `readMenu` 上不受 GONE 影响（源码注释已写明）。反过来，`Popup` 类浮层不能挂这里——文本选择菜单就是因为这个另开了零尺寸 ComposeView。

### 1.5 旧行为清单（迁移必须 1:1 保留）

1. **无遮罩**：`clearFlags(FLAG_DIM_BEHIND)` + `dimAmount = 0`，正文可见。
2. **点面板外关闭**：`BaseDialogFragment` 没关 `cancelable`（默认 true），点外部与返回键都会 dismiss。
3. **底部互斥**：`onFragmentCreated` 里 `bottomDialog++`，自增前的值 > 0 就直接 `dismiss()`；`onDismiss` 里 `bottomDialog--`。
4. **副作用**：`bottomDialog` 0↔1 会触发 `BaseReadBookActivity.onBottomDialogChange()` → `onMenuShow()`/`onMenuHide()`（暂停/恢复自动翻页、隐藏/刷新朗读迷你条），并影响 `upSystemUiVisibility(..., bottomDialog > 0)` 与底部导航栏配色。
5. **播放按钮三态**：`!isRun` → 走 `callBack.onClickReadAloud()`（启动朗读）；`pause` → `ReadAloud.resume()`；否则 `ReadAloud.pause()`。
6. **停止**：`ReadAloud.stop(context)` 后关闭面板。
7. **主菜单**：先 `callBack.showMenuBar()` 再关闭自己。
8. **目录/设置/引擎**：目录走 `callBack.openChapterList()` 且**不关闭**面板；设置、引擎是在面板之上再叠 View 子弹窗（`childFragmentManager`）。

## 2. 目标形态

### 2.1 文件清单与分层

```
ui/book/read/readaloud/            ← 新建包（与 config/ 里的 View 弹窗分开，落地后可整体删掉）
├── ReadAloudPanelState.kt         ← @Immutable data class，纯数据
├── ReadAloudPanelController.kt    ← 持 MutableState，读 service/AppConfig，拼 state
├── ReadAloudPanelRoute.kt         ← ShSheet 容器 + 六块布局（934 行的 ReadMenuScreen 是前车之鉴：
│                                    先按块拆成 private Composable，超 400 行再分文件）
└── ReadAloudPanelDialogs.kt       ← 面板内的定时/语速弹窗状态（走 ReadBookDialogState 或本地 UiState）
```

沿用三层：`ui/shadcn` 原语 → `ui/shwidget` 组装 → 业务实现。新增的「四宫格按钮」不是原语（带业务语义的图标+文字布局），留在业务包内，别塞 `ui/shadcn`。

### 2.2 挂载与宿主改动（3 处）

> **落地修正**：下面这套 `ReadBookDialogState.ReadAloud` 没有采用，改用独立的
> `readAloudPanelVisible` 布尔 + `ReadAloudPanelController`，原因见 §7.3-1（快照会僵、单槽会被顶掉）。

1. `ReadBookDialogState` 加分支：

```kotlin
/** 朗读控制面板（原 ReadAloudDialog）。[state] 由 ReadAloudPanelController 提供 */
data class ReadAloud(val panel: ReadAloudPanelState) : ReadBookDialogState
```

2. `ReadBookDialogHost` 加分支，直接渲染 `ReadAloudPanelRoute(state = state.panel, onAction = ...)`。
3. `ReadBookActivity.showReadAloudDialog()` 从 `showDialogFragment<ReadAloudDialog>()` 改为：

```kotlin
override fun showReadAloudDialog() {
    if (bottomDialog > 0) return              // 保留旧互斥语义
    bottomDialog++                            // 保留 onMenuShow 副作用
    readBookDialog = ReadBookDialogState.ReadAloud(readAloudPanelController.state)
}
```

`onDismiss` 里 `bottomDialog--`。**注意 `bottomDialog` 的档位比较是 `== 1`/`== 0`**（`onBottomDialogChange` 的 `when`），并发叠两个弹层时不会再次触发 `onMenuShow`——这是既有行为，别顺手"修"。

### 2.3 形态：`ShSheet` + `scrimColor` 参数

`ShDrawer` 增加（默认值不变，其他调用方零影响）：

```kotlin
/** 遮罩色；null = 不画遮罩但保留「点外部收起」的点击层（朗读面板要露正文，见 §1.5-1） */
scrimColor: Color? = Color.Black.copy(alpha = 0.4f),
```

面板参数：`show = true`（由 `readBookDialog` 单值状态驱动，天然只有 on/off）、`title = null`（旧面板没有标题行）、`onDismissRequest` 回落 `readBookDialog = null` + `bottomDialog--`。

> `ShSheet` 自带 eInk 灰阶贴层（见 `theme-styles.md` §7.10），这一项迁移后**白捡**——旧 `BaseDialogFragment` 是靠基类给弹窗窗口单独挂 `EInkRender.applyRootLayer` 的。

### 2.4 状态模型

```kotlin
@Immutable
data class ReadAloudPanelState(
    val running: Boolean = false,        // isRun
    val paused: Boolean = false,         // pause
    val timerMinutes: Int = 0,           // timeMinute（章节定时时是滑块回显值）
    val timerByChapter: Int = 0,         // chapterCount > 0 表示章节定时
    val speed: Int = 0,                  // AppConfig.ttsSpeechRate 0..45
    val followSystem: Boolean = true,    // AppConfig.ttsFlowSys
    val skipByChapter: Boolean = false,  // mediaButtonPerNext
    val engineSummary: String = "",      // 已解析好的引擎名
)
```

派生值（`speedText = "${(speed + 5) / 10f}"`、定时文本）在 Composable 里算，别塞 state 里重复存。

### 2.5 组件映射

| 旧控件                               | 新组件                                                                                              | 差异                                                                                         |
| ------------------------------------ | --------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| `ll_speak_engine`（42dp 行）         | `ShItem(title = engineSummary, leading = ShIcon(Volume2), trailing = ShIcon(ChevronDown), onClick)` | 行高 42 → 48dp、左右 16dp（无障碍命中区），内边距变大是规范收益                              |
| `iv_play_pause` 等图标按钮           | `ShIconButton` + `ShIcon(size = AppIcons.md)`                                                       | 命中区按 48dp，图标仍 20-24dp；旧版是 30dp 图标裸放                                          |
| `tv_pre` / `tv_next` 文本按钮        | `ShButton(variant = Ghost)` 或 `ShItem` 内嵌文本                                                    | 旧版是 14sp 可点文本，无边框                                                                 |
| `seek_timer` / `seek_tts_speechRate` | `ShSlider(value, onValueChange, valueRange = 0f..180f / 0f..45f, onValueChangeFinished = ...)`      | 拖动中只改显示值、抬手才落盘（与旧 `onStopTrackingTouch` 一致）                              |
| `cb_tts_follow_sys`                  | `ShSwitch`                                                                                          | 关闭时整组禁用并回显 `AppConfig.defaultSpeechRate`                                           |
| `iv_timer` / `tv_timer`              | `ShIcon` + `ShBadge` 或文本                                                                         | `tvTimer` 可点 → 选定时模式                                                                  |
| 底栏四宫格                           | 业务包内 `PanelActionButton(icon, label, onClick)`                                                  | 图标 20dp + 文字 `ReedenTypeScale.xs`，等宽四列                                              |
| 面板容器                             | `ShSheet` + `ShPanelSurface`（不用，靠 ShDrawer 内部）                                              | 不要在页面里重写 `clip + background + border` 三件套                                         |
| 定时模式单选 / 章节数输入            | `ShChoiceDialog`（模式与分钟数）/ `NumberPickerDialog`（章节数）                                    | 旧版是 `selector()` + 裸 `AlertDialog.Builder`，且文案是硬编码中文，迁移时补进 `strings.xml` |

### 2.6 配色

面板底色是**阅读页底部菜单背景**（旧代码 `requireContext().bottomBackground`），文字是 `getPrimaryTextColor(isLight)`，**不是** Reeden 主题槽位，也不是阅读背景色。

正解：把 `ReadMenuScreen.kt` 里私有的 `copyForImmersiveMenu(bg, text)` 提取成 `internal` 共享函数（建议新文件 `ui/book/read/menu/ReadMenuTokens.kt`），菜单与朗读面板共用一份口径；朗读面板传 `bottomBackground` 而不是 `state.backgroundColor`。禁止在面板里 `Color(0xFF...)` 硬编码（`theme-styles.md` §7.1）。

## 3. 分阶段实施

### 阶段 1：状态桥（不碰 UI）

- 新建 `ReadAloudPanelState` / `ReadAloudPanelController`（读 `BaseReadAloudService`、`AppConfig`、`ReadAloud.ttsEngine` → 引擎名两处解析统一收这里）。
- `ReadBookActivity.observeLiveBus()` 里把 `ALOUD_STATE`、`READ_ALOUD_DS` 转发给 controller；`SpeakEngineDialog.CallBack.upSpeakEngineSummary()` 也转发（Activity 实现该接口）。
- 验收：旧 View 面板打开时数据仍正确（这一步不改行为）。

### 阶段 2：壳与静态视觉

- `ShDrawer` 加 `scrimColor`（默认值不变）。
- 新建 `ReadAloudPanelRoute`，按 §2.5 铺六块，先用 `ReadAloudPanelState` 的默认值静态渲染。
- `ReadBookDialogState.ReadAloud` + `ReadBookDialogHost` 分支 + `showReadAloudDialog()` 改造（§2.2）。
- 临时开关：`AppConfig` 心跳开关或直接 `if (false)` 保留旧路径一周，便于对比。
- 验收：面板能贴底弹出、无遮罩、点外部/返回键关闭、`bottomDialog` 副作用与旧版一致（自动翻页暂停、迷你条隐藏）。

### 阶段 3：交互闭环

- 播放/暂停/停止、上/下段/章、语速（±、滑块、跟随系统）、定时（模式单选、分钟滑块、章节数输入）。
- 记 §1.5-5 的坑：**面板里的播放按钮在 `!isRun` 时不能回调 `onClickReadAloud()`**——那个方法在非悬浮 UI 模式下会再 `showReadAloudDialog()`，形成"点播放又弹一个面板"。改为直接调启动逻辑（`toggleReadAloud(launchUi = false, ...)`）并保持面板打开。
- 子弹窗：设置 → `showDialogFragment<ReadAloudConfigDialog>()`；引擎 → `SpeakEngineDialog`。两者是独立 window，叠在 Compose Dialog 之上需要装机确认层级（风险台账第 3 条）。
- 验收：见 §5。

### 阶段 4：删旧与收尾

- 删 `ReadAloudDialog.kt`、`dialog_read_aloud.xml`、`ReadAloudDialog.CallBack` 接口；`ReadBookActivity` 里 `bottomDialog` 的加减改为状态驱动。
- 全仓 grep `ReadAloudDialog`、`dialog_read_aloud`、`ll_to_backstage` 等控件 id，确认零引用（按方法体判定，不裸计数）。
- 更新 `docs/architecture/Compose重写方案.md` 台账与本文件（归档到 `docs/archive/`）。

## 4. 风险台账

| #   | 风险                                                   | 影响                                                    | 对策                                                                          |
| --- | ------------------------------------------------------ | ------------------------------------------------------- | ----------------------------------------------------------------------------- |
| 1   | 面板内「播放」回调 `onClickReadAloud()` 递归弹面板     | 点播放弹出第二个面板                                    | 面板内不复用该方法，直接启动朗读（§3 阶段 3）                                 |
| 2   | `bottomDialog` 副作用丢失                              | 自动翻页不停、迷你条不隐藏、系统栏露出                  | 打开/关闭时手动 `++/--`，并验收 `onMenuShow` 两条副作用                       |
| 3   | Compose Dialog 与 View DialogFragment 的窗口层级不确定 | 引擎/设置子弹窗可能被压在朗读面板下面                   | 装机确认；不行就先把两个子弹窗也并进 `ReadBookDialogState`（后续独立任务）    |
| 4   | `readMenu` ComposeView 初始 GONE                       | 从迷你条长按进面板时若挂在 `ReadMenuRoute` 内部则不组合 | 挂 `ReadBookDialogHost`（与菜单并列），不要挂进 `ReadMenuRoute`               |
| 5   | 语速改动要"重读当前段"                                 | 只改 `AppConfig` 不 restart，听感不变                   | 复刻 `upTtsSpeechRate()`：运行中 `pause()` → `upTtsSpeechRate()` → `resume()` |
| 6   | 定时滑块 `READ_ALOUD_DS` 回写与用户拖动打架            | 拖动中被事件改回原值                                    | 拖动中不接收事件（本地 `isDragging` 标记），抬手落盘后再同步                  |
| 7   | 配色走错源（用阅读背景色而非 `bottomBackground`）      | 面板与旧版有色差                                        | 用 §2.6 的共享 tokens 函数，传 `bottomBackground`                             |
| 8   | 字号/间距裸写                                          | 违反 `theme-styles.md` §7.2                             | 全部取 `AppSpacing` / `ReedenTypeScale` / `AppIcons`，新数值先进 `AppDimens`  |

## 5. 验证口径

装机（真机或模拟器，API 29+）逐条过：

1. 菜单点「朗读」→ 面板从底部弹出，**正文不变暗**，面板底色=阅读菜单底色、文字跟阅读文字色。
2. 点正文任意处 → 面板关闭；返回键 → 面板关闭；下拉超过 96dp → 面板收起。
3. 面板打开时：自动翻页暂停、朗读迷你条隐藏；关闭后恢复。
4. 播放/暂停图标随状态切换；「停止」后朗读服务停止且面板关闭。
5. 上/下按钮在 `mediaButtonPerNext` 开/关两种配置下分别跳章/跳段。
6. 语速 ±、拖动滑块、跟随系统开关：数值显示 = `(v+5)/10`，运行中改完当段重读。
7. 定时：时间模式（0/5/10/15/30/60/90/180）、章节模式（输入 0 = 取消、超剩余章数 = 提示、正常 = 生效并禁用时间滑块）。
8. 四宫格：目录（打开目录页，面板不消失）、主菜单（收起面板并展开菜单）、退到后台（关闭面板退到后台继续朗读）、设置（叠出朗读设置弹窗并能返回）。
9. 引擎选择：切换引擎后回到面板，引擎名即时更新。
10. 墨水屏开关打开：面板整体灰阶（含图标与表情符号）。
11. 阅读主题切换（含沉浸式/非沉浸式菜单）：面板配色跟随，不出现"硬币白底 + 白字"。

## 6. 范围外（明确不做）

- `ReadAloudActivity`（独立朗读页）整页 Compose 化——视觉是封面取色渐变，得单独设计 palette，不进本期。
- `ReadAloudConfigDialog` / `SpeakEngineDialog` 的 Compose 化——本期只保证能调起。
- 悬浮 UI（`AppConfig.readAloudFloatingUi`）与迷你条——View 实现，不动。
- 顺手修旧的硬编码中文提示（`"保存设定时间成功！"` 等）：迁到 `strings.xml` 时**只做等价搬运**，不新写文案。

## 7. 落地记录（2026-10-24，待装机验收）

阶段 1~4 一次性做完，未保留旧路径（面板是纯 UI 迁移，没有「一半新一半旧」的中间态可留）。

### 7.1 新增

| 文件                                                 | 内容                                                                                    |
| ---------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `ui/book/read/readaloud/ReadAloudPanelState.kt`      | `@Immutable` 状态 + `READ_ALOUD_TIMER_MAX` / `READ_ALOUD_SPEED_MAX` 两个共享上限常量    |
| `ui/book/read/readaloud/ReadAloudPanelAction.kt`     | 17 个语义动作（播放/停止/跳段/跳章/四宫格/语速/定时）                                   |
| `ui/book/read/readaloud/ReadAloudPanelController.kt` | 持 `mutableStateOf`；`refreshRuntime` / `refreshChapterInfo` / `refreshEngine` 三档刷新 |
| `ui/book/read/readaloud/ReadAloudPanelRoute.kt`      | `ShSheet` + 六块布局 + 拖动中的本地临时值（定时分钟、语速）                             |
| `ui/book/read/readaloud/ReadAloudPanelDialogs.kt`    | 定时模式单选 / 时间列表 / 章节数输入（`ShChoiceDialog` + `TextInputDialog`）            |
| `ui/book/read/menu/ReadMenuTokens.kt`                | `copyForReadMenu`，菜单与面板共用的配色推导（原 `ReadMenuScreen` 私有函数提级）         |

### 7.2 改动

- `ShDrawer` / `ShSheet` 加 `scrimColor: Color?`（默认 `Black@40%`，`null` = 不画遮罩但保留全屏点击层）。旧版 `dimAmount = 0` 靠它还原。
- `ReadBookActivity`：`showReadAloudDialog()` 改为置 `readAloudPanelVisible`；新增 `handleReadAloudPanelAction` / `closeReadAloudPanel` / `setReadAloudTimerByChapter` / `restartReadAloudForSpeechRate`；`observeLiveBus` 增加 `READ_ALOUD_DS` 转发，`ALOUD_STATE` 里刷运行态；类声明由 `ReadAloudDialog.CallBack` 换成 `SpeakEngineDialog.CallBack`（`onClickReadAloud()` 去掉 `override`，菜单事件仍在调它）。
- 删除 `ReadAloudDialog.kt`、`dialog_read_aloud.xml`；新增 8 条字符串（中英各一份）。

### 7.3 与计划的差异（3 处，均为落地时发现的问题）

1. **没有走 `ReadBookDialogState.ReadAloud` 分支，改用独立的 `readAloudPanelVisible` 布尔。**
   计划里「`ReadBookDialogState` 单值天然只有 on/off」只解决了**开关**，但面板要跟着
   `ALOUD_STATE` / `READ_ALOUD_DS` 实时变（播放图标、定时剩余），而 `readBookDialog` 放进去的是**快照**，
   会僵在打开那一刻；另外它是单槽，任何确认类弹窗（跳章确认等）都会把面板顶掉。
   现在三个窗口并列在同一个 ComposeView 里，互不干扰。面板状态由 controller 持 `MutableState`，
   宿主读它才算订阅。
2. **`ShDrawer` 的 `scrimColor` 用 `Color?` 而不是 `Color`。** `null` 表达「不要色但**要**点击层」，
   比 `Transparent` 少一层混合，语义也更直白。
3. **阶段 3 的「关掉面板再弹设置」没有采用。** 设置 / 引擎仍是叠在面板上的独立窗口（与旧版一致），
   窗口层级留给装机确认（风险台账第 3 条）。

### 7.4 已知遗留

- 旋转屏会丢面板（`readAloudPanelVisible` 是普通状态，未做 `onSaveInstanceState`）——旧
  `DialogFragment` 会被重建。优先级低，验收时若觉得别扭再补。
- 从「设置 → 引擎」换的引擎不会即时刷新面板标题（`SpeakEngineDialog.CallBack` 走 `parentFragment`
  优先，回调落在 `ReadAloudConfigDialog`）；从面板直接点引擎行换的会刷。旧版同样如此。
