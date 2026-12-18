package io.legado.app.ui.book.storage.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp

/**
 * 缓存列表底部的批量操作栏（上传全部 / 删除全部）
 *
 * 底部要在导航条之上；两项等宽平分
 */
@Composable
fun CacheBatchBar(
    enabled: Boolean,
    onUploadAll: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AppDimens.screenPadding,
                end = AppDimens.screenPadding,
                bottom = AppDimens.screenPadding + navigationBarBottomInset,
            ),
    ) {
        BatchActionButton(
            text = stringResource(R.string.cache_manage_upload_all),
            onClick = onUploadAll,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(AppDimens.manageActionSpacing))
        BatchActionButton(
            text = stringResource(R.string.cache_manage_delete_all),
            onClick = onDeleteAll,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 整行铺满的批量按钮。
 *
 * 走按钮的 secondary 变体：高度 / 圆角 / 文字色都由主题槽位决定，
 * 不再各自拼 `Surface + Text`。
 */
@Composable
fun BatchActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // 统计页的「清空全部」是整行按钮；底部批量栏里的两个按钮靠外层 weight 等分，
    // fillMaxWidth 在这里与外层权重叠加不冲突
    FilledTonalButton(onClick = onClick, modifier = modifier.fillMaxWidth().height(36.dp), enabled = enabled) { Text(text) }
}
