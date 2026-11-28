package nl.example.skimap.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadGraphTest {
    private val pkg = MapPackage.parse(javaClass.getResource("/test-raster.json")!!.readText())
    private val graph = RoadGraph.fromStreets(pkg)
    private fun node(r: Int, c: Int): LatLon {
        val s = pkg.streets.first { it.id == "test-ew-$r" }.points[c]
        return LatLon(s[0], s[1])
    }

    @Test fun parsesPackage() {
        assertEquals(6, pkg.streets.size)
        assertEquals("test-raster", pkg.areaId)
    }

    @Test fun currentLocationSnapsToNearestStreet() {
        // 20 m naast de straat tussen (0,0) en (0,1): GPS-ruis.
        val gps = LatLon(node(0, 0).lat - 20 / 111_320.0, (node(0, 0).lon + node(0, 1).lon) / 2)
        val r = graph.resolveStart(StartPoint.CurrentLocation(gps))
        assertTrue(r is StartResult.Ok)
        assertEquals(20.0, (r as StartResult.Ok).snap.distanceM, 1.0)
    }

    @Test fun farLocationIsRejected() {
        val far = LatLon(node(0, 0).lat + 0.01, node(0, 0).lon)
        assertTrue(graph.resolveStart(StartPoint.CurrentLocation(far)) is StartResult.TooFar)
    }

    @Test fun routesFromCurrentLocationToEnd() {
        val gps = LatLon(node(0, 0).lat - 10 / 111_320.0, node(0, 0).lon)
        val start = (graph.resolveStart(StartPoint.CurrentLocation(gps)) as StartResult.Ok).snap.point
        val route = graph.route(listOf(start, node(2, 2)))
        assertNotNull(route)
        // Manhattan-afstand 4 blokken van 150 m, mits startpunt op (0,0) valt.
        assertEquals(600.0, route!!.lengthM, 15.0)
    }

    @Test fun viaStopForcesDetour() {
        val direct = graph.route(listOf(node(0, 0), node(0, 2)))!!.lengthM
        val via = graph.route(listOf(node(0, 0), node(2, 0), node(0, 2)))!!.lengthM
        assertTrue(via > direct + 400)
    }
}
