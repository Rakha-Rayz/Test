package com.example.audio

import com.example.model.InstrumentCatalog
import com.example.model.InstrumentSpec
import com.example.model.SynthVoiceType
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

data class SynthDeckParams(
    val cutoff: Float = 0.78f,
    val detune: Float = 0.25f,
    val attackScale: Float = 1.0f,
    val releaseScale: Float = 1.0f,
    val vibratoDepth: Float = 0.35f,
)

class InstrumentSynthEngine(private val sampleRate: Int = 44100) {

    private class Voice {
        var active: Boolean = false
        var trackId: String = ""
        var midiNote: Int = 60
        var velocity: Float = 0.8f
        var spec: InstrumentSpec = InstrumentCatalog.all.first()
        var phase1: Double = 0.0
        var phase2: Double = 0.0
        var phase3: Double = 0.0
        var modPhase: Double = 0.0
        var lfoPhase: Double = 0.0
        var ageSamples: Long = 0L
        var released: Boolean = false
        var releaseStartSample: Long = 0L
        var releaseStartLevel: Float = 0f
        var lpState: Float = 0f
        var prevSample: Float = 0f
        var noiseSeed: Int = 1337
        var pan: Float = 0f
    }

    private val maxVoices = 32
    private val voices = Array(maxVoices) { Voice() }
    private val twoPi = 2.0 * PI

    @Volatile
    var synthDeckParams = SynthDeckParams()

    @Synchronized
    fun noteOn(
        trackId: String,
        midiNote: Int,
        velocity: Float,
        instrumentId: String,
        pan: Float = 0f,
    ) {
        val spec = InstrumentCatalog.byId(instrumentId)
        // Reuse existing voice for same track & note if already playing or pick free/oldest
        val target = voices.firstOrNull { !it.active }
            ?: voices.maxByOrNull { it.ageSamples }
            ?: voices[0]

        target.apply {
            active = true
            this.trackId = trackId
            this.midiNote = midiNote.coerceIn(21, 108)
            this.velocity = velocity.coerceIn(0.05f, 1.0f)
            this.spec = spec
            phase1 = 0.0
            phase2 = 0.0
            phase3 = 0.0
            modPhase = 0.0
            lfoPhase = 0.0
            ageSamples = 0L
            released = false
            releaseStartSample = 0L
            releaseStartLevel = 0f
            lpState = 0f
            prevSample = 0f
            noiseSeed = (midiNote * 7919 + System.nanoTime().toInt()) or 1
            this.pan = pan.coerceIn(-1f, 1f)
        }
    }

    @Synchronized
    fun noteOff(trackId: String, midiNote: Int) {
        for (v in voices) {
            if (v.active && !v.released && v.trackId == trackId && v.midiNote == midiNote) {
                v.released = true
                v.releaseStartSample = v.ageSamples
                v.releaseStartLevel = computeEnvelope(v)
            }
        }
    }

    @Synchronized
    fun releaseAllForTrack(trackId: String) {
        for (v in voices) {
            if (v.active && !v.released && v.trackId == trackId) {
                v.released = true
                v.releaseStartSample = v.ageSamples
                v.releaseStartLevel = computeEnvelope(v)
            }
        }
    }

    @Synchronized
    fun panic() {
        for (v in voices) {
            v.active = false
        }
    }

    @Synchronized
    fun renderTrack(
        trackId: String,
        left: FloatArray,
        right: FloatArray,
        numFrames: Int,
    ) {
        for (i in 0 until numFrames) {
            left[i] = 0f
            right[i] = 0f
        }
        val deck = synthDeckParams
        for (v in voices) {
            if (!v.active || v.trackId != trackId) continue
            renderVoice(v, left, right, numFrames, deck)
        }
    }

    private fun renderVoice(
        v: Voice,
        left: FloatArray,
        right: FloatArray,
        numFrames: Int,
        deck: SynthDeckParams,
    ) {
        val effectiveNote = (v.midiNote + v.spec.pitchBiasSemitones).coerceIn(21, 108)
        val baseFreq = 440.0 * 2.0.pow((effectiveNote - 69) / 12.0)
        val sr = sampleRate.toDouble()
        val isDrum = v.spec.voiceType == SynthVoiceType.DRUM_KIT_ACOUSTIC ||
            v.spec.voiceType == SynthVoiceType.DRUM_KIT_ELECTRONIC

        for (i in 0 until numFrames) {
            val env = computeEnvelope(v)
            if (v.released && env < 0.0004f) {
                v.active = false
                break
            }
            if (!isDrum && v.spec.sustainLevel <= 0.01f && v.ageSamples > ((v.spec.attackMs + v.spec.decayMs) * sampleRate / 1000f).toLong() + 4410) {
                v.active = false
                break
            }

            val sample = if (isDrum) {
                synthesizeDrumSample(v)
            } else {
                synthesizeTonalSample(v, baseFreq, sr, deck)
            }

            if (!v.active) break

            val out = sample * env * v.velocity * 0.34f
            // Equal-power micro stereo spread for pads/gamelan
            val stereoSpread = if (v.spec.voiceType == SynthVoiceType.AMBIENT_PAD ||
                v.spec.voiceType == SynthVoiceType.CINEMATIC_SWELL ||
                v.spec.voiceType == SynthVoiceType.GAMELAN_METALLOPHONE
            ) {
                (sin(v.lfoPhase).toFloat() * 0.14f)
            } else {
                0f
            }
            left[i] += out * (1f - stereoSpread)
            right[i] += out * (1f + stereoSpread)
            v.ageSamples++
        }
    }

    private fun computeEnvelope(v: Voice): Float {
        val atk = ((v.spec.attackMs * synthDeckParams.attackScale) * sampleRate / 1000f).coerceAtLeast(16f)
        val dec = (v.spec.decayMs * sampleRate / 1000f).coerceAtLeast(44f)
        val rel = ((v.spec.releaseMs * synthDeckParams.releaseScale) * sampleRate / 1000f).coerceAtLeast(44f)
        val age = v.ageSamples.toFloat()

        if (v.released) {
            val relAge = (v.ageSamples - v.releaseStartSample).toFloat().coerceAtLeast(0f)
            val ratio = (1f - relAge / rel).coerceIn(0f, 1f)
            return v.releaseStartLevel * ratio * ratio
        }

        return if (age < atk) {
            age / atk
        } else {
            val decAge = age - atk
            val sustain = v.spec.sustainLevel
            sustain + (1f - sustain) * exp(-3.5f * decAge / dec)
        }
    }

    private fun nextNoise(v: Voice): Float {
        var x = v.noiseSeed
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        v.noiseSeed = x
        return (x and 0xFFFF) / 32768f - 1f
    }

    private fun synthesizeTonalSample(
        v: Voice,
        baseFreq: Double,
        sr: Double,
        deck: SynthDeckParams,
    ): Float {
        val tSec = v.ageSamples / sr
        v.lfoPhase += twoPi * 5.2 / sr
        if (v.lfoPhase > twoPi) v.lfoPhase -= twoPi

        return when (v.spec.voiceType) {
            SynthVoiceType.BOWED_STRING -> {
                val vib = if (tSec > 0.14) sin(v.lfoPhase) * (0.0045 * deck.vibratoDepth) else 0.0
                val f = baseFreq * (1.0 + vib)
                v.phase1 = (v.phase1 + f / sr) % 1.0
                v.phase2 = (v.phase2 + (f * 1.0035) / sr) % 1.0
                val saw1 = (v.phase1 * 2.0 - 1.0).toFloat()
                val saw2 = (v.phase2 * 2.0 - 1.0).toFloat()
                val raw = (saw1 + saw2 * 0.7f) * 0.52f + nextNoise(v) * 0.03f
                val alpha = (0.08f + v.spec.brightness * 0.25f).coerceIn(0.05f, 0.55f)
                v.lpState += alpha * (raw - v.lpState)
                v.lpState
            }

            SynthVoiceType.PLUCKED_STRING -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                val decay = exp(-tSec * (2.6 + (1f - v.spec.brightness) * 2.2)).toFloat()
                val pickNoise = if (tSec < 0.015) nextNoise(v) * 0.45f else 0f
                val s1 = sin(twoPi * v.phase1).toFloat()
                val s2 = sin(twoPi * 2.0 * v.phase1).toFloat() * 0.55f * decay
                val s3 = sin(twoPi * 3.0 * v.phase1).toFloat() * 0.35f * decay * v.spec.brightness
                val s4 = sin(twoPi * 4.0 * v.phase1).toFloat() * 0.20f * decay * v.spec.brightness
                val raw = (s1 + s2 + s3 + s4) * 0.65f + pickNoise
                v.lpState += 0.38f * (raw - v.lpState)
                v.lpState
            }

            SynthVoiceType.ACOUSTIC_PIANO -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                val brightDecay = exp(-tSec * 3.2).toFloat()
                val hammer = if (tSec < 0.008) nextNoise(v) * 0.22f * v.velocity else 0f
                val h1 = sin(twoPi * v.phase1).toFloat()
                val h2 = sin(twoPi * 2.0 * v.phase1).toFloat() * (0.48f * (0.4f + 0.6f * brightDecay))
                val h3 = sin(twoPi * 3.0 * v.phase1).toFloat() * (0.24f * brightDecay * v.velocity)
                val h4 = sin(twoPi * 4.0 * v.phase1).toFloat() * (0.14f * brightDecay * v.velocity)
                (h1 + h2 + h3 + h4) * 0.68f + hammer
            }

            SynthVoiceType.FM_BELL_PIANO -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.modPhase = (v.modPhase + (baseFreq * 14.0) / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * 2.0) / sr) % 1.0
                val tineEnv = exp(-tSec * 9.0).toFloat() * v.spec.brightness
                val modSignal = sin(twoPi * v.modPhase) * (1.4 * tineEnv)
                val carrier = sin(twoPi * v.phase1 + modSignal).toFloat()
                val warmBody = sin(twoPi * v.phase1).toFloat() * 0.55f + sin(twoPi * v.phase2).toFloat() * 0.16f
                val tremolo = if (v.spec.id == "RHODES") (0.86f + 0.14f * sin(v.lfoPhase).toFloat()) else 1f
                (carrier * 0.55f + warmBody * 0.55f) * tremolo
            }

            SynthVoiceType.ORGAN_DRAWBAR -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                val click = if (tSec < 0.006) nextNoise(v) * 0.18f else 0f
                val f8 = sin(twoPi * v.phase1).toFloat() * 0.6f
                val f4 = sin(twoPi * 2.0 * v.phase1).toFloat() * 0.45f
                val f223 = sin(twoPi * 3.0 * v.phase1).toFloat() * 0.25f
                val f2 = sin(twoPi * 4.0 * v.phase1).toFloat() * 0.20f
                (f8 + f4 + f223 + f2) * 0.58f + click
            }

            SynthVoiceType.ANALOG_SYNTH -> {
                val det = 1.0 + 0.008 * deck.detune
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * det) / sr) % 1.0
                v.phase3 = (v.phase3 + (baseFreq * 0.5) / sr) % 1.0
                val saw1 = (v.phase1 * 2.0 - 1.0).toFloat()
                val saw2 = (v.phase2 * 2.0 - 1.0).toFloat()
                val sub = sin(twoPi * v.phase3).toFloat() * 0.35f
                val raw = (saw1 + saw2) * 0.38f + sub
                val cutoff = (0.06f + deck.cutoff * 0.60f).coerceIn(0.04f, 0.78f)
                v.lpState += cutoff * (raw - v.lpState)
                tanh(v.lpState * 1.2f)
            }

            SynthVoiceType.FLUTE_BREATH, SynthVoiceType.SULING_FLUTE -> {
                val vibRate = if (v.spec.voiceType == SynthVoiceType.SULING_FLUTE) 0.0085 else 0.0055
                val vib = if (tSec > 0.12) sin(v.lfoPhase) * vibRate else 0.0
                val f = baseFreq * (1.0 + vib)
                v.phase1 = (v.phase1 + f / sr) % 1.0
                val breath = nextNoise(v) * (if (tSec < 0.12) 0.14f else 0.05f)
                val fund = sin(twoPi * v.phase1).toFloat()
                val over = sin(twoPi * 2.0 * v.phase1).toFloat() * 0.20f
                val raw = fund * 0.78f + over + breath
                v.lpState += 0.30f * (raw - v.lpState)
                v.lpState
            }

            SynthVoiceType.WOODWIND_REED -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                val oddOnly = v.spec.id == "CLARINET"
                val h1 = sin(twoPi * v.phase1).toFloat()
                val h2 = if (oddOnly) 0f else sin(twoPi * 2.0 * v.phase1).toFloat() * 0.45f
                val h3 = sin(twoPi * 3.0 * v.phase1).toFloat() * 0.38f
                val h5 = sin(twoPi * 5.0 * v.phase1).toFloat() * 0.18f
                val raw = (h1 + h2 + h3 + h5) * 0.56f
                v.lpState += (0.20f + v.spec.brightness * 0.25f) * (raw - v.lpState)
                v.lpState
            }

            SynthVoiceType.BRASS_HORN -> {
                val swell = (tSec / 0.18).coerceIn(0.2, 1.0).toFloat()
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                val saw = (v.phase1 * 2.0 - 1.0).toFloat()
                val fund = sin(twoPi * v.phase1).toFloat()
                val raw = saw * (0.55f * swell) + fund * 0.45f
                val cutoff = (0.10f + v.spec.brightness * 0.38f * swell).coerceIn(0.08f, 0.72f)
                v.lpState += cutoff * (raw - v.lpState)
                tanh(v.lpState * 1.15f)
            }

            SynthVoiceType.TIMPANI_MODAL -> {
                val pitchEnv = 1.0 + 0.18 * exp(-tSec * 22.0)
                v.phase1 = (v.phase1 + (baseFreq * pitchEnv) / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * 1.50) / sr) % 1.0
                val head = sin(twoPi * v.phase1).toFloat()
                val mode2 = sin(twoPi * v.phase2).toFloat() * 0.35f * exp(-tSec * 4.5).toFloat()
                val thump = if (tSec < 0.014) nextNoise(v) * 0.25f else 0f
                (head + mode2) * 0.85f + thump
            }

            SynthVoiceType.MALLET_WOOD -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * 4.0) / sr) % 1.0
                val strike = if (tSec < 0.006) nextNoise(v) * 0.30f else 0f
                val h1 = sin(twoPi * v.phase1).toFloat()
                val h4 = sin(twoPi * v.phase2).toFloat() * 0.32f * exp(-tSec * 14.0).toFloat()
                (h1 + h4) * 0.80f + strike
            }

            SynthVoiceType.MALLET_METAL -> {
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * 3.98) / sr) % 1.0
                val motor = 0.78f + 0.22f * sin(v.lfoPhase).toFloat()
                val h1 = sin(twoPi * v.phase1).toFloat()
                val h4 = sin(twoPi * v.phase2).toFloat() * 0.25f * exp(-tSec * 7.0).toFloat()
                (h1 + h4) * 0.75f * motor
            }

            SynthVoiceType.GAMELAN_METALLOPHONE -> {
                // Authentic pengumbang + pengisep ombak beating (~5.5 Hz) + bronze 2.756x partial
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq + 5.5) / sr) % 1.0
                v.phase3 = (v.phase3 + (baseFreq * 2.756) / sr) % 1.0
                val strike = if (tSec < 0.007) nextNoise(v) * 0.20f else 0f
                val b1 = sin(twoPi * v.phase1).toFloat()
                val b2 = sin(twoPi * v.phase2).toFloat() * 0.85f
                val metal = sin(twoPi * v.phase3).toFloat() * 0.32f * exp(-tSec * 5.0).toFloat()
                (b1 + b2) * 0.45f + metal + strike
            }

            SynthVoiceType.ANGKLUNG_BAMBOO -> {
                // Shaken bamboo octave rattle (~14 Hz tremolo pulses)
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * 2.0) / sr) % 1.0
                val shakeLfo = 0.55f + 0.45f * sin(twoPi * 14.0 * tSec).toFloat()
                val wood = sin(twoPi * v.phase1).toFloat() * 0.65f + sin(twoPi * v.phase2).toFloat() * 0.45f
                val rattleClick = nextNoise(v) * 0.04f * shakeLfo
                (wood * shakeLfo) + rattleClick
            }

            SynthVoiceType.AMBIENT_PAD, SynthVoiceType.CINEMATIC_SWELL -> {
                val isCinematic = v.spec.voiceType == SynthVoiceType.CINEMATIC_SWELL
                val det = 1.0 + 0.007 * (0.5 + deck.detune)
                v.phase1 = (v.phase1 + baseFreq / sr) % 1.0
                v.phase2 = (v.phase2 + (baseFreq * det) / sr) % 1.0
                v.phase3 = (v.phase3 + (baseFreq * if (isCinematic) 1.498 else 0.5) / sr) % 1.0
                val s1 = sin(twoPi * v.phase1).toFloat() * 0.55f + ((v.phase1 * 2.0 - 1.0).toFloat() * 0.22f)
                val s2 = sin(twoPi * v.phase2).toFloat() * 0.55f + ((v.phase2 * 2.0 - 1.0).toFloat() * 0.22f)
                val s3 = sin(twoPi * v.phase3).toFloat() * (if (isCinematic) 0.40f else 0.30f)
                val raw = (s1 + s2 + s3) * 0.50f
                val sweep = (0.14f + 0.26f * deck.cutoff * (0.5f + 0.5f * sin(v.lfoPhase * 0.2).toFloat())).coerceIn(0.06f, 0.55f)
                v.lpState += sweep * (raw - v.lpState)
                v.lpState
            }

            SynthVoiceType.DRUM_KIT_ACOUSTIC, SynthVoiceType.DRUM_KIT_ELECTRONIC -> 0f
        }
    }

    private fun synthesizeDrumSample(v: Voice): Float {
        val sr = sampleRate.toDouble()
        val tSec = v.ageSamples / sr
        val isElectronic = v.spec.voiceType == SynthVoiceType.DRUM_KIT_ELECTRONIC

        // Map MIDI drum notes (GM standard + octave offsets)
        return when (v.midiNote % 12) {
            0, 1 -> {
                // Kick (C / C# -> MIDI 36, 48, 60)
                val maxDur = if (isElectronic) 0.58 else 0.32
                if (tSec > maxDur) { v.active = false; return 0f }
                val startHz = if (isElectronic) 150.0 else 175.0
                val endHz = if (isElectronic) 42.0 else 52.0
                val f = endHz + (startHz - endHz) * exp(-tSec * if (isElectronic) 28.0 else 36.0)
                v.phase1 = (v.phase1 + f / sr) % 1.0
                val click = if (tSec < 0.008) nextNoise(v) * 0.35f else 0f
                val body = sin(twoPi * v.phase1).toFloat() * exp(-tSec * if (isElectronic) 5.5 else 9.0).toFloat()
                tanh((body * 1.4f + click) * 1.15f)
            }
            2, 3, 4 -> {
                // Snare / Clap / Rim (D, D#, E -> MIDI 38, 39, 40)
                if (tSec > 0.28) { v.active = false; return 0f }
                val isClap = v.midiNote % 12 == 3
                v.phase1 = (v.phase1 + 190.0 / sr) % 1.0
                val body = if (isClap) 0f else sin(twoPi * v.phase1).toFloat() * exp(-tSec * 22.0).toFloat() * 0.65f
                val clapGate = if (isClap && tSec < 0.045) (if (((tSec * 1000).toInt() / 11) % 2 == 0) 1f else 0.25f) else 1f
                val noiseEnv = exp(-tSec * if (isClap) 15.0 else 19.0).toFloat() * clapGate
                val noise = nextNoise(v) * noiseEnv * 0.72f
                body + noise
            }
            6, 8, 10 -> {
                // Closed/Pedal/Open Hi-Hat (F#, G#, A# -> MIDI 42, 44, 46)
                val open = (v.midiNote % 12) == 10
                val maxDur = if (open) 0.45 else 0.09
                if (tSec > maxDur) { v.active = false; return 0f }
                val n = nextNoise(v)
                val hp = n - v.prevSample
                v.prevSample = n
                v.phase1 = (v.phase1 + 3120.0 / sr) % 1.0
                val metallic = sin(twoPi * v.phase1).toFloat() * 0.22f
                val env = exp(-tSec * if (open) 9.0 else 44.0).toFloat()
                (hp * 0.68f + metallic) * env
            }
            5, 7, 9 -> {
                // Toms (F, G, A -> MIDI 41, 43, 45)
                if (tSec > 0.36) { v.active = false; return 0f }
                val pitchBase = when (v.midiNote % 12) {
                    5 -> 92.0
                    7 -> 125.0
                    else -> 165.0
                }
                val f = pitchBase * (1.0 + 0.55 * exp(-tSec * 18.0))
                v.phase1 = (v.phase1 + f / sr) % 1.0
                sin(twoPi * v.phase1).toFloat() * exp(-tSec * 8.5).toFloat() * 0.95f
            }
            else -> {
                // Crash / Ride (B -> MIDI 47, 49, 51)
                if (tSec > 0.75) { v.active = false; return 0f }
                val n = nextNoise(v)
                val hp = n - v.prevSample
                v.prevSample = n
                v.phase1 = (v.phase1 + 2450.0 / sr) % 1.0
                v.phase2 = (v.phase2 + 3780.0 / sr) % 1.0
                val shimmer = (sin(twoPi * v.phase1) + sin(twoPi * v.phase2)).toFloat() * 0.22f
                (hp * 0.55f + shimmer) * exp(-tSec * 4.5).toFloat()
            }
        }
    }
}
