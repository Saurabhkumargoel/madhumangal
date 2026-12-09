package com.madhumangal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.madhumangal.data.ChatMessage
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.components.AskCacheFeedbackBar
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.util.AppStrings
import java.util.Locale
import kotlin.math.abs

internal fun buildAiSuggestionQuestions(tasks: List<NoteTask>, isHindi: Boolean): List<String> {
    val list = mutableListOf<String>()
    val hasShopping = tasks.any { it.categoryGroup.equals("Shopping", ignoreCase = true) || it.title.startsWith("Buy", ignoreCase = true) }
    val hasUrgent = tasks.any { it.priority == NoteTask.PRIORITY_HIGH || it.categoryGroup.equals("Urgent", ignoreCase = true) }
    val hasUpcoming = tasks.any { it.dueTimeText.isNotBlank() }

    if (isHindi) {
        if (hasShopping) list.add("बाजार में क्या क्या सामान खरीदना है?")
        if (hasUrgent) list.add("मेरे सबसे जरूरी कार्य क्या हैं?")
        if (hasUpcoming) list.add("आज के लिए कौन से काम तय हैं?")
        list.add("मेरे सभी लंबित कार्यों का सारांश दिखाओ")
        list.add("आसान और तुरंत होने वाले काम कौन से हैं?")
    } else {
        if (hasShopping) list.add("What groceries do I need to buy?")
        if (hasUrgent) list.add("Show my urgent high-priority tasks")
        if (hasUpcoming) list.add("What tasks are scheduled for today?")
        list.add("Summarize all my active tasks")
        list.add("What quick wins can I do right now?")
    }
    return list
}

@Composable
internal fun AiTabTopHeader(
    aiLanguage: String,
    ttsSpeed: Float,
    isHindi: Boolean,
    onSelectAiLanguage: (String, String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = AccentPurple.copy(alpha = 0.2f), modifier = Modifier.size(36.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(AppStrings.get("tab_ai", isHindi), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = if (aiLanguage == "hi") "हिन्दी भाषा • ${String.format(Locale.US, "%.1fx", ttsSpeed)}" else "English • ${String.format(Locale.US, "%.1fx", ttsSpeed)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(Triple("auto", "Auto", "Auto (Match)"), Triple("hi", "हिन्दी", "Hindi"), Triple("en", "English", "English")).forEach { (langCode, label, fullName) ->
                    val isSelected = aiLanguage == langCode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) AccentPurple else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (isSelected) AccentPurple else CardBorder),
                        modifier = Modifier.clickable { onSelectAiLanguage(langCode, fullName) }
                    ) {
                        Text(label, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else TextPrimary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiTtsFloatingControls(
    showSettingsSheet: Boolean,
    showSpeedPresets: Boolean,
    ttsSpeed: Float,
    isSpeaking: Boolean,
    isPaused: Boolean,
    onToggleMenu: () -> Unit,
    onToggleSpeedPresets: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(bottom = 76.dp, end = 16.dp).zIndex(25f)
    ) {
        AnimatedVisibility(visible = showSettingsSheet, enter = fadeIn(tween(150)) + expandVertically(tween(150)), exit = fadeOut(tween(150)) + shrinkVertically(tween(150))) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(visible = showSpeedPresets, enter = fadeIn(tween(120)) + expandVertically(tween(120)), exit = fadeOut(tween(120)) + shrinkVertically(tween(120))) {
                    Surface(shape = RoundedCornerShape(12.dp), color = SurfaceDark, border = BorderStroke(1.dp, PrimaryBlue), shadowElevation = 8.dp) {
                        Row(modifier = Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                val isSel = abs(ttsSpeed - spd) < 0.05f
                                Surface(shape = RoundedCornerShape(6.dp), color = if (isSel) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.clickable { onSelectSpeed(spd) }) {
                                    Text("${spd}x", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) DarkBackground else TextPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(12.dp), color = SurfaceDark, border = BorderStroke(1.dp, PrimaryBlue), shadowElevation = 6.dp, modifier = Modifier.clickable { onToggleSpeedPresets() }) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = "Speed", tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(String.format(Locale.US, "%.2fx", ttsSpeed), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    }
                }
                val isCurrentlyPlaying = isSpeaking && !isPaused
                Surface(shape = CircleShape, color = if (isCurrentlyPlaying) Color(0xFFF59E0B) else PrimaryBlue, shadowElevation = 6.dp, modifier = Modifier.size(44.dp).clickable { onPlayPause() }) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(if (isCurrentlyPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isCurrentlyPlaying) "Pause" else "Play", tint = DarkBackground, modifier = Modifier.size(24.dp))
                    }
                }
                Surface(shape = CircleShape, color = ActiveRed, shadowElevation = 6.dp, modifier = Modifier.size(44.dp).clickable { onStop() }) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        Surface(shape = CircleShape, color = if (showSettingsSheet) AccentPurple else SurfaceDark, border = BorderStroke(1.dp, if (showSettingsSheet) AccentPurple else CardBorder), shadowElevation = 8.dp, modifier = Modifier.size(48.dp).clickable { onToggleMenu() }) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(if (showSettingsSheet) Icons.Default.Close else Icons.Default.Menu, contentDescription = "Menu", tint = if (showSettingsSheet) Color.White else PrimaryBlue, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun AiMessageItem(
    message: ChatMessage,
    isHindi: Boolean,
    botName: String = "Assistant",
    onCopy: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onSaveAsGroup: (String, List<String>) -> Unit,
    onVoteHelpful: (String, Long, Boolean) -> Unit = { _, _, _ -> },
    onRegenerate: (String) -> Unit = {},
    onRemoveCached: (String, Long) -> Unit = { _, _ -> },
    onConfirmPending: (String, Long, Boolean) -> Unit = { _, _, _ -> },
    onDismissPending: (String, Long) -> Unit = { _, _ -> }
) {
    val isUser = message.isUser

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Column(modifier = Modifier.fillMaxWidth(0.9f), horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
            Surface(
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (isUser) 16.dp else 4.dp, bottomEnd = if (isUser) 4.dp else 16.dp),
                color = if (isUser) PrimaryBlue else SurfaceDark,
                border = BorderStroke(1.dp, if (isUser) PrimaryBlue else CardBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SelectionContainer {
                        Text(text = message.text, style = MaterialTheme.typography.bodyMedium, color = if (isUser) DarkBackground else TextPrimary, lineHeight = 22.sp)
                    }
                    if (!isUser) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onCopy(message.text) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Text", tint = TextMuted, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onSpeak(message.text) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.VolumeUp, contentDescription = "Speak Text", tint = TextMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (message.suggestedItems.isNotEmpty()) {
                                Button(
                                    onClick = { onSaveAsGroup(message.suggestedGroup ?: if (isHindi) "बाजार खरीदारी" else "Market Shopping", message.suggestedItems) },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.PushPin, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isHindi) "पिन करें" else "Pin Group", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
            if (!isUser) {
                AskCacheFeedbackBar(
                    message = message,
                    onVoteHelpful = onVoteHelpful,
                    onRegenerate = onRegenerate,
                    onRemoveCached = onRemoveCached,
                    onConfirmPending = onConfirmPending,
                    onDismissPending = onDismissPending
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isUser) (if (isHindi) "आप" else "You") else (if (isHindi) "$botName एआई" else "$botName AI"),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
