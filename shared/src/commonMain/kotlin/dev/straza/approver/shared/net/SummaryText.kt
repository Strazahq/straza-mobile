package dev.straza.approver.shared.net

/**
 * The human-readable title for the server's redacted tool identity, shared by
 * the decision screen and the biometric prompt. It has to produce the same
 * strings as the server's browser page.
 *
 * A blank identity gives the generic phrase. An MCP call with a `tool_name`
 * reads as its words with underscores turned into spaces ("request role in
 * midpoint"). A bare kind maps through the fixed table, and an unknown kind
 * is shown raw. [wire] is the machine identity ("mcp.call
 * midpoint:request_role"), the form the console, Slack and the audit record
 * use.
 */
object SummaryText {

    private val KIND = mapOf(
        "shell.exec" to "run a shell command",
        "file.read" to "read files",
        "file.write" to "write files",
        "file.edit" to "edit files",
        "net.fetch" to "fetch a URL",
        "task.spawn" to "start a background task",
        "mcp.call" to "an MCP tool call",
        "other" to "a tool call",
    )

    fun title(tool: String, app: String, toolName: String): String {
        if (tool.isBlank()) return "a tool call"
        if (tool == "mcp.call" && toolName.isNotBlank()) {
            val words = toolName.replace('_', ' ')
            return if (app.isNotBlank()) "$words in $app" else words
        }
        return KIND[tool] ?: tool
    }

    private val ACTION = mapOf(
        "shell.exec" to "Run shell command",
        "file.read" to "Read files",
        "file.write" to "Write files",
        "file.edit" to "Edit files",
        "net.fetch" to "Fetch URL",
        "task.spawn" to "Start background task",
        "mcp.call" to "MCP tool call",
        "other" to "Tool call",
    )

    /** kindTag is the word on the decision screen's kind pill, or null for a kind the screen does not mark. */
    fun kindTag(tool: String): String? = when (tool) {
        "mcp.call" -> "MCP TOOL"
        "shell.exec" -> "SHELL"
        "file.read", "file.write", "file.edit" -> "FILE"
        "net.fetch" -> "WEB"
        "task.spawn" -> "TASK"
        else -> null
    }

    /**
     * kindLine is the text after the kind pill and where its exact tool name
     * starts, or null when it has none. An MCP call with a tool name adds that
     * name as sent, after [place] and a middle dot when there is a place.
     */
    fun kindLine(tool: String, place: String, toolName: String): Pair<String, Int?> {
        if (tool != "mcp.call" || toolName.isBlank()) return place to null
        val lead = if (place.isNotBlank()) "$place · " else ""
        return "$lead$toolName" to lead.length
    }

    private val LOCAL_KINDS = setOf("shell.exec", "file.read", "file.write", "file.edit")

    /** action is a list card's title: the MCP tool name as a phrase, else a short phrase for the kind. */
    fun action(tool: String, toolName: String): String {
        if (tool.isBlank()) return "Tool call"
        if (tool == "mcp.call" && toolName.isNotBlank()) {
            return toolName.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
        }
        return ACTION[tool] ?: tool
    }

    /**
     * runsOnAgentMachine is true only for a local kind on the `hook` lane. A
     * fetch or a spawned task can act elsewhere, and a gateway or absent lane
     * says nothing about where the call runs.
     */
    fun runsOnAgentMachine(tool: String, lane: String): Boolean = lane == "hook" && tool in LOCAL_KINDS

    fun wire(tool: String, app: String, toolName: String): String = when {
        tool.isBlank() -> ""
        app.isNotBlank() && toolName.isNotBlank() -> "$tool $app:$toolName"
        toolName.isNotBlank() -> "$tool $toolName"
        else -> tool
    }
}
