package com.amster.voice.network

import com.amster.voice.data.AppSettings
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.MemoryItem
import com.amster.voice.data.MessageRole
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
import java.net.URLDecoder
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

private data class WebSnippet(
    val title: String,
    val url: String,
    val snippet: String
)

/**
 * Gemini-style Zero-Key AI Engine:
 * - Never kicks you out to Chrome/Google on normal questions.
 * - Answers phone commands directly (apps, alarms, timers, torch, volume, media, drafts).
 * - Answers live weather questions via Open-Meteo (free, no API key).
 * - Retrieves multiple live web sources (DuckDuckGo Lite + Instant Answer + Wikipedia),
 *   then ANALYZES & SYNTHESIZES them into a clear conversational answer inside the app
 *   using a free no-key LLM endpoint (Pollinations OpenAI-compatible) with a built-in
 *   extractive multi-source analyzer fallback so it ALWAYS gives a direct answer!
 */
class ZeroKeyAssistantEngine(
    private val phoneActions: PhoneActionExecutor
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    suspend fun respond(
        query: String,
        settings: AppSettings,
        memories: List<MemoryItem>,
        history: List<ChatMessage> = emptyList()
    ): ZeroKeyReply = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return@withContext ZeroKeyReply("Ask me anything—I'll analyze the web and answer right here, or control your phone.")
        }
        val low = clean.lowercase(Locale.getDefault()).trimEnd('.', '?', '!')

        // 1. Memory save / forget / recall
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
                ZeroKeyReply("Here's what I remember:\n" + memories.take(10).joinToString("\n") { "• ${it.fact}" })
            }
        }

        // 2. Direct phone actions & explicit "open Google/YouTube" commands ONLY
        tryPhoneCommand(clean, low)?.let { return@withContext it }

        // 3. Exact math calculator
        trySimpleMath(low)?.let { return@withContext it }

        // 4. Live weather analysis (Open-Meteo, free, no API key)
        if (settings.webSearchEnabled && looksLikeWeatherQuery(low)) {
            fetchWeatherAnalysis(clean, low)?.let { return@withContext it }
        }

        // 5. Multi-source web retrieval + AI analysis & synthesis (never opens Chrome!)
        val shouldSearchWeb = settings.webSearchEnabled && looksLikeFactOrWebQuery(low, history)
        val snippets = if (shouldSearchWeb) gatherWebSnippets(clean) else emptyList()
        val sources = snippets.map { WebSource(title = it.title, uri = it.url) }.distinctBy { it.uri }.take(6)

        // 6. Synthesize a thoughtful, direct Gemini-style answer via free LLM endpoint
        val synthesized = synthesizeWithFreeLlm(
            question = clean,
            snippets = snippets,
            settings = settings,
            memories = memories,
            history = history
        )
        if (!synthesized.isNullOrBlank()) {
            return@withContext ZeroKeyReply(
                text = synthesized,
                sources = sources,
                searchQueries = if (snippets.isNotEmpty()) listOf(clean) else emptyList(),
                toolLabel = if (snippets.isNotEmpty()) "Analyzed ${snippets.size} sources" else "Answered"
            )
        }

        // 7. Bulletproof local extractive multi-source analyzer (NEVER opens browser!)
        if (snippets.isNotEmpty()) {
            val analyzed = analyzeSnippetsLocally(clean, snippets)
            return@withContext ZeroKeyReply(
                text = analyzed,
                sources = sources,
                searchQueries = listOf(clean),
                toolLabel = "Analyzed ${snippets.size} sources"
            )
        }

        // 8. Pure offline fallback (no network at all)
        ZeroKeyReply(
            text = "I couldn't reach the web right now to analyze \"$clean\". Please check your internet connection and ask again—I'll answer right here without leaving the app.",
            toolLabel = "Offline"
        )
    }

    private fun looksLikeWeatherQuery(low: String): Boolean {
        return listOf("weather", "temperature", "forecast", "rain in", "how hot", "how cold", "climate in")
            .any { low.contains(it) }
    }

    private fun looksLikeFactOrWebQuery(low: String, history: List<ChatMessage>): Boolean {
        // Skip web search only for pure chit-chat greetings or follow-ups to the previous turn
        val pureChat = setOf(
            "hi", "hello", "hey", "yo", "sup", "thanks", "thank you", "ok", "okay",
            "cool", "nice", "good morning", "good afternoon", "good evening", "bye"
        )
        if (low in pureChat) return false
        if (history.isNotEmpty() && low.length < 28 &&
            listOf("tell me more", "shorter", "summarize", "explain simpler", "why?", "continue").any { low.startsWith(it) }
        ) {
            return false
        }
        return true
    }

    // ------------------------------------------------------------------
    // Live Weather Analysis (Open-Meteo — 100% free, no API key)
    // ------------------------------------------------------------------
    private fun fetchWeatherAnalysis(raw: String, low: String): ZeroKeyReply? {
        val city = Regex("(?:weather|temperature|forecast|rain|hot|cold)(?:\\s+like)?\\s+(?:in|at|for|of)\\s+([a-zA-Z\\s,]+)", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.get(1)
            ?.replace(Regex("\\b(today|tomorrow|now|right now|currently|please)\\b", RegexOption.IGNORE_CASE), "")
            ?.trim(' ', '?', '.', ',')
            .orEmpty()
            .ifEmpty { return null }

        return runCatching {
            val geoEnc = URLEncoder.encode(city, "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$geoEnc&count=1&format=json")
                .get()
                .build()
            val place = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty()).optJSONArray("results")?.optJSONObject(0)
            } ?: return null

            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val name = place.optString("name", city)
            val country = place.optString("country", "")
            val fullName = if (country.isNotBlank()) "$name, $country" else name

            val wxUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,wind_speed_10m,weather_code" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=2"
            val wx = client.newCall(Request.Builder().url(wxUrl).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty())
            } ?: return null

            val cur = wx.optJSONObject("current") ?: return null
            val temp = cur.optDouble("temperature_2m")
            val feels = cur.optDouble("apparent_temperature")
            val hum = cur.optInt("relative_humidity_2m")
            val wind = cur.optDouble("wind_speed_10m")
            val desc = weatherCodeToText(cur.optInt("weather_code", 0))

            val daily = wx.optJSONObject("daily")
            val hi = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)
            val lo = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)
            val rain = daily?.optJSONArray("precipitation_probability_max")?.optInt(0) ?: 0

            val summary = buildString {
                append("Right now in **$fullName**, it's **${temp.toInt()}°C** ($desc), feeling like ${feels.toInt()}°C.")
                if (hi != null && lo != null) {
                    append("\n• Today's range: ${lo.toInt()}°C – ${hi.toInt()}°C")
                }
                append("\n• Rain chance: $rain%  ·  Humidity: $hum%  ·  Wind: ${wind.toInt()} km/h")
                append(
                    when {
                        rain >= 60 -> "\n\nTake an umbrella if you're heading out."
                        temp >= 34 -> "\n\nIt's quite hot—stay hydrated."
                        temp <= 12 -> "\n\nIt's chilly—grab a jacket."
                        else -> "\n\nLooks comfortable outside."
                    }
                )
            }

            ZeroKeyReply(
                text = summary,
                sources = listOf(WebSource("Open-Meteo Live Weather", "https://open-meteo.com/")),
                searchQueries = listOf("weather $fullName"),
                toolLabel = "Live Weather"
            )
        }.getOrNull()
    }

    private fun weatherCodeToText(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Variable conditions"
    }

    // ------------------------------------------------------------------
    // Multi-Source Web Retrieval (DDG Lite + DDG Instant + Wikipedia)
    // ------------------------------------------------------------------
    private fun gatherWebSnippets(query: String): List<WebSnippet> {
        val collected = mutableListOf<WebSnippet>()
        val seenUrls = mutableSetOf<String>()

        fun addUnique(s: WebSnippet) {
            val cleanText = cleanHtml(s.snippet).trim()
            val cleanTitle = cleanHtml(s.title).trim().ifEmpty { "Web Result" }
            if (cleanText.length < 25) return
            if (s.url.isNotBlank() && !seenUrls.add(s.url)) return
            collected.add(WebSnippet(cleanTitle, s.url, cleanText))
        }

        // 1. DuckDuckGo Lite Search (real live web results for ANY query!)
        runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://lite.duckduckgo.com/lite/?q=$enc")
                .header("User-Agent", userAgent)
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val html = resp.body?.string().orEmpty()
                parseDuckDuckGoLite(html).forEach(::addUnique)
            }
        }

        // 2. DuckDuckGo Instant Answer JSON (great for concise facts)
        runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://api.duckduckgo.com/?q=$enc&format=json&no_html=1&skip_disambig=1")
                .header("User-Agent", userAgent)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val json = JSONObject(resp.body?.string().orEmpty())
                val ans = json.optString("Answer").trim()
                val abs = json.optString("AbstractText").trim()
                val absUrl = json.optString("AbstractURL").trim()
                val absSrc = json.optString("AbstractSource").trim().ifEmpty { "Reference" }
                if (ans.isNotEmpty()) addUnique(WebSnippet("Direct Answer", absUrl, ans))
                if (abs.isNotEmpty()) addUnique(WebSnippet(absSrc, absUrl, abs))
            }
        }

        // 3. Wikipedia Search + Top Article Summary
        if (collected.size < 5) {
            runCatching {
                val topic = query
                    .replace(Regex("^(who is|who was|what is|what are|what was|tell me about|explain|define|how does|why does)\\s+", RegexOption.IGNORE_CASE), "")
                    .trim(' ', '?', '.', '!')
                    .ifEmpty { query }
                val enc = URLEncoder.encode(topic, "UTF-8")
                val req = Request.Builder()
                    .url("https://en.wikipedia.org/w/api.php?action=opensearch&search=$enc&limit=2&namespace=0&format=json")
                    .header("User-Agent", "AmsterVoiceAndroid/1.4 (https://github.com/gaikwadshambhuraje9-bot/amster-voice)")
                    .get()
                    .build()
                val topTitle = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    JSONArray(resp.body?.string().orEmpty()).optJSONArray(1)?.optString(0)?.takeIf { it.isNotBlank() }
                } ?: return@runCatching

                val titleEnc = URLEncoder.encode(topTitle.replace(' ', '_'), "UTF-8")
                val sumReq = Request.Builder()
                    .url("https://en.wikipedia.org/api/rest_v1/page/summary/$titleEnc")
                    .header("User-Agent", "AmsterVoiceAndroid/1.4 (https://github.com/gaikwadshambhuraje9-bot/amster-voice)")
                    .get()
                    .build()
                client.newCall(sumReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val extract = obj.optString("extract").trim()
                    val url = obj.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page").orEmpty()
                    if (extract.isNotEmpty()) {
                        addUnique(WebSnippet("Wikipedia · $topTitle", url, extract))
                    }
                }
            }
        }

        return collected.take(6)
    }

    private fun parseDuckDuckGoLite(html: String): List<WebSnippet> {
        // Order-independent attribute matching — DDG Lite puts href="..." BEFORE class='result-link'!
        val linkTagRegex = Pattern.compile(
            "<a\\b[^>]*class\\s*=\\s*['\"]result-link['\"][^>]*>(.*?)</a>",
            Pattern.DOTALL or Pattern.CASE_INSENSITIVE
        )
        val hrefAttrRegex = Pattern.compile(
            "href\\s*=\\s*['\"]([^'\"]+)['\"]",
            Pattern.CASE_INSENSITIVE
        )
        val snippetRegex = Pattern.compile(
            "<td\\b[^>]*class\\s*=\\s*['\"]result-snippet['\"][^>]*>(.*?)</td>",
            Pattern.DOTALL or Pattern.CASE_INSENSITIVE
        )

        val links = mutableListOf<Pair<String, String>>()
        val lm = linkTagRegex.matcher(html)
        while (lm.find() && links.size < 8) {
            val tag = lm.group(0).orEmpty()
            val hm = hrefAttrRegex.matcher(tag)
            if (!hm.find()) continue
            var url = hm.group(1).orEmpty().replace("&amp;", "&")
            val title = cleanHtml(lm.group(1).orEmpty())
            // Unwrap DuckDuckGo redirect URLs (?uddg=...)
            if (url.contains("uddg=")) {
                val encoded = url.substringAfter("uddg=").substringBefore("&")
                url = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(url)
            }
            if (url.startsWith("//")) url = "https:$url"
            if (url.startsWith("http")) links.add(url to title)
        }

        val snips = mutableListOf<String>()
        val sm = snippetRegex.matcher(html)
        while (sm.find() && snips.size < 8) {
            snips.add(cleanHtml(sm.group(1).orEmpty()))
        }

        val results = mutableListOf<WebSnippet>()
        val count = minOf(links.size, snips.size)
        for (i in 0 until count) {
            results.add(WebSnippet(links[i].second, links[i].first, snips[i]))
        }
        return results
    }

    // ------------------------------------------------------------------
    // Free No-Key LLM Synthesis (Pollinations OpenAI-compatible API)
    // ------------------------------------------------------------------
    private fun synthesizeWithFreeLlm(
        question: String,
        snippets: List<WebSnippet>,
        settings: AppSettings,
        memories: List<MemoryItem>,
        history: List<ChatMessage>
    ): String? {
        return runCatching {
            val sysPrompt = buildString {
                appendLine("You are ${settings.assistantName}, a smart, helpful AI assistant just like Google Gemini.")
                if (settings.systemPersona.isNotBlank()) {
                    appendLine(settings.systemPersona.trim())
                }
                appendLine("Rules:")
                appendLine("- ANALYZE the provided web search snippets (if any) and give ONE clear, direct, synthesized answer.")
                appendLine("- NEVER dump raw search results or tell the user to search Google themselves.")
                appendLine("- Keep answers crisp, accurate, and easy to read or hear aloud (use brief bullet points only when helpful).")
                appendLine("- Today's date: ${SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(Date())}.")
                if (memories.isNotEmpty()) {
                    appendLine("User memories:")
                    memories.take(12).forEach { appendLine("- ${it.fact}") }
                }
            }.trim()

            val messages = JSONArray()
            messages.put(JSONObject().put("role", "system").put("content", sysPrompt))

            history.filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
                .takeLast(6)
                .forEach { m ->
                    messages.put(
                        JSONObject()
                            .put("role", if (m.role == MessageRole.USER) "user" else "assistant")
                            .put("content", m.text.take(600))
                    )
                }

            val userContent = if (snippets.isNotEmpty()) {
                buildString {
                    appendLine("Question: $question")
                    appendLine()
                    appendLine("Web sources retrieved for analysis:")
                    snippets.forEachIndexed { idx, s ->
                        appendLine("[${idx + 1}] ${s.title}: ${s.snippet.take(450)}")
                    }
                    appendLine()
                    append("Analyze these sources and give a clear, synthesized direct answer.")
                }
            } else {
                question
            }
            messages.put(JSONObject().put("role", "user").put("content", userContent))

            val payload = JSONObject()
                .put("model", "openai")
                .put("messages", messages)
                .put("temperature", 0.4)

            val req = Request.Builder()
                .url("https://text.pollinations.ai/openai/v1/chat/completions")
                .header("Content-Type", "application/json")
                .header("User-Agent", userAgent)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
                text.ifEmpty { null }
            }
        }.getOrNull()
    }

    // ------------------------------------------------------------------
    // Built-In Extractive Multi-Source Analyzer (offline/fallback)
    // ------------------------------------------------------------------
    private fun analyzeSnippetsLocally(question: String, snippets: List<WebSnippet>): String {
        val stopWords = setOf(
            "the", "is", "are", "was", "were", "what", "who", "when", "where", "why", "how",
            "and", "or", "for", "with", "about", "from", "that", "this", "can", "you", "tell",
            "me", "give", "in", "on", "of", "to", "a", "an", "latest", "today", "now"
        )
        val qTerms = question.lowercase(Locale.getDefault())
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()

        val scored = mutableListOf<Pair<Double, String>>()
        val seenNorm = mutableSetOf<String>()
        snippets.forEachIndexed { idx, s ->
            val sentences = s.snippet
                .split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.length in 35..320 }
            sentences.forEachIndexed { sIdx, sentence ->
                val norm = sentence.lowercase(Locale.getDefault()).replace(Regex("[^a-z0-9]"), "").take(60)
                if (!seenNorm.add(norm)) return@forEachIndexed
                val words = sentence.lowercase(Locale.getDefault()).split(Regex("[^a-z0-9]+")).toSet()
                val overlap = qTerms.count { it in words }.toDouble()
                val rankBonus = (snippets.size - idx) * 0.25 + (if (sIdx == 0) 0.4 else 0.0)
                scored.add((overlap * 2.0 + rankBonus) to sentence)
            }
        }

        val top = scored.sortedByDescending { it.first }.map { it.second }.take(4)
        if (top.isEmpty()) {
            return snippets.first().snippet
        }
        return buildString {
            append(top.first())
            if (top.size > 1) {
                append("\n")
                top.drop(1).forEach { append("\n• ").append(it) }
            }
        }
    }

    private fun cleanHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    // ------------------------------------------------------------------
    // Safe Phone Commands (only opens browser when explicitly asked!)
    // ------------------------------------------------------------------
    private fun tryPhoneCommand(raw: String, low: String): ZeroKeyReply? {
        if (low.contains("what time") || low == "time" || low.contains("current time")) {
            val now = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return ZeroKeyReply("It's $now.", toolLabel = "Clock")
        }
        if (low.contains("what date") || low.contains("today's date") || low == "date" || low.contains("what day")) {
            val today = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
            return ZeroKeyReply("Today is $today.", toolLabel = "Calendar")
        }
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
        if (low.contains("flashlight") || low.contains("torch")) {
            val enable = !low.contains("off") && !low.contains("disable")
            val res = phoneActions.toggleFlashlight(enable)
            return ZeroKeyReply(res.optString("message"), toolLabel = if (enable) "Flashlight ON" else "Flashlight OFF")
        }
        Regex("(?:set\\s+)?(?:(media|alarm|ring|ringer)\\s+)?volume\\s+(?:to\\s+)?(\\d{1,3})").find(low)?.let { m ->
            val stream = m.groupValues[1].ifEmpty { "media" }
            val pct = m.groupValues[2].toIntOrNull()?.coerceIn(0, 100) ?: 50
            return ZeroKeyReply(phoneActions.adjustVolume(pct, null, stream).optString("message"), toolLabel = "Volume $pct%")
        }
        if (low.contains("volume up") || low.contains("louder") || low.contains("increase volume")) {
            return ZeroKeyReply(phoneActions.adjustVolume(null, 15, "media").optString("message"), toolLabel = "Volume +15%")
        }
        if (low.contains("volume down") || low.contains("quieter") || low.contains("lower volume") || low.contains("decrease volume")) {
            return ZeroKeyReply(phoneActions.adjustVolume(null, -15, "media").optString("message"), toolLabel = "Volume -15%")
        }
        if (low == "mute" || low.contains("mute volume")) {
            return ZeroKeyReply(phoneActions.adjustVolume(0, null, "media").optString("message"), toolLabel = "Muted")
        }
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
            return ZeroKeyReply(phoneActions.playMedia(q).optString("message"), toolLabel = "Playing $q")
        }
        Regex("(?:timer|countdown).*?(\\d+)\\s*(second|sec|s|minute|min|m|hour|hr|h)").find(low)?.let { m ->
            val num = m.groupValues[1].toIntOrNull() ?: return@let
            val unit = m.groupValues[2]
            val secs = when {
                unit.startsWith("h") -> num * 3600
                unit.startsWith("m") -> num * 60
                else -> num
            }
            return ZeroKeyReply(phoneActions.setTimer(secs).optString("message"), toolLabel = "Timer started")
        }
        Regex("(?:alarm|wake me).*?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(low)?.let { m ->
            var h = m.groupValues[1].toIntOrNull() ?: return@let
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val ampm = m.groupValues[3]
            if (ampm == "pm" && h in 1..11) h += 12
            if (ampm == "am" && h == 12) h = 0
            return ZeroKeyReply(phoneActions.setAlarm(h, min).optString("message"), toolLabel = "Alarm set")
        }
        Regex("^(?:navigate to|directions to|take me to)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val place = m.groupValues[1].trim()
                return ZeroKeyReply(phoneActions.openUrlOrSearch(place, "navigate").optString("message"), toolLabel = "Maps: $place")
            }
        // Only open browser when user EXPLICITLY says "open google/youtube/website"
        Regex("^open\\s+youtube\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val q = m.groupValues[1].trim()
            return ZeroKeyReply(phoneActions.openUrlOrSearch(q, "youtube").optString("message"), toolLabel = "YouTube: $q")
        }
        Regex("^open\\s+google\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val q = m.groupValues[1].trim()
            return ZeroKeyReply(phoneActions.openUrlOrSearch(q, "google").optString("message"), toolLabel = "Google: $q")
        }
        Regex("^(?:call|dial)\\s+([+\\d\\s-]{3,})$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            return ZeroKeyReply(phoneActions.dialNumber(m.groupValues[1]).optString("message"), toolLabel = "Dialer draft")
        }
        Regex("^(?:draft a message|draft message|text|sms)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                return ZeroKeyReply(phoneActions.draftMessage(text = m.groupValues[1].trim()).optString("message"), toolLabel = "SMS draft")
            }
        Regex("^(?:draft an email|draft email)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                return ZeroKeyReply(phoneActions.draftEmail(subject = "Message from Amshu", body = m.groupValues[1].trim()).optString("message"), toolLabel = "Email draft")
            }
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
        Regex("^(?:open|launch)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.startsWith("http", true) || (target.contains(".") && !target.contains(" "))) {
                return ZeroKeyReply(phoneActions.openUrlOrSearch(target, "url").optString("message"), toolLabel = "Opened link")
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
            .replace("divided by", "/")
            .replace("plus", "+")
            .replace("minus", "-")
            .trim()
        val matcher = Pattern.compile("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/x])\\s*(-?\\d+(?:\\.\\d+)?)$")
            .matcher(cleaned)
        if (!matcher.matches()) return null
        val a = matcher.group(1)?.toDoubleOrNull() ?: return null
        val op = matcher.group(2) ?: return null
        val b = matcher.group(3)?.toDoubleOrNull() ?: return null
        val ans = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*", "x" -> a * b
            "/" -> if (b == 0.0) return ZeroKeyReply("Can't divide by zero.") else a / b
            else -> return null
        }
        val formatted = if (ans % 1.0 == 0.0) ans.toLong().toString()
        else String.format(Locale.US, "%.4f", ans).trimEnd('0').trimEnd('.')
        return ZeroKeyReply("The answer is **$formatted**.", toolLabel = "Calculator")
    }
}
