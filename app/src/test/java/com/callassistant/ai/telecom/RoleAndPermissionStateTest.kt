package com.callassistant.ai.telecom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleAndPermissionStateTest {

    @Test
    fun `readiness state accurately distinguishes call detection ready vs full phase 1`() {
        val perms = listOf(
            PermissionStatusItem("p1", "Phone State", "", isGranted = true, isRequiredForPhase1 = true),
            PermissionStatusItem("p2", "Call Log", "", isGranted = true, isRequiredForPhase1 = true),
            PermissionStatusItem("p3", "Contacts", "", isGranted = false, isRequiredForPhase1 = false)
        )

        val screeningOnly = Phase1ReadinessState(
            isCallScreeningRoleAvailable = true,
            hasCallScreeningRole = true,
            isDialerRoleAvailable = true,
            hasDialerRole = false,
            permissions = perms,
            hasOverlayPermission = false,
            isIgnoringBatteryOptimizations = false
        )

        assertTrue(screeningOnly.isCallDetectionReady)
        assertFalse(screeningOnly.isFullPhase1Complete)
        assertEquals(listOf("p3"), screeningOnly.missingRuntimePermissions)
        assertEquals(2, screeningOnly.completedStepsCount)

        val fullReady = screeningOnly.copy(
            hasDialerRole = true,
            hasOverlayPermission = true,
            isIgnoringBatteryOptimizations = true
        )
        assertTrue(fullReady.isFullPhase1Complete)
        assertEquals(5, fullReady.completedStepsCount)
    }
}
