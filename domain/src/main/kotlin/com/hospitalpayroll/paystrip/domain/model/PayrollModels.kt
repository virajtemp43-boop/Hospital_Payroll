package com.hospitalpayroll.paystrip.domain.model

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

enum class UserRole(val label: String, val summary: String) {
    EMPLOYEE("Employee", "Sees own payslips and queries only."),
    OPERATOR("Operator", "Edits records and inputs, prepares runs. Cannot approve."),
    APPROVER("Approver", "Reviews, approves or sends back."),
    ADMIN("Admin", "Manages users and settings.")
}

enum class Permission {
    VIEW_EMPLOYEE_PAYROLL,
    EDIT_EMPLOYEE_PAYROLL,
    EDIT_SALARY_STRUCTURES,
    ENTER_MANUAL_INPUTS,
    IMPORT_FILES,
    EDIT_ATTENDANCE_INPUTS,
    CALCULATE_PAYROLL,
    REVIEW_EXCEPTIONS,
    APPROVE_PAYROLL,
    FINALIZE_LOCK_PAYROLL,
    ISSUE_PAYSLIPS,
    VIEW_OWN_PAYSLIP,
    VIEW_REPORTS,
    EXPORT_RECORDS,
    VIEW_AUDIT_LOG,
    MANAGE_USERS_ROLES,
    MANAGE_PAYROLL_SETTINGS,
    MANAGE_ARREARS,
    ANSWER_PAY_QUESTIONS
}

enum class Department(
    val displayName: String,
    val bgHex: Long,
    val accentHex: Long
) {
    NURSING("Nursing", 0xFFCDEBE7, 0xFF0B7A75),
    LABORATORY("Laboratory", 0xFFE4DAF3, 0xFF6A4C93),
    PHARMACY("Pharmacy", 0xFFD7EDD3, 0xFF2E7D32),
    ADMINISTRATION("Administration", 0xFFFBE5C8, 0xFFB4600A);

    companion object {
        fun fromName(name: String): Department =
            entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) || it.name.equals(name, ignoreCase = true) }
                ?: NURSING
    }
}

enum class EmploymentCategory(val displayName: String) {
    PERMANENT("Permanent"),
    CONTRACT("Contract"),
    TEMPORARY("Temporary"),
    PART_TIME("Part-time"),
    DAILY_WAGE("Daily-wage");

    companion object {
        fun fromName(name: String): EmploymentCategory =
            entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) || it.name.equals(name, ignoreCase = true) }
                ?: PERMANENT
    }
}

enum class EmployeeReadiness(val displayName: String, val symbol: String) {
    READY("Ready", "✓"),
    PENDING("Pending", "!"),
    BLOCKED("Blocked", "✕")
}

enum class ComponentType(val displayName: String) {
    FIXED_EARNING("Fixed earning"),
    VARIABLE_EARNING("Variable earning"),
    ONE_TIME_EARNING("One-time earning"),
    STATUTORY_DEDUCTION("Deduction (statutory/policy)"),
    LEAVE_DEDUCTION("Leave deduction"),
    OTHER_DEDUCTION("Other deduction")
}

enum class CalculationBasis(val displayName: String) {
    FLAT_MONTHLY("Flat amount per month"),
    HOURLY_RATE("Hourly rate × quantity"),
    PER_DAY_RATE("Per-day rate × quantity"),
    PERCENT_OF_BASIC("Percentage of basic")
}

enum class InputSourceMethod(val code: String, val displayName: String) {
    MANUAL("MANUAL", "Manual entry"),
    IMPORT("IMPORT", "File import"),
    BUILT_IN_INPUT("BUILT_IN_INPUT", "Attendance")
}

enum class InputStatus(val displayName: String) {
    DRAFT("Draft"),
    SUBMITTED("Submitted"),
    APPROVED("Approved"),
    REJECTED("Rejected")
}

enum class PayrollRunState(val displayName: String) {
    DRAFT("Draft"),
    INPUT_VALIDATION("Validating inputs"),
    CALCULATED("Calculated"),
    REVIEW_REQUIRED("Awaiting approval"),
    RETURNED_FOR_CORRECTION("Returned for correction"),
    APPROVED("Approved"),
    FINALIZED_LOCKED("Locked")
}

enum class RoundingModeSetting(val displayName: String) {
    NEAREST_RUPEE("Nearest rupee"),
    EXACT_PAISE("Exact paise")
}

enum class SyncStatus(val label: String, val detail: String) {
    SYNCED("Sync complete", "All changes are saved."),
    QUEUED("Sync pending", "Drafts saved on this phone."),
    SYNCING("Syncing", "Draft changes are uploading."),
    OFFLINE("Offline", "Drafts stay on this phone. Approval needs a connection."),
    SYNC_FAILED("Sync failed", "Changes are still on this phone.")
}

enum class AuditCategory(val displayName: String) {
    PAYROLL("Payroll"),
    ACCESS("Access"),
    EXPORTS("Exports")
}

enum class PayslipPaymentStatus(val displayName: String) {
    NOT_DUE("Not due"),
    NOT_PAID("Not paid"),
    PAID("Paid")
}

enum class ImportRowVerdict(val displayName: String) {
    ACCEPTED("Ready"),
    WARNING("Warning"),
    REJECTED("Rejected")
}

data class AvatarVisual(
    val bgHex: Long,
    val accentHex: Long,
    val skinHex: Long,
    val hairHex: Long,
    val wearHex: Long,
    val hairPath: String,
    val capPath: String,
    val markPath: String,
    val toolPath: String
)

data class SalaryRevision(
    val id: String,
    val employeeId: String,
    val componentName: String,
    val componentType: ComponentType,
    val calculationBasis: CalculationBasis,
    val previousAmount: BigDecimal,
    val newAmount: BigDecimal,
    val effectiveFrom: LocalDate?,
    val reason: String,
    val approved: Boolean
)

data class EmployeePayrollProfile(
    val employeeId: String,
    val fullName: String,
    val firstName: String,
    val department: Department,
    val designation: String,
    val category: EmploymentCategory,
    val email: String,
    val phone: String = "+91 98250 10${employeeId.takeLast(2)}",
    val photoPath: String? = null,
    val barcodeCode: String = "CC-$employeeId",
    val maskedBankAccount: String,
    val hasBankAccount: Boolean,
    val bankChangedNotice: String?,
    val maskedPan: String,
    val basicSalary: BigDecimal,
    val allowances: BigDecimal,
    val effectiveFrom: LocalDate,
    val avatar: AvatarVisual,
    val hasMissingEffectiveDateRevision: Boolean = false,
    val proposedRevisionAmount: BigDecimal? = null,
    val archived: Boolean = false,
    val archiveReason: String? = null
) {
    val recurringGross: BigDecimal get() = basicSalary.add(allowances)
}

data class PayPeriod(
    val periodId: String,
    val label: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val cutoffDay: Int = 25
) {
    val totalDays: Int get() = endDate.dayOfMonth
}

data class PayrollInput(
    val id: String,
    val employeeId: String,
    val periodId: String,
    val payableDays: Int?,
    val paidLeaveDays: Int,
    val unpaidLeaveDays: Int,
    val overtimeHours: Int,
    val extraAllowance: BigDecimal,
    val extraDeduction: BigDecimal,
    val sourceMethod: InputSourceMethod,
    val sourceRef: String,
    val reasonNote: String,
    val createdBy: String,
    val createdAt: LocalDateTime,
    val status: InputStatus,
    val overtimeRequiresApproval: Boolean = false,
    val unpaidLeaveRequiresApproval: Boolean = false,
    val importHasWarning: Boolean = false
)

data class ComplianceRuleSet(
    val version: String,
    val effectiveFrom: LocalDate,
    val cycleLabel: String,
    val cutoffDay: Int,
    val pfFlatAmount: BigDecimal,
    val ptFlatAmount: BigDecimal,
    val overtimeHourlyRate: BigDecimal,
    val unpaidLeaveDailyRate: BigDecimal,
    val overtimeWarningThresholdHours: Int,
    val roundingMode: RoundingModeSetting,
    val preparerMayApprove: Boolean,
    val supportedImportTypes: String
)

data class CalculationLine(
    val label: String,
    val componentType: ComponentType,
    val amount: BigDecimal,
    val formulaDescription: String,
    val rate: BigDecimal,
    val quantity: BigDecimal,
    val policyVersion: String,
    val sourceReference: String
)

data class EmployeeCalculationResult(
    val employee: EmployeePayrollProfile,
    val input: PayrollInput?,
    val readiness: EmployeeReadiness,
    val readinessReason: String,
    val exceptionResolverRole: String?,
    val exceptionSource: String?,
    val recurringGross: BigDecimal,
    val overtimeEarnings: BigDecimal,
    val arrearsEarnings: BigDecimal,
    val grossEarnings: BigDecimal,
    val pfDeduction: BigDecimal,
    val ptDeduction: BigDecimal,
    val unpaidLeaveDeduction: BigDecimal,
    val otherDeduction: BigDecimal,
    val totalDeductions: BigDecimal,
    val netPayable: BigDecimal,
    val lines: List<CalculationLine>,
    val approvalFlags: List<String>
)

data class DepartmentTotal(
    val department: Department,
    val staffCount: Int,
    val netPayable: BigDecimal
)

data class PayrollRunCalculationSummary(
    val period: PayPeriod,
    val runId: String,
    val state: PayrollRunState,
    val preparedBy: String,
    val approvedBy: String?,
    val auditRef: String?,
    val totalStaffCount: Int,
    val includedCount: Int,
    val pendingCount: Int,
    val blockedCount: Int,
    val recurringPayTotal: BigDecimal,
    val overtimeTotal: BigDecimal,
    val arrearsTotal: BigDecimal,
    val grossEarningsTotal: BigDecimal,
    val pfTotal: BigDecimal,
    val ptTotal: BigDecimal,
    val unpaidLeaveTotal: BigDecimal,
    val otherDeductionTotal: BigDecimal,
    val totalDeductions: BigDecimal,
    val netPayableTotal: BigDecimal,
    val employeeResults: List<EmployeeCalculationResult>,
    val departmentTotals: List<DepartmentTotal>
)

data class PayrollRunRecord(
    val runId: String,
    val periodId: String,
    val state: PayrollRunState,
    val preparedById: String,
    val preparedByName: String,
    val approvedById: String?,
    val approvedByName: String?,
    val finalizedByName: String?,
    val finalizedAt: LocalDateTime?,
    val auditRef: String?,
    val returnReason: String?,
    val ruleVersion: String
)

data class PayslipRecord(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val designation: String,
    val department: Department,
    val maskedBankAccount: String,
    val periodId: String,
    val periodLabel: String,
    val basicSalary: BigDecimal,
    val allowances: BigDecimal,
    val overtimeEarnings: BigDecimal,
    val arrearsEarnings: BigDecimal,
    val grossEarnings: BigDecimal,
    val pfDeduction: BigDecimal,
    val ptDeduction: BigDecimal,
    val unpaidLeaveDeduction: BigDecimal,
    val unpaidLeaveDays: Int,
    val otherDeduction: BigDecimal,
    val totalDeductions: BigDecimal,
    val netPayable: BigDecimal,
    val paymentStatus: PayslipPaymentStatus,
    val paidDateLabel: String?,
    val paymentReference: String?,
    val policyVersion: String,
    val auditRef: String
)

data class ArrearsAdjustment(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val belongsToPeriodLabel: String,
    val amount: BigDecimal,
    val reason: String,
    val status: EmployeeReadiness,
    val avatar: AvatarVisual
)

data class PayrollQueryRecord(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val periodLabel: String,
    val issueTitle: String,
    val explanation: String,
    val reply: String?,
    val answered: Boolean,
    val avatar: AvatarVisual
)

data class UserAccount(
    val userId: String,
    val staffId: String,
    val fullName: String,
    val role: UserRole,
    val deviceLabel: String,
    val sessionRevoked: Boolean = false,
    val avatar: AvatarVisual,
    val email: String = "${staffId.lowercase()}@citycare.hospital",
    val phone: String = "+91 98250 10${staffId.takeLast(2)}",
    val photoPath: String? = null,
    val barcodeCode: String = "CC-$staffId"
)

data class AuditEventRecord(
    val id: String,
    val actorName: String,
    val actionTitle: String,
    val timestampLabel: String,
    val periodLabel: String,
    val referenceId: String,
    val category: AuditCategory,
    val detailNote: String,
    val avatar: AvatarVisual
)

enum class NoticePriority(val displayName: String) {
    NORMAL("Normal"),
    IMPORTANT("Important"),
    URGENT("Urgent")
}

data class AppNoticeRecord(
    val id: String,
    val title: String,
    val subtitle: String,
    val statusTag: String?,
    val isActionNeeded: Boolean,
    val isRead: Boolean,
    val targetRoute: String,
    val priority: NoticePriority = NoticePriority.NORMAL,
    val requiresAck: Boolean = false,
    val acknowledged: Boolean = false
)

enum class AttendanceDayState(val code: String, val displayName: String) {
    PRESENT("✓", "Present"),
    ABSENT("✕", "Absent"),
    PAID_LEAVE("PL", "Paid leave"),
    UNPAID_LEAVE("UL", "Unpaid leave"),
    WEEKLY_OFF("WO", "Weekly off"),
    PUBLIC_HOLIDAY("PH", "Public holiday"),
    NOT_RECORDED("?", "Not recorded")
}

enum class CorrectionRequestStatus(val displayName: String) {
    UNDER_REVIEW("Under review"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected")
}

data class AttendanceDayRecord(
    val id: String,
    val employeeId: String,
    val dateIso: String,
    val periodId: String,
    val state: AttendanceDayState,
    val sourceLabel: String,
    val verificationLabel: String
)

data class AttendanceCorrectionRequest(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val dateIso: String,
    val dateLabel: String,
    val requestedState: AttendanceDayState,
    val reason: String,
    val status: CorrectionRequestStatus,
    val reviewerNote: String? = null
)

enum class EmployeeReviewStatus(val displayName: String) {
    TO_REVIEW("To review"),
    REVIEWED("Reviewed"),
    FLAGGED("Flagged")
}

data class EmployeeReviewRecord(
    val id: String,
    val runId: String,
    val employeeId: String,
    val status: EmployeeReviewStatus,
    val reviewerName: String?,
    val comment: String?,
    val updatedAtLabel: String
)

data class DepartmentMetaRecord(
    val code: String,
    val name: String,
    val kind: String, // "DEPARTMENT", "DESIGNATION", "CATEGORY"
    val parentDepartment: String = "",
    val description: String = "",
    val active: Boolean = true
)

data class ExportHistoryRecord(
    val id: String,
    val reportTitle: String,
    val format: String,
    val recordCount: Int,
    val createdBy: String,
    val timestampLabel: String,
    val resultStatus: String,
    val filePath: String? = null
)

data class RecognitionRecord(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val category: String,
    val note: String,
    val approvedBy: String,
    val dateLabel: String,
    val periodLabel: String,
    val disputed: Boolean = false,
    val disputeReason: String? = null
)

data class ImportPreviewRow(
    val rowNumber: Int,
    val employeeId: String,
    val payableDays: Int?,
    val overtimeHours: Int,
    val unpaidLeaveDays: Int,
    val verdict: ImportRowVerdict,
    val message: String
)

data class ImportBatchPreview(
    val batchId: String,
    val fileName: String,
    val contentHash: String,
    val headers: List<String>,
    val rows: List<ImportPreviewRow>,
    val acceptedCount: Int,
    val warningCount: Int,
    val rejectedCount: Int,
    val duplicateBatchDetected: Boolean
)
