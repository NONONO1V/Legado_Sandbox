package io.legado.app.ui.widget.image

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import io.legado.app.constant.AppPattern
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.config.AppConfig
import io.legado.app.help.glide.HtmlCoverRenderer
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.lib.theme.EInkRender
import io.legado.app.model.BookCover
import android.view.ViewOutlineProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 封面图片视图
 *
 * 支持多种封面来源：
 * - 网络图片（通过URL加载）
 * - 默认封面（全局设置）
 * - HTML模板生成封面（自定义HTML代码）
 * - Glide 默认封面（无封面时的兜底方案）
 */
@Suppress("unused")
class CoverImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatImageView(context, attrs) {
    init {
        applyEInkColorFilter()
    }
    companion object {
        /**
         * 清除HTML封面缓存
         *
         * 在模板内容变更、切换选中模板、启用/禁用HTML封面时调用，
         * 确保书架上的封面能及时刷新
         */
        fun clearHtmlCoverCache() {
            HtmlCoverRenderer.clearCache()
        }

        /**
         * 清除所有封面缓存
         */
        fun clearAllCache() {
            HtmlCoverRenderer.clearCache()
        }
    }
    private var currentJob: Job? = null
    var bitmapPath: String? = null
        private set

    override fun setLayoutParams(params: ViewGroup.LayoutParams?) {
        if (params != null) {
            val width = params.width
            if (width >= 0) {
                params.height = width * 4 / 3
            } else {
                params.height = ViewGroup.LayoutParams.WRAP_CONTENT
            }
        }
        super.setLayoutParams(params)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val measuredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val measuredHeight = measuredWidth * 4 / 3
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyEInkColorFilter()
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, w, h, 12f)
            }
        }
        clipToOutline = true
    }

    fun setHeight(height: Int) {
        val width = height * 3 / 4
        minimumWidth = width
    }

    /**
     * 墨水屏渲染：封面位图灰阶。
     *
     * 主链路是窗口内容根的整层合成（[EInkRender.applyRootLayer]），这里是**零成本的兜底**：
     * `ImageView.colorFilter` 只是绘制时的 Paint 过滤，不额外开离屏图层，且能覆盖根层够不到的
     * 弹层（如自绘的 PopupWindow）。跟着 init / 尺寸变化 / 每次 [load] 一起刷新，保证条目复用与开关切换（会重建界面）后都不残留旧滤镜。
     */
    private fun applyEInkColorFilter() {
        colorFilter = EInkRender.androidFilterOrNull()
    }

    fun load(
        searchBook: SearchBook,
        loadOnlyWifi: Boolean = false,
        fragment: Fragment? = null,
        lifecycle: Lifecycle? = null,
        overrideWidth: Int = 0,
        overrideHeight: Int = 0,
    ) {
        val galleryIdentity = listOf(
            searchBook.bookUrl,
            searchBook.origin,
            searchBook.name,
            searchBook.author,
        ).joinToString("|")
        load(searchBook.coverUrl, searchBook.name, searchBook.author, loadOnlyWifi, searchBook.origin, fragment, lifecycle, galleryIdentity = galleryIdentity, overrideWidth = overrideWidth, overrideHeight = overrideHeight)
    }

    fun load(
        book: Book,
        loadOnlyWifi: Boolean = false,
        fragment: Fragment? = null,
        lifecycle: Lifecycle? = null,
        overrideWidth: Int = 0,
        overrideHeight: Int = 0,
        onLoadFinish: (() -> Unit)? = null,
    ) {
        load(
            book.getDisplayCover(), book.name, book.author,
            loadOnlyWifi, book.origin, fragment, lifecycle,
            galleryIdentity = book.bookUrl,
            overrideWidth = overrideWidth,
            overrideHeight = overrideHeight,
            onLoadFinish = onLoadFinish,
        )
    }

    /**
     * 方案A：支持 [BookShelfDisplay] 轻量数据类的封面加载重载。
     *
     * 与 [load]（Book 版本）功能一致，但直接从 [BookShelfDisplay] 获取字段，
     * 无需转换为完整 [Book] 对象。
     */
    fun load(
        display: io.legado.app.data.dao.BookShelfDisplay,
        loadOnlyWifi: Boolean = false,
        fragment: Fragment? = null,
        lifecycle: Lifecycle? = null,
        overrideWidth: Int = 0,
        overrideHeight: Int = 0,
        onLoadFinish: (() -> Unit)? = null,
    ) {
        load(
            display.getDisplayCover(), display.name, display.author,
            loadOnlyWifi, display.origin, fragment, lifecycle,
            galleryIdentity = display.bookUrl,
            overrideWidth = overrideWidth,
            overrideHeight = overrideHeight,
            onLoadFinish = onLoadFinish,
        )
    }

    /**
     * 书架分组（文件夹）封面加载重载。
     *
     * 以分组 id 作为封面图集的取图身份，使文件夹封面与书籍封面一致，
     * 按封面模式（随机/顺序/混合）从图集中取图；未启用图集时回退到分组自定义封面。
     */
    fun load(group: BookGroup) {
        load(
            path = group.cover,
            galleryIdentity = "bookGroup:${group.groupId}",
        )
    }

    fun load(
        path: String? = null,
        name: String? = null,
        author: String? = null,
        loadOnlyWifi: Boolean = false,
        sourceOrigin: String? = null,
        fragment: Fragment? = null,
        lifecycle: Lifecycle? = null,
        galleryIdentity: String? = null,
        overrideWidth: Int = 0,
        overrideHeight: Int = 0,
        onLoadFinish: (() -> Unit)? = null,
    ) {
        applyEInkColorFilter()
        val currentAuthor = author?.replace(AppPattern.bdRegex, "")?.trim()
        val currentName = name?.replace(AppPattern.bdRegex, "")?.trim()
        val galleryDefaultCover = BookCover.getGalleryDefaultCover(
            galleryIdentity ?: listOfNotNull(sourceOrigin, path, name, author).joinToString("|"),
            path,
        )
        val actualPath = galleryDefaultCover ?: path
        this.bitmapPath = actualPath

        // 检查是否启用HTML封面生成（由封面配置页的开关控制）
        if (galleryDefaultCover == null && currentName != null && HtmlCoverRenderer.isApplicable(currentName)) {
            loadHtmlCover(currentName, currentAuthor, onLoadFinish)
            return
        }

        if (AppConfig.useDefaultCover && galleryDefaultCover == null) {
            ImageLoader.load(context, BookCover.defaultDrawable)
                .centerCrop()
                .into(this)
        } else {
            var options = RequestOptions().set(OkHttpModelLoader.loadOnlyWifiOption, loadOnlyWifi)
            if (sourceOrigin != null) {
                options = options.set(OkHttpModelLoader.sourceOriginOption, sourceOrigin)
            }
            var builder = if (fragment != null && lifecycle != null) {
                ImageLoader.load(fragment, lifecycle, actualPath)
            } else {
                ImageLoader.load(context, actualPath)
            }
            builder = builder.apply(options)
                .placeholder(BookCover.defaultDrawable)
                .error(BookCover.defaultDrawable)
            if (onLoadFinish != null) {
                builder = builder.addListener(object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable?>,
                        isFirstResource: Boolean,
                    ): Boolean {
                        onLoadFinish.invoke()
                        return false
                    }

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable?>?,
                        dataSource: DataSource,
                        isFirstResource: Boolean,
                    ): Boolean {
                        onLoadFinish.invoke()
                        return false
                    }
                })
            }
            if (overrideWidth > 0 && overrideHeight > 0 && !AppConfig.loadCoverHighQuality) {
                builder.override(overrideWidth, overrideHeight)
            }
            builder.centerCrop()
            builder
                .into(this)
        }
    }

    /**
     * 加载 HTML 模板封面。
     *
     * 渲染与缓存都委托给 [HtmlCoverRenderer]（固定 600x900 渲染，与控件实际像素尺寸无关），
     * 这里只负责把结果贴到控件上；渲染失败回退默认封面。
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun loadHtmlCover(bookName: String, author: String?, onLoadFinish: (() -> Unit)?) {
        currentJob?.cancel()
        currentJob = CoroutineScope(Dispatchers.Main).launch {
            try {
                val bitmap = HtmlCoverRenderer.load(bookName, author)
                setImageDrawable(bitmap?.toDrawable(resources) ?: BookCover.defaultDrawable)
                onLoadFinish?.invoke()
            } catch (_: CancellationException) {
                // Job 被取消，不执行回调
            } catch (e: Exception) {
                e.printStackTrace()
                setImageDrawable(BookCover.defaultDrawable)
                onLoadFinish?.invoke()
            }
        }
    }

    override fun onDetachedFromWindow() {
        currentJob?.cancel()
        currentJob = null
        super.onDetachedFromWindow()
    }

    /**
     * 方案E：取消正在进行的封面图片加载请求。
     *
     * 在 RecyclerView onViewRecycled 时调用，避免回收的 ViewHolder
     * 继续持有 Glide 请求导致不必要的网络/磁盘 IO 和内存占用。
     */
    fun cancelLoad() {
        kotlin.runCatching {
            Glide.with(context).clear(this)
        }
        currentJob?.cancel()
        currentJob = null
    }
}
