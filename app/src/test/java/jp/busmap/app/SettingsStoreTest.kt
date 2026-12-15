package jp.busmap.app

import jp.busmap.app.data.Operator
import jp.busmap.app.data.decodeSelectedOperators
import jp.busmap.app.data.encodeSelectedOperators
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsStoreTest {

    @Test
    fun selectedOperators_roundTrip() {
        assertEquals(
            setOf(Operator.TOEI),
            decodeSelectedOperators(encodeSelectedOperators(setOf(Operator.TOEI)))
        )
        assertEquals(
            setOf(Operator.TOKYU),
            decodeSelectedOperators(encodeSelectedOperators(setOf(Operator.TOKYU)))
        )
        assertEquals(
            setOf(Operator.TOEI, Operator.TOKYU),
            decodeSelectedOperators(
                encodeSelectedOperators(setOf(Operator.TOKYU, Operator.TOEI))
            )
        )
    }

    @Test
    fun selectedOperators_defaultsToBothWhenMissingOrInvalid() {
        val both = setOf(Operator.TOEI, Operator.TOKYU)
        assertEquals(both, decodeSelectedOperators(null))
        assertEquals(both, decodeSelectedOperators(""))
        assertEquals(both, decodeSelectedOperators("unknown"))
    }
}
