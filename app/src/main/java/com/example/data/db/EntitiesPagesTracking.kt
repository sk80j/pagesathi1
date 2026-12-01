package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object PageModes {
    const val VISUAL = "VISUAL"
    const val HTML = "HTML"
}

object PageStatuses {
    const val DRAFT = "DRAFT"
    const val PUBLISHED = "PUBLISHED"
    const val UNPUBLISHED = "UNPUBLISHED"
}

object TrackingMethods {
    const val NONE = "NONE"
    const val META_PIXEL = "META_PIXEL"
    const val SMART_TRACKING = "SMART_TRACKING"
}

object WebhookStatuses {
    const val SETUP_REQUIRED = "SETUP_REQUIRED"
    const val CONFIGURED = "CONFIGURED"
    const val ERROR = "ERROR"
}

object PermissionStatuses {
    const val UNKNOWN = "UNKNOWN"
    const val VERIFIED = "VERIFIED"
    const val MISSING_PERMISSIONS = "MISSING_PERMISSIONS"
}

object JoinRequestStatuses {
    const val RECEIVED = "RECEIVED"
    const val APPROVED = "APPROVED"
    const val DECLINED = "DECLINED"
    const val CONFIRMED_MEMBER = "CONFIRMED_MEMBER"
}

object MetaEventStatuses {
    const val QUEUED = "QUEUED"
    const val SENT = "SENT"
    const val ACCEPTED = "ACCEPTED"
    const val FAILED = "FAILED"
}

object UpdateProcessingStatuses {
    const val MATCHED = "MATCHED"
    const val DUPLICATE = "DUPLICATE"
    const val EXPIRED = "EXPIRED"
    const val INVALID_SECRET = "INVALID_SECRET"
    const val UNMATCHED = "UNMATCHED"
    const val ERROR = "ERROR"
}

@Entity(
    tableName = "pages",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["workspaceId", "slug"], unique = true)
    ]
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val name: String,
    val slug: String,
    val subdomain: String = "",
    val mode: String = PageModes.VISUAL,
    val templateId: String = "blank",
    val status: String = PageStatuses.DRAFT,
    val trackingMethod: String = TrackingMethods.NONE,
    val telegramConnectionId: Long? = null,
    val telegramConnVersionSnapshot: Int = 0,
    val smartTrackingToken: String? = null,
    val smartTrackingUrl: String? = null,
    val linkGenerationError: String? = null,
    val metaOverrideEnabled: Boolean = false,
    val metaPixelId: String = "",
    val metaCapiTokenEnc: String = "",
    val metaCapiTokenMask: String = "",
    val metaEventName: String = "Subscribe",
    val metaTestCode: String = "",
    val metaTestMode: Boolean = true,
    val metaAutoClickOff: Boolean = true,
    val seoTitle: String = "",
    val seoDescription: String = "",
    val faviconUrl: String = "",
    val ogImageUrl: String = "",
    val draftBlocksJson: String = "[]",
    val publishedBlocksJson: String? = null,
    val draftHtmlEntry: String = "index.html",
    val publishedHtmlEntry: String? = null,
    val lastPublishedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "page_assets",
    indices = [
        Index(value = ["pageId"]),
        Index(value = ["pageId", "relativePath"], unique = true)
    ]
)
data class PageAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: Long,
    val workspaceId: Long,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isFolder: Boolean = false,
    val isPublished: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "domains",
    indices = [Index(value = ["workspaceId"]), Index(value = ["hostname"], unique = true)]
)
data class DomainEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val pageId: Long?,
    val hostname: String,
    val dnsRecordType: String = "CNAME",
    val dnsHost: String = "@",
    val dnsTarget: String = "pages.pagesathi.in",
    val verificationToken: String = "",
    val verificationStatus: String = "PENDING", // PENDING, VERIFIED, SETUP_REQUIRED, FAILED
    val sslStatus: String = "SETUP_REQUIRED", // SETUP_REQUIRED, PENDING, ACTIVE
    val lastCheckedAt: Long? = null,
    val lastDiagnostic: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "telegram_connections",
    indices = [Index(value = ["workspaceId"])]
)
data class TelegramConnectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val name: String,
    val botTokenEnc: String,
    val botTokenMask: String,
    val botUsername: String = "",
    val chatId: String,
    val chatTitle: String = "",
    val webhookSecret: String,
    val webhookUrl: String = "",
    val webhookStatus: String = WebhookStatuses.SETUP_REQUIRED,
    val permissionStatus: String = PermissionStatuses.UNKNOWN,
    val autoApprove: Boolean = false, // Always OFF by default
    val dedupEnabled: Boolean = true,
    val dedupWindowMinutes: Int = 60,
    val connectionVersion: Int = 1,
    val disconnected: Boolean = false,
    val lastUpdateAt: Long? = null,
    val lastTestMessage: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tracking_sessions",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["pageId"]),
        Index(value = ["sessionToken"], unique = true),
        Index(value = ["inviteLinkUrl"])
    ]
)
data class TrackingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: Long,
    val workspaceId: Long,
    val telegramConnectionId: Long?,
    val sessionToken: String,
    val visitorHash: String,
    val utmSource: String = "",
    val utmMedium: String = "",
    val utmCampaign: String = "",
    val fbclid: String = "",
    val fbc: String = "",
    val fbp: String = "",
    val clientUserAgent: String = "",
    val clientIpAddress: String = "",
    val consentGranted: Boolean = false,
    val eventId: String,
    val inviteLinkUrl: String? = null,
    val inviteLinkExpiresAt: Long? = null,
    val clickedAt: Long? = null,
    val redirectedAt: Long? = null,
    val returnedWithoutRequest: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "telegram_updates",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["telegramConnectionId", "updateId"], unique = true)
    ]
)
data class TelegramUpdateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val updateId: Long,
    val telegramConnectionId: Long,
    val workspaceId: Long,
    val updateType: String,
    val rawSummarySafe: String,
    val processingStatus: String,
    val diagnosticReason: String = "",
    val receivedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "join_requests",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["pageId"]),
        Index(value = ["trackingSessionId"])
    ]
)
data class JoinRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val pageId: Long,
    val telegramConnectionId: Long,
    val trackingSessionId: Long,
    val telegramUserIdHash: String,
    val requestStatus: String = JoinRequestStatuses.RECEIVED,
    val isDuplicate: Boolean = false,
    val receivedAt: Long = System.currentTimeMillis(),
    val approvedAt: Long? = null,
    val confirmedMemberAt: Long? = null
)

@Entity(
    tableName = "meta_events",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["pageId"]),
        Index(value = ["eventId"], unique = true)
    ]
)
data class MetaEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val pageId: Long,
    val joinRequestId: Long,
    val eventId: String,
    val pixelId: String,
    val eventName: String,
    val isTestMode: Boolean,
    val eventSourceUrl: String,
    val status: String = MetaEventStatuses.QUEUED,
    val attempts: Int = 0,
    val lastHttpStatus: Int? = null,
    val lastErrorCode: String = "",
    val lastErrorSubcode: String = "",
    val lastErrorMessage: String = "",
    val lastAttemptAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
