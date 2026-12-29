package com.example.launchermetro.ui.navigation

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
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
 * How long after a launcher's own non-home screen (quick panel, profile screens) its home counts as opened from inside
 * it. Counted from when that screen appeared, and moving inside it sends no event, so it covers the time spent there.
 */
private const val INTERNAL_NAVIGATION_MS = 60_000L

/** After ACTION_SCREEN_ON, the next watched home within this time starts ours even if an inner-screen mark is set. */
private const val WAKE_WINDOW_MS = 15_000L

/** Class-name part of the launcher's boot/wake dispatch screens (`...coreservices.bootmode.DispatchActivity`). */
private const val BOOT_SCREEN_MARKER = ".bootmode."

/**
 * Keeps HOME on this launcher while Google's launcher stays enabled for its quick panel. Needs the user to turn it
 * on once in the accessibility settings. It reads no window content and stores and logs no keys: only HOME is
 * handled, every other key returns false. A short HOME press starts [MainActivity] (its singleTask onNewIntent closes
 * the panels); a long press opens the quick panel. A window change of a home activity of a launcher that outranks us
 * (or of Google's) starts [MainActivity] too, which covers boot and a HOME that did not arrive as a key. Events are
 * limited to those packages; setup and the system's fallback home are never reacted to, only the HOME key handles
 * them. A home activity opened from that launcher's own screens (quick panel "switch profile", profile chooser) is left
 * alone. If another launcher keeps coming back, reactions pause until the next HOME press.
 */
class HomeKeyService : AccessibilityService() {

    // The HOME press being handled. Down, repeats and up are consumed as one pair, or not at all.
    private var homeConsumed = false
    private var longHandled = false
    private var lastStart = 0L

    // Home activities to react to (package to classes); the system filters the delivered events to these packages.
    @Volatile
    private var watched: Map<String, Set<String>> = emptyMap()
    private var packageReceiver: BroadcastReceiver? = null

    // Times of our starts caused by another launcher's window; too many in a short time stops the reactions.
    private val reactions = ArrayDeque<Long>()
    private var reactionsBlocked = false

    // Package and time of the last non-home screen of a watched launcher, until its home or HOME replaces it.
    private var innerScreenPackage: String? = null
    private var innerScreenAt = 0L

    // Short window after the screen turns on (elapsedRealtime), in which the next watched home starts ours.
    private var wakeUntil = 0L
    private var screenReceiver: BroadcastReceiver? = null

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        val longPress = event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                homeConsumed = true
                longHandled = false
                reactionsBlocked = false
                reactions.clear()
                innerScreenPackage = null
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
        val pkg = event.packageName?.toString() ?: return
        val name = event.className?.toString() ?: return
        if (isExcludedHome(pkg, packageName)) return
        // Only the home activities of launchers that outrank us. Google's dashboard (the quick panel) must stay open.
        val homes = watched[pkg] ?: return
        if (name !in homes) {
            // Only the launcher's own classes: a framework view class (dialog, popup) is not a screen.
            // Its boot/wake dispatch screens are not navigation: the home that follows them must be reacted to.
            if (name.startsWith("$pkg.") && !name.contains(BOOT_SCREEN_MARKER)) {
                innerScreenPackage = pkg
                innerScreenAt = SystemClock.elapsedRealtime()
            }
            return
        }
        val now = SystemClock.elapsedRealtime()
        // Right after the screen turned on, the home that appears is the wake/boot one, whatever the mark says.
        val waking = wakeUntil != 0L && now < wakeUntil
        wakeUntil = 0L
        // Opened from the launcher's own screens, not by HOME: starting ours would close its profile chooser. The mark
        // stays, as that home may report its window more than once.
        if (!waking && pkg == innerScreenPackage && now - innerScreenAt < INTERNAL_NAVIGATION_MS) return
        innerScreenPackage = null
        if (reactionsBlocked) return
        if (startLauncher()) noteReaction()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // A press that was in flight when the service was interrupted or restarted must not stay half handled.
        resetPress()
        reactionsBlocked = false
        reactions.clear()
        connectedService = this
        refreshWatched()
        registerPackageReceiver()
        registerScreenReceiver()
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                innerScreenPackage = null
                wakeUntil = SystemClock.elapsedRealtime() + WAKE_WINDOW_MS
            }
        }
        try {
            val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
            screenReceiver = receiver
        } catch (_: RuntimeException) {
            // Without it only the boot screens' fix applies.
        }
    }

    private fun unregisterScreenReceiver() {
        val receiver = screenReceiver ?: return
        screenReceiver = null
        try {
            unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    /** Another launcher coming back 3 times within 10 s of our starts is a fight: stop reacting until the next HOME key. */
    private fun noteReaction() {
        val now = SystemClock.elapsedRealtime()
        reactions.addLast(now)
        while (reactions.size > LOOP_LIMIT) reactions.removeFirst()
        if (reactions.size == LOOP_LIMIT && now - reactions.first() <= LOOP_WINDOW_MS) reactionsBlocked = true
    }

    /**
     * The home activities to react to, and with them the only packages whose events are delivered. Never empty in the
     * system's eyes: an empty list of packages means every package, so then our own package stands in (its events are
     * ignored) and the event types are cleared.
     */
    private fun refreshWatched() {
        val map = watchedHomes(this)
        watched = map
        val info = serviceInfo ?: return
        info.packageNames = if (map.isEmpty()) arrayOf(packageName) else map.keys.toTypedArray()
        info.eventTypes = if (map.isEmpty()) 0 else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        serviceInfo = info
    }

    private fun registerPackageReceiver() {
        if (packageReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refreshWatched()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
            packageReceiver = receiver
        } catch (_: RuntimeException) {
            // Without it the set is refreshed at the next reconnect only.
        }
    }

    private fun unregisterPackageReceiver() {
        val receiver = packageReceiver ?: return
        packageReceiver = null
        try {
            unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    // The system stops key filtering and may never deliver the matching key up.
    override fun onInterrupt() = resetPress()

    override fun onUnbind(intent: Intent?): Boolean {
        if (connectedService === this) connectedService = null
        unregisterPackageReceiver()
        unregisterScreenReceiver()
        resetPress()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (connectedService === this) connectedService = null
        unregisterPackageReceiver()
        unregisterScreenReceiver()
        resetPress()
        super.onDestroy()
    }

    private fun resetPress() {
        homeConsumed = false
        longHandled = false
    }

    /** True when a start was issued (not throttled, not refused). */
    private fun startLauncher(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastStart != 0L && now - lastStart < START_THROTTLE_MS) return false
        lastStart = now
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClass(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            // Nothing to do: the next HOME press tries again.
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

private const val LOOP_LIMIT = 3
private const val LOOP_WINDOW_MS = 10_000L

/** Packages never reacted to by window events: setup and the system's fallback home. The HOME key still handles them. */
private val EXCLUDED_HOME_PACKAGES = setOf(
    "com.android.tv.settings",
    "com.android.settings",
    "com.google.android.tungsten.setupwraith",
)

internal fun isExcludedHome(pkg: String, ownPackage: String): Boolean =
    pkg == ownPackage || pkg in EXCLUDED_HOME_PACKAGES ||
        pkg.contains("setupwizard", ignoreCase = true) || pkg.contains("setupwraith", ignoreCase = true) ||
        pkg.contains("provision", ignoreCase = true)

/**
 * HOME activities (package to class names, from MAIN+HOME) of other packages whose priority is higher than the best
 * of ours. With [skipExcluded] the setup and system fallback packages are left out (see [isExcludedHome]).
 */
internal fun outrankingHomes(context: Context, skipExcluded: Boolean): Map<String, Set<String>> {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val handlers = runCatching { context.packageManager.queryIntentActivities(home, 0) }.getOrNull()
        ?: return emptyMap()
    val own = context.packageName
    val ours = handlers.filter { it.activityInfo?.packageName == own }.maxOfOrNull { it.priority } ?: Int.MIN_VALUE
    val result = HashMap<String, MutableSet<String>>()
    for (info in handlers) {
        val activity = info.activityInfo ?: continue
        if (activity.packageName == own || info.priority <= ours) continue
        if (skipExcluded && isExcludedHome(activity.packageName, own)) continue
        result.getOrPut(activity.packageName) { HashSet() }.add(activity.name)
    }
    return result
}

/** What the service reacts to: the outranking launchers' home activities, plus Google's launcher whenever present. */
private fun watchedHomes(context: Context): Map<String, Set<String>> {
    val result = HashMap<String, MutableSet<String>>()
    for ((pkg, classes) in outrankingHomes(context, skipExcluded = true)) result[pkg] = classes.toMutableSet()
    if (googleLauncherEnabled(context)) {
        result.getOrPut(GOOGLE_LAUNCHER_PACKAGE) { HashSet() }.apply {
            add(GOOGLE_HOME_CLASS)
            add(GOOGLE_VANILLA_HOME_CLASS)
        }
    }
    return result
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
