package dev.straza.approver.shared.push

import dev.straza.approver.shared.net.ApiResult
import dev.straza.approver.shared.net.ApprovalApi
import dev.straza.approver.shared.net.AuthRejection
import dev.straza.approver.shared.net.DecideAnswer
import dev.straza.approver.shared.net.EnrollResponse
import dev.straza.approver.shared.net.PendingRequest
import dev.straza.approver.shared.net.PushKind
import dev.straza.approver.shared.net.RenewedToken
import dev.straza.approver.shared.net.ResolvedPage
import dev.straza.approver.shared.protocol.Verdict
import dev.straza.approver.shared.security.DevicePublicKey
import dev.straza.approver.shared.security.Enrollment
import dev.straza.approver.shared.ui.DeploymentSummary
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class OtherDeploymentsTest {

    private fun record(id: String, name: String = id) = Enrollment(
        approverDeviceId = "device-$id",
        deviceToken = "bearer-$id",
        servers = listOf("https://$id.example"),
        pin = null,
        deviceName = "iPhone",
        projectId = id,
        projectName = name,
    )

    private val a = record("a", "Alpha")
    private val b = record("b", "Bravo")
    private val c = record("c", "Charlie")
    private val route = PushRoute(PushKind.APNS, "apns-address")

    /** RouteApi is one deployment's client: it answers both push calls with [answer] and records the bearer and address of each. */
    private class RouteApi(private val answer: () -> ApiResult<Unit> = { ApiResult.Ok(Unit) }) : ApprovalApi {
        val registered = mutableListOf<Pair<String, String>>()
        val removed = mutableListOf<Pair<String, String>>()

        override suspend fun registerPush(
            deviceToken: String,
            kind: PushKind,
            tokenOrEndpoint: String,
            p256dh: String?,
            auth: String?,
        ): ApiResult<Unit> {
            registered += deviceToken to tokenOrEndpoint
            return answer()
        }

        override suspend fun unregisterPush(
            deviceToken: String,
            kind: PushKind,
            tokenOrEndpoint: String,
            p256dh: String?,
            auth: String?,
        ): ApiResult<Unit> {
            removed += deviceToken to tokenOrEndpoint
            return answer()
        }

        override suspend fun unenroll(deviceToken: String): ApiResult<Unit> = error("not used")

        override suspend fun enroll(
            enrollToken: String,
            deviceName: String,
            publicKey: DevicePublicKey,
        ): ApiResult<EnrollResponse> = error("not used")

        override suspend fun pending(deviceToken: String): ApiResult<List<PendingRequest>> = error("not used")

        override suspend fun history(deviceToken: String, limit: Int, cursor: String?): ApiResult<ResolvedPage> =
            error("not used")

        override suspend fun renewToken(
            approverDeviceId: String,
            sign: suspend (ByteArray) -> ByteArray,
        ): ApiResult<RenewedToken> = error("not used")

        override suspend fun decide(
            deviceToken: String,
            requestId: String,
            verdict: Verdict,
            challenge: String,
            unixTs: Long,
            reason: String?,
            sign: suspend (ByteArray) -> ByteArray,
        ): ApiResult<DecideAnswer> = error("not used")
    }

    @Test
    fun othersAreEveryStoredRecordButTheActiveOneInStoredOrder() {
        assertEquals(listOf(a, c), OtherDeployments.of(listOf(a, b, c), activeKey = "b"))
        assertEquals(listOf(b, c), OtherDeployments.of(listOf(a, b, c), activeKey = "a"))
    }

    @Test
    fun withoutAnActiveDeploymentOrAnyOtherNothingIsPicked() {
        assertEquals(emptyList(), OtherDeployments.of(listOf(a, b), activeKey = null))
        assertEquals(emptyList(), OtherDeployments.of(listOf(a), activeKey = "a"))
        assertEquals(emptyList(), OtherDeployments.of(emptyList(), activeKey = "a"))
    }

    @Test
    fun eachDeploymentGetsTheRouteOverItsOwnClientWithItsOwnBearer() = runTest {
        val apis = mapOf("a" to RouteApi(), "c" to RouteApi())
        val outcomes = OtherDeployments.register(listOf(a, c), route) { apis.getValue(it.projectId) }
        assertEquals(listOf("bearer-a" to "apns-address"), apis.getValue("a").registered)
        assertEquals(listOf("bearer-c" to "apns-address"), apis.getValue("c").registered)
        assertEquals(mapOf("a" to true, "c" to true), outcomes)
    }

    @Test
    fun aRefusalAnOutageOrAThrowDoesNotStopTheRest() = runTest {
        val apis = linkedMapOf(
            "revoked" to RouteApi { ApiResult.Unauthorized(AuthRejection.DEVICE_REVOKED) },
            "expired" to RouteApi { ApiResult.Unauthorized(AuthRejection.TOKEN_EXPIRED) },
            "throws" to RouteApi { throw IllegalStateException("transport fault") },
            "pin" to RouteApi { ApiResult.Untrusted("pin mismatch") },
            "down" to RouteApi { ApiResult.Unreachable("timeout") },
            "refused" to RouteApi { ApiResult.ServerError(400, "bad token") },
            "ok" to RouteApi(),
        )
        val records = apis.keys.map { record(it) }
        val outcomes = OtherDeployments.register(records, route) { apis.getValue(it.projectId) }
        for ((key, api) in apis) assertEquals(listOf("bearer-$key" to "apns-address"), api.registered, key)
        assertEquals(apis.keys.toList(), outcomes.keys.toList())
        assertEquals(listOf(false, false, false, false, false, false, true), outcomes.values.toList())
    }

    @Test
    fun cancellationIsPassedOnAndNotCountedAsAFailure() = runTest {
        val api = RouteApi { throw CancellationException("stopped") }
        assertFailsWith<CancellationException> {
            OtherDeployments.register(listOf(a), route) { api }
        }
    }

    @Test
    fun unregisterTriesEveryDeploymentWithItsOwnBearer() = runTest {
        val apis = linkedMapOf(
            "throws" to RouteApi { throw IllegalStateException("transport fault") },
            "down" to RouteApi { ApiResult.Unreachable("timeout") },
            "ok" to RouteApi(),
        )
        OtherDeployments.unregister(apis.keys.map { record(it) }, route) { apis.getValue(it.projectId) }
        for ((key, api) in apis) {
            assertEquals(listOf("bearer-$key" to "apns-address"), api.removed, key)
            assertEquals(emptyList(), api.registered, key)
        }
    }

    @Test
    fun notReachedNamesTheFailedOthersInStoredOrder() {
        // The failed set holds the active key and a removed one too: neither is named.
        val missed = OtherDeployments.notReached(
            stored = listOf(a, b, c),
            activeKey = "a",
            failed = setOf("c", "removed", "a", "b"),
        )
        assertEquals(listOf(DeploymentSummary("b", "Bravo"), DeploymentSummary("c", "Charlie")), missed)
    }

    @Test
    fun notReachedIsEmptyWhenNothingFailedOrNothingIsActive() {
        assertEquals(emptyList(), OtherDeployments.notReached(listOf(a, b), "a", emptySet()))
        assertEquals(emptyList(), OtherDeployments.notReached(listOf(a, b), null, setOf("b")))
    }

    @Test
    fun notReachedUsesTheLocalNameAndTheSwitcherKey() {
        val renamed = b.copy(localLabel = "Staging")
        assertEquals(listOf(DeploymentSummary("b", "Staging")), OtherDeployments.notReached(listOf(a, renamed), "a", setOf("b")))
    }
}
