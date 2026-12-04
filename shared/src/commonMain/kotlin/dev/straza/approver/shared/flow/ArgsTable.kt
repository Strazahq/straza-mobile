package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ArgsPreview
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** ArgRow is one argument of a flat call: its name, its value text, how the value is drawn, and the server's cut in it. */
data class ArgRow(val name: String, val value: String, val literal: Boolean, val hidden: Boolean, val cut: Cut? = null) {

    /** Cut is the server's mark in [value]: [mark] is its range with the space on each side, and [bytes] counts the bytes left out. */
    data class Cut(val mark: IntRange, val bytes: Long)
}

/** ArgsTable turns a flat MCP call's arguments into rows, or says the stored text must be shown instead. */
object ArgsTable {

    /** LONG_VALUE_CHARS is the length past which a text value is long: its row goes after the short ones, and on one line it folds. */
    internal const val LONG_VALUE_CHARS = 90

    private const val MAX_PREVIEW = 4096
    private const val HIDDEN = "[REDACTED]"
    private val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
    // The server's cut mark in ASCII only, so a look-alike space or digit is not one.
    private val MARK = Regex(" \\.\\.\\.\\[([0-9]{1,10}) bytes elided\\]\\.\\.\\. ")

    /**
     * of returns the rows, those with a short value first and the long ones
     * after them, each group in the text's order. A cut row is long. It returns
     * null when anything about the preview is not a complete, flat, drawable
     * object in the server's layout, or when a truncated preview has no mark
     * or a value with more than one. It never throws.
     */
    fun of(kind: String, args: ArgsPreview?): List<ArgRow>? {
        if (kind != "mcp.call" || args == null) return null
        val text = args.preview
        if (text.length > MAX_PREVIEW) return null
        val obj = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return null
        if (obj.isEmpty()) return null
        // The server writes each brace on a line of its own and one entry per
        // line between them. Any other shape, a repeated name among them, falls
        // back to the stored text. So does a one-line text cut in the middle,
        // where a text that looks like the mark may be the caller's.
        if (!text.startsWith("{\n") || !text.endsWith("\n}")) return null
        if (text.count { it == '\n' } + 1 != obj.size + 2) return null
        val rows = obj.map { (name, value) -> rowOf(name, value as? JsonPrimitive ?: return null, args.truncated) ?: return null }
        // A truncated preview without a mark cannot say what is missing.
        if (args.truncated && rows.none { it.cut != null }) return null
        val (long, short) = rows.partition {
            it.cut != null || (!it.hidden && !it.literal && ('\n' in it.value || it.value.length > LONG_VALUE_CHARS))
        }
        return short + long
    }

    private fun rowOf(name: String, value: JsonPrimitive, truncated: Boolean): ArgRow? {
        if (!DrawableText.isDrawable(name)) return null
        if (value.isString) {
            // A value may hold line breaks and tabs, which the table draws. The
            // text between them must be drawable, so a lone carriage return is not.
            val s = value.content.replace("\r\n", "\n")
            if (!s.split('\n', '\t').all(DrawableText::isDrawable)) return null
            // Only a truncated preview holds marks. There the server rewrote the
            // bracket of every look-alike the caller wrote, so a mark is its own,
            // and it writes at most one in a value. Each search starts one character
            // after the last match began, so two marks that share a space count as two.
            val marks = if (!truncated) emptyList() else
                generateSequence(MARK.find(s)) { MARK.find(s, it.range.first + 1) }.take(2).toList()
            if (marks.size > 1) return null
            val cut = marks.firstOrNull()?.let { ArgRow.Cut(it.range, it.groupValues[1].toLong()) }
            return ArgRow(name, s, literal = false, hidden = s == HIDDEN, cut = cut)
        }
        val literal = if (value is JsonNull) "null" else value.content
        if (literal != "true" && literal != "false" && literal != "null" && !NUMBER.matches(literal)) return null
        return ArgRow(name, literal, literal = true, hidden = false)
    }
}
