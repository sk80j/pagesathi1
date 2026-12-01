package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.AppSettingsEntity
import com.example.data.db.JoinRequestEntity
import com.example.data.db.ManualPaymentEntity
import com.example.data.db.MetaEventEntity
import com.example.data.db.MetaEventStatuses
import com.example.data.db.NotificationEntity
import com.example.data.db.PageEntity
import com.example.data.db.PageStatuses
import com.example.data.db.PaymentStatus
import com.example.data.db.PermissionStatuses
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.TrackingMethods
import com.example.data.db.UserEntity
import com.example.data.db.WebhookStatuses
import com.example.data.db.WorkspaceEntity
import com.example.data.repo.EffectiveEntitlement
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.Icon3DBadge
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.formatShortDate
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.SuccessGreen

@Composable
fun DashboardScreen(
    lang: AppLang,
    user: UserEntity,
    workspace: WorkspaceEntity?,
    settings: AppSettingsEntity,
    entitlement: EffectiveEntitlement?,
    pages: List<PageEntity>,
    telegramConnections: List<TelegramConnectionEntity>,
    payments: List<ManualPaymentEntity>,
    joinRequests: List<JoinRequestEntity>,
    metaEvents: List<MetaEventEntity>,
    notifications: List<NotificationEntity>,
    devVerificationCode: String?,
    onVerifyEmail: (String) -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onNavigateToPages: () -> Unit,
    onNavigateToIntegrations: () -> Unit,
    onNavigateToBilling: () -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenPage: (PageEntity) -> Unit
) {
    var verifyInput by remember { mutableStateOf("") }
    var showNotifications by remember { mutableStateOf(false) }

    val activeSmartSlots = pages.count { it.trackingMethod == TrackingMethods.SMART_TRACKING }
    val maxPages = entitlement?.maxPages ?: 3
    val maxSlots = entitlement?.maxSmartTrackingSlots ?: 0
    val readyTelegram = telegramConnections.any {
        !it.disconnected && it.permissionStatus == PermissionStatuses.VERIFIED && it.webhookStatus == WebhookStatuses.CONFIGURED
    }
    val metaStatus = workspace?.metaConnectionStatus ?: "SETUP_REQUIRED"
    val metaVerified = metaStatus == "VERIFIED"
    val hasPublishedPage = pages.any { it.status == PageStatuses.PUBLISHED }
    val latestPayment = payments.firstOrNull()
    val unreadCount = notifications.count { !it.isRead }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Maintenance banner if configured by Admin
        val maintMsg = if (lang == AppLang.HI) settings.maintenanceBannerHi else settings.maintenanceBannerEn
        if (maintMsg.isNotBlank()) {
            item {
                SetupRequiredNotice(
                    title = t(lang, "प्लेटफ़ॉर्म सूचना", "Platform Notice"),
                    instructions = maintMsg
                )
            }
        }

        // Email verification card if unverified
        if (!user.emailVerified) {
            item {
                PageSathiCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = t(lang, "अपना ईमेल सत्यापित करें", "Verify Your Email"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (!devVerificationCode.isNullOrBlank()) {
                            Text(
                                text = t(
                                    lang,
                                    "ईमेल सेवा (SMTP) कॉन्फ़िगर नहीं है — सत्यापन कोड: $devVerificationCode",
                                    "Email service not configured — Verification code: $devVerificationCode"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = verifyInput,
                                onValueChange = { verifyInput = it },
                                label = { Text(t(lang, "6-अंक कोड", "6-digit code")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { onVerifyEmail(verifyInput) }) {
                                Text(t(lang, "सत्यापित करें", "Verify"))
                            }
                        }
                    }
                }
            }
        }

        // Header + Notifications + Privacy quick row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = t(lang, "नमस्ते, ${user.displayName}", "Hello, ${user.displayName}"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = workspace?.name ?: "Workspace",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            showNotifications = !showNotifications
                            if (showNotifications && unreadCount > 0) onMarkNotificationsRead()
                        },
                        modifier = Modifier.testTag("dashboard_notifications_btn")
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Notifications", modifier = Modifier.size(18.dp))
                        if (unreadCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            Text("$unreadCount")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPrivacySettings,
                        modifier = Modifier.testTag("dashboard_privacy_btn")
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Expandable In-App Notifications panel
        if (showNotifications) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = t(lang, "इन-ऐप सूचनाएं", "In-App Notifications"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (notifications.isEmpty()) {
                            Text(
                                text = t(lang, "अभी कोई सूचना नहीं है।", "No notifications yet."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            notifications.take(8).forEach { n ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        text = if (lang == AppLang.HI) n.titleHi else n.titleEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (lang == AppLang.HI) n.messageHi else n.messageEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatTimestamp(n.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }

        // Plan, Expiry, Payment Status & Usage Meters
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon3DBadge(R.drawable.img_icon_3d_upi, "Plan badge", size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (lang == AppLang.HI) (entitlement?.plan?.nameHi ?: "फ्री प्लान")
                                    else (entitlement?.plan?.nameEn ?: "Free Plan"),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        entitlement?.isExpired == true -> t(lang, "प्लान समाप्त — रिन्यू करें", "Plan Expired — Renew to resume tracking")
                                        entitlement?.isRevoked == true -> t(lang, "एक्सेस रद्द किया गया", "Access Revoked")
                                        entitlement?.expiresAt != null -> t(lang, "वैधता: ${formatShortDate(entitlement.expiresAt)}", "Valid until: ${formatShortDate(entitlement.expiresAt)}")
                                        else -> t(lang, "कोई ऑटो-बिलिंग नहीं", "No recurring billing")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (latestPayment != null) {
                            val tone = when (latestPayment.status) {
                                PaymentStatus.APPROVED -> BadgeTone.SUCCESS
                                PaymentStatus.PENDING -> BadgeTone.WARNING
                                else -> BadgeTone.ERROR
                            }
                            StatusPill(
                                text = when (latestPayment.status) {
                                    PaymentStatus.APPROVED -> t(lang, "भुगतान स्वीकृत", "Paid")
                                    PaymentStatus.PENDING -> t(lang, "भुगतान लंबित", "Pending")
                                    else -> t(lang, "अस्वीकृत", "Rejected")
                                },
                                tone = tone
                            )
                        }
                    }

                    // Pages meter
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(t(lang, "लैंडिंग पेज उपयोग", "Landing Pages Used"), style = MaterialTheme.typography.labelMedium)
                            Text("${pages.size} / $maxPages", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (pages.size.toFloat() / maxPages.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                    }

                    // Smart Tracking slots meter
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(t(lang, "Smart Tracking पेज स्लॉट", "Smart Tracking Page Slots"), style = MaterialTheme.typography.labelMedium)
                            Text("$activeSmartSlots / $maxSlots", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { if (maxSlots > 0) (activeSmartSlots.toFloat() / maxSlots).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Text(
                        text = PageSathiCopy.noAutoPayNotice(lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onNavigateToPages,
                            modifier = Modifier.weight(1f).testTag("dashboard_create_page_btn")
                        ) {
                            Text(t(lang, "नया पेज बनाएं", "Create Page"))
                        }
                        OutlinedButton(
                            onClick = onNavigateToBilling,
                            modifier = Modifier.weight(1f).testTag("dashboard_upgrade_btn")
                        ) {
                            Text(t(lang, "प्लान / UPI बिलिंग", "Plans & UPI"))
                        }
                    }
                }
            }
        }

        // Interactive First-Time Setup Checklist
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3DBadge(R.drawable.img_icon_3d_tracking, "Setup checklist", size = 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = t(lang, "त्वरित सेटअप चेकलिस्ट", "Quick Setup Checklist"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(lang, "सत्यापित ट्रैक किया गया पेज लाइव करने के 4 सरल चरण", "4 simple steps to launch a verified tracked page"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ChecklistStepRow(
                        done = readyTelegram,
                        title = t(lang, "1. Telegram बॉट जोड़ें और Webhook सत्यापित करें", "1. Connect Telegram Bot & verify Webhook"),
                        status = if (readyTelegram) t(lang, "तैयार", "Ready") else PageSathiCopy.setupRequired(lang),
                        onClick = onNavigateToIntegrations
                    )
                    ChecklistStepRow(
                        done = metaVerified,
                        title = t(lang, "2. Meta Pixel और CAPI सेट करके Test Events सत्यापित करें", "2. Configure Meta Pixel/CAPI & Verify in Test Events"),
                        status = when (metaStatus) {
                            "VERIFIED" -> t(lang, "सत्यापित", "Verified")
                            "TEST_SENT_AWAITING_CONFIRMATION" -> t(lang, "पुष्टि बाकी", "Verify in Meta")
                            "ERROR" -> t(lang, "त्रुटि", "Error")
                            else -> PageSathiCopy.setupRequired(lang)
                        },
                        onClick = onNavigateToIntegrations
                    )
                    ChecklistStepRow(
                        done = pages.isNotEmpty(),
                        title = t(lang, "3. Visual Builder या HTML से पेज बनाएं", "3. Create Visual Builder or HTML Page"),
                        status = if (pages.isNotEmpty()) "${pages.size}" else t(lang, "बाकी", "Next"),
                        onClick = onNavigateToPages
                    )
                    ChecklistStepRow(
                        done = hasPublishedPage,
                        title = t(lang, "4. पेज पब्लिश करें और एनालिटिक्स देखें", "4. Publish Page & View Analytics"),
                        status = if (hasPublishedPage) t(lang, "लाइव", "Live") else t(lang, "ड्राफ़्ट", "Draft"),
                        onClick = if (hasPublishedPage) onNavigateToAnalytics else onNavigateToPages
                    )
                }
            }
        }

        // Telegram & Meta Health Card
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t(lang, "Telegram और Meta स्वास्थ्य", "Telegram & Meta Health"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = onNavigateToIntegrations) {
                            Text(t(lang, "प्रबंधित करें", "Manage"))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = if (readyTelegram) t(lang, "Telegram: सत्यापित", "Telegram: Verified")
                            else t(lang, "Telegram: सेटअप आवश्यक", "Telegram: Setup required"),
                            tone = if (readyTelegram) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                        StatusPill(
                            text = when (metaStatus) {
                                "VERIFIED" -> t(lang, "Meta: सत्यापित", "Meta: Verified")
                                "TEST_SENT_AWAITING_CONFIRMATION" -> t(lang, "Meta: पुष्टि बाकी", "Meta: Verify in Meta")
                                "ERROR" -> t(lang, "Meta: त्रुटि", "Meta: Error")
                                else -> t(lang, "Meta: सेटअप आवश्यक", "Meta: Setup required")
                            },
                            tone = when (metaStatus) {
                                "VERIFIED" -> BadgeTone.SUCCESS
                                "TEST_SENT_AWAITING_CONFIRMATION" -> BadgeTone.INFO
                                "ERROR" -> BadgeTone.ERROR
                                else -> BadgeTone.WARNING
                            }
                        )
                    }
                    val metaAccepted = metaEvents.count { it.status == MetaEventStatuses.ACCEPTED }
                    val metaFailed = metaEvents.count { it.status == MetaEventStatuses.FAILED }
                    Text(
                        text = t(
                            lang,
                            "सत्यापित जॉइन रिक्वेस्ट: ${joinRequests.size} • Meta स्वीकृत: $metaAccepted • Meta विफल: $metaFailed",
                            "Verified Join Requests: ${joinRequests.size} • Meta Accepted: $metaAccepted • Meta Failed: $metaFailed"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Recent Pages section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = t(lang, "हाल के लैंडिंग पेज", "Recent Landing Pages"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onNavigateToPages) {
                    Text(t(lang, "सभी देखें", "View all"))
                }
            }
        }

        if (pages.isEmpty()) {
            item {
                PageSathiCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3DBadge(R.drawable.img_icon_3d_builder, "Builder", size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t(lang, "अभी कोई लैंडिंग पेज नहीं है", "No landing pages yet"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(lang, "टेम्पलेट चुनें या अपना index.html अपलोड करें।", "Choose a template or upload your custom index.html."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(pages.take(3), key = { it.id }) { page ->
                PageSathiCard(modifier = Modifier.clickable { onOpenPage(page) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(page.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "/p/${page.slug} • ${page.mode} • ${page.trackingMethod}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = page.status,
                            tone = if (page.status == PageStatuses.PUBLISHED) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                    }
                }
            }
        }

        // Footer privacy disclaimer
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = PageSathiCopy.disclaimer(lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChecklistStepRow(
    done: Boolean,
    title: String,
    status: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (done) SuccessGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(status, if (done) BadgeTone.SUCCESS else BadgeTone.WARNING)
        }
    }
}
