package nl.example.skimap.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import nl.example.skimap.shared.Announcement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.ToggleChip
import androidx.wear.compose.material.ToggleChipDefaults
import androidx.wear.compose.material.Text
import nl.example.skimap.shared.ReachableDestination
import nl.example.skimap.wear.R
import nl.example.skimap.wear.nav.Area
import nl.example.skimap.wear.tracking.Phase
import nl.example.skimap.wear.tracking.TrackStats
import java.util.Locale

@Composable
fun SkiMapTheme(content: @Composable () -> Unit) = MaterialTheme(content = content)

/**
 * Lijst die zich aanpast aan schermmaat en vorm: marges als percentage van de breedte
 * (ronde schermen hebben meer nodig), eerste item gecentreerd, tijd en scrollindicator.
 */
@Composable
private fun AdaptiveList(
    showTime: Boolean = true,
    content: ScalingLazyListScope.() -> Unit,
) {
    val config = LocalConfiguration.current
    val round = config.isScreenRound
    val w = config.screenWidthDp.toFloat()
    val h = config.screenHeightDp.toFloat()
    val horizontal = (if (round) 0.094f else 0.04f) * w
    val top = (if (showTime) (if (round) 0.21f else 0.14f) else (if (round) 0.12f else 0.04f)) * h
    val bottom = (if (round) 0.20f else 0.06f) * h
    val state = rememberScalingLazyListState()
    Scaffold(
        timeText = { if (showTime) TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = state) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth(),
            state = state,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            contentPadding = PaddingValues(start = horizontal.dp, end = horizontal.dp, top = top.dp, bottom = bottom.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
fun HomeScreen(
    simSpeed: Int, onStart: () -> Unit, onSimulate: () -> Unit, onNavDemo: () -> Unit,
    onNavigate: () -> Unit, onSettings: () -> Unit,
) {
    AdaptiveList {
        item {
            Chip(
                modifier = Modifier.fillMaxWidth(),
                onClick = onStart,
                label = { Text(stringResource(R.string.start), fontSize = 22.sp) },
            )
        }
        item {
            Chip(
                modifier = Modifier.fillMaxWidth(),
                onClick = onNavigate,
                colors = ChipDefaults.secondaryChipColors(),
                label = { Text(stringResource(R.string.navigate)) },
            )
        }
        item {
            Chip(
                modifier = Modifier.fillMaxWidth(),
                onClick = onSimulate,
                colors = ChipDefaults.secondaryChipColors(),
                label = { Text(stringResource(R.string.simulation, simSpeed)) },
            )
        }
        item {
            Chip(
                modifier = Modifier.fillMaxWidth(),
                onClick = onNavDemo,
                colors = ChipDefaults.secondaryChipColors(),
                label = { Text(stringResource(R.string.nav_demo)) },
            )
        }
        item {
            Chip(
                modifier = Modifier.fillMaxWidth(),
                onClick = onSettings,
                colors = ChipDefaults.secondaryChipColors(),
                label = { Text(stringResource(R.string.settings)) },
            )
        }
    }
}

@Composable
fun TrackingScreen(stats: TrackStats, simulated: Boolean, running: Boolean, onStop: () -> Unit) {
    val phaseColor = when (stats.phase) {
        Phase.DESCENT -> Color(0xFF4CAF50)
        Phase.LIFT -> Color(0xFF42A5F5)
        Phase.IDLE -> Color(0xFFBDBDBD)
    }
    val phaseText = when (stats.phase) {
        Phase.DESCENT -> R.string.phase_descent
        Phase.LIFT -> R.string.phase_lift
        Phase.IDLE -> R.string.phase_idle
    }
    AdaptiveList {
        item {
            Text(
                text = String.format(Locale.getDefault(), "%.0f", stats.speedKmh),
                fontSize = 56.sp, color = Color.White, textAlign = TextAlign.Center,
            )
        }
        item { Text(stringResource(R.string.unit_kmh), fontSize = 14.sp, color = Color.Gray) }
        item { Text(stringResource(phaseText), fontSize = 20.sp, color = phaseColor) }
        if (simulated) item { Text(stringResource(R.string.sim_badge), fontSize = 12.sp, color = Color(0xFFFFB300)) }
        item { Stat(R.string.descents, stats.descents.toString()) }
        item { Stat(R.string.vertical, String.format(Locale.getDefault(), "%.0f m", stats.verticalDownM)) }
        item { Stat(R.string.max_speed, String.format(Locale.getDefault(), "%.0f km/h", stats.maxSpeedKmh)) }
        item { Stat(R.string.distance, String.format(Locale.getDefault(), "%.1f km", stats.distanceM / 1000)) }
        item { Stat(R.string.altitude, String.format(Locale.getDefault(), "%.0f m", stats.altitudeM)) }
        item { Stat(R.string.time, formatElapsed(stats.elapsedMs)) }
        item {
            Button(
                onClick = onStop,
                colors = ButtonDefaults.secondaryButtonColors(),
            ) { Text(stringResource(R.string.stop)) }
        }
    }
}

@Composable
private fun Stat(label: Int, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(label), fontSize = 12.sp, color = Color.Gray)
        Text(value, fontSize = 22.sp, color = Color.White)
    }
}

private fun formatElapsed(ms: Long): String {
    val s = ms / 1000
    return String.format(Locale.getDefault(), "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
}



@Composable
fun NavDemoScreen(announcement: Announcement?, onStop: () -> Unit) {
    val amber = Color(0xFFFFB300); val green = Color(0xFF4CAF50); val red = Color(0xFFE53935)
    AdaptiveList(showTime = false) {
        item {
            when (announcement) {
                is Announcement.Far -> SignView(announcement.angleDeg.toFloat(), amber)
                is Announcement.Now -> SignView(announcement.angleDeg.toFloat(), green)
                Announcement.OffRoute -> CrossView(red)
                Announcement.Arrived -> CheckView(green)
                null -> Unit
            }
        }
        if (announcement is Announcement.Far) {
            item { Text("${announcement.distanceM} m", fontSize = 28.sp, color = Color.White) }
        }
        item { Button(onClick = onStop, colors = ButtonDefaults.secondaryButtonColors()) { Text(stringResource(R.string.stop)) } }
    }
}

@Composable
private fun SignView(angle: Float, color: Color) {
    Canvas(Modifier.size(signSize())) {
        rotate(angle) {
            val w = size.width; val h = size.height
            drawLine(color, Offset(w / 2, h * 0.92f), Offset(w / 2, h * 0.4f), strokeWidth = w * 0.16f)
            val head = Path().apply {
                moveTo(w / 2, h * 0.06f); lineTo(w * 0.2f, h * 0.46f); lineTo(w * 0.8f, h * 0.46f); close()
            }
            drawPath(head, color)
        }
    }
}

@Composable
private fun CrossView(color: Color) {
    Canvas(Modifier.size(signSize() * 0.8f)) {
        val w = size.width
        drawLine(color, Offset(w * 0.2f, w * 0.2f), Offset(w * 0.8f, w * 0.8f), strokeWidth = w * 0.14f)
        drawLine(color, Offset(w * 0.8f, w * 0.2f), Offset(w * 0.2f, w * 0.8f), strokeWidth = w * 0.14f)
    }
}

@Composable
private fun CheckView(color: Color) {
    Canvas(Modifier.size(signSize() * 0.8f)) {
        val w = size.width
        drawLine(color, Offset(w * 0.15f, w * 0.55f), Offset(w * 0.4f, w * 0.8f), strokeWidth = w * 0.14f)
        drawLine(color, Offset(w * 0.4f, w * 0.8f), Offset(w * 0.85f, w * 0.22f), strokeWidth = w * 0.14f)
    }
}

/** Pijl en symbolen: ongeveer 45% van de schermbreedte, begrensd voor kleine en grote schermen. */
@Composable
private fun signSize(): Dp = (LocalConfiguration.current.screenWidthDp * 0.45f).coerceIn(80f, 140f).dp

@Composable
private fun levelName(level: Area.Level): String = stringResource(
    when (level) {
        Area.Level.BLUE -> R.string.level_blue
        Area.Level.RED -> R.string.level_red
        Area.Level.BLACK -> R.string.level_black
    },
)

@Composable
private fun levelColor(level: Area.Level): Color = when (level) {
    Area.Level.BLUE -> Color(0xFF42A5F5)
    Area.Level.RED -> Color(0xFFE53935)
    Area.Level.BLACK -> Color(0xFFBDBDBD)
}

@Composable
private fun categoryName(category: String): String = stringResource(
    when (category) {
        "lift" -> R.string.cat_lift
        "restaurant" -> R.string.cat_restaurant
        "cafe" -> R.string.cat_cafe
        "toilets" -> R.string.cat_toilets
        else -> R.string.cat_other
    },
)

/** Doelkeuze: tik op de bovenste knop om de maximale pistekleur te wisselen, kies dan een doel. */
@Composable
fun DestinationScreen(
    level: Area.Level, onLevel: (Area.Level) -> Unit,
    items: List<ReachableDestination>?, onPick: (ReachableDestination) -> Unit,
) {
    AdaptiveList {
        item {
            Chip(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onLevel(level.next()) },
                colors = ChipDefaults.secondaryChipColors(),
                label = { Text(stringResource(R.string.max_level, levelName(level)), color = levelColor(level)) },
            )
        }
        item { Text(stringResource(R.string.start_test), fontSize = 11.sp, color = Color.Gray, textAlign = TextAlign.Center) }
        when {
            items == null -> item { Text(stringResource(R.string.destinations_loading), color = Color.Gray) }
            items.isEmpty() -> item { Text(stringResource(R.string.destinations_none), color = Color.Gray) }
            else -> items.forEach { r ->
                item {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onPick(r) },
                        label = { Text(r.destination.label, maxLines = 2) },
                        secondaryLabel = {
                            Text("${categoryName(r.destination.category)}, ${r.route.lengthM.toInt()} m")
                        },
                    )
                }
            }
        }
    }
}

/** Instellingen: favoriete pistekleur (beginwaarde in de doelkeuze) en kleuren die je wilt vermijden. */
@Composable
fun SettingsScreen(
    favorite: Area.Level, onFavorite: (Area.Level) -> Unit,
    avoided: Set<Area.Level>, onAvoid: (Area.Level, Boolean) -> Unit,
) {
    AdaptiveList {
        item { Text(stringResource(R.string.favorite_level), fontSize = 14.sp, color = Color.Gray, textAlign = TextAlign.Center) }
        Area.Level.entries.forEach { l ->
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onFavorite(l) },
                    colors = if (l == favorite) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors(),
                    label = { Text(levelName(l), color = if (l == favorite) Color.Unspecified else levelColor(l)) },
                )
            }
        }
        item { Text(stringResource(R.string.avoid_level), fontSize = 14.sp, color = Color.Gray, textAlign = TextAlign.Center) }
        Area.Level.entries.forEach { l ->
            item {
                val on = l in avoided
                ToggleChip(
                    modifier = Modifier.fillMaxWidth(),
                    checked = on,
                    onCheckedChange = { onAvoid(l, it) },
                    label = { Text(levelName(l), color = levelColor(l)) },
                    toggleControl = { Icon(imageVector = ToggleChipDefaults.switchIcon(on), contentDescription = null) },
                )
            }
        }
    }
}
