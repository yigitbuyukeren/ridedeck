package com.ridedeck.app.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import com.ridedeck.app.data.DashCard
import com.ridedeck.app.data.hasFreshFix
import com.ridedeck.app.util.Units
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import android.Manifest
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridedeck.app.DashboardViewModel
import com.ridedeck.app.R
import com.ridedeck.app.data.CallPhase
import com.ridedeck.app.data.SosReason
import com.ridedeck.app.service.OverlayService
import com.ridedeck.app.util.Prefs
import com.ridedeck.app.data.SosPhase
import com.ridedeck.app.util.hasPermission
import com.ridedeck.app.util.openOverlaySettings
import com.ridedeck.app.util.openSettingsAction

@Composable
fun DashboardScreen(vm: DashboardViewModel) {
    val context = LocalContext.current
    val resources = LocalResources.current
    fun callAction(action: () -> Boolean): Boolean {
        val accepted = action()
        if (!accepted) Toast.makeText(context, R.string.call_control_failed, Toast.LENGTH_SHORT).show()
        return accepted
    }
    val lockedNow = { vm.gps.value.inputLocked }
    val startNavigation = rememberRideStart(vm.rideTracking, startTracking = false, isLocked = lockedNow, onStarted = vm::startNavigation)
    val continueNavigation = rememberRideStart(vm.rideTracking, startTracking = false, isLocked = lockedNow, onStarted = vm.nav::continueToFinal)
    val rideState by vm.rideTracking.session.state.collectAsStateWithLifecycle()
    val tripsRequested by vm.openTrips.collectAsStateWithLifecycle()
    LaunchedEffect(rideState.failure) {
        rideState.failure?.let { Toast.makeText(context, resources.getString(it.textId()), Toast.LENGTH_LONG).show() }
    }
    val gps by vm.gps.collectAsStateWithLifecycle()
    val locationState by vm.locationState.collectAsStateWithLifecycle()
    val mapFallback by vm.mapFallback.collectAsStateWithLifecycle()
    val battery by vm.battery.state.collectAsStateWithLifecycle()
    val mediaState by vm.media.state.collectAsStateWithLifecycle()
    val voiceFacts by vm.voiceFacts.collectAsStateWithLifecycle()
    val callState by vm.call.state.collectAsStateWithLifecycle()
    val hangUpSupport by vm.call.hangUpCapability.collectAsStateWithLifecycle()
    val callerName by vm.callerName.collectAsStateWithLifecycle()
    val resume by vm.resumeTick.collectAsStateWithLifecycle()
    val routeOptions by vm.nav.options.collectAsStateWithLifecycle()
    val cfg = com.ridedeck.app.data.VehicleProfile.AUTO.config
    val speedLimitOn by vm.speedLimitEnabled.collectAsStateWithLifecycle()
    val speedLimit by vm.speedLimit.limit.collectAsStateWithLifecycle()
    val roadEvent by vm.roadAhead.event.collectAsStateWithLifecycle()
    val curveVoice by vm.curveVoice.collectAsStateWithLifecycle()
    val recording by vm.trips.recording.collectAsStateWithLifecycle()
    val recordTrips by vm.recordTrips.collectAsStateWithLifecycle()
    var showTrips by remember { mutableStateOf(false) }
    LaunchedEffect(tripsRequested) {
        if (tripsRequested) { showTrips = true; vm.openTrips.value = false }
    }
    val message by vm.messages.collectAsStateWithLifecycle()
    val autoRead by vm.readMessagesAloud.collectAsStateWithLifecycle()
    var dismissedMessageId by remember { mutableLongStateOf(0L) }
    val themeMode by vm.theme.mode.collectAsStateWithLifecycle()
    val isDay by vm.theme.isDay.collectAsStateWithLifecycle()
    var showMap by remember { mutableStateOf(false) }
    var focusMapSearch by remember { mutableStateOf(false) }
    LaunchedEffect(showMap, gps.inputLocked) {
        if (!showMap || gps.inputLocked) focusMapSearch = false
    }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showPhone by remember { mutableStateOf(false) }
    val dashSlots by vm.dashSlots.collectAsStateWithLifecycle()
    val recentsOn by vm.recentsOn.collectAsStateWithLifecycle()
    val recentsWriteFailed by vm.recentsWriteFailed.collectAsStateWithLifecycle()
    LaunchedEffect(recentsWriteFailed) {
        if (recentsWriteFailed) Toast.makeText(context, R.string.recents_write_failure, Toast.LENGTH_LONG).show()
    }
    var hapticsOn by remember { mutableStateOf(Prefs.hapticsEnabled(context)) }
    val recentPlaces by vm.recents.collectAsStateWithLifecycle()
    val voiceSpeechRate by vm.voiceSpeechRate.collectAsStateWithLifecycle()
    val pinnedApps by vm.pinnedApps.collectAsStateWithLifecycle()
    val messageApps by vm.messageApps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshMessageApps() }
    val dialRequest by vm.dialRequest.collectAsStateWithLifecycle()
    val recents by vm.phone.recents.collectAsStateWithLifecycle()
    val contacts by vm.phone.contacts.collectAsStateWithLifecycle()
    val navUi by vm.nav.ui.collectAsStateWithLifecycle()
    val detourUi by vm.detourQuotes.ui.collectAsStateWithLifecycle()
    val places by vm.places.collectAsStateWithLifecycle()
    val thermal by vm.thermal.state.collectAsStateWithLifecycle()
    // A hot phone slows the maps down; the guard lives in ThermalGuard.
    val lowPower = thermal.lowPower
    // "Remove animations" joins the thermal signal: every deck animation reads the same combined value.
    val reduceMotion = lowPower || rememberSystemReduceMotion()
    val thermalOn by vm.thermalEnabled.collectAsStateWithLifecycle()
    var heatDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(thermal.warn) { if (!thermal.warn) heatDismissed = false }
    val sosUi by vm.sos.ui.collectAsStateWithLifecycle()
    val sosContacts by vm.sosContacts.collectAsStateWithLifecycle()
    val sosCrash by vm.sosCrashEnabled.collectAsStateWithLifecycle()
    val sosButton by vm.sosButtonEnabled.collectAsStateWithLifecycle()
    val weather by vm.weather.snapshot.collectAsStateWithLifecycle()
    val weatherOn by vm.weatherEnabled.collectAsStateWithLifecycle()
    val rainVoice by vm.rainVoice.collectAsStateWithLifecycle()
    var rainDismissed by remember { mutableStateOf(false) }
    var iceDismissed by remember { mutableStateOf(false) }
    val raining = weather?.rainInMin != null
    val icy = weather?.iceRisk == true
    LaunchedEffect(raining) { if (!raining) rainDismissed = false }
    LaunchedEffect(icy) { if (!icy) iceDismissed = false }
    // Settings no longer open by themselves; first launch shows the short permission page instead.
    var showSettings by remember { mutableStateOf(false) }
    var readinessUi by remember { mutableStateOf(ReadinessUiState()) }
    var showPermIntro by rememberSaveable { mutableStateOf(!context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) }
    LaunchedEffect(dialRequest) {
        if (dialRequest != null) { showPhone = true; showMap = false; showNowPlaying = false; showSettings = false; showTrips = false }
    }
    var overlayEnabled by remember { mutableStateOf(Prefs.overlayEnabled(context)) }

    var pendingDial by remember { mutableStateOf<Pair<String, String?>?>(null) }
    val dialerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onResume()
        pendingDial?.let { (number, name) -> vm.dial(number, name) }
        pendingDial = null
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.onResume()
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }
    // Android stops showing the rationale after "don't ask again"; from then on the only useful action
    // is the app's own system page. The decision is pure so it can be tested without a device dialog.
    var locationAsked by remember { mutableStateOf(false) }
    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    val coarseLocationOnly = !locationGranted(context) && context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    val locationAction = context.permissionDecision(
        key = "location",
        permission = Manifest.permission.ACCESS_FINE_LOCATION,
        granted = locationGranted(context),
        settingsOnly = coarseLocationOnly,
    )
    // Read the live lock at dispatch too: a previous screen can still receive a tap during its exit animation.
    fun setupWhileParked(action: () -> Unit) {
        if (lockedNow()) Toast.makeText(context, R.string.panel_park_setup, Toast.LENGTH_SHORT).show()
        else action()
    }
    val resumeMusic: () -> Unit = {
        val started = vm.media.resumeLast { !vm.gps.value.inputLocked }
        if (!started && !vm.media.state.value.hasSession) {
            val reason = if (lockedNow()) R.string.panel_park_setup else R.string.idle_music_unavailable
            Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
        }
    }
    val requestMedia: () -> Unit = {
        setupWhileParked {
            runCatching { context.openSettingsAction(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                .onFailure { Toast.makeText(context, R.string.readiness_settings_unavailable, Toast.LENGTH_SHORT).show() }
        }
    }
    val requestLocation: () -> Unit = {
        setupWhileParked { when (locationAction) {
            PermissionRequestAction.OPEN_APP_SETTINGS -> openAppSettings()
            PermissionRequestAction.REQUEST -> {
                markPermissionAsked(context, "location")
                locationAsked = true
                permissionLauncher.launch(locationPermissions())
            }
            PermissionRequestAction.NONE -> Unit
        } }
    }
    val phonebookLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.phone.refresh()
        vm.onResume()
    }
    // Recents change whenever a call ends, and the permissions may have been granted while away.
    LaunchedEffect(showPhone, resume, callState.phase) { if (showPhone && callState.phase == CallPhase.IDLE) vm.phone.refresh() }

    // Re-evaluated whenever the activity resumes (e.g. coming back from a system settings page).
    val settingItems = remember(resume, resources) {
        val phoneAction = context.permissionDecision(
            key = "phone", permission = Manifest.permission.READ_PHONE_STATE, granted = phoneGranted(context),
        )
        val smsAction = context.permissionDecision(
            key = "sms", permission = Manifest.permission.SEND_SMS, granted = context.hasPermission(Manifest.permission.SEND_SMS),
        )
        fun actionLabel(action: PermissionRequestAction, allow: Int) =
            resources.getString(if (action == PermissionRequestAction.OPEN_APP_SETTINGS) R.string.action_open_settings else allow)
        listOf(
            SettingItem(
                resources.getString(R.string.perm_location),
                // Approximate location alone cannot drive a speedometer: say so instead of showing a plain "Allow".
                resources.getString(
                    when {
                        locationGranted(context) -> R.string.perm_location_desc
                        coarseLocationOnly -> R.string.perm_location_precise
                        locationAction == PermissionRequestAction.OPEN_APP_SETTINGS -> R.string.perm_location_denied
                        else -> R.string.perm_location_desc
                    }
                ),
                locationGranted(context), actionLabel(locationAction, R.string.action_allow), required = true,
            ) {
                requestLocation()
            },
            SettingItem(resources.getString(R.string.perm_phone), resources.getString(R.string.perm_phone_desc), phoneGranted(context), actionLabel(phoneAction, R.string.action_allow)) {
                if (phoneAction == PermissionRequestAction.OPEN_APP_SETTINGS) {
                    openAppSettings()
                } else {
                    markPermissionAsked(context, "phone")
                    permissionLauncher.launch(phonePermissions())
                }
            },
            SettingItem(resources.getString(R.string.perm_dialer), resources.getString(R.string.perm_dialer_desc), isDefaultDialer(context), resources.getString(R.string.action_set)) {
                dialerLauncher.launch(defaultDialerIntent(context))
            },
            SettingItem(resources.getString(R.string.perm_notif), resources.getString(R.string.perm_notif_desc),
                notificationAccessGranted(context), resources.getString(R.string.action_open), onClick = requestMedia),
            SettingItem(resources.getString(R.string.perm_overlay), resources.getString(R.string.perm_overlay_desc), overlayGranted(context), resources.getString(R.string.action_open)) { context.openOverlaySettings() },
            SettingItem(resources.getString(R.string.perm_battery), resources.getString(R.string.perm_battery_desc), ignoresBatteryOptimization(context), resources.getString(R.string.action_open)) {
                context.openSettingsAction(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            },
            SettingItem(resources.getString(R.string.perm_sms), resources.getString(R.string.perm_sms_desc), context.hasPermission(Manifest.permission.SEND_SMS), actionLabel(smsAction, R.string.action_allow)) {
                if (smsAction == PermissionRequestAction.OPEN_APP_SETTINGS) {
                    openAppSettings()
                } else {
                    markPermissionAsked(context, "sms")
                    smsLauncher.launch(Manifest.permission.SEND_SMS)
                }
            },
        ).map { item -> item.copy(onClick = { setupWhileParked(item.onClick) }) }
    }

    // First launch asks for the location used by the speedometer and navigation. Phone, music
    // and SOS ask for their own permissions where they are switched on. If Android only allows
    // approximate location or the user denied it, the action goes straight to the app's system page.
    val introRow = remember(resume, locationAsked, locationAction, resources) {
        val fine = locationGranted(context)
        val needsSettings = locationAction == PermissionRequestAction.OPEN_APP_SETTINGS
        PermissionRow(
            title = resources.getString(R.string.perm_location),
            description = resources.getString(
                when {
                    fine -> R.string.perm_location_desc
                    coarseLocationOnly -> R.string.perm_location_precise
                    needsSettings -> R.string.perm_location_denied
                    else -> R.string.perm_intro_location_why
                }
            ),
            granted = fine,
            actionLabel = resources.getString(if (needsSettings) R.string.action_open_settings else R.string.action_allow),
            onAction = requestLocation,
        )
    }

    // Settings are a place to read and tap: locked while driving (with a live fix), as the keypad and the map search are.
    val settingsLocked = gps.inputLocked
    val needsMediaSetup = !mediaState.hasAccess
    LaunchedEffect(settingsLocked, needsMediaSetup) {
        if (settingsLocked) {
            if (needsMediaSetup) showNowPlaying = false
            showPermIntro = false
        }
    }
    val tellSettingsLocked = { android.widget.Toast.makeText(context, R.string.settings_locked, android.widget.Toast.LENGTH_SHORT).show() }
    LaunchedEffect(settingsLocked) {
        if (settingsLocked && (showSettings || readinessUi.open)) {
            showSettings = false
            readinessUi = readinessUi.afterMotion(true)
            tellSettingsLocked()
        }
    }

    BackHandler(enabled = showMap || showNowPlaying || showPhone || showTrips) {
        showTrips = false
        showPhone = false
        showMap = false
        showNowPlaying = false
    }

    // Back closes the settings page; it must not drop out of the app. The first-launch permission page
    // and an SOS countdown cannot be cancelled by accident (only their own buttons do that).
    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = showPermIntro) { showPermIntro = false }
    BackHandler(enabled = readinessUi.open) { readinessUi = readinessUi.dismiss() }
    BackHandler(enabled = sosUi.phase != SosPhase.IDLE) { if (sosUi.phase != SosPhase.COUNTDOWN) vm.sos.dismiss() }

    Surface(color = Color.Transparent, modifier = Modifier.fillMaxSize().background(LocalDeckPalette.current.wallpaper)) {
        CompositionLocalProvider(
            LocalReduceMotion provides reduceMotion,
            LocalSosActive provides (sosUi.phase != SosPhase.IDLE),
        ) {
        Box(modifier = Modifier.fillMaxSize()) {
        val risePx = with(LocalDensity.current) { 32.dp.roundToPx() }
        val overlayEnter = DeckMotion.overlayEnter(reduceMotion, risePx)
        val overlayExit = DeckMotion.overlayExit(reduceMotion, risePx)
        // Symmetric side padding: the camera cutout's side changes when the phone is turned the
        // other way round, and a one-sided inset would slide the whole dashboard sideways.
        Box(modifier = Modifier.fillMaxSize().symmetricSafePadding()) {
            val dock: @Composable () -> Unit = {
                Dock(
                    battery = battery,
                    driving = settingsLocked,
                    extra = {
                        if (com.ridedeck.app.BuildConfig.DEBUG && !rideState.running && !navUi.navigating &&
                            !navUi.loading && navUi.finalDestination == null && callState.phase == CallPhase.IDLE &&
                            sosUi.phase == SosPhase.IDLE && !showSettings && !showTrips && !showPermIntro &&
                            !readinessUi.open && !showPhone && !showNowPlaying
                        ) SimulationTile(navUi, isDay, lowPower)
                    },
                    onNavigation = { showMap = !showMap; showNowPlaying = false; showPhone = false; showSettings = false },
                    onMusic = {
                        if (needsMediaSetup && vm.gps.value.inputLocked) {
                            Toast.makeText(context, R.string.panel_park_setup, Toast.LENGTH_SHORT).show()
                        } else {
                            showNowPlaying = !showNowPlaying
                            showMap = false
                            showPhone = false
                            showSettings = false
                        }
                    },
                    onPhone = { vm.dialRequest.value = null; showPhone = !showPhone; showMap = false; showNowPlaying = false; showSettings = false },
                    onSettings = {
                        if (settingsLocked) tellSettingsLocked()
                        else { showSettings = true; showMap = false; showNowPlaying = false; showPhone = false }
                    },
                    active = when { showMap -> DockTab.NAV; showNowPlaying -> DockTab.MUSIC; showPhone -> DockTab.PHONE; showSettings -> DockTab.SETTINGS; else -> DockTab.NONE },
                )
            }
            val content: @Composable (Modifier) -> Unit = { outer ->
                val screen = when { showPhone -> DeckScreen.PHONE; showNowPlaying -> DeckScreen.MUSIC; showMap -> DeckScreen.MAP; else -> DeckScreen.HOME }
                AnimatedContent(
                    targetState = screen, modifier = outer, label = "screen",
                    transitionSpec = { DeckMotion.screen(initialState, targetState, reduceMotion) },
                ) { target ->
                val m = Modifier.fillMaxSize()
                if (target == DeckScreen.PHONE) {
                    PhoneScreen(
                        recents = recents,
                        contacts = contacts,
                        hasAccess = phonebookGranted(context),
                        keypadLocked = gps.inputLocked,
                        initialNumber = dialRequest,
                        onGrantAccess = { setupWhileParked { phonebookLauncher.launch(phonebookPermissions()) } },
                        onOpenSettings = { setupWhileParked(openAppSettings) },
                        dialerHint = !isDefaultDialer(context),
                        onSetDialer = { setupWhileParked { dialerLauncher.launch(defaultDialerIntent(context)) } },
                        // Once, offer to make RideDeck the phone app; otherwise the phone's own call screen fights with ours.
                        onDial = { number, name ->
                            if (!vm.gps.value.inputLocked && !isDefaultDialer(context) && !Prefs.dialerPrompted(context)) {
                                Prefs.setDialerPrompted(context)
                                pendingDial = number to name
                                dialerLauncher.launch(defaultDialerIntent(context))
                            } else vm.dial(number, name)
                        },
                        modifier = m,
                    )
                } else if (target == DeckScreen.MUSIC) {
                    NowPlayingScreen(
                        state = mediaState,
                        media = vm.media,
                        onGrantAccess = requestMedia,
                        onResumeLast = resumeMusic,
                        onSelectSource = { source -> setupWhileParked { vm.media.chooseSource(source) } },
                        onOpenSource = { source -> setupWhileParked {
                            if (!vm.media.openSource(source)) {
                                Toast.makeText(context, R.string.idle_music_unavailable, Toast.LENGTH_SHORT).show()
                            }
                        } },
                        navUi = navUi,
                        inputLocked = gps.inputLocked,
                        modifier = m,
                    )
                } else if (target == DeckScreen.MAP) {
                    val consumeSearch: (() -> Boolean)? = if (showMap && focusMapSearch) {
                        {
                            val open = focusMapSearch && showMap && !vm.gps.value.inputLocked
                            focusMapSearch = false
                            open
                        }
                    } else null
                    CompositionLocalProvider(LocalPanelSearch provides consumeSearch) {
                        MapScreen(
                            onStartNavigation = startNavigation,
                            onContinueNavigation = continueNavigation,
                            nav = vm.nav,
                            history = vm.trips.takeIf { recordTrips },
                            locationState = vm.locationState,
                            mapFallback = mapFallback,
                            speedKmh = gps.speedKmh,
                            inputLocked = gps.inputLocked,
                            speedShown = gps.displayKmh,
                            speedLimit = speedLimit,
                            roadEvent = roadEvent,
                            isDay = isDay,
                            lowPower = lowPower,
                            places = places,
                            onSavePlace = vm::savePlace,
                            onRemovePlace = vm::removePlace,
                            onClose = { showMap = false },
                            modifier = m,
                            recents = recentPlaces,
                            onClearRecents = vm::clearRecents,
                            onUndoClearRecents = vm::undoClearRecents,
                            onGrantLocation = requestLocation,
                            // Explicit cached-trip retry; no auto route/start. Null would keep the notice text-only.
                            onRetryCachedNetwork = { vm.retryCachedRouteRestore() },
                            detourUi = detourUi,
                            onCalculateDetour = { vm.requestDetourQuote(it) },
                            onCloseDetour = { vm.detourQuotes.close() },
                        )
                    }
                } else Column(modifier = m) {
                    val speedCard: @Composable (Modifier) -> Unit = { mod ->
                        val liveTrip by vm.trips.liveTrip.collectAsStateWithLifecycle()
                        SpeedCard(
                            gps, speedLimit, locationGranted = locationGranted(context) || coarseLocationOnly,
                            mapFallback = mapFallback,
                            onGrantLocation = requestLocation, maxKmh = cfg.gaugeMaxKmh,
                            speedProvider = vm::displaySpeedKmh, lowPower = lowPower,
                            onSos = if (sosButton) ({ vm.sos.trigger(SosReason.MANUAL) }) else null,
                            modifier = mod, onClick = { showTrips = true },
                            tracking = rideState.running, recording = recording, recordTrips = recordTrips,
                            permissionLabel = introRow.actionLabel,
                            liveTrip = liveTrip.takeIf { recording && recordTrips },
                        )
                    }
                    val navCard: @Composable (Modifier) -> Unit = { mod ->
                        NavCard(
                            navUi, places, weather.takeIf { weatherOn },
                            me = locationState, isDay = isDay, lowPower = lowPower, mapFallback = mapFallback,
                            onOpenMap = { showMap = true },
                            onSearch = { setupWhileParked {
                                focusMapSearch = true
                                showMap = true
                            } },
                            onGoTo = { place -> setupWhileParked {
                                if (!vm.nav.ui.value.navigating) vm.nav.selectPlace(place)
                                showMap = true
                            } },
                            roadEvent = roadEvent,
                            driving = settingsLocked,
                            onEndRoute = vm.nav::stopNavigation,
                            modifier = mod)
                    }
                    val mediaCard: @Composable (Modifier) -> Unit = { mod ->
                        if (needsMediaSetup) {
                            MusicSetupCard(mod, onClick = requestMedia)
                        } else if (navUi.navigating && mediaState.hasSession) {
                            PlaybackStrip(mediaState, vm.media, { showNowPlaying = true }, mod)
                        } else {
                            MediaCard(
                                state = mediaState,
                                media = vm.media,
                                onGrantAccess = requestMedia,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onResumeLast = resumeMusic,
                                inputLocked = settingsLocked,
                                modifier = mod,
                            )
                        }
                    }
                    val appsCard: @Composable (Modifier) -> Unit = { mod ->
                        AppsCard(
                            pinnedApps,
                            onSettings = {
                                if (settingsLocked) tellSettingsLocked()
                                else { showSettings = true; showMap = false; showNowPlaying = false; showPhone = false }
                            },
                            modifier = mod,
                        )
                    }
                    // The speed card is fixed; the other slots follow the stored layout.
                    val slotCard: @Composable (DashCard, Modifier) -> Unit = { card, mod ->
                        when (card) {
                            DashCard.NAV -> navCard(mod)
                            DashCard.MEDIA -> mediaCard(mod)
                            DashCard.APPS -> appsCard(mod)
                            DashCard.NONE -> {}
                        }
                    }
                    val slots = dashboardCards(dashSlots, settingsLocked, navUi.navigating,
                        mediaState.hasAccess, mediaState.hasSession)
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        speedCard(Modifier.weight(1f).fillMaxSize())
                        if (slots.isNotEmpty()) {
                            Column(
                                modifier = Modifier.weight(if (navUi.navigating) 1.45f else 1.15f).fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                slots.forEach { card ->
                                    val compact = card == DashCard.MEDIA && slots.size > 1 &&
                                        navUi.navigating && mediaState.hasSession
                                    slotCard(card, if (compact) Modifier.fillMaxWidth().height(84.dp)
                                        else Modifier.weight(1f).fillMaxSize())
                                }
                            }
                        }
                    }
                }
                }
            }
            val shownMessage = message?.takeIf { it.id != dismissedMessageId && callState.phase == CallPhase.IDLE }
            // Neither full map nor dashboard guidance should lose its next turn behind a banner.
            val mapVisible = showMap || (navUi.navigating && !showPhone && !showNowPlaying)
            val alert: (@Composable (Modifier) -> Unit)? = if (!showSettings && !mapVisible && !showPhone && callState.phase == CallPhase.IDLE && shownMessage == null) {
                val w = weather
                val rainIn = w?.rainInMin
                when {
                    thermal.warn && !heatDismissed -> { m ->
                        AlertStrip(
                            text = stringResource(R.string.thermal_banner),
                            accent = DeckColors.Red,
                            onDismiss = { heatDismissed = true },
                            modifier = m,
                        )
                    }
                    weatherOn && w != null && rainIn != null && !rainDismissed -> { m ->
                        AlertStrip(
                            text = if (rainIn > 0) stringResource(R.string.rain_banner_fmt, rainIn) else stringResource(R.string.rain_banner_now),
                            accent = DeckColors.Blue,
                            onDismiss = { rainDismissed = true },
                            modifier = m,
                        )
                    }
                    weatherOn && w != null && w.iceRisk && !iceDismissed -> { m ->
                        AlertStrip(
                            text = stringResource(R.string.ice_banner_fmt, w.tempC),
                            accent = DeckColors.Cyan,
                            onDismiss = { iceDismissed = true },
                            modifier = m,
                        )
                    }
                    else -> null
                }
            } else null

            Row(modifier = Modifier.fillMaxSize().padding(end = 16.dp, top = 8.dp, bottom = 12.dp)) {
                dock()
                content(Modifier.weight(1f).fillMaxSize())
            }
            alert?.invoke(Modifier.align(Alignment.TopCenter).padding(top = 12.dp))

            // While guidance is on screen the banner would sit on the manoeuvre card. The message stays
            // queued and voice read-aloud is unaffected; the open map must keep the turn visible.
            if (shownMessage != null && messageBannerVisible(showSettings, mapVisible, navUi.navigating)) {
                MessageBanner(
                    message = shownMessage,
                    onRead = { vm.speakMessage(shownMessage) },
                    onDismiss = { dismissedMessageId = shownMessage.id },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                )
            }

        }

        // Settings and trips cover the whole screen, cutout strip included; they pad their own content.
            AnimatedVisibility(visible = showSettings, enter = overlayEnter, exit = overlayExit) {
                val messageToggles = messageApps.map { row ->
                    ToggleItem(
                        stringResource(R.string.msg_app_title_fmt, row.label), "",
                        !row.muted,
                    ) { on -> vm.setMessageAppMuted(row.pkg, !on) }
                }
                val systemRows = mutableListOf<@Composable () -> Unit>()
                settingItems.forEach { item -> systemRows.add { SettingRow(item) } }
                systemRows.add {
                    ToggleRow(
                        ToggleItem(stringResource(R.string.thermal_title), stringResource(R.string.thermal_desc), thermalOn, onChange = vm::setThermalEnabled),
                    )
                }
                systemRows.add {
                    ToggleRow(
                        ToggleItem(stringResource(R.string.overlay_title), stringResource(R.string.overlay_desc), overlayEnabled) { enabled ->
                            overlayEnabled = toggleOverlay(context, enabled)
                        },
                    )
                }
                val pages = listOf(
                    SettingsPage(
                        SettingsCategory.GENERAL,
                        listOf(
                            {
                                ReadinessEntryRow(onOpen = {
                                    if (settingsLocked) tellSettingsLocked() else readinessUi = readinessUi.requestOpen(settingsLocked)
                                })
                            },
                            {
                                ParkingCard(
                                    location = locationState,
                                    routeInProgress = navUi.navigating || navUi.finalDestination != null,
                                    isLocked = lockedNow,
                                    onRoute = { place -> setupWhileParked {
                                        if (!vm.nav.ui.value.navigating && vm.nav.ui.value.finalDestination == null) {
                                            vm.nav.selectPlace(place, addToRecents = false)
                                            showSettings = false
                                            showMap = true
                                        }
                                    } },
                                )
                            },
                            {
                                ChoiceRow(
                                    stringResource(R.string.units_title), stringResource(R.string.units_desc),
                                    listOf(
                                        stringResource(R.string.units_metric) to !Units.miles,
                                        stringResource(R.string.units_miles) to Units.miles,
                                    ),
                                ) { Units.set(context, it == 1) }
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.recents_title), stringResource(R.string.recents_desc), recentsOn) {
                                        vm.setRecentsOn(it)
                                    },
                                )
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.record_trips_title), stringResource(R.string.record_trips_desc), recordTrips, onChange = vm::setRecordTrips),
                                )
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.haptics_title), stringResource(R.string.haptics_desc), hapticsOn) { on ->
                                        hapticsOn = on; Prefs.setHapticsEnabled(context, on)
                                    },
                                )
                            },
                        ),
                    ),
                    SettingsPage(
                        SettingsCategory.APPEARANCE,
                        listOf(
                            { ThemeRow(themeMode, vm.theme::setMode) },
                        ),
                    ),
                    SettingsPage(
                        SettingsCategory.MAP,
                        listOf(
                            { MarkerRow() },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.speed_limit_title), stringResource(R.string.speed_limit_desc), speedLimitOn, onChange = vm::setSpeedLimitEnabled),
                                )
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.curve_voice_title), stringResource(R.string.curve_voice_desc), curveVoice, onChange = vm::setCurveVoice),
                                )
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.weather_title), stringResource(R.string.weather_desc), weatherOn, onChange = vm::setWeatherEnabled),
                                )
                            },
                            {
                                OfflineMapsCard(
                                    locationState.takeIf { it.hasFreshFix(System.currentTimeMillis()) }
                                        ?.let { com.ridedeck.app.data.GeoPoint(it.lat, it.lon) },
                                )
                            },
                        ),
                    ),
                    SettingsPage(
                        SettingsCategory.SOUND,
                        listOf(
                            {
                                VoiceControlsRow(voiceSpeechRate, vm::setVoiceSpeechRate)
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.msg_auto_title), stringResource(R.string.msg_auto_desc), autoRead, onChange = vm::setReadMessagesAloud),
                                )
                            },
                            {
                                ToggleGroupRow(
                                    stringResource(R.string.settings_group_messages),
                                    stringResource(R.string.settings_group_messages_desc),
                                    messageToggles,
                                )
                            },
                            {
                                ToggleRow(
                                    ToggleItem(stringResource(R.string.rain_voice_title), stringResource(R.string.rain_voice_desc), rainVoice, onChange = vm::setRainVoice),
                                )
                            },
                        ),
                    ),
                    SettingsPage(
                        SettingsCategory.SAFETY,
                        listOf(
                            {
                                SosSettingsCard(
                                    contacts = sosContacts,
                                    onAdd = vm::addSosContact,
                                    onRemove = vm::removeSosContact,
                                    crashEnabled = sosCrash,
                                    onCrashEnabled = vm::setSosCrashEnabled,
                                    buttonEnabled = sosButton,
                                    onButtonEnabled = vm::setSosButtonEnabled,
                                    onTest = { vm.sos.trigger(SosReason.TEST) },
                                )
                            },
                        ),
                    ),
                    SettingsPage(SettingsCategory.SYSTEM, systemRows),
                )
                SettingsScreen(
                    pages = pages,
                    onClose = { showSettings = false },
                    initialCategory = if (settingItems.any { it.required && !it.granted }) SettingsCategory.SYSTEM else SettingsCategory.GENERAL,
                )
            }

            AnimatedVisibility(visible = showTrips, enter = overlayEnter, exit = overlayExit) {
                TripsScreen(trips = vm.trips, tracking = vm.rideTracking,
                    inputLocked = settingsLocked, isLocked = lockedNow, onClose = { showTrips = false },
                    onSos = if (sosButton) ({ vm.sos.trigger(SosReason.MANUAL) }) else null)
            }


        // The call screen paints edge to edge (it pads its own content); inside the padded box it left a bare strip at the cutout.
        if (callState.phase != CallPhase.IDLE) {
            CallScreen(
                callState, callerName, gps.displayKmh, navUi,
                onAnswer = { callAction(vm.call::answer) }, onHangUp = { callAction(vm.call::hangUp) },
                onMute = { callAction(vm.call::toggleMute) }, onRoute = { route -> callAction { vm.call.setRoute(route) } },
                onVolumeUp = vm.call::volumeUp, onVolumeDown = vm.call::volumeDown, onDigit = { digit -> callAction { vm.call.sendDigit(digit) } },
                hangUpSupport = hangUpSupport,
            )
        }

        // The first-launch permission page sits above everything but the SOS countdown.
        if (showPermIntro) {
            PermissionIntro(
                introRow,
                onClose = { showPermIntro = false },
                onOpenReadiness = {
                    if (settingsLocked) tellSettingsLocked() else readinessUi = readinessUi.requestOpen(settingsLocked)
                },
            )
        }

        // Informational only: this never opens by itself and never blocks starting a ride or SOS.
        if (readinessUi.open) {
            ReadinessPanel(
                locationState = locationState,
                mediaState = mediaState,
                ttsFacts = voiceFacts,
                sosContacts = sosContacts,
                refreshKey = resume,
                onClose = { readinessUi = readinessUi.dismiss() },
                onAction = { action ->
                    if (!readinessUi.allowsSettingsAction(lockedNow())) {
                        tellSettingsLocked()
                    } else if (!openReadinessAction(context, action)) {
                        android.widget.Toast.makeText(context, R.string.readiness_settings_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        // Last, so nothing can cover an SOS countdown.
        SosScreen(sosUi, sosContacts.map { it.name }, onCancel = vm.sos::cancel, onDismiss = vm.sos::dismiss)
        }
        }
    }
}


/**
 * The banner is a dashboard affordance. On the map it would cover the manoeuvre card during active
 * guidance, so that one combination suppresses it; read-aloud is a separate, still-running path.
 */
internal fun messageBannerVisible(showSettings: Boolean, showMap: Boolean, navigating: Boolean): Boolean =
    !showSettings && !(showMap && navigating)

/** What a runtime-permission row should do next. Pure so the branch is testable without a device dialog. */
internal enum class PermissionRequestAction { NONE, REQUEST, OPEN_APP_SETTINGS }

internal object PermissionRequestPolicy {
    /**
     * Android reports no rationale both before the first ask and after "don't ask again". Only a
     * recorded earlier ask turns the second case into the app's system page; asking again would be a
     * silent no-op there. [settingsOnly] covers states the dialog cannot fix (e.g. approximate-only
     * location, where the driver needs the "Precise location" switch in Settings).
     */
    fun decide(
        granted: Boolean,
        showRationale: Boolean,
        askedBefore: Boolean,
        settingsOnly: Boolean = false,
    ): PermissionRequestAction = when {
        granted -> PermissionRequestAction.NONE
        settingsOnly -> PermissionRequestAction.OPEN_APP_SETTINGS
        askedBefore && !showRationale -> PermissionRequestAction.OPEN_APP_SETTINGS
        else -> PermissionRequestAction.REQUEST
    }
}

private const val PERMISSION_UI_PREFS = "permission_ui"

private fun permissionAskedBefore(context: Context, key: String): Boolean =
    context.getSharedPreferences(PERMISSION_UI_PREFS, Context.MODE_PRIVATE).getBoolean(key, false)

private fun markPermissionAsked(context: Context, key: String) {
    context.getSharedPreferences(PERMISSION_UI_PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, true).apply()
}

/** The host activity behind the Compose context, needed for the rationale query. */
private fun Context.findActivity(): Activity? {
    var candidate: Context? = this
    while (candidate is ContextWrapper) {
        if (candidate is Activity) return candidate
        candidate = candidate.baseContext
    }
    return null
}

private fun Context.permissionDecision(
    key: String,
    permission: String,
    granted: Boolean,
    settingsOnly: Boolean = false,
): PermissionRequestAction = PermissionRequestPolicy.decide(
    granted = granted,
    showRationale = findActivity()?.shouldShowRequestPermissionRationale(permission) == true,
    askedBefore = permissionAskedBefore(this, key),
    settingsOnly = settingsOnly,
)

private fun toggleOverlay(context: Context, enabled: Boolean): Boolean {
    if (enabled && !overlayGranted(context)) {
        context.openOverlaySettings()
        return false
    }
    val active = enabled && OverlayService.start(context)
    if (!enabled) OverlayService.stop(context)
    Prefs.setOverlayEnabled(context, active)
    return active
}
