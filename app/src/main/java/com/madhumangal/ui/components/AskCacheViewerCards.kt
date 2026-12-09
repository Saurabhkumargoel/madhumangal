package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.database.askcache.AskCacheStats
import com.madhumangal.core.database.askcache.AskSimilarityTestResult
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.util.Locale

@Composable
internal fun AskCacheStatsCard(stats: AskCacheStats) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111822),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Cache Summary", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(
                text = "Total: ${stats.totalCount} • Approved: ${stats.approvedCount} • Pending: ${stats.pendingCount} • Rejected: ${stats.rejectedCount}",
                fontSize = 11.sp,
                color = TextSecondary
            )
            Text(
                text = "Hits: ${stats.totalHits} • Unhelpful: ${stats.unhelpfulCount}",
                fontSize = 11.sp,
                color = TextMuted
            )
        }
    }
}

@Composable
internal fun AskCacheSimilarityTesterCard(
    testResult: AskSimilarityTestResult?,
    onRunTest: (String) -> Unit
) {
    var probeQuery by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111822),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Live Similarity Tester (Read-Only)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = probeQuery,
                    onValueChange = { probeQuery = it },
                    placeholder = { Text("Enter test query...", fontSize = 11.sp, color = TextMuted) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                Button(
                    onClick = { onRunTest(probeQuery) },
                    enabled = probeQuery.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Test", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            if (testResult != null) {
                Text("Canonical: ${testResult.canonicalQuery}", fontSize = 10.sp, color = TextSecondary)
                Text("Vec: ${testResult.queryVectorPreview}", fontSize = 10.sp, color = TextMuted)
                if (testResult.candidates.isEmpty()) {
                    Text("No matching embedding candidates.", fontSize = 10.sp, color = TextMuted)
                } else {
                    testResult.candidates.forEach { c ->
                        val simText = String.format(Locale.US, "%.3f", c.similarity)
                        val hmacLabel = if (c.hmacValid) "HMAC✓" else "TAMPER!"
                        Text(
                            text = "[$simText | $hmacLabel] ${c.entity.canonicalQuery} → ${c.vectorPreview}",
                            fontSize = 10.sp,
                            color = if (c.hmacValid) TextPrimary else Color(0xFFEF4444),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AskCacheEntryCard(
    entry: AskCacheEntity,
    onApprove: (Long) -> Unit,
    onEdit: (AskCacheEntity) -> Unit,
    onDelete: (Long) -> Unit
) {
    val statusColor = when (entry.approvalState) {
        AskCacheEntity.APPROVAL_APPROVED -> Color(0xFF10B981)
        AskCacheEntity.APPROVAL_PENDING_CONFIRMATION -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.canonicalQuery,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = entry.approvalState,
                        fontSize = 9.sp,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = entry.sanitizedResponse,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Hits: ${entry.hitCount} • 👍 ${entry.helpfulUpCount} / 👎 ${entry.helpfulDownCount} • ${entry.embeddingModelId} (${entry.embeddingDim}d) • ${entry.trustLevel}",
                fontSize = 10.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entry.approvalState != AskCacheEntity.APPROVAL_APPROVED) {
                    OutlinedButton(
                        onClick = { onApprove(entry.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Approve", fontSize = 10.sp, color = Color(0xFF10B981))
                    }
                }
                OutlinedButton(
                    onClick = { onEdit(entry) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Edit", fontSize = 10.sp, color = PrimaryBlue)
                }
                OutlinedButton(
                    onClick = { onDelete(entry.id) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Delete", fontSize = 10.sp, color = Color(0xFFEF4444))
                }
            }
        }
    }
}
