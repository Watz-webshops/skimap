package nl.example.skimap.wear.tracking

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Kunstmatige skidag (1 Hz) voor de simulatiemodus en tests. Rond Ehrwald. */
object SyntheticTrack {
    private const val LAT0 = 47.4025
    private const val LON0 = 10.9370
    private const val M_PER_DEG_LAT = 111_320.0

    fun generate(laps: Int = 3, seed: Int = 7): List<TrackSample> {
        val rnd = Random(seed)
        val out = ArrayList<TrackSample>()
        var t = 1_700_000_000_000L
        val mPerDegLon = M_PER_DEG_LAT * cos(LAT0 * PI / 180)

        fun add(north: Double, east: Double, alt: Double, speed: Double) {
            out += TrackSample(
                timeMs = t,
                lat = LAT0 + north / M_PER_DEG_LAT,
                lon = LON0 + east / mPerDegLon,
                altM = alt + rnd.nextDouble(-1.5, 1.5),
                speedMps = (speed + rnd.nextDouble(-0.4, 0.4)).coerceAtLeast(0.0),
                accuracyM = 4f,
            )
            t += 1000
        }

        repeat(laps) {
            // Wachten onderaan
            repeat(25) { add(0.0, 0.0, 1000.0, 0.1) }
            // Lift: 1500 m noord, 400 m omhoog, 250 s
            for (i in 0 until 250) add(1500.0 * i / 250, 0.0, 1000 + 400.0 * i / 250, 6.0)
            // Wachten boven
            repeat(25) { add(1500.0, 0.0, 1400.0, 0.1) }
            // Afdaling: 240 s, met een vlak stuk (20 s) in het midden
            for (i in 0 until 240) {
                val flat = i in 110 until 130
                val p = i / 240.0
                val alt = when {
                    i < 110 -> 1400 - 400.0 * 0.55 * i / 110
                    flat -> 1400 - 220.0
                    else -> 1400 - 220.0 - 400.0 * 0.45 * (i - 130) / 110
                }
                val speed = if (flat) 4.0 else 10.0
                add(1500.0 * (1 - p), 150 * sin(p * 2 * PI * 4), alt, speed)
            }
        }
        repeat(20) { add(0.0, 0.0, 1000.0, 0.1) }
        return out
    }
}
