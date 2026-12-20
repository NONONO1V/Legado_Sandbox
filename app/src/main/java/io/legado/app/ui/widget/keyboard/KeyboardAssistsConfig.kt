package io.legado.app.ui.widget.keyboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.KeyboardAssist
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding

private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.9f
private val DialogMaxWidth = 560.dp

/** 新增 / 编辑一条辅助按键；`original == null` 表示新增 */
private data class KeyEditor(val original: KeyboardAssist?)

/**
 * 辅助按键配置（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_recycler_view.xml)` + Toolbar + `RecyclerAdapter` +
 * `ItemTouchHelper` 拖拽 + `alert` 双输入框 + 命令式 `NumberPickerDialog`。现在外壳换成
 * [FragmentDialogSurface]，列表用 `sh.calvin.reorderable` 的 `ReorderableItem` 长按拖拽，
 * 编辑改成声明式弹窗（原生 AlertDialog）。
 *
 * 数据层原样保留：`keyboardAssistsDao.flowAll` 取全部按键、新增取 `maxSerialNo + 1`、
 * 编辑走「先删后插」、拖拽松手后按行号重排 `serialNo` 再 `update`。
 * `key` / `value` 两个字段名沿用旧版字面量，不是界面文案。
 *
 * 「每行几个 / 显示几行」那项设置已随单行横滑排布一起删掉（见 `KeyboardToolPop`）：
 * 按键按文字宽度排、超出左右滑，行数不再是可调配项。
 */
class KeyboardAssistsConfig : BaseComposeDialogFragment() {

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        var assists by remember { mutableStateOf(emptyList<KeyboardAssist>()) }
        var localAssists by remember(assists) { mutableStateOf(assists) }
        var editor by remember { mutableStateOf<KeyEditor?>(null) }
        val scope = rememberCoroutineScope()
        val lazyListState = rememberLazyListState()

        LaunchedEffect(Unit) {
            appDb.keyboardAssistsDao.flowAll.catch {
                AppLog.put("辅助按键配置获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                assists = it
            }
        }

        val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
            localAssists = localAssists.toMutableList().apply {
                if (isEmpty()) return@apply
                val fromIndex = from.index.coerceIn(0, lastIndex)
                val toIndex = to.index.coerceIn(0, lastIndex)
                if (fromIndex in indices && toIndex in indices) {
                    add(toIndex, removeAt(fromIndex))
                }
            }
        }
        LaunchedEffect(reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging &&
                localAssists.map { it.key } != assists.map { it.key }
            ) {
                val reordered = localAssists.mapIndexed { index, item ->
                    item.copy(serialNo = index + 1)
                }
                scope.launch(IO) {
                    appDb.keyboardAssistsDao.update(*reordered.toTypedArray())
                }
            }
        }

        FragmentDialogSurface(
            onDismiss = { this@KeyboardAssistsConfig.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            heightFraction = DialogHeightRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.assists_key_config),
            titleActions = {
                IconButton(onClick = { editor = KeyEditor(null) }) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add))
                }
            },
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (localAssists.isEmpty()) {
                    run {
                        val emptyModifier: Modifier = Modifier.fillMaxSize()
                        val emptyIcon: (@Composable () -> Unit)? = null
                        val emptyTitle: String? = stringResource(R.string.empty)
                        val emptyDescription: String? = null
                        val emptyTitleColor: Color? = null
                        val emptyActions: (@Composable () -> Unit)? = null
                        Column(
                            modifier = emptyModifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (emptyIcon != null) {
                                Box(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                                    emptyIcon()
                                }
                            }
                            if (emptyTitle != null) {
                                Text(
                                    text = emptyTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                                    color = emptyTitleColor ?: MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (emptyTitle != null && emptyDescription != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.sm))
                            }
                            if (emptyDescription != null) {
                                Text(
                                    text = emptyDescription,
                                    style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (emptyActions != null) {
                                Spacer(modifier = Modifier.height(AppSpacing.lg))
                                emptyActions()
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(localAssists, key = { it.key }) { assist ->
                            ReorderableItem(reorderableState, key = assist.key) { isDragging ->
                                KeyRow(
                                    assist = assist,
                                    onEdit = { editor = KeyEditor(assist) },
                                    onDelete = {
                                        scope.launch(IO) {
                                            appDb.keyboardAssistsDao.delete(assist)
                                        }
                                    },
                                    dragModifier = Modifier
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .longPressDraggableHandle(),
                                )
                            }
                        }
                    }
                }
            }
        }

        editor?.let { keyEditor ->
            var keyText by remember(keyEditor) {
                mutableStateOf(keyEditor.original?.key.orEmpty())
            }
            var valueText by remember(keyEditor) {
                mutableStateOf(keyEditor.original?.value.orEmpty())
            }
            AlertDialog(
                onDismissRequest = { editor = null },
                title = {
                    Text(
                        text = stringResource(
                            if (keyEditor.original == null) R.string.add else R.string.edit,
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                    )
                },
                text = {
                    OutlinedTextField(value = keyText, onValueChange = { keyText = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = "key") })
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    OutlinedTextField(value = valueText, onValueChange = { valueText = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = "value") })
                },
                dismissButton = {
                    TextButton(onClick = { editor = null }) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val original = keyEditor.original
                            scope.launch(IO) {
                                val assist = KeyboardAssist(key = keyText, value = valueText)
                                if (original == null) {
                                    assist.serialNo = appDb.keyboardAssistsDao.maxSerialNo + 1
                                    appDb.keyboardAssistsDao.insert(assist)
                                } else {
                                    assist.serialNo = original.serialNo
                                    appDb.keyboardAssistsDao.delete(original)
                                    appDb.keyboardAssistsDao.insert(assist)
                                }
                            }
                            editor = null
                        },
                        enabled = keyText.isNotBlank(),
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }
    }
}

/** 一行辅助按键：拖拽手柄 + 名称（点名称进编辑）+ 删除；旧版整行可点，这里收窄到名称 */
@Composable
private fun KeyRow(
    assist: KeyboardAssist,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = AppSpacing.xs)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = Icons.Outlined.DragIndicator, contentDescription = null, modifier = dragModifier.size(AppIcons.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = assist.key,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(appRadius()))
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                    onClick = onEdit,
                ),
        )
        IconButton(onClick = onDelete) {
            Icon(imageVector = Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
        }
    }
}
