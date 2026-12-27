package com.example.daw

import com.example.audio.ExportResult
import com.example.audio.SynthDeckParams
import com.example.data.local.StudioSettings
import com.example.model.AiChatMessage
import com.example.model.AiEditHistoryEntry
import com.example.model.AiEditProposal
import com.example.model.BuiltInSampleLibrary
import com.example.model.CustomEffectPreset
import com.example.model.ExportFormat
import com.example.model.ProjectCheckpoint
import com.example.model.SampleCategory
import com.example.model.SampleItem
import com.example.model.SnapGrid
import com.example.model.StudioProject
import com.example.model.TimelineClip

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Ready(val projects: List<StudioProject>) : ProjectsUiState
    data class Error(val message: String) : ProjectsUiState
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Thinking : AiUiState
    data class Streaming(val statusText: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class ExportUiState(
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val result: ExportResult? = null,
    val error: String? = null,
)

data class StudioUiState(
    val activeProject: StudioProject = StudioProject(),
    val selectedTrackId: String? = null,
    val selectedClipId: String? = null,
    val copiedClip: TimelineClip? = null,
    val snapGrid: SnapGrid = SnapGrid.QUARTER,
    val metronomeEnabled: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val activeInstrumentId: String = "GRAND_PIANO",
    val synthDeckParams: SynthDeckParams = SynthDeckParams(),
    val isMidiRecording: Boolean = false,
    val midiRecordStartBeat: Float = 0f,
    val sampleSearchQuery: String = "",
    val selectedSampleCategory: SampleCategory? = null,
    val previewingSampleId: String? = null,
    val allSamples: List<SampleItem> = BuiltInSampleLibrary.samples,
    val favoriteSampleIds: Set<String> = emptySet(),
    val customPresets: List<CustomEffectPreset> = emptyList(),
    val checkpoints: List<ProjectCheckpoint> = emptyList(),
    val settings: StudioSettings = StudioSettings(),
    val lastAutosaveLabel: String = "Synced",
    val statusBanner: String? = null,
)

data class AiPanelState(
    val uiState: AiUiState = AiUiState.Idle,
    val messages: List<AiChatMessage> = emptyList(),
    val editHistory: List<AiEditHistoryEntry> = emptyList(),
    val attachedAudioPath: String? = null,
    val attachedAudioLabel: String? = null,
    val isFloatingExpanded: Boolean = false,
    val previewingProposalId: String? = null,
)

enum class StudioDestination(val label: String) {
    HOME("Home"),
    STUDIO("Studio"),
    INSTRUMENTS("Instruments"),
    SAMPLES("Samples"),
    AI_PRODUCER("AI Producer"),
    PROJECTS("Projects"),
    SETTINGS("Settings"),
}

sealed interface StudioSheet {
    data object None : StudioSheet
    data class Mixer(val initialTrackId: String? = null) : StudioSheet
    data class PianoRoll(val trackId: String, val clipId: String) : StudioSheet
    data class EffectsRack(val trackId: String, val isMaster: Boolean = false) : StudioSheet
    data object ExportDialog : StudioSheet
    data object NewProjectDialog : StudioSheet
    data class RenameProjectDialog(val project: StudioProject) : StudioSheet
}
