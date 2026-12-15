package dev.stuntloc.ui

import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Issue #44: the permission gate says what is missing and offers the fix that still works. */
class PermissionHelpTest {
    @Test
    fun `nothing asked yet - the dialog`() {
        assertEquals(PermissionHelp.Ask, permissionHelp(coarseGranted = false, fineRefusal = FineRefusal.None))
        assertEquals(R.string.need_permission_action, PermissionHelp.Ask.actionRes())
    }

    @Test
    fun `approximate only - the dialog, saying precise is what is missing`() {
        val help = permissionHelp(coarseGranted = true, fineRefusal = FineRefusal.None)
        assertEquals(PermissionHelp.OnlyApproximate, help)
        assertEquals(R.string.need_permission_approximate, help.messageRes())
        assertEquals(R.string.need_permission_action, help.actionRes())
    }

    @Test
    fun `refused for good - the app settings page, approximate or not`() {
        for (coarse in listOf(false, true)) {
            val help = permissionHelp(coarseGranted = coarse, fineRefusal = FineRefusal.Blocked)
            assertEquals(PermissionHelp.Blocked, help)
            assertEquals(R.string.need_permission_blocked, help.messageRes())
            assertEquals(R.string.need_permission_settings_action, help.actionRes())
        }
    }

    @Test
    fun `a refusal after a rationale ends asking`() {
        assertEquals(FineRefusal.Blocked, after(rationaleBefore = true))
    }

    @Test
    fun `first 大概位置 or a dismissed first dialog is only suspect - the dialog still comes`() {
        val first = after()
        assertEquals(FineRefusal.Suspect, first)
        assertEquals(PermissionHelp.OnlyApproximate, permissionHelp(coarseGranted = true, fineRefusal = first))
        assertEquals(PermissionHelp.Ask, permissionHelp(coarseGranted = false, fineRefusal = first))
    }

    @Test
    fun `one too fast for a person is blocked`() {
        assertEquals(FineRefusal.Blocked, after(answeredInMs = 80))
        assertEquals(FineRefusal.Blocked, after(answeredInMs = 80, previous = FineRefusal.Likely))
    }

    @Test
    fun `the same ambiguous refusal again is only likely - Back twice looks the same (issue 58)`() {
        val second = after(previous = FineRefusal.Suspect)
        assertEquals(FineRefusal.Likely, second)
        assertEquals(FineRefusal.Likely, after(previous = second))
        for (coarse in listOf(false, true)) {
            val help = permissionHelp(coarseGranted = coarse, fineRefusal = second)
            assertEquals(PermissionHelp.ProbablyBlocked, help)
            assertEquals(R.string.need_permission_probably_blocked, help.messageRes())
            assertEquals(R.string.need_permission_settings_action, help.actionRes())
        }
        assertTrue(second.opensSettings)
    }

    @Test
    fun `blocked stays blocked through further ambiguous refusals, and only it and likely open settings`() {
        assertEquals(FineRefusal.Blocked, after(previous = FineRefusal.Blocked))
        assertEquals(listOf(false, false, true, true), FineRefusal.entries.map { it.opensSettings })
    }

    @Test
    fun `granted, or a rationale to show next time, clears it`() {
        assertEquals(FineRefusal.None, after(refused = false, previous = FineRefusal.Blocked))
        assertEquals(FineRefusal.None, after(rationaleAfter = true, previous = FineRefusal.Suspect))
    }

    private fun after(
        refused: Boolean = true,
        rationaleBefore: Boolean = false,
        rationaleAfter: Boolean = false,
        previous: FineRefusal = FineRefusal.None,
        answeredInMs: Long = 4_000,
    ) = fineRefusalAfter(refused, rationaleBefore, rationaleAfter, previous, answeredInMs)

    @Test
    fun `each gate has its own short label`() {
        assertEquals(R.string.strip_need_permission, MockState.NeedLocationPermission.gateLabelRes())
        assertEquals(R.string.strip_need_location, MockState.NeedLocationEnabled.gateLabelRes())
        assertEquals(R.string.strip_need_dev_options, MockState.NeedDevOptionsSelection.gateLabelRes())
        assertNull(MockState.Idle.gateLabelRes())
        assertNull(MockState.Failed("x").gateLabelRes())
    }
}
