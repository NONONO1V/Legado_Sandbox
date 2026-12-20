package io.legado.app.ui.debuglog.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.model.debug.FlowStage
import androidx.compose.material3.MaterialTheme

/**
 * 流程阶段过滤选择器
 *
 * 用于筛选书源操作流程的不同阶段：
 * - 全部：显示所有阶段
 * - 网络请求：网络请求阶段
 * - 规则解析：规则解析阶段
 * - 字段提取：字段提取阶段
 * - 数据替换：数据替换阶段
 *
 * 支持水平滚动，确保在手机上也能看到所有选项。
 *
 * @param selectedStage 当前选中的阶段
 * @param onStageSelected 阶段选择回调
 * @param showExecutionStatus 是否显示执行情况（订阅源专用）
 * @param onToggleExecutionStatus 执行情况切换回调（订阅源专用）
 * @param modifier 修饰符
 */
@Composable
fun FlowStageFilter(
    selectedStage: FlowStage?,
    onStageSelected: (FlowStage?) -> Unit,
    showExecutionStatus: Boolean = false,
    onToggleExecutionStatus: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // "全部"选项
        FilterChip(
            selected = selectedStage == null && !showExecutionStatus,
            onClick = { onStageSelected(null) },
            border = null,
            label = { Text(text = "全部", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
        )

        // 各阶段选项
        FlowStage.entries.forEach { stage ->
            FilterChip(
                selected = selectedStage == stage && !showExecutionStatus,
                onClick = { onStageSelected(stage) },
                border = null,
                label = { Text(text = "${stage.icon} ${stage.displayName}", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
        }

        // 执行情况选项（订阅源专用）
        if (onToggleExecutionStatus != null) {
            FilterChip(
                selected = showExecutionStatus,
                onClick = onToggleExecutionStatus,
                border = null,
                label = { Text(text = "📋 执行情况", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            )
        }
    }
}
