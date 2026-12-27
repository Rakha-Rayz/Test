package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.daw.AiPanelState
import com.example.daw.AiUiState
import com.example.daw.StudioUiState
import com.example.daw.StudioViewModel
import com.example.model.AiAudioAnalysis
import com.example.model.AiChatMessage
import com.example.model.AiEditProposal
import com.example.model.AiPermissionMode
import com.example.model.ProposalStatus
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintDeepContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.MintSecondary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

private val quickProducerPrompts = listOf(
    "Analyze my music",
    "Improve the mixing",
    "Tambahkan viola cinematic",
    "Create a melody",
    "Fix the rhythm",
    "Make it sound warmer",
    "Master this track",
    "Suggest better instruments",
)

@Composable
fun AiProducerScreen(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    aiState: AiPanelState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var promptText by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                promptText = spoken
            }
        }
    }

    val speechSupported = remember(context) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.resolveActivity(context.packageManager) != null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Producer Hero & Mode Selector
        GlassCard(elevated = true, accentBorder = true, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        val orbPainter = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.img_producer_orb)
                        } else null
                        AsyncImage(
                            model = R.drawable.img_producer_orb,
                            contentDescription = "Gemini Music Producer",
                            placeholder = orbPainter,
                            error = orbPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Gemini Music Producer", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                "${studioState.activeProject.title} • ${studioState.activeProject.bpm} BPM • ${studioState.activeProject.tracks.size} Tracks",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintPrimary,
                            )
                        }
                    }

                    IconButton(onClick = { showHistory = !showHistory }) {
                        Icon(
                            imageVector = if (showHistory) Icons.Rounded.AutoAwesome else Icons.Rounded.History,
                            contentDescription = "Toggle AI edit history",
                            tint = MintPrimary,
                        )
                    }
                }

                // AI Permission Mode pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AiPermissionMode.entries.forEach { mode ->
                        val selected = studioState.settings.aiPermissionMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setAiPermissionMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("ai_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = studioState.settings.aiPermissionMode.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (showHistory) {
            // AI Edit History & Checkpoints Rollback View
            StudioSectionHeader(
                title = "AI Edit History (${aiState.editHistory.size})",
                subtitle = "Every edit saves a pre-change checkpoint for instant rollback",
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (aiState.editHistory.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No AI edits applied yet.", color = TextSecondary)
                        }
                    }
                } else {
                    items(aiState.editHistory, key = { it.id }) { entry ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(entry.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    Text("Mode: ${entry.modeUsed.label}", style = MaterialTheme.typography.labelSmall, color = MintSecondary)
                                }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { viewModel.rollbackAiEdit(entry.id) },
                                    enabled = !entry.rolledBack,
                                    shape = CircleShape,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (entry.rolledBack) "Reverted" else "Rollback")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Quick Bilingual Prompts
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickProducerPrompts) { qp ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.sendAiPrompt(qp) },
                        label = { Text(qp) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Conversation Feed
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(aiState.messages, key = { it.id }) { msg ->
                    AiMessageCard(
                        msg = msg,
                        isPreviewing = msg.proposal?.id == aiState.previewingProposalId,
                        onPreview = { msg.proposal?.let { viewModel.previewProposal(it) } },
                        onApprove = { msg.proposal?.let { viewModel.approveProposal(msg.id, it) } },
                        onReject = { msg.proposal?.let { viewModel.rejectProposal(msg.id, it) } },
                        onModify = { prop ->
                            promptText = "Modify proposal \"${prop.title}\": "
                        },
                    )
                }

                when (val status = aiState.uiState) {
                    AiUiState.Thinking -> item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MintPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Gemini Music Producer is analyzing your arrangement...", color = MintPrimary)
                        }
                    }
                    is AiUiState.Streaming -> item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MintPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(status.statusText, color = MintPrimary)
                        }
                    }
                    is AiUiState.Error -> item {
                        Surface(
                            color = ErrorCoral.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(status.message, color = ErrorCoral, modifier = Modifier.padding(12.dp))
                        }
                    }
                    AiUiState.Idle -> Unit
                }
            }
        }

        // Attached Audio Chip + Prompt Composer
        Spacer(Modifier.height(8.dp))
        if (!aiState.attachedAudioLabel.isNullOrBlank()) {
            Surface(
                color = MintDeepContainer,
                border = BorderStroke(1.dp, MintPrimary.copy(alpha = 0.4f)),
                shape = CircleShape,
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(aiState.attachedAudioLabel, style = MaterialTheme.typography.labelMedium, color = MintPrimary)
                    IconButton(onClick = { viewModel.clearAiAttachment() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove audio attachment", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = { viewModel.attachProjectMixToAi() },
                modifier = Modifier.testTag("ai_attach_mix_button"),
            ) {
                Icon(Icons.Rounded.AttachFile, contentDescription = "Attach project WAV mix", tint = MintPrimary)
            }
            if (speechSupported) {
                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your music production request")
                        }
                        voiceLauncher.launch(intent)
                    },
                    modifier = Modifier.testTag("ai_voice_prompt_button"),
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice command", tint = MintPrimary)
                }
            }
            OutlinedTextField(
                value = promptText,
                onValueChange = { promptText = it },
                placeholder = { Text("Ask Gemini Producer (EN / ID)...") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input"),
            )
            Button(
                onClick = {
                    val q = promptText
                    promptText = ""
                    viewModel.sendAiPrompt(q)
                },
                enabled = promptText.isNotBlank() && aiState.uiState !is AiUiState.Thinking,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_send_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to Gemini")
            }
        }
    }
}

@Composable
fun AiMessageCard(
    msg: AiChatMessage,
    isPreviewing: Boolean,
    onPreview: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onModify: (AiEditProposal) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
    ) {
        GlassCard(
            elevated = !msg.isUser,
            accentBorder = msg.isUser,
            modifier = Modifier.fillMaxWidth(if (msg.isUser) 0.88f else 0.98f),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!msg.attachedAudioLabel.isNullOrBlank()) {
                    GlassBadge(text = "Audio: ${msg.attachedAudioLabel}", accent = WarningAmber)
                }
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                msg.analysis?.let { analysis ->
                    AiAnalysisBreakdown(analysis)
                }
                msg.proposal?.let { proposal ->
                    AiProposalCard(
                        proposal = proposal,
                        isPreviewing = isPreviewing,
                        onPreview = onPreview,
                        onApprove = onApprove,
                        onReject = onReject,
                        onModify = { onModify(proposal) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AiAnalysisBreakdown(analysis: AiAudioAnalysis) {
    Surface(
        color = ObsidianBackground.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, GlassBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassBadge(text = "AUDIO & MIX ANALYSIS")
            Text("Key: ${analysis.estimatedKey} • Tempo: ${analysis.tempoAndGroove}", style = MaterialTheme.typography.labelLarge, color = MintPrimary)
            Text("Mix Balance: ${analysis.mixBalance}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text("Frequency Notes: ${analysis.frequencyConflicts}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text("Mood & Structure: ${analysis.arrangementAndMood}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            analysis.topRecommendations.forEach { rec ->
                Text("• $rec", style = MaterialTheme.typography.labelMedium, color = MintPrimary)
            }
        }
    }
}

@Composable
fun AiProposalCard(
    proposal: AiEditProposal,
    isPreviewing: Boolean,
    onPreview: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onModify: () -> Unit,
) {
    val badgeColor = when (proposal.status) {
        ProposalStatus.PENDING -> WarningAmber
        ProposalStatus.APPROVED, ProposalStatus.AUTO_APPLIED -> MintPrimary
        ProposalStatus.REJECTED -> ErrorCoral
    }
    Surface(
        color = ObsidianSecondary.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(proposal.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                GlassBadge(text = proposal.status.name.replace("_", " "), accent = badgeColor)
            }
            if (proposal.targetDescription.isNotBlank()) {
                Text("Target: ${proposal.targetDescription}", style = MaterialTheme.typography.labelMedium, color = MintSecondary)
            }
            if (proposal.expectedResult.isNotBlank()) {
                Text("Expected Result: ${proposal.expectedResult}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            proposal.commands.forEach { cmd ->
                Text("→ ${cmd.summary.ifBlank { cmd.type.name }}", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
            }

            if (proposal.status == ProposalStatus.PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onPreview,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("proposal_preview_button"),
                    ) {
                        Icon(if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPreviewing) "Stop" else "Preview")
                    }
                    OutlinedButton(
                        onClick = onModify,
                        shape = CircleShape,
                        modifier = Modifier.height(48.dp).testTag("proposal_modify_button"),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Modify proposal", modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = onReject,
                        modifier = Modifier.testTag("proposal_reject_button"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Reject proposal", tint = ErrorCoral)
                    }
                    Button(
                        onClick = onApprove,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("proposal_approve_button"),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Approve", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
