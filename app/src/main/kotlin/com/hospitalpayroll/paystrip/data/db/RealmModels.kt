package com.hospitalpayroll.paystrip.data.db

import com.hospitalpayroll.paystrip.domain.model.*
import io.realm.kotlin.types.RealmObject
import io.realm.kotlin.types.annotations.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * MongoDB Realm Object collections (Schema v2) for offline hospital payroll persistence.
 */
class EmployeeRealm : RealmObject {
    @PrimaryKey var employeeId: String = ""
    var fullName: String = ""
    var firstName: String = ""
    var departmentName: String = ""
    var departmentCode: String = ""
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
    var joinedIso: String = "2025-06-01"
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
    var isArchived: Boolean = false
    var archiveReason: String? = null
    var archivedAtIso: String? = null
    var archivedBy: String? = null

    fun toDomain(): EmployeePayrollProfile {
        val dept = Department.fromName(departmentName)
        return EmployeePayrollProfile(
            employeeId = employeeId,
            fullName = fullName,
            firstName = firstName,
            department = dept,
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
            effectiveFrom = runCatching { LocalDate.parse(effectiveFromIso) }.getOrDefault(LocalDate.of(2026, 4, 1)),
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
            departmentNameOverride = departmentName.takeIf { it.isNotBlank() },
            departmentCode = departmentCode.ifBlank { dept.defaultCode },
            joinedDate = runCatching { LocalDate.parse(joinedIso) }.getOrDefault(LocalDate.of(2025, 6, 1)),
            isArchived = isArchived,
            archiveReason = archiveReason,
            archivedAtDate = archivedAtIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            archivedBy = archivedBy
        )
    }

    companion object {
        fun fromDomain(e: EmployeePayrollProfile): EmployeeRealm = EmployeeRealm().apply {
            employeeId = e.employeeId
            fullName = e.fullName
            firstName = e.firstName
            departmentName = e.displayDepartmentName
            departmentCode = e.departmentCode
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
            joinedIso = e.joinedDate.toString()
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
            isArchived = e.isArchived
            archiveReason = e.archiveReason
            archivedAtIso = e.archivedAtDate?.toString()
            archivedBy = e.archivedBy
        }
    }
}

class DepartmentRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var code: String = ""
    var name: String = ""
    var description: String = ""
    var active: Boolean = true
    var bgHex: Long = 0xFFCDEBE7
    var accentHex: Long = 0xFF0B7A75
    var defaultBasicPlain: String = "28000"
    var defaultAllowancesPlain: String = "8000"

    fun toDomain() = DepartmentMaster(
        id = id,
        code = code,
        name = name,
        description = description,
        active = active,
        bgHex = bgHex,
        accentHex = accentHex,
        defaultBasicSalary = BigDecimal(defaultBasicPlain.ifBlank { "28000" }),
        defaultAllowances = BigDecimal(defaultAllowancesPlain.ifBlank { "8000" })
    )
}

class DesignationRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var name: String = ""
    var departmentCode: String = ""
    var active: Boolean = true

    fun toDomain() = DesignationMaster(id, name, departmentCode, active)
}

class EmploymentCategoryRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var name: String = ""
    var active: Boolean = true
    var defaultBasicPlain: String = "24000"
    var defaultAllowancesPlain: String = "6000"

    fun toDomain() = CategoryMaster(
        id = id,
        name = name,
        active = active,
        defaultBasicSalary = BigDecimal(defaultBasicPlain.ifBlank { "24000" }),
        defaultAllowances = BigDecimal(defaultAllowancesPlain.ifBlank { "6000" })
    )
}

class DepartmentCategorySalaryRealm : RealmObject {
    @PrimaryKey var id: String = "" // "$departmentCode|$categoryName"
    var departmentCode: String = ""
    var categoryName: String = ""
    var defaultBasicPlain: String = "28000"
    var defaultAllowancesPlain: String = "8000"

    fun toDomain() = DepartmentCategorySalaryMaster(
        id = id,
        departmentCode = departmentCode,
        categoryName = categoryName,
        defaultBasicSalary = BigDecimal(defaultBasicPlain.ifBlank { "28000" }),
        defaultAllowances = BigDecimal(defaultAllowancesPlain.ifBlank { "8000" })
    )
}

class RolePermissionRealm : RealmObject {
    @PrimaryKey var roleName: String = ""
    var permissionsCsv: String = ""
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
    var flaggedNotesEncoded: String = "" // empId::reason||empId2::reason2
    var contributorIdsCsv: String = ""

    fun toDomain(): PayrollRunRecord {
        val flagged = flaggedNotesEncoded.split("||")
            .mapNotNull { entry ->
                val parts = entry.split("::", limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank()) parts[0] to parts[1] else null
            }.toMap()
        val contributors = (contributorIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() } + preparedById).toSet()
        return PayrollRunRecord(
            runId = runId,
            periodId = periodId,
            state = runCatching { PayrollRunState.valueOf(stateName) }.getOrDefault(PayrollRunState.CALCULATED),
            preparedById = preparedById,
            preparedByName = preparedByName,
            approvedById = approvedById,
            approvedByName = approvedByName,
            finalizedByName = finalizedByName,
            finalizedAt = finalizedAtIso?.let { LocalDateTime.parse(it) },
            auditRef = auditRef,
            returnReason = returnReason,
            ruleVersion = ruleVersion,
            flaggedEmployees = flagged,
            contributorIds = contributors
        )
    }

    companion object {
        fun encodeFlags(map: Map<String, String>): String =
            map.entries.joinToString("||") { "${it.key}::${it.value.replace("||", " ").replace("::", ":")}" }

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
            flaggedNotesEncoded = encodeFlags(r.flaggedEmployees)
            contributorIdsCsv = r.contributorIds.joinToString(",")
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

class AttendanceDayRealm : RealmObject {
    @PrimaryKey var id: String = "" // "$employeeId|$workDateIso"
    var employeeId: String = ""
    var periodId: String = ""
    var workDateIso: String = ""
    var stateName: String = AttendanceDayState.NOT_RECORDED.name
    var sourceMethodName: String? = null
    var sourceRef: String = ""
    var verified: Boolean = true
    var updatedBy: String = ""
    var updatedAtLabel: String = ""

    fun toDomain(): AttendanceDayRecord = AttendanceDayRecord(
        id = id,
        employeeId = employeeId,
        periodId = periodId,
        workDate = LocalDate.parse(workDateIso),
        state = runCatching { AttendanceDayState.valueOf(stateName) }.getOrDefault(AttendanceDayState.NOT_RECORDED),
        sourceMethod = sourceMethodName?.let { runCatching { InputSourceMethod.valueOf(it) }.getOrNull() },
        sourceRef = sourceRef,
        verified = verified,
        updatedBy = updatedBy,
        updatedAtLabel = updatedAtLabel
    )
}

class AttendanceCorrectionRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var employeeId: String = ""
    var employeeName: String = ""
    var periodId: String = ""
    var workDateIso: String = ""
    var currentStateName: String = AttendanceDayState.UNPAID_LEAVE.name
    var requestedStateName: String = AttendanceDayState.PRESENT.name
    var reason: String = ""
    var statusName: String = AttendanceCorrectionStatus.SUBMITTED.name
    var reviewerName: String? = null
    var reviewerNote: String? = null
    var createdAtLabel: String = ""

    fun toDomain(): AttendanceCorrectionRequest = AttendanceCorrectionRequest(
        id = id,
        employeeId = employeeId,
        employeeName = employeeName,
        periodId = periodId,
        workDate = LocalDate.parse(workDateIso),
        currentState = runCatching { AttendanceDayState.valueOf(currentStateName) }.getOrDefault(AttendanceDayState.NOT_RECORDED),
        requestedState = runCatching { AttendanceDayState.valueOf(requestedStateName) }.getOrDefault(AttendanceDayState.PRESENT),
        reason = reason,
        status = runCatching { AttendanceCorrectionStatus.valueOf(statusName) }.getOrDefault(AttendanceCorrectionStatus.SUBMITTED),
        reviewerName = reviewerName,
        reviewerNote = reviewerNote,
        createdAtLabel = createdAtLabel
    )
}

class RecognitionRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var recipientEmployeeId: String = ""
    var recipientName: String = ""
    var departmentName: String = ""
    var category: String = ""
    var citation: String = ""
    var quarterLabel: String = ""
    var nominatedBy: String = ""
    var approvedBy: String = ""
    var dateLabel: String = ""
    var statusName: String = RecognitionStatus.APPROVED.name
    var disputeNote: String? = null

    fun toDomain(): RecognitionRecord = RecognitionRecord(
        id = id,
        recipientEmployeeId = recipientEmployeeId,
        recipientName = recipientName,
        departmentName = departmentName,
        category = category,
        citation = citation,
        quarterLabel = quarterLabel,
        nominatedBy = nominatedBy,
        approvedBy = approvedBy,
        dateLabel = dateLabel,
        status = runCatching { RecognitionStatus.valueOf(statusName) }.getOrDefault(RecognitionStatus.APPROVED),
        disputeNote = disputeNote
    )
}

class ExportJobRealm : RealmObject {
    @PrimaryKey var id: String = ""
    var sortOrder: Long = 0L
    var title: String = ""
    var datasetType: String = ""
    var format: String = ""
    var periodLabel: String = ""
    var recordCount: Int = 0
    var createdBy: String = ""
    var timestampLabel: String = ""
    var filterSummary: String = ""
    var status: String = ""
    var retentionNote: String = ""
    var filePath: String? = null

    fun toDomain(): ExportJobRecord = ExportJobRecord(
        id = id,
        title = title,
        datasetType = datasetType,
        format = format,
        periodLabel = periodLabel,
        recordCount = recordCount,
        createdBy = createdBy,
        timestampLabel = timestampLabel,
        filterSummary = filterSummary,
        status = status,
        retentionNote = retentionNote,
        filePath = filePath
    )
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
        auditRef = auditRef,
        departmentNameSnapshot = departmentName
    )

    companion object {
        fun fromDomain(p: PayslipRecord): PayslipRealm = PayslipRealm().apply {
            id = p.id
            employeeId = p.employeeId
            employeeName = p.employeeName
            designation = p.designation
            departmentName = p.departmentNameSnapshot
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
    var rolesCsv: String = ""
    var activeRoleName: String = ""
    var deviceLabel: String = ""
    var devicesEncoded: String = "" // devId|short|full|lastActive|isCurrent ;; ...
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
    var body: String = ""
    var statusTag: String? = null
    var isActionNeeded: Boolean = true
    var isRead: Boolean = false
    var targetRoute: String = ""
    var priorityName: String = NoticePriority.NORMAL.name
    var audienceTarget: String = "All employees"
    var publishDateIso: String = "2026-12-16"
    var expiresDateIso: String? = null
    var requiresAck: Boolean = false
    var acknowledgedByCsv: String = ""
    var createdBy: String = "System"
}

class ComplianceRuleRealm : RealmObject {
    @PrimaryKey var version: String = ""
    var effectiveFromIso: String = ""
    var cycleLabel: String = ""
    var cutoffDay: Int = 25
    var pfFlatPlain: String = "1800"
    var ptFlatPlain: String = "200"
    var overtimeHourlyPlain: String = "300"
    var overtimeWarningThresholdHours: Int = 40
    var roundingModeName: String = ""
    var supportedImportTypes: String = ""
    var recognitionEnabled: Boolean = true
    var recognitionRankingsEnabled: Boolean = false

    fun toDomain(): ComplianceRuleSet = ComplianceRuleSet(
        version = version,
        effectiveFrom = LocalDate.parse(effectiveFromIso),
        cycleLabel = cycleLabel,
        cutoffDay = cutoffDay,
        pfFlatAmount = BigDecimal(pfFlatPlain),
        ptFlatAmount = BigDecimal(ptFlatPlain),
        overtimeHourlyRate = BigDecimal(overtimeHourlyPlain),
        overtimeWarningThresholdHours = overtimeWarningThresholdHours,
        roundingMode = RoundingModeSetting.valueOf(roundingModeName),
        supportedImportTypes = supportedImportTypes,
        recognitionEnabled = recognitionEnabled,
        recognitionRankingsEnabled = recognitionRankingsEnabled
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
            overtimeWarningThresholdHours = r.overtimeWarningThresholdHours
            roundingModeName = r.roundingMode.name
            supportedImportTypes = r.supportedImportTypes
            recognitionEnabled = r.recognitionEnabled
            recognitionRankingsEnabled = r.recognitionRankingsEnabled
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
    var reducedMotionOverride: Boolean = false
}
