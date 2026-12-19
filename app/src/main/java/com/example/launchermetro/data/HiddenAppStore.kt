package com.example.launchermetro.data

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Apps the user hid from the home screen, in SharedPreferences: packageName to the app's first
 * install time. An update keeps that time and a reinstall changes it, so an updated app stays
 * hidden and a reinstalled one is visible again.
 */
class HiddenAppStore(context: Context) {

    private val appContext = context.applicationContext

    /** First opened by [load], which runs off the main thread. */
    private val prefs by lazy {
        appContext.getSharedPreferences(HIDDEN_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private var loaded = false

    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    /**
     * Reads the saved state on the first call, and on every call drops entries of apps in
     * [livePackages] that were reinstalled. Entries of missing apps stay, because an app is also
     * missing for a moment while it updates. Call off the main thread.
     */
    fun load(livePackages: Set<String>) {
        synchronized(lock) {
            val saved = prefs.all
            val reinstalled = saved.keys.filter { packageName ->
                packageName in livePackages && isReinstalled(packageName, saved[packageName] as? Long)
            }
            if (reinstalled.isNotEmpty()) prefs.edit { reinstalled.forEach { remove(it) } }
            _hidden.value = saved.keys - reinstalled.toSet()
            loaded = true
        }
    }

    /** Hides or shows [packageName]. Writes asynchronously. Ignored before the first [load]. */
    fun setHidden(packageName: String, hidden: Boolean) {
        synchronized(lock) {
            if (!loaded || (packageName in _hidden.value) == hidden) return
            if (hidden) {
                val installTime = firstInstallTime(packageName) ?: return
                prefs.edit { putLong(packageName, installTime) }
                _hidden.value += packageName
            } else {
                prefs.edit { remove(packageName) }
                _hidden.value -= packageName
            }
        }
    }

    private fun isReinstalled(packageName: String, savedInstallTime: Long?): Boolean {
        val installTime = firstInstallTime(packageName) ?: return false
        return installTime != savedInstallTime
    }

    /** Null when the app is not installed. */
    private fun firstInstallTime(packageName: String): Long? = try {
        appContext.packageManager.getPackageInfo(packageName, 0).firstInstallTime
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
