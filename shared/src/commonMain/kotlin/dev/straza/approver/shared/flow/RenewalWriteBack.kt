package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.RenewedToken
import dev.straza.approver.shared.security.Enrollment
import dev.straza.approver.shared.security.SecureStore
import dev.straza.approver.shared.security.projectKey

/**
 * The renewal write-back. The fresh token is written onto the current stored
 * record, so a rename or push-config change that landed while the signature
 * was in flight survives. It is written only when that record is still the
 * same pairing: a deployment re-paired mid-renewal has a new device row and a
 * token of its own, and a token minted for the old row must not land on it.
 * Nothing is written over a record that is gone or unreadable
 * ([SecureStore.update] is a no-op there).
 */
sealed interface RenewalWriteBack {
    data class Applied(val renewed: Enrollment) : RenewalWriteBack

    /** Gone, re-paired, or unreadable: nothing written; the caller clears `busy` and stops. */
    data object Dropped : RenewalWriteBack
}

object RenewalWriteBacks {
    /**
     * persist writes [renewed]'s token, and the server's name for the
     * deployment when the answer names the project id this pairing is keyed
     * on with a non-blank name. A pairing keyed by its host takes no name.
     */
    fun persist(
        store: SecureStore,
        bound: Enrollment,
        renewed: RenewedToken,
        nowEpochSeconds: Long,
    ): RenewalWriteBack {
        val current = store.find(projectKey(bound)) ?: return RenewalWriteBack.Dropped
        if (current.approverDeviceId != bound.approverDeviceId) return RenewalWriteBack.Dropped
        val serverName = renewed.project
            ?.takeIf { it.id.isNotBlank() && it.id == current.projectId && it.name.isNotBlank() }?.name
        val updated = current.copy(
            deviceToken = renewed.deviceToken,
            tokenExpiresAtEpochSeconds = renewed.expiresInSeconds.takeIf { it > 0 }?.let { nowEpochSeconds + it },
            projectName = serverName ?: current.projectName,
        )
        store.update(updated)
        return RenewalWriteBack.Applied(updated)
    }
}
