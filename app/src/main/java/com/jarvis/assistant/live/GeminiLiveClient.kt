package com.jarvis.assistant.live

import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val apiKey: String,
    private val voiceName: String,
    private val systemInstruction: String,
    private val toolDeclarations: JsonArray,
    private val listener: Listener
) {
    interface Listener {
        fun onSetupComplete()
        fun onAudioChunk(pcm24k: ByteArray)
        fun onInterrupted()
        fun onTurnComplete()
        fun onToolCall(id: String, name: String, args: JsonObject)
        fun onGoAway()
        fun onError(message: String)
        fun onClosed(code: Int, reason: String)
    }

    companion object {
        const val MODEL_ID = "models/gemini-3.1-flash-live-preview"
        private const val BASE_WS_URL =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key="
    }

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private var webSocket: WebSocket? = null

    fun connect() {
        val request = Request.Builder()
            .url(BASE_WS_URL + apiKey)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                sendSetup(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleJson(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleJson(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                listener.onClosed(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code
                val msg = if (code != null) "http $code" else (t.message ?: "socket error")
                listener.onError(msg)
            }
        })
    }

    private fun sendSetup(ws: WebSocket) {
        val setup = JsonObject().apply {
            add("setup", JsonObject().apply {
                addProperty("model", MODEL_ID)
                add("generationConfig", JsonObject().apply {
                    add("responseModalities", JsonArray().apply { add("AUDIO") })
                    add("speechConfig", JsonObject().apply {
                        add("voiceConfig", JsonObject().apply {
                            add("prebuiltVoiceConfig", JsonObject().apply {
                                addProperty("voiceName", voiceName)
                            })
                        })
                    })
                })
                add("systemInstruction", JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("text", systemInstruction)
                        })
                    })
                })
                add("realtimeInputConfig", JsonObject().apply {
                    add("automaticActivityDetection", JsonObject().apply {
                        addProperty("disabled", false)
                        addProperty("silenceDurationMs", 600)
                    })
                })
                add("inputAudioTranscription", JsonObject())
                if (toolDeclarations.size() > 0) {
                    add("tools", JsonArray().apply {
                        add(JsonObject().apply {
                            add("functionDeclarations", toolDeclarations)
                        })
                    })
                }
            })
        }
        ws.send(gson.toJson(setup))
    }

    fun sendAudioChunk(pcm16k: ByteArray) {
        val b64 = Base64.encodeToString(pcm16k, Base64.NO_WRAP)
        val payload = JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("audio", JsonObject().apply {
                    addProperty("mimeType", "audio/pcm;rate=16000")
                    addProperty("data", b64)
                })
            })
        }
        webSocket?.send(gson.toJson(payload))
    }

    fun sendImageFrame(jpegBytes: ByteArray) {
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val payload = JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("mediaChunks", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("mimeType", "image/jpeg")
                        addProperty("data", b64)
                    })
                })
            })
        }
        webSocket?.send(gson.toJson(payload))
    }

    fun sendUserText(text: String) {
        val payload = JsonObject().apply {
            add("clientContent", JsonObject().apply {
                add("turns", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("role", "user")
                        add("parts", JsonArray().apply {
                            add(JsonObject().apply {
                                addProperty("text", text)
                            })
                        })
                    })
                })
                addProperty("turnComplete", true)
            })
        }
        webSocket?.send(gson.toJson(payload))
    }

    fun sendToolResponse(id: String, name: String, responseObj: JsonObject) {
        val payload = JsonObject().apply {
            add("toolResponse", JsonObject().apply {
                add("functionResponses", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("id", id)
                        addProperty("name", name)
                        add("response", responseObj)
                    })
                })
            })
        }
        webSocket?.send(gson.toJson(payload))
    }

    private fun handleJson(raw: String) {
        val root = try {
            JsonParser.parseString(raw).asJsonObject
        } catch (_: Exception) {
            return
        }

        if (root.has("setupComplete")) {
            listener.onSetupComplete()
            return
        }
        if (root.has("goAway")) {
            listener.onGoAway()
            return
        }

        val toolCall = root.getAsJsonObject("toolCall")
        if (toolCall != null && toolCall.has("functionCalls")) {
            val calls = toolCall.getAsJsonArray("functionCalls")
            for (el in calls) {
                val fn = el.asJsonObject
                val id = fn.get("id")?.asString ?: ""
                val name = fn.get("name")?.asString ?: ""
                val args = fn.getAsJsonObject("args") ?: JsonObject()
                if (name.isNotEmpty()) {
                    listener.onToolCall(id, name, args)
                }
            }
        }

        val serverContent = root.getAsJsonObject("serverContent") ?: return
        if (serverContent.get("interrupted")?.asBoolean == true) {
            listener.onInterrupted()
        }

        val modelTurn = serverContent.getAsJsonObject("modelTurn")
        if (modelTurn != null && modelTurn.has("parts")) {
            val parts = modelTurn.getAsJsonArray("parts")
            for (partEl in parts) {
                val part = partEl.asJsonObject
                val inlineData = part.getAsJsonObject("inlineData") ?: continue
                val mime = inlineData.get("mimeType")?.asString ?: ""
                if (mime.startsWith("audio/pcm")) {
                    val b64 = inlineData.get("data")?.asString ?: continue
                    val pcm = Base64.decode(b64, Base64.DEFAULT)
                    listener.onAudioChunk(pcm)
                }
            }
        }

        if (serverContent.get("turnComplete")?.asBoolean == true) {
            listener.onTurnComplete()
        }
    }

    fun close() {
        try {
            webSocket?.close(1000, "done")
        } catch (_: Exception) {
        }
        webSocket = null
        client.dispatcher.executorService.shutdown()
    }
}
