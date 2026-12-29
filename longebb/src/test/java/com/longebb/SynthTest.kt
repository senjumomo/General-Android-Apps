package com.longebb

import com.longebb.audio.Synth
import com.longebb.game.Cue
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SynthTest {
    @Test fun everyCueIsAudibleAndNeverHardClips() {
        for (c in Cue.entries) for (tide in listOf(0f, 1f)) {
            val b = ShortArray(Synth.RATE)
            Synth().apply { cue(c) }.fill(b, tide)
            val peak = b.maxOf { abs(it.toInt()) }
            assertTrue("$c peak $peak", peak in 1500..29500)
        }
    }
}
