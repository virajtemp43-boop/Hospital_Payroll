package com.hospitalpayroll.paystrip.data.importexport

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.hospitalpayroll.paystrip.domain.model.ImportPreviewRow
import com.hospitalpayroll.paystrip.domain.model.PayrollRunCalculationSummary
import com.hospitalpayroll.paystrip.domain.model.PayslipRecord
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Generates printable PDF payslips and sanitized CSV reports/error logs.
 * Saves into app cache/exports/ and exposes via FileProvider.
 */
object PayslipPdfGenerator {

    fun generatePayslipPdf(
        context: Context,
        payslip: PayslipRecord,
        includePaise: Boolean
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "Payslip_${payslip.employeeId}_${payslip.periodId}.pdf")

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val tealPaint = Paint().apply { color = Color.parseColor("#0A5C5A") }
        val inkPaint = Paint().apply {
            color = Color.parseColor("#14213D")
            textSize = 13f
        }
        val boldPaint = Paint().apply {
            color = Color.parseColor("#14213D")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#535E77")
            textSize = 11f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#DAE2E4")
            strokeWidth = 1.5f
        }

        // Top Hospital Header
        canvas.drawRect(0f, 0f, 595f, 84f, tealPaint)
        val headerTitle = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSub = Paint().apply {
            color = Color.parseColor("#D8EFEA")
            textSize = 12f
        }
        canvas.drawText("City Care Hospital (Sample)", 40f, 38f, headerTitle)
        canvas.drawText("Payslip for ${payslip.periodLabel} • The Pay Strip", 40f, 60f, headerSub)

        var y = 120f
        canvas.drawText("${payslip.employeeName} (${payslip.employeeId})", 40f, y, boldPaint)
        y += 18f
        canvas.drawText("${payslip.designation}, ${payslip.department.displayName} • Bank ${payslip.maskedBankAccount}", 40f, y, mutedPaint)
        y += 28f

        // Net Payable Highlight Box
        val boxBg = Paint().apply { color = Color.parseColor("#EAF5F3") }
        canvas.drawRect(40f, y, 555f, y + 72f, boxBg)
        canvas.drawText("NET PAYABLE", 56f, y + 24f, mutedPaint)
        val netPaint = Paint().apply {
            color = Color.parseColor("#0A5C5A")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(MoneyFormatter.formatInr(payslip.netPayable, includePaise), 56f, y + 54f, netPaint)
        canvas.drawText("Status: ${payslip.paymentStatus.displayName}", 390f, y + 32f, boldPaint)
        if (!payslip.paymentReference.isNullOrBlank()) {
            canvas.drawText("Ref: ${payslip.paymentReference}", 390f, y + 52f, mutedPaint)
        }
        y += 98f

        // Earnings
        canvas.drawText("EARNINGS", 40f, y, boldPaint)
        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 22f
        y = drawRow(canvas, "Basic salary", MoneyFormatter.formatInr(payslip.basicSalary, includePaise), y, inkPaint, boldPaint)
        y = drawRow(canvas, "Allowances", MoneyFormatter.formatInr(payslip.allowances, includePaise), y, inkPaint, boldPaint)
        if (payslip.overtimeEarnings > java.math.BigDecimal.ZERO) {
            y = drawRow(canvas, "Overtime this month", MoneyFormatter.formatInr(payslip.overtimeEarnings, includePaise), y, inkPaint, boldPaint)
        }
        if (payslip.arrearsEarnings > java.math.BigDecimal.ZERO) {
            y = drawRow(canvas, "Arrears / adjustments", MoneyFormatter.formatInr(payslip.arrearsEarnings, includePaise), y, inkPaint, boldPaint)
        }
        canvas.drawLine(40f, y - 6f, 555f, y - 6f, linePaint)
        y = drawRow(canvas, "Gross earnings", MoneyFormatter.formatInr(payslip.grossEarnings, includePaise), y + 8f, boldPaint, boldPaint)
        y += 18f

        // Deductions
        canvas.drawText("DEDUCTIONS", 40f, y, boldPaint)
        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 22f
        y = drawRow(canvas, "Provident fund (sample)", MoneyFormatter.formatInr(payslip.pfDeduction, includePaise), y, inkPaint, boldPaint)
        y = drawRow(canvas, "Professional tax (sample)", MoneyFormatter.formatInr(payslip.ptDeduction, includePaise), y, inkPaint, boldPaint)
        if (payslip.unpaidLeaveDeduction > java.math.BigDecimal.ZERO) {
            y = drawRow(
                canvas,
                "Unpaid leave (${payslip.unpaidLeaveDays} day)",
                MoneyFormatter.formatInr(payslip.unpaidLeaveDeduction, includePaise),
                y,
                inkPaint,
                boldPaint
            )
        }
        if (payslip.otherDeduction > java.math.BigDecimal.ZERO) {
            y = drawRow(canvas, "Other deduction", MoneyFormatter.formatInr(payslip.otherDeduction, includePaise), y, inkPaint, boldPaint)
        }
        canvas.drawLine(40f, y - 6f, 555f, y - 6f, linePaint)
        y = drawRow(canvas, "Total deductions", MoneyFormatter.formatInr(payslip.totalDeductions, includePaise), y + 8f, boldPaint, boldPaint)

        // Footer traceability
        canvas.drawText(
            "Policy ${payslip.policyVersion} • Audit ref ${payslip.auditRef} • Sample hospital payroll record",
            40f,
            795f,
            mutedPaint
        )

        document.finishPage(page)
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        file
    }

    fun exportPayrollCsv(
        context: Context,
        summary: PayrollRunCalculationSummary,
        includePaise: Boolean
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "Payroll_Summary_${summary.period.periodId}.csv")
        val sb = StringBuilder()
        sb.appendLine("Employee_ID,Name,Department,Status,Gross_INR,Deductions_INR,Net_INR")
        summary.employeeResults.forEach { res ->
            sb.appendLine(
                listOf(
                    csvSafe(res.employee.employeeId),
                    csvSafe(res.employee.fullName),
                    csvSafe(res.employee.department.displayName),
                    csvSafe(res.readiness.displayName),
                    MoneyFormatter.applyRounding(res.grossEarnings, com.hospitalpayroll.paystrip.domain.model.RoundingModeSetting.EXACT_PAISE).toPlainString(),
                    MoneyFormatter.applyRounding(res.totalDeductions, com.hospitalpayroll.paystrip.domain.model.RoundingModeSetting.EXACT_PAISE).toPlainString(),
                    if (includePaise) res.netPayable.toPlainString() else res.netPayable.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
                ).joinToString(",")
            )
        }
        file.writeText(sb.toString(), StandardCharsets.UTF_8)
        file
    }

    fun exportImportErrorCsv(
        context: Context,
        batchId: String,
        rows: List<ImportPreviewRow>
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "Import_Errors_${batchId}.csv")
        val sb = StringBuilder()
        sb.appendLine("Row,Employee_ID,Verdict,Message")
        rows.forEach { r ->
            sb.appendLine("${r.rowNumber},${csvSafe(r.employeeId)},${csvSafe(r.verdict.displayName)},${csvSafe(r.message)}")
        }
        file.writeText(sb.toString(), StandardCharsets.UTF_8)
        file
    }

    fun exportCustomTable(
        context: Context,
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        format: String
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
        if (format.equals("PDF", ignoreCase = true)) {
            val file = File(dir, "${safeName}_${System.currentTimeMillis() % 10000}.pdf")
            val doc = PdfDocument()
            val titlePaint = Paint().apply { color = Color.rgb(10, 92, 90); textSize = 15f; isFakeBoldText = true }
            val hdrPaint = Paint().apply { color = Color.rgb(20, 33, 61); textSize = 9.5f; isFakeBoldText = true }
            val rowPaint = Paint().apply { color = Color.rgb(40, 50, 70); textSize = 9f }
            val colWidth = 515f / headers.size.coerceAtLeast(1)
            val rowsPerPage = 28
            val chunks = rows.ifEmpty { listOf(listOf("No rows")) }.chunked(rowsPerPage)
            chunks.forEachIndexed { pageIdx, chunk ->
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val c = page.canvas
                c.drawColor(Color.WHITE)
                c.drawText("City Care Hospital — $title", 40f, 44f, titlePaint)
                var y = 78f
                headers.forEachIndexed { ci, h ->
                    c.drawText(h.take(16), 40f + ci * colWidth, y, hdrPaint)
                }
                y += 18f
                chunk.forEach { r ->
                    r.forEachIndexed { ci, v ->
                        c.drawText(v.take(18), 40f + ci * colWidth, y, rowPaint)
                    }
                    y += 22f
                }
                doc.finishPage(page)
            }
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            file
        } else {
            val ext = if (format.equals("XLSX", ignoreCase = true)) "csv" else "csv"
            val file = File(dir, "${safeName}_${System.currentTimeMillis() % 10000}.$ext")
            val sb = StringBuilder()
            sb.appendLine(headers.joinToString(",") { csvSafe(it) })
            rows.forEach { r ->
                sb.appendLine(r.joinToString(",") { csvSafe(it) })
            }
            file.writeText(sb.toString(), StandardCharsets.UTF_8)
            file
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun drawRow(
        canvas: Canvas,
        label: String,
        value: String,
        y: Float,
        labelPaint: Paint,
        valPaint: Paint
    ): Float {
        canvas.drawText(label, 40f, y, labelPaint)
        val w = valPaint.measureText(value)
        canvas.drawText(value, 555f - w, y, valPaint)
        return y + 24f
    }

    private fun csvSafe(raw: String): String {
        val cleaned = if (raw.startsWith("=") || raw.startsWith("+") || raw.startsWith("-") || raw.startsWith("@")) {
            "'$raw"
        } else {
            raw
        }
        return "\"${cleaned.replace("\"", "\"\"")}\""
    }
}
