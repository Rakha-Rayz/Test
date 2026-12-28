package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.daw.StudioDestination
import com.example.daw.StudioSheet
import com.example.daw.StudioViewModel
import com.example.ui.components.FloatingGeminiPanel
import com.example.ui.screens.AiProducerScreen
import com.example.ui.screens.ExportProjectDialog
import com.example.ui.screens.EffectsRackBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InstrumentsScreen
import com.example.ui.screens.MixerBottomSheet
import com.example.ui.screens.NewProjectDialog
import com.example.ui.screens.PianoRollBottomSheet
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.RenameProjectDialog
import com.example.ui.screens.SamplesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.LiquidGlassBackground
import com.example.ui.theme.MintDeepContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun EchoForgeApp(
    viewModel: StudioViewModel,
    onSignedOut: () -> Unit = {},
) {
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val playheadBeat by viewModel.playheadBeat.collectAsStateWithLifecycle()
    val trackMeters by viewModel.trackMeters.collectAsStateWithLifecycle()
    val masterMeter by viewModel.masterMeter.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(StudioDestination.HOME) }
    var activeSheet by remember { mutableStateOf<StudioSheet>(StudioSheet.None) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(studioState.statusBanner) {
        val msg = studioState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    BackHandler(enabled = activeSheet != StudioSheet.None) {
        activeSheet = StudioSheet.None
    }

    BackHandler(enabled = activeSheet == StudioSheet.None && currentDestination != StudioDestination.HOME) {
        currentDestination = StudioDestination.HOME
    }

    val primaryCompactTabs = remember {
        listOf(
            StudioDestination.HOME,
            StudioDestination.STUDIO,
            StudioDestination.INSTRUMENTS,
            StudioDestination.SAMPLES,
            StudioDestination.AI_PRODUCER,
        )
    }

    LiquidGlassBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 720.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopGlassStudioBar(
                        projectTitle = studioState.activeProject.title.ifBlank { stringResource(R.string.app_name) },
                        autosaveLabel = studioState.lastAutosaveLabel,
                        currentDestination = currentDestination,
                        onSelectDestination = { currentDestination = it },
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = ObsidianSecondary.copy(alpha = 0.94f),
                            tonalElevation = 0.dp,
                            modifier = Modifier.border(width = 1.dp, color = GlassBorder),
                        ) {
                            primaryCompactTabs.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = destinationIcon(dest),
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MintPrimary,
                                        selectedTextColor = MintPrimary,
                                        indicatorColor = MintDeepContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary,
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (currentDestination != StudioDestination.AI_PRODUCER && !aiState.isFloatingExpanded) {
                        FloatingActionButton(
                            onClick = { viewModel.toggleFloatingAiPanel(true) },
                            shape = CircleShape,
                            containerColor = MintPrimary,
                            contentColor = ObsidianBackground,
                            modifier = Modifier.testTag("floating_gemini_fab"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "Open Gemini Music Producer")
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = ObsidianSecondary.copy(alpha = 0.86f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .border(width = 1.dp, color = GlassBorder),
                        ) {
                            Spacer(Modifier.height(8.dp))
                            StudioDestination.entries.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentDestination == dest,
                                    onClick = { currentDestination = dest },
                                    icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MintPrimary,
                                        selectedTextColor = MintPrimary,
                                        indicatorColor = MintDeepContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary,
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.name.lowercase()}"),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (currentDestination) {
                            StudioDestination.HOME -> HomeScreen(
                                studioState = studioState,
                                projectsState = projectsState,
                                isPlaying = isPlaying,
                                masterMeter = masterMeter,
                                onTogglePlay = { viewModel.togglePlayPause() },
                                onOpenDestination = { currentDestination = it },
                                onOpenProject = { viewModel.openProject(it) },
                                onNewProjectClick = { activeSheet = StudioSheet.NewProjectDialog },
                                onOpenGeminiPanel = { viewModel.toggleFloatingAiPanel(true) },
                            )

                            StudioDestination.STUDIO -> StudioScreen(
                                viewModel = viewModel,
                                studioState = studioState,
                                isPlaying = isPlaying,
                                playheadBeat = playheadBeat,
                                trackMeters = trackMeters,
                                recordingState = recordingState,
                                onOpenSheet = { activeSheet = it },
                            )

                            StudioDestination.INSTRUMENTS -> InstrumentsScreen(
                                viewModel = viewModel,
                                studioState = studioState,
                            )

                            StudioDestination.SAMPLES -> SamplesScreen(
                                viewModel = viewModel,
                                studioState = studioState,
                            )

                            StudioDestination.AI_PRODUCER -> AiProducerScreen(
                                viewModel = viewModel,
                                studioState = studioState,
                                aiState = aiState,
                            )

                            StudioDestination.PROJECTS -> ProjectsScreen(
                                viewModel = viewModel,
                                studioState = studioState,
                                projectsState = projectsState,
                                onOpenNewProject = { activeSheet = StudioSheet.NewProjectDialog },
                                onOpenRenameProject = { activeSheet = StudioSheet.RenameProjectDialog(it) },
                                onOpenExport = {
                                    viewModel.clearExportState()
                                    activeSheet = StudioSheet.ExportDialog
                                },
                                onNavigateToStudio = { currentDestination = StudioDestination.STUDIO },
                            )

                            StudioDestination.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                studioState = studioState,
                                onSignedOut = onSignedOut,
                            )
                        }

                        // Floating Gemini Producer Assistant Overlay
                        androidx.compose.animation.AnimatedVisibility(
                            visible = aiState.isFloatingExpanded && currentDestination != StudioDestination.AI_PRODUCER,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp),
                        ) {
                            FloatingGeminiPanel(
                                viewModel = viewModel,
                                studioState = studioState,
                                aiState = aiState,
                                onOpenFullProducer = {
                                    viewModel.toggleFloatingAiPanel(false)
                                    currentDestination = StudioDestination.AI_PRODUCER
                                },
                                onClose = { viewModel.toggleFloatingAiPanel(false) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Modal Bottom Sheets & Dialogs
    when (val sheet = activeSheet) {
        StudioSheet.None -> Unit
        is StudioSheet.Mixer -> MixerBottomSheet(
            viewModel = viewModel,
            studioState = studioState,
            trackMeters = trackMeters,
            masterMeter = masterMeter,
            onOpenEffects = { trkId, isMaster ->
                activeSheet = StudioSheet.EffectsRack(trkId, isMaster)
            },
            onDismiss = { activeSheet = StudioSheet.None },
        )

        is StudioSheet.EffectsRack -> EffectsRackBottomSheet(
            viewModel = viewModel,
            studioState = studioState,
            trackId = sheet.trackId,
            isMaster = sheet.isMaster,
            onDismiss = { activeSheet = StudioSheet.None },
        )

        is StudioSheet.PianoRoll -> PianoRollBottomSheet(
            viewModel = viewModel,
            studioState = studioState,
            trackId = sheet.trackId,
            clipId = sheet.clipId,
            onDismiss = { activeSheet = StudioSheet.None },
        )

        StudioSheet.ExportDialog -> ExportProjectDialog(
            exportState = exportState,
            defaultFormat = studioState.settings.defaultExportFormat,
            onExport = { fmt -> viewModel.exportProject(fmt) },
            onDismiss = {
                viewModel.clearExportState()
                activeSheet = StudioSheet.None
            },
        )

        StudioSheet.NewProjectDialog -> NewProjectDialog(
            onCreate = { title, starter ->
                viewModel.createNewProject(title, starter)
                activeSheet = StudioSheet.None
            },
            onDismiss = { activeSheet = StudioSheet.None },
        )

        is StudioSheet.RenameProjectDialog -> RenameProjectDialog(
            project = sheet.project,
            onRename = { newTitle ->
                viewModel.renameProject(sheet.project, newTitle)
                activeSheet = StudioSheet.None
            },
            onDismiss = { activeSheet = StudioSheet.None },
        )
    }
}

@Composable
private fun TopGlassStudioBar(
    projectTitle: String,
    autosaveLabel: String,
    currentDestination: StudioDestination,
    onSelectDestination: (StudioDestination) -> Unit,
) {
    Surface(
        color = ObsidianSecondary.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MintPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "• $projectTitle",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                GlassBadge(text = autosaveLabel)
                IconButton(
                    onClick = { onSelectDestination(StudioDestination.PROJECTS) },
                    modifier = Modifier.testTag("top_projects_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Projects",
                        tint = if (currentDestination == StudioDestination.PROJECTS) MintPrimary else TextSecondary,
                    )
                }
                IconButton(
                    onClick = { onSelectDestination(StudioDestination.SETTINGS) },
                    modifier = Modifier.testTag("top_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = if (currentDestination == StudioDestination.SETTINGS) MintPrimary else TextSecondary,
                    )
                }
            }
        }
    }
}

private fun destinationIcon(dest: StudioDestination): ImageVector = when (dest) {
    StudioDestination.HOME -> Icons.Rounded.Home
    StudioDestination.STUDIO -> Icons.Rounded.GraphicEq
    StudioDestination.INSTRUMENTS -> Icons.Rounded.Piano
    StudioDestination.SAMPLES -> Icons.Rounded.LibraryMusic
    StudioDestination.AI_PRODUCER -> Icons.Rounded.AutoAwesome
    StudioDestination.PROJECTS -> Icons.Rounded.FolderOpen
    StudioDestination.SETTINGS -> Icons.Rounded.Settings
}
