package io.legado.app.ui.rss.article

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.entities.RssReadRecord
import io.legado.app.ui.rss.read.ReadRss
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.highlightQuery
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.SearchHighlightUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip

private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.8f
private val DialogMaxWidth = 560.dp

/**
 * RSS 阅读记录（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_recycler_view.xml)` + `RecyclerAdapter` +
 * Toolbar 里的 `SearchView` / `alert` 清空确认。UI 换成 [FragmentDialogSurface] +
 * `LazyColumn`，逻辑层原样保留：[RssSortViewModel] 取记录、按标题与进度过滤、
 * [ReadRss.readRss] 打开文章、清空走二次确认。
 *
 * 原先的硬编码 `SearchView` 改为标题栏搜索按钮 + 输入框，清空从菜单项改为
 * 标题栏图标；命中词高亮从 `Spanned` 换成 `highlightQuery` 的 `AnnotatedString`。
 * `origin` 改走 arguments，进程重建后仍能按原订阅源过滤。
 */
class ReadRecordDialog() : BaseComposeDialogFragment() {

    constructor(origin: String?) : this() {
        arguments = Bundle().apply {
            putString("origin", origin)
        }
    }

    private val viewModel by viewModels<RssSortViewModel>()
    private var origin: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        origin = arguments?.getString("origin")
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        var records by remember {
            mutableStateOf(this@ReadRecordDialog.viewModel.getRecords(this@ReadRecordDialog.origin))
        }
        var searching by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var showClearConfirm by remember { mutableStateOf(false) }

        val visible = remember(records, query) {
            SearchHighlightUtils.filterList(records, query) { record, key ->
                record.title?.contains(key, ignoreCase = true) == true ||
                    record.record?.contains(key, ignoreCase = true) == true
            }
        }

        FragmentDialogSurface(
            onDismiss = { this@ReadRecordDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            heightFraction = DialogHeightRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.read_record),
            titleActions = {
                IconButton(onClick = {
                    searching = !searching
                    if (!searching) query = ""
                }) {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = stringResource(R.string.search))
                }
                IconButton(onClick = { showClearConfirm = true }) {
                    Icon(imageVector = Icons.Outlined.FormatClear, contentDescription = stringResource(R.string.clear))
                }
            },
        ) {
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.sm),
                    placeholder = { Text(text = stringResource(R.string.search)) },
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (visible.isEmpty()) {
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
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(visible) { _, record ->
                            ReadRecordRow(
                                title = record.title.orEmpty(),
                                progress = record.record.orEmpty(),
                                query = query,
                                onClick = {
                                    this@ReadRecordDialog.openRecord(record)
                                    this@ReadRecordDialog.dismissAllowingStateLoss()
                                },
                            )
                        }
                    }
                }
            }
        }

        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = { Text(text = stringResource(R.string.draw)) },
                text = {
                    Text(
                        text = stringResource(R.string.sure_del) + "\n" +
                            this@ReadRecordDialog.viewModel.countRecords(this@ReadRecordDialog.origin) +
                            " " + stringResource(R.string.read_record),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            this@ReadRecordDialog.viewModel.deleteAllRecord(this@ReadRecordDialog.origin)
                            records = emptyList()
                            showClearConfirm = false
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = stringResource(R.string.confirm))
                    }
                },
            )
        }
    }

    private fun openRecord(record: RssReadRecord) {
        ReadRss.readRss(activity as AppCompatActivity, record)
    }
}

/** 一条阅读记录：标题 + 阅读进度，命中搜索词时两段都高亮；整行可点开文章 */
@Composable
private fun ReadRecordRow(
    title: String,
    progress: String,
    query: String,
    onClick: () -> Unit,
) {
    val fonts = LocalAppFonts.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = AppSpacing.xs)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            ),
    ) {
        Text(
            text = highlightQuery(title, query),
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface).copy(fontFamily = fonts.body),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = highlightQuery(progress, query),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = fonts.body,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
