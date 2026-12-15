package jp.busmap.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class OdptClient {

    suspend fun fetchBuses(operator: Operator, consumerKey: String?): List<BusVehicle> {
        val body = get("odpt:Bus", operator, consumerKey)
        return withContext(Dispatchers.Default) { parseBuses(body, operator) }
    }

    suspend fun fetchPoles(operator: Operator, consumerKey: String?): List<BusStopPole> {
        val body = get("odpt:BusstopPole", operator, consumerKey)
        return withContext(Dispatchers.Default) { parsePoles(body, operator) }
    }

    suspend fun fetchPatterns(operator: Operator, consumerKey: String?): List<RoutePattern> {
        val body = get("odpt:BusroutePattern", operator, consumerKey)
        return withContext(Dispatchers.Default) { parsePatterns(body, operator) }
    }

    suspend fun fetchRouteShape(
        operator: Operator,
        patternId: String,
        consumerKey: String?
    ): RouteShape? {
        val body = get("odpt:BusroutePattern", operator, consumerKey, sameAs = patternId)
        return withContext(Dispatchers.Default) { parseRouteShape(body, operator) }
    }

    suspend fun fetchStopTimetable(operator: Operator, poleId: String, consumerKey: String?): List<Departure> {
        val body = get("odpt:BusstopPoleTimetable", operator, consumerKey, busstopPole = poleId)
        return withContext(Dispatchers.Default) { parseStopTimetable(body) }
    }

    private suspend fun get(
        resource: String,
        operator: Operator,
        consumerKey: String?,
        sameAs: String? = null,
        busstopPole: String? = null
    ): String =
        withContext(Dispatchers.IO) {
            val url = buildUrl(resource, operator, consumerKey, sameAs, busstopPole)
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "GET"
                conn.connectTimeout = 15_000
                conn.readTimeout = 60_000
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", "busmap/1.0")
                val code = conn.responseCode
                if (code !in 200..299) {
                    val detail = try {
                        conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                            ?.take(200).orEmpty()
                    } catch (e: Exception) {
                        ""
                    }
                    throw IOException("HTTP $code" + if (detail.isNotBlank()) ": $detail" else "")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                body
            } finally {
                conn.disconnect()
            }
        }

    companion object {
        private const val TOEI_BASE = "https://api-public.odpt.org/api/v4/"
        private const val TOKYU_BASE = "https://api.odpt.org/api/v4/"

        internal fun buildUrl(
            resource: String,
            operator: Operator,
            consumerKey: String?,
            sameAs: String? = null,
            busstopPole: String? = null
        ): String {
            val sb = StringBuilder()
            when (operator) {
                Operator.TOEI -> sb.append(TOEI_BASE)
                Operator.TOKYU -> sb.append(TOKYU_BASE)
            }
            sb.append(resource)
            if (busstopPole != null) {
                sb.append("?odpt:busstopPole=").append(enc(busstopPole))
            } else if (sameAs != null) {
                sb.append("?owl:sameAs=").append(enc(sameAs))
            } else {
                sb.append("?odpt:operator=").append(enc(operator.odptId))
            }
            if (operator == Operator.TOKYU) {
                sb.append("&acl:consumerKey=").append(enc(consumerKey.orEmpty().trim()))
            }
            return sb.toString()
        }

        private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}

private fun JSONObject.strOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val v = optString(key, "")
    return v.takeIf { it.isNotEmpty() }
}

private fun JSONObject.strOrEmpty(key: String): String = strOrNull(key) ?: ""

/** ODPTでは同じ項目が文字列の場合と配列の場合があるため、どちらも読む。 */
private fun JSONObject.stringsOrEmpty(vararg keys: String): List<String> {
    val out = LinkedHashSet<String>()
    for (key in keys) {
        if (!has(key) || isNull(key)) continue
        val array = optJSONArray(key)
        if (array != null) {
            for (i in 0 until array.length()) {
                if (array.isNull(i)) continue
                array.optString(i, "").takeIf { it.isNotEmpty() }?.let(out::add)
            }
        } else {
            strOrNull(key)?.let(out::add)
        }
    }
    return out.toList()
}

private fun JSONObject.titleJa(): String =
    strOrNull("dc:title") ?: optJSONObject("title")?.strOrNull("ja") ?: strOrEmpty("title")

fun parseBuses(json: String, operator: Operator): List<BusVehicle> {
    val arr = JSONArray(json)
    val out = ArrayList<BusVehicle>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.strOrNull("owl:sameAs") ?: continue
        out.add(
            BusVehicle(
                id = id,
                operator = operator,
                note = o.strOrEmpty("odpt:note"),
                routeId = o.strOrNull("odpt:busroute"),
                patternId = o.strOrNull("odpt:busroutePattern"),
                fromPoleId = o.strOrNull("odpt:fromBusstopPole"),
                toPoleId = o.strOrNull("odpt:toBusstopPole")
            )
        )
    }
    return out
}

fun parsePoles(json: String, operator: Operator): List<BusStopPole> {
    val arr = JSONArray(json)
    val out = ArrayList<BusStopPole>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.strOrNull("owl:sameAs") ?: continue
        if (!o.has("geo:lat") || !o.has("geo:long") || o.isNull("geo:lat") || o.isNull("geo:long")) continue
        val lat = o.optDouble("geo:lat", Double.NaN)
        val lon = o.optDouble("geo:long", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) continue
        val patterns = ArrayList<String>()
        val pa = o.optJSONArray("odpt:busroutePattern")
        if (pa != null) {
            for (j in 0 until pa.length()) {
                if (pa.isNull(j)) continue
                val p = pa.optString(j, "")
                if (p.isNotEmpty()) patterns.add(p)
            }
        }
        out.add(
            BusStopPole(
                id = id,
                operator = operator,
                title = o.titleJa(),
                kana = o.strOrEmpty("odpt:kana"),
                lat = lat,
                lon = lon,
                patternIds = patterns
            )
        )
    }
    return out
}

fun parsePatterns(json: String, operator: Operator): List<RoutePattern> {
    val arr = JSONArray(json)
    val out = ArrayList<RoutePattern>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.strOrNull("owl:sameAs") ?: continue
        val order = o.optJSONArray("odpt:busstopPoleOrder")
        val entries = ArrayList<Pair<Int, String>>()
        if (order != null) {
            for (j in 0 until order.length()) {
                val e = order.optJSONObject(j) ?: continue
                val pole = e.strOrNull("odpt:busstopPole") ?: continue
                val index = e.optInt("odpt:index", j + 1)
                entries.add(index to pole)
            }
        }
        val poleIds = entries.sortedBy { it.first }.map { it.second }
        out.add(
            RoutePattern(
                id = id,
                operator = operator,
                title = o.strOrEmpty("dc:title"),
                poleIdsInOrder = poleIds,
                routeIds = o.stringsOrEmpty("odpt:busroute"),
                directionIds = o.stringsOrEmpty("odpt:busDirection", "odpt:direction")
            )
        )
    }
    return out
}

fun parseRouteShape(json: String, operator: Operator): RouteShape? {
    val arr = JSONArray(json)
    if (arr.length() == 0) return null
    val o = arr.optJSONObject(0) ?: return null
    val patternId = o.strOrNull("owl:sameAs") ?: return null

    val points = ArrayList<LatLon>()
    val coords = o.optJSONObject("ug:region")?.optJSONArray("coordinates")
    if (coords != null) {
        for (i in 0 until coords.length()) {
            val c = coords.optJSONArray(i) ?: continue
            if (c.length() < 2) continue
            val lon = c.optDouble(0, Double.NaN)
            val lat = c.optDouble(1, Double.NaN)
            if (lon.isNaN() || lat.isNaN()) continue
            points.add(LatLon(lat = lat, lon = lon))
        }
    }

    val order = o.optJSONArray("odpt:busstopPoleOrder")
    val entries = ArrayList<Pair<Int, String?>>()
    if (order != null) {
        for (j in 0 until order.length()) {
            val e = order.optJSONObject(j) ?: continue
            val index = e.optInt("odpt:index", j + 1)
            entries.add(index to e.strOrNull("odpt:note"))
        }
    }
    val sorted = entries.sortedBy { it.first }

    return RouteShape(
        patternId = patternId,
        operator = operator,
        title = o.strOrEmpty("dc:title"),
        originName = sorted.firstOrNull()?.second,
        destinationName = sorted.lastOrNull()?.second,
        points = points
    )
}

fun parseStopTimetable(json: String): List<Departure> {
    val arr = JSONArray(json)
    val out = ArrayList<Departure>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val calendar = o.strOrNull("odpt:calendar")
        // 東急では路線・方向が時刻表レコード側に配列で入る。
        val routeIds = o.stringsOrEmpty("odpt:busroute")
        val directionIds = o.stringsOrEmpty("odpt:busDirection", "odpt:direction")
        val patternIds = o.stringsOrEmpty("odpt:busroutePattern")
        val objects = o.optJSONArray("odpt:busstopPoleTimetableObject")
            ?: o.optJSONArray("odpt:busTimetableObject")
        if (objects == null) {
            o.strOrNull("odpt:departureTime")?.let {
                out.add(
                    Departure(
                        time = it,
                        destination = o.strOrNull("odpt:destinationSign"),
                        calendar = calendar,
                        routeIds = routeIds,
                        directionIds = directionIds,
                        patternIds = patternIds
                    )
                )
            }
            continue
        }
        for (j in 0 until objects.length()) {
            val e = objects.optJSONObject(j) ?: continue
            val time = e.strOrNull("odpt:departureTime") ?: continue
            out.add(
                Departure(
                    time = time,
                    destination = e.strOrNull("odpt:destinationSign"),
                    calendar = calendar,
                    routeIds = (routeIds + e.stringsOrEmpty("odpt:busroute")).distinct(),
                    directionIds = (
                        directionIds + e.stringsOrEmpty("odpt:busDirection", "odpt:direction")
                        ).distinct(),
                    patternIds = (patternIds + e.stringsOrEmpty("odpt:busroutePattern")).distinct()
                )
            )
        }
    }
    return out
}
