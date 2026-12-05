package com.madhumangal.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.util.AppStrings

@Composable
fun AddCategoryDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onCreateCategory: (String) -> Unit
) {
    var newCatName by remember { mutableStateOf("") }
    val textFieldColors = dashboardTextFieldColors(placeholderAlpha = 1f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AppStrings.get("create_category", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Column {
                Text(
                    if (isHindi) "नया श्रेणी नाम दर्ज करें (उदा. फिटनेस, किराना, वित्त):" else "Enter a new category name (e.g. Fitness, Groceries, Finance):",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isHindi) "श्रेणी का नाम" else "Category Name",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue
                )
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    placeholder = {
                        Text(
                            text = if (isHindi) "उदा. फिटनेस, किराना, वित्त..." else "e.g. Fitness, Groceries, Finance...",
                            color = TextMuted.copy(alpha = 0.45f),
                            fontStyle = FontStyle.Italic
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = textFieldColors
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newCatName.isNotBlank()) {
                        onCreateCategory(newCatName)
                        onDismiss()
                    }
                }
            ) {
                Text(AppStrings.get("create", isHindi))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel", isHindi), color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun MoveTaskCategoryDialog(
    target: NoteTask,
    allCategories: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onMoveToCategory: (Long, String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isHindi) "📦 कार्य स्थानांतरित करें: \"${target.title.take(25)}\"" else "📦 Move \"${target.title.take(25)}\"",
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column {
                Text(if (isHindi) "लक्षित श्रेणी चुनें:" else "Select target category:", fontSize = 12.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(allCategories) { cat ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (target.categoryGroup == cat) PrimaryBlue.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onMoveToCategory(target.id, cat)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = cat, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel", isHindi), color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun AddGroupDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onAddGroup: (String) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AppStrings.get("add_group", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Column {
                Text(
                    text = if (isHindi) "समूह / श्रेणी का नाम" else "Group / Category Name",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue
                )
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    placeholder = {
                        Text(
                            text = if (isHindi) "उदा. नई श्रेणी..." else "e.g. New Category...",
                            color = TextMuted.copy(alpha = 0.45f),
                            fontStyle = FontStyle.Italic
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (groupName.isNotBlank()) {
                        onAddGroup(groupName.trim())
                        onDismiss()
                    }
                }
            ) {
                Text(AppStrings.get("create", isHindi))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel", isHindi), color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}
