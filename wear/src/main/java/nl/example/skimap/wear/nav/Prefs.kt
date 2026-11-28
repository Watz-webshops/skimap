package nl.example.skimap.wear.nav

import android.content.Context

/** Instellingen van de gebruiker, lokaal op de watch. */
object Prefs {
    private const val FILE = "skimap"
    private const val KEY_LEVEL = "favorite_level"

    fun favoriteLevel(context: Context): Area.Level = runCatching {
        Area.Level.valueOf(
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_LEVEL, null) ?: return@runCatching Area.Level.RED,
        )
    }.getOrDefault(Area.Level.RED)

    fun setFavoriteLevel(context: Context, level: Area.Level) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_LEVEL, level.name).apply()
    }

    private const val KEY_AVOID = "avoid_levels"

    /** Kleuren om te vermijden, als namen uit [Area.Level]. Standaard niets. */
    fun avoidedLevels(context: Context): Set<Area.Level> =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getStringSet(KEY_AVOID, emptySet())!!
            .mapNotNull { runCatching { Area.Level.valueOf(it) }.getOrNull() }.toSet()

    fun setAvoidedLevels(context: Context, levels: Set<Area.Level>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_AVOID, levels.map { it.name }.toSet()).apply()
    }
}
