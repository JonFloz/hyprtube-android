package dev.jon.hyprtube.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/**
 * Cross-version media saver supporting Android 7.0 (API 24) through Android 16 (API 36),
 * including Samsung Gallery & Samsung Music immediate indexing via MediaStore IS_PENDING.
 */
object MediaStoreSaver {

    data class SavedFile(
        val displayPath: String,
        val contentUri: String,
    )

    fun saveToPublicMedia(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isAudio: Boolean,
        title: String = "",
        artist: String = "",
        album: String = "",
    ): SavedFile {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStoreQ(context, sourceFile, displayName, mimeType, isAudio, title, artist, album)
        } else {
            saveLegacyPublic(context, sourceFile, displayName, mimeType, isAudio)
        }
    }

    private fun saveWithMediaStoreQ(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isAudio: Boolean,
        title: String,
        artist: String,
        album: String,
    ): SavedFile {
        val resolver = context.contentResolver
        val collection = if (isAudio) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val relFolder = if (isAudio) {
            "${Environment.DIRECTORY_MUSIC}/HyprTube"
        } else {
            "${Environment.DIRECTORY_MOVIES}/HyprTube"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relFolder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (title.isNotBlank()) put(MediaStore.MediaColumns.TITLE, title)
            if (isAudio) {
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist)
                if (album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, album)
            }
        }

        val uri = resolver.insert(collection, values)
            ?: throw IOException("No se pudo crear entrada en MediaStore para $displayName")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: throw IOException("No se pudo abrir OutputStream de MediaStore")

            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            return SavedFile(
                displayPath = "$relFolder/$displayName",
                contentUri = uri.toString(),
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyPublic(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isAudio: Boolean,
    ): SavedFile {
        val typeDir = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val targetDir = try {
            val pub = File(Environment.getExternalStoragePublicDirectory(typeDir), "HyprTube")
            if (pub.exists() || pub.mkdirs()) pub else null
        } catch (_: Throwable) {
            null
        } ?: File(context.getExternalFilesDir(typeDir) ?: context.filesDir, "HyprTube").apply { mkdirs() }

        var target = File(targetDir, displayName)
        if (target.exists()) {
            val base = displayName.substringBeforeLast('.')
            val ext = displayName.substringAfterLast('.', "")
            target = File(targetDir, "${base}_${System.currentTimeMillis() % 10000}.$ext")
        }

        sourceFile.copyTo(target, overwrite = true)
        MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null,
        )
        val safeContentUri = runCatching {
            FileProvider.getUriForFile(
                context.applicationContext,
                "${context.packageName}.fileprovider",
                target,
            ).toString()
        }.getOrElse { "" }
        return SavedFile(
            displayPath = target.absolutePath,
            contentUri = safeContentUri,
        )
    }
}
