package io.legado.app.help.update

import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.CoroutineScope

/**
 * 应用内「检查更新」要读的仓库。
 *
 * 本 fork 之前直接硬编码了上游 `gedoor/legado` 的 release API，结果点「检查更新」会把
 * 官方阅读当成新版本推给用户、覆盖掉 fork 自己。这里收口成一个地方，改仓库只动这里。
 *
 * 注意：目标仓库现在是**私有**的，匿名访问 release API 会返回 404，检查更新会报
 * 「获取新版本出错」——这属于预期行为（宁可报错，也不要重定向到别人的版本）。
 * 哪天仓库转公开，或者要挂别的地方，改 [owner] / [repo] 即可。
 */
object UpdateRepo {

    private const val owner = "NONONO1V"
    private const val repo = "Legado_Sandbox"
    private const val apiPrefix = "https://api.github.com/repos/$owner/$repo"

    /** 主页地址，社交媒体/文案里对外展示用 */
    const val homeUrl = "https://github.com/$owner/$repo"

    /** downloads 页地址 */
    const val releasesUrl = "$homeUrl/releases"

    fun latestReleaseUrl(): String = "$apiPrefix/releases/latest"
}

object AppUpdate {

    val gitHubUpdate: AppUpdateInterface by lazy {
        AppUpdateGitHub
    }

    /**
     * 本 fork 没有 Gitee 镜像仓库，更新源与 [AppUpdateGitHub] 同源。
     *
     * 保留这个入口是因为 UI 上的三个调用点（AboutPreferenceSection / UpdateDialog / MainActivity）
     * 都挂在它上面，删掉就得同步改三处。
     */
    val giteeUpdate: AppUpdateInterface by lazy {
        AppUpdateGitHub
    }

    data class UpdateInfo(
        val tagName: String,
        val updateLog: String,
        val downloadUrl: String,
        val fileName: String,
    )

    interface AppUpdateInterface {

        fun check(scope: CoroutineScope): Coroutine<UpdateInfo>

        fun getAllVariants(scope: CoroutineScope): Coroutine<List<UpdateInfo>>
    }
}
