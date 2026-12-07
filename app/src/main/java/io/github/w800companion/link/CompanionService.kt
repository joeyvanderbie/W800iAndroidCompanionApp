package io.github.w800companion.link

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.w800companion.CompanionApp
import io.github.w800companion.Hub
import io.github.w800companion.LinkState
import io.github.w800companion.R
import io.github.w800companion.calls.CallController
import io.github.w800companion.protocol.HandsetCommand
import io.github.w800companion.protocol.Messages
import io.github.w800companion.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service (type `connectedDevice`) that keeps the Bluetooth
 * server and call monitoring alive while the app is in the background.
 */
class CompanionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var link: BluetoothLink? = null
    private var calls: CallController? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(Hub.linkState.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: Exception) {
            // Missing Bluetooth permission, or not allowed to start from the background.
            Log.e(TAG, "Cannot start foreground service", e)
            Hub.event(getString(R.string.could_not_start, e.message.orEmpty()))
            stopSelf()
            return START_NOT_STICKY
        }
        if (link == null) startLink()
        return START_STICKY
    }

    private fun startLink() {
        Hub.serviceRunning = true
        val callController = CallController(
            context = this,
            onChanged = Hub::onCallChanged,
            onMissed = Hub::onMissedCall,
        )
        calls = callController
        Hub.calls = callController
        callController.start()

        val l = BluetoothLink(
            context = this,
            scope = scope,
            secure = Hub.prefs.secureLink,
            onState = Hub::setLinkState,
            onConnected = Hub::sendFullSync,
            onLine = { line -> Hub.handle(HandsetCommand.parse(line)) },
        )
        link = l
        Hub.link = l
        l.start()

        // Keep-alive: ping the handset, and drop links that went silent
        // (e.g. the W800i walked out of range without closing the socket).
        scope.launch {
            var token = 0
            while (isActive) {
                delay(PING_INTERVAL_MS)
                if (l.isConnected) {
                    if (System.currentTimeMillis() - l.lastReceived > LINK_TIMEOUT_MS) {
                        Log.i(TAG, "Handset silent for too long, dropping link")
                        l.disconnect()
                    } else {
                        l.send(Messages.ping((++token).toString()))
                    }
                }
            }
        }
        // Mirror the link state in the ongoing notification.
        scope.launch {
            Hub.linkState.collect { state -> updateNotification(state) }
        }
    }

    override fun onDestroy() {
        Hub.serviceRunning = false
        link?.stop()
        calls?.stop()
        if (Hub.link === link) Hub.link = null
        if (Hub.calls === calls) Hub.calls = null
        link = null
        calls = null
        scope.cancel()
        Hub.setLinkState(LinkState.Stopped)
        super.onDestroy()
    }

    private fun updateNotification(state: LinkState) {
        if (state == LinkState.Stopped) return
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification(state))
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted: the service still runs.
        }
    }

    private fun buildNotification(state: LinkState): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, CompanionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CompanionApp.CHANNEL_LINK)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(state.describe(this))
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "CompanionService"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "io.github.w800companion.STOP"
        private const val PING_INTERVAL_MS = 25_000L
        private const val LINK_TIMEOUT_MS = 90_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, CompanionService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CompanionService::class.java))
        }
    }
}
