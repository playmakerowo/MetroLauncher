package com.example.launchermetro.data

import kotlin.random.Random

/** Result of [seedAccessories]: the order to save, and the section of each accessory by key. */
internal class AccessorySeed(val order: List<String>, val sections: Map<String, String>)

/**
 * Gives each accessory tile missing from [order] a random place right after a visible app or
 * folder, in different sections when there are enough. Returns null when nothing is missing or
 * there are no [apps] to spread them among. A key in the saved order counts as seeded, so each
 * accessory gets this only once.
 *
 * [apps] must be sorted by [order]. Saved keys of missing apps stay in the order, because an app is
 * also missing for a moment while it updates.
 */
internal fun seedAccessories(
    apps: List<AppItem>,
    folders: List<Folder>,
    order: List<String>,
    hidden: Set<String>,
    sections: SectionState,
    random: Random = Random.Default,
): AccessorySeed? {
    val savedKeys = order.toHashSet()
    val missing = ACCESSORY_WIDGETS.map { it.key }.filterNot { it in savedKeys }
    if (missing.isEmpty() || apps.isEmpty()) return null

    val newOrder = ArrayList<String>(order.size + apps.size + MOVABLE_WIDGETS.size)
    if (CLOCK_KEY !in savedKeys) newOrder += CLOCK_KEY
    newOrder += order
    apps.mapNotNullTo(newOrder) { app -> app.packageName.takeIf { it !in savedKeys } }

    val tilesBySection = buildLauncherItems(apps, folders, order)
        .withoutHidden(hidden)
        .filter { it is AppEntry || (it is FolderEntry && it.apps.isNotEmpty()) }
        .groupByTo(LinkedHashMap<String, MutableList<LauncherItem>>()) { sections.sectionOf(it.key) }
    if (tilesBySection.isEmpty()) return AccessorySeed(newOrder + missing, emptyMap())

    val sectionIds = tilesBySection.keys.shuffled(random)
    val assigned = HashMap<String, String>()
    missing.forEachIndexed { index, key ->
        val sectionId = sectionIds[index % sectionIds.size]
        val tiles = tilesBySection.getValue(sectionId)
        // Skips the last tile when possible, so the accessory lands among tiles and not at the end.
        val tileIndex = if (tiles.size > 1) random.nextInt(tiles.size - 1) else 0
        val tileKeys = tiles[tileIndex].orderKeys().toHashSet()
        // Two accessories in one section should not end up side by side.
        if (tiles.size > 1) tiles.removeAt(tileIndex)
        newOrder.add(newOrder.indexOfFirst { it in tileKeys } + 1, key)
        assigned[key] = sectionId
    }
    return AccessorySeed(newOrder, assigned)
}
