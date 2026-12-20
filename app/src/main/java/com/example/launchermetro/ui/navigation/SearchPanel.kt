package com.example.launchermetro.ui.navigation

import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import androidx.compose.ui.platform.LocalConfiguration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.ui.tiles.AppTile
import com.example.launchermetro.ui.tiles.DefaultTileColors
import com.example.launchermetro.ui.tiles.FOLDER_APPS_ARRANGEMENT
import com.example.launchermetro.ui.tiles.FOLDER_APPS_CELL_SIZE
import com.example.launchermetro.ui.tiles.FOLDER_APPS_CONTENT_PADDING
import com.example.launchermetro.ui.tiles.FOLDER_APPS_EDGE_PADDING
import com.example.launchermetro.ui.tiles.TILE_ACCENT_CYCLE
import com.example.launchermetro.ui.tiles.TILE_GUTTER
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val SEARCH_APP_CONTENT_TYPE = "searchApp"

private val NoLongPress: (bounds: Rect) -> Unit = {}
private val NoFocusReport: (packageName: String) -> Unit = {}

/** Accents, once a name is decomposed (NFD). */
private val CombiningMarks = Regex("\\p{Mn}+")

/** An app with its name ready for matching, so typing never normalizes the names again. */
private class SearchEntry(val app: AppItem) {
    val name: String = normalizeForSearch(app.label)
}

private fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text.trim(), Normalizer.Form.NFD).replace(CombiningMarks, "").lowercase(Locale.ROOT)

/** True when [query] is found in this name at the start of a word. */
private fun String.hasWordStartingWith(query: String): Boolean {
    var index = indexOf(query)
    while (index >= 0) {
        if (index == 0 || !this[index - 1].isLetterOrDigit()) return true
        index = indexOf(query, index + 1)
    }
    return false
}

/** Apps whose name contains [text], the ones with a word starting with it first. Each part keeps the list order. */
private fun List<SearchEntry>.matching(text: String): List<AppItem> {
    val query = normalizeForSearch(text)
    if (query.isEmpty()) return map { it.app }
    val (first, rest) = filter { query in it.name }.partition { it.name.hasWordStartingWith(query) }
    return (first + rest).map { it.app }
}

/**
 * App search, with the look of an open folder: a text field and a close "X" over a grid of every installed app
 * in [appsFlow], the ones hidden from the home screen or inside folders included. The grid filters as the user
 * types, ignoring case and accents, and keeps its size whatever the number of results. The query starts empty
 * each time.
 *
 * Keys: the field has the first focus, which brings up the keyboard, as in the other inputs; OK brings it up
 * again after BACK. DOWN, or the keyboard's search action, goes to the first result. RIGHT at the end of the
 * text goes to the "X". UP from the first row returns to the field. BACK hides the keyboard first, then closes.
 *
 * OK on a result calls [onLaunch]; the caller launches the app and closes the panel. [modifier] should fill the
 * screen; the panel is centered in the part the system bars and the keyboard leave free.
 */
@Composable
fun SearchPanel(
    appsFlow: StateFlow<List<AppItem>>,
    onLaunch: (packageName: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Applied to the panel box itself: the caller's open/close animation. */
    panelModifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // Closing animation: the same content, inert (see LocalPanelClosing).
    val closing = LocalPanelClosing.current
    @OptIn(ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible
    val apps by appsFlow.collectAsState()
    // The current language: the app override, read on each composition, so a change re-sorts.
    val locale = LocalConfiguration.current.locales[0]
    val entries = remember(apps, locale) {
        val collator = Collator.getInstance(locale)
        apps.sortedWith { a, b -> collator.compare(a.label, b.label) }.map { SearchEntry(it) }
    }
    var query by remember { mutableStateOf(TextFieldValue()) }
    val results by remember(entries) { derivedStateOf { entries.matching(query.text) } }

    val fieldFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val firstResult = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    // Scrolls to the top first, so the first result is composed and attached before focus is requested.
    val focusFirstResult: () -> Unit = {
        if (results.isNotEmpty()) {
            keyboard?.hide()
            scope.launch {
                gridState.scrollToItem(0)
                if (results.isNotEmpty()) firstResult.requestFocus()
            }
        }
    }

    // Newest enabled BACK handler while open, so it runs before the root one.
    BackHandler(enabled = !closing) {
        if (imeVisible) keyboard?.hide() else onClose()
    }
    // The keyboard closes as the panel starts to close.
    LaunchedEffect(closing) { if (closing) keyboard?.hide() }
    LaunchedEffect(Unit) {
        fieldFocus.requestFocus()
        keyboard?.show()
    }
    // The lazy grid follows its first visible app when the list changes; new results are read from the top.
    LaunchedEffect(query.text) { gridState.scrollToItem(0) }

    val columns = searchColumns()
    val gridWidth = cellsExtent(columns)

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (closing) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) })
            // The keyboard is part of these insets, so the panel moves up and shrinks to stay above it.
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        OverlayPanel(
            entry = fieldFocus,
            modifier = panelModifier,
            scrollable = false,
            color = OVERLAY_FOLDER_PANEL_COLOR,
            padding = FOLDER_PANEL_PADDING,
            // The caller animates the whole panel (PanelTransition).
            entrance = false,
            separators = false,
        ) {
            Row(
                modifier = Modifier.width(gridWidth),
                horizontalArrangement = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .weight(1f)
                        .height(OVERLAY_ROW_HEIGHT)
                        .focusRequester(fieldFocus)
                        .onFocusChanged {
                            fieldFocused = it.isFocused
                            if (it.isFocused) keyboard?.show()
                        }
                        .navSoundOnFocus()
                        // Keys the field would take as cursor moves. Both events of a press are consumed.
                        // RIGHT leaves the field only from the end of the text.
                        .onPreviewKeyEvent { event ->
                            val cursor = query.selection
                            val atEnd = cursor.collapsed && cursor.end == query.text.length
                            val handled = event.key == Key.DirectionDown || event.key == Key.DirectionCenter ||
                                (event.key == Key.DirectionRight && atEnd)
                            if (handled && event.type == KeyEventType.KeyDown) {
                                when (event.key) {
                                    Key.DirectionDown -> focusFirstResult()
                                    Key.DirectionCenter -> keyboard?.show()
                                    else -> closeFocus.requestFocus()
                                }
                            }
                            handled
                        }
                        .background(if (fieldFocused) OVERLAY_FOCUS_FILL else OVERLAY_FIELD_FILL)
                        .border(
                            width = OVERLAY_FOCUS_BORDER_WIDTH,
                            color = if (fieldFocused) OVERLAY_FOCUS_BORDER else Color.Transparent,
                            shape = RectangleShape,
                        )
                        .padding(horizontal = OVERLAY_ROW_PADDING),
                    singleLine = true,
                    textStyle = TextStyle(color = OVERLAY_TEXT_COLOR, fontSize = OVERLAY_TEXT_SIZE),
                    cursorBrush = SolidColor(OVERLAY_TEXT_COLOR),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        focusFirstResult()
                    }),
                    decorationBox = { inner ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SearchGlyph()
                            Spacer(Modifier.width(OVERLAY_ROW_PADDING))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.text.isEmpty()) {
                                    OverlayText(stringResource(R.string.search_hint), modifier = Modifier.alpha(SEARCH_HINT_ALPHA))
                                }
                                inner()
                            }
                        }
                    },
                )
                OverlayItem(
                    onClick = { if (!closing) onClose() },
                    modifier = Modifier
                        .size(OVERLAY_BUTTON_SIZE)
                        .focusProperties { left = fieldFocus }
                        .onPreviewKeyEvent { event ->
                            if (event.key != Key.DirectionDown) {
                                false
                            } else {
                                if (event.type == KeyEventType.KeyDown) focusFirstResult()
                                true
                            }
                        },
                    focusRequester = closeFocus,
                    contentAlignment = Alignment.Center,
                ) {
                    OverlayText(stringResource(R.string.close_glyph))
                }
            }
            // Fixed height, less only when the screen or the keyboard leaves less room.
            val resultsModifier = Modifier
                .weight(1f, fill = false)
                .size(gridWidth, cellsExtent(SEARCH_VISIBLE_ROWS))
            if (results.isEmpty()) {
                // Nothing to say while the app list is still loading.
                Box(modifier = resultsModifier, contentAlignment = Alignment.Center) {
                    if (entries.isNotEmpty()) OverlayText(stringResource(R.string.search_no_results))
                }
            } else {
                val cells = remember(columns) { GridCells.Fixed(columns) }
                val firstRowModifier = remember { Modifier.focusProperties { up = fieldFocus } }
                LazyVerticalGrid(
                    columns = cells,
                    state = gridState,
                    // Thin scroll bar (as in the open folder), in the right edge padding, so tiles do not move. Drawn
                    // only when the rows do not fit the real visible height (keyboard included). The scroll state is
                    // read while drawing: scrolling redraws the bar and recomposes nothing.
                    modifier = resultsModifier.drawWithContent {
                        drawContent()
                        val rows = (results.size + columns - 1) / columns
                        val pitch = (FOLDER_APPS_CELL_SIZE + TILE_GUTTER).toPx()
                        val edge = FOLDER_APPS_EDGE_PADDING.toPx()
                        val content = rows * pitch - TILE_GUTTER.toPx() + edge * 2
                        val range = content - size.height
                        if (range > 0f) {
                            val width = OVERLAY_SCROLLBAR_WIDTH.toPx()
                            val left = size.width - width
                            drawRect(OVERLAY_SCROLLBAR_TRACK_COLOR, Offset(left, 0f), Size(width, size.height))
                            val thumb = (size.height * size.height / content)
                                .coerceAtLeast(OVERLAY_SCROLLBAR_MIN_THUMB.toPx())
                                .coerceAtMost(size.height)
                            val scrolled = (gridState.firstVisibleItemIndex / columns) * pitch +
                                gridState.firstVisibleItemScrollOffset
                            val top = (size.height - thumb) * (scrolled / range).coerceIn(0f, 1f)
                            drawRect(OVERLAY_SCROLLBAR_THUMB_COLOR, Offset(left, top), Size(width, thumb))
                        }
                    },
                    contentPadding = FOLDER_APPS_CONTENT_PADDING,
                    horizontalArrangement = FOLDER_APPS_ARRANGEMENT,
                    verticalArrangement = FOLDER_APPS_ARRANGEMENT,
                ) {
                    itemsIndexed(
                        items = results,
                        key = { _, app -> app.packageName },
                        contentType = { _, _ -> SEARCH_APP_CONTENT_TYPE },
                    ) { index, app ->
                        val packageName = app.packageName
                        val onClick: () -> Unit = remember(packageName, onLaunch, closing) {
                            {
                                if (!closing) {
                                    keyboard?.hide()
                                    onLaunch(packageName)
                                }
                            }
                        }
                        AppTile(
                            item = app,
                            width = FOLDER_APPS_CELL_SIZE,
                            height = FOLDER_APPS_CELL_SIZE,
                            background = app.dominantColor?.let { Color(it) } ?: TILE_ACCENT_CYCLE.first(),
                            colors = DefaultTileColors,
                            onClick = onClick,
                            onLongClick = NoLongPress,
                            onFocused = NoFocusReport,
                            focusRequester = if (index == 0) firstResult else null,
                            modifier = if (index < columns) firstRowModifier else Modifier,
                        )
                    }
                }
            }
        }
    }
}

/** Width or height of [count] result cells, with the gutters between them and the room for the focus scale. */
private fun cellsExtent(count: Int) =
    FOLDER_APPS_CELL_SIZE * count + TILE_GUTTER * (count - 1) + FOLDER_APPS_EDGE_PADDING * 2

/** As many columns as fit the window, up to [SEARCH_MAX_COLUMNS]. */
@Composable
private fun searchColumns(): Int {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val free = windowWidth - FOLDER_PANEL_PADDING * 2 - FOLDER_APPS_EDGE_PADDING * 2 + TILE_GUTTER
    return (free / (FOLDER_APPS_CELL_SIZE + TILE_GUTTER)).toInt().coerceIn(1, SEARCH_MAX_COLUMNS)
}
