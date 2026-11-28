package nl.example.skimap.wear.nav

import nl.example.skimap.shared.Announcement
import nl.example.skimap.shared.Turn

/**
 * Trilcode, zodat je het met handschoenen en helm voelt zonder te kijken:
 *  - rechtdoor: 1 lange trilling
 *  - links: 2 korte
 *  - rechts: 3 korte
 *  - scherpe bocht: het patroon twee keer
 *  - waarschuwing vooraf: 1 heel zachte, korte tik
 *  - van de route af: 3 middellange
 *  - aangekomen: kort, dan lang
 */
object HapticPatterns {
    const val SHORT = 100L
    const val MEDIUM = 250L
    const val LONG = 600L
    const val GAP = 130L
    const val PAUSE = 450L
    const val TICK = 40L

    fun forAnnouncement(a: Announcement): LongArray = when (a) {
        is Announcement.Now -> forTurn(a.turn)
        is Announcement.Far -> pulses(TICK)
        Announcement.OffRoute -> pulses(MEDIUM, MEDIUM, MEDIUM)
        Announcement.Arrived -> pulses(SHORT, LONG)
    }

    fun forTurn(t: Turn): LongArray = when (t) {
        Turn.STRAIGHT -> pulses(LONG)
        Turn.SLIGHT_LEFT, Turn.LEFT -> pulses(SHORT, SHORT)
        Turn.SLIGHT_RIGHT, Turn.RIGHT -> pulses(SHORT, SHORT, SHORT)
        Turn.SHARP_LEFT -> pulses(SHORT, SHORT, pauseBefore = true, again = listOf(SHORT, SHORT))
        Turn.SHARP_RIGHT -> pulses(SHORT, SHORT, SHORT, pauseBefore = true, again = listOf(SHORT, SHORT, SHORT))
    }

    /** Waveform-formaat van Android: [wacht, aan, uit, aan, ...]. */
    private fun pulses(vararg on: Long, pauseBefore: Boolean = false, again: List<Long> = emptyList()): LongArray {
        val out = ArrayList<Long>()
        out += 0L
        on.forEachIndexed { i, d -> if (i > 0) out += GAP; out += d }
        if (pauseBefore) {
            out += PAUSE
            again.forEachIndexed { i, d -> if (i > 0) out += GAP; out += d }
        }
        return out.toLongArray()
    }
}
