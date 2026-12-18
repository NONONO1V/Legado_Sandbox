package io.legado.app.ui.association

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.help.source.SourceVerificationHelp
import io.legado.app.model.ImageProvider
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.components.AppDrawablePainter
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width

private const val DialogWidthRatio = 0.9f
private val DialogMaxWidth = 480.dp
private val VerificationImageHeight = 100.dp

/**
 * 图片验证码（Compose）。
 *
 * 结果仍保存在内存中：`"${sourceOrigin}_verificationResult"` →
 * [SourceVerificationHelp.setResult] / [SourceVerificationHelp.checkResult]，
 * 后者在 [onDestroy] 里唤醒等待中的源验证线程（用户不填直接关窗也写空结果）。
 *
 * 图片加载沿用 [PhotoDialog] 的 Compose 口径：`produceState` + `CustomTarget` 把
 * Glide 的 Bitmap 转成 Drawable，同时 `ImageProvider.put` 一份副本，点图放大时
 * [PhotoDialog] 才能优先读内存缓存而不重新请求验证码。`sourceOriginOption`、
 * 禁用磁盘/内存缓存、错误占位图三项都保留。
 * Toolbar 的勾号菜单与 `menu/verification_code.xml` 换成底部 标准操作按钮，
 * 「禁用源 / 删除源」与跳转确认弹窗共用 [SourceManageMenu]。
 */
class VerificationCodeDialog() : BaseComposeDialogFragment() {

    constructor(
        imageUrl: String,
        sourceOrigin: String? = null,
        sourceName: String? = null,
        sourceType: Int,
    ) : this() {
        arguments = Bundle().apply {
            putString("imageUrl", imageUrl)
            putString("sourceOrigin", sourceOrigin)
            putString("sourceName", sourceName)
            putInt("sourceType", sourceType)
        }
    }

    private val viewModel by viewModels<VerificationCodeViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { viewModel.initData(it) }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    override fun onDestroy() {
        // 与 submit() 用同一个 key：即使 sourceOrigin 为空也要写空结果并唤醒等待线程，
        // 否则源验证线程会一直 park 下去（旧版这里是 `sourceOrigin!!`，异常路径直接崩）。
        SourceVerificationHelp.checkResult(arguments?.getString("sourceOrigin").orEmpty())
        super.onDestroy()
        activity?.finish()
    }

    @Composable
    override fun ComposeDialogContent() {
        val context = LocalContext.current
        val args = arguments ?: return
        val imageUrl = args.getString("imageUrl") ?: return
        val sourceOrigin = args.getString("sourceOrigin")
        var code by rememberSaveable { mutableStateOf("") }
        val dismiss = { dismissAllowingStateLoss() }

        val drawable by produceState<Drawable?>(null, imageUrl, sourceOrigin) {
            value = loadVerificationImage(context, imageUrl, sourceOrigin)
        }

        fun submit() {
            SourceVerificationHelp.setResult(sourceOrigin.orEmpty(), code)
            dismiss()
        }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.input_verification_code),
            subtitle = viewModel.sourceName.takeIf { it.isNotBlank() },
            titleActions = {
                SourceManageMenu(
                    sourceName = this@VerificationCodeDialog.viewModel.sourceName,
                    onDisable = { this@VerificationCodeDialog.viewModel.disableSource(dismiss) },
                    onDelete = { this@VerificationCodeDialog.viewModel.deleteSource(dismiss) },
                )
            },
            buttons = {
                                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = { submit() }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(VerificationImageHeight)
                    .clickable {
                        this@VerificationCodeDialog.showDialogFragment(
                            PhotoDialog(imageUrl, sourceOrigin),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val shown = drawable
                if (shown == null) {
                    CircularProgressIndicator()
                } else {
                    Image(
                        painter = remember(shown) { AppDrawablePainter(shown) },
                        contentDescription = stringResource(R.string.verification_code),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
            OutlinedTextField(value = code, onValueChange = { code = it }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }), placeholder = { Text(text = stringResource(R.string.verification_code)) })
        }
    }
}

/**
 * 加载验证码图片并把副本交给 [PhotoDialog]。
 *
 * 与旧版 `RequestListener` + `into(ImageView)` 等价：仍按书源来源取请求头、
 * 不落磁盘缓存、不读内存缓存，失败时显示 `image_loading_error`。
 */
@SuppressLint("CheckResult")
private suspend fun loadVerificationImage(
    context: Context,
    url: String,
    sourceOrigin: String?,
): Drawable? = suspendCancellableCoroutine { cont ->
    ImageProvider.remove(url)
    val request = ImageLoader.loadBitmap(context, url).apply {
        sourceOrigin?.let { origin ->
            apply(RequestOptions().set(OkHttpModelLoader.sourceOriginOption, origin))
        }
    }
        .error(R.drawable.image_loading_error)
        .diskCacheStrategy(DiskCacheStrategy.NONE)
        .skipMemoryCache(true)

    val target = object : CustomTarget<Bitmap>() {
        override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
            val config = resource.config ?: Bitmap.Config.ARGB_8888
            ImageProvider.put(url, resource.copy(config, true))
            if (cont.isActive) cont.resume(BitmapDrawable(context.resources, resource))
        }

        override fun onLoadCleared(placeholder: Drawable?) = Unit

        override fun onLoadFailed(errorDrawable: Drawable?) {
            if (cont.isActive) {
                cont.resume(
                    errorDrawable
                        ?: ContextCompat.getDrawable(context, R.drawable.image_loading_error),
                )
            }
        }
    }
    request.into(target)
}
