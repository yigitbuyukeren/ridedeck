package com.ridedeck.app.data

/**
 * One announcement at a time, with priorities. Focus, interruption and stale engine callbacks share this ownership.
 * A prompt of lower priority than the one playing waits in a single slot per priority (newest wins) and is spoken
 * when the current one ends, unless it has gone stale by then; a higher or equal priority flushes the current one.
 */
class SpeechSession(
    private val requestFocus: () -> Boolean,
    private val abandonFocus: () -> Unit,
    private val speak: (String, String) -> Boolean,
    private val stopEngine: () -> Unit,
    private val changed: (String?) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val playKore: (List<String>, String) -> Boolean = { _, _ -> false },
    private val stopKorePlayer: () -> Unit = {},
) {
    // Only the typed navigation entry point can select audio assets. TTS text is always literal.
    private sealed interface Prompt {
        class Text(val text: String) : Prompt
        class Kore(val clips: List<String>) : Prompt
    }
    private class Pending(val prompt: Prompt, val priority: SpeechPriority, val atMs: Long)
    private class Playing(val id: String, val prompt: Prompt, val priority: SpeechPriority)

    private var current: Playing? = null
    /** The priority currently playing, or null when the session is silent. */
    val activePriority: SpeechPriority? get() = current?.priority
    private var counter = 0L
    private var suspended = false
    private var closed = false
    private val pending = HashMap<SpeechPriority, Pending>()

    fun announce(text: String, priority: SpeechPriority = SpeechPriority.NAVIGATION) {
        if (text.isNotBlank()) enqueue(Prompt.Text(text), priority)
    }

    fun announceKore(clips: List<String>) {
        if (clips.isNotEmpty()) enqueue(Prompt.Kore(clips.toList()), SpeechPriority.NAVIGATION)
    }

    private fun enqueue(prompt: Prompt, priority: SpeechPriority) {
        if (closed || suspended) return
        val playing = current
        if (playing != null && playing.priority > priority) {
            // Something more important is playing: wait for it, keeping only the newest of this priority.
            pending[priority] = Pending(prompt, priority, now())
            return
        }
        pending.remove(priority)
        start(prompt, priority)
    }

    private fun start(prompt: Prompt, priority: SpeechPriority) {
        // Stop before requesting again: losing focus must never leave an old prompt playing.
        interrupt()
        if (!requestFocus()) { playPending(); return }
        val id = "speech-${++counter}"
        current = Playing(id, prompt, priority)
        changed(id)
        val accepted = when (prompt) {
            is Prompt.Text -> speak(prompt.text, id)
            is Prompt.Kore -> playKore(prompt.clips, id)
        }
        if (!accepted) complete(id)
    }

    fun complete(id: String?) {
        if (id == null || current?.id != id) return
        current = null
        changed(null)
        abandonFocus()
        playPending()
    }

    private fun playPending() {
        if (closed || suspended) return
        val next = pending.values.filter { now() - it.atMs <= PENDING_MAX_MS }.maxByOrNull { it.priority } ?: run { pending.clear(); return }
        pending.remove(next.priority)
        start(next.prompt, next.priority)
    }

    fun timeout(id: String) { if (current?.id == id) stop() }

    /** Interrupts the current prompt without touching what is waiting. */
    private fun interrupt() {
        val playing = current ?: return
        current = null
        changed(null)
        when (playing.prompt) {
            is Prompt.Text -> stopEngine()
            is Prompt.Kore -> stopKorePlayer()
        }
        abandonFocus()
    }

    fun stopKore() {
        if (pending[SpeechPriority.NAVIGATION]?.prompt is Prompt.Kore) pending.remove(SpeechPriority.NAVIGATION)
        if (current?.prompt !is Prompt.Kore) return
        interrupt()
        playPending()
    }

    /** Discard the old language's queue even when an emergency must finish uninterrupted. */
    fun languageChanged() {
        pending.clear()
        if (activePriority != SpeechPriority.SOS) interrupt()
    }

    /** Silence: the current prompt and everything waiting. */
    fun stop() {
        pending.clear()
        interrupt()
    }

    fun suspendForCall(value: Boolean) {
        suspended = value
        if (value) stop()
    }

    fun close() { stop(); closed = true }

    companion object {
        /** A waiting prompt older than this is no longer true ("rain in 10 minutes", a message) and is dropped. */
        const val PENDING_MAX_MS = 15_000L
    }
}
