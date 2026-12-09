package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.AskCacheUiState
import com.madhumangal.data.ChatMessage
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

enum class HelpfulPillMode {
    HIDDEN,
    ASK_HELPFUL,
    VOTED_UP,
    VOTED_DOWN_ACTIONS,
    RESOLVED_REMOVED,
    PENDING_CONFIRM
}

fun resolveAskCachePillMode(message: ChatMessage): HelpfulPillMode {
    if (message.isUser || message.cacheEntryId == null) return HelpfulPillMode.HIDDEN
    return when (message.cacheUiState) {
        AskCacheUiState.CACHE_HIT -> when {
            message.helpfulVote > 0 -> HelpfulPillMode.VOTED_UP
            message.helpfulVote < 0 && message.cacheActionResolved -> HelpfulPillMode.RESOLVED_REMOVED
            message.helpfulVote < 0 -> HelpfulPillMode.VOTED_DOWN_ACTIONS
            else -> HelpfulPillMode.ASK_HELPFUL
        }
        AskCacheUiState.CACHE_MISS_PENDING_CONFIRM -> {
            if (message.cacheActionResolved) HelpfulPillMode.HIDDEN else HelpfulPillMode.PENDING_CONFIRM
        }
        AskCacheUiState.NONE, AskCacheUiState.CACHE_MISS_AUTO_ADDED -> HelpfulPillMode.HIDDEN
    }
}

@Composable
fun AskCacheFeedbackBar(
    message: ChatMessage,
    onVoteHelpful: (messageId: String, entryId: Long, isHelpful: Boolean) -> Unit,
    onRegenerate: (sourceQuery: String) -> Unit,
    onRemoveCached: (messageId: String, entryId: Long) -> Unit,
    onConfirmPending: (messageId: String, entryId: Long, alwaysAutoAdd: Boolean) -> Unit,
    onDismissPending: (messageId: String, entryId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val entryId = message.cacheEntryId ?: return
    val mode = resolveAskCachePillMode(message)
    if (mode == HelpfulPillMode.HIDDEN) return

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        when (mode) {
            HelpfulPillMode.ASK_HELPFUL -> {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Helpful?", fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                        Icon(
                            imageVector = Icons.Default.ThumbUp,
                            contentDescription = "Helpful Yes",
                            tint = Color(0xFF10B981),
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { onVoteHelpful(message.id, entryId, true) }
                        )
                        Icon(
                            imageVector = Icons.Default.ThumbDown,
                            contentDescription = "Helpful No",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { onVoteHelpful(message.id, entryId, false) }
                        )
                    }
                }
            }
            HelpfulPillMode.VOTED_UP -> {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Helpful ✓",
                        fontSize = 10.sp,
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            HelpfulPillMode.VOTED_DOWN_ACTIONS -> {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val query = message.sourceQuery.orEmpty()
                        if (query.isNotBlank()) {
                            Text(
                                text = "Regenerate",
                                fontSize = 11.sp,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { onRegenerate(query) }
                            )
                            Text("•", fontSize = 10.sp, color = TextMuted)
                        }
                        Text(
                            text = "Remove",
                            fontSize = 11.sp,
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onRemoveCached(message.id, entryId) }
                        )
                    }
                }
            }
            HelpfulPillMode.RESOLVED_REMOVED -> {
                Text(
                    text = "Removed from cache",
                    fontSize = 10.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            HelpfulPillMode.PENDING_CONFIRM -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Cache?", fontSize = 11.sp, color = TextMuted)
                        Text(
                            text = "Confirm",
                            fontSize = 11.sp,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onConfirmPending(message.id, entryId, false) }
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "Always Auto-Add",
                            fontSize = 11.sp,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onConfirmPending(message.id, entryId, true) }
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "Dismiss",
                            fontSize = 11.sp,
                            color = TextPrimary.copy(alpha = 0.7f),
                            modifier = Modifier.clickable { onDismissPending(message.id, entryId) }
                        )
                    }
                }
            }
            HelpfulPillMode.HIDDEN -> Unit
        }
    }
}
