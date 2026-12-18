package io.legado.app.ui.rss.source.debug

import android.app.Application
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.sortUrls
import io.legado.app.model.Debug
import io.legado.app.ui.sourcedebug.SourceDebugKind
import io.legado.app.ui.sourcedebug.SourceDebugModel
import kotlinx.coroutines.CoroutineScope

/**
 * 订阅源调试。
 *
 * 与书源调试共用 [SourceDebugModel]：差异只有 DAO、`Debug.startDebug` 的重载、
 * 分类来自 `sortUrls()`、以及 state 10/20 两份源码（列表页 / 内容页）。
 *
 * [sourceUrl] 单独暴露给宿主的「预览」弹窗——`BottomWebViewDialog` 要的是源站地址，
 * 不是拆开的源码字符串。
 */
class RssSourceDebugModel(application: Application) : SourceDebugModel(application) {

    var rssSource: RssSource? = null
        private set

    fun sourceUrl(): String? = rssSource?.sourceUrl

    override suspend fun loadSource(sourceKey: String) {
        rssSource = appDb.rssSourceDao.getByKey(sourceKey)
    }

    override fun hasSource(): Boolean = rssSource != null

    override fun runDebug(scope: CoroutineScope, key: String, localDebug: Boolean) {
        Debug.startDebug(scope, rssSource!!, key, localDebug)
    }

    override suspend fun loadKindsFromSource(refresh: Boolean): List<SourceDebugKind> {
        val source = rssSource ?: return emptyList()
        return source.sortUrls().map { SourceDebugKind(it.first, it.second) }
    }

    override fun onSourceLog(state: Int, msg: String): Boolean {
        if (state != 10 && state != 20) return false
        putSrcCode(state, msg)
        return true
    }
}
