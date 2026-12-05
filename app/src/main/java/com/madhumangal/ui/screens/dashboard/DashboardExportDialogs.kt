package com.madhumangal.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.util.AppStrings
import org.json.JSONArray
import org.json.JSONObject

fun buildSelectedTasksExportPayload(
    format: String,
    selectedList: List<NoteTask>
): String {
    if (selectedList.isEmpty()) return ""
    val selectedIds = selectedList.map { it.id }.toSet()
    val topSelected = selectedList.filter { it.parentId == null || it.parentId !in selectedIds }

    return when (format) {
        "copy" -> buildString {
            topSelected.forEach { parent ->
                append(if (parent.isCompleted) "[x] " else "[ ] ").append(parent.title).append("\n")
                if (parent.description.isNotBlank()) append("    ").append(parent.description).append("\n")
                selectedList.filter { it.parentId == parent.id }.forEach { sub ->
                    append("    - ").append(if (sub.isCompleted) "[x] " else "[ ] ").append(sub.title).append("\n")
                }
            }
        }
        "md" -> buildString {
            append("# Echo Tasks Export\n\n")
            topSelected.forEach { parent ->
                append("- [").append(if (parent.isCompleted) "x" else " ").append("] **").append(parent.title).append("**")
                if (parent.categoryGroup.isNotBlank()) append(" `").append(parent.categoryGroup).append("`")
                append("\n")
                if (parent.description.isNotBlank()) append("  > ").append(parent.description).append("\n")
                selectedList.filter { it.parentId == parent.id }.forEach { sub ->
                    append("  - [").append(if (sub.isCompleted) "x" else " ").append("] ").append(sub.title).append("\n")
                }
            }
        }
        "txt" -> buildString {
            append("Echo Tasks Export\n=================\n\n")
            topSelected.forEach { parent ->
                append(if (parent.isCompleted) "[x] " else "[ ] ").append(parent.title)
                append(" (Priority: ").append(when (parent.priority) { 3 -> "High"; 1 -> "Low"; else -> "Medium" })
                append(", Category: ").append(parent.categoryGroup).append(")\n")
                if (parent.description.isNotBlank()) append("    Note: ").append(parent.description).append("\n")
                selectedList.filter { it.parentId == parent.id }.forEach { sub ->
                    append("    - ").append(if (sub.isCompleted) "[x] " else "[ ] ").append(sub.title).append("\n")
                }
            }
        }
        "json" -> {
            val arr = JSONArray()
            topSelected.forEach { parent ->
                val obj = JSONObject().apply {
                    put("id", parent.id)
                    put("title", parent.title)
                    put("description", parent.description)
                    put("category", parent.categoryGroup)
                    put("priority", parent.priority)
                    put("isCompleted", parent.isCompleted)
                    put("isLowHangingFruit", parent.isLowHangingFruit)
                    val subArr = JSONArray()
                    selectedList.filter { it.parentId == parent.id }.forEach { sub ->
                        subArr.put(JSONObject().apply {
                            put("id", sub.id)
                            put("title", sub.title)
                            put("isCompleted", sub.isCompleted)
                        })
                    }
                    if (subArr.length() > 0) put("subtasks", subArr)
                }
                arr.put(obj)
            }
            arr.toString(2)
        }
        "html" -> buildString {
            append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>Echo Tasks Export</title>")
            append("<style>body{font-family:sans-serif;background:#0F172A;color:#F8FAFC;padding:24px;}")
            append(".task{background:#1E293B;padding:12px;margin-bottom:8px;border-radius:8px;}")
            append(".done{text-decoration:line-through;color:#94A3B8;}")
            append("</style></head><body><h1>Echo Tasks Export</h1><ul>")
            topSelected.forEach { parent ->
                append("<li class='task ").append(if (parent.isCompleted) "done" else "").append("'>")
                append("<strong>").append(parent.title).append("</strong>")
                if (parent.description.isNotBlank()) append("<p>").append(parent.description).append("</p>")
                val subs = selectedList.filter { it.parentId == parent.id }
                if (subs.isNotEmpty()) {
                    append("<ul>")
                    subs.forEach { sub ->
                        append("<li class='").append(if (sub.isCompleted) "done" else "").append("'>").append(sub.title).append("</li>")
                    }
                    append("</ul>")
                }
                append("</li>")
            }
            append("</ul></body></html>")
        }
        else -> ""
    }
}

fun executeSelectedTasksExport(
    context: Context,
    format: String,
    selectedTaskIds: Set<Long>,
    tasks: List<NoteTask>,
    isHindi: Boolean
) {
    val selectedList = tasks.filter { it.id in selectedTaskIds }
    if (selectedList.isEmpty()) return
    val payload = buildSelectedTasksExportPayload(format, selectedList)

    when (format) {
        "copy" -> {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Selected Tasks", payload))
            Toast.makeText(
                context,
                if (isHindi) "${selectedList.size} कार्य कॉपी किए गए!" else "Copied ${selectedList.size} task(s)!",
                Toast.LENGTH_SHORT
            ).show()
        }
        "md", "txt", "json", "html" -> {
            val mimeType = when (format) {
                "md" -> "text/markdown"
                "json" -> "application/json"
                "html" -> "text/html"
                else -> "text/plain"
            }
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, payload)
                type = mimeType
            }
            context.startActivity(Intent.createChooser(sendIntent, "Export Tasks (.$format)"))
        }
    }
}

@Composable
fun ImportTasksJsonDialog(
    importJsonText: String,
    isHindi: Boolean,
    onImportJsonTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmImport: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "📥 कार्य आयात करें (JSON)" else "📥 Import Tasks (JSON)", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Column {
                Text(
                    text = if (isHindi) "कार्य या उप-कार्य युक्त JSON पेस्ट करें:" else "Paste JSON containing tasks and subtasks:",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = onImportJsonTextChange,
                    placeholder = { Text("[{\"title\": \"Task 1\", \"subtasks\": [\"Sub 1\"]}]", fontSize = 11.sp, color = TextMuted) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF1E293B),
                        unfocusedContainerColor = Color(0xFF0F172A),
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color(0xFFF8FAFC),
                        unfocusedTextColor = Color(0xFFF8FAFC)
                    )
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirmImport) {
                Text(if (isHindi) "आयात करें" else "Import")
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
