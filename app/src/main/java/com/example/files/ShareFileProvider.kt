package com.example.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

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

        fun mimeTypeFor(file: File): String =
            MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase())
                ?: "application/octet-stream"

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
