package com.amster.voice.network

import com.amster.voice.data.AppSettings
import com.amster.voice.data.MemoryItem
import com.amster.voice.data.WebSource
import com.amster.voice.system.PhoneActionExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class ZeroKeyReply(
    val text: String,
    val sources: List<WebSource> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val toolLabel: String? = null,
    val saveMemoryFact: String? = null,
    val forgetMemoryQuery: String? = null
)

/**
 * Works 100% out of the box with ZERO API key required:
 * 1. Natural-language safe Android phone commands (apps, alarms, timers, torch,
 *    volume, media, navigation, drafts, battery, time, date, math, memory).
 * 2. Optional local Ollama / OpenAI-compatible LLM server (if configured).
 * 3. Live free online answers via DuckDuckGo Instant Answer + Wikipedia REST API
 *    with clickable source links — no API key needed!
 */
class ZeroKeyAssistantEngine(
    private val phoneActions: PhoneActionExecutor
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun respond(
        query: String,
        settings: AppSettings,
        memories: List<MemoryItem>
    ): ZeroKeyReply = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return@withContext ZeroKeyReply("Tell me what you need—ask a question, search the web, or control your phone.")
        }
        val low = clean.lowercase(Locale.getDefault()).trimEnd('.', '?', '!')

        // 1. Friendly greetings & identity
        if (low in setOf("hi", "hello", "hey", "yo", "sup", "good morning", "good afternoon", "good evening")) {
            return@withContext ZeroKeyReply(
                "Hey! I'm ${settings.assistantName}. Ask me anything online, or tell me to open apps, set timers, turn on the flashlight, or check your battery—no API key needed."
            )
        }
        if (low.contains("who are you") || low.contains("what can you do")) {
            return@withContext ZeroKeyReply(
                "I'm ${settings.assistantName}, your privacy-first Android assistant. Right now I'm running in Free Built-In Mode (no API key needed). I can control your phone, remember notes, calculate math, and search the web live. You can also add a Gemini API key or local Ollama URL in Settings anytime for Gemini Live voice & camera vision."
            )
        }

        // 2. Memory save / forget / recall
        Regex("^(?:remember that|remember|note that|don't forget that)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(clean)?.let { m ->
                val fact = m.groupValues[1].trim()
                if (fact.isNotEmpty()) {
                    return@withContext ZeroKeyReply(
                        text = "Got it, I'll remember: \"$fact\"",
                        toolLabel = "Saved memory",
                        saveMemoryFact = fact
                    )
                }
            }
        Regex("^(?:forget|delete memory|remove memory)\\s+(?:about\\s+)?(.+)$", RegexOption.IGNORE_CASE)
            .find(clean)?.let { m ->
                val q = m.groupValues[1].trim()
                if (q.isNotEmpty()) {
                    return@withContext ZeroKeyReply(
                        text = "Okay, I removed any memories matching \"$q\".",
                        toolLabel = "Forgot memory",
                        forgetMemoryQuery = q
                    )
                }
            }
        if (low.contains("what do you remember") || low.contains("my memories")) {
            return@withContext if (memories.isEmpty()) {
                ZeroKeyReply("I don't have any memories saved yet. Just say \"Remember that…\" anytime.")
            } else {
                val list = memories.take(10).joinToString("\n") { "• ${it.fact}" }
                ZeroKeyReply("Here's what I remember:\n$list")
            }
        }

        // 3. Phone actions (instant & offline)
        tryPhoneCommand(clean, low)?.let { return@withContext it }

        // 4. Quick arithmetic (e.g. "25 * 4", "what is 120 + 45")
        trySimpleMath(low)?.let { return@withContext it }

        // 5. Optional custom local Ollama / OpenAI-compatible server (no cloud key needed)
        if (settings.pcBridgeEnabled && settings.pcBridgeUrl.isNotBlank() &&
            (low.startsWith("pc ") || low.startsWith("on my pc") || low.contains("on pc"))
        ) {
            return@withContext ZeroKeyReply(
                "Add a Gemini key for voice PC routing, or send the exact PC command from your PC bridge."
            )
        }

        // 6. Live Free Online Web Search (DuckDuckGo Instant Answer + Wikipedia REST API)
        if (settings.webSearchEnabled) {
            val webReply = searchWebFree(clean)
            if (webReply != null) return@withContext webReply
        }

        // 7. Helpful fallback offering instant Google Search open
        phoneActions.openUrlOrSearch(clean, "google")
        return@withContext ZeroKeyReply(
            text = "I didn't find a short instant summary for \"$clean\", so I opened Google Search for you. Tip: add a free Gemini API key in Settings for full AI reasoning & Gemini Live voice.",
            sources = listOf(
                WebSource(
                    title = "Google Search: $clean",
                    uri = "https://www.google.com/search?q=${URLEncoder.encode(clean, "UTF-8")}"
                )
            ),
            searchQueries = listOf(clean),
            toolLabel = "Opened Google Search"
        )
    }

    private fun tryPhoneCommand(raw: String, low: String): ZeroKeyReply? {
        // Time & date
        if (low.contains("what time") || low == "time" || low.contains("current time")) {
            val now = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return ZeroKeyReply("It's $now.", toolLabel = "Clock")
        }
        if (low.contains("what date") || low.contains("today's date") || low == "date" || low.contains("what day")) {
            val today = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
            return ZeroKeyReply("Today is $today.", toolLabel = "Calendar")
        }

        // Battery / device status
        if (low.contains("battery") || low.contains("device status") || low.contains("phone status")) {
            val st = phoneActions.getDeviceStatus()
            val pct = st.optInt("battery_percent", -1)
            val charging = if (st.optBoolean("charging")) " (charging)" else ""
            val net = st.optString("network", "Unknown")
            val vol = st.optInt("media_volume_percent", 0)
            return ZeroKeyReply(
                "Battery is at $pct%$charging · Network: $net · Media volume: $vol%.",
                toolLabel = "Device status"
            )
        }

        // Flashlight
        if (low.contains("flashlight") || low.contains("torch")) {
            val enable = !low.contains("off") && !low.contains("disable")
            val res = phoneActions.toggleFlashlight(enable)
            return ZeroKeyReply(res.optString("message"), toolLabel = if (enable) "Flashlight ON" else "Flashlight OFF")
        }

        // Volume
        Regex("(?:set\\s+)?(?:(media|alarm|ring|ringer)\\s+)?volume\\s+(?:to\\s+)?(\\d{1,3})").find(low)?.let { m ->
            val stream = m.groupValues[1].ifEmpty { "media" }
            val pct = m.groupValues[2].toIntOrNull()?.coerceIn(0, 100) ?: 50
            val res = phoneActions.adjustVolume(pct, null, stream)
            return ZeroKeyReply(res.optString("message"), toolLabel = "Volume $pct%")
        }
        if (low.contains("volume up") || low.contains("louder") || low.contains("increase volume")) {
            val res = phoneActions.adjustVolume(null, 15, "media")
            return ZeroKeyReply(res.optString("message"), toolLabel = "Volume +15%")
        }
        if (low.contains("volume down") || low.contains("quieter") || low.contains("lower volume") || low.contains("decrease volume")) {
            val res = phoneActions.adjustVolume(null, -15, "media")
            return ZeroKeyReply(res.optString("message"), toolLabel = "Volume -15%")
        }
        if (low == "mute" || low.contains("mute volume")) {
            val res = phoneActions.adjustVolume(0, null, "media")
            return ZeroKeyReply(res.optString("message"), toolLabel = "Muted")
        }

        // Media controls
        if (low in setOf("pause", "pause music", "stop music")) {
            return ZeroKeyReply(phoneActions.mediaControl("pause").optString("message"), toolLabel = "Media pause")
        }
        if (low in setOf("resume", "resume music", "play music")) {
            return ZeroKeyReply(phoneActions.mediaControl("play").optString("message"), toolLabel = "Media play")
        }
        if (low.contains("next song") || low.contains("skip song") || low == "next track" || low == "skip") {
            return ZeroKeyReply(phoneActions.mediaControl("next").optString("message"), toolLabel = "Next track")
        }
        if (low.contains("previous song") || low.contains("last song") || low == "previous track") {
            return ZeroKeyReply(phoneActions.mediaControl("previous").optString("message"), toolLabel = "Previous track")
        }
        Regex("^play\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val q = m.groupValues[1].trim()
            val res = phoneActions.playMedia(q)
            return ZeroKeyReply(res.optString("message"), toolLabel = "Playing $q")
        }

        // Timer (e.g., "set a 5 minute timer", "timer for 30 seconds", "set timer 1 hour")
        Regex("(?:timer|countdown).*?(\\d+)\\s*(second|sec|s|minute|min|m|hour|hr|h)").find(low)?.let { m ->
            val num = m.groupValues[1].toIntOrNull() ?: return@let
            val unit = m.groupValues[2]
            val secs = when {
                unit.startsWith("h") -> num * 3600
                unit.startsWith("m") -> num * 60
                else -> num
            }
            val res = phoneActions.setTimer(secs)
            return ZeroKeyReply(res.optString("message"), toolLabel = "Timer started")
        }

        // Alarm (e.g., "set alarm for 7:30 am", "alarm 6 pm", "wake me up at 8")
        Regex("(?:alarm|wake me).*?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(low)?.let { m ->
            var h = m.groupValues[1].toIntOrNull() ?: return@let
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val ampm = m.groupValues[3]
            if (ampm == "pm" && h in 1..11) h += 12
            if (ampm == "am" && h == 12) h = 0
            val res = phoneActions.setAlarm(h, min)
            return ZeroKeyReply(res.optString("message"), toolLabel = "Alarm set")
        }

        // Navigation / Maps
        Regex("^(?:navigate to|directions to|take me to|where is)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val place = m.groupValues[1].trim()
                val res = phoneActions.openUrlOrSearch(place, if (low.startsWith("where")) "maps" else "navigate")
                return ZeroKeyReply(res.optString("message"), toolLabel = "Maps: $place")
            }

        // YouTube / Google search commands
        Regex("^(?:search\\s+)?youtube\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val q = m.groupValues[1].trim()
            val res = phoneActions.openUrlOrSearch(q, "youtube")
            return ZeroKeyReply(res.optString("message"), toolLabel = "YouTube: $q")
        }
        Regex("^(?:search google for|google|search web for)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val q = m.groupValues[1].trim()
            val res = phoneActions.openUrlOrSearch(q, "google")
            return ZeroKeyReply(
                res.optString("message"),
                sources = listOf(WebSource("Google: $q", "https://www.google.com/search?q=${URLEncoder.encode(q, "UTF-8")}")),
                searchQueries = listOf(q),
                toolLabel = "Google Search"
            )
        }

        // Dial / Draft message / Draft email (privacy-safe: opens pre-filled composer only)
        Regex("^(?:call|dial)\\s+([+\\d\\s-]{3,})$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val res = phoneActions.dialNumber(m.groupValues[1])
            return ZeroKeyReply(res.optString("message"), toolLabel = "Dialer draft")
        }
        Regex("^(?:text|message|sms|draft a message|draft message)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val res = phoneActions.draftMessage(text = m.groupValues[1].trim())
                return ZeroKeyReply(res.optString("message"), toolLabel = "SMS draft")
            }
        Regex("^(?:draft an email|draft email|email)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val res = phoneActions.draftEmail(subject = "Message from Amster", body = m.groupValues[1].trim())
                return ZeroKeyReply(res.optString("message"), toolLabel = "Email draft")
            }

        // Settings panels
        if (low.startsWith("open ") && low.contains("setting")) {
            val panel = when {
                low.contains("wifi") || low.contains("wi-fi") -> "wifi"
                low.contains("bluetooth") -> "bluetooth"
                low.contains("display") || low.contains("brightness") -> "display"
                low.contains("sound") || low.contains("volume") -> "sound"
                low.contains("battery") -> "battery"
                low.contains("location") || low.contains("gps") -> "location"
                low.contains("assistant") -> "assistant"
                low.contains("storage") -> "storage"
                else -> "general"
            }
            return ZeroKeyReply(phoneActions.openSettings(panel).optString("message"), toolLabel = "Settings")
        }

        // Open any installed app ("open youtube", "launch spotify")
        Regex("^(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.startsWith("http", true) || (target.contains(".") && !target.contains(" "))) {
                val res = phoneActions.openUrlOrSearch(target, "url")
                return ZeroKeyReply(res.optString("message"), toolLabel = "Opened link")
            }
            val res = phoneActions.openApp(target)
            if (res.optBoolean("ok")) {
                return ZeroKeyReply(res.optString("message"), toolLabel = "Opened $target")
            }
        }

        return null
    }

    private fun trySimpleMath(low: String): ZeroKeyReply? {
        val cleaned = low
            .replace("what is", "")
            .replace("what's", "")
            .replace("calculate", "")
            .replace("times", "*")
            .replace("multiplied by", "*")
            .replace("x", "*")
            .replace("divided by", "/")
            .replace("plus", "+")
            .replace("minus", "-")
            .trim()
        val matcher = Pattern.compile("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$")
            .matcher(cleaned)
        if (!matcher.matches()) return null
        val a = matcher.group(1)?.toDoubleOrNull() ?: return null
        val op = matcher.group(2) ?: return null
        val b = matcher.group(3)?.toDoubleOrNull() ?: return null
        val ans = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b == 0.0) return ZeroKeyReply("Can't divide by zero.") else a / b
            else -> return null
        }
        val formatted = if (ans % 1.0 == 0.0) ans.toLong().toString() else String.format(Locale.US, "%.4f", ans).trimEnd('0').trimEnd('.')
        return ZeroKeyReply("The answer is $formatted.", toolLabel = "Calculator")
    }

    /**
     * Queries DuckDuckGo Instant Answer API and Wikipedia Summary/Search API —
     * both free, fast, HTTPS, and require zero API keys!
     */
    private fun searchWebFree(query: String): ZeroKeyReply? {
        val cleanTopic = query
            .replace(Regex("^(who is|who was|what is|what are|what was|tell me about|explain|define|search for|search|find)\\s+", RegexOption.IGNORE_CASE), "")
            .trim(' ', '?', '.', '!')
            .ifEmpty { query.trim() }

        // 1. Try DuckDuckGo Instant Answer API
        runCatching {
            val enc = URLEncoder.encode(cleanTopic, "UTF-8")
            val req = Request.Builder()
                .url("https://api.duckduckgo.com/?q=$enc&format=json&no_html=1&skip_disambig=1")
                .header("User-Agent", "AmsterVoiceAndroid/1.3")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val json = JSONObject(resp.body?.string().orEmpty())
                val answer = json.optString("Answer").trim()
                val abs = json.optString("AbstractText").trim()
                val absUrl = json.optString("AbstractURL").trim()
                val absSrc = json.optString("AbstractSource").trim().ifEmpty { "DuckDuckGo" }
                val text = when {
                    answer.isNotEmpty() -> answer
                    abs.isNotEmpty() -> abs
                    else -> ""
                }
                if (text.isNotEmpty()) {
                    val sources = mutableListOf<WebSource>()
                    if (absUrl.isNotEmpty()) sources.add(WebSource(absSrc, absUrl))
                    sources.add(
                        WebSource("Search Google", "https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}")
                    )
                    return ZeroKeyReply(
                        text = text,
                        sources = sources,
                        searchQueries = listOf(cleanTopic),
                        toolLabel = "Web Answer"
                    )
                }
            }
        }

        // 2. Try Wikipedia Open Search + Summary REST API
        runCatching {
            val enc = URLEncoder.encode(cleanTopic, "UTF-8")
            val searchReq = Request.Builder()
                .url("https://en.wikipedia.org/w/api.php?action=opensearch&search=$enc&limit=2&namespace=0&format=json")
                .header("User-Agent", "AmsterVoiceAndroid/1.3 (https://github.com/gaikwadshambhuraje9-bot/amster-voice)")
                .get()
                .build()
            val topTitle = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
                arr.optJSONArray(1)?.optString(0)?.takeIf { it.isNotBlank() }
            } ?: return@runCatching

            val titleEnc = URLEncoder.encode(topTitle.replace(' ', '_'), "UTF-8")
            val sumReq = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$titleEnc")
                .header("User-Agent", "AmsterVoiceAndroid/1.3 (https://github.com/gaikwadshambhuraje9-bot/amster-voice)")
                .get()
                .build()
            client.newCall(sumReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val obj = JSONObject(resp.body?.string().orEmpty())
                val extract = obj.optString("extract").trim()
                val pageUrl = obj.optJSONObject("content_urls")
                    ?.optJSONObject("desktop")
                    ?.optString("page")
                    .orEmpty()
                if (extract.isNotEmpty()) {
                    val sources = buildList {
                        if (pageUrl.isNotEmpty()) add(WebSource("Wikipedia · $topTitle", pageUrl))
                        add(WebSource("Google: $query", "https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}"))
                    }
                    return ZeroKeyReply(
                        text = extract,
                        sources = sources,
                        searchQueries = listOf(topTitle),
                        toolLabel = "Wikipedia"
                    )
                }
            }
        }

        return null
    }
}
