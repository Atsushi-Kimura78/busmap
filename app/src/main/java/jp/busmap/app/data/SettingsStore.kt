package jp.busmap.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("busmap_settings", Context.MODE_PRIVATE)

    fun selectedOperators(): Set<Operator> =
        decodeSelectedOperators(prefs.getString(KEY_SELECTED_OPERATORS, null))

    fun setSelectedOperators(operators: Set<Operator>) {
        prefs.edit()
            .putString(KEY_SELECTED_OPERATORS, encodeSelectedOperators(operators))
            .apply()
    }

    fun favoritePoleIds(operator: Operator): List<String> {
        val raw = prefs.getString(favoritesKey(operator), null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val list = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                val s = array.optString(i, "")
                if (s.isNotEmpty() && s !in list) list.add(s)
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setFavorite(operator: Operator, poleId: String, favorite: Boolean) {
        val current = favoritePoleIds(operator).toMutableList()
        if (favorite) {
            if (poleId !in current) current.add(poleId)
        } else {
            current.remove(poleId)
        }
        val array = JSONArray()
        current.forEach { array.put(it) }
        prefs.edit().putString(favoritesKey(operator), array.toString()).apply()
    }

    private fun favoritesKey(operator: Operator): String = "favorites_${operator.name}"

    private companion object {
        const val KEY_SELECTED_OPERATORS = "selected_operators"
    }
}

internal fun encodeSelectedOperators(operators: Set<Operator>): String =
    Operator.values()
        .filter { it in operators }
        .joinToString(",") { it.name }

internal fun decodeSelectedOperators(raw: String?): Set<Operator> {
    if (raw.isNullOrBlank()) return Operator.values().toSet()
    val selected = raw.split(",")
        .mapNotNull { name -> Operator.values().firstOrNull { it.name == name.trim() } }
        .toSet()
    return selected.ifEmpty { Operator.values().toSet() }
}
