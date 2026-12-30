package io.github.stevelinux.splsense

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.stevelinux.splsense.ui.db
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Keeps the measurement alive while the screen is off. */
class MeasureService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SplSense:measure")
            .apply { setReferenceCounted(false) }
    }
    private val locationFinder by lazy {
        val settings = (application as SplSenseApp).settings
        LocationFinder(this, { if (settings.savePlace) meter.setPlace(it) }, { if (settings.savePlace) meter.setPlaceSearch(it) })
    }
    private val meter get() = (application as SplSenseApp).meter

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            meter.stop()
            if (watcher == null) stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return START_NOT_STICKY
        }
        meter.start()
        // Without a time limit: a measurement may last for days and ends in onDestroy.
        @SuppressLint("WakelockTimeout")
        wakeLock.acquire()
        if ((application as SplSenseApp).settings.savePlace) locationFinder.start()
        watcher?.cancel()
        watcher = scope.launch {
            val alerts = launch { meter.alerts.collect(::onAlert) }
            meter.state.first { !it.running }
            alerts.cancel()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        meter.stop()
        wakeLock.release()
        locationFinder.stop()
        scope.cancel()
        // The session keeps the count; the notice would look like a measurement still running.
        getSystemService(NotificationManager::class.java).cancel(ALERT_NOTIFICATION_ID)
        super.onDestroy()
    }

    /** Silent on purpose: the microphone would pick up any sound the phone makes. */
    private fun onAlert(level: Double) {
        val settings = (application as SplSenseApp).settings.alert
        if (settings.vibrate) {
            val vibrator = getSystemService(Vibrator::class.java)
            val effect = VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE)
            // Without a purpose it counts as touch feedback, which many people turn off.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            }
        }
        val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        val onScreen = process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        if (onScreen) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ALERT_CHANNEL_ID, getString(R.string.alert_title), NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    setSound(null, null)
                    enableVibration(false)
                },
        )
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        manager.notify(
            ALERT_NOTIFICATION_ID,
            NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_spectrum)
                .setContentTitle(getString(R.string.alert_notification, settings.rule.thresholdDb))
                .setContentText(getString(R.string.alert_notification_text, level.db(), time))
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .build(),
        )
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW),
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MeasureService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_spectrum)
            .setContentTitle(getString(R.string.notification_title))
            .setContentIntent(openApp())
            .addAction(0, getString(R.string.notification_stop), stop)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val ACTION_STOP = "stop"
        private const val CHANNEL_ID = "measure"
        private const val NOTIFICATION_ID = 1
        private const val ALERT_CHANNEL_ID = "alert"
        private const val ALERT_NOTIFICATION_ID = 2

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, MeasureService::class.java))
    }
}
