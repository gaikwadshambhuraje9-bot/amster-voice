package com.amster.voice.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amster.voice.data.AppSettings
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.LivePhase
import com.amster.voice.data.LiveUiState
import com.amster.voice.data.MessageRole
import com.amster.voice.ui.components.CameraVisionPreview
import com.amster.voice.ui.components.VoiceOrb
import com.amster.voice.ui.theme.AmsterColors

@Composable
fun VoiceHomeScreen(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onOrbOrCallTap: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onCameraFrame: (ByteArray) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTranscript by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    val isLive = uiState.phase != LivePhase.DISCONNECTED && uiState.phase != LivePhase.ERROR
    val pcOnline = uiState.pcBridgeStatus.startsWith("Online", ignoreCase = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0F1F),
                        AmsterColors.Void,
                        Color(0xFF06070D)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Top header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AmsterColors.Surface)
                    .border(1.dp, AmsterColors.SurfaceBorder, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "History and memories",
                    tint = AmsterColors.TextPrimary
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = settings.assistantName,
                        color = AmsterColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    )
                    if (settings.pcBridgeEnabled && settings.pcBridgeUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (pcOnline) AmsterColors.Emerald else AmsterColors.Amber)
                        )
                    }
                }
                Text(
                    text = if (isLive) "Live · ${settings.voiceName}" else "Ready · ${settings.modelId}",
                    color = AmsterColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AmsterColors.Surface)
                    .border(1.dp, AmsterColors.SurfaceBorder, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = AmsterColors.TextPrimary
                )
            }
        }

        // 2. Optional live camera vision preview
        AnimatedVisibility(visible = uiState.isCameraOpen) {
            Column {
                Spacer(Modifier.height(10.dp))
                CameraVisionPreview(
                    onFrameJpeg = onCameraFrame,
                    onClose = onToggleCamera
                )
            }
        }

        // 3. Center stage: Orb OR expanded transcript
        if (showTranscript) {
            TranscriptPanel(
                assistantName = settings.assistantName,
                messages = messages,
                liveUser = uiState.userCaption,
                liveAssistant = uiState.assistantCaption,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val baseOrb = minOf(maxWidth, maxHeight) * 0.62f
                val orbSize = if (uiState.isCameraOpen) {
                    baseOrb.coerceIn(110.dp, 168.dp)
                } else {
                    baseOrb.coerceIn(136.dp, 256.dp)
                }
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Transient tool pill (memory saved / phone / PC action executed)
                    AnimatedVisibility(
                        visible = uiState.activeToolLabel != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(bottom = 12.dp)
                                .clip(CircleShape)
                                .background(AmsterColors.SurfaceElevated)
                                .border(1.dp, AmsterColors.Cyan.copy(alpha = 0.4f), CircleShape)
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
                                tint = AmsterColors.Cyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = uiState.activeToolLabel.orEmpty(),
                                color = AmsterColors.TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    VoiceOrb(
                        phase = uiState.phase,
                        inputLevel = uiState.inputLevel,
                        outputLevel = uiState.outputLevel,
                        size = orbSize,
                        onClick = onOrbOrCallTap
                    )

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = uiState.statusHint,
                        color = if (uiState.phase == LivePhase.ERROR) AmsterColors.Amber else AmsterColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    // Error card with quick Settings shortcut
                    uiState.errorMessage?.let { err ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = AmsterColors.Red.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AmsterColors.Red.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = err,
                                    color = AmsterColors.TextPrimary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onOpenSettings) {
                                    Text("Settings", color = AmsterColors.Cyan, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Live captions preview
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
                            text = uiState.assistantCaption,
                            color = AmsterColors.TextPrimary,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }
                }
            }
        }

        // 4. Optional attached photo thumbnail preview
        uiState.attachedImagePreview?.let { jpeg ->
            val bitmap = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }
            if (bitmap != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, AmsterColors.Cyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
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
                                .background(Color.Black.copy(alpha = 0.7f))
                                .clickable { onClearPhoto() }
                                .padding(2.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Photo ready — ask a question or hit send",
                        color = AmsterColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 5. Text input bar (great for quiet rooms or quick PC commands)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(AmsterColors.Surface)
                .border(1.dp, AmsterColors.SurfaceBorder, RoundedCornerShape(26.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPickPhoto,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "Attach photo",
                    tint = AmsterColors.TextSecondary
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            ) {
                if (draftText.isEmpty()) {
                    Text(
                        text = "Ask ${settings.assistantName} or control PC…",
                        color = AmsterColors.TextMuted,
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    singleLine = true,
                    textStyle = TextStyle(color = AmsterColors.TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(AmsterColors.Cyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (draftText.isNotBlank() || uiState.attachedImagePreview != null) {
                            onSendText(draftText)
                            draftText = ""
                        }
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            IconButton(
                onClick = {
                    if (draftText.isNotBlank() || uiState.attachedImagePreview != null) {
                        onSendText(draftText)
                        draftText = ""
                    }
                },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (draftText.isNotBlank() || uiState.attachedImagePreview != null) {
                            AmsterColors.Cyan
                        } else {
                            Color.Transparent
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = "Send",
                    tint = if (draftText.isNotBlank() || uiState.attachedImagePreview != null) {
                        Color(0xFF04131A)
                    } else {
                        AmsterColors.TextMuted
                    },
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 6. Bottom Gemini-Live style action dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockCircleButton(
                icon = if (uiState.isCameraOpen) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                contentDescription = "Live camera",
                active = uiState.isCameraOpen,
                onClick = onToggleCamera
            )

            DockCircleButton(
                icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                contentDescription = "Mute mic",
                active = uiState.isMuted,
                activeColor = AmsterColors.Amber,
                onClick = onToggleMute
            )

            // Primary Start / End Live Voice button
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(
                        if (isLive) {
                            Brush.linearGradient(listOf(AmsterColors.Red, Color(0xFFDC2626)))
                        } else {
                            Brush.linearGradient(listOf(AmsterColors.Cyan, AmsterColors.Violet))
                        }
                    )
                    .clickable { onOrbOrCallTap() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLive) Icons.Rounded.CallEnd else Icons.Rounded.GraphicEq,
                    contentDescription = if (isLive) "End voice session" else "Start voice session",
                    tint = if (isLive) Color.White else Color(0xFF04131A),
                    modifier = Modifier.size(30.dp)
                )
            }

            DockCircleButton(
                icon = Icons.Rounded.Forum,
                contentDescription = "Toggle transcript",
                active = showTranscript,
                onClick = { showTranscript = !showTranscript }
            )
        }
    }
}

@Composable
private fun DockCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color = AmsterColors.Cyan,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.2f) else AmsterColors.Surface)
            .border(
                1.dp,
                if (active) activeColor.copy(alpha = 0.7f) else AmsterColors.SurfaceBorder,
                CircleShape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) activeColor else AmsterColors.TextPrimary,
            modifier = Modifier.size(23.dp)
        )
    }
}

@Composable
private fun TranscriptPanel(
    assistantName: String,
    messages: List<ChatMessage>,
    liveUser: String,
    liveAssistant: String,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, liveUser, liveAssistant) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(AmsterColors.Surface.copy(alpha = 0.72f))
            .border(1.dp, AmsterColors.SurfaceBorder, RoundedCornerShape(22.dp)),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (messages.isEmpty() && liveUser.isBlank() && liveAssistant.isBlank()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Your live conversation transcript will appear here.",
                        color = AmsterColors.TextMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        items(messages, key = { it.id }) { msg ->
            ChatBubble(assistantName = assistantName, role = msg.role, text = msg.text)
        }
        item(key = "live-tail") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (liveUser.isNotBlank()) {
                    ChatBubble(assistantName = assistantName, role = MessageRole.USER, text = liveUser)
                }
                if (liveAssistant.isNotBlank()) {
                    ChatBubble(
                        assistantName = assistantName,
                        role = MessageRole.ASSISTANT,
                        text = liveAssistant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    assistantName: String,
    role: MessageRole,
    text: String
) {
    val isUser = role == MessageRole.USER
    val isTool = role == MessageRole.TOOL
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = when {
            isUser -> Alignment.End
            isTool -> Alignment.CenterHorizontally
            else -> Alignment.Start
        }
    ) {
        if (isTool) {
            Text(
                text = text,
                color = AmsterColors.Cyan,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AmsterColors.Cyan.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        } else {
            Text(
                text = if (isUser) "You" else assistantName,
                color = AmsterColors.TextMuted,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isUser) AmsterColors.Indigo.copy(alpha = 0.35f)
                        else AmsterColors.SurfaceElevated
                    )
                    .border(
                        1.dp,
                        if (isUser) AmsterColors.Indigo.copy(alpha = 0.45f)
                        else AmsterColors.SurfaceBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 13.dp, vertical = 9.dp)
            ) {
                Text(
                    text = text,
                    color = AmsterColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }
    }
}
