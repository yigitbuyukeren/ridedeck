package com.ridedeck.app.util

import android.content.Context
import androidx.core.content.edit
import com.ridedeck.app.data.RouteOptions
import com.ridedeck.app.data.ThemeMode

object Prefs {
    private const val FILE = "ridedeck"
    private const val KEY_OVERLAY = "overlay_enabled"
    private const val KEY_READ_MESSAGES = "read_messages_aloud"
    private const val KEY_RECORD_TRIPS = "record_trips"
    private const val KEY_SPEED_LIMIT = "speed_limit"
    private const val KEY_CURVE_VOICE = "curve_voice"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_PLACES = "saved_places"
    private const val KEY_RECENT_PLACES = "recent_places"
    private const val KEY_RECENT_PLACES_ON = "recent_places_on"
    private const val KEY_AVOID_HIGHWAYS = "route_avoid_highways"
    private const val KEY_AVOID_TOLLS = "route_avoid_tolls"
    private const val KEY_SOS_ALARM_VOLUME = "sos_saved_alarm_volume"
    private const val KEY_SOS_CONTACTS = "sos_contacts"
    private const val KEY_SOS_CRASH = "sos_crash"
    private const val KEY_SOS_BUTTON = "sos_button"
    private const val KEY_SOS_SMS_ASKED = "sos_sms_asked"
    private const val KEY_SOS_NOTIFICATION_ASKED = "sos_notification_asked"
    private const val KEY_THERMAL = "thermal_guard"
    private const val KEY_WEATHER = "weather_enabled"
    private const val KEY_RAIN_VOICE = "rain_voice"
    private const val KEY_MILES = "units_miles"
    private const val KEY_PINNED_APPS = "pinned_apps"
    private const val KEY_DASH_SLOTS = "dash_slots"
    private const val KEY_HAPTICS = "haptics_enabled"
    private const val KEY_MESSAGE_APPS_SEEN = "message_apps_seen"
    private const val KEY_MESSAGE_APPS_MUTED = "message_apps_muted"

    fun pinnedApps(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_PINNED_APPS, null)

    fun setPinnedApps(context: Context, json: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_PINNED_APPS, json).apply()
    }

    /** Packages that posted a chat notification so far (to list them in Settings). */
    fun messageAppsSeen(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_MESSAGE_APPS_SEEN, null)

    fun setMessageAppsSeen(context: Context, json: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_MESSAGE_APPS_SEEN, json).apply()
    }

    /** Chat apps the driver does not want on the dashboard or read aloud. */
    fun messageAppsMuted(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_MESSAGE_APPS_MUTED, null)

    fun setMessageAppsMuted(context: Context, json: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_MESSAGE_APPS_MUTED, json).apply()
    }

    fun dashSlots(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_DASH_SLOTS, null)

    fun markerShape(context: Context): String = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("marker_shape", "MODERN").orEmpty()
    fun markerColor(context: Context): Int = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("marker_color", 0)
    fun setMarker(context: Context, shape: String, color: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString("marker_shape", shape); putInt("marker_color", color) }
    }

    fun voiceSpeechRate(context: Context): Float = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getFloat("voice_speech_rate", 1f).coerceIn(0.75f, 1.25f)
    fun setVoiceSpeechRate(context: Context, rate: Float) { context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putFloat("voice_speech_rate", rate.coerceIn(0.75f, 1.25f)) } }
    fun voiceTtsName(context: Context): String? = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("voice_tts_name", null)
    fun setVoiceTtsName(context: Context, name: String?) { context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { if (name == null) remove("voice_tts_name") else putString("voice_tts_name", name) } }

    /** A light tick on buttons; the Android touch-vibration setting still has the final say. */
    fun hapticsEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_HAPTICS, true)

    fun setHapticsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_HAPTICS, enabled).apply()
    }

    fun milesUnit(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_MILES, false)

    fun setMilesUnit(context: Context, miles: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_MILES, miles).apply()
    }

    fun overlayEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_OVERLAY, false)

    fun setOverlayEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_OVERLAY, enabled).apply()
    }

    fun readMessagesAloud(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_READ_MESSAGES, false)

    fun setReadMessagesAloud(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_READ_MESSAGES, enabled).apply()
    }

    fun recordTrips(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_RECORD_TRIPS, true)

    fun setRecordTrips(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_RECORD_TRIPS, enabled).apply()
    }

    /** On by default; a driver who has flipped it keeps their choice. */
    fun speedLimit(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SPEED_LIMIT, true)

    fun setSpeedLimit(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_SPEED_LIMIT, enabled).apply()
    }

    fun curveVoice(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_CURVE_VOICE, true)

    fun setCurveVoice(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_CURVE_VOICE, enabled).apply()
    }

    fun themeMode(context: Context): ThemeMode =
        runCatching {
            ThemeMode.valueOf(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_THEME, null).orEmpty())
        }.getOrDefault(ThemeMode.AUTO)

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_THEME, mode.name).apply()
    }

    /** The music app whose session was on screen last; "play" with nothing running starts this one. */
    fun lastMusicApp(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("last_music_app", null)

    fun setLastMusicApp(context: Context, packageName: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("last_music_app", packageName).apply()
    }

    /** A parked choice is not playback history. Consume it when an actual music session takes over. */
    fun pendingMusicApp(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("pending_music_app", null)

    fun setPendingMusicApp(context: Context, packageName: String?) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString("pending_music_app", packageName) }
    }

    fun parkingSpot(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("parking_spot", null)

    fun setParkingSpot(context: Context, value: String?) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
            if (value == null) remove("parking_spot") else putString("parking_spot", value)
        }
    }

    fun savedPlaces(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_PLACES, null)

    fun setSavedPlaces(context: Context, json: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_PLACES, json).apply()
    }

    /** The last chosen destinations (cleared when the driver turns the history off). */
    fun recentPlaces(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_RECENT_PLACES, null)

    /** The session serializes these writes on IO. Setting and contents must change atomically. */
    @android.annotation.SuppressLint("ApplySharedPref") // Report a failed delete to the driver.
    fun storeRecentPlaces(context: Context, enabled: Boolean, json: String): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_RECENT_PLACES_ON, enabled)
            .putString(KEY_RECENT_PLACES, json)
            .commit()

    fun offlineAreas(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("offline_areas", null)

    fun setOfflineAreas(context: Context, json: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("offline_areas", json).apply()
    }

    /** JSON of the trip being guided (see ActiveTrip), null when none. */
    fun activeTrip(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("active_trip", null)

    fun setActiveTrip(context: Context, json: String?) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().apply { if (json == null) remove("active_trip") else putString("active_trip", json) }.apply()
    }

    fun recentPlacesOn(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_RECENT_PLACES_ON, true)

    fun weatherEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_WEATHER, true)

    fun setWeatherEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_WEATHER, enabled).apply()
    }

    fun rainVoice(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_RAIN_VOICE, true)

    fun setRainVoice(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_RAIN_VOICE, enabled).apply()
    }

    fun dialerPrompted(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("dialer_prompted", false)

    fun setDialerPrompted(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("dialer_prompted", true).apply()
    }

    fun thermalGuard(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_THERMAL, true)

    fun setThermalGuard(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_THERMAL, enabled).apply()
    }

    fun sosContacts(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_SOS_CONTACTS, null)

    fun setSosContacts(context: Context, json: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_SOS_CONTACTS, json).apply()
    }

    fun sosCrash(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SOS_CRASH, false)

    fun setSosCrash(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_SOS_CRASH, enabled).apply()
    }

    fun sosButton(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SOS_BUTTON, false)

    fun setSosButton(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_SOS_BUTTON, enabled).apply()
    }

    /** Persists that the SMS permission was requested once, so a permanent denial still offers Settings. */
    fun sosSmsAsked(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SOS_SMS_ASKED, false)

    fun setSosSmsAsked(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_SOS_SMS_ASKED, true).apply()
    }

    /** Same for POST_NOTIFICATIONS; rememberSaveable alone forgot it on a cold start. */
    fun sosNotificationAsked(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SOS_NOTIFICATION_ASKED, false)

    fun setSosNotificationAsked(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_SOS_NOTIFICATION_ASKED, true).apply()
    }

    /** The alarm volume to put back after an SOS countdown that was cut short by the process dying; -1 when none. */
    fun sosSavedAlarmVolume(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_SOS_ALARM_VOLUME, -1)

    fun setSosSavedAlarmVolume(context: Context, volume: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY_SOS_ALARM_VOLUME, volume).apply()
    }

    fun routeOptions(context: Context): RouteOptions {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return RouteOptions(
            avoidHighways = p.getBoolean(KEY_AVOID_HIGHWAYS, false),
            avoidTolls = p.getBoolean(KEY_AVOID_TOLLS, false),
        )
    }

    fun setRouteOptions(context: Context, options: RouteOptions) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_AVOID_HIGHWAYS, options.avoidHighways).putBoolean(KEY_AVOID_TOLLS, options.avoidTolls).apply()
    }
}
