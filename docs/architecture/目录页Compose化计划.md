# 目录页（TocActivity）整页 Compose 化计划

> `TocActivity`（原 ViewPager + 双 Fragment + 双 Adapter + 6 个 XML）整页迁移为 Compose，
> 沿用书籍信息页已跑通的 **Activity 宿主 + Screen + Controller + Actions** 四件套口径。
> 通用迁移口径（三阶段、组件对照、Review 清单）见
> [Compose重写方案.md](Compose重写方案.md) 与 `docs/project-rules/compose/`。
>
> **进度（2026-10-24）**：阶段 0~4 代码已完成，**待编译验证**。
> 宿主 `TocActivity` 改 `BaseComposeActivity`（保留文件导出 / `TxtTocRuleDialog.CallBack` /
> `setResult+finish`），新建 `compose/` 下 6 个文件；`ShTopBar` 新增 `contentLayout`
> 加法参数（默认 null 保旧行为）并由 `PageTopBar` 透传；旧 4 个类 + 6 个 XML 已删，
> `TocViewModel` 的两个回调桩连带两个接口一并删除。

## 0. 已确认口径（2026-10-24 用户定）

| #   | 决策点       | 结论                                                                                                                                                                                                       |
| --- | ------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | **tab 位置** | **顶栏行内**，用 `ShLineTabs`（等宽两档「目录 / 书签」），最贴近旧版 `TabLayout` 嵌 `TitleBar` 的形态（2026-10-26 曾随其余消费方短暂换成 `ShTabs`，当天改回 line：顶栏行内窄区放灰槽分会挤占两侧图标空间） |
| 2   | **搜索框**   | **常驻**，显示在顶栏下方独立一行（`AppSearchBar`），不收进溢出菜单——目录页翻找更顺手                                                                                                                       |
| 3   | **章节长按** | **保留**现有「`longToastOnUi` 全标题」行为，不换底部弹窗                                                                                                                                                   |
| 4   | **横屏**     | **不做专门布局**，与旧版一致（旧版目录页本就没有 `layout-land`）                                                                                                                                           |

**第 2 条的一个连带决定**：搜索词全局一份（存在 `TocController.searchKey`，与旧
`TocViewModel.searchKey` 同口径），切 tab 后**按当前 tab 重新查询**——旧版是切 tab 不重查，
于是「搜索框里留着关键词、另一 tab 却显示未过滤数据」。新版修掉这个不一致。

## 1. 现状摸底

### 1.1 文件清单

| 文件                                   | 行数 | 职责                                                                                                                                                  | 迁移后                                                                                  |
| -------------------------------------- | ---- | ----------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `ui/book/toc/TocActivity.kt`           | 256  | `VMBaseActivity` + `TxtTocRuleDialog.CallBack`；ViewPager 装配、options menu（SearchView + 三组 `setGroupVisible` + 8 个 `isChecked`）、导出 launcher | **改造为宿主**                                                                          |
| `ui/book/toc/TocViewModel.kt`          | 154  | `bookData` LiveData、`chapterListCallBack` / `bookMarkCallBack` 回调桩、`reverseToc` / `upBookTocRule` / `saveBookmark(Md)`                           | **基本不动**                                                                            |
| `ui/book/toc/TocActivityResult.kt`     | 29   | 对外结果契约（5 个字段）                                                                                                                              | **不动**                                                                                |
| `ui/book/toc/ChapterListFragment.kt`   | 352  | 章节列表：卷折叠、搜索/全量分流、自动滚当前章、渐进加载提示、底栏、`openChapter`                                                                      | **删除**                                                                                |
| `ui/book/toc/ChapterListAdapter.kt`    | 374  | DiffUtil + 卷折叠过滤 + `displayTitle` 异步增量计算 + 缓存图标                                                                                        | **删除**                                                                                |
| `ui/book/toc/BookmarkFragment.kt`      | 108  | 书签 flow 收集、四个 DAO 搜索分支、点击跳章、长按弹编辑                                                                                               | **删除**                                                                                |
| `ui/book/toc/BookmarkAdapter.kt`       | 51   | 书签条目（章节名 + 原文 + 摘要）                                                                                                                      | **删除**                                                                                |
| `res/layout/activity_chapter_list.xml` | —    | TitleBar（contentLayout=view_tab_layout）+ ViewPager                                                                                                  | **删**                                                                                  |
| `res/layout/fragment_chapter_list.xml` | 83   | FastScrollRecyclerView + tv_toc_loading + ll_chapter_base_info                                                                                        | **删**                                                                                  |
| `res/layout/fragment_bookmark.xml`     | 13   | RecyclerView                                                                                                                                          | **删**                                                                                  |
| `res/layout/item_chapter_list.xml`     | 109  | 章节条目（卷箭头 / 锁 / 标题 / tag / 字数 / 缓存勾）                                                                                                  | **删**（⚠️ 旁挂方 `ChangeChapterTocAdapter` 另建 `item_change_chapter_toc.xml`，见 §5） |
| `res/layout/item_bookmark.xml`         | —    | 书签条目                                                                                                                                              | **删**                                                                                  |
| `res/menu/book_toc.xml`                | 107  | 14 项（8 checkable）                                                                                                                                  | **删**                                                                                  |
| `res/layout/view_tab_layout.xml`       | —    | TabLayout（`TitleBar` 的 contentLayout）                                                                                                              | **删**                                                                                  |

### 1.2 菜单 14 项（按 tab 分三组）

| 组                                     | 项                                                                                                                                                       | checkable |
| -------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- | --------- |
| 通用（恒可见）                         | `menu_search`                                                                                                                                            | —         |
| `menu_group_text`（本地 txt 书才可见） | `menu_toc_regex`（目录规则）、`menu_split_long_chapter`（拆分长章节 ✅）                                                                                 | 1         |
| `menu_group_toc`（目录 tab）           | `menu_reverse_toc`、`menu_use_replace` ✅、`menu_load_word_count` ✅、`menu_collapse_volume_name` ✅、`menu_show_full_chapter_name` ✅                   | 4         |
| `menu_group_bookmark`（书签 tab）      | `menu_export_bookmark`、`menu_export_md`、`menu_bookmark_search_chapter_name` ✅、`menu_bookmark_search_book_text` ✅、`menu_bookmark_search_content` ✅ | 3         |
| 收尾（恒可见）                         | `menu_log`                                                                                                                                               | —         |

合计 **8 个 checkable**（拆分长章节 1 + 目录 4 + 书签 3）。

**搜索项在 Compose 版的处理**：搜索框已常驻，溢出菜单里的「搜索」项就多余了——保留它会
和顶栏那一行重复。故 **溢出菜单放 13 项**（去掉 `menu_search`），搜索只走常驻那一行。

#### 1.2.1 溢出菜单 15 项逐条对照（装机核对手册）

代码位置 `ui/book/toc/compose/TocTopBarActions.kt`。**注意：任何时刻只能看到其中一组**，
因为目录 tab 与书签 tab 走互斥分支（`if (pageIndex == TocPageIndex)`），`menu_log` 两侧都显示。

| #   | 所在分支            | 菜单项文案（`strings.xml`）                  | 组件                            | 勾选态来源                         | 触发                                       |
| --- | ------------------- | -------------------------------------------- | ------------------------------- | ---------------------------------- | ------------------------------------------ |
| 1   | 目录 tab ∧ 本地 txt | `txt_toc_rule`（目录规则）                   | `ShDropdownMenuItem`            | —                                  | `onTocRegexClick`                          |
| 2   | 目录 tab ∧ 本地 txt | `split_long_chapter`（拆分长章节）           | `ShDropdownMenuCheckboxItem` ✅ | `book.getSplitLongChapter()`       | `onSplitLongChapterToggle()`               |
| 3   | 目录 tab            | `reverse_toc`（倒序）                        | `ShDropdownMenuItem`            | —                                  | `onReverseTocClick`                        |
| 4   | 目录 tab            | `use_replace`（使用替换规则）                | `ShDropdownMenuCheckboxItem` ✅ | `AppConfig.tocUiUseReplace`        | `onUseReplaceToggle()`                     |
| 5   | 目录 tab            | `load_word_count`（加载字数）                | `ShDropdownMenuCheckboxItem` ✅ | `AppConfig.tocCountWords`          | `onLoadWordCountToggle()`                  |
| 6   | 目录 tab            | `collapse_volume_name`（折叠卷名）           | `ShDropdownMenuCheckboxItem` ✅ | `AppConfig.tocCollapseVolumeName`  | `onCollapseVolumeNameToggle()`             |
| 7   | 目录 tab            | `show_full_chapter_name`（显示完整章节名）   | `ShDropdownMenuCheckboxItem` ✅ | `AppConfig.tocShowFullChapterName` | `onShowFullChapterNameToggle()`            |
| 8   | 目录 tab ∧ 有分卷   | `expand_all`（全部展开）                     | `ShDropdownMenuItem`            | —                                  | `controller.setAllVolumesCollapsed(false)` |
| 9   | 目录 tab ∧ 有分卷   | `collapse_all`（全部折叠）                   | `ShDropdownMenuItem`            | —                                  | `controller.setAllVolumesCollapsed(true)`  |
| 10  | 书签 tab            | `export`（导出书签）                         | `ShDropdownMenuItem`            | —                                  | `onExportBookmarkClick`                    |
| 11  | 书签 tab            | `export_md`（导出 md）                       | `ShDropdownMenuItem`            | —                                  | `onExportMdClick`                          |
| 12  | 书签 tab            | `bookmark_search_chapter_name`（搜索章节名） | `ShDropdownMenuCheckboxItem` ✅ | `viewModel.searchChapterName`      | `onSearchChapterNameToggle()`              |
| 13  | 书签 tab            | `bookmark_search_book_text`（搜索原文）      | `ShDropdownMenuCheckboxItem` ✅ | `viewModel.searchBookText`         | `onSearchBookTextToggle()`                 |
| 14  | 书签 tab            | `bookmark_search_content`（搜索摘要）        | `ShDropdownMenuCheckboxItem` ✅ | `viewModel.searchContent`          | `onSearchContentToggle()`                  |
| 15  | 两侧恒可见          | `log`（日志）                                | `ShDropdownMenuItem`            | —                                  | `onLogClick`                               |

第 8/9 项是**新增**（旧版没有）：卷折叠状态改为按书持久化后，需要一个不依赖逐个点卷头的
批量入口。两项走 `TocController`（纯 UI 状态，不经 `TocActions`），条件 `menuState.hasVolumes`——
目录里没有分卷时不出现，单本书菜单仍是 13 项。

勾选态合计 **8 个 ✅**（目录侧 5：拆分长章节 / 替换 / 字数 / 折叠卷名 / 完整章节名；
书签侧 3：章节名 / 原文 / 摘要），与旧 `book_toc.xml` 的 8 个 `checkable` 一一对应。

**自检口径**：所有 15 项的可见性与勾选态都由 `TocController.refreshMenu()` 在点开 overflow
按钮**之前**刷新一次（对应旧 `onMenuOpened`），切换开关后再各自刷新一次。所以：

- 目录 tab + **网络书** + 无分卷 → 3~7 共 5 项 + 分隔线 + 日志 = **6 项**；
- 目录 tab + **网络书** + 有分卷 → 3~9 共 7 项 + 分隔线 + 日志 = **8 项**；
- 目录 tab + **本地 txt** + 无分卷 → 1~7 共 7 项 + 分隔线 + 日志 = **8 项**；
- 目录 tab + **本地 txt** + 有分卷 → 1~9 共 9 项 + 分隔线 + 日志 = **10 项**；
- 书签 tab → 10~14 共 5 项 + 分隔线 + 日志 = **6 项**。

### 1.3 对外契约（硬约束，不可改）

`TocActivityResult.parseResult` 读 5 个字段：

```
index / chapterPos / chapterChanged / durVolumeIndex / chapterInVolumeIndex
```

调用方 4 个（都是 `registerForActivityResult(TocActivityResult())`）：
`ReadBookActivity`、`ReadMangaActivity`、`AudioPlayActivity`、`VideoPlayerActivity`。

`TocActivity` 的入参只有 `Intent.putExtra("bookUrl", ...)`。

### 1.4 章节条目规格（`item_chapter_list.xml` 逐值）

```
根 ConstraintLayout：padding 12dp、背景 ?selectableItemBackground
iv_volume_indicator  20dp、marginEnd 4dp、ic_arrow_right_fill、rotation 折叠0/展开90、tint = 文字色
iv_locked            24dp、paddingEnd 8dp、ic_lock_outline、tint secondaryText、isVip && !isPay
tv_chapter_name      0dp(占满)、singleLine = !tocShowFullChapterName、色 accent(当前章/当前卷) 否则 primaryText
tv_tag               12sp、paddingEnd 18dp、ellipsize end、非空才显示
tv_word_count        12sp、tocCountWords && 非空 && 非卷 才显示
iv_checked           24dp、padding 4dp、ic_check；已缓存 → 隐藏；当前章 → 显示 ic_check
```

字号：`tv_chapter_name` 未显式指定，走主题默认，取 14sp（`ReedenTypeScale.sm`）；
`tv_tag` / `tv_word_count` 12sp（`xs`）。

### 1.5 底栏规格（`fragment_chapter_list.xml` 的 `ll_chapter_base_info`）

```
高 wrap、背景 @color/background、elevation 5dp、gravity center_vertical、paddingLeft/Right 10dp
tv_current_chapter_info  0dp weight1 高36dp、singleLine、ellipsize middle、12sp、primaryText、可点(滚回当前章)
iv_chapter_top           36dp、ic_arrow_drop_up、primaryText、可点(滚到顶)
iv_chapter_bottom        36dp、ic_arrow_drop_down、primaryText、可点(滚到底)
```

上方是 `tv_toc_loading`（13sp、secondaryText、上下 padding 6dp、默认 gone），
由 `EventBus.TOC_PARTIAL_LOADED` / `TOC_LOAD_COMPLETE` 驱动显隐。

### 1.6 ViewModel 侧结论

`TocViewModel`（154 行）分两类：

- **数据部分复用**：`bookUrl`、`bookData`、`searchKey`、三个搜索开关、`initBook`、
  `upBookTocRule`、`reverseToc`、`saveBookmark(Md)`
- **回调桩部分可废弃**：`chapterListCallBack` / `bookMarkCallBack` 及两个接口
  （`ChapterListCallBack` / `BookmarkCallBack`）——那是 Fragment 反向注册用的，
  Compose 侧由 Controller 直接持有状态，不需要回调。迁移后**删除这两个字段与接口**，
  `startChapterListSearch` / `startBookmarkSearch` / `upChapterListAdapter` 一并删除。

## 2. 统一目标形态

```
ui/book/toc/
├─ TocActivity.kt            BaseComposeActivity 宿主（保留 HandleFileContract、
│                            TxtTocRuleDialog.CallBack、setResult + finish）
└─ compose/
   ├─ TocScreen.kt           AppScaffold + 顶栏(tabs) + 常驻搜索 + HorizontalPager
   ├─ TocTopBarActions.kt    溢出菜单 15 项（8 checkable + 全部展开/折叠，按 tab 切组）
   ├─ ChapterListPane.kt     LazyColumn + VerticalScrollbar + 加载提示 + 底栏
   ├─ BookmarkPane.kt        LazyColumn + VerticalScrollbar
   ├─ TocController.kt       状态桥接（book/章节/书签/搜索/8 勾选态/displayTitle/cacheFiles）
   │                         + 卷折叠状态（collapsedVolumes，持久化到 TocVolumeStateStore）
   └─ TocActions.kt          平台操作回调（导出 / 弹窗 / 跳章 / toast）
```

### 2.1 顶栏：tab 行内

`ShTopBar` 目前只有 `title: String`，没有中间内容槽。按口径「需要槽位先给 Sh\* 加」：

- `ShTopBar` 新增 `contentLayout: (@Composable RowScope.() -> Unit)? = null`——**非空时用它
  替换标题区**（`navigationIcon` / `actions` 两侧照旧）。默认 null 保旧行为。
- `PageTopBar` 透传同名参数。

目录页写法：

```kotlin
PageTopBar(
    title = stringResource(R.string.chapter_list), // 语义标题，视觉被 contentLayout 取代
    onBackClick = actions.onBackClick,
    contentLayout = {
        ShLineTabs(
            tabs = listOf(
                stringResource(R.string.chapter_list),
                stringResource(R.string.bookmark),
            ),
            selectedTabIndex = pagerState.currentPage,
            onTabSelected = { scope.launch { pagerState.animateScrollToPage(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
    },
    actions = { TocTopBarActions(controller, actions, pageIndex = pagerState.currentPage) },
)
```

> `ShLineTabs(scrollable = false)` 时项等宽平分（`Modifier.weight(1f)`），正好两档。
>
> **2026-10-26 变更记录**：上方示例曾短暂改为 `ShTabs`（`modifier` 随之改为
> `Modifier.weight(1f)`，顶栏中间区不能按整行宽度量，否则右侧 actions 被挤出屏幕），
> 当天改回 `ShLineTabs`——顶栏行内窄区场景线型更贴旧版 `TabLayout` 形态，灰槽轨道的
> 内边距会挤占两侧图标空间。「界面」面板 / 发现页的 tabs 仍为 `ShTabs`，书架分组栏
> 保持 `ShLineTabs`。

### 2.2 搜索：常驻一行

`AppSearchBar` 常驻在顶栏下方（顶栏 `showBackground = true` 画自己的底，搜索行独立一行不带
分隔线——与 `AllBookmarkScreen` 同款「搜索展开时显示在顶栏下方」的位置，区别只是恒显示）。

输入变化 → `controller.onSearchKeyChange(text)`：更新 `searchKey`，并**按当前 tab 分派**
（目录 → 重查章节；书签 → 重查书签），取代旧 `tabLayout.selectedTabPosition` 分支。

### 2.3 分页器

`HorizontalPager(pageCount = { 2 }, state = pagerState)`，`rememberPagerState` 自带
`rememberSaveable`，旋转后停留原页。两个 pane 的滚动位置用
`rememberSaveableLazyListState()`；卷折叠集合放 Screen 侧 `rememberSaveable`（自带
`listSaver`，照 `AllBookmarkScreen.collapsedGroups`）——这两点比旧版强（旧 Fragment 重建会丢）。

### 2.4 底栏归属

旧版 `ll_chapter_base_info` 属于 `ChapterListFragment`，即**只在目录 tab**。
Compose 版同口径：放在 `ChapterListPane` 的 `Column` 底部（`LazyColumn` 取 `weight(1f)`），
不挂 `AppScaffold.bottomBar`（书签 tab 不该有）。

旧版它用 legacy `bottomBackground` + `getPrimaryTextColor(...)`；迁移后改走
`LocalAppColorTokens` 的 `card` / `foreground`（与书籍信息页横屏底栏同款既定偏差：
legacy 色不受「编辑配色」控制）。

## 3. 分阶段实施

> 每阶段结束保持可编译、可交互；前一阶段未验证不进入下一阶段。
> 全程遵守「不引入 `androidx.compose.material3.*`」（豁免仅 theme 桥接层 4 文件）。
> 按项目纪律：**不由 AI 编译**，只做静态核对；编译与装机验收由用户执行。

### 阶段 0：宿主骨架（不改行为）

1. `ShTopBar` 加 `contentLayout` 加法参数（默认 null 保旧行为），`PageTopBar` 透传
2. `TocActivity` 改继承 `BaseComposeActivity`，**保留 `TxtTocRuleDialog.CallBack`**
3. 保留 `exportDir`（`HandleFileContract`，requestCode 1 书签 json / 2 书签 md）
4. `onActivityCreated`：`viewModel.initBook(intent.getStringExtra("bookUrl"))` + 注册
   LiveData observe；删除 binding / tabLayout / menu / searchView / ViewPager / 内部类 Adapter
5. 新增 `observeLiveBus()`：把原来 `ChapterListFragment` 里的三个事件搬到宿主
   - `EventBus.SAVE_CONTENT`（`Pair<Book, BookChapter>`）→ controller 加缓存文件名
   - `EventBus.TOC_PARTIAL_LOADED`（sticky）→ controller 显示加载提示 + 重查章节
   - `EventBus.TOC_LOAD_COMPLETE`（sticky）→ controller 隐藏加载提示
6. 建 `TocController` / `TocActions` / `TocScreen`（Screen 先占位：只渲染顶栏 tabs + 两个空 pane）
7. 验收：编译通过；进入 / 返回 / 旋转 / 后台回前台无崩溃；tab 可切换

### 阶段 1：章节列表 Pane

1. `ChapterListPane`：`LazyColumn`（`rememberSaveableLazyListState()`）+
   `VerticalScrollbar(modifier = Modifier.align(Alignment.CenterEnd))`
2. 数据查询按旧 `upChapterList` 口径搬到 `TocController.loadChapters(searchKey)`：
   - 同步 `durChapterIndex = book.durChapterIndex`
   - `end = if (isPartialLoadingBook) Int.MAX_VALUE else simulatedTotalChapterNum - 1`
   - 空搜索词 → `getChapterList`，否则 → `search`
3. 卷折叠（`collapsedVolumes: Set<Int>`）：
   - 初始折叠 = `AppConfig.tocCollapseVolumeName` 时，所有「是卷 且 下一项非卷」的项
   - 自动展开当前章所在卷
   - 切换卷 → `applyFilter()` 重算可见列表
   - **搜索态不做折叠**（`applyCollapse = searchKey.isNullOrBlank()`）
4. 条目按 §1.4 规格复刻；卷头点击 = 折叠切换；非卷点击 = `openChapter`
5. 长按：`longToastOnUi(displayTitle)`（保留旧行为）
6. `displayTitle` 增量计算：Controller 持
   `MutableStateMap<String, String>`（title → displayTitle），在
   `LaunchedEffect(chapters, useReplace)` 里从当前首可见项向两侧展开填充，
   列表项读不到就退回原 title；替换规则取自
   `ContentProcessor.get(book.name, book.origin).getTitleReplaceRules()`（走 IO）
7. 缓存图标：`LaunchedEffect(book)` 里 `BookHelp.getChapterFiles(book)` 扫一次；
   `SAVE_CONTENT` 事件增量 add；本地书 / 卷恒视为已缓存
8. 自动滚到当前章：首次加载（及每次全量刷新）后滚到 `durChapterIndex` 对应位置
9. 底栏（§1.5）：三个点击区 + 加载提示行
10. 验收：与旧版逐项对照——卷折叠/展开、当前章高亮色、tag/字数显隐、锁标、
    缓存勾、跳顶/跳底/回当前章、渐进加载提示、长按 toast

### 阶段 2：书签 Pane

1. `BookmarkPane`：`LazyColumn` + `VerticalScrollbar`；条目形态直接复用
   `AllBookmarkScreen` 的 `BookmarkItem`（章节名 + 原文 + 摘要，空则不占位）
2. 四个 DAO 分支照搬（`searchChapterName` / `searchBookText` / `searchContent` 三开关），
   `flowOn(IO).catch { 记日志 + emit(emptyList()) }`
3. 点击：`setResult(index, chapterPos)` + finish
4. 长按：宿主 `showDialogFragment(BookmarkDialog(bookmark, editPos))`
   （共享 View 弹窗，本体不迁移——与书籍信息页 5 个共享弹窗同口径）
5. 加载后滚到当前章（照旧 `scrollPos` 逻辑）
6. 验收：书签列表、三开关组合查询、点击跳章、长按编辑删除

### 阶段 3：顶栏 tab + 常驻搜索 + 溢出菜单 13 项

1. 顶栏行内 `ShLineTabs`（阶段 0 已建槽），指示条色用 `pageAccentColor()`——2026-10-26 曾短暂换成 `ShTabs`，当天改回；「界面」面板与发现页已换 `ShTabs`，书架分组栏保持 line
2. `AppSearchBar` 常驻顶栏下方
3. `TocTopBarActions`：溢出菜单 15 项（含后加的「全部展开 / 全部折叠」），按 tab 切组可见性
   （目录 tab → group_text(本地 txt 时) + group_toc；书签 tab → group_bookmark）
4. 8 个 checkable 走 `ShDropdownMenuCheckboxItem`；浮层内图标**必须显式**
   `iconTintForeground()`；顶栏图标不传 tint（吃 `LocalTopBarContentColor`）
5. 图标尺寸：走 `ShIcon` 默认 `AppIcons.md`（20dp，与 20sp 标题同档）
6. 菜单动作语义逐条对照旧 `onCompatOptionsItemSelected`：
   - `menu_toc_regex` → 弹 `TxtTocRuleDialog`
   - `menu_split_long_chapter` → 取反 + `book.setSplitLongChapter` + `upBookAndToc`
   - `menu_reverse_toc` → `viewModel.reverseToc { ... setResult(index, chapterPos=0) }`
   - `menu_use_replace` → 取反 + `clearDisplayTitle()` + 重查
   - `menu_load_word_count` / `menu_show_full_chapter_name` → 取反 + 刷新 adapter
   - `menu_collapse_volume_name` → 取反 + 重查
   - `menu_export_bookmark` / `menu_export_md` → `exportDir.launch { requestCode }`
   - 三个书签搜索范围 → 取反 + 重查书签
   - `menu_log` → `showDialogFragment<AppLogDialog>()`
7. 验收：13 项逐条比对可见性与行为

### 阶段 4：删旧与收尾

1. 零引用后删除：5 个 layout + 1 个 menu + `ChapterListFragment` / `BookmarkFragment` /
   `ChapterListAdapter` / `BookmarkAdapter`（含 `TabFragmentPageAdapter` 内部类）
2. `TocViewModel` 删回调桩（`chapterListCallBack` / `bookMarkCallBack` 两字段、
   `ChapterListCallBack` / `BookmarkCallBack` 两接口、`startChapterListSearch` /
   `startBookmarkSearch` / `upChapterListAdapter` 三方法）
3. `AndroidManifest` 无需改（仍是 Activity，只换基类）
4. 全量 UI 走查 + 四个入口（阅读 / 漫画 / 音频 / 视频）跳章回归

## 4. 风险台账

| 风险                                                                                            | 等级   | 缓解                                                                                                                                                                                               |
| ----------------------------------------------------------------------------------------------- | ------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `openChapter` 里「按 `chapterList` 反查当前卷下标与卷内序号」被顺手重写                         | **高** | **原样搬进 `TocActions.openChapter`**——视频书 `durVolumeIndex` / `chapterInVolumeIndex` 全靠它，错了静默错跳卷                                                                                     |
| `displayTitle` 在组合里同步整表计算，大目录卡顿/闪烁                                            | **高** | Controller 持 `MutableStateMap` 增量填充，列表项读不到退回原 title；替换规则取用走 IO                                                                                                              |
| 常驻搜索 + 分页器：切 tab 后旧 tab 数据与搜索词不一致                                           | 中     | 搜索词全局一份，pane 内 `LaunchedEffect(searchKey, …)` 重查（比旧版更一致，见 §0）                                                                                                                 |
| `HorizontalPager` 的 pane 在首次组合时才查询，切走再回来状态是否保留                            | 中     | 滚动位置用 `rememberSaveableLazyListState()`；折叠集合放 Screen 侧 `rememberSaveable`                                                                                                              |
| `BookmarkDialog` 是共享 View 弹窗，Compose 页调它是否合规                                       | 低     | 沿用书籍信息页口径：**弹窗本体零改动**，只改调用侧（宿主 actions 里 showDialogFragment）                                                                                                           |
| `reverseToc` 走 `BookHelp.createChapterCacheMigrator` 迁移缓存文件（重活），且结束后直接 finish | 中     | WaitDialog + `execute` 链保留；旧版刷新列表那一步在 finish 前无意义，省略并在 KDoc 注明                                                                                                            |
| 渐进加载 sticky 事件：`TOC_PARTIAL_LOADED` 在 pane 未组合时到达会丢                             | 中     | 由宿主 observe 后写进 Controller 的 Compose 状态（非一次性事件），pane 组合时读到的是最新值                                                                                                        |
| 删 `item_chapter_list.xml` 时漏掉旁挂方 `ChangeChapterTocAdapter`（换源弹窗目录列表在复用它）   | 中     | **已发生并修复**：新建专属布局 `res/layout/item_change_chapter_toc.xml`（只留适配器真正用到的 4 个 id），Binding 类名同步改。教训：删共享 XML 前 grep 要覆盖**全 `app/src`**，不能只 grep 相关包名 |

## 5. 验证口径

1. **编译**：`compileAppSandboxReleaseKotlin` 通过（用户执行）
2. **静态**（不编译时）：括号配平 + import 使用率 + 残留 grep（`androidx.compose.material3`、
   `binding.`、`BasicText` 裸用）
3. **行为对照**：阶段 1/2 逐字段比对（见各阶段验收）；阶段 3 逐菜单比对
4. **回归**：四个入口跳章；目录反转后缓存迁移；5 个开关即时刷新
5. **门禁**：`help-doc-sync` 不受影响（本页无映射文档）；prettier 只碰 md

## 6. 范围外（明确不做）

- `TocActivityResult` 契约与 4 个调用方页面
- `BookmarkDialog`（共享 View 弹窗，多页在用，单独立项）
- `TxtTocRuleDialog`（共享 View 弹窗）
- 横屏专门布局（用户已定不做）
- 书签 / 章节列表的懒加载分页改造（沿用现有 DAO 一次性查询）
