package io.legado.app.ui.widget.dialog

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.book.BookHelp
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.model.BookCover
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.ui.widget.components.AppDrawablePainter
import io.legado.app.ui.widget.components.AppLoadingIndicator
import io.legado.app.utils.setLayout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import me.saket.telephoto.zoomable.EnabledZoomGestures
import me.saket.telephoto.zoomable.ZoomableImage
import me.saket.telephoto.zoomable.ZoomableImageSource
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * 图片查看弹窗。
 *
 * 取图优先级仍是「内存缓存 → 书籍本地缓存文件 → 按书源来源取头的网络请求」三级，
 * 显示层用 Telephoto 的 [ZoomableImage]：图片在屏幕居中按 [ContentScale.Fit] 显示，
 * 背景是深色半透明遮罩；关闭方式为左右滑动图片或系统返回键，不再放关闭按钮。
 *
 * 窗口本身退成透明（[clearWindowBackdrop] + 关掉系统 dim + 铺到系统栏区域），
 * 遮罩由 Compose 侧绘制，可透出下层界面。
 */
class PhotoDialog() : BaseComposeDialogFragment() {

    constructor(src: String, sourceOrigin: String? = null, isBook: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString(ARG_SRC, src)
            putString(ARG_ORIGIN, sourceOrigin)
            putBoolean(ARG_IS_BOOK, isBook)
        }
    }

    override fun onStart() {
        super.onStart()
        // 窗口与根视图透明、关掉系统 dim，并让内容铺满状态栏/导航栏区域：
        // 深色遮罩完全由 Compose 侧绘制；返回键关闭沿用 DialogFragment 默认的「可取消」行为。
        clearWindowBackdrop()
        dialog?.window?.let { window ->
            window.setDimAmount(0f)
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    @Composable
    override fun ComposeDialogContent() {
        val args = arguments
        val src = args?.getString(ARG_SRC) ?: return
        PhotoContent(
            src = src,
            sourceOrigin = args.getString(ARG_ORIGIN),
            isBook = args.getBoolean(ARG_IS_BOOK),
            onDismiss = { dismissAllowingStateLoss() },
        )
    }

    companion object {
        private const val ARG_SRC = "src"
        private const val ARG_ORIGIN = "sourceOrigin"
        private const val ARG_IS_BOOK = "isBook"
    }
}

/** 深色遮罩底色：半透明黑，透出下层界面。 */
private val PhotoBackdrop = Color.Black.copy(alpha = 0.88f)

/** 左右滑动关闭的位移阈值：屏幕宽度的四分之一。 */
private const val SwipeDismissWidthFraction = 0.25f

@Composable
private fun PhotoContent(
    src: String,
    sourceOrigin: String?,
    isBook: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val drawable by produceState<Drawable?>(initialValue = null, src, sourceOrigin, isBook) {
        value = loadPhoto(context, src, sourceOrigin, isBook)
    }
    var swipeX by remember(src) { mutableFloatStateOf(0f) }
    val zoomableState = rememberZoomableState()
    val imageState = rememberZoomableImageState(zoomableState)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PhotoBackdrop)
            .pointerInput(Unit) {
                swipeToDismiss(
                    isZoomedIn = { zoomableState.isZoomedIn() },
                    onSwipe = { swipeX = it },
                    onSwipeCancelled = { swipeX = 0f },
                    onDismiss = { currentOnDismiss() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val shown = drawable
        if (shown == null) {
            AppLoadingIndicator(color = Color.White)
        } else {
            val painter = remember(shown) { AppDrawablePainter(shown) }
            val imageSource = remember(painter) { PainterZoomableImageSource(painter) }
            ZoomableImage(
                image = imageSource,
                contentDescription = null,
                gestures = EnabledZoomGestures(zoom = true, pan = true),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = swipeX },
                state = imageState,
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/**
 * 大图左右滑动关闭。
 *
 * 只在图片未放大时跟踪单指水平位移并让图片跟随手指；位移超过屏宽四分之一即关闭，否则回弹。
 * 第二指加入（捏合缩放）或图片已放大时立即让位给 Telephoto 的缩放手势；本次不消费指针变化，
 * 避免打断随后开始的捏合。
 */
private suspend fun PointerInputScope.swipeToDismiss(
    isZoomedIn: () -> Boolean,
    onSwipe: (Float) -> Unit,
    onSwipeCancelled: () -> Unit,
    onDismiss: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // 已放大时单指拖动用于平移图片，不参与滑动关闭
        if (isZoomedIn()) return@awaitEachGesture
        var totalDx = 0f
        var pastSlop = false
        var cancelled = false
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } > 1) {
                // 第二指加入：让位给捏合缩放
                cancelled = true
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            totalDx += change.position.x - change.previousPosition.x
            if (!pastSlop && abs(totalDx) > viewConfiguration.touchSlop) {
                pastSlop = true
            }
            if (pastSlop) onSwipe(totalDx)
        }
        val width = this@swipeToDismiss.size.width
        if (!cancelled && pastSlop && width > 0 && !isZoomedIn() &&
            abs(totalDx) > width * SwipeDismissWidthFraction
        ) {
            onDismiss()
        } else {
            onSwipeCancelled()
        }
    }
}

/** 当前是否处于放大状态（用户缩放倍数大于 1）。 */
private fun ZoomableState.isZoomedIn(): Boolean {
    val transformation = contentTransformation
    return transformation.isSpecified && transformation.scaleMetadata.userZoom > 1.01f
}

/**
 * 把现成的 [Painter] 包成 Telephoto 的 [ZoomableImageSource]。
 *
 * 大图仍走现有三级取图链路加载成 Drawable，再交给 [AppDrawablePainter] 绘制；
 * 不启用 Telephoto 自带的 Glide / Coil 集成（其 Glide 集成按 Glide 4 编译，本项目是 Glide 5）。
 */
private class PainterZoomableImageSource(
    private val painter: Painter,
) : ZoomableImageSource {

    @Composable
    override fun resolve(canvasSize: Flow<Size>): ZoomableImageSource.ResolveResult {
        return ZoomableImageSource.ResolveResult(
            delegate = ZoomableImageSource.PainterDelegate(painter),
        )
    }
}

private suspend fun loadPhoto(
    context: Context,
    src: String,
    sourceOrigin: String?,
    isBook: Boolean,
): Drawable? = suspendCancellableCoroutine { cont ->
    ImageProvider.get(src)?.let { bitmap ->
        cont.resume(BitmapDrawable(context.resources, bitmap))
        return@suspendCancellableCoroutine
    }

    val metrics = context.resources.displayMetrics
    val file = if (isBook) {
        ReadBook.book?.let { book -> BookHelp.getImage(book, src) }
    } else {
        null
    }
    val request = if (file?.exists() == true) {
        ImageLoader.load(context, file)
            .error(R.drawable.image_loading_error)
            .dontTransform()
            .downsample(DownsampleStrategy.NONE)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
    } else {
        val builder = ImageLoader.load(context, src).apply {
            sourceOrigin?.let { origin ->
                apply(RequestOptions().set(OkHttpModelLoader.sourceOriginOption, origin))
            }
        }
        val withError = if (isBook) {
            builder.error(BookCover.defaultDrawable)
        } else {
            builder.error(R.drawable.image_loading_error)
        }
        withError
            .dontTransform()
            .downsample(DownsampleStrategy.NONE)
    }

    val target = object : CustomTarget<Drawable>(metrics.widthPixels, metrics.heightPixels) {
        override fun onResourceReady(resource: Drawable, transition: Transition<in Drawable>?) {
            (resource as? android.graphics.drawable.Animatable)?.start()
            if (cont.isActive) cont.resume(resource)
        }

        override fun onLoadCleared(placeholder: Drawable?) = Unit

        override fun onLoadFailed(errorDrawable: Drawable?) {
            if (cont.isActive) cont.resume(errorDrawable)
        }
    }
    request.into(target)
}
