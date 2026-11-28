package nl.example.skimap.wear.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiTrackerTest {
    private fun run(laps: Int): TrackStats {
        val tracker = SkiTracker()
        SyntheticTrack.generate(laps).forEach { tracker.onSample(it) }
        return tracker.finish()
    }

    @Test fun countsOneDescentPerLap() {
        assertEquals(3, run(3).descents)
    }

    @Test fun flatSectionDoesNotSplitDescent() {
        assertEquals(1, run(1).descents)
    }

    @Test fun verticalAndSpeedAreRealistic() {
        val s = run(3)
        assertTrue("vertical ${s.verticalDownM}", s.verticalDownM in 1000.0..1300.0)
        assertTrue("max ${s.maxSpeedKmh}", s.maxSpeedKmh in 30.0..45.0)
        assertTrue("dist ${s.distanceM}", s.distanceM > 3 * 1500)
    }

    @Test fun ignoresBadAccuracy() {
        val tracker = SkiTracker()
        val a = tracker.onSample(TrackSample(0, 47.0, 10.0, 1000.0))
        val b = tracker.onSample(TrackSample(1000, 48.0, 11.0, 2000.0, accuracyM = 200f))
        assertEquals(a, b)
    }
}
