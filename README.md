# Amster Voice — Native Android Assistant (Gemini Live)

A Gemini-inspired native Android voice assistant built with **Kotlin + Jetpack Compose + Gemini Live API (`BidiGenerateContent` WebSocket)**, featuring:

- **Full-screen animated glowing Voice Orb** that reacts to your voice and the assistant's audio in real time, with natural barge-in (interrupt anytime) and live captions.
- **Live Camera Vision & Photo Attach** (CameraX frame streaming + gallery photo picker) so you can point your phone or share a photo and ask about it.
- **Remote Windows PC Control** connected directly to your existing `voice-control` **Amster** desktop assistant via a token-authenticated local Wi-Fi bridge.
- **Long-term Memory, Chat History & Custom Identity** — encrypted API key storage, editable assistant name/persona, selectable Gemini Live voices, persistent local chat transcripts, and voice-managed memories (*"Remember that I prefer concise answers"* / *"Forget my coffee order"*).

## Project Layout

```text
amster-android/
├── gradle/libs.versions.toml      # AGP 8.7.3, Kotlin 2.0.21, Compose BOM, OkHttp, CameraX
├── settings.gradle.kts
├── build.gradle.kts
└── app/src/main/
    ├── AndroidManifest.xml
    ├── res/xml/network_security_config.xml
    └── java/com/amster/voice/
        ├── MainActivity.kt        # Edge-to-edge host, mic/camera permissions, photo picker
        ├── AssistantViewModel.kt  # Coordinates Live WS, PCM audio, tools, memory, history
        ├── audio/AudioStreamEngine.kt
        ├── camera/ImageEncoder.kt
        ├── data/                  # Models, encrypted SettingsStore, JSON History/MemoryStore
        ├── network/               # GeminiLiveClient (WebSocket) & PcBridgeClient (REST)
        └── ui/                    # Theme, VoiceOrb, CameraVisionPreview, Home/History/Settings
```

## 1. Open & Build in Android Studio

1. Open **Android Studio** (Ladybug / 2024.2 or newer recommended).
2. Click **Open** and select the cloned `amster-voice` folder.
3. Wait for Gradle Sync to finish (it will fetch dependencies and Gradle 8.9 automatically).
   - If Android Studio asks to generate a Gradle wrapper or select a JDK, choose **JDK 17** (bundled **JetBrains Runtime** works out of the box).
4. Plug in your Android phone (with **USB Debugging** enabled in Developer Options) and click **Run ▶** to install **Amster** directly on your phone.
   - Minimum Android version: **Android 8.0 (API 26)**.

## 2. Configure Gemini Live API

1. Create an API key in **Google AI Studio**: `https://aistudio.google.com/apikey`
2. Open the **Amster** app on your phone → tap the **⚙ Settings** icon.
3. Paste your API key (stored encrypted on-device via `EncryptedSharedPreferences`).
4. Pick your **Live Model** (default `gemini-4-live`, with quick presets for `gemini-live-1`, `gemini-3.8-live`, and `gemini-2.5-flash-native-audio-preview-09-2025`, plus editable model ID).
5. Customize your **Assistant Name**, **Voice Preset** (`Charon`, `Kore`, `Puck`, `Aoede`, `Fenrir`, `Zephyr`, `Orus`, `Leda`), and **Personality**.
6. Tap **Save**, then tap the glowing orb on the home screen to start talking!

## 3. Connect Remote PC Control (Optional)

The app supports an optional local Wi-Fi HTTP bridge (`X-Amster-Token` header) with these endpoints:

- `GET /health` → `{ "ok": true, "app": "Amster", "hostname": "..." }`
- `POST /command` → body `{ "command": "open vs code" }` → `{ "ok": true, "message": "...", "action": "...", "needs_confirm": false }`
- `POST /confirm` → body `{ "confirmed": true }` → resolves a pending confirmation

If you run your own compatible PC bridge server:

1. Start the bridge on your PC and note the **URL** (e.g. `http://192.168.1.42:8765`) and **Token**.
2. In the Android app **Settings → Amster PC Remote Control**, turn on **Enable PC Control**, enter the URL and Token, and tap **Test**.
3. While talking you can say things like:
   - *"Open VS Code on my PC"*
   - *"Set my PC volume to 40"*
   - *"Take a screenshot on my PC"*
   - *"What's my PC battery status?"*

## Notes

- All API calls to `generativelanguage.googleapis.com` use TLS (`wss://`). Cleartext `http://` is only used for your local Wi-Fi PC bridge.
- Conversations and memories are stored locally on your phone (`filesDir/amster_conversations.json` and `amster_memories.json`).
