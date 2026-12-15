package com.example.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.LedgerTransaction
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.SubscriptionItem
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun escapeCsv(value: String?): String {
        val raw = value.orEmpty()
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        val escaped = raw.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    fun buildTransactionsCsv(
        society: Society,
        transactions: List<LedgerTransaction>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Society,Account Balance,Month,Unit,Member Name,Member Email,Title,Type,Amount,Status,Method,Reference,Timestamp")
        for (tx in transactions) {
            val ts = tx.paidAt?.toDate() ?: tx.createdAt?.toDate()
            val formattedDate = ts?.let { dateFormatter.format(it) } ?: ""
            sb.appendLine(
                listOf(
                    escapeCsv(society.name),
                    escapeCsv("${society.currencySymbol}${String.format(Locale.US, "%.2f", society.accountBalance)}"),
                    escapeCsv(tx.monthKey),
                    escapeCsv(tx.unitNumber),
                    escapeCsv(tx.customerName),
                    escapeCsv(tx.customerEmail),
                    escapeCsv(tx.title),
                    escapeCsv(tx.txType),
                    escapeCsv(String.format(Locale.US, "%.2f", tx.amount)),
                    escapeCsv(tx.status),
                    escapeCsv(tx.paymentMethod),
                    escapeCsv(tx.referenceNote ?: ""),
                    escapeCsv(formattedDate)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildCustomersCsv(
        society: Society,
        customers: List<SocietyCustomer>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Society,Unit,Member Name,Gmail,Phone,Plan Title,Monthly Amount,Billing Day,Cycle,Current Month,Status,Reminder Enabled")
        for (c in customers) {
            sb.appendLine(
                listOf(
                    escapeCsv(society.name),
                    escapeCsv(c.unitNumber),
                    escapeCsv(c.fullName),
                    escapeCsv(c.email),
                    escapeCsv(c.phone ?: ""),
                    escapeCsv(c.planTitle),
                    escapeCsv(String.format(Locale.US, "%.2f", c.monthlyAmount)),
                    escapeCsv(c.billingDay.toString()),
                    escapeCsv(c.cycleType),
                    escapeCsv(c.currentMonthKey),
                    escapeCsv(c.paymentStatus),
                    escapeCsv(c.reminderEnabled.toString())
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildSubscriptionsCsv(
        society: Society,
        subscriptions: List<SubscriptionItem>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Society,Title,Category,Direction,Amount,Billing Day,Frequency,Status,Remind Days Before,Auto Remind,Notes")
        for (s in subscriptions) {
            sb.appendLine(
                listOf(
                    escapeCsv(society.name),
                    escapeCsv(s.title),
                    escapeCsv(s.category),
                    escapeCsv(s.direction),
                    escapeCsv(String.format(Locale.US, "%.2f", s.amount)),
                    escapeCsv(s.billingDay.toString()),
                    escapeCsv(s.frequency),
                    escapeCsv(s.status),
                    escapeCsv(s.reminderDaysBefore.toString()),
                    escapeCsv(s.autoRemind.toString()),
                    escapeCsv(s.notes ?: "")
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun writeCsvToUri(context: Context, uri: Uri, csvContent: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(csvContent.toByteArray(Charsets.UTF_8))
            stream.flush()
        } ?: error("Unable to open selected document for writing")
    }

    fun createShareIntent(
        context: Context,
        fileName: String,
        csvContent: String
    ): Result<Intent> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, fileName)
        file.writeText(csvContent, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "SocietyPay CSV Export: $fileName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(shareIntent, "Share CSV Report")
    }

    fun todayStamp(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
