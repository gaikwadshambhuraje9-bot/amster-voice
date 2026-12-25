package com.amster.voice.system

import android.app.NotificationManager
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
 * Gemini-level Android phone controller.
 *
 * Handles real Clock app timers/alarms (EXTRA_SKIP_UI = true so they start
 * immediately inside the system Clock app!), brightness, ringer/DND, Android 10+
 * floating Settings panels, flashlight, volume, media, camera, app launching,
 * navigation, and pre-filled call/SMS/email/calendar drafts.
 *
 * Still NEVER reads private SMS, call logs, contacts, notifications, emails,
 * or gallery files without user action.
 */
class PhoneActionExecutor(private val context: Context) {

    private val appContext = context.applicationContext

    fun openApp(appName: String): JSONObject {
        val query = appName.trim().lowercase(Locale.getDefault())
        if (query.isEmpty()) return error("Please tell me which app to open.")

        // Shortcuts for common system apps
        if (query == "camera") return openCamera()
        if (query == "clock" || query == "alarms") return showAlarms()
        if (query == "timers" || query == "timer") return showTimers()

        val pm = appContext.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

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

    /** Sets and enables a real alarm directly in the phone's Clock app. */
    fun setAlarm(hour: Int, minute: Int, label: String = ""): JSONObject {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val pretty = String.format(Locale.getDefault(), "%02d:%02d", h, m)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h)
            putExtra(AlarmClock.EXTRA_MINUTES, m)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            putExtra(AlarmClock.EXTRA_SKIP_UI, true) // set directly in Clock app!
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentDirect(
            intent,
            "Alarm set in your Clock app for $pretty${if (label.isNotBlank()) " ($label)" else ""}."
        )
    }

    /** Starts a real countdown timer directly in the phone's Clock app! */
    fun setTimer(seconds: Int, label: String = ""): JSONObject {
        val secs = seconds.coerceIn(1, 86_400)
        val pretty = when {
            secs >= 3600 -> "${secs / 3600}h ${(secs % 3600) / 60}m"
            secs >= 60 && secs % 60 == 0 -> "${secs / 60} minute${if (secs / 60 == 1) "" else "s"}"
            secs >= 60 -> "${secs / 60}m ${secs % 60}s"
            else -> "$secs second${if (secs == 1) "" else "s"}"
        }
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, secs)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            putExtra(AlarmClock.EXTRA_SKIP_UI, true) // start right inside Clock app!
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentDirect(
            intent,
            "Started a $pretty timer in your Clock app${if (label.isNotBlank()) " ($label)" else ""}."
        )
    }

    fun showAlarms(): JSONObject {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentDirect(intent, "Opened your alarms in the Clock app.")
    }

    fun showTimers(): JSONObject {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(AlarmClock.ACTION_SHOW_TIMERS)
        } else {
            Intent(AlarmClock.ACTION_SHOW_ALARMS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentDirect(intent, "Opened your timers in the Clock app.")
    }

    fun openCamera(): JSONObject {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentDirect(intent, "Opened Camera.")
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

    /** Adjusts screen brightness directly when WRITE_SETTINGS is granted, else opens toggle screen. */
    fun setBrightness(levelPercent: Int?, deltaPercent: Int? = null, autoMode: Boolean? = null): JSONObject {
        if (!Settings.System.canWrite(appContext)) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(permIntent) }
            return error("Please allow \"Modify system settings\" for Amshu so I can change screen brightness directly.")
        }

        val cr = appContext.contentResolver
        return try {
            if (autoMode != null) {
                Settings.System.putInt(
                    cr,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    if (autoMode) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                    else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                return ok(if (autoMode) "Adaptive brightness turned on." else "Adaptive brightness turned off.")
            }

            Settings.System.putInt(
                cr,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val current = runCatching {
                Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS)
            }.getOrDefault(128)
            val currentPct = ((current / 255f) * 100f).toInt()
            val targetPct = when {
                levelPercent != null -> levelPercent.coerceIn(2, 100)
                deltaPercent != null -> (currentPct + deltaPercent).coerceIn(2, 100)
                else -> currentPct
            }
            val rawVal = ((targetPct / 100f) * 255f).toInt().coerceIn(5, 255)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, rawVal)
            ok("Screen brightness set to $targetPct%.")
        } catch (t: Throwable) {
            error("Couldn't change brightness: ${t.message}")
        }
    }

    /** Switches ringer mode (normal / vibrate / silent) just like Gemini. */
    fun setRingerMode(mode: String): JSONObject {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val target = when (mode.lowercase(Locale.getDefault())) {
            "silent", "mute" -> AudioManager.RINGER_MODE_SILENT
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        if (target == AudioManager.RINGER_MODE_SILENT && !nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(intent) }
            return error("Please grant Do Not Disturb access to Amshu so I can enable Silent mode.")
        }
        return try {
            am.ringerMode = target
            val label = when (target) {
                AudioManager.RINGER_MODE_SILENT -> "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                else -> "Normal ring"
            }
            ok("Phone ringer set to $label.")
        } catch (t: Throwable) {
            error("Android blocked ringer change: ${t.message}")
        }
    }

    /** Toggles Do Not Disturb mode (asks for Notification Policy access once if needed). */
    fun setDoNotDisturb(enabled: Boolean): JSONObject {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(intent) }
            return error("Please allow Do Not Disturb access for Amshu so I can toggle DND.")
        }
        return try {
            nm.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            ok(if (enabled) "Do Not Disturb turned on." else "Do Not Disturb turned off.")
        } catch (t: Throwable) {
            error("Couldn't change Do Not Disturb: ${t.message}")
        }
    }

    fun adjustVolume(levelPercent: Int?, deltaPercent: Int? = null, stream: String = "media"): JSONObject {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streamType = when (stream.lowercase(Locale.getDefault())) {
            "alarm" -> AudioManager.STREAM_ALARM
            "ring", "ringer" -> AudioManager.STREAM_RING
            "call", "voice" -> AudioManager.STREAM_VOICE_CALL
            "notification", "notif" -> AudioManager.STREAM_NOTIFICATION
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
        } catch (_: SecurityException) {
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
        val res = startIntentDirect(mediaIntent, "Playing \"$clean\".")
        if (res.optBoolean("ok")) return res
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
        return startIntentDirect(intent, "Opened $target for \"$q\".")
    }

    /** Opens dialer pre-filled ONLY — user taps Call manually. */
    fun dialNumber(phoneNumber: String): JSONObject {
        val digits = phoneNumber.filter { it.isDigit() || it == '+' }
        if (digits.isEmpty()) return error("No valid phone number provided.")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentDirect(intent, "Opened dialer with $digits (tap Call to confirm).")
    }

    /** Opens SMS composer pre-filled ONLY — user taps Send manually. */
    fun draftMessage(phoneNumber: String = "", text: String): JSONObject {
        val cleanNum = phoneNumber.filter { it.isDigit() || it == '+' }
        val uri = Uri.parse(if (cleanNum.isNotEmpty()) "smsto:$cleanNum" else "smsto:")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentDirect(intent, "Drafted message in your SMS app for you to send.")
    }

    /** Opens email composer pre-filled ONLY — user taps Send manually. */
    fun draftEmail(to: String = "", subject: String = "", body: String = ""): JSONObject {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}")).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startIntentDirect(intent, "Opened email draft for you to send.")
    }

    /** Opens Calendar editor pre-filled. */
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
        return startIntentDirect(intent, "Opened Calendar to confirm \"$title\".")
    }

    /**
     * Opens EVERY Android settings panel / floating quick-settings panel that
     * Google Gemini can access (using Android 10+ Settings.Panel where available!).
     */
    fun openSettings(panel: String): JSONObject {
        val key = panel.lowercase(Locale.getDefault()).trim()
        val isQ = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val action = when (key) {
            "wifi", "wi-fi" -> if (isQ) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "internet", "mobile_data", "data", "network" ->
                if (isQ) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            "volume", "sound_panel" ->
                if (isQ) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
            "nfc" -> if (isQ) Settings.Panel.ACTION_NFC else Settings.ACTION_NFC_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "hotspot", "tethering", "tether" -> Settings.ACTION_WIRELESS_SETTINGS
            "airplane", "flight" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "display", "brightness", "dark_mode", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "audio", "ringtone" -> Settings.ACTION_SOUND_SETTINGS
            "dnd", "do_not_disturb" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            "battery", "battery_saver", "power" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "storage", "memory" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "notifications", "notification" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
            } else {
                Settings.ACTION_SETTINGS
            }
            "privacy" -> if (isQ) Settings.ACTION_PRIVACY_SETTINGS else Settings.ACTION_SECURITY_SETTINGS
            "security", "lock", "fingerprint" -> Settings.ACTION_SECURITY_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "language", "locale", "keyboard" -> Settings.ACTION_LOCALE_SETTINGS
            "date", "time" -> Settings.ACTION_DATE_SETTINGS
            "cast", "screen_cast" -> Settings.ACTION_CAST_SETTINGS
            "vpn" -> Settings.ACTION_VPN_SETTINGS
            "developer" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "assistant", "default_assistant", "voice" -> Settings.ACTION_VOICE_INPUT_SETTINGS
            "about", "device_info" -> Settings.ACTION_DEVICE_INFO_SETTINGS
            "write_settings" -> Settings.ACTION_MANAGE_WRITE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val res = startIntentDirect(intent, "Opened $panel settings.")
        if (res.optBoolean("ok")) return res
        return startIntentDirect(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Opened Settings.")
    }

    fun shareText(text: String): JSONObject {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "Share with…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startIntentDirect(chooser, "Opened share sheet.")
    }

    /** Returns non-private device status (battery, network, volume, brightness, time). */
    fun getDeviceStatus(): JSONObject {
        val bm = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bm?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bm?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = bm?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val networkType = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVolPct = ((am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) * 100).toInt()
        val brightPct = runCatching {
            ((Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f) * 100).toInt()
        }.getOrDefault(-1)
        val now = SimpleDateFormat("EEEE, MMM d, yyyy h:mm a", Locale.getDefault()).format(Date())

        return JSONObject()
            .put("ok", true)
            .put("battery_percent", pct)
            .put("charging", charging)
            .put("network", networkType)
            .put("media_volume_percent", curVolPct)
            .put("brightness_percent", brightPct)
            .put("local_time", now)
            .put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android_version", Build.VERSION.RELEASE)
    }

    private fun startIntentDirect(intent: Intent, successMessage: String): JSONObject {
        return try {
            appContext.startActivity(intent)
            ok(successMessage)
        } catch (t: Throwable) {
            error("No app on this phone could handle that action (${t.javaClass.simpleName}).")
        }
    }

    private fun ok(message: String) = JSONObject().put("ok", true).put("message", message)
    private fun error(message: String) = JSONObject().put("ok", false).put("message", message)
}
