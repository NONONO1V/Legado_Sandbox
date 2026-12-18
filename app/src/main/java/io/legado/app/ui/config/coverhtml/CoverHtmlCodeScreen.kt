@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.config.coverhtml
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import android.graphics.Bitmap
import android.graphics.Canvas
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.help.DefaultData
import io.legado.app.help.config.CoverHtmlTemplateConfig
import io.legado.app.help.glide.HtmlCoverRenderer
import io.legado.app.model.BookCover
import io.legado.app.ui.widget.components.M3CodeInput
import io.legado.app.ui.shwidget.ConfirmDialog
import io.legado.app.ui.shwidget.htmlSyntaxPatterns
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.postEvent
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults

/**
 * 封面HTML代码编辑器屏幕
 *
 * 提供HTML模板编辑、实时预览、保存等功能
 * 支持新建模板和编辑已有模板两种模式
 *
 * @param template 当前编辑的模板，为空表示新建
 * @param isNewTemplate 是否为新建模板模式
 * @param onBackClick 返回点击回调
 * @param onShowTemplateList 显示模板列表回调
 */
@Composable
fun CoverHtmlCodeScreen(
    template: CoverHtmlTemplateConfig.Template?,
    isNewTemplate: Boolean,
    onBackClick: () -> Unit,
    onShowTemplateList: () -> Unit,
) {
    val context = LocalContext.current
    val containerColor = coverHtmlCardContainerColor()

    //region 状态管理
    /** 模板名称 */
    var templateName by remember { mutableStateOf("") }

    /** HTML代码内容 */
    var htmlCode by remember { mutableStateOf("") }

    /** 预览用书名 */
    var bookName by remember { mutableStateOf("示例书名") }

    /** 预览用作者 */
    var author by remember { mutableStateOf("示例作者") }

    /** 原始模板名称（用于判断是否有修改） */
    var originalName by remember { mutableStateOf("") }

    /** 原始HTML代码（用于判断是否有修改） */
    var originalHtmlCode by remember { mutableStateOf("") }

    /** 当前编辑的模板 */
    var currentTemplate by remember { mutableStateOf(template) }

    /** 当前是否为新建模板模式 */
    var currentIsNewTemplate by remember { mutableStateOf(isNewTemplate) }

    /** 显示保存确认对话框 */
    var showSaveDialog by remember { mutableStateOf(false) }

    /** 待切换的模板（用于未保存时切换模板） */
    var pendingTemplateSwitch by remember { mutableStateOf<CoverHtmlTemplateConfig.Template?>(null) }

    /** 预览版本号（用于触发重新渲染） */
    var previewVersion by remember { mutableIntStateOf(0) }

    /** 预览位图 */
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    //endregion

    //region 初始化逻辑
    LaunchedEffect(currentTemplate, currentIsNewTemplate) {
        if (currentIsNewTemplate) {
            // 新建模板：使用默认模板代码
            templateName = ""
            htmlCode = DefaultData.coverHtmlTemplate
            originalName = ""
            originalHtmlCode = DefaultData.coverHtmlTemplate
        } else {
            // 编辑模板：加载已有模板数据
            val t = currentTemplate ?: CoverHtmlTemplateConfig.getSelectedTemplate()
            templateName = t.name
            htmlCode = t.htmlCode
            originalName = t.name
            originalHtmlCode = t.htmlCode
            currentTemplate = t
        }
    }
    //endregion

    //region 业务逻辑方法

    /**
     * 触发封面预览渲染
     * 通过增加版本号触发LaunchedEffect重新渲染
     */
    fun previewCover() {
        previewVersion++
    }

    /**
     * 保存当前模板
     * 新建模式下创建新模板，编辑模式下更新已有模板
     */
    fun doSaveTemplate() {
        if (htmlCode.isNotBlank()) {
            if (currentIsNewTemplate) {
                // 创建新模板
                val newTemplate = CoverHtmlTemplateConfig.Template(
                    id = CoverHtmlTemplateConfig.generateId(),
                    name = templateName.ifEmpty { "未命名模板" },
                    htmlCode = htmlCode,
                    isSelected = true,
                )
                CoverHtmlTemplateConfig.addTemplate(newTemplate)
                CoverHtmlTemplateConfig.setSelectedTemplate(newTemplate.id)
                currentTemplate = newTemplate
                currentIsNewTemplate = false
            } else {
                // 更新已有模板
                val existingTemplate = currentTemplate?.copy(
                    name = templateName.ifEmpty { "未命名模板" },
                    htmlCode = htmlCode,
                )
                if (existingTemplate != null) {
                    CoverHtmlTemplateConfig.updateTemplate(existingTemplate)
                    currentTemplate = existingTemplate
                }
            }
            originalName = templateName
            originalHtmlCode = htmlCode
            // 清除缓存并通知刷新（直接走 HtmlCoverRenderer，不把 View 类当 API 出口）
            HtmlCoverRenderer.clearCache()
            postEvent(EventBus.COVER_HTML_TEMPLATE_CHANGED, "")
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
        }
    }
    //endregion

    //region 未保存确认对话框
    if (showSaveDialog && pendingTemplateSwitch != null) {
        ConfirmDialog(
            title = stringResource(R.string.cover_html_save_changes),
            text = stringResource(R.string.cover_html_unsaved_hint),
            confirmText = stringResource(R.string.action_save),
            dismissText = stringResource(R.string.discard),
            onConfirm = {
                doSaveTemplate()
                currentTemplate = pendingTemplateSwitch
                currentIsNewTemplate = false
                showSaveDialog = false
                pendingTemplateSwitch = null
            },
            onDismissRequest = {
                currentTemplate = pendingTemplateSwitch
                currentIsNewTemplate = false
                showSaveDialog = false
                pendingTemplateSwitch = null
            },
        )
    }
    //endregion

    //region 预览渲染逻辑
    // 模板切换时自动触发预览
    LaunchedEffect(currentTemplate, currentIsNewTemplate) {
        previewCover()
    }

    // 根据版本号渲染预览图
    LaunchedEffect(previewVersion) {
        previewBitmap = null
        if (htmlCode.isNotBlank()) {
            val renderedHtml = BookCover.renderHtmlTemplate(htmlCode, bookName, author)
            previewBitmap = renderCoverPreviewBitmap(context, renderedHtml)
        }
    }
    //endregion

    //region UI布局
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.cover_html_code), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                    actions = {
                                IconButton(onClick = onShowTemplateList) {
                                    Icon(imageVector = Icons.Outlined.List, contentDescription = stringResource(R.string.cover_html_template))
                                }
                            },
                )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding(),
        ) {
            // 可滚动内容区域
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                // 模板名称输入
                OutlinedTextField(value = templateName, onValueChange = { templateName = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(text = stringResource(R.string.cover_html_template_name)) })

                Spacer(modifier = Modifier.height(16.dp))

                // 预览区域标题
                Text(
                    text = stringResource(R.string.cover_html_preview),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 预览参数输入
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(value = bookName, onValueChange = { bookName = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text(text = stringResource(R.string.cover_html_book_name)) })
                    OutlinedTextField(value = author, onValueChange = { author = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text(text = stringResource(R.string.cover_html_author)) })
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 预览按钮
                TextButton(
                    onClick = { previewCover() },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Text(text = stringResource(R.string.cover_html_preview))
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 封面预览图
                Box(
                    modifier = Modifier
                        .size(180.dp, 270.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    previewBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cover_html_preview),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } ?: CircularProgressIndicator()
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 代码编辑区域标题
                Text(
                    text = stringResource(R.string.html_code),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = LocalAppFonts.current.body,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                Spacer(modifier = Modifier.height(8.dp))

                // HTML代码编辑器
                // UI 从零 Compose 写：高亮规则复用原项目 CodeViewExtensions 的
                // htmlTagPattern / htmlAttrPattern / htmlCommentPattern / htmlVariablePattern
                // 加上 JS 的运算符与关键字；不再 AndroidView 包旧 CodeView
                M3CodeInput(
                    value = htmlCode,
                    onValueChange = { htmlCode = it },
                    patterns = htmlSyntaxPatterns(),
                    minHeight = 200,
                    // 外层表单滚动会以无限高度测子项，代码框内部自带 verticalScroll；
                    // 夹出有界上限，否则 Compose 直接抛无限高度约束异常
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                )
            }

            // 底部操作栏（原 M3 Surface：直角半透明卡片色，换成裸 Box + background）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(containerColor),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // 恢复默认按钮
                    // 只改 state 即可：编辑器是声明式的，htmlCode 一变就重组
                    TextButton(
                        onClick = {
                            templateName = ""
                            htmlCode = DefaultData.coverHtmlTemplate
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Text(text = stringResource(R.string.btn_default_s))
                    }

                    Row {
                        // 取消按钮
                        TextButton(
                            onClick = onBackClick,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) {
                            Text(text = stringResource(R.string.cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // 保存按钮
                        TextButton(
                            onClick = {
                                if (htmlCode.isBlank()) {
                                    context.toastOnUi(R.string.cover_html_code_empty)
                                } else {
                                    doSaveTemplate()
                                    onBackClick()
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Text(text = stringResource(R.string.confirm))
                        }
                    }
                }
            }
        }
    }
    //endregion
}

/**
 * 渲染封面预览位图
 *
 * 使用WebView渲染HTML并转换为Bitmap用于预览
 *
 * @param context 上下文
 * @param html 要渲染的HTML内容
 * @return 渲染后的位图，失败返回null
 */
private suspend fun renderCoverPreviewBitmap(context: Context, html: String): Bitmap? {
    val renderWidth = 600
    val renderHeight = 900
    return withContext(Dispatchers.Main) {
        var webView: WebView? = null
        try {
            var renderComplete = false
            webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.useWideViewPort = false
                settings.loadWithOverviewMode = false
                settings.setSupportZoom(false)
                settings.displayZoomControls = false
                setInitialScale(100)
                setBackgroundColor(android.graphics.Color.WHITE)
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.postDelayed({
                            renderComplete = true
                        }, 300)
                    }
                }
            }
            webView.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(renderWidth, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(renderHeight, android.view.View.MeasureSpec.EXACTLY),
            )
            webView.layout(0, 0, renderWidth, renderHeight)
            webView.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)

            // 等待渲染完成，最多等待2秒
            var attempts = 0
            while (!renderComplete && attempts < 40) {
                delay(50)
                attempts++
            }

            // 重新测量并绘制到Bitmap
            webView.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(renderWidth, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(renderHeight, android.view.View.MeasureSpec.EXACTLY),
            )
            webView.layout(0, 0, renderWidth, renderHeight)
            createBitmap(renderWidth, renderHeight).also { bitmap ->
                webView.draw(Canvas(bitmap))
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            // 清理WebView资源
            try {
                webView?.stopLoading()
                webView?.destroy()
            } catch (_: Exception) {
            }
        }
    }
}

//region Preview

/**
 * CoverHtmlCodeScreen 预览 - 新建模板模式
 */
@Preview(showBackground = true)
@Composable
private fun CoverHtmlCodeScreenNewPreview() {
    LegadoTheme {
        CoverHtmlCodeScreen(
            template = null,
            isNewTemplate = true,
            onBackClick = {},
            onShowTemplateList = {},
        )
    }
}

/**
 * CoverHtmlCodeScreen 预览 - 编辑模板模式
 */
@Preview(showBackground = true)
@Composable
private fun CoverHtmlCodeScreenEditPreview() {
    LegadoTheme {
        CoverHtmlCodeScreen(
            template = CoverHtmlTemplateConfig.Template(
                id = "preview_id",
                name = "预览模板",
                htmlCode = "<html><body><h1>{{bookName}}</h1><p>{{author}}</p></body></html>",
                isSelected = true,
            ),
            isNewTemplate = false,
            onBackClick = {},
            onShowTemplateList = {},
        )
    }
}
//endregion
