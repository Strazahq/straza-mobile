package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ArgsPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BACKSLASH = '\\'

/** A backslash and a u, so a test text carries the six visible characters of an escape. */
private val U = "${BACKSLASH}u"

class ArgsTableTest {

    private fun rows(preview: String, kind: String = "mcp.call", truncated: Boolean = false) =
        ArgsTable.of(kind, ArgsPreview(preview, truncated = truncated))

    private val sample = """{
  "user_id": "alice@corp.example",
  "reason": "offboarding",
  "cascade": true,
  "session_token": "[REDACTED]"
}"""

    @Test
    fun `the flat sample becomes rows in the order of the text`() {
        assertEquals(
            listOf(
                ArgRow("user_id", "alice@corp.example", literal = false, hidden = false),
                ArgRow("reason", "offboarding", literal = false, hidden = false),
                ArgRow("cascade", "true", literal = true, hidden = false),
                ArgRow("session_token", "[REDACTED]", literal = false, hidden = true),
            ),
            rows(sample),
        )
    }

    @Test
    fun `order follows the text and not the names`() {
        val text = "{\n  \"zeta\": \"z\",\n  \"alpha\": \"a\"\n}"
        assertEquals(listOf("zeta", "alpha"), rows(text)?.map { it.name })
    }

    @Test
    fun `numbers keep their source text and null and false are literals`() {
        val text = "{\n  \"a\": 1.50,\n  \"b\": -3e2,\n  \"c\": 0,\n  \"d\": null,\n  \"e\": false\n}"
        assertEquals(
            listOf(
                ArgRow("a", "1.50", literal = true, hidden = false),
                ArgRow("b", "-3e2", literal = true, hidden = false),
                ArgRow("c", "0", literal = true, hidden = false),
                ArgRow("d", "null", literal = true, hidden = false),
                ArgRow("e", "false", literal = true, hidden = false),
            ),
            rows(text),
        )
    }

    @Test
    fun `a nested object or a list gives null`() {
        assertNull(rows("{\n  \"a\": \"x\",\n  \"b\": {\"c\": 1}\n}"))
        assertNull(rows("{\n  \"a\": \"x\",\n  \"b\": [1]\n}"))
        assertNull(rows("{\n  \"a\": \"x\",\n  \"b\": {\n    \"c\": 1\n  }\n}"))
    }

    @Test
    fun `a truncated preview with no mark gives null even when it would parse`() =
        assertNull(rows(sample, truncated = true))

    @Test
    fun `a shell command that happens to be json gives null`() {
        assertNull(rows(sample, kind = "shell.exec"))
        assertNull(rows(sample, kind = ""))
    }

    @Test
    fun `no preview gives null`() = assertNull(ArgsTable.of("mcp.call", null))

    @Test
    fun `repeated names give null`() =
        assertNull(rows("{\n  \"a\": \"one\",\n  \"a\": \"two\"\n}"))

    @Test
    fun `a value whose escape decodes to a direction control gives null`() {
        val text = "{\n  \"file\": \"report${U}202Etxt.exe\",\n  \"b\": \"safe\"\n}"
        assertTrue(text.contains("${BACKSLASH}u202E"), "the input carries the escape, not the character")
        assertNull(rows(text))
    }

    @Test
    fun `a name with an escaped zero width character gives null`() {
        val text = "{\n  \"us${U}200Ber\": \"alice\"\n}"
        assertTrue(text.contains("${BACKSLASH}u200B"), "the input carries the escape, not the character")
        assertNull(rows(text))
    }

    /** One string entry as the server writes it, so a test text carries the escapes and not the characters. */
    private fun entry(name: String, escaped: String) = "  \"$name\": \"$escaped\""

    private fun obj(vararg entries: String) = entries.joinToString(",\n", "{\n", "\n}")

    private val N = "${BACKSLASH}n"
    private val T = "${BACKSLASH}t"
    private val R = "${BACKSLASH}r"

    @Test
    fun `a value with an escaped line break is a row with real line breaks`() {
        val text = obj(entry("body", "line one${N}line two"))
        assertTrue(!text.contains("line one\n"), "the input carries the escape, not the character")
        assertEquals(listOf(ArgRow("body", "line one\nline two", literal = false, hidden = false)), rows(text))
    }

    @Test
    fun `a markdown body with a blank line a list and a tab keeps its text`() {
        val body = listOf("## Found", "", "1. one", "2. two", "\tindented", "end")
        val text = obj(entry("body", body.joinToString(N).replace("\t", T)))
        assertEquals(body.joinToString("\n"), rows(text)?.single()?.value)
    }

    @Test
    fun `a carriage return before a line break is dropped`() {
        val text = obj(entry("body", "one${R}${N}two${R}${N}"))
        assertEquals("one\ntwo\n", rows(text)?.single()?.value)
    }

    @Test
    fun `a lone carriage return gives null`() {
        assertNull(rows(obj(entry("body", "one${R}two"))))
        assertNull(rows(obj(entry("body", "one${N}two${R}"))))
        assertNull(rows(obj(entry("body", "one${R}${R}${N}two"))))
    }

    @Test
    fun `a value with a tab and no line break is a row`() =
        assertEquals("a\tb", rows(obj(entry("cmd", "a${T}b")))?.single()?.value)

    @Test
    fun `a hidden or control character on any line of a value gives null`() {
        for (bad in listOf("${U}202E", "${U}200B", "${U}0007", "${U}2028", "${U}000B", "${U}000C", "${U}0085")) {
            assertNull(rows(obj(entry("body", "line one${N}line ${bad}two"))), bad)
            assertNull(rows(obj(entry("body", "${bad}${N}two"))), bad)
        }
    }

    @Test
    fun `a name with a line break or a tab gives null`() {
        assertNull(rows(obj(entry("a${N}b", "x"))))
        assertNull(rows(obj(entry("a${T}b", "x"))))
        assertNull(rows(obj(entry("a${R}${N}b", "x"))))
    }

    @Test
    fun `an emoji in a value is drawable and a lone half of a pair is not`() {
        assertEquals("ship it 🚀", rows(obj(entry("note", "ship it ${U}D83D${U}DE80")))?.single()?.value)
        assertNull(rows(obj(entry("note", "half ${U}D83D"))))
        assertNull(rows(obj(entry("note", "${U}DE80 half"))))
    }

    @Test
    fun `the halves of a pair split by a tab or a line break give null`() {
        assertNull(rows(obj(entry("note", "${U}D83D${T}${U}DE80"))))
        assertNull(rows(obj(entry("note", "${U}D83D${N}${U}DE80"))))
        assertNull(rows(obj(entry("note", "${U}D83D${R}${N}${U}DE80"))))
    }

    @Test
    fun `short rows come first and long rows follow them with each group in the order of the text`() {
        val text = obj(
            entry("body", "first${N}second"),
            entry("repo", "nightjar/data-pipeline"),
            entry("notes", "n".repeat(ArgsTable.LONG_VALUE_CHARS + 1)),
            entry("title", "Nightly export stops"),
            "  \"draft\": false",
            entry("token", "[REDACTED]"),
        )
        assertEquals(listOf("repo", "title", "draft", "token", "body", "notes"), rows(text)?.map { it.name })
    }

    @Test
    fun `a value at the long length is short and one past it is long`() {
        val text = obj(
            entry("a", "x".repeat(ArgsTable.LONG_VALUE_CHARS + 1)),
            entry("b", "y".repeat(ArgsTable.LONG_VALUE_CHARS)),
        )
        assertEquals(listOf("b", "a"), rows(text)?.map { it.name })
    }

    @Test
    fun `a short value with a line break is long`() =
        assertEquals(listOf("b", "a"), rows(obj(entry("a", "x${N}y"), entry("b", "z")))?.map { it.name })

    @Test
    fun `a literal is never long`() {
        val digits = "1".repeat(ArgsTable.LONG_VALUE_CHARS + 10)
        val text = obj(entry("a", "x${N}y"), "  \"n\": $digits", entry("b", "z"))
        assertEquals(listOf("n", "b", "a"), rows(text)?.map { it.name })
    }

    @Test
    fun `a cut preview with a line break and no mark still gives null`() =
        assertNull(rows(obj(entry("body", "one${N}two")), truncated = true))

    private val MARK = " ...[3162 bytes elided]... "
    private val HEAD = "## What happened${N}${N}The export stopped at row 10"
    private val TAIL = "7:57 orders: batch 29 read${N}${N}Rename the column."

    /** A cut preview as the server lays it out: the whole entries first, then the cut one. */
    private val cutSample = obj(
        entry("repo", "nightjar/data-pipeline"),
        entry("title", "Nightly export stops"),
        entry("body", HEAD + MARK + TAIL),
    )

    private fun cutOf(rows: List<ArgRow>?, name: String) = rows?.single { it.name == name }?.cut

    @Test
    fun `a cut preview in the server's layout gives rows with the body cut and its byte count`() {
        val rows = rows(cutSample, truncated = true)
        assertEquals(listOf("repo", "title", "body"), rows?.map { it.name })
        assertEquals(3162L, cutOf(rows, "body")?.bytes)
        assertNull(cutOf(rows, "repo"))
        assertNull(cutOf(rows, "title"))
    }

    @Test
    fun `a cut value keeps the mark and its head and tail are the text around it`() {
        val body = rows(cutSample, truncated = true)!!.single { it.name == "body" }
        val cut = body.cut!!
        assertEquals("## What happened\n\nThe export stopped at row 10$MARK" + "7:57 orders: batch 29 read\n\nRename the column.", body.value)
        assertEquals(MARK, body.value.substring(cut.mark))
        assertEquals("## What happened\n\nThe export stopped at row 10", body.value.substring(0, cut.mark.first))
        assertEquals("7:57 orders: batch 29 read\n\nRename the column.", body.value.substring(cut.mark.last + 1))
        assertTrue(!body.literal && !body.hidden)
    }

    @Test
    fun `a cut row is long even when its text is short`() {
        val text = obj(entry("note", "ab ...[40 bytes elided]... cd"), entry("repo", "x/y"))
        assertEquals(listOf("repo", "note"), rows(text, truncated = true)?.map { it.name })
    }

    @Test
    fun `an imitation the server rewrote is not a mark`() {
        // The server writes the caller's bracket as the six characters of an
        // escape, and the JSON text escapes that backslash once more.
        val defused = "see ...$BACKSLASH${U}005B12 bytes elided]... here"
        val rows = rows(obj(entry("note", defused), entry("body", HEAD + MARK + TAIL)), truncated = true)
        val note = rows?.single { it.name == "note" }
        assertEquals("see ...${U}005B12 bytes elided]... here", note?.value)
        assertNull(note?.cut)
        assertEquals(3162L, cutOf(rows, "body")?.bytes)

        val both = rows(obj(entry("body", HEAD + MARK + defused)), truncated = true)
        assertEquals(3162L, cutOf(both, "body")?.bytes)
        assertNull(rows(obj(entry("note", defused)), truncated = true))
    }

    @Test
    fun `a mark in a preview that is not truncated is ordinary text`() {
        val rows = rows(obj(entry("repo", "x/y"), entry("note", "a$MARK" + "b")))
        assertEquals(
            listOf(
                ArgRow("repo", "x/y", literal = false, hidden = false),
                ArgRow("note", "a${MARK}b", literal = false, hidden = false),
            ),
            rows,
        )
    }

    @Test
    fun `a look-alike with a hangul filler or a no-break space is not a mark`() {
        for (space in listOf("${U}3164", "${U}00A0")) {
            val fake = "a ...[12${space}bytes elided]... b"
            val rows = rows(obj(entry("note", fake), entry("body", HEAD + MARK + TAIL)), truncated = true)
            assertEquals(listOf("note", "body"), rows?.map { it.name }, space)
            assertNull(cutOf(rows, "note"), space)
            assertNull(rows(obj(entry("note", fake)), truncated = true), space)
            assertNull(rows(obj(entry("note", "a${space}...[12 bytes elided]... b")), truncated = true), space)
        }
    }

    @Test
    fun `a value with two marks gives null`() {
        assertNull(rows(obj(entry("body", "a$MARK" + "b$MARK" + "c")), truncated = true))
        // Two marks that share the space between them.
        assertNull(rows(obj(entry("body", "a ...[1 bytes elided]... ...[2 bytes elided]... c")), truncated = true))
    }

    @Test
    fun `a cut in the middle with the mark on a line of its own gives null`() {
        val inString = "{\n  \"body\": \"## What happened${N}The export\n...[3162 bytes elided]...\nlast line\"\n}"
        val acrossEntries = "{\n  \"repo\": \"x/y\",\n  \"ti\n...[300 bytes elided]...\nle\": \"z\"\n}"
        assertNull(rows(inString, truncated = true))
        assertNull(rows(acrossEntries, truncated = true))
    }

    @Test
    fun `a one-line text cut in the middle gives null although the caller wrote a mark in it`() {
        // Three lines and one entry, as a flat object has, but not the layout
        // whose look-alikes the server rewrote.
        val text = "{\"body\":\"see$MARK" + "more\n...[30000 bytes elided]...\ntail\"}"
        assertNull(rows(text, truncated = true))
        assertNull(rows(text))
    }

    @Test
    fun `a line break in head or tail is drawn and an undrawable character anywhere gives null`() {
        val fine = rows(obj(entry("body", "one${N}two$MARK" + "three${N}four${T}five")), truncated = true)
        assertEquals("one\ntwo$MARK" + "three\nfour\tfive", fine?.single()?.value)
        for (bad in listOf("${U}202E", "${U}200B", "${U}0007")) {
            assertNull(rows(obj(entry("body", "one${bad}$MARK" + "two")), truncated = true), bad)
            assertNull(rows(obj(entry("body", "one$MARK" + "two$bad")), truncated = true), bad)
            assertNull(rows(obj(entry("note", "x$bad"), entry("body", HEAD + MARK + TAIL)), truncated = true), bad)
            assertNull(rows(obj(entry("na${bad}me", "x"), entry("body", HEAD + MARK + TAIL)), truncated = true), bad)
        }
    }

    @Test
    fun `a count of more than ten digits is not a mark`() {
        val long = "a ...[12345678901 bytes elided]... b"
        assertNull(rows(obj(entry("body", long)), truncated = true))
        val rows = rows(obj(entry("note", long), entry("body", HEAD + MARK + TAIL)), truncated = true)
        assertEquals(listOf("note", "body"), rows?.map { it.name })
        assertNull(cutOf(rows, "note"))
        assertEquals(9_999_999_999L, cutOf(rows(obj(entry("body", "a ...[9999999999 bytes elided]... b")), truncated = true), "body")?.bytes)
    }

    @Test
    fun `an escaped backslash keeps the escape visible and is drawable`() {
        val text = "{\n  \"name\": \"$BACKSLASH${U}202E\"\n}"
        assertEquals(listOf(ArgRow("name", "${U}202E", literal = false, hidden = false)), rows(text))
    }

    @Test
    fun `an oversize preview gives null`() {
        val text = "{\n  \"pad\": \"${"x".repeat(4100)}\"\n}"
        assertNull(rows(text))
    }

    @Test
    fun `a preview of exactly 4096 characters is read`() {
        val head = "{\n  \"pad\": \""
        val tail = "\"\n}"
        val text = head + "x".repeat(4096 - head.length - tail.length) + tail
        assertEquals(4096, text.length)
        assertEquals(1, rows(text)?.size)
    }

    @Test
    fun `compact one line json gives null`() =
        assertNull(rows("""{"user_id":"alice","cascade":true}"""))

    @Test
    fun `an empty object gives null`() {
        assertNull(rows("{}"))
        assertNull(rows("{\n}"))
    }

    @Test
    fun `text that is not a json object gives null`() {
        assertNull(rows("not json"))
        assertNull(rows("[\n  \"a\"\n]"))
        assertNull(rows("{\n  \"a\": \"b\"\n} trailing"))
        assertNull(rows(""))
    }

    @Test
    fun `an unquoted word is not a literal`() =
        assertNull(rows("{\n  \"a\": yes\n}"))

    @Test
    fun `deep nesting does not throw`() {
        assertNull(rows("{\n  \"a\": " + "[".repeat(500) + "]".repeat(500) + "\n}"))
        assertNull(rows("{\n  \"a\": " + "[".repeat(500) + "\n}"))
    }
}
