# ADR-0002：解耦 `ReadView.callBack` 硬转型，改为显式注入

## Status

Accepted（2026-08-24）

## Background

`ui/book/read/page/ReadView.kt:64` 现状：

```kotlin
val callBack: CallBack get() = activity as CallBack
```

`ReadView.CallBack`（`ReadView.kt:965-978`）共 12 个成员，由 `ReadBookActivity`（`ReadBookActivity.kt:166`）实现。
引擎内共 17 处调用（`ReadView.kt` 16 处 + `PageDelegate.kt:184` 1 处）。

三个问题：

1. **隐式全局查找**。`activity` 是 `ViewExtensions.kt:71` 的扩展，实际是
   `getCompatActivity(context)` —— 沿 `ContextThemeWrapper` 链回溯。查找失败返回 null，
   此时 `as CallBack` 抛 `NullPointerException`；找到但类型不符抛 `ClassCastException`。
   两种都在阅读页首次渲染时爆，且爆点栈里看不到「谁依赖了宿主」。
2. **无法单测**。引擎的 `click(action)`（`ReadView.kt:613-650`）14 个分支里有一半走回调，
   要测就必须伪造一个 Activity。
3. **锁死 Compose 化路径**。未来阅读页 UI 换成 Compose，宿主不再是 Activity，
   `activity as CallBack` 这行直接编译不过——12 个成员里 10 个本该由 UI 层主动提供，
   却被接口签名伪装成「宿主必须实现的方法」。

同项目已有正确范式可循：`model/ReadBook.kt:66` 的 `var callBack: CallBack? = null`
配合 `register()`/`unregister()`（`ReadBook.kt:1318-1330`），且带引用比对防误清。

## Decision

`ReadView.callBack` 改为**可空 + 显式 attach/detach**，由 Activity 在 `onActivityCreated` 注入。

1. **可空而非 `lateinit`**：

   ```kotlin
   var callBack: CallBack? = null
       private set
   ```

   硬约束：`ReadView.init`（162-176 行）在 inflate 时同步执行，其中 `upPageAnim()`（731 行）
   首次赋值 `pageDelegate`，触发其 setter（67-72 行）→ `upContent()`（774 行）→
   795 行 `callBack.screenOffTimerStart()`。**即构造期必然走到回调**，
   而 `setContentView` 发生在 `BaseActivity.onCreate:105`，早于 `onActivityCreated`（127 行）。
   `lateinit` 在这里会抛 `UninitializedPropertyAccessException`；可空 + `?.` 是唯一安全形式。
   额外收益：非空→可空是编译期强制，漏改必红，不存在沉默错误。

2. **`private set` + attach/detach 方法**：外部只能通过 `attachCallBack(cb)` /
   `detachCallBack(cb)` 变更。`detach` 用 `===` 引用比对（对齐 `ReadBook.kt:1327`），
   防误清其他调用方的回调。

3. **注入时机 = `Activity.onActivityCreated`**（`ReadBookActivity.kt:304` 的
   `magnifierOverlay` 赋值之后、`upScreenTimeOut()`（310 行）之前）；
   反注入 = `onDestroy`（`ReadBook.unregister` 之前）。
   否决 `onAttachedToWindow`（会多次触发，需去重，心智负担大于收益）；
   否决 `AndroidView` factory（`ReadView` 是纯 View 体系控件，当前宿主是 XML + ViewBinding）。

   > **订正**：初稿写作「在 `observeLiveBus()` 之后」，与代码结构不符。
   > `observeLiveBus()` 是 `BaseActivity.onCreate:117` 的独立模板方法钩子
   > （`ReadBookActivity.kt:2351` 覆写），`onActivityCreated()` 是 `:127` 的另一个钩子，
   > **二者不是同一个函数，不存在相邻关系**。两者同为 `setContentView`（`:105`）之后的钩子，
   > 注入点放`onActivityCreated` 内即可，**不依赖 `observeLiveBus` 的执行时机**。

   > **注意执行顺序**：`attachCallBack(this)` 的下一行是 `upScreenTimeOut()`，
   > 后者会自行调用 `screenOffTimerStart()`，从而覆盖构造期丢失的那次。
   > 若把 `upScreenTimeOut()` 挪走，构造期的 `screenOffTimerStart()` 会真的丢失，
   > 此时正确做法是**保证 `upScreenTimeOut()` 被调用**，而不是在 `attachCallBack` 里补调。
   > 机制见 Consequence 的说明。

4. **本次只改注入形态，不拆接口**。12 个成员保持原样。理由：拆成 3 个接口会让
   `ReadBookActivity` 同时实现 3 个接口，改动面扩到 `ContentTextView` 之外的调用方，
   收益不抵风险。成员分类结论已落在
   `docs/architecture/阅读页架构解耦方案.md` §1.5，供后续 Compose 迁移时执行。

5. **只改 `ReadView.callBack`，不动 `ContentTextView.callBack`**。
   项目里有**两个同名但独立**的 `callBack` 字段，难度差一个量级，不可混为一谈：

| 维度       | `ReadView.callBack`（本 ADR 范围） | `ContentTextView.callBack`（另案）     |
| ---------- | ---------------------------------- | -------------------------------------- |
| 外部调用点 | 1 处（`PageDelegate.kt:184`）      | 0 处                                   |
| 内部调用点 | 16 处                              | 29 处（`isScroll` 独占 11 处）         |
| 成员性质   | 10 外壳意图 + 2 引擎状态           | **8 引擎内部状态 + 3 外壳意图**        |
| 字段       | `val`（getter）                    | `var`（已预留重新赋值空间）            |
| 触及交互   | 翻页/点击/息屏                     | **文本选择 + 长截图 + 图片操作**热路径 |

`ContentTextView` 的 8 个「成员」实为 `ReadView` 自身数据的绕道透传
（如 `isScroll` 的 Activity 实现就是 `get() = binding.readView.isScroll`，`ReadBookActivity.kt:245`），
真正的外壳意图只有 `clickImg` / `oldClickImg` / `onImageLongPress` 3 个。
正确解法是拆成 `RenderState`（`ReadView` 实现）+ `SelectionHost`（宿主实现）两个接口，
并**各自独立注入**（`ContentTextView` 不经 `ReadView` 透传，否则 `ReadView` 变成中介、
`by lazy` 创建的 `PageView` 级联时序易错）。
该项另案立项，落地节奏见方案 §1.11.4（A'-1 零行为变更先落地，A'-2 再拆接口）。

6. **不动的其他同类项**：
   - `model/ReadBook.kt:66` 的 `callBack`（已是可空 + register/unregister，模式正确）

## Consequences

### 正面

- 17 处调用点（外部 1 + 内部 16）全部改为 `callBack?.xxx()`，编译器强制暴露每一处，
  不需要人工排查。
- **外部仅 1 处调用点**，接口无外溢，改造不波及 `ContentTextView` 之外的任何组件——
  这是本改动风险可控的根本依据。
- `isInitFinish` 三处（`ReadView.kt:944/949/954`）语义等价：null 时返回 null，
  与原本 `if (isInitFinish) ... else null` 的 false 分支一致。
- `detachCallBack` 让 `ReadView` 不再在 `onDestroy` 后持有 Activity，比现状更安全。
- 引擎可脱离 Activity 单测（注入假回调即可）。

### 负面 / 代价

- 引入「可能为 null」的分支语义。构造期（`callBack` 尚为 null）时：
  - `upContent()` 795 行的 `screenOffTimerStart()` 被跳过。
    **但无需补偿**：宿主 `attachCallBack(this)` 的下一行即 `upScreenTimeOut()`
    （`ReadBookActivity.kt:309`），后者读完 `PreferKey.keepLight` 给 `screenTimeOut`
    赋值后会自行调用 `screenOffTimerStart()`。
    初稿曾要求「在 `attachCallBack` 末尾补调一次」，**该补偿是多余的已删除**——
    `screenOffTimerStart()` 的方法体全部包在 `handler.post {}` 内
    （`ReadBookActivity.kt:2455`，handler 由 `Handler.createAsync(mainLooper)`
    产出，`utils/HandlerUtils.kt:19`，异步队列），而
    `attachCallBack` 与 `upScreenTimeOut()` 在同一主线程消息内同步连续执行，
    **两次 post 读到的是同一个 `screenTimeOut` 值，不存在脏值**；
    补调的净效果只是纯粹多一次 post（多一次 `keepScreenOn` 与一次
    `removeCallbacks`/`postDelayed`）。

    > 订正记录：本ADR 初版把删除理由写成「会读到未初始化的 `screenTimeOut = 0`、算出脏值导致熄屏」，
    > **该机制推导亦错**，错因是只静态读了调用点顺序、未读 `screenOffTimerStart()` 的实现。
    > 结论（删补偿）始终正确，机制表述以本版为准。

  - `currentChapter`/`nextChapter`/`prevChapter` 返回 null——与 `isInitFinish == false` 等价，无需处理。
- 落地需 4 步（A-1 故意编译红 → A-2 → A-3 → A-4 端到端验证），每步一个 commit，便于二分定位。

### 风险

改动落在**渲染热路径**（`upContent` / 翻页 / 触摸），改坏直接白屏或崩溃。
缓解见方案 §1.9 的分步顺序与 §1.10 的十项实机走查（含两条边界流：
onCreate 后立刻 finish、书未加载完时切章节）。

## Related ADRs

- ADR-0003（UP_CONFIG 固化为 ReadViewController）——依赖本 ADR 的注入点落地，
  否则 Controller 持有 `ReadView` 时会碰到隐式 `activity` 强转带来的 NPE 风险。
- `docs/adr/0001-ui-file-organization.md`（UI 文件组织边界）——本方案遵循其
  「功能聚合优先、纯分层稍让步」原则：`ReadViewController` 放
  `ui/book/read/controller/` 子包而非混入 `page/`。
