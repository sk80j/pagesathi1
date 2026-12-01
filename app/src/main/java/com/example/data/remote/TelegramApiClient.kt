package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class TelegramBotCheckResult(
    val ok: Boolean,
    val botId: Long? = null,
    val botUsername: String = "",
    val chatTitle: String = "",
    val isAdmin: Boolean = false,
    val canInviteUsers: Boolean = false,
    val httpStatus: Int? = null,
    val errorMessage: String = ""
)

data class TelegramWebhookResult(
    val ok: Boolean,
    val webhookUrl: String = "",
    val pendingUpdateCount: Int = 0,
    val lastErrorMessage: String = "",
    val httpStatus: Int? = null,
    val diagnostic: String = ""
)

data class TelegramInviteLinkResult(
    val ok: Boolean,
    val inviteLink: String? = null,
    val httpStatus: Int? = null,
    val errorMessage: String = ""
)

/**
 * Real Telegram Bot API client over HTTPS. Never logs or returns raw bot tokens.
 */
class TelegramApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun redactToken(message: String?, token: String): String {
        if (message.isNullOrBlank()) return ""
        return if (token.isNotBlank()) message.replace(token, "[REDACTED_TOKEN]") else message
    }

    private suspend fun postTelegram(
        botToken: String,
        method: String,
        payload: JSONObject = JSONObject()
    ): Pair<Int?, JSONObject?> = withContext(Dispatchers.IO) {
        if (botToken.isBlank() || !botToken.contains(":")) {
            return@withContext null to JSONObject().apply {
                put("ok", false)
                put("description", "Invalid or missing Telegram bot token format.")
            }
        }
        val url = "https://api.telegram.org/bot${botToken.trim()}/$method"
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                val parsed = runCatching { JSONObject(body) }.getOrElse {
                    JSONObject().apply {
                        put("ok", false)
                        put("description", "HTTP $code: Unable to parse Telegram response")
                    }
                }
                code to parsed
            }
        } catch (e: Exception) {
            null to JSONObject().apply {
                put("ok", false)
                put("description", redactToken(e.message ?: "Network error contacting Telegram API", botToken))
            }
        }
    }

    suspend fun testConnectionAndPermissions(botToken: String, chatId: String): TelegramBotCheckResult {
        if (botToken.isBlank() || chatId.isBlank()) {
            return TelegramBotCheckResult(
                ok = false,
                errorMessage = "Setup required: Enter both Bot Token and Channel/Group ID."
            )
        }
        val (meCode, meJson) = postTelegram(botToken, "getMe")
        if (meJson == null || !meJson.optBoolean("ok", false)) {
            return TelegramBotCheckResult(
                ok = false,
                httpStatus = meCode,
                errorMessage = redactToken(meJson?.optString("description", "getMe failed"), botToken)
            )
        }
        val meResult = meJson.optJSONObject("result")
        val botId = meResult?.optLong("id") ?: 0L
        val botUsername = meResult?.optString("username").orEmpty()

        val (chatCode, chatJson) = postTelegram(
            botToken,
            "getChat",
            JSONObject().put("chat_id", chatId.trim())
        )
        if (chatJson == null || !chatJson.optBoolean("ok", false)) {
            return TelegramBotCheckResult(
                ok = false,
                botId = botId,
                botUsername = botUsername,
                httpStatus = chatCode,
                errorMessage = "Bot verified (@$botUsername), but channel check failed: " +
                    redactToken(chatJson?.optString("description", "getChat failed"), botToken)
            )
        }
        val chatTitle = chatJson.optJSONObject("result")?.optString("title").orEmpty()
            .ifBlank { chatJson.optJSONObject("result")?.optString("username").orEmpty() }

        val (memberCode, memberJson) = postTelegram(
            botToken,
            "getChatMember",
            JSONObject()
                .put("chat_id", chatId.trim())
                .put("user_id", botId)
        )
        if (memberJson == null || !memberJson.optBoolean("ok", false)) {
            return TelegramBotCheckResult(
                ok = false,
                botId = botId,
                botUsername = botUsername,
                chatTitle = chatTitle,
                httpStatus = memberCode,
                errorMessage = "Unable to inspect bot admin permissions: " +
                    redactToken(memberJson?.optString("description", "getChatMember failed"), botToken)
            )
        }
        val memberResult = memberJson.optJSONObject("result")
        val status = memberResult?.optString("status").orEmpty()
        val isAdmin = status == "administrator" || status == "creator"
        val canInvite = status == "creator" || memberResult?.optBoolean("can_invite_users", false) == true

        return TelegramBotCheckResult(
            ok = isAdmin && canInvite,
            botId = botId,
            botUsername = botUsername,
            chatTitle = chatTitle,
            isAdmin = isAdmin,
            canInviteUsers = canInvite,
            httpStatus = memberCode,
            errorMessage = when {
                !isAdmin -> "Bot @$botUsername is not an admin in this channel/group (status: $status)."
                !canInvite -> "Bot @$botUsername is missing 'Invite Users via Link' permission."
                else -> ""
            }
        )
    }

    suspend fun setWebhook(botToken: String, webhookUrl: String, secretToken: String): TelegramWebhookResult {
        if (webhookUrl.isBlank() || !webhookUrl.startsWith("https://")) {
            return TelegramWebhookResult(
                ok = false,
                diagnostic = "Setup required: A valid HTTPS webhook URL is required by Telegram."
            )
        }
        val payload = JSONObject().apply {
            put("url", webhookUrl.trim())
            put("secret_token", secretToken)
            put("allowed_updates", JSONArray(listOf("chat_join_request", "chat_member")))
            put("drop_pending_updates", false)
        }
        val (code, json) = postTelegram(botToken, "setWebhook", payload)
        val ok = json?.optBoolean("ok", false) == true
        return TelegramWebhookResult(
            ok = ok,
            webhookUrl = if (ok) webhookUrl else "",
            httpStatus = code,
            diagnostic = redactToken(json?.optString("description", if (ok) "Webhook set" else "setWebhook failed"), botToken)
        )
    }

    suspend fun getWebhookInfo(botToken: String): TelegramWebhookResult {
        val (code, json) = postTelegram(botToken, "getWebhookInfo")
        if (json == null || !json.optBoolean("ok", false)) {
            return TelegramWebhookResult(
                ok = false,
                httpStatus = code,
                diagnostic = redactToken(json?.optString("description", "getWebhookInfo failed"), botToken)
            )
        }
        val res = json.optJSONObject("result")
        val url = res?.optString("url").orEmpty()
        val pending = res?.optInt("pending_update_count", 0) ?: 0
        val lastErr = res?.optString("last_error_message").orEmpty()
        return TelegramWebhookResult(
            ok = url.isNotBlank(),
            webhookUrl = url,
            pendingUpdateCount = pending,
            lastErrorMessage = redactToken(lastErr, botToken),
            httpStatus = code,
            diagnostic = if (url.isBlank()) "Setup required: No webhook is currently set on Telegram." else "Active webhook confirmed."
        )
    }

    suspend fun deleteWebhook(botToken: String): TelegramWebhookResult {
        val (code, json) = postTelegram(botToken, "deleteWebhook")
        val ok = json?.optBoolean("ok", false) == true
        return TelegramWebhookResult(
            ok = ok,
            httpStatus = code,
            diagnostic = redactToken(json?.optString("description", if (ok) "Webhook removed" else "deleteWebhook failed"), botToken)
        )
    }

    suspend fun createJoinRequestInviteLink(
        botToken: String,
        chatId: String,
        sessionLabel: String,
        expireEpochSeconds: Long
    ): TelegramInviteLinkResult {
        val payload = JSONObject().apply {
            put("chat_id", chatId.trim())
            put("name", sessionLabel.take(32))
            put("creates_join_request", true)
            put("expire_date", expireEpochSeconds)
        }
        val (code, json) = postTelegram(botToken, "createChatInviteLink", payload)
        if (json == null || !json.optBoolean("ok", false)) {
            return TelegramInviteLinkResult(
                ok = false,
                httpStatus = code,
                errorMessage = redactToken(json?.optString("description", "createChatInviteLink failed"), botToken)
            )
        }
        val link = json.optJSONObject("result")?.optString("invite_link").orEmpty()
        return if (link.isNotBlank()) {
            TelegramInviteLinkResult(ok = true, inviteLink = link, httpStatus = code)
        } else {
            TelegramInviteLinkResult(ok = false, httpStatus = code, errorMessage = "Telegram returned empty invite_link")
        }
    }

    suspend fun approveChatJoinRequest(botToken: String, chatId: String, telegramUserId: Long): Boolean {
        val payload = JSONObject().apply {
            put("chat_id", chatId.trim())
            put("user_id", telegramUserId)
        }
        val (_, json) = postTelegram(botToken, "approveChatJoinRequest", payload)
        return json?.optBoolean("ok", false) == true
    }
}
