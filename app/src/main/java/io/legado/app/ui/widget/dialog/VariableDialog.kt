@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.widget.dialog
import androidx.compose.material3.ExperimentalMaterial3Api

import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.setLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import io.legado.app.ui.widget.components.M3Input
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.TopAppBar

/**
 * 编辑一个规则变量的弹窗。
 *
 * 说明文字与输入值直接由 arguments 提供，输入中的草稿由 Compose 状态持有；
 * 保存时通过 [Callback] 把 key 与值交回上层，由调用方决定落到哪份配置。
 */
class VariableDialog() : BaseComposeDialogFragment() {

    constructor(title: String, key: String, variable: String?, comment: String) : this() {
        arguments = Bundle().apply {
            putString(ARG_TITLE, title)
            putString(ARG_KEY, key)
            putString(ARG_VARIABLE, variable)
            putString(ARG_COMMENT, comment)
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        // 输入框弹键盘时把面板顶上去，别让草稿被输入法盖住
        dialog?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    @Composable
    override fun ComposeDialogContent() {
        val args = arguments
        VariableDialogContent(
            title = args?.getString(ARG_TITLE).orEmpty(),
            comment = args?.getString(ARG_COMMENT).orEmpty(),
            initialValue = args?.getString(ARG_VARIABLE).orEmpty(),
            onSave = { value ->
                callback?.setVariable(args?.getString(ARG_KEY).orEmpty(), value)
                dismissAllowingStateLoss()
            },
            onDismiss = { dismissAllowingStateLoss() },
        )
    }

    private val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    interface Callback {

        fun setVariable(key: String, variable: String?)

    }

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_KEY = "key"
        private const val ARG_VARIABLE = "variable"
        private const val ARG_COMMENT = "comment"
    }
}

@Composable
private fun VariableDialogContent(
    title: String,
    comment: String,
    initialValue: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
                title = { Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                actions = {
                        IconButton(onClick = { onSave(value) }) {
                            Icon(imageVector = Icons.Outlined.Save, contentDescription = stringResource(R.string.action_save))
                        }
                    },
            )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
        ) {
            if (comment.isNotEmpty()) {
                Text(text = comment, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                Spacer(modifier = Modifier.height(AppSpacing.md))
            }
            M3Input(value = value, onValueChange = { value = it }, modifier = Modifier.fillMaxWidth(), singleLine = false, maxLines = 12)
            Spacer(modifier = Modifier.height(AppSpacing.lg))
            Button(onClick = { onSave(value) }, modifier = Modifier.align(Alignment.End)) { Text(text = stringResource(R.string.action_save)) }
        }
    }
}
