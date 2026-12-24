# Amster Voice — Privacy-First Android Assistant (Gemini Live)

A Gemini-inspired native Android voice assistant built with **Kotlin + Jetpack Compose + Gemini Live API (`BidiGenerateContent` WebSocket)**. Designed to run on virtually **all Android phones (Android 7.0 – 15+ / API 24–35)** with Gemini-style phone controls while strictly protecting your private data.

## Features

- **Gemini-Style Search & AI Home** — clean obsidian UI with signature blue/violet/rose sparkle accents, suggestion prompt chips, floating `Ask Amster` bar, and rich conversational feed with **live Google Search grounding & clickable source links**.
- **Full-Screen Live Voice Orb** — tap the Live button (or say your wake word) to open the reactive glowing orb with real-time 2-way voice, live captions, barge-in, mute, and camera vision.
- **Only Listens When Called (Standby & Wake Word)** — mic stays **100% off** in Standby by default. Optionally enable **Wake Mode** (*"Hey Amster"*, *"Ok Amster"*, customizable) using Android's local `SpeechRecognizer` so nothing streams to Gemini until you call it.
- **Universal Android Compatibility (API 24+)** — Android 7.0 – 15+, responsive layout for small/tall phones, tablets, and landscape; automatic Bluetooth/wired headset vs speakerphone routing; safe mic fallback for budget/OEM chips; universal PNG + adaptive launcher icons.
- **System-Wide Access (Like Gemini)** — set as your **Default Digital Assistant** (`ACTION_ASSIST` / `VOICE_COMMAND` / `VOICE_ASSIST`) or add the **Amster Quick Settings Tile** to launch from any app.
- **Live Camera Vision & Photo Attach** — CameraX frame streaming + gallery photo picker (only user-selected photos).
- **Safe Phone Controls + Privacy Shield** — voice control for everyday phone actions without requesting invasive permissions.
- **Memory, Chat History & Encrypted Settings** — encrypted API key storage (`EncryptedSharedPreferences`), editable assistant name/persona, selectable Gemini Live voices, persistent local chat transcripts, and voice-managed memories (*"Remember that…"* / *"Forget…"*).
- **Optional Remote PC Control** — connect to a compatible local Wi-Fi PC bridge over LAN (`X-Amster-Token`).

## Privacy Shield

| ✅ Amster CAN Do | ❌ Amster NEVER Accesses |
| :--- | :--- |
| Open any installed app | Reading SMS or WhatsApp messages |
| Set alarms & timers | Reading contacts or call logs |
| Turn flashlight on/off | Placing calls or sending texts silently |
| Adjust media/alarm/ring volume & play/pause/skip music | Reading notifications or screen content |
| Search Google, YouTube, Wikipedia, or Maps navigation | Reading emails or calendars |
| Open pre-filled dialer, SMS, email & calendar **drafts** | Scanning your gallery or background camera |
| Check battery %, network type, time & open Settings panels | Accessibility services / keylogging |

## Install on Your Phone

### Option A — Direct APK Download (Recommended)
1. Go to the **[Releases](https://github.com/gaikwadshambhuraje9-bot/amster-voice/releases/latest)** page.
2. Download **`Amster-Voice-v1.3.0.apk`** and tap it to install (Android 7.0+).
3. Open **Amster** — it works **immediately with NO API key required!**

### Option B — Build in Android Studio
1. Open **Android Studio** (Ladybug / 2024.2 or newer).
2. Click **Open** and select the cloned `amster-voice` folder.
3. Wait for Gradle Sync (JDK 17), plug in your phone with **USB Debugging** enabled, and click **Run ▶**.

## Two Modes

1. **Built-In Free Mode (Default — Zero API Key Needed!)**
   - Works out of the box with voice input (Android `SpeechRecognizer`), spoken replies (`TextToSpeech`), **all safe phone controls**, memory, calculator, and **free live web answers** (DuckDuckGo Instant Answer + Wikipedia REST API with clickable source links).
2. **Gemini Live Upgrade (Optional)**
   - Paste your own free Google AI Studio key (`https://aistudio.google.com/apikey`) in **⚙ Settings** to unlock full bidirectional **Gemini Live** voice, **Google Search grounding**, and **live Camera Vision**.
   - *(No API keys are bundled in this public app for security.)*

### Example Voice Commands
- *"Open YouTube"* / *"Open Spotify"*
- *"Set an alarm for 7:30 AM"* / *"Start a 5 minute timer"*
- *"Turn on the flashlight"*
- *"Set media volume to 40 percent"* / *"Next song"*
- *"Navigate to the nearest coffee shop"*
- *"Draft a text saying I'll be there in 10 minutes"* *(opens SMS draft for you to send)*
- *"What's my battery percentage?"*
- *"Remember that I prefer short, direct answers"*

## Optional: Remote PC Bridge API

The app can send natural-language commands to any local Wi-Fi HTTP server (`X-Amster-Token` header) implementing:
- `GET /health` → `{ "ok": true, "app": "Amster", "hostname": "..." }`
- `POST /command` → `{ "command": "open vs code" }` → `{ "ok": true, "message": "...", "action": "...", "needs_confirm": false }`
- `POST /confirm` → `{ "confirmed": true }`
