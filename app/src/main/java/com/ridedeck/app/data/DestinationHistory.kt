package com.ridedeck.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Main-thread selections, clear and undo share one ordered writer owned by the navigation session.
 * Leaving the map drops its short-lived undo snapshot, never the pending disk write. */
internal class DestinationHistory(
    scope: CoroutineScope,
    enabled: Boolean,
    initial: List<Place>,
    persist: suspend (Boolean, List<Place>) -> Boolean,
) {
    private val active = MutableStateFlow(enabled)
    private val items = MutableStateFlow(if (enabled) initial else emptyList())
    private val failed = MutableStateFlow(false)
    private val writes = Channel<Pair<Boolean, List<Place>>>(Channel.CONFLATED)
    val recording = active.asStateFlow()
    val places = items.asStateFlow()
    val writeFailed = failed.asStateFlow()

    init {
        scope.launch {
            for ((allowed, list) in writes) failed.value = !persist(allowed, list)
        }
    }

    private fun update(list: List<Place>) {
        items.value = list
        writes.trySend(active.value to list)
    }

    fun choose(place: Place) {
        if (active.value) update(RecentPlaces.put(items.value, place))
    }

    fun clear() = update(emptyList())

    fun undo(previous: List<Place>) {
        if (active.value) update(items.value.asReversed().fold(previous, RecentPlaces::put))
    }

    fun setEnabled(enabled: Boolean) {
        active.value = enabled
        update(if (enabled) items.value else emptyList())
    }
}
