package io.github.sebytzr16.stockwidget.work

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import io.github.sebytzr16.stockwidget.BuildConfig
import io.github.sebytzr16.stockwidget.core.backup.AutoBackup
import io.github.sebytzr16.stockwidget.core.backup.Backup
import io.github.sebytzr16.stockwidget.core.backup.BackupBundle
import io.github.sebytzr16.stockwidget.repository
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Writes the same JSON a manual "Export backup" produces into the folder the user picked with
 * the Storage Access Framework, then keeps only the newest [AutoBackup.KEEP] auto-backups.
 * Auto-backups are never encrypted; the setting says so.
 */
internal object AutoBackupRunner {

    /** The worker and "Back up now" share the folder, so their writes and prunes must not interleave. */
    private val lock = Mutex()

    /**
     * Writes one backup to [treeUri] and prunes old ones. Returns the file name written.
     * Check [stillAllowed] before creating the file, after verification and before each deletion.
     */
    suspend fun run(
        context: Context,
        treeUri: Uri,
        now: Long = System.currentTimeMillis(),
        stillAllowed: () -> Boolean = { true },
    ): String {
        val repo = context.repository
        val snapshot = repo.backupSnapshot()
        val bytes = Backup.encode(BackupBundle(Instant.now(), BuildConfig.VERSION_NAME, snapshot))
        val resolver = context.contentResolver
        val date = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val active = coroutineContext
        return try {
            lock.withLock {
                AutoBackupFiles.writeAndPrune(
                    ResolverDocuments(resolver, treeUri),
                    date,
                    bytes,
                    stillAllowed = stillAllowed,
                    ensureActive = { active.ensureActive() },
                )
            }
        } finally {
            bytes.fill(0)
        }
    }
}

/** [BackupDocuments] backed by a DocumentsProvider tree URI. */
private class ResolverDocuments(
    private val resolver: ContentResolver,
    private val treeUri: Uri,
) : BackupDocuments {

    override fun list(): List<BackupDocuments.Entry> {
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val result = ArrayList<BackupDocuments.Entry>()
        resolver.query(childrenUri(), projection, null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idColumn) ?: continue
                val name = cursor.getString(nameColumn) ?: continue
                val directory = cursor.getString(mimeColumn) == DocumentsContract.Document.MIME_TYPE_DIR
                result += BackupDocuments.Entry(documentUri(id).toString(), name, directory)
            }
        } ?: throw IOException("Cannot list the backup folder")
        return result
    }

    override fun create(name: String): String =
        DocumentsContract.createDocument(
            resolver,
            documentUri(DocumentsContract.getTreeDocumentId(treeUri)),
            "application/json",
            name,
        )?.toString() ?: throw IOException("Cannot create $name")

    override fun write(id: String, name: String, bytes: ByteArray) {
        resolver.openOutputStream(Uri.parse(id), "wt")?.use { it.write(bytes) }
            ?: throw IOException("Cannot open $name for writing")
    }

    override fun open(id: String, name: String) =
        resolver.openInputStream(Uri.parse(id))
            ?: throw IOException("Cannot open $name for reading")

    override fun delete(id: String): Boolean =
        DocumentsContract.deleteDocument(resolver, Uri.parse(id))

    private fun childrenUri(): Uri =
        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    private fun documentUri(documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
}
