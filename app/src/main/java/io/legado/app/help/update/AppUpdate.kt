package io.legado.app.help.update

import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.CoroutineScope

/**
 * 应用内「检查更新」要读的仓库。
 *
 * 本 fork 之前直接硬编码了上游 `gedoor/legado` 的 release API，结果点「检查更新」会把
 * 官方阅读当成新版本推给用户、覆盖掉 fork 自己。这里收口成一个地方，改仓库只动这里。
 *
 * 注意：检查更新读取的是 releases **列表**接口（返回 JSON 数组），而不是
 * `/releases/latest`（返回单个 JSON 对象）；解析端按数组反序列化，两端必须一致。
 * 匿名请求受 GitHub 速率限制，超限会返回 403，检查更新会报「获取新版本出错(403)」。
 * 要换更新仓库，改 [owner] / [repo] 即可。
 */
object UpdateRepo {

    private const val owner = "NONONO1V"
    private const val repo = "Legado_Sandbox"
    private const val apiPrefix = "https://api.github.com/repos/$owner/$repo"

    /** 主页地址，社交媒体/文案里对外展示用 */
    const val homeUrl = "https://github.com/$owner/$repo"

    /** downloads 页地址 */
    const val releasesUrl = "$homeUrl/releases"

    /** releases 列表 API，返回 JSON 数组，供 [AppUpdateGitHub] 解析全部发布资产 */
    fun releasesApiUrl(): String = "$apiPrefix/releases"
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
