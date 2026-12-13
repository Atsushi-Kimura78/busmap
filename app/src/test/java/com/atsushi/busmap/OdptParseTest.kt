package com.atsushi.busmap

import com.atsushi.busmap.data.Operator
import com.atsushi.busmap.data.parseBuses
import com.atsushi.busmap.data.parsePatterns
import com.atsushi.busmap.data.parsePoles
import org.junit.Assert.assertEquals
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
}
