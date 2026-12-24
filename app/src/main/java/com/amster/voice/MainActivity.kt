package com.amster.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amster.voice.ui.screens.HistoryMemoryScreen
import com.amster.voice.ui.screens.SettingsScreen
import com.amster.voice.ui.screens.VoiceHomeScreen
import com.amster.voice.ui.theme.AmsterTheme

private enum class AppScreen { HOME, HISTORY, SETTINGS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            AmsterTheme {
                val vm: AssistantViewModel = viewModel()
                val settings by vm.settings.collectAsState()
                val uiState by vm.uiState.collectAsState()
                val activeConversation by vm.activeConversation.collectAsState()
                val conversations by vm.conversations.collectAsState()
                val memories by vm.memories.collectAsState()

                var screen by remember { mutableStateOf(AppScreen.HOME) }

                val audioPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) vm.toggleSession()
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) vm.setCameraOpen(true)
                }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    uri?.let { vm.attachPhotoFromUri(it) }
                }

                when (screen) {
                    AppScreen.HOME -> VoiceHomeScreen(
                        settings = settings,
                        uiState = uiState,
                        messages = activeConversation.messages,
                        onOrbOrCallTap = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                vm.toggleSession()
                            } else {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onToggleMute = vm::toggleMute,
                        onToggleCamera = {
                            if (uiState.isCameraOpen) {
                                vm.setCameraOpen(false)
                            } else {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    this,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    vm.setCameraOpen(true)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        },
                        onCameraFrame = vm::onCameraFrame,
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onClearPhoto = vm::clearAttachedPhoto,
                        onSendText = vm::sendTextMessage,
                        onOpenHistory = { screen = AppScreen.HISTORY },
                        onOpenSettings = { screen = AppScreen.SETTINGS }
                    )

                    AppScreen.HISTORY -> HistoryMemoryScreen(
                        assistantName = settings.assistantName,
                        conversations = conversations,
                        memories = memories,
                        onBack = { screen = AppScreen.HOME },
                        onNewChat = vm::startNewConversation,
                        onOpenConversation = vm::openConversation,
                        onDeleteConversation = vm::deleteConversation,
                        onClearHistory = vm::clearHistory,
                        onAddMemory = vm::addManualMemory,
                        onDeleteMemory = vm::deleteMemory,
                        onClearMemories = vm::clearMemories
                    )

                    AppScreen.SETTINGS -> SettingsScreen(
                        current = settings,
                        pcBridgeStatus = uiState.pcBridgeStatus,
                        onBack = { screen = AppScreen.HOME },
                        onSave = vm::saveSettings,
                        onTestPcBridge = { url, token ->
                            vm.testPcBridge(silent = false, overrideUrl = url, overrideToken = token)
                        }
                    )
                }
            }
        }
    }
}
