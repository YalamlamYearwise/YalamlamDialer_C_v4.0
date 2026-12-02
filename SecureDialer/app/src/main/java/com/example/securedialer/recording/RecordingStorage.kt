package com.example.securedialer.recording

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.securedialer.settings.RecordingSettings
import com.example.securedialer.settings.StorageMode
import java.io.File

/** Where a listed recording physically lives. */
enum class RecordingOrigin { MEDIA_STORE, SD_TREE, APP_PRIVATE }

data class RecordingItem(
    val uri: Uri,
    val name: String,
    val dateMs: Long,
    val sizeBytes: Long,
    val origin: RecordingOrigin,
)

/** An open, writable destination for one recording. */
class RecordingOutput(
    val fd: ParcelFileDescriptor,
    private val onFinish: () -> Unit,
    private val onAbort: () -> Unit,
) {
    fun finish() {
        runCatching { fd.close() }
        runCatching { onFinish() }
    }

    fun abort() {
        runCatching { fd.close() }
        runCatching { onAbort() }
    }
}

/**
 * All recording I/O, fully offline.
 *  - INTERNAL: MediaStore Music/SecureDialerRecordings (API 29+), app's external Music dir below that.
 *  - SD_CARD: a folder the user picked with ACTION_OPEN_DOCUMENT_TREE (persisted grant).
 *  - GOOGLE_DRIVE: Drive can't be written silently without a network or an account API, so recordings
 *    are kept in private storage and exported one by one through the system picker (ACTION_CREATE_DOCUMENT).
 */
class RecordingStorage(context: Context) {

    private val ctx = context.applicationContext
    private val resolver = ctx.contentResolver

    private val privateDir: File get() = File(ctx.filesDir, PRIVATE_DIR).apply { mkdirs() }

    private val legacyMusicDir: File
        get() = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: ctx.filesDir, FOLDER).apply { mkdirs() }

    // ---------- write ----------

    fun open(settings: RecordingSettings, baseName: String): RecordingOutput? = try {
        when (settings.mode) {
            StorageMode.INTERNAL -> openInternal(baseName)
            StorageMode.SD_CARD -> openSd(settings.sdTreeUri, baseName) ?: openInternal(baseName)
            StorageMode.GOOGLE_DRIVE -> openPrivate(baseName)
        }
    } catch (e: Exception) {
        null
    }

    private fun openPrivate(baseName: String): RecordingOutput {
        val file = File(privateDir, "$baseName.m4a")
        val fd = ParcelFileDescriptor.open(
            file,
            ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
        )
        return RecordingOutput(fd, onFinish = {}, onAbort = { file.delete() })
    }

    private fun openInternal(baseName: String): RecordingOutput {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val file = File(legacyMusicDir, "$baseName.m4a")
            val fd = ParcelFileDescriptor.open(
                file,
                ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
            )
            return RecordingOutput(fd, onFinish = {}, onAbort = { file.delete() })
        }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$baseName.m4a")
            put(MediaStore.Audio.Media.MIME_TYPE, MIME)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$FOLDER")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(audioCollection(), values) ?: error("MediaStore insert failed")
        val fd = resolver.openFileDescriptor(uri, "rw") ?: run {
            resolver.delete(uri, null, null)
            error("cannot open $uri")
        }
        return RecordingOutput(
            fd,
            onFinish = {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            },
            onAbort = { resolver.delete(uri, null, null) },
        )
    }

    private fun openSd(treeUriString: String?, baseName: String): RecordingOutput? {
        val tree = treeUriString?.let(Uri::parse) ?: return null
        if (!hasWriteGrant(tree)) return null
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(resolver, parent, MIME, baseName) ?: return null
        val fd = resolver.openFileDescriptor(doc, "rw") ?: return null
        return RecordingOutput(
            fd,
            onFinish = {},
            onAbort = { runCatching { DocumentsContract.deleteDocument(resolver, doc) } },
        )
    }

    fun hasWriteGrant(tree: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

    // ---------- read ----------

    /** Every recording we can see, newest first, across all three locations. */
    fun list(settings: RecordingSettings): List<RecordingItem> {
        val out = ArrayList<RecordingItem>()
        out += runCatching { listMedia() }.getOrDefault(emptyList())
        out += runCatching { listFiles(privateDir, RecordingOrigin.APP_PRIVATE) }.getOrDefault(emptyList())
        settings.sdTreeUri?.let { out += runCatching { listTree(Uri.parse(it)) }.getOrDefault(emptyList()) }
        return out.sortedByDescending { it.dateMs }
    }

    private fun listMedia(): List<RecordingItem> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return listFiles(legacyMusicDir, RecordingOrigin.MEDIA_STORE)
        }
        val items = ArrayList<RecordingItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
        )
        resolver.query(
            audioCollection(),
            projection,
            "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
            arrayOf("${Environment.DIRECTORY_MUSIC}/$FOLDER%"),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                items += RecordingItem(
                    uri = ContentUris.withAppendedId(audioCollection(), c.getLong(0)),
                    name = c.getString(1).orEmpty(),
                    dateMs = c.getLong(2) * 1000,
                    sizeBytes = c.getLong(3),
                    origin = RecordingOrigin.MEDIA_STORE,
                )
            }
        }
        return items
    }

    private fun listFiles(dir: File, origin: RecordingOrigin): List<RecordingItem> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".m4a") }.orEmpty().map {
            RecordingItem(Uri.fromFile(it), it.name, it.lastModified(), it.length(), origin)
        }

    private fun listTree(tree: Uri): List<RecordingItem> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val items = ArrayList<RecordingItem>()
        resolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1).orEmpty()
                val mime = c.getString(4).orEmpty()
                if (!mime.startsWith("audio/") && !name.endsWith(".m4a")) continue
                items += RecordingItem(
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                    name = name,
                    dateMs = c.getLong(2),
                    sizeBytes = c.getLong(3),
                    origin = RecordingOrigin.SD_TREE,
                )
            }
        }
        return items
    }

    // ---------- modify ----------

    fun delete(item: RecordingItem): Boolean = try {
        when (item.origin) {
            RecordingOrigin.MEDIA_STORE ->
                if (item.uri.scheme == "file") File(requireNotNull(item.uri.path)).delete()
                else resolver.delete(item.uri, null, null) > 0
            RecordingOrigin.SD_TREE -> DocumentsContract.deleteDocument(resolver, item.uri)
            RecordingOrigin.APP_PRIVATE -> File(requireNotNull(item.uri.path)).delete()
        }
    } catch (e: Exception) {
        false
    }

    /** Copies [item] into a document the user created through the system picker (SD card, Drive, ...). */
    fun exportTo(item: RecordingItem, destination: Uri): Boolean = try {
        val input = resolver.openInputStream(item.uri) ?: error("no input")
        val output = resolver.openOutputStream(destination, "w") ?: error("no output")
        input.use { i -> output.use { o -> i.copyTo(o) } }
        true
    } catch (e: Exception) {
        false
    }

    private fun audioCollection(): Uri =
        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    companion object {
        const val FOLDER = "SecureDialerRecordings"
        const val MIME = "audio/mp4"
        private const val PRIVATE_DIR = "pending_recordings"
    }
}
