package com.ridedeck.app

import com.ridedeck.app.data.WeatherRepository
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.DialOutcome
import com.ridedeck.app.data.VehicleProfile
import com.ridedeck.app.data.ThermalGuard
import com.ridedeck.app.data.WeatherAlert
import com.ridedeck.app.data.WeatherController
import com.ridedeck.app.data.PlaceKind
import com.ridedeck.app.data.SavedPlace
import com.ridedeck.app.data.DashCard
import com.ridedeck.app.data.DashLayout
import com.ridedeck.app.data.PinnedApps
import com.ridedeck.app.data.SavedPlaces
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.ridedeck.app.data.RoadAheadController
import com.ridedeck.app.data.SpeedLimitController
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ridedeck.app.data.BatteryRepository
import com.ridedeck.app.data.CallPhase
import com.ridedeck.app.data.DetourQuoteController
import com.ridedeck.app.data.DetourQuoteSnapshot
import com.ridedeck.app.data.DetourRouteContextKey
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.RouteQuoteRouting
import com.ridedeck.app.data.RouteRepository
import com.ridedeck.app.data.bindDetourQuoteSignals
import com.ridedeck.app.data.routeRequestBodyBuilder
import com.ridedeck.app.data.hasFreshFix
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.PhoneRepository
import com.ridedeck.app.data.ThemeController
import com.ridedeck.app.service.CallBridge
import com.ridedeck.app.service.OverlayService
import com.ridedeck.app.service.IncomingMessage
import com.ridedeck.app.service.MessageBridge
import com.ridedeck.app.util.Prefs
import com.ridedeck.app.util.UnitMath
import com.ridedeck.app.util.Units
import com.ridedeck.app.util.simplifyMessage
import kotlinx.coroutines.flow.Flow
import com.ridedeck.app.data.NavUi
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class GpsUi(
    val speedKmh: Int = 0,
    val hasFix: Boolean = false,
    val accuracyM: Int? = null,
    /** For the hidden GPS debug line: age of the last fix, gap since the one before, and the chip's speed error. */
    val fixAgeMs: Int? = null,
    val fixIntervalMs: Int? = null,
    val speedAccuracyMps: Float? = null,
    /** The speed every readout shows: the filtered speed rounded to km/h, null while unknown (same source as the dial). `speedKmh` stays the raw fix. */
    val displayKmh: Int? = null,
    /** Driving, stopped or unknown, with hysteresis; every "while driving" lock reads [inputLocked], never a raw speed. */
    val motion: com.ridedeck.app.data.Motion = com.ridedeck.app.data.Motion.UNKNOWN,
    val inputLocked: Boolean = false,
)

internal data class SpeedLimitSpeech(val value: Int, val unitRes: Int)

/** The limit in the driver's unit, plus the matching unit label resource (km/h or mph). */
internal fun speedLimitSpeech(limitKmh: Int, miles: Boolean): SpeedLimitSpeech =
    SpeedLimitSpeech(UnitMath.speed(limitKmh, miles), if (miles) R.string.speed_unit_mph else R.string.speed_unit)

/**
 * Pure announcement gate. Weather, thermal and message speech belong to the visible screen: with the
 * app in the background Android may still hold the process, and talking to an empty room is noise.
 * Speed-limit guidance is the one exception while navigation itself is running.
 */
internal object VoiceGate {
    fun maySpeak(onScreen: Boolean, callIdle: Boolean, featureEnabled: Boolean = true): Boolean =
        onScreen && callIdle && featureEnabled

    fun maySpeakSpeedLimit(navigating: Boolean, callIdle: Boolean): Boolean = navigating && callIdle
}

class DashboardViewModel(app: Application) : AndroidViewModel(app) {
    val rideTracking = (app as RideDeckApplication).rideTracking
    private val location = rideTracking.location
    val openTrips = MutableStateFlow(false)

    /** True between onResume and onPause: background speech is never allowed for messages/weather/heat. */
    @Volatile private var onScreen = false

    /** The speed the gauge draws, in km/h, smoothed from the latest measurements; null while the speed is unknown. */
    fun displaySpeedKmh(): Double? = location.displayKmh()
    val battery = BatteryRepository(app)
    private val navigation = (app as RideDeckApplication).rideNavigation
    val media = navigation.media
    val call = navigation.call
    val theme = ThemeController(app)

    val messages: StateFlow<IncomingMessage?> = MessageBridge.latest
    val readMessagesAloud = MutableStateFlow(Prefs.readMessagesAloud(app))
    val voiceTtsNames = navigation.voiceTtsNames
    val selectedTtsVoice = navigation.selectedTtsVoice
    val voiceFacts = navigation.voice.runtimeFacts
    private val announcer = navigation.voice

    fun setTtsVoice(name: String?) {
        if (announcer.selectVoice(name)) {
            Prefs.setVoiceTtsName(getApplication(), name)
            selectedTtsVoice.value = name
        }
    }

    val callerName: StateFlow<String?> = CallBridge.callerName
    val phone = PhoneRepository(app, viewModelScope)

    /** Dials from RideDeck: the call screen comes up at once, with the name when we have one. */
    fun dial(number: String, name: String?): DialOutcome {
        if (PhoneMath.dialable(number).isEmpty()) return DialOutcome.FAILED
        val result = phone.dial(number)
        if (result == DialOutcome.REQUESTED) {
            CallBridge.callerName.value = name ?: number
            call.markDialing()
        }
        return result
    }

    val locationState: StateFlow<LocationState> = location.state
    val mapFallback = location.mapFallback

    private val profileNow: VehicleProfile get() = VehicleProfile.AUTO

    val nav = navigation.nav

    /** Chat apps seen in notifications, each with whether the driver silenced it. */
    data class MessageAppRow(val pkg: String, val label: String, val muted: Boolean)

    val messageApps = MutableStateFlow(emptyList<MessageAppRow>())
    private var messageAppsJob: Job? = null

    private fun readMessageApps(): List<MessageAppRow> {
        val pm = getApplication<Application>().packageManager
        val muted = PinnedApps.fromJson(Prefs.messageAppsMuted(getApplication<Application>()))
        return PinnedApps.fromJson(Prefs.messageAppsSeen(getApplication<Application>())).map { pkg ->
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            MessageAppRow(pkg, label, pkg in muted)
        }.sortedBy { it.label.lowercase() }
    }

    /** Package-manager lookups are IPC: read them off the main thread and publish the rows when done. */
    fun refreshMessageApps() {
        messageAppsJob?.cancel()
        messageAppsJob = viewModelScope.launch(Dispatchers.IO) {
            val rows = readMessageApps()
            messageApps.value = rows
        }
    }

    init {
        refreshMessageApps()
    }

    fun setMessageAppMuted(pkg: String, muted: Boolean) {
        val now = PinnedApps.fromJson(Prefs.messageAppsMuted(getApplication<Application>()))
        Prefs.setMessageAppsMuted(getApplication<Application>(), PinnedApps.toJson(if (muted) PinnedApps.add(now, pkg) else PinnedApps.remove(now, pkg)))
        refreshMessageApps()
    }

    val voiceSpeechRate = MutableStateFlow(Prefs.voiceSpeechRate(app))

    fun setVoiceSpeechRate(rate: Float) {
        val bounded = rate.coerceIn(0.75f, 1.25f)
        voiceSpeechRate.value = bounded
        Prefs.setVoiceSpeechRate(getApplication(), bounded)
        announcer.setSpeechRate(bounded)
    }

    val dashSlots = MutableStateFlow(DashLayout.fromString(Prefs.dashSlots(app)))

    val pinnedApps = MutableStateFlow(PinnedApps.fromJson(Prefs.pinnedApps(app)))
    val places = rideTracking.places

    /** Destinations the driver chose lately (this phone only); empty and not recorded while the history is off. */
    val recents = navigation.history.places
    val recentsOn = navigation.history.recording
    val recentsWriteFailed = navigation.history.writeFailed

    fun clearRecents() {
        if (!gps.value.inputLocked) navigation.history.clear()
    }

    fun undoClearRecents(previous: List<Place>) {
        if (!gps.value.inputLocked) navigation.history.undo(previous)
    }

    fun setRecentsOn(on: Boolean) {
        if (!gps.value.inputLocked) navigation.history.setEnabled(on)
    }

    fun savePlace(kind: PlaceKind, place: Place) = updatePlaces(SavedPlaces.put(places.value, SavedPlace(kind, place)))

    fun removePlace(item: SavedPlace) = updatePlaces(SavedPlaces.remove(places.value, item))

    private fun updatePlaces(list: List<SavedPlace>) {
        places.value = list
        Prefs.setSavedPlaces(getApplication(), SavedPlaces.toJson(list))
    }

    val weatherEnabled = MutableStateFlow(Prefs.weatherEnabled(app))
    val rainVoice = MutableStateFlow(Prefs.rainVoice(app))
    val weather = WeatherController(viewModelScope, location.state, weatherEnabled) { alert, snapshot ->
        if (!VoiceGate.maySpeak(onScreen, call.state.value.phase == CallPhase.IDLE, rainVoice.value)) {
            return@WeatherController
        }
        announcer.speak(
            when (alert) {
                WeatherAlert.RAIN -> snapshot.rainInMin?.takeIf { it > 0 }
                    ?.let { app.getString(R.string.rain_voice_fmt, it) } ?: app.getString(R.string.rain_voice_now)
                WeatherAlert.ICE -> app.getString(R.string.ice_voice_fmt, snapshot.tempC)
            },
            com.ridedeck.app.data.SpeechPriority.WEATHER,
        )
    }

    fun setWeatherEnabled(enabled: Boolean) {
        Prefs.setWeatherEnabled(getApplication(), enabled)
        weatherEnabled.value = enabled
    }

    fun setRainVoice(enabled: Boolean) {
        Prefs.setRainVoice(getApplication(), enabled)
        rainVoice.value = enabled
    }

    /** A number handed over by another app's dial link; the phone screen shows it on the keypad. */
    val dialRequest = MutableStateFlow<String?>(null)

    val speedLimitEnabled = MutableStateFlow(Prefs.speedLimit(app))
    private val guiding: Flow<Boolean> = nav.ui.map { ui: NavUi -> ui.turnByTurn }.distinctUntilChanged()
    private val limitActive: StateFlow<Boolean> =
        combine(speedLimitEnabled, guiding) { on: Boolean, navigating: Boolean -> on && navigating }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val curveVoice = MutableStateFlow(Prefs.curveVoice(app))

    /** What the guided route itself knows about the road: limits, tunnels, tolls and bends. */
    val roadAhead: RoadAheadController = RoadAheadController(
        viewModelScope, nav.ui, location.state, showLimits = { speedLimitEnabled.value },
    ) {
        if (curveVoice.value && VoiceGate.maySpeakSpeedLimit(nav.ui.value.navigating, call.state.value.phase == CallPhase.IDLE)) {
            announcer.speak(app.getString(R.string.road_curve_voice), com.ridedeck.app.data.SpeechPriority.SPEED_LIMIT)
        }
    }

    fun setCurveVoice(enabled: Boolean) {
        Prefs.setCurveVoice(getApplication(), enabled)
        curveVoice.value = enabled
    }

    val speedLimit = SpeedLimitController(
        viewModelScope, location.state, limitActive,
        repo = com.ridedeck.app.data.SpeedLimitRepository { profileNow.config.costing },
        routeLimit = { roadAhead.limit },
    ) { limit ->
        val callIdle = call.state.value.phase == CallPhase.IDLE
        if (VoiceGate.maySpeakSpeedLimit(limitActive.value, callIdle)) {
            val speech = speedLimitSpeech(limit, Units.miles)
            val unit = app.getString(speech.unitRes)
            announcer.speak(
                app.getString(R.string.speed_limit_warning_units, speech.value, unit),
                com.ridedeck.app.data.SpeechPriority.SPEED_LIMIT,
            )
        }
    }

    fun setSpeedLimitEnabled(enabled: Boolean) {
        Prefs.setSpeedLimit(getApplication(), enabled)
        speedLimitEnabled.value = enabled
    }

    val recordTrips = rideTracking.recordTrips
    val trips = rideTracking.trips

    fun setRecordTrips(enabled: Boolean) = rideTracking.setRecording(enabled)

    /** Route Start is also an explicit ride action; preferences still decide whether points are saved. */
    fun startNavigation() {
        nav.startNavigation()
    }

    fun retryCachedRouteRestore(): Boolean = navigation.retryCachedRouteRestore()

    /** Bumped on every onResume so permission-dependent UI re-checks its state. */
    val resumeTick = MutableStateFlow(0)

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000)
        }
    }

    private val motionTracker = com.ridedeck.app.data.MotionTracker()
    private var inputLocked = false
    private val motionInputProvider: () -> Boolean = { gps.value.inputLocked }
    private var motionInputToken: Any? = null

    val gps: StateFlow<GpsUi> = combine(location.state, ticker) { loc, now ->
        val fresh = loc.hasFreshFix(now, android.os.SystemClock.elapsedRealtime())
        val shown = if (fresh) location.displayKmh() else null
        val motion = motionTracker.update(shown, loc.elapsedRealtimeMs)
        inputLocked = com.ridedeck.app.data.MotionTracker.inputLocked(inputLocked, motion)
        GpsUi(if (fresh) loc.speedKmh else 0, fresh, loc.accuracyM, loc.fixAgeMs, loc.fixIntervalMs, loc.speedAccuracyMps, shown?.roundToInt(), motion, inputLocked)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GpsUi())

    // VM-owned quote wiring; no app-scoped controller and no GPS subscription beyond existing gps.
    private val quoteRouteRepo = RouteRepository(miles = { Units.miles }, language = { navigation.guidanceLanguage })
    private val quoteRouting = RouteQuoteRouting(
        requestBody = routeRequestBodyBuilder(quoteRouteRepo),
        delegate = quoteRouteRepo,
        miles = { Units.miles },
    )
    private var detourContextGeneration = 0L
    private val detourInitialContextKey = DetourRouteContextKey.from(nav.ui.value, nav.options.value)
    internal val detourQuotes = DetourQuoteController(
        scope = viewModelScope,
        routing = quoteRouting,
        currentContext = {
            DetourQuoteSnapshot.from(
                nav = nav.ui.value,
                location = location.state.value,
                options = nav.options.value,
                contextGeneration = detourContextGeneration,
                maxStops = MAX_DETOUR_STOPS,
                language = navigation.guidanceLanguage,
            )
        },
        motionLocked = { gps.value.inputLocked },
    )

    init {
        bindDetourQuoteSignals(
            scope = viewModelScope,
            navUi = nav.ui,
            options = nav.options,
            motionLocked = gps.map { it.inputLocked },
            initialKey = detourInitialContextKey,
            onContextChanged = {
                detourContextGeneration++
                detourQuotes.invalidate()
            },
            onMotionChanged = detourQuotes::onMotionLockChanged,
        )
    }

    /** Explicit UI action; builds the snapshot inside the VM, never from mutable UI/Prefs. */
    fun requestDetourQuote(station: Place): Boolean {
        val snapshot = DetourQuoteSnapshot.from(
            nav = nav.ui.value,
            location = location.state.value,
            options = nav.options.value,
            contextGeneration = detourContextGeneration,
            maxStops = MAX_DETOUR_STOPS,
            language = navigation.guidanceLanguage,
        ) ?: return false
        return detourQuotes.request(snapshot, station)
    }

    val thermalEnabled = MutableStateFlow(Prefs.thermalGuard(app))
    val thermal = ThermalGuard(
        viewModelScope, battery.state,
        // No fix means "unknown", not "standing still": a tunnel must not dim a hot screen.
        gps.map { if (it.hasFix) it.speedKmh else null }.stateIn(viewModelScope, SharingStarted.Eagerly, null),
        thermalEnabled,
    ) {
        if (VoiceGate.maySpeak(onScreen, call.state.value.phase == CallPhase.IDLE)) {
            announcer.speak(app.getString(R.string.thermal_voice), com.ridedeck.app.data.SpeechPriority.WEATHER)
        }
    }

    fun setThermalEnabled(enabled: Boolean) {
        Prefs.setThermalGuard(getApplication(), enabled)
        thermalEnabled.value = enabled
    }

    // SOS and crash detection belong to the process (RideSafety), so they outlive this screen.
    private val safety = (app as RideDeckApplication).rideSafety
    val sos = safety.sos
    val sosContacts = safety.contacts
    val sosCrashEnabled = safety.crashEnabled
    /** The stored switch is not enough when there is no SIM/SMS path; hide the button until it is usable. */
    val sosButtonEnabled: StateFlow<Boolean> =
        combine(safety.buttonEnabled, safety.ready) { on, ready -> on && ready }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    fun setSosCrashEnabled(enabled: Boolean) = safety.setCrashEnabled(enabled)
    fun setSosButtonEnabled(enabled: Boolean) = safety.setButtonEnabled(enabled)
    fun addSosContact(contact: com.ridedeck.app.data.SosContact) = safety.addContact(contact)
    fun removeSosContact(contact: com.ridedeck.app.data.SosContact) = safety.removeContact(contact)

    init {
        // Reuse the existing MotionTracker/DashboardViewModel input lock; app-lifetime owner keeps only a weak ref.
        motionInputToken = navigation.registerMotionInputLocked(motionInputProvider)
        weather.start()
        viewModelScope.launch {
            MessageBridge.latest.filterNotNull().collect { message ->
                val fresh = System.currentTimeMillis() - message.postedAtMs < FRESH_MESSAGE_MS
                if (fresh && onScreen && readMessagesAloud.value && call.state.value.phase == CallPhase.IDLE) speakMessage(message)
            }
        }
    }

    fun onResume() {
        onScreen = true
        // A permission dialog pauses but usually does not stop the activity, so onStart's SOS
        // refresh may not run after the driver grants SMS. Re-read the send path on every resume.
        safety.refreshReadiness()
        rideTracking.refresh()
        battery.start()
        navigation.refreshAudio()
        theme.start()
        // The strip is a service: after a reboot or a killed process it has to be started again.
        if (Prefs.overlayEnabled(getApplication())) OverlayService.start(getApplication())
        resumeTick.value++
    }

    fun setReadMessagesAloud(enabled: Boolean) {
        Prefs.setReadMessagesAloud(getApplication(), enabled)
        readMessagesAloud.value = enabled
    }

    fun speakMessage(message: IncomingMessage) {
        val ctx = getApplication<Application>()
        val body = simplifyMessage(message.text, ctx.getString(R.string.message_link))
        val sender = message.sender.trim()
        announcer.speak(if (sender.isEmpty()) body else ctx.getString(R.string.message_speak_fmt, sender, body), com.ridedeck.app.data.SpeechPriority.MESSAGE)
    }

    fun onPause() {
        onScreen = false
        theme.stop()
    }

    override fun onCleared() {
        detourQuotes.dispose()
        motionInputToken?.let(navigation::unregisterMotionInputLocked)
        motionInputToken = null
        battery.stop()
        theme.stop()
        super.onCleared()
    }

    private companion object {
        const val FRESH_MESSAGE_MS = 30_000L
        const val MAX_DETOUR_STOPS = 3
    }
}
