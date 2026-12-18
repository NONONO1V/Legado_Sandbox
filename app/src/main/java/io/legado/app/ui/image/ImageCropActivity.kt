package io.legado.app.ui.image

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.widget.ImageCropOverlayView
import io.legado.app.ui.widget.image.PhotoView
import io.legado.app.utils.ImageProcessUtils
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.setNavigationBarColorAuto
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * 图片裁剪 Activity。
 *
 * 第 46 批：宿主换 [BaseComposeActivity]，底栏动作与提示文案迁到 [ImageCropScreen]。
 * [PhotoView]（缩放 / 平移）与 [ImageCropOverlayView]（裁剪框 / 九宫格）是自绘 View，
 * 两者靠 `FrameLayout.LayoutParams` 联动，没有 Compose 等价物，按「长命 View 用稳定容器
 * 字段 + `AndroidView(factory = { container })`」保留在 [cropRoot] 里；位图解码、矩阵
 * 运算与 JPEG 写盘仍在宿主。裁剪结果通过 Intent 返回文件路径。
 */
class ImageCropActivity : BaseComposeActivity() {

    companion object {
        const val EXTRA_URI = "uri"
        const val EXTRA_ASPECT_WIDTH = "aspectWidth"
        const val EXTRA_ASPECT_HEIGHT = "aspectHeight"
        const val EXTRA_DIR_NAME = "dirName"
        const val EXTRA_PREFIX = "prefix"
        const val EXTRA_TARGET_WIDTH = "targetWidth"
        const val EXTRA_OUTPUT_PATH = "outputPath"
        const val EXTRA_RESULT_PATH = "resultPath"

        private val MATCH_PARENT = FrameLayout.LayoutParams.MATCH_PARENT
    }

    private val uiState = MutableStateFlow(ImageCropUiState())

    /** 稳定容器：一次创建，组合重建时不重新 inflate，也不丢缩放状态。 */
    private lateinit var cropRoot: FrameLayout
    private lateinit var photoView: PhotoView
    private lateinit var cropOverlay: ImageCropOverlayView

    private var sourceBitmap: Bitmap? = null
    private var aspectWidth = 1
    private var aspectHeight = 1
    private var dirName = "images"
    private var prefix = "crop"
    private var targetWidth = 1600
    private var outputPath: String? = null

    private val cropActions = ImageCropActions(
        onCancel = { finish() },
        onConfirm = { saveCrop() },
    )

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        aspectWidth = intent.getIntExtra(EXTRA_ASPECT_WIDTH, 1).coerceAtLeast(1)
        aspectHeight = intent.getIntExtra(EXTRA_ASPECT_HEIGHT, 1).coerceAtLeast(1)
        dirName = intent.getStringExtra(EXTRA_DIR_NAME).orEmpty().ifBlank { "images" }
        prefix = intent.getStringExtra(EXTRA_PREFIX).orEmpty().ifBlank { "crop" }
        targetWidth = intent.getIntExtra(EXTRA_TARGET_WIDTH, 1600).coerceAtLeast(128)
        outputPath = intent.getStringExtra(EXTRA_OUTPUT_PATH)

        cropRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(17, 17, 17))
        }
        photoView = PhotoView(this).apply {
            setBackgroundColor(Color.rgb(17, 17, 17))
            setScaleType(ImageView.ScaleType.CENTER_INSIDE)
            setMaxScale(6f)
        }
        cropOverlay = ImageCropOverlayView(this)
        cropRoot.addView(photoView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cropRoot.addView(cropOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        cropOverlay.setAspect(aspectWidth, aspectHeight)
        cropOverlay.post { updatePhotoViewport() }
        // 深色画布要压过 Compose 根的主题系统栏配色，延后一帧覆盖宿主的设置
        window.decorView.post {
            setLightStatusBar(false)
            setNavigationBarColorAuto(Color.BLACK)
        }
        loadImage()
    }

    @Composable
    override fun ComposeContent() {
        val state by uiState.collectAsStateWithLifecycle()
        ImageCropScreen(
            state = state,
            actions = cropActions,
            cropRoot = cropRoot,
        )
    }

    override fun onDestroy() {
        sourceBitmap?.recycle()
        sourceBitmap = null
        super.onDestroy()
    }

    private fun loadImage() {
        val uri = intent.getStringExtra(EXTRA_URI)?.let { it.toUri() }
        if (uri == null) {
            toastOnUi(getString(R.string.image_crop_failed, getString(R.string.error_image_url_empty)))
            finish()
            return
        }
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                kotlin.runCatching {
                    decodeBitmapFromStableFile(uri)
                }.onFailure {
                    it.printOnDebug()
                }.getOrNull()
            }
            if (bitmap == null) {
                toastOnUi(getString(R.string.image_crop_failed, getString(R.string.error_decode_bitmap)))
                finish()
                return@launch
            }
            sourceBitmap = bitmap
            photoView.setImageBitmap(bitmap)
            photoView.post { updatePhotoViewport() }
        }
    }

    private suspend fun decodeBitmapFromStableFile(uri: Uri): Bitmap? {
        val tempDir = File(cacheDir, "image_crop_source").apply { mkdirs() }
        val tempFile = File.createTempFile("source_", ".img", tempDir)
        try {
            copyImageSourceToFile(uri, tempFile)
            if (!tempFile.exists() || tempFile.length() <= 0L) return null
            val metrics = resources.displayMetrics
            val expectHeight = (targetWidth * aspectHeight.toFloat() / aspectWidth)
                .roundToInt()
                .coerceAtLeast(128)
            val decodeWidth = maxOf(metrics.widthPixels, targetWidth).coerceAtLeast(128)
            val decodeHeight = maxOf(metrics.heightPixels, expectHeight).coerceAtLeast(128)
            // minSdk 已高于 P，不再保留 SDK_INT 分支；ImageDecoder 失败时仍走 BitmapFactory 降级
            decodeBitmapWithImageDecoder(tempFile, decodeWidth, decodeHeight)?.let {
                return it
            }
            val options = decodeBounds(tempFile)
            if (options.outWidth <= 0 || options.outHeight <= 0) return null
            val sampleSize = ImageProcessUtils.calculateSampleSize(
                options.outWidth,
                options.outHeight,
                decodeWidth,
                decodeHeight,
            )
            return decodeBitmapWithBitmapFactory(tempFile, sampleSize)
        } finally {
            tempFile.delete()
        }
    }

    private fun copyImageSourceToFile(uri: Uri, target: File) {
        contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Open input stream failed")
    }

    private fun decodeBounds(file: File): BitmapFactory.Options {
        return BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            file.inputStream().use {
                BitmapFactory.decodeStream(it, null, this)
            }
        }
    }

    private fun decodeBitmapWithImageDecoder(
        file: File,
        targetDecodeWidth: Int,
        targetDecodeHeight: Int,
    ): Bitmap? {
        return kotlin.runCatching {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val sampleSize = ImageProcessUtils.calculateSampleSize(
                    info.size.width,
                    info.size.height,
                    targetDecodeWidth,
                    targetDecodeHeight,
                )
                val width = (info.size.width / sampleSize).coerceAtLeast(1)
                val height = (info.size.height / sampleSize).coerceAtLeast(1)
                decoder.setTargetSize(width, height)
            }
        }.getOrNull()
    }

    private fun decodeBitmapWithBitmapFactory(file: File, sampleSize: Int): Bitmap? {
        return file.inputStream().use {
            BitmapFactory.decodeStream(
                it,
                null,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }
    }

    /** 裁剪框尺寸决定图片 View 的宽高与偏移，这一步必须落在真实的 FrameLayout 上。 */
    private fun updatePhotoViewport() {
        val cropRect = cropOverlay.getCropRect()
        if (cropRect.isEmpty) return
        val layoutParams = (photoView.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(
                cropRect.width().roundToInt(),
                cropRect.height().roundToInt(),
            )
        layoutParams.width = cropRect.width().roundToInt()
        layoutParams.height = cropRect.height().roundToInt()
        layoutParams.leftMargin = cropRect.left.roundToInt()
        layoutParams.topMargin = cropRect.top.roundToInt()
        photoView.layoutParams = layoutParams
        photoView.scaleType = ImageView.ScaleType.CENTER_INSIDE
        photoView.post {
            photoView.fitInsideRect(
                RectF(
                    0f,
                    0f,
                    photoView.width.toFloat(),
                    photoView.height.toFloat(),
                ),
            )
        }
    }

    private fun saveCrop() {
        val bitmap = sourceBitmap ?: return
        val cropRect = RectF(0f, 0f, photoView.width.toFloat(), photoView.height.toFloat())
        val matrix = photoView.getDisplayMatrixCopy()
        uiState.update { it.copy(saving = true) }
        lifecycleScope.launch {
            val resultPath = withContext(Dispatchers.IO) {
                kotlin.runCatching {
                    val cropped = cropVisibleBitmap(bitmap, cropRect, matrix)
                        ?: return@runCatching null
                    try {
                        ImageProcessUtils.saveBitmapToFile(
                            context = this@ImageCropActivity,
                            bitmap = cropped,
                            aspectWidth = aspectWidth,
                            aspectHeight = aspectHeight,
                            dirName = dirName,
                            prefix = prefix,
                            targetWidth = targetWidth,
                            outputPath = outputPath,
                        )
                    } finally {
                        cropped.recycle()
                    }
                }.onFailure {
                    it.printOnDebug()
                }.getOrNull()
            }
            if (resultPath.isNullOrBlank()) {
                uiState.update { it.copy(saving = false) }
                toastOnUi(getString(R.string.image_crop_failed, getString(R.string.error_decode_bitmap)))
                return@launch
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RESULT_PATH, resultPath as String?))
            finish()
        }
    }

    private fun cropVisibleBitmap(source: Bitmap, cropRect: RectF, matrix: Matrix): Bitmap? {
        if (cropRect.isEmpty) return null
        val cropWidth = cropRect.width().roundToInt().coerceAtLeast(1)
        val cropHeight = cropRect.height().roundToInt().coerceAtLeast(1)
        // KTX 两参重载默认 ARGB_8888，与旧版 Bitmap.createBitmap 的 config 一致
        val output = createBitmap(cropWidth, cropHeight)
        val canvas = Canvas(output)
        canvas.drawColor(Color.TRANSPARENT)
        val drawMatrix = Matrix(matrix).apply {
            postTranslate(-cropRect.left, -cropRect.top)
        }
        canvas.drawBitmap(source, drawMatrix, null)
        return output
    }
}
