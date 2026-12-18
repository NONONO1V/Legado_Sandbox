package io.legado.app.ui.association

import android.os.Bundle
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.data.entities.DictRule
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 导入字典规则弹窗。
 *
 * 骨架与状态机在 [BaseImportSourceDialog]，这里只给字典规则的四处差异：
 * 标题、取名、徽标、JSON 解析。
 *
 * 注意字典规则**不判「更新」**（旧版就是这样）：本地已有同名规则只显示「已有」，
 * 不比较内容差异。
 */
class ImportDictRuleDialog() : BaseImportSourceDialog<DictRule>() {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportDictRuleViewModel>()

    override val titleRes: Int
        get() = R.string.import_dict_rule

    override val items: List<DictRule>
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

    override fun rowOf(index: Int, item: DictRule): ImportSourceRow = ImportSourceRow(
        name = item.name,
        badge = if (viewModel.checkSources.getOrNull(index) == null) {
            ImportSourceBadge.New
        } else {
            ImportSourceBadge.Existing
        },
        checked = viewModel.selectStatus.getOrNull(index) == true,
    )

    override fun parseItem(code: String): DictRule? = GSON.fromJsonObject<DictRule>(code).getOrNull()

    override fun onItemEdited(index: Int, item: DictRule) {
        viewModel.allSources[index] = item
        refresh()
    }
}
