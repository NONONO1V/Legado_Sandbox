package io.legado.app.ui.widget.dialog

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import io.legado.app.base.BaseViewModel
import io.legado.app.help.http.CookieStore
import io.legado.app.utils.splitNotBlank

/**
 * Cookie 查看弹窗的 ViewModel。
 * 负责加载和管理 Cookie 数据。
 */
class CookieViewerViewModel(application: Application) : BaseViewModel(application) {

    private val _cookiesLiveData = MutableLiveData<List<String>>()

    /**
     * 加载指定 URL 的 Cookie。
     * 会同时获取 HTTP 层的 CookieStore 和 WebView 层的 Cookie。
     *
     * 空结果直接给空列表，由 UI 显示 `empty` 文案——旧版在这里塞了一句硬编码中文，
     * 英文语言下也会显示中文，且复制全部时会把提示一起复制走。
     *
     * @param url 目标 URL
     * @return Cookie 列表的 LiveData
     */
    fun loadCookies(url: String): LiveData<List<String>> {
        execute {
            val cookies = mutableListOf<String>()

            // 从 CookieStore 获取 HTTP 层的 Cookie（持久化存储）
            val httpCookie = CookieStore.getCookie(url)
            if (httpCookie.isNotBlank()) {
                httpCookie.splitNotBlank(";").forEach { cookie ->
                    val trimmed = cookie.trim()
                    if (trimmed.isNotEmpty()) {
                        cookies.add(trimmed)
                    }
                }
            }

            // 从 WebView CookieManager 获取浏览器层的 Cookie
            val webCookieManager = CookieManager.getInstance()
            val webViewCookie = webCookieManager.getCookie(url)
            if (!webViewCookie.isNullOrBlank()) {
                if (cookies.isNotEmpty()) {
                    cookies.add("")  // 添加空行分隔
                }
                webViewCookie.splitNotBlank(";").forEach { cookie ->
                    val trimmed = cookie.trim()
                    if (trimmed.isNotEmpty()) {
                        cookies.add(trimmed)
                    }
                }
            }

            _cookiesLiveData.postValue(cookies)
        }
        return _cookiesLiveData
    }
}
