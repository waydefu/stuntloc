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
 * [fineRefused] is "the last request was refused and the system would give no rationale", which, after a request
 * has been made, is how Android says it will not ask again. Before any request it is false.
 */
fun permissionHelp(coarseGranted: Boolean, fineRefused: Boolean): PermissionHelp = when {
    fineRefused -> PermissionHelp.Blocked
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
