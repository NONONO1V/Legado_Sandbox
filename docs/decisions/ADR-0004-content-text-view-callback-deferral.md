# ADR-0004：`ContentTextView.callBack` 解耦——引擎状态直连 + 外壳意图显式注入

## Status

**Accepted（2026-10-19 立项为 deferral，同日修订为实施版；A'-1/A'-2/A'-3 三步已全部落地并通过静态门禁）**

实施版落地顺序：`RenderState` 链路 → 上层视图度量本地化 → `SelectionHost` 拆分。
三步各自独立编译、独立可回滚，落地结果见 §5。

本次修订把ADR-0004 从「另案立项」升级为**可执行实施方案**。文件名保留 `...-deferral.md`
是为了不打乱 ADR-0002 §5 与 `docs/architecture/阅读页架构解耦方案.md` §1.11.4 的既有引用，
**标题与 Status 已改为实施语义**，检索时以本文 Status 为准。

> **落地后的残余状态（如实记录，不做美化）**：
> `grep -c "callBack" ContentTextView.kt` 实测为 **0**，ADR 目标达成。
> 但 §4.2 的 10 项实机走查**全部尚未执行**——本轮工作环境无设备，
> 走查项一律标注「待用户验证」，**不得据本 ADR 认定运行时行为已验证**。

## Background

### 两个同名但独立的回调字段

项目里有两处 `callBack`，难度差一个量级，本 ADR 只处理第二处：

| 维度       | `ReadView.callBack`                          | `ContentTextView.callBack`（本 ADR 范围）                                      |
| ---------- | -------------------------------------------- | ------------------------------------------------------------------------------ |
| 处置       | 已由 ADR-0002 完成（可空 + `attach/detach`） | 本 ADR                                                                         |
| 外部调用点 | 1 处（`PageDelegate.kt:184`）                | **0 处**                                                                       |
| 内部调用点 | 16 处                                        | **29 处**（`isScroll` 独占 11）                                                |
| 字段声明   | `var` + `private set`（ADR-0002 已改）       | `private var callBack: CallBack`（`ContentTextView.kt:75`，非空）              |
| 注入方式   | Activity 于 `onActivityCreated` 显式注入     | **`init { callBack = activity as CallBack }`**（`ContentTextView.kt:125-127`） |

### 硬转型的真实代价

`ContentTextView.kt:125-127`：

```kotlin
init {
    callBack = activity as CallBack
}
```

`activity` 是 `ViewExtensions.kt:71` 的扩展，实现为 `getCompatActivity(context)`
（`ViewExtensions.kt:62-69`），沿 `ContextThemeWrapper.baseContext`链回溯。
查找失败返回 null→ `as CallBack` 抛 `NullPointerException`；
找到但类型不符抛 `ClassCastException`。两种都在阅读页**首次渲染**时爆，
且爆点栈里看不到「谁依赖了宿主」。引擎因此无法脱离 Activity 单测。

### 耦合的真实来源：`ContentTextView` 是 `ReadView` 的下层节点，却绕道 Activity 拿上层视图数据

实测创建链（`by lazy` + 构造期 inflate）：

```
ReadView.init（ReadView.kt:202-216）
  └─ :209-211 addView(nextPage) / addView(curPage) / addView(prevPage)
       └─ PageView(context) 构造（PageView.kt:44）
            └─ :46 ViewBookPageBinding.inflate(inflater, this, true)
                 └─ view_book_page.xml 内联 <ContentTextView>（content_text_view）
                      └─ ContentTextView 构造 → init{ callBack = activity as CallBack }
```

即 `ContentTextView` 的**直接上层视图是 `PageView`**（布局根 `vw_root` 的子节点），
**更上层视图是 `ReadView`**。但 17 个成员里有一批的**真实数据源就是更上层的 `ReadView`**，
实现却是 Activity 上的纯转发 `get() = binding.readView.xxx`：

| 成员                 | `ReadBookActivity` 实现（实测行号）                         | 真实数据源                                                         |
| -------------------- | ----------------------------------------------------------- | ------------------------------------------------------------------ |
| `isScroll`           | `:246` `get() = binding.readView.isScroll`                  | `ReadView.isScroll`（`ReadView.kt:113`）                           |
| `pageFactory`        | `:260` `get() = binding.readView.pageFactory`               | `ReadView.pageFactory`（`ReadView.kt:105`）                        |
| `pageDelegate`       | `:261` `get() = binding.readView.pageDelegate`              | `ReadView.pageDelegate`（`ReadView.kt:106`）                       |
| `pageAnimationSpeed` | `:264` `get() = binding.readView.defaultAnimationSpeed`     | `ReadView.defaultAnimationSpeed`（`ReadView.kt:118`）              |
| `headerHeight`       | `:262` `get() = binding.readView.curPage.headerHeight`      | **`PageView.headerHeight`（`PageView.kt:55`）= 直接上层视图**      |
| `imgBgPaddingStart`  | `:263` `get() = binding.readView.curPage.imgBgPaddingStart` | **`PageView.imgBgPaddingStart`（`PageView.kt:61`）= 直接上层视图** |

**Activity 只是当前的中转站，不是数据源。** 这是本 ADR 的核心洞察，也是原 deferral 版
把 `headerHeight`/`imgBgPaddingStart`误归为「ReadView 的数据」的原因——实测它们其实
来自**直接上层视图 `PageView`**，比ADR-0004 原稿的归类更近一层。

### 原 deferral 版的三处事实错误（本次修订订正）

**订正 1：成员数 11 → 17。** deferral 版与方案 §1.11.2 均按 11 成员记录，
实测 `ContentTextView.CallBack`（`ContentTextView.kt:1197-1224`）为 **17 个成员**。
逐成员清单见下方Decision §2，deferral 版按 11 成员做的「3 外壳 / 8 引擎状态」分类不成立。

**订正 2：`headerHeight`/`imgBgPaddingStart` 不在 29 处 `callBack.` 调用点里。**
`grep -n "callBack\." ContentTextView.kt` 实测命中 **29 处**（口径：`callBack` 后紧跟
`.` 的行，不含 :`75`/:`106`/`:107`/`:106` 这4 处声明与赋值）。
其中**没有任何一处**是 `callBack.headerHeight` 或 `callBack.imgBgPaddingStart`——
这两个成员只出现在 `:1003` 与 `:1009` 两个 `callBack.run { }` 块的**块体内**
（:`1004`、`:1010`），与 `upSelectedStart`/`upSelectedEnd` 一起被 `run` 接收者隐式带走。
deferral 版把它们算作独立调用点，会把29 处的影响面高估。

**订正 3：3 个成员是「纯转发到 `ReadView`」而非外壳意图。** deferral 版把
`onLongScreenshotTouchEvent` 归入「引擎内部状态」，方向对，但没读实现。
实测 `ReadBookActivity.kt:968` 的实现是 `= binding.readView.onTouchEvent(event)`——
**纯转发，无任何外壳逻辑**。同类的还有 `onSelectPageShift`（`:941-943`
`= binding.readView.shiftSelectAnchor(offset)`）与 `onSelectPageTurnStart`
（`:955-957` `= binding.readView.dismissSelectionMagnifier()`）。
这 3 个是「引擎 → Activity → 引擎」的空转，不是外壳意图，归类是错的。
对照之下 `onSelectAutoPageTurned`（`:948-950` → `showCursorMagnifier`）**确实**是外壳意图：
它要读Activity 私有的 `cursorLeft`/`cursorRight` 与 `cursorLeftLineTop`
（`ReadBookActivity.kt:255-256`）算坐标，是真外壳能力，不能与上面 3 个混为一谈。

**订正 4：deferral 版的「11 成员」清单遗漏 6 个行为类成员，且这个遗漏影响了拆分方案的正确性。**
deferral 版正文列举 8 个引擎状态 + 3 个外壳意图 = 11，
遗漏的 6 个**全部是行为类方法**：`upSelectedStart`（`:1207`）、
`upSelectedEnd`（`:1208`）、`onSelectPageShift`（`:1209`）、
`onSelectAutoPageTurned`（`:1215`）、`onSelectPageTurnStart`（`:1218`）、
`onCancelSelect`（`:1220`）。

**这不是无害的计数误差**。被漏掉的 6 个里有 4 个
（`upSelectedStart`/`upSelectedEnd`/`onSelectPageShift`/`onSelectPageTurnStart`）
实际归属与deferral 版的二分法冲突——既非「纯外壳意图」（前两个要做坐标变换，
后两个是纯转发），也非「`ReadView` 自身数据」。deferral 版因看不见这 6 个，
才把整个 `CallBack` 当作「3 外壳 + 8 状态」的均质整体来讨论拆分粒度。
另 2 个（`onSelectAutoPageTurned`/`onCancelSelect`）是真外壳意图，属纯计数缺失。

**订正 5：`pageDelegate` 的「3 处」= 1 处getter 定义 + 2 处直取，且 getter 应删除。**
`ContentTextView.kt:87` `private val pageDelegate get() = callBack.pageDelegate`
是透传 getter。全文共 **9 处**读 `pageDelegate`：经getter 的
`:163`/`:181`/`:188`/`:196`/`:206`/`:236`，直取 `callBack.pageDelegate` 的
`:510`/`:530`，加上 getter 定义自身 `:87`。
29 处 `callBack.` 计数中 `:87` 占 1 处，故「pageDelegate 3 处」的构成是
**`:87`（getter 定义）+ `:510` + `:530`（直取）**。

**若改为直接持有 `RenderState`，:`106`/`:107` 两个 getter 应当删除**——
它们的存在意义仅是给 `callBack` 加一层转发名字，持有 `RenderState` 后这层转发是纯冗余。
处置见方案 §3 A'-1 第 4.5 条：`:163`/`:181`/`:188`/`:196`/`:206`/`:236`
共 6 处 `pageDelegate?.` 改为 `renderState?.pageDelegate?.`，
`:510`/`:530` 同步改写。

## Decision

### 1. 拆成两个注入源，按「谁真的拥有这份数据」归属，不按「引擎 / 外壳」二分

原deferral 版的二分（`RenderState` / `SelectionHost`）方向正确，但归属判据用错了，
导致 `headerHeight`/`imgBgPaddingStart` 被划进 `ReadView` 实现的 `RenderState`——
而它们是**直接上层视图 `PageView`** 的测量结果。修订后的归属：

| 注入源       | 接口                            | 实现者                       | 注入者                       | 成员数 |
| ------------ | ------------------------------- | ---------------------------- | ---------------------------- | ------ |
| 引擎内部状态 | `ContentTextView.RenderState`   | `ReadView`                   | `ReadView.init` 级联         | 7      |
| 外壳意图     | `ContentTextView.SelectionHost` | `ReadBookActivity`           | Activity `onActivityCreated` | 8      |
| 上层视图度量 | 无接口，直接持`PageView`        | `PageView`（本就是上层视图） | `PageView.init`              | 2      |

17 = 7 + 8 + 2。

### 2. 逐成员归属清单（17 个，附实测行号）

**`RenderState`（7 个，`ReadView` implements）**

| 成员                         | 类型  | `ContentTextView` 内的调用点                              | 归属理由                                                        |
| ---------------------------- | ----- | --------------------------------------------------------- | --------------------------------------------------------------- |
| `isScroll`                   | `val` | 11 处（`:168/246/249/488/739/789/878/903/976/1020/1154`） | 就是 `ReadView.isScroll`（`ReadView.kt:113`）                   |
| `pageFactory`                | `val` | `:86`（私有别名 `get() = callBack.pageFactory`）          | 就是 `ReadView.pageFactory`（`ReadView.kt:105`）                |
| `pageDelegate`               | `val` | `:87`（私有别名）+ `:510` + `:530`                        | 就是 `ReadView.pageDelegate`（`ReadView.kt:106`）               |
| `pageAnimationSpeed`         | `val` | `:560`                                                    | 就是 `ReadView.defaultAnimationSpeed`（`ReadView.kt:118`）      |
| `onSelectPageShift`          | `fun` | `:700`                                                    | Activity 实现是纯转发 `shiftSelectAnchor`，引擎内部事务         |
| `onSelectPageTurnStart`      | `fun` | `:558`                                                    | Activity 实现是纯转发 `dismissSelectionMagnifier`，引擎内部事务 |
| `onLongScreenshotTouchEvent` | `fun` | `:1169`                                                   | Activity 实现是纯转发 `readView.onTouchEvent`，引擎内部事务     |

> 后3 个是从外壳接口**移入**引擎接口的，不新增行为。它们此前在 Activity 上的
> `override fun` 实现可整段删除（`ReadBookActivity.kt:941-943`、`:955-957`、`:968`）。

**`SelectionHost`（8 个，`ReadBookActivity` implements）**

| 成员                      | 类型  | `ContentTextView` 内的调用点 | 归属理由                                                                              |
| ------------------------- | ----- | ---------------------------- | ------------------------------------------------------------------------------------- |
| `isSelectingSearchResult` | `var` | `:990`（唯一读点）           | 写点在 Activity（`:2263`/`:2281`），是纯外壳交互状态，引擎无从推导                    |
| `upSelectedStart`         | `fun` | `:984`（`run{}` 块内）       | Activity `:918-926` 移动 `cursorLeft` 手柄                                            |
| `upSelectedEnd`           | `fun` | `:990`（`run{}` 块内）       | Activity `:931-936` 移动 `cursorRight` 手柄                                           |
| `onSelectAutoPageTurned`  | `fun` | `:536`                       | Activity `:948-950` 读`cursorLeft`/`cursorRight` 私有坐标算放大镜锚点，**真外壳能力** |
| `onImageLongPress`        | `fun` | `:306`                       | Activity `:1894` 弹图片操作菜单                                                       |
| `onCancelSelect`          | `fun` | `:1043`                      | Activity `:962-966` 隐藏手柄 + dismiss 菜单                                           |
| `oldClickImg`             | `fun` | `:362`                       | Activity `:1713` 解析旧式url 参数                                                     |
| `clickImg`                | `fun` | `:339/354/365`               | Activity `:1758` 起协程跑 JS 打开图片                                                 |

**上层视图度量（2 个，不进任何接口）**

| 成员                | `ContentTextView` 内的使用点     | 归属理由                                                                            |
| ------------------- | -------------------------------- | ----------------------------------------------------------------------------------- |
| `headerHeight`      | :`1004`、`:1010`（`run{}` 块内） | `PageView.headerHeight`（`PageView.kt:55-60`），**直接上层视图**，直接持有即可      |
| `imgBgPaddingStart` | :`1004`、`:1010`（`run{}` 块内） | `PageView.imgBgPaddingStart`（`PageView.kt:61-64`），**直接上层视图**，直接持有即可 |

> **`isSelectingSearchResult` 是 `var`（`ContentTextView.kt:1206`）**，全仓唯一读点在
> `:990`，两个写点在 Activity（`:2263`/`:2281`）。它必须留在 `SelectionHost` 上保持
> `var`：引擎只在 `:990` 读，不需要写。deferral 版把它和`isScroll` 一起归为
> 「引擎内部状态」是错的——引擎是它的**消费者**而非**生产者**。

### 3. 注入时机：`RenderState` 构造期级联（同步、无可空）；`SelectionHost` 于 `onActivityCreated`

这是比 deferral 版更硬的约束，deferral 版未处理。原 deferral 版只说「各自独立注入」，
未回答「`ContentTextView` 在 `PageView` 构造期就被 inflate 创建，哪来的注入点」。

**实测结论：`RenderState` 有构造期注入点，且不需要 Activity 参与。**

**页面实际创建点（读实现得出，与「看addView 行号」的直觉不同，见下方订正）**：
`ReadView.init`（`ReadView.kt:202-216`）中 `upPageAnim()`（`:206`）**先于**
`addView`（`:209-211`）执行。`upPageAnim` 内`:776` 给 `pageDelegate` 赋值
→ 触发其 setter（`ReadView.kt:107-112`）→ `:111` 调 `upContent()`
→ `upContent` 内`:820`/`:826`/`:827` 访问 `ReadView` 的 `by lazy` 属性
`curPage`/`prevPage`/`nextPage` → 触发 `PageView(context)` 构造。

即：**三个 `PageView` 在 `upPageAnim()` 执行期间即创建完毕，早于 `:209-211` 的 `addView`**。
`addView` 只是把**已构造好的实例**挂进 ViewGroup——`:211-214`紧接着调用
`prevPage.invisible()`/`curPage.markAsMainView()`，这些方法能存在，
本身就证明实例在 `addView` 之前已构造完毕。

把 `RenderState`（即 `ReadView` 自己）向下级联是纯同步操作，注入点选在 `init` 尾部：

```
ReadView.init 尾部（:216 之后）
  └─ listOf(prevPage, curPage, nextPage).forEach { it.attachRenderState(this) }
       └─ PageView.attachRenderState(s) → binding.contentTextView.attachRenderState(s)
```

选`init` 尾部而非 `upPageAnim` 内部，理由有三：
(a) `upPageAnim` 尾部 `:806` 有 `curPage.setIsScroll(isScroll)`，
它会调用 `ContentTextView.setIsScroll`（`ContentTextView.kt:1149`），
在其之前插入级联会让该调用看到尚未注入的 `renderState`；
(b) `init` 尾部是三个 `PageView` **保证已全部构造**的最早位置，语义最清晰；
(c) 与 ADR-0002 已落地的注入范式（宿主在`onActivityCreated` 这一个明确时点注入）风格一致。

`RenderState` **非可空**：Activity 于 `onActivityCreated`（`BaseActivity.kt:127`）
才存在，而 `setContentView`（`BaseActivity.kt:105`）已在其之前完成全部 inflate。
因此引擎侧状态**只能**来自构造期的 `ReadView`，不能等Activity。
这条约束反过来决定了 `RenderState` 必须非空——没有「等 Activity 来填」的可能。

**已排除的三个方案**（论证见 `docs/architecture/ContentTextView解耦方案.md` §2.1）：
`by lazy` 延迟读 Activity、Activity 在 `PageView` 构造后补调 `attachCallBack`、
以及把 `RenderState` 也交给 Activity 实现（即 deferral 版的
`ReadBookActivity ... implements RenderState`）。

### 4. 分步节奏：A'-1 / A'-2 / A'-3，按风险切分，每步独立编译、独立回滚

| 步   | 内容                                                                                                                               | 引入可空 | 风险 | 状态                    |
| ---- | ---------------------------------------------------------------------------------------------------------------------------------- | -------- | ---- | ----------------------- |
| A'-1 | `RenderState` 链路：**34 处改动点**（19 处引擎状态改读 + 15 处 getter 调用点改写，getter 本身保留） + 3 个纯转发成员从外壳移入引擎 | **否**   | 低   | **已落地**（详见 §5.1） |
| A'-2 | 上层视图度量本地化：2 个 `callBack.run{}` 块重写 + Activity `:925` 改直读                                                          | 否       | 低   | **已落地**（详见 §5.2） |
| A'-3 | `SelectionHost` 拆分：删 6 个死成员 + 10 处调用点改写为 `selectionHost?.xxx`                                                       | **是**   | 中   | **已落地**（详见 §5.3） |

> **A'-1 行描述的修正**：本 ADR 初稿写的是「19 处引擎状态改读」，**与实际执行不符**。
> 实际改动点是 **34 处** = 19 处`state.` 改读 + 15 处经`pageFactory`/`pageDelegate`
> 两个透传 getter 的调用点改写（getter **保留未删**，故这 15 处也要改）。
> 详见 §5.1 与方案 §3 A'-1 第 5 条的口径说明。

A'-1 与 A'-2 **零行为变更**（同源取值、无时序变化），可先落地回归。
A'-3 是唯一引入「可能为 null」语义的一步，单独 commit 以便二分定位。

### 5. 分步落地结果复核（A'-1 / A'-2 / A'-3 实施后回填）

> 本节三小节均按同一体例写：**实际落地内容** → **与原方案的偏离及理由** → **实测门禁结果**。
> 所有「实测」标注的数字均来自当前工作区的 `grep` 复核，未实测的一律显式标注。

#### 5.1 A'-1：`RenderState` 链路

A'-1 已落地，实测确认 ADR 的注入点结论**与实现一致**：

| ADR 预测                                                                   | 实际落地                                                                                                | 结论                        |
| -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------- | --------------------------- |
| 注入点 = `ReadView.init` 尾部级联                                          | `attachRenderStateToPages()`（`ReadView.kt:234-235`），调用点 `init` 尾部 `:224`                        | **一致**                    |
| `PageView` 加转发方法                                                      | `PageView.attachRenderState`（`PageView.kt:69-70`）                                                     | 一致                        |
| `RenderState.isScroll` 与 `DataSource.isScroll` 双覆写是「第一编译风险点」 | `ReadView.kt:63` 类声明 + `:118` `override var isScroll`                                                | **风险已排除**，Kotlin 允许 |
| `RenderState` 成员非可空，字段可空                                         | `ContentTextView.kt:107` `fun attachRenderState(state: RenderState)` + 字段 `renderState: RenderState?` | 一致                        |
| `defaultAnimationSpeed` 命名与 `ReadView` 对齐、不另造别名                 | `ContentTextView.RenderState.defaultAnimationSpeed` + `ReadView.defaultAnimationSpeed`                  | 一致                        |

**实际改动点为34 处而非 19 处**（修正本 ADR 初稿的描述）：

| 子项                           | 处数   | 说明                                                      |
| ------------------------------ | ------ | --------------------------------------------------------- |
| 引擎状态改走 `state` 访问器    | **19** | 即门禁 7 的实测值，**不是**总改动量                       |
| 经两个透传 getter 的调用点改写 | **15** | getter 保留，故这 15 处仍需改写转发目标                   |
| 合计                           | **34** | 与方案 §3 A'-1 第 5 条「把实际改动点数从 19 增到 34」一致 |

**两处实施者做了比本 ADR 更好/不同的选择，予以采纳**（详见
`docs/architecture/ContentTextView解耦方案.md` §1A）：

1. **`checkNotNull` 收敛而非 19 处 `?.`**（`state` 访问器）。
   把「未注入」从 19 个处理点收敛为 1 个失败点，且下游全部保持非空类型。
2. **保留 `pageFactory`/`pageDelegate` 两个透传 getter**（转发目标改为 `state`）。
   本 ADR 方案曾建议删除；复核后撤回该建议——保留使 13 处调用点写法统一，
   改动面从 17 处降到 2 处。**代价是本步实际改动点从 19 涨到 34**，这是明知的取舍。

**A'-1 落地后的门禁实测**：

| 门禁                          | 期望                     | 实测   | 结论               |
| ----------------------------- | ------------------------ | ------ | ------------------ |
| 门禁 2子模式 `callBack.run {` | 10（`callBack.` 裸计数） | **10** | 符合 A'-1 终点预期 |
| 门禁 4 引擎成员未被误删       | 3                        | **3**  | 通过               |
| 门禁 7 `state.` 访问器命中    | 19                       | **19** | 通过               |

#### 5.2 A'-2：上层视图度量本地化

A'-2 已落地，上层视图度量已从外壳链路彻底本地化。

| 方案原设计                                | 实际落地                                                                   | 结论                                |
| ----------------------------------------- | -------------------------------------------------------------------------- | ----------------------------------- |
| 新增 `private var pageView: PageView?`    | 一致（`ContentTextView.kt:140`）                                           | 一致                                |
| `attachPageView(view: PageView)`          | 一致，且**额外照 `attachRenderState` 补了 `===` 比对 + `LogUtils.e` 留痕** | **优于方案**                        |
| `PageView.init` 内 `attachPageView(this)` | 实现为 `PageView.attachPageView()` 无参转发 + `init` 内调用                | 与既有 `attachRenderState` 同款形态 |
| 兜底形态 `val pv = pageView ?: return`    | **改为访问器 `parentView` + `checkNotNull`**（`:164-165`）                 | **偏离方案，理由见下**              |
| `ReadBookActivity.kt:925` 改直读          | `top.coerceAtLeast(readView.curPage.headerHeight.toFloat())`               | 一致                                |

**偏离 1：`parentView` 用 `checkNotNull` 而非方案原文的 `?: return`（须留痕）。**

方案原文写 `val pv = pageView ?: return`。落地改为访问器收敛：

```kotlin
private val parentView: PageView
    get() = checkNotNull(pageView) { ... }
```

依据是方案 §1A.4 新立的判据「**这个『取不到』是否在预期路径内**」：

- **不是**预期路径内的业务越界（那是 `emptyPage` 的场景），
  而是**接线缺失**：注入点是 `PageView` 自己的 `init`，与本视图 inflate 同属一次构造，
  不存在跨生命周期窗口；两个取值点又都在触摸路径上，晚于 inflate 若干个生命周期阶段。
- **静默 `return` 的后果比抛异常更糟**：`selectStartMoveIndex` 在调完 `upSelectedStart` 后
  **还会执行 `upSelectChars()`**。若静默 return，引擎侧选区照常前进、
  外壳手柄却停在旧位置，表现为**菜单错位且无任何日志可查**。
- 故沿用 `state` 访问器的同款形态，把失败收敛为 1 个爆点，栈直指 `attachPageView`。

**「取不到」会不会真的发生？——已实测排除**：
`upSelectedStart`/`upSelectedEnd` 是 `private`，唯一调用点是选择端点跟随方法，
二者只经 `PageView.selectStartMoveIndex`/`selectEndMoveIndex` 暴露；
而 `ReadView` 内这两个方法的**全部 6 个调用点都写 `curPage.`**
（`ReadView.kt:540/541/727/728/737/738`），`prevPage`/`nextPage` 从不调用。
故读到这两个取值的 `ContentTextView` **必定是 `curPage` 的那一个**。

> **这条实测同时锁定了「零行为变更」的数值等价性**：
> 原路径 `callBack.headerHeight` → `ReadBookActivity` 转发 val → `readView.curPage.headerHeight`；
> 新路径 `pv.headerHeight` → 本视图的直接上层视图。
> 二者恒等**不是因为「都是 PageView」（三个 PageView 同构，但这是巧合不是依据）**，
> 而是因为上面实测的「读取者必定属于 `curPage`」。
> 这个区别很重要：若将来 `prevPage`/`nextPage` 也接入选择端点跟随，
> 新路径会取各自上层视图（**正确**），而旧的 Activity 转发链仍会取 `curPage`（**那时才是 bug**）——
> 即 A'-2 在修掉一个潜在的、尚未发生的取值错配，而不是引入它。

**A'-2 的正确判据是「`callBack.run {` → 0」，不是裸计数 8**（口径教训，详见方案门禁 2）：
A'-2 只改上层视图度量，`run{}` 块内另外 2 个成员 `upSelectedStart`/`upSelectedEnd`
按方案仍属A'-3 的 `SelectionHost`，故 `run{}` 消失后
**以两个显式限定调用的形式继续存在**，裸计数净数不变。
若按裸计数写死 8，会把一次正确的改动误判为「少改了一处」并诱发反向修改。

**A'-2 落地后的门禁实测**：

| 判据                  | 期望  | 实测   | 结论                               |
| --------------------- | ----- | ------ | ---------------------------------- |
| `callBack.run {`      | **0** | **0**  | 通过（这才是本步验收判据）         |
| `callBack.`（裸计数） | 8     | **10** | **预期中间态，不算失败**，理由同上 |

#### 5.3 A'-3：`SelectionHost` 拆分

A'-3 已落地，`CallBack` 接口整体消失，`ContentTextView` 不再持有任何外壳引用。

| 方案原设计                                                | 实际落地                                                                                                            | 结论                                                  |
| --------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| `CallBack` 拆为 `SelectionHost`（8 成员）                 | `interface SelectionHost`（`ContentTextView.kt:1305`），**8 成员实测一致**                                          | 一致                                                  |
| 字段可空 + `attach`/`detach`（`===` 比对 + `LogUtils.e`） | `selectionHost: SelectionHost?`（`:75`，`private`）+ `attachSelectionHost`（`:78`）/ `detachSelectionHost`（`:91`） | 一致                                                  |
| 开头删 4 个死成员                                         | 连同 A'-2 后成为死成员的 `headerHeight`/`imgBgPaddingStart`，**共删 6 个**                                          | **优于方案**（执行者按A'-2 的实际结果合并了删除批次） |
| 8 处调用点加 `?.`                                         | **10 处**（含 A'-2 遗留的 2 处 `upSelectedStart`/`upSelectedEnd`）                                                  | 一致                                                  |
| `isSelectingSearchResult` 提到三重循环外                  | `:1070`                                                                                                             | **零行为变更优化**，理由见下                          |
| Activity 侧 6 个转发 `override val` 删除                  | 门禁 5 实测 **0**                                                                                                   | 通过                                                  |
| Activity `:169` 改接口                                    | `ContentTextView.SelectionHost,`（`:169`），门禁 6 实测恰好 1 行                                                    | 通过                                                  |

**偏离 2：`isSelectingSearchResult` 提到三重循环外（须留痕）。**

`upSelectChars`（`:1061`）的三重嵌套循环（`for (relativePos) → for (lineIndex, textLine)
→ for (charIndex, column)`）体内，原有 `column.isSearchResult = column.selected &&
selectionHost?.isSelectingSearchResult == true`。落地改为循环外读取一次：

```kotlin
val selectingSearchResult = selectionHost?.isSelectingSearchResult == true
```

理由与 ADR §6 的性能裁决同源：循环体遍历页窗口内的**全部文本列**
（跨页选择时 `last = 2`，即 3 个页窗口），按每页 500–800 列估算，
**单次调用约 1500–2400 次求值**，而 `ACTION_MOVE` 按帧触发。
循环内不修改该值（已核对：`selectionHost` 在整个 `upSelectChars` 内不被重新赋值），
故**一次读取与逐次读取语义等价，零行为变更**。

> **维护纪律**：若将来往 `upSelectChars` 循环体内加入对 `selectionHost` 的重新赋值，
> 必须把这条读取重新移回循环体内，否则会读到过期值。

**`:451` 的 `?.` 折叠是等价折叠，不是退化**（实测 `oldClickImg` 实现确认）：

```kotlin
handled = selectionHost?.oldClickImg(src) == true
```

`oldClickImg`（`ReadBookActivity.kt:1700`）在 URL 不匹配时走
`urlOptionMap?.get("js") ?: return false`，即**只在匹配并成功派发时才返回 true**。
故 `selectionHost?.oldClickImg(src)` 在 `selectionHost` 为 null 时折叠为 `null`，
`null == true` 为 `false`，与「图片未处理、事件继续下传」的既有语义**完全一致**。

**A'-3 落地后的门禁实测（全部实测，非推断）**：

| 门禁                                   | 期望      | 实测                   | 结论 |
| -------------------------------------- | --------- | ---------------------- | ---- |
| 门禁 1 `activity as CallBack`          | 无输出    | **无输出**（退出码 1） | 通过 |
| 门禁 2 `callBack` 标识符               | 无输出    | **0**                  | 通过 |
| 门禁 3 挂载完整（修正后正则）          | **7**     | **7**                  | 通过 |
| 门禁 4 引擎成员未被误删                | 3         | **3**                  | 通过 |
| 门禁 5 Activity 转发 val 归零          | 无输出    | **0**                  | 通过 |
| 门禁 6 Activity 只实现 `SelectionHost` | 恰好 1 行 | **1 行**（`:169`）     | 通过 |
| 门禁 7 `state.` 命中                   | 19        | **19**                 | 通过 |

**编译与 lint（执行者实测记录）**：`:app:compileAppMaxDebugKotlin` BUILD SUCCESSFUL；
lint Error 数 = 8，与基线一致（`PullRefresh`×2 / `MoreConfigDialog`×2 /
`PullRequestIndicatorTransform` / `AppImage` / `ShDrawer` / `ShCalendar`），
**无新增**。

> **未验证项（如实标注）**：方案 §4.2 的 10 项实机走查**全部未执行**——
> 本轮工作环境无设备。运行时行为（触摸选择端点、跨页选择、搜索结果高亮、
> 图片四种点击路径、边界返回）**均未验证**，需用户在真机上执行后方可下结论。
> 本文只记录静态门禁与编译/lint 的实测结果。

### 6. `callBack` 求值方式裁决（按需安全转型 vs 一次性持有）—— 已被 A'-3 消解，留档备查

> **本节的裁决对象已不复存在**。A'-3 落地后 `callBack` 字段整体消失
> （`grep -c "callBack" ContentTextView.kt` 实测 **0**），
> 本文原先讨论的 `by lazy` / `checkNotNull` 二选一不再需要。
> 本节保留作为**决策留档**：其中的性能实测（`upSelectChars` 三重循环的 O(列数) 求值）
> 已被 A'-3 的「提到循环外」优化继承，见 §5.3。
>
> 以下裁决为 A'-1 到 A'-3 之间的过渡形态，**不是最终形态**。

**结论：采纳 (b)，回退为一次性持有 + `checkNotNull`**：

```kotlin
private val callBack: CallBack by lazy(LazyThreadSafetyMode.NONE) {
    checkNotNull(activity as? CallBack) { "ContentTextView 的宿主未实现 CallBack" }
}
```

**裁决依据（先看频次实测，再看单次成本）**：

A'-1 后 `callBack.` 剩 10 处。逐处映射到所属方法（实测，非按行号猜）：

| 所属方法                            | 触发条件                        | 频次                           |
| ----------------------------------- | ------------------------------- | ------------------------------ |
| `longPress`                         | 长按命中图片列                  | 用户手势 1 次                  |
| `click`                             | 单击（4 处调用）                | 用户手势 1 次                  |
| `selectAutoPage`                    | 端点停边缘 800ms 后翻页         | 每次翻页 1 次                  |
| `upSelectChars`                     | 选择端点更新                    | **每次 `ACTION_MOVE` 1 次**    |
| `upSelectedStart` / `upSelectedEnd` | 选择端点更新                    | **每次 `ACTION_MOVE` 各 1 次** |
| `cancelSelect`                      | 取消选择 / `ReadView.onDestroy` | 用户手势 1 次                  |

**先修正一个前提**：A'-1 后已**不存在**每帧路径上的 `callBack` 访问——
`onDraw` / `computeScroll` / `dispatchTouchEvent` / `preRenderPage` 内**零 `callBack`**。
「`isScroll` 11 处/帧」已全部改走 `state`，该前提在 A'-1 后**失效**。

**但仍需回退，理由是一处被漏掉的热点**：
`upSelectChars`（`ContentTextView.kt:1011`）的 `callBack.isSelectingSearchResult`
位于**三重嵌套循环体内**——
`for (relativePos) → for (lineIndex, textLine) → for (charIndex, column)`，
遍历页窗口内**全部文本列**（跨页选择时 `last = 2`，即 3 个页窗口）。
按每页500–800 列估算，**单次调用约 1500–2400 次 `callBack` 求值**；
`ACTION_MOVE` 在拖动选择端点时按帧触发（60–120 Hz），
即 Context 链遍历可达**每秒 10 万次量级**。

单次成本虽小（`getCompatActivity` 是 `tailrec`，正常 1–2 跳），
但**在三重循环内重复十万次**是纯浪费，且 `?.` 与 `checkNotNull` 都无法避免求值本身。

**判据不是「热路径能否接受」，而是「求值次数是否随数据量放大」**：
`isScroll` 那 11 处求值次数是**常数**（每次事件 1 次），可接受；
`upSelectChars` 这一处是**O(列数)**，不可接受。

**为什么用 `by lazy(NONE)` 而非构造期 `init{}`**：
构造期求值会**丢掉显式失败信息**（抛在 inflate 中途，栈里看不出是哪个宿主），
正是 ADR Background 要修的第 1 条问题。`by lazy` 把失败推迟到首次访问，
**失败信息仍直指本行**，同时只求值一次。

> **更彻底的处置（推荐给 A'-3）**：A'-3 把8 个外壳成员迁到 `SelectionHost` 后，
> `callBack` 整个消失，此处的 `by lazy` 一并删掉——
> **不要把 `by lazy` 当最终形态**，它是 A'-1 到 A'-3 之间的过渡措施。
> A'-2 也可提前消掉 2 处（`run{}` 块改写后不再经过 `callBack`）。

### 7. A'-3 窗口期安全性实测（`SelectionHost` 取值形态的依据）

上一轮标注为「推理非实测」的那条**已实测**，结论是**窗口期安全**：

**窗口定义**：`BaseActivity.onCreate` 内 `setContentView`（`:105`）
到 `onActivityCreated`（`:127`）之间。二者在**同一个同步 `onCreate` 调用栈**内，
中间无任何让出主线程的调用（无 `post`、无 `Looper.loop`、无异步等待）。

**窗口内不可能到达 A'-3 的 8 个调用点**，逐条实测：

| 到达路径                                                                     | 是否可能在窗口内触发 | 实测依据                                                                                                                             |
| ---------------------------------------------------------------------------- | -------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| 触摸（`click`/`longPress`/`upSelectedStart`/`upSelectedEnd`/`cancelSelect`） | **否**               | 触摸派发需视图已attach 到 window；`setContentView` 仅 inflate 到decor view，window attach 发生在 `onResume` 之后（Android 框架时序） |
| `upSelectChars`                                                              | **否**               | 仅由 `upSelectedStart`/`upSelectedEnd` 触发，根同触摸                                                                                |
| `selectAutoPage`                                                             | **否**               | 由 `postDelayed(selectAutoPageRunnable, 800L)`（`ContentTextView.kt:117` 区段常量）触发，需主线程消息循环推进                        |
| `onImageLongPress`                                                           | **否**               | 同 `longPress`                                                                                                                       |
| `onSelectAutoPageTurned` / `onCancelSelect`                                  | **否**               | 分别由 `selectAutoPage` 动画结束回调、`cancelSelect` 触发，根同上述                                                                  |

**另实测排除「`observeLiveBus` 同步回调」这条疑虑**（这是本条最易想当然的地方）：

`observeLiveBus()`（`:117`）确实在 `onActivityCreated`（`:127`）**之前**注册订阅。
若这些订阅在注册时同步回调，就可能在窗口内触达 `callBack`。
**逐个穷举 15 个 observer 的方法体**（`ReadBookActivity.kt:2374-2460`），
结果是**只有一个observer 触达 `curPage`**：
`observeEvent<Boolean>(PreferKey.textSelectAble)`（`:2428`）→
`readView.curPage.upSelectAble(it)`（实测 `PageView.upSelectAble` 方法体
**只做 `binding.contentTextView.selectAble = selectAble` 赋值，不碰 `callBack`**）。

其余 14 个 observer 触及 `readView` 的路径为
`upTime`/`upBattery`/`upBg`类或纯 ViewModel 赋值，
以及 `UP_CONFIG`/`UP_CONFIG_V2` 走 `ReadViewController`——**均不触达 A'-3 的 8 个调用点**。
故即便同步回调，窗口期也不存在 `callBack`（未来 `selectionHost`）的实际访问。

> **一处不确定，如实标注**：项目在 `App.kt:118` 配了
> `LiveEventBus.config().lifecycleObserverAlwaysActive(true)`，
> 其语义是「观察者始终活跃，不受 Lifecycle 状态限制」。
> `observeEvent` 封装（`utils/EventBusExtensions.kt:68`）传的是 `Observable.observe(this, o)`，
> **该全局开关是否使其绕过宿主 lifecycle 门控、从而在 `onCreate` 期间即激活，
> 我未能读到 LiveEventBus 1.8.14 的实现源码（本地 gradle 缓存无该 artifact），
> 按 §1.12.1 不做断言**。
>
> 但**这条不确定性不影响上面的结论**：因为结论不是靠「observer 未激活」推出的，
> 而是靠「**即使激活，其方法体也不触达那 8 个调用点**」——
> 后者已由穷举方法体证实。**结论对前提的依赖被消掉了**，这是写结论时应追求的稳健性。

**结论**：`SelectionHost` 用**可空 + `?.`** 是安全的，
窗口期内 8 个调用点全部不可达，不会静默吞掉选择交互。
且**必须用可空而非 `checkNotNull`**——若用 fail-fast，一旦上述任一推理被推翻
（例如将来新增一条 attach 前可达的调用路径），就会把「静默降级」变成「崩溃」。

> **维护纪律**：若A'-3 之后新增成员到 `SelectionHost`，
> 必须重跑本节表格——**新增成员要确认它不可能在attach 前被调用**，否则不能沿用可空形态。

## Consequences

### 正面

- `ContentTextView.kt:126` 的 `activity as CallBack` 归零，引擎不再依赖隐式全局查找，
  可脱离 Activity 单测（注入假 `RenderState` / `SelectionHost` 即可）。
- 高频路径（`isScroll` 11 处）由「ContentTextView → Activity → ReadView」三跳降为
  「ContentTextView → ReadView」一跳，去掉一次 Activity 字段读与一次接口分派。
- `ReadBookActivity` 少 **9** 个成员：6 个纯转发 `override val`（`:246`、`:260-264`）
  - 3 个纯转发 `override fun`（`:941-943`、`:955-957`、`:968`）。
- 依赖方向单向化：`Activity → ReadView → PageView → ContentTextView` 全部向下，
  不存在引擎反向依赖外壳。

### 负面 / 代价

- 29 处调用点全部要改写，落在 `onDraw`（`:148`）、`preRenderPage`（`:226/229`，**跑在
  `renderThread` 后台线程**）、`touch`/`touchRough`（`:719/769`）等热路径。
  改错直接白屏、错选或触摸失效。
- `RenderState.isScroll` 与 `DataSource.isScroll`（`page/api/DataSource.kt:16`）
  同名，`ReadView` 的 `override var isScroll`（`ReadView.kt:113`）需同时覆写两者。
  Kotlin 允许一个声明覆写多个同签名继承声明，但**必须在 A'-1 第一步编译验证**，
  失败则改为 `RenderState` 换名。
- `SelectionHost` 引入可空语义：构造期到 `onActivityCreated` 之间窗口内为 null。
  该窗口内**不可能有交互事件**（`setContentView` 尚未返回，视图树未attach，
  `dispatchTouchEvent` 不可能到达），故 8 处`?.` 安全；但这是**新增的推理结论**，
  落地时须按 §1.12.1 复核 `dispatchTouchEvent` 的实际可达时机。
- 预估 2.5 人日（低于 deferral 版的 3 人日+），**该数字未经实测校准**。
  **实施后回填**：三步实际均已落地，但**本 ADR 不记录实际工时**——
  工时无度量依据，不做估算式追记。

### 风险

改动落在渲染热路径且跨后台渲染线程。缓解措施：
每步一个 commit、`RenderState` 与`SelectionHost` 分开落地、
静态门禁 8 条（见 `docs/architecture/ContentTextView解耦方案.md` §5）、
实机走查 12 条（见同文 §4.2）。

**实施后残余风险（不随静态门禁通过而消除）**：

| 残余风险                                                                   | 为何静态门禁管不到                         | 处置                                                                  |
| -------------------------------------------------------------------------- | ------------------------------------------ | --------------------------------------------------------------------- |
| 运行时行为未验证（触摸选择端点、跨页选择、搜索结果高亮、图片四种点击路径） | 门禁只判源码形态，判不了运行结果           | 方案 §4.2 走查项**全部待用户验证**（本轮工作环境无设备）              |
| `selectionHost` 可空窗口期                                                 | 结论来自可达性穷举推理（§7），非运行时观测 | 若将来给 `SelectionHost` 新增成员，重跑 §7 表格（见 §7 维护纪律）     |
| `parentView` / `state` 的 `checkNotNull` 抛异常路径                        | 只在接线缺失时触发，正常路径不经过         | 保持现状；真触发时爆点栈已直指 `attachPageView` / `attachRenderState` |

## Related ADRs

- ADR-0002（`ReadView.callBack` 显式注入）——本 ADR 的注入范式（可空 + `attach/detach`
  - `===` 比对 + `LogUtils.e` 留痕）刻意与之一致；ADR-0002 §5 记录的「另案立项」即本文。
- ADR-0003（`UP_CONFIG` 固化为 `ReadViewController`）——`ReadViewController`（改造 B）
  依赖 `ReadView` 持有稳定的注入入口，本 ADR 不改动 `attachCallBack` 的签名与时机。
- **ADR-0005（宿主回调硬转型缺陷模式立项）**——本文 Background 描述的
  「Context 链隐式查找 + 裸转型 + 爆点不可诊断」是**跨文件的一类缺陷**，
  不止 `ContentTextView` 一处。本文只消除了本文范围内的 1 处；
  余下 3 处（`MangaMenu.kt:46`、`SearchMenu.kt:33`、`PageView.kt:47`）
  已由 ADR-0005 正式立项，**Status 为「已立项未实施」**——
  此处点名登记，避免缺陷随本文的完成而被连带遗忘。
