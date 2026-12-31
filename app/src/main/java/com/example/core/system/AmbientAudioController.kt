package com.example.core.system

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import kotlin.math.roundToInt

enum class AmbientSoundPreset(val label: String) {
    OFF("Off"),
    WHITE("White noise"),
    PINK("Pink noise"),
    BROWN("Brown noise")
}

/** Plays short, locally generated noise loops. No audio files or network access are used. */
class AmbientAudioController {
    @Volatile
    private var audioTrack: AudioTrack? = null

    suspend fun start(preset: AmbientSoundPreset, volume: Float) = withContext(Dispatchers.Default) {
        stop()
        if (preset == AmbientSoundPreset.OFF) return@withContext

        val sampleRate = 22_050
        val samples = AmbientNoiseGenerator.generate(
            preset = preset,
            sampleRate = sampleRate,
            durationSeconds = 4
        )
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            require(track.state == AudioTrack.STATE_INITIALIZED) {
                "The device could not initialise ambient audio."
            }

            var offset = 0
            while (offset < samples.size) {
                val written = track.write(
                    samples,
                    offset,
                    samples.size - offset,
                    AudioTrack.WRITE_BLOCKING
                )
                require(written > 0) { "The device could not prepare ambient audio." }
                offset += written
            }

            val loopResult = track.setLoopPoints(0, samples.size, -1)
            require(loopResult == AudioTrack.SUCCESS) {
                "The device could not loop ambient audio."
            }

            track.setVolume(volume.coerceIn(0f, 1f))
            synchronized(this@AmbientAudioController) {
                audioTrack = track
            }
            track.play()
        } catch (error: Exception) {
            runCatching { track.release() }
            throw error
        }
    }

    fun setVolume(volume: Float) {
        synchronized(this) {
            audioTrack?.setVolume(volume.coerceIn(0f, 1f))
        }
    }

    fun stop() {
        synchronized(this) {
            val oldTrack = audioTrack
            audioTrack = null
            if (oldTrack != null) {
                runCatching {
                    if (oldTrack.playState == AudioTrack.PLAYSTATE_PLAYING) oldTrack.pause()
                    oldTrack.flush()
                    oldTrack.stop()
                }
                runCatching { oldTrack.release() }
            }
        }
    }
}

internal object AmbientNoiseGenerator {
    fun generate(
        preset: AmbientSoundPreset,
        sampleRate: Int = 22_050,
        durationSeconds: Int = 4,
        seed: Long = System.nanoTime()
    ): ShortArray {
        require(preset != AmbientSoundPreset.OFF) { "Choose an ambient sound profile." }
        require(sampleRate in 8_000..48_000) { "Unsupported sample rate." }
        require(durationSeconds in 1..12) { "Duration must be between 1 and 12 seconds." }

        val random = Random(seed)
        val samples = ShortArray(sampleRate * durationSeconds)
        var p0 = 0f
        var p1 = 0f
        var p2 = 0f
        var p3 = 0f
        var p4 = 0f
        var p5 = 0f
        var p6 = 0f
        var brown = 0f
        val fadeSamples = (sampleRate / 40).coerceAtLeast(1)

        for (index in samples.indices) {
            val white = random.nextFloat() * 2f - 1f
            val raw = when (preset) {
                AmbientSoundPreset.WHITE -> white * 0.22f
                AmbientSoundPreset.PINK -> {
                    p0 = 0.99886f * p0 + white * 0.0555179f
                    p1 = 0.99332f * p1 + white * 0.0750759f
                    p2 = 0.96900f * p2 + white * 0.1538520f
                    p3 = 0.86650f * p3 + white * 0.3104856f
                    p4 = 0.55000f * p4 + white * 0.5329522f
                    p5 = -0.7616f * p5 - white * 0.0168980f
                    val pink = p0 + p1 + p2 + p3 + p4 + p5 + p6 + white * 0.5362f
                    p6 = white * 0.115926f
                    pink * 0.11f
                }
                AmbientSoundPreset.BROWN -> {
                    brown = (brown + 0.02f * white) / 1.02f
                    brown * 2.8f
                }
                AmbientSoundPreset.OFF -> 0f
            }

            val fade = when {
                index < fadeSamples -> index.toFloat() / fadeSamples
                index >= samples.size - fadeSamples ->
                    (samples.lastIndex - index).toFloat() / fadeSamples
                else -> 1f
            }.coerceIn(0f, 1f)

            samples[index] = (raw * fade * Short.MAX_VALUE)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return samples
    }
}
