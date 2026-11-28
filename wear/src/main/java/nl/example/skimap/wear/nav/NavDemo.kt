package nl.example.skimap.wear.nav

import android.content.Context
import kotlinx.coroutines.delay
import nl.example.skimap.shared.Announcement
import nl.example.skimap.shared.Guide
import nl.example.skimap.shared.LatLon
import nl.example.skimap.shared.MapPackage
import nl.example.skimap.shared.RoadGraph
import nl.example.skimap.shared.RouteResult

/** Loopt een route over het teststratenplan af, zodat je de meldingen thuis kunt horen en voelen. */
object NavDemo {
    private const val SPEED_MPS = 5.0
    private const val TIME_FACTOR = 3

    suspend fun run(context: Context, voice: VoiceGuide, onAnnouncement: (Announcement) -> Unit) {
        val pkg = MapPackage.parse(context.assets.open("demo-streets.json").bufferedReader().use { it.readText() })
        val graph = RoadGraph.fromStreets(pkg)
        fun node(street: String, i: Int) = pkg.streets.first { it.id == street }.points[i].let { LatLon(it[0], it[1]) }
        // Start linksonder, via het midden, naar rechtsboven.
        val route = graph.route(listOf(node("test-ew-0", 0), node("test-ew-1", 1), node("test-ew-2", 2))) ?: return
        follow(route, voice, onAnnouncement)
    }

    /** Speelt een route af met een gesimuleerde positie; thuis te testen zonder GPS. */
    suspend fun follow(route: RouteResult, voice: VoiceGuide, onAnnouncement: (Announcement) -> Unit) {
        val guide = Guide(route)

        val pts = route.points
        for (i in 0 until pts.size - 1) {
            val len = RoadGraph.haversineM(pts[i], pts[i + 1])
            var d = 0.0
            while (d < len) {
                val t = d / len
                val p = LatLon(pts[i].lat + t * (pts[i + 1].lat - pts[i].lat), pts[i].lon + t * (pts[i + 1].lon - pts[i].lon))
                guide.onPosition(p, SPEED_MPS).forEach { voice.announce(it); onAnnouncement(it) }
                delay(1000L / TIME_FACTOR)
                d += SPEED_MPS
            }
        }
        guide.onPosition(pts.last(), SPEED_MPS).forEach { voice.announce(it); onAnnouncement(it) }
    }
}
