package com.ridedeck.app.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.core.app.NotificationManagerCompat
import com.ridedeck.app.service.CarNotificationListener
import com.ridedeck.app.util.MUSIC_APPS
import com.ridedeck.app.util.MusicApp
import com.ridedeck.app.util.musicSources
import com.ridedeck.app.util.Prefs
import com.ridedeck.app.util.isInstalled
import com.ridedeck.app.util.launchPackage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class MediaState(
    val hasAccess: Boolean = false,
    val hasSession: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val art: Bitmap? = null,
    /** True when [art] is only the player's app icon, not real album artwork. */
    val artIsPlaceholder: Boolean = false,
    val playing: Boolean = false,
    val packageName: String? = null,
    val durationMs: Long = 0,
    val positionMs: Long = 0,
    /** SystemClock.elapsedRealtime() at which [positionMs] was sampled. */
    val positionAt: Long = 0,
    val speed: Float = 1f,
    val canSeek: Boolean = false,
    val podcastGenre: Boolean = false,
    /** Changes on a new controller or item, including when the same player starts another session. */
    val itemGeneration: Long = 0,
    val sources: MusicSources = MusicSources(),
)

class MediaRepository(private val context: Context) {
    var commandVersion = 0L
        private set
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val listenerComponent = ComponentName(context, CarNotificationListener::class.java)

    private val handler = Handler(Looper.getMainLooper())
    private var noisyRegistered = false
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) { commandVersion++; cancelPendingResume() }
        }
    }

    fun externalOutputDevices(): Set<Int> = runCatching {
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { device ->
            device.type in setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE) ||
                (Build.VERSION.SDK_INT >= 31 && device.type in setOf(AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }.map { it.id }.toSet()
    }.getOrDefault(emptySet())

    /** Apps that count as music players: the well known ones plus anything that declares itself a music app. */
    private var musicPackages = MUSIC_APPS.map { it.packageName }.toSet()
    private var installedPlayers: List<MusicApp> = emptyList()

    private fun refreshPlayers() {
        val declared = context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), 0)
            .map { it.activityInfo.packageName }
        musicPackages = (MUSIC_APPS.map { it.packageName } + declared).toSet()
        installedPlayers = context.musicSources(musicPackages)
    }

    private fun idleState(): MediaState {
        val pending = Prefs.pendingMusicApp(context)
        val sources = MusicResumePolicy.sources(installedPlayers, pending, Prefs.lastMusicApp(context))
        if (pending != null && pending != sources.selected?.packageName) Prefs.setPendingMusicApp(context, null)
        return MediaState(hasAccess = true, sources = sources)
    }

    /** The single-source shortcut opens the player without sending any playback command. */
    fun openSource(app: MusicApp): Boolean {
        if (!hasAccess() || controller != null || app !in installedPlayers) return false
        cancelPendingResume()
        return launchPlayer(app.packageName)
    }

    private fun launchPlayer(pkg: String): Boolean {
        val launched = runCatching { context.launchPackage(pkg) }.getOrDefault(false)
        if (!launched) {
            refreshPlayers()
            _state.value = idleState()
        }
        return launched
    }

    fun chooseSource(app: MusicApp) {
        if (!_state.value.hasAccess || controller != null || app !in installedPlayers) return
        cancelPendingResume()
        if (context.isInstalled(app.packageName)) Prefs.setPendingMusicApp(context, app.packageName)
        else refreshPlayers()
        _state.value = idleState()
    }

    private val _state = MutableStateFlow(MediaState())
    val state: StateFlow<MediaState> = _state

    private var controller: MediaController? = null
    private var itemGeneration = 0L
    private var mediaId: String? = null
    private var registered = false

    private val artScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var artJob: Job? = null
    // Main-thread confined: the track the cached cover belongs to, and whether its cover was already resolved.
    private var artKey: String? = null
    private var artResolvedKey: String? = null
    private var artCache: Bitmap? = null
    private var artCachePlaceholder = false

    private data class ResolvedArt(val bitmap: Bitmap?, val placeholder: Boolean)

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = pick(activeControllers())
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }

    private fun hasAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    private fun activeControllers(): List<MediaController> =
        try {
            sessions.getActiveSessions(listenerComponent)
        } catch (_: SecurityException) {
            emptyList()
        }

    fun start() {
        if (!noisyRegistered) noisyRegistered = runCatching {
            ContextCompat.registerReceiver(context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess
        if (!hasAccess()) {
            // Access was switched off: drop the old listener so it can be registered afresh when it comes back.
            if (registered) {
                try { sessions.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: SecurityException) {}
                controller?.unregisterCallback(callback)
                controller = null
                registered = false
            }
            clearArt()
            _state.value = MediaState(hasAccess = false)
            return
        }
        refreshPlayers()
        if (!registered) {
            try {
                sessions.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                registered = true
            } catch (_: SecurityException) {
                return
            }
        }
        pick(activeControllers())
    }

    private fun pick(list: List<MediaController>) {
        // Only music apps count: a video, a browser or a game holding a media session is not what this screen is for.
        val music = list.filter { it.packageName in musicPackages }
        val best = music.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: music.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            itemGeneration++
            controller?.unregisterCallback(callback)
            controller = best
            best?.registerCallback(callback)
        }
        publish()
    }

    fun stop() {
        if (noisyRegistered) { runCatching { context.unregisterReceiver(noisy) }; noisyRegistered = false }
        handler.removeCallbacksAndMessages(null)
        if (registered) runCatching { sessions.removeOnActiveSessionsChangedListener(sessionsListener) }
        controller?.unregisterCallback(callback)
        controller = null
        registered = false
        clearArt()
        _state.value = MediaState()
    }

    private fun publish() {
        val c = controller
        if (c == null) {
            clearArt()
            _state.value = idleState()
            return
        }
        if (Prefs.pendingMusicApp(context) != null) Prefs.setPendingMusicApp(context, null)
        if (Prefs.lastMusicApp(context) != c.packageName) Prefs.setLastMusicApp(context, c.packageName)
        val meta = c.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val id = meta?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
        if (id != mediaId || title != _state.value.title || artist != _state.value.artist) {
            mediaId = id
            itemGeneration++
        }
        val playback = c.playbackState
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        val key = artKeyOf(c.packageName, meta, title, artist, durationMs)
        if (key != artKey) {
            artJob?.cancel()
            artJob = null
            artKey = key
            artResolvedKey = null
            artCache = null
            artCachePlaceholder = false
        }
        val resolved = artResolvedKey == key
        _state.value = MediaState(
            hasAccess = true,
            hasSession = true,
            title = title,
            artist = artist,
            art = if (resolved) artCache else null,
            // The app icon is not album artwork: it must not tint the card while the real cover loads.
            artIsPlaceholder = resolved && artCachePlaceholder,
            playing = playback?.state == PlaybackState.STATE_PLAYING,
            packageName = c.packageName,
            durationMs = durationMs,
            positionMs = playback?.position ?: 0,
            positionAt = playback?.lastPositionUpdateTime ?: 0,
            speed = playback?.playbackSpeed ?: 1f,
            canSeek = MediaSessionActionPolicy.supports(playback?.actions ?: 0L, PlaybackState.ACTION_SEEK_TO),
            podcastGenre = isPodcastGenre(meta?.getString(MediaMetadata.METADATA_KEY_GENRE)),
            itemGeneration = itemGeneration,
        )
        if (!resolved) resolveArt(meta, key)
    }

    /** Reads and downscales the cover away from the main thread; the result only lands if [key] is still current. */
    private fun resolveArt(meta: MediaMetadata?, key: String) {
        if (artJob?.isActive == true) return
        artJob = artScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    val albumArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                        ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    val source = albumArt ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                        ?: return@runCatching ResolvedArt(null, false)
                    withContext(Dispatchers.Default) {
                        ResolvedArt(scaleCover(source), placeholder = albumArt == null)
                    }
                }.getOrDefault(ResolvedArt(null, false))
            }
            withContext(Dispatchers.Main) {
                if (artKey != key) return@withContext
                artCache = resolved.bitmap
                artCachePlaceholder = resolved.placeholder
                artResolvedKey = key
                _state.update { it.copy(art = resolved.bitmap, artIsPlaceholder = resolved.placeholder) }
            }
        }
    }

    private fun scaleCover(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= MAX_COVER_PX) return source
        val ratio = MAX_COVER_PX.toFloat() / longest
        val width = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(source, width, height, true) }.getOrDefault(source)
    }

    private fun artKeyOf(
        packageName: String,
        meta: MediaMetadata?,
        title: String,
        artist: String,
        durationMs: Long,
    ): String = buildString {
        append(packageName).append('\u001f')
        append(title).append('\u001f')
        append(artist).append('\u001f')
        append(meta?.getString(MediaMetadata.METADATA_KEY_ALBUM)).append('\u001f')
        append(durationMs).append('\u001f')
        append(meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)).append('\u001f')
        append(meta?.getString(MediaMetadata.METADATA_KEY_ART_URI)).append('\u001f')
        // Presence flags let a player add art to the same track after the first metadata event.
        append(meta?.containsKey(MediaMetadata.METADATA_KEY_ALBUM_ART)).append('\u001f')
        append(meta?.containsKey(MediaMetadata.METADATA_KEY_ART)).append('\u001f')
        append(meta?.containsKey(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
    }

    private fun clearArt() {
        artJob?.cancel()
        artJob = null
        artKey = null
        artResolvedKey = null
        artCache = null
        artCachePlaceholder = false
    }

    fun togglePlay() {
        commandVersion++
        val c = controller
        if (c == null) {
            resumeLast()
            return
        }
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) dispatch(c, PlaybackState.ACTION_PAUSE) { it.pause() }
        else dispatch(c, PlaybackState.ACTION_PLAY) { it.play() }
    }

    fun play() {
        commandVersion++
        controller?.let { dispatch(it, PlaybackState.ACTION_PLAY) { controls -> controls.play() } }
    }

    private inline fun dispatch(
        target: MediaController,
        action: Long,
        command: (MediaController.TransportControls) -> Unit,
    ): Boolean {
        if (!MediaSessionActionPolicy.supports(target.playbackState?.actions ?: 0L, action)) return false
        return try {
            command(target.transportControls)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    fun pause(): Boolean {
        commandVersion++
        val c = controller ?: return false
        return dispatch(c, PlaybackState.ACTION_PAUSE) { it.pause() }
    }

    val isPlaying: Boolean get() = controller?.playbackState?.state == PlaybackState.STATE_PLAYING

    fun seekTo(ms: Long) {
        commandVersion++
        controller?.let { dispatch(it, PlaybackState.ACTION_SEEK_TO) { controls -> controls.seekTo(ms.coerceAtLeast(0)) } }
    }

    internal fun jumpPodcast(item: Long, forward: Boolean, selected: Boolean) {
        val current = state.value
        if (current.itemGeneration != item) return
        current.podcastTargetMs(SystemClock.elapsedRealtime(), forward, selected)?.let(::seekTo)
    }

    /**
     * A play press can wake the matching player in the background. If it needs a launch,
     * recheck the motion lock and the source at dispatch time, including after a delayed wake.
     */
    fun resumeLast(allowLaunch: () -> Boolean = { true }): Boolean {
        if (controller != null || !hasAccess()) return false
        val pkg = _state.value.sources.selected?.packageName ?: return false
        commandVersion++
        cancelPendingResume()
        val version = commandVersion
        fun launchSelected(): Boolean {
            if (controller != null || commandVersion != version || !allowLaunch() ||
                _state.value.sources.selected?.packageName != pkg || !hasAccess()
            ) return false
            if (!launchPlayer(pkg)) return false
            // A post-launch key could resume a video or a different player. Address this session only.
            handler.postDelayed({
                val current = controller
                if (current?.packageName == pkg && commandVersion == version && !isPlaying) {
                    dispatch(current, PlaybackState.ACTION_PLAY) { it.play() }
                }
            }, LAUNCH_PLAY_DELAY_MS)
            return true
        }
        val systemTarget = if (Build.VERSION.SDK_INT >= 33) {
            runCatching { sessions.mediaKeyEventSessionPackageName }.getOrNull()
        } else null
        if (!MusicResumePolicy.canWake(pkg, systemTarget, Prefs.lastMusicApp(context), Build.VERSION.SDK_INT >= 33)) {
            return launchSelected()
        }
        sendPlayKey()
        handler.postDelayed({ launchSelected() }, WAKE_WAIT_MS)
        return true
    }

    fun cancelPendingResume() { handler.removeCallbacksAndMessages(null) }

    private fun sendPlayKey() {
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }

    /** +1 after "next", -1 after "previous": which way the cover should slide when the track changes. */
    @Volatile var skipDirection = 1
        private set

    fun next(): Boolean {
        commandVersion++
        val c = controller ?: return false
        val sent = dispatch(c, PlaybackState.ACTION_SKIP_TO_NEXT) { it.skipToNext() }
        if (sent) skipDirection = 1
        return sent
    }

    fun previous(): Boolean {
        commandVersion++
        val c = controller ?: return false
        val sent = dispatch(c, PlaybackState.ACTION_SKIP_TO_PREVIOUS) { it.skipToPrevious() }
        if (sent) skipDirection = -1
        return sent
    }

    fun volumeUp() = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
    fun volumeDown() = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)

    /** Only the full player supplies its own level feedback. Other surfaces keep the system UI. */
    internal fun adjustMusicVolume(raise: Boolean) {
        val direction = if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0) }
    }

    internal fun musicVolumePercent(): Int? = runCatching {
        val stream = AudioManager.STREAM_MUSIC
        val min = if (Build.VERSION.SDK_INT >= 28) audio.getStreamMinVolume(stream) else 0
        volumePercent(audio.getStreamVolume(stream), min, audio.getStreamMaxVolume(stream))
    }.getOrNull()

    /** Refresh on hardware-key changes too. Settings is a notification source only. */
    internal fun observeMusicVolume(refresh: () -> Unit): () -> Unit {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        runCatching { resolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer) }
        return { runCatching { resolver.unregisterContentObserver(observer) } }
    }

    private companion object {
        const val WAKE_WAIT_MS = 2500L
        const val LAUNCH_PLAY_DELAY_MS = 2500L
        /** Covers are drawn at most a few hundred pixels wide; downscale the player's bitmap before caching it. */
        const val MAX_COVER_PX = 512
    }
}
