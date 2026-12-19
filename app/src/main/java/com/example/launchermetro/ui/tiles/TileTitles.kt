package com.example.launchermetro.ui.tiles

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import com.example.launchermetro.data.DEVICE_CITY_FALLBACK_NAME
import com.example.launchermetro.data.FALLBACK_SECTION_ID
import com.example.launchermetro.data.Folder
import com.example.launchermetro.data.GAMES_SECTION_ID
import com.example.launchermetro.data.HOME_SECTION_ID
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.MUSIC_FOLDER_ID
import com.example.launchermetro.data.SOCIAL_SECTION_ID
import com.example.launchermetro.data.TOOLS_FOLDER_ID
import com.example.launchermetro.data.VIDEO_SECTION_ID
import com.example.launchermetro.data.isDefaultName

private const val GOOGLE_FOLDER_ID = "google"

/** Resource of a section the app itself created, or null for an id it does not know. */
@StringRes
private fun sectionNameRes(id: String): Int? = when (id) {
    HOME_SECTION_ID -> R.string.section_home
    VIDEO_SECTION_ID -> R.string.section_video
    GAMES_SECTION_ID -> R.string.section_games
    SOCIAL_SECTION_ID -> R.string.section_social
    FALLBACK_SECTION_ID -> R.string.section_other
    else -> null
}

/** Resource of a folder the app itself created. Any other blank-named folder is just "Carpeta". */
@StringRes
private fun folderNameRes(id: String): Int = when (id) {
    MUSIC_FOLDER_ID -> R.string.folder_default_music
    TOOLS_FOLDER_ID -> R.string.folder_default_tools
    GOOGLE_FOLDER_ID -> R.string.folder_default_google
    else -> R.string.folder_title
}

/** Section name to show: the user's name, or the string for the section's id while it is blank. */
@Composable
fun sectionTitle(section: LauncherSection): String = sectionTitleOf(section.id, section.name)

/** Same as [sectionTitle], for code outside composition. */
fun sectionTitle(context: Context, section: LauncherSection): String = sectionTitleOf(context, section.id, section.name)

/** [sectionTitleOf] for code outside composition. */
internal fun sectionTitleOf(context: Context, id: String, name: String): String {
    if (name.isNotBlank()) return name
    return context.getString(sectionNameRes(id) ?: R.string.section_title)
}

/** Folder name to show: the user's name, or the string for the folder's id while it is blank. */
@Composable
fun folderTitle(folder: Folder): String =
    if (folder.isDefaultName) stringResource(folderNameRes(folder.id)) else folder.name

/** Same as [folderTitle], for code outside composition. */
fun folderTitle(context: Context, folder: Folder): String =
    if (folder.isDefaultName) context.getString(folderNameRes(folder.id)) else folder.name

/** [sectionTitle] from the two fields the grid keeps per group, so the packer does not depend on the language. */
@Composable
internal fun sectionTitleOf(id: String, name: String): String {
    if (name.isNotBlank()) return name
    val res = sectionNameRes(id) ?: R.string.section_title
    return stringResource(res)
}

/** City name to show: the saved placeholder for an unknown place is replaced by the string for it. */
@Composable
internal fun cityDisplayName(name: String): String =
    if (name == DEVICE_CITY_FALLBACK_NAME) stringResource(R.string.device_city_fallback) else name
