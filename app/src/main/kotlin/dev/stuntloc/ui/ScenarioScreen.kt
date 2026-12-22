package dev.stuntloc.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.sp
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.inkFieldColors
import dev.stuntloc.ui.theme.BigNumberStyle
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PillShape
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsWrite
import dev.stuntloc.data.WritePhase
import dev.stuntloc.data.isObsoleteWrite
import dev.stuntloc.geo.EDGE_MARGIN_METRES
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.MAX_RADIUS_METRES
import dev.stuntloc.geo.Scenario
import dev.stuntloc.geo.ScenarioKind
import dev.stuntloc.geo.distanceMetres
import dev.stuntloc.geo.scenarios
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.reveal
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.statusText
import dev.stuntloc.ui.theme.UnitStyle
import java.util.Locale

/**
 * Four test points around the target: centre, just inside, just outside, far away.
 *
 * This screen is what makes the tool a test fixture rather than a fake-GPS app: each row states what the system
 * under test SHOULD do with that point, so a wrong answer is obvious. Points come from core's scenarios(), so they
 * cannot drift out of step with each other. Tapping a row while pushing switches to it.
 */
@Composable
fun ScenarioScreen(
    state: MockState,
    settings: Settings,
    onRadiusChange: (Double) -> String,
    onPush: (LatLng) -> Unit,
    modifier: Modifier = Modifier,
    radiusWrite: SettingsWrite? = null,
    writeSessionId: String = "",
) {
    var radiusInput by rememberSaveable(stateSaver = ScenarioRadiusInputStateSaver) {
        mutableStateOf(
            ScenarioRadiusInputState(
                radiusText = trim(settings.radiusM),
                pendingSubmittedRadius = null,
                lastObservedSettingsRadius = settings.radiusM,
            ),
        )
    }
    var pendingToken by rememberSaveable { mutableStateOf<String?>(null) }
    val settingsWriteError = radiusWrite?.phase == WritePhase.Failed
    LaunchedEffect(settings.radiusM, radiusWrite, writeSessionId, pendingToken) {
        val token = pendingToken
        if (token == null) {
            // Preserve a failed or interrupted draft instead of washing out the typed text.
            if (!settingsWriteError) radiusInput = reconcileRadiusFromSettings(radiusInput, settings.radiusM)
        } else if (isObsoleteWrite(token, writeSessionId, radiusWrite) ||
            (radiusWrite?.token == token && radiusWrite.phase == WritePhase.Failed)) {
            radiusInput = clearPendingOnWriteError(radiusInput).copy(lastObservedSettingsRadius = settings.radiusM)
            pendingToken = null
        } else if (radiusWrite?.token == token && radiusWrite.phase == WritePhase.Saved) {
            radiusInput = reconcileRadiusFromSettings(radiusInput, settings.radiusM)
            if (radiusInput.pendingSubmittedRadius == null) pendingToken = null
        }
    }
    val radiusText = radiusInput.radiusText
    val parsedRadius = radiusText.toDoubleOrNull()
    val radius = parsedRadius?.takeIf(::isValidScenarioRadius)
    val fallbackRadius = settings.radiusM.takeIf(::isValidScenarioRadius)
        ?: (EDGE_MARGIN_METRES + 49.0)
    // The centre and teleport points do not depend on the radius; the edge points computed from the fallback are
    // never pushed or shown while the field is invalid (isScenarioCardEnabled).
    val points = remember(settings.target, radius ?: fallbackRadius) {
        scenarios(settings.target, radius ?: fallbackRadius)
    }
    // The card being pushed right now: a scenario run whose current point is that card's.
    val running = (state as? MockState.Running)?.takeIf { it.source == MockSource.Scenario }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        EfPanel(index = "01", code = "SCENARIO // GEOFENCE", title = stringResource(R.string.scenario_title), order = 0) {
            val ink = LocalInk.current
            Text(stringResource(R.string.scenario_intro), style = MaterialTheme.typography.bodySmall, color = ink.text2)
            Spacer(Modifier.height(10.dp))
            val radiusError = radiusErrorRes(radiusText)?.let { stringResource(it) }
            OutlinedTextField(
                value = radiusText,
                onValueChange = { text ->
                    val (nextState, validRadius) = radiusInput.onUserInput(text)
                    radiusInput = nextState
                    val retry = text.toDoubleOrNull()?.takeIf(::isValidScenarioRadius)
                        ?.takeIf { settingsWriteError || radiusWrite?.phase == WritePhase.Pending }
                    val submitted = validRadius ?: retry
                    if (submitted != null) {
                        radiusInput = radiusInput.copy(pendingSubmittedRadius = submitted)
                        pendingToken = onRadiusChange(submitted)
                    }
                },
                singleLine = true,
                isError = radius == null,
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
                Text(
                    radiusError,
                    style = UnitStyle,
                    color = LocalInk.current.statusText(StuntColors.Failed),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (radiusWrite?.phase == WritePhase.Pending) {
                Text(stringResource(R.string.settings_write_pending), style = UnitStyle, color = LocalInk.current.statusText(StuntColors.Pending))
            }
            if (settingsWriteError) {
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.settings_issue_write_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalInk.current.statusText(StuntColors.Failed),
                )
            }
        }

        // 2×2 cards (§6.11.3). Each row shares one height so the grid stays even.
        points.chunked(2).forEachIndexed { row, pair ->
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { col, scenario ->
                    val n = row * 2 + col + 1
                    val needsRadius = radius == null &&
                        (scenario.kind == ScenarioKind.InsideEdge || scenario.kind == ScenarioKind.OutsideEdge)
                    ScenarioCard(
                        n = n,
                        scenario = scenario,
                        centre = settings.target,
                        pushCount = running?.takeIf { it.current == scenario.position }?.pushCount,
                        order = n,
                        onClick = { onPush(scenario.position) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        enabled = isScenarioCardEnabled(scenario.kind, radius != null, state),
                        needsRadius = needsRadius,
                    )
                }
            }
        }
    }
}

/**
 * A light card: big index, name, the expected verdict as a neutral grey tag (the card says what SHOULD happen; it
 * does not colour-code pass/fail — judging is the tested system's job), then point and distance. While this card's
 * point is the one being pushed it gets the amber end block (ref. 07) and an 8-tick arc that steps with each push.
 */
@Composable
private fun ScenarioCard(
    n: Int,
    scenario: Scenario,
    centre: LatLng,
    pushCount: Long?,
    order: Int,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean = true,
    needsRadius: Boolean = false,
) {
    val (name, expect) = when (scenario.kind) {
        ScenarioKind.Centre -> R.string.scenario_centre to R.string.scenario_centre_expect
        ScenarioKind.InsideEdge -> R.string.scenario_inside to R.string.scenario_inside_expect
        ScenarioKind.OutsideEdge -> R.string.scenario_outside to R.string.scenario_outside_expect
        ScenarioKind.Teleport -> R.string.scenario_teleport to R.string.scenario_teleport_expect
    }
    val ink = LocalPanelInk.current
    val pushingState = pushCount?.let { stringResource(R.string.scenario_pushing_state, it) }
    val needsRadiusText = stringResource(R.string.scenario_needs_radius)
    val cardState = if (needsRadius) needsRadiusText else pushingState

    Row(
        modifier
            .testTag("scenario_card_${scenario.kind.name}")
            .reveal(order)
            .clip(PanelShape)
            .background(ink.fill)
            .border(1.dp, if (needsRadius) ink.line else StuntColors.ControlLine, PanelShape)
            .then(
                if (cardState != null) {
                    Modifier.semantics { stateDescription = cardState }
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        // Dimmed, but still 4.5:1; the line that says why the card is off is not dimmed at all.
        val dim = if (needsRadius) Modifier.alpha(0.6f) else Modifier
        Column(Modifier.weight(1f).padding(12.dp)) {
            Row(dim, verticalAlignment = Alignment.Top) {
                Text(
                    "%02d".format(n),
                    style = BigNumberStyle.copy(fontSize = 28.sp, lineHeight = 30.sp),
                    color = ink.text,
                    modifier = Modifier.weight(1f),
                )
                if (pushCount != null) PushArc(pushCount, ink.text, ink.line)
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(name), dim, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = ink.text)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(expect),
                style = UnitStyle,
                color = ink.text,
                modifier = dim.background(ink.line, PillShape).padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.weight(1f).height(8.dp))
            if (needsRadius) {
                // A boundary from the last saved radius would look valid; show why the card is off instead.
                Text(needsRadiusText, style = UnitStyle, color = ink.text2)
            } else {
                Text(scenario.position.formatLat(), style = UnitStyle, color = ink.text2)
                Text(scenario.position.formatLon(), style = UnitStyle, color = ink.text2)
                Text(distanceLabel(distanceMetres(centre, scenario.position)), style = UnitStyle, color = ink.text2)
            }
        }
        if (pushCount != null) Spacer(Modifier.width(6.dp).fillMaxHeight().background(StuntColors.Content))
    }
}

/** Eight ticks on a quarter arc; this push's tick and those before it are lit. Redraws only when the count changes. */
@Composable
private fun PushArc(pushCount: Long, lit: Color, dim: Color) {
    Spacer(
        Modifier.size(22.dp).drawBehind {
            val r = size.minDimension
            val step = (pushCount % 8).toInt()
            // Centred on the bottom-right corner, sweeping from left to top.
            val c = Offset(size.width, size.height)
            for (i in 0 until 8) {
                val a = Math.toRadians(180.0 + 90.0 * i / 7)
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                drawLine(
                    if (i <= step) lit else dim,
                    Offset(c.x + dx * r * 0.6f, c.y + dy * r * 0.6f),
                    Offset(c.x + dx * r * 0.95f, c.y + dy * r * 0.95f),
                    1.5.dp.toPx(),
                )
            }
        },
    )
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
