package com.madhumangal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.screens.SettingsChipRow
import com.madhumangal.ui.screens.SettingsOptionCard
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import com.madhumangal.util.AppStrings

enum class SettingsHubId {
    LANGUAGE_VOICE,
    ASSISTANT_SCAN,
    AI_SPEECH,
    PLUGINS_AUTOMATION,
    PRIVACY_PERMISSIONS,
    ADVANCED_ABOUT
}

data class SettingsHubDescriptor(
    val id: SettingsHubId,
    val title: String,
    val statusSubtitle: String,
    val icon: ImageVector,
    val accentColor: Color,
    val keywords: List<String>
)

@Composable
fun SettingsHubCard(
    hub: SettingsHubDescriptor,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = SurfaceDark),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = hub.accentColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, hub.accentColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = hub.icon,
                    contentDescription = hub.title,
                    tint = hub.accentColor,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hub.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hub.statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun SettingsHubSubScreenScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxSize()) {
        Surface(
            color = SurfaceDark,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = PrimaryBlue
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hub_content") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
            item(key = "hub_bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }
    }
}

@Composable
internal fun SettingsModeSelectorCard(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean
) {
    val context = LocalContext.current
    SettingsOptionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (userPreferences.settingsMode == SettingsMode.SMART) Icons.Default.Bolt else Icons.Default.Tune,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(AppStrings.get("mode_selection", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
            }
            Text(
                text = if (userPreferences.hasDeveloperAccess) "Full Power Unlocked" else userPreferences.settingsMode.label,
                fontSize = 10.sp,
                color = if (userPreferences.hasDeveloperAccess) Color(0xFF10B981) else TextMuted
            )
        }
        SettingsChipRow(
            options = listOf(
                Triple(SettingsMode.SMART, "⚡ Smart", PrimaryBlue),
                Triple(SettingsMode.ADVANCED, "⚙️ Advanced", AccentPurple),
                Triple(SettingsMode.DEVELOPER, "🛠️ Dev", Color(0xFF10B981))
            ),
            selected = userPreferences.settingsMode,
            onSelect = { mode ->
                viewModel.updateSettingsMode(mode)
                Toast.makeText(context, "Mode switched to: ${mode.label}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
internal fun SettingsOverviewHeader(
    botName: String,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onOpenWhatsNew: () -> Unit,
    onTogglePersonalized: (Boolean) -> Unit,
    onResetAdaptations: () -> Unit
) {
    val activeAccent = Color(0xFF10B981)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(AppStrings.get("settings_title", isHindi), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                val devTag = if (userPreferences.hasDeveloperAccess) " • DEV" else ""
                Text("$botName • ${userPreferences.operatingMode} Mode • v${AppConstants.APP_VERSION} (${AppConstants.DISTRIBUTION_FLAVOR}$devTag)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Surface(shape = RoundedCornerShape(8.dp), color = PrimaryBlue.copy(alpha = 0.15f), border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.4f)), modifier = Modifier.clickable { onOpenWhatsNew() }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("v${AppConstants.APP_VERSION}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.NewReleases, contentDescription = "Release Notes", tint = PrimaryBlue, modifier = Modifier.size(12.dp))
                }
            }
        }
        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF111824), border = BorderStroke(1.dp, Color(0xFF222F3E)), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).clickable { onTogglePersonalized(!userPreferences.isPersonalizedModeEnabled) }
                ) {
                    Checkbox(
                        checked = userPreferences.isPersonalizedModeEnabled,
                        onCheckedChange = onTogglePersonalized,
                        colors = CheckboxDefaults.colors(checkedColor = activeAccent, uncheckedColor = CardBorder)
                    )
                    Column {
                        Text(if (isHindi) "पर्सनलाइज़्ड मोड (Personalised)" else "Personalised Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (userPreferences.isPersonalizedModeEnabled) activeAccent else TextPrimary)
                        Text(if (isHindi) "दैनिक सुरक्षित अनुकूलन (1-टैप रीसेट)" else "Bounded daily tuning with 1-tap baseline rollback", fontSize = 10.sp, color = TextMuted)
                    }
                }
                OutlinedButton(onClick = onResetAdaptations, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, ActiveRed.copy(alpha = 0.5f)), modifier = Modifier.defaultMinSize(minHeight = 44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = ActiveRed, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Log", fontSize = 11.sp, color = ActiveRed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
