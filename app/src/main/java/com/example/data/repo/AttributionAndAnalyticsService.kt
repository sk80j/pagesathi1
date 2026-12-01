package com.example.data.repo

import com.example.data.db.JoinRequestEntity
import com.example.data.db.JoinRequestStatuses
import com.example.data.db.MetaEventEntity
import com.example.data.db.MetaEventStatuses
import com.example.data.db.NotificationEntity
import com.example.data.db.PageSathiDatabase
import com.example.data.db.TelegramUpdateEntity
import com.example.data.db.TrackingMethods
import com.example.data.db.TrackingSessionEntity
import com.example.data.db.UpdateProcessingStatuses
import com.example.data.db.UserEntity
import com.example.data.remote.MetaCapiClient
import com.example.data.remote.MetaCapiPayload
import com.example.data.remote.TelegramApiClient
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AnalyticsFilter(
    val daysBack: Int = 30,
    val pageId: Long? = null,
    val telegramConnectionId: Long? = null,
    val campaign: String = "",
    val utmSource: String = ""
)

data class DailyAnalyticsPoint(
    val dayLabel: String,
    val visitors: Int,
    val clicks: Int,
    val joinRequests: Int,
    val metaAccepted: Int
)

data class AnalyticsSnapshot(
    val uniqueVisitors: Int,
    val joinButtonClicks: Int,
    val telegramRedirects: Int,
    val joinRequestsReceived: Int,
    val pendingRequests: Int,
    val approvedRequests: Int,
    val declinedRequests: Int,
    val confirmedMembers: Int,
    val metaQueued: Int,
    val metaSent: Int,
    val metaAccepted: Int,
    val metaFailed: Int,
    val clickToRequestRatePct: Double?,
    val requestToApprovalRatePct: Double?,
    val duplicateUpdates: Int,
    val expiredUpdates: Int,
    val invalidUpdates: Int,
    val unmatchedUpdates: Int,
    val dailySeries: List<DailyAnalyticsPoint>
)

data class WebhookProcessOutcome(
    val status: String,
    val diagnostic: String,
    val joinRequestCreated: Boolean = false,
    val metaEventId: Long? = null
)

/**
 * Core Telegram Smart Tracking click-to-request attribution engine,
 * idempotent webhook processor, Meta CAPI delivery & retry pipeline,
 * and strictly separated analytics / CSV exporter.
 */
class AttributionAndAnalyticsService(
    private val db: PageSathiDatabase,
    private val crypto: CryptoManager,
    private val telegramApi: TelegramApiClient,
    private val metaApi: MetaCapiClient
) {
    fun observeTrackingSessions(workspaceId: Long): Flow<List<TrackingSessionEntity>> =
        db.trackingSessionDao().observeForWorkspace(workspaceId)

    fun observeJoinRequests(workspaceId: Long): Flow<List<JoinRequestEntity>> =
        db.joinRequestDao().observeForWorkspace(workspaceId)

    fun observeAllJoinRequests(): Flow<List<JoinRequestEntity>> = db.joinRequestDao().observeAll()

    fun observeTelegramUpdates(workspaceId: Long): Flow<List<TelegramUpdateEntity>> =
        db.telegramUpdateDao().observeForWorkspace(workspaceId)

    fun observeAllTelegramUpdates(): Flow<List<TelegramUpdateEntity>> = db.telegramUpdateDao().observeAll()

    fun observeMetaEvents(workspaceId: Long): Flow<List<MetaEventEntity>> =
        db.metaEventDao().observeForWorkspace(workspaceId)

    fun observeAllMetaEvents(): Flow<List<MetaEventEntity>> = db.metaEventDao().observeAll()

    /**
     * Records a page visit only. Never creates a conversion or join request.
     */
    suspend fun recordPageVisit(
        pageId: Long,
        visitorKey: String,
        utmSource: String = "",
        utmMedium: String = "",
        utmCampaign: String = "",
        fbclid: String = "",
        fbc: String = "",
        fbp: String = "",
        consentGranted: Boolean = false
    ): Result<TrackingSessionEntity> {
        val page = db.pageDao().findById(pageId)
            ?: return Result.failure(IllegalArgumentException("Page not found."))
        val session = TrackingSessionEntity(
            pageId = page.id,
            workspaceId = page.workspaceId,
            telegramConnectionId = page.telegramConnectionId,
            sessionToken = "sess_${crypto.generateSecureToken(20)}",
            visitorHash = crypto.sha256Hex(visitorKey).take(16),
            utmSource = utmSource.trim(),
            utmMedium = utmMedium.trim(),
            utmCampaign = utmCampaign.trim(),
            fbclid = if (consentGranted) fbclid.trim() else "",
            fbc = if (consentGranted) fbc.trim() else "",
            fbp = if (consentGranted) fbp.trim() else "",
            consentGranted = consentGranted,
            eventId = "evt_${crypto.generateSecureToken(16)}"
        )
        val id = db.trackingSessionDao().insert(session)
        return Result.success(session.copy(id = id))
    }

    /**
     * Step 1-3 of Click-to-Request Attribution:
     * Generates an unguessable tracking session and requests a REAL unique join-request-only
     * Telegram invite link. Does NOT record a conversion!
     */
    suspend fun handleSmartLinkClick(
        smartTrackingToken: String,
        visitorKey: String,
        utmSource: String = "",
        utmCampaign: String = "",
        fbclid: String = "",
        fbc: String = "",
        fbp: String = "",
        consentGranted: Boolean = false,
        inviteLinkTtlSeconds: Long = 1800L
    ): Result<TrackingSessionEntity> {
        val page = db.pageDao().findBySmartTrackingToken(smartTrackingToken)
            ?: return Result.failure(IllegalArgumentException("Smart Tracking link is invalid or unbound."))
        if (page.trackingMethod != TrackingMethods.SMART_TRACKING) {
            return Result.failure(IllegalStateException("Smart Tracking is disabled on this page."))
        }
        val connId = page.telegramConnectionId
            ?: return Result.failure(IllegalStateException("Setup required: No Telegram connection bound to this page."))
        val conn = db.telegramConnectionDao().findById(connId)?.takeIf { it.workspaceId == page.workspaceId && !it.disconnected }
            ?: return Result.failure(IllegalStateException("Setup required: Telegram connection is missing or disconnected."))

        val nowMs = System.currentTimeMillis()
        val sessionToken = "sess_${crypto.generateSecureToken(20)}"
        val eventId = "evt_${crypto.generateSecureToken(16)}"
        val expireEpochSec = (nowMs / 1000L) + inviteLinkTtlSeconds

        val botToken = crypto.decryptSecret(conn.botTokenEnc)
        val inviteResult = telegramApi.createJoinRequestInviteLink(
            botToken = botToken,
            chatId = conn.chatId,
            sessionLabel = "ps_${sessionToken.takeLast(10)}",
            expireEpochSeconds = expireEpochSec
        )

        val session = TrackingSessionEntity(
            pageId = page.id,
            workspaceId = page.workspaceId,
            telegramConnectionId = conn.id,
            sessionToken = sessionToken,
            visitorHash = crypto.sha256Hex(visitorKey).take(16),
            utmSource = utmSource.trim(),
            utmCampaign = utmCampaign.trim(),
            fbclid = if (consentGranted) fbclid.trim() else "",
            fbc = if (consentGranted) fbc.trim() else "",
            fbp = if (consentGranted) fbp.trim() else "",
            consentGranted = consentGranted,
            eventId = eventId,
            inviteLinkUrl = inviteResult.inviteLink,
            inviteLinkExpiresAt = if (inviteResult.ok) expireEpochSec * 1000L else null,
            clickedAt = nowMs,
            redirectedAt = if (inviteResult.ok) nowMs else null
        )
        val id = db.trackingSessionDao().insert(session)
        return if (inviteResult.ok && !inviteResult.inviteLink.isNullOrBlank()) {
            Result.success(session.copy(id = id))
        } else {
            // Click was recorded, but NO redirect or fake invite link is fabricated!
            Result.failure(
                IllegalStateException(
                    "Telegram invite link creation failed: ${inviteResult.errorMessage}"
                )
            )
        }
    }

    /**
     * Explicitly marks that a visitor returned to the landing page without sending a Telegram join request.
     * NEVER creates a join request or fires a Meta Subscribe event.
     */
    suspend fun recordReturnWithoutJoinRequest(sessionToken: String) {
        val session = db.trackingSessionDao().findBySessionToken(sessionToken) ?: return
        db.trackingSessionDao().update(session.copy(returnedWithoutRequest = true))
    }

    /**
     * Step 4-13 of Click-to-Request Attribution:
     * Processes a Telegram `chat_join_request` webhook update idempotently.
     * Strictly validates webhook secret, update_id idempotency, connection/channel ownership,
     * invite_link match, link expiry, and repeat-request deduplication window.
     * ONLY a valid matching join request creates a JoinRequestEntity and dispatches Meta CAPI.
     */
    suspend fun processTelegramJoinRequestUpdate(
        telegramConnectionId: Long,
        providedWebhookSecret: String,
        updateId: Long,
        chatId: String,
        inviteLinkUrl: String,
        telegramUserId: Long,
        nowMs: Long = System.currentTimeMillis()
    ): WebhookProcessOutcome {
        val conn = db.telegramConnectionDao().findById(telegramConnectionId)
            ?: return WebhookProcessOutcome(UpdateProcessingStatuses.UNMATCHED, "Unknown Telegram connection ID.")

        // 1. Validate webhook secret
        if (providedWebhookSecret != conn.webhookSecret) {
            db.telegramUpdateDao().insert(
                TelegramUpdateEntity(
                    updateId = updateId,
                    telegramConnectionId = conn.id,
                    workspaceId = conn.workspaceId,
                    updateType = "chat_join_request",
                    rawSummarySafe = "chat=$chatId (secret mismatch)",
                    processingStatus = UpdateProcessingStatuses.INVALID_SECRET,
                    diagnosticReason = "X-Telegram-Bot-Api-Secret-Token header did not match.",
                    receivedAt = nowMs
                )
            )
            return WebhookProcessOutcome(UpdateProcessingStatuses.INVALID_SECRET, "Invalid webhook secret token.")
        }

        // 2. Idempotent webhook retry check (same connectionId + updateId)
        val existingUpdate = db.telegramUpdateDao().findExisting(conn.id, updateId)
        if (existingUpdate != null) {
            return WebhookProcessOutcome(
                UpdateProcessingStatuses.DUPLICATE,
                "Idempotent retry ignored: update_id $updateId already processed (${existingUpdate.processingStatus})."
            )
        }

        // 3. Validate channel match
        if (chatId.trim() != conn.chatId.trim()) {
            db.telegramUpdateDao().insert(
                TelegramUpdateEntity(
                    updateId = updateId,
                    telegramConnectionId = conn.id,
                    workspaceId = conn.workspaceId,
                    updateType = "chat_join_request",
                    rawSummarySafe = "chat=$chatId != expected ${conn.chatId}",
                    processingStatus = UpdateProcessingStatuses.UNMATCHED,
                    diagnosticReason = "Update came from a different Telegram chat ID.",
                    receivedAt = nowMs
                )
            )
            return WebhookProcessOutcome(UpdateProcessingStatuses.UNMATCHED, "Channel ID mismatch.")
        }

        // 4. Match invite_link to tracking session
        val session = db.trackingSessionDao().findByInviteLink(inviteLinkUrl.trim())
        if (session == null || session.workspaceId != conn.workspaceId || session.telegramConnectionId != conn.id) {
            db.telegramUpdateDao().insert(
                TelegramUpdateEntity(
                    updateId = updateId,
                    telegramConnectionId = conn.id,
                    workspaceId = conn.workspaceId,
                    updateType = "chat_join_request",
                    rawSummarySafe = "unmatched invite_link",
                    processingStatus = UpdateProcessingStatuses.UNMATCHED,
                    diagnosticReason = "Invite link did not match any active Page Sathi tracking session for this workspace/connection.",
                    receivedAt = nowMs
                )
            )
            return WebhookProcessOutcome(UpdateProcessingStatuses.UNMATCHED, "Unmatched invite link; not counted as conversion.")
        }

        // 5. Check link expiry
        if (session.inviteLinkExpiresAt != null && nowMs > session.inviteLinkExpiresAt) {
            db.telegramUpdateDao().insert(
                TelegramUpdateEntity(
                    updateId = updateId,
                    telegramConnectionId = conn.id,
                    workspaceId = conn.workspaceId,
                    updateType = "chat_join_request",
                    rawSummarySafe = "session=${session.sessionToken.takeLast(8)} expired",
                    processingStatus = UpdateProcessingStatuses.EXPIRED,
                    diagnosticReason = "Tracking invite link expired before join request arrived.",
                    receivedAt = nowMs
                )
            )
            return WebhookProcessOutcome(UpdateProcessingStatuses.EXPIRED, "Expired invite link; not counted as conversion.")
        }

        // 6. Deduplication window check for repeat requests by same Telegram user on same page
        val userHash = crypto.sha256Hex("tg_u_${conn.workspaceId}_$telegramUserId").take(24)
        if (conn.dedupEnabled) {
            val windowStart = nowMs - conn.dedupWindowMinutes * 60_000L
            val recent = db.joinRequestDao().findRecentMatching(conn.workspaceId, session.pageId, userHash, windowStart)
            if (recent != null) {
                db.telegramUpdateDao().insert(
                    TelegramUpdateEntity(
                        updateId = updateId,
                        telegramConnectionId = conn.id,
                        workspaceId = conn.workspaceId,
                        updateType = "chat_join_request",
                        rawSummarySafe = "session=${session.sessionToken.takeLast(8)} duplicate within ${conn.dedupWindowMinutes}m",
                        processingStatus = UpdateProcessingStatuses.DUPLICATE,
                        diagnosticReason = "Repeat join request deduplicated within ${conn.dedupWindowMinutes} min window.",
                        receivedAt = nowMs
                    )
                )
                return WebhookProcessOutcome(UpdateProcessingStatuses.DUPLICATE, "Duplicate repeat request ignored per dedup window.")
            }
        }

        // 7. Verified match! Record update + JoinRequest(RECEIVED)
        db.telegramUpdateDao().insert(
            TelegramUpdateEntity(
                updateId = updateId,
                telegramConnectionId = conn.id,
                workspaceId = conn.workspaceId,
                updateType = "chat_join_request",
                rawSummarySafe = "matched session=${session.sessionToken.takeLast(8)} page=${session.pageId}",
                processingStatus = UpdateProcessingStatuses.MATCHED,
                diagnosticReason = "Verified Telegram chat_join_request matched.",
                receivedAt = nowMs
            )
        )
        db.telegramConnectionDao().update(conn.copy(lastUpdateAt = nowMs))

        val joinReqId = db.joinRequestDao().insert(
            JoinRequestEntity(
                workspaceId = conn.workspaceId,
                pageId = session.pageId,
                telegramConnectionId = conn.id,
                trackingSessionId = session.id,
                telegramUserIdHash = userHash,
                requestStatus = JoinRequestStatuses.RECEIVED,
                isDuplicate = false,
                receivedAt = nowMs
            )
        )

        // 8. Optional auto-approve (OFF by default, strictly separate from conversion tracking!)
        if (conn.autoApprove) {
            val botToken = crypto.decryptSecret(conn.botTokenEnc)
            val approved = telegramApi.approveChatJoinRequest(botToken, conn.chatId, telegramUserId)
            if (approved) {
                db.joinRequestDao().findById(joinReqId)?.let { req ->
                    db.joinRequestDao().update(
                        req.copy(requestStatus = JoinRequestStatuses.APPROVED, approvedAt = System.currentTimeMillis())
                    )
                }
            }
        }

        // 9. Queue & send Meta Conversions API event ONLY now that Telegram join request is verified!
        val metaEventId = enqueueAndDispatchMetaEvent(session, joinReqId, nowMs)
        return WebhookProcessOutcome(
            status = UpdateProcessingStatuses.MATCHED,
            diagnostic = "Verified Telegram join request recorded; Meta CAPI delivery attempted.",
            joinRequestCreated = true,
            metaEventId = metaEventId
        )
    }

    /**
     * Separate status transition when Telegram confirms approval or membership (`chat_member` update).
     */
    suspend fun recordJoinRequestStatusChange(
        joinRequestId: Long,
        newStatus: String
    ) {
        val req = db.joinRequestDao().findById(joinRequestId) ?: return
        val now = System.currentTimeMillis()
        val updated = when (newStatus) {
            JoinRequestStatuses.APPROVED -> req.copy(requestStatus = JoinRequestStatuses.APPROVED, approvedAt = now)
            JoinRequestStatuses.DECLINED -> req.copy(requestStatus = JoinRequestStatuses.DECLINED)
            JoinRequestStatuses.CONFIRMED_MEMBER -> req.copy(requestStatus = JoinRequestStatuses.CONFIRMED_MEMBER, confirmedMemberAt = now)
            else -> req
        }
        db.joinRequestDao().update(updated)
    }

    private suspend fun enqueueAndDispatchMetaEvent(
        session: TrackingSessionEntity,
        joinRequestId: Long,
        nowMs: Long
    ): Long? {
        val page = db.pageDao().findById(session.pageId) ?: return null
        val ws = db.workspaceDao().findById(session.workspaceId) ?: return null

        val pixelId = if (page.metaOverrideEnabled && page.metaPixelId.isNotBlank()) page.metaPixelId else ws.defaultMetaPixelId
        val tokenEnc = if (page.metaOverrideEnabled && page.metaCapiTokenEnc.isNotBlank()) page.metaCapiTokenEnc else ws.defaultMetaCapiTokenEnc
        val eventName = if (page.metaOverrideEnabled && page.metaEventName.isNotBlank()) page.metaEventName else ws.defaultMetaEventName
        val testMode = if (page.metaOverrideEnabled) page.metaTestMode else ws.defaultMetaTestMode
        val testCode = if (page.metaOverrideEnabled) page.metaTestCode else ws.defaultMetaTestCode

        if (pixelId.isBlank()) return null

        val settings = db.appSettingsDao().get()
        val baseUrl = ws.hostingBaseUrl.ifBlank { settings?.publicHostingBaseUrl.orEmpty() }
        val sourceUrl = if (baseUrl.startsWith("https://")) "${baseUrl.trimEnd('/')}/p/${page.slug}" else ""

        // Shared event_id from TrackingSession guarantees Browser Pixel + Server CAPI deduplication
        val existingEvent = db.metaEventDao().findByEventId(session.eventId)
        if (existingEvent != null) return existingEvent.id

        val queued = MetaEventEntity(
            workspaceId = session.workspaceId,
            pageId = session.pageId,
            joinRequestId = joinRequestId,
            eventId = session.eventId,
            pixelId = pixelId,
            eventName = eventName.ifBlank { "Subscribe" },
            isTestMode = testMode,
            eventSourceUrl = sourceUrl,
            status = MetaEventStatuses.QUEUED,
            attempts = 0,
            createdAt = nowMs
        )
        val metaRowId = db.metaEventDao().insert(queued)
        if (metaRowId <= 0L) return null

        dispatchMetaRow(queued.copy(id = metaRowId), session, tokenEnc, testCode, ws.ownerUserId)
        return metaRowId
    }

    suspend fun retryMetaEvent(actorUser: UserEntity, metaEventId: Long): Result<MetaEventEntity> {
        val row = db.metaEventDao().findById(metaEventId)
            ?: return Result.failure(IllegalArgumentException("Meta event not found."))
        val ws = db.workspaceDao().findById(row.workspaceId)
            ?: return Result.failure(IllegalArgumentException("Workspace not found."))
        if (ws.ownerUserId != actorUser.id && actorUser.role != "ADMIN") {
            return Result.failure(SecurityException("Unauthorized retry."))
        }
        val page = db.pageDao().findById(row.pageId)
        val req = db.joinRequestDao().findById(row.joinRequestId)
        val session = req?.let { db.trackingSessionDao().listSince(row.workspaceId, 0L).firstOrNull { s -> s.id == req.trackingSessionId } }
        val tokenEnc = if (page != null && page.metaOverrideEnabled && page.metaCapiTokenEnc.isNotBlank()) {
            page.metaCapiTokenEnc
        } else ws.defaultMetaCapiTokenEnc
        val testCode = if (page != null && page.metaOverrideEnabled) page.metaTestCode else ws.defaultMetaTestCode
        val updated = dispatchMetaRow(row, session, tokenEnc, testCode, ws.ownerUserId)
        return Result.success(updated)
    }

    private suspend fun dispatchMetaRow(
        row: MetaEventEntity,
        session: TrackingSessionEntity?,
        tokenEnc: String,
        testCode: String,
        ownerUserId: Long
    ): MetaEventEntity {
        val decryptedToken = crypto.decryptSecret(tokenEnc)
        val ws = db.workspaceDao().findById(row.workspaceId)
        val configuredSource = ws?.defaultMetaActionSource?.ifBlank { "website" } ?: "website"
        val effectiveActionSource = if (configuredSource == "website" && row.eventSourceUrl.isBlank()) {
            "chat"
        } else {
            configuredSource
        }
        val ua = if (effectiveActionSource == "website") {
            System.getProperty("http.agent")?.takeIf { it.length >= 10 }
                ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
        } else {
            ""
        }
        val extHash = crypto.sha256Hex("ps_sess_${session?.sessionToken ?: row.eventId}")
        val payload = MetaCapiPayload(
            pixelId = row.pixelId,
            eventName = row.eventName,
            eventTimeSeconds = row.createdAt / 1000L,
            eventId = row.eventId,
            actionSource = effectiveActionSource,
            eventSourceUrl = if (effectiveActionSource == "website") row.eventSourceUrl else "",
            clientUserAgent = ua,
            externalIdHashed = extHash,
            fbc = session?.fbc.orEmpty(),
            fbp = session?.fbp.orEmpty(),
            utmSource = session?.utmSource.orEmpty(),
            utmCampaign = session?.utmCampaign.orEmpty(),
            consentGranted = session?.consentGranted ?: false,
            testMode = row.isTestMode,
            testEventCode = testCode
        )
        // Mark SENT before network attempt
        val attemptCount = row.attempts + 1
        val now = System.currentTimeMillis()
        db.metaEventDao().update(row.copy(status = MetaEventStatuses.SENT, attempts = attemptCount, lastAttemptAt = now))

        val res = metaApi.sendEvent(payload, decryptedToken)
        val combinedErr = listOf(res.errorUserTitle, res.errorUserMessage, res.errorMessage)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" — ")
        val finalRow = row.copy(
            status = if (res.accepted) MetaEventStatuses.ACCEPTED else MetaEventStatuses.FAILED,
            attempts = attemptCount,
            lastHttpStatus = res.httpStatus,
            lastErrorCode = res.errorCode,
            lastErrorSubcode = res.errorSubcode,
            lastErrorMessage = combinedErr,
            lastAttemptAt = System.currentTimeMillis()
        )
        db.metaEventDao().update(finalRow)

        if (!res.accepted) {
            db.notificationDao().insert(
                NotificationEntity(
                    workspaceId = row.workspaceId,
                    userId = ownerUserId,
                    type = "META_DELIVERY_FAILED",
                    titleHi = "Meta CAPI इवेंट विफल (रिट्राई उपलब्ध)",
                    titleEn = "Meta CAPI Event Failed (Retry Ready)",
                    messageHi = "सत्यापित Telegram रिक्वेस्ट सुरक्षित है। त्रुटि (${res.errorCode}): ${res.errorMessage}",
                    messageEn = "Verified Telegram request is safely retained. Error (${res.errorCode}): ${res.errorMessage}"
                )
            )
        }
        return finalRow
    }

    // ---- Filtered Analytics Computation & CSV Export ----

    fun computeAnalytics(
        sessions: List<TrackingSessionEntity>,
        joinRequests: List<JoinRequestEntity>,
        updates: List<TelegramUpdateEntity>,
        metaEvents: List<MetaEventEntity>,
        filter: AnalyticsFilter
    ): AnalyticsSnapshot {
        val sinceMs = System.currentTimeMillis() - filter.daysBack.coerceAtLeast(1) * 86_400_000L
        val filteredSessions = sessions.filter { s ->
            s.createdAt >= sinceMs &&
                (filter.pageId == null || s.pageId == filter.pageId) &&
                (filter.telegramConnectionId == null || s.telegramConnectionId == filter.telegramConnectionId) &&
                (filter.campaign.isBlank() || s.utmCampaign.contains(filter.campaign.trim(), ignoreCase = true)) &&
                (filter.utmSource.isBlank() || s.utmSource.contains(filter.utmSource.trim(), ignoreCase = true))
        }
        val sessionIds = filteredSessions.map { it.id }.toSet()

        val filteredRequests = joinRequests.filter { r ->
            r.receivedAt >= sinceMs &&
                (filter.pageId == null || r.pageId == filter.pageId) &&
                (filter.telegramConnectionId == null || r.telegramConnectionId == filter.telegramConnectionId) &&
                (filter.campaign.isBlank() && filter.utmSource.isBlank() || r.trackingSessionId in sessionIds)
        }
        val reqIds = filteredRequests.map { it.id }.toSet()

        val filteredUpdates = updates.filter { u ->
            u.receivedAt >= sinceMs &&
                (filter.telegramConnectionId == null || u.telegramConnectionId == filter.telegramConnectionId)
        }

        val filteredMeta = metaEvents.filter { m ->
            m.createdAt >= sinceMs &&
                (filter.pageId == null || m.pageId == filter.pageId) &&
                (filter.campaign.isBlank() && filter.utmSource.isBlank() || m.joinRequestId in reqIds)
        }

        val uniqueVisitors = filteredSessions.map { it.visitorHash }.distinct().size
        val clicks = filteredSessions.count { it.clickedAt != null }
        val redirects = filteredSessions.count { it.redirectedAt != null && !it.inviteLinkUrl.isNullOrBlank() }

        val nonDupReqs = filteredRequests.filter { !it.isDuplicate }
        val reqReceived = nonDupReqs.size
        val pendingReqs = nonDupReqs.count { it.requestStatus == JoinRequestStatuses.RECEIVED }
        val approvedReqs = nonDupReqs.count { it.requestStatus == JoinRequestStatuses.APPROVED || it.approvedAt != null }
        val declinedReqs = nonDupReqs.count { it.requestStatus == JoinRequestStatuses.DECLINED }
        val confirmedMembers = nonDupReqs.count { it.requestStatus == JoinRequestStatuses.CONFIRMED_MEMBER || it.confirmedMemberAt != null }

        val metaQueued = filteredMeta.count { it.status == MetaEventStatuses.QUEUED }
        val metaSent = filteredMeta.count { it.status == MetaEventStatuses.SENT }
        val metaAccepted = filteredMeta.count { it.status == MetaEventStatuses.ACCEPTED }
        val metaFailed = filteredMeta.count { it.status == MetaEventStatuses.FAILED }

        val clickToReq = if (clicks > 0) (reqReceived * 100.0) / clicks else null
        val reqToApproval = if (reqReceived > 0 && (approvedReqs + declinedReqs) > 0) {
            (approvedReqs * 100.0) / reqReceived
        } else null

        val dupUpdates = filteredUpdates.count { it.processingStatus == UpdateProcessingStatuses.DUPLICATE }
        val expUpdates = filteredUpdates.count { it.processingStatus == UpdateProcessingStatuses.EXPIRED }
        val invUpdates = filteredUpdates.count { it.processingStatus == UpdateProcessingStatuses.INVALID_SECRET || it.processingStatus == UpdateProcessingStatuses.ERROR }
        val unmUpdates = filteredUpdates.count { it.processingStatus == UpdateProcessingStatuses.UNMATCHED }

        // Build daily series (last 7 days or filtered range up to 14 buckets)
        val dayFmt = SimpleDateFormat("dd MMM", Locale.ENGLISH)
        val numDays = minOf(filter.daysBack.coerceAtLeast(1), 7)
        val nowMs = System.currentTimeMillis()
        val series = (numDays - 1 downTo 0).map { offset ->
            val dayStart = nowMs - (offset + 1) * 86_400_000L
            val dayEnd = nowMs - offset * 86_400_000L
            val daySess = filteredSessions.filter { it.createdAt in dayStart..dayEnd }
            val dayReqs = nonDupReqs.filter { it.receivedAt in dayStart..dayEnd }
            val dayMeta = filteredMeta.filter { it.createdAt in dayStart..dayEnd && it.status == MetaEventStatuses.ACCEPTED }
            DailyAnalyticsPoint(
                dayLabel = dayFmt.format(Date(dayEnd)),
                visitors = daySess.map { it.visitorHash }.distinct().size,
                clicks = daySess.count { it.clickedAt != null },
                joinRequests = dayReqs.size,
                metaAccepted = dayMeta.size
            )
        }

        return AnalyticsSnapshot(
            uniqueVisitors = uniqueVisitors,
            joinButtonClicks = clicks,
            telegramRedirects = redirects,
            joinRequestsReceived = reqReceived,
            pendingRequests = pendingReqs,
            approvedRequests = approvedReqs,
            declinedRequests = declinedReqs,
            confirmedMembers = confirmedMembers,
            metaQueued = metaQueued,
            metaSent = metaSent,
            metaAccepted = metaAccepted,
            metaFailed = metaFailed,
            clickToRequestRatePct = clickToReq,
            requestToApprovalRatePct = reqToApproval,
            duplicateUpdates = dupUpdates,
            expiredUpdates = expUpdates,
            invalidUpdates = invUpdates,
            unmatchedUpdates = unmUpdates,
            dailySeries = series
        )
    }

    fun exportAnalyticsCsv(snapshot: AnalyticsSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("Metric,Value")
        sb.appendLine("Unique Visitors,${snapshot.uniqueVisitors}")
        sb.appendLine("Join Button Clicks,${snapshot.joinButtonClicks}")
        sb.appendLine("Telegram Redirects / Invite Links,${snapshot.telegramRedirects}")
        sb.appendLine("Telegram Join Requests Received,${snapshot.joinRequestsReceived}")
        sb.appendLine("Pending Requests,${snapshot.pendingRequests}")
        sb.appendLine("Approved Requests,${snapshot.approvedRequests}")
        sb.appendLine("Declined Requests,${snapshot.declinedRequests}")
        sb.appendLine("Confirmed Channel Members,${snapshot.confirmedMembers}")
        sb.appendLine("Meta Queued,${snapshot.metaQueued}")
        sb.appendLine("Meta Sent,${snapshot.metaSent}")
        sb.appendLine("Meta Accepted,${snapshot.metaAccepted}")
        sb.appendLine("Meta Failed,${snapshot.metaFailed}")
        sb.appendLine("Duplicate Updates,${snapshot.duplicateUpdates}")
        sb.appendLine("Expired Updates,${snapshot.expiredUpdates}")
        sb.appendLine("Invalid Updates,${snapshot.invalidUpdates}")
        sb.appendLine("Unmatched Updates,${snapshot.unmatchedUpdates}")
        sb.appendLine()
        sb.appendLine("Day,Unique Visitors,Clicks,Join Requests,Meta Accepted")
        snapshot.dailySeries.forEach { d ->
            sb.appendLine("${d.dayLabel},${d.visitors},${d.clicks},${d.joinRequests},${d.metaAccepted}")
        }
        return sb.toString()
    }
}
