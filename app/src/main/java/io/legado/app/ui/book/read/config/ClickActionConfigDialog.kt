package io.legado.app.ui.book.read.config

import io.legado.app.ui.theme.appRadius
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.theme.AppSpacing
import io.legado.app.ui.theme.LocalAppFonts
import io.legado.app.utils.putPrefInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text

/**
 * 面板与九宫格格子的不透明度。
 *
 * 这个弹窗是覆盖在正文上的分区示意：`dimBehind = false` 不压暗书页，面板与格子也一起
 * 透出底下内容，用户才能对着当前版面判断每格该绑什么动作。文字与描边仍是实色，
 * 不跟着降 alpha。值从阅读菜单取色派生，不写死颜色。
 *
 * 因为整窗半透明，**底下不能还留着其它设置面板**：来源弹窗要先关掉再开这里，
 * 否则透出来的会是那个面板而不是书页（见 [MoreConfigDialog] 的跳转）。
 */
private const val ClickConfigPanelAlpha = 0.78f

/**
 * 九宫格点击区域动作设置。
 *
 * 每格显示当前动作，点开一格的下拉即可改选；写入仍走 [putPrefInt] + [PreferKey]，
 * 退出时统一由 [AppConfig.detectClickArea] 校验菜单区域。
 */
class ClickActionConfigDialog : BaseComposeDialogFragment() {

    companion object {
        /** 由「更多设置」进入时置 true：关闭后回弹来源面板，别让用户丢失上下文。 */
        const val ARG_RETURN_TO_MORE_CONFIG = "returnToMoreConfig"
    }

    private val actions by lazy {
        linkedMapOf(
            -1 to getString(R.string.non_action),
            0 to getString(R.string.menu),
            1 to getString(R.string.next_page),
            2 to getString(R.string.prev_page),
            3 to getString(R.string.next_chapter),
            4 to getString(R.string.previous_chapter),
            5 to getString(R.string.read_aloud_prev_paragraph),
            6 to getString(R.string.read_aloud_next_paragraph),
            7 to getString(R.string.bookmark_add),
            8 to getString(R.string.edit_content),
            9 to getString(R.string.replace_state_change),
            10 to getString(R.string.chapter_list),
            11 to getString(R.string.search_content),
            12 to getString(R.string.sync_book_progress_t),
            13 to getString(R.string.read_aloud_pause_resume),
        )
    }

    private val cellActions = mutableStateMapOf<Cell, Int>().apply {
        Cell.entries.forEach { put(it, it.initial) }
    }

    override fun onStart() {
        super.onStart()
        // 整屏半透明浮层：分区要盖住整页，跳过贴底抽屉的 60% 屏高上限
        setupReadConfigWindow(heightFraction = 1f, dimBehind = false, allowFullHeight = true)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? ReadBookActivity)?.let { it.bottomDialog++ }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        val host = activity as? ReadBookActivity ?: return
        host.bottomDialog--
        // 从「更多设置」串联过来的，关掉就把来源面板弹回来；首次启动引导不带这个参数。
        // isStateSaved 时不能再提交 Fragment 事务（DialogFragment.show 走 commit 而非
        // commitAllowingStateLoss），息屏 / 旋转导致的被动关闭直接跳过回弹。
        if (
            arguments?.getBoolean(ARG_RETURN_TO_MORE_CONFIG) == true &&
            !host.isFinishing &&
            !host.isDestroyed &&
            !host.supportFragmentManager.isStateSaved
        ) {
            host.showMoreSetting()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        AppConfig.detectClickArea()
    }

    @Composable
    override fun ComposeDialogContent() {
        val fonts = LocalAppFonts.current
        val keys = actions.keys.toList()
        val labels = actions.values.toList()
        var expandedCell by remember { mutableStateOf<Cell?>(null) }

        ReadConfigDialogSurface(
            title = stringResource(R.string.click_regional_config),
            onDismiss = { dismissAllowingStateLoss() },
            panelAlpha = ClickConfigPanelAlpha,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                GridRows.forEach { rowCells ->
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        rowCells.forEach { cell ->
                            val shape = RoundedCornerShape(appRadius())
                            val currentAction = cellActions[cell] ?: -1
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(shape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = ClickConfigPanelAlpha))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                                        .clickable { expandedCell = cell }
                                        .padding(AppSpacing.sm),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = actions[currentAction].orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontFamily = fonts.body,
                                            textAlign = TextAlign.Center,
                                        ),
                                        maxLines = 2,
                                    )
                                }
                                DropdownMenu(expanded = expandedCell == cell, onDismissRequest = { expandedCell = null }, modifier = Modifier.heightIn(max = 320.dp)) {
                                    labels.forEachIndexed { index, label ->
                                        DropdownMenuItem(text = { Text(label) }, leadingIcon = { RadioButton(selected = currentAction == keys[index], onClick = {}) }, onClick = { selectAction(cell, keys[index]) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun selectAction(cell: Cell, action: Int) {
        putPrefInt(cell.prefKey, action)
        cellActions[cell] = action
    }
}

private enum class Cell(val prefKey: String, val initial: Int) {
    TL(PreferKey.clickActionTL, AppConfig.clickActionTL),
    TC(PreferKey.clickActionTC, AppConfig.clickActionTC),
    TR(PreferKey.clickActionTR, AppConfig.clickActionTR),
    ML(PreferKey.clickActionML, AppConfig.clickActionML),
    MC(PreferKey.clickActionMC, AppConfig.clickActionMC),
    MR(PreferKey.clickActionMR, AppConfig.clickActionMR),
    BL(PreferKey.clickActionBL, AppConfig.clickActionBL),
    BC(PreferKey.clickActionBC, AppConfig.clickActionBC),
    BR(PreferKey.clickActionBR, AppConfig.clickActionBR),
}

private val GridRows = listOf(
    listOf(Cell.TL, Cell.TC, Cell.TR),
    listOf(Cell.ML, Cell.MC, Cell.MR),
    listOf(Cell.BL, Cell.BC, Cell.BR),
)
