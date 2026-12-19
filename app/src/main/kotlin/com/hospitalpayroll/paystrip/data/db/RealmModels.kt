package com.hospitalpayroll.paystrip.data.db

import com.hospitalpayroll.paystrip.domain.model.*
import io.realm.kotlin.types.RealmObject
import io.realm.kotlin.types.annotations.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * MongoDB Realm Object collections for offline hospital payroll persistence.
 */
class EmployeeRealm : RealmObject {
    @PrimaryKey var employeeId: String = ""
    var fullName: String = ""
    var firstName: String = ""
    var departmentName: String = ""
    var designation: String = ""
    var categoryName: String = ""
    var email: String = ""
    var phone: String = ""
    var photoPath: String? = null
    var barcodeCode: String = ""
    var maskedBankAccount: String = ""
    var hasBankAccount: Boolean = true
    var bankChangedNotice: String? = null
    var maskedPan: String = ""
    var basicSalaryPlain: String = "0"
    var allowancesPlain: String = "0"
    var effectiveFromIso: String = "2026-04-01"
    var bgHex: Long = 0L
    var accentHex: Long = 0L
    var skinHex: Long = 0L
    var hairHex: Long = 0L
    var wearHex: Long = 0L
    var hairPath: String = ""
    var capPath: String = ""
    var markPath: String = ""
    var toolPath: String = ""
    var hasMissingEffectiveDateRevision: Boolean = false
    var proposedRevisionAmountPlain: String? = null
    var archived: Boolean = false
    var archiveReason: String? = null

    fun toDomain(): EmployeePayrollProfile = EmployeePayrollProfile(
        employeeId = employeeId,
        fullName = fullName,
        firstName = firstName,
        department = Department.fromName(departmentName),
        designation = designation,
        category = EmploymentCategory.fromName(categoryName),
        email = email,
        phone = phone,
        photoPath = photoPath,
        barcodeCode = barcodeCode.ifBlank { "CC-$employeeId" },
        maskedBankAccount = maskedBankAccount,
        hasBankAccount = hasBankAccount,
        bankChangedNotice = bankChangedNotice,
        maskedPan = maskedPan,
        basicSalary = BigDecimal(basicSalaryPlain),
        allowances = BigDecimal(allowancesPlain),
        effectiveFrom = LocalDate.parse(effectiveFromIso),
        avatar = AvatarVisual(
            bgHex = bgHex,
            accentHex = accentHex,
            skinHex = skinHex,
            hairHex = hairHex,
            wearHex = wearHex,
            hairPath = hairPath,
            capPath = capPath,
            markPath = markPath,
            toolPath = toolPath
        ),
        hasMissingEffectiveDateRevision = hasMissingEffectiveDateRevision,
        proposedRevisionAmount = proposedRevisionAmountPlain?.let { BigDecimal(it) },
        archived = archived,
        archiveReason = archiveReason
    )

    companion object {
        fun fromDomain(e: EmployeePayrollProfile): EmployeeRealm = EmployeeRealm().apply {
            employeeId = e.employeeId
            fullName = e.fullName
            firstName = e.firstName
            departmentName = e.department.name
            designation = e.designation
            categoryName = e.category.name
            email = e.email
            phone = e.phone
            photoPath = e.photoPath
            barcodeCode = e.barcodeCode
            maskedBankAccount = e.maskedBankAccount
            hasBankAccount = e.hasBankAccount
            bankChangedNotice = e.bankChangedNotice
            maskedPan = e.maskedPan
            basicSalaryPlain = e.basicSalary.toPlainString()
            allowancesPlain = e.allowances.toPlainString()
            effectiveFromIso = e.effectiveFrom.toString()
            bgHex = e.avatar.bgHex
            accentHex = e.avatar.accentHex
            skinHex = e.avatar.skinHex
            hairHex = e.avatar.hairHex
            wearHex = e.avatar.wearHex
            hairPath = e.avatar.hairPath
            capPath = e.avatar.capPath
            markPath = e.avatar.markPath
            toolPath = e.avatar.toolPath
            hasMissingEffectiveDateRevision = e.hasMissingEffectiveDateRevision
            proposedRevisionAmountPlain = e.proposedRevisionAmount?.toPlainString()
            archived = e.archived
            archiveReason = e.archiveReason
        }
    }
}

class SalaryRevisionRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var componentName: String = ""
    var componentTypeName: String = ""
    var calculationBasisName: String = ""
    var previousAmountPlain: String = "0"
    var newAmountPlain: String = "0"
    var effectiveFromIso: String? = null
    var reason: String = ""
    var approved: Boolean = false

    fun toDomain(): SalaryRevision = SalaryRevision(
        id = id,
        employeeId = employeeId,
        componentName = componentName,
        componentType = ComponentType.valueOf(componentTypeName),
        calculationBasis = CalculationBasis.valueOf(calculationBasisName),
        previousAmount = BigDecimal(previousAmountPlain),
        newAmount = BigDecimal(newAmountPlain),
        effectiveFrom = effectiveFromIso?.let { LocalDate.parse(it) },
        reason = reason,
        approved = approved
    )

    companion object {
        fun fromDomain(r: SalaryRevision): SalaryRevisionRealm = SalaryRevisionRealm().apply {
            id = r.id
            employeeId = r.employeeId
            componentName = r.componentName
            componentTypeName = r.componentType.name
            calculationBasisName = r.calculationBasis.name
            previousAmountPlain = r.previousAmount.toPlainString()
            newAmountPlain = r.newAmount.toPlainString()
            effectiveFromIso = r.effectiveFrom?.toString()
            reason = r.reason
            approved = r.approved
        }
    }
}

class PayPeriodRealm : RealmObject {
    @PrimaryKey var periodId: String = ""
    var label: String = ""
    var startDateIso: String = ""
    var endDateIso: String = ""
    var cutoffDay: Int = 25

    fun toDomain(): PayPeriod = PayPeriod(
        periodId = periodId,
        label = label,
        startDate = LocalDate.parse(startDateIso),
        endDate = LocalDate.parse(endDateIso),
        cutoffDay = cutoffDay
    )

    companion object {
        fun fromDomain(p: PayPeriod): PayPeriodRealm = PayPeriodRealm().apply {
            periodId = p.periodId
            label = p.label
            startDateIso = p.startDate.toString()
            endDateIso = p.endDate.toString()
            cutoffDay = p.cutoffDay
        }
    }
}

class PayrollRunRealm : RealmObject {
    @PrimaryKey var runId: String = ""
    var periodId: String = ""
    var stateName: String = ""
    var preparedById: String = ""
    var preparedByName: String = ""
    var approvedById: String? = null
    var approvedByName: String? = null
    var finalizedByName: String? = null
    var finalizedAtIso: String? = null
    var auditRef: String? = null
    var returnReason: String? = null
    var ruleVersion: String = ""

    fun toDomain(): PayrollRunRecord = PayrollRunRecord(
        runId = runId,
        periodId = periodId,
        state = PayrollRunState.valueOf(stateName),
        preparedById = preparedById,
        preparedByName = preparedByName,
        approvedById = approvedById,
        approvedByName = approvedByName,
        finalizedByName = finalizedByName,
        finalizedAt = finalizedAtIso?.let { LocalDateTime.parse(it) },
        auditRef = auditRef,
        returnReason = returnReason,
        ruleVersion = ruleVersion
    )

    companion object {
        fun fromDomain(r: PayrollRunRecord): PayrollRunRealm = PayrollRunRealm().apply {
            runId = r.runId
            periodId = r.periodId
            stateName = r.state.name
            preparedById = r.preparedById
            preparedByName = r.preparedByName
            approvedById = r.approvedById
            approvedByName = r.approvedByName
            finalizedByName = r.finalizedByName
            finalizedAtIso = r.finalizedAt?.toString()
            auditRef = r.auditRef
            returnReason = r.returnReason
            ruleVersion = r.ruleVersion
        }
    }
}

class PayrollInputRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var periodId: String = ""
    var payableDays: Int? = null
    var paidLeaveDays: Int = 0
    var unpaidLeaveDays: Int = 0
    var overtimeHours: Int = 0
    var extraAllowancePlain: String = "0"
    var extraDeductionPlain: String = "0"
    var sourceMethodName: String = ""
    var sourceRef: String = ""
    var reasonNote: String = ""
    var createdBy: String = ""
    var createdAtIso: String = ""
    var statusName: String = ""
    var overtimeRequiresApproval: Boolean = false
    var unpaidLeaveRequiresApproval: Boolean = false
    var importHasWarning: Boolean = false

    fun toDomain(): PayrollInput = PayrollInput(
        id = id,
        employeeId = employeeId,
        periodId = periodId,
        payableDays = payableDays,
        paidLeaveDays = paidLeaveDays,
        unpaidLeaveDays = unpaidLeaveDays,
        overtimeHours = overtimeHours,
        extraAllowance = BigDecimal(extraAllowancePlain),
        extraDeduction = BigDecimal(extraDeductionPlain),
        sourceMethod = InputSourceMethod.valueOf(sourceMethodName),
        sourceRef = sourceRef,
        reasonNote = reasonNote,
        createdBy = createdBy,
        createdAt = LocalDateTime.parse(createdAtIso),
        status = InputStatus.valueOf(statusName),
        overtimeRequiresApproval = overtimeRequiresApproval,
        unpaidLeaveRequiresApproval = unpaidLeaveRequiresApproval,
        importHasWarning = importHasWarning
    )

    companion object {
        fun fromDomain(i: PayrollInput): PayrollInputRealm = PayrollInputRealm().apply {
            id = i.id
            employeeId = i.employeeId
            periodId = i.periodId
            payableDays = i.payableDays
            paidLeaveDays = i.paidLeaveDays
            unpaidLeaveDays = i.unpaidLeaveDays
            overtimeHours = i.overtimeHours
            extraAllowancePlain = i.extraAllowance.toPlainString()
            extraDeductionPlain = i.extraDeduction.toPlainString()
            sourceMethodName = i.sourceMethod.name
            sourceRef = i.sourceRef
            reasonNote = i.reasonNote
            createdBy = i.createdBy
            createdAtIso = i.createdAt.toString()
            statusName = i.status.name
            overtimeRequiresApproval = i.overtimeRequiresApproval
            unpaidLeaveRequiresApproval = i.unpaidLeaveRequiresApproval
            importHasWarning = i.importHasWarning
        }
    }
}

class ImportBatchRealm : RealmObject {
    @PrimaryKey var batchId: String = ""
    var fileName: String = ""
    var contentHash: String = ""
    var periodId: String = ""
    var acceptedCount: Int = 0
    var warningCount: Int = 0
    var rejectedCount: Int = 0
    var uploadedBy: String = ""
    var uploadedAtIso: String = ""
}

class PayslipRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var employeeName: String = ""
    var designation: String = ""
    var departmentName: String = ""
    var maskedBankAccount: String = ""
    var periodId: String = ""
    var periodLabel: String = ""
    var basicPlain: String = "0"
    var allowancesPlain: String = "0"
    var overtimePlain: String = "0"
    var arrearsPlain: String = "0"
    var grossPlain: String = "0"
    var pfPlain: String = "0"
    var ptPlain: String = "0"
    var unpaidLeavePlain: String = "0"
    var unpaidLeaveDays: Int = 0
    var otherDeductionPlain: String = "0"
    var totalDeductionsPlain: String = "0"
    var netPlain: String = "0"
    var paymentStatusName: String = ""
    var paidDateLabel: String? = null
    var paymentReference: String? = null
    var policyVersion: String = ""
    var auditRef: String = ""

    fun toDomain(): PayslipRecord = PayslipRecord(
        id = id,
        employeeId = employeeId,
        employeeName = employeeName,
        designation = designation,
        department = Department.fromName(departmentName),
        maskedBankAccount = maskedBankAccount,
        periodId = periodId,
        periodLabel = periodLabel,
        basicSalary = BigDecimal(basicPlain),
        allowances = BigDecimal(allowancesPlain),
        overtimeEarnings = BigDecimal(overtimePlain),
        arrearsEarnings = BigDecimal(arrearsPlain),
        grossEarnings = BigDecimal(grossPlain),
        pfDeduction = BigDecimal(pfPlain),
        ptDeduction = BigDecimal(ptPlain),
        unpaidLeaveDeduction = BigDecimal(unpaidLeavePlain),
        unpaidLeaveDays = unpaidLeaveDays,
        otherDeduction = BigDecimal(otherDeductionPlain),
        totalDeductions = BigDecimal(totalDeductionsPlain),
        netPayable = BigDecimal(netPlain),
        paymentStatus = PayslipPaymentStatus.valueOf(paymentStatusName),
        paidDateLabel = paidDateLabel,
        paymentReference = paymentReference,
        policyVersion = policyVersion,
        auditRef = auditRef
    )

    companion object {
        fun fromDomain(p: PayslipRecord): PayslipRealm = PayslipRealm().apply {
            id = p.id
            employeeId = p.employeeId
            employeeName = p.employeeName
            designation = p.designation
            departmentName = p.department.name
            maskedBankAccount = p.maskedBankAccount
            periodId = p.periodId
            periodLabel = p.periodLabel
            basicPlain = p.basicSalary.toPlainString()
            allowancesPlain = p.allowances.toPlainString()
            overtimePlain = p.overtimeEarnings.toPlainString()
            arrearsPlain = p.arrearsEarnings.toPlainString()
            grossPlain = p.grossEarnings.toPlainString()
            pfPlain = p.pfDeduction.toPlainString()
            ptPlain = p.ptDeduction.toPlainString()
            unpaidLeavePlain = p.unpaidLeaveDeduction.toPlainString()
            unpaidLeaveDays = p.unpaidLeaveDays
            otherDeductionPlain = p.otherDeduction.toPlainString()
            totalDeductionsPlain = p.totalDeductions.toPlainString()
            netPlain = p.netPayable.toPlainString()
            paymentStatusName = p.paymentStatus.name
            paidDateLabel = p.paidDateLabel
            paymentReference = p.paymentReference
            policyVersion = p.policyVersion
            auditRef = p.auditRef
        }
    }
}

class ArrearsRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var employeeName: String = ""
    var belongsToPeriodLabel: String = ""
    var amountPlain: String = "0"
    var reason: String = ""
    var statusName: String = ""
}

class PayQuestionRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var employeeName: String = ""
    var periodLabel: String = ""
    var issueTitle: String = ""
    var explanation: String = ""
    var reply: String? = null
    var answered: Boolean = false
}

class UserAccountRealm : RealmObject {
    @PrimaryKey var userId: String = ""
    var staffId: String = ""
    var fullName: String = ""
    var roleName: String = ""
    var deviceLabel: String = ""
    var sessionRevoked: Boolean = false
    var email: String = ""
    var phone: String = ""
    var photoPath: String? = null
    var passwordSalt: String = ""
    var passwordHash: String = ""
    var failedAttempts: Int = 0
}

class AuditEventRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var sortOrder: Long = 0L
    var actorName: String = ""
    var actionTitle: String = ""
    var timestampLabel: String = ""
    var periodLabel: String = ""
    var referenceId: String = ""
    var categoryName: String = ""
    var detailNote: String = ""
}

class NoticeRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var title: String = ""
    var subtitle: String = ""
    var statusTag: String? = null
    var isActionNeeded: Boolean = true
    var isRead: Boolean = false
    var targetRoute: String = ""
    var priorityName: String = NoticePriority.NORMAL.name
    var requiresAck: Boolean = false
    var acknowledged: Boolean = false
}

class AttendanceDayRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var dateIso: String = ""
    var periodId: String = ""
    var stateName: String = AttendanceDayState.PRESENT.name
    var sourceLabel: String = ""
    var verificationLabel: String = ""

    fun toDomain(): AttendanceDayRecord = AttendanceDayRecord(
        id = id,
        employeeId = employeeId,
        dateIso = dateIso,
        periodId = periodId,
        state = runCatching { AttendanceDayState.valueOf(stateName) }.getOrDefault(AttendanceDayState.NOT_RECORDED),
        sourceLabel = sourceLabel,
        verificationLabel = verificationLabel
    )
}

class AttendanceCorrectionRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var employeeName: String = ""
    var dateIso: String = ""
    var dateLabel: String = ""
    var requestedStateName: String = AttendanceDayState.PRESENT.name
    var reason: String = ""
    var statusName: String = CorrectionRequestStatus.UNDER_REVIEW.name
    var reviewerNote: String? = null

    fun toDomain(): AttendanceCorrectionRequest = AttendanceCorrectionRequest(
        id = id,
        employeeId = employeeId,
        employeeName = employeeName,
        dateIso = dateIso,
        dateLabel = dateLabel,
        requestedState = runCatching { AttendanceDayState.valueOf(requestedStateName) }.getOrDefault(AttendanceDayState.PRESENT),
        reason = reason,
        status = runCatching { CorrectionRequestStatus.valueOf(statusName) }.getOrDefault(CorrectionRequestStatus.UNDER_REVIEW),
        reviewerNote = reviewerNote
    )
}

class EmployeeReviewRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var runId: String = ""
    var employeeId: String = ""
    var statusName: String = EmployeeReviewStatus.TO_REVIEW.name
    var reviewerName: String? = null
    var comment: String? = null
    var updatedAtLabel: String = ""

    fun toDomain(): EmployeeReviewRecord = EmployeeReviewRecord(
        id = id,
        runId = runId,
        employeeId = employeeId,
        status = runCatching { EmployeeReviewStatus.valueOf(statusName) }.getOrDefault(EmployeeReviewStatus.TO_REVIEW),
        reviewerName = reviewerName,
        comment = comment,
        updatedAtLabel = updatedAtLabel
    )
}

class DepartmentMetaRealm : RealmObject {
    @PrimaryKey var code: String = ""
    var name: String = ""
    var kind: String = "DEPARTMENT"
    var parentDepartment: String = ""
    var description: String = ""
    var active: Boolean = true

    fun toDomain(): DepartmentMetaRecord = DepartmentMetaRecord(
        code = code,
        name = name,
        kind = kind,
        parentDepartment = parentDepartment,
        description = description,
        active = active
    )
}

class ExportHistoryRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var reportTitle: String = ""
    var format: String = "CSV"
    var recordCount: Int = 0
    var createdBy: String = ""
    var timestampLabel: String = ""
    var resultStatus: String = "Shared"
    var filePath: String? = null

    fun toDomain(): ExportHistoryRecord = ExportHistoryRecord(
        id = id,
        reportTitle = reportTitle,
        format = format,
        recordCount = recordCount,
        createdBy = createdBy,
        timestampLabel = timestampLabel,
        resultStatus = resultStatus,
        filePath = filePath
    )
}

class RecognitionRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var employeeName: String = ""
    var category: String = ""
    var note: String = ""
    var approvedBy: String = ""
    var dateLabel: String = ""
    var periodLabel: String = ""
    var disputed: Boolean = false
    var disputeReason: String? = null

    fun toDomain(): RecognitionRecord = RecognitionRecord(
        id = id,
        employeeId = employeeId,
        employeeName = employeeName,
        category = category,
        note = note,
        approvedBy = approvedBy,
        dateLabel = dateLabel,
        periodLabel = periodLabel,
        disputed = disputed,
        disputeReason = disputeReason
    )
}

class ComplianceRuleRealm : RealmObject {
    @PrimaryKey var version: String = ""
    var effectiveFromIso: String = ""
    var cycleLabel: String = ""
    var cutoffDay: Int = 25
    var pfFlatPlain: String = "1800"
    var ptFlatPlain: String = "200"
    var overtimeHourlyPlain: String = "300"
    var unpaidLeaveDailyPlain: String = "1450"
    var overtimeWarningThresholdHours: Int = 40
    var roundingModeName: String = ""
    var preparerMayApprove: Boolean = false
    var supportedImportTypes: String = ""

    fun toDomain(): ComplianceRuleSet = ComplianceRuleSet(
        version = version,
        effectiveFrom = LocalDate.parse(effectiveFromIso),
        cycleLabel = cycleLabel,
        cutoffDay = cutoffDay,
        pfFlatAmount = BigDecimal(pfFlatPlain),
        ptFlatAmount = BigDecimal(ptFlatPlain),
        overtimeHourlyRate = BigDecimal(overtimeHourlyPlain),
        unpaidLeaveDailyRate = BigDecimal(unpaidLeaveDailyPlain),
        overtimeWarningThresholdHours = overtimeWarningThresholdHours,
        roundingMode = RoundingModeSetting.valueOf(roundingModeName),
        preparerMayApprove = preparerMayApprove,
        supportedImportTypes = supportedImportTypes
    )

    companion object {
        fun fromDomain(r: ComplianceRuleSet): ComplianceRuleRealm = ComplianceRuleRealm().apply {
            version = r.version
            effectiveFromIso = r.effectiveFrom.toString()
            cycleLabel = r.cycleLabel
            cutoffDay = r.cutoffDay
            pfFlatPlain = r.pfFlatAmount.toPlainString()
            ptFlatPlain = r.ptFlatAmount.toPlainString()
            overtimeHourlyPlain = r.overtimeHourlyRate.toPlainString()
            unpaidLeaveDailyPlain = r.unpaidLeaveDailyRate.toPlainString()
            overtimeWarningThresholdHours = r.overtimeWarningThresholdHours
            roundingModeName = r.roundingMode.name
            preparerMayApprove = r.preparerMayApprove
            supportedImportTypes = r.supportedImportTypes
        }
    }
}

class AppPreferencesRealm : RealmObject {
    @PrimaryKey var id: Int = 1
    var appLockEnabled: Boolean = true
    var darkThemeEnabled: Boolean = false
    var languageCode: String = "en"
    var notifyBlockers: Boolean = true
    var notifyApprovals: Boolean = true
    var notifyPayslips: Boolean = true
    var offlineModeSimulated: Boolean = false
    var pendingSyncCount: Int = 0
    var syncStatusName: String = SyncStatus.SYNCED.name
}
