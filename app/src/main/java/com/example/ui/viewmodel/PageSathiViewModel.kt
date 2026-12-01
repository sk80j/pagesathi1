package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppSettingsEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.DomainEntity
import com.example.data.db.EntitlementEntity
import com.example.data.db.JoinRequestEntity
import com.example.data.db.ManualPaymentEntity
import com.example.data.db.MetaEventEntity
import com.example.data.db.NotificationEntity
import com.example.data.db.PageEntity
import com.example.data.db.PageSathiDatabase
import com.example.data.db.PlanEntity
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.TelegramUpdateEntity
import com.example.data.db.TrackingSessionEntity
import com.example.data.db.UserEntity
import com.example.data.db.UserRoles
import com.example.data.db.WorkspaceEntity
import com.example.data.prefs.AppPreferences
import com.example.data.remote.MetaCapiClient
import com.example.data.remote.MetaCapiSendResult
import com.example.data.remote.TelegramApiClient
import com.example.data.repo.AnalyticsFilter
import com.example.data.repo.AnalyticsSnapshot
import com.example.data.repo.AttributionAndAnalyticsService
import com.example.data.repo.AuthAndBillingService
import com.example.data.repo.EffectiveEntitlement
import com.example.data.repo.PageCreationRequest
import com.example.data.repo.PagesAndTrackingService
import com.example.data.storage.PageFileStorage
import com.example.data.storage.StorageFileItem
import com.example.i18n.AppLang
import com.example.i18n.t
import com.example.security.CryptoManager
import com.example.security.RateLimiter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiBannerMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.currentTimeMillis()
)

@OptIn(ExperimentalCoroutinesApi::class)
class PageSathiViewModel(application: Application) : AndroidViewModel(application) {

    val db = PageSathiDatabase.getInstance(application)
    val crypto = CryptoManager(application)
    val rateLimiter = RateLimiter()
    val storage = PageFileStorage(application)
    val prefs = AppPreferences(application)
    val telegramApi = TelegramApiClient()
    val metaApi = MetaCapiClient()

    val authBilling = AuthAndBillingService(db, crypto, rateLimiter)
    val pagesTracking = PagesAndTrackingService(db, crypto, storage, authBilling, telegramApi, metaApi)
    val attribution = AttributionAndAnalyticsService(db, crypto, telegramApi, metaApi)

    private val _lang = MutableStateFlow(AppLang.HI)
    val lang: StateFlow<AppLang> = _lang.asStateFlow()

    private val _darkMode = MutableStateFlow(false)
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _isBooting = MutableStateFlow(true)
    val isBooting: StateFlow<Boolean> = _isBooting.asStateFlow()

    private val _needsFirstAdmin = MutableStateFlow(false)
    val needsFirstAdmin: StateFlow<Boolean> = _needsFirstAdmin.asStateFlow()

    private val _currentUser = MutableStateFlow<UserEntity?>(null)
    val currentUser: StateFlow<UserEntity?> = _currentUser.asStateFlow()

    private val _ownWorkspace = MutableStateFlow<WorkspaceEntity?>(null)
    private val _impersonatedWorkspace = MutableStateFlow<WorkspaceEntity?>(null)

    val isReadOnlyImpersonation: StateFlow<Boolean> = _impersonatedWorkspace.combine(_ownWorkspace) { imp, _ ->
        imp != null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val activeWorkspaceId: StateFlow<Long?> = combine(_ownWorkspace, _impersonatedWorkspace) { own, imp ->
        imp?.id ?: own?.id
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeWorkspace: StateFlow<WorkspaceEntity?> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(null) else authBilling.observeWorkspace(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val appSettings: StateFlow<AppSettingsEntity> = authBilling.settingsFlow
        .combine(flowOf(Unit)) { s, _ -> s ?: AppSettingsEntity() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettingsEntity())

    val plans: StateFlow<List<PlanEntity>> = authBilling.plansFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pages: StateFlow<List<PageEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else pagesTracking.observePages(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val telegramConnections: StateFlow<List<TelegramConnectionEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else pagesTracking.observeTelegramConnections(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val domains: StateFlow<List<DomainEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else pagesTracking.observeDomains(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workspacePayments: StateFlow<List<ManualPaymentEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else authBilling.observeWorkspacePayments(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val entitlementHistory: StateFlow<List<EntitlementEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else authBilling.observeEntitlementHistory(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<NotificationEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else authBilling.observeNotifications(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackingSessions: StateFlow<List<TrackingSessionEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else attribution.observeTrackingSessions(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val joinRequests: StateFlow<List<JoinRequestEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else attribution.observeJoinRequests(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val telegramUpdates: StateFlow<List<TelegramUpdateEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else attribution.observeTelegramUpdates(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val metaEvents: StateFlow<List<MetaEventEntity>> = activeWorkspaceId.flatMapLatest { wsId ->
        if (wsId == null) flowOf(emptyList()) else attribution.observeMetaEvents(wsId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _effectiveEntitlement = MutableStateFlow<EffectiveEntitlement?>(null)
    val effectiveEntitlement: StateFlow<EffectiveEntitlement?> = _effectiveEntitlement.asStateFlow()

    // Analytics filter + reactive snapshot
    private val _analyticsFilter = MutableStateFlow(AnalyticsFilter())
    val analyticsFilter: StateFlow<AnalyticsFilter> = _analyticsFilter.asStateFlow()

    val analyticsSnapshot: StateFlow<AnalyticsSnapshot> = combine(
        trackingSessions,
        joinRequests,
        telegramUpdates,
        metaEvents,
        _analyticsFilter
    ) { sess, reqs, upds, metas, filter ->
        attribution.computeAnalytics(sess, reqs, upds, metas, filter)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AnalyticsSnapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null, null, 0, 0, 0, 0, emptyList())
    )

    // Admin global streams (guarded by role check in UI & service)
    val allUsers: StateFlow<List<UserEntity>> = authBilling.allUsersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allWorkspaces: StateFlow<List<WorkspaceEntity>> = authBilling.allWorkspacesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allPayments: StateFlow<List<ManualPaymentEntity>> = authBilling.allPaymentsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allEntitlements: StateFlow<List<EntitlementEntity>> = authBilling.allEntitlementsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allPages: StateFlow<List<PageEntity>> = pagesTracking.observeAllPages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allTelegramConnections: StateFlow<List<TelegramConnectionEntity>> = pagesTracking.observeAllTelegramConnections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allDomains: StateFlow<List<DomainEntity>> = pagesTracking.observeAllDomains()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allMetaEvents: StateFlow<List<MetaEventEntity>> = attribution.observeAllMetaEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allTelegramUpdates: StateFlow<List<TelegramUpdateEntity>> = attribution.observeAllTelegramUpdates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs: StateFlow<List<AuditLogEntity>> = authBilling.auditLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _bannerMessage = MutableStateFlow<UiBannerMessage?>(null)
    val bannerMessage: StateFlow<UiBannerMessage?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastMetaTestResult = MutableStateFlow<MetaCapiSendResult?>(null)
    val lastMetaTestResult: StateFlow<MetaCapiSendResult?> = _lastMetaTestResult.asStateFlow()

    private val _devVerificationCode = MutableStateFlow<String?>(null)
    val devVerificationCode: StateFlow<String?> = _devVerificationCode.asStateFlow()

    init {
        boot()
        // Keep effective entitlement updated whenever workspace or entitlements change
        viewModelScope.launch {
            combine(activeWorkspaceId, entitlementHistory, plans) { wsId, _, _ -> wsId }
                .collect { wsId ->
                    if (wsId != null) {
                        _effectiveEntitlement.value = authBilling.getEffectiveEntitlement(wsId)
                    } else {
                        _effectiveEntitlement.value = null
                    }
                }
        }
    }

    private fun boot() {
        viewModelScope.launch {
            _isBooting.value = true
            _lang.value = prefs.languageFlow.first()
            _darkMode.value = prefs.darkModeFlow.first()
            authBilling.ensureSeeded()
            _needsFirstAdmin.value = authBilling.needsFirstAdminSetup()
            val savedToken = prefs.sessionTokenFlow.first()
            val restored = authBilling.restoreSession(savedToken)
            if (restored.ok && restored.user != null && restored.workspace != null) {
                _currentUser.value = restored.user
                _ownWorkspace.value = restored.workspace
                _lang.value = AppLang.fromCode(restored.user.language)
            }
            _isBooting.value = false
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showMessage(hi: String, en: String, isError: Boolean = false) {
        _bannerMessage.value = UiBannerMessage(t(_lang.value, hi, en), isError)
    }

    fun showRawMessage(msg: String, isError: Boolean = false) {
        _bannerMessage.value = UiBannerMessage(msg, isError)
    }

    fun toggleLanguage() {
        val next = if (_lang.value == AppLang.HI) AppLang.EN else AppLang.HI
        _lang.value = next
        viewModelScope.launch {
            prefs.setLanguage(next)
            _currentUser.value?.let { authBilling.updateUserLanguage(it.id, next.code) }
        }
    }

    fun toggleDarkMode() {
        val next = !_darkMode.value
        _darkMode.value = next
        viewModelScope.launch { prefs.setDarkMode(next) }
    }

    // ---- Auth Flows ----

    fun setupFirstAdmin(email: String, password: String, displayName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = authBilling.setupFirstAdmin(email, password, displayName, _lang.value.code)
            _isBusy.value = false
            if (res.ok && res.user != null && res.workspace != null) {
                prefs.setSessionToken(res.sessionToken)
                _currentUser.value = res.user
                _ownWorkspace.value = res.workspace
                _needsFirstAdmin.value = false
                showMessage("एडमिन खाता सफलतापूर्वक सेटअप हुआ!", "Administrator account initialized securely!")
            } else {
                showMessage(res.errorHi, res.errorEn, isError = true)
            }
        }
    }

    fun signUp(email: String, password: String, displayName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = authBilling.signUp(email, password, displayName, _lang.value.code)
            _isBusy.value = false
            if (res.ok && res.user != null && res.workspace != null) {
                prefs.setSessionToken(res.sessionToken)
                _currentUser.value = res.user
                _ownWorkspace.value = res.workspace
                _devVerificationCode.value = res.devCodeHint
                showMessage(
                    "खाता बन गया! ईमेल सत्यापन कोड दर्ज करें।",
                    "Account created! Complete email verification."
                )
            } else {
                showMessage(res.errorHi, res.errorEn, isError = true)
            }
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = authBilling.login(email, password)
            _isBusy.value = false
            if (res.ok && res.user != null && res.workspace != null) {
                prefs.setSessionToken(res.sessionToken)
                _currentUser.value = res.user
                _ownWorkspace.value = res.workspace
                _impersonatedWorkspace.value = null
                _lang.value = AppLang.fromCode(res.user.language)
                prefs.setLanguage(_lang.value)
                showMessage("लॉगिन सफल!", "Signed in successfully!")
            } else {
                showMessage(res.errorHi, res.errorEn, isError = true)
            }
        }
    }

    fun verifyEmail(code: String) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            val res = authBilling.verifyEmail(user.id, code)
            res.onSuccess {
                _currentUser.value = it
                _devVerificationCode.value = null
                showMessage("ईमेल सत्यापित हो गया!", "Email verified successfully!")
            }.onFailure {
                showRawMessage(it.message ?: "Verification failed", isError = true)
            }
        }
    }

    fun requestPasswordReset(email: String, onCodeReady: (String) -> Unit) {
        viewModelScope.launch {
            val res = authBilling.requestPasswordReset(email)
            res.onSuccess { hintCode ->
                onCodeReady(hintCode)
                showMessage(
                    if (hintCode.isNotBlank()) "ईमेल सेवा कॉन्फ़िगर नहीं है — रीसेट कोड: $hintCode"
                    else "पासवर्ड रीसेट कोड आपके ईमेल पर भेजा गया।",
                    if (hintCode.isNotBlank()) "Email service not configured — local reset code: $hintCode"
                    else "Password reset code sent to your email."
                )
            }.onFailure {
                showRawMessage(it.message ?: "Reset request failed", isError = true)
            }
        }
    }

    fun completePasswordReset(email: String, code: String, newPassword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val res = authBilling.completePasswordReset(email, code, newPassword)
            res.onSuccess {
                showMessage("पासवर्ड अपडेट हो गया। कृपया लॉगिन करें।", "Password updated. Please sign in.")
                onSuccess()
            }.onFailure {
                showRawMessage(it.message ?: "Password reset failed", isError = true)
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            val tok = prefs.sessionTokenFlow.first()
            authBilling.logout(tok)
            prefs.setSessionToken(null)
            _currentUser.value = null
            _ownWorkspace.value = null
            _impersonatedWorkspace.value = null
        }
    }

    private fun blockIfReadOnlyImpersonation(): Boolean {
        if (_impersonatedWorkspace.value != null) {
            showMessage(
                "रीड-ओनली 'View as User' मोड सक्रिय है — बदलाव अक्षम हैं।",
                "Read-only 'View as User' mode is active — edits are disabled.",
                isError = true
            )
            return true
        }
        return false
    }

    // ---- Pages & Visual Builder & HTML File Manager ----

    fun createPage(req: PageCreationRequest, onCreated: (PageEntity) -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = pagesTracking.createPage(user, wsId, req)
            _isBusy.value = false
            res.onSuccess { page ->
                if (!page.linkGenerationError.isNullOrBlank()) {
                    showRawMessage(page.linkGenerationError, isError = false)
                } else {
                    showMessage("पेज सफलतापूर्वक बन गया!", "Landing page created!")
                }
                onCreated(page)
            }.onFailure {
                showRawMessage(it.message ?: "Could not create page", isError = true)
            }
        }
    }

    fun savePageDraft(page: PageEntity, newMetaCapiToken: String? = null) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = pagesTracking.savePageDraft(user, wsId, page, newMetaCapiToken)
            res.onSuccess {
                showMessage("ड्राफ़्ट सहेजा गया (लाइव बदलाव के लिए Publish करें)।", "Draft saved (publish to push live).")
            }.onFailure {
                showRawMessage(it.message ?: "Save failed", isError = true)
            }
        }
    }

    fun publishPage(pageId: Long) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = pagesTracking.publishPage(user, wsId, pageId)
            res.onSuccess {
                showMessage("पेज प्रकाशित हो गया!", "Page published successfully!")
            }.onFailure {
                showRawMessage(it.message ?: "Publish failed", isError = true)
            }
        }
    }

    fun unpublishPage(pageId: Long) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.unpublishPage(user, wsId, pageId)
                .onSuccess { showMessage("पेज अनपब्लिश किया गया।", "Page unpublished.") }
                .onFailure { showRawMessage(it.message ?: "Error", isError = true) }
        }
    }

    fun duplicatePage(pageId: Long) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.duplicatePage(user, wsId, pageId)
                .onSuccess { showMessage("पेज की कॉपी बन गई।", "Page duplicated.") }
                .onFailure { showRawMessage(it.message ?: "Duplicate failed", isError = true) }
        }
    }

    fun deletePage(pageId: Long, onDeleted: () -> Unit = {}) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.deletePage(user, wsId, pageId)
                .onSuccess {
                    showMessage("पेज हटा दिया गया।", "Page deleted.")
                    onDeleted()
                }
                .onFailure { showRawMessage(it.message ?: "Delete failed", isError = true) }
        }
    }

    fun moveSmartTrackingSlot(fromPageId: Long, toPageId: Long, telegramConnId: Long?) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.moveSmartTrackingSlot(user, wsId, fromPageId, toPageId, telegramConnId)
                .onSuccess {
                    showMessage(
                        "Smart Tracking स्लॉट सुरक्षित रूप से स्थानांतरित हो गया!",
                        "Smart Tracking slot moved cleanly without exceeding plan limit!"
                    )
                }
                .onFailure { showRawMessage(it.message ?: "Slot transfer failed", isError = true) }
        }
    }

    fun regenerateSmartLink(pageId: Long) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.regenerateSmartTrackingLink(user, wsId, pageId)
                .onSuccess { showMessage("नया Smart Tracking लिंक तैयार हो गया!", "Smart Tracking link regenerated!") }
                .onFailure { showRawMessage(it.message ?: "Regeneration failed", isError = true) }
        }
    }

    // ---- HTML File Manager Operations ----

    suspend fun listHtmlFiles(pageId: Long): List<StorageFileItem> {
        val wsId = activeWorkspaceId.value ?: return emptyList()
        return withContext(Dispatchers.IO) { storage.listFiles(wsId, pageId) }
    }

    suspend fun readHtmlFileText(pageId: Long, relPath: String): String {
        val wsId = activeWorkspaceId.value ?: return ""
        return withContext(Dispatchers.IO) { storage.readFileText(wsId, pageId, relPath).orEmpty() }
    }

    fun saveHtmlFile(pageId: Long, relPath: String, content: String, onSaved: () -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                storage.writeFile(wsId, pageId, relPath, content.toByteArray(Charsets.UTF_8)).also {
                    if (it.isSuccess) pagesTracking.syncAssetIndexFromDisk(wsId, pageId, isPublished = false)
                }
            }
            res.onSuccess {
                showMessage("फ़ाइल सहेजी गई: $relPath", "Saved file: $relPath")
                onSaved()
            }.onFailure { showRawMessage(it.message ?: "Save failed", isError = true) }
        }
    }

    fun uploadFileFromUri(pageId: Long, uri: Uri, targetRelPath: String, onDone: () -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalArgumentException("Could not read selected file.")
                    if (targetRelPath.lowercase().endsWith(".zip")) {
                        storage.importZip(wsId, pageId, bytes.inputStream()).getOrThrow()
                    } else {
                        storage.writeFile(wsId, pageId, targetRelPath, bytes).getOrThrow()
                    }
                    pagesTracking.syncAssetIndexFromDisk(wsId, pageId, isPublished = false)
                }
            }
            res.onSuccess {
                showMessage("अपलोड सफल रहा!", "Upload completed!")
                onDone()
            }.onFailure { showRawMessage(it.message ?: "Upload failed", isError = true) }
        }
    }

    fun createHtmlFolder(pageId: Long, folderPath: String, onDone: () -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                storage.createFolder(wsId, pageId, folderPath).also {
                    if (it.isSuccess) pagesTracking.syncAssetIndexFromDisk(wsId, pageId, isPublished = false)
                }
            }
            res.onSuccess { onDone() }.onFailure { showRawMessage(it.message ?: "Folder error", isError = true) }
        }
    }

    fun renameHtmlPath(pageId: Long, oldPath: String, newPath: String, onDone: () -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                storage.renamePath(wsId, pageId, oldPath, newPath).also {
                    if (it.isSuccess) pagesTracking.syncAssetIndexFromDisk(wsId, pageId, isPublished = false)
                }
            }
            res.onSuccess {
                showMessage("नाम बदला गया: $newPath", "Renamed to: $newPath")
                onDone()
            }.onFailure { showRawMessage(it.message ?: "Rename failed", isError = true) }
        }
    }

    fun deleteHtmlPath(pageId: Long, relPath: String, onDone: () -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                storage.deletePath(wsId, pageId, relPath)
                pagesTracking.syncAssetIndexFromDisk(wsId, pageId, isPublished = false)
            }
            showMessage("फ़ाइल हटाई गई: $relPath", "Deleted: $relPath")
            onDone()
        }
    }

    fun exportBytesToUri(uri: Uri, bytes: ByteArray, successHi: String, successEn: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }.isSuccess
            }
            if (ok) showMessage(successHi, successEn)
            else showMessage("फ़ाइल डाउनलोड विफल।", "File export failed.", isError = true)
        }
    }

    // ---- Telegram, Meta, Domains ----

    fun saveTelegramConnection(
        existingId: Long?,
        name: String,
        botToken: String,
        chatId: String,
        webhookBaseUrl: String,
        dedupEnabled: Boolean,
        dedupWindowMinutes: Int,
        autoApprove: Boolean,
        onSaved: () -> Unit = {}
    ) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.saveTelegramConnection(
                user, wsId, existingId, name, botToken, chatId, webhookBaseUrl, dedupEnabled, dedupWindowMinutes, autoApprove
            ).onSuccess {
                showMessage("Telegram कनेक्शन सहेजा गया। अब कनेक्शन टेस्ट चलाएं।", "Telegram connection saved. Run Connection Test next.")
                onSaved()
            }.onFailure { showRawMessage(it.message ?: "Save failed", isError = true) }
        }
    }

    fun testTelegramConnection(connId: Long) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = pagesTracking.testTelegramConnection(user, wsId, connId)
            _isBusy.value = false
            res.onSuccess { check ->
                if (check.ok) {
                    showMessage(
                        "सत्यापित: @${check.botUsername} एडमिन है और Invite Link अनुमति मौजूद है!",
                        "Verified: @${check.botUsername} is admin with Invite Link permission!"
                    )
                } else {
                    showRawMessage(check.errorMessage, isError = true)
                }
            }.onFailure { showRawMessage(it.message ?: "Test failed", isError = true) }
        }
    }

    fun setupTelegramWebhook(connId: Long, webhookUrl: String) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = pagesTracking.setupTelegramWebhook(user, wsId, connId, webhookUrl)
            _isBusy.value = false
            res.onSuccess { r ->
                showRawMessage(r.diagnostic, isError = !r.ok)
            }.onFailure { showRawMessage(it.message ?: "Webhook error", isError = true) }
        }
    }

    fun checkTelegramWebhook(connId: Long) {
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = pagesTracking.checkTelegramWebhookStatus(user, wsId, connId)
            _isBusy.value = false
            res.onSuccess { r ->
                val detail = if (r.lastErrorMessage.isNotBlank()) "${r.diagnostic} (${r.lastErrorMessage})" else r.diagnostic
                showRawMessage(detail, isError = !r.ok)
            }.onFailure { showRawMessage(it.message ?: "Check failed", isError = true) }
        }
    }

    fun toggleTelegramDisconnect(connId: Long, disconnect: Boolean) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.toggleTelegramDisconnect(user, wsId, connId, disconnect)
                .onSuccess {
                    showMessage(
                        if (disconnect) "Telegram डिस्कनेक्ट किया गया।" else "पुनः कनेक्ट किया गया।",
                        if (disconnect) "Telegram disconnected." else "Reconnected."
                    )
                }
        }
    }

    private fun resolveRealClientUserAgent(): String {
        val webUa = runCatching {
            android.webkit.WebSettings.getDefaultUserAgent(getApplication())
        }.getOrNull()?.takeIf { it.length >= 10 }
        return webUa
            ?: System.getProperty("http.agent")?.takeIf { it.length >= 10 }
            ?: "Mozilla/5.0 (Linux; Android ${android.os.Build.VERSION.RELEASE}) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
    }

    fun saveAndTestMeta(
        pixelId: String,
        capiToken: String,
        eventName: String,
        actionSource: String,
        testCode: String,
        testMode: Boolean,
        autoClickOff: Boolean,
        consentRequired: Boolean,
        retentionDays: Int,
        hostingBaseUrl: String,
        runTest: Boolean
    ) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            if (runTest) {
                val res = pagesTracking.testWorkspaceMetaConnection(
                    actorUser = user,
                    workspaceId = wsId,
                    pixelId = pixelId,
                    capiTokenPlain = capiToken,
                    eventName = eventName,
                    testCode = testCode,
                    testMode = testMode,
                    hostingBaseUrl = hostingBaseUrl,
                    clientUserAgent = resolveRealClientUserAgent(),
                    autoClickOff = autoClickOff,
                    consentRequired = consentRequired,
                    retentionDays = retentionDays,
                    actionSource = actionSource
                )
                _lastMetaTestResult.value = res
                val detail = listOf(res.errorCode, res.errorSubcode.takeIf { it.isNotBlank() }?.let { "sub:$it" })
                    .filterNotNull()
                    .filter { it.isNotBlank() }
                    .joinToString("/")
                showRawMessage(
                    if (res.accepted) {
                        t(
                            _lang.value,
                            "Meta टेस्ट इवेंट स्वीकृत (HTTP ${res.httpStatus}, event_id: ${res.eventId})। अब Meta Test Events में देखकर पुष्टि करें।",
                            "Meta Test Event accepted (HTTP ${res.httpStatus}, event_id: ${res.eventId}). Confirm it in Meta Test Events to mark Verified."
                        )
                    } else {
                        val msg = res.errorUserMessage.ifBlank { res.errorMessage }
                        "Meta Error ($detail): $msg"
                    },
                    isError = !res.accepted
                )
            } else {
                pagesTracking.saveWorkspaceMetaSettings(
                    user, wsId, pixelId, capiToken, eventName, testCode, testMode, autoClickOff, consentRequired, retentionDays, hostingBaseUrl, actionSource
                ).onSuccess {
                    showMessage("Meta सेटिंग्स सहेजी गईं।", "Meta settings saved.")
                }.onFailure { showRawMessage(it.message ?: "Save failed", isError = true) }
            }
            _isBusy.value = false
        }
    }

    fun confirmMetaTestEventVerified() {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.confirmMetaTestEventVerified(user, wsId)
                .onSuccess {
                    showMessage(
                        "Meta Test Events सत्यापित — कनेक्शन अब सफल (Verified) के रूप में चिह्नित है!",
                        "Meta Test Events confirmed — connection is now marked Verified!"
                    )
                }
                .onFailure { showRawMessage(it.message ?: "Verification required", isError = true) }
        }
    }

    fun retryMetaEvent(metaEventId: Long) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = attribution.retryMetaEvent(user, metaEventId)
            _isBusy.value = false
            res.onSuccess {
                showRawMessage("Meta status: ${it.status} ${it.lastErrorMessage}".trim(), isError = it.status != "ACCEPTED")
            }.onFailure { showRawMessage(it.message ?: "Retry failed", isError = true) }
        }
    }

    fun addDomain(pageId: Long?, hostname: String) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            pagesTracking.addCustomDomain(user, wsId, pageId, hostname)
                .onSuccess { showMessage("डोमेन जोड़ा गया। DNS रिकॉर्ड सेट करें।", "Domain added. Configure DNS records next.") }
                .onFailure { showRawMessage(it.message ?: "Invalid domain", isError = true) }
        }
    }

    fun checkDomainDns(domainId: Long) {
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) { pagesTracking.checkCustomDomainDns(user, wsId, domainId) }
            _isBusy.value = false
            res.onSuccess { showRawMessage(it.lastDiagnostic, isError = it.verificationStatus == "FAILED") }
                .onFailure { showRawMessage(it.message ?: "DNS check error", isError = true) }
        }
    }

    fun deleteDomain(domainId: Long) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch { pagesTracking.deleteCustomDomain(user, wsId, domainId) }
    }

    // ---- Billing (Manual UPI) ----

    fun submitManualPayment(planId: Long, refNote: String, utr: String, proofUri: String?, onSubmitted: () -> Unit) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val res = authBilling.submitManualUpiPayment(user, wsId, planId, refNote, utr, proofUri)
            res.onSuccess {
                showMessage(
                    "भुगतान सबमिट हुआ (लंबित)। एडमिन सत्यापन के बाद प्लान सक्रिय होगा।",
                    "Payment submitted (Pending). Plan activates only after admin approval."
                )
                onSubmitted()
            }.onFailure { showRawMessage(it.message ?: "Submission failed", isError = true) }
        }
    }

    // ---- Analytics & Notifications ----

    fun updateAnalyticsFilter(filter: AnalyticsFilter) {
        _analyticsFilter.value = filter
    }

    fun markNotificationsRead() {
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch { authBilling.markNotificationsRead(wsId) }
    }

    fun purgeOldData(days: Int) {
        if (blockIfReadOnlyImpersonation()) return
        val user = _currentUser.value ?: return
        val wsId = activeWorkspaceId.value ?: return
        viewModelScope.launch {
            val count = authBilling.purgeOldTrackingData(user, wsId, days)
            showMessage("$count पुराने ट्रैकिंग रिकॉर्ड हटाए गए।", "Purged $count old tracking session records.")
        }
    }

    // ---- Admin Panel Actions (Server-Side Role Enforced) ----

    fun isCurrentUserAdmin(): Boolean = _currentUser.value?.role == UserRoles.ADMIN
    fun isCurrentUserSupportOrAdmin(): Boolean =
        _currentUser.value?.role == UserRoles.ADMIN || _currentUser.value?.role == UserRoles.SUPPORT

    fun adminApprovePayment(paymentId: Long) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminApprovePayment(user, paymentId) }
                .onSuccess { r ->
                    r.onSuccess { showMessage("भुगतान स्वीकृत और प्लान सक्रिय!", "Payment approved & plan activated once!") }
                        .onFailure { showRawMessage(it.message ?: "Approval blocked", isError = true) }
                }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminRejectPayment(paymentId: Long, reason: String) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminRejectPayment(user, paymentId, reason) }
                .onSuccess { r ->
                    r.onSuccess { showMessage("भुगतान अस्वीकृत किया गया।", "Payment rejected.") }
                        .onFailure { showRawMessage(it.message ?: "Error", isError = true) }
                }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminGrantPlan(workspaceId: Long, planId: Long, durationDays: Int?, customPages: Int?, customSlots: Int?, reason: String) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminGrantPlanAccess(user, workspaceId, planId, durationDays, customPages, customSlots, reason) }
                .onSuccess { r ->
                    r.onSuccess { showMessage("एक्सेस सफलतापूर्वक दिया गया!", "Custom plan access granted & audited!") }
                        .onFailure { showRawMessage(it.message ?: "Error", isError = true) }
                }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminRevokeAccess(workspaceId: Long, reason: String) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminRevokeAccess(user, workspaceId, reason) }
                .onSuccess { showMessage("एक्सेस रद्द किया गया।", "Workspace access revoked.") }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminSavePlan(plan: PlanEntity) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminSavePlan(user, plan) }
                .onSuccess { r ->
                    r.onSuccess { showMessage("प्लान सहेजा गया।", "Plan saved & logged.") }
                        .onFailure { showRawMessage(it.message ?: "Error", isError = true) }
                }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminToggleSuspend(targetUserId: Long, suspend: Boolean) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminToggleUserSuspension(user, targetUserId, suspend) }
                .onSuccess { r ->
                    r.onSuccess { showMessage("खाता स्थिति अपडेट हुई।", "User account status updated.") }
                        .onFailure { showRawMessage(it.message ?: "Error", isError = true) }
                }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminChangeRole(targetUserId: Long, newRole: String) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminChangeUserRole(user, targetUserId, newRole) }
                .onSuccess { r ->
                    r.onSuccess { showMessage("रोल अपडेट हुआ: $newRole", "Role updated to $newRole") }
                        .onFailure { showRawMessage(it.message ?: "Error", isError = true) }
                }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun adminSaveSettings(settings: AppSettingsEntity) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching { authBilling.adminSaveSettings(user, settings) }
                .onSuccess { showMessage("प्लेटफ़ॉर्म और UPI सेटिंग्स सहेजी गईं!", "Platform & UPI settings saved!") }
                .onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun enterReadOnlyViewAsUser(targetWorkspace: WorkspaceEntity) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            runCatching {
                authBilling.logReadOnlyImpersonation(user, targetWorkspace.id)
                _impersonatedWorkspace.value = targetWorkspace
                showMessage(
                    "रीड-ओनली व्यू सक्रिय: ${targetWorkspace.name}",
                    "Read-only View as User active: ${targetWorkspace.name}"
                )
            }.onFailure { showRawMessage(it.message ?: "Forbidden", isError = true) }
        }
    }

    fun exitReadOnlyViewAsUser() {
        _impersonatedWorkspace.value = null
        showMessage("अपने खाते पर वापस लौट आए।", "Returned to your own workspace.")
    }
}
