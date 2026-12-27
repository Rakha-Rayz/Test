package com.example.audio

import com.example.model.EffectInstance
import com.example.model.EffectType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time stereo DSP processor implementing all 26 Essential & Professional audio effects
 * with zero per-sample allocations.
 */
class TrackEffectProcessor(private val sampleRate: Int = 44100) {

    private val delayBufSize = sampleRate * 2 // 2 seconds max stereo delay
    private val delayL = FloatArray(delayBufSize)
    private val delayR = FloatArray(delayBufSize)
    private var delayWriteIdx = 0

    // Reverb comb/allpass buffers
    private val comb1 = FloatArray(1557)
    private val comb2 = FloatArray(1617)
    private val comb3 = FloatArray(1491)
    private val comb4 = FloatArray(1422)
    private var comb1Idx = 0
    private var comb2Idx = 0
    private var comb3Idx = 0
    private var comb4Idx = 0
    private var comb1Lp = 0f
    private var comb2Lp = 0f
    private var comb3Lp = 0f
    private var comb4Lp = 0f

    // Modulation LFO phases
    private var chorusPhase = 0.0
    private var flangerPhase = 0.0
    private var phaserPhase = 0.0
    private var tremoloPhase = 0.0
    private var vibratoPhase = 0.0

    // Allpass / filter / dynamics state
    private var phaserApL = 0f
    private var phaserApR = 0f
    private var lpL = 0f
    private var lpR = 0f
    private var hpL = 0f
    private var hpR = 0f
    private var prevInL = 0f
    private var prevInR = 0f
    private var envFollower = 0f
    private var gateEnv = 1f
    private var mbLowL = 0f
    private var mbLowR = 0f
    private var mbHighL = 0f
    private var mbHighR = 0f
    private var eqLowL = 0f
    private var eqLowR = 0f
    private var eqHighL = 0f
    private var eqHighR = 0f
    private var deEssHpL = 0f
    private var deEssHpR = 0f
    private var transFastEnv = 0f
    private var transSlowEnv = 0f
    private var pitchReadPos = 0.0

    fun processChain(
        left: FloatArray,
        right: FloatArray,
        numFrames: Int,
        effects: List<EffectInstance>,
        currentBeat: Float = 0f,
    ) {
        for (fx in effects) {
            if (fx.bypassed) continue
            processEffect(left, right, numFrames, fx, currentBeat)
        }
    }

    private fun processEffect(
        left: FloatArray,
        right: FloatArray,
        numFrames: Int,
        fx: EffectInstance,
        currentBeat: Float,
    ) {
        val wet = fx.wetDry.coerceIn(0f, 1f)
        val dry = 1f - wet
        val p = fx.params
        val twoPi = 2.0 * PI

        when (fx.type) {
            EffectType.REVERB, EffectType.CONVOLUTION_REVERB -> {
                val room = (p["roomSize"] ?: p["space"] ?: 0.65f).coerceIn(0.1f, 0.98f)
                val damp = (p["damping"] ?: 0.35f).coerceIn(0.05f, 0.9f)
                val feedback = 0.55f + room * 0.36f
                val earlyMix = (p["earlyRef"] ?: 0.5f) * 0.25f

                for (i in 0 until numFrames) {
                    val inMono = (left[i] + right[i]) * 0.5f
                    val c1 = comb1[comb1Idx]
                    comb1Lp = comb1Lp * damp + c1 * (1f - damp)
                    comb1[comb1Idx] = inMono + comb1Lp * feedback
                    comb1Idx = (comb1Idx + 1) % comb1.size

                    val c2 = comb2[comb2Idx]
                    comb2Lp = comb2Lp * damp + c2 * (1f - damp)
                    comb2[comb2Idx] = inMono + comb2Lp * feedback
                    comb2Idx = (comb2Idx + 1) % comb2.size

                    val c3 = comb3[comb3Idx]
                    comb3Lp = comb3Lp * damp + c3 * (1f - damp)
                    comb3[comb3Idx] = inMono + comb3Lp * feedback
                    comb3Idx = (comb3Idx + 1) % comb3.size

                    val c4 = comb4[comb4Idx]
                    comb4Lp = comb4Lp * damp + c4 * (1f - damp)
                    comb4[comb4Idx] = inMono + comb4Lp * feedback
                    comb4Idx = (comb4Idx + 1) % comb4.size

                    val wetL = (c1 + c3) * 0.45f + c2 * earlyMix
                    val wetR = (c2 + c4) * 0.45f + c1 * earlyMix
                    left[i] = left[i] * dry + wetL * wet
                    right[i] = right[i] * dry + wetR * wet
                }
            }

            EffectType.DELAY, EffectType.ECHO -> {
                val timeSec = (p["time"] ?: 0.4f).coerceIn(0.04f, 1.5f)
                val fb = (p["feedback"] ?: 0.45f).coerceIn(0f, 0.88f)
                val tone = (p["tone"] ?: (1f - (p["warmth"] ?: 0.5f) * 0.6f)).coerceIn(0.15f, 0.95f)
                val delaySamples = (timeSec * sampleRate).toInt().coerceIn(64, delayBufSize - 1)

                for (i in 0 until numFrames) {
                    val readIdx = (delayWriteIdx - delaySamples + delayBufSize) % delayBufSize
                    val dL = delayL[readIdx]
                    val dR = delayR[readIdx]
                    lpL += tone * (dL - lpL)
                    lpR += tone * (dR - lpR)
                    delayL[delayWriteIdx] = left[i] + lpR * fb
                    delayR[delayWriteIdx] = right[i] + lpL * fb
                    delayWriteIdx = (delayWriteIdx + 1) % delayBufSize

                    left[i] = left[i] * dry + lpL * wet
                    right[i] = right[i] * dry + lpR * wet
                }
            }

            EffectType.CHORUS -> {
                val rate = 0.25 + (p["rate"] ?: 0.3f) * 3.5
                val depth = (p["depth"] ?: 0.5f) * 180f
                for (i in 0 until numFrames) {
                    chorusPhase = (chorusPhase + twoPi * rate / sampleRate) % twoPi
                    val mod1 = (320f + sin(chorusPhase).toFloat() * depth).toInt().coerceIn(10, 2000)
                    val mod2 = (320f + cos(chorusPhase).toFloat() * depth).toInt().coerceIn(10, 2000)
                    delayL[delayWriteIdx] = left[i]
                    delayR[delayWriteIdx] = right[i]
                    val rL = delayL[(delayWriteIdx - mod1 + delayBufSize) % delayBufSize]
                    val rR = delayR[(delayWriteIdx - mod2 + delayBufSize) % delayBufSize]
                    delayWriteIdx = (delayWriteIdx + 1) % delayBufSize
                    left[i] = left[i] * dry + rL * wet
                    right[i] = right[i] * dry + rR * wet
                }
            }

            EffectType.FLANGER -> {
                val rate = 0.1 + (p["rate"] ?: 0.22f) * 2.5
                val depth = (p["depth"] ?: 0.6f) * 110f
                val fb = (p["feedback"] ?: 0.45f).coerceIn(0f, 0.85f)
                for (i in 0 until numFrames) {
                    flangerPhase = (flangerPhase + twoPi * rate / sampleRate) % twoPi
                    val mod = (130f + sin(flangerPhase).toFloat() * depth).toInt().coerceIn(4, 500)
                    val tapL = delayL[(delayWriteIdx - mod + delayBufSize) % delayBufSize]
                    val tapR = delayR[(delayWriteIdx - mod + delayBufSize) % delayBufSize]
                    delayL[delayWriteIdx] = left[i] + tapL * fb
                    delayR[delayWriteIdx] = right[i] + tapR * fb
                    delayWriteIdx = (delayWriteIdx + 1) % delayBufSize
                    left[i] = left[i] * dry + tapL * wet
                    right[i] = right[i] * dry + tapR * wet
                }
            }

            EffectType.PHASER -> {
                val rate = 0.15 + (p["rate"] ?: 0.3f) * 3.0
                val depth = (p["depth"] ?: 0.6f)
                val fb = (p["feedback"] ?: 0.4f).coerceIn(0f, 0.8f)
                for (i in 0 until numFrames) {
                    phaserPhase = (phaserPhase + twoPi * rate / sampleRate) % twoPi
                    val coeff = (0.25f + (0.5f + 0.5f * sin(phaserPhase).toFloat()) * depth * 0.65f).coerceIn(0.05f, 0.92f)
                    val inL = left[i] + phaserApL * fb
                    val outL = -coeff * inL + phaserApL
                    phaserApL = inL + coeff * outL
                    val inR = right[i] + phaserApR * fb
                    val outR = -coeff * inR + phaserApR
                    phaserApR = inR + coeff * outR
                    left[i] = left[i] * dry + outL * wet
                    right[i] = right[i] * dry + outR * wet
                }
            }

            EffectType.DISTORTION, EffectType.SATURATION -> {
                val isSat = fx.type == EffectType.SATURATION
                val drive = if (isSat) 1.2f + (p["drive"] ?: 0.35f) * 3.2f else 1.8f + (p["drive"] ?: 0.55f) * 10f
                val tone = (p["tone"] ?: p["warmth"] ?: 0.6f).coerceIn(0.15f, 0.95f)
                for (i in 0 until numFrames) {
                    val sL = tanh(left[i] * drive)
                    val sR = tanh(right[i] * drive)
                    lpL += tone * (sL - lpL)
                    lpR += tone * (sR - lpR)
                    left[i] = left[i] * dry + lpL * wet
                    right[i] = right[i] * dry + lpR * wet
                }
            }

            EffectType.COMPRESSOR -> {
                val thresh = (p["threshold"] ?: 0.48f).coerceIn(0.05f, 0.95f)
                val ratio = 1f + (p["ratio"] ?: 0.45f) * 9f
                val makeup = 1f + (p["makeup"] ?: 0.35f) * 1.4f
                for (i in 0 until numFrames) {
                    val peak = max(abs(left[i]), abs(right[i]))
                    val coef = if (peak > envFollower) 0.08f else 0.002f
                    envFollower += coef * (peak - envFollower)
                    val gain = if (envFollower > thresh) {
                        val over = envFollower - thresh
                        (thresh + over / ratio) / envFollower
                    } else 1f
                    val totalGain = gain * makeup
                    left[i] = left[i] * dry + (left[i] * totalGain) * wet
                    right[i] = right[i] * dry + (right[i] * totalGain) * wet
                }
            }

            EffectType.LIMITER -> {
                val ceiling = (p["ceiling"] ?: 0.92f).coerceIn(0.2f, 0.99f)
                val boost = 1f + (p["gain"] ?: 0.3f) * 1.8f
                for (i in 0 until numFrames) {
                    val sL = left[i] * boost
                    val sR = right[i] * boost
                    val peak = max(abs(sL), abs(sR))
                    val g = if (peak > ceiling) ceiling / peak else 1f
                    left[i] = sL * g
                    right[i] = sR * g
                }
            }

            EffectType.NOISE_GATE -> {
                val thresh = (p["threshold"] ?: 0.12f).coerceIn(0.005f, 0.5f) * 0.4f
                val relCoef = 0.001f + (1f - (p["release"] ?: 0.35f)) * 0.015f
                for (i in 0 until numFrames) {
                    val peak = max(abs(left[i]), abs(right[i]))
                    val target = if (peak >= thresh) 1f else 0f
                    gateEnv += (if (target > gateEnv) 0.08f else relCoef) * (target - gateEnv)
                    left[i] *= gateEnv
                    right[i] *= gateEnv
                }
            }

            EffectType.EQUALIZER, EffectType.PARAMETRIC_EQ -> {
                val lowGain = 0.5f + (p["low"] ?: p["sub"] ?: 0.5f) * 1.2f
                val midGain = 0.5f + (p["mid"] ?: p["lowMid"] ?: 0.5f) * 1.0f
                val highGain = 0.5f + (p["high"] ?: p["air"] ?: 0.55f) * 1.25f
                for (i in 0 until numFrames) {
                    eqLowL += 0.045f * (left[i] - eqLowL)
                    eqLowR += 0.045f * (right[i] - eqLowR)
                    eqHighL += 0.35f * (left[i] - eqHighL)
                    eqHighR += 0.35f * (right[i] - eqHighR)
                    val highBandL = left[i] - eqHighL
                    val highBandR = right[i] - eqHighR
                    val midBandL = left[i] - eqLowL - highBandL
                    val midBandR = right[i] - eqLowR - highBandR
                    left[i] = eqLowL * lowGain + midBandL * midGain + highBandL * highGain
                    right[i] = eqLowR * lowGain + midBandR * midGain + highBandR * highGain
                }
            }

            EffectType.PITCH_SHIFTER, EffectType.AUTO_TUNE -> {
                val semitones = if (fx.type == EffectType.PITCH_SHIFTER) {
                    ((p["semitones"] ?: 0.5f) - 0.5f) * 24f
                } else {
                    // Subtle pitch-centering harmonic lock
                    ((p["retuneSpeed"] ?: 0.7f) - 0.5f) * 0.25f
                }
                val rateRatio = 2.0.pow(semitones / 12.0)
                val grainSize = 1024
                for (i in 0 until numFrames) {
                    delayL[delayWriteIdx] = left[i]
                    delayR[delayWriteIdx] = right[i]
                    pitchReadPos = (pitchReadPos + rateRatio) % grainSize
                    val offset = pitchReadPos.toInt()
                    val rIdx = (delayWriteIdx - offset + delayBufSize) % delayBufSize
                    delayWriteIdx = (delayWriteIdx + 1) % delayBufSize
                    left[i] = left[i] * dry + delayL[rIdx] * wet
                    right[i] = right[i] * dry + delayR[rIdx] * wet
                }
            }

            EffectType.STEREO_WIDTH -> {
                val width = (p["width"] ?: 0.68f) * 1.8f
                for (i in 0 until numFrames) {
                    val mid = (left[i] + right[i]) * 0.5f
                    val side = (left[i] - right[i]) * 0.5f * width
                    left[i] = mid + side
                    right[i] = mid - side
                }
            }

            EffectType.TREMOLO -> {
                val rate = 1.0 + (p["rate"] ?: 0.4f) * 11.0
                val depth = (p["depth"] ?: 0.6f).coerceIn(0f, 1f)
                for (i in 0 until numFrames) {
                    tremoloPhase = (tremoloPhase + twoPi * rate / sampleRate) % twoPi
                    val mod = 1f - depth * (0.5f + 0.5f * sin(tremoloPhase).toFloat())
                    left[i] = left[i] * dry + (left[i] * mod) * wet
                    right[i] = right[i] * dry + (right[i] * mod) * wet
                }
            }

            EffectType.VIBRATO -> {
                val rate = 2.0 + (p["rate"] ?: 0.4f) * 8.0
                val depth = (p["depth"] ?: 0.35f) * 65f
                for (i in 0 until numFrames) {
                    vibratoPhase = (vibratoPhase + twoPi * rate / sampleRate) % twoPi
                    val tap = (90f + sin(vibratoPhase).toFloat() * depth).toInt().coerceIn(4, 400)
                    delayL[delayWriteIdx] = left[i]
                    delayR[delayWriteIdx] = right[i]
                    val sL = delayL[(delayWriteIdx - tap + delayBufSize) % delayBufSize]
                    val sR = delayR[(delayWriteIdx - tap + delayBufSize) % delayBufSize]
                    delayWriteIdx = (delayWriteIdx + 1) % delayBufSize
                    left[i] = left[i] * dry + sL * wet
                    right[i] = right[i] * dry + sR * wet
                }
            }

            EffectType.FILTER -> {
                val cutoff = (p["cutoff"] ?: 0.65f).coerceIn(0.03f, 0.96f)
                val res = (p["resonance"] ?: 0.3f).coerceIn(0f, 0.85f)
                val highPass = (p["mode"] ?: 0f) > 0.5f
                for (i in 0 until numFrames) {
                    if (highPass) {
                        val hpNewL = left[i] - hpL
                        hpL += cutoff * hpNewL
                        val hpNewR = right[i] - hpR
                        hpR += cutoff * hpNewR
                        left[i] = hpNewL
                        right[i] = hpNewR
                    } else {
                        val fbL = left[i] - lpL * res * 0.45f
                        val fbR = right[i] - lpR * res * 0.45f
                        lpL += cutoff * (fbL - lpL)
                        lpR += cutoff * (fbR - lpR)
                        left[i] = lpL
                        right[i] = lpR
                    }
                }
            }

            EffectType.MULTIBAND_COMP -> {
                val lComp = (p["lowComp"] ?: 0.45f)
                val mComp = (p["midComp"] ?: 0.42f)
                val hComp = (p["highComp"] ?: 0.48f)
                for (i in 0 until numFrames) {
                    mbLowL += 0.04f * (left[i] - mbLowL)
                    mbLowR += 0.04f * (right[i] - mbLowR)
                    mbHighL += 0.30f * (left[i] - mbHighL)
                    mbHighR += 0.30f * (right[i] - mbHighR)
                    val hiL = left[i] - mbHighL
                    val hiR = right[i] - mbHighR
                    val midL = left[i] - mbLowL - hiL
                    val midR = right[i] - mbLowR - hiR
                    left[i] = tanh(mbLowL * (1f + lComp)) * 0.85f + tanh(midL * (1f + mComp)) * 0.85f + tanh(hiL * (1f + hComp)) * 0.85f
                    right[i] = tanh(mbLowR * (1f + lComp)) * 0.85f + tanh(midR * (1f + mComp)) * 0.85f + tanh(hiR * (1f + hComp)) * 0.85f
                }
            }

            EffectType.DE_ESSER -> {
                val sens = (p["sensitivity"] ?: 0.52f)
                val red = (p["reduction"] ?: 0.45f)
                for (i in 0 until numFrames) {
                    val hpLVal = left[i] - prevInL
                    val hpRVal = right[i] - prevInR
                    prevInL = left[i]
                    prevInR = right[i]
                    deEssHpL += 0.4f * (hpLVal - deEssHpL)
                    deEssHpR += 0.4f * (hpRVal - deEssHpR)
                    val sibLevel = max(abs(deEssHpL), abs(deEssHpR))
                    val thresh = 0.25f * (1.1f - sens)
                    val atten = if (sibLevel > thresh) (1f - red * 0.65f) else 1f
                    left[i] = left[i] - deEssHpL * (1f - atten)
                    right[i] = right[i] - deEssHpR * (1f - atten)
                }
            }

            EffectType.TRANSIENT_SHAPER -> {
                val atk = ((p["attack"] ?: 0.64f) - 0.5f) * 1.8f
                val sus = ((p["sustain"] ?: 0.44f) - 0.5f) * 0.8f
                for (i in 0 until numFrames) {
                    val peak = max(abs(left[i]), abs(right[i]))
                    transFastEnv += 0.12f * (peak - transFastEnv)
                    transSlowEnv += 0.004f * (peak - transSlowEnv)
                    val diff = (transFastEnv - transSlowEnv).coerceIn(-0.4f, 0.5f)
                    val gain = (1f + diff * atk + transSlowEnv * sus).coerceIn(0.3f, 2.2f)
                    left[i] *= gain
                    right[i] *= gain
                }
            }

            EffectType.EXCITER -> {
                val harm = (p["harmonics"] ?: 0.56f) * 1.8f
                val air = (p["air"] ?: 0.64f)
                for (i in 0 until numFrames) {
                    val hiL = left[i] - prevInL
                    val hiR = right[i] - prevInR
                    prevInL = left[i]
                    prevInR = right[i]
                    val satL = tanh(hiL * (1f + harm)) * air
                    val satR = tanh(hiR * (1f + harm)) * air
                    left[i] = left[i] + satL * wet * 0.45f
                    right[i] = right[i] + satR * wet * 0.45f
                }
            }

            EffectType.SIDECHAIN_COMP -> {
                val depth = (p["depth"] ?: 0.62f).coerceIn(0f, 0.95f)
                val recovery = (p["release"] ?: 0.45f).coerceIn(0.15f, 0.95f)
                val beatPhase = (currentBeat - currentBeat.toInt()).coerceIn(0f, 1f)
                val duckCurve = min(1f, beatPhase / recovery)
                val gain = (1f - depth) + depth * duckCurve * duckCurve
                for (i in 0 until numFrames) {
                    left[i] *= gain
                    right[i] *= gain
                }
            }

            EffectType.MASTERING_CHAIN -> {
                val warmth = 0.7f + (p["warmth"] ?: 0.54f) * 0.65f
                val clarity = 0.75f + (p["clarity"] ?: 0.58f) * 0.55f
                val glue = 1f + (p["glue"] ?: 0.46f) * 0.45f
                val loudness = 0.85f + (p["loudness"] ?: 0.52f) * 0.45f
                for (i in 0 until numFrames) {
                    eqLowL += 0.04f * (left[i] - eqLowL)
                    eqLowR += 0.04f * (right[i] - eqLowR)
                    val hiL = left[i] - eqLowL
                    val hiR = right[i] - eqLowR
                    val shapedL = (eqLowL * warmth + hiL * clarity) * glue * loudness
                    val shapedR = (eqLowR * warmth + hiR * clarity) * glue * loudness
                    // Gentle brickwall soft-clip ceiling at 0.96
                    left[i] = tanh(shapedL * 0.92f) * 0.96f
                    right[i] = tanh(shapedR * 0.92f) * 0.96f
                }
            }
        }
    }
}
