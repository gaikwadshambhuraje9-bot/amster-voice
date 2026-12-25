# Amshu — Privacy-First Android AI Assistant

A Gemini-inspired native Android voice & search assistant built with **Kotlin + Jetpack Compose**, designed to run on virtually **all Android phones (Android 7.0 – 15+ / API 24–35)** with real in-app web analysis, Gemini-style phone controls, and strict privacy protection.

## Features

- **In-App Search & AI Analysis (No Browser Redirects!)** — ask any question and **Amshu** pulls multiple live sources (DuckDuckGo Lite + Instant Answer + Wikipedia + Open-Meteo Live Weather), **analyzes and synthesizes** a direct answer right inside the app, and shows clickable source links underneath.
- **Gemini-Style Search & AI UI** — clean obsidian interface with sparkle accents, suggestion prompt cards, floating `Ask Amshu` bar, and rich conversational history with follow-up context.
- **Full-Screen Live Voice Orb** — tap the Live button (or say *"Hey Amshu"*) to open the reactive glowing orb with voice input/output, live captions, barge-in, mute, and camera vision.
- **Only Listens When Called (Standby + Optional Wake Word)** — mic stays **100% off** in Standby by default. Optionally enable **Wake Mode** (*"Hey Amshu"*, *"Ok Amshu"*) using Android's local `SpeechRecognizer`.
- **Universal Android Compatibility (API 24+)** — responsive layout across small/tall phones, tablets, and landscape; automatic Bluetooth/wired headset routing; brand-new custom **Amshu** PNG + adaptive launcher icons.
- **System-Wide Access & Privacy Shield** — set as your **Default Digital Assistant** or add the **Amshu Quick Settings Tile**; safe phone controls only (zero reading of SMS, contacts, call logs, notifications, emails, or gallery).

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
2. Download **`Amshu-v2.0.0.apk`** and tap it to install (Android 7.0+).
3. Open **Amshu** — it works **immediately with NO API key required!**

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
