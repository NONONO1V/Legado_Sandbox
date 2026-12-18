# 书籍信息页整页 Compose 化计划

> `BookInfoActivity`（原 1602 行 View/XML 页）整页迁移为 Compose。本文件讲**这页的现状摸底、
> 目标形态与分阶段步骤**；通用迁移口径（三阶段、组件对照、Review 清单）见
> [Compose重写方案.md](Compose重写方案.md) 与 `docs/project-rules/compose/`。
>
> 立项依据：`Compose重写方案.md` §6 台账 A 类（深度耦合，需先抽逻辑）。2026-10-22 用户确认
> 走「整页 Compose 化」，非「只做 UI 口径统一」。
>
> **进度（2026-10-24）**：阶段 0（宿主骨架）/ 1（静态信息区）/ 2（简介区）已完成——
> 编译通过（`:app:compileAppSandboxReleaseKotlin`）并随提交 `4365fd048` 落地
> （该提交含 4 条工作线共 36 文件；本页占 9 个：宿主 1、`compose/` 新目录 4、
> 共享组件加法参数 3、本文档）。
> 阶段 3（作者其他作品 + 长按弹窗声明式化）已完成，编译通过并随提交 `a1e565d1b` 落地。
> 阶段 4（顶栏菜单 19 项）已完成，编译通过并随提交 `f6f381821` 落地。
>
> **阶段 5 之后的布局重设计（2026-10-24）**：用户选择放开架构重做（非继续修 P0/P2），
> 三方向对比后落地「底部常驻操作栏」方向——大封面 hero / 模糊底图 / 弧形 / 横屏双栏
> 全部删除，改为紧凑头部 + 简介卡 + 3 行信息面板 + 常驻底部操作栏，横竖屏统一布局。
> 形态对照、功能对照（入口一个不减）与装机验收见
> [书籍信息页UI评审与优化方案.md](书籍信息页UI评审与优化方案.md) §7。
> 本文档的阶段划分与 §1 摸底仍是迁移过程记录，**当前 UI 形态以评审文档 §7 为准**。

## 1. 现状摸底（2026-10-22）

### 1.1 文件规模

迁移前快照与当前现状对照（现状列 2026-10-24，阶段 0~5 代码完成后）：

| 文件                                        | 迁移前 | 现状                                                                                                                                                                                      |
| ------------------------------------------- | ------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ui/book/info/BookInfoActivity.kt`          | 1602   | **1039**：`BaseComposeActivity` 宿主（保留 5 弹窗回调 / 6 launcher / 堆叠注册；阶段 3 后不再实现 `SearchAdapter.CallBack`，阶段 4 后不再涉及菜单 UI）                                     |
| `ui/book/info/BookInfoViewModel.kt`         | 951    | 951：与 UI 框架无关，整体复用（见 §1.3）                                                                                                                                                  |
| `ui/book/info/compose/`（阶段 0 新增）      | —      | **2446**：`BookInfoIntroSection`(566) / `BookInfoScreen`(853) / `BookInfoAuthorOtherWorksSection`(264) / `BookInfoController`(374) / `BookInfoActions`(93) / `BookInfoTopBarActions`(296) |
| `res/layout/activity_book_info.xml`         | 596    | **已删（阶段 5）**：`R.layout.activity_book_info` 零引用后删                                                                                                                              |
| `res/layout-land/activity_book_info.xml`    | 450    | **已删（阶段 5）**：横屏改 Compose 双栏分流（`BookInfoLandscapeContent`）后删                                                                                                             |
| `res/layout/view_book_intro.xml`            | 16     | 16：**不删**——`VideoPlayerActivity` 仍在 inflate 它（§6 范围外）                                                                                                                          |
| `res/menu/book_info.xml`                    | —      | 19 个可动作项（17 顶层 + `menu_more_settings` 子菜单 3）：已随阶段 4 搬进 `ShTopBar` actions + `ShDropdownMenu`；XML 本身阶段 5 确认零引用后已删                                          |
| `ui/book/info/BookTagSelectDialog.kt`       | 145    | 145：`BaseDialogFragment`，共享弹窗零改动（§1.2 #1）                                                                                                                                      |
| `ui/book/info/edit/BookInfoEditActivity.kt` | 181    | **不在本次范围**（独立编辑页）                                                                                                                                                            |

长按弹窗 `BookBottomSheet`（`ui/shwidget/`）的**手工 `ComposeView` 动态 add/remove**
装配（`updateBookSheetView()`）已随阶段 0 宿主重写移除（新宿主不再有该方法，连带
onDestroy 里的 ComposeView 泄漏清理也不再需要；`SearchActivity` 的同名方法不在本页
范围，阶段 4 后评估）；阶段 3 起弹窗改由 Screen 局部 state 声明式组合。

### 1.2 宿主焊死的逻辑（迁移必须逐一处置）

| #   | 焊死点                                                                                                                                                                                       | 处置                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| --- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | **5 个 DialogFragment 回调**（`GroupSelectDialog.CallBack` / `ChangeBookSourceDialog.CallBack` / `ChangeCoverDialog.CallBack` / `VariableDialog.Callback` / `BookTagSelectDialog.Callback`） | **不能改弹窗本体**——它们是 4~5 个页面共享的（GroupSelect 4 处、ChangeBookSource 4 处、ChangeCover 2 处、Variable 5 处、BookTagSelect 仅本页）。宿主继续 `implements` + `showDialogFragment` 打开。**先例已存在**：`ExploreShowActivity : BaseComposeActivity(), GroupSelectDialog.CallBack`                                                                                                                                                                                                           |
| 2   | **6 个 `registerForActivityResult`**（toc / localBookTree / readBook / infoEdit / editSource）                                                                                               | 留在宿主，经 actions 对象暴露给 Screen（同 `ExploreShowActions` 模式）                                                                                                                                                                                                                                                                                                                                                                                                                                |
| 3   | **简介渲染四形态**（纯文本 / `<usehtml>` / `<md>` / `<useweb>`）                                                                                                                             | `AndroidView` 保留。`<md>`/`<usehtml>` 走 Markwon（View 侧仅存的 Markwon 用途之一；Compose 侧正文已换 `multiplatform-markdown-renderer`，见 `ui/shwidget/Markdown.kt`）；`<useweb>` 走 `PooledWebView` + `CustomWebViewClient` + JS 注入，**整体不动**，只换容器。**已完成（阶段 2）**：`BookInfoIntroSection.kt` 按形态分支部；`requestLayout` 驱高经 `AndroidViewsHandler` → `node.requestRemeasure()` 转换链实证有效                                                                               |
| 4   | **顶栏透明 + 封面露出**                                                                                                                                                                      | §7.7.4 既有决议：有意不统一（透明顶栏让封面底图从顶栏后露出）。迁移后继续透明，`refreshTopBarContentColor()` 的口径保留。**已完成（阶段 1）**：`PageTopBar(showBackground=false)` + `ShTopBar(contentColor=…, showDivider=false)`（组件侧两参数为加法参数，默认值保旧行为），取色走统一入口 `resolveTopBarContentColor(context, Theme.Dark, null)`                                                                                                                                                    |
| 5   | **堆叠深度管理**                                                                                                                                                                             | `companion object` 的 `liveInstances`（WeakReference 注册表）+ `MAX_STACK_DEPTH = 3` + `jumpToBookInfo()`。静态状态随类走，`onActivityCreated` 的 `register/unregister` 平移到宿主                                                                                                                                                                                                                                                                                                                    |
| 6   | **菜单 19 项**（`book_info.xml`，含 6 个 checkable）                                                                                                                                         | `ShTopBar` actions + `ShDropdownMenu`（checkable 用 checkbox item，展开态 `remember`）。**已完成（阶段 4）**：新增 `BookInfoTopBarActions.kt`（296 行）；「18 项」为漏计，按 19 项（17 顶层 + 子菜单 3）执行，旧 `onMenuOpened` 的 12 条动态刷新与自定义按钮可见性全部映射到 `BookInfoMenuState`                                                                                                                                                                                                      |
| 7   | **作者其他作品 RecyclerView**（`SearchAdapter` + `item_search.xml`）                                                                                                                         | **已完成（阶段 3）**：`BookInfoAuthorOtherWorksSection.kt`（264 行）。两处按实现修正：① 条目 composable 不在 `ExploreShowListContent.kt`，而是同目录 `ExploreShowItems.kt` 的**公开** `ExploreShowListItem`（同款 `item_search` 布局：封面 + 书名/作者/分类/最新章节/简介 + 书架角标/绿点），直接 import 复用；② 列表用 plain Column + forEach 而非 `LazyColumn`——本区嵌在内容列 `verticalScroll` 内，LazyColumn 会被无穷高测量直接抛异常；旧 RV 本就 `nestedScrollingEnabled=false` 全展开，行为等价 |
| 8   | **WebView 周边**（`WebViewPool` / `WebCacheManager` / `WebJsExtensions` / `GlideImageGetter` / `TextViewTagHandler`）                                                                        | 原样保留，经 AndroidView 或宿主 lambda 触达。**已完成（阶段 2）**：useweb 池化装配 + JS 三件套、usehtml 的 `GlideImageGetter`/`TextViewTagHandler` 均已接入；图片宽口径由旧 lazy 负值缺陷改为 explore 先例的 `displayMetrics.widthPixels - 16dp`                                                                                                                                                                                                                                                      |
| 9   | **墨水屏灰阶**（`EInkRender.androidFilterOrNull()`）                                                                                                                                         | 宿主对封面底图设 colorFilter，随 `showCover` 平移                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| 10  | **`WaitDialog` + `Coroutine.async` 上传链路**                                                                                                                                                | 长任务保留平台设施（同备份页口径）：宿主 `remember(context) { WaitDialog(context) }` + DisposableEvent dismiss                                                                                                                                                                                                                                                                                                                                                                                        |

### 1.3 ViewModel 侧结论

951 行**与 UI 框架无关**（DB / WebBook / LocalBook / WebDav / ContentProcessor），可**整体复用**，
不需要拆分。要改的只有观察方式：

- 6 个 LiveData（`bookData` / `chapterListData` / `authorOtherWorksData` / `waitDialogData` /
  `actionLive` / `tocLoading`）→ Compose 侧 `observeAsState()`（`androidx.compose.runtime.livedata`）
  或逐步改 `StateFlow`（不阻塞本次迁移）
- ViewModel 内直连 `context.toastOnUi()` 的约 20 处：保留（Android 侧既有习惯），不强行收编
- `actionLive`（`"selectBooksDir"` 字符串指令）→ 宿主 observe 后走 `localBookTreeSelect` launcher，
  与现状一致

### 1.4 shadcn（Sh\*）符合度审计（2026-10-22 量化）

三个布局文件（竖屏 596 行 + 横屏 450 行 + `item_search.xml` 89 行）**Sh\* 组件出现 0 次**；
对照全仓已有 21 个文件在用 `shListCard()`/`ShSettingsPanel` 口径。

| 维度         | 现状                                                                                                                      | 量化                                                                                                                                             |
| ------------ | ------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| 容器         | 0 个 `ShCard`/`shListCard()`/`ShSettingsPanel`/`ShSettingsRow`；封面用旧 `androidx.cardview`（圆角 5dp、阴影 8dp 全写死） | —                                                                                                                                                |
| 间距         | 无一走 `AppSpacing`/`AppDimens`                                                                                           | 裸 dp **180 处**（2/3/5/6/8/10/16/20/32/36/48/50/78/90/110/160…）                                                                                |
| 字号         | 无一走 `ReedenTypeScale`                                                                                                  | 裸 sp **64 处**（12/13/14/15/18/20）                                                                                                             |
| 颜色         | 全走 legacy night-qualified 资源 + 硬编码                                                                                 | **51 处**：`tv_text_summary`×30、`primaryText`×9、`background`×5、`background_menu`×2、`bg_divider_line`×2、`#50000000` 遮罩×2、`md_green_600`×1 |
| 图标尺寸     | **用 sp 不用 dp**（竖 18sp / 横 20sp），既不走 `AppIcons` 档位又违反 dp/sp 语义（图标不应随字体缩放）                     | —                                                                                                                                                |
| 行尾动作     | `AccentBgTextView`×12 直接读 `ThemeStore.accentColor`，绕开 `AppColorTokens`                                              | 12 处                                                                                                                                            |
| 横竖屏一致性 | 同元素两套规格：书名 18sp/20sp、正文 13sp/14sp、图标 18sp/20sp、封面 110×160/165×240、行 padding 3dp/6dp                  | —                                                                                                                                                |
| 空态         | 裸 `TextView`（13sp + `tv_text_summary`），非 `ShEmpty`                                                                   | 1 处                                                                                                                                             |
| 分隔线       | `View 1px` + `bg_divider_line`（横屏 1dp + 16dp 缩进），非 `ShSeparator`                                                  | 2 处                                                                                                                                             |
| 分组标题     | 「作者其他作品」48dp LinearLayout + bold 15sp + 32dp ImageButton 自搓，非 `ShSettingsSectionTitle`                        | 1 处                                                                                                                                             |
| 底部操作栏   | 双 50dp TextView（一裸一实底），无按钮组件                                                                                | 1 处                                                                                                                                             |

**后果**：编辑配色页（`ThemeTokensEditScreen`）调这页**完全无效**——51 处 legacy 色引用只有系统
night 模式能变；行内微间距换密度也只能改 XML。

**已符合项**：`BookBottomSheet` 已是 Compose 组件；透明顶栏露封面是 §7.7.4 既有决议（设计决策
非缺陷）；封面有圆角意识（值写死）。

> 审计后续（2026-10-24）：阶段 0~~2 已按目标形态消掉上表中的容器 / 间距 / 字号 / 颜色 /
> 空态 / 分隔线 / 分组标题各项（信息行进 `ShSettingsPanel`+`ShSettingsRow`、封面区自绘、
> 简介区 AndroidView 分支部、书名与标签走 heading 字体 + `ShChip`）；剩余「行尾动作
> AccentBgTextView 直读 accentColor」「图标 sp 不用 dp」「横竖屏两套规格」随阶段 3~~5
> 收尾。本审计量化的是迁移前快照，保留作对照基线。

## 2. 统一目标形态

按 `theme-styles.md §7.12` 三档容器选型（依据＝行的交互形态/信息密度）：

| 区块                                                      | 现形态                                                 | 目标档                 | 说明                                                                                                                                                                                                             |
| --------------------------------------------------------- | ------------------------------------------------------ | ---------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 信息行 7 行（作者/来源/最新章节/分组/标签/目录/阅读记录） | XML「18sp 图标 + 13sp 文字 + `AccentBgTextView` 行尾」 | **设置组档**           | 结构与 `ShSettingsRow`（图标 + 标题 + 副标题 + 行尾动作）同构，`llInfo` 整体换 `ShSettingsPanel`；行尾「换源/查看目录/设置」按钮用 `ShButton(sm, ghost)` 或 chip。**已完成（阶段 1）**                           |
| 书名 + 分类标签                                           | HorizontalScrollView 居中                              | **富卡片档外自绘**     | 书名大字号标题（heading 字体），`lbKind` 标签行走 `ShChip` 横滚行。**已完成（阶段 1）**；`ShChip` 为此新增 `onLongClick` 加法参数（对齐旧 `setLabels` 双手势）                                                   |
| 封面区                                                    | ArcView 弧形 + CardView 封面                           | 自绘（`Box` + 封面图） | 弧形遮罩用 Canvas 或保留 `AndroidView(ArcView)`；封面图用 `BookCover.loadBlur` 底图 + 前景封面。**已完成（阶段 1）**：弧形遮罩自绘 Canvas（三次贝塞尔等价 `quadTo`），底图 `AndroidView(ImageView)` + centerCrop |
| 简介区                                                    | FrameLayout 动态换三种 View                            | `AndroidView` 容器     | 四形态渲染逻辑原样保留（见 §1.2 #3）。**已完成（阶段 2）**：`BookInfoIntroSection.kt` 分支部 + 8dp 上边距改 Compose 侧 `.padding(top=8.dp)`（View 侧 margin 不被 AndroidView 采纳）                              |
| 作者其他作品                                              | RecyclerView                                           | **富卡片档**           | plain Column + 复用探索页条目形态（`ExploreShowListItem`，LazyColumn 嵌套滚动列必崩）；标题行 + 刷新按钮；Idle/Loading 状态行、Empty/Error 用 `ShEmpty`。**已完成（阶段 3）**                                    |
| 底部操作栏                                                | `flAction` 两枚 TextView                               | 自绘 bottom bar        | 「加入/移出书架」+「开始阅读」，高度与底色走令牌。**已完成（阶段 0/1）**：`BookInfoActionBar`（`ui/book/info/compose/BookInfoScreen.kt` 内私有 composable）                                                      |
| 长按弹窗                                                  | 手工 ComposeView                                       | **声明式**             | `BookBottomSheet` 由 Screen 区块内局部 state（`sheetBook` + `sheetShelfState`）直接组合，与 HomepageScreen:445 / ExploreShowScreen:107 同口径。**已完成（阶段 3）**                                              |

横屏：**已分流（阶段 5）**——`BookInfoContent` 按 `LocalConfiguration.orientation`
走 `BookInfoLandscapeContent` 双栏（旧 `layout-land` 逐值复刻：左栏 weight 1
「封面卡 165×240 + 书名 + 分类 + 7 行信息」、1dp 分隔线、右栏 weight 1.5
「简介 + 作者其他作品 + 底部动作栏」，动作栏内嵌右栏底故横屏不挂 scaffold
bottomBar）。两处既定偏差见该函数文档（不透明底色替代旧版透明底压模糊封面、
右栏补作者其他作品区）。`WindowSizeClass` 未采用——本页只有横竖两态，
`LocalConfiguration` 足够。

## 3. 分阶段实施

> 每阶段结束保持可编译、可交互；前一阶段未验证不进入下一阶段。
> 全程遵守「不引入 `androidx.compose.material3.*`」（豁免仅 theme 桥接层 4 文件）。

### 阶段 0：宿主骨架（不改行为，验证生命周期） ✅ 已完成

1. `BookInfoActivity` 改继承 `BaseComposeActivity`（**保留 `implements` 5 个 CallBack**，
   参照 `ExploreShowActivity`）
2. `ComposeContent()` 里 `BookInfoScreen(...)`，Screen 先放占位（只渲染书名 + 底部栏）
3. 6 个 `registerForActivityResult` 与 `WaitDialog`、`unregister/register`、`onNewIntent`、
   `dispatchTouchEvent`（简介选中态清理）留在宿主
4. 建 `BookInfoActions`（参照 `ExploreShowActions`：平台操作回调集合，宿主实现、Screen 消费）
5. 验收：编译通过；进入/退出/横竖屏/回到前台（onStart/onStop 的 GlideImageGetter 启停）无崩溃

落地记录：宿主改 `BaseComposeActivity` 后 `binding` 全清；`dispatchTouchEvent` 的选中态
清理改由 Screen 根 `Box` 的 `pointerInput`（Initial 派发只观察不消费）+ 提升的
`MutableState<ScrollTextView?>` 承担（`awaitPointerEvent` 是 `AwaitPointerEventScope`
成员，需包在 `awaitPointerEventScope`/`awaitEachGesture` 里，见阶段 2 同款教训）。

### 阶段 1：静态信息区（低风险） ✅ 已完成

1. 封面区（底图模糊 + 封面 + 墨水屏滤镜）
2. 书名 + 分类标签（`ShChip` 横滚）
3. 7 行信息 → `ShSettingsPanel` + `ShSettingsRow`；行尾动作按钮化
4. 阅读记录（`ReadRecordRepository.getBookReadTime` Flow 收集）
5. 分组名/标签/书架状态的可见性切换（`upGroup`/`upTag`/`upTvBookshelf` 逻辑平移为 state 驱动）
6. 验收：与迁移前逐字段对比（书名/作者/来源/最新章节/分组/标签/目录/阅读记录 8 个值）

落地记录：弧形遮罩自绘 Canvas（`quadTo` 以三次贝塞尔等价转换，避开 Compose 1.8
更名风险）；透明顶栏靠组件侧两个加法参数落地——`ShTopBar` 增 `contentColor` /
`showDivider`（默认值保旧行为），`PageTopBar` 透传；`ShChip` 增 `onLongClick`
（分类标签长按只发 js 不跳转，对齐旧 `setLabels` 双手势）。

### 阶段 2：简介区（中风险） ✅ 已完成

1. `AndroidView` 容器 + `ScrollTextView`（纯文本/`<usehtml>` 分支原样）
2. `<md>` 分支：Markwon 构建逻辑搬进 `remember(style)`，样式进 `MarkwonTheme`
3. `<useweb>` 分支：`PooledWebView` 装配、`CustomWebViewClient`、JS 接口原样；**不动**
   `wrapUseWebHtml` 的 IO 切线程口径（主线程 runBlocking 是历史坑）
4. 验收：四种简介形态（空/纯文本/html/md/useweb）逐一验证；图片点击与长按（PhotoDialog）可用

落地记录（`ui/book/info/compose/BookInfoIntroSection.kt`，566 行）：

- 四形态按**分支部**组织（非单一 renderer），每分支 remember 自己的 TextView /
  Getter / Markwon / WebView；离开组合即 `onRelease` → 归还池，天然复刻旧
  「切形态销毁 WebView」。`intro.isNullOrBlank()` 与 `book == null` 提前 return
  （消 `isNullOrBlank` 智能转换风险）。
- `<md>` 样式收口私有 `BookInfoMarkwonTheme` 对象（`InnerBrowserLinkResolver` +
  `GlideImagesPlugin` + `HtmlPlugin` + `TablePlugin`），实例按图宽 `remember`。
- 图片宽口径：旧版 `introTextView.width - padding - 8dp` 在 lazy 首用时常为负，
  改用 explore 先例 `displayMetrics.widthPixels - 16dp`（8dp paddingStart + 8dp 对齐）。
- 两处**有意偏差**（已写 KDoc）：① 旧版 `<useweb>` 无闭合标签时 setText 后跳过
  addView（若上一形态是 useweb 则文本不可见）——新版按纯文本正常渲染；② 旧版空
  简介复用 TextView 会残留上一篇文本——新版按形态重建恒显占位。
- 机制实证（读 compose-ui 1.12.1 源码）：`AndroidViewHolder` 未覆写
  `requestLayout()`，但 `AndroidViewsHandler.requestLayout()` 经 `holderToLayoutNode`
  映射把子 View 的 layout 请求转成 `node.requestRemeasure()`——旧
  `container.requestLayout()` 驱高方式在 Compose 下**依然有效**，useweb 无需改状态驱高。
- 踩坑（编译反馈两轮）：① `awaitPointerEvent` 是 `AwaitPointerEventScope` 成员，
  **不能 import**，`pointerInput{}` 里直接调必 unresolved——先套
  `awaitPointerEventScope{}`（或 `awaitEachGesture{}`）；② 要跨 composable 传递的
  状态不能 `by` 委托（解包后无 `.value`、类型也不对），须持 `MutableState` 对象本身。

### ✅ 阶段 3：作者其他作品 + 长按弹窗（中风险，2026-10-24 完成）

1. ~~`LazyColumn` 替 RecyclerView~~ → 实际为 plain Column + forEach（嵌套于 `verticalScroll`
   的 LazyColumn 必崩，见 §1.2 #7）；条目复用 `ExploreShowItems.kt` 的公开
   `ExploreShowListItem`（与 `SearchAdapter` 的 `item_search` 同款布局）
2. 四种 `AuthorOtherWorksState` 渲染：Idle / Loading 走 13sp 状态行（旧
   `tv_author_other_works_state` 口径）；Empty / Error 用 `ShEmpty`（Error 带
   `CircleAlert` + destructive，空/错两态 actions 槽挂「刷新 / 重试」，接
   `actions.onSearchAuthorOtherWorks`）；标题行刷新键 Loading 时禁用（旧
   `isEnabled` 口径）
3. `BookBottomSheet` 声明式化：区块内局部 state 持 `sheetBook` + `sheetShelfState`，
   直接组合共享弹窗（`ShSheet` 自绘 Dialog，挂载位置无关）；`onAddToShelf` /
   `onShowInfo` 走 actions；宿主随之摘除 `SearchAdapter.CallBack`（三方法 + import），
   `onDestroy` 的 ComposeView 泄漏清理阶段 0 重写时已移除
4. 验收（待编译后装机）：Idle→缓存加载→刷新→空/错误态链路；长按弹窗加书架/看详情/
   堆叠跳转（MAX_STACK_DEPTH 淘汰）

**落地记录**：新增 `compose/BookInfoAuthorOtherWorksSection.kt`（264 行），Screen 在简介区
之后挂载；书架态新鲜度订阅 `BookshelfMatcher.version`（该对象文档指定的 Compose 重组触发
源），加入书架后条目角标/绿点即时刷新（旧 adapter 不主动刷新，这里是改进）；两处非标称
字号（标题 15sp / 状态行 13sp）按探索页既有口径就地覆写。

### 阶段 4：菜单与顶栏（低风险）✅

1. `book_info.xml` 19 项 → `ShTopBar` 右侧 actions（overflow 收进 `ShDropdownMenu`）
2. 6 个 checkable（can_update / split_long_chapter / delete_alert / show_read_record /
   show_author_other_works / show_book_tag）→ checkbox item；**打开菜单前的动态
   `isVisible`/`isChecked` 刷新**（原 `onMenuOpened`）改为 Compose 侧 state 计算
3. `menu_custom_btn`（书源自定义按钮）/ `menu_edit` 等保持 actions 触发
4. 验收：19 项逐一比对可见性与行为；透明顶栏下 `resolveTopBarContentColor` 前景取色正确

**落地记录**：新增 `compose/BookInfoTopBarActions.kt`（296 行），Screen 的 `PageTopBar`
挂 `actions` 槽；宿主零菜单代码（原 `onCompatCreateOptionsMenu`/`onMenuOpened`/
`onCompatOptionsItemSelected` 早在阶段 0 前已摘，19 个动作在 `buildActions()` 备齐）。
四处按实现修正：
① 项数是 **19** 不是 18（17 顶层 + `menu_more_settings` 子菜单 3；旧 KDoc 与本文
多处「18」为漏计，已一并改正）；
② 原 `showAsAction="ifRoom"` 的 3 项（自定义按钮/编辑/分享）直接做顶栏图标按钮，
其余 16 项进 overflow——旧 XML 的 ifRoom/never 分工照搬；
③ 旧子菜单无 Compose 版二级菜单组件，按 `ShDropdownMenuLabel` + 分隔线平铺为
「更多设置」组，勾选指示器行尾（照旧版 `PopupMenu` 口径，`ShDropdownMenuCheckboxItem`）；
④ 动态刷新时机：点 overflow 按钮先 `controller.refreshMenu()` 再展开（等价旧
`onMenuOpened`），6 个 checkable 宿主动作内部各自 `refreshMenu()`；
⑤ overflow 项补 Lucide 前置图标（旧版纯文字；`ic_custom` 无 Compose 版，
取最接近同心圆靶形的 `Crosshair`；编辑/分享取 `Pencil`/`Share2`——图标名存在性
已对 lucide-android 2.0.7 tag 逐个核实）；
⑥ 浮层内图标显式 `iconTintForeground()`（Popup 继承顶栏 `LocalTopBarContentColor`，
不传会白前景撞浅色面板），顶栏图标不传 tint 跟随该 CompositionLocal。
静态核对全过：19 项覆盖零缺口、旧 12 条动态刷新与 6 个勾选态逐条映射
`BookInfoMenuState`、括号配平 / import 使用率 / material3 与 `binding.` 残留零。

### 阶段 5：横屏、删旧与收尾 ✅

1. 横屏布局：评估结论为**分流**（非自适应）——旧横屏双栏信息密度高于单列拉宽，
   `LocalConfiguration.orientation` 分流到 `BookInfoLandscapeContent`（见 §2 横屏段）；
   `layout-land/activity_book_info.xml` 随之删除
2. **下拉刷新已补回**：竖屏内容列包 `ShPullToRefreshBox`（书架页/主页同款自绘组件），
   `onRefresh = actions.onRefreshMenuClick`（与旧 `refresh_layout` 监听同一动作
   `refreshBook()`）；旧宿主「立即 `isRefreshing=false`、圈不驻留」的口径复刻为
   `isRefreshing = false` 常量；overscroll 置空工厂（`LocalOverscrollFactory provides null`）
   否则平台拉伸弧吃掉下拉位移。**横屏不接刷新**——旧横屏 XML 本无 SwipeRefreshLayout，
   逐值复刻（菜单里的刷新项横屏照常可用）
3. `activity_book_info.xml` / `layout-land` / `res/menu/book_info.xml` 三个旧 XML
   已确认零引用后删除（`R.menu.book_info`、`R.layout.activity_book_info` 全仓无命中）；
   `view_book_intro.xml` **未删**——`VideoPlayerActivity` 仍在 inflate 它
4. `AndroidManifest` 无需改（仍是 Activity，只换基类）——已核实无布局引用
5. 封面卡从 `BookInfoCoverArea` 拆出为 `BookInfoCoverCard`（尺寸/对齐由调用方
   modifier 决定），竖屏 110×160 与横屏 165×240 共用；`BookInfoNameRow` /
   `BookInfoKindsRow` 增加 `fontSize` / `contentPadding` 参数（默认值保竖屏行为）
6. 验收：全量 UI 走查 + 四个入口（书架/搜索/发现/作者其他作品跳转）进入详情页正常；
   横竖屏切换后双栏/单列切换正常；竖屏下拉触发刷新

## 4. 风险台账

| 风险                                                                         | 等级   | 缓解                                                                                                                                                                                                                                                                                                                                    |
| ---------------------------------------------------------------------------- | ------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `<useweb>` 简介的 WebView 装配依赖 `binding.tvIntroContainer` 的 View 层级   | **高** | **已落地（阶段 2）**：`AndroidView` 的 remember FrameLayout 保持与 XML 相同的 add/remove 时序；`prepareForInlineContent` / `installInlineContentRefitOnTouch` / `requestLayout` 回调原样（requestLayout 经 `AndroidViewsHandler` → `requestRemeasure()` 实证有效）；装机验收清单交用户（四形态 / 图片点击长按 / 链接拦截 / 选中态清除） |
| 5 个共享弹窗被误改为 Compose 版，破坏其他 4 页                               | **高** | 弹窗本体零改动；只改调用侧（宿主 implements + showDialogFragment）                                                                                                                                                                                                                                                                      |
| 透明顶栏 + 封面露出与 `ShTopBar` 默认铺底的冲突                              | 中     | **已落地（阶段 1）**：`ShTopBar` 增 `contentColor`/`showDivider` 加法参数（默认值保旧行为）；§7.7.4 取色口径保留（`resolveTopBarContentColor`）                                                                                                                                                                                         |
| `GlideImageGetter` / `TextViewTagHandler` 的生命周期（onStart/onStop/clear） | 中     | **已落地（阶段 2）**：分支内 `DisposableEffect` + `LifecycleEventObserver`（ON_START/ON_STOP 管 GIF 启停），`onDispose` 调 `clear()`；Screen 不感知生命周期                                                                                                                                                                             |
| 横屏信息密度                                                                 | 低     | 阶段 5 评估，最坏保留 `LocalConfiguration` 分流                                                                                                                                                                                                                                                                                         |
| 长按弹窗从手工 ComposeView 改声明式后的返回键/动画差异                       | 低     | 与 Homepage/Explore 两页同口径，行为一致即可                                                                                                                                                                                                                                                                                            |
| 堆叠深度注册表在 Compose 页漏注册导致任务栈无限增长                          | 中     | 阶段 0 验收项包含「连续进入 4 层详情页，最底层被 finish」                                                                                                                                                                                                                                                                               |

## 5. 验证口径（每阶段）

1. **编译**：`compileAppSandboxReleaseKotlin` 通过（用户授权后）
2. **静态**（用户不授权编译时）：括号配平 + import 使用率 + 残留 grep（`androidx.compose.material3`、
   `binding.`、`BasicText` 裸用等）
3. **行为对照**：阶段 1/4 逐字段/逐菜单比对；阶段 2/3 按链路场景验证
4. **门禁**：`help-doc-sync` 不受影响（本页无映射文档）；prettier 只碰 md

## 6. 范围外（明确不做）

- `BookInfoEditActivity`（编辑页，独立 181 行 View 页，另立任务）
- 5 个共享弹窗的 Compose 化（多页共享，需单独立项并同步改 4~5 个调用方）
- `SearchActivity` / `ReadBookActivity` 等调用方页面
- ViewModel LiveData → StateFlow 改造（不阻塞迁移，后续单独做）
