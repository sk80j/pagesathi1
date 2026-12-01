package com.example.data.remote

import com.example.security.PathSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class MetaCapiPayload(
    val pixelId: String,
    val eventName: String,
    val eventTimeSeconds: Long,
    val eventId: String,
    val actionSource: String = "website",
    val eventSourceUrl: String,
    val clientUserAgent: String,
    val clientIpAddress: String = "",
    val externalIdHashed: String = "", // 64-char lowercase SHA-256 hex of non-PII session/workspace ID
    val fbc: String = "",
    val fbp: String = "",
    val utmSource: String = "",
    val utmCampaign: String = "",
    val consentGranted: Boolean = false,
    val testMode: Boolean = true,
    val testEventCode: String = ""
)

data class MetaFieldValidation(
    val field: String,
    val valid: Boolean,
    val message: String
)

data class MetaCapiSendResult(
    val accepted: Boolean,
    val httpStatus: Int? = null,
    val eventsReceived: Int = 0,
    val eventId: String = "",
    val testEventCode: String = "",
    val errorCode: String = "",
    val errorSubcode: String = "",
    val errorUserTitle: String = "",
    val errorUserMessage: String = "",
    val errorMessage: String = "",
    val fbtraceId: String = "",
    val nextStep: String = "",
    val fieldValidations: List<MetaFieldValidation> = emptyList(),
    val sanitizedPayloadJson: String = ""
)

/**
 * Real Meta Conversions API (Graph API v21.0) client.
 *
 * Strictly validates every field against Meta's official Conversions API documentation:
 * - For action_source = "website", requires valid public HTTPS event_source_url and non-empty client_user_agent.
 * - Requires sufficient customer information parameters in user_data (client_user_agent + SHA-256 external_id array
 *   or consented fbc/fbp/client_ip_address) to prevent Error 100 / Subcode 2804050 ("Invalid parameter").
 * - Rejects placeholder/dummy domains (localhost, .invalid, example.com, yourdomain.com).
 * - Never sends Telegram username, phone, or other personal data by default.
 * - Never logs, returns, or embeds the CAPI access token in payload previews or error diagnostics.
 */
class MetaCapiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val supportedEvents = setOf(
        "Subscribe", "Lead", "CompleteRegistration", "Contact", "ViewContent", "StartTrial", "SubmitApplication"
    )

    private val supportedActionSources = setOf(
        "website", "app", "chat", "email", "other", "phone_call", "physical_store", "system_generated", "business_messaging"
    )

    private val sha256HexRegex = Regex("^[a-f0-9]{64}$")
    private val pixelIdRegex = Regex("^[0-9]{5,20}$")
    private val fbCookieRegex = Regex("^fb\\.[0-9]+\\.[0-9]{10,16}\\..+$")
    private val testEventCodeRegex = Regex("^[A-Za-z0-9_-]{4,40}$")
    private val placeholderHosts = setOf(
        "localhost", "127.0.0.1", "0.0.0.0", "example.com", "www.example.com",
        "test.com", "yourdomain.com", "pages.yourdomain.com", "yourdomain.in", "pages.yourdomain.in"
    )

    private fun isValidPublicHttpsUrl(rawUrl: String): Boolean {
        if (!PathSecurity.isSafeHttpUrl(rawUrl) || !rawUrl.startsWith("https://")) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank() || !host.contains('.')) return false
        if (host in placeholderHosts) return false
        if (host.endsWith(".invalid") || host.endsWith(".local") || host.endsWith(".localhost") || host.endsWith(".test")) return false
        if (host.contains("setup_required") || host.contains("your_domain") || host.contains("placeholder")) return false
        return true
    }

    private fun isValidPublicIp(ip: String): Boolean {
        val clean = ip.trim()
        if (clean.isBlank()) return false
        val ipv4Parts = clean.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 0 || a == 10 || a == 127) return false
            if (a == 169 && b == 254) return false
            if (a == 172 && b in 16..31) return false
            if (a == 192 && b == 168) return false
            return true
        }
        val lower = clean.lowercase()
        if (lower.contains(':')) {
            if (lower == "::1" || lower == "::" || lower.startsWith("fe80:") || lower.startsWith("fc") || lower.startsWith("fd")) {
                return false
            }
            return Regex("^[0-9a-f:]+$").matches(lower)
        }
        return false
    }

    /**
     * Validates every field of the CAPI payload against Meta's official Graph API v22.0 specification.
     */
    fun validateFields(payload: MetaCapiPayload, accessToken: String): List<MetaFieldValidation> {
        val checks = mutableListOf<MetaFieldValidation>()

        val cleanPixel = payload.pixelId.trim()
        checks.add(
            MetaFieldValidation(
                field = "pixel_id",
                valid = pixelIdRegex.matches(cleanPixel),
                message = if (pixelIdRegex.matches(cleanPixel)) "Valid numeric Pixel ID ($cleanPixel)"
                else "Setup required: Enter a valid numeric Meta Pixel/Dataset ID (5–20 digits)."
            )
        )

        val cleanToken = accessToken.trim()
        val tokenOk = cleanToken.length >= 20 && !cleanToken.any { it.isWhitespace() } &&
            !cleanToken.contains("YOUR_", ignoreCase = true) && !cleanToken.contains("PLACEHOLDER", ignoreCase = true)
        checks.add(
            MetaFieldValidation(
                field = "access_token",
                valid = tokenOk,
                message = if (tokenOk) "CAPI Access Token present (encrypted & masked)"
                else "Setup required: Provide a valid Meta Conversions API Access Token without spaces or placeholders."
            )
        )

        val eventOk = payload.eventName in supportedEvents
        checks.add(
            MetaFieldValidation(
                field = "event_name",
                valid = eventOk,
                message = if (eventOk) "Supported standard event: ${payload.eventName}"
                else "Unsupported event_name '${payload.eventName}'. Use Subscribe, Lead, CompleteRegistration, Contact, or ViewContent."
            )
        )

        val nowSec = System.currentTimeMillis() / 1000L
        val sevenDaysAgo = nowSec - (7L * 86_400L)
        val timeOk = payload.eventTimeSeconds in sevenDaysAgo..(nowSec + 60L)
        checks.add(
            MetaFieldValidation(
                field = "event_time",
                valid = timeOk,
                message = if (timeOk) "Valid UNIX epoch timestamp (${payload.eventTimeSeconds})"
                else "event_time must be a valid UNIX timestamp in seconds within the last 7 days and not in the future."
            )
        )

        val eventIdOk = payload.eventId.isNotBlank() && payload.eventId.length <= 128
        checks.add(
            MetaFieldValidation(
                field = "event_id",
                valid = eventIdOk,
                message = if (eventIdOk) "Unique event_id ready (${payload.eventId})"
                else "event_id is required (1–128 chars) for Pixel + CAPI deduplication."
            )
        )

        val actionSourceOk = payload.actionSource in supportedActionSources
        checks.add(
            MetaFieldValidation(
                field = "action_source",
                valid = actionSourceOk,
                message = if (actionSourceOk) "action_source = '${payload.actionSource}'"
                else "Invalid action_source '${payload.actionSource}'."
            )
        )

        val urlRequired = payload.actionSource == "website"
        val urlClean = payload.eventSourceUrl.trim()
        val urlOk = if (urlRequired) {
            isValidPublicHttpsUrl(urlClean)
        } else {
            urlClean.isBlank() || isValidPublicHttpsUrl(urlClean)
        }
        checks.add(
            MetaFieldValidation(
                field = "event_source_url",
                valid = urlOk,
                message = when {
                    !urlRequired && urlClean.isBlank() -> "Omitted cleanly (not required when action_source='${payload.actionSource}')"
                    urlOk -> "Valid public HTTPS URL ($urlClean)"
                    else -> "Enter a real public HTTPS domain (no localhost, .invalid, or example.com placeholders) when sending event_source_url."
                }
            )
        )

        val uaClean = payload.clientUserAgent.trim()
        val uaValidValue = uaClean.length >= 10 && !uaClean.equals("test", true) && !uaClean.equals("placeholder", true)
        val uaOk = if (urlRequired) uaValidValue else (uaClean.isBlank() || uaValidValue)
        checks.add(
            MetaFieldValidation(
                field = "user_data.client_user_agent",
                valid = uaOk,
                message = when {
                    !urlRequired && uaClean.isBlank() -> "Omitted cleanly (optional when action_source='${payload.actionSource}')"
                    uaOk -> "Real unhashed client_user_agent present"
                    else -> "Required for action_source='website': Real unhashed browser/device client_user_agent must be sent inside user_data."
                }
            )
        )

        val extOk = payload.externalIdHashed.isBlank() || sha256HexRegex.matches(payload.externalIdHashed.trim())
        val ipOk = payload.clientIpAddress.isBlank() || isValidPublicIp(payload.clientIpAddress)
        val fbcOk = !payload.consentGranted || payload.fbc.isBlank() || fbCookieRegex.matches(payload.fbc.trim())
        val fbpOk = !payload.consentGranted || payload.fbp.isBlank() || fbCookieRegex.matches(payload.fbp.trim())
        val hasMatchParam = (payload.externalIdHashed.isNotBlank() && extOk) ||
            (payload.clientIpAddress.isNotBlank() && ipOk) ||
            (payload.consentGranted && payload.fbc.isNotBlank() && fbcOk) ||
            (payload.consentGranted && payload.fbp.isNotBlank() && fbpOk)

        checks.add(
            MetaFieldValidation(
                field = "user_data (matching parameters)",
                valid = extOk && ipOk && fbcOk && fbpOk && hasMatchParam,
                message = when {
                    !extOk -> "user_data.external_id must be a lowercase 64-character SHA-256 hex digest."
                    !ipOk -> "user_data.client_ip_address must be a valid public IPv4/IPv6 (no 127.0.0.1/0.0.0.0)."
                    !fbcOk -> "user_data.fbc must match Meta format fb.1.<timestamp>.<fbclid>."
                    !fbpOk -> "user_data.fbp must match Meta format fb.1.<timestamp>.<random>."
                    !hasMatchParam -> "Meta rejects sparse user_data (Error 100 / Subcode 2804050). Include SHA-256 external_id or valid IP/fbc/fbp alongside client_user_agent."
                    else -> "Valid non-PII user_data parameters ready (prevents subcode 2804050)"
                }
            )
        )

        if (payload.testMode) {
            val codeClean = payload.testEventCode.trim()
            val testCodeOk = testEventCodeRegex.matches(codeClean) &&
                !codeClean.equals("TEST_CODE", true) &&
                !codeClean.equals("YOUR_TEST_CODE", true) &&
                !codeClean.equals("PLACEHOLDER", true)
            checks.add(
                MetaFieldValidation(
                    field = "test_event_code",
                    valid = testCodeOk,
                    message = if (testCodeOk) "Test Mode active with code $codeClean (isolated from live reporting)"
                    else "Setup required: Enter the real Test Event Code from Meta Events Manager → Test Events (e.g., TEST12345)."
                )
            )
        }

        return checks
    }

    /**
     * Builds the exact official Meta Graph API v21.0 Conversions API JSON payload (without access_token).
     */
    fun buildRequestJson(payload: MetaCapiPayload): JSONObject {
        val userData = JSONObject()

        // 1. Unhashed client_user_agent INSIDE user_data (required for website; only included if valid)
        val uaClean = payload.clientUserAgent.trim()
        if (uaClean.length >= 10 && !uaClean.equals("test", true) && !uaClean.equals("placeholder", true)) {
            userData.put("client_user_agent", uaClean)
        }
        // 2. Non-PII hashed external_id array (SHA-256 hex) satisfies Meta customer-info threshold (prevents 2804050)
        if (payload.externalIdHashed.isNotBlank() && sha256HexRegex.matches(payload.externalIdHashed.trim())) {
            userData.put("external_id", JSONArray().put(payload.externalIdHashed.trim()))
        }
        // 3. Optional real public client_ip_address (unhashed)
        if (payload.clientIpAddress.isNotBlank() && isValidPublicIp(payload.clientIpAddress)) {
            userData.put("client_ip_address", payload.clientIpAddress.trim())
        }
        // 4. Permitted attribution cookies ONLY when consent granted and format validated.
        // Never send Telegram username, phone, or other personal data by default.
        if (payload.consentGranted) {
            if (payload.fbc.isNotBlank() && fbCookieRegex.matches(payload.fbc.trim())) {
                userData.put("fbc", payload.fbc.trim())
            }
            if (payload.fbp.isNotBlank() && fbCookieRegex.matches(payload.fbp.trim())) {
                userData.put("fbp", payload.fbp.trim())
            }
        }

        val customData = JSONObject()
        if (payload.utmSource.isNotBlank()) customData.put("utm_source", payload.utmSource.trim())
        if (payload.utmCampaign.isNotBlank()) customData.put("utm_campaign", payload.utmCampaign.trim())

        val eventObj = JSONObject().apply {
            put("event_name", payload.eventName)
            put("event_time", payload.eventTimeSeconds)
            put("event_id", payload.eventId)
            put("action_source", payload.actionSource)
            val cleanUrl = payload.eventSourceUrl.trim()
            if (cleanUrl.isNotBlank() && isValidPublicHttpsUrl(cleanUrl)) {
                put("event_source_url", cleanUrl)
            }
            put("user_data", userData)
            if (customData.length() > 0) {
                put("custom_data", customData)
            }
        }

        return JSONObject().apply {
            put("data", JSONArray().put(eventObj))
            if (payload.testMode && payload.testEventCode.isNotBlank()) {
                put("test_event_code", payload.testEventCode.trim())
            }
        }
    }

    private fun redactToken(text: String?, token: String): String {
        if (text.isNullOrBlank()) return ""
        return if (token.isNotBlank()) text.replace(token.trim(), "[REDACTED_TOKEN]") else text
    }

    suspend fun sendEvent(payload: MetaCapiPayload, accessToken: String): MetaCapiSendResult =
        withContext(Dispatchers.IO) {
            val validations = validateFields(payload, accessToken)
            val sanitizedPayload = buildRequestJson(payload).toString(2)
            val failedChecks = validations.filter { !it.valid }

            if (failedChecks.isNotEmpty()) {
                val summary = failedChecks.joinToString("; ") { "${it.field}: ${it.message}" }
                return@withContext MetaCapiSendResult(
                    accepted = false,
                    eventId = payload.eventId,
                    testEventCode = payload.testEventCode.trim(),
                    errorCode = "PREFLIGHT_VALIDATION",
                    errorMessage = summary,
                    nextStep = "Fix the highlighted payload field(s) above before sending to Meta.",
                    fieldValidations = validations,
                    sanitizedPayloadJson = sanitizedPayload
                )
            }

            // Send access token strictly via Authorization header so it never appears in URL logs or payload previews.
            val url = "https://graph.facebook.com/v22.0/${payload.pixelId.trim()}/events"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${accessToken.trim()}")
                .post(buildRequestJson(payload).toString().toRequestBody(jsonMediaType))
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val status = response.code
                    val rawBody = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    val traceId = json?.optString("fbtrace_id").orEmpty()
                        .ifBlank { json?.optJSONObject("error")?.optString("fbtrace_id").orEmpty() }

                    if (response.isSuccessful && json != null && json.optInt("events_received", 0) > 0) {
                        val received = json.optInt("events_received", 0)
                        return@withContext MetaCapiSendResult(
                            accepted = true,
                            httpStatus = status,
                            eventsReceived = received,
                            eventId = payload.eventId,
                            testEventCode = payload.testEventCode.trim(),
                            fbtraceId = traceId,
                            nextStep = if (payload.testMode) {
                                "Meta accepted $received test event (event_id: ${payload.eventId}). Open Meta Events Manager → Test Events (${payload.testEventCode.trim()}) to verify it appeared, then click Confirm."
                            } else {
                                "Meta accepted $received live Conversions API event (event_id: ${payload.eventId})."
                            },
                            fieldValidations = validations,
                            sanitizedPayloadJson = sanitizedPayload
                        )
                    }

                    val errObj = json?.optJSONObject("error")
                    val errCode = errObj?.optInt("code", 0)?.takeIf { it != 0 }?.toString().orEmpty()
                    val errSub = errObj?.optInt("error_subcode", 0)?.takeIf { it != 0 }?.toString().orEmpty()
                    val errUserTitle = redactToken(errObj?.optString("error_user_title"), accessToken)
                    val errUserMsg = redactToken(errObj?.optString("error_user_msg"), accessToken)
                    val errMsg = redactToken(
                        errObj?.optString("message").orEmpty()
                            .ifBlank { "Meta rejected the request (HTTP $status)." },
                        accessToken
                    )

                    val nextStep = when {
                        errSub == "2804050" -> "Meta subcode 2804050: Insufficient customer information in user_data. Include unhashed client_user_agent with SHA-256 external_id (or valid public IP/fbp/fbc)."
                        errSub == "2804019" -> "Meta subcode 2804019: Unexpected key or missing required event field (verify event_time, event_name, and user_data nesting)."
                        errSub == "2804007" -> "Meta subcode 2804007: Invalid client_ip_address format in user_data. Only send a valid unhashed public IPv4/IPv6 address."
                        errSub == "2804001" || errSub == "2804003" -> "Meta subcode $errSub: Invalid field type or SHA-256 hash formatting inside user_data."
                        errSub == "2804016" -> "Meta subcode 2804016: Invalid action_source, event_source_url, or custom_data field value."
                        errCode == "190" -> "Meta code 190: CAPI Access Token is invalid or expired. Generate a new Conversions API token in Meta Events Manager → Settings."
                        errCode == "100" -> "Meta code 100 (Invalid parameter): Inspect exact subcode and error_user_msg above; verify Pixel ID, public HTTPS event_source_url, and active test_event_code."
                        errCode == "803" || errCode == "10" -> "Verify Pixel/Dataset ID and Business Manager permissions for this CAPI Access Token."
                        else -> "Review Meta error code, subcode, and message above, fix settings, and re-test."
                    }

                    MetaCapiSendResult(
                        accepted = false,
                        httpStatus = status,
                        eventId = payload.eventId,
                        testEventCode = payload.testEventCode.trim(),
                        errorCode = errCode.ifBlank { "HTTP_$status" },
                        errorSubcode = errSub,
                        errorUserTitle = errUserTitle,
                        errorUserMessage = errUserMsg,
                        errorMessage = errMsg,
                        fbtraceId = traceId,
                        nextStep = nextStep,
                        fieldValidations = validations,
                        sanitizedPayloadJson = sanitizedPayload
                    )
                }
            } catch (e: Exception) {
                MetaCapiSendResult(
                    accepted = false,
                    eventId = payload.eventId,
                    testEventCode = payload.testEventCode.trim(),
                    errorCode = "NETWORK_ERROR",
                    errorMessage = redactToken(e.message ?: "Unable to reach graph.facebook.com", accessToken),
                    nextStep = "Check internet connectivity and retry. Verified Telegram requests are safely retained.",
                    fieldValidations = validations,
                    sanitizedPayloadJson = sanitizedPayload
                )
            }
        }
}
