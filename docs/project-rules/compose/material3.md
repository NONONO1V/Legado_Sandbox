# Compose UI 规范 — Material 3

> **总则**：Compose 业务界面直用 Material 3。配色取 `MaterialTheme.colorScheme`，排版取 `MaterialTheme.typography`，形状取 `MaterialTheme.shapes`，组件用 M3 原语。目标是用足 M3 的动态色、状态层、导航、浮层与自适应能力，而不是把旧组件逐个换成同名 M3 控件后仍按旧方式取色、取字体、画反馈。
>
> 本文件是 Compose 主题、组件与迁移的首选依据。历史进度与一次性编译修复记录已移除，只保留当前有效的口径；[theme-styles.md](./theme-styles.md) 中的 Sh* 条文仅适用于未迁移的存量页。
>
> 生效范围与执行方式见 [README.md](./README.md)｜目录分层见 [structure.md](./structure.md)｜Review 清单见 [migration-review.md](./migration-review.md)。

---

## 1. 方向与适用范围

- **业务直用 M3**：新页面、新组件直接使用 `androidx.compose.material3`，不再新建 Sh* 包装层，也不以「M3 禁用」约束新代码。
- **用足 M3 特性**：按 §6「用足 M3 特性」清单主动采用 M3 原生能力；确需自绘时先确认 M3 没有等价能力。
- **M3 主题配色**：主题配色编辑页只需选一个「主题色」（seed），由 Material Color Utilities 的 TonalSpot 方案自动衍生日 / 夜两套完整 M3 角色色；`MaterialTheme.colorScheme` 由角色色经官方 `lightColorScheme()` / `darkColorScheme()` 覆盖生成，未显式填写的角色优先取 seed 衍生值、其次回落内置基线（不再回落官方紫色基线），角色明细仍可逐项微调，不读取系统动态色。全应用只保留一份配色（`M3ThemeStore`），不提供多套主题管理或主题包导入导出。未保存过配色时主题色默认 `#F1F1F6`（`M3ThemeRoles.DEFAULT_SEED_COLOR`），日 / 夜默认基线（`baselineLight` / `baselineDark`）即由它衍生，不存在「主题色与角色色各是一套」的割裂。
- **视觉基准**：以 Material 3 规范为准，不贴近上游 View 版；旧 shadcn / Reeden 视觉只描述存量页，不作为新页面的设计依据。
- **主题真源**：主题配色编辑页里的主题色与 M3 角色色驱动 Compose，并经 View 桥同步给存量 View 页面；两侧同源。
- **命名现状**：`ui/shadcn/` 已整体撤销，M3 项目封装统一在 `ui/widget/components/`；业务侧 `Sh*`/`sh*` 调用已清零。界面图标统一用 Material Symbols Rounded（`MsIcons`，`ui/theme/MsIcons.kt`，wght 400、FILL 0 描边态；`material-icons-extended` 已移除），不再依赖 Lucide 的 Compose 包；同一语义只保留一个名称（删除→`Delete`、错误→`Error`、历史/恢复→`History`、下载→`Download`、右箭头→`ChevronRight`）。
- **底栏语义图标**：首页 / 书架 / 发现 / RSS / 我的这组底栏图标用 Material Symbols Rounded 动画矢量（`res/drawable/ic_nav_*.xml`，由 `NavItemIcons.kt` 统一映射）：未选中为描边态（FILL 0）、选中为填充态（FILL 1），切态时 200ms 交叉淡化并轻微放大；底栏、侧栏、外观预览、图标设置页与图标库都必须走该映射，不要另写 `MsIcons.*`。其余页面图标统一从 `MsIcons` 取静态矢量。

## 2. 主题与依赖

- **依赖**：`implementation(libs.compose.material3)` 与 `libs.compose.material3.window.size` 由 Compose BOM（2026.12.00，对应 Material3 1.5.0）统一管理；不在模块内另写版本号或引入平行组件体系。Compose 1.13 的 AAR 要求 `minCompileSdk = 37.1`，`app/build.gradle` 通过 `compileSdkMinor = 1` 满足。
- **统一宿主**：所有 Compose 内容必须位于 `LegadoTheme` 内（[`LegadoTheme.kt`](../../../app/src/main/java/io/legado/app/ui/theme/LegadoTheme.kt)）。`LegadoTheme` 负责组装 `MaterialTheme`、M3 角色色板、自定义字体与墨水屏灰阶；页面不得自行创建 `MaterialTheme(colorScheme = ...)` 绕过。
- **深浅判定**：`M3ThemeRoles.isDark(roles, fallback = AppConfig.isNightTheme)`：优先看 surface / background 亮度，角色没填时跟随应用内日夜模式；不要另读系统 `uiMode`。
- **字体注入**：`LocalAppFonts` 由 `LegadoTheme` 注入，并经 `rememberAppTypography()` 织入 M3 排版档位。
- **动效作用域**：`MaterialTheme.motionScheme` 全局保持默认的 `MotionScheme.standard()`，不整应用切 Expressive。需要增强弹簧动效的组件用 [`ExpressiveMotionTheme`](../../../app/src/main/java/io/legado/app/ui/theme/ExpressiveMotion.kt) 局部包裹：只覆盖 `motionScheme = MotionScheme.expressive()`，`colorScheme` / `shapes` / `typography` 留空继承外层主题。当前启用范围仅主界面底栏（`MainBottomBar`）与设置分段列表（`MySettingsSectionCard` / `ConfigSettingsScreen` / `AboutPreferenceSection`）。不要改用 `MaterialExpressiveTheme`——它的默认色板与形状会覆盖现有主题配色。
- **墨水屏**：`LegadoTheme` 最外层已挂 `Modifier.eInkGrayscale()`，Compose 页面与各窗口自动跟随；不要在页面里重复贴灰阶滤镜。

## 3. 颜色

- **标准取色**：`MaterialTheme.colorScheme.*`。按角色使用：页面底色 `background`、容器 `surface` / `surfaceVariant` / `surfaceContainer*`、文字 `onSurface` / `onSurfaceVariant`、强调 `primary` / `onPrimary`、错误 `error`、分隔 `outlineVariant`。用满 `surfaceContainer*` 分级、`surfaceTint`、`inverse*` 等角色，不要退回单一 `surface`。
- **禁止硬编码**：Composable 体内不要写 `Color(0xFF...)`；`Color.Transparent`、`Color.Black`、`Color.White` 等标准色仅用于透明度、阴影等场景。
- **禁止旁路取色**：`LocalAppColorTokens` / `AppColorTokens` 已删除，任何代码都不再读取。View 侧走 `M3ThemeStore.appColorScheme()` / `AppThemeColors`，阅读浮层走 `readMenuColorScheme()`。
- **对比度**：文字放在容器上时使用成对的 `on*` 颜色，不要用 `surface` 当文字色或凭感觉调 alpha。
- **描边角色**：`M3ThemeRoles.outline` / `outlineVariant` 及其自定义色值保留，描边不走 M3 官方基线；去描边时只去掉组件上的用法，不删除角色本身。

## 4. 字体与排版

- **标准排版**：使用 `MaterialTheme.typography` 的语义档位（`headline*` / `title*` / `body*` / `label*`），不要裸写 `fontSize = X.sp`（阅读正文等随用户字号动态变化的场景除外）。
- **档位标度**：字号标度取 [M3Tokens.TypeScale](../../../app/src/main/java/io/legado/app/ui/theme/M3Tokens.kt)（M3 官方 15 档：label 11/12/14、body 12/14/16、title 14/16/22、headline 24/28/32、display 36/45/57），由 `rememberAppTypography()` 注入。迁移旧字号时 `xs/sm/base` → `bodySmall/bodyMedium/bodyLarge`（数值一致）；`lg/xl/x2l/x3l/x4l` → `titleMedium/titleLarge/headlineSmall/headlineMedium/displaySmall`（取最接近档，接受细微差异）。
- **自定义字体**：统一由 `rememberAppTypography()` 注入，页面只消费排版档位，不自行构造 `FontFamily`。等宽内容（代码、数字读数、时间戳）从 `LocalAppFonts.current.mono` 取字体族。
- **顶栏字号**：`TopAppBar` 标题档位是 `MaterialTheme.typography.titleLarge`；五个主 tab 顶栏形态统一为 M3 小顶栏，不写死字号去凑 View 版的 20sp，也不一页混用多套标题档位。
- **权重**：默认使用 M3 档位自带的字重；确需显式设置时只用 `Medium` / `SemiBold` / `Bold`，避免 `Black`。

## 5. 形状、间距与图标

- **形状**：圆角取 `MaterialTheme.shapes`（`extraSmall` / `small` / `medium` / `large`，M3 默认标度）。全局圆角设置与形状覆盖已移除，页面不要再另设全局圆角开关。需要与 XML 侧同源时走 [`ComposeShapes.kt`](../../../app/src/main/java/io/legado/app/ui/theme/ComposeShapes.kt) 的 `composePanelShape()` / `composeActionShape()`；不要散落新的圆角常量。
- **间距与尺寸**：优先使用 `AppSpacing`（4dp 栅格）/ `AppDimens` 中已有令牌，避免魔法数字；确需新尺寸时先补令牌。
- **图标**：M3 `Icon(imageVector = ...)` + `MsIcons.*`（Material Symbols Rounded 静态矢量）；底栏动画图标用 `NavItemAnimatedIcon`。可点击图标的 `contentDescription` 必须走字符串资源，纯装饰图标传 `null`。
- **触控目标**：可点击区域至少 48×48dp；小图标用外层 padding 或 `Modifier.minimumInteractiveComponentSize()` 扩大命中区，不靠缩小 `clip`。
- **点击反馈**：用 M3 默认 `ripple` state layer，不引入自绘反馈。

## 6. 组件与页面骨架

新页面直接使用 M3 原语，常见组合如下：

| 需求         | M3 写法                                                                                                                                                                                                                                      |
| ------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 页面骨架     | `Scaffold` + `TopAppBar` / 内容区；内容区自行处理滚动与导航条避让，`Modifier.padding(paddingValues)` 消费 `Scaffold` 的 innerPadding                                                                                                         |
| 顶栏         | `TopAppBar`，`colors = TopAppBarDefaults.topAppBarColors(...)` 从 `MaterialTheme.colorScheme` 取色                                                                                                                                           |
| 主/次按钮    | `Button` / `TextButton` / `OutlinedButton` / `FilledTonalButton`                                                                                                                                                                             |
| 图标按钮     | `IconButton` + `Icon`                                                                                                                                                                                                                        |
| 输入框       | `OutlinedTextField` / `TextField`（浮动 label、错误态由 M3 自带）                                                                                                                                                                            |
| 开关与复选   | `Switch` / `Checkbox`；单选 `RadioButton`                                                                                                                                                                                                    |
| 确认弹窗     | `AlertDialog`                                                                                                                                                                                                                                |
| 下拉菜单     | `DropdownMenu` + `DropdownMenuItem`                                                                                                                                                                                                          |
| 文本与图标   | `Text` / `Icon`                                                                                                                                                                                                                              |
| 分割线与容器 | `HorizontalDivider` / `Surface` / `Card`                                                                                                                                                                                                     |
| 设置分组列表 | `SegmentedListItem` + `ListItemDefaults.segmentedShapes(index, count)`（连体圆角、组内 2dp 间距、按压形状过渡；条目区包 `ExpressiveMotionTheme`）                                                                                            |
| 标签与角标   | `AssistChip` / `FilterChip` / `Badge`（配 `BadgedBox`）                                                                                                                                                                                      |
| 进度         | 不确定态加载统一用 `AppLoadingIndicator`（M3 1.5.0 Expressive `LoadingIndicator` 形变波浪）；确定进度用 `LinearProgressIndicator(progress = { ... })`                                                                                        |
| 加载占位     | 首屏/列表加载用 `AppSkeleton` + `SkeletonBox`（600ms 呼吸淡入淡出，替代空列表加转圈）；下拉刷新统一用 `AppPullToRefreshBox`（M3 Expressive 波浪 `LoadingIndicator` 指示器）                                                                  |
| 主界面底栏   | `ShortNavigationBar` + `ShortNavigationBarItem`（M3 Expressive，内容高 64dp；悬浮档外层为左右 20dp 边距的全圆角胶囊，标准档底部留出同值间距使两档图标位置重合，指示器自带展开淡入动效，包 `ExpressiveMotionTheme`）；宽屏切 `NavigationRail` |

- **破坏性确认**：确认按钮文案使用 `colorScheme.error` 标出破坏性，不另造红色常量。
- **下拉菜单**：`DropdownMenuItem` 点击后不会自动收起，`onClick` 内显式把 `expanded` 置回 `false`；菜单容器不要逐处传 `shape`，统一用 M3 默认圆角（`MenuDefaults.shape`，1.5.0 为 `CornerExtraSmall`），否则个别菜单会比其它菜单更圆。**宽度按内容自适应**：普通 `DropdownMenu` 默认即按最宽项伸缩（内部 `width(IntrinsicSize.Max)`），不要加 `fillMaxWidth()`；`ExposedDropdownMenu`（`M3Select` 等选择器）默认等于 anchor 宽，需要脱离时传 `matchAnchorWidth = false`，最小宽度只留 112dp 兜底（M3 菜单下限），不要设 200dp 这类过宽固定下限。
- **溢出菜单**：只在动作 ≥2 时使用；单个动作直接放 `actions` 槽的 `IconButton`。
- **代码框**：行内代码编辑用上游 `CodeView` 经 `AndroidView` 挂载（`setSyntaxPatternsMap(...)` + `TextWatcher` 回写），全屏编辑走 `CodeEditActivity`；不重写语法高亮，也不每帧重置文本导致光标跳到末尾。
- **滚动条**：普通滚动页用 `VerticalScrollbar(state = scrollState)`（[`VerticalScrollbar.kt`](../../../app/src/main/java/io/legado/app/ui/widget/components/VerticalScrollbar.kt)）；整页滚动面板用 `ScrollArea`（[`ScrollArea.kt`](../../../app/src/main/java/io/legado/app/ui/widget/components/ScrollArea.kt)）。
- **加载态**：不确定进度一律用 `AppLoadingIndicator`（颜色默认 `primary`，用 `Modifier.size(...)` 控制大小），不要新增 `CircularProgressIndicator`；首屏列表加载用 `AppSkeleton` 铺贴合真实条目尺寸的骨架（RSS 文章列表、发现列表、搜索结果、首页模块已接入），不要只留空白或空列表底部一个小转圈；下拉刷新由 `AppPullToRefreshBox`（包装 `PullToRefreshBox` + Expressive 波浪 `LoadingIndicator`）承担，不再自绘刷新弧，也不直接调用 `PullToRefreshBox` 的圆形箭头默认指示器。`CircularProgressIndicator` 仅保留给确实带 `progress` 的确定进度环。
- **搜索框**：`AppSearchBar` 用 `Surface`（固定 20dp 圆角 + `tonalElevation = 6.dp`）包 `BasicTextField`（`bodyMedium`、20dp 图标、48dp 最小高、水平 16dp 内边距），清除/提交按钮用 `AnimatedVisibility` 按输入状态渐显；不换成原生 `SearchBar`——后者围绕「展开态全屏搜索 + `SearchBarState`」设计，与本项目「常驻边输边筛」语义不符。`focusRequester` 挂顶层 `modifier` 即可；外边距归组件自己管（`contentPadding` 默认左右 16dp / 上下 8dp），调用方不要再套 `padding(horizontal = …)`；对话框内容区、弹层等容器本身已有水平内边距时传 `PaddingValues(vertical = AppSpacing.sm)`，避免叠加成左右 32dp。所有搜索框（含对话框/弹层内）统一用它，不用 `OutlinedTextField` / `M3Input` 另起样式。
- **主界面导航**：全局抽屉用 `ModalNavigationDrawer` + `ModalDrawerSheet` + `NavigationDrawerItem`（`LocalDrawerState` 在 `MainRoot` 创建并 provide，入口复用 `MyMainActions.onOpenRow` 的 key）；宽屏用 `NavigationRail`，与底栏共享 `BottomBarState`、选中回调与 `navItemIcon`。`calculateWindowSizeClass()` 需 `@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)`。
- **信息反馈**：Compose 主界面用 `SnackbarHost` + `MainSnackbarHost`（`LocalSnackbarHostState` 在 `MainRoot` 单例 provide，五个 tab 共用一条队列），不各挂宿主。
- **顶栏内容映射**：M3 `TopAppBar` 没有 `contentLayout` 槽；标签栏等中间区内容放 `title` 槽（如目录页的「目录 / 书签」`PrimaryTabRow`），用 `Modifier.weight(1f)` 而非 `fillMaxWidth()`，否则溢出按钮被挤出屏幕。

### 项目公共封装（`ui/widget/components/`）

M3 没有直接等价、又承载项目主题能力（面板限高、壁纸透明与状态栏 inset 等）的容器，统一在该目录用 M3 原语重写并命名 `M3*`；新页面仍优先直接使用 M3 原语（`Card`/`TopAppBar`/`AlertDialog` 等）。

| 组件                          | 文件                     | 说明                                                                                                                                                                       |
| ----------------------------- | ------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `M3Button`                    | `M3Button.kt`            | 带前导图标的按钮，内部按变体分发到 M3 按钮族；无图标的按钮直接用 M3 原语                                                                                                   |
| `M3Card`                      | `M3Card.kt`              | 卡片容器：`surfaceContainerLow` 底色、`outlineVariant` 描边、`shapes.medium` 圆角；主题卡片背景图/阴影/描边开关已移除                                                      |
| `M3Dialog`                    | `M3Dialog.kt`            | 居中弹窗：主题面板与 `maxHeightFraction` 限高                                                                                                                              |
| `M3DialogActions`             | `M3DialogActions.kt`     | `RowScope` 按钮行：取消 `TextButton` 居左、确认 `Button` 居右                                                                                                              |
| `M3EmptyState`                | `M3EmptyState.kt`        | 空状态占位（图标 + 标题 + 描述 + 操作），走 M3 排版与取色                                                                                                                  |
| `M3TopBar`                    | `M3TopBar.kt`            | 顶栏：`contentLayout`、壁纸透明、状态栏 inset；`elevated`（深一档）与 `titleBold` 为可选透传参数                                                                           |
| `M3Select`                    | `M3Select.kt`            | 选择器：`ExposedDropdownMenuBox` + 只读 `TextField`，保留 `content: ColumnScope.(dismiss) -> Unit`；菜单 `matchAnchorWidth = false` 按最宽项内容自适应，112dp 最小宽度兜底 |
| `M3MenuChoiceIcon`            | `M3MenuChoiceIcon.kt`    | 菜单项 `leadingIcon` 槽内的单选 / 复选控件：固定 20dp 槽位居中、控件传 null 回调（点击归整行）；`single` 区分单选与复选                                                    |
| `AppLoadingIndicator`         | `AppLoadingIndicator.kt` | 统一不确定进度加载指示器，包装 M3 Expressive `LoadingIndicator`；调用方不必逐文件 `@OptIn`，尺寸用 `Modifier.size(...)` 缩放                                               |
| `AppPullToRefreshBox`         | `AppPullToRefreshBox.kt` | 统一下拉刷新容器：`PullToRefreshBox` + Expressive 波浪 `LoadingIndicator` 指示器；调用方不必逐文件 `@OptIn`                                                                |
| `AppSkeleton` / `SkeletonBox` | `AppSkeleton.kt`         | 骨架屏宿主与占位块：`onSurface` 10% 叠 `surface` 作占位色，600ms 延迟 200ms Reverse 呼吸；同屏只放一个 `AppSkeleton` 共享动画                                              |
| `ScrollArea`                  | `ScrollArea.kt`          | `Box + Column(verticalScroll) + VerticalScrollbar`，保留 `contentPadding`/`state` 与 RTL                                                                                   |

低层兼容类型与样式函数（`M3ButtonVariant`/`M3ButtonSize`/`M3SliderOrientation`/`LocalM3TopBarContentColor`、`m3*Style`/`m3PressIndication` 等）收在 `M3Legacy*` / `M3TypographyStyles` / `M3PressIndication` / `M3WindowBlur` 等文件中，仅供存量调用。

### 用足 M3 特性（不要只做组件换皮）

| M3 特性          | 怎么用                                                                                                                              |
| ---------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| 角色色板         | 只读 `colorScheme` 角色色，用满 `surfaceContainer*` 分级、`surfaceTint`、`inverse*`                                                 |
| state layer      | `Surface(tonalElevation=…)` 表达层级；按压/悬停/聚焦交给默认 `ripple` + `LocalRippleConfiguration`                                  |
| 语义化排版与形状 | `MaterialTheme.typography.*` 全档位、`MaterialTheme.shapes.*`（含 `extraLarge`），不裸写 `fontSize`/`RoundedCornerShape`            |
| 顶栏滚动收起     | `TopAppBar` + `TopAppBarScrollBehavior`；是否收起属产品行为，由页面决定                                                             |
| Snackbar         | `Scaffold(snackbarHost = ...)` + `SnackbarHostState.showSnackbar(...)`，状态与事件分发遵循 [state-events.md](./state-events.md)     |
| 模态底栏         | M3 `ModalBottomSheet` + `rememberBottomSheetState`（只开放 `Hidden` / `Expanded`），自带拖拽关闭                                    |
| 响应式导航       | `ShortNavigationBar` / `NavigationRail` / `NavigationDrawer` 按窗口宽度切换                                                         |
| 语义组件         | `Chip`/`FilterChip`、`SegmentedButton`、`Badge`、`FloatingActionButton`、`PullToRefreshBox`（下拉刷新统一走 `AppPullToRefreshBox`） |
| 动效             | 组件自带动效读 `MaterialTheme.motionScheme`；局部增强用 `ExpressiveMotionTheme`（当前仅底栏与分段列表），不整应用切换               |

- **自绘的边界**：主界面底栏选中态已改为 M3 Expressive 原生 `ShortNavigationBar` + `ShortNavigationBarItem`（指示器形状为 M3 固定全圆角胶囊）；仅底栏背景材质（effectMode 的磨砂/玻璃/实色）由 Haze 承载（`BottomBarHazeSurface`），它是底栏之下的独立背景层。其它自绘限于 M3 无等价能力的部分（竖轴滑块、语法高亮、自定义弹层定位、位图角标）。新增通用 UI 一律先找 M3 原语。
- **主题与 View 同步**：主题编辑器保存的 M3 角色色同时驱动 Compose 与 View 侧取色桥；遇到存量 View 页颜色不一致时，优先检查桥接派生映射，不在 Compose 页私自补色。

## 7. 弹窗、浮层与滚动

### 7.1 弹窗

- **声明式渲染**：Dialog 由 UiState / 宿主状态条件渲染，不在页面里多处散落 `mutableStateOf` 开关。
- **统一用 `AlertDialog`**：标题、正文、确认与取消按钮直接放进对应槽位，按钮顺序遵循 M3（确认在右、取消在左）；`onDismissRequest` 只负责关窗，确认回调不自动关窗。
- **长正文不套两层滚动**：`AlertDialog` 的 `text` 槽本身不滚动。放 `Markdown` / `LazyColumn` 时只用 `Modifier.heightIn(max = ...)` 限高，禁止再套 `Modifier.verticalScroll(...)`。
- **命令式弹窗外壳**：窗口里装 `ComposeView` 时，基类必须用 `androidx.activity.ComponentDialog`（或 Fragment），不能用平台 `android.app.Dialog`——平台窗口没有 `ViewTreeLifecycleOwner`，`ComposeView` attach 即崩。
- **弹窗限高**：`AppDimens.PANEL_MAX_HEIGHT_FRACTION = 0.6f` 是多面板共用的全局上限；只想放宽单个面板时在调用点定义局部 `private const val` 传 `maxHeightFraction`，不改全局常量。

### 7.2 滚动与列表

- 纵向长列表用 `LazyColumn`，`items()` 必须提供稳定 `key`；内容少、需整页滚动的表单用 `Column + verticalScroll(rememberScrollState())`。
- **禁止同向嵌套滚动**：不把 `LazyColumn`、`Markdown` 或另一个 `verticalScroll` 放进外层 `verticalScroll`；需要局部滚动时给滚动容器明确的高度上限（`heightIn(max = ...)` 或 `weight`）与独立的 `ScrollState`。
- **模态底栏内容自己滚**：M3 `ModalBottomSheet` 的内容 Column 不自带滚动。用 `maxHeightFraction`（内部 `fillMaxHeight(fraction)` 锁高）且内容超一屏时，内容 Column 必须自己加 `Modifier.verticalScroll(rememberScrollState())`——不能用 `LazyColumn`（无限高度套 LazyColumn 在测量阶段崩）。
- 需要 scrollbar 时把内容与 `VerticalScrollbar` 放进同一个 `Box`，传入同一个 `ScrollState`。`ScrollArea` 内部的滚动条用 `Box(matchParentSize())` 包裹，使它只匹配内容高度、不参与撑高。
- 底部内容避让：可滚动列表通过 `contentPadding` 补底栏与导航条高度；整页固定按钮只给按钮区加 `navigationBarsPadding()`。

## 8. 从旧页面迁移

按页面逐个迁移，保持业务行为与 API 契约不变。迁移页里如仍见 `BasicText`，多为读 `TextStyle`（固定字号 + 自定义字体）的纯文本，属可保留边界；取色必须已走 `MaterialTheme.colorScheme`。

### 8.1 迁移步骤

1. **主题**：确认页面在 `LegadoTheme` 内，删掉自己创建的 `MaterialTheme` 或配色包装。
2. **颜色**：`LocalAppColorTokens.current.*` → `MaterialTheme.colorScheme.*`；删掉 `Color(0xFF...)` 与 `colorResource(R.color.*)` 旁路。
3. **排版**：`ReedenTypeScale.*` / `sh*Style()` / 手写 `fontFamily` → `MaterialTheme.typography.*`；代码与等宽读数保留 `LocalAppFonts.current.mono`。
4. **形状**：`tokens.radius` / `tokens.cardRadius` → `MaterialTheme.shapes.*`；需要与 XML 同源时用 `composePanelShape()` / `composeActionShape()`。
5. **组件**：按语义选择 M3 原语（见下表），迁移后删除对应的 Sh* import 与组件包装。
6. **交互**：使用 M3 默认点击反馈；删掉业务层自定义 press indication 与旧 `LocalAppColorTokens` 依赖。
7. **弹窗与滚动**：按 §7 检查弹窗外壳、长 Markdown 限高与滚动嵌套。
8. **收尾**：清理未使用的 import 与旧包装；静态核对 import 包路径、括号配对、调用签名与资源消费方；新增 import 必须与项目实际版本的源码或仓库既有用法交叉核对。不为保留旧视觉而新建平行组件。

### 8.2 对照表

| 旧写法                                  | M3 目标                                                                                     |
| --------------------------------------- | ------------------------------------------------------------------------------------------- |
| `ShTopBar` / `PageTopBar`               | `TopAppBar`；需壁纸/inset/中间区时用 `M3TopBar`（标签栏放 `title` 槽）                      |
| `ShButton`                              | 带图标用 `M3Button`；无图标用 M3 按钮族                                                     |
| `ShIconButton`                          | `IconButton`                                                                                |
| `ShInput`                               | `OutlinedTextField` / `TextField`（保留 `TextFieldState` 时用 `DecorationBox` 方案，见 §9） |
| `ShDialog` / `ShAlertDialog`            | `M3Dialog` / `AlertDialog`                                                                  |
| `ShDialogActions`                       | `M3DialogActions`（取消左/确认右）                                                          |
| `ShDropdownMenu` / `ShDropdownMenuItem` | `DropdownMenu` / `DropdownMenuItem`                                                         |
| `ShSwitch` / `ShCheckbox`               | `Switch` / `Checkbox`                                                                       |
| `ShCard`                                | `M3Card` / `Card` / `Surface`                                                               |
| `ShEmpty`                               | `M3EmptyState`（空状态文案不可留空，否则页面一片空白）                                      |
| `ShIcon`                                | `Icon`（`imageVector = MsIcons.*`）                                                         |
| `ShTabs`                                | `PrimaryScrollableTabRow` / `PrimaryTabRow` + `Tab`（需 `ExperimentalMaterial3Api` OptIn）  |
| `ShLineTabs`                            | 原生 `TabRow` / `PrimaryTabRow` + `Tab`                                                     |
| `ShScrollArea`                          | `ScrollArea` / `LazyColumn` / `Column + verticalScroll` + `VerticalScrollbar`               |
| `ShProgress` / `ShSpinner`              | `LinearProgressIndicator` / `CircularProgressIndicator`                                     |
| `M3Sheet`                               | M3 `ModalBottomSheet` + `rememberBottomSheetState`（只开 `Hidden` / `Expanded`，签名不变）  |
| `M3Badge`                               | 原生 `Badge`（`containerColor` / `contentColor` 均为公开参数）                              |

## 9. 常见编译与运行时坑

### 9.1 实验 API 与 import

- **实验 API**：`TopAppBar`、`PrimaryTabRow` 等带 `@ExperimentalMaterial3Api`，需文件级 `@file:OptIn(ExperimentalMaterial3Api::class)`（写在 `package` 之前）。`ExposedDropdownMenuBox` / `menuAnchor` / `ExposedDropdownMenu` 同理。
- **成员方法禁止 import**：`PaddingValues.calculateTopPadding()` / `calculateBottomPadding()` 是成员方法，不需要也不能 import（误加即 `Unresolved reference`）；`calculateStartPadding(layoutDirection)` / `calculateEndPadding(layoutDirection)` 仍是扩展函数，须 import。
- **作用域成员与扩展函数**：Material3 1.5.0 起 `ExposedDropdownMenu` 是 `ExposedDropdownMenuBoxScope` 的顶层扩展函数，需要显式 `import androidx.compose.material3.ExposedDropdownMenu`（旧版本是作用域成员、不能顶层 import；以项目当前依赖版本为准）。`matchParentSize` 是 `BoxScope` 成员、`weight` 是 `RowScope`/`ColumnScope` 成员，均不能顶层 import。
- **包名易混**：`RippleAlpha` 在 `androidx.compose.material.ripple`（不在 `material3`）；`asImageBitmap` 在 `androidx.compose.ui.graphics`；`WindowInsets` 在 `androidx.compose.foundation.layout`（不在 `ui.unit`）；`CircleShape` 在 `androidx.compose.foundation.shape`（不在 `ui.graphics`）。
- **`weight` 是 `RowScope`/`ColumnScope` 成员**：不能顶层 import。

### 9.2 组件 API 与槽位

- **函数类型参数不可具名**：Kotlin 不允许对函数类型形参用具名参数，调用 slot 时按位置传参。
- **M3 按钮 content 是 `RowScope` lambda**：抽成 `@Composable () -> Unit` 变量后要写 `content = { label() }`，直接 `content = label` 报 `Argument type mismatch`。
- **`Card` 无 `contentPadding`**：M3 1.4.0 的 `Card` content 是纯 `ColumnScope`，内边距由内部 `Column` 自控，传 `contentPadding` 报未解析。
- **`TabRow` 的 tabs 不是 `RowScope`**：不能对 `Tab` 用 `Modifier.weight`，靠 `TabRow` 自身均分。
- **底栏图标不能被 `icon = {}` 吞掉**：`ShortNavigationBarItem` 的 `icon` 槽必填，留空会连内置图标一起消失、底栏只剩文字。填回 `Icon(navItemIcon(item.key))`，着色交 `ShortNavigationBarItemDefaults.colors`（Top 图标位的选中标签色参数是 `selectedTextColorTopIconPosition`），角标用 `BadgedBox` + `Badge`。
- **`ShortNavigationBar` 不能套紧宽度约束**：1.5.0 的 `EqualWeightContentMeasurePolicy` 用 `constraints.constrain(Constraints.fixed(itemWidth))` 算每项宽度。外层容器给的是松约束，但调用方给栏本身传 `Modifier.fillMaxWidth()` / `width(...)` 会把栏约束收紧为 `minWidth == maxWidth`，`Surface(propagateMinConstraints = true)` 再把 `minWidth` 透传给内部 `Layout`，把每项撑回整条栏宽、后续项被裁掉，症状是底栏只显示第一项。调用方不要传宽度 modifier，栏宽由组件自己按 `maxWidth` 撑满；只传 `Modifier.height(...)` 定高不影响宽度。
- **单选改 `RadioButton`**：选中态用 `RadioButton(selected, onClick)` 表达，删自绘勾选圈与三态着色；禁用态交给 `enabled` 原生处理。整卡可点时与按钮复用同一 `onClick`。
- **设置行用原生 `ListItem`**：`ListItem(supportingContent/leadingContent/trailingContent/colors, modifier) { 主文案 }`，主文案走**尾部 `content` lambda**（1.5.0 起旧的 `headlineContent = …` 命名参数重载已弃用，不要再写）。行高交给 M3（单行 56dp / 带副标题 72dp），不读旧的两档常量。颜色在 `Text` 的 `style` 上显式覆写（`ListItemDefaults.colors` 的 headline 色会被显式 style 盖掉）。`ListItem` 无 `onClick`，点击/长按靠 `Modifier.combinedClickable` 挂在 `modifier` 上。
- **滑条用 `SliderState` 重载**：`Slider(state = rememberSliderState(value, steps, trackRange = range), onValueChange = { sliderState.value = it; … })`；旧的 `Slider(value = …, valueRange = …)` 重载已弃用。`rememberSliderState` 的 `steps` / `trackRange` 只在首次记住，区间随数据变化（时长、章节页数、取值范围）时用 `key(...)` 包住并重建状态；`rememberSliderState` 不会像旧重载那样自动回写外部值，外部值变化需显式 `sliderState.value = 当前值`，`onValueChange` 内也要同步写 `sliderState.value`。
- **`Badge` 尺寸固定**：原生 `Badge` 有内容时固定全胶囊、横 padding 4dp、最小高 16dp、文字 `labelSmall`；需要其它字号只能在 `Text(style=…)` 里覆写，内边距/`cornerRadius` 定制无法保留。
- **`DropdownMenuItem` 选择控件**：菜单里的单选 / 复选统一走 `leadingIcon = { M3MenuChoiceIcon(checked = …) }`（复选传 `single = false`）：内部 20dp 槽位（对齐 M3 `ItemLeadingIconSize`）居中画 `RadioButton(onClick = null)` / `Checkbox(onCheckedChange = null)`，点击交给整行 `DropdownMenuItem`。不要直接写 `RadioButton(selected, onClick = {})`——非空回调会叠 `minimumInteractiveComponentSize()`（48dp），而 `Checkbox(onCheckedChange = null)` 只有 18dp，单选行会比复选行 / 普通图标项多出一截左缩进、文字错位、行高被撑大。

### 9.3 布局、测量与滚动

- **方向约束顺序**：`Modifier.widthIn(max = ...)` 必须写在 `fillMaxWidth()` 之前，否则精确约束会把上限锁死。
- **`AlertDialog` 文本槽**：只放普通 `Column` / 单层文本；放 `LazyColumn` 或 `Markdown` 时只限高，见 §7.1。
- **`AndroidView` 更新**：`CodeView` 的 `update` 只在外部整体替换文本时 `setText`，否则光标与选区被重置到末尾。
- **`PopupWindow` 高度**：内容层要主动回报自然高度——用 `Modifier.layout` 以上限（屏幕 1/3）量一次，`minWidth` 给 0 让内层 padding 扣掉边距，量完必须 `placeable.place(0, 0)`；窗口高度初值给 1px，宿主再 `update(MATCH_PARENT, height)` 钉高度。判据用「窗口高度 ≠ 内容高度」而非「内容是否变化」。
- **`PopupWindow` 位置**：edge-to-edge 宿主里浮窗不自动落在输入法上方，`Gravity.BOTTOM` 贴的是窗口底边。用 `showAtLocation(rootView, Gravity.BOTTOM, 0, imeHeight)` 往上抬；输入法高度只认宿主 insets 回调的 `imeHeight`，不要用 `getWindowVisibleDisplayFrame` 反推（可见区域在输入法收发时会来回跳，误判收起会把浮窗 dismiss）。
- **输入框外壳保留 `TextFieldState`**：自绘输入改 M3 外观时不要换成 `TextField(value/onValueChange)` 的 String 重载——那会丢语法高亮、光标处插字、跨 Tab 状态存活。用 `BasicTextField(state = …)` 的 `decorator` 调 `TextFieldDefaults.DecorationBox`，`interactionSource` 在 decorator 外 `remember`；语法高亮走 `outputTransformation`（与 `visualTransformation` 正交）。
- **`MaterialTheme.typography` 是 `@Composable` 读取**：不能放进 composable 函数的默认参数；需要默认档位时用 `TextStyle.Default`，由调用点在 composable 上下文显式传档。
- **沉浸式阅读浮层**：注入的自定义 `ColorScheme` 经 `toColorScheme()` 只映射 primary，`primaryContainer` 会回落官方基线色，在护眼/深色背景上跳色。激活态用 `primary/onPrimary`，不用 `primaryContainer/onPrimaryContainer`。

### 9.4 手势与状态层

- **Chip 长按**：Chip 内置 `Surface(onClick)` 的 clickable 会 consume down，常规 detector 拿不到。短按留给 `onClick`（含连点节流），长按用 `Modifier.chipLongPress` 内 `awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }` 抢先拿 down、`withTimeoutOrNull(400L)` 判定；长按成功后 tapgesture 直接 return，短按/长按天然互斥。
- **`M3Slider` 竖轴**：M3 1.4.0 的 `VerticalSlider` 是 internal，公开 `Slider` 无稳定竖向 API，竖轴亮度条保留自绘手势。外观对齐 Expressive token（16dp 轨道、4×44dp 胶囊拇指）；沿轨道方向的 offset clamp 按 `thumbWidth`（4dp）算，不能用 44dp 的横向尺寸。
- **原生控件的 ripple**：`IconButton`/`ListItem` 等自带 state layer；在按钮 `modifier` 上叠 `pointerInput { detectTapGestures(onLongPress = …) }` 补长按时，单击仍由原生按钮受理，不再自绘按压色。

### 9.5 批量迁移判据

- **删 import 的正则必须整行锚定**（`^import [\w.]+\r?$`），否则 `import ...ShButton` 会把 `...ShButtonSize` / `ShButtonVariant` 的前缀截断。
- **判断符号是否仍被使用**要同时匹配 `(` 和 `{` 两种调用形式（尾随 lambda 如 `ShCard {`），否则误删在用的 import。
- **新增 composable 必须做反向检查**：只查「import 了没用」会漏掉「用了但没 import」。反向扫描要把 `import xxx.*` 通配符计入已导入，否则 `Box`/`Column`/`Row`/`Spacer` 大量误报。漏 import 的连锁报错是 `Unresolved reference` 后跟 `@Composable invocations can only happen from the context of a @Composable function`。
- **共用组件改动先数调用点**：`M3TopBar` / `M3Card` 等几十处调用的组件，优先在页面级收敛，避免改全局默认值误伤；只有调用点极少时才动组件本身。
- **静态校验**：批量改完后核对括号配平、纯 LF、`git diff --check`、悬空 import 与已删符号残留；含 `${}` 模板的字符串会让粗略括号校验器误报，与 `git show HEAD:` 对比确认是否历史遗留。

## 10. 相关文档

- 总纲与执行方式：[README.md](./README.md)
- 目录结构与分层：[structure.md](./structure.md)
- 主题与样式（含存量 Sh* 规则）：[theme-styles.md](./theme-styles.md)
- 状态、事件与弹窗声明式：[state-events.md](./state-events.md)
- 迁移 Review 清单：[migration-review.md](./migration-review.md)
- 无障碍：[accessibility.md](./accessibility.md)
