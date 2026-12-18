package io.legado.app.ui.widget.dialog

import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.setLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface

/**
 * 源信息弹窗。
 *
 * 以类似笔记软件"笔记信息"的形式展示当前源的几个元数据：
 * 排序编号、最后更新时间、代码行数、整个源所占的文件大小。
 *
 * 由书源/订阅源编辑界面的溢出菜单调起，数据由调用方计算后传入，
 * 弹窗本身不依赖具体源类型。
 */
class SourceInfoDialog : BaseComposeDialogFragment() {

    /** 源名称，为空时不展示该行 */
    var sourceName: String = ""

    /** 排序编号（customOrder） */
    var customOrder: Int = 0

    /** 最后更新时间时间戳（毫秒），<=0 视为未更新 */
    var lastUpdateTime: Long = 0L

    /** 代码行数：各规则字段内容实际行数之和 */
    var codeLines: Int = 0

    /** 整个源所占的文件大小（字节） */
    var fileSize: Long = 0L

    override fun onStart() {
        super.onStart()
        // 面板自己画底色与圆角：窗口与根 ComposeView 都得透明，否则圆角外会露出主题底色
        dialog?.window?.setBackgroundDrawableResource(R.color.transparent)
        view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    @Composable
    override fun ComposeDialogContent() {
        // 窗口是 90% 宽，面板自身限宽 400dp；不居中会贴在窗口左上角
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            SourceInfoContent(
                sourceName = sourceName,
                customOrder = customOrder,
                lastUpdateTime = lastUpdateTime,
                codeLines = codeLines,
                fileSize = fileSize,
                onDismiss = { dismissAllowingStateLoss() },
            )
        }
    }

    companion object {
        /**
         * 统计源的真实"代码行数"。
         *
         * 直接对序列化后的 JSON 取行数并不可靠：每个规则字段里的多行 JS/正则在 JSON 中
         * 会被转义成单行字符串（换行变成 \n），只算 1 行；同时 JSON 的括号、键名又各自占行，
         * 数出来的其实是"结构行数"。这里改为遍历整棵 JSON 树，把每个字符串字段内容自身的
         * 行数（换行数 + 1）累加，空字段记 0，得到的才是源作者实际写下的规则/JS 总行数。
         */
        fun countSourceCodeLines(sourceJson: String): Int = runCatching {
            countStringLines(JsonParser.parseString(sourceJson))
        }.getOrDefault(0)

        private fun countStringLines(element: JsonElement): Int = when {
            element.isJsonNull -> 0
            element.isJsonObject -> element.asJsonObject.entrySet().sumOf { countStringLines(it.value) }
            element.isJsonArray -> element.asJsonArray.sumOf { countStringLines(it) }
            else -> {
                val text = element.asString
                if (text.isBlank()) 0 else text.split("\n").size
            }
        }
    }
}

@Composable
private fun SourceInfoContent(
    sourceName: String,
    customOrder: Int,
    lastUpdateTime: Long,
    codeLines: Int,
    fileSize: Long,
    onDismiss: () -> Unit,
) {

        Surface(
        modifier = Modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        border = if (1.dp > 0.dp) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(modifier = Modifier.padding(PaddingValues(AppSpacing.lg))) {

                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.source_info),
                                style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                                maxLines = 2,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    if (sourceName.isNotBlank()) {
                        InfoRow(stringResource(R.string.source_info_name), sourceName)
                    }
                    InfoRow(
                        stringResource(R.string.source_info_order),
                        customOrder.toString(),
                    )
                    InfoRow(
                        stringResource(R.string.source_info_update_time),
                        if (lastUpdateTime > 0) {
                            // 从可观察的 LocalLocale 取当前语言/地区构造 java.locale，避免在非可观察方式下读 Locale.getDefault()
                            val composeLocale = LocalLocale.current
                            SimpleDateFormat(
                                "yyyy-MM-dd HH:mm:ss",
                                Locale(composeLocale.language, composeLocale.region),
                            )
                                .format(Date(lastUpdateTime))
                        } else {
                            stringResource(R.string.source_info_never)
                        },
                    )
                    InfoRow(
                        stringResource(R.string.source_info_code_lines),
                        codeLines.toString(),
                    )
                    InfoRow(
                        stringResource(R.string.source_info_file_size),
                        ConvertUtils.formatFileSize(fileSize),
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    HorizontalDivider()
                    // 纯信息展示，只有一个关闭动作：走按钮行口径，去掉取消位
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.sm),
                        horizontalArrangement = Arrangement.End,
                    ) {
                                    Button(onClick = onDismiss) {
                            Text(text = stringResource(R.string.close))
                        }
                    }

        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
        Text(
            text = value,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppSpacing.xs),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = LocalAppFonts.current.body,
                textAlign = TextAlign.End,
            ),
        )
    }
}
