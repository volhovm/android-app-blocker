package dev.volhovm.appblocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build

/**
 * Keeps a process alive with runtime receivers: most implicit broadcasts do not reach receivers in the manifest.
 * Screen-on and unlock checks catch an event that the receiver did not get.
 */
class KeyMonitorService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val event = intent.action.orEmpty().substringAfterLast('.')
            ModeController.sync(context, event + intent.dataString?.let { " $it" }.orEmpty())
        }
    }

    override fun onCreate() {
        super.onCreate()
        EventLog.log(this, "Service create")
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Key monitor", NotificationManager.IMPORTANCE_LOW))
        val notification = notification(this, Prefs(this).mode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        // These are protected broadcasts: only the system can send them, so an exported receiver is safe.
        // USB_STATE is sticky: the registration delivers the current state at once.
        val events = IntentFilter().apply {
            addAction(UsbHost.ACTION_USB_STATE)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(receiver, events, RECEIVER_EXPORTED)
        // A newly installed app must be suspended at once in dumb mode.
        val packages = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }
        registerReceiver(receiver, packages, RECEIVER_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A null intent means that the system restarted the service after the process died.
        ModeController.sync(this, if (intent == null) "service restart" else "service start")
        return START_STICKY
    }

    override fun onDestroy() {
        EventLog.log(this, "Service destroy")
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    companion object {
        private const val CHANNEL = "monitor"
        private const val NOTIFICATION_ID = 1

        /** Shows the mode in the notification of the service. */
        fun showMode(context: Context, mode: Mode) {
            context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(context, mode))
        }

        private fun notification(context: Context, mode: Mode?): Notification =
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(
                    when (mode) {
                        Mode.FULL -> "Key present: full mode"
                        Mode.DUMB -> "Key absent: dumb mode"
                        null -> "Key monitor"
                    },
                )
                .setOngoing(true)
                .build()

        fun start(context: Context) {
            context.startForegroundService(Intent(context, KeyMonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, KeyMonitorService::class.java))
        }
    }
}
