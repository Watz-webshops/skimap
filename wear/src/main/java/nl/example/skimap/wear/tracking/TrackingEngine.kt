package nl.example.skimap.wear.tracking

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

enum class RunMode { NONE, LIVE, SIM }

/** Proces-brede houder van de lopende registratie. UI en service delen dezelfde state. */
object TrackingEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var tracker = SkiTracker()

    private val _stats = MutableStateFlow(TrackStats())
    val stats: StateFlow<TrackStats> = _stats.asStateFlow()

    private val _mode = MutableStateFlow(RunMode.NONE)
    val mode: StateFlow<RunMode> = _mode.asStateFlow()

    @Synchronized
    fun start(source: Flow<TrackSample>, mode: RunMode) {
        job?.cancel()
        tracker = SkiTracker()
        _stats.value = TrackStats()
        _mode.value = mode
        val t = tracker
        job = scope.launch {
            source
                .onCompletion { _stats.value = t.finish() }
                .collect { _stats.value = t.onSample(it) }
            // Simulatie loopt af: de stats blijven staan, modus terug naar NONE.
            _mode.value = RunMode.NONE
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        _stats.value = tracker.finish()
        _mode.value = RunMode.NONE
    }

    /** Wist het eindresultaat zodat het startscherm terugkomt. */
    fun reset() {
        _stats.value = TrackStats()
    }
}
