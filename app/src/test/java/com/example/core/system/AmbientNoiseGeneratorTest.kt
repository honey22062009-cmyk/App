package com.example.core.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientNoiseGeneratorTest {
    @Test
    fun eachNoiseProfileProducesDeterministicNonSilentBoundedSamples() {
        listOf(
            AmbientSoundPreset.WHITE,
            AmbientSoundPreset.PINK,
            AmbientSoundPreset.BROWN
        ).forEach { preset ->
            val first = AmbientNoiseGenerator.generate(
                preset = preset,
                sampleRate = 8_000,
                durationSeconds = 1,
                seed = 42L
            )
            val second = AmbientNoiseGenerator.generate(
                preset = preset,
                sampleRate = 8_000,
                durationSeconds = 1,
                seed = 42L
            )

            assertEquals(8_000, first.size)
            assertTrue(first.any { it.toInt() != 0 })
            assertTrue(first.all { it.toInt() in Short.MIN_VALUE..Short.MAX_VALUE })
            assertTrue(first.contentEquals(second))
        }
    }

    @Test
    fun offPresetCannotGenerateAnAudioBuffer() {
        val message = runCatching {
            AmbientNoiseGenerator.generate(AmbientSoundPreset.OFF)
        }.exceptionOrNull()?.message

        assertTrue(message?.contains("Choose an ambient sound") == true)
    }
}
