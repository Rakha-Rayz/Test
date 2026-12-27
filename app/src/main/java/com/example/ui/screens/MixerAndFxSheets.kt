package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.daw.ExportUiState
import com.example.daw.StudioUiState
import com.example.daw.StudioViewModel
import com.example.model.EffectInstance
import com.example.model.EffectTier
import com.example.model.EffectType
import com.example.model.ExportFormat
import com.example.model.TrackMeterLevel
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.RotaryKnob
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VuMeterBar
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixerBottomSheet(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    trackMeters: Map<String, TrackMeterLevel>,
    masterMeter: TrackMeterLevel,
    onOpenEffects: (trackId: String, isMaster: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val project = studioState.activeProject
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSecondary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Studio Mixer Console", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Channel strips, stereo pan, live VU & Master Chain", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close mixer", tint = TextSecondary)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(project.tracks, key = { it.id }) { track ->
                    val meter = trackMeters[track.id] ?: TrackMeterLevel()
                    GlassCard(
                        modifier = Modifier.width(136.dp),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(track.colorHex)),
                            )
                            Text(
                                text = track.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            RotaryKnob(
                                label = "PAN",
                                value = (track.pan + 1f) / 2f,
                                onValueChange = { viewModel.setTrackPan(track.id, it * 2f - 1f) },
                                valueText = when {
                                    track.pan < -0.08f -> "L${(-track.pan * 100).toInt()}"
                                    track.pan > 0.08f -> "R${(track.pan * 100).toInt()}"
                                    else -> "C"
                                },
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.height(120.dp),
                            ) {
                                VuMeterBar(
                                    level = meter.rms,
                                    peak = meter.peak,
                                    vertical = true,
                                    modifier = Modifier.width(10.dp).fillMaxHeight(),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        "${(track.volume * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MintPrimary,
                                    )
                                    Slider(
                                        value = track.volume,
                                        onValueChange = { viewModel.setTrackVolume(track.id, it) },
                                        valueRange = 0f..1.35f,
                                        colors = SliderDefaults.colors(thumbColor = MintPrimary, activeTrackColor = MintPrimary),
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    onClick = { viewModel.toggleTrackMute(track.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (track.muted) ErrorCoral.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                                ) {
                                    Text("M", color = if (track.muted) ErrorCoral else TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                                Surface(
                                    onClick = { viewModel.toggleTrackSolo(track.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (track.solo) WarningAmber.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                                ) {
                                    Text("S", color = if (track.solo) WarningAmber else TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }

                            OutlinedButton(
                                onClick = { onOpenEffects(track.id, false) },
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                            ) {
                                Text("FX (${track.effects.size})", style = MaterialTheme.typography.labelSmall, color = MintPrimary)
                            }
                        }
                    }
                }

                // Master Channel Strip
                item(key = "master_strip") {
                    GlassCard(
                        accentBorder = true,
                        modifier = Modifier.width(150.dp),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassBadge(text = "MASTER BUS")
                            Text(
                                text = "${(project.masterVolume * 100).toInt()}% Output",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintPrimary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.height(145.dp),
                            ) {
                                VuMeterBar(
                                    level = masterMeter.rms,
                                    peak = masterMeter.peak,
                                    vertical = true,
                                    modifier = Modifier.width(12.dp).fillMaxHeight(),
                                )
                                Slider(
                                    value = project.masterVolume,
                                    onValueChange = { viewModel.setMasterVolume(it) },
                                    valueRange = 0f..1.5f,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Button(
                                onClick = { onOpenEffects("master", true) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                            ) {
                                Text("Master Chain (${project.masterEffects.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectsRackBottomSheet(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    trackId: String,
    isMaster: Boolean,
    onDismiss: () -> Unit,
) {
    val project = studioState.activeProject
    val track = project.tracks.firstOrNull { it.id == trackId }
    val effects = if (isMaster) project.masterEffects else track?.effects.orEmpty()
    val title = if (isMaster) "Master Processing Chain" else "${track?.name ?: "Track"} Insert FX"

    var showAddFxPicker by remember { mutableStateOf(false) }
    var savePresetTarget by remember { mutableStateOf<EffectInstance?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSecondary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("${effects.size} active processor(s) • Real-time DSP", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Button(
                    onClick = { showAddFxPicker = true },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                    modifier = Modifier.height(44.dp).testTag("fx_add_btn"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add FX", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (effects.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No effects inserted yet. Tap 'Add FX' to load Reverb, Compressor, Parametric EQ, Auto-Tune, Sidechain, or Mastering Chain.",
                        color = TextSecondary,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(effects, key = { it.id }) { fx ->
                        GlassCard(accentBorder = !fx.bypassed) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        IconButton(
                                            onClick = { viewModel.updateEffect(trackId, isMaster, fx.copy(bypassed = !fx.bypassed)) },
                                        ) {
                                            Icon(
                                                Icons.Rounded.PowerSettingsNew,
                                                contentDescription = "Bypass effect",
                                                tint = if (!fx.bypassed) MintPrimary else TextSecondary,
                                            )
                                        }
                                        Column {
                                            Text(fx.type.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                            Text(fx.type.shortDesc, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { viewModel.moveEffectOrder(trackId, isMaster, fx.id, -1) }) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = TextSecondary)
                                        }
                                        IconButton(onClick = { viewModel.moveEffectOrder(trackId, isMaster, fx.id, 1) }) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = TextSecondary)
                                        }
                                        IconButton(onClick = { savePresetTarget = fx }) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save preset", tint = MintPrimary)
                                        }
                                        IconButton(onClick = { viewModel.removeEffect(trackId, isMaster, fx.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Remove effect", tint = ErrorCoral)
                                        }
                                    }
                                }

                                // Presets row (Built-in + User Custom Presets)
                                val customForType = studioState.customPresets.filter { it.effectType == fx.type }
                                if (fx.type.presets.isNotEmpty() || customForType.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        fx.type.presets.forEach { preset ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    viewModel.updateEffect(
                                                        trackId,
                                                        isMaster,
                                                        fx.copy(wetDry = preset.wetDry, params = fx.params + preset.params),
                                                    )
                                                },
                                                label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                        customForType.forEach { cp ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    viewModel.updateEffect(
                                                        trackId,
                                                        isMaster,
                                                        fx.copy(wetDry = cp.wetDry, params = fx.params + cp.params),
                                                    )
                                                },
                                                label = { Text("★ ${cp.name}", style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                    }
                                }

                                // Wet/Dry + Parameter Knobs
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    RotaryKnob(
                                        label = "WET/DRY",
                                        value = fx.wetDry,
                                        onValueChange = { viewModel.updateEffect(trackId, isMaster, fx.copy(wetDry = it)) },
                                    )
                                    fx.type.params.forEach { spec ->
                                        val raw = fx.params[spec.key] ?: spec.defaultValue
                                        val norm = ((raw - spec.min) / (spec.max - spec.min).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                                        RotaryKnob(
                                            label = spec.label.uppercase(),
                                            value = norm,
                                            onValueChange = { n ->
                                                val mapped = spec.min + n * (spec.max - spec.min)
                                                viewModel.updateEffect(
                                                    trackId,
                                                    isMaster,
                                                    fx.copy(params = fx.params + (spec.key to mapped)),
                                                )
                                            },
                                            valueText = "${(norm * 100).toInt()}${spec.unit}",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddFxPicker) {
        var tierFilter by remember { mutableStateOf<EffectTier?>(null) }
        val filtered = EffectType.entries.filter { tierFilter == null || it.tier == tierFilter }
        AlertDialog(
            onDismissRequest = { showAddFxPicker = false },
            containerColor = ObsidianSecondary,
            title = { Text("Effects Library (26 DSP Modules)", color = TextPrimary) },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = tierFilter == null, onClick = { tierFilter = null }, label = { Text("All") })
                        FilterChip(selected = tierFilter == EffectTier.ESSENTIAL, onClick = { tierFilter = EffectTier.ESSENTIAL }, label = { Text("Essential") })
                        FilterChip(selected = tierFilter == EffectTier.PRO, onClick = { tierFilter = EffectTier.PRO }, label = { Text("Pro") })
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(filtered) { fxType ->
                            Surface(
                                onClick = {
                                    viewModel.addEffect(trackId, isMaster, fxType)
                                    showAddFxPicker = false
                                },
                                color = Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fxType.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        Text(fxType.shortDesc, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    GlassBadge(
                                        text = if (fxType.tier == EffectTier.PRO) "PRO" else "FX",
                                        accent = if (fxType.tier == EffectTier.PRO) WarningAmber else MintPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddFxPicker = false }) { Text("Close", color = TextSecondary) }
            },
        )
    }

    savePresetTarget?.let { fx ->
        var presetName by remember { mutableStateOf("${fx.type.displayName} Custom") }
        AlertDialog(
            onDismissRequest = { savePresetTarget = null },
            containerColor = ObsidianSecondary,
            title = { Text("Save Custom Preset", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveEffectPreset(presetName, fx)
                        savePresetTarget = null
                    },
                ) { Text("Save to Cloud", color = MintPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { savePresetTarget = null }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PianoRollBottomSheet(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    trackId: String,
    clipId: String,
    onDismiss: () -> Unit,
) {
    val track = studioState.activeProject.tracks.firstOrNull { it.id == trackId }
    val clip = track?.clips?.firstOrNull { it.id == clipId }
    val pitches = (72 downTo 48).toList() // C5 down to C3
    val steps = (0 until 16).map { it * 0.5f } // 8 beats in 1/8th steps

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSecondary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("MIDI Piano Roll • ${track?.name ?: "Track"}", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("${clip?.name ?: "Pattern"} • Tap grid cells to compose notes", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close piano roll", tint = TextSecondary)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (clip == null) {
                Text("Clip not found.", color = TextSecondary)
            } else {
                val hScroll = rememberScrollState()
                LazyColumn(modifier = Modifier.height(380.dp)) {
                    items(pitches) { pitch ->
                        val noteName = midiNoteLabel(pitch)
                        val isBlack = noteName.contains("#")
                        Row(
                            modifier = Modifier.fillMaxWidth().height(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .fillMaxHeight()
                                    .background(if (isBlack) ObsidianBackground else ObsidianElevated)
                                    .border(0.5.dp, GlassBorder),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(noteName, style = MaterialTheme.typography.labelSmall, color = if (noteName.startsWith("C")) MintPrimary else TextSecondary)
                            }
                            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                                steps.forEach { stepBeat ->
                                    val active = clip.notes.any {
                                        it.pitch == pitch && kotlin.math.abs(it.startBeat - stepBeat) < 0.15f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(34.dp)
                                            .fillMaxHeight()
                                            .background(if (active) MintPrimary else if (isBlack) ObsidianBackground.copy(alpha = 0.7f) else ObsidianSecondary)
                                            .border(0.5.dp, GlassBorder)
                                            .clickable {
                                                viewModel.toggleMidiNoteInClip(trackId, clipId, pitch, stepBeat, 0.5f)
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExportProjectDialog(
    exportState: ExportUiState,
    defaultFormat: ExportFormat,
    onExport: (ExportFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selectedFormat by remember { mutableStateOf(defaultFormat) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSecondary,
        title = { Text("Export Master Mix", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Bounce all active tracks, automation, insert FX, and Master Chain to studio audio:", color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label) },
                        )
                    }
                }
                if (exportState.isExporting) {
                    LinearProgressIndicator(
                        progress = { exportState.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MintPrimary,
                    )
                    Text("Rendering ${(exportState.progress * 100).toInt()}%...", style = MaterialTheme.typography.labelMedium, color = MintPrimary)
                }
                exportState.error?.let { err ->
                    Text(err, color = ErrorCoral, style = MaterialTheme.typography.bodyMedium)
                }
                exportState.result?.let { res ->
                    GlassCard(accentBorder = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Export Complete!", color = MintPrimary, fontWeight = FontWeight.Bold)
                            Text("${res.file.name} (${"%.1f".format(res.durationSeconds)}s)", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Button(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = res.format.mimeType
                                        putExtra(Intent.EXTRA_STREAM, res.contentUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share EchoForge Mix"))
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Share / Save File")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onExport(selectedFormat) },
                enabled = !exportState.isExporting,
                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
            ) {
                Text("Render Mix")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        },
    )
}

fun midiNoteLabel(midi: Int): String {
    val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val octave = (midi / 12) - 1
    return "${names[midi % 12]}$octave"
}
