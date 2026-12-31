# UI 架构总览

> **适用范围**：`io.legado.app` 包下全部界面代码，覆盖 Compose 与 View 两套体系。
> **定位**：本文回答「当前 UI 是怎么搭起来的」——目录怎么分、页面挂在哪、颜色从哪来、组件在哪找、两套体系怎么共存。它是**导航，不是契约**：写代码的强约束见 [`docs/project-rules/compose/`](../project-rules/compose/README.md)，两者不重复维护。
> **口径**：以当前代码为准（2026-12-22 实扫）。项目 2026-12-15 起业务直用 Material 3，旧 shadcn 自绘层已撤销，本文只描述现行状态；历史迁移过程归 [`docs/archive/`](../archive/)。

## 1. 一句话概括

界面分两条承载路径：**纯 Compose 页面**继承 `BaseComposeActivity` / `BaseComposeDialogFragment`，**存量 View 页面**仍走 `BaseActivity` + ViewBinding，通过 `ComposeView` 局部嵌入 Compose。两条路径共用同一套主题色真源——应用主题的 M3 角色色，Compose 侧经 `LegadoTheme` 生成 `MaterialTheme.colorScheme`，View 侧经 `AppThemeColors` 桥折算成 `@ColorInt`，两侧同源。

## 2. 目录组织

`app/src/main/java/io/legado/app/ui/` 按功能分一级目录（35 个）：`book/`、`main/`、`config/`、`source/`、`rss/`、`download/`、`debug/`、`debuglog/`、`theme/`、`widget/`、`shwidget/` 等。与 UI 架构强相关的几个特殊目录：

| 目录                                        | 职责                                                                                                                                                                                   | 判定                                                                 |
| ------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| `ui/theme/`                                 | 主题装配与令牌层：`LegadoTheme`、`M3ThemeRoles`、`AppThemeColors`、`CommonPageColors`、`AppDimens`、`AppSpacing`、`AppIcons` 等 16 个文件                                              | 所有 Compose 内容必须在 `LegadoTheme` 内；页面不自建 `MaterialTheme` |
| `ui/widget/components/`                     | 跨页复用的 M3 组件封装与自绘积木：`M3Input`、`M3Select`、`M3Dialog`、`M3Sheet`、`M3Chip`、`M3Slider`、`AppSearchBar` 等，另有 `card/`、`dialog/`、`explore/`、`list/`、`swipe/` 子目录 | 新代码复用这里的封装，不在页面里重写同款控件                         |
| `ui/shwidget/`                              | 存量组装层（`ConfirmDialog`、`MultiChoiceDialog`、`ModalBottomSheet`、`Markdown` 等 20 个文件），历史 `Sh*` 三层的上层遗留                                                             | 仅服务未迁移的存量页；新页面不新增此目录文件                         |
| `ui/main/compose/`、`ui/book/read/menu/` 等 | 具体功能的 Compose 实现，与同目录的 View 代码并存                                                                                                                                      | 按功能就近放置，不单拉一个 `compose/` 总目录                         |

> `ui/shadcn/`（原 `Sh*` 原语层）已整体撤销。`AppBookCover`、`AppImage`、`CategoryTabs` 等未改名的组件留在 `ui/widget/components/`，属历史命名存量，不再新增 `Sh*` 前缀。

## 3. 页面承载方式

### 3.1 纯 Compose 页面

继承 `BaseComposeActivity`（当前约 51 个页面），只覆写 `@Composable fun ComposeContent()`。基类在 `setContent` 前完成主题初始化、壁纸解码与系统栏设置，统一走 `setLegadoContent { }` 包一层 `LegadoTheme + 背景 + 系统栏`。基类提供两个可覆写开关：

- `transparentWindow(): Boolean = false`——是否透出壁纸；默认不透，需透壁纸的页面显式返回 `true`。
- `onActivityCreated(savedInstanceState)`——`super.onCreate` 之后、`setContent` 之前的钩子。

`ComposeContent()` 已在 `LegadoTheme` 内，直接用 `MaterialTheme.colorScheme`。

### 3.2 Compose 弹窗

继承 `BaseComposeDialogFragment`（约 84 处引用），覆写 `@Composable fun ComposeDialogContent()`。它沿用 `BaseDialogFragment` 的窗口/墨水屏/遮罩处理，只把内容层换成 Compose，宿主布局是 `R.layout.dialog_compose_host`。**内容层直接画面板本身**（`M3Sheet` / `M3Dialog` 等），不要再加一层对话框或 `androidx.compose.ui.window.Dialog`——Fragment 自身已经是弹窗窗口。尺寸由 `BaseDialogFragment.setLayout()` 在 `onStart` 里设置。

### 3.3 存量 View 页面嵌 Compose

阅读页、主界面等未整页迁移的场景，用 `ComposeView` 挂进已有视图树。此路径有两个要点：

- **三件套兜底**：`ComposeView` 建组合时向上找 `ViewTreeLifecycleOwner` 取 recomposer。Activity / Fragment 的视图树自带；`PopupWindow` / `WindowManager` 独立窗口要用 `ui/widget/components/ComposeViewOwners.kt` 的 `installViewTreeOwnersToWindowRoot()` 沿 parent 链补标，且必须在 `showAtLocation()` **返回之后**调用（此前 `onAttachedToWindow` 尚未触发）。
- **壁纸只画一份**：`ActivityBackgroundPipeline` 决定壁纸由 decorView 还是页面自身承载。透壁纸的页面（如 `MainActivity`）在 `transparentWindow() = true` 后由页面自绘壁纸并参与 Haze 采样，窗口层不再画第二份。

主界面已收敛为单一 `ComposeView`：`MainActivity` 宿主为 `BaseComposeActivity`，`MainRoot` 作为 `ComposeContent()` 直接挂入，底栏、弹窗、Haze 都在同一 composition 内，避免跨树坐标换算。

## 4. 主题与颜色体系

### 4.1 真源与生成链

唯一颜色真源是**主题配色的主题色（seed）与 M3 角色色**（由 `M3ThemeStore` 单份存储、`ThemeConfig` 调度：在「主题设置 → 编辑配色」选一个主题色自动衍生日 / 夜整套角色色，也可逐项微调），不读取系统 Material You 动态色。生成链：

```
主题配色编辑页 M3 角色色 (M3ThemeRoles)
        │
        ├─ Compose 侧：roles.resolveColorScheme(isDark) → MaterialTheme.colorScheme（LegadoTheme 装配）
        └─ View 侧：  M3ThemeStore.appColorScheme → AppThemeColors 折算 @ColorInt
                      └─ ThemeStore 静态 getter → 存量 View 取色扩展
```

关键类型：

- `M3ThemeRoles`——角色色数据类，提供 `resolveColorScheme(isDark)`（以 seed 衍生色板 / 内置基线为底，覆盖显式角色；未设角色不再回落官方紫色基线）与 `isDark(roles, fallback)`（看 surface/background 亮度，不读系统 `uiMode`）；`fromSeed(seedHex, isDark)` 用 Material Color Utilities 的 TonalSpot 方案由单个主题色生成整套角色色。
- `LegadoTheme`——组装 `MaterialTheme` 的 `colorScheme` / `typography` / `shapes`，并在外层提供 `LocalAppFonts`（字体必须在外层提供，因为 `rememberAppTypography()` 要读它）。它接受一个可选 `colorScheme` 参数，**仅供阅读菜单 / 朗读面板等沉浸式自定义背景**传页面级色板快照，普通页面不要传。
- `AppThemeColors`——View 侧取色桥，把 M3 色板折算成 `@ColorInt`；应用级 `accent` / `bottomBackground` 偏好有覆盖值时优先。`ThemeStore` 已退化为纯静态薄桥，不再持久化任何颜色。
- `CommonPageColors`——页面级语义色出口（容器色、顶栏色、成功/警告/信息/特殊色），如 `pageCardContainerColor()` / `pagePanelContainerColor()` 取 `surfaceContainerLow`。

### 4.2 用色约定

- Compose 业务代码取 `MaterialTheme.colorScheme.*` 与语义色函数，不裸写色值、不直接 `MaterialTheme` 覆写。
- 存量 View 代码继续走 `Context` 取色扩展（`primaryColor` / `backgroundColor` 等），底层已换成 `AppThemeColors`，改桥不改调用点即可跟随主题。
- 界面图标统一用 Material Symbols Rounded（`MsIcons`，wght 400、FILL 0 描边态；`material-icons-extended` 已移除），不再依赖 Lucide 的 Compose 包；底栏语义图标（首页 / 书架 / 发现 / RSS / 我的）例外，统一走 Material Symbols Rounded 动画矢量（`NavItemIcons.kt`）。尺寸/间距/字体分别收在 `AppDimens` / `AppSpacing` / `AppTypography`。

## 5. 共享组件与复用边界

`ui/widget/components/` 是跨页复用的第一落点。M3 前缀组件是对 M3 原语的**项目级封装**（统一取色、状态层、交互与横线输入口径），不是自绘替代层：

- **输入**：`M3Input`（横线输入，基于 `BasicTextField` + `TextFieldState`）、`M3CodeInput`（语法高亮）、`M3Select`（单选/多选下拉）。
- **弹层**：`M3Dialog`、`M3Sheet`、`M3ChoiceDialog`。
- **基础**：`M3Chip`、`M3RadioGroup`、`M3Slider`、`M3PressIndication`、`AppSearchBar`。
- **自绘积木**：`card/`（玻璃卡、文本卡）、`swipe/`（滑动操作）、`explore/`（发现页分类网格）、`list/`（吸顶项）等，用于 M3 无等价能力的场景。

复用判据：同款控件被两个以上页面用到就下沉到 `ui/widget/components/`，页面里只留业务组合。命名、拆分标准与 API 契约见 [`structure.md`](../project-rules/compose/structure.md) §1/§3/§11。

## 6. View 与 Compose 的共存边界

| 维度     | 纯 Compose 页面                                     | 存量 View 页面                                  |
| -------- | --------------------------------------------------- | ----------------------------------------------- |
| 承载基类 | `BaseComposeActivity` / `BaseComposeDialogFragment` | `BaseActivity` / `VMBaseActivity` + ViewBinding |
| 内容声明 | `@Composable` 函数                                  | XML 布局 + `ComposeView` 局部嵌入               |
| 取色     | `MaterialTheme.colorScheme`                         | `Context` 取色扩展（底层 `AppThemeColors`）     |
| 主题真源 | 同一份 M3 角色色                                    | 同一份 M3 角色色                                |
| 迁移方向 | 新页面一律走这条                                    | 逐页搬成 Compose，搬完删除 XML                  |

两者长期共存，边界是**页面级**的：一个页面要么整页 Compose，要么整页 View + 局部 ComposeView，不在同一页面里混用两套导航与两套主题装配。迁移老代码时的对照清单与豁免方式见 [`migration-review.md`](../project-rules/compose/migration-review.md)。

## 7. 规范导航

写代码前按主题读对应规范（10 个文件，索引见 [`compose/README.md`](../project-rules/compose/README.md)）：

| 主题                 | 规范文件                                                                                                                                                                                    |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 现行 M3 口径（首选） | [`material3.md`](../project-rules/compose/material3.md)                                                                                                                                     |
| 目录/命名/API 契约   | [`structure.md`](../project-rules/compose/structure.md)                                                                                                                                     |
| 颜色/间距/字体/动画  | [`theme-styles.md`](../project-rules/compose/theme-styles.md)                                                                                                                               |
| 状态/事件/错误       | [`state-events.md`](../project-rules/compose/state-events.md)                                                                                                                               |
| 性能/重组            | [`performance.md`](../project-rules/compose/performance.md)                                                                                                                                 |
| 导航/Preview         | [`navigation-preview.md`](../project-rules/compose/navigation-preview.md)                                                                                                                   |
| 无障碍/测试/迁移     | [`accessibility.md`](../project-rules/compose/accessibility.md)、[`testing.md`](../project-rules/compose/testing.md)、[`migration-review.md`](../project-rules/compose/migration-review.md) |

## 8. 维护约定

- 代码永远是最终事实；发现本文与代码不符，以代码为准并顺手修正本文。
- 本文只记「现在是什么样」，不记迁移进度与一次性方案——后者归 [`docs/archive/`](../archive/)。
- 新增影响全局的 UI 基建（承载基类、主题桥、跨页组件）时，同步更新本文对应小节。
