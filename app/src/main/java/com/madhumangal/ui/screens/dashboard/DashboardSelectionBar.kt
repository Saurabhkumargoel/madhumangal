package com.madhumangal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

@Composable
fun DashboardSelectionBar(
    visible: Boolean,
    isHindi: Boolean,
    selectedTaskIds: Set<Long>,
    tasks: List<NoteTask>,
    onExitSelection: () -> Unit,
    onBulkMove: (moveUp: Boolean, siblingList: List<NoteTask>) -> Unit,
    onRequestBulkDelete: () -> Unit,
    onExportSelected: (String) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        val bulkMoveCtx = computeBulkMoveContext(selectedTaskIds, tasks)

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, PrimaryBlue),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HintIconButton(
                            onClick = onExitSelection,
                            hint = if (isHindi) "चयन मोड बंद करें" else "Exit Selection Mode",
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Exit Selection",
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "${selectedTaskIds.size} चयनित" else "${selectedTaskIds.size} Selected",
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue,
                            fontSize = 14.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (bulkMoveCtx.areSameParent && bulkMoveCtx.siblingList.size > 1) {
                            HintIconButton(
                                onClick = {
                                    if (bulkMoveCtx.canMoveUp) {
                                        onBulkMove(true, bulkMoveCtx.siblingList)
                                    }
                                },
                                enabled = bulkMoveCtx.canMoveUp,
                                hint = if (isHindi) "चयनित कार्यों को ऊपर ले जाएं" else "Bulk Move Up",
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowUpward,
                                    contentDescription = "Bulk Move Up",
                                    tint = if (bulkMoveCtx.canMoveUp) PrimaryBlue else TextMuted.copy(alpha = 0.25f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            HintIconButton(
                                onClick = {
                                    if (bulkMoveCtx.canMoveDown) {
                                        onBulkMove(false, bulkMoveCtx.siblingList)
                                    }
                                },
                                enabled = bulkMoveCtx.canMoveDown,
                                hint = if (isHindi) "चयनित कार्यों को नीचे ले जाएं" else "Bulk Move Down",
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = "Bulk Move Down",
                                    tint = if (bulkMoveCtx.canMoveDown) PrimaryBlue else TextMuted.copy(alpha = 0.25f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        HintIconButton(
                            onClick = onRequestBulkDelete,
                            hint = if (isHindi) "चयनित कार्य हटाएं" else "Delete Selected Tasks",
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete Selected",
                                tint = ActiveRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                val exportButtons = listOf(
                    Triple("copy", if (isHindi) "कॉपी" else "Copy", PrimaryBlue),
                    Triple("md", ".md", Color(0xFF10B981)),
                    Triple("txt", ".txt", PrimaryBlue),
                    Triple("json", ".json", AccentPurple),
                    Triple("html", ".html", Color(0xFFF59E0B))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    exportButtons.forEach { (format, label, tint) ->
                        OutlinedButton(
                            onClick = { onExportSelected(format) },
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(label, fontSize = 11.sp, color = tint)
                        }
                    }
                }
            }
        }
    }
}
