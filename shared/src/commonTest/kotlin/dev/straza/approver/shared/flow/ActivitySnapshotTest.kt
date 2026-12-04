package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ApiResult
import dev.straza.approver.shared.net.ApprovalApi
import dev.straza.approver.shared.net.AuthRejection
import dev.straza.approver.shared.net.DecideAnswer
import dev.straza.approver.shared.net.EnrollResponse
import dev.straza.approver.shared.net.PendingRequest
import dev.straza.approver.shared.net.PushKind
import dev.straza.approver.shared.net.RenewedToken
import dev.straza.approver.shared.net.ResolvedPage
import dev.straza.approver.shared.net.ResolvedRequest
import dev.straza.approver.shared.net.ResolvedState
import dev.straza.approver.shared.protocol.Verdict
import dev.straza.approver.shared.security.DevicePublicKey
import dev.straza.approver.shared.security.Enrollment
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

class ActivitySnapshotTest {

    private fun record(id: String, name: String = id) = Enrollment(
        approverDeviceId = "device-$id",
        deviceToken = "bearer-$id",
        servers = listOf("https://$id.example"),
        pin = null,
        deviceName = "iPhone",
        projectId = id,
        projectName = name,
    )

    private fun row(id: String, decidedAt: Long?) = ResolvedRequest(
        id, "nova", "aws:delete_bucket", "rule:s3.delete", ResolvedState.APPROVED, "kim", decidedAt,
    )

    /** HistoryApi is one deployment's client: it answers history calls from [answer] and records each call. */
    private class HistoryApi(
        private val answer: suspend (cursor: String?) -> ApiResult<ResolvedPage>,
    ) : ApprovalApi {
        val calls = mutableListOf<Triple<String, Int, String?>>()

        override suspend fun history(deviceToken: String, limit: Int, cursor: String?): ApiResult<ResolvedPage> {
            calls += Triple(deviceToken, limit, cursor)
            return answer(cursor)
        }

        override suspend fun enroll(enrollToken: String, deviceName: String, publicKey: DevicePublicKey): ApiResult<EnrollResponse> =
            error("not used")

        override suspend fun pending(deviceToken: String): ApiResult<List<PendingRequest>> = error("not used")

        override suspend fun registerPush(
            deviceToken: String, kind: PushKind, tokenOrEndpoint: String, p256dh: String?, auth: String?,
        ): ApiResult<Unit> = error("not used")

        override suspend fun unregisterPush(
            deviceToken: String, kind: PushKind, tokenOrEndpoint: String, p256dh: String?, auth: String?,
        ): ApiResult<Unit> = error("not used")

        override suspend fun unenroll(deviceToken: String): ApiResult<Unit> = error("not used")

        override suspend fun renewToken(
            approverDeviceId: String, sign: suspend (ByteArray) -> ByteArray,
        ): ApiResult<RenewedToken> = error("not used")

        override suspend fun decide(
            deviceToken: String, requestId: String, verdict: Verdict, challenge: String,
            unixTs: Long, reason: String?, sign: suspend (ByteArray) -> ByteArray,
        ): ApiResult<DecideAnswer> = error("not used")
    }

    private fun onePage(vararg rows: ResolvedRequest) = HistoryApi { ApiResult.Ok(ResolvedPage(rows.toList(), "")) }

    // fetch

    @Test
    fun theCursorIsWalkedToAnEmptyNextCursorThroughShortAndEmptyPages() = runTest {
        val pages = mapOf(
            null to ResolvedPage(listOf(row("r1", 3L), row("r2", 2L)), "c1"),
            "c1" to ResolvedPage(emptyList(), "c2"),
            "c2" to ResolvedPage(listOf(row("r3", 1L)), ""),
        )
        val api = HistoryApi { ApiResult.Ok(pages.getValue(it)) }
        val snapshot = ActivitySnapshot.fetch(listOf(record("a", "Alpha"))) { api }
        assertEquals(listOf(Triple("bearer-a", 200, null), Triple("bearer-a", 200, "c1"), Triple("bearer-a", 200, "c2")), api.calls)
        assertEquals(listOf("Alpha"), snapshot.sections.map { it.first })
        assertEquals(listOf("r1", "r2", "r3"), snapshot.sections.single().second.map { it.id })
        assertEquals(emptyList(), snapshot.unreached)
        assertEquals(emptyList(), snapshot.capped)
    }

    @Test
    fun aFailingDeploymentIsSkippedAndNamedAndTheRestAreKeptInStoredOrder() = runTest {
        val apis = linkedMapOf(
            "revoked" to HistoryApi { ApiResult.Unauthorized(AuthRejection.DEVICE_REVOKED) },
            "ok1" to onePage(row("x", 1L)),
            "down" to HistoryApi { ApiResult.Unreachable("timeout") },
            "pin" to HistoryApi { ApiResult.Untrusted("pin mismatch") },
            "cursor" to HistoryApi { ApiResult.ServerError(400, "invalid_cursor") },
            "throws" to HistoryApi { throw IllegalStateException("transport fault") },
            "ok2" to onePage(row("y", 2L)),
        )
        val snapshot = ActivitySnapshot.fetch(apis.keys.map { record(it) }) { apis.getValue(it.projectId) }
        assertEquals(listOf("ok1", "ok2"), snapshot.sections.map { it.first })
        assertEquals(listOf("revoked", "down", "pin", "cursor", "throws"), snapshot.unreached)
    }

    @OptIn(ExperimentalCoroutinesApi::class) // currentTime
    @Test
    fun theDeploymentsAreAskedAtTheSameTimeAndKeepTheirStoredOrder() = runTest {
        val slow = HistoryApi { delay(15_000); ApiResult.Ok(ResolvedPage(listOf(row("s", 1L)), "")) }
        val fast = HistoryApi { delay(1_000); ApiResult.Ok(ResolvedPage(listOf(row("f", 2L)), "")) }
        val apis = mapOf("slow" to slow, "fast" to fast)
        val snapshot = ActivitySnapshot.fetch(listOf(record("slow"), record("fast"))) { apis.getValue(it.projectId) }
        // One after the other would take 16 s of virtual time.
        assertEquals(15_000L, testScheduler.currentTime)
        assertEquals(listOf("slow", "fast"), snapshot.sections.map { it.first })
    }

    @Test
    fun aHistoryLongerThanThePageCapKeepsItsRowsAndIsNamedCapped() = runTest {
        var n = 0
        val endless = HistoryApi { ApiResult.Ok(ResolvedPage(listOf(row("r${n++}", 1L)), "more")) }
        val snapshot = ActivitySnapshot.fetch(listOf(record("big", "Prod"), record("small"))) {
            if (it.projectId == "big") endless else onePage(row("s", 1L))
        }
        assertEquals(ActivitySnapshot.MAX_PAGES, endless.calls.size)
        assertEquals(listOf("Prod", "small"), snapshot.sections.map { it.first })
        assertEquals(ActivitySnapshot.MAX_PAGES, snapshot.sections.first().second.size)
        assertEquals(listOf("Prod"), snapshot.capped)
        assertEquals(emptyList(), snapshot.unreached)
    }

    @Test
    fun cancellationIsPassedOnAndNotCountedAsUnreached() = runTest {
        val api = HistoryApi { throw CancellationException("stopped") }
        assertFailsWith<CancellationException> {
            ActivitySnapshot.fetch(listOf(record("a"))) { api }
        }
    }

    @Test
    fun thePageCapCoversTheNumberTheNoticeNames() {
        assertEquals(200_000, ActivitySnapshot.PAGE_SIZE * ActivitySnapshot.MAX_PAGES)
    }

    // doneNotice

    private fun snapshot(reached: Int, unreached: List<String> = emptyList(), capped: List<String> = emptyList()) =
        ActivitySnapshot(
            sections = (1..reached).map { "D$it" to emptyList() },
            unreached = unreached,
            capped = capped,
        )

    @Test
    fun everyDeploymentReachedAndNoCapShowsNoNotice() {
        assertNull(snapshot(reached = 3).doneNotice(shared = true))
    }

    @Test
    fun unreachedDeploymentsAreCountedAndNamed() {
        assertEquals(
            "Exported 2 of 3. Couldn't reach Acme EU.",
            snapshot(reached = 2, unreached = listOf("Acme EU")).doneNotice(shared = true),
        )
        assertEquals(
            "Exported 1 of 3. Couldn't reach Alpha, Bravo.",
            snapshot(reached = 1, unreached = listOf("Alpha", "Bravo")).doneNotice(shared = true),
        )
    }

    @Test
    fun aCappedDeploymentGetsItsOwnSentence() {
        assertEquals(
            "Only the newest 200,000 decisions of Prod are in the file.",
            snapshot(reached = 2, capped = listOf("Prod")).doneNotice(shared = true),
        )
        assertEquals(
            "Only the newest 200,000 decisions of Prod are in the file. " +
                "Only the newest 200,000 decisions of Staging are in the file.",
            snapshot(reached = 2, capped = listOf("Prod", "Staging")).doneNotice(shared = true),
        )
    }

    @Test
    fun theCapSentenceFollowsTheUnreachedOne() {
        assertEquals(
            "Exported 2 of 3. Couldn't reach Acme EU. Only the newest 200,000 decisions of Prod are in the file.",
            snapshot(reached = 2, unreached = listOf("Acme EU"), capped = listOf("Prod")).doneNotice(shared = true),
        )
    }

    @Test
    fun noDeploymentReachedSaysSoWhateverTheSheet() {
        val none = snapshot(reached = 0, unreached = listOf("A", "B"))
        assertEquals("Couldn't reach any deployment to export.", none.doneNotice(shared = false))
        assertEquals("Couldn't reach any deployment to export.", none.doneNotice(shared = true))
    }

    @Test
    fun aSheetThatDidNotOpenWinsOverTheRest() {
        assertEquals(
            "Couldn't open the share sheet.",
            snapshot(reached = 2, unreached = listOf("C"), capped = listOf("D1")).doneNotice(shared = false),
        )
        assertEquals("Couldn't open the share sheet.", snapshot(reached = 1).doneNotice(shared = false))
    }

    // fileName

    private val dec4Noon = 1_733_313_600L // 2024-12-04T12:00:00Z

    private fun rows(vararg decidedAt: Long?) = ActivitySnapshot(
        sections = listOf("A" to decidedAt.mapIndexed { i, t -> row("r$i", t) }),
    )

    @Test
    fun theFileNameSpansTheOldestAndNewestDecisionAcrossDeployments() {
        val snapshot = ActivitySnapshot(
            sections = listOf(
                "A" to listOf(row("a1", dec4Noon), row("a2", 1_730_721_600L)), // 2024-11-04
                "B" to listOf(row("b1", 1_730_462_400L)), // 2024-11-01
            ),
        )
        assertEquals("straza-activity-2024-11-01-to-2024-12-04.csv", snapshot.fileName(nowEpochSeconds = dec4Noon))
    }

    @Test
    fun oneDayGivesOneDate() {
        assertEquals("straza-activity-2024-12-04.csv", rows(dec4Noon, dec4Noon - 3_600).fileName(nowEpochSeconds = 0L))
    }

    @Test
    fun theDatesAreUtcDays() {
        // 23:59:59 and the next second fall on two UTC days.
        val lastSecond = 1_733_356_799L // 2024-12-04T23:59:59Z
        assertEquals(
            "straza-activity-2024-12-04-to-2024-12-05.csv",
            rows(lastSecond + 1, lastSecond).fileName(nowEpochSeconds = 0L),
        )
    }

    @Test
    fun rowsWithoutATimeAreLeftOutOfTheRange() {
        assertEquals("straza-activity-2024-12-04.csv", rows(null, dec4Noon, null).fileName(nowEpochSeconds = 0L))
    }

    @Test
    fun noRowsOrNoTimesNameTheFileForToday() {
        assertEquals("straza-activity-2024-12-04.csv", ActivitySnapshot(emptyList()).fileName(dec4Noon))
        assertEquals("straza-activity-2024-12-04.csv", rows().fileName(dec4Noon))
        assertEquals("straza-activity-2024-12-04.csv", rows(null, null).fileName(dec4Noon))
    }

    // isStaleExport

    @Test
    fun anExportIsKeptForFifteenMinutes() {
        val written = 1_733_313_600_000L
        assertFalse(ActivitySnapshot.isStaleExport(written, nowMillis = written))
        assertFalse(ActivitySnapshot.isStaleExport(written, nowMillis = written + 15 * 60_000L - 1))
        assertTrue(ActivitySnapshot.isStaleExport(written, nowMillis = written + 15 * 60_000L))
        assertTrue(ActivitySnapshot.isStaleExport(written, nowMillis = written + 24 * 3_600_000L))
    }

    @Test
    fun aTimeInTheFutureOrNoTimeCountsAsStale() {
        val now = 1_733_313_600_000L
        // A clock set back would otherwise keep the file for as long as it is wrong.
        assertTrue(ActivitySnapshot.isStaleExport(now + 60_000L, nowMillis = now))
        // File.lastModified() answers 0 when it cannot tell.
        assertTrue(ActivitySnapshot.isStaleExport(0L, nowMillis = now))
    }
}
