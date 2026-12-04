package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ArgsPreview

/** DecisionWords holds the decision screen's plain sentences about what an approval covers. */
object DecisionWords {

    /**
     * appliesTo says what the approval's fingerprint covers when that is more
     * than the call, or null when it covers exactly the call. Only `call` is
     * exact, so an absent preview or a scope this build does not know reads as the tool only.
     */
    fun appliesTo(args: ArgsPreview?): String? = when (args?.bindingScope) {
        "call" -> null
        "paths" -> "the tool and these paths, not the content"
        else -> "the tool, not this specific call"
    }

    /** agentStatus says what the AI agent does while the person decides, or null when the lane says nothing. */
    fun agentStatus(isTicket: Boolean, lane: String, kind: String): String? = when {
        isTicket -> "moved on, runs this only after approval"
        lane == "gateway" -> "waiting for the decision"
        lane == "hook" && kind == "shell.exec" -> "retries the command after approval"
        lane == "hook" -> "retries the call after approval"
        else -> null
    }

    /** unseenLine is the one warning above the verbs when the person cannot see the whole call, or null. */
    fun unseenLine(args: ArgsPreview?): String? = when {
        args == null || args.preview.isBlank() -> "You are approving without seeing the arguments."
        args.bindingScope == "paths" -> "This approval covers the tool and these paths and not the content."
        appliesTo(args) != null -> "This approval covers the tool with any arguments."
        args.truncated -> "You are approving without seeing all arguments."
        else -> null
    }

    /** cutNote says how much of a cut preview is shown, or null when nothing was cut. */
    fun cutNote(args: ArgsPreview): String? {
        if (!args.truncated) return null
        val shown = args.preview.encodeToByteArray().size.toLong()
        val total = args.bytes
        return if (total != null && total > shown) {
            "Cut. ${grouped(shown)} of ${grouped(total)} bytes are shown."
        } else {
            "Cut. Part of this call is not shown."
        }
    }

    /** notShown is the line on the band of a value the server cut, with the [bytes] it left out. */
    fun notShown(bytes: Long): String = "${grouped(bytes)} bytes not shown"

    private fun grouped(n: Long): String {
        val digits = n.toString()
        val out = StringBuilder()
        digits.forEachIndexed { i, c ->
            if (i > 0 && (digits.length - i) % 3 == 0) out.append(',')
            out.append(c)
        }
        return out.toString()
    }
}
