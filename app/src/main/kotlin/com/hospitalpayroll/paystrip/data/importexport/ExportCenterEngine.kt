package com.hospitalpayroll.paystrip.data.importexport

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.hospitalpayroll.paystrip.data.repository.ImportBatchSummary
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportColumnPreset(val displayName: String, val fields: List<String>) {
    ESSENTIAL(
        "Essential",
        listOf("Employee ID", "Employee Name", "Department", "Payable Days", "Gross Pay", "Total Deductions", "Net Pay", "Status")
    ),
    FULL(
        "Full payroll",
        listOf(
            "Employee ID", "Employee Name", "Department", "Designation", "Category",
            "Payable Days", "Paid Leave", "Unpaid Leave", "Overtime Hrs",
            "Basic Salary", "Allowances", "Overtime Pay", "Arrears", "Gross Pay",
            "PF", "PT", "Leave Deduction", "Other Deduction", "Total Deductions",
            "Net Pay", "Bank Account", "Status", "Exception Note"
        )
    ),
    FINANCE_BANK(
        "Finance & Bank",
        listOf("Employee ID", "Employee Name", "Department", "Bank Account", "Gross Pay", "Total Deductions", "Net Pay", "Status")
    ),
    ATTENDANCE_FOCUS(
        "Attendance focus",
        listOf("Employee ID", "Employee Name", "Department", "Payable Days", "Present Days", "Paid Leave", "Unpaid Leave", "Not Recorded", "Overtime Hrs", "Source", "Status")
    ),
    CUSTOM(
        "Custom selection",
        emptyList()
    )
}

data class ExportSpec(
    val dataset: ExportDatasetType = ExportDatasetType.PAYROLL_REGISTER,
    val format: ExportFormat = ExportFormat.CSV,
    val periodId: String = "2026-12",
    val periodLabel: String = "December 2026",
    val departmentFilter: String? = null, // null = All
    val readinessFilter: EmployeeReadiness? = null, // null = All
    val includeArchived: Boolean = false,
    val singleEmployeeId: String? = null,
    val includeAttendanceDetails: Boolean = true,
    val sortField: ExportSortField = ExportSortField.EMPLOYEE_ID,
    val sortAscending: Boolean = true,
    val columnPreset: ExportColumnPreset = ExportColumnPreset.ESSENTIAL,
    val customFields: List<String> = ExportColumnPreset.ESSENTIAL.fields,
    val maskSensitiveFields: Boolean = true
)

data class ExportRowItem(
    val cells: List<String>,
    val sortEmployeeId: String = "",
    val sortName: String = "",
    val sortDepartment: String = "",
    val sortGross: BigDecimal = BigDecimal.ZERO,
    val sortNet: BigDecimal = BigDecimal.ZERO
)

data class ExportPreviewPayload(
    val spec: ExportSpec,
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val previewRows: List<List<String>>,
    val totalRecordCount: Int,
    val totalGross: BigDecimal,
    val totalDeductions: BigDecimal,
    val totalNet: BigDecimal,
    val totalPayableDays: Int,
    val totalOvertimeHours: Int,
    val totalUnpaidLeaveDays: Int,
    val unmatchedAttendanceIds: List<String>,
    val filterSummary: String
)

object ExportCenterEngine {

    val allSelectablePayrollColumns: List<String> = ExportColumnPreset.FULL.fields +
        listOf("Present Days", "Absent Days", "Not Recorded", "Source", "Barcode ID", "PAN (Masked)")

    fun availableFieldsForDataset(dataset: ExportDatasetType): List<String> = when (dataset) {
        ExportDatasetType.EMPLOYEE_DIRECTORY -> listOf(
            "Employee ID", "Employee Name", "Department", "Dept Code", "Designation",
            "Category", "Email", "Phone", "Barcode ID", "Basic Salary", "Allowances",
            "Bank Account", "PAN (Masked)", "Lifecycle Status"
        )
        ExportDatasetType.PAYROLL_REGISTER,
        ExportDatasetType.PAYSLIP_BUNDLE -> allSelectablePayrollColumns
        ExportDatasetType.ATTENDANCE_SUMMARY -> listOf(
            "Employee ID", "Employee Name", "Department", "Period", "Payable Days",
            "Present Days", "Paid Leave", "Unpaid Leave", "Absent Days", "Not Recorded",
            "Overtime Hrs", "Source", "Validation Status"
        )
        ExportDatasetType.DAILY_ATTENDANCE_DETAIL -> listOf(
            "Work Date", "Employee ID", "Employee Name", "Department", "Day State",
            "Source", "Verified", "Updated By"
        )
        ExportDatasetType.DEPARTMENT_SUMMARY -> listOf(
            "Department", "Active Staff", "Ready", "Pending", "Blocked",
            "Total Basic", "Total Gross", "Total Deductions", "Total Net"
        )
        ExportDatasetType.BANK_ADVICE_SUMMARY -> listOf(
            "Employee ID", "Employee Name", "Department", "Bank Account", "Net Payable", "Payment Status", "Batch / Ref"
        )
        ExportDatasetType.EXCEPTIONS_REPORT -> listOf(
            "Employee ID", "Employee Name", "Department", "Readiness", "Issue / Exception", "Payable Days", "Overtime Hrs"
        )
        ExportDatasetType.IMPORT_BATCH_REPORT -> listOf(
            "Batch ID", "File Name", "Period", "Accepted", "Warnings", "Rejected", "Uploaded By", "Uploaded At"
        )
        ExportDatasetType.SALARY_REVISIONS -> listOf(
            "Revision ID", "Employee ID", "Employee Name", "Component", "Type", "Previous", "New Amount", "Effective Date", "Status"
        )
        ExportDatasetType.AUDIT_REPORT -> listOf(
            "Audit ID", "Category", "Actor", "Action", "Period", "Reference", "Timestamp", "Detail"
        )
    }

    fun buildPreview(
        spec: ExportSpec,
        employees: List<EmployeePayrollProfile>,
        summary: PayrollRunCalculationSummary,
        allPayslips: List<PayslipRecord>,
        attendanceDays: List<AttendanceDayRecord>,
        revisions: List<SalaryRevision>,
        auditEvents: List<AuditEventRecord>,
        importBatches: List<ImportBatchSummary>,
        includePaise: Boolean,
        canViewAudit: Boolean
    ): ExportPreviewPayload {
        if (spec.dataset == ExportDatasetType.AUDIT_REPORT && !canViewAudit) {
            return ExportPreviewPayload(
                spec = spec,
                title = spec.dataset.displayName,
                headers = listOf("Notice"),
                rows = listOf(listOf("Audit report requires Admin or Approver permission.")),
                previewRows = listOf(listOf("Audit report requires Admin or Approver permission.")),
                totalRecordCount = 0,
                totalGross = BigDecimal.ZERO,
                totalDeductions = BigDecimal.ZERO,
                totalNet = BigDecimal.ZERO,
                totalPayableDays = 0,
                totalOvertimeHours = 0,
                totalUnpaidLeaveDays = 0,
                unmatchedAttendanceIds = emptyList(),
                filterSummary = buildFilterSummary(spec)
            )
        }

        val empById = employees.associateBy { it.employeeId }
        val periodAttDays = attendanceDays.filter { it.periodId == spec.periodId }
        val attByEmp = periodAttDays.groupBy { it.employeeId }
        val unmatchedIds = attByEmp.keys.filter { it !in empById }.sorted()

        val matchesFilter: (EmployeePayrollProfile) -> Boolean = { emp ->
            (spec.includeArchived || !emp.isArchived) &&
                (spec.departmentFilter == null || emp.displayDepartmentName.equals(spec.departmentFilter, ignoreCase = true)) &&
                (spec.singleEmployeeId == null || emp.employeeId == spec.singleEmployeeId)
        }

        fun fmtMoney(amount: BigDecimal): String =
            MoneyFormatter.formatInr(amount, includePaise = includePaise)

        var totalGross = BigDecimal.ZERO
        var totalDeductions = BigDecimal.ZERO
        var totalNet = BigDecimal.ZERO
        var totalPayableDays = 0
        var totalOvertimeHours = 0
        var totalUnpaidLeaveDays = 0

        val headers: List<String>
        val items: List<ExportRowItem>

        when (spec.dataset) {
            ExportDatasetType.PAYROLL_REGISTER,
            ExportDatasetType.PAYSLIP_BUNDLE -> {
                val selectedCols = resolveColumns(spec, availableFieldsForDataset(spec.dataset))
                headers = selectedCols
                val filteredResults = summary.employeeResults.filter { res ->
                    matchesFilter(res.employee) &&
                        (spec.readinessFilter == null || res.readiness == spec.readinessFilter)
                }
                val slipByEmp = allPayslips.filter { it.periodId == spec.periodId }.associateBy { it.employeeId }
                items = filteredResults.map { res ->
                    val emp = res.employee
                    val inp = res.input
                    val daysList = attByEmp[emp.employeeId].orEmpty()
                    val presentCount = daysList.count { it.state == AttendanceDayState.PRESENT }
                    val absentCount = daysList.count { it.state == AttendanceDayState.ABSENT }
                    val notRecCount = daysList.count { it.state == AttendanceDayState.NOT_RECORDED }
                    val slip = slipByEmp[emp.employeeId]

                    val payable = inp?.payableDays ?: 0
                    totalGross = totalGross.add(res.grossEarnings)
                    totalDeductions = totalDeductions.add(res.totalDeductions)
                    totalNet = totalNet.add(res.netPayable)
                    totalPayableDays += payable
                    totalOvertimeHours += inp?.overtimeHours ?: 0
                    totalUnpaidLeaveDays += inp?.unpaidLeaveDays ?: 0

                    val valueMap = mapOf(
                        "Employee ID" to emp.employeeId,
                        "Employee Name" to emp.fullName,
                        "Department" to emp.displayDepartmentName,
                        "Designation" to emp.designation,
                        "Category" to emp.category.displayName,
                        "Payable Days" to payable.toString(),
                        "Paid Leave" to (inp?.paidLeaveDays ?: 0).toString(),
                        "Unpaid Leave" to (inp?.unpaidLeaveDays ?: 0).toString(),
                        "Overtime Hrs" to (inp?.overtimeHours ?: 0).toString(),
                        "Basic Salary" to fmtMoney(emp.basicSalary),
                        "Allowances" to fmtMoney(emp.allowances),
                        "Overtime Pay" to fmtMoney(res.overtimeEarnings),
                        "Arrears" to fmtMoney(res.arrearsEarnings),
                        "Gross Pay" to fmtMoney(res.grossEarnings),
                        "PF" to fmtMoney(res.pfDeduction),
                        "PT" to fmtMoney(res.ptDeduction),
                        "Leave Deduction" to fmtMoney(res.unpaidLeaveDeduction),
                        "Other Deduction" to fmtMoney(res.otherDeduction),
                        "Total Deductions" to fmtMoney(res.totalDeductions),
                        "Net Pay" to fmtMoney(res.netPayable),
                        "Bank Account" to if (spec.maskSensitiveFields) emp.maskedBankAccount else emp.maskedBankAccount,
                        "Status" to (slip?.paymentStatus?.displayName ?: res.readiness.displayName),
                        "Exception Note" to res.readinessReason,
                        "Present Days" to if (spec.includeAttendanceDetails) presentCount.toString() else "-",
                        "Absent Days" to if (spec.includeAttendanceDetails) absentCount.toString() else "-",
                        "Not Recorded" to if (spec.includeAttendanceDetails) notRecCount.toString() else "-",
                        "Source" to (inp?.sourceMethod?.displayName ?: "Missing"),
                        "Barcode ID" to emp.barcodeCode,
                        "PAN (Masked)" to emp.maskedPan
                    )
                    ExportRowItem(
                        cells = selectedCols.map { valueMap[it] ?: "" },
                        sortEmployeeId = emp.employeeId,
                        sortName = emp.fullName,
                        sortDepartment = emp.displayDepartmentName,
                        sortGross = res.grossEarnings,
                        sortNet = res.netPayable
                    )
                }
            }

            ExportDatasetType.EMPLOYEE_DIRECTORY -> {
                val cols = resolveColumns(spec, availableFieldsForDataset(spec.dataset))
                headers = cols
                val filtered = employees.filter(matchesFilter)
                items = filtered.map { emp ->
                    totalGross = totalGross.add(emp.recurringGross)
                    val valueMap = mapOf(
                        "Employee ID" to emp.employeeId,
                        "Employee Name" to emp.fullName,
                        "Department" to emp.displayDepartmentName,
                        "Dept Code" to emp.departmentCode,
                        "Designation" to emp.designation,
                        "Category" to emp.category.displayName,
                        "Email" to if (spec.maskSensitiveFields) maskEmail(emp.email) else emp.email,
                        "Phone" to if (spec.maskSensitiveFields) maskPhone(emp.phone) else emp.phone,
                        "Barcode ID" to emp.barcodeCode,
                        "Basic Salary" to fmtMoney(emp.basicSalary),
                        "Allowances" to fmtMoney(emp.allowances),
                        "Bank Account" to emp.maskedBankAccount,
                        "PAN (Masked)" to emp.maskedPan,
                        "Lifecycle Status" to if (emp.isArchived) "Archived" else "Active"
                    )
                    ExportRowItem(
                        cells = cols.map { valueMap[it] ?: "" },
                        sortEmployeeId = emp.employeeId,
                        sortName = emp.fullName,
                        sortDepartment = emp.displayDepartmentName,
                        sortGross = emp.recurringGross,
                        sortNet = emp.recurringGross
                    )
                }
            }

            ExportDatasetType.ATTENDANCE_SUMMARY -> {
                val cols = resolveColumns(spec, availableFieldsForDataset(spec.dataset))
                headers = cols
                val filtered = summary.employeeResults.filter { matchesFilter(it.employee) }
                items = filtered.map { res ->
                    val emp = res.employee
                    val inp = res.input
                    val days = attByEmp[emp.employeeId].orEmpty()
                    val present = days.count { it.state == AttendanceDayState.PRESENT }
                    val paidL = days.count { it.state == AttendanceDayState.PAID_LEAVE }.coerceAtLeast(inp?.paidLeaveDays ?: 0)
                    val unpaidL = days.count { it.state == AttendanceDayState.UNPAID_LEAVE }.coerceAtLeast(inp?.unpaidLeaveDays ?: 0)
                    val absent = days.count { it.state == AttendanceDayState.ABSENT }
                    val notRec = days.count { it.state == AttendanceDayState.NOT_RECORDED }
                    val payable = inp?.payableDays ?: 0
                    totalPayableDays += payable
                    totalOvertimeHours += inp?.overtimeHours ?: 0
                    totalUnpaidLeaveDays += unpaidL
                    val valueMap = mapOf(
                        "Employee ID" to emp.employeeId,
                        "Employee Name" to emp.fullName,
                        "Department" to emp.displayDepartmentName,
                        "Period" to spec.periodLabel,
                        "Payable Days" to payable.toString(),
                        "Present Days" to present.toString(),
                        "Paid Leave" to paidL.toString(),
                        "Unpaid Leave" to unpaidL.toString(),
                        "Absent Days" to absent.toString(),
                        "Not Recorded" to notRec.toString(),
                        "Overtime Hrs" to (inp?.overtimeHours ?: 0).toString(),
                        "Source" to (inp?.sourceMethod?.displayName ?: "Not recorded"),
                        "Validation Status" to res.readiness.displayName
                    )
                    ExportRowItem(
                        cells = cols.map { valueMap[it] ?: "" },
                        sortEmployeeId = emp.employeeId,
                        sortName = emp.fullName,
                        sortDepartment = emp.displayDepartmentName,
                        sortGross = res.grossEarnings,
                        sortNet = res.netPayable
                    )
                }
            }

            ExportDatasetType.DAILY_ATTENDANCE_DETAIL -> {
                val cols = availableFieldsForDataset(spec.dataset)
                headers = cols
                val filteredDays = periodAttDays.filter { day ->
                    val emp = empById[day.employeeId] ?: return@filter false
                    matchesFilter(emp)
                }.sortedWith(compareBy<AttendanceDayRecord> { it.workDate }.thenBy { it.employeeId })
                items = filteredDays.map { day ->
                    val emp = empById[day.employeeId]!!
                    ExportRowItem(
                        cells = listOf(
                            day.workDate.toString(),
                            emp.employeeId,
                            emp.fullName,
                            emp.displayDepartmentName,
                            day.state.displayName,
                            day.sourceMethod?.displayName ?: "Not recorded",
                            if (day.verified) "Verified" else "Pending",
                            day.updatedBy
                        ),
                        sortEmployeeId = emp.employeeId,
                        sortName = emp.fullName,
                        sortDepartment = emp.displayDepartmentName
                    )
                }
            }

            ExportDatasetType.DEPARTMENT_SUMMARY -> {
                headers = availableFieldsForDataset(spec.dataset)
                val byDept = summary.employeeResults
                    .filter { matchesFilter(it.employee) }
                    .groupBy { it.employee.displayDepartmentName }
                items = byDept.entries.map { (deptName, list) ->
                    val dBasic = list.fold(BigDecimal.ZERO) { a, b -> a.add(b.employee.basicSalary) }
                    val dGross = list.fold(BigDecimal.ZERO) { a, b -> a.add(b.grossEarnings) }
                    val dDed = list.fold(BigDecimal.ZERO) { a, b -> a.add(b.totalDeductions) }
                    val dNet = list.fold(BigDecimal.ZERO) { a, b -> a.add(b.netPayable) }
                    totalGross = totalGross.add(dGross)
                    totalDeductions = totalDeductions.add(dDed)
                    totalNet = totalNet.add(dNet)
                    ExportRowItem(
                        cells = listOf(
                            deptName,
                            list.size.toString(),
                            list.count { it.readiness == EmployeeReadiness.READY }.toString(),
                            list.count { it.readiness == EmployeeReadiness.PENDING }.toString(),
                            list.count { it.readiness == EmployeeReadiness.BLOCKED }.toString(),
                            fmtMoney(dBasic),
                            fmtMoney(dGross),
                            fmtMoney(dDed),
                            fmtMoney(dNet)
                        ),
                        sortDepartment = deptName,
                        sortGross = dGross,
                        sortNet = dNet
                    )
                }
            }

            ExportDatasetType.BANK_ADVICE_SUMMARY -> {
                headers = availableFieldsForDataset(spec.dataset)
                val filtered = summary.employeeResults.filter {
                    matchesFilter(it.employee) && it.readiness == EmployeeReadiness.READY
                }
                val slipsByEmp = allPayslips.filter { it.periodId == spec.periodId }.associateBy { it.employeeId }
                items = filtered.map { res ->
                    val emp = res.employee
                    val slip = slipsByEmp[emp.employeeId]
                    totalGross = totalGross.add(res.grossEarnings)
                    totalDeductions = totalDeductions.add(res.totalDeductions)
                    totalNet = totalNet.add(res.netPayable)
                    ExportRowItem(
                        cells = listOf(
                            emp.employeeId,
                            emp.fullName,
                            emp.displayDepartmentName,
                            emp.maskedBankAccount,
                            fmtMoney(res.netPayable),
                            slip?.paymentStatus?.displayName ?: "Ready for payout",
                            slip?.paymentReference ?: "Draft-${spec.periodId}"
                        ),
                        sortEmployeeId = emp.employeeId,
                        sortName = emp.fullName,
                        sortDepartment = emp.displayDepartmentName,
                        sortGross = res.grossEarnings,
                        sortNet = res.netPayable
                    )
                }
            }

            ExportDatasetType.EXCEPTIONS_REPORT -> {
                headers = availableFieldsForDataset(spec.dataset)
                val exceptions = summary.employeeResults.filter {
                    matchesFilter(it.employee) && it.readiness != EmployeeReadiness.READY
                }
                items = exceptions.map { res ->
                    val emp = res.employee
                    val payable = res.input?.payableDays ?: 0
                    totalPayableDays += payable
                    totalOvertimeHours += res.input?.overtimeHours ?: 0
                    ExportRowItem(
                        cells = listOf(
                            emp.employeeId,
                            emp.fullName,
                            emp.displayDepartmentName,
                            res.readiness.displayName,
                            res.readinessReason,
                            payable.toString(),
                            (res.input?.overtimeHours ?: 0).toString()
                        ),
                        sortEmployeeId = emp.employeeId,
                        sortName = emp.fullName,
                        sortDepartment = emp.displayDepartmentName
                    )
                }
            }

            ExportDatasetType.IMPORT_BATCH_REPORT -> {
                headers = availableFieldsForDataset(spec.dataset)
                items = importBatches.map { b ->
                    ExportRowItem(
                        cells = listOf(
                            b.batchId,
                            b.fileName,
                            b.periodId,
                            b.acceptedCount.toString(),
                            b.warningCount.toString(),
                            b.rejectedCount.toString(),
                            b.uploadedBy,
                            b.uploadedAtLabel
                        ),
                        sortEmployeeId = b.batchId,
                        sortName = b.fileName
                    )
                }
            }

            ExportDatasetType.SALARY_REVISIONS -> {
                headers = availableFieldsForDataset(spec.dataset)
                items = revisions.filter { rev ->
                    val emp = empById[rev.employeeId]
                    emp == null || matchesFilter(emp)
                }.map { rev ->
                    val emp = empById[rev.employeeId]
                    ExportRowItem(
                        cells = listOf(
                            rev.id,
                            rev.employeeId,
                            emp?.fullName ?: rev.employeeId,
                            rev.componentName,
                            rev.componentType.displayName,
                            fmtMoney(rev.previousAmount),
                            fmtMoney(rev.newAmount),
                            rev.effectiveFrom?.toString() ?: "Missing date",
                            if (rev.approved) "Approved" else "Pending date"
                        ),
                        sortEmployeeId = rev.employeeId,
                        sortName = emp?.fullName ?: rev.employeeId,
                        sortDepartment = emp?.displayDepartmentName ?: "",
                        sortNet = rev.newAmount
                    )
                }
            }

            ExportDatasetType.AUDIT_REPORT -> {
                headers = availableFieldsForDataset(spec.dataset)
                items = auditEvents.map { ev ->
                    ExportRowItem(
                        cells = listOf(
                            ev.id,
                            ev.category.displayName,
                            ev.actorName,
                            ev.actionTitle,
                            ev.periodLabel,
                            ev.referenceId,
                            ev.timestampLabel,
                            ev.detailNote
                        ),
                        sortEmployeeId = ev.id,
                        sortName = ev.actorName
                    )
                }
            }
        }

        val sortedItems = sortItems(items, spec.sortField, spec.sortAscending)
        val rows = sortedItems.map { it.cells }

        return ExportPreviewPayload(
            spec = spec,
            title = "${spec.dataset.displayName} — ${spec.periodLabel}",
            headers = headers,
            rows = rows,
            previewRows = rows.take(5),
            totalRecordCount = rows.size,
            totalGross = totalGross,
            totalDeductions = totalDeductions,
            totalNet = totalNet,
            totalPayableDays = totalPayableDays,
            totalOvertimeHours = totalOvertimeHours,
            totalUnpaidLeaveDays = totalUnpaidLeaveDays,
            unmatchedAttendanceIds = unmatchedIds,
            filterSummary = buildFilterSummary(spec)
        )
    }

    private fun resolveColumns(spec: ExportSpec, allowed: List<String>): List<String> {
        val candidate = when (spec.columnPreset) {
            ExportColumnPreset.CUSTOM -> spec.customFields.ifEmpty { ExportColumnPreset.ESSENTIAL.fields }
            else -> spec.columnPreset.fields
        }
        val filtered = candidate.filter { it in allowed }
        return filtered.ifEmpty { allowed.take(6) }
    }

    private fun sortItems(
        items: List<ExportRowItem>,
        sortField: ExportSortField,
        ascending: Boolean
    ): List<ExportRowItem> {
        val comparator = when (sortField) {
            ExportSortField.EMPLOYEE_ID -> compareBy<ExportRowItem> { it.sortEmployeeId }.thenBy { it.sortName }
            ExportSortField.NAME -> compareBy<ExportRowItem> { it.sortName }.thenBy { it.sortEmployeeId }
            ExportSortField.DEPARTMENT -> compareBy<ExportRowItem> { it.sortDepartment }.thenBy { it.sortName }
            ExportSortField.GROSS_PAY -> compareBy<ExportRowItem> { it.sortGross }.thenBy { it.sortName }
            ExportSortField.NET_PAY -> compareBy<ExportRowItem> { it.sortNet }.thenBy { it.sortName }
        }
        return if (ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
    }

    private fun buildFilterSummary(spec: ExportSpec): String {
        val parts = mutableListOf<String>()
        parts += spec.periodLabel
        parts += (spec.departmentFilter ?: "All departments")
        parts += (spec.readinessFilter?.displayName ?: "All statuses")
        if (spec.includeArchived) parts += "Incl. archived"
        if (spec.singleEmployeeId != null) parts += spec.singleEmployeeId
        parts += if (spec.maskSensitiveFields) "Masked IDs" else "Standard"
        return parts.joinToString(" • ")
    }

    /**
     * Prevents Excel/Sheets CSV formula injection on text cells beginning with =, +, -, @, tab, or CR.
     */
    fun sanitizeSpreadsheetCell(raw: String): String {
        if (raw.isEmpty()) return raw
        val first = raw.first()
        return if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            "'$raw"
        } else {
            raw
        }
    }

    fun generateCsvContent(payload: ExportPreviewPayload): String {
        val sb = StringBuilder()
        sb.append("# CityCare General Hospital — ${payload.title}\n")
        sb.append("# Filters: ${payload.filterSummary} | Records: ${payload.totalRecordCount}\n")
        sb.append(payload.headers.joinToString(",") { escapeCsv(sanitizeSpreadsheetCell(it)) }).append('\n')
        payload.rows.forEach { row ->
            sb.append(row.joinToString(",") { escapeCsv(sanitizeSpreadsheetCell(it)) }).append('\n')
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    /**
     * Writes a genuine OpenXML multi-sheet .xlsx workbook using java.util.zip.ZipOutputStream.
     * Sheet 1: Export rows; Sheet 2: Metadata, Totals & Filter Summary.
     */
    fun buildXlsxBytes(payload: ExportPreviewPayload, runState: PayrollRunState): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun put(name: String, xml: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )

            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )

            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Data" sheetId="1" r:id="rId1"/>
    <sheet name="Summary" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""
            )

            put(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0B6E69"/></patternFill></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
            )

            put("xl/worksheets/sheet1.xml", buildWorksheetXml(payload.headers, payload.rows, useHeaderStyle = true))

            val metaRows = listOf(
                listOf("Hospital", "CityCare General Hospital"),
                listOf("Report Title", payload.title),
                listOf("Dataset", payload.spec.dataset.displayName),
                listOf("Period", payload.spec.periodLabel),
                listOf("Run State", if (runState == PayrollRunState.FINALIZED_LOCKED) "FINAL (${runState.displayName})" else "DRAFT (${runState.displayName})"),
                listOf("Filter Summary", payload.filterSummary),
                listOf("Record Count", payload.totalRecordCount.toString()),
                listOf("Total Gross", MoneyFormatter.formatInr(payload.totalGross)),
                listOf("Total Deductions", MoneyFormatter.formatInr(payload.totalDeductions)),
                listOf("Total Net Payable", MoneyFormatter.formatInr(payload.totalNet)),
                listOf("Unmatched Attendance IDs", if (payload.unmatchedAttendanceIds.isEmpty()) "None" else payload.unmatchedAttendanceIds.joinToString(", "))
            )
            put("xl/worksheets/sheet2.xml", buildWorksheetXml(listOf("Metadata Field", "Value"), metaRows, useHeaderStyle = true))
        }
        return baos.toByteArray()
    }

    private fun buildWorksheetXml(
        headers: List<String>,
        rows: List<List<String>>,
        useHeaderStyle: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        var rowIdx = 1
        sb.append("<row r=\"$rowIdx\">")
        headers.forEachIndexed { colIdx, h ->
            val ref = "${colName(colIdx)}$rowIdx"
            val styleAttr = if (useHeaderStyle) " s=\"1\"" else ""
            sb.append("<c r=\"$ref\" t=\"inlineStr\"$styleAttr><is><t>${escapeXml(sanitizeSpreadsheetCell(h))}</t></is></c>")
        }
        sb.append("</row>")
        rows.forEach { row ->
            rowIdx++
            sb.append("<row r=\"$rowIdx\">")
            row.forEachIndexed { colIdx, cell ->
                val ref = "${colName(colIdx)}$rowIdx"
                val sanitized = sanitizeSpreadsheetCell(cell)
                sb.append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${escapeXml(sanitized)}</t></is></c>")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun colName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        do {
            sb.insert(0, ('A' + (n % 26)))
            n = n / 26 - 1
        } while (n >= 0)
        return sb.toString()
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        s.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n') append(ch)
            }
        }
    }

    fun exportFile(
        context: Context,
        payload: ExportPreviewPayload,
        runState: PayrollRunState,
        createdBy: String
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val slug = payload.spec.dataset.name.lowercase()
        val ext = if (payload.spec.format == ExportFormat.PRINT) "pdf" else payload.spec.format.extension
        val file = File(dir, "paystrip_${slug}_${payload.spec.periodId}_$stamp.$ext")

        when (payload.spec.format) {
            ExportFormat.CSV -> {
                file.writeText(generateCsvContent(payload), Charsets.UTF_8)
            }
            ExportFormat.XLSX -> {
                file.writeBytes(buildXlsxBytes(payload, runState))
            }
            ExportFormat.PDF, ExportFormat.PRINT -> {
                writeMultiPagePdf(file, payload, runState, createdBy)
            }
        }
        file
    }

    private fun writeMultiPagePdf(
        outFile: File,
        payload: ExportPreviewPayload,
        runState: PayrollRunState,
        createdBy: String
    ) {
        val doc = PdfDocument()
        // A4 landscape width=842, height=595 gives generous room for tables
        val pageWidth = 842
        val pageHeight = 595
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A5C5A")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 10f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#0B6E69")
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9f
        }
        val altRowPaint = Paint().apply {
            color = Color.parseColor("#F1F8F7")
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (runState == PayrollRunState.FINALIZED_LOCKED) Color.parseColor("#047857") else Color.parseColor("#B45309")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val maxCols = payload.headers.size.coerceAtMost(9)
        val visibleHeaders = payload.headers.take(maxCols)
        val colWidth = contentWidth / maxCols.coerceAtLeast(1)
        val rowsPerPage = 19
        val totalPages = ((payload.rows.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1

        for (pageIdx in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            canvas.drawText("CityCare General Hospital — The Pay Strip", margin, 42f, titlePaint)
            val statusStamp = if (runState == PayrollRunState.FINALIZED_LOCKED) "FINAL • LOCKED" else "DRAFT • PRE-FINAL"
            canvas.drawText(statusStamp, pageWidth - margin - 110f, 42f, badgePaint)
            canvas.drawText("${payload.title} | ${payload.filterSummary}", margin, 58f, subPaint)
            canvas.drawText(
                "Prepared by $createdBy | Records: ${payload.totalRecordCount} | Total Net: ${MoneyFormatter.formatInr(payload.totalNet)}",
                margin,
                72f,
                subPaint
            )

            var y = 90f
            canvas.drawRect(margin, y, margin + contentWidth, y + 22f, headerBgPaint)
            visibleHeaders.forEachIndexed { c, h ->
                canvas.drawText(h.take(16), margin + c * colWidth + 4f, y + 15f, headerTextPaint)
            }
            y += 22f

            val startRow = pageIdx * rowsPerPage
            val slice = payload.rows.drop(startRow).take(rowsPerPage)
            slice.forEachIndexed { idx, row ->
                if (idx % 2 == 1) {
                    canvas.drawRect(margin, y, margin + contentWidth, y + 20f, altRowPaint)
                }
                row.take(maxCols).forEachIndexed { c, cell ->
                    canvas.drawText(cell.take(18), margin + c * colWidth + 4f, y + 14f, cellPaint)
                }
                y += 20f
            }

            if (payload.rows.isEmpty()) {
                canvas.drawText("No rows match the selected filters.", margin + 8f, y + 18f, subPaint)
            }

            canvas.drawText(
                "Confidential Hospital Payroll Export • Page ${pageIdx + 1} of $totalPages",
                margin,
                pageHeight - 20f,
                subPaint
            )
            doc.finishPage(page)
        }

        FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        doc.close()
    }

    fun printExportPdf(
        context: Context,
        pdfFile: File,
        jobTitle: String
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("System print service unavailable on this device.")
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Missing print destination.")
                    return
                }
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                }.onSuccess {
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure {
                    callback?.onWriteFailed(it.message)
                }
            }
        }
        printManager.print(jobTitle, adapter, PrintAttributes.Builder().build())
    }

    private fun maskEmail(email: String): String {
        val parts = email.split("@")
        if (parts.size != 2 || parts[0].length < 2) return email
        return "${parts[0].take(2)}•••@${parts[1]}"
    }

    private fun maskPhone(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length >= 4) "•••••${digits.takeLast(4)}" else phone
    }
}
