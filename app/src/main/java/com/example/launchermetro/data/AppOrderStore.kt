package com.example.launchermetro.data

import android.content.Context

/**
 * Persists the user's custom order as comma-separated packageNames, plus [CLOCK_KEY] for the clock
 * tile, in SharedPreferences. Neither can contain commas, so the separator is unambiguous.
 */
class AppOrderStore(context: Context) {

    /** Opened on first use. Callers must touch it off the main thread before the first UI access. */
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(ORDER_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /** Saved keys in user order. Empty when nothing has been saved. */
    fun load(): List<String> {
        val raw = prefs.getString(ORDER_PREFS_KEY, null) ?: return emptyList()
        return raw.split(ORDER_SEPARATOR).filter { it.isNotEmpty() }
    }

    /** Replaces the saved order. Writes asynchronously. */
    fun save(order: List<String>) {
        prefs.edit().putString(ORDER_PREFS_KEY, order.joinToString(ORDER_SEPARATOR)).apply()
    }

    private companion object {
        const val ORDER_SEPARATOR = ","
    }
}
