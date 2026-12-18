@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.about
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.utils.openUrl
import io.legado.app.utils.share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

class AboutActivity : BaseComposeActivity() {

    @Composable
    override fun ComposeContent() {
        AboutScreen(
            onBackClick = { finish() },
            onShareClick = {
                share(
                    getString(R.string.app_share_description_sigma),
                    getString(R.string.app_name),
                )
            },
            onScoringClick = {
                openUrl("market://details?id=$packageName")
            },
        )
    }
}

@Composable
private fun AboutScreen(
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onScoringClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(text = stringResource(R.string.about), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                actions = {
                        IconButton(onClick = onShareClick) {
                            Icon(imageVector = Icons.Outlined.Upload, contentDescription = stringResource(R.string.share))
                        }
                        IconButton(onClick = onScoringClick) {
                            Icon(imageVector = Icons.Outlined.Star, contentDescription = stringResource(R.string.scoring))
                        }
                    },
            )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            AboutHeader(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            )
            AboutPreferenceSection(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }
}

@Composable
private fun AboutHeader(modifier: Modifier = Modifier) {
    val summary = stringResource(R.string.about_description_sigma)
    val highlight = stringResource(R.string.legado_gzh)
    val highlightColor = MaterialTheme.colorScheme.primary
    val summaryText = remember(summary, highlight, highlightColor) {
        buildAnnotatedString {
            val start = summary.indexOf(highlight)
            if (start < 0) {
                append(summary)
            } else {
                append(summary.substring(0, start))
                withStyle(SpanStyle(color = highlightColor)) {
                    append(highlight)
                }
                append(summary.substring(start + highlight.length))
            }
        }
    }

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.app_name_sandbox),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.padding(top = AppSpacing.sm),
                        )
                    }

        }
    }
}
