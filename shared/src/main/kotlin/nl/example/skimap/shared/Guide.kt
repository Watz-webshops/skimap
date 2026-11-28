package nl.example.skimap.shared

import kotlin.math.roundToInt

sealed interface Announcement {
    /** Waarschuwing vooraf: "over 80 meter links". */
    data class Far(val turn: Turn, val distanceM: Int, val angleDeg: Double) : Announcement
    /** Op het kruispunt: "nu links". */
    data class Now(val turn: Turn, val angleDeg: Double) : Announcement
    data object OffRoute : Announcement
    data object Arrived : Announcement
}

/**
 * Volgt de positie langs een route en geeft meldingen bij beslispunten.
 * De waarschuwingsafstand schaalt met de snelheid, zodat je ook op 40 km/u op tijd bent.
 */
class Guide(private val route: RouteResult, private val cfg: Config = Config()) {

    data class Config(
        val warnSeconds: Double = 10.0,
        val minWarnM: Double = 40.0,
        val maxWarnM: Double = 300.0,
        val nowSeconds: Double = 2.0,
        val minNowM: Double = 12.0,
        val offRouteM: Double = 40.0,
        val arriveM: Double = 20.0,
        val searchWindow: Int = 30,
    )

    private val pts = route.points
    private val cum = DoubleArray(pts.size).also { c ->
        for (i in 1 until pts.size) c[i] = c[i - 1] + RoadGraph.haversineM(pts[i - 1], pts[i])
    }
    private var seg = 0
    private var next = 0            // index in route.junctions
    private var farDone = false
    private var offRoute = false
    private var arrived = false

    fun onPosition(p: LatLon, speedMps: Double): List<Announcement> {
        if (pts.size < 2 || arrived) return emptyList()
        val out = ArrayList<Announcement>()

        // Zoek de dichtstbijzijnde route-segment vanaf de huidige voortgang (alleen vooruit).
        var bestD = Double.MAX_VALUE; var bestSeg = seg; var bestAlong = cum[seg]
        for (i in seg..minOf(seg + cfg.searchWindow, pts.size - 2)) {
            val q = nearestOn(p, pts[i], pts[i + 1])
            val d = RoadGraph.haversineM(p, q)
            if (d < bestD) { bestD = d; bestSeg = i; bestAlong = cum[i] + RoadGraph.haversineM(pts[i], q) }
        }
        if (bestD > cfg.offRouteM) {
            if (!offRoute) { offRoute = true; out += Announcement.OffRoute }
            return out
        }
        offRoute = false
        seg = bestSeg
        val along = bestAlong

        // Kruispunten die we gepasseerd zijn, overslaan.
        while (next < route.junctions.size && cum[route.junctions[next].index] - along < -10.0) {
            next++; farDone = false
        }
        if (next < route.junctions.size) {
            val j = route.junctions[next]
            val remaining = cum[j.index] - along
            val nowDist = maxOf(cfg.minNowM, speedMps * cfg.nowSeconds)
            val warnDist = (speedMps * cfg.warnSeconds).coerceIn(cfg.minWarnM, cfg.maxWarnM)
            when {
                remaining <= nowDist -> { out += Announcement.Now(j.turn, j.angleDeg); next++; farDone = false }
                remaining <= warnDist && !farDone -> {
                    farDone = true
                    out += Announcement.Far(j.turn, ((remaining / 10).roundToInt() * 10).coerceAtLeast(10), j.angleDeg)
                }
            }
        }
        if (route.lengthM - along <= cfg.arriveM) { arrived = true; out += Announcement.Arrived }
        return out
    }

    private fun nearestOn(p: LatLon, a: LatLon, b: LatLon): LatLon {
        val k = Math.cos(Math.toRadians(a.lat))
        val dx = (b.lon - a.lon) * k; val dy = b.lat - a.lat
        val len2 = dx * dx + dy * dy
        if (len2 == 0.0) return a
        val t = ((((p.lon - a.lon) * k) * dx + (p.lat - a.lat) * dy) / len2).coerceIn(0.0, 1.0)
        return LatLon(a.lat + t * (b.lat - a.lat), a.lon + t * (b.lon - a.lon))
    }
}
