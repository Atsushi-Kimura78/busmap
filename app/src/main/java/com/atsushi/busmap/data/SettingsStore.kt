package com.atsushi.busmap.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("busmap_settings", Context.MODE_PRIVATE)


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

}
