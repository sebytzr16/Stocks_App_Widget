package io.github.sebytzr16.stockwidget.work

import io.github.sebytzr16.stockwidget.core.backup.AutoBackup
import io.github.sebytzr16.stockwidget.core.backup.Backup
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate

/** The document operations [AutoBackupFiles] needs, abstracted from the SAF provider. */
internal interface BackupDocuments {
    data class Entry(val id: String, val name: String, val directory: Boolean)

    fun list(): List<Entry>
    fun create(name: String): String
    fun write(id: String, name: String, bytes: ByteArray)
    fun open(id: String, name: String): InputStream
    fun delete(id: String): Boolean
}

internal object AutoBackupFiles {
    private fun matches(input: InputStream, expected: ByteArray): Boolean {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var offset = 0
        while (offset < expected.size) {
            val count = input.read(buffer, 0, minOf(buffer.size, expected.size - offset))
            if (count <= 0) return false
            for (i in 0 until count) {
                if (buffer[i] != expected[offset + i]) return false
            }
            offset += count
        }
        return input.read() == -1
    }

    fun writeAndPrune(
        documents: BackupDocuments,
        date: LocalDate,
        bytes: ByteArray,
        stillAllowed: () -> Boolean = { true },
        ensureActive: () -> Unit = {},
    ): String {
        val existing = documents.list()
        val name = AutoBackup.nextName(date, existing.map { it.name })
        ensureActive()
        if (!stillAllowed()) throw IOException("Backup destination changed")
        val id = documents.create(name)
        if (existing.any { it.id == id }) throw IOException("Provider reused an existing document")
        try {
            documents.write(id, name, bytes)
            ensureActive()
            if (!documents.open(id, name).use { matches(it, bytes) }) {
                throw IOException("Written backup does not match: $name")
            }
            if (!stillAllowed()) throw IOException("Backup destination changed")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            try {
                if (!documents.delete(id)) failure.addSuppressed(IOException("Cannot delete $name"))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (cleanup: Exception) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }

        // Reserve a slot for the verified document even if the clock moved backwards.
        ensureActive()
        val older = existing.filterNot { it.directory }.distinctBy { it.id }.map { it.id to it.name }
        var remaining = AutoBackup.KEEP - 1
        for ((oldId, oldName) in AutoBackup.expiredDocuments(older, keep = 0)) {
            ensureActive()
            if (!stillAllowed()) break
            // A crash can leave a truncated document with a perfectly valid name.
            // Leave unreadable files alone, but never let them displace a restorable backup.
            if (remaining > 0) {
                try {
                    val data = documents.open(oldId, oldName).use { Backup.read(it) }
                    if (Backup.decodeIfPlain(data) != null) remaining--
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The provider may be temporarily unavailable.
                }
                continue
            }
            try {
                documents.delete(oldId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // An undeletable old file can be retried on the next successful backup.
            }
        }
        ensureActive()
        return name
    }
}
