package nl.example.skimap.wear.nav

import android.content.Context
import nl.example.skimap.shared.Difficulty
import nl.example.skimap.shared.LatLon
import nl.example.skimap.shared.MapPackage

/** Het kaartpakket van het gebied. Voorlopig een vast bestand in de assets. */
object Area {
    private const val ASSET = "ehrwald.json"

    fun load(context: Context): MapPackage =
        MapPackage.parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })

    /**
     * Startpunt voor testen: het dalstation van de eerste lift. Echte GPS volgt later; binnen
     * heeft de watch geen fix en ligt hij ook niet in het gebied.
     */
    fun testStart(pkg: MapPackage): LatLon? =
        pkg.lifts.firstOrNull { it.points.isNotEmpty() }?.points?.first()?.let { LatLon(it[0], it[1]) }

    /** Keuze van de pistekleur: maximale moeilijkheid. Null betekent alle pistes. */
    enum class Level(val maxDifficulty: Difficulty?) {
        BLUE(Difficulty.EASY), RED(Difficulty.INTERMEDIATE), BLACK(null);

        /** Kleurnaam zoals in [Difficulty.colorName]. */
        val colorName get() = when (this) { BLUE -> "blue"; RED -> "red"; BLACK -> "black" }

        fun next() = entries[(ordinal + 1) % entries.size]
    }
}
