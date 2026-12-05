package com.madhumangal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.util.AppStrings

@Composable
fun DashboardFilterBar(
    isHindi: Boolean,
    selectedStatus: TaskStatusFilter,
    onSelectStatus: (TaskStatusFilter) -> Unit,
    selectedHorizon: DueHorizonFilter,
    onSelectHorizon: (DueHorizonFilter) -> Unit,
    selectedSort: TaskSortOption,
    onSelectSort: (TaskSortOption) -> Unit,
    isSortMenuOpen: Boolean,
    onSortMenuOpenChange: (Boolean) -> Unit,
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenImportJson: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TaskStatusFilter.values().forEach { status ->
                    val statusLabel = if (isHindi) {
                        when (status) {
                            TaskStatusFilter.ALL -> "सभी"
                            TaskStatusFilter.PENDING -> "लंबित"
                            TaskStatusFilter.COMPLETED -> "पूर्ण"
                        }
                    } else status.label
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { onSelectStatus(status) },
                        label = { Text(statusLabel, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = DarkBackground,
                            containerColor = SurfaceDark,
                            labelColor = TextMuted
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(28.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                HintIconButton(
                    onClick = onToggleSearch,
                    hint = if (isHindi) "खोजें" else "Search Tasks",
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = if (isSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Search",
                        tint = if (isSearchExpanded || searchQuery.isNotBlank()) PrimaryBlue else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }

                HintIconButton(
                    onClick = onOpenImportJson,
                    hint = if (isHindi) "कार्य आयात करें (JSON)" else "Import Tasks (JSON)",
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Default.FileUpload,
                        contentDescription = "Import Tasks (JSON)",
                        tint = AccentPurple,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box {
                    HintIconButton(
                        onClick = { onSortMenuOpenChange(true) },
                        hint = if (isHindi) "कार्यों को छांटें" else "Sort Tasks",
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.FilterList,
                            contentDescription = "Sort",
                            tint = PrimaryBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = isSortMenuOpen,
                        onDismissRequest = { onSortMenuOpenChange(false) },
                        modifier = Modifier.background(SurfaceDark)
                    ) {
                        TaskSortOption.values().forEach { option ->
                            val sortLabel = if (isHindi) {
                                when (option) {
                                    TaskSortOption.CUSTOM -> "कस्टम क्रम (खींचें)"
                                    TaskSortOption.PRIORITY_DESC -> "प्राथमिकता (उच्च → निम्न)"
                                    TaskSortOption.DATE_DESC -> "नवीनतम पहले"
                                    TaskSortOption.DATE_ASC -> "पुरातन पहले"
                                    TaskSortOption.TITLE_ASC -> "शीर्षक (अ → ज्ञ)"
                                    TaskSortOption.STATUS -> "लंबित पहले"
                                }
                            } else option.label
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = sortLabel,
                                        fontWeight = if (selectedSort == option) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selectedSort == option) PrimaryBlue else TextPrimary,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    onSelectSort(option)
                                    onSortMenuOpenChange(false)
                                }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DueHorizonFilter.values().forEach { horizon ->
                val horizonLabel = if (isHindi) {
                    when (horizon) {
                        DueHorizonFilter.ALL -> "सभी समय"
                        DueHorizonFilter.TODAY -> "आज"
                        DueHorizonFilter.UPCOMING -> "आगामी"
                        DueHorizonFilter.NO_DUE -> "बिना तारीख"
                    }
                } else horizon.label
                val isSelected = selectedHorizon == horizon
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isSelected) AccentPurple.copy(alpha = 0.25f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) AccentPurple else CardBorder.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.clickable { onSelectHorizon(horizon) }
                ) {
                    Text(
                        text = horizonLabel,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) AccentPurple else TextMuted,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }

    AnimatedVisibility(
        visible = isSearchExpanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    AppStrings.get("search_tasks_hint", isHindi),
                    color = TextMuted,
                    fontSize = 12.sp
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .height(46.dp),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryBlue,
                unfocusedBorderColor = CardBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark
            ),
            singleLine = true
        )
    }
}
