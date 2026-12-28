package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.daw.ProjectsUiState
import com.example.daw.StudioDestination
import com.example.daw.StudioUiState
import com.example.daw.StudioViewModel
import com.example.model.AiCommandCategory
import com.example.model.AiPermissionMode
import com.example.model.ExportFormat
import com.example.model.StudioProject
import com.example.ui.auth.signOutUser
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth

@Composable
fun ProjectsScreen(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    projectsState: ProjectsUiState,
    onOpenNewProject: () -> Unit,
    onOpenRenameProject: (StudioProject) -> Unit,
    onOpenExport: () -> Unit,
    onNavigateToStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<StudioProject?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Studio Projects",
                subtitle = "Cloud-synced sessions, backups & recovery checkpoints",
                trailing = {
                    Button(
                        onClick = onOpenNewProject,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                        modifier = Modifier.height(48.dp).testTag("projects_new_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        // Active Project Quick Actions
        if (studioState.activeProject.id.isNotBlank()) {
            item {
                GlassCard(elevated = true, accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                GlassBadge(text = "ACTIVE SESSION • ${studioState.lastAutosaveLabel.uppercase()}")
                                Spacer(Modifier.height(4.dp))
                                Text(studioState.activeProject.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                Text("${studioState.activeProject.bpm} BPM • ${studioState.activeProject.tracks.size} Tracks", color = TextSecondary)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.createManualCheckpoint("Manual Snapshot") },
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save Checkpoint", color = MintPrimary)
                            }
                            OutlinedButton(
                                onClick = onOpenExport,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export Audio", color = MintPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Projects List
        when (projectsState) {
            ProjectsUiState.Loading -> item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MintPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("Syncing cloud studio projects...", color = TextSecondary)
                }
            }
            is ProjectsUiState.Error -> item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(projectsState.message, color = ErrorCoral)
                }
            }
            is ProjectsUiState.Ready -> {
                items(projectsState.projects, key = { it.id }) { proj ->
                    val isCurrent = proj.id == studioState.activeProject.id
                    GlassCard(
                        accentBorder = isCurrent,
                        onClick = {
                            viewModel.openProject(proj)
                            onNavigateToStudio()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = proj.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isCurrent) GlassBadge(text = "OPEN")
                                }
                                Text(
                                    text = "${proj.bpm} BPM • ${proj.musicalKey} • ${proj.tracks.size} Tracks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            Row {
                                IconButton(onClick = { onOpenRenameProject(proj) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename project", tint = TextSecondary)
                                }
                                IconButton(onClick = { viewModel.duplicateProject(proj) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate project", tint = MintPrimary)
                                }
                                IconButton(onClick = { pendingDelete = proj }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete project", tint = ErrorCoral)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Checkpoints & Recovery History
        if (studioState.checkpoints.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                StudioSectionHeader(
                    title = "Version Checkpoints",
                    subtitle = "Restore earlier snapshots of ${studioState.activeProject.title}",
                )
            }
            items(studioState.checkpoints, key = { it.id }) { cp ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cp.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Source: ${cp.source} • ${cp.tracks.size} tracks • ${cp.bpm} BPM", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        OutlinedButton(
                            onClick = { viewModel.restoreCheckpoint(cp) },
                            shape = CircleShape,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore", color = MintPrimary)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    pendingDelete?.let { proj ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = ObsidianSecondary,
            title = { Text("Delete Project?", color = TextPrimary) },
            text = { Text("Permanently remove \"${proj.title}\" and its cloud checkpoints?", color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProject(proj)
                        pendingDelete = null
                    },
                ) { Text("Delete", color = ErrorCoral) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }
}

@Composable
fun SettingsScreen(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    onSignedOut: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = remember {
        if (FirebaseApp.getApps(context).isNotEmpty()) {
            runCatching { Firebase.auth.currentUser }.getOrNull()
        } else null
    }
    val settings = studioState.settings

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "Studio Settings",
                subtitle = "Audio engine, AI producer safety & cloud account",
            )
        }

        // Account Card
        item {
            GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user?.displayName ?: "Studio Producer", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(user?.email ?: "Signed in with Google", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    OutlinedButton(
                        onClick = { signOutUser(context, scope, onSignOutComplete = onSignedOut) },
                        shape = CircleShape,
                        modifier = Modifier.height(48.dp).testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = ErrorCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out", color = ErrorCoral)
                    }
                }
            }
        }

        // AI Producer Permission Controls
        item {
            GlassCard(elevated = true, accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MintPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Gemini AI Permission & Safety", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiPermissionMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.aiPermissionMode == mode,
                                onClick = { viewModel.setAiPermissionMode(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    Text(settings.aiPermissionMode.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                    if (settings.aiPermissionMode == AiPermissionMode.AUTONOMOUS) {
                        Text("Autonomous Allowed Actions:", style = MaterialTheme.typography.labelLarge, color = WarningAmber)
                        AiCommandCategory.entries.forEach { cat ->
                            val checked = cat in settings.autonomousLimits.allowedCategories
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(cat.label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { viewModel.setAutonomousCategory(cat, it) },
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.revokeAutonomousPermissions() },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("revoke_ai_permissions_button"),
                    ) {
                        Text("Revoke AI Autonomous Access (Set Suggestion Mode)", color = WarningAmber)
                    }
                }
            }
        }

        // Studio Audio & Workflow Preferences
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("DAW & Audio Engine", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    SettingsToggleRow(
                        title = "Project Cloud Autosave",
                        subtitle = "Automatically sync project edits to Firestore",
                        checked = settings.autosaveEnabled,
                        onCheckedChange = { viewModel.setAutosaveEnabled(it) },
                    )
                    SettingsToggleRow(
                        title = "Recording 1-Bar Count-In",
                        subtitle = "Play 4 metronome clicks before mic capture starts",
                        checked = settings.countdownEnabled,
                        onCheckedChange = { viewModel.setCountdownEnabled(it) },
                    )
                    SettingsToggleRow(
                        title = "Low-Latency Audio Buffer",
                        subtitle = "Optimize AudioTrack buffer frames for live keyboard play",
                        checked = settings.lowLatencyBuffer,
                        onCheckedChange = { viewModel.setLowLatencyBuffer(it) },
                    )
                    Text("Default Audio Export Format", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = settings.defaultExportFormat == fmt,
                                onClick = { viewModel.setDefaultExportFormat(fmt) },
                                label = { Text(fmt.label) },
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun NewProjectDialog(
    onCreate: (title: String, starterTemplate: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("Midnight Glass") }
    var useStarter by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSecondary,
        title = { Text("Create Studio Project", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Project Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = useStarter, onClick = { useStarter = true }, label = { Text("4-Track Starter") })
                    FilterChip(selected = !useStarter, onClick = { useStarter = false }, label = { Text("Blank Piano") })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, useStarter) },
                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}

@Composable
fun RenameProjectDialog(
    project: StudioProject,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(project.id) { mutableStateOf(project.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSecondary,
        title = { Text("Rename Project", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("New Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(title) },
                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}
