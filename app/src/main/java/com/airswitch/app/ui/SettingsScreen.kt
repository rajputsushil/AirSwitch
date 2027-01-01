package com.airswitch.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.airswitch.app.ai.AiHandoffManager
import com.airswitch.app.ai.AiTarget
import com.airswitch.app.security.PasswordManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val passwordManager = remember(context) { PasswordManager(context) }

    var hasPassphrase by remember { mutableStateOf(passwordManager.hasPassphrase()) }
    var passphraseInput by remember { mutableStateOf("") }
    var passphraseMessage by remember { mutableStateOf("") }

    var defaultTarget by remember { mutableStateOf(AiHandoffManager.getDefaultTarget(context)) }

    var geminiKeywords by remember {
        mutableStateOf(AiHandoffManager.getKeywords(context, AiTarget.GEMINI).joinToString(", "))
    }
    var chatGptKeywords by remember {
        mutableStateOf(AiHandoffManager.getKeywords(context, AiTarget.CHATGPT).joinToString(", "))
    }
    var claudeKeywords by remember {
        mutableStateOf(AiHandoffManager.getKeywords(context, AiTarget.CLAUDE).joinToString(", "))
    }
    var keywordsMessage by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    TextButton(onClick = onNavigateBack) {
                        Text("Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Voice Passphrase",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (hasPassphrase) "Passphrase is set" else "No passphrase set",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasPassphrase) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = { passphraseInput = it },
                        label = { Text(if (hasPassphrase) "New passphrase" else "Enter passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (passphraseInput.isNotBlank()) {
                                passwordManager.savePassphrase(passphraseInput)
                                hasPassphrase = true
                                passphraseInput = ""
                                passphraseMessage = "Passphrase saved"
                            } else {
                                passphraseMessage = "Passphrase cannot be empty"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Passphrase")
                    }
                    if (passphraseMessage.isNotEmpty()) {
                        Text(
                            text = passphraseMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Default AI Assistant",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiTarget.entries.forEach { target ->
                            val label = when (target) {
                                AiTarget.GEMINI -> "Gemini"
                                AiTarget.CHATGPT -> "ChatGPT"
                                AiTarget.CLAUDE -> "Claude"
                            }
                            FilterChip(
                                selected = defaultTarget == target,
                                onClick = {
                                    defaultTarget = target
                                    AiHandoffManager.setDefaultTarget(context, target)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Accessibility Button Keywords",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Comma-separated labels matched when auto-tapping voice buttons.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = geminiKeywords,
                        onValueChange = { geminiKeywords = it },
                        label = { Text("Gemini keywords") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = chatGptKeywords,
                        onValueChange = { chatGptKeywords = it },
                        label = { Text("ChatGPT keywords") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = claudeKeywords,
                        onValueChange = { claudeKeywords = it },
                        label = { Text("Claude keywords") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            AiHandoffManager.setKeywords(
                                context,
                                AiTarget.GEMINI,
                                geminiKeywords.split(",")
                            )
                            AiHandoffManager.setKeywords(
                                context,
                                AiTarget.CHATGPT,
                                chatGptKeywords.split(",")
                            )
                            AiHandoffManager.setKeywords(
                                context,
                                AiTarget.CLAUDE,
                                claudeKeywords.split(",")
                            )
                            keywordsMessage = "Keywords saved"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Keywords")
                    }
                    if (keywordsMessage.isNotEmpty()) {
                        Text(
                            text = keywordsMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "System Settings",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Accessibility Settings")
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Battery Optimization Settings")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
