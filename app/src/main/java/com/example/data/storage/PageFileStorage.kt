package com.example.data.storage

import android.content.Context
import com.example.data.db.PageEntity
import com.example.data.db.TrackingMethods
import com.example.data.model.BuilderBlock
import com.example.data.model.BuilderBlockType
import com.example.security.PathSecurity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class StorageFileItem(
    val relativePath: String,
    val isFolder: Boolean,
    val sizeBytes: Long,
    val mimeType: String
)

/**
 * Isolated per-workspace, per-page file storage inside app-private filesDir.
 * Enforces path traversal protection, file type & size limits, ZIP import/export,
 * missing asset detection, and visual-builder HTML rendering.
 */
class PageFileStorage(private val context: Context) {

    private fun pageRoot(workspaceId: Long, pageId: Long): File {
        return File(context.filesDir, "ps_pages/ws_$workspaceId/page_$pageId").apply { mkdirs() }
    }

    fun ensureDefaultIndexHtml(workspaceId: Long, pageId: Long, pageName: String, smartUrl: String?): StorageFileItem {
        val root = pageRoot(workspaceId, pageId)
        val indexFile = File(root, "index.html")
        if (!indexFile.exists()) {
            val href = smartUrl?.takeIf { it.isNotBlank() } ?: "PAGE_SMART_TRACKING_URL"
            val html = """
                <!DOCTYPE html>
                <html lang="hi">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>${PathSecurity.escapeHtml(pageName)}</title>
                  <link rel="stylesheet" href="styles.css" />
                </head>
                <body>
                  <main class="card">
                    <h1>${PathSecurity.escapeHtml(pageName)}</h1>
                    <p>अपना कस्टम HTML यहाँ संपादित करें और नीचे दिए बटन में Smart Tracking लिंक लगाएं।</p>
                    <a class="cta-btn" href="${PathSecurity.escapeHtml(href)}">Join Telegram</a>
                  </main>
                </body>
                </html>
            """.trimIndent()
            indexFile.writeText(html, Charsets.UTF_8)
        }
        val cssFile = File(root, "styles.css")
        if (!cssFile.exists()) {
            cssFile.writeText(
                """
                body { font-family: system-ui, sans-serif; background: #FAF7F2; color: #0F2A24; margin: 0; padding: 24px; }
                .card { max-width: 560px; margin: 24px auto; background: #fff; border-radius: 18px; padding: 28px; border: 1px solid #E3D9C8; }
                .cta-btn { display: inline-block; background: #EA580C; color: #fff; padding: 14px 24px; border-radius: 12px; text-decoration: none; font-weight: 700; margin-top: 12px; }
                """.trimIndent(),
                Charsets.UTF_8
            )
        }
        return StorageFileItem("index.html", false, indexFile.length(), "text/html")
    }

    fun listFiles(workspaceId: Long, pageId: Long): List<StorageFileItem> {
        val root = pageRoot(workspaceId, pageId)
        val result = mutableListOf<StorageFileItem>()
        fun walk(dir: File) {
            val children = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })) ?: return
            for (child in children) {
                val rel = child.relativeTo(root).path.replace('\\', '/')
                if (child.isDirectory) {
                    result.add(StorageFileItem(rel, true, 0L, "inode/directory"))
                    walk(child)
                } else {
                    result.add(StorageFileItem(rel, false, child.length(), guessMimeType(child.name)))
                }
            }
        }
        walk(root)
        return result
    }

    fun writeFile(workspaceId: Long, pageId: Long, relativePath: String, bytes: ByteArray): Result<StorageFileItem> {
        val safePath = PathSecurity.sanitizeRelativePath(relativePath)
            ?: return Result.failure(IllegalArgumentException("Invalid file path."))
        if (!PathSecurity.isExtensionAllowed(safePath, isFolder = false)) {
            return Result.failure(IllegalArgumentException("File type not allowed for security reasons."))
        }
        if (bytes.size.toLong() > PathSecurity.MAX_SINGLE_FILE_BYTES) {
            return Result.failure(IllegalArgumentException("File exceeds maximum allowed size (5 MB)."))
        }
        val root = pageRoot(workspaceId, pageId)
        val target = PathSecurity.resolveConfinedFile(root, safePath)
            ?: return Result.failure(SecurityException("Path traversal blocked."))
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return Result.success(StorageFileItem(safePath, false, target.length(), guessMimeType(safePath)))
    }

    fun createFolder(workspaceId: Long, pageId: Long, relativePath: String): Result<StorageFileItem> {
        val safePath = PathSecurity.sanitizeRelativePath(relativePath)
            ?: return Result.failure(IllegalArgumentException("Invalid folder name."))
        val root = pageRoot(workspaceId, pageId)
        val target = PathSecurity.resolveConfinedFile(root, safePath)
            ?: return Result.failure(SecurityException("Path traversal blocked."))
        target.mkdirs()
        return Result.success(StorageFileItem(safePath, true, 0L, "inode/directory"))
    }

    fun readFileText(workspaceId: Long, pageId: Long, relativePath: String): String? {
        val root = pageRoot(workspaceId, pageId)
        val target = PathSecurity.resolveConfinedFile(root, relativePath) ?: return null
        if (!target.exists() || target.isDirectory) return null
        return runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun readFileBytes(workspaceId: Long, pageId: Long, relativePath: String): ByteArray? {
        val root = pageRoot(workspaceId, pageId)
        val target = PathSecurity.resolveConfinedFile(root, relativePath) ?: return null
        if (!target.exists() || target.isDirectory) return null
        return runCatching { target.readBytes() }.getOrNull()
    }

    fun renamePath(workspaceId: Long, pageId: Long, oldRelPath: String, newRelPath: String): Result<StorageFileItem> {
        val safeNew = PathSecurity.sanitizeRelativePath(newRelPath)
            ?: return Result.failure(IllegalArgumentException("Invalid target filename."))
        val root = pageRoot(workspaceId, pageId)
        val src = PathSecurity.resolveConfinedFile(root, oldRelPath)
            ?: return Result.failure(SecurityException("Invalid source path."))
        if (!src.exists()) return Result.failure(IllegalArgumentException("Source file not found."))
        if (!src.isDirectory && !PathSecurity.isExtensionAllowed(safeNew, isFolder = false)) {
            return Result.failure(IllegalArgumentException("Target file extension is not permitted."))
        }
        val dst = PathSecurity.resolveConfinedFile(root, safeNew)
            ?: return Result.failure(SecurityException("Path traversal blocked."))
        dst.parentFile?.mkdirs()
        if (!src.renameTo(dst)) {
            return Result.failure(IllegalStateException("Rename failed."))
        }
        return Result.success(StorageFileItem(safeNew, dst.isDirectory, if (dst.isDirectory) 0L else dst.length(), guessMimeType(safeNew)))
    }

    fun deletePath(workspaceId: Long, pageId: Long, relativePath: String): Result<Unit> {
        val root = pageRoot(workspaceId, pageId)
        val target = PathSecurity.resolveConfinedFile(root, relativePath)
            ?: return Result.failure(SecurityException("Invalid path."))
        if (!target.exists()) return Result.success(Unit)
        target.deleteRecursively()
        return Result.success(Unit)
    }

    fun deleteEntirePageDir(workspaceId: Long, pageId: Long) {
        pageRoot(workspaceId, pageId).deleteRecursively()
    }

    fun importZip(workspaceId: Long, pageId: Long, inputStream: InputStream): Result<List<StorageFileItem>> {
        val root = pageRoot(workspaceId, pageId)
        val imported = mutableListOf<StorageFileItem>()
        var totalExtracted = 0L
        return runCatching {
            ZipInputStream(inputStream).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val safeName = PathSecurity.sanitizeRelativePath(entry.name)
                    if (safeName != null) {
                        val dest = PathSecurity.resolveConfinedFile(root, safeName)
                            ?: throw SecurityException("Unsafe ZIP entry blocked: ${entry.name}")
                        if (entry.isDirectory) {
                            dest.mkdirs()
                            imported.add(StorageFileItem(safeName, true, 0L, "inode/directory"))
                        } else if (PathSecurity.isExtensionAllowed(safeName, isFolder = false)) {
                            dest.parentFile?.mkdirs()
                            val baos = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var fileBytes = 0L
                            var n: Int
                            while (zis.read(buf).also { n = it } > 0) {
                                fileBytes += n
                                totalExtracted += n
                                if (fileBytes > PathSecurity.MAX_SINGLE_FILE_BYTES || totalExtracted > PathSecurity.MAX_ZIP_BYTES) {
                                    throw IllegalArgumentException("ZIP exceeds maximum allowed size (20 MB total / 5 MB per file).")
                                }
                                baos.write(buf, 0, n)
                            }
                            dest.writeBytes(baos.toByteArray())
                            imported.add(StorageFileItem(safeName, false, dest.length(), guessMimeType(safeName)))
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            imported
        }
    }

    fun exportZipBytes(workspaceId: Long, pageId: Long): ByteArray {
        val root = pageRoot(workspaceId, pageId)
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            listFiles(workspaceId, pageId).filter { !it.isFolder }.forEach { item ->
                val f = PathSecurity.resolveConfinedFile(root, item.relativePath) ?: return@forEach
                if (f.exists()) {
                    zos.putNextEntry(ZipEntry(item.relativePath))
                    zos.write(f.readBytes())
                    zos.closeEntry()
                }
            }
        }
        return baos.toByteArray()
    }

    /**
     * Scans index.html for local referenced CSS/images/scripts and returns exact missing filenames.
     */
    fun detectMissingReferencedAssets(workspaceId: Long, pageId: Long, htmlContent: String): List<String> {
        val root = pageRoot(workspaceId, pageId)
        val missing = linkedSetOf<String>()
        val refRegex = Regex("(?:href|src)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        refRegex.findAll(htmlContent).forEach { match ->
            val rawRef = match.groupValues[1].trim()
            if (rawRef.isBlank() ||
                rawRef.startsWith("http://", true) ||
                rawRef.startsWith("https://", true) ||
                rawRef.startsWith("tg://", true) ||
                rawRef.startsWith("mailto:", true) ||
                rawRef.startsWith("#") ||
                rawRef.startsWith("data:", true) ||
                rawRef == "PAGE_SMART_TRACKING_URL"
            ) return@forEach

            val cleanRef = rawRef.substringBefore('?').substringBefore('#')
            val ext = cleanRef.substringAfterLast('.', "").lowercase()
            if (ext in setOf("css", "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "js", "woff", "woff2", "ttf")) {
                val target = PathSecurity.resolveConfinedFile(root, cleanRef)
                if (target == null || !target.exists()) {
                    missing.add(cleanRef)
                }
            }
        }
        return missing.toList()
    }

    fun isAssetReferencedInIndex(workspaceId: Long, pageId: Long, relativePath: String): Boolean {
        if (relativePath == "index.html") return true
        val html = readFileText(workspaceId, pageId, "index.html") ?: return false
        return html.contains(relativePath, ignoreCase = true) ||
            html.contains(relativePath.substringAfterLast('/'), ignoreCase = true)
    }

    /**
     * Inline-resolves local CSS for sandboxed WebView preview so custom HTML pages render cleanly
     * while strictly keeping file:// access disabled in WebView settings.
     */
    fun buildSandboxedHtmlPreview(workspaceId: Long, pageId: Long): String {
        val rawHtml = readFileText(workspaceId, pageId, "index.html")
            ?: "<html><body><p>index.html not found.</p></body></html>"
        val linkCssRegex = Regex(
            "<link\\b[^>]*rel=[\"']stylesheet[\"'][^>]*href=[\"']([^\"']+)[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        var resolved = linkCssRegex.replace(rawHtml) { m ->
            val cssPath = m.groupValues[1]
            val cssText = readFileText(workspaceId, pageId, cssPath)
            if (cssText != null) "<style>\n$cssText\n</style>" else m.value
        }
        // Strip inline <script> tags in sandboxed preview mode so untrusted JS cannot run in preview.
        resolved = Regex("<script\\b[\\s\\S]*?</script>", RegexOption.IGNORE_CASE)
            .replace(resolved, "<!-- script disabled in sandboxed preview -->")
        return resolved
    }

    fun renderVisualBlocksToHtml(
        page: PageEntity,
        blocks: List<BuilderBlock>,
        metaPixelId: String,
        disableAutoClickEvents: Boolean,
        isPreview: Boolean
    ): String {
        val title = PathSecurity.escapeHtml(page.seoTitle.ifBlank { page.name })
        val desc = PathSecurity.escapeHtml(page.seoDescription)
        val bodyHtml = buildString {
            if (isPreview) {
                append(
                    """
                    <div style="background:#FEF3C7;color:#92400E;padding:10px 14px;border-radius:10px;font-size:12px;margin-bottom:16px;border:1px solid #F59E0B;">
                      Preview Mode: External links & live tracking are disabled here.
                    </div>
                    """.trimIndent()
                )
            }
            for (b in blocks) {
                when (b.type) {
                    BuilderBlockType.SECTION.name -> append(
                        """<div style="font-size:11px;font-weight:700;letter-spacing:1.2px;color:#1B4332;text-transform:uppercase;margin:14px 0 6px;">${PathSecurity.escapeHtml(b.title)}</div>"""
                    )
                    BuilderBlockType.HEADLINE.name -> append(
                        """<h1 style="font-size:26px;line-height:1.25;color:#0F2A24;margin:8px 0 12px;">${PathSecurity.escapeHtml(b.title)}</h1>"""
                    )
                    BuilderBlockType.TEXT.name -> append(
                        """<p style="font-size:15px;line-height:1.6;color:#3F524C;margin:8px 0;">${PathSecurity.escapeHtml(b.body).replace("\n", "<br/>")}</p>"""
                    )
                    BuilderBlockType.IMAGE.name -> {
                        val safeSrc = if (PathSecurity.isSafeHttpUrl(b.url)) PathSecurity.escapeHtml(b.url) else ""
                        if (safeSrc.isNotBlank()) {
                            append("""<img src="$safeSrc" alt="${PathSecurity.escapeHtml(b.title)}" style="width:100%;border-radius:14px;margin:12px 0;" />""")
                        } else {
                            append("""<div style="padding:24px;border-radius:14px;background:#F3EDE3;color:#425952;text-align:center;margin:12px 0;">Image: ${PathSecurity.escapeHtml(b.title.ifBlank { "Add image URL" })}</div>""")
                        }
                    }
                    BuilderBlockType.VIDEO.name -> append(
                        """<div style="padding:18px;border-radius:14px;background:#0F2A24;color:#FAF7F2;margin:12px 0;"><strong>Video:</strong> ${PathSecurity.escapeHtml(b.title.ifBlank { b.url })}</div>"""
                    )
                    BuilderBlockType.BUTTON.name -> {
                        val rawUrl = b.url.ifBlank { page.smartTrackingUrl.orEmpty() }
                        val safeHref = if (!isPreview && PathSecurity.isSafeHref(rawUrl)) PathSecurity.escapeHtml(rawUrl) else "#preview-disabled"
                        val accent = if (Regex("^#[0-9A-Fa-f]{6}$").matches(b.accentHex)) b.accentHex else "#EA580C"
                        append(
                            """<a href="$safeHref" data-ps-join="${b.isJoinCta}" style="display:block;text-align:center;background:$accent;color:#FFFFFF;padding:15px 22px;border-radius:14px;font-weight:700;text-decoration:none;margin:16px 0;">${PathSecurity.escapeHtml(b.title.ifBlank { "Join Telegram" })}</a>"""
                        )
                    }
                    BuilderBlockType.LIST.name -> {
                        val items = b.body.lines().filter { it.isNotBlank() }
                        append("""<div style="margin:12px 0;">""")
                        if (b.title.isNotBlank()) append("""<div style="font-weight:700;color:#0F2A24;margin-bottom:6px;">${PathSecurity.escapeHtml(b.title)}</div>""")
                        append("""<ul style="padding-left:20px;color:#3F524C;line-height:1.7;">""")
                        items.forEach { append("<li>${PathSecurity.escapeHtml(it)}</li>") }
                        append("</ul></div>")
                    }
                    BuilderBlockType.CONTENT_BOX.name -> append(
                        """<div style="background:#F3EDE3;border:1px solid #E3D9C8;border-radius:14px;padding:16px;margin:12px 0;"><strong style="color:#0F2A24;">${PathSecurity.escapeHtml(b.title)}</strong><p style="margin:6px 0 0;color:#3F524C;">${PathSecurity.escapeHtml(b.body)}</p></div>"""
                    )
                    BuilderBlockType.SPACER.name -> append("""<div style="height:24px;"></div>""")
                    BuilderBlockType.FAQ.name -> append(
                        """<details style="background:#FFFFFF;border:1px solid #E3D9C8;border-radius:12px;padding:12px 14px;margin:10px 0;"><summary style="font-weight:700;color:#0F2A24;cursor:pointer;">${PathSecurity.escapeHtml(b.title)}</summary><p style="margin:8px 0 0;color:#3F524C;">${PathSecurity.escapeHtml(b.body)}</p></details>"""
                    )
                    BuilderBlockType.TESTIMONIAL.name -> append(
                        """<blockquote style="margin:12px 0;padding:14px 16px;border-left:4px solid #EA580C;background:#FFF7F2;border-radius:0 12px 12px 0;color:#0F2A24;">"${PathSecurity.escapeHtml(b.body)}"<footer style="margin-top:6px;font-size:13px;font-weight:700;color:#1B4332;">— ${PathSecurity.escapeHtml(b.title)}</footer></blockquote>"""
                    )
                    BuilderBlockType.FOOTER.name -> append(
                        """<footer style="margin-top:24px;padding-top:14px;border-top:1px solid #E3D9C8;font-size:12px;color:#64748B;text-align:center;">${PathSecurity.escapeHtml(b.body)}</footer>"""
                    )
                }
            }
        }

        // Only emit Meta Pixel script on published output (never in preview) and disable automatic click events on Smart Tracking!
        val metaSnippet = if (!isPreview && metaPixelId.isNotBlank() && page.trackingMethod != TrackingMethods.NONE) {
            val autoConfigFlag = if (page.trackingMethod == TrackingMethods.SMART_TRACKING && disableAutoClickEvents) {
                "fbq('set', 'autoConfig', false, '${PathSecurity.escapeHtml(metaPixelId)}');"
            } else ""
            """
            <script>
              !function(f,b,e,v,n,t,s){if(f.fbq)return;n=f.fbq=function(){n.callMethod?
              n.callMethod.apply(n,arguments):n.queue.push(arguments)};if(!f._fbq)f._fbq=n;
              n.push=n;n.loaded=!0;n.version='2.0';n.queue=[];t=b.createElement(e);t.async=!0;
              t.src=v;s=b.getElementsByTagName(e)[0];s.parentNode.insertBefore(t,s)}(window,
              document,'script','https://connect.facebook.net/en_US/fbevents.js');
              $autoConfigFlag
              fbq('init', '${PathSecurity.escapeHtml(metaPixelId)}');
              fbq('track', 'PageView');
            </script>
            """.trimIndent()
        } else ""

        return """
            <!DOCTYPE html>
            <html lang="hi">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$title</title>
              <meta name="description" content="$desc" />
              $metaSnippet
            </head>
            <body style="margin:0;background:#FAF7F2;font-family:system-ui,-apple-system,sans-serif;padding:18px;">
              <main style="max-width:600px;margin:0 auto;background:#FFFFFF;border-radius:20px;padding:24px;border:1px solid #E3D9C8;box-shadow:0 8px 24px rgba(15,42,36,0.06);">
                $bodyHtml
              </main>
            </body>
            </html>
        """.trimIndent()
    }

    private fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js" -> "application/javascript"
        "json" -> "application/json"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "woff2" -> "font/woff2"
        "woff" -> "font/woff"
        "ttf" -> "font/ttf"
        else -> "application/octet-stream"
    }
}
