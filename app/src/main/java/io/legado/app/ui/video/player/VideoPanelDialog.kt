package io.legado.app.ui.video.player

import android.content.Context
import androidx.activity.ComponentDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme

/**
 * 播放器右侧面板（选集 / 倍速共用一个实现）。
 *
 * 面板是**纯文字浮层**：没有底板、没有卡片、没有分割线，只有一列右对齐的文字压在画面上，
 * 所以它不套面板之类的容器——那些组件自带描边与底色，
 * 在视频画面上会显出一块生硬的矩形。选中项靠「主题色原色 + 加粗」和其余项区分，
 * 未选中项把主题色压到 75% 亮度：既保留强调色，又不会在明亮画面上抢住视线。
 *
 * 外壳用 `ComponentDialog`（普通 `Dialog` 的窗口不带 `ViewTreeLifecycleOwner`，`ComposeView`
 * 附着即崩）：调用点（[VideoPlayer]）都是先构造再 `show()`，选集与倍速只是同一份
 * 列表内容换一份数据，因此合并成一个泛型类，不再为「选集」「倍速」各维护一个 View 弹窗。
 *
 * @param widthFraction 面板宽度占屏幕宽度的比例：选集 0.45（标题长）、倍速 0.30（"1.5X" 这类短文本）
 * @param usableHeight 播放器实测高度（px）；传 0 时退化为屏幕高度
 * @param selectedIndex 当前项下标，-1 表示不标注任何项
 * @param title 列表项文案
 * @param onPick 点击某一项后回调（先关面板再回调，与旧实现的先后顺序一致）
 * @param onDismissed 面板关窗后回调，调用方用它复位「正在切换」标记
 */
class VideoPanelDialog<T>(
    context: Context,
    private val widthFraction: Float,
    private val usableHeight: Int,
    private val items: List<T>,
    private val selectedIndex: Int,
    private val title: (T) -> String,
    private val onPick: (Int) -> Unit,
    private val onDismissed: () -> Unit,
) : ComponentDialog(context, R.style.dialog_style) {

    private val contentView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            LegadoTheme {
                VideoPanelList(
                    items = items,
                    title = title,
                    selectedIndex = selectedIndex,
                    onPick = { index ->
                        dismiss()
                        onPick(index)
                    },
                )
            }
        }
    }

    init {
        // 面板自己什么都不画底色，窗口也必须透明，否则整块面板会浮一层主题底
        window?.setBackgroundDrawableResource(R.color.transparent)
        setContentView(contentView)
    }

    /**
     * 窗口参数必须在 show() 之后再次应用：`Dialog.show()` 内部会按 decor 重新下发
     * LayoutParams，把构造时设好的贴顶 / layoutInScreen 覆盖回去——这就是旧实现里
     * 「贴顶不生效、顶部始终空一条状态栏」的原因。
     */
    override fun onStart() {
        super.onStart()
        val metrics = context.resources.displayMetrics
        applyVideoPanelWindow(
            (metrics.widthPixels * widthFraction).toInt(),
            if (usableHeight > 0) usableHeight else metrics.heightPixels,
        )
    }

    override fun onStop() {
        onDismissed()
        super.onStop()
    }
}

@Composable
private fun <T> VideoPanelList(
    items: List<T>,
    title: (T) -> String,
    selectedIndex: Int,
    onPick: (Int) -> Unit,
) {
    val fonts = LocalAppFonts.current
    val selectedColor: Color = MaterialTheme.colorScheme.primary
    val normalColor: Color = selectedColor.dim(0.75f)
    val listState = rememberLazyListState(
        // 打开时把当前项顶到第一行，与旧实现的 setSelectionFromTop(index, 0) 等价
        initialFirstVisibleItemIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
    )
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        // 旧实现是 ListView 左右各 12dp 外边距 + 列表项内边距，这里合成一层
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
    ) {
        itemsIndexed(items) { index, item ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clickable { onPick(index) }
                    .padding(start = 12.dp, end = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = title(item),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        // 播放器浮层自己的字号：排版标度里最近的是 14/16，这里保持原样的 15sp，
                        // 45% 宽的面板里长标题才不会被截得看不出是哪一集
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontFamily = fonts.body,
                        textAlign = TextAlign.End,
                        color = if (selected) selectedColor else normalColor,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

/**
 * 按比例压暗：保留色相、不动 alpha。
 *
 * 用 alpha 压暗会让视频画面从文字里透出来，明亮帧上几乎看不清；降低 RGB 则始终是不透明文字。
 */
private fun Color.dim(factor: Float): Color = copy(
    red = red * factor,
    green = green * factor,
    blue = blue * factor,
)
