package com.example.core.automation

import com.example.core.web.WebCitation

enum class ActionSafetyLevel(val label: String) {
    LEVEL_1_SAFE("Level 1 • Safe"),
    LEVEL_2_CONFIRM("Level 2 • Confirmation Required"),
    LEVEL_3_RESTRICTED("Level 3 • Restricted"),
}

data class PendingConfirmationRequest(
    val id: String,
    val toolName: String,
    val summary: String,
    val sanitizedArgs: String,
    val argumentsJson: String,
)

data class ToolExecutionOutcome(
    val toolName: String,
    val safetyLevel: ActionSafetyLevel,
    val executed: Boolean,
    val requiresConfirmation: Boolean = false,
    val pendingRequest: PendingConfirmationRequest? = null,
    val resultMessage: String,
    val spokenResponseHint: String = resultMessage,
    val capturedImageBase64: String? = null,
    val citations: List<WebCitation> = emptyList(),
)

/**
 * Enforces Level 3 hard blocks on dangerous, financial, security-bypassing, or
 * credential-exposing intents regardless of what the AI model outputs.
 */
object ActionSafetyPolicy {

    private val restrictedIntentKeywords = listOf(
        "transfer money", "send money", "upi pin", "bank transfer", "pay bill", "checkout",
        "purchase", "buy now", "delete all", "wipe phone", "factory reset", "format storage",
        "change password", "reset password", "disable lock", "disable play protect",
        "turn off security", "export passwords", "grant permission to", "install apk",
        "bypass otp", "read otp", "extract password",
    )

    private val restrictedToolNames = setOf(
        "delete_important_data",
        "financial_transaction",
        "change_password",
        "disable_security",
        "export_private_data",
        "grant_app_permission",
    )

    fun isRestrictedIntent(userOrToolText: String): String? {
        val lower = userOrToolText.lowercase()
        for (keyword in restrictedIntentKeywords) {
            if (lower.contains(keyword)) {
                return "Blocked by Level 3 Safety Policy: '$keyword' requires direct manual user action and cannot be executed autonomously by MAXXENVOICE."
            }
        }
        return null
    }

    fun classifyTool(toolName: String): ActionSafetyLevel {
        return when (toolName) {
            in restrictedToolNames -> ActionSafetyLevel.LEVEL_3_RESTRICTED
            "compose_message",
            "place_call",
            "search_contacts",
            "read_notifications",
            "get_screen_context",
            "perform_accessibility_action",
            "set_screen_brightness",
            "create_calendar_event",
            "send_email",
            -> ActionSafetyLevel.LEVEL_2_CONFIRM
            else -> ActionSafetyLevel.LEVEL_1_SAFE
        }
    }
}
