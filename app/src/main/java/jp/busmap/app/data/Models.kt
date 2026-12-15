package jp.busmap.app.data

enum class Operator(val odptId: String, val labelJa: String) {
    TOEI("odpt.Operator:Toei", "都営バス"),
    TOKYU("odpt.Operator:TokyuBus", "東急バス")
}

data class BusVehicle(
    val id: String,
    val operator: Operator,
    val note: String,
    val routeId: String?,
    val patternId: String?,
    val fromPoleId: String?,
    val toPoleId: String?
)

data class BusStopPole(
    val id: String,
    val operator: Operator,
    val title: String,
    val kana: String,
    val lat: Double,
    val lon: Double,
    val patternIds: List<String>
)

data class RoutePattern(
    val id: String,
    val operator: Operator,
    val title: String,
    val poleIdsInOrder: List<String>,
    val routeIds: List<String> = emptyList(),
    val directionIds: List<String> = emptyList()
)

data class ApproachingBus(
    val vehicle: BusVehicle,
    val stopsAway: Int,
    val etaMinutes: Int,
    val currentStopTitle: String
)

data class LatLon(val lat: Double, val lon: Double)

data class RouteShape(
    val patternId: String,
    val operator: Operator,
    val title: String,
    val originName: String?,
    val destinationName: String?,
    val points: List<LatLon>
)

data class Departure(
    val time: String,
    val destination: String?,
    val calendar: String?,
    val routeIds: List<String> = emptyList(),
    val directionIds: List<String> = emptyList(),
    val patternIds: List<String> = emptyList()
)
