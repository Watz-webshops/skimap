package nl.example.skimap.wear.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.concurrent.futures.await
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import nl.example.skimap.wear.MainActivity
import nl.example.skimap.wear.R

/**
 * Foreground service voor live tracking. Draait een Health Services-oefening
 * (alpine skiing) zodat het systeem de sessie als training behandelt, en voedt de
 * [TrackingEngine] met Fused Location + barometer.
 */
class TrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var exerciseActive = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }
        startInForeground()
        TrackingEngine.start(liveTrackSource(applicationContext), RunMode.LIVE)
        scope.launch { startExercise() }
        return START_NOT_STICKY
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notif_title))
            .setOngoing(true)
            .setContentIntent(open)
            .build()
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        if (granted(android.Manifest.permission.ACTIVITY_RECOGNITION)) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        }
        startForeground(NOTIF_ID, n, type)
    }

    private suspend fun startExercise() {
        if (!granted(android.Manifest.permission.ACTIVITY_RECOGNITION)) return
        runCatching {
            val client = HealthServices.getClient(this).exerciseClient
            client.startExerciseAsync(
                ExerciseConfig(
                    exerciseType = ExerciseType.ALPINE_SKIING,
                    dataTypes = emptySet(), // Positie en hoogte komen uit Fused Location en barometer.
                    isAutoPauseAndResumeEnabled = false,
                    isGpsEnabled = false,
                ),
            ).await()
            exerciseActive = true
        }.onFailure { Log.w(TAG, "ExerciseClient start mislukt, tracking loopt door", it) }
    }

    private fun stopTracking() {
        TrackingEngine.stop()
        if (exerciseActive) {
            runCatching { HealthServices.getClient(this).exerciseClient.endExerciseAsync() }
            exerciseActive = false
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun granted(p: String) =
        ActivityCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "TrackingService"
        private const val CHANNEL = "tracking"
        private const val NOTIF_ID = 1
        private const val ACTION_STOP = "nl.example.skimap.STOP"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, TrackingService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_STOP))
        }
    }
}
