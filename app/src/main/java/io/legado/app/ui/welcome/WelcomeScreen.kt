package io.legado.app.ui.welcome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.legado.app.R
import io.legado.app.ui.theme.AppMotion
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook

/**
 * 启动页内容层。
 *
 * ## 视觉结构
 *
 * 一条 2dp 的主色强调条 → 主标题 → 副标题，构成「强调线 + 展示字 + overline」
 * 三级节奏；书本线稿与底部署名各自成段，靠弹性留白而不是固定偏移拉开距离。
 *
 * 取色只用语义槽位，不再像旧实现（`activity_welcome.xml` 的三个 `AccentTextView`）那样
 * 让三块文字全部吃 `primary`：
 * - 主标题 M3 角色色 onBackground，中性前景，字重降一档到 SemiBold；
 * - 副标题与署名 M3 角色色 onSurfaceVariant；
 * - 主色只留给那 24×2dp 的强调条，全页唯一一处彩色。
 *
 * ## 与壁纸的关系
 *
 * 壁纸由宿主的 `decorView.background` 承载，本层透明。真正的「自定义欢迎图」不会走到这里：
 * 宿主解码成功后直接不渲染本层（见 `WelcomeActivity.customWelcomeShown`），因为那种图通常
 * 已经自带题名与版式，再叠标题只会互相打架。所以本层只应付通用壁纸——它同样可能是一张照片，
 * 单靠前景色无法保证对比度，于是文字统一垫一层「与主题底色同色的柔光」（[welcomeHalo]）：
 * 纯色底时柔光与背景同色、视觉上不存在；照片底时它把字从杂乱细节里托出来。
 * 因此这里无条件加，不做「有无壁纸」的分支。
 *
 * ## 字号
 *
 * 基准取 [MaterialTheme.typography.displaySmall]（36sp），按屏宽线性放大并夹在 1.0~1.35 倍——平板上不至于
 * 显得空，手机上也不会因为屏窄而压字。不写裸字号。
 */
@Composable
fun WelcomeScreen(
    showText: Boolean,
    showIcon: Boolean,
) {
    val fonts = LocalAppFonts.current
    val halo = welcomeHalo()
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    // 强调条从左侧展开，是全页第一帧出现的元素，用来「翻开」这一屏
    val ruleProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(
            durationMillis = RevealDuration,
            easing = AppMotion.enterEasing,
        ),
        label = "welcomeRule",
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 展示字号随屏宽放大：360dp 为 1 倍基准，最宽放到 1.35 倍
        val titleScale = (maxWidth.value / 360f).coerceIn(1f, 1.35f)
        val titleStyle = MaterialTheme.typography.displaySmall.copy(
            fontFamily = fonts.heading,
            fontWeight = FontWeight.SemiBold,
            fontSize = MaterialTheme.typography.displaySmall.fontSize * titleScale,
            lineHeight = MaterialTheme.typography.displaySmall.lineHeight * titleScale,
            letterSpacing = 0.05.em,
            color = MaterialTheme.colorScheme.onSurface,
            shadow = halo,
        )
        val subtitleStyle = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = fonts.body,
            letterSpacing = 0.22.em,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            shadow = halo,
        )

        Column(
            // 底部署名要给手势条留出空间；状态栏由顶部大留白覆盖，不必单独避让
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(1f))

            if (showText) {
                Box(
                    modifier = Modifier
                        .width(AccentRuleWidth)
                        .height(2.dp)
                        .graphicsLayer {
                            scaleX = ruleProgress
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp)),
                )
                Spacer(modifier = Modifier.height(AppSpacing.xl))
                Text(
                    text = Title,
                    style = titleStyle,
                    modifier = Modifier.reveal(entered, RevealDelayTitle, riseDp = 12f),
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                Text(
                    text = SubTitle,
                    style = subtitleStyle,
                    modifier = Modifier.reveal(entered, RevealDelaySubtitle, riseDp = 10f),
                )
            }

            if (showIcon) {
                Spacer(modifier = Modifier.height(if (showText) AppSpacing.xxxl else 0.dp))
                // Lucide 线稿，跟着次要文字色走；旧 PNG 是写死的蓝色，与任意主题都对不上
                // 无障碍：同时显示文字时图标只是装饰（文案本身会被播报），留 null 避免重复；
                // 只显图标时整页没有任何文字语义，得由它承担播报
                Icon(
                    imageVector = Icons.Outlined.MenuBook,
                    contentDescription = if (showText) null else stringResource(R.string.welcome),
                    modifier = Modifier.reveal(
                        visible = entered,
                        delayMillis = RevealDelayGlyph,
                        riseDp = 8f,
                        scaleFrom = 0.92f,
                    ).size(GlyphSize),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 只有图标时给等权留白，让图标正好落在视觉中心
            Spacer(modifier = Modifier.weight(if (showText) 0.85f else 1f))

            if (showText) {
                Signature(halo = halo, entered = entered)
            }
            Spacer(modifier = Modifier.height(AppSpacing.xxxl))
        }
    }
}

/**
 * 底部署名：两侧发丝线夹住的宽字距标语。
 *
 * 发丝线用 M3 角色色 outlineVariant，与正文同一条中性色阶，
 * 不额外调透明度——分割线本就是这个槽位。
 */
@Composable
private fun Signature(
    halo: Shadow,
    entered: Boolean,
) {
    val fonts = LocalAppFonts.current
    val style = MaterialTheme.typography.bodySmall.copy(
        fontFamily = fonts.body,
        letterSpacing = 0.32.em,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        shadow = halo,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.reveal(entered, RevealDelaySignature, riseDp = 6f),
    ) {
        Hairline(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Text(text = Slogan, style = style)
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Hairline(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 1dp 发丝线，长度走 24dp（[AppSpacing.xxl]），与强调条同宽 */
@Composable
private fun Hairline(color: Color) {
    Box(
        modifier = Modifier
            .width(AppSpacing.xxl)
            .height(1.dp)
            .background(color),
    )
}

/**
 * 文字柔光：与主题底色同色的模糊投影。
 *
 * 纯色底上与背景同色，不可见；照片底上形成一圈主题色晕，把字托出杂乱细节。
 * 模糊半径按 dp 折算，不写死像素，否则不同密度下清晰度不一致。
 */
@Composable
private fun welcomeHalo(): Shadow {
    val density = LocalDensity.current
    val haloColor = MaterialTheme.colorScheme.background
    return remember(haloColor, density) {
        Shadow(
            color = haloColor.copy(alpha = HaloAlpha),
            offset = Offset.Zero,
            blurRadius = with(density) { HaloBlur.toPx() },
        )
    }
}

/**
 * 入场：淡入 + 上移 + 可选缩放，按 [delayMillis] 错开形成逐级落位。
 *
 * 总时长压在 400ms 以内——启动页默认只停留 500ms（`welcomeShowTime`），
 * 再长就会被跳转直接截断。系统关闭动画时 Compose 会把时长缩到 0，无需额外分支。
 */
@Composable
private fun Modifier.reveal(
    visible: Boolean,
    delayMillis: Int,
    riseDp: Float,
    scaleFrom: Float = 1f,
): Modifier {
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = RevealDuration,
            delayMillis = delayMillis,
            easing = AppMotion.enterEasing,
        ),
        label = "welcomeReveal",
    )
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * riseDp.dp.toPx()
        if (scaleFrom != 1f) {
            val scale = scaleFrom + (1f - scaleFrom) * progress
            scaleX = scale
            scaleY = scale
        }
    }
}

/** 强调条长度：与底部署名发丝线同宽，全页两条横线同一个尺寸 */
private val AccentRuleWidth = AppSpacing.xxl

/** 书本线稿尺寸：展示图形不在 [io.legado.app.ui.theme.AppIcons] 的 16/20/24 三档内 */
private val GlyphSize = 56.dp

private val HaloBlur = 8.dp
private const val HaloAlpha = 0.65f

private const val RevealDuration = 190
private const val RevealDelayTitle = 60
private const val RevealDelaySubtitle = 110
private const val RevealDelayGlyph = 160
private const val RevealDelaySignature = 220

private const val Title = "阅读"
private const val SubTitle = "享受美好时光"
private const val Slogan = "品读万千故事"
