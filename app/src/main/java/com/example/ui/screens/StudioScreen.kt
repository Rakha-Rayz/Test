package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.RecordingUiState
import com.example.daw.StudioViewModel
import com.example.daw.StudioSheet
import com.example.daw.StudioUiState
import com.example.model.DawTrack
import com.example.model.InstrumentCatalog
import com.example.model.SnapGrid
import com.example.model.TimelineClip
import com.example.model.TrackMeterLevel
import com.example.model.TrackType
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.MintSecondary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackColorPalette
import com.example.ui.theme.VuMeterBar
import com.example.ui.theme.WarningAmber

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    isPlaying: Boolean,
    playheadBeat: Float,
    trackMeters: Map<String, TrackMeterLevel>,
    recordingState: RecordingUiState,
    onOpenSheet: (StudioSheet) -> Unit,
) {
    val project = studioState.activeProject
    val timelineScroll = rememberScrollState()
    val dpPerBeat = 34.dp
    val dpPerBeatPx = with(LocalDensity.current) { dpPerBeat.toPx() }
    val totalBeats = project.totalBeats.coerceAtLeast(24f)

    var showAddTrackDialog by remember { mutableStateOf(false) }
    var showBpmDialog by remember { mutableStateOf(false) }
    var showRenameTrackTarget by remember { mutableStateOf<DawTrack?>(null) }
    var showMicRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startAudioRecording()
        } else {
            showMicRationale = true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. Transport & DAW Toolbar
        GlassCard(
            elevated = true,
            cornerRadius = 0.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Transport buttons
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.stopPlayback() },
                            modifier = Modifier.testTag("studio_stop_btn"),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = TextPrimary)
                        }
                        Surface(
                            onClick = { viewModel.togglePlayPause() },
                            shape = CircleShape,
                            color = MintPrimary,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("studio_play_btn"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = ObsidianBackground,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        // Mic Record Button
                        Surface(
                            onClick = {
                                if (recordingState.isRecording || recordingState.isCountingDown) {
                                    viewModel.stopAudioRecording()
                                } else if (viewModel.recordingEngine.hasRecordPermission()) {
                                    viewModel.startAudioRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = CircleShape,
                            color = if (recordingState.isRecording || recordingState.isCountingDown) ErrorCoral else ErrorCoral.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("studio_record_btn"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                    contentDescription = "Record Audio",
                                    tint = if (recordingState.isRecording) ObsidianBackground else ErrorCoral,
                                )
                            }
                        }
                    }

                    // Timecode & BPM
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val bar = (playheadBeat / project.timeSignatureNum).toInt() + 1
                        val beatInBar = (playheadBeat % project.timeSignatureNum).toInt() + 1
                        Text(
                            text = "BAR %02d.%d".format(bar, beatInBar),
                            style = MaterialTheme.typography.titleMedium,
                            color = MintPrimary,
                        )
                        Surface(
                            onClick = { showBpmDialog = true },
                            color = Color.Transparent,
                        ) {
                            Text(
                                text = "${project.bpm} BPM • ${project.timeSignatureNum}/${project.timeSignatureDen}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                            )
                        }
                    }

                    // Undo / Redo / Mixer / Export
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.undo() },
                            enabled = studioState.canUndo,
                            modifier = Modifier.testTag("studio_undo_btn"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo",
                                tint = if (studioState.canUndo) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                            )
                        }
                        IconButton(
                            onClick = { viewModel.redo() },
                            enabled = studioState.canRedo,
                            modifier = Modifier.testTag("studio_redo_btn"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = "Redo",
                                tint = if (studioState.canRedo) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                            )
                        }
                        IconButton(
                            onClick = { onOpenSheet(StudioSheet.Mixer(studioState.selectedTrackId)) },
                            modifier = Modifier.testTag("studio_mixer_btn"),
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Open Mixer", tint = MintPrimary)
                        }
                    }
                }

                // Secondary toolbar: Loop, Metronome, Snap, Clip actions, Export
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = project.loopEnabled,
                        onClick = { viewModel.toggleLoop() },
                        label = { Text("Loop") },
                        leadingIcon = { Icon(Icons.Rounded.Loop, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    FilterChip(
                        selected = studioState.metronomeEnabled,
                        onClick = { viewModel.toggleMetronome() },
                        label = { Text("Click") },
                        leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    var snapExpanded by remember { mutableStateOf(false) }
                    Box {
                        FilterChip(
                            selected = studioState.snapGrid != SnapGrid.OFF,
                            onClick = { snapExpanded = true },
                            label = { Text("Snap ${studioState.snapGrid.label}") },
                            leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                        DropdownMenu(expanded = snapExpanded, onDismissRequest = { snapExpanded = false }) {
                            SnapGrid.entries.forEach { grid ->
                                DropdownMenuItem(
                                    text = { Text(grid.label) },
                                    onClick = {
                                        viewModel.setSnapGrid(grid)
                                        snapExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    FilterChip(
                        selected = recordingState.punchInEnabled,
                        onClick = {
                            viewModel.recordingEngine.togglePunchIn(
                                !recordingState.punchInEnabled,
                                project.loopStartBeat,
                                project.loopEndBeat,
                            )
                        },
                        label = { Text("Punch") },
                    )
                    IconButton(onClick = { viewModel.splitSelectedClipAtPlayhead() }) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = "Split clip at playhead", tint = TextPrimary)
                    }
                    IconButton(onClick = { viewModel.copySelectedClip() }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy clip", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = { viewModel.pasteClipToSelectedTrack() },
                        enabled = studioState.copiedClip != null,
                    ) {
                        Icon(
                            Icons.Rounded.ContentPaste,
                            contentDescription = "Paste clip",
                            tint = if (studioState.copiedClip != null) MintPrimary else TextSecondary.copy(alpha = 0.35f),
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.quantizeSelectedClip() },
                        shape = CircleShape,
                        modifier = Modifier.height(40.dp),
                    ) {
                        Text("Quantize", style = MaterialTheme.typography.labelMedium, color = MintPrimary)
                    }
                    OutlinedButton(
                        onClick = { onOpenSheet(StudioSheet.ExportDialog) },
                        shape = CircleShape,
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("studio_export_btn"),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
            }
        }

        // Countdown / Recording Live Banner
        if (recordingState.isCountingDown || recordingState.isRecording) {
            Surface(
                color = ErrorCoral.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = ErrorCoral)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (recordingState.isCountingDown) {
                                "Countdown: Beat ${recordingState.countdownBeat} / 4"
                            } else {
                                "Recording Take • ${"%.1f".format(recordingState.elapsedBeats)} beats"
                            },
                            color = ErrorCoral,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    VuMeterBar(
                        level = recordingState.inputPeak,
                        peak = recordingState.inputPeak,
                        vertical = false,
                        modifier = Modifier.width(80.dp).height(8.dp),
                    )
                }
            }
        }

        // 2. Ruler Row (Synced horizontally with tracks)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(ObsidianSecondary),
        ) {
            Box(
                modifier = Modifier
                    .width(126.dp)
                    .fillMaxHeight()
                    .border(0.5.dp, GlassBorder)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = studioState.lastAutosaveLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MintPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(timelineScroll)
                    .clickable {
                        // Tap ruler seeks playhead back to beat 0 or loop start
                        viewModel.seekToBeat(0f)
                    },
            ) {
                val widthDp = dpPerBeat * totalBeats
                Canvas(modifier = Modifier.width(widthDp).fillMaxHeight()) {
                    val stepPx = dpPerBeat.toPx()
                    val numBeats = totalBeats.toInt()
                    for (b in 0..numBeats) {
                        val x = b * stepPx
                        val isBar = b % project.timeSignatureNum.coerceAtLeast(1) == 0
                        drawLine(
                            color = if (isBar) MintPrimary.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f),
                            start = Offset(x, if (isBar) 0f else size.height * 0.55f),
                            end = Offset(x, size.height),
                            strokeWidth = if (isBar) 2f else 1f,
                        )
                    }
                    if (project.loopEnabled) {
                        val lx1 = project.loopStartBeat * stepPx
                        val lx2 = project.loopEndBeat * stepPx
                        drawRect(
                            color = MintPrimary.copy(alpha = 0.16f),
                            topLeft = Offset(lx1, 0f),
                            size = androidx.compose.ui.geometry.Size((lx2 - lx1).coerceAtLeast(4f), size.height),
                        )
                    }
                    val playX = playheadBeat * stepPx
                    drawLine(
                        color = MintPrimary,
                        start = Offset(playX, 0f),
                        end = Offset(playX, size.height),
                        strokeWidth = 3f,
                    )
                }
            }
        }

        // 3. Multitrack Lanes
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 100.dp),
        ) {
            items(project.tracks, key = { it.id }) { track ->
                val isSelected = track.id == studioState.selectedTrackId
                val meter = trackMeters[track.id] ?: TrackMeterLevel()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSelected) 1.dp else 0.5.dp,
                            color = if (isSelected) MintPrimary.copy(alpha = 0.45f) else GlassBorder,
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp),
                    ) {
                        // Left Track Header
                        TrackHeaderCell(
                            track = track,
                            isSelected = isSelected,
                            meter = meter,
                            onSelect = { viewModel.selectTrack(track.id) },
                            onToggleMute = { viewModel.toggleTrackMute(track.id) },
                            onToggleSolo = { viewModel.toggleTrackSolo(track.id) },
                            onOpenFx = { onOpenSheet(StudioSheet.EffectsRack(track.id, isMaster = false)) },
                            onRename = { showRenameTrackTarget = track },
                            onDuplicate = { viewModel.duplicateTrack(track.id) },
                            onDelete = { viewModel.deleteTrack(track.id) },
                            onToggleAuto = { viewModel.toggleTrackAutomationVisible(track.id) },
                        )

                        // Right Timeline Lane
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(ObsidianBackground)
                                .horizontalScroll(timelineScroll),
                        ) {
                            val laneWidth = dpPerBeat * totalBeats
                            Box(
                                modifier = Modifier
                                    .width(laneWidth)
                                    .fillMaxHeight()
                                    .clickable {
                                        viewModel.selectTrack(track.id)
                                        if (track.type != TrackType.AUDIO && track.clips.isEmpty()) {
                                            val newClipId = viewModel.createEmptyMidiClip(track.id, startBeat = 0f, lengthBeats = 8f)
                                            onOpenSheet(StudioSheet.PianoRoll(track.id, newClipId))
                                        }
                                    },
                            ) {
                                // Grid lines
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stepPx = dpPerBeat.toPx()
                                    for (b in 0..totalBeats.toInt()) {
                                        val x = b * stepPx
                                        val isBar = b % project.timeSignatureNum.coerceAtLeast(1) == 0
                                        drawLine(
                                            color = Color.White.copy(alpha = if (isBar) 0.12f else 0.04f),
                                            start = Offset(x, 0f),
                                            end = Offset(x, size.height),
                                        )
                                    }
                                    val playX = playheadBeat * stepPx
                                    drawLine(
                                        color = MintPrimary.copy(alpha = 0.7f),
                                        start = Offset(playX, 0f),
                                        end = Offset(playX, size.height),
                                        strokeWidth = 2f,
                                    )
                                }

                                // Clips
                                track.clips.forEach { clip ->
                                    TimelineClipBlock(
                                        clip = clip,
                                        track = track,
                                        isSelected = clip.id == studioState.selectedClipId,
                                        dpPerBeat = dpPerBeat,
                                        dpPerBeatPx = dpPerBeatPx,
                                        onSelect = { viewModel.selectClip(track.id, clip.id) },
                                        onOpenEditor = {
                                            viewModel.selectClip(track.id, clip.id)
                                            if (track.type != TrackType.AUDIO) {
                                                onOpenSheet(StudioSheet.PianoRoll(track.id, clip.id))
                                            }
                                        },
                                        onMoveDeltaBeats = { delta ->
                                            viewModel.moveClip(track.id, clip.id, clip.startBeat + delta)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Optional Automation Lane
                    if (track.automationVisible) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .background(ObsidianElevated.copy(alpha = 0.7f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(126.dp)
                                    .padding(horizontal = 10.dp),
                            ) {
                                Text(
                                    text = "Vol Automation",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .horizontalScroll(timelineScroll)
                                    .clickable {
                                        viewModel.addAutomationPoint(track.id, playheadBeat, 0.75f)
                                    },
                            ) {
                                Canvas(modifier = Modifier.width(dpPerBeat * totalBeats).fillMaxHeight()) {
                                    val pts = track.volumeAutomation.sortedBy { it.beat }
                                    val stepPx = dpPerBeat.toPx()
                                    if (pts.isEmpty()) {
                                        val y = size.height * (1f - (track.volume / 1.25f).coerceIn(0f, 1f))
                                        drawLine(WarningAmber.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 2f)
                                    } else {
                                        val path = Path()
                                        pts.forEachIndexed { i, pt ->
                                            val x = pt.beat * stepPx
                                            val y = size.height * (1f - pt.value.coerceIn(0f, 1f))
                                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            drawCircle(WarningAmber, radius = 5f, center = Offset(x, y))
                                        }
                                        drawPath(path, WarningAmber, style = Stroke(width = 2.5f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Add Track Button Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showAddTrackDialog = true },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_add_track_btn"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MintPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Track / Instrument", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            val selected = project.tracks.firstOrNull { it.id == studioState.selectedTrackId }
                                ?: project.tracks.firstOrNull()
                            if (selected != null) {
                                val clipId = selected.clips.firstOrNull()?.id
                                    ?: viewModel.createEmptyMidiClip(selected.id)
                                onOpenSheet(StudioSheet.PianoRoll(selected.id, clipId))
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_open_piano_roll_btn"),
                    ) {
                        Icon(Icons.Rounded.Piano, contentDescription = null, tint = MintPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Piano Roll", color = TextPrimary)
                    }
                }
            }
        }
    }

    // Add Track Dialog
    if (showAddTrackDialog) {
        var selectedInst by remember { mutableStateOf("VIOLA") }
        AlertDialog(
            onDismissRequest = { showAddTrackDialog = false },
            containerColor = ObsidianSecondary,
            title = { Text("Add Studio Track", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose track type or virtual instrument:", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.addTrack(TrackType.AUDIO, name = "Vocal / Mic")
                                showAddTrackDialog = false
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = ErrorCoral)
                            Spacer(Modifier.width(4.dp))
                            Text("Audio Mic", color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.addTrack(TrackType.DRUMS, instrumentId = "ACOUSTIC_DRUM_KIT", name = "Acoustic Drums")
                                showAddTrackDialog = false
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text("Drums", color = MintPrimary)
                        }
                    }
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(InstrumentCatalog.all) { inst ->
                            Surface(
                                onClick = { selectedInst = inst.id },
                                color = if (selectedInst == inst.id) MintPrimary.copy(alpha = 0.16f) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(inst.name, color = TextPrimary)
                                    Text(inst.category.label, style = MaterialTheme.typography.labelSmall, color = MintPrimary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addTrack(TrackType.MIDI, instrumentId = selectedInst)
                        showAddTrackDialog = false
                    },
                ) {
                    Text("Add MIDI Track", color = MintPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTrackDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }

    // BPM & Time Signature Dialog
    if (showBpmDialog) {
        var bpmSlider by remember { mutableFloatStateOf(project.bpm.toFloat()) }
        var sigNum by remember { mutableStateOf(project.timeSignatureNum) }
        AlertDialog(
            onDismissRequest = { showBpmDialog = false },
            containerColor = ObsidianSecondary,
            title = { Text("Tempo & Time Signature", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${bpmSlider.toInt()} BPM", style = MaterialTheme.typography.headlineMedium, color = MintPrimary)
                    Slider(
                        value = bpmSlider,
                        onValueChange = { bpmSlider = it },
                        valueRange = 40f..240f,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 3, 6).forEach { n ->
                            FilterChip(
                                selected = sigNum == n,
                                onClick = { sigNum = n },
                                label = { Text("$n/${if (n == 6) 8 else 4}") },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setBpm(bpmSlider.toInt())
                        viewModel.setTimeSignature(sigNum, if (sigNum == 6) 8 else 4)
                        showBpmDialog = false
                    },
                ) {
                    Text("Apply", color = MintPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBpmDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }

    // Rename Track Dialog
    showRenameTrackTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { showRenameTrackTarget = null },
            containerColor = ObsidianSecondary,
            title = { Text("Rename Track", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Track Name") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameTrack(target.id, text)
                        showRenameTrackTarget = null
                    },
                ) { Text("Save", color = MintPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameTrackTarget = null }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            containerColor = ObsidianSecondary,
            title = { Text("Microphone Permission", color = TextPrimary) },
            text = { Text("EchoForge needs microphone permission to record live audio takes into your tracks.", color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMicRationale = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) { Text("Try Again", color = MintPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) { Text("Close", color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun TrackHeaderCell(
    track: DawTrack,
    isSelected: Boolean,
    meter: TrackMeterLevel,
    onSelect: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onOpenFx: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onToggleAuto: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val trackColor = Color(track.colorHex)

    Row(
        modifier = Modifier
            .width(126.dp)
            .fillMaxHeight()
            .background(if (isSelected) ObsidianElevated else ObsidianSecondary)
            .clickable(onClick = onSelect)
            .padding(6.dp),
    ) {
        // Color accent bar
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(trackColor),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Track options", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
                        DropdownMenuItem(text = { Text("Effects (${track.effects.size})") }, onClick = { menuOpen = false; onOpenFx() })
                        DropdownMenuItem(text = { Text("Automation Lane") }, leadingIcon = { Icon(Icons.Rounded.AutoGraph, null) }, onClick = { menuOpen = false; onToggleAuto() })
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuOpen = false; onDuplicate() })
                        DropdownMenuItem(text = { Text("Delete Track", color = ErrorCoral) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = ErrorCoral) }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }

            Text(
                text = InstrumentCatalog.byId(track.instrumentId).name,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    onClick = onToggleMute,
                    shape = RoundedCornerShape(6.dp),
                    color = if (track.muted) ErrorCoral.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                ) {
                    Text(
                        "M",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (track.muted) ErrorCoral else TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    onClick = onToggleSolo,
                    shape = RoundedCornerShape(6.dp),
                    color = if (track.solo) WarningAmber.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                ) {
                    Text(
                        "S",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (track.solo) WarningAmber else TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    onClick = onOpenFx,
                    shape = RoundedCornerShape(6.dp),
                    color = if (track.effects.isNotEmpty()) MintPrimary.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                ) {
                    Text(
                        "FX",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (track.effects.isNotEmpty()) MintPrimary else TextSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        VuMeterBar(
            level = meter.rms,
            peak = meter.peak,
            vertical = true,
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun TimelineClipBlock(
    clip: TimelineClip,
    track: DawTrack,
    isSelected: Boolean,
    dpPerBeat: androidx.compose.ui.unit.Dp,
    dpPerBeatPx: Float,
    onSelect: () -> Unit,
    onOpenEditor: () -> Unit,
    onMoveDeltaBeats: (Float) -> Unit,
) {
    val trackColor = Color(track.colorHex)
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .offset(x = dpPerBeat * clip.startBeat, y = 8.dp)
            .width(dpPerBeat * clip.lengthBeats.coerceAtLeast(1f))
            .height(86.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(trackColor.copy(alpha = if (isSelected) 0.28f else 0.16f))
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) MintPrimary else trackColor.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
            )
            .pointerInput(clip.id) {
                detectDragGestures(
                    onDragStart = {
                        dragAccumPx = 0f
                        onSelect()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumPx += dragAmount.x
                    },
                    onDragEnd = {
                        val deltaBeats = dragAccumPx / dpPerBeatPx
                        if (kotlin.math.abs(deltaBeats) >= 0.2f) {
                            onMoveDeltaBeats(deltaBeats)
                        }
                    },
                )
            }
            .clickable { onOpenEditor() }
            .padding(6.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = clip.name,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (clip.waveformPeaks.isNotEmpty()) {
                    val barW = (size.width / clip.waveformPeaks.size).coerceAtLeast(2f)
                    clip.waveformPeaks.forEachIndexed { idx, pk ->
                        val h = size.height * pk.coerceIn(0.08f, 1f)
                        val x = idx * barW
                        drawLine(
                            color = trackColor,
                            start = Offset(x, (size.height - h) / 2f),
                            end = Offset(x, (size.height + h) / 2f),
                            strokeWidth = (barW * 0.65f).coerceAtLeast(1.5f),
                        )
                    }
                } else if (clip.notes.isNotEmpty()) {
                    val minP = clip.notes.minOf { it.pitch } - 2
                    val maxP = clip.notes.maxOf { it.pitch } + 2
                    val span = (maxP - minP).coerceAtLeast(12)
                    clip.notes.forEach { n ->
                        val nx = (n.startBeat / clip.lengthBeats.coerceAtLeast(1f)) * size.width
                        val nw = (n.durationBeats / clip.lengthBeats.coerceAtLeast(1f)) * size.width
                        val ny = size.height * (1f - ((n.pitch - minP).toFloat() / span))
                        drawRect(
                            color = trackColor,
                            topLeft = Offset(nx, ny.coerceIn(2f, size.height - 5f)),
                            size = androidx.compose.ui.geometry.Size(nw.coerceAtLeast(4f), 4f),
                        )
                    }
                }
            }
        }
    }
}
