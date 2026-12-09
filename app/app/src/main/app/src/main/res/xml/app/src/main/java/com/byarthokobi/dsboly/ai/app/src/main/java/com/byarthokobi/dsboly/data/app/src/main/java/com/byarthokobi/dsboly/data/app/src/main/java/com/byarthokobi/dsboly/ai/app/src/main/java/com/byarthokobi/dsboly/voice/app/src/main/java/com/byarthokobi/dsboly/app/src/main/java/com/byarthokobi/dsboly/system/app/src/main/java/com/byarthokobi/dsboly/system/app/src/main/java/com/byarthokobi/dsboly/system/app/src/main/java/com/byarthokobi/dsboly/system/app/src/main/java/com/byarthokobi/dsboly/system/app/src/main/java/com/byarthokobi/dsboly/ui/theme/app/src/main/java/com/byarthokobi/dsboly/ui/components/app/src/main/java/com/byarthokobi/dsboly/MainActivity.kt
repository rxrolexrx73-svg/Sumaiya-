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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

data class PendingSensitiveAction(
    val type: String, // "CALL" or "SMS"
    val displayName: String,
    val number: String,
    val extraMessage: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContent {
                val context = LocalContext.current
                val prefs = remember { UserPreferences(context) }
                val dao = remember {
                    try {
                        MemoryDatabase.getDatabase(context).bolyDao()
                    } catch (_: Exception) {
                        null
                    }
                }
                val brain = remember {
                    try {
                        GeminiBrainService()
                    } catch (_: Exception) {
                        null
                    }
                }
                val phoneController = remember {
                    try {
                        PhoneController(context)
                    } catch (_: Exception) {
                        null
                    }
                }

                var isDarkMode by remember { mutableStateOf(prefs.isDarkMode) }
                var activePersona by remember { mutableStateOf(prefs.selectedVoice) }
                var currentTab by remember { mutableIntStateOf(0) } // 0: Home, 1: Memory, 2: Settings

                var isListening by remember { mutableStateOf(false) }
                var isSpeaking by remember { mutableStateOf(false) }
                var isThinking by remember { mutableStateOf(false) }
                var inputText by remember { mutableStateOf("") }
                var selectedImage by remember { mutableStateOf<Bitmap?>(null) }
                var pendingAction by remember { mutableStateOf<PendingSensitiveAction?>(null) }
                var statusBanner by remember { mutableStateOf<String?>(null) }

                val chatList by remember(dao) {
                    dao?.getAllChats() ?: flowOf(emptyList())
                }.collectAsState(initial = emptyList())

                val memoryList by remember(dao) {
                    dao?.getAllMemories() ?: flowOf(emptyList())
                }.collectAsState(initial = emptyList())

                val scope = rememberCoroutineScope()

                val ttsEngine = remember {
                    DualVoiceTTSEngine(context) { speaking -> isSpeaking = speaking }
                }

                DisposableEffect(Unit) {
                    onDispose { ttsEngine.shutdown() }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { }

                LaunchedEffect(Unit) {
                    try {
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
                    } catch (_: Exception) {
                    }
                }

                val imagePicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetContent()
                ) { uri: Uri? ->
                    uri?.let {
                        try {
                            selectedImage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                ImageDecoder.decodeBitmap(
                                    ImageDecoder.createSource(contentResolver, it)
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                MediaStore.Images.Media.getBitmap(contentResolver, it)
                            }
                        } catch (_: Exception) {
                            statusBanner = "ছবি লোড করা যায়নি।"
                        }
                    }
                }

                fun handleUserQuery(queryText: String) {
                    if (queryText.isBlank() && selectedImage == null) return
                    val finalQuery = queryText.ifBlank { "এই ছবিটি বিশ্লেষণ করে বলো।" }
                    val imageToSend = selectedImage
                    selectedImage = null
                    inputText = ""
                    statusBanner = null

                    scope.launch {
                        try {
                            dao?.insertChat(
                                ChatMessageEntity(
                                    sender = "USER",
                                    message = finalQuery,
                                    voicePersona = activePersona
                                )
                            )
                            isThinking = true

                            val memoriesStr = try {
                                dao?.getMemoriesOnce()?.joinToString("\n") { "- ${it.fact}" }
                                    .orEmpty()
                                    .ifBlank { "এখনো কোনো বিশেষ স্মৃতি সংরক্ষিত নেই।" }
                            } catch (_: Exception) {
                                "এখনো কোনো বিশেষ স্মৃতি সংরক্ষিত নেই।"
                            }

                            val aiBrain = brain
                            if (aiBrain == null) {
                                isThinking = false
                                statusBanner = "AI ইঞ্জিন প্রস্তুত নয়।"
                                return@launch
                            }

                            val result = aiBrain.generateResponse(
                                apiKey = prefs.apiKey,
                                userMessage = finalQuery,
                                activeVoice = activePersona,
                                memories = memoriesStr,
                                recentChats = chatList,
                                attachedImage = imageToSend
                            )

                            isThinking = false
                            var finalReply = result.spokenText

                            result.actionJson?.let { action ->
                                val type = action.optString("type", "NONE")
                                val target = action.optString("target", "")
                                val extra = action.optString("extra", "")

                                when (type) {
                                    "OPEN_APP" -> {
                                        val status = phoneController?.openApp(target) ?: "অ্যাপ খোলা যায়নি"
                                        finalReply += "\n($status)"
                                    }
                                    "FLASHLIGHT" -> {
                                        val status = phoneController?.toggleFlashlight(
                                            target.equals("ON", true)
                                        ) ?: "ফ্ল্যাশলাইট নিয়ন্ত্রণ করা যায়নি"
                                        finalReply += "\n($status)"
                                    }
                                    "VOLUME" -> {
                                        val status = phoneController?.controlVolume(target)
                                            ?: "ভলিউম নিয়ন্ত্রণ করা যায়নি"
                                        finalReply += "\n($status)"
                                    }
                                    "SET_ALARM" -> {
                                        val status = phoneController?.setAlarm(target, extra)
                                            ?: "অ্যালার্ম সেট করা যায়নি"
                                        finalReply += "\n($status)"
                                    }
                                    "OPEN_SETTINGS" -> {
                                        val status = phoneController?.openSystemSettings(target)
                                            ?: "সেটিংস খোলা যায়নি"
                                        finalReply += "\n($status)"
                                    }
                                    "SAVE_MEMORY" -> {
                                        if (target.isNotBlank()) {
                                            dao?.insertMemory(MemoryEntity(fact = target))
                                        }
                                    }
                                    "MAKE_CALL" -> {
                                        val resolved = phoneController?.resolveContactNumber(target)
                                        if (resolved != null) {
                                            pendingAction = PendingSensitiveAction(
                                                "CALL",
                                                resolved.first,
                                                resolved.second
                                            )
                                        } else {
                                            finalReply = "দুঃখিত, কন্টাক্ট লিস্টে $target খুঁজে পাওয়া যায়নি।"
                                        }
                                    }
                                    "SEND_SMS" -> {
                                        val resolved = phoneController?.resolveContactNumber(target)
                                        if (resolved != null) {
                                            pendingAction = PendingSensitiveAction(
                                                "SMS",
                                                resolved.first,
                                                resolved.second,
                                                extra
                                            )
                                        } else {
                                            finalReply = "দুঃখিত, $target-এর নম্বর খুঁজে পাওয়া যায়নি।"
                                        }
                                    }
                                }
                            }

                            dao?.insertChat(
                                ChatMessageEntity(
                                    sender = "BOLY",
                                    message = finalReply,
                                    voicePersona = activePersona
                                )
                            )
                            ttsEngine.speak(finalReply, activePersona)
                        } catch (_: Exception) {
                            isThinking = false
                            statusBanner = "অনুরোধটি সম্পন্ন করতে সমস্যা হয়েছে।"
                        }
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
                                try {
                                    dao?.insertChat(
                                        ChatMessageEntity(
                                            sender = "BOLY",
                                            message = err,
                                            voicePersona = activePersona
                                        )
                                    )
                                } catch (_: Exception) {
                                    statusBanner = err
                                }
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
                                        Text(
                                            "ᴰˢ⸙B㄄LY",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 22.sp
                                        )
                                        Text(
                                            "Personal AI Assistant",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                actions = {
                                    FilterChip(
                                        selected = true,
                                        onClick = {
                                            activePersona =
                                                if (activePersona == "সুমাইয়া") "আতিক" else "সুমাইয়া"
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
                            Column(modifier = Modifier.fillMaxSize()) {
                                statusBanner?.let { banner ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = banner,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                            onAttachImage = {
                                                try {
                                                    imagePicker.launch("image/*")
                                                } catch (_: Exception) {
                                                    statusBanner = "গ্যালারি খোলা যায়নি।"
                                                }
                                            }
                                        )
                                        1 -> MemoryScreen(
                                            memories = memoryList,
                                            onDeleteMemory = {
                                                scope.launch {
                                                    try {
                                                        dao?.deleteMemory(it)
                                                    } catch (_: Exception) {
                                                    }
                                                }
                                            },
                                            onClearChats = {
                                                scope.launch {
                                                    try {
                                                        dao?.clearChats()
                                                    } catch (_: Exception) {
                                                    }
                                                }
                                            }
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
                                }
                            }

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
                                            try {
                                                val res = if (action.type == "CALL") {
                                                    phoneController?.executeCall(action.number) ?: "কল করা যায়নি।"
                                                } else {
                                                    phoneController?.executeSms(action.number, action.extraMessage)
                                                        ?: "SMS পাঠানো যায়নি।"
                                                }
                                                ttsEngine.speak(res, activePersona)
                                            } catch (_: Exception) {
                                            } finally {
                                                pendingAction = null
                                            }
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
        } catch (_: Exception) {
            finish()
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
        if (savedToast) Text("API Key নিরাপদে সংরক্ষিত হয়েছে!", color = Color(0xFF00C853))

        HorizontalDivider(),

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
