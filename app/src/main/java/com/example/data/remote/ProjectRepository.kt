package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.model.CustomEffectPreset
import com.example.model.DawTrack
import com.example.model.EffectInstance
import com.example.model.EffectType
import com.example.model.MidiNote
import com.example.model.ProjectCheckpoint
import com.example.model.StudioProject
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

class ProjectRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = null,
) {
    private val localProjects = MutableStateFlow<List<StudioProject>>(emptyList())
    private val localCheckpoints = MutableStateFlow<Map<String, List<ProjectCheckpoint>>>(emptyMap())
    private val localPresets = MutableStateFlow<List<CustomEffectPreset>>(emptyList())

    constructor(context: Context) : this(
        db = runCatching {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
            } else null
        }.getOrNull(),
        auth = runCatching {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) Firebase.auth else null
        }.getOrNull(),
    )

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeProjects(userId: String): Flow<List<StudioProject>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val firestore = db ?: run {
            emitAll(localProjects)
            return@flow
        }
        val path = "users/$userId/projects"
        emitAll(
            firestore.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> parseProject(doc) }
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeCheckpoints(userId: String, projectId: String): Flow<List<ProjectCheckpoint>> = flow {
        if (userId.isBlank() || projectId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val firestore = db
        if (firestore == null) {
            emitAll(localCheckpoints.map { it[projectId].orEmpty() })
            return@flow
        }
        val path = "users/$userId/projects/$projectId/checkpoints"
        emitAll(
            firestore.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("checkpoints")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> parseCheckpoint(doc) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observePresets(userId: String): Flow<List<CustomEffectPreset>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val firestore = db
        if (firestore == null) {
            emitAll(localPresets)
            return@flow
        }
        val path = "users/$userId/presets"
        emitAll(
            firestore.collection("users").document(userId).collection("presets")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> parsePreset(doc) }
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun createProject(project: StudioProject): Result<StudioProject> {
        val firestore = db
        if (firestore == null || auth == null) {
            val id = "loc_${System.currentTimeMillis()}"
            val created = project.copy(id = id, userId = "local_offline_studio")
            localProjects.update { listOf(created) + it }
            return Result.success(created)
        }
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val docRef = firestore.collection("users").document(uid).collection("projects").document()
        return try {
            val verifiedUid = requireUserId()
            check(verifiedUid == uid)
            val payload = project.toFirestoreMap(verifiedUid, includeCreatedAt = true)
            docRef.set(payload).await()
            Result.success(project.copy(id = docRef.id, userId = verifiedUid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: StudioProject): Result<Unit> {
        val firestore = db
        if (firestore == null || auth == null) {
            localProjects.update { list -> list.map { if (it.id == project.id) project else it } }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Project ID cannot be blank on update" }
            val docRef = firestore.collection("users").document(uid).collection("projects").document(project.id)
            docPath = docRef.path
            val payload = project.toFirestoreMap(uid, includeCreatedAt = false)
            // Remove userId from update payload to align strictly with affectedKeys().hasOnly(...)
            val updateMap = payload.filterKeys { it != "userId" }
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        val firestore = db
        if (firestore == null || auth == null) {
            localProjects.update { list -> list.filterNot { it.id == projectId } }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val docRef = firestore.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createCheckpoint(
        project: StudioProject,
        label: String,
        source: String,
    ): Result<String> {
        val firestore = db
        if (firestore == null || auth == null) {
            val cpId = "cp_${System.currentTimeMillis()}"
            val cp = ProjectCheckpoint(
                id = cpId,
                userId = "local_offline_studio",
                projectId = project.id,
                label = label,
                source = source,
                bpm = project.bpm,
                tracks = project.tracks,
                masterEffects = project.masterEffects,
            )
            localCheckpoints.update { map ->
                val cur = map[project.id].orEmpty()
                map + (project.id to (listOf(cp) + cur))
            }
            return Result.success(cpId)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}/checkpoints"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Parent project ID is required for checkpoints" }
            val cpRef = firestore.collection("users").document(uid)
                .collection("projects").document(project.id)
                .collection("checkpoints").document()
            docPath = cpRef.path
            val validSource = if (source in listOf("USER", "AI_PRODUCER", "AUTOSAVE")) source else "USER"
            val payload = mapOf(
                "userId" to uid,
                "projectId" to project.id,
                "label" to label.trim().ifBlank { "Checkpoint" }.take(100),
                "source" to validSource,
                "bpm" to project.bpm.coerceIn(40, 240).toLong(),
                "tracks" to project.tracks.take(32).map { it.toFirestoreMap() },
                "masterEffects" to project.masterEffects.take(16).map { it.toFirestoreMap() },
                "createdAt" to FieldValue.serverTimestamp(),
            )
            cpRef.set(payload).await()
            Result.success(cpRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCustomPreset(
        name: String,
        effect: EffectInstance,
    ): Result<Unit> {
        val firestore = db
        if (firestore == null || auth == null) {
            val preset = CustomEffectPreset(
                id = "pre_${System.currentTimeMillis()}",
                userId = "local_offline_studio",
                name = name.trim().ifBlank { "${effect.type.displayName} Custom" }.take(60),
                effectType = effect.type,
                wetDry = effect.wetDry.coerceIn(0f, 1f),
                params = effect.params,
            )
            localPresets.update { listOf(preset) + it }
            return Result.success(Unit)
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets"
        return try {
            val uid = requireUserId()
            val presetRef = firestore.collection("users").document(uid).collection("presets").document()
            docPath = presetRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to name.trim().ifBlank { "${effect.type.displayName} Custom" }.take(60),
                "effectType" to effect.type.name,
                "wetDry" to effect.wetDry.coerceIn(0f, 1f).toDouble(),
                "params" to effect.params.mapValues { it.value.toDouble() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            presetRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun parseProject(doc: DocumentSnapshot): StudioProject? {
        val data = doc.data ?: return null
        val rawTracks = (data["tracks"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            ?.map { DawTrack.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
            ?: emptyList()
        val rawMasterFx = (data["masterEffects"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            ?.map { EffectInstance.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
            ?: emptyList()

        return StudioProject(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            title = data["title"] as? String ?: "Untitled Session",
            bpm = ((data["bpm"] as? Number)?.toInt() ?: 118).coerceIn(40, 240),
            timeSignatureNum = ((data["timeSignatureNum"] as? Number)?.toInt() ?: 4).coerceIn(2, 12),
            timeSignatureDen = (data["timeSignatureDen"] as? Number)?.toInt() ?: 4,
            musicalKey = data["musicalKey"] as? String ?: "A Minor",
            loopEnabled = data["loopEnabled"] as? Boolean ?: true,
            loopStartBeat = (data["loopStartBeat"] as? Number)?.toFloat() ?: 0f,
            loopEndBeat = (data["loopEndBeat"] as? Number)?.toFloat() ?: 16f,
            masterVolume = (data["masterVolume"] as? Number)?.toFloat() ?: 0.9f,
            masterEffects = rawMasterFx,
            tracks = rawTracks,
            thumbnailPalette = data["thumbnailPalette"] as? String ?: "emerald_obsidian",
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }

    private fun parseCheckpoint(doc: DocumentSnapshot): ProjectCheckpoint? {
        val data = doc.data ?: return null
        val rawTracks = (data["tracks"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            ?.map { DawTrack.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
            ?: emptyList()
        val rawMasterFx = (data["masterEffects"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            ?.map { EffectInstance.fromFirestoreMap(it.mapKeys { e -> e.key.toString() }) }
            ?: emptyList()
        return ProjectCheckpoint(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            projectId = data["projectId"] as? String ?: "",
            label = data["label"] as? String ?: "Checkpoint",
            source = data["source"] as? String ?: "USER",
            bpm = ((data["bpm"] as? Number)?.toInt() ?: 118).coerceIn(40, 240),
            tracks = rawTracks,
            masterEffects = rawMasterFx,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }

    private fun parsePreset(doc: DocumentSnapshot): CustomEffectPreset? {
        val data = doc.data ?: return null
        val type = EffectType.byName(data["effectType"] as? String ?: "REVERB")
        val rawParams = (data["params"] as? Map<*, *>)
            ?.mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toFloat()?.let { key to it } } }
            ?.toMap()
            ?: emptyMap()
        return CustomEffectPreset(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            name = data["name"] as? String ?: "Custom Preset",
            effectType = type,
            wetDry = ((data["wetDry"] as? Number)?.toFloat() ?: type.defaultWetDry).coerceIn(0f, 1f),
            params = rawParams,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }

    companion object {
        fun buildStarterProject(uid: String, title: String = "Obsidian Pulse"): StudioProject {
            val chordClip = TimelineClip(
                id = "clip_chords_1",
                name = "Rhodes Am9 Progression",
                startBeat = 0f,
                lengthBeats = 16f,
                notes = listOf(
                    // Bar 1: Am9
                    MidiNote("n1", 57, 0f, 3.7f, 0.78f),
                    MidiNote("n2", 60, 0f, 3.7f, 0.74f),
                    MidiNote("n3", 64, 0f, 3.7f, 0.76f),
                    MidiNote("n4", 67, 0f, 3.7f, 0.72f),
                    // Bar 2: Fmaj7
                    MidiNote("n5", 53, 4f, 3.7f, 0.78f),
                    MidiNote("n6", 57, 4f, 3.7f, 0.74f),
                    MidiNote("n7", 60, 4f, 3.7f, 0.76f),
                    MidiNote("n8", 64, 4f, 3.7f, 0.72f),
                    // Bar 3: Cmaj7
                    MidiNote("n9", 48, 8f, 3.7f, 0.76f),
                    MidiNote("n10", 55, 8f, 3.7f, 0.72f),
                    MidiNote("n11", 59, 8f, 3.7f, 0.75f),
                    MidiNote("n12", 64, 8f, 3.7f, 0.74f),
                    // Bar 4: Em7
                    MidiNote("n13", 52, 12f, 3.7f, 0.78f),
                    MidiNote("n14", 55, 12f, 3.7f, 0.74f),
                    MidiNote("n15", 59, 12f, 3.7f, 0.76f),
                    MidiNote("n16", 62, 12f, 3.7f, 0.75f),
                ),
            )
            val drumClip = TimelineClip(
                id = "clip_drums_1",
                name = "Electronic Groove",
                startBeat = 0f,
                lengthBeats = 16f,
                notes = buildList {
                    for (bar in 0 until 4) {
                        val b = bar * 4f
                        add(MidiNote("dk_${bar}_1", 36, b + 0f, 0.5f, 0.96f))
                        add(MidiNote("dk_${bar}_2", 38, b + 1f, 0.45f, 0.90f))
                        add(MidiNote("dk_${bar}_3", 36, b + 2.5f, 0.5f, 0.88f))
                        add(MidiNote("dk_${bar}_4", 38, b + 3f, 0.45f, 0.92f))
                        for (h in 0 until 8) {
                            val pitch = if (h == 7) 46 else 42
                            add(MidiNote("dh_${bar}_$h", pitch, b + h * 0.5f, 0.25f, if (h % 2 == 0) 0.72f else 0.50f))
                        }
                    }
                },
            )
            val bassClip = TimelineClip(
                id = "clip_bass_1",
                name = "Sub Synth Bass",
                startBeat = 0f,
                lengthBeats = 16f,
                notes = listOf(
                    MidiNote("sb1", 45, 0f, 1.8f, 0.90f),
                    MidiNote("sb2", 45, 2.5f, 1.2f, 0.82f),
                    MidiNote("sb3", 41, 4f, 1.8f, 0.90f),
                    MidiNote("sb4", 41, 6.5f, 1.2f, 0.82f),
                    MidiNote("sb5", 36, 8f, 1.8f, 0.90f),
                    MidiNote("sb6", 36, 10.5f, 1.2f, 0.82f),
                    MidiNote("sb7", 40, 12f, 1.8f, 0.90f),
                    MidiNote("sb8", 43, 14.5f, 1.2f, 0.86f),
                ),
            )

            return StudioProject(
                userId = uid,
                title = title,
                bpm = 116,
                timeSignatureNum = 4,
                timeSignatureDen = 4,
                musicalKey = "A Minor",
                loopEnabled = true,
                loopStartBeat = 0f,
                loopEndBeat = 16f,
                masterVolume = 0.90f,
                masterEffects = listOf(
                    EffectInstance("mfx_1", EffectType.MASTERING_CHAIN, bypassed = false, wetDry = 1.0f),
                ),
                tracks = listOf(
                    DawTrack(
                        id = "trk_rhodes",
                        name = "Rhodes Keys",
                        type = TrackType.MIDI,
                        instrumentId = "RHODES",
                        colorHex = 0xFF75E6B1L,
                        groupName = "Harmonics",
                        volume = 0.78f,
                        pan = -0.15f,
                        clips = listOf(chordClip),
                        effects = listOf(
                            EffectInstance("fx_rhodes_rev", EffectType.REVERB, wetDry = 0.30f),
                        ),
                    ),
                    DawTrack(
                        id = "trk_drums",
                        name = "Obsidian Kit",
                        type = TrackType.DRUMS,
                        instrumentId = "ELECTRONIC_DRUM_KIT",
                        colorHex = 0xFFF4C56AL,
                        groupName = "Rhythm",
                        volume = 0.86f,
                        pan = 0.0f,
                        clips = listOf(drumClip),
                        effects = listOf(
                            EffectInstance("fx_drum_comp", EffectType.COMPRESSOR, wetDry = 1.0f),
                        ),
                    ),
                    DawTrack(
                        id = "trk_bass",
                        name = "Analog Sub",
                        type = TrackType.MIDI,
                        instrumentId = "SYNTHESIZER",
                        colorHex = 0xFF64D2FFL,
                        groupName = "Rhythm",
                        volume = 0.82f,
                        pan = 0.0f,
                        clips = listOf(bassClip),
                    ),
                ),
            )
        }
    }
}
