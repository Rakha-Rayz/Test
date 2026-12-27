package com.example.ai

import android.util.Log
import com.example.model.AiAudioAnalysis
import com.example.model.AiCommandCategory
import com.example.model.AiCommandType
import com.example.model.AiEditProposal
import com.example.model.AiPermissionMode
import com.example.model.AiProjectCommand
import com.example.model.EffectType
import com.example.model.InstrumentCatalog
import com.example.model.MidiNote
import com.example.model.ProposalStatus
import com.example.model.StudioProject
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class ProducerTurnResult(
    val reply: String,
    val analysis: AiAudioAnalysis? = null,
    val proposal: AiEditProposal? = null,
)

class GeminiProducerService {

    companion object {
        private const val TAG = "GeminiProducer"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // < 20MB limit

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded",
        )
    }

    private val noteSchema = Schema.obj(
        properties = mapOf(
            "pitch" to Schema.integer(description = "MIDI note number 24..108"),
            "startBeat" to Schema.double(description = "Note start beat within clip >= 0"),
            "durationBeats" to Schema.double(description = "Note duration in beats > 0.125"),
            "velocity" to Schema.double(description = "Velocity 0.1..1.0"),
        ),
    )

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = AiCommandType.entries.map { it.name },
                description = "Exact DAW command type",
            ),
            "targetTrackId" to Schema.string(description = "Existing track id if editing an existing track", nullable = true),
            "targetTrackName" to Schema.string(description = "Track name reference", nullable = true),
            "newName" to Schema.string(description = "New track name", nullable = true),
            "instrumentId" to Schema.enumeration(
                values = InstrumentCatalog.all.map { it.id },
                description = "Valid EchoForge instrument ID",
            ),
            "effectType" to Schema.enumeration(
                values = EffectType.entries.map { it.name },
                description = "Valid EchoForge effect ID",
            ),
            "wetDry" to Schema.double(description = "Effect wet/dry 0.0..1.0", nullable = true),
            "volume" to Schema.double(description = "Track volume 0.0..1.35", nullable = true),
            "pan" to Schema.double(description = "Stereo pan -1.0..1.0", nullable = true),
            "bpm" to Schema.integer(description = "Project tempo 40..240", nullable = true),
            "clipName" to Schema.string(description = "MIDI clip title", nullable = true),
            "startBeat" to Schema.double(description = "Clip start beat >= 0", nullable = true),
            "lengthBeats" to Schema.double(description = "Clip length in beats", nullable = true),
            "notes" to Schema.array(items = noteSchema, description = "MIDI notes to insert", nullable = true),
            "summary" to Schema.string(description = "Human readable explanation of this single command"),
        ),
        optionalProperties = listOf(
            "targetTrackId", "targetTrackName", "newName", "instrumentId",
            "effectType", "wetDry", "volume", "pan", "bpm",
            "clipName", "startBeat", "lengthBeats", "notes",
        ),
    )

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "estimatedKey" to Schema.string(description = "Detected or current key and scale"),
            "tempoAndGroove" to Schema.string(description = "Rhythm, timing, and tempo evaluation"),
            "mixBalance" to Schema.string(description = "Volume, stereo width, and arrangement balance"),
            "frequencyConflicts" to Schema.string(description = "Potential low/mid/high masking or clashes"),
            "arrangementAndMood" to Schema.string(description = "Song structure and emotional atmosphere"),
            "topRecommendations" to Schema.array(items = Schema.string(), description = "3-5 actionable producer recommendations"),
        ),
    )

    private val proposalSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short title of the proposed studio edit"),
            "targetDescription" to Schema.string(description = "Which tracks/instruments/effects will change"),
            "expectedResult" to Schema.string(description = "Expected musical and sonic outcome"),
            "commands" to Schema.array(items = commandSchema, description = "Structured DAW commands to apply"),
        ),
    )

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Conversational producer response in the user's language (English or Indonesian)"),
            "analysis" to analysisSchema,
            "proposal" to proposalSchema,
        ),
        optionalProperties = listOf("analysis", "proposal"),
    )

    private val systemInstructionContent: Content = content {
        text(
            """
            You are "Gemini Music Producer", an expert collaborative music producer, mixing engineer, and arranger inside EchoForge Studio.
            You understand both Indonesian and English fluently — always reply in the language the user used (or Indonesian if they wrote in Indonesian).
            You receive the live state of the user's DAW project (BPM, key, tracks, instruments, MIDI clips, insert effects, master chain) and optionally an attached WAV audio clip.
            Rules:
            1. Always reference actual track IDs, names, instruments, and musical context from the project.
            2. When the user asks for edits, arrangements, melodies, chords, basslines, drums, mixing, or mastering AND permissionMode is APPROVAL or AUTONOMOUS, provide a concrete `proposal` with valid `commands` (using exact instrument IDs and effect types from the schema).
            3. When permissionMode is SUGGESTION, do NOT return a `proposal` — give rich technical recommendations and MIDI/mix guidance in `reply` and `analysis` only.
            4. For MIDI melodies/chords/basslines/drums, generate musical, well-voiced MIDI notes aligned to the project's BPM, key, and bar grid (4 beats/bar).
            5. Never propose destructive deletions. Only non-destructive additions, mixing adjustments, effects, and MIDI clips.
            """.trimIndent(),
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@GeminiProducerService.responseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemInstructionContent,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemInstructionContent,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun askProducer(
        userPrompt: String,
        project: StudioProject,
        permissionMode: AiPermissionMode,
        attachedWavBytes: ByteArray? = null,
        attachedAudioLabel: String? = null,
        onStreamingText: (String) -> Unit = {},
    ): ProducerTurnResult {
        val contextSummary = buildProjectContextPrompt(project, permissionMode, attachedAudioLabel)

        val requestContent = content {
            if (attachedWavBytes != null && attachedWavBytes.size < MAX_INLINE_AUDIO_BYTES) {
                inlineData(attachedWavBytes, "audio/wav")
            }
            text("$contextSummary\n\nUSER REQUEST:\n$userPrompt")
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingText("Composing producer analysis & session updates...")
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        return parseProducerResponse(jsonString, permissionMode)
    }

    private fun buildProjectContextPrompt(
        project: StudioProject,
        permissionMode: AiPermissionMode,
        attachedAudioLabel: String?,
    ): String {
        val tracksDesc = if (project.tracks.isEmpty()) {
            "No tracks yet."
        } else {
            project.tracks.joinToString("\n") { t ->
                val fx = if (t.effects.isEmpty()) "None" else t.effects.joinToString { "${it.type.name}(wet=${"%.2f".format(it.wetDry)},bypass=${it.bypassed})" }
                val clips = if (t.clips.isEmpty()) "empty" else t.clips.joinToString { c ->
                    "${c.name}[@${c.startBeat}..${c.endBeat}b, notes=${c.notes.size}]"
                }
                "- Track id='${t.id}', name='${t.name}', type=${t.type.name}, instrument=${t.instrumentId}, vol=${"%.2f".format(t.volume)}, pan=${"%.2f".format(t.pan)}, muted=${t.muted}, solo=${t.solo}, fx=[$fx], clips=[$clips]"
            }
        }
        val masterFx = if (project.masterEffects.isEmpty()) "None" else project.masterEffects.joinToString { it.type.name }
        val audioNote = if (!attachedAudioLabel.isNullOrBlank()) "\nATTACHED AUDIO: $attachedAudioLabel (listen closely to pitch, rhythm, dynamics, and timbre)." else ""

        return """
            CURRENT PROJECT STATE:
            Title: ${project.title}
            BPM: ${project.bpm}, Time Signature: ${project.timeSignatureNum}/${project.timeSignatureDen}, Key: ${project.musicalKey}
            Loop: ${project.loopEnabled} (${project.loopStartBeat}..${project.loopEndBeat} beats), Master Volume: ${"%.2f".format(project.masterVolume)}
            Master FX: $masterFx
            Permission Mode: ${permissionMode.name}
            TRACKS:
            $tracksDesc$audioNote
        """.trimIndent()
    }

    private fun parseProducerResponse(rawJson: String, mode: AiPermissionMode): ProducerTurnResult {
        val root = JSONObject(rawJson)
        val reply = root.optString("reply", "").ifBlank { "Analysis ready." }

        val analysisObj = root.optJSONObject("analysis")
        val analysis = analysisObj?.let { a ->
            val recsArr = a.optJSONArray("topRecommendations") ?: JSONArray()
            val recs = (0 until recsArr.length()).mapNotNull { idx -> recsArr.optString(idx).takeIf { it.isNotBlank() } }
            AiAudioAnalysis(
                estimatedKey = a.optString("estimatedKey", "A Minor"),
                tempoAndGroove = a.optString("tempoAndGroove", ""),
                mixBalance = a.optString("mixBalance", ""),
                frequencyConflicts = a.optString("frequencyConflicts", ""),
                arrangementAndMood = a.optString("arrangementAndMood", ""),
                topRecommendations = recs,
            )
        }

        val proposalObj = if (mode == AiPermissionMode.SUGGESTION) null else root.optJSONObject("proposal")
        val proposal = proposalObj?.let { p ->
            val cmdArr = p.optJSONArray("commands") ?: JSONArray()
            val commands = (0 until cmdArr.length()).mapNotNull { idx ->
                cmdArr.optJSONObject(idx)?.let { parseCommand(it) }
            }
            if (commands.isEmpty()) {
                null
            } else {
                AiEditProposal(
                    id = "prop_${System.currentTimeMillis()}",
                    title = p.optString("title", "AI Studio Enhancement"),
                    targetDescription = p.optString("targetDescription", "Active Project"),
                    expectedResult = p.optString("expectedResult", "Improved musicality & mix balance"),
                    commands = commands,
                    status = ProposalStatus.PENDING,
                )
            }
        }

        return ProducerTurnResult(reply = reply, analysis = analysis, proposal = proposal)
    }

    private fun parseCommand(obj: JSONObject): AiProjectCommand? {
        val typeStr = obj.optString("type", "")
        val type = AiCommandType.entries.firstOrNull { it.name == typeStr } ?: return null
        val category = when (type) {
            AiCommandType.ADD_TRACK, AiCommandType.RENAME_TRACK, AiCommandType.CHANGE_INSTRUMENT -> AiCommandCategory.ADD_INSTRUMENT_TRACK
            AiCommandType.SET_VOLUME, AiCommandType.SET_PAN -> AiCommandCategory.MIX_LEVELS
            AiCommandType.ADD_EFFECT, AiCommandType.ADJUST_EFFECT -> AiCommandCategory.EFFECTS
            AiCommandType.CREATE_MIDI_CLIP -> AiCommandCategory.MIDI_COMPOSITION
            AiCommandType.DUPLICATE_TRACK, AiCommandType.SET_BPM -> AiCommandCategory.TEMPO_ARRANGEMENT
        }

        val notesArr = obj.optJSONArray("notes")
        val notes = if (notesArr != null) {
            (0 until notesArr.length()).mapNotNull { i ->
                val n = notesArr.optJSONObject(i) ?: return@mapNotNull null
                MidiNote(
                    id = "ai_n_${System.nanoTime()}_$i",
                    pitch = n.optInt("pitch", 60).coerceIn(24, 108),
                    startBeat = n.optDouble("startBeat", 0.0).toFloat().coerceIn(0f, 128f),
                    durationBeats = n.optDouble("durationBeats", 0.5).toFloat().coerceIn(0.125f, 16f),
                    velocity = n.optDouble("velocity", 0.82).toFloat().coerceIn(0.1f, 1f),
                )
            }
        } else {
            emptyList()
        }

        val rawInst = obj.optString("instrumentId", "").takeIf { it.isNotBlank() }
        val validatedInst = rawInst?.let { InstrumentCatalog.byId(it).id }
        val rawFx = obj.optString("effectType", "").takeIf { it.isNotBlank() }
        val validatedFx = rawFx?.let { EffectType.byName(it).name }

        return AiProjectCommand(
            type = type,
            category = category,
            targetTrackId = obj.optString("targetTrackId", "").takeIf { it.isNotBlank() && it != "null" },
            targetTrackName = obj.optString("targetTrackName", "").takeIf { it.isNotBlank() && it != "null" },
            newName = obj.optString("newName", "").takeIf { it.isNotBlank() && it != "null" },
            instrumentId = validatedInst,
            effectType = validatedFx,
            wetDry = if (obj.has("wetDry") && !obj.isNull("wetDry")) obj.optDouble("wetDry").toFloat().coerceIn(0f, 1f) else null,
            volume = if (obj.has("volume") && !obj.isNull("volume")) obj.optDouble("volume").toFloat().coerceIn(0f, 1.35f) else null,
            pan = if (obj.has("pan") && !obj.isNull("pan")) obj.optDouble("pan").toFloat().coerceIn(-1f, 1f) else null,
            bpm = if (obj.has("bpm") && !obj.isNull("bpm")) obj.optInt("bpm").coerceIn(40, 240) else null,
            clipName = obj.optString("clipName", "").takeIf { it.isNotBlank() && it != "null" },
            startBeat = obj.optDouble("startBeat", 0.0).toFloat().coerceIn(0f, 256f),
            lengthBeats = obj.optDouble("lengthBeats", 8.0).toFloat().coerceIn(1f, 64f),
            notes = notes,
            summary = obj.optString("summary", type.name),
        )
    }
}
