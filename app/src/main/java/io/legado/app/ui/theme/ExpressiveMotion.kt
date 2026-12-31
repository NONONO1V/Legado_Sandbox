package io.legado.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable

/**
 * 局部启用 Material 3 Expressive 动效的嵌套主题。
 *
 * Compose Material 3 1.5.0 起 `MaterialTheme` 自带 `motionScheme` 参数，组件内部动画
 * （底栏选中指示器展开、分段列表按压形变等）会从 `MaterialTheme.motionScheme` 取
 * [androidx.compose.animation.core.FiniteAnimationSpec]。全局仍沿用默认的
 * [MotionScheme.standard]；只有需要更明显弹簧回弹的局部组件用本包装切到
 * [MotionScheme.expressive]。
 *
 * 这里只覆盖 `motionScheme`，其余参数留空：`MaterialTheme` 未传的 `colorScheme` /
 * `shapes` / `typography` 会继承外层主题，配色（主题色衍生角色色）与形状规范不受影响。
 * 不使用 `MaterialExpressiveTheme`——它的默认色板是 expressive 基线色、默认形状也不同，
 * 会覆盖现有主题。当前接入范围仅主界面底栏与设置分段列表。
 *
 * @param content 需要 Expressive 动效的子内容
 */
@Composable
fun ExpressiveMotionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
