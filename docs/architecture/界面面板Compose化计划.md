# 阅读菜单「界面」面板 Compose 化计划

> **对象**：阅读菜单底栏第三项「界面」→ `ReadMenuAction.OpenReadStyle` → `ReadStyleDialog`
> （**不是**底栏第四项「设置」，那个是 `MoreConfigDialog`，已 Compose 化）
> **状态**：**已落地**（2026-10-24），本文保留作口径与验收依据。落地时的实现偏差见 §7。

## 0. 结论先行

这是阅读菜单四个入口里**最后一个纯 View 面板**，同时也是最省力的一个：`DetailSlider`、`ShSheet(scrimColor = null)`、`AppDrawablePainter` 三件现成基建本来就是为它准备的（`DetailSlider` 的注释直接写着「阅读页这几个滑块」），缺的只是拼装 + 三处自绘件（简繁 / 缩进 / 样式缩略图）。

- **行数基本持平（计划时估计净减 560 行，实际净增约 100 行）**：删 1082 行 View（`ReadStyleDialog.kt` 254 + `dialog_read_book_style.xml` 308 + `item_read_style.xml` 12 + `ChineseConverter.kt` 52 + `TextFontWeightConverter.kt` 456），换来 1179 行 Compose（`ReadStylePanel` 531 + `ReadStyleDialog` 394 + `FontWeightSheet` 254）。多出来的是注释与口径说明——两个自绘控件原本没有这些。真正的收益是**删掉两个手搓 View 控件与两个布局**，不是行数。
- **不建 controller**（与朗读面板的关键分野）：面板只读写 `ReadBookConfig` / `AppConfig` 两个单例再 `postEvent`，没有异步取数、没有 LiveBus 实时态可跟。用一个 `version` 计数器触发重读即可——`MoreConfigDialog` / `PaddingConfigDialog` 已确立这个写法。
- **不动宿主**：仍是 `showDialogFragment<ReadStyleDialog>()`，类改成继承 `BaseComposeDialogFragment` 就位；`bottomDialog++/--` 与 `onDismiss → ReadBookConfig.save()` 原样保留。
- **四个阶段各自可验收**：阶段 1~2 做完面板已能日常使用，阶段 3（字重）纯增强，阶段 4 纯删旧。

## 1. 现状摸底

### 1.1 文件与规模

| 文件                                             | 行数 | 角色                                          | 迁移后                                         |
| ------------------------------------------------ | ---- | --------------------------------------------- | ---------------------------------------------- |
| `ui/book/read/config/ReadStyleDialog.kt`         | 254  | 面板本体 + `StyleAdapter`                     | 改写（保留类名与入口）                         |
| `res/layout/dialog_read_book_style.xml`          | 308  | 六块布局                                      | 删                                             |
| `res/layout/item_read_style.xml`                 | 12   | 只声明一个 `CircleImageView`                  | 删                                             |
| `ui/book/read/config/TextFontWeightConverter.kt` | 456  | 字重按钮 + **手搓 Dialog**（粗调/精细双模式） | 拆成 `FontWeightSheet.kt` 后删                 |
| `ui/book/read/config/ChineseConverter.kt`        | 52   | 「简/繁」按钮（`StrokeTextView` 子类）        | 并入自绘按钮后删                               |
| `ui/widget/DetailSeekBar.kt`                     | 91   | 滑条行                                        | **保留**（Manga / Tip / Audio 弹窗仍在用）     |
| `ui/widget/text/StrokeTextView.kt`               | 89   | 描边按钮底子                                  | **保留**（书籍编辑、导入、背景编辑布局仍在用） |

**入口链**：`ReadMenuScreen.MenuActionRow`（第三项，`LucideIcons.ALargeSmall` + `R.string.interface_setting`）
→ `ReadMenuViewModel` 投 `ReadMenuEvent.OpenReadStyle`
→ `ReadBookActivity.handleReadMenuEvent` → `showReadStyle()`（第 1857 行）
→ `showDialogFragment<ReadStyleDialog>()`。

### 1.2 面板结构（六块，逐值）

| #   | 块         | 内容                                                  | 真值                                                                                                                                                                                                      |
| --- | ---------- | ----------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | 顶行工具条 | 6 个按钮，旧 XML 用 5 个 `Space(weight=1)` 撑开       | 字重（文字「中/粗/细」）· 字体 · 缩进 · 简繁（文字「简/繁」）· 边距 · 信息；`textSize = 14sp`、内边距 6dp/4dp、`radius = 3dp`                                                                             |
| 2   | 字号滑条   | `DetailSeekBar max=45`                                | progress `0..45`；显示 `p + 5` → **5~50**；写 `textSize = p + 5`；回显 `textSize - 5`                                                                                                                     |
| 3   | 字距滑条   | `max=100`                                             | progress `0..100`；显示 `(p - 50) / 100f` → **-0.5~0.5**；写 `letterSpacing = (p - 50) / 100f`；回显 `letterSpacing * 100 + 50`                                                                           |
| 4   | 行距滑条   | `max=20`                                              | progress `0..20`；显示 `(p - 10) / 10f` → **-1.0~1.0**；写 `lineSpacingExtra = p`（**0~20 的 Int**）；回显 `lineSpacingExtra`                                                                             |
| 5   | 段距滑条   | `max=20`                                              | progress `0..20`；显示 `p / 10f` → **0~2.0**；写 `paragraphSpacing = p`；回显 `paragraphSpacing`                                                                                                          |
| 6   | 翻页动画   | 标题 `12sp alpha .75` + 5 个等宽 `ThemeRadioNoButton` | `coverPageAnim 0` / `slidePageAnim 1` / `simulationPageAnim 2` / `scrollPageAnim 3` / `noAnim 4`；选中值 = `ReadBook.pageAnim()`                                                                          |
| 7   | 背景样式   | 标题 + 「共享布局」+ 横向 `RecyclerView` + 尾部「+」  | 缩略图 48dp 圆形、`civ_border_width = 1dp`、选中描边 `accentColor` + 文字加粗、未选中描边 `item.curTextColor()`；标题文字 = `name.ifBlank { "文字" }`；尾部「+」文字置空、图标换 `ic_add`、宽高各内缩 6dp |

> 行距那条的**显示值与存储值不同量纲**（显示 `(p-10)/10`，存的是 `p`）是上游遗留，迁移时照抄 `valueFormat`，不要顺手"统一"——`ReadBookConfig.lineSpacingExtra` 在排版侧另有换算。

### 1.3 每个控件的读写与副作用

| 控件       | 读                                                                                                    | 写                                                                   | 副作用                                                                                    |
| ---------- | ----------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| 字重按钮   | `ReadBookConfig.textBold` + `AppConfig.textBoldMode`                                                  | 弹窗里写 `textBold`（精细模式另写 `titleBold`）                      | `UP_CONFIG[8, 9, 6]`                                                                      |
| 字体       | `ReadBookConfig.textFont`                                                                             | `FontSelectDialog` 回调写                                            | `UP_CONFIG[2, 5]`                                                                         |
| 缩进       | `ReadBookConfig.paragraphIndent`                                                                      | `"　".repeat(index)`（数组 `R.array.indent` 5 档）                   | `UP_CONFIG[8, 5]`                                                                         |
| 简繁       | `AppConfig.chineseConverterType`                                                                      | 0/1/2（数组 `R.array.chinese_mode`）                                 | `ChineseUtils.unLoad(*TransType.entries)` + `UP_CONFIG[5]`                                |
| 边距       | —                                                                                                     | —                                                                    | **先 `dismissAllowingStateLoss()` 再** `showPaddingConfig()`                              |
| 信息       | —                                                                                                     | —                                                                    | `TipConfigDialog().show(childFragmentManager, ...)`（**不关闭本面板**）                   |
| 4 条滑条   | `ReadBookConfig` 对应字段                                                                             | 同上                                                                 | `UP_CONFIG[8, 5]`（**仅抬手时**：旧版 `onChanged` 挂在 `onStopTrackingTouch`）            |
| 翻页动画   | `ReadBook.pageAnim()`（书籍单独设置优先，否则走 `ReadBookConfig.pageAnim` → 墨水屏读 `pageAnimEInk`） | `ReadBook.book?.setPageAnim(-1)` + `ReadBookConfig.pageAnim = index` | `upPageAnim()` + `ReadBook.loadContent(false)`                                            |
| 共享布局   | `ReadBookConfig.shareLayout`                                                                          | 同                                                                   | `upView()`（面板自身重排）+ `UP_CONFIG[1, 2, 5]`                                          |
| 缩略图点击 | `ReadBookConfig.styleSelect`                                                                          | 同（索引相同则不动作）                                               | `UP_CONFIG[1, 2, 5]`；若 `AppConfig.readBarStyleFollowPage` 再发 `UPDATE_READ_ACTION_BAR` |
| 缩略图长按 | —                                                                                                     | 先切换再关面板                                                       | `showBgTextConfig()`                                                                      |
| 尾部「+」  | —                                                                                                     | `ReadBookConfig.configList.add(durConfig.copy(name = ""))`           | 打开 `BgTextConfigDialog` 编辑 `lastIndex`                                                |

### 1.4 已有的 Compose 基建（这次为什么比朗读面板简单）

| 件                              | 位置                               | 说明                                                                                                                                                        |
| ------------------------------- | ---------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `DetailSlider`                  | `ui/shwidget/DetailSlider.kt`      | 已按旧 `DetailSeekBar` 的**回调时机**设计：拖动中只改内部草稿、`onValueChangeFinished` 才回调；行高 32dp、标题列 60dp、加减按钮 32dp 命中区，全部对齐旧控件 |
| `ShSheet` + `scrimColor = null` | `ui/shadcn/ShSheet.kt`             | 朗读面板落地时加的：`null` = 不画遮罩但保留全屏点击层，正好还原旧版 `dimAmount = 0` + 点外部关闭                                                            |
| `ShSlider`                      | `ui/shadcn/ShSlider.kt`            | `steps` 支持整数吸附（`DetailSlider` 内部已算好 `steps = 跨度 - 1`）                                                                                        |
| `AppDrawablePainter`            | `ui/widget/components/AppImage.kt` | `internal class`，同 module 可用，负责 `Drawable` → `Painter`（含动图帧回调）                                                                               |
| `ShLineTabs` / `ShChip`         | `ui/shadcn/`                       | 翻页动画 5 项等宽用前者，窄屏挤则退后者横滚（**2026-10-26 变更**：已改为 `ShTabs` 分段型，书架分组栏除外）                                                  |
| `ShSwitch` / `ShCheckbox`       | `ui/shadcn/`                       | 「共享布局」用 `ShSwitch`（阅读页其余开关已统一为 Switch 形态）                                                                                             |
| `ShSeparator`                   | `ui/shadcn/ShSeparator.kt`         | 替两条 0.8dp 分隔线                                                                                                                                         |

### 1.5 旧行为清单（迁移必须 1:1 保留）

1. 打开：`bottomDialog++` → 0→1 触发 `onMenuShow()`（暂停自动翻页 + 隐藏朗读迷你条）。
2. 关闭：`ReadBookConfig.save()`（**不 save 的话配置不落盘**）→ `bottomDialog--` → 1→0 触发 `onMenuHide()`。
3. 面板无遮罩，正文全程可见（改字号能当场看到效果）。
4. 背景色 = `Context.bottomBackground`；文字色 = `getPrimaryTextColor(isColorLight(bottomBackground))`。
5. 面板自身不滚动（旧版 `WRAP_CONTENT` 通宽贴底），内容高度由六块自然堆叠。
6. 缩略图**同索引点击不产生任何事件**（`changeBgTextConfig` 里 `if (index != oldIndex)`）。
7. 长按缩略图 = 切换样式 → 关面板 → 打开背景文字编辑，顺序不能反。
8. 「+」新建的空名样式会立刻以「文字」为标题显示。

## 2. 目标形态

### 2.1 文件清单与分层

全部留在 `ui/book/read/config/`（朗读面板之所以新建 `readaloud/` 是因为 5 个文件；这里只有 3 个，且同目录已有 `BgTextConfigDialog` / `PaddingConfigDialog` 等同类组件，迁出去反而增加 import 面）：

| 文件                               | 职责                                                                                                        |
| ---------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| `ReadStyleDialog.kt`（改写）       | 继承 `BaseComposeDialogFragment`；持 `version`、`expandedXxx`；全部读写逻辑与副作用（沿用 `applyXxx` 风格） |
| `ReadStylePanel.kt`（新）          | `ReadStylePanel` 六块布局 + `StyleThumb` 缩略图 + `SegmentedRadioRow`                                       |
| `FontWeightSheet.kt`（新，阶段 3） | 字重弹窗：粗调 3 档 / 精细 100~900 双滑条 / 模式切换                                                        |

纯数据（`SeekBarSpec`、`pageAnimOptions`）直接写在 `ReadStylePanel.kt` 顶部作为 `private`——只有一处消费，不必单独建文件。

### 2.2 挂载与宿主改动（几乎没有）

```kotlin
// ReadBookActivity 不动
private fun showReadStyle() { showDialogFragment<ReadStyleDialog>() }
```

`ReadStyleDialog` 改动：

- `BaseDialogFragment(R.layout.dialog_read_book_style)` → `BaseComposeDialogFragment`
- 删 `onStart()` 里那一整段窗口魔改（`clearFlags(FLAG_DIM_BEHIND)` / `setBackgroundDrawableResource` / `decorView.setPadding` / `dimAmount = 0` / `Gravity.BOTTOM` / `setLayout`）——`ShSheet` 全接管
- 保留 `onCreateView` 的 `bottomDialog++`（`MoreConfigDialog` 同款写法）与 `onDismiss` 的 `save()` + `--`

### 2.3 形态：`ShSheet` + `scrimColor = null` + 主题色覆盖

```kotlin
ShSheet(
    show = true,
    onDismissRequest = onDismiss,
    title = null,                 // 旧版没有标题栏
    scrimColor = null,            // 无遮罩，但点外部仍可关
) { /* 六块 */ }
```

**配色**要单独处理：`BaseComposeDialogFragment` 外层固定 `LegadoTheme {}`（主题色），而旧面板用的是阅读页底栏色 `bottomBackground`。两种解法：

- **主方案**：在 `DialogContent()` 内再包一层 `LegadoTheme(colorTokens = baseTokens.copyForReadMenu(bottomBackground, textColor))`。`LegadoTheme` 是可嵌套的普通 Composable（会重新 provide `LocalAppColorTokens`），零基类改动。
- **可选收尾**：给 `BaseComposeDialogFragment` 加 `open val colorTokens: AppColorTokens? get() = null`，非空时 `LegadoTheme(colorTokens = it)`。顺手能把 `MoreConfigDialog` 的底色也修成 `bottomBackground`（它现在用主题色，与阅读页底栏不是一个色）。

`copyForReadMenu` 已在 `ui/book/read/menu/ReadMenuTokens.kt`（朗读面板落地时从 `ReadMenuScreen` 提级出来的 `internal fun`），直接复用。

### 2.4 状态模型（不用 controller）

```kotlin
private var version by mutableIntStateOf(0)      // 值变化后 +1，让面板重读偏好
private var expandedFontWeight by mutableStateOf(false)  // 阶段 3
```

组件不持配置副本，全部通过 lambda 现读：

```kotlin
textSize = { version.let { ReadBookConfig.textSize } }
onTextSizeChange = { ReadBookConfig.textSize = it - 5; ...; version++ }
```

理由（写进 review 口径）：配置可能被别的面板改（`BgTextConfig` 改样式、`PaddingConfig` 改边距），持副本会与真实值脱节——`ConfigSettingsScreen` 与 `PaddingConfigDialog` 都是这条规矩。

**与朗读面板的差异要写进文档**，避免后来者照抄：朗读面板要跟 `ALOUD_STATE` / `READ_ALOUD_DS` 的实时进程态，且会被确认类弹窗顶掉单槽，所以必须独立 `visible` 布尔 + controller；界面面板两者都不需要。

### 2.5 组件映射

| 旧                                      | 新                                                                                        | 备注                                                                                          |
| --------------------------------------- | ----------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------- |
| `StrokeTextView`（字体/缩进/边距/信息） | `ShButton(variant = Outline, size = Small)`                                               | 旧版是 3dp 圆角描边文字钮；**不要**用 `Ghost`（无描边，视觉会掉一档）                         |
| `ChineseConverter`（简/繁双色）         | 同款 `ShButton` + `buildAnnotatedString` 双色 span                                        | 「简」`0..1`、「繁」`2..3`，选中侧染 `tokens.primary`，其余 `foreground`                      |
| `TextFontWeightConverter`（中/粗/细）   | 同款 `ShButton` + 三字 span                                                               | 索引 `0 / 2 / 4`；**精细模式（`textBoldMode == 1`）下不高亮任一字**（旧版就是空高亮）         |
| `DetailSeekBar` ×4                      | `DetailSlider`                                                                            | `valueRange` 传 `0..45 / 0..100 / 0..20 / 0..20`，`value` 传 progress，`valueFormat` 原样搬运 |
| `RadioGroup` + 5×`ThemeRadioNoButton`   | `ShTabs(tabs = 5 项)`（2026-10-26 由 `ShLineTabs` 换入，书架分组栏除外）                  | 标签文字取 `R.string.page_anim_cover/slide/simulation/scroll/none`；窄屏挤则改 `ShChip` 横滚  |
| `SmoothCheckBox` + `tvShareLayout`      | `ShSwitch` + 标签                                                                         | 整行可点（旧版只有 20dp 的勾选框可点，顺手改善命中区）                                        |
| `RecyclerView` + `StyleAdapter`         | `LazyRow` + `StyleThumb`                                                                  | `key = index`；尾部「+」作为额外 item                                                         |
| `CircleImageView`                       | `Box(clip = CircleShape, border = 1.dp)` + `Image(AppDrawablePainter)` + 居中 `BasicText` | 圆形 48dp；选中描边 `tokens.primary` 且文字 `SemiBold`                                        |
| 两条 0.8dp `View`                       | `ShSeparator`                                                                             | 旧版间距：上下各 8dp、左右 16dp                                                               |

### 2.6 缩略图的 IO 与全局副作用（最容易踩的一处）

`Config.curBgDrawable(width, height)` 有两个特性：

1. **同步解码**（`BitmapUtils.decodeBitmap` / 九宫格解码），在组合期直接调会掉帧甚至 ANR；
2. **写全局可变字段** `isNineBgImg`（`Config` 的成员），并发解码会互相覆盖 → 九宫格图判断错乱。

对策：

```kotlin
val painter by produceState<Painter?>(null, config, isNightTheme, version) {
    value = withContext(Dispatchers.IO.limitedParallelism(1)) {
        runCatching { AppDrawablePainter(config.curBgDrawable(100, 150)) }.getOrNull()
    }
}
```

- **串行 IO**：`limitedParallelism(1)` 让 `isNineBgImg` 的读写不交错；
- key 必须带 `isNightTheme`（`curBgDrawable` 内部按 `AppConfig.isNightTheme` 选日/夜背景）；
- 解码失败时函数自身已回落纯色，外层 `runCatching` 只兜 OOM；
- 缩略图尺寸用旧值 `100 × 150`（旧版 `curBgDrawable(100, 150)`），显示端裁到 48dp 圆形。

## 3. 分阶段实施

### 阶段 1：壳与静态视觉（不动交互）

1. `ReadStyleDialog` 改继承 `BaseComposeDialogFragment`，删窗口魔改与 `viewBinding`，保留 `bottomDialog` / `save()`。
2. 新建 `ReadStylePanel.kt`：六块骨架 + `StyleThumb`，值全部从 `ReadBookConfig` 现读，回调先留 `TODO` 空实现。
3. 缩略图 `produceState` + 串行 IO 打通（这一步最耗时，先做）。
4. 验收：**只开不点**——面板能从底栏弹出、底色/文字色与旧版一致、无遮罩且正文可见、点外部能关、缩略图与样式名正确、横竖屏与墨水屏下不崩。

### 阶段 2：交互闭环

1. 4 条 `DetailSlider` 接读写（注意字号 progress 与显示值差 5）。
2. 翻页动画 `ShTabs` → 写 `ReadBookConfig.pageAnim` + `upPageAnim()` + `loadContent(false)`（2026-10-26 由 `ShLineTabs` 换入）。
3. 共享布局 `ShSwitch`。
4. 缩略图点击 / 长按 / 尾部「+」三条路径。
5. 字体 / 边距 / 信息三个入口（边距仍要先关面板）。
6. 验收：改每一项都能立刻在正文上看到，且退出重进保持。

### 阶段 3：顶行两个自绘钮 + 字重面板

1. 简繁、缩进两个 span 按钮（`buildAnnotatedString`），逻辑照搬。
2. `FontWeightSheet.kt`：粗调（`R.array.text_font_weight` 3 档）/ 精细（正文 + 标题两条 `ShSlider`，100~900，step 100）/ 模式切换按钮；`Build.VERSION.SDK_INT < P` 时禁用精细并给提示；`AppConfig.textBoldFineTipShown` 首次提示保留。
3. 删 `TextFontWeightConverter.kt`、`ChineseConverter.kt`。

### 阶段 4：删旧与收尾

1. 删 `res/layout/dialog_read_book_style.xml`、`res/layout/item_read_style.xml`；`StyleAdapter` 随类删除。
2. `res/values/attrs.xml` 里 `StrokeTextView` / `DetailSeekBar` 的 `declare-styleable` **保留**（仍有人在用）。
3. 同步文档：`updateLog.md` 加一条；`Compose重写方案.md` §5 的「`ShSlider` 缺落地场景」注记改掉；`docs/architecture/README.md` 索引更新；本文归档。

## 4. 风险台账

| #   | 风险                                                                   | 处理                                                                                                              |
| --- | ---------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| 1   | 滑条拖动中写配置 + `postEvent(UP_CONFIG)` 会触发整页重排，卡顿         | `DetailSlider` 已经只在抬手时回调，**不要**自己给 `ShSlider` 接 `onValueChange` 去落值                            |
| 2   | `curBgDrawable` 同步解码 + 写全局 `isNineBgImg`                        | `produceState` + `Dispatchers.IO.limitedParallelism(1)`；key 带 `isNightTheme`                                    |
| 3   | 忘记 `ReadBookConfig.save()`                                           | 保留 `onDismiss` 里的调用；`PaddingConfigDialog` 同款                                                             |
| 4   | 面板底色用了主题色而不是 `bottomBackground`                            | §2.3 的嵌套 `LegadoTheme`；验收时对比旧版截图的底色                                                               |
| 5   | 墨水屏下翻页动画写错槽位                                               | 一律走 `ReadBookConfig.pageAnim` 的 getter/setter（内部已分 `pageAnimEInk`），**不要**直连 `Config.pageAnim` 字段 |
| 6   | 长按缩略图时不关主面板 → 两个弹层叠着                                  | `showBgTextConfig` 里先 `dismiss()` 再 `callBack?.showBgTextConfig()`，顺序照旧                                   |
| 7   | 「+」新建后 `styleSelect` 未指向新项                                   | 旧版靠 `changeBgTextConfig(lastIndex)` 切换；迁移后同样先切再开编辑                                               |
| 8   | `styleSelect` 有漫画/阅读两套槽（`ReadBookConfig.isComic`）            | 只读写 `ReadStyleConfig.styleSelect` 访问器，不碰 `readStyleSelect` / `comicStyleSelect` 字段                     |
| 9   | 精细字重模式在 API 28 以下无 `Typeface.create(family, weight, italic)` | 保留 `Build.VERSION.SDK_INT < P` 检查与原提示文案                                                                 |
| 10  | 面板内容高度：旧版 `WRAP_CONTENT`，Compose 里 `ShSheet` 内容区无上限   | 六块用 `Column` + `verticalScroll`（内容不长，不必 `LazyColumn`）；横屏矮屏下必须能滚                             |
| 11  | 缩略图 `LazyRow` 与面板纵向滚动嵌套                                    | `LazyRow` 固定高度（48dp + 内边距），不做无限高                                                                   |

## 5. 验证口径

装机逐项过（每条都能用眼睛看到）：

1. 底栏点「界面」→ 面板从底部弹出，**正文仍可见**（无黑色遮罩），底色与阅读页底栏同色。
2. 点面板外区域 / 返回键 → 关闭；关闭后菜单保持原来的行为（自动翻页恢复、朗读迷你条回来）。
3. 拖字号滑条：拖动过程中数值跟着变、正文**不动**；抬手正文立刻重排。
4. 字距 / 行距 / 段距同上；行距显示为 `-1.0 ~ 1.0` 这种带小数点的值（不是 0~20）。
5. 翻页动画切 5 项各试一次，翻页效果对应变化；墨水屏模式下切的是「无动画」优先的那套。
6. 「共享布局」勾上/取消：正文与面板同时变化，退出重进保持。
7. 简繁按钮：「简/繁」四个位置的高亮跟着切换，正文即时转换。
8. 缩进：5 档各试一次，段落首行缩进变化。
9. 字重按钮：粗调 3 档、精细模式切换、精细模式两条滑条，正文与标题分别变化。
10. 字体 / 边距 / 信息三个入口都能打开；边距打开后主面板是关闭状态，信息面板是叠在主面板上。
11. 缩略图：点一下切样式（同一样式再点无反应）；长按秒切并打开背景编辑；点尾部「+」新建一个空名样式并进入编辑，返回后列表多一项且标题显示「文字」。
12. 杀进程重进，上述所有改动都还在（验证 `save()`）。
13. 墨水屏模式 / 夜间模式各走一遍：面板与缩略图配色不刺眼，样式缩略图取的是夜间背景。

## 6. 范围外（明确不做）

- **`FontSelectDialog`**（226 行 + `dialog_font_select.xml`）：字体列表、导入、系统字体、规则字体复用，属独立功能，本次只保留入口。
- **`TipConfigDialog`**（366 行）：提示条颜色/分割线/位置，独立面板。
- **`BgTextConfigDialog`**（517 行）：背景与文字样式编辑，是本页最大的子面板，单独立项。
- **`PaddingConfigDialog`**：已 Compose，不动。
- 漫画模式的样式面板（`isComic` 分支的 `comicStyleSelect`）：沿用同一面板，不做差异化。

## 7. 落地记录（2026-10-24）

### 7.1 文件清单

| 动作 | 文件                                                                               | 内容                                                                                                                          |
| ---- | ---------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| 改写 | `ui/book/read/config/ReadStyleDialog.kt`                                           | 254 行 → 394 行：继承 `BaseComposeDialogFragment`，持 `version` / `picker` / `showFontWeight` / `weightTip`，全部读写与副作用 |
| 新增 | `ui/book/read/config/ReadStylePanel.kt`                                            | 六块布局 + `ReadStyleValues` 快照 + `StyleThumb` / `AddStyleThumb` / `StyleToolButton` / `SectionLabel`                       |
| 新增 | `ui/book/read/config/FontWeightSheet.kt`                                           | 字重弹层（粗调三档 / 精细双滑条）+ `coarseToFineWeight` / `fineToCoarseWeight` / `fontWeightName` 三个换算                    |
| 删除 | `ui/book/read/config/ChineseConverter.kt`、`TextFontWeightConverter.kt`            | 两个自绘 View 控件，净减 508 行                                                                                               |
| 删除 | `res/layout/dialog_read_book_style.xml`、`res/layout/item_read_style.xml`          | 308 + 12 行                                                                                                                   |
| 新增 | `res/values/strings.xml`、`res/values-zh/strings.xml` 的 `chinese_converter_label` | 「简/繁」从硬编码挪进资源（两语都是「简/繁」，指的是汉字字形，不随界面语言变）                                                |

`item_read_style.xml` 里的 `@string/text`（「文字」）保留复用：空名样式的标题仍显示「文字」，只是从硬编码换成资源。

### 7.2 与计划的四处偏差

1. **顶行六个按钮统一自绘 `StyleToolButton`，没有用 `ShButton(Outline, Small)`。**
   `ShButton` 只收 `String`，而「中/粗/细」「简/繁」需要**只给选中的那个字**染色（`buildAnnotatedString` + `SpanStyle`）。若四个走 `ShButton`、两个走自绘，会出现两套圆角与内边距，视觉不齐。按钮仍是 1dp 描边 + 全局圆角 + 14sp，与旧 `StrokeTextView` 的 3dp 圆角形态一致。
2. **字重弹层分成两块，模式切换钮落在 `ShSheet` 的 `endAction` 槽。**
   旧版是「标题 + 右侧模式钮」的手搓标题栏，`ShSheet` 的 `title` + `endAction` 正好是同一形态，不必自绘。
3. **缩略图文字 15sp → 12sp 并加尾部省略号。**
   `CircleImageView` 写死的 15sp 在 48dp 圆里放不下三个字以上的样式名（旧版直接裁掉）。12sp 下两字名（含「文字」）视觉无差别，长名降级成省略号。
4. **精细模式字重滑条改为松手落值。** 旧版 `onProgressChanged` 里就写配置并 `postEvent(UP_CONFIG)`，拖动中每像素触发一次整页重排。本面板其余四条滑条都是抬手落值（`DetailSlider` 的既有语义），保持一致；代价是拖动过程中正文不跟手，松手才变。

### 7.3 沿用计划的部分（这几条是硬口径，改动前先读）

- **不建 controller**：`version` 计数器 + `readValues()` 快照，组件不持配置副本。
- **`scrimColor = null`**：不压暗正文但保留全屏点击层，点正文 / 返回键 / 下拉过阈值都能收起。
- **嵌套 `LegadoTheme(colorTokens = copyForReadMenu(...))`**：`BaseComposeDialogFragment` 外层固定主题色，底色必须是阅读页 `bottomBackground`。
- **缩略图串行解码**：`ThumbDecodeDispatcher = Dispatchers.IO.limitedParallelism(1)` 是**全文件共享**的一份队列——`curBgDrawable` 会写全局 `isNineBgImg`，各 `produceState` 自建队列等于各排各的队，照样并发。
- **翻页动画只走 `ReadBookConfig.pageAnim` 访问器**（内部已分墨水屏槽位），并先 `ReadBook.book?.setPageAnim(-1)` 清掉书籍级设置。
- **`bottomDialog++/--` 与 `onDismiss → ReadBookConfig.save()` 原样保留**。
- **长按缩略图 / 「+」新建的顺序**：先关主面板，再切样式，最后开背景编辑。

### 7.4 未做（已知遗留）

- 极端窄屏 + 英文界面下，顶行六个按钮可能挤在一起（旧版同样会溢出，未做换行/横滚）。
- 精细模式切回粗调时只换算正文（旧版同款），标题字重原值仍留在 `titleBold` 里，下次切回精细会恢复。
- 代码尚未编译，等 `:app:compileAppSandboxReleaseKotlin`。
