package io.legado.app.ui.book.manga.config

import android.content.DialogInterface
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.config.ReadConfigDialogSurface
import io.legado.app.ui.book.read.config.setupReadConfigWindow
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.ReaderInfoBarView
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.postEvent
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/** 当前展开的取值弹窗；一次只画一个，null 时不画。 */
private enum class FooterPicker { Visibility, Orientation }

/**
 * 漫画页脚信息栏的显隐与对齐配置。
 *
 * 每项改动即时写回 [config] 并广播 [EventBus.UP_MANGA_CONFIG]，关闭时一次性落盘；
 * 两组二选一用选择对话框按需弹出，避免面板内常驻一层弹窗外壳。
 */
class MangaFooterSettingDialog : BaseComposeDialogFragment() {

    val config = GSON.fromJsonObject<MangaFooterConfig>(AppConfig.mangaFooterConfig).getOrNull()
        ?: MangaFooterConfig()

    private var hideChapterLabel by mutableStateOf(config.hideChapterLabel)
    private var hideChapter by mutableStateOf(config.hideChapter)
    private var hideChapterName by mutableStateOf(config.hideChapterName)
    private var hidePageNumberLabel by mutableStateOf(config.hidePageNumberLabel)
    private var hidePageNumber by mutableStateOf(config.hidePageNumber)
    private var hideProgressRatioLabel by mutableStateOf(config.hideProgressRatioLabel)
    private var hideProgressRatio by mutableStateOf(config.hideProgressRatio)
    private var hideBattery by mutableStateOf(config.hideBattery)
    private var hideFooter by mutableStateOf(config.hideFooter)
    private var centered by mutableStateOf(
        config.footerOrientation == ReaderInfoBarView.ALIGN_CENTER,
    )

    private var picker by mutableStateOf<FooterPicker?>(null)

    override fun onStart() {
        super.onStart()
        setupReadConfigWindow(heightFraction = 0.6f)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        AppConfig.mangaFooterConfig = GSON.toJson(config)
    }

    @Composable
    override fun ComposeDialogContent() {
        ReadConfigDialogSurface(
            title = stringResource(R.string.manga_footer_config),
            onDismiss = { dismissAllowingStateLoss() },
        ) {
            ScrollArea(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
            ) {
                Text(
                    text = stringResource(R.string.manga_header_chapter),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_chapter_label),
                    checked = hideChapterLabel,
                    onChange = {
                        hideChapterLabel = it
                        config.hideChapterLabel = it
                        notifyChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_chapter),
                    checked = hideChapter,
                    onChange = {
                        hideChapter = it
                        config.hideChapter = it
                        notifyChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_chapter_name),
                    checked = hideChapterName,
                    onChange = {
                        hideChapterName = it
                        config.hideChapterName = it
                        notifyChanged()
                    },
                )

                Text(
                    text = stringResource(R.string.manga_header_page),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_page_label),
                    checked = hidePageNumberLabel,
                    onChange = {
                        hidePageNumberLabel = it
                        config.hidePageNumberLabel = it
                        notifyChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_page_number),
                    checked = hidePageNumber,
                    onChange = {
                        hidePageNumber = it
                        config.hidePageNumber = it
                        notifyChanged()
                    },
                )

                Text(
                    text = stringResource(R.string.manga_header_progress),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_progress_label),
                    checked = hideProgressRatioLabel,
                    onChange = {
                        hideProgressRatioLabel = it
                        config.hideProgressRatioLabel = it
                        notifyChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_progress),
                    checked = hideProgressRatio,
                    onChange = {
                        hideProgressRatio = it
                        config.hideProgressRatio = it
                        notifyChanged()
                    },
                )

                Text(
                    text = stringResource(R.string.manga_header_footer),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.lg,
                            top = AppSpacing.sm,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.xxs,
                        ),
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.show) + " / " + stringResource(R.string.hide),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (
                        stringResource(
                            if (hideFooter) R.string.hide else R.string.show,
                        )
                        )?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(AppIcons.sm),
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = { picker = FooterPicker.Visibility },
                    ),
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.manga_radio_left) + " / " +
                                stringResource(R.string.manga_radio_center),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (
                        stringResource(
                            if (centered) R.string.manga_radio_center else R.string.manga_radio_left,
                        )
                        )?.takeIf { it.isNotBlank() }?.let { sub ->
                        {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(AppIcons.sm),
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                        interactionSource = null,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                        enabled = true,
                        onClick = { picker = FooterPicker.Orientation },
                    ),
                )
                SwitchRow(
                    title = stringResource(R.string.manga_check_battery),
                    checked = hideBattery,
                    onChange = {
                        hideBattery = it
                        config.hideBattery = it
                        notifyChanged()
                    },
                )
            }

            when (picker) {
                FooterPicker.Visibility -> M3ChoiceDialog(
                    title = stringResource(R.string.manga_header_footer),
                    options = listOf(
                        stringResource(R.string.show),
                        stringResource(R.string.hide),
                    ),
                    selectedIndex = if (hideFooter) 1 else 0,
                    onSelect = {
                        hideFooter = it == 1
                        config.hideFooter = hideFooter
                        picker = null
                        notifyChanged()
                    },
                    onDismissRequest = { picker = null },
                )

                FooterPicker.Orientation -> M3ChoiceDialog(
                    title = stringResource(R.string.manga_header_footer),
                    options = listOf(
                        stringResource(R.string.manga_radio_left),
                        stringResource(R.string.manga_radio_center),
                    ),
                    selectedIndex = if (centered) 1 else 0,
                    onSelect = {
                        centered = it == 1
                        config.footerOrientation = if (centered) {
                            ReaderInfoBarView.ALIGN_CENTER
                        } else {
                            ReaderInfoBarView.ALIGN_LEFT
                        }
                        picker = null
                        notifyChanged()
                    },
                    onDismissRequest = { picker = null },
                )

                null -> Unit
            }
        }
    }

    private fun notifyChanged() {
        postEvent(EventBus.UP_MANGA_CONFIG, config)
    }

    @Composable
    private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        ListItem(
            headlineContent = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = checked, onCheckedChange = onChange)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clip(RoundedCornerShape(appRadius())).clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                enabled = true,
                onClick = { onChange(!checked) },
            ),
        )
    }
}
