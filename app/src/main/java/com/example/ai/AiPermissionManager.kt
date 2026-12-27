package com.example.ai

import com.example.model.AiCommandType
import com.example.model.AiEditHistoryEntry
import com.example.model.AiEditProposal
import com.example.model.AiPermissionMode
import com.example.model.AiProjectCommand
import com.example.model.AutonomousLimits

sealed interface PermissionDecision {
    data object BlockedSuggestionOnly : PermissionDecision
    data class RequiresApproval(val proposal: AiEditProposal) : PermissionDecision
    data class AuthorizedForAutoExecute(val filteredCommands: List<AiProjectCommand>, val skippedCount: Int) : PermissionDecision
}

class AiPermissionManager {

    fun evaluateProposal(
        proposal: AiEditProposal,
        mode: AiPermissionMode,
        limits: AutonomousLimits,
    ): PermissionDecision {
        return when (mode) {
            AiPermissionMode.SUGGESTION -> PermissionDecision.BlockedSuggestionOnly
            AiPermissionMode.APPROVAL -> PermissionDecision.RequiresApproval(proposal)
            AiPermissionMode.AUTONOMOUS -> {
                var addedTracksCount = 0
                val allowed = mutableListOf<AiProjectCommand>()
                var skipped = 0

                for (cmd in proposal.commands) {
                    if (cmd.category !in limits.allowedCategories) {
                        skipped++
                        continue
                    }
                    if (cmd.type == AiCommandType.ADD_TRACK || cmd.type == AiCommandType.DUPLICATE_TRACK) {
                        if (addedTracksCount >= limits.maxTracksPerAction) {
                            skipped++
                            continue
                        }
                        addedTracksCount++
                    }
                    val sanitizedCmd = if (cmd.volume != null) {
                        cmd.copy(volume = cmd.volume.coerceAtMost(limits.maxVolumeBoost))
                    } else {
                        cmd
                    }
                    allowed.add(sanitizedCmd)
                }

                if (allowed.isEmpty()) {
                    PermissionDecision.RequiresApproval(proposal)
                } else {
                    PermissionDecision.AuthorizedForAutoExecute(allowed, skipped)
                }
            }
        }
    }

    fun createHistoryEntry(
        proposalTitle: String,
        commands: List<AiProjectCommand>,
        checkpointId: String,
        modeUsed: AiPermissionMode,
    ): AiEditHistoryEntry {
        return AiEditHistoryEntry(
            id = "hist_${System.currentTimeMillis()}",
            timestampMs = System.currentTimeMillis(),
            title = proposalTitle,
            summary = commands.joinToString(" • ") { it.summary.ifBlank { it.type.name } },
            checkpointId = checkpointId,
            modeUsed = modeUsed,
            rolledBack = false,
        )
    }
}
