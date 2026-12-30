package io.legado.app.ui.shwidget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 屏蔽规则进度悬浮芯片（发现列表页与新版发现/订阅共用）：
 * 显示当前被屏蔽的数量，点击打开屏蔽规则配置。
 *
 * 由调用方决定摆放位置（通常对齐内容区 TopEnd）。
 *
 * 本体是 M3 Badge：tertiary 配色，labelLarge 档位 + 复用尺寸 token 撑大胶囊。
 */
@Composable
fun BlockProgressChip(
    blockedCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Badge(
        modifier = modifier
            .padding(
                horizontal = AppDimens.exploreShowBlockChipPaddingHorizontal,
                vertical = AppDimens.exploreShowBlockChipPaddingVertical,
            )
            .clip(RoundedCornerShape(appRadius()))
            .clickable(interactionSource = null, indication = ripple(color = MaterialTheme.colorScheme.onSurface), onClick = onClick),
        containerColor = MaterialTheme.colorScheme.tertiary,
        contentColor = MaterialTheme.colorScheme.onTertiary,
    ) {
        Text(
            text = stringResource(R.string.explore_block_rule_progress_text, blockedCount),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
