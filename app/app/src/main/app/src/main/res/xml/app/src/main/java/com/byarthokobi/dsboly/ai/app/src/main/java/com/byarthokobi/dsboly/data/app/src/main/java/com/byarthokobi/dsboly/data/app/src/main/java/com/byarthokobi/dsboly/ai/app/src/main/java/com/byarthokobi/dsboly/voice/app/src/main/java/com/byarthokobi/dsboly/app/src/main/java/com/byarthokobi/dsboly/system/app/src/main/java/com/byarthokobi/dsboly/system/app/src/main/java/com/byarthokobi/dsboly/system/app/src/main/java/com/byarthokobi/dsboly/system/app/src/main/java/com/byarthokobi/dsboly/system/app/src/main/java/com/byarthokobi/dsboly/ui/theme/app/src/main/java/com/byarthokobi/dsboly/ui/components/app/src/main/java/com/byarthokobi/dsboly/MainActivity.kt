package com.byarthokobi.dsboly

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import com.byarthokobi.dsboly.ai.GeminiBrainService
import com.byarthokobi.dsboly.data.ChatMessageEntity
import com.byarthokobi.dsboly.data.MemoryDatabase
import com.byarthokobi.dsboly.data.MemoryEntity
import com.byarthokobi.dsboly.data.UserPreferences
import com.byarthokobi.dsboly.system.AlwaysReadyService
import com.byarthokobi.dsboly.system.PhoneController
import com.byarthokobi.dsboly.ui.components.AnimatedBolyAvatar
import com.byarthokobi.dsboly.ui.theme.DSBolyTheme
import com.byarthokobi.dsboly.voice.DualVoiceTTSEngine
import com.byarthokobi.dsboly.voice.VoiceRecognizerManager
import kotlinx.coroutines.launch
import org.json.JSONObject

data class PendingSensitiveAction(
    val type: String, // "CALL" or "SMS"
    val displayName: String,
    val number: String,
    val extraMessage: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            val prefs = remember { UserPreferences(context) }
            val db = remember { MemoryDatabase.getDatabase(context).bolyDao() }
            val brain = remember { GeminiBrainService() }
            val phoneController = remember { PhoneController(context) }

            var isDarkMode by remember { mutableStateOf(prefs.isDarkMode) }
            var activePersona by remember { mutableStateOf(prefs.selectedVoice) }
            var currentTab by remember { mutableIntStateOf(0) } // 0: Home, 1: Memory, 2: Settings

            var isListening by remember { mutableStateOf(false) }
            var isSpeaking by remember { mutableStateOf(false) }
            var isThinking by remember { mutableStateOf(false) }
            var inputText by remember { mutableStateOf("") }
            var selectedImage by remember { mutableStateOf<Bitmap?>(null) }
            var pendingAction by remember { mutableStateOf<PendingSensitiveAction?>(null) }

            val chatList by db.getAllChats().collectAsState(initial = emptyList())
            val memoryList by db.getAllMemories().collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            val ttsEngine = remember {
                DualVoiceTTSEngine(context) { speaking -> isSpeaking = speaking }
            }

            DisposableEffect(Unit) {
                onDispose { ttsEngine.shutdown() }
            }

            // পারমিশন রিকোয়েস্ট লঞ্চার
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { }

            LaunchedEffect(Unit) {
                val perms = mutableListOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.SEND_SMS,
                    Manifest.permission.CAMERA
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    perms.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissionLauncher.launch(perms.toTypedArray())
            }

            // ছবি বাছাই করার লঞ্চার (ছবি বিশ্লেষণের জন্য)
            val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
                uri?.let {
                    selectedImage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, it))
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(contentResolver, it)
                    }
                }
            }

            fun handleUserQuery(queryText: String) {
                if (queryText.isBlank() && selectedImage == null) return
                val finalQuery = queryText.ifBlank { "এই ছবিটি বিশ্লেষণ করে বলো।" }
                val imageToSend = selectedImage
                selectedImage = null
                inputText = ""

                scope.launch {
                    db.insertChat(ChatMessageEntity(sender = "USER", message = finalQuery, voicePersona = activePersona))
                    isThinking = true

                    val memoriesStr = db.getMemoriesOnce().joinToString("\n") { "- ${it.fact}" }
                        .ifBlank { "এখনো কোনো বিশেষ স্মৃতি সংরক্ষিত নেই।" }

                    val result = brain.generateResponse(
                        apiKey = prefs.apiKey,
                        userMessage = finalQuery,
                        activeVoice = activePersona,
                        memories = memoriesStr,
                        recentChats = chatList,
                        attachedImage = imageToSend
                    )

                    isThinking = false
                    var finalReply = result.spokenText

                    // অ্যাকশন এক্সিকিউশন
                    result.actionJson?.let { action ->
                        val type = action.optString("type", "NONE")
                        val target = action.optString("target", "")
                        val extra = action.optString("extra", "")

                        when (type) {
                            "OPEN_APP" -> {
                                val status = phoneController.openApp(target)
                                finalReply += "\n($status)"
                            }
                            "FLASHLIGHT" -> {
                                val status = phoneController.toggleFlashlight(target.equals("ON", true))
                                finalReply += "\n($status)"
                            }
                            "VOLUME" -> {
                                val status = phoneController.controlVolume(target)
                                finalReply += "\n($status)"
                            }
                            "SET_ALARM" -> {
                                val status = phoneController.setAlarm(target, extra)
                                finalReply += "\n($status)"
                            }
                            "OPEN_SETTINGS" -> {
                                val status = phoneController.openSystemSettings(target)
                                finalReply += "\n($status)"
                            }
                            "SAVE_MEMORY" -> {
                                if (target.isNotBlank()) {
                                    db.insertMemory(MemoryEntity(fact = target))
                                }
                            }
                            "MAKE_CALL" -> {
                                val resolved = phoneController.resolveContactNumber(target)
                                if (resolved != null) {
                                    pendingAction = PendingSensitiveAction("CALL", resolved.first, resolved.second)
                                } else {
                                    finalReply = "দুঃখিত, কন্টাক্ট লিস্টে $target খুঁজে পাওয়া যায়নি।"
                                }
                            }
                            "SEND_SMS" -> {
                                val resolved = phoneController.resolveContactNumber(target)
                                if (resolved != null) {
                                    pendingAction = PendingSensitiveAction("SMS", resolved.first, resolved.second, extra)
                                } else {
                                    finalReply = "দুঃখিত, $target-এর নম্বর খুঁজে পাওয়া যায়নি।"
                                }
                            }
                        }
                    }

                    db.insertChat(ChatMessageEntity(sender = "BOLY", message = finalReply, voicePersona = activePersona))
                    ttsEngine.speak(finalReply, activePersona)
                }
            }

            val voiceRecognizer = remember {
                VoiceRecognizerManager(
                    context = context,
                    onResult = { spokenText -> handleUserQuery(spokenText) },
                    onListeningState = { listening -> isListening = listening },
                    onRmsChangedCallback = {},
                    onErrorCallback = { err ->
                        scope.launch {
                            db.insertChat(ChatMessageEntity(sender = "BOLY", message = err, voicePersona = activePersona))
                        }
                    }
                )
            }

            DSBolyTheme(darkTheme = isDarkMode) {
                Scaffold(
                    topBar = {
                        @OptIn(ExperimentalMaterial3Api::class)
                        TopAppBar(
                            title = {
                                Column {
                                    Text("ᴰˢ⸙B〄LY", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                                    Text("Personal AI Assistant", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            },
                            actions = {
                                // সুমাইয়া / আতিক কুইক সুইচ
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        activePersona = if (activePersona == "সুমাইয়া") "আতিক" else "সুমাইয়া"
                                        prefs.selectedVoice = activePersona
                                        ttsEngine.applyPersonaVoice(activePersona)
                                    },
                                    label = { Text(activePersona) }
                                )
                                IconButton(onClick = {
                                    isDarkMode = !isDarkMode
                                    prefs.isDarkMode = isDarkMode
                                }) {
                                    Icon(
                                        if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "Theme"
                                    )
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
                                icon = { Icon(Icons.Default.Mic, contentDescription = "Assistant") },
                                label = { Text("Assistant") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1 },
                                icon = { Icon(Icons.Default.Psychology, contentDescription = "Memory") },
                                label = { Text("Memory") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                label = { Text("Settings") }
                            )
                        }
                    }
                ) { paddingValues ->
                    Box(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
                        when (currentTab) {
                            0 -> AssistantHomeScreen(
                                chatList = chatList,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                isThinking = isThinking,
                                activePersona = activePersona,
                                inputText = inputText,
                                hasImage = selectedImage != null,
                                onInputChange = { inputText = it },
                                onSendClick = { handleUserQuery(inputText) },
                                onMicClick = {
                                    if (isSpeaking) ttsEngine.stop()
                                    if (isListening) voiceRecognizer.stopListening()
                                    else voiceRecognizer.startListening()
                                },
                                onAttachImage = { imagePicker.launch("image/*") }
                            )
                            1 -> MemoryScreen(
                                memories = memoryList,
                                onDeleteMemory = { scope.launch { db.deleteMemory(it) } },
                                onClearChats = { scope.launch { db.clearChats() } }
                            )
                            2 -> SettingsScreen(
                                prefs = prefs,
                                activePersona = activePersona,
                                onPersonaChange = {
                                    activePersona = it
                                    prefs.selectedVoice = it
                                    ttsEngine.applyPersonaVoice(it)
                                }
                            )
                        }

                        // সংবেদনশীল কাজের আগে নিশ্চিতকরণ ডায়ালগ (Call / SMS)
                        pendingAction?.let { action ->
                            AlertDialog(
                                onDismissRequest = { pendingAction = null },
                                title = { Text("নিশ্চিতকরণ প্রয়োজন") },
                                text = {
                                    Text(
                                        if (action.type == "CALL")
                                            "আপনি কি ${action.displayName} (${action.number})-কে কল করতে চান?"
                                        else
                                            "আপনি কি ${action.displayName} (${action.number})-কে এই মেসেজ পাঠাতে চান?\n\"${action.extraMessage}\""
                                    )
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        val res = if (action.type == "CALL") {
                                            phoneController.executeCall(action.number)
                                        } else {
                                            phoneController.executeSms(action.number, action.extraMessage)
                                        }
                                        ttsEngine.speak(res, activePersona)
                                        pendingAction = null
                                    }) { Text("হ্যাঁ, নিশ্চিত") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingAction = null }) { Text("বাতিল") }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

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
        // উপরের অংশে AI Avatar ও Voice Wave
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedBolyAvatar(isListening, isSpeaking, activePersona)
        }

        if (isThinking) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }

        // চ্যাট হিস্ট্রি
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
                                    text = "ᴰˢ⸙B〄LY (${chat.voicePersona})",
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

        // নিচের কন্ট্রোল বার (Text Input + Image + Big Mic Button)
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
                placeholder = { Text("লিখুন বা মাইকে বলুন...")
