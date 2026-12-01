package com.example.security

import java.io.File

/**
 * Enforces strict file path confinement, allowed extensions, file size limits,
 * URL scheme validation, and safe HTML script policy reporting.
 */
object PathSecurity {
    const val MAX_SINGLE_FILE_BYTES: Long = 5L * 1024L * 1024L // 5 MB
    const val MAX_ZIP_BYTES: Long = 20L * 1024L * 1024L // 20 MB

    private val allowedExtensions = setOf(
        "html", "htm", "css", "js", "json", "txt", "svg",
        "png", "jpg", "jpeg", "webp", "gif", "ico",
        "woff", "woff2", "ttf", "otf", "eot"
    )

    private val forbiddenSegments = setOf("..", "~", "")

    fun sanitizeRelativePath(raw: String): String? {
        val normalized = raw.replace('\\', '/').trim().trimStart('/')
        if (normalized.isBlank()) return null
        if (normalized.contains('\u0000')) return null
        val segments = normalized.split('/')
        for (segment in segments) {
            if (segment in forbiddenSegments || segment == ".") return null
            if (segment.startsWith(".") && segment != ".well-known") return null
            if (segment.length > 120) return null
        }
        return segments.joinToString("/")
    }

    fun isExtensionAllowed(fileName: String, isFolder: Boolean = false): Boolean {
        if (isFolder) return true
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in allowedExtensions
    }

    fun resolveConfinedFile(baseDir: File, relativePath: String): File? {
        val safeRel = sanitizeRelativePath(relativePath) ?: return null
        val canonicalBase = baseDir.canonicalFile
        val target = File(canonicalBase, safeRel).canonicalFile
        val basePrefix = canonicalBase.path.trimEnd(File.separatorChar) + File.separator
        if (!target.path.startsWith(basePrefix)) {
            return null
        }
        return target
    }

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim().lowercase()
        return trimmed.startsWith("https://") || trimmed.startsWith("http://")
    }

    fun isSafeHref(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim().lowercase()
        if (trimmed.startsWith("javascript:") || trimmed.startsWith("data:") || trimmed.startsWith("vbscript:")) {
            return false
        }
        return trimmed.startsWith("https://") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("tg://") ||
            trimmed.startsWith("#") ||
            trimmed.startsWith("/")
    }

    fun isValidSlug(slug: String): Boolean {
        return Regex("^[a-z0-9][a-z0-9-]{1,48}[a-z0-9]$").matches(slug)
    }

    fun slugify(name: String): String {
        val cleaned = name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
        return if (cleaned.length >= 3) cleaned else "page-${cleaned.ifBlank { "new" }}"
    }

    fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    data class ScriptInspection(
        val inlineScriptCount: Int,
        val externalScriptSources: List<String>,
        val unsafeUrlsFound: List<String>
    )

    fun inspectHtml(html: String): ScriptInspection {
        val scriptTagRegex = Regex("<script\\b([^>]*)>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
        var inlineCount = 0
        val externalSrcs = mutableListOf<String>()
        scriptTagRegex.findAll(html).forEach { match ->
            val attrs = match.groupValues[1]
            val srcMatch = Regex("src\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(attrs)
            if (srcMatch != null) {
                externalSrcs.add(srcMatch.groupValues[1])
            } else if (match.groupValues[2].isNotBlank()) {
                inlineCount++
            }
        }
        val unsafeUrls = mutableListOf<String>()
        val attrUrlRegex = Regex("(href|src)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        attrUrlRegex.findAll(html).forEach { match ->
            val url = match.groupValues[2].trim()
            val lower = url.lowercase()
            if (lower.startsWith("javascript:") || lower.startsWith("vbscript:")) {
                unsafeUrls.add(url)
            }
        }
        return ScriptInspection(inlineCount, externalSrcs, unsafeUrls)
    }
}
