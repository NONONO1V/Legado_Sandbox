package io.legado.app.ui.book.read.page

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import io.legado.app.R
import io.legado.app.data.entities.Bookmark
import io.legado.app.help.book.isOnLineTxt
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.association.OpenUrlConfirmActivity
import io.legado.app.ui.book.read.page.delegate.PageDelegate
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.page.entities.TextPos
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.ui.book.read.page.entities.column.ButtonColumn
import io.legado.app.ui.book.read.page.entities.column.TextHtmlColumn
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.ReviewColumn
import io.legado.app.ui.book.read.page.entities.column.TextBaseColumn
import io.legado.app.ui.book.read.page.entities.column.TextColumn
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.book.read.page.provider.TextPageFactory
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.utils.LogUtils
import io.legado.app.utils.activity
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * 阅读内容视图
 */
class ContentTextView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var selectAble = AppConfig.textSelectAble
    val selectedPaint by lazy {
        Paint().apply {
            color = context.getCompatColor(R.color.btn_bg_press_2)
            style = Paint.Style.FILL
        }
    }

    /**
     * 外壳交互能力的显式注入口。由宿主 Activity 在 `onActivityCreated` 内经
     * [ReadView.attachSelectionHost] 级联注入，`onDestroy` 时对称摘除。
     *
     * **字段可空 + 调用点 `?.`，刻意不照抄 [state] / [parentView] 的 `checkNotNull`**：
     * 注入点（`onActivityCreated`）晚于本视图的 inflate，而 inflate 发生在
     * `setContentView` 之内，两者在同一个同步 `onCreate` 栈上。所以从 inflate 到注入之间
     * 存在一个真实的窗口期，「未注入」是**正常时序结果**，不是接线 bug——
     * 对正常时序fail-fast 是把正常当异常，反而制造崩溃风险。
     *
     * 窗口期安全性依据（`docs/decisions/ADR-0004-content-text-view-callback-deferral.md` §7）：
     * 8 个调用点全部需要触摸或 800ms 延时才能到达，且已穷举 15 个 `observeLiveBus` observer，
     * 方法体均不触达这些点。
     *
     * **维护纪律（ADR §7）**：给本接口新增成员前，必须重跑 ADR §7 的可达性表，
     * 确认新成员**不可能在 attach 之前被调用**；否则不能沿用可空形态，
     * 需改用 [state] 那样的 `checkNotNull` 收敛形态。
     */
    private var selectionHost: SelectionHost? = null
        private set

    fun attachSelectionHost(host: SelectionHost) {
        val old = selectionHost
        if (old != null && old !== host) {
            // 不该发生：重复注入会静默覆盖旧引用，让注入来源变得不可追踪。
            // 不抛异常（交互热路径），只记一条日志留痕。
            LogUtils.e(TAG, "attachSelectionHost 覆盖已存在的外壳: old=$old, new=$host")
        }
        selectionHost = host
    }

    /**
     * 反注册。用 `===` 引用比对，与 [ReadView] 的宿主反注册入口一致，防止误清别人的宿主。
     */
    fun detachSelectionHost(host: SelectionHost) {
        if (selectionHost === host) {
            selectionHost = null
        }
    }

    /**
     * 引擎内部状态的显式注入口。由 [ReadView] 在 `init` 尾部同步级联注入。
     *
     * 字段声明可空而非 `lateinit`：注入发生在 [ReadView] 的 `init` 尾部，而本视图在
     * `PageView` 构造期就被 inflate 创建，早于它。可空 + 访问期收敛是与 ADR-0002 一致的
     * 唯一安全形式（`lateinit` 会把「未注入」变成访问时的 `UninitializedPropertyAccessException`）。
     */
    private var renderState: RenderState? = null
        private set

    fun attachRenderState(state: RenderState) {
        val old = renderState
        if (old != null && old !== state) {
            // 不该发生：重复注入会静默覆盖旧引用，让注入来源变得不可追踪。
            // 不抛异常（渲染热路径），只记一条日志留痕。
            LogUtils.e(TAG, "attachRenderState 覆盖已存在的引擎状态: old=$old, new=$state")
        }
        renderState = state
    }

    /**
     * 取已注入的引擎状态。
     *
     * 这里**故意不做** `?:` 兜底：取不到就是接线漏了，静默兜底会把「没注入」伪装成
     * 「没有下一页/没有翻页委托」，让渲染画出空白页却查不到原因。收敛成一次显式失败，
     * 爆点直指 [attachRenderState]，且下游 19 处调用点全部保持非空、无需 `?.` 分支。
     */
    private val state: RenderState
        get() = checkNotNull(renderState) {
            "ContentTextView 未拿到 RenderState：ReadView.attachRenderStateToPages 未执行"
        }

    /**
     * 直接上层视图。`headerHeight` / `imgBgPaddingStart` 是它的测量结果，
     * 不是外壳 Activity 的——原先绕外壳接口取这两个值，是纯多余的一跳中转。
     *
     * 由 [PageView] 在自身 `init` 内同步注入（见 [PageView.attachPageView]）。
     * 不用 `parent as? PageView`：inflate 时本视图先构造再被 `addView` 进 `vw_root`，
     * 构造期 `parent` 为 null，且强转时机不可控。
     *
     * 无泄漏：上层视图已强持有本视图，反向引用构成的闭环由 View 树整体持有，
     * 随 Activity 销毁一并回收，不构成独立泄漏源。
     */
    private var pageView: PageView? = null
        private set

    fun attachPageView(view: PageView) {
        val old = pageView
        if (old != null && old !== view) {
            // 不该发生：本视图与上层视图是一对一关系，重复注入说明布局被复用错了。
            // 不抛异常（渲染热路径），只记一条日志留痕。
            LogUtils.e(TAG, "attachPageView 覆盖已注入的上层视图: old=$old, new=$view")
        }
        pageView = view
    }

    /**
     * 取已注入的直接上层视图。
     *
     * 这里**故意不做** `?:` 兜底，判据是「这个『取不到』是否在预期路径内」：
     * 注入点是 [PageView] 自己的 `init`，与本视图的创建同属一次构造，
     * 而两个取值点（选择端点跟随）都在触摸路径上，晚于 inflate 若干个生命周期阶段——
     * 「取不到」不是预期路径内的业务分支，而是接线缺失，静默 return 会让
     * `selectStartMoveIndex` 里的 `upSelectChars()` 照常执行、引擎侧选区前进，
     * 而外壳手柄停在旧位置，表现为菜单错位且无任何日志可查。
     * 收敛成一次显式失败，爆点直指 [attachPageView]。
     */
    private val parentView: PageView
        get() = checkNotNull(pageView) {
            "ContentTextView 未拿到 PageView：PageView.attachPageView 未执行"
        }

    private val visibleRect = ChapterProvider.visibleRect
    val selectStart = TextPos(0, -1, -1)
    private val selectEnd = TextPos(0, -1, -1)
    var textPage: TextPage = TextPage()
        private set
    var isMainView = false
    var longScreenshot = false
    var reverseStartCursor = false
    var reverseEndCursor = false

    /** 排队中的跨页选择翻页方向（null 表示当前没有排队） */
    private var pendingSelectAutoPageForward: Boolean? = null

    /** 跨页选择排队时记下的手指位置与拖动端，翻页到点后继续用它更新选择 */
    private var lastSelectTouchX = 0f
    private var lastSelectTouchY = 0f
    private var lastSelectDragStartPoint = false

    /** 端点停在内容区边缘够久后执行的翻页 */
    private val selectAutoPageRunnable = Runnable {
        pendingSelectAutoPageForward = null
        selectAutoPage()
    }

    /** 翻页模式下是否正在等待一次翻页动画结束（动画结束后才把端点落到新页） */
    private var selectAutoPageTurning = false

    /** 滚动模式下端点停在边缘外的连续自动滚动：是否在跑、方向、速度（px/秒）、余量、上次时间 */
    private var selectAutoScrollRunning = false
    private var selectAutoScrollForward = true
    private var selectAutoScrollSpeed = 0f
    private var selectAutoScrollOffset = 0f
    private var selectAutoScrollLastTime = 0L

    // 滚动参数
    private val pageFactory get() = state.pageFactory
    private val pageDelegate get() = state.pageDelegate
    var pageOffset = 0
        private set
    private var autoPager: AutoPager? = null
    private var isScroll = false
    private val renderRunnable by lazy { Runnable { preRenderPage() } }
    private var lastClickTime = 0L
    private var doubleClick = false
    private val activeAnimatedColumns = Collections.newSetFromMap(IdentityHashMap<ImageColumn, Boolean>())
    private val drawingAnimatedColumns = Collections.newSetFromMap(IdentityHashMap<ImageColumn, Boolean>())

    // 绘制图片的paint
    val imagePaint by lazy {
        Paint().apply {
            isAntiAlias = AppConfig.useAntiAlias
        }
    }

/**
     * 设置内容
     */
    fun setContent(textPage: TextPage) {
        this.textPage = textPage
        // 非滑动翻页动画需要同步重绘，不然翻页可能会出现闪烁
        if (isScroll) {
            postInvalidate()
        } else {
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!isMainView) return
        ChapterProvider.upViewSize(w, h)
        textPage.format()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawingAnimatedColumns.clear()
        autoPager?.onDraw(canvas)
        if (longScreenshot) {
            canvas.translate(0f, scrollY.toFloat())
        }
        check(!visibleRect.isEmpty) { "visibleRect 为空" }
        canvas.clipRect(visibleRect)
        drawPage(canvas)
        syncAnimatedColumns()
    }

    /**
     * 绘制页面
     */
    private fun drawPage(canvas: Canvas) {
        var relativeOffset = relativeOffset(0)
        textPage.draw(this, canvas, relativeOffset)
        if (!state.isScroll) return
        // 滚动翻页
        if (!pageFactory.hasNext()) return
        val textPage1 = relativePage(1)
        relativeOffset += textPage.height
        textPage1.draw(this, canvas, relativeOffset)
        if (!pageFactory.hasNextPlus()) return
        relativeOffset += textPage1.height
        if (relativeOffset < ChapterProvider.visibleHeight) {
            val textPage2 = relativePage(2)
            textPage2.draw(this, canvas, relativeOffset)
        }
    }

    override fun computeScroll() {
        pageDelegate?.computeScroll()
        autoPager?.computeOffset()
    }

    /**
     * 滚动事件
     * pageOffset 向上滚动 减小 向下滚动 增大
     * pageOffset 范围 0 ~ -textPage.height 大于0为上一页，小于-textPage.height为下一页
     * 以内容显示区域顶端为界，pageOffset的绝对值为textPage上方的高度
     * pageOffset + textPage.height 为 textPage 下方的高度
     */
    fun scroll(mOffset: Int) {
        pageOffset += mOffset
        if (longScreenshot) {
            scrollY += -mOffset
        }
        if (!pageFactory.hasPrev() && pageOffset > 0) {
            pageOffset = 0
            pageDelegate?.abortAnim()
        } else if (!pageFactory.hasNext() &&
            pageOffset < 0 &&
            pageOffset + textPage.height < ChapterProvider.visibleHeight
        ) {
            val offset = (ChapterProvider.visibleHeight - textPage.height).toInt()
            pageOffset = min(0, offset)
            pageDelegate?.abortAnim()
        } else if (pageOffset > 0) {
            if (pageFactory.moveToPrev(true)) {
                pageOffset -= textPage.height.toInt()
                // 页窗口向后翻，跨页选择的选区随之平移
                shiftSelectPage(1)
            } else {
                pageOffset = 0
                pageDelegate?.abortAnim()
            }
        } else if (pageOffset < -textPage.height) {
            val height = textPage.height
            if (pageFactory.moveToNext(upContent = true)) {
                pageOffset += height.toInt()
                // 页窗口向前翻，跨页选择的选区随之平移
                shiftSelectPage(-1)
            } else {
                pageOffset = -height.toInt()
                pageDelegate?.abortAnim()
            }
        }
        postInvalidate()
    }

    fun submitRenderTask() {
        renderThread.submit(renderRunnable)
    }

    private fun preRenderPage() {
        val view = this
        var invalidate = false
        pageFactory.run {
            if (hasPrev() && prevPage.render(view)) {
                invalidate = true
            }
            if (curPage.render(view)) {
                invalidate = true
            }
            if (hasNext() && nextPage.render(view) && state.isScroll) {
                invalidate = true
            }
            if (hasNextPlus() &&
                nextPlusPage.render(view) &&
                state.isScroll &&
                relativeOffset(2) < ChapterProvider.visibleHeight
            ) {
                invalidate = true
            }
            if (invalidate) {
                postInvalidate()
                pageDelegate?.postInvalidate()
            }
        }
    }

    /**
     * 重置滚动位置
     */
    fun resetPageOffset() {
        pageOffset = 0
    }

    internal fun registerAnimatedColumn(column: ImageColumn) {
        drawingAnimatedColumns.add(column)
    }

    private fun syncAnimatedColumns() {
        val iterator = activeAnimatedColumns.iterator()
        while (iterator.hasNext()) {
            val column = iterator.next()
            if (!drawingAnimatedColumns.contains(column)) {
                column.detachAnimatedView()
                iterator.remove()
            }
        }
        drawingAnimatedColumns.forEach { column ->
            if (activeAnimatedColumns.add(column)) {
                column.attachAnimatedView(this)
            }
        }
    }

    override fun onDetachedFromWindow() {
        stopSelectAutoScroll()
        activeAnimatedColumns.forEach { it.detachAnimatedView() }
        activeAnimatedColumns.clear()
        drawingAnimatedColumns.clear()
        super.onDetachedFromWindow()
    }

    /**
     * 长按
     */
    fun longPress(
        x: Float,
        y: Float,
        select: (textPos: TextPos) -> Unit,
    ) {
        touch(x, y) { _, textPos, _, _, column ->
            when (column) {
                is ImageColumn -> selectionHost?.onImageLongPress(x, y, column.src)
                is TextColumn -> {
                    if (!selectAble) return@touch
                    column.selected = true
                    select(textPos)
                }
                is TextHtmlColumn -> {
                    if (!selectAble) return@touch
                    column.selected = true
                    select(textPos)
                }
            }
        }
    }

    /**
     * 单击
     * @return true:已处理, false:未处理
     */
    @Suppress("UNUSED_ANONYMOUS_PARAMETER")
    fun click(x: Float, y: Float): Boolean {
        val currentTime = System.currentTimeMillis()
        val debounceClick = currentTime - lastClickTime < 300L // 300毫秒防抖和双击
        lastClickTime = currentTime
        doubleClick = if (debounceClick) {
            !doubleClick
        } else {
            false
        }
        var handled = false
        touch(x, y) { _, textPos, textPage, textLine, column ->
            when (column) {
                is ButtonColumn -> {
                    context.toastOnUi("Button Pressed!")
                    handled = true
                }

                is ReviewColumn -> {
                    context.toastOnUi("Button Pressed!")
                    handled = true
                }

                is ImageColumn -> when (AppConfig.clickImgWay) {
                    "1" -> { // 预览图片
                        activity?.showDialogFragment(PhotoDialog(column.src, isBook = true))
                        handled = true
                    }
                    "2" -> { // 兼容处理
                        if (!debounceClick) {
                            if (ReadBook.book?.isOnLineTxt == true) {
                                val click = column.click
                                val src = column.src
                                if (!click.isNullOrBlank()) {
                                    selectionHost?.clickImg(click, src)
                                    handled = true
                                } else {
                                    handled = selectionHost?.oldClickImg(src) == true
                                }
                            }
                        }
                    }
                    "3" -> { // 关闭
                        handled = false
                    }
                    "4" -> { // 双击
                        if (doubleClick) {
                            val click = column.click
                            if (!click.isNullOrBlank()) {
                                selectionHost?.clickImg(click, column.src)
                                handled = true
                            }
                        } else {
                            handled = true
                        }
                    }
                    else -> { // 默认点击
                        if (!debounceClick) {
                            val click = column.click
                            if (!click.isNullOrBlank()) {
                                selectionHost?.clickImg(click, column.src)
                                handled = true
                            }
                        }
                    }
                }
                is TextHtmlColumn -> {
                    column.linkUrl?.let {
                        activity?.startActivity<OpenUrlConfirmActivity> {
                            putExtra("uri", it)
                        }
                        handled = true
                    }
                }
            }
        }
        return handled
    }

    /**
     * 选择文字
     */
    fun selectText(
        x: Float,
        y: Float,
        select: (textPos: TextPos) -> Unit,
    ) {
        touchRough(x, y) { _, textPos, _, _, column ->
            if (column is TextBaseColumn) {
                column.selected = true
                select(textPos)
            }
        }
    }

    /**
     * 开始选择符移动
     */
    fun selectStartMove(x: Float, y: Float) {
        touchRough(x, y) { _, textPos, _, _, _ ->
            if (selectStart.compare(textPos) == 0) {
                return@touchRough
            }
            if (textPos.compare(selectEnd) <= 0) {
                selectStartMoveIndex(textPos)
            } else {
                touchRough(x - 2 * cursorWidth, y) { _, textPos, _, _, _ ->
                    if (textPos.compare(selectEnd) > 0) {
                        reverseStartCursor = true
                        reverseEndCursor = false
                        selectEnd.columnIndex++
                        selectStartMoveIndex(selectEnd)
                        selectEndMoveIndex(textPos)
                    }
                }
            }
        }
    }

    /**
     * 结束选择符移动
     */
    fun selectEndMove(x: Float, y: Float) {
        touchRough(x, y) { _, textPos, _, _, _ ->
            if (textPos.compare(selectEnd) == 0) {
                return@touchRough
            }
            if (textPos.compare(selectStart) >= 0) {
                selectEndMoveIndex(textPos)
            } else {
                touchRough(x + 2 * cursorWidth, y) { _, textPos, _, _, _ ->
                    if (textPos.compare(selectStart) < 0) {
                        reverseEndCursor = true
                        reverseStartCursor = false
                        selectStart.columnIndex--
                        selectEndMoveIndex(selectStart)
                        selectStartMoveIndex(textPos)
                    }
                }
            }
        }
    }

    /**
     * 选择端点被拖到内容区上下边缘外时的跨页选择
     *
     * 翻页模式：端点停在边缘达到 [selectAutoPageDelay] 才翻一页，翻完在新页上接着选；
     * 中途把手指移回内容区或松手即取消，避免手一抖扫过边缘就一下翻好几页。
     * 滚动模式：不整页跳，改为连续自动滚动（微信读书那种手感），内容随手指在边缘的深浅
     * 匀速滑过去，选区在滑动中自然延伸，滑满一页时由 scroll() 内部换页并同步选区。
     *
     * @param x 手指位置（内容视图坐标系）
     * @param y 手指位置（内容视图坐标系）
     * @param dragStartPoint 拖动的是选择起点还是终点
     */
    fun checkSelectAutoPage(x: Float, y: Float, dragStartPoint: Boolean) {
        if (!selectStart.isSelected() && !selectEnd.isSelected()) {
            cancelSelectAutoPage()
            return
        }
        lastSelectTouchX = x
        lastSelectTouchY = y
        lastSelectDragStartPoint = dragStartPoint
        if (state.isScroll) {
            upSelectAutoScroll(y)
            return
        }
        val forward = y >= ChapterProvider.visibleBottom
        val backward = !forward && y <= ChapterProvider.paddingTop
        // 手指没越过内容区上下边缘，取消排队中的翻页
        if (!forward && !backward) {
            cancelSelectAutoPage()
            return
        }
        // 已经按同一方向排队了，等它到点即可
        if (pendingSelectAutoPageForward == forward) return
        cancelSelectAutoPage()
        pendingSelectAutoPageForward = forward
        postDelayed(selectAutoPageRunnable, selectAutoPageDelay)
    }

    /**
     * 取消排队中的跨页选择翻页/自动滚动（手指移回内容区、抬起或取消选择时调用）
     */
    fun cancelSelectAutoPage() {
        stopSelectAutoScroll()
        if (pendingSelectAutoPageForward == null) return
        pendingSelectAutoPageForward = null
        removeCallbacks(selectAutoPageRunnable)
    }

    /**
     * 端点停在边缘够久了，用当前翻页动画翻一页并在新页上继续选择（翻页模式）
     *
     * 翻页交给当前模式的动画（cover/slide/simulation/noAnim 各自的表现），和点按翻页一致；
     * 页窗口位移与选区平移在动画结束时由 ReadView.fillPage 完成，这里只需在动画跑完后
     * 把端点落到新页、把放大镜挪过去，然后继续排队。
     */
    private fun selectAutoPage() {
        if (!selectStart.isSelected() && !selectEnd.isSelected()) return
        val y = lastSelectTouchY
        val forward = y >= ChapterProvider.visibleBottom
        if (!forward && y > ChapterProvider.paddingTop) return
        if (selectAutoPageTurning) {
            // 翻页动画还没跑完，等它结束再处理端点
            if (state.pageDelegate?.isRunning == true) {
                reArmSelectAutoPage(forward, selectAutoPageSettleDelay)
                return
            }
            selectAutoPageTurning = false
            moveSelectEndpointToEdge(y, forward)
            selectionHost?.onSelectAutoPageTurned(lastSelectDragStartPoint)
            reArmSelectAutoPage(forward)
            return
        }
        val relativePos = if (forward) 1 else -1
        val targetPage = relativePage(relativePos)
        // 只在同一章内翻页
        if (targetPage.textChapter !== textPage.textChapter || targetPage.lines.isEmpty()) {
            // 章节还没排版完说明只是目标页还在排版中，等下一轮再试；排完就没有下一页了
            if (!textPage.textChapter.isCompleted) {
                reArmSelectAutoPage(forward)
            }
            return
        }
        val delegate = state.pageDelegate ?: return
        // 上一次动画还没结束就别再启一个（nextPageByAnim 里会 abortAnim，可能多翻一页）
        if (delegate.isRunning) {
            reArmSelectAutoPage(forward, selectAutoPageSettleDelay)
            return
        }
        selectAutoPageTurning = true
        // 动画期间气泡里还是旧页内容，先收起放大镜
        state.onSelectPageTurnStart()
        // 用和点击翻页一样的速度播放当前模式的翻页动画，表现和正常翻页一致
        val speed = state.defaultAnimationSpeed
        if (forward) {
            delegate.nextPageByAnim(speed)
        } else {
            delegate.prevPageByAnim(speed)
        }
        reArmSelectAutoPage(forward, selectAutoPageSettleDelay)
    }

    /**
     * 手指还停在边缘，按同样节奏再排一次跨页选择翻页
     */
    private fun reArmSelectAutoPage(forward: Boolean, delay: Long = selectAutoPageDelay) {
        pendingSelectAutoPageForward = forward
        postDelayed(selectAutoPageRunnable, delay)
    }

    /**
     * 翻页（含翻页动画）导致页窗口位移后，跨页选择的选区两端跟着平移
     */
    fun shiftSelectByPageTurn(direction: PageDirection) {
        if (!selectStart.isSelected() && !selectEnd.isSelected()) return
        when (direction) {
            PageDirection.NEXT -> shiftSelectPage(-1)
            PageDirection.PREV -> shiftSelectPage(1)
            else -> Unit
        }
    }

    /**
     * 端点按手指在边缘的位置落到内容区首/末行
     */
    private fun moveSelectEndpointToEdge(y: Float, forward: Boolean) {
        val selectY = clampSelectY(y, forward)
        if (lastSelectDragStartPoint) {
            selectStartMove(lastSelectTouchX, selectY)
        } else {
            selectEndMove(lastSelectTouchX, selectY)
        }
    }

    /**
     * 端点停在内容区上下边缘外时的连续自动滚动（滚动模式）
     * 越靠外滚得越快、最快约每秒 4 行，手指移回内容区即停
     */
    private fun upSelectAutoScroll(y: Float) {
        val visibleBottom = ChapterProvider.visibleBottom
        val forward: Boolean
        val overshoot: Float
        when {
            y >= visibleBottom -> {
                forward = true
                overshoot = y - visibleBottom
            }

            y <= ChapterProvider.paddingTop -> {
                forward = false
                overshoot = ChapterProvider.paddingTop - y
            }

            else -> {
                stopSelectAutoScroll()
                return
            }
        }
        selectAutoScrollForward = forward
        selectAutoScrollSpeed =
            (selectAutoScrollMinSpeed + overshoot * selectAutoScrollSpeedFactor)
                .coerceAtMost(selectAutoScrollMaxSpeed)
        startSelectAutoScroll()
    }

    private fun startSelectAutoScroll() {
        if (selectAutoScrollRunning) return
        selectAutoScrollRunning = true
        selectAutoScrollOffset = 0f
        selectAutoScrollLastTime = SystemClock.uptimeMillis()
        postOnAnimation(selectAutoScrollRunnable)
    }

    private fun stopSelectAutoScroll() {
        if (!selectAutoScrollRunning) return
        selectAutoScrollRunning = false
        removeCallbacks(selectAutoScrollRunnable)
    }

    /**
     * 连续滚动：每帧按速度滚动一点，端点始终吸附在边缘，内容滑过时选区自然延伸
     */
    private val selectAutoScrollRunnable = object : Runnable {
        override fun run() {
            if (!selectAutoScrollRunning) return
            val now = SystemClock.uptimeMillis()
            val dt = (now - selectAutoScrollLastTime).coerceAtMost(64L)
            selectAutoScrollLastTime = now
            selectAutoScrollOffset += selectAutoScrollSpeed * dt / 1000f
            val delta = selectAutoScrollOffset.toInt()
            if (delta > 0) {
                selectAutoScrollOffset -= delta
                // 向下滚动时 pageOffset 变小，跨页由 scroll() 内部换页并平移选区
                scroll(if (selectAutoScrollForward) -delta else delta)
                moveSelectEndpointToEdge(lastSelectTouchY, selectAutoScrollForward)
            }
            postOnAnimation(this)
        }
    }

    /**
     * 选择端点的锚点（本视图坐标）
     * x 取选区边界、y 取端点所在行的中线，和手柄落点一致；
     * 放大镜按这个点取景，气泡里看到的选中状态才能和实际选区严格对上（不能按手指落点取景）
     *
     * @param textPos 端点位置
     * @param startPoint 是否选择起点
     */
    fun getSelectEndpointAnchor(textPos: TextPos, startPoint: Boolean): PointF {
        val page = relativePage(textPos.relativePagePos)
        val line = page.getLine(textPos.lineIndex)
        val column = line.getColumn(textPos.columnIndex)
        val x = if (startPoint) {
            if (textPos.columnIndex < line.columns.size) column.start else column.end
        } else {
            if (textPos.columnIndex > -1) column.end else column.start
        }
        val offset = relativeOffset(textPos.relativePagePos)
        return PointF(x, (line.lineTop + line.lineBottom) / 2f + offset)
    }

    /**
     * 页窗口整体位移后同步选区两端的位置，让锚点仍指向原来那段文字
     * @param offset 选区相对位置需要叠加的位移（翻到下一页为 -1，翻到上一页为 1）
     */
    private fun shiftSelectPage(offset: Int) {
        if (offset == 0) return
        if (selectStart.isSelected()) {
            selectStart.relativePagePos += offset
        }
        if (selectEnd.isSelected()) {
            selectEnd.relativePagePos += offset
        }
        state.onSelectPageShift(offset)
        upSelectChars()
    }

    /**
     * 手指落在内容区外时，把坐标夹回新页的首行/末行，保证端点能解析到文字
     */
    private fun clampSelectY(y: Float, forward: Boolean): Float {
        if (textPage.lineSize == 0) return y
        return if (forward) {
            val lastLineBottom = pageOffset + textPage.getLine(textPage.lineSize - 1).lineBottom
            min(y, min(lastLineBottom, ChapterProvider.visibleBottom.toFloat()) - 1f)
        } else {
            val firstLineTop = pageOffset + textPage.getLine(0).lineTop
            max(y, max(firstLineTop, ChapterProvider.paddingTop.toFloat()) + 1f)
        }
    }

    /**
     * 触碰位置信息
     * @param touched 回调
     */
    private fun touch(
        x: Float,
        y: Float,
        touched: (
            relativeOffset: Float,
            textPos: TextPos,
            textPage: TextPage,
            textLine: TextLine,
            column: BaseColumn,
        ) -> Unit,
    ) {
        if (!visibleRect.contains(x, y)) return
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                // 滚动翻页
                if (!state.isScroll) return
                if (relativeOffset >= ChapterProvider.visibleHeight) return
            }
            val textPage = relativePage(relativePos)
            for ((lineIndex, textLine) in textPage.lines.withIndex()) {
                if (textLine.isTouch(x, y, relativeOffset)) {
                    for ((charIndex, textColumn) in textLine.columns.withIndex()) {
                        if (textColumn.isTouch(x)) {
                            touched.invoke(
                                relativeOffset,
                                TextPos(relativePos, lineIndex, charIndex),
                                textPage,
                                textLine,
                                textColumn,
                            )
                            return
                        }
                    }
                    return
                }
            }
        }
    }

    /**
     * 触碰位置信息
     * 文本选择专用
     *
     * 手指落在行间空隙或内容区上下边缘之外时，就近吸附到 y 上方最近的一行，
     * 保证拖动选择端点时手柄始终跟着手指走（跨页选择顶到边缘也不会丢失端点）。
     * @param touched 回调
     */
    private fun touchRough(
        x: Float,
        y: Float,
        touched: (
            relativeOffset: Float,
            textPos: TextPos,
            textPage: TextPage,
            textLine: TextLine,
            column: BaseColumn,
        ) -> Unit,
    ) {
        var relativeOffset: Float
        // y 上方最近的一行，未命中任何行时用它兜底
        var fallbackPos = -1
        var fallbackLineIndex = -1
        var fallbackOffset = 0f
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                // 滚动翻页
                if (!state.isScroll) break
                if (relativeOffset >= ChapterProvider.visibleHeight) break
            }
            val textPage = relativePage(relativePos)
            for (lineIndex in textPage.lines.indices) {
                val textLine = textPage.getLine(lineIndex)
                if (textLine.isTouchY(y, relativeOffset)) {
                    touchRoughOnLine(
                        x,
                        relativePos,
                        relativeOffset,
                        textPage,
                        lineIndex,
                        textLine,
                        touched,
                    )
                    return
                }
                if (textLine.lineTop + relativeOffset <= y) {
                    fallbackPos = relativePos
                    fallbackLineIndex = lineIndex
                    fallbackOffset = relativeOffset
                }
            }
        }
        if (fallbackPos < 0) return
        val fallbackPage = relativePage(fallbackPos)
        touchRoughOnLine(
            x,
            fallbackPos,
            fallbackOffset,
            fallbackPage,
            fallbackLineIndex,
            fallbackPage.getLine(fallbackLineIndex),
            touched,
        )
    }

    /**
     * 解析行内触摸到的列并回调
     */
    private fun touchRoughOnLine(
        x: Float,
        relativePos: Int,
        relativeOffset: Float,
        textPage: TextPage,
        lineIndex: Int,
        textLine: TextLine,
        touched: (
            relativeOffset: Float,
            textPos: TextPos,
            textPage: TextPage,
            textLine: TextLine,
            column: BaseColumn,
        ) -> Unit,
    ) {
        if (textPage.doublePage) {
            val halfWidth = width / 2
            if (textLine.isLeftLine && x > halfWidth) {
                return
            }
            if (!textLine.isLeftLine && x < halfWidth) {
                return
            }
        }
        val columns = textLine.columns
        if (columns.isEmpty()) return
        for (charIndex in columns.indices) {
            val textColumn = columns[charIndex]
            if (textColumn.isTouch(x)) {
                touched.invoke(
                    relativeOffset,
                    TextPos(relativePos, lineIndex, charIndex),
                    textPage,
                    textLine,
                    textColumn,
                )
                return
            }
        }
        val isLast = columns.first().start < x
        val charIndex = if (isLast) columns.lastIndex + 1 else -1
        val textColumn = if (isLast) columns.last() else columns.first()
        touched.invoke(
            relativeOffset,
            TextPos(relativePos, lineIndex, charIndex),
            textPage,
            textLine,
            textColumn,
        )
    }

    fun getCurVisiblePage(): TextPage {
        val visiblePage = TextPage()
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                // 滚动翻页
                if (!state.isScroll) break
                if (relativeOffset >= ChapterProvider.visibleHeight) break
            }
            val textPage = relativePage(relativePos)
            val lines = textPage.lines
            for (i in lines.indices) {
                val textLine = lines[i]
                if (textLine.isVisible(relativeOffset)) {
                    val visibleLine = textLine.copy().apply {
                        lineTop += relativeOffset
                        lineBottom += relativeOffset
                    }
                    visiblePage.addLine(visibleLine)
                }
            }
        }
        return visiblePage
    }

    fun getReadAloudPos(): Pair<Int, TextLine>? {
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                // 滚动翻页
                if (!state.isScroll) break
                if (relativeOffset >= ChapterProvider.visibleHeight) break
            }
            val textPage = relativePage(relativePos)
            val lines = textPage.lines
            for (i in lines.indices) {
                val textLine = lines[i]
                if (textLine.isVisible(relativeOffset)) {
                    val visibleLine = textLine.copy().apply {
                        lineTop += relativeOffset
                        lineBottom += relativeOffset
                    }
                    return textPage.chapterIndex to visibleLine
                }
            }
        }
        return null
    }

    /**
     * 选择开始文字
     */
    fun selectStartMoveIndex(
        relativePagePos: Int,
        lineIndex: Int,
        charIndex: Int,
    ) {
        selectStart.relativePagePos = relativePagePos
        selectStart.lineIndex = lineIndex
        selectStart.columnIndex = max(0, charIndex)
        val textLine = relativePage(relativePagePos).getLine(lineIndex)
        val textColumn = textLine.getColumn(charIndex)
        upSelectedStart(
            if (charIndex < textLine.columns.size) textColumn.start else textColumn.end,
            textLine.lineBottom + relativeOffset(relativePagePos),
            textLine.lineTop + relativeOffset(relativePagePos),
        )
        upSelectChars()
    }

    fun selectStartMoveIndex(textPos: TextPos) = textPos.run {
        selectStartMoveIndex(relativePagePos, lineIndex, columnIndex)
    }

    /**
     * 选择结束文字
     */
    fun selectEndMoveIndex(
        relativePage: Int,
        lineIndex: Int,
        charIndex: Int,
    ) {
        selectEnd.relativePagePos = relativePage
        selectEnd.lineIndex = lineIndex
        val textLine = relativePage(relativePage).getLine(lineIndex)
        selectEnd.columnIndex = min(charIndex, textLine.columns.lastIndex)
        val textColumn = textLine.getColumn(charIndex)
        upSelectedEnd(
            if (charIndex > -1) textColumn.end else textColumn.start,
            textLine.lineBottom + relativeOffset(relativePage),
            textLine.lineTop + relativeOffset(relativePage),
        )
        upSelectChars()
    }

    fun selectEndMoveIndex(textPos: TextPos) = textPos.run {
        selectEndMoveIndex(relativePagePos, lineIndex, columnIndex)
    }

    private fun upSelectChars() {
        if (!selectStart.isSelected() && !selectEnd.isSelected()) {
            return
        }
        val last = if (state.isScroll) 2 else 0
        // 提到三重循环外：这一处原本每次循环都过一次外壳引用求值，而循环体遍历的是
        // 页窗口内的全部文本列（跨页选择时 last=2，即 3 个页窗口），
        // 单次调用可达 1500~2400 次、ACTION_MOVE 按帧触发，是纯浪费。
        // 循环内不再改这个值，一次读取与逐次读取语义等价。
        val selectingSearchResult = selectionHost?.isSelectingSearchResult == true
        val textPos = TextPos(0, 0, 0)
        for (relativePos in 0..last) {
            textPos.relativePagePos = relativePos
            val textPage = relativePage(relativePos)
            for ((lineIndex, textLine) in textPage.lines.withIndex()) {
                textPos.lineIndex = lineIndex
                for ((charIndex, column) in textLine.columns.withIndex()) {
                    textPos.columnIndex = charIndex
                    if (column is TextBaseColumn) {
                        val compareStart = textPos.compare(selectStart)
                        val compareEnd = textPos.compare(selectEnd)
                        column.selected = compareStart >= 0 && compareEnd <= 0
                        column.isSearchResult = column.selected && selectingSearchResult
                        column.isCurrentSearchResult = column.isSearchResult
                        if (column.isSearchResult) {
                            textPage.searchResult.add(column)
                        }
                    }
                }
            }
        }
        postInvalidate()
    }

    private fun upSelectedStart(x: Float, y: Float, top: Float) {
        val pv = parentView
        selectionHost?.upSelectedStart(
            x + pv.imgBgPaddingStart,
            y + pv.headerHeight,
            top + pv.headerHeight,
        )
    }

    private fun upSelectedEnd(x: Float, y: Float, top: Float) {
        val pv = parentView
        selectionHost?.upSelectedEnd(
            x + pv.imgBgPaddingStart,
            y + pv.headerHeight,
            top + pv.headerHeight,
        )
    }

    fun resetReverseCursor() {
        reverseStartCursor = false
        reverseEndCursor = false
    }

    fun cancelSelect(clearSearchResult: Boolean = false) {
        val windowEnd = if (state.isScroll) 2 else 0
        // 跨页选择时选区两端可能落在当前页窗口之外，按选区范围清理，避免旧页残留选中态
        val from = if (selectStart.isSelected()) min(selectStart.relativePagePos, 0) else 0
        val to = if (selectEnd.isSelected()) max(selectEnd.relativePagePos, windowEnd) else windowEnd
        for (relativePos in from..to) {
            val textPage = relativePage(relativePos)
            textPage.lines.forEach { textLine ->
                textLine.columns.forEach {
                    if (it is TextBaseColumn) {
                        it.selected = false
                        if (clearSearchResult) {
                            it.isSearchResult = false
                            it.isCurrentSearchResult = false
                            textPage.searchResult.remove(it)
                        }
                    }
                }
            }
        }
        selectStart.reset()
        selectEnd.reset()
        cancelSelectAutoPage()
        postInvalidate()
        selectionHost?.onCancelSelect()
    }

    fun getSelectedText(): String {
        val textPos = TextPos(0, 0, 0)
        val builder = StringBuilder()
        for (relativePos in selectStart.relativePagePos..selectEnd.relativePagePos) {
            val textPage = relativePage(relativePos)
            textPos.relativePagePos = relativePos
            textPage.lines.forEachIndexed { lineIndex, textLine ->
                textPos.lineIndex = lineIndex
                textLine.columns.forEachIndexed { charIndex, column ->
                    textPos.columnIndex = charIndex
                    val compareStart = textPos.compare(selectStart)
                    val compareEnd = textPos.compare(selectEnd)
                    if (column is TextBaseColumn) {
                        when {
                            compareStart == -1 -> if (
                                selectStart.columnIndex == textLine.columns.size &&
                                charIndex == textLine.columns.lastIndex
                            ) {
                                builder.append("\n")
                            }

                            compareEnd == 1 -> if (selectEnd.columnIndex == -1 && charIndex == 0) {
                                builder.append("\n")
                            }

                            compareStart >= 0 && compareEnd <= 0 -> {
                                builder.append(column.charData)
                                if (
                                    textLine.isParagraphEnd &&
                                    charIndex == textLine.columns.lastIndex &&
                                    compareEnd != 0
                                ) {
                                    builder.append("\n")
                                }
                            }
                        }
                    }
                }
            }
        }
        return builder.toString()
    }

    fun createBookmark(): Bookmark? {
        val page = relativePage(selectStart.relativePagePos)
        page.getTextChapter().let { chapter ->
            ReadBook.book?.let { book ->
                return book.createBookMark().apply {
                    chapterIndex = page.chapterIndex
                    chapterPos = chapter.getReadLength(page.index) +
                        page.getPosByLineColumn(selectStart.lineIndex, selectStart.columnIndex)
                    chapterName = chapter.title
                    bookText = getSelectedText()
                }
            }
        }
        return null
    }

    /**
     * 相对当前页的绘制偏移
     * 支持章节内任意相对页（跨页选择时锚点会落在当前页窗口之外）
     */
    private fun relativeOffset(relativePos: Int): Float = when {
        relativePos == 0 -> pageOffset.toFloat()
        relativePos > 0 -> {
            var offset = pageOffset.toFloat()
            for (pos in 0 until relativePos) {
                offset += relativePage(pos).height
            }
            offset
        }

        else -> {
            var offset = pageOffset.toFloat()
            for (pos in -1 downTo relativePos) {
                offset -= relativePage(pos).height
            }
            offset
        }
    }

    /**
     * 获取相对当前页的页面
     * 0/1/2 走页工厂（含跨章兜底），更远的相对页直接取本章对应的页，
     * 取不到时给空页，避免跨页选择时越界崩溃
     */
    fun relativePage(relativePos: Int): TextPage = when (relativePos) {
        0 -> textPage
        1 -> pageFactory.nextPage
        2 -> pageFactory.nextPlusPage
        -1 -> pageFactory.prevPage
        else -> textPage.getTextChapter().getPage(textPage.index + relativePos) ?: emptyPage
    }

    fun setAutoPager(autoPager: AutoPager?) {
        this.autoPager = autoPager
    }

    fun setIsScroll(value: Boolean) {
        isScroll = value
    }

    override fun canScrollVertically(direction: Int): Boolean = state.isScroll && pageFactory.hasNext()

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                longScreenshot = true
                scrollY = 0
            }

            MotionEvent.ACTION_UP -> {
                longScreenshot = false
                scrollY = 0
            }
        }
        return state.onLongScreenshotTouchEvent(event)
    }

    companion object {
        private const val TAG = "ContentTextView"

        private val renderThread by lazy {
            Executors.newSingleThreadExecutor {
                Thread(it, "TextPageRender")
            }
        }
        private val cursorWidth = 24.dpToPx()

        /** 跨页选择时端点停在内容区边缘多久后翻页（毫秒） */
        private const val selectAutoPageDelay = 800L

        /** 翻页动画进行中的轮询间隔（毫秒），动画一结束就落到新页 */
        private const val selectAutoPageSettleDelay = 60L

        /** 滚动模式跨页选择的自动滚动速度：基础速度 + 越出边缘的深度系数，上限（px/秒） */
        private const val selectAutoScrollMinSpeed = 160f
        private const val selectAutoScrollSpeedFactor = 4f
        private const val selectAutoScrollMaxSpeed = 700f

        /** 相对页越界时的只读占位空页 */
        private val emptyPage = TextPage()
    }

    /**
     * 外壳交互能力。数据源是宿主 Activity，由它在 `onActivityCreated` 经
     * [ReadView.attachSelectionHost] 级联注入（见 [selectionHost]）。
     *
     * 这里只放**真外壳意图**：要么要读 Activity 私有状态（如 [onSelectAutoPageTurned]
     * 读 `cursorLeft`/`cursorRight` 算放大镜锚点），要么要驱动 Activity 的视图/弹窗。
     * 引擎自身的状态走 [RenderState]，直接上层视图的测量结果走 [PageView]，两者都不在此。
     *
     * **新增成员前必读**：[selectionHost] 的字段可空形态依赖「该成员不可能在
     * attach 之前被调用」这一可达性结论（依据见
     * `docs/decisions/ADR-0004-content-text-view-callback-deferral.md` §7）。
     * 新增成员必须重跑那张可达性表确认，否则不能沿用可空形态。
     */
    interface SelectionHost {
        /**
         * 当前是否处于「选中搜索结果」状态。
         *
         * 保持 `var`：写点在 Activity（搜索结果跳转时翻转），本引擎只在 [upSelectChars]
         * 里读一次。引擎是它的**消费者**而非**生产者**，故它属于外壳而非 [RenderState]。
         */
        var isSelectingSearchResult: Boolean

        /**
         * 选择起点端点移动后，把外壳的起点手柄挪到新位置。
         * @param x 已加上上层视图 [PageView.imgBgPaddingStart] 的横坐标
         * @param y 已加上上层视图 [PageView.headerHeight] 的纵坐标
         * @param top 手柄所在行的顶部，用于把放大镜对准所指的文字
         */
        fun upSelectedStart(x: Float, y: Float, top: Float)

        /** 选择终点端点移动后，把外壳的终点手柄挪到新位置。参数含义同 [upSelectedStart] */
        fun upSelectedEnd(x: Float, y: Float, top: Float)

        /**
         * 跨页选择自动翻页后端点落到新页
         * @param dragStartPoint 拖动的是选择起点还是终点
         */
        fun onSelectAutoPageTurned(dragStartPoint: Boolean)

        /** 长按命中图片列，弹图片操作菜单 */
        fun onImageLongPress(x: Float, y: Float, src: String)

        /** 取消选择：收起手柄与菜单 */
        fun onCancelSelect()

        /** 旧式 url 形式的图片点击，返回 true 表示已处理 */
        fun oldClickImg(src: String): Boolean

        /** 带 click 属性的图片点击，由外壳起协程跑 JS 打开 */
        fun clickImg(click: String, src: String)
    }

    /**
     * 引擎内部状态。数据源是更上层的 [ReadView]，由它在 `init` 尾部同步级联注入
     * （见 [ReadView.attachRenderStateToPages]），不经过 Activity。
     *
     * 成员全部非空：Activity 侧的注入点（`onActivityCreated`）晚于全部 inflate，
     * 引擎侧状态**没有等 Activity 来填的可能**，只能取构造期的 [ReadView]。
     * 字段 [renderState] 可空只是因为注入晚于本视图构造，不代表成员可空。
     */
    interface RenderState {
        val pageFactory: TextPageFactory
        val pageDelegate: PageDelegate?
        val isScroll: Boolean

        /**
         * 点击翻页的动画速度（毫秒），跨页选择翻页时用同样的速度。
         * 命名与 [ReadView.defaultAnimationSpeed] 对齐，不另造别名属性。
         */
        val defaultAnimationSpeed: Int

        /**
         * 页窗口位移（跨页选择翻页）后同步选择锚点。
         * [ReadView] 侧的实现是 `shiftSelectAnchor` 的对外命名，不是跨层转发。
         */
        fun onSelectPageShift(offset: Int)

        /** 跨页选择开始翻页：翻页动画期间先收起放大镜 */
        fun onSelectPageTurnStart()

        /**
         * 长截图期间的触摸事件，交回 [ReadView] 的触摸处理。
         *
         * 这是重入路径但不是递归：调用目标是 [ReadView.onTouchEvent]，与改写前
         * 「ContentTextView → Activity → ReadView」完全相同，故行为不变。
         */
        fun onLongScreenshotTouchEvent(event: MotionEvent): Boolean
    }
}
