package com.madhumangal.ui.components

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.database.askcache.AskCacheRepository
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskCacheViewerSheet(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allEntries by viewModel.askCacheEntries.collectAsState()
    val filteredEntries by viewModel.askCacheFilteredEntries.collectAsState()
    val searchQuery by viewModel.askCacheSearchQuery.collectAsState()
    val statusFilter by viewModel.askCacheStatusFilter.collectAsState()
    val testResult by viewModel.askSimilarityTestResult.collectAsState()
    val userPreferences by viewModel.userPreferences.collectAsState()
    val stats = remember(allEntries) { AskCacheRepository.computeStats(allEntries) }

    var editingEntry by remember { mutableStateOf<AskCacheEntity?>(null) }
    var editedResponseText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0F141C),
        contentColor = TextPrimary,
        modifier = Modifier.fillMaxHeight(0.92f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Ask Cache & Embeddings", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("HMAC-SHA256 verified • Untrusted data only", fontSize = 11.sp, color = TextMuted)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = PrimaryBlue, fontSize = 12.sp)
                }
            }

            AskCacheStatsCard(stats = stats)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Auto-Add Cache Misses", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("When off, new answers await inline confirmation.", fontSize = 10.sp, color = TextMuted)
                }
                Switch(
                    checked = userPreferences.askCacheAutoAdd,
                    onCheckedChange = viewModel::updateAskCacheAutoAdd
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        viewModel.purgeUnhelpfulCacheEntries { count ->
                            Toast.makeText(context, "Purged $count unhelpful entries", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Purge Unhelpful", fontSize = 11.sp, color = Color(0xFFF59E0B))
                }
                OutlinedButton(
                    onClick = {
                        viewModel.purgeAllCacheEntries { count ->
                            Toast.makeText(context, "Purged $count total entries", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Purge All", fontSize = 11.sp, color = Color(0xFFEF4444))
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::updateAskCacheSearch,
                placeholder = { Text("Search canonical query or response...", fontSize = 12.sp, color = TextMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryBlue,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    null to "All",
                    AskCacheEntity.APPROVAL_APPROVED to "Approved",
                    AskCacheEntity.APPROVAL_PENDING_CONFIRMATION to "Pending",
                    AskCacheEntity.APPROVAL_REJECTED to "Rejected"
                ).forEach { (stateKey, label) ->
                    FilterChip(
                        selected = statusFilter == stateKey,
                        onClick = { viewModel.updateAskCacheStatusFilter(stateKey) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }

            AskCacheSimilarityTesterCard(
                testResult = testResult,
                onRunTest = viewModel::runLiveSimilarityTest
            )

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (filteredEntries.isEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No cached Ask entries match the current filter.", fontSize = 12.sp, color = TextMuted)
                    }
                } else {
                    items(filteredEntries, key = { it.id }) { entry ->
                        AskCacheEntryCard(
                            entry = entry,
                            onApprove = viewModel::approveCacheEntry,
                            onEdit = {
                                editingEntry = it
                                editedResponseText = it.sanitizedResponse
                            },
                            onDelete = viewModel::deleteCacheEntry
                        )
                    }
                }
            }
        }
    }

    val targetEdit = editingEntry
    if (targetEdit != null) {
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            containerColor = SurfaceDark,
            title = { Text("Edit Cached Response", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editedResponseText,
                    onValueChange = { editedResponseText = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 6,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.editCacheEntryResponse(targetEdit.id, editedResponseText) { ok ->
                            Toast.makeText(context, if (ok) "Updated & re-signed" else "Invalid response", Toast.LENGTH_SHORT).show()
                        }
                        editingEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}
