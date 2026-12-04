package dev.straza.approver.shared.flow

/**
 * Renders the decided-attribution wire values into the app's copy. The wording
 * follows the server's approvals page.
 */
object DecidedAttribution {

    /**
     * decider says who decided and where ("by kim via Slack"), or null when the
     * server names nobody. "you on this phone" needs the row's signing device
     * to be this enrollment. Legacy `api` rows and any surface this build does
     * not recognise read as a generic enrolled device.
     */
    fun decider(decidedBy: String?, surface: String?, deviceId: String?, thisDeviceId: String?): String? {
        if (byThisPhone(surface, deviceId, thisDeviceId)) return "by you on this phone"
        if (decidedBy == null) return null
        val where = when (surface) {
            null -> ""
            "phone" -> " from their phone"
            "browser" -> " from a browser"
            "console" -> " in the console"
            "slack" -> " via Slack"
            else -> " from an enrolled device"
        }
        return "by $decidedBy$where"
    }

    /** byThisPhone is true when a row was decided on a phone whose signing device is this enrollment. */
    fun byThisPhone(surface: String?, deviceId: String?, thisDeviceId: String?): Boolean =
        surface == "phone" && deviceId != null && deviceId == thisDeviceId

    /** The uppercase tag on the decider-reason block ("THIS PHONE", "SLACK"). */
    fun surfaceTag(surface: String?, deviceId: String?, thisDeviceId: String?): String? = when (surface) {
        null -> null
        "phone" -> if (deviceId != null && deviceId == thisDeviceId) "THIS PHONE" else "THEIR PHONE"
        "browser" -> "BROWSER"
        "console" -> "CONSOLE"
        "slack" -> "SLACK"
        else -> "DEVICE"
    }

    /**
     * requesterOnScreen is the decision screen's requester and the faint note
     * under it: a human subject reads "bob's agent" over "acting for bob". An
     * NHI subject is the agent itself and keeps the plain name, as does an
     * absent kind (an older server).
     */
    fun requesterOnScreen(requester: String, kind: String): Pair<String, String?> =
        if (kind == "human" && requester.isNotBlank()) "$requester's agent" to "acting for $requester" else requester to null

    /** requesterOnCard is the one-line form of [requesterOnScreen] for a list card. */
    fun requesterOnCard(requester: String, kind: String): String =
        if (kind == "human" && requester.isNotBlank()) "$requester's agent, for $requester" else requester

    fun isNhi(kind: String): Boolean = kind == "nhi"
}
