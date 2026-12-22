# Compose UI 规范 — 主题与样式

> 原 `UI-ARCHITECTURE.md`（2026-08-19）拆分产物：§7，章节编号沿用原编号，跨文件引用按「文件名 §编号」格式书写。生效范围、执行方式、老代码策略等通用约定见 [README.md](./README.md)。
> **现行口径（2026-12-15 起）**：业务直用 Material 3——配色取 `MaterialTheme.colorScheme`（由应用内 M3 角色色生成的官方色板），排版取 `MaterialTheme.typography`（自定义字体经 `rememberAppTypography()` 注入），形状取 `MaterialTheme.shapes`，组件用 M3 原语。
> **2026-12-17 口径更新｜token 体系已删除**：`AppColorTokens` / `LocalAppColorTokens` / `rememberAppColorTokens()` 全量删除，运行时 `tokens.*` 读取清零。下方涉及 `tokens.*` / `Sh*` 的旧条文是迁移期历史记录，不再作为现行规则。Compose 取色统一 `MaterialTheme.colorScheme.*`，View 侧走 `ApplicationThemeManager.appColorScheme()` / `AppThemeColors`，阅读浮层走 `readMenuColorScheme()`；圆角统一三档（方形 0dp / 圆角 12dp / 全圆 20dp）并经 `rememberAppShapes()` 派生 M3 形状。
> 完整 M3 使用与迁移规范见 [material3.md](./material3.md)；旧 M3 → Sh* 对照文档已删除。
> **M3 弹窗内容**：`AlertDialog` 的 `text` 槽本身不滚动；放 `Markdown` / `LazyColumn` 时只用 `heightIn(max = …)` 限高，禁止再套 `verticalScroll`——外层滚动会给内层列表无限高度约束，直接抛 `IllegalStateException`。
> **最后更新**：2026-12-22

---

## 7. 主题与样式

### 7.1 颜色使用

- 所有 Compose 页面一律走 `MaterialTheme.colorScheme`（由 `M3ThemeRoles` 生成）；`AppColorTokens` / `LocalAppColorTokens` 已删除。
- **禁止**直接调用 `colorResource(R.color.xxx)` 绕过主题系统。（例外：`Color.Transparent`、`Color.Black`、`Color.White` 等标准色允许直用）
- **禁止**在 Composable 函数体内用 `Color(0xFFxxxxxx)` 硬编码；语义色（success / warning / info / special）走 `CommonPageColors.kt` 的独立函数。
- `MaterialTheme.colorScheme` 是**唯一现行标准**；View 侧取色走 `ApplicationThemeManager.appColorScheme()` / `AppThemeColors`，阅读浮层走 `readMenuColorScheme()`。
- **弹层容器按形态分流，不要混用，也不要自己拼**（2026-10-19 由 `TextMenuConfigDialog` 去 M3 实战补记，同日按 `ShPanelSurface` 下沉修订）：
  - **弹层的「圆角 + 底色 + 描边」只有一份实现**：`ShPanelSurface`（`ui/shadcn/ShPanelSurface.kt`）。它管容器，不管窗口、不管标题、不管内边距。新写弹层容器先找它，**不要**在页面或组装件里重写 `clip + background + border` 三件套——同一段口径散落两份正是弹层外观走样的主要来源。
  - 常见形态各归其位：

    | 形态                                    | 用哪个                                                | 关键差异                                               |
    | --------------------------------------- | ----------------------------------------------------- | ------------------------------------------------------ |
    | 居中确认 / 表单弹窗                     | `ShDialog` / `ShAlertDialog` / `ShChoiceDialog`       | 宽度 `sizeIn` 夹在 280~560dp，面板自带 `AppSpacing.lg` |
    | 底部面板                                | `ShSheet`                                             | 自带遮罩与下拉收起手势                                 |
    | 满宽设置面板（要返回箭头 + 底部按钮条） | `AppDialogScaffold`（`ui/widget/components/dialog/`） | 自建窗口、满宽、标题走 `ShTopBar`、**不加内边距**      |
    | 页面内独立信息块                        | `ShCard`                                              | 见下条，`ShCard` 与弹层容器不可混用                    |

  - 弹层容器**不要**用 `M3Card`：`M3Card` 默认带 `AppSpacing.lg` 内边距，而弹层内部行块通常已自带同样留白，叠加会让左右变成 32dp，是肉眼可见的回退；贴边列表用 `m3ListCard(horizontalPadding = 0.dp)`。
  - `AppDialogScaffold` 自身不加内边距，容器色走 `pageCardContainerColor()`，与旧版 `Surface` 语义一一对应。
  - **确需卡片外观的弹层**（要卡片底色 + 描边 + 圆角，但不要它的内边距）→ `ShCard(contentPadding = PaddingValues(0.dp))`，留白由内容自己负责。不要为了绕过内边距而把 `contentPadding` 传成非 0 的自定义值，那等于既丢了主题联动又恢复了叠加问题。
  - `AppDialogScaffold` 留在 `ui/widget/components/dialog/` 而不是下沉进 `ui/shadcn/`：它带返回箭头、底部按钮条这些**业务语义**，不是纯视觉原语，进了原语层会破坏「Sh\* 层不承载业务语义」这条分层前提。

### 7.2 魔法数字

- 所有 dimens 必须集中定义在 `ui/theme/AppDimens.kt` 的 `AppDimens`（**已建立**，目录树见 `structure.md` §1；原就地定义的 `PageDimens` 已并入并删除，禁止再另起平行对象）。
- **圆角统一从 M3 形状派生**：`LegadoTheme` 传 `shapes = rememberAppShapes()`，由主题 `themeRadiusRatio` 与应用级 `PreferKey.themeRadius` 覆盖映射为三档——方形 `0.dp` / 圆角 `12.dp` / 全圆 `20.dp`；业务用 `MaterialTheme.shapes.*`，不再读 `tokens.radius/cardRadius/barRadius`。
  - 需要与 XML 侧同源时仍走 `ComposeShapes.kt` 的 `composePanelShape()` / `composeActionShape()`；除此之外不在 Compose 侧另设圆角常量。
- **禁止**在 Composable 体内裸写魔法数字；间距用 `AppSpacing` / `AppDimens`。
- 动画参数（时长档位、easing、spring、无限动画）**必须**遵循 §7.6，禁止调用点随手写 `tween(200, ...)`、`tween(600, ...)` 这类无档位时长。
- **禁止**自定义 `CubicBezier` / `keyframes` 曲线散落多处，新增自定义曲线必须集中定义在 `ui/theme/AnimationSpecs.kt`（**目标态文件，首次落地时创建**）并注释用途。

```kotlin
// 圆角统一取 M3 形状
Box(Modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow))

// 需要 XML 同源圆角时的存量路径
Box(Modifier.clip(composePanelShape()).background(MaterialTheme.colorScheme.surfaceContainerLow))
```

### 7.3 图片加载

> **技术选型：本项目图片框架统一为 Glide**（存量技术栈，全项目已依赖）。不引入 Coil / Fresco 等第二套框架；如未来要换，属于架构级决策，必须全局迁移，禁止单个 PR 局部混用。

- **必须**走 `ui/widget/components/` 下的统一封装组件加载图片，内部用 Glide 的 **Drawable 链路**。书籍/分组封面已落地为 `AppBookCover`（**已建立**，取图优先级与 View 版 `CoverImageView` 一致：封面图集 → 真实图片 → HTML 模板封面 → 默认封面，失败叠加书名作者）；一般图片（订阅源 / 书源图标等）已落地为 `AppImage`（**已建立**，按控件实际尺寸 `override` 降采样，加载中与失败各有兜底图）。两者共用同一套 Drawable 链路与 `AppDrawablePainter`；新 Compose 代码一律走这两个组件，按下述链路模式实现，禁止用 View 版 API 过渡：

```kotlin
Glide.with(context)
    .load(source)                                        // RequestBuilder<Drawable>，不要 asBitmap()
    .apply(RequestOptions().override(widthPx, heightPx)) // 显式尺寸，禁止全尺寸解码
    .into(pendingTarget)                                 // CustomTarget<Drawable>
```

> **为什么是 Drawable 而不是 Bitmap**：`asBitmap()` 对 GIF / 动画 WebP 只解出第一帧，动图在封面上不动——首页 `GlideImage` 与旧 View 版 `CoverImageView` 走的都是 Drawable，所以只有单独换了链路的页面出问题。静态图（含透明 PNG）两种链路行为一致。

- **必须**用自持的 `CustomTarget<Drawable>` 承接结果，再交给自实现的 Drawable Painter 渲染（`Image(painter = ...)`；参考 `AppBookCover.kt` 里的 `AppDrawablePainter`——依赖里的 glide-compose 只有 `GlideImage`，没有可直接复用的 Drawable→Painter）。取消时 `clear()` target 取消 in-flight 请求——页面滑走后 Glide 继续解码就是白烧内存和 CPU。
- **必须**在拿到 `Animatable`（GifDrawable / AnimatedImageDrawable）后显式 `setVisible(true, true)` + `start()`：View 版由 ImageView 代劳，Compose 侧没有这一层，漏了动图依旧不动。
- **禁止**在 Composable / ViewModel 里手写 `withContext(Dispatchers.IO) { BitmapFactory.decode... }` 自己解码 bitmap 塞 `Image()`——缓存、采样率、请求去重、取消逻辑全要自己维护，纯造轮子。
- **禁止**在 Compose 层使用 View 版 API（`Glide.with(...).into(imageView)`）；老 XML 代码里的存量调用不动，新代码一律走上面的链路。
- **边界**：两个封装管的是**图片加载**（URL / 路径 / 资源 id 走 Glide Drawable 链路），不是所有 `Image`。本地 `painterResource` 矢量图标、`ImageVector`、内存 `ImageBitmap`，以及已由 `AppDrawablePainter` 包好的 `Drawable`，Compose 侧直用 `foundation.Image` 即可——`AppImage` 不接这四类入参，硬套会丢 `colorFilter` / `size` / `contentScale` 语义。带 tint 的 `ImageVector` 图标优先走 `ShIcon`（`imageVector` + `tint` + `size`）。
- **必须**：无网络图、只用本地占位资源的分支（如 RSS 紧凑卡的无图兜底）写 `AppImage(model = null, placeholderRes = R.drawable.xxx, …)`，不要自搓 `Image(painterResource(...))`；`placeholderRes` 经 `ContextCompat.getDrawable` 取，兼容 `<adaptive-icon>`。
- **禁止**业务侧直用 glide-compose 的 `GlideImage`（含补 `@OptIn(ExperimentalGlideComposeApi::class)` 的写法）：`AppImage` / `AppBookCover` 是 Compose 侧图片的唯一真源，`GlideImage` 会绕开统一的 `CustomTarget` 取消、动图开播与按控件尺寸降采样。2026-11-15 已收掉 `ShareNoteTemplatePreview` 与 `CoverGalleryScreen` 两处。
- 本地文件可能被**原地重写**（路径不变）时走 `AppImage(cacheKey = "路径:长度:修改时间")`：该参数参与 `LaunchedEffect` 的 key，并转成 Glide `ObjectKey` 签名，等价于旧 `RequestBuilder.signature(...)`；不传就沿用 Glide 默认缓存键。摘录分享模板的 `.preview` 图靠这条失效旧图，别在调用点再自接 Glide。
- **唯一保留点**：`ui/book/cacheSelector/components/BookCacheItemCard.kt` 仍用 `GlideImage`，因为它的 `placeholder` / `error` 是动态 `Drawable`（`BookCover.defaultDrawable`，随主题与主色变化），而 `AppImage` 只接 `@DrawableRes`；硬换成资源 id 会丢默认封面。收口条件是给 `AppImage` 补「Drawable 型兜底」参数后整体替换，不要拿 `AppBookCover` 顶替——后者会额外叠加「使用默认封面 / HTML 模板封面」取图优先级，改变该列表项的行为。

### 7.4 字体与排版

> 档位载体：`ui/theme/AppTypography.kt` 的 `ReedenTypeScale`（12/14/16/18/20/24/30/36 八档，行高按 4 步进）；`rememberAppTypography()` 把同一套数值织进 `MaterialTheme.typography`。新页面统一读 `MaterialTheme.typography`（见 [material3.md](./material3.md) §4）；`ReedenTypeScale` 只给未迁移的 Sh* 存量组件直接使用。

- *_存量 Sh_ 页**通过 `ReedenTypeScale.xxx` 取字体样式，标准写法是 `ReedenTypeScale.xxx.copy(color = tokens.xxx, fontFamily = AppFontFamily)`（`ShComponents.kt` 各处皆此）；页面级快捷出口是 `shTitleStyle() / shBodyStyle() / shMutedStyle()`。**新 M3 页面**按 [material3.md](./material3.md) §4 使用 `MaterialTheme.typography`。所有页面都**禁止**在 Composable 内直接调 `FontFamily` 构建、裸写 `fontSize = X.sp`（动态字号豁免见本节末）。
- **界面字体**（用户设置的衬线/等宽，`AppConfig.systemTypefaces`）：M3 档位由 `rememberAppTypography()` 从 `LocalAppFonts` 织入 body / label 与标题档位，新页面直接消费 `MaterialTheme.typography`；存量 Sh* 组件当前硬编码 `AppFontFamily`，用户字体偏好在 Sh* 页面尚未生效，不要各页自己判 `systemTypefaces`。所有 Compose 界面必须经 `LegadoTheme` 包裹（当前无绕过点），禁止自行 `MaterialTheme(colorScheme = ...)` 把配色/排版注入甩掉。
- **字号选档对照**（取 `ReedenTypeScale`，最小档位 `xs`；裸 `13.sp` 这类档位外取值，迁移时按就近原则归档）：

  | 档位                   | 字号/行高 | 默认权重 | 用途                               |
  | ---------------------- | --------- | -------- | ---------------------------------- |
  | `ReedenTypeScale.x2l`  | 24/32     | SemiBold | 页标题                             |
  | `ReedenTypeScale.xl`   | 20/28     | SemiBold | 顶栏大标题、卡片/分组标题          |
  | `ReedenTypeScale.lg`   | 18/28     | Medium   | 小标题、强调行                     |
  | `ReedenTypeScale.base` | 16/24     | Normal   | 正文主文本                         |
  | `ReedenTypeScale.sm`   | 14/20     | Normal   | 正文次要文本、列表副标题、按钮文字 |
  | `ReedenTypeScale.xs`   | 12/16     | Normal   | 辅助说明、时间戳、角标（最小档位） |
  | `ReedenTypeScale.x3l`  | 30/36     | Bold     | 大数字、统计值（不用于正文）       |
  | `ReedenTypeScale.x4l`  | 36/40     | Bold     | 封面数字一类的大字（不用于正文）   |

- **权重**：正文默认 Normal 不写 `fontWeight`；显式设置只允许 `FontWeight.Medium` / `SemiBold` / `Bold` 三档，`Black` 禁用（存量 2 处不追溯）；`ReedenTypeScale.lg` / `xl` / `x2l` 档位已带权重，调用点不再重复设置。
- **豁免**：阅读页正文排版等动态字号（用户设置/进度驱动，如 `ChapterProvider`）不适用语义档位。
- **不再内置字体**：`AppFontFamily` = `FontFamily.SansSerif`、`AppMonoFontFamily` = `FontFamily.Monospace`，字形、字重与全角标点宽度都由系统字体决定，机型之间会有细微差异——这是刻意的取舍，不接受「某台机器上中文标点偏窄」这类反馈。原 Geist + Noto Sans SC 的回落顺序与 cmap 补丁（`scripts/patch_cjk_punct_cmap.py`）已随字体一并移除。需要指定字体走「界面字体」导入，**不要**再往 `res/font` 里加文件。
- **自定义字体只负责它自带的字形**：`customFontFamily` 不再并列中文回落族，汉字由系统的缺字回落链承担，同一句话里拉丁与汉字可能来自两套字形。

### 7.5 字符串资源规范

- **必须**所有用户可见文案通过 `stringResource(R.string.xxx)` 获取，禁止在 Composable 内硬编码中文字符串。"用户可见"包括 `contentDescription`——图标无障碍描述同样禁止硬编码中文，机器检测覆盖该参数（见 `migration-review.md` §14.1）。
- **禁止**在 ViewModel 里拼接展示文案（如 `"已复制" + item.name`）。ViewModel 只发数据，文案拼接在 UI 层完成。
- **推荐** string resource 命名保持简洁可读，允许使用缩写或分层前缀（用斜杠表示层级分组），示例：`theme_title`、`theme_card_delete_confirm`、`config/theme/list_empty`。
- **例外**：纯调试用的 `Log` 消息、`TODO` 注释中的文案不需要走 string resource。

```kotlin
// ❌ 违规
Text("已复制 ${theme.name}")

// ✅ 正确
Text(stringResource(R.string.theme_copied, theme.name))
```

### 7.6 动画规范

> 存量动画用法总体合规（`AnimatedVisibility`、`animateColorAsState`、`graphicsLayer` 旋转、`rememberInfiniteTransition` shimmer），本节是**固化现状 + 收口时长档位 + 约束未来代码**，不是补课。

#### 7.6.1 时长与曲线档位（强制）

时长**只允许三档**，禁止 `tween(200, ...)`、`tween(600, ...)` 这类档位外取值：

| 档位     | 时长  | 用途                                        | 曲线                  |
| -------- | ----- | ------------------------------------------- | --------------------- |
| 微交互   | 150ms | 按压缩放、颜色态切换、`animateColorAsState` | `FastOutSlowInEasing` |
| 标准     | 300ms | 展开/收起、`AnimatedVisibility` 进出场      | `FastOutSlowInEasing` |
| 进场过渡 | 450ms | 页面级 `Crossfade`、大图位替换              | `FastOutSlowInEasing` |

- **弹性动画**统一 `SpringSpec(stiffness = Spring.StiffnessMediumLow)`（存量 `CheckSourceScreen` 已在用，固化）；禁止调用点散落 `spring(...)` 随手传 stiffness/dampingRatio。
- **禁止**手写帧循环（`withFrameNanos` / `while` 循环）实现动画——无限动画一律 `rememberInfiniteTransition`，一次性动画一律 `animate*AsState` 或 `Animatable`。
- `Animatable` 手动驱动的场景（手势联动等）必须在 `DisposableEffect` 的 `onDispose` 里 `cancel()`。

#### 7.6.2 动画属性选择（性能相关）

- 位移、缩放、旋转、透明度**必须**走 `graphicsLayer` / `Modifier.alpha` / `Modifier.scale`，禁止对参与 layout 的属性（`padding`、`size`、`offset` modifier 链上的 dp 值）做逐帧动画——layout 脏化 vs 只脏 GPU 图层，同屏 20 个 item 同时动时帧率差一倍以上。
- 高度展开/收起类（必须动 layout 的场景）优先 `AnimatedVisibility` + `expandVertically/fadeIn` 组合，其次 `animateContentSize`；禁止 `animateDpAsState` 逐帧改 `height = x.dp` 的裸写法。

#### 7.6.3 无限动画生命周期（强制）

- `rememberInfiniteTransition` **必须**传 `label` 参数（无障碍：TalkBack 可感知，且 composition 离开时自动取消）。
- 无限动画组件**必须**保证离开 composition 即停（`AnimatedVisibility` 包裹的退出分支要覆盖到）。禁止在 `LaunchedEffect` 里用 `while(true) { delay(16); ... }` 自转——白烧 CPU + 电池，Systrace 上一眼假。

#### 7.6.4 系统"减少动态效果"（强制）

- 读取 `Settings.Global.ANIMATION_SCALE`，`CompositionLocal`（建议 `LocalAnimationScale`，Application 初始化读一次 + `ContentObserver` 监听变化）下发。
- `scale < 0.5f` 时：装饰性动画（shimmer、转圈、背景流动）**时长归零直接 snap 到终态或静态样式**；功能性动画（页面进出场）保留。
- **禁止** Composable 内直接读 `Settings.Global`（读 ContentResolver 有 IPC 成本，不能进 composition 热路径）。

### 7.7 顶栏（TopBar）统一规范

> 本项目的顶栏颜色/背景统一由 `pageTopBarColors()`（Compose）与 `TitleBarConfig.applyTopBarConfig()`（View）落地，两者同一口径：底色与页面同色、不投投影。顶栏配置包（样式 / 主色 / 透明度 / 壁纸 / 圆角）与「导航栏阴影」设置项均已移除。**禁止**在调用点直接硬编码 `MaterialTheme.colorScheme.secondary` 或 `ThemeStore.primaryColor` 绕过统一体系。

#### 7.7.1 Compose 页面顶栏（强制）

- **必须**通过 `pageTopBarColors()`（`ui/theme/CommonPageColors.kt`）取色，返回 `PageTopBarColors`（containerColor/contentColor）。顶栏不再投阴影，故不再有 `shadowElevation` 字段。
- **规范层组件（页面不要自绘标题行）**：新页面一律用 `ShTopBar`（`ui/shadcn/ShComponents.kt`），上面这套取色 + `Modifier.pageTopBarBackground()` 已内置于其中，调用点直接：
  ```kotlin
  ShTopBar(
      title = stringResource(R.string.xxx),
      navigationIcon = { ShIconButton(onClick = { onBack() }) { ShIcon(LucideIcons.ArrowLeft, ...) } },
      actions = { ... },
  )
  ```
  存量页面（`ReadRecordScreen` / `UrlRecordScreen` 等）走 `ui/shwidget/PageTopBar`——它是 `ShTopBar` 的薄封装，只补「返回键 + 右侧 actions 行」，底色高度标题一律由 `ShTopBar` 决定，本身不带滚动收起；原 M3 外壳 `AppPageTopBar` 已随迁移删除。新页面按 [material3.md](./material3.md) 使用 M3 `TopAppBar`，是否启用 `TopAppBarScrollBehavior` 由页面产品行为决定，不再是禁用项。
- 自己拼容器（仅限规范层组件内部，页面不允许）时按下面的口径：容器由 `Modifier.pageTopBarBackground(colors)` 承载（fillMaxWidth + background，不画投影），`containerColor` 设 `Color.Transparent`、图标/标题色设 `topBarColors.contentColor`（避免容器色被 TopAppBar 自身重绘覆盖）：

```kotlin
// 下面是 ShTopBar 的内部实现口径（规范层组件参考，页面不要照抄自己拼）：
// 容器色设透明、内容色设 topBarColors.contentColor，背景统一由 pageTopBarBackground 承载
val topBarColors = pageTopBarColors()

CompositionLocalProvider(LocalTopBarContentColor provides topBarColors.contentColor) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSpacing.topBarHeight)
            .pageTopBarBackground(topBarColors)   // fillMaxWidth + background（不画投影）
            .statusBarsPadding(),
        verticalAlignment = Alignment.CenterVertically,
    ) { /* 返回键 / 标题（20sp）/ actions */ }
}
```

- **禁止**再使用旧 API `pageTopBarContainerColor()`、**禁止**手写 `MaterialTheme.colorScheme.secondary` 作为顶栏容器色。
- _*顶栏标题字号统一 20sp（存量 Sh* 强制）\**：View 侧 `TitleBar` 的标题走 `@style/ToolbarTitle`（`res/values/styles.xml`，20sp，被 34 个 dialog 布局 + `view_title_bar[_dark].xml` 共用，**不可改**），所以存量 Sh_ 顶栏一律对齐 20sp：`ShTopBar`（含其薄封装 `PageTopBar`）用 `ReedenTypeScale.xl`（20sp / SemiBold）+ 本地字体族，副标题用 `ReedenTypeScale.xs`。此前 Compose 侧 18sp（`ReedenTypeScale.lg`）、旧 M3 外壳 `AppPageTopBar` 22sp（`titleLarge`），与书架的 20sp 并列就是「字体大小不一样」。新 M3 页面按 [material3.md](./material3.md) §4 统一处理标题字号，不在单页写死字号。
- **顶栏图标尺寸取 `AppIcons.md`（20dp，强制）**：与 20sp 标题同档、与返回键（`PageTopBar` 内 `ShIcon` 走默认值）同尺寸。`AppIcons.lg`（24dp）只用于底栏 / 独立操作 / 卡片内大图标——顶栏用它会表现为「右侧图标比左侧标题和返回键都高一截」。规范层组件对 `ShIcon` **不传** `size` 即默认 20dp，不要再逐个显式指定（2026-10-24 书籍详情页校正）。
- **两个顶栏组件的差异**（选哪个见上「规范层组件」条）：
  - `ShTopBar`（`ui/shadcn/ShComponents.kt`）：Reeden 规范层实现，新页面用这个。内部取 `pageTopBarColors()` + `Modifier.pageTopBarBackground()`，标题（20sp）与下拉箭头用 `topBarColors.contentColor`，并把该前景色经 `LocalTopBarContentColor` 下发给子树（`ShIcon` 默认吃它，见 §7.7.4，图标不必逐个传 `tint`）；同时自带状态栏 inset（`applyStatusBarInset`，默认 `true`：背景先铺满状态栏区域再把内容压下来，与 View 侧 `TitleBar` 观感一致；宿主已处理 inset 时传 `false`）。
  - `PageTopBar`（`ui/shwidget/PageTopBar.kt`）：`ShTopBar` 的**薄封装**，只补「返回键 + 右侧 actions 行」，供存量页面复用（25 个调用点）。底色、高度、标题/副标题排版（20sp/12sp）、前景色取色全部由 `ShTopBar` 决定，本组件不再持有任何配色样板。原本它是 m3 `TopAppBar` 外壳（唯一理由是靠 `TopAppBarScrollBehavior` 做上滑收起），改到 `ShTopBar` 底座后**不再有 M3 依赖**；存量 Sh* 页继续用 `ShTopBar`。新页面按 [material3.md](./material3.md) 使用 M3 `TopAppBar` 并可按需启用滚动收起（产品行为，非技术禁用）。
  - 反面教材（2026-10-14 已统一）：`ShTopBar` 早期版本用 `LocalAppColorTokens.background` 自铺底色、首页自绘 m3 `Text` + `IconButton`、发现/订阅自绘「源名 ▾」行——都绕开了 `TopBarConfig`，用户改顶栏主色/透明度/壁纸后这些页面不跟随，表现为「同一个设置在不同页面不一样」。
  - 浮层里的 `ShIcon` 会继承 `LocalTopBarContentColor`（`Popup` / `DropdownMenu` 继承宿主 CompositionLocal）：深色顶栏 + 浅色浮层时必须显式传 `tint`。
- **顶栏不投任何投影**（2026-11-08 起）：`pageTopBarBackground()` 只负责 `fillMaxWidth` + `background`，不画 `drawBehind` 底影，也不用 `Modifier.shadow(...)` 四面投影。`Context.elevation` / `AppConfig.elevation` / `PreferKey.barElevation` 与主题配置页「导航栏阴影」行已整条移除；Compose 侧（`CommonPageColors.kt`）与 View 侧（`TitleBarConfig.kt`、`SelectActionBar.kt`）均不再读取该偏好。**禁止**重新引入顶栏投影：四面投影会在主界面分页左右滑动时，让相邻两页顶栏的侧阴影在页面交界处叠成一条竖直暗线。

#### 7.7.2 Dialog / 浮层顶栏

- 新弹层一律用 `ShDialog` / `ShSheet`（`ui/shadcn/`）：标题行由组件内置（**强调色 `primary`** + `ReedenTypeScale.lg` SemiBold），**不需要自己配顶栏**。不要用 `dialogForeground`——那个是按弹窗底色现算的黑/白，换主题看不出变化。
- 在 `Dialog` / `Surface` 浮层内，**禁止**用 `pageTopBarBackground` modifier（其内部依赖 `context.transparentNavBar`，在浮层语义下可能不符预期）。
- 仍在用 M3 `TopAppBar` 的存量弹窗，**必须**改用 `pageTopBarColors().containerColor` 方案：取 `val topBarColors = pageTopBarColors()`，`TopAppBar` 的 `containerColor = topBarColors.containerColor`，`titleContentColor` / `navigationIconContentColor` / `actionIconContentColor` 全用 `topBarColors.contentColor`（同 §7.7.1 示例，仅容器色不同：填实色而非 Transparent + pageTopBarBackground）。

#### 7.7.3 View 体系顶栏

- View 体系页面/弹窗顶栏 **必须**统一走 `TitleBar`（`ui/widget/TitleBar.kt`）`applyTopBarConfig()`，由 `TopBarConfig` 计算背景/圆角/壁纸/文字色。
- 裸 `androidx.appcompat.widget.Toolbar` 如需接入统一色，**必须**通过 `TopBarConfig` 计算容器色（`withOpacity(backgroundColor, alphaPercent)`，`STYLE_REGULAR` 用 `resolveBackgroundColor` / `wallpaperAlpha`，否则 `tagBarColor ?: primaryColor` / `tagBarAlpha`），**禁止**直接 `setBackgroundColor(primaryColor)` 写死。
- `TitleBar` 上的 `skipTopBarConfig="true"` 是「有意跳过统一主题」的显式声明，使用前必须确认意图（见 §7.7.5）。

#### 7.7.4 顶栏前景取色（强制）

> 顶栏里的标题、副标题、二级标签栏、搜索框、返回图标、菜单/overflow 图标**必须同色**，且颜色要跟着**顶栏实际压着的底色**走——两套取色路径（图标按主题主色、文字按顶栏背景）会直接表现为"文字与图标不同色"和"图标与底色撞色"。

- **必须**走唯一入口 `resolveTopBarContentColor(context, topBarTheme, topBarBackground, topBarWallpaperColor)`（`ui/widget/TitleBarConfig.kt`）：View 侧由 `TitleBar.topBarContentColor()` 调用，Compose 侧由 `pageTopBarColors()` 调用；`topBarBackground` 传**顶栏自身底色（含 alpha）**，顶栏完全透明或底色解析不出来时传 `null`；`topBarWallpaperColor` 传**顶栏自带壁纸的平均色按 `wallpaperAlpha` 带过 alpha 的结果**（`TopBarConfig.wallpaperAverageColor(file)?.let { TopBarConfig.withOpacity(it, alpha) }`），没叠壁纸时传 `null`。
- 取色规则（按可靠性排序，实现在 `resolveTopBarContentColor` 内）：① 顶栏底色与顶栏壁纸两层（**各自带透明度**）**逐层合成**成"前景实际压着的颜色"（合成顺序=绘制顺序，见 `resolveTopBarSurfaceColor`），再按该颜色的亮度取深浅，**优先于**页面写死的 `themeMode`。只按其中一层判定一定翻车：2026-10-10 ~ 12 的"顶栏文字看不清"就是只拿壁纸原图亮度判定，把"44% 透明壁纸 + 米白底色"判成深底而配了白字压浅底。② 顶栏完全没有底色（"顶栏颜色透明" / 未配顶栏背景）→ 页面显式声明的 `themeMode="dark/light"` 说了算（注意 `MenuExtensions.getMenuColor` 在"透明底栏"开启时会忽略该声明、改按 `context.backgroundColor` 亮度取色，这是既有行为）；③ 都没声明 → 按**顶栏背后实际显示的窗口背景**取色：有主界面壁纸时用壁纸的平均色（`ThemeConfig.getImageAverageColor`，不要退回"按亮度取纯黑白"——底色/壁纸是半透明压上去的，黑白近似会把中性色调的壁纸推偏而贴着阈值判反），没有壁纸时用主题背景色。
- 亮度/颜色采样统一走 `ThemeConfig`（24×24 缩略图，失败也缓存，避免重组热路径反复解码；缓存键＝路径 + 修改时间 + 文件大小 + **裁切比例**，换个裁切口径不会误用旧结果）：`getImageLuminance(path)` 取整图平均亮度（窗口背景用），`getImageAverageColor(path, cropAspectRatio)` 取平均色、并可按宽高比只统计**居中裁切**后实际会显示的区域。顶栏壁纸的平均色**必须**走后者（`TopBarConfig.wallpaperAverageColor`，按顶栏约 5:1 估计可见条带）：顶栏又宽又扁，壁纸纵向只露出中间一条，宽图上下常见的留白/黑边从不出现在顶栏上，按整图平均会把它们一起算进去。
- View 侧的取色依据直接来自顶栏那块背景 Drawable：`TitleBar.topBarContentColor()` 用 `Drawable.resolveSolidColor()` 把「圆角底色 + 顶栏壁纸」的 `LayerDrawable` **逐层合成**回一个代表色（`TopBarWallpaperDrawable.solidColor` 提供壁纸层的平均色 + 当前 alpha）。这样"顶栏背景被谁改过"（透明导航栏 / 墨水屏纸白 / 页面自己置透明）都能自动跟着走；**禁止**再在取色处按分支重算一遍底色。
- **禁止**新增第二处取色：图标着色（`TitleBar.attachToActivity`）、标签栏/搜索框（`applyTopBarChildConfig`）、顶栏内的自定义子视图（如书架的分组名与箭头，见 `BookshelfFragment1.updateTitleColor`）都**必须**复用 `topBarContentColor()`，不得再出现 `getMenuColor(context, topBarTheme)` 或 `context.primaryTextColor` 直连。
- **必须**：页面顶栏的菜单（含 `SearchView` 形式的 actionView）用 `Menu.applyTopBarTint(context)`（`utils/MenuExtensions.kt`）着色，**不要**用 `applyTint(context)`——后者按"主题主色 / 背景色"取色，与标题不同源。"我的"里的子界面正是这种"标题在 Activity 的 TitleBar 上、菜单在 Fragment 的 MenuProvider 里"的结构，`applyTint(context)` 还会在 Activity 之后执行并盖掉正确取色，表现为"标题深色、图标与搜索框浅色"；只有对话框这类没有页面顶栏的场景才继续用 `applyTint`。
- **例外**：`skipTopBarConfig` 的页面（阅读页 / 漫画页菜单，见 §7.7.5）**不吃**这套统一取色。`BaseActivity.onCreateOptionsMenu` 遇到这类顶栏会回退到按主题取色，顶栏与菜单的前景色由页面自己负责（阅读页用 `ReadMenu.titleBarContentColor`，并在 `onPrepareOptionsMenu` 里给菜单图标上色）；这类页面的状态栏图标也要跟随**它们自己的顶栏底色**（阅读页：正文态按阅读背景明暗，菜单态按菜单顶栏底色），不能套用全局顶栏配置。
- **注意**：actionView 形式的菜单项（`Menu.iconItemOnLongClick` 把图标塞进 `ImageButton`）不吃 `item.icon` 上的 tint——`setTintMutate` 会 mutate 出新 Drawable 而 ImageButton 还拿着旧实例，所以 `applyTint` 会给其中的 ImageButton 重设一次 Drawable。
- 顶栏背景被调用方另行改掉的页面（音频播放页等 View 侧页面把顶栏改透明露出封面），改完背景**必须**调 `TitleBar.refreshTopBarContentColor()` 重算前景色，否则标题会停在"不透明底"时的旧配色上、与随后重算的图标不同色。（书籍详情页已整页 Compose 化，其透明顶栏改走 `ShTopBar(contentColor = …)` 在组合时经统一入口取色，见 §7.7.5。）
- 主界面与"我的"子界面的顶栏常压在**主界面壁纸**上（顶栏透明 + 页面背景色透明），只看 `context.backgroundColor` 会在"浅色背景色 + 深色壁纸"（或反之）时取反，这是顶栏撞色的主要来源。

#### 7.7.5 有意例外（改前必读，禁止"修掉"）

以下两处顶栏**有意**不走统一主题，属于设计决策而非 bug，**禁止**在无需求变更时把它们"接入"统一色：

- **书籍详情页**（`ui/book/info/BookInfoActivity.kt` + `ui/book/info/compose/`）：整页已 Compose 化（2026-10-24 阶段 0~2 完成，见 `docs/architecture/书籍信息页Compose化计划.md`）。顶栏仍**有意透明**——Compose 侧为 `PageTopBar(showBackground = false)` + `ShTopBar(contentColor = …, showDivider = false)`，使封面图从顶栏后方露出。改成统一色会破坏封面展示；但**前景色**仍走统一入口——组合时传 `resolveTopBarContentColor(context, Theme.Dark, null)`（旧 View 侧的 `refreshTopBarContentColor()` 调用随 binding 一并移除，Compose 重组自动跟随取色）。
- **书籍阅读页**（`ui/book/read/menu/`）：菜单已没有 View 顶栏（`ReadMenu` / `view_read_menu.xml` 都删了），整页是 Compose（`ReadMenuScreen`），状态在 `ReadMenuViewModel`；`activity_book_read.xml` 里只留一个 `ComposeView`。immersive 菜单的槽位跟随**阅读页背景色与文字色**（`ReadBookConfig.durConfig.curBgStr()` / `curTextColor()`，经 `ReadMenuRoute` 里的 `LegadoTheme(colorTokens = ...)` 注入）；非 immersive 直接吃 Reeden 槽位，不再用 `primaryColor`——跟随阅读主题是有意为之。

> 若确有需求要统一这两处（如"阅读页也想用全局顶栏壁纸"），需作为独立需求评审，禁止顺手改。

### 7.8 主题切换与页面重建

> 背景（完整证据链见 `docs/archive/主题列表应用主题后UI卡死根因分析.md` §15，2026-09-10 模拟器实测）：
> 日夜主题切换经 `AppCompatDelegate.setDefaultNightMode` 会触发 AppCompat **系统级再启动**（ActivityThread 直接重建新实例），
> 在此路径及 `Activity.recreate()` 原地重建路径下，重建出的 Compose 实例存在可达缺陷：**首帧组合正常，随后 snapshot 状态写入不再驱动重组/重绘**——
> 输入与 clickable 回调正常（`switchTab` 已执行）、`LaunchedEffect` 不重启、连 pointer 驱动的列表滚动都零帧；`Snapshot.sendApplyNotifications()` + `view.invalidate()` 手动唤醒均无效。
> 而同一进程内全新 `startActivity` 的实例全链路健康。二者差异仅在于窗口的建立路径（原地重建 vs 全新启动）。

本节为 Code Review 人工对照项：[人工] 不达标 PR 打回。

#### 7.8.1 重建路径选择（强制）

- **必须**：主题切换需要重建页面的，统一接管 `recreate()` 为「销毁 + 全新 `startActivity`」——新实例在前，再 `finish()` 旧实例，使新窗口以 **全新启动路径** 建立，规避系统原地重建带来的 Compose 重组冻结。**禁止**直接调用 `super.recreate()` / `Activity.recreate()`。
- **必须**：接管 `recreate()` 时应保留防重入守卫（`recreatePending` + `isFinishing`/`isDestroyed`），并记录本次重启的时刻（接管点记在 `recreate()` 里，或在 `onCreate` 记录实例创建时刻）；重建广播（`ThemeConfig.notifyRecreate` 合并窗口后迟到的事件总线 `RECREATE`）必须被「重启时刻 + 2s 宽限」拦截，避免二次重建打断正在建立的窗口。
- **必须**：宽限窗只对**主题状态未变**的请求生效——宽限窗内状态已变的请求是用户新的一次切换，必须放行。只按时间丢弃会把「配置已改、新窗口还是旧主题」的请求一并吞掉：回主界面时底栏与背景被 `onResume` 刷成新主题，内容区（Compose 页）却停在旧主题（表现为「底栏切换了、界面没切换」）。基线取「触发本次重启时生效的主题状态」，**模式 + 墨水屏开关 + 色板一起比对**：主题模式（日间/夜间/跟随系统）+ 墨水屏渲染开关 + 日夜 + 主题名 + 主色/强调色/背景/底栏色 + 背景图（含模糊）+ 透明底栏。墨水屏开关必须单列：它只改由 `ThemeConfig.applyTheme` 推导的 Reeden 槽位色板（ThemeStore 已退化为纯取色桥，色板不再写它），不改 `getDurConfig()` 读到的日夜偏好，只比色板会把「开关墨水屏渲染」当成没变化而吞掉。
  参考实现：`ui/main/MainActivity`（`recreate()` 接管 + `RECREATE_IGNORE_MS = 2000L` + `isLateRecreateEcho()` 状态比对）。
  例外（待补状态比对）：原主题列表管理页（`ui/config/theme/manage/`，已随原生主题包移除）曾有同样的接管与纯时间宽限，二次应用落在窗内时日夜切换仍由 AppCompat relaunch 生效，纯色变化会被延后重绘。
- **必须**：接管 `recreate()` 的主界面**必须**在 manifest 上挂 `AppTheme.Main`（`windowDisablePreview = true`）。重启期间系统按**系统日夜模式**给启动窗口（预览窗口 / Android 12+ splash）铺底，而应用自身的日夜模式是用户单独设置、可与系统不一致（如系统亮色 + 应用暗色），启动窗口会闪一屏与当前主题无关的底色；关掉预览窗口后保留旧界面内容直到新实例画出第一帧。**禁止**当成"冗余属性"删掉（冷启动入口是 `WelcomeActivity`，不受此主题影响）。
- **必须**：除 `recreate()` 之外，系统还会以「原地 relaunch」路径重建页面——未被 manifest `configChanges` 覆盖的配置变化（字体大小 `fontScale`、显示大小 `density` 等）与低内存回收后的恢复，都会**带着 `savedInstanceState`** 送一个新实例进来。这类恢复态（FragmentManager 一并恢复的 Tab Fragment + ViewPager 恢复的 adapter state）会与页面新建的 adapter 打架：ViewPager 容器里同时存在恢复的旧页面 view 与新页面 view，而它按 child 顺序布局，靠后的 Tab 被挤出可视区——表现为切到那些 Tab 时**整页空白**（只剩背景与底栏，连 View 顶栏都看不到）。因此接管 `recreate()` 的页面**必须**在 `onCreate` 里识别 `savedInstanceState != null` 的实例，把它也纳进「清任务 + 全新启动」路径（先 `super.onCreate(null)` 丢掉恢复态，再换新实例），并带一个**进程级**一次性标记兜底防重入。参考实现：`ui/main/MainActivity`（`onCreate` 拦截 + `freshRestartPending` + `restartFresh()`）。
  一次性标记**禁止**放在 intent extra 上：应用侧对 `Intent` 的增删不会回写到系统的 ActivityRecord，系统下次带恢复态重建本页时又会把那份带 extra 的 `Intent` 原样送回来，标记于是永远消费不掉、拦截对「重启过的实例」永久失效——症状（切到某些 Tab 整页空白）会在第二次以后的系统重建时回归。标记必须是进程级字段，读到即清空。拦截条件只需 `savedInstanceState != null`：全新启动建出的新实例本身不带恢复态，不会误触发重启。诊断手法：`adb` 下改 `font_scale` 让页面在后台被 relaunch，一次系统重建若只有一次 `onCreate` 就说明拦截被绕过了（正常应看到两次 `onCreate`）；此时 ViewPager 的 child 会多出未布局的恢复态页面（尺寸 0×0、x=0），切到对应 Tab 即空白。

#### 7.8.2 新建代码的优先方向（推荐）

- **强烈推荐**：纯 Compose 页面（不依赖 `values-night` 等 XML 资源的页面）主题切换**优先「状态驱动、不重建」**——把主题色作为可观察状态直接更新，Compose 自身完成重组重绘，从根上避开重建路径。`setDefaultNightMode` 只留给确实需要切换 XML 资源的场景（Dialog 样式、系统资源等）。
- **推荐**：新写主题切换逻辑前先对照本文件 §7 与 `ThemeConfig`/`LegadoTheme` 的现有实现，确认是否必须重建，能省则省。

#### 7.8.3 排查与迁移

- 发现「主题/顶栏/底栏等配置切换后，某些控件点击无反应、整页不刷新」时，先按三个探针定性：① 输入是否到达（clickable 是否执行）② snapshot 状态是否写入 ③ 重组探针是否触发。若①②通而③不触发，即为重建路径问题，按 §7.8.1 改造，不要改内容、不要堆「手动刷新」修复。
- 迁移老页面时，原主题列表管理页已按本节落地（该页现已随原生主题包移除，此条留作同类页面参照）；其它 `BaseComposeActivity` 页面如出现同类冻结，参照改造后再提交。

### 7.9 点击反馈（强制）

> 关键结论：**靠重组驱动的形变**（缩放、颜色状态）在快速点击时会因按下与抬起落进同一帧而「轻点没反应、按住一会儿才有」；ripple 与 `shPressIndication` 都在绘制层生效、不依赖重组，没有这个问题。下文把「自绘反馈」限定为 `IndicationNodeFactory`（绘制层），与「经重组的形变」严格区分。（原承载该结论的设置行装饰函数已随设置行迁移一并删除，结论仍适用。）

- _*存量 Sh* 页可点击元素默认走自绘圆角反馈（2026-11-21，仅存量）**：卡片列表项、导航栏项、顶栏标题、按钮等**有明确控件边界**的可点区，统一传 `indication = shPressIndication(tokens.foreground)`，外层按控件形状 `clip(RoundedCornerShape(tokens.radius))`（小图标用 `CircleShape`）。原因：当时 Sh_ 页未引入 M3 原语，M3 默认 state layer 的直角形状与 shadcn 圆角口径不符；且浅色主题下默认 ripple 取 `LocalContentColor = Color.Black`、不透明度 0.1f，叠在近黑主色上几乎不可见（这条由 `ShButton` 先踩出，见下条）。自绘反馈在绘制层生效、不经过重组，轻点同帧按下抬起也播得完。新 M3 页面按 [material3.md](./material3.md) §6 使用默认 M3 ripple state layer，不再套 `shPressIndication`。
- **自绘反馈的重载写法与作用域**：Foundation 1.12.x 的 `clickable(enabled, onClick)` / `combinedClickable(onClick, onLongClick)` 主重载**没有 `indication` 形参**；必须走 `clickable(interactionSource, indication, enabled, onClick)` 显式重载，两参数成对给，`interactionSource = null` 时由 `IndicationNodeFactory` 自建、`indication = null` 走「无需反馈」快路径（两者都不回退主题默认）。`shPressIndication(tokens.foreground)` 要求所在组合能拿到 `LocalAppColorTokens.current`，否则先补 `val tokens`。实现见 `ui/shadcn/ShPressIndication.kt`。
- **`Sh*` 组件内部保留默认 ripple**：菜单项、开关、复选框等已有自身选中态/动画反馈，不批量套自绘按压块（会与既有视觉冲突）。确要关掉反馈（Tab 切换、加载 footer 等已有独立状态表达的场景）传 `indication = null` 并注释说明；存量 Sh* 组件内部也**禁止**显式引 `material3.ripple`。`ShLineTabs` 单项即属此类：选中态由 2dp 指示条表达，默认 state layer 的灰块会被误读成选中底色。新 M3 组件直接使用 M3 默认 ripple，不套此限制。
- **按钮的史实（2026-11-14）**：`ShButton` / `ShIconButton` 走 `shPressIndication(contentColor)`（颜色取按钮自己的前景色），是最早从默认 ripple 切到自绘的控件。当时 Sh* 页未引入 M3 原语，不能靠 `ripple(color=…)` 或 `LocalContentColor` 改色，故用 foundation 的 `IndicationNodeFactory`：`DrawModifierNode` 收 `InteractionSource`，按下/抬起用 `Animatable` + `tween(AppMotion.SHORT)` 淡入淡出、逐帧 `invalidateDraw()`。这是存量 Sh* 的实现说明；新 M3 页面按 [material3.md](./material3.md) §6 使用默认 ripple state layer，不再新增自绘反馈。
- **裸 `pointerInput` 手势行没有按下态，必须自己补 `InteractionSource`（2026-11-14）**：用 `detectTapGestures` / `detectDragGestures` 之类自绘手势的可点元素不走 `clickable`，既不产生 `InteractionSource` 也不挂 `Indication`，按下时绘制层什么都不画——不是「动画被掐断」，而是压根没装上。做法是调用方 `remember { MutableInteractionSource() }`，修饰符链上挂 `Modifier.indication(source, shPressIndication(前景色))`，并在 `detectTapGestures` 的 `onPress` 里 emit `PressInteraction.Press`，用 `tryAwaitRelease()` 的返回值分别 emit `Release` / `Cancel`（长按成功时框架调 `pressScope.release()`、手势取消时调 `cancel()`，两者分别返回 true / false）。这里只在手势回调里**发 interaction**，视觉仍由绘制层的 `IndicationNodeFactory` 出，不违反下面那条「禁止在 `pointerInput` 里手写按压效果」；连点节流、长按回调等既有手势语义一行不动。范例见 `ui/login/SourceLoginDialog.kt` 的 `tapGestures`（书源 `loginUi` 的 `button` / `toggle` 行）。
- **自定义按压形变**（缩放/变色）：统一 `interactionSource` + `collectIsPressedAsState()` 读按压态，形变走 `graphicsLayer` / `Modifier.scale`（§7.6.2 通道），时长用 §7.6.1 微交互 150ms 档；**禁止**在 `pointerInput` 里手写按下/抬起检测实现按压效果。
- 行级列表/设置行等**无明确卡片边界**的紧凑行保留默认 ripple——轻点场景下经重组的缩放形变可能完全不可见（见本节引言）；有 `shListCard` / `ShCard` 卡片的列表项按本节首条走自绘圆角反馈。缩放形变适合卡片等大面积、值得视觉强调的元素。
- 触控目标 ≥ 48×48 dp 见 `accessibility.md` §15.3。
- 基准实现：`ShButton` / `ShIconButton`（自绘反馈 + 前景色）、`MainBottomBar` / `BookSourceScreen` / `RssArticleLists`（业务卡片与导航项自绘 + 裁圆角）、`ShLineTabs`（关掉反馈）、`CategoryTabs` / `LoadMoreFooter` / `ExploreShowItems`（去 ripple 的既有场景）。

### 7.10 墨水屏渲染（强制）

> 「启用墨水屏渲染」是**渲染层**开关（`AppConfig.isEInkMode`），不是主题模式：它不改日/夜，只在当前日夜基础上把色板换成灰阶（`ThemeConfig.applyTheme` 的墨水屏分支）、去掉阴影与动画，并把界面里的一切彩色内容转灰阶。色板与 XML 主题的取用见 §7.8.1 的状态比对。

- **必须**：统一在 **UI 根部罩一层灰阶**（`io.legado.app.lib.theme.EInkRender`），不要逐控件贴滤镜：
  - Compose：`LegadoTheme` 内包一层 `Box(Modifier.eInkGrayscale())`。放在 `LegadoTheme` 内部是刻意的——页面、弹窗、底部面板、下拉菜单各自的窗口都进这一层，新写的 Compose 代码自动跟着灰阶。
  - View：给窗口的**内容根**挂 `EInkRender.applyRootLayer(...)`。Activity 由 `LifecycleHelp.onActivityStarted` 统一挂（Compose 页面走 `BaseComposeActivity`、View 页面走 `BaseActivity`，两者没有公共基类）；`BaseDialogFragment` / `AndroidAlertBuilder` 各自给弹窗窗口挂一层（弹窗是独立窗口，Activity 的层盖不到）。**凡是自建 View 弹窗类都必须自己挂**——没走这两个入口的（如 `BottomWebViewDialog`，它继承 `BottomSheetDialogFragment`）漏挂就是一整块彩色。
  - 图层用 `LAYER_TYPE_HARDWARE` / `saveLayer`，内容不变时不重画；同类型 + 同一 Paint 的重复调用不会重建图层，所以可以安全带在每次 start 里调用。
- **禁止**：在图片 / 文本上再逐个贴滤镜。每张图、每段文字各开一层离屏合成比整窗一层更贵，而且漏一处就是一处彩色残留（文字里的**表情符号**是字体里的彩色字形，给文本 paint 挂 `colorFilter`、`Text.color` 都改不了，只有把绘制落到离屏图层再合成的做法能覆盖：整窗一层，或拿不到窗口时用本节下面那条的 `CharSequence.eInkGrayscale()`）。
- **禁止**：试图替换 `Activity.getSystemService(WINDOW_SERVICE)` 返回的 WindowManager 去兜住框架开的窗口（AppCompat 菜单弹窗等）。`Window.setWindowManager` 会把拿到的 WindowManager **强转成 `WindowManagerImpl`**，代理/包装一返回就是 `ClassCastException`（`Dialog` 构造期必崩）——这条已经踩过，不要重试。
- **必须**：**拿不到窗口引用的 View 文本**（典型：AppCompat 的子菜单弹窗——「选择分组」下拉就是框架自己创建的窗口，应用连它的引用都没有）用 `CharSequence.eInkGrayscale()`（`EInkRender`）把标题本身按灰阶绘制。菜单项标题里的用户数据（分组名 `🎧有声`、标签名…）会带表情符号，不吃灰阶色板。**只贴标题文本、不要贴整行/整页**：它是 `ReplacementSpan` + `saveLayer`，作用于一段文字的绘制。
  - **它只对含非 BMP 字符（代理对）的文本生效，这是硬约束不是优化**：换绘制方式的做法只在**非 boring 布局**下才会被调用。纯 BMP 的短标题（如「常用」「聚合书源」）会走 `BoringLayout`，那条路径**不调用替换 span 的 `draw`**，标题会整条变成空白——2026-10-13 实测：同一个「选择分组」下拉里带表情的项正常、不带表情的 6 项全部消失。所以 `eInkGrayscale()` 遇到不含非 BMP 字符的文本直接原样返回（这类文本本来就被灰阶色板变灰了，没什么要处理）；只含 BMP 表情（`❤️` 这类）的标题保持彩色，是刻意的稳妥取舍。
  - **禁止**改用 `MetricAffectingSpan` + `paint.colorFilter` 来绕开上面这条：它确实不影响渲染（不会把标题画没），但**只把汉字变灰、彩色表情照旧彩色**（同日实测：菜单里 😈📻🔶 仍是彩色），等于白做。
- **必须**：**Compose 自建窗口的弹层**要在自己的 `modifier` 上再贴一次 `Modifier.eInkGrayscale()`——`ShDialog` / `ShDropdownMenu` / `ShSheet`（以及存量 M3 `AlertDialog` / `DropdownMenu`）都会另开窗口，内容在**子组合**里：`MaterialTheme` 这类 CompositionLocal 会被继承，但根层那个 Modifier 挂在布局树上、**不会**被继承，于是这类弹层里全是彩色（书源名的 🍅🎵、条目元信息的 👍▶ 等）。_*Sh* 弹层内部已自贴，调用方不用管_*；项目自带的弹窗组件（`Sh*` 系列、`AppConfirmDialog` / `AppRadioChoiceDialog` / `AppSearchableChoiceDialog` / `AppTagGridDialog` / `AppModalBottomSheet` / `BookBottomSheet` / `ExploreKindSelectSheet`）也已内置，新写的弹层优先用它们。
- **必须**（存量 M3 `ModalBottomSheet` 的规则；`AppModalBottomSheet` 已重挂到 `ShSheet`，不受此限）：灰阶要贴在**内容根**（`content` 里最外层那个 `Column` 的 modifier），**禁止**贴在 `ModalBottomSheet(modifier = ...)` 上——sheet 的宿主自带 `offset { sheetState.requireOffset() }` 平移，而 `eInkGrayscale` 的 `saveLayer` 图层按节点尺寸从原点截取，贴在 modifier 上会让平移后的内容只剩上半截（表现为弹窗下半部分被裁掉、透出下层页面）。新的 `ShSheet` 已把灰阶贴在面板容器上（`graphicsLayer` 之后、无 offset 平移问题），也不受此条约束。
- **例外**：**窗口背景图**（`window.decorView.background`，如主界面壁纸）在内容根之外，根层盖不到，要按 `Drawable` 挂 paint 级滤镜（`ThemeConfig.getBgImage` 的 `withEInkFilter`）。这类滤镜不改解码结果、不额外开图层，代价可忽略；`CoverImageView` 等少量控件同样保留 paint 级滤镜作兜底。
- **例外**：视频窗口（`VideoPlayerActivity`）走 Surface 输出层，不做整层合成（见 `EInkRender.rootLayerExcludedActivities`），画面保持彩色。
- 滤镜作用在绘图层而不是解码结果上：同一个 Bitmap 关掉开关后仍是彩色的，不要为了墨水屏清 Glide 缓存，也不要在 Glide 请求上挂 `BitmapTransformation`（会多一份磁盘缓存副本）。
- 日/夜都用同一套灰阶、**不做反相**：主流墨水屏设备前光开启时图片也仍是灰阶，反相会把封面变成底片。
- 成本实测（1440×2560 模拟器、书架连续滚动 12 次）：平均帧耗时 12.78ms → 15.05ms（+2.27ms/帧），janky 帧仍为 0。整窗一层是这个开关的固有代价，改渲染方案前请重新测这条。

---

### 7.11 下拉菜单（ShDropdownMenu）

> 本节是存量 Sh* 页（`ShDropdownMenu`）的规格。新页面按 [material3.md](./material3.md) 直用 M3 `DropdownMenu` / `DropdownMenuItem`，不再新增 Sh* 包装。

- *_存量 Sh_ 页必须**用 `ShDropdownMenu`（`ui/shadcn/ShComponents.kt`）+ `ShDropdownMenuItem` + `ShDropdownMenuSeparator`。
- 面板规格：底色 `tokens.popover`、圆角跟全局 `tokens.radius`、1dp `tokens.border` 描边、阴影固定 6dp、最小宽 168dp、上下内边距 `AppSpacing.xs`；超长时面板自身 `verticalScroll` 兜住。
- 定位：相对锚点**右下展开 + 右对齐**，下方放不下翻上，横向夹进窗口（`PopupPositionProvider` 自己实现；M3 那套还处理上下翻页按钮、RTL 镜像、超出窗口高度的滚动定位，本项目菜单项都在 10 条以内，用不上）。锚点就是调用处外层那个 `Box`，常见写法：
  ```kotlin
  Box {
      ShIconButton(onClick = { menuExpanded = true }) { ShIcon(LucideIcons.EllipsisVertical, ...) }
      ShDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          ShDropdownMenuItem(stringResource(R.string.edit)) { onEdit() }
      }
  }
  ```
- 菜单项：高 40dp、左右内边距 `AppSpacing.md`、文案 `ReedenTypeScale.sm`（14sp）取 `popoverForeground`（禁用态取 `mutedForeground`）。`leadingIcon` / `trailingIcon` 是 20dp 的槽位（右侧常用于"当前选中"的对勾）。
- **点击即收起**：`ShDropdownMenuItem` 点完会自己调 `onDismissRequest()`（经组件内部的 `LocalShDropdownMenuDismiss` 下发），调用点**不要再写** `onDismissRequest()`。M3 1.4.0 的 `DropdownMenuItem` 并不自带这个行为（内部只是透传 `onClick`，整个库里没有 `LocalDropdownMenuExpandedState`——反编译确认），所以旧代码里到处都写着手动收起；这是替换时最容易漏掉、也最容易重复的一处差异。
- 浮层里的图标**必须**显式传 `tint`：浮层是独立窗口但会继承宿主的 `LocalTopBarContentColor`（同 §7.7.4），深色顶栏 + 浅色浮层会看不清。
- 灰阶由组件内部贴 `Modifier.eInkGrayscale()`（同 §7.10 的"Compose 自建窗口弹层"一条），调用点不用管。

---

### 7.12 列表容器与空态口径

> 「我的」页及 12 个子页面走查（2026-10-22）的结论：M3 已清零、无硬编码颜色，但列表容器出现过三种排布、空态有两代组件并存。本节把口径定下来，新页面照此执行；存量偏差只登记、不回溯，要改随专项。

#### 7.12.1 列表容器按「行的交互形态」选，不按页面心情选

| 场景                                                        | 容器                                  | 落地点                                                                                                                                                                                              |
| ----------------------------------------------------------- | ------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 管理型列表：行内有开关 / 更多菜单 / 长按多选 / 框选滑动手势 | **行级卡**：每行一张独立圆角卡        | `Modifier.shListCard()`（`ui/shadcn/ShCard.kt`）。行间留白由它自带的 `verticalMargin`（默认 `AppSpacing.xs`，上下各 4dp）承担，列表**不要**再叠 `verticalArrangement`；左右边距默认 `AppSpacing.lg` |
| 设置组：行即导航项 / 开关项，成组出现                       | **组级大卡**：整组一张卡 + 行间分隔线 | `ShSettingsPanel` + `ShSettingsRow`（`ui/shadcn/ShSettings.kt`）                                                                                                                                    |
| 遗留直排：旧 View 版即无卡片                                | 裸 `LazyColumn` + 组头                | 仅存量：全部书签（对齐旧 `item_bookmark.xml` 直排）。**新页面不得模仿**，要改随专项                                                                                                                 |

- 行级卡与组级卡不许混进同一页：一页里「有的行带卡、有的行不带」即违规。
- **卡片背景图 / 阴影档位 / 显示边框三项已整体删除（2026-12-16）**：`ShCard`/`ShSettingsPanel`/`M3Card`/`M3SettingsPanel` 一律纯表面色 + 固定 1dp 描边，`cardImage` 参数与所有调用点一并移除；列表项无需再传 `cardImage = false`。内边距 `cardPaddingX/Y` 与圆角 `cardRadius` 仍跟随主题。
- 阅读记录页（自绘记录卡 + 时间轴竖线）与网址记录页（`ShCard` 行级卡 + `contentPadding = PaddingValues(0.dp)` 让内层 `Column` 自定 12dp）是两个特许形态，尺寸常量已收进 `AppDimens` 的「阅读记录页 / 网址记录页」两段；新页面要自定义行内边距，照网址记录页这个写法，别再裸写。
- TXT 目录规则页（`TxtTocRuleScreen`）把行卡片的内容内边距 `cardPaddingX` 整页归零：页面根包一层 `LegadoTheme(colorTokens = LocalAppColorTokens.current.copy(cardPaddingX = 0.dp))`，`shListCard()` 调用本身不动。默认「16dp 外边距 + 16dp 内容内边距」= 内容距屏幕边 32dp，比旧版贴边布局（match_parent + padding 16dp）窄一圈；归零后合计 16dp，与旧版等价。主题编辑器里的「卡片左右内边距」滑杆对该页行卡片不再生效，是有意的偏离——该页子树里只有行卡片读这个槽位，别把这种包法扩散到还吃 `ShCard` / `ShSettings*` 默认内边距的页面。
- `GlassCard`（`ui/widget/components/card/`）是特许的「悬浮层」定制卡：半透明 `muted` 底、无内边距、不画主题卡片背景图，这些是与 `ShCard` 的有意差异；**但圆角必须跟随 `tokens.cardRadius`**（主题没单独给卡片圆角时等于全局 `radius`）。2026-11-15 已把默认值从写死 `16.dp` 改为该槽位，并移除首页瀑布项、按钮组、发现分类弹窗的 `8.dp` / `8.dp` / `12.dp` 覆盖；调用方不得再传写死的 `cornerRadius`，`cornerRadius` 参数保留只作局部特许覆盖，常态零调用点。

#### 7.12.2 空态只有 `ShEmpty`

- **必须**用 `ShEmpty`（`ui/shadcn/ShEmpty.kt`）：`title` 必给，`icon` 槽可选；错误态配 `titleColor = tokens.destructive`，「处理中」占位把 `icon` 传 `ShSpinner`。
- 空态图标尺寸统一取 `AppDimens.emptyStateIconSize`（48dp），禁止再写 64dp / 24dp 各页各调。
- `EmptyContent`（`ui/shwidget/EmptyContent.kt`，一行居中灰字）是上一代空态：**禁止引用**。2026-11-15 已把全仓 21 处外部调用（含 `shwidget` / `widget/keyboard` 两处组装层）统一换成 `ShEmpty(title = …)`；组件文件现零调用，暂保留以免删资源引发连锁引用。`BookshelfTagManageScreen.kt` 的同名私有函数是页面内自定义实现，不属于该组件。
- 空态外层 `Box` 必须显式 `contentAlignment = Alignment.Center`：`ShEmpty` 自身不 `fillMaxSize`，裸 `Box`（默认 TopStart）会把它怼在左上角——这是替换 `EmptyContent` 时最容易漏的一处。**例外**：给 `ShEmpty` 传 `Modifier.fillMaxSize()` / `Modifier.weight(1f)` 这类撑满约束时，其 `Column` 的 `Arrangement.Center` 已保证居中，无需再改外层 `Box`（本批 21 处替换走的是这条）。
- 空态标题优先用页面专属字符串（如 `cache_manage_empty`）；没有专属串时，管理页可用 `R.string.empty`。

#### 7.12.3 列表底部留白

- 整页列表 `contentPadding = PaddingValues(bottom = navigationBarBottomInset)` 即可，行间距由行自身 padding 承担；**禁止**再叠 `top = 8.dp, bottom = 8.dp + navigationBarBottomInset` 这类双份留白（阅读记录 / 网址记录两页 2026-10-22 已按五个管理页的口径拉齐）。
- 整页卡片列表的左右边距与卡间距走 `AppDimens.screenPadding` / `AppDimens.cardSpacing`（缓存管理页口径）。
- **设置子页例外**：`ConfigPageScaffold` 的内容盒统一 `navigationBarsPadding()` 承担底部导航栏 inset，子页列表**不要**再自己加 `navigationBarBottomInset`。六个设置子页的宿主**全部**是 `BaseComposeActivity`，一律走 `setLegadoContent` 的无条件 edge-to-edge，口径一致。历史背景：原来只有「沉浸式导航栏」开启时才 edge-to-edge，关掉时顶栏那一条由系统纯色接管，与「我的」页拼不上；中间态是给旧宿主 `ConfigActivity` 手动补 `setupLegadoComposeSystemBar() + enableEdgeToEdge()`，最后一页（备份与恢复）迁出后 `ConfigActivity` 已删除，这条路不再存在。

#### 7.12.4 行内小徽标的圆角

- 行内小徽标（HTTP 方法 / 状态码 / 来源标签这类非卡片元素）取 `ReedenRadii.xs`（4dp），**不跟** `tokens.cardRadius`——默认 12dp 会让小徽标发胖；先例见主题 token 编辑页（`ThemeTokensEditScreen`）。
- 这与 §7.2「圆角分两条路」不冲突：`ReedenRadii` 是主题圆角档位表本身（`tokens.radius` 就查它），不是另设的常量。

#### 7.12.5 设置行只有一份规格（`ShSettingsRow`）

> 「我的」页 UI 评审（2026-10-22）的产出：同一页面里曾出现三份并存的「设置行」规格，
> 且行内边距、行高、箭头各有各的写法。本节把它们收成一份，新代码照此执行。

- **水平内边距读 `tokens.cardPaddingX`**，不要写 `AppSpacing.lg`。主题编辑器里「卡片左右内边距」是 0–48 的可调项，行写死 16dp 的话，用户调完只剩卡片变了、行钉在原处，同一页出现两套内边距。`ShSettingsSectionTitle` 读同一个槽位（否则标题与文字列对不齐）。垂直内边距保持 `AppSpacing.sm`，**不要跟 `cardPaddingY`**（那是卡片的 16dp，会把行撑到 64dp）。
- **行高只有两档**：无副标题 `AppDimens.settingsRowHeight`（48dp）/ 有副标题 `settingsRowHeightWithSubtitle`（56dp）。**同一组内必须只有一档**——混着放行距节奏会突变，扫视时会被读成两组。
- **行底分隔线带左侧缩进**：`ShSeparator(insetStart = tokens.cardPaddingX + AppIcons.md + AppSpacing.md)`（有图标时；无图标只有 `cardPaddingX`）。线从文字列左缘起笔，图标与文字因此连成一列（shadcn 的 inset separator）。两个坑：①`cardPaddingX` 必须算进去，漏了线就比文字列左偏一个内边距，且主题调「卡片左右内边距」时线不跟着动；②`ShSeparator` 的 `padding` 必须排在 `background` 之前，写反了线仍会横贯到容器边缘。
- **行首图标默认 `mutedForeground`**，只有 `danger` 行用 `destructive`。一屏十几行图标全用 `primary` 等于把强调色平摊掉，反而没有一行是被强调的；层次改成「标题最亮 → 图标与副标题同级」。
- **右箭头（`showChevron`）的判定**：跳转类条目给；开关行、危险动作行（清空 / 删除 / 重置 / 退出）、**行尾下拉（`ShSelect`）行**不给——后两类点了就执行或是选值，给箭头会误导成"还要再进一层"；`ShSelect` 的 trigger 还自带一枚下拉箭头，行尾再画一个就是双箭头。下拉行在行定义里标 `kind = ConfigRowKind.Select`，判定统一收在 `ConfigSettingsScreen`（`!isSwitch && !isSelect && !row.danger`）与 `MySettingsRow.showChevron`（行定义里显式声明），调用方不要再各写一套。
- **行尾的独立控件（如 Web 服务的「⋯」）命中区 ≥44dp**：`ShIconButton` 默认 36dp，放进 48dp 高的行里不够点，显式传 `AppDimens.settingsTrailingButtonSize`。
- 原旧规格 `ui/shwidget/SettingsActionRow.kt`（60 / 22 / 14，只服务视频设置页）已删除。`AppDimens.panelRow*` 那批令牌只服务它，**新代码不要消费**；如无其它引用可一并清理。
- 旧组件 `AppSettingsPanel` / `AppSettingsSectionTitle`（`ui/widget/components/settings/`）已删除——它们的边框是硬编码 `border.copy(alpha = 0.6f)`，在主题里关掉「显示边框」时组级卡仍带描边（2026-10-22 用户报的 bug；该项主题开关现已删除，卡片统一固定描边）。三个使用点（编辑配色页 ×1、视频设置弹窗 ×2）已改用 `ShSettingsPanel` + `ShSettingsSectionTitle`。同目录的 `AppSettingsRowDecoration`（行底分隔线 + 圆角裁剪的 Modifier）与它的调用方 `SettingsActionRow` 均已删除，设置行改走 `ShSettingsRow` / M3 `ListItem`。

#### 7.12.6 精准管理 7 个子页的容器分工（2026-10-22 统一）

> 起因：7 个子页（网址记录 / 存储管理 / 下载管理 / 模块状态 / 书源回收站 / 文件管理 / 权限管理）
> 各自演进，列表容器一度有 7 套规格——`contentPadding` 从「只有 bottom inset」到「8/12/16dp 上下 + 双份 bottom」、
> 卡片从 `ShCard` 到裸 `Row` 到 `ShSettingsPanel`，模块状态的卡片甚至没有左右边距（贴屏幕边缘）。
> 本次按「行的信息密度」归成下表三档，**新页面照此选型，不要再按页自创第四档**。

| 页                                          | 档位     | 列表容器                                                                                                                                                                                                                          | 列表项                                                         |
| ------------------------------------------- | -------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------- |
| 网址记录 / 存储管理 / 下载管理 / 书源回收站 | 富卡片   | `contentPadding(start/end = AppDimens.screenPadding, bottom = navigationBarBottomInset)` + `verticalArrangement = spacedBy(AppDimens.cardSpacing)`；**带 Tab 行的两页（存储 / 下载）不补 `top`**，区段间隔由 Tab 的 `bottom` 承担 | `M3Card`（统一固定描边）                                       |
| 模块状态 / 文件管理                         | 纯文本行 | `contentPadding(bottom = navigationBarBottomInset)`，**不叠** `verticalArrangement`                                                                                                                                               | `Modifier.shListCard()`                                        |
| 权限管理                                    | 设置组   | `contentPadding(top = AppDimens.panelTopPadding, bottom = navigationBarBottomInset)` + `spacedBy(AppDimens.panelSpacing)`                                                                                                         | `ShSettingsPanel` + `ShSettingsSectionTitle` + `ShSettingsRow` |

- **富卡片档的内边距两条路都对，但一页内只用一条**：`ShCard` 默认取 `cardPaddingX/Y` 令牌（下载 / 存储走这条），或 `contentPadding = PaddingValues(0.dp)` 让内层自定（网址记录 12dp 是 §7.12.1 特许形态，回收站 14/12/12/4 是给三点按钮留触区的有意设计）。不要再出现第三种。
- **不要再给列表项覆写 `borderColor`**：回收站原来写 `tokens.border.copy(alpha = 0.3f)`，主题里关掉「显示边框」后这页仍带描边——与已删除的 `AppSettingsPanel` 同一类 bug，现卡片统一固定描边（该主题开关已删除）。
- **三页带 Tab 行的（存储 / 下载 / 编辑配色）垂直档位统一**：`ShTabs` 一律 `fillMaxWidth + padding(horizontal = 本页缩进, vertical = AppDimens.manageTabTopPadding)`，上下各 10dp；紧随列表的 `contentPadding(top)` 归 0，别再补 `cardSpacing`。水平仍各页自定（两页管理页 16dp / 编辑配色 12dp），见 §7.33。`manageTabTopPadding` 名字带 `Top` 是历史命名，KDoc 已按三页共用的垂直区段间隔重写。存储页搜索态下 `AppSearchBar` 自带 8dp 上下边距，与 Tab 的 bottom 相加是已知差异，别在调用点用负 padding 抵消。
- **状态点共用一个尺寸槽** `AppDimens.statusDotSize`（8dp）：顶栏徽标点（书源 / 网址记录）与模块状态行首的运行状态点都用它，不要再按页写 8dp / 10dp。
- **搜索框也已统一**：7 页里 4 页有搜索（网址记录 / 存储管理 / 书源回收站 / 文件管理），全部走 `AppSearchBar`。网址记录原来是唯一自拼 `ShInput` 的（不吃 `searchFieldBackground` / `searchFieldBorder` / `searchFieldFollowRadius` 槽位），已替换，hint 用既有资源 `search_url_record_hint`。
- 空态三处自搓（下载管理「64dp 图标 + 两行 BasicText」、文件管理「一行居中灰字」、书源回收站同款）已全部换成 `ShEmpty`。

**登记的三项已于当日全部收口（2026-10-22 晚）**：

- **徽标配色**：`CommonPageColors.kt` 新增页面级语义档 `pageSuccessColor()`（绿）/ `pageWarningColor()`（橙）/ `pageInfoColor()`（蓝）/ `pageSpecialColor()`（紫，当前唯一消费方是 POST 徽标），危险 / 错误态用 tokens.destructive、弱化 / 未知态用 tokens.mutedForeground，不再重复定义。网址记录的 `MethodBadge` / `StatusBadge` 已全部改走语义档，页面内 `Color(0xFF...)` 清零。**注意：调试工具（CurlTest / RegexTest / PingTest）、备份恢复对话框、首页模块里的同批 Material 原色尚未迁移**，它们是这组函数的下一个消费方。
- **模块状态文案**：4 条状态文案已资源化为 `module_status_running` / `module_status_idle` / `module_status_error` / `module_status_disabled`（中英两份），`ModuleRunStatus.label()` 改 `@Composable` + `stringResource`。
- **卡片行内微间距**：`DownloadTaskCard` 的 8 处裸 dp（4/8/12/24）已全部换成 `AppSpacing.xs/sm/md` + `AppIcons.lg`；`CacheManageBookCard` 复核时已全部走 `AppDimens.manage*` 令牌（登记时状态过时），无需改动。

**新口径**：页面内禁止写 `Color(0xFF...)` 语义色——交通灯需求一律先看 `CommonPageColors.kt` 的语义档有没有，没有就先在那里加一档再消费。

---

### 7.13 弹层宿主：一个弹窗只一层窗口

> 2026-11-12 第 30 批收口 `BlockRuleConfigDialog` 时的结论。历史写法有两类重复窗口：`ComposeView` 里再套 compose `Dialog`（`CustomHelpDocManageDialog`），以及 `DialogFragment` 的内容里放 `ShSheet`（后者自己还会开一个 `Dialog`）。

- **必须**：`BaseComposeDialogFragment` 的子类里**不再开** compose `Dialog` / `ShDialog` / `ShSheet`（默认参数时）。基类已经是弹窗窗口，再开一层就是双窗口、双遮罩；面板从内容区弹出的**二级确认**弹窗不在此列。
- **必须**：容器型面板要「窗口即面板」时，用 `ShSheet` / `ShDrawer` 的 `inWindow = true`，并在宿主 `onStart` 把窗口设成满屏透明——`setBackgroundDrawableResource(R.color.transparent)` + `setDimAmount(0f)` + `WindowCompat.setDecorFitsSystemWindows(window, false)`，再加 `setLayout(MATCH_PARENT, MATCH_PARENT)`；**根视图也要 `setBackgroundColor(TRANSPARENT)`**，因为基类 `onViewCreated` 会给它刷一层主题底色，不覆盖的话遮罩下面垫的就是这层色。
- **反向约束**：`inWindow = true` 的宿主若不满屏，遮罩只盖住窗口那一块，点外部收不起来；`decorFitsSystemWindows` 不开的话 `WindowInsets` 全是 0，面板会顶到状态栏下面。
- **面板型弹窗（`FragmentDialogSurface`）的 `onStart` 只写一行** `setupFragmentDialogWindow()`：它把窗口底色透明、`decorView` padding 归零、根视图底色透明、`setLayout(MATCH_PARENT, MATCH_PARENT)` 一次做完。**只调 `setLayout(...)` 会漏掉根视图那层主题底色**——窗口是满屏的、根视图又不透明，卡片圆角外就垫着一整块实色，看起来像「边框外还有大背景」（2026-11-13 源登录弹窗的实机反馈，同批全仓 20 个 `FragmentDialogSurface` 宿主逐个核过，只有它漏了）。窗口是否压暗由 `dimBehind` 控制，不要再自己往面板外面贴半透明色。
- **浮层宿主（`PopupWindow` / `WindowManager.addView`）里放 `ComposeView`，三件套要补到窗口根视图上，补自己没用**：这类窗口的内容是自己的 `PopupDecorView` / 独立根，与页面视图树断开；Compose 取 recomposer 是从**窗口根视图**开始找 owner 的，所以异常里的 `<view>` 是 decor 而不是 `ComposeView`——`IllegalStateException: ViewTreeLifecycleOwner not found from android.widget.PopupWindow$PopupDecorView`（2026-11-14 键盘工具栏 `KeyboardToolPop` 实机崩溃；栈里 `WindowRecomposer_androidKt.getWindowRecomposer` 的 receiver 就是 decor，第一版只在构造期给 `ComposeView` 自己打标，因此没修好）。做法：`showAtLocation(...)` **返回之后**立刻调 `ui/widget/components/ComposeViewOwners.kt` 的 `View.installViewTreeOwnersToWindowRoot(anchor)`（锚点传页面根视图），它沿 parent 链一路补到 decor、已有 owner 的层原样保留。时机之所以卡在这里：`show()` 只是同步把 decor 建好并交给 WindowManager，真正的 `onAttachedToWindow` 要等下一帧的 `Choreographer.doFrame`（崩溃栈正是这条路径），这会儿 parent 链已完整、组合还没建。构造期打标必然落空（decor 还没建）。ComposeView 本来就是 `addView` 进页面视图树的（`ShareNotePreviewOverlay` 底栏那种）没有这个问题，用同文件的 `ComposeView.installViewTreeOwnersFrom` 即可。会话式 `Dialog` 不用管——`AppCompatDialog` 继承 `ComponentDialog`，`show()` 时已经把三件套挂到 decorView 上。
- **`PopupWindow` 的高度不能让框架自己量，内容层要主动回报自然高度**：decor 是 `FrameLayout`，`WRAP_CONTENT` 在 `AT_MOST(屏幕高)` 下按上限取用（`View.getDefaultSize` 对 `AT_MOST` 返回 `specSize`），Compose 根因此收到整屏约束——2026-11-14 `KeyboardToolPop` 实机表现是内容自报高度正好等于屏幕高、浮窗铺满全屏把输入法顶掉，键盘一闪就收；日志 `键盘工具栏内容高 2235，视图 0x0` 就是这条链。做法（`ui/widget/keyboard/KeyboardToolPop.kt`）：窗口构造高度直接给 `1`（首帧 1px 透明，不遮任何东西），内容根用 `Modifier.layout` **以上限高度**（`KeyboardToolPop` 取屏幕 1/3）量一次（上限只是兜底：不设上限时二十多个按键按等分格子换行能排出两千多像素，窗口量成 `-1x2758` 比屏幕还高，把输入法整块盖掉）；`minWidth` 给 0，让内层 `padding` 能扣掉自己的边距；量完必须 `placeable.place(0, 0)`，否则只量不画。把 `placeable.height` 回报宿主，宿主再 `update(MATCH_PARENT, height)` 钉窗口高度。判据要用「窗口高度 ≠ 内容高度」而不是「内容是否变化」：`ViewCompositionStrategy.DisposeOnDetachedFromWindow` 会在每次 dismiss 后重建组合，第二次 show 时内容高度没变、窗口却又是 1px。View 时代那套「attach 前 `measure(UNSPECIFIED, UNSPECIFIED)` 预量」在 Compose 里失效（attach 前 `measure()` 恒为 0），别照搬。给宿主补内边距的一方仍要加上限兜底：量歪了按 0 处理，页面被顶到零高会连带输入法一起收掉，症状同样是「键盘弹出立刻退出」。排布口径（2026-11-14 定，见 `KeyboardToolContent`）：按键一律**单行** + `horizontalScroll`，按文字宽度自然排开——给 `Row` 里的格子 `weight(1f)` 等分、再 `maxLines = 1` 就会按格子宽截断，长按键变省略号；横向滚动给子项的是无限宽约束，文字自然铺满即「完整显示」，放不下就左右滑。行数因此不再可配，原「每行 N 个」那套（`AppConfig.showBoardLine`、`PreferKey.showBoardLine`、`show_line_number` / `setting_show_line_number` 两条文案）已随设置项一起删除，新加类似旋钮前先确认它真能改变排布。
- **edge-to-edge 宿主里的 `PopupWindow` 不会自动落在输入法上方，要按输入法高度往上抬**：浮窗是 `TYPE_APPLICATION_PANEL` 子窗口，`Gravity.BOTTOM` 贴的是**窗口**底边，不是输入法上沿。宿主走 `enableEdgeToEdge()` 之后窗口是全屏的、输入法盖在窗口上（不再把窗口压小），`showAtLocation(rootView, Gravity.BOTTOM, 0, 0)` 就把浮窗摆到屏幕底、整块藏进输入法里；页面那边却已经按「输入法 + 工具栏」留好了底部内边距，实机看起来是「留出的空位里什么都没有」（2026-11-14 `KeyboardToolPop`，日志 `窗口 -1x574` 尺寸对、位置错）。做法：`showAtLocation(rootView, Gravity.BOTTOM, 0, imeHeight)`——`Gravity.apply` 的 `AXIS_PULL_AFTER` 分支是 `outRect.bottom = container.bottom - yAdj`，y 就是「从底边往上抬」。输入法换了高度（切键盘、横竖屏）用 `update(0, imeHeight, MATCH_PARENT, height)` 跟着挪。判据别用「浮窗盖没盖住输入法」这种视觉现象反推，先看窗口尺寸正不正常（`AppLog` 打出宽高），尺寸对、位置错就是这条。
- **「输入法是否弹出」只认 insets，不要用 `getWindowVisibleDisplayFrame`**：edge-to-edge 的窗口不会被输入法压小，可见区域只反映「被别的窗口盖住」的部分，输入法频繁收发、页面自己改内边距时 `rect.bottom` 会来回跳——同一支键盘，实机日志先后报 `764` 和 `-121`，后者会被判成「输入法已收起」，于是浮窗 dismiss、内边距清零，症状是「键盘还开着、工具栏却没了」（2026-11-14 `KeyboardToolPop`）。统一读宿主在 `setOnApplyWindowInsetsListenerCompat` 里喂的 `insets.imeHeight`（= `WindowInsetsCompat.Type.ime().bottom`），让它同时决定显示/收起、浮窗抬升量、页面底部内边距，三者天然一致。顺带：`PopupWindow.inputMethodMode = INPUT_METHOD_NEEDED` 只保证「点浮窗不抢焦点、输入法不收起」，并不会让浮窗跑到输入法上面，别指望它。
- **例外**：`BottomWebViewDialog` 保留 `BottomSheetDialogFragment`——书源 JS 经 `upConfig` 直接调 `BottomSheetBehavior`，换宿主等于改对外契约。

### 7.14 同族多页共享骨架与列表键（2026-11-14 第 44 批）

> 本地导入 / 远程书籍两页原是一份 `activity_import_book.xml` + 两个 Adapter，整族迁移时定下的口径，适用于后续「一个基类挂多个子类页」的场景。

- **必须**：同族页共用一份 `XxxUiState` + `XxxScreen` + `BaseXxxViewModel` + `BaseXxxActivity`，差异只走 `state.origin` 分支与一张 `XxxActions` 回调表；不要按页面复制 Screen。宿主基类 `final override ComposeContent()` 统一组合与收集一次性事件，子类只实现 `buildActions()`，Composable 签名不出现 Activity。
- **必须**：列表行模型只放画得出来的字段与稳定 `key`，实体留在 ViewModel 的 `rawXxx` 里按 key 回查；选中集合上提到基类 VM，列表重发时用 `intersect(selectable)` 剔除已删除 / 已加入书架的 key。别把 `HashSet<Entity>` 塞进 Adapter —— 实体 `equals` 只比 id 时改名不重组，比全字段时选中态又会对不上（第 30 批 `RssSourceRow` 同型）。
- **必须**：平台动作（ActivityResult 目录授权、assets 帮助文档、`ArchiveUtils` / DAO / 跳转阅读、Fragment 弹窗）留在宿主；ViewModel 不持 Activity / View，只能用 `SharedFlow` 发 toast / 重新授权一类一次性事件。旧版 `suspendCancellableCoroutine + alert` 与 `permissionDenialLiveData` 都不再需要。
- 菜单取消菜单 XML：排序用 `ShDropdownMenuRadioItem`，布尔开关用 `ShDropdownMenuCheckboxItem`；菜单内容里遍历候选项一律用 `for`，`forEachIndexed` 的 lambda 不是 composable 上下文。
- **长列表选择弹窗不要直接用 `ShChoiceDialog`**：它内部是普通 `Column`，`ShDialog` 的 `heightIn(max = ...)` 会把超出的选项裁掉且滚不动。改成 `ShDialog` + `ShScrollArea(modifier = Modifier.heightIn(max = ...))` + `ShRadioGroup`，内边距只走 `contentPadding`，别用 `modifier` 加 padding。
- View 版 `ui/widget/SelectActionBar.kt` 与 `view_select_action_bar.xml` 已随最后两个消费方删除，全仓唯一实现是 `ui/shwidget/SelectActionBar.kt`；页面级多选栏不要再新建第二套，也不要用 `AndroidView` 包旧实现。

### 7.15 菜单状态、外部 Map 快照与导出目标 key（2026-11-14 第 45 批）

> 缓存 / 下载 / 导出页从 `VMBaseActivity + RecyclerView + 两份菜单 XML` 整页迁到 Compose 时定下的口径，适用于「配置项多、状态分散在全局单例 / 进程内 Map」的页面。

- **必须**：菜单里的布尔开关与「标题带当前值」的摘要项一律收进 `XxxUiState` 的菜单子状态；点完写回配置单例再刷新状态，不要在 `onMenuOpened` / `onPrepareOptionsMenu` 里手改 `MenuItem.isChecked` / `title`。`ShDropdownMenu` 自带 `verticalScroll`（无滚动条提示），十几项菜单直接放内容里即可，不用为此拆二级菜单页。
- **必须**：`CacheBook.cacheBookMap` / `ExportBookService.exportProgress` 这类进程内可变 Map 不是 Flow，事件总线回调里由 ViewModel 取一次快照重发列表行；别把 Map 直接塞进 Composable 当状态读，也别为它新造 LiveData。ViewModel 不持 Lifecycle，需要 `flowWithLifecycleAndDatabaseChange` 的 Room 流留在宿主订阅后喂给 `setBooks()`。
- **必须**：跨 ActivityResult 的「目标」用稳定 key（bookUrl / uri / path），不要用列表 position。过滤、排序、Room 重发都会让 position 错位；宿主用 `sealed interface XxxTarget` 记挂起目标，回调里按 key 回查实体再执行动作。
- **必须**：`BaseViewModel.execute` 默认上下文是 `Dispatchers.IO`。写回只在 Main 线程读的 HashMap 时，写回与紧接着的状态发布要一起放进 `withContext(Dispatchers.Main)`；`awaitAll()` 之后一次 `publish()` 就够，不必逐项通知。
- **必须**：表单弹窗的输入原文留在 Screen 的 `remember` 里，解析结果收在确认回调一次性传宿主；校验失败时宿主只 toast、**不 dismiss**，输入不会丢。`(X) -> Unit` 回调的 lambda 末尾若写 `lifecycleScope.launch { }`，显式补一行 `Unit`，别让返回类型被推断成 `Job`。
- **资源删除**：`dialog_edit_text.xml` 这类通用弹窗布局还有 5 个活消费方，迁移单页时只删本页独有的 `dialog_select_section_export.xml` / `item_download.xml` / 菜单；删 Adapter 时同步清 `lint-baseline.xml` 里以该 Adapter 路径为 location 的条目。

### 7.16 正文就是长命 View 的页面（2026-11-14 第 46 批）

> 第 43 批代码编辑页定下口径后，内置浏览器页与图片裁剪页复用同一套做法。适用于「正文不是列表/表单，而是一个或多个没有 Compose 等价物的 View」的页面。

- **必须**：宿主 `onActivityCreated` 里手工构造一个稳定的 `FrameLayout` 根容器，把 WebView / 自绘 View 都 add 进去，再整体交给 `AndroidView(factory = { root })`；不要在 Composable 里逐个 `AndroidView` 拼子 View。多个 View 靠 `FrameLayout.LayoutParams` 联动（裁剪框决定图片 View 的宽高偏移）时更是如此——Compose 侧改不了这些参数，也测不到 attach 前的尺寸。
- **必须**：容器的显隐、addView / removeAllViews、全屏视频的 `CustomViewCallback`、系统栏与屏幕常亮、WebView 历史栈都留在宿主；Compose 侧只用 `uiState` 表达「顶栏是否可见」「进度多少」「弹窗是哪一个」。`AppScaffold` 的 `topBar` 为空时 content 占满窗口，全屏视频容器铺满 content 就能盖住整页。
- **必须**：`WebViewPool` 这类带池化生命周期的 View 不要在 `AndroidView(factory = { WebViewPool.acquire(...) })` 里申请，`release` 会找不到配对；获取与释放都放宿主的 `onActivityCreated` / `onDestroy`，`factory` 只返回已经挂好子 View 的容器。
- **必须**：命令式菜单、系统 `AlertDialog` / `selector` / `longSnackbar` 一律收进 `sealed interface XxxDialog` + `ShDialog` / `ShChoiceDialog`；`ShDialogActions` 的 `onConfirm` 不自动关窗，宿主在动作里显式 dismiss。进程内静态开关（companion `var`）继续由宿主持有，Compose 只读投影、勾选时写回。
- **必须**：删菜单 XML 前逐个反查 `@+id` 的定义者。同名 id 常被多份菜单重复定义（本批 `menu_disable_source` / `menu_ok` / `menu_view_cookie` 各有第二处定义与活消费方），删掉一份不等于 id 消失；新代码不要残留任何 `R.id.menu_*`。同理删布局时同步清 `lint-baseline.xml` 里以该布局或该 Activity 为 location 的条目。
- **顺手修 lint**：迁移时把恒真的 `SDK_INT >= P` 分支、`Uri.parse` / `Bitmap.createBitmap` / `BitmapDrawable` 换成 KTX 等价写法（`toUri` / `createBitmap(w, h)` / `Canvas.drawBitmap(bitmap, matrix, null)`），否则删掉的基线条目会变成新告警。minSdk 29 时 `ImageDecoder` 可直调，`BitmapFactory` 降级路径仍保留作为解码失败兜底。
- **颜色**：内容区画布色可以留在宿主 View 层（`FrameLayout.setBackgroundColor`），但 Compose 底栏不许写死 `#FF111111` / 白色，跟随 `LocalAppColorTokens` 的页面色板；Composable 体内不出现 `Color(0xFF...)`。

### 7.17 整页固定深色与 Popup 浮层（2026-11-14 第 47 批）

> 音频播放页是剩余页里唯一「背景是模糊封面、前景恒用白字」的页面，也是最后一个用 `PopupWindow` + 自绘 `View` 做浮层控件的页面。适用于同类「图底深色页」。

- **必须**：整页固定深色时在最外层包 `LegadoTheme(colorTokens = remember { AppColorTokens.reedenDark() })`，不读应用主题。这类页面按「模糊封面 + 遮罩 + 白字 + 浅底深图标」设计，浅色 tokens 的 `background` 会把封面整片盖掉，`primary` / `onPrimary` 也正好反过来（红底白图标）。代价是系统栏图标要自己定：`onPostCreate` 里 `setLightStatusBar(false)`，且必须晚于 `enableEdgeToEdge()`——后者按日/夜间模式自动决定图标颜色，浅色模式下推出的深色图标落在深色封面上等于看不见。
- **必须**：`BookCover.loadBlur`（Glide 变换链）与 `LyricViewX` 这类没有 Compose 等价物的 View 走「宿主稳定容器字段 + `AndroidView(factory = { container })`」，容器与子 View 都在 `onActivityCreated` 里构造，工厂只负责挂载。显隐是两处协同：Compose 侧 `state.hasLyric` 只决定是否给歌词区留 `weight`，View 侧 `visible()` / `gone()` 决定内容本身——只改前者会留一片空白，只改后者会叠在封面上。
- **必须**：秒级事件驱动的 `ShSlider`（播放进度、缓存百分比、下载进度）不能直接读 `uiState` 里的值当滑块位置。屏内留 `var dragging: Int?`，显示用 `dragging ?: state.progress`，`onValueChangeFinished` 里才提交并清空；否则手指拖动时下一帧推送会把滑块弹回原位。这是旧版 `SeekBar.onProgressChanged(fromUser)` 判据的等价物，但不必再区分「程序设置」与「用户拖动」。
- **必须**：`PopupWindow` + 自定义 `View` 的浮层换成同窗口 `Popup(alignment, offset = IntOffset(...), properties = PopupProperties(focusable = true))` + `ShSlider`。`focusable = true` 才有点外部关闭；纵向偏移按锚点上方控件高度算（底栏 96dp）。拖动值只留在 `remember(kind)` 里，松手一次提交，避免拖动过程中反复重启播放器 / 重设定时器。
- **必须**：`Modifier.clickable` 没有 `onLongClick` 参数，要长按就换 `Modifier.combinedClickable` 并在函数上补 `@OptIn(ExperimentalFoundationApi::class)`；`.size()` 必须排在 `.clip()` / `.shadow()` 之前，否则裁剪与阴影按内容尺寸算。加载态用同尺寸 `ShSpinner` 顶替图标，不要叠一层圈。
- **必须**：`super.finish()` 之类不能在 lambda 里调。退出流程有多态（直接退 / 已询问过 / 弹确认）时抽 `private fun finishDirectly() = super.finish()`，各入口统一走它，并用一个 `exitPrompted` 防重复弹窗。
- **顺手统一**：底栏一排按钮不再「固定 dp + `Spacer` 撑开」，改为 `Row` + `Modifier.weight`（主按钮可 `1.2f`）后每格内部居中；横竖屏不再拆 `layout` / `layout-land` 两份，改读 `LocalConfiguration.current.orientation` 一个分支，封面尺寸用两个 `Dp` 常量区分。

### 7.18 下滑关页手势与「页面即浮层入口」（2026-11-14 第 48 批）

> 朗读页与音频播放页同型，§7.17 的整页深色口径照用。这一批多出两件事：整页靠下滑手势关闭，以及页面自己就是全局浮层（朗读迷你栏）的宿主。

- **必须**：`NestedScrollView` 的 `setOnTouchListener` 下滑关页改用 `Modifier.nestedScroll` + `NestedScrollConnection.onPostScroll`：判 `source == UserInput && available.y > 0f && scrollState.value == 0` 累加位移，过阈值才调回调，并**返回 `Offset.Zero` 不消费**，否则滚动手感跟着变。旧版 `dy > abs(dx) * 1.3f` 的横向抑制不用搬——`available` 只带纵向未消费量，横向手势到不了这里。阈值用 `LocalDensity` 换 px，回调经 `rememberUpdatedState` 持有，`remember(scrollState, threshold)` 建连接对象，别把回调 lambda 当 key。
- **必须**：页面自己就是某个全局浮层的入口时（朗读页之于朗读迷你栏），先查 `BaseComposeActivity` 上有没有对应开关钩子；没有就补一个 `open fun` 默认读 `AppConfig`，本页 `override` 关掉，`ComposeActivitySupport` 里的通用宿主改转调宿主钩子。否则那层浮层会压住本页底栏。
- **必须**：「勾选即生效 + 确认再落一次」的双写弹窗合并成确认一次提交：勾选与滑块值都留在弹窗本地，`onConfirm` 一次交全部参数，宿主写完配置再触发重读（`pause → upXxx → resume`）。中途关窗不留半截状态。
- **必须**：内容超屏的整页滚动列用 `Modifier.fillMaxWidth()` + `verticalScroll`，不要 `fillMaxSize()`——后者把高度钉在上一级约束上，`verticalScroll` 的测量与 `navigationBarsPadding` 都会跟着跑偏。
- **顺手**：`BasicText` 没有 `textAlign` 参数，对齐写进 `style.copy(textAlign = …)`；主线程阻塞的查库（`getChapterCount` 之类）挪进 `lifecycleScope.launch` + `withContext(Dispatchers.IO)`。

### 7.19 搜索框顶栏、动态范围菜单与「可见性 ≠ 可用性」（2026-11-14 第 49 批）

> 搜索页把 `AppCompat SearchView`、`onMenuOpened` 动态菜单、五份 LiveData、三个 Adapter、四个命令式弹窗堆在一个 Activity 里。适用于「输入框在顶栏中间、菜单内容随状态重建」的页面。

- **必须**：搜索框塞进顶栏时用 `ShTopBar(contentLayout = { ShInput(modifier = Modifier.weight(1f), …) })`——`contentLayout` 的 receiver 就是 `RowScope`，`weight` 直接可用；一旦传了 `contentLayout`，`ShTopBar` 的 `title` 便不再渲染，`title` 仍要按语义给（它只剩文档作用）。提交语义走 `KeyboardOptions(imeAction = ImeAction.Search)` + `KeyboardActions(onSearch = …)`，焦点变化走 `Modifier.onFocusChanged`，不要指望 `SearchView` 那套 `setOnQueryTextListener`。
- **必须**：`onMenuOpened` 里 `removeGroup` 重建 + `setGroupCheckable(group, true, false)` 的「可点但勾不亮」语义，在 Compose 里拆成两段声明式渲染：已选条目 `ShDropdownMenuCheckboxItem(checked = true)`（点击 = 移除），未选条目 `checked = false`（点击 = 换成它）；超出折叠用 `enabled = false` 的 `ShDropdownMenuItem` 显示「...+n」。旧版「一条都没勾就回落默认」这种兜底判断不要搬，直接把「是否全选」做成 `uiState` 的一个布尔字段。
- **必须**：同一份数据派生出的多个计数（结果数 / 屏蔽数 / 完成进度）只在一处算。旧版把过滤放一个 LiveData 的观察里、把计数放另一个观察里，两处都能改数，注释得写「确保口径一致」；合成一份 `StateFlow` 后由 `publishBooks()` 一次落 `books` / `totalCount` / `blockedCount`，其余全是 `val xxx get() = …` 派生属性。
- **必须**：逐行的外部查询（书架状态、是否有更新）改成 `Map<key, 状态>` 预计算：`BookshelfMatcher.refreshSignal` 触发重算整张表，行内 `map[key] ?: 默认值` 查表。旧版是 Adapter `bind` 里回调宿主 + `notifyItemRangeChanged(payload)` 刷新，Compose 侧没有 payload。key 要能区分「同名同作者不同源」，本页用 `"$bookUrl|$name|$author"`。
- **必须**：`LazyColumn` 的触底自动加载加「真的滚动过」判据——`snapshotFlow { lastVisible to total }` + `distinctUntilChanged` 之后，再要求 `canScrollBackward && !canScrollForward`。否则首屏结果一屏放得下时立刻被判「到底」，会连环翻页把用户没看过的页全拉下来。短列表交给页内按钮。
- **必须**：照搬旧版的显隐逻辑前先确认那个状态下的动作真能跑。本页旧版 `searchFinally()` 在手停后仍会显示「继续」按钮，但 `cancelSearch()` 内部已把 `mSearchId` 清 0，再 `search("")` 会在 `if (key.isEmpty()) return` 处直接返回——那个键点了什么都不做。迁移时保留同样的**可见性条件**（手停即隐藏），于是「继续」只在自然搜完且还有更多时出现，动作也真的能接上分页；不要为了「看起来对齐」把死键也搬过来。
- **顺手**：结果行先在仓里找同构的现成行组件（本页直接复用发现页的 `ExploreShowListItem`，本来就是照 `item_search.xml` 画的），差异用可选参数表达（`originCount: Int? = null`，默认不画、发现页零改动），不要为「多一个角标」新写一份 Adapter + 布局。计数角标用 `ShCountBadge`（`count <= 0` 自身不渲染）。书籍底部弹窗由 `state.sheetBook` 驱动 `BookBottomSheet`，别再 `addView(ComposeView)` + `onDestroy` 手工摘除。

### 7.20 跨页共用的文章列表与「多页并存 → 单页切换」（2026-11-14 第 50 批）

> 订阅分类页（ViewPager + 每页一个 Fragment + 5 个 Adapter）与订阅主页（已是 Compose）画的是同一份文章列表。适用于「同一份数据在两个入口以不同容器呈现」的页面。

- **必须**：动手前先确认仓里是否已有同构实现。本批的实质工作是把主页的 `ModernRssController` + 5 种样式列表提升成两页共用的 `RssArticleController` / `RssArticleLists`（迁到 `ui/rss/article/compose`，避免分类页反向依赖主页模块），分类页只补一个入口方法与顶栏。反过来照旧版重写一遍，会得到两份同样的分页 / 屏蔽 / 布局循环逻辑。
- **必须**：共用控制器按入口分支，不要在一个方法里堆 if。主页是 `selectSource(source)`（一次一个源、切源重解析分类），分类页是 `openFromIntent(source, sortUrl, searchKey, sortName, restoreIndex)`（分类 / 搜索词 / 目标分类都可由外部指定）。两者最终都收敛到同一个 `loadSort(index)`。
- **必须**：`ViewModel.initData(...)` 这类「传什么就覆盖什么」的方法，共用控制器再调一次时要把当前值原样传回去。`openFromIntent` 只传 `sourceUrl` 会把刚读到的 `sortUrl` / `searchKey` 清成默认值，表现为「编辑源回来后分类丢了、搜索态退不出来」。
- **必须**：下拉刷新统一用 M3 官方 `PullToRefreshBox`（`androidx.compose.material3.pulltorefresh`），自绘 `ShPullToRefreshBox` 已删除；外层仍要 `CompositionLocalProvider(LocalOverscrollFactory provides null)` 关掉平台 overscroll。foundation 1.12 里给滚动容器传 `overscrollEffect = null` 是反效果（语义是「改用局部工厂」），位移会被平台拉伸弧先吃掉，`onPostScroll` 收到的 `available` 恒为 0。
- **必须**：刷新态与首屏加载态分开两个字段。`footer.isLoading` 的初值就是 true（首屏还没到），拿它驱动下拉指示器会让指示器一进页面就常驻；`RssArticleController.refreshing` 只在 `refreshCurrentSort()` 里置 true、在 `onFinally` / `onError` 复位。
- **必须**：ViewPager 多页并存改成「标签条 + 单页内容」时，一并删掉 `FragmentStatePagerAdapter` / `fragmentMap` / `POSITION_NONE` / `instantiateItem` 手工登记与每页的 ViewModel——这些都在为「多页同时活着」服务，单页后全无意义。多行手写标签（`HorizontalScrollView + LinearLayout + TextView + StateListDrawable` + `ensureTabVisible`）换成 `ModernTagBar`（≥12 项给 ▾ 打开 `TagGridDialog`），与主页、发现页同款。
- **必须**：`Activity` 里重建控制器时，缓存态（当前分类下标）写回 ViewModel 并在 `openFromIntent` 的 `restoreIndex` 里读回；`sortName` extra 只在外部指定分类时存在，不能当作恢复来源。
- **顺手**：删布局前把 `@+id` 全部取出逐个反查——`git show HEAD:<布局> | grep -o '@+id/\w*'`，再看每个 id 在别处是否还有定义、代码里是否还有 `R.id.xxx`。本批 `menu_page` 一度被 `R.id.menu_page_anim` 前缀命中误判为「有引用」，精确边界（`R\.id\.menu_page([^A-Za-z0-9_]|$)`）之后才确认可以删。

### 7.21 WebView 页整页 Compose 化（2026-11-14 第 51 批）

> 订阅文章阅读页：顶栏 / 进度线 / 页内查找栏 / 菜单全部换 Compose，内容区仍是 `WebViewPool` 里的实例。适用于「内容区是第三方 View、周边全是平台控件」的页面（同型：第 46 批内置浏览器 `WebViewActivity`）。

- **必须**：宿主先建好稳定容器再进组合。`webContentRoot: FrameLayout` 里依次放 `webViewContainer`（WebView）与 `customWebViewContainer`（网页全屏视频），Compose 只写 `AndroidView(factory = { webContentRoot })`。全屏切换仍是 View 的 `visibility` + `addView` / `removeAllViews`——它不是「界面状态」，让组合托管会踩到「容器已有 parent」与「回调先于组合到达」两类问题。
- **必须**：全屏视频出现时收起顶栏（`state.topBarVisible = false`），内容区才会铺满整屏；旧版是把包住顶栏的 `ll_view` 置 INVISIBLE，Compose 没有 INVISIBLE 语义，靠「不画顶栏」等价表达。
- **必须**：自绘进度条换 `ShProgress` 时加「`progress > 0` 才画」。旧版 `RefreshProgressBar` 进度 0 时宽度为 0（看不见），而 `ShProgress` 带底色轨道，0 进度也画会多出一条横线；`ShProgress` 默认 4dp，阅读页要 `Modifier.height(2.dp)` 压成细线（外层 `height` 优先，组件内部的 `height(4.dp)` 会被约束住）。
- **必须**：整页 insets 从 `setOnApplyWindowInsetsListenerCompat` 改 `Modifier.navigationBarsPadding().imePadding()`。旧版给根布局补的是 `systemBars | ime` 的底边距，就是「导航条留白 + 键盘弹出时内容上移」两件事。
- **必须**：返回键拆成两条路。顶栏 ← 是「关页」（旧版 `TitleBar` 的 Up 走 `supportFinishAfterTransition()`），系统返回才是「查找栏 → 全屏 → 网页历史 → 关页」。合成一个回调会让顶栏返回变成退历史。
- **必须**：`imeOptions=actionSearch` 换 `KeyboardOptions(imeAction = ImeAction.Search)` + `KeyboardActions(onSearch = …)`；打开输入框只需 `FocusRequester.requestFocus()`，输入框拿到焦点会自己拉起输入法（不要为 `LocalSoftwareKeyboardController` 加 `@OptIn(ExperimentalComposeUiApi::class)`，仓里没有这个先例）。
- **顺手**：`EditText` 配 `ImageButton` 的查找栏，换 `ShInput` + `BasicText`（计数）+ `ShIconButton`，浮在内容区底部时排在 `AndroidView` 之后即可叠在上面，不必再要 `elevation`；「点空白收键盘」Compose 不会自动做，仍在宿主 `dispatchTouchEvent` 里按落点判断。
- **顺手**：Lucide 里同一图标没有「实心 / 描边」两态（如 `Star`），状态差异改用 `tint`（已激活用 `tokens.primary`，否则 `LocalTopBarContentColor.current ?: tokens.mutedForeground`），不要为了两态去引第二套图标库。

### 7.22 播放器 / 长命 View 页整页 Compose 化（2026-11-14 第 52 批）

> 视频播放页：顶栏、菜单、信息区、章节条全换 Compose，播放器与简介容器仍是 View 实例。适用于「内容是一个活了很久、内部还有自绘子 View 的第三方控件」的页面（同型：第 43 批代码编辑页、第 46 批内置浏览器、第 51 批订阅阅读页）。

- **必须**：控件自己算的尺寸要搬进状态。旧版写 `playerView.layoutParams.height = …`，进了 Compose 之后 `AndroidView` 会用上一级的约束覆盖 View 的 `layoutParams`，写进去当场被冲掉、表现为「播放器永远是初始高度」。做法是 `computeXxxHeight()` 算出 `Dp` 写进 uiState，屏里 `AndroidView(modifier = Modifier.height(state.playerHeight))`；首帧前先把默认比例算好，别留 `0.dp`。
- **必须**：进程级单例（`object` 持有的一堆 `var`）不能直接当状态读，收一个 `refreshState()` 把要画的字段整体 `copy` 进 uiState，所有「改完字段再手动写控件」的调用点换成它。**例外字段单独排除**：由事件总线 / 启动参数写入的 `title` 若也用单例值兜底，会把章节名冲掉。
- **必须**：options menu 四件套（`onCompatCreateOptionsMenu` / `onPrepareOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）整体换成 `ShTopBar` 的常驻图标位 + 溢出菜单 + 一个枚举分发。旧版靠 `onPrepareOptionsMenu` / `onMenuOpened` 现算的可见性，改成 uiState 上的布尔字段，菜单声明处直接 `if (state.xxxVisible)`。
- **必须**：`RecyclerView` + 自定义 `Adapter` 换 `LazyRow` 时，选中态交给 uiState，适配器里那对 `notifyItemChanged` / `updateSelectedPosition` 直接删。旧版 `LinearSmoothScroller` + `postDelayed(200)` 的定位换成 `LaunchedEffect(list, index) { state.animateScrollToItem(index) }`——Lazy 列表组合完成即可滚动，不再需要等布局。
- **必须**：`View.longSnackbar(...)` 这类接收者是 View 的扩展，在 Compose 页没有「根 View」可用，改用 `window.decorView` 承载。
- **必须**：`supportActionBar?.hide()` 与成组的 `gone()` / `visible()` 换成「不画顶栏 / 不进组合」。Compose 没有 INVISIBLE，只有「画」与「不画」；全屏这类场景本来就由第三方控件在自己的窗口层绘制，Compose 侧收起即可。
- **顺手**：像 `ScrollTextView`（自带惯性滚动 + `maxLines` 折叠）这种控件别试图用 `BasicText` 重写，保留 View 容器整块塞进 `weight`。判断标准是「它自己有 `onTouchEvent` / `OverScroller`」，有就留。
- **顺手**：长命 View 手工构造（`XxxView(context)`）时，它在被加入视图树之前 `layoutParams` 是 `null`——旧代码里读 `view.layoutParams.width` 的地方（XML inflate 时上一级布局已给过）会直接 NPE，构造后要显式赋一个 `ViewGroup.LayoutParams`，或干脆把那段逻辑改成状态驱动。

### 7.23 手工搭 View 树喂给 AndroidView（2026-11-14 第 53 批）

> 漫画阅读页：宿主换成 Compose，`activity_manga.xml` 删掉，但内容引擎、状态条、菜单浮层三块仍是 View。适用于「页面布局本身就是三块长命 View 的堆叠」的情况（同型：第 43 / 46 / 51 / 52 批）。

- **必须**：删掉布局后手工建树要自己给 `LayoutParams`。`FrameLayout(this).addView(child, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))`——`MATCH_PARENT` 是 `ViewGroup.LayoutParams` 的静态字段，不 import `android.view.ViewGroup.LayoutParams.MATCH_PARENT` 直接写会 `Unresolved reference`；`layout_gravity` / `layout_marginBottom` 那套在代码里变成 `gravity` / `bottomMargin`，写在 `LayoutParams` 上而不是 View 上。
- **必须**：加子 View 的顺序就是绘制顺序与命中顺序，照搬旧 XML 的层级。菜单浮层必须最后加，否则它盖不住状态条、也接不到点击。
- **必须**：`TitleBar` 这类在 `onAttachedToWindow` 里 `setSupportActionBar` 的控件，只有当宿主仍是 `AppCompatActivity` 链路时才工作。`BaseComposeActivity` 继承 `AppCompatActivity`，所以 options menu 照旧挂在它身上；但如果把它塞进 `Dialog` 或无 Activity 的 `ComposeView` 宿主，菜单会静默消失。
- **必须**：菜单钩子要改回标准签名。`onCompatCreateOptionsMenu` / `onCompatOptionsItemSelected` 是 `BaseActivity` 自己加的一层转发（内部才是 `onCreateOptionsMenu` / `onOptionsItemSelected`），`BaseComposeActivity` 没有它们，照抄会 `overrides nothing` + `super` 处 `Unresolved reference`。同时 `BaseActivity.onOptionsItemSelected` 里那两行 `android.R.id.home → supportFinishAfterTransition()` 没了——顶栏返回箭头不会自己 finish，得在新钩子里第一行补回来。
- **必须**：页面里纯粹的「加载 / 失败覆盖层」一定是 Compose 状态机，不要为了少改代码把那个铺满的 `FrameLayout` 也留着。旧版这类覆盖层往往有 3~4 个互相 `isGone` 的容器（整块 / 转圈行 / 失败行 / 重试按钮），收成一份 `data class` 的布尔字段，`if (state.loading)` 决定画不画。
- **顺手**：转圈用 `ShSpinner(size = …)` 而不是 `CircularProgressIndicator`；旧 XML 的 `app:indicatorColor` / `trackThickness` / `indicatorSize` 在新写法里只剩 `size` 与 `color` 两个参数。
- **顺手**：旧布局里写死的中文（如「重新加载」）先查 `strings.xml` 有没有近义键（`retry` / `refresh` / `load_error_retry`），能复用就不新增文案键，台账里「零新增文案」这条才不会破。

### 7.24 整块换掉命令式菜单浮层（2026-11-15 第 54 批）

> 漫画菜单浮层（旧 `MangaMenu` + `view_manga_menu.xml` + `menu/book_manga.xml`）：`FrameLayout` 浮层、`runMenuIn`/`runMenuOut` 命令式开合、内部 `TitleBar` 挂 supportActionBar options menu——上一批按 §7.16 的口径留下的三块之一，这一批整块换 Compose。适用于「浮层本身没有手势引擎、只是布局 + 动画 + 点击」的菜单类浮层；带手势 / 自绘引擎的正文区仍按 §7.16 留 View。

- **必须**：整块换掉前先清点菜单里的死项。旧 XML 里 `visible="false"` 且无代码改可见的项（本批 6 / 18）不搬——它们的真实入口早已搬到设置弹窗，原样照搬只会留一堆点不到的僵尸条目；顺带删掉更新死项标题的调用点（本批 `onMangaPreloadChanged` 只剩预加载器一行）。
- **必须**：`menu/*.xml` 删除前反查 `R.id.menu_*` 的代码消费方。同名 id 常在别的菜单文件里定义（本批换源 / 刷新 / 离线缓存三 id 在 `book_read.xml` 仍存在）；反过来，被其他页面引用的菜单文件不能删——`menu/book_read_source.xml` 定义着 `ReadMenuViewModel` / `ReadBookActivity` 引用的四个 `R.id`，删了会把别的页面打炸。2026-12-11 按此口径清掉 28 份里的 23 份；余下 `book_read` / `book_read_change_source` / `book_read_refresh` / `book_read_source` / `main_bnv` 五份不再 inflate 后，把 42 个 `R.id.menu_*` 迁进 `values/ids.xml`，文件和 id 注册表彻底解耦，五份一并删除——**菜单文件不再是 id 的唯一来源**，删之前把 id 搬进 `ids.xml` 即可。布局同理：`view_search.xml` / `view_tab_layout_min.xml` 唯一的产出是 `search_view` / `tab_layout` 两个 id，同样迁进 `ids.xml` 后删除。
- **必须**：分发改枚举，不再按 `R.id`。被删菜单独有的 id 随文件消失，`onOptionsItemSelected(item.itemId)` 那套 `when (R.id.xxx)` 整体换成动作集（`data class` 回调）+ 溢出项枚举；勾选态不再写 `MenuItem.isChecked`，镜像进 uiState（`AppConfig` 是普通单例，写它不触发重组，下拉菜单的勾选要即时刷新就必须走状态，收口成一个 `refreshProjection()`）。
- **必须**：命令式进出场动画换成 `Animatable` 进度统一驱动（顶栏向上滑出、底栏向下滑出，`graphicsLayer` 里读进度），墨水屏 `snap` 跳过动画；「是否留在组合」用独立的快照状态在收场动画播完时置 false——`Animatable.value` 不是快照状态，拿它当退出组合的判据不会触发重组，透明遮罩会留在组合里一直吃掉点击；收场播完的回调对应旧 `AnimationListener.onAnimationEnd`（本批：菜单键闩复位 + 收系统栏）。
- **必须**：透明点击遮罩别写成半透明 scrim。旧浮层的背景 View 是无色点击层（点一下收菜单、不压暗正文），照搬；只有阅读菜单那种明确要压暗的才用半透明黑。同理，浮层的 `showAsAction="always"` 图标画成顶栏 `ShIconButton`，其余项进「更多」的 `ShDropdownMenu`（勾选项用 `ShDropdownMenuCheckboxItem`）。
- **必须**：把被删 View 文件的逻辑搬进宿主时，用 `git show HEAD:<被删文件> | grep '^import'` 取旧 import 表，与宿主当前表 `comm -23` 求差集逐条确认。**扩展属性/函数不会随代码一起搬**：本批 `Book.isLocal` 只在 `MangaMenu.kt` 里 import，宿主旧表只有 `isImage` / `removeType`，照宿主旧表整理 import 就漏了三处 `Unresolved reference`。剔掉 View 专用项（`Binding`、动画、`SeekBar`、theme 扩展）后剩下的才是候选。编译报小写开头的 `Unresolved reference` 时先当扩展查，别当成员方法。
- **顺手**：`ShChip(fillHeight = true)` 放进无约束高度的 `Row` 会把行撑满，套 `height(IntrinsicSize.Min)` 收窄（阅读页菜单与漫画菜单两犯）。

### 7.25 壳收口：把 View 基类换成 Compose 基类（2026-11-15 第 55 批）

> 主界面 `MainActivity` 的页面早已是 `MainRoot` 一整棵组合，剩下的只是 `VMBaseActivity` / `BaseActivity` 外壳。这类「壳收口」不是页面迁移，难点全在**基类隐式能力**上：布局删掉后，那些由基类在 `onCreate` 里顺手做的事会一起消失。

- **必须**：换基类前把旧基类的能力列成清单逐条找落点。本批 `BaseActivity` 提供而 `BaseComposeActivity` 没有的有：壁纸管线、系统栏 / 多窗口重设、`attachBaseContext`（`AppContextWrapper.wrap`）、options menu tint、`dispatchTouchEvent` 的 `IllegalArgumentException` 兜底、`finish()` 收软键盘、默认返回键回调。Compose 侧已由 `setLegadoContent` 的 `ComposeGlobalUiController` 接管朗读迷你栏与调试浮球生命周期，这部分不用补；其余要么抽共用真源，要么在页面里补回。
- **必须**：壁纸这类带缓存 / 签名 / 占位 / 异步解码的管线抽成两个基类共用的单一真源，别在 Compose 基类里复制一份简化版。本批是 `ActivityBackgroundPipeline` + `applyDecorBackground`，`BaseActivity` 与 `BaseComposeActivity` 各持委托，对外保持 `upBackgroundImage` / `onBackgroundDrawableLoaded` / `drawWallpaperOnDecorView` 三个同名钩子，子类（`WelcomeActivity`、主界面）的覆写链才不会断。
- **必须**：给 Compose 基类加「页面自绘壁纸」开关时默认值必须是 false。本批 `selfManagedBackground`（默认 false）+ `setLegadoContent(renderBackground = true)`：只有主界面开启，其余 50 多批页面仍走原有一次性解码路径。直接把新管线设为全局默认，等于一次性改变所有 Compose 页的壁纸行为。
- **必须**：`renderBackground = false` 时根**仍要包 `LegadoTheme`**（只跳过 `LegadoBackgroundBox` 与解码），且窗口层由 `applyDecorBackground` 钉死不透明实色——`decorView.background` 置 null 会在局部重绘时残留上一帧。页面自己那层壁纸要挂在同一棵 composition 里，Haze 之类的采样才不会漏。加载回调必须在 `setContent` 之前同步跑一次，缓存命中时首帧才有图、不闪纯色。
- **必须**：`@Composable override fun ComposeContent()` 的注解不能漏（K2 会报成 `Conflicting overloads`）；原本放在 `initView()` 里的副作用（如 `refreshBottomNavigationConfig(force = true)`）要移到 `onActivityCreated()`，不能留在组合体里。按 id 取 View 用的 `binding.xxx.postDelayed` 换成 `window.decorView.postDelayed`。
- **顺手**：`attachBaseContext` 这类会影响所有页面的全局行为，只在该页覆写补回、不要顺手加进 `BaseComposeActivity`——已迁的 50 多页一直没这一层包装，补到基类是一次无必要的全局变更。manifest 声明了 `android:configChanges` 的页（主界面含 `orientation|uiMode`）不会因横竖屏 / 日夜重建，必须在 `onConfigurationChanged` 里重设系统栏。

### 7.26 最后一页：基类能力差与长命 View 树（2026-11-15 第 56 批）

> 阅读页族（`ReadBookActivity` + `BaseReadBookActivity`）从 `VMBaseActivity` 换 `BaseComposeActivity`，布局 `activity_book_read.xml` 删除、九块长命 View 手工搭树。§7.25 讲的是「页面早已是组合、只换壳」，本批是「页面主体本来全是 View、换壳的同时还要把旧基类的隐式能力补齐」，是两批合起来才完整的收口口径。

- **必须**：换基类前列一张旧基类能力清单，重点不是 `binding`，而是那些靠 `override` 挂上去的接口型钩子。本批 `BaseActivity` 独有而 `BaseComposeActivity` 没有的：朗读迷你栏 `ReadAloudMiniBarHost` 的 5 个钩子、`refresh/hideReadAloudMiniBar()`、`isInMultiWindow`、`upNavigationBarColor()` 的回调链、`finish()` 收键盘、`onCompat*OptionsMenu` 转发层。漏一条就是静默回归（例：阅读页迷你栏底距 124dp 与点击行为会退回默认的 76dp 与跳阅读页）。
- **必须**：补这些钩子用「基类加同名 `open` 方法 + 全局 UI 控制器转发」，不要在页面里自建第二套控制器。本批 `ComposeGlobalUiController` 暴露 `refreshMiniBar()` / `hideMiniBar()` 并注册进 `BaseComposeActivity`，`ComposeReadAloudMiniBarHost` 改为向宿主查询钩子；默认实现抽成一份共享扩展，子类覆写后调 `super` 与非覆写走同一段逻辑。
- **必须**：给基类加的开关默认值要让**其它已迁页面零变化**。本批 `renderPageBackground`（默认 true）与第 55 批的 `selfManagedBackground`（默认 false）是两个独立开关：前者「页面根本不需要背景层」，后者「壁纸由页面自己画进同一棵组合」；主界面与阅读页各开一个，其余 50 多批仍走原路径。
- **必须**：手工建 View 树时先落主题再 new View。旧版由 `LayoutInflater` 在 `setContentView()` 里 inflate，那时 `initTheme()` 已跑过；手工构造若排在 `super.onCreate()` 之前（为了让 `observeLiveBus()` / `onActivityCreated()` 能读到字段），必须先显式 `initLegadoComposeTheme()`，否则构造期读 `bottomBackground` 一类主题属性会拿到 manifest 默认主题。子 View 顺序照旧布局，它同时是绘制顺序与命中顺序。
- **必须**：随 XML 一起消失的 `@+id` 若用于事件比较，改成引用比较，别为了保 id 新建 `ids.xml`。本批两个选区手柄的 `v.id == R.id.cursor_left` / `when (v.id)` 改成 `v === cursorLeft` / `when (v)`；删前仍要反查全仓 `R.id.<id>` 零引用。
- **必须**：原本挂在布局里的 `ComposeView` 不要顺手合并进根 composition。Popup 依赖宿主 ComposeView 的 composition，且这些 ComposeView 常被 `visible()` / `invisible()` 命令式控制；合并后显隐语义与 Dialog 独立窗口层级都要重做。先只换外壳，合并单列后续批次。
- **顺手**：只有 `(Context, AttributeSet)` 且 attrs 非空的自定义 View，手工 new 无从传参；改成 `@JvmOverloads constructor(context: Context, attrs: AttributeSet? = null)`（先确认类体没用 attrs，`FrameLayout(context, attrs)` 接受可空）。`@Composable override fun ComposeContent()` 的注解别漏（§7.23 / 第 52 批同款）。

### 7.27 实机回归：可滚动组件的无限高度约束（2026-11-15 第 56 批回归）

> 编译通过不等于页面能打开。Compose 在测量期就禁止「可纵向滚动的组件」拿到无限高度，而 View 时代 `ScrollView` 里塞一个自带滚动的编辑框是能跑的；这类组合会一直静默留到真机才炸。

- **必须**：`Column(Modifier.verticalScroll())` 与 `ShSheet` / `ShDrawer` 的 content 都以无限高度测下层内容，凡是**自身带滚动**的组件（`ShCodeInput` 的 `BasicTextField`、`LazyColumn`、`ShScrollArea`）都要先夹出有界上限，用 `Modifier.heightIn(max = …)`；上层是 `weight(1f)` / `fillMaxSize()` / `ShDialog` 的 `heightIn(max)` 这类有界约束时不用处理。项目里已有同款做法：`ReadWebSearchPanel` 的拖拽排序 `LazyColumn` 用 `heightIn(max = 320.dp)`，`BaseContentSearchDialog` 的详情文本用 `heightIn(max = 420.dp)` 配 `verticalScroll`。
- **必须**：定位这类崩溃靠堆栈里的**两个 `ScrollNode`**：`ScrollNode.measure-447` 抛错的是内层滚动，`ScrollNode.measure-457` 是外层滚动；夹在中间的 `SizeNode` / `PaddingNode` / `BoxMeasurePolicy` 能反推出具体是哪个组件。修的是**内层组件的调用点**，不是把外层滚动删掉（删了小屏键盘弹出就够不到下面的输入框）。
- **必须**：一处踩到就全仓扫同型调用点。本次从 TXT 目录规则编辑弹窗的 `ShCodeInput` 出发，扫出词典规则编辑弹窗、封面 HTML 代码页两处同款，一并加 `heightIn(max = 200.dp)`；`CodeInputDialog`（`ShDialog` 有界）与 `BaseContentEditDialog`（`Box(weight(1f))` + `fillMaxSize()`）不受影响。
- **顺手**：把约束写进共享组件 KDoc 做防呆，别在组件里硬改尺寸。`ShCodeInput` 两个重载共用 `ShCodeInputContent`，把 `heightIn(min)` 换成固定高度会破坏 `minHeight = 0` + `fillMaxSize()` 的全屏编辑器调用方。

### 7.28 实机回归第二轮：浮层底色、滚动条、圆角窗口（2026-11-15 第 56 批回归）

> 编译通过后真机一眼能看出的三类问题：面板该透的没透、滚动条压在控件上、圆角外一圈方底。三者都跟「窗口 / 视口 / 容器」的层级有关，改组件不如改调用点。

- **必须**：只有**独立弹窗面板**可以半透明，且底色要从主题槽位派生。点击区域设置盖在正文上又不压暗，用 `ReadConfigDialogSurface(panelAlpha = …)` 从 `tokens.dialog` 派生，格子同档、文字与描边保持实色；默认值 1f 保证其余阅读配置弹窗不变。阅读菜单底栏维持实底口径，不要顺手给它也降 alpha；`shFloatingBackdropColor` 的降幅只在 cross-window blur 真的生效时才叠加。Composable 体里仍禁写 `Color(0xFF…)`。
- **必须**：`ShScrollArea` 放进 `ShDialog` 时，只要内容最右是控件（按钮、数值、输入框），就给 `contentPadding = PaddingValues(end = AppSpacing.sm)`。拖柄覆在内容之上、只贴容器右缘 3dp，不留空隙会压在控件上，看起来像滚动条跑进了内容里。内边距一律只走 `contentPadding`：加到 `modifier` 上会连滚动条一起缩进、与内容卡片描边并排（§7.16 同款）。
- **必须**：自画圆角的面板弹窗在 `onStart` 里 `super.onStart()` 之后调 `BaseComposeDialogFragment.clearWindowBackdrop()`，再 `setLayout`。`BaseDialogFragment.onViewCreated` 给根视图刷不透明主题底、窗口还有默认方形背景，只清一个就留直角。四个分组管理弹窗此前只写了 `setLayout`，是这轮方角的来源；helper 已带墨水屏判断，不会把 `bg_eink_border_*` 描边一起抹掉。已有成套窗口设置的（`setupReadConfigWindow` / `setupFragmentDialogWindow`）不要重复调。
- **顺手**：盘点同类问题按「面板是谁画的」反查，别按类名 grep。`GroupSelectDialog` 与高亮规则分组管理走 `setupFragmentDialogWindow`（已透明），四个 `GroupManageDialog` 走裸 `setLayout`（漏清），`GroupEditDialog` 原本自己写了两行（口径分散）——三者外观相同，修法必须分开看。
- **核查口径**：问「是不是自写边距」要分清「自写」与「写死」。`ReadStylePanel` / `BubbleManageScreen` 都是各块自己写 `Modifier.padding`，但值全走 `AppSpacing`；`ShSheet` 不提供页面级 `contentPadding`，所以自写是必要的。当时 `ReadStylePanel` 的 `ToolButtonPaddingH = 6.dp` 是旧 XML 保留值、不在 4dp 栅格上；**该例外已在第 56 批重设计里删除，现在全页统一 `AppSpacing.lg`（见 §7.30）**，本条不再作为现行口径引用。
- **上游合并注记**：`upstream/main` 的 `7d6dfa812` 删除旧 View 版 `BubbleManageActivity.kt` 时把「强制使用软件气泡」开关一并删了，新 Compose 气泡页没加回来；当前上游只剩 pref 定义、渲染读取与文案，无 UI 写入点。本地 `ForceSoftwareCard` 是独有补充，合并时按「同名不同实现保本地」处理，别跟着上游删。

### 7.29 实机回归第三轮：半透明整窗浮层必须独占窗口（2026-11-15 第 56 批回归）

> 面板改成半透明之后才暴露的问题：透出来的不是书页，是上一个设置弹窗。透明度和窗口层级是两件事，改 `panelAlpha` 时不能只盯着颜色。

- **必须**：`dimBehind = false` + `panelAlpha < 1f` 的整屏浮层，下层只允许是正文 / 阅读菜单，**不能是另一个弹窗窗口**。打开前先把来源弹窗 `dismissAllowingStateLoss()`，再 `showDialogFragment`；顺序与 `ReadStyleDialog.openTipConfig()` → `TipConfigDialog` 一致。反过来，小弹窗（取值、数值选择）与子 Fragment 本来就该叠在来源面板上，不要一刀切全改成互斥。
- **必须**：互斥串联要补回弹，否则关掉子页直接掉回阅读页、用户丢失上下文。来源标记走 `arguments`（如 `ARG_RETURN_TO_MORE_CONFIG`），在子页 `onDismiss` 里调宿主的 `showXxx()`；宿主方法由 `private` 放开即可，别为此新建回调接口。首次启动引导 / 其它入口用默认 `false` 区分，别无条件回弹。
- **必须**：`onDismiss` 里提交 Fragment 事务要判 `!isFinishing && !isDestroyed && !supportFragmentManager.isStateSaved`。`DialogFragment.show()` 内部走 `commit()` 而非 `commitAllowingStateLoss()`，息屏 / 旋转引发的被动关闭会抛 `IllegalStateException`。`TipConfigDialog.onDismiss` 是同款回弹但没加这个判断，后续合并别把新写法覆盖掉。
- **顺手**：`bottomDialog` 计数在互斥串联时会短暂 1 → 0 → 1，同帧触发一次 `onMenuHide()` + `onMenuShow()`，与既有「信息」页行为一致，不要为此在跳转处手动加减计数；计数责任仍归各自弹窗的 `onCreateView` / `onDismiss`。
- **核查口径**：旧 View 版即便同样叠层也看不出来，是因为整窗铺了 `R.color.translucent` 实底遮罩。判断「上游是不是也这样」要连窗口底色一起看，只对比跳转代码会得出错误结论。

### 7.30 阅读界面设置重设计：分组、栅格与触控目标（2026-11-15 第 56 批）

> 面板本身不压暗正文（`scrimColor = null`），改字号要当场看见重排。所以这类界面的重设计目标不是「加东西」，而是在**几乎不增加高度**的前提下重建视觉层级。

- **必须**：用「分组头」承载信息架构，不用弱化色小标题。分组头 = 3dp 强调色短竖条 + `foreground`/SemiBold 小标题 + 可选右侧主操作；标题 `weight(1f)` + 单行省略，长文案不会把右侧控件挤出屏幕。旧版 12sp `mutedForeground` 与滑条标签几乎同级，七块平铺时看不出归属。
- **必须**：浮于正文的控件底色用 `lerp(tokens.background, tokens.foreground, 0.1f)` **实底**，与阅读菜单 `MenuFab` 同源。**不要用 `tokens.muted`**：`copyForReadMenu` 只覆盖 background/foreground/card/border/divider/dialog/popover 等槽位，muted 仍是应用主题值，自定义阅读背景下会跳色；也不要用带 alpha 的颜色，浮在正文上会显得没填色。描边仍走 `tokens.border`。
- **必须**：高频操作的最小高度 40dp。`StyleToolButton` 原来只有约 24dp（6dp/4dp 内边距 + 14sp 文字），`ShTabs` 默认约 36dp；两者统一传 `heightIn(min = 40.dp)` / `height = 40.dp`。`DetailSlider` 的 32dp 是行内连续滑条的既有特例，别顺手抬到 48dp（会让面板凭空高一截）。
- **必须**：选中态给两条通道。样式缩略图原来只靠 1dp 描边，背景图颜色接近描边时看不出来；改成 2dp `primary` 环 + `onPrimary` 勾选徽标（`LucideIcons.Check`，徽标底 `primary`）。文字与描边保持实色，别用 alpha 表达选中。
- **必须**：水平边距统一页面级 `AppSpacing.lg`（16dp）。原先工具行 16dp、滑条 16dp、缩略图条 12dp、工具按钮内边距 6dp 四套口径并存；6dp 是旧 XML 残留，重设计时一并删除，全页回到 4dp 栅格。
- **顺手**：省高度的三个手法 —— 分组头取代原小节标题（不新增净高度）、共用布局开关并入背景分组头（省掉独占一行）、不加独立标题行（`ShSheet(title = null)` 保持，省 56dp）。新增的 40dp 触控尺寸基本被抵消，正文可见区域不明显变小。
- **有意的行为差异**：① 共用开关原为「整行可点」，并入分组头后可点范围收到「文案 + 开关」这一组，开关自身仍吞点击不双触发；② 六个工具按钮保持 `Arrangement.SpaceBetween` 按内容宽分布，等权等宽会把「中/粗/细」「简/繁」这类四字标签裁掉；③ 分组标题复用既有 `R.string.text` / `page_anim` / `text_bg_style`，**没有新增 string 资源**，长按自定义提示仍由 `text_bg_style` 原文承载。

### 7.31 长设置列表的分组口径与「参考某页」的歧义（2026-11-15）

- **必须**：超过一屏的设置项按「做什么」切成若干 `ConfigSection`，每组给 `titleRes`；`titleRes = null` 只留给确实只有一屏、或组名会和行名重复的场景（「我的」页末组）。一张卡片塞 35 行会让分隔线读成一堵墙，组间 `panelSpacing` 留白才是可用的层级。
- **必须**：分组标题走标准 `ShSettingsSectionTitle`，行首图标走 `ConfigRow.icon`（`leadingIcon` → `ShSettingsRow`，tint 默认 `mutedForeground`）。**不要为了某一页给共享的 `ConfigSettingsScreen` 加自定义 header 槽位**：8 个调用方会一起背上这个参数，而 `ConfigRow.icon` 本来就能表达「我的」页那套样式。
- **必须**：重排只能改 UI 顺序，不能改分发依据。`ConfigSettingsScreen` 的 `items(key = { section.rows.first().key })` 要求每组首行 key 唯一；点击与副作用走 `when (key)`，与位置无关。改完用 `git show HEAD:` 取旧 key 集合做差集，确认零丢失。
- **顺手**：图标按语义可复用（同组两个开关共用一枚没问题），但要从 `compose.icons.lucideicons.*` 里挑项目已验证的名字；`LucideIcons.X` 需要逐个 import 对应图标类，缺一个就是 Unresolved。新增组名只补 `values/` 与 `values-zh/` 两处。
- **不要**：Compose 里别写「只吃 `@DrawableRes` 的图标参数」。`TopBarDrawableButton` / `ControlDrawableButton` 这类旧辅助 composable 一旦存在，调用点就只能塞 `painterResource(ic_*)`，Lucide 迁移会卡在这里（播放页、朗读页各残留一批）。图标参数一律 `ImageVector`，着色与尺寸交给 `ShIcon`。**例外**：通知 `setSmallIcon`、`Spannable` 的 `ImageSpan`、View 布局里的 `@drawable/` 走的是非 Compose 通道，不受此限。
- **口径澄清**：「组名参考某页」要先问清是**文案**还是**样式**。「我的」页的组名是 `my_section_*`（内容与规则 / 外观与主题 / 数据 / 服务与系统），而它的样式是「标准小标题 + 每行行首 Lucide 图标」；两者不是一回事，猜错会白改一批资源与共享组件。

### 7.32 列表分隔线的缩进必须跟着条目内边距（2026-11-15）

- **必须**：`ShSeparator(insetStart = …)` 的值取自**同一行组件自身的水平内边距**，不要凭页面级习惯填 `AppSpacing.lg`。设置行读 `cardPaddingX`（并叠加图标宽 + 图标间距以对齐文字列）；普通列表行没有这层结构，直接同行内边距即可。`ChapterListPane` 是 `md`(12dp)、`BookmarkPane` 复用 `BookmarkItem` 是 `sm`(8dp)，原先两处都写 16dp，线与文字错开 4dp / 8dp。
- **必须**：行首图标为条件显示（gone 不占位、文字起点逐行可变）时，分隔线缩进**保持常量**，与行容器左缘对齐。逐行算「文字列起点」会让线长短参差；把缩进落在某个图标宽度中间（如箭头 12–32dp 里取 16dp）最糟，看起来像线从图形里长出来。
- **例外**：整栏分界（底栏顶部、顶栏底部）仍用零缩进的 `ShSeparator()`，它分隔的是两个区域而不是相邻条目，别跟着加 inset。
- **口径**：旧 View 版 `VerticalDivider` + `ic_divider` 是零缩进通栏线；迁移到 Compose 后按本项目 inset 口径统一，但**不要照抄旧版通栏**，也不要「凭空加缩进却不对齐任何元素」。

### 7.33 顶栏下的分段选项卡上下间距要对称（2026-11-15）

- **必须**：`ShTopBar` 自带 `showDivider = true` 的底部分割线，紧跟其后的 `ShTabs` **既不能只给水平 padding，也不能只给 top**。写 `padding(horizontal = …, vertical = …)`，`vertical` 取 `AppDimens.manageTabTopPadding`(10dp) 或 `AppSpacing.sm`(8dp)。`top = 0` 让轨道贴线；只给 `top` 则变成上宽下窄，轨道下沿直接压到列表边界（编辑配色页首版返修就是这个）。带 `ShTopBar` 的三页（存储 / 下载 / 编辑配色）统一取 10dp，书源 API / RSS 收藏页取 `AppSpacing.sm`(8dp)。
- **必须**：Tab 的 `bottom` 与紧随列表的 `contentPadding(top)` **二选一**。两者都给会把同一条区段间隔叠成 10 + 8 + 8dp；`ThemeTokensEditScreen` 把列表 `top` 归 0，只留 `bottom = AppSpacing.xl` 给末组卡片，输入框自身的 `vertical = sm` 属控件内边距、不参与这层计算。书源 API / RSS 收藏页的 `padding(horizontal, vertical = sm)` 是同款上下对称口径。三页都把列表 `top` 归 0；存储 / 下载两页原本的 `top = AppDimens.cardSpacing`(12dp) 必须删掉，否则叠成 10+12dp。
- **必须**：`padding(start, top, end)` 的单侧 `top` 写法已全部退场，三页统一上下对称。存储 / 下载两页的 Tab 下方其实也没有替它留白的固定区块：下载页 Tab 挂在 `AppScaffold.topBar`、下面直接是任务列表；存储页 Tab 在内容 `Column` 里、下面是列表或 `AppSearchBar`。别再以「下方有固定区块自带间距」为由退回单侧写法。
- **必须**：水平缩进跟**本页**内容走，不跟同级页走。`ThemeTokensEditScreen` 的主题名输入框、分组卡片、底部分组导航都是 `AppSpacing.md`(12dp)，Tab 就保持 12dp；其它页用 `AppDimens.screenPadding`(16dp) 是那些页自己的一套，跨页抄一个值会让本页唯一一个元素错位。
- **顺手**：改间距只动调用点的 `modifier`，别改 `ShTabs` 组件默认值——它有 10 多个调用方，弹窗里的 Tab 本来就贴着标题，统一加 top 会撑高所有弹层。
- **核查口径**：判断「位置不对」先量**上下两侧**的间距与页面内其它元素的对齐轴，再决定放错的是哪一层；只量一侧容易修出另一种不对称。`ShTabs` 钉在内容区上方不随列表滚动是对的，`ShInput`（主题名）随内容滚动也是该页的既定设计，别为了「对齐」把它挪上去。

### 7.34 固定底栏的导航条避让与 mipmap 静态图（2026-11-15）

- **必须**：独立 `BaseComposeActivity` 且**没走** `ConfigPageScaffold` 的页面，固定底栏要自己补 `navigationBarsPadding()`。宿主 `setLegadoContent` 无条件 edge-to-edge，只写 `padding(vertical = sm)` 会让底栏落在三键导航栏下面（编辑配色页的 `GroupJumpBar`）。走了脚手架的页面**不要再补**：`ConfigPageScaffold` 的内容 Box 已统一避让，重复加会叠双份留白；滚动列表用 `contentPadding` 补 `navigationBarBottomInset` 是另一条口径，别和固定底栏混用。
- **必须**：静态图取 mipmap / 自适应图标时不要用 `painterResource`，它只解 vector 与位图，Android 8.0 以上的 `<adaptive-icon>` XML 解不了。与设置页 `LauncherIconPreview` 同链路：`ContextCompat.getDrawable` 取 Drawable 再交给 `AppDrawablePainter`；页面里直接写 `AppImage(model = null, placeholderRes = …)` 即可，尺寸、圆角、缩放与网络图格子共用一套参数。
- **口径**：「默认 app 图标」指 `@mipmap/ic_launcher`（`R.array/icons` 首档），**不是** `R.drawable.image_rss`（订阅源兜底图），也**不跟随**用户选中的 `launcherN`。用户说「默认图标」时先分清是应用图标、条目兜底图还是恢复默认值，别按页面上下文猜。
- **顺手**：换图标只动入口格子的图标插槽，网格单元的尺寸与排版参数不动；旧图若还有 `lint-baseline.xml` 条目，先保留不删，清理单独一轮做。

### 7.35 分组导航的「组下标」不等于「列表项索引」（2026-11-15）

- **必须**：`LazyColumn` 里分组卡片前面还有头部项（主题名输入框等）时，`animateScrollToItem` 的索引要加头部项数：`groupIndex + HEADER_ITEM_COUNT`。把偏移提成常量并在 KDoc 写明「头部项增减要同步改」，别把 `forEachIndexed` 的下标直接丢给列表状态。编辑配色页 10 组 / 11 项，少算一位时第一颗胶囊滚回输入框、最后一组永远够不到，且**不会越界也不崩**，很容易被当成「动画不准」。
- **必须**：胶囊组件的 `onJump` 形参名与 KDoc 写明传的是**组下标**还是**列表项索引**。换算责任放在知道列表结构的一侧（Screen），不要塞进可复用组件；组件只管按顺序摆胶囊。
- **排查口径**：这类「跳错」先列一张「列表项索引 ↔ 数据下标」对照表，逐个数清 `items` / `itemsIndexed` 的嵌套顺序与头部项数。`key` 互异（本页 10 个 `titleRes` 各不重复）只保证不崩，不代表索引对齐。
- **顺手**：`animateScrollToItem` 受最大滚动量限制，最后一组未必能顶到视口顶端；底部 `contentPadding` 不足是另一回事，先修索引再谈留白，别用加大 padding 掩盖偏移错误。

### 7.36 可竖滚抽屉统一「最高 60% 屏高」（2026-11-15）

> **当前值（2026-12-16 起）**：全局上限已由 `0.6f` 放宽为 `AppDimens.PANEL_MAX_HEIGHT_FRACTION = 0.8f`（80% 屏高）。本节记录的 60% 是 2026-11-15 的历史设定；机制（上限非固定高度、两类宿主 clamp、按内容收缩组件不全局 clamp）全部不变，只有数值更新。详见 §7.42。

- **唯一真源** `AppDimens.PANEL_MAX_HEIGHT_FRACTION = 0.8f`（2026-12-16 由 0.6f 放宽）。三类宿主各自 clamp，调用点写的 `heightFraction` / `maxHeightFraction` / 自算 `contentHeight` 只表示期望值，不再是最终尺寸：
  - `ShDrawer` 纵向分支：**这条全局 60% 已按 §7.39 撤销**。现在默认 `maxHeightFraction = 1f`，上限只有「窗口高 − 状态栏」；内容超出一屏的调用点才显式传 0.6f。侧边方向（`horizontal`）保持满高，不套这条。
  - `FragmentDialogSurface(bottomAligned = true)`：modifier 链末尾补 `heightIn(max = 屏高 × 0.6)`，是调用方所有高度参数之后的最后一道上限；居中弹窗不受影响。
  - `setupReadConfigWindow`：非居中、非 `allowFullHeight` 时 `heightFraction.coerceAtMost(0.6f)`。窗口定到 60% 后，贴底的面板在其中按内容收缩，内容超高由面板内滚动承担。
- **上限不等于固定高度**：纯 `verticalScroll` 的 `ShSheet`（排序方式两行那种）内容少时照样收缩，别改成 `.height(60%)` 撑出大片空白。但内容含 `LazyColumn` / `weight(1f)` 的面板必须拿到确定高度，否则无限高测量会崩；这类保留 `heightFraction` 固定值或 `Column.height`，由宿主把它压到 60%。
- **必须**：60% 是**面板总高**，不是内容区高度。外壳还有 `contentPadding` 与标题行时，别把 60% 全算给内容区：`MoreConfigDialog` 原先 `Column.height(屏高 × 0.6)` + 外壳 16dp + 标题行会超出上限被裁。正确写法是外壳 `heightFraction = AppDimens.PANEL_MAX_HEIGHT_FRACTION` + 内容 `Modifier.weight(1f)`，让标题与内边距都从这 60% 里扣。
- **豁免**：`ClickActionConfigDialog` 是整屏半透明点击区域设置，传 `allowFullHeight = true` 保留 `1f`；`centered = true` 的居中形态不是抽屉，不受上限约束；`ChangeBookSourceDialog` 之类的全屏页走 `FragmentDialogSurface` 非贴底分支，也不受影响。
- **调用点字面值同步**：贴底类里原先 0.8 / 0.85 / 0.9 的一律改成 `0.6f`，避免代码里写着的数字与实际生效值不符（背景文字、HTTP TTS、漫画页脚、高亮规则配置 / 编辑 / 预设 / 分组管理、首页模块管理）；低于 0.6 的 5 处紧凑面板保持原值，判据见 §7.38（只有内容超出一屏、需要翻页的才改）。另外**调用点自写的第二道 `heightIn` 也不在此列**——底栏外观页原来的 0.55f 会与共享 clamp 叠加取更严值，已删除（§7.37）。
- **未纳入**：居中对话框的 `maxHeightFraction = 0.85 / 0.9 / 0.92`（朗读设置、边距配置、代码编辑器、书源换源等）不属于贴底抽屉，保持原值；侧边抽屉同理。

### 7.37 弹窗里的分组卡片不要叠两层水平留白（2026-11-15）

- **必须**：`FragmentDialogSurface` 默认 `contentPadding` 四周 16dp，`ConfigSettingsScreen`
  的分组卡片又自带 `panelHorizontalPadding`(12dp)。整页列表（含「我的」页）只有后者，
  弹窗套上外壳就变成 28dp，卡片比标题窄一圈。判据是「数一数有几层水平 padding」，
  不要只盯某一层的数值。
- **修法**：把两层合并成一层——外壳 `contentPadding` 的水平项改成
  `AppDimens.panelHorizontalPadding`，卡片用 `sectionCardHorizontalPadding = 0.dp`
  关掉自己的缩进。标题行（`ShDialogTitle`）自身没有水平内边距、全靠外壳定位，
  所以**不能**反过来把外壳水平归 0，否则标题贴到面板圆角。结果是标题与卡片左边缘
  同在 12dp 起笔，与「我的」页一致。
- **必须**：给共享组件加这类参数要放在**参数列表末尾并带默认值**；原有调用点全用具名
  参数，行为零变化。`MoreConfigDialog` / `ReadAloudConfigDialog` 是仅有的两个
  「外壳 + 设置列表」组合，另外 7 个整页 Screen 不受影响。别改 `ShDialogTitle` 或
  `FragmentDialogSurface` 的默认值去凑，那会波及所有弹窗。
- **口径**：垂直内边距本轮不动（外壳 16dp 与列表 `contentPadding` 仍各自承担区段间隔），
  只收左右；`ShSettingsRow` 的分隔线 inset 按卡片宽度算，卡片变宽不需要另调。

### 7.38 60% 只给「内容超出一屏、需要翻页」的面板（2026-11-15，最终口径）

- **必须**：判据是**内容量是否超出面板、需要滚动**，不是「有没有 `ShScrollArea`」，
  也不是「现有数值大于还是小于 0.6」。`ReadConfigDialogSurface` 的滚动容器是统一骨架，
  每个配置弹窗都挂；只写 0.35 / 0.4 / 0.5 / 0.55 的紧凑面板（自动阅读、下划线宽度、
  漫画色彩滤镜 / 快捷设置 / 墨水屏）内容能一屏显示完，保持原值，撑到 60% 只会留空白。
  §7.36 首版「按数值区间豁免」、本节首版「可滚即算、全改 0.6」都是一刀切，已撤销。
- **必须**：固定窗口类靠 clamp（`FragmentDialogSurface(bottomAligned)` 的
  `heightIn(max = 60%)`、`setupReadConfigWindow` 的 `coerceAtMost(0.6f)`，对 <0.6
  的窗口不生效）；**按内容收缩的 `ShSheet` 不能全局 clamp**，见 §7.39。一刀切会把
  「内容介于 60%~100% 屏、改前能完整显示」的面板压成需要翻页。
- **必须**：区分「面板高度」与「内容项高度」。`ReadWebSearchPanel` 里
  `LazyColumn.heightIn(max = 320.dp)` 是拖拽排序列表的自有上限，
  抽屉面板本身走 `ShDrawer` 的整屏上限，不要当成第二份面板高度去改。
- **口径**：居中对话框（`maxHeightFraction` / `heightDp` / `centered = true`）、
  侧边抽屉、整屏豁免项不属于「贴底可翻页抽屉」，不套 60%。原先 0.8 / 0.85 / 0.9
  的 9 处按「原值大于 0.6」改成 `0.6f`，是否严格符合本判据需逐页核算：HTTP TTS 编辑
  （9 个字段）、漫画页脚设置（4 组 11 行）、高亮规则编辑（十余个输入框）明显超屏；
  背景文字配置主态（7 行）与几个 `LazyColumn` 列表页在数据少时可能不需要翻页。
  别再用数值区间一刀切。

### 7.39 `ShSheet` 的 60% 由调用点按需声明，组件不全局 clamp（2026-11-15）

- **必须**：`ShSheet` / `ShDrawer` 按内容收缩，默认 `maxHeightFraction = 1f`
  （上限只有「窗口高 − 状态栏」）。只有内容确实超出一屏、需要翻页的面板才传
  `AppDimens.PANEL_MAX_HEIGHT_FRACTION`。全局 clamp 会把「内容介于 60%~100% 屏、
  改前能完整显示」的面板压成滚动列表——阅读菜单「界面」页 `ReadStylePanel`
  （文字 / 翻页动画 / 背景三组）就是实例，用户明确要求改回去。
- **必须**：新增这类参数只能插在 `content` **前面**。所有调用点都用具名参数 + 尾随
  lambda，插到 `content` 后面会连锁报「No value passed for parameter 'content'」。
- **必须**：别在调用点自写 `Modifier.heightIn(max = …)` 代替该参数——它会与组件内
  上限叠加取更严值（底栏外观页原 0.55f 的坑）。确实需要翻页的
  `NavBarAppearanceSheet`（7 张卡）走参数传 0.6f。
- **口径**：固定窗口类（`setupReadConfigWindow` / `FragmentDialogSurface(bottomAligned)`）
  仍保留 clamp，两类宿主测量语义不同，别共用一条全局规则；`MoreConfigDialog`
  显式写 0.6f，不受本条影响。

### 7.40 未使用资源的清理次序与判定口径（2026-12-11）

> 基线里被承认的 1091 条未使用资源，按「删了只可能编译报错、不会改变运行行为」的次序清：
> menu / anim / animator / array / layout → dimen（连带零引用样式）→ drawable → color。前四类
> 已归零，color 清完只剩 string（553 条，多为已删 View 页的标题与提示语）。

- **必须**：判定**以 lint 的 `UnusedResources` 名单为准**，自写脚本只做交叉验证。lint 是入口可达性分析，A 引用 B 但 A 不可达时两者都报未使用；若把「任何文件的提及」当种子做闭包，会把死资源的引用误当活引用（`ate_icon_*` 就是这样被算成存活的）。
- **必须**：删颜色前跑一次**别名链交叉验证**——遍历「存活颜色的定义体」看是否 `@color/` 引用待删颜色。`colors.xml` 的 `primary` / `primaryDark` / `accent` / `background*` 全是 `md_*` 的别名，删 `md_*` 时若只按名字核对会漏掉这层间接依赖（本次结果：0 条阻断）。
- **必须**：改 `values/colors.xml` 的条目要**同步删 `values-night/colors.xml` 的同名条目**，否则夜间变体残留孤儿定义，且夜间变体一旦只有单侧定义，`R.color.*` 在另一侧就取不到值。
- **必须**：`colors_material_design.xml` 不能整份删。26 / 277 条仍被 `MaterialValueHelper`（`md_light|dark_primary_text`、`md_*_secondary`、`md_*_disabled`）与别名链引用，只能按名剔除，并清理 Purple / Indigo / Cyan 这类全空的分组注释。
- **口径**：删资源的基线同步只做「按 message 精确摘块」，**禁止重新生成整份基线**（曾因提交前未复核 `git diff --stat`，把 IDE 侧 lint 的全量刷新一并提交，产生 1477 行 diff）。校验方式：结构化比对 HEAD 与当前，确认「消失条数 = 目标条数、新增 0、重复 0」。
- **口径**：名字提及检索的命中先一律当注释排除——`card_bg_water`「对齐 … 的固定半透明色」、`tv_text_summary`「旧 `app:tint="@color/…"`」、`video_ctrl_bar_bg`（`@drawable/` 名字空间下的同名 drawable）都是 KDoc / 另一名字空间，不是引用。

### 7.41 未使用字符串：基线可能过时，删前要双向核对（2026-12-11）

> 553 条 `R.string` 未使用条目清完后，`UnusedResources` 首次归零（基线 1984 → 893）。字符串是最后清的一类，
> 因为它同时受「两种引用语法 + 三个资源文件 + 中英对称」三重约束。

- **必须**：**基线是某个时间点的快照，会过时**。删除前必须反向扫一遍「代码里 `R.string.<name>` 的实际引用」，与名单求交——本次就撞到 `welcome`：上一批给 `WelcomeScreen` 补无障碍描述时新增了 `R.string.welcome` 引用，但基线没重跑，名单里仍留着它，按名单删会直接把 `contentDescription` 打炸。
- **必须**：两个引用语法都要扫。`@string/x`（XML）与 `R.string.x`（代码）是两条独立通道；只扫前者会漏掉全部 Kotlin 侧引用。另有一条容易忽略的：`arrays.xml` 的 `<item>@string/layout_list</item>`——数组引用字符串，删错会连带把设置页的选项列表打空。
- **必须**：三个文件同步处理。`values/strings.xml`、`values-zh/strings.xml`、`values/non_translat.xml`（`translatable="false"` 的专用文件，9 条里 5 条已废）。三者的唯一名集合（2798）不是简单相加，会出现「仅 values 有、zh 没有」的不对称条目——按名单逐文件删，只删命中的，不要按名字假定两侧都有一份。
- **口径**：按**元素**删，不按行删。有 4 条字符串的值里带换行（`<string>` 跨行），按行删会切坏 XML。正则用 `<string\s+name="X"[^>]*>.*?</string>[ \t]*\r?\n`，`re.S` 让 `.*?` 吃掉跨行部分。
- **口径**：删完顺手清「连续空行」与「孤立分组注释」，但分组标记先看语义再删——`<!-- source end -->` / `<!-- Smart Import -->` 是上游遗留的边界标记，即使组内已空也承担导航作用；只删真正误导的（如全空的 `<!-- Regex Test Dialog Colors -->`）。

### 7.42 全局抽屉上限由 60% 放宽到 80%（2026-12-16）

> 用户原话：「0.8f 就全局放宽，两份文档一起改」。此前底栏外观页因「只放宽本页」设了局部 `0.8f` 特例；本轮撤销特例，直接把全局真源抬到 80%。

- **改的是真源，不是逐页**：`AppDimens.PANEL_MAX_HEIGHT_FRACTION` 由 `0.6f` → `0.8f`。它已被 `FragmentDialogSurface(bottomAligned)` 的末尾 `heightIn`、`setupReadConfigWindow` 的 `coerceAtMost`、`MoreConfigDialog` 的 `heightFraction` 引用，改一处即全局跟随，无需逐调用点改字面值。
- **写死的 0.6f 期望值不动**：`setupReadConfigWindow(heightFraction = 0.6f)` 那批（背景文字、HTTP TTS、漫画页脚、高亮规则配置 / 编辑 / 预设 / 分组管理等）是调用点**期望值**，高于下限的会被新上限放行、不再被压到 60%；紧凑面板（0.35~0.55）本就低于上限，行为不变。居中对话框的 `maxHeightFraction` 不属贴底抽屉，也不受此值影响。判据仍按 §7.38，别借本轮把紧凑面板一刀切到 0.8f。
- **底栏外观页特例撤销**：`NavBarAppearanceSheet` 删去局部 `SheetMaxHeightFraction = 0.8f`，改回显式传 `AppDimens.PANEL_MAX_HEIGHT_FRACTION`（现 80%），恢复 `AppDimens` import、清掉「不走全局」的过时注释。内容区 `verticalScroll` 保留——M3 `ModalBottomSheet` 不自带滚动，翻页靠它。
- **注释同步**：把描述**全局上限**而非局部期望值的注释统一到 80%：`FragmentDialogSurface`（clamp 那道上限）、`ReadConfigDialogSurface`（`@param heightFraction` / `allowFullHeight` / 窗口 clamp）、`MoreConfigDialog`（外壳裁切临界）、`AppDimens` KDoc。`HighlightPresetRuleDialog` 的 `SheetHeightFraction = 0.6f` 是局部期望值，保留数值，只把「统一最高 60%」的措辞改成「期望高度 60%，上限见全局常量（现 80%）」以免误导。
- **校验**：12 处替换全部命中一次、括号配平、`SheetMaxHeightFraction` 与局部常量零残留、`AppDimens` import 已恢复。未编译，交用户 `assembleDebug` 验证。

### 7.43 数量角标（Badge）：不截断、不被挤压（2026-12-22）

> 背景：Material3 的 `Badge` 只有 content-lambda 重载 `Badge(modifier, containerColor, contentColor, content)`，**没有** `count` / `maxCount` 参数、不内置 "99+" 截断——放进去几位数就显示几位数。角标"显示不全"的根因从来不是截断，而是**布局挤压**：TabRow / Row 在空间不足时压缩子项，把 Badge 挤窄（上游下载管理 tab 已踩过）。

- **禁止**自行给角标数字加截断（"超过 99 显示 99+"）：Badge 不截断，人为截断丢信息，角标数字应是真实数量。
- **必须** `count <= 0` 时不显示角标，不要显示 "0"。
- **字体**用 `labelSmall` 档位（§7.4），**颜色**走 `MaterialTheme.colorScheme`（§7.1）；纯数字直接 `count.toString()`，不走 `stringResource`（§7.5 针对需翻译的文案）。
- **布局（强制）**：角标处于 Tab / 列表项等等宽或空间受限容器时——
  - 标签 `Text` 必须 `Modifier.weight(1f)` + `maxLines = 1` + `overflow = TextOverflow.Ellipsis`；
  - `Badge` 不加 `weight`，按内容自然宽度测量；
  - 空间不足时先省略标签文字，角标数字始终完整。
- **原理**：TabRow 用统一 tab 宽度（有限约束）重新测量每个 tab，`text` slot 里的 Row 拿到的是有限宽度，`weight` 才生效；外层若是无限宽度约束则 `weight` 失效。
- **禁止**配合固定高度容器硬裁文字（见 `accessibility.md` §15.4），字号放大时靠省略号而非裁切。
- **本地现状**：下载管理 tab 当前用 `"label (count)"` 文字形式（见 `ui/download/DownloadManageScreen.kt`），不走 `Badge`，计数拼接在 `stringResource` 之外完成；上面针对 `Badge` 的布局约束在改用 M3 `Badge` 时才适用。存量 `ShCountBadge`（`count <= 0` 自身不渲染）同理遵循「不截断、不显示 0」。

### 7.44 面板容器色：按是否透壁纸分流（2026-12-22）

> 背景：页面是否压在主界面壁纸上，决定成组面板用实色还是半透明。上游调试工具页曾因 `Card` 用实色 `surfaceVariant` + 2dp `elevation` 产生"遮罩感"，改用统一口径后消失；本地调试页不属该场景（见下）。

- **判据只有一条**：面板下方是否透出壁纸——透壁纸走 `pagePanelContainerColor()`（`ui/theme/CommonPageColors.kt`），不透壁纸的独立页面用实色面板（`MaterialTheme.colorScheme.surfaceContainer` 等）。
- **透壁纸的页面**：容器色走 `pagePanelContainerColor()`，与首页 `GlassCard` 同一口径；禁止自行 `surfaceVariant.copy(alpha = X.f)` 让透明度散落。仍受 §7.2 约束（dimens / shapes 不裸写，圆角经 `composePanelShape()` 取自 `UiCorner`）。
- **不透壁纸的页面**：`BaseComposeActivity.transparentWindow()` 默认 `false`（窗口不透明），Compose 根不画透明底；这类页面（如 `DebugToolsScreen`）成组面板用实色 `surfaceContainer` 即可，套半透明的 `pagePanelContainerColor()` 反而与不透明窗口背景叠加无意义。
- **禁止**成组面板默认加 `elevation`（`CardDefaults.cardElevation` / `shadow`）——阴影与色调叠加会加重遮罩感，与首页卡片不一致；确需分层必须注释设计理由并与首页对齐。
- **口径边界**：`CommonPageColors.kt` 里 `pageCardContainerColor()` / `pageCardElevatedContainerColor()` 取 `surfaceContainerLow` / `surfaceContainerHigh`，`pagePanelContainerColor()` 取 `surfaceContainerLow`（本地已随 M3 token 化改为角色色，不再是上游早期的 `surfaceVariant.copy(alpha=0.7f)` 字面写法）——以代码为准，判断标准仍是「下方是否透壁纸」。
