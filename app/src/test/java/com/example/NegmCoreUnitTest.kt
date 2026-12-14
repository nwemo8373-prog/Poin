package com.example

import com.example.callerid.PhoneNumberNormalizer
import com.example.voip.VoiceChangerConfig
import com.example.voip.VoiceDspProcessor
import com.example.voip.VoiceEffectMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class NegmCoreUnitTest {

    @Test
    fun `phone number normalizer handles e164 and local formats`() {
        assertEquals("+201012345678", PhoneNumberNormalizer.normalize(" +20 101-234-5678 "))
        assertEquals("01012345678", PhoneNumberNormalizer.normalize("(010) 1234 5678"))
        assertEquals("", PhoneNumberNormalizer.normalize("   "))
        assertEquals("1012345678", PhoneNumberNormalizer.tailMatchKey("+201012345678"))
    }

    @Test
    fun `voice dsp processor transforms pcm frames across all effect modes`() {
        val processor = VoiceDspProcessor(sampleRate = 16000)
        val input = ShortArray(320) { i ->
            (sin(2.0 * PI * 440.0 * i / 16000.0) * 12000.0).toInt().toShort()
        }

        VoiceEffectMode.entries.forEach { mode ->
            val out = processor.processFrame(
                input = input,
                length = input.size,
                config = VoiceChangerConfig(
                    mode = mode,
                    pitchFactor = if (mode == VoiceEffectMode.PITCH) 1.25f else 1.0f,
                    noiseReduction = true,
                    voiceEnhancement = true
                )
            )
            assertEquals(input.size, out.size)
            val nonZero = out.count { it.toInt() != 0 }
            assertTrue("Expected active audio samples for $mode", nonZero > 100)
        }

        val robotOut = processor.processFrame(
            input = input,
            length = input.size,
            config = VoiceChangerConfig(mode = VoiceEffectMode.ROBOT, noiseReduction = false, voiceEnhancement = false)
        )
        assertNotEquals(input.toList(), robotOut.toList())
    }
}
