package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.AppSettingsEntity
import com.example.data.db.AuditLogEntity
import com.example.data.db.DomainEntity
import com.example.data.db.ManualPaymentEntity
import com.example.data.db.MetaEventEntity
import com.example.data.db.MetaEventStatuses
import com.example.data.db.PageEntity
import com.example.data.db.PaymentStatus
import com.example.data.db.PlanEntity
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.UserEntity
import com.example.data.db.UserRoles
import com.example.data.db.WorkspaceEntity
import com.example.i18n.AppLang
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminScreen(
    lang: AppLang,
    currentUser: UserEntity,
    settings: AppSettingsEntity,
    users: List<UserEntity>,
    workspaces: List<WorkspaceEntity>,
    plans: List<PlanEntity>,
    payments: List<ManualPaymentEntity>,
    pages: List<PageEntity>,
    telegramConnections: List<TelegramConnectionEntity>,
    domains: List<DomainEntity>,
    metaEvents: List<MetaEventEntity>,
    auditLogs: List<AuditLogEntity>,
    onApprovePayment: (Long) -> Unit,
    onRejectPayment: (Long, String) -> Unit,
    onGrantPlan: (Long, Long, Int?, Int?, Int?, String) -> Unit,
    onRevokeAccess: (Long, String) -> Unit,
    onSavePlan: (PlanEntity) -> Unit,
    onToggleSuspend: (Long, Boolean) -> Unit,
    onChangeRole: (Long, String) -> Unit,
    onSaveSettings: (AppSettingsEntity) -> Unit,
    onViewAsUser: (WorkspaceEntity) -> Unit,
    onRetryMetaEvent: (Long) -> Unit
) {
    if (currentUser.role != UserRoles.ADMIN && currentUser.role != UserRoles.SUPPORT) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            SetupRequiredNotice(
                title = t(lang, "प्रवेश निषिद्ध (403 Forbidden)", "Access Denied (403 Forbidden)"),
                instructions = t(lang, "यह सेक्शन केवल अधिकृत Admin या Support खातों के लिए सुरक्षित है।", "This section is strictly protected for authorized Admin or Support accounts.")
            )
        }
        return
    }

    val isFullAdmin = currentUser.role == UserRoles.ADMIN
    var selectedTab by remember { mutableIntStateOf(0) } // 0=UPI/Payments, 1=Users, 2=Plans, 3=Health & Logs

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("UPI") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(t(lang, "यूज़र्स", "Users")) })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(t(lang, "प्लान", "Plans")) })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text(t(lang, "लॉग्स", "Health")) })
        }

        when (selectedTab) {
            0 -> AdminPaymentsAndUpiTab(
                lang = lang,
                isFullAdmin = isFullAdmin,
                settings = settings,
                payments = payments,
                plans = plans,
                users = users,
                onApprove = onApprovePayment,
                onReject = onRejectPayment,
                onSaveSettings = onSaveSettings
            )

            1 -> AdminUsersTab(
                lang = lang,
                isFullAdmin = isFullAdmin,
                users = users,
                workspaces = workspaces,
                plans = plans,
                pages = pages,
                onGrantPlan = onGrantPlan,
                onRevokeAccess = onRevokeAccess,
                onToggleSuspend = onToggleSuspend,
                onChangeRole = onChangeRole,
                onViewAsUser = onViewAsUser
            )

            2 -> AdminPlansTab(
                lang = lang,
                isFullAdmin = isFullAdmin,
                plans = plans,
                onSavePlan = onSavePlan
            )

            3 -> AdminHealthAndLogsTab(
                lang = lang,
                isFullAdmin = isFullAdmin,
                settings = settings,
                pages = pages,
                domains = domains,
                telegramConnections = telegramConnections,
                metaEvents = metaEvents,
                auditLogs = auditLogs,
                onSaveSettings = onSaveSettings,
                onRetryMetaEvent = onRetryMetaEvent
            )
        }
    }
}

@Composable
private fun AdminPaymentsAndUpiTab(
    lang: AppLang,
    isFullAdmin: Boolean,
    settings: AppSettingsEntity,
    payments: List<ManualPaymentEntity>,
    plans: List<PlanEntity>,
    users: List<UserEntity>,
    onApprove: (Long) -> Unit,
    onReject: (Long, String) -> Unit,
    onSaveSettings: (AppSettingsEntity) -> Unit
) {
    var payeeName by remember(settings) { mutableStateOf(settings.payeeName) }
    var upiVpa by remember(settings) { mutableStateOf(settings.upiVpa) }
    var upiQrUri by remember(settings) { mutableStateOf(settings.upiQrUri) }
    var supportContact by remember(settings) { mutableStateOf(settings.supportContact) }
    var instrHi by remember(settings) { mutableStateOf(settings.paymentInstructionsHi) }
    var instrEn by remember(settings) { mutableStateOf(settings.paymentInstructionsEn) }
    var rejectTarget by remember { mutableStateOf<ManualPaymentEntity?>(null) }
    var inspectProofPay by remember { mutableStateOf<ManualPaymentEntity?>(null) }

    val qrPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) upiQrUri = uri.toString()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isFullAdmin) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t(lang, "UPI भुगतान और QR सेटिंग्स", "UPI Payment & QR Configuration"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = payeeName, onValueChange = { payeeName = it }, label = { Text(t(lang, "पेई का नाम (Payee Name)", "Payee Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_upi_payee_input"))
                        OutlinedTextField(value = upiVpa, onValueChange = { upiVpa = it }, label = { Text("UPI ID / VPA (e.g. pagesathi@upi)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_upi_vpa_input"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { qrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (upiQrUri.isNotBlank()) t(lang, "QR छवि बदलें", "Change QR Image") else t(lang, "कस्टम QR छवि चुनें", "Upload Custom QR"))
                            }
                            if (upiQrUri.isNotBlank()) {
                                TextButton(onClick = { upiQrUri = "" }) {
                                    Text(t(lang, "हटाएं", "Clear"))
                                }
                            }
                        }
                        OutlinedTextField(value = supportContact, onValueChange = { supportContact = it }, label = { Text(t(lang, "सपोर्ट संपर्क (Email/WhatsApp)", "Support Contact")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = instrHi, onValueChange = { instrHi = it }, label = { Text("भुगतान निर्देश (हिन्दी)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = instrEn, onValueChange = { instrEn = it }, label = { Text("Payment Instructions (English)") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                onSaveSettings(
                                    settings.copy(
                                        payeeName = payeeName.trim(),
                                        upiVpa = upiVpa.trim(),
                                        upiQrUri = upiQrUri.trim(),
                                        supportContact = supportContact.trim(),
                                        paymentInstructionsHi = instrHi.trim(),
                                        paymentInstructionsEn = instrEn.trim()
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("admin_save_upi_btn")
                        ) {
                            Text(t(lang, "UPI सेटिंग्स सहेजें", "Save UPI Configuration"))
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = t(lang, "मैनुअल UPI भुगतान समीक्षा (${payments.count { it.status == PaymentStatus.PENDING }} लंबित)", "Manual UPI Submissions (${payments.count { it.status == PaymentStatus.PENDING }} Pending)"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (payments.isEmpty()) {
            item {
                PageSathiCard {
                    Text(t(lang, "कोई भुगतान अनुरोध नहीं है।", "No payment requests submitted yet."), style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(payments, key = { it.id }) { pay ->
                val userEmail = users.firstOrNull { it.id == pay.userId }?.email ?: "User #${pay.userId}"
                val planName = plans.firstOrNull { it.id == pay.planId }?.nameEn ?: "Plan #${pay.planId}"
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("₹${pay.amountInr} • $planName", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("$userEmail • UTR: ${pay.utrReference}", style = MaterialTheme.typography.bodySmall)
                                Text("Ref: ${pay.referenceNote} • ${formatTimestamp(pay.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                pay.status,
                                when (pay.status) {
                                    PaymentStatus.APPROVED -> BadgeTone.SUCCESS
                                    PaymentStatus.PENDING -> BadgeTone.WARNING
                                    else -> BadgeTone.ERROR
                                }
                            )
                        }
                        if (!pay.proofUri.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { inspectProofPay = pay },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Visibility, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(t(lang, "भुगतान प्रमाण (Proof) देखें", "Inspect Payment Proof"))
                            }
                        }
                        if (isFullAdmin && pay.status == PaymentStatus.PENDING) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApprove(pay.id) },
                                    modifier = Modifier.weight(1f).testTag("admin_approve_pay_${pay.id}")
                                ) {
                                    Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "स्वीकृत करें", "Approve"))
                                }
                                OutlinedButton(
                                    onClick = { rejectTarget = pay },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Close, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "अस्वीकृत", "Reject"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectProofPay?.let { pay ->
        AlertDialog(
            onDismissRequest = { inspectProofPay = null },
            title = { Text(t(lang, "भुगतान प्रमाण — UTR: ${pay.utrReference}", "Payment Proof — UTR: ${pay.utrReference}")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Amount: ₹${pay.amountInr} • Ref: ${pay.referenceNote}", style = MaterialTheme.typography.bodySmall)
                    AsyncImage(
                        model = pay.proofUri,
                        contentDescription = "Uploaded payment proof",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectProofPay = null }) { Text(t(lang, "बंद करें", "Close")) }
            }
        )
    }

    rejectTarget?.let { pay ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text(t(lang, "भुगतान अस्वीकृत करें", "Reject Payment")) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(t(lang, "अस्वीकृति का कारण *", "Rejection Reason *")) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { onReject(pay.id, reason); rejectTarget = null },
                    enabled = reason.trim().length >= 4
                ) { Text(t(lang, "अस्वीकृत करें", "Reject")) }
            },
            dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUsersTab(
    lang: AppLang,
    isFullAdmin: Boolean,
    users: List<UserEntity>,
    workspaces: List<WorkspaceEntity>,
    plans: List<PlanEntity>,
    pages: List<PageEntity>,
    onGrantPlan: (Long, Long, Int?, Int?, Int?, String) -> Unit,
    onRevokeAccess: (Long, String) -> Unit,
    onToggleSuspend: (Long, Boolean) -> Unit,
    onChangeRole: (Long, String) -> Unit,
    onViewAsUser: (WorkspaceEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var grantTargetWs by remember { mutableStateOf<WorkspaceEntity?>(null) }
    var revokeTargetWs by remember { mutableStateOf<WorkspaceEntity?>(null) }

    val filteredUsers = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else users.filter {
            it.email.contains(searchQuery, ignoreCase = true) || it.displayName.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text(t(lang, "ईमेल या नाम से खोजें", "Search users by email or name")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(filteredUsers, key = { it.id }) { u ->
            val ws = workspaces.firstOrNull { it.ownerUserId == u.id }
            val wsPages = ws?.let { w -> pages.count { it.workspaceId == w.id } } ?: 0
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${u.email} • Pages: $wsPages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(u.role, if (u.role == UserRoles.ADMIN) BadgeTone.INFO else BadgeTone.NEUTRAL)
                            if (u.suspended) StatusPill("Suspended", BadgeTone.ERROR)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ws != null) {
                            OutlinedButton(onClick = { onViewAsUser(ws) }) {
                                Icon(Icons.Filled.Visibility, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(t(lang, "View as User (Read-Only)", "View as User"))
                            }
                        }
                        if (isFullAdmin && ws != null) {
                            Button(onClick = { grantTargetWs = ws }) {
                                Text(t(lang, "प्लान / लिमिट दें", "Grant Access"))
                            }
                            TextButton(onClick = { revokeTargetWs = ws }) {
                                Text(t(lang, "रद्द करें", "Revoke"))
                            }
                        }
                        if (isFullAdmin) {
                            TextButton(onClick = { onToggleSuspend(u.id, !u.suspended) }) {
                                Text(if (u.suspended) t(lang, "पुनः सक्रिय करें", "Reactivate") else t(lang, "निलंबित करें", "Suspend"))
                            }
                            TextButton(onClick = {
                                val nextRole = when (u.role) {
                                    UserRoles.USER -> UserRoles.SUPPORT
                                    UserRoles.SUPPORT -> UserRoles.ADMIN
                                    else -> UserRoles.USER
                                }
                                onChangeRole(u.id, nextRole)
                            }) {
                                Text(t(lang, "रोल बदलें", "Cycle Role"))
                            }
                        }
                    }
                }
            }
        }
    }

    grantTargetWs?.let { ws ->
        var selectedPlanId by remember { mutableStateOf(plans.firstOrNull { it.code == "STARTER" }?.id ?: plans.firstOrNull()?.id ?: 1L) }
        var days by remember { mutableStateOf("30") }
        var customPages by remember { mutableStateOf("") }
        var customSlots by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("Complimentary access granted by admin") }

        AlertDialog(
            onDismissRequest = { grantTargetWs = null },
            title = { Text(t(lang, "बिना भुगतान प्लान एक्सेस दें", "Grant Free / Paid Plan Access")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        plans.filter { !it.archived }.forEach { p ->
                            FilterChip(
                                selected = selectedPlanId == p.id,
                                onClick = { selectedPlanId = p.id },
                                label = { Text(p.nameEn) }
                            )
                        }
                    }
                    OutlinedTextField(value = days, onValueChange = { days = it.filter { c -> c.isDigit() } }, label = { Text(t(lang, "अवधि (दिन, 0 = अनलिमिटेड)", "Duration (days, 0 = none)")) }, singleLine = true)
                    OutlinedTextField(value = customPages, onValueChange = { customPages = it.filter { c -> c.isDigit() } }, label = { Text(t(lang, "कस्टम पेज लिमिट (वैकल्पिक)", "Custom Page Limit (optional)")) }, singleLine = true)
                    OutlinedTextField(value = customSlots, onValueChange = { customSlots = it.filter { c -> c.isDigit() } }, label = { Text(t(lang, "कस्टम Smart Tracking स्लॉट (वैकल्पिक)", "Custom Smart Tracking Slots (optional)")) }, singleLine = true)
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text(t(lang, "ऑडिट कारण *", "Audit Reason *")) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onGrantPlan(
                        ws.id,
                        selectedPlanId,
                        days.toIntOrNull()?.takeIf { it > 0 },
                        customPages.toIntOrNull(),
                        customSlots.toIntOrNull(),
                        reason
                    )
                    grantTargetWs = null
                }) { Text(t(lang, "एक्सेस दें", "Grant Access")) }
            },
            dismissButton = { TextButton(onClick = { grantTargetWs = null }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }

    revokeTargetWs?.let { ws ->
        var revokeReason by remember(ws.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { revokeTargetWs = null },
            title = { Text(t(lang, "एक्सेस रद्द करें (${ws.name})", "Revoke Plan Access (${ws.name})")) },
            text = {
                OutlinedTextField(
                    value = revokeReason,
                    onValueChange = { revokeReason = it },
                    label = { Text(t(lang, "ऑडिट कारण (आवश्यक) *", "Audit Reason (Required) *")) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeAccess(ws.id, revokeReason.trim())
                        revokeTargetWs = null
                    },
                    enabled = revokeReason.trim().length >= 4
                ) { Text(t(lang, "एक्सेस रद्द करें", "Revoke")) }
            },
            dismissButton = { TextButton(onClick = { revokeTargetWs = null }) { Text(t(lang, "वापस", "Cancel")) } }
        )
    }
}

@Composable
private fun AdminPlansTab(
    lang: AppLang,
    isFullAdmin: Boolean,
    plans: List<PlanEntity>,
    onSavePlan: (PlanEntity) -> Unit
) {
    var editingPlan by remember { mutableStateOf<PlanEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isFullAdmin) {
            item {
                Button(
                    onClick = {
                        editingPlan = PlanEntity(
                            code = "PRO",
                            nameHi = "प्रो प्लान",
                            nameEn = "Pro Plan",
                            descriptionHi = "10 लैंडिंग पेज • 5 Smart Tracking स्लॉट",
                            descriptionEn = "10 landing pages • 5 Smart Tracking slots",
                            priceInr = 1999,
                            durationDays = 30,
                            maxPages = 10,
                            maxSmartTrackingSlots = 5,
                            analyticsDays = 90,
                            csvExportEnabled = true,
                            customDomainEnabled = true
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t(lang, "नया प्लान बनाएं", "Create New Plan"))
                }
            }
        }
        items(plans, key = { it.id }) { plan ->
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${plan.nameEn} (${plan.code}) • ₹${plan.priceInr}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        StatusPill(
                            when {
                                plan.archived -> "Archived"
                                plan.active -> "Active"
                                else -> "Disabled"
                            },
                            if (plan.active && !plan.archived) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                    Text(
                        "Pages: ${plan.maxPages} • Smart Slots: ${plan.maxSmartTrackingSlots} • Days: ${plan.durationDays} • Analytics: ${plan.analyticsDays}d",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isFullAdmin) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { editingPlan = plan }) { Text(t(lang, "एडिट", "Edit")) }
                            TextButton(onClick = { onSavePlan(plan.copy(active = !plan.active)) }) {
                                Text(if (plan.active) t(lang, "बंद करें", "Disable") else t(lang, "चालू करें", "Enable"))
                            }
                            TextButton(onClick = { onSavePlan(plan.copy(archived = !plan.archived)) }) {
                                Text(if (plan.archived) t(lang, "अनआर्काइव", "Unarchive") else t(lang, "आर्काइव", "Archive"))
                            }
                        }
                    }
                }
            }
        }
    }

    editingPlan?.let { p ->
        var code by remember(p) { mutableStateOf(p.code) }
        var nameHi by remember(p) { mutableStateOf(p.nameHi) }
        var nameEn by remember(p) { mutableStateOf(p.nameEn) }
        var descHi by remember(p) { mutableStateOf(p.descriptionHi) }
        var descEn by remember(p) { mutableStateOf(p.descriptionEn) }
        var price by remember(p) { mutableStateOf(p.priceInr.toString()) }
        var duration by remember(p) { mutableStateOf(p.durationDays.toString()) }
        var maxPages by remember(p) { mutableStateOf(p.maxPages.toString()) }
        var maxSlots by remember(p) { mutableStateOf(p.maxSmartTrackingSlots.toString()) }
        var analyticsDays by remember(p) { mutableStateOf(p.analyticsDays.toString()) }
        var csvExport by remember(p) { mutableStateOf(p.csvExportEnabled) }
        var customDomain by remember(p) { mutableStateOf(p.customDomainEnabled) }

        AlertDialog(
            onDismissRequest = { editingPlan = null },
            title = { Text(if (p.id == 0L) t(lang, "नया प्लान", "New Plan") else t(lang, "प्लान एडिट करें", "Edit Plan")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, singleLine = true)
                    OutlinedTextField(value = nameHi, onValueChange = { nameHi = it }, label = { Text("Name (Hindi)") }, singleLine = true)
                    OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("Name (English)") }, singleLine = true)
                    OutlinedTextField(value = descHi, onValueChange = { descHi = it }, label = { Text("Description (Hindi)") })
                    OutlinedTextField(value = descEn, onValueChange = { descEn = it }, label = { Text("Description (English)") })
                    OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Price (INR)") }, singleLine = true)
                    OutlinedTextField(value = duration, onValueChange = { duration = it.filter { c -> c.isDigit() } }, label = { Text("Duration (Days)") }, singleLine = true)
                    OutlinedTextField(value = maxPages, onValueChange = { maxPages = it.filter { c -> c.isDigit() } }, label = { Text("Max Landing Pages") }, singleLine = true)
                    OutlinedTextField(value = maxSlots, onValueChange = { maxSlots = it.filter { c -> c.isDigit() } }, label = { Text("Max Smart Tracking Slots") }, singleLine = true)
                    OutlinedTextField(value = analyticsDays, onValueChange = { analyticsDays = it.filter { c -> c.isDigit() } }, label = { Text("Analytics History Days") }, singleLine = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t(lang, "CSV एक्सपोर्ट अनुमति", "CSV Export Enabled"), style = MaterialTheme.typography.bodySmall)
                        Switch(checked = csvExport, onCheckedChange = { csvExport = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t(lang, "कस्टम डोमेन अनुमति", "Custom Domain Enabled"), style = MaterialTheme.typography.bodySmall)
                        Switch(checked = customDomain, onCheckedChange = { customDomain = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePlan(
                        p.copy(
                            code = code.trim().uppercase(),
                            nameHi = nameHi.trim(),
                            nameEn = nameEn.trim(),
                            descriptionHi = descHi.trim(),
                            descriptionEn = descEn.trim(),
                            priceInr = price.toIntOrNull() ?: 0,
                            durationDays = duration.toIntOrNull() ?: 30,
                            maxPages = maxPages.toIntOrNull() ?: 3,
                            maxSmartTrackingSlots = maxSlots.toIntOrNull() ?: 0,
                            analyticsDays = analyticsDays.toIntOrNull() ?: 7,
                            csvExportEnabled = csvExport,
                            customDomainEnabled = customDomain
                        )
                    )
                    editingPlan = null
                }) { Text(t(lang, "सहेजें", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editingPlan = null }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }
}

@Composable
private fun AdminHealthAndLogsTab(
    lang: AppLang,
    isFullAdmin: Boolean,
    settings: AppSettingsEntity,
    pages: List<PageEntity>,
    domains: List<DomainEntity>,
    telegramConnections: List<TelegramConnectionEntity>,
    metaEvents: List<MetaEventEntity>,
    auditLogs: List<AuditLogEntity>,
    onSaveSettings: (AppSettingsEntity) -> Unit,
    onRetryMetaEvent: (Long) -> Unit
) {
    var signupEnabled by remember(settings) { mutableStateOf(settings.signupEnabled) }
    var brandName by remember(settings) { mutableStateOf(settings.brandName) }
    var publicHostingUrl by remember(settings) { mutableStateOf(settings.publicHostingBaseUrl) }
    var maintHi by remember(settings) { mutableStateOf(settings.maintenanceBannerHi) }
    var maintEn by remember(settings) { mutableStateOf(settings.maintenanceBannerEn) }
    var privacyHi by remember(settings) { mutableStateOf(settings.privacyTextHi) }
    var privacyEn by remember(settings) { mutableStateOf(settings.privacyTextEn) }
    var retentionDays by remember(settings) { mutableStateOf(settings.dataRetentionDays.toString()) }

    val failedMeta = metaEvents.filter { it.status == MetaEventStatuses.FAILED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t(lang, "सिस्टम स्वास्थ्य सारांश", "Platform Health Summary"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Pages: ${pages.size} • Domains: ${domains.size} • Telegram Bots: ${telegramConnections.size} • Failed Meta Events: ${failedMeta.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (telegramConnections.isNotEmpty()) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(t(lang, "Telegram बॉट व Webhook स्वास्थ्य (सीक्रेट मास्क)", "Telegram Bot & Webhook Health (Secrets Masked)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        telegramConnections.take(10).forEach { c ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${c.name} (${c.botTokenMask})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Perm: ${c.permissionStatus} • Webhook: ${c.webhookStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(if (c.disconnected) "OFF" else c.webhookStatus, if (!c.disconnected && c.webhookStatus == "CONFIGURED") BadgeTone.SUCCESS else BadgeTone.WARNING)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        if (domains.isNotEmpty()) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(t(lang, "कस्टम डोमेन स्थिति", "Custom Domains Status"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        domains.take(10).forEach { d ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.hostname, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text("DNS: ${d.verificationStatus} • SSL: ${d.sslStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(d.verificationStatus, if (d.verificationStatus == "VERIFIED") BadgeTone.SUCCESS else BadgeTone.WARNING)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        if (isFullAdmin) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t(lang, "प्लेटफ़ॉर्म सेटिंग्स", "Platform Settings"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(t(lang, "नए साइन-अप चालू रखें", "Allow New Signups"))
                            Switch(checked = signupEnabled, onCheckedChange = { signupEnabled = it })
                        }
                        OutlinedTextField(value = brandName, onValueChange = { brandName = it }, label = { Text(t(lang, "ब्रांड नाम", "Brand Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = publicHostingUrl, onValueChange = { publicHostingUrl = it }, label = { Text("Global Public Hosting Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = maintHi, onValueChange = { maintHi = it }, label = { Text("मेंटेनेंस बैनर (हिन्दी)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = maintEn, onValueChange = { maintEn = it }, label = { Text("Maintenance Banner (English)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = privacyHi, onValueChange = { privacyHi = it }, label = { Text("प्राइवेसी टेक्स्ट (हिन्दी)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = privacyEn, onValueChange = { privacyEn = it }, label = { Text("Privacy Policy Text (English)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = retentionDays, onValueChange = { retentionDays = it.filter { c -> c.isDigit() } }, label = { Text("Data Retention (Days)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                onSaveSettings(
                                    settings.copy(
                                        signupEnabled = signupEnabled,
                                        brandName = brandName.trim().ifBlank { "Page Sathi" },
                                        publicHostingBaseUrl = publicHostingUrl.trim().trimEnd('/'),
                                        maintenanceBannerHi = maintHi.trim(),
                                        maintenanceBannerEn = maintEn.trim(),
                                        privacyTextHi = privacyHi.trim(),
                                        privacyTextEn = privacyEn.trim(),
                                        dataRetentionDays = retentionDays.toIntOrNull()?.coerceIn(7, 365) ?: 90
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(t(lang, "सेटिंग्स सहेजें", "Save Platform Settings")) }
                    }
                }
            }
        }

        if (failedMeta.isNotEmpty()) {
            item {
                Text(t(lang, "Meta रिट्राई क्यू (${failedMeta.size})", "Meta Retry Queue (${failedMeta.size})"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(failedMeta.take(10), key = { it.id }) { ev ->
                PageSathiCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ev.eventName} • Code ${ev.lastErrorCode}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(ev.lastErrorMessage, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { onRetryMetaEvent(ev.id) }) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                }
            }
        }

        item {
            Text(t(lang, "ऑडिट लॉग्स (सीक्रेट मास्क किए गए)", "Audit Logs (Secrets Masked)"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        items(auditLogs.take(40), key = { it.id }) { log ->
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        StatusPill(log.actorRole, BadgeTone.NEUTRAL)
                    }
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
