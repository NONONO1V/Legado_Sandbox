# ADR-0005：宿主回调硬转型缺陷模式立项（Context 链隐式查找 + 裸转型 + 爆点不可诊断）

## Status

**已立项未实施（Proposed，2026-10-19 立项）**

本文**只立项，不实施**。§5 明确说明本轮不做的理由。
本文档不声称任何一处待处理项已被修复，也不含任何运行时验证结论。

立项动因：ADR-0004 §6 曾把同类问题标为「另案」，但工作区内**没有对应文件**——
该「另案」会随 ADR-0004 的完成而被连带遗忘。本文把这一缺陷模式正式立项，
使其脱离单篇 ADR 的存亡周期。

## 1. 缺陷模式定义

阅读页有一类反复出现的写法，其三个特征**同时出现**时构成一个独立缺陷模式：

| 特征 | 说明 | 为什么是缺陷 |
| --- | --- | --- |
| **特征 A：Context 链隐式查找** | 通过 `View.activity` 扩展拿宿主，实现是沿 `ContextThemeWrapper.baseContext` 链回溯（`ViewExtensions.kt:62-69`的 `getCompatActivity`） | 依赖关系从源码签名上**不可见**。读代码看到的是 `view.activity.callBack`，看不出它要求宿主必须是某个特定 Activity |
| **特征 B：裸转型** | `activity as CallBack`，而不是 `as?` + 判空 | 失败模式被放大：查找失败抛 `NullPointerException`、类型不符抛 `ClassCastException`，两种都在**首次进入该功能时**才爆 |
| **特征 C：爆点不可诊断** | 异常从转型点抛出，爆点栈里只有「谁在转型」，**看不出「谁依赖了宿主」** | 排查者必须先反推完整的 Context 链才能定位责任方，定位成本与崩溃点不匹配 |

**三特征的关系**：A 是必要条件（没有隐式查找就没有这类转型），
B 决定了失败是崩溃还是静默降级，**C 决定了崩溃后能否快速定位**。
单独修B（改成 `as?`）能消除崩溃，但A 与 C 仍在——依赖关系依然隐式、爆点依然不可读。

**本模式与 ADR-0004 的关系**：ADR-0004 处理的是「谁提供数据」的归属问题，
本文处理的是「依赖怎么被找到」的查找方式问题。两者正交，不可互相替代。

## 2. 缺陷清单（实测，含文件路径与行号）

以下 4 处均已按 §1 的三特征逐条核对。

### 2.1 已解决 1 处

| 项 | 内容 |
| --- | --- |
| 文件 | `ui/book/read/page/ContentTextView.kt` |
| 原形态 | 构造期 `init { callBack = activity as CallBack }` |
| 处置 | 由 **ADR-0004**（`ADR-0004-content-text-view-callback-deferral.md`）实施完成 |
| 终态实测 | `grep -c "callBack"` = **0**；`activity as CallBack` 门禁无输出 |
| 备注 | 该处是本缺陷模式在项目中**唯一的完整处置范例**：改为 `attach*` 显式注入（`===` 比对 + `LogUtils.e` 留痕），依赖关系从 Context 链变为构造参数，特征 A/B/C 同时消除 |

### 2.2 待处理 3 处

| # | 文件:行 | 当前代码 | 特征 | 后果 |
| --- | --- | --- | --- | --- |
| 1 | `ui/book/read/MangaMenu.kt:46` | `private val callBack: CallBack get() = activity as CallBack` | A + B + C | **NPE / CCE 二选一，取决于宿主**。在非 `CallBack` 宿主中打开漫画菜单即抛；爆点栈只显示转型点，看不出是 MangaMenu 依赖宿主 |
| 2 | `ui/book/read/SearchMenu.kt:33` | `private val callBack: CallBack get() = activity as CallBack` | A + B + C | **同上**，触发时机为搜索菜单交互。搜索菜单与阅读菜单是同一宿主契约的两处独立实现，两处各自硬转型——修一处不会带动另一处 |
| 3 | `ui/book/read/page/PageView.kt:47` | `private val readBookActivity get() = activity as? ReadBookActivity` | A + C（**无 B**） | `?.` 使查找失败返回 null，**不抛 NPE**，故不属崩溃路径；但依赖关系仍隐式（读不出PageView 要求宿主是 `ReadBookActivity`），且类型不符时静默为 null，**失败被降级为「功能不生效」而非崩溃**，诊断难度高于第1、2 处 |

**第3 处的性质要与前两处区分开**：`as?` 不是「更安全的写法」，
而是「把崩溃换成静默失效」的取舍——特征 C 在这一处**更严重**，
因为没有任何异常可用来反推问题现场。本文把它列为待处理项而非「已合规」，
理由就是特征 A 与 C 仍在。

### 2.3 不在本文范围的同类写法

| 位置 | 处置 | 理由 |
| --- | --- | --- |
| `ReadView.kt:280` `activity?.windowManager` | 不纳入 | 隐式查找（特征 A）在，但取的是系统服务而非宿主回调，不构成「对宿主的类型耦合」，且已用可空形态 |

## 3. 建议处置（不在本轮实施）

### 3.1 处置范式：与 ADR-0004 同款

对第 1、2 处（`MangaMenu`/`SearchMenu` 的 `callBack`）：

1. 定义或复用一个小接口，声明菜单需要的外壳能力；
2. 由宿主 Activity 在明确时点（`onActivityCreated` 一类的钩子）**显式注入**，
   配`attach`/`detach` 方法，`detach` 用 `===` 引用比对防止误清；
3. `attach` 若检测到重复注入，用日志留痕（沿用 `LogUtils.e` 形态）。

这样一次消除三个特征：依赖关系进签名（A）、无转型点（B）、爆点指向注入口（C）。

对第 3 处（`PageView.readBookActivity`）：注入 `ReadBookActivity` 会让引擎层 `PageView`
反向依赖具体外壳 Activity 类型，与 ADR-0004 确立的依赖方向冲突。
**建议改为注入该能力所需的窄接口**（即「是否处于分屏/多窗口」这一个查询），
而不是把整个 `ReadBookActivity` 注入进来。

### 3.2 取值形态：按性质选，不统一

ADR-0004 §1A.4 立的判据——**「这个『取不到』是否在预期路径内」**——在此继续适用：

| 注入源性质 | 建议形态 | 理由 |
| --- | --- | --- |
| 注入点早于任何访问、缺失即接线 bug | `checkNotNull` 收敛为 1 个失败点 | 与 ADR-0004 的 `state` / `parentView` 同款 |
| 注入点晚于视图构造、缺失是正常时序结果 | 可空 + `?.` | 与 ADR-0004 的 `selectionHost` 同款；且必须先证明访问点不可能早于注入 |

**不得因为「前两处用了 `as?` 能跑」就一律改可空**——那会把崩溃换成静默失效，
特征 C 从「不可诊断」变成「无迹可寻」。

## 4. 与既有门禁的关系（本文最重要的一条交付）

ADR-0004 门禁 1（`grep -n "activity as CallBack"`）**必须限定到单文件**。
原因正是本文登记的 3 处：

```bash
# 正确：单文件，当前实测无输出（ADR-0004 通过）
grep -n "activity as CallBack" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt

# 错误：目录级，MangaMenu.kt:46 与 SearchMenu.kt:33 会命中，门禁必然误报
grep -rn "activity as CallBack" app/src/main/java/io/legado/app/ui/book/read/
```

**因此本文立项的一个直接收益**：ADR-0004 的门禁 1 之所以必须写成单文件口径，
不再只是「一条要小心写的门禁」，而是**有明确归属的、待处理的 3 处缺陷**。
本文是该单文件口径限制的**成因说明**，两处应交叉引用。

## 5. 为什么本轮不做

1. **不在 ADR-0004 范围**：ADR-0004 的边界是「UI 外壳 ↔ `ContentTextView` 引擎」的依赖方向，
   `MangaMenu`/`SearchMenu` 属Menu 侧。改动面外溢会让 ADR-0004 的回滚粒度失效——
   ADR-0004 设计上每步都能单commit revert，掺入无关改动会破坏这个性质。
2. **避免改动面外溢**：`SearchMenu` 与 `MangaMenu` 的 `callBack` 实际指向哪套接口、
   有多少自用点，需各自独立盘点（ADR-0004 的盘点方式是对 `ContentTextView` 做一次
   29 处调用点的穷举）。这不是顺手能带上的改动，需要独立的实测工时。
3. **本文写作时未做盘点**：本文只登记已实测的行号与形态，
   **未盘点这 3 处的调用点数量与改造工作量**。
   在盘点完成前给出工时或改动清单都是猜测，按§1.12.1 不做断言。

## 6. 下一步（待执行，非承诺）

1. 逐处盘点 3 个调用点的调用面（按 ADR-0004 的口径纪律：按方法体判定，不按裸计数）；
2. 判定每处的注入源性质（§3.2 判据），确定 `checkNotNull` 或可空；
3. 改动前先为每处补可执行门禁，判据必须**只匹配代码行**——
   口径纪律见 ADR-0004 门禁 3 的修正记录（注释里出现标识符即污染计数的实测教训）。

## Related ADRs

- **ADR-0004**（`ContentTextView.callBack` 解耦）——本文 §2.1 的处置范例。
  其 §6 曾把本文这3 处标为「另案」但无对应文件，本文即为该「另案」的正式立项载体。
- **ADR-0002**（`ReadView.callBack` 显式注入）——项目内`attach`/`detach` +
  `===` 比对 + `LogUtils.e` 留痕这一注入范式的最早来源，本文 §3.1 沿用同款。