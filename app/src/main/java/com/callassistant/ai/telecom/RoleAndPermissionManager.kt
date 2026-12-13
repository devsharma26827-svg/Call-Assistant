package com.callassistant.ai.telecom

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat

data class PermissionStatusItem(
    val permission: String,
    val label: String,
    val description: String,
    val isGranted: Boolean,
    val isRequiredForPhase1: Boolean
)

data class Phase1ReadinessState(
    val isCallScreeningRoleAvailable: Boolean,
    val hasCallScreeningRole: Boolean,
    val isDialerRoleAvailable: Boolean,
    val hasDialerRole: Boolean,
    val permissions: List<PermissionStatusItem>,
    val hasOverlayPermission: Boolean,
    val isIgnoringBatteryOptimizations: Boolean
) {
    val phase1PermissionsGranted: Boolean
        get() = permissions.filter { it.isRequiredForPhase1 }.all { it.isGranted }

    val missingRuntimePermissions: List<String>
        get() = permissions.filter { !it.isGranted }.map { it.permission }

    val isCallDetectionReady: Boolean
        get() = hasCallScreeningRole && phase1PermissionsGranted

    val isFullPhase1Complete: Boolean
        get() = hasCallScreeningRole &&
            hasDialerRole &&
            phase1PermissionsGranted

    val completedStepsCount: Int
        get() = listOf(
            hasCallScreeningRole,
            hasDialerRole,
            phase1PermissionsGranted,
            hasOverlayPermission,
            isIgnoringBatteryOptimizations
        ).count { it }

    val totalStepsCount: Int = 5
}

object RoleAndPermissionManager {

    private const val TAG = "CallAssistantRoles"

    data class PermissionSpec(
        val permission: String,
        val label: String,
        val description: String,
        val isRequiredForPhase1: Boolean,
        val minApi: Int = Build.VERSION_CODES.BASE
    )

    val monitoredPermissions: List<PermissionSpec> = listOf(
        PermissionSpec(
            permission = Manifest.permission.READ_PHONE_STATE,
            label = "Phone State",
            description = "Detect incoming & ongoing call state transitions",
            isRequiredForPhase1 = true
        ),
        PermissionSpec(
            permission = Manifest.permission.READ_CALL_LOG,
            label = "Call Log",
            description = "Read incoming caller phone number cleanly in CallScreeningService",
            isRequiredForPhase1 = true
        ),
        PermissionSpec(
            permission = Manifest.permission.READ_CONTACTS,
            label = "Contacts",
            description = "Load phone & Google contacts and resolve caller names",
            isRequiredForPhase1 = true
        ),
        PermissionSpec(
            permission = Manifest.permission.WRITE_CONTACTS,
            label = "Edit Contacts",
            description = "Create, rename, and update contact photos directly",
            isRequiredForPhase1 = false
        ),
        PermissionSpec(
            permission = Manifest.permission.CALL_PHONE,
            label = "Make Calls",
            description = "Required for Default Dialer (ROLE_DIALER) capability",
            isRequiredForPhase1 = true
        ),
        PermissionSpec(
            permission = Manifest.permission.ANSWER_PHONE_CALLS,
            label = "Answer Calls",
            description = "Required for 7-second auto-pickup & dialer controls",
            isRequiredForPhase1 = true
        ),
        PermissionSpec(
            permission = Manifest.permission.RECORD_AUDIO,
            label = "Microphone",
            description = "Voice capture for Phase 3–4 STT pipeline",
            isRequiredForPhase1 = false
        ),
        PermissionSpec(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            label = "Notifications",
            description = "Show call screening alerts & incoming call controls",
            isRequiredForPhase1 = false,
            minApi = Build.VERSION_CODES.TIRAMISU
        )
    )

    fun evaluateReadiness(context: Context): Phase1ReadinessState {
        val roleManager = context.getSystemService(RoleManager::class.java)
        val powerManager = context.getSystemService(PowerManager::class.java)

        val screeningAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        val screeningHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        val dialerAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true
        val dialerHeld = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true

        val permissionStatuses = monitoredPermissions
            .filter { Build.VERSION.SDK_INT >= it.minApi }
            .map { spec ->
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    spec.permission
                ) == PackageManager.PERMISSION_GRANTED
                PermissionStatusItem(
                    permission = spec.permission,
                    label = spec.label,
                    description = spec.description,
                    isGranted = granted,
                    isRequiredForPhase1 = spec.isRequiredForPhase1
                )
            }

        val overlayGranted = Settings.canDrawOverlays(context)
        val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        val state = Phase1ReadinessState(
            isCallScreeningRoleAvailable = screeningAvailable,
            hasCallScreeningRole = screeningHeld,
            isDialerRoleAvailable = dialerAvailable,
            hasDialerRole = dialerHeld,
            permissions = permissionStatuses,
            hasOverlayPermission = overlayGranted,
            isIgnoringBatteryOptimizations = ignoringBattery
        )

        Log.i(
            TAG,
            "Readiness evaluated: screeningRole=$screeningHeld (avail=$screeningAvailable), " +
                "dialerRole=$dialerHeld (avail=$dialerAvailable), " +
                "phase1Perms=${state.phase1PermissionsGranted}, overlay=$overlayGranted, " +
                "batteryExempt=$ignoringBattery"
        )

        return state
    }

    fun createRoleRequestIntent(context: Context, roleName: String): Intent? {
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roleManager.isRoleAvailable(roleName)) {
            Log.w(TAG, "Role $roleName is not available on this device.")
            return null
        }
        if (roleManager.isRoleHeld(roleName)) {
            Log.i(TAG, "Role $roleName is already held.")
            return null
        }
        return roleManager.createRequestRoleIntent(roleName)
    }

    fun createOverlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun createBatteryOptimizationIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
    }
}
