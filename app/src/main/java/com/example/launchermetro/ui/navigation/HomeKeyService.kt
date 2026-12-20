package com.example.launchermetro.ui.navigation

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import com.example.launchermetro.MainActivity

/** Google TV's own launcher: it owns the quick panel (Wi-Fi, Bluetooth, notifications) and a higher HOME priority. */
private const val GOOGLE_LAUNCHER_PACKAGE = "com.google.android.apps.tv.launcherx"
private const val GOOGLE_HOME_CLASS = "com.google.android.apps.tv.launcherx.home.HomeActivity"
private const val GOOGLE_VANILLA_HOME_CLASS = "com.google.android.apps.tv.launcherx.home.VanillaModeHomeActivity"

/**
 * The connected service, for the panel helper. Set in onServiceConnected, cleared in onUnbind and onDestroy, so a
 * destroyed service is never held. Written and read on the main thread; volatile for safety.
 */
@Volatile
private var connectedService: HomeKeyService? = null

/** A window event of Google's home right after a start of ours is a reaction to it, not a new HOME. */
private const val START_THROTTLE_MS = 1_000L

/**
 * Keeps HOME on this launcher while Google's launcher stays enabled for its quick panel. Needs the user to turn it
 * on once in the accessibility settings. It reads no window content and stores and logs no keys: only HOME is
 * handled, every other key returns false. A short HOME press starts [MainActivity] (its singleTask onNewIntent closes
 * the panels); a long press opens the quick panel. A window change of Google's home activity starts [MainActivity]
 * too, which covers boot and a HOME that did not arrive as a key.
 */
class HomeKeyService : AccessibilityService() {

    // The HOME press being handled. Down, repeats and up are consumed as one pair, or not at all.
    private var homeConsumed = false
    private var longHandled = false
    private var lastStart = 0L

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        val longPress = event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                homeConsumed = true
                longHandled = false
            }
            // A repeat whose down was not seen (the service was turned on mid-press) is left to the system.
            if (!homeConsumed) return false
            if (longPress && !longHandled) {
                longHandled = true
                openQuickPanelOrSettings(this)
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_UP) {
            if (!homeConsumed) return false
            homeConsumed = false
            // A long press whose repeats never arrived is recognized here, by its duration.
            if (!longHandled) {
                if (longPress) openQuickPanelOrSettings(this) else startLauncher()
            }
            longHandled = false
            return true
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName != GOOGLE_LAUNCHER_PACKAGE) return
        // Only its home activities. Its dashboard (the quick panel) must stay open.
        val name = event.className
        if (name != GOOGLE_HOME_CLASS && name != GOOGLE_VANILLA_HOME_CLASS) return
        startLauncher()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // A press that was in flight when the service was interrupted or restarted must not stay half handled.
        resetPress()
        connectedService = this
    }

    // The system stops key filtering and may never deliver the matching key up.
    override fun onInterrupt() = resetPress()

    override fun onUnbind(intent: Intent?): Boolean {
        if (connectedService === this) connectedService = null
        resetPress()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (connectedService === this) connectedService = null
        resetPress()
        super.onDestroy()
    }

    private fun resetPress() {
        homeConsumed = false
        longHandled = false
    }

    private fun startLauncher() {
        val now = SystemClock.elapsedRealtime()
        if (lastStart != 0L && now - lastStart < START_THROTTLE_MS) return
        lastStart = now
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClass(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Nothing to do: the next HOME press tries again.
        } catch (_: SecurityException) {
        }
    }
}

/** Google's launcher has a HOME activity, so it is installed and enabled (a disabled package has none). */
private fun googleLauncherEnabled(context: Context): Boolean {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val handlers = runCatching { context.packageManager.queryIntentActivities(home, 0) }.getOrNull() ?: return false
    return handlers.any { it.activityInfo?.packageName == GOOGLE_LAUNCHER_PACKAGE }
}

/**
 * Opens Google TV's quick panel through the accessibility service (GLOBAL_ACTION_NOTIFICATIONS, which SystemUI routes
 * to that panel on TV): the panel's own activity needs a system permission, so no intent can start it. Used only when
 * the service is connected and Google's launcher is enabled. Otherwise, or if the call fails, the device settings open
 * instead. False when neither could be opened.
 */
fun openQuickPanelOrSettings(context: Context): Boolean {
    val service = connectedService
    if (service != null && googleLauncherEnabled(context) &&
        runCatching { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
    ) {
        return true
    }
    return try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private val availabilityChecked = java.util.concurrent.atomic.AtomicBoolean(false)

/**
 * Hides the service on devices that are not Android TV: without FEATURE_LEANBACK the component is disabled, so it
 * is not offered in the accessibility settings. The manifest keeps it enabled, so a TV that already turned it on keeps
 * it. On a TV nothing is touched, except that a DISABLED state goes back to DEFAULT. Once per process, and the
 * state is written only when it differs. Call it off the main thread.
 */
fun applyHomeKeyServiceAvailability(context: Context) {
    if (!availabilityChecked.compareAndSet(false, true)) return
    val pm = context.packageManager
    val component = ComponentName(context, HomeKeyService::class.java)
    // Not declared in this build (e.g. DEV): the getter would throw.
    try {
        pm.getServiceInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
    } catch (_: PackageManager.NameNotFoundException) {
        return
    } catch (_: RuntimeException) {
        return
    }
    val wanted = if (pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
        // Only undo our own disabling.
        if (pm.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) return
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    } else {
        if (pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) return
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }
    try {
        pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
    } catch (_: SecurityException) {
    } catch (_: IllegalArgumentException) {
        // Not declared in this build: nothing to change.
    }
}

/** Whether [HomeKeyService] is part of this build and whether the user has turned it on. */
enum class HomeKeyServiceStatus { NotInBuild, Disabled, Enabled }

/** Cheap: one package manager lookup, then the accessibility manager's list. Safe to call on resume. */
fun readHomeKeyServiceStatus(context: Context): HomeKeyServiceStatus {
    val component = ComponentName(context, HomeKeyService::class.java)
    // Not declared, or disabled by applyHomeKeyServiceAvailability: not available. Never throws.
    try {
        if (context.packageManager.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
            return HomeKeyServiceStatus.NotInBuild
        }
        context.packageManager.getServiceInfo(component, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        return HomeKeyServiceStatus.NotInBuild
    } catch (_: IllegalArgumentException) {
        return HomeKeyServiceStatus.NotInBuild
    } catch (_: RuntimeException) {
        return HomeKeyServiceStatus.NotInBuild
    }
    val manager = context.getSystemService(AccessibilityManager::class.java)
        ?: return HomeKeyServiceStatus.Disabled
    val enabled = manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { info ->
            val service = info.resolveInfo?.serviceInfo
            service != null && service.packageName == component.packageName && service.name == component.className
        }
    return if (enabled) HomeKeyServiceStatus.Enabled else HomeKeyServiceStatus.Disabled
}
