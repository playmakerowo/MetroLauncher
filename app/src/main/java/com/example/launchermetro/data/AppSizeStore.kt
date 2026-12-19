package com.example.launchermetro.data

import android.content.Context

/**
 * Persists the user's wide/short override per app in SharedPreferences: one boolean per
 * packageName, so no separator format is needed.
 */
class AppSizeStore(context: Context) {

    /** Opened on first use. Callers must touch it off the main thread before the first UI access. */
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(SIZE_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /** All saved overrides, keyed by packageName. Empty when nothing has been saved. */
    fun load(): Map<String, Boolean> =
        prefs.all.mapNotNull { (packageName, value) -> (value as? Boolean)?.let { packageName to it } }
            .toMap()

    /** Saves the override for [packageName]. Writes asynchronously. */
    fun save(packageName: String, wide: Boolean) {
        prefs.edit().putBoolean(packageName, wide).apply()
    }
}
