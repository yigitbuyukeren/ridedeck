package com.ridedeck.app.data

import kotlin.math.roundToInt

/** Only an explicit genre qualifies. A player, a long title or a long track tells us nothing. */
internal fun isPodcastGenre(genre: String?): Boolean =
    when (genre?.trim()?.lowercase()) {
        "podcast", "podcasts" -> true
        else -> false
    }

internal fun volumePercent(level: Int, min: Int, max: Int): Int? =
    if (max <= min) null else ((level.coerceIn(min, max) - min) * 100f / (max - min)).roundToInt()

internal val MediaState.canJump: Boolean
    get() = hasAccess && hasSession && canSeek && durationMs > 0 && positionMs >= 0

internal fun MediaState.positionAtMs(nowMs: Long): Long {
    val elapsed = if (playing && positionAt > 0 && nowMs > positionAt && speed.isFinite()) {
        ((nowMs - positionAt) * speed).toLong()
    } else 0L
    val position = positionMs.coerceAtLeast(0)
    return (position + elapsed.coerceAtMost(Long.MAX_VALUE - position))
        .coerceIn(0, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
}

internal fun MediaState.podcastTargetMs(nowMs: Long, forward: Boolean, selected: Boolean): Long? {
    if (!canJump || !(podcastGenre || selected)) return null
    val position = positionAtMs(nowMs)
    return if (forward) position + minOf(15_000L, durationMs - position) else (position - 15_000L).coerceAtLeast(0)
}
