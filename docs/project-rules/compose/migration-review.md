# Compose UI 规范 — 迁移、Review Checklist 与典型违规示例

> 原 `UI-ARCHITECTURE.md`（2026-08-19）拆分产物：§13、§14、§17，章节编号沿用原编号，跨文件引用按「文件名 §编号」格式书写。生效范围、执行方式、老代码策略等通用约定见 [README.md](./README.md)。
> **现状（2026-12-22 实扫）**：业务直用 Material 3，现行规范见 [material3.md](./material3.md) 与 [theme-styles.md](./theme-styles.md)。原 Sh* 体系（`ui/shadcn/`、`ShEmpty`、`ShTopBar`、`shPressIndication`、`ReedenTypeScale`、`AnimationSpecs`、`LegadoUiViolation`）已全仓清零——**§13 的 Suppress 标记流程是历史迁移机制，现已无适用对象**；保留仅供理解历史提交，不作为现行动作。§14 / §17 中仍成立的 Review 条目已按现行 M3 口径改写。
> **最后更新**：2026-12-22

---

## 13. 老代码迁移规范（历史机制，已终结）

> **2026-12-22 标注**：`LegadoUiViolation` 注解全仓零引用、`ui/shadcn/` 目录已不存在，本章描述的三阶段标记流程已无适用对象。保留仅为解释历史提交中的 `@Suppress("LegadoUiViolation")` 与 TODO，新代码不再执行本章动作。

### 阶段一：标记（历史）

对违反规范的存量代码做标记，不打回，但必须挂 annotation + TODO：

```kotlin
@Suppress("LegadoUiViolation")
@Composable
private fun ThemeAddBottomBar(...) { ... }
// TODO(#issue号): 迁移到 ui/config/widget/ConfigAddBottomBar.kt，统一 Dim. 和 Color
```

**要求（历史）**：`LegadoUiViolation` Suppress 曾要求伴随具体 TODO。该注解从未有对应 lint 规则，仅作人工 Review 标记；现已全仓清零。

### 阶段二：清理（历史）

- 每个 Feature 迭代时，顺手重构本 Feature 内标记过的老代码。
- 通用组件层（`ui/widget/components/`、各模块 `widget/`）优先清理。

### 阶段三：固化（历史）

- 新增代码零容忍，禁止新增 `LegadoUiViolation` Suppress。
- 存量未清理的老代码持续挂 TODO 追踪。
- **现状**：迁移已完成，上述两条不再触发；新代码一律走 [material3.md](./material3.md)。

---

## 14. Code Review Checklist

分两层设计：**机器项（CI 硬卡）、人工项（Review）**。注意：机器项的强制机制**尚未建立**（见 §14.1 目标态声明），现阶段表中所有条目一律按 §14.2 人工对照执行。

### 14.1 [机器] CI 硬卡（违规 = 构建红，不依赖 Reviewer 心情）

| 规则                                                                                                                | 实现方式                                                                                 |
| ------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| 裸 `colorResource(R.color.xxx)`、硬编码 `Color(0xFF...)`                                                            | 自定义 lint 规则（白名单：`Color.Transparent` / 纯黑 / 纯白，见 `theme-styles.md` §7.1） |
| Composable 体内裸魔法数字 `16.dp`、`12.dp`、`0.8f`                                                                  | 自定义 lint 规则（标准动画参数豁免，见 `theme-styles.md` §7.2）                          |
| Composable 的 `Modifier` 非第一参数                                                                                 | Compose 官方 Lint Checks（`androidx.compose:compose-lint-checks` 依赖）                  |
| `GlobalScope`、构造器/Factory 之外 `new Repository()`                                                               | Detekt `ForbiddenMethodCall` + 自定义规则（`new Repository` 需 AST 级检测）              |
| `collectAsState()` 替代 `collectAsStateWithLifecycle()`                                                             | 自定义 lint 规则                                                                         |
| `Channel<Event>` 用 RENDEZVOUS / BUFFERED                                                                           | 自定义 lint 规则（仅允许 UNLIMITED / CONFLATED，见 `state-events.md` §4.1）              |
| `Log.e` / `Log.w` 缺异常对象第三参数                                                                                | 自定义 lint 规则                                                                         |
| Composable 内硬编码中文字符串（含 `contentDescription` 参数，见 `theme-styles.md` §7.5 / `accessibility.md` §15.1） | lint 硬编码字符串检测（白名单：Log、TODO、Preview）                                      |
| `tween` / `delay` 时长不在 `M3Motion` 档位（100/150/200/250/300/450ms）且未引用常量（`theme-styles.md` §7.6.1）     | 自定义 lint 规则（常量引用豁免）                                                         |
| `rememberInfiniteTransition` 缺 `label` 参数（`theme-styles.md` §7.6.3）                                            | 自定义 lint 规则                                                                         |
| `spring(...)` 调用点散落自定义 stiffness / dampingRatio（`theme-styles.md` §7.6.1）                                 | 自定义 lint 规则（统一 `SpringSpec(stiffness = Spring.StiffnessMediumLow)`）             |
| Screen 函数参数超过 5 个                                                                                            | Detekt `LongParameterList`（按文件类型设阈值）                                           |
| 新增 `@Suppress("LegadoUiViolation")`（历史规则，该注解已全仓清零）                                                 | CI grep，直接挂                                                                          |
| 新增 `*ViewModel.kt` 但无对应 `*ViewModelTest.kt`（`testing.md` §16.4）                                             | CI 脚本对比 src/test 路径                                                                |

> **目标态声明**：上表「实现方式」列描述的是目标态——机器规则统一维护在 `tools/lint-rules/` 独立模块并纳入 CI。该模块**当前尚未建立**（Detekt、compose-lint-checks 也未接入），表中规则现阶段一律按人工 Review 对照执行，不构成 CI 硬卡。规则模块落地后本表才成为构建期强制依据，届时「修改本表的 PR 必须同步更新规则代码」。

### 14.2 [人工] Reviewer 对照（任一 ❌ 打回）

- [ ] 新 Screen 是否套了 `ConfigManageScaffold`（配置管理页）等通用脚手架？还是裸 `Scaffold`？（页面级 / 内嵌片段的判定依据见 §14.3）
- [ ] 新代码是否直接使用 Material 3 原语，而不是自建自绘层？（旧 Sh* 体系已全仓清零；主题、组件、弹窗与滚动规范见 [material3.md](./material3.md)）
- [ ] 回调命名是否 `onXxx` 风格？
- [ ] 有无新增 `private fun` 形式的可复用组件？（Screen 内私有且仅在当前文件使用两次以上 = 违规）
- [ ] ViewModel 是否直接调用 `clipboardManager` / `startActivity` / `toast`？
- [ ] 事件是否走 `Channel<Event>` 而非直接平台调用？消费侧是否用 `repeatOnLifecycle(STARTED)` 绑定，而非裸 launch？（`state-events.md` §4.4）
- [ ] Dialog / BottomSheet 是否由 `UiState` 条件渲染？有无 Dialog 被注册成导航路由、显隐开关散落 `mutableStateOf`？返回键拦截是否覆盖？（`state-events.md` §4.5）
- [ ] 新文件是否按目录结构规范落到了正确的包？（业务组件随 Feature 包，跨 Feature 复用组件上提到 `ui/widget/components/`；目录规范见 `structure.md`）
- [ ] 有没有把业务弹窗误搬进通用组件目录？（业务弹窗留在自己的 Feature 包，`ui/widget/components/` 只放跨 Feature 复用件）
- [ ] 注释是否只解释了 "Why" 没有解释 "What"？
- [ ] `ui/widget/components/` 下新增组件是否附带 `@Preview`？
- [ ] `LazyColumn` / `LazyRow` / `LazyVerticalGrid` 的 `items()` 是否传入了 `key`？
- [ ] item 模型类是否加了 `@Immutable`，且标注的类无 `MutableList` / `MutableMap` 等可变集合字段？
- [ ] 需要跨进程重建存活的用户输入状态是否用了 `rememberSaveable`？
- [ ] 图片加载是否走统一的 Glide 封装组件（`AppImage` 等）+ 显式 `override` 尺寸？有无手写 decode 或第二套图片框架混入？
- [ ] `LazyColumn` / `LazyRow` item 里有无 bitmap 像素级处理（缩放/圆角）？
- [ ] 路由字符串是否集中定义？调用点有无散落的路由字面量 / `savedStateHandle` 裸读？
- [ ] 动画属性是否走 `graphicsLayer` / `Modifier.alpha` / `Modifier.scale`？有无逐帧动 layout 属性（`animateDpAsState` 改 height 之类）？（`theme-styles.md` §7.6.2）
- [ ] 无限动画离开 composition 是否即停？有无 `LaunchedEffect` 里手写帧循环？（`theme-styles.md` §7.6.3）
- [ ] 可交互 `Icon` 的 `contentDescription` 是否非空且走 `stringResource`？装饰图标是否用 `Image` 而非 `Icon`？（`accessibility.md` §15.1）
- [ ] 卡片 / 列表项组件根容器是否 `semantics(mergeDescendants = true)`？（`accessibility.md` §15.2）
- [ ] 可点击区域是否 ≥ 48×48 dp（小图标是否用 padding / `minimumInteractiveComponentSize` 撑命中区）？（`accessibility.md` §15.3）
- [ ] 有无硬编码 `.sp`？有无固定高度容器硬裁文字？（`accessibility.md` §15.4）
- [ ] 空态是否用 M3 原语组合（图标 + `Text` + `stringResource`），而非页面各写一套？外层 `Box` 是否显式 `contentAlignment = Alignment.Center`？空态图标是否取 `AppDimens.emptyStateIconSize`？（`theme-styles.md` §7.12.2；旧 `ShEmpty` / `EmptyContent` 已是历史）
- [ ] 列表容器是否按 §7.12.1 口径（管理型行级卡 / 设置组组级卡）？列表底部是否只补 `navigationBarBottomInset`、没有叠双份 8dp？（`theme-styles.md` §7.12.1 / §7.12.3）
- [x] 卡片背景图 / 阴影档位 / 显示边框三项已整体删除（2026-12-16），`cardImage` 参数与调用点清零，此项作废。
- [ ] 字体样式是否走 `MaterialTheme.typography` 语义档位（`title*` / `body*` / `label*`），而非裸写 `fontSize = X.sp`？显式 `fontWeight` 是否只在 Medium / SemiBold / Bold 内取值？（`theme-styles.md` §7.4；旧 `ReedenTypeScale` 已仅剩定义无调用）
- [ ] 业务可点区是否使用 M3 组件的默认 ripple state layer（`Button` / `IconButton` / `ListItem` 等），而非自建按压效果？确需自定义 `clickable` 时是否走 `graphicsLayer` 形变而非 layout 属性？关掉 ripple 是否有注释说明设计理由？（`theme-styles.md` §7.9；旧 `shPressIndication` 已全仓清零，M3 组件口径见 `material3.md` §6）
- [ ] 新增 ViewModel / 修改状态机的 PR 是否带对应单测？ViewModel 测试是否 `runTest` + Turbine，有无 `runBlocking` / 手写 collect / `Thread.sleep` / `@Ignore`？（`testing.md` §16）

### 14.3 脚手架判定依据：`ConfigManageScaffold` 与原生 `Scaffold` 的适用范围

> **2026-12-22 更新**：旧 `AppScaffold` 已删除，现行只有 `ConfigManageScaffold`（`ui/config/widget/`，配置管理页专用）与 M3 原生 `Scaffold`（通用页面）。`ConfigManageScaffold` 底层就是原生 `Scaffold`（`containerColor = Transparent`、`contentWindowInsets = 0`），额外封装 `TopAppBar` + 返回行为 + 多选 actions 插槽；本身不画背景，依赖外层 `LegadoBackgroundBox` 兜底。

| 场景           | 宿主特征                                                                                                               | 结论                                                                                        |
| -------------- | ---------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| 配置管理页     | 需要顶栏 + 返回 + 多选模式的配置类页面                                                                                 | ✅ 套 `ConfigManageScaffold`，复用其 `TopAppBar` 与多选底栏插槽                             |
| 其他页面级界面 | `BaseComposeActivity` 子类，或手动调用 `setLegadoContent`（外层有背景兜底）                                            | ✅ 用 M3 原生 `Scaffold` + `TopAppBar`；顶栏配色走 `TopAppBarDefaults.topAppBarColors(...)` |
| 内嵌片段       | 挂在 View 体系里的 `ComposeView`，外层无背景兜底（例：`HomepageScreen`、`BookshelfTagManageScreen`、`DebugLogScreen`） | ❌ 用裸布局 + 不透明容器；`Scaffold(containerColor = Transparent)` 会露出窗口默认背景       |

**系统栏适配责任在内容侧**：脚手架不叠加 insets，只影响 content。`Scaffold` 的 `contentWindowInsets = 0` 时，顶栏不自动延伸状态栏，状态栏 inset 由顶栏组件自行处理（见 `theme-styles.md` §7.7）。页面必须补底部内边距：

- 滚动列表（LazyColumn / LazyRow 等）：`contentPadding` 底部补 `navigationBarBottomInset`（`ui/widget/components/NavigationBarBottomInset.kt`），内容滚动时可从导航条下穿过（铺满），最后一项能滚上来完整可点
- 主界面 Tab 内容（挂在 `MainActivity` 悬浮底栏之上，如书架 / 我的 / 发现 / 订阅）：底部内边距须大于悬浮底栏高度，避免列表末尾被压住；同一 Compose 内容既用于独立页又嵌入主界面时，取两者较大值
- 整页可滚动列（Column + verticalScroll）：容器保持铺满，在内容末尾加 `Spacer(Modifier.navigationBarsPadding())`
- 底部有固定控件（bottomBar / 固定按钮 / 输入框）：容器保持铺满，只给该控件加 `Modifier.navigationBarsPadding()`

> 依据：`api-compat-rules.md` §5 Edge-to-Edge 强制（targetSdk 35+）。
> 历史说明：旧 `bottomPaddingPx` / `MainActivity.mainContentBottomPadding()` 已清零，主界面底栏内边距改由宿主布局直接下发，不再经此函数。

---

## 17. 附录：典型违规示例

### 违规 A：Screen 内私有组件直接写死 dimens 和 R.color

```kotlin
// ❌ 违规
@Composable
private fun ThemeAddBottomBar(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp), // 魔法数字
        color = colorResource(R.color.background_add_button), // 绕过主题
        border = BorderStroke(1.dp, colorResource(R.color.border_add_button))
    ) { ... }
}
```

**正确做法**：

```kotlin
// ✅ 放到 ui/config/widget/ConfigAddBottomBar.kt，使用 M3 原语与 MaterialTheme
TextButton(onClick = onClick) {
    Text(stringResource(R.string.add))
}
// 需要自绘容器时：Surface / Box + MaterialTheme.colorScheme，禁写死颜色；
// 规范与常见坑见 material3.md
```

### 违规 B：跨 Feature 引用私有组件

```
❌ ui/config/covergallery/CoverGalleryScreen.kt
   import io.legado.app.ui.book.cacheSelector.components.BookCacheItemCard

// BookCacheItemCard 是 book 域 cacheSelector 子域的私有组件，config 包不能引用它
// 如果确实需要跨 Feature 复用，必须提升到 ui/widget/components/ 或 ui/config/widget/

✅ ui/config/covergallery/CoverGalleryScreen.kt
   import io.legado.app.ui.widget.components.BookCacheItemCard   // 已提升到全局
   // 或
   import io.legado.app.ui.config.widget.BookCacheItemCard   // 已提升到模块 widget
```

### 违规 C：ViewModel 直接持有平台服务

```kotlin
// ❌ 违规：ViewModel 直接写剪贴板
fun copyItem(item: BookSource) {
    val json = GSON.toJson(item)
    clipboardManager.setPrimaryClip(ClipData.newPlainText(null, json))
}
```

**正确做法**：

```kotlin
// ✅ ViewModel 只发事件
fun copyItem(item: BookSource) {
    _events.trySend(BookSourceEvent.CopyJson(GSON.toJson(item)))
}

// ✅ Activity 收集事件，执行平台操作
when (event) {
    is BookSourceEvent.CopyJson -> {
        clipboardManager.setPrimaryClip(ClipData.newPlainText(null, event.json))
        toast("已复制")
    }
}
```

### 违规 D：Screen 函数参数超过 5 个

```kotlin
// ❌ BookshelfTagManageScreen 参数 11 个，超过本文件 §14 Checklist 的 5 个上限
fun BookshelfTagManageScreen(
    onBackClick: () -> Unit,
    onAddTag: () -> Unit,
    onRenameTag: (String) -> Unit,
    onDeleteConfirm: () -> Unit,
    onSelectTag: (String) -> Unit,
    onSortChanged: (Int) -> Unit,
    onImportFromClipboard: () -> Unit,
    onToast: (Int) -> Unit = {},
    onToastMsg: (String) -> Unit = {},
    onTagColorClick: (String, String) -> Unit = { _, _ -> },
    onGroupClick: (Int) -> Unit = {}
)
```

**正确做法**：抽 Navigation Contract 或 Args 数据类。

```kotlin
data class BookshelfTagManageNavArgs(
    val onToast: (Int) -> Unit = {},
    val onToastMsg: (String) -> Unit = {},
    // ...
)

@Composable
fun BookshelfTagManageScreen(
    viewModel: BookshelfTagManageViewModel,
    onBackClick: () -> Unit,
    args: BookshelfTagManageNavArgs
)
```

---
