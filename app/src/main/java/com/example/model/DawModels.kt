package com.example.model

import com.google.firebase.Timestamp

enum class TrackType { MIDI, AUDIO, DRUMS }

enum class SnapGrid(val label: String, val stepBeats: Float) {
    OFF("Free", 0.05f),
    BAR("1 Bar", 4.0f),
    HALF("1/2", 2.0f),
    QUARTER("1/4", 1.0f),
    EIGHTH("1/8", 0.5f),
    SIXTEENTH("1/16", 0.25f),
}

enum class ExportFormat(val label: String, val ext: String, val mimeType: String) {
    WAV("WAV 16-bit PCM", "wav", "audio/wav"),
    M4A("AAC / M4A Studio", "m4a", "audio/mp4"),
}

data class MidiNote(
    val id: String,
    val pitch: Int,            // MIDI 24..108 (C1..C8)
    val startBeat: Float,      // Relative to clip start
    val durationBeats: Float,
    val velocity: Float = 0.85f,
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "pitch" to pitch.toLong(),
        "startBeat" to startBeat.toDouble(),
        "durationBeats" to durationBeats.toDouble(),
        "velocity" to velocity.toDouble(),
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>): MidiNote = MidiNote(
            id = map["id"] as? String ?: "n_${System.nanoTime()}",
            pitch = ((map["pitch"] as? Number)?.toInt() ?: 60).coerceIn(24, 108),
            startBeat = ((map["startBeat"] as? Number)?.toFloat() ?: 0f).coerceAtLeast(0f),
            durationBeats = ((map["durationBeats"] as? Number)?.toFloat() ?: 0.5f).coerceAtLeast(0.125f),
            velocity = ((map["velocity"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0.05f, 1f),
        )
    }
}

data class AutomationPoint(
    val id: String,
    val beat: Float,
    val value: Float, // 0f..1f (mapped to volume 0..1.5 or pan -1..1)
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "beat" to beat.toDouble(),
        "value" to value.toDouble(),
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>): AutomationPoint = AutomationPoint(
            id = map["id"] as? String ?: "a_${System.nanoTime()}",
            beat = ((map["beat"] as? Number)?.toFloat() ?: 0f).coerceAtLeast(0f),
            value = ((map["value"] as? Number)?.toFloat() ?: 0.8f).coerceIn(0f, 1f),
        )
    }
}

data class AudioTake(
    val id: String,
    val label: String,
    val filePath: String,
    val durationBeats: Float,
    val waveformPeaks: List<Float> = emptyList(),
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "label" to label,
        "filePath" to filePath,
        "durationBeats" to durationBeats.toDouble(),
        "waveformPeaks" to waveformPeaks.take(64).map { it.toDouble() },
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>): AudioTake {
            val rawPeaks = (map["waveformPeaks"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toFloat()?.coerceIn(0f, 1f) }
                ?: emptyList()
            return AudioTake(
                id = map["id"] as? String ?: "tk_${System.nanoTime()}",
                label = map["label"] as? String ?: "Take 1",
                filePath = map["filePath"] as? String ?: "",
                durationBeats = ((map["durationBeats"] as? Number)?.toFloat() ?: 4f).coerceAtLeast(0.25f),
                waveformPeaks = rawPeaks,
            )
        }
    }
}

data class TimelineClip(
    val id: String,
    val name: String,
    val startBeat: Float,
    val lengthBeats: Float,
    val trimStartBeats: Float = 0f,
    val notes: List<MidiNote> = emptyList(),
    val audioFilePath: String? = null,
    val sampleId: String? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val takes: List<AudioTake> = emptyList(),
    val activeTakeId: String? = null,
) {
    val endBeat: Float get() = startBeat + lengthBeats

    fun toFirestoreMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "id" to id,
            "name" to name.take(60),
            "startBeat" to startBeat.toDouble(),
            "lengthBeats" to lengthBeats.toDouble(),
            "trimStartBeats" to trimStartBeats.toDouble(),
            "notes" to notes.map { it.toFirestoreMap() },
            "waveformPeaks" to waveformPeaks.take(64).map { it.toDouble() },
            "takes" to takes.map { it.toFirestoreMap() },
        )
        if (!audioFilePath.isNullOrBlank()) map["audioFilePath"] = audioFilePath
        if (!sampleId.isNullOrBlank()) map["sampleId"] = sampleId
        if (!activeTakeId.isNullOrBlank()) map["activeTakeId"] = activeTakeId
        return map
    }

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>): TimelineClip {
            val rawNotes = (map["notes"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { MidiNote.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
                ?: emptyList()
            val rawPeaks = (map["waveformPeaks"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toFloat()?.coerceIn(0f, 1f) }
                ?: emptyList()
            val rawTakes = (map["takes"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { AudioTake.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
                ?: emptyList()
            return TimelineClip(
                id = map["id"] as? String ?: "clip_${System.nanoTime()}",
                name = map["name"] as? String ?: "Clip",
                startBeat = ((map["startBeat"] as? Number)?.toFloat() ?: 0f).coerceAtLeast(0f),
                lengthBeats = ((map["lengthBeats"] as? Number)?.toFloat() ?: 4f).coerceAtLeast(0.25f),
                trimStartBeats = ((map["trimStartBeats"] as? Number)?.toFloat() ?: 0f).coerceAtLeast(0f),
                notes = rawNotes,
                audioFilePath = map["audioFilePath"] as? String,
                sampleId = map["sampleId"] as? String,
                waveformPeaks = rawPeaks,
                takes = rawTakes,
                activeTakeId = map["activeTakeId"] as? String,
            )
        }
    }
}

data class DawTrack(
    val id: String,
    val name: String,
    val type: TrackType,
    val instrumentId: String,
    val colorHex: Long,
    val groupName: String = "Main",
    val volume: Float = 0.80f,     // 0f..1.25f
    val pan: Float = 0.0f,         // -1f..1f
    val muted: Boolean = false,
    val solo: Boolean = false,
    val armed: Boolean = false,
    val clips: List<TimelineClip> = emptyList(),
    val effects: List<EffectInstance> = emptyList(),
    val volumeAutomation: List<AutomationPoint> = emptyList(),
    val automationVisible: Boolean = false,
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name.take(60),
        "type" to type.name,
        "instrumentId" to instrumentId,
        "colorHex" to colorHex,
        "groupName" to groupName.take(30),
        "volume" to volume.toDouble(),
        "pan" to pan.toDouble(),
        "muted" to muted,
        "solo" to solo,
        "armed" to armed,
        "clips" to clips.map { it.toFirestoreMap() },
        "effects" to effects.map { it.toFirestoreMap() },
        "volumeAutomation" to volumeAutomation.map { it.toFirestoreMap() },
        "automationVisible" to automationVisible,
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>): DawTrack {
            val typeStr = map["type"] as? String ?: "MIDI"
            val trackType = TrackType.entries.firstOrNull { it.name == typeStr } ?: TrackType.MIDI
            val rawClips = (map["clips"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { TimelineClip.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
                ?: emptyList()
            val rawEffects = (map["effects"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { EffectInstance.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
                ?: emptyList()
            val rawAuto = (map["volumeAutomation"] as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { AutomationPoint.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
                ?: emptyList()
            return DawTrack(
                id = map["id"] as? String ?: "trk_${System.nanoTime()}",
                name = map["name"] as? String ?: "Track",
                type = trackType,
                instrumentId = map["instrumentId"] as? String ?: "GRAND_PIANO",
                colorHex = (map["colorHex"] as? Number)?.toLong() ?: 0xFF75E6B1L,
                groupName = map["groupName"] as? String ?: "Main",
                volume = ((map["volume"] as? Number)?.toFloat() ?: 0.8f).coerceIn(0f, 1.5f),
                pan = ((map["pan"] as? Number)?.toFloat() ?: 0f).coerceIn(-1f, 1f),
                muted = map["muted"] as? Boolean ?: false,
                solo = map["solo"] as? Boolean ?: false,
                armed = map["armed"] as? Boolean ?: false,
                clips = rawClips,
                effects = rawEffects,
                volumeAutomation = rawAuto,
                automationVisible = map["automationVisible"] as? Boolean ?: false,
            )
        }
    }
}

data class StudioProject(
    val id: String = "",
    val userId: String = "",
    val title: String = "Untitled Session",
    val bpm: Int = 118,
    val timeSignatureNum: Int = 4,
    val timeSignatureDen: Int = 4,
    val musicalKey: String = "A Minor",
    val loopEnabled: Boolean = true,
    val loopStartBeat: Float = 0f,
    val loopEndBeat: Float = 16f,
    val masterVolume: Float = 0.90f,
    val masterEffects: List<EffectInstance> = emptyList(),
    val tracks: List<DawTrack> = emptyList(),
    val thumbnailPalette: String = "emerald_obsidian",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    val totalBeats: Float
        get() {
            val maxClipEnd = tracks.flatMap { it.clips }.maxOfOrNull { it.endBeat } ?: 16f
            return maxOf(16f, loopEndBeat, maxClipEnd + 4f)
        }

    fun toFirestoreMap(uid: String, includeCreatedAt: Boolean = true): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "userId" to uid,
            "title" to title.trim().ifBlank { "Untitled Session" }.take(80),
            "bpm" to bpm.coerceIn(40, 240).toLong(),
            "timeSignatureNum" to timeSignatureNum.coerceIn(2, 12).toLong(),
            "timeSignatureDen" to (if (timeSignatureDen in listOf(2, 4, 8)) timeSignatureDen else 4).toLong(),
            "musicalKey" to musicalKey.trim().ifBlank { "C Major" }.take(24),
            "loopEnabled" to loopEnabled,
            "loopStartBeat" to loopStartBeat.coerceIn(0f, 4096f).toDouble(),
            "loopEndBeat" to maxOf(loopStartBeat + 1f, loopEndBeat).coerceIn(1f, 4096f).toDouble(),
            "masterVolume" to masterVolume.coerceIn(0f, 1.5f).toDouble(),
            "masterEffects" to masterEffects.take(16).map { it.toFirestoreMap() },
            "tracks" to tracks.take(32).map { it.toFirestoreMap() },
            "thumbnailPalette" to thumbnailPalette.take(40),
        )
        if (includeCreatedAt) {
            map["createdAt"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
        }
        map["updatedAt"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
        return map
    }
}

data class ProjectCheckpoint(
    val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val label: String = "",
    val source: String = "USER", // USER | AI_PRODUCER | AUTOSAVE
    val bpm: Int = 118,
    val tracks: List<DawTrack> = emptyList(),
    val masterEffects: List<EffectInstance> = emptyList(),
    val createdAt: Timestamp? = null,
)

data class CustomEffectPreset(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val effectType: EffectType = EffectType.REVERB,
    val wetDry: Float = 0.35f,
    val params: Map<String, Float> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

data class TrackMeterLevel(
    val rms: Float = 0f,
    val peak: Float = 0f,
)
