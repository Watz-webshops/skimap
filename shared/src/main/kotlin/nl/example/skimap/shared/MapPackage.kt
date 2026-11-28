package nl.example.skimap.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Kaartpakket versie 1. Punten zijn [lat, lon, ele]. */
@Serializable
data class MapPackage(
    val version: Int,
    val areaId: String,
    val name: String,
    /** [minLon, minLat, maxLon, maxLat] */
    val bbox: List<Double>,
    val generated: String,
    val attribution: String,
    val pistes: List<Piste> = emptyList(),
    val lifts: List<Lift> = emptyList(),
    /** Voorzieningen: horeca, toiletten, EHBO enzovoort. */
    val pois: List<Poi> = emptyList(),
    /** Gewone straten. Alleen voor testpakketten en later voor wandelroutes naar de lift. */
    val streets: List<Street> = emptyList(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): MapPackage = json.decodeFromString(serializer(), text).also {
            require(it.version == 1) { "Onbekende pakketversie ${it.version}" }
        }
    }
}

@Serializable
data class Piste(
    val id: String, val name: String? = null, val ref: String? = null,
    val difficulty: String? = null, val points: List<List<Double>>,
)

@Serializable
data class Lift(
    val id: String, val name: String? = null, val type: String? = null,
    val points: List<List<Double>>,
)

@Serializable
data class Street(
    val id: String, val name: String? = null, val points: List<List<Double>>,
)

@Serializable
data class Poi(
    val id: String, val name: String? = null,
    /** Bijvoorbeeld restaurant, cafe, toilets, first_aid, ticket_office. */
    val category: String,
    val lat: Double, val lon: Double, val ele: Double? = null,
)

/** Moeilijkheid van een piste, van makkelijk naar moeilijk. In Europa: blauw, rood, zwart. */
enum class Difficulty(val osm: String, val colorName: String) {
    NOVICE("novice", "green"),
    EASY("easy", "blue"),
    INTERMEDIATE("intermediate", "red"),
    ADVANCED("advanced", "black"),
    EXPERT("expert", "black"),
    FREERIDE("freeride", "black"),
    EXTREME("extreme", "black");

    companion object {
        /** Onbekende of ontbrekende moeilijkheid geeft null: zo'n piste blijft altijd toegestaan. */
        fun parse(osm: String?): Difficulty? = entries.firstOrNull { it.osm == osm }
    }
}
