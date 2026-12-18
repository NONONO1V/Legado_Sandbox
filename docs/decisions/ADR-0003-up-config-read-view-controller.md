# ADR-0003：`UP_CONFIG` 13 分支固化为 `ReadViewController`，payload 升级为枚举集

## Status

Accepted（2026-08-24）

## Background

`ReadBookActivity.kt:2356-2374` 监听阅读配置变更：

```kotlin
observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG) {
    it.forEach { value ->
        when (value) {
            0 -> upSystemUiVisibility()
            1 -> readView.upBg()
            2 -> readView.upStyle()
            // ... 12 -> readView.upPageTouchClick(); 13 -> upPageAnim()
        }
    }
}
```

问题：

1. **payload 语义只存在于 `when` 的行号里**。`arrayListOf(2, 6, 9, 11)`
   （`ReadBookActivity.kt:1906`）读者无法得知含义。约 30 处 `postEvent` 分布在
   `ReadStyleDialog`、`BgTextConfigDialog`、`PaddingConfigDialog`、`MoreConfigDialog`、
   `TipConfigDialog`、`ChapterProvider`、`ReadBook`、`BubbleManageActivity`、
   `HighlightRuleConfigViewModel` 等 10+ 文件，全靠裸 Int 约定。
2. **value 7 缺失**。`when` 无 `else` 分支，未知值静默忽略——新增一个枚举值忘了加分支，
   运行时无任何反馈。
3. **13 个分支中 11 个是纯引擎调用的转发**，放在 Activity 里是无意义的间接层；
   另有 3 个（0/5/13）含外壳知识（系统栏、`isInitFinish` 守卫、`lifecycleScope` 切协程），
   这些知识混在 Activity 的事件回调里，没有单测入口。
4. 违反 `docs/project-rules/live-event-bus-rules.md` §2 规则 2：
   「payload 用 reified 泛型钉死类型，禁止裸 `String`/`Int` 满天飞」。

## Decision

**保留 LiveEventBus（不换 Channel），payload 从 `ArrayList<Int>` 升级为 `Set<ReadViewChange>`，
并把 13 个分支的映射固化进新的 `ReadViewController`。**

### 1. 为什么保留 LiveEventBus 而非 `Channel<Event>`

依 `live-event-bus-rules.md` §3 裁决：

- §3 规则 1（「只被一个页面的 ViewModel 产生、只被该页面消费 → `Channel<Event>`」）
  **不适用**：生产方是独立 DialogFragment 与引擎层 `ChapterProvider`，
  甚至 `BubbleManageActivity`（完全另一个页面）；消费方是 `ReadBookActivity`
  以及 `BgTextConfigDialog` / `HighlightPresetRuleDialog` / `HighlightRuleConfigDialog`。
  跨组件 → LiveEventBus。
- §3 规则 3（「Compose ViewModel 禁止 `postEvent`」）当前不触发。

### 2. 为什么是 enum 而不是 sealed class

13 个分支**全部无参数**。sealed class 在此只会得到 13 个 `data object` 的空壳，
其价值（承载不同 payload 的 `data class`）用不上。enum 额外好处：
`values()` 可用于枚举完整性单测；`when` 强制穷尽，新增值时编译期报未覆盖——
把现状「静默忽略」变成「编译红」。

> 若将来某个变更需携带参数（如「只重载第 N 章」），再升级为 sealed class 是局部改动，
> 不推翻本决策。

### 3. Controller 形态

- 位置：`io.legado.app.ui.book.read.controller`（新建子包）。
  依 `structure.md` §1 的 `ui/<feature>/[子域]/` 模式（`read/` 下已有 `menu/`、`config/`、`page/`）。
  **不放进 `page/`**：Controller 是外壳侧编排，放进引擎包会造成引擎反向依赖外壳。
- 构造注入 `ReadView` + `Host` 接口（`upSystemUiVisibility()` / `isInitFinish()` / `runOnMain {}`），
  **不持 Activity**。
- 职责：只做「变更 → 引擎/外壳调用」的映射决策。不读 DB、不写偏好、不做排版计算、不持 UI 控件。

### 4. 分支归属

| value | 枚举 | 归属 |
| --- | --- | --- |
| 0 | `SystemBar` | 外壳（`Host`） |
| 1/2/3/4/6/8/9/10/11/12 | `Background`/`Style`/`BackgroundAlpha`/`TouchSlop`/`Content`/`ChapterStyle`/`Invalidate`/`ChapterLayout`/`Render`/`TouchArea` | 引擎（纯转发） |
| 5 | `Reload` | 编排（`isInitFinish` 守卫是编排规则，不是 Activity 业务） |
| 13 | `PageAnim` | 编排（切协程的判断是编排决策，能力由 `Host.runOnMain` 提供） |

### 5. 迁移策略（双 tag 并行）

约 30 处 `postEvent` 无法一次改完（跨 10+ 文件）：

1. 新增 `EventBus.UP_CONFIG_V2`，payload `Set<ReadViewChange>`；
   `ReadBookActivity` 同时订阅两个 tag。
2. 生产方逐个迁移，每迁完一个计数减一。
3. 全部迁完后删除旧 tag 与旧observer。

> **双发可接受**：13 个分支的渲染调用（`upBg()` / `upStyle()` / `invalidateTextPage()` 等）
> 全部幂等，重复执行不改变结果。生产方迁完立即收口，不留双发。

### 6. value 7 的处置约束（既有缺口，勿想当然）

现状 `when` 无 value 7 分支、也无 `else`，未知值静默忽略。
**实测确认：改造 A落地后该缺口仍存在，属既有缺口，不是任何本次改造引入的。**

补`else` / 补枚举值时**必须先确认「7 是否为已废弃值」再定处置方式**：

- 若已废弃：`ReadViewChange` 显式不设该值，在本 ADR 记录废弃结论，不要补映射。
- 若仍有语义：先查清它当年对应什么行为（可查 git log 与 `EventBus.kt:35` 的注释），
  再补枚举值与映射。

**切勿为了「让 `when` 穷尽」而随手把 7 映射到某个动作**——
`when` 穷尽性是编译期工具，不是给遗留缺口找填充物的理由。

## Consequences

### 正面

- payload 自解释：`arrayListOf(2, 6, 9, 11)` → `setOf(Style, Content, Invalidate, Render)`。
- 新增变更类型漏处理时编译红，不再静默忽略（现状 value 7 缺失即为该失效模式的既有证据）。
- 13 个分支的映射有单测入口（`ReadViewControllerTest` 可用假 `ReadView` + 假 `Host` 驱动）。
- 满足 `live-event-bus-rules.md` §2 规则 2 与 §2 规则 3（enum 集约 50 字节，远低于 1KB 粘性红线）。
- Controller 不持 Activity，与 `ReadMenuViewModel` 持 `appContext` 而非 Activity 的既有做法同向。

### 负面 / 代价

- 迁移期双 tag 并行，同一变更可能触发两次（幂等，可接受）。
- 约 30 处 `postEvent` + 3 个旧 observer 需改，是 10+ 文件的机械改动。
- 新增 `ReadViewController` 一个类（约 60 行），`ReadBookActivity` 的 19 行 `when` 迁走。

### 风险

分支 5（`Reload`）与 13（`PageAnim`）含宿主知识，若 `Host` 实现漏掉 `isInitFinish` 守卫或
`runOnMain` 的协程切换，表现为「重载不生效」或「切页动画在非主线程执行」——
后者可能抛 `CalledFromWrongThreadException`。缓解：Controller 单测覆盖这两条分支，
且门禁保留编译 + 实机「阅读设置改字号/改翻页动画」走查。

## Related ADRs

- ADR-0002（解耦 `ReadView.callBack` 硬转型）——**本 ADR 依赖其落地**。
  Controller 的 `Host` 接口能力只有在回调显式注入后才可安全持有，
  否则触发回调路径会碰到隐式 `activity` 强转的 NPE 风险面。