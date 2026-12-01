package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object UserRoles {
    const val USER = "USER"
    const val SUPPORT = "SUPPORT"
    const val ADMIN = "ADMIN"
}

object EntitlementStatus {
    const val ACTIVE = "ACTIVE"
    const val EXPIRED = "EXPIRED"
    const val REVOKED = "REVOKED"
}

object PaymentStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val email: String,
    val passwordHash: String,
    val displayName: String,
    val role: String = UserRoles.USER,
    val emailVerified: Boolean = false,
    val verificationCodeHash: String = "",
    val resetCodeHash: String = "",
    val resetExpiresAt: Long = 0L,
    val suspended: Boolean = false,
    val language: String = "hi",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "workspaces",
    indices = [Index(value = ["ownerUserId"], unique = true)]
)
data class WorkspaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUserId: Long,
    val name: String,
    val defaultMetaPixelId: String = "",
    val defaultMetaCapiTokenEnc: String = "",
    val defaultMetaCapiTokenMask: String = "",
    val defaultMetaEventName: String = "Subscribe",
    val defaultMetaActionSource: String = "website",
    val defaultMetaTestCode: String = "",
    val defaultMetaTestMode: Boolean = true,
    val defaultMetaAutoClickOff: Boolean = true,
    val attributionConsentRequired: Boolean = true,
    val attributionRetentionDays: Int = 30,
    val hostingBaseUrl: String = "",
    val metaConnectionStatus: String = "SETUP_REQUIRED", // SETUP_REQUIRED, TEST_SENT_AWAITING_CONFIRMATION, VERIFIED, ERROR
    val metaLastTestEventId: String = "",
    val metaLastTestTraceId: String = "",
    val metaVerifiedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val token: String,
    val userId: Long,
    val workspaceId: Long,
    val expiresAt: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "plans",
    indices = [Index(value = ["code"], unique = true)]
)
data class PlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val nameHi: String,
    val nameEn: String,
    val descriptionHi: String,
    val descriptionEn: String,
    val priceInr: Int,
    val durationDays: Int,
    val maxPages: Int,
    val maxSmartTrackingSlots: Int,
    val analyticsDays: Int,
    val csvExportEnabled: Boolean,
    val customDomainEnabled: Boolean,
    val templatesEnabled: Boolean = true,
    val active: Boolean = true,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "entitlements",
    indices = [Index(value = ["workspaceId"])]
)
data class EntitlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val planId: Long,
    val status: String = EntitlementStatus.ACTIVE,
    val customMaxPages: Int? = null,
    val customMaxTrackingSlots: Int? = null,
    val expiresAt: Long? = null,
    val grantedByAdminId: Long? = null,
    val grantReason: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "manual_payments",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["referenceNote"], unique = true)
    ]
)
data class ManualPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val userId: Long,
    val planId: Long,
    val amountInr: Int,
    val referenceNote: String,
    val utrReference: String,
    val proofUri: String? = null,
    val status: String = PaymentStatus.PENDING,
    val rejectionReason: String? = null,
    val reviewedByAdminId: Long? = null,
    val reviewedAt: Long? = null,
    val activatedEntitlementId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notifications",
    indices = [Index(value = ["workspaceId"]), Index(value = ["userId"])]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workspaceId: Long,
    val userId: Long,
    val type: String,
    val titleHi: String,
    val titleEn: String,
    val messageHi: String,
    val messageEn: String,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["actorUserId"]), Index(value = ["targetWorkspaceId"])]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actorUserId: Long,
    val actorRole: String,
    val targetWorkspaceId: Long? = null,
    val action: String,
    val summary: String,
    val metadataSafe: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val payeeName: String = "",
    val upiVpa: String = "",
    val upiQrUri: String = "",
    val paymentInstructionsHi: String = "UPI QR स्कैन करें या UPI ऐप से भुगतान करें, फिर 12-अंकों का UTR/रेफ़रेंस नंबर सबमिट करें। एडमिन सत्यापन के बाद प्लान सक्रिय होगा।",
    val paymentInstructionsEn: String = "Scan the UPI QR or pay via UPI app, then submit your 12-digit UTR/reference ID. Your plan activates after admin verification.",
    val supportContact: String = "",
    val signupEnabled: Boolean = true,
    val maintenanceBannerHi: String = "",
    val maintenanceBannerEn: String = "",
    val brandName: String = "Page Sathi",
    val privacyTextHi: String = "हम आपकी प्राइवेसी का सम्मान करते हैं। आपके Bot Token और Meta CAPI Token एन्क्रिप्टेड रहते हैं। बिना सहमति के कोई व्यक्तिगत डेटा Meta को नहीं भेजा जाता।",
    val privacyTextEn: String = "We respect your privacy. Bot tokens and Meta CAPI tokens are stored encrypted and masked. No personal Telegram data is sent to Meta by default.",
    val dataRetentionDays: Int = 90,
    val publicHostingBaseUrl: String = "",
    val emailServiceConfigured: Boolean = false,
    val adminInitialized: Boolean = false
)
