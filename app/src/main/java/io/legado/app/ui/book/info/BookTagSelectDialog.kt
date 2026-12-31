package io.legado.app.ui.book.info

import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.help.book.BookTagHelper
import io.legado.app.help.book.BookTagManagement
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import io.legado.app.ui.widget.components.AppSearchBar
import io.legado.app.ui.widget.components.M3Input
import io.legado.app.ui.widget.components.AppLoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

private const val DialogWidthFraction = 0.9f
private const val DialogHeightFraction = 0.7f
private val DialogMaxWidth = 560.dp

/** 标签候选数据：当前书籍标签 + 可复用标签，一次在 IO 线程算完。 */
private data class TagOptions(
    val currentTags: List<String>,
    val reusableTags: List<String>,
)

/**
 * 设置书籍标签对话框（Compose）。
 *
 * 复用书架标签体系（[BookTagHelper] + [BookTagManagement]）：勾选已有标签 + 输入新标签，
 * 确认时合并写回宿主书籍的 customTag，宿主接口 [Callback] 不变。
 *
 * 旧版是 `BaseDialogFragment(dialog_book_tag_edit.xml)` + Toolbar + 代码生成的 CheckBox +
 * `NestedScrollView`（固定 0.4 屏高）+ 底部两个 TextView；本版用 [FragmentDialogSurface]
 * 与 [LazyColumn]，勾选状态改由声明式集合持有：过滤只影响可见项，隐藏项仍保留勾选。
 * 标签候选的 IO 加载从旧的 ViewModel + `execute().onFinally()` 回调换成 [produceState]，
 * 加载完成后只回填一次，避免异步结果盖掉用户已改的勾选。
 */
class BookTagSelectDialog() : BaseComposeDialogFragment() {

    constructor(customTag: String?) : this() {
        arguments = Bundle().apply {
            putString("customTag", customTag)
        }
    }

    val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val args = arguments
        if (args == null) {
            LaunchedEffect(Unit) { dismissAllowingStateLoss() }
            return
        }
        val customTag = remember(args) { args.getString("customTag") }
        val options by produceState<TagOptions?>(null, customTag) {
            value = withContext(Dispatchers.IO) {
                val current = BookTagHelper.parse(customTag)
                // 分组被删除后遗留的孤儿标签配置必须过滤，否则这里会一直出现无法删除的标签
                val validGroupIds = appDb.bookGroupDao.all.mapTo(HashSet()) { it.groupId }
                val configuredTags = BookTagManagement
                    .pruneUnknownGroups(AppConfig.bookshelfGroupTags, validGroupIds)
                    .values
                    .flatten()
                val bookTags = appDb.bookDao.allTagInfos.flatMap {
                    BookTagHelper.parse(it.customTag)
                }
                TagOptions(current, BookTagManagement.mergeTags(configuredTags, bookTags))
            }
        }

        val allTags = remember(options) {
            val data = options
            if (data == null) {
                emptyList()
            } else {
                BookTagManagement.mergeTags(data.currentTags, data.reusableTags)
            }
        }
        var newTagInput by rememberSaveable { mutableStateOf("") }
        var query by rememberSaveable { mutableStateOf("") }
        var selectedTags by remember { mutableStateOf(emptySet<String>()) }
        var inited by remember { mutableStateOf(false) }

        // 异步加载完成后只回填一次，之后用户改的勾选不再被覆盖
        LaunchedEffect(options) {
            val data = options ?: return@LaunchedEffect
            if (inited) return@LaunchedEffect
            inited = true
            val currentKeys = data.currentTags.map {
                it.lowercase(Locale.getDefault())
            }.toSet()
            selectedTags = BookTagManagement
                .mergeTags(data.currentTags, data.reusableTags)
                .filter { it.lowercase(Locale.getDefault()) in currentKeys }
                .toSet()
        }

        val visibleTags = remember(allTags, query) {
            val key = query.trim()
            allTags.filter { key.isEmpty() || it.contains(key, ignoreCase = true) }
        }
        val dismiss = { this@BookTagSelectDialog.dismissAllowingStateLoss() }
        val host = this@BookTagSelectDialog

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            heightFraction = DialogHeightFraction,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.set_book_tag),
            buttons = {
                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                    val selected = allTags.filter { it in selectedTags }
                    val newTags = BookTagHelper.parse(newTagInput)
                    host.callback?.setTags(BookTagManagement.mergeTags(selected, newTags))
                    dismiss()
                }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Text(
                text = stringResource(R.string.bookshelf_tag_new_label),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            M3Input(value = newTagInput, onValueChange = { newTagInput = it }, modifier = Modifier.fillMaxWidth(), placeholder = stringResource(R.string.bookshelf_tag_new_hint))
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Text(
                text = stringResource(R.string.book_tag_existing),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            AppSearchBar(
                query = query,
                onQueryChange = { query = it },
                hint = stringResource(R.string.bookshelf_tag_search_existing),
                contentPadding = PaddingValues(vertical = AppSpacing.sm),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (options == null) {
                    AppLoadingIndicator()
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                    ) {
                        items(visibleTags, key = { it.lowercase(Locale.getDefault()) }) { tag ->
                            val checked = tag in selectedTags
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedTags = if (checked) {
                                            selectedTags - tag
                                        } else {
                                            selectedTags + tag
                                        }
                                    }
                                    .padding(vertical = AppSpacing.xxs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedTags = if (checked) {
                                        selectedTags - tag
                                    } else {
                                        selectedTags + tag
                                    }
                                })
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = tag,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    interface Callback {

        fun setTags(tags: List<String>)
    }
}
