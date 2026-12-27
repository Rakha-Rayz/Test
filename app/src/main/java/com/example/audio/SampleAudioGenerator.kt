package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.model.BuiltInSampleLibrary
import com.example.model.MidiNote
import com.example.model.SampleItem
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

/**
 * Generates high-quality PCM buffers for built-in samples and decodes imported WAV/audio files.
 */
object SampleAudioGenerator {

    const val SAMPLE_RATE = 44100

    fun getOrRenderSampleBuffer(
        sampleId: String,
        bpm: Int = 118,
        localFilePath: String? = null,
    ): FloatArray {
        if (!localFilePath.isNullOrBlank()) {
            val f = File(localFilePath)
            if (f.exists()) {
                readWavMonoFloat(f)?.let { return it }
            }
        }

        val item = BuiltInSampleLibrary.samples.firstOrNull { it.id == sampleId }
        val durationBeats = item?.durationBeats ?: 4f
        val effectiveBpm = (item?.bpm ?: bpm).coerceIn(60, 200)
        val totalSamples = ((durationBeats * 60f / effectiveBpm) * SAMPLE_RATE).toInt().coerceIn(SAMPLE_RATE / 4, SAMPLE_RATE * 16)
        val synth = InstrumentSynthEngine(SAMPLE_RATE)
        val left = FloatArray(totalSamples)
        val right = FloatArray(totalSamples)

        val notes: List<MidiNote> = when (sampleId) {
            "smp_kick_808" -> listOf(MidiNote("k", 36, 0f, 0.9f, 1.0f))
            "smp_snare_crisp" -> listOf(MidiNote("s", 38, 0f, 0.6f, 0.95f))
            "smp_hat_trap" -> (0 until 8).map { idx ->
                MidiNote("h$idx", if (idx == 7) 46 else 42, idx * 0.5f, 0.25f, if (idx % 2 == 0) 0.85f else 0.55f)
            }
            "smp_break_lofi" -> listOf(
                MidiNote("b1", 36, 0f, 0.5f, 0.95f),
                MidiNote("b2", 42, 0.5f, 0.25f, 0.65f),
                MidiNote("b3", 38, 1f, 0.5f, 0.90f),
                MidiNote("b4", 36, 2.5f, 0.5f, 0.85f),
                MidiNote("b5", 38, 3f, 0.5f, 0.92f),
                MidiNote("b6", 36, 4f, 0.5f, 0.95f),
                MidiNote("b7", 38, 5f, 0.5f, 0.90f),
                MidiNote("b8", 46, 7f, 0.5f, 0.72f),
            )
            "smp_shot_gong" -> listOf(MidiNote("g1", 45, 0f, 3.8f, 0.95f))
            "smp_shot_rim" -> listOf(MidiNote("r1", 50, 0f, 0.4f, 0.90f))
            "smp_shot_808_bass" -> listOf(MidiNote("sb", 33, 0f, 1.8f, 0.95f))
            "smp_loop_chord_rhodes" -> listOf(
                MidiNote("c1", 57, 0f, 3.6f, 0.80f),
                MidiNote("c2", 60, 0f, 3.6f, 0.76f),
                MidiNote("c3", 64, 0f, 3.6f, 0.80f),
                MidiNote("c4", 53, 4f, 3.6f, 0.78f),
                MidiNote("c5", 57, 4f, 3.6f, 0.75f),
                MidiNote("c6", 60, 4f, 3.6f, 0.80f),
            )
            "smp_loop_arp_mint" -> listOf(57, 60, 64, 67, 64, 60, 69, 64).mapIndexed { i, p ->
                MidiNote("a$i", p, i * 1f, 0.7f, 0.84f)
            }
            "smp_loop_angklung" -> listOf(60, 64, 67, 64, 69, 67, 64, 60).mapIndexed { i, p ->
                MidiNote("ang$i", p, i * 1f, 0.75f, 0.86f)
            }
            "smp_amb_rain", "smp_amb_shimmer" -> listOf(
                MidiNote("p1", 45, 0f, 15.5f, 0.75f),
                MidiNote("p2", 52, 0f, 15.5f, 0.70f),
                MidiNote("p3", 60, 0f, 15.5f, 0.65f),
            )
            "smp_cin_impact" -> listOf(MidiNote("ci1", 38, 0f, 3.8f, 1.0f))
            "smp_cin_strings" -> listOf(
                MidiNote("cs1", 57, 0f, 7.6f, 0.82f),
                MidiNote("cs2", 64, 0f, 7.6f, 0.78f),
            )
            "smp_vox_chop" -> listOf(
                MidiNote("v1", 64, 0f, 0.9f, 0.86f),
                MidiNote("v2", 67, 1.5f, 0.9f, 0.82f),
                MidiNote("v3", 69, 3f, 0.9f, 0.88f),
            )
            "smp_vox_harmony" -> listOf(
                MidiNote("vh1", 57, 0f, 7.5f, 0.75f),
                MidiNote("vh2", 60, 0f, 7.5f, 0.72f),
            )
            "smp_inst_guitar" -> listOf(45, 52, 57, 60, 64, 60, 57, 52).mapIndexed { i, p ->
                MidiNote("gt$i", p, i * 1f, 1.4f, 0.84f)
            }
            "smp_inst_suling" -> listOf(
                MidiNote("sl1", 69, 0f, 1.8f, 0.84f),
                MidiNote("sl2", 72, 2f, 1.8f, 0.82f),
                MidiNote("sl3", 74, 4f, 1.8f, 0.86f),
                MidiNote("sl4", 76, 6f, 1.8f, 0.80f),
            )
            else -> item?.midiNotes ?: listOf(MidiNote("def", 60, 0f, 2f, 0.8f))
        }

        val instrumentId = when (sampleId) {
            "smp_kick_808", "smp_hat_trap", "smp_shot_808_bass" -> "ELECTRONIC_DRUM_KIT"
            "smp_snare_crisp", "smp_break_lofi", "smp_shot_rim" -> "ACOUSTIC_DRUM_KIT"
            "smp_shot_gong" -> "GAMELAN"
            "smp_loop_chord_rhodes" -> "RHODES"
            "smp_loop_arp_mint" -> "SYNTHESIZER"
            "smp_loop_angklung" -> "ANGKLUNG"
            "smp_amb_rain", "smp_amb_shimmer" -> "AMBIENT_PAD"
            "smp_cin_impact" -> "TIMPANI"
            "smp_cin_strings" -> "VIOLA"
            "smp_vox_chop", "smp_vox_harmony" -> "AMBIENT_PAD"
            "smp_inst_guitar" -> "CLASSICAL_GUITAR"
            "smp_inst_suling" -> "SULING"
            else -> item?.instrumentHint ?: "GRAND_PIANO"
        }

        val samplesPerBeat = (60f / effectiveBpm * SAMPLE_RATE).toInt()
        val eventsBySample = mutableMapOf<Int, MutableList<Pair<Boolean, Int>>>()
        for (n in notes) {
            val startS = (n.startBeat * samplesPerBeat).toInt().coerceIn(0, totalSamples - 1)
            val endS = ((n.startBeat + n.durationBeats) * samplesPerBeat).toInt().coerceIn(startS + 64, totalSamples - 1)
            eventsBySample.getOrPut(startS) { mutableListOf() }.add(true to n.pitch)
            eventsBySample.getOrPut(endS) { mutableListOf() }.add(false to n.pitch)
        }

        val chunk = 512
        val tmpL = FloatArray(chunk)
        val tmpR = FloatArray(chunk)
        var pos = 0
        while (pos < totalSamples) {
            val count = min(chunk, totalSamples - pos)
            for (s in pos until pos + count) {
                eventsBySample[s]?.forEach { (on, pitch) ->
                    if (on) synth.noteOn("sample", pitch, 0.85f, instrumentId)
                    else synth.noteOff("sample", pitch)
                }
            }
            synth.renderTrack("sample", tmpL, tmpR, count)
            for (i in 0 until count) {
                left[pos + i] = (tmpL[i] + tmpR[i]) * 0.5f
            }
            pos += count
        }
        return left
    }

    fun computeWaveformPeaks(samples: FloatArray, bins: Int = 48): List<Float> {
        if (samples.isEmpty()) return List(bins) { 0.1f }
        val step = (samples.size / bins).coerceAtLeast(1)
        return (0 until bins).map { b ->
            val start = b * step
            val end = min(samples.size, start + step)
            var maxVal = 0f
            for (i in start until end) {
                val a = abs(samples[i])
                if (a > maxVal) maxVal = a
            }
            maxVal.coerceIn(0.05f, 1f)
        }
    }

    fun readWavMonoFloat(file: File): FloatArray? {
        return try {
            if (!file.exists() || file.length() < 44L) return null
            val bytes = FileInputStream(file).use { it.readBytes() }
            if (bytes.size < 44) return null
            // Check RIFF header
            val header = String(bytes, 0, 4)
            if (header != "RIFF") return null
            val channels = ByteBuffer.wrap(bytes, 22, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt().coerceAtLeast(1)
            val dataOffset = findWavDataOffset(bytes)
            val pcmByteCount = bytes.size - dataOffset
            val frameCount = pcmByteCount / (2 * channels)
            if (frameCount <= 0) return null
            val out = FloatArray(frameCount)
            val bb = ByteBuffer.wrap(bytes, dataOffset, frameCount * 2 * channels).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frameCount) {
                var sum = 0f
                for (c in 0 until channels) {
                    sum += bb.short / 32768f
                }
                out[i] = sum / channels
            }
            out
        } catch (_: Exception) {
            null
        }
    }

    private fun findWavDataOffset(bytes: ByteArray): Int {
        var idx = 12
        while (idx + 8 < bytes.size) {
            val id = String(bytes, idx, 4)
            val size = ByteBuffer.wrap(bytes, idx + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (id == "data") return idx + 8
            idx += 8 + size.coerceAtLeast(0)
        }
        return 44
    }

    fun writeMonoWav(file: File, samples: FloatArray, sampleRate: Int = SAMPLE_RATE) {
        file.parentFile?.mkdirs()
        val numBytes = samples.size * 2
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            raf.writeBytes("RIFF")
            raf.writeIntLE(36 + numBytes)
            raf.writeBytes("WAVE")
            raf.writeBytes("fmt ")
            raf.writeIntLE(16)
            raf.writeShortLE(1) // PCM
            raf.writeShortLE(1) // Mono
            raf.writeIntLE(sampleRate)
            raf.writeIntLE(sampleRate * 2)
            raf.writeShortLE(2)
            raf.writeShortLE(16)
            raf.writeBytes("data")
            raf.writeIntLE(numBytes)
            val buf = ByteBuffer.allocate(numBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                val pcm = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                buf.putShort(pcm)
            }
            raf.write(buf.array())
        }
    }

    fun writeStereoWav(file: File, left: FloatArray, right: FloatArray, sampleRate: Int = SAMPLE_RATE) {
        file.parentFile?.mkdirs()
        val frames = min(left.size, right.size)
        val numBytes = frames * 4
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            raf.writeBytes("RIFF")
            raf.writeIntLE(36 + numBytes)
            raf.writeBytes("WAVE")
            raf.writeBytes("fmt ")
            raf.writeIntLE(16)
            raf.writeShortLE(1) // PCM
            raf.writeShortLE(2) // Stereo
            raf.writeIntLE(sampleRate)
            raf.writeIntLE(sampleRate * 4)
            raf.writeShortLE(4)
            raf.writeShortLE(16)
            raf.writeBytes("data")
            raf.writeIntLE(numBytes)
            val buf = ByteBuffer.allocate(numBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                buf.putShort((left[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                buf.putShort((right[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            }
            raf.write(buf.array())
        }
    }

    fun importAudioUriToWav(context: Context, uri: Uri, destWavFile: File): FloatArray? {
        return try {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)
            var audioTrackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || format == null) {
                extractor.release()
                return null
            }
            extractor.selectTrack(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1
            val srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else SAMPLE_RATE

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val decodedFloats = ArrayList<Float>(SAMPLE_RATE * 10)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxSamples = SAMPLE_RATE * 30 // cap import at 30s for mobile RAM safety

            while (!outputDone && decodedFloats.size < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val shorts = ShortArray(shortBuf.remaining())
                        shortBuf.get(shorts)
                        var idx = 0
                        while (idx + channels <= shorts.size && decodedFloats.size < maxSamples) {
                            var sum = 0f
                            for (c in 0 until channels) sum += shorts[idx + c] / 32768f
                            decodedFloats.add(sum / channels)
                            idx += channels
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
            codec.stop()
            codec.release()
            extractor.release()

            val raw = decodedFloats.toFloatArray()
            val resampled = if (srcRate != SAMPLE_RATE && raw.isNotEmpty()) {
                val ratio = srcRate.toDouble() / SAMPLE_RATE.toDouble()
                val outLen = (raw.size / ratio).toInt().coerceAtLeast(1)
                FloatArray(outLen) { idx ->
                    val srcPos = (idx * ratio).toInt().coerceIn(0, raw.lastIndex)
                    raw[srcPos]
                }
            } else {
                raw
            }
            if (resampled.isNotEmpty()) {
                writeMonoWav(destWavFile, resampled, SAMPLE_RATE)
            }
            resampled
        } catch (_: Exception) {
            null
        }
    }

    private fun RandomAccessFile.writeIntLE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun RandomAccessFile.writeShortLE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }
}
