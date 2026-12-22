package dev.stuntloc

import android.view.HapticFeedbackConstants
import dev.stuntloc.mock.MockState

/** A start or stop the user pressed on screen and whose outcome has not been felt yet. */
internal enum class Press { Start, Stop }

/** The three outcomes, as system effects that exist on API 31 and follow the phone's touch feedback setting. */
internal enum class PushFeedback(val constant: Int) {
    Started(HapticFeedbackConstants.CONFIRM),
    Stopped(HapticFeedbackConstants.GESTURE_END),
    Refused(HapticFeedbackConstants.REJECT),
}

/**
 * What to feel now that [press] has led to [state]; null while the outcome is open, or when nothing was pressed (a
 * stop from the notification or the tile, a run that breaks off later).
 *
 * A gate leaves the start open: its screen opens by itself, and the push goes on once the gate is cleared.
 */
internal fun pushFeedback(press: Press?, state: MockState): PushFeedback? = when {
    press == null -> null
    state is MockState.Failed -> PushFeedback.Refused
    press == Press.Start && state is MockState.Running -> PushFeedback.Started
    press == Press.Stop && state == MockState.Idle -> PushFeedback.Stopped
    else -> null
}
