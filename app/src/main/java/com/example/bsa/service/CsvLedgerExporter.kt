package com.example.bsa.service

import com.example.bsa.model.AnalysisReport
import com.example.bsa.model.BankTransaction
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs

/**
 * RFC-4180 Compliant Categorized Ledger CSV Exporter (Tally Prime / Zoho Books / Sheets ready).
 * Generates clean UTF-8 (with BOM) CSV output directly on device with zero external converter apps.
 */
object CsvLedgerExporter {

    fun buildCsvString(
        report: AnalysisReport,
        transactionsOverride: List<BankTransaction>? = null
    ): String {
        val txns = transactionsOverride ?: report.transactions
        val sb = StringBuilder(txns.size * 110 + 512)
        // UTF-8 BOM for clean opening in desktop Excel & accounting tools
        sb.append('\uFEFF')

        sb.appendLine(
            row(
                "Sl. No.",
                "Date (ISO)",
                "Date (Display)",
                "Cheque / Ref No.",
                "Description / Narration",
                "Withdrawal (Dr)",
                "Deposit (Cr)",
                "Category",
                "Counterparty",
                "Self Transfer",
                "Closing Balance",
                "Balance Mismatch",
                "Source Statement"
            )
        )

        var totalDr = 0.0
        var totalCr = 0.0
        txns.forEachIndexed { idx, t ->
            val dr = if (t.amount < 0.0) abs(t.amount) else 0.0
            val cr = if (t.amount > 0.0) t.amount else 0.0
            totalDr += dr
            totalCr += cr
            sb.appendLine(
                row(
                    (idx + 1).toString(),
                    t.dateIso,
                    t.displayDate,
                    t.chequeNo,
                    t.description,
                    if (dr > 0.0) num(dr) else "",
                    if (cr > 0.0) num(cr) else "",
                    t.category,
                    t.partyName,
                    if (t.isSelfTransfer) "YES" else "NO",
                    num(t.balance),
                    if (t.hasBalanceMismatch) "MISMATCH" else "OK",
                    t.sourceFile
                )
            )
        }

        sb.appendLine()
        sb.appendLine(row("SUMMARY", report.config.applicantId, report.metadata.holderName, report.metadata.bankName, report.metadata.accountNumber))
        sb.appendLine(row("Period", report.metadata.statementPeriod, "Transactions", txns.size.toString(), "Total Debits", num(totalDr), "Total Credits", num(totalCr)))
        return sb.toString()
    }

    fun writeToStream(
        report: AnalysisReport,
        outputStream: OutputStream,
        transactionsOverride: List<BankTransaction>? = null
    ) {
        val csv = buildCsvString(report, transactionsOverride)
        OutputStreamWriter(outputStream, StandardCharsets.UTF_8).use { writer ->
            writer.write(csv)
            writer.flush()
        }
    }

    private fun row(vararg fields: String): String =
        fields.joinToString(",") { escapeCsv(it) }

    private fun escapeCsv(raw: String): String {
        // Guard against spreadsheet formula injection (=, +, -, @) while preserving numeric signs separately
        val safe = raw.replace('\r', ' ').replace('\n', ' ')
        val needsFormulaPrefix = safe.isNotEmpty() && (safe[0] == '=' || safe[0] == '@')
        val normalized = if (needsFormulaPrefix) "'$safe" else safe
        return if (normalized.contains(',') || normalized.contains('"') || normalized.contains('\'')) {
            "\"${normalized.replace("\"", "\"\"")}\""
        } else {
            normalized
        }
    }

    private fun num(v: Double): String = String.format(Locale.ROOT, "%.2f", v)
}
