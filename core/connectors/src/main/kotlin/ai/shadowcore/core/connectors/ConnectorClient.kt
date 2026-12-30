package ai.shadowcore.core.connectors

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Small clients for each provider's official REST API. Only the minimal
 * calls Shadow Core itself needs; every request uses the user's own token.
 */
class ConnectorClient(private val client: OkHttpClient = OkHttpClient()) {

    /** GitHub: verify the token and return the account login. */
    suspend fun githubWhoAmI(token: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/user")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("GitHub API HTTP ${response.code}: ${body.take(200)}")
            JSONObject(body).optString("login").ifBlank { "unknown" }
        }
    }

    /** Google Drive: upload bytes as a brand-new file (drive.file scope only). */
    suspend fun driveUpload(token: String, fileName: String, bytes: ByteArray, mime: String = "application/json"): String =
        withContext(Dispatchers.IO) {
            val jsonMedia = "application/json; charset=UTF-8".toMediaType()
            val metadata = JSONObject().put("name", fileName).toString()
            val body = MultipartBody.Builder("shadow_core_boundary_${System.currentTimeMillis()}")
                .setType(MultipartBody.MIXED)
                .addPart(
                    Headers.headersOf("Content-Type", "application/json; charset=UTF-8"),
                    metadata.toRequestBody(jsonMedia),
                )
                .addPart(
                    Headers.headersOf("Content-Type", mime),
                    bytes.toRequestBody(mime.toMediaType()),
                )
                .build()
            val request = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Drive upload HTTP ${response.code}: ${text.take(200)}")
                JSONObject(text).optString("id").ifBlank { "unknown" }
            }
        }

    /** Notion: search the connected workspace (used as the sanity check). */
    suspend fun notionSearch(token: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.notion.com/v1/search")
            .header("Authorization", "Bearer $token")
            .header("Notion-Version", "2022-06-28")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Notion API HTTP ${response.code}: ${body.take(200)}")
            val json = JSONObject(body)
            "${json.optJSONArray("results")?.length() ?: 0} results in workspace"
        }
    }

    /** Telegram: send a message through the user's own bot token. */
    suspend fun telegramSend(token: String, chatId: String, text: String): Boolean =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().put("chat_id", chatId).put("text", text)
            val request = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                runCatching { JSONObject(body).optBoolean("ok", false) }.getOrDefault(false)
            }
        }
}
