package dev.straza.approver.shared.flow

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DecidedAttributionTest {

    @Test
    fun `you on this phone only when the signing device is this enrollment`() {
        assertEquals("by you on this phone", DecidedAttribution.decider("kim", "phone", "apd_1", "apd_1"))
        assertEquals("by you on this phone", DecidedAttribution.decider(null, "phone", "apd_1", "apd_1"))
        assertEquals("by kim from their phone", DecidedAttribution.decider("kim", "phone", "apd_2", "apd_1"))
        // A phone row with no device id must not claim to be this phone, and
        // neither may any row when this enrollment's id is unknown.
        assertEquals("by kim from their phone", DecidedAttribution.decider("kim", "phone", null, "apd_1"))
        assertEquals("by kim from their phone", DecidedAttribution.decider("kim", "phone", null, null))
    }

    @Test
    fun `the decider surface table`() {
        assertEquals("by kim from a browser", DecidedAttribution.decider("kim", "browser", null, null))
        assertEquals("by kim in the console", DecidedAttribution.decider("kim", "console", null, null))
        assertEquals("by kim via Slack", DecidedAttribution.decider("kim", "slack", null, null))
    }

    @Test
    fun `legacy api and unknown surfaces read as an enrolled device`() {
        assertEquals("by kim from an enrolled device", DecidedAttribution.decider("kim", "api", null, null))
        assertEquals("by kim from an enrolled device", DecidedAttribution.decider("kim", "hologram", "apd_1", "apd_1"))
    }

    @Test
    fun `no surface gives the bare name and no name gives nothing`() {
        assertEquals("by kim", DecidedAttribution.decider("kim", null, "apd_1", "apd_1"))
        assertNull(DecidedAttribution.decider(null, "slack", null, null))
        assertNull(DecidedAttribution.decider(null, null, null, null))
        assertNull(DecidedAttribution.surfaceTag(null, null, null))
    }

    @Test
    fun `the tag table`() {
        assertEquals("THIS PHONE", DecidedAttribution.surfaceTag("phone", "apd_1", "apd_1"))
        assertEquals("THEIR PHONE", DecidedAttribution.surfaceTag("phone", "apd_2", "apd_1"))
        assertEquals("SLACK", DecidedAttribution.surfaceTag("slack", null, null))
        assertEquals("DEVICE", DecidedAttribution.surfaceTag("api", null, null))
    }

    @Test
    fun `the screen names the agent of a human subject with a note and keeps any other name plain`() {
        assertEquals("bob's agent" to "acting for bob", DecidedAttribution.requesterOnScreen("bob", "human"))
        assertEquals("svc-batch" to null, DecidedAttribution.requesterOnScreen("svc-batch", "nhi"))
        // An older server sends no kind.
        assertEquals("nova" to null, DecidedAttribution.requesterOnScreen("nova", ""))
        // A human kind with no name must not render "'s agent".
        assertEquals("" to null, DecidedAttribution.requesterOnScreen("", "human"))
    }

    @Test
    fun `the card names the agent of a human subject and keeps any other name plain`() {
        assertEquals("dana's agent, for dana", DecidedAttribution.requesterOnCard("dana", "human"))
        assertEquals("scout", DecidedAttribution.requesterOnCard("scout", "nhi"))
        assertEquals("nova", DecidedAttribution.requesterOnCard("nova", ""))
        assertEquals("", DecidedAttribution.requesterOnCard("", "human"))
    }
}
