package io.legado.app.ui.main.explore

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.help.source.exploreKinds
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

private const val KeySourceUrl = "sourceUrl"
private const val KeySourceName = "sourceName"
private const val DialogWidthFraction = 0.9f
private const val DialogHeightFraction = 0.8f
private val DialogMaxWidth = 560.dp

/**
 * 发现分类查询对话框：显示某个书源的全部发现分类，支持按标题搜索过滤。
 *
 * 旧版是 `BaseDialogFragment(dialog_explore_kind_query.xml)` + Toolbar 内嵌 SearchView +
 * `RotateLoading` / `tv_empty` 三态 + RecyclerView 适配器，靠 `Coroutine.async` 的
 * `onSuccess` / `onFinally` 回填；本版统一到 [BaseComposeDialogFragment] +
 * [FragmentDialogSurface]（0.9 宽 / 0.8 高 / 560dp 上限，对应旧 `setLayout(0.9f, 0.8f)`），
 * 加载态用 [produceState] 的 `null` 表示未完成并渲染加载圈，空态用
 * [EmptyContent] 接住 `R.string.no_explore_kind`，过滤改为从全量列表派生的纯函数。
 *
 * `exploreKinds()` 是 suspend 扩展、内部已切 IO；这里仍在 [withContext] 里取数，
 * 并顺手修掉旧版「解析抛异常时加载圈永不消失」的缺陷（异常记 [AppLog] 并降级空列表）。
 * 宿主由 Activity 直接拉起、上级 Fragment 为空，回调按 `parentFragment → activity`
 * 顺序解析，接口 [OnKindSelected] 与 `MainActivity.openExplore` 一律不动。
 */
class ExploreKindQueryDialog() : BaseComposeDialogFragment() {

    /**
     * 选中某个分类后的回调。
     * 发现页 Compose 化后不再是 RecyclerView 适配器的 CallBack，宿主实现这个窄接口即可。
     */
    fun interface OnKindSelected {
        fun openExplore(sourceUrl: String, title: String, exploreUrl: String?)
    }

    private var sourceUrl: String = ""
    private var sourceName: String = ""

    private val callBack: OnKindSelected?
        get() = (parentFragment as? OnKindSelected) ?: (activity as? OnKindSelected)

    constructor(sourceUrl: String, sourceName: String) : this() {
        arguments = Bundle().apply {
            putString(KeySourceUrl, sourceUrl)
            putString(KeySourceName, sourceName)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // onFragmentCreated 在 Compose 基类里是 final，arguments 必须在组合订阅前读出来
        sourceUrl = arguments?.getString(KeySourceUrl).orEmpty()
        sourceName = arguments?.getString(KeySourceName).orEmpty()
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        val host = this@ExploreKindQueryDialog
        val dismiss = { host.dismiss() }
        val currentSourceUrl = host.sourceUrl
        var query by rememberSaveable { mutableStateOf("") }

        // null = 还在加载；空列表 = 加载完但确实没有分类，两者不能混成一个状态
        val kinds: List<ExploreKind>? by produceState<List<ExploreKind>?>(null, currentSourceUrl) {
            value = try {
                withContext(IO) {
                    appDb.bookSourceDao.getBookSource(currentSourceUrl)?.exploreKinds()
                        ?: emptyList()
                }
            } catch (e: Exception) {
                AppLog.put("发现分类查询失败\n${e.localizedMessage}", e)
                emptyList<ExploreKind>()
            }
        }

        val filtered = remember(kinds, query) {
            val all = kinds.orEmpty()
            if (query.isBlank()) {
                all
            } else {
                all.filter { it.title.contains(query, ignoreCase = true) }
            }
        }

        FragmentDialogSurface(
            onDismiss = dismiss,
            widthFraction = DialogWidthFraction,
            heightFraction = DialogHeightFraction,
            maxWidth = DialogMaxWidth,
            title = host.sourceName,
        ) {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), leadingIcon = {
                Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
            }, placeholder = { Text(text = stringResource(R.string.search)) })
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            when {
                kinds == null -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                filtered.isEmpty() -> {
                    run {
                        val emptyModifier: Modifier = Modifier.weight(1f)
                        val emptyIcon: (@Composable () -> Unit)? = null
                        val emptyTitle: String? = stringResource(R.string.no_explore_kind)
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
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        itemsIndexed(filtered, key = { index, _ -> index }) { index, kind ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = kind.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                                    interactionSource = null,
                                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                                    onClick = {
                                        val url = kind.url?.takeIf { it.isNotBlank() }
                                        if (url != null) {
                                            host.callBack?.openExplore(
                                                currentSourceUrl,
                                                kind.title,
                                                url,
                                            )
                                            host.dismiss()
                                        }
                                    }
                                ),
                            )
                            if (index < filtered.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = AppSpacing.lg))
                            }
                        }
                    }
                }
            }
        }
    }
}
