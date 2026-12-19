package com.example.launchermetro.ui.navigation

import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import com.example.launchermetro.ui.tiles.folderTitle
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.example.launchermetro.data.Folder

/**
 * "Carpeta…" submenu of an app, in the tile's dropdown: every folder, then "Nueva carpeta…". Picking a
 * folder moves the app into it; the caller closes the menu.
 */
@Composable
fun TileFoldersPanel(
    folders: List<Folder>,
    onPick: (folderId: String) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_DROPDOWN_WIDTH)) {
        OverlayTitle(stringResource(R.string.folder_title))
        folders.forEachIndexed { index, folder ->
            OverlayRow(
                label = folderTitle(folder),
                onClick = { onPick(folder.id) },
                focusRequester = if (index == 0) first else null,
            )
        }
        OverlayRow(
            label = stringResource(R.string.folder_new),
            onClick = onNew,
            focusRequester = if (folders.isEmpty()) first else null,
        )
    }
}

/** Dropdown for an app long-pressed inside an open folder, anchored to it by the caller. */
@Composable
fun FolderAppPanel(
    title: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_DROPDOWN_WIDTH)) {
        OverlayTitle(title)
        OverlayIconRow(icon = { OpenGlyph() }, label = stringResource(R.string.action_open), onClick = onOpen, focusRequester = first)
        OverlayIconRow(icon = { RemoveGlyph() }, label = stringResource(R.string.folder_remove_app), onClick = onRemove)
    }
}
