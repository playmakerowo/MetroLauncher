package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties

// Order matters: focusProperties configures the modifiers after it in the chain, so it must come before
// focusGroup() to configure this group and not the focus groups inside it.

/**
 * While [blocked] (a panel is open), focus cannot move into this subtree from outside. Focus is
 * refused on entry, so the grid and the bar behind a panel are unreachable with D-pad. It only blocks
 * entry: leaving the subtree is not blocked, because the restore after a panel closes is a
 * programmatic request into it.
 */
internal fun Modifier.blockFocusEntry(blocked: Boolean): Modifier =
    if (blocked) {
        focusProperties { onEnter = { cancelFocusChange() } }.focusGroup()
    } else {
        this
    }

/**
 * The area of an open panel. Any entry from outside, D-pad or programmatic, goes to [entry], the panel's
 * first row. Every panel requests that same node when it opens, so nothing else is overridden. With
 * nothing focused, a D-pad key would otherwise fall to the group's default entry, which can find no
 * focusable row in a lazy list. Leaving the panel is refused, so the D-pad cannot reach the grid behind it.
 */
internal fun Modifier.panelFocusBoundary(entry: FocusRequester): Modifier =
    focusProperties {
        onEnter = { entry.requestFocus() }
        onExit = { cancelFocusChange() }
    }.focusGroup()
