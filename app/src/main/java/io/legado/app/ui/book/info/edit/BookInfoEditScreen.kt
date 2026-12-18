@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.book.info.edit
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.ui.widget.components.navigationBarBottomInset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 书籍信息编辑页的表单。
 *
 * 旧布局 `activity_book_info_edit.xml` 是「封面 + 两个输入框 + 类型 Spinner +
 * 封面地址 + 三个描边文字按钮 + 简介」一整条竖向 LinearLayout，套在
 * `NoChildScrollNestedScrollView` 里。Compose 侧换成 [ScrollArea] + 输入框 /
 * 多行输入框 / 下拉选择框，三个文字按钮换成按钮的 Secondary 小号变体，
 * 放进 [FlowRow] 让长文案自动换行（旧版三个 `StrokeTextView` 在窄屏会挤出边界）。
 *
 * 与旧版的有意差别：
 * - 上半字段区（封面到封面按钮）放进 [ScrollArea] 并给它 `weight(1f, fill = false)`：
 *   内容少时按内容收起、不把简介挤到屏幕外，内容多时自身滚动（[ScrollArea] 自带
 *   上限约束，weight 只给它可用高度）。简介区在下方独立占满剩余高度，多行输入框
 *   用 `fillHeight` 把输入框撑到该高度，消除旧版简介只有三行、下方大片留白的观感。
 * - 顶栏菜单 `R.menu.book_info_edit` 只有一个「保存」项，改成顶栏常驻图标按钮，
 *   少一次溢出菜单点击；顶栏自带分割线，不补分隔线。
 * - 输入框从 TextInputLayout 的浮动 hint 改成 `placeholder`，项目输入框没有
 *   浮动标签变体；下拉选择框用 `label` 槽保留旧「类型：」那一行的说明。
 * - 键盘避让从 `setOnApplyWindowInsetsListenerCompat` 手改 `bottomPadding`
 *   换成外层 [imePadding]；滚动区底部补 [navigationBarBottomInset]。
 * - 封面走 [AppBookCover]，取图身份与 `CoverImageView.load(book, false)` 一致
 *   （`galleryIdentity = bookUrl`、`sourceOrigin = origin`）；因为 `Book` 是可变实体，
 *   用 `key(coverVersion)` 强制重建，见 [BookInfoEditUiState.coverVersion]。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookInfoEditScreen(
    state: BookInfoEditUiState,
    onNameChange: (String) -> Unit,
    onAuthorChange: (String) -> Unit,
    onTypeChange: (Int) -> Unit,
    onCoverUrlChange: (String) -> Unit,
    onIntroChange: (String) -> Unit,
    onSelectCoverClick: () -> Unit,
    onChangeCoverSourceClick: () -> Unit,
    onRefreshCoverClick: () -> Unit,
    onSaveClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var typeExpanded by remember { mutableStateOf(false) }
    val bookTypes = stringArrayResource(R.array.book_type)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.book_info_edit), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                                IconButton(onClick = onBackClick) {
                                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                }
                            },
                    actions = {
                                IconButton(onClick = onSaveClick) {
                                    Icon(imageVector = Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
                                }
                            },
                )
        },
    ) { paddingValues ->
        if (!state.loaded) {
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(paddingValues).imePadding()) {
                // 上半字段区：按内容高度并可自身滚动，最多占满分配到的高度
                ScrollArea(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        top = AppSpacing.md,
                        end = AppSpacing.lg,
                    ),
                ) {
                    Row {
                        key(state.coverVersion) {
                            AppBookCover(
                                name = state.coverName,
                                author = state.coverAuthor,
                                coverPath = state.coverPath,
                                galleryIdentity = state.bookUrl,
                                contentDescription = stringResource(R.string.img_cover),
                                sourceOrigin = state.coverOrigin,
                                modifier = Modifier.width(90.dp).height(130.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(value = state.name, onValueChange = onNameChange, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.book_name)) })
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            OutlinedTextField(value = state.author, onValueChange = onAuthorChange, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.author)) })
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    M3Select(
                        value = bookTypes.getOrElse(state.typeIndex) { bookTypes[0] },
                        expanded = typeExpanded,
                        onExpandedChange = { typeExpanded = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { FieldLabel(stringResource(R.string.book_type)) },
                    ) {
                        for (index in bookTypes.indices) {
                            DropdownMenuItem(text = { Text(bookTypes[index]) }, leadingIcon = { RadioButton(selected = index == state.typeIndex, onClick = {}) }, onClick = { onTypeChange(index) })
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    OutlinedTextField(value = state.coverUrl, onValueChange = onCoverUrlChange, modifier = Modifier.fillMaxWidth(), singleLine = false, maxLines = 3, placeholder = { Text(text = stringResource(R.string.cover_path)) })
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        FilledTonalButton(onClick = onSelectCoverClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.select_local_image)) }
                        FilledTonalButton(onClick = onChangeCoverSourceClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.change_cover_source)) }
                        FilledTonalButton(onClick = onRefreshCoverClick, modifier = Modifier.height(32.dp)) { Text(text = stringResource(R.string.refresh_cover)) }
                    }
                }

                // 简介区：独占剩余高度，输入框纵向填满，消除下方大片留白
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(
                            start = AppSpacing.lg,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.lg + navigationBarBottomInset,
                        ),
                ) {
                    // 上半字段区末尾原有的 Spacer 在拆成两个区块时丢失，补回来，
                    // 否则「内容简介」会贴住封面按钮行的下沿
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    FieldLabel(stringResource(R.string.book_intro))
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    OutlinedTextField(
                        value = state.intro,
                        onValueChange = onIntroChange,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        placeholder = { Text(text = stringResource(R.string.book_intro)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
}
