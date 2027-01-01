# Compose UI 规范 — 主题与样式

> **定位**：本文规定 Compose 界面的主题与样式口径——取色、尺寸、图片、字体、文案、动画、顶栏、主题切换、点击反馈、墨水屏、列表与弹层。组件选型与 M3 用法见 [material3.md](./material3.md)，目录分层见 [structure.md](./structure.md)。
> **现行口径（2026-12-15 起）**：业务直用 Material 3。配色取 `MaterialTheme.colorScheme`（由主题配色的主题色 seed 自动衍生的 M3 角色色生成，可逐项微调），排版取 `MaterialTheme.typography`，形状取 `MaterialTheme.shapes`。`Sh*` 自绘层与 `AppColorTokens` / `LocalAppColorTokens` 已整体删除，本文不再描述它们的用法。
> **生效范围与执行方式**见 [README.md](./README.md)；老代码迁移对照见 [migration-review.md](./migration-review.md)。历史迁移过程与一次性方案归 [`docs/archive/`](../../archive/)，不在本文维护。
> **最后更新**：2026-12-22（按当前代码重写：剔除已删的 Sh*/token 体系与历史批次记录，动画档位对齐 M3 MotionTokens）

---

## 7. 主题与样式

### 7.1 颜色使用

- **唯一标准**：Compose 业务代码取 `MaterialTheme.colorScheme.*`，由 `M3ThemeRoles` 经 `resolveColorScheme(isDark)` 生成；`LegadoTheme` 负责装配，页面不自建 `MaterialTheme(colorScheme = ...)`。
- **禁止**在 Composable 体内写 `Color(0xFFxxxxxx)`，也禁止 `colorResource(R.color.xxx)` 绕过主题系统。例外：`Color.Transparent` / `Color.Black` / `Color.White` 等标准色可用于透明度与阴影。
- **语义色**（success / warning / info / special）走 `CommonPageColors.kt` 的 `pageSuccessColor()` / `pageWarningColor()` / `pageInfoColor()` / `pageSpecialColor()`；页面内需要新语义色时先在该文件加一档，不要在调用点写色值。
- **容器色**走 `CommonPageColors.kt` 的语义函数（见 §7.15），不自行拼 `alpha` 透明色。
- **弹窗内容限高**：`AlertDialog` 的 `text` 槽本身不滚动；放 `Markdown` / `LazyColumn` 时只用 `heightIn(max = …)` 限高，禁止再套 `verticalScroll`——外层滚动给内层列表无限高度约束，会抛 `IllegalStateException`。
- **View 侧**：取色走 `M3ThemeStore.appColorScheme()` / `AppThemeColors`（折算 `@ColorInt`），阅读浮层走 `readMenuColorScheme()`；两侧与 Compose 同源，不各取各的。

### 7.2 魔法数字

- **尺寸令牌**：dimens 集中定义在 `ui/theme/AppDimens.kt`（`AppDimens`），间距用 `AppSpacing`（4dp 栅格：xxs 2 / xs 4 / sm 8 / md 12 / lg 16 / xl 20 / xxl 24 / xxxl 32）。禁止在 Composable 体内裸写 `16.dp` / `12.dp` 这类魔法数字；新增尺寸先补令牌。
- **圆角**：取 `MaterialTheme.shapes`（`extraSmall` / `small` / `medium` / `large`，M3 默认标度）。不再提供全局圆角设置或 `MaterialTheme.shapes` 覆盖；需要与 XML 侧同源时走 `ComposeShapes.kt` 的 `composePanelShape()` / `composeActionShape()`。
- **动画参数**：时长与曲线只取 `M3Motion`（见 §7.6），禁止调用点随手 `tween(200, ...)`。
- **图标尺寸**：`AppIcons` 三档——`sm` 16dp（行内小图标、输入框前后缀）/ `md` 20dp（列表项前后缀、顶栏图标）/ `lg` 24dp（底栏、独立操作、卡片内大图标），线宽 `strokeWidth` 2dp。禁止裸写 `size = 18.dp`。

### 7.3 图片加载

> **技术选型**：统一用 Glide（存量栈），不引入 Coil / Fresco 第二套框架；换框架属架构级决策，禁止单 PR 局部混用。

- **统一封装**：书籍/分组封面走 `AppBookCover`（`ui/widget/components/`，取图优先级：封面图集 → 真实图片 → HTML 模板封面 → 默认封面）；一般图片（订阅源 / 书源图标等）走 `AppImage`。两者内部用 Glide 的 **Drawable 链路**（`RequestBuilder<Drawable>`，不 `asBitmap()`），显式 `override(widthPx, heightPx)` 按控件尺寸降采样，用自持 `CustomTarget<Drawable>` + `AppDrawablePainter` 渲染。
- **为什么 Drawable**：`asBitmap()` 对 GIF / 动画 WebP 只解第一帧。拿到 `Animatable` 后必须 `setVisible(true, true)` + `start()`，Compose 侧没有 ImageView 代劳。
- **必须**：取消时 `clear()` target；页面滑走后 Glide 继续解码就是白烧内存和 CPU。
- **禁止**：在 Composable / ViewModel 里手写 `BitmapFactory.decode...` 塞 `Image()`，缓存、采样率、请求去重、取消全要自己维护；禁止业务侧直用 glide-compose 的 `GlideImage`（绕开统一取消、动图开播与降采样）。
- **边界**：封装组件管的是**网络 / 路径 / 资源 id 的图片加载**，不是所有 `Image`。`painterResource` 矢量图标、`ImageVector`、内存 `ImageBitmap`、已由 `AppDrawablePainter` 包好的 `Drawable`，直接用 `foundation.Image`；带 tint 的图标走 M3 `Icon`。
- **无网络图兜底**：只用本地占位资源时走 `AppImage(model = null, placeholderRes = ...)`，不经 Glide 加载分支；`placeholderRes` 经 `ContextCompat.getDrawable` 取，兼容 `<adaptive-icon>`。
- **本地文件原地重写**（路径不变、内容变）：走 `AppImage(cacheKey = "路径:长度:修改时间")`，参数参与 `LaunchedEffect` key 并转成 Glide `ObjectKey` 签名，等价于旧 `signature(...)`。

### 7.4 字体与排版

- **标准**：用 `MaterialTheme.typography` 的语义档位（`headline*` / `title*` / `body*` / `label*`），禁止裸写 `fontSize = X.sp`（阅读正文随用户字号动态变化的场景除外）。档位标度取 `M3Tokens.TypeScale`（M3 官方 15 档），由 `rememberAppTypography()` 注入。
- **自定义字体**：由 `LocalAppFonts` 经 `rememberAppTypography()` 织入 M3 排版档位，页面只消费档位、不自行构造 `FontFamily`。等宽内容（代码 / 数字读数 / 时间戳）从 `LocalAppFonts.current.mono` 取。
- **权重**：用 M3 档位自带字重；确需显式设置只用 `Medium` / `SemiBold` / `Bold`，避免 `Black`。
- **顶栏标题**：`TopAppBar` 标题档位为 `MaterialTheme.typography.titleLarge`，不写死字号去凑旧 View 版的 20sp，也不一页混用多套档位。
- **不再内置字体**：不往 `res/font` 加文件，字形与全角标点宽度由系统字体决定，机型间细微差异是刻意取舍。

### 7.5 字符串资源规范

- **必须**：所有用户可见文案通过 `stringResource(R.string.xxx)` 获取，禁止在 Composable 内硬编码中文。"用户可见"包括 `contentDescription`（图标无障碍描述同样禁止硬编码，见 [accessibility.md](./accessibility.md) §15）。
- **禁止**在 ViewModel 里拼接展示文案（如 `"已复制" + item.name`）。ViewModel 只发数据，文案拼接在 UI 层完成。
- **命名**：简洁可读，允许缩写或分层前缀（斜杠表示层级），如 `theme_title`、`config/theme/list_empty`。用户可见文案改动须同时维护 `values/` 与 `values-zh/` 两份。
- **例外**：纯调试 `Log` 消息、`TODO` 注释中的文案不需要走资源；纯数字角标 `count.toString()` 不走 `stringResource`（无需翻译）。

```kotlin
// ❌ 违规
Text("已复制 ${theme.name}")

// ✅ 正确
Text(stringResource(R.string.theme_copied, theme.name))
```

### 7.6 动画规范

> 现行时长与曲线取 M3 `MotionTokens`（`ui/theme/M3Tokens.kt` 的 `M3Motion`）。`AppMotion` 是兼容别名（旧名指向 M3 数值，供存量调用），**新代码直接用 `M3Motion`**。
>
> 组件自带动效由 `MaterialTheme.motionScheme` 决定：全局默认 `standard`，仅底栏与设置分段列表经 `ExpressiveMotionTheme`（`ui/theme/ExpressiveMotion.kt`）局部切到 `expressive`，见 [material3.md](./material3.md) §2。自绘动画仍从 `M3Motion` 取时长与曲线。

#### 7.6.1 时长与曲线档位（强制）

- **时长**：从 `M3Motion` 选档——`DurationShort2`(100ms) / `Short3`(150ms) / `Short4`(200ms) / `Medium1`(250ms) / `Medium2`(300ms) / `Long1`(450ms)。按用途取：微交互 100~~150ms、展开收起 200~~250ms、页面级转场 300~450ms。**禁止**调用点写档位外字面值。
- **曲线**：`M3Motion.standard`（通用状态变化）/ `standardDecelerate`（进入）/ `standardAccelerate`（退出）。**禁止**手写帧循环或散落自定义 `CubicBezier` / `keyframes`。
- **弹性动画**：自绘弹性动画统一 `SpringSpec(stiffness = Spring.StiffnessMediumLow)`，禁止调用点随手传 stiffness / dampingRatio；M3 组件自带的弹簧动效由 `MaterialTheme.motionScheme` 提供，不在调用点另配。
- `Animatable` 手动驱动（手势联动等）必须在 `DisposableEffect` 的 `onDispose` 里 `cancel()`。

#### 7.6.2 动画属性选择（性能相关）

- 位移、缩放、旋转、透明度**必须**走 `graphicsLayer` / `Modifier.alpha` / `Modifier.scale`，禁止对参与 layout 的属性（`padding`、`size`、modifier 链上的 dp 值）逐帧动画。
- 高度展开/收起（必须动 layout 的场景）优先 `AnimatedVisibility` + `expandVertically/fadeIn`，其次 `animateContentSize`；禁止 `animateDpAsState` 逐帧改 `height = x.dp` 的裸写法。

#### 7.6.3 无限动画生命周期（强制）

- `rememberInfiniteTransition` **必须**传 `label` 参数（无障碍可感知，离开 composition 自动取消）。
- 无限动画离开 composition 即停（`AnimatedVisibility` 退出分支要覆盖到）。禁止 `LaunchedEffect` 里 `while(true) { delay(16); ... }` 自转。

#### 7.6.4 系统"减少动态效果"（强制）

- 读 `Settings.Global.ANIMATION_SCALE`，经 `CompositionLocal`（`LocalAnimationScale`，Application 初始化读一次 + `ContentObserver` 监听）下发；`DisposableEffect` 里反注册 observer。
- `scale < 0.5f` 时装饰性动画（骨架呼吸、形变加载指示器、背景流动）时长归零直接 snap 到终态；功能性动画（页面进出场）保留。
- **禁止** Composable 内直接读 `Settings.Global`（ContentResolver IPC 不能进 composition 热路径）。

### 7.7 顶栏（TopAppBar）统一规范

- **必须**：Compose 页面用 M3 `TopAppBar`，`colors = TopAppBarDefaults.topAppBarColors(...)` 从 `MaterialTheme.colorScheme` 取色（见 [material3.md](./material3.md) §6）。**顶栏容器色与页面背景同色**：统一取 `MaterialTheme.colorScheme.background`（或 `pageTopBarColors()` 返回的 `PageTopBarColors`，默认同色，壁纸 / 沉浸下透明），不要用 `surfaceContainer` 等分层色把顶栏抬高；主界面各 tab 与普通二级页同一口径。
- **禁止**在调用点硬编码 `MaterialTheme.colorScheme.secondary` 作顶栏容器色，或自行拼投影。顶栏不投阴影——主界面分页左右滑动时相邻顶栏的侧阴影会在交界处叠成一条竖直暗线。
- **标题档位**：`MaterialTheme.typography.titleLarge`（见 §7.4）；**图标尺寸** `AppIcons.md`（20dp，见 §7.2）。
- **浮层**：`AlertDialog` / `ModalBottomSheet` 的标题行由组件自带，不另配顶栏。浮层内禁止用 `pageTopBarBackground` modifier。
- **中间区内容**：M3 `TopAppBar` 没有 `contentLayout` 槽；标签栏等中间内容放 `title` 槽，用 `Modifier.weight(1f)` 而非 `fillMaxWidth()`，否则溢出按钮被挤出屏幕。
- **View 体系**：页面/弹窗顶栏继续走 `TitleBar` + `TitleBarConfig.applyTopBarConfig()`；前景色统一走 `resolveTopBarContentColor(...)`（`ui/widget/TitleBarConfig.kt`），标题、菜单、搜索框、返回图标同色并跟随顶栏实际底色（含壁纸层逐层合成）。`skipTopBarConfig` 是有意跳过统一主题的设计声明，不要顺手"接入"。

### 7.8 主题切换与页面重建

> 背景：日夜切换经 `AppCompatDelegate.setDefaultNightMode` 触发系统级再启动，或 `Activity.recreate()` 原地重建时，重建出的 Compose 实例存在「首帧正常、随后 snapshot 写入不再驱动重组」的缺陷；全新 `startActivity` 路径健康。参考实现见 `ui/main/MainActivity`（`recreate()` 接管 + `RECREATE_IGNORE_MS = 2000L` + `isLateRecreateEcho()` 状态比对）。

- **必须**：主题切换需重建页面时，接管 `recreate()` 为「销毁 + 全新 `startActivity`」——新实例在前、`finish()` 旧实例；禁止直接 `super.recreate()` / `Activity.recreate()`。
- **必须**：保留防重入守卫（`recreatePending` + `isFinishing`/`isDestroyed`）与进程级一次性标记（`freshRestartPending`）；重建广播须被「重启时刻 + 2s 宽限」拦截，且宽限窗只对**主题状态未变**的请求生效——状态已变的是用户新一次切换，必须放行。
- **必须**：接管 `recreate()` 的主界面在 manifest 挂 `AppTheme.Main`（`windowDisablePreview = true`），避免重启期间启动窗口闪一屏与当前主题不符的底色。
- **必须**：系统以「原地 relaunch」路径重建（字体大小 / 显示大小变化、低内存恢复）会带 `savedInstanceState` 进来，与页面新建的 adapter 打架导致切 Tab 整页空白。这类页面在 `onCreate` 识别 `savedInstanceState != null`，走 `super.onCreate(null)` + 全新启动；一次性标记必须是**进程级字段**（放 intent extra 会随系统 ActivityRecord 回传，永远消费不掉）。
- **优先方向**：纯 Compose 页面的主题切换优先「状态驱动、不重建」——主题色作为可观察状态直接更新，Compose 自身重组重绘，从根上避开重建路径。
- **排查**：「配置切换后控件点击无反应、整页不刷新」时按三探针定性：① 输入是否到达 ② snapshot 是否写入 ③ 重组是否触发；①②通而③不触发即为重建路径问题，按本节改造，不要堆「手动刷新」补丁。

### 7.9 点击反馈（强制）

- **M3 页面**：用 M3 默认 `ripple` state layer，不引入自绘反馈（见 [material3.md](./material3.md) §6）。
- **关键结论**：靠重组驱动的形变（缩放、颜色态）在快速点击时会因按下与抬起落进同一帧而「轻点没反应」；ripple 在绘制层生效、不依赖重组，无此问题。
- **自定义按压形变**：统一 `interactionSource` + `collectIsPressedAsState()` 读按压态，形变走 `graphicsLayer` / `Modifier.scale`（§7.6.2），时长用 §7.6.1 的 100~150ms 档；禁止在 `pointerInput` 里手写按下/抬起检测实现按压效果。
- **裸手势行**：`detectTapGestures` 一类自绘手势不走 `clickable`，不产生 `InteractionSource` 也不挂 Indication，按下时绘制层什么都不画。需要按下态时调用方 `remember { MutableInteractionSource() }`，挂 `Modifier.indication(source, ripple(...))`，并在 `onPress` / `tryAwaitRelease()` 里 emit Press / Release / Cancel。
- **触控目标** ≥ 48×48dp（见 [accessibility.md](./accessibility.md) §15）。

### 7.10 墨水屏渲染（强制）

> 「启用墨水屏渲染」是**渲染层**开关（`AppConfig.isEInkMode`），不改日/夜，只在当前日夜基础上把色板换成灰阶（`ThemeConfig.applyTheme` 分支）、去掉阴影与动画，并把界面里彩色内容转灰阶。

- **必须**：统一在 UI 根部罩一层灰阶（`io.legado.app.lib.theme.EInkRender`），不要逐控件贴滤镜：
  - Compose：`LegadoTheme` 内包一层 `Box(Modifier.eInkGrayscale())`。放在内部是刻意的——页面、弹窗、底部面板、下拉菜单各自的窗口都进这一层，新代码自动跟随。
  - View：给窗口**内容根**挂 `EInkRender.applyRootLayer(...)`。Activity 由 `LifecycleHelp.onActivityStarted` 统一挂；`BaseDialogFragment` / `AndroidAlertBuilder` 各自给弹窗窗口挂一层。自建 View 弹窗类必须自己挂。
  - 图层用 `LAYER_TYPE_HARDWARE` / `saveLayer`，内容不变时不重画，可安全带在每次 start 调用。
- **禁止**：在图片 / 文本上逐个贴滤镜（每张图每段文字各开离屏合成更贵，且漏一处就是彩色残留）。表情符号是字体里的彩色字形，只有整窗一层能覆盖。
- **必须**：**另开窗口的 Compose 弹层**在自己的 `modifier` 上再贴一次 `Modifier.eInkGrayscale()`——CompositionLocal 会继承，但根层那个 Modifier 挂在布局树上不会继承。项目自带弹窗组件已内置，优先复用。
- **必须**：拿不到窗口引用的 View 文本（框架自建的子菜单弹窗）用 `CharSequence.eInkGrayscale()`，只贴标题文本、不贴整行整页。它**只对含非 BMP 字符（代理对）的文本生效**——纯 BMP 短标题会走 `BoringLayout`、不调用替换 span 的 `draw`，标题会整条消失。
- **例外**：窗口背景图在内容根之外，按 `Drawable` 挂 paint 级滤镜（`ThemeConfig.getBgImage` 的 `withEInkFilter`）；视频窗口走 Surface 输出层不做合成。
- 滤镜作用在绘图层而非解码结果：关掉开关后同一 Bitmap 仍是彩色，不要为墨水屏清 Glide 缓存或挂 `BitmapTransformation`。日/夜都用同一套灰阶、**不做反相**。

### 7.11 下拉菜单（DropdownMenu）

- **必须**：用 M3 `DropdownMenu` + `DropdownMenuItem` + `HorizontalDivider`。
- **点击不自动收起**：M3 `DropdownMenuItem` 的 `onClick` 只透传点击，不关菜单——调用点必须显式把 `expanded` 置回 `false`。这是替换旧组件时最容易漏的一处。
- **圆角**：菜单容器不要逐处传 `shape`，统一用 M3 默认圆角（`MenuDefaults.shape`，1.5.0 为 `CornerExtraSmall` 4dp），否则个别菜单会比其它菜单更圆。
- **宽度**：按内容自适应。普通 `DropdownMenu` 默认即按最宽项伸缩，不要加 `fillMaxWidth()`；`ExposedDropdownMenu`（`M3Select` 等选择器）默认等于 anchor 宽，需要脱离时传 `matchAnchorWidth = false`，最小宽度仅保留 112dp 兜底（M3 菜单下限），不要设 200dp 这类过宽固定下限。
- **浮层图标**：浮层是独立窗口但继承宿主的 `LocalTopBarContentColor`，深色顶栏 + 浅色浮层时图标要显式传 `tint`。
- **动态范围菜单**：菜单内容随状态重建时，把勾选态做成 `uiState` 的字段，用 `DropdownMenuItem` 的 `checked` / `enabled` 声明式表达，不要在 `onMenuOpened` / `onPrepareOptionsMenu` 里手改 `MenuItem.isChecked`。
- **长列表**：超长选项给菜单容器 `Modifier.heightIn(max = ...)` 并确认内部可滚动，避免内容被裁掉且滚不动。

### 7.12 列表容器与空态口径

#### 7.12.1 列表容器按行的交互形态选

- **必须**：列表容器按行的交互形态选，一页内保持一种档位，不混用。
  - **富卡片**：行内有开关 / 更多菜单 / 长按多选 / 滑动手势 → 每行一张 M3 `Card`，`contentPadding(start/end = AppDimens.screenPadding, bottom = navigationBarBottomInset)` + `verticalArrangement = spacedBy(AppDimens.cardSpacing)`。
  - **设置组**：行即导航项 / 开关项 → M3 `ListItem` + `HorizontalDivider`，divider 缩进跟条目内边距走（见 §7.12.4）。
  - **纯文本行**：无卡片，裸 `LazyColumn` + 组头；不要为对齐别的页凭空加卡片。
- **卡片外观**：M3 `Card` / `Surface` 用 `MaterialTheme.colorScheme` 容器色 + `outlineVariant` 描边，不叠加 `elevation`（阴影与色调叠加会加重「遮罩感」）；确需分层必须注释设计理由。

#### 7.12.2 空态口径

- 一行居中提示 + 可选图标，图标尺寸 `AppDimens.emptyStateIconSize`(48dp)。
- 外层 `Box` 显式 `contentAlignment = Alignment.Center`（除非给空态本身传 `fillMaxSize()` / `weight(1f)`，此时其 `Arrangement.Center` 已保证居中）。
- 错误态用 `colorScheme.error`，「处理中」用进度指示器；标题优先用页面专属字符串，没有时用通用空态串。

#### 7.12.3 列表底部留白

- 整页列表 `contentPadding = PaddingValues(bottom = navigationBarBottomInset)` 即可，禁止再叠 `top = 8.dp, bottom = 8.dp + inset` 这类双份留白。
- 走脚手架的页面由脚手架统一承担导航栏 inset，子页列表不要再自己补一遍。

#### 7.12.4 分隔线缩进

- `HorizontalDivider` 的 `startIndent` 取**同一行组件自身的水平内边距**，不要凭习惯填 `AppSpacing.lg`；行首图标为条件显示时缩进保持常量，与行容器左缘对齐。整栏分界（顶栏底部 / 底栏顶部）用零缩进通栏线。

#### 7.12.5 行内小徽标

- HTTP 方法 / 状态码 / 来源标签这类非卡片元素，尺寸对齐 `AppIcons.sm` 档，不套卡片圆角；语义色走 §7.1 的函数（角标布局约束见 §7.16）。

### 7.13 弹层宿主：一个弹窗只一层窗口

- **必须**：`BaseComposeDialogFragment` 子类里不再开 compose `Dialog` / `M3Dialog`（默认参数时）——基类已是弹窗窗口，再开一层就是双窗口、双遮罩；面板内弹出的二级确认不在此列。
- **必须**：弹窗宿主 `onStart` 只写一行 `setupFragmentDialogWindow()`（透明窗口底色、padding 归零、根视图透明、`setLayout(MATCH_PARENT, MATCH_PARENT)`）。只调 `setLayout(...)` 会漏掉根视图那层主题底色，卡片圆角外会垫着一整块实色。
- **浮层宿主**（`PopupWindow` / `WindowManager.addView`）里放 `ComposeView`，三件套要补到**窗口根视图**上（Compose 取 recomposer 从窗口根找 owner）：`showAtLocation(...)` **返回之后**调 `ComposeViewOwners.kt` 的 `View.installViewTreeOwnersToWindowRoot(anchor)`，沿 parent 链补到 decor；构造期打标必然落空（decor 还没建）。
- **`PopupWindow` 高度**：HTML 内容层主动回报自然高度（窗口构造高度给 1，内容根用 `Modifier.layout` 以上限量一次并 `place(0, 0)`），判据用「窗口高度 ≠ 内容高度」而非「内容是否变化」。
- **edge-to-edge 宿主的浮窗定位**：`Gravity.BOTTOM` 贴的是窗口底边不是输入法上沿，用 `showAtLocation(rootView, Gravity.BOTTOM, 0, imeHeight)` 往上抬；「输入法是否弹出」只认 `insets.imeHeight`，不用 `getWindowVisibleDisplayFrame`（edge-to-edge 窗口不会被输入法压小，可见区域会来回跳）。

### 7.14 可滚动组件的无限高度约束

- **必须**：`Column(Modifier.verticalScroll())` 与 `ModalBottomSheet` 的 content 以无限高度测下层内容，凡是**自身带滚动**的组件（`M3CodeInput` 的 `BasicTextField`、`LazyColumn`、`ScrollArea`）都要先夹出有界上限 `Modifier.heightIn(max = …)`；上层是 `weight(1f)` / `fillMaxSize()` 这类有界约束时不用处理。
- **定位**：这类崩溃靠堆栈里的两个 `ScrollNode`（`measure-447` 内层滚动、`measure-457` 外层滚动）判断，修的是**内层组件的调用点**，不是删外层滚动。
- **一处踩到就全仓扫同型调用点**，并把约束写进共享组件 KDoc 做防呆，别在组件里硬改尺寸。

### 7.15 面板高度与容器色

- **面板高度真源**：`AppDimens.PANEL_MAX_HEIGHT_FRACTION = 0.8f`（80% 屏高）。贴底可翻页面板由 `setupReadConfigWindow` / `FragmentDialogSurface(bottomAligned)` 各自 clamp 到该上限；`M3Sheet` / `ModalBottomSheet` 按内容收缩，默认不全局 clamp，只有内容确实超出一屏时才显式传期望高度分数。判断标准是**内容是否超出面板、需要滚动**，不是数值区间。
- **面板容器色**：判据只有一条——面板下方是否透出壁纸。
  - 透壁纸的页面（如主界面）走 `pagePanelContainerColor()`（`ui/theme/CommonPageColors.kt`，取 `surfaceContainerLow`），与首页 `GlassCard` 同口径；禁止自行 `surfaceVariant.copy(alpha = X.f)` 让透明度散落。
  - 不透壁纸的独立页面（`BaseComposeActivity.transparentWindow()` 默认 `false`）用实色 `MaterialTheme.colorScheme.surfaceContainer*`；套半透明反而与不透明窗口背景叠加无意义。
  - `pageCardContainerColor()` / `pageCardElevatedContainerColor()` 取 `surfaceContainerLow` / `surfaceContainerHigh`（以代码为准）。
- **禁止**成组面板默认加 `elevation`（`CardDefaults.cardElevation` / `shadow`）。

### 7.16 数量角标（Badge）

- M3 `Badge` 只有 content-lambda 重载，**没有** `count` / `maxCount`、不内置 "99+" 截断——**禁止**自行给角标数字加截断，角标显示真实数量。
- **必须** `count <= 0` 时不显示角标，不要显示 "0"；纯数字直接 `count.toString()`，不走 `stringResource`。
- **字体**用 `labelSmall` 档位（§7.4），**颜色**走 `MaterialTheme.colorScheme`（§7.1）。
- **布局（强制）**：角标处于 Tab / 列表项等等宽或空间受限容器时——标签 `Text` 用 `Modifier.weight(1f)` + `maxLines = 1` + `overflow = TextOverflow.Ellipsis`；`Badge` 不加 `weight`，按内容自然宽度测量。空间不足先省略标签，角标数字始终完整。
- 下载管理 tab 当前用 `"label (count)"` 文字形式，不走 `Badge`；改用 M3 `Badge` 时才适用上面的布局约束。
