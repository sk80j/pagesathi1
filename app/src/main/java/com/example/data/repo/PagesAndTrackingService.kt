package com.example.data.repo

import androidx.room.withTransaction
import com.example.data.db.AuditLogEntity
import com.example.data.db.DomainEntity
import com.example.data.db.NotificationEntity
import com.example.data.db.PageAssetEntity
import com.example.data.db.PageEntity
import com.example.data.db.PageModes
import com.example.data.db.PageSathiDatabase
import com.example.data.db.PageStatuses
import com.example.data.db.PermissionStatuses
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.TrackingMethods
import com.example.data.db.UserEntity
import com.example.data.db.WebhookStatuses
import com.example.data.db.WorkspaceEntity
import com.example.data.model.BuilderBlock
import com.example.data.model.BuilderSerializer
import com.example.data.model.PageTemplatesCatalog
import com.example.data.remote.MetaCapiClient
import com.example.data.remote.MetaCapiPayload
import com.example.data.remote.MetaCapiSendResult
import com.example.data.remote.TelegramApiClient
import com.example.data.remote.TelegramBotCheckResult
import com.example.data.remote.TelegramWebhookResult
import com.example.data.storage.PageFileStorage
import com.example.security.CryptoManager
import com.example.security.PathSecurity
import kotlinx.coroutines.flow.Flow

data class PageCreationRequest(
    val name: String,
    val slug: String = "",
    val subdomain: String = "",
    val mode: String = PageModes.VISUAL,
    val templateId: String = "blank",
    val trackingMethod: String = TrackingMethods.NONE,
    val telegramConnectionId: Long? = null,
    val metaOverrideEnabled: Boolean = false,
    val metaPixelId: String = "",
    val metaCapiToken: String = "",
    val metaEventName: String = "Subscribe",
    val metaTestCode: String = "",
    val metaTestMode: Boolean = true
)

class PagesAndTrackingService(
    private val db: PageSathiDatabase,
    private val crypto: CryptoManager,
    private val storage: PageFileStorage,
    private val authBilling: AuthAndBillingService,
    private val telegramApi: TelegramApiClient,
    private val metaApi: MetaCapiClient
) {
    fun observePages(workspaceId: Long): Flow<List<PageEntity>> = db.pageDao().observeForWorkspace(workspaceId)
    fun observeAllPages(): Flow<List<PageEntity>> = db.pageDao().observeAll()
    fun observeTelegramConnections(workspaceId: Long): Flow<List<TelegramConnectionEntity>> =
        db.telegramConnectionDao().observeForWorkspace(workspaceId)
    fun observeAllTelegramConnections(): Flow<List<TelegramConnectionEntity>> = db.telegramConnectionDao().observeAll()
    fun observeDomains(workspaceId: Long): Flow<List<DomainEntity>> = db.domainDao().observeForWorkspace(workspaceId)
    fun observeAllDomains(): Flow<List<DomainEntity>> = db.domainDao().observeAll()
    fun observePageAssets(pageId: Long, workspaceId: Long): Flow<List<PageAssetEntity>> =
        db.pageAssetDao().observeForPage(pageId, workspaceId)

    private suspend fun verifyOwnership(actorUser: UserEntity, workspaceId: Long) {
        val ws = db.workspaceDao().findById(workspaceId)
            ?: throw IllegalArgumentException("Workspace not found.")
        if (ws.ownerUserId != actorUser.id) {
            throw SecurityException("Workspace ownership check failed.")
        }
    }

    suspend fun getPublicBaseUrl(workspaceId: Long): String {
        val ws = db.workspaceDao().findById(workspaceId)
        val settings = db.appSettingsDao().get()
        return ws?.hostingBaseUrl?.takeIf { it.isNotBlank() }
            ?: settings?.publicHostingBaseUrl?.takeIf { it.isNotBlank() }
            ?: ""
    }

    fun isConnectionReadyForSmartLink(conn: TelegramConnectionEntity?): Boolean {
        if (conn == null || conn.disconnected) return false
        return conn.permissionStatus == PermissionStatuses.VERIFIED &&
            conn.webhookStatus == WebhookStatuses.CONFIGURED
    }

    fun buildPagePublicUrl(page: PageEntity, baseUrl: String): String {
        if (baseUrl.isBlank()) return "Setup required (set public hosting URL)/p/${page.slug}"
        val cleanBase = baseUrl.trimEnd('/')
        return if (page.subdomain.isNotBlank()) {
            val host = cleanBase.removePrefix("https://").removePrefix("http://")
            "https://${page.subdomain}.$host/${page.slug}"
        } else {
            "$cleanBase/p/${page.slug}"
        }
    }

    /**
     * Full page creation flow with server-side plan limit enforcement and automatic
     * page-specific Smart Tracking URL generation when Telegram is ready + slot is available.
     */
    suspend fun createPage(
        actorUser: UserEntity,
        workspaceId: Long,
        req: PageCreationRequest
    ): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        val cleanName = req.name.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Page name must be at least 2 characters."))
        }
        val eff = authBilling.getEffectiveEntitlement(workspaceId)
        val currentPageCount = db.pageDao().countForWorkspace(workspaceId)
        if (currentPageCount >= eff.maxPages) {
            return Result.failure(
                IllegalStateException("Plan limit reached: Your ${eff.plan.nameEn} allows ${eff.maxPages} landing page(s).")
            )
        }

        // Enforce Smart Tracking slot limit strictly
        var effectiveTrackingMethod = req.trackingMethod
        var smartToken: String? = null
        var smartUrl: String? = null
        var linkError: String? = null
        var connVersionSnapshot = 0

        if (effectiveTrackingMethod == TrackingMethods.SMART_TRACKING) {
            val activeSlots = db.pageDao().countSmartTrackingPages(workspaceId)
            if (activeSlots >= eff.maxSmartTrackingSlots) {
                return Result.failure(
                    IllegalStateException(
                        "Smart Tracking slot limit reached (${activeSlots}/${eff.maxSmartTrackingSlots}). " +
                            "Upgrade to Starter (₹799/mo) or move your active slot from another page."
                    )
                )
            }
            val conn = req.telegramConnectionId?.let { db.telegramConnectionDao().findById(it) }
                ?.takeIf { it.workspaceId == workspaceId }
            if (conn == null) {
                // Allow saving as Draft with clear Connect Telegram step; do NOT generate fake working link!
                linkError = "Setup required: Connect a Telegram bot and verify permissions + webhook to activate Smart Tracking."
            } else if (!isConnectionReadyForSmartLink(conn)) {
                connVersionSnapshot = conn.connectionVersion
                linkError = "Setup required: Run Connection Test and Webhook Setup for '${conn.name}' before generating a live Smart Tracking link."
            } else {
                val baseUrl = getPublicBaseUrl(workspaceId)
                connVersionSnapshot = conn.connectionVersion
                smartToken = "st_${crypto.generateSecureToken(18)}"
                smartUrl = if (baseUrl.isNotBlank()) {
                    "${baseUrl.trimEnd('/')}/t/$smartToken"
                } else {
                    "https://YOUR_DOMAIN_SETUP_REQUIRED/t/$smartToken"
                }
            }
        }

        val desiredSlug = req.slug.trim().ifBlank { PathSecurity.slugify(cleanName) }
        val uniqueSlug = ensureUniqueSlug(workspaceId, desiredSlug)
        val template = PageTemplatesCatalog.byId(req.templateId)
        val initialBlocks = if (req.mode == PageModes.VISUAL) {
            template.blocks.map { blk ->
                if (blk.isJoinCta && !smartUrl.isNullOrBlank()) blk.copy(url = smartUrl) else blk
            }
        } else emptyList()

        val pageEntity = PageEntity(
            workspaceId = workspaceId,
            name = cleanName,
            slug = uniqueSlug,
            subdomain = req.subdomain.trim().lowercase().replace(Regex("[^a-z0-9-]"), ""),
            mode = req.mode,
            templateId = req.templateId,
            status = PageStatuses.DRAFT,
            trackingMethod = effectiveTrackingMethod,
            telegramConnectionId = req.telegramConnectionId,
            telegramConnVersionSnapshot = connVersionSnapshot,
            smartTrackingToken = smartToken,
            smartTrackingUrl = smartUrl,
            linkGenerationError = linkError,
            metaOverrideEnabled = req.metaOverrideEnabled,
            metaPixelId = req.metaPixelId.trim(),
            metaCapiTokenEnc = if (req.metaCapiToken.isNotBlank()) crypto.encryptSecret(req.metaCapiToken) else "",
            metaCapiTokenMask = if (req.metaCapiToken.isNotBlank()) crypto.maskSecret(req.metaCapiToken) else "",
            metaEventName = req.metaEventName.ifBlank { "Subscribe" },
            metaTestCode = req.metaTestCode.trim(),
            metaTestMode = req.metaTestMode,
            metaAutoClickOff = true,
            seoTitle = template.defaultSeoTitle.ifBlank { cleanName },
            draftBlocksJson = BuilderSerializer.toJson(initialBlocks)
        )

        val pageId = db.pageDao().insert(pageEntity)
        val saved = pageEntity.copy(id = pageId)

        if (req.mode == PageModes.HTML) {
            storage.ensureDefaultIndexHtml(workspaceId, pageId, cleanName, smartUrl)
            syncAssetIndexFromDisk(workspaceId, pageId, isPublished = false)
        }

        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "PAGE_CREATED",
                summary = "Created ${req.mode} page '$cleanName' (slug: $uniqueSlug, tracking: $effectiveTrackingMethod)"
            )
        )
        return Result.success(saved)
    }

    private suspend fun ensureUniqueSlug(workspaceId: Long, baseSlug: String): String {
        val existing = db.pageDao().listForWorkspace(workspaceId).map { it.slug }.toSet()
        var candidate = baseSlug
        var suffix = 2
        while (candidate in existing) {
            candidate = "$baseSlug-$suffix"
            suffix++
        }
        return candidate
    }

    /**
     * Atomically moves the single Starter Smart Tracking slot from one page to another
     * without ever exceeding the plan's slot limit.
     */
    suspend fun moveSmartTrackingSlot(
        actorUser: UserEntity,
        workspaceId: Long,
        fromPageId: Long,
        toPageId: Long,
        telegramConnectionId: Long?
    ): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        if (fromPageId == toPageId) {
            return Result.failure(IllegalArgumentException("Choose a different target page."))
        }
        var updatedTarget: PageEntity? = null
        db.withTransaction {
            val fromPage = db.pageDao().findById(fromPageId)?.takeIf { it.workspaceId == workspaceId }
                ?: throw IllegalArgumentException("Source page not found.")
            val toPage = db.pageDao().findById(toPageId)?.takeIf { it.workspaceId == workspaceId }
                ?: throw IllegalArgumentException("Target page not found.")

            val conn = (telegramConnectionId ?: toPage.telegramConnectionId ?: fromPage.telegramConnectionId)
                ?.let { db.telegramConnectionDao().findById(it) }
                ?.takeIf { it.workspaceId == workspaceId }

            // 1. Turn off Smart Tracking on the old page first
            db.pageDao().update(
                fromPage.copy(
                    trackingMethod = TrackingMethods.NONE,
                    smartTrackingToken = null,
                    smartTrackingUrl = null,
                    linkGenerationError = null,
                    updatedAt = System.currentTimeMillis()
                )
            )

            // 2. Enable Smart Tracking on the new page
            val ready = isConnectionReadyForSmartLink(conn)
            val baseUrl = getPublicBaseUrl(workspaceId)
            val newToken = if (ready) "st_${crypto.generateSecureToken(18)}" else null
            val newUrl = if (ready && newToken != null) {
                if (baseUrl.isNotBlank()) "${baseUrl.trimEnd('/')}/t/$newToken"
                else "https://YOUR_DOMAIN_SETUP_REQUIRED/t/$newToken"
            } else null

            val savedTo = toPage.copy(
                trackingMethod = TrackingMethods.SMART_TRACKING,
                telegramConnectionId = conn?.id,
                telegramConnVersionSnapshot = conn?.connectionVersion ?: 0,
                smartTrackingToken = newToken,
                smartTrackingUrl = newUrl,
                linkGenerationError = if (ready) null else "Setup required: Verify Telegram connection & webhook to activate Smart Tracking link.",
                updatedAt = System.currentTimeMillis()
            )
            db.pageDao().update(savedTo)
            db.auditLogDao().insert(
                AuditLogEntity(
                    actorUserId = actorUser.id,
                    actorRole = actorUser.role,
                    targetWorkspaceId = workspaceId,
                    action = "SMART_TRACKING_SLOT_MOVED",
                    summary = "Moved Smart Tracking slot from page '${fromPage.name}' (#$fromPageId) to '${toPage.name}' (#$toPageId)"
                )
            )
            updatedTarget = savedTo
        }
        return Result.success(updatedTarget!!)
    }

    suspend fun regenerateSmartTrackingLink(actorUser: UserEntity, workspaceId: Long, pageId: Long): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        val page = db.pageDao().findById(pageId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Page not found."))
        val conn = page.telegramConnectionId?.let { db.telegramConnectionDao().findById(it) }
            ?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalStateException("Setup required: Select a Telegram connection for this page first."))
        if (!isConnectionReadyForSmartLink(conn)) {
            val err = "Setup required: '${conn.name}' needs verified bot admin permissions and active webhook first."
            db.pageDao().update(page.copy(linkGenerationError = err))
            return Result.failure(IllegalStateException(err))
        }
        val baseUrl = getPublicBaseUrl(workspaceId)
        val token = "st_${crypto.generateSecureToken(18)}"
        val url = if (baseUrl.isNotBlank()) "${baseUrl.trimEnd('/')}/t/$token"
        else "https://YOUR_DOMAIN_SETUP_REQUIRED/t/$token"

        val updated = page.copy(
            smartTrackingToken = token,
            smartTrackingUrl = url,
            telegramConnVersionSnapshot = conn.connectionVersion,
            linkGenerationError = null,
            updatedAt = System.currentTimeMillis()
        )
        db.pageDao().update(updated)
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "SMART_LINK_REGENERATED",
                summary = "Regenerated Smart Tracking link for page '${page.name}' (#$pageId)"
            )
        )
        return Result.success(updated)
    }

    suspend fun savePageDraft(
        actorUser: UserEntity,
        workspaceId: Long,
        updatedPage: PageEntity,
        newMetaCapiTokenPlain: String? = null
    ): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        val existing = db.pageDao().findById(updatedPage.id)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Page not found."))

        // Check Smart Tracking slot limit if toggling from non-smart -> SMART_TRACKING
        if (existing.trackingMethod != TrackingMethods.SMART_TRACKING &&
            updatedPage.trackingMethod == TrackingMethods.SMART_TRACKING
        ) {
            val eff = authBilling.getEffectiveEntitlement(workspaceId)
            val activeSlots = db.pageDao().countSmartTrackingPages(workspaceId)
            if (activeSlots >= eff.maxSmartTrackingSlots) {
                return Result.failure(
                    IllegalStateException("Smart Tracking slot limit reached (${activeSlots}/${eff.maxSmartTrackingSlots}). Use 'Move Slot' to transfer your slot.")
                )
            }
        }

        val slug = if (updatedPage.slug != existing.slug) {
            ensureUniqueSlug(workspaceId, PathSecurity.slugify(updatedPage.slug))
        } else existing.slug

        val encToken = if (!newMetaCapiTokenPlain.isNullOrBlank()) crypto.encryptSecret(newMetaCapiTokenPlain) else existing.metaCapiTokenEnc
        val maskToken = if (!newMetaCapiTokenPlain.isNullOrBlank()) crypto.maskSecret(newMetaCapiTokenPlain) else existing.metaCapiTokenMask

        val toSave = updatedPage.copy(
            workspaceId = workspaceId,
            slug = slug,
            metaCapiTokenEnc = encToken,
            metaCapiTokenMask = maskToken,
            // Preserve live published snapshot until user explicitly clicks Publish!
            publishedBlocksJson = existing.publishedBlocksJson,
            publishedHtmlEntry = existing.publishedHtmlEntry,
            lastPublishedAt = existing.lastPublishedAt,
            updatedAt = System.currentTimeMillis()
        )
        db.pageDao().update(toSave)
        return Result.success(toSave)
    }

    suspend fun publishPage(actorUser: UserEntity, workspaceId: Long, pageId: Long): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        val page = db.pageDao().findById(pageId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Page not found."))
        val now = System.currentTimeMillis()
        val published = page.copy(
            status = PageStatuses.PUBLISHED,
            publishedBlocksJson = page.draftBlocksJson,
            publishedHtmlEntry = page.draftHtmlEntry,
            lastPublishedAt = now,
            updatedAt = now
        )
        db.pageDao().update(published)
        db.pageAssetDao().setPublishedStateForPage(pageId, workspaceId, published = true)
        db.notificationDao().insert(
            NotificationEntity(
                workspaceId = workspaceId,
                userId = actorUser.id,
                type = "PAGE_PUBLISHED",
                titleHi = "पेज प्रकाशित हो गया!",
                titleEn = "Page Published!",
                messageHi = "'${page.name}' अब लाइव है। नए बदलाव केवल पुनः पब्लिश करने पर लागू होंगे।",
                messageEn = "'${page.name}' is now published. Future edits go live only after you publish again."
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "PAGE_PUBLISHED",
                summary = "Published page '${page.name}' (#$pageId)"
            )
        )
        return Result.success(published)
    }

    suspend fun unpublishPage(actorUser: UserEntity, workspaceId: Long, pageId: Long): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        val page = db.pageDao().findById(pageId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Page not found."))
        val updated = page.copy(status = PageStatuses.UNPUBLISHED, updatedAt = System.currentTimeMillis())
        db.pageDao().update(updated)
        db.pageAssetDao().setPublishedStateForPage(pageId, workspaceId, published = false)
        return Result.success(updated)
    }

    suspend fun duplicatePage(actorUser: UserEntity, workspaceId: Long, pageId: Long): Result<PageEntity> {
        verifyOwnership(actorUser, workspaceId)
        val eff = authBilling.getEffectiveEntitlement(workspaceId)
        if (db.pageDao().countForWorkspace(workspaceId) >= eff.maxPages) {
            return Result.failure(IllegalStateException("Plan page limit reached (${eff.maxPages})."))
        }
        val orig = db.pageDao().findById(pageId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Page not found."))
        val newSlug = ensureUniqueSlug(workspaceId, "${orig.slug}-copy")
        val copy = orig.copy(
            id = 0,
            name = "${orig.name} (Copy)",
            slug = newSlug,
            status = PageStatuses.DRAFT,
            // Never silently exceed Smart Tracking slot limit on duplicate
            trackingMethod = if (orig.trackingMethod == TrackingMethods.SMART_TRACKING) TrackingMethods.NONE else orig.trackingMethod,
            smartTrackingToken = null,
            smartTrackingUrl = null,
            publishedBlocksJson = null,
            publishedHtmlEntry = null,
            lastPublishedAt = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val newId = db.pageDao().insert(copy)
        if (orig.mode == PageModes.HTML) {
            storage.listFiles(workspaceId, orig.id).forEach { item ->
                if (item.isFolder) storage.createFolder(workspaceId, newId, item.relativePath)
                else storage.readFileBytes(workspaceId, orig.id, item.relativePath)?.let {
                    storage.writeFile(workspaceId, newId, item.relativePath, it)
                }
            }
            syncAssetIndexFromDisk(workspaceId, newId, isPublished = false)
        }
        return Result.success(copy.copy(id = newId))
    }

    suspend fun deletePage(actorUser: UserEntity, workspaceId: Long, pageId: Long): Result<Unit> {
        verifyOwnership(actorUser, workspaceId)
        val page = db.pageDao().findById(pageId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Page not found."))
        db.pageAssetDao().deleteAllForPage(pageId, workspaceId)
        db.pageDao().deleteOwned(pageId, workspaceId)
        storage.deleteEntirePageDir(workspaceId, pageId)
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "PAGE_DELETED",
                summary = "Deleted page '${page.name}' (#$pageId)"
            )
        )
        return Result.success(Unit)
    }

    suspend fun syncAssetIndexFromDisk(workspaceId: Long, pageId: Long, isPublished: Boolean) {
        val files = storage.listFiles(workspaceId, pageId)
        db.pageAssetDao().deleteAllForPage(pageId, workspaceId)
        files.forEach { item ->
            db.pageAssetDao().upsert(
                PageAssetEntity(
                    pageId = pageId,
                    workspaceId = workspaceId,
                    relativePath = item.relativePath,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    isFolder = item.isFolder,
                    isPublished = isPublished
                )
            )
        }
    }

    // ---- Telegram Connections ----

    suspend fun saveTelegramConnection(
        actorUser: UserEntity,
        workspaceId: Long,
        existingId: Long?,
        name: String,
        botTokenPlain: String,
        chatId: String,
        webhookBaseUrl: String,
        dedupEnabled: Boolean,
        dedupWindowMinutes: Int,
        autoApprove: Boolean
    ): Result<TelegramConnectionEntity> {
        verifyOwnership(actorUser, workspaceId)
        if (name.isBlank() || chatId.isBlank()) {
            return Result.failure(IllegalArgumentException("Connection name and Channel/Group ID are required."))
        }
        val existing = existingId?.let { db.telegramConnectionDao().findById(it) }?.takeIf { it.workspaceId == workspaceId }
        val tokenEnc: String
        val tokenMask: String
        var tokenChanged = false
        if (botTokenPlain.isNotBlank()) {
            tokenEnc = crypto.encryptSecret(botTokenPlain.trim())
            tokenMask = crypto.maskSecret(botTokenPlain.trim())
            tokenChanged = existing != null
        } else if (existing != null) {
            tokenEnc = existing.botTokenEnc
            tokenMask = existing.botTokenMask
        } else {
            return Result.failure(IllegalArgumentException("Telegram Bot Token is required."))
        }

        val chatChanged = existing != null && existing.chatId != chatId.trim()
        val newVersion = if (existing == null) 1 else existing.connectionVersion + (if (tokenChanged || chatChanged) 1 else 0)
        val secret = existing?.webhookSecret?.takeIf { !tokenChanged } ?: crypto.generateSecureToken(24)

        val resolvedWebhookUrl = if (webhookBaseUrl.isNotBlank()) {
            "${webhookBaseUrl.trimEnd('/')}/webhooks/telegram/${existing?.id ?: "new"}"
        } else existing?.webhookUrl.orEmpty()

        val entity = TelegramConnectionEntity(
            id = existing?.id ?: 0,
            workspaceId = workspaceId,
            name = name.trim(),
            botTokenEnc = tokenEnc,
            botTokenMask = tokenMask,
            botUsername = existing?.botUsername.orEmpty(),
            chatId = chatId.trim(),
            chatTitle = existing?.chatTitle.orEmpty(),
            webhookSecret = secret,
            webhookUrl = resolvedWebhookUrl,
            webhookStatus = if (tokenChanged || chatChanged) WebhookStatuses.SETUP_REQUIRED else (existing?.webhookStatus ?: WebhookStatuses.SETUP_REQUIRED),
            permissionStatus = if (tokenChanged || chatChanged) PermissionStatuses.UNKNOWN else (existing?.permissionStatus ?: PermissionStatuses.UNKNOWN),
            autoApprove = autoApprove,
            dedupEnabled = dedupEnabled,
            dedupWindowMinutes = dedupWindowMinutes.coerceIn(1, 10080),
            connectionVersion = newVersion,
            disconnected = false,
            lastUpdateAt = existing?.lastUpdateAt,
            lastTestMessage = existing?.lastTestMessage.orEmpty()
        )

        val saved = if (existing == null) {
            val id = db.telegramConnectionDao().insert(entity)
            val withUrl = if (webhookBaseUrl.isNotBlank()) {
                entity.copy(id = id, webhookUrl = "${webhookBaseUrl.trimEnd('/')}/webhooks/telegram/$id")
            } else entity.copy(id = id)
            db.telegramConnectionDao().update(withUrl)
            withUrl
        } else {
            db.telegramConnectionDao().update(entity)
            entity
        }

        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = if (existing == null) "TELEGRAM_CONN_CREATED" else "TELEGRAM_CONN_UPDATED",
                summary = "Saved Telegram connection '${saved.name}' (mask: ${saved.botTokenMask}, v${saved.connectionVersion})"
            )
        )
        return Result.success(saved)
    }

    suspend fun testTelegramConnection(actorUser: UserEntity, workspaceId: Long, connId: Long): Result<TelegramBotCheckResult> {
        verifyOwnership(actorUser, workspaceId)
        val conn = db.telegramConnectionDao().findById(connId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Connection not found."))
        val token = crypto.decryptSecret(conn.botTokenEnc)
        val check = telegramApi.testConnectionAndPermissions(token, conn.chatId)
        val permStatus = when {
            check.ok -> PermissionStatuses.VERIFIED
            check.botId != null -> PermissionStatuses.MISSING_PERMISSIONS
            else -> PermissionStatuses.UNKNOWN
        }
        db.telegramConnectionDao().update(
            conn.copy(
                botUsername = check.botUsername.ifBlank { conn.botUsername },
                chatTitle = check.chatTitle.ifBlank { conn.chatTitle },
                permissionStatus = permStatus,
                lastTestMessage = if (check.ok) {
                    "Verified @${check.botUsername} as admin with Invite Link permission in ${check.chatTitle}."
                } else {
                    check.errorMessage
                }
            )
        )
        if (!check.ok) {
            db.notificationDao().insert(
                NotificationEntity(
                    workspaceId = workspaceId,
                    userId = actorUser.id,
                    type = "TELEGRAM_ERROR",
                    titleHi = "Telegram कनेक्शन जांच विफल",
                    titleEn = "Telegram Connection Check Failed",
                    messageHi = "${conn.name}: ${check.errorMessage}",
                    messageEn = "${conn.name}: ${check.errorMessage}"
                )
            )
        }
        return Result.success(check)
    }

    suspend fun setupTelegramWebhook(
        actorUser: UserEntity,
        workspaceId: Long,
        connId: Long,
        webhookEndpointUrl: String
    ): Result<TelegramWebhookResult> {
        verifyOwnership(actorUser, workspaceId)
        val conn = db.telegramConnectionDao().findById(connId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Connection not found."))
        val token = crypto.decryptSecret(conn.botTokenEnc)
        val res = telegramApi.setWebhook(token, webhookEndpointUrl, conn.webhookSecret)
        db.telegramConnectionDao().update(
            conn.copy(
                webhookUrl = webhookEndpointUrl.trim(),
                webhookStatus = if (res.ok) WebhookStatuses.CONFIGURED else WebhookStatuses.ERROR,
                lastTestMessage = res.diagnostic
            )
        )
        if (!res.ok) {
            db.notificationDao().insert(
                NotificationEntity(
                    workspaceId = workspaceId,
                    userId = actorUser.id,
                    type = "WEBHOOK_ERROR",
                    titleHi = "Webhook सेटअप त्रुटि",
                    titleEn = "Webhook Setup Error",
                    messageHi = "${conn.name}: ${res.diagnostic}",
                    messageEn = "${conn.name}: ${res.diagnostic}"
                )
            )
        }
        return Result.success(res)
    }

    suspend fun checkTelegramWebhookStatus(actorUser: UserEntity, workspaceId: Long, connId: Long): Result<TelegramWebhookResult> {
        verifyOwnership(actorUser, workspaceId)
        val conn = db.telegramConnectionDao().findById(connId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Connection not found."))
        val token = crypto.decryptSecret(conn.botTokenEnc)
        val res = telegramApi.getWebhookInfo(token)
        db.telegramConnectionDao().update(
            conn.copy(
                webhookStatus = when {
                    res.ok && res.lastErrorMessage.isBlank() -> WebhookStatuses.CONFIGURED
                    res.lastErrorMessage.isNotBlank() -> WebhookStatuses.ERROR
                    else -> WebhookStatuses.SETUP_REQUIRED
                },
                lastTestMessage = if (res.lastErrorMessage.isNotBlank()) res.lastErrorMessage else res.diagnostic
            )
        )
        return Result.success(res)
    }

    suspend fun toggleTelegramDisconnect(actorUser: UserEntity, workspaceId: Long, connId: Long, disconnect: Boolean): Result<Unit> {
        verifyOwnership(actorUser, workspaceId)
        val conn = db.telegramConnectionDao().findById(connId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Connection not found."))
        if (disconnect) {
            val token = crypto.decryptSecret(conn.botTokenEnc)
            runCatching { telegramApi.deleteWebhook(token) }
            db.telegramConnectionDao().update(
                conn.copy(
                    disconnected = true,
                    webhookStatus = WebhookStatuses.SETUP_REQUIRED,
                    lastTestMessage = "Disconnected by user."
                )
            )
            db.notificationDao().insert(
                NotificationEntity(
                    workspaceId = workspaceId,
                    userId = actorUser.id,
                    type = "TELEGRAM_DISCONNECTED",
                    titleHi = "Telegram कनेक्शन डिस्कनेक्ट हुआ",
                    titleEn = "Telegram Connection Disconnected",
                    messageHi = "'${conn.name}' डिस्कनेक्ट किया गया। दोबारा जोड़ने पर Webhook फिर से सेट करें।",
                    messageEn = "'${conn.name}' was disconnected. Re-run Webhook setup when reconnecting."
                )
            )
        } else {
            db.telegramConnectionDao().update(conn.copy(disconnected = false, lastTestMessage = "Reconnected — run test & webhook setup."))
        }
        return Result.success(Unit)
    }

    // ---- Meta Workspace Default & Test Connection ----

    suspend fun saveWorkspaceMetaSettings(
        actorUser: UserEntity,
        workspaceId: Long,
        pixelId: String,
        capiTokenPlain: String,
        eventName: String,
        testCode: String,
        testMode: Boolean,
        autoClickOff: Boolean,
        consentRequired: Boolean,
        retentionDays: Int,
        hostingBaseUrl: String,
        actionSource: String = "website"
    ): Result<Unit> {
        verifyOwnership(actorUser, workspaceId)
        val ws = db.workspaceDao().findById(workspaceId)
            ?: return Result.failure(IllegalArgumentException("Workspace not found."))
        val enc = if (capiTokenPlain.isNotBlank()) crypto.encryptSecret(capiTokenPlain.trim()) else ws.defaultMetaCapiTokenEnc
        val mask = if (capiTokenPlain.isNotBlank()) crypto.maskSecret(capiTokenPlain.trim()) else ws.defaultMetaCapiTokenMask
        val cleanPixel = pixelId.trim()
        val cleanEvent = eventName.ifBlank { "Subscribe" }
        val cleanActionSource = actionSource.trim().lowercase().ifBlank { "website" }
        val cleanTestCode = testCode.trim()
        val cleanHosting = hostingBaseUrl.trim().trimEnd('/')

        val configChanged = cleanPixel != ws.defaultMetaPixelId ||
            capiTokenPlain.isNotBlank() ||
            cleanEvent != ws.defaultMetaEventName ||
            cleanActionSource != ws.defaultMetaActionSource ||
            cleanTestCode != ws.defaultMetaTestCode ||
            cleanHosting != ws.hostingBaseUrl

        val nextStatus = when {
            cleanPixel.isBlank() || enc.isBlank() -> "SETUP_REQUIRED"
            configChanged -> "SETUP_REQUIRED"
            else -> ws.metaConnectionStatus
        }

        db.workspaceDao().update(
            ws.copy(
                defaultMetaPixelId = cleanPixel,
                defaultMetaCapiTokenEnc = enc,
                defaultMetaCapiTokenMask = mask,
                defaultMetaEventName = cleanEvent,
                defaultMetaActionSource = cleanActionSource,
                defaultMetaTestCode = cleanTestCode,
                defaultMetaTestMode = testMode,
                defaultMetaAutoClickOff = autoClickOff,
                attributionConsentRequired = consentRequired,
                attributionRetentionDays = retentionDays.coerceIn(7, 365),
                hostingBaseUrl = cleanHosting,
                metaConnectionStatus = nextStatus,
                metaVerifiedAt = if (configChanged) null else ws.metaVerifiedAt
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "META_SETTINGS_SAVED",
                summary = "Updated workspace Meta setup (pixel=$cleanPixel, event=$cleanEvent, action_source=$cleanActionSource, testMode=$testMode, tokenMask=$mask)"
            )
        )
        return Result.success(Unit)
    }

    /**
     * Step 1 of Meta Test Connection:
     * Saves settings first, validates EVERY field against Meta's official Conversions API spec
     * (honoring action_source — website vs chat/other — with zero placeholder values),
     * sends the real test event to Meta, and sets status to TEST_SENT_AWAITING_CONFIRMATION (never Verified until confirmed in Meta Test Events).
     */
    suspend fun testWorkspaceMetaConnection(
        actorUser: UserEntity,
        workspaceId: Long,
        pixelId: String,
        capiTokenPlain: String,
        eventName: String,
        testCode: String,
        testMode: Boolean,
        hostingBaseUrl: String,
        clientUserAgent: String,
        autoClickOff: Boolean = true,
        consentRequired: Boolean = true,
        retentionDays: Int = 30,
        actionSource: String = "website"
    ): MetaCapiSendResult {
        saveWorkspaceMetaSettings(
            actorUser, workspaceId, pixelId, capiTokenPlain, eventName, testCode, testMode,
            autoClickOff = autoClickOff,
            consentRequired = consentRequired,
            retentionDays = retentionDays,
            hostingBaseUrl = hostingBaseUrl,
            actionSource = actionSource
        )
        val ws = db.workspaceDao().findById(workspaceId)!!
        val decryptedToken = crypto.decryptSecret(ws.defaultMetaCapiTokenEnc)
        val eventId = "ps_test_${crypto.generateSecureToken(10)}"
        val externalIdHash = crypto.sha256Hex("ps_ws_${ws.id}_u_${actorUser.id}")
        val effectiveSource = ws.defaultMetaActionSource.ifBlank { "website" }

        // Always force testMode = true for Test Connection so test events NEVER pollute live reporting
        val payload = MetaCapiPayload(
            pixelId = ws.defaultMetaPixelId,
            eventName = ws.defaultMetaEventName,
            eventTimeSeconds = System.currentTimeMillis() / 1000L,
            eventId = eventId,
            actionSource = effectiveSource,
            eventSourceUrl = if (effectiveSource == "website") ws.hostingBaseUrl else "",
            clientUserAgent = if (effectiveSource == "website") clientUserAgent else "",
            externalIdHashed = externalIdHash,
            consentGranted = false,
            testMode = true,
            testEventCode = ws.defaultMetaTestCode
        )
        val result = metaApi.sendEvent(payload, decryptedToken)

        // Do NOT mark VERIFIED yet — wait for user confirmation in Meta Events Manager > Test Events!
        val nextStatus = if (result.accepted) "TEST_SENT_AWAITING_CONFIRMATION" else "ERROR"
        db.workspaceDao().update(
            ws.copy(
                metaConnectionStatus = nextStatus,
                metaLastTestEventId = if (result.accepted) result.eventId else ws.metaLastTestEventId,
                metaLastTestTraceId = result.fbtraceId,
                metaVerifiedAt = null
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "META_TEST_CONNECTION",
                summary = if (result.accepted) {
                    "Meta Test Event accepted (HTTP ${result.httpStatus}, events_received=${result.eventsReceived}, event_id=${result.eventId}, awaiting Test Events verification)"
                } else {
                    "Meta Test Event failed (code=${result.errorCode}, subcode=${result.errorSubcode}): ${result.errorUserMessage.ifBlank { result.errorMessage }}"
                }
            )
        )
        return result
    }

    /**
     * Step 2 of Meta Test Connection:
     * Called ONLY after Meta accepted the test event AND the user verified it inside Meta Events Manager > Test Events.
     */
    suspend fun confirmMetaTestEventVerified(actorUser: UserEntity, workspaceId: Long): Result<WorkspaceEntity> {
        verifyOwnership(actorUser, workspaceId)
        val ws = db.workspaceDao().findById(workspaceId)
            ?: return Result.failure(IllegalArgumentException("Workspace not found."))
        if (ws.metaConnectionStatus != "TEST_SENT_AWAITING_CONFIRMATION" || ws.metaLastTestEventId.isBlank()) {
            return Result.failure(
                IllegalStateException("Send a successful Meta Test Event first before confirming verification in Meta Test Events.")
            )
        }
        val now = System.currentTimeMillis()
        val verified = ws.copy(
            metaConnectionStatus = "VERIFIED",
            metaVerifiedAt = now
        )
        db.workspaceDao().update(verified)
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "META_TEST_EVENTS_VERIFIED",
                summary = "User confirmed test event ${ws.metaLastTestEventId} in Meta Events Manager > Test Events (Pixel ${ws.defaultMetaPixelId})"
            )
        )
        return Result.success(verified)
    }

    // ---- Custom Domains ----

    suspend fun addCustomDomain(actorUser: UserEntity, workspaceId: Long, pageId: Long?, hostname: String): Result<DomainEntity> {
        verifyOwnership(actorUser, workspaceId)
        val cleanHost = hostname.trim().lowercase().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (!Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$").matches(cleanHost)) {
            return Result.failure(IllegalArgumentException("Enter a valid domain name (e.g. join.yourdomain.com)."))
        }
        val settings = db.appSettingsDao().get()
        val targetHost = settings?.publicHostingBaseUrl
            ?.removePrefix("https://")?.removePrefix("http://")?.substringBefore('/')
            ?.takeIf { it.isNotBlank() } ?: "Setup required: configure hosting domain"

        val domain = DomainEntity(
            workspaceId = workspaceId,
            pageId = pageId,
            hostname = cleanHost,
            dnsRecordType = "CNAME",
            dnsHost = cleanHost.substringBefore('.', "@"),
            dnsTarget = targetHost,
            verificationToken = "pagesathi-verify=${crypto.generateSecureToken(12)}",
            verificationStatus = "PENDING",
            sslStatus = "SETUP_REQUIRED",
            lastDiagnostic = "Add the CNAME and TXT records at your DNS provider, then run DNS check."
        )
        val id = db.domainDao().insert(domain)
        return Result.success(domain.copy(id = id))
    }

    suspend fun checkCustomDomainDns(actorUser: UserEntity, workspaceId: Long, domainId: Long): Result<DomainEntity> {
        verifyOwnership(actorUser, workspaceId)
        val domain = db.domainDao().findById(domainId)?.takeIf { it.workspaceId == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Domain not found."))
        val baseUrl = getPublicBaseUrl(workspaceId)
        val now = System.currentTimeMillis()
        // Honest check: without a configured public hosting edge server, do NOT claim SSL/DNS is verified!
        val updated = if (baseUrl.isBlank()) {
            domain.copy(
                verificationStatus = "SETUP_REQUIRED",
                sslStatus = "SETUP_REQUIRED",
                lastCheckedAt = now,
                lastDiagnostic = "Setup required: Configure a public hosting server base URL and point DNS CNAME before SSL provisioning."
            )
        } else {
            val dnsResolved = runCatching { java.net.InetAddress.getByName(domain.hostname).hostAddress }.getOrNull()
            if (dnsResolved != null) {
                domain.copy(
                    verificationStatus = "PENDING",
                    sslStatus = "PENDING",
                    lastCheckedAt = now,
                    lastDiagnostic = "DNS resolves to $dnsResolved. Verify TXT record '${domain.verificationToken}' on your edge server to complete SSL issuance."
                )
            } else {
                domain.copy(
                    verificationStatus = "FAILED",
                    sslStatus = "SETUP_REQUIRED",
                    lastCheckedAt = now,
                    lastDiagnostic = "DNS record for ${domain.hostname} not found yet. Wait for DNS propagation and retry."
                )
            }
        }
        db.domainDao().update(updated)
        return Result.success(updated)
    }

    suspend fun deleteCustomDomain(actorUser: UserEntity, workspaceId: Long, domainId: Long) {
        verifyOwnership(actorUser, workspaceId)
        db.domainDao().deleteOwned(domainId, workspaceId)
    }
}
