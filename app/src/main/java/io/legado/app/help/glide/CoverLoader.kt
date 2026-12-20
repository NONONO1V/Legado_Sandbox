package io.legado.app.help.glide

import android.annotation.SuppressLint
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import io.legado.app.R
import io.legado.app.constant.AppPattern
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.config.AppConfig
import io.legado.app.model.BookCover
import io.legado.app.ui.widget.image.CoverImageView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 封面加载工具类
 *
 * 提供统一的封面加载逻辑，支持：
 * - 网络图片加载
 * - 默认封面（全局设置）
 * - HTML模板生成封面
 * - Canvas绘制书名作者
 *
 * 使用 CoverImageView 的共享缓存，避免缓存双轨制。
 * 可用于任何 ImageView，不强制固定宽高比，
 * 适用于瀑布流等需要自由图片比例的场景。
 */
object CoverLoader {

    /**
     * 清除HTML封面缓存
     * 调用 CoverImageView 的方法，保持一致性
     */
    fun clearHtmlCoverCache() {
        CoverImageView.clearHtmlCoverCache()
    }

    /**
     * 清除所有封面缓存
     */
    fun clearAllCache() {
        CoverImageView.clearAllCache()
    }

    /**
     * 取消 ImageView 上正在运行的 Job
     */
    private fun cancelJob(imageView: ImageView) {
        val job = imageView.getTag(R.id.tag_cover_loader_job) as? Job
        job?.cancel()
        imageView.setTag(R.id.tag_cover_loader_job, null)
    }

    /**
     * 存储 Job 到 ImageView
     */
    private fun storeJob(imageView: ImageView, job: Job) {
        imageView.setTag(R.id.tag_cover_loader_job, job)
    }

    /**
     * 加载封面到 ImageView
     *
     * @param imageView 目标 ImageView
     * @param searchBook 搜索书籍信息
     * @param loadOnlyWifi 是否仅在WiFi下加载
     * @param fragment Fragment（可选，用于生命周期管理）
     * @param lifecycle Lifecycle（可选，用于生命周期管理）
     * @param overrideWidth 覆盖宽度（可选）
     * @param overrideHeight 覆盖高度（可选）
     * @param fixedRatio 是否强制 3:4 比例，false 时保持图片原始比例
     * @param onLoadFinish 加载完成回调
     */
    fun load(
        imageView: ImageView,
        searchBook: SearchBook,
        loadOnlyWifi: Boolean = false,
        fragment: Fragment? = null,
        lifecycle: Lifecycle? = null,
        overrideWidth: Int = 0,
        overrideHeight: Int = 0,
        fixedRatio: Boolean = false,
        onLoadFinish: (() -> Unit)? = null,
    ) {
        val galleryIdentity = listOf(
            searchBook.bookUrl,
            searchBook.origin,
            searchBook.name,
            searchBook.author,
        ).joinToString("|")
        load(
            imageView,
            searchBook.coverUrl,
            searchBook.name,
            searchBook.author,
            loadOnlyWifi,
            searchBook.origin,
            fragment,
            lifecycle,
            galleryIdentity,
            overrideWidth,
            overrideHeight,
            fixedRatio,
            onLoadFinish,
        )
    }

    /**
     * 加载封面到 ImageView
     *
     * @param imageView 目标 ImageView
     * @param book 书籍信息
     * @param loadOnlyWifi 是否仅在WiFi下加载
     * @param fragment Fragment（可选）
     * @param lifecycle Lifecycle（可选）
     * @param overrideWidth 覆盖宽度（可选）
     * @param overrideHeight 覆盖高度（可选）
     * @param fixedRatio 是否强制 3:4 比例
     * @param onLoadFinish 加载完成回调
     */
    fun load(
        imageView: ImageView,
        book: Book,
        loadOnlyWifi: Boolean = false,
        fragment: Fragment? = null,
        lifecycle: Lifecycle? = null,
        overrideWidth: Int = 0,
        overrideHeight: Int = 0,
        fixedRatio: Boolean = false,
        onLoadFinish: (() -> Unit)? = null,
    ) {
        load(
            imageView,
            book.getDisplayCover(),
            book.name,
            book.author,
            loadOnlyWifi,
            book.origin,
            fragment,
            lifecycle,
            book.bookUrl,
            overrideWidth,
            overrideHeight,
            fixedRatio,
            onLoadFinish,
        )
    }

    /**
     * 加载封面到 ImageView
     *
     * @param imageView 目标 ImageView
     * @param path 封面图片路径或URL
     * @param name 书名
     * @param author 作者
     * @param loadOnlyWifi 是否仅在WiFi下加载
     * @param sourceOrigin 书源来源标识
     * @param fragment Fragment（可选）
     * @param lifecycle Lifecycle（可选）
     * @param galleryIdentity 封面图库标识
     * @param overrideWidth 覆盖宽度（可选）
     * @param overrideHeight 覆盖高度（可选）
     * @param fixedRatio 是否强制 3:4 比例，false 时保持图片原始比例
     * @param onLoadFinish 加载完成回调
     */
    fun load(
        imageView: ImageView,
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
        fixedRatio: Boolean = false,
        onLoadFinish: (() -> Unit)? = null,
    ) {
        // 取消之前的 Job
        cancelJob(imageView)

        val currentAuthor = author?.replace(AppPattern.bdRegex, "")?.trim()
        val currentName = name?.replace(AppPattern.bdRegex, "")?.trim()

        val galleryDefaultCover = BookCover.getGalleryDefaultCover(
            galleryIdentity ?: listOfNotNull(sourceOrigin, path, name, author).joinToString("|"),
            path,
        )
        val actualPath = galleryDefaultCover ?: path

        // 检查是否启用HTML封面生成
        if (galleryDefaultCover == null && currentName != null && HtmlCoverRenderer.isApplicable(currentName)) {
            loadHtmlCover(imageView, currentName, currentAuthor, onLoadFinish)
            return
        }

        // 使用默认封面（当图集默认封面存在时，不使用此路径，由下方正常加载图集封面）
        if (AppConfig.useDefaultCover && galleryDefaultCover == null) {
            ImageLoader.load(imageView.context, BookCover.defaultDrawable)
                .let { builder ->
                    if (fixedRatio) builder.centerCrop() else builder
                }
                .into(imageView)
            onLoadFinish?.invoke()
            return
        }

        // 无封面地址：直接显示默认封面，不再叠加任何文字或底色
        if (galleryDefaultCover == null && path.isNullOrEmpty()) {
            imageView.setImageDrawable(BookCover.defaultDrawable)
            onLoadFinish?.invoke()
            return
        }

        // 加载网络图片
        var options = RequestOptions().set(OkHttpModelLoader.loadOnlyWifiOption, loadOnlyWifi)
        if (sourceOrigin != null) {
            options = options.set(OkHttpModelLoader.sourceOriginOption, sourceOrigin)
        }

        var builder = if (fragment != null && lifecycle != null) {
            ImageLoader.load(fragment, lifecycle, actualPath)
        } else {
            ImageLoader.load(imageView.context, actualPath)
        }

        builder = builder.apply(options)
            .placeholder(BookCover.defaultDrawable)
            .error(BookCover.defaultDrawable)

        // 添加加载监听
        builder = builder.addListener(createGlideListener(onLoadFinish))

        if (overrideWidth > 0 && overrideHeight > 0 && !AppConfig.loadCoverHighQuality) {
            builder.override(overrideWidth, overrideHeight)
        }

        if (fixedRatio) {
            builder.centerCrop()
        }

        builder.into(imageView)
    }

    /**
     * 创建 Glide 加载监听器
     */
    private fun createGlideListener(onLoadFinish: (() -> Unit)?): RequestListener<Drawable> {
        return object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?,
                model: Any?,
                target: Target<Drawable>,
                isFirstResource: Boolean,
            ): Boolean {
                onLoadFinish?.invoke()
                return false
            }

            override fun onResourceReady(
                resource: Drawable,
                model: Any,
                target: Target<Drawable>?,
                dataSource: DataSource,
                isFirstResource: Boolean,
            ): Boolean {
                onLoadFinish?.invoke()
                return false
            }
        }
    }

    /**
     * 加载 HTML 模板封面。
     *
     * 渲染与缓存都委托给 [HtmlCoverRenderer]，这里只负责贴图和取消：
     * Job 存到 ImageView 的 tag 上，ImageView 回收时一起取消。
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun loadHtmlCover(
        imageView: ImageView,
        bookName: String,
        author: String?,
        onLoadFinish: (() -> Unit)?,
    ) {
        val job = CoroutineScope(Dispatchers.Main).launch {
            try {
                val bitmap = HtmlCoverRenderer.load(bookName, author)
                imageView.setImageDrawable(
                    bitmap?.toDrawable(imageView.resources) ?: BookCover.defaultDrawable,
                )
                onLoadFinish?.invoke()
            } catch (_: CancellationException) {
                // Job 被取消，不执行回调
            } catch (e: Exception) {
                e.printStackTrace()
                imageView.setImageDrawable(BookCover.defaultDrawable)
                onLoadFinish?.invoke()
            }
        }
        storeJob(imageView, job)
    }
}
