package com.example.launchermetro.ui.navigation

import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import com.example.launchermetro.data.hasGenericName
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.example.launchermetro.data.City
import com.example.launchermetro.data.DeviceCityResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the city search shows under the text field. */
private sealed interface CitySearch {
    data object Idle : CitySearch
    data object Searching : CitySearch
    data object NoResults : CitySearch
    data object NetworkError : CitySearch
    class Found(val cities: List<City>) : CitySearch
}

/**
 * City picker for the clock-weather tile: a compact panel centered horizontally, below the top
 * margin so it stays visible above the on-screen keyboard. A text field (search action) and the
 * results list "Name, region, country". OK on a result calls [onPick]; the caller saves it and closes.
 *
 * Searching is debounced and restarted on each change of the query, which cancels the previous
 * search. [searchCities] returns null on a network error. BACK hides the keyboard first, then closes
 * the panel. Tap outside closes it, like the folder panel.
 */
@Composable
fun CityPanel(
    searchCities: suspend (String) -> List<City>?,
    locateDevice: suspend () -> DeviceCityResult,
    onPick: (City) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    @OptIn(ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible
    val fieldFocus = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    // Saved with its cursor: text restored with the cursor at 0 can be committed twice by the TV keyboard.
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var search by remember { mutableStateOf<CitySearch>(CitySearch.Idle) }
    // Set by the IME Search action while a search is still running: focus the first result when it arrives.
    var focusResultsWhenReady by remember { mutableStateOf(false) }
    val resultsFocus = remember { FocusRequester() }
    val resultsState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Scrolls to the top first, so the first result is composed and attached before focus is requested.
    val focusFirstResult: () -> Unit = {
        scope.launch {
            resultsState.scrollToItem(0)
            resultsFocus.requestFocus()
        }
    }
    // "Usar mi ubicación": one lookup at a time. It runs in [scope], so leaving the panel cancels it (the
    // permission dialog included). The message stays until the next try.
    var locating by remember { mutableStateOf(false) }
    var deviceMessage by remember { mutableStateOf<Int?>(null) }
    val useDevice: () -> Unit = {
        if (!locating) {
            locating = true
            deviceMessage = null
            scope.launch {
                when (val result = locateDevice()) {
                    is DeviceCityResult.Found -> onPick(result.city)
                    DeviceCityResult.NoPermission ->
                        deviceMessage = R.string.city_no_location_permission
                    DeviceCityResult.Disabled ->
                        deviceMessage = R.string.city_location_off
                    DeviceCityResult.Unavailable ->
                        deviceMessage = R.string.city_location_failed
                }
                locating = false
            }
        }
    }

    // This is the newest enabled BACK handler while the panel is open, so it runs before the root one.
    BackHandler {
        if (imeVisible) keyboard?.hide() else onClose()
    }

    LaunchedEffect(Unit) {
        fieldFocus.requestFocus()
        keyboard?.show()
    }

    // Results that arrive after the IME Search action move focus to the list. Results that arrive while
    // the user is still typing never do.
    LaunchedEffect(search) {
        if (search is CitySearch.Found && focusResultsWhenReady) {
            focusResultsWhenReady = false
            resultsState.scrollToItem(0)
            resultsFocus.requestFocus()
        } else if (search !is CitySearch.Searching) {
            focusResultsWhenReady = false
        }
    }

    // Restarts for every new query, so an older search that is still running is cancelled.
    LaunchedEffect(query.text) {
        val text = query.text.trim()
        if (text.length < CITY_MIN_QUERY_LENGTH) {
            search = CitySearch.Idle
            return@LaunchedEffect
        }
        search = CitySearch.Searching
        delay(CITY_SEARCH_DEBOUNCE_MS)
        val found = searchCities(text)
        search = when {
            found == null -> CitySearch.NetworkError
            found.isEmpty() -> CitySearch.NoResults
            else -> CitySearch.Found(found)
        }
    }

    val portrait = isPortraitWindow()
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) }
            // Portrait phone: stay below the status bar and above the keyboard (landscape is unchanged).
            .then(if (portrait) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier),
    ) {
        OverlayPanel(
            entry = fieldFocus,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = CITY_PANEL_TOP_MARGIN)
                .width(OVERLAY_DIALOG_WIDTH),
            scrollable = false,
        ) {
            OverlayTitle(stringResource(R.string.city_title))
            // First row: the device's city. Asks for the location permission only when chosen.
            OverlayRow(label = stringResource(if (locating) R.string.city_locating else R.string.city_use_location), onClick = useDevice)
            deviceMessage?.let { StatusText(stringResource(it)) }
            BasicTextField(
                value = query,
                onValueChange = { new ->
                    // Cursor and composition changes come here too (hiding the keyboard ends a composition).
                    if (new.text != query.text) focusResultsWhenReady = false
                    query = new
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(OVERLAY_ROW_HEIGHT)
                    .focusRequester(fieldFocus)
                    // D-pad or touch on the field brings up the keyboard.
                    .onFocusChanged {
                        fieldFocused = it.isFocused
                        if (it.isFocused) keyboard?.show()
                    }
                    .navSoundOnFocus()
                    // The field would use DOWN as a cursor move, so with results shown DOWN goes to the list.
                    // Both key events are consumed, so the field gets no KeyUp either.
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.DirectionDown || search !is CitySearch.Found) {
                            false
                        } else {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboard?.hide()
                                focusFirstResult()
                            }
                            true
                        }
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
                    when (search) {
                        is CitySearch.Found -> focusFirstResult()
                        CitySearch.Searching -> focusResultsWhenReady = true
                        else -> Unit
                    }
                }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) { inner() }
                },
            )
            val current = search
            when (current) {
                CitySearch.Idle -> Unit
                CitySearch.Searching -> StatusText(stringResource(R.string.city_searching))
                CitySearch.NoResults -> StatusText(stringResource(R.string.search_no_results))
                CitySearch.NetworkError -> StatusText(stringResource(R.string.city_network_error))
                is CitySearch.Found -> LazyColumn(
                    state = resultsState,
                    modifier = Modifier.heightIn(max = CITY_RESULTS_MAX_HEIGHT),
                    verticalArrangement = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
                ) {
                    itemsIndexed(current.cities, key = { _, city -> "${city.latitude},${city.longitude}" }) { index, city ->
                        OverlayRow(
                            label = city.label(),
                            onClick = { onPick(city) },
                            focusRequester = if (index == 0) resultsFocus else null,
                            modifier = if (index > 0) Modifier.separatorAbove() else Modifier,
                        )
                    }
                }
            }
            OverlayText(
                text = stringResource(R.string.city_data_credit),
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
                fontSize = CITY_ATTRIBUTION_SIZE,
            )
        }
    }
}

@Composable
private fun StatusText(text: String) {
    OverlayText(text, modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING))
}

/** "Name, region, country", skipping the parts that are missing. */
@Composable
private fun City.label(): String =
    listOfNotNull(if (hasGenericName) stringResource(R.string.device_city_fallback) else name, region, country).filter { it.isNotBlank() }.joinToString(", ")
