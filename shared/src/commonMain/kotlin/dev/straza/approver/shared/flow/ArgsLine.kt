package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ArgsPreview
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** ArgsLine is the one line a pending card shows for a call's arguments, with [warn] set when nothing usable was sent. */
data class ArgsLine(val text: String, val warn: Boolean = false) {

    companion object {
        private const val MAX_PARSE = 4096
        private const val MAX_VALUE = 40
        private const val MAX_TEXT = 200
        private const val HIDDEN = "[REDACTED]"

        /** of never throws: text it cannot read as a flat object is drawn as sent, on one line. */
        fun of(args: ArgsPreview?): ArgsLine {
            if (args == null) return ArgsLine("No arguments sent", warn = true)
            if (args.truncated) return ArgsLine("Arguments cut, not all shown", warn = true)
            objectOf(args.preview)?.let { return ArgsLine(summarise(it)) }
            val flat = oneLine(args.preview)
            return if (flat.isEmpty()) ArgsLine("No arguments sent", warn = true) else ArgsLine(flat)
        }

        private fun objectOf(preview: String): JsonObject? {
            if (preview.length > MAX_PARSE || !preview.trimStart().startsWith('{')) return null
            return try {
                Json.parseToJsonElement(preview) as? JsonObject
            } catch (_: Exception) {
                null
            }
        }

        private fun summarise(obj: JsonObject): String {
            if (obj.isEmpty()) return "No arguments"
            val strings = obj.values.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            val picks = strings.filter(::showable).take(2)
            if (picks.isNotEmpty()) {
                val more = obj.size - picks.size
                return picks.joinToString(" · ") + if (more > 0) " · $more more" else ""
            }
            val hidden = strings.count { it == HIDDEN }
            val count = if (obj.size == 1) "1 argument" else "${obj.size} arguments"
            return count + if (hidden > 0) " · $hidden hidden by the server" else ""
        }

        private fun showable(value: String): Boolean =
            value.isNotBlank() && value.length <= MAX_VALUE && value != HIDDEN && DrawableText.isDrawable(value)

        private fun oneLine(text: String): String {
            val out = StringBuilder()
            var gap = false
            for (c in text) {
                if (c.isWhitespace()) {
                    gap = true
                } else {
                    if (gap && out.isNotEmpty()) out.append(' ')
                    gap = false
                    out.append(c)
                }
            }
            if (out.length <= MAX_TEXT) return out.toString()
            val cut = out.substring(0, MAX_TEXT)
            return if (cut.last().isHighSurrogate()) cut.dropLast(1) else cut
        }
    }
}
