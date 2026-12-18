# `ContentTextView.callBack` 解耦实施方案

配套 ADR：`docs/decisions/ADR-0004-content-text-view-callback-deferral.md`（实施版）
上游背景：`docs/architecture/阅读页架构解耦方案.md` §1.11（deferral 依据）、§1.12（方法论）

本文只处理「UI 外壳↔ 引擎」的边界。不触碰 `TextChapterLayout`（3033 行）、
`ContentTextView` 自绘渲染逻辑（1262 行），不做 Compose 化。
`TextMenuConfigDialog` 去 M3 与 `getProcessTextApps` 下沉是另案（§3.4），不混入本文。

> **行号锚点说明（重要）**：`ContentTextView.kt` 在本文编写期间被其他改动追加了 60 行
> （1203 → 1262 行，`git diff --stat` 实测），本文所有行号已按**改动后**的文件重新核对。
> **关键计数未变**：`grep -c "callBack\."` 仍为 **29**（已实测），
> 接口仍为 **17 成员**（现位于 `:1197-1224`），成员构成与调用点结构完全一致。
> 若后续该文件继续变动，**以 `grep` 复核为准，不要直接沿用本文行号**——
> 这是 §1.12.2「计数与实测不符时先怀疑口径」的延伸：
> 行号与计数都只是某个时点的快照，**代码结构才是结论**。

---

## 1. 基线事实（实测，与 ADR-0004 deferral 版的差异已标注）

### 1.1 创建链与注入时机

```
BaseActivity.onCreate（BaseActivity.kt:100-128）
  :105  setContentView(binding.root)
        └─ ViewBinding inflate → ReadView 构造
             └─ ReadView.init（ReadView.kt:202-216）
                  :204upBg() :205 setWillNotDraw(false) :206 upPageAnim()
                       └─ pageDelegate setter（ReadView.kt:107-112）→ upContent()（:814）
                            └─ :835 callBack?.screenOffTimerStart()   ← ADR-0002 的构造期 null
                  :209  addView(nextPage)   ← 触发 by lazy
                  :210  addView(curPage)← 触发 by lazy
                  :211  addView(prevPage)   ← 触发 by lazy
                       └─ PageView(context) 构造（PageView.kt:44）
                            :46 binding = ViewBookPageBinding.inflate(inflater, this, true)
                                 └─ view_book_page.xml 内联 <ContentTextView>
                                     └─ ContentTextView 构造 → init{...}（:105-107）
  :117  observeLiveBus()          ← 与 onActivityCreated 不是同一个函数
  :127  onActivityCreated(...)    ← ReadBookActivity 在 :341 注入 readView.callBack
```

**关键时序事实**：`setContentView`（`:105`）早于 `onActivityCreated`（`:127`）。
因此 **Activity 在 `ContentTextView` 构造期尚不可作为注入源**（它当然存在，
但页面尚未走到可注入的钩子；而 `ReadView.callBack` 的注入点 `ReadBookActivity.kt:341`
就在 `onActivityCreated` 内，晚于全部 inflate）。

### 1.2 `activity` 扩展的真实实现

`ContentTextView.kt:126` 的 `activity` → `ViewExtensions.kt:71` `View.activity`
→ `ViewExtensions.kt:62-69` `getCompatActivity`：沿 `ContextThemeWrapper.baseContext` 链回溯，
命中 `AppCompatActivity` 则返回，`else -> null`。查找失败 → `as CallBack` 抛 NPE；
类型不符 → `ClassCastException`。

### 1.3 `CallBack` 接口 17 成员（`ContentTextView.kt:1197-1224`）

deferral 版记为 11 成员，**已过期**。逐成员归属见 ADR-0004 Decision §2。

### 1.4 29 处 `callBack.` 调用点（口径：`callBack` 后紧跟 `.` 的行）

| 成员                                            | 处数   | 行号                                                    |
| ----------------------------------------------- | ------ | ------------------------------------------------------- |
| `isScroll`                                      | **11** | 168, 246, 249, 488, 739, 789, 878, 903, 976, 1020, 1154 |
| `pageDelegate`                                  | 3      | 107（私有别名）, 530, 550                               |
| `clickImg`                                      | 3      | 339, 354, 365                                           |
| `run {`（`upSelectedStart`/`upSelectedEnd` 块） | 2      | 1003, 1009                                              |
| `pageFactory`                                   | 1      | 106（私有别名）                                         |
| 其余 9 个成员各 1 处                            | 9      | 306, 362, 536, 558, 560, 700, 990, 1043, 1169           |

> **订正**：`headerHeight` / `imgBgPaddingStart` **不在这 29 处里**。它们只出现在
> `:983`/`:989` 两个 `callBack.run { }` 块的**块体内**（`:984`、`:990`），
> 被 `run` 接收者隐式带走，`grep "callBack\."` 匹配不到。deferral 版按独立调用点计算，
> 高估了影响面。§1.12.2 的口径纪律在此再次生效。

### 1.5 Activity 侧 9 个纯转发成员

| 成员                         | 行号       | 实现                                                 |
| ---------------------------- | ---------- | ---------------------------------------------------- |
| `isScroll`                   | `:246`     | `get() = binding.readView.isScroll`                  |
| `pageFactory`                | `:260`     | `get() = binding.readView.pageFactory`               |
| `pageDelegate`               | `:261`     | `get() = binding.readView.pageDelegate`              |
| `headerHeight`               | `:262`     | `get() = binding.readView.curPage.headerHeight`      |
| `imgBgPaddingStart`          | `:263`     | `get() = binding.readView.curPage.imgBgPaddingStart` |
| `pageAnimationSpeed`         | `:264`     | `get() = binding.readView.defaultAnimationSpeed`     |
| `onSelectPageShift`          | `:941-943` | `= binding.readView.shiftSelectAnchor(offset)`       |
| `onSelectPageTurnStart`      | `:955-957` | `= binding.readView.dismissSelectionMagnifier()`     |
| `onLongScreenshotTouchEvent` | `:968`     | `= binding.readView.onTouchEvent(event)`             |

### 1.6 `headerHeight` / `imgBgPaddingStart` 的真实数据源是直接上层视图

`PageView.kt:55-60`：

```kotlin
val headerHeight: Int get() {
    val h1 = if (binding.vwStatusBar.isGone) 0 else binding.vwStatusBar.height
    val h2 = if (binding.llHeader.isGone) 0 else binding.llHeader.height
    return h1 + h2 + binding.vwRoot.paddingTop
}
```

`PageView.kt:61-64`：

```kotlin
val imgBgPaddingStart: Int get() = binding.vwRoot.paddingStart
```

布局 `view_book_page.xml` 中 `ContentTextView`（`content_text_view`）是
`vw_root`（ConstraintLayout）的**直接子节点**。故这两个量是**上层视图的测量结果**，
`ContentTextView` 持有 `PageView` 引用即可，不需要任何接口。
deferral 版把二者划进「`ReadView` 实现的 `RenderState`」是错归一层。

---

## 1A. A'-2 / A'-3 复核（基于 A'-1 落地后的代码现状）

> 本节写于 A'-1 **已落地**之后，依据是当前代码实测，不是 A'-1 落地前的推测。
> 行号以当前工作区为准（`ContentTextView.kt` 1283 行 / `ReadView.kt` 1053 行 /
> `ReadBookActivity.kt` 2513 行）。

### 1A.1 A'-1 实际落地形态（复核基准）

| 项                                  | 方案原设计                 | **实际落地**                                                         | 是否一致                 |
| ----------------------------------- | -------------------------- | -------------------------------------------------------------------- | ------------------------ |
| 注入入口                            | `attachRenderState(state)` | `attachRenderState`（`ContentTextView.kt:79`）                       | 一致                     |
| 注入点                              | `ReadView.init` 尾部级联   | `attachRenderStateToPages()`（`ReadView.kt:234-235`），调用点 `:224` | **一致**                 |
| 字段可空 + 访问期收敛               | 字段可空、访问点 `?.`      | 字段可空 + **`state` 访问器用 `checkNotNull`**（`:96-99`）           | **有意的更优解，见1A.2** |
| `pageFactory`/`pageDelegate` getter | 建议删除                   | **保留**，改为转发 `state`（`:131-132`）                             | 见 1A.3                  |

`RenderState`（`ContentTextView.kt:1256-1283`）实际 7 成员，
`ReadView`侧实现见 `:63`（类声明）、`:118`（`isScroll`，同时覆写 `DataSource.isScroll`）、
`:123`（`defaultAnimationSpeed`）、`:759`、`:761`、`:763`。
**ADR 预测的「`isScroll` 双覆写」风险已解决**——Kotlin 允许一个声明覆写多个同签名继承声明，
实测编译通过（ADR 中列为「第一编译风险点」，现已排除）。

### 1A.2 落地采用了 `checkNotNull` 而非 `?.`——比方案更优，予以采纳

`:96-99` 的 `state` 访问器**故意不做 `?:`兜底**，理由写在注释里：
取不到就是接线漏了，静默兜底会把「没注入」伪装成「没有下一页」，让渲染画出空白页却查不到原因。

**这个选择比我的方案好，理由有三**：

1. 我在方案里让19 处调用点各自 `?.`，等价于把「未注入」这一种状态**在19 个点各自处理**，
   漏一处就是静默降级；收敛到访问器后**只有 1 处失败点**，爆点栈直接指向
   `attachRenderState`。
2. 19 处 `?.` 会让真实取值路径上多出 19 个可空分支（尤其 `:267`/`:270` 在后台渲染线程），
   收敛后**下游全部保持非空类型**，编译期即可证明没有静默降级。
3. 与 ADR-0002 的 `?.` 选择**表面相反但依据不同**：ADR-0002 的回调在构造期**必然**为 null
   （`upContent` 构造期必调），是既成事实；本处「未注入」是**接线 bug**，本就不该发生。

**代价**：`renderState` 为 null 时会抛 `IllegalStateException` 而非静默降级。
A'-2/A'-3 必须保证「注入先于任何访问」，这是下两步行序的硬约束。

### 1A.3 getter 未删除——修正我上一轮的建议

我上一轮建议删除 `:106`/`:107` 两个透传 getter。**实际落地保留了它们**
（现 `:131-132`，转发目标改为 `state`）。复核后我认为**保留是对的**，理由：

- 这两个 getter 现有 **13 处**调用点（`pageFactory` 9 处 + `pageDelegate` 4 处）。
  删除后这些点要全部改成 `state.pageFactory.…` / `state.pageDelegate?.…`，
  其中 `:260 pageFactory.run { }` 这类**带接收者的 lambda** 改写后
  接收者是可空的 `TextPageFactory?`，块内 4 个 `nextPage.render(view)` 等调用
  要全部再加一层 `?.`，**反而更绕、更易错**。
- 保留 getter 让「相对页工厂」这个概念在 13 处调用点保持统一写法，
  改动面从 17处降到 2 处（只改 getter 本身），**回归风险显著低于我的建议**。
- getter 的转发目标从「Activity 绕一圈」变成「更上层视图直读」，
  **耦合性质已经改变**，保留外壳不掩盖来源。

**结论：撤回上一轮「删除 getter」的建议。**这是执行者比我更优的判断。

### 1A.4 A'-2 的两个 `run{}` 块：方案仍成立，且依赖关系已变化

**当前状态**（`ContentTextView.kt:1023-1033`）：

```kotlin
private fun upSelectedStart(x: Float, y: Float, top: Float) {
    callBack.run {
        upSelectedStart(x + imgBgPaddingStart, y + headerHeight, top + headerHeight)
    }
}
```

**问题一「依赖 `upSelectedStart` 仍在旧接口上」是否成立？—— 仍然成立，但原因变了。**

`CallBack`（`:1224-1246`）现为 11 成员，`RenderState` 已剥走 7 个。
`upSelectedStart`（`:1234`）/ `upSelectedEnd`（`:1235`）/ `headerHeight`（`:1225`）/
`imgBgPaddingStart`（`:1226`）**都还在 `CallBack` 上**，所以
「`callBack.run { }` 的接收者仍提供这 4 个成员」这个前提**未变**，A'-2 的改法仍成立。

但**依赖的层级变了**：上一轮 `callBack` 是硬转型（构造期 `activity as CallBack`），
现在改成了 `checkNotNull(activity as? CallBack)`（`:64-67`）的**按需安全转型**。
这对 A'-2 有实质影响：

- `callBack` 属性改为**每次访问都重新查找 Activity**（`activity as? CallBack`）。
  `run{}` 块里的 `imgBgPaddingStart`/`headerHeight` 是**接口成员**，
  由 Activity 转发到 `binding.readView.curPage.headerHeight`（`ReadBookActivity.kt:262-263`）。
  **取值路径与改写前完全一致**（都经 Activity 转发），所以 A'-2 改写后
  `x + pv.imgBgPaddingStart` 与原 `x + imgBgPaddingStart` 数值等价。
- 但 A'-2 之后 `callBack.run { }` 的两个块**不再需要 `run{}` 接收者**了
  （`upSelectedStart`/`upSelectedEnd` 走 `selectionHost`，
  `headerHeight`/`imgBgPaddingStart` 走 `pageView`），
  `run{}` 这个「带接收者 lambda」形态在 A'-2 之后**彻底消失**。

**问题二 `pageView` 注入是否仍可行？—— 可行，`PageView` 侧无需新增任何东西。**

`PageView` 的 `headerHeight`（`:55-60`）与 `imgBgPaddingStart`（`:61-64`）
**原样保留**，数据源是它自己的 `binding`（`vwStatusBar`/`llHeader`/`vwRoot`）。
所以 A'-2 只需：

- `ContentTextView` 新增 `private var pageView: PageView? = null` + `attachPageView`
- `PageView.init` 内加一行 `binding.contentTextView.attachPageView(this)`
- 两个 `run{}` 块改为显式三元读取

**问题三 `:1138-1140` 的 `emptyPage` 兜底是否已被A'-1 采纳？—— 已采纳，方案可关闭。**

A'-1 把 getter 保留了，所以 `:1159-1161`（现行号）**仍是 `pageFactory.nextPage` 等裸名**，
经 `:131` 的 getter → `state.pageFactory`，类型仍是**非空 `TextPageFactory`**，
**故不存在我上一轮担心的可空兜底问题**。`relativePage`（`:1156` 附近）
返回非空 `TextPage` 的契约未变。

> **「沿用既有先例」的判断（team-lead 要求补入）**：
> `relativePage` 的 `else` 分支已有`?: emptyPage` 兜底（读实现确认），
> 若后续任何人要改这个函数的取值来源，**必须沿用 `emptyPage` 这个既有占位页**，
> 不要自造 `TextPage()`（会丢 `format()` 状态）或返回 null（破坏非空返回类型契约）。
> 这条先例的来源是 `companion object` 里 `emptyPage` 的注释
> 「相对页越界时的只读占位空页」。

> **兜底纪律（本ADR 范围内的通用规则）**
> A'-2/A'-3 后续若需为「取不到值」设兜底，**一律沿用该取值点所在函数已有的兜底写法**，
> 不自造、不跨函数借用。已确认的两处既有先例：
>
> | 取值点                                | 既有兜底                               | 含义                                |
> | ------------------------------------- | -------------------------------------- | ----------------------------------- |
> | `relativePage`（返回非空 `TextPage`） | `?: emptyPage`（`else` 分支）          | 越界/取不到 → 只读占位空页          |
> | `state`（`RenderState`，非空）        | `checkNotNull`（**不兜底**，显式失败） | 未注入 = 接线 bug，不伪装成「无值」 |
>
> **两处先例方向相反，不是自相矛盾**：
> `emptyPage` 兜的是**正常的业务越界**（相对页超出章节范围），
> `checkNotNull` 拒的是**非正常的接线缺失**。
> 判据是「这个『取不到』是否在预期路径内」。
> A'-2/A'-3 新增取值点时，先判这一点再选兜底形态。

### 1A.5 A'-3 的 `SelectionHost` 拆分：粒度需调整，从「两源」变「三源」

**复核结论：7+8+2 三源拆分仍成立，但落地顺序要改—— `CallBack` 现在处于「半拆」状态。**

当前 `CallBack` 的 11 个成员按性质分三类：

| 类别                           | 成员                                                                                                                                                                                                                                             | 归属               | 与我上一轮方案的关系                                                                                  |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------ | ----------------------------------------------------------------------------------------------------- |
| **已是死成员**（无任何调用点） | `pageFactory`（`:1227`）、`pageDelegate`（`:1228`）、`isScroll`（`:1229`）、`pageAnimationSpeed`（`:1232`）                                                                                                                                      | **应删**           | 一致：它们的数据源已在 `RenderState`，Activity 侧 `:246`/`:260`/`:261`/`:264` 四个转发 val 变纯死代码 |
| **A'-2 目标**                  | `headerHeight`（`:1225`）、`imgBgPaddingStart`（`:1226`）                                                                                                                                                                                        | 归 `pageView`      | 一致，但因 getter 保留，**删除时机要等 A'-2 完成**                                                    |
| **A'-3 目标：真外壳意图**      | `isSelectingSearchResult`（`:1233`）、`upSelectedStart`（`:1234`）、`upSelectedEnd`（`:1235`）、`onSelectAutoPageTurned`（`:1241`）、`onImageLongPress`（`:1242`）、`onCancelSelect`（`:1243`）、`oldClickImg`（`:1244`）、`clickImg`（`:1245`） | 归 `SelectionHost` | 一致，8 个                                                                                            |

**实测确认（`grep` 判定，按方法体而非裸计数）**：
`callBack.` 的 10 处调用点分布为
`onImageLongPress`（`:327`）、`clickImg`（`:380`/`:395`/`:406`）、
`oldClickImg`（`:383`）、`onSelectAutoPageTurned`（`:557`）、
`isSelectingSearchResult`（`:1011`）、`run{}`（`:1024`/`:1030`）、`onCancelSelect`（`:1064`）。
**其中 `run{}` 的 2 处属A'-2**（要改写为 `pageView` + `selectionHost`），
**其余 8 处属 A'-3**（对应上表 8 个外壳成员中的调用点）。
**4 个死成员零调用点**（`grep "callBack\.\(pageFactory\|pageDelegate\|isScroll\|pageAnimationSpeed\)"` 无输出）。

**拆分粒度不需要改，但落点顺序要调整**：
我上一轮写的 A'-3 是「一次拆 8 成员 + 删Activity 6 个转发 val」。
现在这 6 个转发 val 里，**只有 2 个（`:246` `isScroll`、`:264` `pageAnimationSpeed`）
要等A'-3 删，另 2 个（`:260` `pageFactory`、`:261` `pageDelegate`）
在 A'-1 落地后已经是纯死代码**（Activity 侧无自用点，且 `CallBack` 侧无调用点）。
`:262` `headerHeight`/`:263` `imgBgPaddingStart` 必须等 A'-2。

**新增建议（A'-3 的一部分）：把「删 4 个死成员」并入 A'-3 开头**，
不要留到后续——它们既无调用点又在 `CallBack` 上，继续挂着会让下一个读代码的人
误以为 `ContentTextView` 仍经 Activity 拿引擎状态，**这正是本 ADR 要消灭的耦合认知**。

**`checkNotNull` 语义对 A'-3 的影响（重要）**：
`SelectionHost` 用 `checkNotNull` 还是 `?.`？**不能照抄 A'-1 的 `checkNotNull`**，理由：

- `RenderState` 在 `ReadView.init` 尾部注入，**早于任何访问点**（已实测`state.` 的 19 处
  全在 `onDraw`/触摸/选择路径，全在首次布局之后），故`checkNotNull` 安全。
- `SelectionHost` 走 Activity 的 `onActivityCreated`（`ReadBookActivity.kt:341` 区域），
  **晚于 inflate**。虽然实测窗口内无交互事件可达，但**这是推理**（见 §2.4）。
- **建议**：`SelectionHost` 用**可空 + `?.`**（我原方案），**不照抄 `checkNotNull`**。
  理由是二者性质不同——`RenderState` 未注入是接线 bug（不可能发生），
  而 `SelectionHost` 未注入是**时序正常结果**（构造期确实还没有宿主）。
  对正常时序用 fail-fast 是把「正常」当「异常」，反而制造崩溃风险。
  若A'-3 执行者坚持统一风格，则**必须先实测证明 `onActivityCreated` 前所有调用点均不可达**。

### 1A.6 `callBack` 求值方式：建议回退为一次性持有（裁决）

**背景**：A'-1 把 `callBack` 从构造期硬转型改成了按需安全转型
（`ContentTextView.kt:64-67` `get() = checkNotNull(activity as? CallBack)`），
KDoc 论证「取值时机也不变（首次访问而非构造期），所以不引入新的时序窗口」。

**该论证不严谨，但结论方向（保留 checkNotNull）是对的。** 裁决见
`docs/decisions/ADR-0004-*.md` §6，此处只列落地形态：

```kotlin
private val callBack: CallBack by lazy(LazyThreadSafetyMode.NONE) {
    checkNotNull(activity as? CallBack) { "ContentTextView 的宿主未实现 CallBack" }
}
```

**A'-2/A'-3 的执行者请注意**：

1. **不要把 `by lazy` 当最终形态**。A'-3 把 8 个外壳成员迁到 `SelectionHost` 后，
   `callBack` 整个消失，这个 `by lazy` 随之删掉。
2. **A'-2 可提前消掉 2 处**：两个 `run{}` 块（`:1024`/`:1030`）改写后
   不再经过 `callBack`。
3. 若A'-1 执行者选择不改（保留按需安全转型），**A'-3 结束时该字段自然消失**，
   不构成遗留负担——但**在 A'-2 与 A'-3 之间这段时间，拖动选择端点会触发
   O(列数) 量级的重复求值**（`upSelectChars` 的三重循环，见 ADR §6），
   属可感知但不致崩的性能损耗。是否现在改由执行者权衡。

### 1A.7 A'-3 窗口期安全性：已实测，上一轮标注的「推理」升级为实测

上一轮标注为「需实测」的那条**已完成**，结论：**窗口期安全**。
完整实测表见 ADR §7，此处只列与 A'-3 执行者直接相关的三条：

| 结论                                                                                                                                             | 依据                                                                                                                                                                                             |
| ------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `setContentView`（`BaseActivity.kt:105`）到 `onActivityCreated`（`:127`）是**同一个同步 `onCreate` 栈**，中间不让出主线程                        | 两行都在 `onCreate` 内，其间无 `post`/`Looper.loop`/异步等待                                                                                                                                     |
| 8 个外壳调用点**全部需要触摸或 800ms 延时**才能到达                                                                                              | 逐点映射到所属方法：`click`/`longPress`（触摸）、`upSelectedStart`/`upSelectedEnd`/`upSelectChars`（跟随触摸）、`selectAutoPage`（`postDelayed` 800L）、`onSelectAutoPageTurned`（翻页动画回调） |
| `observeLiveBus()`（`:117`）虽在窗口内注册，但**15 个 observer 逐个穷举后，唯一触达 `curPage` 的是 `upSelectAble`**，它只赋值字段不碰 `callBack` | 实测 `PageView.upSelectAble` 方法体                                                                                                                                                              |

> **一处如实标注的不确定性**：项目在 `App.kt:118` 配了
> `lifecycleObserverAlwaysActive(true)`，其是否使 observer 绕过宿主 lifecycle 门控、
> 从而在 `onCreate` 期间即激活，**未能读到 LiveEventBus 1.8.14 实现源码**（本地无缓存），
> 按 §1.12.1 不做断言。
> **但结论不依赖它**——结论靠的是「即使激活也不触达那 8 个点」，已由方法体穷举证实。
> 这就是把结论与其前提**解耦**，避免前提被推翻时结论一起失效。

**因此 A'-3 用可空 + `?.` 是安全的**，且**必须用可空而非 `checkNotNull`**：
`RenderState` 未注入是接线 bug（不可能发生），`SelectionHost` 未注入是**正常时序结果**。

> **维护纪律**：A'-3 之后若给 `SelectionHost` 新增成员，
> 必须重跑 ADR §7 那张表——**确认新成员不可能在 attach 前被调用**，
> 否则不能沿用可空形态。

---

## 2. 注入时机：论证与被排除方案

### 2.1 问题

`ContentTextView` 在 `PageView` 构造期被 inflate 创建，`:106` 就要求拿到宿主。
但ADR-0002 已把注入点定在 `onActivityCreated`（晚于 inflate）。
这与改造 A 不同——`ReadView` 至少是 `setContentView` 直接构造的，
而 `ContentTextView` 是**下层节点**，且由 `by lazy` 在 `ReadView.init` 内部触发。

### 2.2 采纳方案：`RenderState` 构造期由 `ReadView` 级联（同步、非可空）

**证据链**（逐条落到方法体，不靠行号顺序推测）：

1. `ReadView.kt:114-116` 三个 `PageView` 是 `by lazy { PageView(context) }`。
2. **页面实际创建点是 `upPageAnim()`，不是 `addView`。**
   `ReadView.init`（`:202-216`）中 `:206 upPageAnim()` **先于** `:209-211 addView`。
   `upPageAnim` 内 `:776` 给 `pageDelegate` 赋值 → setter（`ReadView.kt:107-112`）
   → `:111` 调 `upContent()` → `upContent` 内 `:820`/`:826`/`:827` 访问
   `curPage`/`prevPage`/`nextPage` → 触发 `PageView(context)` 构造。
3. `:211-214` 在 `addView` 之后立刻调用 `prevPage.invisible()`（`:212`）与
   `curPage.markAsMainView()`（`:214`）。**这些是实例方法，能被调用即证明实例已构造完毕**——
   这是不依赖「谁先执行」的行号推断，而是从方法调用可行性得出的结论。
4. `ReadView` 自身的状态成员（`pageFactory:105`、`pageDelegate:106`、`isScroll:113`、
   `defaultAnimationSpeed:118`）全部是**字段初始化器或计算属性**，在 `init`（`:202`）
   之前完成初始化。
5. 故在 `init` 尾部级联 `attachRenderState(this)` 时，三个 `ContentTextView` 均已存在，
   且 `RenderState` 每个成员都已可读。

```kotlin
// ReadView.init 尾部（:216 之后）
listOf(prevPage, curPage, nextPage).forEach { it.attachRenderState(this) }
```

**为什么注入点选 `init` 尾部而不是 `upPageAnim` 内部**：`upPageAnim` 尾部 `:806` 有
`curPage.setIsScroll(isScroll)`，它会调用 `ContentTextView.setIsScroll`
（`ContentTextView.kt:1149`）。若在 `:806` 之前插入级联，该调用链上会看到尚未注入的
`renderState`；`init` 尾部则是保证已全部构造的**最早且最清晰**的位置。

**为什么 `RenderState` 必须非可空**：`setContentView`（`BaseActivity.kt:105`）
早于 `onActivityCreated`（`:127`），Activity 侧注入点在 inflate 之后。
即引擎侧状态**没有等 Activity 来填的可能**，只能取构造期的 `ReadView`。
这条约束是硬约束，直接决定了接口形态——不是风格偏好。

> **方法论标注（§1.12.1）**：本节结论「页面在 `upPageAnim` 期即创建」是**读 setter 与
> `upContent` 方法体**得出的。**仅看 `:209-211` 的 `addView` 会得出「页面由 `addView` 创建」
> 的错误结论**——`addView` 接收的是已构造好的实例，不触发构造。
> 这与项目总监在 `screenOffTimerStart` 上栽的同类：表面行号顺序 ≠ 实际执行顺序。

### 2.3 排除的三个方案

**排除① `by lazy` 延迟读 Activity（把 `:106` 改成 `by lazy { activity as CallBack }`）**

- 保留了 `activity as CallBack`，`grep "activity as CallBack"` 期望值不为 0，
  ADR-0002 要消除的「隐式全局查找 + 爆点栈看不到谁依赖宿主」两个问题都没解决。
- `PageView` 构造期不触发布局，`by lazy` 首次求值推迟到首次绘制，
  把「构造期立即失败」变成「首帧渲染时失败」，**定位变差**。
- 仍需可空 +29 处 `?.`，承担了改造成本却没拿到可测性收益。

**排除 ② Activity 在 `PageView` 构造后补调 `attachCallBack`**

- 时序上可行（`onActivityCreated` 必然晚于 `setContentView`），但要求 Activity
  沿 `ReadView → curPage → binding.contentTextView` 逐级下钻才能触达 3 个
  `ContentTextView`，或让 `ReadView.attachCallBack` 级联 3 次。
- 级联会让 `ReadView` 变成外壳回调的中介，正是 ADR-0004 §Decision 2 已否决的方案甲
  （依赖方向混乱 + `by lazy` 时序易错）。
- 且**没解决问题**：`RenderState` 的数据源就是 `ReadView` 自己，让 Activity 中转一趟
  是纯粹的多余一跳。

**排除 ③ `ReadBookActivity` 同时 `implements RenderState`（deferral 版原方案）**

- 与排除② 同病：Activity 成为引擎状态的中转站。
- 且 `headerHeight`/`imgBgPaddingStart` 根本不由 Activity 持有（§1.6），
  由 Activity 实现这两个成员本身就是错的。
- 保留 `ReadBookActivity.kt:246/260-264` 五个转发 `override val`，
  「少6 个转发成员」这一收益**完全落空**，与 ADR 的目标相反。

**排除 ④ `ReadView` 在创建 `PageView` 前先把自己传下去（改 `PageView` 构造签名）**

即 `class PageView(context: Context, renderState: RenderState)`，
由 `by lazy { PageView(context, this) }` 传入。**方向正确但落点不可行**：

- `by lazy` 的初始化 lambda 在 `PageView` 构造那一刻求值，
  而 `this`（`ReadView`）此刻**正处于自身 `init` 之中**（因为 `upPageAnim` 在 `:206` 触发构造）。
  把半初始化的 `this` 传给子对象，会让 `RenderState` 的成员在
  `pageFactory`（`:105`）等字段尚未完成初始化时就有被读取的可能——
  这是**逃逸this**（leaking this），Kotlin/Java 构造期公认的反模式。
- 现有 ADR-0002 的 `attachCallBack` 也是显式方法而非构造参数，正是为了避开这一点。
- 改构造签名会波及 `PageView` 的全部构造调用点，且 `:46` 的 inflate 在
  `PageView` 构造器体内执行，构造参数在 `binding` 之后才可用，顺序上也无法在
  `ContentTextView` 构造期就完成注入。
- **结论**：语义上「构造期注入」是对的（§2.2 已采纳），
  但实现上必须走**构造完成后、`init` 尾部的显式方法调用**，而非构造参数。

**排除 ⑤ 让 `ContentTextView` 持有 `ReadView` 引用（向上转型取数据）**

- `ContentTextView` 拿 `parent`链需要 `(parent?.parent as? ReadView)` 这类强转，
  而 `parent` 在 `init` 期为 null，且强转耦合布局层级——比 `activity as CallBack`
  只是换了个轴，本质没变。
- 且会把下层节点与更上层视图直接绑死，未来 Compose 化时 `ReadView` 可能不再是 `View`。

### 2.4 `SelectionHost` 的注入时机

沿用 ADR-0002 范式：Activity 在 `onActivityCreated` 内 `ReadBookActivity.kt:341`
附近注入，`onDestroy`（`:2376` 附近）反注册。`PageView` 侧需要能拿到 3 个
`ContentTextView`，因此 `attachSelectionHost` 也走 `ReadView` 级联
（与 2.2 同一机制，只是调用点在 Activity 而非 `ReadView.init`）。

**新增可空是否安全**：`SelectionHost?` 在 `setContentView` 到 `onActivityCreated`
之间为 null。该窗口内视图树尚未 attach 到 window，`dispatchTouchEvent` 不可能被触发，
`onDraw` 尚未执行。8 处调用点全部位于交互/绘制路径（`:286` 触摸、`:339/342/354/365`
点击、`:516/538` 翻页选择、`:970` 选择态刷新、`:1023` 取消选择、`:984/990` 手柄定位），
均不可能在 attach 前触发。

> **这是推理，不是实测结论。** 按 §1.12.1，A'-3 落地前必须复核：
> `ContentTextView.dispatchTouchEvent`（`:1137`）是否可能在 attach 前被调用。
> 复核方法：读 `BaseActivity.onCreate` 确认 `setContentView` 后到
> `onActivityCreated` 之间无任何 `contentTextView` 的显式调用
> （实测 `ReadBookActivity` 内 `binding.readView.curPage.*` 的首个调用点在
> `onActivityCreated` 之后的 `:2264`），并确认 `setContentView` 同步完成 inflate。

---

## 3. 分步实施方案

### A'-1：`RenderState` 链路（零行为变更，非可空）

**改动文件清单**

| 文件                                   | 改动                                                                         |
| -------------------------------------- | ---------------------------------------------------------------------------- |
| `ui/book/read/page/ContentTextView.kt` | 删`:105-107` `init`；新增 `RenderState` 接口；`attachRenderState`；19 处改写 |
| `ui/book/read/page/ReadView.kt`        | `implements RenderState`；`init` 尾部级联                                    |
| `ui/book/read/page/PageView.kt`        | 新增 `attachRenderState` 转发给 `binding.contentTextView`                    |
| `ui/book/read/ReadBookActivity.kt`     | 删 `:941-943`、`:955-957`、`:968` 三个 `override fun`                        |

**行号级改动**

1. `ContentTextView.kt:75` `private var callBack: CallBack`
   → `private var renderState: RenderState? = null` + `private set`
   （**用可空承载**而非直接非可空：`attachRenderState` 在 `ReadView.init` 尾部调用，
   而 `ContentTextView` 构造早于它。字段声明可空 + 访问点 `?.` 是唯一安全形式，
   与 ADR-0002「可空而非 lateinit」同理。）

   > 注意：字段可空 ≠ 接口可空。`RenderState` 接口成员均非可空，
   > 访问形态是 `renderState?.pageFactory`（表达式可空），
   > 拿到后即 `TextPageFactory` 非空。

2. `ContentTextView.kt:125-127` 整段删除（`init { callBack = activity as CallBack }`）。

3. 新增 `attachRenderState`（照抄 `ReadView.kt:86-94` 的 `===` 比对 + `LogUtils.e` 形态）：

```kotlin
fun attachRenderState(state: RenderState) {
    val old = renderState
    if (old != null && old !== state) {
        LogUtils.e(TAG, "attachRenderState 覆盖已存在的引擎状态: old=$old, new=$state")
    }
    renderState = state
}
```

`ContentTextView` 当前**既无 `LogUtils` import 也无 `TAG` 常量**
（实测 `grep -n "LogUtils\|TAG" ContentTextView.kt` 无输出），
A'-1 需一并新增 `import io.legado.app.utils.LogUtils`
与 `companion object` 内的 `private const val TAG = "ContentTextView"`。

4. 19 处调用点改写：

   > **先做 4.5 的 getter 消除，再做本表**，否则会重复改 :`106`/`:107`。

| 行号 | 原                                                       | 新                                                              |
| ---- | -------------------------------------------------------- | --------------------------------------------------------------- |
| 106  | `private val pageFactory get() = callBack.pageFactory`   | **删除**（见 4.5）                                              |
| 107  | `private val pageDelegate get() = callBack.pageDelegate` | **删除**（见 4.5）                                              |
| 168  | `if (!callBack.isScroll) return`                         | `if (renderState?.isScroll != true) return`                     |
| 246  | `... && callBack.isScroll`                               | `... && renderState?.isScroll == true`                          |
| 249  | `... && callBack.isScroll`                               | `... && renderState?.isScroll == true`                          |
| 488  | `if (callBack.isScroll) {`                               | `if (renderState?.isScroll == true) {`                          |
| 530  | `if (callBack.pageDelegate?.isRunning == true) {`        | `if (renderState?.pageDelegate?.isRunning == true) {`           |
| 550  | `val delegate = callBack.pageDelegate ?: return`         | `val delegate = renderState?.pageDelegate ?: return`            |
| 558  | `callBack.onSelectPageTurnStart()`                       | `renderState?.onSelectPageTurnStart()`                          |
| 560  | `val speed = callBack.pageAnimationSpeed`                | `val speed = renderState?.pageAnimationSpeed ?: return`         |
| 700  | `callBack.onSelectPageShift(offset)`                     | `renderState?.onSelectPageShift(offset)`                        |
| 739  | `if (!callBack.isScroll) return`                         | `if (renderState?.isScroll != true) return`                     |
| 789  | `if (!callBack.isScroll) break`                          | `if (renderState?.isScroll != true) break`                      |
| 878  | 同上                                                     | 同上                                                            |
| 903  | 同上                                                     | 同上                                                            |
| 976  | `val last = if (callBack.isScroll) 2 else 0`             | `if (renderState?.isScroll == true) 2 else 0`                   |
| 1020 | 同 976                                                   | 同 976                                                          |
| 1154 | `return callBack.isScroll && pageFactory.hasNext()`      | `return renderState?.isScroll == true && pageFactory.hasNext()` |
| 1169 | `return callBack.onLongScreenshotTouchEvent(event)`      | `return renderState?.onLongScreenshotTouchEvent(event) == true` |

> `:540` 的 `?: return` 需谨慎：原语义是「取不到速度就不翻页」。
> `renderState?.pageAnimationSpeed` 为 null 时原代码不可能发生（Activity 一定在）。
> 改为 `?: return` 是**语义等价的安全化**，但会改变「构造期调用 selectAutoPage」的行为。
> 构造期不可能调用（`selectAutoPage` 由用户拖动触发），故安全。
> **落地时需在 `:530` 附近确认 `pageFactory` 别名在 null 时的行为一致性**。

5. **消除 :`106`/`:107` 两个透传 getter（team-lead 指出的处置）**

   这两个 getter 只是给 `callBack` 加一层转发名字。持有 `RenderState` 后它们是纯冗余，
   且会掩盖「成员真实来源」——读代码时看到 `pageFactory` 以为是本地字段，实际绕宿主一圈。
   故**删除**，调用点直接读 `renderState`：

| 行号 | 原（经 getter）                                   | 新                                                                      |
| ---- | ------------------------------------------------- | ----------------------------------------------------------------------- |
| 170  | `if (!pageFactory.hasNext()) return`              | `if (renderState?.pageFactory?.hasNext() != true) return`               |
| 174  | `if (!pageFactory.hasNextPlus()) return`          | `if (renderState?.pageFactory?.hasNextPlus() != true) return`           |
| 183  | `pageDelegate?.computeScroll()`                   | `renderState?.pageDelegate?.computeScroll()`                            |
| 199  | `if (!pageFactory.hasPrev() && pageOffset > 0) {` | `if (renderState?.pageFactory?.hasPrev() != true && pageOffset > 0) {`  |
| 201  | `pageDelegate?.abortAnim()`                       | `renderState?.pageDelegate?.abortAnim()`                                |
| 202  | `} else if (!pageFactory.hasNext()`               | `} else if (renderState?.pageFactory?.hasNext() != true`                |
| 208  | `pageDelegate?.abortAnim()`                       | `renderState?.pageDelegate?.abortAnim()`                                |
| 210  | `if (pageFactory.moveToPrev(true)) {`             | `if (renderState?.pageFactory?.moveToPrev(true) == true) {`             |
| 216  | `pageDelegate?.abortAnim()`                       | `renderState?.pageDelegate?.abortAnim()`                                |
| 220  | `if (pageFactory.moveToNext(upContent = true)) {` | `if (renderState?.pageFactory?.moveToNext(upContent = true) == true) {` |
| 226  | `pageDelegate?.abortAnim()`                       | `renderState?.pageDelegate?.abortAnim()`                                |
| 239  | `pageFactory.run {`                               | `renderState?.pageFactory?.run {`                                       |
| 256  | `pageDelegate?.postInvalidate()`                  | `renderState?.pageDelegate?.postInvalidate()`                           |
| 1138 | `1 -> pageFactory.nextPage`                       | `1 -> renderState?.pageFactory?.nextPage ?: emptyPage`                  |
| 1139 | `2 -> pageFactory.nextPlusPage`                   | `2 -> renderState?.pageFactory?.nextPlusPage ?: emptyPage`              |
| 1140 | `-1 -> pageFactory.prevPage`                      | `-1 -> renderState?.pageFactory?.prevPage ?: emptyPage`                 |

**本子步骤把「实际改动点数」从 19 增到 34**（19 + 17 处 getter 调用点 - 2 处重合：
`:106`/`:107` 本身即29 处计数内的两行）。

> **注意**：这 17 处中的 15 处**不在** `callBack.` 的 29 处计数内（它们写的是
> `pageFactory` 裸名），所以 ADR-0004 的「29 处」与本节的 34 处不矛盾——**口径不同**，
> 切勿混算。§1.12.2 要求的正是这个区分。

> **`:1138-1140` 是 A'-1 最容易出错的地方，理由如下（已读实现确认）**：
> `relativePage`（`:1135-1142`）返回类型是**非空** `TextPage`，
> 且其 `else` 分支（`:1141`）**已有 `?: emptyPage` 兜底先例**
> （`emptyPage` 定义见 companion object，注释「相对页越界时的只读占位空页」）。
> 改写后 `renderState?.pageFactory?` 为 null 时**必须同样兜到 `emptyPage`**，
> 否则返回类型不匹配、编译红。
> **兜底不是新发明，是沿用同函数内既有写法**——这一点降低了 A'-1 的语义风险。
> `:1113` 的 `relativeOffset`（`:1109-1126`）只调 `relativePage(pos).height`，
> 不直接碰 `pageFactory`，**不需要改**。

6. `:983`/`:989` 两个 `callBack.run { }` 块**本步不动**（它们依赖 `upSelectedStart`/
   `upSelectedEnd` 仍在 `CallBack` 上），A'-2 处理。

7. `ReadView.kt:61-63` 类声明加 `RenderState`：

```kotlin
class ReadView(context: Context, attrs: AttributeSet) :
    FrameLayout(context, attrs),
    DataSource, LayoutProgressListener, ContentTextView.RenderState {
```

成员对应关系（**必须逐个核对是否已存在同名同类型成员**）：

- `isScroll`：`ReadView.kt:113` `override var isScroll = false`
  同时覆写 `DataSource.isScroll`（`page/api/DataSource.kt:16`）与
  `RenderState.isScroll`。Kotlin 允许一个声明覆写多个同签名继承声明。
  **这是 A'-1 的第一个编译风险点**，失败则给 `RenderState` 换名（如 `scrollModeEnabled`）。
- `pageFactory`：`:105` `var pageFactory: TextPageFactory` ——需补 `override`。
- `pageDelegate`：`:106` `var pageDelegate: PageDelegate?` ——需补 `override`。
- `pageAnimationSpeed`：`ReadView` 侧叫 `defaultAnimationSpeed`（`:118`），
  名字不一致。**处置**：`RenderState` 成员直接命名为 `defaultAnimationSpeed`，
  让 `ReadView` 只需补 `override`，不新增别名属性（新增别名会再造一个转发成员，
  与本 ADR 目标相悖）。
- `onSelectPageShift(offset: Int)`：`ReadView` 已有 `shiftSelectAnchor(offset)`
  （被 `:942` 调用）。**处置**：`ReadView` 新增
  `override fun onSelectPageShift(offset: Int) = shiftSelectAnchor(offset)`——
  这是引擎内部方法的对外命名，不是转发（无跨层中转）。
- `onSelectPageTurnStart()`：新增 `= dismissSelectionMagnifier()`。
- `onLongScreenshotTouchEvent(event: MotionEvent): Boolean`：`ReadView` 已有
  `override fun onTouchEvent`（`:274`）。新增
  `override fun onLongScreenshotTouchEvent(event: MotionEvent) = onTouchEvent(event)`。
  **注意**：`ContentTextView.dispatchTouchEvent`（`:1137-1150`）在
  `ACTION_DOWN/UP` 设置 `longScreenshot` 后调此方法，最终回到 `ReadView.onTouchEvent`
  ——这是**重入路径**（`ContentTextView` 是 `ReadView` 的后代 View，
  但 `dispatchTouchEvent` 不会递归回基类）。改写后调用链从
  「ContentTextView → Activity → ReadView」变为「ContentTextView → RenderState(=ReadView)」，
  **调用目标方法完全相同，行为不变**。

7. `ReadView.kt` `init`（`:216` 之后）追加级联（见 §2.2 代码）。

8. `PageView.kt` 新增：

```kotlin
fun attachRenderState(state: ContentTextView.RenderState) {
    binding.contentTextView.attachRenderState(state)
}
```

9. `ReadBookActivity.kt` 删除 `:941-943`（`onSelectPageShift`）、
   `:955-957`（`onSelectPageTurnStart`）、`:968`（`onLongScreenshotTouchEvent`）三个 `override fun`。

**能否独立编译**：能。A'-1 完成后 `ContentTextView` 的 `CallBack` 接口仍存在
（`SelectionHost` 尚未拆出），`ReadBookActivity` 仍 `implements ContentTextView.CallBack`（`:169`），
只是不再覆写那 3 个 `fun`。

**回滚方式**：`git revert` 单个 commit。回滚后 `:106` 的硬转型恢复，
`RenderState` 接口与其实现一并消失，无残留引用。

---

### A'-2：上层视图度量本地化（零行为变更，非可空）

> **实施状态：已落地**（实测门禁见本节末「A'-2 落地结果」小节）。
> 原始方案文本保留在下文，**其中兜底形态已被执行者按§1A.4 判据改判**，
> 改判理由与实测依据见该小节，**以小节为准**。
>
> 原复核结论（写于 A'-1 落地后、 A'-2 实施前）仍然成立：
> 两点修正：(a) `callBack` 现为按需安全转型，取值路径与改写前一致，数值等价性不受影响；
> (b) **`:1138-1140` 的 `emptyPage` 兜底顾虑已不适用**——getter 被保留，
> 类型仍是非空 `TextPageFactory`，该3 处无需改动。

**改动文件清单**

| 文件                                   | 改动                                                     |
| -------------------------------------- | -------------------------------------------------------- |
| `ui/book/read/page/ContentTextView.kt` | 新增 `pageView` 弱引用 + 2 处 `run{}` 块重写             |
| `ui/book/read/page/PageView.kt`        | `init` 内 `binding.contentTextView.attachPageView(this)` |
| `ui/book/read/ReadBookActivity.kt`     | `:925` 的 `headerHeight.toFloat()` 改写                  |

**行号级改动**

1. `ContentTextView.kt` 新增字段：

```kotlin
/** 直接上层视图。headerHeight / imgBgPaddingStart 是它的测量结果，不是 Activity 的 */
private var pageView: PageView? = null

fun attachPageView(view: PageView) {
    pageView = view
}
```

> 不用 `by lazy { parent as PageView }`：`parent` 在构造期为 null
> （inflate 时 `ContentTextView` 先构造再被 `addView` 进 `vw_root`），
> 且 `parent` 是平台类型，强转时机不可控。显式注入更安全。
> **无泄漏**：`PageView` 已强持有 `binding.contentTextView`，
> 反向引用构成引用环，引用环由 View 树整体持有、随 Activity 销毁一并回收，
> 不构成独立泄漏源。

2. `PageView.kt` `init`（`:66-72`）内追加
   `binding.contentTextView.attachPageView(this)`。

3. `ContentTextView.kt:1002-1012` 两个 `run{}` 块重写：

```kotlin
private fun upSelectedStart(x: Float, y: Float, top: Float) {
    val pv = pageView ?: return
    selectionHost?.upSelectedStart(
        x + pv.imgBgPaddingStart, y + pv.headerHeight, top + pv.headerHeight
    )
}

private fun upSelectedEnd(x: Float, y: Float, top: Float) {
    val pv = pageView ?: return
    selectionHost?.upSelectedEnd(
        x + pv.imgBgPaddingStart, y + pv.headerHeight, top + pv.headerHeight
    )
}
```

> **算术逐项对照**：原 `x + imgBgPaddingStart`、`y + headerHeight`、`top + headerHeight`
> 三项一一对应，无增删改。`run{}` 的接收者是 `callBack`，
> 块内 `imgBgPaddingStart`/`headerHeight` 解析到 `CallBack` 的同名成员，
> 其值等于 `pv.imgBgPaddingStart`/`pv.headerHeight`（§1.6）。
> **顺序也一致**：原代码先算 `x + imgBgPaddingStart` 再加，
> 新代码参数列表求值顺序一致（Kotlin 实参按声明顺序求值）。

4. `ReadBookActivity.kt:925` `textMenuPosition.y = top.coerceAtLeast(headerHeight.toFloat())`
   → `textMenuPosition.y = top.coerceAtLeast(binding.readView.curPage.headerHeight.toFloat())`
   （Activity 内部仍保留一个**直接**读 `curPage` 的写法，不再经接口成员中转。

**能否独立编译**：能。`CallBack` 接口的 `headerHeight`/`imgBgPaddingStart`
在 A'-3 才删除；A'-2 之后这两个成员**留在接口上但已无调用点**（死成员）。

**回滚方式**：单 commit revert。`attachPageView` 与字段一并消失。

#### A'-2 落地结果（实施后回填，与 §1A 的复核结论一致）

| 方案原设计                                | 实际落地                                                                   | 结论                                      |
| ----------------------------------------- | -------------------------------------------------------------------------- | ----------------------------------------- |
| `private var pageView: PageView?`         | 一致（`ContentTextView.kt:140`）                                           | —                                         |
| `attachPageView(view: PageView)`          | 一致，且**额外照 `attachRenderState` 补了 `===` 比对 + `LogUtils.e` 留痕** | 优于方案                                  |
| `PageView.init` 内 `attachPageView(this)` | 实现为 `PageView.attachPageView()` 无参转发 + `init` 内调用                | 与既有 `attachRenderState` 同款形态       |
| 兜底形态 `pageView ?: return`             | **改为访问器 `parentView` + `checkNotNull`（`:164-165`），不兜底**         | **偏离方案，按 §1A.4 判据改判，理由见下** |
| `ReadBookActivity.kt:925` 改直读          | `top.coerceAtLeast(readView.curPage.headerHeight.toFloat())`（现 `:928`）  | 一致                                      |

**取值形态改判（这是本步唯一偏离原方案处，须留痕）**：
方案原文写 `val pv = pageView ?: return`。落地改为访问器 `parentView` + `checkNotNull`，
依据是 §1A.4 新立的判据「这个『取不到』是否在预期路径内」——

- **不是**预期路径内的业务越界（那是 `emptyPage` 的场景），而是接线缺失：
  注入点是 `PageView` 自己的 `init`，与本视图 inflate 同属一次构造，不存在跨生命周期窗口；
  两个取值点又都在触摸路径上，晚于 inflate 若干个生命周期阶段。
- 静默 `return` 的后果比抛异常更糟：`selectStartMoveIndex` 在调完
  `upSelectedStart` 后**还会执行 `upSelectChars()`**。若静默 return，
  引擎侧选区照常前进、外壳手柄却停在旧位置，表现为**菜单错位且无任何日志可查**。
- 故沿用 `state` 访问器的同款形态收敛为 1 个失败点，爆点直指 `attachPageView`。

**「取不到」会不会真的发生？——已实测排除**：
`upSelectedStart`/`upSelectedEnd` 是 `private`，唯一调用点是 `selectStartMoveIndex`
（`:962`）/ `selectEndMoveIndex`（`:987`），
二者只经 `PageView.selectStartMoveIndex`/`selectEndMoveIndex`（`PageView.kt:457-466`/`:517-526`）暴露；
而 `ReadView` 内这两个方法的**全部调用点都写的是 `curPage.`**
（`ReadView.kt:540/541/727/728/737/738`，共 6 处，已逐个 grep 复核），
`prevPage`/`nextPage` 从不调用。
故读到这两个取值的 `ContentTextView` **必定是 `curPage` 的那一个**。

> **这条实测同时锁定了「零行为变更」的数值等价性**：
> 原路径 `callBack.headerHeight` → `ReadBookActivity.kt:262` → `binding.readView.curPage.headerHeight`；
> 新路径 `pv.headerHeight` → 本视图的直接上层视图。
> 二者恒等**不是因为「都是 PageView」（三个 PageView 同构，但这是巧合不是依据）**，
> 而是因为上面实测的「读取者必定属于 `curPage`」。这个区别很重要：
> 若将来 `prevPage`/`nextPage` 也接入选择端点跟随，新路径会取各自上层视图（**正确**），
> 而旧的 Activity 转发链仍会取 `curPage`（**那时才是 bug**）——
> 即 A'-2 在修掉一个潜在的、尚未发生的取值错配，而不是引入它。
> `imgBgPaddingStart` 同理（Activity 侧同为 `curPage` 转发）。

**A'-2 的验收判据（口径已修正，勿按裸计数判）**：

| 判据                  | 期望  | 实测   | 结论                     |
| --------------------- | ----- | ------ | ------------------------ |
| `callBack.run {`      | **0** | **0**  | **通过，这才是本步判据** |
| `callBack.`（裸计数） | 8     | **10** | **预期中间态，不算失败** |

裸计数停在 10 的原因：`run{}` 块内另外2 个成员 `upSelectedStart`/`upSelectedEnd`
按方案属 A'-3 的 `SelectionHost`，故 `run{}` 消失后
**以两个显式限定调用的形式继续存在，净计数不变**。
若按裸计数写死 8，会把一次正确的改动误判为「少改了一处」并诱发反向修改。
这是门禁 2 记录的同一类口径陷阱。

**A'-2 后 `CallBack` 上 `headerHeight`/`imgBgPaddingStart` 成为死成员**
（接口声明仍在，调用点已归零），按 §1A.5 的分批时机表，**A'-3 开头一并删除**。
本步**不删接口成员、不删 Activity 侧转发 val**（属 A'-3 门禁 5）。

---

### A'-3：`SelectionHost` 拆分（引入可空，风险最高，独立落地）

> **实施状态：已落地**（实测门禁见本节末「A'-3 落地结果」小节）。
> 拆分粒度（8 个外壳成员归 `SelectionHost`）与下方两处落点调整均按原方案执行，
> 另有一处**执行者主动做的性能优化**（`isSelectingSearchResult` 提到三重循环外），
> 偏离理由与实测依据见该小节。

> **复核状态**：拆分粒度**不变**（仍 8 个外壳成员归 `SelectionHost`，见 §1A.5），
> 但有**两处落点调整**：
>
> 1. **开头先删 4 个死成员**（`pageFactory`/`pageDelegate`/`isScroll`/`pageAnimationSpeed`），
>    它们在 A'-1 落地后已零调用点，继续挂在 `CallBack` 上会维持「引擎仍经 Activity 取状态」的
>    错误认知。
> 2. **`SelectionHost` 用可空 + `?.`，不照抄 A'-1 的 `checkNotNull`**
>    （理由见 §1A.5 末段：其注入点晚于 inflate，「未注入」是正常时序结果）。
>
> Activity 侧 6 个转发 val 的现状（实测）：`:246`/`:260`/`:261`/`:264`
> 已随 A'-1 变成纯死代码（`CallBack` 侧无调用点，Activity 侧无自用点），
> 可直接删；`:262`/`:263` 必须等 A'-2 改写 `:925` 后才能删。

**改动文件清单**

| 文件                                   | 改动                                                  |
| -------------------------------------- | ----------------------------------------------------- |
| `ui/book/read/page/ContentTextView.kt` | 删 `CallBack` 接口；新增 `SelectionHost`；8 处加 `?.` |
| `ui/book/read/page/PageView.kt`        | 新增 `attachSelectionHost`                            |
| `ui/book/read/page/ReadView.kt`        | 新增 `attachSelectionHost` 级联                       |
| `ui/book/read/ReadBookActivity.kt`     | `:169` 改接口；删 `:246/260-264`；新增 attach/detach  |

**行号级改动**

1. `ContentTextView.CallBack` 拆为 `SelectionHost`（8 成员，见 ADR-0004 Decision §2 表）：

```kotlin
interface SelectionHost {
    var isSelectingSearchResult: Boolean
    fun upSelectedStart(x: Float, y: Float, top: Float)
    fun upSelectedEnd(x: Float, y: Float, top: Float)
    fun onSelectAutoPageTurned(dragStartPoint: Boolean)
    fun onImageLongPress(x: Float, y: Float, src: String)
    fun onCancelSelect()
    fun oldClickImg(src: String): Boolean
    fun clickImg(click: String, src: String)
}
```

2. `ContentTextView.kt` 字段与入口：

```kotlin
var selectionHost: SelectionHost? = null
    private set

fun attachSelectionHost(host: SelectionHost) {
    val old = selectionHost
    if (old != null && old !== host) {
        LogUtils.e(TAG, "attachSelectionHost 覆盖已存在的外壳: old=$old, new=$host")
    }
    selectionHost = host
}

fun detachSelectionHost(host: SelectionHost) {
    if (selectionHost === host) {
        selectionHost = null
    }
}
```

3. 8 处调用点加 `?.`：

| 行号 | 改写                                                                  |
| ---- | --------------------------------------------------------------------- |
| 306  | `is ImageColumn -> selectionHost?.onImageLongPress(x, y, column.src)` |
| 359  | `selectionHost?.clickImg(click, src)`                                 |
| 362  | `handled = selectionHost?.oldClickImg(src) == true`                   |
| 374  | `selectionHost?.clickImg(click, column.src)`                          |
| 385  | `selectionHost?.clickImg(click, column.src)`                          |
| 536  | `selectionHost?.onSelectAutoPageTurned(lastSelectDragStartPoint)`     |
| 990  | `column.selected && selectionHost?.isSelectingSearchResult == true`   |
| 1043 | `selectionHost?.onCancelSelect()`                                     |

> `:342` 是唯一返回 `Boolean` 的成员，`?.` 后需 `== true`。
> `:516` 原为 `callBack.onSelectAutoPageTurned(...)`（`Unit`），`?.` 直接可用。
> `:983`/`:989` 的 `upSelectedStart`/`upSelectedEnd` 已在 A'-2 改为 `?.`。

4. `isSelectingSearchResult` 的 `var` 处理：`SelectionHost` 保持 `var`。
   引擎只在 `:970` 读。Activity 的 setter 语义
   （`ReadBookActivity.kt:249-252`：`field = value && isShowingSearchResult`）**原样保留**，
   不动。

5. `ReadBookActivity.kt:169` `ContentTextView.CallBack,` → `ContentTextView.SelectionHost,`

6. 删除 Activity 侧 6 个转发 `override val`：`:246`、`:260`、`:261`、`:262`、`:263`、`:264`。
   - `:246` `isScroll`：Activity 内唯一自用点是 `:1298`，但那行写的是
     `binding.readView.isScroll`（已经是直读），**不依赖转发 val**。可删。
   - `:260` `pageFactory`：Activity 内无自用点（§实测 grep 为空）。可删。
   - `:261` `pageDelegate`：Activity 内自用点 `:1300/1355/1356` 全部写
     `binding.readView.pageDelegate`，**不依赖转发 val**。可删。
   - `:262` `headerHeight`：自用点 `:925`，已在 A'-2 改写为直读 `curPage.headerHeight`。可删。
   - `:263` `imgBgPaddingStart`：Activity 内无自用点。可删。
   - `:264` `pageAnimationSpeed`：Activity 内无自用点。可删。

   > **结论（回答「6 个转发 val 能否直接删」）**：**能全部删除，无其他调用方。**
   > 唯一障碍是 `headerHeight` 的自用点 `:925`，A'-2 已提前改写。
   > 删除顺序必须是 A'-2 之后。

7. `ReadBookActivity.kt:341` 附近新增：

```kotlin
binding.readView.attachSelectionHost(this)
```

`onDestroy`（`:2376` 附近）新增对称：

```kotlin
binding.readView.detachSelectionHost(this)
```

**能否独立编译**：能。A'-3 完成后 `ContentTextView.CallBack` 不再存在。

**回滚方式**：单 commit revert。`SelectionHost` 消失，`CallBack` 恢复，
`ReadBookActivity` 重新 `implements ContentTextView.CallBack`。

#### A'-3 落地结果（实施后回填）

A'-3 已落地，`CallBack` 接口整体删除，替换为 `interface SelectionHost`（8 成员）。

| 方案原设计                                                     | 实际落地                                                                                                                             | 结论                                               |
| -------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------- |
| `CallBack` 拆为 `SelectionHost`（8 成员）                      | `ContentTextView.kt:1305`，8 成员实测一致                                                                                            | 一致                                               |
| 字段可空 + `attach`/`detach`（`===` 比对 + `LogUtils.e` 留痕） | `selectionHost: SelectionHost?`（`:75`，字段与 setter 均 `private`）+ `attachSelectionHost`（`:78`）/ `detachSelectionHost`（`:91`） | 一致                                               |
| 开头删 4 个死成员                                              | 连同 A'-2 后转为死成员的 `headerHeight`/`imgBgPaddingStart`，**共删 6 个**                                                           | **优于方案**：执行者按 A'-2 实际结果合并了删除批次 |
| 8 处调用点加 `?.`                                              | **10 处**（含 A'-2 遗留的 `upSelectedStart`/`upSelectedEnd`）                                                                        | 一致                                               |
| Activity 侧 6 个转发 `override val` 删除                       | 门禁 5 实测 **0**                                                                                                                    | 通过                                               |
| Activity `:169` 改接口                                         | `ContentTextView.SelectionHost,`（`:169`），门禁 6 实测恰好 1 行                                                                     | 通过                                               |

**与原方案的唯一实质偏离：`isSelectingSearchResult` 提到三重循环外。**

`upSelectChars`（`:1061`）的三重嵌套循环
（`for (relativePos) → for (lineIndex, textLine) → for (charIndex, column)`）体内，
落地改为循环外读一次：

```kotlin
// :1070
val selectingSearchResult = selectionHost?.isSelectingSearchResult == true
```

理由与 ADR §6 的性能裁决同源：循环体遍历页窗口内的**全部文本列**
（跨页选择时 `last = 2`，即 3 个页窗口），按每页 500–800 列估算，
**单次调用约 1500–2400 次求值**，而 `ACTION_MOVE` 按帧触发（60–120 Hz）。
零行为变更的前提是**循环体内不修改该值**——已核对 `selectionHost`
在整个 `upSelectChars` 内不被重新赋值，故一次读取与逐次读取语义等价。
执行者已在代码注释中写明该前提。

> **维护纪律**：若将来往 `upSelectChars` 循环体内加入对 `selectionHost` 的重新赋值，
> 必须把这条读取移回循环体内，否则会读到过期值。

**`:451` 的 `?.` 折叠是等价折叠，不是退化**（实测 `oldClickImg` 实现确认）：

```kotlin
handled = selectionHost?.oldClickImg(src) == true
```

`oldClickImg`（`ReadBookActivity.kt:1700`）在 URL 不匹配时走
`urlOptionMap?.get("js") ?: return false`，即**只在匹配并成功派发时才返回 true**。
故 `selectionHost` 为 null 时折叠为 `null`，`null == true` 为 `false`，
与「图片未处理、事件继续下传」的既有语义完全一致。

**A'-3 落地后的全部门禁实测（当前工作区 `grep` 复核，非推断）**：

| 门禁                                   | 期望      | 实测               | 结论 |
| -------------------------------------- | --------- | ------------------ | ---- |
| 门禁 1 `activity as CallBack`          | 无输出    | 无输出（退出码 1） | 通过 |
| 门禁 2 `callBack` 标识符               | 无输出    | **0**              | 通过 |
| 门禁 3 挂载完整（修正后正则）          | **7**     | **7**              | 通过 |
| 门禁 4 引擎成员未被误删                | 3         | **3**              | 通过 |
| 门禁 5 Activity 转发 val 归零          | 无输出    | **0**              | 通过 |
| 门禁 6 Activity 只实现 `SelectionHost` | 恰好 1 行 | 1 行（`:169`）     | 通过 |
| 门禁 7 `state.` 命中                   | 19        | **19**             | 通过 |

**编译与 lint（执行者实测记录）**：`:app:compileAppSandboxDebugKotlin` BUILD SUCCESSFUL；
lint Error 数 = 8，与基线一致（`PullRefresh`×2 / `MoreConfigDialog`×2 /
`PullRequestIndicatorTransform` / `AppImage` / `ShDrawer` / `ShCalendar`），**无新增**。

> **未验证项（如实标注，不得跳过）**：§4.2 的实机走查**全部未执行**——
> 本轮工作环境无设备。运行时行为（触摸选择端点、跨页选择、搜索结果高亮、
> 图片四种点击路径、边界返回）**均未验证**，需用户在真机上执行后方可下结论。
> 本节只记录静态门禁与编译/lint 结果，**不含任何运行时结论**。

---

## 4. 风险与回滚

### 4.1 逐步可回滚设计

| 步   | 引入可空                       | 触及线程                                 | 独立 commit | 回滚粒度         |
| ---- | ------------------------------ | ---------------------------------------- | ----------- | ---------------- |
| A'-1 | 是（引擎侧，但取值同源，见下） | 主线程 + `renderThread`（`:226`/`:229`） | 是          | revert 该 commit |
| A'-2 | 是（`pageView?`）              | 主线程                                   | 是          | revert 该 commit |
| A'-3 | 是（外壳侧）                   | 主线程                                   | 是          | revert 该 commit |

**A'-1 的可空不构成行为变更**：`renderState` 为 null 只可能发生在
`ReadView.init` 尾部级联之前。而 `:246`/`:249` 所在的 `preRenderPage`
由 `submitRenderTask`（`:212-214`）投递到 `renderThread`，
最早触发点是 `ReadView.kt:971 curPage.submitRenderTask()`——
晚于 `init`。:`168` 在 `onDraw`，也晚于 `init`。故 `renderState` 在所有
19 个调用点可达时必为非 null，`?.` 只是编译器强制的防御，不是行为分支。

> **这是推理结论，落地时按 §1.12.1 复核**：`ReadView.init`（`:202-216`）内
> 除 `upPageAnim()`（`:206`）外是否触发 `onDraw` 或 `submitRenderTask`。
> 实测 `upPageAnim`（`:771-807`）内无 `submitRenderTask`、无 `invalidate`；
> `:816` 的 `post { curPage.setContentDescription(...) }` 是 `post` 异步，
> 在 `init` 返回后才执行。故推理成立。

### 4.2 实机走查（12 条）

| #   | 场景                                              | 关注点                                                                                   | 对应步 |
| --- | ------------------------------------------------- | ---------------------------------------------------------------------------------------- | ------ |
| 1   | 打开书籍，首屏渲染                                | 不白屏，`isScroll` 取值正确（非滚动模式不多画两页）                                      | A'-1   |
| 2   | 切到滚动翻页模式（`ReadBook.pageAnim()==3`）      | `upPageAnim`（`:771`）后 `curPage.setIsScroll`（`:806`）；`drawPage`（`:148`）多绘相对页 | A'-1   |
| 3   | 滚动模式下拖到底                                  | `preRenderPage`（`:226`/`:229`）后台渲染下一/下下页                                      | A'-1   |
| 4   | 滚动模式 + 长按选词，拖到内容区边缘               | 跨页选择走 `upSelectAutoScroll`（`:469`）而非排队翻页                                    | A'-1   |
| 5   | 非滚动模式跨页选择                                | `selectAutoPage`（`:503`）经 `:530` 取 `pageDelegate`，`:540` 取速度                     | A'-1   |
| 6   | 放大镜在翻页动画期间收起                          | `onSelectPageTurnStart`（`:538`）→ `dismissSelectionMagnifier`                           | A'-1   |
| 7   | 长截图（拖动 + 上下移动）                         | `dispatchTouchEvent`（`:1149`）→ `ReadView.onTouchEvent`，重入路径未断                   | A'-1   |
| 8   | 选择起点手柄位置                                  | `upSelectedStart` 三个偏移量正确，不越界                                                 | A'-2   |
| 9   | 隐藏页眉页脚 / 显示状态栏 时选择                  | `headerHeight` 随 `vwStatusBar`/`llHeader` `gone` 变化而变                               | A'-2   |
| 10  | 搜索结果跳转到选区                                | `isSelectingSearchResult`（`:970`）在 `:2263`/`:2281` 翻转下高亮正确                     | A'-3   |
| 11  | 图片长按 / 点击（4 种：原图/内部链接/旧式url/JS） | `:286`、`:339/342/354/365`                                                               | A'-3   |
| 12  | 边界：`onCreate` 后立刻返回                       | 视图树未 attach，`selectionHost` 为 null，不崩                                           | A'-3   |

### 4.3 主要风险点

| 风险                                                     | 触发条件     | 症状           | 缓解                                   |
| -------------------------------------------------------- | ------------ | -------------- | -------------------------------------- |
| `RenderState.isScroll` 与 `DataSource.isScroll` 覆写冲突 | A'-1 编译    | 编译红         | `RenderState` 换名                     |
| `:540` `?: return` 改变 `selectAutoPage` 行为            | 构造期被调用 | 跨页选择不翻页 | 推理已排除（需触摸触发），走查 #5 验证 |
| `:1149` 重入路径断开                                     | A'-1         | 长截图失效     | 走查 #7；调用目标方法未变              |
| `renderState` 在 `renderThread` 上读到 null              | A'-1         | 后台渲染跳页   | 走查 #3；已按 §4.1 推理排除            |
| `headerHeight` 在 attach 前被读                          | A'-2         | 手柄位置偏移   | `pageView ?: return` 已兜住            |

---

## 5. 静态门禁（8 条，可执行）

> 计数口径遵循 §1.12.2：期望值按**方法体/声明体**判定，不按裸计数。

### 门禁 1：`ContentTextView.kt` 的 `activity as CallBack` 归零

```bash
grep -n "activity as CallBack" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
```

- 判据：硬转型彻底消失（不只是改成安全转型）。
- 期望：**无输出**（退出码 1）。

> **A'-3 落地后的实测状态（终态）**：**无输出**，本门禁**通过**。
> 执行路径为：A'-1 先把构造期硬转型改成按需安全转型
> （`checkNotNull(activity as? CallBack)`），**爆点从「栈里看不到谁依赖宿主」
> 变为「有显式失败信息」**（解决了 ADR-0004 Background 第 1 条），
> A'-3 把 `callBack` 字段整体删除后，**安全转型也一并消失**，
> ADR-0004 Background 第 2 条（仍依赖隐式全局查找、无法脱离 Activity 单测）**才真正解除**。

> **必须限定到单文件，不能用目录级 `grep -rn`**。实测同目录下另有两处
> **完全相同**的硬转型，属既有独立问题，**不在本 ADR 范围**，
> **已由 `docs/decisions/ADR-0005-content-host-callback-hardcast.md` 正式立项**：
>
> - `ui/book/read/MangaMenu.kt:46` `private val callBack: CallBack get() = activity as CallBack`
> - `ui/book/read/SearchMenu.kt:33` `private val callBack: CallBack get() = activity as CallBack`
>
> 若用 `grep -rn "activity as CallBack" ui/book/read/`，即使 A'-3 全部完成也**仍会命中这两行**，
> 门禁必然误报。这正是 §1.12.2「先确认匹配范围再写期望值」的直接应用。
>
> 同时 `PageView.kt:47` 的 `activity as? ReadBookActivity`（安全转型，仅供 `isInMultiWindow`）
> 也不要求归零——用带 `CallBack` 后缀的精确模式即可避开。
> **该行同属ADR-0005 登记的待处理项**（隐式查找 + 类型耦合）。

### 门禁 2：`ContentTextView.kt` 内 `callBack` 标识符归零

```bash
grep -n "callBack" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
```

- 判据：字段 `callBack`、`:106` 赋值、29 处调用点全部消失。
- 期望：**无输出**。
- **A'-3 落地后实测**：`grep -c "callBack"` = **0**，本门禁**通过**。
  A'-1 后的中间态（曾剩 11 行 = 字段声明 1 + 调用点 10）已全部消解。

#### 门禁 2 的中间态记录（A'-1 → A'-2，保留供口径参考）

> **裸计数 `grep -c "callBack"` 在本门禁上失真**，必须按子模式分口径。
> 起因是 `state.isScroll` 11 处会被误算进同一个数字（那11 处 A'-1 已改走 `state`，
> 但它们证明了一件事：**不同前缀的命中不能相加**）。
>
> 下表是 **A'-2 执行期间**的中间态记录，A'-3 完成后这些区分已不再需要，
> 但**口径教训保留**——它就是门禁 3 被迫修正的同一类问题。

| 子模式                             | A'-2 起点 | A'-2 目标      | A'-2 实测 | 是否符合该步判据               |
| ---------------------------------- | --------- | -------------- | --------- | ------------------------------ |
| `callBack.isSelectingSearchResult` | 1         | 1（A'-3 才动） | **1**     | 符合（本步不动它）             |
| `callBack.run {`                   | 2         | **0**          | **0**     | **符合——这才是本步判据**       |
| `callBack.`（裸计数）              | 10        | **8**          | **10**    | 不符，但属**预期中间态**，见下 |

**A'-2 的验收判据以「`callBack.run {` → 0」为准，不以裸计数 8 为准。**
实测裸计数仍为 10，原因是 A'-2 只改上层视图度量（2 个成员），
块内另外2 个成员 `upSelectedStart`/`upSelectedEnd` **按方案仍在 `CallBack` 上**
（§1A.5 明确它们属 A'-3 的 `SelectionHost`），
故 `callBack.run {` 消失后**以 `callBack.upSelectedStart` / `callBack.upSelectedEnd`
两个显式限定调用的形式继续存在**——**2 个 `run{}` 变成了 2 个显式限定调用，净计数不变**。
这正是 §1.12.2「先确认匹配范围再写期望值」：若按裸计数写死 8，会把一次正确的改动
误判为「少改了一处」并诱发反向修改。

> **A'-3 落地后的终态（实测）**：`upSelectedStart`/`upSelectedEnd` 迁到 `selectionHost`，
> 那 2 处显式限定调用随之消失，裸计数先降到 8，再随`CallBack` 字段整体删除**归零**。
> `grep -c "callBack"` 实测 **0**，门禁通过。
> **回看这张表的价值**：若当初按裸计数写死 8，会把 A'-2 一次正确的改动
> 误判为「少改了一处」，进而诱发反向修改——**门禁的期望值写错，危害大于门禁本身失效**。

### 门禁 3：`RenderState` / `SelectionHost` 挂载完整

> **本门禁的口径已在 A'-3 落地后修正。原口径不可用，理由见下方「口径失效原因」。**

```bash
D=app/src/main/java/io/legado/app/ui/book/read/page
grep -hoE "^\s*(private )?fun attach(RenderState|SelectionHost)|ContentTextView\.(RenderState|SelectionHost) \{" \
  $D/ReadView.kt $D/ContentTextView.kt $D/PageView.kt | wc -l
```

- 判据：三个注入入口类里，**接口实现声明**与**`attach*` 方法声明**各出现一次。
  正则的三个分支各自锚定代码形态：
  `^\s*(private )?fun attach…` 锚定方法声明行首（不吃注释）、
  `ContentTextView.RenderState {` 锚定类声明里的接口实参（必须紧跟 `{`）、
  `ContentTextView.SelectionHost {` 同理。
- **期望：7**（A'-3 落地后实测，2026-08-24）。

> **为什么用 `grep -ho … | wc -l` 而不是 `grep -c`**：
> `grep -c` 面对**多个文件**时是**逐文件输出计数**，实测输出为
> `ReadView.kt:3` / `ContentTextView.kt:2` / `PageView.kt:2`——
> **没有一行输出是 7**，把它当判据会直接判失败。
> `-h` 抑制文件名前缀，`wc -l` 才得到总数 7。这是本门禁的第二个口径陷阱，
> 与第一个（注释污染计数）同源：**先确认命令的实际输出形态，再写期望值**。

**期望值 7 的实测构成**（逐行核对，非估算）：

| #   | 文件:行                  | 命中分支                                                       |
| --- | ------------------------ | -------------------------------------------------------------- |
| 1   | `ReadView.kt:63`         | `ContentTextView.RenderState {`（类声明 `implements`）         |
| 2   | `ReadView.kt:234`        | `private fun attachRenderStateToPages()`                       |
| 3   | `ReadView.kt:247`        | `fun attachSelectionHost(host: ContentTextView.SelectionHost)` |
| 4   | `ContentTextView.kt:78`  | `fun attachSelectionHost(host: SelectionHost)`                 |
| 5   | `ContentTextView.kt:107` | `fun attachRenderState(state: RenderState)`                    |
| 6   | `PageView.kt:69`         | `fun attachRenderState(state: ContentTextView.RenderState)`    |
| 7   | `PageView.kt:89`         | `fun attachSelectionHost(host: ContentTextView.SelectionHost)` |

#### 口径失效原因（原口径 `grep "implements\|RenderState"` 的缺陷）

原门禁写作 `grep -n "implements\|RenderState" ReadView.kt`，期望 7。
**这个口径把注释与代码混在同一计数里**，实测已确认它不可靠：

| 缺陷                              | 具体表现                                                                                                                                                                                                                   |
| --------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 注释里的 `RenderState` 字样被计入 | `ReadView.kt:115` 的 KDoc「同时覆写 `[DataSource.isScroll]` 与 `[ContentTextView.RenderState.isScroll]`」、`:231` 的 KDoc、`:775` 的分隔注释 `// ===== ContentTextView.RenderState 实现 =====` 共 3 处**纯注释**贡献了计数 |
| 措辞改动即触发误报                | A'-3 执行中，注释里写了 `[attachRenderStateToPages]` 一句，计数从 7 抬到 **8**，**代码零改动**却被判失败                                                                                                                   |

第二条是本项目**反复栽的同一类问题**：门禁把「文本里出现了某个标识符」
当成「代码里做了某个动作」。注释是给人看的，改措辞不该动门禁数值。
§1.12.2 的纪律是「先确认匹配范围再写期望值」——
**匹配范围必须落到代码行，不能落到整个文件**。

**修正后的正则如何避免复发**（三个分支各自封死一类漏洞）：

1. `^\s*(private )?fun attach…` —— `^` 锚定行首且只允许空白前缀，
   KDoc 的 ` * [attachRenderStateToPages]` 行首是 `*`，**匹配不上**。
2. `ContentTextView.RenderState {` —— 要求紧跟 ` {`，
   注释里的 `[ContentTextView.RenderState.isScroll]`、`===== RenderState 实现 =====`
   后面都不是 ` {`，**匹配不上**。
3. 三个文件全覆盖 —— A'-3 新增的 `SelectionHost` 链路（`ReadView.kt:247`、
   `ContentTextView.kt:78`、`PageView.kt:89`）若漏查，计数会停在 4 而被误判为「链路不完整」。

> **顺带修正一个易混点**：若只用 `RenderState` 相关的两个分支（即
> `grep -hoE "^\s*(private )?fun attachRenderState|ContentTextView\.RenderState \{" … | wc -l`），
> 实测结果是 **4**（第1、2、5、6 行），**不是 7**。
> 期望值 7 对应的是**两个接口合计**的口径。写门禁时必须让正则与期望值口径一致，
> 否则会得到一个「看起来合理」的错数字。

### 门禁 4：`pageFactory` / `pageDelegate` / `isScroll` 仍为 ReadView 自身成员

```bash
grep -cn "override val isScroll\|override var isScroll\|var pageFactory\|var pageDelegate" app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt
```

- 判据：A'-1 补了 `override` 但**未删除**引擎成员本体。
- 期望：**3**（A'-3 落地后实测仍为 **3**，与门禁意图一致）。
  这条门禁防的是「为了让 Activity 的转发 val 消失而把引擎自己的字段删掉」——
  字段是 `RenderState` 的数据源，删了A'-1 整个就塌了。

### 门禁 5：Activity 侧转发成员归零

```bash
grep -n "override val isScroll\|override val pageFactory\|override val pageDelegate\|override val headerHeight\|override val imgBgPaddingStart\|override val pageAnimationSpeed" app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt
```

- 判据：A'-3 后 6 个转发 `override val` 全部删除。
- 期望：**无输出**。
- **A'-3 落地后实测：0**，本门禁**通过**。
  实施前的分批可删时机已实测确认（保留为回滚参考）：
  | 转发 val             | Activity 原行 | 可删时机                                                                                       |
  | -------------------- | ------------- | ---------------------------------------------------------------------------------------------- |
  | `isScroll`           | `:246`        | **A'-3 可直接删**（`CallBack` 侧已零调用，Activity 侧 `:1298` 走 `binding.readView.isScroll`） |
  | `pageFactory`        | `:260`        | **A'-3 可直接删**（两侧均零调用）                                                              |
  | `pageDelegate`       | `:261`        | **A'-3 可直接删**（Activity 侧 `:1300`/`:1355`/`:1356` 均走 `binding.readView.pageDelegate`）  |
  | `pageAnimationSpeed` | `:264`        | **A'-3 可直接删**（两侧均零调用）                                                              |
  | `headerHeight`       | `:262`        | **须等 A'-2**——Activity 自用点 `:925`，已由 A'-2 改写为直读 `curPage.headerHeight`             |
  | `imgBgPaddingStart`  | `:263`        | **A'-3 可直接删**（Activity 侧无自用点）                                                       |

### 门禁 6：Activity 不再实现引擎状态接口

```bash
grep -n "ContentTextView.CallBack\|ContentTextView.SelectionHost\|ContentTextView.RenderState" app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt
```

- 判据：只实现 `SelectionHost`，**不**实现 `RenderState`（排除方案③）。
- 期望：恰好 **1 行**，且内容为 `ContentTextView.SelectionHost,`。
  若出现 `RenderState` 则方案回退到了 deferral 版，判定失败。

### 门禁 7：引擎状态调用点不经外壳（**已实测回填**）

```bash
grep -c "state\." app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
```

- 判据：A'-1 后引擎侧调用点全部经访问器 `state`（`:96-99`）读取，不再直取 `callBack`。
- 期望：**19**（已实测，2026-08-24 于 A'-1 落地后回填）。

  > **口径定义（先定口径，再填数字）**：命中行数 = 含 `state.` 前缀的行数，
  > 覆盖 `:131`/`:132` 两个转发 getter 与 17 个直接调用点。
  > **与「29 处 `callBack.`」不是同一口径，不可相加**——
  > 29 是 A'-1 之前的 `callBack.` 命中，A'-1 后 `callBack.` 只剩 10 处（A'-2/A'-3 的目标）。
  > §1.12.2 要求的正是这个区分：deferral 版正是因为把不同口径混算而失准。
  >
  > **注意**：实现用的是 `state` 访问器而非直接 `renderState?.xxx`，
  > 故本门禁匹配的是 `state.`。若后续执行者改回 `renderState?.` 直取，本门禁需同步调整。

### 门禁 8：`dispatchTouchEvent` 重入路径未变

```bash
grep -n -A2 "override fun dispatchTouchEvent" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
```

- 判据：末行仍是 `state.onLongScreenshotTouchEvent(event)`（走访问器，非 `callBack`），
  且 `longScreenshot` 的置位/复位仍在调用之前。
- 期望：命中 1 处，返回值为 `state.onLongScreenshotTouchEvent(event)`。
- **A'-1 后实测**：`dispatchTouchEvent` 在 `:1178`，末行为 `:1190` `return state.onLongScreenshotTouchEvent(event)`。
  **注意返回表达式形态变了**（原 `callBack.onLongScreenshotTouchEvent(event)` 直接返回，
  现在经 `state` 访问器取到 `RenderState` 后再调同一方法，**调用目标仍是 `ReadView.onTouchEvent`**，行为不变）。

---

## 6. 与另案边界

| 事项                                                       | 归属                         | 理由                                                          |
| ---------------------------------------------------------- | ---------------------------- | ------------------------------------------------------------- |
| `TextMenuConfigDialog` 去 M3、迁 `Sh*` 层                  | 已完成，另案                 | 组件库迁移，与引擎边界无关                                    |
| `getProcessTextApps` 下沉                                  | 另案                         | 宿主能力归位，与 `CallBack` 拆分无关                          |
| `PageView.kt:47` `activity as? ReadBookActivity`           | **ADR-0005**（已立项未实施） | 安全转型，不抛 NPE；但仍是隐式查找 + 与宿主类型耦合           |
| `MangaMenu.kt:46` `activity as CallBack`                   | **ADR-0005**（已立项未实施） | 与本 ADR 相同的隐式硬转型，属Menu 侧；本 ADR 不改，已正式登记 |
| `SearchMenu.kt:33` `activity as CallBack`                  | **ADR-0005**（已立项未实施） | 同上                                                          |
| `ReadView.kt:280` `activity?.windowManager`                | 另案                         | 仍是隐式查找，但在系统手势区判定内，可空安全                  |
| `TextChapterLayout`（3033 行）/ `ContentTextView` 自绘渲染 | **不动**                     | 超出「UI 外壳 ↔ 引擎」边界                                    |
| Compose 化阅读页                                           | 另案                         | 本 ADR 产出的是必要前置（引擎不再依赖 Activity）              |
