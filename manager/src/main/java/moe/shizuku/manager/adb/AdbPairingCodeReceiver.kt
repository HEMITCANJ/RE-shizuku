package moe.shizuku.manager.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

class AdbPairingCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_CODE) ?: return
        if (!isPairingSessionActive(context)) return
        if (!CODE_PATTERN.matches(code)) return
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(PENDING_CODE, code)
            .putLong(PENDING_TIME, SystemClock.elapsedRealtime())
            .apply()
        context.sendBroadcast(Intent(ACTION_CODE_FOUND).setPackage(context.packageName).putExtra(EXTRA_CODE, code))
    }

    companion object {
        const val ACTION_CODE_FOUND = "moe.shizuku.manager.action.PAIRING_CODE_FOUND"
        const val ACTION_ACCESSIBILITY_CODE = "moe.shizuku.manager.action.ACCESSIBILITY_PAIRING_CODE"
        const val EXTRA_CODE = "pairing_code"
        private const val PREFERENCES = "adb_pairing_accessibility"
        private const val PENDING_CODE = "pending_code"
        private const val PENDING_TIME = "pending_time"
        private const val SESSION_ACTIVE = "session_active"
        private const val SESSION_TIME = "session_time"
        private const val PENDING_TIMEOUT_MS = 300_000L
        private val CODE_PATTERN = Regex("\\d{6}")

        fun intent(context: Context, code: String): Intent =
            Intent(ACTION_ACCESSIBILITY_CODE).setPackage(context.packageName).putExtra(EXTRA_CODE, code)

        fun takePendingCode(context: Context): String? {
            val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            if (!isPairingSessionActive(context)) return null
            val code = preferences.getString(PENDING_CODE, null)
            val timestamp = preferences.getLong(PENDING_TIME, 0L)
            preferences.edit().remove(PENDING_CODE).remove(PENDING_TIME).apply()
            if (code == null || !CODE_PATTERN.matches(code)) return null
            if (SystemClock.elapsedRealtime() - timestamp !in 0..PENDING_TIMEOUT_MS) return null
            return code
        }

        fun setPairingSessionActive(context: Context, active: Boolean) {
            val editor = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            editor.putBoolean(SESSION_ACTIVE, active)
            if (active) {
                editor.putLong(SESSION_TIME, SystemClock.elapsedRealtime())
            } else {
                editor.remove(PENDING_CODE).remove(PENDING_TIME).remove(SESSION_TIME)
            }
            editor.apply()
        }

        private fun isPairingSessionActive(context: Context): Boolean {
            val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            if (!preferences.getBoolean(SESSION_ACTIVE, false)) return false
            return SystemClock.elapsedRealtime() - preferences.getLong(SESSION_TIME, 0L) in 0..PENDING_TIMEOUT_MS
        }
    }
}
