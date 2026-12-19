package com.hospitalpayroll.paystrip.domain.engine

import com.hospitalpayroll.paystrip.domain.model.AttendanceDayState
import com.hospitalpayroll.paystrip.domain.model.DepartmentMaster
import com.hospitalpayroll.paystrip.domain.model.EmployeePayrollProfile
import com.hospitalpayroll.paystrip.domain.model.ImportBatchPreview
import com.hospitalpayroll.paystrip.domain.model.ImportPreviewRow
import com.hospitalpayroll.paystrip.domain.model.ImportRowVerdict
import com.hospitalpayroll.paystrip.domain.model.PayPeriod
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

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
 * Shared validation logic across manual inputs, attendance entries, imports,
 * employee lifecycle, dynamic departments, and admin notices.
 */
object InputValidationEngine {

    private val empIdRegex = Regex("^HSP-(\\d{4})$")
    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val panRegex = Regex("^[A-Z]{5}[0-9]{4}[A-Z]$")
    private val bankLast4Regex = Regex("^\\d{4}$")
    private val deptCodeRegex = Regex("^[A-Z]{2,5}$")

    fun normalizePhone(raw: String): String {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "+91 ${digits.substring(0, 5)} ${digits.substring(5)}"
            digits.length == 12 && digits.startsWith("91") -> "+91 ${digits.substring(2, 7)} ${digits.substring(7)}"
            else -> trimmed
        }
    }

    fun isValidEmail(raw: String): Boolean {
        val t = raw.trim()
        return t.isEmpty() || emailRegex.matches(t)
    }

    fun isValidPhone(raw: String): Boolean {
        val digits = raw.trim().filter { it.isDigit() }
        return raw.isBlank() || digits.length in 10..13
    }

    fun validateEmployeeIdentityFields(
        fullName: String,
        email: String,
        phone: String,
        bankLast4Raw: String? = null,
        panRaw: String? = null
    ): ValidationResult {
        val name = fullName.trim()
        if (name.length < 2) {
            return ValidationResult.Invalid("Full name must be at least 2 characters.")
        }
        if (!isValidEmail(email)) {
            return ValidationResult.Invalid("Enter a valid email address (for example name@citycare.hospital).")
        }
        if (!isValidPhone(phone)) {
            return ValidationResult.Invalid("Phone number must contain 10 to 13 digits.")
        }
        if (!bankLast4Raw.isNullOrBlank() && !bankLast4Regex.matches(bankLast4Raw.trim())) {
            return ValidationResult.Invalid("Bank last-4 must be exactly 4 digits.")
        }
        if (!panRaw.isNullOrBlank() && !panRegex.matches(panRaw.trim().uppercase())) {
            return ValidationResult.Invalid("PAN format must be 5 letters, 4 digits, 1 letter (e.g. ABCDE1234F).")
        }
        return ValidationResult.Valid
    }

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
        if (ot > 120) {
            return ValidationResult.Invalid("Overtime hours cannot exceed 120 hours in one period.")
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
        existingEmployeeIds: Set<String>,
        email: String = "",
        phone: String = "",
        bankLast4Raw: String = "",
        panRaw: String = ""
    ): ValidationResult {
        val normalizedId = employeeId.trim().uppercase()
        val salary = MoneyFormatter.ofString(basicSalaryRaw)
        if (fullName.trim().length < 2 || !empIdRegex.matches(normalizedId) || salary == null || salary <= BigDecimal.ZERO) {
            return ValidationResult.Invalid(
                "Enter a valid name, an ID like HSP-1049, and a basic salary above zero."
            )
        }
        if (existingEmployeeIds.any { it.equals(normalizedId, ignoreCase = true) }) {
            return ValidationResult.Invalid("That employee ID is already used.")
        }
        val identityCheck = validateEmployeeIdentityFields(fullName, email, phone, bankLast4Raw, panRaw)
        if (identityCheck is ValidationResult.Invalid) return identityCheck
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

    fun validateDepartment(
        name: String,
        code: String,
        existingDepartments: List<DepartmentMaster>,
        editingId: String? = null
    ): ValidationResult {
        val n = name.trim()
        val c = code.trim().uppercase()
        if (n.length < 2) {
            return ValidationResult.Invalid("Enter a department name of 2 or more letters.")
        }
        if (!deptCodeRegex.matches(c)) {
            return ValidationResult.Invalid("The code needs 2 to 5 capital letters, for example NUR.")
        }
        val others = existingDepartments.filter { it.id != editingId }
        if (others.any { it.code.equals(c, ignoreCase = true) }) {
            return ValidationResult.Invalid("That department code is already used.")
        }
        if (others.any { it.name.equals(n, ignoreCase = true) }) {
            return ValidationResult.Invalid("That department name is already used.")
        }
        return ValidationResult.Valid
    }

    fun validateNotice(
        title: String,
        body: String,
        publishDate: LocalDate,
        expiryDate: LocalDate?
    ): ValidationResult {
        if (title.trim().length < 4) {
            return ValidationResult.Invalid("Add a title of at least 4 characters.")
        }
        if (body.trim().length < 10) {
            return ValidationResult.Invalid("Write a message of at least 10 characters.")
        }
        if (expiryDate != null && expiryDate.isBefore(publishDate)) {
            return ValidationResult.Invalid("The expiry date must be on or after the publish date.")
        }
        return ValidationResult.Valid
    }

    fun validateCorrectionRequest(
        currentState: AttendanceDayState,
        requestedState: AttendanceDayState,
        reason: String
    ): ValidationResult {
        if (requestedState == AttendanceDayState.NOT_RECORDED) {
            return ValidationResult.Invalid("Select a valid target attendance state.")
        }
        if (requestedState == currentState) {
            return ValidationResult.Invalid("Requested state is already ${currentState.displayName}.")
        }
        if (reason.trim().length < 5) {
            return ValidationResult.Invalid("Enter a clear reason (at least 5 characters).")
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
            val emp = employeesById[empId]
            val days = row.payableDaysRaw.trim().toIntOrNull()
            val ot = row.overtimeHoursRaw.trim().ifEmpty { "0" }.toIntOrNull()
            val leave = row.unpaidLeaveDaysRaw.trim().ifEmpty { "0" }.toIntOrNull() ?: 0

            when {
                empId.isEmpty() || emp == null -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId.ifEmpty { "(blank)" },
                    payableDays = days,
                    overtimeHours = ot ?: 0,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.REJECTED,
                    message = "Unknown employee ID"
                )

                emp.isArchived -> ImportPreviewRow(
                    rowNumber = row.rowNumber,
                    employeeId = empId,
                    payableDays = days,
                    overtimeHours = ot ?: 0,
                    unpaidLeaveDays = leave,
                    verdict = ImportRowVerdict.REJECTED,
                    message = "Employee is archived"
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

    data class ValidatedPayrollSettings(
        val cutoffDay: Int,
        val pfFlatAmount: BigDecimal,
        val ptFlatAmount: BigDecimal,
        val overtimeHourlyRate: BigDecimal,
        val unpaidLeaveDailyRate: BigDecimal
    )

    sealed interface PayrollSettingsValidation {
        data class Valid(val values: ValidatedPayrollSettings) : PayrollSettingsValidation
        data class Invalid(val message: String) : PayrollSettingsValidation
    }

    /**
     * Validates editable payroll calculation settings so cutoff days fit every calendar month
     * and statutory/rate values are sane non-negative rupee amounts.
     */
    fun validatePayrollSettings(
        cutoffDayRaw: String,
        pfFlatRaw: String,
        ptFlatRaw: String,
        overtimeRateRaw: String,
        unpaidLeaveRateRaw: String
    ): PayrollSettingsValidation {
        val cutoff = cutoffDayRaw.trim().toIntOrNull()
        if (cutoff == null || cutoff !in 1..28) {
            return PayrollSettingsValidation.Invalid("Input cut-off day must be a whole number from 1 to 28.")
        }
        val pf = MoneyFormatter.ofString(pfFlatRaw)
            ?: return PayrollSettingsValidation.Invalid("Enter a valid PF flat amount in ₹.")
        if (pf < BigDecimal.ZERO || pf > MoneyFormatter.ofRupees(100_000)) {
            return PayrollSettingsValidation.Invalid("PF flat amount must be between ₹0 and ₹1,00,000.")
        }
        val pt = MoneyFormatter.ofString(ptFlatRaw)
            ?: return PayrollSettingsValidation.Invalid("Enter a valid PT flat amount in ₹.")
        if (pt < BigDecimal.ZERO || pt > MoneyFormatter.ofRupees(50_000)) {
            return PayrollSettingsValidation.Invalid("PT flat amount must be between ₹0 and ₹50,000.")
        }
        val otRate = MoneyFormatter.ofString(overtimeRateRaw)
            ?: return PayrollSettingsValidation.Invalid("Enter a valid overtime hourly rate in ₹.")
        if (otRate < BigDecimal.ZERO || otRate > MoneyFormatter.ofRupees(50_000)) {
            return PayrollSettingsValidation.Invalid("Overtime hourly rate must be between ₹0 and ₹50,000.")
        }
        val leaveRate = MoneyFormatter.ofString(unpaidLeaveRateRaw)
            ?: return PayrollSettingsValidation.Invalid("Enter a valid unpaid leave daily rate in ₹.")
        if (leaveRate < BigDecimal.ZERO || leaveRate > MoneyFormatter.ofRupees(100_000)) {
            return PayrollSettingsValidation.Invalid("Unpaid leave daily rate must be between ₹0 and ₹1,00,000.")
        }
        return PayrollSettingsValidation.Valid(
            ValidatedPayrollSettings(
                cutoffDay = cutoff,
                pfFlatAmount = pf,
                ptFlatAmount = pt,
                overtimeHourlyRate = otRate,
                unpaidLeaveDailyRate = leaveRate
            )
        )
    }

    /**
     * Picks the month immediately following the latest recorded payroll period.
     */
    fun suggestNextPeriodYearMonth(existingPeriods: List<PayPeriod>): YearMonth {
        val latest = existingPeriods
            .mapNotNull { runCatching { YearMonth.parse(it.periodId) }.getOrNull() ?: YearMonth.from(it.startDate) }
            .maxOrNull()
        return latest?.plusMonths(1) ?: YearMonth.of(2027, 1)
    }

    /**
     * Validates that the target year/month stays in supported bounds and does not duplicate an existing run period.
     */
    fun validateNewPayPeriod(
        year: Int,
        month: Int,
        existingPeriods: List<PayPeriod>
    ): ValidationResult {
        if (year !in 2024..2040 || month !in 1..12) {
            return ValidationResult.Invalid("Select a valid month and year between 2024 and 2040.")
        }
        val target = YearMonth.of(year, month)
        val periodId = "%04d-%02d".format(year, month)
        if (existingPeriods.any { it.periodId == periodId }) {
            val label = "${target.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} $year"
            return ValidationResult.Invalid("A $label run already exists. Open it from Payroll.")
        }
        return ValidationResult.Valid
    }

    /**
     * Builds a calendar-accurate PayPeriod with exact 28/29/30/31-day length and clamped cutoff day.
     */
    fun buildDynamicPayPeriod(year: Int, month: Int, cutoffDay: Int): PayPeriod {
        val ym = YearMonth.of(year, month)
        val periodId = "%04d-%02d".format(year, month)
        val monthLabel = ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return PayPeriod(
            periodId = periodId,
            label = "$monthLabel $year",
            startDate = ym.atDay(1),
            endDate = ym.atEndOfMonth(),
            cutoffDay = cutoffDay.coerceIn(1, ym.lengthOfMonth())
        )
    }
}
