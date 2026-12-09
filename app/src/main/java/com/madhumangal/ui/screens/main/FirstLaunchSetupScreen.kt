package com.madhumangal.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.ui.permissions.AppPermissionId
import com.madhumangal.ui.permissions.PermissionActionHelper
import com.madhumangal.ui.permissions.PermissionItemState
import com.madhumangal.ui.permissions.PermissionQuickStateEvaluator

private val SetupBgBrush = Brush.verticalGradient(listOf(Color(0xFF0F141C), Color(0xFF07090E)))

@Composable
fun FirstLaunchSetupScreen(
    initialIsHindi: Boolean,
    onComplete: (FirstLaunchWizardCompletion) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var state by remember { mutableStateOf(FirstLaunchWizardReducer.initial(initialIsHindi)) }
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val quickState = remember(refreshTick) { PermissionQuickStateEvaluator.evaluate(context) }
    val isHindi = state.appLanguage == "hi"
    val missingCompulsory = FirstLaunchWizardReducer.missingCompulsoryPermissions(quickState)
    val compulsoryReady = FirstLaunchWizardReducer.hasAllCompulsoryPermissions(quickState)

    val singleRuntimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    val grantPermission: (AppPermissionId) -> Unit = { id ->
        PermissionActionHelper.launchSingleGrant(context, id) { perms ->
            singleRuntimeLauncher.launch(perms)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SetupBgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WizardSetupHeader(isHindi = isHindi, step = state.step)

            when (state.step) {
                FirstLaunchStep.PERMISSIONS -> {
                    Text(
                        text = if (isHindi) "शुरू करने के लिए अनिवार्य अनुमतियाँ दें (वैकल्पिक बाद में दी जा सकती हैं)"
                        else "Grant compulsory permissions to continue (optional permissions never block setup)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = WizardTextSecondary
                    )

                    WizardCompulsoryMissingHint(
                        missing = missingCompulsory,
                        isHindi = isHindi,
                        onGrantNow = grantPermission
                    )

                    SetupPermissionGroupList(
                        title = if (isHindi) "अनिवार्य (Compulsory)" else "Compulsory",
                        items = quickState.coreItems,
                        isHindi = isHindi,
                        onGrantNow = grantPermission
                    )

                    SetupPermissionGroupList(
                        title = if (isHindi) "वैकल्पिक (Optional)" else "Optional",
                        items = quickState.optionalItems,
                        isHindi = isHindi,
                        onGrantNow = grantPermission
                    )
                }

                FirstLaunchStep.SETTINGS -> {
                    WizardLanguageAndSpeechSection(
                        state = state,
                        onSelectAppLanguage = { state = FirstLaunchWizardReducer.selectAppLanguage(state, it) },
                        onSelectBotLanguage = { state = FirstLaunchWizardReducer.selectBotLanguage(state, it) },
                        onUpdateName = { state = FirstLaunchWizardReducer.updateAssistantName(state, it) }
                    )
                }
            }
        }

        HorizontalDivider(color = WizardBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0B1018))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (state.step) {
                FirstLaunchStep.PERMISSIONS -> {
                    OutlinedButton(
                        onClick = { onComplete(FirstLaunchWizardReducer.buildSkipCompletion(state)) },
                        enabled = FirstLaunchWizardReducer.canSkip(state, quickState),
                        border = BorderStroke(1.dp, WizardBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text(
                            text = if (isHindi) "छोड़ें (Skip)" else "Skip",
                            fontWeight = FontWeight.SemiBold,
                            color = if (compulsoryReady) WizardTextSecondary else WizardTextSecondary.copy(alpha = 0.45f),
                            fontSize = 13.sp
                        )
                    }
                    Button(
                        onClick = { state = FirstLaunchWizardReducer.goToSettings(state, quickState) },
                        enabled = FirstLaunchWizardReducer.canContinueToSettings(quickState),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WizardAccent,
                            disabledContainerColor = WizardAccent.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.weight(1.6f).defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text(
                            text = if (isHindi) "आगे बढ़ें (Continue)" else "Continue",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF07090E),
                            fontSize = 13.sp
                        )
                    }
                }

                FirstLaunchStep.SETTINGS -> {
                    OutlinedButton(
                        onClick = { state = FirstLaunchWizardReducer.goBackToPermissions(state) },
                        border = BorderStroke(1.dp, WizardBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text(
                            text = if (isHindi) "पीछे (Back)" else "Back",
                            fontWeight = FontWeight.SemiBold,
                            color = WizardTextSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Button(
                        onClick = { onComplete(FirstLaunchWizardReducer.buildCompletion(state)) },
                        enabled = FirstLaunchWizardReducer.canProceed(state, quickState),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WizardAccent),
                        modifier = Modifier.weight(1.6f).defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text(
                            text = if (isHindi) "पूरा करें (Finish)" else "Finish",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF07090E),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupPermissionGroupList(
    title: String,
    items: List<PermissionItemState>,
    isHindi: Boolean,
    onGrantNow: (AppPermissionId) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = WizardTextSecondary
        )
        items.forEach { item ->
            val statusColor = if (item.isGranted) WizardEmerald else WizardAmber
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (item.isGranted) Color(0xFF0F1923) else Color(0xFF141821),
                border = BorderStroke(
                    1.dp,
                    if (item.isGranted) WizardEmerald.copy(alpha = 0.4f) else WizardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (item.isGranted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (item.isGranted) "Granted" else "Not Granted",
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.title(isHindi),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WizardTextPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = statusColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (item.isGranted) {
                                        if (isHindi) "अनुमत" else "Granted"
                                    } else {
                                        if (isHindi) "बाकी" else "Not Granted"
                                    },
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = item.description(isHindi),
                            fontSize = 10.sp,
                            color = WizardTextSecondary
                        )
                    }
                    if (!item.isGranted) {
                        OutlinedButton(
                            onClick = { onGrantNow(item.id) },
                            border = BorderStroke(1.dp, WizardAccent),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 34.dp)
                        ) {
                            Text(
                                text = if (isHindi) "दें" else "Grant",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WizardAccent
                            )
                        }
                    }
                }
            }
        }
    }
}
