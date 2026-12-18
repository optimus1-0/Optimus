package com.optimus.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.optimus.app.core.ai.AssistantRole
import com.optimus.app.core.ai.ChatMessage

private val OptimusDarkColors = darkColorScheme(
    primary = Color(0xFFD4AF37),
    background = Color(0xFF0B0E14),
    surface = Color(0xFF141A24),
    onPrimary = Color.Black,
    onBackground = Color(0xFFE6EDF3),
    onSurface = Color(0xFFE6EDF3)
)

@Composable
fun OptimusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OptimusDarkColors,
        content = content
    )
}

@Composable
fun OptimusCommandScreen(
    messages: List<ChatMessage>,
    isThinking: Boolean,
    isListening: Boolean,
    wakeWordEnabled: Boolean,
    onToggleWakeWord: (Boolean) -> Unit,
    onMicClick: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onOpenHologramStudio: () -> Unit
) {
    var draft by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("OPTIMUS HUD", style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Wake", modifier = Modifier.padding(end = 6.dp))
                    Switch(checked = wakeWordEnabled, onCheckedChange = onToggleWakeWord)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val prefix = if (msg.role == AssistantRole.OPERATOR) "YOU" else "OPTIMUS"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(10.dp)
                    ) {
                        Text(prefix, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (isThinking) {
                Text("Processing directive...", style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Enter directive") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendPrompt(trimmed)
                            draft = ""
                        }
                    }
                ) {
                    Text("Send")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onMicClick, modifier = Modifier.weight(1f)) {
                    Text(if (isListening) "Listening..." else "Mic")
                }
                Button(onClick = onOpenHologramStudio, modifier = Modifier.weight(1f)) {
                    Text("Hologram")
                }
            }
        }
    }
}
