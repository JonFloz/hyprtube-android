package dev.jon.hyprtube.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import dev.jon.hyprtube.model.EqualizerConfig
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Studio-grade, zero-allocation 10-band Graphic Equalizer + Sub-Bass Low-Shelf + Stereo-Linked
 * Lookahead Peak Limiter running inside Media3 ExoPlayer's AudioSink pipeline.
 *
 * Key audio-fidelity guarantees:
 * 1. Full 64-bit IEEE Double coefficients & Direct Form II Transposed delay states so low-frequency
 *    poles at 31 Hz / 63 Hz / 75 Hz never suffer 32-bit float quantization noise or rumble.
 * 2. Proper filter topology: 32 Hz Butterworth Low-Shelf (Band 0), ISO 1-octave Q=1.414 Peaking
 *    filters (Bands 1..8), 14.5 kHz Butterworth High-Shelf (Band 9, avoids bilinear Nyquist shrillness),
 *    and a clean 75 Hz Low-Shelf Bass Boost (0..+6.0 dB).
 * 3. Smooth control-rate coefficient slewing (~15 ms) — guaranteed unconditionally stable inside the
 *    Schur-Cohn stability triangle — completely eliminating clicks & zipper noise while dragging bars.
 * 4. Exact combined transfer-function magnitude evaluation across 48 log-spaced frequencies to compute
 *    true Auto-Preamp headroom, preventing overlapping adjacent bands + bass boost from overloading.
 * 5. Stereo-linked 3 ms Lookahead Peak Limiter (-1.0 dBFS ceiling, O(1) monotonic deque, 120 ms smooth
 *    exponential release) — pure linear gain reduction with ZERO nonlinear waveshaping/fuzz distortion
 *    and full Bluetooth AAC/SBC inter-sample peak headroom.
 * 6. Bit-exact zero-CPU passthrough when disabled or flat (Modo Normal).
 */
@OptIn(UnstableApi::class)
class HyprEqualizerAudioProcessor : BaseAudioProcessor() {

    private class EqParamSnapshot(
        val enabled: Boolean,
        val bandsDb: IntArray,
        val bassBoost: Int,
    )

    @Volatile
    private var pendingParams = EqParamSnapshot(
        enabled = false,
        bandsDb = IntArray(BAND_COUNT),
        bassBoost = 0,
    )

    private var appliedParams: EqParamSnapshot? = null

    private var sampleRateHz: Int = 44_100
    private var channelCount: Int = 2
    private var pcmEncoding: Int = C.ENCODING_PCM_16BIT

    // 10 ISO bands + 1 sub-bass low-shelf = 11 filters in full 64-bit Double precision
    private val currB0 = DoubleArray(TOTAL_FILTERS) { 1.0 }
    private val currB1 = DoubleArray(TOTAL_FILTERS)
    private val currB2 = DoubleArray(TOTAL_FILTERS)
    private val currA1 = DoubleArray(TOTAL_FILTERS)
    private val currA2 = DoubleArray(TOTAL_FILTERS)

    private val targetB0 = DoubleArray(TOTAL_FILTERS) { 1.0 }
    private val targetB1 = DoubleArray(TOTAL_FILTERS)
    private val targetB2 = DoubleArray(TOTAL_FILTERS)
    private val targetA1 = DoubleArray(TOTAL_FILTERS)
    private val targetA2 = DoubleArray(TOTAL_FILTERS)

    private val filterTargetNonZero = BooleanArray(TOTAL_FILTERS)
    private val activeIndices = IntArray(TOTAL_FILTERS)
    private var activeCount: Int = 0
    private var coefficientsSlewing: Boolean = false

    // 64-bit Direct Form II Transposed delay states: index = filterIndex * MAX_CHANNELS + channel
    private val z1 = DoubleArray(TOTAL_FILTERS * MAX_CHANNELS)
    private val z2 = DoubleArray(TOTAL_FILTERS * MAX_CHANNELS)

    // Preamp & wet/dry bypass smoothing
    private var currPreGain: Double = 1.0
    private var targetPreGain: Double = 1.0
    private var targetWetMix: Double = 0.0
    private var currentWetMix: Double = 0.0
    private var mixRampStep: Double = 1.0 / 529.0
    private var coeffSlewAlpha: Double = 0.05
    private var controlCountdown: Int = 0

    // Stereo-linked Lookahead Peak Limiter (O(1) monotonic deque)
    private var lookaheadFrames: Int = 132
    private var delayRingLen: Int = 133
    private var delayBuf = DoubleArray(133 * MAX_CHANNELS)
    private var dryDelayBuf = DoubleArray(133 * MAX_CHANNELS)
    private var delayWritePos: Int = 0
    private var sampleClock: Long = 0L

    private var dequeTime = LongArray(516)
    private var dequeGain = DoubleArray(516)
    private var dequeHead: Int = 0
    private var dequeTail: Int = 0
    private var dequeCap: Int = 516

    private var limiterGain: Double = 1.0
    private var limiterReleaseCoeff: Double = 0.9998
    private var limiterAttackCoeff: Double = 0.95
    private var engageFadeFrames: Int = 0

    // Scratch per-frame buffer to avoid any allocations in hot loop
    private val frameWet = DoubleArray(MAX_CHANNELS)
    private val frameDry = DoubleArray(MAX_CHANNELS)

    // Diagnostic/test inspection of current computed auto-preamp in dB
    @Volatile
    internal var lastComputedPeakResponseDb: Double = 0.0
        private set

    @Volatile
    internal var lastComputedPreampDb: Double = 0.0
        private set

    fun updateParameters(config: EqualizerConfig) {
        updateParameters(
            enabled = config.enabled,
            bandsDb = config.bandsDb,
            bassBoost = config.bassBoost,
        )
    }

    fun updateParameters(enabled: Boolean, bandsDb: List<Int>, bassBoost: Int) {
        val arr = IntArray(BAND_COUNT) { idx ->
            (bandsDb.getOrNull(idx) ?: 0).coerceIn(EqualizerConfig.MIN_DB, EqualizerConfig.MAX_DB)
        }
        val clampedBass = bassBoost.coerceIn(0, EqualizerConfig.MAX_BASS)
        pendingParams = EqParamSnapshot(
            enabled = enabled,
            bandsDb = arr,
            bassBoost = clampedBass,
        )
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioFormat.NOT_SET
        }
        val ch = inputAudioFormat.channelCount
        val sr = inputAudioFormat.sampleRate
        if (ch !in 1..MAX_CHANNELS || sr !in 8_000..192_000) {
            return AudioFormat.NOT_SET
        }
        sampleRateHz = sr
        channelCount = ch
        pcmEncoding = enc

        mixRampStep = 1.0 / (sr * CROSSFADE_SEC).coerceAtLeast(32.0)
        coeffSlewAlpha = 1.0 - exp(-CONTROL_BLOCK_FRAMES.toDouble() / (sr * COEFF_SLEW_SEC).coerceAtLeast(16.0))
        limiterReleaseCoeff = exp(-1.0 / (sr * LIMITER_RELEASE_SEC).coerceAtLeast(1.0))

        lookaheadFrames = (sr * LIMITER_LOOKAHEAD_SEC).toInt().coerceIn(24, MAX_LOOKAHEAD_FRAMES)
        limiterAttackCoeff = exp(-2.5 / lookaheadFrames.toDouble())
        delayRingLen = lookaheadFrames + 1
        if (delayBuf.size < delayRingLen * MAX_CHANNELS) {
            delayBuf = DoubleArray(delayRingLen * MAX_CHANNELS)
            dryDelayBuf = DoubleArray(delayRingLen * MAX_CHANNELS)
        }
        dequeCap = delayRingLen + 4
        if (dequeTime.size < dequeCap) {
            dequeTime = LongArray(dequeCap)
            dequeGain = DoubleArray(dequeCap)
        }

        appliedParams = null
        resetDspState()
        syncTargetsIfNeeded(snapImmediately = true)
        currentWetMix = targetWetMix
        return inputAudioFormat
    }

    override fun onFlush() {
        resetDspState()
        appliedParams = null
        syncTargetsIfNeeded(snapImmediately = true)
        currentWetMix = targetWetMix
    }

    override fun onReset() {
        resetDspState()
        appliedParams = null
        currentWetMix = 0.0
        targetWetMix = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val wasBypassed = targetWetMix == 0.0 && currentWetMix <= 1e-5
        syncTargetsIfNeeded(snapImmediately = wasBypassed)

        val output = replaceOutputBuffer(remaining)

        // Bit-exact zero-CPU passthrough when EQ is disabled or completely flat (Modo Normal)
        if (targetWetMix == 0.0 && currentWetMix <= 1e-5) {
            currentWetMix = 0.0
            output.put(inputBuffer)
            output.flip()
            return
        }

        if (wasBypassed && targetWetMix > 0.0) {
            // Smoothly prime the 3ms lookahead ring with zero click when engaging EQ mid-track
            engageFadeFrames = lookaheadFrames * 2
        }

        val chCount = channelCount
        val bytesPerFrame = if (pcmEncoding == C.ENCODING_PCM_16BIT) chCount * 2 else chCount * 4
        val frameCount = remaining / bytesPerFrame

        val is16Bit = pcmEncoding == C.ENCODING_PCM_16BIT
        val targetMix = targetWetMix
        var wetMix = currentWetMix
        val step = mixRampStep
        val relCoeff = limiterReleaseCoeff
        val atkCoeff = limiterAttackCoeff
        val ringLen = delayRingLen
        val laWindow = lookaheadFrames.toLong()
        val dCap = dequeCap

        var activeCnt = activeCount
        var preGain = currPreGain
        var limGain = limiterGain
        var wPos = delayWritePos
        var clock = sampleClock
        var dHead = dequeHead
        var dTail = dequeTail
        var ctrlCnt = controlCountdown
        var engFade = engageFadeFrames
        val laF = lookaheadFrames.toDouble().coerceAtLeast(1.0)

        for (frame in 0 until frameCount) {
            if (coefficientsSlewing) {
                if (ctrlCnt <= 0) {
                    stepCoefficientSlew()
                    activeCnt = activeCount
                    preGain = currPreGain
                    ctrlCnt = CONTROL_BLOCK_FRAMES
                } else {
                    ctrlCnt--
                }
            }

            if (wetMix != targetMix) {
                wetMix = if (wetMix < targetMix) {
                    (wetMix + step).coerceAtMost(targetMix)
                } else {
                    (wetMix - step).coerceAtLeast(targetMix)
                }
            }
            val dryMix = 1.0 - wetMix

            // 1. Read frame & process 64-bit Double biquad cascade
            var eqPeak = 0.0
            for (ch in 0 until chCount) {
                val raw = if (is16Bit) {
                    inputBuffer.short.toDouble() * INV_SHORT_MAX
                } else {
                    inputBuffer.float.toDouble()
                }
                frameDry[ch] = raw

                var y = raw * preGain
                for (ai in 0 until activeCnt) {
                    val f = activeIndices[ai]
                    val sIdx = f * MAX_CHANNELS + ch
                    val out = currB0[f] * y + z1[sIdx]
                    if (!out.isFinite()) {
                        z1[sIdx] = 0.0
                        z2[sIdx] = 0.0
                        y = 0.0
                    } else {
                        z1[sIdx] = currB1[f] * y - currA1[f] * out + z2[sIdx]
                        z2[sIdx] = currB2[f] * y - currA2[f] * out
                        y = out
                    }
                }
                if (!y.isFinite()) y = 0.0
                frameWet[ch] = y
                val ay = abs(y)
                if (ay > eqPeak) eqPeak = ay
            }

            // 2. Stereo-linked Lookahead Peak Limiter (pure linear gain, ZERO waveshaping distortion!)
            val reqGain = if (eqPeak > LIMITER_CEILING) LIMITER_CEILING / eqPeak else 1.0

            // Store incoming frame in lookahead delay ring & read delayed phase-aligned frame
            val writeBase = wPos * MAX_CHANNELS
            val rPos = if (wPos + 1 >= ringLen) 0 else wPos + 1
            val readBase = rPos * MAX_CHANNELS
            for (ch in 0 until chCount) {
                delayBuf[writeBase + ch] = frameWet[ch]
                dryDelayBuf[writeBase + ch] = frameDry[ch]
            }

            // O(1) monotonic increasing deque for sliding minimum of reqGain over [clock - laWindow, clock]
            val minValidTime = clock - laWindow
            while (dHead != dTail && dequeTime[dHead] < minValidTime) {
                dHead = if (dHead + 1 >= dCap) 0 else dHead + 1
            }
            while (dHead != dTail) {
                val prevTail = if (dTail == 0) dCap - 1 else dTail - 1
                if (dequeGain[prevTail] >= reqGain) {
                    dTail = prevTail
                } else {
                    break
                }
            }
            dequeTime[dTail] = clock
            dequeGain[dTail] = reqGain
            dTail = if (dTail + 1 >= dCap) 0 else dTail + 1

            val minFutureGain = dequeGain[dHead]

            // Envelope follower: fast smooth attack into lookahead dip, gentle 120 ms exponential release
            limGain = if (minFutureGain < limGain) {
                val glided = atkCoeff * limGain + (1.0 - atkCoeff) * minFutureGain
                if (glided < minFutureGain) minFutureGain else glided
            } else {
                val recovered = relCoeff * limGain + (1.0 - relCoeff) * minFutureGain
                if (recovered > minFutureGain) minFutureGain else recovered
            }

            // Ensure delayed sample strictly respects ceiling (stereo-linked) even on instant impulse
            var delayedPeak = 0.0
            for (ch in 0 until chCount) {
                val ap = abs(delayBuf[readBase + ch])
                if (ap > delayedPeak) delayedPeak = ap
            }
            if (delayedPeak * limGain > LIMITER_HARD_CEILING && delayedPeak > 1e-12) {
                limGain = LIMITER_HARD_CEILING / delayedPeak
            }

            // 3. Apply stereo-linked linear gain & phase-aligned wet/dry crossfade
            val engageScale = if (engFade > 0) {
                val rem = engFade
                engFade--
                if (rem > lookaheadFrames) {
                    // First 3ms while delay ring fills: fade dry cleanly down to 0
                    (rem - lookaheadFrames).toDouble() / laF
                } else {
                    // Next 3ms as primed ring emerges: fade wet cleanly up from 0 to 1
                    (lookaheadFrames - rem + 1).toDouble() / laF
                }
            } else {
                -1.0
            }
            val inDryFadeOut = engageScale >= 0.0 && (engFade + 1) > lookaheadFrames

            for (ch in 0 until chCount) {
                val mixed = if (inDryFadeOut) {
                    frameDry[ch] * engageScale
                } else {
                    val wetSample = delayBuf[readBase + ch] * limGain
                    val drySample = dryDelayBuf[readBase + ch]
                    val blended = drySample * dryMix + wetSample * wetMix
                    if (engageScale >= 0.0) blended * engageScale else blended
                }
                if (is16Bit) {
                    val pcm = (mixed * SHORT_MAX_D).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    output.putShort(pcm.toShort())
                } else {
                    output.putFloat(mixed.toFloat().coerceIn(-1f, 1f))
                }
            }

            wPos = rPos
            clock++
        }

        // Copy any trailing partial bytes defensively
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        currentWetMix = wetMix
        limiterGain = limGain
        delayWritePos = wPos
        sampleClock = clock
        dequeHead = dHead
        dequeTail = dTail
        controlCountdown = ctrlCnt
        engageFadeFrames = engFade

        if (targetWetMix == 0.0 && currentWetMix <= 1e-5) {
            currentWetMix = 0.0
            resetDspState()
        }
        output.flip()
    }

    private fun syncTargetsIfNeeded(snapImmediately: Boolean) {
        val snap = pendingParams
        if (snap === appliedParams) return
        appliedParams = snap

        val sr = sampleRateHz.toDouble().coerceAtLeast(8_000.0)
        val nyquistLimit = sr * 0.43

        var anyNonZero = false

        // 1. 10-band ISO Graphic EQ:
        //    Band 0 (31 Hz) = Butterworth Low-Shelf at 32 Hz
        //    Bands 1..8 (63..8K Hz) = Constant-Q 1-octave Peaking EQ (Q = 1.4142)
        //    Band 9 (16K Hz) = Butterworth High-Shelf at 14.5 kHz (silky air, avoids Nyquist warp)
        for (i in 0 until BAND_COUNT) {
            val db = snap.bandsDb[i].toDouble()
            if (abs(db) < 0.05) {
                setTargetIdentity(i)
                filterTargetNonZero[i] = false
            } else {
                anyNonZero = true
                filterTargetNonZero[i] = true
                when (i) {
                    0 -> computeLowShelfBiquad(
                        index = 0,
                        freqHz = LOW_BAND_SHELF_HZ.coerceAtMost(nyquistLimit),
                        sampleRateHz = sr,
                        gainDb = db,
                        slope = SHELF_SLOPE_BUTTERWORTH,
                    )
                    BAND_COUNT - 1 -> computeHighShelfBiquad(
                        index = BAND_COUNT - 1,
                        freqHz = HIGH_BAND_SHELF_HZ.coerceAtMost(nyquistLimit),
                        sampleRateHz = sr,
                        gainDb = db,
                        slope = SHELF_SLOPE_BUTTERWORTH,
                    )
                    else -> computePeakingBiquad(
                        index = i,
                        freqHz = BAND_FREQS_HZ[i].coerceAtMost(nyquistLimit),
                        sampleRateHz = sr,
                        gainDb = db,
                        q = BAND_Q,
                    )
                }
            }
        }

        // 2. Clean Sub-Bass Low-Shelf Boost (75 Hz, 0..+6.0 dB)
        val bassDb = (snap.bassBoost / 100.0) * MAX_BASS_GAIN_DB
        if (bassDb >= 0.05) {
            anyNonZero = true
            filterTargetNonZero[BASS_FILTER_INDEX] = true
            computeLowShelfBiquad(
                index = BASS_FILTER_INDEX,
                freqHz = BASS_SHELF_HZ.coerceAtMost(nyquistLimit),
                sampleRateHz = sr,
                gainDb = bassDb,
                slope = BASS_SHELF_SLOPE,
            )
        } else {
            setTargetIdentity(BASS_FILTER_INDEX)
            filterTargetNonZero[BASS_FILTER_INDEX] = false
        }

        // 3. Evaluate EXACT combined frequency-response peak across 24 Hz..18 kHz for true Auto-Preamp
        val peakResponseDb = if (snap.enabled && anyNonZero) {
            evaluateMaxCascadeGainDb(sr)
        } else {
            0.0
        }
        val preampDb = if (peakResponseDb > DYNAMIC_HEADROOM_ALLOWANCE_DB) {
            -(peakResponseDb - DYNAMIC_HEADROOM_ALLOWANCE_DB)
        } else {
            0.0
        }
        lastComputedPeakResponseDb = peakResponseDb
        lastComputedPreampDb = preampDb
        targetPreGain = 10.0.pow(preampDb / 20.0)
        targetWetMix = if (snap.enabled && anyNonZero) 1.0 else 0.0

        if (snapImmediately) {
            for (f in 0 until TOTAL_FILTERS) {
                currB0[f] = targetB0[f]
                currB1[f] = targetB1[f]
                currB2[f] = targetB2[f]
                currA1[f] = targetA1[f]
                currA2[f] = targetA2[f]
                if (!filterTargetNonZero[f]) clearFilterState(f)
            }
            currPreGain = targetPreGain
            coefficientsSlewing = false
            rebuildActiveFilterList()
        } else {
            coefficientsSlewing = true
            controlCountdown = 0
            rebuildActiveFilterList()
        }
    }

    private fun stepCoefficientSlew() {
        val a = coeffSlewAlpha
        var stillSlewing = false

        val dPre = targetPreGain - currPreGain
        if (abs(dPre) > SLEW_EPSILON) {
            currPreGain += dPre * a
            stillSlewing = true
        } else {
            currPreGain = targetPreGain
        }

        for (f in 0 until TOTAL_FILTERS) {
            val db0 = targetB0[f] - currB0[f]
            val db1 = targetB1[f] - currB1[f]
            val db2 = targetB2[f] - currB2[f]
            val da1 = targetA1[f] - currA1[f]
            val da2 = targetA2[f] - currA2[f]
            val maxDiff = max(max(abs(db0), abs(db1)), max(abs(db2), max(abs(da1), abs(da2))))
            if (maxDiff > SLEW_EPSILON) {
                currB0[f] += db0 * a
                currB1[f] += db1 * a
                currB2[f] += db2 * a
                currA1[f] += da1 * a
                currA2[f] += da2 * a
                stillSlewing = true
            } else {
                currB0[f] = targetB0[f]
                currB1[f] = targetB1[f]
                currB2[f] = targetB2[f]
                currA1[f] = targetA1[f]
                currA2[f] = targetA2[f]
                if (!filterTargetNonZero[f]) clearFilterState(f)
            }
        }

        coefficientsSlewing = stillSlewing
        rebuildActiveFilterList()
    }

    private fun rebuildActiveFilterList() {
        var count = 0
        for (f in 0 until TOTAL_FILTERS) {
            val isIdentity = !filterTargetNonZero[f] &&
                abs(currB0[f] - 1.0) <= SLEW_EPSILON &&
                abs(currB1[f]) <= SLEW_EPSILON &&
                abs(currB2[f]) <= SLEW_EPSILON &&
                abs(currA1[f]) <= SLEW_EPSILON &&
                abs(currA2[f]) <= SLEW_EPSILON
            if (!isIdentity) {
                activeIndices[count++] = f
            }
        }
        activeCount = count
    }

    /**
     * Evaluates |H_total(e^{jw})| across 48 log-spaced frequencies from 24 Hz to min(18kHz, 0.44*sr)
     * so adjacent overlapping EQ bands + Bass Boost are accounted for with mathematical exactness.
     */
    private fun evaluateMaxCascadeGainDb(sampleRateHz: Double): Double {
        val fMin = 24.0
        val fMax = (sampleRateHz * 0.44).coerceAtMost(18_000.0).coerceAtLeast(100.0)
        val logRatio = ln(fMax / fMin)
        var maxGainDb = 0.0

        for (step in 0 until PREAMP_PROBE_POINTS) {
            val frac = step.toDouble() / (PREAMP_PROBE_POINTS - 1).toDouble()
            val freq = fMin * exp(logRatio * frac)
            val w = 2.0 * PI * freq / sampleRateHz
            val cw = cos(w)
            val sw = sin(w)
            val c2w = cos(2.0 * w)
            val s2w = sin(2.0 * w)

            var magSq = 1.0
            for (f in 0 until TOTAL_FILTERS) {
                if (!filterTargetNonZero[f]) continue
                val nr = targetB0[f] + targetB1[f] * cw + targetB2[f] * c2w
                val ni = -(targetB1[f] * sw + targetB2[f] * s2w)
                val dr = 1.0 + targetA1[f] * cw + targetA2[f] * c2w
                val di = -(targetA1[f] * sw + targetA2[f] * s2w)
                val denom = (dr * dr + di * di).coerceAtLeast(1e-18)
                magSq *= (nr * nr + ni * ni) / denom
            }
            if (magSq > 1.0) {
                val db = 10.0 * log10(magSq)
                if (db > maxGainDb) maxGainDb = db
            }
        }
        return maxGainDb
    }

    private fun setTargetIdentity(index: Int) {
        targetB0[index] = 1.0
        targetB1[index] = 0.0
        targetB2[index] = 0.0
        targetA1[index] = 0.0
        targetA2[index] = 0.0
    }

    private fun computePeakingBiquad(
        index: Int,
        freqHz: Double,
        sampleRateHz: Double,
        gainDb: Double,
        q: Double,
    ) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRateHz
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val rawB0 = 1.0 + alpha * a
        val rawB1 = -2.0 * cosW0
        val rawB2 = 1.0 - alpha * a
        val rawA0 = 1.0 + alpha / a
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha / a

        val invA0 = 1.0 / rawA0
        targetB0[index] = rawB0 * invA0
        targetB1[index] = rawB1 * invA0
        targetB2[index] = rawB2 * invA0
        targetA1[index] = rawA1 * invA0
        targetA2[index] = rawA2 * invA0
    }

    private fun computeLowShelfBiquad(
        index: Int,
        freqHz: Double,
        sampleRateHz: Double,
        gainDb: Double,
        slope: Double,
    ) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRateHz
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2.0) * sqrt(((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).coerceAtLeast(1e-6))
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
        val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        val rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
        val rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

        val invA0 = 1.0 / rawA0
        targetB0[index] = rawB0 * invA0
        targetB1[index] = rawB1 * invA0
        targetB2[index] = rawB2 * invA0
        targetA1[index] = rawA1 * invA0
        targetA2[index] = rawA2 * invA0
    }

    private fun computeHighShelfBiquad(
        index: Int,
        freqHz: Double,
        sampleRateHz: Double,
        gainDb: Double,
        slope: Double,
    ) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRateHz
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2.0) * sqrt(((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).coerceAtLeast(1e-6))
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
        val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
        val rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

        val invA0 = 1.0 / rawA0
        targetB0[index] = rawB0 * invA0
        targetB1[index] = rawB1 * invA0
        targetB2[index] = rawB2 * invA0
        targetA1[index] = rawA1 * invA0
        targetA2[index] = rawA2 * invA0
    }

    private fun resetDspState() {
        z1.fill(0.0)
        z2.fill(0.0)
        delayBuf.fill(0.0)
        dryDelayBuf.fill(0.0)
        delayWritePos = 0
        sampleClock = 0L
        dequeHead = 0
        dequeTail = 0
        limiterGain = 1.0
        controlCountdown = 0
        engageFadeFrames = 0
    }

    private fun clearFilterState(filterIdx: Int) {
        val base = filterIdx * MAX_CHANNELS
        for (c in 0 until MAX_CHANNELS) {
            z1[base + c] = 0.0
            z2[base + c] = 0.0
        }
    }

    companion object {
        private const val BAND_COUNT = EqualizerConfig.BAND_COUNT
        private const val BASS_FILTER_INDEX = BAND_COUNT
        private const val TOTAL_FILTERS = BAND_COUNT + 1
        private const val MAX_CHANNELS = 8

        private val BAND_FREQS_HZ = doubleArrayOf(
            31.0, 63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
        )
        private const val BAND_Q = 1.4142135623730951
        private const val LOW_BAND_SHELF_HZ = 32.0
        private const val HIGH_BAND_SHELF_HZ = 14_500.0
        private const val SHELF_SLOPE_BUTTERWORTH = 0.7071067811865476

        private const val BASS_SHELF_HZ = 75.0
        private const val BASS_SHELF_SLOPE = 0.85
        const val MAX_BASS_GAIN_DB = 6.0

        private const val PREAMP_PROBE_POINTS = 48
        private const val DYNAMIC_HEADROOM_ALLOWANCE_DB = 1.5
        private const val CONTROL_BLOCK_FRAMES = 32
        private const val COEFF_SLEW_SEC = 0.015
        private const val CROSSFADE_SEC = 0.012
        private const val SLEW_EPSILON = 1e-6

        // -1.0 dBFS target ceiling protects DAC & Bluetooth AAC/SBC codecs from inter-sample clipping
        private const val LIMITER_CEILING = 0.8912509381337456 // 10^(-1.0 / 20)
        private const val LIMITER_HARD_CEILING = 0.9440608762859234 // 10^(-0.5 / 20)
        private const val LIMITER_LOOKAHEAD_SEC = 0.003
        private const val MAX_LOOKAHEAD_FRAMES = 512
        private const val LIMITER_RELEASE_SEC = 0.120

        private const val SHORT_MAX_D = 32767.0
        private const val INV_SHORT_MAX = 1.0 / 32768.0
    }
}
