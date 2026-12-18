package io.legado.app.ui.book.toc

import android.content.Context.MODE_PRIVATE
import androidx.core.content.edit
import com.google.gson.reflect.TypeToken
import io.legado.app.constant.AppLog
import io.legado.app.utils.GSON
import splitties.init.appCtx

/**
 * 目录页「分卷折叠」状态的持久化存储。
 *
 * 一本书一条记录：key = `bookUrl`，value = `{"<卷的章节索引>": 是否折叠}`。
 *
 * **为什么按卷存布尔值，而不是只存一个「折叠集合」**：
 * 只存集合的话，「用户把所有卷都展开」和「这本书从来没有记录」都是空集合，无法区分，
 * 前者会在下次加载时被当成后者、重新按默认策略折叠一遍，用户的展开操作就丢了。
 * 逐卷存布尔值可以区分三种情况：
 * - 记录里有这个卷 → 用记录值（用户展开过的卷不会被默认策略重新折叠）；
 * - 记录里没有这个卷 → 新出现的卷（追更加卷 / 换源 / 目录重建），按默认策略给初值；
 * - 记录里有、当前目录里没有 → 卷已消失，读取时忽略，下次写入时被清掉。
 *
 * 与 `help/config` 下的全局配置（`AppConfig` / `LocalConfig`）分开用独立的
 * SharedPreferences 文件：这是按书累积的界面状态，量级随书架规模增长，
 * 和全局配置不是一类东西，也就不该被「配置项变更须同步帮助文档」的门禁管到。
 *
 * **读写由调用方限定在书架内的书籍**：不在架的书（书源直达 / 发现页临时打开）按默认
 * 策略走，不读不写（`TocController` 判定 `Book.isNotShelf`）；书被删除时各删除入口
 * （书籍信息页 / 书架管理页 / 视频·音频播放页 / web 接口）同步 `clear`，本 store 不做
 * 在架判断，也不监听删除。
 */
object TocVolumeStateStore {

    private val sp = appCtx.getSharedPreferences("TocVolumeState", MODE_PRIVATE)

    /**
     * 读取某本书的折叠记录；**从未写过**时返回 null（区别于「有记录但全部展开」的空表）。
     *
     * 解析失败（历史格式 / 手改坏 / 类型对不上）时清掉这条记录并返回 null，让调用方
     * 走默认值——不把坏数据一直带下去，也不让每次进目录都重复抛异常。
     */
    fun load(bookUrl: String): Map<Int, Boolean>? {
        if (bookUrl.isBlank()) return null
        val json = sp.getString(bookUrl, null) ?: return null
        return runCatching {
            val type = object : TypeToken<Map<String, Boolean>>() {}.type
            val raw = GSON.fromJson<Map<String, Boolean>>(json, type) ?: return@runCatching emptyMap()
            // JSON 的 key 只能是字符串，这里转回 Int；转不动的（比如历史上误写的其他 key）直接丢
            raw.mapNotNull { (key, value) -> key.toIntOrNull()?.let { it to value } }.toMap()
        }.getOrElse {
            AppLog.put("目录卷折叠记录解析失败，已清除：$bookUrl", it)
            sp.edit { remove(bookUrl) }
            null
        }
    }

    /**
     * 写入某本书的**全部**卷状态。
     *
     * [states] 为空表也照写——它表示「这本书的卷全部展开」，是一个有效状态，
     * 不能当成「没有记录」处理（那样下次又被默认策略折叠）。
     */
    fun save(bookUrl: String, states: Map<Int, Boolean>) {
        if (bookUrl.isBlank()) return
        val raw = states.entries.associate { it.key.toString() to it.value }
        sp.edit { putString(bookUrl, GSON.toJson(raw)) }
    }

    /** 清除某本书的记录（书被删除、或目录结构整体重建需要丢掉旧记录时调用） */
    fun clear(bookUrl: String) {
        if (bookUrl.isBlank()) return
        sp.edit { remove(bookUrl) }
    }
}
