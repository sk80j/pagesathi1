package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.db.PageEntity
import com.example.data.db.PageStatuses
import com.example.data.db.TelegramConnectionEntity
import com.example.data.db.TrackingMethods
import com.example.data.model.BuilderBlock
import com.example.data.model.BuilderBlockType
import com.example.data.model.BuilderSerializer
import com.example.data.storage.PageFileStorage
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SandboxedHtmlPreviewWebView
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VisualBuilderScreen(
    lang: AppLang,
    page: PageEntity,
    storage: PageFileStorage,
    telegramConnections: List<TelegramConnectionEntity>,
    defaultMetaPixelId: String,
    onBack: () -> Unit,
    onSaveDraft: (PageEntity, String?) -> Unit,
    onPublish: (Long) -> Unit,
    onRegenerateLink: (Long) -> Unit,
    onCopiedHint: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Blocks, 1=Preview, 2=Settings
    var previewDevice by remember { mutableIntStateOf(0) } // 0=Mobile, 1=Tablet, 2=Desktop
    var blocks by remember(page.id, page.draftBlocksJson) {
        mutableStateOf(BuilderSerializer.fromJson(page.draftBlocksJson))
    }

    // Settings fields
    var pageName by remember(page.id) { mutableStateOf(page.name) }
    var slug by remember(page.id) { mutableStateOf(page.slug) }
    var subdomain by remember(page.id) { mutableStateOf(page.subdomain) }
    var seoTitle by remember(page.id) { mutableStateOf(page.seoTitle) }
    var seoDesc by remember(page.id) { mutableStateOf(page.seoDescription) }
    var faviconUrl by remember(page.id) { mutableStateOf(page.faviconUrl) }
    var ogImageUrl by remember(page.id) { mutableStateOf(page.ogImageUrl) }
    var metaOverride by remember(page.id) { mutableStateOf(page.metaOverrideEnabled) }
    var metaPixelId by remember(page.id) { mutableStateOf(page.metaPixelId) }
    var newMetaCapiToken by remember(page.id) { mutableStateOf("") }
    var metaEventName by remember(page.id) { mutableStateOf(page.metaEventName) }
    var metaTestCode by remember(page.id) { mutableStateOf(page.metaTestCode) }
    var metaTestMode by remember(page.id) { mutableStateOf(page.metaTestMode) }
    var metaAutoClickOff by remember(page.id) { mutableStateOf(page.metaAutoClickOff) }
    var selectedTelegramConnId by remember(page.id) { mutableStateOf(page.telegramConnectionId) }

    val clipboard = LocalClipboardManager.current
    val boundConn = telegramConnections.firstOrNull { it.id == selectedTelegramConnId }
    val connChanged = boundConn != null &&
        page.trackingMethod == TrackingMethods.SMART_TRACKING &&
        page.telegramConnVersionSnapshot > 0 &&
        boundConn.connectionVersion != page.telegramConnVersionSnapshot

    fun buildUpdatedEntity(): PageEntity = page.copy(
        name = pageName.trim().ifBlank { page.name },
        slug = slug.trim().ifBlank { page.slug },
        subdomain = subdomain.trim().lowercase(),
        seoTitle = seoTitle.trim(),
        seoDescription = seoDesc.trim(),
        faviconUrl = faviconUrl.trim(),
        ogImageUrl = ogImageUrl.trim(),
        telegramConnectionId = selectedTelegramConnId,
        metaOverrideEnabled = metaOverride,
        metaPixelId = metaPixelId.trim(),
        metaEventName = metaEventName.ifBlank { "Subscribe" },
        metaTestCode = metaTestCode.trim(),
        metaTestMode = metaTestMode,
        metaAutoClickOff = metaAutoClickOff,
        draftBlocksJson = BuilderSerializer.toJson(blocks)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(page.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (page.status == PageStatuses.PUBLISHED) t(lang, "लाइव पेज • बदलाव Publish पर लागू होंगे", "Live • Edits go live on Publish")
                            else t(lang, "ड्राफ़्ट • Visual Builder", "Draft • Visual Builder"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onSaveDraft(buildUpdatedEntity(), newMetaCapiToken.takeIf { it.isNotBlank() }) },
                        modifier = Modifier.testTag("builder_save_draft_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = t(lang, "ड्राफ़्ट सहेजें", "Save Draft"))
                    }
                    Button(
                        onClick = {
                            onSaveDraft(buildUpdatedEntity(), newMetaCapiToken.takeIf { it.isNotBlank() })
                            onPublish(page.id)
                        },
                        modifier = Modifier.padding(end = 8.dp).testTag("builder_publish_btn")
                    ) {
                        Icon(Icons.Filled.Public, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t(lang, "पब्लिश", "Publish"))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(t(lang, "ब्लॉक्स (12)", "Blocks (12)")) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(t(lang, "प्रीव्यू", "Preview")) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(t(lang, "SEO व Meta", "SEO & Meta")) })
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Smart Tracking Link Panel inside Editor
                        if (page.trackingMethod == TrackingMethods.SMART_TRACKING) {
                            item {
                                PageSathiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = t(lang, "पेज Smart Tracking लिंक", "Page Smart Tracking Link"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            StatusPill(
                                                if (!page.smartTrackingUrl.isNullOrBlank()) t(lang, "सक्रिय", "Ready") else PageSathiCopy.setupRequired(lang),
                                                if (!page.smartTrackingUrl.isNullOrBlank()) BadgeTone.SUCCESS else BadgeTone.WARNING
                                            )
                                        }
                                        if (!page.smartTrackingUrl.isNullOrBlank()) {
                                            Text(PageSathiCopy.pasteSmartLinkHint(lang), style = MaterialTheme.typography.bodySmall)
                                            Text(page.smartTrackingUrl, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboard.setText(AnnotatedString(page.smartTrackingUrl))
                                                        onCopiedHint()
                                                    },
                                                    modifier = Modifier.testTag("builder_copy_smart_link_btn")
                                                ) {
                                                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(t(lang, "लिंक कॉपी करें", "Copy Link"))
                                                }
                                                OutlinedButton(onClick = { onRegenerateLink(page.id) }) {
                                                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(t(lang, "रीजनरेट", "Regenerate"))
                                                }
                                            }
                                        } else {
                                            SetupRequiredNotice(
                                                title = PageSathiCopy.setupRequired(lang),
                                                instructions = page.linkGenerationError ?: t(
                                                    lang,
                                                    "पहले Telegram बॉट और Webhook सत्यापित करें, फिर Retry दबाएं।",
                                                    "Verify Telegram bot & webhook first, then tap Retry."
                                                ),
                                                actionLabel = t(lang, "लिंक पुनः बनाएं (Retry)", "Retry Link Generation"),
                                                onAction = { onRegenerateLink(page.id) }
                                            )
                                        }
                                        if (connChanged) {
                                            SetupRequiredNotice(
                                                title = t(lang, "Telegram कनेक्शन बदला गया", "Telegram connection updated"),
                                                instructions = t(
                                                    lang,
                                                    "पेज को खोए बिना सुरक्षित रूप से लिंक अपडेट करने के लिए रीजनरेट दबाएं।",
                                                    "Regenerate the Smart Tracking link safely without losing your page."
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Add Element Palette (All 12 required elements!)
                        item {
                            PageSathiCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = t(lang, "एलिमेंट जोड़ें (12 विकल्प)", "Add Elements (All 12 Types)"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        BuilderBlockType.entries.forEach { blockType ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    val defaultBlock = BuilderBlock(
                                                        type = blockType.name,
                                                        title = if (lang == AppLang.HI) blockType.labelHi else blockType.labelEn,
                                                        body = if (blockType == BuilderBlockType.LIST) "पहला बिंदु\nदूसरा बिंदु" else "",
                                                        url = if (blockType == BuilderBlockType.BUTTON) page.smartTrackingUrl.orEmpty() else "",
                                                        isJoinCta = blockType == BuilderBlockType.BUTTON
                                                    )
                                                    blocks = blocks + defaultBlock
                                                },
                                                label = { Text("+ ${if (lang == AppLang.HI) blockType.labelHi else blockType.labelEn}") }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Editable & Reorderable Blocks List
                        itemsIndexed(blocks, key = { _, b -> b.id }) { index, block ->
                            val blockEnum = BuilderBlockType.entries.firstOrNull { it.name == block.type }
                            PageSathiCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusPill(
                                            text = "#${index + 1} ${blockEnum?.let { if (lang == AppLang.HI) it.labelHi else it.labelEn } ?: block.type}",
                                            tone = if (block.type == BuilderBlockType.BUTTON.name) BadgeTone.INFO else BadgeTone.NEUTRAL
                                        )
                                        Row {
                                            IconButton(
                                                enabled = index > 0,
                                                onClick = {
                                                    val mutable = blocks.toMutableList()
                                                    val item = mutable.removeAt(index)
                                                    mutable.add(index - 1, item)
                                                    blocks = mutable
                                                }
                                            ) { Icon(Icons.Filled.ArrowUpward, "Move up") }
                                            IconButton(
                                                enabled = index < blocks.lastIndex,
                                                onClick = {
                                                    val mutable = blocks.toMutableList()
                                                    val item = mutable.removeAt(index)
                                                    mutable.add(index + 1, item)
                                                    blocks = mutable
                                                }
                                            ) { Icon(Icons.Filled.ArrowDownward, "Move down") }
                                            IconButton(
                                                onClick = { blocks = blocks.filterNot { it.id == block.id } }
                                            ) { Icon(Icons.Filled.Delete, "Delete block", tint = MaterialTheme.colorScheme.error) }
                                        }
                                    }

                                    if (block.type != BuilderBlockType.SPACER.name && block.type != BuilderBlockType.FOOTER.name) {
                                        OutlinedTextField(
                                            value = block.title,
                                            onValueChange = { v ->
                                                blocks = blocks.map { if (it.id == block.id) it.copy(title = v) else it }
                                            },
                                            label = { Text(t(lang, "शीर्षक / बटन टेक्स्ट", "Title / Button Label")) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    if (block.type in setOf(
                                            BuilderBlockType.TEXT.name,
                                            BuilderBlockType.LIST.name,
                                            BuilderBlockType.CONTENT_BOX.name,
                                            BuilderBlockType.FAQ.name,
                                            BuilderBlockType.TESTIMONIAL.name,
                                            BuilderBlockType.FOOTER.name
                                        )
                                    ) {
                                        OutlinedTextField(
                                            value = block.body,
                                            onValueChange = { v ->
                                                blocks = blocks.map { if (it.id == block.id) it.copy(body = v) else it }
                                            },
                                            label = { Text(t(lang, "विवरण (लिस्ट के लिए नई लाइन)", "Body Content (one line per bullet for List)")) },
                                            minLines = 2,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    if (block.type in setOf(BuilderBlockType.BUTTON.name, BuilderBlockType.IMAGE.name, BuilderBlockType.VIDEO.name)) {
                                        OutlinedTextField(
                                            value = block.url,
                                            onValueChange = { v ->
                                                blocks = blocks.map { if (it.id == block.id) it.copy(url = v) else it }
                                            },
                                            label = { Text(t(lang, "लिंक / मीडिया URL", "Target Link / Media URL")) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    // 1-step Apply Smart Tracking Link on Join Button!
                                    if (block.type == BuilderBlockType.BUTTON.name && !page.smartTrackingUrl.isNullOrBlank()) {
                                        Button(
                                            onClick = {
                                                blocks = blocks.map {
                                                    if (it.id == block.id) it.copy(url = page.smartTrackingUrl, isJoinCta = true) else it
                                                }
                                            },
                                            modifier = Modifier.testTag("apply_smart_link_btn_${block.id}")
                                        ) {
                                            Icon(Icons.Filled.Link, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(t(lang, "1-क्लिक में Smart Tracking लिंक लगाएं", "Apply Page Smart Tracking Link (1-Step)"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Desktop / Tablet / Mobile Preview Tab
                    val previewHtml = remember(blocks, page, defaultMetaPixelId) {
                        storage.renderVisualBlocksToHtml(
                            page = buildUpdatedEntity(),
                            blocks = blocks,
                            metaPixelId = if (metaOverride && metaPixelId.isNotBlank()) metaPixelId else defaultMetaPixelId,
                            disableAutoClickEvents = metaAutoClickOff,
                            isPreview = true
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = previewDevice == 0, onClick = { previewDevice = 0 }, label = { Text(t(lang, "मोबाइल", "Mobile")) })
                                FilterChip(selected = previewDevice == 1, onClick = { previewDevice = 1 }, label = { Text(t(lang, "टैबलेट", "Tablet")) })
                                FilterChip(selected = previewDevice == 2, onClick = { previewDevice = 2 }, label = { Text(t(lang, "डेस्कटॉप", "Desktop")) })
                            }
                        }
                        item {
                            SetupRequiredNotice(
                                title = t(lang, "सैंडबॉक्स प्रीव्यू", "Sandboxed Preview"),
                                instructions = PageSathiCopy.previewDisabledNotice(lang)
                            )
                        }
                        item {
                            val widthDp = when (previewDevice) {
                                0 -> 340.dp
                                1 -> 540.dp
                                else -> null
                            }
                            SandboxedHtmlPreviewWebView(htmlContent = previewHtml, viewportWidthDp = widthDp)
                        }
                    }
                }

                2 -> {
                    // Page SEO, Path, Subdomain & Per-Page Meta Override Settings
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            PageSathiCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(t(lang, "पेज और SEO सेटिंग्स", "Page & SEO Settings"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(value = pageName, onValueChange = { pageName = it }, label = { Text(t(lang, "पेज का नाम", "Page Name")) }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = slug, onValueChange = { slug = it }, label = { Text(t(lang, "URL पाथ (बदलने पर ही URL बदलेगा)", "URL Path (preserved unless edited)")) }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = subdomain, onValueChange = { subdomain = it }, label = { Text(t(lang, "सबडोमेन", "Subdomain")) }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = seoTitle, onValueChange = { seoTitle = it }, label = { Text("SEO Title") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = seoDesc, onValueChange = { seoDesc = it }, label = { Text("SEO Description") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = faviconUrl, onValueChange = { faviconUrl = it }, label = { Text("Favicon HTTPS URL") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = ogImageUrl, onValueChange = { ogImageUrl = it }, label = { Text("Social Sharing (OG) Image URL") }, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        if (telegramConnections.isNotEmpty()) {
                            item {
                                PageSathiCard {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(t(lang, "इस पेज का Telegram बॉट/चैनल", "Page Telegram Bot / Channel"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            telegramConnections.forEach { conn ->
                                                FilterChip(
                                                    selected = selectedTelegramConnId == conn.id,
                                                    onClick = { selectedTelegramConnId = conn.id },
                                                    label = { Text(conn.name) }
                                                )
                                            }
                                        }
                                        if (selectedTelegramConnId != page.telegramConnectionId) {
                                            Text(
                                                text = t(lang, "सहेजने के बाद Smart Tracking लिंक रीजनरेट करें।", "Regenerate the Smart Tracking link after saving."),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            PageSathiCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(t(lang, "इस पेज का अलग Meta सेटअप", "Page-Level Meta Override"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Switch(checked = metaOverride, onCheckedChange = { metaOverride = it })
                                    }
                                    if (metaOverride) {
                                        OutlinedTextField(value = metaPixelId, onValueChange = { metaPixelId = it }, label = { Text("Meta Pixel ID") }, modifier = Modifier.fillMaxWidth())
                                        OutlinedTextField(
                                            value = newMetaCapiToken,
                                            onValueChange = { newMetaCapiToken = it },
                                            label = {
                                                Text(
                                                    if (page.metaCapiTokenMask.isNotBlank()) "Meta CAPI Token (Saved: ${page.metaCapiTokenMask})"
                                                    else "Meta CAPI Access Token"
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(value = metaEventName, onValueChange = { metaEventName = it }, label = { Text("Event Name (default: Subscribe)") }, modifier = Modifier.fillMaxWidth())
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(t(lang, "Test Events मोड", "Test Events Mode"))
                                            Switch(checked = metaTestMode, onCheckedChange = { metaTestMode = it })
                                        }
                                        if (metaTestMode) {
                                            OutlinedTextField(value = metaTestCode, onValueChange = { metaTestCode = it }, label = { Text("Meta Test Event Code") }, modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            t(lang, "Smart Tracking पर ऑटो बटन-क्लिक इवेंट बंद रखें", "Disable Meta automatic button-click events"),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(checked = metaAutoClickOff, onCheckedChange = { metaAutoClickOff = it })
                                    }
                                    Button(
                                        onClick = { onSaveDraft(buildUpdatedEntity(), newMetaCapiToken.takeIf { it.isNotBlank() }) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(t(lang, "सेटिंग्स सहेजें", "Save Settings"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
