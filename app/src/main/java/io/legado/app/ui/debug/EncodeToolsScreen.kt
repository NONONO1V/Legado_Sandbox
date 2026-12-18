@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.debug
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.widget.components.M3Select
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.EncoderUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.encodeURI
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import java.security.MessageDigest
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width

private val encodeTypes = listOf(
    "Base64 编码",
    "Base64 解码",
    "MD5 编码 (32位)",
    "MD5 编码 (16位)",
    "SHA-1 编码",
    "SHA-256 编码",
    "SHA-512 编码",
    "URL 编码",
    "URL 解码",
    "Hex 编码",
    "Hex 解码",
    "Unicode 编码",
    "Unicode 解码",
)

@Composable
fun EncodeToolsScreen(
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current

    var currentType by remember { mutableStateOf(0) }
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.debug_encode_tools), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                    Text(
                                        text = stringResource(R.string.debug_encode_type),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.primary,
                                            fontFamily = LocalAppFonts.current.body,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    M3Select(
                                        value = encodeTypes[currentType],
                                        expanded = expanded,
                                        onExpandedChange = { expanded = it },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { dismiss ->
                                        encodeTypes.forEachIndexed { index, type ->
                                            DropdownMenuItem(onClick = {
                                                    currentType = index
                                                    dismiss()
                                                }, text = { Text(text = type) })
                                        }
                                    }

                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                    Text(
                                        text = stringResource(R.string.debug_input),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.primary,
                                            fontFamily = LocalAppFonts.current.body,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.fillMaxWidth(), minLines = 5, placeholder = { Text(text = stringResource(R.string.debug_input_hint)) })

                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = {
                        if (input.isEmpty()) {
                            context.toastOnUi(R.string.input_is_empty)
                            return@Button
                        }
                        try {
                            result = when (currentType) {
                                0 -> EncoderUtils.base64Encode(input) ?: "编码失败"
                                1 -> EncoderUtils.base64Decode(input)
                                2 -> MD5Utils.md5Encode(input)
                                3 -> MD5Utils.md5Encode16(input)
                                4 -> shaEncode(input, "SHA-1")
                                5 -> shaEncode(input, "SHA-256")
                                6 -> shaEncode(input, "SHA-512")
                                7 -> input.encodeURI()
                                8 -> java.net.URLDecoder.decode(input, "UTF-8")
                                9 -> bytesToHex(input.toByteArray())
                                10 -> String(hexToBytes(input))
                                11 -> stringToUnicode(input)
                                12 -> unicodeToString(input)
                                else -> input
                            }
                        } catch (e: Exception) {
                            result = "错误: ${e.message}"
                        }
                    },
                    modifier = Modifier.weight(1f),) { Text(text = stringResource(R.string.debug_convert)) }

                OutlinedButton(
                    onClick = {
                        val temp = input
                        if (result.isNotEmpty()) {
                            input = result
                            result = temp
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(imageVector = Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(text = stringResource(R.string.debug_swap), maxLines = 1)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        input = ""
                        result = ""
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(imageVector = Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(text = "清空", maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        if (result.isNotEmpty()) {
                            context.sendToClip(result)
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(text = "复制", maxLines = 1)
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                    Text(
                                        text = stringResource(R.string.debug_result),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.primary,
                                            fontFamily = LocalAppFonts.current.body,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = result.ifEmpty { "暂无结果" },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = if (result.isEmpty()) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            fontFamily = LocalAppFonts.current.body,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 80.dp),
                                    )

                }
            }
        }
    }
}

private fun bytesToHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

private fun shaEncode(input: String, algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray())
    return bytesToHex(digest)
}

private fun hexToBytes(hex: String): ByteArray {
    val cleanHex = hex.replace(" ", "").replace("\n", "")
    return ByteArray(cleanHex.length / 2) {
        cleanHex.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }
}

private fun stringToUnicode(str: String): String = str.map { char ->
    if (char.code > 127) {
        "\\u${char.code.toString(16).padStart(4, '0')}"
    } else {
        char.toString()
    }
}.joinToString("")

private fun unicodeToString(unicode: String): String {
    val regex = Regex("\\\\u([0-9a-fA-F]{4})")
    return regex.replace(unicode) { match ->
        match.groupValues[1].toInt(16).toChar().toString()
    }
}
