package dev.stuntloc.ui

import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Issue #44: the permission gate says what is missing and offers the fix that still works. */
class PermissionHelpTest {
    @Test
    fun `nothing asked yet - the dialog`() {
        assertEquals(PermissionHelp.Ask, permissionHelp(coarseGranted = false, fineRefused = false))
        assertEquals(R.string.need_permission_action, PermissionHelp.Ask.actionRes())
    }

    @Test
    fun `approximate only - the dialog, saying precise is what is missing`() {
        val help = permissionHelp(coarseGranted = true, fineRefused = false)
        assertEquals(PermissionHelp.OnlyApproximate, help)
        assertEquals(R.string.need_permission_approximate, help.messageRes())
        assertEquals(R.string.need_permission_action, help.actionRes())
    }

    @Test
    fun `refused for good - the app settings page, approximate or not`() {
        for (coarse in listOf(false, true)) {
            val help = permissionHelp(coarseGranted = coarse, fineRefused = true)
            assertEquals(PermissionHelp.Blocked, help)
            assertEquals(R.string.need_permission_blocked, help.messageRes())
            assertEquals(R.string.need_permission_settings_action, help.actionRes())
        }
    }

    @Test
    fun `each gate has its own short label`() {
        assertEquals(R.string.strip_need_permission, MockState.NeedLocationPermission.gateLabelRes())
        assertEquals(R.string.strip_need_location, MockState.NeedLocationEnabled.gateLabelRes())
        assertEquals(R.string.strip_need_dev_options, MockState.NeedDevOptionsSelection.gateLabelRes())
        assertNull(MockState.Idle.gateLabelRes())
        assertNull(MockState.Failed("x").gateLabelRes())
    }
}
