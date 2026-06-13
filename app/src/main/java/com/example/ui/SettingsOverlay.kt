package com.example.ui

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.KnowledgeEntry
import com.example.data.db.MemoryEntry

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsOverlay(
    viewModel: ChatViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Observe state from ViewModel
    val selectedTone by viewModel.settingTone.collectAsState()
    val selectedExpertise by viewModel.settingExpertise.collectAsState()
    val selectedLanguage by viewModel.settingLanguage.collectAsState()
    val selectedRegion by viewModel.settingRegion.collectAsState()
    val selectedAspect by viewModel.settingAspect.collectAsState()
    val knowledgeEntries by viewModel.knowledgeEntries.collectAsState()
    val memoryEntries by viewModel.memoryEntries.collectAsState()

    val diagnosticState by viewModel.diagnosticState.collectAsState()
    val diagnosticProgress by viewModel.diagnosticProgress.collectAsState()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsState()

    // Form states
    var kbTitle by remember { mutableStateOf("") }
    var kbContent by remember { mutableStateOf("") }
    var memFact by remember { mutableStateOf("") }

    val kbTitleDebouncer = rememberInputDebouncer()
    val kbContentDebouncer = rememberInputDebouncer()
    val memFactDebouncer = rememberInputDebouncer()

    // Dialog Confirmation State
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = ImmersivePrimary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Aura Persona & Settings",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = ImmersiveText
                )
            }

            Divider(color = ImmersiveBotBorder.copy(alpha = 0.4f), thickness = 1.dp)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // QUICK ACTION BUTTONS
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "CONVERSATION ACTIONS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.clearAllChats()
                                    Toast.makeText(context, "New chat session started!", Toast.LENGTH_SHORT).show()
                                    onClose()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("action_new_chat"),
                                colors = ButtonDefaults.buttonColors(containerColor = ImmersiveSecondary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChatBubble,
                                    contentDescription = null,
                                    tint = ImmersiveUserText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("New Chat", color = ImmersiveUserText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("action_factory_reset"),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE2E2)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = null,
                                    tint = Color(0xFF991B1B),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Clear Data", color = Color(0xFF991B1B), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // LANGUAGE CHOICE (Voice and Synthesis output country localization)
                item {
                    Column {
                        Text(
                            text = "VOICE RECOGNITION & SPEAK LANGUAGE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Adjust speaking voice and recognizer to match local country accents.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        val languages = listOf(
                            "US English", "UK English", "Spanish", "French", 
                            "German", "Italian", "Japanese", "Hindi", "Telugu"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            languages.forEach { lang ->
                                val isSelected = lang == selectedLanguage
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) ImmersivePrimary else ImmersiveSecondary)
                                        .border(
                                            1.dp,
                                            if (isSelected) ImmersivePrimary else ImmersiveBotBorder,
                                            CircleShape
                                        )
                                        .clickable { viewModel.saveSettingLanguage(lang) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = lang,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else ImmersiveText
                                    )
                                }
                            }
                        }
                    }
                }

                // AI SYSTEM TONE (Formal, Friendly, Humorous, Loving, Academic)
                item {
                    Column {
                        Text(
                            text = "AI SYSTEM TONE OF VOICE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val tones = listOf("Friendly", "Humorous", "Formal", "Academic", "Loving")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            tones.forEach { tone ->
                                val isSelected = tone == selectedTone
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) ImmersivePrimary else ImmersiveSecondary)
                                        .border(
                                            1.dp,
                                            if (isSelected) ImmersivePrimary else ImmersiveBotBorder,
                                            CircleShape
                                        )
                                        .clickable { viewModel.saveSettingTone(tone) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = tone,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else ImmersiveText
                                    )
                                }
                            }
                        }
                    }
                }

                // SPECIFIC AREA OF EXPERTISE FOCUS
                item {
                    Column {
                        Text(
                            text = "SPECIALIZED FOCUS / AREA OF EXPERTISE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val expertiseOptions = listOf(
                            "General AI Companion",
                            "Tutor & Educator",
                            "Tech & Coding Guru",
                            "Scientific Researcher",
                            "Creative Essay Writer"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            expertiseOptions.forEach { focus ->
                                val isSelected = focus == selectedExpertise
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) ImmersivePrimary else ImmersiveSecondary)
                                        .border(
                                            1.dp,
                                            if (isSelected) ImmersivePrimary else ImmersiveBotBorder,
                                            CircleShape
                                        )
                                        .clickable { viewModel.saveSettingExpertise(focus) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = focus,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else ImmersiveText
                                    )
                                }
                            }
                        }
                    }
                }

                // GLOBAL NEWS AND SPORTS REGIONS
                item {
                    Column {
                        Text(
                            text = "GLOBAL COVERAGE / NEWS & SPORTS REGION",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Set the geographic preference for Aura's news lookup, sporting leagues, and local event awareness.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        val regions = listOf("All Regions", "Americas", "Europe / UK", "Asia-Pacific", "Middle East & Africa")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            regions.forEach { reg ->
                                val isSelected = reg == selectedRegion
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) ImmersivePrimary else ImmersiveSecondary)
                                        .border(
                                            1.dp,
                                            if (isSelected) ImmersivePrimary else ImmersiveBotBorder,
                                            CircleShape
                                        )
                                        .clickable { viewModel.saveSettingRegion(reg) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = reg,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else ImmersiveText
                                    )
                                }
                            }
                        }
                    }
                }

                // DYNAMIC ASPECT SELECTION
                item {
                    Column {
                        Text(
                            text = "AURA DYNAMIC INTEREST FOCUS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Shift focus constraints into dedicated real-time streams or combined modes.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        val aspects = listOf(
                            "All Combined", 
                            "Breaking News Focus", 
                            "Sports Updates & Analysis", 
                            "Science & Experimental Runs"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            aspects.forEach { asp ->
                                val isSelected = asp == selectedAspect
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) ImmersivePrimary else ImmersiveSecondary)
                                        .border(
                                            1.dp,
                                            if (isSelected) ImmersivePrimary else ImmersiveBotBorder,
                                            CircleShape
                                        )
                                        .clickable { viewModel.saveSettingAspect(asp) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = asp,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else ImmersiveText
                                    )
                                }
                            }
                        }
                    }
                }

                // REAL-TIME GOOGLE SEARCH GROUNDING
                item {
                    val searchEnabled by viewModel.settingGoogleSearch.collectAsState()
                    Column {
                        Text(
                            text = "REAL-TIME GOOGLE SEARCH GROUNDING",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Enable live Google Search grounding to reference current events, real-time sports, news, and weather updates. If your API key returns 429 quota errors, turning this off will bypass search-grounding related quota issues entirely.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ImmersiveSecondary)
                                .border(1.dp, ImmersiveBotBorder, RoundedCornerShape(12.dp))
                                .clickable { viewModel.toggleGoogleSearch() }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = if (searchEnabled) ImmersivePrimary else ImmersiveTextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = if (searchEnabled) "Google Search Grounding: Active" else "Google Search Grounding: Disabled",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ImmersiveText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = searchEnabled,
                                onCheckedChange = { viewModel.toggleGoogleSearch() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = ImmersivePrimary,
                                    uncheckedThumbColor = ImmersiveTextMuted,
                                    uncheckedTrackColor = ImmersiveSecondary
                                )
                            )
                        }
                    }
                }

                // APP DIAGNOSTIC AND SELF-HEALING OPTIMIZER
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "APP DIAGNOSTIC & AUTO SELF-HEALING ENGINE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = "Run structural diagnostic checks to resolve underlying component errors, clear rendering cache bloat, optimize frame drops, and stabilize Audio/TTS engines on any Android hardware.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted
                        )

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = ImmersiveBotBubble),
                            border = CardDefaults.outlinedCardBorder()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = when (diagnosticState) {
                                            "Idle" -> Icons.Default.Security
                                            "Running" -> Icons.Default.Refresh
                                            else -> Icons.Default.CheckCircle
                                        },
                                        contentDescription = null,
                                        tint = when (diagnosticState) {
                                            "Idle" -> ImmersivePrimary
                                            "Running" -> ImmersivePrimary
                                            else -> Color(0xFF10B981)
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = when (diagnosticState) {
                                            "Idle" -> "Aura Engine Calibrated"
                                            "Running" -> "Detecting & Resolving Errors..."
                                            else -> "Device Fully Healed & Optimized"
                                        },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ImmersiveText
                                    )
                                }

                                if (diagnosticState == "Running") {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        LinearProgressIndicator(
                                            progress = diagnosticProgress,
                                            modifier = Modifier.fillMaxWidth(),
                                            color = ImmersivePrimary,
                                            trackColor = ImmersiveBotBorder
                                        )
                                        Text(
                                            text = "Progress: ${(diagnosticProgress * 100).toInt()}% Done",
                                            fontSize = 11.sp,
                                            color = ImmersivePrimary,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }

                                if (diagnosticLogs.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(ImmersiveSecondary, RoundedCornerShape(8.dp))
                                            .border(1.dp, ImmersiveBotBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        diagnosticLogs.forEach { log ->
                                            Text(
                                                text = log,
                                                fontSize = 12.sp,
                                                color = if (log.startsWith("✓") || log.startsWith("★")) Color(0xFF047857) else if (log.startsWith("⚠")) Color(0xFFB45309) else ImmersiveText,
                                                fontWeight = if (log.startsWith("✓") || log.startsWith("★")) FontWeight.Medium else FontWeight.Normal
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (diagnosticState == "Completed") {
                                        TextButton(onClick = { viewModel.resetDiagnostics() }) {
                                            Text("Reset", color = ImmersiveTextMuted)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Button(
                                        onClick = {
                                            if (diagnosticState != "Running") {
                                                viewModel.runSelfHealingDiagnostics(context)
                                            }
                                        },
                                        enabled = diagnosticState != "Running",
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (diagnosticState == "Completed") Color(0xFF10B981) else ImmersivePrimary
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("run_diagnostics")
                                    ) {
                                        Icon(
                                            imageVector = if (diagnosticState == "Completed") Icons.Default.Done else Icons.Default.Build,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = when (diagnosticState) {
                                                "Idle" -> "Run Optimization Check"
                                                "Running" -> "Optimizing..."
                                                else -> "System Runs Smoothly"
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // LOCAL KNOWLEDGE BASE MANAGER (RAG SYSTEM)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "VERIFIED KNOWLEDGE BASE (INFO RAG RETRIEVAL)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = "Add reference facts or FAQs. If user prompts mention relative words, Aura automatically extracts, grounds, and resolves questions based exactly on this custom facts file compile.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted
                        )

                        // KB Insertion Form
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = ImmersiveBotBubble),
                            border = CardDefaults.outlinedCardBorder()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Add Document Snippet", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ImmersivePrimary)
                                OutlinedTextField(
                                    value = kbTitle,
                                    onValueChange = { kbTitle = kbTitleDebouncer.sanitize(kbTitle, it) },
                                    label = { Text("Topic/Title (e.g., Office Address)", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = ImmersiveText,
                                        unfocusedTextColor = ImmersiveText,
                                        focusedLabelColor = ImmersivePrimary,
                                        unfocusedLabelColor = ImmersiveTextMuted,
                                        focusedBorderColor = ImmersivePrimary,
                                        unfocusedBorderColor = ImmersiveBotBorder
                                    ),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = kbContent,
                                    onValueChange = { kbContent = kbContentDebouncer.sanitize(kbContent, it) },
                                    label = { Text("Content/Data (e.g., Floor 4, Suite 10, Hyderabad)", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = ImmersiveText,
                                        unfocusedTextColor = ImmersiveText,
                                        focusedLabelColor = ImmersivePrimary,
                                        unfocusedLabelColor = ImmersiveTextMuted,
                                        focusedBorderColor = ImmersivePrimary,
                                        unfocusedBorderColor = ImmersiveBotBorder
                                    ),
                                    maxLines = 3
                                )
                                Button(
                                    onClick = rememberDebouncedClick {
                                        if (kbTitle.isNotBlank() && kbContent.isNotBlank()) {
                                            viewModel.insertKnowledge(kbTitle, kbContent)
                                            kbTitle = ""
                                            kbContent = ""
                                            Toast.makeText(context, "Knowledge base article saved!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Please fill in all form details", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End),
                                    colors = ButtonDefaults.buttonColors(containerColor = ImmersivePrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add to KB", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (knowledgeEntries.isNotEmpty()) {
                    item {
                        Text("ACTIVE BLOCKS IN KNOWLEDGE BASE (${knowledgeEntries.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ImmersiveTextMuted)
                    }
                    items(knowledgeEntries) { entry ->
                        KnowledgeEntryRow(entry = entry, onDelete = { viewModel.deleteKnowledge(entry) })
                    }
                }

                // AI MEMORY MONITOR (Implicit / Manual Personalization facts)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "PERSISTENT CORE MEMORY BANK",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ImmersivePrimary,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = "Aura extracts memories automatically when you say custom preferences (such as 'my name is John' or 'I am 30 years old'), or you can enter manual facts below.",
                            fontSize = 12.sp,
                            color = ImmersiveTextMuted
                        )

                        // Memory Insertion Form
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = ImmersiveBotBubble),
                            border = CardDefaults.outlinedCardBorder()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Record a Memory Fact", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ImmersivePrimary)
                                OutlinedTextField(
                                    value = memFact,
                                    onValueChange = { memFact = memFactDebouncer.sanitize(memFact, it) },
                                    label = { Text("Memory statement (e.g., User loves space sci-fi)", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = ImmersiveText,
                                        unfocusedTextColor = ImmersiveText,
                                        focusedLabelColor = ImmersivePrimary,
                                        unfocusedLabelColor = ImmersiveTextMuted,
                                        focusedBorderColor = ImmersivePrimary,
                                        unfocusedBorderColor = ImmersiveBotBorder
                                    ),
                                    singleLine = true
                                )
                                Button(
                                    onClick = rememberDebouncedClick {
                                        if (memFact.isNotBlank()) {
                                            viewModel.insertMemory(memFact)
                                            memFact = ""
                                            Toast.makeText(context, "Memory fact saved!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Memory field is empty", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End),
                                    colors = ButtonDefaults.buttonColors(containerColor = ImmersivePrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Fact", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (memoryEntries.isNotEmpty()) {
                    item {
                        Text("ACTIVE RECALLED MEMORY STATEMENTS (${memoryEntries.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ImmersiveTextMuted)
                    }
                    items(memoryEntries) { entry ->
                        MemoryEntryRow(entry = entry, onDelete = { viewModel.deleteMemory(entry) })
                    }
                }
            }
        }

        // CONFIRMATION DIALOG FOR DATA ERASE
        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("Erase All Data?", fontWeight = FontWeight.Bold) },
                text = { Text("This will permanently clear all chat history, local memories, and customized background knowledge blocks. Truly proceed?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.clearAllChats()
                            viewModel.clearAllMemory()
                            viewModel.clearAllKnowledge()
                            showDeleteConfirm = false
                            Toast.makeText(context, "Fully wiped clean!", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Yes, Clear All", color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun KnowledgeEntryRow(
    entry: KnowledgeEntry,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = ImmersiveSecondary),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.MenuBook,
                contentDescription = null,
                tint = ImmersivePrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ImmersiveText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.content,
                    fontSize = 12.sp,
                    color = ImmersiveTextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = Color.Gray,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun MemoryEntryRow(
    entry: MemoryEntry,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = ImmersiveSecondary),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Psychology,
                contentDescription = null,
                tint = ImmersivePrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = entry.fact,
                fontSize = 13.sp,
                color = ImmersiveText,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = Color.Gray,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
