package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.db.PageModes
import com.example.data.db.UserRoles
import com.example.i18n.AppLang
import com.example.i18n.t
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.LanguageSwitchChip
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BillingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HtmlFileManagerScreen
import com.example.ui.screens.IntegrationsScreen
import com.example.ui.screens.PagesScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.VisualBuilderScreen
import com.example.ui.theme.PageSathiTheme
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.ui.viewmodel.PageSathiViewModel

private enum class MainTab(
    val route: String,
    val labelHi: String,
    val labelEn: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "डैशबोर्ड", "Home", Icons.Filled.Dashboard),
    PAGES("pages", "पेज", "Pages", Icons.Filled.Web),
    INTEGRATIONS("integrations", "कनेक्ट", "Connect", Icons.Filled.Hub),
    ANALYTICS("analytics", "आंकड़े", "Stats", Icons.Filled.Analytics),
    BILLING("billing", "UPI", "Billing", Icons.Filled.CurrencyRupee),
    ADMIN("admin", "एडमिन", "Admin", Icons.Filled.AdminPanelSettings)
}

private sealed interface SubScreen {
    data object None : SubScreen
    data class VisualBuilder(val pageId: Long) : SubScreen
    data class HtmlManager(val pageId: Long) : SubScreen
    data object PrivacySettings : SubScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: PageSathiViewModel = viewModel()
            PageSathiRootApp(vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageSathiRootApp(vm: PageSathiViewModel) {
    val lang by vm.lang.collectAsStateWithLifecycle()
    val darkMode by vm.darkMode.collectAsStateWithLifecycle()
    val isBooting by vm.isBooting.collectAsStateWithLifecycle()
    val needsFirstAdmin by vm.needsFirstAdmin.collectAsStateWithLifecycle()
    val currentUser by vm.currentUser.collectAsStateWithLifecycle()
    val workspace by vm.activeWorkspace.collectAsStateWithLifecycle()
    val isReadOnlyImp by vm.isReadOnlyImpersonation.collectAsStateWithLifecycle()
    val settings by vm.appSettings.collectAsStateWithLifecycle()
    val banner by vm.bannerMessage.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val devVerifyCode by vm.devVerificationCode.collectAsStateWithLifecycle()

    val plans by vm.plans.collectAsStateWithLifecycle()
    val entitlement by vm.effectiveEntitlement.collectAsStateWithLifecycle()
    val pages by vm.pages.collectAsStateWithLifecycle()
    val tgConns by vm.telegramConnections.collectAsStateWithLifecycle()
    val domains by vm.domains.collectAsStateWithLifecycle()
    val wsPayments by vm.workspacePayments.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val joinRequests by vm.joinRequests.collectAsStateWithLifecycle()
    val tgUpdates by vm.telegramUpdates.collectAsStateWithLifecycle()
    val metaEvents by vm.metaEvents.collectAsStateWithLifecycle()
    val analyticsFilter by vm.analyticsFilter.collectAsStateWithLifecycle()
    val analyticsSnapshot by vm.analyticsSnapshot.collectAsStateWithLifecycle()
    val lastMetaTestResult by vm.lastMetaTestResult.collectAsStateWithLifecycle()

    // Admin global state
    val allUsers by vm.allUsers.collectAsStateWithLifecycle()
    val allWorkspaces by vm.allWorkspaces.collectAsStateWithLifecycle()
    val allPayments by vm.allPayments.collectAsStateWithLifecycle()
    val allPages by vm.allPages.collectAsStateWithLifecycle()
    val allTgConns by vm.allTelegramConnections.collectAsStateWithLifecycle()
    val allDomains by vm.allDomains.collectAsStateWithLifecycle()
    val allMetaEvents by vm.allMetaEvents.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var subScreen by remember { mutableStateOf<SubScreen>(SubScreen.None) }

    PageSathiTheme(isHindi = lang == AppLang.HI, darkTheme = darkMode) {
        if (isBooting) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@PageSathiTheme
        }

        val user = currentUser
        if (user == null) {
            Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                banner?.let {
                    FeedbackBanner(it.text, it.isError, onDismiss = vm::clearBanner)
                }
                AuthScreen(
                    lang = lang,
                    needsFirstAdmin = needsFirstAdmin,
                    signupEnabled = settings.signupEnabled,
                    isBusy = isBusy,
                    onToggleLang = vm::toggleLanguage,
                    onSetupFirstAdmin = vm::setupFirstAdmin,
                    onLogin = vm::login,
                    onSignUp = vm::signUp,
                    onRequestReset = vm::requestPasswordReset,
                    onCompleteReset = vm::completePasswordReset
                )
            }
            return@PageSathiTheme
        }

        // Fullscreen Sub-Screens with BackHandler
        when (val sub = subScreen) {
            is SubScreen.VisualBuilder -> {
                val page = pages.firstOrNull { it.id == sub.pageId }
                if (page != null) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        banner?.let { FeedbackBanner(it.text, it.isError, onDismiss = vm::clearBanner) }
                        VisualBuilderScreen(
                            lang = lang,
                            page = page,
                            storage = vm.storage,
                            telegramConnections = tgConns,
                            defaultMetaPixelId = workspace?.defaultMetaPixelId.orEmpty(),
                            onBack = { subScreen = SubScreen.None },
                            onSaveDraft = vm::savePageDraft,
                            onPublish = vm::publishPage,
                            onRegenerateLink = vm::regenerateSmartLink,
                            onCopiedHint = { vm.showMessage("लिंक कॉपी किया गया!", "Link copied to clipboard!") }
                        )
                    }
                    return@PageSathiTheme
                } else {
                    subScreen = SubScreen.None
                }
            }

            is SubScreen.HtmlManager -> {
                val page = pages.firstOrNull { it.id == sub.pageId }
                if (page != null) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        banner?.let { FeedbackBanner(it.text, it.isError, onDismiss = vm::clearBanner) }
                        HtmlFileManagerScreen(
                            lang = lang,
                            page = page,
                            storage = vm.storage,
                            onBack = { subScreen = SubScreen.None },
                            onListFiles = vm::listHtmlFiles,
                            onReadText = vm::readHtmlFileText,
                            onSaveFile = vm::saveHtmlFile,
                            onUploadUri = vm::uploadFileFromUri,
                            onCreateFolder = vm::createHtmlFolder,
                            onRenamePath = vm::renameHtmlPath,
                            onDeletePath = vm::deleteHtmlPath,
                            onExportBytes = vm::exportBytesToUri,
                            onPublish = vm::publishPage,
                            onCopiedHint = { vm.showMessage("HTML कोड कॉपी किया गया!", "HTML snippet copied!") }
                        )
                    }
                    return@PageSathiTheme
                } else {
                    subScreen = SubScreen.None
                }
            }

            SubScreen.PrivacySettings -> {
                PrivacySettingsScreen(
                    lang = lang,
                    user = user,
                    settings = settings,
                    darkMode = darkMode,
                    onBack = { subScreen = SubScreen.None },
                    onToggleLang = vm::toggleLanguage,
                    onToggleDarkMode = vm::toggleDarkMode,
                    onPurgeOldData = vm::purgeOldData,
                    onLogout = {
                        subScreen = SubScreen.None
                        activeTab = MainTab.DASHBOARD
                        vm.logout()
                    }
                )
                return@PageSathiTheme
            }

            SubScreen.None -> Unit
        }

        val visibleTabs = remember(user.role) {
            if (user.role == UserRoles.ADMIN || user.role == UserRoles.SUPPORT) {
                MainTab.entries
            } else {
                MainTab.entries.filter { it != MainTab.ADMIN }
            }
        }
        if (activeTab !in visibleTabs) activeTab = MainTab.DASHBOARD

        // Adaptive Layout: NavigationRail on wide screens (>= 680dp), NavigationBar on compact phones
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = settings.brandName.ifBlank { "Page Sathi" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "• ${if (lang == AppLang.HI) activeTab.labelHi else activeTab.labelEn}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        actions = {
                            LanguageSwitchChip(
                                lang = lang,
                                onToggle = vm::toggleLanguage,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                            visibleTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.labelEn) },
                                    label = { Text(if (lang == AppLang.HI) tab.labelHi else tab.labelEn, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            visibleTabs.forEach { tab ->
                                NavigationRailItem(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.labelEn) },
                                    label = { Text(if (lang == AppLang.HI) tab.labelHi else tab.labelEn) },
                                    modifier = Modifier.testTag("rail_tab_${tab.route}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        // Visible Read-Only "View as User" Admin Impersonation Banner
                        if (isReadOnlyImp) {
                            Surface(color = WarningAmberBg, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = t(
                                            lang,
                                            "रीड-ओनली व्यू: ${workspace?.name ?: ""} (बदलाव लॉक हैं)",
                                            "Read-Only View as User: ${workspace?.name ?: ""} (Edits locked)"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = WarningAmber,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = vm::exitReadOnlyViewAsUser) {
                                        Text(t(lang, "बाहर निकलें", "Exit"), color = WarningAmber, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        banner?.let {
                            FeedbackBanner(it.text, it.isError, onDismiss = vm::clearBanner)
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (activeTab) {
                                MainTab.DASHBOARD -> DashboardScreen(
                                    lang = lang,
                                    user = user,
                                    workspace = workspace,
                                    settings = settings,
                                    entitlement = entitlement,
                                    pages = pages,
                                    telegramConnections = tgConns,
                                    payments = wsPayments,
                                    joinRequests = joinRequests,
                                    metaEvents = metaEvents,
                                    notifications = notifications,
                                    devVerificationCode = devVerifyCode,
                                    onVerifyEmail = vm::verifyEmail,
                                    onMarkNotificationsRead = vm::markNotificationsRead,
                                    onNavigateToPages = { activeTab = MainTab.PAGES },
                                    onNavigateToIntegrations = { activeTab = MainTab.INTEGRATIONS },
                                    onNavigateToBilling = { activeTab = MainTab.BILLING },
                                    onNavigateToAnalytics = { activeTab = MainTab.ANALYTICS },
                                    onOpenPrivacySettings = { subScreen = SubScreen.PrivacySettings },
                                    onOpenPage = { p ->
                                        subScreen = if (p.mode == PageModes.HTML) SubScreen.HtmlManager(p.id)
                                        else SubScreen.VisualBuilder(p.id)
                                    }
                                )

                                MainTab.PAGES -> PagesScreen(
                                    lang = lang,
                                    pages = pages,
                                    telegramConnections = tgConns,
                                    entitlement = entitlement,
                                    publicBaseUrl = workspace?.hostingBaseUrl?.ifBlank { settings.publicHostingBaseUrl }.orEmpty(),
                                    onCreatePage = vm::createPage,
                                    onOpenVisualEditor = { subScreen = SubScreen.VisualBuilder(it.id) },
                                    onOpenHtmlManager = { subScreen = SubScreen.HtmlManager(it.id) },
                                    onPublish = vm::publishPage,
                                    onUnpublish = vm::unpublishPage,
                                    onDuplicate = vm::duplicatePage,
                                    onDelete = { vm.deletePage(it) },
                                    onMoveSlot = vm::moveSmartTrackingSlot,
                                    onNavigateToTelegram = { activeTab = MainTab.INTEGRATIONS },
                                    onCopiedHint = { vm.showMessage("लिंक कॉपी किया गया!", "Link copied!") }
                                )

                                MainTab.INTEGRATIONS -> IntegrationsScreen(
                                    lang = lang,
                                    workspace = workspace,
                                    telegramConnections = tgConns,
                                    telegramUpdates = tgUpdates,
                                    domains = domains,
                                    pages = pages,
                                    isBusy = isBusy,
                                    lastMetaTestResult = lastMetaTestResult,
                                    onSaveTelegram = vm::saveTelegramConnection,
                                    onTestTelegram = vm::testTelegramConnection,
                                    onSetupWebhook = vm::setupTelegramWebhook,
                                    onCheckWebhook = vm::checkTelegramWebhook,
                                    onToggleDisconnect = vm::toggleTelegramDisconnect,
                                    onSaveAndTestMeta = vm::saveAndTestMeta,
                                    onConfirmMetaVerified = vm::confirmMetaTestEventVerified,
                                    onAddDomain = vm::addDomain,
                                    onCheckDomainDns = vm::checkDomainDns,
                                    onDeleteDomain = vm::deleteDomain
                                )

                                MainTab.ANALYTICS -> AnalyticsScreen(
                                    lang = lang,
                                    snapshot = analyticsSnapshot,
                                    filter = analyticsFilter,
                                    pages = pages,
                                    telegramConnections = tgConns,
                                    metaEvents = metaEvents,
                                    entitlement = entitlement,
                                    onUpdateFilter = vm::updateAnalyticsFilter,
                                    onRetryMetaEvent = vm::retryMetaEvent,
                                    onBuildCsv = { vm.attribution.exportAnalyticsCsv(analyticsSnapshot) },
                                    onExportCsv = vm::exportBytesToUri
                                )

                                MainTab.BILLING -> BillingScreen(
                                    lang = lang,
                                    workspaceId = workspace?.id ?: 0L,
                                    settings = settings,
                                    plans = plans,
                                    entitlement = entitlement,
                                    payments = wsPayments,
                                    onSubmitPayment = vm::submitManualPayment,
                                    onCopiedHint = { vm.showMessage("UPI ID कॉपी किया गया!", "UPI ID copied!") }
                                )

                                MainTab.ADMIN -> AdminScreen(
                                    lang = lang,
                                    currentUser = user,
                                    settings = settings,
                                    users = allUsers,
                                    workspaces = allWorkspaces,
                                    plans = plans,
                                    payments = allPayments,
                                    pages = allPages,
                                    telegramConnections = allTgConns,
                                    domains = allDomains,
                                    metaEvents = allMetaEvents,
                                    auditLogs = auditLogs,
                                    onApprovePayment = vm::adminApprovePayment,
                                    onRejectPayment = vm::adminRejectPayment,
                                    onGrantPlan = vm::adminGrantPlan,
                                    onRevokeAccess = vm::adminRevokeAccess,
                                    onSavePlan = vm::adminSavePlan,
                                    onToggleSuspend = vm::adminToggleSuspend,
                                    onChangeRole = vm::adminChangeRole,
                                    onSaveSettings = vm::adminSaveSettings,
                                    onViewAsUser = { targetWs ->
                                        vm.enterReadOnlyViewAsUser(targetWs)
                                        activeTab = MainTab.DASHBOARD
                                    },
                                    onRetryMetaEvent = vm::retryMetaEvent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
