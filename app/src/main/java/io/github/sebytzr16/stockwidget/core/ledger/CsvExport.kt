package io.github.sebytzr16.stockwidget.core.ledger

import java.time.Instant
import java.time.LocalDate

/** RFC 4180 CSV for the ledger. Amounts are always plain dot decimals, independent of locale. */
object CsvExport {

    val HEADER = listOf(
        "id", "symbol", "type", "date", "status", "source", "quantity", "price", "currency", "fees",
        "fx", "fxCurrency", "note",
    )

    fun encode(
        transactions: List<Transaction>,
        delimiter: Char = ',',
        include: (Transaction) -> Boolean = { true },
    ): String {
        val lines = mutableListOf(encodeRow(HEADER, delimiter))
        resolvedLedgerTransactions(transactions).filter(include)
            .forEach { t -> lines += encodeRow(row(t), delimiter, TEXT_NUMERIC_COLUMNS) }
        return lines.joinToString("\r\n", postfix = "\r\n")
    }

    /** Columns holding numbers (quantity, price, fees, FX): never prefixed as text. */
    private val TEXT_NUMERIC_COLUMNS = setOf(6, 7, 9, 10)
    private val HOLDINGS_NUMERIC_COLUMNS = setOf(3, 4, 6)
    private const val FORMULA_CHARS = "=+-@\t\r"

    fun row(t: Transaction): List<String> = listOf(
        t.id,
        t.symbol,
        t.type.name,
        Instant.ofEpochMilli(t.tradeTime).toString(),
        t.status.name,
        t.source.name,
        t.quantity?.toPlainString() ?: "",
        t.unitPrice?.toPlainString() ?: "",
        t.currency,
        t.fees.toPlainString(),
        t.fxRate?.toPlainString() ?: "",
        t.fxCurrency,
        t.note.orEmpty(),
    )

    /**
     * Prefixes text fields that a spreadsheet would treat as a formula with a single quote and
     * escapes a literal leading apostrophe with a second one, so [unescapeText] restores the
     * original text. Numeric columns are left untouched so negative numbers stay numbers.
     * Quotes a field when it contains the delimiter, a quote or a line break.
     */
    fun encodeRow(values: List<String>, delimiter: Char, numericColumns: Set<Int> = emptySet()): String =
        values.mapIndexed { index, raw ->
            val field = if (index !in numericColumns) escapeText(raw) else raw
            if (field.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) {
                "\"" + field.replace("\"", "\"\"") + "\""
            } else {
                field
            }
        }.joinToString(delimiter.toString())

    /** Inverse of the text escaping [encodeRow] applies for spreadsheet formula safety. */
    fun escapeText(raw: String): String =
        if (raw.isNotEmpty() && (raw[0] in FORMULA_CHARS || raw[0] == '\'')) "'$raw" else raw

    fun unescapeText(raw: String): String = when {
        raw.length >= 2 && raw[0] == '\'' && raw[1] == '\'' -> raw.substring(1)
        raw.length >= 2 && raw[0] == '\'' && raw[1] in FORMULA_CHARS -> raw.substring(1)
        else -> raw
    }

    fun fileName(date: LocalDate = LocalDate.now()): String = "stock-widget-transactions-$date.csv"

    val HOLDINGS_HEADER = listOf("symbol", "type", "date", "quantity", "avg_cost", "currency", "invested")

    /**
     * The open positions as a plain table, amounts in plain dot decimals like the ledger CSV. A
     * date column (the export day) and a BUY type make the file re-importable as opening positions.
     */
    fun encodeHoldings(positions: Map<String, LedgerPosition>, date: LocalDate = LocalDate.now()): String {
        val lines = mutableListOf(encodeRow(HOLDINGS_HEADER, ','))
        positions.forEach { (symbol, position) ->
            if (position.quantity.signum() == 0) return@forEach
            lines += encodeRow(
                listOf(
                    symbol,
                    TransactionType.BUY.name,
                    date.toString(),
                    position.quantity.toPlainString(),
                    position.averageCost.toPlainString(),
                    position.currency,
                    position.investedAmount.toPlainString(),
                ),
                ',',
                HOLDINGS_NUMERIC_COLUMNS,
            )
        }
        return lines.joinToString("\r\n", postfix = "\r\n")
    }

    fun holdingsFileName(date: LocalDate = LocalDate.now()): String = "stock-widget-holdings-$date.csv"
}
