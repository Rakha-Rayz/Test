package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.SynthDeckParams
import com.example.daw.StudioUiState
import com.example.daw.StudioViewModel
import com.example.model.InstrumentCatalog
import com.example.model.InstrumentCategory
import com.example.model.InstrumentSpec
import com.example.model.PlayingInterfaceType
import com.example.model.TrackType
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintDeepContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.MintSecondary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.RotaryKnob
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun InstrumentsScreen(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember { mutableStateOf<InstrumentCategory?>(null) }
    val activeSpec = remember(studioState.activeInstrumentId) {
        InstrumentCatalog.byId(studioState.activeInstrumentId)
    }
    var interfaceOverride by remember(activeSpec.id) { mutableStateOf<PlayingInterfaceType?>(null) }
    val effectiveInterface = interfaceOverride ?: activeSpec.interfaceType
    var octaveOffset by remember(activeSpec.id) { mutableIntStateOf(activeSpec.defaultOctave) }

    val filteredInstruments = remember(selectedCategory) {
        if (selectedCategory == null) InstrumentCatalog.all
        else InstrumentCatalog.byCategory(selectedCategory!!)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Virtual Instruments",
                subtitle = "${InstrumentCatalog.all.size} real-time synthesized studio instruments",
                trailing = {
                    Button(
                        onClick = { viewModel.toggleMidiRecording() },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (studioState.isMidiRecording) ErrorCoral else GlassBorder,
                            contentColor = if (studioState.isMidiRecording) ObsidianBackground else TextPrimary,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("instrument_midi_record_button"),
                    ) {
                        Icon(
                            imageVector = if (studioState.isMidiRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                            contentDescription = "Record MIDI",
                            tint = if (studioState.isMidiRecording) ObsidianBackground else ErrorCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (studioState.isMidiRecording) "Stop Rec" else "MIDI Rec")
                    }
                },
            )
        }

        // Category Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${InstrumentCatalog.all.size})") },
                    )
                }
                items(InstrumentCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) },
                    )
                }
            }
        }

        // Instrument Selector Cards
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filteredInstruments, key = { it.id }) { spec ->
                    val isSelected = spec.id == activeSpec.id
                    GlassCard(
                        accentBorder = isSelected,
                        elevated = isSelected,
                        onClick = { viewModel.selectActiveInstrument(spec.id) },
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier
                            .width(172.dp)
                            .testTag("instrument_card_${spec.id.lowercase()}"),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlassBadge(
                                    text = spec.category.label.uppercase(),
                                    accent = if (isSelected) MintPrimary else TextSecondary,
                                )
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        contentDescription = "Active instrument",
                                        tint = MintPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = spec.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = spec.interfaceType.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MintSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Active Instrument Header + Surface Switcher
        item {
            GlassCard(elevated = true, accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeSpec.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(activeSpec.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                val trkType = if (activeSpec.interfaceType == PlayingInterfaceType.DRUM_PADS && activeSpec.category == InstrumentCategory.PERCUSSION) {
                                    TrackType.DRUMS
                                } else {
                                    TrackType.MIDI
                                }
                                viewModel.addTrack(trkType, instrumentId = activeSpec.id, name = activeSpec.name)
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(48.dp).testTag("add_instrument_track_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Track", color = MintPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayingInterfaceType.entries.forEach { iface ->
                            FilterChip(
                                selected = effectiveInterface == iface,
                                onClick = { interfaceOverride = iface },
                                label = { Text(iface.label) },
                            )
                        }
                    }

                    if (effectiveInterface != PlayingInterfaceType.DRUM_PADS) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Octave C$octaveOffset • Touch lower on keys for higher velocity", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { octaveOffset = (octaveOffset - 1).coerceIn(1, 6) }) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Octave down", tint = MintPrimary)
                                }
                                Text("Oct $octaveOffset", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                IconButton(onClick = { octaveOffset = (octaveOffset + 1).coerceIn(1, 6) }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Octave up", tint = MintPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Playable Surface
        item {
            when (effectiveInterface) {
                PlayingInterfaceType.PIANO -> {
                    PlayablePianoKeyboard(
                        baseOctave = octaveOffset,
                        onNoteOn = { pitch, vel -> viewModel.playLiveNote(pitch, vel) },
                        onNoteOff = { pitch -> viewModel.stopLiveNote(pitch) },
                    )
                }

                PlayingInterfaceType.FINGERBOARD -> {
                    PlayableStringFingerboard(
                        spec = activeSpec,
                        baseOctave = octaveOffset,
                        onNoteOn = { pitch, vel -> viewModel.playLiveNote(pitch, vel) },
                        onNoteOff = { pitch -> viewModel.stopLiveNote(pitch) },
                    )
                }

                PlayingInterfaceType.DRUM_PADS -> {
                    PlayableDrumPads(
                        spec = activeSpec,
                        onPadHit = { pitch, vel -> viewModel.playLiveNote(pitch, vel) },
                        onPadRelease = { pitch -> viewModel.stopLiveNote(pitch) },
                    )
                }

                PlayingInterfaceType.SYNTH_DECK -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SynthDeckControlPanel(
                            params = studioState.synthDeckParams,
                            onChange = { viewModel.updateSynthDeckParams(it) },
                        )
                        PlayablePianoKeyboard(
                            baseOctave = octaveOffset,
                            onNoteOn = { pitch, vel -> viewModel.playLiveNote(pitch, vel) },
                            onNoteOff = { pitch -> viewModel.stopLiveNote(pitch) },
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun PlayablePianoKeyboard(
    baseOctave: Int,
    onNoteOn: (Int, Float) -> Unit,
    onNoteOff: (Int) -> Unit,
) {
    val activeKeys = remember { mutableStateMapOf<Int, Boolean>() }
    val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
    val whiteNames = listOf("C", "D", "E", "F", "G", "A", "B", "C", "D", "E", "F", "G", "A", "B")
    // Black key slot index (relative to white key boundaries) -> semitone offset
    val blackSlots = mapOf(
        0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10,
        7 to 13, 8 to 15, 10 to 18, 11 to 20, 12 to 22,
    )
    val baseMidi = (baseOctave + 1) * 12

    GlassCard(
        elevated = true,
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .testTag("piano_keyboard_surface"),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val whiteKeyW = maxWidth / whiteOffsets.size
            val blackKeyW = whiteKeyW * 0.62f

            // White keys row
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                whiteOffsets.forEachIndexed { idx, semi ->
                    val midi = baseMidi + semi
                    val pressed = activeKeys[midi] == true
                    val keyShape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp, topStart = 4.dp, topEnd = 4.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(keyShape)
                            .background(if (pressed) MintPrimary else TextPrimary.copy(alpha = 0.92f))
                            .border(1.dp, ObsidianBackground, keyShape)
                            .pointerInput(midi) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val velocity = (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0.35f, 1.0f)
                                    activeKeys[midi] = true
                                    onNoteOn(midi, velocity)
                                    waitForUpOrCancellation()
                                    activeKeys.remove(midi)
                                    onNoteOff(midi)
                                }
                            },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Text(
                            text = "${whiteNames[idx]}${baseOctave + idx / 7}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ObsidianBackground,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
            }

            // Black keys overlay
            blackSlots.forEach { (whiteIdx, semi) ->
                val midi = baseMidi + semi
                val pressed = activeKeys[midi] == true
                val xOffset = whiteKeyW * (whiteIdx + 1) - (blackKeyW / 2f)
                val bShape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                Box(
                    modifier = Modifier
                        .offset(x = xOffset)
                        .width(blackKeyW)
                        .fillMaxHeight(0.60f)
                        .clip(bShape)
                        .background(if (pressed) MintSecondary else ObsidianBackground)
                        .border(1.dp, if (pressed) MintPrimary else GlassBorder, bShape)
                        .pointerInput(midi) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val velocity = (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0.4f, 1.0f)
                                activeKeys[midi] = true
                                onNoteOn(midi, velocity)
                                waitForUpOrCancellation()
                                activeKeys.remove(midi)
                                onNoteOff(midi)
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun PlayableStringFingerboard(
    spec: InstrumentSpec,
    baseOctave: Int,
    onNoteOn: (Int, Float) -> Unit,
    onNoteOff: (Int) -> Unit,
) {
    // 4-string tuning adapted to instrument pitch register
    val baseMidi = (baseOctave + 1) * 12
    val openStrings = remember(spec.id, baseMidi) {
        when (spec.id) {
            "CELLO", "DOUBLE_BASS" -> listOf(baseMidi - 12, baseMidi - 5, baseMidi + 2, baseMidi + 9) // C-G-D-A
            "CLASSICAL_GUITAR", "ACOUSTIC_GUITAR", "ELECTRIC_GUITAR" -> listOf(baseMidi - 8, baseMidi - 3, baseMidi + 2, baseMidi + 7)
            else -> listOf(baseMidi - 5, baseMidi + 2, baseMidi + 9, baseMidi + 16) // G-D-A-E
        }
    }
    val frets = 8
    val activeCell = remember { mutableStateMapOf<Pair<Int, Int>, Boolean>() }

    GlassCard(
        elevated = true,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("string_fingerboard_surface"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Tap & hold any fret position for expressive ${spec.name} tone",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
            openStrings.reversed().forEachIndexed { sIdx, openPitch ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (fret in 0 until frets) {
                        val pitch = (openPitch + fret).coerceIn(24, 108)
                        val key = sIdx to fret
                        val pressed = activeCell[key] == true
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (pressed) MintPrimary.copy(alpha = 0.85f)
                                    else if (fret == 0) MintDeepContainer
                                    else ObsidianElevated,
                                )
                                .border(1.dp, if (pressed) MintPrimary else GlassBorder, RoundedCornerShape(8.dp))
                                .pointerInput(key, pitch) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val vel = (0.55f + (down.position.y / size.height.coerceAtLeast(1)) * 0.45f).coerceIn(0.4f, 1f)
                                        activeCell[key] = true
                                        onNoteOn(pitch, vel)
                                        waitForUpOrCancellation()
                                        activeCell.remove(key)
                                        onNoteOff(pitch)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = midiNoteLabel(pitch),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pressed) ObsidianBackground else if (fret == 0) MintPrimary else TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayableDrumPads(
    spec: InstrumentSpec,
    onPadHit: (Int, Float) -> Unit,
    onPadRelease: (Int) -> Unit,
) {
    val pads = remember(spec.id) {
        when (spec.id) {
            "GAMELAN", "ANGKLUNG" -> {
                val scaleNotes = listOf(
                    60 to "1 (Ji)", 62 to "2 (Ro)", 64 to "3 (Lu)", 67 to "5 (Mo)",
                    69 to "6 (Nem)", 72 to "1' (Ji)", 74 to "2' (Ro)", 76 to "3' (Lu)",
                    79 to "5' (Mo)", 81 to "6' (Nem)", 55 to "Gong 5", 57 to "Gong 6",
                    48 to "Kenong", 50 to "Kempul", 52 to "Bonang", 84 to "Peking",
                )
                scaleNotes
            }
            "TIMPANI" -> {
                listOf(
                    36 to "C2", 38 to "D2", 40 to "E2", 41 to "F2",
                    43 to "G2", 45 to "A2", 47 to "B2", 48 to "C3",
                    50 to "D3", 52 to "E3", 53 to "F3", 55 to "G3",
                    37 to "C#2", 39 to "Eb2", 42 to "F#2", 46 to "Bb2",
                )
            }
            else -> {
                listOf(
                    36 to "KICK", 38 to "SNARE", 39 to "CLAP", 42 to "CL HAT",
                    46 to "OP HAT", 37 to "RIM", 41 to "LO TOM", 45 to "MID TOM",
                    48 to "HI TOM", 49 to "CRASH", 51 to "RIDE", 43 to "FLOOR",
                    54 to "TAMB", 56 to "COWBELL", 35 to "SUB KICK", 40 to "E-SNARE",
                )
            }
        }
    }
    val activePads = remember { mutableStateMapOf<Int, Boolean>() }

    GlassCard(
        elevated = true,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("drum_pads_surface"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in 0 until 4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (col in 0 until 4) {
                        val (pitch, label) = pads[row * 4 + col]
                        val pressed = activePads[pitch] == true
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (pressed) MintPrimary
                                    else ObsidianElevated,
                                )
                                .border(
                                    width = if (pressed) 2.dp else 1.dp,
                                    color = if (pressed) MintPrimary else MintSecondary.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .pointerInput(pitch) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val vel = (0.65f + (down.position.y / size.height.coerceAtLeast(1)) * 0.35f).coerceIn(0.4f, 1f)
                                        activePads[pitch] = true
                                        onPadHit(pitch, vel)
                                        waitForUpOrCancellation()
                                        activePads.remove(pitch)
                                        onPadRelease(pitch)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (pressed) ObsidianBackground else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SynthDeckControlPanel(
    params: SynthDeckParams,
    onChange: (SynthDeckParams) -> Unit,
) {
    GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Synth Modulation Matrix", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                GlassBadge(text = "REAL-TIME DSP")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                RotaryKnob(
                    label = "CUTOFF",
                    value = params.cutoff,
                    onValueChange = { onChange(params.copy(cutoff = it)) },
                )
                RotaryKnob(
                    label = "DETUNE",
                    value = params.detune,
                    onValueChange = { onChange(params.copy(detune = it)) },
                )
                RotaryKnob(
                    label = "ATTACK",
                    value = ((params.attackScale - 0.2f) / 2.3f).coerceIn(0f, 1f),
                    onValueChange = { onChange(params.copy(attackScale = 0.2f + it * 2.3f)) },
                    valueText = "${"%.1f".format(params.attackScale)}x",
                )
                RotaryKnob(
                    label = "RELEASE",
                    value = ((params.releaseScale - 0.2f) / 2.3f).coerceIn(0f, 1f),
                    onValueChange = { onChange(params.copy(releaseScale = 0.2f + it * 2.3f)) },
                    valueText = "${"%.1f".format(params.releaseScale)}x",
                )
                RotaryKnob(
                    label = "VIBRATO",
                    value = params.vibratoDepth,
                    onValueChange = { onChange(params.copy(vibratoDepth = it)) },
                )
            }
        }
    }
}
