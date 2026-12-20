package com.valora.music.feature.sound

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.valora.music.feature.sound.dsp.ColourStage
import com.valora.music.feature.sound.dsp.DeepStage
import com.valora.music.feature.sound.dsp.EnvironmentStage
import com.valora.music.feature.sound.dsp.EqStage
import com.valora.music.feature.sound.dsp.LoudnessStage
import com.valora.music.playback.MoodBook
import com.valora.engine.mood.MoodMeter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * The app's own audio processing, one instance per player (FEATURES 15.0):
 * equalizer -> deep stage -> acoustic environment stage -> sound-style colour stage -> normalization with peak limiter.
 */
@UnstableApi
class SoundChain : BaseAudioProcessor() {
    private val eqStage = EqStage()
    private val deepStage = DeepStage()
    private val envStage = EnvironmentStage()
    private val colour = ColourStage()
    private val loud = LoudnessStage()

    private var work = FloatArray(0)
    private var float = false
    private var channels = 2

    @Volatile private var pendingStream: String? = null
    @Volatile private var pendingStreamSet = false
    private var mediaId: String? = null
    private var appliedGain = 0.0
    private var meter: MoodMeter? = null
    private var meterId: String? = null

    fun onStreamStart(id: String?) {
        pendingStream = id
        pendingStreamSet = true
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val ok =
            (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) &&
                inputAudioFormat.channelCount in 1..2 &&
                inputAudioFormat.sampleRate > 0
        return if (ok) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush() {
        val f = inputAudioFormat
        val continuing = endedBeforeFlush
        endedBeforeFlush = false
        if (f == AudioProcessor.AudioFormat.NOT_SET) {
            configured = false
            return
        }
        val isFloat = f.encoding == C.ENCODING_PCM_FLOAT
        val same = configured && f.channelCount == channels && isFloat == float && f.sampleRate == lastRate
        channels = f.channelCount
        float = isFloat
        if (!same) {
            lastRate = f.sampleRate
            configured = true
            eqStage.configure(f.sampleRate, channels)
            deepStage.configure(f.sampleRate, channels)
            envStage.configure(f.sampleRate, channels)
            colour.configure(f.sampleRate, channels)
            loud.configure(f.sampleRate, channels)
        } else if (!continuing) {
            eqStage.reset()
            deepStage.reset()
            envStage.reset()
            colour.reset()
            loud.reset()
        }
    }

    private var lastRate = 0
    private var configured = false
    private var endedBeforeFlush = false

    override fun onReset() {
        work = FloatArray(0)
        lastRate = 0
        configured = false
        endedBeforeFlush = false
        mediaId = null
        appliedGain = 0.0
        MoodBook.learn(meterId, meter)
        meter = null
        meterId = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (float) 4 else 2
        val samples = inputBuffer.remaining() / bytesPerSample
        if (samples == 0) return
        val frames = samples / channels
        if (work.size < samples) work = FloatArray(samples)
        val buf = work

        inputBuffer.order(ByteOrder.nativeOrder())
        if (float) {
            for (i in 0 until samples) buf[i] = inputBuffer.getFloat()
        } else {
            for (i in 0 until samples) buf[i] = inputBuffer.getShort() / 32768f
        }

        applySettings()
        meter?.let { m ->
            m.push(buf, frames, channels)
            if (m.full) {
                MoodBook.learn(meterId, m)
                meter = null
            }
        }
        eqStage.process(buf, frames)
        deepStage.process(buf, frames)
        envStage.process(buf, frames)
        colour.process(buf, frames)
        loud.process(buf, buf, frames)

        val out = replaceOutputBuffer(samples * bytesPerSample)
        if (float) {
            for (i in 0 until samples) out.putFloat(buf[i])
        } else {
            for (i in 0 until samples) out.putShort(toPcm16(buf[i]))
        }
        out.flip()
    }

    override fun onQueueEndOfStream() {
        endedBeforeFlush = true
    }

    private fun applySettings() {
        eqStage.update(SoundEngine.eq, SoundEngine.eqVersion)
        val style = SoundEngine.style
        deepStage.setEnabled(style.deep)
        envStage.setEnvironment(style.environment)
        colour.setTargets(style.reverb, style.lofi, style.pan8d)
        loud.enabled = SoundEngine.normalizationActive()
        if (pendingStreamSet) {
            pendingStreamSet = false
            mediaId = pendingStream
            appliedGain = SoundEngine.gainDb(mediaId)
            loud.startStream(appliedGain)
            MoodBook.learn(meterId, meter)
            val id = mediaId
            meterId = id
            meter = if (id != null && lastRate > 0 && !MoodBook.measured(id)) MoodMeter(lastRate) else null
        } else {
            val g = SoundEngine.gainDb(mediaId)
            if (g != appliedGain) {
                appliedGain = g
                loud.setGain(g)
            }
        }
    }

    private fun toPcm16(x: Float): Short {
        val v = (x * 32768f).roundToInt()
        return (if (v > 32767) 32767 else if (v < -32768) -32768 else v).toShort()
    }
}
