package com.example.launchermetro.ui.navigation

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** D-pad direction while a tile is moved. */
enum class MoveDirection { Up, Down, Left, Right }

/**
 * While [enabled] (a tile is picked up for moving), all four D-pad arrows call [onMove] on key down and
 * are consumed (both down and up), so focus cannot leave the moved tile. Uses preview so it runs before
 * the focused tile. Other keys keep the default handling.
 */
fun Modifier.moveModeKeys(enabled: Boolean, onMove: (MoveDirection) -> Unit): Modifier =
    if (!enabled) {
        this
    } else {
        onPreviewKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionUp -> MoveDirection.Up
                Key.DirectionDown -> MoveDirection.Down
                Key.DirectionLeft -> MoveDirection.Left
                Key.DirectionRight -> MoveDirection.Right
                else -> return@onPreviewKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) onMove(direction)
            true
        }
    }
