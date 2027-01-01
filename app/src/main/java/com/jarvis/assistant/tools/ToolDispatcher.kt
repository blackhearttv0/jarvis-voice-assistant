package com.jarvis.assistant.tools

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.google.gson.JsonObject
import com.jarvis.assistant.data.JarvisVoices
import com.jarvis.assistant.service.JarvisAccessibilityService
import com.jarvis.assistant.ui.visual.VisualCardData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class ToolDispatcher(
    private val context: Context,
    private val onSetVoice: (String) -> Unit,
    private val onShowVisual: (VisualCardData) -> Unit,
    private val onScreenImage: (ByteArray) -> Unit,
    private val onTaskDone: (String) -> Unit
) {
    data class AuditEntry(val timestamp: Long, val tool: String, val ok: Boolean)

    private val auditLog = ArrayDeque<AuditEntry>(50)
    private var stepCount = 0
    private var lastSnapshot: ScreenSnapshot? = null
    private var lastActionKey = ""
    private var repeatCount = 0

    @Volatile
    var cancelled = false

    fun resetSession() {
        stepCount = 0
        lastSnapshot = null
        lastActionKey = ""
        repeatCount = 0
        cancelled = false
    }

    suspend fun dispatch(name: String, args: JsonObject): JsonObject {
        if (cancelled) return err("cancelled")
        if (stepCount >= 25) return err("step_limit")
        stepCount++

        val actionKey = "$name:${args}"
        if (actionKey == lastActionKey) {
            repeatCount++
            if (repeatCount >= 3) return err("stuck")
        } else {
            lastActionKey = actionKey
            repeatCount = 1
        }

        val result = withTimeoutOrNull(5000L) {
            execute(name, args)
        } ?: err("timeout")

        val ok = result.get("ok")?.asBoolean == true
        if (auditLog.size >= 50) auditLog.removeFirst()
        auditLog.addLast(AuditEntry(System.currentTimeMillis(), name, ok))
        return result
    }

    private suspend fun execute(name: String, args: JsonObject): JsonObject {
        return when (name) {
            "inspect_screen" -> captureAndReturn(prevSig = null)
            "tap" -> handleTap(args)
            "type_text" -> handleTypeText(args)
            "scroll" -> handleScroll(args)
            "press_key" -> handlePressKey(args)
            "wait" -> {
                val ms = (args.get("ms")?.asLong ?: 500L).coerceIn(100L, 2500L)
                kotlinx.coroutines.delay(ms)
                captureAndReturn(prevSig = lastSnapshot?.signature)
            }
            "open_app" -> handleOpenApp(args)
            "open_url" -> handleOpenUrl(args)
            "media_control" -> handleMediaControl(args)
            "set_volume" -> handleSetVolume(args)
            "set_flashlight" -> handleFlashlight(args)
            "set_alarm" -> handleSetAlarm(args)
            "set_timer" -> handleSetTimer(args)
            "call_contact" -> handleCallContact(args)
            "set_voice" -> {
                val v = args.get("name")?.asString ?: ""
                if (v !in JarvisVoices.ALL) err("invalid_voice")
                else {
                    onSetVoice(v)
                    okJson("voice" to v)
                }
            }
            "show_visual" -> {
                val title = args.get("title")?.asString ?: "jarvis"
                val pointsRaw = args.get("points")?.asString ?: ""
                val imageUrl = args.get("image_url")?.asString?.trim()?.takeIf { it.startsWith("http") }
                val diagramType = args.get("diagram_type")?.asString ?: "flow"
                val bullets = pointsRaw.split("|", "\n").map { it.trim() }.filter { it.isNotEmpty() }
                onShowVisual(VisualCardData(title = title, bullets = bullets, imageUrl = imageUrl, diagramType = diagramType))
                okJson("shown" to true)
            }
            "tap_at" -> handleTapAt(args)
            "download_file" -> handleDownloadFile(args)
            "record_video" -> handleCameraIntent(android.provider.MediaStore.INTENT_ACTION_VIDEO_CAMERA)
            "take_photo" -> handleCameraIntent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "play_video" -> handlePlayVideo(args)
            "task_done" -> {
                val summary = args.get("summary")?.asString ?: ""
                onTaskDone(summary)
                okJson("summary" to summary)
            }
            else -> err("unknown_tool")
        }
    }

    private suspend fun captureAndReturn(prevSig: String?): JsonObject = withContext(Dispatchers.Main) {
        val svc = JarvisAccessibilityService.instance ?: return@withContext err("accessibility_off")
        val snap = ScreenInspector.capture(svc)
        if (!snap.ok) return@withContext err(snap.error ?: "no_window")
        if (BlockedApps.isBlockedApp(snap.packageName)) return@withContext err("blocked_app")
        lastSnapshot = snap
        svc.takeScreenshotJpeg()?.let { jpeg -> onScreenImage(jpeg) }
        JsonObject().apply {
            addProperty("ok", true)
            addProperty("screen_changed", prevSig == null || prevSig != snap.signature)
            addProperty("app", snap.appTitle)
            addProperty("package", snap.packageName)
            addProperty("keyboard_open", snap.keyboardOpen)
            addProperty("loading", snap.loading)
            addProperty("elements", snap.formattedText)
        }
    }

    private suspend fun handleTap(args: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        val svc = JarvisAccessibilityService.instance ?: return@withContext err("accessibility_off")
        val snap = lastSnapshot ?: return@withContext err("stale_screen")
        if (BlockedApps.isBlockedApp(snap.packageName)) return@withContext err("blocked_app")

        val num = args.get("number")?.asInt ?: -1
        val label = args.get("label")?.asString ?: ""
        val confirmed = args.get("user_confirmed")?.asBoolean == true

        val target = snap.nodes.firstOrNull { it.number == num } ?: return@withContext err("stale_screen")
        if (!target.label.equals(label, ignoreCase = true)) return@withContext err("label_mismatch")
        if (BlockedApps.isRiskyTapLabel(target.label) && !confirmed) return@withContext err("needs_confirmation")

        val clicked = target.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clicked) return@withContext err("tap_failed")

        kotlinx.coroutines.delay(350)
        captureAndReturn(prevSig = snap.signature)
    }

    private suspend fun handleTypeText(args: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        val snap = lastSnapshot ?: return@withContext err("stale_screen")
        if (BlockedApps.isBlockedApp(snap.packageName)) return@withContext err("blocked_app")

        val num = args.get("number")?.asInt ?: -1
        val label = args.get("label")?.asString ?: ""
        val text = args.get("text")?.asString ?: ""
        val submit = args.get("submit")?.asBoolean == true

        if (BlockedApps.isLuhnCardNumber(text)) return@withContext err("blocked_text")

        val target = snap.nodes.firstOrNull { it.number == num } ?: return@withContext err("stale_screen")
        if (!target.label.equals(label, ignoreCase = true)) return@withContext err("label_mismatch")

        target.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val bundle = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        if (!ok) return@withContext err("type_failed")

        if (submit) {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                target.node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
        }
        kotlinx.coroutines.delay(300)
        captureAndReturn(prevSig = snap.signature)
    }

    private suspend fun handleScroll(args: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        val svc = JarvisAccessibilityService.instance ?: return@withContext err("accessibility_off")
        val snap = lastSnapshot ?: return@withContext err("stale_screen")
        if (BlockedApps.isBlockedApp(snap.packageName)) return@withContext err("blocked_app")

        val dir = (args.get("direction")?.asString ?: "down").lowercase()
        val dm = context.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val cy = dm.heightPixels * 0.5f
        val dy = dm.heightPixels * 0.28f
        val dx = dm.widthPixels * 0.30f

        val ok = when (dir) {
            "up" -> svc.swipe(cx, cy - dy * 0.5f, cx, cy + dy)
            "left" -> svc.swipe(cx - dx * 0.5f, cy, cx + dx, cy)
            "right" -> svc.swipe(cx + dx * 0.5f, cy, cx - dx, cy)
            else -> svc.swipe(cx, cy + dy, cx, cy - dy * 0.5f)
        }
        if (!ok) {
            val action = if (dir == "up" || dir == "left") {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            }
            svc.rootInActiveWindow?.let { findScrollable(it) }?.performAction(action)
        }
        kotlinx.coroutines.delay(350)
        captureAndReturn(prevSig = snap.signature)
    }

    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollable(child)
            if (found != null) return found
        }
        return null
    }

    private suspend fun handlePressKey(args: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        val svc = JarvisAccessibilityService.instance ?: return@withContext err("accessibility_off")
        val key = (args.get("key")?.asString ?: "").lowercase()
        val ok = when (key) {
            "back" -> svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            "home" -> svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            "recents" -> svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            else -> false
        }
        if (!ok) return@withContext err("key_failed")
        kotlinx.coroutines.delay(300)
        captureAndReturn(prevSig = lastSnapshot?.signature)
    }

    private fun handleOpenApp(args: JsonObject): JsonObject {
        val appName = args.get("app_name")?.asString ?: return err("missing_app")
        if (BlockedApps.isBlockedApp(appName)) return err("blocked_app")

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val apps = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().contains(appName, ignoreCase = true)
        } ?: return err("app_not_found")

        val pkg = match.activityInfo.packageName
        if (BlockedApps.isBlockedApp(pkg)) return err("blocked_app")
        val launch = pm.getLaunchIntentForPackage(pkg) ?: return err("cannot_launch")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return okJson("opened" to pkg)
    }

    private fun handleOpenUrl(args: JsonObject): JsonObject {
        val url = args.get("url")?.asString ?: return err("missing_url")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return okJson("url" to url)
    }

    private fun handleMediaControl(args: JsonObject): JsonObject {
        val action = (args.get("action")?.asString ?: "").lowercase()
        val code = when (action) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return okJson("action" to action)
    }

    private fun handleSetVolume(args: JsonObject): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (args.has("percent")) {
            val pct = args.get("percent").asInt.coerceIn(0, 100)
            val target = (max * pct / 100f).toInt()
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } else {
            val dir = (args.get("direction")?.asString ?: "up").lowercase()
            val flag = if (dir == "down") AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, flag, 0)
        }
        return okJson("ok_volume" to true)
    }

    private fun handleFlashlight(args: JsonObject): JsonObject {
        val on = args.get("on")?.asBoolean ?: false
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull() ?: return err("no_camera")
            cm.setTorchMode(id, on)
            okJson("on" to on)
        } catch (_: Exception) {
            err("flashlight_failed")
        }
    }

    private fun handleSetAlarm(args: JsonObject): JsonObject {
        val hour = args.get("hour")?.asInt ?: return err("missing_hour")
        val minute = args.get("minute")?.asInt ?: 0
        val label = args.get("label")?.asString ?: "Jarvis"
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return okJson("alarm" to "$hour:$minute")
    }

    private fun handleSetTimer(args: JsonObject): JsonObject {
        val seconds = args.get("seconds")?.asInt ?: return err("missing_seconds")
        val label = args.get("label")?.asString ?: "Jarvis"
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return okJson("seconds" to seconds)
    }

    private fun handleCallContact(args: JsonObject): JsonObject {
        val name = args.get("name")?.asString ?: return err("missing_name")
        val confirmed = args.get("user_confirmed")?.asBoolean == true
        if (!confirmed) return err("needs_confirmation")
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$name")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            okJson("calling" to name)
        } catch (_: Exception) {
            err("call_failed")
        }
    }

    private suspend fun handleTapAt(args: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        val svc = JarvisAccessibilityService.instance ?: return@withContext err("accessibility_off")
        val x = args.get("x")?.asFloat ?: return@withContext err("missing_x")
        val y = args.get("y")?.asFloat ?: return@withContext err("missing_y")
        val ok = svc.tapAt(x, y)
        if (!ok) return@withContext err("tap_failed")
        kotlinx.coroutines.delay(350)
        captureAndReturn(prevSig = lastSnapshot?.signature)
    }

    private fun handleCameraIntent(action: String): JsonObject {
        return try {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            okJson("camera" to action)
        } catch (_: Exception) {
            err("camera_unavailable")
        }
    }

    private fun handlePlayVideo(args: JsonObject): JsonObject {
        val query = args.get("query")?.asString?.trim() ?: return err("missing_query")
        val url = "https://www.youtube.com/results?search_query=" + Uri.encode(query)
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            okJson("playing" to query)
        } catch (_: Exception) {
            err("play_failed")
        }
    }

    private fun handleDownloadFile(args: JsonObject): JsonObject {
        val url = args.get("url")?.asString?.trim() ?: return err("missing_url")
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return err("invalid_url")
        }
        val filename = args.get("filename")?.asString?.takeIf { it.isNotBlank() }
            ?: Uri.parse(url).lastPathSegment?.takeIf { it.isNotBlank() }
            ?: "jarvis_download"
        return try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
            val req = android.app.DownloadManager.Request(Uri.parse(url))
                .setTitle(filename)
                .addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
                .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, filename)
            val id = dm.enqueue(req)
            okJson("download_id" to id)
        } catch (_: Exception) {
            err("download_failed")
        }
    }

    private fun okJson(pair: Pair<String, Any>): JsonObject {
        return JsonObject().apply {
            addProperty("ok", true)
            when (val v = pair.second) {
                is Boolean -> addProperty(pair.first, v)
                is Number -> addProperty(pair.first, v)
                else -> addProperty(pair.first, v.toString())
            }
        }
    }

    private fun err(reason: String): JsonObject {
        return JsonObject().apply {
            addProperty("ok", false)
            addProperty("error", reason)
        }
    }
}
