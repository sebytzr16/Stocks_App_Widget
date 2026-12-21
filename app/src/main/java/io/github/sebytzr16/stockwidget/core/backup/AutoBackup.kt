package io.github.sebytzr16.stockwidget.core.backup

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Daily sequence numbers sort after the original date-only name for the same day. */
internal object AutoBackup {

    /** How many auto-backup files are kept; older ones of the same name pattern are deleted. */
    const val KEEP = 5

    private val NAME = Regex("""^stock-widget-backup-(\d{8})(?:-(\d{8}))?\.json$""")
    private val DAY = DateTimeFormatter.BASIC_ISO_DATE

    /** The file name for a backup taken on [date], e.g. `stock-widget-backup-20261203.json`. */
    fun fileName(date: LocalDate): String = "stock-widget-backup-${date.format(DAY)}.json"

    fun nextName(date: LocalDate, names: Collection<String>): String {
        val prefix = fileName(date).removeSuffix(".json") + "-"
        val last = names.filter { it.startsWith(prefix) }
            .mapNotNull { NAME.matchEntire(it)?.groupValues?.get(2)?.toIntOrNull() }
            .maxOrNull() ?: 0
        check(last < 99_999_999) { "Daily backup sequence exhausted" }
        return prefix + (last + 1).toString().padStart(8, '0') + ".json"
    }

    /** The day encoded in an auto-backup file name, or null when the name is not ours. */
    fun dayOf(name: String): LocalDate? {
        val value = NAME.matchEntire(name)?.groupValues?.get(1) ?: return null
        return try {
            LocalDate.parse(value, DAY)
        } catch (_: java.time.format.DateTimeParseException) {
            null
        }
    }

    /**
     * The auto-backup file names to delete so at most [KEEP] remain, keeping the newest by day.
     * Names that are not auto-backup files are ignored entirely.
     */
    fun expired(names: Collection<String>): List<String> =
        expiredDocuments(names.map { it to it }).map { it.second }

    /** Rank individual documents, including providers with duplicate display names. */
    fun expiredDocuments(rows: List<Pair<String, String>>, keep: Int = KEEP): List<Pair<String, String>> =
        rows.filter { dayOf(it.second) != null }
            .sortedByDescending { it.second.removeSuffix(".json") }
            .drop(keep)
}
