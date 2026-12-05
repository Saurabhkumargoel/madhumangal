package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LanSheetBrush = Brush.verticalGradient(listOf(Color(0xFF0F141C), Color(0xFF07090E)))
private val SlateBorder = Color(0xFF222F3E)
private val CardFill = Color(0xFF111822)

internal enum class PendingJobUiStatus(val label: String, val colorHex: Long) {
    QUEUED("QUEUED", 0xFFF59E0B),
    RUNNING("RUNNING", 0xFF38BDF8),
    COMPLETED("COMPLETED", 0xFF10B981),
    FAILED("FAILED", 0xFFEF4444)
}

internal fun mapPendingJobUiStatus(rawStatus: String): PendingJobUiStatus =
    when (rawStatus.trim().uppercase(Locale.ROOT)) {
        PendingLlmJob.STATUS_IN_PROGRESS, "RUNNING" -> PendingJobUiStatus.RUNNING
        PendingLlmJob.STATUS_COMPLETED -> PendingJobUiStatus.COMPLETED
        PendingLlmJob.STATUS_FAILED -> PendingJobUiStatus.FAILED
        else -> PendingJobUiStatus.QUEUED
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingLanJobsSheet(
    jobs: List<PendingLlmJob>,
    isFlushing: Boolean,
    onFlushNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0F141C),
        contentColor = TextPrimary
    ) {
        PendingLanJobsSheetContent(
            jobs = jobs,
            isFlushing = isFlushing,
            onFlushNow = onFlushNow,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun PendingLanJobsSheetContent(
    jobs: List<PendingLlmJob>,
    isFlushing: Boolean,
    onFlushNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val queuedCount = jobs.count {
        val status = mapPendingJobUiStatus(it.status)
        status == PendingJobUiStatus.QUEUED || status == PendingJobUiStatus.RUNNING
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LanSheetBrush)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("LAN & Batch Outbox", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("$queuedCount pending • ${jobs.size} total Room jobs", color = TextSecondary, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Done", color = TextPrimary, fontSize = 12.sp)
            }
        }

        Button(
            onClick = onFlushNow,
            enabled = !isFlushing,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
        ) {
            Icon(Icons.Default.Sync, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isFlushing) "Flushing..." else "Flush Now",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (jobs.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                Text("No queued or recent LAN jobs.", color = TextMuted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(jobs, key = { it.id }) { job ->
                    PendingLanJobCard(job = job)
                }
            }
        }
    }
}

@Composable
private fun PendingLanJobCard(job: PendingLlmJob) {
    val uiStatus = mapPendingJobUiStatus(job.status)
    val statusColor = Color(uiStatus.colorHex)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CardFill,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(job.jobType, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = uiStatus.label,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "Route: ${job.preferredRoute} • Retries: ${job.retryCount} • ${formatJobTimestamp(job.updatedAtMs)}",
                color = TextSecondary,
                fontSize = 11.sp
            )
            if (!job.lastError.isNullOrBlank()) {
                Text(job.lastError.orEmpty(), color = Color(0xFFFCA5A5), fontSize = 11.sp, maxLines = 2)
            }
        }
    }
}

private fun formatJobTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Unknown"
    return SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
}
