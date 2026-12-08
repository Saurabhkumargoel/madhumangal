package com.madhumangal.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private val WizardBgBrush = Brush.verticalGradient(listOf(Color(0xFF0F141C), Color(0xFF07090E)))

@Composable
fun FirstLaunchWizardDialog(
    initialIsHindi: Boolean,
    onComplete: (FirstLaunchWizardCompletion) -> Unit
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(FirstLaunchWizardReducer.initial(initialIsHindi)) }

    var isMicGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    LaunchedEffect(Unit) {
        isMicGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isMicGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> isMicGranted = granted }

    Dialog(onDismissRequest = { /* Modal first-launch setup */ }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F141C),
            border = BorderStroke(1.dp, WizardBorder),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .background(WizardBgBrush)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WizardSetupHeader(isHindi = state.appLanguage == "hi")
                WizardCleanSetupContent(
                    state = state,
                    isMicGranted = isMicGranted,
                    onSelectAppLanguage = { state = FirstLaunchWizardReducer.selectAppLanguage(state, it) },
                    onSelectBotLanguage = { state = FirstLaunchWizardReducer.selectBotLanguage(state, it) },
                    onUpdateName = { state = FirstLaunchWizardReducer.updateAssistantName(state, it) },
                    onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onFinish = { onComplete(FirstLaunchWizardReducer.buildCompletion(state)) }
                )
            }
        }
    }
}
