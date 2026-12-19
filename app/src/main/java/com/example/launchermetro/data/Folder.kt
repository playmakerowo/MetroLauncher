package com.example.launchermetro.data

import androidx.compose.runtime.Immutable

/**
 * A user folder. [id] is stable and never shown. [packages] keeps the folder's own order and
 * may list apps that are not installed; [LauncherItem] building skips those.
 */
@Immutable
data class Folder(val id: String, val name: String, val packages: List<String>)
