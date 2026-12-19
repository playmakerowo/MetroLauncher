package com.example.launchermetro.data

/** A folder is seeded only when it gets at least this many apps. */
private const val MIN_SEEDED_APPS = 2

/** Same value as ApplicationInfo.CATEGORY_AUDIO. The constant itself is API 26+, minSdk is 24. */
private const val CATEGORY_AUDIO = 1

/**
 * Herramientas members by package name. The brief also asked for CATEGORY_TOOLS, which does not
 * exist in ApplicationInfo (android-37 SDK), so this list is the only rule for now.
 */
private val TOOLS_PACKAGES = setOf(
    "com.android.calculator2",
    "com.android.calendar",
    "com.android.deskclock",
    "com.android.documentsui",
    "com.android.settings",
)

private class DefaultRule(
    val id: String,
    val name: String,
    val matches: (packageName: String, category: Int) -> Boolean,
)

/** Priority order: an app goes to the first rule that matches it. */
private val DEFAULT_RULES = listOf(
    // A blank name means "not renamed": the UI shows the string resource for the id (music, tools).
    // "Google" is a brand and is the same in every language.
    DefaultRule(MUSIC_FOLDER_ID, "") { packageName, category ->
        category == CATEGORY_AUDIO ||
            ".music" in packageName || ".audio" in packageName
    },
    DefaultRule("google", "Google") { packageName, _ -> packageName.startsWith("com.google.") },
    DefaultRule(TOOLS_FOLDER_ID, "") { packageName, _ -> packageName in TOOLS_PACKAGES },
)

internal const val MUSIC_FOLDER_ID = "music"
internal const val TOOLS_FOLDER_ID = "tools"

/** Names saved by earlier versions. A saved name equal to the one of its id counts as not renamed. */
private val LEGACY_FOLDER_NAMES = mapOf(MUSIC_FOLDER_ID to "Música", TOOLS_FOLDER_ID to "Herramientas")

/** The name to save for folder [id]: blank when [name] is the old default of that id. */
internal fun migratedFolderName(id: String, name: String): String =
    if (LEGACY_FOLDER_NAMES[id] == name) "" else name

/**
 * True for the app's own music and tools folders while the user has not renamed them: [Folder.name]
 * is blank and the UI shows the string resource for [Folder.id].
 */
val Folder.isDefaultName: Boolean get() = name.isBlank()

/**
 * First-run folders from installed apps. [categories] maps packageName to ApplicationInfo.category,
 * in the order the apps should appear inside each folder. Each app joins at most one default folder.
 */
internal fun defaultFolders(categories: Map<String, Int>): List<Folder> {
    val claimed = HashSet<String>()
    return DEFAULT_RULES.mapNotNull { rule ->
        val members = categories.entries
            .filter { (packageName, category) ->
                packageName !in claimed && rule.matches(packageName, category)
            }
            .map { it.key }
        if (members.size < MIN_SEEDED_APPS) return@mapNotNull null
        claimed += members
        Folder(rule.id, rule.name, members)
    }
}
