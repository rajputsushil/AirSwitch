package com.airswitch.app.ai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

class AiAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val target = pendingTarget
        val dismissAlarm = pendingDismissAlarm
        if (target == null && !dismissAlarm) return

        val now = System.currentTimeMillis()
        if (now > pendingUntilMs) {
            clearPending()
            return
        }

        val root = rootInActiveWindow ?: return
        val activePackage = root.packageName?.toString()
            ?: event?.packageName?.toString()
            ?: return

        val keywords = when {
            dismissAlarm && activePackage == DESKCLOCK_PACKAGE -> DISMISS_ALARM_KEYWORDS
            target != null && activePackage == target.packageName ->
                AiHandoffManager.getKeywords(this, target)
            else -> return
        }

        if (keywords.isEmpty()) return

        val matchedNode = findMatchingClickableNode(root, keywords) ?: return
        val clicked = matchedNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clicked) {
            clearPending()
        }
    }

    override fun onInterrupt() {
        // No ongoing speech or feedback to interrupt.
    }

    private fun findMatchingClickableNode(
        node: AccessibilityNodeInfo?,
        keywords: List<String>
    ): AccessibilityNodeInfo? {
        if (node == null) return null

        val description = node.contentDescription?.toString()?.lowercase(Locale.ROOT).orEmpty()
        val text = node.text?.toString()?.lowercase(Locale.ROOT).orEmpty()

        val matches = keywords.any { keyword ->
            description.contains(keyword) || text.contains(keyword)
        }

        if (matches) {
            val clickable = findClickableSelfOrParent(node)
            if (clickable != null) return clickable
        }

        for (i in 0 until node.childCount) {
            val childMatch = findMatchingClickableNode(node.getChild(i), keywords)
            if (childMatch != null) return childMatch
        }

        return null
    }

    private fun findClickableSelfOrParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < MAX_PARENT_TRAVERSAL_DEPTH) {
            if (current.isClickable && current.isEnabled) {
                return current
            }
            current = current.parent
            depth++
        }
        return null
    }

    companion object {
        private const val DESKCLOCK_PACKAGE = "com.google.android.deskclock"
        private const val MAX_PARENT_TRAVERSAL_DEPTH = 5
        private val DISMISS_ALARM_KEYWORDS = listOf("dismiss", "stop")

        @Volatile
        var pendingTarget: AiTarget? = null

        @Volatile
        var pendingUntilMs: Long = 0L

        @Volatile
        var pendingDismissAlarm: Boolean = false

        fun armTarget(target: AiTarget, durationMs: Long = AiHandoffManager.HANDOFF_WINDOW_MS) {
            pendingDismissAlarm = false
            pendingTarget = target
            pendingUntilMs = System.currentTimeMillis() + durationMs
        }

        fun armDismissAlarm(durationMs: Long = AiHandoffManager.HANDOFF_WINDOW_MS) {
            pendingTarget = null
            pendingDismissAlarm = true
            pendingUntilMs = System.currentTimeMillis() + durationMs
        }

        fun clearPending() {
            pendingTarget = null
            pendingDismissAlarm = false
            pendingUntilMs = 0L
        }
    }
}
