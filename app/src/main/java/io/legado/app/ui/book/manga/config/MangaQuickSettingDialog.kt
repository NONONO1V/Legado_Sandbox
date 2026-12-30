package io.legado.app.ui.book.manga.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.constant.MangaReadMode
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.config.ReadConfigDialogSurface
import io.legado.app.ui.book.read.config.setupReadConfigWindow
import io.legado.app.ui.widget.components.M3ChoiceDialog
import io.legado.app.ui.widget.components.ScrollArea
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.widget.number.InputNumberDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefString
import io.legado.app.utils.postEvent
import androidx.compose.material3.Switch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.legado.app.ui.theme.AppIcons
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.material3.ripple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.appRadius

/**
 * 漫画阅读快捷设置：阅读模式、预下载与若干开关。
 *
 * 取值统一落到 [AppConfig] / [MangaFooterConfig]，再按改动类型回调 [Callback]；
 * 阅读模式用选择对话框按需弹出，预下载沿用数值选择弹窗。
 */
class MangaQuickSettingDialog : BaseComposeDialogFragment() {

    private val callback get() = activity as? Callback

    private var readMode by mutableStateOf(AppConfig.mangaReadMode)
    private var preDownloadNum by mutableIntStateOf(AppConfig.mangaPreDownloadNum)
    private var disablePageAnim by mutableStateOf(AppConfig.disableMangaPageAnim)
    private var disableScale by mutableStateOf(AppConfig.disableMangaScale)
    private var disableClickScroll by mutableStateOf(AppConfig.disableClickScroll)
    private var hideTitle by mutableStateOf(AppConfig.hideMangaTitle)
    private var hideFooterInfo by mutableStateOf(footerConfig().hideFooter)

    private var showModePicker by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        if (getPrefString(PreferKey.mangaReadMode).isNullOrBlank()) {
            AppConfig.mangaReadMode = if (AppConfig.enableMangaHorizontalScroll) {
                MangaReadMode.NORMAL
            } else {
                MangaReadMode.SCROLL
            }
        }
        readMode = AppConfig.mangaReadMode
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onStart() {
        super.onStart()
        setupReadConfigWindow(heightFraction = 0.55f, dimBehind = false)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        callback?.onMangaSettingDismiss()
    }

    @Composable
    override fun ComposeDialogContent() {
        val modeTitles = stringArrayResource(R.array.manga_read_mode_title)
        val modeValues = stringArrayResource(R.array.manga_read_mode_value)
        val currentModeIndex = modeValues.indexOf(readMode).coerceAtLeast(0)
        ReadConfigDialogSurface(
            title = stringResource(R.string.read_config),
            onDismiss = { dismissAllowingStateLoss() },
        ) {
            ScrollArea(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.manga_read_mode),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (modeTitles.getOrNull(currentModeIndex) ?: readMode)?.takeIf { it.isNotBlank() }?.let { sub ->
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
                        onClick = { showModePicker = true },
                    ),
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.pre_download),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = (stringResource(R.string.pre_download_m, preDownloadNum))?.takeIf { it.isNotBlank() }?.let { sub ->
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
                        onClick = { (::pickPreDownloadNum)?.invoke() },
                    ),
                )
                SwitchRow(
                    title = stringResource(R.string.manga_disable_page_anim),
                    checked = disablePageAnim,
                    onChange = {
                        disablePageAnim = it
                        AppConfig.disableMangaPageAnim = it
                        callback?.onMangaQuickSettingChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.disable_manga_scale),
                    checked = disableScale,
                    onChange = {
                        disableScale = it
                        AppConfig.disableMangaScale = it
                        callback?.onMangaQuickSettingChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.disable_manga_click_scroll),
                    checked = disableClickScroll,
                    onChange = {
                        disableClickScroll = it
                        AppConfig.disableClickScroll = it
                        callback?.onMangaQuickSettingChanged()
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.hide_manga_title),
                    checked = hideTitle,
                    onChange = {
                        hideTitle = it
                        AppConfig.hideMangaTitle = it
                        callback?.onMangaQuickSettingChanged(reloadContent = true)
                    },
                )
                SwitchRow(
                    title = stringResource(R.string.manga_hide_footer_info),
                    checked = hideFooterInfo,
                    onChange = { checked ->
                        hideFooterInfo = checked
                        val config = footerConfig().apply { hideFooter = checked }
                        AppConfig.mangaFooterConfig = GSON.toJson(config)
                        postEvent(EventBus.UP_MANGA_CONFIG, config)
                    },
                )
            }

            if (showModePicker) {
                M3ChoiceDialog(
                    title = stringResource(R.string.manga_read_mode),
                    options = modeTitles.toList(),
                    selectedIndex = currentModeIndex,
                    onSelect = { index ->
                        val mode = modeValues.getOrNull(index)
                        if (mode != null) {
                            readMode = mode
                            AppConfig.mangaReadMode = mode
                            if (MangaReadMode.isHorizontal(mode)) {
                                AppConfig.disableHorizontalPageSnap = false
                            }
                            showModePicker = false
                            callback?.onMangaQuickSettingChanged()
                        } else {
                            showModePicker = false
                        }
                    },
                    onDismissRequest = { showModePicker = false },
                )
            }
        }
    }

    private fun pickPreDownloadNum() {
        InputNumberDialog(requireContext())
            .setTitle(getString(R.string.pre_download))
            .setMaxValue(9999)
            .setMinValue(0)
            .setValue(AppConfig.mangaPreDownloadNum)
            .show {
                preDownloadNum = it
                AppConfig.mangaPreDownloadNum = it
                callback?.onMangaPreloadChanged()
            }
    }

    private fun footerConfig(): MangaFooterConfig = GSON.fromJsonObject<MangaFooterConfig>(AppConfig.mangaFooterConfig).getOrNull()
        ?: MangaFooterConfig()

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

    interface Callback {
        fun onMangaQuickSettingChanged(reloadContent: Boolean = false)
        fun onMangaPreloadChanged()
        fun onMangaSettingDismiss() = Unit
    }
}
