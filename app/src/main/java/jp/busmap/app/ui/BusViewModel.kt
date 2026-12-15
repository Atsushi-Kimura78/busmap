package jp.busmap.app.ui

import jp.busmap.app.BuildConfig

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import jp.busmap.app.data.ApproachingBus
import jp.busmap.app.data.BusRepository
import jp.busmap.app.data.BusStopPole
import jp.busmap.app.data.BusVehicle
import jp.busmap.app.data.Departure
import jp.busmap.app.data.Operator
import jp.busmap.app.data.RoutePattern
import jp.busmap.app.data.LatLon
import jp.busmap.app.data.RouteShape
import jp.busmap.app.data.SettingsStore
import jp.busmap.app.data.computeApproaching
import jp.busmap.app.data.departuresForPattern
import jp.busmap.app.data.visibleBuses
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
    val selectedPatternId: String? = null,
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
    private var selectedOps: Set<Operator> = settings.selectedOperators()
    private var selectedStopPoleId: String? = null
    private var selectedPatternId: String? = null
    private var routeShape: RouteShape? = null
    private var departures: List<Departure> = emptyList()
    private var allDepartures: List<Departure> = emptyList()
    private var departuresPoleId: String? = null
    private var routeToken: Long = 0L
    private var timetableToken: Long = 0L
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
            settings.setSelectedOperators(selectedOps)
            jobs.remove(operator)?.cancel()
            loading.remove(operator)
            errors.remove(operator)
            val stop = selectedStopPoleId
            if (stop != null && data.getValue(operator).poles.containsKey(stop)) {
                clearStopSelection()
            }
            publish()
        } else {
            selectedOps = selectedOps + operator
            settings.setSelectedOperators(selectedOps)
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
        if (poleId == null) {
            clearStopSelection()
            publish()
        } else {
            selectStopRoute(poleId, patternId = null, reloadTimetable = true)
        }
    }

    private fun loadTimetable(poleId: String) {
        val token = ++timetableToken
        departures = emptyList()
        allDepartures = emptyList()
        departuresPoleId = poleId
        val pole = data.values.firstNotNullOfOrNull { it.poles[poleId] } ?: return
        val operator = pole.operator
        val key: String? = if (operator == Operator.TOKYU) BuildConfig.ODPT_CONSUMER_KEY.takeIf { it.isNotBlank() } else null
        if (operator == Operator.TOKYU && key == null) return
        viewModelScope.launch {
            try {
                val all = repository.stopTimetable(operator, poleId, key)
                if (token != timetableToken || departuresPoleId != poleId) return@launch
                allDepartures = all
                updateDepartures()
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }

    /** 取得済みのバス停時刻表から、選択路線の次の3件だけをカード用に作る。 */
    private fun updateDepartures() {
        val poleId = selectedStopPoleId
        if (poleId == null || departuresPoleId != poleId) {
            departures = emptyList()
            return
        }
        val pole = data.values.firstNotNullOfOrNull { it.poles[poleId] }
        val pattern = pole?.let { data.getValue(it.operator).patterns[selectedPatternId] }
        val destinationName = pattern?.poleIdsInOrder?.lastOrNull()
            ?.let { data.getValue(pattern.operator).poles[it]?.title }
        val routeDepartures = departuresForPattern(allDepartures, pattern, destinationName)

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
        val filtered = routeDepartures.filter { calendarMatches(it.calendar) }
            .ifEmpty { routeDepartures }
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
    }

    /**
     * バス停タップで路線を選び、路線線とその路線のバスだけを表示する。
     * 複数路線が通る場合はまず先頭路線を表示し、カードのチップで切り替えられる。
     */
    fun onStopRouteSelected(poleId: String, patternId: String? = null) {
        selectStopRoute(poleId, patternId, reloadTimetable = true)
    }

    fun onRouteSelected(patternId: String) {
        val poleId = selectedStopPoleId ?: return
        selectStopRoute(poleId, patternId, reloadTimetable = false)
    }

    private fun selectStopRoute(
        poleId: String,
        patternId: String?,
        reloadTimetable: Boolean
    ) {
        val pole = data.values.firstNotNullOfOrNull { it.poles[poleId] } ?: return
        selectedStopPoleId = poleId

        val availablePatternIds = pole.patternIds
            .distinct()
            .filter { it in data.getValue(pole.operator).patterns }
        val chosenPatternId = patternId?.takeIf { it in pole.patternIds }
            ?: availablePatternIds.firstOrNull()
            ?: pole.patternIds.firstOrNull()

        selectedPatternId = chosenPatternId
        routeShape = null
        if (reloadTimetable) {
            loadTimetable(poleId)
        } else {
            // 路線チップ切替時は再取得せず、取得済み時刻表を選択路線で絞り直す。
            updateDepartures()
        }
        val token = ++routeToken
        publish()

        if (chosenPatternId != null) {
            loadRouteShape(pole.operator, chosenPatternId, token)
        }
    }

    fun showStopOnMap(poleId: String) {
        selectStopRoute(poleId, patternId = null, reloadTimetable = true)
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
        // バスカードを閉じたときはバス停・路線表示へ戻るだけなので、路線は消さない。
        if (bus == null) return
        val patternId = bus.patternId ?: return
        if (selectedPatternId == patternId && routeShape?.patternId == patternId) return
        selectedPatternId = patternId
        routeShape = null
        val token = ++routeToken
        publish()
        loadRouteShape(bus.operator, patternId, token)
    }

    private fun loadRouteShape(operator: Operator, patternId: String, token: Long) {
        val key: String? = if (operator == Operator.TOKYU) BuildConfig.ODPT_CONSUMER_KEY.takeIf { it.isNotBlank() } else null
        if (operator == Operator.TOKYU && key == null) return
        viewModelScope.launch {
            try {
                var shape = repository.routeShape(operator, patternId, key)
                if (shape == null || shape.points.size < 2) {
                    // 東急等 ug:region が無い場合はバス停の並びを結んで路線線にする
                    shape = fallbackShape(operator, patternId)
                }
                if (token == routeToken && shape != null) {
                    routeShape = shape
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 路線線が取れなくてもバス停カードとバス表示は続ける。
            }
        }
    }

    private fun clearStopSelection() {
        selectedStopPoleId = null
        selectedPatternId = null
        departures = emptyList()
        allDepartures = emptyList()
        departuresPoleId = null
        timetableToken++
        clearRouteShape()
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
        val allBuses = sel.flatMap { data.getValue(it).buses }
        val poles = HashMap<String, BusStopPole>()
        val patterns = HashMap<String, RoutePattern>()
        sel.forEach {
            poles.putAll(data.getValue(it).poles)
            patterns.putAll(data.getValue(it).patterns)
        }
        val favorites = sel.flatMap { settings.favoritePoleIds(it) }.distinct()
        val stop = selectedStopPoleId?.takeIf { poles.containsKey(it) }
        if (stop == null) {
            selectedStopPoleId = null
            selectedPatternId = null
            routeShape = null
            departures = emptyList()
            allDepartures = emptyList()
            departuresPoleId = null
        }
        val selectedPole = stop?.let { poles[it] }
        val pattern = selectedPatternId?.takeIf {
            selectedPole != null && it in selectedPole.patternIds
        }
        if (pattern == null) selectedPatternId = null
        val buses = visibleBuses(allBuses, pattern)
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
            selectedPatternId = pattern,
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
        if (operator == Operator.TOKYU && key == null) {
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
