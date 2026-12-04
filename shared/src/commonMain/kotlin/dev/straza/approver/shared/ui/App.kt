package dev.straza.approver.shared.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.straza.approver.shared.flow.ActivityLine
import dev.straza.approver.shared.flow.ActivityMark
import dev.straza.approver.shared.flow.ActivityOutcome
import dev.straza.approver.shared.flow.ArgsLine
import dev.straza.approver.shared.flow.ArgRow
import dev.straza.approver.shared.flow.ArgsTable
import dev.straza.approver.shared.flow.DecisionWords
import dev.straza.approver.shared.flow.RenewalNotice
import dev.straza.approver.shared.flow.RenewalNotices
import dev.straza.approver.shared.flow.DecidedAttribution
import dev.straza.approver.shared.flow.ActivityScreen
import dev.straza.approver.shared.flow.ApprovalScreen
import dev.straza.approver.shared.flow.Expiry
import dev.straza.approver.shared.flow.PendingQueue
import dev.straza.approver.shared.flow.AuditStamp
import dev.straza.approver.shared.flow.ExecutionContext
import dev.straza.approver.shared.flow.RelativeTime
import dev.straza.approver.shared.net.ArgsPreview
import dev.straza.approver.shared.net.PendingRequest
import dev.straza.approver.shared.net.ResolvedRequest
import dev.straza.approver.shared.net.ResolvedState
import dev.straza.approver.shared.net.SummaryText
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.straza.approver.shared.protocol.ReasonValidation
import dev.straza.approver.shared.protocol.Verdict
import dev.straza.approver.shared.push.FcmStatus
import dev.straza.approver.shared.push.PushCard
import dev.straza.approver.shared.push.PushConsent
import dev.straza.approver.shared.push.PushSettingsUi
import dev.straza.approver.shared.push.PushTransport
import dev.straza.approver.shared.push.PushTransportPref

private const val WORDMARK = "STRAZA"
private const val TAGLINE = "MOBILE APPROVER"

// The compass-shield mark on its 32-unit grid.
private const val SHIELD_PATH =
    "M7.4 5 H24.6 A1.4 1.4 0 0 1 26 6.4 V15.2 C26 22.1 21.7 26.9 16 29.1 C10.3 26.9 6 22.1 6 15.2 V6.4 A1.4 1.4 0 0 1 7.4 5 Z"
private const val ROSE_PATH =
    "M16 7 L17.11 12.52 L19.68 11.52 L18.68 14.09 L24.2 15.2 L18.68 16.31 L19.68 18.88 L17.11 17.88 L16 23.4 L14.89 17.88 L12.32 18.88 L13.32 16.31 L7.8 15.2 L13.32 14.09 L12.32 11.52 L14.89 12.52 Z"

// Stroked glyphs for PathIcon. Each circle is written as two arcs.
private const val REFRESH_PATH = "M14.5 9a5.5 5.5 0 1 1-1.7-4M13.2 2.3v3h-3"
private const val EXPORT_PATH = "M9 11V3.5M6.2 6L9 3.2L11.8 6M4 10.5v4h10v-4"
private const val CHEVRON_DOWN_PATH = "M2 3.5L5 6.5L8 3.5"
private const val TAB_DECIDE_PATH = "M4 6h12M4 10h12M4 14h8"
private const val TAB_ACTIVITY_PATH = "M3.2 10a6.8 6.8 0 1 0 13.6 0a6.8 6.8 0 1 0-13.6 0M10 6.3V10l2.5 1.7"
private const val TAB_SETTINGS_PATH = "M4 6.5h7M15 6.5h1M4 13.5h1M9 13.5h7" +
    "M11.1 6.5a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0-3.8 0M5.1 13.5a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0-3.8 0"
private const val MARK_OK_PATH = "M2.5 6.3L5 8.6l4.5-5"
private const val MARK_NO_PATH = "M3 3l6 6M9 3L3 9"
private const val MARK_IDLE_PATH = "M3 6h6"
private const val BACK_PATH = "M10 3L5 8L10 13"
private const val CHEVRON_RIGHT_PATH = "M3.5 2L6.5 5L3.5 8"
private const val LOCK_PATH = "M3.5 5.2h5a1.3 1.3 0 0 1 1.3 1.3v2.7a1.3 1.3 0 0 1-1.3 1.3h-5a1.3 1.3 0 0 1-1.3-1.3V6.5" +
    "a1.3 1.3 0 0 1 1.3-1.3ZM4 5.2V3.9a2 2 0 0 1 4 0v1.3"
private const val WARN_PATH = "M7.5 2L13.5 12.5H1.5L7.5 2ZM7.5 6.2V9.2M7.5 10.8V11.1"
private const val FINGERPRINT_PATH = "M3.6 5.4a4.6 4.6 0 0 1 7.8 0M2.9 8.6c0-2.8 2-4.8 4.6-4.8s4.6 2 4.6 4.8" +
    "c0 1.2-0.2 2.3-0.5 3.3M5.3 12.3c0.5-1.1 0.7-2.3 0.7-3.7a1.5 1.5 0 0 1 3 0c0 1.8-0.3 3.2-0.8 4.4"

private val Mono = FontFamily.Monospace

/**
 * The whole UI. One rule governs every screen: an Approve control exists only
 * when the app can produce a signed decision the server will accept. An
 * unreachable server, a revoked enrollment, an in-flight decision or a closed
 * window removes the control.
 *
 * @param scanner the platform's QR viewfinder, rendered in place while scanning.
 * @param versionLabel the build's identity line ("Straza 0.1.3 (4) · play"),
 *   passed in because shared code cannot read BuildConfig or a plist. Blank
 *   hides the line.
 */
@Composable
fun App(
    state: UiState,
    actions: AppActions,
    scanner: @Composable () -> Unit = {},
    versionLabel: String = "",
) {
    StrazaTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                when (state) {
                    is UiState.NeedsEnrollment -> when {
                        state.confirmReplace != null ->
                            ReplacePairingScreen(state.confirmReplace, actions)
                        state.scanning -> ScannerScreen(state, actions, scanner)
                        else -> EnrollmentScreen(state, actions, versionLabel)
                    }

                    is UiState.Approvals -> when {
                        // The provider-choice ask outranks every other screen: its
                        // answer decides what the phone registers, and with whom.
                        state.askPushOptIn != null -> PushOptInScreen(state.askPushOptIn, actions)
                        state.confirmRemove != null ->
                            RemovePairingScreen(state.confirmRemove, actions)
                        state.selected != null -> DecisionScreen(state.selected, state, actions)
                        state.pushSettings != null ->
                            NotificationSettingsScreen(state.pushSettings, state, actions, versionLabel)
                        else -> ApprovalsScreen(state, actions, versionLabel)
                    }
                }
                // Cold-start brand intro, layered above the content until it fades.
                var introShown by rememberSaveable { mutableStateOf(false) }
                if (!introShown) {
                    StartupSplash(onFinished = { introShown = true })
                }
            }
        }
    }
}

// Shared marks and icons, drawn so there is no icon dependency.

/**
 * The Straza mark: a compass rose knocked out of a shield. The amber is a brand
 * constant, not a themed token, so it is the same in light and dark.
 */
@Composable
private fun ShieldMark(width: Dp) {
    val amber = Color(0xFFF6B63C)
    val ink = Color(0xFF0B0D12)
    // Parsed once per composition, not on every draw.
    val shield = remember { PathParser().parsePathString(SHIELD_PATH).toPath() }
    val rose = remember { PathParser().parsePathString(ROSE_PATH).toPath() }
    Canvas(Modifier.size(width)) {
        val u = size.width / 32f
        scale(u, u, pivot = Offset.Zero) {
            drawPath(shield, amber)
            drawPath(rose, ink)
        }
    }
}

/**
 * Cold-start brand intro, about 1.5 s. Plays once per process: the
 * [rememberSaveable] flag in [App] survives configuration changes. A tap skips it.
 */
@Composable
private fun StartupSplash(onFinished: () -> Unit) {
    val amber = Color(0xFFF6B63C)
    val ink = Color(0xFF0B0D12)
    val bg = MaterialTheme.colorScheme.background
    val onSurface = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.onSurfaceVariant

    val shieldScale = remember { Animatable(0.72f) }
    val shieldAlpha = remember { Animatable(0f) }
    val roseSweep = remember { Animatable(142f) } // degrees; settles to 0 = north
    val pulse = remember { Animatable(0f) }
    val wordAlpha = remember { Animatable(0f) }
    val cover = remember { Animatable(1f) }
    // Parsed once: the splash redraws every animation frame.
    val shieldPath = remember { PathParser().parsePathString(SHIELD_PATH).toPath() }
    val rosePath = remember { PathParser().parsePathString(ROSE_PATH).toPath() }

    LaunchedEffect(Unit) {
        launch { shieldAlpha.animateTo(1f, tween(440)) }
        launch { shieldScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 200f)) }
        roseSweep.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 150f))
        launch { pulse.animateTo(1f, tween(900)) }
        wordAlpha.animateTo(1f, tween(380))
        delay(480)
        cover.animateTo(0f, tween(480))
        onFinished()
    }

    Box(
        Modifier
            .fillMaxSize()
            .alpha(cover.value)
            .background(bg)
            .pointerInput(Unit) { detectTapGestures { onFinished() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(124.dp)) {
                val u = size.width / 32f
                val pivot = Offset(16f, 15.2f) // rose/shield centre on the 32-grid
                val p = pulse.value
                if (p > 0f) {
                    // A soft amber halo expands from the mark and fades.
                    drawCircle(
                        amber.copy(alpha = (1f - p) * 0.34f),
                        radius = (9f + p * 6f) * u,
                        center = Offset(pivot.x * u, pivot.y * u),
                    )
                }
                scale(u, u, pivot = Offset.Zero) {
                    scale(shieldScale.value, shieldScale.value, pivot = pivot) {
                        drawPath(shieldPath, amber.copy(alpha = shieldAlpha.value))
                        rotate(roseSweep.value, pivot = pivot) {
                            drawPath(rosePath, ink.copy(alpha = shieldAlpha.value))
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(
                WORDMARK,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 5.sp,
                color = onSurface,
                modifier = Modifier.alpha(wordAlpha.value),
            )
            Spacer(Modifier.height(7.dp))
            Text(
                TAGLINE,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.5.sp,
                color = onSurface.copy(alpha = 0.7f),
                modifier = Modifier.alpha(wordAlpha.value),
            )
        }
    }
}

/** The outcome glyph: check, struck circle or clock. */
private fun DrawScope.statusGlyph(state: ResolvedState, tint: Color) {
    val w = size.width
    val sw = w * 0.13f
    val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (state) {
        // The path depends on the draw size, so it cannot be remembered.
        ResolvedState.APPROVED -> drawPath(
            Path().apply {
                moveTo(w * 0.20f, w * 0.54f)
                lineTo(w * 0.42f, w * 0.74f)
                lineTo(w * 0.80f, w * 0.30f)
            },
            tint, style = stroke,
        )
        ResolvedState.DENIED -> {
            drawCircle(tint, radius = w * 0.34f, center = center, style = Stroke(sw))
            drawLine(tint, Offset(w * 0.31f, w * 0.31f), Offset(w * 0.69f, w * 0.69f), strokeWidth = sw, cap = StrokeCap.Round)
        }
        else -> {
            drawCircle(tint, radius = w * 0.34f, center = center, style = Stroke(sw))
            drawLine(tint, center, Offset(center.x, w * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, center, Offset(w * 0.66f, w * 0.55f), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun StatusIcon(state: ResolvedState, tint: Color, size: Dp = 13.dp) {
    Canvas(Modifier.size(size)) { statusGlyph(state, tint) }
}

/** A small clock, for the countdown chip. */
@Composable
private fun ClockIcon(tint: Color, size: Dp = 12.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.12f
        drawCircle(tint, radius = w * 0.40f, center = center, style = Stroke(sw))
        drawLine(tint, center, Offset(center.x, w * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, center, Offset(w * 0.68f, w * 0.55f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

/** A right chevron, marking a Settings row as one that opens a screen. */
@Composable
private fun Chevron(tint: Color, size: Dp = 14.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.12f
        drawLine(tint, Offset(w * 0.40f, w * 0.28f), Offset(w * 0.64f, w * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.64f, w * 0.5f), Offset(w * 0.40f, w * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

// Shared components

/**
 * The list header: the mark, the deployment switcher and the tab's actions.
 * Export shows on Activity once the feed has rows, and as a spinner that
 * takes no tap while an export runs. Refresh shows on both lists.
 */
@Composable
private fun Header(state: UiState.Approvals, actions: AppActions) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val canExport = state.tab == ApprovalTab.Activity &&
        (state.exporting || (state.activity as? ActivityScreen.Resolved)?.items?.isNotEmpty() == true)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShieldMark(width = 22.dp)
        Spacer(Modifier.width(4.dp))
        Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            val name = state.deploymentName
            if (name != null) {
                DeploymentSwitcher(name, state.deployments, state.activeProjectId, actions::switchDeployment, actions::addDeployment)
            } else {
                Text(
                    WORDMARK,
                    fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.4.sp, color = muted,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        if (canExport && state.exporting) {
            Box(
                Modifier.size(48.dp).semantics(mergeDescendants = true) { contentDescription = "Exporting activity" },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = muted, strokeWidth = 1.6.dp, modifier = Modifier.size(18.dp))
            }
        } else if (canExport) {
            IconAffordance(label = "Export activity", onClick = actions::exportActivity) {
                PathIcon(EXPORT_PATH, grid = 18f, stroke = 1.6f, tint = muted, size = 18.dp)
            }
        }
        if (state.tab != ApprovalTab.Settings) {
            IconAffordance(label = "Refresh", enabled = !state.busy, onClick = actions::refresh) {
                PathIcon(REFRESH_PATH, grid = 18f, stroke = 1.6f, tint = muted, size = 18.dp)
            }
        }
    }
}

/** The active deployment's name as a button that opens the switcher, with "Add deployment" last. */
@Composable
private fun DeploymentSwitcher(
    name: String,
    deployments: List<DeploymentSummary>,
    activeProjectId: String?,
    onSwitch: (String) -> Unit,
    onAdd: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClickLabel = "Show deployments") { menuOpen = true }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                name,
                fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            PathIcon(CHEVRON_DOWN_PATH, grid = 10f, stroke = 1.6f, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 10.dp)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            deployments.forEach { d ->
                val isActive = d.projectId == activeProjectId
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isActive) "${d.name}  ✓" else d.name,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    onClick = { menuOpen = false; onSwitch(d.projectId) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Add deployment", color = MaterialTheme.colorScheme.primary) },
                onClick = { menuOpen = false; onAdd() },
            )
        }
    }
}

/**
 * A borderless header icon with a 48dp touch target. It carries [label],
 * because a Canvas glyph announces nothing.
 */
@Composable
private fun IconAffordance(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** PathIcon strokes SVG path data drawn on a [grid]-unit square, so the glyphs match the design. */
@Composable
private fun PathIcon(data: String, grid: Float, stroke: Float, tint: Color, size: Dp) {
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    Canvas(Modifier.size(size)) {
        val u = this.size.width / grid
        scale(u, u, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * The decision window as a chip. It stays neutral and turns red only in the
 * last 30 seconds or once closed, for a hold and a ticket alike. [left] adds
 * " left" to a running count, as on the decision screen.
 */
@Composable
private fun CountdownChip(expiresAt: Long?, nowEpochSeconds: Long, isTicket: Boolean, left: Boolean = false) {
    val compact = Expiry.compactLabel(expiresAt, nowEpochSeconds, isTicket) ?: return
    val expired = Expiry.isExpired(expiresAt, nowEpochSeconds)
    val label = if (left && !expired) "$compact left" else compact
    val hot = expired || Expiry.isUrgent(expiresAt, nowEpochSeconds)
    val content = if (hot) StrazaTheme.status.deniedFg else MaterialTheme.colorScheme.onSurface
    val bg = if (hot) StrazaTheme.status.deniedBg else MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClockIcon(content)
        // Tabular figures keep the digits a fixed width while they count down.
        Text(
            label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = content,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        )
    }
}

/**
 * Names the approval class: `⧗ TICKET` (day-scale) or `● BLOCKING` (an AI agent
 * is frozen on the call). Slate in both cases: a class is a category, and
 * colour is reserved for trust states.
 */
@Composable
private fun ClassBadge(isTicket: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (isTicket) "⧗" else "●", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (isTicket) "TICKET" else "BLOCKING",
            fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The filled amber button. */
@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

/** The outlined secondary button. */
@Composable
private fun GhostButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

/** A centered state: loading, empty, fail-closed or re-pair, with an optional action. */
@Composable
private fun StateBlock(
    title: String,
    body: String,
    loading: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() },
        )
        Text(
            body, fontSize = 13.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = 300.dp),
        )
        if (loading) {
            Spacer(Modifier.height(4.dp))
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        }
        action?.let { Spacer(Modifier.height(4.dp)); it() }
    }
}

/**
 * The re-pair screen for a trust failure. It is the one fail-closed state that
 * offers an action, because a stale pin does not heal by waiting.
 */
@Composable
private fun UntrustedBlock(reason: String, enabled: Boolean, onReEnroll: () -> Unit) {
    StateBlock(
        title = "This isn't the server you enrolled with",
        body = "Straza answered, but with a different certificate than the one this device " +
            "was paired to. That could be a rotated certificate, or an intercepted connection. " +
            "Nothing is approved either way. Pair again with a fresh code.\n\n($reason)",
        action = { PrimaryButton("Pair this device again", enabled = enabled, onClick = onReEnroll) },
    )
}

/**
 * The pre-expiry nudge, shown before the server starts answering 401. Its one
 * action is the same renewal the RenewNeeded screen offers.
 */
@Composable
private fun RenewSoonBanner(notice: RenewalNotice, enabled: Boolean, onRenew: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(13.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Pairing renews soon", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(notice.body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onRenew, enabled = enabled) { Text("Renew now") }
        }
    }
}

/** A transient result banner ("Recorded · approved"). */
@Composable
private fun Notice(text: String, onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(13.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, modifier = Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}

// Enrollment

@Composable
private fun EnrollmentScreen(
    state: UiState.NeedsEnrollment,
    actions: AppActions,
    versionLabel: String = "",
) {
    var payload by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 26.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        ShieldMark(width = 68.dp)
        Text("Pair this device", fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Scan the enrollment code your Straza console shows. It carries the server " +
                "address and the certificate this app will trust.",
            fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            modifier = Modifier.widthIn(max = 320.dp),
        )

        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            if (state.busy) "Enrolling…" else "Scan enrollment code",
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = actions::startScan,
        )
        TextButton(
            onClick = {
                if (manual) payload = ""
                manual = !manual
            },
            enabled = !state.busy,
        ) {
            Text(if (manual) "Hide manual entry" else "Enter the code manually")
        }

        if (manual) {
            // The scroll keeps the focused field above the keyboard but not the
            // button under it, so the button follows the keyboard and the code.
            val enrollInView = remember { BringIntoViewRequester() }
            val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
            LaunchedEffect(keyboard, payload) {
                if (keyboard > 0) enrollInView.bringIntoView()
            }
            OutlinedTextField(
                value = payload,
                onValueChange = { payload = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Enrollment code") },
                enabled = !state.busy,
                minLines = 3,
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono),
            )
            GhostButton(
                "Enroll",
                enabled = !state.busy && payload.isNotBlank(),
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(enrollInView),
                onClick = { actions.enroll(payload) },
            )
        }

        // A failed "add" lands here while other pairings still work, so the
        // way back to them stays on screen.
        if (state.hasDeployments) {
            TextButton(onClick = actions::stopScan, enabled = !state.busy) {
                Text("Back to deployments")
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            "The signing key is created in this phone's secure hardware and never leaves it. " +
                "If this phone is lost, an admin can revoke the pairing from the Straza " +
                "console at any time.",
            fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
            modifier = Modifier.widthIn(max = 320.dp),
        )
        VersionFooter(versionLabel)
    }
}

/** The build identity line. A blank label renders nothing. */
@Composable
private fun VersionFooter(label: String) {
    if (label.isBlank()) return
    Text(
        label,
        fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Mono,
        color = StrazaTheme.faint, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    )
}

/**
 * The confirmation behind [UiState.NeedsEnrollment.confirmReplace]. Keeping the
 * existing pairing is the prominent action.
 */
@Composable
private fun ReplacePairingScreen(prompt: ReplacePrompt, actions: AppActions) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 26.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShieldMark(width = 68.dp)
        Text(
            "Replace an existing pairing?",
            fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "The scanned code identifies itself as \"${prompt.claimedName}\". This phone " +
                "is already paired with that deployment as \"${prompt.existingName}\".",
            fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Text(
            "Replacing destroys the existing pairing's signing key on this phone. If this code " +
                "did not come from that deployment's own console, keep the existing pairing.",
            fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            "Keep existing pairing",
            modifier = Modifier.fillMaxWidth(),
            onClick = actions::cancelReplace,
        )
        OutlinedButton(
            onClick = actions::confirmReplace,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StrazaTheme.status.deniedFg),
        ) { Text("Replace pairing", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/**
 * The confirmation behind [UiState.Approvals.confirmRemove]. Removal cannot be
 * undone without a fresh enrollment code, so keeping the deployment is the
 * prominent action.
 */
@Composable
private fun RemovePairingScreen(deploymentName: String, actions: AppActions) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 26.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShieldMark(width = 68.dp)
        Text(
            "Remove this deployment?",
            fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "This phone is paired with \"$deploymentName\". Removing it destroys the " +
                "pairing's signing key on this phone and stops approvals and " +
                "notifications for this deployment.",
            fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Text(
            "This phone also tells the deployment to forget it; if that call fails " +
                "(offline, or an older server) the console keeps its record until an " +
                "admin revokes it there. Pairing this phone again needs a freshly " +
                "generated enrollment code.",
            fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            "Keep this deployment",
            modifier = Modifier.fillMaxWidth(),
            onClick = actions::cancelRemoveDeployment,
        )
        OutlinedButton(
            onClick = actions::confirmRemoveDeployment,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StrazaTheme.status.deniedFg),
        ) { Text("Remove deployment", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun ScannerScreen(state: UiState.NeedsEnrollment, actions: AppActions, scanner: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF05070C))) {
        scanner()

        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ReticleCorners()
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Point at the enrollment code",
                fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFFEDEFF4), textAlign = TextAlign.Center,
            )
            state.error?.let { Text(it, color = StrazaTheme.status.deniedFg, fontSize = 13.sp, textAlign = TextAlign.Center) }
            OutlinedButton(
                onClick = actions::stopScan, enabled = !state.busy, shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEDEFF4)),
            ) { Text("Cancel") }
            // Manual entry stays reachable from the viewfinder, so a camera that
            // will not focus or an emulator cannot dead-end the pairing.
            TextButton(onClick = actions::enterCodeManually, enabled = !state.busy) {
                Text("Enter the code manually", color = Color(0xFFEDEFF4), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        if (state.busy) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xB805070C)),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                Text("Enrolling this device…", color = Color(0xFFEDEFF4), fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ReticleCorners() {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "scan")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanY",
    )
    Canvas(Modifier.size(196.dp)) {
        val len = size.width * 0.17f
        val sw = 3.dp.toPx()
        val corners = listOf(
            Offset(0f, 0f) to listOf(Offset(len, 0f), Offset(0f, len)),
            Offset(size.width, 0f) to listOf(Offset(size.width - len, 0f), Offset(size.width, len)),
            Offset(0f, size.height) to listOf(Offset(len, size.height), Offset(0f, size.height - len)),
            Offset(size.width, size.height) to listOf(Offset(size.width - len, size.height), Offset(size.width, size.height - len)),
        )
        corners.forEach { (o, ends) -> ends.forEach { drawLine(accent, o, it, strokeWidth = sw, cap = StrokeCap.Round) } }

        // The sweeping line, with a soft leading glow.
        val y = size.height * (0.07f + 0.86f * t)
        val x0 = size.width * 0.10f
        val x1 = size.width * 0.90f
        drawLine(accent.copy(alpha = 0.18f), Offset(x0, y), Offset(x1, y), strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
        drawLine(accent, Offset(x0, y), Offset(x1, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

// Approvals: header, the three tabs and the bottom bar

/**
 * The enrolled root. The bottom bar's surface runs to the screen's bottom edge
 * with its content above the bottom inset. The rest keeps the top and side insets.
 */
@Composable
private fun ApprovalsScreen(state: UiState.Approvals, actions: AppActions, versionLabel: String) {
    // The bar's number and the lanes come from this one queue.
    val queue = (state.screen as? ApprovalScreen.Pending)?.let { PendingQueue.of(it.requests) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            Header(state, actions)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state.tab) {
                    ApprovalTab.Decide -> DecideTab(state, queue, actions, versionLabel)
                    ApprovalTab.Activity -> ActivityTab(state, actions)
                    ApprovalTab.Settings -> SettingsTab(state, actions, versionLabel)
                }
            }
        }
        BottomBar(state.tab, waiting = queue?.count ?: 0, onSelect = actions::selectTab)
    }
}

/** The bar with To decide, Activity and Settings. To decide carries the one count. */
@Composable
private fun BottomBar(tab: ApprovalTab, waiting: Int, onSelect: (ApprovalTab) -> Unit) {
    val line = MaterialTheme.colorScheme.outline
    Row(
        // selectableGroup here plus Role.Tab on each item: TalkBack announces
        // "tab, selected, 1 of 3" instead of an anonymous clickable.
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind { drawLine(line, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)
            .selectableGroup(),
    ) {
        BarItem("To decide", TAB_DECIDE_PATH, tab == ApprovalTab.Decide, badge = waiting, modifier = Modifier.weight(1f)) {
            onSelect(ApprovalTab.Decide)
        }
        BarItem("Activity", TAB_ACTIVITY_PATH, tab == ApprovalTab.Activity, modifier = Modifier.weight(1f)) {
            onSelect(ApprovalTab.Activity)
        }
        BarItem("Settings", TAB_SETTINGS_PATH, tab == ApprovalTab.Settings, modifier = Modifier.weight(1f)) {
            onSelect(ApprovalTab.Settings)
        }
    }
}

@Composable
private fun BarItem(
    label: String,
    icon: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(width = 56.dp, height = 28.dp)) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) accent.copy(alpha = 0.13f) else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                PathIcon(icon, grid = 20f, stroke = 1.7f, tint = if (selected) accent else muted, size = 20.dp)
            }
            if (badge > 0) {
                Text(
                    "$badge",
                    fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-6).dp, y = (-3).dp)
                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .semantics { contentDescription = "$badge waiting" },
                )
            }
        }
        Text(
            label,
            fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else muted,
        )
    }
}

/** A lane or date-group header: the name and, when given, a short note on the same line. */
@Composable
private fun LaneHeader(name: String, note: String?, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            name, Modifier.alignByBaseline(),
            fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (note != null) {
            Text(note, Modifier.alignByBaseline(), fontSize = 12.5.sp, lineHeight = 17.sp, color = StrazaTheme.faint)
        }
    }
}

// To decide

@Composable
private fun DecideTab(state: UiState.Approvals, queue: PendingQueue?, actions: AppActions, versionLabel: String) {
    Column(Modifier.fillMaxSize()) {
        state.notice?.let {
            Box(Modifier.padding(16.dp)) { Notice(it, actions::dismissNotice) }
        }
        // The pre-expiry nudge shows only over a live list. The renewal,
        // suspension and outage states each carry their own message.
        if (state.screen is ApprovalScreen.Pending) {
            RenewalNotices.of(state.tokenExpiresAtEpochSeconds, state.nowEpochSeconds)?.let { nudge ->
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    RenewSoonBanner(nudge, enabled = !state.busy, onRenew = actions::renewPairing)
                }
            }
        }
        when (val screen = state.screen) {
            ApprovalScreen.NotEnrolled, ApprovalScreen.Loading ->
                StateBlock("Loading", "Fetching what needs your decision…", loading = true)

            ApprovalScreen.Revoked ->
                StateBlock("Enrollment revoked", "This device can no longer approve requests. Ask an administrator to enroll it again.")

            // The token aged out but the hardware key did not, so renewal needs
            // no re-scan and destroys nothing.
            ApprovalScreen.RenewNeeded ->
                StateBlock(
                    "Pairing needs renewal",
                    "This deployment's pairing token has expired. Renewing re-authenticates with this " +
                        "phone's secure hardware key. Confirm with your fingerprint or screen lock. " +
                        "No new code is needed.",
                    action = {
                        PrimaryButton("Renew pairing", enabled = !state.busy, onClick = actions::renewPairing)
                    },
                )

            // Fail-closed but self-healing: the poll keeps running underneath,
            // so reactivation on the server restores the list.
            is ApprovalScreen.Suspended ->
                StateBlock("Pairing suspended", screen.reason)

            // The deployment refused this build. Nothing is destroyed, and the
            // poll waits for this button or the next return to the app.
            is ApprovalScreen.UpdateRequired -> {
                val line = updateLine(screen.minBuild, versionLabel)
                StateBlock(
                    "Update the app",
                    "This deployment needs a newer version of Straza Approver. Update the app, then open it " +
                        "again. Your pairing and key are kept." + if (line.isEmpty()) "" else "\n\n$line",
                    action = { PrimaryButton("Check again", onClick = actions::refresh) },
                )
            }

            is ApprovalScreen.CannotReach ->
                StateBlock(
                    "Can't reach Straza",
                    "Approvals can't be decided while the server is unreachable. A request that times out is denied by the server, not approved.\n\n(${screen.reason})",
                    loading = true,
                )

            is ApprovalScreen.Untrusted ->
                UntrustedBlock(screen.reason, enabled = !state.busy, onReEnroll = actions::reEnroll)

            is ApprovalScreen.Pending ->
                if (queue == null || queue.isEmpty) {
                    StateBlock("Nothing waiting", "New requests appear here.")
                } else {
                    DecideLanes(queue, state.nowEpochSeconds, actions)
                }
        }
    }
}

/** updateLine names the build the deployment needs, when it said, and the one installed. */
private fun updateLine(minBuild: Int?, versionLabel: String): String =
    listOfNotNull(
        minBuild?.let { "Needed: build $it or newer." },
        versionLabel.takeIf { it.isNotBlank() }?.let { "Installed: $it" },
    ).joinToString(" ")

/**
 * The two lanes. Decide now holds the calls an AI agent is stopped on, and
 * always shows so that an empty lane says so. Tickets shows only with rows.
 * Server order is kept inside each lane.
 */
@Composable
private fun DecideLanes(queue: PendingQueue, nowEpochSeconds: Long, actions: AppActions) {
    val holds = queue.blocking.size
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "h-decide") {
            LaneHeader(
                "Decide now",
                when (holds) {
                    0 -> "0 · no agent is waiting on you"
                    1 -> "1 · an agent is waiting"
                    else -> "$holds · an agent is waiting on each"
                },
                Modifier.padding(top = 6.dp),
            )
        }
        items(queue.blocking, key = { it.id }) { PendingCard(it, nowEpochSeconds) { actions.select(it) } }
        if (queue.tickets.isNotEmpty()) {
            item(key = "h-tickets") {
                LaneHeader("Tickets", "${queue.tickets.size} · no agent is waiting", Modifier.padding(top = 10.dp))
            }
            items(queue.tickets, key = { it.id }) { PendingCard(it, nowEpochSeconds) { actions.select(it) } }
        }
    }
}

/** A pending request as one button that opens the decision screen. */
@Composable
private fun PendingCard(request: PendingRequest, nowEpochSeconds: Long, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val args = ArgsLine.of(request.argsPreview)
    val where = request.app.ifBlank { if (request.runsOnAgentMachine) "on the agent's machine" else "" }
    val who = DecidedAttribution.requesterOnCard(request.requester, request.requesterKind)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    request.actionTitle,
                    fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (where.isNotEmpty()) {
                    Text(where, fontSize = 12.5.sp, lineHeight = 17.sp, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            CountdownChip(request.expiresAtEpochSeconds, nowEpochSeconds, request.isTicket)
        }
        Text(
            args.text,
            fontSize = 13.sp, lineHeight = 18.sp,
            color = if (args.warn) StrazaTheme.status.expiredFg else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (who.isNotBlank()) {
                Text(
                    who, fontSize = 12.5.sp, lineHeight = 17.sp, color = StrazaTheme.faint,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (DecidedAttribution.isNhi(request.requesterKind)) AgentTag()
        }
    }
}

/** The outlined tag beside a requester that is a non-human identity. */
@Composable
private fun AgentTag() {
    Text(
        "AI AGENT",
        fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

// Activity: filters, date groups and rows

@Composable
private fun ActivityTab(state: UiState.Approvals, actions: AppActions) {
    Column(Modifier.fillMaxSize()) {
        // Export fires from this tab, so its notice renders here too.
        state.notice?.let {
            Box(Modifier.padding(16.dp)) { Notice(it, actions::dismissNotice) }
        }
        ActivityTabBody(state, actions)
    }
}

@Composable
private fun ActivityTabBody(state: UiState.Approvals, actions: AppActions) {
    when (val screen = state.activity) {
        ActivityScreen.Loading -> StateBlock("Loading", "Fetching recent activity…", loading = true)

        ActivityScreen.Revoked ->
            StateBlock("Enrollment revoked", "This device can no longer reach Straza. Ask an administrator to enroll it again.")

        is ActivityScreen.CannotReach ->
            StateBlock("Can't reach Straza", "Recent activity can't be shown while the server is unreachable.\n\n(${screen.reason})", loading = true)

        is ActivityScreen.Untrusted -> UntrustedBlock(screen.reason, enabled = !state.busy, onReEnroll = actions::reEnroll)

        is ActivityScreen.Resolved -> {
            val all = screen.items
            val shown = state.activityFilter?.let { f -> all.filter { it.state == f } } ?: all
            Column(Modifier.fillMaxSize()) {
                // One row open at a time. Hoisted above the rows so it survives
                // LazyColumn recycling, and saveable so it survives rotation.
                var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
                FilterChips(all, state.activityFilter, actions::filterActivity)
                if (shown.isEmpty()) {
                    StateBlock("Nothing here", "No ${state.activityFilter?.let { label(it).lowercase() } ?: "resolved"} requests to show.")
                } else {
                    val groups = groupByBucket(shown, state.nowEpochSeconds)
                    val listState = rememberLazyListState()
                    // Opening a row scrolls it to the top of the list. Otherwise
                    // collapsing an open row above shifts the tapped row up and
                    // its detail can land below the fold. The index follows the
                    // LazyColumn's emission order: header, then rows, per bucket.
                    val flatKeys = remember(groups) { groups.flatMap { (b, rows) -> listOf("h-$b") + rows.map { it.id } } }
                    LaunchedEffect(expandedId, flatKeys) {
                        val idx = expandedId?.let { flatKeys.indexOf(it) } ?: -1
                        if (idx >= 0) listState.animateScrollToItem(idx)
                    }
                    LazyColumn(state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        groups.forEach { (bucket, rows) ->
                            item(key = "h-$bucket") {
                                LaneHeader(bucket, note = null, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                            }
                            itemsIndexed(rows, key = { _, it -> it.id }) { i, item ->
                                ActivityRow(
                                    item, state.nowEpochSeconds, state.thisDeviceId,
                                    first = i == 0, last = i == rows.lastIndex,
                                    expanded = expandedId == item.id,
                                    onToggle = { expandedId = if (expandedId == item.id) null else item.id },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChips(all: List<ResolvedRequest>, selected: ResolvedState?, onFilter: (ResolvedState?) -> Unit) {
    val counts = all.groupingBy { it.state }.eachCount()
    Row(
        // selectableGroup plus per-chip selected semantics: TalkBack announces
        // "Approved, 3, selected" instead of four anonymous clickables.
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Chip("All", all.size, selected == null) { onFilter(null) }
        listOf(ResolvedState.APPROVED, ResolvedState.DENIED, ResolvedState.EXPIRED).forEach { st ->
            Chip(label(st), counts[st] ?: 0, selected == st) { onFilter(if (selected == st) null else st) }
        }
    }
}

@Composable
private fun Chip(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        // The 48dp touch minimum is on this outer node; the bordered pill
        // below is the visual. Role.Checkbox fits a filter that toggles, as
        // in Material's FilterChip.
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(11.dp))
                .background(if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
                .border(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline, RoundedCornerShape(11.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            )
            Text("$count", fontSize = 11.5.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = if (selected) accent else StrazaTheme.faint)
        }
    }
}

/**
 * Draws one lazy item's slice of a rounded, outlined card, so a date group's
 * rows read as one card while each row stays its own lazy item. A slice that
 * is not at an end draws its outline past its own bounds and clips, which
 * leaves only the sides, plus a divider at its top.
 */
private fun Modifier.cardSlice(first: Boolean, last: Boolean, fill: Color, line: Color): Modifier = drawBehind {
    val r = CORNER_RADIUS.toPx()
    val sw = 1.dp.toPx()
    val top = if (first) 0f else -2 * r
    val bottom = if (last) size.height else size.height + 2 * r
    clipRect {
        drawRoundRect(fill, Offset(0f, top), Size(size.width, bottom - top), CornerRadius(r))
        drawRoundRect(
            line, Offset(sw / 2, top + sw / 2), Size(size.width - sw, bottom - top - sw), CornerRadius(r),
            style = Stroke(sw),
        )
        if (!first) drawLine(line, Offset(0f, sw / 2), Offset(size.width, sw / 2), sw)
    }
}

private val CORNER_RADIUS = 14.dp

/**
 * A resolved row: the outcome mark, the action and app, the line that says who
 * decided and what happened after, and the age. Tapping folds the detail open
 * inside the card. Read-only: nothing here leads to a decision.
 */
@Composable
private fun ActivityRow(
    item: ResolvedRequest,
    nowEpochSeconds: Long,
    thisDeviceId: String?,
    first: Boolean,
    last: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    // A ticket's `state` stays approved after consumption, so the outcome shown
    // is derived (used, grant active, unused), not read off `state`.
    val outcome = ActivityOutcome.of(item, nowEpochSeconds)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val inner = CORNER_RADIUS - 1.dp
    Column(
        Modifier
            .fillMaxWidth()
            .cardSlice(first, last, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.outline)
            .padding(start = 1.dp, end = 1.dp, top = if (first) 1.dp else 0.dp, bottom = if (last) 1.dp else 0.dp)
            .clip(
                RoundedCornerShape(
                    topStart = if (first) inner else 0.dp, topEnd = if (first) inner else 0.dp,
                    bottomStart = if (last) inner else 0.dp, bottomEnd = if (last) inner else 0.dp,
                ),
            ),
    ) {
        Row(
            // No ripple: the row grows on tap, so the indication's bounds would
            // jump to the full detail height mid-animation, which draws as a
            // large flash on iOS. The detail opening is the click feedback.
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                )
                .semantics { stateDescription = if (expanded) "expanded" else "collapsed" }
                .padding(horizontal = 11.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutcomeMark(ActivityLine.mark(outcome))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    buildAnnotatedString {
                        append(item.actionTitle)
                        if (item.app.isNotBlank()) {
                            withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = muted)) {
                                append(" ${item.app}")
                            }
                        }
                    },
                    fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    ActivityLine.text(item, outcome, nowEpochSeconds, thisDeviceId),
                    fontSize = 12.5.sp, lineHeight = 17.sp, color = muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            RelativeTime.label(item.decidedAtEpochSeconds, nowEpochSeconds)?.let {
                Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = StrazaTheme.faint, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (expanded) {
            val line = MaterialTheme.colorScheme.outline
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .drawBehind { drawLine(line, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }
                    .padding(start = 11.dp, end = 11.dp, top = 4.dp, bottom = 10.dp),
            ) {
                ActivityDetail(item, outcome, nowEpochSeconds, thisDeviceId)
            }
        }
    }
}

/** The round outcome mark at the start of an Activity row: a tick, a cross or a dash. */
@Composable
private fun OutcomeMark(mark: ActivityMark) {
    val status = StrazaTheme.status
    val (fg, bg, path) = when (mark) {
        ActivityMark.OK -> Triple(status.approvedFg, status.approvedBg, MARK_OK_PATH)
        ActivityMark.NO -> Triple(status.deniedFg, status.deniedBg, MARK_NO_PATH)
        ActivityMark.IDLE -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant, MARK_IDLE_PATH)
    }
    Box(
        Modifier.padding(top = 1.dp, end = 2.dp).size(22.dp).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        PathIcon(path, grid = 12f, stroke = 1.7f, tint = fg, size = 12.dp)
    }
}

/** The expanded detail of a resolved row, drawn with the decision screen's cards, rows and block headers. */
@Composable
private fun ActivityDetail(item: ResolvedRequest, outcome: ActivityOutcome, nowEpochSeconds: Long, thisDeviceId: String?) {
    Column(Modifier.padding(top = 7.dp, bottom = 2.dp, end = 2.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        KvRows(
            listOfNotNull(
                // The wire identity, which the collapsed row's humanized title omits.
                // The console, Slack and the audit record use this string.
                item.toolWire.takeIf { it.isNotBlank() }?.let { Triple("Tool", it, true) },
                Triple("Policy rule", item.ruleId.ifBlank { "–" }, true),
                // Local wall time plus UTC offset, so the row reconciles against the
                // server's audit record without timezone arithmetic.
                AuditStamp.local(item.decidedAtEpochSeconds)?.let { Triple("Decided", it, true) },
                // The agent session that raised it, when the server sent one.
                ExecutionContext.line(item.sessionId, item.harness)?.let { Triple("Session", it, true) },
            ),
        )
        item.argsPreview?.takeIf { it.preview.isNotBlank() }?.let { ArgsBlock(item.id, item.kind, it) }
        // The use window: a ticket's grant, or a hold's short retry window on
        // servers that send one.
        if (item.grantExpiresAtEpochSeconds != null) {
            val use = when (outcome) {
                ActivityOutcome.USED -> "Used" + (item.consumedBy?.let { " by $it" } ?: "") +
                    (RelativeTime.label(item.consumedAtEpochSeconds, nowEpochSeconds)?.let { " · $it" } ?: "")
                ActivityOutcome.GRANT_ACTIVE ->
                    "Active · agent can act " + (Expiry.coarseLabel(item.grantExpiresAtEpochSeconds, nowEpochSeconds) ?: "")
                ActivityOutcome.RAN_ONCE -> "Ran once" + (item.consumedBy?.let { " · session $it" } ?: "") +
                    (RelativeTime.label(item.consumedAtEpochSeconds, nowEpochSeconds)?.let { " · $it" } ?: "")
                ActivityOutcome.RUN_PENDING ->
                    "Not run yet · retry window " + (Expiry.label(item.grantExpiresAtEpochSeconds, nowEpochSeconds) ?: "open")
                ActivityOutcome.NOT_RUN -> "Not run · the retry window closed"
                else -> "Grant window expired unused"
            }
            KvRows(listOf(Triple(if (item.isTicket) "Grant" else "Run", use, false)))
        }
        AgentReason(item.justification)
        // The decider's own words, kept apart from the agent's claim above.
        if (item.decidedReason.isNotBlank()) {
            DeciderReason(
                reason = item.decidedReason,
                decidedBy = item.decidedBy,
                surfaceTag = DecidedAttribution.surfaceTag(item.decidedViaSurface, item.decidedViaDeviceId, thisDeviceId),
            )
        }
    }
}

/**
 * The decider's recorded words, drawn apart from [AgentReason]: a plate, an
 * amber edge and an amber attribution. A reason
 * longer than [REASON_FOLD_CHARS] or spanning several lines folds to a one-line
 * snippet with an explicit "Show all".
 */
@Composable
private fun DeciderReason(reason: String, decidedBy: String?, surfaceTag: String?) {
    var expandedReason by remember(reason) { mutableStateOf(false) }
    val folds = reason.length > REASON_FOLD_CHARS || '\n' in reason
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Reason recorded" + (decidedBy?.let { " by $it" } ?: ""),
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    surfaceTag?.let {
                        Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                it, fontSize = 9.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (!folds || expandedReason) {
                    Text("\"$reason\"", fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface)
                } else {
                    Text(
                        "\"" + reason.lineSequence().first(),
                        fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (folds) {
                    Text(
                        if (expandedReason) "Show less" else "Show all",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { expandedReason = !expandedReason }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/** The fold threshold for a decider reason, the same one the approvals page uses. */
private const val REASON_FOLD_CHARS = 160

// Settings

@Composable
private fun SettingsTab(state: UiState.Approvals, actions: AppActions, versionLabel: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.notice?.let { Notice(it, actions::dismissNotice) }
        SettingsGroupLabel("NOTIFICATIONS")
        KvCard {
            SettingsRow("Push service", "Who tells this phone that a request is waiting", onClick = actions::openNotificationSettings)
        }
        SettingsGroupLabel("DEPLOYMENTS")
        KvCard {
            SettingsRow("Add deployment", "Pair this phone with another Straza server", onClick = actions::addDeployment)
            state.deploymentName?.let { name ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                // The danger colour, and only a confirmation behind it.
                SettingsRow("Remove this deployment", name, danger = true, onClick = actions::removeDeployment)
            }
        }
        VersionFooter(versionLabel)
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp),
    )
}

/** A Settings entry: one button with a title, a line under it and a chevron. */
@Composable
private fun SettingsRow(title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                color = if (danger) StrazaTheme.status.deniedFg else MaterialTheme.colorScheme.onSurface,
            )
            Text(sub, fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Chevron(StrazaTheme.faint)
    }
}

// Decision detail

/**
 * The decision screen: the call, who asked, what an approval covers, then the
 * pinned verbs. The verbs exist only while the window is open. The body
 * scrolls between the pinned Back row and the verbs, so the keyboard and a
 * long call never push either away.
 */
@Composable
private fun DecisionScreen(request: PendingRequest, state: UiState.Approvals, actions: AppActions) {
    val expired = Expiry.isExpired(request.expiresAtEpochSeconds, state.nowEpochSeconds)
    // The optional decider reason. Keyed to the request id, so one request's
    // words cannot carry over to another. The draft leaves this screen only
    // through actions.decide, so what is signed is what was on screen.
    var reasonOpen by remember(request.id) { mutableStateOf(false) }
    var reasonDraft by remember(request.id) { mutableStateOf("") }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val amber = StrazaTheme.status.expiredFg
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackLink(enabled = !state.busy) { actions.select(null) }
            Spacer(Modifier.weight(1f))
            ClassBadge(isTicket = request.isTicket)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    request.actionTitle,
                    fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val where = request.app.ifBlank { if (request.runsOnAgentMachine) "on the agent's machine" else "" }
                val tag = SummaryText.kindTag(request.kind)
                if (tag != null) {
                    // On the first baseline, so the pill stays on the first line when a long line wraps.
                    val (line, toolFrom) = SummaryText.kindLine(request.kind, where, request.toolName)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        KindPill(tag, Modifier.alignByBaseline())
                        if (line.isNotEmpty()) {
                            Text(
                                buildAnnotatedString {
                                    append(line)
                                    toolFrom?.let { addStyle(SpanStyle(fontFamily = Mono, fontSize = 12.5.sp), it, line.length) }
                                },
                                fontSize = 13.5.sp, lineHeight = 18.sp, color = muted, modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }
                } else if (where.isNotEmpty()) {
                    Text(where, fontSize = 13.5.sp, lineHeight = 18.sp, color = muted)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                CountdownChip(request.expiresAtEpochSeconds, state.nowEpochSeconds, request.isTicket, left = true)
                if (!expired) {
                    Text(
                        if (request.isTicket) "to decide" else "then denied automatically",
                        fontSize = 12.5.sp, lineHeight = 17.sp, color = StrazaTheme.faint,
                    )
                }
            }
            // A ticket approval opens a one-time grant window. Its length is
            // policy and unknown until approval, so the text names no duration.
            if (request.isTicket && !expired) {
                Text(
                    "Approving opens a one-time window for the agent to act. Denying is final for this ticket's window.",
                    fontSize = 13.sp, lineHeight = 17.sp, color = muted,
                )
            }

            KvCard {
                val (who, forWhom) = DecidedAttribution.requesterOnScreen(request.requester, request.requesterKind)
                KvLine("Requested by", first = true) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(who.ifBlank { "–" }, fontSize = 13.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                            if (DecidedAttribution.isNhi(request.requesterKind)) AgentTag()
                        }
                        forWhom?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = StrazaTheme.faint) }
                    }
                }
                if (request.kind == "mcp.call" && request.app.isNotBlank()) {
                    KvLine("MCP server") {
                        Text(request.app, fontSize = 13.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (request.kind == "mcp.call" && request.toolName.isNotBlank()) {
                    KvLine("MCP tool") {
                        Text(
                            request.toolName,
                            fontSize = 12.5.sp, lineHeight = 18.sp, fontFamily = Mono, color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                DecisionWords.appliesTo(request.argsPreview)?.let {
                    KvLine("Applies to") { Text(it, fontSize = 13.5.sp, lineHeight = 18.sp, color = amber) }
                }
                // Once the window has closed nothing waits on the decision.
                DecisionWords.agentStatus(request.isTicket, request.lane, request.kind)?.takeIf { !expired }?.let {
                    KvLine("Agent") {
                        Text(it, fontSize = 13.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            ArgsBlock(request.id, request.kind, request.argsPreview)

            AgentReason(request.justification)

            DetailsFold(
                request.id,
                listOfNotNull(
                    Triple("Policy rule", request.ruleId.ifBlank { "–" }, true),
                    state.deploymentName?.takeIf { it.isNotBlank() }?.let { Triple("Deployment", it, false) },
                    ExecutionContext.line(request.sessionId, request.harness)?.let { Triple("Session", it, true) },
                    request.toolWire.takeIf { it.isNotBlank() }?.let { Triple("Tool", it, true) },
                    request.argsPreview?.hashPrefix?.takeIf { it.isNotBlank() }?.let { Triple("Fingerprint", "sha256:$it", true) },
                ),
            )
        }

        DecisionFooter {
            state.notice?.let { Notice(it, actions::dismissNotice) }
            if (expired) {
                Surface(color = StrazaTheme.status.expiredBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusIcon(ResolvedState.EXPIRED, amber)
                        Text(
                            "Expired · denied on timeout. If the action is still needed it must be requested again.",
                            fontSize = 13.sp, color = amber,
                        )
                    }
                }
            } else {
                if (reasonOpen) ReasonField(reasonDraft) { reasonDraft = it }
                DecisionWords.unseenLine(request.argsPreview)?.let {
                    Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = amber)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { actions.decide(request, Verdict.DENY, reasonDraft) },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StrazaTheme.status.deniedFg),
                    ) { Text("Deny", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    Button(
                        onClick = { actions.decide(request, Verdict.APPROVE, reasonDraft) },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(13.dp),
                    ) { Text("Approve", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PathIcon(FINGERPRINT_PATH, grid = 15f, stroke = 1.2f, tint = StrazaTheme.faint, size = 15.dp)
                    Text(
                        "Your phone asks you to confirm next.",
                        fontSize = 12.sp, lineHeight = 16.sp, color = StrazaTheme.faint, modifier = Modifier.weight(1f),
                    )
                    if (!reasonOpen) {
                        TextButton(
                            onClick = { reasonOpen = true },
                            enabled = !state.busy,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text("Add a reason", fontSize = 12.5.sp) }
                    }
                }
            }
        }
    }
}

/** KindPill is the filled tag that names the request's kind on the line under the decision screen's title. */
@Composable
private fun KindPill(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
        color = MaterialTheme.colorScheme.onPrimary, maxLines = 1,
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** The accent Back link with a left chevron and a 48dp touch target. */
@Composable
private fun BackLink(enabled: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PathIcon(BACK_PATH, grid = 16f, stroke = 1.8f, tint = accent, size = 16.dp)
        Text("Back", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = accent)
    }
}

/** The pinned bottom of the decision screen, on the surface colour, its content above the bottom inset. */
@Composable
private fun DecisionFooter(content: @Composable ColumnScope.() -> Unit) {
    val line = MaterialTheme.colorScheme.outline
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind { drawLine(line, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        content = content,
    )
}

@Composable
private fun KvCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

/** A two-column card row: a faint label at the left and the value beside it, on one baseline. */
@Composable
private fun KvLine(label: String, first: Boolean = false, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    if (!first) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(
            label, Modifier.width(104.dp).alignByBaseline(),
            fontSize = 12.5.sp, lineHeight = 17.sp, color = StrazaTheme.faint,
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).alignByBaseline()) { value() }
    }
}

/** A block header: the uppercase name, an optional count, an optional amber note, and an optional control at the right. */
@Composable
private fun BlockHeader(name: String, count: String? = null, note: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            name, fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        count?.let { Text(it, fontSize = 11.5.sp, lineHeight = 15.sp, fontFamily = Mono, color = StrazaTheme.faint) }
        note?.let { Text(it, fontSize = 11.5.sp, lineHeight = 15.sp, fontFamily = Mono, color = StrazaTheme.status.expiredFg) }
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

/**
 * The call's arguments: a table for a flat MCP call, the command for a shell
 * call, the stored text for anything else, and a warning when none were sent.
 * [id] keys the view and fold state, which is presentation only.
 */
@Composable
private fun ArgsBlock(id: String, kind: String, args: ArgsPreview?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (args == null || args.preview.isBlank()) {
            BlockHeader("ARGUMENTS", "0")
            KvCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "The server sent no arguments.",
                        fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = StrazaTheme.status.expiredFg,
                    )
                    Text(
                        "You cannot see what this call will do.",
                        fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Column
        }
        val rows = remember(kind, args) { ArgsTable.of(kind, args) }
        when {
            kind == "shell.exec" -> {
                BlockHeader("COMMAND", "${args.preview.encodeToByteArray().size} bytes")
                KvCard {
                    CutBanner(args)
                    StoredText(args.preview, 13.sp, 20.sp)
                }
            }
            rows != null -> {
                var raw by rememberSaveable(id) { mutableStateOf(false) }
                val cuts = rows.count { it.cut != null }
                BlockHeader("ARGUMENTS", "${rows.size}", if (cuts > 0) "· $cuts cut" else null) { ViewSwitch(raw) { raw = it } }
                KvCard {
                    if (raw) {
                        CutBanner(args)
                        StoredText(args.preview, 12.sp, 18.5.sp)
                    } else {
                        ArgsTableView(id, rows)
                    }
                }
            }
            else -> {
                BlockHeader("ARGUMENTS")
                KvCard {
                    CutBanner(args)
                    StoredText(args.preview, 12.sp, 18.5.sp)
                }
            }
        }
    }
}

/** StoredText draws the preview in mono, wrapping, as the server sent it. */
@Composable
private fun StoredText(text: String, size: TextUnit, lineHeight: TextUnit) {
    // The server redacts this text and writes hidden and direction characters
    // as visible escapes, so it is drawn as sent and not filtered again here.
    Text(
        text,
        fontFamily = Mono, fontSize = size, lineHeight = lineHeight, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/** The amber note at the top of a cut preview's card, or nothing when the preview is whole. */
@Composable
private fun CutBanner(args: ArgsPreview) {
    val note = DecisionWords.cutNote(args) ?: return
    val amber = StrazaTheme.status.expiredFg
    val line = MaterialTheme.colorScheme.outline
    Row(
        Modifier
            .fillMaxWidth()
            .background(StrazaTheme.status.expiredBg)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.padding(top = 1.dp)) { PathIcon(WARN_PATH, grid = 15f, stroke = 1.3f, tint = amber, size = 15.dp) }
        Text(note, fontSize = 13.sp, lineHeight = 18.sp, color = amber)
    }
}

/** The Table and Raw choice for a flat call's arguments. The pill is drawn inside a 48dp touch row. */
@Composable
private fun ViewSwitch(raw: Boolean, onRaw: (Boolean) -> Unit) {
    val plate = MaterialTheme.colorScheme.surfaceVariant
    Row(
        Modifier
            .selectableGroup()
            .drawBehind {
                val h = 30.dp.toPx()
                drawRoundRect(plate, Offset(0f, (size.height - h) / 2), Size(size.width, h), CornerRadius(8.dp.toPx()))
            }
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SwitchItem("Table", selected = !raw) { onRaw(false) }
        SwitchItem("Raw", selected = raw) { onRaw(true) }
    }
}

@Composable
private fun SwitchItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(shape)
                .then(
                    if (selected) {
                        Modifier
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * The flat call as two columns. The name column fits the widest name up to 44%
 * of the card, so every row shares one dividing line.
 */
@Composable
private fun ArgsTableView(id: String, rows: List<ArgRow>) {
    val measurer = rememberTextMeasurer()
    val nameStyle = TextStyle(fontFamily = Mono, fontSize = 12.sp, lineHeight = 18.sp)
    val widest = remember(rows, measurer) { rows.maxOf { measurer.measure(it.name, nameStyle).size.width } }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val nameWidth = minOf(with(density) { widest.toDp() } + 23.dp, maxWidth * 0.44f)
        Column {
            rows.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                key(row.name) { ArgTableRow(id, row, nameWidth, nameStyle) }
            }
        }
    }
}

@Composable
private fun ArgTableRow(id: String, row: ArgRow, nameWidth: Dp, nameStyle: TextStyle) {
    val line = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val x = nameWidth.toPx() - 0.5.dp.toPx()
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        },
    ) {
        Column(Modifier.width(nameWidth).alignByBaseline().padding(start = 12.dp, end = 11.dp, top = 7.dp, bottom = 7.dp)) {
            Text(
                // A zero-width space after each underscore lets a long name break
                // there. The semantics keep the name as sent.
                row.name.replace("_", "_\u200B"),
                style = nameStyle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(row.name) },
            )
            if (row.cut != null) CutChip()
        }
        Column(Modifier.weight(1f).alignByBaseline().padding(start = 10.dp, end = 12.dp, top = 7.dp, bottom = 7.dp)) {
            when {
                row.cut != null -> CutValue(id, row, row.cut)
                row.hidden -> HiddenPlate()
                row.literal -> Text(row.value, fontSize = 12.5.sp, lineHeight = 18.sp, fontFamily = Mono, color = onSurface)
                else -> {
                    val lines = row.value.count { it == '\n' } + 1
                    var open by rememberSaveable(id, row.name) { mutableStateOf(false) }
                    var clipped by remember { mutableStateOf(false) }
                    Text(
                        // A tab is drawn as four spaces. Raw shows the text as sent.
                        row.value.replace("\t", "    "), fontSize = 13.sp, lineHeight = 18.sp, color = onSurface,
                        maxLines = when {
                            open -> Int.MAX_VALUE
                            lines > 1 -> FOLDED_LINES
                            row.value.length > ArgsTable.LONG_VALUE_CHARS -> 2
                            else -> Int.MAX_VALUE
                        },
                        overflow = if (lines > 1) TextOverflow.Clip else TextOverflow.Ellipsis,
                        // Only the folded layout says whether the control is needed.
                        onTextLayout = { if (!open) clipped = it.hasVisualOverflow },
                    )
                    if (open || clipped) {
                        FoldControl(
                            when {
                                open -> "Show less"
                                lines > FOLDED_LINES -> "Show all $lines lines"
                                else -> "Show all · ${row.value.encodeToByteArray().size} bytes"
                            },
                        ) { open = !open }
                    }
                }
            }
        }
    }
}

/** FOLDED_LINES is how many lines a folded value with line breaks shows. */
private const val FOLDED_LINES = 6

/** CUT_FOLDED_LINES is how many lines the head and the tail of a folded cut value each show. */
private const val CUT_FOLDED_LINES = 3

/** FoldControl is the link under a value that opens or folds it. */
@Composable
private fun FoldControl(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
    )
}

/** CutValue draws a value the server cut: its head, a band with the bytes left out, and its tail, each folded until opened. */
@Composable
private fun CutValue(id: String, row: ArgRow, cut: ArgRow.Cut) {
    var open by rememberSaveable(id, row.name) { mutableStateOf(false) }
    var headClipped by remember { mutableStateOf(false) }
    var tailClipped by remember { mutableStateOf(false) }
    val head = row.value.substring(0, cut.mark.first)
    val tail = row.value.substring(cut.mark.last + 1)
    if (head.isNotEmpty()) CutPart(head, open) { headClipped = it }
    CutBand(cut.bytes)
    if (tail.isNotEmpty()) CutPart(tail, open) { tailClipped = it }
    if (open || headClipped || tailClipped) {
        FoldControl(if (open) "Show less" else "Show all received text") { open = !open }
    }
}

/** CutPart draws the head or the tail of a cut value, and reports whether its folded layout overflows. */
@Composable
private fun CutPart(text: String, open: Boolean, onClipped: (Boolean) -> Unit) {
    Text(
        // A tab is drawn as four spaces, as in a whole value.
        text.replace("\t", "    "), fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface,
        maxLines = if (open) Int.MAX_VALUE else CUT_FOLDED_LINES, overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!open) onClipped(it.hasVisualOverflow) },
    )
}

/** CutBand is the amber band across the cell where the server cut a value, with the count of bytes left out. */
@Composable
private fun CutBand(bytes: Long) {
    val amber = StrazaTheme.status.expiredFg
    val edge = amber.copy(alpha = 0.55f)
    Row(
        Modifier
            .padding(vertical = 7.dp)
            // The band covers the cell's padding too: 10dp at the start, 12dp at the end.
            .layout { measurable, constraints ->
                val start = 10.dp.roundToPx()
                val extra = start + 12.dp.roundToPx()
                val placeable = measurable.measure(constraints.offset(horizontal = extra))
                layout((placeable.width - extra).coerceAtLeast(0), placeable.height) { placeable.place(-start, 0) }
            }
            .fillMaxWidth()
            .background(StrazaTheme.status.expiredBg)
            .drawBehind {
                val w = 1.dp.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                for (y in listOf(w / 2, size.height - w / 2)) {
                    drawLine(edge, Offset(0f, y), Offset(size.width, y), w, pathEffect = dash)
                }
            }
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        PathIcon(WARN_PATH, grid = 15f, stroke = 1.3f, tint = amber, size = 14.dp)
        Text(DecisionWords.notShown(bytes), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = amber)
    }
}

/** CutChip is the amber tag under the name of a value the server cut. */
@Composable
private fun CutChip() {
    val amber = StrazaTheme.status.expiredFg
    val shape = RoundedCornerShape(5.dp)
    Text(
        "CUT",
        fontSize = 9.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, color = amber,
        modifier = Modifier
            .padding(top = 5.dp)
            .background(StrazaTheme.status.expiredBg, shape)
            .border(1.dp, amber.copy(alpha = 0.5f), shape)
            .padding(horizontal = 5.dp),
    )
}

/** The plate that stands in for a value the server redacted. */
@Composable
private fun HiddenPlate() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        PathIcon(LOCK_PATH, grid = 12f, stroke = 1.3f, tint = muted, size = 12.dp)
        Text("hidden by server", fontSize = 12.sp, lineHeight = 16.sp, color = muted)
    }
}

/** The agent's stated reason under a header that says it is not verified, or a faint line when it gave none. */
@Composable
private fun AgentReason(text: String) {
    if (text.isBlank()) {
        Text("The agent gave no reason.", fontSize = 12.sp, lineHeight = 16.sp, color = StrazaTheme.faint)
        return
    }
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BlockHeader("AGENT'S REASON · NOT VERIFIED")
        Text(
            text,
            fontSize = 13.5.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val x = 1.dp.toPx()
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                }
                .padding(start = 11.dp),
        )
    }
}

/**
 * The fold for the rows a person rarely needs. [rows] are label, value and
 * whether the value is mono. Nothing is drawn when there are none.
 */
@Composable
private fun DetailsFold(id: String, rows: List<Triple<String, String, Boolean>>) {
    if (rows.isEmpty()) return
    var open by rememberSaveable(id) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 90f else 0f)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = if (open) "expanded" else "collapsed" }
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.rotate(turn)) { PathIcon(CHEVRON_RIGHT_PATH, grid = 10f, stroke = 1.6f, tint = muted, size = 10.dp) }
            Text(if (open) "Hide details" else "Policy rule, session, deployment, fingerprint", fontSize = 12.5.sp, color = muted)
        }
        if (open) KvRows(rows)
    }
}

/** KvRows draws [rows] (label, value, whether the value is mono) as one card of [KvLine] rows, or nothing when empty. */
@Composable
private fun KvRows(rows: List<Triple<String, String, Boolean>>) {
    if (rows.isEmpty()) return
    KvCard {
        rows.forEachIndexed { i, (label, value, mono) ->
            KvLine(label, first = i == 0) {
                Text(
                    value,
                    fontSize = if (mono) 12.5.sp else 13.5.sp, lineHeight = 18.sp,
                    fontFamily = if (mono) Mono else FontFamily.Default,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * The optional decider reason. The counter counts bytes, because the cap in
 * [ReasonValidation] is in bytes and a character count would be wrong for
 * non-ASCII text.
 */
@Composable
private fun ReasonField(draft: String, onDraft: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val bytes = ReasonValidation.utf8ByteLength(draft)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        OutlinedTextField(
            value = draft,
            // Input past the byte cap is refused, not truncated: a cut would
            // sign a reason that differs from what the user saw.
            onValueChange = { new ->
                if (ReasonValidation.utf8ByteLength(new) <= ReasonValidation.MAX_BYTES) onDraft(new)
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            placeholder = { Text("Add a reason (optional)", fontSize = 13.5.sp) },
            minLines = 2,
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Recorded on the request, in your name.",
                fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (bytes >= REASON_COUNTER_AT) {
                Text(
                    "$bytes/${ReasonValidation.MAX_BYTES} bytes",
                    fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.Medium,
                    color = StrazaTheme.status.expiredFg,
                )
            }
        }
    }
}

/** The draft size, in bytes, at which the counter appears. */
private const val REASON_COUNTER_AT = 400

// Small helpers

private fun label(state: ResolvedState): String = when (state) {
    ResolvedState.APPROVED -> "Approved"
    ResolvedState.DENIED -> "Denied"
    ResolvedState.EXPIRED -> "Expired"
    ResolvedState.UNKNOWN -> "Resolved"
}

/**
 * Date buckets from elapsed seconds against the device clock. Approximate, like
 * [RelativeTime]: it only labels a read-only record, so a skewed clock does not
 * affect anything actionable.
 */
private fun groupByBucket(items: List<ResolvedRequest>, nowEpochSeconds: Long): List<Pair<String, List<ResolvedRequest>>> {
    fun bucket(at: Long?): String {
        if (at == null) return "Earlier"
        val d = nowEpochSeconds - at
        return when {
            d < 86_400 -> "Today"
            d < 172_800 -> "Yesterday"
            else -> "Earlier"
        }
    }
    return items.groupBy { bucket(it.decidedAtEpochSeconds) }
        .toList()
        .sortedBy { listOf("Today", "Yesterday", "Earlier").indexOf(it.first) }
}

// Push service: the provider-choice ask and the settings screen. Push only
// speeds up the 15 s poll. Nothing on these screens can block deciding, and
// the server still denies on timeout in every state shown here.

/**
 * The first-start provider-choice ask. Nothing is preselected, and the one exit
 * is [AppActions.answerPushOptIn] with a chosen row: picking a provider grants
 * consent for that lane, "Polling only" declines.
 */
@Composable
private fun PushOptInScreen(facts: PushSettingsUi, actions: AppActions) {
    var choice by remember { mutableStateOf<PushTransportPref?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "Choose a push provider",
            fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Push tells this phone the moment a request needs your decision. " +
                "It never carries the request itself, only that one is waiting.\n\n" +
                "Pick who delivers it. You can change this any time in Settings, " +
                "under Push service; if a request times out undecided, the server " +
                "denies it either way.",
            fontSize = 13.5.sp, lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (facts.transportPickerAvailable) {
                ProviderRows(facts, selectedPref = choice, onSelect = { choice = it })
            } else {
                // iOS: Apple push is the one provider and polling the fallback.
                // AUTO stands for the platform's push, because iOS stores no
                // transport preference, only the consent the row expresses.
                TransportRow(
                    title = "Apple push",
                    subtitle = "Delivered through Apple (APNs), the only push service on iPhone.",
                    selected = choice == PushTransportPref.AUTO,
                    onClick = { choice = PushTransportPref.AUTO },
                )
                TransportRow(
                    title = "Polling only",
                    subtitle = POLL_ONLY_SUBTITLE,
                    selected = choice == PushTransportPref.POLL_ONLY,
                    onClick = { choice = PushTransportPref.POLL_ONLY },
                )
            }
        }
        if (choice == PushTransportPref.UNIFIEDPUSH && facts.distributors.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            DistributorSuggestion(actions)
        }
        Spacer(Modifier.height(26.dp))
        PrimaryButton(
            "Continue",
            enabled = choice != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = { choice?.let(actions::answerPushOptIn) },
        )
    }
}

@Composable
private fun NotificationSettingsScreen(
    settings: PushSettingsUi,
    state: UiState.Approvals,
    actions: AppActions,
    versionLabel: String = "",
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
            TextButton(onClick = actions::closeNotificationSettings) { Text("←  Back") }
        }

        Column(
            modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Push service",
                fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            val pushOn = settings.consent == PushConsent.GRANTED
            PushMasterSwitch(pushOn, onToggle = actions::setPushEnabled)

            if (pushOn && settings.transportPickerAvailable) TransportPicker(settings, actions)

            PushStatusCard(PushCard.of(settings, state.nowEpochSeconds), actions)

            VersionFooter(versionLabel)
        }
    }
}

/**
 * The push master switch. It is the persisted opt-in, not a mute: off tears the
 * server route down, on registers it again and may raise the OS permission ask
 * on Android 13+.
 */
@Composable
private fun PushMasterSwitch(checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Push notifications",
            Modifier.weight(1f),
            fontSize = 14.5.sp, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

/** The polling row's subtitle, shared by the first-start ask and the settings screen. */
private const val POLL_ONLY_SUBTITLE = "No push. Checks only while the app is open."

/**
 * The provider rows, shared by the first-start ask (local selection, committed
 * by Continue) and the Push service picker (applied immediately).
 */
@Composable
private fun ProviderRows(
    settings: PushSettingsUi,
    selectedPref: PushTransportPref?,
    onSelect: (PushTransportPref) -> Unit,
) {
    TransportRow(
        title = "Automatic",
        subtitle = autoSubtitle(settings),
        selected = selectedPref == PushTransportPref.AUTO,
        onClick = { onSelect(PushTransportPref.AUTO) },
    )
    if (settings.fcmInBuild) {
        TransportRow(
            title = "Google push",
            // An unavailable lane stays visible, greyed and unselectable,
            // and its subtitle carries the reason.
            subtitle = when (settings.fcm) {
                FcmStatus.READY -> "Through Google Play services."
                FcmStatus.NO_PLAY_SERVICES -> "Google Play services is missing on this phone."
                FcmStatus.NO_FIREBASE_CONFIG -> "This build has no Firebase setup."
                // Not reachable: the row is hidden on a build without FCM.
                FcmStatus.NOT_IN_BUILD -> null
            },
            selected = selectedPref == PushTransportPref.FCM,
            enabled = settings.fcmAvailable,
            onClick = { onSelect(PushTransportPref.FCM) },
        )
    }
    TransportRow(
        title = "UnifiedPush",
        subtitle = if (settings.distributors.isEmpty()) {
            "Through an app such as ntfy. None installed."
        } else {
            "Through your distributor app."
        },
        selected = selectedPref == PushTransportPref.UNIFIEDPUSH,
        onClick = { onSelect(PushTransportPref.UNIFIEDPUSH) },
    )
    TransportRow(
        title = "Polling only",
        subtitle = POLL_ONLY_SUBTITLE,
        selected = selectedPref == PushTransportPref.POLL_ONLY,
        onClick = { onSelect(PushTransportPref.POLL_ONLY) },
    )
}

/**
 * The Android provider picker plus the distributor chooser. iOS passes
 * `transportPickerAvailable = false` and shows the switch and status only.
 */
@Composable
private fun TransportPicker(settings: PushSettingsUi, actions: AppActions) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "DELIVERED BY",
                fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ProviderRows(
                settings,
                selectedPref = settings.pref,
                onSelect = { actions.setPushTransport(it) },
            )
        }

        val wantsUnifiedPush = settings.pref == PushTransportPref.UNIFIEDPUSH ||
            (settings.pref == PushTransportPref.AUTO && settings.effective == PushTransport.UNIFIEDPUSH)

        // `!fcmAvailable`, not `!fcmInBuild`: a play build whose FCM lane cannot
        // run (no Firebase configuration, no Play services) is as unreachable
        // as a foss build with no distributor, and gets the same suggestion.
        if (settings.distributors.isEmpty() &&
            (settings.pref == PushTransportPref.UNIFIEDPUSH || !settings.fcmAvailable)
        ) {
            DistributorSuggestion(actions)
        }

        if (wantsUnifiedPush && settings.distributors.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "DISTRIBUTOR",
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                settings.distributors.forEach { d ->
                    TransportRow(
                        title = d.label,
                        subtitle = null,
                        selected = d.id == settings.chosenDistributorId,
                        onClick = { actions.setPushDistributor(d.id) },
                    )
                }
            }
        }
    }
}

private fun autoSubtitle(settings: PushSettingsUi): String = when {
    // fcmAvailable implies "in the build" (FcmStatus.usable), so a play build
    // with no Firebase configuration falls through and does not promise
    // Google push.
    settings.fcmAvailable -> "Google push on this phone."
    settings.distributors.isNotEmpty() -> "UnifiedPush through your distributor app."
    else -> "Polling, since no push app is installed."
}

/** A radio-style option row. An amber border marks the selection. */
@Composable
private fun TransportRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (selected) accent else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(12.dp),
            )
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            title,
            fontSize = 14.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                fontSize = 13.sp, lineHeight = 17.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Shown when UnifiedPush is wanted and no distributor is installed: a link to ntfy. */
@Composable
private fun DistributorSuggestion(actions: AppActions) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "UnifiedPush needs a distributor app to deliver the push. ntfy is the usual " +
                    "choice: install it, and this screen will pick it up.",
                fontSize = 13.sp, lineHeight = 17.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            GhostButton("Get ntfy", modifier = Modifier.fillMaxWidth(), onClick = actions::getDistributorApp)
        }
    }
}

/** PushStatusCard draws [card] as one card of rows, the Deployments row and the footer line. */
@Composable
private fun PushStatusCard(card: PushCard, actions: AppActions) {
    KvCard {
        card.rows.forEachIndexed { i, row ->
            KvLine(row.label, first = i == 0) {
                val color = toneColor(row.tone)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (i == 0 && row.tone != PushCard.Tone.PLAIN) Box(Modifier.size(7.dp).background(color, CircleShape))
                    Text(row.value, fontSize = 13.5.sp, lineHeight = 18.sp, color = color)
                }
            }
        }
        card.deployments?.let { DeploymentsLine(it, actions) }
        card.footer?.let {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Text(
                it, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * DeploymentsLine shows the paired count and, in amber, how many could not be
 * reached. Only then does a tap list those, each with an Open that switches to
 * it, except the open one, which reads "open now".
 */
@Composable
private fun DeploymentsLine(d: PushCard.Deployments, actions: AppActions) {
    var open by remember { mutableStateOf(false) }
    val missed = d.notReached
    val amber = StrazaTheme.status.expiredFg
    val line = MaterialTheme.colorScheme.outline
    KvLine(
        "Deployments",
        modifier = if (missed.isEmpty()) Modifier else Modifier
            .clickable(role = Role.Button) { open = !open }
            .semantics { stateDescription = if (open) "expanded" else "collapsed" },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append("${d.paired} paired")
                    if (missed.isNotEmpty()) withStyle(SpanStyle(color = amber)) { append(" · ${missed.size} not reached") }
                },
                Modifier.weight(1f),
                fontSize = 13.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface,
            )
            if (missed.isNotEmpty()) {
                Box(Modifier.rotate(if (open) 90f else 0f)) {
                    PathIcon(CHEVRON_RIGHT_PATH, grid = 10f, stroke = 1.6f, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 10.dp)
                }
            }
        }
    }
    if (!open || missed.isEmpty()) return
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        missed.forEach { item ->
            val deployment = item.deployment
            HorizontalDivider(color = line)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 22.dp, end = 4.dp)
                    .then(if (item.isOpen) Modifier.clearAndSetSemantics { contentDescription = "${deployment.name}, open now" } else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(Modifier.size(7.dp).background(amber, CircleShape))
                Text(
                    deployment.name, Modifier.weight(1f),
                    fontSize = 13.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface,
                )
                if (item.isOpen) {
                    Text("open now", Modifier.padding(horizontal = 8.dp), fontSize = 12.5.sp, color = StrazaTheme.faint)
                } else {
                    TextButton(
                        onClick = { actions.switchDeployment(deployment.projectId) },
                        modifier = Modifier.semantics { contentDescription = "Open ${deployment.name}" },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("Open", fontSize = 12.5.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }
        HorizontalDivider(color = line)
        Text(
            "The app could not contact these servers.",
            Modifier.padding(start = 22.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            fontSize = 12.sp, lineHeight = 16.sp, color = StrazaTheme.faint,
        )
    }
}

@Composable
private fun toneColor(tone: PushCard.Tone): Color = when (tone) {
    PushCard.Tone.PLAIN -> MaterialTheme.colorScheme.onSurface
    PushCard.Tone.GOOD -> StrazaTheme.status.approvedFg
    PushCard.Tone.WARN -> StrazaTheme.status.expiredFg
    PushCard.Tone.BAD -> StrazaTheme.status.deniedFg
}
