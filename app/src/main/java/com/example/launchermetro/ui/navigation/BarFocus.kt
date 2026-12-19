package com.example.launchermetro.ui.navigation

import androidx.compose.ui.focus.FocusRequester

/** The optional icons of the top bar, left to right. The gear is always present and is not listed. */
enum class BarIconSlot { User, Network, Setup, Vpn, Reorder, Search }

/** Which optional icons are composed right now. */
data class BarVisibility(
    val user: Boolean,
    val network: Boolean,
    val setup: Boolean,
    val vpn: Boolean,
    val reorder: Boolean,
    val search: Boolean,
)

/** The nearest visible icon to the left of [slot]; the gear when none is. */
fun focusLeftOf(
    slot: BarIconSlot,
    visibility: BarVisibility,
    gearFocus: FocusRequester,
    userFocus: FocusRequester,
    networkFocus: FocusRequester,
    setupFocus: FocusRequester,
    vpnFocus: FocusRequester,
    reorderFocus: FocusRequester,
): FocusRequester {
    // Right to left from the slot's neighbour: the first visible icon wins.
    if (slot.ordinal > BarIconSlot.Reorder.ordinal && visibility.reorder) return reorderFocus
    if (slot.ordinal > BarIconSlot.Vpn.ordinal && visibility.vpn) return vpnFocus
    if (slot.ordinal > BarIconSlot.Setup.ordinal && visibility.setup) return setupFocus
    if (slot.ordinal > BarIconSlot.Network.ordinal && visibility.network) return networkFocus
    if (slot.ordinal > BarIconSlot.User.ordinal && visibility.user) return userFocus
    return gearFocus
}
