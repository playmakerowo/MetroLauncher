package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.launchermetro.R
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.Folder
import kotlinx.coroutines.flow.StateFlow
import java.text.Collator

/** One line of the slot dropdown. Headings are not focusable. */
private sealed interface SlotRow {
    val key: String

    data class Heading(val titleRes: Int) : SlotRow {
        override val key = "h:$titleRes"
    }

    data class Widget(val rowKey: String, val labelRes: Int) : SlotRow {
        override val key = "w:$rowKey"
    }

    data class App(val packageName: String, val label: String, val icon: ImageBitmap?) : SlotRow {
        override val key = "a:$packageName"
    }
}

/**
 * Dropdown of an empty slot in the move mode, two groups: "Widgets" (the built-in ones not on the home screen, same
 * names as the "Widgets" panel) and "Apps" (every installed app hidden from home and not inside a folder, by name,
 * with its icon). An empty group is not drawn; with both empty the only row is "everything is already on home", and
 * OK on it closes the dropdown, like BACK ([onClose], in the caller). The list is lazy and limited in height.
 * OK on a row calls [onPickWidget] or [onPickApp]; the caller places it in the slot.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SlotWidgetsPanel(
    hiddenWidgetsFlow: StateFlow<Set<String>>,
    appsFlow: StateFlow<List<AppItem>>,
    hiddenPackagesFlow: StateFlow<Set<String>>,
    foldersFlow: StateFlow<List<Folder>>,
    onPickWidget: (key: String) -> Unit,
    onPickApp: (packageName: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hiddenWidgets by hiddenWidgetsFlow.collectAsState()
    val apps by appsFlow.collectAsState()
    val hiddenPackages by hiddenPackagesFlow.collectAsState()
    val folders by foldersFlow.collectAsState()
    val rows = remember(hiddenWidgets, apps, hiddenPackages, folders) {
        val inFolder = folders.flatMapTo(HashSet()) { it.packages }
        val widgets = ACCESSORY_ROWS.filter { it.key in hiddenWidgets }
        val collator = Collator.getInstance()
        val hiddenApps = apps
            .filter { it.packageName in hiddenPackages && it.packageName !in inFolder }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
        buildList<SlotRow> {
            if (widgets.isNotEmpty()) {
                add(SlotRow.Heading(R.string.settings_blocks))
                widgets.forEach { add(SlotRow.Widget(it.key, it.labelRes)) }
            }
            if (hiddenApps.isNotEmpty()) {
                add(SlotRow.Heading(R.string.slot_section_apps))
                hiddenApps.forEach { add(SlotRow.App(it.packageName, it.label, it.icon)) }
            }
        }
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    val firstFocusable = rows.firstOrNull { it !is SlotRow.Heading }?.key
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_DROPDOWN_WIDTH), scrollable = false) {
        OverlayTitle(stringResource(R.string.slot_add))
        if (rows.isEmpty()) {
            OverlayRow(stringResource(R.string.slot_nothing_to_add), onClose, focusRequester = first)
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = SLOT_LIST_MAX_HEIGHT),
                verticalArrangement = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
            ) {
                itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
                    val requester = if (row.key == firstFocusable) first else null
                    val line = if (index > 0) Modifier.separatorAbove() else Modifier
                    when (row) {
                        is SlotRow.Heading -> Text(
                            text = stringResource(row.titleRes),
                            modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
                            color = OVERLAY_TEXT_COLOR.copy(alpha = SLOT_HEADING_ALPHA),
                            fontSize = SLOT_HEADING_SIZE,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        is SlotRow.Widget -> OverlayIconRow(
                            icon = { PlusGlyph() },
                            label = stringResource(row.labelRes),
                            onClick = { onPickWidget(row.rowKey) },
                            focusRequester = requester,
                            modifier = line,
                        )
                        is SlotRow.App -> OverlayIconRow(
                            icon = {
                                val icon = row.icon
                                if (icon != null) {
                                    Image(icon, contentDescription = null, modifier = Modifier.size(OVERLAY_ICON_SIZE))
                                } else {
                                    PlusGlyph()
                                }
                            },
                            label = row.label,
                            onClick = { onPickApp(row.packageName) },
                            focusRequester = requester,
                            modifier = line,
                        )
                    }
                }
            }
        }
    }
}
