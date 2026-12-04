package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ArgsPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val TOOL_ONLY = "the tool, not this specific call"

class DecisionWordsTest {

    private fun args(scope: String, preview: String = "{}", truncated: Boolean = false, bytes: Long? = null) =
        ArgsPreview(preview, truncated = truncated, bytes = bytes, bindingScope = scope)

    // Applies to

    @Test
    fun `call scope covers exactly the call so there is no row for any kind of preview`() {
        assertNull(DecisionWords.appliesTo(args("call", preview = "{\"user_id\": \"alice@corp.example\"}")))
        assertNull(DecisionWords.appliesTo(args("call", preview = "ls -la")))
        assertNull(DecisionWords.appliesTo(args("call", preview = "{\"url\": \"https://example.com\"}")))
        assertNull(DecisionWords.appliesTo(args("call", preview = "{\"path\": \"notes.md\"}", truncated = true)))
    }

    @Test
    fun `paths scope covers the tool and the paths`() =
        assertEquals("the tool and these paths, not the content", DecisionWords.appliesTo(args("paths")))

    @Test
    fun `tool identity a blank scope an unknown scope and another case read as the tool only`() {
        assertEquals(TOOL_ONLY, DecisionWords.appliesTo(args("tool_identity")))
        assertEquals(TOOL_ONLY, DecisionWords.appliesTo(args("")))
        assertEquals(TOOL_ONLY, DecisionWords.appliesTo(args("some_future_scope")))
        assertEquals(TOOL_ONLY, DecisionWords.appliesTo(args("CALL")))
    }

    // The scope travels inside the preview, so the model has no row with a
    // scope of call and no preview.
    @Test
    fun `a row with scope call but no preview cannot exist in the model and a null preview reads as the tool only`() =
        assertEquals(TOOL_ONLY, DecisionWords.appliesTo(null))

    // Agent status

    @Test
    fun `a ticket has moved on whatever its lane`() {
        assertEquals("moved on, runs this only after approval", DecisionWords.agentStatus(true, "gateway", "mcp.call"))
        assertEquals("moved on, runs this only after approval", DecisionWords.agentStatus(true, "", ""))
    }

    @Test
    fun `a gateway hold waits for the decision`() =
        assertEquals("waiting for the decision", DecisionWords.agentStatus(false, "gateway", "mcp.call"))

    @Test
    fun `a hook hold retries the command or the call`() {
        assertEquals("retries the command after approval", DecisionWords.agentStatus(false, "hook", "shell.exec"))
        assertEquals("retries the call after approval", DecisionWords.agentStatus(false, "hook", "file.write"))
        assertEquals("retries the call after approval", DecisionWords.agentStatus(false, "hook", ""))
    }

    @Test
    fun `a hold with a blank or unknown lane leaves the row out`() {
        assertNull(DecisionWords.agentStatus(false, "", "mcp.call"))
        assertNull(DecisionWords.agentStatus(false, "satellite", "shell.exec"))
    }

    // The line above the verbs

    @Test
    fun `no preview or a blank one means the arguments are unseen`() {
        val unseen = "You are approving without seeing the arguments."
        assertEquals(unseen, DecisionWords.unseenLine(null))
        assertEquals(unseen, DecisionWords.unseenLine(args("call", preview = "  \n")))
    }

    @Test
    fun `paths scope says the content is not covered`() =
        assertEquals(
            "This approval covers the tool and these paths and not the content.",
            DecisionWords.unseenLine(args("paths", truncated = true)),
        )

    @Test
    fun `a tool only scope says any arguments are covered and outranks a cut`() {
        val any = "This approval covers the tool with any arguments."
        assertEquals(any, DecisionWords.unseenLine(args("tool_identity")))
        assertEquals(any, DecisionWords.unseenLine(args("", truncated = true)))
    }

    @Test
    fun `a cut call preview says not all arguments are seen`() =
        assertEquals(
            "You are approving without seeing all arguments.",
            DecisionWords.unseenLine(args("call", truncated = true)),
        )

    @Test
    fun `a call preview cut inside its values still says not all arguments are seen`() {
        val cut = args("call", "{\n  \"repo\": \"x/y\",\n  \"body\": \"one ...[3162 bytes elided]... two\"\n}", truncated = true)
        assertEquals(3162L, ArgsTable.of("mcp.call", cut)?.last()?.cut?.bytes)
        assertEquals("You are approving without seeing all arguments.", DecisionWords.unseenLine(cut))
    }

    @Test
    fun `a whole call preview needs no line`() {
        assertNull(DecisionWords.unseenLine(args("call")))
        assertNull(DecisionWords.unseenLine(args("call", preview = "ls -la")))
    }

    // The cut note

    @Test
    fun `nothing cut means no note`() = assertNull(DecisionWords.cutNote(args("call", bytes = 5000)))

    @Test
    fun `a known total shows both sizes with commas`() {
        val preview = "x".repeat(2021)
        assertEquals("Cut. 2,021 of 5,000 bytes are shown.", DecisionWords.cutNote(args("call", preview, true, 5000)))
        assertEquals(
            "Cut. 2,021 of 1,234,567 bytes are shown.",
            DecisionWords.cutNote(args("call", preview, true, 1_234_567)),
        )
        assertEquals("Cut. 12 of 999 bytes are shown.", DecisionWords.cutNote(args("call", "x".repeat(12), true, 999)))
    }

    @Test
    fun `the band of a cut value counts the bytes not shown with commas`() {
        assertEquals("3,162 bytes not shown", DecisionWords.notShown(3162))
        assertEquals("28 bytes not shown", DecisionWords.notShown(28))
        assertEquals("1,234,567 bytes not shown", DecisionWords.notShown(1_234_567))
    }

    @Test
    fun `shown size counts utf8 bytes`() =
        assertEquals("Cut. 4 of 1,000 bytes are shown.", DecisionWords.cutNote(args("call", "éé", true, 1000)))

    @Test
    fun `an unknown or no larger total gives the general note`() {
        val general = "Cut. Part of this call is not shown."
        assertEquals(general, DecisionWords.cutNote(args("call", "abc", true, null)))
        assertEquals(general, DecisionWords.cutNote(args("call", "abc", true, 3)))
        assertEquals(general, DecisionWords.cutNote(args("call", "abc", true, 2)))
    }
}
