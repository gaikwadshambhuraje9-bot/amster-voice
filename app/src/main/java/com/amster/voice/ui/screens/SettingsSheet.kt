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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amster.voice.data.AppSettings
import com.amster.voice.data.ChatModelPreset
import com.amster.voice.data.ModelPreset
import com.amster.voice.data.VoicePreset
import com.amster.voice.ui.theme.SoraTheme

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
    val c = SoraTheme.colors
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
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.border,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = c.accent,
        unfocusedLabelColor = c.textSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
            }
            Text(
                text = "Settings",
                color = c.textPrimary,
                fontFamily = FontFamily.Serif,
                fontSize = 20.sp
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
                            assistantName = "Sora",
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
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Medium)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsCard("Wake Word") {
                SettingToggleRow(
                    title = "Hands-free “Hey Sora”",
                    subtitle = "Off keeps the microphone completely closed until you tap it",
                    checked = wakeWordEnabled,
                    onCheckedChange = { wakeWordEnabled = it }
                )
                OutlinedTextField(
                    value = wakePhrases,
                    onValueChange = { wakePhrases = it },
                    label = { Text("Wake phrases") },
                    placeholder = { Text("hey sora, ok sora, sora") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SettingsCard("Phone & Privacy") {
                SettingToggleRow(
                    title = "Phone actions",
                    subtitle = "Clock timers & alarms, brightness, DND, flashlight, apps & drafts",
                    checked = phoneActionsEnabled,
                    onCheckedChange = { phoneActionsEnabled = it }
                )
                OutlinedButton(
                    onClick = onOpenDefaultAssistantSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Set as default assistant", color = c.textPrimary)
                }
                OutlinedButton(
                    onClick = onRequestLocationPermission,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow location (weather & distance)", color = c.textPrimary)
                }
                Text(
                    text = "Tip: Add the “Sora” tile to Quick Settings to open it from any app.",
                    color = c.textSecondary,
                    fontSize = 12.sp
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.successSoft)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Privacy promise",
                        color = c.success,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Location is used only when you ask for local weather or distance. Sora never reads SMS, contacts, call logs, notifications, emails, or gallery files.",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            SettingsCard("Web & Search") {
                SettingToggleRow(
                    title = "Live web analysis",
                    subtitle = "Analyze live web results, weather, currency & distance inside the app",
                    checked = webSearchEnabled,
                    onCheckedChange = { webSearchEnabled = it }
                )
            }

            SettingsCard("Style & Voice") {
                Text("Gemini Live voice", color = c.textSecondary, fontSize = 12.5.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoicePreset.entries.forEach { vp ->
                        FilterChip(
                            selected = voiceName.equals(vp.apiName, ignoreCase = true),
                            onClick = { voiceName = vp.apiName },
                            label = { Text(vp.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accent
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = persona,
                    onValueChange = { persona = it },
                    label = { Text("Tone & instructions") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SettingsCard("Optional Gemini API Key") {
                Text(
                    text = "Sora works without a key. Add your own Google AI Studio key to unlock Gemini Live audio & image vision.",
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API key") },
                    placeholder = { Text("AIza…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key",
                                tint = c.textSecondary
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModelPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = modelId.equals(preset.modelId, ignoreCase = true),
                            onClick = { modelId = preset.modelId },
                            label = { Text(preset.label, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accent
                            )
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChatModelPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = chatModelId.equals(preset.modelId, ignoreCase = true),
                            onClick = { chatModelId = preset.modelId },
                            label = { Text(preset.label, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accent
                            )
                        )
                    }
                }
            }

            SettingsCard("PC Bridge (Optional)") {
                SettingToggleRow(
                    title = "Enable PC control",
                    subtitle = "Run commands on your Windows PC over Wi-Fi",
                    checked = pcEnabled,
                    onCheckedChange = { pcEnabled = it }
                )
                if (pcEnabled) {
                    OutlinedTextField(
                        value = pcUrl,
                        onValueChange = { pcUrl = it },
                        label = { Text("Bridge URL") },
                        placeholder = { Text("http://192.168.1.42:8765") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pcToken,
                        onValueChange = { pcToken = it },
                        label = { Text("Token") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle token",
                                    tint = c.textSecondary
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
                            color = if (pcBridgeStatus.startsWith("Online")) c.success else c.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { onTestPcBridge(pcUrl, pcToken) }, shape = RoundedCornerShape(10.dp)) {
                            Text("Test", color = c.textPrimary)
                        }
                    }
                }
            }

            SettingsCard("History") {
                SettingToggleRow(
                    title = "Save chat history",
                    subtitle = "Stored locally on this phone only",
                    checked = saveHistory,
                    onCheckedChange = { saveHistory = it }
                )
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = SoraTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, color = c.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = c.textMuted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.accent
            )
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val c = SoraTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Text(
            text = title,
            color = c.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        content()
    }
}
