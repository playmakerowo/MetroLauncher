package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.data.VpnApp

/**
 * Dropdown anchored to the VPN icon. The first row is a flat Metro switch: OK disconnects or reconnects, with the
 * system consent dialog handled by the caller. The app and system-settings rows follow, as before. Focus lands on the
 * switch, including when the VPN drops but this VPN app can reconnect.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun VpnPanel(
    apps: List<VpnApp>,
    vpnOn: Boolean,
    vpnWorking: Boolean,
    consentHint: Boolean,
    onToggleVpn: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSettings: () -> Unit,
    switchFocus: FocusRequester = remember { FocusRequester() },
    showSwitch: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // Without the switch (Play build) the first row of the list takes the focus.
    val firstRowFocus = remember { FocusRequester() }
    val entry = if (showSwitch) switchFocus else firstRowFocus
    // First opening: focus the entry. Later, only when the switch row goes away (the VPN was cut and cannot come
    // back from here): focus moves to the first app row. A switch row that returns never takes the focus.
    val opened = remember { BooleanArray(1) }
    LaunchedEffect(showSwitch) {
        val first = !opened[0]
        opened[0] = true
        if (first) {
            runCatching { entry.requestFocus() }
        } else if (!showSwitch) {
            withFrameNanos { }
            runCatching { firstRowFocus.requestFocus() }
        }
    }
    val stateText = stringResource(
        if (vpnWorking) R.string.vpn_state_working else if (vpnOn) R.string.vpn_state_on else R.string.vpn_state_off,
    )
    OverlayPanel(entry = entry, modifier = modifier.width(OVERLAY_DROPDOWN_WIDTH)) {
        OverlayTitle(stringResource(R.string.vpn_title))
        if (showSwitch) OverlayItem(
            onClick = onToggleVpn,
            modifier = Modifier
                .fillMaxWidth()
                .height(OVERLAY_ROW_HEIGHT)
                .semantics(mergeDescendants = true) {
                    role = Role.Switch
                    toggleableState = if (vpnOn) ToggleableState.On else ToggleableState.Off
                },
            focusRequester = switchFocus,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VpnSwitchGlyph(on = vpnOn)
                Spacer(Modifier.width(OVERLAY_ROW_PADDING))
                OverlayText(stringResource(R.string.vpn_switch), modifier = Modifier.weight(1f))
                OverlayText(stateText)
            }
        }
        if (showSwitch && consentHint) {
            Text(
                text = stringResource(R.string.vpn_consent_hint),
                color = OVERLAY_TEXT_COLOR.copy(alpha = SETUP_BODY_ALPHA),
                fontSize = CITY_ATTRIBUTION_SIZE,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
            )
        }
        Text(
            text = stringResource(R.string.vpn_body),
            color = OVERLAY_TEXT_COLOR.copy(alpha = SETUP_BODY_ALPHA),
            fontSize = OVERLAY_TEXT_SIZE,
        )
        apps.forEachIndexed { index, app ->
            OverlayIconRow(
                icon = { VpnGlyph() },
                label = app.label,
                onClick = { onOpenApp(app.packageName) },
                focusRequester = if (!showSwitch && index == 0) firstRowFocus else null,
            )
        }
        OverlayIconRow(
            icon = { GearGlyph() },
            label = stringResource(R.string.vpn_settings),
            onClick = onOpenSettings,
            focusRequester = if (!showSwitch && apps.isEmpty()) firstRowFocus else null,
        )
    }
}
