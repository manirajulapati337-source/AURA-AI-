package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatThreadEntity
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Observe flows from ViewModel
    val isAuth by viewModel.isUserAuthenticated.collectAsState()
    val userProfile by viewModel.currentUserProfile.collectAsState()
    val authError by viewModel.authError.collectAsState()

    val threads by viewModel.threadsList.collectAsState()
    val activeThreadId by viewModel.currentThreadId.collectAsState()

    val messages by viewModel.messages.collectAsState()
    val streamingText by viewModel.streamingText.collectAsState()

    val inputText by viewModel.inputText.collectAsState()
    val isThinking by viewModel.isThinking.collectAsState()

    // Capability toggles
    val isImageGenMode by viewModel.isImageGenerationMode.collectAsState()
    val isAutoSpeakEnabled by viewModel.isAutoSpeakEnabled.collectAsState()
    val isTtsActive by viewModel.isTtsActive.collectAsState()

    // Attachments
    val attachedFileName by viewModel.attachedFileName.collectAsState()
    val attachedDocText by viewModel.attachedDocText.collectAsState()
    val attachedImageBase64 by viewModel.attachedImageBase64.collectAsState()

    // Voice recognition states
    val isRecording by viewModel.isRecording.collectAsState()
    val micAmplitude by viewModel.micAmplitude.collectAsState()
    val speechError by viewModel.speechError.collectAsState()

    var isSettingsOpen by remember { mutableStateOf(false) }
    var isAttachmentChooserOpen by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = getFileName(context, uri)
            val base64 = uriToBase64(context, uri)
            if (base64 != null) {
                viewModel.attachImage(base64, name)
            } else {
                Toast.makeText(context, "Could not load image. Ensure it is a valid format.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = getFileName(context, uri)
            val text = readTextFromUri(context, uri)
            viewModel.attachDocument(text, name)
        }
    }

    // Dialog state for thread operations
    var threadToRename by remember { mutableStateOf<ChatThreadEntity?>(null) }
    var renameInputTitle by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }

    var threadToCreateTitle by remember { mutableStateOf("") }
    var showCreateThreadDialog by remember { mutableStateOf(false) }

    // Account Customization dialog state
    var showAccountCustomizer by remember { mutableStateOf(false) }
    var customizeName by remember { mutableStateOf("") }
    var customizeBio by remember { mutableStateOf("") }
    var customizeMobile by remember { mutableStateOf("") }
    var customizeContactEmail by remember { mutableStateOf("") }

    // State-retained input debouncers to solve emulator/stream double keystroke duplication
    val promptDebouncer = rememberInputDebouncer()
    val threadRenameDebouncer = rememberInputDebouncer()
    val threadCreateDebouncer = rememberInputDebouncer()
    val customizeNameDebouncer = rememberInputDebouncer()
    val customizeBioDebouncer = rememberInputDebouncer()
    val customizeMobileDebouncer = rememberInputDebouncer()
    val customizeContactEmailDebouncer = rememberInputDebouncer()

    var localInputText by remember { mutableStateOf("") }
    LaunchedEffect(inputText) {
        if (inputText != localInputText) {
            localInputText = inputText
        }
    }

    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    // Speech Audio permission
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            Toast.makeText(context, "Microphone access granted!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Speech recognition requires microphone permission.", Toast.LENGTH_LONG).show()
        }
    }

    // Auto-scroll list to bottom when messages list, thinking state, or streaming text changes
    LaunchedEffect(messages.size, isThinking, streamingText) {
        val totalItems = messages.size + (if (streamingText != null) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    // Auto-populate custom account details when Dialog gets opened
    LaunchedEffect(showAccountCustomizer, userProfile) {
        if (showAccountCustomizer) {
            customizeName = userProfile?.displayName ?: ""
            customizeBio = userProfile?.profileBio ?: ""
            customizeMobile = userProfile?.mobileNumber ?: ""
            customizeContactEmail = userProfile?.contactEmail ?: ""
        }
    }

    // Trigger error alerts
    LaunchedEffect(speechError) {
        speechError?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
        }
    }

    // AUTH LAYER WRAPPER
    if (!isAuth) {
        LoginScreenOverlay(viewModel = viewModel, authError = authError)
        return
    }

    // AUTHENTICATED CHAT CONTAINER WITH MODAL DRAWER
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = ImmersiveBg,
                drawerTonalElevation = 4.dp,
                modifier = Modifier.width(320.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ImmersiveBg)
                        .padding(16.dp)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    // Signed-In User Profile details
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ImmersiveSecondary)
                            .clickable { showAccountCustomizer = true }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ImmersivePrimary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (userProfile?.displayName?.take(1) ?: "U").uppercase(),
                                color = ImmersivePrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.displayName ?: "Explorer User",
                                color = ImmersiveText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = userProfile?.profileBio ?: "Digital sandbox",
                                color = ImmersiveTextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!userProfile?.mobileNumber.isNullOrBlank()) {
                                Text(
                                    text = "Mobile: ${userProfile?.mobileNumber}",
                                    color = ImmersiveTextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!userProfile?.contactEmail.isNullOrBlank()) {
                                Text(
                                    text = "Email: ${userProfile?.contactEmail}",
                                    color = ImmersiveTextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Queries: ${userProfile?.usageCount ?: 0}",
                                color = ImmersivePrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { viewModel.logout() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Logout,
                                contentDescription = "Sign Out",
                                tint = Color.Red.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { showAccountCustomizer = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .testTag("my_account_button"),
                        border = BorderStroke(1.dp, ImmersivePrimary.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ImmersivePrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "My Account Details",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "My Account Details",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Discussions list heading
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "DISCUSSION CHANNELS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.2.sp
                        )
                        IconButton(
                            onClick = {
                                threadToCreateTitle = ""
                                showCreateThreadDialog = true
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "New chat thread",
                                tint = ImmersivePrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // List of saved threads
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(threads) { thread ->
                            val isActive = thread.id == activeThreadId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isActive) ImmersivePrimary.copy(alpha = 0.15f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (isActive) ImmersivePrimary else ImmersiveBotBorder.copy(alpha = 0.3f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        viewModel.selectThread(thread.id)
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isActive) Icons.Default.ChatBubble else Icons.Default.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = if (isActive) ImmersivePrimary else ImmersiveTextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = thread.title,
                                    color = if (isActive) ImmersiveText else ImmersiveTextMuted,
                                    fontSize = 13.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // Thread Actions
                                IconButton(
                                    onClick = {
                                        threadToRename = thread
                                        renameInputTitle = thread.title
                                        showRenameDialog = true
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Rename thread banner",
                                        tint = ImmersiveTextMuted.copy(alpha = 0.6f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { viewModel.deleteThread(thread.id) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Thread permanently",
                                        tint = Color.Red.copy(alpha = 0.5f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ImmersiveBg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                // APP TOP HEADER BAR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(ImmersiveBg)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Open Threads Drawer hamburger selection icon
                    IconButton(
                        onClick = { scope.launch { drawerState.open() } },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ImmersiveSecondary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Open Channels Menu",
                            tint = ImmersivePrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(8.dp),
                                shape = CircleShape,
                                color = if (isTtsActive) Color(0xFF10B981) else ImmersivePrimary
                            ) {}
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "AURA SMART COGNITIVE",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ImmersiveText,
                                letterSpacing = 1.sp
                            )
                        }
                        Text(
                            text = if (isImageGenMode) "Image Builder mode active" else "Real-time streaming active",
                            fontSize = 11.sp,
                            color = ImmersiveTextMuted
                        )
                    }

                    // Open Setting Overlay Dashboard gear selection icon
                    IconButton(
                        onClick = { isSettingsOpen = true },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ImmersiveSecondary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "AI Persona dashboard settings",
                            tint = ImmersivePrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // TTS spoken auto-read toggle
                    IconButton(
                        onClick = { viewModel.toggleAutoSpeak() },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isAutoSpeakEnabled) ImmersivePrimary.copy(alpha = 0.2f) else ImmersiveSecondary)
                    ) {
                        Icon(
                            imageVector = if (isAutoSpeakEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Speaker toggle",
                            tint = if (isAutoSpeakEnabled) ImmersivePrimary else ImmersiveTextMuted
                        )
                    }
                }

                Divider(
                    color = ImmersiveBotBorder.copy(alpha = 0.5f),
                    thickness = 1.dp
                )

                // CENTRAL DISPLAY CHAT VIEWS
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty() && streamingText.isNullOrEmpty()) {
                        // Empty introduction context panel
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(160.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(Color.White)
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.aura_brain_vector),
                                        contentDescription = "Aura logo banner description",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(
                                    text = "Welcome to Aura, ${userProfile?.displayName ?: "Explorer"}!",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ImmersiveText,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "This channel tracks custom memories, allows multimodal image/doc uploads, creates AI images in Image mode, and streams chat inputs real-time.",
                                    fontSize = 14.sp,
                                    color = ImmersiveTextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.widthIn(max = 290.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))

                                Card(
                                    onClick = { viewModel.setInputText("My name is ${userProfile?.displayName ?: "Dave"}. I like astronomy games!") },
                                    colors = CardDefaults.cardColors(containerColor = ImmersiveSecondary),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "\"Write facts into Aura Memory...\"",
                                        fontSize = 12.sp,
                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                        color = ImmersivePrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(messages) { message ->
                                ChatBubbleRow(
                                    message = message,
                                    onVoiceSpeak = { viewModel.speak(message.text) },
                                    onVoiceStop = { viewModel.stopSpeaking() },
                                    isCurrentlySpeaking = isTtsActive
                                )
                            }

                            // Dynamic Real-time Word-by-Word Streaming Bubble
                            if (streamingText != null) {
                                item {
                                    ChatBubbleRow(
                                        message = ChatMessageEntity(
                                            id = 99999,
                                            threadId = activeThreadId ?: -1,
                                            role = "model",
                                            text = streamingText!!
                                        ),
                                        onVoiceSpeak = {},
                                        onVoiceStop = {},
                                        isCurrentlySpeaking = false
                                    )
                                }
                            }

                            if (isThinking) {
                                item {
                                    ThinkingRowIndicator()
                                }
                            }
                        }
                    }
                }

                // COMPOSER INTERFACE BOARD FOOTER
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ImmersiveFooterBg)
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Attached media indicator row
                        if (attachedFileName != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ImmersivePrimary.copy(alpha = 0.15f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (attachedDocText != null) Icons.Default.Description else Icons.Default.Image,
                                    contentDescription = null,
                                    tint = ImmersivePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Ready to send: $attachedFileName",
                                    fontSize = 12.sp,
                                    color = ImmersiveText,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { viewModel.clearAttachment() },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel uploaded file attachment",
                                        tint = Color.Red,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        // Input buttons composer horizontal row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Media upload choose button
                            IconButton(
                                onClick = { isAttachmentChooserOpen = true },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ImmersiveSecondary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AttachFile,
                                    contentDescription = "Attach Document PDF or snapshot",
                                    tint = ImmersivePrimary
                                )

                                // Simple Dialog dropdown choices
                                DropdownMenu(
                                    expanded = isAttachmentChooserOpen,
                                    onDismissRequest = { isAttachmentChooserOpen = false },
                                    modifier = Modifier.background(ImmersiveSecondary)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Link Photo (Device Gallery)", color = ImmersiveText, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.PhotoLibrary, tint = ImmersivePrimary, contentDescription = null) },
                                        onClick = {
                                            try {
                                                imagePickerLauncher.launch("image/*")
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Error opening image gallery", Toast.LENGTH_SHORT).show()
                                            }
                                            isAttachmentChooserOpen = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Link Document (TXT, MD, JSON)", color = ImmersiveText, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.FileOpen, tint = ImmersivePrimary, contentDescription = null) },
                                        onClick = {
                                            try {
                                                docPickerLauncher.launch("*/*")
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Error opening file picker", Toast.LENGTH_SHORT).show()
                                            }
                                            isAttachmentChooserOpen = false
                                        }
                                    )
                                    Divider(color = ImmersiveBotBorder, thickness = 0.5.dp)
                                    DropdownMenuItem(
                                        text = { Text("Mock Report Document (PDF)", color = ImmersiveText, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Description, tint = ImmersivePrimary, contentDescription = null) },
                                        onClick = {
                                            viewModel.attachDocument(
                                                content = "Aura Deployment Blueprint Specs v3: Multi-device fluid acceleration compiled, Android rendering engine locked at 60 FPS, with real-time stream buffers.",
                                                filename = "blueprint_aura_specs.pdf"
                                            )
                                            isAttachmentChooserOpen = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mock Conceptual Photo (JPEG)", color = ImmersiveText, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Default.Image, tint = ImmersivePrimary, contentDescription = null) },
                                        onClick = {
                                            viewModel.attachImage(
                                                // Minimal 1x1 black pixel encoded JPEG Base64
                                                base64 = "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=",
                                                filename = "diagram_spec_snapshot.jpg"
                                            )
                                            isAttachmentChooserOpen = false
                                        }
                                    )
                                }
                            }

                            // Brush Image Generator Toggle Chip Button
                            IconButton(
                                onClick = { viewModel.toggleImageGenerationMode() },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isImageGenMode) ImmersivePrimary.copy(alpha = 0.2f) else ImmersiveSecondary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Brush,
                                    contentDescription = "Toggle Brush Image Generator mode",
                                    tint = if (isImageGenMode) ImmersivePrimary else ImmersiveTextMuted
                                )
                            }

                            // Vocal capture button
                            IconButton(
                                onClick = {
                                    if (!hasAudioPermission) {
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        if (isRecording) {
                                            viewModel.stopRecording()
                                        } else {
                                            viewModel.startRecording(context)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isRecording) Color.Red else ImmersiveSecondary)
                            ) {
                                Icon(
                                    imageVector = if (isRecording) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = "Vocal recognition capture",
                                    tint = if (isRecording) Color.White else ImmersivePrimary
                                )
                            }

                            // Core Text message composer field
                            OutlinedTextField(
                                value = localInputText,
                                onValueChange = {
                                    val sanitized = promptDebouncer.sanitize(localInputText, it)
                                    localInputText = sanitized
                                    // Set ViewModel's input text to be in sync without heavy recomposition timing issues
                                    viewModel.setInputText(sanitized)
                                },
                                placeholder = {
                                    Text(
                                        text = if (isImageGenMode) "Describe high-fidelity generated picture..." else "Message Aura AI...",
                                        fontSize = 13.sp,
                                        color = ImmersiveTextMuted
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("message_input_field"),
                                shape = RoundedCornerShape(20.dp),
                                maxLines = 3,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = ImmersiveSecondary,
                                    unfocusedContainerColor = ImmersiveSecondary,
                                    focusedBorderColor = ImmersivePrimary,
                                    unfocusedBorderColor = ImmersiveBotBorder,
                                    focusedTextColor = ImmersiveText,
                                    unfocusedTextColor = ImmersiveText
                                )
                            )

                            // Submit transmit button
                            IconButton(
                                onClick = rememberDebouncedClick {
                                    if (localInputText.isNotBlank()) {
                                        viewModel.sendMessage(localInputText)
                                    }
                                },
                                enabled = localInputText.isNotBlank(),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (localInputText.isNotBlank()) ImmersivePrimary else ImmersiveSecondary)
                                    .testTag("send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = "Submit query packet",
                                    tint = if (localInputText.isNotBlank()) Color.White else ImmersiveTextMuted
                                )
                            }
                        }

                        // Vocal recording indicators amplitude
                        AnimatedVisibility(
                            visible = isRecording,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            VoiceWaveAmplitudeBar(micAmplitude = micAmplitude)
                        }
                    }
                }
            }

            // SETTINGS OVERLAY DASHBOARD MODAL
            AnimatedVisibility(
                visible = isSettingsOpen,
                enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut()
            ) {
                SettingsOverlay(
                    viewModel = viewModel,
                    onClose = { isSettingsOpen = false }
                )
            }
        }
    }

    // CREATE THREAD DIALOG POPUP
    if (showCreateThreadDialog) {
        AlertDialog(
            onDismissRequest = { showCreateThreadDialog = false },
            containerColor = ImmersiveBg,
            title = { Text("Configure New Topic", color = ImmersiveText, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = threadToCreateTitle,
                    onValueChange = { threadToCreateTitle = threadCreateDebouncer.sanitize(threadToCreateTitle, it) },
                    placeholder = { Text("e.g. Astro Experiments, Workout Diary...", fontSize = 13.sp, color = ImmersiveTextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = rememberDebouncedClick {
                        viewModel.createNewThread(threadToCreateTitle)
                        showCreateThreadDialog = false
                    }
                ) {
                    Text("Provision Channel", color = ImmersivePrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateThreadDialog = false }) {
                    Text("Dismiss", color = ImmersiveTextMuted)
                }
            }
        )
    }

    // RENAME THREAD DIALOG POPUP
    if (showRenameDialog && threadToRename != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = ImmersiveBg,
            title = { Text("Rename Discussion Thread", color = ImmersiveText, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInputTitle,
                    onValueChange = { renameInputTitle = threadRenameDebouncer.sanitize(renameInputTitle, it) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = rememberDebouncedClick {
                        viewModel.renameThread(threadToRename!!.id, renameInputTitle)
                        showRenameDialog = false
                        threadToRename = null
                    }
                ) {
                    Text("Re-brand Title", color = ImmersivePrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRenameDialog = false
                    threadToRename = null
                }) {
                    Text("Cancel", color = ImmersiveTextMuted)
                }
            }
        )
    }

    // CUSTOM USER ACCOUNT EDIT DIALOG
    if (showAccountCustomizer) {
        AlertDialog(
            onDismissRequest = { showAccountCustomizer = false },
            containerColor = ImmersiveBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = ImmersivePrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Customize Profile Details",
                        color = ImmersiveText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Primary Login: ${userProfile?.email ?: "Guest node"}",
                        color = ImmersiveTextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )

                    OutlinedTextField(
                        value = customizeName,
                        onValueChange = { customizeName = customizeNameDebouncer.sanitize(customizeName, it) },
                        label = { Text("Display Name", fontSize = 11.sp, color = ImmersiveTextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ImmersiveText,
                            unfocusedTextColor = ImmersiveText,
                            focusedBorderColor = ImmersivePrimary,
                            unfocusedBorderColor = ImmersiveBotBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("edit_display_name")
                    )

                    OutlinedTextField(
                        value = customizeContactEmail,
                        onValueChange = { customizeContactEmail = customizeContactEmailDebouncer.sanitize(customizeContactEmail, it) },
                        label = { Text("Preferred Email Address", fontSize = 11.sp, color = ImmersiveTextMuted) },
                        placeholder = { Text("e.g. dave@explorer.com", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ImmersiveText,
                            unfocusedTextColor = ImmersiveText,
                            focusedBorderColor = ImmersivePrimary,
                            unfocusedBorderColor = ImmersiveBotBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("edit_contact_email")
                    )

                    OutlinedTextField(
                        value = customizeMobile,
                        onValueChange = { customizeMobile = customizeMobileDebouncer.sanitize(customizeMobile, it) },
                        label = { Text("Mobile Phone Number", fontSize = 11.sp, color = ImmersiveTextMuted) },
                        placeholder = { Text("e.g. +1 555-0199 or 9876543210", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ImmersiveText,
                            unfocusedTextColor = ImmersiveText,
                            focusedBorderColor = ImmersivePrimary,
                            unfocusedBorderColor = ImmersiveBotBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("edit_mobile_number")
                    )

                    OutlinedTextField(
                        value = customizeBio,
                        onValueChange = { customizeBio = customizeBioDebouncer.sanitize(customizeBio, it) },
                        label = { Text("User Status / Bio", fontSize = 11.sp, color = ImmersiveTextMuted) },
                        placeholder = { Text("A brief status update...", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ImmersiveText,
                            unfocusedTextColor = ImmersiveText,
                            focusedBorderColor = ImmersivePrimary,
                            unfocusedBorderColor = ImmersiveBotBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("edit_bio")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick {
                        viewModel.updateProfile(
                            name = customizeName,
                            bio = customizeBio,
                            mobile = customizeMobile,
                            contactEmail = customizeContactEmail
                        )
                        showAccountCustomizer = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ImmersivePrimary),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Save Changes", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountCustomizer = false }) {
                    Text("Dismiss", color = ImmersiveTextMuted)
                }
            }
        )
    }
}

@Composable
fun LoginScreenOverlay(
    viewModel: ChatViewModel,
    authError: String?
) {
    var isRegisterState by remember { mutableStateOf(false) }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }

    // Mobile auth state flows
    val isOtpSent by viewModel.isOtpSent.collectAsState()
    val receivedOtpCode by viewModel.receivedOtpCode.collectAsState()
    val otpLoading by viewModel.otpLoading.collectAsState()

    var isMobileAuthMode by remember { mutableStateOf(false) }
    var mobileNoInput by remember { mutableStateOf("") }
    var userNameInput by remember { mutableStateOf("") }
    var enteredOtpCode by remember { mutableStateOf("") }

    val context = LocalContext.current

    val emailDebouncer = rememberInputDebouncer()
    val passwordDebouncer = rememberInputDebouncer()
    val nameDebouncer = rememberInputDebouncer()
    val mobileNoDebouncer = rememberInputDebouncer()
    val userNameDebouncer = rememberInputDebouncer()
    val otpCodeDebouncer = rememberInputDebouncer()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ImmersiveBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header Aura identity
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.aura_brain_vector),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "AURA INTELLIGENCE",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = ImmersiveText,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = "Authenticate Secure Sandbox Node",
                    fontSize = 12.sp,
                    color = ImmersiveTextMuted
                )
            }

            // Error container
            if (authError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                    border = BorderStroke(1.dp, Color(0xFFEF4444)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = authError,
                        color = Color(0xFF991B1B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Tabs to alternate between Email Sign-in and OTP Mobile
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ImmersiveSecondary)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (!isMobileAuthMode) ImmersiveBg else Color.Transparent)
                        .clickable { 
                            isMobileAuthMode = false
                            viewModel.clearOtpState()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Email Sign-in",
                        color = if (!isMobileAuthMode) ImmersivePrimary else ImmersiveTextMuted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isMobileAuthMode) ImmersiveBg else Color.Transparent)
                        .clickable { 
                            isMobileAuthMode = true
                            viewModel.clearOtpState()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "OTP Mobile",
                        color = if (isMobileAuthMode) ImmersivePrimary else ImmersiveTextMuted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            // Styled Entry Card
            Card(
                colors = CardDefaults.cardColors(containerColor = ImmersiveSecondary),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ImmersiveBotBorder.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!isMobileAuthMode) {
                        // --- EMAIL AUTH BLOCK ---
                        if (isRegisterState) {
                            OutlinedTextField(
                                value = nameInput,
                                onValueChange = { nameInput = nameDebouncer.sanitize(nameInput, it) },
                                label = { Text("Display Name", fontSize = 12.sp, color = ImmersiveTextMuted) },
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = emailDebouncer.sanitize(emailInput, it) },
                            label = { Text("Email Sandbox Address", fontSize = 12.sp, color = ImmersiveTextMuted) },
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = passwordDebouncer.sanitize(passwordInput, it) },
                            label = { Text("Access Password", fontSize = 12.sp, color = ImmersiveTextMuted) },
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = rememberDebouncedClick {
                                if (isRegisterState) {
                                    viewModel.register(emailInput, nameInput, passwordInput)
                                } else {
                                    viewModel.login(emailInput, passwordInput)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ImmersivePrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = if (isRegisterState) "Create Local Account" else "Authenticate Core Node",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    } else {
                        // --- OTP MOBILE AUTH BLOCK ---
                        if (!isOtpSent) {
                            // Stage 1: Request OTP State
                            Text(
                                text = "Enter your phone number to receive a 4-digit verification code via SMS or WhatsApp simulator:",
                                fontSize = 12.sp,
                                color = ImmersiveTextMuted
                            )

                            OutlinedTextField(
                                value = mobileNoInput,
                                onValueChange = { newVal ->
                                    val sanitized = mobileNoDebouncer.sanitize(mobileNoInput, newVal)
                                    if (sanitized.all { it.isDigit() || it == '+' || it == ' ' || it == '-' }) {
                                        mobileNoInput = sanitized
                                    }
                                },
                                label = { Text("Mobile Phone Number", fontSize = 12.sp, color = ImmersiveTextMuted) },
                                placeholder = { Text("e.g. 9876543210 or +1...", fontSize = 13.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = userNameInput,
                                onValueChange = { userNameInput = userNameDebouncer.sanitize(userNameInput, it) },
                                label = { Text("Display Name (optional)", fontSize = 12.sp, color = ImmersiveTextMuted) },
                                placeholder = { Text("e.g. Explorer Dave", fontSize = 12.sp) },
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ImmersiveText, unfocusedTextColor = ImmersiveText),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = rememberDebouncedClick { viewModel.requestOtp(mobileNoInput) },
                                enabled = mobileNoInput.trim().length >= 8 && !otpLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = ImmersivePrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                if (otpLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Request Verification Code", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            // Stage 2: OTP Sent, Display Verification boxes
                            receivedOtpCode?.let { code ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B4B)),
                                    border = BorderStroke(1.dp, ImmersivePrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Sms,
                                                contentDescription = null,
                                                tint = ImmersivePrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "SMS / WhatsApp Simulation",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ImmersiveText
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "A code has been dispatched to $mobileNoInput.",
                                            fontSize = 11.sp,
                                            color = ImmersiveTextMuted,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Surface(
                                            color = ImmersiveBg,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "AURA CORE KEY: $code",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF10B981),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            val focusRequester = remember { FocusRequester() }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Enter 4-Digit Security Code",
                                    color = ImmersiveText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (i in 0 until 4) {
                                            val digitChar = if (i < enteredOtpCode.length) enteredOtpCode[i].toString() else ""
                                            val isCurrentUnfilled = enteredOtpCode.length == i

                                            Box(
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(ImmersiveBg)
                                                    .border(
                                                        width = if (isCurrentUnfilled) 2.dp else 1.dp,
                                                        color = if (isCurrentUnfilled) ImmersivePrimary else ImmersiveBotBorder,
                                                        shape = RoundedCornerShape(12.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = digitChar,
                                                    fontSize = 22.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isCurrentUnfilled) ImmersivePrimary else ImmersiveText
                                                )
                                            }
                                        }
                                    }

                                    // Fully robust BasicTextField overlay that avoids any multi-rendering or doubled input keyboard bug
                                    BasicTextField(
                                        value = enteredOtpCode,
                                        onValueChange = { input ->
                                            val sanitized = otpCodeDebouncer.sanitize(enteredOtpCode, input)
                                            val digits = sanitized.filter { it.isDigit() }
                                            if (digits.length <= 4) {
                                                enteredOtpCode = digits
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        textStyle = TextStyle(color = Color.Transparent),
                                        cursorBrush = SolidColor(Color.Transparent),
                                        modifier = Modifier
                                            .focusRequester(focusRequester)
                                            .matchParentSize()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = rememberDebouncedClick {
                                    viewModel.verifyOtpAndLogin(mobileNoInput, enteredOtpCode, userNameInput)
                                },
                                enabled = enteredOtpCode.length == 4 && !otpLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = ImmersivePrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                if (otpLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Confirm & Secure Login", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            OutlinedButton(
                                onClick = {
                                    enteredOtpCode = ""
                                    viewModel.clearOtpState()
                                },
                                border = BorderStroke(1.dp, ImmersiveBotBorder),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ImmersivePrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = "Edit Number / Resend SMS",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (!isMobileAuthMode) {
                // Switch Login/Register Toggle row for normal email accounts
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.clickable { isRegisterState = !isRegisterState }
                ) {
                    Text(
                        text = if (isRegisterState) "Already have credentials? " else "Need a secure profile? ",
                        fontSize = 12.sp,
                        color = ImmersiveTextMuted
                    )
                    Text(
                        text = if (isRegisterState) "Sign In" else "Register Profile",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ImmersivePrimary
                    )
                }
            }

            // Quick bypass continued as guest Sandbox button
            OutlinedButton(
                onClick = {
                    val fallbackGuestEmail = "guest@aura.ai"
                    viewModel.register(fallbackGuestEmail, "Core Explorer", "guest")
                },
                border = BorderStroke(1.dp, ImmersiveBotBorder),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ImmersivePrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Automatic Sandbox Guest Login",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun ChatBubbleRow(
    message: ChatMessageEntity,
    onVoiceSpeak: () -> Unit,
    onVoiceStop: () -> Unit,
    isCurrentlySpeaking: Boolean
) {
    val isUser = message.role == "user"
    val textVal = message.text

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ImmersivePrimary.copy(alpha = 0.15f))
                    .align(Alignment.Top),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = null,
                    tint = ImmersivePrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isUser) 16.dp else 2.dp,
                    bottomEnd = if (isUser) 2.dp else 16.dp
                ),
                color = if (isUser) ImmersiveUserBubble else ImmersiveBotBubble,
                border = if (isUser) null else BorderStroke(1.dp, ImmersiveBotBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Check if content is high-fidelity generated Image Base64
                    if (textVal.startsWith("IMAGE_BASE64:")) {
                        val pureBase64 = textVal.substringAfter("IMAGE_BASE64:").trim()
                        val bitmap = remember(pureBase64) {
                            try {
                                val decodedBytes = Base64.decode(pureBase64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                            } catch (e: Exception) {
                                null
                            }
                        }
                        if (bitmap != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "AI Generated Visual Creation",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 240.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    text = "★ High Contrast illustration generated",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ImmersivePrimary
                                )
                            }
                        } else {
                            Text("Error rendering bitmap: byte capacity overflow.", color = Color.Red, fontSize = 11.sp)
                        }
                    } else {
                        Text(
                            text = textVal,
                            fontSize = 14.sp,
                            color = ImmersiveText,
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            // Voice read commands
            if (!isUser && !textVal.startsWith("IMAGE_BASE64:")) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onVoiceSpeak,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = "Speak aloud",
                            tint = ImmersivePrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onVoiceStop,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Mute audio",
                            tint = Color.Red.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "1.0x engine speed",
                        fontSize = 10.sp,
                        color = ImmersiveTextMuted
                    )
                }
            }
        }

        if (isUser) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ImmersiveUserBubble.copy(alpha = 0.2f))
                    .align(Alignment.Top),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = ImmersivePrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ThinkingRowIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "Thinking")
    val alpha1 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val alpha2 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val alpha3 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(ImmersivePrimary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Psychology,
                contentDescription = null,
                tint = ImmersivePrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 2.dp, bottomEnd = 16.dp),
            color = ImmersiveBotBubble,
            border = BorderStroke(1.dp, ImmersiveBotBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Analyzing stream chunks", fontSize = 13.sp, color = ImmersiveTextMuted)
                Spacer(modifier = Modifier.width(2.dp))
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ImmersivePrimary.copy(alpha = alpha1)))
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ImmersivePrimary.copy(alpha = alpha2)))
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ImmersivePrimary.copy(alpha = alpha3)))
            }
        }
    }
}

@Composable
fun VoiceWaveAmplitudeBar(micAmplitude: Float) {
    val infiniteTransition = rememberInfiniteTransition(label = "amplitude_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        colors = CardDefaults.cardColors(containerColor = ImmersiveSecondary),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ImmersiveBotBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .size(24.dp)
            ) {
                drawCircle(
                    color = Color.Red,
                    radius = (10.dp.toPx() + (micAmplitude * 8.dp.toPx())) * pulseScale,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = Color.Red,
                    radius = 4.dp.toPx()
                )
            }
            Text(
                text = if (micAmplitude > 0.05f) "Recording speech..." else "Say something...",
                color = ImmersiveText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            // Speech visual bar loops
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { index ->
                    val factor = when (index) {
                        0 -> 0.3f
                        1 -> 0.8f
                        2 -> 0.5f
                        else -> 0.4f
                    }
                    val currentHeight = (8 + (micAmplitude * 20 * factor)).dp
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(currentHeight)
                            .clip(RoundedCornerShape(2.dp))
                            .background(ImmersivePrimary)
                    )
                }
            }
        }
    }
}

// --- File and Media Retrieval Helper Functions for Document and Photo Linking ---

fun getFileName(context: android.content.Context, uri: android.net.Uri): String {
    var result: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        try {
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/')
        if (cut != null && cut != -1 && result != null) {
            result = result.substring(cut + 1)
        }
    }
    return result ?: "document.txt"
}

fun uriToBase64(context: android.content.Context, uri: android.net.Uri): String? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri)
        val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
        inputStream?.close()
        if (bitmap != null) {
            val outputStream = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
            android.util.Base64.encodeToString(outputStream.toByteArray(), android.util.Base64.NO_WRAP)
        } else null
    } catch (e: Exception) {
        null
    }
}

fun readTextFromUri(context: android.content.Context, uri: android.net.Uri): String {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return "Empty or unreadable document file content."
        val reader = java.io.BufferedReader(java.io.InputStreamReader(inputStream))
        val stringBuilder = StringBuilder()
        var line: String?
        var lineCount = 0
        while (reader.readLine().also { line = it } != null && lineCount < 250) { // Limit to fit tokens window nicely
            stringBuilder.append(line).append("\n")
            lineCount++
        }
        reader.close()
        stringBuilder.toString()
    } catch (e: Exception) {
        "Error accessing document contents: ${e.localizedMessage ?: e.message}"
    }
}
