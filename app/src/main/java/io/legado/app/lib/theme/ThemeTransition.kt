package io.legado.app.lib.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 日夜切换的**跨窗口过渡起点**。
 *
 * 主题切换走 `MainActivity.restartFresh`（清任务 + 全新启动），新窗口是全新的
 * composition，不持有「上一帧显示的是什么」的记忆。这里只负责把这份记忆跨
 * Activity 重建递过去，用两条 [StateFlow] 表达：
 *
 * - [rememberLanded] 更新「当前已落地」的快照，主界面在背景与底栏按主题落地后调用；
 * - [notifyThemeChanged] 在主题改动前把该快照发布到 [pending]；
 * - 新窗口的 Compose 侧 `collectAsState()` 观察 [pending]，播完调 [consume] 取走。
 *
 * 动画本身（时长、曲线、插值、怎么画两层）全在 `ui/main/compose/MainThemeFade.kt`；
 * 这里只递数据，Compose 侧要改节奏不需要回来改这里。
 *
 * 起点图只存**签名**而不是 Drawable：Drawable 可能持有 Context，长期放在进程级单例里
 * 容易泄漏；签名可在新窗口从 `ThemeConfig` 的进程级缓存里重新取一份独立副本。
 */
object ThemeTransition {

    private val landed = MutableStateFlow(ThemeFadeStart(null, null, null))

    private val _pending = MutableStateFlow<ThemeFadeStart?>(null)

    /** 待播起点；普通启动为 null，Compose 侧据此决定不播过渡。 */
    val pending: StateFlow<ThemeFadeStart?> = _pending.asStateFlow()

    /**
     * 记录一次按当前主题的实际落地。
     *
     * [wallpaperSignature] 为空表示当前是纯色底；[solidColor] 无论有无壁纸都要给，
     * 起点图缓存失效时用它兜底。
     */
    fun rememberLanded(
        wallpaperSignature: String?,
        solidColor: Int,
        bottomBarColor: Int,
    ) {
        landed.value = ThemeFadeStart(wallpaperSignature, solidColor, bottomBarColor)
    }

    /**
     * 标记一次真实的日夜翻转，必须在主题改动前调用。
     *
     * 调用方（`ThemeConfig.applyDayNight` 与 `App` 的昼夜位回调）已用回声标记保证
     * 同一次翻转只调用一次；[StateFlow] 按值去重，重复发布也不会让动画重播。
     */
    fun notifyThemeChanged() {
        // 主界面尚未落地过（例如设置页直接触发切换）时没有可用起点，宁可不播过渡
        val snapshot = landed.value
        if (snapshot.solidColor != null) {
            _pending.value = snapshot
        }
    }

    /**
     * 取走一次待播起点，取走后 [pending] 回到 null。
     *
     * 用 [MutableStateFlow.compareAndSet] 而不是手写锁：多个 composition 同时消费时
     * 只有一个能拿到值。没有「超时失效」这类时间窗判断——是否为一次主题切换，
     * 完全由 [notifyThemeChanged] 是否发布过来决定。
     */
    fun consume(): ThemeFadeStart? {
        while (true) {
            val current = _pending.value
            if (current == null) return null
            if (_pending.compareAndSet(current, null)) return current
        }
    }
}

/** 一次过渡的起点快照，纯数据，由 Compose 侧消费 */
data class ThemeFadeStart(
    val wallpaperSignature: String?,
    val solidColor: Int?,
    val bottomBarColor: Int?,
)
