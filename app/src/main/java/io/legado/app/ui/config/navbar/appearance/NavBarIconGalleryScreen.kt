@file:OptIn(ExperimentalMaterial3Api::class)
package io.legado.app.ui.config.navbar.appearance
import androidx.compose.material3.ExperimentalMaterial3Api

import io.legado.app.ui.theme.appRadius
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.NavBarIconSet
import io.legado.app.help.config.NavigationBarConfig
import androidx.compose.material3.ripple
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.ui.widget.components.AppDrawablePainter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

/**
 * 「底栏图标集」画廊：列出所有导入过的底栏图标包，可逐个预览、一键切换启用、删除。
 *
 * 每个图标集的图标复用 [NavigationBarConfig.customIconDrawable] 预览（与底栏实际渲染同一口径：
 * 该集没有对应项时画 [navItemIcon] 的 lucide 矢量）；
 * 启用即把该集图标套进全局 [NavigationBarConfig]（见 [NavBarIconSetStore.activate]）。
 */
@Composable
fun NavBarIconGalleryScreen(
    sets: List<NavBarIconSet>,
    onActivate: (NavBarIconSet) -> Unit,
    onDelete: (NavBarIconSet) -> Unit,
    onEdit: (NavBarIconSet) -> Unit,
    onBack: () -> Unit,
) {

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = { Text(text = stringResource(R.string.nav_bar_icon), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(imageVector = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
            )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.xs,
                bottom = AppSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item {
                Text(
                    text = stringResource(R.string.nav_bar_icon_gallery_summary),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    modifier = Modifier.padding(
                        start = AppSpacing.xs,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.sm,
                    ),
                )
            }
            if (sets.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.nav_bar_icon_gallery_empty),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = LocalAppFonts.current.body,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                    )
                }
            }
            items(sets, key = { it.id }) { set ->
                NavBarIconSetCard(
                    set = set,
                    onActivate = onActivate,
                    onDelete = onDelete,
                    onEdit = onEdit,
                )
            }
        }
    }
}

@Composable
private fun NavBarIconSetCard(
    set: NavBarIconSet,
    onActivate: (NavBarIconSet) -> Unit,
    onDelete: (NavBarIconSet) -> Unit,
    onEdit: (NavBarIconSet) -> Unit,
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {

                    Column(modifier = Modifier.padding(AppSpacing.md)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = set.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = LocalAppFonts.current.body,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (set.isActive) {
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = stringResource(R.string.nav_bar_icon_set_active),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontFamily = LocalAppFonts.current.body,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        NavBarIconSetPreview(set = set)
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (set.isActive) {
                                GalleryAction(text = stringResource(R.string.nav_bar_icon_set_edit)) {
                                    onEdit(set)
                                }
                            } else {
                                GalleryAction(text = stringResource(R.string.nav_bar_icon_set_activate)) {
                                    onActivate(set)
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            GalleryAction(text = stringResource(R.string.nav_bar_icon_set_delete)) {
                                onDelete(set)
                            }
                        }
                    }

        }
    }
}

@Composable
private fun GalleryAction(text: String, onClick: () -> Unit) {

    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.primary,
            fontFamily = LocalAppFonts.current.body,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(AppSpacing.xs))
            .clickable(
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
    )
}

@Composable
private fun NavBarIconSetPreview(set: NavBarIconSet) {

    val context = LocalContext.current
    val tempConfig = remember(set.icons) { NavigationBarConfig(icons = set.icons) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        NavigationBarConfig.items.forEach { item ->
            val drawable = remember(set.icons, item) {
                NavigationBarConfig.customIconDrawable(context, tempConfig, item, true)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(appRadius()))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(appRadius())),
                    contentAlignment = Alignment.Center,
                ) {
                    if (drawable != null) {
                        Image(
                            painter = remember(drawable) { AppDrawablePainter(drawable) },
                            contentDescription = stringResource(item.titleRes),
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        // 该集没有这一项时，画底栏实际使用的 lucide 图标，预览才不落空
                        Icon(imageVector = navItemIcon(item.key), contentDescription = stringResource(item.titleRes), modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(item.titleRes),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalAppFonts.current.body,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
