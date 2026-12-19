package com.example.launchermetro.ui.navigation

import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import com.example.launchermetro.ui.tiles.sectionTitle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.example.launchermetro.data.LauncherSection

/**
 * "Sección" submenu of a tile, in the tile's dropdown: every section (the current one marked with a
 * dot), then "Nueva sección…". Picking a section moves the tile to its end; the caller closes the menu.
 */
@Composable
fun TileSectionsPanel(
    sections: List<LauncherSection>,
    currentId: String?,
    onPick: (sectionId: String) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_DROPDOWN_WIDTH)) {
        OverlayTitle(stringResource(R.string.section_title))
        sections.forEachIndexed { index, section ->
            OverlayRow(
                label = (if (section.id == currentId) "• " else "") + sectionTitle(section),
                onClick = { onPick(section.id) },
                focusRequester = if (index == 0) first else null,
            )
        }
        OverlayRow(
            label = stringResource(R.string.section_new),
            onClick = onNew,
            focusRequester = if (sections.isEmpty()) first else null,
        )
    }
}

/** Settings "Secciones": every section, OK opens its actions; then "Nueva sección…". */
@Composable
fun SectionListPanel(
    sections: List<LauncherSection>,
    onOpen: (sectionId: String) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(stringResource(R.string.settings_sections))
        sections.forEachIndexed { index, section ->
            OverlayRow(
                label = sectionTitle(section),
                onClick = { onOpen(section.id) },
                focusRequester = if (index == 0) first else null,
            )
        }
        OverlayRow(
            label = stringResource(R.string.section_new),
            onClick = onNew,
            focusRequester = if (sections.isEmpty()) first else null,
        )
    }
}

/**
 * Actions of one section. "Mover antes" and "Mover después" are shown only when the section is not at
 * that end. "Eliminar" is not shown for the fallback section, which cannot be deleted.
 */
@Composable
fun SectionActionsPanel(
    name: String,
    canMoveBefore: Boolean,
    canMoveAfter: Boolean,
    canDelete: Boolean,
    onRename: () -> Unit,
    onMoveBefore: () -> Unit,
    onMoveAfter: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(name)
        OverlayRow(label = stringResource(R.string.section_rename), onClick = onRename, focusRequester = first)
        if (canMoveBefore) OverlayRow(label = stringResource(R.string.section_move_before), onClick = onMoveBefore)
        if (canMoveAfter) OverlayRow(label = stringResource(R.string.section_move_after), onClick = onMoveAfter)
        if (canDelete) OverlayRow(label = stringResource(R.string.action_delete), onClick = onDelete)
    }
}

/**
 * One confirmation before deleting a section or a folder. "Cancelar" has the first focus, so a press is
 * safe. [message] names it and says where its apps go; it wraps to up to four lines.
 */
@Composable
fun ConfirmDeletePanel(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(title)
        OverlayWrappedText(message)
        OverlayRow(label = stringResource(R.string.action_cancel), onClick = onCancel, focusRequester = first)
        OverlayRow(label = stringResource(R.string.action_delete), onClick = onConfirm)
    }
}

/** Body text that wraps to up to four lines, for panels where [OverlayText] would cut it. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OverlayWrappedText(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
        color = OVERLAY_TEXT_COLOR,
        fontSize = OVERLAY_TEXT_SIZE,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
    )
}
