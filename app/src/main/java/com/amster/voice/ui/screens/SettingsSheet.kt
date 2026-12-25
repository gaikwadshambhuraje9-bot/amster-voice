package com.amster.voice.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amster.voice.data.AppSettings
import com.amster.voice.data.ChatModelPreset
import com.amster.voice.data.ModelPreset
import com.amster.voice.data.VoicePreset
import com.amster.voice.ui.theme.AmsterColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    current: AppSettings,
    pcBridgeStatus: String,
    onBack: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onOpenDefaultAssistantSettings: () -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onTestPcBridge: (String, String) -> Unit
) {
    var apiKey by remember(current) { mutableStateOf(current.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var modelId by remember(current) { mutableStateOf(current.modelId) }
    var chatModelId by remember(current) { mutableStateOf(current.chatModelId) }
    var webSearchEnabled by remember(current) { mutableStateOf(current.webSearchEnabled) }
    var wakeWordEnabled by remember(current) { mutableStateOf(current.wakeWordEnabled) }
    var wakePhrases by remember(current) { mutableStateOf(current.wakePhrases) }
    var voiceName by remember(current) { mutableStateOf(current.voiceName) }
    var persona by remember(current) { mutableStateOf(current.systemPersona) }
    var phoneActionsEnabled by remember(current) { mutableStateOf(current.phoneActionsEnabled) }
    var pcEnabled by remember(current) { mutableStateOf(current.pcBridgeEnabled) }
    var pcUrl by remember(current) { mutableStateOf(current.pcBridgeUrl) }
    var pcToken by remember(current) { mutableStateOf(current.pcBridgeToken) }
    var showToken by remember { mutableStateOf(false) }
    var saveHistory by remember(current) { mutableStateOf(current.sendTranscriptsToHistory) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AmsterColors.Cyan,
        unfocusedBorderColor = AmsterColors.SurfaceBorder,
        focusedTextColor = AmsterColors.TextPrimary,
        unfocusedTextColor = AmsterColors.TextPrimary,
        focusedLabelColor = AmsterColors.Cyan,
        unfocusedLabelColor = AmsterColors.TextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmsterColors.Void)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = AmsterColors.TextPrimary
                )
            }
            Text(
                text = "Settings",
                color = AmsterColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            apiKey = apiKey,
                            modelId = modelId,
                            chatModelId = chatModelId,
                            webSearchEnabled = webSearchEnabled,
                            wakeWordEnabled = wakeWordEnabled,
                            wakePhrases = wakePhrases,
                            assistantName = "Amshu",
                            voiceName = voiceName,
                            systemPersona = persona,
                            phoneActionsEnabled = phoneActionsEnabled,
                            pcBridgeEnabled = pcEnabled,
                            pcBridgeUrl = pcUrl,
                            pcBridgeToken = pcToken,
                            sendTranscriptsToHistory = saveHistory
                        )
                    )
                    onBack()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmsterColors.Cyan,
                    contentColor = Color(0xFF04131A)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section: Gemini Live API
            SettingsCard("Gemini Live API") {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Google AI Studio API Key") },
                    placeholder = { Text("AIza…") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key visibility",
                                tint = AmsterColors.TextSecondary
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Stored encrypted on your phone. Get a key at aistudio.google.com/apikey",
                    color = AmsterColors.TextMuted,
                    fontSize = 11.sp
                )

                Text(
                    text = "Live Model",
                    color = AmsterColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModelPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = modelId.equals(preset.modelId, ignoreCase = true),
                            onClick = { modelId = preset.modelId },
                            label = { Text(preset.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmsterColors.Cyan.copy(alpha = 0.22f),
                                selectedLabelColor = AmsterColors.Cyan
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Live Model ID (editable)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section: Online Search & Chat AI
            SettingsCard("Online Search & Chat") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Search Grounding", color = AmsterColors.TextPrimary, fontSize = 14.sp)
                        Text(
                            "Live web results & clickable sources in chat and voice",
                            color = AmsterColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = webSearchEnabled,
                        onCheckedChange = { webSearchEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AmsterColors.Cyan)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChatModelPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = chatModelId.equals(preset.modelId, ignoreCase = true),
                            onClick = { chatModelId = preset.modelId },
                            label = { Text(preset.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmsterColors.Cyan.copy(alpha = 0.22f),
                                selectedLabelColor = AmsterColors.Cyan
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = chatModelId,
                    onValueChange = { chatModelId = it },
                    label = { Text("Search / Chat Model ID") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section: Wake Word (Only listen when called)
            SettingsCard("Wake Word (Only Listen When Called)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hands-Free Wake Word", color = AmsterColors.TextPrimary, fontSize = 14.sp)
                        Text(
                            "Off = mic stays 100% off until you tap Live or the tile",
                            color = AmsterColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = wakeWordEnabled,
                        onCheckedChange = { wakeWordEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AmsterColors.Cyan)
                    )
                }
                OutlinedTextField(
                    value = wakePhrases,
                    onValueChange = { wakePhrases = it },
                    label = { Text("Wake Phrases (comma separated)") },
                    placeholder = { Text("hey amshu, ok amshu, amshu") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Uses Android's local SpeechRecognizer while on-screen. Nothing is sent to Gemini until you say your wake phrase.",
                    color = AmsterColors.TextMuted,
                    fontSize = 11.sp
                )
            }

            // Section: Voice & Personality (name is locked to Amshu)
            SettingsCard("Voice & Personality") {
                Text(
                    text = "Voice Preset",
                    color = AmsterColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoicePreset.entries.forEach { vp ->
                        FilterChip(
                            selected = voiceName.equals(vp.apiName, ignoreCase = true),
                            onClick = { voiceName = vp.apiName },
                            label = { Text("${vp.label} · ${vp.tone}", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmsterColors.Violet.copy(alpha = 0.26f),
                                selectedLabelColor = AmsterColors.TextPrimary
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = persona,
                    onValueChange = { persona = it },
                    label = { Text("Personality / System Instructions") },
                    minLines = 3,
                    maxLines = 5,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section: Phone Control & Privacy Shield
            SettingsCard("Phone Control & Privacy") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Safe Phone Actions",
                            color = AmsterColors.TextPrimary,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Apps, alarms, timers, torch, volume, media, search, maps, drafts & device status",
                            color = AmsterColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = phoneActionsEnabled,
                        onCheckedChange = { phoneActionsEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AmsterColors.Cyan)
                    )
                }

                OutlinedButton(
                    onClick = onOpenDefaultAssistantSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Set as Default Phone Assistant", color = AmsterColors.Cyan)
                }

                OutlinedButton(
                    onClick = onRequestLocationPermission,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Location (for Weather & Distance)", color = AmsterColors.Cyan)
                }

                Text(
                    text = "Tip: You can also add the \"Amshu\" tile to your phone's Quick Settings shade to launch from any app.",
                    color = AmsterColors.TextSecondary,
                    fontSize = 11.sp
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmsterColors.Emerald.copy(alpha = 0.08f))
                        .border(1.dp, AmsterColors.Emerald.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Privacy Shield (Always Enforced)",
                        color = AmsterColors.Emerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Location is used ONLY when you ask for local weather, distance, or maps. NEVER reads SMS/messages, contacts, call logs, notifications, emails, screen content, or gallery files. Calls, texts, emails, and calendar events only open pre-filled drafts for you to confirm.",
                        color = AmsterColors.TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            // Section: Remote PC Control Bridge
            SettingsCard("PC Remote Control") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable PC Control",
                            color = AmsterColors.TextPrimary,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Run voice commands on your Windows PC over Wi-Fi",
                            color = AmsterColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = pcEnabled,
                        onCheckedChange = { pcEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AmsterColors.Cyan)
                    )
                }

                if (pcEnabled) {
                    OutlinedTextField(
                        value = pcUrl,
                        onValueChange = { pcUrl = it },
                        label = { Text("PC Bridge URL") },
                        placeholder = { Text("http://192.168.1.42:8765") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pcToken,
                        onValueChange = { pcToken = it },
                        label = { Text("Bridge Token (optional)") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle token",
                                    tint = AmsterColors.TextSecondary
                                )
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = pcBridgeStatus,
                            color = if (pcBridgeStatus.startsWith("Online")) AmsterColors.Emerald else AmsterColors.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onTestPcBridge(pcUrl, pcToken) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Test", color = AmsterColors.Cyan)
                        }
                    }
                }
            }

            // Section: Privacy & History
            SettingsCard("History & Privacy") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save conversation transcripts",
                            color = AmsterColors.TextPrimary,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Stored locally on your phone only",
                            color = AmsterColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = saveHistory,
                        onCheckedChange = { saveHistory = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AmsterColors.Cyan)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AmsterColors.Surface)
            .border(1.dp, AmsterColors.SurfaceBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = AmsterColors.Cyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp
        )
        content()
    }
}
