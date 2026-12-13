package com.atsushi.busmap.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("busmap_settings", Context.MODE_PRIVATE)

    var consumerKey: String?
        get() = prefs.getString(KEY_CONSUMER_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
        set(value) {
            val trimmed = value?.trim()
            prefs.edit().apply {
                if (trimmed.isNullOrEmpty()) remove(KEY_CONSUMER_KEY) else putString(KEY_CONSUMER_KEY, trimmed)
            }.apply()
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
        const val KEY_CONSUMER_KEY = "consumer_key"
    }
}
