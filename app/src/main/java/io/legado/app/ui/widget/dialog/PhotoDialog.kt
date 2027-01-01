package io.legado.app.ui.widget.dialog

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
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
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import kotlin.coroutines.resume

/**
 * 图片查看弹窗。
 *
 * 取图优先级仍是「内存缓存 → 书籍本地缓存文件 → 按书源来源取头的网络请求」三级，
 * 显示层用 Telephoto 的 [ZoomableImage]：图片在屏幕居中按 [ContentScale.Fit] 显示，
 * 背景是深色半透明遮罩；关闭只走系统返回（屏幕左右边缘向内滑触发返回）和返回键，
 * 不再放关闭按钮。单指左右滑动图片不会触发关闭：未放大时图片不动，放大后只做平移。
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
        // 深色遮罩完全由 Compose 侧绘制；返回键与系统左右边缘返回手势
        // 都沿用 DialogFragment 默认的「可取消」行为关闭弹窗。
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

@Composable
private fun PhotoContent(
    src: String,
    sourceOrigin: String?,
    isBook: Boolean,
) {
    val context = LocalContext.current
    val drawable by produceState<Drawable?>(initialValue = null, src, sourceOrigin, isBook) {
        value = loadPhoto(context, src, sourceOrigin, isBook)
    }
    val zoomableState = rememberZoomableState()
    val imageState = rememberZoomableImageState(zoomableState)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PhotoBackdrop),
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
                modifier = Modifier.fillMaxSize(),
                state = imageState,
                contentScale = ContentScale.Fit,
            )
        }
    }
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
