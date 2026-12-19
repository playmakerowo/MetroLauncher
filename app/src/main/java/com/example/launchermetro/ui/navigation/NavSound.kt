package com.example.launchermetro.ui.navigation

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.focus.FocusEventModifierNode
import com.example.launchermetro.R

/**
 * The launcher's own sound for moving between options with the remote: one of four R.raw.nav_sound_N, played with a
 * [SoundPool], so it is the same on every device and does not depend on the system's sound settings. Only the launcher's
 * switch, choice and volume decide. Only the chosen sound is loaded; a change loads the new one and unloads the old, on
 * the worker thread, and the sample plays once the new one is ready (fast changes end with the last one and one sample).
 *
 * One place decides when: [arm] is called for a D-pad direction key press, and the first focus that a focusable gains
 * after it ([onFocusGained]) plays the sound once and disarms. So a key that moves nothing, a touch, and focus that the
 * app moves itself (start, panel open or close, restore) are silent, and an asynchronous move (scroll first, focus
 * later) still sounds, once, as long as it comes within [ARM_WINDOW_MS]. Steps of a held tile, which move no focus,
 * call [playKey] directly.
 *
 * The pool lives only between [enable] and [disable] (the switch is on and the app is on screen), so in the background
 * there is no stream and no thread. It is made and loaded on its own thread, and every play call runs there too, so
 * the main thread only does field reads and one post. A load that fails leaves the launcher silent. No audio focus
 * is requested: other apps' audio is never paused.
 */
class NavSound(context: Context) {
    private val appContext = context.applicationContext

    // Main thread only.
    private var thread: HandlerThread? = null
    private var worker: Handler? = null
    private var armed = false
    private var armedAt = 0L
    private var lastPlayedAt = 0L

    // Written on the worker thread, read there; volatile for the main thread's early return.
    @Volatile private var pool: SoundPool? = null
    @Volatile private var soundId = 0
    @Volatile private var currentChoice = 0
    @Volatile private var ready = false
    @Volatile private var sampleWanted = false

    /** Linear SoundPool volume, percent / 100. Applied to navigation sounds and samples alike, with no reload. */
    @Volatile private var volume = 1f

    private val playNow = Runnable { playOnWorker() }

    /** The volume in percent. Takes effect on the next sound. */
    fun setVolume(percent: Int) {
        volume = percent.coerceIn(0, MAX_PERCENT) / MAX_PERCENT.toFloat()
    }

    /**
     * Makes the pool on its own thread and loads sound [choice] (1..4). Idempotent. Call after the first frame, with
     * the switch on. [percent] is the volume.
     */
    fun enable(choice: Int, percent: Int) {
        setVolume(percent)
        if (worker != null) return
        val started = HandlerThread("nav-sound", Process.THREAD_PRIORITY_BACKGROUND).also { it.start() }
        val handler = Handler(started.looper)
        thread = started
        worker = handler
        handler.post {
            try {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val made = SoundPool.Builder().setMaxStreams(MAX_STREAMS).setAudioAttributes(attributes).build()
                made.setOnLoadCompleteListener { _, loadedId, status ->
                    // The load of a sound that was replaced meanwhile is not the current one.
                    if (loadedId != soundId) return@setOnLoadCompleteListener
                    ready = status == 0
                    if (ready && sampleWanted) {
                        sampleWanted = false
                        playOnWorker()
                    }
                }
                pool = made
                loadOnWorker(made, choice)
            } catch (_: Throwable) {
                // No sound, no crash.
                pool = null
                ready = false
            }
        }
    }

    /** Replaces the loaded sound with [choice] (1..4): loads the new one, unloads the old. No-op while disabled. */
    fun setChoice(choice: Int) {
        worker?.post {
            val current = pool ?: return@post
            if (choice != currentChoice) loadOnWorker(current, choice)
        }
    }

    private fun loadOnWorker(target: SoundPool, choice: Int) {
        val old = soundId
        ready = false
        soundId = 0
        if (old != 0) target.unload(old)
        currentChoice = choice
        val resource = SOUNDS[(choice - 1).coerceIn(0, SOUNDS.lastIndex)]
        soundId = target.load(appContext, resource, 1)
    }

    /** Releases the pool and stops the thread: no stream and no CPU while the switch is off or the app is hidden. */
    fun disable() {
        val handler = worker ?: return
        val finishing = thread
        worker = null
        thread = null
        armed = false
        handler.post {
            ready = false
            sampleWanted = false
            soundId = 0
            currentChoice = 0
            pool?.release()
            pool = null
        }
        finishing?.quitSafely()
    }

    /** One sound as a sample, once it is loaded (the switch was just turned on). Main thread. */
    fun playSample() {
        val handler = worker ?: return
        handler.post {
            if (ready) playOnWorker() else sampleWanted = true
        }
    }

    /** A D-pad direction key went down: the next focus gained is its move. Any other key or a touch disarms. */
    fun arm(keyCode: Int) {
        armed = keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        armedAt = SystemClock.uptimeMillis()
    }

    fun disarm() {
        armed = false
    }

    /** A focusable took focus. Plays only as the result of an armed direction key. Main thread. */
    fun onFocusGained() {
        if (!armed) return
        armed = false
        if (SystemClock.uptimeMillis() - armedAt > ARM_WINDOW_MS) return
        play()
    }

    /** One sound for a step that moves no focus (a held tile in reorder mode). Main thread. */
    fun playKey(keyCode: Int) {
        arm(keyCode)
        onFocusGained()
    }

    private fun play() {
        if (!ready) return
        val now = SystemClock.uptimeMillis()
        // Holding a key repeats the move: at most one sound every MIN_GAP_MS, so it never turns into a buzz.
        if (now - lastPlayedAt < MIN_GAP_MS) return
        lastPlayedAt = now
        worker?.post(playNow)
    }

    private fun playOnWorker() {
        val current = pool ?: return
        if (!ready) return
        val level = volume
        current.play(soundId, level, level, 1, 0, 1f)
    }

    private companion object {
        const val MAX_STREAMS = 3
        const val MAX_PERCENT = 100
        val SOUNDS = intArrayOf(R.raw.nav_sound_1, R.raw.nav_sound_2, R.raw.nav_sound_3, R.raw.nav_sound_4)

        /** Long enough for a scroll that comes first and a focus that comes later; the next key press re-arms. */
        const val ARM_WINDOW_MS = 400L
        const val MIN_GAP_MS = 80L
    }
}

/** The sound of the launcher's focusables; null where there is none (previews). */
val LocalNavSound = staticCompositionLocalOf<NavSound?> { null }

/**
 * Plays the navigation sound when the focusable after it takes focus (see [NavSound]). Put it right after the
 * `onFocusChanged` of the node, like that one. It reads [LocalNavSound] only when focus arrives, so it costs nothing
 * in composition or while scrolling.
 */
fun Modifier.navSoundOnFocus(): Modifier = this then NavSoundElement

private object NavSoundElement : ModifierNodeElement<NavSoundNode>() {
    override fun create() = NavSoundNode()

    override fun update(node: NavSoundNode) = Unit

    override fun hashCode() = 1

    override fun equals(other: Any?) = other === this
}

private class NavSoundNode : Modifier.Node(), FocusEventModifierNode, CompositionLocalConsumerModifierNode {
    private var hadFocus = false

    override fun onFocusEvent(focusState: FocusState) {
        val has = focusState.isFocused
        if (has && !hadFocus) currentValueOf(LocalNavSound)?.onFocusGained()
        hadFocus = has
    }
}
