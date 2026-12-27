package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.daw.ProjectsUiState
import com.example.daw.StudioDestination
import com.example.daw.StudioUiState
import com.example.model.StudioProject
import com.example.model.TrackMeterLevel
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VuMeterBar
import com.example.ui.theme.WarningAmber

@Composable
fun HomeScreen(
    studioState: StudioUiState,
    projectsState: ProjectsUiState,
    isPlaying: Boolean,
    masterMeter: TrackMeterLevel,
    onTogglePlay: () -> Unit,
    onOpenDestination: (StudioDestination) -> Unit,
    onOpenProject: (StudioProject) -> Unit,
    onNewProjectClick: () -> Unit,
    onOpenGeminiPanel: () -> Unit,
) {
    val active = studioState.activeProject
    val recentProjects = (projectsState as? ProjectsUiState.Ready)?.projects.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero Studio Banner
        item {
            GlassCard(
                elevated = true,
                accentBorder = true,
                contentPadding = PaddingValues(0.dp),
            ) {
                Column {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.img_studio_hero)
                        } else null

                        AsyncImage(
                            model = R.drawable.img_studio_hero,
                            contentDescription = "EchoForge studio hero banner",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 7.5f)
                                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassBadge(text = "44.1 kHz STEREO ENGINE")
                            GlassBadge(
                                text = studioState.settings.aiPermissionMode.label.uppercase(),
                                accent = WarningAmber,
                            )
                        }
                    }

                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (active.title.isNotBlank()) active.title else "EchoForge Studio",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${active.bpm} BPM • ${active.timeSignatureNum}/${active.timeSignatureDen} • ${active.musicalKey} • ${active.tracks.size} Tracks",
                            style = MaterialTheme.typography.labelMedium,
                            color = MintPrimary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        VuMeterBar(
                            level = masterMeter.rms,
                            peak = masterMeter.peak,
                            vertical = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onTogglePlay,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MintPrimary,
                                    contentColor = ObsidianBackground,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_play_button"),
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlaying) "Pause Mix" else "Play Mix", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onOpenDestination(StudioDestination.STUDIO) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_open_studio_button"),
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MintPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open DAW", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Gemini Music Producer Quick Launch
        item {
            GlassCard(
                accentBorder = true,
                onClick = onOpenGeminiPanel,
                modifier = Modifier.testTag("home_gemini_card"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val orbPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_producer_orb)
                    } else null
                    AsyncImage(
                        model = R.drawable.img_producer_orb,
                        contentDescription = "Gemini Music Producer orb",
                        placeholder = orbPainter,
                        error = orbPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gemini Music Producer",
                            style = MaterialTheme.typography.titleMedium,
                            color = MintPrimary,
                        )
                        Text(
                            text = "Listen, mix, compose MIDI & arrange with permissioned AI control",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open Gemini Producer",
                        tint = MintPrimary,
                    )
                }
            }
        }

        // Studio Quick Actions Grid
        item {
            StudioSectionHeader(
                title = "Studio Modules",
                subtitle = "Jump directly into instruments, samples, or projects",
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickModuleCard(
                    title = "New Project",
                    subtitle = "Start track",
                    icon = Icons.Rounded.Add,
                    onClick = onNewProjectClick,
                    modifier = Modifier.weight(1f).testTag("home_new_project"),
                )
                QuickModuleCard(
                    title = "Instruments",
                    subtitle = "32 Playable",
                    icon = Icons.Rounded.Piano,
                    onClick = { onOpenDestination(StudioDestination.INSTRUMENTS) },
                    modifier = Modifier.weight(1f).testTag("home_instruments"),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickModuleCard(
                    title = "Samples",
                    subtitle = "Loops & MIDI",
                    icon = Icons.Rounded.LibraryMusic,
                    onClick = { onOpenDestination(StudioDestination.SAMPLES) },
                    modifier = Modifier.weight(1f).testTag("home_samples"),
                )
                QuickModuleCard(
                    title = "Projects",
                    subtitle = "${recentProjects.size} Cloud Synced",
                    icon = Icons.Rounded.FolderOpen,
                    onClick = { onOpenDestination(StudioDestination.PROJECTS) },
                    modifier = Modifier.weight(1f).testTag("home_projects"),
                )
            }
        }

        // Recent Projects
        item {
            StudioSectionHeader(
                title = "Recent Sessions",
                subtitle = "Tap any session to load into the DAW",
                trailing = {
                    OutlinedButton(
                        onClick = { onOpenDestination(StudioDestination.PROJECTS) },
                        shape = CircleShape,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("All Projects", color = MintPrimary)
                    }
                },
            )
        }

        if (recentProjects.isEmpty()) {
            item {
                GlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val emptyPainter = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.img_empty_console)
                        } else null
                        AsyncImage(
                            model = R.drawable.img_empty_console,
                            contentDescription = "Empty studio console",
                            placeholder = emptyPainter,
                            error = emptyPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Setting up your starter studio session...", color = TextSecondary)
                    }
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recentProjects.take(6), key = { it.id }) { proj ->
                        val isCurrent = proj.id == active.id
                        GlassCard(
                            accentBorder = isCurrent,
                            onClick = {
                                onOpenProject(proj)
                                onOpenDestination(StudioDestination.STUDIO)
                            },
                            modifier = Modifier.width(220.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    GlassBadge(
                                        text = if (isCurrent) "ACTIVE" else "${proj.bpm} BPM",
                                        accent = if (isCurrent) MintPrimary else TextSecondary,
                                    )
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = proj.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${proj.tracks.size} Tracks • ${proj.musicalKey}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickModuleCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MintPrimary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
            }
        }
    }
}
