package nl.example.skimap.shared

data class Destination(
    val id: String,
    val label: String,
    /** "lift" voor het dalstation van een lift, anders de POI-categorie. */
    val category: String,
    val position: LatLon,
)

data class ReachableDestination(val destination: Destination, val route: RouteResult)

object Destinations {
    /** Alle mogelijke doelen: voorzieningen en het dalstation van elke lift. */
    fun all(pkg: MapPackage): List<Destination> =
        pkg.pois.map { Destination(it.id, it.name ?: it.category, it.category, LatLon(it.lat, it.lon)) } +
            pkg.lifts.filter { it.points.isNotEmpty() }.map {
                Destination(it.id, it.name ?: it.type ?: "lift", "lift", LatLon(it.points[0][0], it.points[0][1]))
            }

    /**
     * Doelen die nu bereikbaar zijn vanaf [from], alleen via pistes (naar beneden) en open liften (omhoog),
     * dichtstbijzijnde eerst. Met [maxDifficulty] mijd je moeilijkere pistes (bijvoorbeeld alleen blauw). Een doel verder dan [maxSnapM] van een piste of lift valt af.
     */
    fun reachable(
        pkg: MapPackage, from: LatLon, closedLiftIds: Set<String> = emptySet(), maxSnapM: Double = 100.0,
        maxDifficulty: Difficulty? = null, avoidColors: Set<String> = emptySet(),
    ): List<ReachableDestination> {
        val graph = RoadGraph.fromPackage(pkg, closedLiftIds, maxDifficulty, avoidColors)
        val start = (graph.resolveStart(StartPoint.CurrentLocation(from)) as? StartResult.Ok)?.snap?.point
            ?: return emptyList()
        return all(pkg).mapNotNull { d ->
            if (d.category == "lift" && d.id in closedLiftIds) return@mapNotNull null
            val snap = graph.snap(d.position)?.takeIf { it.distanceM <= maxSnapM } ?: return@mapNotNull null
            graph.route(listOf(start, snap.point))?.let { ReachableDestination(d, it) }
        }.sortedBy { it.route.lengthM }
    }
}
