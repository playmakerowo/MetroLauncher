package com.example.launchermetro.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Built-in tiles the user hid, in SharedPreferences: one entry per hidden [LauncherItem.key].
 * [OPTIONAL_WIDGETS] are the opposite: hidden unless an entry [WIDGET_ON_PREFIX] + key exists, so
 * existing users get them off and the saved state of the other tiles is untouched.
 */
internal class HiddenWidgetStore(context: Context) {

    /** First opened by [load], which runs off the main thread. */
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(HIDDEN_WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private var loaded = false

    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    /** Reads the saved state on the first call. Call off the main thread. */
    fun load() {
        synchronized(lock) {
            if (loaded) return
            val saved = prefs.all.keys
            val hidden = saved.filterTo(HashSet()) { it in HIDEABLE_KEYS && it !in OPTIONAL_KEYS }
            OPTIONAL_KEYS.filterTo(hidden) { (WIDGET_ON_PREFIX + it) !in saved }
            _hidden.value = hidden
            loaded = true
        }
    }

    /** Ignored before the first [load] and for keys that are not hideable built-in tiles. */
    fun setHidden(key: String, hidden: Boolean) {
        synchronized(lock) {
            if (!loaded || key !in HIDEABLE_KEYS) return
            prefs.edit {
                if (key in OPTIONAL_KEYS) {
                    if (hidden) remove(WIDGET_ON_PREFIX + key) else putBoolean(WIDGET_ON_PREFIX + key, true)
                } else {
                    if (hidden) putBoolean(key, true) else remove(key)
                }
            }
            _hidden.value = if (hidden) _hidden.value + key else _hidden.value - key
        }
    }

    private companion object {
        val HIDEABLE_KEYS = MOVABLE_WIDGETS.mapTo(HashSet()) { it.key }
        val OPTIONAL_KEYS = OPTIONAL_WIDGETS.mapTo(HashSet()) { it.key }
    }
}
