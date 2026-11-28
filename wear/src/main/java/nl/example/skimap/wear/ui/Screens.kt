package nl.example.skimap.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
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
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import nl.example.skimap.wear.R
import nl.example.skimap.wear.tracking.Phase
import nl.example.skimap.wear.tracking.TrackStats
import java.util.Locale

@Composable
fun SkiMapTheme(content: @Composable () -> Unit) = MaterialTheme(content = content)

@Composable
fun HomeScreen(simSpeed: Int, onStart: () -> Unit, onSimulate: () -> Unit, onNavDemo: () -> Unit) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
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
    ScalingLazyColumn(
        modifier = Modifier.fillMaxWidth(),
        state = rememberScalingLazyListState(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
    ScalingLazyColumn(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
    Canvas(Modifier.size(110.dp)) {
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
    Canvas(Modifier.size(90.dp)) {
        val w = size.width
        drawLine(color, Offset(w * 0.2f, w * 0.2f), Offset(w * 0.8f, w * 0.8f), strokeWidth = w * 0.14f)
        drawLine(color, Offset(w * 0.8f, w * 0.2f), Offset(w * 0.2f, w * 0.8f), strokeWidth = w * 0.14f)
    }
}

@Composable
private fun CheckView(color: Color) {
    Canvas(Modifier.size(90.dp)) {
        val w = size.width
        drawLine(color, Offset(w * 0.15f, w * 0.55f), Offset(w * 0.4f, w * 0.8f), strokeWidth = w * 0.14f)
        drawLine(color, Offset(w * 0.4f, w * 0.8f), Offset(w * 0.85f, w * 0.22f), strokeWidth = w * 0.14f)
    }
}
