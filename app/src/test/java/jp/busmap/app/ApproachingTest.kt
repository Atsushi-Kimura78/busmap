package jp.busmap.app

import jp.busmap.app.data.BusStopPole
import jp.busmap.app.data.BusVehicle
import jp.busmap.app.data.Departure
import jp.busmap.app.data.Operator
import jp.busmap.app.data.RoutePattern
import jp.busmap.app.data.computeApproaching
import jp.busmap.app.data.departuresForPattern
import jp.busmap.app.data.visibleBuses
import jp.busmap.app.data.visibleStops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApproachingTest {

    private val op = Operator.TOEI

    private fun pole(id: String) = BusStopPole(
        id = id,
        operator = op,
        title = "stop-$id",
        kana = "kana-$id",
        lat = 35.0,
        lon = 139.0,
        patternIds = listOf("pat1")
    )

    private fun bus(id: String, from: String?, to: String? = null, pattern: String? = "pat1") = BusVehicle(
        id = id,
        operator = op,
        note = "note-$id",
        routeId = "route1",
        patternId = pattern,
        fromPoleId = from,
        toPoleId = to
    )

    private val poleIds = listOf("A", "B", "C", "D", "E")
    private val pattern = RoutePattern("pat1", op, "テスト行", poleIds)
    private val patterns = mapOf("pat1" to pattern)
    private val poles = poleIds.associateWith { pole(it) }

    @Test
    fun ordersByStopsAway_andComputesEta() {
        val buses = listOf(
            bus("b1", "B"),
            bus("b2", "C"),
            bus("b4", "D")
        )

        val result = computeApproaching("D", buses, patterns, poles)

        assertEquals(listOf("b4", "b2", "b1"), result.map { it.vehicle.id })
        assertEquals(listOf(0, 1, 2), result.map { it.stopsAway })
        assertEquals(listOf(0, 2, 4), result.map { it.etaMinutes })
    }

    @Test
    fun excludesPassedBuses() {
        val buses = listOf(
            bus("passed", "E"),
            bus("ahead", "A")
        )

        val result = computeApproaching("D", buses, patterns, poles)

        assertEquals(listOf("ahead"), result.map { it.vehicle.id })
        assertEquals(3, result[0].stopsAway)
        assertEquals(6, result[0].etaMinutes)
    }

    @Test
    fun fallsBackToToPole_whenFromPoleMissing() {
        val buses = listOf(bus("fb", null, "B"))

        val result = computeApproaching("D", buses, patterns, poles)

        assertEquals(1, result.size)
        assertEquals(2, result[0].stopsAway)
        assertEquals(4, result[0].etaMinutes)
    }

    @Test
    fun excludesBusesOnOtherPatterns() {
        val buses = listOf(
            bus("other", "A", pattern = "pat-other"),
            bus("nopattern", "A", pattern = null)
        )

        val result = computeApproaching("D", buses, patterns, poles)

        assertTrue(result.isEmpty())
    }

    @Test
    fun excludesBusesMoreThan30StopsAway() {
        val longIds = (0..40).map { "P$it" }
        val longPattern = RoutePattern("long", op, "長い路線", longIds)
        val longPoles = longIds.associateWith { pole(it) }
        val buses = listOf(
            bus("far", "P0", pattern = "long"),
            bus("edge", "P10", pattern = "long"),
            bus("near", "P39", pattern = "long")
        )

        val result = computeApproaching("P40", buses, mapOf("long" to longPattern), longPoles)

        assertEquals(listOf("near", "edge"), result.map { it.vehicle.id })
        assertEquals(listOf(1, 30), result.map { it.stopsAway })
        assertEquals(listOf(2, 60), result.map { it.etaMinutes })
    }

    @Test
    fun visibleBuses_hidesVehiclesUntilRouteSelected() {
        val buses = listOf(
            bus("b1", "A", pattern = "pat1"),
            bus("b2", "A", pattern = "pat2"),
            bus("b3", "A", pattern = null)
        )

        assertTrue(visibleBuses(buses, selectedPatternId = null).isEmpty())
        assertEquals(
            listOf("b1"),
            visibleBuses(buses, selectedPatternId = "pat1").map { it.id }
        )
    }

    @Test
    fun visibleStops_hidesStopsOutsideSelectedRoute() {
        val routeStops = listOf(pole("A"), pole("B"))
        val otherStop = pole("X").copy(patternIds = listOf("pat2"))
        val tokyuStop = pole("T").copy(
            operator = Operator.TOKYU,
            patternIds = listOf("pat2")
        )
        val allStops = routeStops + otherStop + tokyuStop

        assertEquals(
            listOf("A", "B", "X"),
            visibleStops(
                poles = allStops,
                selectedOperators = setOf(Operator.TOEI),
                selectedPatternId = null,
                patternsById = patterns
            ).map { it.id }
        )
        assertEquals(
            listOf("A", "B"),
            visibleStops(
                poles = allStops,
                selectedOperators = setOf(Operator.TOEI, Operator.TOKYU),
                selectedPatternId = "pat1",
                patternsById = patterns
            ).map { it.id }
        )
    }

    @Test
    fun departuresForPattern_keepsOnlySelectedRouteAndDirection() {
        val selected = RoutePattern(
            id = "odpt.BusroutePattern:TokyuBus.RouteA.1.1",
            operator = Operator.TOKYU,
            title = "A系統 終点行",
            poleIdsInOrder = poleIds,
            routeIds = listOf("odpt.Busroute:TokyuBus.RouteA"),
            directionIds = listOf("odpt.BusDirection:TokyuBus.RouteA.Outbound")
        )
        val departures = listOf(
            Departure(
                "10:00", "終点", null,
                routeIds = listOf("odpt.Busroute:TokyuBus.RouteA"),
                directionIds = listOf("odpt.BusDirection:TokyuBus.RouteA.Outbound")
            ),
            Departure(
                "10:05", "始点", null,
                routeIds = listOf("odpt.Busroute:TokyuBus.RouteA"),
                directionIds = listOf("odpt.BusDirection:TokyuBus.RouteA.Inbound")
            ),
            Departure(
                "10:10", "終点", null,
                routeIds = listOf("odpt.Busroute:TokyuBus.RouteB"),
                directionIds = listOf("odpt.BusDirection:TokyuBus.RouteA.Outbound")
            )
        )

        assertEquals(
            listOf("10:00"),
            departuresForPattern(departures, selected, "終点").map { it.time }
        )
    }
}
