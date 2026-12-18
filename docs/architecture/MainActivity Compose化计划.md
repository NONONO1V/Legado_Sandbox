# MainActivity 主界面 Compose 化计划

> 主界面是「5 个 Tab 的 Compose 页面 + View 体系容器」的混合体：**视图层早已全部 Compose**，
> 只剩 `ViewPager + FragmentStatePagerAdapter + 5 个 Fragment 壳`这一层没过河。
> 本文件规划的是**换掉这一层**，不是重写页面。
>
> 通用迁移口径见 [Compose重写方案.md](Compose重写方案.md) 与 `docs/project-rules/compose/`；
> 四件套（宿主 + Screen + Controller + Actions）的样板见
> [目录页Compose化计划.md](目录页Compose化计划.md) 与 [书籍信息页Compose化计划.md](书籍信息页Compose化计划.md)。
>
> **状态（2026-11-06）**：阶段 0、阶段 1 全部批次已落地并编译通过
> （`assembleDebug`，2026-11-05 22:37）。阶段 2（换容器：删 5 个 Fragment 壳、
> `ViewPager` → `HorizontalPager`）已落地并编译通过（`compileAppSandboxDebugKotlin`，
> 2026-11-05 23:37）。阶段 3（删旧与收尾）**已落地并编译通过**（用户执行，2026-11-06），
> **待装机验收**。
> **追加（2026-11-07）**：下面 §6 里「底栏玻璃 Shell 留在 View 层、不做」的判断已推翻并落地——
> 底栏材质层改为同一棵 composition 内的 Haze（`ui/main/compose/BottomBarHaze.kt`，
> `hazeSource` 同时采壁纸与页面内容），`activity_main.xml` 只剩一个 `ComposeView`，
> `StableLiquidGlassView` 与约 520 行 Drawable 工厂全部删除。宿主侧残留只有两处命令式
> View 弹窗（编辑框输入 `DialogEditTextBinding`、剪贴板导入 `DialogClipboardImportBinding`），
> 属弹窗层待迁项。**§1.1、§1.5、§2.1、§2.3、§6 中所有「Shell 留在 View 层」的表述均以此为准，不再有效。**
>
> 装机验收按 §5 验证口径执行；阶段 2 改动面较大，按风险台账要求单独一次验收、单独一次提交。

## 0. 待定决策点

`Compose重写方案.md` §6 只写了「`MainActivity` 体量与耦合均超纲，建议单独立项」，
没有阶段拆分。以下 5 条需要先拍板，否则工作量估算会失真。

| #   | 决策点                                                                                | 建议                                                              | 理由                                                                                                                                                           |
| --- | ------------------------------------------------------------------------------------- | ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | 共享 View 弹窗（`GroupManageDialog` / `BlockRuleConfigDialog` / `VariableDialog` 等） | **本体不迁，只把「拉起权」上提到 Activity**                       | 这些弹窗多页在用，逐个 Compose 化等于把它们各写两遍。Fragment 能退场的真正前提不是「弹窗全是 Compose」，而是「没人再依赖 Fragment 当宿主」                     |
| 2   | `BlockRuleConfigDialog`（1760 行，发现页与订阅页共用）                                | **本计划不碰**，单独立项                                          | 它是 A 类最难之一，且与主界面容器迁移正交；捆在一起会让批次 2 无法验收                                                                                         |
| 3   | 主界面的 EventBus 订阅（`observeEvent` 只有 Activity / Fragment / Service 三个变体）  | **上提到 Activity 转 state 下发**，暂不新增 Composable 版订阅封装 | 主界面需要订阅的事件只有 4 类（`RECREATE` / `NOTIFY_MAIN` / `NAVIGATION_BAR_CHANGED` / `WEB_SERVICE`），上提成本低于新建基础设施；等第三处消费方出现再抽通用件 |
| 4   | 横滑切页（现状 `ViewPager` 未禁横滑）                                                 | **保留**，`HorizontalPager` 默认行为一致                          | 无需额外配置；但 `setEdgeEffectColor(primaryColor)` 无等价物，见 §4 风险                                                                                       |
| 5   | 批次边界                                                                              | 阶段 0（状态收口）独立落地并装机验收，通过后再进阶段 1            | 阶段 0 不改 UI，是唯一可以零渲染风险先落的改动                                                                                                                 |

## 1. 现状摸底

### 1.1 文件清单

| 文件                                             | 行数 | 职责                                                                                        | 迁移后                                          |
| ------------------------------------------------ | ---- | ------------------------------------------------------------------------------------------- | ----------------------------------------------- |
| `ui/main/MainActivity.kt`                        | 1768 | 导航编排、底栏 Shell Drawable 工厂、重建路径、主题切换、隐私协议 / 更新 / 备份 / 剪贴板导入 | **改造为宿主**（保留 Shell 与生命周期杂项）     |
| `ui/main/MainBottomBar.kt`                       | 200  | 底栏导航项（Compose），纯呈现，状态由宿主算好传入                                           | **不动**                                        |
| `ui/main/MainFragmentInterface.kt`               | 11   | `position` / `updateMainBottomPadding` / `gotoTop`                                          | **删除**                                        |
| `ui/main/MainViewModel.kt`                       | 321  | 更新目录队列、信号量、缓存书籍、WebDav 恢复                                                 | **不动**                                        |
| `ui/main/bookshelf/style1/BookshelfFragment1.kt` | 397  | 书架宿主：2 个 launcher、布局配置弹窗、actions 18 项                                        | **壳删除**，逻辑并入 `MainActions` 或 Screen 侧 |
| `ui/main/homepage/HomepageFragment.kt`           | 118  | 首页宿主：只做 `ComposeView` + 一次 URL 校验                                                | **壳删除**（最轻）                              |
| `ui/main/explore/ExploreFragment.kt`             | 632  | 发现页宿主：11 个 LiveData observe、11 处弹窗、2 个控制器、`compressExplore`                | **壳删除**，桥接改 Controller                   |
| `ui/main/rss/RssFragment.kt`                     | 564  | 订阅页宿主：3 个 ViewModel、1 个 launcher、8 处弹窗                                         | **壳删除**，桥接改 Controller                   |
| `ui/main/my/MyFragment.kt`                       | 275  | 「我的」宿主：`uiState` + `MySettingsDialog` 声明式 + `handleAction`                        | **壳删除**，已是目标形态                        |
| `res/layout/activity_main.xml`                   | 44   | `FrameLayout` + `ViewPager` + 底栏三层                                                      | **改**：`ViewPager` → `ComposeView`             |

> 5 个壳合计 **1986 行**，但**不是净删**——其中的 actions 创建、ViewModel 桥接、跳转逻辑要保留，
> 只是换归属（Activity 的 `MainActions` 或 Screen 侧 Controller）。真正失效的是
> 「Fragment 生命周期 + `position` bundle 传参 + `MainFragmentInterface` 反向推送」这套管线。

### 1.2 MainActivity 1768 行构成

| 区块                            | 行号                       | 量   | 换容器后                   |
| ------------------------------- | -------------------------- | ---- | -------------------------- |
| 底栏 Shell Drawable 工厂        | 1108–1626                  | ~520 | **不动**（见 §6）          |
| 导航编排（adapter / ViewPager） | 139–200, 418–509, 887–1020 | ~270 | **删除**（§2.3）           |
| 生命周期 / 重建 / 主题 / 背景   | 227–420, 694–850           | ~350 | 保留，少一处 Fragment 遍历 |
| 隐私协议 / 更新 / 备份 / 剪贴板 | 563–700, 1627–1768         | ~280 | **不动**                   |
| 状态字段与其余                  | 其余                       | ~350 | 部分收进 `MainNavState`    |

### 1.3 五个 Tab 的宿主职责清单

「弹窗」一列区分两件事：**已在 Compose 内**（随 Screen 走）与**共享 View 弹窗**（需有人拉起）。
按 §0 第 1 条，共享弹窗本体不动，只把拉起权换到 Activity。

| 宿主                 | launcher                | 已在 Compose 的弹窗            | 共享 View 弹窗                                                                                                                       | 平台动作                             |
| -------------------- | ----------------------- | ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------ |
| `BookshelfFragment1` | 导入书单、导出书单（2） | 布局配置                       | `GroupManageDialog` / `AppLogDialog` / `GroupEditDialog` / `NumberPickerDialog` / `WaitDialog` / 两个 `alert{}`                      | 6 个 `startActivity`、`upToc` 回抛   |
| `HomepageFragment`   | —                       | —                              | —                                                                                                                                    | 2 处 `appDb.rssSourceDao.has()` 校验 |
| `ExploreFragment`    | —                       | 分组条 / 单源下拉              | `TextDialog`×2 / `PhotoDialog`×2 / `GroupSelectDialog` / `ExploreKindQueryDialog` / `NumberPickerDialog`×2 / `BlockRuleConfigDialog` | 11 个 observe、`compressExplore`     |
| `RssFragment`        | 编辑订阅源（1）         | 排序 / 目录弹层                | `ReadRecordDialog`×2 / `VariableDialog` / `NumberPickerDialog` / `BlockRuleConfigDialog`                                             | 10 个 observe、菜单 4 项             |
| `MyFragment`         | —                       | **全部**（`MySettingsDialog`） | —                                                                                                                                    | 服务启停、剪贴板、15 个跳转          |

**结论**：真正需要新写的 Compose 弹窗只有 **3 个**——书架的「通过 URL 添加书籍」「导入书单」两个
`alert{}` 表单，以及发现页的错误提示 `TextDialog`（可换 `ShAlertDialog`）。
其余全是跨页共享件，改动量在「拉起权换宿主」，不在「重写 UI」。这条直接决定阶段 1 的工期。

### 1.4 导航映射现状

```
idBookshelf  = 0      // 书架的"虚拟 id"
idBookshelf1 = 11     // 同一个书架页的"真实 id"，只为让 getItemPosition 认出来
idExplore    = 1
idRss        = 2
idMy         = 3
idHomepage   = 4

realPositions = arrayOf(idHomepage, idBookshelf, idExplore, idRss, idMy)  // 按 AppConfig.navItemOrder 重填
```

- 底栏顺序与显隐由 `AppConfig.navItemOrder` + `showHomepage` / `showDiscovery` / `showRSS` 决定，
  `upBottomMenu()` 每次重算 `realPositions` 与 `bottomMenuCount`，然后 `adapter.notifyDataSetChanged()`
  靠 `getItemPosition` 返回 `POSITION_NONE` 强制重建页面。
- `idBookshelf1` 的存在纯粹因为 `getItemPosition` 要按类型判「这一页还是不是它」——
  书架是唯一会随分组变化的页面，故用 `0` 占位、`11` 标识真实页面。
- 换 Compose 后这一整套塌缩成：`pages = List<MainPage>`，顺序变即重组，**双 id 特判消失**。

> 变更注记（2026-10-28，阶段 0）：上面这套映射与 `realPositions` 已删除，换成
> `MainPage` 枚举 + `MainNavState.pages`。本节保留作改动前的口径记录。

### 1.5 底栏（原计划不动，2026-11-07 已收进 Compose）

- 导航项：`MainBottomBar`（Compose，2026-10 已完成），状态由 `BottomBarState` 传入，宿主只算不画。
- 玻璃 / 磨砂 / 实色 Shell：~~`StableLiquidGlassView` + 5 个 Drawable 工厂（~520 行）~~ 已删除，
  改由同一棵 composition 内的 Haze 绘制（`ui/main/compose/BottomBarHaze.kt`），见文件顶部追加说明。
- 页面底部让位走 `LocalBottomBarPadding`（`MainRoot` 按实测底栏几何 `occupiedHeight` 下发，
  各 Screen 作为默认参数读取），与材质层实现无关。

### 1.6 重建路径（最硬的约束）

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    if (savedInstanceState != null && !intent.getBooleanExtra(EXTRA_FRESH_RESTART, false)) {
        super.onCreate(null)
        restartFresh()   // 清任务 + 全新启动，换一个实例
        return
    }
    super.onCreate(savedInstanceState)
}
```

也就是说：**本页任何系统重建（旋转 / 深色模式 / 字体缩放 / 主题变更）都不复用实例**，
而是 `FLAG_ACTIVITY_CLEAR_TASK` 起一个新的。原因是原地 `recreate()` 后 Compose 会冻结
（证据链见 `docs/archive/主题列表应用主题后UI卡死根因分析.md` §15）。

对迁移的三条直接影响：

1. **`rememberSaveable` 基本无用**。新实例没有 `savedInstanceState`，pager 位置只能靠
   进程级静态 `lastTabFragmentId`（`companion object`）+ `initialPage` 显式恢复，与现状同口径。
2. **`ContentTransition` / `ThemeTransition.generation` 那套语义必须原样保留**
   （`contentTransitionGeneration` / `bottomBarTransitionGeneration` 两个代数键）。
3. **旋转 / 日夜切换是独立验证项**，不是「顺带测一下」——它走的是全新实例路径。

## 2. 目标形态

### 2.1 文件结构

```
ui/main/
├─ MainActivity.kt        VMBaseActivity 宿主：底栏 Shell、生命周期杂项、MainNavState、EventBus 上提
├─ MainBottomBar.kt       不动
├─ MainNavState.kt        导航状态（页面列表 / 选中 id / 页位 / 底栏高度），@Stable    ← 阶段 0 已建
├─ MainPage.kt            页面枚举：Homepage / Bookshelf / Explore / Rss / My（替代 5 个 id 常量）← 阶段 0 已建
└─ compose/
   ├─ MainScreen.kt       AppScaffold + HorizontalPager(items = pages) + CompositionLocal 下发底栏高度
   ├─ MainActions.kt      平台操作集合：弹窗拉起、launcher、跳转、toast（按页分组）
   └─ MainPagerState.kt   页位恢复（读 lastPage）、重复点击回顶信号
```

> `compose/` 子目录已随阶段 1 批次 A/B 建立，现有 `MainActions.kt`；
> 页面专属弹窗**不放这里**（书架的 `AddBookByUrlDialog` / `ImportBookshelfDialog` /
> `BookshelfLayoutConfigDialog` 都在 `ui/main/bookshelf/style1/`），
> 与「业务弹窗跟页走、通用层只放宿主级件」的分层一致。
> `MainPagerState` 的「页位恢复」暂时仍由 `MainActivity` 的静态 `lastPage` 承担
> （与旧版 `lastTabFragmentId` 同位置），换容器时一并落地。

各 Tab 的 `Screen`（`BookshelfScreen` / `HomepageScreen` / `ExploreShowScreen` / `ModernRssContent` /
`MySettingsScreen`）**不动**，只换调用方：从「Fragment 里 `setContent { XxxScreen(...) }`」
变成「`MainScreen` 的 pager 分支里直接 `XxxScreen(...)`」。

### 2.2 状态与下发

现状是**反向推送**：Activity 算出底栏高度，遍历 `fragmentMap` 调 `updateMainBottomPadding()`。
换成：

```kotlin
val navState = remember { MainNavState(...) }   // 或从 MainViewModel 暴露
CompositionLocalProvider(LocalMainNavState provides navState) {
    HorizontalPager(state = pagerState) { index -> pageContent(navState.pages[index]) }
}
```

- 底栏高度：`navState.bottomPaddingPx` 由 Activity 在 Shell 布局完成后写入，各 Screen 从
  `LocalMainNavState` 读。**`MainFragmentInterface` 可以删**。
- 重复点击回顶：`gotoTop` 变成 `navState.gotoTopTick`（现状 `BookshelfFragment1` 已经是 tick 口径，
  只需把持有者从 Fragment 挪到 `MainNavState`）。

### 2.3 换容器后的净删清单

| 项                                                                                                | 量      | 状态                                    |
| ------------------------------------------------------------------------------------------------- | ------- | --------------------------------------- |
| `TabFragmentPageAdapter`（含 `getItemPosition` / `instantiateItem` 特判）                         | ~45 行  | 阶段 2                                  |
| `PageChangeCallback` / `fragmentMap` / `adapter` 声明                                             | ~25 行  | `fragmentMap` 已在阶段 0 删；其余阶段 2 |
| `scheduleOffscreenPageLimitSteps` / `ensureFullOffscreenPageLimit` / 两个字段 / 常量              | ~60 行  | 阶段 2                                  |
| `realPositions` / `getFragmentId` / `bookshelfPosition` / `fragmentIdToMenuItemId` / 5 个 id 常量 | ~40 行  | **阶段 0 已删**                         |
| `MainFragmentInterface.kt`（整文件）                                                              | 11 行   | 阶段 2（已瘦身到 2 个成员）             |
| `refreshMainContentBottomPadding`（遍历 Fragment）                                                | ~12 行  | **阶段 0 已改为单点写入**               |
| 5 个 Fragment 壳的 `onCreateView` / `position` 构造 / 接口实现                                    | ~120 行 | 阶段 2                                  |

合计约 **310 行**的纯管道代码消失，且 `idBookshelf / idBookshelf1` 双 id 特判一并归零。
`activity_main.xml` 里的 `ViewPager` 换成一个 `ComposeView`（`content_container` 保留）。

**一个隐性收益**：`offscreenPageLimit = 4` + 「常驻不销毁」+ 「首帧 1→4 分步放开」这一整套，
本质是用 ViewPager 模拟「Compose pager 天然不销毁页面」。换掉后三个包袱一起消失，
冷启动长帧的成因也少一条。

## 3. 分阶段实施

> 每阶段结束保持可编译、可交互；前一阶段未装机验收不进入下一阶段。
> 全程不引入 `androidx.compose.material3.*`（豁免仅 `ui/theme` 桥接层 4 文件）。
> 按项目纪律：**不由 AI 编译**，只做静态核对；编译与装机验收由用户执行。

### 阶段 0：导航状态收口（不改 UI）

> **状态：已落地（2026-10-28）并编译通过（2026-11-05），待装机验收。** 实际做法见本节末「落地记录」。

目标：把散在 Activity 里的导航状态收成一个对象，为后续任何路线铺路。**这一步不改渲染**。

1. 新建 `MainNavState`：`pages: List<MainPage>` / `selectedMenuId` / `currentPage` /
   `bottomPaddingPx` / `gotoTopTick`，用 `mutableStateOf` 承载。
2. `MainPage` 枚举替代 5 个 `idXxx` 常量与 `realPositions`；`upBottomMenu()` 重算 `pages`。
3. `mainContentBottomPadding()` 的写入点从「遍历 `fragmentMap`」改为「写 `navState.bottomPaddingPx`」。
4. 5 个 Fragment 改为**读** `navState`（`LocalMainNavState` 在各自 `setContent` 里 provide），
   删掉 `MainFragmentInterface.updateMainBottomPadding` 与各 Fragment 的 `bottomPaddingPx` 字段。
5. `gotoTop` / `compressExplore` 改为读 `navState` 的 tick，删掉 `onNavItemReselected` 里的
   `fragmentMap` 查找与 300ms 双击判定（判定逻辑挪进 `MainScreen`）。
6. 验收：编译通过；5 个 Tab 切换、旋转、日夜切换、重复点底栏项回顶/收起分组全部与改动前一致。

**落地记录**

- 新增 `MainPage.kt`（枚举 + 两套 key）、`MainNavState.kt`（状态 + `LocalMainNavState`）。
- `MainPage` 携带两个 key 字段：`orderKey`（`AppConfig.navItemOrder` / `defaultHomePage`，发现页
  写作 `explore`）与 `barKey`（`NavigationBarConfig.NavItem.key`，写作 `discovery`）。两者只有
  发现页不同，是历史遗留，不能合并——合并任一侧都会让老用户偏好读不出来。
- **`idBookshelf` / `idBookshelf1` 双 id 已随之一并删除**，比原计划提前一个阶段。原计划把这件事
  放到阶段 2「换容器」，实际发现双 id 存在的前提就是 `getItemPosition` 只能拿 Int 比；页面身份
  换成 `MainPage` 后比较对象就是枚举本身，`getItemPosition` 无需再靠 `0`/`11` 区分。
  提前删掉的好处是阶段 2 的改动面变小，且避免两套身份标准并存期间产生错位 bug。
- Fragment 构造参数从 `(position: Int)` 改为 `(page: MainPage, position: Int)`，
  `position` 只为 adapter 构造服务，阶段 2 与 adapter 一同删除。
- **第 5 条的 300ms 判定未挪进 `MainScreen`**：阶段 0 还没有 `MainScreen`，判定逻辑暂留
  `MainActivity.onNavItemReselected`，只把「执行」从 `fragmentMap` 查 Fragment 改成
  `navState.requestBookshelfGotoTop()` / `requestExploreCompress()`。挪判定的工作顺延到阶段 2。
- `fragmentMap` 与 `FragmentManager.FragmentLifecycleCallbacks`（清理已销毁引用的那段）一并删除：
  它的两个消费方（遍历推内边距、按页查 Fragment）都已消失，不再有任何读者。
- `bottomBarState.selectedId` 不再是独立真源：绘制时用
  `bottomBarState.copy(selectedId = navState.selectedMenuId)` 合并，写入点只剩 `syncNavState`。
- 「我的」页与「书架」页不可隐藏（`upBottomMenu` 无条件放入），因此 `MainPage.Bookshelf` 是
  「当前页被关掉」与「默认首页配置失效」两种情况的统一兜底页，与旧版 `else -> idBookshelf` 同口径。

### 阶段 1：弹窗与 launcher 归位

> **状态：批次 A/B/C 全部落地并编译通过（2026-11-05 `assembleDebug`），待装机功能验收。**
> 实际做法见本节末「落地记录」；五组动作齐备，阶段 2（换容器）的硬前提已满足。

目标：把「拉起权」从 Fragment 搬到 Activity 的 `MainActions`，并新写 3 个 Compose 弹窗。
这是 Fragment 能退场的**唯一硬前提**。

1. 新建 `ui/main/compose/MainActions.kt`，按页分组持有回调：
   `bookshelf` / `homepage` / `explore` / `rss` / `my` 五组。
2. 新写 3 个 Compose 弹窗（**实际落在各页的 feature 包**，见下方落地记录）：
   - 「通过 URL 添加书籍」：`ShAlertDialog` + `ShInput`，替代 `showAddBookByUrlAlert` 的
     `DialogEditTextBinding` + `alert{}`
   - 「导入书单」：同上 + 「选择文件」按钮（`neutralButton` → 次按钮），替代 `importBookshelfAlert`
   - 错误提示：`ShAlertDialog` 单按钮，替代 `TextDialog("ERROR", …)` 两处
3. 3 个 launcher 迁 `rememberLauncherForActivityResult`：书架导入、书架导出、订阅源编辑。
   `HandleFileContract` 与 `ExportResultHandler` 原样复用（它们不依赖宿主类型）。
4. 共享 View 弹窗（`GroupManageDialog` / `AppLogDialog` / `GroupEditDialog` /
   `GroupSelectDialog` / `PhotoDialog` / `ExploreKindQueryDialog` / `ReadRecordDialog` /
   `VariableDialog` / `NumberPickerDialog` / `WaitDialog` / `BlockRuleConfigDialog`）：
   **本体零改动**，拉起调用从 Fragment 迁进 `MainActions`（内部走 Activity 的
   `supportFragmentManager`）。口径与书籍信息页 5 个共享弹窗一致。
5. 验收：逐个对话框打开 / 关闭 / 回填一次；导入导出书单实测一次落盘。

**落地记录**

按「一次只搬一页、每页可独立验收」切成三批。批次的划分依据不是工作量，而是**是否要先动 ViewModel**：
书架 / 发现 / 订阅三页的动作里有 `viewModel.xxx` 调用（`upToc` / `exportBookshelf` / `addBookByUrl` /
分页桥接），而这三个 ViewModel 现在都是 Fragment 作用域，必须先迁到 Activity 才能被 `MainActions` 拿到。

- **批次 A（已落地）**：新建 `ui/main/compose/MainActions.kt`（`MainActions` + 两个分组类 +
  `create(host)` 工厂），`MainActivity` 加 `val mainActions by lazy { MainActions.create(this) }`。
  接入两页：
  - `HomepageMainActions`：`onBookClick`（先查 `rss_source` 决定进 `ReadRssActivity` 还是
    `BookInfoActivity`）、`onModuleHeaderClick`（订阅源模块进 `RssSortActivity`，书源模块进
    `ExploreShowActivity`）。这两处判断要读 DAO，页面本来也做不了。
  - `MyMainActions`：`onOpenRow`（14 个跳转）、`onThemeModeChanged`（写偏好 + `ThemeConfig.applyDayNight`）、
    `onWebServiceToggle`（写偏好 + 启停服务）、`onCopy` / `onOpenUrl` / `onHelpClick` / `onExit`。
  - 两个 Fragment 改为从 `(requireActivity() as MainActivity).mainActions` 取，删掉各自
    `openRow` / `applyThemeMode` / 直接 `startActivity` 与十余条 Activity import。
- **边界口径（新增，后续批次照此判断）**：只搬「页面不该自己决定的目标」——跳转、共享弹窗、
  文件选择器、服务启停、退出。**纯配置读写与页内 UI 状态不搬**：Compose 里 `LocalContext` 就能做，
  搬过去只是换个地方写同样代码，还会让 Actions 变成配置 API 的二手转发层。因此「布局配置弹窗」
  「主题模式索引到 dropdown 下标」这类仍留在页面侧。
- **launcher 的归属改了**（与上面第 3 条不同）：3 个 ActivityResult 不迁
  `rememberLauncherForActivityResult`，改为**由宿主 `registerForActivityResult` 注册**。
  理由：导入 / 导出书单的结果处理要碰 `BookshelfViewModel` 与分组桥接（迁移后都在宿主侧），
  Compose 侧注册得把结果再回传给宿主；而 `HorizontalPager` 的页面在切页时不销毁、重建时
  整实例重启，宿主注册的生命周期反而最长。第 3 条按此口径执行。
- **批次 B（已落地）**：`BookshelfMainActions`（14 项动作）+ `BookshelfViewModel` 迁 Activity 作用域 +
  两个 launcher 迁宿主 + `WaitDialog` 跟进宿主侧；两个 `alert{}` 表单重写为 Compose 弹窗
  （`AddBookByUrlDialog` / `ImportBookshelfDialog`）。落地时按实际情况调整了四处：
  - **弹窗放在 `ui/main/bookshelf/style1/`，不是计划里写的 `compose/dialog/`**：它们是书架专属，
    与 `BookshelfLayoutConfigDialog` 同类，跟页走比跟宿主走更贴「业务弹窗不搬进通用层」的口径；
    `compose/` 只放宿主级东西（`MainActions` / `MainScreen` / `MainPagerState`）。
  - **`MainActions` 从 `by lazy` 改成构造期创建（饿汉）**：`BookshelfMainActions` 在属性初始化里
    注册两个 `registerForActivityResult`，而注册必须在宿主进入 `STARTED` 之前完成。懒加载的首次
    访问发生在 Fragment `onCreateView`（此时已 `ACTIVITY_CREATED`，晚于 `onStart`），会直接抛
    `is attempting to register while current state is STARTED`。构造期只建 lambda 与注册，不碰 View。
  - **`BookshelfMainActions` 存宿主引用、用时再取 ViewModel**：构造期 `getViewModelStore()` 还不可用
    （Activity 尚未 attach），所以 `BookshelfViewModel` / `MainViewModel` 都写成 `get() = host.xxx`。
    另外 `VMBaseActivity.viewModel` 是 `protected`，宿主为此开了个只读别名 `mainViewModel`。
  - **`WaitDialog` 归 `BookshelfMainActions` 而不是 MainActivity 字段**：它只服务这一页的两条任务
    （URL 加书 / 导入书单），进度也由宿主观察 `addBookProgressLiveData` 后转发给
    `onAddBookProgress(count)`。放 Activity 字段反而要多开三个对外方法。
- **批次 C 前半（发现页，已落地）**：`ExploreMainActions`（13 项）+ `ExploreViewModel` /
  `ExploreShowViewModel` 迁 Activity 作用域。落地时按实际情况调整了五处：
  - **两个控制器与 11 条 LiveData 桥接留在页面**（与本节开头第 5 条「合并做」的结论一致）：
    控制器是页内对象，观察搬到宿主就要再开一路「宿主 → 页面」下发；等阶段 2 页面整体挂进
    pager、控制器改用 `rememberCoroutineScope()` 时一起改，避免同一段代码写两遍。
  - **分类查询弹窗的回调落在宿主**：`ExploreKindQueryDialog` 靠 `parentFragment as?` →
    `activity as?` 找接收方，宿主拉起时上级 Fragment 为空，所以 `MainActivity` 实现
    `OnKindSelected` 并转给 `ExploreMainActions.onOpenExplore`。同理「全部加入书架」的
    `GroupSelectDialog.CallBack`（`upGroup`）也落宿主，请求码校验放在 Actions 里，
    宿主的 `upGroup` 只做无条件转交。
  - **屏蔽规则弹窗带一个出参**：`onShowBlockRule(onShowProgressChanged)`——「显示屏蔽进度」
    要落到页内控制器，宿主不该知道谁在画加载条，所以回调由调用方传进去。
  - **错误提示换页内 `ShAlertDialog`**：两处 `TextDialog("ERROR", …)` 改成页面里的
    `errorMessage` 状态 + 单按钮弹窗，标题用 `R.string.error`（不再是硬编码 "ERROR"）。
  - **「置顶书源」没搬**：纯 ViewModel 调用，不涉及宿主能力，留在页面（删除要宿主弹确认，所以搬了）。
- **批次 C 后半（订阅页，已落地）**：`RssMainActions` + 3 个 VM 迁宿主作用域 + 编辑订阅源的
  launcher + 阅读记录 / 源变量 / 屏蔽规则 / 跳页等共享弹窗。落地时按实际情况调整了六处：
  - **`ReadRss.readRss` 补了一条宿主对称重载**：Fragment 版内部用
    `fragment.viewLifecycleOwner.lifecycleScope`、`fragment.showDialogFragment(...)`，
    换容器后没有 Fragment 可传。新增 `readRss(AppCompatActivity, RssArticle, RssSource?)`
    与配套的私有 `readNoHtml`，逐分支对齐 Fragment 版（写阅读记录 → 网页 / 视频 / 内容规则）。
    第三个参数不设默认值，避免与既有两参数 `readRss(activity, RssReadRecord)` 产生类型歧义。
  - **`VariableDialog.Callback` 落在宿主**：它按 `parentFragment as?` → `activity as?` 派发，
    宿主拉起时上级 Fragment 为空。`MainActivity` 实现接口并转给 `RssMainActions.onVariableChanged`；
    写回时按弹窗回传的 `key` 校验记账的源，避免弹窗打开期间又拉起另一个源时写错对象。
  - **编辑订阅源保留两条路径**：旧版条目菜单直接跳（不回结果），新版三点菜单走 launcher
    （保存后要重载当前源的分类与文章）。后者在 Actions 里记账一个 `onEdited` 回调，执行后清空；
    `restartFresh` 会连宿主与整个 `MainActions` 一起重建，旧回调自然丢弃，不会滞留页面控制器。
  - **屏蔽规则弹窗带 3 个入参**：源地址、原始文章列表、规则改完的重载回调，都是
    `ModernRssController` 的页内数据，由页面传入；宿主只负责拉起共享弹窗。
  - **3 条 LiveData 桥接与控制器留页面**（与前半同口径，跟阶段 2 第 5 条合并）。
    **已知偏差**：VM 抬到宿主后，粘滞的 `loadErrorLiveData` 在 adapter 以 `POSITION_NONE`
    重建 Fragment、观察者重新注册时会重发一次旧错误；当前 `offscreenPageLimit` 让 5 个壳常驻，
    只有底栏显隐/顺序变化才触发。阶段 2 改「宿主观察 → 写状态」时一并消掉。
  - **置顶 / 禁用订阅源没搬**：纯 ViewModel 调用，不涉及宿主能力（与发现页「置顶书源」同口径）；
    删除搬了，因为要宿主弹二次确认。
- 未搬的一律在 `MainActions` 的 KDoc 里写明原因，不留在代码里当"以后再补"的隐性债。

### 阶段 2：换容器

> **状态：已落地并编译通过（2026-11-05 23:37），待装机验收。**
> 实际做法与偏差见本节末「落地记录」。

目标：删 Fragment，`ViewPager` → `HorizontalPager`。

1. `activity_main.xml`：`content_container` 里的 `ViewPager` 换成 `ComposeView`。
2. 新建 `MainScreen`：`AppScaffold` + `HorizontalPager`，
   `rememberPagerState(initialPage = restoredIndex, pageCount = { pages.size })`。
   `restoredIndex` 读静态 `lastPage`（阶段 0 已由 `lastTabFragmentId` 改成页面身份）+ `defaultHomePage` 兜底。
3. pager 切页 → `navState.currentPage` / `navState.selectedMenuId` 同步（阶段 0 已有 `syncNavState`
   的等价逻辑，搬进 `MainScreen` 即可）；反向（点底栏）→
   `pagerState.scrollToPage(index, animated = false)`（现状就是无动画跳页，保持一致）。
   同时把 `onNavItemReselected` 里遗留的 300ms 判定一并搬进来。
4. EventBus 上提：`observeEventSticky<String>(EventBus.WEB_SERVICE)` 与
   `observeEvent<Boolean>(EventBus.DEBUG_MODE_CHANGED)`（现状在 `MyFragment`）搬到
   `MainActivity.observeLiveBus()`，写进 `navState` 的字段。
5. `ExploreFragment` 的两个控制器改造：
   - `ExploreKindsController` 构造参数 `scope: CoroutineScope` 从 `viewLifecycleOwner.lifecycleScope`
     改为 pager 页面的 `rememberCoroutineScope()`；
   - `modernController` 的 11 个 LiveData 桥接改为 `MainActivity` observe 后写状态
     （与 `MyFragment` 的 `uiState` 同口径），或 Screen 侧用 `collectAsState` 直读 ViewModel。
6. 删 `MainFragmentInterface`、`TabFragmentPageAdapter`、`offscreenPageLimit` 全套（§2.3）。
   `fragmentMap` 已在阶段 0 删除，此处不必再处理。
7. 验收：见 §5。

**落地记录**

- **容器**：`activity_main.xml` 的 `ViewPager` 换成 `main_compose_view`（`ComposeView`），
  `initView()` 里 `setContent { MainScreen(...) }`，策略沿用
  `DisposeOnViewTreeLifecycleDestroyed`。底栏 Shell、玻璃采样源 `content_container`
  与背景写入链全部不动。
- **没用 `AppScaffold`**（与 §2.1 的计划不同）：它的 KDoc 明确「嵌在 View 体系中的
  ComposeView 片段不适用」——不画背景、不叠 insets，而这里顶栏在各 Page 内部、
  底栏在外层 FrameLayout，套 Scaffold 只多一层无用的 Column。`MainScreen` 改为
  `LegadoTheme` + `CompositionLocalProvider(LocalMainNavState)` + 裸 `HorizontalPager`。
- **页内状态改造成宿主持有的 `XxxPageState`**，5 个页面各写一个 `XxxPage.kt`
  （状态类 + `@Composable` 渲染函数），旧 Fragment 文件删除。状态、控制器、事件订阅、
  Flow 收集都在宿主生命周期里，页面滑出视口被销毁只是重画 UI——这才是
  `offscreenPageLimit = 4` 与首帧 1→4 分步放开那套管道能整体删掉的前提，
  而不是「Compose pager 天然不销毁页面」。
- **`XxxPageState` 成员可见性口径**：状态类本身是 `public`（宿主用 `public val` 持有），
  但 Page 要读写的成员若其类型是模块内 `internal`（`BookshelfPageBridge` /
  `BookshelfActions` / `ExploreSourceActions` / `RssSourceActions` /
  `MySettingsUiState` / `MySettingsAction`），成员必须显式写 `internal`：
  写 `private` 则 Page 读不到，裸 `public` 会被 Kotlin 判为「public 签名暴露 internal 类型」。
  同模块内 Page 与 `MainActivity` 照常可访问，类型本身的可见性不放宽。
  阶段 2 首轮编译报的 6 条错误全部来自这里。
- **导航同步在 `MainPagerState.kt`**：宿主拿不到 `PagerState`，点底栏 / 返回键 /
  默认主页改用 `navState.requestPage(page)` 发带序号的信号，由 `MainScreen` 消费后
  `scrollToPage(0)` 式无动画切页；pager 稳定后 `settledPage` 回写宿主 `syncNavState`。
  「请求」与「pages 重排按 `currentPage` 身份对齐」合成同一个 `LaunchedEffect`，
  避免两条 effect 在同一次显隐变化里互相拉扯；消费后 `clearPageRequest()` 清空陈旧请求。
  `upBottomMenu()` 刻意不发请求，否则首屏会把 recreate 记住的那一页拉回默认书架。
- **300ms 重复点击判定留在宿主**（与第 3 条计划不同）：底栏是另一个 `ComposeView`
  的 composition，与 `MainScreen` 不共享 `remember` 状态，搬进去反而要再开一路
  跨 composition 信号。执行仍是发 `navState` 的 tick，页面自己读。
- **EventBus 两条订阅上提宿主**：`WEB_SERVICE`（粘性）与 `DEBUG_MODE_CHANGED`
  从「我的」Fragment 搬到 `MainActivity.observeLiveBus()`，写进 `MyPageState` 的
  `uiState` 而不是 `navState` 字段——它们只服务这一页，塞进导航状态会污染语义。
- **LiveData 桥接改挂宿主生命周期**：发现页 10 条、订阅页 3 条从
  `.observe(fragment)` 改成 `.observe(host)`，只在 `PageState` 初始化时注册一次。
  阶段 1 记下的「粘滞 `loadErrorLiveData` 在壳重建时重发旧错误」偏差随之消失。
- **`ExploreKindsController` 的 WebView 生命周期改由宿主转发**：
  `onHostResume` / `onHostPause` / `onHostDestroy` 对应旧 Fragment 的
  `onResume` / `onPause` / `onDestroyView`，由 `MainActivity` 三个生命周期回调调用；
  作用域也从 `viewLifecycleOwner.lifecycleScope` 换成 `host.lifecycleScope`。
  **待装机确认**：页面滑出视口时 WebView 不再随视图销毁，只在 Activity 暂停 / 销毁时
  pause / release，切 Tab 期间仍常驻；若有后台耗电或旧组合引用滞留，
  需要再给页面可见性加一路 `DisposableEffect`。
- **`beyondViewportPageCount = 1`**（与 `TocScreen` 同口径），不是 `pages.size - 1`：
  首屏只组合当前页与相邻页，冷启动不再有「5 页一起首次布局」的长帧。
  **已知行为差异**：跨 2 页以上切换时远处页面会重组，列表滚动位置可能丢失；
  切 Tab 往返首屏数据不会重拉（ViewModel 与 Flow 都在宿主），这条留待装机验收判断
  是否需要改成全常驻或给 Screen 内部状态加 `rememberSaveable`。
- **`setEdgeEffectColor(primaryColor)` 无 Compose 等价物**，按 §4 既定偏差直接删除；
  `observeBookshelfTagSource` 是 `Fragment` 扩展，为书架新写一个
  `LifecycleOwner` 版 `observeBookshelfTagSourceOnHost`（另起名字避免扩展解析歧义）。
- **净删**：5 个 Fragment 壳、`MainFragmentInterface.kt`、`TabFragmentPageAdapter`、
  `PageChangeCallback`、`offscreenPageLimit` 阶梯三件套与两个常量。
  `fragment_explore.xml` / `fragment_rss.xml` 等旧布局留到阶段 3 清理。

### 阶段 3：删旧与收尾

1. 零引用后删除 5 个 Fragment 文件；`activity_main.xml` 里 `app:menu` / `app:itemActiveIndicatorStyle`
   等 `BottomNavigationView` 遗留属性一并清掉（它们是 ComposeView 上的无效属性）。
2. `MainActivity` 补 KDoc：写明为什么底栏 Shell 留在 View 层、为什么重建走 `restartFresh`。
3. `Compose重写方案.md` §5 迁入「已完成」、§6 A 类表格里 `MainActivity` 一行改写为已完成并指向本文件。
4. 全量走查：5 个 Tab × 〔冷启动 / 旋转 / 日夜切换 / 后台回前台 / 主题重建〕。

> **状态：已落地并编译通过（2026-11-06），待装机验收。** 实际做法见本节末「落地记录」。

**落地记录**

- 第 1 项里的「删除 5 个 Fragment 文件」已在阶段 2 完成，阶段 3 接手的是资源与属性收尾。
- **只删两个真死布局**：`fragment_explore.xml` / `fragment_rss.xml` 是旧发现页 / 订阅页
  Fragment 的 ComposeView 宿主，阶段 2 后 `R.layout.*` 零引用、内部 id 也无代码引用；
  `fragment_rss_articles.xml` 仍被 `RssArticlesFragment` / `RssFavoritesFragment` 使用，
  `fragment_web_view_login.xml` 仍被 `WebViewLoginFragment` 使用，两者保留。
- **`res/menu/main_bnv.xml` 不能删**：清掉 `app:menu` 后它看似零引用，但它是 5 个
  `R.id.menu_*` 的唯一定义源（`MainPage` / `NavigationBarConfig` / `MainNavState` 都在用），
  删掉会直接编译失败。已在 `activity_main.xml` 注释里写明，避免后续当死资源误删。
- **容器属性**：`activity_main.xml` 底栏 `ComposeView` 上三个 `BottomNavigationView` 遗留属性
  （`app:menu` / `app:itemActiveIndicatorStyle` / `app:labelVisibilityMode`）连同 `xmlns:app` 清掉；
  `android:background` / `minHeight` / `tools:ignore` 是 View 标准属性，保留。
- **死代码**：零消费方的 `Fragment.observeBookshelfTagSource` 扩展与
  `androidx.fragment.app.Fragment` import 一起删，机制 KDoc 合并进宿主版
  `observeBookshelfTagSourceOnHost`。`readRss(fragment: Fragment, …)` 重载**保留**：
  `RssArticlesFragment` / `RssFavoritesFragment` 仍在调用，它服务的是别的页面而不是主界面。
- **KDoc 收口**：`MainActivity` 补类级 KDoc，集中说明「底栏 Shell 为什么留在 View 层」
  与「重建为什么走 `restartFresh`」；`activityViewModels()` / `onCreateView` /
  「由 Fragment 下发」/ 已删 XML 文件名等过时措辞统一改成宿主持有 `PageState` 的形态。
- **全量走查（静态部分已过）**：5 个 `XxxPage` 签名与 `MainScreen` 分支一致；`ui/main` 零
  `material3` 导入；`MainFragmentInterface` / `TabFragmentPageAdapter` / `offscreenPageLimit` /
  `viewPagerMain` / 5 个 `*Fragment` 壳代码零命中（只剩 KDoc 历史名称）；改过的 kt 文件括号
  配平、零重复与零未使用 import、零全角引号；`activity_main.xml` 可解析。
  行为部分（5 Tab × 冷启动 / 旋转 / 日夜切换 / 后台回前台 / 主题重建）仍需装机跑。

## 4. 风险台账

| 风险                                                                         | 等级   | 缓解                                                                                                                                          |
| ---------------------------------------------------------------------------- | ------ | --------------------------------------------------------------------------------------------------------------------------------------------- |
| 换容器动到 `restartFresh` 链路，Compose 冻结缺陷复发                         | **高** | 阶段 2 单独一次装机验收，不与其它改动捆提交；`ContentTransition` 的代数键语义原样保留；先跑「切主题 → 重启 → 列表是否还活着」这条最敏感的用例 |
| 旋转 / 日夜切换走全新实例，`rememberSaveable` 全部失效                       | **高** | pager 位置显式 `initialPage`；Screen 内部已有的 `rememberSaveable`（滚动位置、折叠集合）保持原样，不依赖宿主                                  |
| `ExploreShowViewModel` 等 3 个 ViewModel 现挂在 Fragment 作用域              | 中     | 阶段 2 前先统一改 `activityViewModels` 或直接引到 `MainActivity`；`HomepageFragment` 已有先例（KDoc 写明改作用域是为了防止 pager 销毁时被清） |
| `ExploreKindsController` 的内联 WebView 生命周期由 `viewLifecycleOwner` 兜底 | 中     | 改 `rememberCoroutineScope()` 后需确认组合销毁时 WebView 真的 release；`ExploreKindsController` 内部若有 `onDestroy` 钩子要一并迁移           |
| `setEdgeEffectColor(primaryColor)` 无 Compose 等价物                         | 低     | 边缘效果为系统默认色，视觉上略偏离主题；记录为既定偏差，不为它引入自定义 overscroll                                                           |
| 底栏顺序/显隐变化时 `pages` 重排，pager 页位错位                             | 中     | 换 Compose 后改为按 `MainPage` 查下标（不是按下标存 id），`navState.currentPage` 随 `pages` 重算；这是双 id 特判消失带来的净收益，要一次做对  |
| 5 个 Fragment 里的 `requireActivity() as? AppCompatActivity` 强转            | 低     | 迁进 `MainActions` 后由 Activity 自身持有，强转消失                                                                                           |
| `WaitDialog` 是 View 对话框且依赖 `viewModel.addBookJob` 取消                | 中     | 阶段 1 保留 `WaitDialog`（宿主级单例），只把持有者从 Fragment 挪到 Activity；不改成 Compose 遮罩                                              |

## 5. 验证口径

1. **编译**：`assembleDebug` 已通过（用户执行，2026-11-05 22:37，阶段 0/1）；
   `compileAppSandboxDebugKotlin` 已通过（2026-11-05 23:37，阶段 2）；
   阶段 3 编译已通过（用户执行，2026-11-06），四个阶段编译全绿。
2. **静态**（不编译时）：括号配平；`grep -r "androidx.compose.material3" ui/main` 为空；
   `ui/main/**` 内 `MainFragmentInterface` / `TabFragmentPageAdapter` / `offscreenPageLimit` /
   `viewPagerMain` / 5 个 `*Fragment` 壳**代码零命中**（只剩 KDoc 历史名称；
   `RssSortActivity` 与 `RssFavoritesActivity` 各自的同名内部 adapter 不受影响）。
   阶段 2 已按此口径核对通过。
3. **行为对照**（阶段 0、2 各一轮）：
   - 5 个 Tab 逐个进出，顶栏、列表滚动位置、分组态正常
   - 底栏重复点击：书架回顶、发现页收起展开的分组
   - 返回键：非书架页 → 回书架；书架页 → 双击退出提示
   - 底栏高度：内容不被底栏遮挡（尤其悬浮圆角布局与隐藏布局两种 `layoutMode`）
4. **重建专项**（最容易坏）：
   - 旋转；深浅模式切换；切换主题（走 `restartFresh`）；后台 30 分钟后回前台
   - 每次重建后：停在上次所在 Tab、列表有数据、无空态卡死
5. **装机验收清单**：导入书单、导出书单、通过 URL 加书、发现页错误提示、订阅源编辑、
   全部共享弹窗各打开一次。
6. **门禁**：`ui/main/**` 不在 `docs/help-doc-sync/map.json` 的 glob 内，`help-doc-sync` 应自动跳过；
   若改了 `help/**` 需补文档。prettier 只碰 md。

## 6. 范围外（明确不做）

- ~~**底栏玻璃 / 磨砂 / 实色 Shell**（`StableLiquidGlassView` + ~520 行 Drawable 工厂）~~
  当时判断它要实时采样整页内容做模糊、Compose 没有等价原语。**2026-11-07 已推翻并在 Compose 内落地**：
  Haze 的 `hazeSource` 挂在同一棵 composition 上（`ui/main/compose/BottomBarHaze.kt`），
  壁纸与页面内容都能采到；旧 Shell 与 Drawable 工厂已删除。见文件顶部追加说明。
- **`BlockRuleConfigDialog`**（1760 行，发现页与订阅页共用），单独立项。
- **`MainViewModel`**（321 行更新队列 / 信号量 / 缓存），与 UI 无关，零改动。
- **5 个 Tab 的 Screen 内部实现**（`BookshelfScreen` / `HomepageScreen` / `ExploreShowScreen` /
  `ModernRssContent` / `MySettingsScreen`），只换调用方。
- **引入 navigation-compose**。项目现无该依赖；5 个平级 Tab 用 pager + state 更直接，
  加 graph 只多一层间接。
- **`ShBottomBar`**：全仓零调用方的死代码，本计划不复活、不删除（删它属另一件事）。
- 各 Tab 页面本身的 UI 评审与重设计。
