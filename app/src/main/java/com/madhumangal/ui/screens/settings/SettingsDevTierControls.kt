package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.viewmodel.MainViewModel

/**
 * Developer Mode Meta-Control:
 * Renders granular tier selection chips [Smt] [Adv] [Dev] for any setting or sub-option.
 * - Active Option Safeguard: if [isCurrentlyActive] is true, non-active chips cannot hide it.
 * - Gesture Isolation: tapping chips only updates tier inclusion without triggering parent row clicks.
 */
@Composable
fun DevModeVisibilityCheckbox(
    settingKey: String,
    isCurrentlyActive: Boolean,
    isAdvancedVisible: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentTier = if (isAdvancedVisible) "ADVANCED" else "DEVELOPER"
    DevModeTierSelector(
        settingKey = settingKey,
        currentTier = currentTier,
        isCurrentlyActive = isCurrentlyActive,
        onTierSelected = { selectedTier ->
            onToggle(selectedTier == "ADVANCED" || selectedTier == "SMART")
        },
        modifier = modifier
    )
}

@Composable
fun DevModeTierSelector(
    @Suppress("UNUSED_PARAMETER") settingKey: String,
    currentTier: String,
    isCurrentlyActive: Boolean,
    onTierSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("SMART" to "Smt", "ADVANCED" to "Adv", "DEVELOPER" to "Dev").forEach { (tierKey, label) ->
            val isSelected = currentTier == tierKey
            val chipColor = when (tierKey) {
                "SMART" -> PrimaryBlue
                "ADVANCED" -> AccentPurple
                else -> Color(0xFF10B981)
            }
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (isSelected) chipColor.copy(alpha = 0.22f) else Color(0xFF141B26),
                border = BorderStroke(1.dp, if (isSelected) chipColor else Color(0xFF263345)),
                modifier = Modifier.clickable(enabled = !isCurrentlyActive || isSelected) {
                    onTierSelected(tierKey)
                }
            ) {
                Text(
                    text = label,
                    fontSize = 8.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) chipColor else if (isCurrentlyActive) TextMuted.copy(alpha = 0.4f) else TextMuted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun AppTabReorderingCard(
    userPreferences: UserPreferences,
    viewModel: MainViewModel,
    isHindi: Boolean
) {
    val context = LocalContext.current
    val defaultTabs = listOf("DUMB_ASSISTANT", "DASHBOARD", "RECORDER", "AI", "MEDIA", "LOGS", "SETTINGS")
    val botName = userPreferences.customBotName.trim().ifBlank { "Assistant" }

    val currentList = remember(userPreferences.tabOrder) {
        val tokens = userPreferences.tabOrder.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        tokens.filter { it in defaultTabs && it !in result }.forEach { result.add(it) }
        defaultTabs.filter { it !in result }.forEach { result.add(it) }
        result
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Menu, contentDescription = "Hamburger", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "टैब क्रम व्यवस्थित करें" else "App Tabs Arrangement",
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        fontSize = 13.sp
                    )
                }
                TextButton(
                    onClick = {
                        viewModel.updateTabOrder(defaultTabs.joinToString(","))
                        Toast.makeText(context, if (isHindi) "डिफ़ॉल्ट क्रम रीसेट" else "Reset to default order", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(if (isHindi) "रीसेट" else "Reset", fontSize = 11.sp, color = AccentPurple, fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = if (isHindi) "बॉटम नेविगेशन बार में टैब का क्रम बदलने के लिए 🔼 या 🔽 दबाएं।" else "Use 🔼 and 🔽 buttons to reorder tabs in the bottom bar.",
                fontSize = 10.sp,
                color = TextMuted,
                lineHeight = 14.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            currentList.forEachIndexed { index, tabId ->
                val (engLabel, hiLabel, icon) = when (tabId) {
                    "DUMB_ASSISTANT" -> Triple("$botName Assistant", botName, Icons.Default.SmartToy)
                    "DASHBOARD" -> Triple("Tasks Dashboard", "कार्य सूची", Icons.Default.CheckCircle)
                    "RECORDER" -> Triple("Audio Recorder", "ऑडियो रिकॉर्डर", Icons.Default.Mic)
                    "AI" -> Triple("Ask AI Studio", "एआई स्टूडियो", Icons.Default.AutoAwesome)
                    "MEDIA" -> Triple("Media Transcripts", "मीडिया ट्रांसक्रिप्ट्स", Icons.Default.PermMedia)
                    "LOGS" -> Triple("System Logs", "सिस्टम लॉग", Icons.Default.Terminal)
                    "SETTINGS" -> Triple("Settings", "सेटिंग्स", Icons.Default.Settings)
                    else -> Triple(tabId, tabId, Icons.Default.Tune)
                }
                TabOrderRow(
                    label = if (isHindi) hiLabel else engLabel,
                    position = index + 1,
                    icon = icon,
                    canMoveUp = index > 0,
                    canMoveDown = index < currentList.size - 1,
                    onMoveUp = {
                        val mutable = currentList.toMutableList()
                        mutable[index] = mutable[index - 1].also { mutable[index - 1] = mutable[index] }
                        viewModel.updateTabOrder(mutable.joinToString(","))
                    },
                    onMoveDown = {
                        val mutable = currentList.toMutableList()
                        mutable[index] = mutable[index + 1].also { mutable[index + 1] = mutable[index] }
                        viewModel.updateTabOrder(mutable.joinToString(","))
                    }
                )
            }
        }
    }
}

@Composable
private fun TabOrderRow(
    label: String,
    position: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        border = BorderStroke(0.5.dp, CardBorder.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Menu, contentDescription = "Reorder handle", tint = PrimaryBlue.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.size(24.dp).clip(CircleShape).background(PrimaryBlue.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(14.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text("Position #$position", fontSize = 9.sp, color = TextMuted)
            }
            IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up", tint = if (canMoveUp) PrimaryBlue else TextMuted.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down", tint = if (canMoveDown) PrimaryBlue else TextMuted.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
            }
        }
    }
}
