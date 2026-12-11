package com.example.core.automation

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import com.example.core.ai.AiToolDefinition
import com.example.core.database.MemoryRepository
import com.example.core.permissions.PermissionStatusManager
import com.example.core.security.SensitiveDataFilter
import com.example.services.MaxxenAccessibilityService
import com.example.services.MaxxenNotificationListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AndroidToolRegistry(
    private val context: Context,
    private val permissionManager: PermissionStatusManager,
    private val memoryRepository: MemoryRepository,
) {
    private var flashlightState: Boolean = false

    fun getToolDefinitions(): List<AiToolDefinition> = listOf(
        AiToolDefinition(
            name = "open_app",
            description = "Launch an installed Android application by its display name (e.g., YouTube, Chrome, WhatsApp, Settings).",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "app_name" to mapOf("type" to "string", "description" to "Name of the app to open"),
                ),
                "required" to listOf("app_name"),
            ),
        ),
        AiToolDefinition(
            name = "search_installed_apps",
            description = "Search installed applications matching a query string.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "query" to mapOf("type" to "string", "description" to "Partial app name"),
                ),
                "required" to listOf("query"),
            ),
        ),
        AiToolDefinition(
            name = "return_home",
            description = "Return to the Android home screen.",
            parametersSchemaJson = mapOf("type" to "object", "properties" to emptyMap<String, Any>()),
        ),
        AiToolDefinition(
            name = "open_android_settings",
            description = "Open an official Android settings screen: wifi, bluetooth, location, display, notifications, sound, battery, accessibility, app, or main.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "section" to mapOf("type" to "string", "description" to "Settings section name"),
                ),
                "required" to listOf("section"),
            ),
        ),
        AiToolDefinition(
            name = "get_battery_status",
            description = "Read current battery percentage and charging status.",
            parametersSchemaJson = mapOf("type" to "object", "properties" to emptyMap<String, Any>()),
        ),
        AiToolDefinition(
            name = "get_connectivity_status",
            description = "Check Wi-Fi, mobile data, internet connectivity, and Bluetooth adapter status.",
            parametersSchemaJson = mapOf("type" to "object", "properties" to emptyMap<String, Any>()),
        ),
        AiToolDefinition(
            name = "get_current_time",
            description = "Get current local time and date on the device.",
            parametersSchemaJson = mapOf("type" to "object", "properties" to emptyMap<String, Any>()),
        ),
        AiToolDefinition(
            name = "set_flashlight",
            description = "Turn the device camera flashlight on or off.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "enabled" to mapOf("type" to "boolean", "description" to "true to turn on, false to turn off"),
                ),
                "required" to listOf("enabled"),
            ),
        ),
        AiToolDefinition(
            name = "set_media_volume",
            description = "Set media volume percentage (0-100) or step 'up' / 'down'.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "level" to mapOf("type" to "integer", "description" to "Target volume percent 0..100"),
                    "direction" to mapOf("type" to "string", "description" to "Optional 'up' or 'down'"),
                ),
            ),
        ),
        AiToolDefinition(
            name = "set_screen_brightness",
            description = "Adjust screen brightness percentage (0-100) or open display settings if system write permission is not granted.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "level" to mapOf("type" to "integer", "description" to "Brightness percentage 0..100"),
                ),
                "required" to listOf("level"),
            ),
        ),
        AiToolDefinition(
            name = "control_media",
            description = "Control active media playback: play, pause, play_pause, next, previous, stop.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "action" to mapOf("type" to "string", "description" to "play, pause, play_pause, next, previous, or stop"),
                ),
                "required" to listOf("action"),
            ),
        ),
        AiToolDefinition(
            name = "search_contacts",
            description = "Search user contacts by name (requires Contacts permission and user confirmation).",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "query" to mapOf("type" to "string", "description" to "Contact name query"),
                ),
                "required" to listOf("query"),
            ),
        ),
        AiToolDefinition(
            name = "compose_message",
            description = "Prepare an SMS or WhatsApp message to a contact or phone number (requires user confirmation).",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "contact" to mapOf("type" to "string", "description" to "Recipient name or phone number"),
                    "message" to mapOf("type" to "string", "description" to "Message text body"),
                    "platform" to mapOf("type" to "string", "description" to "'sms' or 'whatsapp'"),
                ),
                "required" to listOf("contact", "message"),
            ),
        ),
        AiToolDefinition(
            name = "place_call",
            description = "Initiate a phone call to a contact or phone number (requires user confirmation).",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "contact" to mapOf("type" to "string", "description" to "Contact name or phone number"),
                ),
                "required" to listOf("contact"),
            ),
        ),
        AiToolDefinition(
            name = "read_notifications",
            description = "Read recent non-sensitive notifications when Notification Access is enabled.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "limit" to mapOf("type" to "integer", "description" to "Max notifications to read (1..10)"),
                ),
            ),
        ),
        AiToolDefinition(
            name = "get_screen_context",
            description = "Inspect what is currently visible on the user's screen using Accessibility UI summary or consented Screen Capture.",
            parametersSchemaJson = mapOf("type" to "object", "properties" to emptyMap<String, Any>()),
        ),
        AiToolDefinition(
            name = "perform_accessibility_action",
            description = "Perform a user-requested UI accessibility action: read_ui, click, scroll_down, scroll_up, fill_text, back.",
            parametersSchemaJson = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "action" to mapOf("type" to "string", "description" to "read_ui, click, scroll_down, scroll_up, fill_text, or back"),
                    "target" to mapOf("type" to "string", "description" to "Target button label or field hint"),
                    "text" to mapOf("type" to "string", "description" to "Text to enter when action is fill_text"),
                ),
                "required" to listOf("action"),
            ),
        ),
    )

    suspend fun evaluateAndExecute(
        toolName: String,
        argumentsJson: String,
        userConfirmed: Boolean,
        persistAuditLogs: Boolean,
        screenCaptureProvider: (suspend () -> Result<String>)? = null,
    ): ToolExecutionOutcome = withContext(Dispatchers.IO) {
        val level = ActionSafetyPolicy.classifyTool(toolName)
        val argsObj = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrElse { JSONObject() }
        val sanitizedArgs = SensitiveDataFilter.redact(argsObj.toString())

        // Level 3 Policy Hard Block check
        val policyViolation = ActionSafetyPolicy.isRestrictedIntent("$toolName $sanitizedArgs")
        if (level == ActionSafetyLevel.LEVEL_3_RESTRICTED || policyViolation != null) {
            val msg = policyViolation ?: "Action '$toolName' is restricted under Level 3 Security Policy."
            memoryRepository.recordAudit(
                toolName = toolName,
                rawArgs = sanitizedArgs,
                safetyLevel = ActionSafetyLevel.LEVEL_3_RESTRICTED.name,
                decisionStatus = "BLOCKED_POLICY",
                success = false,
                resultSummary = msg,
                persistLogs = persistAuditLogs,
            )
            return@withContext ToolExecutionOutcome(
                toolName = toolName,
                safetyLevel = ActionSafetyLevel.LEVEL_3_RESTRICTED,
                executed = false,
                resultMessage = msg,
            )
        }

        // Level 2 Confirmation Gate
        if (level == ActionSafetyLevel.LEVEL_2_CONFIRM && !userConfirmed) {
            val summary = describeConfirmationSummary(toolName, argsObj)
            return@withContext ToolExecutionOutcome(
                toolName = toolName,
                safetyLevel = level,
                executed = false,
                requiresConfirmation = true,
                pendingRequest = PendingConfirmationRequest(
                    id = UUID.randomUUID().toString(),
                    toolName = toolName,
                    summary = summary,
                    sanitizedArgs = sanitizedArgs,
                    argumentsJson = argumentsJson,
                ),
                resultMessage = "Confirmation required: $summary",
                spokenResponseHint = "Please confirm: $summary",
            )
        }

        val outcome = executeValidatedTool(toolName, argsObj, screenCaptureProvider)
        val decision = when {
            !outcome.executed && outcome.resultMessage.contains("permission", true) -> "PERMISSION_MISSING"
            !outcome.executed -> "FAILED"
            level == ActionSafetyLevel.LEVEL_2_CONFIRM -> "USER_CONFIRMED"
            else -> "AUTO_EXECUTED"
        }

        memoryRepository.recordAudit(
            toolName = toolName,
            rawArgs = sanitizedArgs,
            safetyLevel = level.name,
            decisionStatus = decision,
            success = outcome.executed,
            resultSummary = outcome.resultMessage,
            persistLogs = persistAuditLogs,
        )
        outcome
    }

    private fun describeConfirmationSummary(toolName: String, args: JSONObject): String {
        return when (toolName) {
            "compose_message" -> {
                val contact = args.optString("contact", "recipient")
                val platform = args.optString("platform", "sms").uppercase()
                val msg = args.optString("message", "").take(60)
                "Open $platform composer to $contact with message \"$msg\""
            }
            "place_call" -> "Place phone call to ${args.optString("contact", "recipient")}"
            "search_contacts" -> "Search contacts for '${args.optString("query", "")}'"
            "read_notifications" -> "Read your recent non-sensitive notifications"
            "get_screen_context" -> "Capture or inspect the current screen contents"
            "set_screen_brightness" -> "Adjust system screen brightness to ${args.optInt("level", 50)}%"
            "perform_accessibility_action" -> {
                val act = args.optString("action", "interact")
                val tgt = args.optString("target", "")
                "Run accessibility action '$act' ${if (tgt.isNotBlank()) "on '$tgt'" else ""}".trim()
            }
            else -> "Execute $toolName"
        }
    }

    private suspend fun executeValidatedTool(
        toolName: String,
        args: JSONObject,
        screenCaptureProvider: (suspend () -> Result<String>)?,
    ): ToolExecutionOutcome {
        return when (toolName) {
            "open_app" -> execOpenApp(args.optString("app_name", ""))
            "search_installed_apps" -> execSearchInstalledApps(args.optString("query", ""))
            "return_home" -> execReturnHome()
            "open_android_settings" -> execOpenSettings(args.optString("section", "main"))
            "get_battery_status" -> execGetBatteryStatus()
            "get_connectivity_status" -> execGetConnectivityStatus()
            "get_current_time" -> execGetCurrentTime()
            "set_flashlight" -> execSetFlashlight(args.optBoolean("enabled", !flashlightState))
            "set_media_volume" -> execSetMediaVolume(args)
            "set_screen_brightness" -> execSetBrightness(args.optInt("level", 50))
            "control_media" -> execControlMedia(args.optString("action", "play_pause"))
            "search_contacts" -> execSearchContacts(args.optString("query", ""))
            "compose_message" -> execComposeMessage(
                contact = args.optString("contact", ""),
                message = args.optString("message", ""),
                platform = args.optString("platform", "sms"),
            )
            "place_call" -> execPlaceCall(args.optString("contact", ""))
            "read_notifications" -> execReadNotifications(args.optInt("limit", 5))
            "get_screen_context" -> execGetScreenContext(screenCaptureProvider)
            "perform_accessibility_action" -> execAccessibilityAction(
                action = args.optString("action", "read_ui"),
                target = args.optString("target", ""),
                text = args.optString("text", ""),
            )
            else -> ToolExecutionOutcome(
                toolName = toolName,
                safetyLevel = ActionSafetyLevel.LEVEL_1_SAFE,
                executed = false,
                resultMessage = "Unknown tool '$toolName'.",
            )
        }
    }

    private data class InstalledApp(val label: String, val packageName: String)

    private fun queryLaunchableApps(): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isEmpty()) null else InstalledApp(label, pkg)
        }.distinctBy { it.packageName }
    }

    private suspend fun execOpenApp(appName: String): ToolExecutionOutcome {
        val query = appName.trim()
        if (query.isEmpty()) {
            return fail("open_app", "Please specify an application name.")
        }
        val apps = queryLaunchableApps()
        val exact = apps.firstOrNull { it.label.equals(query, ignoreCase = true) }
        val starts = apps.firstOrNull { it.label.startsWith(query, ignoreCase = true) }
        val contains = apps.firstOrNull { it.label.contains(query, ignoreCase = true) }
        val match = exact ?: starts ?: contains
            ?: return fail("open_app", "Could not find an installed application matching '$query'.")

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return fail("open_app", "Application '${match.label}' has no launchable entry point.")

        return runCatching {
            context.startActivity(launchIntent)
            memoryRepository.recordAppLaunch(match.packageName, match.label)
            ok("open_app", "Opening ${match.label}.")
        }.getOrElse { err ->
            fail("open_app", "Unable to launch ${match.label}: ${err.message ?: "no handler"}")
        }
    }

    private fun execSearchInstalledApps(query: String): ToolExecutionOutcome {
        val q = query.trim()
        val apps = queryLaunchableApps()
        val matches = if (q.isEmpty()) apps.take(12) else apps.filter { it.label.contains(q, true) }.take(12)
        val msg = if (matches.isEmpty()) {
            "No installed apps matched '$q'."
        } else {
            "Installed apps: " + matches.joinToString(", ") { it.label }
        }
        return ok("search_installed_apps", msg)
    }

    private fun execReturnHome(): ToolExecutionOutcome {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(homeIntent)
            ok("return_home", "Returning to home screen.")
        }.getOrElse {
            fail("return_home", "Unable to navigate to home screen.")
        }
    }

    private fun execOpenSettings(section: String): ToolExecutionOutcome {
        val action = when (section.trim().lowercase()) {
            "wifi", "wi-fi", "internet" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "notification", "notifications" -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "battery", "power" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "app", "application", "apps" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                data = Uri.fromParts("package", context.packageName, null)
            } else if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }
        return runCatching {
            context.startActivity(intent)
            ok("open_android_settings", "Opened $section settings.")
        }.getOrElse {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ok("open_android_settings", "Opened Android Settings.")
            }.getOrElse { err ->
                fail("open_android_settings", "Unable to open Android Settings: ${err.message ?: "unavailable"}")
            }
        }
    }

    private fun execGetBatteryStatus(): ToolExecutionOutcome {
        val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val msg = if (pct >= 0) {
            "Your battery is currently at $pct percent${if (charging) " and charging" else ""}."
        } else {
            "Battery telemetry is unavailable on this device."
        }
        return ok("get_battery_status", msg)
    }

    private fun execGetConnectivityStatus(): ToolExecutionOutcome {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(network)
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val btAdapter = runCatching {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        }.getOrNull()
        val hasBtPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            permissionManager.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
        val btState = when {
            btAdapter == null -> "unavailable"
            !hasBtPerm -> "permission not granted"
            else -> runCatching {
                if (btAdapter.isEnabled) "enabled" else "off"
            }.getOrDefault("restricted")
        }

        val netLabel = when {
            wifi -> "connected via Wi-Fi"
            cellular -> "connected via mobile data"
            online -> "connected"
            else -> "offline"
        }
        return ok("get_connectivity_status", "Network is $netLabel. Bluetooth is $btState.")
    }

    private fun execGetCurrentTime(): ToolExecutionOutcome {
        val formatted = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", Locale.getDefault())
            .format(Date())
        return ok("get_current_time", "It is $formatted.")
    }

    private fun execSetFlashlight(enabled: Boolean): ToolExecutionOutcome {
        val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = runCatching {
            camMgr.cameraIdList.firstOrNull { id ->
                camMgr.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return fail("set_flashlight", "No camera flashlight hardware found on this device.")

        return runCatching {
            camMgr.setTorchMode(cameraId, enabled)
            flashlightState = enabled
            ok("set_flashlight", if (enabled) "Flashlight is on." else "Flashlight is off.")
        }.getOrElse {
            fail("set_flashlight", "Unable to toggle flashlight: ${it.message}")
        }
    }

    private fun execSetMediaVolume(args: JSONObject): ToolExecutionOutcome {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val currentVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val direction = args.optString("direction", "").trim().lowercase()

        val targetVol = when {
            direction == "up" -> (currentVol + (maxVol / 10).coerceAtLeast(1)).coerceAtMost(maxVol)
            direction == "down" -> (currentVol - (maxVol / 10).coerceAtLeast(1)).coerceAtLeast(0)
            direction == "mute" -> 0
            args.has("level") && !args.isNull("level") -> {
                val pct = args.optInt("level", 50).coerceIn(0, 100)
                ((pct / 100f) * maxVol).toInt().coerceIn(0, maxVol)
            }
            else -> return fail("set_media_volume", "Please specify a volume percentage (0-100) or direction ('up'/'down').")
        }

        return runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
            val pctResult = (targetVol * 100) / maxVol
            ok("set_media_volume", "Media volume set to $pctResult percent.")
        }.getOrElse { err ->
            fail("set_media_volume", "Unable to adjust media volume: ${err.message ?: "blocked"}")
        }
    }

    private fun execSetBrightness(levelPercent: Int): ToolExecutionOutcome {
        val pct = levelPercent.coerceIn(5, 100)
        if (!Settings.System.canWrite(context)) {
            runCatching { context.startActivity(permissionManager.openWriteSettingsIntent()) }
            return fail(
                "set_screen_brightness",
                "Modify System Settings permission is required for brightness control. Opened settings so you can enable it.",
                level = ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }
        return runCatching {
            val value = ((pct / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            ok("set_screen_brightness", "Screen brightness set to $pct percent.", ActionSafetyLevel.LEVEL_2_CONFIRM)
        }.getOrElse { err ->
            fail("set_screen_brightness", "Unable to update brightness: ${err.message}", ActionSafetyLevel.LEVEL_2_CONFIRM)
        }
    }

    private fun execControlMedia(action: String): ToolExecutionOutcome {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action.trim().lowercase()) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return ok("control_media", "Media command '$action' sent.")
    }

    private fun execSearchContacts(query: String): ToolExecutionOutcome {
        if (!permissionManager.hasPermission(Manifest.permission.READ_CONTACTS)) {
            return fail(
                "search_contacts",
                "Contacts permission is not granted. Enable READ_CONTACTS in Permissions Manager.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }
        val matches = lookupContacts(query)
        val msg = if (matches.isEmpty()) {
            "No contacts found matching '$query'."
        } else {
            "Matching contacts: " + matches.joinToString("; ") { "${it.first}: ${it.second}" }
        }
        return ok("search_contacts", msg, ActionSafetyLevel.LEVEL_2_CONFIRM)
    }

    private fun lookupContacts(query: String): List<Pair<String, String>> {
        val q = query.trim()
        if (q.isEmpty() || !permissionManager.hasPermission(Manifest.permission.READ_CONTACTS)) return emptyList()
        val results = mutableListOf<Pair<String, String>>()
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$q%"),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )
        cursor?.use {
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext() && results.size < 5) {
                val name = it.getString(nameIdx).orEmpty()
                val num = it.getString(numIdx).orEmpty()
                if (name.isNotBlank() && num.isNotBlank()) {
                    results.add(name to num)
                }
            }
        }
        return results
    }

    private fun resolvePhoneNumber(contactOrNumber: String): Pair<String, String?> {
        val cleaned = contactOrNumber.trim()
        val digitsOnly = cleaned.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 5 && digitsOnly.count { it.isDigit() } >= 5) {
            return cleaned to digitsOnly
        }
        val found = lookupContacts(cleaned).firstOrNull()
        return if (found != null) found.first to found.second else cleaned to null
    }

    private fun execComposeMessage(contact: String, message: String, platform: String): ToolExecutionOutcome {
        val (displayName, number) = resolvePhoneNumber(contact)
        val useWhatsapp = platform.equals("whatsapp", ignoreCase = true)

        if (useWhatsapp) {
            val encodedText = URLEncoder.encode(message, "UTF-8")
            val whatsappInstalled = runCatching {
                context.packageManager.getPackageInfo("com.whatsapp", 0)
                true
            }.getOrDefault(false)

            val intent = if (!number.isNullOrBlank()) {
                val cleanNum = number.filter { it.isDigit() }
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanNum?text=$encodedText"))
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    if (whatsappInstalled) setPackage("com.whatsapp")
                }
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            return runCatching {
                context.startActivity(intent)
                ok(
                    "compose_message",
                    "Prepared WhatsApp message for $displayName.",
                    ActionSafetyLevel.LEVEL_2_CONFIRM,
                )
            }.getOrElse {
                fail("compose_message", "No WhatsApp or compatible messaging handler found.", ActionSafetyLevel.LEVEL_2_CONFIRM)
            }
        }

        val sanitizedNumber = number?.filter { it.isDigit() || it == '+' }.orEmpty()
        val smsUri = if (sanitizedNumber.isNotBlank()) Uri.fromParts("smsto", sanitizedNumber, null) else Uri.parse("smsto:")
        val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(smsIntent)
            ok(
                "compose_message",
                "Opened SMS composer for $displayName.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }.getOrElse {
            fail("compose_message", "No SMS messaging app is available on this device.", ActionSafetyLevel.LEVEL_2_CONFIRM)
        }
    }

    private fun execPlaceCall(contact: String): ToolExecutionOutcome {
        val (displayName, number) = resolvePhoneNumber(contact)
        val sanitizedNumber = number?.filter { it.isDigit() || it == '+' }.orEmpty()
        if (sanitizedNumber.isBlank()) {
            return fail(
                "place_call",
                "Could not resolve a phone number for '$contact'. Grant Contacts permission or provide a phone number.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }
        val canDirectCall = permissionManager.hasPermission(Manifest.permission.CALL_PHONE)
        val action = if (canDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.fromParts("tel", sanitizedNumber, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ok(
                "place_call",
                if (canDirectCall) "Calling $displayName." else "Opened phone dialer for $displayName.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }.getOrElse {
            fail("place_call", "No phone dialer app is available on this device.", ActionSafetyLevel.LEVEL_2_CONFIRM)
        }
    }

    private fun execReadNotifications(limit: Int): ToolExecutionOutcome {
        if (!permissionManager.isNotificationListenerEnabled()) {
            return fail(
                "read_notifications",
                "Notification Access is not enabled. Enable MAXXENVOICE Notification Reader in Permissions Manager.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }
        val items = MaxxenNotificationListenerService.getRecentNotifications(limit.coerceIn(1, 10))
        if (items.isEmpty()) {
            return ok(
                "read_notifications",
                "There are no recent non-sensitive notifications to read.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }
        val summary = items.joinToString(". ") { item ->
            "${item.appLabel}: ${item.title} — ${item.body}"
        }
        return ok("read_notifications", summary, ActionSafetyLevel.LEVEL_2_CONFIRM)
    }

    private suspend fun execGetScreenContext(
        screenCaptureProvider: (suspend () -> Result<String>)?,
    ): ToolExecutionOutcome {
        val accessibilityText = MaxxenAccessibilityService.getInstance()
            ?.readVisibleUiSummary()
            ?.getOrNull()

        val capturedImage = screenCaptureProvider?.invoke()?.getOrNull()
        return when {
            capturedImage != null -> ToolExecutionOutcome(
                toolName = "get_screen_context",
                safetyLevel = ActionSafetyLevel.LEVEL_2_CONFIRM,
                executed = true,
                resultMessage = accessibilityText ?: "Captured current screen image for multimodal analysis.",
                spokenResponseHint = "Analyzing your screen now.",
                capturedImageBase64 = capturedImage,
            )
            accessibilityText != null -> ok(
                "get_screen_context",
                accessibilityText,
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
            else -> fail(
                "get_screen_context",
                "Enable Accessibility Service or grant Screen Capture consent to understand what is on screen.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )
        }
    }

    private fun execAccessibilityAction(
        action: String,
        target: String,
        text: String,
    ): ToolExecutionOutcome {
        val service = MaxxenAccessibilityService.getInstance()
            ?: return fail(
                "perform_accessibility_action",
                "MAXXENVOICE Accessibility Service is not enabled. Enable it in Permissions Manager.",
                ActionSafetyLevel.LEVEL_2_CONFIRM,
            )

        val result = when (action.lowercase()) {
            "click" -> service.clickByText(target)
            "scroll_down" -> service.scroll(forward = true)
            "scroll_up" -> service.scroll(forward = false)
            "fill_text" -> service.fillTextField(target, text)
            "back" -> if (service.triggerGlobalBack()) Result.success("Navigated back.") else Result.failure(IllegalStateException("Back failed."))
            else -> service.readVisibleUiSummary()
        }

        return result.fold(
            onSuccess = { ok("perform_accessibility_action", it, ActionSafetyLevel.LEVEL_2_CONFIRM) },
            onFailure = { fail("perform_accessibility_action", it.message ?: "Accessibility action failed.", ActionSafetyLevel.LEVEL_2_CONFIRM) },
        )
    }

    private fun ok(
        tool: String,
        msg: String,
        level: ActionSafetyLevel = ActionSafetyLevel.LEVEL_1_SAFE,
    ) = ToolExecutionOutcome(
        toolName = tool,
        safetyLevel = level,
        executed = true,
        resultMessage = msg,
    )

    private fun fail(
        tool: String,
        msg: String,
        level: ActionSafetyLevel = ActionSafetyLevel.LEVEL_1_SAFE,
    ) = ToolExecutionOutcome(
        toolName = tool,
        safetyLevel = level,
        executed = false,
        resultMessage = msg,
    )
}
