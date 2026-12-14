package com.ultron.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import android.webkit.MimeTypeMap
import java.net.URI

/**
 * Queues a user-requested download of a directly accessible media URL.
 * Android DownloadManager handles transfer, notifications and Downloads storage.
 * This does not extract media from webpages or bypass DRM, paywalls or platform restrictions.
 */
object UltronMediaDownloader {
    fun enqueue(context: Context, rawUrl: String): Long {
        val cleanUrl = rawUrl.trim()
        require(cleanUrl.isNotEmpty()) { "Paste a media URL first." }

        val parsed = try {
            URI(cleanUrl)
        } catch (_: Exception) {
            throw IllegalArgumentException("That URL is not valid.")
        }

        require(parsed.scheme.equals("https", true) || parsed.scheme.equals("http", true)) {
            "Only HTTP and HTTPS download links are supported."
        }
        require(!parsed.host.isNullOrBlank() && parsed.userInfo == null) {
            "The URL must have a valid host and must not contain embedded credentials."
        }

        val extension = MimeTypeMap.getFileExtensionFromUrl(cleanUrl)
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension.lowercase().takeIf { it.isNotBlank() } ?: "")
        val suggestedName = URLUtil.guessFileName(cleanUrl, null, mimeType)
        val safeName = suggestedName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(120)
            .ifBlank { "ultron_media_${System.currentTimeMillis()}" }
            .let { if (it == "." || it == "..") "ultron_media_${System.currentTimeMillis()}" else it }

        val request = DownloadManager.Request(Uri.parse(cleanUrl))
            .setTitle(safeName)
            .setDescription("ULTRON media download • Downloads/ULTRON")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "ULTRON/$safeName")

        if (!mimeType.isNullOrBlank()) request.setMimeType(mimeType)

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: throw IllegalStateException("Android Download Manager is not available on this phone.")
        return manager.enqueue(request)
    }
}
