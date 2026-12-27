package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.model.AutomationPoint
import com.example.model.DawTrack
import com.example.model.StudioProject
import com.example.model.TrackMeterLevel
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real-time 44.1kHz stereo multitrack mixing, synth, sample playback, FX, and VU metering engine.
 */
class MultitrackAudioEngine {

    companion object {
        const val SAMPLE_RATE = 44100
        private const val CHUNK_FRAMES = 512
        private const val LIVE_TRACK_ID = "__live_audition__"
    }

    private val synthEngine = InstrumentSynthEngine(SAMPLE_RATE)
    private val trackProcessors = ConcurrentHashMap<String, TrackEffectProcessor>()
    private val masterProcessor = TrackEffectProcessor(SAMPLE_RATE)
    private val sampleBufferCache = ConcurrentHashMap<String, FloatArray>()

    @Volatile
    private var currentProject: StudioProject = StudioProject()

    @Volatile
    private var playing: Boolean = false

    @Volatile
    private var metronomeEnabled: Boolean = false

    @Volatile
    private var currentSamplePos: Long = 0L

    @Volatile
    private var activeLiveNoteHoldUntilMs: Long = 0L

    @Volatile
    private var previewBuffer: FloatArray? = null

    @Volatile
    private var previewPos: Int = 0

    @Volatile
    private var clickSamplesRemaining: Int = 0

    @Volatile
    private var clickIsDownbeat: Boolean = false

    private var clickPhase: Double = 0.0

    private var audioThread: Thread? = null

    @Volatile
    private var engineRunning: Boolean = false

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playheadBeat = MutableStateFlow(0f)
    val playheadBeat: StateFlow<Float> = _playheadBeat.asStateFlow()

    private val _trackMeters = MutableStateFlow<Map<String, TrackMeterLevel>>(emptyMap())
    val trackMeters: StateFlow<Map<String, TrackMeterLevel>> = _trackMeters.asStateFlow()

    private val _masterMeter = MutableStateFlow(TrackMeterLevel())
    val masterMeter: StateFlow<TrackMeterLevel> = _masterMeter.asStateFlow()

    private var lastTriggerBeat: Float = -1f
    private val activeTimelineNotes = mutableSetOf<Pair<String, Int>>() // (trackId, pitch)

    fun startEngine() {
        if (engineRunning) return
        engineRunning = true
        audioThread = Thread(::audioLoop, "EchoForge-AudioEngine").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun release() {
        engineRunning = false
        playing = false
        synthEngine.panic()
        audioThread?.join(500)
        audioThread = null
    }

    fun updateProject(project: StudioProject) {
        currentProject = project
        // Pre-warm sample buffers off-hot-path
        project.tracks.forEach { track ->
            track.clips.forEach { clip ->
                val key = clip.audioFilePath ?: clip.sampleId
                if (!key.isNullOrBlank() && !sampleBufferCache.containsKey(key)) {
                    val buf = SampleAudioGenerator.getOrRenderSampleBuffer(
                        sampleId = clip.sampleId ?: "",
                        bpm = project.bpm,
                        localFilePath = clip.audioFilePath,
                    )
                    sampleBufferCache[key] = buf
                }
            }
        }
    }

    fun invalidateSampleCache(pathOrId: String) {
        sampleBufferCache.remove(pathOrId)
    }

    fun setMetronomeEnabled(enabled: Boolean) {
        metronomeEnabled = enabled
    }

    fun updateSynthDeckParams(params: SynthDeckParams) {
        synthEngine.synthDeckParams = params
    }

    fun play() {
        startEngine()
        lastTriggerBeat = -1f
        playing = true
        _isPlaying.value = true
    }

    fun pause() {
        playing = false
        _isPlaying.value = false
        releaseAllTimelineNotes()
    }

    fun stop() {
        playing = false
        _isPlaying.value = false
        currentSamplePos = 0L
        _playheadBeat.value = 0f
        lastTriggerBeat = -1f
        releaseAllTimelineNotes()
        synthEngine.panic()
        _trackMeters.value = emptyMap()
        _masterMeter.value = TrackMeterLevel()
    }

    fun seekToBeat(beat: Float) {
        val clamped = beat.coerceAtLeast(0f)
        val samplesPerBeat = (60.0 / currentProject.bpm.coerceIn(40, 240) * SAMPLE_RATE)
        currentSamplePos = (clamped * samplesPerBeat).toLong()
        _playheadBeat.value = clamped
        lastTriggerBeat = clamped - 0.001f
        releaseAllTimelineNotes()
    }

    fun triggerClick(downbeat: Boolean) {
        startEngine()
        clickIsDownbeat = downbeat
        clickPhase = 0.0
        clickSamplesRemaining = (SAMPLE_RATE * 0.045f).toInt()
        activeLiveNoteHoldUntilMs = System.currentTimeMillis() + 300L
    }

    fun noteOn(instrumentId: String, midiNote: Int, velocity: Float = 0.85f) {
        startEngine()
        activeLiveNoteHoldUntilMs = System.currentTimeMillis() + 3000L
        synthEngine.noteOn(LIVE_TRACK_ID, midiNote, velocity, instrumentId)
    }

    fun noteOff(midiNote: Int) {
        synthEngine.noteOff(LIVE_TRACK_ID, midiNote)
    }

    fun previewSample(sampleId: String, localFilePath: String? = null, bpm: Int = 118) {
        startEngine()
        val key = localFilePath ?: sampleId
        val buf = sampleBufferCache.getOrPut(key) {
            SampleAudioGenerator.getOrRenderSampleBuffer(sampleId, bpm, localFilePath)
        }
        previewBuffer = buf
        previewPos = 0
        activeLiveNoteHoldUntilMs = System.currentTimeMillis() + 4500L
    }

    fun stopPreview() {
        previewBuffer = null
        previewPos = 0
    }

    private fun releaseAllTimelineNotes() {
        synchronized(activeTimelineNotes) {
            activeTimelineNotes.forEach { (trkId, pitch) ->
                synthEngine.noteOff(trkId, pitch)
            }
            activeTimelineNotes.clear()
        }
    }

    private fun audioLoop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        } catch (_: Throwable) {
        }

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(CHUNK_FRAMES * 4)

        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            engineRunning = false
            return
        }

        val mixL = FloatArray(CHUNK_FRAMES)
        val mixR = FloatArray(CHUNK_FRAMES)
        val trkL = FloatArray(CHUNK_FRAMES)
        val trkR = FloatArray(CHUNK_FRAMES)
        val pcmOut = ShortArray(CHUNK_FRAMES * 2)
        var trackStarted = false
        var meterFrameCounter = 0

        try {
            while (engineRunning) {
                val nowMs = System.currentTimeMillis()
                val shouldRender = playing || nowMs < activeLiveNoteHoldUntilMs || previewBuffer != null || clickSamplesRemaining > 0

                if (!shouldRender) {
                    if (trackStarted) {
                        audioTrack.pause()
                        audioTrack.flush()
                        trackStarted = false
                    }
                    Thread.sleep(16)
                    continue
                }

                if (!trackStarted) {
                    audioTrack.play()
                    trackStarted = true
                }

                val proj = currentProject
                val bpm = proj.bpm.coerceIn(40, 240)
                val samplesPerBeat = (60.0 / bpm * SAMPLE_RATE)

                for (i in 0 until CHUNK_FRAMES) {
                    mixL[i] = 0f
                    mixR[i] = 0f
                }

                val currentBeat = (currentSamplePos / samplesPerBeat).toFloat()
                val chunkEndBeat = ((currentSamplePos + CHUNK_FRAMES) / samplesPerBeat).toFloat()

                if (playing) {
                    // Loop wrap check
                    val loopEnd = maxOf(proj.loopStartBeat + 1f, proj.loopEndBeat)
                    if (proj.loopEnabled && currentBeat >= loopEnd) {
                        currentSamplePos = (proj.loopStartBeat * samplesPerBeat).toLong()
                        lastTriggerBeat = proj.loopStartBeat - 0.001f
                        releaseAllTimelineNotes()
                    }

                    // Metronome beat boundary check
                    if (metronomeEnabled) {
                        val prevBeatInt = kotlin.math.floor(lastTriggerBeat.toDouble()).toInt()
                        val currBeatInt = kotlin.math.floor(currentBeat.toDouble()).toInt()
                        if (currBeatInt > prevBeatInt || lastTriggerBeat < 0f) {
                            val isDownbeat = (currBeatInt % proj.timeSignatureNum.coerceAtLeast(1)) == 0
                            clickIsDownbeat = isDownbeat
                            clickPhase = 0.0
                            clickSamplesRemaining = (SAMPLE_RATE * 0.042f).toInt()
                        }
                    }

                    // Schedule MIDI events in [prevBeat, chunkEndBeat)
                    val windowStart = if (lastTriggerBeat < 0f) currentBeat - 0.001f else lastTriggerBeat
                    scheduleTimelineMidi(proj.tracks, windowStart, chunkEndBeat)
                    lastTriggerBeat = chunkEndBeat
                }

                val anySolo = proj.tracks.any { it.solo }
                val metersMap = HashMap<String, TrackMeterLevel>(proj.tracks.size)

                for (track in proj.tracks) {
                    val audible = if (anySolo) track.solo else !track.muted
                    if (!audible) {
                        metersMap[track.id] = TrackMeterLevel(0f, 0f)
                        continue
                    }

                    // 1. Synthesize MIDI voices for this track
                    synthEngine.renderTrack(track.id, trkL, trkR, CHUNK_FRAMES)

                    // 2. Mix audio clips on this track if playing
                    if (playing) {
                        mixTrackAudioClips(
                            track = track,
                            startSample = currentSamplePos,
                            samplesPerBeat = samplesPerBeat,
                            outL = trkL,
                            outR = trkR,
                            numFrames = CHUNK_FRAMES,
                        )
                    }

                    // 3. Apply track FX chain
                    if (track.effects.isNotEmpty()) {
                        val proc = trackProcessors.getOrPut(track.id) { TrackEffectProcessor(SAMPLE_RATE) }
                        proc.processChain(trkL, trkR, CHUNK_FRAMES, track.effects, currentBeat)
                    }

                    // 4. Volume + Automation + Equal-power Pan
                    val autoGain = evaluateVolumeAutomation(track.volumeAutomation, currentBeat)
                    val gain = (track.volume * autoGain).coerceIn(0f, 1.8f)
                    val panAngle = ((track.pan.coerceIn(-1f, 1f) + 1f) * 0.25 * PI)
                    val panL = cos(panAngle).toFloat() * 1.414f
                    val panR = sin(panAngle).toFloat() * 1.414f

                    var sumSq = 0f
                    var peak = 0f
                    for (i in 0 until CHUNK_FRAMES) {
                        val sL = trkL[i] * gain * panL
                        val sR = trkR[i] * gain * panR
                        mixL[i] += sL
                        mixR[i] += sR
                        val m = max(abs(sL), abs(sR))
                        if (m > peak) peak = m
                        sumSq += (sL * sL + sR * sR) * 0.5f
                    }
                    val rms = sqrt(sumSq / CHUNK_FRAMES).coerceIn(0f, 1f)
                    metersMap[track.id] = TrackMeterLevel(rms = rms, peak = peak.coerceIn(0f, 1f))
                }

                // Mix live instrument auditioning
                synthEngine.renderTrack(LIVE_TRACK_ID, trkL, trkR, CHUNK_FRAMES)
                for (i in 0 until CHUNK_FRAMES) {
                    mixL[i] += trkL[i]
                    mixR[i] += trkR[i]
                }

                // Mix sample preview
                val pBuf = previewBuffer
                if (pBuf != null) {
                    var p = previewPos
                    for (i in 0 until CHUNK_FRAMES) {
                        if (p < pBuf.size) {
                            val s = pBuf[p] * 0.72f
                            mixL[i] += s
                            mixR[i] += s
                            p++
                        } else {
                            previewBuffer = null
                            break
                        }
                    }
                    previewPos = p
                }

                // Mix metronome click
                if (clickSamplesRemaining > 0) {
                    val freq = if (clickIsDownbeat) 1320.0 else 880.0
                    for (i in 0 until CHUNK_FRAMES) {
                        if (clickSamplesRemaining <= 0) break
                        val env = clickSamplesRemaining / (SAMPLE_RATE * 0.042f)
                        clickPhase += 2.0 * PI * freq / SAMPLE_RATE
                        val clickSample = (sin(clickPhase) * env * 0.28).toFloat()
                        mixL[i] += clickSample
                        mixR[i] += clickSample
                        clickSamplesRemaining--
                    }
                }

                // Master Effects & Master Gain
                if (proj.masterEffects.isNotEmpty()) {
                    masterProcessor.processChain(mixL, mixR, CHUNK_FRAMES, proj.masterEffects, currentBeat)
                }

                val masterGain = proj.masterVolume.coerceIn(0f, 1.5f)
                var mSumSq = 0f
                var mPeak = 0f
                for (i in 0 until CHUNK_FRAMES) {
                    val outL = tanh(mixL[i] * masterGain)
                    val outR = tanh(mixR[i] * masterGain)
                    pcmOut[i * 2] = (outL.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    pcmOut[i * 2 + 1] = (outR.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    val pk = max(abs(outL), abs(outR))
                    if (pk > mPeak) mPeak = pk
                    mSumSq += (outL * outL + outR * outR) * 0.5f
                }

                audioTrack.write(pcmOut, 0, pcmOut.size)

                if (playing) {
                    currentSamplePos += CHUNK_FRAMES
                }

                meterFrameCounter++
                if (meterFrameCounter >= 2) {
                    meterFrameCounter = 0
                    _playheadBeat.value = (currentSamplePos / samplesPerBeat).toFloat()
                    _trackMeters.value = metersMap
                    _masterMeter.value = TrackMeterLevel(
                        rms = sqrt(mSumSq / CHUNK_FRAMES).coerceIn(0f, 1f),
                        peak = mPeak.coerceIn(0f, 1f),
                    )
                }
            }
        } catch (_: Throwable) {
        } finally {
            try {
                audioTrack.stop()
                audioTrack.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun scheduleTimelineMidi(
        tracks: List<DawTrack>,
        windowStartBeat: Float,
        windowEndBeat: Float,
    ) {
        val anySolo = tracks.any { it.solo }
        for (track in tracks) {
            val audible = if (anySolo) track.solo else !track.muted
            if (!audible) continue
            for (clip in track.clips) {
                if (clip.notes.isEmpty()) continue
                for (note in clip.notes) {
                    val absStart = clip.startBeat + note.startBeat - clip.trimStartBeats
                    val absEnd = min(clip.endBeat, absStart + note.durationBeats)
                    if (absEnd <= clip.startBeat) continue
                    if (absStart >= windowStartBeat && absStart < windowEndBeat) {
                        synthEngine.noteOn(track.id, note.pitch, note.velocity, track.instrumentId, track.pan)
                        synchronized(activeTimelineNotes) {
                            activeTimelineNotes.add(track.id to note.pitch)
                        }
                    }
                    if (absEnd >= windowStartBeat && absEnd < windowEndBeat) {
                        synthEngine.noteOff(track.id, note.pitch)
                        synchronized(activeTimelineNotes) {
                            activeTimelineNotes.remove(track.id to note.pitch)
                        }
                    }
                }
            }
        }
    }

    private fun mixTrackAudioClips(
        track: DawTrack,
        startSample: Long,
        samplesPerBeat: Double,
        outL: FloatArray,
        outR: FloatArray,
        numFrames: Int,
    ) {
        for (clip in track.clips) {
            val activeTake = clip.takes.firstOrNull { it.id == clip.activeTakeId }
            val key = activeTake?.filePath?.takeIf { it.isNotBlank() }
                ?: clip.audioFilePath
                ?: clip.sampleId
                ?: continue
            val buf = sampleBufferCache[key] ?: continue
            val clipStartSample = (clip.startBeat * samplesPerBeat).toLong()
            val clipEndSample = (clip.endBeat * samplesPerBeat).toLong()
            val trimOffset = (clip.trimStartBeats * samplesPerBeat).toLong()

            val blockEnd = startSample + numFrames
            if (blockEnd <= clipStartSample || startSample >= clipEndSample) continue

            for (i in 0 until numFrames) {
                val absS = startSample + i
                if (absS in clipStartSample until clipEndSample) {
                    val bufIdx = (absS - clipStartSample + trimOffset).toInt()
                    if (bufIdx in buf.indices) {
                        val s = buf[bufIdx]
                        outL[i] += s
                        outR[i] += s
                    }
                }
            }
        }
    }

    private fun evaluateVolumeAutomation(points: List<AutomationPoint>, beat: Float): Float {
        if (points.isEmpty()) return 1.0f
        val sorted = points.sortedBy { it.beat }
        if (beat <= sorted.first().beat) return (sorted.first().value * 1.25f)
        if (beat >= sorted.last().beat) return (sorted.last().value * 1.25f)
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (beat in a.beat..b.beat) {
                val t = if (b.beat > a.beat) (beat - a.beat) / (b.beat - a.beat) else 0f
                return ((a.value + (b.value - a.value) * t) * 1.25f)
            }
        }
        return 1.0f
    }
}
