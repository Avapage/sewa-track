package com.avapage.sewatrack

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Free WhatsApp automation without any paid API.
 *
 * When a reminder fires and the owner enabled auto-send, SewaTrack opens
 * WhatsApp with the reminder text prefilled (wa.me link). This service then
 * taps WhatsApp's own send button once, and goes back. It only acts inside
 * a short window after SewaTrack itself opened the chat, never on chats the
 * user opens manually.
 */
class WaAutoSendService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        if (!WaAutoSend.isPending()) return
        val root = rootInActiveWindow ?: return
        val send = findSendButton(root) ?: return
        if (send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            WaAutoSend.clear()
            Handler(Looper.getMainLooper()).postDelayed({
                performGlobalAction(GLOBAL_ACTION_BACK)
            }, 1500)
        }
    }

    private fun findSendButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val viewId = node.viewIdResourceName ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        if (node.isClickable && (viewId.endsWith("/send") || desc == "Send" || desc == "Kirim")) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSendButton(child)
            if (found != null) return found
        }
        return null
    }

    override fun onInterrupt() {}
}

object WaAutoSend {
    @Volatile private var pendingUntilMs: Long = 0L

    /** Arm auto-send for the next 45 seconds; called right before opening WhatsApp. */
    fun arm() {
        pendingUntilMs = System.currentTimeMillis() + 45_000L
    }

    fun isPending(): Boolean = System.currentTimeMillis() < pendingUntilMs

    fun clear() {
        pendingUntilMs = 0L
    }

    fun serviceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val target = context.packageName + "/" + WaAutoSendService::class.java.name
        val targetShort = context.packageName + "/.WaAutoSendService"
        return enabled.split(':').any { it == target || it == targetShort }
    }
}
