@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.autoTask
import androidx.compose.material3.ExperimentalMaterial3Api

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

/**
 * 定时任务调试页。
 *
 * 上游是 `VMBaseActivity` + `ActivityAutoTaskDebugBinding` + `AutoTaskDebugAdapter`
 * （`ItemLogBinding` 已随 View 清理删除）。这里整页 Compose 化：日志列表用
 * [LazyColumn]，loading 用加载圈，[AutoTaskDebugViewModel] 的数据与执行链路原样复用。
 *
 * 对外契约不变：[startIntent] 的签名与 `taskId` extra 都保持原样。
 */
class AutoTaskDebugActivity : BaseComposeActivity() {

    companion object {
        private const val EXTRA_TASK_ID = "taskId"

        fun startIntent(context: Context, id: String): Intent {
            return Intent(context, AutoTaskDebugActivity::class.java).apply {
                putExtra(EXTRA_TASK_ID, id)
            }
        }
    }

    private val viewModel by viewModels<AutoTaskDebugViewModel>()

    /** 日志在组合外持有：ViewModel 的回调在 Composable 之外触发，写这里才能触发重组。 */
    private val logs = mutableStateListOf<String>()
    private var running by mutableStateOf(false)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.observe { _, msg ->
            logs.add(msg)
        }
        viewModel.init(intent.getStringExtra(EXTRA_TASK_ID)) {
            startDebug()
        }
    }

    private fun startDebug() {
        logs.clear()
        viewModel.startDebug(
            { running = true },
            {
                toastOnUi(R.string.auto_task_no_task)
                running = false
            },
        )
    }

    @Composable
    override fun ComposeContent() {
        val listState = rememberLazyListState()
        // 每收到一条日志就滚到底部（与旧版 adapter.addItem 后 scrollToPosition 等价）
        LaunchedEffect(logs.size) {
            if (logs.isNotEmpty()) {
                listState.animateScrollToItem(logs.size - 1)
            }
        }

        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.auto_task_debug), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                                }
                            },
                )
            if (running) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(
                    horizontal = AppSpacing.md,
                    vertical = AppSpacing.sm,
                ),
            ) {
                items(logs) { msg ->
                    Text(text = msg, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface))
                }
            }
        }
    }
}
