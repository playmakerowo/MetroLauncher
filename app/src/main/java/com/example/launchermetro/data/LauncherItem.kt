package com.example.launchermetro.data

import androidx.compose.runtime.Immutable

/** One top-level tile: an app, a folder or a built-in tile. [key] is stable across list updates. */
sealed interface LauncherItem {
    /** `packageName` for apps, `"folder:" + id` for folders, `"widget:…"` for built-in tiles. */
    val key: String
}

/** A top-level app tile. */
@Immutable
data class AppEntry(val app: AppItem) : LauncherItem {
    override val key: String get() = app.packageName
}

/** A folder tile. [apps] are the installed members, in folder order. Empty when none are installed. */
@Immutable
data class FolderEntry(val folder: Folder, val apps: List<AppItem>) : LauncherItem {
    override val key: String get() = FOLDER_KEY_PREFIX + folder.id
}

/** The built-in clock-weather tile. Not an installed app. */
data object ClockEntry : LauncherItem {
    override val key = CLOCK_KEY
}

/** The built-in weekly forecast tile. */
data object WeeklyWeatherEntry : LauncherItem {
    override val key = WEEKLY_WEATHER_KEY
}

/** The built-in memory and storage tile. */
data object SystemEntry : LauncherItem {
    override val key = SYSTEM_KEY
}

/** The built-in suggested wallpapers tile. */
data object WallpapersEntry : LauncherItem {
    override val key = WALLPAPERS_KEY
}

/** The built-in connection block. Data: [AppRepository.networkState]. */
data object NetworkEntry : LauncherItem {
    override val key = NETWORK_KEY
}

/** The built-in time and date block. Needs no data from the repository. */
data object SimpleClockEntry : LauncherItem {
    override val key = SIMPLE_CLOCK_KEY
}

/** The built-in month calendar block. Needs no data from the repository. */
data object CalendarEntry : LauncherItem {
    override val key = CALENDAR_KEY
}

/** The built-in recent apps block. Data: [AppRepository.recentApps]. */
data object RecentAppsEntry : LauncherItem {
    override val key = RECENT_APPS_KEY
}

/**
 * The built-in "Más apps" tile. Last until the user places it (section and pin, see
 * [AppRepository.placeTile]); never hidden, never in a folder, never in the saved order.
 */
data object MoreAppsEntry : LauncherItem {
    override val key = MORE_APPS_KEY
}

/** Built-in tiles that get a random first place. See [seedAccessories]. */
internal val ACCESSORY_WIDGETS: List<LauncherItem> =
    listOf(WeeklyWeatherEntry, SystemEntry, WallpapersEntry)

/** Built-in tiles that are off until the user shows them. They are not seeded. */
internal val OPTIONAL_WIDGETS: List<LauncherItem> =
    listOf(NetworkEntry, SimpleClockEntry, CalendarEntry, RecentAppsEntry)

/** Built-in tiles that can be moved and hidden. */
internal val MOVABLE_WIDGETS: List<LauncherItem> =
    listOf<LauncherItem>(ClockEntry) + ACCESSORY_WIDGETS + OPTIONAL_WIDGETS

/** What this item contributes to the saved order. */
internal fun LauncherItem.orderKeys(): List<String> = when (this) {
    is AppEntry -> listOf(app.packageName)
    is FolderEntry -> apps.map { it.packageName }
    ClockEntry, WeeklyWeatherEntry, SystemEntry, WallpapersEntry,
    NetworkEntry, SimpleClockEntry, CalendarEntry, RecentAppsEntry -> listOf(key)
    MoreAppsEntry -> emptyList()
}

/**
 * Removes [hidden] items (packageNames and built-in tile keys) from the top level and from folders.
 * A folder whose installed members are all hidden is left out; a folder with no installed members
 * stays.
 */
internal fun List<LauncherItem>.withoutHidden(hidden: Set<String>): List<LauncherItem> {
    if (hidden.isEmpty()) return this
    return mapNotNull { item ->
        when (item) {
            is AppEntry -> item.takeIf { it.app.packageName !in hidden }
            is FolderEntry -> {
                val visible = item.apps.filterNot { it.packageName in hidden }
                when {
                    visible.size == item.apps.size -> item
                    visible.isEmpty() -> null
                    else -> item.copy(apps = visible)
                }
            }
            ClockEntry, WeeklyWeatherEntry, SystemEntry, WallpapersEntry,
            NetworkEntry, SimpleClockEntry, CalendarEntry, RecentAppsEntry ->
                item.takeIf { it.key !in hidden }
            MoreAppsEntry -> item
        }
    }
}

/**
 * Builds the full movable list, hidden items included, from [folders] and [apps], which must be
 * sorted by [order]. Apps in a folder are removed from the top level. A folder sits at the position
 * of its first member in [apps]; folders with no installed member go at the end. If an app is
 * listed in several folders, the first folder wins.
 *
 * Each of [MOVABLE_WIDGETS] is included once, at its place in [order]. Without one, the clock goes
 * first and the others after the apps.
 */
internal fun buildLauncherItems(
    apps: List<AppItem>,
    folders: List<Folder>,
    order: List<String>,
): List<LauncherItem> {
    val appsByPackage = apps.associateBy { it.packageName }
    val owner = HashMap<String, String>()
    for (folder in folders) {
        for (packageName in folder.packages) {
            if (packageName in appsByPackage) owner.putIfAbsent(packageName, folder.id)
        }
    }

    val members = folders.associate { it.id to ArrayList<AppItem>() }
    for (folder in folders) {
        for (packageName in folder.packages.distinct()) {
            if (owner[packageName] == folder.id) members.getValue(folder.id).add(appsByPackage.getValue(packageName))
        }
    }

    val foldersById = folders.associateBy { it.id }
    val emitted = HashSet<String>()
    val rank = HashMap<String, Int>()
    order.forEachIndexed { index, key -> rank.putIfAbsent(key, index) }
    val (placedWidgets, unplacedWidgets) = MOVABLE_WIDGETS.partition { it.key in rank || it == ClockEntry }
    val widgets = placedWidgets.sortedBy { rank[it.key] ?: -1 }
    var nextWidget = 0
    val result = ArrayList<LauncherItem>(apps.size + MOVABLE_WIDGETS.size)
    for (app in apps) {
        val appRank = rank[app.packageName] ?: Int.MAX_VALUE
        while (nextWidget < widgets.size && (rank[widgets[nextWidget].key] ?: -1) < appRank) {
            result += widgets[nextWidget++]
        }
        val folderId = owner[app.packageName]
        if (folderId == null) {
            result += AppEntry(app)
        } else if (emitted.add(folderId)) {
            result += FolderEntry(foldersById.getValue(folderId), members.getValue(folderId))
        }
    }
    while (nextWidget < widgets.size) result += widgets[nextWidget++]
    result += unplacedWidgets
    for (folder in folders) {
        if (folder.id !in emitted) result += FolderEntry(folder, emptyList())
    }
    return result
}
