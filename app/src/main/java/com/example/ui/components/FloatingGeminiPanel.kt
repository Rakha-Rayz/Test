package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.daw.AiPanelState
import com.example.daw.AiUiState
import com.example.daw.StudioUiState
import com.example.daw.StudioViewModel
import com.example.ui.screens.AiProposalCard
import com.example.ui.theme.GlassBadge
import com.example.ui.theme.GlassCard
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun FloatingGeminiPanel(
    viewModel: StudioViewModel,
    studioState: StudioUiState,
    aiState: AiPanelState,
    onOpenFullProducer: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var quickInput by remember { mutableStateOf("") }
    val latestAiMsg = remember(aiState.messages) { aiState.messages.lastOrNull { !it.isUser } }

    GlassCard(
        elevated = true,
        accentBorder = true,
        modifier = modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .testTag("floating_gemini_panel"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MintPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Gemini Producer", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.width(8.dp))
                    GlassBadge(text = studioState.settings.aiPermissionMode.label)
                }
                Row {
                    TextButton(onClick = onOpenFullProducer) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open full AI producer", tint = MintPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Full View", color = MintPrimary)
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close assistant panel", tint = TextSecondary)
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("Analyze my music", "Improve the mixing", "Tambahkan viola", "Master this track")) { chip ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.sendAiPrompt(chip) },
                        label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            if (aiState.uiState is AiUiState.Thinking || aiState.uiState is AiUiState.Streaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MintPrimary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = (aiState.uiState as? AiUiState.Streaming)?.statusText ?: "Analyzing project...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MintPrimary,
                    )
                }
            } else if (latestAiMsg != null) {
                Text(
                    text = latestAiMsg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 4,
                )
                latestAiMsg.proposal?.let { prop ->
                    AiProposalCard(
                        proposal = prop,
                        isPreviewing = aiState.previewingProposalId == prop.id,
                        onPreview = { viewModel.previewProposal(prop) },
                        onApprove = { viewModel.approveProposal(latestAiMsg.id, prop) },
                        onReject = { viewModel.rejectProposal(latestAiMsg.id, prop) },
                        onModify = { quickInput = "Modify \"${prop.title}\": " },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = { viewModel.attachProjectMixToAi() }) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = "Attach mix WAV", tint = MintPrimary)
                }
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it },
                    placeholder = { Text("Quick studio instruction...") },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val q = quickInput
                        quickInput = ""
                        viewModel.sendAiPrompt(q)
                    },
                    enabled = quickInput.isNotBlank(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = ObsidianBackground),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                }
            }
        }
    }
}
