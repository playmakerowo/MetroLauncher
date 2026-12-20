package com.example.launchermetro.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.os.LocaleList
import java.util.Locale
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.example.launchermetro.ui.tiles.CALENDAR_ROW_SPAN
import com.example.launchermetro.ui.tiles.CLOCK_SQUARE_ROW_SPAN
import com.example.launchermetro.ui.tiles.LONG_TILE_PACKAGES
import com.example.launchermetro.ui.tiles.LONG_TILE_SPAN
import com.example.launchermetro.ui.tiles.SHORT_TILE_SPAN
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Source of the launcher app list. Call [start] and [stop] from the main thread
 * (e.g. Activity onStart/onStop). Queries once on [start], then re-queries on package
 * add/remove/change broadcasts while started.
 *
 * [apps] holds every launcher app in display order. [launcherItems] is the top-level list: apps
 * inside a folder are replaced by one [FolderEntry], and built-in tiles are added. Folders are
 * changed through [folderStore].
 */
class AppRepository(context: Context) {

    internal val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val iconDispatcher = Dispatchers.IO.limitedParallelism(ICON_LOAD_PARALLELISM)
    private val orderStore = AppOrderStore(appContext)
    private val sizeStore = AppSizeStore(appContext)

    private val _wideOverrides = MutableStateFlow(sizeStore.load())

    /**
     * User size overrides by packageName: true = wide (2 cells), false = short. A package with no
     * entry uses the default from [LONG_TILE_PACKAGES].
     */
    val wideOverrides: StateFlow<Map<String, Boolean>> = _wideOverrides.asStateFlow()

    private val hiddenStore = HiddenAppStore(appContext)

    /** Apps hidden from [launcherItems]. Loaded before [apps] gets its first list. */
    val hiddenPackages: StateFlow<Set<String>> = hiddenStore.hidden

    private val hiddenWidgetStore = HiddenWidgetStore(appContext)

    /** Keys of built-in tiles hidden from [launcherItems]. Loaded before [apps] gets its first list. */
    val hiddenWidgets: StateFlow<Set<String>> = hiddenWidgetStore.hidden

    /** Memory and storage use. Cold: it reads every 10 s, only while collected. */
    val systemStats: Flow<SystemStats> = systemStatsFlow(appContext)

    /** True while a VPN network is up. The callback runs only while this is collected. */
    val vpnActive: StateFlow<Boolean> = vpnActiveState(appContext)

    /** Turns the VPN off and, for supported apps, back on. Does nothing until called. */
    val vpnControl: VpnControl = VpnControl(appContext, vpnActive)

    private val _networkState = MutableStateFlow(NetworkState.Disconnected)

    /**
     * Connection of the device. Updated only between [start] and [stop] while [NetworkEntry] is
     * shown; the callback is removed otherwise and the last value is kept.
     */
    val networkState: StateFlow<NetworkState> = _networkState.asStateFlow()

    private val _networkReady = MutableStateFlow(false)

    /**
     * False until the first real report of [networkState] (also "no network", which is checked once
     * because the system sends nothing then), so the UI does not show a false "no connection" at
     * launch. Once true it stays true for the life of the process.
     */
    val networkReady: StateFlow<Boolean> = _networkReady.asStateFlow()

    private val recentStore = RecentAppsStore(appContext)
    private val recentDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val _recentApps = MutableStateFlow<List<AppItem>>(emptyList())

    /**
     * Apps last opened through [recordLaunch], newest first, at most [RECENT_APPS_MAX], with the
     * same [AppItem] instances (icons included) as [apps]. Uninstalled apps are left out. Filled
     * only between [start] and [stop] while [RecentAppsEntry] is shown, else empty.
     */
    val recentApps: StateFlow<List<AppItem>> = _recentApps.asStateFlow()

    private val sectionStore = SectionStore(appContext)

    /** Held while one change updates several flows, so [layoutSnapshot] never sees half of it. */
    private val layoutLock = Any()

    /** The only folder store for this app. Use it for every folder change so state stays in sync. */
    val folderStore = FolderStore(appContext)

    /** The only settings store for this app. The UI reads this instance; do not create another. */
    val settingsStore: SettingsStore = SettingsStore(appContext)

    /** The only wallpaper store for this app. [start] loads the saved image. */
    val wallpaperStore: WallpaperStore = WallpaperStore(appContext)

    /** The only weather store for this app. It refreshes only between [start] and [stop]. */
    val weatherStore: WeatherStore = WeatherStore(appContext)

    /** Icons already loaded, keyed by packageName. Survives refreshes. */
    private val iconCache = ConcurrentHashMap<String, CachedIcon>()

    /**
     * Banners of wide apps by packageName. An entry with [LoadedBanner.NONE] remembers that the
     * app has no banner, so it is not tried again on each refresh. Only wide apps have entries.
     */
    private val bannerCache = ConcurrentHashMap<String, LoadedBanner>()

    /** Packages whose banner is loading, so one load runs at a time per package. */
    private val bannerLoading = ConcurrentHashMap<String, Unit>()

    /** Raised when a package changes, so a banner load that started before it is discarded. */
    private val bannerEpoch = AtomicInteger()

    /** Launcher activities of the last query, the source of the banners. */
    @Volatile
    private var bannerSources: Map<String, ResolveInfo> = emptyMap()

    private val bannerReady = Channel<Unit>(Channel.CONFLATED)

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())

    /**
     * Every launcher app in display order. Icons arrive after the list. Banners arrive after the
     * icons, only for wide apps, and are cleared when an app becomes short.
     */
    val apps: StateFlow<List<AppItem>> = _apps.asStateFlow()

    /** Saved order. Null until the first app list is in [_apps], so non-null means it is loaded. */
    private val _order = MutableStateFlow<List<String>?>(null)

    private val _launcherItems = MutableStateFlow<List<LauncherItem>>(emptyList())

    /**
     * Top-level tiles that are not hidden: apps not in a folder, folders in place of their first
     * app, the clock and accessory tiles, and [MoreAppsEntry] last. Empty until the app list is loaded.
     */
    val launcherItems: StateFlow<List<LauncherItem>> = _launcherItems.asStateFlow()

    private val _launcherSections = MutableStateFlow<List<LauncherSection>>(emptyList())

    /**
     * The items of [launcherItems] grouped by section, in display order. Includes empty sections.
     * [MoreAppsEntry] is the last item of the last section that has items. Empty until the app
     * list is loaded.
     */
    val launcherSections: StateFlow<List<LauncherSection>> = _launcherSections.asStateFlow()

    /** Non-null only between [start] and [stop]. */
    private var scope: CoroutineScope? = null
    private var refreshJob: Job? = null

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val packageName = intent.data?.schemeSpecificPart ?: return
            if (intent.action == Intent.ACTION_PACKAGE_CHANGED) {
                iconCache.remove(packageName)
            }
            // An update arrives as REMOVED + ADDED (replacing), never as CHANGED, so banners drop
            // on all three. The icon cache is not dropped on an update.
            bannerEpoch.incrementAndGet()
            bannerCache.remove(packageName)
            requestRefresh()
        }
    }

    /** The system language changed: labels are read again. */
    private val localeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = requestRefresh()
    }

    /**
     * Reads the app labels again in the current language and re-sorts them. Call it after
     * [AppLanguage.set]; a system language change is handled by the repository itself.
     */
    fun onLanguageChanged() = requestRefresh()

    fun start() {
        if (scope != null) return
        val activeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = activeScope
        activeScope.launch { wallpaperStore.load() }
        activeScope.launch {
            combine<Any?, LayoutSnapshot?>(
                _apps,
                folderStore.folders,
                _order,
                hiddenPackages,
                hiddenWidgets,
                sectionStore.state,
            ) { layoutSnapshot() }
                .collect { snapshot -> if (snapshot != null) publishLayout(snapshot) }
        }
        activeScope.launch {
            weatherStore.load()
            _order.first { it != null }
            weatherStore.runRefreshLoop()
        }
        activeScope.launch {
            // One callback while the block or the top bar icon needs it; a change of only one of
            // them does not re-register, because the combined value stays true.
            val iconShown = settingsStore.settings.map { it.showNetworkIcon }.distinctUntilChanged()
            combine(blockShown(NETWORK_KEY), iconShown) { block, icon -> block || icon }
                .distinctUntilChanged()
                .collectLatest { wanted ->
                    if (wanted) {
                        networkStateFlow(appContext).collect {
                            _networkState.value = it
                            _networkReady.value = true
                        }
                    }
                }
        }
        activeScope.launch {
            blockShown(RECENT_APPS_KEY).collectLatest { shown ->
                if (!shown) {
                    _recentApps.value = emptyList()
                    return@collectLatest
                }
                withContext(recentDispatcher) { recentStore.load() }
                combine(recentStore.packages, _apps) { packages, apps ->
                    val byPackage = apps.associateBy { it.packageName }
                    packages.mapNotNull { byPackage[it] }.take(RECENT_APPS_MAX)
                }.collect { _recentApps.value = it }
            }
        }
        activeScope.launch {
            bannerReady.receiveAsFlow().publishThrottled { publishBanners() }
        }
        ContextCompat.registerReceiver(
            appContext,
            packageReceiver,
            packageFilter(),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            appContext,
            localeReceiver,
            IntentFilter(Intent.ACTION_LOCALE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        requestRefresh()
    }

    fun stop() {
        if (scope == null) return
        appContext.unregisterReceiver(packageReceiver)
        appContext.unregisterReceiver(localeReceiver)
        refreshJob?.cancel()
        refreshJob = null
        scope?.cancel()
        scope = null
    }

    /**
     * Runs [publish] for the first signal at once, then at most once per [ICON_PUBLISH_INTERVAL_MS].
     * A signal that arrives while waiting is kept (the channel is conflated), so the last publish
     * always sees everything loaded.
     */
    private suspend fun Flow<Unit>.publishThrottled(publish: () -> Unit) {
        var lastPublish = Long.MIN_VALUE / 2
        collect {
            val wait = lastPublish + ICON_PUBLISH_INTERVAL_MS - SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            publish()
            lastPublish = SystemClock.elapsedRealtime()
        }
    }

    /** True once the layout is loaded and the optional block [key] is shown. */
    private fun blockShown(key: String): Flow<Boolean> =
        combine(hiddenWidgets, _order) { hidden, order -> order != null && key !in hidden }.distinctUntilChanged()

    /**
     * Records that the app [packageName] was opened from the launcher. Returns at once; the disk
     * write runs on a background thread. Ignored outside [start]..[stop].
     */
    fun recordLaunch(packageName: String) {
        scope?.launch(recentDispatcher) { recentStore.record(packageName) }
    }

    private fun requestRefresh() {
        val activeScope = scope ?: return
        refreshJob?.cancel()
        refreshJob = activeScope.launch { loadApps() }
    }

    private suspend fun loadApps() {
        val entries = queryLauncherEntries()
        folderStore.seedIfFirstRun(entries.associate { it.packageName to it.category })
        val livePackages = entries.mapTo(HashSet()) { it.packageName }
        iconCache.keys.retainAll(livePackages)
        bannerCache.keys.retainAll(livePackages)
        bannerSources = entries.associate { it.packageName to it.info }
        // Before publishing apps, so a hidden app never shows up first.
        hiddenStore.load(livePackages)
        hiddenWidgetStore.load()
        sectionStore.load(
            entries.associate {
                it.packageName to defaultSectionId(it.packageName, it.category, isFlaggedAsGame(it.info))
            },
        )
        publishApps(
            entries.map { entry ->
                val cached = iconCache[entry.packageName]
                val wide = isAppWide(entry.packageName)
                // A refresh keeps the banners already loaded.
                val banner = if (wide) bannerCache[entry.packageName] else null
                AppItem(
                    entry.packageName,
                    entry.label,
                    cached?.icon,
                    cached?.dominantColor,
                    wide,
                    banner?.banner,
                    banner?.color,
                )
            },
        )

        val pending = entries.filterNot { iconCache.containsKey(it.packageName) }
        if (pending.isNotEmpty()) coroutineScope {
            val iconReady = Channel<Unit>(Channel.CONFLATED)
            val publisher = launch {
                iconReady.receiveAsFlow().publishThrottled { publishIcons() }
            }
            pending.map { entry ->
                launch(iconDispatcher) {
                    val cached = loadIcon(entry.info) ?: return@launch
                    iconCache[entry.packageName] = cached
                    iconReady.trySend(Unit)
                }
            }.joinAll()
            iconReady.close()
            publisher.join()
        }
        // After the icons: these jobs queue behind them on the same dispatcher.
        for (entry in entries) if (isAppWide(entry.packageName)) requestBanner(entry.packageName)
    }

    /**
     * Starts loading the banner of [packageName] when it is wide, not loaded, and not loading.
     * The result is dropped if the app became short, the package changed, or [stop] ran meanwhile.
     */
    private fun requestBanner(packageName: String) {
        val activeScope = scope ?: return
        if (!isAppWide(packageName) || bannerCache.containsKey(packageName)) return
        val info = bannerSources[packageName] ?: return
        if (bannerLoading.putIfAbsent(packageName, Unit) != null) return
        val epoch = bannerEpoch.get()
        activeScope.launch(iconDispatcher) {
            try {
                val loaded = loadAppBanner(packageManager, info)
                ensureActive()
                if (isAppWide(packageName) && bannerEpoch.get() == epoch) {
                    bannerCache[packageName] = loaded
                    // setAppWide(false) may have cleared the cache just before this put.
                    if (!isAppWide(packageName)) bannerCache.remove(packageName)
                    bannerReady.trySend(Unit)
                }
            } finally {
                bannerLoading.remove(packageName)
            }
            // Dropped while a newer request was refused: ask again.
            if (isActive) requestBanner(packageName)
        }
    }

    /** Copies loaded banners into wide items and clears them from short items. Unchanged items keep their instance. */
    private fun publishBanners() {
        _apps.update { list ->
            list.map { item ->
                val cached = if (item.wide) bannerCache[item.packageName] else null
                if (item.banner === cached?.banner && item.bannerColor == cached?.color) {
                    item
                } else {
                    item.copy(banner = cached?.banner, bannerColor = cached?.color)
                }
            }
        }
    }

    /**
     * Publishes [unsorted] in the saved order. The first time there are apps, also gives the
     * accessory tiles their places and saves them.
     */
    private fun publishApps(unsorted: List<AppItem>) {
        synchronized(layoutLock) {
            val savedOrder = _order.value ?: orderStore.load()
            val sorted = sortByOrder(unsorted, savedOrder)
            val seed = seedAccessories(
                apps = sorted,
                folders = folderStore.folders.value,
                order = savedOrder,
                hidden = hiddenPackages.value,
                sections = sectionStore.state.value,
            )
            if (seed != null) {
                seed.sections.forEach { (key, sectionId) -> sectionStore.assign(key, sectionId) }
                orderStore.save(seed.order)
            }
            // Seeding adds keys without changing the relative order of apps.
            _apps.value = sorted
            _order.value = seed?.order ?: savedOrder
        }
    }

    /** Copies every cached icon into [apps] in one update. Unchanged items keep their instance. */
    private fun publishIcons() {
        _apps.update { list ->
            list.map { item ->
                if (item.icon != null) return@map item
                val cached = iconCache[item.packageName] ?: return@map item
                item.copy(icon = cached.icon, dominantColor = cached.dominantColor)
            }
        }
    }

    /** Effective size of [packageName]: the user override if set, else the default list. */
    fun isAppWide(packageName: String): Boolean =
        _wideOverrides.value[packageName] ?: (packageName in LONG_TILE_PACKAGES)

    /**
     * Sets the user size of [packageName] (true = wide, false = short), saves it, and republishes
     * [apps] with the new [AppItem.wide], so [launcherItems] updates. Wide starts loading the
     * banner, and the icon stays until it arrives. Short clears the banner from the item and the
     * cache.
     */
    fun setAppWide(packageName: String, wide: Boolean) {
        _wideOverrides.update { it + (packageName to wide) }
        sizeStore.save(packageName, wide)
        if (!wide) bannerCache.remove(packageName)
        _apps.update { list ->
            list.map { item ->
                when {
                    item.packageName != packageName || item.wide == wide -> item
                    wide -> item.copy(wide = true)
                    else -> item.copy(wide = false, banner = null, bannerColor = null)
                }
            }
        }
        if (wide) requestBanner(packageName)
    }

    /**
     * Hides [packageName] from [launcherItems] or shows it again, and saves the choice. The app
     * stays in [apps] and keeps its place in the saved order. Ignored until [apps] is loaded.
     */
    fun setAppHidden(packageName: String, hidden: Boolean) = hiddenStore.setHidden(packageName, hidden)

    /**
     * Hides a built-in tile from [launcherItems] or shows it again, and saves the choice. [key] is
     * the key of any entry in [MOVABLE_WIDGETS]; others are ignored. The tile keeps its section
     * and place. [hiddenWidgets] contains the optional blocks ([OPTIONAL_WIDGETS]) until shown.
     * The first time an optional block is shown it goes in section [HOME_SECTION_ID] right after
     * the clock tile; later it keeps wherever the user left it. Ignored until [apps] is loaded.
     */
    fun setWidgetHidden(key: String, hidden: Boolean) {
        synchronized(layoutLock) {
            if (!hidden && OPTIONAL_WIDGETS.any { it.key == key }) placeOptionalBlock(key)
            hiddenWidgetStore.setHidden(key, hidden)
        }
    }

    /**
     * Puts the built-in block [key] (a key of [MOVABLE_WIDGETS]) in [sectionId], pinned to the cell
     * ([column], [row]) with its current size as the pin's span and rowSpan. A hidden block is shown;
     * one already on the home screen is moved. The pin is saved before the block is shown, so the
     * grid never draws it elsewhere first. If it does not fit there, the pin stays and the packer
     * resolves it. Ignored for unknown keys and sections, negative cells, and until [apps] is loaded.
     */
    fun placeWidgetAt(key: String, sectionId: String, column: Int, row: Int) {
        if (MOVABLE_WIDGETS.none { it.key == key } || column < 0 || row < 0) return
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            if (!snapshot.sections.has(sectionId)) return
            val settings = settingsStore.settings.value
            val span = if (key == WEEKLY_WEATHER_KEY) settings.weekCells else LONG_TILE_SPAN
            val rowSpan = when {
                key == CLOCK_KEY && settings.clockCells == CLOCK_CELLS_LARGE -> CLOCK_SQUARE_ROW_SPAN
                key == CALENDAR_KEY -> CALENDAR_ROW_SPAN
                else -> SHORT_TILE_SPAN
            }
            sectionStore.place(key, sectionId, column, row, span, rowSpan)
            if (OPTIONAL_WIDGETS.any { it.key == key }) placeOptionalBlock(key)
            hiddenWidgetStore.setHidden(key, false)
        }
    }

    /**
     * Pins many tiles at once: section id to (item key to pin). One state update and one saved
     * write for the whole batch, so it can run on every D-pad step: the write is asynchronous and
     * a newer one replaces an older one that has not reached the disk. Each key is also assigned to
     * its section. The incoming [TilePin.stamp] is ignored: pins that change get the highest stamp in
     * the saved state (hidden items included) plus 1, and pins that do not change keep theirs.
     * Accepts apps, folders, built-in blocks and [MORE_APPS_KEY]. Unknown sections and keys, empty
     * folders and negative cells are skipped; a key listed twice takes its last pin. Nothing is
     * emitted when nothing would change, and nothing happens until [apps] is loaded.
     */
    fun placeTiles(pins: Map<String, Map<String, TilePin>>) {
        if (pins.isEmpty()) return
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            val known = snapshot.allItems().filterNot { it.isEmptyFolder() }.mapTo(HashSet()) { it.key }
            known += MORE_APPS_KEY
            val wanted = LinkedHashMap<String, Pair<String, TilePin>>()
            for ((sectionId, sectionPins) in pins) {
                if (!snapshot.sections.has(sectionId)) continue
                for ((key, pin) in sectionPins) {
                    if (key !in known || pin.column < 0 || pin.row < 0) continue
                    wanted[key] = sectionId to pin.copy(
                        span = pin.span.takeIf { it in 0..MAX_PIN_SPAN } ?: 0,
                        rowSpan = pin.rowSpan.takeIf { it in 0..MAX_PIN_SPAN } ?: 0,
                    )
                }
            }
            if (wanted.isEmpty()) return
            sectionStore.edit { state ->
                val stamp = (state.pins.values.maxOfOrNull { it.stamp } ?: 0L) + 1L
                var assignments = state.assignments
                var current = state.pins
                for ((key, target) in wanted) {
                    val (sectionId, pin) = target
                    val old = current[key]
                    val unchanged = state.sectionOf(key) == sectionId && old != null &&
                        old.column == pin.column && old.row == pin.row &&
                        old.span == pin.span && old.rowSpan == pin.rowSpan
                    if (unchanged) continue
                    assignments = assignments + (key to sectionId)
                    current = current + (key to pin.copy(stamp = stamp))
                }
                if (assignments === state.assignments && current === state.pins) state
                else state.copy(assignments = assignments, pins = current)
            }
        }
    }

    /**
     * Puts the installed app [packageName] in [sectionId], pinned to the cell ([column], [row]) with
     * its current size as the pin's span and rowSpan. A hidden app is shown; one already on the home
     * screen is moved. If the app belongs to a folder it is taken out first (see [removeFromFolder]),
     * also when it is hidden: a hidden member is not drawn in the folder, but showing it there would
     * ignore the chosen cell. Everything runs under the layout lock, so the grid sees only the final
     * state. If it does not fit there, the pin stays and the packer resolves it. Ignored for unknown
     * packages and sections, negative cells, and until [apps] is loaded.
     */
    fun placeAppAt(packageName: String, sectionId: String, column: Int, row: Int) {
        if (column < 0 || row < 0) return
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            if (!snapshot.sections.has(sectionId) || snapshot.apps.none { it.packageName == packageName }) return
            if (snapshot.folders.any { packageName in it.packages }) removeFromFolder(packageName)
            val wide = isAppWide(packageName)
            sectionStore.place(
                packageName,
                sectionId,
                column,
                row,
                if (wide) LONG_TILE_SPAN else SHORT_TILE_SPAN,
                SHORT_TILE_SPAN,
            )
            hiddenStore.setHidden(packageName, false)
        }
    }

    /** Gives an optional block its first place in the saved order. No-op when it already has one. */
    private fun placeOptionalBlock(key: String) {
        val order = _order.value ?: return
        if (key in order) return
        val clockIndex = order.indexOf(CLOCK_KEY)
        val newOrder = order.toMutableList().apply { add(clockIndex + 1, key) }
        if (key !in sectionStore.state.value.assignments) sectionStore.assign(key, HOME_SECTION_ID)
        orderStore.save(newOrder)
        _order.value = newOrder
    }

    /**
     * Sorts [apps] by the saved user order. Saved packages come first in saved order; the rest
     * keep their input order (stable sort) after them. Saved packages that are not installed
     * are simply absent from [apps] and ignored.
     */
    fun applyOrder(apps: List<AppItem>): List<AppItem> = sortByOrder(apps, orderStore.load())

    private fun sortByOrder(apps: List<AppItem>, order: List<String>): List<AppItem> {
        val rank = HashMap<String, Int>()
        order.forEachIndexed { index, packageName -> rank.putIfAbsent(packageName, index) }
        return apps.sortedBy { rank[it.packageName] ?: Int.MAX_VALUE }
    }

    /**
     * Moves the top-level item [key] to [toIndex] in [launcherItems] (index in the resulting list,
     * clamped to stay before [MoreAppsEntry]). [key] is a packageName for an app,
     * `"folder:" + id` for a folder, or the key of a built-in tile. A folder moves as one unit; its members
     * keep their order. Ignored for [MoreAppsEntry], hidden apps, apps inside a folder, and empty
     * folders, which have no saved position. Hidden apps keep their place in the saved order.
     */
    fun moveItem(key: String, toIndex: Int) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            val all = snapshot.allItems()
            val visibleKeys = all.withoutHidden(snapshot.hidden).map { it.key }
            val from = visibleKeys.indexOf(key)
            if (from < 0) return
            val to = toIndex.coerceIn(0, visibleKeys.lastIndex)
            if (to == from) return
            val item = all.first { it.key == key }
            if (item.isEmptyFolder()) return
            saveOrderWith(all, item, neighborKey = visibleKeys[to], after = to > from)
        }
    }

    /**
     * Moves the top-level item [key] to section [sectionId]. [toIndex] is the index among that
     * section's visible items once the moved item is taken out, clamped to stay before
     * [MoreAppsEntry]. For [MoreAppsEntry.key] [toIndex] is ignored: it is placed in [sectionId] with a
     * pin at row [MAX_CELLS_PER_COLUMN] (below the grid, so the packer puts it at the bottom).
     * Ignored for hidden apps, apps inside a folder, and unknown
     * sections. An empty folder changes section but always sits at the end of it. Hidden apps keep
     * their section and place.
     */
    fun moveItemTo(key: String, sectionId: String, toIndex: Int) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            if (!snapshot.sections.has(sectionId)) return
            if (key == MORE_APPS_KEY) {
                // No chosen cell: row MAX_CELLS_PER_COLUMN is below any grid (rows are 0 until
                // MAX_CELLS_PER_COLUMN), so the pin never fits and the packer puts the tile in the
                // next free cell at the bottom of the section. Any later placeTile replaces the pin.
                sectionStore.place(key, sectionId, 0, MAX_CELLS_PER_COLUMN)
                return
            }
            val all = snapshot.allItems()
            val visible = all.withoutHidden(snapshot.hidden)
            if (visible.none { it.key == key }) return
            val sectionKeys = visible.map { it.key }.filter { snapshot.sections.sectionOf(it) == sectionId }
            val from = sectionKeys.indexOf(key)
            val others = sectionKeys.filter { it != key }
            val to = toIndex.coerceIn(0, others.size)
            if (to == from) return

            sectionStore.assign(key, sectionId)
            val item = all.first { it.key == key }
            if (others.isEmpty() || item.isEmptyFolder()) return
            // Moving right inside the same section goes just past a tile, so hidden apps between
            // that tile and the next one stay where they are.
            val after = to == others.size || from in 0 until to
            saveOrderWith(all, item, neighborKey = others[if (after) to - 1 else to], after = after)
        }
    }

    /**
     * Moves the top-level item [key] to [sectionId] and fixes it to the cell ([column], [row]) of
     * that section, counted from its top-left cell. Section and pin change in one state update,
     * the pin stamp is the highest existing one plus 1, and the saved order is not changed. A
     * pin is dropped when the item later changes section any other way; reordering, hiding and
     * reinstalling keep it. [MoreAppsEntry.key] is accepted: the pin then marks it as placed by the
     * user (see [launcherSections]). Ignored for hidden apps, apps inside a folder, empty
     * folders, unknown sections, negative cells, and when nothing would change.
     */
    fun placeTile(key: String, sectionId: String, column: Int, row: Int, span: Int = 0, rowSpan: Int = 0) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            if (!snapshot.sections.has(sectionId) || column < 0 || row < 0) return
            // The "Más apps" tile is not in allItems; it can always be placed.
            if (key != MORE_APPS_KEY) {
                val item = snapshot.allItems().withoutHidden(snapshot.hidden).firstOrNull { it.key == key } ?: return
                if (item.isEmptyFolder()) return
            }
            sectionStore.place(key, sectionId, column, row, span, rowSpan)
        }
    }

    /**
     * Portrait drop: [layouts] (section id to its full portrait layout) replace the layouts of the
     * sections the drop changed, [sectionId] (where [key] landed) and the one it left. If [key]
     * belongs to another section it moves to [sectionId], dropping its landscape pin so it takes a
     * free place there; every other landscape pin stays. A section that gets a layout stops using
     * its 1.1.0 portrait order. [MORE_APPS_KEY] is never assigned or pinned in landscape, and ends
     * in at most one layout. One state update and one saved write. Ignored for unknown sections
     * and keys (hidden items and empty folders included), [MORE_APPS_KEY] excepted, and until
     * [apps] is loaded.
     */
    fun placePortrait(key: String, sectionId: String, layouts: Map<String, PortraitLayout>) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            if (!snapshot.sections.has(sectionId)) return
            if (key != MORE_APPS_KEY) {
                val item = snapshot.allItems().withoutHidden(snapshot.hidden).firstOrNull { it.key == key } ?: return
                if (item.isEmptyFolder()) return
            }
            val given = layouts.filter { (id, layout) ->
                snapshot.sections.has(id) && layout.columns in MIN_PORTRAIT_COLUMNS..MAX_PORTRAIT_COLUMNS
            }
            sectionStore.edit { state ->
                // "Más apps" is never assigned or pinned here: landscape keeps it floating.
                val moved = key != MORE_APPS_KEY && state.sectionOf(key) != sectionId
                val keepsMoreApps = given.values.any { MORE_APPS_KEY in it.pins }
                val old = if (keepsMoreApps) {
                    state.portraitLayouts.mapValues { (_, l) -> l.copy(pins = l.pins - MORE_APPS_KEY) }
                } else state.portraitLayouts
                state.copy(
                    assignments = if (moved) state.assignments + (key to sectionId) else state.assignments,
                    pins = if (moved) state.pins - key else state.pins,
                    portraitLayouts = old + given,
                )
            }
        }
    }

    /** One top-level item while a folder change is planned: its key and what it adds to the order. */
    private class ItemPlan(val key: String, val orderKeys: MutableList<String>)

    private fun LayoutSnapshot.plans(): MutableList<ItemPlan> =
        allItems().mapTo(ArrayList()) { ItemPlan(it.key, it.orderKeys().toMutableList()) }

    private fun savePlannedOrder(plans: List<ItemPlan>) {
        val order = plans.flatMap { it.orderKeys }
        orderStore.save(order)
        _order.value = order
        _apps.update { latest -> sortByOrder(latest, order) }
    }

    /**
     * Creates a folder named [name] (trimmed) that holds the top-level app [packageName], and
     * returns its id. The folder takes the app's section, place in the saved order and pin. Null
     * when [name] is blank or the app is unknown, hidden or already in a folder.
     *
     * Like the other folder changes below, it runs under one lock, so [launcherItems] and
     * [launcherSections] never show a half-applied change. A folder sits where its first app sits.
     */
    fun createFolder(name: String, packageName: String): String? {
        val folderName = name.trim().takeIf { it.isNotEmpty() } ?: return null
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return null
            if (packageName in snapshot.hidden) return null
            if (snapshot.allItems().none { it is AppEntry && it.app.packageName == packageName }) return null
            val folder = Folder(UUID.randomUUID().toString(), folderName, listOf(packageName))
            val folderKey = FOLDER_KEY_PREFIX + folder.id
            val sectionId = snapshot.sections.sectionOf(packageName)
            val pin = snapshot.sections.pins[packageName]
            sectionStore.edit { state ->
                val pins = state.pins - packageName
                state.copy(
                    assignments = state.assignments + (folderKey to sectionId),
                    pins = if (pin != null) pins + (folderKey to pin) else pins,
                ).withPortraitPinMoved(packageName, folderKey)
            }
            folderStore.update { it + folder }
            return folder.id
        }
    }

    /**
     * Appends the installed, visible app [packageName] to folder [folderId], from the home or from
     * another folder, and drops its pin. The folder keeps its place. A folder left with no
     * installed apps is deleted. Ignored for unknown folders, hidden or unknown apps, and apps
     * already in that folder.
     */
    fun addToFolder(folderId: String, packageName: String) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            if (packageName in snapshot.hidden || snapshot.apps.none { it.packageName == packageName }) return
            val plans = snapshot.plans()
            val target = plans.firstOrNull { it.key == FOLDER_KEY_PREFIX + folderId } ?: return
            if (packageName in target.orderKeys) return
            val source = plans.firstOrNull { it !== target && packageName in it.orderKeys } ?: return
            source.orderKeys.remove(packageName)
            val deletedKey = source.key.takeIf { source.key.startsWith(FOLDER_KEY_PREFIX) && source.orderKeys.isEmpty() }
            if (source.key == packageName || deletedKey != null) plans.remove(source)
            target.orderKeys += packageName

            sectionStore.edit { state ->
                val gone = listOfNotNull(packageName, deletedKey)
                state.copy(
                    assignments = if (deletedKey != null) state.assignments - deletedKey else state.assignments,
                    pins = state.pins - gone.toSet(),
                ).withoutPortraitPins(gone.toSet())
            }
            val deletedId = deletedKey?.removePrefix(FOLDER_KEY_PREFIX)
            folderStore.update { folders ->
                folders.mapNotNull { folder ->
                    when {
                        folder.id == folderId -> folder.copy(packages = folder.packages - packageName + packageName)
                        folder.id == deletedId -> null
                        else -> folder.copy(packages = folder.packages - packageName)
                    }
                }
            }
            savePlannedOrder(plans)
        }
    }

    /**
     * Takes the installed app [packageName] out of its folder. It returns to the home in the
     * folder's section, right after the folder in the saved order. If the folder has no installed
     * app left, it is deleted and the app takes its place and pin. Ignored if the app is in no folder.
     */
    fun removeFromFolder(packageName: String) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            val plans = snapshot.plans()
            val index = plans.indexOfFirst { it.key.startsWith(FOLDER_KEY_PREFIX) && packageName in it.orderKeys }
            if (index < 0) return
            val folderPlan = plans[index]
            val folderId = folderPlan.key.removePrefix(FOLDER_KEY_PREFIX)
            val sectionId = snapshot.sections.sectionOf(folderPlan.key)
            val folderPin = snapshot.sections.pins[folderPlan.key]
            folderPlan.orderKeys.remove(packageName)
            val dissolved = folderPlan.orderKeys.isEmpty()
            val appPlan = ItemPlan(packageName, mutableListOf(packageName))
            if (dissolved) plans[index] = appPlan else plans.add(index + 1, appPlan)

            sectionStore.edit { state ->
                var pins = state.pins - packageName
                var assignments = state.assignments + (packageName to sectionId)
                if (dissolved) {
                    assignments -= folderPlan.key
                    pins -= folderPlan.key
                    if (folderPin != null) pins += packageName to folderPin
                }
                val next = state.copy(assignments = assignments, pins = pins).withoutPortraitPins(setOf(packageName))
                if (dissolved) next.withPortraitPinMoved(folderPlan.key, packageName) else next
            }
            folderStore.update { folders ->
                folders.mapNotNull { folder ->
                    when {
                        folder.id != folderId -> folder
                        dissolved -> null
                        else -> folder.copy(packages = folder.packages - packageName)
                    }
                }
            }
            savePlannedOrder(plans)
        }
    }

    /** Renames folder [folderId]. The name is trimmed; ignored when blank or the folder is unknown. */
    fun renameFolder(folderId: String, name: String) {
        val folderName = name.trim().takeIf { it.isNotEmpty() } ?: return
        synchronized(layoutLock) { folderStore.rename(folderId, folderName) }
    }

    /**
     * Deletes folder [folderId]. Its installed apps, hidden ones included, return to the home in
     * the folder's section, in folder order at the folder's place. They get no pin; the folder's
     * assignment and pin are removed. No app is uninstalled or hidden.
     */
    fun deleteFolder(folderId: String) {
        synchronized(layoutLock) {
            val snapshot = layoutSnapshot() ?: return
            val folderKey = FOLDER_KEY_PREFIX + folderId
            val plans = snapshot.plans()
            val index = plans.indexOfFirst { it.key == folderKey }
            if (index < 0) return
            val members = plans.removeAt(index).orderKeys.toList()
            plans.addAll(index, members.map { ItemPlan(it, mutableListOf(it)) })
            val sectionId = snapshot.sections.sectionOf(folderKey)

            sectionStore.edit { state ->
                state.copy(
                    assignments = state.assignments - folderKey + members.associateWith { sectionId },
                    pins = state.pins - folderKey - members.toSet(),
                ).withoutPortraitPins(members.toSet() + folderKey)
            }
            folderStore.update { folders -> folders.filterNot { it.id == folderId } }
            savePlannedOrder(plans)
        }
    }

    /**
     * Adds an empty section at the end and returns its id. [name] is trimmed and cut to
     * [SECTION_NAME_MAX_LENGTH]. Returns null when it is blank or the app list is not loaded yet.
     */
    fun createSection(name: String): String? = sectionStore.create(name)

    /** Same name rules as [createSection]. False when [name] is blank or [id] does not exist. */
    fun renameSection(id: String, name: String): Boolean = sectionStore.rename(id, name)

    /** Moves section [id] to [toIndex] in [launcherSections], empty sections included. Clamped. */
    fun moveSection(id: String, toIndex: Int) = sectionStore.move(id, toIndex)

    /**
     * Deletes section [id]. Its items move to [FALLBACK_SECTION_ID], merged by the saved order.
     * Ignored for the fallback section itself.
     */
    fun deleteSection(id: String) = sectionStore.delete(id)

    /** Puts [item] next to [neighborKey] in [all], then saves and publishes the resulting order. */
    private fun saveOrderWith(
        all: List<LauncherItem>,
        item: LauncherItem,
        neighborKey: String,
        after: Boolean,
    ) {
        val items = all.filterTo(ArrayList()) { it.key != item.key }
        val neighborIndex = items.indexOfFirst { it.key == neighborKey }
        items.add(if (after) neighborIndex + 1 else neighborIndex, item)
        val order = items.flatMap { it.orderKeys() }
        orderStore.save(order)
        _order.value = order
        _apps.update { latest -> sortByOrder(latest, order) }
    }

    private fun LauncherItem.isEmptyFolder(): Boolean = this is FolderEntry && apps.isEmpty()

    /** Same as [moveItem] for the app [packageName]. Kept for existing callers. */
    fun moveApp(packageName: String, toIndex: Int) = moveItem(packageName, toIndex)

    /** Everything the tile lists are built from, read at one moment. */
    private inner class LayoutSnapshot(
        val order: List<String>,
        val apps: List<AppItem>,
        val folders: List<Folder>,
        val hidden: Set<String>,
        val sections: SectionState,
    ) {
        /** Movable items, hidden ones included. Sorts so apps and clock follow the same order. */
        fun allItems(): List<LauncherItem> =
            buildLauncherItems(sortByOrder(apps, order), folders, order)
    }

    /**
     * Null until the app list is loaded. Reads [_order] first: it is set after the hidden apps,
     * the sections and the first app list, so a non-null order guarantees all of them are loaded.
     */
    private fun layoutSnapshot(): LayoutSnapshot? = synchronized(layoutLock) {
        _order.value?.let { order ->
            LayoutSnapshot(
                order,
                _apps.value,
                folderStore.folders.value,
                hiddenPackages.value + hiddenWidgets.value,
                sectionStore.state.value,
            )
        }
    }

    private fun publishLayout(snapshot: LayoutSnapshot) {
        val visible = snapshot.allItems().withoutHidden(snapshot.hidden)
        _launcherItems.value = visible + MoreAppsEntry
        _launcherSections.value = buildLauncherSections(visible, snapshot.sections)
    }

    /**
     * On TV, queries LEANBACK_LAUNCHER and falls back to LAUNCHER if none are found.
     * On phones, queries LAUNCHER only.
     */
    private fun queryLauncherEntries(): List<LauncherEntry> {
        val isTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val leanback = if (isTv) queryCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) else emptyList()
        val entries = leanback.ifEmpty { queryCategory(Intent.CATEGORY_LAUNCHER) }
        return entries
            .distinctBy { it.packageName }
            .filterNot { it.packageName == appContext.packageName }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    private fun queryCategory(category: String): List<LauncherEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        return resolved.map { info ->
            LauncherEntry(
                packageName = info.activityInfo.packageName,
                label = loadLabel(info),
                category = appCategory(info),
                info = info,
            )
        }
    }

    /**
     * App label in the launcher language. From API 33 the system applies the per-app language to
     * the process, so [ResolveInfo.loadLabel] is enough. Below it, with a chosen language, the label
     * is read from the app's own resources with that locale; any failure falls back to the system one.
     */
    private fun loadLabel(info: ResolveInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val tag = AppLanguage.get(appContext)
            val labelRes = info.activityInfo.labelRes.takeIf { it != 0 }
                ?: info.activityInfo.applicationInfo.labelRes
            if (tag != null && labelRes != 0) {
                try {
                    val config = Configuration(appContext.resources.configuration)
                    config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
                    return appContext.createPackageContext(info.activityInfo.packageName, 0)
                        .createConfigurationContext(config)
                        .resources.getText(labelRes).toString()
                } catch (e: PackageManager.NameNotFoundException) {
                    // Falls through to the system label.
                } catch (e: RuntimeException) {
                    // Resources.NotFoundException and similar.
                }
            }
        }
        return info.loadLabel(packageManager).toString()
    }

    /** ApplicationInfo.category exists from API 26. Earlier releases get CATEGORY_UNDEFINED. */
    private fun appCategory(info: ResolveInfo): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            info.activityInfo.applicationInfo.category
        } else {
            CATEGORY_UNDEFINED_BEFORE_O
        }

    /** How apps declared themselves as games before ApplicationInfo.category. */
    @Suppress("DEPRECATION")
    private fun isFlaggedAsGame(info: ResolveInfo): Boolean =
        info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_IS_GAME != 0

    /**
     * Renders the icon to [APP_ICON_SIZE_PX] and picks its dominant color from the same bitmap.
     * Runs on [iconDispatcher]; the full-size drawable is not kept.
     */
    private fun loadIcon(info: ResolveInfo): CachedIcon? = try {
        val bitmap = renderIcon(info.loadIcon(packageManager))
        bitmap.prepareToDraw()
        CachedIcon(bitmap.asImageBitmap(), dominantColor(bitmap))
    } catch (e: RuntimeException) {
        Log.w(LOG_TAG, "Icon render failed for ${info.activityInfo.packageName}", e)
        null
    }

    /**
     * Fits the whole drawable, centered, aspect ratio preserved, into the bitmap. Adaptive icons
     * are drawn layer by layer (background, then foreground) because [AdaptiveIconDrawable.draw]
     * clips to the system mask, which would crop the icon.
     */
    private fun renderIcon(drawable: Drawable): Bitmap {
        val bitmap = createBitmap(APP_ICON_SIZE_PX, APP_ICON_SIZE_PX)
        val canvas = Canvas(bitmap)
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: APP_ICON_SIZE_PX
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: APP_ICON_SIZE_PX
        val scale = APP_ICON_SIZE_PX.toFloat() / maxOf(width, height)
        val w = Math.round(width * scale)
        val h = Math.round(height * scale)
        val left = (APP_ICON_SIZE_PX - w) / 2
        val top = (APP_ICON_SIZE_PX - h) / 2
        drawable.setBounds(left, top, left + w, top + h)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            drawable.background?.draw(canvas)
            drawable.foreground?.draw(canvas)
        } else {
            drawable.draw(canvas)
        }
        return bitmap
    }

    private class CachedIcon(val icon: ImageBitmap, val dominantColor: Int?)

    private class LauncherEntry(
        val packageName: String,
        val label: String,
        val category: Int,
        val info: ResolveInfo,
    )

    private companion object {
        /** Same value as ApplicationInfo.CATEGORY_UNDEFINED, which is unavailable before API 26. */
        const val CATEGORY_UNDEFINED_BEFORE_O = -1

        fun packageFilter() = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
    }
}
