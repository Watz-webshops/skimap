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

    @Test fun midSlopeReachesTopOnlyByGoingDownAndTakingTheLift() {
        val r = Destinations.reachable(pkg, LatLon(0.005, 6.0)).associateBy { it.destination.id }
        assertTrue("hut-mid" in r && "l" in r && "hut-top" in r)
        assertTrue("far" !in r)
        // Naar de top: eerst 0,005 graden (~556 m) af en dan de lift van ~1112 m omhoog.
        assertEquals(556.0 + 1112.0, r.getValue("hut-top").route.lengthM, 20.0)
    }

    @Test fun pisteCannotBeClimbed() {
        // Vanaf het dal met gesloten lift kun je niet omhoog langs de piste.
        val r = ids(0.0, setOf("l"))
        assertTrue("hut-mid" !in r && "hut-top" !in r)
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

    @Test fun difficultyLimitAvoidsHarderPistes() {
        // Twee pistes van top naar dal: een zwarte rechtdoor en een blauwe omweg. Hut aan de zwarte piste.
        fun p(lat: Double, lon: Double) = listOf(lat, lon, 0.0)
        val two = pkg.copy(
            pistes = listOf(
                Piste("black", difficulty = "advanced", points = listOf(p(0.010, 6.0), p(0.005, 6.0), p(0.0, 6.0))),
                Piste("blue", difficulty = "easy", points = listOf(p(0.010, 6.0), p(0.005, 6.01), p(0.0, 6.0))),
            ),
            pois = listOf(Poi("black-hut", "Zwarte hut", "restaurant", 0.005, 6.0)),
        )
        val top = LatLon(0.010, 6.0)
        assertTrue(Destinations.reachable(two, top).any { it.destination.id == "black-hut" })
        assertTrue(Destinations.reachable(two, top, maxDifficulty = Difficulty.EASY).none { it.destination.id == "black-hut" })
        // Het dal blijft bereikbaar via de blauwe piste.
        assertTrue(Destinations.reachable(two, top, maxDifficulty = Difficulty.EASY).any { it.destination.id == "l" })
    }

    @Test fun liftStationNextToPisteIsConnected() {
        // Liftstation 12 m naast de piste, niet op een gedeeld punt.
        val off = 12 / 111_320.0
        val gap = pkg.copy(
            lifts = listOf(Lift("l", "Lift", points = listOf(listOf(0.0, 6.0 + off, 0.0), listOf(0.010, 6.0 + off, 0.0)))),
            pistes = listOf(Piste("p", points = listOf(listOf(0.010, 6.0, 0.0), listOf(0.0, 6.0, 0.0)))),
            pois = listOf(Poi("top", "Top", "restaurant", 0.010, 6.0)),
        )
        val r = Destinations.reachable(gap, LatLon(0.004, 6.0)).map { it.destination.id }
        assertTrue("top" in r)
    }

    @Test fun extremeIsHarderThanBlue() {
        assertTrue(Difficulty.parse("extreme")!! > Difficulty.EASY)
        assertTrue(Difficulty.parse("freeride")!! > Difficulty.INTERMEDIATE)
    }

    @Test fun avoidedColourIsNotUsedEvenWhenBelowMax() {
        fun p(lat: Double, lon: Double) = listOf(lat, lon, 0.0)
        val two = pkg.copy(
            pistes = listOf(
                Piste("red", difficulty = "intermediate", points = listOf(p(0.010, 6.0), p(0.005, 6.0), p(0.0, 6.0))),
                Piste("blue", difficulty = "easy", points = listOf(p(0.010, 6.0), p(0.005, 6.01), p(0.0, 6.0))),
            ),
            pois = listOf(Poi("red-hut", "Rode hut", "restaurant", 0.005, 6.0)),
        )
        val top = LatLon(0.010, 6.0)
        assertTrue(Destinations.reachable(two, top, avoidColors = setOf("blue")).any { it.destination.id == "red-hut" })
        assertTrue(Destinations.reachable(two, top, avoidColors = setOf("red")).none { it.destination.id == "red-hut" })
    }
}
