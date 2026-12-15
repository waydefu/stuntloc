package dev.stuntloc.ui

import androidx.annotation.StringRes
import dev.stuntloc.R
import dev.stuntloc.mock.MockState

/**
 * What the location-permission gate has to tell the user (issue #44). Pushing needs ACCESS_FINE_LOCATION; the
 * system dialog only helps until the user has refused it for good, after which `permissions.launch()` returns at
 * once without showing anything, and the only way left is the app's own settings page.
 */
enum class PermissionHelp {
    /** The system dialog can still be shown. */
    Ask,

    /** Only approximate location is allowed: the dialog can still upgrade it to precise. */
    OnlyApproximate,

    /** The system will not show the dialog again: the fix is in the app's settings page. */
    Blocked,
}

/**
 * How FINE requests have ended. Android has no "will not ask again" signal: a refusal with no rationale after it
 * means that, but also follows a first answer of 大概位置 (FINE was never refused, so no rationale) and a first
 * dialog dismissed with Back, and in both the dialog still shows next time (PR #57 review). So such a refusal is
 * only [Suspect] unless something else says the dialog is gone.
 */
enum class FineRefusal { None, Suspect, Blocked }

/** A request that no person could have answered this fast was refused by the system without a dialog. */
internal const val INSTANT_REFUSAL_MS = 500L

internal fun fineRefusalAfter(
    refused: Boolean,
    rationaleBefore: Boolean,
    rationaleAfter: Boolean,
    previous: FineRefusal,
    answeredInMs: Long,
): FineRefusal = when {
    !refused || rationaleAfter -> FineRefusal.None
    // Rationale was due and is gone after another refusal: the classic second "deny", after which Android stops.
    rationaleBefore -> FineRefusal.Blocked
    answeredInMs in 0 until INSTANT_REFUSAL_MS -> FineRefusal.Blocked
    // The same ambiguous refusal twice in a row: the dialog is not coming back.
    previous != FineRefusal.None -> FineRefusal.Blocked
    else -> FineRefusal.Suspect
}

fun permissionHelp(coarseGranted: Boolean, fineRefusal: FineRefusal): PermissionHelp = when {
    fineRefusal == FineRefusal.Blocked -> PermissionHelp.Blocked
    coarseGranted -> PermissionHelp.OnlyApproximate
    else -> PermissionHelp.Ask
}

@StringRes
fun PermissionHelp.messageRes(): Int = when (this) {
    PermissionHelp.Ask -> R.string.need_permission
    PermissionHelp.OnlyApproximate -> R.string.need_permission_approximate
    PermissionHelp.Blocked -> R.string.need_permission_blocked
}

@StringRes
fun PermissionHelp.actionRes(): Int =
    if (this == PermissionHelp.Blocked) R.string.need_permission_settings_action else R.string.need_permission_action

/** The short status for a gate, so the strip on any page says which one blocks the push; null if [state] is none. */
@StringRes
fun MockState.gateLabelRes(): Int? = when (this) {
    MockState.NeedLocationPermission -> R.string.strip_need_permission
    MockState.NeedLocationEnabled -> R.string.strip_need_location
    MockState.NeedDevOptionsSelection -> R.string.strip_need_dev_options
    else -> null
}
