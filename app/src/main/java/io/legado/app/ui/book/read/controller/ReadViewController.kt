package io.legado.app.ui.book.read.controller

import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.provider.ChapterProvider

/**
 * 阅读配置变更类型。取代 `UP_CONFIG` 的裸 `Int` payload。
 *
 * **为什么是 enum 集而不是 sealed class**：payload 语义是「一组无序、无参数的变更类型」，
 * 本质是枚举集而非「带数据的事件」——13 个分支全部无参，sealed class 只会得到一堆
 * `data object` 空壳。enum另有 `values()` 可用于完整性自检。详见
 * `docs/architecture/阅读页架构解耦方案.md` §2.4。
 *
 * **为什么不是裸 Int**：原 `ArrayList<Int>` 里 `0..13` 的含义只存在于 `when` 分支的顺序里，
 * `arrayListOf(2, 6, 9, 11)` 这种 payload 读者完全无法理解；且新增枚举值时
 * `when` 强制穷尽会编译报错，比「未知值静默忽略」更早暴露问题。
 *
 * **关于 value 7**：原 `when` 跳过 7 且无 `else`，是既有缺口（**非任何改造引入**）。
 * 实测全仓 62 处 `postEvent(UP_CONFIG, arrayListOf(...))` 全部为字面量，
 * 实际发送过的值精确等于 `0,1,2,3,4,5,6,8,9,10,11,12,13`——**没有任何发送方发7**，
 * 其余 5 个 `UP_CONFIG` 消费方也无一处理 7。故判定 7 为**已废弃值，不予映射**
 * （详见 ADR-0003 第 6 节）。若将来确认 7 仍有语义，先查清其历史行为再新增枚举值，
 * 不要为了「让 when 穷尽」把 7 随手映射到某个动作。
 *
 * @param rawValue 对应旧 `UP_CONFIG` payload 里的裸 Int，仅用于双tag 过渡期与排查，
 *   不参与任何业务判断。7 无对应枚举——因为它是废弃值。
 */
enum class ReadViewChange(val rawValue: Int) {
    /** 刷新系统栏可见性（外壳能力，经 [ReadViewController.Host] 转发） */
    SystemBar(0),

    /** 重算阅读背景色 */
    Background(1),

    /** 重排文字样式（字号/字体/行距等） */
    Style(2),

    /** 重算背景透明度 */
    BackgroundAlpha(3),

    /** 重算触摸滑动阈值（九宫格判定用的 slop） */
    TouchSlop(4),

    /** 重新加载章节内容。**需 init 守卫**——引擎未就绪时重载会拿不到章节 */
    Reload(5),

    /** 重建当前页内容 */
    Content(6),

    /** 重算章节排版样式 */
    ChapterStyle(8),

    /** 使已排版文本失效（下一帧重排） */
    Invalidate(9),

    /** 重算章节布局 */
    ChapterLayout(10),

    /** 提交渲染任务到渲染队列 */
    Render(11),

    /** 重算九宫格点击区域阈值 */
    TouchArea(12),

    /** 重播换页动画。**需切协程**——Activity 侧是 `lifecycleScope.launch` */
    PageAnim(13),
    ;

    companion object {

        /**
         * 旧 payload 的 `Int` → 枚举。返回 null 表示该值已废弃或非法（当前仅 7）。
         *
         * 双tag 过渡期用：旧 `UP_CONFIG` 发的是裸 Int，消费侧经此转换，
         * 转换失败即**显式丢弃并留日志**，不再像原先那样静默忽略。
         */
        fun fromRaw(value: Int): ReadViewChange? = entries.firstOrNull { it.rawValue == value }
    }
}

/**
 * 阅读配置变更的调用编排层。
 *
 * 它把「配置变了」翻译成「引擎要做什么」，是 Activity 与自绘引擎之间的编排层。
 * **不属于 `page/` 包**——`page/` 是引擎包，Controller 是外壳侧的编排，
 * 放进引擎包会造成引擎反向依赖外壳。
 *
 * 职责边界：
 * - 做：变更 → 引擎调用的映射；决定哪些变更需要外壳配合（系统栏 / 协程切换 / init 守卫）
 * - 不做：不持有 UI 控件；不做排版计算；不读 DB / 不写偏好
 *
 * 与宿主的关系：构造注入 [ReadView] 与 [Host] 接口，**只持接口不持 Activity**，
 * 生命周期错位时靠接口解耦。Activity 在 `onActivityCreated` 创建，`onDestroy` 置空。
 */
class ReadViewController(
    private val readView: ReadView,
    /** 需要外壳配合的少数几项；纯引擎调用不经过宿主 */
    private val host: Host,
) {

    /**
     * 宿主能力接口：只声明「只有 UI 外壳能做」的三件事。
     *
     * 引擎就绪判断与切主线程是**外壳知识**，但「何时需要它们」是**编排决策**——
     * 后者归Controller，前者由本接口提供。
     */
    interface Host {

        /** 刷新系统栏可见性 */
        fun upSystemUiVisibility()

        /** 引擎是否已初始化完成。[ReadViewChange.Reload] 的守卫条件 */
        fun isInitFinish(): Boolean

        /** 在主线程执行需要协程的重建动作（换页动画走 Activity 的 `lifecycleScope`） */
        fun runOnMain(block: () -> Unit)
    }

    /**
     * 应用一组配置变更。
     *
     * 逐个 [apply] 而非批量合并：13 个分支的渲染调用（`upBg` / `upStyle` /
     * `invalidateTextPage` 等）**都是幂等的**，重复执行不改变结果，
     * 保持一一对应比引入合并逻辑更可控。
     */
    fun apply(changes: Set<ReadViewChange>) {
        changes.forEach { apply(it) }
    }

    /**
     * 应用单个配置变更。[ReadViewChange] 的 `when` 由编译器保证穷尽——
     * 新增枚举值而漏加分支会**编译报错**，这正是想要的失效模式。
     */
    fun apply(change: ReadViewChange) {
        when (change) {
            // 0：纯外壳（系统栏），转发给宿主，Controller 不自己算
            ReadViewChange.SystemBar -> host.upSystemUiVisibility()

            ReadViewChange.Background -> {
                readView.upBg()
                // 背景（含图片）变化会更新 bgMeanColor，状态栏图标深浅需同步刷新
                host.upSystemUiVisibility()
            }
            ReadViewChange.Style -> readView.upStyle()
            ReadViewChange.BackgroundAlpha -> readView.upBgAlpha()
            ReadViewChange.TouchSlop -> readView.upPageSlopSquare()

            // 5 需要 init 守卫：「引擎就绪才重载」是编排规则而非 Activity 的业务，
            // 这正是它该落在 Controller 而不是 Activity 的理由
            ReadViewChange.Reload -> if (host.isInitFinish()) {
                ReadBook.loadContent(resetPageOffset = false, forceReload = true)
            }

            ReadViewChange.Content -> readView.upContent(resetPageOffset = false)
            ReadViewChange.ChapterStyle -> ChapterProvider.upStyle()
            ReadViewChange.Invalidate -> readView.invalidateTextPage()
            ReadViewChange.ChapterLayout -> ChapterProvider.upLayout()
            ReadViewChange.Render -> readView.submitRenderTask()
            ReadViewChange.TouchArea -> readView.upPageTouchClick()

            // 13 走 lifecycleScope：「何时需要切协程」是编排决策，
            // 「怎么切」是宿主能力——Controller 只表达前者
            ReadViewChange.PageAnim -> host.runOnMain { readView.upPageAnim() }
        }
    }
}
