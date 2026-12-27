package dev.jon.hyprtube.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import dev.jon.hyprtube.model.EqualizerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class HyprEqualizerAudioProcessorTest {

    private fun generateStereoSine16(freqHz: Double, sampleRate: Int, frames: Int, amp: Double = 0.5): ByteBuffer {
        val buf = ByteBuffer.allocate(frames * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRate) * amp * Short.MAX_VALUE).toInt().toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        return buf
    }

    private fun extractLeftChannel16(buf: ByteBuffer): DoubleArray {
        val dup = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frames = dup.remaining() / 4
        val left = DoubleArray(frames)
        for (i in 0 until frames) {
            left[i] = dup.short.toDouble() / 32768.0
            dup.short // skip right
        }
        return left
    }

    private fun rms(samples: DoubleArray, start: Int = 2048): Double {
        val from = start.coerceAtMost(samples.size / 2)
        var sumSq = 0.0
        var count = 0
        for (i in from until samples.size) {
            sumSq += samples[i] * samples[i]
            count++
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    /**
     * Computes Total Harmonic Distortion (THD) of a steady-state sine tone using exact DFT bins
     * at harmonics 2f..5f relative to fundamental f. A clean linear EQ + lookahead limiter
     * should keep THD well below 1% (vs >25% with a distorting static waveshaper!).
     */
    private fun computeThdPercent(samples: DoubleArray, freqHz: Double, sampleRate: Int, start: Int = 4096): Double {
        val n = samples.size - start
        fun toneMagnitude(targetFreq: Double): Double {
            var re = 0.0
            var im = 0.0
            val step = 2.0 * PI * targetFreq / sampleRate
            for (i in 0 until n) {
                // Hann window to avoid spectral leakage
                val w = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
                val x = samples[start + i] * w
                val phase = step * i
                re += x * cos(phase)
                im -= x * sin(phase)
            }
            return hypot(re, im)
        }

        val f1 = toneMagnitude(freqHz).coerceAtLeast(1e-12)
        var harmSq = 0.0
        for (k in 2..5) {
            if (freqHz * k < sampleRate * 0.45) {
                val fk = toneMagnitude(freqHz * k)
                harmSq += fk * fk
            }
        }
        return (sqrt(harmSq) / f1) * 100.0
    }

    @Test
    fun `disabled equalizer and Modo Normal are bit-exact passthrough`() {
        val proc = HyprEqualizerAudioProcessor()
        val fmt = AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        assertEquals(fmt, proc.configure(fmt))

        // 1. Disabled
        proc.updateParameters(enabled = false, bandsDb = List(10) { 12 }, bassBoost = 100)
        proc.flush()
        val input1 = generateStereoSine16(1000.0, 48_000, 2048, amp = 0.6)
        val expected1 = input1.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        proc.queueInput(input1)
        val out1 = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(expected1.remaining(), out1.remaining())
        while (expected1.hasRemaining()) assertEquals(expected1.short, out1.short)

        // 2. Modo Normal (enabled = true, all 0 dB, bass 0%)
        val normal = EqualizerConfig().selectProfile(EqualizerConfig.PRESET_NORMAL_ID)
        proc.updateParameters(normal)
        proc.flush()
        val input2 = generateStereoSine16(440.0, 48_000, 2048, amp = 0.6)
        val expected2 = input2.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        proc.queueInput(input2)
        val out2 = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(expected2.remaining(), out2.remaining())
        while (expected2.hasRemaining()) assertEquals(expected2.short, out2.short)
    }

    @Test
    fun `all built-in presets and extreme bass boost produce ultra-low harmonic distortion and zero clipping`() {
        val sr = 48_000
        val frames = 12_288
        val fmt = AudioFormat(sr, 2, C.ENCODING_PCM_16BIT)

        val configs = listOf(
            "AirPods" to EqualizerConfig().selectProfile(EqualizerConfig.PRESET_AIRPODS_ID),
            "Audifonos QKZ" to EqualizerConfig().selectProfile(EqualizerConfig.PRESET_EARPHONES_ID),
            "Parlante BT" to EqualizerConfig().selectProfile(EqualizerConfig.PRESET_BT_SPEAKER_ID),
            "Extreme +12dB + 100% Bass" to EqualizerConfig(
                enabled = true,
                bandsDb = listOf(12, 12, 10, 0, 0, 0, 0, 6, 8, 10),
                bassBoost = 100,
            ),
        )

        for ((label, cfg) in configs) {
            val proc = HyprEqualizerAudioProcessor()
            proc.configure(fmt)
            proc.updateParameters(cfg)
            proc.flush()

            // Test high-level 100 Hz bass signal (0.85 full-scale, typical modern trap/pop mastering!)
            proc.queueInput(generateStereoSine16(100.0, sr, frames, amp = 0.85))
            val left = extractLeftChannel16(proc.output)

            var maxPeak = 0.0
            for (s in left) {
                assertTrue("$label emitted non-finite sample", s.isFinite())
                if (abs(s) > maxPeak) maxPeak = abs(s)
            }
            assertTrue("$label exceeded safe ceiling: maxPeak=$maxPeak", maxPeak <= 0.96)

            val thd = computeThdPercent(left, 100.0, sr, start = 4096)
            assertTrue(
                "$label had excessive THD ($thd%) — audio would sound distorted!",
                thd < 1.0,
            )
        }
    }

    @Test
    fun `64-bit low frequency 31Hz filter stays clean and stable at 48kHz`() {
        val sr = 48_000
        val frames = 16_384
        val proc = HyprEqualizerAudioProcessor()
        proc.configure(AudioFormat(sr, 2, C.ENCODING_PCM_16BIT))
        proc.updateParameters(enabled = true, bandsDb = listOf(12, 0, 0, 0, 0, 0, 0, 0, 0, 0), bassBoost = 0)
        proc.flush()

        proc.queueInput(generateStereoSine16(31.0, sr, frames, amp = 0.25))
        val left = extractLeftChannel16(proc.output)
        val thd = computeThdPercent(left, 31.0, sr, start = 6144)
        assertTrue("31 Hz +12 dB filter THD too high ($thd%)", thd < 0.5)
        assertTrue("31 Hz filter produced silence", rms(left, start = 6144) > 0.1)
    }

    @Test
    fun `acoustic profile frequency responses match their intended target shapes`() {
        val sr = 48_000
        val frames = 10_240
        val fmt = AudioFormat(sr, 2, C.ENCODING_PCM_16BIT)

        fun measureRms(cfg: EqualizerConfig, freqHz: Double): Double {
            val proc = HyprEqualizerAudioProcessor()
            proc.configure(fmt)
            proc.updateParameters(cfg)
            proc.flush()
            proc.queueInput(generateStereoSine16(freqHz, sr, frames, amp = 0.20))
            return rms(extractLeftChannel16(proc.output), start = 3072)
        }

        // QKZ preset cuts muddy 125 Hz relative to vocal 1 kHz
        val qkz = EqualizerConfig().selectProfile(EqualizerConfig.PRESET_EARPHONES_ID)
        val qkz125 = measureRms(qkz, 125.0)
        val qkz1k = measureRms(qkz, 1000.0)
        assertTrue("QKZ preset should boost 1kHz ($qkz1k) over muddy 125Hz ($qkz125)", qkz1k > qkz125 * 1.4)

        // Bluetooth Speaker preset cuts wasteful 31 Hz relative to punchy 63 Hz kick
        val bt = EqualizerConfig().selectProfile(EqualizerConfig.PRESET_BT_SPEAKER_ID)
        val bt63 = measureRms(bt, 63.0)
        val bt250 = measureRms(bt, 250.0)
        assertTrue("BT speaker preset should emphasize 63Hz punch ($bt63) over boxy 250Hz ($bt250)", bt63 > bt250 * 1.4)

        // AirPods preset enhances sub-bass 40 Hz over 250 Hz thickness
        val airpods = EqualizerConfig().selectProfile(EqualizerConfig.PRESET_AIRPODS_ID)
        val ap40 = measureRms(airpods, 40.0)
        val ap250 = measureRms(airpods, 250.0)
        assertTrue("AirPods preset should lift 40Hz sub-bass ($ap40) over 250Hz ($ap250)", ap40 > ap250 * 1.3)
    }

    @Test
    fun `float PCM encoding and live preset switching stay finite and click-free`() {
        val sr = 48_000
        val proc = HyprEqualizerAudioProcessor()
        val fmt = AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT)
        assertEquals(fmt, proc.configure(fmt))

        proc.updateParameters(EqualizerConfig().selectProfile(EqualizerConfig.PRESET_AIRPODS_ID))
        proc.flush()

        val frames = 2048
        fun makeFloatChunk(startFrame: Int): ByteBuffer {
            val buf = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val s = (sin(2.0 * PI * 440.0 * (startFrame + i) / sr) * 0.5).toFloat()
                buf.putFloat(s)
                buf.putFloat(s)
            }
            buf.flip()
            return buf
        }

        proc.queueInput(makeFloatChunk(0))
        val out1 = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        var lastL = 0f
        while (out1.hasRemaining()) {
            lastL = out1.float
            out1.float
        }

        // Switch mid-stream to Parlante Bluetooth without flushing
        proc.updateParameters(EqualizerConfig().selectProfile(EqualizerConfig.PRESET_BT_SPEAKER_ID))
        proc.queueInput(makeFloatChunk(frames))
        val out2 = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        var maxJump = 0f
        var prev = lastL
        while (out2.hasRemaining()) {
            val cur = out2.float
            out2.float
            assertTrue("Float sample must be finite and within [-1, 1], got $cur", cur.isFinite() && cur in -1f..1f)
            val jump = abs(cur - prev)
            if (jump > maxJump) maxJump = jump
            prev = cur
        }
        assertTrue("Detected audible click/pop jump ($maxJump) on live preset switch", maxJump < 0.20f)
    }
}
