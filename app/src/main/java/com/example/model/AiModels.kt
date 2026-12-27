package com.example.model

enum class AiPermissionMode(val label: String, val description: String) {
    SUGGESTION(
        label = "Suggestion",
        description = "Gemini analyzes and recommends changes only. Project stays untouched.",
    ),
    APPROVAL(
        label = "Approval",
        description = "Gemini prepares structured proposals. Every edit requires your explicit approval.",
    ),
    AUTONOMOUS(
        label = "Autonomous",
        description = "Gemini executes pre-authorized non-destructive edits within your safety limits.",
    ),
}

enum class AiCommandCategory(val label: String) {
    ADD_INSTRUMENT_TRACK("Add Track & Instrument"),
    MIX_LEVELS("Volume & Pan Mix"),
    EFFECTS("Add / Tune Audio Effects"),
    MIDI_COMPOSITION("Generate MIDI Clips"),
    TEMPO_ARRANGEMENT("Tempo & Duplicate"),
}

data class AutonomousLimits(
    val allowedCategories: Set<AiCommandCategory> = setOf(
        AiCommandCategory.ADD_INSTRUMENT_TRACK,
        AiCommandCategory.MIX_LEVELS,
        AiCommandCategory.EFFECTS,
        AiCommandCategory.MIDI_COMPOSITION,
    ),
    val maxTracksPerAction: Int = 2,
    val maxVolumeBoost: Float = 1.15f,
    val allowDestructiveWithoutConfirm: Boolean = false,
)

enum class AiCommandType {
    ADD_TRACK,
    RENAME_TRACK,
    CHANGE_INSTRUMENT,
    ADD_EFFECT,
    ADJUST_EFFECT,
    SET_VOLUME,
    SET_PAN,
    CREATE_MIDI_CLIP,
    DUPLICATE_TRACK,
    SET_BPM,
}

data class AiProjectCommand(
    val type: AiCommandType,
    val category: AiCommandCategory,
    val targetTrackId: String? = null,
    val targetTrackName: String? = null,
    val newName: String? = null,
    val instrumentId: String? = null,
    val effectType: String? = null,
    val wetDry: Float? = null,
    val effectParams: Map<String, Float> = emptyMap(),
    val volume: Float? = null,
    val pan: Float? = null,
    val bpm: Int? = null,
    val clipName: String? = null,
    val startBeat: Float = 0f,
    val lengthBeats: Float = 8f,
    val notes: List<MidiNote> = emptyList(),
    val summary: String = "",
)

data class AiEditProposal(
    val id: String,
    val title: String,
    val targetDescription: String,
    val expectedResult: String,
    val commands: List<AiProjectCommand>,
    val status: ProposalStatus = ProposalStatus.PENDING,
)

enum class ProposalStatus { PENDING, APPROVED, REJECTED, AUTO_APPLIED }

data class AiAudioAnalysis(
    val estimatedKey: String,
    val tempoAndGroove: String,
    val mixBalance: String,
    val frequencyConflicts: String,
    val arrangementAndMood: String,
    val topRecommendations: List<String>,
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val attachedAudioLabel: String? = null,
    val analysis: AiAudioAnalysis? = null,
    val proposal: AiEditProposal? = null,
)

data class AiEditHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val title: String,
    val summary: String,
    val checkpointId: String,
    val modeUsed: AiPermissionMode,
    val rolledBack: Boolean = false,
)
