package com.example.launchermetro.ui.navigation

import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue

/** What the shared name input is for. The caller decides where it goes on save and on BACK. */
enum class NameMode { NewSection, NewSectionForTile, RenameSection, NewFolderForTile, RenameFolder }

/**
 * Name input for sections and folders, shared by create and rename. Centered at the top, like the city picker.
 * BasicTextField takes DOWN as a cursor move, so DOWN is intercepted and goes to "Guardar" (the same
 * fix as the city picker). IME Done saves too. A blank name is refused and the reason is shown.
 * [onSave] returns false when the caller refuses the name. BACK hides the keyboard first, then calls
 * [onBack]. A tap outside calls [onDismiss].
 */
@Composable
fun SectionNamePanel(
    title: String,
    initialName: String,
    onSave: (String) -> Boolean,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    @OptIn(ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible
    val fieldFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    // Opens with the cursor after the name. At 0, the String overload's default, the TV keyboard takes the word
    // around the cursor as composing text and commits it twice ("PruebaPrueba2").
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialName, selection = TextRange(initialName.length)))
    }
    // The message's resource, resolved where it is drawn, so it follows the language.
    var error by remember { mutableStateOf<Int?>(null) }

    // Newest enabled BACK handler while open, so it runs before the root one.
    BackHandler {
        if (imeVisible) keyboard?.hide() else onBack()
    }

    LaunchedEffect(Unit) {
        fieldFocus.requestFocus()
        keyboard?.show()
    }

    val save: () -> Unit = {
        if (field.text.isBlank()) {
            error = R.string.name_error_empty
        } else if (onSave(field.text.trim())) {
            keyboard?.hide()
        } else {
            error = R.string.name_error_save
        }
    }

    val portrait = isPortraitWindow()
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) }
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
            OverlayTitle(title)
            BasicTextField(
                value = field,
                onValueChange = { new ->
                    // Text over the limit is refused whole: cutting it would break the keyboard's composition.
                    // A name already over the limit can still be shortened.
                    if (new.text.length <= SECTION_NAME_MAX_CHARS || new.text.length <= field.text.length) {
                        // Cursor and composition changes come here too; only new text clears the error.
                        if (new.text != field.text) error = null
                        field = new
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(OVERLAY_ROW_HEIGHT)
                    .focusRequester(fieldFocus)
                    .onFocusChanged {
                        fieldFocused = it.isFocused
                        if (it.isFocused) keyboard?.show()
                    }
                    .navSoundOnFocus()
                    // DOWN would be a cursor move here; it goes to "Guardar" instead. Both events consumed.
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.DirectionDown) {
                            false
                        } else {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboard?.hide()
                                saveFocus.requestFocus()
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
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) { inner() }
                },
            )
            error?.let { message ->
                OverlayText(stringResource(message), modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING))
            }
            OverlayRow(label = stringResource(R.string.action_save), onClick = save, focusRequester = saveFocus)
        }
    }
}
