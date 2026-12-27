package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.model.AudioTake
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RecordingUiState(
    val isCountingDown: Boolean = false,
    val countdownBeat: Int = 0,
    val isRecording: Boolean = false,
    val inputPeak: Float = 0f,
    val elapsedBeats: Float = 0f,
    val punchInEnabled: Boolean = false,
    val punchInBeat: Float = 0f,
    val punchOutBeat: Float = 16f,
)

class RecordingEngine(
    private val context: Context,
    private val audioEngine: MultitrackAudioEngine,
) {
    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    private var recordJob: Job? = null
    private var recordedSamples = ArrayList<Float>()
    private var currentDestFile: File? = null
    private var currentBpm: Int = 118

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun togglePunchIn(enabled: Boolean, punchInBeat: Float, punchOutBeat: Float) {
        _state.value = _state.value.copy(
            punchInEnabled = enabled,
            punchInBeat = punchInBeat.coerceAtLeast(0f),
            punchOutBeat = maxOf(punchInBeat + 1f, punchOutBeat),
        )
    }

    fun startMicrophoneRecording(
        scope: CoroutineScope,
        bpm: Int,
        withCountdown: Boolean,
        takeLabel: String,
        onError: (String) -> Unit,
        onFinished: (AudioTake) -> Unit,
    ) {
        if (!hasRecordPermission()) {
            onError("Microphone permission is required to record audio.")
            return
        }
        if (recordJob?.isActive == true) return

        currentBpm = bpm.coerceIn(40, 240)
        val audioDir = File(context.filesDir, "echoforge_audio").apply { mkdirs() }
        val file = File(audioDir, "rec_${System.currentTimeMillis()}.wav")
        currentDestFile = file
        recordedSamples = ArrayList(SampleAudioGenerator.SAMPLE_RATE * 10)

        recordJob = scope.launch(Dispatchers.IO) {
            try {
                if (withCountdown) {
                    val beatMs = (60_000L / currentBpm).coerceAtLeast(200L)
                    for (beat in 1..4) {
                        if (!isActive) return@launch
                        _state.value = _state.value.copy(isCountingDown = true, countdownBeat = beat)
                        audioEngine.triggerClick(downbeat = beat == 1)
                        delay(beatMs)
                    }
                }

                _state.value = _state.value.copy(
                    isCountingDown = false,
                    countdownBeat = 0,
                    isRecording = true,
                    elapsedBeats = 0f,
                )

                val minBuf = AudioRecord.getMinBufferSize(
                    SampleAudioGenerator.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(2048)

                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SampleAudioGenerator.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2,
                )

                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    _state.value = _state.value.copy(isRecording = false, isCountingDown = false)
                    onError("Could not initialize microphone hardware.")
                    return@launch
                }

                val readBuf = ShortArray(1024)
                val samplesPerBeat = (60f / currentBpm * SampleAudioGenerator.SAMPLE_RATE)
                val punchIn = _state.value.punchInEnabled
                val punchLenBeats = (_state.value.punchOutBeat - _state.value.punchInBeat).coerceAtLeast(1f)

                audioEngine.play()
                recorder.startRecording()

                try {
                    while (isActive && _state.value.isRecording) {
                        val read = recorder.read(readBuf, 0, readBuf.size)
                        if (read > 0) {
                            var peak = 0f
                            for (i in 0 until read) {
                                val f = readBuf[i] / 32768f
                                recordedSamples.add(f)
                                val a = abs(f)
                                if (a > peak) peak = a
                            }
                            val elapsed = recordedSamples.size / samplesPerBeat
                            _state.value = _state.value.copy(
                                inputPeak = peak.coerceIn(0f, 1f),
                                elapsedBeats = elapsed,
                            )
                            if (punchIn && elapsed >= punchLenBeats) {
                                _state.value = _state.value.copy(isRecording = false)
                            }
                        }
                    }
                } finally {
                    try {
                        recorder.stop()
                    } catch (_: Exception) {
                    }
                    recorder.release()
                    audioEngine.pause()
                }

                val pcm = recordedSamples.toFloatArray()
                if (pcm.isNotEmpty()) {
                    SampleAudioGenerator.writeMonoWav(file, pcm, SampleAudioGenerator.SAMPLE_RATE)
                    val peaks = SampleAudioGenerator.computeWaveformPeaks(pcm, 48)
                    val durationBeats = (pcm.size / samplesPerBeat).coerceAtLeast(0.5f)
                    onFinished(
                        AudioTake(
                            id = "take_${System.currentTimeMillis()}",
                            label = takeLabel,
                            filePath = file.absolutePath,
                            durationBeats = durationBeats,
                            waveformPeaks = peaks,
                        ),
                    )
                }
            } catch (e: SecurityException) {
                onError("Microphone permission denied.")
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Recording failed.")
            } finally {
                _state.value = _state.value.copy(
                    isCountingDown = false,
                    countdownBeat = 0,
                    isRecording = false,
                    inputPeak = 0f,
                )
            }
        }
    }

    fun stopRecording() {
        _state.value = _state.value.copy(isRecording = false, isCountingDown = false)
    }
}
