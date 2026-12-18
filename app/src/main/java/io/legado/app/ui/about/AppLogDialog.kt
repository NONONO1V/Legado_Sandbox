@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.about
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import io.legado.app.ui.theme.appRadius
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.PlainTextDialog
import io.legado.app.ui.shwidget.highlightQuery
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.LogUtils
import io.legado.app.utils.setLayout
import java.util.Date
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.TopAppBar

/**
 * 应用运行时日志弹窗。
 *
 * 整页 Compose 化：原为 `BaseDialogFragment(R.layout.dialog_recycler_view)` +
 * AppCompat Toolbar + `RecyclerAdapter`，标题栏、搜索框、列表项全是 View 体系，
 * 接不住 M3 主题。现在外壳是原生顶栏 + 输入框 + `LazyColumn`，
 * 点开异常堆栈改用 [PlainTextDialog]（不再弹 `TextDialog`）。
 *
 * 数据仍是 [AppLog.logs] 的内存快照；清除后重新取一次。
 */
class AppLogDialog : BaseComposeDialogFragment() {

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    @Composable
    override fun ComposeDialogContent() {
        AppLogContent(onDismiss = { dismissAllowingStateLoss() })
    }
}

@Composable
private fun AppLogContent(onDismiss: () -> Unit) {

    var logs by remember { mutableStateOf(AppLog.logs) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<Pair<String, String>?>(null) }

    val visible = remember(logs, query) {
        val key = query.trim()
        if (key.isEmpty()) logs else logs.filter { it.second.contains(key, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
                title = { Text(text = stringResource(R.string.log), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                actions = {
                        IconButton(onClick = {
                                searching = !searching
                                if (!searching) query = ""
                            }) {
                            Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                        }
                        IconButton(onClick = {
                                AppLog.clear()
                                logs = AppLog.logs
                            }) {
                            Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = stringResource(R.string.clear))
                        }
                    },
            )
        if (searching) {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xs,
                    ), placeholder = { Text(text = stringResource(R.string.search)) })
        }
        // 过滤后一条都不剩：走统一空态，别留一片空白
        if (visible.isEmpty()) {
            run {
                val emptyModifier: Modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                val emptyIcon: (@Composable () -> Unit)? = {
                    Icon(imageVector = Icons.Outlined.SearchOff, contentDescription = null, modifier = Modifier.size(32.dp))
                }
                val emptyTitle: String? = stringResource(R.string.search_empty_title)
                val emptyDescription: String? = stringResource(R.string.search_empty_desc)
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
            // 顶栏与搜索框已占一部分高度，列表要吃剩下的（fillMaxSize 会让 Column 总高超限）
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(visible) { index, item ->
                    if (index > 0) {
                        HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                    }
                    LogRow(
                        time = LogUtils.logTimeFormat.format(Date(item.first)),
                        message = item.second,
                        query = query.trim(),
                        hasDetail = item.third != null,
                        onClick = {
                            item.third?.let {
                                detail = "Log" to it.stackTraceToString()
                            }
                        },
                    )
                }
            }
        }
    }

    detail?.let { (title, content) ->
        PlainTextDialog(
            title = title,
            content = content,
            onDismiss = { detail = null },
            monospace = true,
        )
    }
}

/** 单条日志：时间（等宽小字）+ 消息（正文，命中词高亮） */
@Composable
private fun LogRow(
    time: String,
    message: String,
    query: String,
    hasDetail: Boolean,
    onClick: () -> Unit,
) {

    val fonts = LocalAppFonts.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (hasDetail) {
                    Modifier
                        .clip(RoundedCornerShape(appRadius()))
                        .clickable(
                            interactionSource = null,
                            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            // 与列表项的行内边距对齐
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
    ) {
        Text(
            text = time,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.mono,
            ),
        )
        Text(
            text = highlightQuery(message, query),
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontFamily = fonts.mono),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
