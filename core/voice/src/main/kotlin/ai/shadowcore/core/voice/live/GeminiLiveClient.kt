package ai.shadowcore.core.voice.live

import android.util.Base64
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thin WebSocket client for Google's Gemini Live API over the
 * BidiGenerateContent protocol (v1beta). The API key is supplied at runtime
 * by the user in Settings — it is never hardcoded or bundled.
 *
 * Wire format (JSON over WSS):
 *  → {"setup": {model, generationConfig{responseModalities, speechConfig},
 *               systemInstruction?, inputAudioTranscription, outputAudioTranscription}}
 *  → {"realtimeInput": {"audio": {data: <base64 pcm>, mimeType: "audio/pcm;rate=16000"}}}
 *  → {"clientContent": {"turns": [...], "turnComplete": true}}
 *  ← {"setupComplete": {}}
 *  ← {"serverContent": {"interrupted": true}}
 *  ← {"serverContent": {"modelTurn": {"parts": [{"inlineData": {mimeType, data}}]}}}
 *  ← {"serverContent": {"inputTranscription": {"text": ...}}}
 *  ← {"serverContent": {"outputTranscription": {"text": ...}}}
 *  ← {"serverContent": {"turnComplete": true}}
 */
class GeminiLiveClient(
    private val apiKey: String,
    private val listener: Listener,
) : WebSocketListener() {

    interface Listener {
        fun onSetupComplete()
        fun onAudioChunk(pcmBase64: String)
        fun onInterrupted()
        fun onTurnComplete()
        fun onInputTranscript(text: String)
        fun onOutputTranscript(text: String)
        fun onClosed(error: String?)
    }

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var pendingSetup: String? = null

    fun connect(model: String, voiceName: String, languageCode: String, systemInstruction: String) {
        val url = "$WSS_ENDPOINT?key=$apiKey"
        pendingSetup = buildSetup(model, voiceName, languageCode, systemInstruction)
        webSocket = client.newWebSocket(Request.Builder().url(url).build(), this)
    }

    fun sendAudioChunk(base64Pcm: String) {
        val message = JSONObject()
            .put(
                "realtimeInput",
                JSONObject().put(
                    "audio",
                    JSONObject().put("data", base64Pcm).put("mimeType", "audio/pcm;rate=16000"),
                ),
            )
        webSocket?.send(message.toString())
    }

    fun sendAudioStreamEnd() {
        webSocket?.send(JSONObject().put("realtimeInput", JSONObject().put("audioStreamEnd", true)).toString())
    }

    fun sendText(text: String) {
        val turn = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", text)))
        val message = JSONObject()
            .put("clientContent", JSONObject().put("turns", JSONArray().put(turn)).put("turnComplete", true))
        webSocket?.send(message.toString())
    }

    fun close() {
        try {
            webSocket?.close(NORMAL_CLOSE, "session ended")
        } catch (_: Exception) {
        }
        webSocket = null
    }

    override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
        pendingSetup?.let { webSocket.send(it) }
        pendingSetup = null
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return
        if (root.has("setupComplete")) {
            listener.onSetupComplete()
            return
        }
        val content = root.optJSONObject("serverContent") ?: return
        if (content.optBoolean("interrupted", false)) {
            listener.onInterrupted()
        }
        content.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
            for (index in 0 until parts.length()) {
                val inline = parts.optJSONObject(index)?.optJSONObject("inlineData") ?: continue
                val mime = inline.optString("mimeType", "")
                if (mime.startsWith("audio/")) {
                    inline.optString("data").takeIf { it.isNotBlank() }?.let(listener::onAudioChunk)
                }
            }
        }
        content.optJSONObject("inputTranscription")?.optString("text")
            ?.takeIf { it.isNotEmpty() }?.let(listener::onInputTranscript)
        content.optJSONObject("outputTranscription")?.optString("text")
            ?.takeIf { it.isNotEmpty() }?.let(listener::onOutputTranscript)
        if (content.optBoolean("turnComplete", false)) {
            listener.onTurnComplete()
        }
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
        listener.onClosed(t.message ?: "connection failed")
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        listener.onClosed(reason.ifBlank { null })
    }

    private fun buildSetup(
        model: String,
        voiceName: String,
        languageCode: String,
        systemInstruction: String,
    ): String {
        val speechConfig = JSONObject()
            .put(
                "voiceConfig",
                JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName)),
            )
            .put("languageCode", languageCode)
        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speechConfig)
        val setup = JSONObject()
            .put("model", "models/$model")
            .put("generationConfig", generationConfig)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
        if (systemInstruction.isNotBlank()) {
            setup.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))),
            )
        }
        return JSONObject().put("setup", setup).toString()
    }

    companion object {
        const val WSS_ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private const val NORMAL_CLOSE = 1000
    }
}
