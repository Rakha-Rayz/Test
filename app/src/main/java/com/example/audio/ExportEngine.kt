package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.ExportFormat
import com.example.model.StudioProject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportResult(
    val file: File,
    val contentUri: Uri,
    val format: ExportFormat,
    val durationSeconds: Float,
)

class ExportEngine(private val context: Context) {

    suspend fun exportProject(
        project: StudioProject,
        format: ExportFormat,
        onProgress: (Float) -> Unit,
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        try {
            val sr = SampleAudioGenerator.SAMPLE_RATE
            val bpm = project.bpm.coerceIn(40, 240)
            val samplesPerBeat = (60.0 / bpm * sr)
            val totalBeats = project.totalBeats.coerceIn(4f, 512f)
            val totalFrames = (totalBeats * samplesPerBeat).toInt().coerceIn(sr, sr * 240)

            val mixL = FloatArray(totalFrames)
            val mixR = FloatArray(totalFrames)
            val synth = InstrumentSynthEngine(sr)
            val masterProc = TrackEffectProcessor(sr)
            val anySolo = project.tracks.any { it.solo }

            // Preload audio clips
            val sampleBuffers = HashMap<String, FloatArray>()
            project.tracks.forEach { trk ->
                trk.clips.forEach { clip ->
                    val takePath = clip.takes.firstOrNull { it.id == clip.activeTakeId }?.filePath
                    val key = takePath ?: clip.audioFilePath ?: clip.sampleId
                    if (!key.isNullOrBlank() && !sampleBuffers.containsKey(key)) {
                        sampleBuffers[key] = SampleAudioGenerator.getOrRenderSampleBuffer(
                            sampleId = clip.sampleId ?: "",
                            bpm = bpm,
                            localFilePath = takePath ?: clip.audioFilePath,
                        )
                    }
                }
            }

            val chunk = 512
            val trkL = FloatArray(chunk)
            val trkR = FloatArray(chunk)

            val activeTracks = project.tracks.filter { if (anySolo) it.solo else !it.muted }
            activeTracks.forEachIndexed { trkIdx, track ->
                val proc = TrackEffectProcessor(sr)
                // Build MIDI event map for this track
                val events = HashMap<Int, MutableList<Pair<Boolean, Pair<Int, Float>>>>()
                for (clip in track.clips) {
                    for (note in clip.notes) {
                        val absStart = clip.startBeat + note.startBeat - clip.trimStartBeats
                        val absEnd = min(clip.endBeat, absStart + note.durationBeats)
                        if (absEnd <= clip.startBeat) continue
                        val sIdx = (absStart * samplesPerBeat).toInt().coerceIn(0, totalFrames - 1)
                        val eIdx = (absEnd * samplesPerBeat).toInt().coerceIn(sIdx + 32, totalFrames - 1)
                        events.getOrPut(sIdx) { mutableListOf() }.add(true to (note.pitch to note.velocity))
                        events.getOrPut(eIdx) { mutableListOf() }.add(false to (note.pitch to 0f))
                    }
                }

                val panAngle = ((track.pan.coerceIn(-1f, 1f) + 1f) * 0.25 * Math.PI)
                val panL = cos(panAngle).toFloat() * 1.414f
                val panR = sin(panAngle).toFloat() * 1.414f

                var pos = 0
                while (pos < totalFrames) {
                    val count = min(chunk, totalFrames - pos)
                    for (s in pos until pos + count) {
                        events[s]?.forEach { (on, info) ->
                            if (on) synth.noteOn(track.id, info.first, info.second, track.instrumentId, track.pan)
                            else synth.noteOff(track.id, info.first)
                        }
                    }
                    synth.renderTrack(track.id, trkL, trkR, count)

                    // Mix audio clips
                    for (clip in track.clips) {
                        val takePath = clip.takes.firstOrNull { it.id == clip.activeTakeId }?.filePath
                        val key = takePath ?: clip.audioFilePath ?: clip.sampleId ?: continue
                        val buf = sampleBuffers[key] ?: continue
                        val cStart = (clip.startBeat * samplesPerBeat).toLong()
                        val cEnd = (clip.endBeat * samplesPerBeat).toLong()
                        val trimOff = (clip.trimStartBeats * samplesPerBeat).toLong()
                        for (i in 0 until count) {
                            val absS = pos + i.toLong()
                            if (absS in cStart until cEnd) {
                                val idx = (absS - cStart + trimOff).toInt()
                                if (idx in buf.indices) {
                                    trkL[i] += buf[idx]
                                    trkR[i] += buf[idx]
                                }
                            }
                        }
                    }

                    val beat = (pos / samplesPerBeat).toFloat()
                    if (track.effects.isNotEmpty()) {
                        proc.processChain(trkL, trkR, count, track.effects, beat)
                    }

                    val gain = track.volume.coerceIn(0f, 1.5f)
                    for (i in 0 until count) {
                        mixL[pos + i] += trkL[i] * gain * panL
                        mixR[pos + i] += trkR[i] * gain * panR
                    }
                    pos += count
                }
                synth.releaseAllForTrack(track.id)
                onProgress(((trkIdx + 1).toFloat() / maxOf(1, activeTracks.size)) * 0.75f)
            }

            // Master FX & Gain
            var pos = 0
            while (pos < totalFrames) {
                val count = min(chunk, totalFrames - pos)
                if (project.masterEffects.isNotEmpty()) {
                    val sliceL = mixL.copyOfRange(pos, pos + count)
                    val sliceR = mixR.copyOfRange(pos, pos + count)
                    masterProc.processChain(sliceL, sliceR, count, project.masterEffects, (pos / samplesPerBeat).toFloat())
                    for (i in 0 until count) {
                        mixL[pos + i] = tanh(sliceL[i] * project.masterVolume)
                        mixR[pos + i] = tanh(sliceR[i] * project.masterVolume)
                    }
                } else {
                    for (i in 0 until count) {
                        mixL[pos + i] = tanh(mixL[pos + i] * project.masterVolume)
                        mixR[pos + i] = tanh(mixR[pos + i] * project.masterVolume)
                    }
                }
                pos += count
            }
            onProgress(0.85f)

            val exportDir = File(context.filesDir, "echoforge_exports").apply { mkdirs() }
            val safeName = project.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "EchoForge_Mix" }
            val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.${format.ext}")

            when (format) {
                ExportFormat.WAV -> {
                    SampleAudioGenerator.writeStereoWav(outFile, mixL, mixR, sr)
                }
                ExportFormat.M4A -> {
                    encodeAacM4a(outFile, mixL, mixR, sr)
                }
            }
            onProgress(1.0f)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            Result.success(
                ExportResult(
                    file = outFile,
                    contentUri = uri,
                    format = format,
                    durationSeconds = totalFrames.toFloat() / sr,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun encodeAacM4a(outFile: File, left: FloatArray, right: FloatArray, sampleRate: Int) {
        val mediaFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerTrackIdx = -1
        var muxerStarted = false

        val totalFrames = min(left.size, right.size)
        var frameCursor = 0
        var inputDone = false
        var outputDone = false
        val info = MediaCodec.BufferInfo()

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (frameCursor >= totalFrames) {
                            codec.queueInputBuffer(
                                inIdx,
                                0,
                                0,
                                (frameCursor * 1_000_000L) / sampleRate,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            val maxFramesForBuf = inBuf.remaining() / 4
                            val count = min(maxFramesForBuf, totalFrames - frameCursor)
                            val bb = ByteBuffer.allocate(count * 4).order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) {
                                val f = frameCursor + i
                                bb.putShort((left[f].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                                bb.putShort((right[f].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                            }
                            inBuf.put(bb.array())
                            val ptsUs = (frameCursor * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(inIdx, 0, count * 4, ptsUs, 0)
                            frameCursor += count
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            muxerTrackIdx = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(muxerTrackIdx, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            try {
                codec.stop()
                codec.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {
            }
        }
    }
}
