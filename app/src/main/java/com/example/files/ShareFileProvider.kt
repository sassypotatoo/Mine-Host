package com.example.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * FileProvider for sharing real server files and cached exports with other apps.
 * Only directories declared in res/xml/share_file_paths.xml are exposed.
 */
class ShareFileProvider : FileProvider() {
    companion object {
        const val AUTHORITY_SUFFIX = ".fileprovider"

        fun authority(context: Context): String = context.packageName + AUTHORITY_SUFFIX

        fun uriFor(context: Context, file: File): Uri =
            FileProvider.getUriForFile(context, authority(context), file)

        private val FALLBACK_MIME_TYPES = mapOf(
            "properties" to "text/plain",
            "txt" to "text/plain",
            "yml" to "text/plain",
            "yaml" to "text/plain",
            "conf" to "text/plain",
            "cfg" to "text/plain",
            "log" to "text/plain",
            "ini" to "text/plain",
            "json" to "application/json",
            "mcmeta" to "application/json",
            "md" to "text/markdown",
            "png" to "image/png",
            "jpg" to "image/jpeg",
            "jpeg" to "image/jpeg",
            "gif" to "image/gif",
            "webp" to "image/webp",
            "jar" to "application/java-archive",
            "zip" to "application/zip",
        )

        fun mimeTypeFor(file: File): String {
            val extension = file.extension.lowercase(Locale.ROOT)
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                ?: FALLBACK_MIME_TYPES[extension]
                ?: "application/octet-stream"
        }

        fun createShareIntent(context: Context, file: File): Intent {
            val uri = uriFor(context, file)
            return Intent(Intent.ACTION_SEND).apply {
                type = mimeTypeFor(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = android.content.ClipData.newUri(
                    context.contentResolver,
                    file.name,
                    uri,
                )
            }
        }
    }
}
