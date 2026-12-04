package dev.straza.approver.shared.flow

/** DrawableText decides whether a decoded server value may be drawn as it is. */
object DrawableText {

    // The server writes a hidden or direction-changing character as the six
    // visible characters of a \u escape. Inside a JSON string those six are a
    // real escape, so decoding brings the character back. A decoded value is
    // drawn only when every character in it is drawable.
    private val UNDRAWABLE = setOf(
        CharCategory.CONTROL,
        CharCategory.FORMAT,
        CharCategory.SURROGATE,
        CharCategory.PRIVATE_USE,
        CharCategory.UNASSIGNED,
        CharCategory.LINE_SEPARATOR,
        CharCategory.PARAGRAPH_SEPARATOR,
    )

    // Outside the basic plane only the emoji and pictograph blocks are drawn.
    // Tags, variation selectors and the private planes stay refused.
    private val EMOJI = 0x1F000..0x1FAFF

    /**
     * isDrawable is true when [text] holds no control, format, surrogate,
     * private, unassigned or separator character, apart from a well-formed
     * surrogate pair that encodes a code point from U+1F000 to U+1FAFF.
     */
    fun isDrawable(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                val point = 0x10000 + ((c.code - 0xD800) shl 10) + (text[i + 1].code - 0xDC00)
                if (point !in EMOJI) return false
                i += 2
            } else {
                if (c.category in UNDRAWABLE) return false
                i++
            }
        }
        return true
    }
}
