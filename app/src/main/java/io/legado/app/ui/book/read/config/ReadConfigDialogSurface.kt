@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.read.config
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api

import io.legado.app.ui.theme.appRadius
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.ui.book.read.menu.readMenuColorScheme
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.setLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding

/**
 * 阅读页配置弹窗的统一窗口设置。
 *
 * 弹窗是独立窗口，Compose 的 `fillMaxSize` 只能吃满窗口、决定不了窗口本身多大；
 * 这里统一给窗口尺寸与对齐。面板自己画底色与圆角，所以**窗口背景与根 `ComposeView`
 * 的底色都要透明**：基类在 `onViewCreated` 里给根 view 铺过一层不透明主题底，
 * 只清窗口不管根 view，圆角外就会留下四个方块。
 * 墨水屏渲染由 [io.legado.app.base.BaseDialogFragment] 负责。
 *
 * 两种形态：
 * - 默认贴底满宽（[Gravity.BOTTOM]），适合窄内容的底部条；
 * - [centered] 时居中 + 左右留白（[Gravity.CENTER]），适合「信息」这类内容多的配置弹窗，
 *   视觉上是对话框而不是下拉抽屉；墨水屏边框也走基类的 CENTER 分支
 *   （`bg_eink_border_dialog` 四周描边，而不是贴底的那条上边线）。
 *
 * @param heightFraction 窗口高度占屏比；贴底形态会被 clamp 到
 *   `AppDimens.PANEL_MAX_HEIGHT_FRACTION`(80% 屏高)，这里写的只是期望值。
 *   内容超出一屏、需要翻页的长表单写 0.8f；内容能一屏显示完的紧凑面板保持自己的小值
 *   （0.35~0.55），上限不会把它们撑高，`ScrollArea` 是统一骨架、不代表内容一定超屏
 * @param dimBehind 是否压暗正文；贴着正文的底部条传 false
 * @param centered 是否用居中对话框形态（四角圆角 + 左右留白）；居中形态不是抽屉，不受上限约束
 * @param widthFraction [centered] 时的窗口宽度占屏比，剩余部分即左右留白
 * @param allowFullHeight 必须整屏时传 true（点击区域设置要盖住整页分区），跳过 80% 上限
 */
internal fun DialogFragment.setupReadConfigWindow(
    heightFraction: Float = AppDimens.PANEL_MAX_HEIGHT_FRACTION,
    dimBehind: Boolean = true,
    centered: Boolean = false,
    widthFraction: Float = 0.92f,
    allowFullHeight: Boolean = false,
) {
    dialog?.window?.run {
        setBackgroundDrawableResource(R.color.transparent)
        decorView.setPadding(0, 0, 0, 0)
        val attr = attributes
        attr.gravity = if (centered) Gravity.CENTER else Gravity.BOTTOM
        if (!dimBehind) {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attr.dimAmount = 0f
        }
        attributes = attr
    }
    // 面板自己画底色与圆角，根 ComposeView 上那层不透明的主题底色必须清掉：
    // `BaseDialogFragment.onViewCreated` 会 `view.setBackgroundColor(ThemeStore.backgroundColor())`，
    // 不清的话圆角外会露出同窗口大小的方块（居中形态四个角都露，贴底形态露上面两角）。
    // 墨水屏另行给 `view` 设 `bg_eink_border_*` 描边 drawable，不能清。
    if (!AppConfig.isEInkMode) {
        view?.setBackgroundColor(Color.TRANSPARENT)
    }
    // 贴底抽屉统一最高 80% 屏高；窗口定到这个高度后，面板在窗口底部按内容收缩，
    // 内容超高时由面板内滚动承担。居中形态与整屏功能页不受此限。
    val effectiveHeightFraction = if (allowFullHeight || centered) {
        heightFraction
    } else {
        heightFraction.coerceAtMost(AppDimens.PANEL_MAX_HEIGHT_FRACTION)
    }
    if (centered) {
        setLayout(widthFraction, effectiveHeightFraction)
    } else {
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, effectiveHeightFraction)
    }
}

/**
 * 阅读页配置弹窗的统一面板骨架。
 *
 * 外壳是面板（圆角 + 底色 + 1dp 描边），标题用原生顶栏，内容由调用方给。
 * **不再套对话框 / 底部面板 / `Dialog`**——Fragment 本身已经是弹窗窗口，再开一层
 * 会出现双遮罩。基类外层固定主题色，这里按阅读菜单口径再包一层 [LegadoTheme]，
 * 把槽位换成 `bottomBackground` 派生的一套，与 `ReadStylePanel` / 朗读面板同色。
 *
 * [centered] 时四角都圆，与 [setupReadConfigWindow] 的居中窗口配套；贴底形态只圆上两角。
 * [onBack] 非空表示当前停在子面板：导航图标换成返回箭头、点击回上一页，
 * 关闭仍由 [onDismiss] 独占，避免「X 有时是关闭、有时是返回」的语义摇摆。
 *
 * [panelAlpha] 让**独立弹窗面板**透出正文（点击区域设置要看着书页分区，故 `dimBehind = false`
 * + 半透明配套）。底色从 `MaterialTheme.colorScheme.surfaceContainerHigh` 派生而非写死 `Color`，仍跟随阅读菜单取色；默认
 * 1f 保持实底，阅读菜单底栏的「实底」口径不因此改变。只有面板本身半透明，
 * 窗口与根视图的透明由 [setupReadConfigWindow] 负责，别在这里叠透明度。
 *
 * 内容区不自带滚动：`ScrollArea` 或 LazyColumn 由调用方按需放进 [content]，
 * 别在这里叠一层全高滚动再去接无限高列表。
 */
@Composable
internal fun ReadConfigDialogSurface(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    centered: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    panelAlpha: Float = 1f,
    // 描边宽度：默认 1.dp 保持其它阅读配置弹窗观感；传 0.dp 走 M3 原生无描边面板
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val bg = remember(context) { context.bottomBackground }
    val textColor = remember(context, bg) {
        context.getPrimaryTextColor(ColorUtils.isColorLight(bg))
    }
    val menuScheme = readMenuColorScheme(bgColor = bg, textColor = textColor)
    LegadoTheme(colorScheme = menuScheme) {

        val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
        val containerColor = if (panelAlpha < 1f) {
            baseColor.copy(alpha = baseColor.alpha * panelAlpha.coerceIn(0f, 1f))
        } else {
            baseColor
        }
                Surface(
            modifier = modifier.fillMaxSize(),
            color = containerColor,
            // M3 原生 shapes：随主题圆角档位联动，等价于旧的 RoundedCornerShape(appRadius())
            shape = if (centered) {
                MaterialTheme.shapes.large
            } else {
                RoundedCornerShape(
                    topStart = appRadius(),
                    topEnd = appRadius(),
                )
            },
            border = if (borderWidth > 0.dp) {
                BorderStroke(borderWidth, MaterialTheme.colorScheme.outlineVariant)
            } else {
                null
            },
        ) {
            Column(modifier = Modifier.padding(PaddingValues(0.dp))) {

                            TopAppBar(
                                    title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                                    navigationIcon = {
                                                IconButton(onClick = onBack ?: onDismiss) {
                                                    Icon(imageVector = if (onBack != null) {
                                                            Icons.Outlined.ChevronLeft
                                                        } else {
                                                            Icons.Outlined.Close
                                                        }, contentDescription = stringResource(
                                                            if (onBack != null) R.string.back else R.string.close,
                                                        ))
                                                }
                                            },
                                    actions = { actions?.invoke() },
                                )
                            content()
                            bottomBar?.invoke(this)

            }
        }
    }
}
