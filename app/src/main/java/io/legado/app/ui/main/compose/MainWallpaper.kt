package io.legado.app.ui.main.compose

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import io.legado.app.ui.widget.components.AppDrawablePainter

/**
 * 一次壁纸解码结果。
 *
 * 基类在后台解码出的是 View 侧 [Drawable]，这里收成单一值类型：Compose 侧不再直接
 * 持有裸 Drawable，也不必在页面层与日夜过渡层各写一遍 `newDrawable / mutate`。
 * [signature] 用于把同一张图递给过渡起点层，缓存被淘汰时退回纯色。
 */
data class MainWallpaper(
    val drawable: Drawable,
    val signature: String?,
)

/** 取一份独立副本，避免与进程级缓存共用可变 Drawable。 */
fun Drawable.asMainWallpaper(signature: String?): MainWallpaper = MainWallpaper(
    drawable = constantState?.newDrawable()?.mutate() ?: mutate(),
    signature = signature,
)

/** 当前壁纸与日夜过渡起点壁纸共用的画法；值变化时重建 Painter。 */
@Composable
fun MainWallpaper.rememberPainter(): Painter = remember(this) { AppDrawablePainter(drawable) }
