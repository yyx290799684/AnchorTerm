package com.yangyx.AnchorTerm.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yangyx.AnchorTerm.MainActivity
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.ConnectionState
import org.json.JSONArray
import org.json.JSONObject

data class DeviceNotificationItem(
    val tabId: String,
    val displayName: String,
    val hostPort: String,
    val protocol: String,
    val state: ConnectionState,
    val connectedAtMs: Long = 0L
)

/**
 * Pure JVM state machine preventing the Android 8–16 crash where calling stopService()
 * immediately after startForegroundService() — before onStartCommand() calls startForeground() —
 * throws ForegroundServiceDidNotStartInTimeException (e.g., instant ECONNREFUSED on 127.0.0.1:22).
 */
internal class ForegroundServiceHandshake {
    private val lock = Any()
    private var pendingStartCount: Int = 0
    private var isForegroundActive: Boolean = false
    private var pendingStop: Boolean = false

    fun onStartRequested() {
        synchronized(lock) {
            pendingStop = false
            pendingStartCount += 1
        }
    }

    fun onStartFailed() {
        synchronized(lock) {
            pendingStartCount = (pendingStartCount - 1).coerceAtLeast(0)
            if (pendingStartCount == 0 && !isForegroundActive) {
                pendingStop = false
            }
        }
    }

    /**
     * Returns true ONLY if the caller may safely invoke context.stopService() immediately.
     * When a startForegroundService() call is still in flight, stop is deferred until
     * onStartCommand() has promoted the service to foreground.
     */
    fun onStopRequested(): Boolean {
        synchronized(lock) {
            return if (pendingStartCount > 0) {
                pendingStop = true
                false
            } else if (isForegroundActive) {
                pendingStop = false
                isForegroundActive = false
                true
            } else {
                pendingStop = false
                false
            }
        }
    }

    fun isStartPending(): Boolean = synchronized(lock) { pendingStartCount > 0 }

    /**
     * Called right after startForeground() succeeds inside onStartCommand().
     * Returns true if the service should stop itself immediately.
     */
    fun onStartCommandPromoted(): Boolean {
        synchronized(lock) {
            pendingStartCount = (pendingStartCount - 1).coerceAtLeast(0)
            isForegroundActive = true
            return if (pendingStop && pendingStartCount == 0) {
                pendingStop = false
                isForegroundActive = false
                true
            } else {
                false
            }
        }
    }

    fun onStartCommandPromotionFailed() {
        synchronized(lock) {
            pendingStartCount = (pendingStartCount - 1).coerceAtLeast(0)
            isForegroundActive = false
            if (pendingStartCount == 0) {
                pendingStop = false
            }
        }
    }

    fun onStoppedBySelf() {
        synchronized(lock) {
            pendingStartCount = (pendingStartCount - 1).coerceAtLeast(0)
            if (pendingStartCount == 0) {
                isForegroundActive = false
                pendingStop = false
            }
        }
    }

    fun onDestroyed() {
        synchronized(lock) {
            pendingStartCount = 0
            isForegroundActive = false
            pendingStop = false
        }
    }
}

/**
 * Foreground service posting an Android 16+ Live Update (Promoted Ongoing Notification) showing
 * single or multiple connected devices, live status, elapsed timer / status bar chip, tap-to-open
 * terminal, and Disconnect All action. Falls back gracefully to a rich ongoing notification on
 * older Android releases (API 24–35).
 */
class SessionForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP || action == ACTION_DISCONNECT_ALL) {
            if (handshake.isStartPending()) {
                val fallback = buildLiveUpdateNotification(this, 0, 0, emptyList())
                promoteToForegroundSafe(fallback)
            }
            if (action == ACTION_DISCONNECT_ALL) {
                onDisconnectAllRequested?.invoke()
            } else {
                releaseLanLocks()
            }
            handshake.onStoppedBySelf()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val activeTransfers = intent?.getIntExtra(EXTRA_TRANSFER_COUNT, 0) ?: 0
        val devicesJson = intent?.getStringExtra(EXTRA_DEVICES_JSON).orEmpty()
        val devices = decodeDevices(devicesJson)
        val transientBanner = intent?.getStringExtra(EXTRA_TRANSIENT_BANNER).orEmpty()
        val lanPort = intent?.getIntExtra(EXTRA_LAN_PORT, 0) ?: 0
        val activeSessions = if (devices.isNotEmpty()) {
            devices.size
        } else {
            intent?.getIntExtra(EXTRA_SESSION_COUNT, 0) ?: 0
        }
        if (lanPort > 0) {
            acquireLanLocks()
        } else {
            releaseLanLocks()
        }
        val notification = buildLiveUpdateNotification(
            context = this,
            sessionCount = activeSessions,
            transfers = activeTransfers,
            devices = devices,
            transientBanner = transientBanner,
            lanServerPort = lanPort
        )
        if (!promoteToForegroundSafe(notification)) {
            releaseLanLocks()
            handshake.onStartCommandPromotionFailed()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (handshake.onStartCommandPromoted()) {
            releaseLanLocks()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseLanLocks()
        handshake.onDestroyed()
        super.onDestroy()
    }

    private fun acquireLanLocks() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            if (pm != null && wakeLock?.isHeld != true) {
                val lock = wakeLock ?: pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "AnchorTerm:LanWebConsole"
                ).apply { setReferenceCounted(false) }
                lock.acquire(60 * 60 * 1000L * 6) // 6h safety ceiling while LAN console is toggled ON
                wakeLock = lock
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            if (wm != null && wifiLock?.isHeld != true) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                val lock = wifiLock ?: wm.createWifiLock(mode, "AnchorTerm:LanWebWifi").apply {
                    setReferenceCounted(false)
                }
                lock.acquire()
                wifiLock = lock
            }
        }
    }

    private fun releaseLanLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun promoteToForegroundSafe(notification: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.isSuccess
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        // Fresh channel ID so upgraded installs receive IMPORTANCE_DEFAULT (required by OEMs for
        // promoted Live Updates) with silent sound/vibration.
        const val CHANNEL_ACTIVE = "live_sessions_v2"
        private const val LEGACY_CHANNEL_ACTIVE = "active_sessions"
        const val CHANNEL_TRANSFERS = "transfers"
        const val CHANNEL_ALERTS = "connection_alerts"
        const val NOTIFICATION_ID = 1001

        const val ACTION_UPDATE = "com.yangyx.AnchorTerm.action.UPDATE_FGS"
        const val ACTION_STOP = "com.yangyx.AnchorTerm.action.STOP_FGS"
        const val ACTION_DISCONNECT_ALL = "com.yangyx.AnchorTerm.action.DISCONNECT_ALL"
        const val EXTRA_SESSION_COUNT = "session_count"
        const val EXTRA_TRANSFER_COUNT = "transfer_count"
        const val EXTRA_DEVICES_JSON = "devices_json"
        const val EXTRA_TRANSIENT_BANNER = "transient_banner"
        const val EXTRA_LAN_PORT = "lan_port"
        const val EXTRA_OPEN_TERMINAL = "open_terminal"

        internal val handshake = ForegroundServiceHandshake()

        var onDisconnectAllRequested: (() -> Unit)? = null

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ACTIVE) }
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ACTIVE,
                        context.getString(R.string.channel_active_sessions),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        setSound(null, null)
                        enableVibration(false)
                        enableLights(false)
                        setShowBadge(true)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                )
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_TRANSFERS,
                        context.getString(R.string.channel_transfers),
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ALERTS,
                        context.getString(R.string.channel_alerts),
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
        }

        fun canPostPromotedNotifications(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= 36) {
                runCatching {
                    NotificationManagerCompat.from(context).canPostPromotedNotifications()
                }.getOrDefault(false)
            } else {
                false
            }
        }

        fun openPromotedNotificationSettings(context: Context) {
            val promoIntent = if (Build.VERSION.SDK_INT >= 36) {
                Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                null
            }
            val fallbackIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                if (promoIntent != null) {
                    context.startActivity(promoIntent)
                } else {
                    context.startActivity(fallbackIntent)
                }
            } catch (_: ActivityNotFoundException) {
                runCatching { context.startActivity(fallbackIntent) }
            }
        }

        /**
         * Builds an Android 16+ Live Update compliant notification:
         * - Ongoing + requestPromotedOngoing(true)
         * - BigTextStyle (InboxStyle is disqualified from Live Update promotion)
         * - Non-empty contentTitle, no RemoteViews, no setColorized(true), no setGroupSummary
         * - Concise status bar chip via setShortCriticalText or positive elapsed Chronometer
         */
        fun buildLiveUpdateNotification(
            context: Context,
            sessionCount: Int,
            transfers: Int,
            devices: List<DeviceNotificationItem>,
            transientBanner: String = "",
            lanServerPort: Int = 0
        ): Notification {
            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_TERMINAL, true)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val disconnectIntent = PendingIntent.getService(
                context,
                1,
                Intent(context, SessionForegroundService::class.java).apply {
                    action = ACTION_DISCONNECT_ALL
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val connectedCount = devices.count { it.state == ConnectionState.CONNECTED }
            val earliestConnectedAt = devices
                .filter { it.state == ConnectionState.CONNECTED && it.connectedAtMs > 0L }
                .minOfOrNull { it.connectedAtMs } ?: 0L

            val builder = NotificationCompat.Builder(context, CHANNEL_ACTIVE)
                .setSmallIcon(R.drawable.ic_notification_terminal)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setColorized(false)
                .setGroupSummary(false)
                .setRequestPromotedOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(openIntent)
                .addAction(0, context.getString(R.string.action_disconnect_all), disconnectIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setSubText(context.getString(R.string.app_name))

            if (transientBanner.isBlank() && earliestConnectedAt > 0L) {
                builder.setShowWhen(true)
                    .setWhen(earliestConnectedAt)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(false)
            } else {
                builder.setShowWhen(false)
            }

            when {
                transientBanner.isNotBlank() -> {
                    val body = when {
                        devices.size == 1 -> "${stateText(context, devices[0].state)} · ${devices[0].displayName}"
                        devices.size > 1 -> context.getString(R.string.fgs_title_multi, devices.size)
                        lanServerPort > 0 -> context.getString(R.string.fgs_lan_text, lanServerPort)
                        else -> context.getString(R.string.fgs_state_disconnected)
                    }
                    builder.setContentTitle(transientBanner)
                        .setContentText(body)
                        .setStyle(
                            NotificationCompat.BigTextStyle()
                                .setBigContentTitle(transientBanner)
                                .bigText(body)
                        )
                        .setShortCriticalText(context.getString(R.string.fgs_chip_disconnected))
                }
                devices.size == 1 -> {
                    val d = devices[0]
                    val stateLabel = stateText(context, d.state)
                    val title = d.displayName
                    val text = if (transfers > 0) {
                        "$stateLabel · ${d.hostPort} · ${context.getString(R.string.fgs_status_sessions_transfers, 1, transfers)}"
                    } else {
                        "$stateLabel · ${d.hostPort}"
                    }
                    builder.setContentTitle(title)
                        .setContentText(text)
                        .setStyle(
                            NotificationCompat.BigTextStyle()
                                .setBigContentTitle(title)
                                .bigText(text)
                        )
                    // When connected with an elapsed timer, omit shortCriticalText so the status bar
                    // Live Update chip displays the live ticking chronometer; otherwise show state.
                    when (d.state) {
                        ConnectionState.CONNECTED -> {
                            if (earliestConnectedAt <= 0L) {
                                builder.setShortCriticalText(d.protocol)
                            }
                        }
                        ConnectionState.RECONNECTING -> {
                            builder.setShortCriticalText(context.getString(R.string.fgs_chip_reconnecting))
                        }
                        else -> {
                            builder.setShortCriticalText(context.getString(R.string.fgs_chip_connecting))
                        }
                    }
                }
                devices.size > 1 -> {
                    val displayCount = if (connectedCount > 0) connectedCount else devices.size
                    val title = if (transfers > 0) {
                        context.getString(R.string.fgs_title_multi_transfers, displayCount, transfers)
                    } else {
                        context.getString(R.string.fgs_title_multi, displayCount)
                    }
                    val summary = devices.take(3).joinToString(" · ") { it.displayName }
                    val lines = buildString {
                        devices.take(5).forEachIndexed { idx, d ->
                            if (idx > 0) append('\n')
                            append("${stateDot(d.state)} ${d.displayName} · ${stateText(context, d.state)}")
                        }
                        if (devices.size > 5) {
                            append('\n')
                            append(context.getString(R.string.fgs_more_devices, devices.size - 5))
                        }
                    }
                    // BigTextStyle qualifies for Android 16+ Live Update promotion (unlike InboxStyle).
                    builder.setContentTitle(title)
                        .setContentText(summary)
                        .setStyle(
                            NotificationCompat.BigTextStyle()
                                .setBigContentTitle(title)
                                .bigText(lines)
                        )
                        .setShortCriticalText(context.getString(R.string.fgs_chip_multi, displayCount))
                        .setNumber(displayCount)
                }
                lanServerPort > 0 -> {
                    val title = context.getString(R.string.fgs_lan_title)
                    val content = context.getString(R.string.fgs_lan_text, lanServerPort)
                    builder.setContentTitle(title)
                        .setContentText(content)
                        .setStyle(
                            NotificationCompat.BigTextStyle()
                                .setBigContentTitle(title)
                                .bigText(content)
                        )
                        .setShortCriticalText(context.getString(R.string.fgs_chip_lan))
                }
                else -> {
                    val content = if (transfers > 0) {
                        context.getString(R.string.fgs_status_sessions_transfers, sessionCount, transfers)
                    } else {
                        context.getString(R.string.fgs_status_sessions, sessionCount)
                    }
                    builder.setContentTitle(context.getString(R.string.fgs_title))
                        .setContentText(content)
                        .setStyle(
                            NotificationCompat.BigTextStyle()
                                .setBigContentTitle(context.getString(R.string.fgs_title))
                                .bigText(content)
                        )
                        .setShortCriticalText(context.getString(R.string.fgs_chip_multi, sessionCount.coerceAtLeast(1)))
                }
            }
            return builder.build()
        }

        private fun stateText(context: Context, state: ConnectionState): String = when (state) {
            ConnectionState.CONNECTED -> context.getString(R.string.fgs_state_connected)
            ConnectionState.CONNECTING, ConnectionState.AWAITING_HOST_KEY, ConnectionState.AWAITING_AUTH_INPUT ->
                context.getString(R.string.fgs_state_connecting)
            ConnectionState.RECONNECTING -> context.getString(R.string.fgs_state_reconnecting)
            ConnectionState.ERROR -> context.getString(R.string.fgs_state_error)
            else -> context.getString(R.string.fgs_state_disconnected)
        }

        private fun stateDot(state: ConnectionState): String = when (state) {
            ConnectionState.CONNECTED -> "●"
            ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> "◐"
            ConnectionState.ERROR -> "!"
            else -> "○"
        }

        fun startOrUpdate(
            context: Context,
            sessions: Int,
            transfers: Int,
            devices: List<DeviceNotificationItem> = emptyList(),
            transientBanner: String = "",
            lanServerPort: Int = 0
        ) {
            if (devices.isEmpty() && sessions <= 0 && transfers <= 0 && transientBanner.isBlank() && lanServerPort <= 0) {
                stop(context)
                return
            }
            ensureChannels(context)
            val intent = Intent(context, SessionForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_SESSION_COUNT, sessions)
                putExtra(EXTRA_TRANSFER_COUNT, transfers)
                putExtra(EXTRA_DEVICES_JSON, encodeDevices(devices))
                putExtra(EXTRA_TRANSIENT_BANNER, transientBanner)
                putExtra(EXTRA_LAN_PORT, lanServerPort)
            }
            handshake.onStartRequested()
            val startResult = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
            if (startResult.isFailure) {
                handshake.onStartFailed()
            }
        }

        fun stop(context: Context) {
            if (!handshake.onStopRequested()) return
            runCatching {
                context.stopService(Intent(context, SessionForegroundService::class.java))
            }
        }

        fun notifyEvent(context: Context, channelId: String, id: Int, title: String, message: String) {
            ensureChannels(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_terminal)
                .setContentTitle(title)
                .setContentText(message)
                .setAutoCancel(true)
                .build()
            runCatching { nm.notify(id, notification) }
        }

        fun encodeDevices(devices: List<DeviceNotificationItem>): String {
            val arr = JSONArray()
            devices.forEach { d ->
                arr.put(
                    JSONObject().apply {
                        put("tabId", d.tabId)
                        put("displayName", d.displayName)
                        put("hostPort", d.hostPort)
                        put("protocol", d.protocol)
                        put("state", d.state.name)
                        put("connectedAtMs", d.connectedAtMs)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeDevices(json: String): List<DeviceNotificationItem> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val state = runCatching {
                            ConnectionState.valueOf(o.optString("state", ConnectionState.CONNECTED.name))
                        }.getOrDefault(ConnectionState.CONNECTED)
                        add(
                            DeviceNotificationItem(
                                tabId = o.optString("tabId", ""),
                                displayName = o.optString("displayName", ""),
                                hostPort = o.optString("hostPort", ""),
                                protocol = o.optString("protocol", "SSH"),
                                state = state,
                                connectedAtMs = o.optLong("connectedAtMs", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
