package com.hospitalpayroll.paystrip.domain.model

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

enum class UserRole(val label: String, val summary: String) {
    EMPLOYEE("Employee", "Sees own payslips, attendance calendar, and pay queries."),
    OPERATOR("Operator", "Edits employee records and inputs, prepares runs. Cannot approve."),
    APPROVER("Approver", "Reviews every employee in a run, approves or sends back."),
    ADMIN("Admin", "Manages departments, users, multi-role access, notices, and settings.")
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
    MANAGE_DEPARTMENTS,
    MANAGE_NOTICES,
    ARCHIVE_DELETE_EMPLOYEE,
    MANAGE_PAYROLL_SETTINGS,
    MANAGE_ARREARS,
    ANSWER_PAY_QUESTIONS,
    REVIEW_CORRECTION_REQUESTS,
    MANAGE_RECOGNITION
}

enum class Department(
    val displayName: String,
    val bgHex: Long,
    val accentHex: Long,
    val defaultCode: String = "GEN"
) {
    NURSING("Nursing", 0xFFCDEBE7, 0xFF0B7A75, "NUR"),
    LABORATORY("Laboratory", 0xFFE4DAF3, 0xFF6A4C93, "LAB"),
    PHARMACY("Pharmacy", 0xFFD7EDD3, 0xFF2E7D32, "PHA"),
    ADMINISTRATION("Administration", 0xFFFBE5C8, 0xFFB4600A, "ADM");

    companion object {
        fun fromName(name: String): Department =
            entries.firstOrNull {
                it.displayName.equals(name, ignoreCase = true) ||
                    it.name.equals(name, ignoreCase = true) ||
                    it.defaultCode.equals(name, ignoreCase = true)
            } ?: NURSING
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
    BUILT_IN_INPUT("BUILT_IN_INPUT", "Built-in attendance input")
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

// Phase 2 Attendance Calendar Models
enum class AttendanceDayState(val displayName: String, val shortMark: String) {
    PRESENT("Present", "✓"),
    ABSENT("Absent", "✕"),
    HALF_DAY("Half day", "½"),
    PAID_LEAVE("Paid leave", "PL"),
    UNPAID_LEAVE("Unpaid leave", "UL"),
    WEEKLY_OFF("Weekly off", "WO"),
    PUBLIC_HOLIDAY("Public holiday", "PH"),
    NOT_RECORDED("Not recorded", "?")
}

enum class AttendanceCorrectionStatus(val displayName: String) {
    SUBMITTED("Submitted"),
    UNDER_REVIEW("Under review"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected")
}

enum class NoticePriority(val displayName: String) {
    NORMAL("Normal"),
    IMPORTANT("Important"),
    URGENT("Urgent")
}

enum class RecognitionStatus(val displayName: String) {
    APPROVED("Approved"),
    DISPUTED("Disputed"),
    REMOVED("Removed")
}

enum class ExportDatasetType(val displayName: String, val requiresAdminOrAudit: Boolean = false) {
    EMPLOYEE_DIRECTORY("Employee directory"),
    PAYROLL_REGISTER("Payroll register"),
    ATTENDANCE_SUMMARY("Attendance summary"),
    DAILY_ATTENDANCE_DETAIL("Daily attendance detail"),
    DEPARTMENT_SUMMARY("Department summary"),
    PAYSLIP_BUNDLE("Payslip bundle"),
    BANK_ADVICE_SUMMARY("Bank advice summary"),
    EXCEPTIONS_REPORT("Exceptions report"),
    IMPORT_BATCH_REPORT("Import batch report"),
    SALARY_REVISIONS("Salary revisions"),
    AUDIT_REPORT("Audit report", requiresAdminOrAudit = true)
}

enum class ExportFormat(val extension: String, val mimeType: String) {
    CSV("csv", "text/csv"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PDF("pdf", "application/pdf"),
    PRINT("pdf", "application/pdf")
}

enum class ExportSortField(val displayName: String) {
    EMPLOYEE_ID("Employee ID"),
    NAME("Name"),
    DEPARTMENT("Department"),
    GROSS_PAY("Gross pay"),
    NET_PAY("Net pay")
}

enum class ApproverEmployeeStatus(val displayName: String) {
    TO_REVIEW("To review"),
    REVIEWED("Reviewed"),
    PENDING("Pending"),
    BLOCKED("Blocked"),
    FLAGGED("Flagged")
}

enum class AuditFindingStatus(val displayName: String) {
    VERIFIED("Verified"),
    FIXED("Fixed"),
    INCOMPLETE("Incomplete"),
    UNVERIFIED("Unverified")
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

data class DepartmentMaster(
    val id: String,
    val code: String,
    val name: String,
    val description: String = "",
    val active: Boolean = true,
    val bgHex: Long = 0xFFCDEBE7,
    val accentHex: Long = 0xFF0B7A75
)

data class DesignationMaster(
    val id: String,
    val name: String,
    val departmentCode: String,
    val active: Boolean = true
)

data class CategoryMaster(
    val id: String,
    val name: String,
    val active: Boolean = true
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
    val departmentNameOverride: String? = null,
    val departmentCode: String = department.defaultCode,
    val joinedDate: LocalDate = LocalDate.of(2025, 6, 1),
    val isArchived: Boolean = false,
    val archiveReason: String? = null,
    val archivedAtDate: LocalDate? = null,
    val archivedBy: String? = null
) {
    val recurringGross: BigDecimal get() = basicSalary.add(allowances)
    val displayDepartmentName: String get() = departmentNameOverride?.takeIf { it.isNotBlank() } ?: department.displayName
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

data class AttendanceDayRecord(
    val id: String, // "$employeeId|$workDate"
    val employeeId: String,
    val periodId: String,
    val workDate: LocalDate,
    val state: AttendanceDayState,
    val sourceMethod: InputSourceMethod?,
    val sourceRef: String,
    val verified: Boolean,
    val updatedBy: String,
    val updatedAtLabel: String
)

data class AttendanceCorrectionRequest(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val periodId: String,
    val workDate: LocalDate,
    val currentState: AttendanceDayState,
    val requestedState: AttendanceDayState,
    val reason: String,
    val status: AttendanceCorrectionStatus,
    val reviewerName: String? = null,
    val reviewerNote: String? = null,
    val createdAtLabel: String
)

data class RecognitionRecord(
    val id: String,
    val recipientEmployeeId: String,
    val recipientName: String,
    val departmentName: String,
    val category: String,
    val citation: String,
    val quarterLabel: String,
    val nominatedBy: String,
    val approvedBy: String,
    val dateLabel: String,
    val status: RecognitionStatus = RecognitionStatus.APPROVED,
    val disputeNote: String? = null
)

data class ExportJobRecord(
    val id: String,
    val title: String,
    val datasetType: String,
    val format: String,
    val periodLabel: String,
    val recordCount: Int,
    val createdBy: String,
    val timestampLabel: String,
    val filterSummary: String,
    val status: String,
    val retentionNote: String,
    val filePath: String? = null
)

data class RegisteredDeviceInfo(
    val deviceId: String,
    val shortLabel: String,
    val fullDescription: String,
    val lastActiveLabel: String,
    val isCurrentDevice: Boolean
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
    val supportedImportTypes: String,
    val recognitionEnabled: Boolean = true,
    val recognitionRankingsEnabled: Boolean = false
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
    val netPayable: BigDecimal,
    val departmentDisplayName: String = department.displayName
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
    val ruleVersion: String,
    val reviewedEmployeeIds: Set<String> = emptySet(),
    val flaggedEmployees: Map<String, String> = emptyMap(),
    val contributorIds: Set<String> = setOf(preparedById)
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
    val auditRef: String,
    val departmentNameSnapshot: String = department.displayName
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
    val barcodeCode: String = "CC-$staffId",
    val roles: Set<UserRole> = setOf(role),
    val activeRole: UserRole = role,
    val registeredDevices: List<RegisteredDeviceInfo> = emptyList()
) {
    val effectiveRoles: Set<UserRole> get() = roles.ifEmpty { setOf(role) }
    val rolesSummary: String get() = effectiveRoles.joinToString(" + ") { it.label }
}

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

data class AppNoticeRecord(
    val id: String,
    val title: String,
    val subtitle: String,
    val statusTag: String?,
    val isActionNeeded: Boolean,
    val isRead: Boolean,
    val targetRoute: String,
    val body: String = subtitle,
    val priority: NoticePriority = NoticePriority.NORMAL,
    val audienceTarget: String = "All employees",
    val publishDateIso: String = "2026-12-16",
    val expiresDateIso: String? = null,
    val requiresAck: Boolean = false,
    val acknowledgedByStaffIds: Set<String> = emptySet(),
    val createdBy: String = "System"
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

data class CalculationAuditFinding(
    val area: String,
    val codeInspected: String,
    val testCaseSummary: String,
    val status: AuditFindingStatus,
    val defectOrUncertainty: String,
    val resolution: String
)
