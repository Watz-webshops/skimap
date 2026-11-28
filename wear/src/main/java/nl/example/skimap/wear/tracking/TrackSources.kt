package nl.example.skimap.wear.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

/** Interval 2 s: genoeg voor snelheid en lift/afdaling-detectie, spaart de batterij. */
private const val GPS_INTERVAL_MS = 2_000L

/** Echte GPS (Fused Location) plus barometer voor hoogte. Geen Samsung-API's. */
@SuppressLint("MissingPermission")
fun liveTrackSource(context: Context): Flow<TrackSample> = callbackFlow {
    val fused = LocationServices.getFusedLocationProviderClient(context)
    val sm = context.getSystemService(SensorManager::class.java)
    val pressure = sm.getDefaultSensor(Sensor.TYPE_PRESSURE)

    val baroAlt = java.util.concurrent.atomic.AtomicReference<Double?>(null)
    var offset: Double? = null

    val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            baroAlt.set(
                SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, e.values[0]).toDouble(),
            )
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    if (pressure != null) {
        // 1 s sampling, batching tot 5 s: minder wakeups.
        sm.registerListener(sensorListener, pressure, 1_000_000, 5_000_000)
    }

    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, GPS_INTERVAL_MS)
        .setMinUpdateIntervalMillis(1_000L)
        .build()
    val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            for (loc in result.locations) {
                val baro = baroAlt.get()
                val alt = if (baro != null) {
                    if (offset == null) offset = loc.altitude - baro
                    baro + offset!!
                } else loc.altitude
                trySend(
                    TrackSample(
                        timeMs = loc.time, lat = loc.latitude, lon = loc.longitude, altM = alt,
                        speedMps = if (loc.hasSpeed()) loc.speed.toDouble() else null,
                        accuracyM = loc.accuracy,
                    ),
                )
            }
        }
    }
    fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
    awaitClose {
        fused.removeLocationUpdates(callback)
        sm.unregisterListener(sensorListener)
    }
}

/** Speelt een opgenomen of synthetische track af, [speedFactor] keer sneller dan real-time. */
fun replayTrackSource(samples: List<TrackSample>, speedFactor: Int): Flow<TrackSample> = flow {
    var prev: TrackSample? = null
    for (s in samples) {
        prev?.let { delay(((s.timeMs - it.timeMs) / speedFactor).coerceAtLeast(1)) }
        emit(s)
        prev = s
    }
}
