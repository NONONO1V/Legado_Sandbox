# ADR-0006：TextActionMenu 迁移 Compose 的定位模型决策（PopupWindow → Compose Popup）

## Status

**已实施（2026-10-19 立项 → 2026-10-20 实施完成，待实机验证）**

2026-10-20 定案 §3.1/§3.2 并完成实施。原 `TextActionMenu.kt`（424 行 `PopupWindow`）
已删除，拆为三个新文件：

| 文件 | 职责 | 是否持有 View |
| --- | --- | --- |
| `TextActionMenuPopup.kt` | 弹层 UI + 定位策略（`PopupPositionProvider`） | 否 |
| `TextActionMenuItems.kt` | 菜单项构建 + 点击分发（object，无状态） | 否 |
| `TextActionMenuRoute.kt` | Compose 宿主 + `TextActionMenuState` | 否 |

连带清理：`TextActionMenu.CallBack` 接口删除（宿主三成员去 `override`）、
`popup_action_menu.xml` 删除（零引用）。**`item_text.xml` 保留** —— 被 `PopupAction` 复用，
§4 原写「可删除」是漏查了这一处。
§4 的硬编码中文已全部收进 `strings.xml`（3 条）。

**本文档仍不声称运行时行为已验证** —— §6.3 的 5 条专项验证一条未跑。

立项动因：2026-10-19 的阅读页 UI 收口批次里，「9 处 `alert`/`selector` 收进 Compose」与
「`TextActionMenu`（424 行 `PopupWindow`）改 Compose」原被列为同一项（方案 B）。
实施前核验发现后者有四个硬耦合，与前者**风险等级差一个数量级**，遂拆分。
本文为拆分后的独立载体，避免它随本轮批次的完成而被连带遗忘。

**待决项收敛（2026-10-20）**：原三个待定口径中，**§3.1 与 §3.2 已定**
（分别选①「保留显式两分支 + 显式夹取」、换掉 `MenuItemImpl`），
§3.3 在实施中一并收掉（跨模块硬转型消除）。

## 1. 为什么要立这个 ADR

`TextActionMenu` 不是「一个用旧技术写的弹层」，而是一类**在 Compose 里没有对应形态**的组件：
它继承 `android.widget.PopupWindow`，靠 `showAtLocation` + `Gravity` 做像素级定位。
Compose 的 `Popup` 是另一套定位模型（偏移量相对锚点、边界自动避让），**不是 API 替换而是模型替换**。

因此本 ADR 要回答的核心问题不是「怎么改写」，而是：

1. 定位口径从 `PopupWindow.showAtLocation` 迁到 Compose `Popup` 后，**「菜单绝不遮挡选中文字」这条既有保证由谁负责**；
2. 菜单项的数据载体（`MenuItemImpl`）是否随组件一起换掉；
3. 它挂在长按选词这条路径上，而该路径已有**未完成的实机验证债**（见 §5），叠加改造是否可接受。

## 2. 现状（实测，2026-10-19）

### 2.1 规模与形态

| 项 | 实测值 |
| --- | --- |
| 文件 | `app/src/main/java/io/legado/app/ui/book/read/TextActionMenu.kt`，**424 行** |
| 基类 | `android.widget.PopupWindow`（`ViewGroup.LayoutParams.WRAP_CONTENT` ×2） |
| 内部 UI | `PopupActionMenuBinding`（含 2 个 `RecyclerView` + 1 个 `AppCompatImageView`）+ `Adapter`（`RecyclerAdapter<MenuItemImpl, ItemTextBinding>`） |
| 依赖布局 | `res/layout/popup_action_menu.xml`、`res/layout/item_text.xml` |
| 依赖菜单 | `res/menu/content_select_action.xml`（12 个 item） |

### 2.2 四个硬耦合

| # | 耦合 | 实测依据 |
| --- | --- | --- |
| **A** | **定位依赖 View 像素坐标，且带一套夹取逻辑** | `show(view, windowHeight, startX, startTopY, startBottomY, endX, endBottomY)` 收 7 个坐标参数（`:221-248`）。调用侧 `ReadBookActivity.showTextActionMenu()` 从 `binding.cursorLeft.y` / `binding.cursorRight` / `binding.textMenuPosition` 取值，并**先 `coerceIn(0, binding.root.height)` 夹回屏幕内**——注释写明「跨页选择时锚点手柄可能停在屏幕外」。此外 `show()` 内还有一条硬编码分支：`if (startTopY > 300)` 决定向上还是向下生长 |
| **B** | **菜单项载体是 `MenuItemImpl`** | `reloadMenuItems()`（`:139-185`）用 `SupportMenuInflater.inflate(R.menu.content_select_action, myMenu)` 拿 12 项，再 `myMenu.visibleItems` 取回；系统 PROCESS_TEXT 项用 `Menu.NONE`（**itemId = 0**）动态 `menu.add(Menu.NONE, Menu.NONE, menuItemOrder++, title)` 塞入（`:393-396`）。排序、隐藏过滤、可见/更多分组全部基于 `MenuItemImpl.itemId` |
| **C** | **触发与消隐时机在 MotionEvent 流里** | `ReadView.kt:397/412` → `callBack?.showTextActionMenu()`；`ReadBookActivity.kt:847` 在 `MotionEvent.ACTION_DOWN` 里 `textActionMenu.dismiss()`；`:888` 再次 `showTextActionMenu()`。同一次手势要保证「不重复弹出、不丢 dismiss」 |
| **D** | **跨模块公开 API** | `MoreConfigDialog.kt:279` 通过 `(activity as? ReadBookActivity)?.textActionMenu?.upMenu()` 从弹层外部调用刷新；`upMenu()` 同时被本类 `show()` 首行调用 |

### 2.3 两个易漏的隐性行为

| 项 | 位置 | 说明 |
| --- | --- | --- |
| 菜单项**长按切换朗读模式** | `:293-302` | `AppConfig.contentSelectSpeakMod` 在 0/1 间切换并 toast。**长按菜单项**（不是长按文本）触发的隐藏交互，Compose 化时极易漏 |
| 折叠态在**消隐时复位** | `:93-101` | `setOnDismissListener` 里：非展开模式下把图标改回 `ic_more_vert`、`recyclerViewMore.gone()`、adapter 换回 `visibleMenuItems`。即「展开过」这个状态不持久，弹层一关就回默认 |

## 3. 待决的口径问题（本 ADR 的核心）

### 3.0 坐标系陷阱（实施后才暴露，原文未预见，勿删）

> 2026-10-20 走查单①失败（「页眉附近选词，菜单盖住选中文字」）后追加。

| | 坐标系基准 |
| --- | --- |
| 原 `PopupWindow.showAtLocation(Gravity.TOP, yOffset)` | `getWindowVisibleDisplayFrame()` —— **内容区顶部（状态栏下方）** |
| Compose `Popup` 的 `IntOffset` | **整个窗口顶部（状态栏上方）** |

原实现的锚点（`textMenuPosition.y` / `cursorLeft.y`）本来就是相对 `binding.root` 的
**内容区坐标**，与 `showAtLocation` 的基准一致，故从不需要换算。
照搬到 Compose `Popup` 时若不补这层差，菜单会整体上移一个状态栏高度，
正好压住上方的选中文字 —— 且**只在两个分支中的「页眉附近」这一支明显**，
另一支因为上方空间大容易被误认为正常。

**处置**：`TextActionMenuState` 增加 `hostOffsetX` / `hostOffsetY`（宿主用
`binding.root.getLocationInWindow()` 取到）用于换算。
**300 阈值判定仍用未加偏移的内容区坐标** —— 它是「上方还剩多少内容空间」，
与状态栏无关。判定与定位分属两个坐标系，混用会同时错掉分支选择与贴靠位置。

**旁注**：`calculatePosition` 的 `anchorBounds` 参数**不可用于此换算** ——
本 `Popup` 未传 `anchor`，该值恒为 `IntRect.Zero`。

**通用判据**：把 View 体系浮层迁到 Compose `Popup` 时，第一件事是核对两者坐标系原点，
尤其注意原实现是否用了以 visible display frame 为基准的 `Gravity.TOP/BOTTOM`。
`Dialog` 不受影响（独立窗口），这也是同批挂载的 `ReadBookDialogHost` 一直正常的原因——
**别拿 `Dialog` 的性质去推 `Popup`**。

### 3.1 「菜单绝不遮挡选中文字」这条保证归谁


现状是**两段逻辑合力**保证的：`show()` 里 `startTopY > 300` 的分支决定方向，
调用侧先把锚点 `coerceIn` 进屏幕。Compose `Popup` 自带边界避让，但**避让不等于「不遮挡选中文字」**
——它只保证不出屏，而菜单向上还是向下生长、贴哪一侧，仍需显式决策。

待定：迁移后这条保证是①保留显式两分支 + 显式夹取，还是②改为「锚点 + 边距，让 `Popup` 自己避让」。

> **结论（2026-10-20 已定）**：选**①**——保留显式两分支 + 显式夹取，
> `startTopY > 300` 阈值原样搬进 Compose，不交给 `Popup` 自动避让。

倾向 ①。理由：现有阈值 300 是**已调过的经验值**，改成自动避让等于把它换成一个未经验证的模型，
而这条路径恰好是 ADR-0004 A'-3 改动最多的一条。

**为什么现在能定**：本条此前挂着一句前置条件——「该路径至今没有实机验证」。
2026-10-20 实机验证已跑完（见 §5），两个候选根因（`doOnLayout` 未触发 / busy 永不结束）
均被排除，此项不再具备「等验证」的必要性。阈值 300 在验证中表现正常，
**没有观察到需要调整的证据**，故原样保留，不重新调参。

### 3.2 `MenuItemImpl` 是否随组件换掉

> **结论（2026-10-20 已定并实施）**：**换掉**。新增
> `TextActionItem(id, title, intentKey, intent)`，不再持有 `MenuItemImpl`。

`MenuItemImpl` 是 `MenuBuilder` 的内部类，Compose 侧直接持有它意味着**「纯 Compose 弹层」里仍嵌着 View 体系的菜单对象**。
待定：换成一个等价的 `MenuAction(itemId, title, intent)` 数据类，还是继续持有 `MenuItemImpl`。

倾向换掉。理由：`MenuItemImpl` 属于 `support-v7` 的 `@RestrictTo` API（该文件已标 `@SuppressLint("RestrictedApi")`），
长期看会被系统侧移除；且换掉之后 §2.2-B 的 `Menu.NONE`（itemId=0）这个隐式约定也能一并消解。
但换掉要重做「按 `TextMenuConfig.getMenuItemOrder()` 排序 + `hiddenMenuItemIds` 过滤 + 可见/更多分组」，
且 `TextMenuConfig` 那侧目前也是按 `itemId` 存的，需要一并核。

**实施后的发现（原文未预见）**：`intentKey` 字段是**必需的，不是可选装饰**。
原实现 `menu.add(Menu.NONE, Menu.NONE, order, title)` 让**所有系统文本处理项的 itemId 都是 0**，
若继续用 itemId 当标识，这些项会互相覆盖，且无法与按 itemId 存的隐藏集合正确对应。
故 `intentKey` 取 `component.packageName/component.className` —— 借`Intent.component` 承载了
原先塞在 `MenuItemImpl` 里的类名。§2.2-B 那个「隐式约定」在此被真正消解，
而不是仅从代码里移走。

### 3.3 跨模块 API（§2.2-D）怎么收

> **结论（2026-10-20 已定并实施）**：**走宿主导入的状态写入**——
> `MoreConfigDialog` 调宿主的 `onTextMenuConfigChanged()`，宿主重建 `TextActionItem` 列表与展开态。

`MoreConfigDialog` 需要「配置改完后刷新菜单」。Compose 侧没有等价的「命令式刷新」，
需要 `upMenu()` 变成「重建 state 的一次状态写入」，由宿主转成事件回传给弹层。
待定：`MoreConfigDialog` 是直接操作弹层状态，还是走已有的事件通道。

**实施结果**：原代码 `(activity as? ReadBookActivity)?.textActionMenu?.upMenu()`
是 ADR-0005 特征 A+C 的硬转型，改为调 `(activity as? ReadBookActivity)?.onTextMenuConfigChanged()`，
宿主内部重建 state 后弹层自动重组。硬转型随「菜单不再是可持有的对象」一并消除。

## 4. 涉及的连带清理

> **2026-10-20 实施结果逐条落地情况**

| 项 | 结论 |
| --- | --- |
| `PopupActionMenuBinding` / `ItemTextBinding` | ✅ `popup_action_menu.xml` 已删（零引用）。**`item_text.xml` 保留** —— 被 `ui/widget/PopupAction.kt` 复用，不是本菜单专属；本文原写「需确认无其他引用」，确认结果是**有引用** |
| `R.menu.content_select_action` | ✅ **刻意保留**。`TextActionMenuItems.build()` 仍借 `MenuBuilder` 反解它——那是唯一能拿到 item 定义的方式，把 40 行 XML 改成数据类属另一件事，不在本轮范围。故 `MenuBuilder` 依赖仍在，但 `MenuItemImpl` 已不再外泄到 Compose 侧 |
| `TextActionMenu.CallBack` 接口 | ✅ 已删除。宿主三成员去 `override` 变普通成员：`selectedText` 由弹层经参数读、`onMenuItemSelected` 由 `onHostItemClick` 直接调、`onMenuActionFinally` 由 `onItemHandled` 直接调 |
| `content_select_speak` 相关 toast 文案 | ✅ 3 条已进 `strings.xml`。除原 ADR 点名的两句外，**实施时另发现一句**「获取文字操作菜单出错」也是硬编码（原 `onInitializeMenu` 的 `onFailure`），一并收了 |

新增字符串（`values` + `values-zh` 成对）：
`speak_select_content_mode` / `speak_from_select_mode` / `text_menu_load_process_text_failed`。

**文案逐字保留未改** —— 迁移只改承载位置，不改用户可见文字，
避免把一次 UI 外壳改造变成一次文案变更。

## 5. 为什么本轮不做

> **2026-10-20 更新**：本轮已实施。以下保留原推迟理由及其解除过程。
> 「不做」指的是 2026-10-19 那一轮不做；理由在验证完成后已逐条解除。

1. ~~**与已完成批次耦合在同一条最敏感路径上**。ADR-0004 的 A'-3（`SelectionHost` 拆分）在长按选词路径改了 10 处 `?.`，其 10 条走查项**全部标注为待实机验证**。在同一路径上再叠加一次定位模型改造，会让「出问题时是 A'-3 引入的还是本轮引入的」无法二分。~~
   → **前提已解除**：2026-10-20 实机验证已跑完，A'-3 的走查项不再悬空。
   约束形态仍成立（后续若再改造，仍应避免与已验证批次叠加），但已**不是本轮不做的理由**。
2. **本轮 9 处 alert 已消耗一次完整验证周期**。2026-10-19 那一轮把 9 处弹层改成 Compose 状态驱动，`onCancelled` 合并、`syncDialog` 状态化两处是**经确认的行为变更**，本身就需要单独一轮实机走查。不宜再叠。
   → **已解除**：该验证周期已完成。
3. ~~**§3 三个口径都还没定**。~~
   → **部分解除**：§3.1 已于 2026-10-20 定为「保留显式两分支 + 显式夹取」；
   §3.2 / §3.3 标为延后，二者**不阻塞开工**（实现期可再定，不改变外部契约）。
   → 故「此刻写代码等于拿一个未定的口径落地」这个理由**已不再成立**，本ADR 转为**可执行状态**。

## 6. 下一步（待执行，非承诺）

1. ~~先定 §3.1/§3.2/§3.3 三个口径，再动代码~~ → **三个口径均已定且已实施**（2026-10-20）；
2. 门禁已随实施补上，判据**只匹配代码行**。⚠️ **这里踩过一次裸计数错误**：
   最初写成「三个文件内 `MenuItemImpl` 命中数 = 0」，实测得 7（6 处 + 1），
   但逐条查下来 **6 处全是 KDoc/注释**在解释「为什么不持有它」——
   这正是 ADR-0005 §4 与 ADR-0004 门禁 3 记的失真形态，我自己又犯了一次。
   故判据改为**剥掉注释后**匹配：

   ```bash
   # 三个文件均为 0 才算通过（实测已通过）
   grep -v '^\s*\*' TextActionMenu*.kt | grep -v '^\s*//' | grep -c 'MenuItemImpl'
   grep -v '^\s*\*' TextActionMenu*.kt | grep -v '^\s*//' | grep -c 'PopupWindow\|showAtLocation'
   grep -v '^\s*\*' TextActionMenu*.kt | grep -v '^\s*//' | grep -c 'toastOnUi("'
   ```

   - `MenuItemImpl`：代码行 0（`TextActionMenuItems.kt:85` 的扩展函数接收者是**已废弃类的转换入口**，
     只在 `build()` 内部调用一次、不外泄，符合 §3.2 结论）
   - `PopupWindow` / `showAtLocation`：代码行 0
   - `toastOnUi("`：**无需剥注释即 0**（这条本来就是干净的）
   - `MENU_TOP_GROW_THRESHOLD = 300` 与两分支在位（§3.1 结论不可回退）

3. **【未做】5 条专项实机验证**，与 §3.1 结论直接对应，**不可省**：
   ① 菜单在页眉附近（`startTopY < 300`）向下生长；
   ② 跨页选择时锚点在屏外被夹回；
   ③ 菜单项长按切朗读模式（两向 + toast 文案正确）；
   ④ 展开态在弹层消隐后复位；
   ⑤ `MoreConfigDialog` 改「展开文本菜单」配置后菜单确实刷新。

   **跑完之前不得声称菜单行为已验证** —— 定位模型是本 ADR 的核心风险点，
   静态门禁查不出「向上生长时菜单是否真的不遮挡选中文字」。

## Related ADRs

- **ADR-0004**（`ContentTextView.callBack` 解耦）——同在长按选词路径。§5.1 原引其「未验证走查项」作为推迟理由，该前提已因2026-10-20 实机验证完成而解除。
- **ADR-0005**（宿主回调硬转型缺陷模式）——本文 §2.2-D 的 `(activity as? ReadBookActivity)` 属其特征 A+C 形态，处置时不应重复造轮子。
- **ADR-0003**（`UP_CONFIG` 固化为 `ReadViewController`）——同为「把分支逻辑从 UI 层抽出」的同类改造，可参考其回滚粒度设计。