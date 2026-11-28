package nl.example.skimap.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTest {
    private val pkg = MapPackage.parse(javaClass.getResource("/test-raster.json")!!.readText())
    private val graph = RoadGraph.fromStreets(pkg)
    private fun node(r: Int, c: Int): LatLon {
        val s = pkg.streets.first { it.id == "test-ew-$r" }.points[c]
        return LatLon(s[0], s[1])
    }

    /** Loop de route af met vaste snelheid, 1 positie per seconde. */
    private fun walk(route: RouteResult, speed: Double, guide: Guide): List<Announcement> {
        val out = ArrayList<Announcement>()
        val pts = route.points
        var carry = 0.0
        for (i in 0 until pts.size - 1) {
            val len = RoadGraph.haversineM(pts[i], pts[i + 1])
            var d = carry
            while (d < len) {
                val t = d / len
                val p = LatLon(pts[i].lat + t * (pts[i + 1].lat - pts[i].lat), pts[i].lon + t * (pts[i + 1].lon - pts[i].lon))
                out += guide.onPosition(p, speed)
                d += speed
            }
            carry = d - len
        }
        out += guide.onPosition(pts.last(), speed)
        return out
    }

    @Test fun straightThroughJunctionIsDetected() {
        val r = graph.route(listOf(node(0, 0), node(0, 2)))!!
        assertEquals(listOf(Turn.STRAIGHT), r.junctions.map { it.turn })
    }

    @Test fun eastThenNorthIsLeft() {
        val r = graph.route(listOf(node(0, 0), node(0, 1), node(1, 1)))!!
        assertEquals(Turn.LEFT, r.junctions.first { it.point == node(0, 1) }.turn)
    }

    @Test fun cornersWithoutChoiceAreNotJunctions() {
        val r = graph.route(listOf(node(0, 0), node(0, 2), node(2, 2)))!!
        // (0,1) en (1,2) zijn kruispunten; (0,2) is een hoek zonder keuze en telt niet mee.
        assertEquals(listOf(node(0, 1), node(1, 2)), r.junctions.map { it.point })
    }

    @Test fun eachJunctionGetsOneWarningThenOneNow() {
        val r = graph.route(listOf(node(0, 0), node(1, 1), node(2, 2)))!!
        val ann = walk(r, 5.0, Guide(r))
        val far = ann.filterIsInstance<Announcement.Far>()
        val now = ann.filterIsInstance<Announcement.Now>()
        assertEquals(r.junctions.size, now.size)
        assertEquals(r.junctions.size, far.size)
        assertEquals(r.junctions.map { it.turn }, now.map { it.turn })
        assertTrue(ann.last() is Announcement.Arrived)
        // Waarschuwing komt altijd voor het bijbehorende "nu".
        ann.forEachIndexed { i, a -> if (a is Announcement.Now) assertTrue(ann.subList(0, i).any { it is Announcement.Far }) }
    }

    @Test fun fasterSpeedWarnsEarlier() {
        val r = graph.route(listOf(node(0, 0), node(0, 2)))!!
        fun firstFarDistance(speed: Double) =
            walk(r, speed, Guide(r)).filterIsInstance<Announcement.Far>().first().distanceM
        assertTrue(firstFarDistance(12.0) > firstFarDistance(3.0))
    }

    @Test fun offRouteIsReportedOnce() {
        val r = graph.route(listOf(node(0, 0), node(0, 2)))!!
        val g = Guide(r)
        val away = LatLon(node(0, 0).lat + 0.002, node(0, 0).lon)
        assertEquals(listOf(Announcement.OffRoute), g.onPosition(away, 5.0))
        assertTrue(g.onPosition(away, 5.0).isEmpty())
    }

    @Test fun diagonalBranchGivesExactAngle() {
        // Y-splitsing op 50 graden noorderbreedte: invoer vanuit het zuiden, takken naar NO en NW.
        val k = 1 / Math.cos(Math.toRadians(50.0))
        val j = LatLon(50.0, 4.0)
        val south = LatLon(49.999, 4.0)
        val ne = LatLon(50.001, 4.0 + 0.001 * k)
        val nw = LatLon(50.001, 4.0 - 0.001 * k)
        val g = RoadGraph.fromLines(listOf("a" to listOf(south, j, ne), "b" to listOf(j, nw)))
        val r = g.route(listOf(south, ne))!!
        assertEquals(1, r.junctions.size)
        assertEquals(45.0, r.junctions[0].angleDeg, 1.0)
        assertEquals(Turn.SLIGHT_RIGHT, r.junctions[0].turn)
        val r2 = g.route(listOf(south, nw))!!
        assertEquals(-45.0, r2.junctions[0].angleDeg, 1.0)
    }
}
