package io.github.sebytzr16.stockwidget.core.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.sebytzr16.stockwidget.core.Codec
import io.github.sebytzr16.stockwidget.core.Settings
import io.github.sebytzr16.stockwidget.core.UserData
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import io.github.sebytzr16.stockwidget.core.recurring.id

class CsvTest {

    @Test
    fun exportAndImportRoundTripKeepsQuotedFieldsAndAmounts() {
        val note = "Bought, then \"topped up\"\nsecond line"
        val original = Transaction(
            id = "t1",
            symbol = "ABC",
            type = TransactionType.BUY,
            tradeTime = at("2026-01-10", 9, 30),
            quantity = BigDecimal("1.25"),
            unitPrice = BigDecimal("10.50"),
            currency = "USD",
            fees = BigDecimal("0.25"),
            fxRate = BigDecimal("1.08"),
            note = note,
        )
        val exported = CsvExport.encode(listOf(original))
        assertTrue(exported.contains("\"Bought, then \"\"topped up\"\"\nsecond line\""))

        val table = CsvTables.parse(exported)
        assertEquals(',', table.delimiter)
        val mapping = CsvMappingRules.suggest(table.headers)
        assertTrue(mapping.isUsable())
        val plan = planImport(Ledger(), table, mapping, CsvTables.detectDecimalStyle(
            table.rows.flatMap { row -> listOf(row[6], row[7]) },
        ))
        val row = plan.rows.single()
        assertTrue(row.issues.isEmpty())
        assertFalse(row.duplicate)
        val copy = row.toTransaction("copy")!!
        assertEquals(original.symbol, copy.symbol)
        assertEquals(original.type, copy.type)
        assertEquals(original.tradeTime, copy.tradeTime)
        assertEquals(original.currency, copy.currency)
        assertEquals(0, original.quantity!!.compareTo(copy.quantity!!))
        assertEquals(0, original.unitPrice!!.compareTo(copy.unitPrice!!))
        assertEquals(0, original.fees.compareTo(copy.fees))
        assertEquals(0, original.fxRate!!.compareTo(copy.fxRate!!))
        assertEquals(original.note, copy.note)
        assertEquals(TransactionSource.IMPORTED, copy.source)
        assertEquals(TransactionStatus.CONFIRMED, copy.status)
    }

    @Test
    fun reimportingAConfirmedExportIsMarkedDuplicate() {
        val original = buy("1", "ABC", "2026-01-10", "10", "10")
        val table = CsvTables.parse(CsvExport.encode(listOf(original)))
        val plan = plan(table, Ledger(listOf(original)))
        assertTrue(plan.rows.single().duplicate)
        assertTrue(plan.importable.isEmpty())
    }

    @Test
    fun importingAnExportedEstimateIsRefusedInsteadOfConfirmed() {
        val estimate = buy("e1", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.ESTIMATED,
            status = TransactionStatus.ESTIMATED,
        )
        val table = CsvTables.parse(CsvExport.encode(listOf(estimate)))
        val mapping = CsvMappingRules.suggest(table.headers)
        assertEquals(4, mapping.column(CsvField.STATUS))
        val plan = planImport(Ledger(), table, mapping, DecimalStyle.DOT)
        val row = plan.rows.single()
        assertTrue(CsvIssue.UNSUPPORTED_STATUS in row.issues)
        assertTrue(plan.importable.isEmpty())
    }

    @Test
    fun duplicateImportCheckCoversEstimatesSkippedRowsAndTheBatch() {
        val estimate = buy("e1", "ABC", "2026-01-10", "5", "10")
            .copy(source = TransactionSource.ESTIMATED, status = TransactionStatus.ESTIMATED)
        val skipped = buy("s1", "ABC", "2026-01-10", "3", "3")
            .copy(status = TransactionStatus.SKIPPED)
        val ledger = Ledger(listOf(estimate, skipped))
        val repeatedEstimate = buy("i1", "ABC", "2026-01-11", "5", "10")
        val repeatedSkipped = buy("i2", "ABC", "2026-01-10", "3", "3")
        val twice = buy("i3", "ABC", "2026-02-10", "7", "7")

        assertEquals(2, ledger.duplicateImportRows(listOf(repeatedEstimate, repeatedSkipped)).size)
        // A row being reconciled is expected to match its estimate.
        assertTrue(ledger.duplicateImportRows(listOf(repeatedEstimate), setOf("e1")).isEmpty())
        // An unchecked reconcile match is refused even outside the one-day duplicate window.
        val twoDaysLater = buy("i5", "ABC", "2026-01-12", "5", "10")
        assertEquals(listOf("i5"), ledger.duplicateImportRows(listOf(twoDaysLater)).map { it.id })
        // A row repeated inside one batch is written once.
        assertEquals(listOf("i4"), ledger.duplicateImportRows(listOf(twice, twice.copy(id = "i4"))).map { it.id })
    }

    @Test
    fun rejectsSeparatorsThatAreNotValidGrouping() {
        assertNull(CsvNumbers.parse("1,23", DecimalStyle.DOT))
        assertNull(CsvNumbers.parse("1.23", DecimalStyle.COMMA))
        assertNull(CsvNumbers.parse("1,2345", DecimalStyle.DOT))
        assertEquals(BigDecimal("1234.5"), CsvNumbers.parse("1,234.5", DecimalStyle.DOT))
        assertEquals(BigDecimal("1234.5"), CsvNumbers.parse("1.234,5", DecimalStyle.COMMA))

        val rows = plan(
            table("date,symbol,type,quantity,price,currency\n2026-01-10,ABC,BUY,\"1,23\",10,USD\n"),
            Ledger(),
        ).rows
        assertTrue(CsvIssue.BAD_QUANTITY in rows.single().issues)
    }

    @Test
    fun exportUsesDotDecimalsRegardlessOfLocale() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val transaction = Transaction(
                "t1", "ABC", TransactionType.BUY, 0L,
                BigDecimal("12.5"), BigDecimal("3.25"), "EUR", BigDecimal("1.5"),
            )
            val row = CsvExport.row(transaction)
            assertEquals("12.5", row[6])
            assertEquals("3.25", row[7])
            assertEquals(BigDecimal("3.25"), CsvNumbers.parse(row[7], DecimalStyle.DOT))
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun detectsSemicolonAndTabDelimiters() {
        assertEquals(';', CsvTables.detectDelimiter("date;symbol;type\n2026-01-10;ABC;BUY"))
        assertEquals('\t', CsvTables.detectDelimiter("date\tsymbol\ttype\n2026-01-10\tABC\tBUY"))
        assertEquals(',', CsvTables.detectDelimiter("date,symbol,type\n2026-01-10,ABC,BUY"))
        assertEquals(';', CsvTables.detectDelimiter("\"a;b\";c\nd;e"))
    }

    @Test
    fun parsesQuotedCommasAndNewlines() {
        val table = CsvTables.parse("a,b\n\"x,y\",\"line1\nline2\"\n")
        assertEquals(listOf("a", "b"), table.headers)
        assertEquals(listOf("x,y", "line1\nline2"), table.rows.single())
    }

    @Test
    fun detectsCommaAndDotDecimalStyles() {
        assertEquals(DecimalStyle.COMMA, CsvTables.detectDecimalStyle(listOf("1,25", "10,50")))
        assertEquals(DecimalStyle.DOT, CsvTables.detectDecimalStyle(listOf("1.25", "10.50")))
        assertEquals(BigDecimal("1250.50"), CsvNumbers.parse("1.250,50", DecimalStyle.COMMA))
        assertEquals(BigDecimal("1250.50"), CsvNumbers.parse("1,250.50", DecimalStyle.DOT))
        assertNull(CsvNumbers.parse("abc", DecimalStyle.DOT))
    }

    @Test
    fun duplicateRowsAreMarkedAndNotImported() {
        val existing = buy("1", "ABC", "2026-01-10", "10", "10")
        val csv = "date,symbol,type,quantity,price,currency\n2026-01-11,ABC,BUY,10,10,USD\n"
        val plan = plan(table(csv), Ledger(listOf(existing)))
        assertTrue(plan.rows.single().duplicate)
        assertTrue(plan.importable.isEmpty())
    }

    @Test
    fun badRowsCarryPerRowIssues() {
        val csv = "date,symbol,type,quantity,price,currency\n" +
            "nope,ABC,BUY,10,10,USD\n" +
            "2026-01-10,,BUY,10,10,USD\n" +
            "2026-01-10,ABC,WHAT,10,10,USD\n" +
            "2026-01-10,ABC,BUY,twelve,10,USD\n"
        val rows = plan(table(csv), Ledger()).rows
        assertTrue(CsvIssue.BAD_DATE in rows[0].issues)
        assertTrue(CsvIssue.MISSING_SYMBOL in rows[1].issues)
        assertTrue(CsvIssue.UNKNOWN_TYPE in rows[2].issues)
        assertTrue(CsvIssue.BAD_QUANTITY in rows[3].issues)
        assertTrue(rows.all { !it.isImportable })
    }

    @Test
    fun reconcilesAnEstimateWithoutDoubleCounting() {
        val estimate = buy("e1", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.ESTIMATED,
            status = TransactionStatus.ESTIMATED,
        )
        val ledger = Ledger(listOf(estimate))
        val csv = "date,symbol,type,quantity,price,currency\n2026-01-11,ABC,BUY,5,10,USD\n"
        val plan = plan(table(csv), ledger)
        val row = plan.rows.single()
        assertNotNull(row.reconcile)
        assertEquals("e1", row.reconcile!!.id)
        assertFalse(row.duplicate)
        assertEquals(setOf(row.line), plan.defaultReconcileLines)

        val selection = plan.selection(setOf(row.line))
        assertEquals(setOf("e1"), selection.reconcileEstimateIds)
        val updated = ledger.withImport(selection.transactions, selection.reconcileEstimateIds, now = 99)
        val position = ledgerPositions(updated.transactions).getValue("ABC")
        assertEquals(0, BigDecimal("5").compareTo(position.quantity))
        assertEquals(1, updated.transactions.count { it.type == TransactionType.CORRECTION })
    }

    @Test
    fun confirmedRecurringPurchaseIsReconciledInsteadOfDuplicated() {
        val key = OccurrenceKey("plan", LocalDateTime.parse("2026-01-10T09:30"))
        val recurring = buy("recurring:${key.id}", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.MANUAL,
            status = TransactionStatus.CONFIRMED,
            occurrenceId = key.id,
        )
        val ledger = Ledger(
            transactions = listOf(recurring),
            occurrences = listOf(OccurrenceState(key, TransactionStatus.CONFIRMED, recurring.id)),
        )
        val csv = "date,symbol,type,quantity,price,currency\n2026-01-11,ABC,BUY,5,10,USD\n"
        val plan = plan(table(csv), ledger)
        val row = plan.rows.single()
        assertNotNull(row.reconcile)
        assertEquals(recurring.id, row.reconcile!!.id)
        assertFalse(row.duplicate)
        assertEquals(setOf(row.line), plan.defaultReconcileLines)

        val selection = plan.selection(setOf(row.line))
        assertEquals(key.id, selection.transactions.single().occurrenceId)
        assertTrue(ledger.duplicateImportRows(selection.transactions, selection.reconcileEstimateIds).isEmpty())
        val updated = ledger.withImport(selection.transactions, selection.reconcileEstimateIds, now = 99)
        assertEquals(1, updated.transactions.count { it.type == TransactionType.CORRECTION })
        val replacement = selection.transactions.single()
        assertEquals(replacement.id, updated.occurrences.single().transactionId)
        assertEquals(TransactionStatus.CONFIRMED, updated.occurrences.single().status)
        assertEquals(0, BigDecimal("5").compareTo(ledgerPositions(updated.transactions).getValue("ABC").quantity))

        // The imported replacement is not offered for reconciliation a second time.
        val again = plan(table(csv), updated).rows.single()
        assertNull(again.reconcile)
        assertTrue(again.duplicate)
    }

    @Test
    fun reconcileNeedsSimilarAmountAndSymbol() {
        val estimate = buy("e1", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.ESTIMATED,
            status = TransactionStatus.ESTIMATED,
        )
        val differentSymbol = plan(table("date,symbol,type,quantity,price,currency\n2026-01-11,XYZ,BUY,5,10,USD\n"), Ledger(listOf(estimate)))
        assertNull(differentSymbol.rows.single().reconcile)

        val differentAmount = plan(table("date,symbol,type,quantity,price,currency\n2026-01-11,ABC,BUY,5,20,USD\n"), Ledger(listOf(estimate)))
        assertNull(differentAmount.rows.single().reconcile)

        val dividend = plan(table("date,symbol,type,quantity,price,currency\n2026-01-11,ABC,DIVIDEND,5,10,USD\n"), Ledger(listOf(estimate)))
        assertNull(dividend.rows.single().reconcile)

        val otherCurrency = plan(table("date,symbol,type,quantity,price,currency\n2026-01-11,ABC,BUY,5,10,EUR\n"), Ledger(listOf(estimate)))
        assertNull(otherCurrency.rows.single().reconcile)
    }

    @Test
    fun twoRowsMatchingOneEstimateImportOnce() {
        val estimate = buy("e1", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.ESTIMATED,
            status = TransactionStatus.ESTIMATED,
        )
        val ledger = Ledger(listOf(estimate))
        val csv = "date,symbol,type,quantity,price,currency\n" +
            "2026-01-11,ABC,BUY,5,10,USD\n" +
            "2026-01-12,ABC,BUY,5,10.5,USD\n"
        val plan = plan(table(csv), ledger)
        assertEquals(2, plan.rows.size)
        assertNotNull(plan.rows[0].reconcile)
        assertEquals("e1", plan.rows[0].reconcile!!.id)
        assertFalse(plan.rows[0].duplicate)
        // The first row consumes the estimate; the second fill is distinct from that actual execution.
        assertNull(plan.rows[1].reconcile)
        assertFalse(plan.rows[1].duplicate)
        assertEquals(2, plan.importable.size)

        val selection = plan.selection(setOf(plan.rows[0].line, plan.rows[1].line))
        assertEquals(2, selection.transactions.size)
        assertEquals(setOf("e1"), selection.reconcileEstimateIds)
        assertEquals(0, ledger.duplicateImportRows(selection.transactions, selection.reconcileEstimateIds).size)
        val updated = ledger.withImport(selection.transactions, selection.reconcileEstimateIds, now = 99)
        assertEquals(0, BigDecimal("10").compareTo(ledgerPositions(updated.transactions).getValue("ABC").quantity))
        assertEquals(1, updated.transactions.count { it.type == TransactionType.CORRECTION })
    }

    @Test
    fun distinctFillIdsWithinOneEstimateWindowAreAllImported() {
        val estimate = buy("e1", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.ESTIMATED,
            status = TransactionStatus.ESTIMATED,
        )
        val ledger = Ledger(listOf(estimate))
        val table = table(
            "date,symbol,type,quantity,price,currency,executionId\n" +
                "2026-01-11,ABC,BUY,5,10,USD,E-1\n" +
                "2026-01-11,ABC,BUY,5,10,USD,E-2\n",
        )
        val profile = CsvProfile(brokerRefColumn = 6)
        val plan = planImport(ledger, table, CsvMappingRules.suggest(table.headers), DecimalStyle.DOT, profile = profile)
        assertEquals(2, plan.importable.size)
        assertEquals("e1", plan.rows[0].reconcile!!.id)
        assertNull(plan.rows[1].reconcile)
        assertFalse(plan.rows[1].duplicate)
        assertEquals(listOf("E-1", "E-2"), plan.rows.map { it.draft!!.brokerRef })
    }

    @Test
    fun previouslyReconciledEstimateDoesNotBlockAnotherExecution() {
        val estimate = buy("e", "ABC", "2026-01-10", "5", "10").copy(
            source = TransactionSource.ESTIMATED, status = TransactionStatus.ESTIMATED,
        )
        val first = estimate.copy(
            id = "one", brokerRef = "E-1", source = TransactionSource.IMPORTED,
            status = TransactionStatus.CONFIRMED,
        )
        val ledger = Ledger(listOf(estimate)).withImport(listOf(first), setOf("e"), now = 99)
        val second = first.copy(id = "two", brokerRef = "E-2")
        assertTrue(ledger.duplicateImportRows(listOf(second)).isEmpty())
        assertEquals(listOf(first), ledger.duplicateImportRows(listOf(first)))
    }

    @Test
    fun appExportAlwaysUsesDotForThreeDecimalPlaces() {
        val trade = buy("t1", "ABC", "2026-01-10", "1.234", "10")
        val table = table(CsvExport.encode(listOf(trade)))
        val result = planImport(Ledger(), table, CsvMappingRules.suggest(table.headers), DecimalStyle.COMMA)
        assertEquals(DecimalStyle.DOT, result.decimalStyle)
        assertEquals(BigDecimal("1.234"), result.importable.single().draft!!.quantity)
    }

    @Test
    fun sterlingAndPenceHaveDifferentCosts() {
        for ((code, cost) in listOf("GBP" to "100", "gbp" to "100", "GBp" to "1", "GBX" to "1")) {
            val csv = "date,symbol,type,quantity,price,currency\n2026-01-10,ABC,BUY,1,100,$code\n"
            val trades = plan(table(csv), Ledger()).selection(emptySet()).transactions
            assertEquals(code, 0, BigDecimal(cost).compareTo(ledgerPositions(trades).getValue("ABC").averageCost))
        }
    }

    @Test
    fun brokerNotesAndExecutionIdsRetainLiteralApostrophes() {
        val table = table(
            "date,symbol,type,quantity,price,currency,note,executionId\n" +
                "2026-01-10,ABC,BUY,1,10,USD,''literal,'-123\n",
        )
        val result = planImport(
            Ledger(), table, CsvMappingRules.suggest(table.headers), DecimalStyle.DOT,
            profile = CsvProfile(brokerRefColumn = 7),
        )
        val draft = result.importable.single().draft!!
        assertEquals("''literal", draft.note)
        assertEquals("'-123", draft.brokerRef)
    }

    @Test
    fun exportPrefixesFormulaTextFieldsButNeverNumbers() {
        val row = CsvExport.encodeRow(
            listOf("=a", "+b", "-c", "@d", "\te", "\rf", "safe", "-1.5"),
            ',',
            setOf(7),
        )
        assertEquals("'=a,'+b,'-c,'@d,'\te,\"'\rf\",safe,-1.5", row)
        val transaction = buy("t1", "=CMD()", "2026-01-10", "1", "10").copy(note = "+SUM(A1)")
        val csv = CsvExport.encode(listOf(transaction))
        assertTrue(csv.contains("'=CMD()"))
        assertTrue(csv.contains("'+SUM(A1)"))
    }

    @Test
    fun formulaEscapingRoundTripsLiteralTextAndLeadingApostrophes() {
        val texts = listOf("-adjustment", "=CMD()", "+SUM(A1)", "@note", "'leading", "''two", "-1.5")
        for (text in texts) {
            val transaction = buy("t1", "ABC", "2026-01-10", "1", "10").copy(note = text)
            val table = CsvTables.parse(CsvExport.encode(listOf(transaction)))
            val plan = planImport(
                Ledger(), table, CsvMappingRules.suggest(table.headers), DecimalStyle.DOT,
            )
            assertEquals(text, plan.rows.single().draft!!.note)
        }
        assertEquals("''leading", CsvExport.escapeText("'leading"))
        assertEquals("'leading", CsvExport.unescapeText("''leading"))
        assertEquals("-adjustment", CsvExport.unescapeText(CsvExport.escapeText("-adjustment")))
    }

    @Test
    fun fxCurrencyRoundTripsAndOldExportsDefaultToBlank() {
        val original = buy("t1", "ABC", "2026-01-10", "1", "10").copy(
            fxRate = BigDecimal("1.5"), fxCurrency = "CAD",
        )
        val exported = CsvExport.encode(listOf(original))
        val table = CsvTables.parse(exported)
        val mapping = CsvMappingRules.suggest(table.headers)
        assertEquals(11, mapping.column(CsvField.FX_CURRENCY))
        val plan = planImport(Ledger(), table, mapping, DecimalStyle.DOT)
        assertEquals("CAD", plan.rows.single().draft!!.fxCurrency)
        assertEquals("1.5", plan.rows.single().draft!!.fxRate?.toPlainString())

        val old = CsvTables.parse("date,symbol,type,quantity,price,currency,fx\n2026-01-10,ABC,BUY,1,10,USD,1.5\n")
        val oldPlan = planImport(Ledger(), old, CsvMappingRules.suggest(old.headers), DecimalStyle.DOT)
        assertEquals("1.5", oldPlan.rows.single().draft!!.fxRate?.toPlainString())
        assertEquals("", oldPlan.rows.single().draft!!.fxCurrency)
    }

    @Test
    fun exportFilterResolvesTheCompleteLedgerBeforeFiltering() {
        val original = buy("orig", "ABC", "2026-01-10", "5", "10")
        val replacement = buy("edit", "ABC", "2026-01-11", "6", "11")
        val correction = Transaction(
            "corr", "ABC", TransactionType.CORRECTION, at("2026-03-01", 9, 30),
            currency = "USD", reversedId = "orig",
        )
        val csv = CsvExport.encode(
            listOf(original, replacement, correction),
            include = { it.type == TransactionType.BUY && it.tradeTime < at("2026-02-01", 0, 0) },
        )
        val rows = CsvTables.parse(csv).rows
        assertEquals(1, rows.size)
        assertTrue(rows.single().contains("edit"))
        assertFalse(rows.single().contains("orig"))
    }

    @Test
    fun oversizedCsvAndNumbersFailCleanly() {
        assertNull(CsvNumbers.parse("1" + "0".repeat(300), DecimalStyle.DOT))
        assertNull(CsvNumbers.parse("1E+400", DecimalStyle.DOT))
        val huge = "1" + "0".repeat(300)
        val badRows = plan(
            table("date,symbol,type,quantity,price,currency\n2026-01-10,ABC,BUY,10,$huge,USD\n"),
            Ledger(),
        ).rows
        assertTrue(CsvIssue.BAD_PRICE in badRows.single().issues)

        val overlongField = "symbol,note\nAAPL," + "x".repeat(1_000_001) + "\n"
        val cut = CsvTables.parse(overlongField)
        assertTrue(cut.headers.isEmpty())
        assertTrue(cut.rows.isEmpty())

        val tooManyRows = "date,symbol\n" + "2026-01-10,ABC\n".repeat(50_000)
        val capped = CsvTables.parse(tooManyRows)
        assertTrue(capped.headers.isEmpty())
        assertTrue(capped.rows.isEmpty())
    }

    @Test
    fun exportIncludesResolvedRowsOnlySoReimportDoesNotDoubleCount() {
        val original = buy("orig", "ABC", "2026-01-10", "5", "10")
        val replacement = buy("edit", "ABC", "2026-01-11", "6", "11")
        val correction = Transaction(
            "corr", "ABC", TransactionType.CORRECTION, at("2026-01-12", 9, 30),
            currency = "USD", reversedId = "orig",
        )
        val csv = CsvExport.encode(listOf(original, replacement, correction))
        val table = CsvTables.parse(csv)
        assertEquals(1, table.rows.size)
        val imported = planImport(
            Ledger(), table, CsvMappingRules.suggest(table.headers),
            CsvTables.detectDecimalStyle(table.rows.flatMap { row -> listOf(row[6], row[7]) }),
        )
        assertEquals(1, imported.importable.size)
        val draft = imported.importable.single().draft!!
        assertEquals("ABC", draft.symbol)
        assertEquals(0, BigDecimal("6").compareTo(draft.quantity))
        assertEquals(0, BigDecimal("11").compareTo(draft.unitPrice))
    }

    @Test
    fun csvMappingSurvivesTheSettingsCodec() {
        val settings = Settings(csvMapping = mapOf("DATE" to "Trade date", "SYMBOL" to "Ticker"))
        val decoded = Codec.decodeUser(Codec.encodeUser(UserData(settings = settings)))
        assertEquals(settings.csvMapping, decoded.settings.csvMapping)
        assertEquals(emptyMap<String, String>(), Codec.decodeUser("""{"settings":{}}""").settings.csvMapping)
    }

    private fun plan(table: CsvTable, ledger: Ledger): CsvImportPlan =
        planImport(ledger, table, CsvMappingRules.suggest(table.headers), DecimalStyle.DOT)

    private fun table(csv: String): CsvTable = CsvTables.parse(csv)

    private fun buy(id: String, symbol: String, day: String, quantity: String, price: String) =
        Transaction(
            id, symbol, TransactionType.BUY, at(day, 9, 30),
            quantity.toBigDecimal(), price.toBigDecimal(), "USD", BigDecimal.ZERO,
        )

    private fun at(day: String, hour: Int, minute: Int): Long =
        LocalDate.parse(day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
