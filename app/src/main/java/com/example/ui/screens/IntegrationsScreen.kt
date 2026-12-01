package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.db.DomainEntity
import com.example.data.db.PageEntity
import com.example.data.db.PermissionStatuses
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.TelegramUpdateEntity
import com.example.data.db.WebhookStatuses
import com.example.data.db.WorkspaceEntity
import com.example.data.remote.MetaCapiSendResult
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntegrationsScreen(
    lang: AppLang,
    workspace: WorkspaceEntity?,
    telegramConnections: List<TelegramConnectionEntity>,
    telegramUpdates: List<TelegramUpdateEntity>,
    domains: List<DomainEntity>,
    pages: List<PageEntity>,
    isBusy: Boolean,
    lastMetaTestResult: MetaCapiSendResult?,
    onSaveTelegram: (Long?, String, String, String, String, Boolean, Int, Boolean, () -> Unit) -> Unit,
    onTestTelegram: (Long) -> Unit,
    onSetupWebhook: (Long, String) -> Unit,
    onCheckWebhook: (Long) -> Unit,
    onToggleDisconnect: (Long, Boolean) -> Unit,
    onSaveAndTestMeta: (String, String, String, String, String, Boolean, Boolean, Boolean, Int, String, Boolean) -> Unit,
    onConfirmMetaVerified: () -> Unit,
    onAddDomain: (Long?, String) -> Unit,
    onCheckDomainDns: (Long) -> Unit,
    onDeleteDomain: (Long) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Telegram, 1=Meta CAPI, 2=Domains
    var editingConn by remember { mutableStateOf<TelegramConnectionEntity?>(null) }
    var showConnDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Telegram") },
                modifier = Modifier.testTag("tab_integrations_telegram")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Meta CAPI") },
                modifier = Modifier.testTag("tab_integrations_meta")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(t(lang, "डोमेन", "Domains")) },
                modifier = Modifier.testTag("tab_integrations_domains")
            )
        }

        when (selectedTab) {
            0 -> TelegramConnectionsTab(
                lang = lang,
                workspace = workspace,
                connections = telegramConnections,
                updates = telegramUpdates,
                isBusy = isBusy,
                onAddNew = { editingConn = null; showConnDialog = true },
                onEdit = { editingConn = it; showConnDialog = true },
                onTest = onTestTelegram,
                onSetupWebhook = onSetupWebhook,
                onCheckWebhook = onCheckWebhook,
                onToggleDisconnect = onToggleDisconnect
            )

            1 -> MetaCapiSetupTab(
                lang = lang,
                workspace = workspace,
                isBusy = isBusy,
                lastResult = lastMetaTestResult,
                onSaveAndTestMeta = onSaveAndTestMeta,
                onConfirmMetaVerified = onConfirmMetaVerified
            )

            2 -> CustomDomainsTab(
                lang = lang,
                domains = domains,
                pages = pages,
                isBusy = isBusy,
                onAddDomain = onAddDomain,
                onCheckDns = onCheckDomainDns,
                onDeleteDomain = onDeleteDomain
            )
        }
    }

    if (showConnDialog) {
        TelegramConnectionDialog(
            lang = lang,
            existing = editingConn,
            defaultHostingBase = workspace?.hostingBaseUrl.orEmpty(),
            onDismiss = { showConnDialog = false },
            onSave = { name, token, chatId, webhookBase, dedupOn, dedupMins, autoApp ->
                onSaveTelegram(editingConn?.id, name, token, chatId, webhookBase, dedupOn, dedupMins, autoApp) {
                    showConnDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelegramConnectionsTab(
    lang: AppLang,
    workspace: WorkspaceEntity?,
    connections: List<TelegramConnectionEntity>,
    updates: List<TelegramUpdateEntity>,
    isBusy: Boolean,
    onAddNew: () -> Unit,
    onEdit: (TelegramConnectionEntity) -> Unit,
    onTest: (Long) -> Unit,
    onSetupWebhook: (Long, String) -> Unit,
    onCheckWebhook: (Long) -> Unit,
    onToggleDisconnect: (Long, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SetupRequiredNotice(
                title = t(lang, "समर्पित बॉट चेतावनी (Dedicated Bot)", "Dedicated Bot Warning"),
                instructions = PageSathiCopy.webhookSingleBotWarning(lang)
            )
        }
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t(lang, "Telegram बॉट कनेक्शन", "Telegram Bot Connections"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Button(onClick = onAddNew, modifier = Modifier.testTag("add_telegram_conn_btn")) {
                            Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(t(lang, "नया बॉट जोड़ें", "Add Bot"))
                        }
                    }
                    Text(
                        text = t(
                            lang,
                            "सेटअप चरण: 1) @BotFather से नया बॉट बनाएं। 2) अपने प्राइवेट चैनल/ग्रुप में बॉट को Admin बनाएं और 'Invite Users via Link' अनुमति दें। 3) नीचे टोकन व Chat ID सेव करें, फिर Connection Test और Webhook सेट करें।",
                            "Steps: 1) Create a dedicated bot with @BotFather. 2) Add the bot as Admin in your channel/group with 'Invite Users via Link' permission. 3) Save token & Chat ID below, then run Connection Test & Webhook Setup."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (connections.isEmpty()) {
            item {
                SetupRequiredNotice(
                    title = PageSathiCopy.setupRequired(lang),
                    instructions = t(
                        lang,
                        "अभी कोई Telegram बॉट कनेक्ट नहीं है। ऊपर 'नया बॉट जोड़ें' दबाएं।",
                        "No Telegram bot connected yet. Tap 'Add Bot' above to connect your channel."
                    )
                )
            }
        } else {
            items(connections, key = { it.id }) { conn ->
                var customWebhookUrl by remember(conn.id, conn.webhookUrl) {
                    mutableStateOf(
                        conn.webhookUrl.ifBlank {
                            workspace?.hostingBaseUrl?.takeIf { it.isNotBlank() }?.let { "$it/webhooks/telegram/${conn.id}" }.orEmpty()
                        }
                    )
                }
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(conn.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Token: ${conn.botTokenMask} • Chat: ${conn.chatId}" +
                                        (if (conn.botUsername.isNotBlank()) " • @${conn.botUsername}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = when {
                                    conn.disconnected -> t(lang, "डिस्कनेक्ट", "Disconnected")
                                    conn.permissionStatus == PermissionStatuses.VERIFIED && conn.webhookStatus == WebhookStatuses.CONFIGURED -> t(lang, "तैयार", "Ready")
                                    else -> PageSathiCopy.setupRequired(lang)
                                },
                                tone = when {
                                    conn.disconnected -> BadgeTone.ERROR
                                    conn.permissionStatus == PermissionStatuses.VERIFIED && conn.webhookStatus == WebhookStatuses.CONFIGURED -> BadgeTone.SUCCESS
                                    else -> BadgeTone.WARNING
                                }
                            )
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                "Perm: ${conn.permissionStatus}",
                                if (conn.permissionStatus == PermissionStatuses.VERIFIED) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                            StatusPill(
                                "Webhook: ${conn.webhookStatus}",
                                if (conn.webhookStatus == WebhookStatuses.CONFIGURED) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                            StatusPill(
                                text = if (conn.dedupEnabled) "Dedup: ${conn.dedupWindowMinutes}m" else "Dedup: OFF",
                                tone = BadgeTone.NEUTRAL
                            )
                            StatusPill(
                                text = if (conn.autoApprove) "Auto-Approve: ON" else "Auto-Approve: OFF",
                                tone = BadgeTone.NEUTRAL
                            )
                        }

                        if (conn.lastTestMessage.isNotBlank()) {
                            Text(
                                text = conn.lastTestMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = t(lang, "अंतिम अपडेट: ${formatTimestamp(conn.lastUpdateAt)}", "Last update: ${formatTimestamp(conn.lastUpdateAt)}"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = customWebhookUrl,
                            onValueChange = { customWebhookUrl = it },
                            label = { Text(t(lang, "HTTPS Webhook URL", "HTTPS Webhook URL")) },
                            placeholder = { Text("https://api.yourapp.com/webhooks/telegram/${conn.id}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onTest(conn.id) },
                                enabled = !isBusy && !conn.disconnected,
                                modifier = Modifier.testTag("test_tg_btn_${conn.id}")
                            ) {
                                Text(t(lang, "कनेक्शन टेस्ट", "Test Bot"))
                            }
                            OutlinedButton(
                                onClick = { onSetupWebhook(conn.id, customWebhookUrl) },
                                enabled = !isBusy && !conn.disconnected
                            ) {
                                Text(t(lang, "Webhook सेट करें", "Set Webhook"))
                            }
                            OutlinedButton(
                                onClick = { onCheckWebhook(conn.id) },
                                enabled = !isBusy && !conn.disconnected
                            ) {
                                Text(t(lang, "स्टेटस जांचें", "Check Status"))
                            }
                            TextButton(onClick = { onEdit(conn) }) {
                                Text(t(lang, "टोकन बदलें / एडिट", "Rotate / Edit"))
                            }
                            TextButton(onClick = { onToggleDisconnect(conn.id, !conn.disconnected) }) {
                                Text(if (conn.disconnected) t(lang, "पुनः जोड़ें", "Reconnect") else t(lang, "डिस्कनेक्ट", "Disconnect"))
                            }
                        }
                    }
                }
            }
        }

        // Webhook Log (secrets never exposed)
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t(lang, "Webhook लॉग (बिना किसी सीक्रेट के)", "Webhook Log (Secrets Redacted)"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (updates.isEmpty()) {
                        Text(
                            text = t(lang, "अभी तक कोई Telegram webhook अपडेट प्राप्त नहीं हुआ है।", "No Telegram webhook updates received yet."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        updates.take(15).forEach { upd ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("#${upd.updateId} • ${upd.updateType}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(upd.diagnosticReason.ifBlank { upd.rawSummarySafe }, style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(
                                    upd.processingStatus,
                                    if (upd.processingStatus == "MATCHED") BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaCapiSetupTab(
    lang: AppLang,
    workspace: WorkspaceEntity?,
    isBusy: Boolean,
    lastResult: MetaCapiSendResult?,
    onSaveAndTestMeta: (String, String, String, String, String, Boolean, Boolean, Boolean, Int, String, Boolean) -> Unit,
    onConfirmMetaVerified: () -> Unit
) {
    var pixelId by remember(workspace?.id) { mutableStateOf(workspace?.defaultMetaPixelId.orEmpty()) }
    var capiToken by remember(workspace?.id) { mutableStateOf("") }
    var eventName by remember(workspace?.id) { mutableStateOf(workspace?.defaultMetaEventName.orEmpty().ifBlank { "Subscribe" }) }
    var actionSource by remember(workspace?.id) { mutableStateOf(workspace?.defaultMetaActionSource.orEmpty().ifBlank { "website" }) }
    var testCode by remember(workspace?.id) { mutableStateOf(workspace?.defaultMetaTestCode.orEmpty()) }
    var testMode by remember(workspace?.id) { mutableStateOf(workspace?.defaultMetaTestMode ?: true) }
    var autoClickOff by remember(workspace?.id) { mutableStateOf(workspace?.defaultMetaAutoClickOff ?: true) }
    var consentRequired by remember(workspace?.id) { mutableStateOf(workspace?.attributionConsentRequired ?: true) }
    var retentionDays by remember(workspace?.id) { mutableStateOf((workspace?.attributionRetentionDays ?: 30).toString()) }
    var hostingBaseUrl by remember(workspace?.id) { mutableStateOf(workspace?.hostingBaseUrl.orEmpty()) }
    var showPayloadPreview by remember { mutableStateOf(false) }

    val connStatus = workspace?.metaConnectionStatus ?: "SETUP_REQUIRED"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Honest 2-step Meta connection status card
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t(lang, "Meta Pixel और Conversions API", "Meta Pixel & Conversions API"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(
                                    lang,
                                    "सत्यापित Telegram रिक्वेस्ट के बाद ही इवेंट भेजा जाता है। प्रत्येक पेज अपना अलग Meta ओवरराइड रख सकता है।",
                                    "Events fire ONLY after a verified Telegram join request. Each page can also configure its own override."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = when (connStatus) {
                                "VERIFIED" -> t(lang, "सत्यापित (Verified)", "Verified")
                                "TEST_SENT_AWAITING_CONFIRMATION" -> t(lang, "पुष्टि बाकी", "Verify in Meta")
                                "ERROR" -> t(lang, "त्रुटि", "Error")
                                else -> PageSathiCopy.setupRequired(lang)
                            },
                            tone = when (connStatus) {
                                "VERIFIED" -> BadgeTone.SUCCESS
                                "TEST_SENT_AWAITING_CONFIRMATION" -> BadgeTone.INFO
                                "ERROR" -> BadgeTone.ERROR
                                else -> BadgeTone.WARNING
                            }
                        )
                    }

                    OutlinedTextField(
                        value = pixelId,
                        onValueChange = { pixelId = it },
                        label = { Text("Meta Pixel / Dataset ID *") },
                        placeholder = { Text("e.g. 123456789012345") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("meta_pixel_id_input")
                    )

                    OutlinedTextField(
                        value = capiToken,
                        onValueChange = { capiToken = it },
                        label = {
                            val savedMask = workspace?.defaultMetaCapiTokenMask.orEmpty()
                            Text(
                                if (savedMask.isNotBlank()) "CAPI Access Token (Saved: $savedMask)"
                                else "Meta Conversions API Access Token *"
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("meta_capi_token_input")
                    )

                    Text(
                        text = t(lang, "action_source चुनें (Meta CAPI मानक)", "Event action_source (Official Meta CAPI)"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("website", "chat", "other", "system_generated").forEach { src ->
                            FilterChip(
                                selected = actionSource == src,
                                onClick = { actionSource = src },
                                label = { Text(src) }
                            )
                        }
                    }
                    Text(
                        text = if (actionSource == "website") t(
                            lang,
                            "website: लैंडिंग पेज वेब एट्रिब्यूशन के लिए — वास्तविक पब्लिक HTTPS URL और ब्राउज़र User-Agent आवश्यक है।",
                            "website: For landing-page web attribution — requires a real public HTTPS event_source_url and browser User-Agent."
                        ) else t(
                            lang,
                            "$actionSource: सीधे सर्वर-साइड Telegram जॉइन रिक्वेस्ट के लिए — नकली वेबसाइट URL नहीं भेजा जाएगा।",
                            "$actionSource: For direct server-side Telegram join requests — omits website URL/UA cleanly without placeholders."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = hostingBaseUrl,
                        onValueChange = { hostingBaseUrl = it },
                        label = {
                            Text(
                                if (actionSource == "website")
                                    t(lang, "पब्लिक HTTPS डोमेन (event_source_url के लिए) *", "Public HTTPS Landing Domain (event_source_url) *")
                                else
                                    t(lang, "पब्लिक HTTPS डोमेन (वैकल्पिक)", "Public HTTPS Landing Domain (optional)")
                            )
                        },
                        placeholder = { Text("https://pages.yourbrand.in") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("meta_hosting_url_input")
                    )

                    OutlinedTextField(
                        value = eventName,
                        onValueChange = { eventName = it },
                        label = { Text("Event Name (default: Subscribe)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t(lang, "Test Events मोड (लाइव रिपोर्टिंग से अलग)", "Test Events Mode (isolated from live)"), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = testMode, onCheckedChange = { testMode = it })
                    }

                    OutlinedTextField(
                        value = testCode,
                        onValueChange = { testCode = it },
                        label = { Text("Meta Test Event Code * (Events Manager → Test Events)") },
                        placeholder = { Text("TEST12345") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("meta_test_code_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            t(lang, "Smart Tracking पेज पर ऑटो बटन-क्लिक इवेंट बंद रखें", "Disable Meta auto button-click events on Smart Tracking"),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = autoClickOff, onCheckedChange = { autoClickOff = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            t(lang, "केवल सहमति होने पर fbclid/_fbc/_fbp कैप्चर करें", "Capture fbclid/_fbc/_fbp only with consent"),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = consentRequired, onCheckedChange = { consentRequired = it })
                    }

                    OutlinedTextField(
                        value = retentionDays,
                        onValueChange = { retentionDays = it.filter { ch -> ch.isDigit() } },
                        label = { Text(t(lang, "एट्रिब्यूशन रिटेंशन (दिन)", "Attribution Retention (days)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                onSaveAndTestMeta(
                                    pixelId, capiToken, eventName, actionSource, testCode, testMode,
                                    autoClickOff, consentRequired, retentionDays.toIntOrNull() ?: 30, hostingBaseUrl, false
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(t(lang, "सहेजें", "Save"))
                        }
                        Button(
                            onClick = {
                                onSaveAndTestMeta(
                                    pixelId, capiToken, eventName, actionSource, testCode, testMode,
                                    autoClickOff, consentRequired, retentionDays.toIntOrNull() ?: 30, hostingBaseUrl, true
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("meta_test_connection_btn")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(t(lang, "टेस्ट इवेंट भेजें", "Test Connection"))
                            }
                        }
                    }
                }
            }
        }

        // Step 2: Explicit Meta Test Events Confirmation Gate (never marks Verified until confirmed!)
        val pendingEventId = workspace?.metaLastTestEventId.orEmpty()
        val pendingTestCode = workspace?.defaultMetaTestCode.orEmpty()
        if (connStatus == "TEST_SENT_AWAITING_CONFIRMATION" && pendingEventId.isNotBlank()) {
            item {
                PageSathiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = t(lang, "चरण 2: Meta Test Events में सत्यापित करें", "Step 2: Verify Event in Meta Test Events"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = t(
                                lang,
                                "Meta ने टेस्ट इवेंट स्वीकार किया है (event_id: $pendingEventId)। अब Meta Events Manager → Data Sources → अपना Pixel → Test Events खोलें और पुष्टि करें कि यह इवेंट दिख रहा है। उसके बाद ही कनेक्शन को Verified चिह्नित करें।",
                                "Meta accepted the test event (event_id: $pendingEventId). Open Meta Events Manager → Data Sources → Your Pixel → Test Events to confirm it appeared under '$pendingTestCode', then tap Confirm below."
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = onConfirmMetaVerified,
                            modifier = Modifier.fillMaxWidth().testTag("meta_confirm_test_events_btn")
                        ) {
                            Text(t(lang, "मैंने Meta Test Events में देख लिया — Verified करें", "Confirm Seen in Meta Test Events"))
                        }
                    }
                }
            }
        } else if (connStatus == "VERIFIED" && workspace?.metaVerifiedAt != null) {
            item {
                PageSathiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = SuccessGreen)
                        Column {
                            Text(
                                text = t(lang, "Meta Test Events में सत्यापित", "Verified in Meta Test Events"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen
                            )
                            Text(
                                text = "event_id: ${workspace.metaLastTestEventId} • ${formatTimestamp(workspace.metaVerifiedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Detailed Safe Meta Diagnostics Card (exact HTTP status, code, subcode, error_user_msg, fbtrace_id, field checklist, redacted payload)
        if (lastResult != null) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = t(lang, "Meta टेस्ट डायग्नोस्टिक्स (टोकन सुरक्षित)", "Meta Test Diagnostics (Token Masked)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                text = if (lastResult.accepted) "HTTP ${lastResult.httpStatus} • ACCEPTED"
                                else "HTTP ${lastResult.httpStatus ?: "PREFLIGHT"} • FAILED",
                                tone = if (lastResult.accepted) BadgeTone.SUCCESS else BadgeTone.ERROR
                            )
                        }

                        if (lastResult.accepted) {
                            Text(
                                text = "events_received: ${lastResult.eventsReceived} • event_id: ${lastResult.eventId}" +
                                    (if (lastResult.fbtraceId.isNotBlank()) " • fbtrace_id: ${lastResult.fbtraceId}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SuccessGreen
                            )
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Code: ${lastResult.errorCode}" +
                                            (if (lastResult.errorSubcode.isNotBlank()) " • Subcode: ${lastResult.errorSubcode}" else "") +
                                            (if (lastResult.httpStatus != null) " • HTTP ${lastResult.httpStatus}" else ""),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    if (lastResult.errorUserTitle.isNotBlank()) {
                                        Text(
                                            text = lastResult.errorUserTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    Text(
                                        text = lastResult.errorUserMessage.ifBlank { lastResult.errorMessage },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    if (lastResult.errorUserMessage.isNotBlank() && lastResult.errorMessage != lastResult.errorUserMessage) {
                                        Text(
                                            text = "Raw Meta message: ${lastResult.errorMessage}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    if (lastResult.fbtraceId.isNotBlank()) {
                                        Text(
                                            text = "fbtrace_id: ${lastResult.fbtraceId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = t(lang, "अगला कदम: ${lastResult.nextStep}", "Next step: ${lastResult.nextStep}"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )

                        // Per-field official Meta CAPI validation checklist
                        if (lastResult.fieldValidations.isNotEmpty()) {
                            HorizontalDivider()
                            Text(
                                text = t(lang, "पेलोड फ़ील्ड सत्यापन (Meta CAPI मानक)", "Payload Field Validation (Official Meta CAPI Spec)"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            lastResult.fieldValidations.forEach { v ->
                                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                                    Icon(
                                        imageVector = if (v.valid) Icons.Filled.CheckCircle else Icons.Filled.Close,
                                        contentDescription = null,
                                        tint = if (v.valid) SuccessGreen else ErrorCrimson,
                                        modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column {
                                        Text(v.field, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        Text(v.message, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        if (lastResult.sanitizedPayloadJson.isNotBlank()) {
                            TextButton(onClick = { showPayloadPreview = !showPayloadPreview }) {
                                Text(
                                    if (showPayloadPreview) t(lang, "पेलोड छिपाएं", "Hide Sanitized Payload")
                                    else t(lang, "भेजा गया JSON पेलोड देखें (बिना टोकन)", "Inspect Sanitized Payload JSON (No Token)")
                                )
                            }
                            if (showPayloadPreview) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = lastResult.sanitizedPayloadJson,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomDomainsTab(
    lang: AppLang,
    domains: List<DomainEntity>,
    pages: List<PageEntity>,
    isBusy: Boolean,
    onAddDomain: (Long?, String) -> Unit,
    onCheckDns: (Long) -> Unit,
    onDeleteDomain: (Long) -> Unit
) {
    var hostname by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = t(lang, "कस्टम डोमेन और SSL सेटअप", "Custom Domains & SSL Setup"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = hostname,
                        onValueChange = { hostname = it },
                        label = { Text(t(lang, "डोमेन नाम (जैसे join.yourdomain.in)", "Domain Name (e.g. join.yourdomain.in)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onAddDomain(pages.firstOrNull()?.id, hostname)
                            hostname = ""
                        },
                        enabled = hostname.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Dns, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t(lang, "डोमेन जोड़ें", "Add Custom Domain"))
                    }
                }
            }
        }

        if (domains.isEmpty()) {
            item {
                SetupRequiredNotice(
                    title = t(lang, "कोई कस्टम डोमेन नहीं जोड़ा गया", "No custom domain added"),
                    instructions = t(
                        lang,
                        "आप अपने खुद के डोमेन पर पेज होस्ट करने के लिए ऊपर डोमेन जोड़ सकते हैं और CNAME/TXT रिकॉर्ड सेट कर सकते हैं।",
                        "Add a domain above to view DNS CNAME/TXT verification instructions and SSL status."
                    )
                )
            }
        } else {
            items(domains, key = { it.id }) { dom ->
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(dom.hostname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { onDeleteDomain(dom.id) }) {
                                Icon(Icons.Filled.Delete, "Delete domain", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill("DNS: ${dom.verificationStatus}", if (dom.verificationStatus == "VERIFIED") BadgeTone.SUCCESS else BadgeTone.WARNING)
                            StatusPill("SSL: ${dom.sslStatus}", if (dom.sslStatus == "ACTIVE") BadgeTone.SUCCESS else BadgeTone.WARNING)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("CNAME: ${dom.dnsHost} → ${dom.dnsTarget}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                Text("TXT: ${dom.verificationToken}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                        if (dom.lastDiagnostic.isNotBlank()) {
                            Text(dom.lastDiagnostic, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { onCheckDns(dom.id) }, enabled = !isBusy) {
                            Text(t(lang, "DNS स्थिति जांचें", "Check DNS Status"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramConnectionDialog(
    lang: AppLang,
    existing: TelegramConnectionEntity?,
    defaultHostingBase: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean, Int, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var botToken by remember { mutableStateOf("") }
    var chatId by remember { mutableStateOf(existing?.chatId.orEmpty()) }
    var webhookBase by remember { mutableStateOf(defaultHostingBase) }
    var dedupEnabled by remember { mutableStateOf(existing?.dedupEnabled ?: true) }
    var dedupMinutes by remember { mutableStateOf((existing?.dedupWindowMinutes ?: 60).toString()) }
    var autoApprove by remember { mutableStateOf(existing?.autoApprove ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) t(lang, "नया Telegram बॉट जोड़ें", "Add Telegram Bot") else t(lang, "Telegram कनेक्शन अपडेट करें", "Edit Telegram Connection")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(t(lang, "कनेक्शन नाम *", "Connection Name *")) }, singleLine = true)
                OutlinedTextField(
                    value = botToken,
                    onValueChange = { botToken = it },
                    label = {
                        Text(
                            if (existing != null) "New Bot Token (optional rotate; current ${existing.botTokenMask})"
                            else "Telegram Bot Token (@BotFather) *"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(value = chatId, onValueChange = { chatId = it }, label = { Text("Channel / Group ID (e.g. -1001234567890) *") }, singleLine = true)
                OutlinedTextField(value = webhookBase, onValueChange = { webhookBase = it }, label = { Text("HTTPS Webhook Base URL") }, singleLine = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(t(lang, "डुप्लीकेट रिक्वेस्ट रोकें", "Deduplicate repeat requests"), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = dedupEnabled, onCheckedChange = { dedupEnabled = it })
                }
                if (dedupEnabled) {
                    OutlinedTextField(
                        value = dedupMinutes,
                        onValueChange = { dedupMinutes = it.filter { c -> c.isDigit() } },
                        label = { Text(t(lang, "डिड्यूप विंडो (मिनट)", "Dedup Window (minutes)")) },
                        singleLine = true
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(t(lang, "ऑटो-अप्रूव (डिफ़ॉल्ट बंद)", "Auto-Approve (OFF by default)"), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = autoApprove, onCheckedChange = { autoApprove = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, botToken, chatId, webhookBase, dedupEnabled, dedupMinutes.toIntOrNull() ?: 60, autoApprove)
                },
                enabled = name.isNotBlank() && chatId.isNotBlank() && (existing != null || botToken.isNotBlank())
            ) { Text(t(lang, "सहेजें", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t(lang, "रद्द करें", "Cancel")) } }
    )
}
