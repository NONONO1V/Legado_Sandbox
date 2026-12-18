@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.debug
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.pageSuccessColor
import io.legado.app.ui.theme.pageWarningColor
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import io.legado.app.ui.theme.AppSpacing
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width

data class PingResult(
    val seq: Int,
    val success: Boolean,
    val time: Long = 0,
    val error: String? = null,
)

data class PingStats(
    val sent: Int,
    val received: Int,
    val lost: Int,
    val lossRate: Float,
    val minTime: Long,
    val maxTime: Long,
    val avgTime: Long,
)

@Composable
fun PingTestScreen(
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var host by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("4") }
    var timeout by remember { mutableStateOf("3000") }
    var isPinging by remember { mutableStateOf(false) }
    var currentProgress by remember { mutableStateOf(0) }
    var pingResults by remember { mutableStateOf<List<PingResult>>(emptyList()) }
    var pingStats by remember { mutableStateOf<PingStats?>(null) }
    var pingOutput by remember { mutableStateOf("") }
    var resolvedIp by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    title = { Text(text = stringResource(R.string.debug_ping_test), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                                IconButton(onClick = {
                                    val clipText = clipboardManager.getText()?.text ?: ""
                                    if (clipText.isNotBlank()) {
                                        host = clipText.trim()
                                    } else {
                                        context.toastOnUi(R.string.debug_clipboard_empty)
                                    }
                                }) {
                                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.paste), modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = {
                                    host = ""
                                    pingResults = emptyList()
                                    pingStats = null
                                    pingOutput = ""
                                    resolvedIp = ""
                                    currentProgress = 0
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
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = stringResource(R.string.debug_ping_host),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = LocalAppFonts.current.body,
                                            ),
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(value = host, onValueChange = { host = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, trailingIcon = {
                                                if (host.isNotEmpty()) {
                                                    IconButton(onClick = { host = "" }) {
                                                        Icon(imageVector = Icons.Outlined.Close, contentDescription = "清除", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }, placeholder = { Text(text = stringResource(R.string.debug_ping_host_hint)) })

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.debug_ping_count),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontFamily = LocalAppFonts.current.body,
                                                    ),
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                OutlinedTextField(value = count, onValueChange = { count = it.filter { c -> c.isDigit() } },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    singleLine = true,)
                                            }

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.debug_ping_timeout),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontFamily = LocalAppFonts.current.body,
                                                    ),
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                OutlinedTextField(value = timeout, onValueChange = { timeout = it.filter { c -> c.isDigit() } },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    singleLine = true,)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Button(
                                            onClick = onClick@{
                                                if (host.isBlank()) {
                                                    context.toastOnUi(R.string.debug_ping_host_empty)
                                                    return@onClick
                                                }

                                                val pingCount = count.toIntOrNull() ?: 4
                                                val pingTimeout = timeout.toIntOrNull() ?: 3000

                                                if (pingCount < 1 || pingCount > 100) {
                                                    context.toastOnUi(R.string.debug_ping_count_invalid)
                                                    return@onClick
                                                }

                                                isPinging = true
                                                pingResults = emptyList()
                                                pingStats = null
                                                pingOutput = ""
                                                resolvedIp = ""
                                                currentProgress = 0

                                                val strResolveFailed = context.getString(R.string.debug_ping_resolve_failed)
                                                val strReplyFrom = context.getString(R.string.debug_ping_reply_from)
                                                val strTimeoutMsg = context.getString(R.string.debug_ping_timeout_msg)
                                                val strStatistics = context.getString(R.string.debug_ping_statistics)
                                                val strPackets = context.getString(R.string.debug_ping_packets)
                                                val strError = context.getString(R.string.debug_error)

                                                coroutineScope.launch {
                                                    try {
                                                        val output = StringBuilder()
                                                        val results = mutableListOf<PingResult>()

                                                        output.append("PING $host\n")

                                                        val inetAddress = withContext(Dispatchers.IO) {
                                                            try {
                                                                InetAddress.getByName(host)
                                                            } catch (e: Exception) {
                                                                null
                                                            }
                                                        }

                                                        if (inetAddress == null) {
                                                            output.append("\n$strResolveFailed\n")
                                                            pingOutput = output.toString()
                                                            isPinging = false
                                                            return@launch
                                                        }

                                                        resolvedIp = inetAddress.hostAddress ?: ""
                                                        output.append("(${inetAddress.hostAddress})\n\n")

                                                        val times = mutableListOf<Long>()

                                                        for (i in 1..pingCount) {
                                                            if (!isPinging) break

                                                            currentProgress = i

                                                            val startTime = System.currentTimeMillis()
                                                            val result = withContext(Dispatchers.IO) {
                                                                try {
                                                                    val reachable = inetAddress.isReachable(pingTimeout)
                                                                    val elapsed = System.currentTimeMillis() - startTime
                                                                    PingResult(
                                                                        seq = i,
                                                                        success = reachable,
                                                                        time = elapsed,
                                                                    )
                                                                } catch (e: Exception) {
                                                                    PingResult(
                                                                        seq = i,
                                                                        success = false,
                                                                        error = e.message,
                                                                    )
                                                                }
                                                            }

                                                            results.add(result)
                                                            pingResults = results.toList()

                                                            if (result.success) {
                                                                times.add(result.time)
                                                                output.append("${String.format("%3d", i)}: $strReplyFrom ${inetAddress.hostAddress}: time=${result.time}ms\n")
                                                            } else {
                                                                output.append("${String.format("%3d", i)}: $strTimeoutMsg\n")
                                                            }
                                                        }

                                                        output.append("\n--- $host $strStatistics ---\n")

                                                        val stats = calculateStats(results, times)
                                                        pingStats = stats

                                                        output.append("$strPackets: sent=${stats.sent}, received=${stats.received}, lost=${stats.lost} (${String.format("%.1f", stats.lossRate * 100)}% loss)\n")

                                                        if (times.isNotEmpty()) {
                                                            output.append("rtt min/avg/max = ${stats.minTime}/${stats.avgTime}/${stats.maxTime} ms\n")
                                                        }

                                                        pingOutput = output.toString()
                                                    } catch (e: Exception) {
                                                        pingOutput = "$strError: ${e.message}"
                                                    } finally {
                                                        isPinging = false
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            enabled = !isPinging && host.isNotBlank(),
                                        ) {
                                            if (isPinging) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LocalContentColor.current)
                                            } else {
                                                Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                            }
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(
                                                text = if (isPinging) stringResource(R.string.debug_ping_running) else stringResource(R.string.debug_ping_start),
                                                maxLines = 1,
                                            )
                                        }

                                        if (isPinging) {
                                            Spacer(modifier = Modifier.height(8.dp))

                                            val pingCount = count.toIntOrNull() ?: 4
                                            val progressFraction = (currentProgress.toFloat() / pingCount).coerceIn(0f, 1f)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(MaterialTheme.colorScheme.outlineVariant),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(progressFraction)
                                                        .height(8.dp)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(8.dp))

                                            OutlinedButton(
                                                onClick = { isPinging = false },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Icon(imageVector = Icons.Outlined.CheckBoxOutlineBlank, contentDescription = null, modifier = Modifier.size(20.dp))
                                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                                Text(text = stringResource(R.string.debug_ping_stop), maxLines = 1)
                                            }
                                        }
                                    }

                }
            }

            if (resolvedIp.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(imageVector = Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = stringResource(R.string.debug_ping_resolved),
                                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                                color = MaterialTheme.colorScheme.primary,
                                                                fontWeight = FontWeight.Bold,
                                                                fontFamily = LocalAppFonts.current.body,
                                                            ),
                                                        )
                                                    }
                                                    IconButton(onClick = { context.sendToClip(resolvedIp) }) {
                                                        Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = "复制", modifier = Modifier.size(20.dp))
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))

                                                Text(
                                                    text = resolvedIp,
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontWeight = FontWeight.Medium,
                                                        fontFamily = LocalAppFonts.current.body,
                                                    ),
                                                )
                                            }

                    }
                }
            }

            if (pingResults.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.debug_ping_results),
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFamily = LocalAppFonts.current.body,
                                                        ),
                                                    )
                                                    TextButton(onClick = { showHistory = !showHistory }) { Text(text = if (showHistory) stringResource(R.string.debug_ping_hide) else stringResource(R.string.debug_ping_show_all)) }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))

                                                if (showHistory) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(max = 200.dp)
                                                            .verticalScroll(rememberScrollState()),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        pingResults.forEach { result ->
                                                            PingResultItem(result)
                                                        }
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                                    ) {
                                                        val successCount = pingResults.count { it.success }
                                                        val failCount = pingResults.count { !it.success }
                                                        val avgTime = pingResults.filter { it.success }.map { it.time }.average().toLong()

                                                        StatChip(
                                                            icon = Icons.Outlined.CheckCircle,
                                                            label = stringResource(R.string.debug_ping_success),
                                                            value = successCount.toString(),
                                                            color = pageSuccessColor(),
                                                        )
                                                        StatChip(
                                                            icon = Icons.Outlined.Cancel,
                                                            label = stringResource(R.string.debug_ping_failed),
                                                            value = failCount.toString(),
                                                            color = MaterialTheme.colorScheme.error,
                                                        )
                                                        if (successCount > 0) {
                                                            StatChip(
                                                                icon = Icons.Outlined.Timer,
                                                                label = stringResource(R.string.debug_ping_avg_time),
                                                                value = "${avgTime}ms",
                                                                color = MaterialTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                    }
                }
            }

            pingStats?.let { stats ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = stringResource(R.string.debug_ping_statistics),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = LocalAppFonts.current.body,
                                                    ),
                                                )

                                                Spacer(modifier = Modifier.height(12.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                ) {
                                                    StatItem(
                                                        label = stringResource(R.string.debug_ping_sent),
                                                        value = stats.sent.toString(),
                                                    )
                                                    StatItem(
                                                        label = stringResource(R.string.debug_ping_received),
                                                        value = stats.received.toString(),
                                                    )
                                                    StatItem(
                                                        label = stringResource(R.string.debug_ping_lost),
                                                        value = stats.lost.toString(),
                                                    )
                                                }

                                                Spacer(modifier = Modifier.height(12.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                ) {
                                                    StatItem(
                                                        label = stringResource(R.string.debug_ping_loss_rate),
                                                        value = String.format("%.1f%%", stats.lossRate * 100),
                                                        valueColor = when {
                                                            stats.lossRate == 0f -> pageSuccessColor()
                                                            stats.lossRate < 0.3f -> pageWarningColor()
                                                            else -> MaterialTheme.colorScheme.error
                                                        },
                                                    )
                                                    if (stats.received > 0) {
                                                        StatItem(
                                                            label = stringResource(R.string.debug_ping_avg_time),
                                                            value = "${stats.avgTime}ms",
                                                        )
                                                    }
                                                }

                                                if (stats.received > 0) {
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                                    ) {
                                                        StatItem(
                                                            label = stringResource(R.string.debug_ping_min_time),
                                                            value = "${stats.minTime}ms",
                                                        )
                                                        StatItem(
                                                            label = stringResource(R.string.debug_ping_max_time),
                                                            value = "${stats.maxTime}ms",
                                                        )
                                                    }
                                                }
                                            }

                    }
                }
            }

            if (pingOutput.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.lg)) {

                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.debug_ping_output),
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFamily = LocalAppFonts.current.body,
                                                        ),
                                                    )
                                                    IconButton(onClick = { context.sendToClip(pingOutput) }) {
                                                        Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = "复制", modifier = Modifier.size(20.dp))
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))

                                                SelectionContainer {
                                                    Text(
                                                        text = pingOutput,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = LocalAppFonts.current.body,
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(max = 300.dp),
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
private fun PingResultItem(result: PingResult) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (result.success) pageSuccessColor().copy(alpha = 0.1f) else MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                RoundedCornerShape(8.dp),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = if (result.success) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(18.dp), tint = if (result.success) pageSuccessColor() else MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "#${result.seq}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                )
            }
            Text(
                text = if (result.success) "${result.time}ms" else stringResource(R.string.debug_ping_timeout_msg),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = LocalAppFonts.current.body,
                    color = if (result.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                ),
            )
        }
    }
}

@Composable
private fun StatChip(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color,
) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.1f), RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = color)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$label: $value",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = color,
                    fontFamily = LocalAppFonts.current.body,
                ),
            )
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.primary,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Bold,
                color = valueColor,
                fontFamily = LocalAppFonts.current.body,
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

private fun calculateStats(results: List<PingResult>, times: List<Long>): PingStats {
    val sent = results.size
    val received = results.count { it.success }
    val lost = sent - received
    val lossRate = if (sent > 0) lost.toFloat() / sent else 0f

    val minTime = times.minOrNull() ?: 0
    val maxTime = times.maxOrNull() ?: 0
    val avgTime = if (times.isNotEmpty()) times.sum() / times.size else 0

    return PingStats(
        sent = sent,
        received = received,
        lost = lost,
        lossRate = lossRate,
        minTime = minTime,
        maxTime = maxTime,
        avgTime = avgTime,
    )
}
