package com.example.launchermetro.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.launchermetro.R
import com.example.launchermetro.data.NetworkState
import com.example.launchermetro.data.NetworkType
import com.example.launchermetro.ui.tiles.GRID_PADDING_HORIZONTAL

/**
 * Top bar below the status bar. The gear is always present; the user icon, setup bell, VPN shield and magnifier are
 * composed only when shown, so LEFT/RIGHT follow the list of visible icons. The chain is
 * gear -> user -> (bell) -> (VPN) -> search; when the gear is the only icon, its RIGHT is cancelled. These are the bar's
 * only focusable nodes: the empty space between them cannot take focus. The grid sends UP to [gearFocus] explicitly,
 * LEFT/RIGHT move along the chain, and DOWN from any calls [onExitDown] (which restores the last focused tile). OK on
 * the gear calls [onOpen], on the user icon [onOpenDeviceSettings], on the bell [onOpenSetup], on the shield
 * [onOpenVpn] and on the magnifier [onOpenSearch]. [onAnchorBounds] gets the gear's bounds; [onSetupBounds] gets the
 * bell's while it exists, [onVpnBounds] the shield's and [onSearchBounds] the magnifier's. When [interactive] is
 * false (a panel is open) no icon can take focus or clicks.
 */
@Composable
fun SettingsBar(
    onOpen: () -> Unit,
    onOpenDeviceSettings: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenVpn: () -> Unit = {},
    onAnchorBounds: (Rect) -> Unit,
    interactive: Boolean,
    gearFocus: FocusRequester,
    userFocus: FocusRequester,
    showUserIcon: Boolean = true,
    onExitDown: () -> Unit,
    editing: Boolean = false,
    onConfirm: () -> Unit = {},
    confirmFocus: FocusRequester = remember { FocusRequester() },
    onConfirmFocusChanged: (Boolean) -> Unit = {},
    onEditDown: () -> Boolean = { false },
    onSearchBounds: (Rect) -> Unit = {},
    showSearchIcon: Boolean = true,
    searchFocus: FocusRequester = remember { FocusRequester() },
    onSetupBounds: (Rect) -> Unit = {},
    onVpnBounds: (Rect) -> Unit = {},
    setupPending: Boolean = false,
    showSetupIcon: Boolean = true,
    setupFocus: FocusRequester = remember { FocusRequester() },
    vpnActive: Boolean = false,
    vpnVisible: Boolean = false,
    vpnFocus: FocusRequester = remember { FocusRequester() },
    showReorderIcon: Boolean = false,
    reorderFocus: FocusRequester = remember { FocusRequester() },
    onOpenReorder: () -> Unit = {},
    onReorderFocusChanged: (Boolean) -> Unit = {},
    showNetworkIcon: Boolean = false,
    networkFocus: FocusRequester = remember { FocusRequester() },
    networkState: () -> NetworkState = { NetworkState.Disconnected },
    onOpenNetwork: () -> Unit = {},
    onNetworkFocusChanged: (Boolean) -> Unit = {},
    onUserFocusChanged: (Boolean) -> Unit = {},
    onSetupFocusChanged: (Boolean) -> Unit = {},
    onVpnFocusChanged: (Boolean) -> Unit = {},
    onSearchFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    /** Portrait: smaller side margins (up to 5 icons plus the magnifier fit 320 dp) and the display cutout is respected. */
    portrait: Boolean = false,
) {
    val settingsDescription = stringResource(R.string.cd_settings)
    val searchDescription = stringResource(R.string.cd_search)
    val reorderDescription = stringResource(R.string.settings_reorder)
    val setupDescription = stringResource(R.string.cd_setup_pending)
    val vpnDescription = stringResource(if (vpnActive) R.string.cd_vpn else R.string.cd_vpn_off)
    val showSetup = setupPending && showSetupIcon
    // One list for every visible icon: no nested conditions can leave a stale link to an absent icon.
    val iconChain = buildList<FocusRequester> {
        if (showUserIcon) add(userFocus)
        if (showNetworkIcon) add(networkFocus)
        if (showSetup) add(setupFocus)
        if (vpnVisible) add(vpnFocus)
        if (showReorderIcon) add(reorderFocus)
        if (showSearchIcon) add(searchFocus)
    }
    fun leftOf(focus: FocusRequester): FocusRequester {
        val index = iconChain.indexOf(focus)
        return if (index > 0) iconChain[index - 1] else gearFocus
    }
    fun rightOf(focus: FocusRequester): FocusRequester {
        val index = iconChain.indexOf(focus)
        return if (index >= 0 && index < iconChain.lastIndex) iconChain[index + 1] else FocusRequester.Cancel
    }
    // Glyphs are centered in their frames, so the bar is wider than the grid by that inset on each side: the
    // gear and the magnifier themselves, not their frames, line up with the grid's edges.
    val sidePadding = if (portrait) {
        SETTINGS_SIDE_PADDING_PORTRAIT
    } else {
        (GRID_PADDING_HORIZONTAL - SETTINGS_GLYPH_INSET).coerceAtLeast(SETTINGS_SIDE_PADDING_MIN)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
            .then(
                if (portrait) {
                    Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                } else {
                    Modifier
                },
            )
            .padding(top = SETTINGS_BAR_TOP_MARGIN)
            .padding(horizontal = sidePadding),
    ) {
        // Move mode: the title and the Confirm button take the place of the icons, which are not composed,
        // so they can be neither seen nor focused. The row keeps its height (the same touch size).
        if (editing) {
            EditBar(onConfirm, confirmFocus, onConfirmFocusChanged, onExitDown, onEditDown, interactive)
            return@Row
        }
        BarIcon(
            onClick = onOpen,
            interactive = interactive,
            onExitDown = onExitDown,
            modifier = Modifier
                .onGloballyPositioned { onAnchorBounds(it.boundsInWindow()) }
                .focusRequester(gearFocus)
                .focusProperties {
                    left = FocusRequester.Cancel
                    // With every other icon hidden, RIGHT stays on the gear.
                    right = iconChain.firstOrNull() ?: FocusRequester.Cancel
                },
        ) {
            GearGlyph(glyphSize = SETTINGS_GEAR_SIZE)
        }
        if (showUserIcon) {
            BarIcon(
                onClick = onOpenDeviceSettings,
                interactive = interactive,
                onExitDown = onExitDown,
                onFocusChanged = onUserFocusChanged,
                modifier = Modifier
                    .semantics { contentDescription = settingsDescription }
                    .focusRequester(userFocus)
                    .focusProperties {
                        left = leftOf(userFocus)
                        right = rightOf(userFocus)
                    },
            ) {
                UserGlyph(glyphSize = SETTINGS_GEAR_SIZE)
            }
        }
        if (showNetworkIcon) {
            // Reads the connection inside its own scope, so a change recomposes this icon only.
            NetworkBarIcon(
                state = networkState,
                onClick = onOpenNetwork,
                interactive = interactive,
                onExitDown = onExitDown,
                onFocusChanged = onNetworkFocusChanged,
                modifier = Modifier
                    .focusRequester(networkFocus)
                    .focusProperties {
                        left = leftOf(networkFocus)
                        right = rightOf(networkFocus)
                    },
            )
        }
        if (showSetup) {
            BarIcon(
                onClick = onOpenSetup,
                interactive = interactive,
                onExitDown = onExitDown,
                onFocusChanged = onSetupFocusChanged,
                modifier = Modifier
                    .onGloballyPositioned { onSetupBounds(it.boundsInWindow()) }
                    .semantics { contentDescription = setupDescription }
                    .focusRequester(setupFocus)
                    .focusProperties {
                        left = leftOf(setupFocus)
                        right = rightOf(setupFocus)
                    },
            ) {
                BellGlyph(glyphSize = SETTINGS_GEAR_SIZE)
            }
        }
        if (vpnVisible) {
            BarIcon(
                onClick = onOpenVpn,
                interactive = interactive,
                onExitDown = onExitDown,
                onFocusChanged = onVpnFocusChanged,
                modifier = Modifier
                    .onGloballyPositioned { onVpnBounds(it.boundsInWindow()) }
                    .semantics { contentDescription = vpnDescription }
                    .focusRequester(vpnFocus)
                    .focusProperties {
                        left = leftOf(vpnFocus)
                        right = rightOf(vpnFocus)
                    },
            ) {
                VpnGlyph(glyphSize = SETTINGS_GEAR_SIZE, active = vpnActive)
            }
        }
        Spacer(Modifier.weight(1f))
        if (showReorderIcon) {
            BarIcon(
                onClick = onOpenReorder,
                interactive = interactive,
                onExitDown = onExitDown,
                onFocusChanged = onReorderFocusChanged,
                modifier = Modifier
                    .semantics { contentDescription = reorderDescription }
                    .focusRequester(reorderFocus)
                    .focusProperties {
                        left = leftOf(reorderFocus)
                        right = rightOf(reorderFocus)
                    },
            ) {
                ReorderGlyph(glyphSize = SETTINGS_GEAR_SIZE)
            }
        }
        if (showSearchIcon) {
            BarIcon(
                onClick = onOpenSearch,
                interactive = interactive,
                onExitDown = onExitDown,
                onFocusChanged = onSearchFocusChanged,
                modifier = Modifier
                    .onGloballyPositioned { onSearchBounds(it.boundsInWindow()) }
                    .semantics { contentDescription = searchDescription }
                    .focusRequester(searchFocus)
                    .focusProperties {
                        left = leftOf(searchFocus)
                        // Last icon: RIGHT stays here instead of jumping to a tile.
                        right = FocusRequester.Cancel
                    },
            ) {
                SearchGlyph(glyphSize = SETTINGS_GEAR_SIZE)
            }
        }
    }
}

@StringRes
private fun networkTypeRes(type: NetworkType): Int = when (type) {
    NetworkType.WIFI -> R.string.network_wifi
    NetworkType.ETHERNET -> R.string.network_ethernet
    NetworkType.MOBILE -> R.string.network_mobile
    NetworkType.OTHER -> R.string.network_other
    NetworkType.NONE -> R.string.network_none
}

/** The connection icon: Wi-Fi glyph, wired on Ethernet, crossed out without internet. [state] is read here only. */
@Composable
private fun NetworkBarIcon(
    state: () -> NetworkState,
    onClick: () -> Unit,
    interactive: Boolean,
    onExitDown: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val current = state()
    val type = stringResource(networkTypeRes(current.type))
    val description = if (current.type == NetworkType.NONE) {
        type
    } else {
        type + ", " + stringResource(if (current.internet) R.string.network_with_internet else R.string.network_without_internet)
    }
    BarIcon(
        onClick = onClick,
        interactive = interactive,
        onExitDown = onExitDown,
        onFocusChanged = onFocusChanged,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        NetworkGlyph(
            glyphSize = SETTINGS_GEAR_SIZE,
            wired = current.type == NetworkType.ETHERNET,
            internet = current.internet,
        )
    }
}

/**
 * One icon of the bar: focus frame and the DOWN exit. [modifier] carries its focus links. The layout box is
 * [SETTINGS_TOUCH_SIZE]; the touch area is not larger in the layout but Compose widens the hit test of a clickable
 * to the view configuration's minimum touch target (48 dp), centered on the box, and a touch between two icons goes to
 * the nearest one.
 */
@Composable
private fun BarIcon(
    onClick: () -> Unit,
    interactive: Boolean,
    onExitDown: () -> Unit,
    modifier: Modifier,
    onFocusChanged: (Boolean) -> Unit = {},
    glyph: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(SETTINGS_TOUCH_SIZE)
            .focusProperties {
                canFocus = interactive
                onExit = {
                    // DOWN returns to the last focused tile, not to the nearest one below.
                    if (requestedFocusDirection == FocusDirection.Down) {
                        cancelFocusChange()
                        onExitDown()
                    }
                }
            }
            .onFocusChanged {
                focused = it.isFocused
                onFocusChanged(it.isFocused)
            }
            .navSoundOnFocus()
            .then(if (interactive) Modifier.clickable(onClick = onClick) else Modifier)
            .background(if (focused) OVERLAY_FOCUS_FILL else Color.Transparent)
            .border(
                width = OVERLAY_FOCUS_BORDER_WIDTH,
                color = if (focused) OVERLAY_FOCUS_BORDER else Color.Transparent,
                shape = RectangleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        glyph()
    }
}

/**
 * Bar of the move mode: [R.string.move_mode_title] at the start and a flat accent "Confirm" button at the end,
 * both [SETTINGS_TOUCH_SIZE] high like the icons. The button is the only focusable node: DOWN returns to the last
 * tile through [onExitDown], the other directions stay on it. OK or a tap calls [onConfirm].
 */
@Composable
private fun RowScope.EditBar(
    onConfirm: () -> Unit,
    confirmFocus: FocusRequester,
    onConfirmFocusChanged: (Boolean) -> Unit,
    onExitDown: () -> Unit,
    onEditDown: () -> Boolean,
    interactive: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    // The title takes the free width and ellipsizes, so a long translation never pushes the button off a narrow screen.
    Box(modifier = Modifier.weight(1f).height(SETTINGS_TOUCH_SIZE), contentAlignment = Alignment.CenterStart) {
        OverlayText(stringResource(R.string.move_mode_title), modifier = Modifier.padding(start = SETTINGS_GLYPH_INSET))
    }
    Box(
        modifier = Modifier
            .height(SETTINGS_TOUCH_SIZE)
            // DOWN is taken here, before any focus search: [onEditDown] puts focus on the recorded tile. Both the
            // key down and the key up are consumed. When it has nowhere to go, the default handling runs.
            .onPreviewKeyEvent { event ->
                if (event.key != Key.DirectionDown || !interactive) {
                    false
                } else if (event.type == KeyEventType.KeyDown) {
                    onEditDown()
                } else {
                    true
                }
            }
            .focusRequester(confirmFocus)
            .focusProperties {
                canFocus = interactive
                onExit = {
                    // DOWN returns to the last focused tile; UP, LEFT and RIGHT have nowhere to go.
                    cancelFocusChange()
                    if (requestedFocusDirection == FocusDirection.Down) onExitDown()
                }
            }
            .onFocusChanged {
                focused = it.isFocused
                onConfirmFocusChanged(it.isFocused)
            }
            .navSoundOnFocus()
            .then(if (interactive) Modifier.clickable(onClick = onConfirm) else Modifier)
            .background(EDIT_CONFIRM_FILL)
            .border(
                width = OVERLAY_FOCUS_BORDER_WIDTH,
                color = if (focused) OVERLAY_FOCUS_BORDER else Color.Transparent,
                shape = RectangleShape,
            )
            .padding(horizontal = EDIT_CONFIRM_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        OverlayText(stringResource(R.string.move_mode_confirm))
    }
}
