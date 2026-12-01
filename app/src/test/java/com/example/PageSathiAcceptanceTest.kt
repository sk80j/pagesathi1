package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PageModes
import com.example.data.db.PageSathiDatabase
import com.example.data.db.PaymentStatus
import com.example.data.db.PermissionStatuses
import com.example.data.db.TrackingMethods
import com.example.data.db.UpdateProcessingStatuses
import com.example.data.db.WebhookStatuses
import com.example.data.remote.MetaCapiClient
import com.example.data.remote.MetaCapiPayload
import com.example.data.remote.TelegramApiClient
import com.example.data.repo.AnalyticsFilter
import com.example.data.repo.AttributionAndAnalyticsService
import com.example.data.repo.AuthAndBillingService
import com.example.data.repo.PageCreationRequest
import com.example.data.repo.PagesAndTrackingService
import com.example.data.storage.PageFileStorage
import com.example.security.CryptoManager
import com.example.security.RateLimiter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PageSathiAcceptanceTest {

    private lateinit var context: Context
    private lateinit var db: PageSathiDatabase
    private lateinit var crypto: CryptoManager
    private lateinit var storage: PageFileStorage

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = PageSathiDatabase.createInMemory(context)
        crypto = CryptoManager(context)
        storage = PageFileStorage(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun mockHttpClient(statusCode: Int, jsonBody: String): OkHttpClient {
        val interceptor = Interceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(statusCode)
                .message(if (statusCode == 200) "OK" else "Bad Request")
                .body(jsonBody.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @Test
    fun `reproduce and fix Meta Invalid parameter error 100 subcode 2804050 and enforce 2-step Test Events verification`() = runTest {
        val secretToken = "EAAG_REAL_SECRET_TOKEN_NEVER_LEAK_987654321"
        val validUa = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
        val validExtHash = crypto.sha256Hex("ps_ws_1_u_1")

        // 1. Reproduce old invalid payload (missing client_user_agent, empty user_data, placeholder .invalid URL)
        val brokenPayload = MetaCapiPayload(
            pixelId = "123456789012345",
            eventName = "Subscribe",
            eventTimeSeconds = System.currentTimeMillis() / 1000L,
            eventId = "ps_test_broken",
            actionSource = "website",
            eventSourceUrl = "https://pagesathi.invalid/setup-required",
            clientUserAgent = "",
            externalIdHashed = "",
            testMode = true,
            testEventCode = ""
        )
        val client = MetaCapiClient(mockHttpClient(200, """{"events_received":1}"""))
        val brokenResult = client.sendEvent(brokenPayload, secretToken)
        assertFalse(brokenResult.accepted)
        assertEquals("PREFLIGHT_VALIDATION", brokenResult.errorCode)
        assertTrue(brokenResult.fieldValidations.any { it.field == "event_source_url" && !it.valid })
        assertTrue(brokenResult.fieldValidations.any { it.field == "user_data.client_user_agent" && !it.valid })
        assertTrue(brokenResult.fieldValidations.any { it.field == "user_data (matching parameters)" && !it.valid })
        assertTrue(brokenResult.fieldValidations.any { it.field == "test_event_code" && !it.valid })

        // 2. Verify Meta HTTP 400 Invalid parameter (code 100, subcode 2804050) parses exact code/subcode/user_msg safely & redacts token
        val errorMetaJson = """
            {
              "error": {
                "message": "Invalid parameter",
                "type": "OAuthException",
                "code": 100,
                "error_subcode": 2804050,
                "error_user_title": "Insufficient Customer Information Parameters",
                "error_user_msg": "Token $secretToken check: You haven't added sufficient customer information parameter data for this event.",
                "fbtrace_id": "A1B2C3Trace"
              }
            }
        """.trimIndent()
        val errorClient = MetaCapiClient(mockHttpClient(400, errorMetaJson))
        val validPayload = MetaCapiPayload(
            pixelId = "123456789012345",
            eventName = "Subscribe",
            eventTimeSeconds = System.currentTimeMillis() / 1000L,
            eventId = "ps_test_fixed_1",
            actionSource = "website",
            eventSourceUrl = "https://join.pagesathi.in/demo",
            clientUserAgent = validUa,
            externalIdHashed = validExtHash,
            testMode = true,
            testEventCode = "TEST48291"
        )
        val errRes = errorClient.sendEvent(validPayload, secretToken)
        assertFalse(errRes.accepted)
        assertEquals(400, errRes.httpStatus)
        assertEquals("100", errRes.errorCode)
        assertEquals("2804050", errRes.errorSubcode)
        assertEquals("Insufficient Customer Information Parameters", errRes.errorUserTitle)
        assertEquals("A1B2C3Trace", errRes.fbtraceId)
        // Token must NEVER appear in error message or sanitized payload!
        assertFalse(errRes.errorUserMessage.contains(secretToken))
        assertFalse(errRes.sanitizedPayloadJson.contains(secretToken))

        // 3. Verify corrected payload JSON matches official Meta CAPI spec & private IP is rejected in preflight
        val privateIpPayload = validPayload.copy(clientIpAddress = "192.168.1.50")
        val privateIpRes = client.sendEvent(privateIpPayload, secretToken)
        assertFalse(privateIpRes.accepted)
        assertEquals("PREFLIGHT_VALIDATION", privateIpRes.errorCode)

        val json = errorClient.buildRequestJson(validPayload)
        assertEquals("TEST48291", json.getString("test_event_code"))
        val ev = json.getJSONArray("data").getJSONObject(0)
        assertEquals("Subscribe", ev.getString("event_name"))
        assertEquals("website", ev.getString("action_source"))
        assertEquals("https://join.pagesathi.in/demo", ev.getString("event_source_url"))
        val ud = ev.getJSONObject("user_data")
        assertEquals(validUa, ud.getString("client_user_agent"))
        assertEquals(validExtHash, ud.getJSONArray("external_id").getString(0))
        assertFalse(ud.has("ph"))
        assertFalse(ud.has("em"))

        // 4. Verify 2-step Test Events verification gate + Authorization Bearer header + settings preservation
        var capturedUrl = ""
        var capturedAuth = ""
        val okClient = MetaCapiClient(
            OkHttpClient.Builder().addInterceptor { chain ->
                capturedUrl = chain.request().url.toString()
                capturedAuth = chain.request().header("Authorization").orEmpty()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"events_received":1,"fbtrace_id":"TraceOk99"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()
        )
        val authBilling = AuthAndBillingService(db, crypto, RateLimiter())
        val pagesSvc = PagesAndTrackingService(db, crypto, storage, authBilling, TelegramApiClient(), okClient)
        val adminRes = authBilling.setupFirstAdmin("admin@pagesathi.in", "StrongPass123!", "Admin")
        assertTrue(adminRes.ok)
        val admin = adminRes.user!!
        val ws = adminRes.workspace!!

        // Premature confirmation BEFORE sending a test event must fail!
        assertTrue(pagesSvc.confirmMetaTestEventVerified(admin, ws.id).isFailure)

        val testRes = pagesSvc.testWorkspaceMetaConnection(
            actorUser = admin,
            workspaceId = ws.id,
            pixelId = "123456789012345",
            capiTokenPlain = secretToken,
            eventName = "Subscribe",
            testCode = "TEST48291",
            testMode = true,
            hostingBaseUrl = "https://join.pagesathi.in",
            clientUserAgent = validUa,
            autoClickOff = false,
            consentRequired = false,
            retentionDays = 45
        )
        assertTrue(testRes.accepted)
        assertEquals(1, testRes.eventsReceived)
        assertEquals("https://graph.facebook.com/v22.0/123456789012345/events", capturedUrl)
        assertEquals("Bearer $secretToken", capturedAuth)
        assertFalse(capturedUrl.contains(secretToken))

        // Must NOT be marked VERIFIED yet — awaits confirmation in Meta Test Events!
        val wsAfterTest = db.workspaceDao().findById(ws.id)!!
        assertEquals("TEST_SENT_AWAITING_CONFIRMATION", wsAfterTest.metaConnectionStatus)
        assertNull(wsAfterTest.metaVerifiedAt)
        assertFalse(wsAfterTest.defaultMetaAutoClickOff)
        assertFalse(wsAfterTest.attributionConsentRequired)
        assertEquals(45, wsAfterTest.attributionRetentionDays)

        // Step 2: Confirm event seen in Meta Test Events -> now VERIFIED
        val confirmRes = pagesSvc.confirmMetaTestEventVerified(admin, ws.id)
        assertTrue(confirmRes.isSuccess)
        val wsVerified = db.workspaceDao().findById(ws.id)!!
        assertEquals("VERIFIED", wsVerified.metaConnectionStatus)
        assertNotNull(wsVerified.metaVerifiedAt)
    }

    @Test
    fun `verify manual UPI idempotency, Starter 1-slot swap, attribution rules, and HTML file manager`() = runTest {
        val authBilling = AuthAndBillingService(db, crypto, RateLimiter())
        val okMeta = MetaCapiClient(mockHttpClient(200, """{"events_received":1,"fbtrace_id":"T1"}"""))
        val okTg = TelegramApiClient(mockHttpClient(200, """{"ok":true,"result":{"invite_link":"https://t.me/+UniqueSessionLink123"}}"""))
        val pagesSvc = PagesAndTrackingService(db, crypto, storage, authBilling, okTg, okMeta)
        val attrSvc = AttributionAndAnalyticsService(db, crypto, okTg, okMeta)

        // First-admin setup & lock check
        val adminAuth = authBilling.setupFirstAdmin("owner@pagesathi.in", "AdminPass99!", "Owner")
        assertTrue(adminAuth.ok)
        assertFalse(authBilling.needsFirstAdminSetup())
        val secondAdminAttempt = authBilling.setupFirstAdmin("hacker@evil.in", "AdminPass99!", "Evil")
        assertFalse(secondAdminAttempt.ok)

        val admin = adminAuth.user!!
        // Admin configures UPI VPA
        val currSettings = db.appSettingsDao().get()!!
        authBilling.adminSaveSettings(admin, currSettings.copy(payeeName = "Page Sathi", upiVpa = "pagesathi@upi"))

        // Regular user signs up
        val userAuth = authBilling.signUp("creator@demo.in", "UserPass123!", "Creator")
        assertTrue(userAuth.ok)
        val user = userAuth.user!!
        val ws = userAuth.workspace!!

        // Verify Free plan default: 3 pages, 0 Smart Tracking slots
        val freeEff = authBilling.getEffectiveEntitlement(ws.id)
        assertEquals(3, freeEff.maxPages)
        assertEquals(0, freeEff.maxSmartTrackingSlots)

        // Submit manual UPI payment for Starter (₹799, 3 pages, 1 Smart Tracking slot)
        val starter = db.planDao().findByCode("STARTER")!!
        assertEquals(799, starter.priceInr)
        assertEquals(3, starter.maxPages)
        assertEquals(1, starter.maxSmartTrackingSlots)

        val payRes = authBilling.submitManualUpiPayment(user, ws.id, starter.id, "PS-TEST-01", "UTR409182736455", null)
        assertTrue(payRes.isSuccess)
        val pay = payRes.getOrThrow()
        assertEquals(PaymentStatus.PENDING, pay.status)
        // Submitting payment MUST NOT activate plan!
        assertEquals(0, authBilling.getEffectiveEntitlement(ws.id).maxSmartTrackingSlots)

        // Duplicate UTR blocked
        val dupPay = authBilling.submitManualUpiPayment(user, ws.id, starter.id, "PS-TEST-02", "UTR409182736455", null)
        assertTrue(dupPay.isFailure)

        // Non-admin approval blocked by server-side RBAC
        val nonAdminApprove = runCatching { authBilling.adminApprovePayment(user, pay.id) }
        assertTrue(nonAdminApprove.isFailure)

        // Admin approves payment -> activates Starter exactly once
        val approved = authBilling.adminApprovePayment(admin, pay.id)
        assertTrue(approved.isSuccess)
        assertEquals(1, authBilling.getEffectiveEntitlement(ws.id).maxSmartTrackingSlots)

        // Second approval on same payment blocked (idempotent!)
        val secondApprove = runCatching { authBilling.adminApprovePayment(admin, pay.id) }
        assertTrue(secondApprove.isFailure)

        // Configure ready Telegram connection + workspace Meta setup
        val conn = pagesSvc.saveTelegramConnection(
            user, ws.id, null, "Trading Channel", "123456:ABC_TEST_TOKEN_SECRET", "-1001234567890",
            "https://join.pagesathi.in", dedupEnabled = true, dedupWindowMinutes = 60, autoApprove = false
        ).getOrThrow()
        db.telegramConnectionDao().update(
            conn.copy(permissionStatus = PermissionStatuses.VERIFIED, webhookStatus = WebhookStatuses.CONFIGURED)
        )
        pagesSvc.saveWorkspaceMetaSettings(
            user, ws.id, "123456789012345", "EAAG_VALID_CAPI_TOKEN_1234567890",
            "Subscribe", "TEST999", testMode = true, autoClickOff = true, consentRequired = true,
            retentionDays = 30, hostingBaseUrl = "https://join.pagesathi.in"
        )

        // Page 1 with Smart Tracking auto-generates Smart Tracking URL
        val page1 = pagesSvc.createPage(
            user, ws.id,
            PageCreationRequest(
                name = "Nifty Signals",
                mode = PageModes.VISUAL,
                templateId = "trading_forex",
                trackingMethod = TrackingMethods.SMART_TRACKING,
                telegramConnectionId = conn.id
            )
        ).getOrThrow()
        assertNotNull(page1.smartTrackingToken)
        assertTrue(page1.smartTrackingUrl!!.startsWith("https://join.pagesathi.in/t/"))

        // Page 2 trying to also take Smart Tracking must be blocked by Starter 1-slot limit!
        val page2Blocked = pagesSvc.createPage(
            user, ws.id,
            PageCreationRequest(
                name = "BankNifty Signals",
                mode = PageModes.HTML,
                trackingMethod = TrackingMethods.SMART_TRACKING,
                telegramConnectionId = conn.id
            )
        )
        assertTrue(page2Blocked.isFailure)

        // Create Page 2 with No tracking, then atomically move the 1 slot from Page 1 -> Page 2!
        val page2 = pagesSvc.createPage(
            user, ws.id,
            PageCreationRequest(name = "BankNifty HTML", mode = PageModes.HTML, trackingMethod = TrackingMethods.NONE)
        ).getOrThrow()
        val moved = pagesSvc.moveSmartTrackingSlot(user, ws.id, page1.id, page2.id, conn.id).getOrThrow()
        assertEquals(TrackingMethods.SMART_TRACKING, moved.trackingMethod)
        assertEquals(1, db.pageDao().countSmartTrackingPages(ws.id))

        // Attribution check: Click & Return without Telegram request MUST NOT create a join request or Meta event!
        val clickSession = attrSvc.handleSmartLinkClick(moved.smartTrackingToken!!, "visitor-1").getOrThrow()
        attrSvc.recordReturnWithoutJoinRequest(clickSession.sessionToken)
        val snapBeforeWebhook = attrSvc.computeAnalytics(
            db.trackingSessionDao().listSince(ws.id, 0L),
            emptyList(), emptyList(), emptyList(), AnalyticsFilter()
        )
        assertEquals(1, snapBeforeWebhook.uniqueVisitors)
        assertEquals(1, snapBeforeWebhook.joinButtonClicks)
        assertEquals(1, snapBeforeWebhook.telegramRedirects)
        assertEquals(0, snapBeforeWebhook.joinRequestsReceived)

        // Invalid webhook secret rejected & logged without counting as conversion
        val badSecret = attrSvc.processTelegramJoinRequestUpdate(
            conn.id, "WRONG_SECRET", 5001L, conn.chatId, clickSession.inviteLinkUrl!!, 777001L
        )
        assertEquals(UpdateProcessingStatuses.INVALID_SECRET, badSecret.status)
        assertFalse(badSecret.joinRequestCreated)

        // Valid matching Telegram join_request creates 1 JoinRequest + 1 Meta CAPI event!
        val goodUpdate = attrSvc.processTelegramJoinRequestUpdate(
            conn.id, conn.webhookSecret, 5002L, conn.chatId, clickSession.inviteLinkUrl, 777001L
        )
        assertEquals(UpdateProcessingStatuses.MATCHED, goodUpdate.status)
        assertTrue(goodUpdate.joinRequestCreated)
        assertNotNull(goodUpdate.metaEventId)

        // Idempotent retry of same update_id ignored!
        val retryUpdate = attrSvc.processTelegramJoinRequestUpdate(
            conn.id, conn.webhookSecret, 5002L, conn.chatId, clickSession.inviteLinkUrl, 777001L
        )
        assertEquals(UpdateProcessingStatuses.DUPLICATE, retryUpdate.status)
        assertFalse(retryUpdate.joinRequestCreated)

        // HTML File Manager checks: missing asset detection + path traversal blocked + ZIP roundtrip
        storage.writeFile(
            ws.id, page2.id, "index.html",
            """<html><head><link rel="stylesheet" href="missing.css"></head><body><img src="hero.png"></body></html>""".toByteArray()
        )
        val missing = storage.detectMissingReferencedAssets(ws.id, page2.id, storage.readFileText(ws.id, page2.id, "index.html")!!)
        assertTrue("missing.css" in missing)
        assertTrue("hero.png" in missing)
        val traversalBlocked = storage.writeFile(ws.id, page2.id, "../../evil.html", "x".toByteArray())
        assertTrue(traversalBlocked.isFailure)
        val zipBytes = storage.exportZipBytes(ws.id, page2.id)
        assertTrue(zipBytes.isNotEmpty())
    }

    @Test
    fun `verify Meta CAPI chat action_source omits website URL and UA cleanly while validating matching params`() = runTest {
        val secretToken = "EAAG_CHAT_SOURCE_SECRET_TOKEN_112233"
        val validExtHash = crypto.sha256Hex("ps_ws_chat_user_42")
        val client = MetaCapiClient(mockHttpClient(200, """{"events_received":1,"fbtrace_id":"ChatTrace01"}"""))

        // 1. Server-side Telegram chat event WITHOUT event_source_url or client_user_agent must pass preflight
        val chatPayload = MetaCapiPayload(
            pixelId = "123456789012345",
            eventName = "Subscribe",
            eventTimeSeconds = System.currentTimeMillis() / 1000L,
            eventId = "ps_chat_ev_1",
            actionSource = "chat",
            eventSourceUrl = "",
            clientUserAgent = "",
            externalIdHashed = validExtHash,
            testMode = true,
            testEventCode = "TEST77889"
        )
        val chatJson = client.buildRequestJson(chatPayload)
        val chatEv = chatJson.getJSONArray("data").getJSONObject(0)
        assertEquals("chat", chatEv.getString("action_source"))
        assertFalse(chatEv.has("event_source_url"))
        val chatUd = chatEv.getJSONObject("user_data")
        assertFalse(chatUd.has("client_user_agent"))
        assertEquals(validExtHash, chatUd.getJSONArray("external_id").getString(0))

        val chatRes = client.sendEvent(chatPayload, secretToken)
        assertTrue(chatRes.accepted)
        assertEquals(1, chatRes.eventsReceived)

        // 2. Missing matching params even for chat action_source must still fail preflight cleanly
        val emptyUserDataChat = chatPayload.copy(externalIdHashed = "")
        val emptyUdRes = client.sendEvent(emptyUserDataChat, secretToken)
        assertFalse(emptyUdRes.accepted)
        assertEquals("PREFLIGHT_VALIDATION", emptyUdRes.errorCode)
        assertTrue(emptyUdRes.fieldValidations.any { it.field == "user_data (matching parameters)" && !it.valid })
    }

    @Test
    fun `verify admin plan editing, complimentary grant with custom limits, revocation, and audit logs`() = runTest {
        val authBilling = AuthAndBillingService(db, crypto, RateLimiter())
        val admin = authBilling.setupFirstAdmin("admin@pagesathi.in", "StrongAdminPass1!", "Owner").user!!
        val creatorAuth = authBilling.signUp("creator2@pagesathi.in", "StrongUserPass1!", "Creator Two")
        val creator = creatorAuth.user!!
        val ws = creatorAuth.workspace!!

        // Non-admin cannot edit plans or grant access
        val starter = db.planDao().findByCode("STARTER")!!
        assertTrue(runCatching { authBilling.adminSavePlan(creator, starter.copy(priceInr = 1)) }.isFailure)
        assertTrue(
            runCatching {
                authBilling.adminGrantPlanAccess(creator, ws.id, starter.id, 30, 10, 5, "unauthorized")
            }.isFailure
        )

        // Admin edits Starter plan price & feature flags
        val updatedPlan = authBilling.adminSavePlan(
            admin,
            starter.copy(priceInr = 899, csvExportEnabled = true, customDomainEnabled = true)
        ).getOrThrow()
        assertEquals(899, db.planDao().findById(updatedPlan.id)!!.priceInr)
        assertTrue(db.planDao().findById(updatedPlan.id)!!.customDomainEnabled)

        // Admin grants complimentary access with custom overrides
        val grant = authBilling.adminGrantPlanAccess(
            adminUser = admin,
            workspaceId = ws.id,
            planId = updatedPlan.id,
            durationDays = 14,
            customMaxPages = 12,
            customMaxSlots = 4,
            reason = "Agency partner pilot"
        ).getOrThrow()
        assertNotNull(grant.expiresAt)
        val effAfterGrant = authBilling.getEffectiveEntitlement(ws.id)
        assertEquals(12, effAfterGrant.maxPages)
        assertEquals(4, effAfterGrant.maxSmartTrackingSlots)

        // Admin revokes access with mandatory audit reason -> falls back to Free defaults
        assertTrue(authBilling.adminRevokeAccess(admin, ws.id, "Pilot ended").isSuccess)
        val effAfterRevoke = authBilling.getEffectiveEntitlement(ws.id)
        assertEquals(0, effAfterRevoke.maxSmartTrackingSlots)

        // Verify audit logs recorded plan save, grant, and revoke
        val logs = db.auditLogDao().observeRecent().first()
        assertTrue(logs.any { it.action == "ADMIN_PLAN_SAVED" && it.summary.contains("₹899") })
        assertTrue(logs.any { it.action == "ADMIN_GRANT_PLAN" && it.summary.contains("Agency partner pilot") })
        assertTrue(logs.any { it.action == "ADMIN_REVOKE_PLAN" && it.summary.contains("Pilot ended") })
    }
}

