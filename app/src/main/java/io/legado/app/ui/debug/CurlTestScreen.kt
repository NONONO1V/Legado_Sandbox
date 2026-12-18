@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.debug
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import io.legado.app.ui.theme.pageSuccessColor
import io.legado.app.ui.theme.pageWarningColor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.http.StrResponse
import io.legado.app.help.http.newCallStrResponse
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.width

data class ParsedCurl(
    val url: String = "",
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val errors: List<String> = emptyList(),
)

@Composable
fun CurlTestScreen(
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val client = remember { OkHttpClient.Builder().build() }

    var curlCommand by remember { mutableStateOf("") }
    var parsedCurl by remember { mutableStateOf<ParsedCurl?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var responseCode by remember { mutableStateOf(0) }
    var responseMessage by remember { mutableStateOf("") }
    var responseTime by remember { mutableStateOf(0L) }
    var responseSize by remember { mutableStateOf(0L) }
    var responseHeaders by remember { mutableStateOf("") }
    var responseBody by remember { mutableStateOf("") }
    var showParsedDialog by remember { mutableStateOf(false) }
    var showResponseHeadersDialog by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    if (showParsedDialog && parsedCurl != null) {
        AlertDialog(
    onDismissRequest = { showParsedDialog = false },
    title = {
        Text(text = stringResource(R.string.debug_curl_parsed), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        Button(onClick = { showParsedDialog = false }) { Text(text = stringResource(R.string.confirm)) }
    },
)
    }

    if (showResponseHeadersDialog && responseHeaders.isNotEmpty()) {
        AlertDialog(
    onDismissRequest = { showResponseHeadersDialog = false },
    title = {
        Text(text = stringResource(R.string.debug_response_headers), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2)
    },
    text = {
    },
    confirmButton = {
        Button(onClick = { showResponseHeadersDialog = false }) { Text(text = stringResource(R.string.confirm)) }
    },
)
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.debug_curl_test), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                IconButton(onClick = {
                                    val clipText = clipboardManager.getText()?.text ?: ""
                                    if (clipText.isNotBlank()) {
                                        curlCommand = clipText
                                    } else {
                                        context.toastOnUi(R.string.debug_clipboard_empty)
                                    }
                                }) {
                                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.paste), modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = {
                                    curlCommand = ""
                                    parsedCurl = null
                                    responseCode = 0
                                    responseMessage = ""
                                    responseTime = 0
                                    responseSize = 0
                                    responseHeaders = ""
                                    responseBody = ""
                                }) {
                                    Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(20.dp))
                                }
                            },
                )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                    Column {
                                        Text(
                                            text = stringResource(R.string.debug_curl_input),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.primary,
                                                fontFamily = LocalAppFonts.current.body,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(value = curlCommand, onValueChange = { curlCommand = it }, modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 100.dp), placeholder = { Text(text = stringResource(R.string.debug_curl_hint)) })

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Button(onClick = {
                                                    if (curlCommand.isBlank()) {
                                                        context.toastOnUi(R.string.debug_curl_empty)
                                                        return@Button
                                                    }

                                                    val parsed = parseCurlCommand(curlCommand)
                                                    parsedCurl = parsed

                                                    if (parsed.url.isBlank()) {
                                                        context.toastOnUi(R.string.debug_curl_parse_error)
                                                        return@Button
                                                    }

                                                    if (parsed.errors.isNotEmpty()) {
                                                        showParsedDialog = true
                                                    }

                                                    isLoading = true
                                                    responseBody = context.getString(R.string.debug_loading)

                                                    val strError = context.getString(R.string.debug_error)

                                                    coroutineScope.launch {
                                                        try {
                                                            val response = withContext(Dispatchers.IO) {
                                                                executeCurlRequest(client, parsed)
                                                            }

                                                            responseCode = response.code()
                                                            responseMessage = response.message()
                                                            responseTime = response.raw.receivedResponseAtMillis - response.raw.sentRequestAtMillis
                                                            responseSize = response.body?.length?.toLong() ?: 0L

                                                            val headerBuilder = StringBuilder()
                                                            response.raw.headers.forEach { (name, value) ->
                                                                headerBuilder.append("$name: $value\n")
                                                            }
                                                            responseHeaders = headerBuilder.toString()

                                                            responseBody = response.body ?: ""
                                                        } catch (e: Exception) {
                                                            responseBody = "$strError: ${e.message}"
                                                        } finally {
                                                            isLoading = false
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                enabled = !isLoading,
                                            ) {
                                                if (isLoading) {
                                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                                                }
                                                Text(text = stringResource(R.string.debug_execute))
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    if (curlCommand.isBlank()) {
                                                        context.toastOnUi(R.string.debug_curl_empty)
                                                        return@OutlinedButton
                                                    }
                                                    val parsed = parseCurlCommand(curlCommand)
                                                    parsedCurl = parsed
                                                    showParsedDialog = true
                                                },
                                            ) {
                                                Icon(imageVector = Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(20.dp))
                                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                                Text(text = stringResource(R.string.debug_curl_preview), maxLines = 1)
                                            }
                                        }
                                    }

                }
            }

            if (responseCode > 0 || responseMessage.isNotEmpty()) {
                Card(
                    modifier = Modifier,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            Column {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.debug_response_info),
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontFamily = LocalAppFonts.current.body,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                    )
                                                    IconButton(onClick = { showResponseHeadersDialog = true }) {
                                                        Icon(imageVector = Icons.Outlined.Info, contentDescription = "查看响应头", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(12.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                ) {
                                                    ResponseStatItem(
                                                        label = stringResource(R.string.debug_status_code),
                                                        value = responseCode.toString(),
                                                        valueColor = when {
                                                            responseCode in 200..299 -> pageSuccessColor()
                                                            responseCode in 300..399 -> pageWarningColor()
                                                            else -> MaterialTheme.colorScheme.error
                                                        },
                                                    )
                                                    ResponseStatItem(
                                                        label = stringResource(R.string.debug_duration),
                                                        value = "${responseTime}ms",
                                                    )
                                                    ResponseStatItem(
                                                        label = stringResource(R.string.debug_size),
                                                        value = formatSize(responseSize),
                                                    )
                                                }
                                            }

                    }
                }
            }

            if (responseBody.isNotEmpty() && responseBody != context.getString(R.string.debug_loading)) {
                Card(
                    modifier = Modifier,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            Column {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.debug_response_body),
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontFamily = LocalAppFonts.current.body,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                    )
                                                    Box {
                                                        IconButton(onClick = { expanded = true }) {
                                                            Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = "更多", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                                            DropdownMenuItem(text = { Text(stringResource(R.string.debug_copy)) }, leadingIcon = {
                                                                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                                                }, onClick = {
                                                                    context.sendToClip(responseBody)
                                                                })
                                                            DropdownMenuItem(text = { Text(stringResource(R.string.debug_format_json)) }, leadingIcon = {
                                                                    Icon(imageVector = Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                                                }, onClick = {
                                                                    responseBody = tryFormatJson(responseBody)
                                                                })
                                                            DropdownMenuItem(text = { Text(stringResource(R.string.debug_view_source)) }, leadingIcon = {
                                                                    Icon(imageVector = Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                                                }, onClick = {
                                                                    val intent = android.content.Intent(context, io.legado.app.ui.code.CodeEditActivity::class.java).apply {
                                                                        io.legado.app.ui.code.CodeEditLauncher.putText(this, responseBody)
                                                                        putExtra("title", context.getString(R.string.debug_response_body))
                                                                    }
                                                                    context.startActivity(intent)
                                                                })
                                                        }
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))

                                                SelectionContainer {
                                                    Text(
                                                        text = responseBody,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            fontFamily = LocalAppFonts.current.body,
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(max = 300.dp)
                                                            .horizontalScroll(rememberScrollState()),
                                                    )
                                                }
                                            }

                    }
                }
            }
        }
    }
}

@Composable
private fun ParsedItem(label: String, value: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.primary,
            fontFamily = LocalAppFonts.current.body,
            fontWeight = FontWeight.Bold,
        ),
    )
    Text(
        text = value,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = LocalAppFonts.current.body,
        ),
    )
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun ResponseStatItem(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.primary,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = valueColor,
                fontFamily = LocalAppFonts.current.body,
                fontWeight = FontWeight.Bold,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalAppFonts.current.body,
            ),
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024))
}

private fun tryFormatJson(json: String): String = try {
    val jsonObject = org.json.JSONObject(json)
    jsonObject.toString(2)
} catch (e: Exception) {
    try {
        val jsonArray = org.json.JSONArray(json)
        jsonArray.toString(2)
    } catch (e2: Exception) {
        json
    }
}

private fun parseCurlCommand(curl: String): ParsedCurl {
    val errors = mutableListOf<String>()
    var url = ""
    var method = "GET"
    val headers = mutableMapOf<String, String>()
    var body: String? = null

    val normalizedCommand = curl
        .replace("\\\n", " ")
        .replace("\\\r\n", " ")
        .trim()

    val tokens = mutableListOf<String>()
    var currentToken = StringBuilder()
    var inSingleQuote = false
    var inDoubleQuote = false

    for (char in normalizedCommand) {
        when {
            char == '\'' && !inDoubleQuote -> inSingleQuote = !inSingleQuote
            char == '"' && !inSingleQuote -> inDoubleQuote = !inDoubleQuote
            char.isWhitespace() && !inSingleQuote && !inDoubleQuote -> {
                if (currentToken.isNotEmpty()) {
                    tokens.add(currentToken.toString())
                    currentToken = StringBuilder()
                }
            }
            else -> currentToken.append(char)
        }
    }
    if (currentToken.isNotEmpty()) {
        tokens.add(currentToken.toString())
    }

    var i = 0
    while (i < tokens.size) {
        val token = tokens[i]

        when {
            token == "curl" -> { }
            token.startsWith("http://") || token.startsWith("https://") -> {
                url = token
            }
            token == "-X" || token == "--request" -> {
                if (i + 1 < tokens.size) {
                    method = tokens[i + 1].uppercase()
                    i++
                }
            }
            token == "-H" || token == "--header" -> {
                if (i + 1 < tokens.size) {
                    val headerValue = tokens[i + 1]
                    val colonIndex = headerValue.indexOf(':')
                    if (colonIndex > 0) {
                        val key = headerValue.substring(0, colonIndex).trim()
                        val value = headerValue.substring(colonIndex + 1).trim()
                        headers[key] = value
                    }
                    i++
                }
            }
            token == "-d" || token == "--data" || token == "--data-raw" -> {
                if (i + 1 < tokens.size) {
                    body = tokens[i + 1]
                    if (method == "GET") method = "POST"
                    i++
                }
            }
            token == "--data-binary" -> {
                if (i + 1 < tokens.size) {
                    body = tokens[i + 1]
                    if (method == "GET") method = "POST"
                    i++
                }
            }
            token == "-u" || token == "--user" -> {
                if (i + 1 < tokens.size) {
                    headers["Authorization"] = "Basic " + android.util.Base64.encodeToString(
                        tokens[i + 1].toByteArray(),
                        android.util.Base64.NO_WRAP,
                    )
                    i++
                }
            }
            token == "-A" || token == "--user-agent" -> {
                if (i + 1 < tokens.size) {
                    headers["User-Agent"] = tokens[i + 1]
                    i++
                }
            }
            token == "-e" || token == "--referer" -> {
                if (i + 1 < tokens.size) {
                    headers["Referer"] = tokens[i + 1]
                    i++
                }
            }
            token == "-b" || token == "--cookie" -> {
                if (i + 1 < tokens.size) {
                    headers["Cookie"] = tokens[i + 1]
                    i++
                }
            }
            token == "--compressed" -> {
                headers["Accept-Encoding"] = "gzip, deflate"
            }
            token.startsWith("-") && !token.startsWith("http") -> {
                if (i + 1 < tokens.size && !tokens[i + 1].startsWith("-")) {
                    i++
                }
            }
        }
        i++
    }

    if (url.isEmpty()) {
        errors.add("未找到URL")
    }

    return ParsedCurl(
        url = url,
        method = method,
        headers = headers,
        body = body,
        errors = errors,
    )
}

private suspend fun executeCurlRequest(
    client: OkHttpClient,
    parsed: ParsedCurl,
): StrResponse = client.newCallStrResponse {
    url(parsed.url)

    when (parsed.method) {
        "GET" -> get()
        "POST" -> {
            val bodyText = parsed.body ?: ""
            val contentType = parsed.headers["Content-Type"] ?: "application/json; charset=UTF-8"
            val requestBody = bodyText.toRequestBody(contentType.toMediaType())
            post(requestBody)
        }
        "PUT" -> {
            val bodyText = parsed.body ?: ""
            val contentType = parsed.headers["Content-Type"] ?: "application/json; charset=UTF-8"
            val requestBody = bodyText.toRequestBody(contentType.toMediaType())
            put(requestBody)
        }
        "DELETE" -> {
            val bodyText = parsed.body
            if (bodyText != null) {
                val contentType = parsed.headers["Content-Type"] ?: "application/json; charset=UTF-8"
                val requestBody = bodyText.toRequestBody(contentType.toMediaType())
                delete(requestBody)
            } else {
                delete()
            }
        }
        "HEAD" -> head()
        "PATCH" -> {
            val bodyText = parsed.body ?: ""
            val contentType = parsed.headers["Content-Type"] ?: "application/json; charset=UTF-8"
            val requestBody = bodyText.toRequestBody(contentType.toMediaType())
            patch(requestBody)
        }
        else -> get()
    }

    parsed.headers.forEach { (key, value) ->
        addHeader(key, value)
    }
}
