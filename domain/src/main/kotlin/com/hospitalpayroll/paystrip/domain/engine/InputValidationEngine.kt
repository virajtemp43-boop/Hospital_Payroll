package com.hospitalpayroll.paystrip.domain.engine

import com.hospitalpayroll.paystrip.domain.model.EmployeePayrollProfile
import com.hospitalpayroll.paystrip.domain.model.ImportBatchPreview
import com.hospitalpayroll.paystrip.domain.model.ImportPreviewRow
import com.hospitalpayroll.paystrip.domain.model.ImportRowVerdict
import com.hospitalpayroll.paystrip.domain.model.PayPeriod
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.math.BigDecimal
import java.time.LocalDate

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val message: String) : ValidationResult
}

data class TabularRowInput(
    val rowNumber: Int,
    val employeeId: String,
    val payableDaysRaw: String,
    val overtimeHoursRaw: String,
    val unpaidLeaveDaysRaw: String
)

/**
 * Shared validation logic for all three payroll input methods,
 * employee creation, and salary revisions.
 */
object InputValidationEngine {

    private val empIdRegex = Regex("^HSP-(\\d{4})$")

    fun validateManualOrAttendanceInput(
        payableDaysRaw: String,
        paidLeaveDaysRaw: String,
        unpaidLeaveDaysRaw: String,
        overtimeHoursRaw: String,
        extraAllowanceRaw: String,
        extraDeductionRaw: String,
        period: PayPeriod
    ): ValidationResult {
        val days = payableDaysRaw.trim().toIntOrNull()
            ?: return ValidationResult.Invalid("Enter payable days (0 to ${period.totalDays}).")
        val paidLeave = if (paidLeaveDaysRaw.isBlank()) 0 else paidLeaveDaysRaw.trim().toIntOrNull()
            ?: return ValidationResult.Invalid("Paid leave days must be a whole number.")
        val unpaidLeave = if (unpaidLeaveDaysRaw.isBlank()) 0 else unpaidLeaveDaysRaw.trim().toIntOrNull()
            ?: return ValidationResult.Invalid("Unpaid leave days must be a whole number.")
        val ot = if (overtimeHoursRaw.isBlank()) 0 else overtimeHoursRaw.trim().toIntOrNull()
            ?: return ValidationResult.Invalid("Overtime hours must be a whole number.")

        if (days < 0 || paidLeave < 0 || unpaidLeave < 0 || ot < 0) {
            return ValidationResult.Invalid("Days and overtime hours cannot be negative.")
        }
        val accounted = days + paidLeave + unpaidLeave
        if (accounted > period.totalDays) {
            return ValidationResult.Invalid(
                "Payable, paid leave, and unpaid leave days together cannot exceed ${period.totalDays}."
            )
        }
        if (extraAllowanceRaw.isNotBlank()) {
            val allow = MoneyFormatter.ofString(extraAllowanceRaw)
                ?: return ValidationResult.Invalid("Enter a valid allowance amount in ₹.")
            if (allow < BigDecimal.ZERO) {
                return ValidationResult.Invalid("Allowance amount cannot be negative.")
            }
        }
        if (extraDeductionRaw.isNotBlank()) {
            val ded = MoneyFormatter.ofString(extraDeductionRaw)
                ?: return ValidationResult.Invalid("Enter a valid deduction amount in ₹.")
            if (ded < BigDecimal.ZERO) {
                return ValidationResult.Invalid("Deduction amount cannot be negative.")
            }
        }
        return ValidationResult.Valid
    }

    fun validateNewEmployee(
        fullName: String,
        employeeId: String,
        basicSalaryRaw: String,
        existingEmployeeIds: Set<String>
    ): ValidationResult {
        val normalizedId = employeeId.trim().uppercase()
        val salary = MoneyFormatter.ofString(basicSalaryRaw)
        if (fullName.trim().isEmpty() || !empIdRegex.matches(normalizedId) || salary == null || salary <= BigDecimal.ZERO) {
            return ValidationResult.Invalid(
                "Enter a name, an ID like HSP-1049, and a basic salary above zero."
            )
        }
        if (existingEmployeeIds.any { it.equals(normalizedId, ignoreCase = true) }) {
            return ValidationResult.Invalid("That employee ID is already used.")
        }
        return ValidationResult.Valid
    }

    fun validateSalaryRevision(
        newAmountRaw: String,
        effectiveFrom: LocalDate?
    ): ValidationResult {
        val amt = MoneyFormatter.ofString(newAmountRaw)
        if (amt == null || amt <= BigDecimal.ZERO) {
            return ValidationResult.Invalid("Enter an amount above zero.")
        }
        if (effectiveFrom == null) {
            return ValidationResult.Invalid("Effective-from date is required.")
        }
        return ValidationResult.Valid
    }

    fun validateImportBatch(
        batchId: String,
        fileName: String,
        contentHash: String,
        headers: List<String>,
        rawRows: List<TabularRowInput>,
        employeesById: Map<String, EmployeePayrollProfile>,
        period: PayPeriod,
        committedHashes: Set<String>,
        overtimeWarningThreshold: Int = 40
    ): ImportBatchPreview {
        val seenIds = mutableSetOf<String>()
        val results = rawRows.map { row ->
            val empId = row.employeeId.trim().uppercase()
            val days = row.payableDaysRaw.trim().toIntOrNull()
            val ot = row.overtimeHoursRaw.trim().ifEmpty { "0" }.toIntOrNull()
            val leave = row.unpaidLeaveDaysRaw.trim().ifEmpty { "0" }.toIntOrNull() ?: 0

            when {
                empId.isEmpty() || !employeesById.containsKey(empId) -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId.ifEmpty { "(blank)" },
                    payableDays = days,
                    overtimeHours = ot ?: 0,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.REJECTED,
                    message = "Unknown employee ID"
                )

                !seenIds.add(empId) -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId,
                    payableDays = days,
                    overtimeHours = ot ?: 0,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.REJECTED,
                    message = "Duplicate employee row in file"
                )

                days == null || ot == null || days < 0 || ot < 0 || leave < 0 || (days + leave) > period.totalDays -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId,
                    payableDays = days,
                    overtimeHours = ot ?: 0,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.REJECTED,
                    message = "Invalid payable days or negative numeric value"
                )

                ot > overtimeWarningThreshold -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId,
                    payableDays = days,
                    overtimeHours = ot,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.WARNING,
                    message = "Overtime above $overtimeWarningThreshold hours"
                )

                else -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId,
                    payableDays = days,
                    overtimeHours = ot,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.ACCEPTED,
                    message = "$days days, $ot OT hours"
                )
            }
        }

        return ImportBatchPreview(
            batchId = batchId,
            fileName = fileName,
            contentHash = contentHash,
            headers = headers,
            rows = results,
            acceptedCount = results.count { it.verdict == ImportRowVerdict.ACCEPTED },
            warningCount = results.count { it.verdict == ImportRowVerdict.WARNING },
            rejectedCount = results.count { it.verdict == ImportRowVerdict.REJECTED },
            duplicateBatchDetected = committedHashes.contains(contentHash)
        )
    }
}
