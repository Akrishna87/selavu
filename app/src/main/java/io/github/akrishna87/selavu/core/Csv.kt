package io.github.akrishna87.selavu.core

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Spreadsheet export and import. The columns are Date, Type, Category, Amount, Currency, Account,
 * To account, To currency, To amount, Note, which opens cleanly in Excel or Google Sheets and can be read back
 * in on another phone. Files with only the first five columns (from older versions) import too.
 */
object Csv {
    const val HEADER = "Date,Type,Category,Amount,Currency,Account,To account,To currency,To amount,Note"

    fun export(ledger: Ledger): String = write(entryRows(ledger))

    /** The entries as a table: the header, then one row per entry, oldest first. Amounts are numbers. */
    fun entryRows(ledger: Ledger): List<List<Any?>> = listOf(HEADER.split(",")) +
        ledger.transactions.sortedBy { it.date }.map { t ->
            val transfer = t.type == TxType.TRANSFER
            val to = ledger.account(t.toAccountId)
            listOf(
                t.date.toString(),
                when (t.type) {
                    TxType.INCOME -> "Income"
                    TxType.EXPENSE -> "Expense"
                    TxType.TRANSFER -> "Transfer"
                },
                if (transfer) "" else ledger.category(t.categoryId)?.name ?: "",
                amount(t.amount),
                ledger.currencyOf(t).trim(),
                ledger.account(t.accountId)?.name ?: "",
                to?.name ?: "",
                to?.currency?.trim() ?: "",
                if (transfer) amount(t.toAmount) else null,
                t.note,
            )
        }

    /** An amount in paise/cents as a plain decimal number: 25050 → 250.5. */
    fun amount(minor: Long): BigDecimal = BigDecimal(Money.plain(minor))

    /** A table as CSV text, with Windows line endings so Excel opens it cleanly. */
    fun write(rows: List<List<Any?>>): String = buildString {
        rows.forEach { row ->
            append(row.joinToString(",") { v ->
                when (v) {
                    null -> ""
                    is BigDecimal -> v.toPlainString()
                    else -> quote(v.toString())
                }
            })
            append("\r\n")
        }
    }

    data class Imported(val ledger: Ledger, val added: Int, val skipped: Int, val failed: Int)

    /**
     * Adds the rows of a CSV in the format [export] writes. Categories are matched by name and
     * accounts by name and currency, and either is created when missing; rows already in the
     * ledger (the same in every column) are skipped, so importing the same file twice adds
     * nothing. Each entry here accounts for one row: two bus fares alike on one day both count. Rows without an account go into the main currency's first one.
     */
    fun import(ledger: Ledger, text: String, id: () -> String = ::newId): Imported =
        importRows(ledger, parse(text.removePrefix("\uFEFF")), id)

    /** Adds the entries in [rows] (a table as [entryRows] makes, from a CSV or a spreadsheet). */
    fun importRows(ledger: Ledger, rows: List<List<String>>, id: () -> String = ::newId): Imported {
        if (rows.isEmpty()) return Imported(ledger, 0, 0, 0)
        val header = rows.first().map { it.trim().lowercase() }
        val hasHeader = "date" in header
        fun col(name: String, fallback: Int) = if (hasHeader) header.indexOf(name).takeIf { it >= 0 } ?: -1 else fallback
        val iDate = col("date", 0)
        val iType = col("type", 1)
        val iCat = col("category", 2)
        val iAmount = col("amount", 3)
        val iNote = col("note", 4)
        val iCurrency = col("currency", -1)
        val iAccount = col("account", -1)
        val iTo = col("to account", -1)
        val iToCurrency = col("to currency", -1)
        val iToAmount = col("to amount", -1)
        fun List<String>.at(i: Int) = if (i < 0) "" else getOrNull(i)?.trim().orEmpty()

        var categories = ledger.categories
        var accounts = ledger.accounts
        fun accountFor(name: String, currency: String): Account {
            val cur = currency.ifEmpty { null }
            accounts.firstOrNull { it.name.equals(name, ignoreCase = true) && (cur == null || it.currency.trim() == cur) }?.let { return it }
            if (name.isEmpty()) {
                val c = cur?.let { want -> accounts.firstOrNull { it.currency.trim() == want }?.currency } ?: ledger.settings.currency
                accounts.firstOrNull { it.currency == c }?.let { return it }
            }
            val symbol = cur?.let(Currencies::symbol) ?: ledger.settings.currency
            return Account(id(), name.ifEmpty { "Imported" }, AccountType.OTHER, symbol).also { accounts = accounts + it }
        }

        val here = ledger.transactions.groupingBy { key(it, ledger.category(it.categoryId)?.name ?: "", ledger.account(it.accountId), ledger.account(it.toAccountId)) }
            .eachCount().toMutableMap()
        val added = mutableListOf<Transaction>()
        var skipped = 0
        var failed = 0
        for (row in if (hasHeader) rows.drop(1) else rows) {
            if (row.all { it.isBlank() }) continue
            val date = date(row.at(iDate))
            val rawAmount = row.at(iAmount)
            val amount = Money.parse(rawAmount)
            if (date == null || amount == null) { failed++; continue }
            val typeText = row.at(iType).lowercase()
            val type = when {
                typeText.startsWith("tra") -> TxType.TRANSFER
                typeText.startsWith("inc") -> TxType.INCOME
                rawAmount.startsWith("+") -> TxType.INCOME
                else -> TxType.EXPENSE
            }
            val note = row.at(iNote)
            val account = accountFor(row.at(iAccount), row.at(iCurrency))
            val tx = if (type == TxType.TRANSFER) {
                val toName = row.at(iTo)
                if (toName.isEmpty()) { failed++; continue }
                val to = accountFor(toName, row.at(iToCurrency).ifEmpty { account.currency.trim() })
                if (to.id == account.id) { failed++; continue }
                val toAmount = Money.parse(row.at(iToAmount)) ?: amount
                Transaction(id(), type, amount, "", date, note, accountId = account.id, toAccountId = to.id, toAmount = toAmount)
            } else {
                val catName = row.at(iCat).ifEmpty { "Other" }
                val cat = categories.firstOrNull { it.type == type && it.name.equals(catName, ignoreCase = true) }
                    ?: Category(id(), catName, "🏷️", type, CategoryColors.all[categories.size % CategoryColors.all.size])
                        .also { categories = categories + it }
                Transaction(id(), type, amount, cat.id, date, note, accountId = account.id)
            }
            val catName = categories.firstOrNull { it.id == tx.categoryId }?.name ?: ""
            val key = key(tx, catName, account, accounts.firstOrNull { it.id == tx.toAccountId })
            val left = here[key] ?: 0
            if (left > 0) { here[key] = left - 1; skipped++; continue }
            added += tx
        }
        return Imported(
            ledger.copy(categories = categories, accounts = accounts, transactions = ledger.transactions + added),
            added.size, skipped, failed,
        )
    }

    /**
     * A date as written here (2026-10-17), or as a spreadsheet may hold it once edited: a day
     * number counted from 30 Dec 1899, as Excel and Google Sheets store dates.
     */
    fun date(text: String): LocalDate? = runCatching { LocalDate.parse(text) }.getOrNull()
        ?: text.toDoubleOrNull()?.toLong()?.takeIf { it in 20_000..80_000 }?.let { LocalDate.of(1899, 12, 30).plusDays(it) }

    private fun key(t: Transaction, categoryName: String, from: Account?, to: Account?): List<Any?> = listOf(
        t.date, t.type, categoryName.lowercase(), t.amount, t.note.trim(),
        from?.name?.lowercase(), from?.currency?.trim(), to?.name?.lowercase(), to?.currency?.trim(), if (to != null) t.toAmount else null,
    )

    private fun quote(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || s.startsWith(" ") || s.endsWith(" "))
            "\"" + s.replace("\"", "\"\"") + "\""
        else s

    /** RFC 4180: quoted fields may hold commas, doubled quotes and line breaks. */
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(c)
            } else when (c) {
                // Only a quote that starts a field opens a quoted one: 12" is just text.
                '"' -> if (field.isEmpty()) quoted = true else field.append(c)
                ',' -> { row.add(field.toString()); field.clear() }
                '\r' -> {}
                '\n' -> { row.add(field.toString()); field.clear(); rows.add(row); row = mutableListOf() }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return rows
    }
}
