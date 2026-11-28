package nl.example.skimap.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationsTest {
    // Piste P loopt van top (0.010) naar dal (0.000) langs lon 6.0; lift L loopt van dal naar top.
    private fun pt(lat: Double) = listOf(lat, 6.0, 1000.0 + lat * 10000)
    private val pkg = MapPackage(
        version = 1, areaId = "t", name = "t", bbox = listOf(5.9, -0.1, 6.1, 0.1), generated = "", attribution = "",
        pistes = listOf(Piste("p", points = listOf(pt(0.010), pt(0.005), pt(0.0)))),
        lifts = listOf(Lift("l", "Lift", points = listOf(pt(0.0), pt(0.010)))),
        pois = listOf(
            Poi("hut-top", "Top hut", "restaurant", 0.010, 6.0),
            Poi("hut-mid", "Mid hut", "restaurant", 0.005, 6.0),
            Poi("far", "Far", "toilets", 0.05, 6.0),
        ),
    )
    private val ids = { from: Double, closed: Set<String> ->
        Destinations.reachable(pkg, LatLon(from, 6.0), closed).map { it.destination.id }
    }

    @Test fun midSlopeReachesDownhillOnlyAndUpViaLiftIsImpossible() {
        // Midden op de piste: alleen verder naar beneden (dal, lift-dalstation, mid hut). Top is niet bereikbaar.
        val r = ids(0.005, emptySet())
        assertTrue("hut-mid" in r && "l" in r)
        assertTrue("hut-top" !in r)
        assertTrue("far" !in r)
    }

    @Test fun bottomReachesTopViaLift() {
        val r = ids(0.0, emptySet())
        assertTrue("hut-top" in r)
        assertEquals("l", r.first())
    }

    @Test fun closedLiftCutsOffTop() {
        val r = ids(0.0, setOf("l"))
        assertTrue("hut-top" !in r && "l" !in r)
    }
}
