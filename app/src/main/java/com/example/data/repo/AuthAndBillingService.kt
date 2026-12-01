package com.example.data.repo

import androidx.room.withTransaction
import com.example.data.db.AppSettingsEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.EntitlementEntity
import com.example.data.db.EntitlementStatus
import com.example.data.db.ManualPaymentEntity
import com.example.data.db.NotificationEntity
import com.example.data.db.PageSathiDatabase
import com.example.data.db.PaymentStatus
import com.example.data.db.PlanEntity
import com.example.data.db.SessionEntity
import com.example.data.db.UserEntity
import com.example.data.db.UserRoles
import com.example.data.db.WorkspaceEntity
import com.example.security.CryptoManager
import com.example.security.RateLimiter
import kotlinx.coroutines.flow.Flow

data class EffectiveEntitlement(
    val entitlement: EntitlementEntity?,
    val plan: PlanEntity,
    val isExpired: Boolean,
    val isRevoked: Boolean,
    val maxPages: Int,
    val maxSmartTrackingSlots: Int,
    val expiresAt: Long?
)

data class AuthResult(
    val ok: Boolean,
    val user: UserEntity? = null,
    val workspace: WorkspaceEntity? = null,
    val sessionToken: String? = null,
    val devCodeHint: String? = null, // Shown only when SMTP email service is not configured
    val errorHi: String = "",
    val errorEn: String = ""
)

class AuthAndBillingService(
    private val db: PageSathiDatabase,
    private val crypto: CryptoManager,
    private val rateLimiter: RateLimiter
) {
    val plansFlow: Flow<List<PlanEntity>> = db.planDao().observeAll()
    val settingsFlow: Flow<AppSettingsEntity?> = db.appSettingsDao().observe()
    val allUsersFlow: Flow<List<UserEntity>> = db.userDao().observeAllUsers()
    val allWorkspacesFlow: Flow<List<WorkspaceEntity>> = db.workspaceDao().observeAll()
    val allPaymentsFlow: Flow<List<ManualPaymentEntity>> = db.manualPaymentDao().observeAll()
    val allEntitlementsFlow: Flow<List<EntitlementEntity>> = db.entitlementDao().observeAll()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = db.auditLogDao().observeRecent()

    fun observeWorkspace(workspaceId: Long) = db.workspaceDao().observeById(workspaceId)
    fun observeLatestEntitlement(workspaceId: Long) = db.entitlementDao().observeLatestForWorkspace(workspaceId)
    fun observeEntitlementHistory(workspaceId: Long) = db.entitlementDao().observeHistoryForWorkspace(workspaceId)
    fun observeWorkspacePayments(workspaceId: Long) = db.manualPaymentDao().observeForWorkspace(workspaceId)
    fun observeNotifications(workspaceId: Long) = db.notificationDao().observeForWorkspace(workspaceId)

    suspend fun ensureSeeded() {
        val existingSettings = db.appSettingsDao().get()
        if (existingSettings == null) {
            db.appSettingsDao().upsert(AppSettingsEntity(id = 1))
        }
        if (db.planDao().findByCode("FREE") == null) {
            db.planDao().insert(
                PlanEntity(
                    code = "FREE",
                    nameHi = "फ्री प्लान",
                    nameEn = "Free Plan",
                    descriptionHi = "शुरुआती उपयोगकर्ताओं के लिए 3 लैंडिंग पेज। Smart Tracking ट्रायल एडमिन द्वारा सेट किया जा सकता है।",
                    descriptionEn = "3 landing pages to get started. Smart Tracking allowance is admin-configurable.",
                    priceInr = 0,
                    durationDays = 0,
                    maxPages = 3,
                    maxSmartTrackingSlots = 0,
                    analyticsDays = 7,
                    csvExportEnabled = false,
                    customDomainEnabled = false,
                    templatesEnabled = true,
                    active = true
                )
            )
        }
        if (db.planDao().findByCode("STARTER") == null) {
            db.planDao().insert(
                PlanEntity(
                    code = "STARTER",
                    nameHi = "स्टार्टर प्लान",
                    nameEn = "Starter Plan",
                    descriptionHi = "₹799/माह (मैनुअल UPI, कोई AutoPay नहीं) • 3 लैंडिंग पेज • 1 सक्रिय Smart Tracking पेज स्लॉट।",
                    descriptionEn = "₹799/month via manual UPI (No AutoPay) • 3 landing pages • 1 active Smart Tracking page slot.",
                    priceInr = 799,
                    durationDays = 30,
                    maxPages = 3,
                    maxSmartTrackingSlots = 1,
                    analyticsDays = 30,
                    csvExportEnabled = true,
                    customDomainEnabled = true,
                    templatesEnabled = true,
                    active = true
                )
            )
        }
    }

    suspend fun needsFirstAdminSetup(): Boolean {
        ensureSeeded()
        return db.userDao().countAdmins() == 0
    }

    /**
     * Secure first-admin bootstrap: no hardcoded password. Atomically claims ADMIN role
     * and locks itself once any admin exists.
     */
    suspend fun setupFirstAdmin(email: String, password: String, displayName: String, lang: String = "hi"): AuthResult {
        ensureSeeded()
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmail(cleanEmail)) {
            return AuthResult(false, errorHi = "मान्य ईमेल पता दर्ज करें।", errorEn = "Enter a valid email address.")
        }
        if (password.length < 8) {
            return AuthResult(false, errorHi = "एडमिन पासवर्ड कम से कम 8 अक्षरों का होना चाहिए।", errorEn = "Admin password must be at least 8 characters.")
        }
        if (db.userDao().countAdmins() > 0) {
            return AuthResult(false, errorHi = "पहला एडमिन पहले ही सेटअप हो चुका है। कृपया लॉगिन करें।", errorEn = "Initial admin is already configured. Please sign in.")
        }
        val freePlan = db.planDao().findByCode("FREE")!!
        var createdUser: UserEntity? = null
        var createdWs: WorkspaceEntity? = null
        var token = ""

        db.withTransaction {
            if (db.userDao().countAdmins() > 0) {
                throw IllegalStateException("Admin already initialized")
            }
            val userId = db.userDao().insert(
                UserEntity(
                    email = cleanEmail,
                    passwordHash = crypto.hashPassword(password),
                    displayName = displayName.trim().ifBlank { "Page Sathi Admin" },
                    role = UserRoles.ADMIN,
                    emailVerified = true,
                    language = lang
                )
            )
            val wsId = db.workspaceDao().insert(
                WorkspaceEntity(
                    ownerUserId = userId,
                    name = "${displayName.trim().ifBlank { "Admin" }} Workspace"
                )
            )
            db.entitlementDao().insert(
                EntitlementEntity(
                    workspaceId = wsId,
                    planId = freePlan.id,
                    status = EntitlementStatus.ACTIVE,
                    expiresAt = null
                )
            )
            token = crypto.generateSecureToken(32)
            db.sessionDao().insert(
                SessionEntity(
                    token = token,
                    userId = userId,
                    workspaceId = wsId,
                    expiresAt = System.currentTimeMillis() + 14L * 86_400_000L
                )
            )
            val currentSettings = db.appSettingsDao().get() ?: AppSettingsEntity()
            db.appSettingsDao().upsert(currentSettings.copy(adminInitialized = true))
            db.auditLogDao().insert(
                AuditLogEntity(
                    actorUserId = userId,
                    actorRole = UserRoles.ADMIN,
                    targetWorkspaceId = wsId,
                    action = "FIRST_ADMIN_SETUP",
                    summary = "Initial administrator account initialized securely."
                )
            )
            createdUser = db.userDao().findById(userId)
            createdWs = db.workspaceDao().findById(wsId)
        }
        return AuthResult(true, createdUser, createdWs, token)
    }

    suspend fun signUp(email: String, password: String, displayName: String, lang: String = "hi"): AuthResult {
        ensureSeeded()
        val settings = db.appSettingsDao().get() ?: AppSettingsEntity()
        if (!settings.signupEnabled) {
            return AuthResult(false, errorHi = "नया साइन-अप अस्थायी रूप से बंद है।", errorEn = "New signups are temporarily disabled by admin.")
        }
        if (!rateLimiter.allow("signup", maxRequests = 8, windowMs = 60_000L)) {
            return AuthResult(false, errorHi = "बहुत अधिक प्रयास। कृपया 1 मिनट बाद पुनः प्रयास करें।", errorEn = "Too many attempts. Please try again in 1 minute.")
        }
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmail(cleanEmail)) {
            return AuthResult(false, errorHi = "कृपया सही ईमेल पता दर्ज करें।", errorEn = "Please enter a valid email address.")
        }
        if (password.length < 8) {
            return AuthResult(false, errorHi = "पासवर्ड कम से कम 8 अक्षरों का होना चाहिए।", errorEn = "Password must be at least 8 characters.")
        }
        if (db.userDao().findByEmail(cleanEmail) != null) {
            return AuthResult(false, errorHi = "यह ईमेल पहले से पंजीकृत है।", errorEn = "This email is already registered.")
        }

        val freePlan = db.planDao().findByCode("FREE")!!
        val verifyCode = crypto.generateShortCode(6)
        var user: UserEntity? = null
        var ws: WorkspaceEntity? = null
        var sessionToken = ""

        db.withTransaction {
            val userId = db.userDao().insert(
                UserEntity(
                    email = cleanEmail,
                    passwordHash = crypto.hashPassword(password),
                    displayName = displayName.trim().ifBlank { cleanEmail.substringBefore("@") },
                    role = UserRoles.USER,
                    emailVerified = false,
                    verificationCodeHash = crypto.sha256Hex(verifyCode),
                    language = lang
                )
            )
            val wsId = db.workspaceDao().insert(
                WorkspaceEntity(
                    ownerUserId = userId,
                    name = "${displayName.trim().ifBlank { "My" }} Workspace"
                )
            )
            db.entitlementDao().insert(
                EntitlementEntity(
                    workspaceId = wsId,
                    planId = freePlan.id,
                    status = EntitlementStatus.ACTIVE,
                    expiresAt = null
                )
            )
            sessionToken = crypto.generateSecureToken(32)
            db.sessionDao().insert(
                SessionEntity(
                    token = sessionToken,
                    userId = userId,
                    workspaceId = wsId,
                    expiresAt = System.currentTimeMillis() + 14L * 86_400_000L
                )
            )
            db.notificationDao().insert(
                NotificationEntity(
                    workspaceId = wsId,
                    userId = userId,
                    type = "WELCOME",
                    titleHi = "Page Sathi में स्वागत है!",
                    titleEn = "Welcome to Page Sathi!",
                    messageHi = "अपना पहला पेज बनाएं और Telegram बॉट जोड़ें।",
                    messageEn = "Create your first landing page and connect a Telegram bot."
                )
            )
            db.auditLogDao().insert(
                AuditLogEntity(
                    actorUserId = userId,
                    actorRole = UserRoles.USER,
                    targetWorkspaceId = wsId,
                    action = "USER_SIGNUP",
                    summary = "New workspace created for $cleanEmail"
                )
            )
            user = db.userDao().findById(userId)
            ws = db.workspaceDao().findById(wsId)
        }
        val codeHint = if (!settings.emailServiceConfigured) verifyCode else null
        return AuthResult(true, user, ws, sessionToken, devCodeHint = codeHint)
    }

    suspend fun login(email: String, password: String): AuthResult {
        ensureSeeded()
        val cleanEmail = email.trim().lowercase()
        if (!rateLimiter.allow("login:$cleanEmail", maxRequests = 10, windowMs = 60_000L)) {
            return AuthResult(false, errorHi = "बहुत अधिक लॉगिन प्रयास। कृपया थोड़ी देर बाद प्रयास करें।", errorEn = "Too many login attempts. Please wait a minute.")
        }
        val user = db.userDao().findByEmail(cleanEmail)
            ?: return AuthResult(false, errorHi = "ईमेल या पासवर्ड गलत है।", errorEn = "Invalid email or password.")
        if (user.suspended) {
            return AuthResult(false, errorHi = "आपका खाता निलंबित है। कृपया सपोर्ट से संपर्क करें।", errorEn = "Your account is suspended. Please contact support.")
        }
        if (!crypto.verifyPassword(password, user.passwordHash)) {
            return AuthResult(false, errorHi = "ईमेल या पासवर्ड गलत है।", errorEn = "Invalid email or password.")
        }
        val ws = db.workspaceDao().findByOwner(user.id)
            ?: return AuthResult(false, errorHi = "वर्कस्पेस नहीं मिला।", errorEn = "Workspace not found.")
        val token = crypto.generateSecureToken(32)
        db.sessionDao().insert(
            SessionEntity(
                token = token,
                userId = user.id,
                workspaceId = ws.id,
                expiresAt = System.currentTimeMillis() + 14L * 86_400_000L
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = user.id,
                actorRole = user.role,
                targetWorkspaceId = ws.id,
                action = "USER_LOGIN",
                summary = "User signed in: ${user.email}"
            )
        )
        return AuthResult(true, user, ws, token)
    }

    suspend fun restoreSession(token: String?): AuthResult {
        ensureSeeded()
        if (token.isNullOrBlank()) return AuthResult(false)
        val session = db.sessionDao().findByToken(token) ?: return AuthResult(false)
        if (session.expiresAt < System.currentTimeMillis()) {
            db.sessionDao().deleteByToken(token)
            return AuthResult(false)
        }
        val user = db.userDao().findById(session.userId) ?: return AuthResult(false)
        if (user.suspended) return AuthResult(false)
        val ws = db.workspaceDao().findById(session.workspaceId) ?: return AuthResult(false)
        return AuthResult(true, user, ws, token)
    }

    suspend fun logout(token: String?) {
        if (!token.isNullOrBlank()) {
            db.sessionDao().deleteByToken(token)
        }
    }

    suspend fun verifyEmail(userId: Long, code: String): Result<UserEntity> {
        val user = db.userDao().findById(userId)
            ?: return Result.failure(IllegalArgumentException("User not found"))
        if (user.emailVerified) return Result.success(user)
        if (crypto.sha256Hex(code.trim()) != user.verificationCodeHash) {
            return Result.failure(IllegalArgumentException("Verification code does not match."))
        }
        val updated = user.copy(emailVerified = true, verificationCodeHash = "")
        db.userDao().update(updated)
        return Result.success(updated)
    }

    suspend fun requestPasswordReset(email: String): Result<String> {
        val cleanEmail = email.trim().lowercase()
        if (!rateLimiter.allow("reset:$cleanEmail", maxRequests = 5, windowMs = 120_000L)) {
            return Result.failure(IllegalStateException("Too many reset requests. Try again shortly."))
        }
        val user = db.userDao().findByEmail(cleanEmail)
            ?: return Result.failure(IllegalArgumentException("No account found for this email."))
        val code = crypto.generateShortCode(6)
        db.userDao().update(
            user.copy(
                resetCodeHash = crypto.sha256Hex(code),
                resetExpiresAt = System.currentTimeMillis() + 15L * 60_000L
            )
        )
        val settings = db.appSettingsDao().get() ?: AppSettingsEntity()
        return Result.success(
            if (settings.emailServiceConfigured) "" else code
        )
    }

    suspend fun completePasswordReset(email: String, code: String, newPassword: String): Result<Unit> {
        if (newPassword.length < 8) {
            return Result.failure(IllegalArgumentException("New password must be at least 8 characters."))
        }
        val user = db.userDao().findByEmail(email.trim().lowercase())
            ?: return Result.failure(IllegalArgumentException("Account not found."))
        if (user.resetExpiresAt < System.currentTimeMillis() || user.resetCodeHash.isBlank()) {
            return Result.failure(IllegalArgumentException("Reset code has expired. Request a new code."))
        }
        if (crypto.sha256Hex(code.trim()) != user.resetCodeHash) {
            return Result.failure(IllegalArgumentException("Invalid reset code."))
        }
        db.userDao().update(
            user.copy(
                passwordHash = crypto.hashPassword(newPassword),
                resetCodeHash = "",
                resetExpiresAt = 0L
            )
        )
        db.sessionDao().deleteByUser(user.id)
        return Result.success(Unit)
    }

    suspend fun updateUserLanguage(userId: Long, langCode: String) {
        db.userDao().updateLanguage(userId, langCode)
    }

    suspend fun getEffectiveEntitlement(workspaceId: Long): EffectiveEntitlement {
        ensureSeeded()
        val freePlan = db.planDao().findByCode("FREE")!!
        val latest = db.entitlementDao().findLatestForWorkspace(workspaceId)
            ?: return EffectiveEntitlement(null, freePlan, false, false, freePlan.maxPages, freePlan.maxSmartTrackingSlots, null)
        val plan = db.planDao().findById(latest.planId) ?: freePlan
        val now = System.currentTimeMillis()
        val isRevoked = latest.status == EntitlementStatus.REVOKED
        val isExpired = latest.status == EntitlementStatus.EXPIRED ||
            (latest.expiresAt != null && latest.expiresAt < now)
        if (isExpired || isRevoked) {
            // When a plan expires, keep pages/data intact and fall back to Free limits for paid slots.
            return EffectiveEntitlement(
                entitlement = latest,
                plan = plan,
                isExpired = isExpired,
                isRevoked = isRevoked,
                maxPages = freePlan.maxPages,
                maxSmartTrackingSlots = freePlan.maxSmartTrackingSlots,
                expiresAt = latest.expiresAt
            )
        }
        return EffectiveEntitlement(
            entitlement = latest,
            plan = plan,
            isExpired = false,
            isRevoked = false,
            maxPages = latest.customMaxPages ?: plan.maxPages,
            maxSmartTrackingSlots = latest.customMaxTrackingSlots ?: plan.maxSmartTrackingSlots,
            expiresAt = latest.expiresAt
        )
    }

    /**
     * Submits a manual UPI payment. Always stays PENDING — NEVER activates plan automatically.
     */
    suspend fun submitManualUpiPayment(
        actorUser: UserEntity,
        workspaceId: Long,
        planId: Long,
        referenceNote: String,
        utrReference: String,
        proofUri: String?
    ): Result<ManualPaymentEntity> {
        val ws = db.workspaceDao().findById(workspaceId)
            ?: return Result.failure(IllegalArgumentException("Workspace not found."))
        if (ws.ownerUserId != actorUser.id) {
            return Result.failure(SecurityException("Workspace ownership violation."))
        }
        val plan = db.planDao().findById(planId)
            ?: return Result.failure(IllegalArgumentException("Selected plan not found."))
        if (!plan.active || plan.archived || plan.priceInr <= 0) {
            return Result.failure(IllegalArgumentException("Selected plan is not purchasable via manual UPI."))
        }
        val cleanUtr = utrReference.trim()
        if (cleanUtr.length < 6 || !cleanUtr.all { it.isLetterOrDigit() || it == '-' }) {
            return Result.failure(IllegalArgumentException("Enter a valid UPI UTR / transaction reference ID (min 6 alphanumeric characters)."))
        }
        if (db.manualPaymentDao().findNonRejectedByUtr(cleanUtr) != null) {
            return Result.failure(IllegalStateException("This UTR / reference ID has already been submitted. Duplicate submissions are blocked."))
        }

        val settings = db.appSettingsDao().get() ?: AppSettingsEntity()
        if (settings.upiVpa.isBlank()) {
            return Result.failure(IllegalStateException("Setup required: Admin has not configured UPI VPA yet."))
        }

        val entity = ManualPaymentEntity(
            workspaceId = workspaceId,
            userId = actorUser.id,
            planId = plan.id,
            amountInr = plan.priceInr,
            referenceNote = referenceNote.ifBlank { "PS-${workspaceId}-${crypto.generateShortCode(6)}" },
            utrReference = cleanUtr,
            proofUri = proofUri,
            status = PaymentStatus.PENDING
        )
        val id = db.manualPaymentDao().insert(entity)
        val saved = entity.copy(id = id)

        db.notificationDao().insert(
            NotificationEntity(
                workspaceId = workspaceId,
                userId = actorUser.id,
                type = "PAYMENT_SUBMITTED",
                titleHi = "भुगतान सबमिट हुआ (लंबित)",
                titleEn = "Payment Submitted (Pending)",
                messageHi = "UTR $cleanUtr प्राप्त हुआ। एडमिन सत्यापन के बाद ${plan.nameHi} सक्रिय होगा।",
                messageEn = "UTR $cleanUtr received. ${plan.nameEn} activates only after admin approval."
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "PAYMENT_SUBMITTED",
                summary = "Manual UPI payment ₹${plan.priceInr} submitted (UTR: $cleanUtr, status: PENDING)"
            )
        )
        return Result.success(saved)
    }

    /**
     * Server-side RBAC protected, strictly idempotent manual payment approval.
     * Prevents duplicate approval & duplicate entitlement activation.
     */
    suspend fun adminApprovePayment(adminUser: UserEntity, paymentId: Long): Result<EntitlementEntity> {
        requireAdmin(adminUser)
        var activated: EntitlementEntity? = null
        db.withTransaction {
            val payment = db.manualPaymentDao().findById(paymentId)
                ?: throw IllegalArgumentException("Payment record not found.")
            if (payment.status == PaymentStatus.APPROVED || payment.activatedEntitlementId != null) {
                throw IllegalStateException("Payment is already approved and activated (idempotent guard).")
            }
            if (payment.status == PaymentStatus.REJECTED) {
                throw IllegalStateException("Rejected payment cannot be approved. Ask user to submit a new reference.")
            }
            val plan = db.planDao().findById(payment.planId)
                ?: throw IllegalStateException("Plan not found.")
            val now = System.currentTimeMillis()
            val expiresAt = if (plan.durationDays > 0) now + plan.durationDays * 86_400_000L else null

            val entId = db.entitlementDao().insert(
                EntitlementEntity(
                    workspaceId = payment.workspaceId,
                    planId = plan.id,
                    status = EntitlementStatus.ACTIVE,
                    expiresAt = expiresAt,
                    grantedByAdminId = adminUser.id,
                    grantReason = "Approved Manual UPI UTR ${payment.utrReference}",
                    updatedAt = now
                )
            )
            db.manualPaymentDao().update(
                payment.copy(
                    status = PaymentStatus.APPROVED,
                    reviewedByAdminId = adminUser.id,
                    reviewedAt = now,
                    activatedEntitlementId = entId
                )
            )
            db.notificationDao().insert(
                NotificationEntity(
                    workspaceId = payment.workspaceId,
                    userId = payment.userId,
                    type = "PAYMENT_APPROVED",
                    titleHi = "भुगतान स्वीकृत — प्लान सक्रिय!",
                    titleEn = "Payment Approved — Plan Active!",
                    messageHi = "${plan.nameHi} (${plan.durationDays} दिन) सक्रिय हो गया है। अब आप ${plan.maxSmartTrackingSlots} Smart Tracking स्लॉट उपयोग कर सकते हैं।",
                    messageEn = "${plan.nameEn} (${plan.durationDays} days) is now active with ${plan.maxSmartTrackingSlots} Smart Tracking slot(s)."
                )
            )
            db.auditLogDao().insert(
                AuditLogEntity(
                    actorUserId = adminUser.id,
                    actorRole = adminUser.role,
                    targetWorkspaceId = payment.workspaceId,
                    action = "PAYMENT_APPROVED",
                    summary = "Approved manual UPI payment #$paymentId (UTR ${payment.utrReference}) -> activated ${plan.code} entitlement #$entId"
                )
            )
            activated = db.entitlementDao().findLatestForWorkspace(payment.workspaceId)
        }
        return Result.success(activated!!)
    }

    suspend fun adminRejectPayment(adminUser: UserEntity, paymentId: Long, reason: String): Result<Unit> {
        requireAdmin(adminUser)
        val cleanReason = reason.trim()
        if (cleanReason.length < 4) {
            return Result.failure(IllegalArgumentException("Please provide a clear rejection reason."))
        }
        val payment = db.manualPaymentDao().findById(paymentId)
            ?: return Result.failure(IllegalArgumentException("Payment not found."))
        if (payment.status != PaymentStatus.PENDING) {
            return Result.failure(IllegalStateException("Only Pending payments can be rejected."))
        }
        val now = System.currentTimeMillis()
        db.manualPaymentDao().update(
            payment.copy(
                status = PaymentStatus.REJECTED,
                rejectionReason = cleanReason,
                reviewedByAdminId = adminUser.id,
                reviewedAt = now
            )
        )
        db.notificationDao().insert(
            NotificationEntity(
                workspaceId = payment.workspaceId,
                userId = payment.userId,
                type = "PAYMENT_REJECTED",
                titleHi = "भुगतान अस्वीकृत",
                titleEn = "Payment Rejected",
                messageHi = "कारण: $cleanReason। सही UTR के साथ पुनः सबमिट करें या सपोर्ट से संपर्क करें।",
                messageEn = "Reason: $cleanReason. Please resubmit with a valid UTR or contact support."
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                targetWorkspaceId = payment.workspaceId,
                action = "PAYMENT_REJECTED",
                summary = "Rejected payment #$paymentId (UTR ${payment.utrReference}): $cleanReason"
            )
        )
        return Result.success(Unit)
    }

    /**
     * Admin direct grant/revoke without payment + custom limits/expiry + mandatory reason + audit log.
     */
    suspend fun adminGrantPlanAccess(
        adminUser: UserEntity,
        workspaceId: Long,
        planId: Long,
        durationDays: Int?,
        customMaxPages: Int?,
        customMaxSlots: Int?,
        reason: String
    ): Result<EntitlementEntity> {
        requireAdmin(adminUser)
        val cleanReason = reason.trim().ifBlank { "Admin direct grant" }
        val ws = db.workspaceDao().findById(workspaceId)
            ?: return Result.failure(IllegalArgumentException("Workspace not found."))
        val plan = db.planDao().findById(planId)
            ?: return Result.failure(IllegalArgumentException("Plan not found."))
        val now = System.currentTimeMillis()
        val expiresAt = durationDays?.takeIf { it > 0 }?.let { now + it * 86_400_000L }
        val ent = EntitlementEntity(
            workspaceId = workspaceId,
            planId = plan.id,
            status = EntitlementStatus.ACTIVE,
            customMaxPages = customMaxPages,
            customMaxTrackingSlots = customMaxSlots,
            expiresAt = expiresAt,
            grantedByAdminId = adminUser.id,
            grantReason = cleanReason,
            updatedAt = now
        )
        val id = db.entitlementDao().insert(ent)
        db.notificationDao().insert(
            NotificationEntity(
                workspaceId = workspaceId,
                userId = ws.ownerUserId,
                type = "ADMIN_PLAN_GRANT",
                titleHi = "एडमिन द्वारा प्लान अपडेट किया गया",
                titleEn = "Plan Updated by Admin",
                messageHi = "आपको ${plan.nameHi} एक्सेस दिया गया है (${customMaxPages ?: plan.maxPages} पेज, ${customMaxSlots ?: plan.maxSmartTrackingSlots} ट्रैकिंग स्लॉट)।",
                messageEn = "You were granted ${plan.nameEn} (${customMaxPages ?: plan.maxPages} pages, ${customMaxSlots ?: plan.maxSmartTrackingSlots} tracking slots)."
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                targetWorkspaceId = workspaceId,
                action = "ADMIN_GRANT_PLAN",
                summary = "Granted ${plan.code} to workspace #$workspaceId (pages=${customMaxPages ?: plan.maxPages}, slots=${customMaxSlots ?: plan.maxSmartTrackingSlots}). Reason: $cleanReason"
            )
        )
        return Result.success(ent.copy(id = id))
    }

    suspend fun adminRevokeAccess(adminUser: UserEntity, workspaceId: Long, reason: String): Result<Unit> {
        requireAdmin(adminUser)
        val latest = db.entitlementDao().findLatestForWorkspace(workspaceId)
            ?: return Result.failure(IllegalArgumentException("No entitlement found."))
        db.entitlementDao().update(
            latest.copy(
                status = EntitlementStatus.REVOKED,
                grantReason = reason.trim().ifBlank { "Revoked by admin" },
                updatedAt = System.currentTimeMillis()
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                targetWorkspaceId = workspaceId,
                action = "ADMIN_REVOKE_PLAN",
                summary = "Revoked entitlement #${latest.id} for workspace #$workspaceId. Reason: $reason"
            )
        )
        return Result.success(Unit)
    }

    suspend fun adminSavePlan(adminUser: UserEntity, plan: PlanEntity): Result<PlanEntity> {
        requireAdmin(adminUser)
        if (plan.code.isBlank() || plan.nameEn.isBlank()) {
            return Result.failure(IllegalArgumentException("Plan code and name are required."))
        }
        val saved = if (plan.id == 0L) {
            val id = db.planDao().insert(plan.copy(code = plan.code.trim().uppercase()))
            plan.copy(id = id, code = plan.code.trim().uppercase())
        } else {
            db.planDao().update(plan)
            plan
        }
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                action = "ADMIN_PLAN_SAVED",
                summary = "Saved plan ${saved.code}: ₹${saved.priceInr}, pages=${saved.maxPages}, slots=${saved.maxSmartTrackingSlots}, active=${saved.active}, archived=${saved.archived}"
            )
        )
        return Result.success(saved)
    }

    suspend fun adminToggleUserSuspension(adminUser: UserEntity, targetUserId: Long, suspend: Boolean): Result<Unit> {
        requireAdmin(adminUser)
        if (adminUser.id == targetUserId) {
            return Result.failure(IllegalArgumentException("You cannot suspend your own admin account."))
        }
        val target = db.userDao().findById(targetUserId)
            ?: return Result.failure(IllegalArgumentException("User not found."))
        db.userDao().update(target.copy(suspended = suspend))
        if (suspend) db.sessionDao().deleteByUser(targetUserId)
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                action = if (suspend) "ADMIN_SUSPEND_USER" else "ADMIN_REACTIVATE_USER",
                summary = "${if (suspend) "Suspended" else "Reactivated"} user ${target.email}"
            )
        )
        return Result.success(Unit)
    }

    suspend fun adminChangeUserRole(adminUser: UserEntity, targetUserId: Long, newRole: String): Result<Unit> {
        requireAdmin(adminUser)
        if (newRole !in setOf(UserRoles.USER, UserRoles.SUPPORT, UserRoles.ADMIN)) {
            return Result.failure(IllegalArgumentException("Invalid role."))
        }
        if (adminUser.id == targetUserId && newRole != UserRoles.ADMIN) {
            return Result.failure(IllegalArgumentException("Cannot remove your own admin role."))
        }
        val target = db.userDao().findById(targetUserId)
            ?: return Result.failure(IllegalArgumentException("User not found."))
        db.userDao().update(target.copy(role = newRole))
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                action = "ADMIN_CHANGE_ROLE",
                summary = "Changed role of ${target.email} from ${target.role} to $newRole"
            )
        )
        return Result.success(Unit)
    }

    suspend fun adminSaveSettings(adminUser: UserEntity, settings: AppSettingsEntity): Result<Unit> {
        requireAdmin(adminUser)
        db.appSettingsDao().upsert(settings.copy(id = 1))
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                action = "ADMIN_UPDATE_SETTINGS",
                summary = "Updated platform UPI/settings (payee=${settings.payeeName}, signupEnabled=${settings.signupEnabled}, retention=${settings.dataRetentionDays}d)"
            )
        )
        return Result.success(Unit)
    }

    suspend fun logReadOnlyImpersonation(adminUser: UserEntity, targetWorkspaceId: Long) {
        requireSupportOrAdmin(adminUser)
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = adminUser.id,
                actorRole = adminUser.role,
                targetWorkspaceId = targetWorkspaceId,
                action = "READ_ONLY_VIEW_AS_USER",
                summary = "Opened read-only view of workspace #$targetWorkspaceId"
            )
        )
    }

    suspend fun markNotificationsRead(workspaceId: Long) {
        db.notificationDao().markAllRead(workspaceId)
    }

    suspend fun purgeOldTrackingData(actorUser: UserEntity, workspaceId: Long, retentionDays: Int): Int {
        val ws = db.workspaceDao().findById(workspaceId) ?: return 0
        if (ws.ownerUserId != actorUser.id && actorUser.role != UserRoles.ADMIN) {
            throw SecurityException("Unauthorized retention purge.")
        }
        val cutoff = System.currentTimeMillis() - retentionDays.coerceAtLeast(1) * 86_400_000L
        val deleted = db.trackingSessionDao().purgeOlderThan(workspaceId, cutoff)
        db.auditLogDao().insert(
            AuditLogEntity(
                actorUserId = actorUser.id,
                actorRole = actorUser.role,
                targetWorkspaceId = workspaceId,
                action = "DATA_RETENTION_PURGE",
                summary = "Purged $deleted tracking sessions older than $retentionDays days"
            )
        )
        return deleted
    }

    fun requireAdmin(user: UserEntity) {
        if (user.role != UserRoles.ADMIN) {
            throw SecurityException("Forbidden: Administrator role required.")
        }
    }

    fun requireSupportOrAdmin(user: UserEntity) {
        if (user.role != UserRoles.ADMIN && user.role != UserRoles.SUPPORT) {
            throw SecurityException("Forbidden: Support or Administrator role required.")
        }
    }

    private fun isValidEmail(email: String): Boolean {
        return Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(email)
    }
}
