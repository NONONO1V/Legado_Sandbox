@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.config.coverhtml
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.Scaffold
import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.help.config.CoverHtmlTemplateConfig
import io.legado.app.help.glide.HtmlCoverRenderer
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.utils.postEvent
import io.legado.app.utils.toastOnUi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import io.legado.app.ui.theme.AppSpacing

/**
 * 封面HTML模板列表屏幕
 *
 * 显示所有HTML模板，支持选择、编辑、删除操作
 *
 * @param onBackClick 返回点击回调
 * @param onEditTemplate 编辑模板回调，参数为模板对象，为空表示新建
 */
@Composable
fun CoverHtmlTemplateListScreen(
    onBackClick: () -> Unit,
    onEditTemplate: (CoverHtmlTemplateConfig.Template?) -> Unit,
) {
    val context = LocalContext.current
    var templateList by remember { mutableStateOf(CoverHtmlTemplateConfig.templateList.toList()) }
    var selectedId by remember { mutableStateOf(CoverHtmlTemplateConfig.getSelectedTemplate().id) }

    val containerColor = coverHtmlCardContainerColor()

    /**
     * 刷新模板列表
     */
    fun refreshList() {
        templateList = CoverHtmlTemplateConfig.templateList.toList()
        selectedId = CoverHtmlTemplateConfig.getSelectedTemplate().id
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.cover_html_template), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                    actions = {
                                IconButton(onClick = { onEditTemplate(null) }) {
                                    Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.add))
                                }
                            },
                )
        },
    ) { paddingValues ->
        if (templateList.isEmpty()) {
            // 空状态展示
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // 尺寸只走 modifier：M3 Icon 无 size 参数
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "暂无模板",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                    )
                }
            }
        } else {
            // 模板列表
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + navigationBarBottomInset),
            ) {
                items(templateList, key = { it.id }) { template ->
                    TemplateItem(
                        template = template,
                        isSelected = template.id == selectedId,
                        containerColor = containerColor,
                        onSelect = {
                            CoverHtmlTemplateConfig.setSelectedTemplate(template.id)
                            HtmlCoverRenderer.clearCache()
                            postEvent(EventBus.BOOKSHELF_REFRESH, "")
                            selectedId = template.id
                            refreshList()
                        },
                        onEdit = { onEditTemplate(template) },
                        onDelete = {
                            if (templateList.size <= 1) {
                                context.toastOnUi(R.string.cover_html_keep_one_template)
                            } else {
                                CoverHtmlTemplateConfig.deleteTemplateById(template.id)
                                HtmlCoverRenderer.clearCache()
                                postEvent(EventBus.BOOKSHELF_REFRESH, "")
                                refreshList()
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 模板列表项组件
 *
 * 显示单个模板的信息和操作按钮
 *
 * @param template 模板数据
 * @param isSelected 是否被选中
 * @param containerColor 容器颜色
 * @param onSelect 选中回调
 * @param onEdit 编辑回调
 * @param onDelete 删除回调
 */
@Composable
private fun TemplateItem(
    template: CoverHtmlTemplateConfig.Template,
    isSelected: Boolean,
    containerColor: Color,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(appRadius()))
                            .clickable(
                                interactionSource = null,
                                indication = ripple(color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface),
                                onClick = onSelect,
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 与 M3 RadioButton 口径一致：点整颗都触发 onSelect（含已选中时重复点）
                        RadioButton(selected = isSelected, onClick = { onSelect() })

                        Spacer(modifier = Modifier.width(12.dp))

                        // 模板信息
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = template.name.ifEmpty { "未命名模板" },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.body,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val previewText = template.htmlCode
                                .replace(Regex("<[^>]*>"), "")
                                .replace(Regex("\\s+"), " ")
                                .trim()
                                .take(50)
                            Text(
                                text = if (previewText.isNotBlank()) {
                                    "$previewText..."
                                } else {
                                    stringResource(R.string.cover_html_empty)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // 编辑按钮
                        IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                            Icon(imageVector = Icons.Outlined.Edit, contentDescription = "编辑", modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                        }

                        // 删除按钮
                        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                            Icon(imageVector = Icons.Outlined.DeleteSweep, contentDescription = "删除", modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }

        }
    }
}

/**
 * 封面HTML卡片容器颜色
 * 根据背景亮度自适应调整透明度
 */
@Composable
fun coverHtmlCardContainerColor(): Color {
    val background = MaterialTheme.colorScheme.background
    val alpha = if (background.luminance() > 0.5f) 0.9f else 0.9f
    return MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = alpha)
}

/**
 * 计算颜色亮度
 */
private fun Color.luminance(): Float = (0.299f * red + 0.587f * green + 0.114f * blue)
