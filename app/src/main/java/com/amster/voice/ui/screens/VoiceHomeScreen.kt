package com.amster.voice.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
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
import com.amster.voice.ui.theme.SoraTheme
import java.util.Calendar

@Composable
fun VoiceHomeScreen(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onStartLive: () -> Unit,
    onEndLive: () -> Unit,
    onMinimizeLive: () -> Unit,
    onNewChat: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleDictation: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleSpeakMessage: (String, String) -> Unit,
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
    val c = SoraTheme.colors
    AnimatedContent(
        targetState = uiState.isLiveOverlayOpen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "sora_view",
        modifier = modifier
            .fillMaxSize()
            .background(c.bg)
    ) { showLive ->
        if (showLive) {
            SoraVoiceScreen(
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
            SoraChatHome(
                settings = settings,
                uiState = uiState,
                messages = messages,
                onStartLive = onStartLive,
                onNewChat = onNewChat,
                onToggleDictation = onToggleDictation,
                onToggleWakeWord = onToggleWakeWord,
                onToggleSpeakMessage = onToggleSpeakMessage,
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
private fun SoraChatHome(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onStartLive: () -> Unit,
    onNewChat: () -> Unit,
    onToggleDictation: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleSpeakMessage: (String, String) -> Unit,
    onSnapCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onClearPhoto: () -> Unit,
    onClearFile: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val c = SoraTheme.colors
    var draft by remember { mutableStateOf("") }
    var showAttach by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(messages.size, uiState.isSearching) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Quiet, balanced top bar (like Things / Claude / Apple Notes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "History and memories",
                    tint = c.textPrimary
                )
            }

            Text(
                text = "Sora",
                color = c.textPrimary,
                fontFamily = FontFamily.Serif,
                fontSize = 22.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = (-0.2).sp
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (messages.isNotEmpty()) {
                    IconButton(onClick = onNewChat) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = "New chat",
                            tint = c.textPrimary
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = c.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        // Main Reading Area
        if (messages.isEmpty() && !uiState.isSearching) {
            SoraWelcomeCanvas(
                wakeActive = settings.wakeWordEnabled && uiState.isWakeListening,
                onToggleWakeWord = onToggleWakeWord,
                onPrompt = { p ->
                    when (p) {
                        "LIVE:" -> onStartLive()
                        "FILE:" -> onPickFile()
                        "CAM:" -> onSnapCamera()
                        else -> onSendText(p)
                    }
                },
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
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    SoraMessageItem(
                        message = msg,
                        isSpeaking = uiState.speakingMessageId == msg.id,
                        onSpeak = { onToggleSpeakMessage(msg.id, msg.text) },
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Sora reply", msg.text.replace("**", "")))
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        },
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
                    item(key = "thinking") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 1.8.dp,
                                color = c.accent
                            )
                            Text(
                                text = "Thinking…",
                                color = c.textMuted,
                                fontSize = 14.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                }
            }
        }

        // Bottom Composer Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Subtle dictation strip
            AnimatedVisibility(visible = uiState.isDictating) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(c.accent)
                    )
                    Text(
                        text = uiState.userCaption.ifBlank { "Listening…" },
                        color = c.textPrimary,
                        fontSize = 13.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Done",
                        color = c.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onToggleDictation() }
                    )
                }
            }

            // Quiet error notice
            uiState.errorMessage?.let { err ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.dangerSoft)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = err, color = c.danger, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpenSettings) {
                        Text("Settings", color = c.textPrimary, fontSize = 12.5.sp)
                    }
                }
            }

            // Attachment preview row
            if (uiState.attachedImagePreview != null || uiState.attachedFile != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.attachedImagePreview?.let { jpeg ->
                        val bmp = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }
                        if (bmp != null) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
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
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable { onClearPhoto() }
                                        .padding(2.dp)
                                )
                            }
                        }
                    }
                    uiState.attachedFile?.let { file ->
                        SoraFileChip(file = file, onRemove = onClearFile)
                    }
                }
            }

            // Clean Attach Menu (Camera / Photos / Files)
            AnimatedVisibility(
                visible = showAttach,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(16.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AttachItem(Icons.Rounded.CameraAlt, "Camera", Modifier.weight(1f)) {
                        showAttach = false
                        onSnapCamera()
                    }
                    AttachItem(Icons.Rounded.Image, "Photos", Modifier.weight(1f)) {
                        showAttach = false
                        onPickPhoto()
                    }
                    AttachItem(Icons.Rounded.Description, "Files", Modifier.weight(1f)) {
                        showAttach = false
                        onPickFile()
                    }
                }
            }

            // Warm Tactile Composer Pill
            val hasPayload = draft.isNotBlank() || uiState.attachedImagePreview != null || uiState.attachedFile != null
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(c.surface)
                    .border(
                        1.dp,
                        if (uiState.isDictating) c.accent.copy(alpha = 0.6f) else c.border,
                        RoundedCornerShape(26.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = if (uiState.isDictating) "Listening…" else "Ask anything…",
                            color = c.textMuted,
                            fontSize = 15.5.sp
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        maxLines = 5,
                        textStyle = TextStyle(color = c.textPrimary, fontSize = 15.5.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (hasPayload) {
                                onSendText(draft)
                                draft = ""
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { showAttach = !showAttach },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (showAttach) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = "Add camera, photo, or file",
                                tint = c.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = onSnapCamera,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Camera",
                                tint = c.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onToggleDictation,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isDictating) c.accentSoft else Color.Transparent)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice input",
                                tint = if (uiState.isDictating) c.accent else c.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (hasPayload) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c.accent)
                                    .clickable {
                                        onSendText(draft)
                                        draft = ""
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Send",
                                    tint = c.onAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c.textPrimary)
                                    .clickable { onStartLive() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "Start voice conversation",
                                    tint = c.bg,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoraWelcomeCanvas(
    wakeActive: Boolean,
    onToggleWakeWord: () -> Unit,
    onPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = SoraTheme.colors
    val greeting = remember {
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hr < 12 -> "Good morning"
            hr < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        // Minimal rising-sun emblem matching app icon
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(c.accent),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(c.onAccent)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = greeting,
            color = c.textPrimary,
            fontFamily = FontFamily.Serif,
            fontSize = 32.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "What would you like to work on?",
            color = c.textSecondary,
            fontSize = 16.sp
        )

        Spacer(Modifier.height(14.dp))

        // Quiet wake-word status toggle (zero shouting!)
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (wakeActive) c.accentSoft else c.surfaceAlt)
                .clickable { onToggleWakeWord() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (wakeActive) c.accent else c.textMuted)
            )
            Text(
                text = if (wakeActive) "Listening for “Hey Sora”" else "Tap to enable “Hey Sora”",
                color = if (wakeActive) c.accent else c.textSecondary,
                fontSize = 12.5.sp
            )
        }

        Spacer(Modifier.height(28.dp))

        // Clean hairline editorial prompt rows (feels genuinely human-designed!)
        val prompts = listOf(
            "What’s the weather right now?" to "What's the weather right now?",
            "Set a 5 minute timer for tea" to "Set a 5 minute timer called tea",
            "How far is Mumbai from Pune?" to "Distance from Pune to Mumbai",
            "Convert 100 USD to INR" to "Convert 100 USD to INR",
            "Analyze a PDF or note" to "FILE:"
        )
        prompts.forEachIndexed { idx, (label, action) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPrompt(action) }
                    .padding(vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = c.textPrimary,
                    fontSize = 15.sp
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = c.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            if (idx < prompts.lastIndex) {
                HorizontalDivider(color = c.border, thickness = 0.75.dp)
            }
        }
    }
}

@Composable
private fun AttachItem(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = SoraTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = c.textPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = label, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SoraFileChip(file: AttachedFile, onRemove: () -> Unit) {
    val c = SoraTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Description, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.widthIn(max = 175.dp)) {
            Text(
                text = file.name,
                color = c.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = AttachmentHelper.formatSize(file.sizeBytes),
                color = c.textMuted,
                fontSize = 10.5.sp
            )
        }
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Remove file",
            tint = c.textMuted,
            modifier = Modifier
                .size(16.dp)
                .clickable { onRemove() }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoraMessageItem(
    message: ChatMessage,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onCopy: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val c = SoraTheme.colors
    when (message.role) {
        MessageRole.USER -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 290.dp)
                        .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                        .background(c.userBubble)
                        .padding(horizontal = 15.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = message.text,
                        color = c.textPrimary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    )
                }
            }
        }

        MessageRole.TOOL -> {
            Text(
                text = message.text,
                color = c.textMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        else -> {
            // Unboxed, calm editorial assistant prose — like Claude & real reader apps
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = renderCleanMarkdown(message.text, c.accent),
                    color = c.textPrimary,
                    fontSize = 15.5.sp,
                    lineHeight = 24.sp
                )

                if (message.sources.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        message.sources.forEach { src ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceAlt)
                                    .clickable { onOpenUrl(src.uri) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = src.title,
                                    color = c.textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 175.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = "Open link",
                                    tint = c.textMuted,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }

                // Quiet action bar (Speak / Copy)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = onSpeak, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                            contentDescription = if (isSpeaking) "Stop speaking" else "Read aloud",
                            tint = if (isSpeaking) c.accent else c.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy reply",
                            tint = c.textMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun renderCleanMarkdown(raw: String, accent: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            if (raw.startsWith("**", i)) {
                val end = raw.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(raw.substring(i + 2, end))
                    }
                    i = end + 2
                    continue
                }
            }
            if (raw[i] == '*' && i + 1 < raw.length && raw[i + 1] != ' ') {
                val end = raw.indexOf('*', i + 1)
                if (end > i + 1 && raw[end - 1] != ' ') {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = accent)) {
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
private fun SoraVoiceScreen(
    uiState: LiveUiState,
    onOrbTap: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onCameraFrame: (ByteArray) -> Unit,
    onMinimize: () -> Unit,
    onEndCall: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val c = SoraTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onMinimize) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back to chat", tint = c.textPrimary)
            }
            Text(
                text = "Sora",
                color = c.textPrimary,
                fontFamily = FontFamily.Serif,
                fontSize = 20.sp
            )
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textSecondary, modifier = Modifier.size(20.dp))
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
            val baseOrb = minOf(maxWidth, maxHeight) * 0.58f
            val orbSize = if (uiState.isCameraOpen) baseOrb.coerceIn(104.dp, 156.dp) else baseOrb.coerceIn(150.dp, 240.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                VoiceOrb(
                    phase = uiState.phase,
                    inputLevel = uiState.inputLevel,
                    outputLevel = uiState.outputLevel,
                    size = orbSize,
                    onClick = onOrbTap
                )

                Spacer(Modifier.height(18.dp))

                Text(
                    text = uiState.activeToolLabel ?: uiState.statusHint,
                    color = if (uiState.phase == LivePhase.ERROR) c.danger else c.textSecondary,
                    fontSize = 14.sp
                )

                Spacer(Modifier.height(16.dp))

                if (uiState.userCaption.isNotBlank()) {
                    Text(
                        text = uiState.userCaption,
                        color = c.textMuted,
                        fontSize = 14.5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (uiState.assistantCaption.isNotBlank()) {
                    Text(
                        text = renderCleanMarkdown(uiState.assistantCaption, c.accent),
                        color = c.textPrimary,
                        fontSize = 16.5.sp,
                        lineHeight = 24.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
        }

        // Restrained circular dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VoiceDockCircle(
                icon = if (uiState.isCameraOpen) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                label = "Camera",
                active = uiState.isCameraOpen,
                onClick = onToggleCamera
            )
            VoiceDockCircle(
                icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                label = "Mute",
                active = uiState.isMuted,
                onClick = onToggleMute
            )
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(c.textPrimary)
                    .clickable { onEndCall() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "End voice", tint = c.bg, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun VoiceDockCircle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val c = SoraTheme.colors
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(if (active) c.accentSoft else c.surfaceAlt)
            .border(1.dp, if (active) c.accent.copy(alpha = 0.45f) else c.border, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) c.accent else c.textPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}
