package nl.example.skimap.wear

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import nl.example.skimap.shared.Destinations
import nl.example.skimap.shared.ReachableDestination
import nl.example.skimap.wear.nav.Area
import nl.example.skimap.wear.nav.Prefs
import nl.example.skimap.wear.ui.DestinationScreen
import nl.example.skimap.wear.ui.SettingsScreen
import kotlinx.coroutines.launch
import nl.example.skimap.shared.Announcement
import nl.example.skimap.wear.nav.NavDemo
import nl.example.skimap.wear.nav.VoiceGuide
import nl.example.skimap.wear.ui.NavDemoScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import nl.example.skimap.wear.tracking.RunMode
import nl.example.skimap.wear.tracking.SyntheticTrack
import nl.example.skimap.wear.tracking.TrackingEngine
import nl.example.skimap.wear.tracking.TrackingService
import nl.example.skimap.wear.tracking.replayTrackSource
import nl.example.skimap.wear.ui.HomeScreen
import nl.example.skimap.wear.ui.SkiMapTheme
import nl.example.skimap.wear.ui.TrackingScreen

const val SIM_SPEED = 20

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SkiMapTheme { App() } }
    }
}

@Composable
private fun App() {
    val context = LocalContext.current
    val mode by TrackingEngine.mode.collectAsState()
    val stats by TrackingEngine.stats.collectAsState()

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.start(context)
    }

    // Na een afgelopen simulatie blijft het eindresultaat zichtbaar tot de gebruiker terugkeert.
    val scope = rememberCoroutineScope()
    val voice = remember { VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    var demoActive by remember { mutableStateOf(false) }
    var demoAnn by remember { mutableStateOf<Announcement?>(null) }
    var demoJob by remember { mutableStateOf<Job?>(null) }

    var destOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var favorite by remember { mutableStateOf(Prefs.favoriteLevel(context)) }
    var avoided by remember { mutableStateOf(Prefs.avoidedLevels(context)) }
    var level by remember { mutableStateOf(favorite) }
    val area = remember { runCatching { Area.load(context) }.getOrNull() }
    var items by remember { mutableStateOf<List<ReachableDestination>?>(null) }
    LaunchedEffect(destOpen, level, avoided) {
        if (destOpen) {
            items = null
            items = withContext(Dispatchers.Default) {
                val start = area?.let { Area.testStart(it) }
                if (area == null || start == null) emptyList()
                else Destinations.reachable(
                    area, start, maxDifficulty = level.maxDifficulty,
                    avoidColors = avoided.map { it.colorName }.toSet(),
                )
            }
        }
    }

    val showTracking = mode != RunMode.NONE || stats.elapsedMs > 0

    if (settingsOpen) {
        BackHandler { settingsOpen = false }
        SettingsScreen(
            favorite = favorite,
            onFavorite = { favorite = it; level = it; Prefs.setFavoriteLevel(context, it) },
            avoided = avoided,
            onAvoid = { l, on ->
                avoided = if (on) avoided + l else avoided - l
                Prefs.setAvoidedLevels(context, avoided)
            },
        )
    } else if (destOpen && !demoActive) {
        BackHandler { destOpen = false }
        DestinationScreen(
            level = level, onLevel = { level = it }, items = items,
            onPick = { r ->
                demoActive = true
                demoJob = scope.launch { NavDemo.follow(r.route, voice) { demoAnn = it } }
            },
        )
    } else if (demoActive) {
        NavDemoScreen(
            announcement = demoAnn,
            onStop = { demoJob?.cancel(); demoActive = false; demoAnn = null },
        )
    } else if (showTracking) {
        TrackingScreen(
            stats = stats,
            simulated = mode == RunMode.SIM,
            running = mode != RunMode.NONE,
            onStop = {
                if (mode == RunMode.LIVE) TrackingService.stop(context) else TrackingEngine.stop()
                TrackingEngine.reset()
            },
        )
    } else {
        HomeScreen(
            simSpeed = SIM_SPEED,
            onStart = {
                val wanted = arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACTIVITY_RECOGNITION,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
                val missing = wanted.filter {
                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                }
                val locationOk = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                // Al toegestaan: geen dialoog meer, direct starten. Ontbrekende rechten zijn niet nodig voor de GPS.
                if (locationOk) TrackingService.start(context) else permissions.launch(missing.toTypedArray())
            },
            onNavigate = { level = favorite; destOpen = true },
            onSettings = { settingsOpen = true },
            onNavDemo = {
                demoActive = true
                demoJob = scope.launch {
                    NavDemo.run(context, voice) { demoAnn = it }
                }
            },
            onSimulate = {
                TrackingEngine.start(replayTrackSource(SyntheticTrack.generate(3), SIM_SPEED), RunMode.SIM)
            },
        )
    }
}
