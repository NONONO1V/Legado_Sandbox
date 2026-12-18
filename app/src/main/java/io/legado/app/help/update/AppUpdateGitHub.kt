package io.legado.app.help.update

import androidx.annotation.Keep
import io.legado.app.constant.AppConst
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.http.text
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import kotlinx.coroutines.CoroutineScope

@Keep
@Suppress("unused")
object AppUpdateGitHub : AppUpdate.AppUpdateInterface {

    /**
     * 更新的目标通道，就是安装身份。
     *
     * 本分叉只有一个包（`io.legado.app.sandbox`）、一条更新通道：[AppConst.appInfo] 判出的身份恒为
     * [AppVariant.OFFICIAL]，发布产物名 `legado_<版本>_<abi>.apk` 也被 [appVariantFromAssetName]
     * 归为同一渠道，两边天然一致，不需要用户选择——界面上那一项已下线，`updateToVariant`
     * 偏好键与按它分流的 `when` 也一并删除。
     */
    private val checkVariant: AppVariant
        get() = AppConst.appInfo.appVariant

    private suspend fun getLatestRelease(): List<AppReleaseInfo> {
        val res = okHttpClient.newCallResponse {
            url(UpdateRepo.latestReleaseUrl())
        }
        if (!res.isSuccessful) {
            throw NoStackTraceException("获取新版本出错(${res.code})")
        }
        val body = res.body.text()
        if (body.isBlank()) {
            throw NoStackTraceException("获取新版本出错")
        }
        return GSON.fromJsonArray<GithubRelease>(body)
            .getOrElse {
                throw NoStackTraceException("获取新版本出错 " + it.localizedMessage)
            }
            .flatMap { it.gitReleaseToAppReleaseInfo() }
            .sortedByDescending { it.createdAt }
    }

    override fun check(
        scope: CoroutineScope,
    ): Coroutine<AppUpdate.UpdateInfo> {
        return Coroutine.async(scope) {
            getLatestRelease()
                .filter { it.appVariant == checkVariant }
                .firstOrNull { it.isNewerThan(AppConst.appInfo.versionName) }
                ?.let {
                    return@async AppUpdate.UpdateInfo(
                        it.versionName,
                        it.note,
                        it.downloadUrl,
                        it.name,
                    )
                }
                ?: throw NoStackTraceException("已是最新版本")
        }.timeout(10000)
    }

    override fun getAllVariants(scope: CoroutineScope): Coroutine<List<AppUpdate.UpdateInfo>> = Coroutine.async(scope) {
        getAllReleases()
            .sortedByDescending { it.createdAt }
            .groupBy { it.appVariant }
            .flatMap { (_, infos) ->
                infos.firstOrNull()?.let {
                    listOf(
                        AppUpdate.UpdateInfo(
                            it.versionName,
                            it.note,
                            it.downloadUrl,
                            it.name,
                        ),
                    )
                }.orEmpty()
            }
    }.timeout(10000)

    private suspend fun getAllReleases(): List<AppReleaseInfo> {
        val latestReleaseUrl = UpdateRepo.latestReleaseUrl()
        val res = okHttpClient.newCallResponse {
            url(latestReleaseUrl)
        }
        if (!res.isSuccessful) {
            throw NoStackTraceException("获取新版本出错(${res.code})")
        }
        val body = res.body.text()
        if (body.isBlank()) {
            throw NoStackTraceException("获取新版本出错")
        }
        return GSON.fromJsonArray<GithubRelease>(body)
            .getOrElse {
                throw NoStackTraceException("获取新版本出错 " + it.localizedMessage)
            }
            .flatMap { it.gitReleaseToAppReleaseInfo() }
    }
}
