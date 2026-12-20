package io.legado.app.ui.widget.dialog

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.AppDrawablePainter
import io.legado.app.utils.setLayout
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close

/**
 * 图片查看弹窗。
 *
 * 取图优先级仍是「内存缓存 → 书籍本地缓存文件 → 按书源来源取头的网络请求」三级，
 * 只是显示层换成 Compose：Drawable 交给 [AppDrawablePainter]，双指缩放与拖拽直接用
 * Compose 手势 + `graphicsLayer`，双击复位。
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
    var scale by remember(src) { mutableFloatStateOf(1f) }
    var offset by remember(src) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        offset = Offset.Zero
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, MaxScale)
                    offset = if (scale <= 1f) Offset.Zero else offset + pan
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val shown = drawable
        if (shown == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            Image(
                painter = remember(shown) { AppDrawablePainter(shown) },
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(AppSpacing.md),
        ) {
            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
        }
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

private const val MaxScale = 8f
