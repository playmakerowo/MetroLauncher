package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.ui.theme.AccentGreen
import com.example.launchermetro.ui.theme.AccentYellow

/**
 * Disclosure shown before the accessibility settings open (Google Play requirement). The text is split into
 * paragraphs at blank lines and each paragraph is focusable, so D-pad DOWN reads a long text by scrolling. Focus starts
 * on the first paragraph, never on a button, so acceptance cannot be accidental. Nothing is enabled here: "Agree" only
 * opens the system settings, where the user turns the service on. BACK is "Not now" (handled by the caller).
 */
@Composable
fun HomeKeyConsentPanel(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textFocus = remember { FocusRequester() }
    val paragraphs = stringResource(R.string.home_key_consent_text).split("\n\n").filter { it.isNotBlank() }
    LaunchedEffect(Unit) { runCatching { textFocus.requestFocus() } }
    OverlayPanel(entry = textFocus, modifier = modifier.width(OVERLAY_SETUP_PANEL_WIDTH)) {
        OverlayTitle(stringResource(R.string.home_key_consent_title))
        paragraphs.forEachIndexed { index, paragraph ->
            OverlayItem(
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                focusRequester = if (index == 0) textFocus else null,
            ) {
                OverlayText(
                    text = paragraph.trim(),
                    maxLines = Int.MAX_VALUE,
                    modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING, vertical = OVERLAY_PANEL_SPACING),
                )
            }
        }
        OverlayRow(stringResource(R.string.home_key_consent_decline), onDecline)
        OverlayRow(stringResource(R.string.home_key_consent_accept), onAccept)
    }
}

/**
 * Default-home checklist anchored to the bell. Step 1: HOME role / set as default. Step 2: the HOME button really
 * opens us (a competing launcher may hold the real HOME intent on Google TV). While step 1 is pending, step 2 must
 * not offer disabling anything. Text wraps and the panel scrolls. Focus lands on the first pending step.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SetupPanel(
    status: DefaultHomeStatus,
    onSetDefaultHome: () -> Unit,
    onOpenCompetingInfo: (packageName: String) -> Unit,
    onOpenHomeSettings: () -> Unit,
    onAskHomeKey: () -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val step1Focus = remember { FocusRequester() }
    val step2Focus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val firstPending = when {
        !status.stepOneDone -> step1Focus
        !status.configured -> step2Focus
        else -> settingsFocus
    }
    LaunchedEffect(status.stepOneDone, status.configured, status.homeKey) { runCatching { firstPending.requestFocus() } }
    OverlayPanel(entry = firstPending, modifier = modifier.width(OVERLAY_SETUP_PANEL_WIDTH)) {
        OverlayTitle(stringResource(R.string.setup_title))
        Text(
            text = stringResource(R.string.setup_body),
            color = OVERLAY_TEXT_COLOR.copy(alpha = SETUP_BODY_ALPHA),
            fontSize = OVERLAY_TEXT_SIZE,
        )

        OverlayIconRow(
            icon = { SetupStatusGlyph(done = status.stepOneDone, color = if (status.stepOneDone) AccentGreen else AccentYellow) },
            label = stringResource(R.string.setup_step_choose),
            onClick = onSetDefaultHome,
            focusRequester = step1Focus,
            multiline = true,
        )

        val competing = status.competing
        val homeKey = status.homeKey
        if (homeKey != null) {
            // Google's launcher is ahead of us for HOME: this step replaces the competing-launcher instruction.
            val homeKeyDone = homeKey == HomeKeyServiceStatus.Enabled
            OverlayIconRow(
                icon = { SetupStatusGlyph(done = homeKeyDone, color = if (homeKeyDone) AccentGreen else AccentYellow) },
                label = stringResource(R.string.setup_home_key_title),
                onClick = {
                    when {
                        !status.stepOneDone -> onSetDefaultHome()
                        homeKeyDone -> onOpenAccessibilitySettings()
                        else -> onAskHomeKey()
                    }
                },
                focusRequester = step2Focus,
                multiline = true,
            )
            if (!homeKeyDone) {
                Text(
                    text = stringResource(R.string.setup_home_key_text),
                    color = OVERLAY_TEXT_COLOR.copy(alpha = SETUP_BODY_ALPHA),
                    fontSize = OVERLAY_TEXT_SIZE,
                    modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
                )
            }
        }
        if (homeKey == null || competing != null) {
            OverlayIconRow(
                icon = { SetupStatusGlyph(done = status.configured, color = if (status.configured) AccentGreen else AccentYellow) },
                label = stringResource(R.string.setup_step_button),
                onClick = {
                    when {
                        !status.stepOneDone -> onSetDefaultHome()
                        competing != null -> onOpenCompetingInfo(competing.packageName)
                        else -> Unit
                    }
                },
                focusRequester = if (homeKey == null) step2Focus else null,
                multiline = true,
            )
        }

        if (status.stepOneDone && competing != null) {
            Text(
                text = stringResource(R.string.setup_competing, competing.label),
                color = OVERLAY_TEXT_COLOR.copy(alpha = SETUP_BODY_ALPHA),
                fontSize = OVERLAY_TEXT_SIZE,
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
            )
            Text(
                text = stringResource(R.string.setup_competing_adb, competing.packageName),
                color = OVERLAY_TEXT_COLOR.copy(alpha = SETUP_BODY_ALPHA),
                fontSize = CITY_ATTRIBUTION_SIZE,
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
            )
        }
        if (status.configured) {
            Text(
                text = stringResource(R.string.setup_all_done),
                color = AccentGreen,
                fontSize = OVERLAY_TEXT_SIZE,
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
            )
        }
        OverlayIconRow(
            icon = { GearGlyph() },
            label = stringResource(R.string.setup_action_home_settings),
            onClick = onOpenHomeSettings,
            focusRequester = if (status.configured) settingsFocus else null,
        )
    }
}
