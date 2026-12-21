package com.example.launchermetro

import com.example.launchermetro.ui.navigation.PanelTransition
import com.example.launchermetro.ui.navigation.SEARCH_ICON_FOCUS_RETRIES
import com.example.launchermetro.ui.tiles.SLOT_KEY_PREFIX
import com.example.launchermetro.ui.navigation.SetupPanel
import com.example.launchermetro.ui.navigation.VpnPanel
import com.example.launchermetro.ui.navigation.readDefaultHomeStatus
import com.example.launchermetro.ui.navigation.SlotWidgetsPanel
import com.example.launchermetro.ui.tiles.SlotTarget
import android.content.Context
import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import com.example.launchermetro.data.AppLanguage
import com.example.launchermetro.data.isDefaultName
import com.example.launchermetro.ui.navigation.LanguagePanel
import com.example.launchermetro.ui.tiles.folderTitle
import com.example.launchermetro.ui.tiles.sectionTitle
import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.launchermetro.data.AppEntry
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.AppRepository
import com.example.launchermetro.data.VpnApp
import com.example.launchermetro.data.VPN_SWITCH_AVAILABLE
import com.example.launchermetro.data.VpnDisconnect
import com.example.launchermetro.data.vpnApps
import com.example.launchermetro.data.WEEK_CELLS_LARGE
import com.example.launchermetro.data.WEEK_CELLS_SMALL
import com.example.launchermetro.data.CLOCK_CELLS_LARGE
import com.example.launchermetro.data.CLOCK_CELLS_SMALL
import com.example.launchermetro.data.DeviceCityResult
import com.example.launchermetro.data.FOLDER_KEY_PREFIX
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.NAVIGATION_SOUND_VOLUME_MAX
import com.example.launchermetro.data.NAVIGATION_SOUND_VOLUME_MIN
import com.example.launchermetro.data.NAVIGATION_SOUND_VOLUME_STEP
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.NetworkState
import com.example.launchermetro.data.TilePin
import com.example.launchermetro.data.RecentAppsEntry
import com.example.launchermetro.data.SimpleClockEntry
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.data.WeeklyWeatherEntry
import com.example.launchermetro.data.FolderEntry
import com.example.launchermetro.data.FALLBACK_SECTION_ID
import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.ui.navigation.AppListPanel
import com.example.launchermetro.ui.navigation.AnchoredDropdown
import com.example.launchermetro.ui.navigation.AnimationsPanel
import com.example.launchermetro.ui.navigation.CityPanel
import com.example.launchermetro.ui.navigation.FolderAppPanel
import com.example.launchermetro.ui.navigation.FolderPanel
import com.example.launchermetro.ui.navigation.LauncherPanel
import com.example.launchermetro.ui.navigation.LocalMenuAnimations
import com.example.launchermetro.ui.navigation.OVERLAY_SCRIM_COLOR
import com.example.launchermetro.ui.navigation.LocalNavSound
import com.example.launchermetro.ui.navigation.NavSound
import com.example.launchermetro.ui.navigation.SettingsBar
import com.example.launchermetro.ui.navigation.SoundsPanel
import com.example.launchermetro.ui.navigation.HomeKeyConsentPanel
import com.example.launchermetro.ui.navigation.applyHomeKeyServiceAvailability
import com.example.launchermetro.ui.navigation.openQuickPanelOrSettings
import com.example.launchermetro.ui.navigation.BarIconSlot
import com.example.launchermetro.ui.navigation.BarVisibility
import com.example.launchermetro.ui.navigation.focusLeftOf
import com.example.launchermetro.ui.navigation.BlocksPanel
import com.example.launchermetro.ui.navigation.SideMenuPanel
import com.example.launchermetro.ui.navigation.SizeListPanel
import com.example.launchermetro.ui.navigation.TopBarPanel
import com.example.launchermetro.ui.navigation.TileFoldersPanel
import com.example.launchermetro.ui.navigation.TileOptionsPanel
import com.example.launchermetro.ui.navigation.WallpaperPanel
import com.example.launchermetro.ui.navigation.blockFocusEntry
import com.example.launchermetro.ui.navigation.ConfirmDeletePanel
import com.example.launchermetro.ui.navigation.MoveDirection
import com.example.launchermetro.ui.navigation.NameMode
import com.example.launchermetro.ui.navigation.SectionActionsPanel
import com.example.launchermetro.ui.navigation.SectionListPanel
import com.example.launchermetro.ui.navigation.SearchPanel
import com.example.launchermetro.ui.navigation.SectionNamePanel
import com.example.launchermetro.ui.navigation.TileSectionsPanel
import com.example.launchermetro.ui.navigation.moveModeKeys
import com.example.launchermetro.ui.theme.LauncherMetroTheme
import com.example.launchermetro.ui.theme.SuggestedWallpaper
import com.example.launchermetro.ui.theme.rootBackground
import com.example.launchermetro.ui.tiles.MetroTileGrid
import com.example.launchermetro.data.PortraitLayout
import com.example.launchermetro.ui.tiles.PortraitTileGrid
import com.example.launchermetro.ui.navigation.isAndroidTv
import com.example.launchermetro.ui.navigation.isPortraitWindow
import com.example.launchermetro.ui.tiles.MoveStart
import com.example.launchermetro.ui.tiles.moveStep
import com.example.launchermetro.ui.tiles.sectionPins
import com.example.launchermetro.ui.navigation.FOCUS_RESTORE_TIMEOUT_MS
import com.example.launchermetro.ui.navigation.ROLE_REQUEST_FALLBACK_MS
import com.example.launchermetro.ui.navigation.SYSTEM_SCREEN_COVER_ARM_TIMEOUT_MS
import com.example.launchermetro.ui.navigation.SYSTEM_SCREEN_COVER_LAUNCH_TIMEOUT_MS
import com.example.launchermetro.ui.navigation.SystemScreenCover
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {

    private val repository by lazy { AppRepository(applicationContext) }

    // Incremented by onNewIntent (HOME while the launcher is already open; launchMode is singleTask).
    private val homeSignal = MutableStateFlow(0)
    private val defaultHomeSignal = MutableStateFlow(0)

    // Wallpaper picker: the system photo picker first; GetContent when no picker is available.
    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) applyWallpaper(uri)
    }
    private val getImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) applyWallpaper(uri)
    }

    // The VPN consent dialog needs startActivityForResult with this activity's package. The continuation is held here,
    // not in a panel, so closing the dropdown or pausing the activity does not cancel the pending operation.
    private var vpnConsentResult: ((Boolean) -> Unit)? = null
    private val requestVpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val onResult = vpnConsentResult ?: return@registerForActivityResult
        vpnConsentResult = null
        onResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    // Cover behind the translucent system "default home" screens (TV only). Plain fields: never saved, so process
    // death or recreation starts without it. Cleared by the next real ON_RESUME after a pause, the role result,
    // a failed launch, or a timeout when we are never paused.
    private var systemCoverVisible by mutableStateOf(false)
    private var coverPausedSeen = false
    private var coverToken = 0
    private val coverHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val coverTimeout = Runnable { if (systemCoverVisible && !coverPausedSeen) clearSystemCover() }

    private var roleRequestAt: Long = 0L
    private val requestHomeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        clearSystemCover()
        val elapsed = android.os.SystemClock.elapsedRealtime() - roleRequestAt
        val roleHeld = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val rm = getSystemService(android.app.role.RoleManager::class.java)
            rm != null && runCatching { rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME) }.getOrDefault(false)
        } else true
        // No-dialog TVs return at once: send to home settings. A declined dialog is not auto-routed here except the
        // unlikely <1s case; we cannot distinguish perfectly, but this avoids the "nothing happened" dead end.
        if (!roleHeld && elapsed in 0 until ROLE_REQUEST_FALLBACK_MS) {
            openHomeSettings()
        }
        defaultHomeSignal.update { it + 1 }
    }

    // Location permission for "Usar mi ubicación". Asked only when the user chooses it, never at startup.
    private var locationAnswer: CompletableDeferred<Boolean>? = null
    private val requestLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        locationAnswer?.complete(granted)
        locationAnswer = null
    }

    /** The launcher's own language (below API 33 this wraps the context; on 33+ the system applies it). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The manifest lets phones follow auto-rotation; Android TV always stays landscape.
        if (isAndroidTv(this)) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        // Root screen: consume BACK so the launcher never finishes. HOME is handled by the system.
        onBackPressedDispatcher.addCallback(this) { }
        setContent {
            LauncherMetroTheme {
                CompositionLocalProvider(LocalMenuAnimations provides menuAnimationsEnabled, LocalNavSound provides navSound) {
                    Box(Modifier.fillMaxSize()) {
                        LauncherScreen()
                        SystemScreenCover(systemCoverVisible)
                    }
                }
            }
        }
    }

    /** The navigation sound (see [NavSound]). Cheap to make: the pool and its thread exist only while it is on and shown. */
    private val navSound by lazy { NavSound(this) }

    /** A tile is held in reorder mode: its steps sound by themselves, so a direction key must not also arm the focus sound. */
    @Volatile
    private var holdingTile = false

    /** Read by each panel as it opens (see [LocalMenuAnimations]). */
    private val menuAnimationsEnabled: () -> Boolean = { repository.settingsStore.settings.value.menuAnimations }

    /**
     * Owns focus, move mode and the overlay state. The focused key is held as [MutableState] and is
     * read by the grid through a lambda, so a D-pad focus step does not recompose this function.
     *
     * The grid stays composed in every panel state. While a panel is open it is not focusable, so
     * focus stays in the panel. When a panel closes, [restoreFocusSignal] changes and the grid puts
     * focus back on [focusedKey].
     */
    @Composable
    private fun LauncherScreen() {
        val settingsStore = repository.settingsStore
        // Sections are the source of truth; the flat list is derived from them. Both change on every move step, so
        // they stay State objects: read them only in handlers, effects and [ReadScope], never in this body, which
        // would recompose the whole screen. Handlers then also see the current list without being recreated.
        val sectionsState = repository.launcherSections.collectAsState()
        val itemsState = remember { derivedStateOf { sectionsState.value.flatMap { it.items } } }
        val settings by settingsStore.settings.collectAsState()
        val wallpaper by repository.wallpaperStore.wallpaper.collectAsState()
        val weather by repository.weatherStore.weather.collectAsState()
        val forecast by repository.weatherStore.forecast.collectAsState()
        // A gallery image wins over a suggested wallpaper, and a suggested one wins over the gradient.
        val suggested = SuggestedWallpaper.fromId(settings.suggestedWallpaper)
        val homeCount by homeSignal.collectAsState()
        val defaultHomeCount by defaultHomeSignal.collectAsState()
        // Survive configuration changes and process recreation, so focus returns to the last tile.
        val focusedKey = rememberSaveable { mutableStateOf<String?>(null) }
        // Tile picked up for moving (move mode), or null.
        var movingKey by rememberSaveable { mutableStateOf<String?>(null) }
        // Move mode: on until the user confirms or presses BACK. [movingKey] is the tile held in it, or null.
        var editing by rememberSaveable { mutableStateOf(false) }
        // The empty slot whose "Add widget" dropdown is open (move mode, nothing held), or null.
        var slotSection by rememberSaveable { mutableStateOf<String?>(null) }
        var slotColumn by rememberSaveable { mutableStateOf(0) }
        var slotRow by rememberSaveable { mutableStateOf(0) }
        // The empty slot that has focus (or must get it back), for the grid. Not saved, and never a key: slots are
        // not items, so nothing here reaches the repository. Null whenever a tile has or must get the focus.
        val focusSlotState = remember { mutableStateOf<SlotTarget?>(null) }
        var panel by rememberSaveable { mutableStateOf(LauncherPanel.None) }
        // The app list opened from settings goes back to settings; from "Más apps" it just closes.
        var appListFromSettings by rememberSaveable { mutableStateOf(false) }
        // The Fondo panel was opened from the wallpapers tile, so BACK closes it instead of going to settings.
        var wallpaperFromTile by rememberSaveable { mutableStateOf(false) }
        // Name input: what it is for, and the panel that BACK (and a finished save) returns to.
        var nameMode by rememberSaveable { mutableStateOf(NameMode.NewSection) }
        var nameBackPanel by rememberSaveable { mutableStateOf(LauncherPanel.SectionList) }
        // Item key for TileOptions, folder id for Folder, null otherwise.
        var panelTarget by rememberSaveable { mutableStateOf<String?>(null) }
        // Open folder: the app last long-pressed there, which gets the focus back, and the app next to it, which
        // takes its place when it leaves the folder. Null for the first app.
        var folderApp by rememberSaveable { mutableStateOf<String?>(null) }
        var folderNeighbor by rememberSaveable { mutableStateOf<String?>(null) }
        // Incremented when a panel closes; the grid then gives focus back to focusedKey.
        var restoreFocusSignal by rememberSaveable { mutableStateOf(0) }
        // The tile to return to, armed while a panel is open and until its restore has finished (or timed out).
        // When a panel leaves, focus briefly lands on another tile; those reports must not replace focusedKey.
        var restoreTarget by remember { mutableStateOf<String?>(null) }
        // Dropdown anchors. Plain fields, not state: written on press or layout, read when a dropdown lays out.
        val anchors = remember { DropdownAnchors() }
        val focusedPackage: () -> String? = remember { { focusedKey.value } }
        val inputModeManager = LocalInputModeManager.current
        // The first key after a touch leaves touch mode, and in that same call Android focuses the first thing it finds.
        // Until the change is handled (see the mode collector below), a focus report is that one, not a choice of the user.
        val handledInputMode = remember { arrayOf(inputModeManager.inputMode) }
        val systemFocusing: () -> Boolean = remember {
            { handledInputMode[0] == InputMode.Touch && inputModeManager.inputMode == InputMode.Keyboard }
        }
        // The gear's focus, requested by the grid for UP from the top row.
        val gearFocus = remember { FocusRequester() }
        // DOWN from the gear: focus goes back to the last focused tile through the grid's restore.
        val onGearDown: () -> Unit = remember { { restoreFocusSignal += 1 } }

        val cells = settings.cellsPerColumn
        // The grid plays the entrance once per process. The switch is read once, at the first start of the process,
        // so turning it on later waits for the next one; onStop turns it off for any later instance (return from an
        // app, recreation, HOME).
        val entranceOn = remember {
            if (entrancePending == null) entrancePending = settingsStore.settings.value.animateEntrance
            entrancePending == true
        }
        // The Confirm button's focus and the slot or tile that UP left (see EditFocus). Plain holder.
        val editFocus = remember { EditFocus() }
        // Portrait: the window is taller than wide on a phone (never Android TV). A rotation recreates the activity, so
        // this is fixed for this instance; the holder is for the remembered lambdas, which would keep the first value.
        val portrait = isPortraitWindow()
        val portraitHolder = remember { BooleanHolder() }.also { it.value = portrait }
        var lastPortrait by rememberSaveable { mutableStateOf(portrait) }
        // Once, on the first composition of a recreated activity. When the window shape changed (rotation), the edit
        // mode is left in both directions (every step and drop is already saved, so nothing is half done) and an open
        // panel is closed: its anchors and sizes belong to the other shape. Pins are not touched. Portrait never holds
        // a tile or has slots.
        remember {
            if (portrait) {
                movingKey = null
                slotSection = null
            }
            if (lastPortrait != portrait) {
                editing = false
                movingKey = null
                panel = LauncherPanel.None
                panelTarget = null
                folderApp = null
                folderNeighbor = null
                slotSection = null
                appListFromSettings = false
                wallpaperFromTile = false
                lastPortrait = portrait
            }
            true
        }
        // Focus of the optional bar icons. Plain holders: read when an icon disappears or a setting hides it.
        val vpnIconFocused = remember { BooleanHolder() }
        val bellIconFocused = remember { BooleanHolder() }
        val userIconFocused = remember { BooleanHolder() }
        val networkIconFocused = remember { BooleanHolder() }
        val reorderIconFocused = remember { BooleanHolder() }
        val searchIconFocused = remember { BooleanHolder() }
        // Set around a disconnect/reconnect, so flow updates cannot make the panel close and reopen mid-operation.
        val vpnBusy = remember { BooleanHolder() }

        // The search/setup/vpn panel was closed: focus goes back to its icon, or the nearest visible one to its left.
        var focusBarIcon by remember { mutableStateOf<FocusRequester?>(null) }
        val searchFocus = remember { FocusRequester() }
        val setupFocus = remember { FocusRequester() }
        val vpnFocus = remember { FocusRequester() }
        val vpnSwitchFocus = remember { FocusRequester() }
        val userFocus = remember { FocusRequester() }
        val networkFocus = remember { FocusRequester() }
        val reorderFocus = remember { FocusRequester() }
        // The connection is read only through this provider, inside the network icon: a change recomposes that icon.
        val networkStateHolder = repository.networkState.collectAsState()
        val networkStateProvider: () -> NetworkState = remember { { networkStateHolder.value } }
        // Once the first connection state is known the icon stays, whatever the connection does afterwards.
        val networkReady by repository.networkReady.collectAsState()
        var networkLatched by remember { mutableStateOf(false) }
        LaunchedEffect(networkReady) { if (networkReady) networkLatched = true }
        var defaultHome by remember { mutableStateOf(readDefaultHomeStatus(this@MainActivity)) }
        var vpnActive by remember { mutableStateOf(false) }
        var vpnCanReconnect by remember { mutableStateOf(false) }
        var vpnWorking by remember { mutableStateOf(false) }
        var vpnConsentShown by remember { mutableStateOf(false) }
        var vpnIconShown by remember { mutableStateOf(false) }
        var vpnApps by remember { mutableStateOf<List<VpnApp>>(emptyList()) }

        fun currentBarVisibility(): BarVisibility = BarVisibility(
            user = settingsStore.settings.value.showUserIcon,
            network = settingsStore.settings.value.showNetworkIcon && networkLatched,
            setup = settingsStore.settings.value.showSetupIcon && !defaultHome.configured,
            // Private build: always there; Play build: only while a VPN is active.
            vpn = settingsStore.settings.value.showVpnIcon && (VPN_SWITCH_AVAILABLE || vpnActive),
            reorder = settingsStore.settings.value.showReorderIcon,
            search = settingsStore.settings.value.showSearchIcon,
        )

        /** Nearest visible icon to the left of [slot], gear included as the last fallback. */
        fun barFallback(slot: BarIconSlot): FocusRequester =
            focusLeftOf(slot, currentBarVisibility(), gearFocus, userFocus, networkFocus, setupFocus, vpnFocus, reorderFocus)

        val closePanel: () -> Unit = remember {
            {
                val visibility = currentBarVisibility()
                val returnFocus = when (panel) {
                    LauncherPanel.Search -> if (visibility.search) searchFocus else barFallback(BarIconSlot.Search)
                    LauncherPanel.Setup, LauncherPanel.HomeKeyConsent ->
                        if (visibility.setup) setupFocus else barFallback(BarIconSlot.Setup)
                    LauncherPanel.Vpn -> if (visibility.vpn) vpnFocus else barFallback(BarIconSlot.Vpn)
                    else -> null
                }
                panel = LauncherPanel.None
                panelTarget = null
                folderApp = null
                folderNeighbor = null
                slotSection = null
                // An old source must never be reused: every opening sets its own.
                anchors.panelSource = null
                // Back on an empty slot: no tile is expected, so its focus reports must not be held back.
                if (returnFocus != null) {
                    // No tile restore: it would take the focus from the icon.
                    restoreTarget = null
                    focusBarIcon = returnFocus
                } else {
                    restoreTarget = if (focusSlotState.value != null) null else focusedKey.value
                    restoreFocusSignal += 1
                }
            }
        }

        /** Decide once per settled VPN state, never in the middle of a disconnect/reconnect operation. */
        fun reconcileVpnVisibility() {
            if (vpnBusy.value) return
            val nowShown = currentBarVisibility().vpn
            val wasShown = vpnIconShown
            vpnIconShown = nowShown
            if (wasShown && !nowShown) {
                if (panel == LauncherPanel.Vpn) {
                    panel = LauncherPanel.None
                    restoreTarget = null
                    focusBarIcon = barFallback(BarIconSlot.Vpn)
                } else if (vpnIconFocused.value && panel == LauncherPanel.None) {
                    // Request before the icon leaves composition, so the system does not move focus first.
                    runCatching { barFallback(BarIconSlot.Vpn).requestFocus() }
                }
                vpnIconFocused.value = false
            }
        }

        /** Clears the operation flag and applies the state both flows have settled on. */
        val settleVpnOperation: (Boolean) -> Unit = remember {
            { keepSwitchFocus: Boolean ->
                vpnActive = repository.vpnActive.value
                vpnCanReconnect = VPN_SWITCH_AVAILABLE && repository.vpnControl.canReconnect.value
                vpnBusy.value = false
                vpnWorking = false
                reconcileVpnVisibility()
                if (keepSwitchFocus && panel == LauncherPanel.Vpn) {
                    runCatching { vpnSwitchFocus.requestFocus() }
                }
            }
        }
        // Every report is stored. The grid holds focus while a panel is open, so after a close the only
        // report is the restored tile (or the nearest one, if the remembered tile is gone).
        // While a restore is pending, tile focus reports are not stored, except the restored tile itself. The
        // grid's nearest-tile fallback is accepted when the remembered tile is gone.
        val tileFocus = remember { TileFocusReport() }
        val onTileFocused: (String) -> Unit = remember {
            onTile@{ key: String ->
                if (key.startsWith(SLOT_KEY_PREFIX) || systemFocusing()) return@onTile
                // A tile has the focus: the slot no longer applies, or it would take the focus back.
                if (focusSlotState.value != null) focusSlotState.value = null
                editFocus.slot = null
                tileFocus.lastReported = key
                val target = restoreTarget
                if (target == null) {
                    focusedKey.value = key
                } else if (key == target) {
                    restoreTarget = null
                    focusedKey.value = key
                } else if (itemsState.value.none { it.key == target }) {
                    // The target was removed; keep the restore armed so the grid can land on its freed cell, but
                    // never accept a stray focus as the new tile.
                    restoreTarget = null
                }
                // Target still exists but a different tile reported (stray): keep restoreTarget and ignore.
            }
        }
        // ---- Move mode ----
        // The Confirm button's focus, and where it is. Plain holder: read only from key handlers.
        val confirmFocus = remember { FocusRequester() }
        val dropScope = rememberCoroutineScope()
        // Holds a tile: D-pad moves it, OK drops it.
        val pickUp: (String) -> Unit = remember {
            { key: String ->
                focusSlotState.value = null
                editFocus.slot = null
                focusedKey.value = key
                movingKey = key
                moveStart = null
            }
        }
        // Drops the held tile and stays in the mode. False when none is held. The last step may still be about to
        // publish, which can recreate the tile after the drop and lose its focus. So other tiles' focus reports are
        // held back until that step is on screen, and then the tile gets the focus again.
        val dropHeld: () -> Boolean = remember {
            {
                val key = movingKey
                if (key == null || panel != LauncherPanel.None) {
                    false
                } else {
                    focusedKey.value = key
                    restoreTarget = key
                    movingKey = null
                    moveStart = null
                    dropScope.launch {
                        // The lock is fair: this waits for the running step; the presses queued behind it do nothing.
                        moveLock.withLock { }
                        repeat(DROP_SETTLE_FRAMES) { withFrameNanos { } }
                        if (panel == LauncherPanel.None && movingKey == null) {
                            // A tile that kept its focus does not report it again, so nothing would disarm this.
                            if (launcherHasFocus && tileFocus.lastReported == key) restoreTarget = null
                            restoreFocusSignal += 1
                        }
                    }
                    true
                }
            }
        }
        // The one way out of the mode (Confirm, BACK, a tap on the held tile). A held tile stays where it is: every
        // step is already saved. Focus goes to the last held or focused tile.
        val endMode: () -> Unit = remember {
            {
                // Confirming from the button, with no DOWN before, also lands on the tile recorded at UP.
                val back = editFocus.returnKey?.takeIf { k -> itemsState.value.any { it.key == k } }
                val key = movingKey ?: back ?: focusedKey.value
                // From a slot the nearest tile gets the focus: no slot is left anywhere.
                focusSlotState.value = null
                editFocus.slot = null
                editFocus.returnSlot = null
                editFocus.returnKey = null
                editing = false
                movingKey = null
                moveStart = null
                if (key != null) {
                    focusedKey.value = key
                    restoreTarget = key
                }
                dropScope.launch {
                    moveLock.withLock { }
                    repeat(DROP_SETTLE_FRAMES) { withFrameNanos { } }
                    if (panel == LauncherPanel.None && !editing) {
                        if (launcherHasFocus && tileFocus.lastReported == key) restoreTarget = null
                        restoreFocusSignal += 1
                    }
                }
            }
        }
        // DOWN on the Confirm button: focus goes to the tile recorded at UP, through the grid's restore (the same
        // path as after a panel), not through the default focus search, which would pick the tile nearest below.
        // False when that tile is gone: the default search then runs.
        val onEditDown: () -> Boolean = remember {
            {
                val slot = editFocus.returnSlot
                val key = editFocus.returnKey
                if (slot != null) {
                    // Back on the slot: the grid restores focus to it (focusSlot), not to a tile.
                    focusSlotState.value = slot
                    restoreTarget = null
                    restoreFocusSignal += 1
                    true
                } else if (key == null || itemsState.value.none { it.key == key }) {
                    false
                } else {
                    focusedKey.value = key
                    restoreTarget = key
                    restoreFocusSignal += 1
                    true
                }
            }
        }
        // A free cell took focus (move mode, nothing held). Kept so the grid restores to it after layout changes and
        // when UP/DOWN to the Confirm button and the dropdown come back.
        val onSlotFocused: (SlotTarget) -> Unit = remember {
            { slot: SlotTarget ->
                if (!systemFocusing()) {
                    editFocus.slot = slot
                    focusSlotState.value = slot
                }
            }
        }
        // OK or a tap on an empty slot (move mode, nothing held): the dropdown that adds a widget there. It opens on
        // the key's release, like every click, so the same press cannot also pick anything up. Anchored to the slot.
        val onSlotSelect: (SlotTarget, Rect) -> Unit = remember {
            { slot: SlotTarget, bounds: Rect ->
                if (editing && movingKey == null && panel == LauncherPanel.None) {
                    focusSlotState.value = slot
                    slotSection = slot.sectionId
                    slotColumn = slot.column
                    slotRow = slot.row
                    anchors.tile = bounds
                    panelTarget = null
                    panel = LauncherPanel.SlotWidgets
                }
            }
        }
        // A row of that dropdown: the widget goes into the slot, the menu closes, the mode stays with nothing held, and
        // focus goes to the new widget once the layout has it (a late restore, so it is not lost to the nearest tile).
        val placeInSlot: (String, Boolean) -> Unit = remember {
            { key: String, isApp: Boolean ->
                val section = slotSection
                if (section != null) {
                    if (isApp) {
                        repository.placeAppAt(key, section, slotColumn, slotRow)
                    } else {
                        repository.placeWidgetAt(key, section, slotColumn, slotRow)
                    }
                    // The widget fills the slot: focus goes to it as a tile, not back to the slot.
                    focusSlotState.value = null
                    editFocus.slot = null
                    slotSection = null
                    focusedKey.value = key
                    restoreTarget = key
                    panel = LauncherPanel.None
                    panelTarget = null
                    dropScope.launch {
                        withTimeoutOrNull(MOVE_PUBLISH_TIMEOUT_MS) {
                            repository.launcherSections.first { all -> all.any { sec -> sec.items.any { it.key == key } } }
                        }
                        repeat(DROP_SETTLE_FRAMES) { withFrameNanos { } }
                        restoreFocusSignal += 1
                    }
                }
            }
        }
        val onPickSlotWidget: (String) -> Unit = remember { { key: String -> placeInSlot(key, false) } }
        val onPickSlotApp: (String) -> Unit = remember { { packageName: String -> placeInSlot(packageName, true) } }
        // Enters the mode holding [key].
        val startMode: (String) -> Unit = remember {
            { key: String ->
                editing = true
                pickUp(key)
            }
        }
        // A tap or click on a tile while in the mode: it never opens anything. Nothing held: picks the tile up.
        // Held (a tile picked up with the remote or the menu, then a tap): drops it where it is and stays in the mode,
        // as OK does. The remote's OK never gets here with a held tile (see editOkAction). False outside the mode, so
        // the caller acts as usual.
        val onEditTap: (String) -> Boolean = remember {
            { key: String ->
                if (!editing) {
                    false
                } else if (portraitHolder.value) {
                    // Portrait reorders by dragging: a tap neither picks up nor opens anything.
                    focusedKey.value = key
                    true
                } else {
                    if (movingKey != null) {
                        dropHeld()
                    } else {
                        focusedKey.value = key
                        pickUp(key)
                    }
                    true
                }
            }
        }
        // A finger lifted a tile (touch drag). It is the tile in use now, and nothing is held with the remote: the
        // drag has its own preview. Nothing here raises restoreFocusSignal, so the grid does not move focus or the view.
        val onTouchDragStart: (String) -> Unit = remember {
            { key: String ->
                focusedKey.value = key
                movingKey = null
                moveStart = null
                restoreTarget = null
                focusSlotState.value = null
                editFocus.slot = null
                editFocus.returnSlot = null
                editFocus.returnKey = null
            }
        }
        // The drop of a touch drag: the whole layout in one update, straight away.
        val onTouchDrop: (String, Map<String, Map<String, TilePin>>) -> Unit = remember {
            { _: String, pins: Map<String, Map<String, TilePin>> -> repository.placeTiles(pins) }
        }
        // The drop of a portrait drag: the order of one section (and the section of the tile), never landscape pins.
        val onPortraitDrop: (String, String, Map<String, PortraitLayout>) -> Unit = remember {
            { key: String, sectionId: String, layouts: Map<String, PortraitLayout> ->
                repository.placePortrait(key, sectionId, layouts)
            }
        }
        val onAppClick: (String) -> Unit = remember {
            { packageName: String ->
                // A tap (touch) also counts as focus, so closing a panel opened from here returns to it.
                focusedKey.value = packageName
                // In the move mode a tap picks up or drops the tile instead of launching the app.
                if (!onEditTap(packageName)) launchApp(packageName)
            }
        }
        val onFolderClick: (String, Rect) -> Unit = remember {
            { folderId: String, bounds: Rect ->
                focusedKey.value = FOLDER_KEY_PREFIX + folderId
                if (!onEditTap(FOLDER_KEY_PREFIX + folderId)) {
                    // The panel grows from this tile and goes back to it.
                    anchors.panelSource = bounds
                    panelTarget = folderId
                    panel = LauncherPanel.Folder
                }
            }
        }
        // Opens the city picker from a weather tile. In the move mode a tap picks it up or drops it instead.
        val openCityFrom: (String) -> Unit = remember {
            { key: String ->
                focusedKey.value = key
                if (!onEditTap(key)) {
                    panelTarget = null
                    panel = LauncherPanel.City
                }
            }
        }
        // Clock-weather tile and weekly forecast tile: OK opens the city picker. BACK returns to the tile.
        val onClockClick: () -> Unit = remember { { openCityFrom(ClockEntry.key) } }
        val onWeeklyWeatherClick: () -> Unit = remember { { openCityFrom(WeeklyWeatherEntry.key) } }
        // Memory and storage tile: opens the system storage settings, not a launcher panel.
        val onSystemClick: () -> Unit = remember {
            {
                focusedKey.value = SystemEntry.key
                if (!onEditTap(SystemEntry.key)) {
                    openStorageSettings()
                }
            }
        }
        // Suggested wallpapers tile: opens the Fondo panel, and BACK returns to the tile.
        val onWallpapersClick: () -> Unit = remember {
            {
                focusedKey.value = WallpapersEntry.key
                if (!onEditTap(WallpapersEntry.key)) {
                    wallpaperFromTile = true
                    panel = LauncherPanel.Wallpaper
                }
            }
        }
        // Network block: opens the system network settings, not a launcher panel. In move mode OK drops it.
        val onNetworkClick: () -> Unit = remember {
            {
                focusedKey.value = NetworkEntry.key
                if (!onEditTap(NetworkEntry.key)) {
                    openNetworkSettings()
                }
            }
        }
        // Recent apps block: OK opens the panel, unless the list is empty.
        // [bounds]: the block's window bounds, the source of the panel; null when unknown.
        val openRecentApps: (Rect?) -> Unit = remember {
            { bounds: Rect? ->
                focusedKey.value = RecentAppsEntry.key
                if (onEditTap(RecentAppsEntry.key)) {
                    // Picked up or dropped; nothing opens.
                } else if (repository.recentApps.value.isNotEmpty()) {
                    anchors.panelSource = bounds
                    panelTarget = null
                    panel = LauncherPanel.RecentApps
                }
            }
        }
        val onRecentAppsClick: (Rect) -> Unit = remember { { bounds: Rect -> openRecentApps(bounds) } }
        // Simple clock and calendar have no action; OK only drops them in move mode.
        val onInertBlockClick: (String) -> Unit = remember {
            { key: String ->
                focusedKey.value = key
                onEditTap(key)
            }
        }
        val onSimpleClockClick: () -> Unit = remember { { onInertBlockClick(SimpleClockEntry.key) } }
        val onCalendarClick: () -> Unit = remember { { onInertBlockClick(CalendarEntry.key) } }
        // "Más apps" tile: OK opens the app list. In the move mode a tap picks it up or drops it instead.
        val onMoreAppsClick: () -> Unit = remember {
            {
                focusedKey.value = MoreAppsEntry.key
                if (!onEditTap(MoreAppsEntry.key)) {
                    appListFromSettings = false
                    panel = LauncherPanel.AppList
                }
            }
        }
        // Clock tile size: 2 cells (2x1) or 4 (2x2). Changed from the clock's menu (which closes) or from
        // "Tamaño de apps" (which stays open).
        val toggleClockCells: () -> Unit = remember {
            {
                pinSectionBeforeResize(ClockEntry.key)
                settingsStore.setClockCells(
                    if (settingsStore.settings.value.clockCells == CLOCK_CELLS_SMALL) {
                        CLOCK_CELLS_LARGE
                    } else {
                        CLOCK_CELLS_SMALL
                    },
                )
            }
        }
        val onToggleClockSize: () -> Unit = remember {
            {
                toggleClockCells()
                closePanel()
            }
        }
        // Weekly weather width: 2 or 3 cells. Same rules as the clock: the tile menu closes, the size list stays open.
        val toggleWeekCells: () -> Unit = remember {
            {
                pinSectionBeforeResize(WeeklyWeatherEntry.key)
                settingsStore.setWeekCells(
                    if (settingsStore.settings.value.weekCells == WEEK_CELLS_SMALL) {
                        WEEK_CELLS_LARGE
                    } else {
                        WEEK_CELLS_SMALL
                    },
                )
            }
        }
        val onToggleWeekSize: () -> Unit = remember {
            {
                toggleWeekCells()
                closePanel()
            }
        }
        // Built-in rows in "Todas las apps": the name runs the tile's own click action.
        val onOpenAccessory: (String) -> Unit = remember {
            { key: String ->
                when (key) {
                    ClockEntry.key, WeeklyWeatherEntry.key -> openCityFrom(key)
                    SystemEntry.key -> onSystemClick()
                    WallpapersEntry.key -> onWallpapersClick()
                    NetworkEntry.key -> onNetworkClick()
                    RecentAppsEntry.key -> openRecentApps(null)
                    else -> Unit
                }
            }
        }
        val onToggleWidget: (String, Boolean) -> Unit = remember {
            { key: String, hidden: Boolean -> repository.setWidgetHidden(key, hidden) }
        }
        // "Quitar del inicio" in the tile dropdown: hides a built-in tile. It stays in "Todas las apps".
        val onRemoveTarget: () -> Unit = remember {
            {
                val key = panelTarget
                if (key != null) {
                    // An app is only hidden from home (it stays installed and in "Todas las apps"); so is a widget.
                    val app = itemsState.value.firstOrNull { it.key == key } as? AppEntry
                    if (app != null) repository.setAppHidden(app.app.packageName, true) else repository.setWidgetHidden(key, true)
                }
                closePanel()
            }
        }
        val onLongPressSelect: (String, Rect) -> Unit = remember {
            { key: String, bounds: Rect ->
                // Every tile has the menu, "Más apps" included (it shows only the rows that fit it).
                val pressed = itemsState.value.firstOrNull { it.key == key }
                if (editing && (movingKey != null || pressed == null)) {
                    // A held tile: a long press does nothing.
                } else if (pressed != null) {
                    // Also in the move mode with nothing held: same dropdown, without "Abrir" ("Mover" picks it up).
                    focusedKey.value = key
                    panelTarget = key
                    anchors.tile = bounds
                    panel = LauncherPanel.TileOptions
                }
            }
        }
        val onMoveTile: () -> Unit = remember {
            {
                val key = panelTarget
                if (key != null) {
                    if (portraitHolder.value) {
                        // Portrait drags with the finger: the mode starts with nothing held.
                        focusedKey.value = key
                        editing = true
                        movingKey = null
                        moveStart = null
                    } else {
                        startMode(key)
                    }
                }
                closePanel()
            }
        }
        // "Abrir" in the tile dropdown: launch an app, or open the folder's panel.
        val onOpenTarget: () -> Unit = remember {
            {
                when (val target = itemsState.value.firstOrNull { it.key == panelTarget }) {
                    is AppEntry -> {
                        launchApp(target.app.packageName)
                        closePanel()
                    }
                    is FolderEntry -> {
                        anchors.panelSource = anchors.tile
                        panelTarget = target.folder.id
                        panel = LauncherPanel.Folder
                    }
                    is ClockEntry -> onClockClick()
                    is WeeklyWeatherEntry -> onWeeklyWeatherClick()
                    is SystemEntry -> {
                        closePanel()
                        onSystemClick()
                    }
                    is WallpapersEntry -> onWallpapersClick()
                    is NetworkEntry -> {
                        closePanel()
                        onNetworkClick()
                    }
                    is RecentAppsEntry -> openRecentApps(anchors.tile)
                    is SimpleClockEntry, is CalendarEntry -> closePanel()
                    is MoreAppsEntry -> onMoreAppsClick()
                    null -> closePanel()
                }
            }
        }
        // "Tamaño" in the tile dropdown: flips the app between short and long, then closes the dropdown.
        val onToggleSizeTarget: () -> Unit = remember {
            {
                val target = itemsState.value.firstOrNull { it.key == panelTarget } as? AppEntry
                if (target != null) {
                    pinSectionBeforeResize(target.key)
                    repository.setAppWide(target.app.packageName, !target.app.wide)
                }
                closePanel()
            }
        }
        // "Desinstalar" in the tile dropdown: the system asks for confirmation; nothing is removed here.
        val onUninstallTarget: () -> Unit = remember {
            {
                val target = itemsState.value.firstOrNull { it.key == panelTarget } as? AppEntry
                if (target != null) uninstallApp(target.app.packageName)
                closePanel()
            }
        }
        val onLaunchFromPanel: (String) -> Unit = remember {
            { packageName: String ->
                // The panel's closing animation is skipped: the app starts over it.
                val from = panel
                launchApp(packageName)
                closePanel()
                anchors.skipCloseFor = if (from == LauncherPanel.FolderAppOptions) LauncherPanel.Folder else from
            }
        }
        val onCellsChange: (Int) -> Unit = remember {
            { count: Int -> settingsStore.setCellsPerColumn(count) }
        }
        val onCornerRadiusChange: (Int) -> Unit = remember {
            { dp: Int -> settingsStore.setCornerRadiusDp(dp) }
        }
        val onPortraitColumnsChange: (Int) -> Unit = remember {
            { count: Int -> settingsStore.setPortraitColumns(count) }
        }
        val onReorder: () -> Unit = remember {
            {
                // From the gear row and the top bar icon: the mode starts with nothing held, as after a drop. Focus goes
                // to the last focused tile (or the first one) only as a selection; OK there picks it up. Nothing is
                // saved by entering. "Mover" in a tile's menu still picks its tile up at once (startMode).
                val items = itemsState.value
                val key = focusedKey.value?.takeIf { k -> items.any { it.key == k } } ?: items.firstOrNull()?.key
                editing = true
                movingKey = null
                moveStart = null
                focusSlotState.value = null
                editFocus.slot = null
                editFocus.returnSlot = null
                editFocus.returnKey = null
                if (key != null) focusedKey.value = key
                // Closes the dropdown (or does nothing from the bar) and restores focus to focusedKey through the grid,
                // which does not scroll when that tile is already visible.
                closePanel()
            }
        }
        val onOpenAppList: () -> Unit = remember {
            {
                appListFromSettings = true
                panel = LauncherPanel.AppList
            }
        }
        val onAppListBack: () -> Unit = remember {
            {
                if (appListFromSettings) {
                    panel = LauncherPanel.SideMenu
                } else {
                    closePanel()
                }
            }
        }
        val onToggleHidden: (String, Boolean) -> Unit = remember {
            { packageName: String, hidden: Boolean -> repository.setAppHidden(packageName, hidden) }
        }
        // Sections. The tile's section picker and the settings list use the same data.
        val onOpenTileSections: () -> Unit = remember { { panel = LauncherPanel.TileSections } }
        val onPickSectionForTile: (String) -> Unit = remember {
            { sectionId: String ->
                val key = panelTarget
                val section = sectionsState.value.firstOrNull { it.id == sectionId }
                if (key != null && section != null) {
                    // The end of the section: after all its other movable items.
                    repository.moveItemTo(key, sectionId, section.items.count { it.key != key })
                }
                closePanel()
            }
        }
        val onNewSectionForTile: () -> Unit = remember {
            {
                nameMode = NameMode.NewSectionForTile
                nameBackPanel = LauncherPanel.TileSections
                panel = LauncherPanel.NameInput
            }
        }
        // Folders. These changes take a tile off the home screen, and the new layout is published a moment later.
        // So the handlers only choose the tile that gets the focus and make the change; the menu closes when its
        // tile is gone from the composed layout (see LaunchedEffect(items)), and the new tile is there by then.
        val onOpenTileFolders: () -> Unit = remember { { panel = LauncherPanel.TileFolders } }
        val onPickFolderForTile: (String) -> Unit = remember {
            { folderId: String ->
                val key = panelTarget
                if (key != null) {
                    focusedKey.value = FOLDER_KEY_PREFIX + folderId
                    repository.addToFolder(folderId, key)
                }
            }
        }
        val onNewFolderForTile: () -> Unit = remember {
            {
                nameMode = NameMode.NewFolderForTile
                nameBackPanel = LauncherPanel.TileFolders
                panel = LauncherPanel.NameInput
            }
        }
        val onRenameFolder: () -> Unit = remember {
            {
                nameMode = NameMode.RenameFolder
                nameBackPanel = LauncherPanel.TileOptions
                panel = LauncherPanel.NameInput
            }
        }
        val onAskDeleteFolder: () -> Unit = remember { { panel = LauncherPanel.ConfirmDeleteFolder } }
        val onConfirmDeleteFolder: () -> Unit = remember {
            {
                val target = itemsState.value.firstOrNull { it.key == panelTarget } as? FolderEntry
                if (target != null) {
                    // With no apps in it, the grid falls back to the tile nearest to the folder.
                    target.apps.firstOrNull()?.let { focusedKey.value = it.packageName }
                    repository.deleteFolder(target.folder.id)
                }
            }
        }
        val onFolderAppLongPress: (String, Rect) -> Unit = remember {
            { packageName: String, bounds: Rect ->
                val apps = itemsState.value.folderEntry(panelTarget)?.apps.orEmpty()
                val index = apps.indexOfFirst { it.packageName == packageName }
                if (panel == LauncherPanel.Folder && index >= 0) {
                    folderApp = packageName
                    folderNeighbor = (apps.getOrNull(index + 1) ?: apps.getOrNull(index - 1))?.packageName
                    anchors.folderApp = bounds
                    panel = LauncherPanel.FolderAppOptions
                }
            }
        }
        val onFolderAppBack: () -> Unit = remember { { panel = LauncherPanel.Folder } }
        // The dropdown closes once the app has left the folder (see LaunchedEffect(items)).
        val onRemoveFromFolder: () -> Unit = remember {
            {
                val packageName = folderApp
                if (packageName != null) repository.removeFromFolder(packageName)
            }
        }
        val onOpenSectionList: () -> Unit = remember { { panel = LauncherPanel.SectionList } }
        val onOpenSection: (String) -> Unit = remember {
            { sectionId: String ->
                panelTarget = sectionId
                panel = LauncherPanel.SectionActions
            }
        }
        val onNewSection: () -> Unit = remember {
            {
                nameMode = NameMode.NewSection
                nameBackPanel = LauncherPanel.SectionList
                panel = LauncherPanel.NameInput
            }
        }
        val onRenameSection: () -> Unit = remember {
            {
                nameMode = NameMode.RenameSection
                nameBackPanel = LauncherPanel.SectionActions
                panel = LauncherPanel.NameInput
            }
        }
        val onMoveSection: (Int) -> Unit = remember {
            { toIndex: Int ->
                val id = panelTarget
                if (id != null) repository.moveSection(id, toIndex)
                panel = LauncherPanel.SectionList
            }
        }
        val onAskDeleteSection: () -> Unit = remember { { panel = LauncherPanel.ConfirmDelete } }
        val onConfirmDeleteSection: () -> Unit = remember {
            {
                val id = panelTarget
                if (id != null) repository.deleteSection(id)
                panel = LauncherPanel.SectionList
            }
        }
        // Saves the name for the current [nameMode]. False when refused; the panel stays open then.
        val onNameSave: (String) -> Boolean = remember {
            { name: String ->
                when (nameMode) {
                    NameMode.NewSection -> {
                        val created = repository.createSection(name) != null
                        if (created) panel = LauncherPanel.SectionList
                        created
                    }
                    NameMode.NewSectionForTile -> {
                        val id = repository.createSection(name)
                        val key = panelTarget
                        if (id != null && key != null) repository.moveItemTo(key, id, 0)
                        if (id != null) closePanel()
                        id != null
                    }
                    NameMode.RenameSection -> {
                        val id = panelTarget
                        val section = sectionsState.value.firstOrNull { it.id == id }
                        // Saved unchanged, a default name stays default (blank), so it keeps following the language.
                        val unchangedDefault = section != null && section.isDefaultName &&
                            name == sectionTitle(this@MainActivity, section)
                        val renamed = id != null && (unchangedDefault || repository.renameSection(id, name))
                        if (renamed) panel = LauncherPanel.SectionList
                        renamed
                    }
                    NameMode.NewFolderForTile -> {
                        val id = panelTarget?.let { repository.createFolder(name, it) }
                        // The panel closes when the app's tile has gone into the folder.
                        if (id != null) focusedKey.value = FOLDER_KEY_PREFIX + id
                        id != null
                    }
                    NameMode.RenameFolder -> {
                        val key = panelTarget
                        val folder = (itemsState.value.firstOrNull { it.key == key } as? FolderEntry)?.folder
                        val unchangedDefault = folder != null && folder.isDefaultName &&
                            name == folderTitle(this@MainActivity, folder)
                        if (key != null && !unchangedDefault) {
                            repository.renameFolder(key.removePrefix(FOLDER_KEY_PREFIX), name)
                        }
                        closePanel()
                        true
                    }
                }
            }
        }
        val onNameBack: () -> Unit = remember { { panel = nameBackPanel } }
        val onOpenSizeList: () -> Unit = remember { { panel = LauncherPanel.SizeList } }
        // "Tamaño de apps" and "Animaciones" return to the settings dropdown.
        val onSubPanelBack: () -> Unit = remember { { panel = LauncherPanel.SideMenu } }
        val onOpenAnimations: () -> Unit = remember { { panel = LauncherPanel.Animations } }
        val onOpenSounds: () -> Unit = remember { { panel = LauncherPanel.Sounds } }
        val onOpenBlocks: () -> Unit = remember { { panel = LauncherPanel.Blocks } }
        val onOpenTopBar: () -> Unit = remember { { panel = LauncherPanel.TopBar } }
        val onOpenLanguage: () -> Unit = remember { { panel = LauncherPanel.Language } }
        // Top-bar switches apply at once behind the menu. The gear has no row: it can never be hidden.
        val onToggleUserIcon: () -> Unit = remember {
            { settingsStore.setShowUserIcon(!settingsStore.settings.value.showUserIcon) }
        }
        val onToggleNetworkIcon: () -> Unit = remember {
            { settingsStore.setShowNetworkIcon(!settingsStore.settings.value.showNetworkIcon) }
        }
        val onToggleReorderIcon: () -> Unit = remember {
            { settingsStore.setShowReorderIcon(!settingsStore.settings.value.showReorderIcon) }
        }
        val onToggleSetupIcon: () -> Unit = remember {
            { settingsStore.setShowSetupIcon(!settingsStore.settings.value.showSetupIcon) }
        }
        val onToggleVpnIcon: () -> Unit = remember {
            { settingsStore.setShowVpnIcon(!settingsStore.settings.value.showVpnIcon) }
        }
        val onToggleSearchIcon: () -> Unit = remember {
            { settingsStore.setShowSearchIcon(!settingsStore.settings.value.showSearchIcon) }
        }
        // The chosen language tag (null = automatic), shown with a check mark in the panel.
        var languageTag by remember { mutableStateOf(AppLanguage.get(this@MainActivity)) }
        // The choice is saved first. When it recreates this activity (below API 33; on 33+ the system does it),
        // the saved state brings back the same tile focus and the open panel, so the language panel is still there
        // in the new language. The repository belongs to this activity, so the new one starts its own in onStart,
        // after this one has stopped.
        val onSelectLanguage: (String?) -> Unit = remember {
            { tag: String? ->
                if (tag != languageTag) {
                    languageTag = tag
                    val recreateNow = AppLanguage.set(this@MainActivity, tag)
                    repository.onLanguageChanged()
                    if (recreateNow) recreate()
                }
            }
        }
        val onOpenSystemLanguage: () -> Unit = remember { { openSystemLanguageSettings() } }
        // Animation switches. The panel stays open, so focus stays on the row.
        val onToggleTileAnimations: () -> Unit = remember {
            { settingsStore.setTileAnimations(!settingsStore.settings.value.tileAnimations) }
        }
        val onToggleMoveAnimations: () -> Unit = remember {
            { settingsStore.setMoveAnimations(!settingsStore.settings.value.moveAnimations) }
        }
        // Mute switch. Turning it on plays a sample, so the user hears what was turned on.
        val onToggleNavigationSound: () -> Unit = remember {
            {
                val on = !settingsStore.settings.value.navigationSound
                settingsStore.setNavigationSound(on)
                if (on) {
                    val saved = settingsStore.settings.value
                    navSound.enable(saved.navigationSoundChoice, saved.navigationSoundVolume)
                    navSound.playSample()
                }
            }
        }
        // Volume and choice are saved also while muted, but then nothing sounds: muted means no sound at all.
        val onSoundVolumeStep: (Int) -> Unit = remember {
            { direction: Int ->
                val saved = settingsStore.settings.value
                val next = (saved.navigationSoundVolume + direction * NAVIGATION_SOUND_VOLUME_STEP)
                    .coerceIn(NAVIGATION_SOUND_VOLUME_MIN, NAVIGATION_SOUND_VOLUME_MAX)
                // At a limit nothing changes: no save, no sample, and the focus stays where it is.
                if (next != saved.navigationSoundVolume) {
                    settingsStore.setNavigationSoundVolume(next)
                    navSound.setVolume(next)
                    if (saved.navigationSound) navSound.playSample()
                }
            }
        }
        val onSoundChoose: (Int) -> Unit = remember {
            { choice: Int ->
                val saved = settingsStore.settings.value
                if (choice != saved.navigationSoundChoice) settingsStore.setNavigationSoundChoice(choice)
                if (saved.navigationSound) {
                    navSound.setChoice(choice)
                    navSound.playSample()
                }
            }
        }
        val onToggleEntranceAnimation: () -> Unit = remember {
            { settingsStore.setAnimateEntrance(!settingsStore.settings.value.animateEntrance) }
        }
        val onToggleMenuAnimations: () -> Unit = remember {
            { settingsStore.setMenuAnimations(!settingsStore.settings.value.menuAnimations) }
        }
        val onOpenWallpaper: () -> Unit = remember {
            {
                wallpaperFromTile = false
                panel = LauncherPanel.Wallpaper
            }
        }
        // BACK from Fondo: to the settings dropdown, or closes it when it was opened from the wallpapers tile.
        val onWallpaperBack: () -> Unit = remember {
            {
                if (wallpaperFromTile) {
                    closePanel()
                } else {
                    panel = LauncherPanel.SideMenu
                }
            }
        }
        // Picking a gradient sets the index (which clears a suggested wallpaper) and clears any image.
        val onSelectSwatch: (Int) -> Unit = remember {
            { index: Int ->
                settingsStore.setBackgroundIndex(index)
                removeWallpaperImage()
            }
        }
        // Picking a drawn wallpaper stores its id and clears any image.
        val onSelectSuggested: (SuggestedWallpaper) -> Unit = remember {
            { wallpaper: SuggestedWallpaper ->
                settingsStore.setSuggestedWallpaper(wallpaper.id)
                removeWallpaperImage()
            }
        }
        val onChooseImage: () -> Unit = remember { { chooseWallpaper() } }
        val onClearImage: () -> Unit = remember { { removeWallpaperImage() } }
        val onToggleWide: (String, Boolean) -> Unit = remember {
            { packageName: String, wide: Boolean ->
                pinSectionBeforeResize(packageName)
                repository.setAppWide(packageName, wide)
            }
        }
        val onGearBounds: (Rect) -> Unit = remember { { rect: Rect -> anchors.gear = rect } }
        val onOpenMenu: () -> Unit = remember {
            {
                panelTarget = null
                panel = LauncherPanel.SideMenu
            }
        }
        // First row of the gear menu: the same as the user icon. The menu closes first, and focus goes back to the
        // gear, so BACK from the quick panel or the settings lands where the user started.
        val onOpenDeviceSettingsFromMenu: () -> Unit = remember {
            {
                panel = LauncherPanel.None
                panelTarget = null
                anchors.panelSource = null
                restoreTarget = null
                focusBarIcon = gearFocus
                openDeviceSettings()
            }
        }
        val onOpenSetup: () -> Unit = remember {
            {
                panelTarget = null
                panel = LauncherPanel.Setup
            }
        }
        // The HOME-button step: OK opens the disclosure; only "Agree" opens the accessibility settings. Both buttons
        // and BACK return to the checklist, whose focus lands on the pending step.
        val onAskHomeKey: () -> Unit = remember { { panel = LauncherPanel.HomeKeyConsent } }
        val onDeclineHomeKey: () -> Unit = remember { { panel = LauncherPanel.Setup } }
        val onAcceptHomeKey: () -> Unit = remember {
            {
                panel = LauncherPanel.Setup
                openAccessibilitySettings()
            }
        }
        val onOpenAccessibilitySettings: () -> Unit = remember { { openAccessibilitySettings() } }
        val onRequestDefaultHome: () -> Unit = remember { { requestDefaultHome() } }
        val onOpenHomeSettings: () -> Unit = remember { { openHomeSettings() } }
        val onOpenAppInfo: (String) -> Unit = remember { { pkg: String -> openAppInfo(pkg) } }
        val onOpenVpn: () -> Unit = remember {
            {
                lifecycleScope.launch {
                    val apps = withContext(Dispatchers.Default) { repository.vpnApps() }
                    vpnApps = apps
                    if (!VPN_SWITCH_AVAILABLE && apps.size == 1) {
                        // Without the switch a single VPN app opens directly, with no dropdown.
                        openVpnApp(apps.first().packageName)
                    } else {
                        panelTarget = null
                        panel = LauncherPanel.Vpn
                    }
                }
            }
        }
        // OK on the switch never opens an app. While working, presses are ignored; the Activity Result callback holds
        // the continuation across the system consent dialog and across a panel close.
        val onToggleVpn: () -> Unit = remember {
            onToggleVpn@{
                if (!VPN_SWITCH_AVAILABLE || vpnBusy.value) return@onToggleVpn
                vpnBusy.value = true
                vpnWorking = true
                vpnConsentShown = false
                if (vpnActive) {
                    lifecycleScope.launch {
                        // True while the system consent dialog is open: its result settles the operation, not this
                        // coroutine. A new activity instance starts with fresh state, so it is never stuck.
                        var consentPending = false
                        try {
                            when (val result = repository.vpnControl.disconnect()) {
                                is VpnDisconnect.Done -> {
                                    // Done means the VPN is off already; awaitOff would forget the app to reconnect.
                                    settleVpnOperation(repository.vpnControl.canReconnect.value)
                                }
                                is VpnDisconnect.NeedsConsent -> {
                                    consentPending = true
                                    vpnConsentResult = { accepted ->
                                        if (!accepted) {
                                            // Cancelled: nothing changes, and the hint explains what to do.
                                            vpnConsentShown = true
                                            settleVpnOperation(false)
                                        } else {
                                            lifecycleScope.launch {
                                                var off = false
                                                try {
                                                    off = repository.vpnControl.awaitOff()
                                                    if (!off) {
                                                        Toast.makeText(this@MainActivity, getString(R.string.toast_vpn_still_on), Toast.LENGTH_SHORT).show()
                                                    }
                                                } finally {
                                                    settleVpnOperation(off && repository.vpnControl.canReconnect.value)
                                                }
                                            }
                                        }
                                    }
                                    val launched = runCatching { requestVpnConsent.launch(result.intent) }.isSuccess
                                    if (!launched) {
                                        vpnConsentResult = null
                                        consentPending = false
                                        Toast.makeText(this@MainActivity, getString(R.string.toast_vpn_failed), Toast.LENGTH_SHORT).show()
                                        settleVpnOperation(false)
                                    }
                                }
                                is VpnDisconnect.Failed -> {
                                    Toast.makeText(this@MainActivity, getString(R.string.toast_vpn_still_on), Toast.LENGTH_SHORT).show()
                                    settleVpnOperation(false)
                                }
                            }
                        } finally {
                            // Covers an exception or a cancellation before any branch settled.
                            if (!consentPending && vpnBusy.value) settleVpnOperation(false)
                        }
                    }
                } else {
                    lifecycleScope.launch {
                        var ok = false
                        try {
                            ok = repository.vpnControl.reconnect()
                            if (!ok) {
                                Toast.makeText(this@MainActivity, getString(R.string.toast_vpn_reconnect_failed), Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            if (vpnBusy.value) settleVpnOperation(ok)
                        }
                    }
                }
            }
        }
        val onOpenSearch: () -> Unit = remember {
            {
                panelTarget = null
                panel = LauncherPanel.Search
            }
        }
        // Move mode: one cell per press. Presses run one at a time and in order (see moveTile); one still waiting
        // when the tile is dropped does nothing.
        val onMoveDirection: (MoveDirection) -> Unit = remember {
            { direction: MoveDirection ->
                val key = movingKey
                if (key != null) {
                    lifecycleScope.launch {
                        moveLock.withLock { if (movingKey == key) moveTile(key, direction) }
                    }
                }
            }
        }
        DisposableEffect(Unit) {
            // OK in the move mode (see dispatchKeyEvent).
            editOkAction = {
                // Only a held tile is dropped here. With nothing held, OK is the focused node's own click (on release):
                // a tile picks itself up (onEditTap), an empty slot opens its dropdown (onSlotSelect).
                if (editing && panel == LauncherPanel.None && !editFocus.confirmFocused && movingKey != null) {
                    dropHeld()
                } else {
                    false
                }
            }
            // Leaving the launcher ends the mode. Nothing is lost: every step is saved as it is made.
            leaveEditAction = {
                editing = false
                movingKey = null
                moveStart = null
                focusSlotState.value = null
                editFocus.slot = null
            }
            onDispose {
                editOkAction = null
                leaveEditAction = null
            }
        }

        // BACK closes the innermost layer; move mode next; at root BACK is consumed in onCreate.
        // The city picker and the app search have their own BACK handler (keyboard first), which runs before this one.
        BackHandler(enabled = panel != LauncherPanel.None || editing) {
            when (panel) {
                LauncherPanel.AppList -> {
                    if (appListFromSettings) {
                        panel = LauncherPanel.SideMenu
                    } else {
                        closePanel()
                    }
                }
                LauncherPanel.SizeList, LauncherPanel.Animations, LauncherPanel.Sounds, LauncherPanel.Blocks, LauncherPanel.TopBar,
                LauncherPanel.Language -> panel = LauncherPanel.SideMenu
                LauncherPanel.Wallpaper -> {
                    if (wallpaperFromTile) {
                        closePanel()
                    } else {
                        panel = LauncherPanel.SideMenu
                    }
                }
                LauncherPanel.TileSections, LauncherPanel.TileFolders, LauncherPanel.ConfirmDeleteFolder ->
                    panel = LauncherPanel.TileOptions
                LauncherPanel.FolderAppOptions -> panel = LauncherPanel.Folder
                LauncherPanel.HomeKeyConsent -> panel = LauncherPanel.Setup
                LauncherPanel.SectionList -> panel = LauncherPanel.SideMenu
                LauncherPanel.SectionActions -> panel = LauncherPanel.SectionList
                LauncherPanel.ConfirmDelete -> panel = LauncherPanel.SectionActions
                // The name input has its own BACK (keyboard first); this covers a BACK it did not take.
                LauncherPanel.NameInput -> panel = nameBackPanel
                LauncherPanel.None -> endMode()
                else -> closePanel()
            }
        }

        // MENU opens the settings dropdown from the root screen. Handled in onKeyDown, so it works
        // without a focused node (for example after a touch).
        DisposableEffect(Unit) {
            menuKeyAction = {
                if (editing) {
                    // MENU does nothing in the move mode; BACK or Confirm leave it first.
                    true
                } else if (panel == LauncherPanel.None) {
                    onOpenMenu()
                    true
                } else {
                    false
                }
            }
            onDispose { menuKeyAction = null }
        }

        // Focus recovery for keys (see dispatchKeyEvent). Nothing happens while a panel is open: the panel owns
        // focus then. Switching to keyboard input first lets the restore request take effect.
        DisposableEffect(Unit) {
            recoverFocus = {
                // Fallback for a key in keyboard mode with nothing focused. The mode change (below) normally
                // restores focus first, and then launcherHasFocus is true or a restore is in flight.
                if (panel == LauncherPanel.None && !launcherHasFocus && !focusRestoreInFlight &&
                    inputModeManager.inputMode == InputMode.Keyboard
                ) {
                    focusRestoreInFlight = true
                    restoreFocusSignal += 1
                    true
                } else {
                    false
                }
            }
            onDispose { recoverFocus = null }
        }
        // The first key after a touch: Android consumes it while leaving touch mode, so the key path never
        // sees it. The mode change is what matters. Restores to the last focused tile (the clock on a cold
        // start) once Compose is in keyboard mode, so the grid's focus request is not refused.
        // Also when something has focus already: in touch mode nothing could take it, so the system gave it.
        LaunchedEffect(Unit) {
            snapshotFlow { inputModeManager.inputMode }.collect { mode ->
                val leftTouch = handledInputMode[0] == InputMode.Touch && mode == InputMode.Keyboard
                handledInputMode[0] = mode
                if (leftTouch && panel == LauncherPanel.None && (launcherHasFocus || !focusRestoreInFlight)) {
                    // Only cleared by the launcher getting focus, so not set when it has it.
                    if (!launcherHasFocus) focusRestoreInFlight = true
                    restoreFocusSignal += 1
                }
            }
        }
        // An OK press that a panel or move change interrupts is made inert (see swallowOkPressEvent). This runs
        // after the change is composed, so it sees the press that is still held.
        LaunchedEffect(panel, movingKey, editing) {
            interruptedOkDownTime = okPressDownTime
        }

        // Focus on the icon that opened a bar-anchored panel, once the bar is interactive again.
        LaunchedEffect(focusBarIcon, panel) {
            val target = focusBarIcon
            if (target != null) {
                if (panel == LauncherPanel.None) {
                    var tries = 0
                    while (tries <= SEARCH_ICON_FOCUS_RETRIES && !runCatching { target.requestFocus() }.getOrDefault(false)) {
                        withFrameNanos { }
                        tries += 1
                    }
                }
                focusBarIcon = null
            }
        }

        // HOME while the launcher is open returns to the root screen with no overlay and no move.
        LaunchedEffect(homeCount) {
            if (homeCount > 0) {
                if (panel != LauncherPanel.None) closePanel()
                editing = false
                movingKey = null
                moveStart = null
                focusSlotState.value = null
                editFocus.slot = null
            }
        }

        LaunchedEffect(movingKey) { holdingTile = movingKey != null }
        // The sound lives only while the switch is on and the app is on screen: nothing runs in the background.
        LaunchedEffect(settings.navigationSound) {
            if (!settings.navigationSound) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // After the first frame, so it never slows the start.
                withFrameNanos { }
                val saved = settingsStore.settings.value
                navSound.enable(saved.navigationSoundChoice, saved.navigationSoundVolume)
                try {
                    awaitCancellation()
                } finally {
                    navSound.disable()
                }
            }
        }
        // Refresh default-home status off the composition hot path (start signal, resume, role result).
        LaunchedEffect(defaultHomeCount) {
            val next = withContext(Dispatchers.Default) { readDefaultHomeStatus(this@MainActivity) }
            if (!defaultHome.configured && next.configured) {
                // An open setup dropdown stays until the user closes it; its focus is already inside the panel.
                // The bell's nearest visible neighbour to the left is the user icon, or the gear when it is hidden.
                if (panel != LauncherPanel.Setup && panel != LauncherPanel.HomeKeyConsent && bellIconFocused.value) {
                    val afterBell = barFallback(BarIconSlot.Setup)
                    // Request before the bell leaves composition, as with the VPN icon.
                    runCatching { afterBell.requestFocus() }
                }
            }
            if (next.configured) bellIconFocused.value = false
            defaultHome = next
        }
        // Collect both VPN flows only while started. The decision is made by [reconcileVpnVisibility], which is inert
        // while disconnect()/awaitOff()/reconnect() is in flight.
        LaunchedEffect(Unit) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(repository.vpnActive, repository.vpnControl.canReconnect) { active, reconnect ->
                    active to reconnect
                }.collect { (active, reconnect) ->
                    vpnActive = active
                    vpnCanReconnect = VPN_SWITCH_AVAILABLE && reconnect
                    reconcileVpnVisibility()
                }
            }
        }
        // A setting can hide the icon that currently has focus. Move it to the nearest visible one to its left.
        LaunchedEffect(
            settings.showUserIcon, settings.showNetworkIcon, settings.showSetupIcon, settings.showVpnIcon,
            settings.showReorderIcon, settings.showSearchIcon, defaultHome.configured, vpnIconShown, panel,
        ) {
            if (panel != LauncherPanel.None) return@LaunchedEffect
            val visibility = currentBarVisibility()
            if (!visibility.user && userIconFocused.value) {
                runCatching { barFallback(BarIconSlot.User).requestFocus() }
                userIconFocused.value = false
            }
            if (!visibility.network && networkIconFocused.value) {
                runCatching { barFallback(BarIconSlot.Network).requestFocus() }
                networkIconFocused.value = false
            }
            if (!visibility.setup && bellIconFocused.value) {
                runCatching { barFallback(BarIconSlot.Setup).requestFocus() }
                bellIconFocused.value = false
            }
            if (!visibility.vpn && vpnIconFocused.value) {
                runCatching { barFallback(BarIconSlot.Vpn).requestFocus() }
                vpnIconFocused.value = false
            }
            if (!visibility.reorder && reorderIconFocused.value) {
                runCatching { barFallback(BarIconSlot.Reorder).requestFocus() }
                reorderIconFocused.value = false
            }
            if (!visibility.search && searchIconFocused.value) {
                runCatching { barFallback(BarIconSlot.Search).requestFocus() }
                searchIconFocused.value = false
            }
        }

        // Arm the restore target when a panel opens, so the tile is known before any focus report.
        LaunchedEffect(panel) {
            if (panel != LauncherPanel.None) restoreTarget = if (focusSlotState.value != null) null else focusedKey.value
        }
        // Fallback: if the restored tile never reports focus, stop filtering tile focus after a while.
        LaunchedEffect(restoreFocusSignal) {
            if (restoreTarget != null) {
                delay(FOCUS_RESTORE_TIMEOUT_MS)
                restoreTarget = null
            }
        }

        // A panel or a moved tile must not outlive the item it refers to. The lists are read in composition, in the
        // same pass as the grid's, so this effect runs only once the grid is composed with the new layout. It stays
        // before the grid, so it also runs before the grid's own focus effects.
        ReadScope {
            val sections = sectionsState.value
            val items = itemsState.value
            LaunchedEffect(items) {
                if (movingKey != null && items.none { it.key == movingKey }) {
                    movingKey = null
                    moveStart = null
                }
                if (panel == LauncherPanel.FolderAppOptions) {
                    // The long-pressed app left the folder, taken out by the user or uninstalled. The folder stays
                    // open on the app next to it. With no apps left it closes, and focus goes to the app on the home
                    // screen.
                    val apps = items.folderEntry(panelTarget)?.apps.orEmpty()
                    if (apps.isEmpty()) {
                        focusedKey.value = folderApp
                        closePanel()
                    } else if (apps.none { it.packageName == folderApp }) {
                        folderApp = folderNeighbor
                        panel = LauncherPanel.Folder
                    }
                }
                val targetGone = when (panel) {
                    LauncherPanel.TileOptions, LauncherPanel.TileSections, LauncherPanel.TileFolders,
                    LauncherPanel.ConfirmDeleteFolder -> items.none { it.key == panelTarget }
                    LauncherPanel.NameInput ->
                        nameMode == NameMode.NewFolderForTile && items.none { it.key == panelTarget }
                    LauncherPanel.Folder -> items.folderEntry(panelTarget) == null
                    LauncherPanel.SectionActions, LauncherPanel.ConfirmDelete ->
                        sections.none { it.id == panelTarget }
                    else -> false
                }
                if (targetGone) closePanel()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // Dropdown anchors are window coordinates; this is where the screen sits in the window.
                .onGloballyPositioned { anchors.rootOrigin = it.positionInWindow() }
                // The wallpaper image replaces the gradient when one is set.
                .then(
                    if (wallpaper != null) {
                        Modifier
                    } else {
                        Modifier.rootBackground(suggested, settings.backgroundIndex)
                    },
                )
                .onFocusChanged {
                    launcherHasFocus = it.hasFocus
                    if (it.hasFocus) focusRestoreInFlight = false
                }
                .moveModeKeys(enabled = editing && movingKey != null, onMove = onMoveDirection),
        ) {
            wallpaper?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Bar and grid stay composed in every panel state. While a panel is open they are not
            // focusable (canFocus = false, bar not clickable), so focus stays in the panel.
            val interactive = panel == LauncherPanel.None
            // While a panel is open, focus cannot enter the bar or the grid (the panel has the focus).
            Column(modifier = Modifier.fillMaxSize().blockFocusEntry(blocked = !interactive)) {
                // Gear, user icon, and the bell/VPN icons while they exist; search at the far right.
                // While a tile is moving, OK on them does nothing.
                SettingsBar(
                    onOpen = { if (!editing) onOpenMenu() },
                    onOpenDeviceSettings = { if (!editing) openDeviceSettings() },
                    onOpenSetup = { if (!editing) onOpenSetup() },
                    onOpenSearch = { if (!editing) onOpenSearch() },
                    onOpenVpn = { if (!editing) onOpenVpn() },
                    onAnchorBounds = onGearBounds,
                    onSearchBounds = { rect: Rect -> anchors.search = rect },
                    onSetupBounds = { rect: Rect -> anchors.setup = rect },
                    onVpnBounds = { rect: Rect -> anchors.vpn = rect },
                    searchFocus = searchFocus,
                    showSearchIcon = settings.showSearchIcon,
                    onSearchFocusChanged = { searchIconFocused.value = it },
                    setupFocus = setupFocus,
                    setupPending = !defaultHome.configured,
                    showSetupIcon = settings.showSetupIcon,
                    onSetupFocusChanged = { bellIconFocused.value = it },
                    vpnFocus = vpnFocus,
                    vpnActive = vpnActive,
                    vpnVisible = settings.showVpnIcon && (VPN_SWITCH_AVAILABLE || vpnActive),
                    onVpnFocusChanged = { vpnIconFocused.value = it },
                    interactive = interactive,
                    gearFocus = gearFocus,
                    userFocus = userFocus,
                    showUserIcon = settings.showUserIcon,
                    onUserFocusChanged = { userIconFocused.value = it },
                    reorderFocus = reorderFocus,
                    showReorderIcon = settings.showReorderIcon,
                    portrait = portrait,
                    onOpenReorder = { if (!editing) onReorder() },
                    onReorderFocusChanged = { reorderIconFocused.value = it },
                    networkFocus = networkFocus,
                    showNetworkIcon = settings.showNetworkIcon && networkLatched,
                    networkState = networkStateProvider,
                    onOpenNetwork = { if (!editing) openNetworkSettings() },
                    onNetworkFocusChanged = { networkIconFocused.value = it },
                    onExitDown = onGearDown,
                    editing = editing,
                    onConfirm = endMode,
                    onEditDown = onEditDown,
                    confirmFocus = confirmFocus,
                    onConfirmFocusChanged = { editFocus.confirmFocused = it },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        // UP that finds no tile above leaves the grid for the gear. Tiles above are found by
                        // the normal search first, so this only applies to the top row. Moving a tile never
                        // reaches the gear. LEFT and RIGHT at the ends of the grid stay on the tile: the bar's
                        // icons reach past the grid's edges, so the search would jump up to them.
                        .focusProperties {
                            onExit = {
                                when (requestedFocusDirection) {
                                    FocusDirection.Up -> {
                                        cancelFocusChange()
                                        // In the move mode UP reaches the Confirm button, but not with a tile held.
                                        if (interactive && editing && movingKey == null) {
                                            // Remember the tile that has focus now: DOWN from the button and a
                                            // confirm go back to it (see onEditDown and endMode).
                                            val onSlot = editFocus.slot
                                            editFocus.returnSlot = onSlot
                                            editFocus.returnKey = if (onSlot != null) null else tileFocus.lastReported ?: focusedKey.value
                                            confirmFocus.requestFocus()
                                        } else if (interactive && !editing) {
                                            gearFocus.requestFocus()
                                        }
                                    }
                                    FocusDirection.Left, FocusDirection.Right -> cancelFocusChange()
                                    else -> Unit
                                }
                            }
                        }
                        // focusProperties must come before focusGroup: the group is the focus target it applies to.
                        .focusGroup(),
                ) {
                    // A move step recomposes this scope and the grid, not the screen around them.
                    ReadScope {
                        // Collected here, so a change recomposes the grid only.
                        val networkState by repository.networkState.collectAsState()
                        val recentApps by repository.recentApps.collectAsState()
                        if (portrait) {
                            PortraitTileGrid(
                                sections = sectionsState.value,
                                networkState = networkState,
                                recentApps = recentApps,
                                onAppClick = onAppClick,
                                onFolderClick = onFolderClick,
                                focusedPackage = focusedPackage,
                                onTileFocused = onTileFocused,
                                onLongPressSelect = onLongPressSelect,
                                restoreFocusSignal = restoreFocusSignal,
                                focusEnabled = panel == LauncherPanel.None,
                                weather = weather,
                                onClockClick = onClockClick,
                                onMoreAppsClick = onMoreAppsClick,
                                forecast = forecast,
                                systemStats = repository.systemStats,
                                onWeeklyWeatherClick = onWeeklyWeatherClick,
                                onSystemClick = onSystemClick,
                                onWallpapersClick = onWallpapersClick,
                                onNetworkClick = onNetworkClick,
                                onRecentAppsClick = onRecentAppsClick,
                                onSimpleClockClick = onSimpleClockClick,
                                onCalendarClick = onCalendarClick,
                                clockCells = settings.clockCells,
                                weekCells = settings.weekCells,
                                cellsPerColumn = cells,
                                columns = settings.portraitColumns,
                                cornerRadiusDp = settings.cornerRadiusDp,
                                editing = editing,
                                onDragStart = onTouchDragStart,
                                onPortraitDrop = onPortraitDrop,
                                moveAnimations = settings.moveAnimations,
                                tileAnimations = settings.tileAnimations,
                            )
                        } else MetroTileGrid(
                            sections = sectionsState.value,
                            networkState = networkState,
                            recentApps = recentApps,
                            onNetworkClick = onNetworkClick,
                            onRecentAppsClick = onRecentAppsClick,
                            onSimpleClockClick = onSimpleClockClick,
                            onCalendarClick = onCalendarClick,
                            onAppClick = onAppClick,
                            onFolderClick = onFolderClick,
                            focusedPackage = focusedPackage,
                            onTileFocused = onTileFocused,
                            movingPackage = movingKey,
                            editing = editing,
                            onSlotSelect = onSlotSelect,
                            onSlotFocused = onSlotFocused,
                            focusSlot = focusSlotState.value,
                            onLongPressSelect = onLongPressSelect,
                            onTouchDragStart = onTouchDragStart,
                            onTouchDrop = onTouchDrop,
                            clockCells = settings.clockCells,
                            weekCells = settings.weekCells,
                            tileAnimations = settings.tileAnimations,
                            moveAnimations = settings.moveAnimations,
                            animateEntrance = entranceOn,
                            cellsPerColumn = cells,
                            cornerRadiusDp = settings.cornerRadiusDp,
                            restoreFocusSignal = restoreFocusSignal,
                            weather = weather,
                            onClockClick = onClockClick,
                            onMoreAppsClick = onMoreAppsClick,
                            forecast = forecast,
                            systemStats = repository.systemStats,
                            onWeeklyWeatherClick = onWeeklyWeatherClick,
                            onSystemClick = onSystemClick,
                            onWallpapersClick = onWallpapersClick,
                            // Panels own focus while open; the grid applies the pending restore when they close.
                            focusEnabled = panel == LauncherPanel.None,
                        )
                    }
                }
            }

            // Settings and tile dropdowns. They are drawn in this tree, not in a Popup window, so BACK and
            // D-pad stay with the activity (the root BackHandler closes them one step at a time). A
            // transparent catcher behind the dropdown closes it on a tap outside.
            // The tile's dropdowns hang under the tile; the settings ones under the gear; setup under the bell.
            val tileAnchored = panel == LauncherPanel.TileOptions || panel == LauncherPanel.TileSections ||
                panel == LauncherPanel.TileFolders || panel == LauncherPanel.ConfirmDeleteFolder ||
                panel == LauncherPanel.SlotWidgets
            val setupAnchored = panel == LauncherPanel.Setup || panel == LauncherPanel.HomeKeyConsent
            val vpnAnchored = panel == LauncherPanel.Vpn
            if (panel == LauncherPanel.SideMenu || panel == LauncherPanel.Wallpaper || tileAnchored || setupAnchored || vpnAnchored ||
                panel == LauncherPanel.SectionList || panel == LauncherPanel.SectionActions ||
                panel == LauncherPanel.ConfirmDelete || panel == LauncherPanel.Animations || panel == LauncherPanel.Sounds ||
                panel == LauncherPanel.Blocks || panel == LauncherPanel.TopBar || panel == LauncherPanel.Language
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onTap = { closePanel() }) },
                ) {}
                AnchoredDropdown(
                    anchor = anchors.inRoot(
                        when {
                            tileAnchored -> anchors.tile
                            setupAnchored -> anchors.setup
                            vpnAnchored -> anchors.vpn
                            else -> anchors.gear
                        },
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // This content is its own recompose scope, so the lists can be read here.
                    when (panel) {
                        LauncherPanel.Wallpaper -> WallpaperPanel(
                            // A suggested wallpaper or an image is shown instead of the gradient, so no gradient is marked.
                            selectedIndex = if (wallpaper != null || suggested != null) -1 else settings.backgroundIndex,
                            selectedSuggested = if (wallpaper != null) null else suggested,
                            hasImage = wallpaper != null,
                            onSelectSwatch = onSelectSwatch,
                            onSelectSuggested = onSelectSuggested,
                            onChooseImage = onChooseImage,
                            onClearImage = onClearImage,
                            onBack = onWallpaperBack,
                        )
                        LauncherPanel.TileOptions -> itemsState.value.firstOrNull { it.key == panelTarget }?.let { target ->
                            TileOptionsPanel(
                                title = target.title(),
                                openLabel = stringResource(if (target is ClockEntry) R.string.action_change_city else R.string.action_open),
                                canMove = target.isMovable(),
                                wide = (target as? AppEntry)?.app?.wide,
                                canUninstall = target is AppEntry,
                                onOpen = onOpenTarget,
                                onMove = onMoveTile,
                                onToggleSize = onToggleSizeTarget,
                                onUninstall = onUninstallTarget,
                                sectionName = sectionsState.value.sectionOf(target.key)?.let { sectionTitle(it) },
                                onSection = onOpenTileSections,
                                clockCells = if (target is ClockEntry) settings.clockCells else null,
                                weekCells = if (target is WeeklyWeatherEntry) settings.weekCells else null,
                                onToggleWeekSize = onToggleWeekSize,
                                onToggleClockSize = onToggleClockSize,
                                canRemove = target is AppEntry || target is WeeklyWeatherEntry || target is SystemEntry ||
                                    target is WallpapersEntry || target is NetworkEntry ||
                                    target is SimpleClockEntry || target is CalendarEntry ||
                                    target is RecentAppsEntry,
                                canOpen = !editing && target !is SimpleClockEntry && target !is CalendarEntry,
                                onRemove = onRemoveTarget,
                                onFolder = if (target is AppEntry) onOpenTileFolders else null,
                                onRename = if (target is FolderEntry) onRenameFolder else null,
                                onDeleteFolder = if (target is FolderEntry) onAskDeleteFolder else null,
                            )
                        }
                        LauncherPanel.TileFolders -> {
                            // The stored folders, not the tiles: one whose apps are all hidden has no tile.
                            val folders by repository.folderStore.folders.collectAsState()
                            TileFoldersPanel(
                                folders = folders,
                                onPick = onPickFolderForTile,
                                onNew = onNewFolderForTile,
                            )
                        }
                        LauncherPanel.ConfirmDeleteFolder -> itemsState.value.firstOrNull { it.key == panelTarget }?.let { target ->
                            ConfirmDeletePanel(
                                title = stringResource(R.string.dialog_delete_folder_title),
                                message = stringResource(R.string.dialog_delete_folder_message, target.title()),
                                onConfirm = onConfirmDeleteFolder,
                                onCancel = { panel = LauncherPanel.TileOptions },
                            )
                        }
                        LauncherPanel.TileSections -> TileSectionsPanel(
                            sections = sectionsState.value,
                            currentId = sectionsState.value.sectionOf(panelTarget)?.id,
                            onPick = onPickSectionForTile,
                            onNew = onNewSectionForTile,
                        )
                        LauncherPanel.SectionList -> SectionListPanel(
                            sections = sectionsState.value,
                            onOpen = onOpenSection,
                            onNew = onNewSection,
                        )
                        LauncherPanel.SectionActions -> sectionsState.value.firstOrNull { it.id == panelTarget }?.let { section ->
                            val sections = sectionsState.value
                            val index = sections.indexOfFirst { it.id == section.id }
                            SectionActionsPanel(
                                name = sectionTitle(section),
                                canMoveBefore = index > 0,
                                canMoveAfter = index < sections.lastIndex,
                                canDelete = section.id != FALLBACK_SECTION_ID,
                                onRename = onRenameSection,
                                onMoveBefore = { onMoveSection(index - 1) },
                                onMoveAfter = { onMoveSection(index + 1) },
                                onDelete = onAskDeleteSection,
                            )
                        }
                        LauncherPanel.ConfirmDelete -> sectionsState.value.firstOrNull { it.id == panelTarget }?.let { section ->
                            val fallbackSection = sectionsState.value.firstOrNull { it.id == FALLBACK_SECTION_ID }
                            val fallback = if (fallbackSection != null) {
                                sectionTitle(fallbackSection)
                            } else {
                                stringResource(R.string.section_other)
                            }
                            ConfirmDeletePanel(
                                title = stringResource(R.string.dialog_delete_section_title),
                                message = stringResource(R.string.dialog_delete_section_message, sectionTitle(section), fallback),
                                onConfirm = onConfirmDeleteSection,
                                onCancel = { panel = LauncherPanel.SectionActions },
                            )
                        }
                        LauncherPanel.Sounds -> SoundsPanel(
                            soundOn = settings.navigationSound,
                            volumePercent = settings.navigationSoundVolume,
                            choice = settings.navigationSoundChoice,
                            onToggleSound = onToggleNavigationSound,
                            onVolumeStep = onSoundVolumeStep,
                            onChoose = onSoundChoose,
                            onBack = onSubPanelBack,
                        )
                        LauncherPanel.Animations -> AnimationsPanel(
                            entranceAnimation = settings.animateEntrance,
                            onToggleEntrance = onToggleEntranceAnimation,
                            tileAnimations = settings.tileAnimations,
                            moveAnimations = settings.moveAnimations,
                            menuAnimations = settings.menuAnimations,
                            onToggleTile = onToggleTileAnimations,
                            onToggleMove = onToggleMoveAnimations,
                            onToggleMenu = onToggleMenuAnimations,
                            onBack = onSubPanelBack,
                        )
                        LauncherPanel.SlotWidgets -> SlotWidgetsPanel(
                            hiddenWidgetsFlow = repository.hiddenWidgets,
                            appsFlow = repository.apps,
                            hiddenPackagesFlow = repository.hiddenPackages,
                            foldersFlow = repository.folderStore.folders,
                            onPickWidget = onPickSlotWidget,
                            onPickApp = onPickSlotApp,
                            onClose = closePanel,
                        )
                        LauncherPanel.Language -> LanguagePanel(
                            current = languageTag,
                            onSelect = onSelectLanguage,
                            onOpenSystemSettings = onOpenSystemLanguage,
                            onBack = onSubPanelBack,
                        )
                        LauncherPanel.Blocks -> BlocksPanel(
                            hiddenWidgetsFlow = repository.hiddenWidgets,
                            onToggleWidget = onToggleWidget,
                            onBack = onSubPanelBack,
                        )
                        LauncherPanel.Setup -> SetupPanel(
                            status = defaultHome,
                            onSetDefaultHome = onRequestDefaultHome,
                            onOpenCompetingInfo = onOpenAppInfo,
                            onOpenHomeSettings = onOpenHomeSettings,
                            onAskHomeKey = onAskHomeKey,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        )
                        LauncherPanel.HomeKeyConsent -> HomeKeyConsentPanel(
                            onAccept = onAcceptHomeKey,
                            onDecline = onDeclineHomeKey,
                        )
                        LauncherPanel.Vpn -> VpnPanel(
                            apps = vpnApps,
                            vpnOn = vpnActive,
                            vpnWorking = vpnWorking,
                            consentHint = vpnConsentShown,
                            switchFocus = vpnSwitchFocus,
                            // A VPN that is off and cannot be turned back on from here has no switch: its apps are listed.
                            showSwitch = VPN_SWITCH_AVAILABLE && (vpnActive || vpnCanReconnect),
                            onToggleVpn = onToggleVpn,
                            onOpenApp = { pkg -> openVpnApp(pkg) },
                            onOpenSettings = { openVpnSettings() },
                        )
                        LauncherPanel.TopBar -> TopBarPanel(
                            showUserIcon = settings.showUserIcon,
                            showNetworkIcon = settings.showNetworkIcon,
                            showSetupIcon = settings.showSetupIcon,
                            showVpnIcon = settings.showVpnIcon,
                            showReorderIcon = settings.showReorderIcon,
                            showSearchIcon = settings.showSearchIcon,
                            onToggleUser = onToggleUserIcon,
                            onToggleNetwork = onToggleNetworkIcon,
                            onToggleSetup = onToggleSetupIcon,
                            onToggleVpn = onToggleVpnIcon,
                            onToggleReorder = onToggleReorderIcon,
                            onToggleSearch = onToggleSearchIcon,
                            onBack = onSubPanelBack,
                        )
                        else -> SideMenuPanel(
                            cellsPerColumn = if (portrait) settings.portraitColumns else cells,
                            onCellsPerColumnChange = if (portrait) onPortraitColumnsChange else onCellsChange,
                            cornerRadiusDp = settings.cornerRadiusDp,
                            onCornerRadiusChange = onCornerRadiusChange,
                            onOpenWallpaper = onOpenWallpaper,
                            onOpenAnimations = onOpenAnimations,
                            onReorder = onReorder,
                            onOpenAppList = onOpenAppList,
                            onOpenSizeList = onOpenSizeList,
                            onOpenSections = onOpenSectionList,
                            onOpenBlocks = onOpenBlocks,
                            onOpenLanguage = onOpenLanguage,
                            onOpenTopBar = onOpenTopBar,
                            onOpenDeviceSettings = onOpenDeviceSettingsFromMenu,
                            onOpenSounds = onOpenSounds,
                        )
                    }
                }
            }

            // Folder, recent apps and search animate their opening and closing (PanelTransition): the closing picture
            // outlives the panel state, which is None at once. Each is outside the chain below so it stays composed.
            ReadScope {
                // Everything the panel shows is in this value, so while it closes the frozen copy cannot change (the
                // closing clears panelTarget and folderApp, and the app menu must not flash).
                val folder = if (panel == LauncherPanel.Folder || panel == LauncherPanel.FolderAppOptions) {
                    itemsState.value.folderEntry(panelTarget)?.let {
                        FolderOpen(it, panel == LauncherPanel.FolderAppOptions, folderApp, anchors.folderApp)
                    }
                } else {
                    null
                }
                PanelTransition(
                    state = folder,
                    source = { anchors.panelSource },
                    immediateClose = { takeSkipClose(anchors, LauncherPanel.Folder) },
                ) { frozen, panelModifier ->
                    val open = frozen.entry
                    val appOptions = frozen.appOptions
                    FolderPanel(
                        name = folderTitle(open.folder),
                        apps = open.apps,
                        onLaunch = onLaunchFromPanel,
                        onAppLongClick = onFolderAppLongPress,
                        onClose = closePanel,
                        focusApp = frozen.focusApp,
                        covered = appOptions,
                        modifier = Modifier.fillMaxSize(),
                        panelModifier = panelModifier,
                    )
                    val app = open.apps.firstOrNull { it.packageName == frozen.focusApp }
                    if (appOptions && app != null) {
                        // Over the open folder. BACK and a tap outside return to it.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) { detectTapGestures(onTap = { onFolderAppBack() }) },
                        ) {}
                        AnchoredDropdown(
                            anchor = anchors.inRoot(frozen.appBounds),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            FolderAppPanel(
                                title = app.label,
                                onOpen = { onLaunchFromPanel(app.packageName) },
                                onRemove = onRemoveFromFolder,
                            )
                        }
                    }
                }
            }
            ReadScope {
                val recents by repository.recentApps.collectAsState()
                PanelTransition(
                    state = if (panel == LauncherPanel.RecentApps) recents else null,
                    source = { anchors.panelSource },
                    immediateClose = { takeSkipClose(anchors, LauncherPanel.RecentApps) },
                ) { shown, panelModifier ->
                    // The folder panel reused: no app menu, so no rename, delete or remove. Closes on X, BACK, tap outside.
                    FolderPanel(
                        name = stringResource(R.string.block_recent_apps),
                        apps = shown,
                        onLaunch = onLaunchFromPanel,
                        onAppLongClick = NoAppLongClick,
                        onClose = closePanel,
                        focusApp = null,
                        covered = false,
                        modifier = Modifier.fillMaxSize(),
                        panelModifier = panelModifier,
                    )
                }
            }
            PanelTransition(
                state = if (panel == LauncherPanel.Search) Unit else null,
                source = { anchors.search },
                immediateClose = { takeSkipClose(anchors, LauncherPanel.Search) },
            ) { _, panelModifier ->
                // Every installed app, hidden ones and folder members included. Closes on a tap outside.
                SearchPanel(
                    appsFlow = repository.apps,
                    onLaunch = onLaunchFromPanel,
                    onClose = closePanel,
                    modifier = Modifier.fillMaxSize(),
                    panelModifier = panelModifier,
                )
            }
            if (panel == LauncherPanel.AppList) {
                // Side panel, no scrim, so the tiles stay visible while apps are shown or hidden. A tap
                // outside it closes the panel; its own pointer input keeps taps on it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onTap = { closePanel() }) },
                ) {
                    AppListPanel(
                        appsFlow = repository.apps,
                        hiddenFlow = repository.hiddenPackages,
                        hiddenWidgetsFlow = repository.hiddenWidgets,
                        checkboxFirst = !appListFromSettings,
                        onLaunch = onLaunchFromPanel,
                        onToggleHidden = onToggleHidden,
                        onOpenAccessory = onOpenAccessory,
                        onToggleWidget = onToggleWidget,
                        onBack = onAppListBack,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.systemBars)
                            .fillMaxHeight(),
                    )
                }
            } else if (panel == LauncherPanel.SizeList) {
                // Full-screen size list. The scrim takes taps so the grid below does not receive them.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OVERLAY_SCRIM_COLOR)
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) },
                ) {
                    ReadScope {
                        val items = itemsState.value
                        SizeListPanel(
                            apps = remember(items) { items.allApps() },
                            clockCells = settings.clockCells,
                            onToggleClock = toggleClockCells,
                            weekCells = settings.weekCells,
                            onToggleWeek = toggleWeekCells,
                            onToggleWide = onToggleWide,
                            onBack = onSubPanelBack,
                            modifier = Modifier.align(Alignment.TopEnd).fillMaxHeight(),
                        )
                    }
                }
            } else if (panel == LauncherPanel.NameInput) {
                // Centered name input, shared by sections and folders, new and renamed. Its own BACK handler runs
                // first (keyboard, then one level up); a tap outside closes the whole menu.
                ReadScope {
                    SectionNamePanel(
                        title = when (nameMode) {
                            NameMode.NewSection, NameMode.NewSectionForTile -> stringResource(R.string.section_new_title)
                            NameMode.RenameSection -> stringResource(R.string.section_rename_title)
                            NameMode.NewFolderForTile -> stringResource(R.string.folder_new_title)
                            NameMode.RenameFolder -> stringResource(R.string.action_rename)
                        },
                        initialName = when (nameMode) {
                            NameMode.RenameSection ->
                                // The translated name of a default one, so the field shows what the user sees.
                                sectionsState.value.firstOrNull { it.id == panelTarget }?.let { sectionTitle(it) }.orEmpty()
                            NameMode.RenameFolder ->
                                itemsState.value.firstOrNull { it.key == panelTarget }?.title().orEmpty()
                            NameMode.NewSection, NameMode.NewSectionForTile, NameMode.NewFolderForTile -> ""
                        },
                        onSave = onNameSave,
                        onBack = onNameBack,
                        onDismiss = closePanel,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (panel == LauncherPanel.City) {
                // Full-screen picker; its own tap catcher closes it on a tap outside, like the folder panel.
                CityPanel(
                    searchCities = { query -> repository.weatherStore.searchCities(query) },
                    locateDevice = { locateDevice() },
                    onPick = { city ->
                        lifecycleScope.launch { repository.weatherStore.setCity(city) }
                        closePanel()
                    },
                    onClose = closePanel,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    /** Set by the composable while the launcher screen is shown. Returns true when it handled MENU. */
    private var menuKeyAction: (() -> Boolean)? = null

    /**
     * Set by the composable while the launcher screen is shown. Called for a D-pad or OK key when nothing in
     * the launcher has focus (after a touch, the display is in touch mode and the initial focus is refused).
     * Switches to keyboard input and restores focus to the last tile. Returns true when it took the key.
     */
    private var recoverFocus: (() -> Boolean)? = null

    /** Set by the composable while the launcher screen is shown. OK in the move mode: drops or picks up a tile; false when not handled. */
    private var editOkAction: (() -> Boolean)? = null

    /** Set by the composable while the launcher screen is shown. Ends the move mode, saved. */
    private var leaveEditAction: (() -> Unit)? = null

    /** Whether a node in the launcher's root tree has focus. Written from onFocusChanged. */
    private var launcherHasFocus = false

    /** The key whose press focus recovery took; its repeats and release are swallowed with it. */
    private var recoveredKeyCode: Int? = null

    /**
     * Set when a restore has been requested and focus has not landed yet. Cleared when the launcher gets focus.
     * Keeps the key fallback and the mode change from requesting the same restore twice.
     */
    private var focusRestoreInFlight = false

    /** downTime of the OK press that is held now, or null. Written on press and release. */
    private var okPressDownTime: Long? = null

    /** downTime of an OK press that a panel or move change interrupted, or that dropped a tile; the rest is swallowed. */
    private var interruptedOkDownTime: Long? = null

    /**
     * Runs before the views and the focus system. Focus recovery is handled here, so a key that would be
     * ignored in a focus-less state is the one that restores focus, and its release never reaches a tile
     * (OK would otherwise click the tile on release).
     */
    // The super call is the public framework dispatch; lint's RestrictedApi flags it as a false positive.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            // A direction key arms the navigation sound: the first focus that follows plays it (see NavSound).
            // Any other key, or a held tile (its steps sound by themselves), leaves it off.
            if (!holdingTile && (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
            ) {
                navSound.arm(event.keyCode)
            } else {
                navSound.disarm()
            }
        }
        if (event.keyCode in OK_KEYS) {
            if (swallowOkPressEvent(event)) return true
            // Move mode: a new OK press drops or picks up a tile here, not through the tile's click, which is lost
            // when a move step recreates the tile during the press. The press that did it has only repeats and a
            // release left, so it cannot act twice. The rest of this press is swallowed.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
                editOkAction?.invoke() == true
            ) {
                interruptedOkDownTime = event.downTime
                return true
            }
        }
        if (event.keyCode in FOCUS_RECOVERY_KEYS) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.keyCode == recoveredKeyCode && event.repeatCount > 0) return true
                if (recoverFocus?.invoke() == true) {
                    // The app brings focus back here: not a move.
                    navSound.disarm()
                    recoveredKeyCode = event.keyCode
                    return true
                }
            } else if (event.action == KeyEvent.ACTION_UP && event.keyCode == recoveredKeyCode) {
                recoveredKeyCode = null
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) navSound.disarm()
        return super.dispatchTouchEvent(ev)
    }

    override fun onDestroy() {
        coverHandler.removeCallbacks(coverTimeout)
        navSound.disable()
        super.onDestroy()
    }

    /**
     * Tracks the OK press by downTime. A new press starts with a DOWN that has repeatCount 0, so a lost release
     * cannot keep OK dead. When a panel or move change interrupted this press (see the LaunchedEffect in
     * LauncherScreen), its repeats and its release are consumed: they must not click the row that took focus
     * or drop a tile that was just picked up. Returns true when the event is consumed.
     */
    private fun swallowOkPressEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            okPressDownTime = event.downTime
            return false
        }
        val interrupted = interruptedOkDownTime == event.downTime
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.downTime == okPressDownTime) okPressDownTime = null
            if (interrupted) interruptedOkDownTime = null
        }
        return interrupted
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU && menuKeyAction?.invoke() == true) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        repository.start()
        // Once per process, off the main thread: the HOME service is hidden on devices that are not Android TV.
        lifecycleScope.launch(Dispatchers.Default) { applyHomeKeyServiceAvailability(applicationContext) }
    }

    override fun onStop() {
        // Leaving, recreating or HOME: the entrance has had its only chance in this process.
        entrancePending = false
        moveStart = null
        // Leaving the launcher (another app, HOME) ends the move mode, but not a recreation, which restores it.
        if (!isChangingConfigurations) leaveEditAction?.invoke()
        repository.stop()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homeSignal.update { it + 1 }
    }

    override fun onPause() {
        // Only a pause after the cover went up counts: RESUMED can still be current right after the launch call.
        if (systemCoverVisible) coverPausedSeen = true
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (systemCoverVisible && coverPausedSeen) clearSystemCover()
        defaultHomeSignal.update { it + 1 }
    }

    /**
     * Moves [key] one cell in [direction] and fixes it there. [moveStep] finds the cell, which can be in a
     * neighbouring section; when there is none, nothing happens.
     *
     * Reads the repository's current values, not the composed ones, so a press that arrives before a
     * recomposition is not based on old sections. The repository can publish the new layout a moment after
     * [AppRepository.placeTiles] returns, so this waits for it; callers hold [moveLock], so the next press starts
     * from the result of this one. The wait is bounded because a placement that changes nothing publishes nothing.
     */
    private suspend fun moveTile(key: String, direction: MoveDirection) {
        val sections = repository.launcherSections.value
        val settings = repository.settingsStore.settings.value
        val dColumn = when (direction) {
            MoveDirection.Left -> -1
            MoveDirection.Right -> 1
            MoveDirection.Up, MoveDirection.Down -> 0
        }
        val dRow = when (direction) {
            MoveDirection.Up -> -1
            MoveDirection.Down -> 1
            MoveDirection.Left, MoveDirection.Right -> 0
        }
        val step = moveStep(
            sections = sections,
            key = key,
            dColumn = dColumn,
            dRow = dRow,
            cellsPerColumn = settings.cellsPerColumn,
            clockCells = settings.clockCells,
            weekCells = settings.weekCells,
            start = moveStart,
        ) ?: return
        // Every step is computed from the layout at pick-up; the pins hold the whole layout drawn by this step.
        moveStart = step.start
        // One sound per step: a held tile moves no focus (see NavSound).
        navSound.playKey(
            when (direction) {
                MoveDirection.Left -> KeyEvent.KEYCODE_DPAD_LEFT
                MoveDirection.Right -> KeyEvent.KEYCODE_DPAD_RIGHT
                MoveDirection.Up -> KeyEvent.KEYCODE_DPAD_UP
                MoveDirection.Down -> KeyEvent.KEYCODE_DPAD_DOWN
            },
        )
        repository.placeTiles(step.pins)
        withTimeoutOrNull(MOVE_PUBLISH_TIMEOUT_MS) {
            repository.launcherSections.first { it !== sections }
        }
    }

    /** Held for one move step at a time. It is fair, so presses keep their order. */
    private val moveLock = Mutex()

    /** The layout at pick-up of the tile being moved: null on every pick-up and once the hold ends. */
    private var moveStart: MoveStart? = null

    /**
     * Fixes the section of [key] as drawn, right before its size changes, so only the neighbours in the way move.
     * Nothing is saved when the section is fixed already.
     */
    private fun pinSectionBeforeResize(key: String) {
        val settings = repository.settingsStore.settings.value
        val pins = sectionPins(repository.launcherSections.value, key, settings.cellsPerColumn, settings.clockCells, settings.weekCells)
        if (pins.isNotEmpty()) repository.placeTiles(pins)
    }

    /** Saves the picked image as the wallpaper; tells the user when the file cannot be used. */
    private fun applyWallpaper(uri: Uri) {
        lifecycleScope.launch {
            if (repository.wallpaperStore.setFromUri(uri)) {
                // The gallery image wins over a suggested wallpaper; the old choice is cleared so none stays stale.
                repository.settingsStore.setSuggestedWallpaper(null)
            } else {
                Toast.makeText(this@MainActivity, getString(R.string.toast_bad_image), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * The device's city for "Usar mi ubicación". Asks for the coarse location permission first, and only
     * here: the city panel calls this when the user chooses the row. Cancelling the caller also cancels the
     * wait for the answer.
     */
    private suspend fun locateDevice(): DeviceCityResult {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED || askLocationPermission()
        return if (granted) repository.weatherStore.cityFromDevice() else DeviceCityResult.NoPermission
    }

    private suspend fun askLocationPermission(): Boolean {
        val answer = CompletableDeferred<Boolean>()
        locationAnswer = answer
        requestLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        return answer.await()
    }

    /** Storage settings for the memory and storage tile. Falls back to the main settings, then to a message. */
    private fun openStorageSettings() {
        for (action in listOf(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, Settings.ACTION_SETTINGS)) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: ActivityNotFoundException) {
                // Not on this device; try the next one.
            }
        }
        Toast.makeText(this, getString(R.string.toast_no_storage_settings), Toast.LENGTH_SHORT).show()
    }

    /** Network settings for the network block. Falls back to wireless, then to the main settings, then to a message. */
    private fun openNetworkSettings() {
        val actions = listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
        for (action in actions) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: ActivityNotFoundException) {
                // Not on this device; try the next one.
            } catch (_: SecurityException) {
                // Refused by the device; try the next one.
            }
        }
        Toast.makeText(this, getString(R.string.toast_network_settings_failed), Toast.LENGTH_SHORT).show()
    }

    /** The system language settings. Falls back to the main settings, then to a message. */
    private fun openSystemLanguageSettings() {
        for (action in listOf(Settings.ACTION_LOCALE_SETTINGS, Settings.ACTION_SETTINGS)) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: ActivityNotFoundException) {
                // Not on this device; try the next one.
            } catch (_: SecurityException) {
                // Refused by the device; try the next one.
            }
        }
        Toast.makeText(this, getString(R.string.toast_language_settings_failed), Toast.LENGTH_SHORT).show()
    }

    /**
     * Google TV's quick panel from the user icon, or the device settings where there is none. Focus stays on the icon
     * for when the user comes back.
     */
    private fun openDeviceSettings() {
        val opened = openQuickPanelOrSettings(this)
        if (!opened) Toast.makeText(this, getString(R.string.toast_settings_failed), Toast.LENGTH_SHORT).show()
    }

    /** The system accessibility settings, where the user turns the HOME-button service on or off. */
    private fun openAccessibilitySettings() {
        val opened = listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS, Settings.ACTION_SETTINGS).any { action ->
            try {
                startActivity(Intent(action))
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
        if (!opened) Toast.makeText(this, getString(R.string.toast_settings_failed), Toast.LENGTH_SHORT).show()
    }

    /** Asks the system to make this launcher the default HOME (RoleManager on 29+, else HOME settings). */
    private fun requestDefaultHome() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(android.app.role.RoleManager::class.java)
            if (roleManager != null && !roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                launchOverCover(
                    start = {
                        runCatching {
                            roleRequestAt = android.os.SystemClock.elapsedRealtime()
                            requestHomeRole.launch(roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME))
                        }.isSuccess
                    },
                    onFail = { openHomeSettings() },
                )
                return
            }
        }
        openHomeSettings()
    }

    /**
     * Runs [start] (which opens a translucent system screen) with the cover up on Android TV. The cover is shown
     * first and [start] runs two frames later, so the cover is already drawn when the system screen appears. When
     * [start] returns false the cover is removed and [onFail] runs. Elsewhere [start] runs at once, no cover.
     */
    private fun launchOverCover(start: () -> Boolean, onFail: () -> Unit) {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            if (!start()) onFail()
            return
        }
        val token = ++coverToken
        coverPausedSeen = false
        systemCoverVisible = true
        scheduleCoverTimeout(SYSTEM_SCREEN_COVER_ARM_TIMEOUT_MS)
        val choreographer = android.view.Choreographer.getInstance()
        choreographer.postFrameCallback {
            choreographer.postFrameCallback {
                if (token != coverToken || !systemCoverVisible) return@postFrameCallback
                val started = runCatching { start() }.getOrDefault(false)
                if (started) {
                    scheduleCoverTimeout(SYSTEM_SCREEN_COVER_LAUNCH_TIMEOUT_MS)
                } else {
                    clearSystemCover()
                    onFail()
                }
            }
        }
    }

    private fun scheduleCoverTimeout(delayMs: Long) {
        coverHandler.removeCallbacks(coverTimeout)
        coverHandler.postDelayed(coverTimeout, delayMs)
    }

    /** Removes the cover and its pending timeout. Safe to call at any time. */
    private fun clearSystemCover() {
        coverToken++
        coverHandler.removeCallbacks(coverTimeout)
        coverPausedSeen = false
        systemCoverVisible = false
    }

    /** Opens the system app-info screen for [packageName] (used for the competing HOME launcher). */
    private fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openHomeSettings()
        } catch (_: SecurityException) {
            openHomeSettings()
        }
    }

    private fun openVpnApp(packageName: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        val ok = launch != null && runCatching { startActivity(launch) }.isSuccess
        if (!ok) openVpnSettings()
    }

    private fun openVpnSettings() {
        val ok = runCatching { startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }.isSuccess
        if (!ok) Toast.makeText(this, getString(R.string.toast_vpn_failed), Toast.LENGTH_SHORT).show()
    }

    /** Opens the system home/launcher settings. Focus stays on the bar for when the user comes back. */
    private fun openHomeSettings() {
        val intents = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        )
        launchOverCover(
            start = {
                intents.any { intent ->
                    try {
                        startActivity(intent)
                        true
                    } catch (_: ActivityNotFoundException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                }
            },
            onFail = { Toast.makeText(this, getString(R.string.toast_settings_failed), Toast.LENGTH_SHORT).show() },
        )
    }

    private fun removeWallpaperImage() {
        lifecycleScope.launch { repository.wallpaperStore.clear() }
    }

    /**
     * Opens the gallery: the system photo picker (images only), then GetContent when no picker
     * handles the request (common on TVs). Shows a message when neither is available.
     */
    private fun chooseWallpaper() {
        try {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            try {
                getImage.launch("image/*")
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, getString(R.string.toast_no_picker), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Opens the system uninstall confirmation for [packageName]. The launcher does not remove the app
     * itself; the PACKAGE_REMOVED receiver refreshes the list after the system finishes.
     */
    private fun uninstallApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No system uninstaller available; nothing to do.
        }
    }

    private fun launchApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
            ?: packageManager.getLeanbackLaunchIntentForPackage(packageName)
            ?: return
        // Every app launch of the launcher goes through here (tile, folder, search, lists, recent panel).
        repository.recordLaunch(packageName)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // App was removed or disabled after the list was loaded; the list refreshes on its own.
        }
    }
}

/**
 * Window bounds of the settings gear, of the last long-pressed tile and of the last app long-pressed in a
 * folder, plus where the screen sits in the window. Plain fields, not state: written during layout or on press, read when a dropdown lays out.
 */
private class DropdownAnchors {
    var gear: Rect? = null
    var tile: Rect? = null
    var folderApp: Rect? = null

    /** The magnifier, source of the search panel. */
    var search: Rect? = null

    /** The setup bell, anchor of the setup dropdown. */
    var setup: Rect? = null

    /** The VPN icon, anchor of the VPN dropdown. */
    var vpn: Rect? = null

    /** Where the open folder or recent apps panel comes from (the tile that opened it), or null when unknown. */
    var panelSource: Rect? = null

    /**
     * The panel an app was launched from. That panel is dropped at once when it closes (no animation over the app
     * start); read and cleared by its closing transition.
     */
    var skipCloseFor: LauncherPanel? = null
    var rootOrigin: Offset = Offset.Zero

    /** [rect] (window coordinates) in the screen's coordinates. */
    fun inRoot(rect: Rect?): Rect? = rect?.translate(-rootOrigin.x, -rootOrigin.y)
}

/**
 * A recompose scope of its own: state read in [content] recomposes only [content], not the caller. Must not be
 * inline, or the reads would belong to the caller again.
 */
@Composable
private fun ReadScope(content: @Composable () -> Unit) {
    content()
}

/** Every app on the home screen, folder members included. */
private fun List<LauncherItem>.allApps(): List<AppItem> = flatMap { item ->
    when (item) {
        is AppEntry -> listOf(item.app)
        is FolderEntry -> item.apps
        is ClockEntry, is WeeklyWeatherEntry, is SystemEntry, is WallpapersEntry, is NetworkEntry,
        is SimpleClockEntry, is CalendarEntry, is RecentAppsEntry, is MoreAppsEntry -> emptyList()
    }
}

/** Long press does nothing in the recent apps panel: there is no app menu there. */
/** Process-level state of the home entrance: null before the first start, then whether it may still play. */
@Volatile
private var entrancePending: Boolean? = null

private val NoAppLongClick: (String, Rect) -> Unit = { _, _ -> }

/** The section that holds the item [key], or null. */
private fun List<LauncherSection>.sectionOf(key: String?): LauncherSection? =
    if (key == null) null else firstOrNull { section -> section.items.any { it.key == key } }

/** The tile of the folder [id], or null. */
private fun List<LauncherItem>.folderEntry(id: String?): FolderEntry? =
    firstOrNull { it is FolderEntry && it.folder.id == id } as? FolderEntry

/** Empty folders have no saved position in the repository, so they cannot be moved. */
private fun LauncherItem.isMovable(): Boolean =
    this !is FolderEntry || apps.isNotEmpty()

/** The last tile that reported focus, held-back reports included. Plain holder, not state: read only in handlers. */
private class TileFocusReport {
    var lastReported: String? = null
}

private class BooleanHolder {
    var value: Boolean = false
}

/** Longest wait for the repository to publish a move step before the next press is handled. */
private const val MOVE_PUBLISH_TIMEOUT_MS = 250L

/** Frames for the grid to compose a published move step, before focus is checked after a drop. */
private const val DROP_SETTLE_FRAMES = 2

/** Keys that press the focused item. Held OK must not act on a panel it just opened. */
private val OK_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER,
    KeyEvent.KEYCODE_BUTTON_A,
)

/** Keys that move focus or press a tile; they restore focus when nothing in the launcher has it. */
private val FOCUS_RECOVERY_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
)

@Composable
private fun LauncherItem.title(): String = when (this) {
    is AppEntry -> app.label
    is FolderEntry -> folderTitle(folder)
    is ClockEntry -> stringResource(R.string.block_clock_weather)
    is WeeklyWeatherEntry -> stringResource(R.string.block_weekly_weather)
    is SystemEntry -> stringResource(R.string.block_system)
    is WallpapersEntry -> stringResource(R.string.block_wallpapers)
    is NetworkEntry -> stringResource(R.string.block_network)
    is SimpleClockEntry -> stringResource(R.string.block_simple_clock)
    is CalendarEntry -> stringResource(R.string.block_calendar)
    is RecentAppsEntry -> stringResource(R.string.block_recent_apps)
    is MoreAppsEntry -> stringResource(R.string.more_apps)
}

/** Whether the Confirm button of the move mode has focus. Plain holder: read only in key handlers. */
private class EditFocus {
    var confirmFocused = false

    /** The tile that had focus when UP went to the button, or null. */
    var returnKey: String? = null

    /** The empty slot that has focus now, or that UP left; null when a tile has it. */
    var slot: SlotTarget? = null
    var returnSlot: SlotTarget? = null
}

/** What the folder panel shows, in one value, so the copy kept while it closes is the one that was open. */
private data class FolderOpen(val entry: FolderEntry, val appOptions: Boolean, val focusApp: String?, val appBounds: Rect?)

/** True once when [panel] was left by launching an app: its closing animation is skipped. Clears the mark. */
private fun takeSkipClose(anchors: DropdownAnchors, panel: LauncherPanel): Boolean {
    val skip = anchors.skipCloseFor == panel
    if (skip) anchors.skipCloseFor = null
    return skip
}
