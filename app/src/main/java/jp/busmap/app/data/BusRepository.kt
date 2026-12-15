package jp.busmap.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

class BusRepository(private val client: OdptClient = OdptClient()) {

    private val staticCache = HashMap<Operator, Pair<List<BusStopPole>, List<RoutePattern>>>()
    private val mutex = Mutex()
    private val shapeCache = ConcurrentHashMap<String, RouteShape>()

    /** Loads poles and patterns. Cached per operator after the first success. */
    suspend fun loadStatic(
        operator: Operator,
        consumerKey: String?
    ): Pair<List<BusStopPole>, List<RoutePattern>> = mutex.withLock {
        staticCache[operator]?.let { return@withLock it }
        val result = coroutineScope {
            val poles = async { client.fetchPoles(operator, consumerKey) }
            val patterns = async { client.fetchPatterns(operator, consumerKey) }
            Pair(poles.await(), patterns.await())
        }
        staticCache[operator] = result
        result
    }

    suspend fun stopTimetable(operator: Operator, poleId: String, consumerKey: String?): List<Departure> =
        client.fetchStopTimetable(operator, poleId, consumerKey)

    suspend fun refreshBuses(operator: Operator, consumerKey: String?): List<BusVehicle> =
        client.fetchBuses(operator, consumerKey)

    /** Route geometry for a pattern. Cached per patternId after a non-null success. */
    suspend fun routeShape(
        operator: Operator,
        patternId: String,
        consumerKey: String?
    ): RouteShape? {
        shapeCache[patternId]?.let { return it }
        val shape = client.fetchRouteShape(operator, patternId, consumerKey)
        if (shape != null) shapeCache[patternId] = shape
        return shape
    }
}

/**
 * 車両位置はバス停・路線を選んだときだけ表示する。
 * 路線未選択時は空、選択時はその路線パターンのバスだけを返す。
 */
fun visibleBuses(
    buses: List<BusVehicle>,
    selectedPatternId: String?
): List<BusVehicle> {
    if (selectedPatternId == null) return emptyList()
    return buses.filter { it.patternId == selectedPatternId }
}

/**
 * 路線未選択時は選択中の事業者のバス停をすべて表示する。
 * 路線選択時は、その路線を通るバス停だけを残し、それ以外は地図から消す。
 */
fun visibleStops(
    poles: Collection<BusStopPole>,
    selectedOperators: Set<Operator>,
    selectedPatternId: String?,
    patternsById: Map<String, RoutePattern>
): List<BusStopPole> {
    val operatorStops = poles.filter { it.operator in selectedOperators }
    if (selectedPatternId == null) return operatorStops

    val routePoleIds = patternsById[selectedPatternId]?.poleIdsInOrder?.toSet().orEmpty()
    return operatorStops.filter { pole ->
        pole.id in routePoleIds || selectedPatternId in pole.patternIds
    }
}

/**
 * 時刻表を選択中の路線パターンだけに絞る。
 * ODPTの時刻表は系統パターンIDではなく路線ID・方向IDで分類されることが多いため、
 * その両方で照合し、IDが無い場合だけ行き先名で判定する。
 */
fun departuresForPattern(
    departures: List<Departure>,
    pattern: RoutePattern?,
    destinationName: String?
): List<Departure> {
    if (pattern == null) return emptyList()
    val patternRouteIds = pattern.routeIds.ifEmpty {
        // 例: odpt.BusroutePattern:Toei.T01.8501.1 -> odpt.Busroute:Toei.T01
        val body = pattern.id.substringAfter("odpt.BusroutePattern:", "")
        val parts = body.split(".")
        if (parts.size >= 2) listOf("odpt.Busroute:${parts[0]}.${parts[1]}") else emptyList()
    }.toSet()
    val patternDirectionIds = pattern.directionIds.toSet()
    val destination = destinationName?.trim().orEmpty()

    return departures.filter { departure ->
        if (pattern.id in departure.patternIds) return@filter true

        val routeMatches = departure.routeIds.any { it in patternRouteIds }
        if (routeMatches) {
            val directionMatches = patternDirectionIds.isEmpty() ||
                departure.directionIds.isEmpty() ||
                departure.directionIds.any { it in patternDirectionIds }
            if (!directionMatches) return@filter false
            // 方向IDで分けられない場合は、行き先が明らかに違う便を除く。
            if (patternDirectionIds.isEmpty() || departure.directionIds.isEmpty()) {
                val sign = departure.destination?.trim().orEmpty()
                if (sign.isNotEmpty() && destination.isNotEmpty() &&
                    sign != destination && !destination.contains(sign) && !sign.contains(destination)
                ) {
                    return@filter false
                }
            }
            return@filter true
        }

        // 路線ID自体が無いデータだけ、行き先名で判定する。
        if (departure.routeIds.isEmpty() && departure.patternIds.isEmpty()) {
            val sign = departure.destination?.trim().orEmpty()
            return@filter sign.isNotEmpty() && destination.isNotEmpty() &&
                (sign == destination || destination.contains(sign) || sign.contains(destination))
        }
        false
    }
}

private const val MAX_STOPS_AWAY = 30
private const val MINUTES_PER_STOP = 2

fun computeApproaching(
    stopPoleId: String,
    buses: List<BusVehicle>,
    patternsById: Map<String, RoutePattern>,
    polesById: Map<String, BusStopPole>
): List<ApproachingBus> {
    val result = ArrayList<ApproachingBus>()
    for (bus in buses) {
        val patternId = bus.patternId ?: continue
        val pattern = patternsById[patternId] ?: continue
        val order = pattern.poleIdsInOrder

        var currentIndex = -1
        var currentPoleId: String? = null
        val from = bus.fromPoleId
        if (from != null) {
            val idx = order.indexOf(from)
            if (idx >= 0) {
                currentIndex = idx
                currentPoleId = from
            }
        }
        if (currentIndex < 0) {
            val to = bus.toPoleId
            if (to != null) {
                val idx = order.indexOf(to)
                if (idx >= 0) {
                    currentIndex = idx
                    currentPoleId = to
                }
            }
        }
        if (currentIndex < 0) continue

        var targetIndex = -1
        for (i in currentIndex until order.size) {
            if (order[i] == stopPoleId) {
                targetIndex = i
                break
            }
        }
        if (targetIndex < 0) continue

        val stopsAway = targetIndex - currentIndex
        if (stopsAway !in 0..MAX_STOPS_AWAY) continue

        val title = currentPoleId?.let { polesById[it]?.title }
            ?: bus.note.trim().substringAfterLast(' ', "")

        result.add(
            ApproachingBus(
                vehicle = bus,
                stopsAway = stopsAway,
                etaMinutes = stopsAway * MINUTES_PER_STOP,
                currentStopTitle = title
            )
        )
    }
    return result.sortedBy { it.stopsAway }
}
