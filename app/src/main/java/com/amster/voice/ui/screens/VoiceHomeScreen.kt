package com.amster.voice.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amster.voice.data.AppSettings
import com.amster.voice.data.AttachedFile
import com.amster.voice.data.AttachmentHelper
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.LivePhase
import com.amster.voice.data.LiveUiState
import com.amster.voice.data.MessageRole
import com.amster.voice.data.WebSource
import com.amster.voice.ui.components.CameraVisionPreview
import com.amster.voice.ui.components.VoiceOrb
import com.amster.voice.ui.theme.AmsterColors

// Amshu "Obsidian Aurora" Signature Palette (completely distinct from Gemini!)
private val VoidBg = Color(0xFF090A0C)
private val GlassCard = Color(0xFF12141A)
private val DockBg = Color(0xFF181B24)
private val GlassBorder = Color(0xFF262B38)
private val TealAccent = Color(0xFF14F1C8)
private val SkyAccent = Color(0xFF0EA5E9)
private val GoldAccent = Color(0xFFF5A524)
private val CoralAccent = Color(0xFFFF5D6C)
private val AsGradient = Brush.linearGradient(listOf(TealAccent, GoldAccent, CoralAccent))
private val TealSkyGradient = Brush.linearGradient(listOf(TealAccent, SkyAccent))
private val GoldCoralGradient = Brush.linearGradient(listOf(GoldAccent, CoralAccent))

@Composable
fun VoiceHomeScreen(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onStartLive: () -> Unit,
    onEndLive: () -> Unit,
    onMinimizeLive: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleDictation: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleCamera: () -> Unit,
    onCameraFrame: (ByteArray) -> Unit,
    onSnapCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onClearPhoto: () -> Unit,
    onClearFile: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = uiState.isLiveOverlayOpen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "amshu_view_switch",
        modifier = modifier
            .fillMaxSize()
            .background(VoidBg)
    ) { showLive ->
        if (showLive) {
            AuroraLiveOverlay(
                settings = settings,
                uiState = uiState,
                onOrbTap = {
                    if (uiState.phase == LivePhase.DISCONNECTED || uiState.phase == LivePhase.ERROR) {
                        onStartLive()
                    } else {
                        onToggleMute()
                    }
                },
                onToggleMute = onToggleMute,
                onToggleCamera = onToggleCamera,
                onCameraFrame = onCameraFrame,
                onMinimize = onMinimizeLive,
                onEndCall = onEndLive,
                onOpenSettings = onOpenSettings
            )
        } else {
            AuroraCommandHome(
                settings = settings,
                uiState = uiState,
                messages = messages,
                onStartLive = onStartLive,
                onToggleDictation = onToggleDictation,
                onToggleWakeWord = onToggleWakeWord,
                onSnapCamera = onSnapCamera,
                onPickPhoto = onPickPhoto,
                onPickFile = onPickFile,
                onClearPhoto = onClearPhoto,
                onClearFile = onClearFile,
                onSendText = onSendText,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

@Composable
private fun AuroraCommandHome(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onStartLive: () -> Unit,
    onToggleDictation: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onSnapCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onClearPhoto: () -> Unit,
    onClearFile: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var showAttachTray by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(messages.size, uiState.isSearching) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0C1819), // subtle teal corner glow
                        VoidBg,
                        Color(0xFF17110A)  // subtle warm amber corner glow
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            // 1. Floating Glass Pill Top Header (completely distinct from Gemini!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(GlassCard.copy(alpha = 0.92f))
                    .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // AS Monogram + Amshu wordmark
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    AsMiniLogo(sizeDp = 30)
                    Column {
                        Text(
                            text = "Amshu",
                            color = AmsterColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        )
                        Text(
                            text = if (settings.apiKey.isNotBlank()) "GEMINI POWERED" else "SMART ENGINE",
                            color = TealAccent.copy(alpha = 0.85f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.9.sp
                        )
                    }
                }

                // Right cluster: Wake toggle pill + History + Settings
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val wakeOn = settings.wakeWordEnabled && uiState.isWakeListening
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (wakeOn) TealAccent.copy(alpha = 0.16f) else DockBg)
                            .border(
                                1.dp,
                                if (wakeOn) TealAccent.copy(alpha = 0.55f) else GlassBorder,
                                CircleShape
                            )
                            .clickable { onToggleWakeWord() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (wakeOn) TealAccent else AmsterColors.TextMuted)
                        )
                        Text(
                            text = if (wakeOn) "WAKE" else "IDLE",
                            color = if (wakeOn) TealAccent else AmsterColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }

                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(DockBg)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = "Chats & Memories",
                            tint = AmsterColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(DockBg)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Settings",
                            tint = AmsterColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 2. Main Feed OR Modern 2x2 Bento Deck
            if (messages.isEmpty() && !uiState.isSearching) {
                BentoWelcomeDeck(
                    hasApiKey = settings.apiKey.isNotBlank(),
                    wakeOn = settings.wakeWordEnabled && uiState.isWakeListening,
                    onPromptClick = { prompt ->
                        when (prompt) {
                            "LIVE:" -> onStartLive()
                            "FILE:" -> onPickFile()
                            "CAM:" -> onSnapCamera()
                            else -> onSendText(prompt)
                        }
                    },
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        AuroraMessageCard(
                            message = msg,
                            onOpenUrl = { url ->
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )
                    }

                    if (uiState.isSearching) {
                        item(key = "analyzing-card") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(GlassCard)
                                    .border(1.dp, TealAccent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = TealAccent
                                )
                                Text(
                                    text = if (settings.webSearchEnabled) {
                                        "Analyzing web sources & composing answer…"
                                    } else {
                                        "Thinking…"
                                    },
                                    color = AmsterColors.TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            // Live dictation preview strip (when speaking into the bar mic)
            AnimatedVisibility(visible = uiState.isDictating) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(TealAccent.copy(alpha = 0.12f))
                        .border(1.dp, TealAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(TealAccent)
                    )
                    Text(
                        text = uiState.userCaption.ifBlank { "Listening… speak your question" },
                        color = AmsterColors.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "STOP",
                        color = GoldAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onToggleDictation() }
                    )
                }
            }

            // Error banner (only for real API / network errors)
            uiState.errorMessage?.let { err ->
                Surface(
                    color = CoralAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .border(1.dp, CoralAccent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = err, color = AmsterColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenSettings) {
                            Text("Settings", color = GoldAccent, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Attached Media / File preview row
            if (uiState.attachedImagePreview != null || uiState.attachedFile != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.attachedImagePreview?.let { jpeg ->
                        val bmp = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }
                        if (bmp != null) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, TealAccent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Attached photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove photo",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(3.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .clickable { onClearPhoto() }
                                        .padding(2.dp)
                                )
                            }
                        }
                    }

                    uiState.attachedFile?.let { file ->
                        FileAttachmentChip(file = file, onRemove = onClearFile)
                    }
                }
            }

            // Expandable Smart Attach Tray (Camera / Gallery / File!)
            AnimatedVisibility(
                visible = showAttachTray,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(GlassCard)
                        .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachOptionTile(
                        icon = Icons.Rounded.CameraAlt,
                        label = "Camera",
                        accent = TealAccent,
                        onClick = {
                            showAttachTray = false
                            onSnapCamera()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AttachOptionTile(
                        icon = Icons.Rounded.Image,
                        label = "Gallery",
                        accent = SkyAccent,
                        onClick = {
                            showAttachTray = false
                            onPickPhoto()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AttachOptionTile(
                        icon = Icons.Rounded.AttachFile,
                        label = "File",
                        accent = GoldAccent,
                        onClick = {
                            showAttachTray = false
                            onPickFile()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Modern Glassmorphic Bottom Command Dock (Attach + Ask + Voice Input + Live)
            val hasContent = draft.isNotBlank() || uiState.attachedImagePreview != null || uiState.attachedFile != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(DockBg)
                    .border(
                        1.dp,
                        if (uiState.isDictating) TealAccent.copy(alpha = 0.65f) else GlassBorder,
                        RoundedCornerShape(28.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // + Smart Attach button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (showAttachTray) TealAccent.copy(alpha = 0.2f) else GlassCard)
                        .clickable { showAttachTray = !showAttachTray },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showAttachTray) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = "Attach camera, photo, or file",
                        tint = if (showAttachTray) TealAccent else AmsterColors.TextSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = if (uiState.isDictating) "Listening…" else "Ask Amshu anything…",
                            color = AmsterColors.TextMuted,
                            fontSize = 14.5.sp
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = false,
                        maxLines = 4,
                        textStyle = TextStyle(color = AmsterColors.TextPrimary, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(TealAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (hasContent) {
                                onSendText(draft)
                                draft = ""
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Inline Voice Input Mic (works right inside chat mode!)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (uiState.isDictating) TealAccent else Color.Transparent)
                        .clickable { onToggleDictation() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Voice input",
                        tint = if (uiState.isDictating) Color(0xFF041915) else AmsterColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                if (hasContent) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(TealSkyGradient)
                            .clickable {
                                onSendText(draft)
                                draft = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "Send",
                            tint = Color(0xFF041915),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                } else {
                    // Signature Amber→Coral Live Voice button
                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(GoldCoralGradient)
                            .clickable { onStartLive() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Live mode",
                                tint = Color(0xFF1A0F03),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Live",
                                color = Color(0xFF1A0F03),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsMiniLogo(sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.30f).dp))
            .background(Color(0xFF0F1319))
            .border(1.dp, AsGradient, RoundedCornerShape((sizeDp * 0.30f).dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "AS",
            style = TextStyle(
                brush = AsGradient,
                fontSize = (sizeDp * 0.44f).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )
        )
    }
}

@Composable
private fun BentoWelcomeDeck(
    hasApiKey: Boolean,
    wakeOn: Boolean,
    onPromptClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        // Bold asymmetric hero card
        Text(
            text = "Ask. Analyze.\nControl.",
            style = TextStyle(
                brush = AsGradient,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 40.sp,
                letterSpacing = (-0.6).sp
            )
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = buildString {
                append(if (hasApiKey) "Gemini Live + Web Ready" else "Free Smart Engine · No API Key")
                append("  ·  ")
                append(if (wakeOn) "Say \"Hey Amshu\"" else "Mic Off Until Called")
            },
            color = AmsterColors.TextSecondary,
            fontSize = 12.5.sp
        )

        Spacer(Modifier.height(22.dp))

        // Modern 2x2 Bento Quick-Action Grid (totally different from Gemini!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoCard(
                icon = Icons.Rounded.Language,
                title = "Web Analysis",
                subtitle = "Latest AI news summary",
                accent = TealAccent,
                onClick = { onPromptClick("Latest AI breakthroughs 2026") },
                modifier = Modifier.weight(1f)
            )
            BentoCard(
                icon = Icons.Rounded.WbSunny,
                title = "Local Weather",
                subtitle = "Live forecast near me",
                accent = GoldAccent,
                onClick = { onPromptClick("What's the weather right now?") },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoCard(
                icon = Icons.Rounded.Timer,
                title = "Clock Timer",
                subtitle = "Set 5 min timer",
                accent = CoralAccent,
                onClick = { onPromptClick("Set a 5 minute timer") },
                modifier = Modifier.weight(1f)
            )
            BentoCard(
                icon = Icons.Rounded.Description,
                title = "Analyze File",
                subtitle = "PDF, TXT, CSV or code",
                accent = SkyAccent,
                onClick = { onPromptClick("FILE:") },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Compact quick strip for Camera + Live
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassCard)
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .clickable { onPromptClick("CAM:") }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = TealAccent, modifier = Modifier.size(17.dp))
                Text("Snap Camera", color = AmsterColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassCard)
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .clickable { onPromptClick("LIVE:") }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Explore, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(17.dp))
                Text("Talk Live", color = AmsterColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun BentoCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(112.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(GlassCard)
            .border(1.dp, accent.copy(alpha = 0.24f), RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Column {
            Text(text = title, color = AmsterColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = AmsterColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AttachOptionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(DockBg)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
        Text(text = label, color = AmsterColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FileAttachmentChip(file: AttachedFile, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(GlassCard)
            .border(1.dp, GoldAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Description, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.widthIn(max = 170.dp)) {
            Text(
                text = file.name,
                color = AmsterColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = AttachmentHelper.formatSize(file.sizeBytes),
                color = AmsterColors.TextMuted,
                fontSize = 10.sp
            )
        }
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Remove file",
            tint = AmsterColors.TextSecondary,
            modifier = Modifier
                .size(16.dp)
                .clickable { onRemove() }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuroraMessageCard(
    message: ChatMessage,
    onOpenUrl: (String) -> Unit
) {
    when (message.role) {
        MessageRole.USER -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 290.dp)
                        .clip(RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1A292A), Color(0xFF251E15))
                            )
                        )
                        .border(1.dp, TealAccent.copy(alpha = 0.30f), RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = message.text,
                        color = AmsterColors.TextPrimary,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        MessageRole.TOOL -> {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = message.text,
                    color = GoldAccent,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(GoldAccent.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        else -> {
            // Card-style AI response with crisp left teal accent bar (distinct from Gemini!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassCard)
                    .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(28.dp)
                        .clip(CircleShape)
                        .background(AsGradient)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "AMSHU",
                            style = TextStyle(
                                brush = TealSkyGradient,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.0.sp
                            )
                        )
                        if (message.sources.isNotEmpty()) {
                            Text(
                                text = "· ${message.sources.size} SOURCES",
                                color = AmsterColors.TextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }

                    Text(
                        text = renderRichText(message.text),
                        color = AmsterColors.TextPrimary,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp
                    )

                    if (message.sources.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            message.sources.forEach { src ->
                                SourceChip(source = src, onClick = { onOpenUrl(src.uri) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Lightweight inline renderer for **bold** and *italic* markdown markers. */
private fun renderRichText(raw: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            if (raw.startsWith("**", i)) {
                val end = raw.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                        append(raw.substring(i + 2, end))
                    }
                    i = end + 2
                    continue
                }
            }
            if (raw[i] == '*' && i + 1 < raw.length && raw[i + 1] != ' ') {
                val end = raw.indexOf('*', i + 1)
                if (end > i + 1 && raw[end - 1] != ' ') {
                    withStyle(SpanStyle(color = TealAccent)) {
                        append(raw.substring(i + 1, end))
                    }
                    i = end + 1
                    continue
                }
            }
            append(raw[i])
            i++
        }
    }
}

@Composable
private fun SourceChip(source: WebSource, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(DockBg)
            .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = source.title,
            color = AmsterColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 175.dp)
        )
        Icon(
            imageVector = Icons.Rounded.OpenInNew,
            contentDescription = "Open source",
            tint = TealAccent,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun AuroraLiveOverlay(
    settings: AppSettings,
    uiState: LiveUiState,
    onOrbTap: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onCameraFrame: (ByteArray) -> Unit,
    onMinimize: () -> Unit,
    onEndCall: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0C1819), VoidBg, Color(0xFF17100A)))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onMinimize) {
                Icon(Icons.Rounded.History, contentDescription = "Back to chat", tint = AmsterColors.TextPrimary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AsMiniLogo(sizeDp = 24)
                Text(
                    text = "Amshu Live",
                    color = AmsterColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = AmsterColors.TextPrimary)
            }
        }

        AnimatedVisibility(visible = uiState.isCameraOpen) {
            Column {
                Spacer(Modifier.height(10.dp))
                CameraVisionPreview(onFrameJpeg = onCameraFrame, onClose = onToggleCamera)
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val baseOrb = minOf(maxWidth, maxHeight) * 0.64f
            val orbSize = if (uiState.isCameraOpen) baseOrb.coerceIn(110.dp, 168.dp) else baseOrb.coerceIn(150.dp, 260.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AnimatedVisibility(visible = uiState.activeToolLabel != null) {
                    Row(
                        modifier = Modifier
                            .padding(bottom = 14.dp)
                            .clip(CircleShape)
                            .background(DockBg)
                            .border(1.dp, TealAccent.copy(alpha = 0.5f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.activeToolLabel?.startsWith("PC") == true) {
                                Icons.Rounded.Computer
                            } else {
                                Icons.Rounded.AutoAwesome
                            },
                            contentDescription = null,
                            tint = TealAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(text = uiState.activeToolLabel.orEmpty(), color = AmsterColors.TextPrimary, fontSize = 12.sp)
                    }
                }

                VoiceOrb(
                    phase = uiState.phase,
                    inputLevel = uiState.inputLevel,
                    outputLevel = uiState.outputLevel,
                    size = orbSize,
                    onClick = onOrbTap
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    text = uiState.statusHint,
                    color = if (uiState.phase == LivePhase.ERROR) GoldAccent else AmsterColors.TextSecondary,
                    fontSize = 14.sp
                )

                uiState.errorMessage?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = CoralAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CoralAccent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = err, color = AmsterColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = onOpenSettings) {
                                Text("Settings", color = GoldAccent, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                if (uiState.userCaption.isNotBlank()) {
                    Text(
                        text = uiState.userCaption,
                        color = AmsterColors.TextMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (uiState.assistantCaption.isNotBlank()) {
                    Text(
                        text = renderRichText(uiState.assistantCaption),
                        color = AmsterColors.TextPrimary,
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveDockButton(
                icon = if (uiState.isCameraOpen) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                desc = "Camera",
                active = uiState.isCameraOpen,
                onClick = onToggleCamera
            )
            LiveDockButton(
                icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                desc = "Mute",
                active = uiState.isMuted,
                activeColor = GoldAccent,
                onClick = onToggleMute
            )
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(CoralAccent)
                    .clickable { onEndCall() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "End Live", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun LiveDockButton(
    icon: ImageVector,
    desc: String,
    active: Boolean,
    activeColor: Color = TealAccent,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.22f) else DockBg)
            .border(1.dp, if (active) activeColor.copy(alpha = 0.65f) else GlassBorder, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) activeColor else AmsterColors.TextPrimary,
            modifier = Modifier.size(24.dp)
        )
    }
}
