package io.legado.app.ui.book.import.remote

import android.os.Bundle
import android.view.View
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.Server
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.shwidget.FragmentDialogSurface
import io.legado.app.ui.shwidget.setupFragmentDialogWindow
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.GSON
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
private const val DialogWidthRatio = 0.9f
private const val DialogHeightRatio = 0.8f
private val DialogMaxWidth = 560.dp

/**
 * 新增 / 编辑一台 WebDav 服务器（Compose）。
 *
 * 原来是 `BaseDialogFragment(dialog_webdav_server.xml)` + Toolbar 保存菜单 +
 * Spinner + Flexbox 里动态 inflate 三个 `ItemSourceEditBinding`。UI 换成
 * [FragmentDialogSurface] + [ScrollArea] + 四个输入框，逻辑层原样保留：
 * `id` 从 arguments 读取、新建时构造 [Server]、config 仍是 `url` / `username` /
 * `password` 三键 JSON，保存走 [ServerConfigViewModel.save] 的先删后插。
 *
 * 按 Compose 原生写法做了几处收敛：类型 Spinner 只有 WEBDAV 一项，改为固定写
 * [Server.TYPE.WEBDAV] 不再渲染下拉；三个字段名 hint 换成 `web_dav_url` /
 * `web_dav_account` / `web_dav_pw` 现成文案；密码框走 `isPassword`；
 * 保存从顶栏图标改为 标准操作按钮 并补上取消；读配置用 `optString` 容错，
 * 缺键不再抛异常。表单四字段用 `rememberSaveable` 跨重建保留。
 *
 * `ServerConfigViewModel.init` 的回调式加载（旋转屏重建时 `mServer` 非空即直接
 * return，界面拿不到回填）已由本页的 `produceState` 取代，ViewModel 只保留 save。
 */
class ServerConfigDialog() : BaseComposeDialogFragment() {

    constructor(id: Long) : this() {
        arguments = Bundle().apply {
            putLong("id", id)
        }
    }

    private val viewModel by viewModels<ServerConfigViewModel>()
    private var serverId: Long? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        serverId = arguments?.let {
            if (it.containsKey("id")) it.getLong("id") else null
        }
    }

    override fun onStart() {
        super.onStart()
        setupFragmentDialogWindow()
    }

    @Composable
    override fun ComposeDialogContent() {
        var name by rememberSaveable { mutableStateOf("") }
        var url by rememberSaveable { mutableStateOf("") }
        var account by rememberSaveable { mutableStateOf("") }
        var password by rememberSaveable { mutableStateOf("") }
        // 只回填一次：旋转屏后表单由 rememberSaveable 恢复，不再被数据库值覆盖
        var filled by rememberSaveable { mutableStateOf(false) }

        val original by produceState<Server?>(null, serverId) {
            value = withContext(IO) {
                serverId?.let { appDb.serverDao.get(it) } ?: Server()
            }
        }

        LaunchedEffect(original) {
            val source = original ?: return@LaunchedEffect
            if (filled) return@LaunchedEffect
            name = source.name
            val config = runCatching { source.getConfigJsonObject() }.getOrNull()
            url = config?.optString("url").orEmpty()
            account = config?.optString("username").orEmpty()
            password = config?.optString("password").orEmpty()
            filled = true
        }

        FragmentDialogSurface(
            onDismiss = { this@ServerConfigDialog.dismissAllowingStateLoss() },
            widthFraction = DialogWidthRatio,
            heightFraction = DialogHeightRatio,
            maxWidth = DialogMaxWidth,
            title = stringResource(R.string.server_config),
            buttons = {
                                TextButton(onClick = { this@ServerConfigDialog.dismissAllowingStateLoss() }) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Button(onClick = {
                        original?.let {
                            this@ServerConfigDialog.save(it, name, url, account, password)
                        }
                    }, enabled = original != null) {
                    Text(text = stringResource(R.string.action_save))
                }
            },
        ) {
            if (original == null) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                ScrollArea(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = AppSpacing.sm),
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.name)) })
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.web_dav_url)) })
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    OutlinedTextField(value = account, onValueChange = { account = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(text = stringResource(R.string.web_dav_account)) })
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    M3Input(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = stringResource(R.string.web_dav_pw),
                        isPassword = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    private fun save(
        source: Server,
        name: String,
        url: String,
        account: String,
        password: String,
    ) {
        val server = source.copy().apply {
            this.name = name
            type = Server.TYPE.WEBDAV
            config = GSON.toJson(
                hashMapOf(
                    "url" to url,
                    "username" to account,
                    "password" to password,
                ),
            )
        }
        viewModel.mServer = source
        viewModel.save(server) {
            dismissAllowingStateLoss()
        }
    }
}
