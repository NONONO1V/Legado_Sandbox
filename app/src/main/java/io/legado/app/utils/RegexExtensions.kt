package io.legado.app.utils

import androidx.collection.LruCache
import com.script.CompiledScript
import com.script.ScriptBindings
import com.script.rhino.RhinoScriptEngine
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.ReplaceBook
import io.legado.app.exception.RegexTimeoutException
import io.legado.app.help.CrashHandler
import io.legado.app.help.RegexJsExtensions
import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import splitties.init.appCtx
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val handler by lazy { buildMainHandler() }

// JS 替换脚本的进程级缓存：仅朗读规则逐段替换时每段都会调用 replace，
// 命中缓存后同一段脚本无需重复编译（单条规则在整个进程内只编译一次）。
private const val JS_SCRIPT_CACHE_SIZE = 16
private val jsScriptCache = LruCache<String, CompiledScript>(JS_SCRIPT_CACHE_SIZE)

private fun compileJsCached(source: String): CompiledScript {
    jsScriptCache[source]?.let { return it }
    return RhinoScriptEngine.compile(source).also { jsScriptCache.put(source, it) }
}

/**
 * 带有超时检测的正则替换
 *
 * 超时后立即取消本次替换并抛出 [RegexTimeoutException]（调用方据此停用该规则）。
 * 正在执行的正则匹配无法从外部中断，已提交的后台匹配线程会在结束后自行退出，
 * 这里不再调用重启应用，避免单条慢规则打断阅读。
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun CharSequence.replace(
    name: String,
    regex: Regex,
    replacement: String,
    timeout: Long,
    chapter: BookChapter? = null,
    book: ReplaceBook? = null,
): String {
    val charSequence = this@replace
    val isJs = replacement.startsWith("@js:")
    val replacement1 = if (isJs) replacement.substring(4) else replacement
    val reJsExtensions by lazy { RegexJsExtensions(name) }
    return runBlocking {
        suspendCancellableCoroutine { block ->
            Coroutine.async(executeContext = IO) {
                val job = launch {
                    try {
                        val pattern = regex.toPattern()
                        val matcher = pattern.matcher(charSequence)
                        val stringBuffer = StringBuffer()
                        // 同一条规则的脚本在本次替换中只编译一次，命中多次时复用
                        var compiledScript: CompiledScript? = null
                        while (matcher.find()) {
                            if (isJs) {
                                val script = compiledScript ?: compileJsCached(replacement1).also {
                                    compiledScript = it
                                }
                                val jsResult = run {
                                    val bindings = ScriptBindings()
                                    bindings["result"] = matcher.group()
                                    bindings["chapter"] = chapter
                                    bindings["book"] = book
                                    bindings["java"] = reJsExtensions
                                    script.eval(bindings)
                                }.toString()
                                val quotedResult = jsResult.quoteReplacementJs()
                                matcher.appendReplacement(stringBuffer, quotedResult)
                            } else {
                                matcher.appendReplacement(stringBuffer, replacement1)
                            }
                        }
                        matcher.appendTail(stringBuffer)
                        block.resume(stringBuffer.toString())
                    } catch (e: Exception) {
                        block.resumeWithException(e)
                    }
                }
                select {
                    job.onJoin {}
                    onTimeout(timeout) {
                        val timeoutMsg =
                            "替换超时：规则「$name」超过指定时间未完成，已跳过并停用\n规则名称:$name\n替换规则:$regex\n替换内容:$charSequence"
                        val exception = RegexTimeoutException(timeoutMsg)
                        block.cancel(exception)
                        appCtx.longToastOnUi("替换规则「$name」执行超时，已跳过并停用")
                        CrashHandler.saveCrashInfo2File(exception)
                    }
                }
            }
        }
    }
}
