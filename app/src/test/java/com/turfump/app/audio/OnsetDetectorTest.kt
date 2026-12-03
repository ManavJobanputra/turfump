package com.turfump.app.audio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.random.Random

class OnsetDetectorTest {
    @Test
    fun `finds a bat crack in crowd noise and ignores its ringing`() {
        val rate = 48_000
        val rnd = Random(1)
        val pcm = FloatArray(rate) { (rnd.nextFloat() - 0.5f) * 0.02f }
        // 5 ms crack at 0.5 s, then a 30 ms decaying ring.
        for (i in 0 until 240) pcm[24_000 + i] = if (i % 2 == 0) 0.8f else -0.8f
        for (i in 240 until 1_680) pcm[24_000 + i] = (if (i % 2 == 0) 1 else -1) * 0.3f * (1 - i / 1_680f)
        val spikes = OnsetDetector(rate).process(pcm)
        assertEquals(1, spikes.size, spikes.toString())
        assertEquals(24_000.0, spikes.single().first.toDouble(), 240.0)
    }
}
