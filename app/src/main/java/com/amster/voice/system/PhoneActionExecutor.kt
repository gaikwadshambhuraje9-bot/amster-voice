package com.amster.voice.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Privacy-first Android phone controller.
 *
 * Performs Gemini-style system actions ONLY via official, user-visible Android intents
 * and non-sensitive hardware controls. Intentionally NEVER requests or accesses:
 * - Contacts (READ_CONTACTS)
 * - SMS / Messages (READ_SMS, SEND_SMS)
 * - Call Logs / Direct Call (READ_CALL_LOG, CALL_PHONE)
 * - Notifications / Screen content / Accessibility keylogging
 * - Gallery files (only user-picked photos via Photo Picker)
 */
class PhoneActionExecutor(private val context: Context) {

    private val appContext = context.applicationContext

    fun openApp(appName: String): JSONObject {
        val query = appName.trim().lowercase(Locale.getDefault())
        if (query.isEmpty()) return error("Please tell me which app to open.")

        val pm = appContext.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        // Exact match first, then prefix, then substring
        val match = activities.firstOrNull {
            it.loadLabel(pm).toString().equals(query, ignoreCase = true)
        } ?: activities.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.getDefault()).startsWith(query)
        } ?: activities.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.getDefault()).contains(query)
        } ?: activities.firstOrNull {
            it.activityInfo.packageName.lowercase(Locale.getDefault()).contains(query)
        }

        if (match == null) {
            return error("Could not find an installed app matching \"$appName\".")
        }

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return error("App \"${match.loadLabel(pm)}\" cannot be launched.")

        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            appContext.startActivity(launch)
            ok("Opened ${match.loadLabel(pm)}.")
        } catch (t: Throwable) {
            error("Failed to open app: ${t.message}")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String = ""): JSONObject {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h)
            putExtra(AlarmClock.EXTRA_MINUTES, m)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntent(intent, String.format(Locale.getDefault(), "Alarm set for %02d:%02d.", h, m))
    }

    fun setTimer(seconds: Int, label: String = ""): JSONObject {
        val secs = seconds.coerceIn(1, 86_400)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, secs)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pretty = when {
            secs >= 3600 -> "${secs / 3600}h ${(secs % 3600) / 60}m"
            secs >= 60 -> "${secs / 60}m ${secs % 60}s"
            else -> "${secs}s"
        }
        return startIntent(intent, "Timer set for $pretty.")
    }

    fun toggleFlashlight(enabled: Boolean): JSONObject {
        return try {
            val camMgr = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val torchId = camMgr.cameraIdList.firstOrNull { id ->
                val chars = camMgr.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: camMgr.cameraIdList.firstOrNull { id ->
                camMgr.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return error("This device does not have a flashlight.")

            camMgr.setTorchMode(torchId, enabled)
            ok(if (enabled) "Flashlight turned on." else "Flashlight turned off.")
        } catch (t: Throwable) {
            error("Couldn't toggle flashlight: ${t.message ?: "camera may be in use"}")
        }
    }

    fun adjustVolume(levelPercent: Int?, deltaPercent: Int? = null, stream: String = "media"): JSONObject {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streamType = when (stream.lowercase(Locale.getDefault())) {
            "alarm" -> AudioManager.STREAM_ALARM
            "ring", "ringer" -> AudioManager.STREAM_RING
            "call", "voice" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        val max = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val cur = am.getStreamVolume(streamType)
        val target = when {
            levelPercent != null -> ((levelPercent.coerceIn(0, 100) / 100f) * max).toInt()
            deltaPercent != null -> (cur + ((deltaPercent / 100f) * max).toInt()).coerceIn(0, max)
            else -> cur
        }.coerceIn(0, max)

        return try {
            am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
            val pct = ((target.toFloat() / max.toFloat()) * 100f).toInt()
            ok("${stream.replaceFirstChar { it.uppercase() }} volume set to $pct%.")
        } catch (t: SecurityException) {
            error("Android blocked changing $stream volume (check Do Not Disturb).")
        }
    }

    fun mediaControl(action: String): JSONObject {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action.lowercase(Locale.getDefault())) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play_pause", "toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return error("Unknown media action: $action")
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return ok("Sent media command: $action.")
    }

    fun playMedia(query: String): JSONObject {
        val clean = query.trim()
        if (clean.isEmpty()) return error("Tell me what music or video to play.")
        val mediaIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(android.app.SearchManager.QUERY, clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = startIntent(mediaIntent, "Searching media for \"$clean\".")
        if (res.optBoolean("ok")) return res
        // Fallback to YouTube web/app search
        return openUrlOrSearch(clean, "youtube")
    }

    fun openUrlOrSearch(queryOrUrl: String, target: String = "google"): JSONObject {
        val q = queryOrUrl.trim()
        if (q.isEmpty()) return error("Query or URL is empty.")
        val enc = URLEncoder.encode(q, "UTF-8")
        val uriStr = when {
            q.startsWith("http://", true) || q.startsWith("https://", true) -> q
            target.equals("youtube", true) -> "https://www.youtube.com/results?search_query=$enc"
            target.equals("maps", true) -> "geo:0,0?q=$enc"
            target.equals("navigate", true) -> "google.navigation:q=$enc"
            target.equals("wikipedia", true) -> "https://en.wikipedia.org/wiki/Special:Search?search=$enc"
            q.contains(".") && !q.contains(" ") -> "https://$q"
            else -> "https://www.google.com/search?q=$enc"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntent(intent, "Opened $target for \"$q\".")
    }

    /** Opens dialer pre-filled ONLY — user taps Call manually (no CALL_PHONE / call logs). */
    fun dialNumber(phoneNumber: String): JSONObject {
        val digits = phoneNumber.filter { it.isDigit() || it == '+' }
        if (digits.isEmpty()) return error("No valid phone number provided.")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntent(intent, "Opened dialer with $digits (tap Call to confirm).")
    }

    /** Opens SMS composer pre-filled ONLY — user taps Send manually (no READ_SMS / SEND_SMS). */
    fun draftMessage(phoneNumber: String = "", text: String): JSONObject {
        val cleanNum = phoneNumber.filter { it.isDigit() || it == '+' }
        val uri = Uri.parse(if (cleanNum.isNotEmpty()) "smsto:$cleanNum" else "smsto:")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntent(intent, "Drafted message in your SMS app for you to review and send.")
    }

    /** Opens email composer pre-filled ONLY — user taps Send manually (no reading emails). */
    fun draftEmail(to: String = "", subject: String = "", body: String = ""): JSONObject {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}")).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntent(intent, "Opened email draft for you to review and send.")
    }

    /** Opens Calendar editor pre-filled — NO READ_CALENDAR permission required. */
    fun createCalendarEvent(
        title: String,
        startEpochMs: Long? = null,
        durationMinutes: Int = 60,
        notes: String = ""
    ): JSONObject {
        val start = startEpochMs ?: (System.currentTimeMillis() + 3_600_000L)
        val end = start + durationMinutes.coerceIn(5, 1440) * 60_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Event" })
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
            if (notes.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, notes)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntent(intent, "Opened Calendar to confirm \"$title\".")
    }

    fun openSettings(panel: String): JSONObject {
        val action = when (panel.lowercase(Locale.getDefault())) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "audio", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                Settings.ACTION_BATTERY_SAVER_SETTINGS
            } else {
                Settings.ACTION_SETTINGS
            }
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "assistant", "default_assistant" -> Settings.ACTION_VOICE_INPUT_SETTINGS
            "date", "time" -> Settings.ACTION_DATE_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return startIntent(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Opened $panel settings.")
    }

    fun shareText(text: String): JSONObject {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "Share with…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntent(chooser, "Opened share sheet.")
    }

    /** Returns ONLY non-private device status (battery, time, online/offline, media volume). */
    fun getDeviceStatus(): JSONObject {
        val bm = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bm?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bm?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = bm?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networkType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            when {
                caps == null -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Connected"
            }
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.typeName ?: "Offline"
        }

        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVolPct = ((am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) * 100).toInt()
        val now = SimpleDateFormat("EEEE, MMM d, yyyy h:mm a", Locale.getDefault()).format(Date())

        return JSONObject()
            .put("ok", true)
            .put("battery_percent", pct)
            .put("charging", charging)
            .put("network", networkType)
            .put("media_volume_percent", curVolPct)
            .put("local_time", now)
            .put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android_version", Build.VERSION.RELEASE)
    }

    private fun startIntent(intent: Intent, successMessage: String): JSONObject {
        return try {
            if (intent.resolveActivity(appContext.packageManager) == null) {
                return error("No app on this phone can handle that action.")
            }
            appContext.startActivity(intent)
            ok(successMessage)
        } catch (t: Throwable) {
            error("Action failed: ${t.message}")
        }
    }

    private fun ok(message: String) = JSONObject().put("ok", true).put("message", message)
    private fun error(message: String) = JSONObject().put("ok", false).put("message", message)
}
