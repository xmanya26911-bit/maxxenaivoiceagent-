package com.example.core.permissions

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.services.MaxxenAccessibilityService
import com.example.services.MaxxenNotificationListenerService

data class PermissionSnapshot(
    val recordAudioGranted: Boolean,
    val cameraGranted: Boolean,
    val notificationsGranted: Boolean,
    val contactsGranted: Boolean,
    val callPhoneGranted: Boolean,
    val bluetoothGranted: Boolean,
    val isDefaultAssistant: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationListenerEnabled: Boolean,
    val dndPolicyGranted: Boolean,
    val writeSettingsGranted: Boolean,
    val screenCaptureConsentReady: Boolean,
) {
    val allStates: List<Boolean>
        get() = listOf(
            recordAudioGranted,
            cameraGranted,
            notificationsGranted,
            contactsGranted,
            callPhoneGranted,
            bluetoothGranted,
            isDefaultAssistant,
            batteryOptimizationIgnored,
            accessibilityEnabled,
            notificationListenerEnabled,
            dndPolicyGranted,
            writeSettingsGranted,
            screenCaptureConsentReady,
        )

    val grantedCount: Int get() = allStates.count { it }
    val totalCount: Int get() = allStates.size
}

class PermissionStatusManager(private val context: Context) {

    fun snapshot(screenCaptureReady: Boolean = false): PermissionSnapshot {
        return PermissionSnapshot(
            recordAudioGranted = hasPermission(Manifest.permission.RECORD_AUDIO),
            cameraGranted = hasPermission(Manifest.permission.CAMERA),
            notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                true
            },
            contactsGranted = hasPermission(Manifest.permission.READ_CONTACTS),
            callPhoneGranted = hasPermission(Manifest.permission.CALL_PHONE),
            bluetoothGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                true
            },
            isDefaultAssistant = isDefaultDigitalAssistant(),
            batteryOptimizationIgnored = isBatteryOptimizationIgnored(),
            accessibilityEnabled = isAccessibilityServiceEnabled(),
            notificationListenerEnabled = isNotificationListenerEnabled(),
            dndPolicyGranted = isNotificationPolicyAccessGranted(),
            writeSettingsGranted = Settings.System.canWrite(context),
            screenCaptureConsentReady = screenCaptureReady,
        )
    }

    fun missingRuntimePermissions(): Array<String> {
        val required = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            required.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            required.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        return required.filterNot { hasPermission(it) }.toTypedArray()
    }

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun isDefaultDigitalAssistant(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                    return true
                }
            }
        }
        val activeAssistant = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
        }.getOrNull().orEmpty()
        val activeVoiceService = runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_interaction_service")
        }.getOrNull().orEmpty()
        return activeAssistant.contains(context.packageName, ignoreCase = true) ||
            activeVoiceService.contains(context.packageName, ignoreCase = true)
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        if (MaxxenAccessibilityService.isConnected.value) return true
        val expected = ComponentName(context, MaxxenAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun isNotificationListenerEnabled(): Boolean {
        if (MaxxenNotificationListenerService.isConnected.value) return true
        val expected = ComponentName(context, MaxxenNotificationListenerService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun createSetDefaultAssistantIntent(): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            ) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return null
    }

    fun openVoiceAssistantSettingsIntent(): Intent {
        return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openAppDetailsIntent(): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openAccessibilitySettingsIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openNotificationListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isNotificationPolicyAccessGranted(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)
    }

    fun openNotificationPolicySettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openWriteSettingsIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_WRITE_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
