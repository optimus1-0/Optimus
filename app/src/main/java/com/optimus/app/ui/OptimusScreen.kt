package com.optimus.app.ui

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.io.File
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
    var holoLoadFailed by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.hologramUrl) {
        holoLoadFailed = false
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val timeMain = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val timeSec = remember(nowMillis) {
        SimpleDateFormat("ss", Locale.getDefault()).format(Date(nowMillis))
    }
    val dateLabel = remember(nowMillis) {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date(nowMillis)).uppercase()
    }

    val memUsagePct = remember(nowMillis / 3000L) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(info)
        if (info.totalMem > 0L) {
            (((info.totalMem - info.availMem) * 100L) / info.totalMem).toInt().coerceIn(0, 100)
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
            tween(if (uiState.isBusy || uiState.isListening) 3000 else 14000, easing = LinearEasing)
        ),
        label = "outer_rotation"
    )
    val innerAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            tween(if (uiState.isBusy || uiState.isListening) 2200 else 10000, easing = LinearEasing)
        ),
        label = "inner_rotation"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HudBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 36.dp.toPx()
            val gridColor = Color(0xFF0A1D29)
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "O.P.T.I.M.U.S.",
                    color = HudCyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 3.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudChipButton(
                        text = if (uiState.isWakeWordEnabled) "WAKE ON" else "WAKE OFF",
                        active = uiState.isWakeWordEnabled,
                        onClick = { onToggleWakeService(!uiState.isWakeWordEnabled) }
                    )
                    HudChipButton(
                        text = "KEYS",
                        active = false,
                        onClick = { showKeysDialog = true }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = timeMain,
                            color = HudText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Light
                        )
                        Text(
                            text = timeSec,
                            color = HudCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                        )
                    }
                    Text(
                        text = dateLabel,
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
                        text = "• SYSTEM STATUS",
                        color = HudCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                    HudMeterRow(label = "MEMORY", pct = memUsagePct)
                    HudMeterRow(label = "VOICE", pct = if (uiState.isListening) 95 else 40)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "UP ${uptimeHours}h ${uptimeMins}m",
                            color = HudText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp
                        )
                        Text(
                            text = uiState.statusText,
                            color = if (uiState.errorMessage != null) HudDanger else HudCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .clip(CircleShape)
                        .clickable { onStartVoiceCommand() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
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
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor.copy(alpha = 0.65f),
                            startAngle = innerAngle,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(14.dp.toPx(), 14.dp.toPx()),
                            size = Size(size.width - 28.dp.toPx(), size.height - 28.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "O.P.T.I.M.U.S.",
                            color = HudText,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 2.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when {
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

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = HudPanel,
                    border = BorderStroke(1.dp, if (uiState.errorMessage != null) HudDanger else HudCyanDim)
                ) {
                    Text(
                        text = "◆  ${uiState.statusText}",
                        color = if (uiState.errorMessage != null) HudDanger else HudText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = HudDanger,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            uiState.hologramUrl?.let { holoSource ->
                val modelData: Any = if (holoSource.startsWith("/")) File(holoSource) else holoSource
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HudPanel)
                        .border(1.dp, HudCyanDim, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (holoLoadFailed) {
                        Text(
                            text = "HOLOGRAM FEED UNAVAILABLE — RETRY OR CHECK NETWORK",
                            color = HudMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    } else {
                        AsyncImage(
                            model = modelData,
                            contentDescription = "Hologram projection",
                            contentScale = ContentScale.Crop,
                            onError = { holoLoadFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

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
                            text = "SYSTEM ONLINE. Tap the core or MIC to speak, or type a command below.",
                            color = HudMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    items(uiState.messages) { msg ->
                        Column {
                            Text(
                                text = if (msg.isUser) "OPERATOR" else "OPTIMUS",
                                color = if (msg.isUser) HudMuted else HudCyan,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = msg.text,
                                color = HudText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = "Ask anything or describe a hologram...",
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val btnPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                Button(
                    onClick = {
                        val cmd = inputText.trim()
                        if (cmd.isNotEmpty()) {
                            onSavePreference("last_command", cmd)
                            onSendCommand(cmd)
                            inputText = ""
                        }
                    },
                    contentPadding = btnPadding,
                    colors = ButtonDefaults.buttonColors(containerColor = HudCyan, contentColor = HudBg),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("SEND", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onStartVoiceCommand,
                    contentPadding = btnPadding,
                    border = BorderStroke(1.dp, HudCyan),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("MIC", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = HudCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = {
                        val prompt = inputText.trim().ifEmpty { "arc reactor core" }
                        onGenerateHologram(prompt)
                    },
                    contentPadding = btnPadding,
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("HOLO", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = HudText, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onStopSpeech,
                    contentPadding = btnPadding,
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("MUTE", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = HudText, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { showMemoryDialog = true },
                    contentPadding = btnPadding,
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("NOTE", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = HudMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onClearChat,
                    contentPadding = btnPadding,
                    border = BorderStroke(1.dp, HudCyanDim),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("CLR", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = HudMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }
    }

    if (showKeysDialog) {
        KeysDialog(
            onDismiss = { showKeysDialog = false },
            onSave = { aiKey, voiceKey ->
                if (aiKey.isNotBlank()) {
                    val provider = when {
                        aiKey.startsWith("sk-or-v1-") -> "openrouter"
                        aiKey.startsWith("gsk_") -> "groq"
                        else -> "openai"
                    }
                    onSaveApiKey(provider, aiKey)
                    onSaveApiKey("openai", aiKey)
                }
                if (voiceKey.isNotBlank()) {
                    onSaveApiKey("elevenlabs", voiceKey)
                }
                onSavePreference("keys_updated", System.currentTimeMillis().toString())
                showKeysDialog = false
            }
        )
    }

    if (showMemoryDialog) {
        MemoryNoteDialog(
            onDismiss = { showMemoryDialog = false },
            onSave = { note ->
                onSaveMemoryNote(note)
                showMemoryDialog = false
            }
        )
    }
}

@Composable
private fun HudChipButton(text: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(6.dp),
        color = if (active) HudCyan.copy(alpha = 0.2f) else HudPanel,
        border = BorderStroke(1.dp, if (active) HudCyan else HudCyanDim)
    ) {
        Text(
            text = text,
            color = if (active) HudCyan else HudText,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun HudMeterRow(label: String, pct: Int) {
    val clamped = pct.coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = HudMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
            Text("$clamped%", color = HudText, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF0E2936))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped / 100f)
                    .height(4.dp)
                    .background(HudCyan)
            )
        }
    }
}

@Composable
private fun KeysDialog(
    onDismiss: () -> Unit,
    onSave: (aiKey: String, voiceKey: String) -> Unit
) {
    var aiKey by remember { mutableStateOf("") }
    var voiceKey by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF07131C),
        title = {
            Text("API KEYS", color = HudCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = aiKey,
                    onValueChange = { aiKey = it },
                    label = { Text("AI Key (OpenRouter / Groq / OpenAI)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudCyanDim,
                        focusedTextColor = HudText,
                        unfocusedTextColor = HudText
                    )
                )
                OutlinedTextField(
                    value = voiceKey,
                    onValueChange = { voiceKey = it },
                    label = { Text("ElevenLabs Voice Key (sk_...)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudCyanDim,
                        focusedTextColor = HudText,
                        unfocusedTextColor = HudText
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(aiKey.trim(), voiceKey.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = HudCyan, contentColor = HudBg)
            ) {
                Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = HudMuted, fontFamily = FontFamily.Monospace)
            }
        }
    )
}

@Composable
private fun MemoryNoteDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF07131C),
        title = {
            Text("MEMORY NOTE", color = HudCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Save operator note", fontSize = 11.sp) },
                singleLine = false,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HudCyan,
                    unfocusedBorderColor = HudCyanDim,
                    focusedTextColor = HudText,
                    unfocusedTextColor = HudText
                )
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(note.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = HudCyan, contentColor = HudBg)
            ) {
                Text("SAVE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = HudMuted, fontFamily = FontFamily.Monospace)
            }
        }
    )
}
