package io.legado.app.ui.theme

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 界面字体的三个角色。
 *
 * 与 [AppFontFamily] / [AppMonoFontFamily] 的关系：那两个是**内置**字体族；
 * 这里的三个角色各自可以是默认族，也可以是用户导入的字体文件。
 */
enum class UiFontRole {
    Heading,
    Body,
    Mono,
}

/**
 * 底层支持的字重档位，与内置 [AppFontFamily] 实际打包的五档一致（Black / Thin 两档界面
 * 用不到，不开放）。
 *
 * 设置页已不逐字重指定——每个角色只选一个文件落在 Normal 档，其余档交给
 * `fontSynthesis`。这份列表保留给需要精确控制多字重的调用方（如备份恢复、脚本配置），
 * 顺序与 [dump] 里存的数值口径一致，改动会让历史配置对不上号。
 */
val UiFontWeights = listOf(
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
)

/**
 * 三个角色各自选了哪些字重文件。
 *
 * 用 Compose 状态持有是为了让导入字体后**界面立刻重组**——[AppFonts] 在 [LegadoTheme]
 * 里被读，读的是这里的状态，赋值即生效，不需要重启。
 *
 * 值语义：空 map = 用默认字体；非空 = 字重 → 字体文件副本路径。
 */
object UiFontConfig {

    private var heading by mutableStateOf(load(PreferKey.uiFontHeading))
    private var body by mutableStateOf(load(PreferKey.uiFontBody))
    private var mono by mutableStateOf(load(PreferKey.uiFontMono))

    /** 角色对应的偏好键；读与写共用，避免两处各写一份字符串 */
    fun keyOf(role: UiFontRole): String = when (role) {
        UiFontRole.Heading -> PreferKey.uiFontHeading
        UiFontRole.Body -> PreferKey.uiFontBody
        UiFontRole.Mono -> PreferKey.uiFontMono
    }

    /** 某个角色当前配置的字重文件；空 map 表示用默认字体 */
    fun weightsOf(role: UiFontRole): Map<FontWeight, String> = when (role) {
        UiFontRole.Heading -> heading
        UiFontRole.Body -> body
        UiFontRole.Mono -> mono
    }

    /**
     * 给某个角色的某个字重指定字体文件；[path] 为空串表示移除该字重。
     *
     * 写偏好与状态赋值必须成对出现，所以统一走这里，不要在别处单独写偏好。
     */
    fun set(role: UiFontRole, weight: FontWeight, path: String) {
        val next = weightsOf(role).toMutableMap()
        if (path.isBlank()) {
            next.remove(weight)
        } else {
            next[weight] = path
        }
        commit(role, next)
    }

    /** 清空某个角色的全部字重设置，恢复默认字体 */
    fun clear(role: UiFontRole) {
        commit(role, emptyMap())
    }

    private fun commit(role: UiFontRole, next: Map<FontWeight, String>) {
        appCtx.putPrefString(keyOf(role), dump(next))
        when (role) {
            UiFontRole.Heading -> heading = next
            UiFontRole.Body -> body = next
            UiFontRole.Mono -> mono = next
        }
    }

    /**
     * 偏好里存的是 JSON（`{"400":"/path/Regular.ttf","700":"/path/Bold.ttf"}`），
     * 键取字重的数值。用 JSON 而不是每个字重一个偏好键，是为了将来加字重不用改偏好体系。
     */
    private fun dump(weights: Map<FontWeight, String>): String {
        if (weights.isEmpty()) return ""
        return GSON.toJson(weights.mapKeys { it.key.weight.toString() })
    }

    private fun load(key: String): Map<FontWeight, String> {
        val json = appCtx.getPrefString(key).orEmpty()
        if (json.isBlank()) return emptyMap()
        val raw = runCatching {
            GSON.fromJsonObject<Map<String, String>>(json).getOrNull()
        }.getOrNull() ?: return emptyMap()
        return raw.mapNotNull { (k, v) ->
            k.toIntOrNull()?.let { FontWeight(it) to v }
        }.toMap()
    }
}

/**
 * 字体文件的 [Typeface] 缓存。
 *
 * 照 [io.legado.app.ui.book.read.page.provider.HighlightFontCache] 的做法：**失败也缓存**。
 * 用户可能指到一个不是字体的文件，不记失败的话每次重组都会重复解析一遍磁盘。
 */
object UiFontLoader {

    private val cache = ConcurrentHashMap<String, Typeface?>()

    /**
     * 解析字体文件，失败返回 null。
     *
     * 只接受普通文件路径——导入时已经把文件复制进 `externalFiles/font/`，
     * 所以不需要处理 `content://`（SAF 的持久化权限会被系统回收，不能长期持有）。
     */
    fun typeface(path: String): Typeface? {
        if (path.isBlank()) return null
        if (cache.containsKey(path)) return cache[path]
        val file = File(path)
        val typeface = if (file.exists()) {
            runCatching { Typeface.createFromFile(file) }.getOrNull()
        } else {
            null
        }
        cache[path] = typeface
        return typeface
    }
}

/**
 * 用导入的字体文件造一个可用的 [FontFamily]，没有可用文件时返回 null。
 *
 * ## 两种用法，行为不同（这是刻意的设计）
 *
 * - **只提供一个文件**：只声明在它自己那一档上。请求别的字重时匹配到的仍是它，
 *   由 `fontSynthesis` 合成粗体/斜体。外观是"假粗体"，但至少粗体看得出来。
 * - **提供同一字体的多个字重文件**：每个文件声明在对应字重上，Compose 直接用真字重，
 *   不做合成。这才是字体本来该有的样子。
 *
 * ## 汉字怎么回落
 *
 * 自定义字体大多只有拉丁字形。不再并列内置中文族（那 10.3MB 已随字体一并移除），
 * 缺失的汉字交给系统的缺字回落链处理——与不带自定义字体时走的是同一条路。
 *
 * 代价要说清楚：每条字重的字体族里只剩用户那一个文件，Compose 找不到字形时会落到
 * 设备默认字体，所以**同一句话里拉丁与汉字可能来自两套字形**。这是不打包字体的固有
 * 结果，不是可以靠声明顺序消掉的问题。
 */
fun customFontFamily(weights: Map<FontWeight, String>): FontFamily? {
    if (weights.isEmpty()) return null
    // 解析不了的文件直接丢掉：Font 不在构造时校验，坏文件会把错误推迟到排版时才冒出来
    val usable = weights.filter { (_, path) -> UiFontLoader.typeface(path) != null }
    if (usable.isEmpty()) return null

    // Normal 必须在位：它是没配字重时的兜底档
    val slots = (usable.keys + FontWeight.Normal).distinct().sortedBy { it.weight }
    val fonts = mutableListOf<Font>()
    slots.forEach { weight ->
        usable[weight]?.let { path -> fonts.add(Font(File(path), weight)) }
    }
    return FontFamily(*fonts.toTypedArray())
}

/**
 * 当前生效的界面三族字体，供 [LegadoTheme] 注入 [LocalAppFonts]。
 *
 * 每个角色：配了文件且能解析就用它，否则退回默认族。
 * `remember` 的 key 是整张字重表，导入新字体才会重算，正常重组不会重复解析字体文件。
 */
@Composable
fun rememberAppFonts(): AppFonts {
    val headingWeights = UiFontConfig.weightsOf(UiFontRole.Heading)
    val bodyWeights = UiFontConfig.weightsOf(UiFontRole.Body)
    val monoWeights = UiFontConfig.weightsOf(UiFontRole.Mono)
    // 「界面字体」设置（0 默认 / 1 衬线 / 2 等宽）参与 Body 的回落，所以要进 remember key，
    // 否则改了设置要等下次重组才生效。
    val systemTypefaces = AppConfig.systemTypefaces

    val heading = remember(headingWeights) { customFontFamily(headingWeights) ?: AppFontFamily }
    val body = remember(bodyWeights, systemTypefaces) {
        customFontFamily(bodyWeights) ?: systemTypefaceFamily(systemTypefaces)
    }
    val mono = remember(monoWeights) { customFontFamily(monoWeights) ?: AppMonoFontFamily }

    return remember(heading, body, mono) { AppFonts(body = body, heading = heading, mono = mono) }
}

/**
 * 没导入自定义 Body 字体时的正文族，沿用旧「界面字体」设置（0 默认 / 1 衬线 / 2 等宽）。
 *
 * 优先级是**自定义字体优先**：导入了就用它，没导入才落到这里。这样两套设置互不干扰，
 * 从没配过自定义字体的用户拿到的行为和加这套结构之前完全一致。
 *
 * 与 View 侧 `lib/theme/UiTypography.kt` 的 `Context.uiTypeface()` 是同一份设置的两个
 * 消费方，数值口径必须一致。
 */
private fun systemTypefaceFamily(systemTypefaces: Int): FontFamily = when (systemTypefaces) {
    1 -> FontFamily.Serif
    2 -> AppMonoFontFamily
    else -> AppFontFamily
}
