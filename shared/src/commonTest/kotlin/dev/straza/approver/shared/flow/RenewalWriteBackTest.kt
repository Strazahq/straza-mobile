package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.RenewedToken
import dev.straza.approver.shared.protocol.ProjectRef
import dev.straza.approver.shared.security.BlobRead
import dev.straza.approver.shared.security.EncryptedBlobStore
import dev.straza.approver.shared.security.Enrollment
import dev.straza.approver.shared.security.SecureStore
import dev.straza.approver.shared.security.projectKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private class WriteBackFakeBlob : EncryptedBlobStore {
    var bytes: ByteArray? = null
    var unreadable: String? = null
    var writes = 0
    override fun read(): BlobRead =
        unreadable?.let { BlobRead.Unreadable(it) } ?: bytes?.let { BlobRead.Bytes(it) } ?: BlobRead.Absent
    override fun write(bytes: ByteArray) { this.bytes = bytes; writes++ }
    override fun clear() { bytes = null }
}

class RenewalWriteBackTest {

    private val now = 1_789_000_000L
    private val bound = Enrollment("apd_1", "old", listOf("https://a.example"), null, "pixel", projectId = "p1", keyRef = "p1")

    private fun storeWith(vararg records: Enrollment): Pair<SecureStore, WriteBackFakeBlob> {
        val blob = WriteBackFakeBlob()
        val store = SecureStore(blob)
        records.forEach(store::upsert)
        return store to blob
    }

    @Test
    fun `writes the new token and deadline onto the stored record`() {
        val (store, _) = storeWith(bound)
        val result = RenewalWriteBacks.persist(store, bound, RenewedToken("fresh", 2_592_000), now)
        val applied = assertIs<RenewalWriteBack.Applied>(result)
        assertEquals("fresh", applied.renewed.deviceToken)
        assertEquals(now + 2_592_000, applied.renewed.tokenExpiresAtEpochSeconds)
        assertEquals("fresh", store.find("p1")?.deviceToken)
    }

    @Test
    fun `a rename that landed during the signature survives an answer without a project`() {
        val (store, _) = storeWith(bound)
        store.update(bound.copy(localLabel = "Prod (EU)"))
        val applied = assertIs<RenewalWriteBack.Applied>(RenewalWriteBacks.persist(store, bound, RenewedToken("fresh", 10), now))
        assertEquals("Prod (EU)", applied.renewed.localLabel)
        assertEquals("Prod (EU)", store.find("p1")?.localLabel)
    }

    @Test
    fun `a deployment re-paired mid-renewal keeps its own token - the old row's token is dropped`() {
        val (store, blob) = storeWith(bound.copy(approverDeviceId = "apd_2", deviceToken = "theirs", keyRef = "p1"))
        val before = blob.writes
        val renewed = RenewedToken("fresh-for-apd_1", 10, ProjectRef("p1", "Renamed"))
        assertIs<RenewalWriteBack.Dropped>(RenewalWriteBacks.persist(store, bound, renewed, now))
        assertEquals(before, blob.writes, "nothing may be written onto the re-paired record")
        assertEquals("theirs", store.find("p1")?.deviceToken)
        assertNull(store.find("p1")?.projectName)
    }

    @Test
    fun `a record retired meanwhile is not resurrected`() {
        val (store, blob) = storeWith(bound)
        store.remove("p1")
        val before = blob.writes
        val renewed = RenewedToken("fresh", 10, ProjectRef("p1", "Renamed"))
        assertIs<RenewalWriteBack.Dropped>(RenewalWriteBacks.persist(store, bound, renewed, now))
        assertEquals(before, blob.writes)
        assertNull(store.find("p1"))
    }

    @Test
    fun `an unreadable store gets nothing written`() {
        val (store, blob) = storeWith(bound)
        blob.unreadable = "KeyStoreException"
        val before = blob.writes
        assertIs<RenewalWriteBack.Dropped>(RenewalWriteBacks.persist(store, bound, RenewedToken("fresh", 10), now))
        assertEquals(before, blob.writes)
    }

    @Test
    fun `an absent expires_in leaves the deadline unknown rather than inventing one`() {
        val (store, _) = storeWith(bound.copy(tokenExpiresAtEpochSeconds = 123L))
        val applied = assertIs<RenewalWriteBack.Applied>(RenewalWriteBacks.persist(store, bound, RenewedToken("fresh", 0), now))
        assertNull(applied.renewed.tokenExpiresAtEpochSeconds)
    }

    // The server's name for the deployment

    private val named = bound.copy(projectName = "Acme")

    /** Persists [project] with a fresh token onto [record] and returns the stored record. */
    private fun persistedWith(record: Enrollment, project: ProjectRef?): Enrollment {
        val (store, _) = storeWith(record)
        val applied = assertIs<RenewalWriteBack.Applied>(
            RenewalWriteBacks.persist(store, record, RenewedToken("fresh", 600, project), now),
        )
        val stored = store.find(projectKey(record))
        assertEquals(applied.renewed, stored)
        assertEquals("fresh", stored?.deviceToken, "the token is written whatever the project says")
        assertEquals(now + 600, stored?.tokenExpiresAtEpochSeconds)
        return stored!!
    }

    @Test
    fun `the server's name is stored when the answer names this pairing's project`() {
        assertEquals("Acme EU", persistedWith(named, ProjectRef("p1", "Acme EU")).projectName)
    }

    @Test
    fun `a name for another project is not stored`() {
        assertEquals("Acme", persistedWith(named, ProjectRef("p2", "Other")).projectName)
    }

    @Test
    fun `a project with a blank id is not stored`() {
        for (id in listOf("", "  ")) {
            assertEquals("Acme", persistedWith(named, ProjectRef(id, "Other")).projectName, "id '$id'")
        }
    }

    @Test
    fun `a pairing keyed by its host takes no name`() {
        val legacy = Enrollment("apd_1", "old", listOf("https://a.example"), null, "pixel", projectName = "Acme")
        for (id in listOf("", "p1")) {
            assertEquals("Acme", persistedWith(legacy, ProjectRef(id, "Other")).projectName, "id '$id'")
        }
    }

    @Test
    fun `a blank name is not stored`() {
        for (name in listOf("", "   ")) {
            assertEquals("Acme", persistedWith(named, ProjectRef("p1", name)).projectName, "name '$name'")
        }
    }

    @Test
    fun `an answer without a project leaves the name`() {
        assertEquals("Acme", persistedWith(named, null).projectName)
    }
}
