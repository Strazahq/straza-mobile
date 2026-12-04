package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ArgsPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val BACKSLASH = '\\'

/** A backslash and a u, so a test text carries the six visible characters of an escape. */
private val U = "${BACKSLASH}u"

class ArgsLineTest {

    private fun line(preview: String, truncated: Boolean = false) =
        ArgsLine.of(ArgsPreview(preview, truncated = truncated))

    @Test
    fun `no preview at all is a warning`() =
        assertEquals(ArgsLine("No arguments sent", warn = true), ArgsLine.of(null))

    @Test
    fun `a cut preview is a warning and is never parsed even when it would parse`() {
        assertEquals(ArgsLine("Arguments cut, not all shown", warn = true), line("""{"user":"alice"}""", truncated = true))
        assertEquals(ArgsLine("Arguments cut, not all shown", warn = true), line("pg_dump …[900 bytes elided]… gzip", truncated = true))
    }

    @Test
    fun `a preview cut inside its values is a warning although the table reads it`() {
        val args = ArgsPreview(
            "{\n  \"repo\": \"x/y\",\n  \"body\": \"one${BACKSLASH}ntwo ...[3162 bytes elided]... three\"\n}",
            truncated = true,
        )
        assertEquals(3162L, ArgsTable.of("mcp.call", args)?.last()?.cut?.bytes)
        assertEquals(ArgsLine("Arguments cut, not all shown", warn = true), ArgsLine.of(args))
    }

    @Test
    fun `an empty object has no arguments and is not a warning`() {
        assertEquals(ArgsLine("No arguments"), line("{}"))
        assertEquals(ArgsLine("No arguments"), line("  {  }\n"))
    }

    @Test
    fun `the first two short text values lead and the rest are counted`() {
        val preview = """{"justification_ticket":"INC-4211","role":"prod-db-admin","dry_run":false,"count":3,""" +
            """"tags":["a"],"meta":{"k":"v"},"note":"","secret":"[REDACTED]","user":"alice"}"""
        assertEquals(ArgsLine("INC-4211 · prod-db-admin · 7 more"), line(preview))
    }

    @Test
    fun `one pick shows alone or with the count of the rest`() {
        assertEquals(ArgsLine("alice"), line("""{"user":"alice"}"""))
        assertEquals(ArgsLine("alice · 1 more"), line("""{"user":"alice","force":true}"""))
    }

    @Test
    fun `booleans numbers nulls lists objects hidden long and blank values are skipped`() {
        val preview = """{"a":true,"b":3,"c":["x"],"d":{"e":"f"},"e":"[REDACTED]",""" +
            """"f":"${"x".repeat(41)}","g":"   ","h":null,"i":"ok"}"""
        assertEquals(ArgsLine("ok · 8 more"), line(preview))
    }

    @Test
    fun `a value of exactly forty characters is shown`() {
        val forty = "y".repeat(40)
        assertEquals(ArgsLine(forty), line("""{"a":"$forty"}"""))
    }

    @Test
    fun `with no pick the line counts the arguments and the hidden ones`() {
        assertEquals(ArgsLine("2 arguments"), line("""{"a":true,"b":2}"""))
        assertEquals(
            ArgsLine("3 arguments · 2 hidden by the server"),
            line("""{"a":"[REDACTED]","b":false,"c":"[REDACTED]"}"""),
        )
    }

    @Test
    fun `one argument is singular`() {
        assertEquals(ArgsLine("1 argument"), line("""{"force":true}"""))
        assertEquals(ArgsLine("1 argument · 1 hidden by the server"), line("""{"token":"[REDACTED]"}"""))
    }

    @Test
    fun `picks keep the order of the text and not of the key names`() {
        assertEquals(
            ArgsLine("first-in-text · second-in-text · 2 more"),
            line("""{"zeta":"first-in-text","mid":7,"alpha":"second-in-text","beta":"third"}"""),
        )
    }

    @Test
    fun `a shell command is drawn as sent`() {
        val cmd = "pg_dump --no-acl --dbname prod_orders | gzip -9 | aws s3 cp - s3://backups/orders.gz"
        assertEquals(ArgsLine(cmd), line(cmd))
    }

    @Test
    fun `multi-line text collapses to one line`() {
        assertEquals(ArgsLine("line one line two end"), line("\n  line one\n\n  line two\t\tend\r\n"))
    }

    @Test
    fun `plain text is cut to two hundred characters`() {
        val long = "echo " + "z".repeat(300)
        assertEquals(ArgsLine(long.take(200)), line(long))
    }

    @Test
    fun `a json array is drawn as sent`() =
        assertEquals(ArgsLine("""["a","b"]"""), line("""["a","b"]"""))

    @Test
    fun `text that starts with a brace but is not json is drawn as sent`() {
        assertEquals(ArgsLine("""{"a":"b""""), line("""{"a":"b""""))
        assertEquals(ArgsLine("{not json at all}"), line("{not json at all}"))
        assertEquals(ArgsLine("""{"a":"b"} trailing"""), line("""{"a":"b"} trailing"""))
    }

    @Test
    fun `blank text is a warning`() {
        assertEquals(ArgsLine("No arguments sent", warn = true), line(""))
        assertEquals(ArgsLine("No arguments sent", warn = true), line("  \n\t "))
    }

    // The server writes a hidden or direction-changing character as the six
    // visible characters of an escape. Inside a JSON string those six decode
    // back to the real character, which must never reach the screen.
    @Test
    fun `a value that decodes to a direction control a zero width or a control character is skipped`() {
        val preview = """{"file":"report${U}202Etxt.exe","b":"zero${U}200Bwidth","c":"bell${U}0007","d":"safe"}"""
        assertEquals(3, preview.count { it == BACKSLASH }, "the input carries the escapes, not the characters")
        assertEquals(ArgsLine("safe · 3 more"), line(preview))
    }

    @Test
    fun `when every text value decodes to a hidden character only the count shows`() {
        val preview = """{"a":"${U}202E","b":"x${U}2028y"}"""
        assertEquals(2, preview.count { it == BACKSLASH })
        assertEquals(ArgsLine("2 arguments"), line(preview))
    }

    @Test
    fun `an emoji is shown and a tag character outside the emoji blocks is skipped`() {
        assertEquals(ArgsLine("ok 👍 · plain"), line("""{"a":"ok ${U}D83D${U}DC4D","b":"plain"}"""))
        assertEquals(ArgsLine("plain · 1 more"), line("""{"a":"ok ${U}DB40${U}DC41","b":"plain"}"""))
    }

    @Test
    fun `a value with a line break or a tab never reaches the summary`() {
        val n = "${BACKSLASH}n"
        val preview = """{"body":"short${n}text","crlf":"a${BACKSLASH}r${n}b","cmd":"a${BACKSLASH}tb","repo":"x/y"}"""
        assertEquals(ArgsLine("x/y · 3 more"), line(preview))
        assertEquals(ArgsLine("1 argument"), line("""{"body":"one${n}two"}"""))
    }

    @Test
    fun `an escaped backslash keeps the escape visible as six characters`() =
        assertEquals(ArgsLine("${U}202E"), line("""{"name":"$BACKSLASH${U}202E"}"""))

    @Test
    fun `the escape text outside json is drawn as sent`() =
        assertEquals(ArgsLine("rm report${U}202Etxt.exe"), line("rm report${U}202Etxt.exe"))

    @Test
    fun `a preview over 4096 characters is not parsed`() {
        val big = """{"a":"ok","pad":"${"x".repeat(4100)}"}"""
        assertEquals(ArgsLine(big.take(200)), line(big))
    }

    @Test
    fun `a preview of exactly 4096 characters is parsed`() {
        val head = """{"a":"ok","pad":""""
        val preview = head + "x".repeat(4096 - head.length - 2) + "\"}"
        assertEquals(4096, preview.length)
        assertEquals(ArgsLine("ok · 1 more"), line(preview))
    }

    @Test
    fun `duplicate keys do not throw`() {
        val text = line("""{"a":"one","a":"two"}""").text
        assertTrue(text == "one" || text == "two", text)
    }

    @Test
    fun `deep nesting inside an object does not throw`() {
        val open = """{"a":""" + "[".repeat(500) + "}"
        assertEquals(ArgsLine(open.take(200)), line(open))
        val closed = """{"a":""" + "[".repeat(500) + "]".repeat(500) + "}"
        assertEquals(ArgsLine("1 argument"), line(closed))
    }
}
