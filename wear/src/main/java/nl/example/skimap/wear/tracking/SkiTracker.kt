package nl.example.skimap.wear.tracking

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure logica (geen Android): voedt met [TrackSample]s, levert [TrackStats].
 * Detecteert lift en afdaling op hoogteverandering, met hysterese zodat een
 * vlak stuk midden in een afdaling die niet splitst.
 */
class SkiTracker(private val cfg: Config = Config()) {

    data class Config(
        val altTauS: Double = 6.0,
        val vWindowMs: Long = 15_000,
        val historyMs: Long = 60_000,
        val descentVRate: Double = -0.6,   // m/s
        val liftVRate: Double = 0.4,       // m/s
        val minDescentSpeed: Double = 1.5, // m/s horizontaal om een afdaling te starten
        val stopSpeed: Double = 0.8,       // m/s: daaronder sta je stil
        val descentDwellMs: Long = 5_000,
        val liftDwellMs: Long = 10_000,
        val idleDwellMs: Long = 15_000,
        val minDescentDropM: Double = 30.0,
        val maxPlausibleSpeedMps: Double = 45.0,
        val maxAccuracyM: Float = 30f,
    )

    private data class Hist(val t: Long, val alt: Double)

    private var last: TrackSample? = null
    private var t0 = 0L
    private var smoothAlt = 0.0
    private val history = ArrayDeque<Hist>()

    private var phase = Phase.IDLE
    private var candidate = Phase.IDLE
    private var candidateSince = 0L
    private var candDist = 0.0
    private var candMaxSpeed = 0.0

    private var descentStartAlt = 0.0
    private var descentMinAlt = 0.0

    private var distanceM = 0.0
    private var maxSpeedMps = 0.0
    private var verticalDown = 0.0
    private var descents = 0
    private var stats = TrackStats()

    fun onSample(s: TrackSample): TrackStats {
        if (s.accuracyM > cfg.maxAccuracyM) return stats
        val prev = last
        if (prev == null) {
            last = s; t0 = s.timeMs; smoothAlt = s.altM
            history.addLast(Hist(s.timeMs, smoothAlt))
            stats = snapshot(s, 0.0)
            return stats
        }
        val dtS = (s.timeMs - prev.timeMs) / 1000.0
        if (dtS <= 0) return stats

        val step = haversineM(prev.lat, prev.lon, s.lat, s.lon)
        val hSpeed = (s.speedMps ?: (step / dtS)).coerceAtMost(cfg.maxPlausibleSpeedMps)

        smoothAlt += (1 - exp(-dtS / cfg.altTauS)) * (s.altM - smoothAlt)
        history.addLast(Hist(s.timeMs, smoothAlt))
        while (history.first().t < s.timeMs - cfg.historyMs) history.removeFirst()

        val vRate = verticalRate(s.timeMs)
        val raw = classify(vRate, hSpeed)

        if (raw != candidate) {
            candidate = raw; candidateSince = s.timeMs; candDist = 0.0; candMaxSpeed = 0.0
        }
        if (raw == Phase.DESCENT) {
            candDist += step
            candMaxSpeed = max(candMaxSpeed, hSpeed)
        }
        if (phase == Phase.DESCENT && raw == Phase.DESCENT) {
            distanceM += step
            maxSpeedMps = max(maxSpeedMps, hSpeed)
            descentMinAlt = min(descentMinAlt, smoothAlt)
        }
        if (raw != phase && s.timeMs - candidateSince >= dwell(raw)) commit(raw, s)

        last = s
        stats = snapshot(s, hSpeed)
        return stats
    }

    /** Sluit een lopende afdaling af (bijvoorbeeld bij stoppen). */
    fun finish(): TrackStats {
        if (phase == Phase.DESCENT) endDescent()
        phase = Phase.IDLE
        stats = stats.copy(
            phase = Phase.IDLE, descents = descents, verticalDownM = verticalDown,
        )
        return stats
    }

    private fun classify(vRate: Double, h: Double): Phase = when (phase) {
        Phase.DESCENT -> when {
            vRate >= cfg.liftVRate -> Phase.LIFT
            h < cfg.stopSpeed -> Phase.IDLE
            else -> Phase.DESCENT
        }
        Phase.LIFT -> when {
            vRate <= cfg.descentVRate && h >= cfg.minDescentSpeed -> Phase.DESCENT
            vRate >= 0.15 -> Phase.LIFT
            else -> Phase.IDLE
        }
        Phase.IDLE -> when {
            vRate <= cfg.descentVRate && h >= cfg.minDescentSpeed -> Phase.DESCENT
            vRate >= cfg.liftVRate -> Phase.LIFT
            else -> Phase.IDLE
        }
    }

    private fun dwell(p: Phase) = when (p) {
        Phase.DESCENT -> cfg.descentDwellMs
        Phase.LIFT -> cfg.liftDwellMs
        Phase.IDLE -> cfg.idleDwellMs
    }

    private fun commit(raw: Phase, s: TrackSample) {
        if (phase == Phase.DESCENT) endDescent()
        phase = raw
        if (raw == Phase.DESCENT) {
            // Start van de afdaling ligt voor de detectie: neem het hoogste punt van de recente historie.
            val from = candidateSince - cfg.vWindowMs
            descentStartAlt = history.filter { it.t >= from }.maxOf { it.alt }
            descentMinAlt = smoothAlt
            distanceM += candDist
            maxSpeedMps = max(maxSpeedMps, candMaxSpeed)
        }
    }

    private fun endDescent() {
        val drop = descentStartAlt - descentMinAlt
        if (drop >= cfg.minDescentDropM) {
            descents++
            verticalDown += drop
        }
    }

    private fun verticalRate(now: Long): Double {
        val ref = history.firstOrNull { it.t >= now - cfg.vWindowMs } ?: return 0.0
        val span = now - ref.t
        if (span < cfg.vWindowMs / 2) return 0.0
        return (smoothAlt - ref.alt) / (span / 1000.0)
    }

    private fun snapshot(s: TrackSample, hSpeed: Double): TrackStats {
        val liveDrop = if (phase == Phase.DESCENT) max(0.0, descentStartAlt - descentMinAlt) else 0.0
        return TrackStats(
            phase = phase,
            speedKmh = hSpeed * 3.6,
            maxSpeedKmh = maxSpeedMps * 3.6,
            distanceM = distanceM,
            verticalDownM = verticalDown + liveDrop,
            descents = descents,
            altitudeM = smoothAlt,
            elapsedMs = s.timeMs - t0,
            lat = s.lat, lon = s.lon,
        )
    }

    companion object {
        fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_000.0
            val p1 = lat1 * PI / 180; val p2 = lat2 * PI / 180
            val dp = p2 - p1; val dl = (lon2 - lon1) * PI / 180
            val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
            return 2 * r * asin(sqrt(a))
        }
    }
}
