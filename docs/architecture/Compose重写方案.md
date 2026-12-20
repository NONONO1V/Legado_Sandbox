# Compose 重写方案

> legado 从 View 体系向 Jetpack Compose 的整体迁移。本文件讲**架构与策略**；
> 现行主题、组件与迁移规范见 [material3.md](../project-rules/compose/material3.md)、
> [compose/README.md](../project-rules/compose/README.md) 与
> [migration-review.md](../project-rules/compose/migration-review.md)。
> **方向变更（2026-12-15）**：Compose 业务界面已改为 Material 3；配色由应用主题的 `M3ThemeRoles` 经官方 `lightColorScheme()` / `darkColorScheme()` 生成，不再取系统 Material You 动态色，也不再支持 Reeden `.red` 主题包。下文 Sh* 组件层、shadcn 视觉基准与旧「M3 禁用」表述只用于理解存量 Sh* 代码，不再约束新代码。

## 1. 目标与硬约束

- **统一 UI 层**：新界面一律 Compose；存量 View 页分阶段迁移，过渡期豁免见 `migration-review.md §13`。
- **组件体系（2026-12-15 起）**：新代码直用 Material 3（`androidx.compose.material3`），配色取 `MaterialTheme.colorScheme`
  （由 M3 角色色生成），规范见 [material3.md](../project-rules/compose/material3.md)。原「禁用 M3 / 通用组件走 `ui/shadcn/`」已取消；
  存量 Sh* 页继续维护，逐步迁移。
- **视觉基准 = Material 3**：新页面按 M3 规范取色、排版和组件，不贴近上游 View 版；旧 shadcn / Reeden
  视觉只描述未迁移的存量 Sh* 页。
- **foundation 自绘**：仅指存量 `Sh*` 组件的历史实现（`androidx.compose.foundation` + 自绘 `Canvas`），
  新 M3 页面不再照此自绘。
- **卡片（存量 `Sh*` 口径）**：存量 `Sh*` 页的卡片容器继续按 `ShCard` 规则维护；新 M3 页面使用 `Card` / `Surface`
  与 `MaterialTheme` 体系，不强制套 `ShCard`。

## 2. 分层架构

```
ui/theme/     语义令牌层：AppColorTokens · ReedenTypeScale · AppSpacing · AppDimens · AppIcons
ui/shadcn/    Sh* 通用组件层（foundation 自绘、无 M3、带 @Preview）
ui/<feature>/ 各功能页（Compose），消费 Sh* + 令牌
ui/widget/    存量 View 组件（迁移过渡期与 Compose 共存）
```

- **单向依赖**：Feature 页 → `Sh*` 组件 → 令牌；组件不反向依赖页面。
- **取色一律走令牌**：组件内 `LocalAppColorTokens.current`，禁止 `MaterialTheme.colorScheme`、禁止硬编码色值。
- **样式出口**：文本用 `shTitleStyle()/shBodyStyle()/shMutedStyle()`，间距用 `AppSpacing`，
  圆角/尺寸用 `AppDimens` 或令牌 `radius`/`cardRadius`。

## 3. Sh* 组件层

命名对齐 shadcn：kebab-case 组件名 → `Sh` + PascalCase（`dropdown-menu`→`ShDropdownMenu`、
`sheet`→`ShSheet`、`separator`→`ShSeparator`、`radio-group`→`ShRadioGroupItem` …）。

**已对齐 shadcn 的组件**（`ui/shadcn/`，60 个文件 / 80+ composable，按 shadcn 分类）：

| 分类        | 组件                                                                                                                                                                                                                                                  |
| ----------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 按钮        | `ShButton`（带 `leadingIcon`） · `ShIconButton` · `ShButtonGroup` · `ShToggle` · `ShToggleGroup`                                                                                                                                                      |
| 容器 / 浮层 | `ShCard`（含 `shListCard`） · `ShDialog` · `ShDialogTitle` · `ShSheet`（`title` 可空） · `ShAlertDialog` · `ShChoiceDialog` · `ShDrawer` · `ShAspectRatio` · `ShAvatar` · `ShScrollArea` · `ShSeparator`                                              |
| 导航 / 结构 | `ShTabs` · `ShSidebar` · `ShSidebarGroup` · `ShSidebarMenuItem` · `ShCollapsible` · `ShAccordion` · `ShAccordionItem` · `ShCarousel` · `ShCarouselDots`                                                                                               |
| 选择 / 开关 | `ShSwitch` · `ShCheckbox` · `ShRadioGroupItem` · `ShChip` · `ShKbd` · `ShKbdGroup`                                                                                                                                                                    |
| 展示        | `ShBadge` · `ShCountBadge` · `ShItem` · `ShIcon` · `ShSpinner` · `ShProgress` · `ShSkeleton` · `ShEmpty` · `ShAlert` · `ShTable` · `ShTableHeader` · `ShTableRow` · `ShCalendar` · `ShBarChart` · `ShLineChart`                                       |
| 输入 / 选择 | `ShInput` · `ShInputGroup` · `ShInputGroupAddon` · `ShInputGroupButton` · `ShTextarea` · `ShLabel` · `ShField` · `ShSelect` · `ShNativeSelect` · `ShCombobox`                                                                                         |
| 菜单        | `ShDropdownMenu` · `ShDropdownMenuItem` · `ShDropdownMenuSeparator` · `ShDropdownMenuLabel` · `ShDropdownMenuCheckboxItem` · `ShDropdownMenuRadioGroup` · `ShDropdownMenuRadioItem` · `ShContextMenu` · `ShPopover` · `ShCommand` · `ShCommandDialog` |
| 反馈        | `ShTooltip` · `ShToast` · `ShToastViewport` · `ShSlider` · `ShPagination` · `ShDatePicker`                                                                                                                                                            |

> 文本样式出口 `shTitleStyle()/shBodyStyle()/shMutedStyle()` 在 `ShTypography.kt`。注意部分组件与其子项（如
> `ShCollapsible.kt` 里的 `ShAccordion`/`ShAccordionItem`、`ShCard.kt` 里的 `shListCard`、`ShTableRow` 等）
> 定义在宿主文件内、并不单独成文件——按 composable 名检索比按文件名更可靠。

**App 专属**（shadcn 无对应、按本项目形态自建）：`ShTopBar` · `ShBottomBar` · `ShActionBar` ·
`ShPullToRefreshBox` · 设置页原语 `ShSettingsPanel` / `ShSettingsSectionTitle` / `ShSettingsRow`。

组件约定：foundation 自绘、语义槽位取色、统一 `@Preview`（LegadoTheme 包裹）、
滚动列表用有界 `LazyColumn`（禁在 `ShSheet`/`ShScrollArea` 里嵌无限高列表）。

**卡片口径**（2026-12-16 更新）：全项目"卡片"统一由 `M3Card`（新 M3 页）/`ShCard`（存量）承载。
主题里的「卡片背景图 / 阴影档位 / 显示边框」三项已整体删除，卡片一律纯表面色 +
固定 1dp `outlineVariant` 描边 + `shapes.medium` 圆角，不再绘制主题背景图或阴影。
仍随主题走的是内边距 `cardPaddingX/Y` 与圆角 `cardRadius`。
设置页那类"分组 + 行 + 分隔线"的容器是 `ShSettingsPanel`/`M3SettingsPanel`（面板，不是卡片），
同样改纯表面色 + 固定描边，且与独立卡的差别仍是不加内边距（让分隔线横贯到卡片边缘）。

## 4. 主题令牌

- **`M3ThemeRoles`**：配色唯一真源，日 / 夜各一份 M3 角色色；`resolveColorScheme()` 以官方
  `lightColorScheme()` / `darkColorScheme()` 为基线，只覆盖显式填写的角色。
- **`MaterialTheme`**：Compose 业务页统一取 `colorScheme` / `typography` / `shapes`；排版经
  `rememberAppTypography()` 注入自定义字体，`AppMotion` / `M3Tokens` 提供动效与形状基准。
- **`AppColorTokens`**：仅作为 View 页兼容槽位，由 `M3ThemeRoles.toAppColorTokens()` 桥接，
  不再是 Compose 取色入口。
- **`AppSpacing`** / **`AppDimens`** / **`AppIcons`**：存量 Sh* 页的间距、尺寸与图标规格；
  **`ReedenTypeScale`** 只服务存量 Sh* 文本，新页面用 `MaterialTheme.typography`。
- **主题往返**：应用主题包只支持原生 zip（`application_theme.json` + 资源）；`.red` 包不再导入导出，
  历史配置在读盘时一次性迁移到 M3 角色色。
- **卡片外观**：背景图/阴影/描边开关已整体删除（2026-12-16），所有卡片统一纯表面色 + 固定描边；
  内边距 `cardPaddingX/Y` 与圆角 `cardRadius` 仍由主题令牌提供。

## 5. 迁移进展与路线

**已完成**

- 主题令牌体系：M3 角色色真源 + 官方色板生成 + View 兼容桥 + 原生 zip 导入导出。
- Sh* 组件层：阅读 App 相关的 shadcn 组件基本齐（约 40 个，命名对齐 shadcn）。`ShSheet.title` 可空、
  `ShButton` 带 `leadingIcon`，便于无标题栏 sheet 与「图标+文字」按钮。
- 页面迁移：上述“去 M3”均为 2026-10 月旧口径；2026-12-15 起主壳底栏、书架与三个主题入口已重新迁至
  `MaterialTheme` / M3 组件，其它存量页状态以 [material3.md](../project-rules/compose/material3.md) 的迁移清单为准。
  原记录 4 处独立 `ModalBottomSheet` 页**全部完成**。
- 新组件落地：`ShEmpty` → 网址记录空态/错误态 + 书架空态；`ShAlertDialog` → 书源回收站 4 个确认；
  `ShToggle` → 书架布局配置单选。
- 列表单选改行尾下拉：新增 `ListChoiceTrailing`（基于 `ShDropdownMenu` + `ShDropdownMenuRadioItem`），
  主题设置（书架图标风格 / 全局圆角）、其它设置（语言 / 剪贴板导入模式 / 更新通道）、封面设置（封面模式）
  由 `AppRadioChoiceDialog` 居中弹窗改为行尾下拉，宿主 Fragment 不再路由弹窗。
- 阅读菜单 FAB 底色：`MenuFab` 非激活态恢复 `tokens.card` 底色 + 描边（`ShIconButton` 的 `Outline` 变体是
  透明底，不能拿它当卡片底色），激活态仍为主色底。
- 卡片统一（§1 口径）起步：把通用满宽卡片（裸容器 / 普通 Material `Card`/`Surface`）迁到 `ShCard`，
  首批 `RegexTestScreen`（6 处）、`ShareNoteTemplateCard`（2 处）已完成并编译通过；定制卡（`GlassCard`）、
  列表行卡、语义色状态卡按规则保留。`GlassCard` 的半透明底 / 无内边距仍是特许差异，但圆角已于
  2026-11-15 改为跟随 `tokens.cardRadius`（不再写死 `16.dp` / `8.dp` / `12.dp`），口径见 `theme-styles.md` §7.12.1。
- 首页切片（2026-10-21）：`ui/main/homepage/` 全目录去 M3，编译通过。含 `modules/*` 6 个叶子模块
  （`MaterialTheme.colorScheme`→语义令牌、M3 `Text`→`BasicText`+`sh*Style()`、material 图标→Lucide+`ShIcon`）、
  `manage/*` 2 页（同模式，另把硬编码「订阅源/书源」收进现有 `rss_source`/`book_source` 字符串）、
  `HomepageScreen` 两处 `PullToRefreshBox`→`ShPullToRefreshBox`（内容滚动容器外包
  `CompositionLocalProvider(LocalOverscrollFactory provides null)`，删 3 个 `ExperimentalMaterial3Api` OptIn）。
  排名数字的 `FontWeight.Black` 按 theme-styles.md §7.4 降为 `Bold`（该档禁用 Black）。

- 朗读面板（2026-10-24）：阅读页「朗读」底部面板整块 Compose 化，`ReadAloudDialog`（367 行）
  - `dialog_read_aloud.xml`（452 行）删除，改为 `ui/book/read/readaloud/` 五文件
    （state / action / controller / route / 定时子弹窗）。`ShDrawer` 新增 `scrimColor`
    （`null` = 露正文但保留点击层），菜单与面板共用新提取的 `ReadMenuTokens.copyForReadMenu`。
    计划与落地差异见 `朗读面板Compose化计划.md` §7，待装机验收。
- 移除内置在线朗读规则（2026-10-24）：应用不再内置百度 / 阿里云 / Next 三条 HTTP TTS 规则，
  引擎设置的「导入默认规则」入口一并删除，老设备启动时自动清理残留（详见 updateLog）。
- 「界面」面板（2026-10-24）：阅读菜单底栏第三项 `ReadStyleDialog` 由 DialogFragment + XML
  （`dialog_read_book_style.xml` 309 行 + `item_read_style.xml` + 两个 Converter 共 800 余行）
  改为 `ReadStylePanel` + `FontWeightSheet` 两个 Compose 文件，六块布局逐值保留；
  `DetailSlider`（`ShSlider` 行级封装）在此落地。计划与落地差异见
  `界面面板Compose化计划.md`，待装机验收。
- 书籍信息页布局重设计（2026-10-24）：按 UI 评审结论放开架构重做，落地「底部常驻操作栏」
  方向——删除大封面 hero（模糊底图 / 黑罩 / 弧形 / 横屏双栏 / 下拉刷新），改为紧凑头部 +
  可收起简介卡 + 3 行信息面板 + 常驻底部操作栏，横竖屏统一。形态对照与装机验收见
  `书籍信息页UI评审与优化方案.md` §7（**当前形态以此为准**）。
- 书籍信息页 3 行信息面板改常驻（2026-12-06）：目录 / 分组·标签 / 来源三行从滚动内容
  （简介之后）移至底部操作栏上方，与「继续阅读」同屏；底栏因此变成「信息面板 + 按钮行」
  两段结构，段间与滚动内容各一条 `ShSeparator`。代价是短屏首屏可见内容减少约 3 行。
- Sh* 容器/控件批量迁 M3（2026-12-16，按「业务直用 M3」方向重做，与上方 2026-10 旧「去 M3」口径相反）：
  9 类业务侧调用全部清零——`ShTabs`→`PrimaryScrollableTabRow` + `Tab`（13 处）、`ShAlertDialog`→M3 `AlertDialog`（25 处）、
  `ShButton`→M3 按钮族 / `M3Button`（62 处）、`ShScrollArea`→`ScrollArea`（31 处）、`ShEmpty`→`M3EmptyState`（59 处）、
  `ShTopBar`→`M3TopBar`（60 处）、`ShDialogActions`→`M3DialogActions`（79 处）、`ShDialog`→`M3Dialog`（96 处）、
  `ShCard`→`M3Card`（71 处）。承载主题能力的容器统一在 `ui/widget/components/M3*.kt` 用 M3 原语重写并去 Sh 命名；
  `ShEmpty.kt` / `ShScrollArea.kt` 删除，`ShButton.kt` / `ShTopBar.kt` / `ShDialog.kt` / `ShCard.kt` 保留供 shadcn 内部与 enum 引用。
  规范与封装清单见 [material3.md](../project-rules/compose/material3.md) §6 / §8。

**剩余与批次顺序（先易后难）**

- 直接 M3 的存量文件：2026-10-25 实测 **4 个**（口径：`app/src/main/java/io/legado/app/ui` 下含
  `import androidx.compose.material3` 的文件，排除 `ui/shadcn` 与 `ui/shwidget` 自身定义），
  且全部是 `ui/theme` 桥接层（`LegadoTheme` / `AppTypography` / `AppColorTokens` /
  `ComposeActivitySupport`）——`MaterialTheme` 在该层是合法豁免，**业务页 M3 导入已清零**。
  已完成批次：
  1. ~~自包含页（`BookBottomSheet` / `HeatmapCalendar`）~~ ✅ 已完成
  2. ~~首页切片：`ui/main/homepage/*`~~ ✅ 已完成（2026-10-21，9 文件）
  3. ~~`ui/widget/components/*`~~ ✅ 已完成（2026-10-21，`AppScaffold` 改自绘 + `MultiSelectDialog` 换 Sh*，全目录清零）
  4. ~~`ui/debuglog/*`~~ ✅ 已完成（2026-10-21，11 文件）
  5. ~~收尾：`ui/debug/*`（6 文件）+ `ui/video` / `ui/upload` / `ui/urlRecord` / `ui/rss/article` / `ui/permission` / `ui/module` 各 1~~ ✅ 已完成（业务页清零，仅剩 theme 豁免层）
- ~~`AppPageTopBar`~~ 已不存在（2026-10-20 原文件重命名为 `ui/shwidget/PageTopBar.kt`，2026-10-21 内部改挂 `ShTopBar` 完成去 M3）；存量页面走 `ui/shwidget/PageTopBar`，新页面一律 `ShTopBar`。~~`AppScaffold`~~ / ~~`ui/widget/components/dialog/*`~~ 也已于 2026-10-21 去 M3（`AppScaffold` 改自绘骨架），`ui/widget/components/` 全目录已清零；剩余外壳见 §8。
- ~~卡片迁移~~ ✅ 已完成（2026-11-15 实测）：业务侧裸 `Card(` / `Surface(` 代码行命中 0 处，通用满宽卡片已全部走 `ShCard` / `ShPanelSurface`；`ExoPlayerManager.kt` 的 `android.view.Surface` 是平台类，另两处「原 M3 Surface → 自绘 Box」是迁移注释，均非 Compose 组件。
- ~~「零 Sh* 调用」的内部子组件~~ ✅ 已逐文件判定（2026-11-15）：36 个文件里 35 个按规范保留（状态值类型 / 平台 View 桥接 / Canvas 自绘 / `GlassCard` 定制卡 / 无等价物的定制交互控件），1 个真违规是 `ShareNoteTemplatePreview` 直用 `GlideImage`，已改走 `AppImage(cacheKey = …)`；同类 `CoverGalleryScreen` 已换、`BookCacheItemCard` 因动态 Drawable 兜底暂留，口径见 `theme-styles.md` §7.3。
- ~~部分组件已实现但**缺落地场景**（如 `ShSlider`/`ShAccordion`）：阅读设置滑杆、书籍简介展开都还在 View/DialogFragment 里，需先 Compose 化对应面板才有调用点。~~
  其中 `DetailSlider`（`ShSlider` 的行级封装，标题 + 加减钮 + 值）✅ 已落地在阅读「界面」面板；
  `ShSlider` 另有两处调用点：朗读面板的定时/语速、字重面板的精细滑条。`ShAccordion` 仍无调用点（书籍简介展开待迁）。
- ⚠️ `HeatmapCalendar` 热力图配色：令牌无 `primaryContainer`/`surfaceVariant` 对应槽，已映射为 `secondary`/`muted`，与旧 M3 配色不同，需实机核对。
- **主界面容器层**（`MainActivity` + 5 个 Fragment 壳）**已全部迁移完成**：阶段 0/1/2 落地并编译通过
  （2026-11-05 `compileAppSandboxDebugKotlin`），阶段 3 删旧收尾（2026-11-06）也已编译通过。
  5 个 Fragment 壳与 `ViewPager + FragmentStatePagerAdapter` 全退场，改为
  `ComposeView + HorizontalPager`，页内状态由宿主持有的 `XxxPageState` 保存；
  底栏材质层也已收进同一棵 composition（2026-11-07）：`ui/main/compose/BottomBarHaze.kt` 用 Haze
  的 `hazeSource` 同时采壁纸与页面内容，`activity_main.xml` 只剩一个 `ComposeView`，
  旧的 `StableLiquidGlassView` 玻璃壳与约 520 行 Drawable 工厂全部删除。
  宿主侧命令式 View 弹窗已于 2026-11-08 清零：隐私政策、本地密码、崩溃日志、WebDAV 恢复
  确认、剪贴板导入确认共 5 处（其中两处带自定义 View），统一由 `MainHost.hostDialog`
  声明式下发、`MainHostDialogs` 渲染；`dialog_clipboard_import.xml` 已删。
  计划与落地记录见 [MainActivity Compose化计划.md](MainActivity%20Compose化计划.md)，待装机验收。
- 分组管理弹窗族（2026-11-08）：书籍分组 / 书源分组 / 替换规则分组 / RSS 源分组四个
  `GroupManageDialog` 由 `BaseDialogFragment(R.layout.dialog_recycler_view)` + RecyclerView +
  `ItemTouchHelper` + `alert { DialogEditTextBinding }` 统一改为
  `BaseComposeDialogFragment` + 新增的 `ui/shwidget/GroupManagePanel`：标题行添加、可拖拽 / 普通
  列表、编辑 / 删除 / 显示开关、内联 `GroupNameEditor` 改名行、底部按 `ShDialogActions` 口径
  的「关闭」。四个弹窗只保留各自的 DAO flow 与 ViewModel 增删改，书籍分组的添加 / 编辑仍打开
  `GroupEditDialog`（含封面等字段，未在本批迁移）。三处旧 `alert` 输入框改成本窗口内联，
  避免 Fragment 弹窗再叠一层 Dialog；空白名统一不提交。
  `item_group_manage.xml` / `item_book_group_manage.xml` / `menu/group_manage.xml` 已删
  （删前反查无消费方），`dialog_recycler_view.xml` 仍有 7 处使用故保留。
- Compose 弹窗基类唯一化（2026-11-08）：删除 `ui/widget/components/dialog/BaseComposeDialogFragment`
  （旧口径 `BaseDialogFragment(0)` + `protected DialogContent()`），14 个子类统一改继承
  `io.legado.app.base.BaseComposeDialogFragment` 并覆写 `ComposeDialogContent()`。全仓 39 个
  Compose 弹窗 Fragment 现在只有一套基类；基类 KDoc 补上「唯一真源、内容层直接画面板、
  不得再套 `ShDialog` / `androidx.compose.ui.window.Dialog` / `LargePanelDialog`」的契约。
  `RestoreFileSelectorDialogFragment` 原覆写 `onFragmentCreated`（新基类为 `final`）改挂
  `onViewCreated` + `super`，参数校验与 `loadFiles` 时机不变。本批是纯签名收口，
  **不改任何弹窗外观与窗口行为**。
  ⚠️ 当时遗留：这 14 个里仍有 11 个在 `ComposeDialogContent()` 的内容链路上再开一层
  Compose 弹层（`Dialog` / `LargePanelDialog` / `ShDialog`（经 `AdaptiveDialog`）/
  `ShSheet` / `MultiSelectDialogContent`），与上述契约冲突；另 1 个只在二级子弹窗用到，
  只有 `ReadStyleDialog`、`ShareNoteTemplateSelectDialog` 是直接在 Fragment 窗口画面板。
  **已于同日下一批全部拆壳，见紧接的下一条。**
- 书籍分组编辑弹窗（2026-11-08）：`GroupEditDialog` 由
  `BaseDialogFragment(dialog_book_group_edit.xml)` + `CoverImageView` + Spinner + 两个 CheckBox
  改为 `BaseComposeDialogFragment` + `ShPanelSurface`。分组名、封面、书籍排序、两个开关、
  删除与新增 / 编辑共用逻辑全部保留；`GroupViewModel` 与 `HandleFileContract` 选图、图片按
  MD5 复制进 `externalFiles/covers` 的一段零改动，三个调用点（分组管理、分组选择、
  `MainActions`）的构造形式不变。
  封面无图改用 `BookCoverPlaceholder` 排版占位、有图走 `AppImage`（加载失败露出占位）；
  「选择图片 / 删除封面」改 `ShDropdownMenu`、删除分组改 `ShAlertDialog`，替代旧版
  `context.selector` / `alert`；空白名改为禁用确认按钮，去掉硬编码中文 toast。
  面板直接在 Fragment 窗口里画，`onStart` 把窗口与根 view 都置透明，圆角外露正文；
  窗口尺寸仍是 `setLayout(0.9f, WRAP_CONTENT)`。`dialog_book_group_edit.xml` 已删
  （删前反查无消费方）。至此「分组管理 → 分组编辑」整条链路均为 Compose。
- Compose 弹窗双层窗口拆壳（2026-11-08）：新增 `ui/shwidget/FragmentDialogSurface.kt`，
  提供 `FragmentDialogSurface`（无窗口面板：透明遮罩 + 点外部关闭 + `ShPanelSurface`，
  支持居中 / 贴底、宽高比例、统一标题行与按钮槽）与
  `DialogFragment.setupFragmentDialogWindow()`（全屏透明窗口、ComposeView 去不透明底色、
  `decorView` 去 padding、`setCanceledOnTouchOutside`）。两者配套，与
  `ReadConfigDialogSurface` + `setupReadConfigWindow` 的既有口径对称。
  11 个弹窗的主外壳全部改为直接画在 Fragment 窗口里：3 个自绘
  `androidx.compose.ui.window.Dialog`（`PaddingConfigDialog` / `ReadAloudConfigDialog` /
  `SpeakEngineDialog`）、2 个 `LargePanelDialog`（`TxtTocRuleDialog` /
  `BottomNavItemsDialog`）、1 个 `ShSheet`（`MoreConfigDialog`）、3 个 `AdaptiveDialog`
  调用点（`AppCacheRangeContent` 服务音频 / 视频缓存范围、`VideoSettingsContent`）、
  `MultiSelectDialogContent`（服务备份选择器 / 恢复文件选择器）以及
  `BackupSelectorLoadingDialog` / `RestoreProgressDialog` 两个状态弹层。
  `TextMenuConfigDialog` 的 `EditMenuTitleDialog` 等二级子弹窗按契约保留 `ShDialog`；
  `LargePanelDialog` / `ShSheet` / `AdaptiveDialog` 在 Compose 页面里的合法调用点不动。
  恢复进行中的「返回键不可关窗」改由 `LaunchedEffect(isRestoring)` 动态
  `dialog?.setCancelable(...)` 兜住，等价于原来内层 Dialog 的 `dismissOnBackPress = false`。
  墨水屏灰阶改由 `BaseDialogFragment` 的窗口层统一挂，内容层不再重复贴
  `eInkGrayscale`；各弹窗原来的宽高比例、`dialog` 槽位底色、圆角、标题与按钮排布保持。
  ⚠️ **待实机验证**：全屏透明窗口下的遮罩范围 / 状态栏区域、贴底面版（原 `ShSheet`）
  失去下拉收起手势、墨水屏边框与灰阶叠加、`AdaptiveDialog` 系弹窗拆壳后的平台默认宽度
  对齐（`widthFraction = 0.9f` + 280~560dp 夹取）。本批只做静态校验，未编译。
- 书籍分组选择弹窗（2026-11-10，继续 compose 第 5 批）：`GroupSelectDialog` 由
  `BaseDialogFragment(dialog_book_group_picker.xml)` + Toolbar + RecyclerView +
  `ItemTouchHelper` + `ThemeCheckBox` 改为 `BaseComposeDialogFragment` +
  `FragmentDialogSurface` / `setupFragmentDialogWindow()`（全屏透明窗口、面板
  `0.9f × 0.9f` + 560dp 上限）。列表用 `sh.calvin.reorderable`，与
  `GroupManagePanel` 同口径：拖拽只改本地副本，松手且顺序变了才整体回写 `order`。
  逻辑层零改动：`bookGroupDao.flowSelect()`、`GroupViewModel.upGroup`、分组位掩码的
  「选中加 / 取消减」、`GroupEditDialog` 新增与编辑入口、`CallBack.upGroup` 回传；
  标题行添加与底部取消/确定分别走 `ShDialogTitle` 的 actions 槽与 `ShDialogActions`。
  行内复选框换 `ShCheckbox`、编辑按钮换 Lucide `Pencil` 图标，点分组名也能取反。
  `dialog_book_group_picker.xml` / `item_group_select.xml` / `menu/book_group_manage.xml`
  已删（删前反查零消费方；`R.id.menu_add` 在其余 10 个菜单里仍有定义）。
  同批收口两处遗留：`AppCacheRangeContent`（音频 / 视频缓存范围共用）与
  `VideoSettingsContent` 的按钮行改为 `ShDialogActions`；前者确认按钮从两个手写 Ghost
  变为 Ghost 取消 + Primary「开始下载」并补上 `AppSpacing.sm` 间距，后者单确认按钮
  走 `dismissText = null` 的口径，外观不变。
  ⚠️ **待实机验证**：多选位掩码在书架批量加组 / 书籍信息页改分组 / 发现页「全部加入书架」
  三处回调是否正确、拖拽排序是否落库、全屏透明窗口遮罩与墨水屏边框、缓存范围弹窗
  确认按钮改为实底后观感。本批只做静态校验，未编译。
- 两个列表弹窗（2026-11-10，继续 compose 第 6 批）：`EffectiveReplacesDialog`（起效的
  替换规则）与 `ReadRecordDialog`（RSS 阅读记录）由
  `BaseDialogFragment(dialog_recycler_view.xml)` + Toolbar + `RecyclerAdapter` 改为
  `BaseComposeDialogFragment` + `FragmentDialogSurface` / `setupFragmentDialogWindow()`
  （面板 `0.9f × 0.8f` + 560dp 上限）。该布局另有三个消费方（`ServersDialog` /
  `CookieViewerDialog` / `KeyboardAssistsConfig`），本批保留。
  逻辑层零改动：`ReadBook.curTextChapter` 的规则快照、`AppConfig.chineseConverterType`
  伪规则、禁用后写回 `replaceRuleDao`、编辑走 `ReplaceEditActivity` 的 ActivityResult、
  关闭时 `replaceRuleChanged()`；阅读记录侧是 `RssSortViewModel` 取数 / 按标题与进度过滤 /
  `ReadRss.readRss` 打开文章 / 清空二次确认。
  UI 按 Compose 原生写法：繁简转换与清空分别走 `ShChoiceDialog` / `ShAlertDialog`，
  `SearchView` 换成标题栏搜索按钮 + `ShInput`，`Spanned` 高亮换成 `highlightQuery` 的
  `AnnotatedString`；记录行改为整行可点（旧版仅标题可点）。伪规则的硬编码「繁简转换」
  改读 `R.string.chinese_converter`；`origin` 改走 arguments，进程重建后仍按源过滤。
  删 `item_1line_text_and_close.xml` / `item_rss_read_record.xml` /
  `menu/rss_read_record.xml`（删前反查零消费方；`R.id.menu_clear` 仍由 `rss_articles.xml`
  等 8 个菜单定义）。`lint-baseline.xml` 里对应的两条 Overdraw 存量条目按
  `build-commands.md`「勿手改」的约定保留，留待下次刷新基线时剔除。
  `ServersDialog` + `ServerConfigDialog` 的远程服务器配置链路仍是 View，列为下一批。
  ⚠️ **待实机验证**：繁简转换三档切换后正文是否重刷、禁用规则是否落库且关闭后生效、
  编辑返回 `RESULT_OK` 时 `replaceRuleChanged()`、搜索高亮与清空确认、`origin` 过滤、
  两个弹窗在全屏透明窗口下的遮罩与墨水屏边框。本批只做静态校验，未编译。
- 远程服务器配置链路（2026-11-10，继续 compose 第 7 批）：`ServersDialog` 与
  `ServerConfigDialog` 由 `BaseDialogFragment` + `dialog_recycler_view.xml` /
  `dialog_webdav_server.xml` + Toolbar + `RecyclerAdapter` / 动态 inflate
  `ItemSourceEditBinding` 改为 `BaseComposeDialogFragment` + `FragmentDialogSurface` /
  `setupFragmentDialogWindow()`（面板 `0.9f × 0.8f` + 560dp 上限）。
  逻辑层零改动：`serverDao.observeAll()` Flow、单选写入 `AppConfig.remoteServerId`、
  左下「默认」写入 `DEFAULT_WEBDAV_ID`、`Callback.onDialogDismiss("serversDialog")`、
  新增 / 编辑 / 删除二次确认、`ServerConfigViewModel.save` 的先删后插，以及 config 仍是
  `url` / `username` / `password` 三键 JSON。
  UI 按 Compose 原生写法收敛：类型 Spinner 只有 WEBDAV 一项，改为固定写
  `Server.TYPE.WEBDAV` 不再渲染下拉；三个字段名 hint 换成 `web_dav_url` /
  `web_dav_account` / `web_dav_pw` 现成文案，密码框走 `ShInput.isPassword`；保存从顶栏
  图标改为 `ShDialogActions` 并补上取消；读配置用 `optString` 容错；表单四字段用
  `rememberSaveable` 跨重建保留。`ServerConfigViewModel.init` 的回调式加载（旋转屏重建
  时 `mServer` 非空即直接 return，界面拿不到回填）由 `produceState` 取代，ViewModel
  现在只保留 `save`。列表行改 `ShRadioGroupItem` 且整行可点选中（旧版仅圆钮可点）。
  footer 仍是「默认 / 取消 / 确定」三动作，故按钮行手写 `Spacer.weight` 把「默认」推到
  左侧，取消与确定仍走 `ShDialogActions`——这是三动作并列的既有例外。
  删 `dialog_webdav_server.xml` / `item_server_select.xml` / `menu/servers.xml` /
  `menu/server_config.xml`（删前反查零消费方；`R.id.menu_add` / `R.id.menu_save`
  仍分别由 9 / 11 个菜单定义）。`dialog_recycler_view.xml` 仍有 `CookieViewerDialog`
  与 `KeyboardAssistsConfig` 两个消费方、`item_source_edit.xml` 仍被两处
  `tools:listitem` 引用，均保留。
  ⚠️ **待实机验证**：新增 / 编辑 / 删除后列表是否随 Flow 刷新、选中或点「默认」后宿主
  是否刷新远程书籍、旧数据缺键时 `optString` 回填与三键 JSON 读写、密码框明暗文、
  旋转屏输入保留、按钮行三动作间距、全屏透明窗口遮罩与墨水屏边框。
  本批只做静态校验，未编译。下一批候选见下。
- Cookie 查看与辅助按键配置（2026-11-10，继续 compose 第 8 批）：`CookieViewerDialog`
  与 `KeyboardAssistsConfig` 是 `dialog_recycler_view.xml` 最后两个消费方，本批一起迁完，
  该布局连同 `item_cookie.xml` / `dialog_multiple_edit_text.xml` /
  `menu/cookie_viewer.xml` / `menu/keyboard_assists_config.xml` 一并删除（删前反查零消费方，
  `R.id.menu_refresh` / `R.id.menu_copy_all` / `R.id.menu_add` 仍由其它菜单定义）。
  Cookie 弹窗：`url` 改走 arguments；两处菜单（刷新 / 复制全部）改成标题栏 `RefreshCw` /
  `Copy` 图标；`ItemCookieBinding` 的 `textIsSelectable` 换成 `SelectionContainer` + 可滚动
  文本列，空行仍作为两层 Cookie 的分隔。项目没引 `runtime-livedata`，LiveData 沿用
  `CrashLogsDialog` 的 `DisposableEffect` + `Observer` 口径，刷新靠递增 `refreshKey` 重新
  触发 `loadCookies`。`CookieViewerViewModel` 去掉无 Cookie 时的硬编码中文占位与未使用的
  `getSubDomain` 空转，空态改由 UI 显示 `empty` 文案（复制全部也不会再带上提示）。
  辅助按键配置：Toolbar 新增菜单改标题栏 `Plus` 图标，点 Toolbar 改行数改成一行
  `ShSettingsRow` + 声明式 `NumberPickerDialog`，副标题同步显示 `showBoardLine`；
  `alert` 双输入框换成 `ShDialog` + 两个 `ShInput` + `ShDialogActions`（空 key 时确认禁用）；
  `ItemTouchHelper` 拖拽换成 `sh.calvin.reorderable` 的 `ReorderableItem` 长按手柄，松手按
  行号重排 `serialNo` 再 `update`。数据层原样保留 `flowAll`、新增取 `maxSerialNo + 1`、
  编辑先删后插、行数写 `PreferKey.showBoardLine` 并回调 `CallBack.requestLayout()`。
  回调对象不能跨进程重建，改声明成可空字段，重建后不回调（与旧版退化成默认空实现等价）。
  ⚠️ **待实机验证**：刷新后列表是否更新、复制全部内容（含分隔空行）、长按选中与滚动是否
  打架、新增 / 编辑 / 删除后 Flow 是否刷新、拖拽松手后行号是否落库并在键盘浮窗生效、
  行数选择与 `requestLayout()`、两个弹窗的全屏透明窗口遮罩与墨水屏边框。
  本批只做静态校验，未编译。

- 编辑器设置链路（2026-11-10，继续 compose 第 9 批）：`ui/code/config/SettingsDialog` 与
  `ChangeThemeDialog` 由 `BaseDialogFragment` + `dialog_edit_settings.xml` /
  `dialog_edit_change_theme.xml`（NestedScrollView + CheckBox / 两个 RadioGroup）改为
  `BaseComposeDialogFragment` + `FragmentDialogSurface`（0.9f 宽 + 560dp 上限、最高 0.85 屏，
  内容自己 `verticalScroll`）。两个布局删除（删前反查零消费方；布局内 `@+id` 均有其它定义、
  无 kt 引用）。
  `SettingsDialog` 构造函数不再持有 `Context` 与 `CallBack`，改 `activity as? CallBack`；
  `CodeEditActivity` 的 `SettingsDialog(this, this)` 改 `SettingsDialog()`。字号从命令式 View 版
  `NumberPickerDialog` 改声明式 shwidget 版，「默认」按钮走 `onReset` 写 16；自动补全与六个
  不可见字符标志统一 `ShSettingsRow` + `ShSwitch` / `ShCheckbox`。六个标志位仍按旧口径在
  `onDismiss` 时按位或汇总、与打开时不同才写 `PreferKey.editNonPrintable` 并回调 `upEdit`；
  旧版横向两行三列改纵向六行避免窄屏挤压。
  `ChangeThemeDialog` 的左列 `i * 2` / 右列 `i * 2 + 1` 索引口径、自动跟随深色时读写
  `editThemeDark`、切换开关重新取主题并回调 `upTheme` 全部保留；两个 RadioGroup 互相
  `clearCheck()` 所需的 `isClick` 递归保护换成单一 `selectedIndex` 状态后删除，回调也从
  `onAttach(context)` 改 `activity as? CallBack`。
  ⚠️ **待实机验证**：字号选择与「默认」是否即时改编辑器字号、自动补全开关与整行点击是否会
  双触发、六个标志位关闭弹窗后才写入是否符合预期、主题左右列选中与深浅色偏好切换、
  跟随系统开关重算主题、两个弹窗在全屏透明窗口下的遮罩与墨水屏边框。
  本批只做静态校验，未编译。

- 外链跳转确认与图片验证码（2026-11-10，继续 compose 第 10 批）：
  `ui/association/OpenUrlConfirmDialog` 与 `VerificationCodeDialog` 由
  `BaseDialogFragment` + `dialog_open_url_confirm.xml` /
  `dialog_verification_code_view.xml` 改为 `BaseComposeDialogFragment` +
  `FragmentDialogSurface`（0.9f 宽、480dp 上限、按内容收缩）。两个布局连同
  `menu/open_url_confirm.xml` / `menu/verification_code.xml` 删除（删前逐个反查
  `@+id` 的其它定义与 kt 引用、两份 Binding 与 `R.menu` 引用，零消费方；
  `menu_disable_source` / `menu_delete_source` / `menu_ok` 仍由其它菜单定义）。
  两个弹窗的 Toolbar 菜单（禁用源 / 删除源）与删除二次确认完全一致，抽成同包
  `SourceManageMenu`：`EllipsisVertical` → `ShDropdownMenu` + `ShDropdownMenuItem`，
  确认框改声明式 `ShAlertDialog`（`draw` / `sure_del` 文案不变、`destructive = true`）。
  `OpenUrlConfirmDialog`：`viewModel.initData` 挪到 `onCreate`（基类 `onFragmentCreated`
  已 final）；「已记住就静默执行」不再画面板，改组合首帧的 `LaunchedEffect`，不会闪一帧；
  两个文字按钮改底部 `ShDialogActions`，CheckBox 改 `ShCheckbox` + 可点整行；标题复用
  `jump_to_another_app`，提示与复选框两处硬编码中文补成 EN / 简中同名资源
  `open_url_confirm_message` / `remember_choice`（只动 `values/` 与 `values-zh/`）。
  `VerificationCodeDialog`：Glide `into(ImageView)` 改 `produceState` +
  `CustomTarget<Bitmap>` + `AppDrawablePainter`，与 `PhotoDialog` 同一口径；
  `sourceOriginOption`、禁用磁盘/内存缓存、`image_loading_error` 占位全部保留，
  加载成功仍 `ImageProvider.put` 一份副本，点图放大时 `PhotoDialog` 优先读内存缓存。
  Toolbar 勾号改底部 `ShDialogActions` + 输入框 `ImeAction.Done`，补上「取消」；
  `onDestroy` 的 `checkResult` 改用 `orEmpty()` 与 `submit()` 同 key，避免旧版
  `sourceOrigin!!` 在异常路径下崩溃、把源验证线程永远挂住。
  ⚠️ **待实机验证**：记忆选择为 allow / deny 时是否静默跳转且不闪面板、记住选择后
  下次是否生效、复选框与整行点击是否双触发、删除源确认与禁用源回调、验证码图按书源
  请求头加载与失败占位、点图放大是否复用内存位图、IME Done 提交后等待线程是否被唤醒、
  两个弹窗在全屏透明窗口下的遮罩与墨水屏边框。
  本批只做静态校验，未编译。

- 片头片尾 / 书签 / 收藏编辑（2026-11-10，继续 compose 第 11 批）：三个最小号的 View
  弹窗一起迁完，删 `dialog_audio_skip_credits.xml` / `dialog_bookmark.xml` /
  `dialog_rss_favorite_config.xml`。删前逐个反查布局内 `@+id` 的其它定义、kt 引用与三份
  Binding，零消费方；`vw_bg` 仍由基类 `BaseDialogFragment` 与另外 6 个布局定义，
  `shape_card_view` 仍有其它布局消费，两者保留。
  `AudioSkipCredits`：旧窗口清了 `FLAG_DIM_BEHIND`，改用
  `setupFragmentDialogWindow(dimBehind = false)` 保持不压暗正文；两个 `DetailSeekBar` 换
  `shwidget.DetailSlider`（0..180 秒，松手或点加减才回调整数，与旧控件回调时机一致）。
  `Book` 仍走伴生对象弱引用——改的是播放页持有的那个实例，关窗 `save()` 直接落库；
  若改成 arguments 传 Parcelable 副本，宿主对象不会更新。进程重建引用丢失时不再抛异常，
  改为直接关面板。两处硬编码中文「片头 / 片尾」补成 EN / 简中同名资源 `credits_open` /
  `credits_close`（只动 `values/` 与 `values-zh/`）。
  `BookmarkDialog` / `RssFavoritesDialog`：旧版共用「整屏 FrameLayout + 居中卡片 +
  Toolbar + 底部 Flexbox 三按钮」，统一收口 `FragmentDialogSurface`（0.9f 宽、560dp 上限、
  最高 0.85 屏，内容 `verticalScroll`），底部 `ShDialogActions`；删除按 `GroupEditDialog`
  口径移到 `titleActions`（Ghost + `destructiveText`），并补 `ShAlertDialog` 二次确认
  （旧版点「删除」直接删）。书签两个长文本换 `ShTextarea`、收藏两个短字段换 `ShInput`；
  书签章节名走副标题，收藏「输入留白保留原值、原值为 null 继续传 null」用 remembers 的
  原值兜底。数据层 `bookmarkDao.insert/delete`（IO 线程）与两个宿主的 `Callback` 不变。
  ⚠️ **待实机验证**：无遮罩面板压在播放页上是否可点外部关闭、滑块松手才落值且加减按钮
  立即生效、关窗 `save()` 是否把秒数写回播放页对象、书签长文本与软键盘同时弹出时的滚动、
  删除二次确认与取消、收藏留白回退原值、三个弹窗在全屏透明窗口下的遮罩与墨水屏边框。
  本批只做静态校验，未编译。

- 书源校验配置与封面规则配置（2026-11-10，继续 compose 第 12 批）：`ui/config/` 下
  `CheckSourceConfig` 与 `CoverRuleConfigDialog` 由 `BaseDialogFragment` +
  `dialog_check_source_config.xml` / `dialog_cover_rule_config.xml` 改为
  `BaseComposeDialogFragment` + `FragmentDialogSurface`（0.9f 宽、560dp 上限、最高 0.85 屏，
  内容 `verticalScroll`）。两个布局连同 `menu/dialog_cover_rule_config.xml` 删除（删前逐个
  反查布局内 `@+id` 的其它定义、kt 引用、两份 Binding 与 `R.menu` 引用，零消费方；
  `menu_fullscreen_edit` 仍由 `content_edit.xml` 等四个菜单定义）。
  `CheckSourceConfig`：七个 CheckBox 换 `ShCheckbox` + `FlowRow` 可点整行，超时输入换
  `ShInput`（`KeyboardType.Number` 且只保留 ASCII 数字），底部按钮走 `ShDialogActions`；
  保存口径不变（秒转毫秒、七个开关一次性 `putConfig()`、`summary` 写 `PreferKey.checkSource`）。
  联动按需求重写而非照抄旧 View：旧版 `disableInfoSection()` 后重新勾搜索/发现时
  `checkInfo.isEnabled` 不会恢复，是命令式 `isEnabled` 的死角；现在启用态由
  `search || discovery` → `info` → `category` 逐层派生，关上级时主动清下级勾选。
  空值与 `<= 0` 的提示文案、以及空值/溢出时的提前返回全部保留。
  `CoverRuleConfigDialog`：Toolbar 全屏编辑菜单换标题栏 `Code` 图标，两个规则字段沿用
  `HttpTtsEditDialog` 口径（`mutableStateMapOf<TextFieldValue>` 持有文本与选区、
  `onFocusChanged` 记焦点、Fragment 成员 `registerForActivityResult` 回传正文与
  `cursorPosition` 后写回）；无焦点时仍默认编辑封面规则字段。规则读取从
  `lifecycleScope + withContext(IO)` 换 `produceState`，`loaded` 保证只回填一次，
  旧版 `Log.e("coverRule", …)` 调试日志未随迁。底部沿用 `NumberPickerDialog` 的
  三动作口径：「默认」Ghost 靠左 + `Spacer(weight)` + `ShDialogActions`；「默认」
  仍直接 `delCoverRule()` 并关窗。旧版硬编码中文校验提示补成 EN / 简中同名资源
  `cover_rule_empty`（只动 `values/` 与 `values-zh/`）。
  ⚠️ **待实机验证**：七个开关联动与禁用态外观、超时手输非法字符与溢出、确认后
  `CheckSource` / 设置页摘要是否即时更新、全屏编辑回传后光标位置、无焦点时默认编辑字段、
  规则加载完成后只回填一次、「默认」删规则、两个弹窗在全屏透明窗口下的遮罩与墨水屏边框。
  本批只做静态校验，未编译。

- 书籍标签选择与换封面（2026-11-10，继续 compose 第 13 批）：`ui/book/info/` 下
  `BookTagSelectDialog` 与 `ui/book/changecover/` 下 `ChangeCoverDialog` 由
  `BaseDialogFragment` + 两个布局改为 `BaseComposeDialogFragment` +
  `FragmentDialogSurface`（前者 0.9f 宽 / 560dp 上限 / 0.7 屏高，后者 0.95f 宽 /
  960dp 上限 / 0.9 屏高）。删 `dialog_book_tag_edit.xml` / `dialog_change_cover.xml` /
  `item_cover.xml` / `menu/change_cover.xml` / `CoverAdapter.kt`；删前逐个反查两份
  Binding、`@+id`、`R.menu` 与适配器引用，零消费方（`R.id.menu_start_stop` 仍由
  `change_source.xml` 定义并被换源两弹窗消费，不动；`refresh_progress_bar` /
  `recycler_view` / `tool_bar` 等重名 id 在其它布局仍有定义）。
  `BookTagSelectDialog`：旧 ViewModel + `execute().onFinally()` 回调换成 `produceState`
  在 IO 线程一次算出「当前标签 + 可复用标签」（保留 `pruneUnknownGroups` 孤儿配置过滤），
  加载完成只回填一次勾选；`filterTags` 的 `View.GONE` 改为 `remember` 派生可见列表，
  隐藏项仍保留勾选；确认时仍按全量列表顺序取勾选项，再 `BookTagHelper.parse` +
  `BookTagManagement.mergeTags` 交给宿主 `Callback.setTags`。两个输入框与复选行走
  `ShInput` / `ShCheckbox`，按钮行 `ShDialogActions`；旧版固定 0.4 屏高的
  `NestedScrollView` 改为面板 0.7 屏高 + 列表 `weight(1f)`，横屏/小屏不再溢出。
  `ChangeCoverDialog`：`viewModel.initData(arguments)` 挪到 `onCreate`（基类
  `onFragmentCreated` 是 final，`dataFlow` 首帧订阅就会按 name/author 查缓存并起搜索）；
  `dataFlow` 仍按 `conflate` + `delay(1000)` 节流收集，`searchStateData` 沿用
  `DisposableEffect + Observer` 观察，三态（搜索中 / 停止 / 可继续）在 `titleActions`
  里切 `Square` / `RefreshCw` / `Play` 图标，搜索中补 `ShSpinner`（shadcn 没有对应
  2dp 扫描条的不确定线性进度组件）。3 列 `RecyclerView` 换 `LazyVerticalGrid` +
  `AppBookCover`，沿用发现页网格的 `galleryIdentity`（`bookUrl|origin|name|author`）、
  `sourceOrigin` 与 `loadOnlyWifi = false`；默认封面项的哨兵 `use_default_cover`
  不当图片 URL 请求，传空路径让占位接管，点击仍原样回传哨兵给宿主。
  `ChangeCoverViewModel` 两处硬编码中文「默认封面 / 封面规则」改用现成的
  `R.string.default_cover` / `R.string.cover_rule`（EN / 简中两套已有，不新增文案）；
  `AppLog` 日志文案与 `coverUrl` 哨兵字面量保持不变。`BookInfoActivity` 类注释与
  回调区注释里「共享弹窗本体不迁移」改写成「三个已 Compose 化、两个仍是 View」，
  宿主 `implements` / `showDialogFragment` / 两个 `Callback` 接口一律不动。
  ⚠️ **待实机验证**：标签异步加载期间转圈与加载完成后只回填一次、过滤时隐藏项勾选仍被
  保存、新标签与已有标签合并顺序、面板 0.7 屏高在横屏下是否够用、换封面网格首次进入
  是否即时出默认封面、搜索中/停止/继续三态图标与 `ShSpinner`、节流 1s 是否漏掉末次
  emit、图集封面与 `sourceOrigin` 请求头、点击默认封面后宿主封面复位、两个弹窗在
  全屏透明窗口下的遮罩与墨水屏边框。
  本批只做静态校验，未编译。

- 搜索范围与书源搜索状态（2026-11-10，继续 compose 第 14 批）：`ui/book/search/` 下
  `SearchScopeDialog` 由 `BaseDialogFragment(dialog_search_scope.xml)` 改为
  `BaseComposeDialogFragment` + `FragmentDialogSurface`（0.9f 宽 / 560dp 上限 / 0.8 屏高）；
  `SearchSourceStatusDialog` 由 `BottomSheetDialogFragment` + 两个布局改为同一基类的
  `bottomAligned = true` 贴底形态（0.6 屏高）。删 `dialog_search_scope.xml` /
  `dialog_search_source_status.xml` / `item_search_source_status.xml` /
  `item_check_box.xml` / `menu/book_search_scope.xml`；删前逐个反查 Binding、`@+id`、
  菜单 id 与适配器引用，零消费方——`item_check_box.xml` 全库只被本弹窗的
  `RecyclerAdapter` 使用（其余 `check_box` 同名 id 来自另两个布局），`R.id.menu_screen`
  仍由 `change_source.xml` 定义并被换源两弹窗消费，故 `R.layout.item_check_box` 可删、
  `menu_screen` 不动。宿主 `SearchActivity` 的 `showDialogFragment<SearchScopeDialog>()`、
  `SearchSourceStatusDialog().show(...)`、`Callback.onSearchScopeOk`、`SearchScope`、
  `SearchViewModel.sourceRecordsLiveData` 一律零改动。
  `SearchScopeDialog`：Toolbar 菜单里的 SearchView + RadioGroup 换成 [ShTabs] 等宽二选一
  与书源模式下常驻的 `ShInput`（placeholder 复用 `screen`）；`RecyclerAdapter` +
  `ItemCheckBoxBinding` 换 `LazyColumn` + `ShCheckbox`，勾选从两个
  `ArrayList.contains()` 改不可变 `Set`（按分组名 / `bookSourceUrl`），每次增删赋新集合；
  底栏「全选 / 取消全选」用 Ghost `ShButton` 靠左 + `Spacer(weight(1f))` +
  `ShDialogActions`，照 `NumberPickerDialog` 三动作口径。数据层按 Compose 原生写法重写：
  分组 `produceState` + IO 读一次 `allGroups()`，书源直接 `flowAll()` /
  `flowSearch(query)` + `collectAsState`（Room 自带表变更重发），不再用
  `flowWithLifecycleAndDatabaseChange` + `notifyDataSetChanged()` + `delay(500)` 节流；
  只在书源模式订阅，分组模式走 `flowOf(emptyList())`。确认时分组仍展开成临时书源
  （`getPartByGroup` 在 IO 线程），空结果回传 `SearchScope("")`。
  `SearchSourceStatusDialog`：旧版自己补的 `EInkRender.applyRootLayer` 与 BottomSheet
  底色 `setBackgroundColor` 全删，灰阶/底色/遮罩由基类与 `FragmentDialogSurface` 接管；
  不再套 `ShSheet`（Fragment 已是弹窗窗口，再开会双遮罩）。代价是失去 BottomSheet
  下拉收起手势与收起动画，关闭走点遮罩 / 返回键；本弹窗没有 Behavior 拖拽参数或
  书源 JS `upConfig` 契约，形态可以收敛。LiveData 沿用 `DisposableEffect + Observer`
  （项目没引 `runtime-livedata`），列表按 `duration` 降序，行内「书源名（可点）+ 状态 +
  耗时」、失败且带 `errorMsg` 时另起一行，点书源名仍先查库再跳 `BookSourceEditActivity`
  且 `sourceUrl` extra 不变。硬编码中文状态文案与 `R.color.md_*` 状态色分别换成两套
  strings 与语义 token：`FAILED → destructiveText`（不是按钮底色 `destructive`）、
  慢速 `RUNNING → warning`、正常 `RUNNING` / `SUCCESS → success`、
  `PENDING` / `EMPTY → mutedForeground`（旧版 PENDING 走绿色是粗糙兜底，已按语义收敛）。
  `values/` 与 `values-zh/` 各补 7 条：`search_source_status_title` /
  `search_status_pending` / `search_status_running_slow` / `search_status_empty` /
  `search_status_failed` / `search_source_deleted` / `search_duration_seconds`；
  「运行中」「成功」复用既有 `module_status_running` / `success`，不新增重复文案。
  ⚠️ **待实机验证**：二选一切换后筛选框显隐与列表数据、书源过滤时表变更是否即时重发、
  未启用书源弱化后仍能勾选、全选/取消全选与两套勾选状态互不串、确认后搜索范围摘要、
  贴底 0.6 屏高在横屏/小屏是否够、超长报错详情换行、状态色在深浅主题与墨水屏下可读、
  点已删除书源的 toast、贴底面板顶部圆角与遮罩、失去下拉手势后关闭是否顺手。
  本批只做静态校验，未编译。

- 书源选择与发现分类查询（2026-11-10，继续 compose 第 15 批）：`ui/book/manage/`
  的 `SourcePickerDialog` 与 `ui/main/explore/` 的 `ExploreKindQueryDialog` 同为
  「Toolbar SearchView + RecyclerView 列表」小弹窗，一并收敛到 [BaseComposeDialogFragment]
  \+ `FragmentDialogSurface`。删 `dialog_source_picker.xml` / `item_1line_text.xml` /
  `dialog_explore_kind_query.xml` / `item_explore_kind.xml` /
  `menu/source_picker.xml`；删前逐个反查 Binding、`@+id`、菜单 id 与适配器引用，零消费方
  ——`item_1line_text.xml` 全库只被本弹窗内部 `RecyclerAdapter` 用，容易混的
  `item_1line_text_and_del.xml` 是不同布局（`AutoCompleteTextView` /
  `CodeViewExtensions` 在用），`view_search.xml` 仍被 10 个其它布局以 `contentLayout`
  引用，两者都保留；`R.id.menu_change_source_delay` 没有任何其它菜单同名定义，删菜单后
  由 `titleActions` 图标按钮接手。按纪律 `app/lint-baseline.xml` 的存量 Overdraw 条目
  不动（前几批删布局也没改基线）。
  `SourcePickerDialog`：旧 `setLayout(1f, MATCH_PARENT)` 近全屏形态改为
  `0.95f` 宽 / `0.9f` 高 / `960.dp` 上限（与第 13 批换封面同档位）；TitleBar 里的
  SearchView 换常驻 `ShInput`，列表换 `LazyColumn` + `ShItem` + `ShSeparator`，
  空态用 `EmptyContent`。数据层改为搜索词作 key 重建 Room Flow（`flowEnabled()` /
  `flowSearchEnabled(key)`）并直接 `collectAsState`，表变更由 Room 自己重发，
  弃用 `lifecycleScope` + `Job.cancel()` + `adapter.setItems()`；失败仍记 `AppLog`
  并 `emit(emptyList())`。点行时 `BookSourcePart.getBookSource()` 是**同步查库**，
  必须 `withContext(IO)` 取到完整 `BookSource` 再回调，并加 `picking` 态挡住重复点击
  （一次点多次触发批量换源）。换源间隔菜单从 View 版
  `ui/widget/number/NumberPickerDialog` 换成 `ui/shwidget/NumberPickerDialog`，
  由 `titleActions` 的 `LucideIcons.Timer` 图标按钮声明式弹出，`0..9999` 与
  `AppConfig.batchChangeSourceDelay` 读写口径不变。
  `ExploreKindQueryDialog`：`arguments` 改在 `onCreate` 读（`onFragmentCreated` 在
  Compose 基类里是 `final`）；`0.9f / 0.8f / 560.dp` 对应旧 `setLayout(0.9f, 0.8f)`。
  `Coroutine.async` + `RotateLoading` + `tv_empty` 三态换成 `produceState` 的
  `null`（未完成 → `ShSpinner`）/ 空列表（`EmptyContent` 接住 `no_explore_kind`）
  / 列表三分支；过滤改为从全量列表派生的纯函数，不再 `adapter.setItems()`。
  `exploreKinds()` 是 suspend 扩展且内部已切 IO，这里仍 `withContext(IO)` 取数，
  并顺手修掉旧版「解析抛异常时加载圈永不消失」的缺陷（异常记 `AppLog` 并降级空列表）。
  列表 key 用 `itemsIndexed` 的下标，避开同名分类造成的重复 key。
  本批**零新增文案**：标题 / 搜索提示 / 换源间隔 / 搜索 / 暂无发现分类全部复用既有
  两套 strings；特别注意 `no_explore_kind` 原本只被待删布局引用，Compose 版必须
  用 `stringResource` 接住，否则会成为无消费方字符串。两个回调接口
  （`Callback.sourceOnClick` / `OnKindSelected.openExplore`）与宿主
  `BookshelfManageActivity` / `MainActivity.openExplore` 一律零改动——两个弹窗都由
  Activity 直接拉起、上级 Fragment 为空，回调按 `parentFragment → activity` 顺序解析，
  `LocalMainHost` 不提供这些能力，不要改用它。
  ⚠️ **待实机验证**：搜索词逐字重建 Flow 是否闪空列表、书源表变更即时重发、
  点击书源后批量换源只触发一次、换源间隔二级数字选择器遮罩与回写、
  0.95/0.9 面板在横屏与墨水屏下的边框、发现分类加载圈与空态切换、
  同名分类与超长分类名、异常降级是否还会卡加载、点无 url 分类不关闭弹窗、
  两个贴面弹窗的遮罩/返回键关闭。
  本批只做静态校验，未编译。

- TXT 目录规则与字典规则编辑（2026-11-10，继续 compose 第 16 批）：`ui/book/toc/rule/`
  的 `TxtTocRuleEditDialog` 与 `ui/dict/rule/` 的 `DictRuleEditDialog` 是管理页里
  仅剩的 View 版弹窗（宿主 `TxtTocRuleActivity` / `DictRuleActivity` / `TxtTocRuleDialog`
  早已 Compose 化）。两者统一到 [BaseComposeDialogFragment] + `FragmentDialogSurface`
  （0.95 宽 / 0.9 高 / 960dp 上限，对应旧 `setLayout(MATCH_PARENT, MATCH_PARENT)`）。
  删 `dialog_toc_regex_edit.xml` / `dialog_dict_rule_edit.xml` /
  `menu/txt_toc_rule_edit.xml` / `menu/dict_rule_edit.xml`；删前逐个反查 Binding、
  菜单 id 与 `@+id`——5 个 `@+id/menu_*` 在 `save.xml` / `replace_edit.xml` /
  `speak_engine_edit.xml` / `content_edit.xml` 等 9 个其它菜单里都有同名定义，
  `R.id` 是全局资源，删两个菜单不影响任何其它弹窗；6 个专属输入框 id 只在这两个
  布局出现，随布局一起消失。`CodeView.kt` / `CodeViewExtensions.kt` 与 `addXxxPattern()`
  **必须保留**：还有 5 个 View 版 kt + 4 个其它 XML 在用，且 Compose 侧高亮正是复用
  同一份 Pattern 常量保证两边结果一致。
  **共享组件两处增量**：`ui/shadcn/ShCodeInput.kt` 新增 [TextFieldValue] 重载与
  `onFocusChanged`，抽私有 `ShCodeInputContent` 让两个重载共用同一套外观与
  `VisualTransformation`，纯文本重载行为完全不变（选区仍固定末尾）；
  `ui/shwidget/CodeInputDialog.kt` 新增 `jsSyntaxPatterns()`（对应旧
  `addJsonPattern() + addJsPattern()`）与 `legadoJsSyntaxPatterns()`
  （再加 `addLegadoPattern()`）两个 public 色板，业务层只调函数、不在 Composable 里
  拼 `appCtx.color(R.color.md_*)`。这样两个规则编辑框**同时保住语法高亮与光标回传**，
  不必像第 12 批 `CoverRuleConfigDialog` 那样为了 `TextFieldValue` 放弃高亮。
  `TxtTocRuleEditDialog`：4 个字段（名称 / 正则 / JS 替换 / 示例）用 Fragment 级
  `mutableStateOf`，前三个短字段走 `ShInput`、替换框走 `ShCodeInput`；菜单
  `Save` 常显 + `Copy Rule` / `Paste Rule` 收进 `EllipsisVertical` 溢出
  （照 `TxtTocRuleDialog` 的 `titleActions` 口径）。去内部 `ViewModel`，规则在
  `LaunchedEffect` + `withContext(IO)` 读取，`loaded` 保证只回填一次；保存仍
  `Pattern.compile(rule, MULTILINE)` 校验并回传 `Callback.saveTxtTocRule`。
  `DictRuleEditDialog`：3 个字段走 `FieldKey` enum + `mutableStateMapOf<FieldKey,
TextFieldValue>`（照 `HttpTtsEditDialog`），普通字段用 `BasicTextField` + mono，
  显示规则用 `ShCodeInput(TextFieldValue)` + `legadoJsSyntaxPatterns()`；
  旧 `focusedEditText: EditText?` + `decorView.findFocus()` 换成 `focusedField` /
  `editingField` 两个字段键，`registerForActivityResult` 仍在 Fragment 构造期注册，
  `CodeEditLauncher` 回传正文与 `cursorPosition` 后写回
  `TextFieldValue(text, TextRange(cursor))`。菜单 3 个常显图标
  （`Bug` / `Code` / `Save`）+ 溢出复制粘贴，`menu_debug` 仍先保存再跳
  `DictRuleDebugActivity`，`save` 仍「删旧 + 插入」且 `sourceUrl` extra 口径不变。
  两者**覆写 `dismiss()` 的未保存确认照 `HttpTtsEditDialog` 保留 View 版 `alert`**：
  `FragmentDialogSurface(onDismiss = { dismiss() })` 必须指向覆写版，返回键 / 点遮罩 /
  X 按钮三条路径才会走确认；保存成功才用 `dismissAllowingStateLoss()` 绕过。
  硬编码中文「名称不能为空 / 剪贴板为空 / 剪贴板没有内容 / 格式不对」全换成既有
  `cannot_empty` / `clipboard_empty` / `wrong_format`，**零新增文案**；
  `AppLog.put` 的正则报错日志文案不显示给用户，按既有口径保留。
  两个无参构造 + `constructor(id: Long?)` / `constructor(name: String)`、
  `Callback.saveTxtTocRule`、`DictRuleActivity` / `TxtTocRuleActivity` 的
  `showDialogFragment` 一律零改动——`DictRuleEditDialog` 的 public `viewModel` /
  `binding` 全库零外部访问，可安全删除。`LocalMainHost` 不提供 `Callback` 能力，
  回调继续在 Fragment 层按 `parentFragment → activity` 解析。
  ⚠️ **形态与状态口径**：字段状态放 Fragment 上（`dismiss()` 要读 `isSame()`），
  与 `CoverRuleConfigDialog` / `HttpTtsEditDialog` 一致，因此**旋转屏时未保存的输入
  会回到已加载规则**，这是这两批已有的口径，尚未统一补 `rememberSaveable`。
  ⚠️ **待实机验证**：语法高亮与光标回传是否互相干扰、全屏编辑后光标位置、
  无焦点时 `please_focus_cursor_on_textbox`、溢出菜单点外部与二级弹层、未保存确认
  在返回键 / 点遮罩 / X 三条路径都触发、保存后不误弹确认、正则非法时日志与不关窗、
  粘贴非法 JSON 的提示、0.95/0.9 面板横屏与墨水屏边框、键盘弹出后滚动区不被压扁。
  本批只做静态校验，未编译。

- 添加到书架与预置规则选择（2026-11-11，继续 compose 第 17 批）：
  `ui/association/` 的 `AddToBookshelfDialog` 与 `ui/book/read/config/highlight/` 的
  `HighlightPresetRuleDialog` 一起收口到 [BaseComposeDialogFragment] +
  `FragmentDialogSurface`。两者形态差异大：前者旧版是 0.9 宽内容高的**纯加载态**
  弹窗（标题 + `RotateLoading` + 取消，另有两个始终 gone/invisible 的按钮），
  后者是 `MATCH_PARENT × 0.85f` + `Gravity.BOTTOM` 的**贴底面板**。

  `AddToBookshelfDialog`：去掉内部 `ViewModel` 与两个 `MutableLiveData`，整条链路
  （校验 url → 已在书架直接跳详情 → 三级书源匹配 → 写 `searchBookDao` → 跳详情）
  收进单个 [LaunchedEffect]，成功与失败都 `dismissAllowingStateLoss()`；
  失败原因用 `toastOnUi` 显示。这样也避开 `Coroutine` 「任务太快完成时回调不执行」
  的既有陷阱。**必须保留 `override fun onDismiss`**：`OnLineImportActivity` 传
  `finishOnDismiss = true`，要在 `super.onDismiss()` 之后才 `activity?.finish()`
  （同 `BaseImportSourceDialog` 口径；不要改成 `onDestroy` 里 finish，条件语义不同）。
  三处硬编码中文「url不能为空 / 书籍地址格式不对 / 未找到匹配书源」分别走
  `debug_url_empty` 与新增的 `book_url_wrong_format` / `no_matching_book_source`；
  「已在书架」复用 `already_in_bookshelf`，`AppLog.put` 的日志与调试分组名按
  第 16 批口径保留中文（不显示给用户）。

  `HighlightPresetRuleDialog`：贴底形态用 `bottomAligned = true` +
  `heightFraction = 0.85f` + `setupFragmentDialogWindow()` 表达。**沿用第 14 批
  `SearchSourceStatusDialog` 口径放弃下拉收起手势**：本项目的 `ShSheet` / `ShDrawer`
  都自建一层 `Dialog` 窗口，与基类「Fragment 本身就是弹窗」冲突，Fragment 外壳
  没有可复用的 Compose 拖拽组件；关闭改走标题栏 X / 点遮罩 / 返回键。旧版手工
  `bottomBackground` + `ColorUtils.blendColors` 算出的 6 个色值，以及为它们服务的
  `observeLiveBus()`（`UP_CONFIG` 的 1 = 背景、2 = 文字样式）全部删除，
  颜色统一走 `LocalAppColorTokens`（卡片 `M3Card`、固定描边、
  预览框 `muted`、加号 `Primary` + `onPrimary`）。
  ⚠️ **预览口径**：本弹窗列表卡片与规则列表卡片共用
  `HighlightRulePreviewBlock`（`maxLines = 3` 末行补省略号、`textSize` 跟
  `ReedenTypeScale.sm`、底色换 `muted`、不画描边），九宫格背景图、SVG/波浪/双下划线、
  命中段逐字留白在列表里直接可见；编辑面板用同一组件的默认参数（15sp、输入框底色 + 描边、
  不限行）。
  ⚠️ **回调契约变更**：旧版把 `onAddRule` 作为构造参数 lambda，Fragment 被系统用
  无参构造重建后 lambda 必然丢失、点加号静默失效。本批改成 `Callback` 接口 +
  `parentFragment → activity` 解析（项目统一口径），`defaultGroup` 一并挪进
  `arguments`；宿主 `HighlightRuleConfigDialog` 因此新增 `implements` 与
  `onAddPresetRule`，这是本批唯一一处宿主改动。

  删 `dialog_add_to_bookshelf.xml` / `dialog_highlight_preset_rule.xml` /
  `item_highlight_preset_add.xml`；删前逐个反查 Binding 与 `@+id`：三个布局零外部
  消费方，但 `attachBottomSheetDismiss`（`HighlightRuleBottomSheet.kt`）、
  `shape_highlight_rule_*`
  以及绝大多数 `@+id` 仍被 `HighlightRuleEditDialog` /
  `HighlightRuleGroupManageDialog` 两个未迁 View 弹窗与 5 个其它布局使用，
  **一律保留**。布局里那条硬编码中文提示改复用 `highlight_rule_preset_hint`。
  ⚠️ **待实机验证**：加载态转圈与失败 toast 的时序、在线导入关窗后 Activity 退出、
  贴底 0.85 屏高在横屏/小屏、失去下拉手势后关闭是否顺手、预览降级后信息量是否够、
  深浅主题与墨水屏下卡片描边/加号对比度、旋转屏后点加号能否正常回传。
  本批只做静态校验，未编译。

- 词典与字体选择（2026-11-11，继续 compose 第 18 批）：
  `ui/dict/` 的 `DictDialog` 与 `ui/font/` 的 `FontSelectDialog` 一起收口到
  [BaseComposeDialogFragment] + `FragmentDialogSurface`。前者旧版是
  `MATCH_PARENT × WRAP_CONTENT` 的多词典 tab 弹窗，后者是 `0.9f × 0.9f` 的
  Toolbar + RecyclerView 弹窗。

  `DictDialog`：**富文本不换成 `shwidget/Markdown`**。HTML 分支要靠
  `GlideImageGetter`、`TextViewTagHandler` 的 `<button>` 以及 `setHtml` 四参重载
  挂的图片长按/点击；`<md>` 分支要靠 Markwon 的 `GlideImagesPlugin` +
  `InnerBrowserLinkResolver` + `setTextClassifier(NO_OP)`，两路长按都要跳
  `PhotoDialog`。`shwidget/Markdown` 只收 markdown 文本、没有图片回调，硬换会丢
  「长按看图」与书源按钮回调。因此沿用 `BookInfoIntroSection` 的既有口径：Compose
  弹窗里用 `AndroidView` 持有 `ScrollTextView`，TextView / Markwon / ImageGetter
  由 `remember` 复用，`GlideImageGetter.start()/stop()/clear()` 交给
  `DisposableEffect` + `LifecycleEventObserver`（对应旧 `onDestroyView().clear()`），
  文本更新交给 `LaunchedEffect`。TabLayout 换 `ShLineTabs(scrollable = true)`：
  词典名数量不定、长短不一，等宽 `ShTabs` 会硬截断，旧版
  `≤4 FIXED / >4 SCROLLABLE` 的分支由 LazyRow 天然取代。保留 `DictViewModel`
  （`dictJob?.cancel()` 切 tab 防串、`onButtonClick` 带状态），两个构造与 Bundle
  键不变；`rules / selectedIndex` 派生查询，重选同一 tab 不重复请求。面板按内容高
  居中 + `maxHeightFraction = 0.85f` 兜住超长正文，正文区用 `ShScrollArea` 滚动。
  **注意**：富文本仍是 View 渲染，颜色走 `tokens.foreground.toArgb()`、字号取
  `ReedenTypeScale.sm`，但字体族无法从 Compose `FontFamily` 反推给 TextView。

  `FontSelectDialog`：菜单从 Toolbar 换 `titleActions` 两枚图标
  （`Type` / `FolderOpen`），「系统字体」用 `ShChoiceDialog` +
  `stringArrayResource(R.array.system_typefaces)`，规则场景仍只清空回调、不改全局
  `AppConfig.systemTypefaces`。`registerForActivityResult(HandleFileContract())`
  与 `PermissionsCompat` 保持 Fragment 字段/方法写法不动（前者必须在字段初始化处
  注册，后者是静态请求），扫描结果改 Compose 状态 `fontFiles / fontsLoaded`，
  `adapter.setItems()` 换成状态赋值。`FontAdapter` + `item_font.xml` 换成
  `LazyColumn` + `items`，每行用 `produceState` 在 IO 里把字体文件解析成 Compose
  `Font(File, FontWeight)` 的 `FontFamily` 做自渲染预览（content scheme 先经
  `RealPathUtil.getPath` 还原，拿不到路径退回界面正文字体，避免坏文件把异常推迟
  到排版阶段）。`CallBack` 接口、`ARG_FOR_RULE`、选中回调主线程触发的时序与两个
  宿主（`ReadStyleDialog` / `HighlightRuleEditDialog`）零改动。失败 toast 的英文
  拼接串换成 `font_load_failed`（EN + 简中各一条）。

  删除：`dialog_dict.xml` / `dialog_font_select.xml` / `item_font.xml` /
  `menu/font_select.xml` / `FontAdapter.kt`（反查零消费方；`@+id/menu_default` /
  `menu_other` 无其它菜单同名定义）。**必须保留** `GlideImageGetter` /
  `TextViewTagHandler` / `setHtml` / `setMarkdown` / Markwon 插件链 /
  `InnerBrowserLinkResolver` / `ScrollTextView` / `RotateLoading` / `PhotoDialog` /
  `DictViewModel`：书籍简介、发现页、`VideoPlayerActivity` 仍是活跃消费方。
  剩余 View 弹窗 12 → 10（其中 3 项基类/宿主），独立弹窗本体 9 → 7。
  **待实机验证**：多词典横滚与指示器、切 tab 后旧请求不回写、`<md>` 与 HTML
  两分支的图片长按/按钮/链接、超长正文滚动与 0.85 屏高、无启用词典时一直转圈
  （与旧版一致）、深浅主题/墨水屏下词典正文对比度、字体预览在 SAF Uri 下的降级、
  系统字体选择弹层的遮罩与回写、目录选择与权限回调后列表刷新、规则字体场景不误改
  全局设置、选中后高亮规则页预览即时刷新。

  本批先做静态校验，用户编译反馈两类问题，修复后复编译通过：一是
  `DictDialog.onButtonClick` 传给 `(String, String) -> Unit` 槽位的 lambda 末尾用了
  `currentRule?.let { ... }`，被推断成返回 `Unit?`，改为显式标注函数类型、lambda 内
  先取局部变量再 `if (rule != null)`；二是 `FontSelectDialog` 漏了
  `import io.legado.app.utils.list`（`FileDoc.list` 扩展），连锁报 Unresolved
  `list` / `it` 与 `Cannot infer type for 'E'`，补 import 即可。前者是 Compose 回调
  lambda 的通用坑，后者说明改写时须按旧实现的 import 表反查「漏」而不只是查「多」。

- 文件选择与高亮分组管理（2026-11-11，继续 compose 第 19 批）：
  `ui/file/FilePickerDialog` 与
  `ui/book/read/config/highlight/HighlightRuleGroupManageDialog` 一起收口到
  [BaseComposeDialogFragment] + `FragmentDialogSurface`。前者旧版是 0.9 × 0.8 的
  Toolbar + 两条 RecyclerView（路径面包屑 / 文件列表）+ 两个 `RecyclerAdapter`，
  后者是贴底 0.85 屏高的分组列表 + 手写 `ViewBindingHolder`。

  `FilePickerDialog`：**数据层零改动**。`FilePickerViewModel` 的 `filesLiveData` /
  `subDocs` / `lastDir` / `allowExtensions` 仍是真源，项目没有 `runtime-livedata`，
  沿用 `SearchSourceStatusDialog` 的 `DisposableEffect + Observer` 订阅；
  observer 里同时清空选中文件（对应旧 `fileAdapter.selectFile = null`）。面包屑用
  `LazyRow`、文件列表用 `LazyColumn`，导航状态在 Compose 侧镜像 `subDocs` 并在每次
  进出目录时同步回 ViewModel，保证 `lastDir` / `createFolder()` 仍指向当前目录。
  旧版 PathAdapter 带一个 root header，`holder.layoutPosition` 天然比真实下标大 1，
  Compose 的 `itemsIndexed` 要写成 `take(index + 1)` 才等价。Toolbar 的「新建文件夹」
  菜单换 `titleActions` 图标 + `TextInputDialog`（空名不关窗），确认按钮走
  `ShDialogActions`；`FilePickerIcon` 生成的三种 drawable 换 Lucide，禁用态文字用
  `mutedForeground`、选中态用 `secondary` 实底，手工 `getPrimaryTextColor` 全删。
  `show()` 重载、`CallBack.onResult(Intent)` 同时回传 parentFragment / Activity、
  `onDismiss { activity?.finish() }` 三条对外契约不动。

  `HighlightRuleGroupManageDialog`：沿用第 17 批 `HighlightPresetRuleDialog` 的贴底
  口径（`bottomAligned = true` + 0.85 屏高，放弃下拉收起手势）。`initTheme()` 算的
  6 个色值与 `observeLiveBus()` 里针对 `UP_CONFIG` 的重算整块删除，颜色走
  `LocalAppColorTokens`、由重组自动接住主题变更；输入弹窗换 `TextInputDialog`
  （重名 / 空名校验失败不关窗）、删除换 `ConfirmDialog`、长按与三点菜单换
  `ShDropdownMenu`（默认分组不渲染删除项，另有 `DEFAULT_GROUP` 兜底）。旧布局里
  硬编码的中文（分组管理 / 查看全部分组 / 暂无分组 / 副标题）补成 EN + 简中各三条
  `highlight_rule_group_*` 资源，其余复用 `group_manage` / `edit` / `export` /
  `delete` / `more`。

  **回调契约变更**：旧版把 `onChanged` / `onSelectGroup` 当构造参数 lambda 传入，
  Fragment 被系统用无参构造重建后必然丢失。本版改 `Callback` 接口（同第 17 批），
  从 parentFragment 链 / Activity 解析；宿主 `HighlightRuleConfigDialog` 补实现
  `onGroupChanged` / `onSelectGroup`，`showGroupManager()` 改无参构造。

  删除：`dialog_file_chooser.xml` / `item_file_picker.xml` / `item_path_picker.xml` /
  `dialog_highlight_rule_group_manage.xml` / `item_highlight_rule_group.xml` /
  `menu/file_chooser.xml` / `menu/highlight_rule_group_item.xml` / `FilePickerIcon.java`
  （反查 Binding 类、`R.layout` / `R.menu` / Java 类消费方均零残留）。**必须保留**
  `attachBottomSheetDismiss`（`HighlightRuleEditDialog` 仍用）、两个 ViewModel、
  `HighlightRuleRepository` / `HighlightRuleGroupStore`、`HandleFileActivity` 的
  `CallBack` 实现与 `FilePickerDialog.show()` 的 6 个调用点。
  剩余 View 弹窗 10 → 8（其中 3 项基类/宿主），独立弹窗本体 7 → 5。
  **待实机验证**：多级目录进出与面包屑回退、root 点击回根目录、`..` 行不误判、
  扩展名过滤与目录模式下文件禁用态、切目录后选中态清空、目录模式确认直接回传
  `lastDir`、新建文件夹刷新、SAF 无权限目录、关闭弹窗后 `HandleFileActivity` 结束；
  分组新增 / 重命名 / 删除后宿主筛选与规则计数同步、导出剪贴板、默认分组锁定、
  贴底面板 0.85 屏高与深浅主题 / 墨水屏对比度、旋转屏重建后 `Callback` 仍生效。
  本批经用户复编译通过，无报错；静态校验覆盖括号净值、完整包路径比对、
  资源消费方零残留、XML 合法性与行尾。

- 两个换源功能（2026-11-11，继续 compose 第 20 批）：
  `ui/book/changesource/ChangeBookSourceDialog` 与
  `ChangeChapterSourceDialog` 一起收口到 [BaseComposeDialogFragment] +
  [FragmentDialogSurface] 的满屏形态（`widthFraction = 1f` / `heightFraction = 1f`，
  `borderWidth = 0` / `contentPadding = 0`，对应旧 `setLayout(1f, MATCH_PARENT)`）。
  两者原本各有一套 `Toolbar + SearchView + checkable 菜单 + PopupMenu +
DiffRecyclerAdapter`，单章版还多一条目录 RecyclerView 与整层 `clToc` 浮层。

  **数据层零改动**：`ChangeBookSourceViewModel` / `ChangeChapterSourceViewModel`
  的 `searchDataFlow`、`searchStateData`、`changeSourceProgress`、`bookMap`、
  `getToc()` / `getContent()` 仍是真源；`CallBack` 接口、`AudioPlayActivity` /
  `BookInfoActivity` / `ReadMangaActivity` / `ReadBookActivity` 的 5 个 `show()`
  调用点、编辑书源的 `StartActivityContract` 回传一条未动。`initData()` 从
  `onFragmentCreated` 提前到 `onStart()`——`searchDataFlow` 一收集就可能自动
  `startSearch()`，组合开始后再初始化会拿不到书名/作者；`searchFinishCallback`
  也挂在 Fragment 侧，只写一个 `mutableStateOf` 让 Compose 弹确认框。

  共用 `ChangeSourceUi.kt`：顶栏（返回 / 标题·副标题 / 搜索输入 / 三点菜单 /
  搜索中进度条）、结果行（源名·作者·最新章·字数·响应时间 / 当前源对勾 /
  点赞点踩 / 长按与三点共用菜单）、底栏（当前源名点击跳回、到顶到底）。
  取色走 `LocalAppColorTokens`（点赞 `destructiveText`、点踩 `info`、未选
  `mutedForeground`、当前源 `success`），字体走 `LocalAppFonts`，图标走 Lucide；
  旧版 `getPrimaryTextColor` / `DrawableCompat.setTint` / 手工 `eInkGrayscale()`
  全删（`ShDropdownMenu` 整体已挂灰阶，勾选仍按原分组名比较）。

  订阅口径：LiveData `searchStateData` 沿用第 19 批的
  `DisposableEffect + Observer`；`searchDataFlow` 用 `produceState` +
  `conflate().collect` 保留旧版 `delay(1000)` 节流；分组用
  `flowEnabledGroups().collectAsState`；`SOURCE_CHANGED` 仍走基类
  `observeLiveBus()`，只 bump 一个版本号并进入 LazyColumn 的 key，逼可见行重读
  当前源与评分。三个 `alert` 确认（书源类型不同 / 删除书源 / 分组空结果）全换
  `ConfirmDialog`，新增 EN + 简中 `switch_to_all_group` 各一条，替掉旧版硬编码
  的中文提示。`WaitDialog` 是只吃 Context 的宿主级等待框，保留「取消即 cancel
  `getToc()` 协程」的能力。

  单章版差异：目录层改成同面板内的声明式浮层 + `BackHandler`（替代
  `onBackPressedDispatcher.addCallback`），章节行卷名用 `secondary` 实底、当前章
  用 `primary` 文字 + `Check` 图标，取正文成功走 `CallBack.replaceContent()`。
  旧版两个弹窗共用 `menu/change_source.xml`，但单章版的 `onMenuItemClick` 没处理
  「刷新列表 / 显示评分」，点了没反应；Compose 版按实际生效项渲染菜单，评分按钮
  照旧版章节 Adapter 口径常驻。

  删除：3 个 `Change*SourceAdapter` / `ChangeChapterTocAdapter`、
  `dialog_book_change_source.xml` / `dialog_chapter_change_source.xml` /
  `item_change_source.xml` / `item_change_chapter_toc.xml`、
  `menu/change_source.xml` / `menu/change_source_item.xml`（删前逐 id 反查，
  排除待删文件后 `R.id.*` 零残留；`menu_close` / `menu_group` 等由其它菜单继续
  提供）。剩余 View 弹窗 8 → 6（其中 3 项基类/宿主），独立弹窗本体 5 → 3。
  **待实机验证**：搜索流与列表排序/置顶/评分即时刷新、筛选输入、切分组重搜、
  分组空结果切全部分组、当前源对勾与底栏跳转、到顶到底、书源类型不同确认、
  删除当前源自动换源、编辑书源回传后重搜、满屏面板深浅主题与墨水屏对比度；
  单章版另看目录浮层打开/返回收起、卷名与当前章高亮、点击章取正文后回传并关窗、
  取目录或正文失败后的提示与浮层关闭。
  本批经用户复编译通过，无报错；静态校验覆盖括号净值、完整包路径比对、
  资源消费方零残留、XML 合法性与行尾。

- 规则搜索（2026-11-11，继续 compose 第 21 批）：
  `ui/code/RuleSearchDialog` 从 `BaseDialogFragment` + Toolbar + `EditText` +
  `RecyclerView`（分组头 / 结果行双类型 `SearchAdapter`）收口到
  [BaseComposeDialogFragment]，版面仍是满宽 × 0.9 屏高
  （对应旧 `setLayout(MATCH_PARENT, 0.9f)`）。

  **检索逻辑逐条保留**：板块表（书源 6 块 / 订阅源 4 块）与字段表原样搬成
  `ruleTabNames()` / `ruleTabFields()`；字段取值规则不变——基本信息挂根对象，
  其余在 `ruleXxx` 子对象，`searchUrl` / `exploreUrl` 是入口字段仍在根对象，
  订阅源全部挂根。顺手把旧版 5 段重复的 `isJsonNull` / `isJsonPrimitive` / `else`
  三分支收成两个私有扩展 `JsonObject.stringValue()` / `ruleContainer()`，
  并删掉永远走不到的 `tabKey == "article"` 分支与只写不读的
  `FieldSearchResult.fullValue`。

  **UI 口径**：顶栏 `ShTopBar`（X 关闭）、`ShInput`（放大镜前缀，有输入才画清除
  按钮，槽位本身常驻避免输入框宽度跳动）、分组头 `ShItem`（`Folder`、命中数、
  旋转 180° 的 `ChevronDown`）、结果行（`Braces` + 字段名 + 等宽高亮片段，最多三行）。
  高亮从 `SpannableString` + `BackgroundColorSpan` 换成 [highlightQuery]；
  初始态 / 空态用 `ShEmpty`，文案复用 `search_empty_title` / `search_empty_desc`、
  计数复用 `search_result_count` / `search_doc_result_count`，新增 EN + 简中
  `rule_search_title` / `_hint` / `_initial_title` / `_initial_desc` 四条替掉旧版
  硬编码中文。
  防抖口径与 `HelpSearchDialog` 一致（`LaunchedEffect(query)` +
  `delay(300)` + `Dispatchers.Default`），不再持可取消 `Job`；另加
  `resultKey` 记录「已出结果的关键词」，避免防抖窗口里刚敲第一个字就闪一下
  「没有匹配」。

  **回调契约变更**：旧版把 `onFieldSelected` 作为构造参数 lambda 传入，
  Fragment 被系统无参重建后 lambda 必然丢失（点结果静默失效）。本版改成
  [RuleSearchDialog.Callback]，由宿主 `CodeEditActivity` 实现并转调
  `switchToField()`；源 JSON 与源类型改走 `arguments`，重建后仍可用。

  **本批不动资源**：`dialog_rule_search.xml` / `item_rule_search_header.xml` /
  `item_rule_search_result.xml` / `menu/dialog_help_search.xml` 仍被
  `ui/source/BaseContentSearchDialog`（1349 行的 View 宿主）消费，等该基类迁移时
  一起删。剩余 View 弹窗仍为 5 个文件（其中 2 个基类），独立弹窗本体 3 → 2，
  只剩 `HighlightRuleEditDialog` 与 `SourceLoginDialog`。
  **待实机验证**：输入防抖与逐字响应、同字段多处命中并列、展开/收起分组、
  点结果跳字段并把光标落到命中处、无匹配与初始态切换、0.9 屏高下键盘弹起后的
  列表可滚动、深浅主题与墨水屏对比度。
  本批经用户复编译通过，无报错；静态校验覆盖括号净值、完整包路径比对、
  EN / 简中键集对齐与行尾。

- 源登录（2026-11-11，继续 compose 第 22 批）：
  `ui/login/SourceLoginDialog` 从 `BaseDialogFragment` + `FlexboxLayout` + 逐行
  inflate 三个 item 布局，收口到 [BaseComposeDialogFragment] 里声明式的
  `FlowRow`。旧版在 `reLoginView(deltaUp = true)` 时靠挪动子 View 做增量补丁
  （`insertIndex` / `getChildAt` / `removeViewAt` 一整套），Compose 版把行定义提成
  状态、重组自己做差分，那套补丁逻辑整块删掉。

  **数据层零改动**：`SourceLoginViewModel` 仍是真源，`SourceLoginJsExtensions`
  的 `upLoginData` / `reLoginView` 仍走 `Callback` 回调，`login()` 的
  `if (typeof login=='function')` 脚本、`putLoginInfo` / `removeLoginInfo`、
  `onDismiss` 里「未确认但改过就回写」以及最后 `activity?.finish()` 全部保留。
  区别只在状态载体：行 / 输入值 / 动态显示名分别用 [RowUi] 列表与两张
  `Map` 状态，JS 从后台线程回调时切回主线程写快照。

  **行语义逐条保留**：`text` / `password` 是输入框（带 `action` 时按 600ms 防抖
  回跑 JS，对齐旧 `TextWatcher` 的 `postDelayed`）、`select` 点开
  [ShChoiceDialog] 单选、`toggle` 点击在 `chars` 里轮转、`button` 点击与长按都跑
  `action` 并把 `isLongClick` 传给 JS；`viewName` 是 `'字面量'` 时直接当显示名，
  否则当 JS 表达式求值，失败沿用旧版的 `null` / `err` 占位；两次点击间隔小于
  200ms 仍直接吞掉。

  **布局映射**：旧 `FlexChildStyle` 的 `layout_wrapBefore` / `layout_flexGrow`
  按整行处理（`fillMaxWidth()`），`layout_flexBasisPercent` 直接换算成宽度占比，
  `layout_justifySelf` 的 `center` / `flex_end` / `right` 映射到文本对齐。顶栏沿用
  `ShTopBar`（关闭 / 确认 / 溢出菜单），溢出菜单换 `ShDropdownMenu`，登录头展示换
  内层 `ShDialog` + 单行等宽文本。顺手删掉旧版硬编码的「登录出错」提示，补
  `login_failed` 一条 EN + 简中文案。

  **本批删资源**：`dialog_login.xml`、`item_selector_single.xml`、
  `menu/source_login.xml` 均已零消费方（逐 id 反查过：只有 `flexbox` 是独占 id
  且无人引用；`menu_ok` 仍由 `web_view.xml` / `source_webview_login.xml` 提供）。
  `item_source_edit.xml` / `item_fillet_text.xml` 仍被书源编辑与搜索历史消费，
  保留不动。剩余 View 弹窗 5 → 4 个文件（其中 2 个基类），独立弹窗本体 2 → 1，
  只剩 `HighlightRuleEditDialog`。
  **待实机验证**：文本行 `action` 防抖、`select` 换候选后 `loginInfo` 与 JS 同步、
  `toggle` 轮转与长按、按钮长按 `isLongClick` 分支、`loginUi` 为 `@js:` / `<js>`
  时的异步求值、加载中 `upLoginData` 重置整表、关窗未确认时回写、以及 0.9 屏高下
  多行表单的滚动与键盘遮挡。
  本批只做静态校验，未编译。

- 高亮规则编辑（2026-11-11，继续 compose 第 23 批）：
  `ui/book/read/config/highlight/HighlightRuleEditDialog` 从 `BaseDialogFragment` +
  1056 行 `dialog_highlight_rule_edit.xml` 收口到 `BaseComposeDialogFragment` +
  `ReadConfigDialogSurface`，内容拆成 `HighlightRuleEditPanel`（五张卡片）与
  `HighlightRuleNineSliceDialog`（九宫格调整）。

  **窗口里那套手动校正整块拆掉**：旧版在 `onStart` 手动
  `setLayout(MATCH_PARENT, 0.85)`，再用 `ViewTreeObserver` 三件套 +
  `applyImeAwareWindowMetrics()` 按可见区重算窗口高度与 y，最后靠
  `requestRectangleOnScreen` 把焦点输入框顶回可视区。本版窗口交给
  `setupReadConfigWindow(heightFraction = 0.85f)`，键盘靠 `SOFT_INPUT_ADJUST_RESIZE`
  让窗口自己收缩，输入框回滚由 Compose 的 bring-into-view 机制负责，
  `appliedWindowOffsetY` / `editorViewportHeight` / `floatingReserveHeight` 三个
  手写量一并删除。

  **状态分两层**：输入框原文放 `RuleFieldTexts`（允许 `0.`、`#F` 这类中间态），
  解析归一化后的值放 `HighlightRule`。每次文本变动先落文本态、再由 `applyTexts()`
  统一解析：数值越界夹回、颜色非法视为「未设置」、背景按「能解析成颜色就是颜色，
  否则当路径」分派。旧版把这套逻辑散在十几个 `doAfterTextChanged` 里，现在只有一处。
  `HighlightRuleEditViewModel` 仍是真源，每次改动都回写它。

  **悬浮预览从几何换算退化成算术**：旧版用 `canScrollVertically` +
  `offsetDescendantRectToMyCoords` + `hasFocus` + `focusedInputOverlapsFloating()`
  四点判断。本版在预览卡上量一次「内容坐标里的底边」
  （`positionInParent().y + height + scrollState.value`，滚动时两者同步变化、和恒定），
  判定退化为「底边 − 已滚 > 视口高」。为此给 `ShScrollArea` 加了 `state` 参数
  （默认仍是内部 `rememberScrollState()`，老调用点零改动）；**没有**在它外面再包一层
  `verticalScroll`，两层滚动会互相抢手势。

  **预览正文改纯 Compose 绘制**（后续一批）：`HighlightRulePreviewBlock` 用
  `BoxWithConstraints` 拿可用宽、`Canvas` 逐行逐段画，排版由
  `HighlightRulePreviewLayout.buildPreviewLayout()` 纯函数算出（命中字距/行距进
  占位宽度、按 `BreakIterator` 断行），不再需要 `onMeasure` 回填，也不再经过
  `Spannable` 与 10 个 `ReplacementSpan`。`HighlightPreviewTextView` /
  `HighlightRulePreview` / 那 10 个 Span 已删除。

  **九宫格弹窗重写**：旧版程序化拼 `LinearLayout` + 自绘 `NineSlicePreviewView` 塞进
  `android.app.AlertDialog`，四条比例滑条靠 `HashMap<String, SeekBar>` 互查上限、
  重置还得用一个 `resetting` 标志跳过「相加不超过 100%」的压回。本版是 `ShDialog` +
  `Canvas` + 受控 `ShSlider`：互斥上限变成 `coerceAtMost(1f - 对侧)`，`resetting`
  整块消失；四边间距一格 0.01em，外扩策略三档用 −/+ 循环。按钮行是三动作并列
  （重置 Ghost 靠左 / 取消 / 确定），属既定例外。

  **回调契约变更**：`onSave` 从构造参数 lambda 改成
  `HighlightRuleEditDialog.Callback`，宿主 `HighlightRuleConfigDialog` 实现
  `onHighlightRuleSaved`——旧版 Fragment 被系统重建后 lambda 丢失、保存静默失效。
  新增/编辑标题改用 `arguments` 里的 `isNewRule` 兜底：重建后构造参数是默认值，
  不落 Bundle 的话标题会从「编辑规则」跳成「添加规则」。

  **硬编码中文收成资源**：旧版约 60 条中文字面量直接写在 Kotlin 里（「关键词」
  「命中字距」「外扩策略」及三档说明等），英文环境下会整片显示中文。本批新增 71 条
  `highlight_rule_` 前缀文案（EN + 简中各一份）；可复用的旧键
  （`highlight_rule_name`、`highlight_rule_scope`、`highlight_rule_theme_scope` 三档、
  `highlight_rule_pattern_required`）直接沿用，没有重复新增。

  **本批删资源**：`dialog_highlight_rule_edit.xml`、`item_text_common.xml`、
  `item_spinner_dropdown.xml`、8 个 `shape_highlight_rule_` 前缀 drawable
  （sheet / handle / icon_button / save / card / input / color_preview / preview）、
  以及 `HighlightRuleBottomSheet.kt`（`attachBottomSheetDismiss` 只剩这一个消费方）。
  逐个反查过零消费：`shape_highlight_rule_preview_soft` 仍被
  `item_highlight_preset_rule.xml` 消费，保留不动。
  至此独立 View 弹窗本体清零，只剩两个特殊形态：`BaseContentSearchDialog`
  （5 个规则页共用的搜索弹窗基类）与 `BottomWebViewDialog`（BottomSheet 窗口承载
  WebView）。

  **待实机验证**：键盘弹出时窗口随收缩、底部输入框不被遮；长表单滚动时悬浮预览的
  出现/收起时机（以及悬浮层压住正在编辑的输入框时让位）；取色器返回后输入框文本回填、
  背景色与背景图互斥；字体选择回填与 `assets://bg` 列表、手机选图；九宫格比例互斥上限、
  重置、确认写回；排版作用范围多选的全选/空选归一；正则开关切换后的错误提示与保存拦截；
  9 种下划线样式与 4 种适配方式的索引映射。
  本批只做静态校验，未编译。

- 内容编辑弹窗族（2026-11-11，继续 compose 第 24 批）：
  `ui/widget/dialog/BaseContentEditDialog`（+ `ContentEditDialog`、`SourceJsonEditDialog`、
  `RssSourceJsonEditDialog`、`CodeDialog` 四个子类）从 `BaseDialogFragment` +
  `dialog_content_edit.xml` + `Toolbar` 菜单 + `CodeView` + `EditTextFastScroller` +
  `RotateLoading` 整族迁到 `BaseComposeDialogFragment` + `ShPanelSurface`。
  顺带订正第 23 批的统计：那一批说「独立 View 弹窗本体清零」漏了本族——
  `BaseContentEditDialog` 把 `BaseDialogFragment(R.layout…)` 折到了类声明的第二行，
  当时的单行 `grep` 没捞到，实际还留这一处（现已迁完）。

  **编辑区不再 `AndroidView` 包 `CodeView`**：改走 `ui/shadcn/ShCodeInput`
  （`BasicTextField` + `VisualTransformation`），高亮规则来自 `CodeViewExtensions` 里
  那批 `Pattern` 常量经 `ui/shwidget/CodeInputDialog` 的 `*SyntaxPatterns()`
  组合出来——旧 View 页与 Compose 页共用同一份正则定义。子类只覆写
  `syntaxPatterns`：书源 JSON 是「阅读规则 + JSON」、订阅源 JSON 只要 JSON、
  `CodeDialog` 是「阅读规则 + JSON + JS」。

  **窗口与控件层整块删**：`setLayout(1f, MATCH_PARENT)` 保留（整屏弹窗），
  但 `RotateLoading` 换 `ShSpinner`、`EditTextFastScroller` 的拖动定位下沉进
  `ShCodeInput`（滑块 4dp、热区 12dp、按比例换算滚动量），`Toolbar` 菜单换成
  `ShTopBar`：搜索/全屏编辑/更多三个图标位 + 保存升为主按钮，重置与拷贝全部进「更多」。

  **搜索换实现**：旧版给 `EditText` 塞 `BackgroundColorSpan` 再 `setText` 回去，
  会触发 `CodeView` 的文本监听把整篇重新高亮、顺带吞掉高亮 span。本版把命中区间
  （`List<IntRange>`）交给 `ShCodeInput` 的背景 span，当前命中另给一档深色；
  定位靠 `TextLayoutResult.getLineForOffset` 算出命中行 y，再滚到视口上三分之一，
  不依赖焦点与 `post{}`。命中计算走 200ms 防抖 + `Dispatchers.Default`。

  **回调与状态改声明式**：文本、加载态、搜索命中、二级弹层全是基类持有的
  `mutableStateOf`，子类只调 `setContentText` / `contentText` / `setLoading` /
  `scrollToOffset` / `setContentTitle` / `showError`，不再摸 `binding.contentView`。
  两个 JSON 弹窗的源文本落 `arguments`（大串经 `IntentData`），保存回传改
  `Callback`（宿主 `BookSourceEditActivity` / `RssSourceEditActivity` 实现）——
  旧版构造参数在 Fragment 重建后直接丢。关窗走 `Dialog.cancel()` 而非 `dismiss()`，
  保住 `ContentEditDialog` 那条「取消即自动存章节正文」的旧语义。
  校验失败提示改 `ShAlertDialog`，不再弹旧 `alert`。

  **本批删资源**：`dialog_content_edit.xml`、`menu/content_edit.xml`、
  `ui/widget/text/EditTextFastScroller.kt` 及其 `declare-styleable`
  （`targetViewId` 全仓仅此一处消费）。逐项反查过零消费。

  **待实机验证**：整章正文（上万字）在 `BasicTextField` 里边打字边高亮是否会卡
  （旧 `CodeView` 有 500ms 防抖，本版没有）；键盘弹起时窗口是否随收缩；
  搜索命中的底色与当前项定位；滚动条拖动与文本点击的边界；全屏编辑返回后的回填与光标。
  本批只做静态校验，未编译。

- 弹窗小件四连（2026-11-11，继续 compose 第 25 批）：
  `WaitDialog`、`UrlOptionDialog`、`PageKeyDialog`、`HighlightRuleItemMenuDialog` 四个小弹窗
  （合计 246 行 Kotlin + 455 行布局）一次收掉。这四类都是 `android.app.Dialog` 子类，调用点全是
  命令式（Activity 字段 / `by lazy` / `remember(context)` 之后 `show()`、异步回调里反复 `setText()`），
  所以**外壳保留 `Dialog`，只把内容层换成 `ComposeView + setContent`**：改成
  `BaseComposeDialogFragment` 要连带重写十几处调用点，收益不抵风险。窗口底色统一置透明，
  圆角与底色由面板自绘，否则圆角外会露出窗口那层方形底。

  **菜单类不再独立成类**：`HighlightRuleItemMenuDialog` 的 96 行包装器删掉，改由
  `HighlightRuleConfigDialog` 的 `pendingDialog` 增加 `ItemMenu(rule)` 形态、用 `ShDialog` 渲染
  （图标 + 文案四行，删除项走 `destructiveText`）。旧版靠调用方记住「宿主销毁时 dismiss 掉这个
  独立窗口」，现在随组合释放，不会再漏一条窗口。

  **按键码拦截下沉到输入框**：`PageKeyDialog` 存的是逗号分隔的 **keyCode**（不是字符），旧版靠
  `Dialog.onKeyDown` 在视图层拦。Compose 化后按键先到焦点节点，`Dialog.onKeyDown` 基本收不到，
  于是改成给两个输入框本体挂 `onPreviewKeyEvent`：`nativeKeyEvent.action == ACTION_DOWN` 判按下，
  `KEYCODE_BACK` / `KEYCODE_DEL` 放行，其余把 keyCode 追加进**当前聚焦的那个**框。为此这里的
  输入框没用 `ShInput`（它不暴露输入框修饰符），而是按 `ShInput` 的视觉口径（40dp、圆角、
  `input` 底色 + `inputBorder` 描边）就地画了一个 `BasicTextField`。「重置 + 确认」两个按钮
  也不套 `ShDialogActions`——重置是辅助动作、不是取消，排版照旧是 Ghost 左 → Primary 右。

  **URL 参数弹窗换整屏面板**：`ShPanelSurface(fillMaxSize, RectangleShape)` + `ShTopBar`
  （左关右确认）+ `ShScrollArea`；`method` / `charset` 用 `ShCombobox` 保留原来
  `AutoCompleteTextView` 的候选（`POST`/`GET`、`AppConst.charsets`），其余十个字段走 `ShInput`。
  表单态收成一个 `UrlOptionForm`，只在取值时转成 `AnalyzeUrl.UrlOption`。

  **顺带修正一处老 bug**：旧版 `getUrlOption()` 把 `bodyJs` 输入框的值喂给了 `setJs(...)`，
  等于 `js` 被 `bodyJs` 覆盖、`bodyJs` 永远为空；本版改回 `setBodyJs(...)`。
  这是本批唯一的行为变化，若上游另有约定需回退。

  **本批删资源**：`dialog_wait.xml`、`dialog_url_option_edit.xml`、`dialog_page_key.xml`、
  `dialog_highlight_rule_item_menu.xml` 与 `shape_highlight_rule_menu` / `_item` / `_button`
  （`_button` 此前已零引用，同族一并清掉）。逐项反查过零消费。

  **待实机验证**：`WaitDialog` 反复 show/dismiss 后 `ComposeView` 是否正常重建（组合策略是
  `DisposeOnDetachedFromWindow`）；翻页键弹窗在实体机上按方向键/音量键能否落进聚焦框
  （模拟器与实体机的按键分发路径不同，这是本批最需要真机确认的一条）；URL 参数弹窗键盘弹起时
  列表是否随收缩；高亮规则「更多」菜单的取色与点外部关闭。本批只做静态校验，未编译。

- 视频面板合并（2026-11-12，继续 compose 第 26 批）：`ChoiceEpisodeDialog` + `ChoiceSpeedDialog`
  （208 行 Kotlin + 3 个布局 70 行）合并成一个泛型 `ui/video/player/VideoPanelDialog`。两者本来就
  只差数据与宽度比例——选集 45%、倍速 30%，其余（透明浮层、46dp 行高、右对齐、主题色标当前项、
  贴右贴顶）完全相同，各维护一份 `Dialog` + `ListView` + `ArrayAdapter` 是纯重复。
  `SwitchVideoAdapter`（65 行）随之下线。

  **不再用 ListView**：`LazyColumn` + `BasicText`。选中项由**下标**判定，旧版按值相等比较——
  倍速面板里当前倍速不在候选表（如 1.8x）时就不标注任何项，本版用 `speeds.indexOf(playSpeed)`
  保持同一观感，语义更直白。行高 46dp、右对齐、15sp 字号、左右 12dp 留白都沿用旧值；未选中项
  仍是「主题色压到 75% 亮度」而不是降 alpha——降 alpha 会让视频从文字里透出来，明亮帧上看不清。

  **窗口参数与关窗时机不变**：`onStart` 里重新下发 `applyVideoPanelWindow`（贴右贴顶 +
  `FLAG_LAYOUT_NO_LIMITS`，`Dialog.show()` 会覆盖构造时设的 LayoutParams）；`onStop` 里回调
  `onDismissed` 复位调用方的 `isChanging`；点选后仍是「先 dismiss 再回调」，与旧实现顺序一致。

  **本批删资源**：`switch_episode_video_dialog.xml`、`switch_speed_video_dialog.xml`、
  `switch_video_dialog_item.xml`、`bg_video_panel_item.xml`（只被注释提到，零消费），并清掉
  `app/lint-baseline.xml` 里两条指向已删文件的 `InflateParams` 记录。

  **待实机验证**：选集打开时当前集是否顶到第一行（`initialFirstVisibleItemIndex`）；长标题的
  省略号与右对齐；面板在明亮画面上文字是否仍可读；反复开关后 `ComposeView` 是否正常重建。
  本批只做静态校验，未编译。

- 跨源字段查询基类（2026-11-12，继续 compose 第 27 批）：`ui/source/BaseContentSearchDialog`
  从 `BaseDialogFragment(R.layout.dialog_rule_search)` + `RecyclerView` 双类型 Adapter 换成
  [BaseComposeDialogFragment]，**六个薄壳子类一行未改**——它们只实现
  `getDialogTitle` / `getSearchHint` / `loadSourceItems` / `performSearch` /
  `navigateToEdit` / `getTabNames` / `exportSources`，从不碰 UI，所以抽象签名全部保留。

  **三行筛选是重点改造**：旧版「模式 / 范围 / 分类」三行是代码 `new` 出来的
  `LinearLayout` + `TextView`，再用 `ConstraintLayout.LayoutParams` 插进 XML 已排好的位置
  （`topToBottom` 一环扣一环地手动改链）。现在就是三个 [ShChip] 行，横向可滚，
  标签 + `Arrangement.spacedBy` 对齐，不再有「插入顺序错了整条链就断」的问题。

  **搜索历史回归列表内**：旧版是往根布局 `addView` 一块自绘面板，选中态靠
  `notifyDataSetChanged` 全量刷。现在输入为空且有历史时，历史卡片与初始态同列出现，
  删除/清空直接改写 `mutableStateOf` 列表并落偏好。

  **检索状态机搬进组合**：`LaunchedEffect(query, searchByRuleField, 范围, 分类, sourcesLoaded)`
  - `delay(300)` 做防抖，`performSearch` 跑在 `Dispatchers.Default`，旧组合随 key 变化作废——
    不再持有可取消的 `Job`，也没有 `notifyDataSetChanged` 的整体重建。
    `searchByRuleField` 仍是类上的 `mutableStateOf`：子类在 `performSearch` 里读它，
    名字与类型不能改。

  **命中高亮**：`SpannableString` + `BackgroundColorSpan` 换成 [highlightQuery]；
  预览弹窗里的规则语法（`@css:` / `@get:` / `{{ }}` 等）也合成同一个 `AnnotatedString`，
  并按首个命中的行偏移滚到位（旧版靠 `TextView.post + layout.getLineForOffset`）。

  **三处 AlertDialog 收口**：选源 / 选分组 → [ShDialog] + `ShInput` 过滤 + 列表；
  切换查询类型 → [ShChoiceDialog]；字段预览 → [ShDialog]（关闭 / 复制 / 跳转三动作并列，
  不走两按钮口径的 `ShDialogActions`）。

  **文案改走资源**：旧版整块 UI 是硬编码中文，本批新增 22 条 `content_search_*`
  文案，EN 与简中各一份。

  **本批删资源**：`dialog_rule_search.xml`、`item_rule_search_header.xml`、
  `item_rule_search_result.xml` 与 `menu/dialog_help_search.xml`（五个菜单项全部改成
  `ShDropdownMenuItem`，菜单 XML 零消费）。逐个反查过零消费。

  **待实机验证**：键盘弹起时 0.9 屏高的面板是否随收缩；输入防抖与逐字响应；
  「范围」切到某个单源/分组后结果是否只剩该源；分类 chip 与状态行叠加过滤；
  历史卡片的出现时机（输入为空时）与删除/清空后是否即时消失；预览弹窗滚到首个命中、
  长文本在 `heightIn(max = 420.dp)` 内可滚；深色与墨水屏下 chip 选中态对比度。
  本批只做静态校验，未编译。

- 最后两个自绘浮层（2026-11-12，继续 compose 第 28 批）：`ReadWebSearchPanel` 与
  `KeyboardToolPop` 收尾，两者都**不是** `Dialog` 也不是 Fragment，宿主没有换。

  **`KeyboardToolPop`（`PopupWindow`）**：外壳必须留着——它靠 `INPUT_METHOD_NEEDED` 与输入法
  同层，换成 Dialog / Fragment 会盖在键盘下面。内容层从 `RecyclerView` + `RecyclerAdapter`
  换成 Compose，列数（`AppConfig.showBoardLine`）与按键列表都是组合状态，改配置后直接重组，
  不再需要 `spanCount` + `notifyDataSetChanged` 手工同步。
  刻意**不用 `LazyVerticalGrid`**：浮窗是 `WRAP_CONTENT` 高度，懒布局在无界高度下量不准；
  按键只有个位数，普通 `Column` + `chunked(span)` 的 `Row` 分块就够，高度天然等于内容高度。
  顺带去掉了 `SDK_INT >= M` 的撤销/重做判断（minSdk 29 已覆盖）。
  高度不能再照旧版在 `attachToWindow` 里 `measure` 预算——`ComposeView` 在挂窗口前组合尚未
  建立，量到恒为 0；改成内容 `Modifier.onSizeChanged` 回填像素高度，回调里
  `rootView.post { applyRootPadding() }` 挪到下一帧，并用「上次设过的内边距」比对避免布局回环。

  **`ReadWebSearchPanel`（`FrameLayout` + 手搓 `BottomSheetDialog`）**：宿主仍是 `FrameLayout`
  ——`activity_book_read.xml` 挂它，阅读页调 `open` / `close` / `canGoBack` / `goBack` /
  `onDestroy`，换宿主要改掉整套调用方式。内容层整块换 Compose：
  面板高度是 `mutableIntStateOf` 的像素值（拖动把手改它、松手按比例吸附，低于 35% 直接关），
  引擎列表与选中项、加载进度都是组合状态，旧版 `refreshEngineButtons()`「逐个 child 改文字色
  与底色」的那套没了。
  **WebView 仍是 View**：池里的实例挂进一个稳定的 `FrameLayout`，再把它交给 `AndroidView` ——
  面板只是 `GONE` 时组合不重建，搜索页与历史都还在。
  命名上有一处绊子：进度状态**不能**叫 `progress`——`webView.apply { ... }` 的 receiver 上有
  `getProgress()`，`progress = newProgress` 会解析成给只读属性赋值而编译失败；本批改成
  `pageProgress`，`ShProgress(progress = ...)` 的形参名不受影响。

  **三处系统 `AlertDialog` 与手搓 `BottomSheetDialog` 一并收口**：引擎管理面板 → [ShSheet] +
  带长按拖拽的 `LazyColumn`（复用仓库里已有的 `sh.calvin.reorderable`），编辑 → [ShDialog]
  （两条 [ShInput] + 必应/百度模板按钮），删除确认 → [ShDialog] + `destructive` 按钮。
  拖拽仍是「松手才落盘」，与旧版 `ItemTouchHelper.clearView` 里 save 的时机一致。
  `EngineManageAdapter`（230 行）随之整体删除。

  **文案改走资源**：旧版整块 UI 是硬编码中文（含 `SetTextI18n` 告警），本批新增 13 条
  `web_search_engine*` 文案，EN 与简中各一份；`lint-baseline.xml` 里 5 条指向已删文件
  或已消失告警的条目一并清掉。

  **本批删资源**：`popup_keyboard_tool.xml`、`EngineManageAdapter.kt`。`item_fillet_text.xml`
  **保留**——`BookAdapter` / `HistoryKeyAdapter` 还在用。

  **待实机验证**：键盘弹出/收起时浮窗高度（依赖 `onGlobalLayout` 与内容 `onSizeChanged`
  回填的高度，首次显示可能有一帧差）；
  改「行数」后浮窗是否即时重排；网页搜索面板拖动把手的跟手程度与吸附档位；键盘弹起时面板是否
  随窗口收缩；引擎列表长按拖拽与抽屉自身的下拉关闭是否打架；`WebView` 反复关闭/重开后
  池回收是否正常。本批只做静态校验，未编译。

- 收口已 Compose 的弹窗（2026-11-12，compose 第 29 批）：这一批不是重写，是把内容层已经是
  Compose、却自己 `new ComposeView` 的弹窗收到 [BaseComposeDialogFragment] 上，顺带清死代码。
  两份「宿主 + ComposeView + setContent」的样板代码（各带一份 `LegadoTheme` 包裹）就此消失。

  **`SourceInfoDialog`（228 行）**：改为继承基类，只留 `ComposeDialogContent()`。窗口走
  `DialogExtensions.setLayout(0.9f, WRAP_CONTENT)`，底色仍要自己在 `onStart` 里置
  `transparent`——基类的 `onViewCreated` 会给根视图刷一层主题底色，不覆盖就是圆角外一圈方底
  （与 `GroupEditDialog` 同一处处理）。手写的 `ColorDrawable(Color.TRANSPARENT)` 换成了
  `setBackgroundDrawableResource(R.color.transparent)`，`lint-baseline` 里那条 `UseKtx` 随之失效并清掉。
  面板由 `ShCard` 换 [ShPanelSurface]（`dialog` 底 + `dialogBlur`），标题与按钮行改
  [ShDialogTitle] / [ShDialogActions]（纯信息展示，只有关闭动作，`dismissText = null` 去掉取消位）。
  两处顺手修正：面板限宽必须是 `widthIn(max).fillMaxWidth()` 的顺序，反着写会被窗口的 90% 宽
  撑满、400dp 上限失效；信息行由「左标签 + 右值」改成上下两行，窄面板下长源名不再把标签挤没。

  **`CustomHelpDocManageDialog`（515 行）**：原先在 `ComposeView` 里又套了一层
  `androidx.compose.ui.window.Dialog`，等于两个窗口叠着（双遮罩），这次一并拆掉——面板直接当
  [ComposeDialogContent]，手搓的 `clip` + `background` + `border` 交给 [ShPanelSurface]。
  `ShTopBar` 自带分割线（`showDivider` 默认 true），后面那条重复的 [ShSeparator] 删掉。
  整块 UI 原本是硬编码中文，本批补 18 条 `custom_help_*` 文案（EN 与简中各一份），
  命名输入弹窗的按钮行改 [ShDialogActions]，删除确认仍走 `ConfirmDialog`。

  **死代码**：删除 `base/BasePrefDialogFragment`（47 行，零子类零引用），它做的事是
  `BaseDialogFragment.onStart` 的子集；`docs/project-rules/compose/theme-styles.md` 与
  `Structure/学习笔记/Dialog基础架构分类.md` 里的引用同步改掉。

  **待实机验证**：两个弹窗的窗口宽度与圆角（透明窗口 + 面板自绘，方底是否漏出）；墨水屏下
  灰阶层是否仍整块生效；自定义管理面板 620dp 上限与小屏下的滚动；文件/文件夹导入的
  Activity Result 回调是否仍能刷新列表。本批只做静态校验，未编译。

- 屏蔽规则配置弹窗收口（2026-11-12，compose 第 30 批）：`BlockRuleConfigDialog` 换
  `BaseComposeDialogFragment`，并**去掉内层 `Dialog` 双窗口**。旧结构是「`DialogFragment` 开一层窗口
  → 内容里 `ShSheet` 再开一个 compose `Dialog`」，遮罩画两遍、窗口叠两层，外壳那一层还是平台默认
  尺寸（内容全在里层，外壳量出来是 0，所以一直没被看见）。

  做法给 `ShDrawer` / `ShSheet` 加 `inWindow: Boolean = false`：为 `true` 时不再包 compose `Dialog`，
  遮罩与面板直接画在当前组合所在的窗口里。默认 `false` 的既有 12 处调用零改动。宿主侧在 `onStart`
  把窗口设成满屏透明（`setBackgroundDrawableResource(R.color.transparent)` + `setDimAmount(0f)` +
  `WindowCompat.setDecorFitsSystemWindows(window, false)`），根视图也置透明——基类 `onViewCreated`
  会刷一层主题底色，不覆盖的话遮罩下面垫着的就是这层色。

  顺带把整文件 40 处硬编码中文搬进资源（25 条 `explore_block_rule_*`，EN/简中各一份），并修掉两处
  靠 `stringResource(...).replace("成功", "")` 拼按钮文案的写法——英文环境下这两处会露出整句
  toast 文本（`replace` 的目标是中文子串）。`BlockRule.modeLabel()` / `scopeSummary()` 也因此下线：
  它们返回的是硬编码中文，且只被本文件使用，改为 UI 层的 `ruleSummary()` / `ruleScopeSummary()`
  两个 `@Composable` 私有函数，文案走 `stringResource`。

  **待实机验证**：面板底部对齐与拖拽收起（窗口满屏 + `inWindow`，遮罩点击与下拉都要能收起）；
  状态栏/导航栏避让是否与旧版一致（`decorFitsSystemWindows=false` 后由 `WindowInsets` 自己算）；
  墨水屏模式下从后台返回时基类会给根视图挂 2dp 边框（`BaseDialogFragment` 的 eInk 分支按 gravity
  判断，全屏窗口落到 `else`），需确认是否影响观感。本批只做静态校验，未编译。

- 剩余 View 弹窗盘点（2026-11-11 实测，**推翻此前各批尾部「剩余 N 个」的计数**）：

  **口径修正**：旧统计只 grep `BaseDialogFragment(R.layout`，覆盖的是「基类 + 构造函数传布局」
  这一路，会整族漏掉 `android.app.Dialog` 子类、`ComposeView` 内嵌与 `Dialog(...)` 包装器。
  可靠判据是三重特征取并集：`setContentView(`、`inflate(R.layout.`、`: Dialog(`，再加
  `BaseDialogFragment(R.layout`、`BottomSheetDialogFragment`、手搓 `BottomSheetDialog(`、
  `PopupWindow(`。按此重扫，第 23 批「独立 View 弹窗本体清零」的结论不成立——`BaseContentEditDialog`
  那族是这次捞回来的，另有一批小弹窗此前从未进过任何一张表。

  **仍需 Compose（View 实现）：0 个类**。第 28 批收尾了最后两个自绘浮层
  （`ReadWebSearchPanel` 675 行、`KeyboardToolPop` 47 行），连同它们手搓的
  `BottomSheetDialog` 与 `EngineManageAdapter`（230 行）。此前按三重判据扫出来的 10 个类
  至此全部迁完，`setContentView(` / `inflate(R.layout.` / `: Dialog(` / 手搓 `BottomSheetDialog(`
  / `PopupWindow(` 在本仓业务层已无命中。

  **死代码**：`base/BasePrefDialogFragment`（47 行，`DialogFragment` 子类）全仓零子类零引用，
  已于第 29 批删除，不必列入迁移。

  **已 Compose、只差收到 `BaseComposeDialogFragment`**（`DialogFragment` + `ComposeView + setContent`，
  属收口不属重写）：`BottomWebViewDialog` 1000 一项。第 29 批收掉了 `CustomHelpDocManageDialog` 与
  `SourceInfoDialog`，第 30 批收掉了 `BlockRuleConfigDialog`。

  **`BottomWebViewDialog` 明确不收口**：它继承 `BottomSheetDialogFragment` 不是历史遗留，而是对外
  契约——书源 JS 通过 `upConfig` 直接调 `BottomSheetBehavior` 的展开态/`peekHeight`/可隐藏性，换成
  `BaseComposeDialogFragment` 就得自己重做一整套拖拽窗口行为，还得让那批 JS 参数重新落地。
  与 `InputNumberDialog` 同属「宿主不同、不列入收口」的一类。

  **勘误**：`InputNumberDialog`（213）此前被列进上面这条，但它不是 `DialogFragment`——外壳是
  命令式的 `ComponentDialog` + 链式 API（`.setTitle().setValue().show {}`），没有 Fragment 宿主可换。
  它与 `NumberPickerDialog` 同属「保留 `Dialog` 壳、内容层 Compose」的一类，**不列入收口**：真要改
  就得连调用点的返回值回调一起重写，收益与风险不成比例。

  **系统 `AlertDialog` 调用点** 15 处（阅读页 5 处为主，另有 `WebViewActivity`、`UpdateDialog`、
  权限页、`lib/dialogs/AndroidAlertBuilder` 等），是调用点而非弹窗类。

  **建议批次顺序（① 第 25 批 … ⑥ 第 30 批，全部完成）**：
  ① ~~`WaitDialog` / `UrlOptionDialog` / `PageKeyDialog` / `HighlightRuleItemMenuDialog`~~ ✅ →
  ② ~~`ChoiceEpisodeDialog` + `ChoiceSpeedDialog`~~（合并为 `VideoPanelDialog`，
  `SwitchVideoAdapter` 已下线）✅ → ③ ~~`BaseContentSearchDialog` 族~~（基类换
  `BaseComposeDialogFragment`，6 个子类未动，3 个布局 + 1 个菜单已删）✅ →
  ④ ~~`ReadWebSearchPanel` / `KeyboardToolPop`~~（保留各自宿主：`FrameLayout` / `PopupWindow`，
  内容层换 Compose；引擎管理面板改 [ShSheet]，`EngineManageAdapter` 下线）✅ →
  ⑤ ~~`CustomHelpDocManageDialog` / `SourceInfoDialog` + 死代码 `BasePrefDialogFragment`~~
  （收口到基类，去掉内层 `Dialog` 双窗口，文案入资源）✅ →
  ⑥ ~~`BlockRuleConfigDialog`~~（收口 + `ShSheet` 走 `inWindow` 去双窗口，40 处硬编码文案入资源）✅

  弹窗层收口到此为止：剩下的只有 15 处系统 `AlertDialog` 调用点（阅读页 5 处为主），那是「在 View 页面里
  挂 Compose 宿主」的问题，不是弹窗类迁移。**弹窗层本身已 100% 迁完**——全仓 73 个弹窗类都是
  `BaseComposeDialogFragment`，唯一还 `: BaseDialogFragment` 的就是该基类自己。

- Activity / Fragment 层剩余盘点（2026-11-12 第 35 批重测，**再次推翻前面各批的剩余量**）：

  **旧口径为什么会错**（第 35 批实测踩到）：此前几轮都用
  `grep -rl ': BaseActivity\|: VMBaseActivity\|: AppCompatActivity'` 枚举待迁页，而这个模式要求
  冒号与基类**同行**。本仓大量 Activity 是换行声明：

  ```kotlin
  class SearchActivity :
      VMBaseActivity<ActivityBookSearchBinding, SearchViewModel>(),
  ```

  这一整族（`SearchActivity` 880、`ReadRssActivity` 1135、`MainActivity` 1092、
  `BookSourceEditActivity` 1250、`CodeEditActivity` 970……）**全部漏掉**，于是「15 个 / 5004 行」
  一路降到「12 个 / 4354 行」都是低估。正确做法是**反向枚举 View 证据**，而不是按基类枚举：
  `grep -rlE 'Binding::inflate|setContentView\('`，再逐个人工剔除**基类**（`BaseActivity` /
  `BaseComposeActivity` / `VMBaseActivity`）、**命令式 `Dialog` 壳**（`WaitDialog`(97)、
  `InputNumberDialog`(213)、`UrlOptionDialog`(277)、`PageKeyDialog`(234)、`VideoPanelDialog`(166)
  ——它们的 `setContentView(ComposeView…)` 是「不换宿主、只换内容层」的既定口径，不是待迁页）、
  以及**容器/无 UI 壳**。

  **结果（2026-11-12，第 35 批后）**：真·View 页共 29 个，其中 7 个不迁（见下），
  **22 个独立页 + 3 个「挂在 View 基类下的子类页」= 25 个，17564 行**：
  `ReadBookActivity` 2868、`BookSourceEditActivity` 1250、`ReadRssActivity` 1135、`MainActivity` 1092、
  `VideoPlayerActivity` 1068、`ReadMangaActivity` 1012、`CodeEditActivity` 970、`RssSourceEditActivity` 913、
  `SearchActivity` 880、`CacheActivity` 717、`WebViewActivity` 660、`RssSortActivity` 611、
  `ReadAloudActivity` 611、`AudioPlayActivity` 457、`BaseReadBookActivity` 430（基类）、
  `BookshelfManageActivity` 426、`BookSourceDebugActivity` 390、`RssSourceDebugActivity` 372、
  `ImportBookActivity` 330、`ImageCropActivity` 288、`SearchContentActivity` 262、`RemoteBookActivity` 259、
  `ReplaceEditActivity` 222、`BookInfoEditActivity` 181、`BaseImportBookActivity` 160（基类）。

  **上面那三个「子类页」是第二轮踩到的坑**：`ReadBookActivity`(2868) 继承 `BaseReadBookActivity`、
  `ImportBookActivity`(330) 与 `RemoteBookActivity`(259) 继承 `BaseImportBookActivity`，布局由**基类**
  inflate，子类自己既没有 `Binding::inflate` 也没有 `setContentView(`，所以只按 View 证据枚举会整族漏掉
  （`ReadBookActivity` 就是全仓最大的一页，前一版「22 个 / 14107 行」漏了它）。补充判据：对「有
  `class XxxActivity` 但既无 Compose 标记也无 inflate 证据」的文件，要看它的上一级类是不是 View 基类。

  第 35 批前是 23 个 / 14371 行，迁掉 `FileAssociationActivity`(264) 后独立页为 22 个 / 14107 行；
  补上上面三个子类页才是全量真值 25 个 / 17564 行。第 36 批再迁掉两个源调试页
  `BookSourceDebugActivity`(390) 与 `RssSourceDebugActivity`(372)，剩 23 个 / 16802 行；
  第 37 批迁掉 `BookInfoEditActivity`(181)，剩 22 个 / 16621 行；
  第 38 批迁掉 `BookshelfManageActivity`(426)，剩 21 个 / 16195 行；
  第 39 批迁掉 `SearchContentActivity`(262)，剩 20 个 / 15933 行；
  第 40 批迁掉 `ReplaceEditActivity`(222)，剩 19 个 / 15711 行；
  第 41 批迁掉 `RssSourceEditActivity`(913)，剩 18 个 / 14798 行；
  第 42 批迁掉 `BookSourceEditActivity`(1250)，剩 17 个 / 13548 行；
  第 43 批迁掉 `CodeEditActivity`(970)，剩 **16 个 / 12578 行**；
  第 44 批迁掉 `BaseImportBookActivity`(160) + `ImportBookActivity`(330) +
  `RemoteBookActivity`(259)，剩 **13 个 / 11829 行**；
  第 45 批迁掉 `CacheActivity`(717)，剩 **12 个 / 11112 行**；
  第 46 批迁掉 `WebViewActivity`(660) + `ImageCropActivity`(288)，剩 **10 个 / 10164 行**；
  第 47 批迁掉 `AudioPlayActivity`(457)，剩 **9 个 / 9707 行**；
  第 48 批迁掉 `ReadAloudActivity`(611)，剩 **8 个 / 9096 行**；
  第 49 批迁掉 `SearchActivity`(880)，剩 **7 个 / 8216 行**。第 50 批迁掉 `RssSortActivity`(611)
  与 `RssArticlesFragment`(328)，剩 6 个 / 7605 行；第 51 批迁掉订阅文章阅读页
  `ReadRssActivity`(1135)，剩 5 个 / 6470 行；第 52 批迁掉视频播放器
  `VideoPlayerActivity`(1068)，剩 4 个 / 5402 行；第 53 批迁掉漫画阅读页
  `ReadMangaActivity`(1012)，剩 **3 个 / 4390 行**；第 54 批把漫画菜单浮层整块换
  Compose（页面已在第 53 批计入，剩余量不变）；第 55 批收掉主界面 `MainActivity`(1092) 的
  View 外壳，剩 **2 个 / 3298 行**；第 56 批收掉阅读页族 `ReadBookActivity`(2868) +
  `BaseReadBookActivity`(430)，**整页迁移盘点归零**。

  共用键盘工具栏（`KeyboardToolPop`）的四页至此全部迁完：第 40 批替换规则编辑页定下
  `ComposeEditTarget` 契约，第 41、42 批两个源编辑页整套复用，第 43 批代码编辑页因为正文是
  第三方 Sora Editor（`CodeEditor` View，语法高亮 / 搜索替换 / TextMate 语言），Compose 没有
  等价控件，按「长命 View 用稳定容器字段 + `AndroidView(factory = { container })`」的既定口径
  保留 View 实例，只把宿主、顶栏、搜索面板与菜单迁到 Compose。`KeyboardToolPop` 自身的
  `PopupWindow` 外壳四批都没换——它靠 `INPUT_METHOD_NEEDED` 与输入法同层显示。
  第 46 批与第 43 批同型：`WebViewPool` 的 WebView、`PhotoView` / `ImageCropOverlayView`
  自绘 View 都没有 Compose 等价物，按「长命 View 用稳定容器字段 + `AndroidView(factory = { container })`」
  保留实例，只把宿主、顶栏、菜单、弹窗迁到 Compose。
  **剩余 0 个**：阅读页族两页（`ReadBookActivity` 2868 / `BaseReadBookActivity` 430）已在
  第 56 批收口，按「Activity 是否仍是 View 宿主」口径的整页迁移盘点结束。
  导入书籍整族（本地 / 远程 / 基类）已在第 44 批收口，View 版
  `SelectActionBar` 随之删除；缓存 / 下载 / 导出页在第 45 批收口；内置浏览器与图片裁剪页在第
  46 批收口；音频播放页在第 47 批收口；朗读页在第 48 批收口；搜索页在第 49 批收口；订阅分类页
  （连同 `RssArticlesFragment`）在第 50 批收口；订阅文章阅读页 `ReadRssActivity` 在第 51 批收口；
  视频播放器 `VideoPlayerActivity` 在第 52 批收口；漫画阅读页 `ReadMangaActivity` 在第 53 批收口
  （外壳 + 加载覆盖层进组合，内容引擎 / 状态条两块按「自绘浮层 + 命令式 API」留 View），第 54
  批把它的菜单浮层（旧 `MangaMenu` + `menu/book_manga.xml`）整块换成了 Compose，漫画页的
  View 残留至此只剩内容引擎与状态条两块长命控件。

  主界面 `MainActivity` 在第 55 批完成壳收口：页面本身早已是 `MainRoot` 一整棵组合，剩下的
  只是 View 外壳 + `BaseActivity` 的壁纸钩子（`drawWallpaperOnDecorView` /
  `onBackgroundDrawableLoaded`）。壁纸管线抽成 `ActivityBackgroundPipeline` 供两个基类共用后，
  宿主换成 `BaseComposeActivity`、`activity_main.xml` 随之删除；详见文末第 55 批小节。

  阅读页族在第 56 批收口：`BaseReadBookActivity` 与 `ReadBookActivity` 一并换到
  `BaseComposeActivity`，`activity_book_read.xml` 删除，九块长命 View 按旧布局顺序手工搭成
  稳定 View 树交给 `AndroidView`。菜单 / 弹层 / 朗读面板本来已是 ComposeView 内容，本批不合并
  进根 composition（Popup 依赖宿主 ComposeView），留在 View 树里；详见文末第 56 批小节。

  Fragment 层只剩 1 个 View 实现：`WebViewLoginFragment`(165)（`RssFavoritesFragment` 已在第 31 批
  随收藏夹整页化删除，`RssArticlesFragment` 在第 50 批随分类页整页化删除）。第 46 批复盘更正
  「`RssArticlesFragment` 只挂在 `RssSortActivity` 的 ViewPager 上，阅读页并不复用」的结论，
  它已随订阅分类页整族一起迁完。

  **不要迁的那几个**（判据：Activity 自己的代码里没有一处布局细节）：`SourceLoginActivity`(35) /
  `QrCodeActivity`(56) 只是容器（真实内容分别是 `WebViewLoginFragment` 与 `QrCodeFragment`，后者还继承
  第三方的 `BarcodeCameraScanFragment`）；`OnLineImportActivity`(107) 没有 UI，全是 `showDialogFragment`
  分发；`OpenUrlConfirmActivity`(25) / `VerificationCodeActivity`(28) 同样只做 `showDialogFragment`，
  `ActivityTranslucenceBinding` 拿在手里从不使用；`WelcomeActivity`(115) 挂着 `setupSystemBar` /
  `upBackgroundImage` 两个 `BaseActivity` 模板钩子，换基类等于重做冷启动首屏；`SharedReceiverActivity`(60)
  是分享/`ACTION_PROCESS_TEXT` 接收器，`onCreate` 里分发完直接 `finish()`。

- 收藏夹整页迁移（2026-11-12，compose 第 31 批）：`RssFavoritesActivity` 换 `BaseComposeActivity`，
  同时**去掉整个 Fragment 层**。

  旧结构是 `ViewPager + TabLayout + FragmentStatePagerAdapter`：Activity 管分组 tab，每个分组一个
  `RssFavoritesFragment` 管自己的 RecyclerView，还有一段「从阅读页返回后按 `currentGroup` 重新定位
  tab」的 `onResume`。Compose 侧这三层一并消失：分组是一份 `List<String>`，切换只是改下标；
  列表按「当前分组」订阅 `rssStarDao.flowByGroup`，`LaunchedEffect(currentGroup)` 换 key 就换流；
  增删改由 Room 重发，不需要 `notifyDataSetChanged`、不需要 `POSITION_NONE`、也不需要
  `rememberSaveable` 之外的恢复逻辑。

  删除：`RssFavoritesFragment`(83)、`RssFavoritesAdapter`(90)、`RssFavoritesViewModel`(8，空壳)、
  `activity_rss_favorites.xml`、`menu/rss_favorites.xml`。当时保留的 `fragment_rss_articles.xml`
  与 `item_rss_article*.xml` 已在第 50 批随分类页整页化删除。

  两个写法提醒：`buildString { }` 的 lambda 不是 `@Composable`，`stringResource` 必须先在外层取好；
  `ShDropdownMenu` 的内容里遍历分组要用 `for` 而不是 `forEachIndexed`，后者 lambda 同样不是
  composable 上下文。

  **踩点（首次编译唯一报错）**：封面图一开始用了 glide-compose 的 `GlideImage`，Kotlin 直接报
  「Glide's Compose integration is experimental」并中断构建（`-opt-in` 未放行，属 `e:` 级）。
  正确做法是走 `ui/widget/components/AppImage`——`theme-styles.md §7.3` 本来就规定「新 Compose 代码
  一律走 `AppBookCover` / `AppImage`」，`GlideImage` 不许直接用；换成 `AppImage(sourceOrigin = star.origin,
cornerRadius = 4.dp)` 后顺带拿到按控件尺寸 `override` 降采样与离场取消，比手写 `GlideImage` 的
  builder 更省。唯一回退：旧 `RssFavoritesAdapter` 加载失败会 `gone()` 掉 ImageView 让文字回流，
  `AppImage` 没有失败回调，只能留空位（不画占位图，视觉上仍是空白）。

  **待实机验证**：分组选项卡的横向滚动（`ShTabs` 是等宽均分，旧版 `TabLayout` 是 `scrollable`，
  分组多时观感会变）；长按删除的确认弹窗；封面图在相对地址下的补全（`sourceOrigin` 透传给
  `OkHttpModelLoader.sourceOriginOption`）。本批只做静态校验，未编译。

- 规则订阅整页迁移（2026-11-12，compose 第 32 批）：`RuleSubActivity` 换 `BaseComposeActivity`，
  列表、拖拽排序、表单弹窗一次拆干。

  旧实现三处职责摊在三个地方：Activity 管菜单与系统 `alert` 里的 `dialog_rule_sub_edit.xml`，
  `RuleSubAdapter` 管类型标签取数组、拖拽交换 `customOrder`、`PopupMenu` 删除。现在只有两层：
  `RuleSubActivity` 管数据与导航，文件内私有 `RuleSubScreen` / `RuleSubItem` 管列表，
  表单独立成 `RuleSubEditDialog`（`BaseComposeDialogFragment` + `ShSelect` / `ShInput` /
  `ShSettingsRow` / `ShSwitch` / `ShDialogActions`）。

  删除：`RuleSubAdapter`(90)、`activity_rule_sub.xml`、`item_rule_sub.xml`、
  `dialog_rule_sub_edit.xml`、`menu/source_subscription.xml`、`menu/source_sub_item.xml`。
  `arrays.xml` 的 `rule_type` **保留**——列表徽标与弹窗下拉都还要读它。

  三个点值得记：
  1. **列表元素必须是新模型**：`RuleSub` 覆写了 `equals` 只比 `id`，直接当列表元素时 Room
     重发的新列表与当前列表「逐元素相等」，改名后行不会重组（`RssSourceRow` 同一坑）。
     行模型 `RuleSubRow` 全字段参与 equals，实体另存 `entityMap` 供增删改写库。
  2. **实体不是 `Parcelable`**：弹窗构造函数里逐字段 `putLong/putString/...`（`js` / `showRule` /
     `sourceUrl` 这些表单不展示的字段也要带），确认时 `original.copy(...)` 再 `insert`（REPLACE），
     否则这些字段会被清空。
  3. **旧版两个 View 监听器的联动**（`CheckBox.setOnCheckedChangeListener` + `TextWatcher`）
     收成两个事件函数：关自动更新 → 间隔归 0、静默更新退掉；间隔为 0 → 两个开关都退掉、间隔框置灰。
     与旧版唯一的差别：旧版判断用的是**实体字段**（先填 48、关掉再打开会被重置成 24），
     这里用输入框当前值，48 会保留。

  拖拽改为松手后按可见顺序整体重排（旧版是交换两条 `customOrder`，相等时再整体重排一次），
  落库从「每移动一格换一次」变成「松手一次」。删除保持旧版行为——不弹确认框。

  **待实机验证**：长列表拖拽时把手（`GripVertical`）的可点面积偏小；`ShBadge` 的类型徽标
  与旧 `AccentBgTextView` 的圆角/配色差异；地址从 `ellipsize="middle"` 改成尾部省略后的观感。
  本批只做静态校验，未编译。

- 字典规则调试整页迁移（2026-11-12，compose 第 33 批）：`DictRuleDebugActivity` 换
  `BaseComposeActivity`，拆成 `DictRuleDebugScreen`（纯 UI，284 行）与改写后的
  `DictRuleDebugModel`（`StateFlow` 状态真源，119 行）。

  旧版三处耦合：TitleBar 里内嵌 `view_search` 的 `SearchView`（焦点驱动提示面板显隐），
  `RecyclerView` + 共用的 `BookSourceDebugAdapter` 装日志，`DictRuleDebugModel` 用
  `BaseViewModel.execute` + `observe((Int, String) -> Unit)` 回调，Activity 再在
  `lifecycleScope` 里把回调搬进 adapter。Compose 侧换成一份
  `DictRuleDebugUiState(logs / loading / urlSrc / resultSrc)`：查询跑在 `viewModelScope` 里，
  组合只 `collectAsState`，跨线程回调桥消失，转屏也不再打断在途查询。

  三处有意差别，都写进了 KDoc：
  1. **提示面板从「跟着搜索框焦点显隐」改成显式开关**（搜索框右侧信息按钮）+ 提交后自动收起。
     焦点驱动在 Compose 里要隔层 `onFocusChanged` 监听输入框，还得单独处理初始态，不如给按钮。
  2. **错误日志单独标色**：旧版 `state` 参数只用来停转圈，日志一律同色；这里
     `DictRuleDebugLog.isError` 走 `destructiveText`，一堆输出里能一眼看到失败堆栈。
  3. **新日志自动滚到底**（`scrollToItem`），旧 RecyclerView 不跟随，长堆栈要自己拖。

  搜索提交走 `ShInput` 的 `ImeAction.Search` + 尾部放大镜按钮，溢出菜单四个入口顺序不变，
  换成 `ShDropdownMenu`；转圈改 `ShSpinner` 浮在内容区顶部，不再压住第一行；日志整列包
  `SelectionContainer` 供复制。11 条新 UI 文案入 EN / 简中资源（标题、提示、快捷操作、
  toast、空态），但**三个测试词留字面量**——它们是查询词本身，翻译会真的改变查询结果。

  删除 `activity_dict_rule_debug.xml`、`menu/dict_rule_debug.xml`。**保留**
  `view_search.xml`（还有 9 个 View 页在用）、`item_log.xml`（另外三个调试页的适配器在用）、
  `BookSourceDebugAdapter`（`BookSourceDebugActivity` / `RssSourceDebugActivity` /
  `TtsDebugActivity` 共用，只从本页解绑）。

  **待实机验证**：`ShInput` 尾部 `ShIconButton` 在 40dp 输入框里的可点面积；
  `FlowRow` 里 5 个 `ShChip` 在窄屏的换行；长 HTML 结果在 `SelectionContainer` +
  `LazyColumn` 下的选中范围。本批只做静态校验，未编译。

- TTS 调试整页迁移（2026-11-12，compose 第 34 批）：`TtsDebugActivity` 换
  `BaseComposeActivity`，拆成 `TtsDebugScreen`（纯 UI，452 行）与改写后的
  `TtsDebugModel`（`StateFlow` 状态真源，206 行），Activity 只剩 178 行。

  沿用第 33 批字典调试页的三层结构，但旧版状态**散在三处**这一点更严重：
  `currentSpeed` / `currentPitch` / `currentSpeaker` / `loginInfo` 是 Activity 字段，
  `audioUrl` / `jsLibCode` / `resultData` 是 Model 字段，日志在 adapter 里。转屏时前四个全丢、
  后三个留在 ViewModel、日志留在 Activity，一次旋转就能看到三套状态不同步。现在全部收进
  `TtsDebugUiState(logs / loading / speed / pitch / speaker / audioUrl / jsLibCode / resultData)`，
  只有 `httpTTS` 实体与可变的 `loginInfo` 因为不适合进组合留在模型里。`execute` +
  `observe((Int, String) -> Unit)` 回调桥同样消失，`state` 参数本来只用来停转圈。

  四处有意差别，都写进了 KDoc：

  1. **帮助面板从焦点驱动改成信息按钮显式开关** + 提交后自动收起，取舍同第 33 批。
  2. **数值输入弹窗换成 `ShDialog` + `ShInput`**（Compose 页禁 View 弹窗，旧版是系统
     `AlertDialog` 里手搓 `EditText`）。输入框只存原文，解析与范围校验收在一处
     `confirmParam()`——把 `toIntOrNull()` 结果绑回输入框会把 `-` 这类中间态顶掉。
     非法值改成框内 `isError` + 一行提示，旧版是 toast 后直接关弹窗。
  3. **错误日志单独上 `destructiveText`、新日志自动滚到底**，与第 33 批同口径。
  4. **`jsLibCode` 在引擎加载完就可用**：旧版只在 `startDebug` 成功末尾赋值，没测过时菜单里
     「查看 jsLib」永远提示暂无；它其实是引擎自带的静态字段，不该依赖一次网络请求。

  语速/音调 chip 保留旧版两种手势：点击回默认、**长按**弹输入（`ShChip.onLongClick` 走
  `combinedClickable`）；播放音频从 `showAsAction="always"` 的菜单项变成顶栏图标按钮，其余四项
  进 `ShDropdownMenu`。`MediaPlayer` 因有 `onDestroy` 释放的生命周期而留在 Activity，
  大文本跳编辑器仍走 `CodeEditLauncher` 的内存中转，不在 `buildString` 里调
  `stringResource`（它是 composable，`getString` 才是普通方法）。

  30 条 UI 文案入 EN / 简中；**两个测试文本与调试日志正文留字面量**——前者是送给 TTS 引擎的
  查询内容，翻译会真的改变请求；后者是用户拿来对照规则的输出。删除
  `activity_tts_debug.xml`、`menu/tts_debug.xml`；**保留** `view_search.xml`、`item_log.xml`、
  `BookSourceDebugAdapter`（`BookSourceDebugActivity` / `RssSourceDebugActivity` 仍共用）。

  **待实机验证**：`ShChip` 上点击回默认与长按弹窗共存的命中率；`ShDialog` 内 `ShInput`
  的 `KeyboardType.Number` 能否输入负号；网络音频 `prepareAsync` 在弱网下的错误回调；
  帮助面板展开后日志区被压缩的观感。本批只做静态校验，未编译。

- 文件关联半透明宿主迁移（2026-11-12，compose 第 35 批）：`FileAssociationActivity` 换
  `BaseComposeActivity` + `transparentWindow() = true`。

  这一页本来就没有页面 UI——`activity_translucence.xml` 只有一个 `RotateLoading`，
  全程「转圈 → 分发 → 关掉」，唯一交互是文件名不被支持时弹一个 View 的 `alert`。
  所以迁移重点不在排版，而在**半透明宿主怎么落地**：

  1. **窗口主题交给 manifest**：`transparentWindow()` 返回 true 时基类跳过
     `initLegadoComposeTheme()`（否则会被日/夜主题覆盖成不透明全屏），
     `AppTheme.Transparent` 原样生效，`setLegadoContent` 也不画纯色底。
  2. **压暗仍用旧布局的色**：底是 `@color/transparent50`（日间 `#50000000`、夜间
     `#50ffffff`），用 `colorResource` 取，跟着 night 资源走，不在 Compose 里写死 `Color(0x…)`。
  3. **转圈换 `ShSpinner(size = 36.dp)`**，可见性由 `loading` 单状态驱动；旧版是直接切
     `binding.rotateLoading` 的 `visible()/gone()`，散在 5 个回调里。
  4. **「不支持」确认框换 `ShDialog` + `ShDialogActions`**，`unsupported: Pair<Uri, String>?`
     非空即渲染；旧版 `alert` 的三个出口（否 / 返回键 / 取消）都是 `finish()`，这里统一收成
     `onDismiss`，确认则先清状态再走原 `importBook` 分支。

  交付给 Compose 的只有两个状态（要不要转圈、有没有待确认文件），导入分发、权限申请、
  写入书籍目录全部留在 Activity。布局 `activity_translucence.xml` **不删**——
  `OnLineImportActivity` / `OpenUrlConfirmActivity` / `VerificationCodeActivity` 仍在 inflate 它。

  顺带把后两者归进「容器无收益」名单：它们只做 `showDialogFragment`，`binding` 拿在手里从不使用，
  此前被「`grep ': BaseActivity'` 漏换行声明」的旧口径算进了待迁量。

  **待实机验证**：夜间主题下 `transparent50` 是白色蒙层（`#50ffffff`），叠在深色调用方上是否
  过亮；`ShSpinner` 默认取 `tokens.primary`，在透明底上的对比度；确认框弹出时背后那层
  `transparent50` 与 `ShDialog` 自身遮罩叠加的压暗深度（旧版只有一层）。本批只做静态校验，未编译。

- 两个源调试页合并迁移（2026-11-12，compose 第 36 批）：`BookSourceDebugActivity`(390) 与
  `RssSourceDebugActivity`(372) 换 `BaseComposeActivity`，并**抽出一套共享层**
  `ui/sourcedebug/`：`SourceDebugUiState`(66) + `SourceDebugModel`(254) +
  `SourceDebugScreen`(407)。两个 Model 退化成 51 / 48 行的四钩子壳，两个 Activity 只剩
  158 / 133 行的菜单、帮助面板与弹窗分发。

  这两页旧布局除帮助面板外逐块相同，连同两个 `DebugAdapter`、`LogFindBar`、
  `view_log_find_bar.xml`、`item_log.xml`、两张 activity 布局、两份菜单共 9 个文件一起删掉
  ——它们是这套 View 日志组件仅有的消费者（`activity_rss_read.xml` 里同名 `et_find_input`
  等 id 是阅读页**自己内联**的一套，不依赖 `view_log_find_bar.xml`，删前逐个反查过）。
  `view_search.xml` 仍有 6 个 View 页在用，保留。

  **四个必须记住的点**：

  1. 旧状态散在四处：Activity 字段（`localDebug` / `findMatches` / `findIndex` / `query`）、
     Model 字段（几份源码）、Adapter 内部（高亮关键词与当前匹配）、`LogFindBar` 这个自定义 View
     自己的输入框与计数。旧版甚至给查找栏写了 `isSaveEnabled = false` 来躲开 App 重建后的
     状态错位。现在全收进一份 `SourceDebugUiState`，`printLog` 里 `appendLog` 与
     `refreshFindCount` 绑在一起，新日志到达时不会漏算匹配。
  2. `Debug.Callback` 是**全局单例链路**，不是可观察流。Model 基类实现它，把 `state` 10/20/30/40
     交给子类存源码，其余写进日志；`state == -1` 标 `destructiveText`，`-1` / `1000` 停转圈。
     `onCleared` 里 `Debug.cancelDebug(true)` 清掉 callback，别漏。
  3. 查找定位从「`StaticLayout` 量出匹配在长条目内第几行 + `scrollToPositionWithOffset`」
     退成 `scrollToItem(item)`：Compose 的 `Text` 不暴露行盒，只能滚到整条日志。高亮从
     `BackgroundColorSpan` 换成 `AnnotatedString` + `SpanStyle(background = …)`，颜色由 token 派生。
     返回键拦截从 `OnBackPressedCallback` 换成 `BackHandler(enabled = findVisible)`。
  4. 帮助面板做成 `SourceDebugHelpScope` 槽位（提交 / 前缀补全 / 打开候选选择器），
     候选列表由 Model 异步加载后写进 state；长按 chip 走 `ShChoiceDialog` 单选，取代旧 `selector`。

  **与旧版的有意差别**：提示面板从搜索框焦点驱动改成信息按钮显式开关 + 提交后收起；
  停止按钮从右下角 FAB 改成顶栏图标、只在转圈时出现（项目没有 FAB 的 `Sh*` 原语，
  不为此新造自绘浮层）；扫码入口从顶栏常驻图标挪进溢出菜单；书源「详情页」示例 chip
  由「重提当前查询」改成提交它显示的 URL；四份源码弹窗标题从字面量 `"html"`
  换成对应菜单文案；新日志自动滚到底（查找栏打开时不抢焦点）。
  `BottomWebViewDialog` 保持不动——它是 `BottomSheetDialogFragment`，书源 JS 经 `upConfig`
  调 `BottomSheetBehavior` 的对外契约。

  新增 14 条 `source_debug_*` 文案（EN / 简中）；`我的` / `系统` / 示例 URL / 调试日志正文
  仍是字面量，前者是查询词本身，后者是用户对照规则用的输出。查找栏上/下按钮复用既有的
  `find_prev_match` / `find_next_match`，不另建同名条目。

  本批编译报过 8 处 `No value passed for parameter 'onClick'`，全在两个 Activity 的帮助 chip：
  `SourceDebugHelpChip(text, onClick, onLongClick?)` 的 `onClick` **不是最后形参**，
  而 `SourceDebugHelpChip("系统") { … }` 的尾随 lambda 会绑到末尾的 `onLongClick`，
  中间的必填 `onClick` 反而没人传。**「尾随 lambda 只能绑最后一个形参」不限于
  Composable，普通 data class / 构造函数一样成立**（第 30 批那次是 `content`）。
  修法是 8 处全改具名参数 `text = … , onClick = { … }`，并在定义处补 KDoc 警示；
  签名顺序保持与 `ShChip` 一致（必填在前、可选在后）。改完编译通过。

- 书籍信息编辑整页迁移（2026-11-12，compose 第 37 批）：`BookInfoEditActivity` 181 → 114 行换
  `BaseComposeActivity`，新增 `BookInfoEditUiState`(35) 与 `BookInfoEditScreen`(231)，
  `BookInfoEditViewModel` 40 → 159 行、从 `MutableLiveData<Book>` 重写为 `StateFlow<BookInfoEditUiState>`。
  删 `activity_book_info_edit.xml` 与 `menu/book_info_edit.xml`；文案全部复用既有键，本批未新增资源。

  **为什么挑这一页**：导入页族（`BaseImportBookActivity` + `ImportBookActivity` + `RemoteBookActivity`
  及两个 `callbackFlow` ViewModel）合计 1700+ 行，牵涉权限、WebDav、压缩包选书与仍给三个 View 页服务的
  `SelectActionBar`，单批风险过高；`ReplaceEditActivity` 依赖 `KeyboardToolPop` 与
  `decorView.findFocus()` 插光标 / undo / redo；`SearchContentActivity` 依赖 `SearchView`、EventBus 与
  `post{}` 刷 View。三者各自单独立项更合适，本批收窄到一页表单。

  **两个必须记住的点**：

  1. 旧版五个输入框的原文散在 `ActivityBookInfoEditBinding` 的 EditText 里，实体另有一份在
     ViewModel，`upView()` 只灌值、`saveData()` 才反读控件写回实体，转屏时控件自行恢复文本、
     实体却可能已重建，两者容易错位。现在严格按「表单原文与解析值分层」：`UiState` 只存原文
     （允许空串与中间态），`save()` 是唯一把原文解析进 `Book` 的地方。类型下拉的旧
     `sp_type.selectedItemPosition` 落成 `typeIndex`，与 `R.array.book_type` 下标一一对应。
  2. 封面走 `AppBookCover`（`galleryIdentity = bookUrl`、`sourceOrigin = origin`，与旧
     `ivCover.load(book, false)` 取图身份一致）。`Book` 是 Room 的**可变实体**，就地改
     `customCoverUrl` 不触发重组，旧版靠命令式重画，Compose 侧改成 `upCover()` 递增
     `coverVersion`、界面用 `key(coverVersion)` 强制整棵封面重建（与 `BookInfoScreen` 的
     `coverEpoch` 同理）。封面快照字段只在加载与「选图 / 刷新封面」时重算，不随每次输入重取。

  **组件口径**：`ShScrollArea` 的左右内边距只走 `contentPadding`，键盘避让从手写
  `setOnApplyWindowInsetsListenerCompat` 改外层 `imePadding()`，底部补 `navigationBarBottomInset`；
  `ShSelect` 的 `label` 槽自带底部 padding，私有 `FieldLabel` 不能再自带一份；
  `ShDropdownMenuRadioItem` 内部已调 `LocalShDropdownMenuDismiss`，内容槽里不要重复 dismiss；
  三个封面操作按钮从 `StrokeTextView` 换 `ShButton` 的 Secondary 小号变体并放进 `FlowRow`，
  **本仓 `FlowRow` 仍是实验 API，必须带 `@OptIn(ExperimentalLayoutApi::class)`**。

  **与旧版的有意差别**：顶栏菜单里本来只有一个「保存」项，改成顶栏常驻图标按钮；
  TextInputLayout 的浮动 hint 改 `placeholder`（项目 `ShInput` 没有浮动标签变体）；
  取不到书（`getBook` 返回 null）时把 `loaded` 置真渲染空表单，对齐旧版空表单口径，
  否则 `ShSpinner` 会一直转——保存时因实体为 null 直接返回，与旧版行为一致。
  `customCoverUrl` / `customIntro` 的空串统一落成 null：`getDisplayCover()` /
  `getDisplayIntro()` 对空串与 null 的处理等价，不影响显示。

  **静态校验**：四个 Kotlin 文件括号净值全 0、全 LF、无未使用 import（`getValue` / `setValue`
  是 `by` 委托必需的误报）、`git diff --check` 干净；被删的 `ActivityBookInfoEditBinding` /
  `R.menu.book_info_edit` 只在 KDoc 历史描述里出现，`menu_save` 这个 id 在另外 7 份菜单里
  各自有独立的 `@+id` 定义，删本文件不影响它们。用户随后编译通过，本批代码与文档已分两笔提交。

  **待实机验证**：窄屏下封面 90×130dp 与右侧两个输入框的排布、`FlowRow` 三个按钮的换行、
  `ShTextarea`（minLines 3 / maxLines 6）在长简介下的滚动与 IME 避让、选本地封面后
  `covers/` 复制成功时封面是否随 `coverVersion` 立即重画。

- 书架管理整页迁移（2026-11-12，compose 第 38 批）：`BookshelfManageActivity` 426 → 120 行换
  `BaseComposeActivity`，`BookshelfManageViewModel` 145 → 453 行重写为
  `StateFlow<BookshelfManageUiState>`；新增 `BookshelfManageUiState`(93) 与
  `BookshelfManageScreen`(571)。删 11 个旧 View 件：`BookAdapter`(248)、
  `DragSelectTouchHelper`(1001)、`ItemTouchCallback`(148)、`FastScrollRecyclerView`(129) /
  `FastScroller`(573) / `FastScrollerView`(259) / `FastScrollStateChangeListener`(14)、
  `activity_arrange_book.xml`(34)、`item_arrange_book.xml`(118) 与两份菜单(32 / 36)；
  另清掉 `attrs.xml` 里 `FastScroller` 的 `declare-styleable`(10) 和 `app/lint-baseline.xml`
  中 7 个指向已删文件的 `<issue>` 块(70)。文案全部复用，未新增资源。

  **为什么挑这一页**：本页零自绘 View、零入站 EventBus、零平台对象，而拖拽排序、
  滑动框选、动态分组菜单、批量操作栏在 `BookSourceScreen` / `RssSourceScreen` /
  `ReplaceRuleScreen` / `DictRuleScreen` / `TxtTocRuleScreen` 五个已迁管理页里都有现成 Compose
  等价物。对照之下：`RssSortActivity`(611) 是 ViewPager + SearchView + 动态 Tab，
  `AudioPlayActivity`(457) 有 `LyricViewX` / PopupWindow / 9 路 EventBus，
  `WebViewActivity`(660) 整页是 WebView 平台对象，`CacheActivity`(717) 与
  `ReadAloudActivity`(611) 深度耦合台账已点名；`ImageCropActivity`(288) 主体是两个自绘 View，
  按既定口径只能保留 `AndroidView`，换壳收益太低。它们各自单独立项。

  **旧状态散在四处**：Activity 字段（`groupId` / `groupName` / `books` / `groupList`）、
  `SearchView` 里的查询词、`BookAdapter` 私有的 `selectedBooks` / `actionItem`、ViewModel 的两个
  `MutableLiveData`（批量换源开关与进度）。现在全收进一份 `BookshelfManageUiState`：分组与书籍
  两条 Room flow 上收到 ViewModel，排序、过滤、行模型转换集中在 `rebuildBooks()`；
  选中集合按 `bookUrl` 存 `Set<String>`，写库时由 `bookMap` 换回实体；`selectedCount` 只数
  仍存在于可见列表的选中项（对齐旧 `adapter.selection.size`）。批量换源进度从
  `WaitDialog.setText()` 改写成 `batchProcess`，三个弹窗声明式挂在 `uiState.dialog` 上。

  **两个必须记住的点**：

  1. `Book` 与 `BookGroup` 都覆写了 `equals`/`hashCode` 只比主键，直接当 `LazyColumn.items`
     的元素会出现「改名 / 改分组后那一行不重组」。拆成全字段参与 equals 的
     `BookManageRow` / `BookGroupRow`，实体另存 `bookMap` 供增删改。封面四件套
     （`getDisplayCover()`、书名、作者、`origin`）是 `AppBookCover` 的取图身份，与旧
     `ivCover.load(book, false)` 一致。
  2. 拖拽只动 `localRows` 本地副本，松手且顺序确实变了才 `onReorder` 整体重排 `order` 写库；
     `canDrag` 仅在手动排序(`bookSort == 3`)且搜索词为空时为真，避免搜索态重排把被过滤项
     的顺序写乱。滑动框选沿用 `dragSelect(16f, 50f)`（旧 `setSlideArea(16, 50)`），
     拖拽期间 `enabled = { !reorderableState.isAnyItemDragging }` 让手势互不抢。

  **静态复核抓到的真问题**：`stringResource` 不能塞进 `String.ifEmpty { … }` 这类非 composable
  的内联 lambda。批量换源进度的 `loading` 与行里分组名的 `no_group` 都改成先在
  composable 外层取文案再用 `ifEmpty { label }`，否则报 `@Composable invocations` 错误。
  另外两处原本被列为「待编译验证」的疑点已由既有证据排除：`LucideIcons.Group` 在
  `BookSourceScreen` / `BookshelfScreen` 等已编译通过的页面里在用（编译产物常量池里有
  `compose/icons/lucideicons/GroupKt`）；`Modifier.longPressDraggableHandle()` 与
  `BookSourceScreen` 同款写在 `ReorderableItem` 的内容作用域里，是 scope 成员扩展，
  **不需要显式 import**。

  **组件口径**：`ShDialog` 的 `content` 是最后形参、`ShDialogActions` 是 `RowScope` 扩展，
  按钮槽里不要重复 dismiss；`ShDropdownMenuItem` 的 `onClick` 也是最后形参，但本批全用具名
  参数传；`AppScaffold.content` 是 `@Composable (PaddingValues) -> Unit`，脚手架 padding 恒为 0，
  尾随 lambda 忽略 `it` 安全；`ShTopBar.actions` 不是最后形参，必须具名；底部批量栏用
  Compose 版 `ui/shwidget/SelectActionBar`，`menu` 槽是 `ColumnScope` 的 lambda。

  **与旧版的有意差别**：长按整行激活全区域框选退成只有左侧 16~50dp 起手的滑动框选；
  `showBookshelfFastScroller` 与 `setEdgeEffectColor` 没有 Compose 等价物，本页不再提供
  （书架主页的快速滚动偏好仍由 Compose 书架自己消费）；拖拽松手改为按可见顺序整体重排
  `order`，旧版是交换两条的 `order`；动态分组菜单项的灰阶从 `CharSequence` 的 span 换成
  `Modifier.eInkGrayscale()`；`SearchView` 从 `TitleBar` 内嵌改成常驻 `AppSearchBar`；
  三个 `alert { customView { … } }` / `WaitDialog` 换成声明式 `ShDialog`。

  **静态校验**：四个 Kotlin 文件括号净值全 0、全 LF、无未使用 import（`getValue` /
  `setValue` 是 `by` 委托必需的误报）、`git diff --check` 干净；`attrs.xml` 与
  `app/lint-baseline.xml` 均可解析；26 个 `R.string` 键 EN / 简中双侧命中；逐条核过
  `ShDialog` / `ShDialogActions` / `ShDropdownMenuItem` / `ShTopBar` / `AppScaffold` /
  `AppSearchBar` / `AppBookCover` / `dragSelect` / `SelectActionBar` 的签名，以及
  `Coroutine.onStart/onSuccess/onError/onFinally` 的返回类型、`GroupSelectDialog` 的次构造
  `(groupId, requestCode)` 与两个 `CallBack` 接口。删除面反查：已删符号只剩 KDoc 历史描述，
  `menu_book_group` / `menu_del_selection` / `menu_change_source` / `menu_check_selected_interval` /
  `menu_group` 在别的菜单里各有独立 `@+id` 定义；View 版 `SelectActionBar` 与
  `view_search.xml`、`VerticalDivider` 仍有 View 页在用，保留。本批只做静态校验，未编译。

  **待实机验证**：拖拽松手写库后 Room flow 回推会不会让列表抖一下、`dragSelect` 与
  `ReorderableItem` 长按手势在 `canDrag` 为真时是否抢事件、批量换源进度弹窗返回 / 取消能否
  连带取消协程、四个选组 requestCode（12 / 22 / 34 / 42）的落点、长书名与分组名在同一行的
  溢出排布、44×60dp 封面在墨水屏下的灰阶，以及 `ShEmpty` 空态与底部批量栏共存时的高度。

- 正文全文搜索整页迁移（2026-11-12，compose 第 39 批）：`SearchContentActivity` 262 → 81 行换
  `BaseComposeActivity`，`SearchContentViewModel` 122 → 289 行重写为
  `StateFlow<SearchContentUiState>`；新增 `SearchContentUiState`(41) 与
  `SearchContentScreen`(387)。删 `SearchContentAdapter`(50)、`activity_search_content.xml`(96)、
  `item_search_list.xml`(19)、`menu/content_search.xml`(19) 与只服务本页的
  `UpLinearLayoutManager`(46)；`SearchResult` 从 110 行瘦到 28 行（`getHtmlCompat` 的
  Spannable 生成整块退场）。文案全部复用，未新增资源；`app/lint-baseline.xml` 同步删掉 1 条
  指向已删条目布局的 issue。

  **为什么挑这一页**：剩余 21 个页里它是体量最小的一页（262 行），零自绘 View、零平台对象，
  三个风险点都在「契约」而不是「控件」上——`IntentData` 的传参 / 回传、`SAVE_CONTENT` 与
  `SEARCH_RESULT` 两路事件、以及搜索协程挂在谁身上。这三件都能靠读调用点把契约钉死，
  比 `CacheActivity`(717) / `ReadAloudActivity`(611) 那类深度耦合页安全得多。

  **必须记住的三点**：

  1. 旧版搜索跑在 `lifecycleScope.launch(IO)` 里，逐章 `tvCurrentSearchInfo.post { }` 改控件、
     `adapter.addItems()` 增量刷列表。协程随 Activity 销毁取消，**转屏就丢正在搜的结果**，
     界面停在半截。现在搜索协程挂 `viewModelScope`，逐章把结果与
     `scannedChapters / totalChapters` 写进 state，转屏后继续跑、结果不丢。
  2. `IntentData.get()` 是**一次性消费**（内部 `remove`）。首次进入消费掉 `searchResultList`，
     转屏重建再取就是 null；因为 `start()` 有 `started` 短路，这条 null 不会被当成「没带结果」
     去触发重搜，与原行为一致。
  3. 回传契约原样保留：`IntentData` 放 `searchResult$key` / `searchResultList$key`，intent 带
     `key` / `index`，`RESULT_OK` 返回——`ReadBookActivity` 的 `searchContentActivity` 回调按这套
     键取值；入参 `bookUrl` / `searchWord` / `searchResultIndex` 同样不改名。

  **两个能力增强**：`AppSearchBar` 补了两个**可选**参数 `onSearch` 与 `focusRequester`
  （默认 null，既有调用点零改动）：前者把键盘「搜索」动作接出去（此前 `KeyboardActions(onSearch = {})`
  是空实现，全文搜索页需要回车提交），后者供本页在「没有带回结果」时进页主动聚焦，
  对应旧 `searchView.isIconified = false`。

  **组件口径**：`UpLinearLayoutManager` 只是自定义 snap 的普通 LinearLayoutManager、**不含
  `reverseLayout`**，所以就是常规 `LazyColumn`，进页定位靠
  `rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)`；顶部不确定动画条换
  `ShProgress` 的**确定进度**（已扫描章节 / 总章节，旧版只看得到「在转」）；高亮从 Spannable
  换 `AnnotatedString` + `withStyle`（普通模式关键词取 `primary`，墨水屏模式改下划线，与旧
  `getHtmlCompat` 的 `<u>` 分支一致）；`ShEmpty` 取代「往列表里塞一条点不动的假数据」；
  `Screen` 参数收敛成 `(state, actions, modifier)` 三个，回调打包进 `SearchContentActions`
  以守 §14.1 的「Screen 参数不超过 5 个」；列表项模型 `SearchResult` 与 UiState 都标了
  `@Immutable`；`fontWeight` 只在当前阅读章传 `Bold`，其余不写字重。

  **与旧版的有意差别**：停止按钮从右下角 FAB 收进底部信息栏、仅搜索中显示（同第 36 批
  「不为纯图标新造浮层」口径）；底部信息栏自带 `navigationBarsPadding()`，列表不再补
  `navigationBarBottomInset`（底部固定控件已占位）；顶栏由旧 `TitleBar` 内嵌搜索框改成
  `ShTopBar` + `AppSearchBar` 两行（与其它 Compose 页统一，代价是多一行标题）；
  两项开关从 `onMenuOpened` 里回写 `isChecked` 改成 `ShDropdownMenuCheckboxItem` 直接读 state。
  `EventBus.SAVE_CONTENT` 的落点只把章节文件名补进可搜集合——旧版还会
  `notifyItemChanged(index, payload)`，但 `convert` 里 `payloads` 非空时没有任何字段变化，
  视觉上是空操作，故不再刷列表。

  **静态校验**：六个 Kotlin 文件括号净值全 0、全 LF、无未使用 import（`getValue` / `setValue`
  是 `by` 委托必需的误报）、`git diff --check` 干净；`app/lint-baseline.xml` 可解析且只删了
  目标 11 行；10 个 `R.string` 键 EN / 简中双侧命中；逐条核过 `ShIconButton`（content 是最后
  形参）、`ShTopBar`（`actions` 不是最后形参，已具名）、`ShDropdownMenu` /
  `ShDropdownMenuCheckboxItem`、`ShProgress`、`ShEmpty`、`AppScaffold`、`AppSearchBar` 的签名，
  以及 `IntentData.put/get`、`BookHelp.getChapterFiles`（返回 `HashSet`）、
  `ContentProcessor.get(name, origin)`、`BookChapter.getFileName()`、
  `Coroutine.onSuccess` 的返回类型。删除面反查：`SearchContentAdapter` / `ItemSearchListBinding` /
  `ActivitySearchContentBinding` / `R.menu.content_search` / `UpLinearLayoutManager` 均只剩 KDoc
  历史描述；`RefreshProgressBar` **保留**（`activity_book_search` / `activity_import_book` /
  `activity_rss_read` 三个未迁页仍在使用），`VerticalDivider` 同理（`RssArticlesFragment` 在用）。
  本批只做静态校验，未编译。

  **待实机验证**：回车提交搜索与进页自动聚焦是否会自动弹出输入法（Compose 的
  `requestFocus` 未必拉起 IME，旧版靠 `isIconified = false`）、`ShProgress` 确定进度在千章书上
  的跳动频率、点结果回传后阅读页能否正确定位到那一条、墨水屏下划线分支的可读性、正则非法时
  高亮与结果的降级、取消搜索后不出现「无结果」空态、转屏后结果与滚动位置是否保住。

- 替换规则编辑页整页迁移 + 键盘工具栏契约（2026-11-12，compose 第 40 批）：
  `ReplaceEditActivity` 222 → 200 行换 `BaseComposeActivity`，`ReplaceEditViewModel` 69 → 159 行
  重写为 `StateFlow<ReplaceEditUiState>`；新增 `ReplaceEditUiState`(51) 与
  `ReplaceEditScreen`(365)，以及**通用件** `ui/widget/keyboard/ComposeEditTarget`(170)。
  删 `activity_replace_edit.xml`(170) 与 `menu/replace_edit.xml`(38)；
  `ShInput` 加一个**可选**参数 `state: TextFieldState?`（260 → 267 行），既有 31 处调用点零改动。
  文案全部复用，未新增资源；`app/lint-baseline.xml` 同步删掉 3 条指向本页已删代码的 issue
  （两条 `ObsoleteSdkInt` 指 `onUndoClicked`/`onRedoClicked` 上的 `@RequiresApi(M)`，
  一条 `SetTextI18n` 指 `etTimeout.setText(...)`）。

  **为什么挑这一页**：它是剩余页里最小的一页，但它卡着一个**跨页前置**——`KeyboardToolPop`
  （键盘上方那排「帮助 / 撤销 / 重做 / 自定义按键」）在 View 时代靠
  `window.decorView.findFocus() as? EditText` 拿控件，再 `editableText.replace(...)` /
  `onTextContextMenuItem(android.R.id.undo)`。Compose 页面上根本没有 `EditText`，
  这条链路会整条断掉：工具栏还浮着，三个动作全是空操作。这一族共四页——
  `ReplaceEditActivity`(222)、`RssSourceEditActivity`(913)、`CodeEditActivity`(970)、
  `BookSourceEditActivity`(1250)，合计 3355 行，是剩余量里最大的一块。在 222 行的页上把契约
  定死，比第一次就在 1250 行的页上踩要便宜得多。

  **必须记住的四点**：

  1. **「当前在编辑哪个框」得由输入框自己登记**。`ComposeEditTarget<K>` 收下每页自己定义的
     输入项枚举（这里是 `ReplaceEditField`），输入框获焦时把 `TextFieldState` 与 key 报上来。
     失焦只在「活动项仍是自己」时才清空——焦点在两框之间切换时，旧框的失焦回调可能晚于
     新框的获焦回调，无脑清空会把刚拿到的活动项又抹掉。
  2. **撤销/重做没有等价物，只能自己记快照**。`TextFieldState` 只朝一个方向持有文本，改动没有
     历史；View 版的撤销栈在 `EditText` 内部。这里给每个框记一条文本快照序列，`undo/redo`
     只是移下标再写回。三条边界都写在 `TextHistory` 上：**回写的值与当前快照相同就不入栈**
     （否则撤销自己触发的 `snapshotFlow` 会把「回到上一条」记成「新增一条」）、
     **新改动截断 redo 分支**、**容量 100**。靠判等代替「抑制标志」，是因为抑制标志要跟
     `snapshotFlow` 的异步派发抢时序。
  3. **历史必须观察 state 而不是 `onValueChange`**。工具栏插字、全屏编辑回写都绕过了组件的
     回调，只有 `snapshotFlow { state.text }` 才不漏。反过来，`ShInput` 的「外部 `value`
     回写 state」那段 `LaunchedEffect` 也不会把程序化改动顶掉：它只在真的不一致时才写，
     而程序化改动会先经 `snapshotFlow → onValueChange → ViewModel` 把 `value` 同步过来。
  4. **全屏编辑的目标框不能靠回来时的焦点反推**。旧版在 `result` 回调里重新
     `findFocus()`；Compose 侧从全屏页回来时输入框可能已经失焦，所以去程把 `editingField`
     记下来，回程按它写回文本与光标位。

  **组件口径**：九个框统一走 `ShField`（标签 + 控件，取代 `TextInputLayout` 的浮动 hint——
  九个框一有内容，光靠 placeholder 就分不清谁是谁）+ `ShInput`；三个复选框用
  `ShCheckbox` + 整行 `clickable`（只点得到方块太难点）；顶栏 `ShTopBar`，六个菜单项拆成
  三个常驻图标（全屏编辑 / 保存 / 更多）+ 溢出菜单三项；`Screen` 形参收敛成
  `(state, actions, editTarget, modifier)`，12 个回调打包进 `ReplaceEditActions`；
  超时框走 `KeyboardOptions(keyboardType = Number)`，解析用 `toLongOrNull() ?: 3000L`；
  `ShDropdownMenuItem` 不会自己关菜单（只有 Checkbox/Radio 项会），三处都手动闭。

  **与旧版的有意差别**：键盘避让不再自己改根视图内边距——`KeyboardToolPop` 本来就要给宿主补
  「工具栏高度」，两处都改会叠加，现在统一由它负责，本页只把 `findViewById(android.R.id.content)`
  交给它并喂 `insets.imeHeight`（旧版挂在 `binding.root` 上，等价）；「是否已保存」不做拦截
  （旧版也没有），返回直接 `finish()`；`sendText` 在没有聚焦框时静默忽略（旧版同样什么都不做）；
  超时时间从「非数字直接 `toLong()` 崩」改成退回默认 3000。

  **静态校验**：六个 Kotlin 文件括号净值全 0、全 LF、无未使用 import（`getValue` / `setValue`
  是 `by` 委托必需的误报）、`git diff --check` 干净；`app/lint-baseline.xml` 可解析，只删不增
  （`0 41`，含第 39 批那条 `Overdraw`）；21 个 `R.string` 键 EN / 简中双侧命中；逐条核过
  `ShField`（content 是最后形参，尾随 lambda 安全）、`ShTopBar`（`actions` 不是最后形参，已具名）、
  `ShDropdownMenu` / `ShDropdownMenuItem` / `ShDropdownMenuSeparator`、`ShCheckbox`、
  `ShScrollArea`（content 是 `ColumnScope.()`）、`AppScaffold`（content 收 `PaddingValues`）、
  `ShInput` 的 `keyboardOptions` 透传，以及 `ReplaceRuleDao.findById/maxOrder/insert`、
  `Coroutine.onSuccess/onError` 的签名（`onFinally` **不带**结果参数，故改用 `onSuccess`）。
  删除面反查：`ActivityReplaceEditBinding` / `activity_replace_edit` / `R.menu.replace_edit` 均只剩
  KDoc 历史描述。**本批只做静态校验，未编译。**

  **待实机验证**：`TextFieldState.selection` 读光标位（全屏编辑去程要用）与
  `TextFieldBuffer.selection` 赋值（插字/撤销回写要用）是否都能编译通过——这两处是本批唯一
  没有仓内先例的 API；键盘工具栏浮起时内容根的内边距是否正好让出「输入法 + 工具栏」高度
  （挂点从 `binding.root` 换成了 `android.R.id.content`）；工具栏「撤销/重做」连点是否停在
  首尾、与输入法自带的撤销是否打架；全屏编辑回来光标是否落在旧位置；把超时框填成非数字再保存
  是否退回 3000。

- 订阅源编辑页整页迁移（2026-11-13，compose 第 41 批）：
  `RssSourceEditActivity` 913 → 346 行换 `BaseComposeActivity`，`RssSourceEditViewModel`
  159 → 450 行重写为 `StateFlow<RssSourceEditUiState>` + 一次性事件 `SharedFlow`；
  新增 `RssSourceEditUiState`(168) 与 `RssSourceEditScreen`(650)；
  通用件 `ComposeEditTarget` 170 → 181 行（补 `clearFocus()`）。
  删 `RssSourceEditAdapter.kt`(249)、`activity_rss_source_edit.xml`(126)、
  `item_source_edit_check_box.xml`(21)，lint 基线删 2 条 `ObsoleteSdkInt`。

  **选页与批次划分**：上一轮调研曾建议分三阶段推进，读完全部 913 行后改为**单批整页做**。
  913 行里约 500 行是 RecyclerView 机械代码（`swapEditEntities` 按长度差发三种 notify、
  `scrollToFieldAndUpdate` 双层 post 加位置失效校验、`itemAnimator = null` 规避
  「Scrapped or attached views may not be recycled」、`SpanSizeLookup` 把复选框排成半宽），
  Compose 版整体消失，真正要迁的只有三块：`upSourceView`(100 行字段定义)、
  `getRssSource`(130 行映射含 `ruleComplete` 补全)、菜单 18 项。
  阶段拆分会制造「换了宿主但菜单点了没反应」这种不可验收的中间态，与按批编译验收的闭环冲突。

  **只删本页专属资源**：`menu/source_edit.xml`、`item_source_edit.xml`、`EditEntity.kt`
  当时还被 `BookSourceEditActivity` / `BookSourceEditAdapter` 使用，一律保留。
  另需更正本批当时的资源归属判断：`@array/rss_type` / `@array/layout_type` 的真实消费方
  是 Compose 本页（`RssSourceEditScreen`）而不是书源编辑页，书源编辑页用的是
  `@array/book_type`（另被 `BookInfoEditScreen` 使用）。这批共用资源已在第 42 批
  随书源编辑页整页迁移后一并删除。`menu_view_cookie` 在
  `source_edit.xml` 里根本没有定义（只在 `rss_read.xml` / `web_view.xml` 有），
  旧版那个 `onCompatOptionsItemSelected` 分支是永远点不到的死代码，不迁；
  `menu_used_api` / `menu_search` 同样没有对应处理分支，也不迁。

  **必须记住的四点**：

  1. **36 个 `TextFieldState` 必须跨 Tab 存活**。在 Screen 顶层用
     `remember(state.loaded) { RssEditField.entries.associateWith { TextFieldState(...) } }`
     建一份全量 map，而不是每个 item 里 `rememberTextFieldState`——Tab 切换会销毁 item 组合，
     state、光标、撤销历史会全丢。`TextFieldState(String)` 是公开构造（Foundation 1.12.1
     源码确认，带 `@RememberInComposition`，放在 `remember` 里合规）；
     `remember(state.loaded)` 让加载完成时按真值重建，文本真源仍是 `UiState.values`，
     外部覆盖（粘贴 / JSON 编辑）由 `ShInput` 的回写 effect 同步。
  2. **加载完成前不挂撤销历史**。`watch` 的 `LaunchedEffect` 要带 `state.loaded` 守卫：
     否则空串成为基线，加载后第一次撤销会把字段清空。
  3. **`stringResource` 不能进 `map` / `forEachIndexed` 这类非 composable 的 inline lambda**。
     Tab 文案在顶层逐个取值后 `listOf`，下拉选项用普通 `for (index in array.indices)`
     而不是 `forEachIndexed`（第 39 批已有同类踩点）。
  4. **保存成功后不要重走 `finish()` 的判脏**。`SavePurpose.Finish` 直接 `reallyFinish()`：
     开着「规则自动补全」时，重新解析表单会二次跑 `RuleComplete.autoComplete`，
     可能与刚落库的实体不等，反而弹出「未保存」确认。

  **状态与事件分层**：表单文本、六个顶部开关/下拉、Tab、定位请求、声明式弹窗
  （`ExitConfirm` / `OverwriteConfirm`）都在 `uiState`；「保存完成」「变量弹窗数据就绪」
  属于一次性事件，走 `MutableSharedFlow<RssEditEvent>`，宿主用 `lifecycleScope` 收集后
  分派 `setResult+finish` / 跳调试页 / 跳登录页 / `prepareVariable`。四个保存入口统一过
  `requestSave(purpose)` 闸门（改地址且命中另一条源时先弹覆盖警告），
  `pendingSaveCount` 防止保存协程写到一半被 `finish()` 取消。

  **组件口径**：四组 Tab 用 `ShLineTabs(scrollable = true)`（第 4 项是字面量 "WEB_VIEW"）；
  字段列表用 `LazyColumn` + `items(key = { it.name })`；36 个字段统一 `ShField` + `ShInput`，
  四个 WebView 开关走 `ShCheckbox` + 整行 `clickable`；两个下拉用
  `ShSelect` + `ShDropdownMenuRadioItem`；顶栏三个常驻图标（全屏编辑 / 调试 / 保存）
  - 溢出菜单 14 项；27 个回调打包进 `RssEditActions`，Screen 形参仍只有 4 个。
    `ShDropdownMenuItem` 不会自己关菜单（Checkbox / Radio 项会），普通项都手动闭。

  **超长字段**：>1000 字符的字段不渲染 `ShInput`，只显示 `safeTake(1000)` 的只读预览
  （旧 Adapter 的 `isPreview` 语义），点整行进全屏编辑；全文始终留在 `values` 与
  `TextFieldState` 里，回写走 `ComposeEditTarget.setText`。这样 Compose 不会对整篇规则做排版。

  **与旧版的有意差别**：`finish()` 的守卫与未保存确认从 View `alert` 换成声明式
  `ShDialog`；全屏编辑回程按去程记下的 `editingField` / 回传的 `fieldKey` 写回并
  `locate()` 切 Tab + 滚动（旧版靠双层 post + `findViewHolderForAdapterPosition`）；
  工具栏 `sendText` 那套 `getLocationOnScreen` + `smoothScrollBy` 光标跟随删除——
  `ShInput` 的 `TextFieldState` 重载内置光标跟随滚动；键盘避让只喂 `insets.imeHeight`，
  导航栏内边距交给列表的 `navigationBarBottomInset`，避免与 `KeyboardToolPop` 叠加。

  **静态校验**：五个 Kotlin 文件括号净值全 0、全 LF、无未使用 import（`getValue` /
  `setValue` 是 `by` 委托误报）、`git diff --check` 干净；`lint-baseline.xml` 可解析
  （`0 22`，只删两条）；36 个字段文案键与 38 个页面文案键 EN / 简中双侧命中
  （`edit_json` 为既有简中缺译，未新增资源）；删除面反查 `activity_rss_source_edit` /
  `item_source_edit_check_box` / `RssSourceEditAdapter` 均无残留引用。
  逐条核过 `TextFieldState` 构造、`ShSelect` / `ShLineTabs` / `ShDropdownMenuRadioItem` /
  `ShDialog` + `ShDialogActions` / `ShField` 签名、`Coroutine.onSuccess/onError/onFinally`
  （`onFinally` 不带结果参数）、`RuleComplete.autoComplete`、`BaseSource.setVariable/getVariable`、
  `HandleFileContract.FILE`、`AppCompatActivity.showDialogFragment` 两个重载、
  `QrCodeResult.launch()` 无参调用先例。**本批只做静态校验，未编译。**

  **待实机验证**：Compose 1.12.1 已内置 `TextUndoManager`（在 Foundation 源码里发现），
  与 `ComposeEditTarget` 自写快照是两条独立通道，需确认输入法自带 Ctrl+Z 与工具栏撤销不打架——
  若内置历史可用，后两页可评估替换；四 Tab 来回切后撤销历史与文本是否保住；
  JSON 编辑/粘贴覆盖整份表单时未渲染 Tab 的 state 回写是否在切过去那一帧同步；
  `ShDropdownMenu` 14 项在窄屏上是否完整可滚；覆盖警告与退出确认的按钮顺序。

## 第 42 批：书源编辑页（2026-11-13）

**选页理由**：与第 41 批 `RssSourceEditActivity` 同构（Tab + `EditEntity` + Adapter +
`KeyboardToolPop` + `CodeEditLauncher` + `pendingSaveCount` + 覆盖警告），第 40/41 批定死的
`ComposeEditTarget` / StateFlow + SharedFlow / 声明式弹窗范式可整套复用。迁完后键盘工具栏族
只剩 `CodeEditActivity`，这一族共用的 View 资源也能一次清干净。

| 文件                         | 变化                                                                                                                                                                                                           |
| ---------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `BookSourceEditActivity.kt`  | 1250 → 390，换 `BaseComposeActivity`，只剩平台交互                                                                                                                                                             |
| `BookSourceEditViewModel.kt` | 206 → 621，改 `StateFlow` + 一次性事件 `SharedFlow`                                                                                                                                                            |
| `BookSourceEditUiState.kt`   | 新增 211（66 字段枚举 / 6 Tab / 6 开关 / 弹窗 / 事件）                                                                                                                                                         |
| `BookSourceEditScreen.kt`    | 新增 666                                                                                                                                                                                                       |
| 删除                         | `BookSourceEditAdapter.kt`(290)、`EditEntity.kt`(30)、`NoChildScrollLinearLayoutManager.kt`(25)、`activity_book_source_edit.xml`(137)、`item_source_edit.xml`(15)、`menu/source_edit.xml`(100)、lint 基线 2 条 |

剩余量 18 个 / 14798 行 → **17 个 / 13548 行**。

**三个必须记住的点**

1. **66 个 `fieldKey` 在六个板块间存在重复**（`name` / `bookList` / `bookUrl` / `intro` /
   `kind` / `author` / `wordCount` / `lastChapter` / `coverUrl`）。第 41 批的 `byKey(key)`
   在这里不够用，改成 `byKey(key, tab)`：全屏编辑回程同时回传 `tabKey` + `fieldKey`，
   按板块先过滤再匹配，否则会把正文写进搜索规则的同名字段。枚举项名带板块前缀，
   保证 `ComposeEditTarget` 的 key 唯一。
2. **`ruleComplete` 补全是逐字段、按 type 区分、且有顺序依赖**：`bookList` / `init` /
   `chapterList` 必须先落，后面几条以它为 `preRule` 喂给 `RuleComplete.autoComplete`；
   图片用 `type = 3`、链接用 `type = 2`。旧版靠 `EditEntity` 在 ArrayList 里的顺序隐式
   保证，Compose 版按固定书写顺序显式保证，五个规则对象每次重新构造后整体覆盖回实体。
3. **菜单 18 项全有分支，没有死代码**（与第 41 批不同）。保存入口也因此有 6 个
   （Finish / Debug / Login / Search / UsedApi / Variable），全部过 `requestSave()` 闸门。
   `setResult` 要带 `Intent.putExtra("origin", bookSourceUrl)`，与书源列表 / 详情页的
   刷新契约相关，不能像 RSS 版那样只 `setResult(RESULT_OK)`。

**两处旧逻辑容易漏迁**：勾选「下一页懒加载」时若「正文下一页规则」为空要提示并撤回勾选
（Compose 侧复选框由 state 驱动，不改 state 即自动回弹，不用反向操作控件，`ToastContext`
三项调试标签一并保留）；`onNewIntent` 复用实例时按 `tabKey` + `fieldKey` 重新定位，不重建表单。

**与旧版有意差别**：`viewTreeObserver.addOnGlobalFocusChangeListener` 里
`postDelayed { sendText("") }` 那段不迁——旧版用它触发工具栏按键刷新与光标滚动跟随，
Compose 侧 `helpActions()` 每次工具栏弹出时实时读 `editTarget.activeKey`，
`ShInput` 的 `TextFieldState` 重载内置光标跟随。`NoChildScrollLinearLayoutManager`
（限制行数时禁止子 View 自己滚）也由 `editMaxLines()` 取代。

**删除面按消费方反查**：`EditEntity` 只剩 Adapter 一处真实 import，
`item_source_edit.xml` 只在旧布局的 `tools:listitem` 里，`menu/source_edit.xml` 零代码引用
（菜单 id 在别的菜单 XML 里各自重复定义，删掉不影响）。`@array/book_type` 被
`BookInfoEditScreen` 使用、`@array/rss_type` / `@array/layout_type` 被
`RssSourceEditScreen` 使用，一律保留。

**静态校验**：四文件括号净值 0、全 LF、无未使用 import（`getValue` / `setValue` 是
`by` 委托误报）、`git diff --check` 干净、lint 基线 `0 22` 且 XML 可解析、
约 90 个 `R.string` 键 EN/简中双侧命中（`edit_json` 是既有简中缺译，不动）、
全仓无参 `.launch()` 的 import 规则复查零遗漏、删除面零残留引用。另按前三批的教训跑了
「旧 Activity import 表 → 新版」逐条对照，确认 `BookSourceType` / 五个规则类 /
`fromJsonObject` 已迁进 ViewModel，`ToastContext` 三项由懒加载校验带回来，
其余缺失项都是 View 时代专有。用户随后编译通过，本批代码与文档已分两笔提交。

**待实机验证**：`ShDropdownMenu` 15 项在窄屏上是否完整可滚；六 Tab 来回切后撤销历史与
文本是否保住；全屏编辑在「搜索 → 正文」跨板块回程是否仍落到正确字段；超长预览字段
点击后回来是否同步到未渲染 Tab 的 state；六个保存入口的 `RESULT_OK + origin` 是否都送达
调用方；`onNewIntent` 复用定位。

## 第 43 批：代码编辑页（2026-11-13）

**选页理由**：最后一个共用 `KeyboardToolPop` 的页面，迁完这一族收口。它与第 40~42 批不是同一类迁移：正文控件是第三方 Sora Editor，语法高亮、搜索替换、TextMate 语言、撤销栈全绑在 `CodeEditor` 这个 View 实例上，Compose 没有等价物，不能像前几批那样把文本搬进 `TextFieldState`。

| 文件                   | 变化                                                                                                   |
| ---------------------- | ------------------------------------------------------------------------------------------------------ |
| `CodeEditActivity.kt`  | 970 → 449，换 `BaseComposeActivity`，只剩编辑器装配、搜索会话、平台弹窗、保存回传                      |
| `CodeEditViewModel.kt` | 273 → 380，改 `StateFlow` + 一次性事件，格式化不再接 `CodeEditor`                                      |
| `CodeEditUiState.kt`   | 新增 216（状态 / 四组声明式弹窗 / 动作集合 / 字段目录）                                                |
| `CodeEditScreen.kt`    | 新增 562（顶栏 13 项菜单、搜索替换面板、四组弹窗、`AndroidView` 挂编辑器）                             |
| `ShInput.kt`           | 加可选 `focusRequester`，既有调用零改动                                                                |
| `RuleSearchDialog.kt`  | 3 个 `private` 取值函数改 `internal`，供 ViewModel 复用                                                |
| 删除                   | `activity_code_edit.xml`(197)、两个菜单 XML(70/12，后者本来就是 unused)、颜色选择器(4)、lint 基线 2 条 |
| 文案                   | 6 个新键 × EN / 简中（默认语法、选择字段、四项教程）                                                   |

剩余量 17 个 / 13548 行 → **16 个 / 12578 行**。

**三个必须记住的点**

1. **文本真源留在 View**。`editor` 是 Activity 的稳定容器字段，`AndroidView(factory = { editor })` 把它挂进组合；`CodeEditor(Context)` 构造用 `javap` 在 0.24.4 的 api jar 里核对过（四个构造里确实有单 `Context` 那个）。ViewModel 不持 View：`uiState` 只装画得出来的状态，格式化结果、切换字段、语法变更走 `SharedFlow` 事件送回宿主写编辑器。`loaded` 翻转后由组合里的 `LaunchedEffect` 一次性装配正文（字号 / 语言 / 换行 / 不可见字符 / 光标 360ms 延时定位）。
2. **键盘工具栏要认得搜索框**。旧版 `sendText` 靠 `findFocus() as? TextInputEditText` 分流：搜到框就插框里，否则插编辑器。Compose 侧搜索面板两个输入框用 `ComposeEditTarget<CodeEditInputField>` 登记焦点与撤销历史；关闭面板、收起替换行时显式 `clearFocus()`，否则输入框离场不派发失焦，工具栏会把字写进一个已经看不见的 state。焦点请求单独给 `ShInput` 开了 `focusRequester` 参数——它的 `modifier` 落在外层 Box，够不到内部 `BasicTextField`。
3. **字段表不再抄一遍**。旧版在 Activity 里维护 120 行硬编码中文 map + 两级 `selector`；现在直接投影第 41、42 批的 `RssEditField` / `BookEditField` 枚举（带 `@StringRes`），板块 chip + 字段列表合成一个弹窗。`RuleSearchDialog` 的 `getFieldValue` 提为 `internal` 让 ViewModel 复用，避免两处对 `ruleXxx` 子对象的解析漂移；顺带修掉旧 selector 里 `ruleNextArticles` 这种实体上根本不存在的 key。

**与旧版有意差别**：退出确认的按钮语义反了——旧版 `positiveButton(yes)` 什么都不做、`negativeButton(no)` 才「不保存并退出」；Compose 侧 confirm（yes）直接不保存退出，cancel 继续编辑。两级 selector 合并成一个面板，不再有「取消字段选择弹回板块列表」。只读预览（`cacheKey` 分支）隐藏顶栏保存按钮，与其它页口径一致。

**静态校验**：五文件括号净值 0、全 LF、旧 import 表逐条对照（17 项 View 时代专有已删，新增 7 项 Compose 必需）、33 个 `R.string` 键 EN/简中双侧命中、6 个新键两侧各一份、`git diff --check` 干净、lint 基线删 2 条后 XML 可解析、删除面（布局 id / 菜单 / 颜色选择器）零残留、prettier 两遍哈希一致。用户随后编译通过，本批代码与文档已分两笔提交。

**待实机验证**：`CodeEditor(Context)` 在真机上是否和 XML inflate 出来的行为一致（尤其 `colorScheme` / `editable` / 输入法）；`AndroidView` 在重组、旋转后是否仍复用同一个实例；搜索面板弹出时自动聚焦查找框是否稳定唤起键盘；键盘工具栏在「搜索框 / 编辑器」之间切换焦点后的插字与撤销；四态保存回传（未改动 / 菜单保存 / 不保存退出 / 切换字段后保存）的 `fieldKey` + `tabKey` + `cursorPosition`；切换规则弹窗在窄屏上的滚动。

## 第 44 批：导入书籍三页（2026-11-14）

**选页理由**：`BaseImportBookActivity` 是最后一个还在 inflate XML 的 View 基类，两个子类页共用同一份布局、搜索框、路径行、多选操作栏与压缩包开读逻辑；整族一起迁才能把 View 版 `SelectActionBar`、`view_select_action_bar.xml` 与三份菜单一次性收掉。

| 文件                                                | 变化                                                                                                        |
| --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| `BaseImportBookActivity.kt`                         | 160 → 145，换 `BaseComposeActivity`，只剩目录授权、storageHelp、压缩包枚举 / 导入 / 开读、事件收集          |
| `ImportBookActivity.kt`                             | 330 → 229，只剩目录栈、存储权限、扫描、文件名 JS                                                            |
| `RemoteBookActivity.kt`                             | 259 → 162，只剩 WebDav 目录栈、服务器弹窗、帮助 / 日志、长按重加                                            |
| `ImportBookViewModel.kt` / `RemoteBookViewModel.kt` | 180 → 187 / 173 → 193，去掉 `callbackFlow + DataCallback`，改 `StateFlow` 投影行 + 一次性事件               |
| 新增                                                | `ImportBookUiState.kt`(120)、`BaseImportBookViewModel.kt`(124)、`ImportBookScreen.kt`(606)                  |
| 删除                                                | 两个 Adapter、三份布局（含 `view_select_action_bar.xml`）、三份菜单、View 版 `ui/widget/SelectActionBar.kt` |
| 文案                                                | 12 个新键 × EN / 简中（原 ViewModel 硬编码中文、文件名 JS 提示、升序、重新加入书架）                        |
| lint                                                | 删 `item_import_book.xml` 的 1 条 Overdraw 基线                                                             |

剩余量 16 个 / 12578 行 → **13 个 / 11829 行**。

**三个必须记住的点**

1. **两页一份骨架，不复制 Screen**：`ImportBookUiState` 放列表 / 搜索 / 路径 / 多选计数 / 加载态 / 六类弹窗，`ImportBookActions` 收齐回调；顶栏菜单只按 `origin` 分支。宿主基类 `final override ComposeContent()` 统一组合与事件收集，子类只实现 `buildActions()`，Composable 签名不出现 Activity。
2. **实体不进列表行模型**：`ImportBookRow` 只带画得出来的字段和稳定 `key`（本地 uri、远程 path），`FileDoc` / `RemoteBook` 留在各自 ViewModel 的 `rawBooks`，导入、删除、开读按 key 回查；选中集合由基类 VM 维护，列表重发时 `intersect(selectable)` 自动剔除已删 / 已加入书架的 key（第 30 批 `RssSourceRow` 的教训）。
3. **平台动作仍在宿主**：`HandleFileContract` 目录授权、`storageHelp.md` 读取、`ArchiveUtils` / `LocalBook` / DAO 开读、Fragment 弹窗与 `showHelp` 都不进 VM；VM 只能用 `SharedFlow<ImportBookEvent>` 发 toast / 重新授权。旧版 `permissionDenialLiveData` 与 `suspendCancellableCoroutine + alert` 一起退场。

**与旧版有意差别**：远程排序菜单多一个「升序」勾选项（旧版只能连点同一项反转）；压缩包内多本书的选择从命令式 `selector` 改为可滚动 `ShScrollArea + ShRadioGroup`（`ShChoiceDialog` 内部是不可滚 `Column`，书目多会被面板裁掉）；本地取消「保存位置」说明后停在空态、由顶栏「选文件夹」自行发起（旧版取消后仍会 `initData()` 并立刻再弹一次目录选择），远程取消则退出，与旧版一致。

**静态校验**：八文件括号净值 0、全 LF、`git diff --check` 干净、import 使用零遗漏并逐条对照旧 import 表（补回 `io.legado.app.utils.launch` 无参扩展，漏了 `selectFolder.launch()` 会编译不过）、47 个 `R.string` 键 EN / 简中双侧命中、12 个新键两侧各一份、`ShRadioGroup` / `PaddingValues` 签名核对、删除面（binding / 布局 / 菜单 id / Adapter / View 操作栏）零残留、lint 基线 XML 可解析。停在待编译，编译通过后按「代码 / 文档」两笔提交。

**待实机验证**：首次进入选保存目录 → 取消 / 授权成功 / 授权后重新进页三条路径；本地扫描大目录时边扫边出的增量列表与排序切换；远程 WebDav 目录栈返回键（Compose `BackHandler`）、刷新与服务器配置弹窗关闭后的重新初始化；压缩包多书选择面板在长列表下的滚动；远程长按重加书架、下载后再开读；`SecurityException` 触发的重新目录授权。

## 6. 迁移风险台账：View 逻辑-UI 耦合

口径：`getPref`/`putPref`/`AppConfig`、`Dao`/`appDb`、`launch`/`viewModelScope`/`flow`
三类出现次数，2026-11-07 按源码实测重排。目的是定位**逻辑与 UI 焊死在一起**、
Compose 化前必须先抽逻辑的 View 文件。

**A. 深度耦合（未迁移，需先抽逻辑）**

| 文件                      | 行数 | 偏好/DAO/协程 | 内嵌逻辑                                                                                                            |
| ------------------------- | ---- | ------------- | ------------------------------------------------------------------------------------------------------------------- |
| `ReadBookActivity`        | 2801 | 29 / 16 / 38  | 章节与内容加载、TTS 朗读同步、菜单与朗读面板动作路由、按键翻页滚轮、图片样式、分享笔记、备份                        |
| `BlockRuleConfigDialog`   | 1875 | 6 / 14 / 15   | **UI 已是 Compose**（第 30 批已归一到 `BaseComposeDialogFragment`，窗口即面板窗口）；规则增删改与导入导出仍在文件内 |
| `BaseContentSearchDialog` | 1090 | —             | **UI 已是 Compose**（第 27 批），6 个薄壳子类共用；检索/历史状态留在基类，子类只供数据与导航                        |
| `BookSourceEditActivity`  | 1247 | 3 / 5 / 8     | 书源解析与校验                                                                                                      |
| `ReadMangaActivity`       | 1012 | 53 / 4 / 9    | 偏好直连最密：翻页、排版、阅读模式全走 `AppConfig`                                                                  |
| `SearchActivity`          | 880  | 22 / 7 / 14   | 三路 DAO flow + `BlockRuleStore` 过滤；UI 仍是 View（自绘 `TitleBar` + 3 个 RecyclerView）                          |
| `CacheActivity`           | 717  | 26 / 10 / 19  | 缓存队列与协程取数                                                                                                  |
| `ReadAloudActivity`       | 611  | 18 / 6 / 4    | 朗读参数与 TTS 引擎联动；页面 52 个布局控件，是全仓最「View 化」的页                                                |

**B. UI 已 Compose、业务逻辑仍在宿主（按耦合强度排序）**

- `BookSourceActivity`（639，DAO 12 / 协程 22）、`RssSourceActivity`（430，DAO 10 / 协程 18）、
  `ReplaceRuleActivity`（349，DAO 10 / 协程 19）、`DictRuleActivity`（243，DAO 6 / 协程 14）：
  Screen 已 Compose，列表增删改与取数仍留在 Activity。
- `BookInfoActivity`（1060，偏好 5 / DAO 5 / 协程 17）：页面已迁完，宿主仍持 5 个弹窗回调与 17 处协程。
- `MoreConfigDialog`（570，偏好 20）、`SpeakEngineDialog`（614，协程 13）、
  `MangaQuickSettingDialog`（214，偏好 20）：Compose 弹窗，但偏好读写直接写在 content 里。
- 已退场：`ExploreFragment`、`RssFragment` 随主容器迁移删除；`BubbleManageActivity` 已改
  `BaseComposeActivity`（604 行），不再属此类。

**已迁完、从台账移出**：`MainActivity`（`ComposeView + HorizontalPager` + Haze 底栏）、
`BookInfoActivity`（页面层，见 `书籍信息页UI评审与优化方案.md` §7）、`TocActivity`（见
`目录页Compose化计划.md`）。三者仅剩弹窗与回调收尾，不再按「View 页」计工作量。

**C. 配置类 Fragment（已全部迁移完毕）**

- 六个配置子页**全部**迁出为独立 Compose 页（`BaseComposeActivity` + 自包含 Screen，
  无 Fragment）：`PreciseManageActivity`、`WelcomeConfigActivity`、`CoverConfigActivity`、
  `ThemeConfigActivity`、`OtherConfigActivity`、`BackupConfigActivity`。实测六者均为
  26~28 行的薄宿主，逻辑落在各自的 `*Screen`。
- 旧宿主 `ConfigActivity`（Fragment 容器 + `configTag` 分发）与 `ConfigTag`、
  `activity_config.xml` 随之删除（现仅剩 `BackupConfigActivity` 的 KDoc 提及）；
  `ConfigViewModel` 保留（备份页仍用它的 `upWebDavConfig`）。

**D. 自绘 View 渲染与数据加工混合**

- `ContentTextView`(1397)、`ReadView`(1066)、`PhotoView`(1281)、`CoverImageView`(564)。
  四者都是 Canvas/触摸与数据加工写在同一类里，迁移前需要先切出测量、绘制、手势三层；
  `ReadView` 同时是 `ReadBookActivity` 与 `BaseReadBookActivity` 的渲染核心，
  与 A 类里的 `ReadBookActivity` 属同一专案。

**共同耦合模式**：DB/偏好直连、协程取数、业务规则（过滤/排序/解析）、生命周期状态全塞在
Activity/Fragment/Dialog/View，缺可复用中间层。
**处置原则**：这批文件**先抽逻辑到 ViewModel/Repository/纯函数，再迁 UI**。
`ReadBookActivity`（连同 D 类的 `ReadView`/`ContentTextView`）体量与耦合均超纲，仍待单独立项；
`MainActivity` 已于 2026-10-28 立项并迁完（见 [MainActivity Compose化计划.md](MainActivity%20Compose化计划.md)）。

## 7. 参考

- 现行主题、组件与迁移规范：`docs/project-rules/compose/material3.md`
- 迁移三阶段 / Review 清单：`docs/project-rules/compose/migration-review.md`
- 主题与样式：`docs/project-rules/compose/theme-styles.md`
- 结构 / 命名 / API 契约：`docs/project-rules/compose/structure.md`

## 第 45 批：缓存 / 下载 / 导出页（2026-11-14）

**选页理由**：`CacheActivity` 是剩余页里最独立的一个非阅读核心页——没有第三方 View、不依赖阅读页状态机，却把「菜单勾选态手改、列表位置当导出目标、缓存统计三处状态、命令式自定义导出表单」这几类旧写法全占了。迁完能一次收掉 1 个 Adapter、3 份布局、2 份菜单与 2 条 lint 基线。

| 文件                | 变化                                                                                                                                                                        |
| ------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `CacheActivity.kt`  | 717 → 392，换 `BaseComposeActivity`，只剩目录授权、导出服务、缓存文件清理、事件总线与 Room 流订阅                                                                           |
| `CacheViewModel.kt` | 199 → 323，去掉 `upAdapterLiveData`，改 `StateFlow<CacheUiState>` 单一真源；缓存扫描与视频书重算逻辑原样保留                                                                |
| 新增                | `CacheUiState.kt`(137)、`CacheScreen.kt`(675)                                                                                                                               |
| 删除                | `CacheAdapter.kt`(167)、`activity_cache_book.xml`、`item_download.xml`、`dialog_select_section_export.xml`、`book_cache.xml`、`book_cache_download.xml`                     |
| 保留                | `dialog_edit_text.xml` —— 还有 `RssSourceActivity` / `BookSourceActivity` / `ReplaceRuleActivity` / `BaseReadBookActivity` / `ExportResultHandler` 五个活消费方，不能跟着删 |
| 文案                | 新增 `export_file_name_tip` × EN / 简中（旧版弹窗里硬编码的 `Variable: name, author.`）                                                                                     |
| lint                | 删 `CacheAdapter.kt` 的两条 `SetTextI18n` 基线                                                                                                                              |

剩余量 13 个 / 11829 行 → **12 个 / 11112 行**。

**四个必须记住的点**

1. **导出目标换成稳定 key**：旧版把列表 `position` 塞进 `HandleFileContract.requestCode`（`-10` 全部、`-1` 只设目录、`>=0` 单本），搜索过滤后位置会错位，回调回来导错书。新版宿主用 `ExportTarget` 三态 + `bookUrl` 回查实体，「导出目录」菜单仍只保存路径不触发导出，与旧版一致。
2. **菜单状态不再手改 `MenuItem`**：旧版 `onMenuOpened` 逐项 `isChecked = AppConfig.xxx`、拼 `title`，`onPrepareOptionsMenu` 再刷一次。新版 6 个开关与 3 处摘要全在 `CacheMenuState`，点完写回 `AppConfig` 再 `refreshMenu()`；`ShDropdownMenu` 自带纵向滚动，17 项菜单不用拆二级页。
3. **进程内可变 Map 要取快照**：`CacheBook.cacheBookMap` / `CacheBook.isRun` / `ExportBookService.exportProgress` / `exportMsg` 都不是 Flow，靠 `EventBus.UP_DOWNLOAD*` / `EXPORT_BOOK` / `SAVE_CONTENT` 触发 `refreshExternalState()` → `publish()` 重发行。ViewModel 不持 Lifecycle，Room 流仍由宿主用 `flowWithLifecycleAndDatabaseChange(lifecycle, ...)` 订阅后喂给 `setBooks()`。
4. **`execute` 默认跑在 IO**：`BaseViewModel.execute` 的 `context` 是 `Dispatchers.IO`。缓存统计写回 `cacheChapters` / `cacheSizes` 与紧随其后的 `publish()` 必须一起放进 `withContext(Dispatchers.Main)`，否则和主线程读这两个 HashMap 竞态。

**与旧版有意差别**：顶栏内嵌 `SearchView` 改为独立一行 `AppSearchBar`；空列表补 `ShEmpty`（旧版只有一片空白）；自定义导出从 `SmoothCheckBox` + 三个 `TextInputLayout` 的监听器互锁改为 `ShScrollArea + ShRadioGroup + ShInput` 单一表单，JS 文件名预览保留；并发率 / 章节范围校验失败时只 toast、不关弹窗，输入原文留在 Screen 本地 `remember`（`onConfirm` 不自动收口）；字符集输入框的 `setFilterValues(charsets)` 自动补全没搬——`ShInput` 没有这个能力，属于纯输入辅助，不影响保存值。

**静态校验**：四文件括号净值 0、全 LF、`git diff --check` 干净、import 使用零遗漏并逐条对照旧 import 表（补回 `contains` / `cnCompare` / `ConvertUtils` 的准确包路径）、`CacheActions` 19 个回调与宿主构造一一对应、`AppBookCover` / `ShRadioGroup` / `ShScrollArea` / `ShDropdownMenuCheckboxItem` / `ShIconButton.onLongClick` 签名核对、48 个 `R.string` 键 EN / 简中双侧命中、新键两侧各一份、删除面（binding / 布局 / 菜单 id / Adapter）零残留（KDoc 里的历史文件名除外）、`strings.xml` / `lint-baseline.xml` XML 可解析。停在待编译，编译通过后按「代码 / 文档」两笔提交。

**待实机验证**：首次选导出目录 → 取消 / 授权成功 / 授权后单本导出与全部导出；开关菜单在旋转与重进页后的勾选态；长按批量下载按钮的两个范围项与确认弹窗；下载中行内停止 / 继续图标随事件刷新；导出进度条与消息；EPUB 自定义导出的章节范围校验、JS 文件名预览与失败不关窗；分组切换后 Flow 重启与搜索清空；视频书缓存随下载事件重算。

## 第 46 批：内置浏览器页 + 图片裁剪页（2026-11-14）

**选页理由**：这两页都不是「列表 / 表单」型，而是把没有 Compose 等价物的 View 当作正文：
`WebViewActivity` 的正文是 `WebViewPool` 复用的 WebView（外加网页全屏视频 View），
`ImageCropActivity` 的正文是 `PhotoView` + `ImageCropOverlayView`（裁剪框尺寸通过
`FrameLayout.LayoutParams` 直接决定图片 View 的宽高与偏移）。第 43 批代码编辑页已经定下
「长命 View 用稳定容器字段 + `AndroidView(factory = { container })`」的口径，本批把它复用到
第二、第三例，顺带收掉两页里全部命令式菜单、系统 `AlertDialog` / `selector` / Snackbar。

| 文件                   | 变化                                                                                                                                                                                                                  |
| ---------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `WebViewActivity.kt`   | 660 → 641，换 `BaseComposeActivity`；`WebViewPool` / `WebChromeClient` / `WebViewClient` / JS 接口 / 文件选择 / 图片保存 / 源验证逻辑原样保留                                                                         |
| 新增                   | `WebUiState.kt`(69)、`WebScreen.kt`(281)                                                                                                                                                                              |
| `ImageCropActivity.kt` | 288 → 317，换 `BaseComposeActivity`；位图解码、裁剪矩阵、JPEG 写盘原样保留                                                                                                                                            |
| 新增                   | `ImageCropUiState.kt`(17)、`ImageCropScreen.kt`(92)                                                                                                                                                                   |
| 删除                   | `activity_web_view.xml`、`activity_image_crop.xml`、`menu/web_view.xml`、`drawable/bg_image_crop_toolbar.xml`                                                                                                         |
| 保留                   | `RefreshProgressBar`（另有 6 个活消费方）、`ic_check` / `ic_search` / `ic_refresh_black_24dp` / `ic_baseline_close`（多处共用）                                                                                       |
| 文案                   | 新增 `web_url_null` × EN / 简中（旧版 `toastOnUi("url null")`）                                                                                                                                                       |
| lint                   | 删 `ImageCropActivity.kt` 的 5 条（`ObsoleteSdkInt` ×2 / `UseKtx` ×3）与 `activity_image_crop.xml` 的 1 条 `Overdraw`；代码侧同步改用 `toUri` / `createBitmap` / `Canvas.drawBitmap` 并去掉恒真的 `SDK_INT >= P` 分支 |

剩余量 12 个 / 11112 行 → **10 个 / 10164 行**。

**五个必须记住的点**

1. **内容区整体保留为稳定 View 容器**。两页都在宿主 `onActivityCreated` 里手工构造一个
   `FrameLayout` 根容器（浏览器页再叠 WebView 容器与全屏视频容器），传给 `AndroidView(factory = { root })`。
   网页全屏视频的 `addView` / `removeAllViews`、主容器 `INVISIBLE` / `VISIBLE`、裁剪框联动的
   `photoView.layoutParams` 全部留在宿主；Compose 不碰 WebView 的前进后退历史，也不重算裁剪矩阵。
   这与「只把内容层换 ComposeView」不同：容器由代码构造，XML 布局整份删掉。
2. **顶栏显隐是状态，不是 `supportActionBar`**。按钮全屏与网页全屏视频都只改
   `uiState.topBarVisible`，`toggleSystemBar` / `keepScreenOn` 这类平台动作仍留宿主。
   `AppScaffold` 的 `topBar` 为空时 content 自动占满，全屏视频容器铺满 content 即可盖住页面。
3. **六类旧弹窗一次声明式化**：页内查找（系统 `AlertDialog` + `EditText`）、删除源（`alert`）、
   非 http(s) 跳转与下载（`longSnackbar`）、长按图片（`selector`）、以及菜单 checkbox，全部收进
   `WebDialog` 密封接口 + `ShDialog` / `ShChoiceDialog`。查找输入框用 `ShInput(focusRequester = ...)`，
   原文留在 Screen 的 `remember`，确认才把文本送回宿主执行 JS 高亮。
4. **进程内静态开关照旧同步**：`WebViewActivity.sessionShowWebLog` 是 companion 里的
   `var`（跨实例共享），Compose 侧只读 `uiState.showWebLog`，勾选时写回静态变量再 `update`；
   `onConsoleMessage` 仍读静态变量，不要改成 ViewModel 局部状态。
5. **删菜单前逐个反查 id 定义者**：`menu_disable_source` / `menu_ok` / `menu_view_cookie` 在
   `book_read_source.xml` / `source_webview_login.xml` / `rss_read.xml` 里各有第二处 `@+id` 定义，
   且仍被阅读页、登录 Fragment 消费；只有 `web_view.xml` 独有的 7 个 id 随菜单一起消失，
   新代码不再引用任何 `R.id.menu_*`。

**与旧版有意差别**：十项 XML 菜单拆成顶栏三个常驻按钮 + 溢出菜单；进度条从 1dp
`RefreshProgressBar` 换成 4dp `ShProgress`（shadcn 口径）；页内查找的输入框换成 `ShInput`
并自动聚焦；裁剪页底栏不再写死 `#FF111111` / 白色，改为跟随页面色板（画布仍由 View 容器铺深色）；
裁剪位图输出改用 KTX `createBitmap(w, h)` 与 `Canvas.drawBitmap(bitmap, matrix, null)`，
去掉 `BitmapDrawable` 中转。

**静态校验**：六文件括号净值 0、全 LF、`git diff --check` 干净、import 使用零遗漏并逐条对照旧
import 表（16 + 6 项删除 / 7 + 10 项新增逐一确认）、18 个 `WebActions` 回调与宿主构造一一对应、
`ShDialog.subtitle` / `ShInput.focusRequester` / `ShProgress` / `ShChoiceDialog` /
`ShDropdownMenuCheckboxItem` 签名核对、全部 `R.string` 键 EN / 简中双侧命中、新键两侧各一份、
删除面（binding / 布局 / 菜单 id / drawable / View 弹窗）零残留（KDoc 里的历史名除外）、
`strings.xml` / `lint-baseline.xml` XML 可解析。停在待编译，编译通过后按「代码 / 文档」两笔提交。

**待实机验证**：WebView 首次加载与进度条到 100 后离场；返回键在前进历史 / 按钮全屏 /
网页全屏视频三种情形下的顺序；网页全屏视频进出后顶栏恢复与屏幕方向复位；页内查找的自动聚焦、
JS 高亮与匹配数提示；长按图片保存 / 另选目录与 `HandleFileContract` 的已存目录快捷项；
删除源确认弹窗、外部链接跳转确认、下载确认；源验证结果保存与 Cloudflare 挑战标记；
裁剪框随屏幕尺寸联动、缩放后确认写盘、失败后按钮恢复可点、深色状态栏与导航栏。

## 第 47 批：音频播放页（2026-11-14）

**选页理由**：本批原本瞄的是订阅分类页整族（`RssSortActivity` + `RssArticlesFragment` + 5 个
Adapter + 两个 ViewModel），摸底后发现有 5 种行样式、`SmartRefreshLayout` 上拉加载与屏蔽过滤，
整族 1500 行以上，不适合与「修编译 + 提交」挤在同一轮，改用单页 `AudioPlayActivity`。
它的价值在另一头：这是剩余页里唯一**整页固定深色**的页面（模糊封面做底），旧版把「标题 / 封面 /
自定义按钮列表 / 歌词」四份 `MutableLiveData` 分别绑到 XML 上，还有 `SliderPopup`（`PopupWindow` + 自绘
`SeekBar`）的定时与倍速两个实例，正好一次收掉「深色页 + 长命 View + Popup 浮层」三件事。

| 文件                    | 变化                                                                                                                                                                                                                                                                                       |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `AudioPlayActivity.kt`  | 457 → 470，换 `BaseComposeActivity`；`AudioPlay.register` / `AudioPlayService` / `CacheBook.start` / 换源回退 `SourceCallBack` / 目录跳转 / 跳过正文 / 日志 / 书源编辑原样保留                                                                                                             |
| `AudioPlayViewModel.kt` | 132 → 136，删四份 `MutableLiveData`（`titleData` / `coverData` / `customBtnListData`），改 `StateFlow<AudioPlayUiState>` 单一真源                                                                                                                                                          |
| 新增                    | `AudioPlayUiState.kt`(94)、`AudioPlayScreen.kt`(637)                                                                                                                                                                                                                                       |
| 删除                    | `SliderPopup.kt`(91)、`layout/activity_audio_play.xml`、`layout-land/activity_audio_play.xml`、`layout/popup_seek_bar.xml`、`menu/audio_play.xml`                                                                                                                                          |
| 保留                    | 14 个自绘图标仍走旧 drawable：`ic_play_24dp` / `ic_pause_24dp` / 4 个 `ic_play_mode_*`（经 `PlayMode.iconRes`）/ `ic_skip_previous` / `ic_skip_next` / `ic_speed_control` / `ic_chapter_list` / `ic_timer_black_24dp` / `ic_download` / `ic_custom` / `ic_exchange`，Compose 侧按取色 tint |
| 文案                    | 无新增键，24 个既有键（去重后）EN / 简中双侧命中                                                                                                                                                                                                                                           |
| lint                    | 删 `SliderPopup.kt` 的 `ObsoleteSdkInt` 与两份 `activity_audio_play.xml` 的 `Overdraw`，共 3 条基线                                                                                                                                                                                        |

剩余量 10 个 / 10164 行 → **9 个 / 9707 行**。

**六个必须记住的点**

1. **整页固定深色主题**：`AudioPlayScreen` 最外层是
   `LegadoTheme(colorTokens = remember { AppColorTokens.reedenDark() })`，不跟应用主题走。
   这页是按「模糊封面 + 56% 黑遮罩 + 白字 + 白底深图标播放键」设计的：浅色 tokens 的 `background`
   会把封面整片盖掉，`primary` / `onPrimary` 也正好反过来（红底白图标），与其余页面共用主题会两边都不成立。
   代价是状态栏图标要显式改：`onPostCreate` 里 `setLightStatusBar(false)`——`enableEdgeToEdge()` 会按
   日/夜间模式自动决定图标颜色，浅色模式下推出的深色图标落在深色封面上等于看不见，而这个调用必须晚于它。
2. **两份长命 View 走稳定容器**：`backgroundRoot`（`FrameLayout` + `ImageView` + 遮罩 View）与
   `lyricRoot`（`FrameLayout` + `LyricViewX`）都在宿主 `onActivityCreated` 里构造，`AndroidView(factory = { ... })`
   只负责挂载。封面模糊仍走 `BookCover.loadBlur`（Glide 变换链），`AppImage` 没有模糊管线；
   `LyricViewX` 的 `loadLyric` / `updateTime` / 字号 / 颜色 / 拖动开关全部留在宿主。
   显隐是两处协同：Compose 侧 `state.hasLyric` 决定是否给歌词区留 `weight`，View 侧 `gone()` / `visible()`
   决定内容本身，两者别只改一处（只改前者会留一片空白，只改后者会叠在封面上）。
3. **进度条不能被事件总线推着走**：`AUDIO_PROGRESS` 每秒推一次，手指拖动时下一帧的推送会把
   滑块位置弹回去。屏内用 `var dragging: Int?` 优先显示（`dragging ?: state.progress`），
   `onValueChangeFinished` 里才 `actions.onSeek` 并清空——等价于旧版 `SeekBar.onProgressChanged` 的
   `fromUser` 判据，但不需要再区分「程序设置」与「用户拖动」。定时 / 倍速浮层同理：拖动值只在
   本地 `remember(kind)` 里维护，松手一次提交。
4. **`PopupWindow` 换成同窗口 `Popup`**：`Popup` 传 `alignment = BottomCenter` 与
   `offset = IntOffset(0, -96.dp)`，`properties = PopupProperties(focusable = true)` 才有点外部关闭；
   `-96.dp` 是底栏高度，让浮层贴在进度行上方。旧版 `SliderPopup` 自己在 `PopupWindow` 里塞一个 `SeekBar`，现在内容是
   `ShSlider` + 一行读数，定时 `0f..180f`（`steps = 179`，1 分钟一档）、倍速 `0.5f..3f`
   （`steps = 24`，0.1 一档）。
5. **播放键用 `combinedClickable`**：`clickable` 没有 `onLongClick` 参数（只有 `Modifier.combinedClickable`
   有），函数上补 `@OptIn(ExperimentalFoundationApi::class)`；`.size()` 必须排在 `.clip()` 之前，
   否则阴影与圆形裁剪按内容尺寸算。加载中把图标换成同尺寸 `ShSpinner` 而不是叠一层圈。
6. **`super.finish()` 不写进 lambda**：退出有三态（直接退 / 已询问过直接退 / 弹「加入书架」），
   回调都在 lambda 里，而 Kotlin 不允许在 lambda 里调 `super`。抽 `private fun finishDirectly() = super.finish()`，
   另外两个入口（`finishWithoutPrompt()`、`removeFromBookshelf { ... }`）都走它；`exitPrompted`
   防重复弹窗，`addToShelfPrompt` 非空即弹窗。

**与旧版有意差别**：横竖屏不再靠 `layout` / `layout-land` 两套 XML，改为
`LocalConfiguration.current.orientation` 一个分支（竖屏封面在上 `weight 0.55f` + 歌词 `0.45f`，横屏 `Row` 左封面 200dp 右歌词）；
底栏控制键从「固定 46dp + `Spacer` 撑开」改成 `Row` 七格 `weight(1f)`（播放键 `1.2f`），窄屏不再挤压；
进度与滑块统一 `ShSlider`（旧版是 `SeekBar` + 自绘轨道）；定时 / 倍速从「拖动中每格都提交」
改成松手提交一次（拖动不再连锁重启播放器）；十项菜单收成顶栏三个常驻按钮
（自定义按钮 / 换源 / 缓存）+ 溢出菜单，checkbox 项改 `ShDropdownMenuCheckboxItem` 读 `uiState`；
封面从 `CircleImageView` 换成 `AppBookCover` + `border(2.dp, tokens.accent, CircleShape)`。

**静态校验**：四文件括号净值 0、全 LF、`git diff --check` 干净、import 使用零遗漏并逐条对照旧 import 表、
24 个 `AudioPlayActions` 回调与宿主构造一一对应、`ShSlider` / `ShSpinner` / `ShDialog` / `ShDialogActions` /
`ShDropdownMenuCheckboxItem` / `ShIconButton` / `ShIcon` / `AppBookCover` 签名核对、24 个不重复的 `R.string` 键
EN / 简中双侧命中、`LyricViewX` 构造与方法签名按 `LyricViewX-1.3.2-api.jar` 常量池核对、
删除面（`SliderPopup` / 两份布局 / `popup_seek_bar` / 菜单 id）零残留（`R.id.menu_custom_btn`
唯一残留属 `VideoPlayerActivity` 自有菜单）、`lint-baseline.xml` 可解析且 audio 相关引用归零。
停在待编译，编译通过后按「代码 / 文档」两笔提交。

**待实机验证**：定时 / 倍速浮层弹出位置、点外部关闭、松手才生效（拖动中播放速度不变）；
长按播放键停止、短按暂停/继续、加载中转圈；进度条拖动到底再松手的跳转与拖动中不被秒级事件弹回；
横屏封面与歌词左右分栏、竖屏上下分配；无歌词时歌词区不占位；退出时「加入书架」三轮（确认加入后
不自动退出并重新询问、选择不加直接退、已在书架不弹）；状态栏与导航栏在深色封面上的可读性；
`MEDIA_BUTTON` 与耳机键切换后的播放态图标；换源、复制播放地址、编辑书源、跳过正文页数、日志弹窗。

**首轮编译修正**：`AudioPlayActivity` 的 `accentColor` import 少了一层，应为
`io.legado.app.lib.theme.ThemeStore.accentColor`（`ThemeStore` 是 `object`，静态 import 与
`ChapterAdapter` 同源）；`BaseDialogFragment.onViewCreated` 里的
`findViewById<View>(R.id.vw_bg)` 随两份 `activity_audio_play.xml` 一起失效——`vw_bg` 只由这两份
布局定义，而它挂在**弹窗**的 `view` 上本来就取不到 Activity 布局里的 id，属于历史死引用，直接删掉
（`view.setOnClickListener { dismiss() }` 保留）。顺带按 id 维度复核：两份布局 + `popup_seek_bar` +
`menu/audio_play` 共定义 33 个 id，其中 19 个已彻底消失（`iv_bg` / `lyricViewX` / `player_progress` /
`fab_play_stop` 等），全仓零残留引用。

## 第 48 批：朗读页（2026-11-14）

**选页理由**：朗读页是阅读页族的外围页——不碰正文渲染，却占住两件别处没有的事：一是
「整页固定深色 + 封面主色遮罩」的另一半（第 47 批只做了音频播放页），二是全仓唯一靠
**下滑手势直接关页**的 Activity。`ReadAloudConfigDialog` / `SpeakEngineDialog` 两个弹窗
早已是 Compose，本批只剩宿主与 486 行布局：整页绑在 `binding` 上、定时靠 `SeekBar` 的
`onStopTrackingTouch` 提交、语速弹窗是 `AlertDialog` 里塞 `AppCompatCheckBox` +
`AppCompatSeekBar`，章节定时还在主线程 `appDb.bookChapterDao.getChapterCount` 查库并弹
三处硬编码中文 toast。

| 文件                        | 变化                                                                                                                                                                                                                                                                            |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ReadAloudActivity.kt`      | 611 → 334，换 `BaseComposeActivity`；`ReadAloud` / `BaseReadAloudService` / `TocActivityResult` / `SpeakEngineDialog.CallBack` 原样保留，背景层与封面主色计算留在宿主                                                                                                           |
| 新增                        | `ReadAloudUiState.kt`(99)、`ReadAloudViewModel.kt`(139)、`ReadAloudScreen.kt`(780)                                                                                                                                                                                              |
| `BaseComposeActivity.kt`    | +9，新增 `open fun showReadAloudMiniBar(): Boolean = AppConfig.readAloudFloatingUi`                                                                                                                                                                                             |
| `ComposeActivitySupport.kt` | +9，迷你栏开关改为转调宿主钩子（`?: AppConfig.readAloudFloatingUi` 兜底）                                                                                                                                                                                                       |
| 删除                        | `layout/activity_read_aloud.xml`(486)                                                                                                                                                                                                                                           |
| 保留                        | 11 个既有 drawable 继续走资源：`ic_play_24dp` / `ic_pause_24dp`（经 `playIcon`）、`ic_skip_previous` / `ic_skip_next` / `ic_speed_control` / `ic_time_add_24dp` / `ic_toc` / `ic_settings` / `ic_float_window` / `ic_volume_up` / `ic_arrow_drop_down`，Compose 侧按前景色 tint |
| 文案                        | 无新增键，30 个既有键（去重后）EN / 简中双侧命中                                                                                                                                                                                                                                |
| lint                        | 删 `UseKtx`（`bitmap.getPixel`）+ `ClickableViewAccessibility` ×2（`readAloudScroll.setOnTouchListener`），共 3 条、34 行                                                                                                                                                       |

剩余量 9 个 / 9707 行 → **8 个 / 9096 行**。

**六个必须记住的点**

1. **迷你栏会盖住本页**：迷你栏是 `BaseComposeActivity` 的全局钩子，原来直接读
   `AppConfig.readAloudFloatingUi`，而这个开关对所有宿主一视同仁——本页自己就是朗读页，
   不关掉就会被迷你栏压住底栏。钩子改成 `open fun showReadAloudMiniBar()` 放在
   `BaseComposeActivity` 上，本页 `override` 返回 `false`，`ComposeActivitySupport` 里的
   通用宿主改转调它（宿主有实现就用宿主的，没有就回落 `AppConfig.readAloudFloatingUi`），
   其余页行为不变。**凡是「页面本身就是某个浮层入口」的整页迁移，都要先查这层开关。**
2. **下滑关页用 `NestedScrollConnection` 复刻 `onTouchListener`**：旧版记 `ACTION_DOWN`
   的 rawY / rawX，`ACTION_MOVE` 时要求 `scrollY == 0 && dy > 110.dp && dy > abs(dx) * 1.3f`
   才 `finish()`。Compose 侧没有 `scrollY`，改在滚动列上挂 `nestedScroll`，在
   `onPostScroll` 里判 `source == UserInput && available.y > 0f && scrollState.value == 0`
   累加位移，过阈值调 `onCollapse()`，并且**必须返回 `Offset.Zero`**（不消费，滚动照旧）。
   横向抑制那条不用搬：`available` 只带纵向未消费量，横向手势本来就到不了这里。
   阈值用 `LocalDensity` 换 px，回调走 `rememberUpdatedState` 避免每次重组重建手势对象。
3. **定时滑块不能跟着事件总线走**：`READ_ALOUD_DS` 每跳一次就推新的分钟数，滑块若直接读
   `state.timerMinutes`，手指一按下一帧就被弹回（与音频播放页的进度条同型，见 §7.17）。
   屏内留 `var value` + `var dragging`，`LaunchedEffect(state.timerMinutes)` 只在非拖动时同步，
   `onValueChangeFinished` 里先 `dragging = false` 再 `onTimerCommit(value)`。章节定时生效时
   `enabled = state.timerSliderEnabled`（即 `timerByChapter == 0`），对应旧版
   `seekTimer.isEnabled = false`；拖动中只有行内读数跟着走，胶囊等提交后才变。
4. **语速弹窗合并成一次提交**：旧版勾「跟随系统」的瞬间就写 `AppConfig.ttsFlowSys` 并
   `pause → upTtsSpeechRate → resume` 重读一段，点确认又写一遍；中途关窗会留下「勾了但语速
   没落」的半截状态。现在勾选与滑块都只在 `SpeedDialog` 本地，确认时一次交
   `(followSystem, speed)`，宿主的 `applySpeed` 写完全部配置再重读。跟随系统时滑块禁用并回到
   `defaultSpeed`，读数仍是 `(v + 5) / 10f`（5 → 1.0x、45 → 5.0x）。
5. **章节定时校验挪出主线程**：旧版在 `showChapterTimerDialog` 里直接
   `appDb.bookChapterDao.getChapterCount(book.bookUrl)`，主线程阻塞查库，三处提示还是硬编码中文。
   新实现把查库放 `lifecycleScope.launch` + `withContext(Dispatchers.IO)`，提示复用既有
   `read_aloud_chapter_timer_*` 四个键，「当前第 x/y 章 · 剩余 n 章」并进输入框 placeholder
   （`read_aloud_chapter_timer_hint`），不再单独占一行 `setMessage`。弹窗仍是点确认即关
   （旧版 `setPositiveButton` 同口径），非法输入只 toast 不改配置。
6. **`BasicText` 没有 `textAlign` 参数**：定时读数右对齐必须写进
   `style.copy(textAlign = TextAlign.End)`，写成参数直接 `Unresolved reference`（只有 `Text`
   才有那个参数）。`ShIcon` 的尺寸走组件自己的 `size` 参数，外加 `Modifier.size` 会被覆盖。

**与旧版有意差别**：486 行 XML 整体换成 Compose，尺寸常量原样保留（左右 20dp、封面卡片
268dp / 圆角 28dp、走带键 66dp / 播放键 88dp、胶囊 104dp、定时读数 60dp——旧版 52dp 装不下
「180 分钟」）；定时模式与时间两处 `selector` 命令式弹窗收成 `ShChoiceDialog`（「取消」仍是
0 分钟那一项）；语速弹窗从 `AlertDialog` + `CheckBox` + `SeekBar` 换成 `ShCheckbox` +
`ShSlider`，勾选不再即时生效；章节定时的两行 message 并进 placeholder；背景遮罩仍由宿主画
（`GradientDrawable` 三段渐变），封面主色仍按 18×18 网格取均值，`bitmap.getPixel` 换成 KTX
下标 `bitmap[x, y]`；页面顶部照旧 `setLightStatusBar(false)`，页内恒白字。

**静态校验**：六文件括号净值 0、全 LF、`git diff --check` 干净、import 逐条对照（`getValue` /
`setValue` 仅 `by` 委托需要、`ColorUtils as AndroidXColorUtils` 别名在用）、18 个
`ReadAloudActions` 回调与宿主赋值一一对应、30 个 `R.string` 键 EN / 简中双侧命中（无新增键）、
11 个 drawable 全部存在、`ShSlider` / `ShIconButton` / `ShChoiceDialog` / `TextInputDialog` /
`ShCheckbox` / `AppBookCover` 签名核对、删除面（`activity_read_aloud` 布局、`readAloudScroll` /
`seekTimer` 等 id、`ReadAloudActivity` 的 3 条基线）零残留、`lint-baseline.xml` 可解析且仅删不增。
停在待编译，编译通过后按「代码 / 文档」两笔提交。

**待实机验证**：下滑关页（仅在滚动到顶、位移过 110dp 时触发，滚动中不误触）；定时滑块拖动不被
`READ_ALOUD_DS` 弹回、松手才落库；章节定时生效时滑块禁用且胶囊显示「n 章」；语速弹窗勾
「跟随系统」后滑块禁用、确认后正在播的段落按新语速重读、中途关窗不留半截配置；章节定时四类
提示（空 / 非法 / 超剩余 / 已设置）与「0 章」取消；迷你栏不再压住本页底栏且其它页照常显示；
换书后封面与主色遮罩重算；`ALOUD_STATE = STOP`（播完 / 服务停）自动关页；顶栏「更多」与底栏
「设置」都开朗读设置；`mediaButtonPerNext` 开启后中间走带键变翻章节。

## 第 49 批：搜索页（2026-11-14）

**选页理由**：`SearchActivity` 是剩余页里旧写法最杂的一页——它把四种互不相干的机制堆在一个
Activity 里：① AppCompat `SearchView` 塞进 `TitleBar`，菜单靠 `onMenuOpened` 每次打开时
`removeGroup` 重建，再用 `setGroupCheckable(group1, true, false)` 做「可点但勾不亮」的单选语义；
② 五份 `LiveData`（含一份 `ConflateLiveData` 节流）加三个 RecyclerView Adapter（结果 / 历史词 /
书架同名）；③ 四个命令式弹窗（`alert` 清空历史、`selector` 搜索范围、`SeekBar` 自定义视图调
进度字号、`alert` 空结果补救）；④ 书籍底部弹窗在 Activity 里 `addView(ComposeView)` 动态挂载，
还要在 `onDestroy` 手工摘掉防泄漏。屏蔽过滤、屏蔽计数、结果计数三处口径各自计算，代码注释都得
写「确保与结果数一致」。

| 文件                          | 变化                                                                                                                                                                                                                                  |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `SearchActivity.kt`           | 880 → 199，换 `BaseComposeActivity`；只留 Intent 分发、四个 Fragment 弹窗、跳详情页、`onResume`/`onPause` 暂停恢复搜索                                                                                                                |
| 新增                          | `SearchUiState.kt`(154)、`SearchViewModel.kt`(153 → 395)、`SearchScreen.kt`(721)                                                                                                                                                      |
| `ExploreShowItems.kt`         | +11，`ExploreShowListItem` 加可选 `originCount`，用 `ShCountBadge` 画「N 个源」                                                                                                                                                       |
| `SearchSourceStatusDialog.kt` | 改读 `uiState.records`（原先单独 `observe(sourceRecordsLiveData)`），去掉 `DisposableEffect` + `Observer` 那套手写订阅                                                                                                                |
| `BookshelfMatcher.kt`         | KDoc 里 `[SearchViewModel.isInBookShelf]` 的链接随该方法删除同步改写                                                                                                                                                                  |
| 删除                          | 三个 Adapter（`SearchAdapter` 224 / `HistoryKeyAdapter` 54 / `BookAdapter` 45）、三份布局（`activity_book_search` 129 / `item_search` 137 / `item_fillet_text` 19）、两份菜单（`book_search` 44 / `search_view` 10）                  |
| 文案                          | +8 键：`search_chip_result` / `search_chip_progress` / `search_chip_slow` / `search_chip_failed` / `search_chip_blocked` / `search_empty_result_title` / `search_empty_precision_message` / `search_empty_all_message`，EN / 简中双侧 |
| lint                          | 删 7 条陈旧条目（三份已删布局的 `UseAppTint` / `Overdraw` ×2 / `ContentDescription` / `SmallSp`、两个已 Compose 化文件的 `NotifyDataSetChanged` / `SetTextI18n`），`EmptySuperCall` 行号 150 → 396；1997 → 1990 条                    |

剩余量 8 个 / 9096 行 → **7 个 / 8216 行**。

**六个必须记住的点**

1. **结果行不写新 Adapter，直接复用发现页的**：`ExploreShowListItem` 本来就是照 `item_search.xml`
   画的——同一份 `SearchBook`、同样的封面 / 书名 / 作者 / 最新章节 / 简介 / 书架状态。这里只补一个
   可选 `originCount`（默认 `null` 不画，发现页零改动），画的时候用 `ShCountBadge`（`count <= 0`
   自己就不渲染，与旧版 `setBadgeCount(0)` 留空一致；`1` 照样显示「1」）。
2. **`onMenuOpened` 的动态菜单拆成「已选 / 未选」两段**：声明式菜单没法像 `Menu` 那样先
   `removeGroup` 再重建，所以按当前范围分成两段渲染——`scopeNames.take(5)` 逐个
   `ShDropdownMenuCheckboxItem(checked = true)`，点一下 = 从范围里移除；超出部分用
   `enabled = false` 的 `ShDropdownMenuItem` 显示「...+n」；再列「全部书源」与未选中的分组，
   点一下 = 把范围换成它。旧版「一条都没勾就回落全部书源」由 `scopeIsAll` 直接表达，不用补兜底。
3. **五份 LiveData 合成一份 StateFlow，屏蔽口径收在一处**：`publishBooks()` 一次落
   `books` / `totalCount` / `blockedCount` / `shelfStates`；`applyBlockRules()` 只剩「缓存失效 +
   重跑 `publishBooks()`」。旧版是在 `searchBookLiveData` 的观察里过滤、又在
   `sourceRecordsLiveData` 的观察里算一遍结果数，两条路都能改计数。
4. **书架状态按 `identity()` 预计算，不逐行回调宿主**：旧版 Adapter 在 `bind` 里调
   `callBack.getBookShelfState(book)`，刷新靠 `notifyItemRangeChanged(payload = "isInBookshelf")`。
   现在 `shelfStates: Map<String, BookShelfState>` 由 `BookshelfMatcher.refreshSignal` 触发重算，
   行内 `state.shelfStateOf(book)` 查表；key 用 `"$bookUrl|$name|$author"`——同名同作者不同源必须
   分开计数（合并后 `bookUrl` 取第一个源，仍唯一）。**不要把这个 Map 再拆回逐行查询。**
5. **「继续搜索」的可见性与可用性不是一回事**：旧版 `searchFinally()` 用
   `!isManualStopSearch && hasMore` 决定显不显示播放键，可 `cancelSearch()` 内部 `close()` 会把
   `mSearchId` 清 0，此后再 `search("")` 会在 `if (key.isEmpty()) return` 处直接返回——手停之后
   那个键**点了什么都不做**（旧版就这样）。这里保留同样的可见性条件（`searchPaused` 对齐
   `isManualStopSearch`），于是「继续」只在「自然搜完且还有更多」时出现，那时 `mSearchId` 仍有效、
   分页能接上；手停之后按钮直接不出现，不留死键。
6. **触底续搜要「真的滚动过」**：旧版是 RecyclerView 的 `scrollToBottom()`，条件为「非手停 +
   已搜过 + `hasMore`」。Compose 侧用 `snapshotFlow { lastVisible to total }` +
   `distinctUntilChanged`，再加 `canScrollBackward && !canScrollForward`——短列表一屏填满时不自动
   续搜，交给右下角按钮，否则首屏结果还没滚动就被判「到底」，会连环翻页。

**与旧版有意差别**：`SearchView` 换成顶栏里的 `ShInput`（`contentLayout` 是 `RowScope`，直接
`Modifier.weight(1f)`；`ImeAction.Search` + `KeyboardActions(onSearch)` 替代
`setOnQueryTextListener`，焦点用 `onFocusChanged`）；清空历史与空结果补救并成 `ShDialog` +
`ShDialogActions(destructive = true)`，进度字号换成 `ShSlider`（8..20、`steps = 11`）+ Ghost
「恢复默认」，搜索范围仍是 `SearchScopeDialog` Fragment（逻辑重，本批不动）；书籍底部弹窗不再手工
`addView(ComposeView)` + `onDestroy` 摘除，改由 `state.sheetBook` 驱动 `BookBottomSheet`；搜索中的
细进度条用 `rememberInfiniteTransition` + `BoxWithConstraints` 手画（2dp 高、35% 宽、1200ms 线性
循环），不再用 `RefreshProgressBar`；返回键四级顺序为 弹窗 → 底部弹窗 → 菜单 → 输入框失焦 →
`finish()`。

**静态校验**：四文件括号净值 0、全 LF、`git diff --check` 干净、import 逐条核对（`getValue` /
`setValue` 仅 `by` 委托需要，`Image` / `painterResource` / `ColorFilter` 都用在搜索框前置图标上）、
33 个 `SearchActions` 回调「声明 33 / 宿主赋值 33 / 屏内使用 33」三方一致、29 个 `R.string` 键
EN / 简中双侧命中（含新增 8 个）、`ShInput` 的 `focusRequester` 与 `ShIconButton` 的 `size` 按签名
核对、`SearchSourceStatusDialog` 改读 `uiState.records` 后全仓已无 `sourceRecordsLiveData` 引用、
`lint-baseline.xml` 可解析（1997 → 1990 条，仅删不增，连续空行数 11 不变）。停在待编译，编译通过
后按「代码 / 文档」两笔提交。

**待实机验证**：菜单勾选态与当前范围一致（含「...+n」折叠、点未选分组后自动重搜）；输入即取消在跑
的搜索、焦点回收后输入帮助与结果列表互斥；空结果弹窗两条分支（关精准 / 切全部书源）都能重搜；
进度芯片在开关打开且已开搜时出现、点开书源状态面板；字号滑到 8 与 20 两端与「恢复默认」；
触底续搜不连环翻页、手停后右下角无死键；长按结果弹底部弹窗、加入书架后行内状态即时变；返回键四级
顺序；`onNewIntent` 带新关键词能重搜；`SearchScopeDialog` 确认后范围与列表同步。

## 第 50 批：订阅分类页（2026-11-14）

**范围**：`RssSortActivity`(611) 与挂在它 ViewPager 上的 `RssArticlesFragment`(328) 整族。

**为什么先做这一页**：剩余 7 项里只有它是「列表 + 分页 + 分类切换」型，而订阅主页（`ui/main/rss`）
已经有一整套 Compose 实现——`ModernRssController`（分类解析 / 库流 / 屏蔽过滤 / 分页 / 布局五态）、
5 种样式的列表、横滚胶囊标签条、屏蔽进度芯片。本批的实质工作是**把主页那套提升成两页共用的组件**，
而不是照旧版再写一遍。

### 1. 复用先于重写：控制器与列表整体迁包

`ModernRssController`(230) 原本在 `ui/main/rss/compose`，分类页引用它会形成「分类页依赖主页模块」
的反向依赖。本批把它迁到 `ui/rss/article/compose/RssArticleController.kt`(385) 并改名，
5 种样式列表与 5 个 item 从 `ModernRssContent.kt`(835) 抽到同包的 `RssArticleLists.kt`(591)。

- `ModernRssContent.kt` 只留「源行 + 标签条 + 内容壳 + 网页打开态面板」，835 → 262；
- `RssPage.kt` 改 3 行（import、构造、类型）；`MainActions.kt` / `MainActivity.kt` 三处注释里的
  旧类名同步改名；
- 列表函数仍按 `articleStyle` 0-4 分五个（列表 / 单列大图 / 双列网格 / 瀑布流 / 三列网格），
  视觉对应旧版五份 `item_rss_article*.xml`，共用 `RssArticleFooter`（加载中 / 到底 / 出错重试）。

搬完主页行为不变：`ModernRssContent` 仍走 `selectSource`（一次一个源、切源重解析分类）。

### 2. 分类页入口：`openFromIntent`

主页与分类页的差别只在入口。`openFromIntent(source, sortUrl, searchKey, sortName, restoreIndex)`
覆盖旧版 `upFragments` 的三种分支：

| 旧版分支                                   | 新实现                                                                 |
| ------------------------------------------ | ---------------------------------------------------------------------- |
| `searchKey != null` → 分类只有一页「搜索」 | 同（分类名 `SearchSortName = "搜索"`，与写库口径必须一致，不做本地化） |
| `sortUrl` 非空 → JSON 映射或多 URL         | `parseSortUrl`：`isJsonObject` 走 `GSONStrict`，其余当单 URL           |
| 都为空 → `source.sortUrls()`               | 同，失败或空结果回落 `listOf("" to sourceUrl)`                         |
| `sortName` extra → 选中对应分类            | `indexOfFirst { it.first == sortName }`，对不上再用 `restoreIndex`     |

`loadSort` 里 `articlesViewModel.init(sortName, sortUrl, searchKey)` —— 旧版是把三个参数塞进 Fragment
的 `arguments` 再由 `init(bundle)` 解出来，现在直接调用重载，`RssArticlesFragment` 因此可以整个删掉。

### 3. 与旧版的有意差别

- **ViewPager 多分类并存 → 标签条 + 单分类内容**：旧版每页一个 Fragment、各自有 ViewModel 与滚动
  位置；新实现一次只加载当前分类（与主页订阅一致），切分类重新拉第一页。省掉
  `FragmentStatePagerAdapter`、`fragmentMap`、`POSITION_NONE` 与那套 `instantiateItem` 手工登记。
- **手写多行标签 → `ModernTagBar`**：旧版在 `HorizontalScrollView + LinearLayout + TextView` 上按
  10/20 项分 1-3 行、`StateListDrawable` 做选中描边、`ensureTabVisible` 手算滚动位置，这套约 130 行
  全部删除，换成与主页、发现页同一个横滚胶囊条（≥12 项时给 ▾ 打开 `TagGridDialog`）。
- **`SearchView` → `TextInputDialog`**：旧版在菜单里挂 `actionViewClass`，提交后以 `key` 重开本页；
  新实现点菜单项弹输入框，确认后同样 `start(this, null, sourceUrl, key)` 走 singleTop `onNewIntent`。
- **下拉刷新保留**：`ShPullToRefreshBox` + `CompositionLocalProvider(LocalOverscrollFactory provides null)`
  —— 不置空工厂的话位移会被平台拉伸弧先吃掉，`onPostScroll` 收到的 `available` 恒为 0、指示器不动。
  刷新态用 controller 新增的 `refreshing`，不复用 `footer.isLoading`（后者初值就是 true，
  会让指示器一进页面就常驻）。
- **跳页仍是 `NumberPickerDialog`**：命令式外壳按既定口径不列入收口，1-999 与旧版一致。

### 4. 删除清单

`RssArticlesFragment`(328)、`RssArticlesAdapter`(107)、`RssArticlesAdapter1/2/4`(各 107)、
`RssArticlesAdapter3`(145)、`BaseRssArticlesAdapter`(14)、`activity_rss_artivles.xml`(36)、
`fragment_rss_articles.xml`(12)、`item_rss_article.xml`(50)、`item_rss_article_1.xml`(63)、
`item_rss_article_2.xml`(53)、`item_rss_article_3.xml`(65)、`item_rss_article_4.xml`(53)、
`menu/rss_articles.xml`(60)。合计 15 个文件 1307 行。

删除前按 id 维度反查过（布局里的 `@+id` 会随文件一起消失）：`content_view` / `tabs_container` /
`view_pager` / `refresh_layout` / `tv_pub_date` 删后无定义但代码零引用；`title_bar` / `image_view` /
`tv_title` / `recycler_view` 在别处仍有定义；菜单 id 里 `menu_page` / `menu_refresh_sort` /
`menu_set_source_variable` / `menu_switch_layout` / `menu_block_rule` / `menu_clear` / `menu_search`
精确边界匹配后零代码引用，`menu_login` / `menu_edit_source` / `menu_read_record` 另有存活定义。

### 5. 静态校验

八文件括号净值 0、全 LF、无行尾空格与 tab、`git diff --check` 干净；17 个 `RssSortActions` 回调
「声明 17 / 宿主赋值 17 / 屏内使用 17」三方一致；`RssSortScreen` / `RssSortActivity` /
`RssArticleLists` 用到的 `R.string` 键 EN / 简中双侧命中；`RssArticleController` 的 public 成员与
Screen、Activity、`RssPage.kt` 的 20 余处调用逐个对照；`RssStaggeredCover` 为 `internal`，跨包同模块
可见。停在待编译。

**待实机验证**：分类条切换（含 ≥12 项 ▾ 展开）、单分类时顶栏显示分类名、搜索态标题是关键词；
三点菜单各项可见性（搜索 / 第 N 页 / 登录按源规则出现，清除为红字且与上面隔一条线）；
跳页后回到顶部且不连环续翻；下拉刷新指示器跟手、刷新完复位；切换布局五态循环并按源持久化；
屏蔽规则改完列表即时过滤、芯片计数与当前分类一致；返回键先关搜索弹窗、再退搜索、最后关页；
源码 `java.open("sort", ...)` 与首页模块箭头（`sortName`）都能落到对应分类；旋转后停在同一分类。

## 第 51 批：订阅文章阅读页（2026-11-14）

**范围**：`ReadRssActivity`(1135)。

这一页 80% 的代码是 WebView 的活（JS 桥注入、`shouldInterceptRequest` 的黑白名单、预注入
JS 用 OkHttp 改 HTML、下载监听、文件上传、全屏视频、前进后退去重），Compose 没有等价控件，
所以按「长命 View + 稳定容器」的既定口径：**壳换成 Compose，内容区仍是 WebView 实例**。

### 1. 宿主与内容区

- `VMBaseActivity` → `BaseComposeActivity`；`viewBinding` 整套删除，`activity_rss_read.xml` 与
  `menu/rss_read.xml` 一起删。
- `onActivityCreated` 里先搭两层容器再进组合：`webContentRoot: FrameLayout` 里依次放
  `webViewContainer`（池里的 WebView）与 `customWebViewContainer`（网页全屏视频），Compose 侧
  只写 `AndroidView(factory = { webContentRoot })`——与第 46 批 `WebViewActivity` 同一套路，
  全屏切换仍是 View 的 `visibility` + `addView`/`removeAllViews`，不进组合状态。
- 顶栏由 `ShTopBar` 承载（状态栏 inset 它自己补），进度线换 `ShProgress`：旧版
  `RefreshProgressBar` 是 1dp 自绘 View、靠 `setDurProgress` 做补间；现在进度是
  `state.progress`，屏里用 `animateFloatAsState` 补平滑，组件自带 4dp 高度压到 2dp 当细线。
  另加一条判断「`progress > 0` 才画」——旧版进度 0 时宽度为 0 看不见，`ShProgress` 带底色轨道，
  0 进度也画会多出一条横线。
- 旧根布局用 `setOnApplyWindowInsetsListenerCompat` 给整页补 `systemBars | ime` 的底边距；
  Compose 侧等价写法是内容区 `Modifier.navigationBarsPadding().imePadding()`。

### 2. 页内查找栏

`find_bar`（`EditText` + 计数 `TextView` + 三个 `ImageButton`）→ Compose 一行：`ShInput` +
计数 `BasicText` + 三个 `ShIconButton`（`ChevronUp` / `ChevronDown` / `X`）。

- `imeOptions=actionSearch` → `KeyboardOptions(imeAction = ImeAction.Search)` +
  `KeyboardActions(onSearch = …)`；
- 旧版 `showFindBar()` 里手动 `requestFocus` + `showSoftInput`，现在只 `FocusRequester.requestFocus()`
  ——输入框拿到焦点会自己拉起输入法（仓里 `WebScreen` 的查询弹窗同口径，全仓没有
  `LocalSoftwareKeyboardController` 的先例，也不需要用）；
- 查找栏浮在内容区底部（`Box` 里排在 `AndroidView` 之后即叠在上面），高度不占 WebView 空间，
  与旧版 `layout_gravity="bottom"` + `elevation` 的观感一致；
- 点到输入框以外收键盘仍留在宿主 `dispatchTouchEvent`（旧版同口径，Compose 不会自动收）。

### 3. 顶栏菜单与收藏态

`menu/rss_read.xml` 的十二项按 `showAsAction` 拆分：

| 旧版                                                               | 新实现                                            |
| ------------------------------------------------------------------ | ------------------------------------------------- |
| `menu_rss_refresh` / `menu_rss_search` / `menu_rss_star`（always） | 顶栏三个常驻 `ShIconButton`（刷新 / 查找 / 收藏） |
| `menu_share_it` / `menu_aloud`（ifRoom）                           | 溢出菜单前两项                                    |
| `menu_login`（never，`onMenuOpened` 里按 `loginUrl` 现算）         | 溢出菜单条件项，可见性走 `state.canLogin`         |
| 其余 never 项（浏览器 / 阅读记录 / 编辑源 / Cookie / 日志 / 调试） | 溢出菜单，`ShDropdownMenuSeparator()` 分组        |

收藏的「星 / 空心星」在 Lucide 里只有一个 `Star`（描边），所以两态改用**取色**区分：已收藏
`tokens.primary`，未收藏跟随顶栏前景色（`LocalTopBarContentColor`）。朗读项的两态仍是文案
（`read_aloud` / `aloud_stop`），旧版 `setIcon` + `setTitle` 的那套在这里只剩文案。

### 4. 两条返回路径

顶栏 ← 沿用旧版 `TitleBar` 的 Up（`attachToActivity` 设了 `displayHomeAsUpEnabled`，
`BaseActivity` 把 `android.R.id.home` 收成 `supportFinishAfterTransition()`）：**直接关页**。
系统返回走 `BackHandler` → `handleSystemBack()`，顺序仍是「查找栏 → 网页全屏 → 网页历史 → 关页」，
历史那段保留旧版按标题/链接跳过刷新重复记录的算法（刷新会往历史压一条同地址记录，直接
`goBack()` 会原地打转）。两条路分开是关键：合成一个回调会让顶栏返回变成「退网页历史」。

### 5. 删除清单

`activity_rss_read.xml`(116)、`menu/rss_read.xml`(69)。删前按 id 反查：`ll_view` /
`custom_web_view` / `find_bar` / `et_find_input` / `tv_find_count` / `btn_find_prev` /
`btn_find_next` / `btn_find_close` 随文件消失且零引用；`title_bar` / `web_view_container` /
`progress_bar` 在别处仍有定义。菜单 id 里 `menu_rss_refresh` / `menu_rss_search` /
`menu_browser_open` / `menu_view_cookie` / `menu_web_debug` 精确边界后零引用，
`menu_rss_star` / `menu_share_it` / `menu_aloud` / `menu_login` / `menu_read_record` /
`menu_edit_source` / `menu_log` 另有存活定义。`RefreshProgressBar` 组件本身保留
（`WebViewLoginFragment` 仍在用）。

lint 基线 1991 → **1987**：删掉 `activity_rss_read.xml` 的 `UselessParent` + `Autofill`
与 `ReadRssActivity` 的两条 `SetTextI18n`（`tvFindCount.text = "$a / $b"` 已随绑定删除）。

### 6. 静态校验

三文件括号净值 0、全 LF、无行尾空格；`ReadRssUiState` / `ReadRssScreen` / `ReadRssActivity`
三方 19 个 `ReadRssActions` 回调一一对应；20 个 `R.string` 键 EN / 简中双侧各 1 处、无新增键；
新旧 import 表逐条对照（删掉的 17 条全部属于 binding / Menu / insets，新增 7 条属于 Compose 与
`FrameLayout`）；`RssFavoritesDialog.Callback` 两个方法、`ReadRssActivity.start(...)` 两组重载
签名不变，`ReadRss.kt` / `RssJsExtensions` / `MainActions` / `HomepageScreen` 的调用点零改动；
基线 XML 可解析、三段连续换行数 11 未增。停在待编译。

**待实机验证**：正文 / 详情页 URL / 启动页 HTML 三种加载方式都能出内容；进度线跟手且 100 时收起；
页内查找命中数、上下条跳转与高亮、关闭后清高亮；点空白处收键盘；溢出菜单登录项随 `loginUrl`
出现；收藏两态取色与收藏夹弹窗；网页全屏视频（顶栏收起、返回先退全屏）；刷新后返回不原地打转；
文件上传 / 长按存图 / 下载监听；单 URL 源的 `preloadJs` 注入与黑白名单拦截。

## 第 52 批：视频播放器（2026-11-14）

**范围**：`VideoPlayerActivity`(1068)。同时把 `ChapterAdapter`(50) 与四个布局 / 菜单一起删。

这页的「内容」是 gsy 的 `VideoPlayer`（1265 行，ExoPlayer + 弹幕 + 自绘控制条 + 全屏克隆

- 小窗移交），`VideoPlayerActivity` 本身有八成代码在伺候它：播放态移交、小窗泄漏修复、
  全屏方向纠正、退出时加书架弹窗。Compose 能接的只有顶栏 / 菜单 / 信息区 / 章节条。

### 1. 播放器与简介容器

- 宿主换成 `BaseComposeActivity`，`viewBinding` 整套删除。`playerView` 从
  `binding.playerView`（XML inflate）改为手工 `VideoPlayer(this)`——gsy 在 `init()` 里按
  `getLayoutId()` 自己 inflate 控制条，与带 `attrs` 的构造等价。
- **播放器高度必须搬进状态**。旧版 `setupPlayerView` / `onPrepared` 直接写
  `playerView.layoutParams.height`；进了 Compose 之后 `AndroidView` 会用上一级的约束覆盖
  View 的 `layoutParams`，写进去当场被冲掉。改成 `computePlayerHeight(w, h)` 算出 dp 写进
  `VideoPlayerUiState.playerHeight`，屏里 `AndroidView(modifier = Modifier.height(playerHeight))`。
  首帧先给 16:9（旧 XML 是 `wrap_content` + `tools:layout_height="300dp"`，实际高度由代码算）。
- **简介区整块留 View**：`ScrollTextView`（带惯性滚动与 `maxLines` 折叠）与内联 WebView
  （`<useweb>` 简介）都没有 Compose 等价物，宿主持有
  `NestedScrollView > FrameLayout`（旧布局 `scroll_view_r` / `tv_intro_container`），
  屏里只 `AndroidView(factory = { introScrollView }, modifier = Modifier.weight(1f))`。
  `GlideImageGetter` / `TextViewTagHandler` / markwon 那套解析原样不动。

### 2. 状态同步（本批的关键决定）

`VideoPlay` 是进程级单例，字段是普通可变属性，改了不触发重组。旧版靠「改完字段再手动
`binding.tvName.text = …`」；现在把这些赋值收成一份快照：`refreshState()` 把
`book` / `episodes` / `chapterInVolumeIndex` / `rssStar` / `customButton` / `loginUrl`
整体拷进 `VideoPlayerUiState`。

旧方法集体消失：`initView` / `upView` / `upEpisodesView` / `upVolumesView` /
`scrollToDurChapter` / `showCover` / `showToc` / `showVolumes` / `upStarMenu` /
`setupQuickJumpButtons` / `updateQuickJumpButtonsState`——它们的调用点全部换成 `refreshState()`。

`title` 是唯一不进快照的字段：它由 `EventBus.VIDEO_SUB_TITLE` 与启动参数写入，
用 `VideoPlay.videoTitle` 兜底会把章节名冲掉。

### 3. 菜单：options menu → 顶栏拆分

`menu/video_play.xml` 十项按 `showAsAction` 拆分：

| 旧版                                                                                                                                      | 新实现                                                                           |
| ----------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- |
| `menu_custom_btn`(ifRoom) / `menu_rss_star`(always) / `menu_float_window`(always) / `menu_video_cache`(always)                            | 顶栏四个常驻 `ShIconButton`（`Sparkles` / `Star` / `ExternalLink` / `Download`） |
| `menu_config_settings` / `menu_login` / `menu_copy_video_url` / `menu_open_other_video_player` / `menu_edit_source` / `menu_log`（never） | 溢出菜单，`ShDropdownMenuSeparator()` 把设置 / 登录与其余分开                    |

`onCompatCreateOptionsMenu` / `onPrepareOptionsMenu` / `onMenuOpened` /
`onCompatOptionsItemSelected` 四个回调全删——可见性改由状态字段驱动（`customButtonVisible` /
`favoriteVisible` / `cacheVisible` / `loginVisible`），分发收进 `onMenuAction(VideoMenuAction)`。
收藏两态沿用第 51 批口径：Lucide 只有一个描边 `Star`，已收藏用 `tokens.primary`、
未收藏跟随 `LocalTopBarContentColor`。

### 4. 章节条：RecyclerView → LazyRow

`ChapterAdapter`（50 行）+ 两个 item 布局删掉。选中态由 `episodeIndex` / `volumeIndex`
驱动，适配器里那对 `notifyItemChanged` 与 `updateSelectedPosition` 不再需要；
`scrollToDurChapter` 的 `LinearSmoothScroller` + `postDelayed(200)` 换成
`LaunchedEffect(chapters, selectedIndex) { listState.animateScrollToItem(index) }`
——LazyRow 组合完成即可滚动，不需要那个延迟。

chip 视觉对齐旧 item 布局：章节 100×50dp / 卷 80×40dp、`tokens.card` 底 +
`tokens.border` 1dp 描边 + `tokens.radius` 圆角、粗体居中，选中只换文字色（`tokens.accent`）。

### 5. 全屏与返回

- `toggleFullScreen()` 保留 gsy 的 `startWindowFullscreen` / `backFromFull` 与方向纠正，
  只把 `supportActionBar?.hide()` 与三个 `gone()` / `visible()` 换成 `state.fullScreen`：
  顶栏不画、信息区与章节条不进组合。全屏画面本身由 gsy 在自己的窗口层挂克隆实例绘制，
  与 Compose 无关。
- 返回仍是两条路：顶栏 ← 直接 `finish()`（旧 `TitleBar` 的 Up 行为），系统返回走
  `onBackPressedDispatcher` 先退全屏。`VideoPlayerActions.onBack` / `onSystemBack` 分开承载。

### 6. 删除清单

`activity_video_player.xml`(142)、`menu/video_play.xml`(67)、`item_video_chapter.xml`(30)、
`item_video_chapter_volume.xml`(30)、`ChapterAdapter.kt`(50)。删前按 id 反查：13 个布局 id
（`playerView` / `quick_jump_buttons` / `data` / `iv_cover` / `info` / `tv_name` / `tv_author` /
`scroll_view_r` / `tv_intro_container` / `chapters_container` / `volumes` / `chapters` /
`iv_chapter`）全部零引用且无第二处定义；菜单 id 里 `menu_rss_star` / `menu_login` /
`menu_edit_source` / `menu_log` 另有存活定义（别处菜单仍在用），其余六项精确边界后零引用。
`VideoPlayer` / `FloatingPlayer` / `VideoPanelDialog` 等播放器实现整族不动。

### 7. 静态校验

四个改动文件括号净值 0（剔除注释后）、全 LF、无行尾空格；`VideoPlayerActions` 7 个回调
与宿主 7 个实现一一对应；`VideoMenuAction` 10 个枚举值与 `when` 分支完全覆盖；
23 个 `R.string` 键 EN / 简中双侧各 1 处、零新增文案；`ShDropdownMenuItem` /
`ShTopBar` / `AppBookCover` / `ReedenTypeScale.{xs,sm,xl}` / `AppSpacing.{xs,sm,md}` /
`AppIcons.lg` / `tokens.{card,border,accent,radius,primary}` 逐条对签名；
`VideoPlayerViewModel` 六个方法与 gsy 基类成员（`enlargeImageRes` / `fullscreenButton` /
`setBackFromFullScreenListener` / `startAfterPrepared` / `currentVideoWidth` 等）均可用；
lint 基线 1987 条不变（本批无相关条目）。停在待编译。

**待实机验证**：新会话起播与从小窗回页两条入口；16:9 与竖屏视频的首帧高度、`onPrepared`
后按实际比例二次校正；快进条四键与配置开关；收藏两态与收藏夹弹窗；自定义按钮只在
`BookSource.customButton` 为真时出现；缓存入口只在有书时出现；登录项随 `loginUrl` 变；
章节 / 卷横滑选中态与自动滚到当前项、换卷后章节列表重置；目录按钮跳 `TocActivity` 回来同步；
全屏进出（顶栏与信息区收起、方向纠正、返回先退全屏）；退小窗时播放不中断、横屏不冻结首帧；
退出时加书架弹窗三条分支；`<useweb>` 简介的 WebView 与 `ScrollTextView` 两条路径。

## 第 53 批：漫画阅读页（2026-11-14）

**范围**：`ReadMangaActivity`(1012)。`activity_manga.xml`(113) 随本批删除。

这一页的「内容」是三块自成体系的 View，Compose 能接的只有一层加载覆盖层。判断依据是
`theme-styles.md` §7.16 的口径（正文是长命 View 的页面，只换周边）：

| 控件                                   | 为什么留 View                                                                                                                                                                                        |
| -------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `WebtoonFrame` + `WebtoonRecyclerView` | 自带 `ScaleGestureDetector` + `GestureDetector` + 三块点击分区（四象限比例判定），`MangaLayoutManager` 管反向布局，`PagerSnapHelper` 管吸附，`disableClickScroll` / `disableMangaScale` 是命令式开关 |
| `ReaderInfoBarView`                    | 纯 Canvas 自绘（时间 / 电量 / 页码 / 进度），自己监听时间广播与 insets                                                                                                                               |
| `MangaMenu`                            | `FrameLayout` 浮层，`runMenuIn` / `runMenuOut` / `upBookView` / `upSeekBar` 命令式驱动，内部 `TitleBar` 在 `onAttachedToWindow` 里把 options menu 挂到 `supportActionBar`                            |

### 1. 宿主与 View 树

- `VMBaseActivity<ActivityMangaBinding, ReadMangaViewModel>` → `BaseComposeActivity`，
  `viewModel` 改 `by viewModels<ReadMangaViewModel>()`，`viewBinding` 整套删除。
- 新 `initContentView()` 按旧 XML 的层级与尺寸手工搭树：`contentRoot: FrameLayout` 里依次
  `webtoonFrame`（铺满）→ `infobar`（20dp 高、底距 10dp、左右内边距 10dp、默认 GONE）→
  `mangaMenu`（铺满、默认 GONE）。组合侧只写 `AndroidView(factory = { contentRoot })`。
- 顺序照搬旧布局（内容 → 状态条 → 菜单），因为它同时是绘制顺序与命中顺序：菜单在最后
  才能盖住状态条并接住点击。
- options menu 的钩子改回标准签名：`onCompatCreateOptionsMenu` / `onCompatOptionsItemSelected`
  是 `BaseActivity` 自己加的一层转发，`BaseComposeActivity` 里没有，照抄会
  `overrides nothing`。同时 `BaseActivity.onOptionsItemSelected` 里把 `android.R.id.home`
  转成 `supportFinishAfterTransition()` 的那两行也一并消失，得在新钩子里补回来——否则
  `MangaMenu` 顶栏的返回箭头点了没反应（系统返回键不受影响，仍走默认 `finish()`）。

### 2. 加载覆盖层

旧布局里 `fl_loading` 叠两行：`ll_loading`（`pb_loading` + `tv_loading_message`）与
`ll_retry`（`tv_msg` + `tv_retry`），靠互相 `isGone` 切换，加上 `fl_loading` 自身的
可见性，共四个开关。新 `ReadMangaUiState` 收成一份：

| 旧                                       | 新              |
| ---------------------------------------- | --------------- |
| `fl_loading.isVisible / isGone`          | `loading`       |
| `pb_loading.isVisible = !isEInkMode`     | `showSpinner`   |
| `ll_loading.isGone + ll_retry.isVisible` | `failed = true` |
| `tv_retry.isVisible = retry`             | `retryEnabled`  |
| `tv_msg.text = msg`                      | `message`       |

转圈换 `ShSpinner(size = 36.dp)`（对齐旧 `pb_loading` 的 36dp），提示语与原因走
`ReedenTypeScale.base`，「重新加载」走 `ReedenTypeScale.lg` + `tokens.accent`（对齐旧
`AccentTextView` 的 18sp + 主色调），文案复用已有的 `R.string.retry`，本批零新增文案。

### 3. 与旧版的有意差别

1. 覆盖层从 `View.INVISIBLE` 语义换成「不进组合」：旧版靠 `fl_loading` 盖住内容，
   现在 `if (state.loading)` 直接不画。
2. `tv_retry` 的点击收进 `ReadMangaScreen(onRetry)`，不再由宿主 `setOnClickListener` 挂。
3. 转圈不再用 `ProgressBar`，`app:indicatorColor` / `trackThickness` 那套参数随之消失。
4. 内容区不再是 Activity 的 `setContentView` 根，而是 `AndroidView` 的子 View——`layoutParams`
   由组合的约束给，因此手工建树时必须自己写 `FrameLayout.LayoutParams`。

### 4. 删除清单

`activity_manga.xml`(113)。删前按 id 反查：`webtoon_frame` / `infobar` / `manga_menu` /
`fl_loading` / `ll_loading` / `pb_loading` / `ll_retry` / `tv_msg` / `tv_retry` 零引用且无
第二处定义；`recycler_view` 与 `tv_loading_message` 在别处仍有定义（`R.id` 不消失）。
`view_manga_menu.xml` 与 `menu/book_manga.xml` 第 53 批保留（属于漫画菜单浮层），第 54 批
随菜单一起删。

### 5. 编译返修（第 53 批）

`onCompatCreateOptionsMenu` / `onCompatOptionsItemSelected` 是 `BaseActivity` 自己加的一层
转发，`BaseComposeActivity` 没有，照抄报 `overrides nothing`。改回 `AppCompatActivity`
的标准钩子，并把 `BaseActivity.onOptionsItemSelected` 里 `android.R.id.home →
supportFinishAfterTransition()` 的分支补进新钩子（第 54 批菜单换 Compose 后随 options menu
一起消失）。

### 6. 静态校验

三文件括号净值 0（剔除注释）、全 LF、无行尾空格；`state` 的 7 处写入与旧版四个可见性开关
逐一对照；`initContentView()` 的尺寸 / 边距与旧 XML 数值一致；`WebtoonFrame` /
`WebtoonRecyclerView` / `ReaderInfoBarView` / `MangaMenu` 的构造签名与命令式 API 逐个核对；
`R.string.retry` / `R.string.loading` 双语各 1 处、零新增文案；已删布局无 `R.id` / `R.layout`
残留；lint 基线 1987 条不变。停在待编译。

**待实机验证**：首屏加载 → 内容出现（转圈与提示语位置居中、墨水屏只剩文字）；加载失败 →
原因 + 「重试」可点、点后回到转圈；连续翻页到章节末的自动续章与「暂无章节了」；漫画的缩放、
双击回弹、四象限点击分区与点击翻页开关；状态条（时间 / 电量 / 页码 / 进度）与页脚配置项；
菜单进出动画、顶栏书名与章节/源跳转、底部滑动条跳页、四个按钮各自入口；options menu 各项
勾选态与联动可见性；音量键翻页、`KEYCODE_MENU` 唤起菜单；进出页面时 `ScrollTimer` 的自动
翻页启停；横竖屏切换后的布局方向与吸附；退出时的加书架弹窗三条分支。

## 第 54 批：漫画菜单浮层（2026-11-15）

**范围**：第 53 批的遗留项——`MangaMenu`(360) + `view_manga_menu.xml`(322) +
`menu/book_manga.xml`(136) 整块换 Compose，漫画页 View 残留只剩内容引擎与状态条。

### 1. 结构

新增 `ReadMangaMenu.kt`：`ReadMangaMenuOverlay`（遮罩 + 顶栏 + 底栏）、`MangaMenuActions`
（动作集 data class）、`MangaMenuOverflowAction`（溢出项枚举）。挂载层级沿用旧 XML 的顺序：
`AndroidView(内容引擎 + 状态条)` → 菜单浮层 → 加载覆盖层（旧 `fl_loading` 是最后一层，保持在最上）。

- 动画与阅读页菜单同一套手法：`Animatable` 进度统一驱动，顶栏向上滑出、底栏向下滑出；
  墨水屏（`AppConfig.isEInkMode`）snap 跳过动画，对应旧 `runMenuIn(anim = …)`。
- 遮罩与旧 `vw_menu_bg` 一致是**透明点击层**，不压暗正文（阅读菜单的遮罩是半透明黑，两者不同）。
- 收场动画播完回调 `exitFinished`，对应旧 `menuOutListener.onAnimationEnd`：
  `canShowMenu = false` + 收系统栏。判定「是否留在组合」用独立的 `composed` 快照状态——
  `Animatable.value` 不是快照状态，拿它做退出组合的判据不会触发重组，透明遮罩会留在
  组合里一直吃掉点击。
- 顶栏第二行（旧 `titleBarAddition`）套 `IntrinsicSize.Min`：书源胶囊是
  `ShChip(fillHeight = true)`，不收窄行高会把整行撑满（阅读页菜单同款坑）。

### 2. options menu 的换法

旧菜单 18 项里 6 项是死项（XML `visible="false"` 且无代码设可见：预下载数、禁缩放、
禁点击翻页、横向翻页开关、色彩滤镜、隐藏书名——入口都搬去了 `MangaQuickSettingDialog`），
不搬。活项 12 个：换源 / 刷新 / 离线缓存画成顶栏 `ShIconButton`（对应 `showAsAction="always"`），
其余 9 项进顶栏「更多」的 `ShDropdownMenu`（勾选项用 `ShDropdownMenuCheckboxItem`）。

- 分发改走 `MangaMenuOverflowAction` 枚举：`menu/book_manga.xml` 删除后独有的 9 个 `R.id.menu_*`
  随之消失，不能再按 id 分发。顶栏三图标在 `book_read.xml` 里仍有同名 id（`R.id` 不消失）。
- `menu/book_read_source.xml` **必须保留**：`ReadMenuViewModel` / `ReadBookActivity` 引用的
  `R.id.menu_login` / `menu_chapter_pay` / `menu_edit_source` / `menu_disable_source`
  由它定义，删了会把阅读页菜单打炸；漫画页书源胶囊的「编辑 / 停用书源」两项目前直接走
  `R.string` + 回调。（2026-12-11 追记：这 4 个 id 以及 `book_read` / `book_read_change_source` /
  `book_read_refresh` / `main_bnv` 的共 42 个 `R.id.menu_*` 已迁进 `values/ids.xml`，五份菜单文件删除。）
- 勾选 / 可见性镜像进 `MangaMenuState`（`autoScrollPage` / `autoScroll` / `autoSpeed` /
  `pageAnimDisabled` / `snapDisabled` / `horizontalScroll` / `epaper` / `gray`），由
  `refreshMenuProjection()`（旧 `upMenu`）从 `AppConfig` 现读灌入——`AppConfig` 是普通单例，
  写它不触发重组，勾选要即时刷新就必须走状态。章节信息（旧 `upBookView`）与进度条
  （旧 `upSeekBar`）对应 `refreshMenuInfo()` / `upMenuSeek()`。

### 3. `KEYCODE_MENU` 的行为

保留旧 `canShowMenu` 闩（宿主字段）：首按 `ACTION_DOWN` 开菜单、`ACTION_UP` 置闩；
菜单已开时再按菜单键展开溢出下拉——旧版这条路径落到 `super` 由 AppCompat 打开 options menu，
新版没有 options menu，改成直接把 `state.menu.overflowOpen` 置 true，语义等价。

### 4. 与旧版的有意差别

1. 顶栏 / 底栏底色从 `primaryColor` / `bottomBackground`（View 主题直取）换成
   `tokens.background` + 上圆角，与阅读页菜单的 Compose 版（`ReadMenuScreen`）同一口径。
2. 死菜单项不再保留（含 `onMangaPreloadChanged` 里对死项标题的更新）。
3. 顶栏三图标不再有长按子菜单（漫画菜单本来也没有，对齐即可）。

### 5. 删除清单

`MangaMenu.kt`(360)、`view_manga_menu.xml`(322)、`menu/book_manga.xml`(136)、
`drawable/ic_auto_page.xml`、`drawable/ic_brightness.xml`（仅漫画菜单引用；
`ic_toc` / `ic_settings` 在 `view_search_menu.xml` 仍有消费方，保留）。
删前按 id 反查：`view_manga_menu.xml` 的 23 个 id 除 `title_bar`（多处布局共用）外均无
第二定义者与代码引用；`book_manga.xml` 独有的 9 个 `menu_*` id 无其他引用。

### 6. 编译返修（第 54 批）

`ReadMangaActivity.kt` 三处 `Unresolved reference 'isLocal'`：它是 `BookExtensions.kt` 里
`Book` 的扩展属性（`io.legado.app.help.book.isLocal`），旧版只有被删掉的 `MangaMenu.kt`
import 它。把 `openChapterLink` / `confirmReadUrlInBrowser` / `refreshMenuInfo` 三处搬进宿主时，
import 表是照旧版 `ReadMangaActivity`（只有 `isImage` / `removeType`）整理的，漏了这条
「只存在于被删文件」的扩展。补 `import io.legado.app.help.book.isLocal` 即可。

校验手法：`git show HEAD:<被删文件> | grep '^import'` 取旧 import 表，与宿主当前 import 表
`comm -23` 求差集，逐条剔掉 View 专用（`Binding` / 动画 / `SeekBar` / theme 扩展）后逐个确认。
这是第 50 批 `viewModelScope` / `fromJsonObject` 之后第三次踩同类坑，扩展属性/函数的 import
不会随「代码搬过来」自动跟着走。

### 7. 静态校验

四文件括号净值 0（剔除注释）、全 LF、无行尾空格、无未用 import；`git diff --check` 干净；
已删资源全仓反查无 `ViewMangaMenuBinding` / `R.layout.view_manga_menu` / `R.menu.book_manga` /
`R.drawable.ic_auto_page` / `R.drawable.ic_brightness` 残留；lint 基线 1987 → 1986
（`ReadMangaActivity` 的 `NotifyDataSetChanged` 调用点已加 `@SuppressLint`，条目删除）。
补完 `isLocal` 后停在待复编。

**待实机验证**：点正文中部唤起菜单 / 点遮罩收起（进出动画、墨水屏无动画）；顶栏返回箭头、
书名进详情、换源 / 刷新 / 离线缓存三图标；「更多」下拉 9 项的勾选即时刷新与联动可见性
（自动翻页 / 自动滚动勾选后出现速度项、禁用动画后隐藏吸附项、墨水屏勾选后出现设置项且
与灰度互斥）；书源胶囊的编辑 / 停用下拉与本地书隐藏；章节名 / 链接的点击跳转与长按
切「在浏览器打开」；底栏上一章 / 下一章置灰与滑块跳页；`KEYCODE_MENU` 首按开菜单、
再按开溢出、收起后可再次唤起；菜单开着时自动翻页 / 自动滚动暂停（收系统栏同一回调）。

## 第 55 批：主界面壳收口（2026-11-15）

**范围**：`MainActivity`(1092) 从 `VMBaseActivity<ActivityMainBinding, MainViewModel>`（继承
`BaseActivity`）换到 `BaseComposeActivity`，删 `activity_main.xml`。页面内容早在之前批次就是
`MainRoot` 一整棵组合，本批只换宿主，属于「壳收口」而不是页面迁移。剩余 **2 个 / 3298 行**
（`ReadBookActivity` 2868 + `BaseReadBookActivity` 430）。

### 1. 壁纸管线抽成共用真源（本批核心）

- 旧状态是两套并行：`BaseActivity.upBackgroundImage()` 带签名判空 / 进程级缓存 / 上一张图占位 /
  异步解码 / 失败兜底；`setLegadoContent` 另有一套简化版（每次重解码，再画进
  `LegadoBackgroundBox`）。主界面靠 `drawWallpaperOnDecorView = false` +
  `onBackgroundDrawableLoaded` 把结果转成 `MainWallpaper`，画进挂了 `hazeSource` 的那一层。
- 新增 `base/ActivityBackgroundPipeline.kt`：`ActivityBackgroundPipeline`（取图 + 回调）与
  `applyDecorBackground`（落到窗口层）成为唯一真源。`BaseActivity` 与 `BaseComposeActivity`
  各持一个委托，并对外保持同名同语义的三个钩子 `upBackgroundImage()` /
  `onBackgroundDrawableLoaded()` / `drawWallpaperOnDecorView`；`WelcomeActivity` 的
  `upBackgroundImage()` 覆写链不变。
- **必须让其它 Compose 页零变化**：新增 `BaseComposeActivity.selfManagedBackground`（默认
  false）。只有为 true 的页面才在 `observeLiveBus()` 之后、`setContent` 之前走共用管线，并由
  `setLegadoContent(renderBackground = false)` 跳过解码与背景层绘制（只保留 `LegadoTheme`）。
  其余 50 多批页面仍走 `setLegadoContent` 原有的一次性解码路径，行为一字未改。
- 时序照旧版：缓存命中时 `onBackgroundDrawableLoaded` 在首帧组合前同步回调，
  `mainWallpaper` 首帧就有值，不闪纯色；未命中时先占位再异步换图，窗口层始终是不透明实色
  兜底（背景不能置 null，否则局部重绘残留上一帧）。

### 2. `MainActivity` 的改动

- 删 `binding` / `ActivityMainBinding` / `ViewCompositionStrategy` / 手工 `setContent`；
  `initView()` 改成 `@Composable override fun ComposeContent()`，里面只挂 `MainRoot`。
  `refreshBottomNavigationConfig(force = true)` 从 `initView()` 移到 `onActivityCreated()`——
  副作用不能放进组合体。
- `override val viewModel` 改成 `private val viewModel by viewModels()`；`MainHost.mainViewModel`
  只读别名保留（`ui.main.compose` 包读不到私有字段）。
- 三处 `binding.mainComposeView.postDelayed` 改成 `window.decorView.postDelayed`：
  `onPostCreate` 的 1000 / 5000ms 自动更新、`readShibboleth` 的 500ms 口令探测。
- 补回 View 宿主时期的四条平台钩子（`BaseComposeActivity` 没有，不补就是静默回归）：
  `attachBaseContext`（`AppContextWrapper.wrap`，只补本页、不改全局基类行为）、
  `onConfigurationChanged`（manifest 声明了 `configChanges`，横竖屏 / 日夜不重建 Activity，
  需重设系统栏）、`dispatchTouchEvent` 的 `IllegalArgumentException` 兜底、`finish()` 收软键盘。
- `recreate() = restartFresh()`（清任务 + 全新启动）保留，覆盖基类的「销毁 + 全新 startActivity」；
  `onCreate` 里对 savedInstanceState 的 relaunch 拦截保留。`showReadAloudMiniBar() = true`
  也保留——Compose 侧由 `ComposeReadAloudMiniBarHost` 查询同名钩子，语义不变。

### 3. 与旧版的有意差别

1. 系统栏从 `BaseActivity.setupSystemBar()`（带 `fullScreen && !isInMultiWindow` 判断与
   `toolBarTheme` 的 `setLightStatusBar`）换成 `setupLegadoComposeSystemBar()`（无条件
   `fullScreen()`），与其余 Compose 页统一；`onConfigurationChanged` 会重设一次。
2. 根多一层 `LegadoTheme`：`renderBackground = false` 时 `setLegadoContent` 仍包主题，
   `MainRoot` 内部自己也包一次，同值嵌套无副作用。
3. 返回键：旧基类默认注册过 `finish()` 回调，MainActivity 后注册的双击退出回调优先；
   新基类没有默认回调，双击退出成为唯一回调，行为相同。
4. 主界面本来不用 options menu，`BaseActivity` 的菜单 tint 四件套随之消失，无需搬迁。

### 4. 删除清单

`activity_main.xml`(8)。删前反查 `ActivityMainBinding` / `R.layout.activity_main` /
`R.id.main_compose_view` 全仓零代码引用（仅 MainActivity 自己按 id 取 View），
`res/menu/main_bnv.xml` 是 5 个 `R.id.menu_*` 的唯一定义源，保留；lint 基线无相关条目。
`VMBaseActivity` 仍有 7 个 View 页消费，保留。

### 5. 静态校验

六个 Kotlin 文件括号净值 0（剔注释）、全 LF、无行尾空格；`git diff --check` 干净；五个改动
文件的 import 使用扫描零未用项；用 `git show HEAD:MainActivity.kt` 旧 import 表逐条对照，
唯一差异 `ActivityMainBinding` 只出现在描述删除的 KDoc 里；`setLegadoContent` 全仓仅
`BaseComposeActivity` 一个调用点，新增参数带默认值；已删资源全仓反查无残留。停在待编译。

**待实机验证**：冷启动首帧壁纸 / 底栏配色（缓存命中、未命中、清除背景图回纯色三条路径）、
Haze 底栏材质仍能采到壁纸、5 个 Tab 切页与双击退出、主题切换后的 `restartFresh` 与页位记忆、
`onConfigurationChanged` 后系统栏与底栏、剪贴板口令与三个 `postDelayed` 定时任务、
朗读迷你栏与调试浮球生命周期、应用内语言 / 字号包装、`WelcomeActivity` 自定义欢迎图与
`super` 兜底、以及**任意其它 Compose 页壁纸行为不变**（回归抽查）。

## 第 56 批：阅读页族收口，整页迁移归零（2026-11-15）

**范围**：最后两页 `ReadBookActivity`(2868) + `BaseReadBookActivity`(430)。两者都从
`VMBaseActivity<ActivityBookReadBinding, …>` / `BaseActivity` 换到 `BaseComposeActivity`，
删 `activity_book_read.xml`。盘点剩余量 **2 个 / 3298 行 → 0 个 / 0 行**。

### 1. 九块长命 View 手工搭树

`ReadView`（翻页 / 选区自绘引擎）、`textMenuPosition`（0 尺寸锚点）、两个 `ImageView` 手柄、
`SelectionMagnifierView`（Canvas 自绘）、`readMenu`（`ComposeView`，装着 `ReadMenuRoute` /
`ReadBookDialogHost` / `ReadAloudPanelRoute`）、`SearchMenu`、`ReadWebSearchPanel`、
`navigationBar` —— 按旧 XML 的**绘制顺序 = 命中顺序**在 `BaseReadBookActivity.initContentView()`
里搭成一棵稳定 `FrameLayout`，由 `ReadBookActivity.ComposeContent()` 用
`AndroidView(factory = { root })` 挂进组合。沿用 §7.16 的口径：这些控件带手势引擎、Canvas
或命令式 API，硬搬进组合会丢状态。

- `initContentView()` 必须在 `super.onCreate()` 之前：基类的 `observeLiveBus()` /
  `onActivityCreated()` 紧接着就会读这些字段。
- **主题时序**：旧版 View 是 `BaseActivity` 在 `setContentView()` 里 inflate，那时 `initTheme()`
  已跑过；手工构造则要在建树前显式调一次 `initLegadoComposeTheme()`，否则 `SearchMenu` /
  `ReadWebSearchPanel` 构造期读的 `bottomBackground` 等主题属性拿到的是 manifest 默认主题。
  基类 `onCreate` 会再 `setTheme` 一次，同值重复无副作用。
- `ReadView` 原本只有 `(Context, AttributeSet)` 一个非空 attrs 构造，手工 new 无从传参；改成
  `@JvmOverloads constructor(context: Context, attrs: AttributeSet? = null)`（类体从未使用
  attrs，`FrameLayout(context, attrs)` 接受可空）。
- **`readMenu` 的 ComposeView 有意不合并进根 composition**：`TextActionMenuRoute` 的 Popup 依赖
  宿主 ComposeView 的 composition，而 `readMenu` 在菜单收起时是 `invisible()`；合并后显隐语义与
  Dialog 独立窗口的层级都要重做。本批只换外壳，Compose 内容原样留在 View 树里。
- 两个手柄的 `R.id.cursor_left/right` 随布局消失，`onTouch` 里的 `v.id == R.id.xxx` 与
  `when (v.id)` 改成引用比较 `v === cursorLeft` / `when (v)`；这两个 id 全仓无其它引用。

### 2. 两个基类之间的能力差（本批的主要工作量）

`BaseActivity` / `VMBaseActivity` 有而 `BaseComposeActivity` 没有的能力，逐条找落点：

| 旧基类能力                                                  | 落点                                                                                                                                                                                                                                                                            |
| ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ReadAloudMiniBarHost` 的 5 个钩子                          | `BaseComposeActivity` 补同名 `open` 方法（默认值与旧基类一致），`ComposeReadAloudMiniBarHost` 改为向宿主查询；阅读页的 `124dp` 底距 / `backgroundColor` 底色 / 点击打开朗读页 / 长按弹朗读设置才不会退化                                                                        |
| `refreshReadAloudMiniBar()` / `hideReadAloudMiniBar()`      | `ComposeGlobalUiController` 暴露 `refreshMiniBar()` / `hideMiniBar()`，`installComposeGlobalUi()` 把控制器注册进基类，基类转发两个同名 `protected` 方法                                                                                                                         |
| `onReadAloudMiniBarClick()` 的默认跳转                      | 抽成 `ComponentActivity.defaultOnReadAloudMiniBarClick()`，基类默认实现与 host 的兜底共用一份，子类覆写后调 `super` 语义不变                                                                                                                                                    |
| `isInMultiWindow`                                           | `BaseReadBookActivity` 自己按 `Build.VERSION.SDK_INT >= N && isInMultiWindowMode` 定义同名属性                                                                                                                                                                                  |
| `upNavigationBarColor()` 覆写链                             | 去掉 `override` 改成普通方法（Compose 基类没有 `setupSystemBar()` 那条回调链），四个 `super` 分支换成 `applyDefaultNavigationBarColor()`；调用点补在 `BaseReadBookActivity.onResume()`、`onBottomDialogChange()`，原有的 `ReadBookActivity.upSystemUiVisibility()` 保留         |
| `onCompatCreateOptionsMenu` / `onCompatOptionsItemSelected` | 与第 53 批同款：改标准 `onOptionsItemSelected`，`onMenuItemClick` 同步改调                                                                                                                                                                                                      |
| 背景层                                                      | 新增 `BaseComposeActivity.renderPageBackground`（默认 true），阅读页覆写 false：`setLegadoContent` 跳过壁纸解码与 `LegadoBackgroundBox`，只包 `LegadoTheme`，可见底全部由 `ReadView` 自绘。与 `selfManagedBackground`（主界面自绘壁纸）是两个独立开关，其余 50 多批页面行为不变 |

`isInMultiWindow` 一行有个可见性坑：旧 `BaseActivity.isInMultiWindow` 是 public，而
`PageView.upStatusBar()` 是**类外**通过 `readBookActivity?.isInMultiWindow` 读它。本批起初按
「内部桥接」写成 `protected`，编译报 `Cannot access … it is protected`；改回 public 才与旧基类
一致。凡从旧基类搬到子类的同名成员，都要先查类外引用再定可见性，别默认收窄。

### 3. 与旧版的有意差别

1. 系统栏从 `BaseActivity.setupSystemBar()`（带 `isInMultiWindow` 判断与 `toolBarTheme` 的
   `setLightStatusBar`）换成 `setupLegadoComposeSystemBar()`（无条件 `fullScreen()`）；阅读页
   随后自己的 `upSystemUiVisibility()` / `upSystemUiVisibilityO()` 会再覆盖一次。
2. `BaseActivity.finish()` 里的 `currentFocus?.hideSoftInput()` 不再自动执行；阅读页的
   `finish()` 有自己的加书架 / 书末回调逻辑，未补收键盘。
3. `window.setBackgroundDrawable(null)`（既有代码）保留；根 composition 不画背景，全屏由
   `ReadView` 覆盖。
4. `viewModel` 从 `override` 变成 `BaseReadBookActivity` 的 `protected` 字段；`MainHost` 式的
   只读别名在本页不需要（`ReadBookActivity` 是同族子类，可直接读）。

### 4. 删除清单

`activity_book_read.xml`(60)。删前反查：九个 `@+id` 全仓零 `R.id` 代码引用且无第二定义者；
`ic_cursor_left` / `ic_cursor_right` 仍被新代码引用，保留；`@color/background_menu` 有 8 个
其它消费方，保留。`menu/book_read*.xml`（5 份）由 `ReadMenuViewModel` / `ReadBookActivity`
的 `handleReadMenuAction` 继续按 `R.id` 引用，全部保留（2026-12-11 起改为：42 个 id 迁进
`values/ids.xml`，五份文件删除）。lint 基线无相关条目。

### 5. 静态校验

五个 Kotlin 文件括号净值 0（剔注释）、全 LF、无行尾空格、零未用 import；`git diff --check`
干净；用 `git show HEAD:` 取四个改动文件的旧 import 表逐条对照，差异项零命中；全部 `override`
逐个核对基类 / 接口成员；已删资源全仓反查零残留。**首轮编译反馈 1 条错误**
（`PageView.kt:165` 从类外读 `protected isInMultiWindow`），按上面的口径把桥接属性改回 public；
复编译通过后按代码 / 文档两笔提交（`7c6496815` / `cd08d853a`）。

**待实机验证**：翻页动画 / 自动翻页 / 音量键与手写笔翻页、文字选区两手柄拖动与放大镜、
文本操作菜单 Popup 定位（含坐标转窗口）、阅读菜单开合与 9 个弹层、全文搜索与网页搜索面板
的 WebView 生命周期、朗读面板与迷你栏（底距 124dp / 点击 / 长按）、状态栏与导航栏沉浸式
切换（菜单开合、横竖屏、多窗口）、底部导航栏 insets 高度、亮度与屏幕超时、
`KEYCODE_MENU` 与返回键的各级拦截、以及**任意其它 Compose 页的迷你栏与背景行为不变**（回归抽查）。

### 6. 实机回归返修：嵌套滚动的无限高度约束（同日）

三星 SM-A5360 / Android 15 上一打开 **TXT 目录规则编辑弹窗** 就崩：
`IllegalStateException`（vertically scrollable component / infinity maximum height constraints）。
与第 56 批改动无关，是迁移期留下的同型隐患，编译期查不出来，只有真机测量才触发。

- **根因**：`TxtTocRuleEditDialog` 把整个表单放进 `Column(Modifier.verticalScroll())`，其中
  「替换为 JS」用 `ShCodeInput`——它的 `BasicTextField` 自带 `verticalScroll`。外层滚动以无限
  高度测下层内容，内层滚动在测量期直接抛异常。堆栈里两个 `ScrollNode`（447 抛错 / 457 外层）
  加中间的 `SizeNode` / `PaddingNode` / `BoxMeasurePolicy` 正好对上这条链。
- **修法**：在 `ShCodeInput` 调用点加 `Modifier.heightIn(max = 200.dp)`，与 `minHeight = 200`
  对齐，把约束夹成有限值；表单滚动与代码框内滚动都保留。不动共享组件——它的两个重载共用
  `ShCodeInputContent`，`BaseContentEditDialog` 还依赖 `minHeight = 0` + `fillMaxSize()`。
- **全仓扫同型**：`DictRuleEditDialog`（词典规则编辑）、`CoverHtmlCodeScreen`（封面 HTML 代码页）
  是同一写法，一并修；`CodeInputDialog`（`ShDialog` 高度有界）与 `BaseContentEditDialog`
  （`Box(weight(1f))` 有界）不受影响。`ShCodeInput` KDoc 补防呆说明，细则见 `theme-styles.md` §7.27。
- **静态校验**：4 个 Kotlin 文件括号净值 0、全 LF、`git diff --check` 干净；新增的 `heightIn`
  import 逐文件核对（`DictRuleEditDialog` 原本就有），`dp` / `Modifier` 均在旧 import 表内。
  停在待复编译与实机复验。

### 7. 实机回归第二轮：五点视觉核对（同日）

- **点击区域设置改半透明**：这个弹窗盖在正文上且不压暗（`dimBehind = false`），实底面板
  挡住了要对照的书页分区。`ReadConfigDialogSurface` 新增 `panelAlpha`（默认 1f，其余阅读配置
  弹窗零变化），底色从 `tokens.dialog` 派生而非写死颜色；本页传 0.78f，九宫格格子同档，
  文字与描边仍实色。半透明只给独立弹窗面板，阅读菜单底栏的实底口径不变。
- **九宫格调整弹窗滚动条**：`NineSliceAdjustDialog` 的 `ShScrollArea` 没给 `contentPadding`，
  贴容器右缘 3dp 的拖柄压在每行最右的「+」按钮与百分比数值上。补
  `PaddingValues(end = AppSpacing.sm)` 让内容右缩；内边距仍只走 `contentPadding`，写进
  `modifier` 会连滚动条一起缩进（组件 KDoc 已写明）。
- **分组管理弹窗圆角外的直角**：四个 `GroupManageDialog` 的 `onStart` 只有 `setLayout`，
  没清窗口与根 `ComposeView` 底色，基类刷的实底与窗口默认方形背景在圆角外露一圈。
  新增 `BaseComposeDialogFragment.clearWindowBackdrop()` 收口，四处调用；`GroupEditDialog`
  一并改用，顺带避免墨水屏描边被抹掉。`GroupSelectDialog` 与
  `HighlightRuleGroupManageDialog` 走 `setupFragmentDialogWindow()`，本来已透明，不动。
- **核查：阅读界面设置 / 气泡管理是否自写边距**：两处都自写，但值全走 `AppSpacing` 标度，
  没有硬编码色值。`ShSheet` 不提供页面级 `contentPadding`（只有 `verticalScroll` + 尾部
  `Spacer(lg)`），所以 `ReadStylePanel` 各块自己写 `AppSpacing.lg` 是必要的，已抽
  `SliderModifier` / `SeparatorModifier` 两份共享 Modifier；唯一例外是旧 XML 保留的
  `ToolButtonPaddingH = 6.dp` / `V = 4.dp`，6dp 不在 4dp 栅格上。`BubbleManageScreen`
  是 `LazyColumn.contentPadding`、`ForceSoftwareCard`、底部按钮三处重复 `AppSpacing.sm`，
  与 `ShareNoteTemplateManageScreen` 注释里的同级列表页口径一致。两处本轮**只核查未改**，
  避免动到既有视觉。
- **核查：上游是否挪走「强制使用软件气泡」**：不是挪位置，是丢了。`6d8456968` 把它加在
  旧 View 版 `BubbleManageActivity.createForceSoftwareBubbleRow()`；`7d6dfa812` 整文件删除
  旧页、换 Compose 新页时没把开关搬过去，当前 `upstream/main` 全仓只剩 `PreferKey` /
  `AppConfig` 定义、`TextChapterLayout` 的读取与两条文案，没有任何 UI 写入点。本地
  `ForceSoftwareCard` → `SetForceSoftware` → `AppConfig.forceSoftwareParagraphBubble` +
  `notifyBubbleChanged()` 链路完整，属本地独有补充，后续上游合并不要跟着删。

本轮新增 9 个 Kotlin 文件改动；连同上一节返修的 4 个，工作区共 13 个 Kotlin 文件待编译。
停在待复编译与实机复验。

### 8. 实机回归第三轮：点击区域设置的窗口叠层（同日）

- **现象**：从「更多设置」点「点击区域设置」后，半透明九宫格面板下面透出的是刚才那个
  设置面板，看起来像两页设置叠在一起；而本页半透明的本意是透出**正文**对照分区。
- **根因**：`MoreConfigDialog.onRowClick` 的 `ClickRegionalConfigKey` 直接调
  `showClickRegionalConfig()`，没有先关自己；`ClickActionConfigDialog` 是另一个独立窗口，
  `setupReadConfigWindow(heightFraction = 1f, dimBehind = false)` 整屏且不压暗。
  两个窗口同时存活，§7 把面板改成半透明后底层立刻可见，叠层才暴露出来。
  上游旧版也是这么叠的，但旧版整窗铺 `R.color.translucent` 遮罩把下层盖住了，看不出来。
- **修法（互斥串联）**：跳过去先 `dismissAllowingStateLoss()` 再 show，与
  `ReadStyleDialog → TipConfigDialog` 同款；关闭点击区域时把来源面板弹回来，
  避免用户丢失上下文。来源标记走 arguments（`ARG_RETURN_TO_MORE_CONFIG`），
  `BaseReadBookActivity.showClickRegionalConfig(returnToMoreConfig = false)` 默认 false，
  首次启动引导那条路径不受影响、关掉直接回阅读页；回弹加
  `!isFinishing && !isDestroyed && !supportFragmentManager.isStateSaved` 保护，
  息屏 / 旋转导致的被动关闭不再提交 Fragment 事务。`ReadBookActivity.showMoreSetting()`
  由 private 放开供回弹调用，`MoreConfigDialog` 的 KDoc 同步更新。
- **口径**：整屏半透明浮层的下层必须是正文，不能是另一个弹窗。凡是
  `dimBehind = false` + `panelAlpha < 1f` 的弹窗，都要反查调用链上还有没有活着的窗口；
  细则见 `theme-styles.md` §7.29。`CustomPageKey` / `TextMenuConfigKey` 是小弹窗或子
  Fragment，本来就该叠在设置面板上，不在本轮改动范围内。

本轮 4 处 Kotlin 改动（`ClickActionConfigDialog.kt` 与 §7 复用），工作区累计 16 个
不同的 Kotlin 文件、2 份文档待编译。停在待复编译与实机复验。

### 9. 阅读界面设置重设计（同日，视觉层）

> 前八节是迁移与回归返修；本节是第 56 批收口后第一次**主动重设计**，只动视觉与信息架构，不改功能。

- **现状诊断**：七块内容平铺无分组；工具行六个描边文字按钮实测约 24dp 高，低于 44dp
  触控下限；小节标题用 12sp 弱化色，与滑条标签几乎同级；水平边距分裂成 16 / 12 / 6dp
  三套；样式缩略图选中态只有 1dp 描边，自定义背景下看不出来。
- **方案**：三组语义分组（文字 / 翻页动画 / 背景），分组头 = 强调色短竖条 + 加粗小标题 +
  可选右侧主操作；工具按钮改 `lerp(background, foreground, 0.1f)` 实底胶囊并抬到 40dp；
  翻页 `ShTabs` 同档 40dp；缩略图选中改成 2dp 强调色环 + `onPrimary` 勾选徽标；
  「共用布局」开关并入背景分组头，省掉原来独占的一行。
- **约束**：面板 `scrimColor = null`，改字号要当场看见正文重排，所以**不加独立标题行**
  （省 56dp）、分组头取代原小节标题、合并开关行，把新增的触控高度基本抵消；
  六个工具按钮保持 `Arrangement.SpaceBetween` 按内容宽分布，等宽会裁掉四字标签。
  分组标题复用 `R.string.text` / `page_anim` / `text_bg_style`，**零新增 string**。
- **落地范围**：只改 `ReadStylePanel.kt`（约 +185/−89）；`ReadStyleDialog`、`FontWeightSheet`、
  组件层、资源文件全部不动，所有回调、配置读写、滑条「松手落值」时机、
  `produceState` 串行解码逻辑保持原样。细则见 `theme-styles.md` §7.30；
  同时订正 §7.28 里「`ToolButtonPaddingH = 6.dp` 是唯一例外」这条已过时的结论。
- **验证状态**：静态校验（括号净值 0、全 LF、`git diff --check` 干净、零遗留引用、
  零未用 import、`ShTabs(height)` / `ShIcon(contentDescription)` / `border` 位置参数逐项核对）；
  **未编译、未实机验证**，按约定等用户编译反馈。设计稿为概念预览：其中「实时预览」
  状态文字不落代码，「长按缩略图可编辑该样式」由既有 `text_bg_style` 原文承载，
  六按钮为按内容宽分布而非等宽胶囊。

### 10. 「更多设置」面板重设计（同日，对齐「我的」页样式）

> 这是另一处同名界面：底栏「界面」页是 `ReadStylePanel`（§9），阅读菜单「更多设置」是
> `MoreConfigDialog`，标题同样取 `R.string.read_config`（阅读界面设置）。两者不要混。

- **现状诊断**：`buildSections()` 把 35 行配置全部塞进**一个 `titleRes = null` 的分组**，
  渲染结果是一张从顶到底的卡片 + 34 条连续分隔线，没有任何语义锚点；行一律无图标，
  行尾 5 个 `ShSelect` 各带一个描边框，扫视成本高。
- **方案（用户口径：参考「我的」页的样式，不是复用它的组名文案）**：切 5 组 ——
  显示与屏幕 7 / 版式与分页 8 / 翻页与手势 13 / 文字与菜单 3 / 阅读栏与内容 4（另有
  条件行「优化渲染」）。分组标题走标准 `ShSettingsSectionTitle`，每行通过 `ConfigRow.icon`
  给 Lucide 行首图标（26 枚，tint 默认 `mutedForeground`），与 `MySettingsSectionCard` 同款；
  `ShSelect` / `ShSwitch` / `ShSettingsRow` 全部保持原样。
- **共享层零改动**：初版方案给 `ConfigSettingsScreen` 加了 `sectionHeader` 自定义槽位
  （分组头带图标与项数），用户明确要的是「我的」页样式后整体撤销；`ConfigSection`、
  `ConfigSettingsScreen`、`ShSelect` 均未改，其余 8 个设置页零影响。
- **逻辑层零改动**：组内顺序沿用旧 XML，跨组重排只是视觉层级；点击与副作用一律按
  `ConfigRow.key` 分发（`onRowClick` / `applySideEffect` 的 `when` 分支），与位置无关。
  `switchDefaults`、`listPrefSpec`、数值选择、`ClickRegionalConfigKey` 的互斥串联全部原样。
  静态比对 HEAD 与工作区的 35 个 key 集合：零丢失、零新增。
- **资源**：`values/strings.xml` 与 `values-zh/strings.xml` 各新增 5 条组名
  （`read_config_group_*`），按语言口径只维护这两处；标题栏没加副标题，因此不新增项数文案。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、26 个 Lucide 图标 import 与
  使用一一对应、5 组首行 key 互异（`LazyColumn` 的 `items(key)` 依赖它）、双边文案各 5 条。
  **未编译、未实机验证**，等用户编译反馈。

### 11. 目录页列表分隔线缩进对齐（同日，实机观察返修）

- **现象**：用户对照设置页的 inset separator 时发现目录页分隔线起点不对。设置页
  `ShSettingsRow` 的缩进是 `cardPaddingX + AppIcons.md + AppSpacing.md`（默认 48dp），
  即**从文字列左缘起笔**；无图标行退回 `cardPaddingX`（16dp），仍等于文字左缘。
  分组小标题另从 `cardPaddingX` 起，与图标左缘对齐，这是有意的层级差。
- **根因**：`ChapterListPane` / `BookmarkPane` 两处都写死 `ShSeparator(insetStart = AppSpacing.lg)`
  （16dp），但条目自身内边距分别是 `ChapterItem` 的 `md`(12dp) 与复用的
  `BookmarkItem` 的 `sm`(8dp)，线与文字错开 4dp / 8dp；章节行的卷折叠箭头占 12–32dp，
  16dp 正好落在图形中间，观感是「线从图标里冒出来」。旧 View 版用
  `VerticalDivider` + `ic_divider`，是零缩进通栏线，迁移时凭空加了缩进又没有对齐依据。
- **修法**：两处缩进改为与各自条目内边距同值（`md` / `sm`），线统一从行内容左缘起笔。
  章节行的前缀图标是条件显示（gone 不占位、文字起点逐行可变），因此**不套用**
  设置页「缩进到文字列」的算法，否则分隔线长短会参差；也不恢复旧版通栏，避免与
  项目其它列表的 inset 口径冲突。底栏顶部那条 `ShSeparator()` 是整栏分界，保持零缩进。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、零新增 import（`AppSpacing.md`
  / `sm` 均在既有 import 表内）。**未编译、未实机验证**，与 §10 的改动一起等复编译。

### 12. 「编辑配色」选项卡垂直节奏（同日，实机观察返修）

- **页面**：`ThemeTokensEditScreen`（`R.string.theme_editor_title`），唯一选项卡是顶栏下的
  「浅色主题 / 深色主题」`ShTabs`，同时承担 `tabBackgroundColor` / `tabBorder` 两个槽位的实时预览。
- **诊断**：Tab 的 modifier 只给 `padding(horizontal = AppSpacing.md)`，**top = 0**。
  `ShTopBar` 自带 `showDivider = true` 的底部分割线，于是轨道上沿贴着那条线；下方却是
  `LazyColumn.contentPadding(top = sm)` + `ShInput` 自身 `vertical = sm` 合计 16dp。
  上下 0 / 16dp 是把分段控件「夹」在顶栏与内容之间，看起来位置偏低偏挤。
  项目既有口径：存储管理 / 下载管理页用 `AppDimens.manageTabTopPadding`(10dp)，
  书源 API / RSS 收藏页用 `AppSpacing.sm`(8dp)，**没有任何页面让 Tab 贴着顶栏**。
- **首版修法（已订正）**：只补 `top = AppDimens.manageTabTopPadding`，`start/end` 仍为 `AppSpacing.md`。
  水平不改：本页主题名输入框、分组卡片、底部分组导航都是 12dp，单独把 Tab 抬到其它页的
  `screenPadding`(16dp) 反而会让它与本页内容错开。补 `import AppDimens`，其余逻辑零改动。
- **返修（用户实机反馈：「怎么顶部加上间隔了，底部没有间隔」）**：只给 `top` 让 Tab 变成
  上宽下窄——轨道下沿直接压到列表边界，视觉上「上面有缝、下面没有」。改成
  `padding(horizontal = AppSpacing.md, vertical = AppDimens.manageTabTopPadding)`（上下各 10dp），
  同时把 `LazyColumn.contentPadding` 的 `top` 从 `sm`(8dp) 归 0：区段间隔由 Tab 的 `bottom`
  独占，否则同一条缝会叠成 10 + 8 + 8dp。底部 `bottom = AppSpacing.xl` 与列表项间距不变，
  `ShInput` 自身的 `vertical = sm` 属于控件内边距，不动。
  当时存储 / 下载管理两页还是单侧 `top`，本页因此照书源 API / RSS 收藏页的
  `padding(horizontal, vertical = sm)` 走上下对称口径。**同日后续用户要求那两页一并统一**，
  这里「别照抄单侧 `top`」的限定已失效，三页现状见 §15。
- **同轮收口（用户确认）**：底部 `GroupJumpBar` 原先只有 `padding(horizontal = md, vertical = sm)`，
  没有导航条避让。本页是独立 `BaseComposeActivity`，**不走** `ConfigPageScaffold`，
  宿主 `setLegadoContent` 无条件 edge-to-edge，三键导航下这排胶囊会被系统栏压住。
  补 `navigationBarsPadding()`，只作用于这条固定底栏；上方 `LazyColumn` 不叠加，
  避免像「走了脚手架又自己补」那样出现双份底部留白。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、`AppDimens` /
  `navigationBarsPadding` 两处 import 与使用一一对应
  （`getValue` / `setValue` 是委托属性必需）。**未编译、未实机验证**。

### 13. 「规则订阅」入口改用默认应用图标（同日，实机观察返修）

- **现象**：订阅页网格首格「规则订阅」仍挂 `R.drawable.image_legado` —— 3.0 时期的应用 logo
  （深色「阅读 Read 3.0」+ 红色书签），和现在的默认应用图标已不是同一套视觉。
- **口径**：「默认 app 图标」= `@mipmap/ic_launcher`，即「更换图标」设置里 `R.array/icons`
  的首档 `ic_launcher`，**不跟随**用户当前选中的 `launcherN`（那属于另一项偏好）。
  `R.mipmap/ic_launcher` 在 Android 8.0 以上是 `<adaptive-icon>` XML 而不是 vector，
  `painterResource` 解不了；设置页的 `LauncherIconPreview` 画的正是同一批 mipmap，
  口径是 `ContextCompat.getDrawable` 取 Drawable + `AppDrawablePainter` 绘制。
- **实现**：`RssRuleSubEntry` 改用 `AppImage(model = null, placeholderRes = R.mipmap.ic_launcher)`，
  并传 `cornerRadius = AppDimens.rssGridIconCornerRadius`；`AppImage` 内部链路与设置页预览
  一致，自适应图标与低版本回退的 PNG 都能画。尺寸 / 圆角 / 缩放因此与订阅源格子
  `RssSourceGridItem` 完全一致，`RssGridCell` 的 KDoc 同步改成「两类格子都走 AppImage」。
- **资源**：`image_legado.png` 改完后已无代码消费方，但**本轮保留不删**（`lint-baseline.xml`
  里仍有它的一条 densityless 记录），是否清理交下一轮决定。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、旧 `Image` / `painterResource` /
  `RoundedCornerShape` / `clip` 四个 import 随写法一起删除、`AppImage` 与 `Modifier.size`
  参数签名的调用点对齐 `RssSourceGridItem`。**未编译、未实机验证**。

### 14. 「编辑配色」分组胶囊跳转错位（同日，实机观察返修）

- **现象**：底部横向分组胶囊点下去滚到的不是对应分组，整体差一位：第一颗滚回主题名输入框，最后一组永远够不到。
- **根因**：两个「索引」不是同一个坐标系。`LazyColumn` 第 0 项是随内容滚动的主题名输入框（`items(count = 1, key = { "theme_name" })`），分组卡片由 `itemsIndexed(groups)` 从**列表索引 1** 开始；而 `GroupJumpBar` 的 `forEachIndexed` 把 `groups` 的 **0-based 组下标**原样交给 `animateScrollToItem`。共 10 组 / 11 项，最后一个目标索引正好是 10，不越界但整体错位，所以不崩、只是「跳错」。分组 `key` 用 `titleRes`，10 个值互异，与本次问题无关。
- **修法**：新增 `GROUP_ITEM_OFFSET = 1`（KDoc 写明「头部项增减要同步改」），调用点改成 `animateScrollToItem(groupIndex + GROUP_ITEM_OFFSET)`；`GroupJumpBar` 的形参名与 `@param onJump` KDoc 改成 `groupIndex`，明确回调传的是**组下标而非列表项索引**，换算责任留在知道列表结构的 Screen 侧。列表结构、`key`、胶囊数量与顺序零改动。
- **未纳入**：`contentPadding(bottom = xl)` 只有 20dp，最后一组卡片不足一屏时 `animateScrollToItem` 受最大滚动量限制，标题未必能顶到视口顶端。这是 `LazyColumn` 的普遍限制、不是索引 bug，若实机仍觉得「跳不到位」再单独按视口高度补底部留白，别靠改 padding 去修偏移。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、无新增 import（`Int` 常量与既有 `scope.launch` / `listState` 复用）、10 个分组 `titleRes` 去重后仍为 10 个。**未编译、未实机验证**。

### 15. 三页 Tab 垂直间距统一（同日，用户要求「那两个页面也改成这样」）

- **要求**：存储管理 / 下载管理两页的 `ShTabs` 也从单侧 `top` 改成与编辑配色页一致的
  `padding(vertical = AppDimens.manageTabTopPadding)`，上下各 10dp。至此三页口径统一，
  §12 里「别照抄两页单侧写法」的限定作废。
- **代码**：两页 Tab 的 modifier 统一为上下对称写法，`horizontal` 取
  `AppDimens.screenPadding`、`vertical` 取 `AppDimens.manageTabTopPadding`。
  **水平保持各页自己的 16dp**：两页卡片、列表、搜索框都是 `screenPadding`，
  跟编辑配色页的 `AppSpacing.md`(12dp) 会错位（§7.33）。
- **必须同步归 0**：`CacheManageScreen` 的 `CacheBookList` / `StorageStatsTab` 与
  `DownloadManageScreen` 的任务列表共三处 `contentPadding(top = cardSpacing)`(12dp) 全部删掉
  （不传 `top` 即默认 0），否则 Tab 的 `bottom` 与列表 `top` 叠成 10+12dp。
  这是 §7.33「Tab bottom 与列表 contentPadding(top) 二选一」在三页的落地。
- **结构差异**：下载页 Tab 挂在 `AppScaffold.topBar` 的 `Column` 里，补 `bottom` 会撑高 topBar，
  内容区随 `paddingValues` 下移；存储页 Tab 在内容 `Column` 里，下方可能插入
  `AppSearchBar`（组件自带 `vertical = 8dp`），搜索态下「Tab bottom 10dp + 搜索框 8dp」= 18dp。
  该 8dp 是共享组件自带边距，**不在调用点用负 padding 抵消**，作为已知差异记录。
- **常量**：`AppDimens.manageTabTopPadding` 的 KDoc 改为「三页共用的 Tab 垂直区段间隔」并注明
  `Top` 是历史命名；**常量名不改**（3 个消费方，改名波及共享层且无收益）。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、零新增 import（删 `top` 参数不需要
  `0.dp`）、`AppDimens.cardSpacing` 在两页仍有其它消费点。**未编译、未实机验证**。

### 16. 可竖滚抽屉统一「最高 60% 屏高」（同日，用户要求「所有抽屉」）

> **当前值（2026-12-16 起）**：全局上限已由 `0.6f` 放宽为 `AppDimens.PANEL_MAX_HEIGHT_FRACTION = 0.8f`（80% 屏高）。本节及 §17~§20 记录的 60% 是 2026-11-15 的历史设定，机制（上限非固定高度、两类宿主 clamp、`ShDrawer` 按需声明）全部不变，只有数值更新。详见 §21。

- **要求**：所有内容可竖滚（可翻页）的抽屉 / 贴底面板，最大高度统一为 60% 屏幕高度；
  用户明确选了「最高 60%」而非固定高度——内容少仍按内容收缩，只压上限。
- **盘点**：三类宿主基准不同，不能只改一处常量。
  `ShSheet` / `ShDrawer` 10 个业务调用点（组件层 `heightIn(max = 窗口高 − 状态栏)` + 自带 `verticalScroll`）；
  `FragmentDialogSurface(bottomAligned)` 4 处（`heightFraction` 0.6 / 0.85）；
  `setupReadConfigWindow` 13 处（**窗口**高度占屏比 0.35 ~ 1f）。
  项目里原先已有两个 60% 样板：`MoreConfigDialog`（内容区 `screenHeightDp × 0.6`）与
  `SearchSourceStatusDialog`（`SheetHeightFraction = 0.6f`）。
- **落地**：新增唯一真源 `AppDimens.PANEL_MAX_HEIGHT_FRACTION = 0.6f`，三类宿主各自 clamp：
  `ShDrawer` 纵向分支取「窗口高 − 状态栏」与「屏高 × 0.6」的较小值
  （**这条全局 clamp 已按 §20 撤销**，改为调用点按需声明）；
  `FragmentDialogSurface` 仅对 `bottomAligned` 在 modifier 链末尾补 `heightIn(max = 屏高 × 0.6)`；
  `setupReadConfigWindow` 对非居中、非豁免的 `heightFraction` 做 `coerceAtMost(0.6f)`，默认值同步从 0.9f 改为该常量。
  侧边抽屉（`horizontal`）与非贴底的居中弹窗不受影响。
- **豁免**：`ClickActionConfigDialog` 是整屏半透明点击区域设置，新增 `allowFullHeight` 参数并传 `true`，
  保留 `heightFraction = 1f`；`centered = true` 的居中形态不是抽屉，不 clamp；
  `ChangeBookSourceDialog` 等全屏页走 `FragmentDialogSurface` 非贴底分支，不受影响。
- **测量约束**：含 `LazyColumn` / `weight(1f)` 的面板不能改成 `wrapContentHeight`（无限高测量会崩），
  所以这一类保留确定高度，由宿主的 60% 上限兜住；纯 `verticalScroll` 的 `ShSheet` 才真正做到「内容少收缩」。
- **调用点字面值同步**：贴底类里 0.8 / 0.85 / 0.9 的 9 处改成 `0.6f`，避免字面值与实际生效值不符。
  低于 0.6 的 5 处保持原值——最终口径见 §19：只有内容确实超出一屏、需要翻页的才改 60%，
  紧凑面板按内容量保留自己的小值。§18 曾按「有 `ShScrollArea` 即算可翻页」把这 5 处
  全改成 `0.6f`，属二次误判，已撤销。
- **`MoreConfigDialog` 连锁返修**：它原先自己按屏比固定「列表区 = 60% 屏高」，再叠外壳
  16dp 内边距与标题行，面板总高必然超过 60%，新的 clamp 会把底部一截裁掉。改为给外壳传
  `heightFraction = AppDimens.PANEL_MAX_HEIGHT_FRACTION`、列表用 `Modifier.weight(1f)` 吃掉
  扣完标题与内边距的剩余高度（LazyColumn 仍有确定边界），删掉 `PanelHeightRatio` 和
  `Column` / `height` / `fillMaxWidth` / `LocalConfiguration` 四个自写布局 import。
  顺带收掉 §12 记下的「唯一自写高度」。
- **静态校验**：括号净值 0、全 LF、`git diff --check` 干净、新增 import（`LocalConfiguration` /
  `AppDimens`）逐个对应使用点、`setupReadConfigWindow` 新参数插在末尾不影响既有具名调用。
  **未编译、未实机验证**。

### 17. 底栏外观 60% 遗漏补正 + 弹窗左右双重留白收口（同日）

- **底栏外观**：用户追问「底栏外观改成 0.6 了吗」，核查发现
  `NavBarAppearanceSheet` 仍在调用点自算 `screenHeightDp * 0.55f`，传给 `ShSheet` 的
  `Modifier.heightIn(max = …)`。两层 `heightIn` 叠加取更严者，实际封顶 55%，是 §16 的遗漏。
  删掉该 `modifier` 与局部变量，改由 `ShDrawer` 的统一 60% clamp 单独负责；连带删
  `LocalConfiguration` / `heightIn` 两个 import，`dp` 因文件内还有 `2.dp` 之类用法保留。
  **§20 后共享 clamp 撤销**，本页改为显式传
  `maxHeightFraction = AppDimens.PANEL_MAX_HEIGHT_FRACTION`，效果不变、不再有第二道叠加。
  **区分**：`MangaQuickSettingDialog` 的 `heightFraction = 0.55f` 是面板自身期望值低于
  60%，属于 §16「低于 0.6 不动」的合规情形，不是在共享 clamp 之上又叠一道，保持原值。
- **左右留白**：「我的」页卡片左右只有 `AppDimens.panelHorizontalPadding`(12dp)；
  `MoreConfigDialog` / `ReadAloudConfigDialog` 里外壳默认 `contentPadding` 四周 16dp，
  与 `ConfigSettingsScreen` 卡片自带 12dp 叠成 28dp，卡片明显偏窄。修法是只留一层：
  - `ConfigSettingsScreen` 末尾新增可选参数 `sectionCardHorizontalPadding`，默认值仍是
    `AppDimens.panelHorizontalPadding`，透传给 `ConfigSectionCard` 的 `ShSettingsPanel`；
    7 个整页调用点行为零变化。
  - 两个弹窗外壳覆写 `contentPadding`：水平取 12dp、垂直沿用 `AppSpacing.lg`；
    并给列表传 `sectionCardHorizontalPadding = 0.dp`。标题行与卡片左边缘同在 12dp 起笔，
    总左右留白与「我的」页一致。
  - **不能**只把外壳水平归 0：`ShDialogTitle` 自身没有水平内边距，全靠外壳定位，
    归零会让标题贴到面板圆角。本轮只收左右，垂直内边距不动。
- **静态校验**：括号净值 0、`git diff --check` 干净、`getValue` / `setValue` 是委托属性
  必需 import（按末段名扫会误报）、新参数置于末尾且全部调用点具名、`ShSheet` 去掉
  `modifier` 后其余参数仍具名。**未编译、未实机验证**。

### 18. 「低于 0.6 但可翻页」的贴底窗口补齐（同日，用户追问是否漏掉）**【已撤销，见 §19】**

> **本节结论已作废**：用户随后澄清「不能一个屏幕内显示完全、需要翻页的才改成 0.6」，
> 判据是**内容量是否超出一屏**，不是「有没有 `ShScrollArea`」。本节把 5 处紧凑面板
> 一律改成 `0.6f` 的改动已全部回退到 HEAD 原值，下文仅保留排查过程作为反例。

- **首版误判**：§16 把「数值低于 0.6」当成合规小面板、整体不动，判据错了。
  `setupReadConfigWindow` 的 `heightFraction` 是 `setLayout` 的**窗口固定高度**，
  `ReadConfigDialogSurface` 用 `fillMaxSize()` + `ShScrollArea(weight(1f))`，
  内容一律可竖滚；写 0.35 / 0.4 / 0.5 / 0.55 是主动选矮，不是被 clamp 压到 60% 以下。
  按「所有可翻页抽屉统一 60%」，这些都属于应改范围。
- **补齐 5 处**：`AutoReadDialog`(0.4)、`UnderlineWidthDialog`(0.5)、
  `MangaColorFilterDialog`(0.5)、`MangaQuickSettingDialog`(0.55)、
  `MangaEpaperDialog`(0.35) 一律改成 `0.6f`；零新增 import、每处只动一行参数。
  复扫 13 处 `setupReadConfigWindow`，贴底类已全部 0.6f；剩下 `TipConfigDialog`
  (`0.8f, centered = true`) 是居中形态、`ClickActionConfigDialog`(1f) 是整屏豁免。
- **代价**：这类窗口高度固定，内容少时**不会**收缩（不像 `ShSheet` 的按内容测量）。
  其中 `MangaEpaperDialog` 只有一个滑块，0.35 → 0.6 会出现半屏空白；
  若实机觉得空，单独回退这一处即可，不影响其余四处与共享 clamp。
- **仍未纳入（非贴底可翻页抽屉）**：居中对话框的 `maxHeightFraction = 0.85 / 0.9 / 0.92`
  （词典、视频设置、内容搜索、多选、登录、缓存范围）、`BottomNavItemsDialog` 的
  `heightDp = 460.dp`、`TipConfigDialog` 的居中 0.8f；侧边 `ShDrawer` 满高同理。
  `ReadWebSearchPanel` 里 `LazyColumn.heightIn(max = 320.dp)` 是**内容项**上限，
  不是面板高度，抽屉本身仍走 `ShDrawer` 的 60% clamp。
- **静态校验**：括号净值 0、`git diff --check` 干净、零新增 import。**未编译、未实机验证**。

### 19. 最终口径：只有「内容超出一屏、需要翻页」的面板才改 60%（同日，用户澄清）

- **用户原话**：「不能一个屏幕内显示完全需要翻页的改成 0.6」。§16 的「所有可竖滚抽屉」
  与 §18 的「有 `ShScrollArea` 就算可翻页」都把范围放大了：`ReadConfigDialogSurface`
  的滚动容器是**统一骨架**，每个配置弹窗都挂，有没有它不能当判据；要看内容量是否
  真的超出面板、需要滚动。
- **回退 5 处**（全部回到 HEAD 原值，`git diff` 已为零）：`AutoReadDialog`(0.4)、
  `UnderlineWidthDialog`(0.5)、`MangaColorFilterDialog`(0.5)、
  `MangaQuickSettingDialog`(0.55)、`MangaEpaperDialog`(0.35)。这些按内容量选的紧凑
  面板分别是 1 个滑块 / 预览 + 2 滑块 / 6 滑块 / 7 行开关 / 单滑块，撑到 60% 只会
  出现大片空白。
- **固定窗口类 clamp 保留**：`FragmentDialogSurface(bottomAligned)` 的
  `heightIn(max = 60%)` 与 `setupReadConfigWindow` 的 `coerceAtMost(0.6f)` 作用于本来
  就写死高度的窗口，对 <0.6 的窗口不生效，不误伤紧凑面板。
- **`ShDrawer` 的全局 clamp 随后按 §20 撤销**：`ShSheet` 是按内容收缩的，全局 60% 会把
  「内容介于 60%~100% 屏、改前能完整显示」的面板压成需要翻页，阅读菜单「界面」页
  （`ReadStylePanel`）就是被误伤的例子。60% 改为调用点按需声明。
- **注释订正**（零行为改动）：`AppDimens.PANEL_MAX_HEIGHT_FRACTION` 的 KDoc 与
  `setupReadConfigWindow` 的 `@param heightFraction` 各补一句最终判据，明说紧凑面板
  保持自己的 0.35~0.55、别一律写 0.6，避免下次再按「有没有滚动容器」误判。
- **待实机确认**：原先 0.8 / 0.85 / 0.9 的 9 处仍是按「原值大于 0.6」一刀切改成
  `0.6f`，没有逐页核算改前是否真的需要翻页。按内容量粗估，HTTP TTS 编辑（9 个字段）、
  漫画页脚设置（4 组 11 行）、高亮规则编辑（十余个输入框）确实超屏；背景文字配置
  主态（7 行）与几个 `LazyColumn` 列表页在数据少时可能不需要。若用户要求严格按
  「改前是否翻页」判定，再逐页回退并按需给 `allowFullHeight` 豁免。
- **静态校验**：5 个回退文件与 HEAD 逐字节一致、括号净值 0、全 LF、`git diff --check` 干净。
  **未编译、未实机验证**。

### 20. 「界面」页恢复改前高度：60% 改为调用点按需声明（同日，用户追问）

- **问题**：用户问「阅读页设置里面的界面页改之前能正常显示，这个改回去了吗」。
  核查答案：**上一轮回退只覆盖 5 个 `setupReadConfigWindow` 小面板，界面页还没改回去**。
  阅读菜单「界面」(`ReadStylePanel`) 走 `ShSheet` → `ShDrawer` 纵向分支，§16 加的全局
  60% clamp 仍生效；改前上限是「窗口高 − 状态栏」，三组内容（文字 / 翻页动画 / 背景）
  能完整显示，压到 60% 后反而需要翻页。
- **根因**：`ShSheet` 是**按内容收缩**的，`heightIn(max = 60%)` 会把「内容介于 60%~100%
  屏、改前能完整显示」的面板全部截断。固定窗口类（`setupReadConfigWindow` /
  `FragmentDialogSurface`）本来就是写死高度、内容少不收缩，clamp 不误伤；两类不能共用
  一条全局规则。
- **修法**：`ShDrawer` 与 `ShSheet` 各新增末尾可选参数
  `maxHeightFraction: Float = 1f`，纵向分支取 `minOf(窗口高 − 状态栏, 屏高 × 该值)`。
  默认 `1f` 等于恢复改前上限；只有内容确实超出一屏、需要翻页的面板才显式传
  `AppDimens.PANEL_MAX_HEIGHT_FRACTION`。参数插在 `content` **前面**（尾随 lambda 铁律），
  全项目 12 个 `ShSheet` / `ShDrawer` 调用点均为具名参数，零连锁改动。
- **调用点**：`NavBarAppearanceSheet`（7 张卡必然超屏）显式传 0.6f，替换上一轮的
  「交给共享 clamp」写法；`ReadStylePanel` 不传，恢复完整显示并加注释说明原因。
  其余内容少的 `ShSheet` 传不传都一样，保持不动。`AppDimens` 常量 KDoc 与 `ShSheet`
  KDoc 同步改成「两类固定窗口宿主 clamp + `ShSheet` 按需声明」。
- **保留**：`FragmentDialogSurface(bottomAligned)` 与 `setupReadConfigWindow` 的 clamp，
  以及 9 处显式 0.6f 的长面板；这些不随本轮变化。
- **静态校验**：括号净值 0、`git diff --check` 干净、新增 `AppDimens` import 对应使用点、
  `ShDrawer` 的 `LocalConfiguration` 仍被纵向分支使用、`getValue` / `setValue` 是委托属性
  必需 import。**未编译、未实机验证**。

### 21. 全局抽屉上限由 60% 放宽到 80%（2026-12-16）

> 用户原话：「0.8f 就全局放宽，两份文档一起改」。上一批（见当日 memory「底栏外观翻不动」）为「只放宽本页」在 `NavBarAppearanceSheet` 设了局部 `0.8f` 特例；本轮撤销特例，直接把全局真源抬到 80%。

- **需求起因**：底栏外观 7 张卡在 60% 上限下翻不动。第一批只修内容区 `verticalScroll`（M3 `ModalBottomSheet` 不自带滚动）+ 本页局部 0.8f。用户随后明确要全局放宽，故不再维持局部特例。
- **改的是真源，不是逐页**：`ui/theme/AppDimens.kt` 的常量 `PANEL_MAX_HEIGHT_FRACTION` 由 `0.6f` → `0.8f`。它已被 `FragmentDialogSurface(bottomAligned)` 的末尾 `heightIn`、`setupReadConfigWindow` 的 `coerceAtMost`、以及 `MoreConfigDialog` 的 `heightFraction` 引用，改一处即全局跟随。
- **写死 0.6f 的期望值不动**：`setupReadConfigWindow(heightFraction = 0.6f)` 那批（背景文字、HTTP TTS、漫画页脚、高亮规则配置 / 编辑 / 预设 / 分组管理等）传的是调用点**期望值**。新上限 0.8f 下它们不再被压到 60%，但期望值本身仍写 0.6f——按 §19 判据逐页核算内容量，不借本轮一刀切改成 0.8f；紧凑面板（0.35~0.55）本就低于上限，行为不变。居中对话框的 `maxHeightFraction` 不属贴底抽屉，不受影响。
- **底栏外观页特例撤销**：`NavBarAppearanceSheet` 删去局部 `SheetMaxHeightFraction = 0.8f`，改回显式传 `AppDimens.PANEL_MAX_HEIGHT_FRACTION`（现 80%），恢复 `AppDimens` import、清掉「不走全局 / 本页自己的上限」的过时注释。内容区 `verticalScroll` 保留。
- **注释同步**：把描述**全局上限**的注释统一到 80%：`FragmentDialogSurface`（clamp 上限）、`ReadConfigDialogSurface`（`@param heightFraction` / `allowFullHeight` / 窗口 clamp）、`MoreConfigDialog`（外壳裁切临界）、`AppDimens` KDoc。`HighlightPresetRuleDialog` 的 `SheetHeightFraction = 0.6f` 是局部期望值，保留数值，只改「统一最高 60%」措辞。
- **文档同步**：`theme-styles.md` §7.36 加当前值提示、新增 §7.42；本文 §16 加当前值提示、新增本节。两份台账的 60% 历史段落保留不改写，仅以「当前值」提示框 + 新章节指向新口径。
- **校验**：12 处代码替换全部命中一次、括号配平、局部常量零残留、`AppDimens` import 已恢复。**未编译、未实机验证**，交用户 `assembleDebug`。
