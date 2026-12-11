package com.example.services

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.core.security.SensitiveDataFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional user-enabled AccessibilityService for inspecting non-sensitive UI hierarchy
 * and performing explicitly requested clicks, scrolling, and ordinary text entry.
 */
class MaxxenAccessibilityService : AccessibilityService() {

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        @Volatile
        private var instance: MaxxenAccessibilityService? = null

        private val blockedPackages = setOf(
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.systemui",
            "com.android.settings.password",
        )

        private val sensitivePackageKeywords = listOf(
            "biometric", "keyguard", "wallet", "upi", "pay", "bank", "authenticator", "passkey",
        )

        fun getInstance(): MaxxenAccessibilityService? = instance
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _activePackage.value = pkg
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isConnected.value = false
    }

    fun isCurrentScreenRestricted(): Boolean {
        val pkg = (rootInActiveWindow?.packageName?.toString() ?: _activePackage.value).lowercase()
        if (pkg in blockedPackages) return true
        return sensitivePackageKeywords.any { pkg.contains(it) }
    }

    fun readVisibleUiSummary(maxElements: Int = 30): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(
            IllegalStateException("No active window accessible right now."),
        )
        if (isCurrentScreenRestricted()) {
            return Result.failure(
                SecurityException("Accessibility inspection is blocked on protected security, authentication, or payment screens."),
            )
        }
        val items = mutableListOf<String>()
        collectSafeNodes(root, items, maxElements)
        val pkg = root.packageName?.toString().orEmpty()
        return if (items.isEmpty()) {
            Result.success("Active app ($pkg) has no readable non-sensitive text elements.")
        } else {
            Result.success("Active app: $pkg\nVisible UI elements:\n" + items.joinToString("\n") { "- $it" })
        }
    }

    fun clickByText(target: String): Result<String> {
        if (target.isBlank()) return Result.failure(IllegalArgumentException("Target text is required."))
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("No active window."))
        if (isCurrentScreenRestricted()) {
            return Result.failure(SecurityException("Blocked on protected system, security, or payment screen."))
        }
        val node = findNodeByQuery(root, target) ?: return Result.failure(
            NoSuchElementException("Could not find visible UI control matching '$target'."),
        )
        if (node.isPassword) {
            return Result.failure(SecurityException("Refused interaction with password field."))
        }
        var clickableNode: AccessibilityNodeInfo? = node
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }
        val clicked = clickableNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        return if (clicked) {
            Result.success("Clicked '$target'.")
        } else {
            Result.failure(IllegalStateException("Found '$target', but it is not clickable."))
        }
    }

    fun scroll(forward: Boolean): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("No active window."))
        if (isCurrentScreenRestricted()) {
            return Result.failure(SecurityException("Scrolling blocked on protected screen."))
        }
        val scrollable = findScrollableNode(root) ?: return Result.failure(
            NoSuchElementException("No scrollable container found on current screen."),
        )
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return if (scrollable.performAction(action)) {
            Result.success(if (forward) "Scrolled down." else "Scrolled up.")
        } else {
            Result.failure(IllegalStateException("Reached scroll boundary."))
        }
    }

    fun fillTextField(target: String, textToEnter: String): Result<String> {
        if (SensitiveDataFilter.containsSensitiveCredential(textToEnter)) {
            return Result.failure(SecurityException("Refused entering credential or OTP text."))
        }
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("No active window."))
        if (isCurrentScreenRestricted()) {
            return Result.failure(SecurityException("Text entry blocked on protected screen."))
        }
        val node = findEditableNode(root, target) ?: return Result.failure(
            NoSuchElementException("No editable non-password field found matching '$target'."),
        )
        if (node.isPassword) {
            return Result.failure(SecurityException("Refused filling password input field."))
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToEnter)
        }
        return if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            Result.success("Entered text into '$target'.")
        } else {
            Result.failure(IllegalStateException("Failed to set text on '$target'."))
        }
    }

    fun triggerGlobalBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun triggerGlobalHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    private fun collectSafeNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxElements: Int,
    ) {
        if (node == null || out.size >= maxElements) return
        if (node.isPassword) return // Never inspect password fields

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val label = when {
            text.isNotEmpty() -> text
            desc.isNotEmpty() -> desc
            else -> ""
        }
        if (label.isNotEmpty() && !SensitiveDataFilter.containsSensitiveCredential(label)) {
            val tag = buildString {
                if (node.isClickable) append("[Button] ")
                else if (node.isEditable) append("[Input] ")
                append(label.take(80))
            }
            if (tag !in out) out.add(tag)
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxElements) break
            collectSafeNodes(node.getChild(i), out, maxElements)
        }
    }

    private fun findNodeByQuery(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        if (text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            findNodeByQuery(node.getChild(i), query)?.let { return it }
        }
        return null
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            findScrollableNode(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        if (node.isEditable) {
            if (query.isBlank()) return node
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val hint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                node.hintText?.toString().orEmpty()
            } else {
                ""
            }
            if (text.contains(query, true) || desc.contains(query, true) || hint.contains(query, true)) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            findEditableNode(node.getChild(i), query)?.let { return it }
        }
        return null
    }
}
