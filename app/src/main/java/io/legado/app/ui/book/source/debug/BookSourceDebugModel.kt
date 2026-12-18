package io.legado.app.ui.book.source.debug

import android.app.Application
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.help.source.clearExploreKindsCache
import io.legado.app.help.source.exploreKinds
import io.legado.app.model.Debug
import io.legado.app.ui.sourcedebug.SourceDebugKind
import io.legado.app.ui.sourcedebug.SourceDebugModel
import kotlinx.coroutines.CoroutineScope

/**
 * 书源调试。
 *
 * 旧版是 `BaseViewModel` + `observe((Int, String) -> Unit)` 回调桥，Activity 在
 * `lifecycleScope` 里把每行搬进 `BookSourceDebugAdapter`。现在只留四个钩子，
 * 日志、转圈、查找、四份源码全在 [SourceDebugModel] 的 `StateFlow` 里。
 *
 * state 10/20/30/40 是 `Debug` 约定好的四份源码（搜索页 / 详情页 / 目录页 / 正文页），
 * 它们只供菜单「查看源码」用，不进日志列表。
 */
class BookSourceDebugModel(application: Application) : SourceDebugModel(application) {

    var bookSource: BookSource? = null
        private set

    override suspend fun loadSource(sourceKey: String) {
        bookSource = appDb.bookSourceDao.getBookSource(sourceKey)
    }

    override fun hasSource(): Boolean = bookSource != null

    override fun runDebug(scope: CoroutineScope, key: String, localDebug: Boolean) {
        Debug.startDebug(scope, bookSource!!, key, localDebug)
    }

    override suspend fun loadKindsFromSource(refresh: Boolean): List<SourceDebugKind> {
        val source = bookSource ?: return emptyList()
        if (refresh) {
            source.clearExploreKindsCache()
        }
        return source.exploreKinds().map { SourceDebugKind(it.title, it.url.orEmpty()) }
    }

    override fun onSourceLog(state: Int, msg: String): Boolean {
        if (state !in setOf(10, 20, 30, 40)) return false
        putSrcCode(state, msg)
        return true
    }
}
