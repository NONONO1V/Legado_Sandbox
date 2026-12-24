package io.legado.app.ui.shwidget
import io.legado.app.ui.theme.appRadius
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.R
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert

/**
 * 列表多选模式的底部操作栏：全选（含计数）+ 反选 + 主操作按钮 + 溢出菜单。
 *
 * 取代旧的 View 版 `io.legado.app.ui.widget.SelectActionBar`：第 44 批把最后两个
 * 消费方（本地导入 / 远程书籍）迁到 Compose 后，View 版与
 * `view_select_action_bar.xml` 一并删除，全仓只剩这一份。不要再新建 View 版或
 * 用 `AndroidView` 包旧实现。
 *
 * 计数口径：`selectedCount` 传「仍存在于列表里的选中数」而不是选中集合的 size——
 * 删除后集合里的 id 可能还没清干净，直接取 size 会把已经删掉的也算进分母口径。
 *
 * @param selectedCount 选中项数量（已过滤掉列表中不存在的项）
 * @param totalCount 列表总数
 * @param onSelectAll 全选开关回调，参数为勾选后的目标状态
 * @param onRevertSelection 反选回调
 * @param mainActionText 主操作按钮文案，传 null 则不显示该按钮
 * @param onMainAction 主操作回调
 * @param destructiveMainAction 主操作是否为删除类动作，true 时用 destructive 变体
 * @param menu 溢出菜单内容，用 M3 原生 `DropdownMenuItem` 写；
 *   传 null 则不显示三点按钮（菜单项由调用方自己 [stringResource]）
 * @param menuWithDismiss 带显式收起回调的菜单内容，菜单项执行后调用回调关闭菜单
 */
@Composable
fun SelectActionBar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: (Boolean) -> Unit,
    onRevertSelection: () -> Unit,
    mainActionText: String?,
    onMainAction: () -> Unit,
    destructiveMainAction: Boolean = false,
    modifier: Modifier = Modifier,
    menu: (@Composable ColumnScope.() -> Unit)? = null,
    menuWithDismiss: (@Composable (dismissMenu: () -> Unit) -> Unit)? = null,
) {
    val fonts = LocalAppFonts.current
    var menuExpanded by remember { mutableStateOf(false) }
    // 没选中任何项时主操作与菜单都不可用：旧 View 版是用 setMenuClickable 统一置灰，
    // 这里保持同一口径
    val enabled = selectedCount > 0
    val allChecked = selectedCount > 0 && selectedCount >= totalCount
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.md,
                    end = AppSpacing.sm,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 勾选框只作视觉，点整片区域才算一次切换；否则勾选框自身的可点击区会与
            // 外层点击区各切一次，出现「点一下没变」或双次 indication。
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(appRadius()))
                    .clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onBackground),
                    ) { onSelectAll(!allChecked) }
                    .padding(horizontal = AppSpacing.xxs, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = allChecked, onCheckedChange = {}, enabled = false)
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = stringResource(
                        if (allChecked) R.string.select_cancel_count else R.string.select_all_count,
                        selectedCount,
                        totalCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontFamily = fonts.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onRevertSelection,
                    enabled = enabled,
                ) {
                    Text(text = stringResource(R.string.revert_selection))
                }
                if (mainActionText != null) {
                    Button(
                        onClick = onMainAction,
                        enabled = enabled,
                        colors = if (destructiveMainAction) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                                disabledContainerColor = MaterialTheme.colorScheme.secondary,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            ButtonDefaults.buttonColors(
                                disabledContainerColor = MaterialTheme.colorScheme.secondary,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    ) {
                        Text(text = mainActionText)
                    }
                }
                if (menu != null || menuWithDismiss != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            enabled = enabled,
                        ) {
                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_menu), tint = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(AppIcons.md))
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            if (menuWithDismiss != null) {
                                menuWithDismiss { menuExpanded = false }
                            } else {
                                menu?.invoke(this)
                            }
                        }
                    }
                }
            }
        }
    }
}
