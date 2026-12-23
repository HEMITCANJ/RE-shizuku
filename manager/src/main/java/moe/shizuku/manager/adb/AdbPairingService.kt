package moe.shizuku.manager.adb

import android.annotation.TargetApi
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.Observer
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.starter.Starter
import rikka.core.ktx.unsafeLazy
import java.net.ConnectException

@TargetApi(Build.VERSION_CODES.R)
class AdbPairingService : Service() {

    companion object {

        const val notificationChannel = "adb_pairing"

        private const val tag = "AdbPairingService"

        private const val notificationId = 1
        private const val stopRequestId = 2
        private const val retryRequestId = 3
        private const val startAction = "start"
        private const val stopAction = "stop"
        private const val digitAction = "pairing_digit"
        private const val backspaceAction = "pairing_backspace"
        private const val confirmAction = "pairing_confirm"
        private const val keypadPreferences = "adb_pairing_keypad"
        private const val portKey = "pairing_port"
        private const val digitKey = "pairing_digit_value"
        private const val codeKey = "code"

        fun startIntent(context: Context): Intent {
            return Intent(context, AdbPairingService::class.java).setAction(startAction)
        }

        private fun stopIntent(context: Context): Intent {
            return Intent(context, AdbPairingService::class.java).setAction(stopAction)
        }

        private fun keypadIntent(
            context: Context,
            action: String,
            requestId: Int,
            port: Int,
            digit: Int = -1
        ): PendingIntent {
            val intent = Intent(context, AdbPairingService::class.java)
                .setAction(action)
                .putExtra(portKey, port)
                .putExtra(digitKey, digit)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_IMMUTABLE else 0
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, requestId, intent, flags)
            } else {
                PendingIntent.getService(context, requestId, intent, flags)
            }
        }
    }

    private var adbMdns: AdbMdns? = null
    private var connectMdns: AdbMdns? = null
    private var pairingPort = -1
    private var pairingCode = ""
    private var pairingInProgress = false
    private var startingService = false
    private var pairingSucceeded = false
    private var connectAttemptStarted = false
    private var resultHandled = false
    private val startTimeoutHandler by unsafeLazy { Handler(Looper.getMainLooper()) }
    private var startTimeout: Runnable? = null
    private val pairingPreferences by unsafeLazy {
        getSharedPreferences(keypadPreferences, Context.MODE_PRIVATE)
    }

    private val observer = Observer<Int> { port ->
        Log.i(tag, "Pairing service port: $port")
        if (port <= 0) return@Observer

        pairingPort = port
        pairingCode = ""

        val notification = createInputNotification(port)

        getSystemService(NotificationManager::class.java).notify(notificationId, notification)
    }

    private var started = false

    override fun onCreate() {
        super.onCreate()

        pairingPort = pairingPreferences.getInt(portKey, -1)
        pairingCode = pairingPreferences.getString(codeKey, "").orEmpty().filter(Char::isDigit).take(6)

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                notificationChannel,
                getString(R.string.notification_channel_adb_pairing),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(null, null)
                setShowBadge(false)
                setAllowBubbles(false)
            })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = when (intent?.action) {
            startAction -> {
                onStart()
            }
            digitAction -> {
                val port = intent.getIntExtra(portKey, -1)
                val digit = intent.getIntExtra(digitKey, -1)
                if (port <= 0 || port != pairingPort || digit !in 0..9) {
                    currentNotification(startId)
                } else {
                    if (pairingCode.length < 6) pairingCode += digit
                    savePairingInput()
                    inputNotification()
                }
            }
            backspaceAction -> {
                val port = intent.getIntExtra(portKey, -1)
                if (port <= 0 || port != pairingPort) {
                    currentNotification(startId)
                } else {
                    pairingCode = pairingCode.dropLast(1)
                    savePairingInput()
                    inputNotification()
                }
            }
            confirmAction -> {
                val port = intent.getIntExtra(portKey, -1)
                if (port <= 0 || port != pairingPort) {
                    currentNotification(startId)
                } else if (pairingCode.matches(Regex("\\d{6}"))) {
                    val code = pairingCode
                    clearPairingInput()
                    onInput(code, port)
                } else {
                    inputNotification(incomplete = true)
                }
            }
            stopAction -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                clearPairingInput()
                stopSelf()
                null
            }
            else -> {
                return START_NOT_STICKY
            }
        }
        if (notification != null) {
            try {
                startForeground(notificationId, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST)
            } catch (e: Throwable) {
                Log.e(tag, "startForeground failed", e)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && e is ForegroundServiceStartNotAllowedException) {
                    getSystemService(NotificationManager::class.java).notify(notificationId, notification)
                }
            }
        }
        return if (intent?.action == startAction) START_REDELIVER_INTENT else START_NOT_STICKY
    }

    private fun startSearch() {
        if (started) return
        started = true
        adbMdns = AdbMdns(this, AdbMdns.TLS_PAIRING, observer).apply { start() }
    }

    private fun stopSearch() {
        if (!started) return
        started = false
        adbMdns?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopSearch()
        connectMdns?.stop()
        startTimeout?.let(startTimeoutHandler::removeCallbacks)
        startTimeout = null
    }

    private fun onStart(): Notification {
        pairingInProgress = false
        startingService = false
        pairingSucceeded = false
        connectAttemptStarted = false
        resultHandled = false
        startTimeout?.let(startTimeoutHandler::removeCallbacks)
        startTimeout = null
        connectMdns?.stop()
        connectMdns = null
        clearPairingInput()
        startSearch()
        return searchingNotification
    }

    private fun onInput(code: String, port: Int): Notification {
        pairingInProgress = true
        GlobalScope.launch(Dispatchers.IO) {
            val host = "127.0.0.1"

            val key = try {
                AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
            } catch (e: Throwable) {
                e.printStackTrace()
                handleResult(false, e)
                return@launch
            }

            AdbPairingClient(host, port, code, key).runCatching {
                use { it.start() }
            }.onFailure {
                handleResult(false, it)
            }.onSuccess {
                if (it) {
                    startShizukuService(key)
                } else {
                    handleResult(false, AdbException("Wireless debugging pairing did not complete."))
                }
            }
        }

        return workingNotification
    }

    private fun handleResult(success: Boolean, exception: Throwable?) {
        if (resultHandled || (success && pairingSucceeded && !connectAttemptStarted)) return
        resultHandled = true
        val startFailed = pairingSucceeded && !success
        pairingInProgress = false
        startingService = false
        connectAttemptStarted = false
        startTimeout?.let(startTimeoutHandler::removeCallbacks)
        startTimeout = null
        connectMdns?.stop()
        connectMdns = null
        stopForeground(STOP_FOREGROUND_REMOVE)

        val title: String
        val text: String?

        if (success) {
            Log.i(tag, "Pair succeed")

            title = getString(R.string.notification_adb_pairing_succeed_title)
            text = getString(R.string.notification_adb_pairing_succeed_text)

            stopSearch()
        } else {
            title = getString(
                if (startFailed) R.string.notification_adb_pairing_start_failed_title
                else R.string.notification_adb_pairing_failed_title
            )

            text = if (startFailed) {
                exception?.message?.take(240) ?: getString(R.string.notification_adb_pairing_start_failed_text)
            } else when (exception) {
                is ConnectException -> {
                    getString(R.string.cannot_connect_port)
                }
                is AdbInvalidPairingCodeException -> {
                    getString(R.string.paring_code_is_wrong)
                }
                is AdbKeyException -> {
                    getString(R.string.adb_error_key_store)
                }
                else -> {
                    exception?.let { Log.getStackTraceString(it) }
                }
            }

            if (exception != null) {
                Log.w(tag, "Pair failed", exception)
            } else {
                Log.w(tag, "Pair failed")
            }
        }

        getSystemService(NotificationManager::class.java).notify(
            notificationId,
            Notification.Builder(this, notificationChannel)
                .setColor(getColor(R.color.notification))
                .setSmallIcon(R.drawable.ic_system_icon)
                .setContentTitle(title)
                .setContentText(text)
                /*.apply {
                    if (!success) {
                        addAction(retryNotificationAction)
                    }
                }*/
                .build()
        )
        clearPairingInput()
        stopSelf()
    }

    private val stopNotificationAction by unsafeLazy {
        val pendingIntent = PendingIntent.getService(
            this,
            stopRequestId,
            stopIntent(this),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                PendingIntent.FLAG_IMMUTABLE
            else
                0
        )

        Notification.Action.Builder(
            null,
            getString(R.string.notification_adb_pairing_stop_searching),
            pendingIntent
        )
            .build()
    }

    private val retryNotificationAction by unsafeLazy {
        val pendingIntent = PendingIntent.getService(
            this,
            retryRequestId,
            startIntent(this),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                PendingIntent.FLAG_IMMUTABLE
            else
                0
        )

        Notification.Action.Builder(
            null,
            getString(R.string.notification_adb_pairing_retry),
            pendingIntent
        )
            .build()
    }

    private fun keypadPendingIntent(action: String, requestId: Int, digit: Int = -1): PendingIntent =
        keypadIntent(this, action, requestId, pairingPort, digit)

    private fun inputNotification(incomplete: Boolean = false): Notification {
        val codeView = android.widget.RemoteViews(packageName, R.layout.notification_adb_pairing_keypad)
        val display = (0 until 6).joinToString("  ") { index ->
            pairingCode.getOrNull(index)?.toString() ?: "·"
        }
        codeView.setTextViewText(R.id.pairing_code_display, display)

        val digits = intArrayOf(
            R.id.key_1, R.id.key_2, R.id.key_3,
            R.id.key_4, R.id.key_5, R.id.key_6,
            R.id.key_7, R.id.key_8, R.id.key_9,
            R.id.key_0
        )
        val values = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)
        digits.forEachIndexed { index, viewId ->
            codeView.setOnClickPendingIntent(
                viewId,
                keypadPendingIntent(digitAction, 20 + values[index], values[index])
            )
        }
        codeView.setOnClickPendingIntent(R.id.key_backspace, keypadPendingIntent(backspaceAction, 40))
        codeView.setOnClickPendingIntent(R.id.key_confirm, keypadPendingIntent(confirmAction, 41))

        return Notification.Builder(this, notificationChannel)
            .setColor(getColor(R.color.notification))
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(getString(
                if (incomplete) R.string.notification_adb_pairing_code_incomplete
                else R.string.notification_adb_pairing_service_found_title
            ))
            .setContentText(display)
            .setCustomBigContentView(codeView)
            .build()
    }

    private fun startShizukuService(key: AdbKey) {
        startingService = true
        pairingSucceeded = true
        connectAttemptStarted = false
        stopSearch()
        startTimeout = Runnable {
            if (startingService) {
                handleResult(false, AdbException(getString(R.string.notification_adb_pairing_start_timeout)))
            }
        }.also { startTimeoutHandler.postDelayed(it, 30_000L) }

        val mdns = AdbMdns(this, AdbMdns.TLS_CONNECT) { port ->
            if (port > 0 && startingService && !connectAttemptStarted) {
                connectAttemptStarted = true
                connectMdns?.stop()
                connectMdns = null
                GlobalScope.launch(Dispatchers.IO) {
                    runCatching {
                        val output = ByteArrayOutputStream()
                        AdbClient("127.0.0.1", port, key).use { client ->
                            client.connect()
                            client.shellCommand(Starter.internalCommand) { output.write(it) }
                        }
                        val message = output.toString(StandardCharsets.UTF_8.name()).trim()
                        check(message.endsWith("info: shizuku_starter exit with 0")) {
                            message.ifEmpty { "ADB shell closed before Shizuku reported a successful start." }
                        }
                    }.onSuccess {
                        handleResult(true, null)
                    }.onFailure {
                        handleResult(false, it)
                    }
                }
            }
        }
        connectMdns = mdns
        mdns.start()
    }

    private fun currentNotification(startId: Int): Notification? = when {
        pairingPort > 0 -> inputNotification()
        pairingInProgress || startingService -> workingNotification
        started -> searchingNotification
        else -> {
            stopSelf(startId)
            null
        }
    }

    private fun savePairingInput() {
        pairingPreferences.edit()
            .putInt(portKey, pairingPort)
            .putString(codeKey, pairingCode)
            .apply()
    }

    private fun clearPairingInput() {
        pairingPort = -1
        pairingCode = ""
        pairingPreferences.edit().clear().apply()
    }

    private val searchingNotification by unsafeLazy {
        Notification.Builder(this, notificationChannel)
            .setColor(getColor(R.color.notification))
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(getString(R.string.notification_adb_pairing_searching_for_service_title))
            .addAction(stopNotificationAction)
            .build()
    }

    private fun createInputNotification(port: Int): Notification {
        pairingPort = port
        pairingCode = ""
        savePairingInput()
        return inputNotification()
    }

    private val workingNotification by unsafeLazy {
        Notification.Builder(this, notificationChannel)
            .setColor(getColor(R.color.notification))
            .setContentTitle(getString(R.string.notification_adb_pairing_working_title))
            .setSmallIcon(R.drawable.ic_system_icon)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
