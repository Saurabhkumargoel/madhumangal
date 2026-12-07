package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.AppThemes
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppStrings
import org.json.JSONObject
import kotlin.math.abs

@Composable
fun SettingsThemeAndAppearanceSection(
    viewModel: MainViewModel,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onOpenCustomThemeDialog: () -> Unit
) {
    val context = LocalContext.current

    SettingsSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Select from OLED dark, Material You, or crisp Light palettes. Switches live.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)

            Text(if (isHindi) "🏠 होम स्क्रीन थीम" else "🏠 Home Screen Gradient", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple(UserPreferences.HOME_THEME_CHARCOAL, "Obsidian", Color(0xFF0F141C)),
                    Triple(UserPreferences.HOME_THEME_MIDNIGHT, "Midnight", Color(0xFF0A1224)),
                    Triple(UserPreferences.HOME_THEME_EMERALD, "Emerald", Color(0xFF071B14)),
                    Triple(UserPreferences.HOME_THEME_CARBON, "Carbon", Color(0xFF14151A))
                ).forEach { (tKey, tLabel, tColor) ->
                    val isCur = userPreferences.homeTheme == tKey
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCur) PrimaryBlue.copy(alpha = 0.2f) else SurfaceDark,
                        border = BorderStroke(1.dp, if (isCur) PrimaryBlue else CardBorder),
                        modifier = Modifier.weight(1f).clickable {
                            viewModel.updateHomeTheme(tKey)
                            Toast.makeText(context, "Home Theme: $tLabel", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
                            Surface(shape = CircleShape, color = tColor, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)), modifier = Modifier.size(16.dp)) {}
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(tLabel, fontSize = 10.sp, fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal, color = if (isCur) PrimaryBlue else TextSecondary)
                        }
                    }
                }
            }

            val visibleThemes = remember(userPreferences.settingsMode, userPreferences.devAdvancedVisibleSettings, userPreferences.activeTheme) {
                when (userPreferences.settingsMode) {
                    SettingsMode.SMART -> AppThemes.ALL_THEMES.filter {
                        it.id in listOf("GRADIENT_BLACK", "MATERIAL_YOU", "MIDNIGHT_BLUE", "LIGHT") || it.id == userPreferences.activeTheme
                    }
                    SettingsMode.ADVANCED -> AppThemes.ALL_THEMES.filter {
                        it.id == userPreferences.activeTheme || userPreferences.devAdvancedVisibleSettings.contains("theme_${it.id}")
                    }
                    SettingsMode.DEVELOPER -> AppThemes.ALL_THEMES
                }
            }

            visibleThemes.forEach { themeOption ->
                val isSelected = userPreferences.activeTheme == themeOption.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else SurfaceDark,
                    border = BorderStroke(1.dp, if (isSelected) themeOption.primaryColor else CardBorder),
                    modifier = Modifier.fillMaxWidth().clickable {
                        viewModel.updateActiveTheme(themeOption.id)
                        Toast.makeText(context, "Theme: ${themeOption.name}", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (com.madhumangal.util.AppConstants.IS_DEV_FLAVOR && userPreferences.isDeveloperMode) {
                                    DevModeVisibilityCheckbox(
                                        settingKey = "theme_${themeOption.id}",
                                        isCurrentlyActive = isSelected,
                                        isAdvancedVisible = userPreferences.devAdvancedVisibleSettings.contains("theme_${themeOption.id}"),
                                        onToggle = { viewModel.toggleDevAdvancedVisibleSetting("theme_${themeOption.id}", it) }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Surface(shape = CircleShape, color = themeOption.primaryColor, modifier = Modifier.size(14.dp)) {}
                                    Surface(shape = CircleShape, color = themeOption.accentColor, modifier = Modifier.size(14.dp)) {}
                                    Surface(shape = CircleShape, color = themeOption.surfaceColor, modifier = Modifier.size(14.dp)) {}
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(themeOption.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (isSelected) themeOption.primaryColor else TextPrimary)
                                    Text(themeOption.description, style = MaterialTheme.typography.labelSmall, color = TextMuted, fontSize = 11.sp)
                                }
                            }
                            RadioButton(selected = isSelected, onClick = { viewModel.updateActiveTheme(themeOption.id) }, colors = RadioButtonDefaults.colors(selectedColor = themeOption.primaryColor, unselectedColor = TextMuted))
                        }
                        if (themeOption.id == "CUSTOM") {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onOpenCustomThemeDialog, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, PrimaryBlue), modifier = Modifier.fillMaxWidth().height(32.dp)) {
                                Icon(Icons.Default.FormatPaint, contentDescription = null, modifier = Modifier.size(14.dp), tint = PrimaryBlue)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("✏️ Customize Theme Colors", fontSize = 11.sp, color = PrimaryBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            SettingsOptionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FormatSize, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(AppStrings.get("font_size", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 13.sp)
                }
                val scales = listOf(0.85f to AppStrings.get("font_small", isHindi), 1.0f to AppStrings.get("font_default", isHindi), 1.15f to AppStrings.get("font_large", isHindi), 1.3f to "Extra")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    scales.forEach { (scale, label) ->
                        val isSel = abs(userPreferences.fontScale - scale) < 0.05f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) PrimaryBlue else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (isSel) PrimaryBlue else CardBorder),
                            modifier = Modifier.weight(1f).clickable { viewModel.updateFontScale(scale) }
                        ) {
                            Column(modifier = Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, fontWeight = FontWeight.Bold, color = if (isSel) DarkBackground else TextPrimary, fontSize = 11.sp)
                                Text("${scale}x", fontSize = 9.sp, color = if (isSel) DarkBackground.copy(alpha = 0.8f) else TextMuted)
                            }
                        }
                    }
                }
                SettingsChipRow(
                    options = listOf(
                        Triple("DEFAULT", AppStrings.get("font_mode_regular", isHindi), AccentPurple),
                        Triple("THIN", AppStrings.get("font_mode_thin", isHindi), AccentPurple),
                        Triple("BOLD", AppStrings.get("font_mode_bold", isHindi), AccentPurple)
                    ),
                    selected = userPreferences.fontMode.uppercase(),
                    onSelect = { viewModel.updateFontMode(it) },
                    selectedTextColor = Color.White
                )
            }
        }
    }
}

@Composable
fun CustomThemeCreatorDialog(
    viewModel: MainViewModel,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var primaryHex by remember { mutableStateOf("#38BDF8") }
    var bgHex by remember { mutableStateOf("#0F172A") }
    var surfaceHex by remember { mutableStateOf("#1E293B") }
    var borderHex by remember { mutableStateOf("#334155") }

    val presets = listOf(
        Triple("Obsidian", "#38BDF8", "#07090E") to Pair("#10141D", "#222F3E"),
        Triple("AMOLED", "#38BDF8", "#000000") to Pair("#000000", "#1A1A1A"),
        Triple("Light", "#0284C7", "#F8FAFC") to Pair("#FFFFFF", "#E2E8F0"),
        Triple("Dracula", "#BD93F9", "#282A36") to Pair("#44475A", "#6272A4"),
        Triple("Emerald", "#10B981", "#05201A") to Pair("#0A362C", "#134E42")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎨 Custom Theme Creator", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(AppStrings.get("clone_from_existing", isHindi), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentPurple)
                LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { (info, colors) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, CardBorder),
                            modifier = Modifier.clickable {
                                primaryHex = info.second
                                bgHex = info.third
                                surfaceHex = colors.first
                                borderHex = colors.second
                            }
                        ) { Text("Clone ${info.first}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.padding(8.dp)) }
                    }
                }
                HexColorInputRow("Primary Accent", primaryHex, PrimaryBlue) { primaryHex = it }
                HexColorInputRow("Background", bgHex, DarkBackground) { bgHex = it }
                HexColorInputRow("Surface Card", surfaceHex, SurfaceDark) { surfaceHex = it }
                HexColorInputRow("Border Divider", borderHex, CardBorder) { borderHex = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val json = JSONObject().put("primary", primaryHex).put("background", bgHex).put("surface", surfaceHex).put("border", borderHex)
                    viewModel.updateCustomThemeJson(json.toString())
                    viewModel.updateActiveTheme("CUSTOM")
                    Toast.makeText(context, "Custom theme applied!", Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) { Text("Save & Apply", fontWeight = FontWeight.Bold, color = DarkBackground) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) } },
        containerColor = SurfaceDark
    )
}

@Composable
private fun HexColorInputRow(label: String, value: String, fallback: Color, onValueChange: (String) -> Unit) {
    val parsed = runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(fallback)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = CircleShape, color = parsed, modifier = Modifier.size(22.dp), border = BorderStroke(1.dp, Color.White)) {}
        OutlinedTextField(value = value, onValueChange = onValueChange, label = { Text(label, fontSize = 10.sp) }, modifier = Modifier.weight(1f), singleLine = true)
    }
}
