package com.ridedeck.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.palette.graphics.Palette
import com.ridedeck.app.data.MediaState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class MusicColors(val background: Brush, val title: Color, val accent: Color)

@Composable
internal fun rememberMusicColors(state: MediaState): MusicColors {
    val palette = LocalDeckPalette.current
    val memory = remember { ArtworkMemory<Bitmap>() }
    val art = memory.pick(state.title to state.artist, state.art.takeUnless { state.artIsPlaceholder }, state.hasSession)
    // Extract both swatches in one pass, away from composition. Keep the preceding art during a pause.
    val colors by produceState<Pair<Color, Color>?>(null, art) {
        value = art?.let { bitmap ->
            withContext(Dispatchers.Default) {
                runCatching {
                    val swatches = Palette.from(bitmap).generate()
                    val base = (swatches.mutedSwatch ?: swatches.darkMutedSwatch ?: swatches.dominantSwatch)
                        ?.rgb ?: return@runCatching null
                    val accent = swatches.vibrantSwatch ?: swatches.lightVibrantSwatch ?: swatches.mutedSwatch
                    Color(base) to Color(accent?.rgb ?: base)
                }.getOrNull()
            }
        }
    }
    val duration = if (LocalReduceMotion.current) 0 else 500
    val base by animateColorAsState(colors?.first ?: palette.cardHigh, tween(duration), label = "musicBase")
    val highlight by animateColorAsState(colors?.second ?: palette.text, tween(duration), label = "musicAccent")
    return remember(base, highlight, palette) {
        // Reserve the deepest tint for the artwork side. Keep text and the timeline on the neutral end.
        val canvas = if (palette.isDay) palette.mediaBase else Color(0xFF10162B)
        val top = base.copy(alpha = if (palette.isDay) .33f else .66f).compositeOver(canvas)
        val middle = base.copy(alpha = .23f).compositeOver(canvas)
        val background = Brush.linearGradient(0f to top, .55f to middle, 1f to canvas)
        val title = highlight.copy(alpha = 0.14f).compositeOver(palette.text)
        val accent = highlight.copy(alpha = 0.36f).compositeOver(palette.text)
        MusicColors(background, title, accent)
    }
}
