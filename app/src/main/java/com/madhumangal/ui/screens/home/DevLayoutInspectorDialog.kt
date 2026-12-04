package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

/**
 * Developer-mode live inspector for tuning voice orb and message card scale/offsets.
 */
@Composable
fun DevLayoutInspectorDialog(
    userPreferences: UserPreferences,
    onUpdateOrbScale: (Float) -> Unit,
    onUpdateOrbOffset: (Float, Float) -> Unit,
    onUpdateHomeCardLayout: (Float, String, Float, Float) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean
) {
    var orbScale by remember { mutableFloatStateOf(userPreferences.orbScaleMultiplier) }
    var orbX by remember { mutableFloatStateOf(userPreferences.orbOffsetX) }
    var orbY by remember { mutableFloatStateOf(userPreferences.orbOffsetY) }

    var cardScale by remember { mutableFloatStateOf(userPreferences.homeCardScale) }
    var cardUnit by remember { mutableStateOf(userPreferences.homeCardUnit) }
    var cardX by remember { mutableFloatStateOf(userPreferences.homeCardOffsetX) }
    var cardY by remember { mutableFloatStateOf(userPreferences.homeCardOffsetY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = AccentPurple)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "🛠️ डेवलपर लेआउट व एनिमेशन" else "🛠️ Dev Layout & Animation Inspector",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("🔮 Voice Orb Layout (Anchor: Center)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)

                Text("Scale: ${"%.2f".format(orbScale)}x (Default 2.5x)", fontSize = 11.sp, color = TextSecondary)
                Slider(
                    value = orbScale,
                    onValueChange = {
                        orbScale = it
                        onUpdateOrbScale(it)
                    },
                    valueRange = 0.5f..4.0f,
                    colors = SliderDefaults.colors(thumbColor = PrimaryBlue, activeTrackColor = PrimaryBlue)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OffsetSliderColumn(
                        label = "Offset X: ${orbX.toInt()} dp",
                        value = orbX,
                        accentColor = PrimaryBlue,
                        onValueChange = {
                            orbX = it
                            onUpdateOrbOffset(it, orbY)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OffsetSliderColumn(
                        label = "Offset Y: ${orbY.toInt()} dp",
                        value = orbY,
                        accentColor = PrimaryBlue,
                        onValueChange = {
                            orbY = it
                            onUpdateOrbOffset(orbX, it)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("💬 Home Cards & Animations (Anchor: Center)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AccentPurple)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Unit:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                    listOf("PERCENT" to "%", "PX" to "px", "VW" to "vw", "VH" to "vh").forEach { (unitKey, unitLabel) ->
                        val isSelected = cardUnit == unitKey
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) AccentPurple else Color.Transparent,
                            border = BorderStroke(1.dp, if (isSelected) AccentPurple else CardBorder),
                            modifier = Modifier.clickable {
                                cardUnit = unitKey
                                onUpdateHomeCardLayout(cardScale, unitKey, cardX, cardY)
                            }
                        ) {
                            Text(
                                text = unitLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Text("Card Scale: ${"%.2f".format(cardScale)} ($cardUnit)", fontSize = 11.sp, color = TextSecondary)
                Slider(
                    value = cardScale,
                    onValueChange = {
                        cardScale = it
                        onUpdateHomeCardLayout(it, cardUnit, cardX, cardY)
                    },
                    valueRange = 0.5f..2.5f,
                    colors = SliderDefaults.colors(thumbColor = AccentPurple, activeTrackColor = AccentPurple)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OffsetSliderColumn(
                        label = "Cards Offset X: ${cardX.toInt()} dp",
                        value = cardX,
                        accentColor = AccentPurple,
                        onValueChange = {
                            cardX = it
                            onUpdateHomeCardLayout(cardScale, cardUnit, it, cardY)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OffsetSliderColumn(
                        label = "Cards Offset Y: ${cardY.toInt()} dp",
                        value = cardY,
                        accentColor = AccentPurple,
                        onValueChange = {
                            cardY = it
                            onUpdateHomeCardLayout(cardScale, cardUnit, cardX, it)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedButton(
                    onClick = {
                        orbScale = 2.5f
                        orbX = 0f
                        orbY = 0f
                        cardScale = 1.0f
                        cardUnit = "PERCENT"
                        cardX = 0f
                        cardY = 0f
                        onUpdateOrbScale(2.5f)
                        onUpdateOrbOffset(0f, 0f)
                        onUpdateHomeCardLayout(1.0f, "PERCENT", 0f, 0f)
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isHindi) "डिफ़ॉल्ट पर रीसेट करें" else "Reset to Defaults (2.5x Orb)", color = TextSecondary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (isHindi) "पूर्ण" else "Done", color = DarkBackground, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
private fun OffsetSliderColumn(
    label: String,
    value: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(label, fontSize = 11.sp, color = TextSecondary)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = -150f..150f,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
        )
    }
}
