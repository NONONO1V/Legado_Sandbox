# Compose UI 自写 vs Sh* 组件 分析报告

> 生成范围：`app` 模块下全部含 `@Composable` 的 `.kt` 文件（已排除 `ui/shadcn` 原语层与 `ui/shwidget` 组装层自身定义；`modules/web` 为独立 Vue 工程，不计入）。
> 分析脚本：`reports/analyze_compose.py`；中间数据：`reports/compose_ui_data.json`、`reports/compose_ui_classification.csv`。
> 扫描口径：**代码口径**——先剥离注释/KDoc 与字符串字面量内容、跳过 import 行，再要求「该文件确有对应 M3 import」且「是调用形态」才计入候选（详见 §2 方法论）。

## 1. 摘要

- **Compose 文件总量**：368 个（全部位于 `app` 模块）。
- **Sh\* 原语层（`ui/shadcn/`）**：60 个文件，Material3 的**唯一合法替代**，全部基于 `androidx.compose.foundation` 自建。
- **ShWidget 组装层（`ui/shwidget/`）**：23 个文件，用 `Sh*` 拼装出来的复合组件（弹窗/面板/操作栏等），只依赖 `ui/shadcn/` 与 `ui/theme/`。
- **参与「使用」分类的业务文件**：285 个。
- **Sh\* 使用分布**：重度使用 115 个、部分使用 68 个、纯自写（无任何 Sh\*） 102 个 → **Sh\* 使用率 64.2%**。
- **Material3 导入**：4 个文件仍有 `material3` 导入（`ui/theme/AppColorTokens.kt`、`ui/theme/AppTypography.kt`、`ui/theme/ComposeActivitySupport.kt`、`ui/theme/LegadoTheme.kt`），全部属于 `ui/theme/` 桥接层——规范允许的唯一豁免（`MaterialTheme`/`ColorScheme` 只能从 M3 反推，见 `structure.md`）；**业务代码侧为 0**。
- **可迁移构造点**：**0 处**——业务代码里已不存在 M3 原语调用（唯一残留是 `ui/theme/` 桥接层内部自用）。
- **口径清洗**：旧版裸匹配得到 164 处候选，改用代码口径复核后 164 处全部是注释/字符串/import 行/同名定义的误命中，剩余 0 处；本版先清洗再统计（明细见 §7 附录）。

**一句话结论**：**M3 原语层已经清零**——组件的迁移工作结束，剩下的 36% 纯自写文件不是「该换 Sh\* 却用了 M3」，而是在 foundation/Canvas 层面自绘列表项与图形；M3 导入仅剩 4 个 `ui/theme/` 桥接文件。后续 Compose 化的空间**不在换组件，而在把整页/整弹窗从 View 体系搬进 Compose**，那部分不在本报告口径内（见 §6 末）。

> 口径提醒：本表只统计 `app` 模块内**含 `@Composable` 的文件**。仍是纯 View 的页面（整页 Activity、`DialogFragment` 弹窗）**不会出现在任何统计里**，但它们才是当前剩余工作量的主体；本报告回答的是「已经用了 Compose 的地方，还用不用 M3」。

## 2. 方法论

- **文件级分类**：对每个业务 Compose 文件，检测是否 `import io.legado.app.ui.shadcn` / `import io.legado.app.ui.shwidget` 或调用 `Sh[A-Z]\w*\(`。
  - `Sh*-重度`：Sh* 调用 ≥ 5 次或覆盖 ≥ 4 个不同 Sh* 组件；`Sh*-部分`：有用 Sh* 但较少；`纯自写`：无任何 Sh* 调用。
- **构造级定位**：在全部业务文件中，按项目官方 `m3-to-shadcn-mapping.md` 对照表，用正则逐行匹配 M3 原语（如 `Card`→`ShCard`、`AlertDialog`→`ShDialog`、`TopAppBar`→`ShTopBar`、`TabRow`→`ShTabs`、`OutlinedTextField`→`ShInput` 等），记录 `file:line` 与建议 Sh* 替代。
- **代码口径清洗**：匹配前先把注释/KDoc 与字符串字面量内容**原地抹成空格**（保留换行与字符位置，行号不变），并跳过 `import` 行；再要求「该文件确有 `import androidx.compose.material3.X`」且「命中处是调用形态 `X(`」，才计为候选。
  - KDoc 与字符串内容一并抹掉，是因为旧版裸匹配把「多行分类 Tab +」这类英文单词、`DetailRow("Dialog", …)` 这类字面量、`import …shadcn.ShCard` 这类 import 路径全算成了调用，候选数虚高一个数量级（实测 160 → 0）。
  - 「先看 import」这一步是编译期事实：Compose 里调 `ModalBottomSheet` 若无 material3 import，只能来自 `ui/shwidget` 的同名包装或本文件自写的 `private fun Badge`。
- **M3 泄漏检测**：`import androidx.compose.material3` 或（清洗后）代码中出现 `MaterialTheme` / 上述 M3 原语。
- **归类约定**（按用户确认）：`ui/widget` 的 App 级控件**计入自写 UI**（二元划分：Sh* 与非 Sh*）；迁移建议中单列其高杠杆价值。
- **分层排除**：`ui/shadcn/`（原语层）与 `ui/shwidget/`（组装层）自身定义不参与分类统计，两者只计入组件集。

## 3. Sh\* 原语层概览（60 文件）

下表按功能归类（组件文件清单来自 `ui/shadcn/` 目录）：

- **容器/基础**（12）：ShAspectRatio, ShAvatar, ShBadge, ShCard, ShEmpty, ShItem, ShKbd, ShPanelSurface, ShPullToRefresh, ShScrollArea, ShSeparator, ShSkeleton
- **按钮/选择**（5）：ShButton, ShButtonGroup, ShChip, ShIcon, ShToggle
- **选择/标签**（6）：ShCheckbox, ShLineTabs, ShRadioGroup, ShRadioGroupItem, ShSwitch, ShTabs
- **输入**（10）：ShCodeInput, ShCombobox, ShDatePicker, ShInput, ShInputGroup, ShLabel, ShNativeSelect, ShSelect, ShSlider, ShTextarea
- **进度**（2）：ShProgress, ShSpinner
- **浮层/反馈**（9）：ShAlert, ShAlertDialog, ShChoiceDialog, ShDialog, ShDrawer, ShPopover, ShSheet, ShToast, ShTooltip
- **导航/栏**（4）：ShActionBar, ShBottomBar, ShSidebar, ShTopBar
- **数据/菜单**（11）：ShBarChart, ShCalendar, ShCarousel, ShCollapsible, ShCommand, ShContextMenu, ShDropdownMenu, ShLineChart, ShPagination, ShSettings, ShTable
- **排版/令牌**（1）：ShTypography

> 注：部分组件无同名文件（如 `ShIconButton` 定义在 `ShButton.kt`、`ShAccordion` 在 `ShCollapsible.kt`），检索应按 composable 名而非文件名。

### 3.1 ShWidget 组装层概览（23 文件）

组装层 = **用 `Sh*` 拼装出来的复合组件**，命名不带 `Sh` 前缀（`TextInputDialog` 而不是 `ShTextInputDialog`），只准依赖 `ui/shadcn/` 与 `ui/theme/`。判定与规则见 `docs/project-rules/compose/structure.md` §1.1。

| 组件                     | 用途                                                      |
| ------------------------ | --------------------------------------------------------- |
| `AdaptiveDialog`         | 自适应尺寸弹窗                                            |
| `BlockProgressChip`      | 屏蔽规则进度悬浮芯片（点击进屏蔽规则配置）                |
| `BookBottomSheet`        | 书籍底部面板                                              |
| `CodeInputDialog`        | JSON / 代码输入弹窗（走 `ShCodeInput` 纯 Compose 高亮）   |
| `ConfirmDialog`          | 二次确认                                                  |
| `DetailSlider`           | 详情滑杆                                                  |
| `DialogScaffold`         | 弹窗骨架（标题/正文/按钮区）                              |
| `EmptyContent`           | 列表空态占位（居中提示，不吞手势）                        |
| `ExploreKindSelectSheet` | 发现分类选择面板                                          |
| `LargePanelDialog`       | 大面板弹窗                                                |
| `LoadMoreFooter`         | 列表加载更多 footer（转圈 / 失败重试 / 到底文案）         |
| `Markdown`               | Markdown 正文渲染（multiplatform-markdown-renderer 封装） |
| `ModalBottomSheet`       | 底部面板（= `ShDrawer(side = Bottom)`）                   |
| `MultiChoiceDialog`      | 多选（仅确认时提交）                                      |
| `NumberPickerDialog`     | 数值选择弹窗（声明式）                                    |
| `PageTopBar`             | 页面顶栏                                                  |
| `PlainTextDialog`        | 纯文本弹窗（日志堆栈 / 文件内容 / 源码片段）              |
| `SearchableChoiceDialog` | 长列表搜索单选                                            |
| `SelectActionBar`        | 列表多选操作栏（全选+计数 / 反选 / 主操作 / 溢出菜单）    |
| `SettingsActionRow`      | 设置项行                                                  |
| `StepButton`             | 数值步进按钮（− / ＋）                                    |
| `TagGridDialog`          | 标签网格选择弹窗                                          |
| `TextInputDialog`        | 单行/多行文本输入弹窗                                     |

> 业务弹窗**不进组装层**（如 `CustomHelpDocManageDialog` / `SourceInfoDialog` / `BackupSelectorDialog`）——它们虽用 `Sh*`，但属于业务实现层。

## 4. 自写 UI 与 Sh* 的主要差异

| 维度      | 自写 UI（foundation/M3 直写）                   | Sh* 组件                                                   |
| --------- | ----------------------------------------------- | ---------------------------------------------------------- |
| 主题取色  | 易直接用 `MaterialTheme.colorScheme.*` 或裸色值 | 统一走 `LocalAppColorTokens.current.*` 语义槽位            |
| 字号/间距 | 易裸 `sp`/`dp` 或 `MaterialTheme.typography.*`  | 统一 `ReedenTypeScale` / `AppSpacing` / `AppIcons`(Lucide) |
| 一致性    | 各屏自行实现，风格易漂移                        | 全端统一 shadcn 视觉语言，与 Flutter 端 Reeden 对齐        |
| 规范合规  | 存在 M3 泄漏风险（4/285 文件）                  | 明确禁止 M3，内部已贴 `eInkGrayscale` 等约定               |
| 可维护性  | 同款控件（Card/Button/Dialog/顶栏）被反复手写   | 一处定义、跨页复用                                         |

自写 UI 的常见不一致信号：裸 `dp`/`sp` 字面量、直接 `MaterialTheme.colorScheme`、以及同款容器/按钮/顶栏各屏重写一遍。注意组件级的 M3 直用**已经清零**（§6.1），这里说的重复是 foundation 层面的自绘与封装差异，不是「还在用 M3」。

## 5. 分布地图

### 5.1 按顶层 `ui/` 目录

| 目录           |  文件数 | Sh*-重度 | Sh*-部分 |  纯自写 | M3泄漏 | Sh*使用率 |
| -------------- | ------: | -------: | -------: | ------: | -----: | --------: |
| ui/book        |      71 |       35 |       20 |      16 |      0 |       77% |
| ui/main        |      68 |       23 |       17 |      28 |      0 |       59% |
| ui/config      |      38 |       17 |        5 |      16 |      0 |       58% |
| ui/widget      |      30 |        9 |        9 |      12 |      0 |       60% |
| ui/debug       |      14 |        7 |        0 |       7 |      0 |       50% |
| ui/debuglog    |      13 |        5 |        6 |       2 |      0 |       85% |
| ui/theme       |       8 |        0 |        0 |       8 |      4 |        0% |
| ui/file        |       6 |        0 |        5 |       1 |      0 |       83% |
| ui/about       |       5 |        5 |        0 |       0 |      0 |      100% |
| ui/association |       5 |        1 |        4 |       0 |      0 |      100% |
| ui/video       |       4 |        2 |        0 |       2 |      0 |       50% |
| base           |       2 |        0 |        0 |       2 |      0 |        0% |
| ui/dict        |       2 |        1 |        0 |       1 |      0 |       50% |
| ui/download    |       2 |        2 |        0 |       0 |      0 |      100% |
| ui/module      |       2 |        0 |        1 |       1 |      0 |       50% |
| ui/permission  |       2 |        0 |        1 |       1 |      0 |       50% |
| ui/replace     |       2 |        1 |        0 |       1 |      0 |       50% |
| ui/rss         |       2 |        1 |        0 |       1 |      0 |       50% |
| ui/source      |       2 |        2 |        0 |       0 |      0 |      100% |
| ui/upload      |       2 |        1 |        0 |       1 |      0 |       50% |
| ui/urlRecord   |       2 |        1 |        0 |       1 |      0 |       50% |
| model          |       1 |        0 |        0 |       1 |      0 |        0% |
| ui/blockrule   |       1 |        1 |        0 |       0 |      0 |      100% |
| ui/help        |       1 |        1 |        0 |       0 |      0 |      100% |
| **合计**       | **285** |  **115** |   **68** | **102** |  **4** |   **64%** |

### 5.2 按文件类别

| 类别           | 文件数 | Sh*-重度 | Sh*-部分 | 纯自写 | M3泄漏 |
| -------------- | -----: | -------: | -------: | -----: | -----: |
| business-local |    183 |       57 |       49 |     77 |      0 |
| screen         |     64 |       49 |       10 |      5 |      0 |
| app-widget     |     30 |        9 |        9 |     12 |      0 |
| theme          |      8 |        0 |        0 |      8 |      4 |

> `app-widget`（`ui/widget`）与 `business-local`（业务私有组件）是 Sh* 渗透最低的两类，但组件级已无可迁项（§6.1）；它们的问题是「自绘封装未被替换」，不是 M3 泄漏。

## 6. 迁移建议

### 6.1 按目标组件聚合（自写原语 → 建议 Sh*）

**0 处。** 清洗后业务代码里已没有 M3 原语调用可迁。旧口径里最扎眼的几个数字现在都能对上账：

- `Tab`（旧 94 处）：全部是注释里的英文单词，如「多行分类 Tab +」——该原语在业务代码里一次调用都没有。
- `Surface`（旧 14 处）/ `Scaffold`（旧 7 处）/ `AlertDialog`（旧 7 处）：同上，命中位置在 KDoc、字符串与 `import` 路径上。
- 少数确实存在的同名调用也不是 M3：`ui/main/MainBottomBar.kt` 的 `Badge` 是本文件 `private fun Badge`，`ui/main/homepage/manage/HomepageModuleManageSheet.kt` 的 `ModalBottomSheet` 是 `ui/shwidget` 的同名包装。

结论：**按钮 / 容器 / 顶栏 / 输入 / 弹层这些组件级替换已经做完了**，不存在「批量把 M3 换成 Sh*」的待办。

### 6.2 `ui/widget` App 级控件

该目录内**0 处** M3 原语可迁（清洗后）。以下为已完成的记录，留作新代码的参照：

重点对象（结合官方映射文档）：

- ~~`AppPageTopBar`~~：**已不存在**——2026-10-20 原文件改名为 `ui/shwidget/PageTopBar.kt` 并改挂 `ShTopBar`；存量页面走 `PageTopBar`（薄封装），新页面一律 `ShTopBar`。
- ~~`AppScaffold`~~：已去 M3（2026-10-21 改为 `Column` + `Box(weight)` 自绘，`@OptIn(ExperimentalMaterial3Api)` 一并去掉）；`ui/widget/components/` 至此**全目录无 M3**，业务页 M3 导入已清零（仅剩 `ui/theme` 桥接层豁免）。
- `AppBookCover`、`ui/widget/components/card/*`：自写卡片 → `ShCard`（含 `shListCard` 一行一卡）。
- `ui/widget/components/dialog/*`（`AppConfirmDialog` 等）：M3 `AlertDialog` → `ShDialog` / `ShAlertDialog`。
- `ui/widget/pullrefresh/*`：AOSP 移植的下拉刷新，新页面改用 `ShPullToRefreshBox`（需外层包 `CompositionLocalProvider(LocalOverscrollFactory provides null)`）。

### 6.3 候选最密集的文件（Top 15）

无候选——清洗后为 0。

### 6.4 各类原语迁移示例（file:line）

无候选——清洗后为 0，`sample_by_target` 为空。

### 6.5 已落地的去 M3 参照（来自 `m3-to-shadcn-mapping.md`）

可作为端到端迁移样板，优先模仿：

- `ui/download/DownloadManageScreen.kt`：首个完整去 M3 页，原 `AppPageTopBar`（已删除，现为 `ui/shwidget/PageTopBar`）+`TabRow`+`Badge`+`MaterialTheme` → `ShTopBar`+`ShTabs`+`ShCountBadge`+语义令牌。
- `ExploreKindSelectSheet`、`BlockRuleConfigDialog`、`BookBottomSheet`、`HeatmapCalendar`：四处独立 `ModalBottomSheet`/`OutlinedTextField` 直用页已全部迁到 `ShSheet`/`ShInput`/`ShButton`/`ShChip` 等（注意 `HeatmapCalendar` 热力图配色改为语义槽映射，需实机核对）。

### 6.6 迁移顺序建议（来自官方 Checklist）

1. 删 `androidx.compose.material3.*` 导入；2. 先替换容器（`Surface/Card/Scaffold`）再替换叶子（`Text/Icon/Button`）；3. `MaterialTheme.colorScheme` → `LocalAppColorTokens.current`；4. 字号/间距/动画收口到 `ReedenTypeScale`/`AppSpacing`/`AppMotion`；5. 弹层补 `eInkGrayscale`（用 Sh* 则内部已贴）；6. 暂不可迁片段挂 `@Suppress("LegadoUiViolation")` + TODO。

### 6.7 本报告口径之外：剩余工作在哪

本报告只覆盖**已经用 Compose 写的地方**。组件级替换归零后，Compose 化的剩余量全部在另一侧——**仍是纯 View 的页面**，它们不进本报告任何一张表：

- 整页 Activity 仍以 XML 布局 + `setContentView` 承载（阅读页、书源编辑、订阅源编辑、搜索、缓存管理等），逐页搬成 `BaseComposeActivity` + Screen。
- `DialogFragment` 弹窗仍以 XML 承载，逐类搬成 `BaseComposeDialogFragment` + `ShSheet`/`ShDialog`。

口径划分与推进顺序见 `docs/architecture/` 下的主界面 Compose 化计划与 Compose 重写方案。

## 7. 附录

- **M3 导入文件数**：4 / 285（`ui/theme/AppColorTokens.kt`、`ui/theme/AppTypography.kt`、`ui/theme/ComposeActivitySupport.kt`、`ui/theme/LegadoTheme.kt`），均在 `ui/theme/` 桥接层。
- **自写原语频率**：清洗后为 0，明细见下表。
- **旧口径对照**：裸匹配 164 处 → 代码口径 0 处，剔除 164 处假阳性。

| 原语                        | 被剔除的误命中 |
| --------------------------- | -------------: |
| `Tab`                       |             94 |
| `Surface`                   |             14 |
| `AlertDialog`               |              7 |
| `Scaffold`                  |              7 |
| `DropdownMenu`              |              5 |
| `Badge`                     |              5 |
| `Snackbar`                  |              4 |
| `Switch`                    |              4 |
| `OutlinedTextField`         |              3 |
| `ModalBottomSheet`          |              3 |
| `Card`                      |              3 |
| `TextButton`                |              2 |
| `FilterChip`                |              2 |
| `DropdownMenuItem`          |              2 |
| `RadioButton`               |              2 |
| `TopAppBar`                 |              2 |
| `Slider`                    |              1 |
| `TabRow`                    |              1 |
| `IconButton`                |              1 |
| `Checkbox`                  |              1 |
| `CircularProgressIndicator` |              1 |

- **完整文件分类表**：见 `reports/compose_ui_classification.csv`（含每个文件的目录、类别、分类、M3 标记、Sh* 调用次数与涉及的 Sh* 组件）。
- **构造级候选明细**：见 `reports/compose_ui_data.json` 的 `records`/`candidates` 字段。

---

报告由分析脚本自动生成；数量以 `app` 模块源码实扫为准。Sh\* 使用率 = (重度+部分)/非 Sh\* 文件数 = 183/285 ≈ 64.2%。
