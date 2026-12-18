package io.legado.app.ui.file.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppIcons
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.navigationBarBottomInset
import java.io.File
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip

/**
 * 文件列表
 *
 * 纯文本行列表（theme-styles.md §7.12.1）：每行一张行级卡 [shListCard]，左右边距与
 * 行间距由卡片自带，列表只补底部导航栏 inset、**不叠** `verticalArrangement`。
 * 原来这页是「裸 LazyColumn + 裸 Row」的遗留直排形态，本次并入管理页统一容器。
 *
 * 使用 LazyColumn 实现滚动列表
 */
@Composable
fun FileList(
    files: List<File>,
    currentDir: File?,
    onFileClick: (File) -> Unit,
    onFileLongClick: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = navigationBarBottomInset),
    ) {
        items(files, key = { it.absolutePath }) { file ->
            FileItem(
                file = file,
                isParentDir = file == currentDir,
                onClick = { onFileClick(file) },
                onLongClick = { onFileLongClick(file) },
            )
        }
    }
}

/**
 * 单个文件项
 * 显示图标 + 文件名
 * 图标类型：上级目录(..)、文件夹、普通文件（Lucide 图标，禁止手写 Bitmap 解码 theme-styles.md §7.3）
 * 触控目标：行高不低于 48dp（accessibility.md §15.3）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileItem(
    file: File,
    isParentDir: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // 根据类型选择图标与语义色
    val (icon, tint) = when {
        isParentDir -> Icons.AutoMirrored.Outlined.Undo to MaterialTheme.colorScheme.onSurfaceVariant // 返回上级图标
        file.isDirectory -> Icons.Outlined.Folder to MaterialTheme.colorScheme.primary // 文件夹图标
        // 普通文件用 Description：与 java.io.File 同名的 Icons.Outlined.InsertDriveFile 会撞名，
        // 且 Description（带行文档的轮廓）更贴近原 InsertDriveFile 的语义
        else -> Icons.Outlined.Description to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 外边距 → 圆角裁剪 → 卡片底色 → 点击层 → 内边距。
            // 点击层必须落在 clip 之内、内边距之外，ripple 才能铺满整张圆角卡片；
            // 若放在内边距之后，ripple 边界会缩成内容区方角矩形，与卡片圆角脱节。
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(AppIcons.lg), tint = tint)

        Spacer(modifier = Modifier.width(AppSpacing.sm))

        Text(
            text = if (isParentDir) ".." else file.name,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}
