package com.hospitalpayroll.paystrip.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hospitalpayroll.paystrip.data.importexport.DelimitedFileParser
import com.hospitalpayroll.paystrip.data.importexport.ParsedSpreadsheet
import com.hospitalpayroll.paystrip.data.importexport.PayslipPdfGenerator
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.data.repository.PayrollRepository
import com.hospitalpayroll.paystrip.domain.model.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainViewModel(
    private val repository: PayrollRepository
) : ViewModel() {

    val snapshot: StateFlow<PayrollAppSnapshot?> = repository.snapshotFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun signIn(
        staffId: String,
        password: String,
        onResult: (ActionResult) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.signIn(staffId, password))
        }
    }

    fun activateAccount(
        staffId: String,
        password: String,
        onResult: (ActionResult) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.activateStaffAccount(staffId, password))
        }
    }

    fun verifyPasswordForAppLock(password: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(repository.verifyCurrentUserPassword(password))
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        repeatPassword: String,
        onResult: (ActionResult) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.changePassword(currentPassword, newPassword, repeatPassword))
        }
    }

    fun updateOwnProfile(
        fullName: String,
        email: String,
        phone: String,
        pickedImageUri: Uri? = null,
        clearPhoto: Boolean = false,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.updateOwnProfile(snap, fullName, email, phone, pickedImageUri, clearPhoto))
        }
    }

    fun signOut() {
        repository.signOut()
    }

    fun saveInput(
        employeeId: String,
        payableDays: String,
        paidLeaveDays: String,
        unpaidLeaveDays: String,
        overtimeHours: String,
        extraAllowance: String,
        extraDeduction: String,
        reasonNote: String,
        sourceMethod: InputSourceMethod,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            val res = repository.saveManualOrAttendanceInput(
                snapshot = snap,
                employeeId = employeeId,
                payableDaysRaw = payableDays,
                paidLeaveDaysRaw = paidLeaveDays,
                unpaidLeaveDaysRaw = unpaidLeaveDays,
                overtimeHoursRaw = overtimeHours,
                extraAllowanceRaw = extraAllowance,
                extraDeductionRaw = extraDeduction,
                reasonNote = reasonNote,
                sourceMethod = sourceMethod
            )
            onResult(res)
        }
    }

    fun parseImportUri(context: Context, uri: Uri, onParsed: (Result<ParsedSpreadsheet>) -> Unit) {
        viewModelScope.launch {
            onParsed(DelimitedFileParser.parseUri(context, uri))
        }
    }

    fun loadSampleImport(): ParsedSpreadsheet = DelimitedFileParser.buildSampleDecemberImport()

    fun buildImportPreview(
        spreadsheet: ParsedSpreadsheet,
        empCol: Int,
        daysCol: Int,
        otCol: Int,
        leaveCol: Int?
    ): ImportBatchPreview? {
        val snap = snapshot.value ?: return null
        return repository.buildImportPreview(snap, spreadsheet, empCol, daysCol, otCol, leaveCol)
    }

    fun commitImportBatch(preview: ImportBatchPreview, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.commitImportBatch(snap, preview))
        }
    }

    fun exportImportErrors(context: Context, preview: ImportBatchPreview, onDone: (String) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            val fileRes = PayslipPdfGenerator.exportImportErrorCsv(context, preview.batchId, preview.rows)
            fileRes.onSuccess { file ->
                repository.recordExportAudit(snap, "Exported import error report", preview.batchId)
                PayslipPdfGenerator.shareFile(context, file, "text/csv", "Import error report")
                onDone("Error report prepared (${file.name}).")
            }.onFailure {
                onDone(it.message ?: "Could not export error report.")
            }
        }
    }

    fun addEmployee(
        fullName: String,
        employeeId: String,
        email: String,
        phone: String,
        department: Department,
        designation: String,
        category: EmploymentCategory,
        bankLast4: String,
        panRaw: String,
        basicSalary: String,
        allowances: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(
                repository.addEmployee(
                    snapshot = snap,
                    fullName = fullName,
                    employeeId = employeeId,
                    email = email,
                    phone = phone,
                    department = department,
                    designation = designation,
                    category = category,
                    bankLast4 = bankLast4,
                    panRaw = panRaw,
                    basicSalaryRaw = basicSalary,
                    allowancesRaw = allowances
                )
            )
        }
    }

    fun updateEmployeeProfile(
        employeeId: String,
        fullName: String,
        email: String,
        phone: String,
        department: Department,
        designation: String,
        category: EmploymentCategory,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(
                repository.updateEmployeeProfile(
                    snapshot = snap,
                    employeeId = employeeId,
                    fullName = fullName,
                    email = email,
                    phone = phone,
                    department = department,
                    designation = designation,
                    category = category
                )
            )
        }
    }

    fun fixBankAccount(employeeId: String, last4: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.fixEmployeeBankAccount(snap, employeeId, last4))
        }
    }

    fun reviseSalary(
        employeeId: String,
        componentName: String,
        componentType: ComponentType,
        basis: CalculationBasis,
        amount: String,
        effectiveFrom: LocalDate?,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(
                repository.reviseSalaryComponent(
                    snapshot = snap,
                    employeeId = employeeId,
                    componentName = componentName,
                    componentType = componentType,
                    calculationBasis = basis,
                    newAmountRaw = amount,
                    effectiveFrom = effectiveFrom
                )
            )
        }
    }

    fun resolvePendingException(employeeId: String, note: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.approvePendingExceptionInput(snap, employeeId, note))
        }
    }

    fun createNewRun(periodChoice: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.createNewPayrollRun(snap, periodChoice))
        }
    }

    fun selectPeriod(periodId: String) {
        repository.selectActivePeriod(periodId)
    }

    fun submitForApproval(onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.submitRunForApproval(snap))
        }
    }

    fun approveRun(onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.approveRun(snap))
        }
    }

    fun sendBackRun(reason: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.sendBackRun(snap, reason))
        }
    }

    fun finalizeAndLock(confirmed: Boolean, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.finalizeAndLockRun(snap, confirmed))
        }
    }

    fun markPeriodPaid(periodId: String, batchRef: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.markPeriodPaid(snap, periodId, batchRef))
        }
    }

    fun addArrears(
        employeeId: String,
        periodLabel: String,
        amount: String,
        reason: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.addArrearsAdjustment(snap, employeeId, periodLabel, amount, reason))
        }
    }

    fun approveArrears(arrearsId: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.approveArrearsAdjustment(snap, arrearsId))
        }
    }

    fun submitPayQuestion(
        periodLabel: String,
        issueTitle: String,
        explanation: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.submitPayQuestion(snap, periodLabel, issueTitle, explanation))
        }
    }

    fun replyToPayQuestion(queryId: String, reply: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.replyToPayQuestion(snap, queryId, reply))
        }
    }

    fun updateUserRole(userId: String, role: UserRole, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.updateUserRole(snap, userId, role))
        }
    }

    fun inviteUser(staffId: String, role: UserRole, tempPassword: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.inviteUser(snap, staffId, role, tempPassword))
        }
    }

    fun revokeDevice(userId: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.revokeDevice(snap, userId))
        }
    }

    fun restoreDevice(userId: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.restoreDevice(snap, userId))
        }
    }

    fun savePayrollSettings(
        roundingMode: RoundingModeSetting,
        preparerMayApprove: Boolean,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.savePayrollSettings(snap, roundingMode, preparerMayApprove))
        }
    }

    fun exportPayslipPdf(context: Context, payslip: PayslipRecord, share: Boolean, onDone: (String) -> Unit) {
        val snap = snapshot.value ?: return
        val includePaise = snap.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
        viewModelScope.launch {
            PayslipPdfGenerator.generatePayslipPdf(context, payslip, includePaise)
                .onSuccess { file ->
                    repository.recordExportAudit(
                        snap,
                        if (share) "Shared payslip PDF (${payslip.employeeId})" else "Downloaded payslip PDF (${payslip.employeeId})",
                        payslip.id
                    )
                    PayslipPdfGenerator.shareFile(context, file, "application/pdf", "Payslip ${payslip.periodLabel}")
                    onDone("Payslip PDF ready (${file.name}).")
                }
                .onFailure {
                    onDone(it.message ?: "Failed to generate PDF.")
                }
        }
    }

    fun exportPayrollReportCsv(context: Context, onDone: (String) -> Unit) {
        val snap = snapshot.value ?: return
        val includePaise = snap.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
        viewModelScope.launch {
            PayslipPdfGenerator.exportPayrollCsv(context, snap.activeSummary, includePaise)
                .onSuccess { file ->
                    repository.recordExportAudit(snap, "Exported payroll report CSV", snap.activePeriod.periodId)
                    PayslipPdfGenerator.shareFile(context, file, "text/csv", "Payroll Report ${snap.activePeriod.label}")
                    onDone("Report prepared (${file.name}).")
                }
                .onFailure {
                    onDone(it.message ?: "Could not export report.")
                }
        }
    }

    fun toggleAppLock(enabled: Boolean) {
        viewModelScope.launch { repository.updatePreferences { it.copy(appLockEnabled = enabled) } }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.updatePreferences { it.copy(darkThemeEnabled = enabled) } }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { repository.updatePreferences { it.copy(languageCode = code) } }
    }

    fun toggleOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences {
                it.copy(
                    offlineModeSimulated = enabled,
                    syncStatusName = if (enabled) SyncStatus.OFFLINE.name else SyncStatus.SYNCED.name
                )
            }
        }
    }

    fun updateNotificationPref(blockers: Boolean? = null, approvals: Boolean? = null, payslips: Boolean? = null) {
        viewModelScope.launch {
            repository.updatePreferences {
                it.copy(
                    notifyBlockers = blockers ?: it.notifyBlockers,
                    notifyApprovals = approvals ?: it.notifyApprovals,
                    notifyPayslips = payslips ?: it.notifyPayslips
                )
            }
        }
    }

    fun retrySync() {
        viewModelScope.launch { repository.triggerSyncNow() }
    }

    fun markAllNoticesRead() {
        viewModelScope.launch { repository.markAllNoticesRead() }
    }

    fun submitAttendanceCorrection(
        dateIso: String,
        dateLabel: String,
        requestedState: AttendanceDayState,
        reason: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.submitAttendanceCorrection(snap, dateIso, dateLabel, requestedState, reason))
        }
    }

    fun resolveAttendanceCorrection(
        requestId: String,
        accept: Boolean,
        reviewerNote: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.resolveAttendanceCorrection(snap, requestId, accept, reviewerNote))
        }
    }

    fun setEmployeeReviewStatus(
        employeeId: String,
        reviewed: Boolean,
        comment: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.setEmployeeReviewStatus(snap, employeeId, reviewed, comment))
        }
    }

    fun markAllReadyReviewed(onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.markAllReadyReviewed(snap))
        }
    }

    fun logSensitiveReveal(employeeId: String, password: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.logSensitiveReveal(snap, employeeId, password))
        }
    }

    fun archiveOrReactivateEmployee(
        employeeId: String,
        archive: Boolean,
        reason: String,
        password: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.archiveOrReactivateEmployee(snap, employeeId, archive, reason, password))
        }
    }

    fun saveDepartmentMeta(
        code: String,
        name: String,
        kind: String,
        parentDepartment: String,
        description: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.saveDepartmentMeta(snap, code, name, kind, parentDepartment, description))
        }
    }

    fun toggleDepartmentMetaActive(code: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.toggleDepartmentMetaActive(snap, code))
        }
    }

    fun publishNotice(
        title: String,
        message: String,
        priority: NoticePriority,
        targetRoute: String,
        requiresAck: Boolean,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.publishNotice(snap, title, message, priority, targetRoute, requiresAck))
        }
    }

    fun exportCustomReport(
        context: Context,
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        format: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            PayslipPdfGenerator.exportCustomTable(context, title, headers, rows, format)
                .onSuccess { file ->
                    val mime = if (format.equals("PDF", ignoreCase = true)) "application/pdf" else "text/csv"
                    val res = repository.recordExportHistory(snap, title, format, rows.size, file.absolutePath)
                    PayslipPdfGenerator.shareFile(context, file, mime, title)
                    onResult(res)
                }
                .onFailure {
                    onResult(ActionResult.Failure(it.message ?: "Export failed."))
                }
        }
    }

    fun submitMyPayQuestion(
        periodLabel: String,
        issueTitle: String,
        explanation: String,
        onResult: (ActionResult) -> Unit
    ) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.submitMyPayQuestion(snap, periodLabel, issueTitle, explanation))
        }
    }

    fun disputeRecognition(recognitionId: String, reason: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.disputeRecognition(snap, recognitionId, reason))
        }
    }

    fun acknowledgeNotice(noticeId: String, onResult: (ActionResult) -> Unit) {
        val snap = snapshot.value ?: return
        viewModelScope.launch {
            onResult(repository.acknowledgeNotice(snap, noticeId))
        }
    }

    companion object {
        fun factory(repository: PayrollRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MainViewModel(repository) as T
            }
    }
}
