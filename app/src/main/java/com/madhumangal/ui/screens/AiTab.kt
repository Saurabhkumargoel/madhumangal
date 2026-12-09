package com.madhumangal.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import com.madhumangal.MadhumangalApplication
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.TtsVoiceHelper
import com.madhumangal.util.AppStrings
import java.util.Locale

@Composable
fun AiTab(
    viewModel: MainViewModel,
    tasks: List<NoteTask>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val chatMessages by viewModel.chatMessages.collectAsState()
    val isThinking by viewModel.isAiThinking.collectAsState()
    val userPreferences by viewModel.userPreferences.collectAsState()
    val isHindi = userPreferences.appLanguage == "hi"
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }

    var inputQuery by remember { mutableStateOf("") }
    val voiceAssistantManager = remember(context) {
        (context.applicationContext as MadhumangalApplication).voiceAssistantManager
    }
    var isVoiceOutputEnabled by remember { mutableStateOf(true) }
    val isSpeaking by voiceAssistantManager.isBotSpeaking.collectAsState()
    val isPaused by voiceAssistantManager.isPaused.collectAsState()
    var ttsSpeed by remember { mutableFloatStateOf(userPreferences.ttsSpeed) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSpeedPresets by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun startSpeech(text: String) {
        if (!isVoiceOutputEnabled) return
        voiceAssistantManager.speakSentences(text, ttsSpeed)
    }

    fun stopSpeaking() { voiceAssistantManager.stopSpeech() }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { spoken ->
                viewModel.askAiAssistant(spoken) { startSpeech(it.text) }
            }
        }
    }

    LaunchedEffect(chatMessages.size, isThinking) {
        if (chatMessages.isNotEmpty()) listState.animateScrollToItem(chatMessages.size - 1)
    }

    val suggestionQuestions = remember(tasks, isHindi) { buildAiSuggestionQuestions(tasks, isHindi) }

    Box(modifier = modifier.fillMaxSize().background(DarkBackground)) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp).imePadding()) {
            AiTabTopHeader(userPreferences.aiLanguage, ttsSpeed, isHindi) { code, full ->
                viewModel.updateAiLanguage(code)
                Toast.makeText(context, "AI Language: $full", Toast.LENGTH_SHORT).show()
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isHindi) "सुझाए गए प्रश्न (त्वरित चयन):" else "Suggested Queries (Quick Tap):",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestionQuestions.forEach { question ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.askAiAssistant(question) { startSpeech(it.text) }; inputQuery = "" },
                        label = { Text(question, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = SurfaceDark, labelColor = TextPrimary),
                        border = FilterChipDefaults.filterChipBorder(borderColor = CardBorder, enabled = true, selected = false)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(chatMessages) { message ->
                    AiMessageItem(
                        message = message,
                        isHindi = isHindi,
                        botName = botName,
                        onCopy = { text ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("$botName AI Response", text))
                            Toast.makeText(context, if (isHindi) "कॉपी किया गया" else "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        onSpeak = { startSpeech(it) },
                        onSaveAsGroup = { groupName, items ->
                            viewModel.saveAiResponseAsGroup(groupName, items) { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                        },
                        onVoteHelpful = viewModel::voteCacheHelpful,
                        onRegenerate = { q -> viewModel.askAiAssistant(q, bypassCache = true) { startSpeech(it.text) } },
                        onRemoveCached = viewModel::removeCacheEntryFromMessage,
                        onConfirmPending = viewModel::confirmPendingCacheEntry,
                        onDismissPending = viewModel::dismissPendingCacheEntry
                    )
                }
                if (isThinking) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isHindi) "$botName एआई आपकी सूची की जांच कर रहा है..." else "$botName AI is searching your lists...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = PrimaryBlue,
                    modifier = Modifier.size(46.dp).clip(CircleShape),
                    onClick = {
                        runCatching {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (userPreferences.aiLanguage == "hi") "hi-IN" else "en-US")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, AppStrings.get("search_tasks_hint", isHindi))
                            }
                            speechLauncher.launch(intent)
                        }.onFailure { Toast.makeText(context, "Speech recognition unavailable", Toast.LENGTH_SHORT).show() }
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Mic, contentDescription = "Voice Query", tint = DarkBackground, modifier = Modifier.size(24.dp)) }
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = inputQuery,
                    onValueChange = { inputQuery = it },
                    placeholder = { Text(if (isHindi) "प्रश्न पूछें (उदा. क्या सामान लाना है?)..." else "Ask a question about your tasks...", fontSize = 13.sp, color = TextMuted) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = CardBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, focusedContainerColor = SurfaceDark, unfocusedContainerColor = SurfaceDark),
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (inputQuery.isNotBlank()) {
                            val q = inputQuery.trim(); inputQuery = ""
                            viewModel.askAiAssistant(q) { startSpeech(it.text) }
                        }
                    },
                    enabled = inputQuery.isNotBlank() && !isThinking,
                    modifier = Modifier.size(44.dp).background(if (inputQuery.isNotBlank()) AccentPurple else Color.Transparent, CircleShape)
                ) { Icon(Icons.Default.Send, contentDescription = "Send", tint = if (inputQuery.isNotBlank()) Color.White else TextMuted, modifier = Modifier.size(20.dp)) }
            }
        }

        if (showSettingsSheet) {
            Box(
                modifier = Modifier.fillMaxSize().zIndex(24f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    showSettingsSheet = false; showSpeedPresets = false
                }
            )
        }

        AiTtsFloatingControls(
            showSettingsSheet = showSettingsSheet,
            showSpeedPresets = showSpeedPresets,
            ttsSpeed = ttsSpeed,
            isSpeaking = isSpeaking,
            isPaused = isPaused,
            onToggleMenu = { showSettingsSheet = !showSettingsSheet; if (!showSettingsSheet) showSpeedPresets = false },
            onToggleSpeedPresets = { showSpeedPresets = !showSpeedPresets },
            onSelectSpeed = { spd ->
                ttsSpeed = spd
                viewModel.updateTtsSpeed(spd)
                showSpeedPresets = false
            },
            onPlayPause = {
                if (isSpeaking && !isPaused) voiceAssistantManager.pauseSpeech()
                else if (isPaused) voiceAssistantManager.resumeSpeech()
                else startSpeech(chatMessages.findLast { !it.isUser }?.text ?: "No AI responses to play.")
            },
            onStop = { stopSpeaking() },
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}
