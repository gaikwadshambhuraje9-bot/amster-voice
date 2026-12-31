package com.amster.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.amster.voice.data.LivePhase
import com.amster.voice.system.AmsterTileService
import com.amster.voice.ui.screens.HistoryMemoryScreen
import com.amster.voice.ui.screens.SettingsScreen
import com.amster.voice.ui.screens.VoiceHomeScreen
import com.amster.voice.ui.theme.AmsterTheme

private enum class AppScreen { HOME, HISTORY, SETTINGS }

class MainActivity : ComponentActivity() {

    private val vm: AssistantViewModel by viewModels()
    private var assistTriggerCount = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (isAssistIntent(intent)) {
            assistTriggerCount.intValue += 1
        }

        setContent {
            AmsterTheme {
                val settings by vm.settings.collectAsState()
                val uiState by vm.uiState.collectAsState()
                val activeConversation by vm.activeConversation.collectAsState()
                val conversations by vm.conversations.collectAsState()
                val memories by vm.memories.collectAsState()
                val trigger by assistTriggerCount

                var screen by remember { mutableStateOf(AppScreen.HOME) }
                var pendingAction by remember { mutableStateOf<String?>(null) }

                val audioPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    vm.updateMicPermission(granted)
                    if (granted) {
                        when (pendingAction) {
                            "wake" -> vm.toggleWakeWord()
                            "dictate" -> vm.toggleInlineDictation()
                            else -> vm.startLiveSession()
                        }
                    }
                    pendingAction = null
                }

                val cameraSnapLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    bitmap?.let { vm.attachCameraBitmap(it) }
                }

                var pendingCameraMode by remember { mutableStateOf<String?>(null) }
                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        if (pendingCameraMode == "snap") {
                            cameraSnapLauncher.launch(null)
                        } else {
                            vm.setCameraOpen(true)
                        }
                    }
                    pendingCameraMode = null
                }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    uri?.let { vm.attachPhotoFromUri(it) }
                }

                val filePickerLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    uri?.let { vm.attachFileFromUri(it) }
                }

                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { }

                LaunchedEffect(Unit) {
                    val hasMic = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    vm.updateMicPermission(hasMic)
                }

                LaunchedEffect(trigger) {
                    if (trigger > 0) {
                        screen = AppScreen.HOME
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic && (uiState.phase == LivePhase.DISCONNECTED || uiState.phase == LivePhase.ERROR)) {
                            vm.startLiveSession()
                        } else if (!hasMic) {
                            pendingAction = "live"
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }

                when (screen) {
                    AppScreen.HOME -> VoiceHomeScreen(
                        settings = settings,
                        uiState = uiState,
                        messages = activeConversation.messages,
                        onStartLive = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                vm.updateMicPermission(true)
                                vm.startLiveSession()
                            } else {
                                pendingAction = "live"
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onEndLive = vm::endLiveSession,
                        onMinimizeLive = vm::minimizeLiveOverlay,
                        onNewChat = vm::startNewConversation,
                        onToggleMute = vm::toggleMute,
                        onToggleDictation = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                vm.toggleInlineDictation()
                            } else {
                                pendingAction = "dictate"
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onToggleWakeWord = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic || settings.wakeWordEnabled) {
                                vm.toggleWakeWord()
                            } else {
                                pendingAction = "wake"
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onToggleSpeakMessage = vm::toggleSpeakMessage,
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
                                    pendingCameraMode = "live"
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        },
                        onCameraFrame = vm::onCameraFrame,
                        onSnapCamera = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                cameraSnapLauncher.launch(null)
                            } else {
                                pendingCameraMode = "snap"
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickFile = {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onClearPhoto = vm::clearAttachedPhoto,
                        onClearFile = vm::clearAttachedFile,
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
                        onOpenDefaultAssistantSettings = {
                            runCatching {
                                startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                            }.onFailure {
                                runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                            }
                        },
                        onRequestLocationPermission = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        onTestPcBridge = { url, token ->
                            vm.testPcBridge(silent = false, overrideUrl = url, overrideToken = token)
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        vm.updateMicPermission(hasMic)
        vm.onForegroundChanged(true)
    }

    override fun onPause() {
        vm.onForegroundChanged(false)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isAssistIntent(intent)) {
            assistTriggerCount.intValue += 1
        }
    }

    private fun isAssistIntent(intent: Intent?): Boolean {
        return when (intent?.action) {
            Intent.ACTION_ASSIST,
            Intent.ACTION_VOICE_COMMAND,
            "android.intent.action.VOICE_ASSIST",
            AmsterTileService.ACTION_START_VOICE -> true
            else -> false
        }
    }
}
