@file:OptIn(ExperimentalMaterial3Api::class)

package io.legado.app.ui.about
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Text

import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.help.update.AppUpdate
import io.legado.app.model.Download
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.Markdown
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 应用更新对话框。
 *
 * 整页 Compose 化：原来是 `BaseDialogFragment(R.layout.dialog_update)` +
 * AppCompat Toolbar + XML 里的 TextView 交给 Markwon 渲染，菜单与「所有版本」列表
 * 还是 `AlertDialog.Builder.setItems`。现在标题栏、按钮、版本列表都是 Compose 组件，
 * 正文由 [Markdown] 呈现（Compose 原生渲染，表格/图片保真）。
 *
 * 数据仍从 `arguments` 取，`UpdateDialog(updateInfo)` 这个便捷构造不变。
 */
class UpdateDialog() : BaseComposeDialogFragment() {

    /**
     * 便利构造函数，用于传入更新信息自动构建参数
     */
    constructor(updateInfo: AppUpdate.UpdateInfo) : this() {
        arguments = Bundle().apply {
            putString("newVersion", updateInfo.tagName)
            putString("updateBody", updateInfo.updateLog)
            putString("url", updateInfo.downloadUrl)
            putString("name", updateInfo.fileName)
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    /** 「所有版本」列表，null = 没展开 */
    private val variantsState = mutableStateOf<List<AppUpdate.UpdateInfo>?>(null)

    @Composable
    override fun ComposeDialogContent() {
        UpdateContent(
            version = arguments?.getString("newVersion").orEmpty(),
            updateBody = arguments?.getString("updateBody"),
            downloadUrl = arguments?.getString("url"),
            fileName = arguments?.getString("name"),
            variants = variantsState.value,
            onDismiss = { dismissAllowingStateLoss() },
            onLoadVariants = {
                AppUpdate.giteeUpdate.getAllVariants(lifecycleScope)
                    .onSuccess { list ->
                        if (list.isEmpty()) {
                            requireContext().toastOnUi("没有其他版本")
                        } else {
                            variantsState.value = list
                        }
                    }
                    .onError { error ->
                        requireContext().toastOnUi(
                            "${requireContext().getString(R.string.check_update)}\n" +
                                error.localizedMessage,
                        )
                    }
            },
            onDismissVariants = { variantsState.value = null },
        )
    }
}

@Composable
private fun UpdateContent(
    version: String,
    updateBody: String?,
    downloadUrl: String?,
    fileName: String?,
    variants: List<AppUpdate.UpdateInfo>?,
    onDismiss: () -> Unit,
    onLoadVariants: () -> Unit,
    onDismissVariants: () -> Unit,
) {
    val context = LocalContext.current

    // 没有更新正文就没有可展示的内容，提示后关窗（与旧实现一致）
    LaunchedEffect(updateBody) {
        if (updateBody == null) {
            context.toastOnUi("没有数据")
            onDismiss()
        }
    }

    fun download(url: String, name: String) {
        Download.start(context, url, name)
        context.toastOnUi(R.string.download_start)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text(text = version, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            },
            actions = {
                IconButton(onClick = {
                    if (downloadUrl != null && fileName != null) {
                        download(downloadUrl, fileName)
                    }
                }, enabled = downloadUrl != null && fileName != null) {
                    Icon(imageVector = Icons.Outlined.Download, contentDescription = stringResource(R.string.action_download))
                }
                IconButton(onClick = onLoadVariants) {
                    Icon(imageVector = Icons.Outlined.List, contentDescription = stringResource(R.string.all_versions))
                }
            },
        )
        if (updateBody != null) {
            Markdown(
                markdown = updateBody,
                // 正文吃顶栏剩下的高度；fillMaxSize 会和顶栏叠加超出窗口
                modifier = Modifier
                    .weight(1f)
                    .padding(AppSpacing.lg),
            )
        }
    }

    variants?.let { list ->
        AlertDialog(
            onDismissRequest = onDismissVariants,
            title = {
                Text(text = stringResource(R.string.all_versions), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            },
            text = {
                // 版本列表走标准列表行 + 分隔线，不再裸 BasicText 铺点击
                ScrollArea(
                    modifier = Modifier.heightIn(max = 360.dp),
                    scrollbarOutset = AppSpacing.lg,
                ) {
                    list.forEachIndexed { index, variant ->
                        if (index > 0) {
                            HorizontalDivider()
                        }
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = variant.fileName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                Icon(imageVector = Icons.Outlined.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            trailingContent = {
                                Icon(imageVector = Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                interactionSource = null,
                                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                onClick = {
                                    onDismissVariants()
                                    download(variant.downloadUrl, variant.fileName)
                                }
                            ),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissVariants) { Text(text = stringResource(R.string.confirm)) }
            },
        )
    }
}
