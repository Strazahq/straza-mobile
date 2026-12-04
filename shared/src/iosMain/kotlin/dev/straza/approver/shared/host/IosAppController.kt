@file:OptIn(ExperimentalForeignApi::class)

package dev.straza.approver.shared.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.straza.approver.shared.flow.ActivityCsv
import dev.straza.approver.shared.flow.ActivityScreen
import dev.straza.approver.shared.flow.ActivitySnapshot
import dev.straza.approver.shared.flow.ApprovalFlow
import dev.straza.approver.shared.flow.ApprovalScreen
import dev.straza.approver.shared.flow.Convergence
import dev.straza.approver.shared.flow.newerStoredToken
import dev.straza.approver.shared.flow.RenewalWriteBack
import dev.straza.approver.shared.flow.RenewalWriteBacks
import dev.straza.approver.shared.flow.StartupRead
import dev.straza.approver.shared.flow.StartupReads
import dev.straza.approver.shared.flow.DecisionOutcome
import dev.straza.approver.shared.flow.StartupDecision
import dev.straza.approver.shared.flow.UnconfirmedDecision
import dev.straza.approver.shared.net.ApiResult
import dev.straza.approver.shared.net.ApprovalApi
import dev.straza.approver.shared.net.AuthRejection
import dev.straza.approver.shared.net.PendingRequest
import dev.straza.approver.shared.net.ResolvedState
import dev.straza.approver.shared.net.StrazaClient
import dev.straza.approver.shared.protocol.EnrollmentPayload
import dev.straza.approver.shared.protocol.EnrollmentQr
import dev.straza.approver.shared.protocol.Verdict
import dev.straza.approver.shared.push.BareUuid
import dev.straza.approver.shared.push.FcmStatus
import dev.straza.approver.shared.push.OsAlerts
import dev.straza.approver.shared.push.OtherDeployments
import dev.straza.approver.shared.push.PushBridge
import dev.straza.approver.shared.push.PushConsent
import dev.straza.approver.shared.push.PushEnvelope
import dev.straza.approver.shared.push.PushPrefs
import dev.straza.approver.shared.push.PushRegistrar
import dev.straza.approver.shared.push.PushRoute
import dev.straza.approver.shared.push.PushRouteStatus
import dev.straza.approver.shared.push.PushSettingsUi
import dev.straza.approver.shared.push.PushTransportPref
import dev.straza.approver.shared.net.PushKind
import dev.straza.approver.shared.security.DeviceKeyStore
import dev.straza.approver.shared.security.DeviceKeyStoreException
import dev.straza.approver.shared.security.Enrollment
import dev.straza.approver.shared.security.KeyState
import dev.straza.approver.shared.security.PlatformContext
import dev.straza.approver.shared.security.SecureStore
import dev.straza.approver.shared.security.UserAuthPolicy
import dev.straza.approver.shared.security.displayName
import dev.straza.approver.shared.security.projectKey
import dev.straza.approver.shared.security.projectKeyFor
import dev.straza.approver.shared.ui.AppActions
import dev.straza.approver.shared.ui.ApprovalTab
import dev.straza.approver.shared.ui.DeploymentSummary
import dev.straza.approver.shared.ui.ReplacePrompt
import dev.straza.approver.shared.ui.UiState
import dev.straza.approver.shared.ui.keepsPairingScreen
import dev.straza.approver.shared.ui.keyCreationFailedMessage
import dev.straza.approver.shared.ui.signFailedNotice
import dev.straza.approver.shared.ui.ticksEverySecond
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSOperationQueue
import platform.Foundation.timeIntervalSince1970
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAErrorBiometryLockout
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthenticationWithBiometrics
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIDevice
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationOptionTimeSensitive
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNNotificationSettingDisabled
import platform.UserNotifications.UNNotificationSettings
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

/** NSUserDefaults key for the push opt-in answer (a [PushConsent] name). */
private const val PUSH_CONSENT_KEY = "straza.push.consent.v1"

/**
 * The iOS app controller. State is main-confined and async results are
 * guarded by an epoch. A push only triggers a fetch over the authenticated
 * channel and does not replace the poll: APNs keeps one undelivered
 * notification.
 *
 * Signing must run off main: the key's `.biometryCurrentSet` access control
 * runs Face ID inside `SecKeyCreateSignature`, and on main the prompt
 * deadlocks. `keyState()` reading Present does not prove the key signs, so
 * only an absent key converges at startup.
 */
class IosAppController : AppActions {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val store = SecureStore(PlatformContext())

    private var enrollment: Enrollment? = null
    private var flow: ApprovalFlow? = null
    private var api: ApprovalApi? = null
    private var pollJob: Job? = null
    private var tickJob: Job? = null
    private var startJob: Job? = null

    /** The parsed payload awaiting the user's replace-pairing decision. */
    private var pendingReplace: EnrollmentPayload? = null

    /** Bumped on every active-deployment change. An async result captured
     *  under an older epoch is dropped. Main-confined, so no lock is needed. */
    private var epoch = 0

    /**
     * The deployment key of a decision in flight, or null. Unlike `busy`,
     * which a foreground [start] resets, it holds until the decision's
     * coroutine ends. Main-confined.
     */
    private var decidingKey: String? = null

    /** An Activity export is running. Main-confined. */
    private var exporting = false

    /** The server's answer to the last APNs route registration. */
    private var pushStatus: PushRouteStatus = PushRouteStatus.None

    /** apnsRegisteredAt is when the active deployment last took the APNs route, epoch seconds, or null. */
    private var apnsRegisteredAt: Long? = null

    /** apnsFailedKeys holds the keys of the paired deployments whose last APNs route registration failed. */
    private val apnsFailedKeys = mutableSetOf<String>()

    /** othersJob is the APNs route work with the other paired deployments; see [registerApnsRouteWithOthers]. */
    private var othersJob: Job? = null

    /** The last [PushBridge] sequence numbers acted on, so a replayed event
     *  is handled once. */
    private var lastReceivedSeq = 0L
    private var lastOpenedSeq = 0L

    /** Limits the notification permission request to once per process. */
    private var notificationAskFired = false

    /**
     * The push opt-in answer, kept in NSUserDefaults because it is a UI
     * preference, not a credential. It gates both the OS permission prompt
     * and the server route registration.
     */
    private var pushConsent: PushConsent
        get() = NSUserDefaults.standardUserDefaults.stringForKey(PUSH_CONSENT_KEY)
            ?.let { name -> PushConsent.entries.firstOrNull { it.name == name } }
            ?: PushConsent.UNDECIDED
        set(value) {
            NSUserDefaults.standardUserDefaults.setObject(value.name, forKey = PUSH_CONSENT_KEY)
        }

    var state by mutableStateOf<UiState>(UiState.NeedsEnrollment())
        private set

    /** signing is true while a decision or a renewal is being signed, which is when Face ID can be on screen. Main-confined. */
    var signing = false
        private set

    init {
        // Every foreground re-reads the enrollment, which may have been revoked
        // while away. Every background stops the poll and the tick.
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> start() }
        center.addObserverForName(
            name = UIApplicationWillResignActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> stop() }

        // PushBridge collectors live as long as the controller and are not
        // tied to start()/stop(): a token that arrives in the background must
        // still be registered, and the cached cold-start tap replays here.
        scope.launch {
            PushBridge.apnsToken.collect { token ->
                if (token != null) {
                    registerApnsRoute()
                    registerApnsRouteWithOthers()
                }
            }
        }
        scope.launch {
            PushBridge.received.collect { event ->
                if (event == null || event.seq <= lastReceivedSeq) return@collect
                lastReceivedSeq = event.seq
                onPushEnvelope(event.envelope, fromTap = false)
            }
        }
        scope.launch {
            PushBridge.opened.collect { event ->
                if (event == null || event.seq <= lastOpenedSeq) return@collect
                lastOpenedSeq = event.seq
                onPushEnvelope(event.envelope, fromTap = true)
            }
        }

        start()
    }

    // Lifecycle

    fun start() {
        pendingReplace = null
        // Read off main; startJob and the epoch guard drop a stale result.
        // Concurrent Keychain reads are safe (SecItem calls are atomic per item).
        startJob?.cancel()
        val startedEpoch = epoch
        val held = enrollment
        startJob = scope.launch {
            val read = withContext(Dispatchers.Default) {
                // An unreadable Keychain item (locked device, unexpected
                // status) destroys nothing: a held session keeps running and
                // a cold start shows the reason.
                StartupReads.resolve(
                    snapshot = store.snapshot(),
                    held = held,
                    keyStateOf = { keyRef -> DeviceKeyStore(keyRef).keyState() },
                )
            }
            if (epoch != startedEpoch) return@launch
            val snapshot = when (read) {
                is StartupRead.Unreadable -> {
                    state = UiState.NeedsEnrollment(error = StartupReads.unreadableMessage(read.reason))
                    return@launch
                }
                is StartupRead.Ready -> read
            }
            val all = snapshot.all
            val active = snapshot.active
            // A key lookup failure reads Indeterminate, which Convergence
            // proceeds on. Only its Absent and orphan cases act.
            val decision = Convergence.onStartup(active, snapshot.keyState)
            // A system alert during pairing (camera permission sheet, call
            // banner, Control Center) sends the app through resign and
            // become-active. The pairing screen is left alone unless the
            // decision is to converge. The Keychain outlives an uninstall, so
            // a fresh install can already hold a deployment at this point.
            if (keepsPairingScreen(state, decision)) return@launch
            when (decision) {
                is StartupDecision.Enroll -> state = UiState.NeedsEnrollment()

                is StartupDecision.Converge -> {
                    if (active != null) {
                        DeviceKeyStore(active.keyRef).deleteKey()
                        store.remove(projectKey(active))
                        convergeAfterActiveRemoved(reason = decision.reason, notice = decision.reason)
                    } else {
                        wipe()
                        state = UiState.NeedsEnrollment(error = decision.reason)
                    }
                }

                is StartupDecision.Proceed -> {
                    adopt(decision.enrollment)
                    state = approvalsLoading(all.map { DeploymentSummary(projectKey(it), it.displayName()) })
                    startPolling()
                    startTicking()
                    ensureNotificationAuthorization()
                    registerApnsRoute()
                    registerApnsRouteWithOthers()
                }
            }
        }
    }

    fun stop() {
        startJob?.cancel()
        startJob = null
        pollJob?.cancel()
        pollJob = null
        tickJob?.cancel()
        tickJob = null
    }

    private fun adopt(record: Enrollment) {
        epoch++
        // A new active deployment starts at None until its registration answers.
        pushStatus = PushRouteStatus.None
        apnsRegisteredAt = null
        enrollment = record
        val client = StrazaClient(record.servers, record.pin)
        api = client
        flow = ApprovalFlow(
            api = client,
            // The 401 retires the deployment this flow belongs to, not whatever
            // store.active() returns by then.
            onRevoked = {
                retire(
                    record,
                    whenGone = "This deployment revoked the device. Enroll it again.",
                    whenSwitched = "A deployment revoked this device and was removed.",
                )
            },
            now = ::nowEpochSeconds,
        )
    }

    /** Removes one deployment (push route, device key, stored record), then
     *  moves to the next deployment or back to enrollment. */
    private fun retire(record: Enrollment, whenGone: String, whenSwitched: String) {
        val key = projectKey(record)
        val wasActive = enrollment?.let(::projectKey) == key
        // Best-effort DELETE of the push route. After a revocation it gets a
        // 401, and without an APNs token it cannot be sent; in both cases the
        // server prunes the route itself.
        if (wasActive) {
            val dyingApi = api
            val apnsToken = PushBridge.apnsToken.value
            if (dyingApi != null && apnsToken != null) {
                scope.launch {
                    dyingApi.unregisterPush(record.deviceToken, PushKind.APNS, apnsToken)
                }
            }
            pushStatus = PushRouteStatus.None
        }
        // The route work with the other deployments may be about to reach this one.
        othersJob?.cancel()
        // Best-effort server-side unenroll with the record's own client.
        scope.launch { StrazaClient(record.servers, record.pin).unenroll(record.deviceToken) }
        DeviceKeyStore(record.keyRef).deleteKey()
        store.remove(key)
        if (!wasActive) return
        convergeAfterActiveRemoved(reason = whenGone, notice = whenSwitched)
    }

    private fun convergeAfterActiveRemoved(reason: String, notice: String) {
        val next = store.active()
        if (next != null) {
            adopt(next)
            state = approvalsLoading().copy(notice = notice)
            startPolling()
            startTicking()
            registerApnsRoute()
        } else {
            clearSession()
            state = UiState.NeedsEnrollment(error = reason)
        }
    }

    private fun clearSession() {
        epoch++
        enrollment = null
        flow = null
        api = null
        pollJob?.cancel()
        pollJob = null
        tickJob?.cancel()
        tickJob = null
    }

    /** Orphan cleanup for the startup case with no enrollment. */
    private fun wipe() {
        store.clear()
        DeviceKeyStore("").deleteKey()
        // The opt-in answer is cleared too, so the next pairing asks again.
        NSUserDefaults.standardUserDefaults.removeObjectForKey(PUSH_CONSENT_KEY)
        clearSession()
    }

    private fun deploymentSummaries(): List<DeploymentSummary> =
        store.loadAll().map { DeploymentSummary(projectKey(it), it.displayName()) }

    private fun approvalsLoading(deployments: List<DeploymentSummary> = deploymentSummaries()): UiState.Approvals =
        UiState.Approvals(
            screen = ApprovalScreen.Loading,
            deploymentName = enrollment?.displayName(),
            deployments = deployments,
            activeProjectId = enrollment?.let(::projectKey),
            thisDeviceId = enrollment?.approverDeviceId,
            tokenExpiresAtEpochSeconds = enrollment?.tokenExpiresAtEpochSeconds,
            nowEpochSeconds = nowEpochSeconds(),
            exporting = exporting,
            // The opt-in ask shows on every entry to the enrolled state until answered.
            askPushOptIn = if (PushPrefs.shouldAsk(pushConsent, enrolled = true)) askFacts() else null,
        )

    /** What the opt-in ask shows on iOS: no transport picker, because Apple
     *  push is the only provider. */
    private fun askFacts(): PushSettingsUi = PushSettingsUi(
        fcm = FcmStatus.NOT_IN_BUILD,
        distributors = emptyList(),
        status = pushStatus,
        consent = pushConsent,
        transportPickerAvailable = false,
    )

    /** Epoch second until which the poll holds (server 429/503). */
    private var pollBackoffUntilEpochSeconds = 0L

    private fun hasDeployments(): Boolean = store.loadAll().isNotEmpty()

    // Enrollment

    override fun startScan() {
        val current = state as? UiState.NeedsEnrollment ?: return
        if (current.busy) return
        scope.launch {
            if (!requestCameraPermission()) {
                state = UiState.NeedsEnrollment(
                    error = "Camera access is needed to scan the enrollment code. " +
                        "You can enter the code manually instead.",
                    hasDeployments = hasDeployments(),
                )
                return@launch
            }
            state = UiState.NeedsEnrollment(scanning = true, hasDeployments = hasDeployments())
        }
    }

    override fun stopScan() {
        if ((state as? UiState.NeedsEnrollment)?.busy == true) return
        returnToDeployments()
    }

    override fun enterCodeManually() {
        val current = state as? UiState.NeedsEnrollment ?: return
        if (current.busy || !current.scanning) return
        state = UiState.NeedsEnrollment(hasDeployments = hasDeployments())
    }

    private fun returnToDeployments() {
        val active = store.active()
        if (active != null) {
            adopt(active)
            state = approvalsLoading()
            startPolling()
            startTicking()
        } else {
            state = UiState.NeedsEnrollment()
        }
    }

    override fun enroll(qrPayload: String) {
        // Only a NeedsEnrollment state may enroll, and busy drops a second or
        // late decode from the scanner.
        val entry = state as? UiState.NeedsEnrollment ?: return
        if (entry.busy) return

        state = UiState.NeedsEnrollment(
            busy = true,
            scanning = entry.scanning,
            hasDeployments = hasDeployments(),
        )

        scope.launch {
            val parsed = when (val result = EnrollmentQr.parse(qrPayload.trim())) {
                is EnrollmentQr.Result.Invalid -> {
                    state = UiState.NeedsEnrollment(error = result.reason, hasDeployments = hasDeployments())
                    return@launch
                }
                is EnrollmentQr.Result.Ok -> result.payload
            }

            if (!canAuthenticate()) {
                // The key demands biometry for every signature, so a device
                // that cannot authenticate would enroll and then never approve.
                state = UiState.NeedsEnrollment(
                    error = "Set up Face ID or Touch ID before enrolling. " +
                        "Approvals must be confirmed with device authentication.",
                    hasDeployments = hasDeployments(),
                )
                return@launch
            }

            // A scanned code naming a deployment this phone already holds
            // stops here, before createKey() can destroy the existing
            // pairing's Enclave key.
            val qrKey = projectKeyFor(parsed.project?.id, parsed.servers)
            val existing = store.find(qrKey)
            if (existing != null) {
                pendingReplace = parsed
                state = UiState.NeedsEnrollment(
                    confirmReplace = ReplacePrompt(
                        existingName = existing.displayName(),
                        claimedName = parsed.project?.name?.takeIf { it.isNotBlank() }
                            ?: parsed.servers.first(),
                    ),
                    hasDeployments = true,
                )
                return@launch
            }

            completeEnrollment(parsed)
        }
    }

    override fun confirmReplace() {
        val parsed = pendingReplace ?: return
        pendingReplace = null
        state = UiState.NeedsEnrollment(busy = true, hasDeployments = true)
        scope.launch { completeEnrollment(parsed) }
    }

    override fun cancelReplace() {
        pendingReplace = null
        returnToDeployments()
    }

    private suspend fun completeEnrollment(parsed: EnrollmentPayload) {
        val keyRef = projectKeyFor(parsed.project?.id, parsed.servers)
        val replacing = store.find(keyRef)

        val publicKey = try {
            withContext(Dispatchers.Default) {
                DeviceKeyStore(keyRef).createKey(UserAuthPolicy.REQUIRED_PER_USE)
            }
        } catch (e: Exception) {
            state = UiState.NeedsEnrollment(
                error = keyCreationFailedMessage(setUp = "Face ID or Touch ID", detail = e.message),
                hasDeployments = hasDeployments(),
            )
            return
        }

        val client = StrazaClient(parsed.servers, parsed.pin)
        val deviceName = UIDevice.currentDevice.model

        when (val result = client.enroll(parsed.enrollToken, deviceName, publicKey)) {
            is ApiResult.Ok -> {
                val record = Enrollment(
                    approverDeviceId = result.value.approverDeviceId,
                    deviceToken = result.value.deviceToken,
                    servers = parsed.servers,
                    pin = parsed.pin,
                    deviceName = deviceName,
                    projectId = (result.value.project ?: parsed.project)?.id ?: "",
                    projectName = (result.value.project ?: parsed.project)?.name,
                    keyRef = keyRef,
                    tokenExpiresAtEpochSeconds = result.value.expiresInSeconds
                        .takeIf { it > 0 }?.let { nowEpochSeconds() + it },
                    vapidPublicKey = result.value.webpushVapidPublicKey,
                    fcm = result.value.fcm,
                )

                // The server's answer can name a different project than the
                // code did; it must not evict a deployment the user never saw named.
                val finalKey = projectKey(record)
                if (finalKey != keyRef) {
                    val collided = store.find(finalKey)
                    if (collided != null) {
                        DeviceKeyStore(keyRef).deleteKey()
                        state = UiState.NeedsEnrollment(
                            error = "The server identified itself as \"${collided.displayName()}\", " +
                                "a deployment this phone already holds under a different code. " +
                                "Nothing was changed. Ask for a freshly generated code.",
                            hasDeployments = hasDeployments(),
                        )
                        return
                    }
                }
                val superseded = store.find(finalKey)
                if (superseded != null && superseded.keyRef != record.keyRef) {
                    DeviceKeyStore(superseded.keyRef).deleteKey()
                }

                store.upsert(record)
                adopt(record)
                state = approvalsLoading()
                startPolling()
                startTicking()
                ensureNotificationAuthorization()
                registerApnsRoute()
            }

            else -> {
                DeviceKeyStore(keyRef).deleteKey()
                if (replacing != null && replacing.keyRef == keyRef) {
                    store.remove(keyRef)
                    if (enrollment?.let(::projectKey) == keyRef) clearSession()
                    state = UiState.NeedsEnrollment(
                        error = "The pairing for \"${replacing.displayName()}\" was replaced, " +
                            "but the new enrollment failed: ${describe(result)} " +
                            "Scan a fresh code to pair it again.",
                        hasDeployments = hasDeployments(),
                    )
                } else {
                    state = UiState.NeedsEnrollment(error = describe(result), hasDeployments = hasDeployments())
                }
            }
        }
    }

    // Deployments

    override fun switchDeployment(projectId: String) {
        if (state !is UiState.Approvals) return
        if (enrollment?.let(::projectKey) == projectId) return
        store.setActive(projectId)
        val active = store.active() ?: return
        adopt(active)
        state = approvalsLoading()
        startPolling()
        startTicking()
        // The push route follows the active deployment. The previous
        // deployment keeps its route until retire() or its own prune removes it.
        registerApnsRoute()
    }

    override fun addDeployment() {
        if (state !is UiState.Approvals) return
        scope.launch {
            if (!requestCameraPermission()) {
                state = UiState.NeedsEnrollment(
                    error = "Camera access is needed to scan the enrollment code. " +
                        "You can enter the code manually instead.",
                    hasDeployments = true,
                )
                return@launch
            }
            state = UiState.NeedsEnrollment(scanning = true, hasDeployments = true)
        }
    }

    override fun removeDeployment() {
        val current = state as? UiState.Approvals ?: return
        if (current.busy) return
        val name = enrollment?.displayName() ?: return
        state = current.copy(confirmRemove = name)
    }

    override fun confirmRemoveDeployment() {
        val current = state as? UiState.Approvals ?: return
        val name = current.confirmRemove ?: return
        val record = enrollment ?: return
        retire(
            record,
            whenGone = "Removed \"$name\". Scan an enrollment code to pair this phone again.",
            whenSwitched = "Removed \"$name\".",
        )
    }

    override fun cancelRemoveDeployment() {
        val current = state as? UiState.Approvals ?: return
        if (current.confirmRemove == null) return
        state = current.copy(confirmRemove = null)
    }

    override fun reEnroll() {
        val active = store.active()
        if (active == null) {
            clearSession()
            state = UiState.NeedsEnrollment(
                error = "Pair this device again to trust the server's new certificate.",
            )
            return
        }
        retire(
            active,
            whenGone = "Pair this device again to trust the server's new certificate.",
            whenSwitched = "Removed the deployment whose certificate changed. Scan its code to pair it again.",
        )
    }

    // Polling and tick

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val pause = pollBackoffUntilEpochSeconds - nowEpochSeconds()
                if (pause > 0) {
                    delay(minOf(pause * 1000, POLL_INTERVAL_MILLIS))
                    continue
                }
                // An outdated app fetches again only when the person taps
                // Check again or the app returns to the foreground.
                if ((state as? UiState.Approvals)?.screen !is ApprovalScreen.UpdateRequired) {
                    refresh()
                    if ((state as? UiState.Approvals)?.tab == ApprovalTab.Activity) refreshActivity()
                }
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    /** Wakes every second but publishes state only while [ticksEverySecond]
     *  says something on screen counts seconds, otherwise once a minute. */
    private fun startTicking() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var quietTicks = 0
            while (isActive) {
                (state as? UiState.Approvals)?.let { current ->
                    quietTicks++
                    if (ticksEverySecond(current) || quietTicks >= QUIET_TICKS_PER_PUBLISH) {
                        quietTicks = 0
                        state = current.copy(nowEpochSeconds = nowEpochSeconds())
                    }
                }
                delay(TICK_INTERVAL_MILLIS)
            }
        }
    }

    override fun refresh() {
        if (state !is UiState.Approvals) return
        val sent = enrollment ?: return
        val activeFlow = flow ?: return
        val boundEpoch = epoch

        scope.launch { showPending(activeFlow.refresh(sent.deviceToken), sent, boundEpoch) }
    }

    /**
     * showPending paints [screen], a pending fetch sent with [sent]'s token
     * under [boundEpoch], and returns true when the list now shows it. It
     * returns false when the answer was dropped or led elsewhere.
     */
    private fun showPending(screen: ApprovalScreen, sent: Enrollment, boundEpoch: Int): Boolean {
        if (epoch != boundEpoch) return false
        if (screen is ApprovalScreen.Revoked) {
            state = UiState.NeedsEnrollment(error = "This device's enrollment was revoked.")
            return false
        }
        if (screen is ApprovalScreen.CannotReach) {
            screen.retryAfterSeconds?.let { pollBackoffUntilEpochSeconds = nowEpochSeconds() + it }
        }
        val latest = state as? UiState.Approvals ?: return false
        if (screen is ApprovalScreen.RenewNeeded) {
            // A decision or a renewal in flight can replace the token this
            // fetch was sent with. Its own end refreshes on the new one.
            // start() resets busy, so a decision is also asked directly.
            if (latest.busy || decidingKey == projectKey(sent)) return false
            val newer = adoptNewerToken(sent)
            if (newer != null) {
                state = latest.copy(tokenExpiresAtEpochSeconds = newer.tokenExpiresAtEpochSeconds)
                refresh()
                return false
            }
        }
        state = latest.copy(
            screen = screen,
            selected = latest.selected?.takeIf { open ->
                screen is ApprovalScreen.Pending && screen.requests.any { it.id == open.id }
            },
        )
        return true
    }

    /**
     * settleUnconfirmed asks the server what became of [request] after a
     * [verdict] that drew no answer, and shows the notice [UnconfirmedDecision]
     * picks. Its pending fetch replaces the refresh that ends a decision.
     */
    private suspend fun settleUnconfirmed(
        activeFlow: ApprovalFlow,
        sent: Enrollment,
        request: PendingRequest,
        verdict: Verdict,
        boundEpoch: Int,
    ) {
        val pending = activeFlow.refresh(sent.deviceToken)
        val history = if (UnconfirmedDecision.needsHistory(request.id, pending)) activeFlow.activity(sent.deviceToken) else null
        if (epoch != boundEpoch) return
        // The decision is over and brought no new token, so a refusal of this
        // fetch is final and showPending must not drop it.
        decidingKey = null
        (state as? UiState.Approvals)?.let { state = it.copy(busy = false) }
        if (!showPending(pending, sent, boundEpoch)) return
        val notice = UnconfirmedDecision.notice(request.id, verdict, pending, history, sent.approverDeviceId)
        val latest = state as? UiState.Approvals ?: return
        state = latest.copy(notice = notice.text, selected = latest.selected?.takeIf { notice.keepOpen })
    }

    /**
     * adoptNewerToken adopts the stored record of [sent]'s pairing when it holds
     * a newer token than the one the server just rejected, and returns it, or
     * returns null (see [newerStoredToken]). Reads the store on main, as the
     * renewal write-back does.
     */
    private fun adoptNewerToken(sent: Enrollment): Enrollment? {
        // After adopt() the session matches the store, so a second rejection
        // finds nothing newer and shows the renewal. This cannot loop.
        val newer = newerStoredToken(sent, store.find(projectKey(sent))) ?: return null
        adopt(newer)
        // adopt() resets the push status, and a route registration sent with
        // the replaced token may have been refused.
        registerApnsRoute()
        return newer
    }

    private fun refreshActivity() {
        val token = enrollment?.deviceToken ?: return
        val activeFlow = flow ?: return
        val boundEpoch = epoch

        scope.launch {
            val screen = activeFlow.activity(token)
            if (epoch != boundEpoch) return@launch
            if (screen is ActivityScreen.Revoked) {
                state = UiState.NeedsEnrollment(error = "This device's enrollment was revoked.")
                return@launch
            }
            val latest = state as? UiState.Approvals ?: return@launch
            state = latest.copy(activity = screen)
        }
    }

    // Deciding

    override fun select(request: PendingRequest?) {
        val current = state as? UiState.Approvals ?: return
        state = current.copy(selected = request, notice = null)
    }

    override fun decide(request: PendingRequest, verdict: Verdict, reason: String?) {
        val current = state as? UiState.Approvals ?: return
        // Snapshot key, token and flow for the life of this decision, so a
        // deployment switch cannot make one deployment's key sign for another.
        val boundEnrollment = enrollment ?: return
        val activeFlow = flow ?: return
        val boundKeyStore = DeviceKeyStore(boundEnrollment.keyRef)
        val token = boundEnrollment.deviceToken
        val boundEpoch = epoch

        state = current.copy(busy = true, notice = null)
        val boundKey = projectKey(boundEnrollment)

        scope.launch {
            decidingKey = boundKey
            try {
                var keyFailure: String? = null
                val outcome = activeFlow.decide(token, request, verdict, reason) { message ->
                    // SecKeyCreateSignature presents the Face ID / Touch ID prompt
                    // and blocks its thread while the system UI runs, so it must
                    // not run on main. A refused or failed authentication throws;
                    // null submits nothing, because a cancelled prompt is not a deny.
                    signOffMain {
                        try {
                            boundKeyStore.sign(
                                message,
                                reason = (if (verdict == Verdict.APPROVE) "Approve this request: " else "Deny this request: ") +
                                    request.toolTitle,
                            )
                        } catch (e: DeviceKeyStoreException) {
                            keyFailure = e.message.orEmpty()
                            null
                        }
                    }
                }

                // The server ended the old token when it minted this one, so the
                // new one is stored before the epoch check: an answer dropped
                // there must not lose it.
                val writeBack = (outcome as? DecisionOutcome.Recorded)?.renewed?.let {
                    RenewalWriteBacks.persist(store, boundEnrollment, it, nowEpochSeconds())
                }

                val renewed = (writeBack as? RenewalWriteBack.Applied)?.renewed

                // A foreground start(), which the Face ID sheet sets off, can
                // have re-adopted the record with the ended token. The live
                // session gets the new one whenever it still holds this pairing,
                // as in renewPairing, and the outcome is not painted over it.
                if (epoch != boundEpoch) {
                    val live = enrollment
                    if (renewed != null && live != null && projectKey(live) == boundKey &&
                        live.approverDeviceId == renewed.approverDeviceId
                    ) {
                        adopt(renewed)
                        registerApnsRoute()
                        (state as? UiState.Approvals)?.let {
                            state = it.copy(
                                tokenExpiresAtEpochSeconds = renewed.tokenExpiresAtEpochSeconds,
                                deploymentName = renewed.displayName(),
                                deployments = deploymentSummaries(),
                            )
                        }
                        refresh()
                    }
                    return@launch
                }

                // adopt() resets the push status, so the route is registered again
                // with the new token.
                renewed?.let {
                    adopt(it)
                    registerApnsRoute()
                }

                val latest = state as? UiState.Approvals ?: return@launch
                state = when (outcome) {
                    is DecisionOutcome.Recorded ->
                        latest.copy(
                            busy = false,
                            selected = null,
                            notice = "Recorded: ${outcome.state}",
                            tokenExpiresAtEpochSeconds =
                                if (renewed != null) renewed.tokenExpiresAtEpochSeconds else latest.tokenExpiresAtEpochSeconds,
                            // The answer that brought the token may have renamed the deployment.
                            deploymentName = renewed?.displayName() ?: latest.deploymentName,
                            deployments = if (renewed != null) deploymentSummaries() else latest.deployments,
                        )

                    is DecisionOutcome.AlreadyResolved ->
                        latest.copy(
                            busy = false,
                            selected = null,
                            notice = "Already resolved elsewhere: ${outcome.state}",
                        )

                    // No key retirement here: a signing failure cannot be told from
                    // a cancelled prompt, and keyState() cannot settle it. The way
                    // out of a dead key is to remove the deployment and pair again.
                    is DecisionOutcome.NotSigned ->
                        latest.copy(
                            busy = false,
                            notice = keyFailure?.let { signFailedNotice("Nothing was submitted", biometryLockedOut(), it) }
                                ?: "Nothing was submitted (${outcome.reason}).",
                        )

                    is DecisionOutcome.Failed ->
                        latest.copy(busy = false, notice = "Could not submit: ${outcome.reason}")

                    // The server may have recorded it: ask before saying anything.
                    is DecisionOutcome.Unconfirmed -> {
                        settleUnconfirmed(activeFlow, boundEnrollment, request, verdict, boundEpoch)
                        return@launch
                    }

                    is DecisionOutcome.Untrusted ->
                        latest.copy(
                            busy = false,
                            selected = null,
                            screen = ApprovalScreen.Untrusted(outcome.reason),
                        )

                    // With a newer token already stored, the request stays open.
                    DecisionOutcome.RenewNeeded -> {
                        val newer = adoptNewerToken(boundEnrollment)
                        if (newer == null) {
                            latest.copy(
                                busy = false,
                                selected = null,
                                screen = ApprovalScreen.RenewNeeded,
                            )
                        } else {
                            latest.copy(
                                busy = false,
                                notice = "Could not submit: this pairing was renewed a moment ago. Try again.",
                                tokenExpiresAtEpochSeconds = newer.tokenExpiresAtEpochSeconds,
                            )
                        }
                    }

                    DecisionOutcome.Revoked -> {
                        state = UiState.NeedsEnrollment(error = "This device's enrollment was revoked.")
                        return@launch
                    }

                    // Nothing was recorded, and every fetch is refused until the update.
                    is DecisionOutcome.UpdateRequired -> {
                        state = latest.copy(busy = false, selected = null, screen = ApprovalScreen.UpdateRequired(outcome.minBuild))
                        return@launch
                    }
                }
                refresh()
            } finally {
                decidingKey = null
            }
        }
    }

    override fun renewPairing() {
        val current = state as? UiState.Approvals ?: return
        if (current.busy) return
        val bound = enrollment ?: return
        val activeApi = api ?: return
        val boundKeyStore = DeviceKeyStore(bound.keyRef)
        val boundEpoch = epoch

        state = current.copy(busy = true, notice = null)

        scope.launch {
            var keyFailure: String? = null
            val result = try {
                activeApi.renewToken(bound.approverDeviceId) { message ->
                    signOffMain {
                        try {
                            boundKeyStore.sign(message, reason = "Renew the pairing with ${bound.displayName()}")
                        } catch (e: DeviceKeyStoreException) {
                            keyFailure = e.message
                            throw RenewCancelled
                        }
                    }
                }
            } catch (_: RenewCancelled) {
                if (epoch != boundEpoch) return@launch
                (state as? UiState.Approvals)?.let {
                    state = it.copy(busy = false, notice = signFailedNotice("Nothing was renewed", biometryLockedOut(), keyFailure))
                }
                return@launch
            }

            when (result) {
                is ApiResult.Ok -> {
                    // Write back against the currently stored record, and apply
                    // to the live session only if it still holds this
                    // deployment. adopt() bumps the epoch so polls with the old
                    // token are dropped; the push route is registered again.
                    val key = projectKey(bound)
                    val renewed = when (
                        val writeBack = RenewalWriteBacks.persist(store, bound, result.value, nowEpochSeconds())
                    ) {
                        is RenewalWriteBack.Dropped -> {
                            if (epoch != boundEpoch) return@launch
                            (state as? UiState.Approvals)?.let { state = it.copy(busy = false) }
                            return@launch
                        }
                        is RenewalWriteBack.Applied -> writeBack.renewed
                    }
                    if (enrollment?.let(::projectKey) != key) return@launch
                    adopt(renewed)
                    (state as? UiState.Approvals)?.let {
                        state = it.copy(
                            busy = false,
                            screen = ApprovalScreen.Loading,
                            notice = "Pairing renewed.",
                            tokenExpiresAtEpochSeconds = renewed.tokenExpiresAtEpochSeconds,
                            deploymentName = renewed.displayName(),
                            deployments = deploymentSummaries(),
                        )
                    }
                    registerApnsRoute()
                    refresh()
                }

                is ApiResult.Unauthorized -> {
                    // Only an explicit device_revoked destroys the key.
                    if (result.reason == AuthRejection.DEVICE_REVOKED) {
                        retire(
                            bound,
                            whenGone = "This deployment revoked the device. Enroll it again.",
                            whenSwitched = "A deployment revoked this device and was removed.",
                        )
                        return@launch
                    }
                    if (epoch != boundEpoch) return@launch
                    (state as? UiState.Approvals)?.let {
                        val why = when (result.reason) {
                            AuthRejection.USER_INACTIVE -> "your account is inactive on this deployment."
                            else -> "the server rejected the renewal. Try again, or re-pair with a fresh code."
                        }
                        state = it.copy(busy = false, notice = "Could not renew: $why")
                    }
                }

                is ApiResult.Untrusted -> {
                    if (epoch != boundEpoch) return@launch
                    (state as? UiState.Approvals)?.let {
                        state = it.copy(busy = false, screen = ApprovalScreen.Untrusted(result.reason))
                    }
                }

                else -> {
                    if (epoch != boundEpoch) return@launch
                    (state as? UiState.Approvals)?.let {
                        val why = if ((result as? ApiResult.ServerError)?.status == 404) {
                            "this server does not support renewal (or the device is unknown to it). " +
                                "Update the server, or re-pair with a fresh code."
                        } else {
                            describe(result)
                        }
                        state = it.copy(busy = false, notice = "Could not renew: $why")
                    }
                }
            }
        }
    }

    // Tabs and feed

    override fun selectTab(tab: ApprovalTab) {
        val current = state as? UiState.Approvals ?: return
        state = current.copy(tab = tab, notice = null)
        if (tab == ApprovalTab.Activity) refreshActivity()
    }

    override fun filterActivity(state: ResolvedState?) {
        val current = this.state as? UiState.Approvals ?: return
        this.state = current.copy(activityFilter = state)
    }

    override fun dismissNotice() {
        val current = state as? UiState.Approvals ?: return
        state = current.copy(notice = null)
    }

    // Push

    /**
     * Handles a push, which is untrusted third-party input: it may only
     * trigger a fetch of server state over the pinned channel, and nothing
     * from the payload is rendered. A tap also selects the tab, but only when
     * its `ref` passes the [BareUuid] check.
     */
    private fun onPushEnvelope(envelope: PushEnvelope, fromTap: Boolean) {
        if (state !is UiState.Approvals) return
        val fetch = envelope as? PushEnvelope.Fetch ?: return
        if (fromTap && BareUuid.isValid(fetch.ref)) {
            val tab = if (fetch.hint == PushEnvelope.Hint.Status) ApprovalTab.Activity else ApprovalTab.Decide
            (state as? UiState.Approvals)?.let { state = it.copy(tab = tab, notice = null) }
        }
        refresh()
        // A status push means a request resolved, so the Activity feed refreshes too.
        if (fetch.hint == PushEnvelope.Hint.Status) refreshActivity()
    }

    /**
     * Registers the APNs route with the active deployment: an idempotent
     * `PUT /v1/approver/push` with `kind: apns`. The token is a delivery
     * address, not an identity, and is registered whether or not
     * notifications are authorized.
     *
     * Do not remove or debounce the PUT on every launch. Each PUT refreshes
     * the server-side registration timestamp, which the sender's 410 prune
     * compares against Apple's invalidation time; a phone that re-registered
     * after an invalidation keeps its route only because of it.
     */
    private fun registerApnsRoute() {
        // The server learns the push token only after the user's in-app yes.
        // Every caller goes through this check.
        if (pushConsent != PushConsent.GRANTED) return
        val record = enrollment ?: return
        val activeApi = api ?: return
        val token = PushBridge.apnsToken.value ?: return
        val boundEpoch = epoch
        scope.launch {
            val outcome = PushRegistrar.register(
                activeApi, record.deviceToken, PushRoute(PushKind.APNS, token),
            )
            if (epoch != boundEpoch) return@launch
            pushStatus = PushRouteStatus.of(outcome.registered, outcome.result)
            val taken = outcome.result is ApiResult.Ok
            if (taken) apnsRegisteredAt = nowEpochSeconds()
            noteApnsOutcome(projectKey(record), taken)
            refreshPushSettingsIfOpen()
        }
    }

    /**
     * registerApnsRouteWithOthers registers the APNs route with every paired
     * deployment other than the active one, each over its own pinned client
     * with its own bearer, so a new token reaches all of them. It runs on a
     * token, a start or foreground with a paired session, and push on.
     *
     * The answers are only recorded for the Push service screen. A 401, a pin
     * mismatch or an outage there retires nothing, renews nothing and moves
     * no epoch: opening that deployment shows the reason through its own path.
     */
    private fun registerApnsRouteWithOthers() {
        if (pushConsent != PushConsent.GRANTED) return
        val active = enrollment ?: return
        val token = PushBridge.apnsToken.value ?: return
        val others = OtherDeployments.of(store.loadAll(), projectKey(active))
        othersJob?.cancel()
        if (others.isEmpty()) return
        val boundEpoch = epoch
        othersJob = scope.launch {
            val outcomes = withContext(Dispatchers.Default) {
                OtherDeployments.register(others, PushRoute(PushKind.APNS, token)) {
                    StrazaClient(it.servers, it.pin)
                }
            }
            if (epoch != boundEpoch) return@launch
            for ((key, taken) in outcomes) noteApnsOutcome(key, taken)
            refreshPushSettingsIfOpen()
        }
    }

    private fun noteApnsOutcome(key: String, taken: Boolean) {
        if (taken) apnsFailedKeys -= key else apnsFailedKeys += key
    }

    /**
     * Shows the system notification-permission prompt if it has never been
     * answered on this install. `.timeSensitive` is requested in the same
     * ask (iOS 15+). A declined prompt can only be reversed in Settings.
     */
    private fun ensureNotificationAuthorization() {
        // The OS permission prompt appears only after the user's in-app yes.
        if (pushConsent != PushConsent.GRANTED) return
        if (notificationAskFired) return
        notificationAskFired = true
        scope.launch {
            val settings = notificationSettings()
            if (settings?.authorizationStatus != UNAuthorizationStatusNotDetermined) return@launch
            val options = UNAuthorizationOptionAlert or UNAuthorizationOptionSound or
                UNAuthorizationOptionBadge or UNAuthorizationOptionTimeSensitive
            UNUserNotificationCenter.currentNotificationCenter()
                .requestAuthorizationWithOptions(options) { _, _ ->
                    // The OS records the answer; it is read back on demand.
                }
        }
    }

    private suspend fun notificationSettings(): UNNotificationSettings? =
        suspendCancellableCoroutine { cont ->
            UNUserNotificationCenter.currentNotificationCenter()
                .getNotificationSettingsWithCompletionHandler { settings ->
                    cont.resume(settings)
                }
        }

    override fun openNotificationSettings() {
        if (state !is UiState.Approvals) return
        scope.launch {
            val settings = buildPushSettings()
            (state as? UiState.Approvals)?.let {
                state = it.copy(pushSettings = settings, notice = null)
            }
        }
    }

    private suspend fun buildPushSettings(): PushSettingsUi {
        val granted = pushConsent == PushConsent.GRANTED
        // iOS is asked only while push is on: the off card shows nothing else.
        val os = if (granted) notificationSettings() else null
        val status = os?.authorizationStatus
        val authorized = status == UNAuthorizationStatusAuthorized ||
            status == UNAuthorizationStatusProvisional ||
            status == UNAuthorizationStatusEphemeral
        val stored = store.loadAll()
        return PushSettingsUi(
            fcm = FcmStatus.NOT_IN_BUILD,
            distributors = emptyList(),
            status = pushStatus,
            consent = pushConsent,
            transportPickerAvailable = false,
            osAlerts = when {
                !granted || authorized -> OsAlerts.ALLOWED
                status == UNAuthorizationStatusNotDetermined -> OsAlerts.NOT_ASKED
                else -> OsAlerts.BLOCKED
            },
            focusMayHold = authorized && os?.timeSensitiveSetting == UNNotificationSettingDisabled,
            tokenFailure = PushBridge.tokenFailure.value,
            tracksDeliveries = false,
            lastRegisteredEpochSeconds = apnsRegisteredAt,
            pairedCount = stored.size,
            notReached = OtherDeployments.notReached(stored, enrollment?.let(::projectKey), apnsFailedKeys),
            openDeployment = enrollment?.let { DeploymentSummary(projectKey(it), it.displayName()) },
        )
    }

    private fun refreshPushSettingsIfOpen() {
        val current = state as? UiState.Approvals ?: return
        if (current.pushSettings == null) return
        scope.launch {
            val settings = buildPushSettings()
            (state as? UiState.Approvals)?.let {
                if (it.pushSettings != null) state = it.copy(pushSettings = settings)
            }
        }
    }

    override fun answerPushOptIn(choice: PushTransportPref) {
        // iOS stores no transport preference (Apple push is the only provider),
        // so the choice reduces to the consent it expresses.
        setPushEnabled(PushPrefs.consentFor(choice) == PushConsent.GRANTED)
    }

    override fun setPushEnabled(enabled: Boolean) {
        pushConsent = if (enabled) PushConsent.GRANTED else PushConsent.DECLINED
        (state as? UiState.Approvals)?.let { state = it.copy(askPushOptIn = null) }
        if (enabled) {
            // Registration is a no-op while the token is not there yet; the
            // token collector registers when it arrives.
            ensureNotificationAuthorization()
            registerApnsRoute()
            registerApnsRouteWithOthers()
        } else {
            // Best-effort DELETE of the server route at every paired
            // deployment; the sender's 404/410 prune covers a missed one.
            val record = enrollment
            val activeApi = api
            val token = PushBridge.apnsToken.value
            othersJob?.cancel()
            if (record != null && activeApi != null && token != null) {
                scope.launch {
                    activeApi.unregisterPush(record.deviceToken, PushKind.APNS, token)
                }
                val others = OtherDeployments.of(store.loadAll(), projectKey(record))
                othersJob = scope.launch {
                    withContext(Dispatchers.Default) {
                        OtherDeployments.unregister(others, PushRoute(PushKind.APNS, token)) {
                            StrazaClient(it.servers, it.pin)
                        }
                    }
                }
            }
            pushStatus = PushRouteStatus.None
            apnsRegisteredAt = null
            apnsFailedKeys.clear()
        }
        refreshPushSettingsIfOpen()
    }

    // Activity export

    override fun exportActivity() {
        if (exporting) return
        val records = store.loadAll()
        if (records.isEmpty()) return
        exporting = true
        (state as? UiState.Approvals)?.let { state = it.copy(exporting = true, notice = null) }
        // The export spans every deployment, each over its own pinned client.
        // It only reads, so a 401 here never reaches the revoke path that
        // would destroy a signing key.
        scope.launch {
            try {
                val snapshot = withContext(Dispatchers.Default) {
                    ActivitySnapshot.fetch(records) { StrazaClient(it.servers, it.pin) }
                }
                val shared = snapshot.sections.isNotEmpty() && ActivityShare.present(
                    ActivityCsv.exportAll(snapshot.sections),
                    snapshot.fileName(nowEpochSeconds()),
                )
                (state as? UiState.Approvals)?.let { state = it.copy(notice = snapshot.doneNotice(shared)) }
            } finally {
                exporting = false
                (state as? UiState.Approvals)?.let { state = it.copy(exporting = false) }
            }
        }
    }

    override fun closeNotificationSettings() {
        (state as? UiState.Approvals)?.let { state = it.copy(pushSettings = null) }
    }

    // No-ops: APNs is the only push system on iOS, so there is no picker.
    override fun setPushTransport(pref: PushTransportPref) = Unit
    override fun setPushDistributor(id: String) = Unit
    override fun getDistributorApp() = Unit

    // Platform helpers

    /** signOffMain runs [sign] off main with [signing] set for its whole duration, set and cleared on main. */
    private suspend fun <T> signOffMain(sign: () -> T): T {
        signing = true
        try {
            return withContext(Dispatchers.Default) { sign() }
        } finally {
            signing = false
        }
    }

    /** Checks for biometrics specifically: the key demands
     *  `.biometryCurrentSet`, so a passcode-only device would create a key
     *  that can never sign. */
    private fun canAuthenticate(): Boolean =
        LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, error = null)

    /** biometryLockedOut is true while iOS refuses Face ID or Touch ID after too many failed tries, until the passcode is entered. */
    @OptIn(BetaInteropApi::class)
    private fun biometryLockedOut(): Boolean = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        !LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, error.ptr) &&
            error.value?.code == LAErrorBiometryLockout
    }

    private suspend fun requestCameraPermission(): Boolean =
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> true
            AVAuthorizationStatusNotDetermined -> suspendCancellableCoroutine { cont ->
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                    cont.resume(granted)
                }
            }
            else -> false
        }

    private fun nowEpochSeconds(): Long = NSDate().timeIntervalSince1970.toLong()

    private fun describe(result: ApiResult<*>): String = when (result) {
        is ApiResult.Unauthorized -> "The enrollment payload was rejected. Ask for a fresh one."
        is ApiResult.Unreachable ->
            "Could not reach Straza (${result.reason}). Check the address and the network."
        is ApiResult.Untrusted ->
            "Straza answered but presented a different certificate than this enrollment " +
                "code expects (${result.reason}). Ask for a freshly generated code."
        is ApiResult.ServerError -> "The server returned an error (${result.status})."
        // Enroll and refresh never answer 426 app_outdated, so it shows as a server error.
        is ApiResult.AppOutdated -> "The server returned an error (426)."
        is ApiResult.AlreadyResolved -> "Unexpected server response."
        is ApiResult.Ok -> "OK"
    }

    private object RenewCancelled : Exception() {
        private fun readResolve(): Any = RenewCancelled
    }

    private companion object {
        const val POLL_INTERVAL_MILLIS = 15_000L
        const val TICK_INTERVAL_MILLIS = 1_000L
        const val QUIET_TICKS_PER_PUBLISH = 60
    }
}
