package com.ultron.ai

/** Deterministic, offline voice-command parsing for supported English, Telugu-transliterated and Hindi phrases. */
data class ParsedVoiceCommand(
    val action: Action,
    val taskNumber: Int? = null,
    val argument: String = ""
) {
    enum class Action { ADD_TASK, COMPLETE_TASK, DELETE_TASK, LIST_TASKS, CLEAR_COMPLETED }
}

object UltronVoiceCommandParser {
    private val addPrefixes = listOf("add task", "create task", "task add", "task create", "task add cheyyi", "kottha pani add cheyyi", "task jodo", "naya task banao")
    private val completePrefixes = listOf("complete task", "finish task", "task complete", "task finish", "task complete cheyyi", "pani poorthi cheyyi", "task poora karo")
    private val deletePrefixes = listOf("delete task", "remove task", "task delete", "task remove", "task delete cheyyi", "task hatao", "task mita do")
    private val listPhrases = listOf("show tasks", "list tasks", "my tasks", "task list", "tasks chupinchu", "naa tasks chupinchu", "task dikhao", "mere tasks dikhao")
    private val clearPhrases = listOf("clear completed tasks", "remove completed tasks", "completed tasks clear cheyyi", "poore hue tasks hatao")

    fun parse(input: String): ParsedVoiceCommand? {
        val text = input.trim().lowercase().replace(Regex("\\s+"), " ")
        if (text.isBlank()) return null
        if (clearPhrases.any { text == it || text.startsWith("$it ") }) return ParsedVoiceCommand(ParsedVoiceCommand.Action.CLEAR_COMPLETED)
        if (listPhrases.any { text == it || text.startsWith("$it ") }) return ParsedVoiceCommand(ParsedVoiceCommand.Action.LIST_TASKS)
        val add = addPrefixes.firstOrNull { text.startsWith("$it ") || text == it }
        if (add != null) return ParsedVoiceCommand(ParsedVoiceCommand.Action.ADD_TASK, argument = input.trim().drop(add.length).trim().trimStart(':', '-', ' '))
        val complete = completePrefixes.firstOrNull { text.startsWith("$it ") || text == it } ?: if (Regex("^task\\\\s+\\\\d+\\\\s+(complete|finish)(\\\\s+cheyyi)?$").matches(text)) "task" else null
        if (complete != null) return ParsedVoiceCommand(ParsedVoiceCommand.Action.COMPLETE_TASK, taskNumber = Regex("\\d+").find(text)?.value?.toIntOrNull())
        val delete = deletePrefixes.firstOrNull { text.startsWith("$it ") || text == it } ?: if (Regex("^task\\\\s+\\\\d+\\\\s+(delete|remove)(\\\\s+cheyyi)?$").matches(text)) "task" else null
        if (delete != null) return ParsedVoiceCommand(ParsedVoiceCommand.Action.DELETE_TASK, taskNumber = Regex("\\d+").find(text)?.value?.toIntOrNull())
        return null
    }
}
