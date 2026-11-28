package nl.example.skimap.wear.nav

import nl.example.skimap.shared.Announcement
import nl.example.skimap.shared.Turn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticPatternsTest {
    /** Aantal trillingen = de "aan"-posities (oneven indexen) in het waveform-patroon. */
    private fun count(p: LongArray) = p.indices.count { it % 2 == 1 }

    @Test fun straightIsOneLongPulse() {
        val p = HapticPatterns.forTurn(Turn.STRAIGHT)
        assertEquals(1, count(p))
        assertEquals(HapticPatterns.LONG, p[1])
    }

    @Test fun leftIsTwoShortAndRightIsThreeShort() {
        assertEquals(2, count(HapticPatterns.forTurn(Turn.LEFT)))
        assertEquals(3, count(HapticPatterns.forTurn(Turn.RIGHT)))
    }

    @Test fun sharpTurnRepeatsPattern() {
        assertEquals(4, count(HapticPatterns.forTurn(Turn.SHARP_LEFT)))
        assertEquals(6, count(HapticPatterns.forTurn(Turn.SHARP_RIGHT)))
    }

    @Test fun codesAreDistinct() {
        val all = listOf(
            HapticPatterns.forTurn(Turn.STRAIGHT).toList(),
            HapticPatterns.forTurn(Turn.LEFT).toList(),
            HapticPatterns.forTurn(Turn.RIGHT).toList(),
            HapticPatterns.forAnnouncement(Announcement.OffRoute).toList(),
            HapticPatterns.forAnnouncement(Announcement.Arrived).toList(),
        )
        assertEquals(all.size, all.toSet().size)
    }

    @Test fun warningIsGentlerThanNow() {
        val far = HapticPatterns.forAnnouncement(Announcement.Far(Turn.LEFT, 80, -90.0))
        val now = HapticPatterns.forAnnouncement(Announcement.Now(Turn.LEFT, -90.0))
        assertTrue(far.sum() < now.sum())
        assertNotEquals(far.toList(), now.toList())
    }
}
