package dev.straza.approver.shared.push

import dev.straza.approver.shared.net.ApiResult
import dev.straza.approver.shared.net.ApprovalApi
import dev.straza.approver.shared.security.Enrollment
import dev.straza.approver.shared.security.displayName
import dev.straza.approver.shared.security.projectKey
import dev.straza.approver.shared.ui.DeploymentSummary
import kotlin.coroutines.cancellation.CancellationException

/**
 * OtherDeployments carries one push route to every paired deployment except
 * the active one, each over its own client and with its own bearer. It
 * writes nothing and only reports which deployments took the route, so a
 * refusal from one of them, a 401 included, changes no pairing.
 */
object OtherDeployments {

    /** of returns the records of [stored] other than the one keyed [activeKey], in stored order, and none when nothing is active. */
    fun of(stored: List<Enrollment>, activeKey: String?): List<Enrollment> =
        if (activeKey == null) emptyList() else stored.filter { projectKey(it) != activeKey }

    /**
     * register sends [route] to each of [records] through the client
     * [clientFor] gives it, and returns by deployment key, in the order
     * given, whether that server took the route. Every record is tried: one
     * that fails or throws counts as not taken. Cancellation is passed on.
     */
    suspend fun register(
        records: List<Enrollment>,
        route: PushRoute,
        clientFor: (Enrollment) -> ApprovalApi,
    ): Map<String, Boolean> = records.associate { record ->
        projectKey(record) to attempt {
            PushRegistrar.register(clientFor(record), record.deviceToken, route).result is ApiResult.Ok
        }
    }

    /** unregister removes [route] from each of [records], best effort: every record is tried whatever the others answer or throw. */
    suspend fun unregister(
        records: List<Enrollment>,
        route: PushRoute,
        clientFor: (Enrollment) -> ApprovalApi,
    ) {
        for (record in records) {
            attempt {
                clientFor(record).unregisterPush(
                    record.deviceToken, route.kind, route.tokenOrEndpoint, route.p256dh, route.auth,
                )
                true
            }
        }
    }

    /** notReached returns the records [of] picks whose key is in [failed], in stored order, as the switcher names them. */
    fun notReached(stored: List<Enrollment>, activeKey: String?, failed: Set<String>): List<DeploymentSummary> =
        of(stored, activeKey).filter { projectKey(it) in failed }.map { DeploymentSummary(projectKey(it), it.displayName()) }

    private inline fun attempt(call: () -> Boolean): Boolean =
        try {
            call()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
}
