package jp.busmap.app

import jp.busmap.app.data.Operator
import jp.busmap.app.data.parseBuses
import jp.busmap.app.data.parsePatterns
import jp.busmap.app.data.parsePoles
import jp.busmap.app.data.parseRouteShape
import jp.busmap.app.data.parseStopTimetable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OdptParseTest {

    @Test
    fun parseBuses_readsFields() {
        val json = """
            [
              {
                "odpt:note": "都０１（Ｔ０１） 渋谷駅前→新橋駅前 南青山七丁目",
                "owl:sameAs": "odpt.Bus:Toei.T01.8501.1.D327",
                "odpt:busroute": "odpt.Busroute:Toei.T01",
                "odpt:busroutePattern": "odpt.BusroutePattern:Toei.T01.8501.1",
                "odpt:fromBusstopPole": "odpt.BusstopPole:Toei.MinamiAoyamaNanachome.1469.4",
                "odpt:toBusstopPole": "odpt.BusstopPole:Toei.NishiAzabu.1130.1",
                "odpt:fromBusstopPoleTime": "2026-12-13T09:32:51+09:00",
                "odpt:frequency": 30,
                "dc:date": "2026-12-13T09:33:01+09:00"
              }
            ]
        """.trimIndent()

        val buses = parseBuses(json, Operator.TOEI)

        assertEquals(1, buses.size)
        val bus = buses[0]
        assertEquals("odpt.Bus:Toei.T01.8501.1.D327", bus.id)
        assertEquals(Operator.TOEI, bus.operator)
        assertEquals("都０１（Ｔ０１） 渋谷駅前→新橋駅前 南青山七丁目", bus.note)
        assertEquals("odpt.Busroute:Toei.T01", bus.routeId)
        assertEquals("odpt.BusroutePattern:Toei.T01.8501.1", bus.patternId)
        assertEquals("odpt.BusstopPole:Toei.MinamiAoyamaNanachome.1469.4", bus.fromPoleId)
        assertEquals("odpt.BusstopPole:Toei.NishiAzabu.1130.1", bus.toPoleId)
    }

    @Test
    fun parsePoles_readsFields() {
        val json = """
            [
              {
                "dc:title": "ホテル椿山荘東京前",
                "odpt:kana": "ほてるちんざんそうとうきょうまえ",
                "geo:lat": 35.713781,
                "geo:long": 139.725911,
                "owl:sameAs": "odpt.BusstopPole:Toei.HOTELCHINZANSOTOKYO.799.1",
                "odpt:busroutePattern": ["odpt.BusroutePattern:Toei.Shiro61.44201.2"]
              }
            ]
        """.trimIndent()

        val poles = parsePoles(json, Operator.TOEI)

        assertEquals(1, poles.size)
        val pole = poles[0]
        assertEquals("odpt.BusstopPole:Toei.HOTELCHINZANSOTOKYO.799.1", pole.id)
        assertEquals(Operator.TOEI, pole.operator)
        assertEquals("ホテル椿山荘東京前", pole.title)
        assertEquals("ほてるちんざんそうとうきょうまえ", pole.kana)
        assertEquals(35.713781, pole.lat, 1e-9)
        assertEquals(139.725911, pole.lon, 1e-9)
        assertEquals(listOf("odpt.BusroutePattern:Toei.Shiro61.44201.2"), pole.patternIds)
    }

    @Test
    fun parsePatterns_readsOrderedPoles() {
        val json = """
            [
              {
                "dc:title": "梅７６甲 青梅駅前行",
                "owl:sameAs": "odpt.BusroutePattern:Toei.Ume76Kou.28304.2",
                "odpt:busroute": "odpt.Busroute:Toei.Ume76Kou",
                "odpt:busstopPoleOrder": [
                  {"odpt:note": "上成木", "odpt:index": 1, "odpt:busstopPole": "odpt.BusstopPole:Toei.KamiNariki.354.1"},
                  {"odpt:note": "大指", "odpt:index": 2, "odpt:busstopPole": "odpt.BusstopPole:Toei.Ozasu.207.2"}
                ]
              }
            ]
        """.trimIndent()

        val patterns = parsePatterns(json, Operator.TOEI)

        assertEquals(1, patterns.size)
        val pattern = patterns[0]
        assertEquals("odpt.BusroutePattern:Toei.Ume76Kou.28304.2", pattern.id)
        assertEquals(Operator.TOEI, pattern.operator)
        assertEquals("梅７６甲 青梅駅前行", pattern.title)
        assertEquals(
            listOf(
                "odpt.BusstopPole:Toei.KamiNariki.354.1",
                "odpt.BusstopPole:Toei.Ozasu.207.2"
            ),
            pattern.poleIdsInOrder
        )
    }

    @Test
    fun parse_emptyArray_returnsEmptyLists() {
        assertTrue(parseBuses("[]", Operator.TOEI).isEmpty())
        assertTrue(parsePoles("[]", Operator.TOKYU).isEmpty())
        assertTrue(parsePatterns("[]", Operator.TOKYU).isEmpty())
    }

    @Test
    fun parseRouteShape_readsPointsLonFirstAndNames() {
        val json = """
            [
              {
                "dc:title": "江東０１ 潮見駅前行",
                "odpt:note": "江東０１:潮見駅前→潮見駅前:73805:3",
                "ug:region": {
                  "type": "LineString",
                  "coordinates": [[139.817048, 35.658632], [139.81685, 35.658492]]
                },
                "owl:sameAs": "odpt.BusroutePattern:Toei.Koutou01.73805.3",
                "odpt:busstopPoleOrder": [
                  {"odpt:note": "豊洲駅前", "odpt:index": 2, "odpt:busstopPole": "odpt.BusstopPole:Toei.ToyosuStation.1025.12"},
                  {"odpt:note": "潮見駅前", "odpt:index": 1, "odpt:busstopPole": "odpt.BusstopPole:Toei.ShiomiStation.2208.6"}
                ]
              }
            ]
        """.trimIndent()

        val shape = parseRouteShape(json, Operator.TOEI)

        assertNotNull(shape)
        shape!!
        assertEquals("odpt.BusroutePattern:Toei.Koutou01.73805.3", shape.patternId)
        assertEquals(Operator.TOEI, shape.operator)
        assertEquals("江東０１ 潮見駅前行", shape.title)
        assertEquals("潮見駅前", shape.originName)
        assertEquals("豊洲駅前", shape.destinationName)
        assertEquals(2, shape.points.size)
        assertEquals(35.658632, shape.points[0].lat, 1e-9)
        assertEquals(139.817048, shape.points[0].lon, 1e-9)
        assertEquals(35.658492, shape.points[1].lat, 1e-9)
        assertEquals(139.81685, shape.points[1].lon, 1e-9)
    }

    @Test
    fun parseRouteShape_emptyArray_returnsNull() {
        assertNull(parseRouteShape("[]", Operator.TOEI))
    }

    @Test
    fun parseRouteShape_withoutRegion_returnsEmptyPointsButNames() {
        val json = """
            [
              {
                "dc:title": "テスト行",
                "owl:sameAs": "odpt.BusroutePattern:TokyuBus.Test.1.1",
                "odpt:busstopPoleOrder": [
                  {"odpt:note": "A", "odpt:index": 1, "odpt:busstopPole": "odpt.BusstopPole:TokyuBus.A.1.1"},
                  {"odpt:note": "B", "odpt:index": 2, "odpt:busstopPole": "odpt.BusstopPole:TokyuBus.B.2.1"}
                ]
              }
            ]
        """.trimIndent()

        val shape = parseRouteShape(json, Operator.TOKYU)

        assertNotNull(shape)
        shape!!
        assertTrue(shape.points.isEmpty())
        assertEquals("A", shape.originName)
        assertEquals("B", shape.destinationName)
        assertEquals(Operator.TOKYU, shape.operator)
    }

    @Test
    fun parseStopTimetable_readsRouteAndDirectionArrays() {
        val json = """
            [
              {
                "odpt:calendar": "odpt.Calendar:Weekday",
                "odpt:busroute": ["odpt.Busroute:TokyuBus.RouteA"],
                "odpt:busDirection": ["odpt.BusDirection:TokyuBus.RouteA.Outbound"],
                "odpt:busstopPoleTimetableObject": [
                  {"odpt:departureTime": "10:00", "odpt:destinationSign": "終点"}
                ]
              }
            ]
        """.trimIndent()

        val departures = parseStopTimetable(json)

        assertEquals(1, departures.size)
        assertEquals(listOf("odpt.Busroute:TokyuBus.RouteA"), departures[0].routeIds)
        assertEquals(
            listOf("odpt.BusDirection:TokyuBus.RouteA.Outbound"),
            departures[0].directionIds
        )
    }
}
