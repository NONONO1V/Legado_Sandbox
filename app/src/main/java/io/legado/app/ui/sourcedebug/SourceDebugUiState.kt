package io.legado.app.ui.sourcedebug

/**
 * 一行调试输出。
 *
 * 旧 `BookSourceDebugAdapter` 只拿 `String`，`observe` 的 `state` 除了停转圈没别的用处，
 * 日志一律同色。Compose 侧把 `state == -1` 的失败行单独标出来（`destructiveText`），
 * 一堆同色文字中间夹着异常堆栈时才能一眼看出哪里断了。
 */
data class SourceDebugLog(
    val text: String,
    val isError: Boolean = false,
)

/** 发现 / 分类候选：两页来源不同，展示口径一致（`title::url`）。 */
data class SourceDebugKind(
    val title: String,
    val url: String,
) {
    val query: String get() = "$title::$url"
}

/**
 * 一个匹配出现处：所在日志条目号 + 条目内字符偏移。
 *
 * 计数与跳转按出现次数进行——一段多行堆栈属于同一条日志，但可能含多个匹配。
 * 旧版同名类在 `ui/widget/LogFindBar.kt`，随那套 View 查找栏一起删掉了。
 */
data class FindOccurrence(val item: Int, val start: Int)

/** 溢出菜单的一项。文案由调用方用 `stringResource` 准备好。 */
data class SourceDebugAction(
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 书源 / 订阅源调试页的全部 UI 状态，[SourceDebugModel.uiState] 是唯一真源。
 *
 * 旧版状态散在四处：Activity 字段（`localDebug`、`findMatches`、`findIndex`、`query`）、
 * Model 字段（几份源码字符串）、Adapter 内部（高亮关键词与当前匹配）、
 * 以及 `LogFindBar` 这个自定义 View 自己的输入框文本与计数。转屏或 App 重建时
 * 这四套各自恢复，查找栏甚至专门写了 `isSaveEnabled = false` 来躲开状态错位。
 * 现在全部收进一份状态，组合只管 `collectAsState()`。
 */
data class SourceDebugUiState(
    val logs: List<SourceDebugLog> = emptyList(),
    val loading: Boolean = false,
    val query: String = "",
    val helpVisible: Boolean = true,
    val localDebug: Boolean = false,
    val findVisible: Boolean = false,
    val findQuery: String = "",
    val findMatches: List<FindOccurrence> = emptyList(),
    val findIndex: Int = -1,
    val kinds: List<SourceDebugKind> = emptyList(),
    val kindText: String = "",
    /** state 10/20/30/40 对应的源码，键由各页菜单自己解释。 */
    val srcCodes: Map<Int, String> = emptyMap(),
) {
    val currentOccurrence: FindOccurrence?
        get() = findMatches.getOrNull(findIndex)

    val findCountText: String
        get() = if (findQuery.isBlank() || findMatches.isEmpty()) "" else "${findIndex + 1}/${findMatches.size}"
}
