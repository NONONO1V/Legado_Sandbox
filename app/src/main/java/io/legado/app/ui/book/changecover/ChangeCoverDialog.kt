package io.legado.app.ui.book.changecover

import io.legado.app.ui.theme.appRadius
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.config.AppConfig
import androidx.compose.material3.ripple
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppBookCover
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh

private const val DialogWidthFraction = 0.95f
private const val DialogHeightFraction = 0.9f
private val DialogMaxWidth = 960.dp
private const val CoverGridColumns = 3

/** 默认封面项的哨兵 coverUrl，宿主据此把 customCoverUrl 复位成默认封面。 */
private const val UseDefaultCover = "use_default_cover"

/**
 * 换封面（Compose）。
 *
 * 旧版是 `BaseDialogFragment(dialog_change_cover.xml)` + Toolbar 菜单 + 2dp 扫描进度条 +
 * `RecyclerView`（3 列 CoverAdapter）；本版用 [FragmentDialogSurface] +
 * [LazyVerticalGrid]，菜单换标题栏图标按钮，进度提示换加载圈，封面卡片走
 * [AppBookCover]（与发现页网格同一套取图口径）。
 *
 * 数据层 [ChangeCoverViewModel] 完全不变：`dataFlow` 仍是带 `conflate` + `delay(1000)`
 * 节流的冷流，`searchStateData` 仍驱动开始/停止/继续三态；宿主 [CallBack] 接口不变。
 */
class ChangeCoverDialog() : BaseComposeDialogFragment() {

    constructor(name: String, author: String) : this() {
        arguments = Bundle().apply {
            putString("name", name)
            putString("author", author)
        }
    }

    private val callBack: CallBack? get() = activity as? CallBack
    private val viewModel: ChangeCoverViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 基类的 onFragmentCreated 是 final；dataFlow 首帧订阅就会按 name/author
        // 查缓存并起搜索，参数必须在组合订阅之前灌好
        arguments?.let { viewModel.initData(it) }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val lifecycleOwner = LocalLifecycleOwner.current
        val host = this@ChangeCoverDialog
        var covers by remember { mutableStateOf(emptyList<SearchBook>()) }
        var searchState by remember { mutableIntStateOf(0) }
        // 搜索分组：与「搜索结果」页共用 AppConfig.searchGroup，切组后按组重建书源池
        var groups by remember { mutableStateOf(emptyList<String>()) }
        var searchGroup by remember { mutableStateOf(AppConfig.searchGroup) }
        var groupMenuExpanded by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            appDb.bookSourceDao.flowEnabledGroups().conflate().collect {
                groups = it
            }
        }

        DisposableEffect(viewModel, lifecycleOwner) {
            val observer = Observer<Int> { state -> searchState = state }
            viewModel.searchStateData.observe(lifecycleOwner, observer)
            onDispose { viewModel.searchStateData.removeObserver(observer) }
        }

        LaunchedEffect(Unit) {
            host.lifecycle.currentStateFlow.first {
                it.isAtLeast(Lifecycle.State.STARTED)
            }
            viewModel.dataFlow.conflate().collect {
                covers = it
                // 与旧版一致：配合 conflate 节流，避免高频 emit 反复重排网格
                delay(1000)
            }
        }

        val dismiss = { host.dismissAllowingStateLoss() }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            heightFraction = DialogHeightFraction,
            maxWidth = DialogMaxWidth,
            contentPadding = PaddingValues(AppSpacing.md),
            title = stringResource(R.string.change_cover_source),
            titleActions = {
                if (searchState == 1) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                }
                Box {
                    IconButton(onClick = { groupMenuExpanded = true }) {
                        Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = stringResource(R.string.group))
                    }
                    DropdownMenu(expanded = groupMenuExpanded, onDismissRequest = { groupMenuExpanded = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.all_source)) }, leadingIcon = { RadioButton(selected = searchGroup.isEmpty(), onClick = {}) }, onClick = {
                                searchGroup = ""
                                AppConfig.searchGroup = ""
                                viewModel.changeGroupSearch()
                            })
                        groups.forEach { group ->
                            DropdownMenuItem(text = { Text(group) }, leadingIcon = { RadioButton(selected = group == searchGroup, onClick = {}) }, onClick = {
                                    searchGroup = group
                                    AppConfig.searchGroup = group
                                    viewModel.changeGroupSearch()
                                })
                        }
                    }
                }
                IconButton(onClick = { viewModel.startOrStopSearch() }) {
                    Icon(imageVector = when (searchState) {
                            1 -> Icons.Outlined.CheckBoxOutlineBlank
                            2 -> Icons.Outlined.PlayArrow
                            else -> Icons.Outlined.Refresh
                        },
                        contentDescription = stringResource(
                            when (searchState) {
                                1 -> R.string.stop
                                2 -> R.string.resume
                                else -> R.string.refresh
                            },
                        ),)
                }
            },
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(CoverGridColumns),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                items(
                    items = covers,
                    key = { it.originName + "|" + it.coverUrl.orEmpty() },
                ) { item ->
                    CoverItem(
                        book = item,
                        onClick = {
                            host.callBack?.coverChangeTo(item.coverUrl.orEmpty())
                            dismiss()
                        },
                    )
                }
            }
        }
    }

    interface CallBack {
        fun coverChangeTo(coverUrl: String)
    }
}

@Composable
private fun CoverItem(book: SearchBook, onClick: () -> Unit) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(appRadius()))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(AppSpacing.xs),
    ) {
        AppBookCover(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f / AppDimens.BOOK_COVER_ASPECT),
            name = book.name,
            author = book.author,
            // 默认封面项传空路径，让占位/默认封面自己接管，不把哨兵值当图片 URL 请求
            coverPath = book.coverUrl?.takeUnless { it == UseDefaultCover },
            galleryIdentity = listOf(
                book.bookUrl,
                book.origin,
                book.name,
                book.author,
            ).joinToString("|"),
            contentDescription = book.name,
            sourceOrigin = book.origin,
            loadOnlyWifi = false,
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Text(
            text = book.originName,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
