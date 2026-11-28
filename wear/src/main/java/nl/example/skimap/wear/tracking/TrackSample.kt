package nl.example.skimap.wear.tracking

/** Een meetpunt. Tijd in ms, hoogte in meters, snelheid in m/s (null = afleiden uit positie). */
data class TrackSample(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val altM: Double,
    val speedMps: Double? = null,
    val accuracyM: Float = 5f,
)

enum class Phase { IDLE, LIFT, DESCENT }

data class TrackStats(
    val phase: Phase = Phase.IDLE,
    val speedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    /** Afstand over de piste (alleen tijdens afdalingen), in meters. */
    val distanceM: Double = 0.0,
    /** Totaal afgedaalde hoogtemeters. */
    val verticalDownM: Double = 0.0,
    val descents: Int = 0,
    val altitudeM: Double = 0.0,
    val elapsedMs: Long = 0,
    val lat: Double? = null,
    val lon: Double? = null,
)
