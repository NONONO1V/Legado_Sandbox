package io.legado.app.ai

/**
 * 对话展示分组：连续的 tool 条目合并为一个可折叠的活动块，
 * 用户与助手消息各自独立，使结论不被逐条工具输出淹没。
 */
internal sealed interface AiEntryGroup {
    data class Message(val entry: AiAssistantEntry) : AiEntryGroup
    data class Activity(val tools: List<AiAssistantEntry>) : AiEntryGroup
}

internal fun List<AiAssistantEntry>.toDisplayGroups(): List<AiEntryGroup> = buildList {
    var pendingTools = mutableListOf<AiAssistantEntry>()
    fun flushTools() {
        if (pendingTools.isNotEmpty()) {
            add(AiEntryGroup.Activity(pendingTools.toList()))
            pendingTools = mutableListOf()
        }
    }
    for (entry in this@toDisplayGroups) {
        if (entry.role == "tool") {
            pendingTools.add(entry)
        } else {
            flushTools()
            add(AiEntryGroup.Message(entry))
        }
    }
    flushTools()
}
