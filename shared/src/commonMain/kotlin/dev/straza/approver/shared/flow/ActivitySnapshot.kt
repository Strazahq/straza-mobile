package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ApiResult
import dev.straza.approver.shared.net.ApprovalApi
import dev.straza.approver.shared.net.ResolvedRequest
import dev.straza.approver.shared.security.Enrollment
import dev.straza.approver.shared.security.displayName
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * ActivitySnapshot is the resolved history of every paired deployment,
 * gathered for one CSV export. It only reads: a deployment that fails, a 401
 * included, is named in [unreached] and changes no pairing.
 */
data class ActivitySnapshot(
    /** sections holds each reached deployment's display name and rows, newest first, in stored order. */
    val sections: List<Pair<String, List<ResolvedRequest>>>,
    /** unreached names the deployments that did not answer, in stored order. */
    val unreached: List<String> = emptyList(),
    /** capped names the deployments whose history ran past the page cap. Their newest rows are in [sections]. */
    val capped: List<String> = emptyList(),
) {

    /** fileName names the file by the UTC days of the oldest and newest decision, or today when no row has a time. */
    fun fileName(nowEpochSeconds: Long): String {
        val times = sections.flatMap { (_, rows) -> rows.mapNotNull { it.decidedAtEpochSeconds } }
        val oldest = utcDay(times.minOrNull() ?: nowEpochSeconds)
        val newest = utcDay(times.maxOrNull() ?: nowEpochSeconds)
        return if (oldest == newest) "straza-activity-$oldest.csv" else "straza-activity-$oldest-to-$newest.csv"
    }

    /** doneNotice is the line shown once the export ends, or null when every deployment is in the file whole. */
    fun doneNotice(shared: Boolean): String? {
        if (sections.isEmpty()) return "Couldn't reach any deployment to export."
        if (!shared) return "Couldn't open the share sheet."
        val lines = mutableListOf<String>()
        if (unreached.isNotEmpty()) {
            lines += "Exported ${sections.size} of ${sections.size + unreached.size}. " +
                "Couldn't reach ${unreached.joinToString(", ")}."
        }
        capped.forEach { lines += "Only the newest 200,000 decisions of $it are in the file." }
        return lines.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    companion object {
        /** PAGE_SIZE is the server's ceiling for one history page. */
        internal const val PAGE_SIZE = 200

        /** MAX_PAGES stops a runaway walk. With [PAGE_SIZE] it is the 200,000 that [doneNotice] names. */
        internal const val MAX_PAGES = 1000

        private const val KEEP_EXPORT_MILLIS = 15 * 60 * 1000L

        /** fetch asks all [records] at once, each over its own client and bearer. Cancellation is passed on. */
        suspend fun fetch(records: List<Enrollment>, clientFor: (Enrollment) -> ApprovalApi): ActivitySnapshot {
            val walks = coroutineScope {
                records.map { record -> async { walk(record, clientFor) } }.awaitAll()
            }
            val sections = mutableListOf<Pair<String, List<ResolvedRequest>>>()
            val unreached = mutableListOf<String>()
            val capped = mutableListOf<String>()
            records.zip(walks).forEach { (record, walk) ->
                val name = record.displayName()
                if (walk == null) {
                    unreached += name
                } else {
                    sections += name to walk.rows
                    if (walk.capped) capped += name
                }
            }
            return ActivitySnapshot(sections, unreached, capped)
        }

        /**
         * isStaleExport tells whether an export written at [modifiedAtMillis] may go. The receiving app
         * can read it after the sheet closes, so it stays 15 minutes. A future or unknown (0) time is stale.
         */
        fun isStaleExport(modifiedAtMillis: Long, nowMillis: Long): Boolean =
            modifiedAtMillis <= 0L || modifiedAtMillis > nowMillis || nowMillis - modifiedAtMillis >= KEEP_EXPORT_MILLIS

        private class Walk(val rows: List<ResolvedRequest>, val capped: Boolean)

        /**
         * walk follows the cursor to an empty next_cursor, as a filtered short page can still carry one.
         * Null when any page fails, an invalid_cursor 400 included. A failure here is never a revocation.
         */
        private suspend fun walk(record: Enrollment, clientFor: (Enrollment) -> ApprovalApi): Walk? {
            try {
                val api = clientFor(record)
                val rows = mutableListOf<ResolvedRequest>()
                var cursor: String? = null
                repeat(MAX_PAGES) {
                    val answer = api.history(record.deviceToken, limit = PAGE_SIZE, cursor = cursor)
                    if (answer !is ApiResult.Ok) return null
                    rows += answer.value.items
                    if (answer.value.nextCursor.isEmpty()) return Walk(rows, capped = false)
                    cursor = answer.value.nextCursor
                }
                return Walk(rows, capped = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
        }

        private fun utcDay(epochSeconds: Long): String = ActivityCsv.isoUtc(epochSeconds).substring(0, 10)
    }
}
