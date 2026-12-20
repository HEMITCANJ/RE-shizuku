package moe.shizuku.manager.adb

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.regex.Pattern

/** Reads the six-digit code shown by the system wireless debugging pairing dialog. */
class PairingCodeAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName != SETTINGS_PACKAGE && !packageName.endsWith(".settings")) return

        val text = buildString {
            event.text.forEach { append(it).append(' ') }
            windows.forEach { window ->
                try {
                    val candidate = window.root
                    if (candidate?.packageName?.toString() == packageName) {
                        appendNodeText(candidate, this)
                    } else {
                        candidate?.recycle()
                    }
                } finally {
                    window.recycle()
                }
            }
        }
        if (!PAIRING_CONTEXT.matcher(text).find()) return
        val code = CODE_PATTERN.matcher(text).let { if (it.find()) it.group() else null } ?: return
        sendBroadcast(AdbPairingCodeReceiver.intent(this, code))
    }

    private fun appendNodeText(node: AccessibilityNodeInfo?, out: StringBuilder) {
        if (node == null) return
        try {
            node.text?.let { out.append(it).append(' ') }
            node.contentDescription?.let { out.append(it).append(' ') }
            for (index in 0 until node.childCount) {
                appendNodeText(node.getChild(index), out)
            }
        } finally {
            node.recycle()
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val SETTINGS_PACKAGE = "com.android.settings"
        private val PAIRING_CONTEXT = Pattern.compile(
            "(?i)(pair(?:ing)?|paring|emparej|assoc|koppel|koppl|parow|сопряж|اقتران|配对|配對|ペア|페어)"
        )
        private val CODE_PATTERN = Pattern.compile("(?<!\\d)\\d{6}(?!\\d)")
    }
}
