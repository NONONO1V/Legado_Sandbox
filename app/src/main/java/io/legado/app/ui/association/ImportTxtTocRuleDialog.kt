package io.legado.app.ui.association

import android.os.Bundle
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 导入 TXT 目录规则弹窗。
 *
 * 骨架与状态机在 [BaseImportSourceDialog]。两点差异：
 * - 备注列显示规则的**示例**（`example`），且不受「显示书源备注」开关控制（旧版如此）；
 * - 「更新」用整个实体比较（`item != local`），不是比时间戳。
 */
class ImportTxtTocRuleDialog() : BaseImportSourceDialog<TxtTocRule>() {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportTxtTocRuleViewModel>()

    override val titleRes: Int
        get() = R.string.import_txt_toc_rule

    override val items: List<TxtTocRule>
        get() = viewModel.allSources

    override val selectStatus: MutableList<Boolean>
        get() = viewModel.selectStatus

    override fun observeImport() {
        viewModel.errorLiveData.observe(viewLifecycleOwner) { handleError(it) }
        viewModel.successLiveData.observe(viewLifecycleOwner) { handleSuccess(it) }
    }

    override fun startImport(source: String) {
        viewModel.importSource(source)
    }

    override fun importSelected(onFinally: () -> Unit) {
        viewModel.importSelect(onFinally)
    }

    override fun rowOf(index: Int, item: TxtTocRule): ImportSourceRow {
        val local = viewModel.checkSources.getOrNull(index)
        return ImportSourceRow(
            name = item.name,
            comment = item.example?.takeIf { it.isNotBlank() },
            badge = when {
                local == null -> ImportSourceBadge.New
                item != local -> ImportSourceBadge.Update
                else -> ImportSourceBadge.Existing
            },
            checked = viewModel.selectStatus.getOrNull(index) == true,
        )
    }

    override fun parseItem(code: String): TxtTocRule? = GSON.fromJsonObject<TxtTocRule>(code).getOrNull()

    override fun onItemEdited(index: Int, item: TxtTocRule) {
        viewModel.allSources[index] = item
        refresh()
    }
}
