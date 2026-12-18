package io.legado.app.help.update

import androidx.annotation.Keep
import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.CoroutineScope

/**
 * Gitee 更新通道。
 *
 * 本 fork 没有 Gitee 镜像仓库，原先这里填的 `lastReleaseUrl = "https://github.com"`
 * （不知道谁顺手改的），请求下来了 HTML 却拿 Gitee 的结构去解析，必然失败。
 *
 * 现在统一委托给 [AppUpdateGitHub]：两边都读 [UpdateRepo] 指向的本仓库 release。
 * 留着这个对象只为不动 UI 的调用点（`AppUpdate.giteeUpdate`），将来真要挂 Gitee 镜像，
 * 在这里补回自己的实现即可（[GiteeRelease] / [GiteeAsset] 的数据模型还在）。
 */
@Keep
@Suppress("unused")
object AppUpdateGitee : AppUpdate.AppUpdateInterface {

    override fun check(
        scope: CoroutineScope,
    ): Coroutine<AppUpdate.UpdateInfo> = AppUpdateGitHub.check(scope)

    override fun getAllVariants(
        scope: CoroutineScope,
    ): Coroutine<List<AppUpdate.UpdateInfo>> = AppUpdateGitHub.getAllVariants(scope)
}
