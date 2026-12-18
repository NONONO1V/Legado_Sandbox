package io.legado.app.ui.rss.favorites

import androidx.compose.material3.Button
import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssStar
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width

private val DialogWidthRatio = 0.9f
private val DialogMaxWidth = 560.dp
private val DialogMaxHeightRatio = 0.85f

/**
 * 收藏编辑（Compose）。
 *
 * 旧版 `dialog_rss_favorite_config.xml` 与书签编辑共用一套「整屏 FrameLayout + 居中卡片 +
 * 底部 Flexbox 三按钮」排版，这里同样收口到 [FragmentDialogSurface] + 标准操作按钮，
 * 删除放 `titleActions`（按钮 Ghost + `destructiveText`），并补一次删除确认。
 *
 * 两个构造入口只传 `title` / `group` 字符串，回调仍是 [Callback] 给宿主
 * （`ReadRssActivity` / `VideoPlayerActivity`）。「输入留白则保留原值、不写成空串」的
 * 旧语义用 remembers 起来的原值兜底；原值本身为 null 时继续传 null。
 */
class RssFavoritesDialog() : BaseComposeDialogFragment() {

    constructor(rssArticle: RssArticle) : this() {
        arguments = Bundle().apply {
            putString("title", rssArticle.title)
            putString("group", rssArticle.group)
        }
    }

    constructor(rssStar: RssStar) : this() {
        arguments = Bundle().apply {
            putString("title", rssStar.title)
            putString("group", rssStar.group)
        }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    @Composable
    override fun ComposeDialogContent() {
        val args = arguments
        if (args == null) {
            LaunchedEffect(Unit) {
                this@RssFavoritesDialog.dismissAllowingStateLoss()
            }
            return
        }

        val originTitle = remember { args.getString("title") }
        val originGroup = remember { args.getString("group") }
        var title by rememberSaveable { mutableStateOf(originTitle.orEmpty()) }
        var group by rememberSaveable { mutableStateOf(originGroup.orEmpty()) }
        var confirmDelete by rememberSaveable { mutableStateOf(false) }
        val dismiss = { this@RssFavoritesDialog.dismissAllowingStateLoss() }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthRatio,
            maxWidth = DialogMaxWidth,
            maxHeightFraction = DialogMaxHeightRatio,
            title = stringResource(R.string.favorite),
            titleActions = {
                TextButton(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            },
            buttons = {
                                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        this@RssFavoritesDialog.callback?.updateFavorite(
                            title.takeIf { it.isNotBlank() } ?: originTitle,
                            group.takeIf { it.isNotBlank() } ?: originGroup,
                        )
                        dismiss()
                    }) {
                    Text(text = stringResource(R.string.confirm))
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.title)) })
                Spacer(modifier = Modifier.height(AppSpacing.md))
                OutlinedTextField(value = group, onValueChange = { group = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.group_name)) })
            }
        }

        if (confirmDelete) {
                        AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(text = stringResource(R.string.delete)) },
                text = { Text(text = stringResource(R.string.sure_del)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                                confirmDelete = false
                                this@RssFavoritesDialog.callback?.deleteFavorite()
                                dismiss()
                                },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = stringResource(R.string.delete))
                    }
                },
            )
        }
    }

    interface Callback {

        fun updateFavorite(title: String?, group: String?)

        fun deleteFavorite()

    }
}
