package org.questtools.rootcleanup

import android.annotation.TargetApi
import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun logFileName(): String {
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.US))
    return "NBD-RootCleanup-$stamp.txt"
}

fun writeLog(resolver: ContentResolver, uri: Uri, contents: String) {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT && contents.isNotBlank())
    val stream = checkNotNull(resolver.openOutputStream(uri, "w"))
    stream.bufferedWriter(Charsets.UTF_8).use { it.write(contents) }
}

@TargetApi(29)
fun saveToDownloads(resolver: ContentResolver, contents: String): String {
    val name = logFileName()
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
    try {
        writeLog(resolver, uri, contents)
        val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        check(resolver.update(uri, publish, null, null) == 1)
        return name
    } catch (error: Exception) {
        // Discard only the unfinished entry this operation just created.
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
}
