package com.example

import com.example.ai.AiPermissionManager
import com.example.ai.PermissionDecision
import com.example.audio.InstrumentSynthEngine
import com.example.audio.TrackEffectProcessor
import com.example.daw.DawCommandExecutor
import com.example.model.AiCommandCategory
import com.example.model.AiCommandType
import com.example.model.AiEditProposal
import com.example.model.AiPermissionMode
import com.example.model.AiProjectCommand
import com.example.model.AutonomousLimits
import com.example.model.DawTrack
import com.example.model.EffectInstance
import com.example.model.EffectType
import com.example.model.InstrumentCatalog
import com.example.model.MidiNote
import com.example.model.SnapGrid
import com.example.model.StudioProject
import com.example.model.TimelineClip
import com.example.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoForgeUnitTest {

    @Test
    fun instrumentCatalog_containsAll32RequiredInstruments() {
        assertEquals(32, InstrumentCatalog.all.size)
        assertTrue(InstrumentCatalog.all.any { it.id == "GAMELAN" })
        assertTrue(InstrumentCatalog.all.any { it.id == "ANGKLUNG" })
        assertTrue(InstrumentCatalog.all.any { it.id == "SULING" })
        assertTrue(InstrumentCatalog.all.any { it.id == "RHODES" })
    }

    @Test
    fun effectLibrary_containsAll26Effects() {
        assertEquals(26, EffectType.entries.size)
    }

    @Test
    fun synthAndDspEngine_produceNonZeroAudioForInstrumentsAndEffects() {
        val synth = InstrumentSynthEngine(44100)
        val dsp = TrackEffectProcessor(44100)
        val left = FloatArray(1024)
        val right = FloatArray(1024)
        synth.noteOn("t1", 60, 0.9f, "VIOLA")
        synth.renderTrack("t1", left, right, 1024)
        assertTrue(left.any { it != 0f })

        val effects = listOf(
            EffectInstance("e1", EffectType.REVERB, wetDry = 0.4f),
            EffectInstance("e2", EffectType.MASTERING_CHAIN, wetDry = 0.5f),
        )
        dsp.processChain(left, right, 1024, effects)
        assertTrue(left.all { it.isFinite() })
        assertTrue(right.all { it.isFinite() })
    }

    @Test
    fun dawCommandExecutor_appliesAiCommandsAndSupportsUndoRedo() {
        val executor = DawCommandExecutor()
        val initial = StudioProject(
            id = "p1",
            userId = "u1",
            bpm = 118,
            tracks = listOf(
                DawTrack("t1", "Grand Piano", TrackType.MIDI, "GRAND_PIANO", 0xFF75E6B1L),
            ),
        )
        val cmd = AiProjectCommand(
            type = AiCommandType.ADD_TRACK,
            category = AiCommandCategory.ADD_INSTRUMENT_TRACK,
            newName = "Cinematic Viola",
            instrumentId = "VIOLA",
            notes = listOf(MidiNote("n1", 60, 0f, 2f, 0.8f)),
            summary = "Add Viola track",
        )
        executor.recordUndoSnapshot(initial)
        val after = executor.applyAiCommands(initial, listOf(cmd))
        assertEquals(2, after.tracks.size)
        assertEquals("VIOLA", after.tracks[1].instrumentId)
        assertEquals(1, after.tracks[1].clips.size)

        val undone = executor.undo(after)!!
        assertEquals(1, undone.tracks.size)
        val redone = executor.redo(undone)!!
        assertEquals(2, redone.tracks.size)
    }

    @Test
    fun dawCommandExecutor_quantizesAndSplitsClips() {
        val executor = DawCommandExecutor()
        val clip = TimelineClip(
            id = "c1",
            name = "Lead",
            startBeat = 0f,
            lengthBeats = 8f,
            notes = listOf(MidiNote("n1", 64, 1.18f, 0.6f)),
        )
        val quantized = executor.quantizeClip(clip, SnapGrid.QUARTER)
        assertEquals(1.0f, quantized.notes.first().startBeat, 0.01f)

        val splitTrack = executor.splitClipAtBeat(
            DawTrack("t1", "Piano", TrackType.MIDI, "GRAND_PIANO", 0xFF75E6B1L, clips = listOf(clip)),
            "c1",
            4f,
        )
        assertEquals(2, splitTrack.clips.size)
        assertEquals(4f, splitTrack.clips[0].lengthBeats, 0.01f)
        assertEquals(4f, splitTrack.clips[1].startBeat, 0.01f)
    }

    @Test
    fun aiPermissionManager_enforcesSuggestionApprovalAndAutonomousLimits() {
        val mgr = AiPermissionManager()
        val proposal = AiEditProposal(
            id = "prop1",
            title = "Boost & Add Strings",
            targetDescription = "Strings",
            expectedResult = "Warmer mix",
            commands = listOf(
                AiProjectCommand(AiCommandType.ADD_TRACK, AiCommandCategory.ADD_INSTRUMENT_TRACK, instrumentId = "VIOLA"),
                AiProjectCommand(AiCommandType.SET_BPM, AiCommandCategory.TEMPO_ARRANGEMENT, bpm = 128),
                AiProjectCommand(AiCommandType.SET_VOLUME, AiCommandCategory.MIX_LEVELS, volume = 1.4f),
            ),
        )

        assertTrue(mgr.evaluateProposal(proposal, AiPermissionMode.SUGGESTION, AutonomousLimits()) is PermissionDecision.BlockedSuggestionOnly)
        assertTrue(mgr.evaluateProposal(proposal, AiPermissionMode.APPROVAL, AutonomousLimits()) is PermissionDecision.RequiresApproval)

        val auto = mgr.evaluateProposal(
            proposal,
            AiPermissionMode.AUTONOMOUS,
            AutonomousLimits(
                allowedCategories = setOf(AiCommandCategory.ADD_INSTRUMENT_TRACK, AiCommandCategory.MIX_LEVELS),
                maxVolumeBoost = 1.15f,
            ),
        ) as PermissionDecision.AuthorizedForAutoExecute
        assertEquals(1, auto.skippedCount) // TEMPO_ARRANGEMENT skipped
        assertEquals(2, auto.filteredCommands.size)
        assertFalse(auto.filteredCommands.last().volume!! > 1.15f)
    }
}
