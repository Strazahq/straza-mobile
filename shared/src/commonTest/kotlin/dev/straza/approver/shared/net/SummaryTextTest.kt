package dev.straza.approver.shared.net

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The expected strings are what the server's approvals page renders for the same wire values. */
class SummaryTextTest {

    @Test
    fun `mcp call with app titles as words in app`() {
        assertEquals("request role in midpoint", SummaryText.title("mcp.call", "midpoint", "request_role"))
    }

    @Test
    fun `mcp call without app titles as bare words`() {
        assertEquals("request role", SummaryText.title("mcp.call", "", "request_role"))
    }

    @Test
    fun `every underscore becomes a space`() {
        assertEquals("add org member role in gh", SummaryText.title("mcp.call", "gh", "add_org_member_role"))
    }

    @Test
    fun `bare kinds read as the browser verb phrases`() {
        assertEquals("run a shell command", SummaryText.title("shell.exec", "", ""))
        assertEquals("read files", SummaryText.title("file.read", "", ""))
        assertEquals("write files", SummaryText.title("file.write", "", ""))
        assertEquals("edit files", SummaryText.title("file.edit", "", ""))
        assertEquals("fetch a URL", SummaryText.title("net.fetch", "", ""))
        assertEquals("start a background task", SummaryText.title("task.spawn", "", ""))
        assertEquals("a tool call", SummaryText.title("other", "", ""))
    }

    @Test
    fun `mcp call without a tool name falls back to the kind phrase`() {
        assertEquals("an MCP tool call", SummaryText.title("mcp.call", "", ""))
    }

    @Test
    fun `unknown kind renders raw not guessed`() {
        assertEquals("registry.push", SummaryText.title("registry.push", "", ""))
    }

    @Test
    fun `blank identity degrades to the generic phrase`() {
        assertEquals("a tool call", SummaryText.title("", "", ""))
        assertEquals("a tool call", SummaryText.title("", "midpoint", "request_role"))
    }

    @Test
    fun `action of an mcp call is the tool name as a capitalised phrase`() {
        assertEquals("Assign role", SummaryText.action("mcp.call", "assign_role"))
        assertEquals("Add org member", SummaryText.action("mcp.call", "add_org_member"))
    }

    @Test
    fun `action of a bare kind reads from the fixed table`() {
        assertEquals("Run shell command", SummaryText.action("shell.exec", ""))
        assertEquals("Read files", SummaryText.action("file.read", ""))
        assertEquals("Write files", SummaryText.action("file.write", ""))
        assertEquals("Edit files", SummaryText.action("file.edit", ""))
        assertEquals("Fetch URL", SummaryText.action("net.fetch", ""))
        assertEquals("Start background task", SummaryText.action("task.spawn", ""))
        assertEquals("MCP tool call", SummaryText.action("mcp.call", ""))
        assertEquals("Tool call", SummaryText.action("other", ""))
    }

    @Test
    fun `action of a blank identity is the generic phrase and an unknown kind is raw`() {
        assertEquals("Tool call", SummaryText.action("", ""))
        assertEquals("Tool call", SummaryText.action("", "request_role"))
        assertEquals("registry.push", SummaryText.action("registry.push", ""))
    }

    @Test
    fun `only a hook call of a local kind runs on the agent machine`() {
        for (kind in listOf("shell.exec", "file.read", "file.write", "file.edit")) {
            assertTrue(SummaryText.runsOnAgentMachine(kind, "hook"), kind)
        }
    }

    @Test
    fun `a fetch a spawned task an mcp call or an unknown kind can act elsewhere`() {
        for (kind in listOf("net.fetch", "task.spawn", "mcp.call", "other", "registry.push", "")) {
            assertFalse(SummaryText.runsOnAgentMachine(kind, "hook"), kind)
        }
    }

    @Test
    fun `a gateway lane or no lane says nothing about where the call runs`() {
        assertFalse(SummaryText.runsOnAgentMachine("shell.exec", "gateway"))
        assertFalse(SummaryText.runsOnAgentMachine("shell.exec", ""))
        assertFalse(SummaryText.runsOnAgentMachine("file.write", "HOOK"))
    }

    @Test
    fun `kind tag names the kinds the decision screen marks`() {
        assertEquals("MCP TOOL", SummaryText.kindTag("mcp.call"))
        assertEquals("SHELL", SummaryText.kindTag("shell.exec"))
        for (kind in listOf("file.read", "file.write", "file.edit")) assertEquals("FILE", SummaryText.kindTag(kind), kind)
        assertEquals("WEB", SummaryText.kindTag("net.fetch"))
        assertEquals("TASK", SummaryText.kindTag("task.spawn"))
    }

    @Test
    fun `kind tag of a blank or unknown kind is null so no kind is claimed`() {
        for (kind in listOf("", " ", "other", "registry.push", "MCP.CALL", "mcp.call ")) {
            assertNull(SummaryText.kindTag(kind), kind)
        }
    }

    @Test
    fun `kind line of an mcp call puts the exact tool name after the server`() {
        assertEquals("ghapp · issue_create" to 8, SummaryText.kindLine("mcp.call", "ghapp", "issue_create"))
        assertEquals("midpoint · disable_user" to 11, SummaryText.kindLine("mcp.call", "midpoint", "disable_user"))
    }

    @Test
    fun `kind line keeps the tool name exactly as sent`() {
        assertEquals("gh · Add_Org.member-v2" to 5, SummaryText.kindLine("mcp.call", "gh", "Add_Org.member-v2"))
    }

    @Test
    fun `kind line without a server is the tool name alone`() {
        assertEquals("issue_create" to 0, SummaryText.kindLine("mcp.call", "", "issue_create"))
        assertEquals("issue_create" to 0, SummaryText.kindLine("mcp.call", " ", "issue_create"))
    }

    @Test
    fun `kind line without a tool name stays the place alone`() {
        assertEquals("ghapp" to null, SummaryText.kindLine("mcp.call", "ghapp", ""))
        assertEquals("ghapp" to null, SummaryText.kindLine("mcp.call", "ghapp", "  "))
        assertEquals("" to null, SummaryText.kindLine("mcp.call", "", ""))
    }

    @Test
    fun `kind line of every other kind is the place unchanged`() {
        for (kind in listOf("shell.exec", "file.read", "file.write", "file.edit", "net.fetch", "task.spawn", "other", "")) {
            assertEquals("on the agent's machine" to null, SummaryText.kindLine(kind, "on the agent's machine", "rm_rf"), kind)
            assertEquals("" to null, SummaryText.kindLine(kind, "", "rm_rf"), kind)
        }
    }

    @Test
    fun `wire keeps the exact machine identity`() {
        assertEquals("mcp.call midpoint:request_role", SummaryText.wire("mcp.call", "midpoint", "request_role"))
        assertEquals("mcp.call request_role", SummaryText.wire("mcp.call", "", "request_role"))
        assertEquals("shell.exec", SummaryText.wire("shell.exec", "", ""))
        assertEquals("", SummaryText.wire("", "", ""))
    }
}
