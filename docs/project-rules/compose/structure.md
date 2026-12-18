# Compose UI 规范 — 结构、命名与 API 契约

> 原 `UI-ARCHITECTURE.md`（2026-08-19）拆分产物：§1、§2、§3、§11、§12，章节编号沿用原编号，跨文件引用按「文件名 §编号」格式书写。生效范围、执行方式、老代码策略等通用约定见 [README.md](./README.md)。
> **现行口径（2026-12-15 起）**：新代码直用 Material 3（见 [material3.md](./material3.md)）；本文件的 Sh* 分层与目录细则只描述未迁移存量页的现状。
> **最后更新**：2026-12-15（注明 M3 现行方向；Sh* 三层结构转为存量口径）

---

## 1. 目录结构规范

```
ui/
├── components/                     # 全局纯展示积木（跨 Feature 复用，无状态/无手势/无三方依赖，对外 API 稳定）〔目标态，首次落地时建；文件名仅为能力占位，实际落地命名以 `Sh*` 为准，如 AppTopBar → ShTopBar，见本节末「现状对照」〕
│   ├── AppTopBar.kt
│   ├── AppScaffold.kt
│   ├── AppListItem.kt
│   ├── AppButton.kt
│   ├── AppCard.kt
│   ├── AppEmptyState.kt
│   └── AppLoadingState.kt
├── shadcn/                        # M3 组件副本层（原 Sh* 已清零，见 material3.md）
│   ├── M3*.kt                     # 各基础控件/容器的 M3 副本（按钮/卡片/菜单/输入/面板等）
│   ├── M3Legacy*/M3Slider*        # 仅存低层类型：ButtonVariant/SliderOrientation 等
│   ├── M3TypographyStyles.kt      # m3*Style 文本样式出口
│   ├── M3PressIndication.kt       # m3PressIndication（委托 M3 ripple）
│   └── M3WindowBlur.kt            # m3FloatingBackdropColor（浮层模糊）
├── shwidget/                      # 组装层：用 Sh* 拼装出来的复合组件（弹窗、面板、操作栏等）
│   ├── DialogScaffold.kt          # 弹窗骨架（标题/正文/按钮区）
│   ├── TextInputDialog.kt         # 单行/多行输入弹窗
│   ├── CodeInputDialog.kt         # JSON/代码输入弹窗（走 ShCodeInput）
│   ├── NumberPickerDialog.kt      # 数值选择弹窗
│   ├── SearchableChoiceDialog.kt  # 长列表搜索单选
│   ├── MultiChoiceDialog.kt       # 多选
│   ├── ConfirmDialog.kt           # 二次确认
│   ├── SelectActionBar.kt         # 列表多选操作栏（全选+反选+主操作+溢出菜单）
│   └── ...                        # 2026-10-25 实测 24 个文件
├── widget/                         # 全局交互组件 & 第三方封装（带状态/手势/三方库依赖，区别于 components 的纯展示积木）
│   ├── components/                 # 新 Compose 通用组件一律进这里；可按业务域建子包归集（现有 card/ list/ dialog/ settings/ swipe/）
│   │   ├── AppImage.kt             # 图片加载统一入口（内部 Glide Drawable 链路，见 theme-styles.md §7.3）
│   │   ├── BookBottomSheet.kt
│   │   └── ...
│   ├── TitleBar.kt                 # ┐
│   ├── SearchView.kt               # │ XML 时代自定义 View 存量混存区：迁移期保留原位不动，
│   ├── ...                         # ┘ 禁止继续往这里新增（见下方硬规则）
│   ├── image/                      # 同上，存量子包（CoverImageView、PhotoView 等）
│   ├── dialog/
│   └── recycler/
├── theme/                          # 主题层：颜色、尺寸、圆角、动效参数的唯一定义处
│   ├── LegadoTheme.kt
│   ├── CommonPageColors.kt
│   ├── ComposeActivitySupport.kt
│   ├── AppDimens.kt               # 尺寸令牌 AppDimens（已建立，见 theme-styles.md §7.2）
│   ├── ComposeShapes.kt            # 圆角令牌，取自 UiCorner（已建立，见 theme-styles.md §7.2）
│   └── ...
├── config/                         # Feature 示例：配置域（book/、about/ 等其余 Feature 均按此模式组织）
│   ├── theme/
│   │   ├── legacy/                 # 子域：旧版主题配置（Screen 自包含，宿主 ThemeConfigActivity）
│   │   │   ├── ThemeConfigScreen.kt
│   │   │   └── ThemeConfigActivity.kt
│   │   ├── palette/                # 子域：主题调色板
│   │   │   ├── ThemePaletteScreen.kt
│   │   │   └── ThemePaletteActivity.kt
│   │   └── tokens/                 # 子域：主题令牌编辑（多文件组件就地归集）
│   │       ├── ThemeTokensEditScreen.kt
│   │       ├── ThemeTokenFields.kt
│   │       └── ThemeTokensEditActivity.kt
│   ├── widget/                     # Config 模块级通用组件（跨子域复用，不出 config 包）
│   │   ├── ConfigManageScaffold.kt
│   │   ├── ConfigMultiSelectActions.kt
│   │   ├── SegmentedTabRow.kt
│   │   └── ...                     # 其余管理页通用件（Card / ItemMenu / EditDialogFrame / NameDialog / Slider 等）
│   └── ...                         # 其他子域（backup/、covergallery/、coverhtml/、navbar/appearance/、compose/）
└── README.md
```

> **2026-12-17 更新**：`ui/shadcn/` 已整体删除，剩余 `M3*` 组件迁至 `ui/widget/components/`；
> `AppColorTokens` / `LocalAppColorTokens` 已删除，Compose 统一读 `MaterialTheme.colorScheme.*` / `shapes.*`。
> 下方长段结构对照含迁移前路径，按本条更新为准。
>
> **现状对照**：`AppDimens.kt`（`AppDimens`）与 `ComposeShapes.kt` 已建立，前者吸收了原 `PageDimens`（精准管理/下载管理就近定义的过渡对象已删除），后者从 `lib/theme/UiCorner` 取圆角值，与 XML 侧同源。**2026-12-15 起新代码直用 Material 3**（见 [material3.md](./material3.md)），不再把新通用组件强制收进 `ui/shadcn/`；`ui/shadcn/`（Sh* 层）只保留给未迁移存量页，新代码不再以「M3 禁用」为由新增 Sh* 包装。`ui/widget/components/` 下实际已落地的是 `AppSearchBar` / `AppScaffold` / `AppBookCover`（书籍封面）/ `AppImage`（一般图片，均走 Glide Drawable 链路）/ `BookBottomSheet` / `VerticalScrollbar` / `settings/`（设置面板与行），以及 2026-12-16 迁移落地的 M3 公共封装 `M3Button` / `M3Card` / `M3Dialog` / `M3DialogActions` / `M3EmptyState` / `M3TopBar` / `ScrollArea`（规范见 [material3.md](./material3.md) §6）等（`AppPageTopBar` 已删除，存量 Sh* 页由 `ui/shwidget/PageTopBar` + `ui/shadcn/ShTopBar` 承担）。2026-12-16 第二批命名收口在 `ui/shadcn/` 内新增 28 个同名 M3 副本（`M3Icon` / `M3Input` / `M3Chip` / `M3SettingsRow` / `M3CodeInput` / `Modifier.m3ListCard` 等），业务侧 Sh*/sh* 组件调用已清零；这批副本随后已深化为 M3 取色/排版/形状（去掉 `LocalAppColorTokens`/`ReedenTypeScale`/`LocalAppFonts`；随后卡片背景图/阴影/描边开关三项也从数据层与所有卡片组件整体删除，详见 [material3.md](./material3.md) §8），旧 Sh* 定义保留供 shadcn 包内互相依赖。Feature 内部的 Compose 组件按需归入 `ui/[feature]/[子域]/compose/`（如 `ui/main/bookshelf/compose/`、`ui/main/explore/compose/`、`ui/main/rss/compose/`）。

> 注：每个 Feature 内部还允许 `[Feature]/widget/`（模块级通用组件，如 `config/widget/`），以及更深层子域的 `components/`（Feature 私有），规则见下方硬规则。

### 1.1 三层结构：Sh\* 原语 → ShWidget 组装 → 业务实现（存量口径）

> **现行口径（2026-12-15 起）**：新页面与新组件直接使用 Material 3（[material3.md](./material3.md)），不需要经过 Sh* 层。下面三层只描述未迁移存量页的组织方式，用于维护与逐步迁移。

Compose UI 按**依赖方向**分三层，跨 Feature 复用的组件按其复用面落在不同层：

| 层                | 包路径                          | 判定标准                                                | 命名                                      |
| ----------------- | ------------------------------- | ------------------------------------------------------- | ----------------------------------------- |
| **Sh\* 原语**     | `io.legado.app.ui.shadcn`       | 不依赖其他 `Sh*` 的基础件（按钮/卡片/输入/弹窗/菜单等） | `ShXxx`                                   |
| **ShWidget 组装** | `io.legado.app.ui.shwidget`     | **用 `Sh*` 组件拼装出来的复合组件**                     | `Xxx.kt` / `fun Xxx`（**不带 App 前缀**） |
| 业务实现          | `io.legado.app.ui.<feature>...` | 业务 Screen / 业务弹窗                                  | 随业务                                    |

**判定「是否属 ShWidget」的实测办法**：

```bash
grep -c "io.legado.app.ui.shadcn" <文件>   # >0 且是通用组件（非业务 Screen/Dialog）即归入
```

2026-10-25 实测：`ui/shadcn/` 60 个文件、`ui/shwidget/` 24 个文件，合计 84。

**硬规则（补）**：

- 存量 `ui/shwidget/` 里的组件**只准依赖 `ui/shadcn/` + `ui/theme/`**，不得引用任何 Feature 包；新 M3 页面不在此列。
- 业务弹窗**不搬进 `ui/shwidget/`**：即使它用了 `Sh*`（如 `CustomHelpDocManageDialog` / `SourceInfoDialog` / `BackupSelectorDialog`），它仍是业务实现层，留在自己的 Feature 包里。
- 组装层组件的**对外 API 要稳定**（跨 Feature 复用），所以参数命名、默认值一旦定下就别随意改；业务层的 `private fun` 组件不受此约束。

### 硬规则

- **禁止**在 Screen 文件内定义 `private fun` 形式的可复用 UI 组件。Screen 只管编排，不造积木。
- Feature 内部**允许**存在 `components/` 子目录（如 `ui/book/cacheSelector/components/`），用于归集该 Feature 专属的多文件 UI 组件。
- **禁止**跨 Feature 引用 `ui/[feature]/*/components/` 下的组件，这些组件对外不保证 API 稳定。跨 Feature 复用的组件必须提升到 `ui/widget/components/` 或 `ui/[模块]/widget/`（如 `ui/config/widget/`）。
- **禁止**跨层引用：`ui/shadcn/`、`ui/widget/`（含 `ui/widget/components/`）和 `ui/theme/` 不准引用任何 Feature 包（`ui/[feature]/*`）的类；Feature 包可以单向引用这三层。
- `ui/shadcn/` 是**存量 Sh\* 组件层**：只维护未迁移页面使用的组件，新代码不再往这里加组件；存量组件内部保持 foundation + `ui/theme/` 依赖，不反向引用 Feature 包。
- `ui/shwidget/` 是**存量 Sh\* 组装层**：跨 Feature 复用的存量复合组件（用 `Sh*` 拼出来的弹窗/面板/操作栏）留在这里，不改名；层内只准依赖 `ui/shadcn/` 与 `ui/theme/`。
- `ui/widget/` 根目录是**存量混存区**（XML 时代自定义 View）。新 Compose 通用组件不再强制进 `ui/shadcn/`：无业务语义的 M3 组件按新规范放置，带业务/三方封装的进 `ui/widget/components/`，禁止继续往 `ui/widget/` 根目录堆放；旧 View 迁移完成前保留原位置不动。

---

## 2. 文件命名规范

| 类型                        | 命名模式                                        | 示例                                                             |
| --------------------------- | ----------------------------------------------- | ---------------------------------------------------------------- |
| Screen（页面级 Composable） | `*Screen.kt`                                    | `ReadRecordScreen.kt`、`CoverGalleryScreen.kt`                   |
| ViewModel                   | `*ViewModel.kt`                                 | `CoverGalleryViewModel.kt`                                       |
| Repository / DataSource     | `*Repository.kt` / `*DataSource.kt`             | `RssSortRepository.kt`、`HighlightRuleRepository.kt`             |
| Feature 私有组件            | `*Card.kt` / `*Dialog.kt` / `*Menu.kt` 语义命名 | `ShareNoteTemplateCard.kt` 而非 `ShareNoteTemplateComponents.kt` |
| 通用组件                    | `*Sheet.kt` / `*Scaffold.kt` / 语义命名         | `BookBottomSheet.kt`、`ConfigManageScaffold.kt`                  |
| State 定义                  | `*State.kt` / `*UiState.kt`                     | `BookshelfTagManageUiState.kt`、`MySettingsUiState.kt`           |
| 工具函数扩展                | `*Utils.kt` / `*Extensions.kt`                  | `CodeViewExtensions.kt`                                          |

### 硬规则

- **禁止** `*Components.kt` 大杂烩文件。如果文件里超过 3 个 `@Composable fun` 且职责不同，必须拆分。
- **禁止** `*View.kt` 命名用于 Compose 时代码（那是 XML 时代的遗毒，看到直接改掉）。

---

## 3. Composable API 契约

### 3.1 参数顺序（强制）

> 示例用已落地的 `ShItem`（`ui/shadcn/ShComponents.kt`）。**约定：新组件的 `modifier` 必须是第一个参数**；下方 `ShItem` 是存量件（首参为必填内容），改动会牵动全部调用点暂不回退，**仅作顺序示范、不要照抄首参位置**。

```kotlin
@Composable
fun ShItem(
    title: String,                          // 存量件历史顺序：必填内容在前（新组件请勿学）
    modifier: Modifier = Modifier,          // 新组件应把 modifier 放第一
    subtitle: String? = null,               // 可选内容
    leading: (@Composable () -> Unit)? = null,  // 行首插槽
    trailing: (@Composable () -> Unit)? = null, // 行尾插槽
    onClick: (() -> Unit)? = null,          // 回调
)
```

### 3.2 命名规则

- **必须**用 DSL 风格命名回调：`onXxx`、`onXxxChange`、`onXxxClick`。
- **禁止** `mOnClick`、`clickListener`、`listener`。
- **禁止** 单个参数命名 `data`、`item`、`config`——必须带领域语义：`theme` → `themeItem` 或 `themeConfig`；`book` → `bookItem` 或 `bookEntity`。

### 3.3 可见性

- **必须**加 `@Composable` 注解。
- **推荐** `internal` 可见性（禁止无意义 `public`）。
- **禁止** 在 `*Screen.kt` 里暴露 `private` 可复用组件给其他文件引用（物理上不可能，但别搞 `internal` 套 Screen 文件）。

---

## 11. 组件拆分标准

### 11.1 何时拆分文件

满足下列任一条件即拆分：

1. 单个文件超过 **400 行**。
2. 逻辑过于复杂
3. 单个 `@Composable fun` 超过 **130 行**。
4. 文件里超过 **3 个** `@Composable fun` 且语义不相关（同为 `*Screen` 内部私有组件不算）。

### 11.2 何时抽取通用组件

- 同一种 UI 模式在 **2 个及以上** Feature 出现 → 抽到 `ui/widget/components/` 或 `ui/[模块]/widget/`。
- 同 Feature 内部的 `*Card`/`*Dialog`/`*Row` 只要**语义清晰**，即使只在本 Feature 内复用，也抽成独立文件（如 `ShareNoteTemplateCard.kt`），禁止堆在 `ShareNoteTemplateManageScreen.kt` 里用 `private fun` 实现。

---

## 12. 注释规范

### 12.1 原则与必须注释场景

与全项目统一，见 CLAUDE.md「Comments」一节（只写 Why 不写 What；业务决策 / 边界 / 魔法数字 / 暂时性 Hack 必须注释），本文件不重复维护。

### 12.3 KDoc 规范（公开 API 强制）

- `ui/widget/components/` 及 `ui/[模块]/widget/` 下跨 Feature 暴露的 `public` Composable **必须**编写 KDoc（下方示例的 `AppListItem` 为目标态、尚未落地，同 §3.1 说明）。
- 必须对所有非默认值参数进行说明。
- 示例：

```kotlin
/**
 * 列表页通用条目：图标 + 标题 + 可选副标题 + 尾部插槽。
 *
 * @param icon 条目主图标，未走 Lucide 体系的资源请自行转 `ImageVector`（新代码图标一律 Lucide，尺寸/着色档位见 `AppIcons`）。
 * @param title 主文案，超长由内部 ellipsis 处理，调用方无需截断。
 * @param subtitle 副标题，传 `null` 时条目自动收缩为单行高度。
 * @param onClick 整行点击回调，默认空实现表示纯展示条目。
 */
@Composable
fun AppListItem(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit = {},
    trailing: @Composable (() -> Unit)? = null
)
```

---
