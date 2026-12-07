package com.madhumangal.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madhumangal.util.EngagementPromptType

private const val GITHUB_REPO_URL = "https://github.com/Saurabhkumargoel/madhumangal"
private const val GITHUB_ISSUES_URL = "https://github.com/Saurabhkumargoel/madhumangal/issues"
private const val GITHUB_SPONSORS_URL = "https://github.com/sponsors/Saurabhkumargoel"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityEngagementSheet(
    promptType: EngagementPromptType,
    onDismissMaybeLater: () -> Unit,
    onDismissPermanently: () -> Unit
) {
    if (promptType == EngagementPromptType.NONE) return
    val context = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismissMaybeLater) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (promptType) {
                EngagementPromptType.FEEDBACK -> {
                    Text(
                        text = "Enjoying Madhumangal?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Madhumangal is 100% free, open-source, and offline-first. If it has been helpful, consider starring the repo or sharing it with friends.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            openUrl(context, GITHUB_REPO_URL)
                            onDismissPermanently()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Star on GitHub")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                shareApp(context)
                                onDismissPermanently()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Share with Friends")
                        }
                        OutlinedButton(
                            onClick = {
                                openUrl(context, GITHUB_ISSUES_URL)
                                onDismissPermanently()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Report Issue")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onDismissMaybeLater) {
                            Text("Maybe Later")
                        }
                        TextButton(onClick = onDismissPermanently) {
                            Text("Never Ask Again")
                        }
                    }
                }
                EngagementPromptType.SUPPORT -> {
                    Text(
                        text = "Support Madhumangal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Madhumangal has zero ads, zero trackers, and zero paywalls. Voluntary community support helps keep development sustainable.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            openUrl(context, GITHUB_SPONSORS_URL)
                            onDismissPermanently()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("GitHub Sponsors")
                    }
                    OutlinedButton(
                        onClick = {
                            openUrl(context, GITHUB_REPO_URL)
                            onDismissPermanently()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Repo Support Links")
                    }
                    TextButton(
                        onClick = onDismissPermanently,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Dismiss")
                    }
                }
                EngagementPromptType.NONE -> Unit
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun shareApp(context: Context) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT,
            "Check out Madhumangal — an open-source, offline-first personal voice assistant: $GITHUB_REPO_URL"
        )
    }
    val chooser = Intent.createChooser(sendIntent, "Share Madhumangal").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}
