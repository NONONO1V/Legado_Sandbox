package io.legado.app.ui.association

import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.base.BaseComposeDialogFragment
import io.legado.app.ui.shwidget.CodeInputDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.setLayout

/**
 * 五个导入弹窗的公共宿主（模板方法）。
 *
 * ## 为什么要有这一层
 *
 * 书源 / 订阅源 / 字典规则 / 替换规则 / TXT 目录规则五个导入弹窗，旧版各自是
 * `BaseDialogFragment(R.layout.dialog_recycler_view)` + `RecyclerAdapter` + AppCompat Toolbar，
 * 骨架与状态机（勾选、全选、确认写库、编辑单条 JSON、加载与错误态）逐行照抄，
 * 真正的差异只有三处：**怎么取名 / 怎么取备注 / 怎么判「新增·更新·已有」**。
 *
 * 现在界面骨架在 [ImportSourceDialog]，状态机在本类，子类只实现 [rowOf]、[parseItem]、
 * [onItemEdited]、[startImport]、[importSelected] 五个映射点。
 *
 * ## 子类不用再碰的东西
 *
 * 窗口尺寸、`finishOnDismiss` 关窗即退出、顶栏关闭按钮、全选底栏、转圈与错误提示、
 * 编辑 JSON 的 [CodeInputDialog]、以及「确认中按钮换转圈」都在这里统一。
 * 需要顶栏菜单的（书源 / 订阅源 / 替换规则）覆写 [ImportTitleActions]。
 */
abstract class BaseImportSourceDialog<T : Any> : BaseComposeDialogFragment() {

    /** 顶栏标题 */
    protected abstract val titleRes: Int

    /** 解析出来的条目，顺序与 [selectStatus] 一一对应 */
    protected abstract val items: List<T>

    /** 勾选态，与 [items] 同长；由各 ViewModel 持有，这里只读写 */
    protected abstract val selectStatus: MutableList<Boolean>

    /** 一行怎么画：名字、备注、徽标、能否定位 */
    protected abstract fun rowOf(index: Int, item: T): ImportSourceRow

    /** 解析编辑后的 JSON；格式不对返回 null（保留原条目） */
    protected abstract fun parseItem(code: String): T?

    /** 编辑保存到 [items] 对应的位置 */
    protected abstract fun onItemEdited(index: Int, item: T)

    /** 订阅两个 LiveData 后调 [handleSuccess] / [handleError] */
    protected abstract fun observeImport()

    /** 开始解析；[source] 非空，来自 `arguments["source"]` */
    protected abstract fun startImport(source: String)

    /** 写库；必须在结束时调用 [onFinally]（用于关窗） */
    protected abstract fun importSelected(onFinally: () -> Unit)

    /** 是否有「定位到已有条目」这个动作（书源 / 订阅源） */
    protected open val canLocate: Boolean get() = false

    protected open fun onLocate(index: Int) = Unit

    /** 顶栏右侧动作，默认没有 */
    @Composable
    protected open fun ImportTitleActions() = Unit

    /** 叠在面板之上的额外弹层（如「自定义分组」），默认没有 */
    @Composable
    protected open fun ImportOverlays() = Unit

    private var rows by mutableStateOf<List<ImportSourceRow>>(emptyList())
    private var loading by mutableStateOf(true)
    private var errorMessage by mutableStateOf<String?>(null)
    private var confirming by mutableStateOf(false)

    /** 正在编辑 JSON 的行号，非 null 时叠一层 [CodeInputDialog] */
    private var editingIndex by mutableStateOf<Int?>(null)

    /** 关窗即退出页面：文件关联 / 在线导入进来的场景 */
    protected val finishOnDismiss: Boolean
        get() = arguments?.getBoolean("finishOnDismiss") == true

    override fun onStart() {
        super.onStart()
        // 与旧版一致：宽度占满、高度贴合内容（列表限高在 ImportSourceDialog 里）
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (finishOnDismiss) {
            activity?.finish()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        observeImport()
        val source = arguments?.getString("source")
        if (source.isNullOrEmpty()) {
            dismissAllowingStateLoss()
            return
        }
        startImport(source)
    }

    /** 解析成功：0 条按旧版口径落到「格式不对」 */
    protected fun handleSuccess(count: Int) {
        loading = false
        if (count > 0) {
            refresh()
        } else {
            errorMessage = getString(R.string.wrong_format)
        }
    }

    protected fun handleError(message: String) {
        loading = false
        errorMessage = message
    }

    /** 重画列表；改动了影响展示的偏好（如「显示书源备注」）后也要调一次 */
    protected fun refresh() {
        rows = items.mapIndexed { index, item -> rowOf(index, item) }
    }

    @Composable
    final override fun ComposeDialogContent() {
        ImportSourceDialog(
            title = stringResource(titleRes),
            rows = rows,
            selectedCount = rows.count { it.checked },
            loading = loading,
            errorMessage = errorMessage,
            onToggle = ::toggle,
            onToggleAll = ::toggleAll,
            onOpen = { editingIndex = it },
            onConfirm = ::confirm,
            onDismiss = { dismissAllowingStateLoss() },
            confirming = confirming,
            onLocate = if (canLocate) ::onLocate else null,
            titleActions = { ImportTitleActions() },
        )
        ImportOverlays()
        editingIndex?.let { index ->
            CodeInputDialog(
                title = stringResource(R.string.edit_content),
                initialValue = GSON.toJson(items.getOrNull(index)),
                onConfirm = { code ->
                    parseItem(code)?.let { onItemEdited(index, it) }
                    editingIndex = null
                },
                onDismissRequest = { editingIndex = null },
            )
        }
    }

    /** 勾选 / 取消一行；越界忽略（列表可能已被重新解析） */
    private fun toggle(index: Int) {
        if (index !in selectStatus.indices) return
        selectStatus[index] = !selectStatus[index]
        refresh()
    }

    private fun toggleAll() {
        val target = !selectStatus.all { it }
        selectStatus.indices.forEach { selectStatus[it] = target }
        refresh()
    }

    private fun confirm() {
        confirming = true
        importSelected {
            confirming = false
            dismissAllowingStateLoss()
        }
    }
}
