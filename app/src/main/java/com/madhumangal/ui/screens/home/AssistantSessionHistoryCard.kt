package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.audio.AssistantSpeaker
import com.madhumangal.audio.AssistantTranscriptEntry
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

/**
 * Scrollable infinite per-session conversation history card with selectable textarea-like entries.
 * Auto-scrolls to latest entry unless the user has scrolled up to inspect earlier history.
 */
@Composable
fun AssistantSessionHistoryCard(
    entries: List<AssistantTranscriptEntry>,
    botDisplayName: String,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val isNearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 2
            }
        }
    }

    val tailKey = entries.lastOrNull()?.let { "${it.id}:${it.text}" }
    LaunchedEffect(entries.size, tailKey) {
        if (entries.isNotEmpty() && isNearBottom) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isHindi) "सत्र संवाद इतिहास" else "SESSION CONVERSATION HISTORY",
                    color = PrimaryBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (entries.isEmpty()) {
                Text(
                    text = if (isHindi) "आपकी आवाज़ और सहायक के उत्तर यहाँ दिखाई देंगे…"
                    else "Your speech and assistant replies for this session will appear here…",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            } else {
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            val isUser = entry.speaker == AssistantSpeaker.USER
                            val speakerLabel = when {
                                isUser && entry.isPartial -> if (isHindi) "आप (लाइव)" else "You (live)"
                                isUser -> if (isHindi) "आप" else "You"
                                else -> botDisplayName
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = speakerLabel,
                                    color = if (isUser) PrimaryBlue else AccentPurple,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = entry.text,
                                    color = if (entry.isPartial) Color(0xFFCBD5E1) else TextPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
