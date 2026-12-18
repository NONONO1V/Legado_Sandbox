@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.association
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.FilterChip
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material3.TopAppBar

/** 列表区高度上限：条目少时窗口只有内容那么高，条目多时到这里停住并开始滚动 */
private val ImportListMaxHeight = 480.dp

/**
 * 导入列表条目的状态徽标（新增 / 更新 / 已有）。
 *
 * 文案沿用旧版硬编码的中文：这三个词在 `strings.xml` 里没有对应资源，旧版在英文环境下
 * 也显示中文，本次迁移**保持原样**，不做 i18n 变更（要改另开一次，连 zh 资源一起补）。
 */
enum class ImportSourceBadge(val label: String) {
    New("新增"),
    Update("更新"),
    Existing("已有"),
}

/**
 * 一行导入条目——**纯展示数据**。
 *
 * 勾选态、下标、以及「新增/更新/已有」的判定都留在调用方（各自的 Dialog），
 * 本组件只负责把这一行画出来，因此类型上不依赖任何实体（书源 / 订阅源 / 字典规则 / …）。
 */
@Immutable
data class ImportSourceRow(
    val name: String,
    /** 第二行的说明文字（书源备注 / TXT 规则示例），null 表示不显示 */
    val comment: String? = null,
    val badge: ImportSourceBadge,
    val checked: Boolean,
    /** 该行是否给「定位」图标留位（书源 / 订阅源才有） */
    val canLocate: Boolean = false,
)

/**
 * 溢出菜单项。
 *
 * [checked] 为 null 表示普通动作项（点完关菜单）；非 null 表示开关项，点完菜单**保持展开**。
 */
class ImportMenuAction(
    val text: String,
    val checked: Boolean? = null,
    val onClick: () -> Unit,
)

/**
 * 导入列表的溢出菜单。
 *
 * 开关项点完菜单不收起：旧版 `onMenuItemClick` 返回 false 就是这个行为，用户常连着勾
 * 「保持原名 + 保持分组 + 保持启用」。开关项在 onClick 里把展开态置回 true——写入在
 * 同一次点击内完成，重组发生在之后，菜单视觉上不动；普通动作项不置回，照常关闭。
 */
@Composable
fun ImportSourceOverflowMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    actions: List<ImportMenuAction>,
) {

    DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
        actions.forEach { action ->
            DropdownMenuItem(text = { Text(action.text) }, leadingIcon = {
                        if (action.checked != null) {
                            Checkbox(checked = action.checked == true, onCheckedChange = null)
                        }
                    }, onClick = {
                    action.onClick()
                    if (action.checked != null) onExpandedChange(true)
                })
        }
    }
}

/**
 * 通用导入弹窗面板：顶栏（含溢出菜单）+ 列表 + 底栏（全选 / 取消 / 确定）。
 *
 * 五个导入弹窗（书源、订阅源、字典规则、替换规则、TXT 目录规则）的**界面骨架**
 * 曾经各自用 `dialog_recycler_view.xml` + `RecyclerAdapter` 抄了一遍，只有「取名字、取备注、
 * 判新增/更新」三处不同。这里把骨架收成一份，差异留在各自 Dialog 里做映射。
 *
 * 与旧版的差异（都是刻意的）：
 * - 加载态用加载圈取代 `RotateLoading`；写库时「确定」按钮换成小转圈，不再弹 `WaitDialog`；
 * - 列表限高 [ImportListMaxHeight]、窗口 `WRAP_CONTENT`，条目少时不会撑满一屏；
 * - 「查看 / 编辑」改用 `CodeInputDialog`（Compose，代码编辑框高亮），不再弹 `CodeDialog`。
 *
 * @param rows 列表数据，勾选态已由调用方算好
 * @param selectedCount 已选数量，只用于底栏文案
 * @param loading 首次解析中（显示转圈、隐藏列表）
 * @param errorMessage 解析失败的提示，非 null 时代替列表居中显示
 * @param confirming 正在写库（确定按钮换成转圈）
 * @param onToggle 勾选某行
 * @param onToggleAll 全选 / 取消全选
 * @param onOpen 查看 / 编辑该行 JSON
 * @param onLocate 定位到已有条目（书源、订阅源才有）
 * @param titleActions 顶栏右侧动作（通常放 [ImportSourceOverflowMenu] 的触发按钮）
 */
@Composable
fun ImportSourceDialog(
    title: String,
    rows: List<ImportSourceRow>,
    selectedCount: Int,
    loading: Boolean,
    errorMessage: String?,
    onToggle: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onOpen: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirming: Boolean = false,
    onLocate: ((Int) -> Unit)? = null,
    titleActions: (@Composable () -> Unit)? = null,
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
                title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                actions = { titleActions?.invoke() },
            )

        // 高度上限交给这个 Box；里面的 LazyColumn 只吃内容高度，条目少时窗口跟着变矮
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = ImportListMaxHeight),
        ) {
            when {
                loading -> CircularProgressIndicator(modifier = Modifier
                        .align(Alignment.Center)
                        .padding(AppSpacing.xl))

                errorMessage != null -> Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(AppSpacing.lg),
                )

                else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(rows, key = { index, _ -> index }) { index, row ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                        }
                        ImportSourceItemRow(
                            row = row,
                            index = index,
                            onToggle = onToggle,
                            onOpen = onOpen,
                            onLocate = onLocate,
                        )
                    }
                }
            }
        }

        HorizontalDivider()
        ImportSourceFooter(
            rows = rows,
            selectedCount = selectedCount,
            confirming = confirming,
            onToggleAll = onToggleAll,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ImportSourceItemRow(
    row: ImportSourceRow,
    index: Int,
    onToggle: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    onLocate: ((Int) -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(index) }
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = row.checked, onCheckedChange = { onToggle(index) })
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(text = row.badge.label, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
            row.comment?.let { comment ->
                // 备注默认 3 行，点一下展开到 39 行（与旧版 `maxLines` 的 3 / 39 两档一致）
                var expanded by remember { mutableStateOf(false) }
                Text(
                    text = comment,
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = if (expanded) 39 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                )
            }
        }
        if (row.canLocate && onLocate != null) {
            IconButton(onClick = { onLocate(index) }) {
                Icon(imageVector = Icons.Outlined.GpsFixed, contentDescription = stringResource(R.string.enable_locate), modifier = Modifier.size(AppIcons.md))
            }
        }
        TextButton(onClick = { onOpen(index) }, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.open)) }
    }
}

@Composable
private fun ImportSourceFooter(
    rows: List<ImportSourceRow>,
    selectedCount: Int,
    confirming: Boolean,
    onToggleAll: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {

    val allSelected = rows.isNotEmpty() && selectedCount == rows.size
    val selectText = stringResource(
        if (allSelected) R.string.select_cancel_count else R.string.select_all_count,
        selectedCount,
        rows.size,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = selectText,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(color = MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.primary),
                    enabled = rows.isNotEmpty(),
                    onClick = onToggleAll,
                )
                .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
        )
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        if (confirming) {
            CircularProgressIndicator(modifier = Modifier.padding(horizontal = AppSpacing.md).size(AppIcons.md))
        } else {
            Button(onClick = onConfirm) { Text(text = stringResource(R.string.confirm)) }
        }
    }
}

/**
 * 导入时的「自定义分组」弹窗。
 *
 * 旧版是 `alert { DialogCustomGroupBinding.inflate(...) }`——`AutoCompleteTextView` +
 * `ThemeSwitch`（Add / Replace）的 View 弹窗。这里换成声明式：输入框 + 「追加到已有分组」勾选
 * + 已有分组的横向 chip（点一下填入，等价旧版的下拉补全，只是从「下拉列表」改成「平铺可点」）。
 *
 * @param groups 已有分组，点 chip 会把名字填进输入框
 * @param onConfirm 回传（分组名, 是否追加）；分组名为空即「不分组」
 */
@Composable
fun ImportGroupDialog(
    groups: List<String>,
    onConfirm: (name: String, append: Boolean) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var append by remember { mutableStateOf(false) }

    AlertDialog(
    onDismissRequest = onDismissRequest,
    title = {
        Text(text = stringResource(R.string.diy_edit_source_group), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.add_group),
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            )
                            Text(
                                text = stringResource(R.string.custom_group_summary),
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Checkbox(checked = append, onCheckedChange = { append = it })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.md), placeholder = { Text(text = stringResource(R.string.group_name)) })
                    if (groups.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.sm)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            groups.forEach { group ->
                                FilterChip(
                                    selected = group == name,
                                    onClick = { name = group },
                                    modifier = Modifier.padding(end = AppSpacing.xs),
                                    border = null,
                                    label = { Text(text = group, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
    },
    dismissButton = {
        TextButton(onClick = onDismissRequest) { Text(text = stringResource(R.string.cancel)) }
    },
    confirmButton = {
        Button(onClick = { onConfirm(name, append) }) { Text(text = stringResource(R.string.confirm)) }
    },
)
}
