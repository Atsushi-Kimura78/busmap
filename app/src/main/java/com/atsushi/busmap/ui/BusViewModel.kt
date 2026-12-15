package com.atsushi.busmap.ui

import android.util.Log
import com.atsushi.busmap.BuildConfig

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.atsushi.busmap.data.ApproachingBus
import com.atsushi.busmap.data.BusRepository
import com.atsushi.busmap.data.BusStopPole
import com.atsushi.busmap.data.BusVehicle
import com.atsushi.busmap.data.Departure
import com.atsushi.busmap.data.Operator
import com.atsushi.busmap.data.RoutePattern
import com.atsushi.busmap.data.LatLon
import com.atsushi.busmap.data.RouteShape
import com.atsushi.busmap.data.SettingsStore
import com.atsushi.busmap.data.computeApproaching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BusUiState(
    val selectedOperators: Set<Operator> = Operator.values().toSet(),
    val buses: List<BusVehicle> = emptyList(),
    val polesById: Map<String, BusStopPole> = emptyMap(),
    val patternsById: Map<String, RoutePattern> = emptyMap(),
    val loading: Boolean = false,
    val error: String? = null,
    val lastUpdatedEpochMs: Long? = null,
    val favoritePoleIds: List<String> = emptyList(),
    val selectedStopPoleId: String? = null,
    val approaching: List<ApproachingBus> = emptyList(),
    /** Per-operator bus count regardless of selection; null = not loaded yet. */
    val busCounts: Map<Operator, Int?> = emptyMap(),
    val routeShape: RouteShape? = null,
    val departures: List<Departure> = emptyList(),
    val mapFocusPoleId: String? = null,
    val mapFocusSeq: Int = 0
)

class BusViewModel(application: Application) : AndroidViewModel(application) {

    private class OpData(
        var buses: List<BusVehicle> = emptyList(),
        var poles: Map<String, BusStopPole> = emptyMap(),
        var patterns: Map<String, RoutePattern> = emptyMap(),
        var lastUpdated: Long? = null
    )

    private val repository = BusRepository()
    private val settings = SettingsStore(application)

    private val data: Map<Operator, OpData> = Operator.values().associateWith { OpData() }
    private val loading = HashSet<Operator>()
    private val errors = HashMap<Operator, String>()
    private val jobs = HashMap<Operator, Job>()
    private var selectedOps: Set<Operator> = Operator.values().toSet()
    private var selectedStopPoleId: String? = null
    private var routeShape: RouteShape? = null
    private var departures: List<Departure> = emptyList()
    private var routeToken: Long = 0L
    private var mapFocusPoleId: String? = null
    private var mapFocusSeq: Int = 0

    private val _state = MutableStateFlow(BusUiState())
    val state: StateFlow<BusUiState> = _state.asStateFlow()

    init {
        publish()
        selectedOps.forEach { startLoop(it) }
    }

    fun toggleOperator(operator: Operator) {
        if (operator in selectedOps) {
            if (selectedOps.size <= 1) return
            selectedOps = selectedOps - operator
            jobs.remove(operator)?.cancel()
            loading.remove(operator)
            errors.remove(operator)
            val stop = selectedStopPoleId
            if (stop != null && data.getValue(operator).poles.containsKey(stop)) {
                selectedStopPoleId = null
            }
            clearRouteShape()
            publish()
        } else {
            selectedOps = selectedOps + operator
            clearRouteShape()
            publish()
            startLoop(operator)
        }
    }

    fun refresh() {
        selectedOps.forEach { startLoop(it) }
    }


    fun toggleFavorite(poleId: String) {
        val operator = data.values.firstNotNullOfOrNull { it.poles[poleId]?.operator }
            ?: Operator.values().firstOrNull { poleId in settings.favoritePoleIds(it) }
            ?: return
        val isFavorite = poleId in settings.favoritePoleIds(operator)
        settings.setFavorite(operator, poleId, !isFavorite)
        publish()
    }

    fun selectStop(poleId: String?) {
        selectedStopPoleId = poleId
        if (poleId == null) {
            clearRouteShape()
            departures = emptyList()
            publish()
        } else {
            loadTimetable(poleId)
            publish()
        }
    }

    private fun loadTimetable(poleId: String) {
        val pole = data.values.firstNotNullOfOrNull { it.poles[poleId] } ?: return
        departures = emptyList()
        val operator = pole.operator
        val key: String? = if (operator == Operator.TOKYU) BuildConfig.ODPT_CONSUMER_KEY.takeIf { it.isNotBlank() } else null
        if (operator == Operator.TOKYU && key == null) return
        viewModelScope.launch {
            try {
                val all = repository.stopTimetable(operator, poleId, key)
                val now = java.time.LocalTime.now()
                val dow = java.time.LocalDate.now().dayOfWeek
                fun calendarMatches(cal: String?): Boolean {
                    if (cal == null) return true
                    return when (dow) {
                        java.time.DayOfWeek.SATURDAY -> cal.contains("Saturday") || cal.contains("Holiday")
                        java.time.DayOfWeek.SUNDAY -> cal.contains("Holiday") || cal.contains("Sunday")
                        else -> cal.contains("Weekday")
                    }
                }
                val filtered = all.filter { calendarMatches(it.calendar) }
                    .ifEmpty { all }
                departures = filtered
                    .mapNotNull { d ->
                        val parts = d.time.split(":")
                        val h = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                        val m = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                        val mins = (h % 24) * 60 + m
                        val nowMins = now.hour * 60 + now.minute
                        if (mins >= nowMins) mins to d else null
                    }
                    .sortedBy { it.first }
                    .take(3)
                    .map { it.second }
                Log.d("busmap-odpt", "timetable ${operator.name} all=${all.size} next=${departures.map { it.time }}")
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("busmap-odpt", "timetable failed: ${e.message}")
            }
        }
    }

    /** Stop tap (e.g. Tokyu, no realtime buses): select stop and highlight its route like a bus tap. */
    fun onStopRouteSelected(poleId: String) {
        selectedStopPoleId = poleId
        loadTimetable(poleId)
        val pole = data.values.firstNotNullOfOrNull { it.poles[poleId] }
        val patternId = pole?.patternIds?.firstOrNull()
        val token = ++routeToken
        routeShape = null
        publish()
        if (pole == null || patternId == null) return
        val operator = pole.operator
        val key: String? = if (operator == Operator.TOKYU) BuildConfig.ODPT_CONSUMER_KEY.takeIf { it.isNotBlank() } else null
        if (operator == Operator.TOKYU && key == null) return
        viewModelScope.launch {
            try {
                var shape = repository.routeShape(operator, patternId, key)
                if (shape == null || shape.points.size < 2) {
                    // 東急等 ug:region が無い場合はバス停の並びを結んで路線線にする
                    shape = fallbackShape(operator, patternId)
                }
                Log.d("busmap-odpt", "stop route shape ${operator.name} pattern=$patternId points=${shape?.points?.size}")
                if (token == routeToken && shape != null) {
                    routeShape = shape
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("busmap-odpt", "stop route shape failed: ${e.message}")
            }
        }
    }

    fun showStopOnMap(poleId: String) {
        selectedStopPoleId = poleId
        mapFocusPoleId = poleId
        mapFocusSeq++
        publish()
    }

    fun consumeMapFocus() {
        if (mapFocusPoleId == null) return
        mapFocusPoleId = null
        publish()
    }

    fun onBusSelected(bus: BusVehicle?) {
        val token = ++routeToken
        if (routeShape != null) {
            routeShape = null
            publish()
        }
        if (bus == null) return
        val patternId = bus.patternId ?: return
        val operator = bus.operator
        val key: String? = if (operator == Operator.TOKYU) BuildConfig.ODPT_CONSUMER_KEY.takeIf { it.isNotBlank() } else null
        if (operator == Operator.TOKYU && key == null) return
        viewModelScope.launch {
            try {
                val shape = repository.routeShape(operator, patternId, key)
                if (token == routeToken && shape != null) {
                    routeShape = shape
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Card-only fallback: no highlight, no error banner.
            }
        }
    }

    private fun fallbackShape(operator: Operator, patternId: String): RouteShape? {
        val d = data.getValue(operator)
        val pattern = d.patterns[patternId] ?: return null
        val poles = pattern.poleIdsInOrder.mapNotNull { d.poles[it] }
        if (poles.size < 2) return null
        return RouteShape(
            patternId = patternId,
            operator = operator,
            title = pattern.title,
            originName = poles.first().title,
            destinationName = poles.last().title,
            points = poles.map { LatLon(it.lat, it.lon) }
        )
    }

    private fun clearRouteShape() {
        routeToken++
        routeShape = null
    }

    private fun publish() {
        val sel = Operator.values().filter { it in selectedOps }
        val buses = sel.flatMap { data.getValue(it).buses }
        val poles = HashMap<String, BusStopPole>()
        val patterns = HashMap<String, RoutePattern>()
        sel.forEach {
            poles.putAll(data.getValue(it).poles)
            patterns.putAll(data.getValue(it).patterns)
        }
        val favorites = sel.flatMap { settings.favoritePoleIds(it) }.distinct()
        val stop = selectedStopPoleId?.takeIf { poles.containsKey(it) }
        if (stop == null) selectedStopPoleId = null
        val focus = mapFocusPoleId?.takeIf { poles.containsKey(it) }
        if (focus == null) mapFocusPoleId = null
        val approaching = if (stop == null) emptyList() else computeApproaching(stop, buses, patterns, poles)
        val counts: Map<Operator, Int?> = Operator.values().associateWith { op ->
            val d = data.getValue(op)
            if (d.lastUpdated != null) d.buses.size else null
        }
        _state.value = BusUiState(
            selectedOperators = selectedOps,
            buses = buses,
            polesById = poles,
            patternsById = patterns,
            loading = sel.any { it in loading },
            error = sel.firstNotNullOfOrNull { errors[it] },
            lastUpdatedEpochMs = sel.mapNotNull { data.getValue(it).lastUpdated }.maxOrNull(),
            favoritePoleIds = favorites,
            selectedStopPoleId = stop,
            approaching = approaching,
            busCounts = counts,
            routeShape = routeShape,
            departures = departures,
            mapFocusPoleId = focus,
            mapFocusSeq = mapFocusSeq
        )
    }

    private fun startLoop(operator: Operator) {
        jobs[operator]?.cancel()
        jobs[operator] = viewModelScope.launch {
            while (true) {
                val proceed = loadOnce(operator)
                if (!proceed) return@launch
                delay(REFRESH_INTERVAL_MS)
            }
        }
    }

    /** Returns false if the loop should stop (e.g. API key required but missing). */
    private suspend fun loadOnce(operator: Operator): Boolean {
        val key: String? = if (operator == Operator.TOKYU) BuildConfig.ODPT_CONSUMER_KEY.takeIf { it.isNotBlank() } else null
        val d = data.getValue(operator)
        Log.d("busmap-odpt", "loadOnce ${operator.name} keySet=${key != null}")
        if (operator == Operator.TOKYU && key == null) {
            Log.w("busmap-odpt", "TOKYU skipped: ODPT_CONSUMER_KEY is blank (check local.properties)")
            d.buses = emptyList()
            d.lastUpdated = null
            loading.remove(operator)
            errors.remove(operator)
            publish()
            return false
        }

        loading.add(operator)
        errors.remove(operator)
        publish()

        if (d.poles.isEmpty()) {
            try {
                val (poles, patterns) = repository.loadStatic(operator, key)
                if (operator !in selectedOps) return false
                Log.d("busmap-odpt", "${operator.name} static poles=${poles.size} patterns=${patterns.size} sample=${poles.take(3).map { it.title + "/" + it.kana }}")
                d.poles = poles.associateBy { it.id }
                d.patterns = patterns.associateBy { it.id }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (operator !in selectedOps) return false
                loading.remove(operator)
                errors[operator] =
                    "${operator.labelJa}: バス停・路線データの取得に失敗しました。通信状況を確認して再試行してください。"
                publish()
                return true
            }
        }

        // 東急バスはODPTにリアルタイム位置を提供していないため、バス停・路線のみ表示する
        if (operator == Operator.TOKYU) {
            loading.remove(operator)
            publish()
            return false
        }

        try {
            val buses = repository.refreshBuses(operator, key)
            if (operator !in selectedOps) return false
            Log.d("busmap-odpt", "${operator.name} buses=${buses.size}")
            d.buses = buses
            d.lastUpdated = System.currentTimeMillis()
            errors.remove(operator)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (operator !in selectedOps) return false
            errors[operator] =
                "${operator.labelJa}: バスの位置情報を取得できませんでした。通信状況やAPIキーを確認してください。"
        }
        loading.remove(operator)
        publish()
        return true
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 30_000L
    }
}
