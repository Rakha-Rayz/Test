package com.example.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.daw.StudioUiState
import com.example.daw.StudioViewModel
import com.example.model.SampleCategory
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.MintSecondary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun SamplesScreen(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var favoritesOnly by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "Imported Audio"
            viewModel.importAudioFile(uri, name)
        }
    }

    val filtered = remember(
        studioState.allSamples,
        studioState.sampleSearchQuery,
        studioState.selectedSampleCategory,
        studioState.favoriteSampleIds,
        favoritesOnly,
    ) {
        val q = studioState.sampleSearchQuery.trim()
        studioState.allSamples.filter { s ->
            val matchesSearch = q.isBlank() ||
                s.name.contains(q, ignoreCase = true) ||
                s.category.label.contains(q, ignoreCase = true) ||
                s.musicalKey.contains(q, ignoreCase = true)
            val matchesCategory = studioState.selectedSampleCategory == null || s.category == studioState.selectedSampleCategory
            val matchesFav = !favoritesOnly || s.id in studioState.favoriteSampleIds
            matchesSearch && matchesCategory && matchesFav
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Samples & MIDI Library",
                subtitle = "${filtered.size} royalty-free packs & user imports",
                trailing = {
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("audio/*")) },
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_audio_sample_button"),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import audio", tint = MintPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import", color = MintPrimary)
                    }
                },
            )
        }

        item {
            OutlinedTextField(
                value = studioState.sampleSearchQuery,
                onValueChange = { viewModel.setSampleSearchQuery(it) },
                placeholder = { Text("Search drums, chords, gamelan, key...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search samples", tint = MintPrimary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sample_search_input"),
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text("★ Favorites") },
                    )
                }
                item {
                    FilterChip(
                        selected = studioState.selectedSampleCategory == null,
                        onClick = { viewModel.selectSampleCategory(null) },
                        label = { Text("All") },
                    )
                }
                items(SampleCategory.entries) { cat ->
                    FilterChip(
                        selected = studioState.selectedSampleCategory == cat,
                        onClick = { viewModel.selectSampleCategory(cat) },
                        label = { Text(cat.label) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No samples match your current filter. Try clearing search or importing an audio file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { sample ->
                val isPreviewing = studioState.previewingSampleId == sample.id
                val isFav = sample.id in studioState.favoriteSampleIds

                GlassCard(
                    accentBorder = isPreviewing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = { viewModel.previewSample(sample) },
                            modifier = Modifier.testTag("sample_preview_${sample.id}"),
                        ) {
                            Icon(
                                imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPreviewing) "Stop preview" else "Preview sample",
                                tint = if (isPreviewing) WarningAmber else MintPrimary,
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = sample.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                GlassBadge(
                                    text = if (sample.isImported) "IMPORTED" else sample.category.label.uppercase(),
                                    accent = if (sample.midiNotes.isNotEmpty()) WarningAmber else MintSecondary,
                                )
                            }
                            Text(
                                text = "${sample.bpm} BPM • ${sample.musicalKey} • ${sample.durationBeats.toInt()} beats • ${sample.licenseInfo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        IconButton(onClick = { viewModel.toggleFavoriteSample(sample.id) }) {
                            Icon(
                                imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = if (isFav) "Remove favorite" else "Favorite sample",
                                tint = if (isFav) WarningAmber else TextSecondary,
                            )
                        }

                        Button(
                            onClick = { viewModel.insertSampleToStudio(sample) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MintPrimary,
                                contentColor = ObsidianBackground,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("insert_sample_${sample.id}"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
