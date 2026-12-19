
package com.optimus.app.ui

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HudBg = Color(0xFF03080D)
private val HudPanel = Color(0xCC07131C)
private val HudCyan = Color(0xFF00E5FF)
private val HudCyanDim = Color(0xFF0B4F5C)
private val HudText = Color(0xFFE0F7FA)
private val HudMuted = Color(0xFF6BA3B0)
private val HudDanger = Color(0xFFFF5252)

@Composable
fun OptimusScreen(
    uiState: OptimusUiState,
    onSendCommand: (String) -> Unit,
    onStartVoiceCommand: () -> Unit,
    onToggleWakeService: (Boolean) -> Unit,
    onSaveApiKey: (String, String) -> Unit,
    onSavePreference: (String, String) -> Unit,
    onSaveMemoryNote: (String) -> Unit,
    onGenerateHologram: (String) -> Unit,
    onStopSpeech: () -> Unit,
    onClearChat: () -> Unit
) {
    val context = LocalContext.current

    var inputText by remember { mutableStateOf("") }
    var showKeysDialog by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }

    var nowMillis by remember {
        mutableLongStateOf(System.currentTimeMillis())
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val timeMain = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault())
            .format(Date(nowMillis))
    }

    val timeSec = remember(nowMillis) {
        SimpleDateFormat("ss", Locale.getDefault())
            .format(Date(nowMillis))
    }

    val dateLabel = remember(nowMillis) {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
            .format(Date(nowMillis)).uppercase()
    }

    val memUsagePct = remember(nowMillis / 3000L) {
        val manager = context.getSystemService(
            Context.ACTIVITY_SERVICE
        ) as? ActivityManager

        val info = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(info)

        if (info.totalMem > 0L) {
            (((info.totalMem - info.availMem) * 100L) /
                info.totalMem).toInt().coerceIn(0, 100)
        } else {
            52
        }
    }

    val uptime = SystemClock.elapsedRealtime()
    val uptimeHours = uptime / 3600000L
    val uptimeMins = (uptime / 60000L) % 60L

    val infinite = rememberInfiniteTransition(label = "hud_core")

    val outerAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(
                if (uiState.isBusy || uiState.isListening) 3000
                else 14000,
                easing = LinearEasing
            )
        ),
        label = "outer_rotation"
    )

    val innerAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            tween(
                if (uiState.isBusy || uiState.isListening) 2200
                else 10000,
                easing = LinearEasing
            )
        ),
        label = "inner_rotation"
    )

    val pulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(1100),
            RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HudBg)
    ) {

        // Background grid

        Canvas(Modifier.fillMaxSize()) {
            val step = 36.dp.toPx()
            val gridColor = Color(0xFF0A1D29)

            var x = 0f
            while (x < size.width) {
                drawLine(
                    gridColor,
                    Offset(x, 0f),
                    Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += step
            }

            var y = 0f
            while (y < size.height) {
                drawLine(
                    gridColor,
                    Offset(0f, y),
                    Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            // TOP BAR

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "O.P.T.I.M.U.S.",
                    color = HudCyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 3.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudChipButton(
                        text = if (uiState.isWakeWordEnabled)
                            "WAKE ON" else "WAKE OFF",
                        active = uiState.isWakeWordEnabled,
                        onClick = {
                            onToggleWakeService(!uiState.isWakeWordEnabled)
                        }
                    )

                    HudChipButton(
                        text = "KEYS",
                        active = false,
                        onClick = { showKeysDialog = true }
                    )
                }
            }

            // CLOCK AND SYSTEM STATUS

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            timeMain,
                            color = HudText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Light
                        )

                        Text(
                            timeSec,
                            color = HudCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(
                                top = 8.dp,
                                start = 4.dp
                            )
                        )
                    }

                    Text(
                        dateLabel,
                        color = HudMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HudPanel)
                        .border(1.dp, HudCyanDim, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "• SYSTEM STATUS",
                        color = HudCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )

                    HudMeterRow("MEMORY", memUsagePct)

                    HudMeterRow(
                        "VOICE",
                        if (uiState.isListening) 95 else 40
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "UP ${uptimeHours}h ${uptimeMins}m",
                            color = HudText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp
                        )

                        Text(
                            uiState.statusText,
                            color = if (uiState.errorMessage != null)
                                HudDanger else HudCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            // ANIMATED OPTIMUS CORE

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                        .clickable {
                            onStartVoiceCommand()
                        },
                    contentAlignment = Alignment.Center
                ) {

                    Canvas(Modifier.fillMaxSize()) {
                        val ringColor = when {
                            uiState.errorMessage != null -> HudDanger
                            uiState.isListening -> Color(0xFF00FFB3)
                            else -> HudCyan
                        }

                        drawCircle(
                            color = ringColor.copy(alpha = 0.20f),
                            style = Stroke(2.dp.toPx())
                        )

                        drawArc(
                            color = ringColor.copy(alpha = pulse),
                            startAngle = outerAngle,
                            sweepAngle = 210f,
                            useCenter = false,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        )

                        drawArc(
                            color = ringColor.copy(alpha = 0.65f),
                            startAngle = innerAngle,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(
                                14.dp.toPx(),
                                14.dp.toPx()
                            ),
                            size = androidx.compose.ui.geometry.Size(
                                size.width - 28.dp.toPx(),
                                size.height - 28.dp.toPx()
                            ),
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "O.P.T.I.M.U.S.",
                            color = HudText,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 2.sp
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            when {
                                uiState.isListening -> "LISTENING..."
                                uiState.isBusy -> "PROCESSING..."
                                else -> "TAP TO SPEAK"
                            },
                            color = HudCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // STATUS

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = HudPanel,
                    border = BorderStroke(
                        1.dp,
                        if (uiState.errorMessage != null)
                            HudDanger else HudCyanDim
                    )
                ) {
                    Text(
                        "◆  ${uiState.statusText}",
                        color = if (uiState.errorMessage != null)
                            HudDanger else HudText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(
                            horizontal = 16.dp,
                            vertical = 6.dp
                        )
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Text(
                    error,
                    color = HudDanger,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            // CHAT CONSOLE

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(HudPanel)
                    .border(1.dp, HudCyanDim, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.messages.isEmpty()) {
                    item {
                        Text(
                            "SYSTEM ONLINE. Tap the core or MIC to speak, or type a command below.",
                            color = HudMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    items(uiState.messages) { msg ->
                        Column {
                            Text(
                                if (msg.isUser) "OPERATOR" else "OPTIMUS",
                                color = if (msg.isUser) HudMuted else HudCyan,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                msg.text,
                                color = HudText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // COMMAND INPUT

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        "Ask anything or describe a hologram...",
                        color = HudMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HudCyan,
                    unfocusedBorderColor = HudCyanDim,
                    focusedTextColor = HudText,
                    unfocusedTextColor = HudText,
                    cursorColor = HudCyan
                )
            )

            // ACTION BUTTONS

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Button(
                    onClick = {
                        val cmd = inputText.trim()
                        if (cmd.isNotEmpty()) {
                            onSavePreference("last_command", cmd)
                            onSendCommand(cmd)
                            inputText = ""
                        }
                    },
                    modifier = Modifier.weight(1.2f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HudCyan,
                        contentColor = HudBg
                    ),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("SEND", fontSize = 10.sp)
                }

                OutlinedButton(
                    onClick = onStartVoiceCommand,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, HudCyan),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("MIC", color = HudCyan, fontSize = 10.sp)
                }

                OutlinedButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onGenerateHologram(inputText.trim())
                        }
                    },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("HOLO", color = HudText, fontSize = 10.sp)
                }

                OutlinedButton(
                    onClick = onStopSpeech,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("MUTE", color = HudText, fontSize = 10.sp)
                }

                OutlinedButton(
                    onClick = { showMemoryDialog = true },
                    modifier = Modifier.weight(0.9f),
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("NOTE", color = HudMuted, fontSize = 10.sp)
                }

                OutlinedButton(
                    onClick = onClearChat,
                    modifier = Modifier.weight(0.9f),
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("CLR", color = HudMuted, fontSize = 10.sp)
                }
            }
        }
    }

    // API KEY DIALOG

    if (showKeysDialog) {
        KeysDialog(
            onDismiss = {
                showKeysDialog = false
            },
            onSave = { provider, key ->
                onSaveApiKey(provider, key)
                showKeysDialog = false
            }
        )
    }

    // MEMORY NOTE DIALOG

    if (showMemoryDialog) {
        MemoryNoteDialog(
            onDismiss = {
                showMemoryDialog = false
            },
            onSave = { note ->
                onSaveMemoryNote(note)
                showMemoryDialog = false
            }
        )
    }
}

// HUD CHIP BUTTON

@Composable
private fun HudChipButton(
    text: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(5.dp),
        color = if (active) HudCyan.copy(alpha = 0.15f)
        else HudPanel,
        border = BorderStroke(
            1.dp,
            if (active) HudCyan else HudCyanDim
        )
    ) {
        Text(
            text,
            color = if (active) HudCyan else HudMuted,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            modifier = Modifier.padding(
                horizontal = 9.dp,
                vertical = 7.dp
            )
        )
    }
}

// HUD METER

@Composable
private fun HudMeterRow(
    label: String,
    percentage: Int
) {
    val safePercentage = percentage.coerceIn(0, 100)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                color = HudMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp
            )

            Text(
                "$safePercentage%",
                color = HudText,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(HudCyanDim)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(safePercentage / 100f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(HudCyan)
            )
        }
    }
}

// API SETTINGS DIALOG

@Composable
private fun KeysDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var selectedProvider by remember { mutableStateOf("openrouter") }
    var apiKey by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    val providers = listOf(
        "openrouter" to "OpenRouter",
        "groq" to "Groq",
        "openai" to "OpenAI",
        "elevenlabs" to "ElevenLabs"
    )

    val selectedName = providers.first {
        it.first == selectedProvider
    }.second

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF091720),
        title = {
            Text(
                "API CONFIGURATION",
                color = HudCyan,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "SELECT PROVIDER",
                    color = HudMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )

                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, HudCyanDim)
                    ) {
                        Text(
                            selectedName,
                            color = HudText
                        )
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        providers.forEach { provider ->
                            DropdownMenuItem(
                                text = {
                                    Text(provider.second)
                                },
                                onClick = {
                                    selectedProvider = provider.first
                                    apiKey = ""
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("API Key")
                    },
                    placeholder = {
                        Text("Paste your API key")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudCyanDim,
                        focusedTextColor = HudText,
                        unfocusedTextColor = HudText,
                        focusedLabelColor = HudCyan,
                        unfocusedLabelColor = HudMuted,
                        cursorColor = HudCyan
                    )
                )

                Text(
                    "Your key is saved through Optimus's existing local memory manager. Never share it with anyone.",
                    color = HudMuted,
                    fontSize = 10.sp
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (apiKey.isNotBlank()) {
                        onSave(selectedProvider, apiKey.trim())
                    }
                },
                enabled = apiKey.isNotBlank()
            ) {
                Text(
                    "SAVE KEY",
                    color = HudCyan
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    "CANCEL",
                    color = HudMuted
                )
            }
        }
    )
}

// MEMORY NOTE DIALOG

@Composable
private fun MemoryNoteDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF091720),
        title = {
            Text(
                "OPTIMUS MEMORY",
                color = HudCyan,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Add a note to Optimus's memory.",
                    color = HudMuted,
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp),
                    placeholder = {
                        Text("Enter a memory note...")
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudCyanDim,
                        focusedTextColor = HudText,
                        unfocusedTextColor = HudText,
                        cursorColor = HudCyan
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (note.isNotBlank()) {
                        onSave(note.trim())
                    }
                },
                enabled = note.isNotBlank()
            ) {
                Text(
                    "SAVE NOTE",
                    color = HudCyan
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    "CANCEL",
                    color = HudMuted
                )
            }
        }
    )
}
