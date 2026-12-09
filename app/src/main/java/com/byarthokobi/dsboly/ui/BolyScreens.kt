package com.byarthokobi.dsboly.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.byarthokobi.dsboly.data.ChatMessageEntity
import com.byarthokobi.dsboly.data.MemoryEntity
import com.byarthokobi.dsboly.data.UserPreferences
import com.byarthokobi.dsboly.system.AlwaysReadyService
import com.byarthokobi.dsboly.ui.components.AnimatedBolyAvatar

@Composable
fun AssistantHomeScreen(
    chatList: List<ChatMessageEntity>,
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    activePersona: String,
    inputText: String,
    hasImage: Boolean,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onMicClick: () -> Unit,
    onAttachImage: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedBolyAvatar(isListening, isSpeaking, activePersona)
        }

        if (isThinking) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chatList) { chat ->
                val isUser = chat.sender == "USER"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.widthIn(max = 290.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (!isUser) {
                                Text(
                                    text = "ᴰˢ⸙B㄄LY (${chat.voicePersona})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = chat.message,
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onAttachImage) {
                Icon(
                    Icons.Default.Image,
                    contentDescription = "Attach Image",
                    tint = if (hasImage) Color.Green else MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = { Text("লিখুন বা মাইকে বলুন...") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.width(6.dp))

            if (inputText.isNotBlank() || hasImage) {
                IconButton(
                    onClick = onSendClick,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            } else {
                FloatingActionButton(
                    onClick = onMicClick,
                    containerColor = if (isListening) Color.Red else MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                ) {
                    Icon(
                        if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = "Microphone",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun MemoryScreen(
    memories: List<MemoryEntity>,
    onDeleteMemory: (MemoryEntity) -> Unit,
    onClearChats: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("সংরক্ষিত স্মৃতি (Memory)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedButton(onClick = onClearChats) {
                Text("চ্যাট মুছুন")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (memories.isEmpty()) {
            Text("এখনো কোনো স্মৃতি জমা নেই। কথা বলার সময় বলুন: 'মনে রেখো আমি কফি ভালোবাসি'।")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(memories) { mem ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(mem.fact, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteMemory(mem) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    activePersona: String,
    onPersonaChange: (String) -> Unit
) {
    val context = LocalContext.current
    var apiKeyInput by remember { mutableStateOf(prefs.apiKey) }
    var alwaysReady by remember { mutableStateOf(prefs.isAlwaysReadyEnabled) }
    var savedToast by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("ভয়েস পার্সোনালিটি নির্বাচন", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChip(
                selected = activePersona == "সুমাইয়া",
                onClick = { onPersonaChange("সুমাইয়া") },
                label = { Text("সুমাইয়া (নারী কণ্ঠ)") }
            )
            FilterChip(
                selected = activePersona == "আতিক",
                onClick = { onPersonaChange("আতিক") },
                label = { Text("আতিক (পুরুষ কণ্ঠ)") }
            )
        }

        HorizontalDivider()

        Text("AI Brain API Key (Google Gemini)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it },
            label = { Text("AIzaSy...") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(onClick = {
            prefs.apiKey = apiKeyInput
            savedToast = true
        }) {
            Text("API Key সংরক্ষণ করুন")
        }
        if (savedToast) {
            Text("API Key নিরাপদে সংরক্ষিত হয়েছে!", color = Color(0xFF00C853))
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Always Ready ব্যাকগ্রাউন্ড সার্ভিস", fontWeight = FontWeight.Bold)
                Text("ফোন রিস্টার্ট হলেও ব্যাকগ্রাউন্ডে প্রস্তুত থাকবে", fontSize = 12.sp)
            }
            Switch(
                checked = alwaysReady,
                onCheckedChange = { enabled ->
                    try {
                        alwaysReady = enabled
                        prefs.isAlwaysReadyEnabled = enabled
                        val intent = Intent(context, AlwaysReadyService::class.java)
                        if (enabled) ContextCompat.startForegroundService(context, intent)
                        else context.stopService(intent)
                    } catch (_: Exception) {
                    }
                }
            )
        }

        OutlinedButton(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (_: Exception) {
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Accessibility Service চালু করুন")
        }

        OutlinedButton(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Exception) {
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Notification পড়ার অনুমতি দিন")
        }
    }
}
