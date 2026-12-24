package com.amster.voice.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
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
import com.amster.voice.data.WebSource
import com.amster.voice.ui.components.CameraVisionPreview
import com.amster.voice.ui.components.VoiceOrb
import com.amster.voice.ui.theme.AmsterColors

private val GeminiBlue = Color(0xFF4285F4)
private val GeminiViolet = Color(0xFF9B72CB)
private val GeminiRose = Color(0xFFD96570)
private val GeminiBg = Color(0xFF0B0D12)
private val GeminiSurface = Color(0xFF151821)
private val GeminiPill = Color(0xFF1D2230)
private val GeminiBorder = Color(0xFF283044)
private val GeminiGradient = Brush.linearGradient(listOf(GeminiBlue, GeminiViolet, GeminiRose))

@Composable
fun VoiceHomeScreen(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onStartLive: () -> Unit,
    onEndLive: () -> Unit,
    onMinimizeLive: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleCamera: () -> Unit,
    onCameraFrame: (ByteArray) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showLiveOverlay = uiState.isLiveOverlayOpen

    AnimatedContent(
        targetState = showLiveOverlay,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "home_live_switch",
        modifier = modifier
            .fillMaxSize()
            .background(GeminiBg)
    ) { isLiveScreen ->
        if (isLiveScreen) {
            GeminiLiveOverlay(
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
            GeminiSearchHome(
                settings = settings,
                uiState = uiState,
                messages = messages,
                onStartLive = onStartLive,
                onToggleWakeWord = onToggleWakeWord,
                onPickPhoto = onPickPhoto,
                onClearPhoto = onClearPhoto,
                onSendText = onSendText,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

@Composable
private fun GeminiSearchHome(
    settings: AppSettings,
    uiState: LiveUiState,
    messages: List<ChatMessage>,
    onStartLive: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onSendText: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(messages.size, uiState.isSearching) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101320), GeminiBg, Color(0xFF090B10))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // 1. Gemini Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Chats & Memories",
                    tint = AmsterColors.TextPrimary
                )
            }

            // Brand wordmark + quick Wake/Standby pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = GeminiBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = settings.assistantName,
                        color = AmsterColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    )
                }

                // Wake-word standby toggle pill (only listens when Wake is ON or Live is tapped!)
                val wakeOn = settings.wakeWordEnabled && uiState.isWakeListening
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (wakeOn) GeminiBlue.copy(alpha = 0.18f) else GeminiSurface
                        )
                        .border(
                            1.dp,
                            if (wakeOn) GeminiBlue.copy(alpha = 0.55f) else GeminiBorder,
                            CircleShape
                        )
                        .clickable { onToggleWakeWord() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (wakeOn) AmsterColors.Emerald else AmsterColors.TextMuted)
                    )
                    Text(
                        text = if (wakeOn) "Wake" else "Standby",
                        color = if (wakeOn) AmsterColors.TextPrimary else AmsterColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            IconButton(onClick = onOpenSettings) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(GeminiSurface)
                        .border(1.dp, GeminiBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = AmsterColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 2. Main Scroll Area (Empty Hero OR Chat + Grounded Search Feed)
        if (messages.isEmpty() && !uiState.isSearching) {
            GeminiWelcomeHero(
                assistantName = settings.assistantName,
                webSearchEnabled = settings.webSearchEnabled,
                wakeWordEnabled = settings.wakeWordEnabled,
                hasApiKey = settings.apiKey.isNotBlank(),
                onPromptClick = { prompt ->
                    if (prompt.startsWith("LIVE:")) {
                        onStartLive()
                    } else {
                        onSendText(prompt)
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    GeminiMessageRow(
                        assistantName = settings.assistantName,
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
                    item(key = "searching-indicator") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = GeminiBlue
                            )
                            Text(
                                text = if (settings.webSearchEnabled) "Searching the web & thinking…" else "Thinking…",
                                color = AmsterColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        // Inline API error banner if missing key or REST error
        uiState.errorMessage?.let { err ->
            Surface(
                color = AmsterColors.Red.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .border(1.dp, AmsterColors.Red.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = err,
                        color = AmsterColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenSettings) {
                        Text("Settings", color = GeminiBlue, fontSize = 12.sp)
                    }
                }
            }
        }

        // Attached photo preview pill
        uiState.attachedImagePreview?.let { jpeg ->
            val bmp = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }
            if (bmp != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp, start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, GeminiBlue.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove image",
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
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Image attached · ask anything about it",
                        color = AmsterColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 3. Signature Floating Gemini Bottom Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(GeminiPill)
                .border(1.dp, GeminiBorder, RoundedCornerShape(30.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPickPhoto,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Attach photo",
                    tint = AmsterColors.TextSecondary
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "Ask ${settings.assistantName}",
                        color = AmsterColors.TextMuted,
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = false,
                    maxLines = 4,
                    textStyle = TextStyle(color = AmsterColors.TextPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(GeminiBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (draft.isNotBlank() || uiState.attachedImagePreview != null) {
                            onSendText(draft)
                            draft = ""
                        }
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (draft.isNotBlank() || uiState.attachedImagePreview != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(GeminiBlue)
                        .clickable {
                            onSendText(draft)
                            draft = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = onStartLive,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Talk",
                        tint = AmsterColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(2.dp))
                // Glowing Gemini Live Voice trigger
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(GeminiGradient)
                        .clickable { onStartLive() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Live voice mode",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GeminiWelcomeHero(
    assistantName: String,
    webSearchEnabled: Boolean,
    wakeWordEnabled: Boolean,
    hasApiKey: Boolean,
    onPromptClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = GeminiViolet,
            modifier = Modifier.size(34.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Hello,",
            style = TextStyle(
                brush = GeminiGradient,
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        Text(
            text = "How can $assistantName help today?",
            color = AmsterColors.TextPrimary.copy(alpha = 0.86f),
            fontSize = 24.sp,
            fontWeight = FontWeight.Normal,
            lineHeight = 30.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = buildString {
                if (!hasApiKey) append("Free Built-In Mode (no key needed) · ")
                else if (webSearchEnabled) append("Gemini Search ON · ")
                append(if (wakeWordEnabled) "Wake word ON" else "Mic off until you call")
            },
            color = AmsterColors.TextMuted,
            fontSize = 12.sp
        )

        if (!hasApiKey) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AmsterColors.Emerald.copy(alpha = 0.10f))
                    .border(1.dp, AmsterColors.Emerald.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Ready to use right now — no API key required! Optional: add a Gemini key in Settings for Gemini Live voice & camera vision.",
                    color = AmsterColors.TextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = AmsterColors.Emerald,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        // Horizontal Gemini suggestion cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SuggestionCard(
                icon = Icons.Rounded.Language,
                text = "Who is Albert Einstein?",
                onClick = { onPromptClick("Who is Albert Einstein?") }
            )
            SuggestionCard(
                icon = Icons.Rounded.BatteryChargingFull,
                text = "Check my battery & phone status",
                onClick = { onPromptClick("Check my battery status") }
            )
            SuggestionCard(
                icon = Icons.Rounded.Timer,
                text = "Set a 5 minute timer",
                onClick = { onPromptClick("Set a 5 minute timer") }
            )
            SuggestionCard(
                icon = Icons.Rounded.FlashlightOn,
                text = "Turn on flashlight",
                onClick = { onPromptClick("Turn on flashlight") }
            )
            SuggestionCard(
                icon = Icons.Rounded.GraphicEq,
                text = "Talk to Amster",
                onClick = { onPromptClick("LIVE:") }
            )
        }
    }
}

@Composable
private fun SuggestionCard(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .height(104.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(GeminiSurface)
            .border(1.dp, GeminiBorder, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            color = AmsterColors.TextPrimary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(GeminiPill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GeminiBlue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiMessageRow(
    assistantName: String,
    message: ChatMessage,
    onOpenUrl: (String) -> Unit
) {
    when (message.role) {
        MessageRole.USER -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 290.dp)
                        .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                        .background(GeminiPill)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = message.text,
                        color = AmsterColors.TextPrimary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    )
                }
            }
        }

        MessageRole.TOOL -> {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = message.text,
                    color = GeminiBlue,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(GeminiBlue.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        else -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(GeminiGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = assistantName,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = message.text,
                        color = AmsterColors.TextPrimary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )

                    if (message.searchQueries.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = AmsterColors.TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Searched: ${message.searchQueries.joinToString(" · ")}",
                                color = AmsterColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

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

@Composable
private fun SourceChip(source: WebSource, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(GeminiSurface)
            .border(1.dp, GeminiBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = source.title,
            color = AmsterColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp)
        )
        Icon(
            imageVector = Icons.Rounded.OpenInNew,
            contentDescription = "Open source",
            tint = GeminiBlue,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun GeminiLiveOverlay(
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
                Brush.verticalGradient(listOf(Color(0xFF0E1324), GeminiBg, Color(0xFF07080D)))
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
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "Back to chat",
                    tint = AmsterColors.TextPrimary
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = GeminiBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${settings.assistantName} Live",
                    color = AmsterColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = AmsterColors.TextPrimary
                )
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
                            .background(GeminiPill)
                            .border(1.dp, GeminiBlue.copy(alpha = 0.45f), CircleShape)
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
                            tint = GeminiBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = uiState.activeToolLabel.orEmpty(),
                            color = AmsterColors.TextPrimary,
                            fontSize = 12.sp
                        )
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
                    color = if (uiState.phase == LivePhase.ERROR) AmsterColors.Amber else AmsterColors.TextSecondary,
                    fontSize = 14.sp
                )

                uiState.errorMessage?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = AmsterColors.Red.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmsterColors.Red.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = err, color = AmsterColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = onOpenSettings) {
                                Text("Settings", color = GeminiBlue, fontSize = 12.sp)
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
                        text = uiState.assistantCaption,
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

        // Bottom Gemini Live dock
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
                activeColor = AmsterColors.Amber,
                onClick = onToggleMute
            )
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(AmsterColors.Red)
                    .clickable { onEndCall() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "End Live",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveDockButton(
    icon: ImageVector,
    desc: String,
    active: Boolean,
    activeColor: Color = GeminiBlue,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.22f) else GeminiPill)
            .border(1.dp, if (active) activeColor.copy(alpha = 0.65f) else GeminiBorder, CircleShape)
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
