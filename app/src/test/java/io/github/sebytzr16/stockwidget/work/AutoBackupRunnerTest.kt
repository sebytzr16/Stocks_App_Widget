package io.github.sebytzr16.stockwidget.work

import io.github.sebytzr16.stockwidget.core.backup.AutoBackup
import io.github.sebytzr16.stockwidget.core.backup.Backup
import io.github.sebytzr16.stockwidget.core.backup.BackupBundle
import io.github.sebytzr16.stockwidget.core.backup.BackupSnapshot
import io.github.sebytzr16.stockwidget.core.Codec
import io.github.sebytzr16.stockwidget.core.UserData
import io.github.sebytzr16.stockwidget.core.ledger.Ledger
import io.github.sebytzr16.stockwidget.core.ledger.LedgerCodec
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate

class AutoBackupRunnerTest {
    private val date = LocalDate.of(2026, 12, 3)
    private val bytes = Backup.encode(
        BackupBundle(Instant.EPOCH, "test", BackupSnapshot(Codec.encodeUser(UserData()), LedgerCodec.encode(Ledger()))),
    )
    private val docs = FakeDocuments()
    private val previous = docs.files.toMap()

    @Test
    fun repeatedWritesNeverReuseTheLegacyOrSameDayDocument() {
        val first = AutoBackupFiles.writeAndPrune(docs, date, bytes)
        val second = AutoBackupFiles.writeAndPrune(docs, date, byteArrayOf(2))
        assertEquals("stock-widget-backup-20261203-00000001.json", first)
        assertEquals("stock-widget-backup-20261203-00000002.json", second)
        assertEquals(date, AutoBackup.dayOf(second))
        assertArrayEquals(bytes, docs.files[first])
        assertArrayEquals(byteArrayOf(2), docs.files[second])
        assertArrayEquals(bytes, docs.files[AutoBackup.fileName(date)])
        assertEquals(AutoBackup.KEEP, docs.files.size)
    }

    @Test
    fun crashBeforeVerificationLeavesEveryPreviousBackupAndNextRunUsesANewName() {
        docs.onWrite = { throw SimulatedCrash() }
        assertThrows(SimulatedCrash::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        assertTrue(docs.files.entries.containsAll(previous.entries))
        assertTrue(docs.deletes.isEmpty())
        docs.onWrite = {}
        val next = AutoBackupFiles.writeAndPrune(docs, date, bytes)
        assertEquals("stock-widget-backup-20261203-00000002.json", next)
        assertArrayEquals(bytes, docs.files[next])
    }

    @Test
    fun fourInterruptedWritesCannotDisplaceTheLastGoodBackups() {
        docs.onWrite = { throw SimulatedCrash() }
        repeat(4) {
            assertThrows(SimulatedCrash::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        }
        docs.onWrite = {}
        AutoBackupFiles.writeAndPrune(docs, date, bytes)
        assertEquals(previous.keys.drop(4), docs.deletes)
        previous.keys.take(4).forEach { assertArrayEquals(bytes, docs.files[it]) }
    }

    @Test
    fun oversizedOutputStopsAtFirstTrailingByte() {
        val expected = ByteArray(20_000) { it.toByte() }
        var reads = 0
        docs.stream = {
            object : InputStream() {
                override fun read(): Int {
                    check(reads <= expected.size) { "Read beyond first trailing byte" }
                    return reads++ and 255
                }
            }
        }
        assertThrows(IOException::class.java) { AutoBackupFiles.writeAndPrune(docs, date, expected) }
        assertEquals(expected.size + 1, reads)
        assertEquals(previous, docs.files)
    }

    @Test
    fun failedVerificationDeletesOnlyTheNewFile() {
        docs.onRead = { byteArrayOf() }
        assertThrows(IOException::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        assertEquals(previous, docs.files)
        assertEquals(listOf("stock-widget-backup-20261203-00000001.json"), docs.deletes)
    }

    @Test
    fun failedWriteOrRevokedFolderLeavesOldFilesAlone() {
        docs.onWrite = { throw IOException("partial write") }
        assertThrows(IOException::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        assertEquals(previous, docs.files)
        var allowed = true
        docs.onWrite = { allowed = false }
        assertThrows(IOException::class.java) {
            AutoBackupFiles.writeAndPrune(docs, date, bytes, stillAllowed = { allowed })
        }
        assertEquals(previous, docs.files)
    }

    @Test
    fun pruningContinuesAfterFailuresAndProtectsVerifiedFileDespiteClockRollback() {
        docs.files["receipt.pdf"] = bytes
        docs.files["stock-widget-backup-20200101.json"] = bytes
        docs.onDelete = {
            when (docs.deletes.size) {
                1 -> throw SecurityException("denied")
                2 -> false
                else -> true
            }
        }
        val name = AutoBackupFiles.writeAndPrune(docs, date.minusYears(2), bytes)
        assertArrayEquals(bytes, docs.files[name])
        assertEquals(3, docs.deletes.size)
        assertFalse(docs.files.containsKey(docs.deletes.last()))
        assertTrue(docs.files.containsKey("receipt.pdf"))
        assertTrue(docs.files.containsKey("stock-widget-backup-20200101.json"))
    }

    @Test
    fun cancellationDuringReadCleanupOrPrunePropagates() {
        docs.onRead = { throw CancellationException("read") }
        assertThrows(CancellationException::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        docs.onRead = { byteArrayOf() }
        docs.onDelete = { throw CancellationException("delete") }
        assertThrows(CancellationException::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        docs.onRead = { it }
        assertThrows(CancellationException::class.java) { AutoBackupFiles.writeAndPrune(docs, date, bytes) }
        assertTrue(docs.files.entries.containsAll(previous.entries))
        assertEquals(2, docs.deletes.size)
    }

    @Test
    fun cancellationAfterVerificationSkipsPruning() {
        var verified = false
        docs.onRead = { verified = true; it }
        assertThrows(CancellationException::class.java) {
            AutoBackupFiles.writeAndPrune(docs, date, bytes, ensureActive = {
                if (verified) throw CancellationException("stop")
            })
        }
        assertTrue(docs.deletes.isEmpty())
        assertTrue(docs.files.entries.containsAll(previous.entries))
    }

    private class SimulatedCrash : Error()

    private inner class FakeDocuments : BackupDocuments {
        val files = (0..6).associateTo(linkedMapOf()) {
            AutoBackup.fileName(date.minusDays(it.toLong())) to bytes.copyOf()
        }
        val deletes = mutableListOf<String>()
        var onWrite: () -> Unit = {}
        var onRead: (ByteArray) -> ByteArray = { it }
        var onDelete: () -> Boolean = { true }

        override fun list() = files.keys.map {
            BackupDocuments.Entry(it, it, directory = it == "stock-widget-backup-20200101.json")
        }

        override fun create(name: String): String {
            check(name !in files)
            files[name] = byteArrayOf()
            return name
        }

        override fun write(id: String, name: String, bytes: ByteArray) {
            files[id] = bytes.copyOf(1)
            onWrite()
            files[id] = bytes.copyOf()
        }

        var stream: (ByteArray) -> InputStream = { it.inputStream() }
        override fun open(id: String, name: String) = stream(onRead(files.getValue(id)))

        override fun delete(id: String): Boolean {
            deletes += id
            return onDelete() && files.remove(id) != null
        }
    }
}
