package com.wa.beastclient.domain.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.wa.beastclient.core.service.WaRealtimeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Mero Chat's own backup: the linked-device session, the chat database and the media, in one
 * zip file the person keeps. Nothing here talks to Google or to WhatsApp.
 *
 * The session is the point. A WhatsApp linked device keeps its credentials in `wa_rust.db`, so a
 * restore puts the same device back on the account instead of asking for a new QR code, as long
 * as the phone has not unlinked it in the meantime.
 */
object MeroBackupManager {

    const val PREFS = "mero_backup"
    const val KEY_FOLDER_URI = "folder_uri"
    const val KEY_FOLDER_NAME = "folder_name"
    const val KEY_AUTO = "auto_enabled"
    const val KEY_FREQUENCY = "frequency"
    const val KEY_KEEP = "keep"
    const val KEY_INCLUDE_MEDIA = "include_media"
    const val KEY_LAST_AT = "last_at"
    const val KEY_LAST_OK = "last_ok"
    const val KEY_LAST_ERROR = "last_error"

    const val FREQ_DAILY = "daily"
    const val FREQ_WEEKLY = "weekly"

    private const val WORK_NAME = "mero-auto-backup"
    private const val MANIFEST = "mero-backup.json"
    private const val FORMAT = 1
    private const val FILE_PREFIX = "MeroChat-Backup-"

    /** Folders that are rebuilt from scratch or downloaded again, so they stay out of a backup. */
    private val EXCLUDED_DIRS = setOf(
        "cache", "code_cache", "logs", "updates", "models", "whisper_models",
        "emoji_fonts", "fonts", "tmp", "no_backup"
    )

    /** Media folders, left out when the person only wants the session and the chats. */
    private val MEDIA_DIRS = setOf("media", "vault", "stickers")

    data class Summary(
        val files: Int,
        val bytes: Long,
        val media: Boolean,
        val accounts: Int
    )

    data class RestoreResult(val files: Int, val bytes: Long, val manifest: JSONObject?)

    fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun suggestedFileName(now: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(now))
        return "$FILE_PREFIX$stamp.zip"
    }

    fun lastBackupAt(context: Context): Long = prefs(context).getLong(KEY_LAST_AT, 0L)

    fun folderLabel(context: Context): String =
        prefs(context).getString(KEY_FOLDER_NAME, null).orEmpty()

    fun includeMedia(context: Context): Boolean = prefs(context).getBoolean(KEY_INCLUDE_MEDIA, true)

    // ---------------------------------------------------------------- export

    suspend fun exportTo(context: Context, uri: Uri, includeMedia: Boolean): Summary =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val out = resolver.openOutputStream(uri, "wt")
                ?: throw IllegalStateException("Couldn't open the file to write the backup")
            val summary = ZipOutputStream(BufferedOutputStream(out, 1 shl 16)).use { zip ->
                writeArchive(context, zip, includeMedia)
            }
            val p = prefs(context).edit()
                .putLong(KEY_LAST_AT, System.currentTimeMillis())
                .putBoolean(KEY_LAST_OK, true)
                .remove(KEY_LAST_ERROR)
                .putBoolean(KEY_INCLUDE_MEDIA, includeMedia)
            p.apply()
            summary
        }

    private fun writeArchive(context: Context, zip: ZipOutputStream, includeMedia: Boolean): Summary {
        var files = 0
        var bytes = 0L
        var accounts = 0

        val root = context.applicationContext.filesDir
        val accountsDir = File(root, "accounts")
        accounts = if (accountsDir.isDirectory) {
            accountsDir.listFiles()?.count { it.isDirectory } ?: 0
        } else 0

        val manifest = JSONObject()
            .put("format", FORMAT)
            .put("app", "Mero Chat")
            .put("created_at", System.currentTimeMillis())
            .put("include_media", includeMedia)
            .put("accounts", accounts)
        zip.putNextEntry(ZipEntry(MANIFEST))
        zip.write(manifest.toString().toByteArray())
        zip.closeEntry()

        val dataDir = File(context.applicationInfo.dataDir)
        val prefsDir = File(dataDir, "shared_prefs")

        fun addFile(file: File, entryName: String, store: Boolean) {
            if (!file.isFile) return
            val entry = ZipEntry(entryName)
            if (store) entry.method = ZipEntry.STORED.also {
                entry.size = file.length()
                entry.compressedSize = file.length()
                entry.crc = crcOf(file)
            }
            zip.putNextEntry(entry)
            file.inputStream().use { it.copyTo(zip, 1 shl 16) }
            zip.closeEntry()
            files += 1
            bytes += file.length()
        }

        fun walk(dir: File, prefix: String) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                val name = child.name
                val entryName = "$prefix$name"
                if (child.isDirectory) {
                    if (name in EXCLUDED_DIRS) continue
                    if (!includeMedia && prefix == "files/" && name in MEDIA_DIRS) continue
                    walk(child, "$entryName/")
                } else {
                    if (name.endsWith("-wal") || name.endsWith("-shm")) continue
                    val store = entryName.contains("/media/") || entryName.contains("/vault/")
                    addFile(child, entryName, store)
                }
            }
        }

        walk(root, "files/")
        if (prefsDir.isDirectory) walk(prefsDir, "shared_prefs/")

        return Summary(files = files, bytes = bytes, media = includeMedia, accounts = accounts)
    }

    private fun crcOf(file: File): Long {
        val crc = java.util.zip.CRC32()
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                crc.update(buf, 0, read)
            }
        }
        return crc.value
    }

    // --------------------------------------------------------------- restore

    /**
     * Replaces this install's data with the backup in [uri]. The caller is expected to confirm
     * with the person first: everything on the phone for Mero Chat is replaced.
     */
    suspend fun restoreFrom(context: Context, uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val resolver = app.contentResolver
        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Couldn't open that file")

        // First pass: read the manifest and check this is one of our backups before touching data.
        var manifest: JSONObject? = null
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == MANIFEST) {
                    manifest = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                    break
                }
                zip.closeEntry()
            }
        }
        val parsed = manifest ?: throw IllegalStateException("That file is not a Mero Chat backup")

        app.stopService(Intent(app, WaRealtimeService::class.java))

        val root = app.filesDir
        val dataDir = File(app.applicationInfo.dataDir)
        val prefsDir = File(dataDir, "shared_prefs")

        // Clear what the backup carries, leave the rebuilt-on-launch folders alone.
        root.listFiles()?.forEach { child ->
            if (child.name !in EXCLUDED_DIRS) child.deleteRecursively()
        }
        prefsDir.listFiles()?.forEach { it.deleteRecursively() }

        var files = 0
        var bytes = 0L
        val second = resolver.openInputStream(uri) ?: throw IllegalStateException("Couldn't open that file")
        ZipInputStream(second.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }
                val target = when {
                    name.startsWith("files/") -> File(root, name.removePrefix("files/"))
                    name.startsWith("shared_prefs/") -> File(prefsDir, name.removePrefix("shared_prefs/"))
                    else -> null
                }
                if (target != null) {
                    val canonical = target.canonicalFile
                    val base = if (name.startsWith("files/")) root.canonicalFile else prefsDir.canonicalFile
                    if (canonical.path.startsWith(base.path + File.separator)) {
                        canonical.parentFile?.mkdirs()
                        canonical.outputStream().use { out -> zip.copyTo(out, 1 shl 16) }
                        files += 1
                        bytes += canonical.length()
                    }
                }
                zip.closeEntry()
            }
        }

        RestoreResult(files = files, bytes = bytes, manifest = parsed)
    }

    /** Called after a restore: the process must start clean so the session loads from the file. */
    fun restartApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) context.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    // ------------------------------------------------------- scheduled backup

    fun schedule(context: Context, frequency: String) {
        val days = if (frequency == FREQ_WEEKLY) 7L else 1L
        val request = PeriodicWorkRequestBuilder<MeroBackupWorker>(days, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelSchedule(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }

    /** Writes one backup into the chosen folder and prunes the older ones. */
    suspend fun backupToFolder(context: Context): Summary = withContext(Dispatchers.IO) {
        val p = prefs(context)
        val folder = p.getString(KEY_FOLDER_URI, null)
            ?: throw IllegalStateException("No backup folder chosen yet")
        val tree = Uri.parse(folder)
        val name = suggestedFileName()
        val uri = DocumentsContract.createDocument(
            context.contentResolver, tree, "application/zip", name
        ) ?: throw IllegalStateException("Couldn't create the backup file in that folder")
        val summary = exportTo(context, uri, includeMedia(context))
        prune(context, tree, p.getInt(KEY_KEEP, 5).coerceAtLeast(1))
        summary
    }

    private fun prune(context: Context, tree: Uri, keep: Int) {
        runCatching {
            val resolver = context.contentResolver
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree)
            )
            val found = mutableListOf<Pair<String, String>>()
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val name = cursor.getString(1) ?: continue
                    if (name.startsWith(FILE_PREFIX) && name.endsWith(".zip")) {
                        found += id to name
                    }
                }
            }
            found.sortByDescending { it.second }
            found.drop(keep).forEach { (id, _) ->
                runCatching {
                    DocumentsContract.deleteDocument(
                        resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    )
                }
            }
        }
    }
}
