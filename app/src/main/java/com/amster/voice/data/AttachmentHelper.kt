package com.amster.voice.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Privacy-safe attachment helper for:
 * - Camera snap bitmaps (resized JPEG)
 * - User-picked files (TXT, MD, CSV, JSON, XML, HTML, code, logs, PDF) via Android
 *   Storage Access Framework — zero broad storage permissions required!
 */
object AttachmentHelper {

    private const val MAX_TEXT_CHARS = 18_000
    private const val MAX_RAW_BYTES = 4 * 1024 * 1024 // 4 MB cap for inline Gemini PDFs

    fun readFile(context: Context, uri: Uri): AttachedFile? {
        return runCatching {
            val cr = context.contentResolver
            var displayName = "file"
            var sizeBytes = 0L
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: "file"
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                    }
                }

            val mime = cr.getType(uri) ?: guessMime(displayName)
            val bytes = cr.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    if (total + n > MAX_RAW_BYTES) {
                        out.write(buf, 0, MAX_RAW_BYTES - total)
                        break
                    }
                    out.write(buf, 0, n)
                    total += n
                }
                out.toByteArray()
            } ?: return null

            if (sizeBytes <= 0L) sizeBytes = bytes.size.toLong()

            val isTextLike = mime.startsWith("text/") ||
                mime in setOf(
                    "application/json",
                    "application/xml",
                    "application/javascript",
                    "application/x-python-code"
                ) ||
                hasTextExtension(displayName)

            val textContent = when {
                isTextLike -> bytes.toString(Charsets.UTF_8).take(MAX_TEXT_CHARS)
                mime == "application/pdf" || displayName.endsWith(".pdf", true) ->
                    extractReadablePdfText(bytes).take(MAX_TEXT_CHARS)
                else -> null
            }

            AttachedFile(
                name = displayName,
                mimeType = mime,
                sizeBytes = sizeBytes,
                textContent = textContent,
                rawBytes = if (mime == "application/pdf" || mime.startsWith("image/")) bytes else null
            )
        }.getOrNull()
    }

    fun bitmapToJpeg(bitmap: Bitmap, maxEdge: Int = 1024, quality: Int = 82): ByteArray {
        val largest = max(bitmap.width, bitmap.height)
        val scaled = if (largest > maxEdge) {
            val ratio = maxEdge.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== bitmap) scaled.recycle()
        return out.toByteArray()
    }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576f)
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }

    private fun hasTextExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf(
            "txt", "md", "csv", "tsv", "json", "xml", "html", "htm", "css", "js", "ts",
            "kt", "kts", "java", "py", "c", "cpp", "h", "cs", "go", "rs", "rb", "php",
            "sql", "sh", "bat", "yaml", "yml", "toml", "ini", "cfg", "log", "gradle"
        )
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "json" -> "application/json"
            "csv" -> "text/csv"
            "md" -> "text/markdown"
            "html", "htm" -> "text/html"
            "xml" -> "application/xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "text/plain"
        }
    }

    /** Lightweight best-effort ASCII/UTF-8 literal extraction from uncompressed PDF streams. */
    private fun extractReadablePdfText(bytes: ByteArray): String {
        val raw = bytes.toString(Charsets.ISO_8859_1)
        val matches = Regex("\\(([^()\\\\]{3,160})\\)").findAll(raw)
        val sb = StringBuilder()
        var count = 0
        for (m in matches) {
            val piece = m.groupValues[1].trim()
            if (piece.count { it.isLetterOrDigit() || it == ' ' } > piece.length * 0.72) {
                sb.append(piece).append(' ')
                if (++count >= 400) break
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }
}
