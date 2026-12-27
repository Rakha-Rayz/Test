package com.example.daw

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiPermissionManager
import com.example.ai.GeminiProducerService
import com.example.ai.PermissionDecision
import com.example.audio.ExportEngine
import com.example.audio.MultitrackAudioEngine
import com.example.audio.RecordingEngine
import com.example.audio.RecordingUiState
import com.example.audio.SampleAudioGenerator
import com.example.audio.SynthDeckParams
import com.example.data.local.FavoriteSampleEntity
import com.example.data.local.ImportedSampleEntity
import com.example.data.local.SampleDatabase
import com.example.data.local.StudioPreferences
import com.example.data.remote.ProjectRepository
import com.example.model.AiChatMessage
import com.example.model.AiCommandCategory
import com.example.model.AiEditProposal
import com.example.model.AiPermissionMode
import com.example.model.BuiltInSampleLibrary
import com.example.model.DawTrack
import com.example.model.EffectInstance
import com.example.model.EffectType
import com.example.model.ExportFormat
import com.example.model.InstrumentCatalog
import com.example.model.MidiNote
import com.example.model.ProjectCheckpoint
import com.example.model.ProposalStatus
import com.example.model.SampleCategory
import com.example.model.SampleItem
import com.example.model.SnapGrid
import com.example.model.StudioProject
import com.example.model.TimelineClip
import com.example.model.TrackMeterLevel
import com.example.model.TrackType
import com.example.ui.theme.TrackColorPalette
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StudioViewModel(
    private val app: Application,
    private val currentUserId: String,
    private val repository: ProjectRepository,
    private val sampleDb: SampleDatabase,
    private val preferences: StudioPreferences,
    private val geminiService: GeminiProducerService,
    private val permissionManager: AiPermissionManager,
) : ViewModel() {

    companion object {
        private const val TAG = "StudioViewModel"
    }

    val audioEngine = MultitrackAudioEngine()
    val recordingEngine = RecordingEngine(app, audioEngine)
    private val exportEngine = ExportEngine(app)
    private val commandExecutor = DawCommandExecutor()

    private val _studioState = MutableStateFlow(StudioUiState())
    val studioState: StateFlow<StudioUiState> = _studioState.asStateFlow()

    private val _aiState = MutableStateFlow(
        AiPanelState(
            messages = listOf(
                AiChatMessage(
                    id = "welcome_msg",
                    isUser = false,
                    text = "Welcome to EchoForge. I am Gemini Music Producer — ask me in English or Indonesian to analyze your mix, suggest arrangements, compose MIDI melodies, or add effects.",
                ),
            ),
        ),
    )
    val aiState: StateFlow<AiPanelState> = _aiState.asStateFlow()

    private val _exportState = MutableStateFlow(ExportUiState())
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
    val playheadBeat: StateFlow<Float> = audioEngine.playheadBeat
    val trackMeters: StateFlow<Map<String, TrackMeterLevel>> = audioEngine.trackMeters
    val masterMeter: StateFlow<TrackMeterLevel> = audioEngine.masterMeter
    val recordingState: StateFlow<RecordingUiState> = recordingEngine.state

    val projectsState: StateFlow<ProjectsUiState> = repository.observeProjects(currentUserId)
        .map<List<StudioProject>, ProjectsUiState> { ProjectsUiState.Ready(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Failed to observe projects", root)
            emit(ProjectsUiState.Error(root.message ?: "Unable to sync projects."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProjectsUiState.Loading)

    private val activeProjectIdFlow = MutableStateFlow("")
    private var autosaveJob: Job? = null
    private var hasSeededInitialProject = false
    private val liveMidiRecordedNotes = mutableListOf<MidiNote>()
    private val liveMidiNoteStartBeats = mutableMapOf<Int, Float>()

    init {
        audioEngine.startEngine()
        observeSettingsAndLocalSamples()
        observeCloudProjects()
        observeCheckpointsAndPresets()
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }

    private fun observeSettingsAndLocalSamples() {
        viewModelScope.launch {
            combine(
                preferences.settingsFlow,
                sampleDb.sampleDao().observeFavoriteIds(),
                sampleDb.sampleDao().observeImportedSamples(),
            ) { settings, favIds, imported ->
                Triple(settings, favIds, imported)
            }.collect { (settings, favIds, imported) ->
                val importedItems = imported.map {
                    SampleItem(
                        id = it.id,
                        name = it.name,
                        category = SampleCategory.entries.firstOrNull { c -> c.name == it.category } ?: SampleCategory.ONE_SHOTS,
                        bpm = it.bpm,
                        musicalKey = it.musicalKey,
                        durationBeats = it.durationBeats,
                        licenseInfo = "User Imported Asset",
                        isImported = true,
                        localFilePath = it.localFilePath,
                    )
                }
                _studioState.update {
                    it.copy(
                        settings = settings,
                        favoriteSampleIds = favIds.toSet(),
                        allSamples = importedItems + BuiltInSampleLibrary.samples,
                    )
                }
            }
        }
    }

    private fun observeCloudProjects() {
        viewModelScope.launch {
            projectsState.collect { state ->
                if (state is ProjectsUiState.Ready) {
                    val list = state.projects
                    if (list.isEmpty() && !hasSeededInitialProject) {
                        hasSeededInitialProject = true
                        createNewProject("Obsidian Pulse", starterTemplate = true)
                    } else if (list.isNotEmpty() && _studioState.value.activeProject.id.isBlank()) {
                        openProject(list.first())
                    }
                }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeCheckpointsAndPresets() {
        viewModelScope.launch {
            activeProjectIdFlow.flatMapLatest { projId ->
                if (projId.isBlank()) flowOf(emptyList())
                else repository.observeCheckpoints(currentUserId, projId).catch { emit(emptyList()) }
            }.collect { cps ->
                _studioState.update { it.copy(checkpoints = cps) }
            }
        }
        viewModelScope.launch {
            repository.observePresets(currentUserId)
                .catch { emit(emptyList()) }
                .collect { presets ->
                    _studioState.update { it.copy(customPresets = presets) }
                }
        }
    }

    fun openProject(project: StudioProject) {
        audioEngine.stop()
        commandExecutor.clearHistory()
        activeProjectIdFlow.value = project.id
        _studioState.update {
            it.copy(
                activeProject = project,
                selectedTrackId = project.tracks.firstOrNull()?.id,
                selectedClipId = project.tracks.firstOrNull()?.clips?.firstOrNull()?.id,
                canUndo = false,
                canRedo = false,
                activeInstrumentId = project.tracks.firstOrNull()?.instrumentId ?: "GRAND_PIANO",
            )
        }
        audioEngine.updateProject(project)
    }

    fun createNewProject(title: String, starterTemplate: Boolean = true) {
        viewModelScope.launch {
            val base = if (starterTemplate) {
                ProjectRepository.buildStarterProject(currentUserId, title.ifBlank { "New Studio Session" })
            } else {
                StudioProject(
                    userId = currentUserId,
                    title = title.ifBlank { "Empty Session" },
                    tracks = listOf(
                        DawTrack(
                            id = "trk_${System.currentTimeMillis()}",
                            name = "Grand Piano",
                            type = TrackType.MIDI,
                            instrumentId = "GRAND_PIANO",
                            colorHex = TrackColorPalette[0],
                        ),
                    ),
                )
            }
            repository.createProject(base).onSuccess { created ->
                openProject(created)
                showBanner("Created \"${created.title}\"")
            }.onFailure { err ->
                showBanner(err.localizedMessage ?: "Failed to create project")
            }
        }
    }

    fun renameProject(project: StudioProject, newTitle: String) {
        val clean = newTitle.trim().take(80)
        if (clean.isBlank()) return
        val updated = project.copy(title = clean)
        if (updated.id == _studioState.value.activeProject.id) {
            _studioState.update { it.copy(activeProject = updated) }
        }
        viewModelScope.launch {
            repository.updateProject(updated).onSuccess { showBanner("Renamed to $clean") }
        }
    }

    fun duplicateProject(project: StudioProject) {
        viewModelScope.launch {
            val dup = project.copy(
                id = "",
                title = "${project.title} Copy".take(80),
                createdAt = null,
                updatedAt = null,
            )
            repository.createProject(dup).onSuccess { created ->
                showBanner("Duplicated \"${created.title}\"")
            }
        }
    }

    fun deleteProject(project: StudioProject) {
        viewModelScope.launch {
            repository.deleteProject(project.id).onSuccess {
                if (project.id == _studioState.value.activeProject.id) {
                    _studioState.update { it.copy(activeProject = StudioProject()) }
                    activeProjectIdFlow.value = ""
                }
                showBanner("Deleted \"${project.title}\"")
            }
        }
    }

    fun createManualCheckpoint(label: String = "Manual Snapshot") {
        val proj = _studioState.value.activeProject
        if (proj.id.isBlank()) return
        viewModelScope.launch {
            repository.createCheckpoint(proj, label, "USER").onSuccess {
                showBanner("Saved checkpoint: $label")
            }
        }
    }

    fun restoreCheckpoint(cp: ProjectCheckpoint) {
        val current = _studioState.value.activeProject
        if (current.id.isBlank()) return
        mutateProject(recordUndo = true) { proj ->
            proj.copy(bpm = cp.bpm, tracks = cp.tracks, masterEffects = cp.masterEffects)
        }
        showBanner("Restored checkpoint \"${cp.label}\"")
    }

    // --- Transport & Audio Controls ---

    fun togglePlayPause() {
        if (audioEngine.isPlaying.value) {
            if (_studioState.value.isMidiRecording) stopMidiRecording()
            audioEngine.pause()
        } else {
            audioEngine.play()
        }
    }

    fun stopPlayback() {
        if (_studioState.value.isMidiRecording) stopMidiRecording()
        audioEngine.stop()
    }

    fun seekToBeat(beat: Float) {
        audioEngine.seekToBeat(beat)
    }

    fun toggleLoop() {
        mutateProject { it.copy(loopEnabled = !it.loopEnabled) }
    }

    fun setLoopRange(startBeat: Float, endBeat: Float) {
        mutateProject { it.copy(loopStartBeat = startBeat.coerceAtLeast(0f), loopEndBeat = maxOf(startBeat + 1f, endBeat)) }
    }

    fun toggleMetronome() {
        val next = !_studioState.value.metronomeEnabled
        audioEngine.setMetronomeEnabled(next)
        _studioState.update { it.copy(metronomeEnabled = next) }
    }

    fun setBpm(bpm: Int) {
        mutateProject { it.copy(bpm = bpm.coerceIn(40, 240)) }
    }

    fun setTimeSignature(num: Int, den: Int) {
        mutateProject { it.copy(timeSignatureNum = num.coerceIn(2, 12), timeSignatureDen = den) }
    }

    fun setSnapGrid(snap: SnapGrid) {
        _studioState.update { it.copy(snapGrid = snap) }
    }

    fun undo() {
        val current = _studioState.value.activeProject
        val prev = commandExecutor.undo(current) ?: return
        applyUpdatedProject(prev)
    }

    fun redo() {
        val current = _studioState.value.activeProject
        val next = commandExecutor.redo(current) ?: return
        applyUpdatedProject(next)
    }

    // --- Track & Clip Editing ---

    fun selectTrack(trackId: String) {
        val trk = _studioState.value.activeProject.tracks.firstOrNull { it.id == trackId }
        _studioState.update {
            it.copy(
                selectedTrackId = trackId,
                selectedClipId = trk?.clips?.firstOrNull()?.id,
                activeInstrumentId = trk?.instrumentId ?: it.activeInstrumentId,
            )
        }
    }

    fun selectClip(trackId: String, clipId: String) {
        _studioState.update { it.copy(selectedTrackId = trackId, selectedClipId = clipId) }
    }

    fun addTrack(type: TrackType, instrumentId: String = "GRAND_PIANO", name: String? = null) {
        val spec = InstrumentCatalog.byId(instrumentId)
        val newId = "trk_${System.currentTimeMillis()}"
        mutateProject(recordUndo = true) { proj ->
            val newTrack = DawTrack(
                id = newId,
                name = name ?: if (type == TrackType.AUDIO) "Audio Mic ${proj.tracks.size + 1}" else spec.name,
                type = type,
                instrumentId = spec.id,
                colorHex = TrackColorPalette[proj.tracks.size % TrackColorPalette.size],
                groupName = if (type == TrackType.DRUMS) "Rhythm" else "Main",
            )
            proj.copy(tracks = proj.tracks + newTrack)
        }
        _studioState.update { it.copy(selectedTrackId = newId, activeInstrumentId = spec.id) }
    }

    fun duplicateTrack(trackId: String) {
        mutateProject(recordUndo = true) { proj ->
            val src = proj.tracks.firstOrNull { it.id == trackId } ?: return@mutateProject proj
            val dup = src.copy(
                id = "trk_${System.currentTimeMillis()}",
                name = "${src.name} Copy",
                clips = src.clips.mapIndexed { idx, c -> c.copy(id = "${c.id}_d$idx") },
            )
            proj.copy(tracks = proj.tracks + dup)
        }
    }

    fun deleteTrack(trackId: String) {
        mutateProject(recordUndo = true) { proj ->
            val next = proj.tracks.filterNot { it.id == trackId }
            proj.copy(tracks = next)
        }
    }

    fun renameTrack(trackId: String, newName: String) {
        val clean = newName.trim().take(60)
        if (clean.isBlank()) return
        mutateProject(recordUndo = true) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(name = clean) else it })
        }
    }

    fun setTrackColor(trackId: String, colorHex: Long) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(colorHex = colorHex) else it })
        }
    }

    fun setTrackGroup(trackId: String, groupName: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(groupName = groupName.take(30)) else it })
        }
    }

    fun setTrackInstrument(trackId: String, instrumentId: String) {
        val spec = InstrumentCatalog.byId(instrumentId)
        mutateProject(recordUndo = true) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(instrumentId = spec.id) else it })
        }
        _studioState.update { it.copy(activeInstrumentId = spec.id) }
    }

    fun toggleTrackMute(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(muted = !it.muted) else it })
        }
    }

    fun toggleTrackSolo(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(solo = !it.solo) else it })
        }
    }

    fun toggleTrackArm(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(armed = !it.armed) else it })
        }
    }

    fun setTrackVolume(trackId: String, volume: Float) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(volume = volume.coerceIn(0f, 1.35f)) else it })
        }
    }

    fun setTrackPan(trackId: String, pan: Float) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(pan = pan.coerceIn(-1f, 1f)) else it })
        }
    }

    fun setMasterVolume(volume: Float) {
        mutateProject(recordUndo = false) { it.copy(masterVolume = volume.coerceIn(0f, 1.5f)) }
    }

    fun toggleTrackAutomationVisible(trackId: String) {
        mutateProject { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(automationVisible = !it.automationVisible) else it })
        }
    }

    fun addAutomationPoint(trackId: String, beat: Float, value: Float) {
        mutateProject(recordUndo = true) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) commandExecutor.addAutomationPoint(it, beat, value) else it })
        }
    }

    // --- Clip Operations (Move, Split, Trim, Cut/Copy/Paste, Quantize, MIDI Roll) ---

    fun moveClip(trackId: String, clipId: String, newStartBeat: Float) {
        val snapped = commandExecutor.snapBeat(newStartBeat, _studioState.value.snapGrid)
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trackId) trk
                    else trk.copy(clips = trk.clips.map { c -> if (c.id == clipId) c.copy(startBeat = snapped) else c })
                },
            )
        }
    }

    fun trimClipLength(trackId: String, clipId: String, newLengthBeats: Float) {
        val clamped = newLengthBeats.coerceIn(0.5f, 128f)
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trackId) trk
                    else trk.copy(clips = trk.clips.map { c -> if (c.id == clipId) c.copy(lengthBeats = clamped) else c })
                },
            )
        }
    }

    fun splitSelectedClipAtPlayhead() {
        val trkId = _studioState.value.selectedTrackId ?: return
        val clipId = _studioState.value.selectedClipId ?: return
        val beat = playheadBeat.value
        mutateProject(recordUndo = true) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trkId) commandExecutor.splitClipAtBeat(it, clipId, beat) else it })
        }
    }

    fun copySelectedClip() {
        val trkId = _studioState.value.selectedTrackId ?: return
        val clipId = _studioState.value.selectedClipId ?: return
        val clip = _studioState.value.activeProject.tracks.firstOrNull { it.id == trkId }?.clips?.firstOrNull { it.id == clipId } ?: return
        _studioState.update { it.copy(copiedClip = clip) }
        showBanner("Copied \"${clip.name}\"")
    }

    fun cutSelectedClip() {
        copySelectedClip()
        deleteSelectedClip()
    }

    fun deleteSelectedClip() {
        val trkId = _studioState.value.selectedTrackId ?: return
        val clipId = _studioState.value.selectedClipId ?: return
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trkId) trk else trk.copy(clips = trk.clips.filterNot { it.id == clipId })
                },
            )
        }
        _studioState.update { it.copy(selectedClipId = null) }
    }

    fun pasteClipToSelectedTrack() {
        val trkId = _studioState.value.selectedTrackId ?: return
        val copied = _studioState.value.copiedClip ?: return
        val start = commandExecutor.snapBeat(playheadBeat.value, _studioState.value.snapGrid)
        val newClip = copied.copy(id = "clip_${System.currentTimeMillis()}", startBeat = start)
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trkId) trk else trk.copy(clips = trk.clips + newClip)
                },
            )
        }
        _studioState.update { it.copy(selectedClipId = newClip.id) }
    }

    fun quantizeSelectedClip() {
        val trkId = _studioState.value.selectedTrackId ?: return
        val clipId = _studioState.value.selectedClipId ?: return
        val snap = _studioState.value.snapGrid
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trkId) trk
                    else trk.copy(clips = trk.clips.map { c -> if (c.id == clipId) commandExecutor.quantizeClip(c, snap) else c })
                },
            )
        }
        showBanner("Quantized to ${snap.label}")
    }

    fun createEmptyMidiClip(trackId: String, startBeat: Float = 0f, lengthBeats: Float = 8f): String {
        val clipId = "clip_${System.currentTimeMillis()}"
        val clip = TimelineClip(id = clipId, name = "MIDI Pattern", startBeat = startBeat, lengthBeats = lengthBeats)
        mutateProject(recordUndo = true) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(clips = it.clips + clip) else it })
        }
        _studioState.update { it.copy(selectedTrackId = trackId, selectedClipId = clipId) }
        return clipId
    }

    fun toggleMidiNoteInClip(trackId: String, clipId: String, pitch: Int, beatStep: Float, stepDuration: Float = 0.5f) {
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trackId) trk
                    else trk.copy(
                        clips = trk.clips.map { clip ->
                            if (clip.id != clipId) clip
                            else {
                                val existing = clip.notes.firstOrNull {
                                    it.pitch == pitch && kotlin.math.abs(it.startBeat - beatStep) < 0.12f
                                }
                                val newNotes = if (existing != null) {
                                    clip.notes.filterNot { it.id == existing.id }
                                } else {
                                    audioEngine.noteOn(trk.instrumentId, pitch, 0.85f)
                                    clip.notes + MidiNote(
                                        id = "n_${System.nanoTime()}",
                                        pitch = pitch,
                                        startBeat = beatStep,
                                        durationBeats = stepDuration,
                                        velocity = 0.85f,
                                    )
                                }
                                clip.copy(notes = newNotes)
                            }
                        },
                    )
                },
            )
        }
    }

    // --- Effects Rack ---

    fun addEffect(trackId: String, isMaster: Boolean, type: EffectType) {
        val fx = EffectInstance(id = "fx_${System.currentTimeMillis()}", type = type)
        mutateProject(recordUndo = true) { proj ->
            if (isMaster) {
                proj.copy(masterEffects = proj.masterEffects + fx)
            } else {
                proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(effects = it.effects + fx) else it })
            }
        }
    }

    fun removeEffect(trackId: String, isMaster: Boolean, effectId: String) {
        mutateProject(recordUndo = true) { proj ->
            if (isMaster) {
                proj.copy(masterEffects = proj.masterEffects.filterNot { it.id == effectId })
            } else {
                proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(effects = it.effects.filterNot { fx -> fx.id == effectId }) else it })
            }
        }
    }

    fun moveEffectOrder(trackId: String, isMaster: Boolean, effectId: String, delta: Int) {
        fun reorder(list: List<EffectInstance>): List<EffectInstance> {
            val idx = list.indexOfFirst { it.id == effectId }
            if (idx < 0) return list
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return list
            val mutable = list.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(target, item)
            return mutable
        }
        mutateProject(recordUndo = true) { proj ->
            if (isMaster) proj.copy(masterEffects = reorder(proj.masterEffects))
            else proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(effects = reorder(it.effects)) else it })
        }
    }

    fun updateEffect(trackId: String, isMaster: Boolean, updatedFx: EffectInstance) {
        mutateProject(recordUndo = false) { proj ->
            if (isMaster) {
                proj.copy(masterEffects = proj.masterEffects.map { if (it.id == updatedFx.id) updatedFx else it })
            } else {
                proj.copy(tracks = proj.tracks.map { trk ->
                    if (trk.id != trackId) trk
                    else trk.copy(effects = trk.effects.map { if (it.id == updatedFx.id) updatedFx else it })
                })
            }
        }
    }

    fun saveEffectPreset(name: String, effect: EffectInstance) {
        viewModelScope.launch {
            repository.saveCustomPreset(name, effect).onSuccess {
                showBanner("Saved preset \"$name\"")
            }
        }
    }

    // --- Virtual Instruments & MIDI Recording ---

    fun selectActiveInstrument(instrumentId: String) {
        _studioState.update { it.copy(activeInstrumentId = instrumentId) }
        val trkId = _studioState.value.selectedTrackId
        if (trkId != null) {
            setTrackInstrument(trkId, instrumentId)
        }
    }

    fun updateSynthDeckParams(params: SynthDeckParams) {
        _studioState.update { it.copy(synthDeckParams = params) }
        audioEngine.updateSynthDeckParams(params)
    }

    fun playLiveNote(midiNote: Int, velocity: Float = 0.85f) {
        val inst = _studioState.value.activeInstrumentId
        audioEngine.noteOn(inst, midiNote, velocity)
        if (_studioState.value.isMidiRecording) {
            liveMidiNoteStartBeats[midiNote] = playheadBeat.value
        }
    }

    fun stopLiveNote(midiNote: Int) {
        audioEngine.noteOff(midiNote)
        if (_studioState.value.isMidiRecording) {
            val startAbs = liveMidiNoteStartBeats.remove(midiNote) ?: return
            val relStart = (startAbs - _studioState.value.midiRecordStartBeat).coerceAtLeast(0f)
            val dur = (playheadBeat.value - startAbs).coerceAtLeast(0.25f)
            liveMidiRecordedNotes.add(
                MidiNote("mrec_${System.nanoTime()}", midiNote, relStart, dur, 0.88f),
            )
        }
    }

    fun toggleMidiRecording() {
        if (_studioState.value.isMidiRecording) {
            stopMidiRecording()
        } else {
            liveMidiRecordedNotes.clear()
            liveMidiNoteStartBeats.clear()
            val startBeat = playheadBeat.value
            _studioState.update { it.copy(isMidiRecording = true, midiRecordStartBeat = startBeat) }
            if (!audioEngine.isPlaying.value) audioEngine.play()
        }
    }

    private fun stopMidiRecording() {
        val startBeat = _studioState.value.midiRecordStartBeat
        _studioState.update { it.copy(isMidiRecording = false) }
        if (liveMidiRecordedNotes.isEmpty()) return

        val trkId = _studioState.value.selectedTrackId ?: _studioState.value.activeProject.tracks.firstOrNull()?.id ?: return
        val maxEnd = liveMidiRecordedNotes.maxOf { it.startBeat + it.durationBeats }
        val clip = TimelineClip(
            id = "clip_mrec_${System.currentTimeMillis()}",
            name = "Recorded MIDI",
            startBeat = startBeat,
            lengthBeats = maxOf(4f, maxEnd + 0.5f),
            notes = liveMidiRecordedNotes.toList(),
        )
        mutateProject(recordUndo = true) { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trkId) it.copy(clips = it.clips + clip) else it })
        }
        showBanner("Captured ${clip.notes.size} MIDI notes")
    }

    // --- Microphone Audio Recording ---

    fun startAudioRecording() {
        val settings = _studioState.value.settings
        val proj = _studioState.value.activeProject
        val targetTrackId = _studioState.value.selectedTrackId
            ?: proj.tracks.firstOrNull { it.type == TrackType.AUDIO }?.id
            ?: run {
                addTrack(TrackType.AUDIO, name = "Vocal / Mic")
                _studioState.value.selectedTrackId!!
            }

        val startBeat = playheadBeat.value
        val existingClips = _studioState.value.activeProject.tracks.firstOrNull { it.id == targetTrackId }?.clips.orEmpty()
        val takeNumber = existingClips.sumOf { it.takes.size } + 1

        recordingEngine.startMicrophoneRecording(
            scope = viewModelScope,
            bpm = proj.bpm,
            withCountdown = settings.countdownEnabled,
            takeLabel = "Take $takeNumber",
            onError = { msg -> showBanner(msg) },
            onFinished = { take ->
                audioEngine.invalidateSampleCache(take.filePath)
                mutateProject(recordUndo = true) { p ->
                    val updatedTracks = p.tracks.map { trk ->
                        if (trk.id != targetTrackId) trk
                        else {
                            val newClip = TimelineClip(
                                id = "clip_aud_${System.currentTimeMillis()}",
                                name = take.label,
                                startBeat = startBeat,
                                lengthBeats = take.durationBeats,
                                audioFilePath = take.filePath,
                                waveformPeaks = take.waveformPeaks,
                                takes = listOf(take),
                                activeTakeId = take.id,
                            )
                            trk.copy(type = TrackType.AUDIO, clips = trk.clips + newClip)
                        }
                    }
                    p.copy(tracks = updatedTracks)
                }
                showBanner("Recorded ${take.label}")
            },
        )
    }

    fun stopAudioRecording() {
        recordingEngine.stopRecording()
    }

    fun switchClipTake(trackId: String, clipId: String, takeId: String) {
        mutateProject(recordUndo = true) { proj ->
            proj.copy(
                tracks = proj.tracks.map { trk ->
                    if (trk.id != trackId) trk
                    else trk.copy(
                        clips = trk.clips.map { clip ->
                            if (clip.id != clipId) clip
                            else {
                                val t = clip.takes.firstOrNull { it.id == takeId } ?: return@map clip
                                clip.copy(
                                    activeTakeId = t.id,
                                    audioFilePath = t.filePath,
                                    waveformPeaks = t.waveformPeaks,
                                    lengthBeats = t.durationBeats,
                                )
                            }
                        },
                    )
                },
            )
        }
    }

    // --- Samples & Sound Library ---

    fun setSampleSearchQuery(q: String) {
        _studioState.update { it.copy(sampleSearchQuery = q) }
    }

    fun selectSampleCategory(cat: SampleCategory?) {
        _studioState.update { it.copy(selectedSampleCategory = cat) }
    }

    fun previewSample(sample: SampleItem) {
        if (_studioState.value.previewingSampleId == sample.id) {
            audioEngine.stopPreview()
            _studioState.update { it.copy(previewingSampleId = null) }
        } else {
            audioEngine.previewSample(sample.id, sample.localFilePath, _studioState.value.activeProject.bpm)
            _studioState.update { it.copy(previewingSampleId = sample.id) }
        }
    }

    fun toggleFavoriteSample(sampleId: String) {
        viewModelScope.launch {
            val dao = sampleDb.sampleDao()
            if (sampleId in _studioState.value.favoriteSampleIds) {
                dao.removeFavorite(sampleId)
            } else {
                dao.addFavorite(FavoriteSampleEntity(sampleId))
            }
        }
    }

    fun insertSampleToStudio(sample: SampleItem) {
        val proj = _studioState.value.activeProject
        val insertBeat = commandExecutor.snapBeat(playheadBeat.value, _studioState.value.snapGrid)
        if (sample.midiNotes.isNotEmpty()) {
            val instSpec = InstrumentCatalog.byId(sample.instrumentHint)
            val trkId = "trk_${System.currentTimeMillis()}"
            val clip = TimelineClip(
                id = "clip_${System.currentTimeMillis()}",
                name = sample.name,
                startBeat = insertBeat,
                lengthBeats = sample.durationBeats,
                notes = sample.midiNotes,
            )
            mutateProject(recordUndo = true) { p ->
                p.copy(
                    tracks = p.tracks + DawTrack(
                        id = trkId,
                        name = sample.name.take(24),
                        type = if (instSpec.id.contains("DRUM")) TrackType.DRUMS else TrackType.MIDI,
                        instrumentId = instSpec.id,
                        colorHex = TrackColorPalette[p.tracks.size % TrackColorPalette.size],
                        clips = listOf(clip),
                    ),
                )
            }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val buf = SampleAudioGenerator.getOrRenderSampleBuffer(sample.id, proj.bpm, sample.localFilePath)
                val peaks = SampleAudioGenerator.computeWaveformPeaks(buf, 48)
                val clip = TimelineClip(
                    id = "clip_${System.currentTimeMillis()}",
                    name = sample.name,
                    startBeat = insertBeat,
                    lengthBeats = sample.durationBeats,
                    audioFilePath = sample.localFilePath,
                    sampleId = sample.id,
                    waveformPeaks = peaks,
                )
                mutateProject(recordUndo = true) { p ->
                    val target = p.tracks.firstOrNull { it.id == _studioState.value.selectedTrackId && it.type == TrackType.AUDIO }
                    if (target != null) {
                        p.copy(tracks = p.tracks.map { if (it.id == target.id) it.copy(clips = it.clips + clip) else it })
                    } else {
                        p.copy(
                            tracks = p.tracks + DawTrack(
                                id = "trk_${System.currentTimeMillis()}",
                                name = sample.name.take(24),
                                type = TrackType.AUDIO,
                                instrumentId = "GRAND_PIANO",
                                colorHex = TrackColorPalette[p.tracks.size % TrackColorPalette.size],
                                clips = listOf(clip),
                            ),
                        )
                    }
                }
            }
        }
        showBanner("Inserted \"${sample.name}\" at Beat ${insertBeat.toInt()}")
    }

    fun importAudioFile(uri: Uri, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(app.filesDir, "echoforge_audio").apply { mkdirs() }
            val id = "imp_${System.currentTimeMillis()}"
            val dest = File(dir, "$id.wav")
            val pcm = SampleAudioGenerator.importAudioUriToWav(app, uri, dest)
            if (pcm == null || pcm.isEmpty()) {
                showBanner("Could not decode audio file.")
                return@launch
            }
            val bpm = _studioState.value.activeProject.bpm
            val durBeats = (pcm.size.toFloat() / SampleAudioGenerator.SAMPLE_RATE * bpm / 60f).coerceAtLeast(1f)
            sampleDb.sampleDao().insertImportedSample(
                ImportedSampleEntity(
                    id = id,
                    name = displayName.substringBeforeLast(".").take(40).ifBlank { "Imported Audio" },
                    category = SampleCategory.ONE_SHOTS.name,
                    bpm = bpm,
                    musicalKey = _studioState.value.activeProject.musicalKey,
                    durationBeats = durBeats,
                    localFilePath = dest.absolutePath,
                ),
            )
            showBanner("Imported \"$displayName\"")
        }
    }

    // --- Export ---

    fun exportProject(format: ExportFormat) {
        if (_exportState.value.isExporting) return
        viewModelScope.launch {
            _exportState.value = ExportUiState(isExporting = true, progress = 0.05f)
            val result = exportEngine.exportProject(_studioState.value.activeProject, format) { p ->
                _exportState.value = _exportState.value.copy(progress = p)
            }
            result.onSuccess { res ->
                _exportState.value = ExportUiState(isExporting = false, progress = 1f, result = res)
            }.onFailure { err ->
                _exportState.value = ExportUiState(isExporting = false, error = err.localizedMessage ?: "Export failed")
            }
        }
    }

    fun clearExportState() {
        _exportState.value = ExportUiState()
    }

    // --- Gemini Music Producer & Permission Controls ---

    fun toggleFloatingAiPanel(expanded: Boolean? = null) {
        _aiState.update { it.copy(isFloatingExpanded = expanded ?: !it.isFloatingExpanded) }
    }

    fun setAiPermissionMode(mode: AiPermissionMode) {
        viewModelScope.launch { preferences.setAiPermissionMode(mode) }
    }

    fun setAutonomousCategory(category: AiCommandCategory, enabled: Boolean) {
        viewModelScope.launch { preferences.setAutonomousCategory(category, enabled) }
    }

    fun revokeAutonomousPermissions() {
        viewModelScope.launch {
            preferences.setAiPermissionMode(AiPermissionMode.SUGGESTION)
            showBanner("AI permissions revoked — switched to Suggestion Mode")
        }
    }

    fun attachProjectMixToAi() {
        viewModelScope.launch {
            _aiState.update { it.copy(uiState = AiUiState.Streaming("Rendering project audio snapshot for Gemini...")) }
            val result = exportEngine.exportProject(_studioState.value.activeProject, ExportFormat.WAV) {}
            result.onSuccess { res ->
                _aiState.update {
                    it.copy(
                        uiState = AiUiState.Idle,
                        attachedAudioPath = res.file.absolutePath,
                        attachedAudioLabel = "${_studioState.value.activeProject.title} Mix (${"%.1f".format(res.durationSeconds)}s)",
                    )
                }
            }.onFailure { err ->
                _aiState.update { it.copy(uiState = AiUiState.Error(err.localizedMessage ?: "Audio render failed")) }
            }
        }
    }

    fun attachRecordedClipToAi(filePath: String, label: String) {
        _aiState.update { it.copy(attachedAudioPath = filePath, attachedAudioLabel = label) }
    }

    fun clearAiAttachment() {
        _aiState.update { it.copy(attachedAudioPath = null, attachedAudioLabel = null) }
    }

    fun sendAiPrompt(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return

        val settings = _studioState.value.settings
        val attachmentPath = _aiState.value.attachedAudioPath
        val attachmentLabel = _aiState.value.attachedAudioLabel

        val userMsg = AiChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = cleanPrompt,
            attachedAudioLabel = attachmentLabel,
        )
        _aiState.update {
            it.copy(
                messages = it.messages + userMsg,
                uiState = AiUiState.Thinking,
            )
        }

        viewModelScope.launch {
            try {
                val wavBytes = if (!attachmentPath.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        val f = File(attachmentPath)
                        if (f.exists() && f.length() < 18 * 1024 * 1024) f.readBytes() else null
                    }
                } else null

                val turn = geminiService.askProducer(
                    userPrompt = cleanPrompt,
                    project = _studioState.value.activeProject,
                    permissionMode = settings.aiPermissionMode,
                    attachedWavBytes = wavBytes,
                    attachedAudioLabel = attachmentLabel,
                    onStreamingText = { status ->
                        _aiState.update { it.copy(uiState = AiUiState.Streaming(status)) }
                    },
                )

                var finalProposal = turn.proposal
                var extraNote = ""

                if (finalProposal != null) {
                    when (val decision = permissionManager.evaluateProposal(finalProposal, settings.aiPermissionMode, settings.autonomousLimits)) {
                        PermissionDecision.BlockedSuggestionOnly -> {
                            finalProposal = null
                        }
                        is PermissionDecision.RequiresApproval -> {
                            finalProposal = decision.proposal
                        }
                        is PermissionDecision.AuthorizedForAutoExecute -> {
                            applyCommandsWithCheckpoint(
                                title = finalProposal.title,
                                commands = decision.filteredCommands,
                                modeUsed = AiPermissionMode.AUTONOMOUS,
                            )
                            finalProposal = finalProposal.copy(status = ProposalStatus.AUTO_APPLIED)
                            if (decision.skippedCount > 0) {
                                extraNote = "\n\n(${decision.skippedCount} command(s) skipped by your autonomous safety limits.)"
                            }
                        }
                    }
                }

                val aiMsg = AiChatMessage(
                    id = "ai_${System.currentTimeMillis()}",
                    isUser = false,
                    text = turn.reply + extraNote,
                    analysis = turn.analysis,
                    proposal = finalProposal,
                )
                _aiState.update {
                    it.copy(
                        messages = it.messages + aiMsg,
                        uiState = AiUiState.Idle,
                        attachedAudioPath = null,
                        attachedAudioLabel = null,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                _aiState.update { it.copy(uiState = AiUiState.Error("Gemini Music Producer timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini request failed", e)
                _aiState.update { it.copy(uiState = AiUiState.Error(e.localizedMessage ?: "Gemini request failed.")) }
            }
        }
    }

    fun previewProposal(proposal: AiEditProposal) {
        val currentPreview = _aiState.value.previewingProposalId
        if (currentPreview == proposal.id) {
            audioEngine.stop()
            audioEngine.updateProject(_studioState.value.activeProject)
            _aiState.update { it.copy(previewingProposalId = null) }
            return
        }
        val previewProject = commandExecutor.applyAiCommands(_studioState.value.activeProject, proposal.commands)
        audioEngine.updateProject(previewProject)
        audioEngine.seekToBeat(0f)
        audioEngine.play()
        _aiState.update { it.copy(previewingProposalId = proposal.id) }
    }

    fun approveProposal(messageId: String, proposal: AiEditProposal) {
        if (_aiState.value.previewingProposalId == proposal.id) {
            audioEngine.stop()
            _aiState.update { it.copy(previewingProposalId = null) }
        }
        viewModelScope.launch {
            applyCommandsWithCheckpoint(
                title = proposal.title,
                commands = proposal.commands,
                modeUsed = AiPermissionMode.APPROVAL,
            )
            _aiState.update { state ->
                state.copy(
                    messages = state.messages.map { m ->
                        if (m.id == messageId) m.copy(proposal = proposal.copy(status = ProposalStatus.APPROVED)) else m
                    },
                )
            }
            showBanner("Applied \"${proposal.title}\"")
        }
    }

    fun rejectProposal(messageId: String, proposal: AiEditProposal) {
        if (_aiState.value.previewingProposalId == proposal.id) {
            audioEngine.stop()
            audioEngine.updateProject(_studioState.value.activeProject)
            _aiState.update { it.copy(previewingProposalId = null) }
        }
        _aiState.update { state ->
            state.copy(
                messages = state.messages.map { m ->
                    if (m.id == messageId) m.copy(proposal = proposal.copy(status = ProposalStatus.REJECTED)) else m
                },
            )
        }
    }

    fun rollbackAiEdit(entryId: String) {
        val entry = _aiState.value.editHistory.firstOrNull { it.id == entryId } ?: return
        val cp = _studioState.value.checkpoints.firstOrNull { it.id == entry.checkpointId }
        if (cp != null) {
            restoreCheckpoint(cp)
        } else {
            undo()
        }
        _aiState.update { state ->
            state.copy(
                editHistory = state.editHistory.map { if (it.id == entryId) it.copy(rolledBack = true) else it },
            )
        }
    }

    private suspend fun applyCommandsWithCheckpoint(
        title: String,
        commands: List<com.example.model.AiProjectCommand>,
        modeUsed: AiPermissionMode,
    ) {
        val before = _studioState.value.activeProject
        val cpId = if (before.id.isNotBlank()) {
            repository.createCheckpoint(before, "Before AI: $title", "AI_PRODUCER").getOrNull() ?: "local_undo"
        } else "local_undo"

        val after = commandExecutor.applyAiCommands(before, commands)
        commandExecutor.recordUndoSnapshot(before)
        applyUpdatedProject(after)

        val hist = permissionManager.createHistoryEntry(title, commands, cpId, modeUsed)
        _aiState.update { it.copy(editHistory = listOf(hist) + it.editHistory) }
    }

    // --- Settings Toggles ---

    fun setAutosaveEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutosaveEnabled(enabled) }
    }

    fun setCountdownEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setCountdownEnabled(enabled) }
    }

    fun setDefaultExportFormat(fmt: ExportFormat) {
        viewModelScope.launch { preferences.setDefaultExportFormat(fmt) }
    }

    fun setLowLatencyBuffer(enabled: Boolean) {
        viewModelScope.launch { preferences.setLowLatencyBuffer(enabled) }
    }

    fun dismissBanner() {
        _studioState.update { it.copy(statusBanner = null) }
    }

    private fun showBanner(msg: String) {
        _studioState.update { it.copy(statusBanner = msg) }
    }

    private fun mutateProject(recordUndo: Boolean = false, transform: (StudioProject) -> StudioProject) {
        val current = _studioState.value.activeProject
        val next = transform(current)
        if (next == current) return
        if (recordUndo) commandExecutor.recordUndoSnapshot(current)
        applyUpdatedProject(next)
    }

    private fun applyUpdatedProject(next: StudioProject) {
        _studioState.update {
            it.copy(
                activeProject = next,
                canUndo = commandExecutor.canUndo(),
                canRedo = commandExecutor.canRedo(),
                lastAutosaveLabel = "Saving...",
            )
        }
        audioEngine.updateProject(next)
        scheduleAutosave(next)
    }

    private fun scheduleAutosave(project: StudioProject) {
        if (!_studioState.value.settings.autosaveEnabled || project.id.isBlank()) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1200L)
            repository.updateProject(project).onSuccess {
                _studioState.update { it.copy(lastAutosaveLabel = "Cloud Synced") }
            }.onFailure {
                _studioState.update { it.copy(lastAutosaveLabel = "Offline Draft") }
            }
        }
    }
}
