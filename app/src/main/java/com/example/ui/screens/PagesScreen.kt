package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.PageEntity
import com.example.data.db.PageModes
import com.example.data.db.PageStatuses
import com.example.data.db.PermissionStatuses
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.TrackingMethods
import com.example.data.db.WebhookStatuses
import com.example.data.model.PageTemplatesCatalog
import com.example.data.repo.EffectiveEntitlement
import com.example.data.repo.PageCreationRequest
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.Icon3DBadge
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PagesScreen(
    lang: AppLang,
    pages: List<PageEntity>,
    telegramConnections: List<TelegramConnectionEntity>,
    entitlement: EffectiveEntitlement?,
    publicBaseUrl: String,
    onCreatePage: (PageCreationRequest, (PageEntity) -> Unit) -> Unit,
    onOpenVisualEditor: (PageEntity) -> Unit,
    onOpenHtmlManager: (PageEntity) -> Unit,
    onPublish: (Long) -> Unit,
    onUnpublish: (Long) -> Unit,
    onDuplicate: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onMoveSlot: (Long, Long, Long?) -> Unit,
    onNavigateToTelegram: () -> Unit,
    onCopiedHint: () -> Unit
) {
    var showCreateWizard by remember { mutableStateOf(false) }
    var swapTargetPage by remember { mutableStateOf<PageEntity?>(null) }
    val clipboard = LocalClipboardManager.current

    val maxPages = entitlement?.maxPages ?: 3
    val maxSlots = entitlement?.maxSmartTrackingSlots ?: 0
    val activeSmartPages = pages.filter { it.trackingMethod == TrackingMethods.SMART_TRACKING }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateWizard = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_create_page")
            ) {
                Icon(Icons.Filled.Add, contentDescription = t(lang, "नया पेज", "New Page"))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PageSathiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t(lang, "आपके लैंडिंग पेज", "Your Landing Pages"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(
                                    lang,
                                    "पेज: ${pages.size}/$maxPages • Smart Tracking स्लॉट: ${activeSmartPages.size}/$maxSlots",
                                    "Pages: ${pages.size}/$maxPages • Smart Tracking Slots: ${activeSmartPages.size}/$maxSlots"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showCreateWizard = true },
                            modifier = Modifier.testTag("create_page_header_btn")
                        ) {
                            Text(t(lang, "+ नया पेज", "+ New Page"))
                        }
                    }
                }
            }

            if (pages.isEmpty()) {
                item {
                    PageSathiCard {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
                        ) {
                            Icon3DBadge(R.drawable.img_icon_3d_builder, "Empty pages", size = 64.dp)
                            Text(
                                text = t(lang, "अपना पहला ट्रैक किया गया पेज बनाएं", "Create your first tracked landing page"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(
                                    lang,
                                    "8 तैयार टेम्पलेट्स के साथ Visual Builder चुनें या अपनी index.html और एसेट्स अपलोड करें।",
                                    "Pick from 8 ready templates in the Visual Builder or upload custom HTML/CSS/ZIP files."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { showCreateWizard = true }) {
                                Text(t(lang, "पेज बनाना शुरू करें", "Start Creating"))
                            }
                        }
                    }
                }
            } else {
                items(pages, key = { it.id }) { page ->
                    val boundConn = telegramConnections.firstOrNull { it.id == page.telegramConnectionId }
                    val connChanged = boundConn != null &&
                        page.trackingMethod == TrackingMethods.SMART_TRACKING &&
                        page.telegramConnVersionSnapshot > 0 &&
                        boundConn.connectionVersion != page.telegramConnVersionSnapshot

                    PageSathiCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = if (page.mode == PageModes.HTML) Icons.Filled.Code else Icons.AutoMirrored.Filled.ViewQuilt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(page.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (publicBaseUrl.isNotBlank()) "${publicBaseUrl.trimEnd('/')}/p/${page.slug}"
                                            else "/p/${page.slug} (${PageSathiCopy.setupRequired(lang)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    text = when (page.status) {
                                        PageStatuses.PUBLISHED -> t(lang, "प्रकाशित", "Published")
                                        PageStatuses.UNPUBLISHED -> t(lang, "अनपब्लिश", "Unpublished")
                                        else -> t(lang, "ड्राफ़्ट", "Draft")
                                    },
                                    tone = when (page.status) {
                                        PageStatuses.PUBLISHED -> BadgeTone.SUCCESS
                                        PageStatuses.UNPUBLISHED -> BadgeTone.WARNING
                                        else -> BadgeTone.NEUTRAL
                                    }
                                )
                            }

                            // Badges for tracking, Telegram, Meta, published time
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusPill(
                                    text = when (page.trackingMethod) {
                                        TrackingMethods.SMART_TRACKING -> "Smart Tracking"
                                        TrackingMethods.META_PIXEL -> "Meta Pixel"
                                        else -> t(lang, "नो ट्रैकिंग", "No Tracking")
                                    },
                                    tone = if (page.trackingMethod == TrackingMethods.SMART_TRACKING) BadgeTone.INFO else BadgeTone.NEUTRAL
                                )
                                StatusPill(
                                    text = boundConn?.let { "TG: ${it.name}" } ?: t(lang, "TG: जुड़ा नहीं", "TG: Not connected"),
                                    tone = if (boundConn != null && !boundConn.disconnected) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                                StatusPill(
                                    text = if (page.metaOverrideEnabled && page.metaPixelId.isNotBlank()) "Meta: ${page.metaPixelId}"
                                    else t(lang, "Meta: डिफ़ॉल्ट", "Meta: Workspace Default"),
                                    tone = BadgeTone.NEUTRAL
                                )
                            }

                            Text(
                                text = t(
                                    lang,
                                    "अंतिम प्रकाशन: ${formatTimestamp(page.lastPublishedAt)}",
                                    "Last published: ${formatTimestamp(page.lastPublishedAt)}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Smart Tracking Link box or Setup Required notice
                            if (page.trackingMethod == TrackingMethods.SMART_TRACKING) {
                                if (!page.smartTrackingUrl.isNullOrBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = PageSathiCopy.pasteSmartLinkHint(lang),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = page.smartTrackingUrl,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(page.smartTrackingUrl))
                                                    onCopiedHint()
                                                }
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(t(lang, "कॉपी", "Copy"))
                                            }
                                        }
                                    }
                                } else if (!page.linkGenerationError.isNullOrBlank()) {
                                    SetupRequiredNotice(
                                        title = PageSathiCopy.setupRequired(lang),
                                        instructions = page.linkGenerationError,
                                        actionLabel = t(lang, "Telegram कनेक्ट करें", "Connect Telegram"),
                                        onAction = onNavigateToTelegram
                                    )
                                }
                                if (connChanged) {
                                    SetupRequiredNotice(
                                        title = t(lang, "Telegram कनेक्शन बदल गया है", "Telegram connection changed"),
                                        instructions = t(
                                            lang,
                                            "पेज एडिटर में जाकर Smart Tracking लिंक को सुरक्षित रूप से रीजनरेट करें।",
                                            "Open the page editor to regenerate this page's Smart Tracking link safely."
                                        )
                                    )
                                }
                            }

                            HorizontalDivider()

                            // Actions row
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (page.mode == PageModes.HTML) onOpenHtmlManager(page)
                                        else onOpenVisualEditor(page)
                                    },
                                    modifier = Modifier.testTag("edit_page_${page.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (page.mode == PageModes.HTML) t(lang, "HTML फ़ाइलें", "HTML Files") else t(lang, "एडिटर", "Builder"))
                                }
                                if (page.status == PageStatuses.PUBLISHED) {
                                    OutlinedButton(onClick = { onUnpublish(page.id) }) {
                                        Text(t(lang, "अनपब्लिश", "Unpublish"))
                                    }
                                } else {
                                    OutlinedButton(onClick = { onPublish(page.id) }) {
                                        Icon(Icons.Filled.Public, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(t(lang, "पब्लिश", "Publish"))
                                    }
                                }
                                if (page.trackingMethod != TrackingMethods.SMART_TRACKING && maxSlots > 0 && activeSmartPages.isNotEmpty()) {
                                    OutlinedButton(onClick = { swapTargetPage = page }) {
                                        Icon(Icons.Filled.SwapHoriz, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(t(lang, "स्लॉट शिफ़्ट करें", "Move Slot Here"))
                                    }
                                }
                                TextButton(onClick = { onDuplicate(page.id) }) {
                                    Text(t(lang, "कॉपी बनाएं", "Duplicate"))
                                }
                                TextButton(onClick = { onDelete(page.id) }) {
                                    Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text(t(lang, "हटाएं", "Delete"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateWizard) {
        CreatePageWizardDialog(
            lang = lang,
            telegramConnections = telegramConnections,
            usedSlots = activeSmartPages.size,
            maxSlots = maxSlots,
            onDismiss = { showCreateWizard = false },
            onNavigateToTelegram = {
                showCreateWizard = false
                onNavigateToTelegram()
            },
            onCreate = { req ->
                onCreatePage(req) { created ->
                    showCreateWizard = false
                    if (created.mode == PageModes.HTML) onOpenHtmlManager(created)
                    else onOpenVisualEditor(created)
                }
            }
        )
    }

    swapTargetPage?.let { target ->
        val currentHolder = activeSmartPages.firstOrNull()
        if (currentHolder != null) {
            AlertDialog(
                onDismissRequest = { swapTargetPage = null },
                title = { Text(t(lang, "Smart Tracking स्लॉट शिफ़्ट करें", "Move Smart Tracking Slot")) },
                text = {
                    Text(
                        t(
                            lang,
                            "आपके प्लान में $maxSlots सक्रिय Smart Tracking स्लॉट है। क्या आप '${currentHolder.name}' पर Smart Tracking बंद करके '${target.name}' पर चालू करना चाहते हैं?",
                            "Your plan allows $maxSlots active Smart Tracking slot(s). Turn Smart Tracking OFF on '${currentHolder.name}' and enable it on '${target.name}'?"
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onMoveSlot(currentHolder.id, target.id, target.telegramConnectionId ?: currentHolder.telegramConnectionId)
                            swapTargetPage = null
                        }
                    ) {
                        Text(t(lang, "हाँ, स्लॉट शिफ़्ट करें", "Yes, Move Slot"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { swapTargetPage = null }) { Text(t(lang, "रद्द करें", "Cancel")) }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatePageWizardDialog(
    lang: AppLang,
    telegramConnections: List<TelegramConnectionEntity>,
    usedSlots: Int,
    maxSlots: Int,
    onDismiss: () -> Unit,
    onNavigateToTelegram: () -> Unit,
    onCreate: (PageCreationRequest) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var slug by remember { mutableStateOf("") }
    var subdomain by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(PageModes.VISUAL) }
    var templateId by remember { mutableStateOf("trading_forex") }
    var trackingMethod by remember { mutableStateOf(TrackingMethods.NONE) }
    var selectedConnId by remember { mutableStateOf<Long?>(telegramConnections.firstOrNull()?.id) }
    var metaOverride by remember { mutableStateOf(false) }
    var metaPixelId by remember { mutableStateOf("") }
    var metaCapiToken by remember { mutableStateOf("") }

    val selectedConn = telegramConnections.firstOrNull { it.id == selectedConnId }
    val connReady = selectedConn != null && !selectedConn.disconnected &&
        selectedConn.permissionStatus == PermissionStatuses.VERIFIED &&
        selectedConn.webhookStatus == WebhookStatuses.CONFIGURED
    val slotAvailable = usedSlots < maxSlots

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t(lang, "नया लैंडिंग पेज बनाएं", "Create Landing Page"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(t(lang, "पेज का नाम *", "Page Name *")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wizard_page_name_input")
                )
                OutlinedTextField(
                    value = slug,
                    onValueChange = { slug = it },
                    label = { Text(t(lang, "URL पाथ (वैकल्पिक)", "URL Path / Slug (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subdomain,
                    onValueChange = { subdomain = it },
                    label = { Text(t(lang, "सबडोमेन (वैकल्पिक)", "Subdomain (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(t(lang, "1. पेज मोड चुनें", "1. Choose Page Mode"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == PageModes.VISUAL,
                        onClick = { mode = PageModes.VISUAL },
                        label = { Text(t(lang, "Visual Builder", "Visual Builder")) }
                    )
                    FilterChip(
                        selected = mode == PageModes.HTML,
                        onClick = { mode = PageModes.HTML },
                        label = { Text(t(lang, "HTML अपलोड", "HTML Upload")) }
                    )
                }

                if (mode == PageModes.VISUAL) {
                    Text(t(lang, "टेम्पलेट चुनें (8 श्रेणियां + खाली)", "Select Template (8 niches + Blank)"), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PageTemplatesCatalog.allTemplates.forEach { tpl ->
                            FilterChip(
                                selected = templateId == tpl.id,
                                onClick = { templateId = tpl.id },
                                label = { Text(if (lang == AppLang.HI) tpl.categoryHi else tpl.categoryEn) }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text(t(lang, "2. ट्रैकिंग तरीका चुनें", "2. Tracking Method"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = trackingMethod == TrackingMethods.NONE,
                        onClick = { trackingMethod = TrackingMethods.NONE },
                        label = { Text(t(lang, "No tracking (कोई ट्रैकिंग नहीं)", "No tracking")) }
                    )
                    FilterChip(
                        selected = trackingMethod == TrackingMethods.META_PIXEL,
                        onClick = { trackingMethod = TrackingMethods.META_PIXEL },
                        label = { Text(t(lang, "Normal Meta Pixel", "Normal Meta Pixel")) }
                    )
                    FilterChip(
                        selected = trackingMethod == TrackingMethods.SMART_TRACKING,
                        onClick = { trackingMethod = TrackingMethods.SMART_TRACKING },
                        label = {
                            Text(
                                t(
                                    lang,
                                    "Smart Tracking — Telegram रिक्वेस्ट + Meta CAPI ($usedSlots/$maxSlots)",
                                    "Smart Tracking — Telegram request + Meta CAPI ($usedSlots/$maxSlots)"
                                )
                            )
                        }
                    )
                }

                if (trackingMethod == TrackingMethods.SMART_TRACKING) {
                    if (!slotAvailable) {
                        SetupRequiredNotice(
                            title = t(lang, "Smart Tracking स्लॉट सीमा पूरी", "Smart Tracking slot limit reached"),
                            instructions = t(
                                lang,
                                "Starter प्लान (₹799/माह) अपग्रेड करें या पुराने पेज से स्लॉट शिफ़्ट करें।",
                                "Upgrade to Starter (₹799/mo) or move your active slot from an existing page."
                            )
                        )
                    } else if (telegramConnections.isEmpty()) {
                        SetupRequiredNotice(
                            title = t(lang, "Telegram बॉट जुड़ा नहीं है", "Telegram bot not connected"),
                            instructions = t(
                                lang,
                                "आप इसे ड्राफ़्ट के रूप में सहेज सकते हैं और फिर Telegram कनेक्ट कर सकते हैं। जब तक कनेक्शन तैयार न हो, कोई नकली लिंक नहीं दिखाया जाएगा।",
                                "You can save as Draft now and connect Telegram next. No fake working link will be shown until Telegram is verified."
                            ),
                            actionLabel = t(lang, "Telegram कनेक्ट करें", "Connect Telegram"),
                            onAction = onNavigateToTelegram
                        )
                    } else {
                        Text(t(lang, "Telegram बॉट/चैनल चुनें", "Select Telegram Bot / Channel"), style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            telegramConnections.forEach { c ->
                                FilterChip(
                                    selected = selectedConnId == c.id,
                                    onClick = { selectedConnId = c.id },
                                    label = { Text(c.name) }
                                )
                            }
                        }
                        if (connReady) {
                            StatusPill(
                                t(lang, "कनेक्शन तैयार — Smart Tracking लिंक अपने आप बनेगा!", "Connection ready — Smart Tracking link will auto-generate!"),
                                BadgeTone.SUCCESS
                            )
                        } else {
                            SetupRequiredNotice(
                                title = PageSathiCopy.setupRequired(lang),
                                instructions = t(
                                    lang,
                                    "इस बॉट का Permission Test और Webhook सेटअप पूरा नहीं है। पेज ड्राफ़्ट के रूप में सहेजा जाएगा।",
                                    "Complete Permission Test & Webhook Setup for this bot first. Page will save as Draft."
                                )
                            )
                        }
                    }
                }

                if (trackingMethod != TrackingMethods.NONE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t(lang, "पेज-स्तरीय Meta ओवरराइड", "Page-level Meta Override"), style = MaterialTheme.typography.bodySmall)
                        Switch(checked = metaOverride, onCheckedChange = { metaOverride = it })
                    }
                    if (metaOverride) {
                        OutlinedTextField(
                            value = metaPixelId,
                            onValueChange = { metaPixelId = it },
                            label = { Text("Meta Pixel ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = metaCapiToken,
                            onValueChange = { metaCapiToken = it },
                            label = { Text("Meta CAPI Token (Encrypted)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        PageCreationRequest(
                            name = name,
                            slug = slug,
                            subdomain = subdomain,
                            mode = mode,
                            templateId = templateId,
                            trackingMethod = trackingMethod,
                            telegramConnectionId = selectedConnId,
                            metaOverrideEnabled = metaOverride,
                            metaPixelId = metaPixelId,
                            metaCapiToken = metaCapiToken
                        )
                    )
                },
                enabled = name.trim().length >= 2 && (trackingMethod != TrackingMethods.SMART_TRACKING || slotAvailable),
                modifier = Modifier.testTag("wizard_create_submit_btn")
            ) {
                Text(t(lang, "पेज बनाएं", "Create Page"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t(lang, "रद्द करें", "Cancel")) }
        }
    )
}
