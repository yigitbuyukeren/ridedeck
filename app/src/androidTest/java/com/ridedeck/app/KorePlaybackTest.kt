package com.ridedeck.app

import android.media.AudioAttributes
import androidx.test.platform.app.InstrumentationRegistry
import com.ridedeck.app.data.KoreAudioTrack
import com.ridedeck.app.data.KoreClips
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

class KorePlaybackTest {
    @Test fun bundledPromptsPlayOnTheAndroidAudioTrack() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        assertTrue(KoreClips.installed(assets))
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val ids = listOf("d_300", "right")
        val track = KoreAudioTrack.prepare(assets, attributes, ids, 1f)
        try {
            withTimeout(KoreClips.durationMs(ids) + 3000) { track.playToEnd() }
        } finally {
            track.release()
        }
    }
}
