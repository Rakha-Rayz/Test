package com.example.daw

import com.example.model.AiCommandType
import com.example.model.AiProjectCommand
import com.example.model.AutomationPoint
import com.example.model.DawTrack
import com.example.model.EffectInstance
import com.example.model.EffectType
import com.example.model.InstrumentCatalog
import com.example.model.MidiNote
import com.example.model.SnapGrid
import com.example.model.StudioProject
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.ui.theme.TrackColorPalette
import kotlin.math.roundToInt

class DawCommandExecutor {

    private val undoStack = ArrayDeque<StudioProject>()
    private val redoStack = ArrayDeque<StudioProject>()
    private val maxHistory = 40

    fun recordUndoSnapshot(previous: StudioProject) {
        if (undoStack.size >= maxHistory) undoStack.removeFirst()
        undoStack.addLast(previous)
        redoStack.clear()
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun undo(current: StudioProject): StudioProject? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: StudioProject): StudioProject? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }

    fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
    }

    fun applyAiCommands(project: StudioProject, commands: List<AiProjectCommand>): StudioProject {
        var current = project
        for (cmd in commands) {
            current = applySingleAiCommand(current, cmd)
        }
        return current
    }

    private fun applySingleAiCommand(project: StudioProject, cmd: AiProjectCommand): StudioProject {
        val targetTrack = findTargetTrack(project, cmd.targetTrackId, cmd.targetTrackName)

        return when (cmd.type) {
            AiCommandType.ADD_TRACK -> {
                val spec = InstrumentCatalog.byId(cmd.instrumentId ?: "VIOLA")
                val trackType = if (spec.id.contains("DRUM")) TrackType.DRUMS else TrackType.MIDI
                val color = TrackColorPalette[project.tracks.size % TrackColorPalette.size]
                val newTrackId = "trk_${System.currentTimeMillis()}_${project.tracks.size}"
                val clipNotes = cmd.notes
                val clips = if (clipNotes.isNotEmpty()) {
                    listOf(
                        TimelineClip(
                            id = "clip_${System.currentTimeMillis()}",
                            name = cmd.clipName ?: "${spec.name} Part",
                            startBeat = cmd.startBeat,
                            lengthBeats = maxOf(cmd.lengthBeats, clipNotes.maxOfOrNull { it.startBeat + it.durationBeats } ?: 8f),
                            notes = clipNotes,
                        ),
                    )
                } else {
                    emptyList()
                }
                val initialFx = cmd.effectType?.let {
                    val fxType = EffectType.byName(it)
                    listOf(EffectInstance("fx_${System.currentTimeMillis()}", fxType, wetDry = cmd.wetDry ?: fxType.defaultWetDry))
                } ?: emptyList()

                val newTrack = DawTrack(
                    id = newTrackId,
                    name = cmd.newName ?: cmd.targetTrackName ?: spec.name,
                    type = trackType,
                    instrumentId = spec.id,
                    colorHex = color,
                    volume = (cmd.volume ?: 0.80f).coerceIn(0f, 1.35f),
                    pan = (cmd.pan ?: 0f).coerceIn(-1f, 1f),
                    clips = clips,
                    effects = initialFx,
                )
                project.copy(tracks = project.tracks + newTrack)
            }

            AiCommandType.RENAME_TRACK -> {
                val trk = targetTrack ?: return project
                val name = cmd.newName?.takeIf { it.isNotBlank() } ?: return project
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(name = name.take(60)) else it })
            }

            AiCommandType.CHANGE_INSTRUMENT -> {
                val trk = targetTrack ?: return project
                val spec = InstrumentCatalog.byId(cmd.instrumentId ?: trk.instrumentId)
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(instrumentId = spec.id) else it })
            }

            AiCommandType.ADD_EFFECT -> {
                val trk = targetTrack ?: project.tracks.firstOrNull() ?: return project
                val fxType = EffectType.byName(cmd.effectType ?: "REVERB")
                val fx = EffectInstance(
                    id = "fx_${System.currentTimeMillis()}_${trk.effects.size}",
                    type = fxType,
                    wetDry = (cmd.wetDry ?: fxType.defaultWetDry).coerceIn(0f, 1f),
                )
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(effects = it.effects + fx) else it })
            }

            AiCommandType.ADJUST_EFFECT -> {
                val trk = targetTrack ?: project.tracks.firstOrNull() ?: return project
                val fxType = EffectType.byName(cmd.effectType ?: "REVERB")
                val hasFx = trk.effects.any { it.type == fxType }
                val updatedFx = if (hasFx) {
                    trk.effects.map { fx ->
                        if (fx.type == fxType) {
                            fx.copy(
                                wetDry = cmd.wetDry ?: fx.wetDry,
                                bypassed = false,
                                params = fx.params + cmd.effectParams,
                            )
                        } else fx
                    }
                } else {
                    trk.effects + EffectInstance(
                        id = "fx_${System.currentTimeMillis()}",
                        type = fxType,
                        wetDry = cmd.wetDry ?: fxType.defaultWetDry,
                    )
                }
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(effects = updatedFx) else it })
            }

            AiCommandType.SET_VOLUME -> {
                val trk = targetTrack ?: return project
                val vol = (cmd.volume ?: trk.volume).coerceIn(0f, 1.35f)
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(volume = vol) else it })
            }

            AiCommandType.SET_PAN -> {
                val trk = targetTrack ?: return project
                val pan = (cmd.pan ?: trk.pan).coerceIn(-1f, 1f)
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(pan = pan) else it })
            }

            AiCommandType.CREATE_MIDI_CLIP -> {
                val trk = targetTrack ?: return applySingleAiCommand(
                    project,
                    cmd.copy(type = AiCommandType.ADD_TRACK, newName = cmd.targetTrackName ?: "AI Instrument"),
                )
                val notes = if (cmd.notes.isNotEmpty()) cmd.notes else listOf(
                    MidiNote("an1", 57, 0f, 1.8f, 0.82f),
                    MidiNote("an2", 60, 2f, 1.8f, 0.80f),
                    MidiNote("an3", 64, 4f, 1.8f, 0.84f),
                    MidiNote("an4", 67, 6f, 1.8f, 0.82f),
                )
                val newClip = TimelineClip(
                    id = "clip_${System.currentTimeMillis()}",
                    name = cmd.clipName ?: "AI Generated Phrase",
                    startBeat = cmd.startBeat,
                    lengthBeats = maxOf(cmd.lengthBeats, notes.maxOfOrNull { it.startBeat + it.durationBeats } ?: 8f),
                    notes = notes,
                )
                project.copy(tracks = project.tracks.map { if (it.id == trk.id) it.copy(clips = it.clips + newClip) else it })
            }

            AiCommandType.DUPLICATE_TRACK -> {
                val trk = targetTrack ?: project.tracks.firstOrNull() ?: return project
                val copyTrk = trk.copy(
                    id = "trk_${System.currentTimeMillis()}_dup",
                    name = "${trk.name} Copy",
                    clips = trk.clips.mapIndexed { idx, c -> c.copy(id = "${c.id}_dup_$idx") },
                )
                project.copy(tracks = project.tracks + copyTrk)
            }

            AiCommandType.SET_BPM -> {
                val newBpm = (cmd.bpm ?: project.bpm).coerceIn(40, 240)
                project.copy(bpm = newBpm)
            }
        }
    }

    private fun findTargetTrack(project: StudioProject, id: String?, name: String?): DawTrack? {
        if (!id.isNullOrBlank()) {
            project.tracks.firstOrNull { it.id == id }?.let { return it }
        }
        if (!name.isNullOrBlank()) {
            project.tracks.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it }
            project.tracks.firstOrNull { it.name.contains(name, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    // --- Direct DAW Editing Operations ---

    fun snapBeat(beat: Float, snap: SnapGrid): Float {
        if (snap == SnapGrid.OFF) return beat.coerceAtLeast(0f)
        val step = snap.stepBeats
        return ((beat / step).roundToInt() * step).coerceAtLeast(0f)
    }

    fun splitClipAtBeat(track: DawTrack, clipId: String, splitBeat: Float): DawTrack {
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return track
        if (splitBeat <= clip.startBeat + 0.25f || splitBeat >= clip.endBeat - 0.25f) return track

        val relSplit = splitBeat - clip.startBeat
        val leftNotes = clip.notes.filter { it.startBeat < relSplit }.map {
            if (it.startBeat + it.durationBeats > relSplit) {
                it.copy(durationBeats = (relSplit - it.startBeat).coerceAtLeast(0.125f))
            } else it
        }
        val rightNotes = clip.notes.filter { it.startBeat >= relSplit }.map {
            it.copy(id = "${it.id}_r", startBeat = it.startBeat - relSplit)
        }

        val leftClip = clip.copy(
            lengthBeats = relSplit,
            notes = leftNotes,
        )
        val rightClip = clip.copy(
            id = "${clip.id}_split_${System.currentTimeMillis()}",
            name = "${clip.name} (2)",
            startBeat = splitBeat,
            lengthBeats = clip.endBeat - splitBeat,
            trimStartBeats = clip.trimStartBeats + relSplit,
            notes = rightNotes,
        )
        val newClips = track.clips.flatMap { if (it.id == clipId) listOf(leftClip, rightClip) else listOf(it) }
        return track.copy(clips = newClips)
    }

    fun quantizeClip(clip: TimelineClip, snap: SnapGrid): TimelineClip {
        if (snap == SnapGrid.OFF) return clip
        val step = snap.stepBeats
        val quantized = clip.notes.map { n ->
            val qStart = ((n.startBeat / step).roundToInt() * step).coerceIn(0f, maxOf(0f, clip.lengthBeats - 0.125f))
            n.copy(startBeat = qStart)
        }
        return clip.copy(notes = quantized)
    }

    fun addAutomationPoint(track: DawTrack, beat: Float, value: Float): DawTrack {
        val pt = AutomationPoint(
            id = "auto_${System.currentTimeMillis()}",
            beat = beat.coerceAtLeast(0f),
            value = value.coerceIn(0f, 1f),
        )
        val updated = (track.volumeAutomation.filterNot { kotlin.math.abs(it.beat - pt.beat) < 0.25f } + pt)
            .sortedBy { it.beat }
        return track.copy(volumeAutomation = updated, automationVisible = true)
    }
}
