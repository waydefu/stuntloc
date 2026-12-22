package dev.stuntloc.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.SettingsWrite
import dev.stuntloc.data.WritePhase
import dev.stuntloc.data.isObsoleteWrite
import dev.stuntloc.geo.EDGE_MARGIN_METRES
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.MAX_RADIUS_METRES
import dev.stuntloc.geo.Scenario
import dev.stuntloc.geo.ScenarioKind
import dev.stuntloc.geo.distanceMetres
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.inkFieldColors
import dev.stuntloc.ui.components.neonFill
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.statusText
import java.util.Locale



/** The radius field: its text, the radius it means, and what became of saving it. */
@Stable
internal class FenceForm(
    val text: String,
    /** The typed radius, or null while it cannot be used. */
    val radius: Double?,
    /** [radius], or the last one that could be used: for what does not depend on it, and for the picture on the map. */
    val usableRadius: Double,
    val pending: Boolean,
    val failed: Boolean,
    val onText: (String) -> Unit,
)

@Composable
internal fun rememberFenceForm(savedRadius: Double, write: SettingsWrite?, sessionId: String, onRadiusChange: (Double) -> String): FenceForm {
    var input by rememberSaveable(stateSaver = ScenarioRadiusInputStateSaver) {
        mutableStateOf(ScenarioRadiusInputState(radiusText = trim(savedRadius), lastObservedSettingsRadius = savedRadius))
    }
    var pendingToken by rememberSaveable { mutableStateOf<String?>(null) }
    val failed = write?.phase == WritePhase.Failed
    LaunchedEffect(savedRadius, write, sessionId, pendingToken) {
        val token = pendingToken
        if (token == null) {
            // Preserve a failed or interrupted draft instead of washing out the typed text.
            if (!failed) input = reconcileRadiusFromSettings(input, savedRadius)
        } else if (isObsoleteWrite(token, sessionId, write) || (write?.token == token && write.phase == WritePhase.Failed)) {
            input = clearPendingOnWriteError(input).copy(lastObservedSettingsRadius = savedRadius)
            pendingToken = null
        } else if (write?.token == token && write.phase == WritePhase.Saved) {
            input = reconcileRadiusFromSettings(input, savedRadius)
            if (input.pendingSubmittedRadius == null) pendingToken = null
        }
    }
    val typed = input.radiusText.toDoubleOrNull()?.takeIf(::isValidScenarioRadius)
    return FenceForm(
        text = input.radiusText,
        radius = typed,
        usableRadius = typed ?: savedRadius.takeIf(::isValidScenarioRadius) ?: (EDGE_MARGIN_METRES + 49.0),
        pending = write?.phase == WritePhase.Pending,
        failed = failed,
        onText = { text ->
            val (nextState, validRadius) = input.onUserInput(text)
            input = nextState
            val retry = text.toDoubleOrNull()?.takeIf(::isValidScenarioRadius)
                ?.takeIf { failed || write?.phase == WritePhase.Pending }
            val submitted = validRadius ?: retry
            if (submitted != null) {
                input = input.copy(pendingSubmittedRadius = submitted)
                pendingToken = onRadiusChange(submitted)
            }
        },
    )
}

/**
 * 圍欄測試: a geofence around the crosshair and four test points: centre, just inside, just outside, far away.
 *
 * This is what makes the tool a test fixture rather than a fake-GPS app: each card states what the system under test
 * SHOULD do with that point, so a wrong answer is obvious. The points come from core's scenarios(), so they cannot drift
 * out of step with each other.
 */
@Composable
internal fun FencePanel(
    form: FenceForm,
    tests: List<Scenario>,
    centre: LatLng,
    /** The middle of the map while it is dragged. */
    live: () -> LatLng?,
    selected: ScenarioKind,
    onRadius: (String) -> Unit,
    onSelect: (ScenarioKind) -> Unit,
) {
    val ink = LocalInk.current
    val radiusError = radiusErrorRes(form.text)?.let { stringResource(it) }
    OutlinedTextField(
        value = form.text,
        onValueChange = onRadius,
        singleLine = true,
        isError = form.radius == null,
        label = { Text(stringResource(R.string.scenario_radius), style = UnitStyle) },
        textStyle = ReadoutStyle,
        colors = inkFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scenario_radius_field")
            // TalkBack reads the field as invalid with the reason, not just a red outline.
            .semantics { if (radiusError != null) error(radiusError) },
    )
    if (radiusError != null) {
        // On a low screen the line is under the edge of the sheet, and it is why 開始 is off.
        val seen = remember { BringIntoViewRequester() }
        LaunchedEffect(radiusError) { seen.bringIntoView() }
        Text(
            radiusError,
            style = UnitStyle,
            color = ink.statusText(StuntColors.Failed),
            modifier = Modifier.bringIntoViewRequester(seen).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (form.pending) Text(stringResource(R.string.settings_write_pending), style = UnitStyle, color = ink.statusText(StuntColors.Pending))
    if (form.failed) {
        Text(
            stringResource(R.string.settings_issue_write_failed),
            style = MaterialTheme.typography.bodySmall,
            color = ink.statusText(StuntColors.Failed),
        )
    }
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.scenario_intro), style = MaterialTheme.typography.bodySmall, color = ink.text2)
    FenceCentre(centre, live)
    Spacer(Modifier.height(8.dp))
    FenceGrid(
        tests = tests,
        centre = centre,
        radiusValid = form.radius != null,
        isOn = { it.kind == selected },
        enabled = { form.radius != null || !it.needsRadius },
        pushCount = null,
        onTap = { onSelect(it.kind) },
    )
}

/** Read out as well as drawn: with no base map this is all there is to check before the start (issue #38). */
@Composable
private fun FenceCentre(centre: LatLng, live: () -> LatLng?) {
    Text(
        stringResource(R.string.scenario_centre_at, (live() ?: centre).format()),
        style = UnitStyle,
        color = LocalInk.current.text,
        modifier = Modifier.testTag("home_point"),
    )
}

/** The four test points, two to a row; each row shares one height. During a run the one [isOn] is being pushed. */
@Composable
internal fun FenceGrid(
    tests: List<Scenario>,
    centre: LatLng,
    radiusValid: Boolean,
    isOn: (Scenario) -> Boolean,
    enabled: (ScenarioKind) -> Boolean,
    /** Null before the start. */
    pushCount: Long?,
    onTap: (Scenario) -> Unit,
) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tests.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { test ->
                    val on = isOn(test)
                    FenceCard(
                        test = test,
                        centre = centre,
                        on = on,
                        enabled = enabled(test.kind),
                        needsRadius = !radiusValid && test.kind.needsRadius,
                        pushing = pushCount?.takeIf { on },
                        onClick = { onTap(test) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

private val ScenarioKind.needsRadius: Boolean get() = this == ScenarioKind.InsideEdge || this == ScenarioKind.OutsideEdge

/** Name, what the tested system should do with the point (it does not colour-code pass or fail: judging is that system's job), and how far out it is. */
@Composable
private fun FenceCard(
    test: Scenario,
    centre: LatLng,
    on: Boolean,
    enabled: Boolean,
    needsRadius: Boolean,
    pushing: Long?,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val (name, expect) = when (test.kind) {
        ScenarioKind.Centre -> R.string.scenario_centre to R.string.scenario_centre_expect
        ScenarioKind.InsideEdge -> R.string.scenario_inside to R.string.scenario_inside_expect
        ScenarioKind.OutsideEdge -> R.string.scenario_outside to R.string.scenario_outside_expect
        ScenarioKind.Teleport -> R.string.scenario_teleport to R.string.scenario_teleport_expect
    }
    val ink = LocalPanelInk.current
    val lit = on && !needsRadius
    val needsRadiusText = stringResource(R.string.scenario_needs_radius)
    val cardState = if (needsRadius) needsRadiusText else pushing?.let { stringResource(R.string.scenario_pushing_state, it) }
    Column(
        modifier
            .testTag("scenario_card_${test.kind.name}")
            .heightIn(min = 48.dp)
            .then(if (lit) Modifier.neonFill(StuntColors.Brand, PillShape) else Modifier.border(1.dp, if (needsRadius) ink.line else StuntColors.ControlLine, PillShape))
            .clip(PillShape)
            .then(if (lit) Modifier else Modifier.background(ink.fill))
            .semantics { if (cardState != null) stateDescription = cardState }
            .selectable(selected = on, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Dimmed, but still 4.5:1; the line that says why the card is off is not dimmed at all.
        val dim = if (needsRadius) Modifier.alpha(0.6f) else Modifier
        val main = if (lit) StuntColors.OnBrand else ink.text
        Text(stringResource(name), dim, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = main)
        Text(stringResource(expect), dim, style = UnitStyle, color = main)
        Text(
            // A boundary from the last saved radius would look valid; show why the card is off instead.
            if (needsRadius) needsRadiusText else distanceLabel(distanceMetres(centre, test.position)),
            style = UnitStyle,
            color = if (lit) StuntColors.OnBrand else ink.text2,
        )
    }
}

/**
 * Measured with the same haversine the target system would use — the number shown is what it will see. Always in
 * metres, never km: the edge points sit 1 m either side of the boundary, and a km label rounded to 10 m showed both
 * as the same "2.00 km" (issue #43). One format at every size, two decimals with thousands separators: switching
 * from 0.01 m to 0.1 m at 1 km put "99.00 m" beside "50,000.0 m" on one screen and showed 999.995 as "1000.00 m"
 * (issue #62). Two decimals keep an inside edge apart from the centre's 0.00 m for radii from about 1.005 m; a
 * radius closer than that to the 1 m margin shows both as 0.00 m (the other cards still differ).
 */
internal fun distanceLabel(metres: Double): String = String.format(Locale.ROOT, "%,.2f m", metres)

/**
 * Why the typed radius cannot be used, or null if it can. Parsed exactly as the screen parses it. An empty field
 * asks for a value instead of saying it is too small (issue #62); text that is not a number, NaN included, is "not a
 * number". A number too big for a Double ("1e400") parses to Infinity and is "too large", as it is (PR #66 review).
 */
@StringRes
internal fun radiusErrorRes(text: String): Int? {
    if (text.isBlank()) return R.string.scenario_radius_empty
    val value = text.toDoubleOrNull()?.takeIf { !it.isNaN() } ?: return R.string.scenario_radius_not_number
    return when {
        isValidScenarioRadius(value) -> null
        value > MAX_RADIUS_METRES -> R.string.scenario_radius_too_large
        else -> R.string.scenario_radius_bad
    }
}

/**
 * Whether a scenario card can be pushed. The two edge cards are derived from the radius, so they are disabled while
 * the typed radius is invalid instead of silently pushing the last saved boundary (issue #43). Nothing can be
 * pushed while an earlier run's provider cleanup is unconfirmed (issue #46).
 */
internal fun isScenarioCardEnabled(kind: ScenarioKind, radiusValid: Boolean, state: MockState): Boolean =
    state !is MockState.Starting && state !is MockState.Stopping && !state.needsCleanup &&
        (radiusValid || kind == ScenarioKind.Centre || kind == ScenarioKind.Teleport)

/** 50.0 → "50", 12.5 → "12.5": what a person would type. */
private fun trim(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()

internal fun isValidScenarioRadius(metres: Double): Boolean =
    metres.isFinite() && metres > EDGE_MARGIN_METRES && metres <= MAX_RADIUS_METRES

internal data class ScenarioRadiusInputState(
    val radiusText: String,
    val pendingSubmittedRadius: Double? = null,
    val lastObservedSettingsRadius: Double,
) {
    fun onUserInput(text: String): Pair<ScenarioRadiusInputState, Double?> {
        val valid = text.toDoubleOrNull()?.takeIf(::isValidScenarioRadius)
        if (pendingSubmittedRadius == null && valid != null && valid == lastObservedSettingsRadius) {
            return copy(
                radiusText = text,
                pendingSubmittedRadius = null,
            ) to null
        }
        return copy(
            radiusText = text,
            pendingSubmittedRadius = valid ?: pendingSubmittedRadius,
        ) to valid
    }
}

internal fun clearPendingOnWriteError(state: ScenarioRadiusInputState): ScenarioRadiusInputState =
    state.copy(pendingSubmittedRadius = null)

internal fun reconcileRadiusFromSettings(
    state: ScenarioRadiusInputState,
    settingsRadiusM: Double,
): ScenarioRadiusInputState {
    val pending = state.pendingSubmittedRadius
    if (pending != null) {
        return if (settingsRadiusM == pending) {
            state.copy(
                pendingSubmittedRadius = null,
                lastObservedSettingsRadius = settingsRadiusM,
            )
        } else {
            state.copy(lastObservedSettingsRadius = settingsRadiusM)
        }
    }
    if (settingsRadiusM != state.lastObservedSettingsRadius) {
        return state.copy(
            radiusText = trim(settingsRadiusM),
            lastObservedSettingsRadius = settingsRadiusM,
        )
    }
    return state
}

private val ScenarioRadiusInputStateSaver = listSaver<ScenarioRadiusInputState, Any>(
    save = { listOf(it.radiusText, it.pendingSubmittedRadius ?: Double.NaN, it.lastObservedSettingsRadius) },
    restore = { list ->
        val pending = (list[1] as Double).takeIf { !it.isNaN() }
        ScenarioRadiusInputState(
            radiusText = list[0] as String,
            pendingSubmittedRadius = pending,
            lastObservedSettingsRadius = list[2] as Double,
        )
    },
)
