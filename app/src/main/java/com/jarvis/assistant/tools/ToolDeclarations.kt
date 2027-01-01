package com.jarvis.assistant.tools

import com.google.gson.JsonArray
import com.google.gson.JsonObject

object ToolDeclarations {
    fun buildAll(): JsonArray {
        return JsonArray().apply {
            add(fn("inspect_screen", "Inspect the current screen elements."))
            add(fn("tap", "Tap an element by number and exact label.", props(
                "number" to "integer",
                "label" to "string",
                "mode" to "string",
                "user_confirmed" to "boolean"
            ), listOf("number", "label")))
            add(fn("type_text", "Type text into an input element.", props(
                "number" to "integer",
                "label" to "string",
                "text" to "string",
                "submit" to "boolean",
                "clear_first" to "boolean"
            ), listOf("number", "label", "text")))
            add(fn("scroll", "Scroll the screen.", props(
                "direction" to "string",
                "amount" to "integer"
            ), listOf("direction")))
            add(fn("press_key", "Press a system key: back, home, recents, enter.", props(
                "key" to "string"
            ), listOf("key")))
            add(fn("wait", "Wait for the screen to settle.", props(
                "ms" to "integer"
            ), listOf("ms")))
            add(fn("open_app", "Open an installed app by name.", props(
                "app_name" to "string"
            ), listOf("app_name")))
            add(fn("open_url", "Open a web URL.", props(
                "url" to "string"
            ), listOf("url")))
            add(fn("media_control", "Control media playback: play, pause, next, previous.", props(
                "action" to "string"
            ), listOf("action")))
            add(fn("set_volume", "Set or adjust media volume.", props(
                "percent" to "integer",
                "direction" to "string"
            )))
            add(fn("set_flashlight", "Turn flashlight on or off.", props(
                "on" to "boolean"
            ), listOf("on")))
            add(fn("set_alarm", "Set an alarm.", props(
                "hour" to "integer",
                "minute" to "integer",
                "label" to "string"
            ), listOf("hour", "minute")))
            add(fn("set_timer", "Set a countdown timer.", props(
                "seconds" to "integer",
                "label" to "string"
            ), listOf("seconds")))
            add(fn("call_contact", "Call a contact by name or number.", props(
                "name" to "string",
                "user_confirmed" to "boolean"
            ), listOf("name")))
            add(fn("set_voice", "Switch Jarvis voice.", props(
                "name" to "string"
            ), listOf("name")))
            add(fn("task_done", "Mark the current task as done.", props(
                "summary" to "string"
            ), listOf("summary")))
            add(fn("show_visual", "Show a visual explanation card with a real image and points on screen.", props(
                "title" to "string",
                "points" to "string",
                "image_url" to "string",
                "diagram_type" to "string"
            ), listOf("title", "points")))
            add(fn("tap_at", "Tap exact screen coordinates (x, y) when an icon has no label.", props(
                "x" to "integer",
                "y" to "integer"
            ), listOf("x", "y")))
            add(fn("download_file", "Download a file from a URL to the Downloads folder.", props(
                "url" to "string",
                "filename" to "string"
            ), listOf("url")))
            add(fn("record_video", "Open camera in video recording mode."))
            add(fn("take_photo", "Open camera to take a photo."))
            add(fn("play_video", "Search and play a video or song on YouTube or video player.", props(
                "query" to "string"
            ), listOf("query")))
        }
    }

    private fun fn(
        name: String,
        description: String,
        properties: JsonObject = JsonObject(),
        required: List<String> = emptyList()
    ): JsonObject {
        return JsonObject().apply {
            addProperty("name", name)
            addProperty("description", description)
            add("parameters", JsonObject().apply {
                addProperty("type", "OBJECT")
                add("properties", properties)
                if (required.isNotEmpty()) {
                    add("required", JsonArray().apply { required.forEach { add(it) } })
                }
            })
        }
    }

    private fun props(vararg pairs: Pair<String, String>): JsonObject {
        return JsonObject().apply {
            for ((k, t) in pairs) {
                add(k, JsonObject().apply { addProperty("type", t.uppercase()) })
            }
        }
    }
}
