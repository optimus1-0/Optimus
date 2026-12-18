package com.optimus.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

private val ObsidianBg = Color(0xFF090B0E)
private val MetallicCard = Color(0xFF14181F)
private val GoldAccent = Color(0xFFC8A45D)
private val MutedText = Color(0xFF9AA3B2)

@Composable
fun OptimusScreen(
    state: OptimusUiState,
    onSendPrompt: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleWake: () -> Unit,
    onGenerateHologram: (String) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onSavePreference: (String, String) -> Unit,
    onStopSpeech: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf("") }
    var prefKey by remember { mutableStateOf("") }
    var prefValue by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Status Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("PROJECT OPTIMUS", color = GoldAccent, fontWeight = FontWeight.Bold)
                Text("SYS // ${state.statusText}", color = MutedText, style = MaterialTheme.typography.labelSmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onToggleWake,
                    border = BorderStroke(1.dp, GoldAccent)
                ) {
                    Text(if (state.wakeServiceRunning) "WAKE ON" else "WAKE OFF", color = GoldAccent)
                }
                OutlinedButton(
                    onClick = { showSettings = true },
                    border = BorderStroke(1.dp, MutedText)
                ) {
                    Text("KEYS", color = Color.White)
                }
            }
        }

        // Circular AI Core Indicator
        Box(
            modifier = Modifier
                .size(112.dp)
                .align(Alignment.CenterHorizontally)
                .background(MetallicCard, CircleShape)
                .border(2.dp, GoldAccent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (state.isBusy) "ACTIVE" else "OPTIMUS",
                color = GoldAccent,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (state.errorMessage != null) {
            Text(
                text = state.errorMessage,
                color = Color(0xFFE57373),
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (state.hologramUrl != null) {
            Surface(
                color = MetallicCard,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, GoldAccent)
            ) {
                Text(
                    text = "Hologram URL: ${state.hologramUrl}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Conversation Log
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.messages) { msg ->
                Surface(
                    color = if (msg.isUser) Color(0xFF1E242E) else MetallicCard,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (msg.isUser) MutedText else GoldAccent.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (msg.isUser) "OPERATOR" else "OPTIMUS",
                            color = GoldAccent,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(text = msg.text, color = Color.White)
                    }
                }
            }
        }

        // Command Input
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Ask anything or describe a hologram...", color = MutedText) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = GoldAccent,
                unfocusedBorderColor = MutedText
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    onSendPrompt(input)
                    input = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = ObsidianBg),
                modifier = Modifier.weight(1f)
            ) { Text("SEND") }

            OutlinedButton(
                onClick = onMicClick,
                border = BorderStroke(1.dp, GoldAccent)
            ) { Text("MIC", color = GoldAccent) }

            OutlinedButton(
                onClick = {
                    onGenerateHologram(input)
                    input = ""
                },
                border = BorderStroke(1.dp, GoldAccent)
            ) { Text("HOLO", color = GoldAccent) }

            TextButton(onClick = onStopSpeech) {
                Text("MUTE", color = MutedText)
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = MetallicCard,
            title = { Text("Security & Memory", color = GoldAccent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("OpenAI API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Button(onClick = { onSaveApiKey(apiKeyInput); apiKeyInput = "" }) {
                        Text("Save Encrypted Key")
                    }
                    HorizontalDivider(color = MutedText)
                    OutlinedTextField(
                        value = prefKey,
                        onValueChange = { prefKey = it },
                        label = { Text("Memory Key (e.g. callsign)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = prefValue,
                        onValueChange = { prefValue = it },
                        label = { Text("Memory Value") },
                        singleLine = true
                    )
                    Button(onClick = {
                        onSavePreference(prefKey, prefValue)
                        prefKey = ""
                        prefValue = ""
                    }) {
                        Text("Approve & Save Memory")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Close", color = GoldAccent)
                }
            }
        )
    }
}
