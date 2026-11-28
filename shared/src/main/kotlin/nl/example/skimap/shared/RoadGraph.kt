package nl.example.skimap.shared

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

/** Waar iemand of iets op het wegennet valt. */
data class Snap(val point: LatLon, val distanceM: Double, val lineId: String)

/** Een startpunt kan uit meerdere bronnen komen; alle worden op het net gesnapt. */
sealed interface StartPoint {
    val position: LatLon
    /** Huidige GPS-positie van het horloge of de telefoon. */
    data class CurrentLocation(override val position: LatLon) : StartPoint
    /** Gekozen punt: adres (op de telefoon opgezocht), favoriet of tik op de kaart. */
    data class Chosen(override val position: LatLon, val label: String) : StartPoint
}

enum class Turn { STRAIGHT, SLIGHT_LEFT, LEFT, SHARP_LEFT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT }

/** Beslispunt op de route: een knoop met 3 of meer wegen, met de afslag die de route daar neemt. */
data class Junction(
    val index: Int,
    val point: LatLon,
    val turn: Turn,
    /** Exacte afslaghoek in graden: 0 = rechtdoor, negatief = links, positief = rechts (-180..180). */
    val angleDeg: Double,
)

data class RouteResult(
    val points: List<LatLon>,
    val lengthM: Double,
    val junctions: List<Junction> = emptyList(),
)

private class Leg(val points: List<LatLon>, val ids: List<Int>, val lengthM: Double)

sealed interface StartResult {
    data class Ok(val snap: Snap) : StartResult
    /** Te ver van het net, bijvoorbeeld GPS-fout of buiten het gebied. */
    data class TooFar(val snap: Snap) : StartResult
    data object EmptyNetwork : StartResult
}

/**
 * Ongerichte graaf op basis van lijnen (pistes, liften of straten).
 * Knopen worden gedeeld wanneer twee lijnen exact hetzelfde punt gebruiken.
 */
class RoadGraph private constructor(
    private val nodes: List<LatLon>,
    private val adj: List<List<Pair<Int, Double>>>,
    private val segLine: Map<Pair<Int, Int>, String>,
    private val oneWay: Set<String> = emptySet(),
) {
    fun snap(p: LatLon): Snap? {
        var best: Snap? = null
        for ((key, lineId) in segLine) {
            val (a, b) = key
            val q = project(p, nodes[a], nodes[b])
            val d = haversineM(p, q)
            if (best == null || d < best.distanceM) best = Snap(q, d, lineId)
        }
        return best
    }

    /** Bepaal het startpunt. Met [maxSnapM] vang je een slechte GPS-fix of een positie buiten het gebied af. */
    fun resolveStart(start: StartPoint, maxSnapM: Double = 75.0): StartResult {
        val s = snap(start.position) ?: return StartResult.EmptyNetwork
        return if (s.distanceM <= maxSnapM) StartResult.Ok(s) else StartResult.TooFar(s)
    }

    /** Kortste route langs start, eventuele tussenstops (in volgorde) en eind. */
    fun route(waypoints: List<LatLon>): RouteResult? {
        require(waypoints.size >= 2) { "Minstens start en eind" }
        val pts = ArrayList<LatLon>()
        val ids = ArrayList<Int>()
        var total = 0.0
        for (i in 0 until waypoints.size - 1) {
            val leg = shortest(waypoints[i], waypoints[i + 1]) ?: return null
            val skip = if (pts.isEmpty()) 0 else 1
            pts += leg.points.drop(skip); ids += leg.ids.drop(skip)
            total += leg.lengthM
        }
        return RouteResult(pts, total, junctionsOn(pts, ids))
    }

    private fun junctionsOn(pts: List<LatLon>, ids: List<Int>): List<Junction> {
        val out = ArrayList<Junction>()
        for (i in 1 until pts.size - 1) {
            val id = ids[i]
            if (id < 0 || adj[id].size < 3) continue
            val delta = normalize(bearing(pts[i], pts[i + 1]) - bearing(pts[i - 1], pts[i]))
            out += Junction(i, pts[i], classify(delta), delta)
        }
        return out
    }

    private fun shortest(from: LatLon, to: LatLon): Leg? {
        // Werk op een kopie met twee tijdelijke knopen op de gesnapte punten.
        val pts = nodes.toMutableList()
        val g = ArrayList<MutableList<Pair<Int, Double>>>(adj.map { it.toMutableList() })
        fun insert(p: LatLon): Int {
            val key = segLine.keys.minByOrNull { (a, b) -> haversineM(p, project(p, nodes[a], nodes[b])) }
                ?: return -1
            val q = project(p, nodes[key.first], nodes[key.second])
            // Valt het punt op een bestaande knoop, gebruik die (dan telt hij mee als kruispunt).
            for (end in listOf(key.first, key.second)) if (haversineM(q, nodes[end]) < 0.5) return end
            val id = pts.size
            pts += q
            g.add(mutableListOf())
            for (end in listOf(key.first, key.second)) {
                val d = haversineM(q, nodes[end])
                // Op een eenrichtingslijn (piste of lift) alleen langs de lijnrichting: a -> q -> b.
                val oneWayLine = segLine[key] in oneWay
                if (!oneWayLine || end == key.second) g[id] += end to d
                if (!oneWayLine || end == key.first) g[end] += id to d
            }
            return id
        }
        val s = insert(from); val t = insert(to)
        if (s < 0 || t < 0) return null

        val dist = DoubleArray(pts.size) { Double.MAX_VALUE }
        val prev = IntArray(pts.size) { -1 }
        val pq = java.util.PriorityQueue<Pair<Int, Double>>(compareBy { it.second })
        dist[s] = 0.0; pq.add(s to 0.0)
        while (pq.isNotEmpty()) {
            val (u, du) = pq.poll()
            if (du > dist[u]) continue
            if (u == t) break
            for ((v, w) in g[u]) if (du + w < dist[v]) { dist[v] = du + w; prev[v] = u; pq.add(v to dist[v]) }
        }
        if (dist[t] == Double.MAX_VALUE) return null
        val path = ArrayList<Int>()
        var c = t
        while (c != -1) { path += c; c = prev[c] }
        path.reverse()
        return Leg(
            path.map { pts[it] },
            path.map { if (it < nodes.size) it else -1 },
            dist[t],
        )
    }

    companion object {
        /**
         * Graaf van pistes en liften. Beide zijn eenrichtingsverkeer: pistes naar beneden
         * (zoals in OSM getekend), liften omhoog. Liften in [closedLiftIds] tellen niet mee.
         */
        fun fromPackage(
            pkg: MapPackage,
            closedLiftIds: Set<String> = emptySet(),
            /** Pistes moeilijker dan dit worden niet gebruikt. Null: alle pistes. */
            maxDifficulty: Difficulty? = null,
            /** Kleuren die je wilt vermijden, bijvoorbeeld setOf("black"). Onbekende moeilijkheid blijft toegestaan. */
            avoidColors: Set<String> = emptySet(),
        ): RoadGraph {
            val allowed = pkg.pistes.filter {
                val d = Difficulty.parse(it.difficulty)
                (maxDifficulty == null || d == null || d <= maxDifficulty) &&
                    (d == null || d.colorName !in avoidColors)
            }
            val lines = allowed.map { it.id to it.points.map { p -> LatLon(p[0], p[1]) } } +
                pkg.lifts.filter { it.id !in closedLiftIds }.map { it.id to it.points.map { p -> LatLon(p[0], p[1]) } }
            return fromLines(snapEndpoints(lines), oneWay = lines.map { it.first }.toSet())
        }

        /**
         * OSM-lijnen delen zelden exact dezelfde punten: een liftstation ligt vaak een paar meter naast de piste.
         * Leg daarom het begin en eind van elke lijn op een andere lijn binnen [tolM] meter, en voeg dat punt
         * ook toe aan die andere lijn, zodat de graaf er een kruising van maakt.
         */
        fun snapEndpoints(
            lines: List<Pair<String, List<LatLon>>>, tolM: Double = 25.0,
        ): List<Pair<String, List<LatLon>>> {
            val pts = lines.map { it.second.toMutableList() }
            for (i in pts.indices) {
                if (pts[i].size < 2) continue
                for (atStart in listOf(true, false)) {
                    val end = if (atStart) pts[i].first() else pts[i].last()
                    var bestD = Double.MAX_VALUE; var bestK = -1; var bestJ = -1; var bestQ = end
                    for (k in pts.indices) {
                        if (k == i) continue
                        for (j in 0 until pts[k].size - 1) {
                            val q = project(end, pts[k][j], pts[k][j + 1])
                            val d = haversineM(end, q)
                            if (d < bestD) { bestD = d; bestK = k; bestJ = j; bestQ = q }
                        }
                    }
                    if (bestK < 0 || bestD > tolM) continue
                    val a = pts[bestK][bestJ]; val b = pts[bestK][bestJ + 1]
                    val q = when {
                        haversineM(bestQ, a) < 0.5 -> a
                        haversineM(bestQ, b) < 0.5 -> b
                        else -> bestQ.also { pts[bestK].add(bestJ + 1, it) }
                    }
                    if (atStart) pts[i][0] = q else pts[i][pts[i].size - 1] = q
                }
            }
            return lines.mapIndexed { n, l -> l.first to pts[n] }
        }

        fun fromLines(lines: List<Pair<String, List<LatLon>>>, oneWay: Set<String> = emptySet()): RoadGraph {
            val index = HashMap<Pair<Long, Long>, Int>()
            val nodes = ArrayList<LatLon>()
            val adj = ArrayList<MutableList<Pair<Int, Double>>>()
            val segLine = LinkedHashMap<Pair<Int, Int>, String>()
            fun node(p: LatLon): Int = index.getOrPut(Math.round(p.lat * 1e6) to Math.round(p.lon * 1e6)) {
                nodes.add(p); adj.add(mutableListOf()); nodes.size - 1
            }
            for ((id, pts) in lines) {
                for (i in 0 until pts.size - 1) {
                    val a = node(pts[i]); val b = node(pts[i + 1])
                    if (a == b) continue
                    val d = haversineM(nodes[a], nodes[b])
                    adj[a] += b to d
                    if (id !in oneWay) adj[b] += a to d
                    segLine[a to b] = id
                }
            }
            return RoadGraph(nodes, adj, segLine, oneWay)
        }

        /** Richting van a naar b in graden (0 = noord, kloksgewijs). */
        fun bearing(a: LatLon, b: LatLon): Double {
            val dLat = b.lat - a.lat
            val dLon = (b.lon - a.lon) * cos(a.lat * PI / 180)
            return Math.toDegrees(kotlin.math.atan2(dLon, dLat))
        }

        /** Naar het bereik (-180, 180]. Positief is rechtsaf. */
        fun normalize(deg: Double): Double {
            var d = deg % 360
            if (d > 180) d -= 360
            if (d <= -180) d += 360
            return d
        }

        fun classify(delta: Double): Turn {
            val a = kotlin.math.abs(delta)
            val right = delta > 0
            return when {
                a < 25 -> Turn.STRAIGHT
                a < 60 -> if (right) Turn.SLIGHT_RIGHT else Turn.SLIGHT_LEFT
                a < 135 -> if (right) Turn.RIGHT else Turn.LEFT
                else -> if (right) Turn.SHARP_RIGHT else Turn.SHARP_LEFT
            }
        }

        fun fromStreets(pkg: MapPackage) = fromLines(
            pkg.streets.map { s -> s.id to s.points.map { LatLon(it[0], it[1]) } },
        )

        fun haversineM(a: LatLon, b: LatLon): Double {
            val r = 6_371_000.0
            val p1 = a.lat * PI / 180; val p2 = b.lat * PI / 180
            val dp = p2 - p1; val dl = (b.lon - a.lon) * PI / 180
            val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
            return 2 * r * asin(sqrt(h))
        }

        /** Loodrechte projectie van p op segment a-b, in lokale vlakke meters. */
        private fun project(p: LatLon, a: LatLon, b: LatLon): LatLon {
            val k = cos(a.lat * PI / 180)
            val ax = a.lon * k; val ay = a.lat
            val dx = b.lon * k - ax; val dy = b.lat - ay
            val len2 = dx * dx + dy * dy
            if (len2 == 0.0) return a
            val t = (((p.lon * k - ax) * dx + (p.lat - ay) * dy) / len2).coerceIn(0.0, 1.0)
            return LatLon(a.lat + t * (b.lat - a.lat), a.lon + t * (b.lon - a.lon))
        }
    }
}
