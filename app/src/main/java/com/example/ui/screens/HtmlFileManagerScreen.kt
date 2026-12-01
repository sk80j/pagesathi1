package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.PageEntity
import com.example.data.storage.PageFileStorage
import com.example.data.storage.StorageFileItem
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.security.PathSecurity
import com.example.ui.components.BadgeTone
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SandboxedHtmlPreviewWebView
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HtmlFileManagerScreen(
    lang: AppLang,
    page: PageEntity,
    storage: PageFileStorage,
    onBack: () -> Unit,
    onListFiles: suspend (Long) -> List<StorageFileItem>,
    onReadText: suspend (Long, String) -> String,
    onSaveFile: (Long, String, String, () -> Unit) -> Unit,
    onUploadUri: (Long, Uri, String, () -> Unit) -> Unit,
    onCreateFolder: (Long, String, () -> Unit) -> Unit,
    onRenamePath: (Long, String, String, () -> Unit) -> Unit,
    onDeletePath: (Long, String, () -> Unit) -> Unit,
    onExportBytes: (Uri, ByteArray, String, String) -> Unit,
    onPublish: (Long) -> Unit,
    onCopiedHint: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Files, 1=Editor, 2=Preview
    var files by remember { mutableStateOf<List<StorageFileItem>>(emptyList()) }
    var currentFilePath by remember { mutableStateOf("index.html") }
    var savedContent by remember { mutableStateOf("") }
    var editorContent by remember { mutableStateOf("") }
    val hasUnsavedChanges = editorContent != savedContent

    var missingAssets by remember { mutableStateOf<List<String>>(emptyList()) }
    var previewHtml by remember { mutableStateOf("") }
    var previewMobile by remember { mutableStateOf(true) }

    // Dialog states
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<StorageFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<StorageFileItem?>(null) }
    var pendingDiscardAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingUploadTargetName by remember { mutableStateOf<String?>(null) }
    var pendingExportBytes by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

    fun refreshAll() {
        scope.launch {
            files = onListFiles(page.id)
            val htmlText = onReadText(page.id, "index.html")
            missingAssets = withContext(Dispatchers.IO) {
                storage.detectMissingReferencedAssets(page.workspaceId, page.id, htmlText)
            }
            previewHtml = withContext(Dispatchers.IO) {
                storage.buildSandboxedHtmlPreview(page.workspaceId, page.id)
            }
            if (currentFilePath.isNotBlank()) {
                val loaded = onReadText(page.id, currentFilePath)
                savedContent = loaded
                if (!hasUnsavedChanges) editorContent = loaded
            }
        }
    }

    LaunchedEffect(page.id) {
        withContext(Dispatchers.IO) {
            storage.ensureDefaultIndexHtml(page.workspaceId, page.id, page.name, page.smartTrackingUrl)
        }
        refreshAll()
        val initial = onReadText(page.id, "index.html")
        savedContent = initial
        editorContent = initial
    }

    fun guardUnsaved(action: () -> Unit) {
        if (hasUnsavedChanges) pendingDiscardAction = action else action()
    }

    BackHandler { guardUnsaved(onBack) }

    val openFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val targetName = pendingUploadTargetName ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "asset.html")
            pendingUploadTargetName = null
            onUploadUri(page.id, uri, targetName) { refreshAll() }
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pending = pendingExportBytes
        pendingExportBytes = null
        if (uri != null && pending != null) {
            onExportBytes(uri, pending.second, "डाउनलोड सहेजा गया: ${pending.first}", "Exported: ${pending.first}")
        }
    }

    val scriptInspection = remember(editorContent) { PathSecurity.inspectHtml(editorContent) }
    val smartSnippet = """<a href="${page.smartTrackingUrl ?: "PAGE_SMART_TRACKING_URL"}">Join Telegram</a>"""

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(page.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = t(lang, "HTML फ़ाइल मैनेजर • आइसोलेटेड स्टोरेज", "HTML File Manager • Isolated Storage"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { guardUnsaved(onBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = { onPublish(page.id) },
                        modifier = Modifier.padding(end = 8.dp).testTag("html_publish_btn")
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
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(t(lang, "फ़ाइलें (${files.size})", "Files (${files.size})")) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(t(lang, "एडिटर", "Editor")) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2; refreshAll() }, text = { Text(t(lang, "प्रीव्यू", "Preview")) })
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Copyable Smart Tracking HTML snippet
                        item {
                            PageSathiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = t(lang, "HTML Join बटन उदाहरण (कॉपी करें)", "HTML Join Button Example (Copyable)"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = smartSnippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(smartSnippet))
                                            onCopiedHint()
                                        }
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(t(lang, "HTML कोड कॉपी करें", "Copy HTML Snippet"))
                                    }
                                }
                            }
                        }

                        // Missing Referenced Assets Detector with direct Upload action
                        if (missingAssets.isNotEmpty()) {
                            item {
                                SetupRequiredNotice(
                                    title = t(lang, "लापता एसेट फ़ाइलें मिलीं (${missingAssets.size})", "Missing Referenced Assets (${missingAssets.size})"),
                                    instructions = t(
                                        lang,
                                        "index.html में ये फ़ाइलें रेफ़र की गई हैं लेकिन अपलोड नहीं हैं: ${missingAssets.joinToString(", ")}",
                                        "Referenced in index.html but missing from storage: ${missingAssets.joinToString(", ")}"
                                    ),
                                    actionLabel = t(lang, "पहली लापता फ़ाइल अपलोड करें (${missingAssets.first()})", "Upload ${missingAssets.first()}"),
                                    onAction = {
                                        pendingUploadTargetName = missingAssets.first()
                                        openFileLauncher.launch(arrayOf("*/*"))
                                    }
                                )
                            }
                        }

                        // File Manager Action Toolbar
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showNewFileDialog = true },
                                    modifier = Modifier.testTag("html_new_file_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.NoteAdd, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "नई फ़ाइल", "New File"))
                                }
                                OutlinedButton(onClick = { showNewFolderDialog = true }) {
                                    Icon(Icons.Filled.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "फ़ोल्डर", "Folder"))
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingUploadTargetName = null
                                        openFileLauncher.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.testTag("html_upload_btn")
                                ) {
                                    Icon(Icons.Filled.UploadFile, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "अपलोड / ZIP", "Upload / ZIP"))
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val zipBytes = withContext(Dispatchers.IO) {
                                                storage.exportZipBytes(page.workspaceId, page.id)
                                            }
                                            pendingExportBytes = "${page.slug}.zip" to zipBytes
                                            saveFileLauncher.launch("${page.slug}.zip")
                                        }
                                    },
                                    modifier = Modifier.testTag("html_download_zip_btn")
                                ) {
                                    Icon(Icons.Filled.Archive, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "ZIP डाउनलोड", "Download ZIP"))
                                }
                            }
                        }

                        // Files list
                        items(files, key = { it.relativePath }) { item ->
                            PageSathiCard(
                                modifier = Modifier.clickable(enabled = !item.isFolder) {
                                    guardUnsaved {
                                        currentFilePath = item.relativePath
                                        scope.launch {
                                            val txt = onReadText(page.id, item.relativePath)
                                            savedContent = txt
                                            editorContent = txt
                                            selectedTab = 1
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = if (item.isFolder) Icons.Filled.Folder else Icons.Filled.Description,
                                            contentDescription = null,
                                            tint = if (item.relativePath == "index.html") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(item.relativePath, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = if (item.isFolder) t(lang, "फ़ोल्डर", "Folder")
                                                else "${item.sizeBytes} bytes • ${item.mimeType}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { renameTarget = item }) {
                                            Icon(Icons.Filled.DriveFileRenameOutline, "Rename", modifier = Modifier.size(20.dp))
                                        }
                                        if (!item.isFolder) {
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        val bytes = withContext(Dispatchers.IO) {
                                                            storage.readFileBytes(page.workspaceId, page.id, item.relativePath)
                                                        } ?: return@launch
                                                        pendingExportBytes = item.relativePath.substringAfterLast('/') to bytes
                                                        saveFileLauncher.launch(item.relativePath.substringAfterLast('/'))
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Filled.Download, "Download", modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        IconButton(onClick = { deleteTarget = item }) {
                                            Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Code Editor Tab with Saved/Unsaved state & Script Sandboxing Policy
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(currentFilePath, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                StatusPill(
                                    text = if (hasUnsavedChanges) t(lang, "असहेजे बदलाव", "Unsaved") else t(lang, "सहेजा गया", "Saved"),
                                    tone = if (hasUnsavedChanges) BadgeTone.WARNING else BadgeTone.SUCCESS
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (hasUnsavedChanges) {
                                    TextButton(onClick = { editorContent = savedContent }) {
                                        Text(t(lang, "रद्द करें", "Discard"))
                                    }
                                }
                                Button(
                                    onClick = {
                                        onSaveFile(page.id, currentFilePath, editorContent) {
                                            savedContent = editorContent
                                            refreshAll()
                                        }
                                    },
                                    enabled = hasUnsavedChanges,
                                    modifier = Modifier.testTag("html_editor_save_btn")
                                ) {
                                    Icon(Icons.Filled.Save, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "सहेजें", "Save"))
                                }
                            }
                        }

                        if (scriptInspection.inlineScriptCount > 0 || scriptInspection.externalScriptSources.isNotEmpty() || scriptInspection.unsafeUrlsFound.isNotEmpty()) {
                            SetupRequiredNotice(
                                title = t(lang, "स्क्रिप्ट व सैंडबॉक्स सुरक्षा नीति", "Script & Sandbox Policy"),
                                instructions = t(
                                    lang,
                                    "सैंडबॉक्स प्रीव्यू में सभी <script> टैग बंद रहते हैं। प्रकाशित पेज पर केवल स्वीकृत Meta Pixel स्क्रिप्ट चलती है; असुरक्षित javascript: लिंक ब्लॉक रहते हैं। (मिले: ${scriptInspection.inlineScriptCount} इनलाइन स्क्रिप्ट, ${scriptInspection.unsafeUrlsFound.size} असुरक्षित URL)",
                                    "All <script> tags are disabled in sandboxed preview. Published pages isolate user HTML from Page Sathi app secrets/admin routes and block javascript: URLs. (Found: ${scriptInspection.inlineScriptCount} inline script(s), ${scriptInspection.unsafeUrlsFound.size} unsafe URL(s))"
                                )
                            )
                        }

                        OutlinedTextField(
                            value = editorContent,
                            onValueChange = { editorContent = it },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth().weight(1f).testTag("html_code_editor_input")
                        )
                    }
                }

                2 -> {
                    // Desktop / Mobile Sandboxed Preview Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = previewMobile, onClick = { previewMobile = true }, label = { Text(t(lang, "मोबाइल", "Mobile")) })
                                FilterChip(selected = !previewMobile, onClick = { previewMobile = false }, label = { Text(t(lang, "डेस्कटॉप", "Desktop")) })
                            }
                        }
                        item {
                            SetupRequiredNotice(
                                title = t(lang, "सैंडबॉक्स HTML प्रीव्यू", "Sandboxed HTML Preview"),
                                instructions = PageSathiCopy.previewDisabledNotice(lang)
                            )
                        }
                        item {
                            SandboxedHtmlPreviewWebView(
                                htmlContent = previewHtml,
                                viewportWidthDp = if (previewMobile) 340.dp else null
                            )
                        }
                    }
                }
            }
        }
    }

    // New File Dialog
    if (showNewFileDialog) {
        var newName by remember { mutableStateOf("custom.css") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text(t(lang, "नई फ़ाइल बनाएं", "Create New File")) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(t(lang, "फ़ाइल नाम (जैसे assets/style.css)", "File path (e.g. assets/style.css)")) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveFile(page.id, newName.trim(), "") {
                        showNewFileDialog = false
                        refreshAll()
                    }
                }) { Text(t(lang, "बनाएं", "Create")) }
            },
            dismissButton = { TextButton(onClick = { showNewFileDialog = false }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }

    // New Folder Dialog
    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("assets") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(t(lang, "नया फ़ोल्डर बनाएं", "Create Folder")) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(t(lang, "फ़ोल्डर का नाम", "Folder Name")) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFolder(page.id, folderName.trim()) {
                        showNewFolderDialog = false
                        refreshAll()
                    }
                }) { Text(t(lang, "बनाएं", "Create")) }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }

    // Rename Dialog with index.html / referenced asset warning
    renameTarget?.let { item ->
        var updatedPath by remember(item) { mutableStateOf(item.relativePath) }
        val isCritical = remember(item) { storage.isAssetReferencedInIndex(page.workspaceId, page.id, item.relativePath) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(t(lang, "फ़ाइल का नाम बदलें", "Rename File")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isCritical) {
                        StatusPill(
                            t(lang, "चेतावनी: यह index.html या रेफ़र किया गया एसेट है — नाम बदलने से पेज टूट सकता है!", "Warning: Entry index.html or referenced asset — renaming may break the page!"),
                            BadgeTone.WARNING
                        )
                    }
                    OutlinedTextField(
                        value = updatedPath,
                        onValueChange = { updatedPath = it },
                        label = { Text(t(lang, "नया पाथ", "New Path")) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRenamePath(page.id, item.relativePath, updatedPath.trim()) {
                        if (currentFilePath == item.relativePath) currentFilePath = updatedPath.trim()
                        renameTarget = null
                        refreshAll()
                    }
                }) { Text(t(lang, "बदलें", "Rename")) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }

    // Delete Dialog with index.html / referenced asset warning
    deleteTarget?.let { item ->
        val isCritical = remember(item) { storage.isAssetReferencedInIndex(page.workspaceId, page.id, item.relativePath) }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(t(lang, "फ़ाइल हटाएं?", "Delete File?")) },
            text = {
                Text(
                    if (isCritical) t(
                        lang,
                        "चेतावनी: '${item.relativePath}' मुख्य index.html या पेज में रेफ़र किया गया एसेट है। इसे हटाने से पेज टूट सकता है। क्या आप वाकई हटाना चाहते हैं?",
                        "Warning: '${item.relativePath}' is index.html or referenced by index.html. Deleting it may break your page. Proceed?"
                    ) else t(lang, "'${item.relativePath}' को स्थायी रूप से हटाएं?", "Permanently delete '${item.relativePath}'?")
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDeletePath(page.id, item.relativePath) {
                        deleteTarget = null
                        refreshAll()
                    }
                }) { Text(t(lang, "हटाएं", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(t(lang, "रद्द करें", "Cancel")) } }
        )
    }

    // Save / Discard Unsaved Changes Confirmation
    pendingDiscardAction?.let { nextAction ->
        AlertDialog(
            onDismissRequest = { pendingDiscardAction = null },
            title = { Text(t(lang, "असहेजे बदलाव", "Unsaved Changes")) },
            text = { Text(t(lang, "क्या आप $currentFilePath के बदलाव सहेजना चाहते हैं या छोड़ना चाहते हैं?", "Save or discard changes to $currentFilePath?")) },
            confirmButton = {
                Button(onClick = {
                    onSaveFile(page.id, currentFilePath, editorContent) {
                        savedContent = editorContent
                        pendingDiscardAction = null
                        nextAction()
                    }
                }) { Text(t(lang, "सहेजें", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    editorContent = savedContent
                    pendingDiscardAction = null
                    nextAction()
                }) { Text(t(lang, "बदलाव छोड़ें", "Discard")) }
            }
        )
    }
}
