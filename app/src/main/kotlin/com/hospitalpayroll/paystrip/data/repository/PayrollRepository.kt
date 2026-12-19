package com.hospitalpayroll.paystrip.data.repository

import android.content.Context
import android.net.Uri
import com.hospitalpayroll.paystrip.data.db.*
import com.hospitalpayroll.paystrip.data.importexport.DelimitedFileParser
import com.hospitalpayroll.paystrip.data.importexport.ParsedSpreadsheet
import com.hospitalpayroll.paystrip.data.security.KeystoreCryptoHelper
import com.hospitalpayroll.paystrip.data.security.PasswordHasher
import com.hospitalpayroll.paystrip.data.sync.SyncWorker
import com.hospitalpayroll.paystrip.domain.engine.*
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import io.realm.kotlin.Realm
import io.realm.kotlin.UpdatePolicy
import io.realm.kotlin.ext.query
import io.realm.kotlin.query.Sort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class AppPreferencesState(
    val appLockEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = false,
    val languageCode: String = "en",
    val notifyBlockers: Boolean = true,
    val notifyApprovals: Boolean = true,
    val notifyPayslips: Boolean = true,
    val offlineModeSimulated: Boolean = false,
    val pendingSyncCount: Int = 0,
    val syncStatusName: String = SyncStatus.SYNCED.name
)

data class ImportBatchSummary(
    val batchId: String,
    val fileName: String,
    val periodId: String,
    val acceptedCount: Int,
    val warningCount: Int,
    val rejectedCount: Int,
    val uploadedBy: String,
    val uploadedAtLabel: String
)

data class PayrollAppSnapshot(
    val currentUser: UserAccount?,
    val deviceId: String,
    val employees: List<EmployeePayrollProfile>,
    val revisions: List<SalaryRevision>,
    val periods: List<PayPeriod>,
    val activePeriod: PayPeriod,
    val activeRun: PayrollRunRecord,
    val activeSummary: PayrollRunCalculationSummary,
    val novemberPayslips: List<PayslipRecord>,
    val allPayslips: List<PayslipRecord>,
    val arrears: List<ArrearsAdjustment>,
    val payQuestions: List<PayrollQueryRecord>,
    val users: List<UserAccount>,
    val auditEvents: List<AuditEventRecord>,
    val notices: List<AppNoticeRecord>,
    val rules: ComplianceRuleSet,
    val preferences: AppPreferencesState,
    val committedImportHashes: Set<String>,
    val importBatches: List<ImportBatchSummary>,
    val attendanceDays: List<AttendanceDayRecord> = emptyList(),
    val attendanceCorrections: List<AttendanceCorrectionRequest> = emptyList(),
    val employeeReviews: List<EmployeeReviewRecord> = emptyList(),
    val departmentMeta: List<DepartmentMetaRecord> = emptyList(),
    val exportHistory: List<ExportHistoryRecord> = emptyList(),
    val recognitions: List<RecognitionRecord> = emptyList()
)

sealed interface ActionResult {
    data class Success(val message: String) : ActionResult
    data class Failure(val message: String) : ActionResult
}

class PayrollRepository(
    private val context: Context,
    private val realm: Realm,
    private val crypto: KeystoreCryptoHelper
) {
    private val activePeriodIdFlow = MutableStateFlow("2026-12")
    private val currentUserIdFlow = MutableStateFlow<String?>(null)
    private val timeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")
    private val deviceId: String = crypto.getOrCreateDeviceId()

    suspend fun initialize() {
        PayStripRealmDb.ensureSeeded(realm)
        val restored = crypto.restoreSession()
        if (restored != null) {
            currentUserIdFlow.value = restored.first
        }
    }

    val snapshotFlow: Flow<PayrollAppSnapshot> = combine(
        realm.query<EmployeeRealm>().sort("employeeId", Sort.ASCENDING).asFlow().map { it.list },
        realm.query<SalaryRevisionRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list },
        realm.query<PayPeriodRealm>().sort("periodId", Sort.DESCENDING).asFlow().map { it.list },
        realm.query<PayrollRunRealm>().sort("periodId", Sort.DESCENDING).asFlow().map { it.list },
        realm.query<PayrollInputRealm>().asFlow().map { it.list }
    ) { empEntities, revEntities, periodEntities, runEntities, inputEntities ->
        CoreDbBundle(empEntities, revEntities, periodEntities, runEntities, inputEntities)
    }.combine(
        combine(
            realm.query<PayslipRealm>().sort("periodId", Sort.DESCENDING).asFlow().map { it.list },
            realm.query<ArrearsRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list },
            realm.query<PayQuestionRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list },
            realm.query<UserAccountRealm>().sort("userId", Sort.ASCENDING).asFlow().map { it.list },
            realm.query<AuditEventRealm>().sort("sortOrder", Sort.DESCENDING).asFlow().map { it.list }
        ) { slips, arr, questions, users, audits ->
            SecondaryDbBundle(slips, arr, questions, users, audits)
        }
    ) { core, secondary -> core to secondary }
        .combine(
            combine(
                combine(
                    realm.query<NoticeRealm>().asFlow().map { it.list },
                    realm.query<ComplianceRuleRealm>().asFlow().map { it.list.firstOrNull() },
                    realm.query<AppPreferencesRealm>("id == 1").asFlow().map { it.list.firstOrNull() },
                    realm.query<ImportBatchRealm>().sort("uploadedAtIso", Sort.DESCENDING).asFlow().map { it.list },
                    combine(activePeriodIdFlow, currentUserIdFlow) { pid, uid -> pid to uid }
                ) { notices, rules, prefs, batches, ids ->
                    TertiaryDbBundle(notices, rules, prefs, batches, ids.first, ids.second)
                },
                combine(
                    realm.query<AttendanceDayRealm>().asFlow().map { it.list },
                    realm.query<AttendanceCorrectionRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list },
                    realm.query<EmployeeReviewRealm>().asFlow().map { it.list },
                    realm.query<DepartmentMetaRealm>().sort("code", Sort.ASCENDING).asFlow().map { it.list },
                    combine(
                        realm.query<ExportHistoryRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list },
                        realm.query<RecognitionRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list }
                    ) { exps, recs -> exps to recs }
                ) { days, corrs, revs, depts, expRecs ->
                    QuaternaryDbBundle(days, corrs, revs, depts, expRecs.first, expRecs.second)
                }
            ) { tert, quat -> tert to quat }
        ) { (core, sec), (tert, quat) ->
            val employees = core.employees.map { it.toDomain() }
            val empById = employees.associateBy { it.employeeId }
            val defaultAvatar = employees.firstOrNull()?.avatar ?: CityCareSeedData.employees.first().avatar

            val users = sec.users.map { u ->
                val emp = empById[u.staffId]
                val avatar = emp?.avatar ?: defaultAvatar
                UserAccount(
                    userId = u.userId,
                    staffId = u.staffId,
                    fullName = u.fullName,
                    role = UserRole.valueOf(u.roleName),
                    deviceLabel = u.deviceLabel,
                    sessionRevoked = u.sessionRevoked,
                    avatar = avatar,
                    email = u.email.ifBlank { emp?.email ?: "${u.staffId.lowercase()}@citycare.hospital" },
                    phone = u.phone.ifBlank { emp?.phone ?: "" },
                    photoPath = u.photoPath ?: emp?.photoPath,
                    barcodeCode = emp?.barcodeCode ?: "CC-${u.staffId}"
                )
            }

            val currentUser = tert.currentUserId?.let { uid ->
                users.firstOrNull { it.userId == uid && !it.sessionRevoked }
            }

            val periods = core.periods.map { it.toDomain() }
            val activePeriod = periods.firstOrNull { it.periodId == tert.activePeriodId }
                ?: periods.firstOrNull()
                ?: CityCareSeedData.decemberPeriod

            val runs = core.runs.map { it.toDomain() }
            val activeRun = runs.firstOrNull { it.periodId == activePeriod.periodId }
                ?: CityCareSeedData.decemberRun

            val rules = tert.rules?.toDomain() ?: CityCareSeedData.defaultRules
            val periodInputs = core.inputs
                .map { it.toDomain() }
                .filter { it.periodId == activePeriod.periodId }
                .associateBy { it.employeeId }

            val arrearsList = sec.arrears.map { a ->
                ArrearsAdjustment(
                    id = a.id,
                    employeeId = a.employeeId,
                    employeeName = a.employeeName,
                    belongsToPeriodLabel = a.belongsToPeriodLabel,
                    amount = BigDecimal(a.amountPlain),
                    reason = a.reason,
                    status = EmployeeReadiness.valueOf(a.statusName),
                    avatar = empById[a.employeeId]?.avatar ?: defaultAvatar
                )
            }

            val readyArrearsByEmp = arrearsList
                .filter { it.status == EmployeeReadiness.READY }
                .groupBy { it.employeeId }

            val summary = PayrollCalculationEngine.calculateRun(
                period = activePeriod,
                run = activeRun,
                employees = employees.filter { !it.archived },
                inputsByEmployeeId = periodInputs,
                approvedArrearsByEmployeeId = readyArrearsByEmp,
                rules = rules
            )

            val allPayslips = sec.payslips.map { it.toDomain() }
            val novPayslips = allPayslips.filter { it.periodId == "2026-11" }

            val questions = sec.payQuestions.map { q ->
                PayrollQueryRecord(
                    id = q.id,
                    employeeId = q.employeeId,
                    employeeName = q.employeeName,
                    periodLabel = q.periodLabel,
                    issueTitle = q.issueTitle,
                    explanation = q.explanation,
                    reply = q.reply,
                    answered = q.answered,
                    avatar = empById[q.employeeId]?.avatar ?: defaultAvatar
                )
            }

            val auditEvents = sec.auditEvents.map { e ->
                val matchingUser = users.firstOrNull { it.fullName == e.actorName }
                AuditEventRecord(
                    id = e.id,
                    actorName = e.actorName,
                    actionTitle = e.actionTitle,
                    timestampLabel = e.timestampLabel,
                    periodLabel = e.periodLabel,
                    referenceId = e.referenceId,
                    category = AuditCategory.valueOf(e.categoryName),
                    detailNote = e.detailNote,
                    avatar = matchingUser?.avatar ?: defaultAvatar
                )
            }

            val notices = tert.notices.map { n ->
                AppNoticeRecord(
                    id = n.id,
                    title = n.title,
                    subtitle = n.subtitle,
                    statusTag = n.statusTag,
                    isActionNeeded = n.isActionNeeded,
                    isRead = n.isRead,
                    targetRoute = n.targetRoute
                )
            }

            val prefEntity = tert.preferences
            val prefState = if (prefEntity != null) {
                AppPreferencesState(
                    appLockEnabled = prefEntity.appLockEnabled,
                    darkThemeEnabled = prefEntity.darkThemeEnabled,
                    languageCode = prefEntity.languageCode,
                    notifyBlockers = prefEntity.notifyBlockers,
                    notifyApprovals = prefEntity.notifyApprovals,
                    notifyPayslips = prefEntity.notifyPayslips,
                    offlineModeSimulated = prefEntity.offlineModeSimulated,
                    pendingSyncCount = prefEntity.pendingSyncCount,
                    syncStatusName = prefEntity.syncStatusName
                )
            } else {
                AppPreferencesState()
            }

            val batches = tert.batches.map { b ->
                val ts = runCatching { LocalDateTime.parse(b.uploadedAtIso).format(timeFormatter) }.getOrDefault(b.uploadedAtIso)
                ImportBatchSummary(
                    batchId = b.batchId,
                    fileName = b.fileName,
                    periodId = b.periodId,
                    acceptedCount = b.acceptedCount,
                    warningCount = b.warningCount,
                    rejectedCount = b.rejectedCount,
                    uploadedBy = b.uploadedBy,
                    uploadedAtLabel = ts
                )
            }

            PayrollAppSnapshot(
                currentUser = currentUser,
                deviceId = deviceId,
                employees = employees,
                revisions = core.revisions.map { it.toDomain() },
                periods = periods,
                activePeriod = activePeriod,
                activeRun = activeRun,
                activeSummary = summary,
                novemberPayslips = novPayslips,
                allPayslips = allPayslips,
                arrears = arrearsList,
                payQuestions = questions,
                users = users,
                auditEvents = auditEvents,
                notices = tert.notices.map { n ->
                    AppNoticeRecord(
                        id = n.id,
                        title = n.title,
                        subtitle = n.subtitle,
                        statusTag = n.statusTag,
                        isActionNeeded = n.isActionNeeded,
                        isRead = n.isRead,
                        targetRoute = n.targetRoute,
                        priority = runCatching { NoticePriority.valueOf(n.priorityName) }.getOrDefault(NoticePriority.NORMAL),
                        requiresAck = n.requiresAck,
                        acknowledged = n.acknowledged
                    )
                },
                rules = rules,
                preferences = prefState,
                committedImportHashes = tert.batches.map { it.contentHash }.toSet(),
                importBatches = batches,
                attendanceDays = quat.attendanceDays.map { it.toDomain() },
                attendanceCorrections = quat.attendanceCorrections.map { it.toDomain() },
                employeeReviews = quat.employeeReviews.map { it.toDomain() },
                departmentMeta = quat.departmentMeta.map { it.toDomain() },
                exportHistory = quat.exportHistory.map { it.toDomain() },
                recognitions = quat.recognitions.map { it.toDomain() }
            )
        }

    suspend fun signIn(staffIdInput: String, password: String): ActionResult {
        val cleanId = staffIdInput.trim().uppercase()
        if (cleanId.isEmpty() || password.isEmpty()) {
            return ActionResult.Failure("Enter your staff ID and password.")
        }
        val user = realm.query<UserAccountRealm>("staffId == $0", cleanId).first().find()
            ?: return ActionResult.Failure("No account found for $cleanId. Activate your account or check your Staff ID.")

        if (user.sessionRevoked) {
            return ActionResult.Failure("This device session was revoked by an administrator. Ask Admin to restore access.")
        }
        if (user.failedAttempts >= 5) {
            return ActionResult.Failure("Account temporarily locked after repeated failed sign-ins. Ask an administrator or reset password.")
        }

        val valid = PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)
        if (!valid) {
            val attempts = user.failedAttempts + 1
            realm.write {
                findLatest(user)?.failedAttempts = attempts
            }
            if (attempts >= 3) {
                recordAudit(
                    actorName = user.fullName,
                    actionTitle = "$attempts failed sign-ins for $cleanId",
                    periodLabel = "Security",
                    referenceId = "SEC-${(1000..9999).random()}",
                    category = AuditCategory.ACCESS,
                    detailNote = "Device $deviceId"
                )
            }
            return ActionResult.Failure("Incorrect staff ID or password.")
        }

        val role = UserRole.valueOf(user.roleName)
        realm.write {
            findLatest(user)?.apply {
                failedAttempts = 0
                deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
            }
        }
        crypto.saveSession(user.userId, role)
        currentUserIdFlow.value = user.userId
        recordAudit(
            actorName = user.fullName,
            actionTitle = "Signed in (${role.label})",
            periodLabel = "System",
            referenceId = user.staffId,
            category = AuditCategory.ACCESS,
            detailNote = "Signed in on device $deviceId"
        )
        return ActionResult.Success(role.name)
    }

    suspend fun activateStaffAccount(staffIdInput: String, password: String): ActionResult {
        val cleanId = staffIdInput.trim().uppercase()
        if (cleanId.isEmpty()) return ActionResult.Failure("Enter your Staff ID (e.g. HSP-1002).")
        val strengthError = PasswordHasher.validateNewPasswordStrength(password)
        if (strengthError != null) return ActionResult.Failure(strengthError)

        val emp = realm.query<EmployeeRealm>("employeeId == $0", cleanId).first().find()
            ?: return ActionResult.Failure("Staff ID $cleanId is not in the hospital payroll register.")

        val existingUser = realm.query<UserAccountRealm>("staffId == $0", cleanId).first().find()
        if (existingUser != null) {
            return ActionResult.Failure("Account for $cleanId is already active. Please sign in.")
        }

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(password, salt)
        val uid = "USR-${cleanId.takeLast(4)}-${(10..99).random()}"
        realm.write {
            copyToRealm(UserAccountRealm().apply {
                userId = uid
                staffId = cleanId
                fullName = emp.fullName
                roleName = UserRole.EMPLOYEE.name
                deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                sessionRevoked = false
                email = emp.email
                phone = emp.phone
                photoPath = emp.photoPath
                passwordSalt = salt
                passwordHash = hash
                failedAttempts = 0
            }, UpdatePolicy.ALL)
        }
        crypto.saveSession(uid, UserRole.EMPLOYEE)
        currentUserIdFlow.value = uid
        recordAudit(
            actorName = emp.fullName,
            actionTitle = "Activated employee account $cleanId",
            periodLabel = "System",
            referenceId = uid,
            category = AuditCategory.ACCESS,
            detailNote = "Self-activated on device $deviceId"
        )
        return ActionResult.Success(UserRole.EMPLOYEE.name)
    }

    suspend fun verifyCurrentUserPassword(password: String): Boolean {
        val uid = currentUserIdFlow.value ?: return false
        val user = realm.query<UserAccountRealm>("userId == $0", uid).first().find() ?: return false
        return PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)
    }

    suspend fun changePassword(currentPassword: String, newPassword: String, repeatPassword: String): ActionResult {
        val uid = currentUserIdFlow.value ?: return ActionResult.Failure("Session expired.")
        val user = realm.query<UserAccountRealm>("userId == $0", uid).first().find()
            ?: return ActionResult.Failure("User not found.")

        if (!PasswordHasher.verify(currentPassword, user.passwordSalt, user.passwordHash)) {
            return ActionResult.Failure("Current password is incorrect.")
        }
        val strengthError = PasswordHasher.validateNewPasswordStrength(newPassword)
        if (strengthError != null) return ActionResult.Failure(strengthError)
        if (newPassword != repeatPassword) return ActionResult.Failure("The new passwords do not match.")

        val newSalt = PasswordHasher.generateSalt()
        val newHash = PasswordHasher.hashPassword(newPassword, newSalt)
        realm.write {
            findLatest(user)?.apply {
                passwordSalt = newSalt
                passwordHash = newHash
                failedAttempts = 0
            }
        }
        recordAudit(
            actorName = user.fullName,
            actionTitle = "Changed account password",
            periodLabel = "Security",
            referenceId = user.staffId,
            category = AuditCategory.ACCESS,
            detailNote = "Password updated via PBKDF2-HMAC-SHA256"
        )
        return ActionResult.Success("Password updated securely.")
    }

    suspend fun updateOwnProfile(
        snapshot: PayrollAppSnapshot,
        fullName: String,
        email: String,
        phone: String,
        pickedImageUri: Uri? = null,
        clearPhoto: Boolean = false
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val trimmedName = fullName.trim()
        val trimmedEmail = email.trim()
        val trimmedPhone = phone.trim()
        if (trimmedName.isEmpty()) return ActionResult.Failure("Name cannot be blank.")
        if (trimmedEmail.isNotEmpty() && !trimmedEmail.contains("@")) {
            return ActionResult.Failure("Enter a valid email address.")
        }

        var savedPhotoPath: String? = if (clearPhoto) null else actor.photoPath
        if (pickedImageUri != null) {
            savedPhotoPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "avatars").apply { mkdirs() }
                    val dest = File(dir, "${actor.staffId}_${System.currentTimeMillis()}.jpg")
                    context.contentResolver.openInputStream(pickedImageUri)?.use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    }
                    dest.absolutePath
                }.getOrNull()
            } ?: return ActionResult.Failure("Could not save selected photo.")
        }

        val userObj = realm.query<UserAccountRealm>("userId == $0", actor.userId).first().find()
        val empObj = realm.query<EmployeeRealm>("employeeId == $0", actor.staffId).first().find()

        realm.write {
            userObj?.let { findLatest(it) }?.apply {
                this.fullName = trimmedName
                this.email = trimmedEmail
                this.phone = trimmedPhone
                this.photoPath = savedPhotoPath
            }
            empObj?.let { findLatest(it) }?.apply {
                this.fullName = trimmedName
                this.firstName = trimmedName.split(" ").first()
                this.email = trimmedEmail
                this.phone = trimmedPhone
                this.photoPath = savedPhotoPath
            }
        }

        recordAudit(
            actorName = trimmedName,
            actionTitle = "Updated own profile & identity",
            periodLabel = "Account",
            referenceId = actor.staffId,
            category = AuditCategory.ACCESS,
            detailNote = if (pickedImageUri != null) "Updated profile photo and contact details" else "Updated contact details"
        )
        return ActionResult.Success("Profile updated.")
    }

    fun signOut() {
        crypto.clearSession()
        currentUserIdFlow.value = null
    }

    suspend fun saveManualOrAttendanceInput(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        payableDaysRaw: String,
        paidLeaveDaysRaw: String,
        unpaidLeaveDaysRaw: String,
        overtimeHoursRaw: String,
        extraAllowanceRaw: String,
        extraDeductionRaw: String,
        reasonNote: String,
        sourceMethod: InputSourceMethod
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired. Sign in again.")
        val perm = if (sourceMethod == InputSourceMethod.BUILT_IN_INPUT) {
            Permission.EDIT_ATTENDANCE_INPUTS
        } else {
            Permission.ENTER_MANUAL_INPUTS
        }
        runCatching { RolePermissionPolicy.requirePermission(actor.role, perm, "save payroll input") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        PayrollLifecycleStateMachine.ensureEditable(snapshot.activeRun)?.let {
            return ActionResult.Failure(it)
        }

        val validation = InputValidationEngine.validateManualOrAttendanceInput(
            payableDaysRaw = payableDaysRaw,
            paidLeaveDaysRaw = paidLeaveDaysRaw,
            unpaidLeaveDaysRaw = unpaidLeaveDaysRaw,
            overtimeHoursRaw = overtimeHoursRaw,
            extraAllowanceRaw = extraAllowanceRaw,
            extraDeductionRaw = extraDeductionRaw,
            period = snapshot.activePeriod
        )
        if (validation is ValidationResult.Invalid) {
            return ActionResult.Failure(validation.message)
        }

        val days = payableDaysRaw.trim().toInt()
        val paidLeave = paidLeaveDaysRaw.trim().toIntOrNull() ?: 0
        val unpaidLeave = unpaidLeaveDaysRaw.trim().toIntOrNull() ?: 0
        val ot = overtimeHoursRaw.trim().toIntOrNull() ?: 0
        val allowance = MoneyFormatter.ofString(extraAllowanceRaw) ?: MoneyFormatter.ZERO
        val deduction = MoneyFormatter.ofString(extraDeductionRaw) ?: MoneyFormatter.ZERO
        val refPrefix = if (sourceMethod == InputSourceMethod.BUILT_IN_INPUT) "ATT" else "MAN"
        val ref = "$refPrefix-${(1200..1999).random()}"

        val input = PayrollInput(
            id = "INP-${snapshot.activePeriod.periodId}-$employeeId",
            employeeId = employeeId,
            periodId = snapshot.activePeriod.periodId,
            payableDays = days,
            paidLeaveDays = paidLeave,
            unpaidLeaveDays = unpaidLeave,
            overtimeHours = ot,
            extraAllowance = allowance,
            extraDeduction = deduction,
            sourceMethod = sourceMethod,
            sourceRef = ref,
            reasonNote = reasonNote.ifBlank { "Inputs complete" },
            createdBy = actor.fullName,
            createdAt = LocalDateTime.now(),
            status = InputStatus.SUBMITTED,
            overtimeRequiresApproval = false,
            unpaidLeaveRequiresApproval = false,
            importHasWarning = false
        )
        realm.write {
            copyToRealm(PayrollInputRealm.fromDomain(input), UpdatePolicy.ALL)
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Saved ${sourceMethod.displayName.lowercase()} for $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = ref,
            category = AuditCategory.PAYROLL,
            detailNote = "$days payable days, $paidLeave paid leave, $unpaidLeave unpaid leave, $ot OT hrs"
        )
        return ActionResult.Success("Saved to the ${snapshot.activePeriod.label} draft as $ref.")
    }

    fun buildImportPreview(
        snapshot: PayrollAppSnapshot,
        spreadsheet: ParsedSpreadsheet,
        empCol: Int,
        daysCol: Int,
        otCol: Int,
        leaveCol: Int?
    ): ImportBatchPreview {
        val batchId = "IMP-${snapshot.activePeriod.periodId}-${(100..999).random()}"
        val mapped = DelimitedFileParser.mapRows(spreadsheet, empCol, daysCol, otCol, leaveCol)
        return InputValidationEngine.validateImportBatch(
            batchId = batchId,
            fileName = spreadsheet.fileName,
            contentHash = spreadsheet.contentHash,
            headers = spreadsheet.headers,
            rawRows = mapped,
            employeesById = snapshot.employees.associateBy { it.employeeId },
            period = snapshot.activePeriod,
            committedHashes = snapshot.committedImportHashes,
            overtimeWarningThreshold = snapshot.rules.overtimeWarningThresholdHours
        )
    }

    suspend fun commitImportBatch(
        snapshot: PayrollAppSnapshot,
        preview: ImportBatchPreview
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.IMPORT_FILES, "import file") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        PayrollLifecycleStateMachine.ensureEditable(snapshot.activeRun)?.let {
            return ActionResult.Failure(it)
        }
        if (preview.duplicateBatchDetected) {
            return ActionResult.Failure("This exact file was already imported. Re-importing is blocked to prevent duplicates.")
        }
        val acceptedRows = preview.rows.filter { it.verdict != ImportRowVerdict.REJECTED }
        if (acceptedRows.isEmpty()) {
            return ActionResult.Failure("No valid rows to import. Choose another file.")
        }

        val inputs = acceptedRows.map { row ->
            PayrollInput(
                id = "INP-${snapshot.activePeriod.periodId}-${row.employeeId}",
                employeeId = row.employeeId,
                periodId = snapshot.activePeriod.periodId,
                payableDays = row.payableDays,
                paidLeaveDays = 0,
                unpaidLeaveDays = row.unpaidLeaveDays,
                overtimeHours = row.overtimeHours,
                extraAllowance = MoneyFormatter.ZERO,
                extraDeduction = MoneyFormatter.ZERO,
                sourceMethod = InputSourceMethod.IMPORT,
                sourceRef = preview.batchId,
                reasonNote = row.message,
                createdBy = actor.fullName,
                createdAt = LocalDateTime.now(),
                status = InputStatus.SUBMITTED,
                overtimeRequiresApproval = false,
                unpaidLeaveRequiresApproval = false,
                importHasWarning = row.verdict == ImportRowVerdict.WARNING
            )
        }
        realm.write {
            inputs.forEach { copyToRealm(PayrollInputRealm.fromDomain(it), UpdatePolicy.ALL) }
            copyToRealm(ImportBatchRealm().apply {
                batchId = preview.batchId
                fileName = preview.fileName
                contentHash = preview.contentHash
                periodId = snapshot.activePeriod.periodId
                acceptedCount = preview.acceptedCount
                warningCount = preview.warningCount
                rejectedCount = preview.rejectedCount
                uploadedBy = actor.fullName
                uploadedAtIso = LocalDateTime.now().toString()
            }, UpdatePolicy.ALL)
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Imported ${acceptedRows.size} input rows",
            periodLabel = snapshot.activePeriod.label,
            referenceId = preview.batchId,
            category = AuditCategory.PAYROLL,
            detailNote = "${preview.fileName}: ${preview.acceptedCount} accepted, ${preview.warningCount} warning, ${preview.rejectedCount} rejected"
        )
        return ActionResult.Success(
            "${acceptedRows.size} rows added to the draft. Batch ${preview.batchId}. ${preview.rejectedCount} rejected row(s) excluded."
        )
    }

    suspend fun addEmployee(
        snapshot: PayrollAppSnapshot,
        fullName: String,
        employeeId: String,
        email: String,
        phone: String,
        department: Department,
        designation: String,
        category: EmploymentCategory,
        bankLast4: String,
        panRaw: String,
        basicSalaryRaw: String,
        allowancesRaw: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.EDIT_EMPLOYEE_PAYROLL, "add employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val check = InputValidationEngine.validateNewEmployee(
            fullName = fullName,
            employeeId = employeeId,
            basicSalaryRaw = basicSalaryRaw,
            existingEmployeeIds = snapshot.employees.map { it.employeeId }.toSet()
        )
        if (check is ValidationResult.Invalid) return ActionResult.Failure(check.message)

        val normId = employeeId.trim().uppercase()
        val basic = MoneyFormatter.ofString(basicSalaryRaw)!!
        val allow = MoneyFormatter.ofString(allowancesRaw) ?: MoneyFormatter.ZERO
        if (allow < BigDecimal.ZERO) return ActionResult.Failure("Allowances cannot be negative.")
        val cleanBank = bankLast4.filter { it.isDigit() }
        val hasBank = cleanBank.length == 4
        val maskedBank = if (hasBank) "•••• $cleanBank" else "Missing"
        val cleanPan = panRaw.trim().uppercase()
        val maskedPan = if (cleanPan.length >= 4) "•••••${cleanPan.takeLast(4)}" else "•••••901A"

        val templateAvatar = snapshot.employees.firstOrNull { it.department == department }?.avatar
            ?: snapshot.employees.first().avatar

        val newEmp = EmployeePayrollProfile(
            employeeId = normId,
            fullName = fullName.trim(),
            firstName = fullName.trim().split(" ").first(),
            department = department,
            designation = designation.ifBlank { "Staff" },
            category = category,
            email = email.ifBlank { "${normId.lowercase()}@citycare.hospital" },
            phone = phone.ifBlank { "+91 98250 10${normId.takeLast(2)}" },
            barcodeCode = "CC-$normId",
            maskedBankAccount = maskedBank,
            hasBankAccount = hasBank,
            bankChangedNotice = null,
            maskedPan = maskedPan,
            basicSalary = basic,
            allowances = allow,
            effectiveFrom = LocalDate.now(),
            avatar = templateAvatar
        )
        realm.write {
            copyToRealm(EmployeeRealm.fromDomain(newEmp), UpdatePolicy.ALL)
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Added payroll employee $normId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = normId,
            category = AuditCategory.PAYROLL,
            detailNote = "${newEmp.fullName}, ${department.displayName}"
        )
        return ActionResult.Success("Employee ${newEmp.fullName} ($normId) saved with code ${newEmp.barcodeCode}.")
    }

    suspend fun updateEmployeeProfile(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        fullName: String,
        email: String,
        phone: String,
        department: Department,
        designation: String,
        category: EmploymentCategory
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.EDIT_EMPLOYEE_PAYROLL, "edit employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (fullName.trim().isEmpty()) return ActionResult.Failure("Full name is required.")

        val emp = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")

        realm.write {
            findLatest(emp)?.apply {
                this.fullName = fullName.trim()
                this.firstName = fullName.trim().split(" ").first()
                this.email = email.trim()
                this.phone = phone.trim()
                this.departmentName = department.name
                this.designation = designation.trim().ifEmpty { "Staff" }
                this.categoryName = category.name
            }
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Updated payroll record for $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.PAYROLL,
            detailNote = "${fullName.trim()}, ${department.displayName}"
        )
        return ActionResult.Success("Updated payroll record for $employeeId.")
    }

    suspend fun fixEmployeeBankAccount(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        last4Digits: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.EDIT_EMPLOYEE_PAYROLL, "update bank") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val clean = last4Digits.filter { it.isDigit() }
        if (clean.length != 4) return ActionResult.Failure("Enter the last 4 digits of the bank account.")
        val emp = snapshot.employees.firstOrNull { it.employeeId == employeeId }
            ?: return ActionResult.Failure("Employee not found.")
        val updated = emp.copy(
            maskedBankAccount = "•••• $clean",
            hasBankAccount = true,
            bankChangedNotice = "Bank details updated"
        )
        realm.write {
            copyToRealm(EmployeeRealm.fromDomain(updated), UpdatePolicy.ALL)
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Updated bank details for $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.PAYROLL,
            detailNote = "Masked account •••• $clean"
        )
        return ActionResult.Success("Bank account updated for ${emp.fullName}.")
    }

    suspend fun reviseSalaryComponent(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        componentName: String,
        componentType: ComponentType,
        calculationBasis: CalculationBasis,
        newAmountRaw: String,
        effectiveFrom: LocalDate?
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.EDIT_SALARY_STRUCTURES, "revise salary") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val check = InputValidationEngine.validateSalaryRevision(newAmountRaw, effectiveFrom)
        if (check is ValidationResult.Invalid) return ActionResult.Failure(check.message)

        val emp = snapshot.employees.firstOrNull { it.employeeId == employeeId }
            ?: return ActionResult.Failure("Employee not found.")
        val amt = MoneyFormatter.ofString(newAmountRaw)!!
        val isBasic = componentName.equals("Basic", ignoreCase = true)
        val prev = if (isBasic) emp.basicSalary else emp.allowances

        val updatedEmp = emp.copy(
            basicSalary = if (isBasic) amt else emp.basicSalary,
            allowances = if (!isBasic) amt else emp.allowances,
            effectiveFrom = effectiveFrom!!,
            hasMissingEffectiveDateRevision = false,
            proposedRevisionAmount = null
        )
        val revId = "REV-$employeeId-${System.currentTimeMillis() % 10000}"
        realm.write {
            copyToRealm(EmployeeRealm.fromDomain(updatedEmp), UpdatePolicy.ALL)
            copyToRealm(
                SalaryRevisionRealm.fromDomain(
                    SalaryRevision(
                        id = revId,
                        employeeId = employeeId,
                        componentName = componentName,
                        componentType = componentType,
                        calculationBasis = calculationBasis,
                        previousAmount = prev,
                        newAmount = amt,
                        effectiveFrom = effectiveFrom,
                        reason = "Salary structure revision",
                        approved = true
                    )
                ),
                UpdatePolicy.ALL
            )
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Revised $componentName for $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = revId,
            category = AuditCategory.PAYROLL,
            detailNote = "Effective $effectiveFrom"
        )
        return ActionResult.Success("Revision saved with effective date $effectiveFrom.")
    }

    suspend fun approvePendingExceptionInput(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        proposedNote: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.REVIEW_EXCEPTIONS, "resolve exception") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        PayrollLifecycleStateMachine.ensureEditable(snapshot.activeRun)?.let {
            return ActionResult.Failure(it)
        }
        val existing = realm.query<PayrollInputRealm>(
            "periodId == $0 AND employeeId == $1",
            snapshot.activePeriod.periodId,
            employeeId
        ).first().find()?.toDomain()
            ?: return ActionResult.Failure("No pending input record found for $employeeId.")

        val updated = existing.copy(
            payableDays = existing.payableDays ?: snapshot.activePeriod.totalDays,
            overtimeRequiresApproval = false,
            unpaidLeaveRequiresApproval = false,
            importHasWarning = false,
            reasonNote = proposedNote.ifBlank { "Reviewed and cleared" },
            status = InputStatus.APPROVED
        )
        realm.write {
            copyToRealm(PayrollInputRealm.fromDomain(updated), UpdatePolicy.ALL)
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Cleared exception for $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = "EX-2612",
            category = AuditCategory.PAYROLL,
            detailNote = proposedNote.ifBlank { "Approved pending input" }
        )
        return ActionResult.Success("Exception cleared for $employeeId.")
    }

    suspend fun createNewPayrollRun(snapshot: PayrollAppSnapshot, periodChoice: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.CALCULATE_PAYROLL, "create run") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        if (periodChoice == "dup" || snapshot.periods.any { it.periodId == "2027-01" && periodChoice == "2027-01" }) {
            val label = if (periodChoice == "dup") "December 2026" else "January 2027"
            return ActionResult.Failure("A $label run already exists. Open it from Payroll.")
        }

        val jan = CityCareSeedData.januaryPeriod
        realm.write {
            copyToRealm(PayPeriodRealm.fromDomain(jan), UpdatePolicy.ALL)
            copyToRealm(
                PayrollRunRealm.fromDomain(
                    PayrollRunRecord(
                        runId = "RUN-2027-01",
                        periodId = jan.periodId,
                        state = PayrollRunState.DRAFT,
                        preparedById = actor.userId,
                        preparedByName = actor.fullName,
                        approvedById = null,
                        approvedByName = null,
                        finalizedByName = null,
                        finalizedAt = null,
                        auditRef = null,
                        returnReason = null,
                        ruleVersion = snapshot.rules.version
                    )
                ),
                UpdatePolicy.ALL
            )
        }
        activePeriodIdFlow.value = jan.periodId
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Created draft run for January 2027",
            periodLabel = jan.label,
            referenceId = "RUN-2027-01",
            category = AuditCategory.PAYROLL,
            detailNote = "Regular monthly draft"
        )
        return ActionResult.Success("Draft created for January 2027.")
    }

    fun selectActivePeriod(periodId: String) {
        activePeriodIdFlow.value = periodId
    }

    suspend fun submitRunForApproval(snapshot: PayrollAppSnapshot): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        return when (val out = PayrollLifecycleStateMachine.submitForApproval(snapshot.activeRun, snapshot.activeSummary, actor)) {
            is TransitionOutcome.Rejected -> ActionResult.Failure(out.reason)
            is TransitionOutcome.Success -> {
                realm.write { copyToRealm(PayrollRunRealm.fromDomain(out.updatedRun), UpdatePolicy.ALL) }
                recordAudit(
                    actorName = actor.fullName,
                    actionTitle = "Submitted ${snapshot.activePeriod.label} for approval",
                    periodLabel = snapshot.activePeriod.label,
                    referenceId = out.updatedRun.runId,
                    category = AuditCategory.PAYROLL,
                    detailNote = out.auditMessage
                )
                ActionResult.Success(out.auditMessage)
            }
        }
    }

    suspend fun approveRun(snapshot: PayrollAppSnapshot): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val isOnline = !snapshot.preferences.offlineModeSimulated
        return when (
            val out = PayrollLifecycleStateMachine.approveRun(
                run = snapshot.activeRun,
                summary = snapshot.activeSummary,
                actor = actor,
                rules = snapshot.rules,
                isOnline = isOnline
            )
        ) {
            is TransitionOutcome.Rejected -> ActionResult.Failure(out.reason)
            is TransitionOutcome.Success -> {
                realm.write { copyToRealm(PayrollRunRealm.fromDomain(out.updatedRun), UpdatePolicy.ALL) }
                recordAudit(
                    actorName = actor.fullName,
                    actionTitle = "Approved payroll",
                    periodLabel = snapshot.activePeriod.label,
                    referenceId = out.updatedRun.auditRef ?: out.updatedRun.runId,
                    category = AuditCategory.PAYROLL,
                    detailNote = out.auditMessage
                )
                ActionResult.Success(out.auditMessage)
            }
        }
    }

    suspend fun sendBackRun(snapshot: PayrollAppSnapshot, reason: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val isOnline = !snapshot.preferences.offlineModeSimulated
        return when (
            val out = PayrollLifecycleStateMachine.sendBackForCorrection(
                run = snapshot.activeRun,
                actor = actor,
                reason = reason,
                isOnline = isOnline
            )
        ) {
            is TransitionOutcome.Rejected -> ActionResult.Failure(out.reason)
            is TransitionOutcome.Success -> {
                realm.write { copyToRealm(PayrollRunRealm.fromDomain(out.updatedRun), UpdatePolicy.ALL) }
                recordAudit(
                    actorName = actor.fullName,
                    actionTitle = "Sent payroll run back for correction",
                    periodLabel = snapshot.activePeriod.label,
                    referenceId = out.updatedRun.runId,
                    category = AuditCategory.PAYROLL,
                    detailNote = reason.trim()
                )
                ActionResult.Success("Sent back to ${snapshot.activeRun.preparedByName}.")
            }
        }
    }

    suspend fun finalizeAndLockRun(snapshot: PayrollAppSnapshot, confirmed: Boolean): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val isOnline = !snapshot.preferences.offlineModeSimulated
        return when (
            val out = PayrollLifecycleStateMachine.finalizeAndLock(
                run = snapshot.activeRun,
                summary = snapshot.activeSummary,
                actor = actor,
                confirmedTotals = confirmed,
                isOnline = isOnline
            )
        ) {
            is TransitionOutcome.Rejected -> ActionResult.Failure(out.reason)
            is TransitionOutcome.Success -> {
                val lockedSlips = snapshot.activeSummary.employeeResults
                    .filter { it.readiness == EmployeeReadiness.READY }
                    .map { res ->
                        PayslipRecord(
                            id = "PS-${snapshot.activePeriod.periodId}-${res.employee.employeeId}",
                            employeeId = res.employee.employeeId,
                            employeeName = res.employee.fullName,
                            designation = res.employee.designation,
                            department = res.employee.department,
                            maskedBankAccount = res.employee.maskedBankAccount,
                            periodId = snapshot.activePeriod.periodId,
                            periodLabel = snapshot.activePeriod.label,
                            basicSalary = res.employee.basicSalary,
                            allowances = res.employee.allowances,
                            overtimeEarnings = res.overtimeEarnings,
                            arrearsEarnings = res.arrearsEarnings,
                            grossEarnings = res.grossEarnings,
                            pfDeduction = res.pfDeduction,
                            ptDeduction = res.ptDeduction,
                            unpaidLeaveDeduction = res.unpaidLeaveDeduction,
                            unpaidLeaveDays = res.input?.unpaidLeaveDays ?: 0,
                            otherDeduction = res.otherDeduction,
                            totalDeductions = res.totalDeductions,
                            netPayable = res.netPayable,
                            paymentStatus = PayslipPaymentStatus.NOT_PAID,
                            paidDateLabel = null,
                            paymentReference = null,
                            policyVersion = snapshot.rules.version,
                            auditRef = out.updatedRun.auditRef ?: "PS-FIN"
                        )
                    }
                realm.write {
                    copyToRealm(PayrollRunRealm.fromDomain(out.updatedRun), UpdatePolicy.ALL)
                    lockedSlips.forEach { copyToRealm(PayslipRealm.fromDomain(it), UpdatePolicy.ALL) }
                }
                recordAudit(
                    actorName = actor.fullName,
                    actionTitle = "Finalized and locked ${snapshot.activePeriod.label}",
                    periodLabel = snapshot.activePeriod.label,
                    referenceId = out.updatedRun.auditRef ?: out.updatedRun.runId,
                    category = AuditCategory.PAYROLL,
                    detailNote = "${lockedSlips.size} payslips locked"
                )
                ActionResult.Success("Locked. Audit ref ${out.updatedRun.auditRef}.")
            }
        }
    }

    suspend fun markPeriodPaid(snapshot: PayrollAppSnapshot, periodId: String, batchRef: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.VIEW_EMPLOYEE_PAYROLL, "record payment") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanRef = batchRef.trim()
        if (cleanRef.isEmpty()) return ActionResult.Failure("Enter a bank payment batch reference.")

        val slips = realm.query<PayslipRealm>("periodId == $0", periodId).find()
        if (slips.isEmpty()) return ActionResult.Failure("No finalized payslips for this period yet.")
        val dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
        realm.write {
            slips.forEach { s ->
                findLatest(s)?.apply {
                    paymentStatusName = PayslipPaymentStatus.PAID.name
                    paidDateLabel = dateLabel
                    paymentReference = "$cleanRef-${s.employeeId}"
                }
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Recorded payment status for $periodId",
            periodLabel = periodId,
            referenceId = cleanRef,
            category = AuditCategory.PAYROLL,
            detailNote = "${slips.size} payslips marked Paid ($cleanRef)"
        )
        return ActionResult.Success("Marked ${slips.size} payslips as Paid ($cleanRef).")
    }

    suspend fun addArrearsAdjustment(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        periodLabel: String,
        amountRaw: String,
        reason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_ARREARS, "add arrears") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val amt = MoneyFormatter.ofString(amountRaw)
        if (amt == null || amt <= BigDecimal.ZERO || reason.trim().isEmpty()) {
            return ActionResult.Failure("Enter an amount above zero and a reason.")
        }
        val emp = snapshot.employees.firstOrNull { it.employeeId == employeeId }
            ?: return ActionResult.Failure("Employee not found.")
        val id = "ARR-${(100..999).random()}"
        realm.write {
            copyToRealm(ArrearsRealm().apply {
                this.id = id
                this.employeeId = employeeId
                this.employeeName = emp.fullName
                this.belongsToPeriodLabel = periodLabel
                this.amountPlain = amt.toPlainString()
                this.reason = reason.trim()
                this.statusName = EmployeeReadiness.PENDING.name
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Created arrears adjustment for ${emp.fullName}",
            periodLabel = periodLabel,
            referenceId = id,
            category = AuditCategory.PAYROLL,
            detailNote = reason.trim()
        )
        return ActionResult.Success("Adjustment sent to the approver.")
    }

    suspend fun approveArrearsAdjustment(snapshot: PayrollAppSnapshot, arrearsId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.APPROVE_PAYROLL, "approve adjustment") }
            .onFailure { return ActionResult.Failure(it.message ?: "Only an approver can approve arrears adjustments.") }
        val item = realm.query<ArrearsRealm>("id == $0", arrearsId).first().find()
            ?: return ActionResult.Failure("Adjustment not found.")
        realm.write {
            findLatest(item)?.statusName = EmployeeReadiness.READY.name
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Approved arrears adjustment ${item.id}",
            periodLabel = item.belongsToPeriodLabel,
            referenceId = item.id,
            category = AuditCategory.PAYROLL,
            detailNote = "${item.employeeName}: ${item.reason}"
        )
        return ActionResult.Success("Arrears approved and included in draft.")
    }

    suspend fun submitPayQuestion(
        snapshot: PayrollAppSnapshot,
        periodLabel: String,
        issueTitle: String,
        explanation: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        if (explanation.trim().isEmpty()) return ActionResult.Failure("Please explain the issue.")
        val id = "PQ-${(100..999).random()}"
        realm.write {
            copyToRealm(PayQuestionRealm().apply {
                this.id = id
                this.employeeId = actor.staffId
                this.employeeName = actor.fullName
                this.periodLabel = periodLabel
                this.issueTitle = issueTitle
                this.explanation = explanation.trim()
                this.reply = null
                this.answered = false
            }, UpdatePolicy.ALL)
        }
        return ActionResult.Success("Query $id for $periodLabel: open with payroll.")
    }

    suspend fun replyToPayQuestion(snapshot: PayrollAppSnapshot, queryId: String, reply: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.ANSWER_PAY_QUESTIONS, "reply to pay question") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (reply.trim().isEmpty()) return ActionResult.Failure("Write a reply before sending.")
        val q = realm.query<PayQuestionRealm>("id == $0", queryId).first().find()
            ?: return ActionResult.Failure("Query not found.")
        realm.write {
            findLatest(q)?.apply {
                this.reply = reply.trim()
                this.answered = true
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Replied to ${q.employeeName}'s pay query",
            periodLabel = q.periodLabel,
            referenceId = q.id,
            category = AuditCategory.PAYROLL,
            detailNote = reply.trim()
        )
        return ActionResult.Success("Reply sent.")
    }

    suspend fun updateUserRole(snapshot: PayrollAppSnapshot, userId: String, newRole: UserRole): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_USERS_ROLES, "change role") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val target = realm.query<UserAccountRealm>("userId == $0", userId).first().find()
            ?: return ActionResult.Failure("User not found.")
        realm.write {
            findLatest(target)?.roleName = newRole.name
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Role changed: ${target.fullName} to ${newRole.label}",
            periodLabel = "System",
            referenceId = target.userId,
            category = AuditCategory.ACCESS,
            detailNote = "Updated by administrator"
        )
        return ActionResult.Success("Role updated and recorded in audit log.")
    }

    suspend fun inviteUser(snapshot: PayrollAppSnapshot, staffId: String, role: UserRole, tempPassword: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_USERS_ROLES, "invite user") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanId = staffId.trim().uppercase()
        if (cleanId.isEmpty()) return ActionResult.Failure("Enter a staff ID.")
        val pwErr = PasswordHasher.validateNewPasswordStrength(tempPassword)
        if (pwErr != null) return ActionResult.Failure(pwErr)

        val emp = snapshot.employees.firstOrNull { it.employeeId == cleanId }
        val name = emp?.fullName ?: "Staff $cleanId"
        val uid = "USR-${(100..999).random()}"
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(tempPassword, salt)
        realm.write {
            copyToRealm(UserAccountRealm().apply {
                userId = uid
                this.staffId = cleanId
                fullName = name
                roleName = role.name
                deviceLabel = "Pending first sign-in"
                sessionRevoked = false
                email = emp?.email ?: "${cleanId.lowercase()}@citycare.hospital"
                phone = emp?.phone ?: ""
                photoPath = emp?.photoPath
                passwordSalt = salt
                passwordHash = hash
                failedAttempts = 0
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Invited $name ($cleanId) as ${role.label}",
            periodLabel = "System",
            referenceId = uid,
            category = AuditCategory.ACCESS,
            detailNote = "Invite issued with PBKDF2 credentials"
        )
        return ActionResult.Success("User $name ($cleanId) invited and recorded in audit log.")
    }

    suspend fun revokeDevice(snapshot: PayrollAppSnapshot, targetUserId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_USERS_ROLES, "revoke device") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val target = realm.query<UserAccountRealm>("userId == $0", targetUserId).first().find()
            ?: return ActionResult.Failure("User not found.")
        realm.write {
            findLatest(target)?.sessionRevoked = true
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Revoked phone session for ${target.fullName}",
            periodLabel = "System",
            referenceId = "SEC-${(100..999).random()}",
            category = AuditCategory.ACCESS,
            detailNote = "Lost phone access revoked"
        )
        return ActionResult.Success("Session revoked for ${target.fullName}. Recorded in audit log.")
    }

    suspend fun restoreDevice(snapshot: PayrollAppSnapshot, targetUserId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_USERS_ROLES, "restore device") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val target = realm.query<UserAccountRealm>("userId == $0", targetUserId).first().find()
            ?: return ActionResult.Failure("User not found.")
        realm.write {
            findLatest(target)?.apply {
                sessionRevoked = false
                failedAttempts = 0
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Restored access for ${target.fullName}",
            periodLabel = "System",
            referenceId = target.staffId,
            category = AuditCategory.ACCESS,
            detailNote = "Device access restored"
        )
        return ActionResult.Success("Access restored for ${target.fullName}.")
    }

    suspend fun savePayrollSettings(
        snapshot: PayrollAppSnapshot,
        roundingMode: RoundingModeSetting,
        preparerMayApprove: Boolean
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_PAYROLL_SETTINGS, "update settings") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val updated = snapshot.rules.copy(
            version = "RULE-2027-01",
            effectiveFrom = LocalDate.of(2027, 1, 1),
            roundingMode = roundingMode,
            preparerMayApprove = preparerMayApprove
        )
        realm.write {
            copyToRealm(ComplianceRuleRealm.fromDomain(updated), UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Updated payroll settings for January 2027",
            periodLabel = "January 2027",
            referenceId = updated.version,
            category = AuditCategory.PAYROLL,
            detailNote = "Rounding: ${roundingMode.displayName}; Preparer approve: $preparerMayApprove"
        )
        return ActionResult.Success("Saved for January 2027.")
    }

    suspend fun updatePreferences(transform: (AppPreferencesState) -> AppPreferencesState) {
        val current = realm.query<AppPreferencesRealm>("id == 1").first().find()
        val state = if (current != null) {
            AppPreferencesState(
                appLockEnabled = current.appLockEnabled,
                darkThemeEnabled = current.darkThemeEnabled,
                languageCode = current.languageCode,
                notifyBlockers = current.notifyBlockers,
                notifyApprovals = current.notifyApprovals,
                notifyPayslips = current.notifyPayslips,
                offlineModeSimulated = current.offlineModeSimulated,
                pendingSyncCount = current.pendingSyncCount,
                syncStatusName = current.syncStatusName
            )
        } else {
            AppPreferencesState()
        }
        val next = transform(state)
        realm.write {
            copyToRealm(AppPreferencesRealm().apply {
                id = 1
                appLockEnabled = next.appLockEnabled
                darkThemeEnabled = next.darkThemeEnabled
                languageCode = next.languageCode
                notifyBlockers = next.notifyBlockers
                notifyApprovals = next.notifyApprovals
                notifyPayslips = next.notifyPayslips
                offlineModeSimulated = next.offlineModeSimulated
                pendingSyncCount = next.pendingSyncCount
                syncStatusName = next.syncStatusName
            }, UpdatePolicy.ALL)
        }
        if (!next.offlineModeSimulated && next.pendingSyncCount > 0) {
            SyncWorker.enqueue(context)
        }
    }

    suspend fun triggerSyncNow() {
        val current = realm.query<AppPreferencesRealm>("id == 1").first().find() ?: return
        if (current.offlineModeSimulated) {
            realm.write { findLatest(current)?.syncStatusName = SyncStatus.OFFLINE.name }
        } else {
            SyncWorker.enqueue(context)
        }
    }

    suspend fun markAllNoticesRead() {
        val unread = realm.query<NoticeRealm>("isRead == false").find()
        realm.write {
            unread.forEach { n -> findLatest(n)?.isRead = true }
        }
    }

    suspend fun acknowledgeNotice(snapshot: PayrollAppSnapshot, noticeId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val entity = realm.query<NoticeRealm>("id == $0", noticeId).first().find()
            ?: return ActionResult.Failure("Notice not found.")
        realm.write {
            findLatest(entity)?.apply {
                isRead = true
                acknowledged = true
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Acknowledged notice: ${entity.title}",
            periodLabel = snapshot.activePeriod.label,
            referenceId = noticeId,
            category = AuditCategory.ACCESS,
            detailNote = "Read confirmation recorded"
        )
        return ActionResult.Success("Confirmed: ${entity.title}.")
    }

    suspend fun recordExportAudit(snapshot: PayrollAppSnapshot, what: String, ref: String) {
        val actorName = snapshot.currentUser?.fullName ?: "Staff"
        recordAudit(
            actorName = actorName,
            actionTitle = what,
            periodLabel = snapshot.activePeriod.label,
            referenceId = ref,
            category = AuditCategory.EXPORTS,
            detailNote = "Sensitive payroll file exported"
        )
    }

    private suspend fun markSyncQueuedIfOffline(prefs: AppPreferencesState) {
        if (prefs.offlineModeSimulated) {
            updatePreferences {
                it.copy(
                    pendingSyncCount = it.pendingSyncCount + 1,
                    syncStatusName = SyncStatus.QUEUED.name
                )
            }
        }
    }

    private suspend fun recordAudit(
        actorName: String,
        actionTitle: String,
        periodLabel: String,
        referenceId: String,
        category: AuditCategory,
        detailNote: String
    ) {
        val maxOrder = realm.query<AuditEventRealm>().sort("sortOrder", Sort.DESCENDING).first().find()?.sortOrder ?: 0L
        val nextOrder = maxOrder + 1L
        realm.write {
            copyToRealm(AuditEventRealm().apply {
                id = "AUD-${nextOrder.toString().padStart(3, '0')}"
                sortOrder = nextOrder
                this.actorName = actorName
                this.actionTitle = actionTitle
                timestampLabel = LocalDateTime.now().format(timeFormatter)
                this.periodLabel = periodLabel
                this.referenceId = referenceId
                categoryName = category.name
                this.detailNote = detailNote
            }, UpdatePolicy.ALL)
        }
    }

    // -------------------------------------------------------------------------
    // Page 2 workflows: Attendance Calendar, Employee Review, Archive, Departments, Notices, Exports, Recognition
    // -------------------------------------------------------------------------

    suspend fun submitAttendanceCorrection(
        snapshot: PayrollAppSnapshot,
        dateIso: String,
        dateLabel: String,
        requestedState: AttendanceDayState,
        reason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        if (reason.isBlank()) return ActionResult.Failure("Reason is required.")
        val count = realm.query<AttendanceCorrectionRealm>().count().find() + 1L
        val reqId = "COR-${count.toString().padStart(3, '0')}"
        realm.write {
            copyToRealm(AttendanceCorrectionRealm().apply {
                id = reqId
                employeeId = actor.staffId
                employeeName = actor.fullName
                this.dateIso = dateIso
                this.dateLabel = "$dateLabel: to ${requestedState.displayName}"
                requestedStateName = requestedState.name
                this.reason = reason.trim()
                statusName = CorrectionRequestStatus.UNDER_REVIEW.name
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Requested attendance correction ($dateLabel)",
            periodLabel = snapshot.activePeriod.label,
            referenceId = reqId,
            category = AuditCategory.PAYROLL,
            detailNote = "Requested: ${requestedState.displayName}. Reason: ${reason.trim()}"
        )
        return ActionResult.Success("Correction request submitted ($reqId).")
    }

    suspend fun resolveAttendanceCorrection(
        snapshot: PayrollAppSnapshot,
        requestId: String,
        accept: Boolean,
        reviewerNote: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.EDIT_ATTENDANCE_INPUTS, "review attendance corrections") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val req = realm.query<AttendanceCorrectionRealm>("id == $0", requestId).first().find()
            ?: return ActionResult.Failure("Correction request not found.")
        val nextStatus = if (accept) CorrectionRequestStatus.ACCEPTED else CorrectionRequestStatus.REJECTED
        realm.write {
            findLatest(req)?.apply {
                statusName = nextStatus.name
                this.reviewerNote = reviewerNote.ifBlank { if (accept) "Approved by ${actor.fullName}" else "Rejected by ${actor.fullName}" }
            }
            if (accept) {
                val dayId = "${req.employeeId}_${req.dateIso}"
                val existingDay = query<AttendanceDayRealm>("id == $0", dayId).first().find()
                if (existingDay != null) {
                    existingDay.stateName = req.requestedStateName
                    existingDay.sourceLabel = "Correction accepted"
                    existingDay.verificationLabel = "Reviewed by ${actor.fullName}"
                }
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "${nextStatus.displayName} attendance correction for ${req.employeeName}",
            periodLabel = snapshot.activePeriod.label,
            referenceId = requestId,
            category = AuditCategory.PAYROLL,
            detailNote = reviewerNote.ifBlank { req.dateLabel }
        )
        return ActionResult.Success("${req.employeeName}: ${nextStatus.displayName}.")
    }

    suspend fun setEmployeeReviewStatus(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        reviewed: Boolean,
        comment: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.APPROVE_PAYROLL, "review employees") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (!reviewed && comment.isBlank()) {
            return ActionResult.Failure("Enter a reason before flagging for correction.")
        }
        val status = if (reviewed) EmployeeReviewStatus.REVIEWED else EmployeeReviewStatus.FLAGGED
        val recId = "${snapshot.activeRun.runId}_$employeeId"
        val nowLabel = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
        realm.write {
            copyToRealm(EmployeeReviewRealm().apply {
                id = recId
                runId = snapshot.activeRun.runId
                this.employeeId = employeeId
                statusName = status.name
                reviewerName = actor.fullName
                this.comment = comment.trim().ifBlank { null }
                updatedAtLabel = nowLabel
            }, UpdatePolicy.ALL)
        }
        val empName = snapshot.employees.firstOrNull { it.employeeId == employeeId }?.fullName ?: employeeId
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "${status.displayName} $empName in ${snapshot.activeRun.runId}",
            periodLabel = snapshot.activePeriod.label,
            referenceId = recId,
            category = AuditCategory.PAYROLL,
            detailNote = comment.trim().ifBlank { "Marked reviewed for run release" }
        )
        return ActionResult.Success(
            if (reviewed) "$empName marked reviewed." else "$empName flagged for operator correction."
        )
    }

    suspend fun markAllReadyReviewed(snapshot: PayrollAppSnapshot): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.APPROVE_PAYROLL, "verify run employees") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val readyResults = snapshot.activeSummary.employeeResults.filter { it.readiness == EmployeeReadiness.READY }
        val nowLabel = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
        realm.write {
            readyResults.forEach { res ->
                copyToRealm(EmployeeReviewRealm().apply {
                    id = "${snapshot.activeRun.runId}_${res.employee.employeeId}"
                    runId = snapshot.activeRun.runId
                    employeeId = res.employee.employeeId
                    statusName = EmployeeReviewStatus.REVIEWED.name
                    reviewerName = actor.fullName
                    comment = "Verified during run review"
                    updatedAtLabel = nowLabel
                }, UpdatePolicy.ALL)
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Verified all ${readyResults.size} ready employees",
            periodLabel = snapshot.activePeriod.label,
            referenceId = snapshot.activeRun.runId,
            category = AuditCategory.PAYROLL,
            detailNote = "Run gate satisfied for ${readyResults.size} ready staff"
        )
        return ActionResult.Success("All ${readyResults.size} ready employees marked reviewed.")
    }

    suspend fun logSensitiveReveal(snapshot: PayrollAppSnapshot, employeeId: String, password: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val user = realm.query<UserAccountRealm>("userId == $0", actor.userId).first().find()
            ?: return ActionResult.Failure("Account not found.")
        if (!PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)) {
            return ActionResult.Failure("Incorrect password.")
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Viewed hidden bank/PAN details for $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.ACCESS,
            detailNote = "30-second reveal authenticated"
        )
        return ActionResult.Success("Revealed for 30 seconds.")
    }

    suspend fun archiveOrReactivateEmployee(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        archive: Boolean,
        reason: String,
        password: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.EDIT_EMPLOYEE_PAYROLL, "archive employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (archive && reason.isBlank()) return ActionResult.Failure("Select a reason before archiving.")
        val user = realm.query<UserAccountRealm>("userId == $0", actor.userId).first().find()
            ?: return ActionResult.Failure("Account not found.")
        if (!PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)) {
            return ActionResult.Failure("Password verification failed.")
        }
        val entity = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")
        realm.write {
            findLatest(entity)?.apply {
                archived = archive
                archiveReason = if (archive) reason else null
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = if (archive) "Archived ${entity.fullName}" else "Reactivated ${entity.fullName}",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.PAYROLL,
            detailNote = if (archive) "Reason: $reason. Past payslips and audit trail preserved." else "Returned to active payroll roster."
        )
        return ActionResult.Success(if (archive) "${entity.fullName} archived. Financial history preserved." else "${entity.fullName} reactivated.")
    }

    suspend fun saveDepartmentMeta(
        snapshot: PayrollAppSnapshot,
        codeInput: String,
        nameInput: String,
        kind: String,
        parentDepartment: String,
        description: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_PAYROLL_SETTINGS, "manage organization lists") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanName = nameInput.trim()
        val cleanCode = codeInput.trim().uppercase()
        if (cleanName.isBlank()) return ActionResult.Failure("Name is required.")
        if (cleanCode.length < 2) return ActionResult.Failure("Code must be at least 2 characters.")
        realm.write {
            copyToRealm(DepartmentMetaRealm().apply {
                code = cleanCode
                name = cleanName
                this.kind = kind
                this.parentDepartment = parentDepartment
                this.description = description.trim()
                active = true
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Saved $kind: $cleanName ($cleanCode)",
            periodLabel = snapshot.activePeriod.label,
            referenceId = cleanCode,
            category = AuditCategory.PAYROLL,
            detailNote = description.trim().ifBlank { "Updated master list" }
        )
        return ActionResult.Success("$cleanName saved.")
    }

    suspend fun toggleDepartmentMetaActive(snapshot: PayrollAppSnapshot, code: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_PAYROLL_SETTINGS, "archive department") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val entity = realm.query<DepartmentMetaRealm>("code == $0", code).first().find()
            ?: return ActionResult.Failure("Item not found.")
        if (entity.active && entity.kind == "DEPARTMENT") {
            val assigned = snapshot.employees.count { !it.archived && it.department.displayName.equals(entity.name, ignoreCase = true) }
            if (assigned > 0) {
                return ActionResult.Failure("Cannot archive ${entity.name} while $assigned active employees are assigned.")
            }
        }
        val next = !entity.active
        realm.write { findLatest(entity)?.active = next }
        return ActionResult.Success("${entity.name} marked ${if (next) "Active" else "Archived"}.")
    }

    suspend fun publishNotice(
        snapshot: PayrollAppSnapshot,
        title: String,
        message: String,
        priority: NoticePriority,
        targetRoute: String,
        requiresAck: Boolean
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor.role, Permission.MANAGE_PAYROLL_SETTINGS, "publish notices") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (title.isBlank() || message.isBlank()) return ActionResult.Failure("Title and message are required.")
        val count = realm.query<NoticeRealm>().count().find() + 1L
        val nid = "NOT-${count.toString().padStart(3, '0')}"
        realm.write {
            copyToRealm(NoticeRealm().apply {
                id = nid
                this.title = title.trim()
                subtitle = message.trim()
                statusTag = priority.displayName
                isActionNeeded = priority != NoticePriority.NORMAL
                isRead = false
                this.targetRoute = targetRoute
                priorityName = priority.name
                this.requiresAck = requiresAck
                acknowledged = false
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Published notice: ${title.trim()}",
            periodLabel = snapshot.activePeriod.label,
            referenceId = nid,
            category = AuditCategory.ACCESS,
            detailNote = "Priority: ${priority.displayName}; Ack required: $requiresAck"
        )
        return ActionResult.Success("Notice published ($nid).")
    }

    suspend fun recordExportHistory(
        snapshot: PayrollAppSnapshot,
        reportTitle: String,
        format: String,
        recordCount: Int,
        filePath: String?
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val count = realm.query<ExportHistoryRealm>().count().find() + 1L
        val expId = "EXP-${count.toString().padStart(3, '0')}"
        val ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
        realm.write {
            copyToRealm(ExportHistoryRealm().apply {
                id = expId
                this.reportTitle = reportTitle
                this.format = format
                this.recordCount = recordCount
                createdBy = actor.fullName
                timestampLabel = ts
                resultStatus = "Shared"
                this.filePath = filePath
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Exported $reportTitle ($format)",
            periodLabel = snapshot.activePeriod.label,
            referenceId = expId,
            category = AuditCategory.EXPORTS,
            detailNote = "$recordCount records ($format); sensitive IDs masked"
        )
        return ActionResult.Success("Exported $reportTitle ($expId).")
    }

    suspend fun submitMyPayQuestion(
        snapshot: PayrollAppSnapshot,
        periodLabel: String,
        issueTitle: String,
        explanation: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        if (issueTitle.isBlank() || explanation.isBlank()) return ActionResult.Failure("Enter topic and explanation.")
        val count = realm.query<PayQuestionRealm>().count().find() + 1L
        val qid = "PQ-${count.toString().padStart(3, '0')}"
        realm.write {
            copyToRealm(PayQuestionRealm().apply {
                id = qid
                employeeId = actor.staffId
                employeeName = actor.fullName
                this.periodLabel = periodLabel
                this.issueTitle = issueTitle.trim()
                this.explanation = explanation.trim()
                reply = null
                answered = false
            }, UpdatePolicy.ALL)
        }
        return ActionResult.Success("Question sent ($qid). Payroll will reply here.")
    }

    suspend fun disputeRecognition(snapshot: PayrollAppSnapshot, recognitionId: String, reason: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        if (reason.isBlank()) return ActionResult.Failure("Explain what is wrong.")
        val entity = realm.query<RecognitionRealm>("id == $0", recognitionId).first().find()
            ?: return ActionResult.Failure("Recognition item not found.")
        realm.write {
            findLatest(entity)?.apply {
                disputed = true
                disputeReason = reason.trim()
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Requested review on recognition $recognitionId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = recognitionId,
            category = AuditCategory.ACCESS,
            detailNote = reason.trim()
        )
        return ActionResult.Success("Review requested. An admin will check it.")
    }

    private data class CoreDbBundle(
        val employees: List<EmployeeRealm>,
        val revisions: List<SalaryRevisionRealm>,
        val periods: List<PayPeriodRealm>,
        val runs: List<PayrollRunRealm>,
        val inputs: List<PayrollInputRealm>
    )

    private data class SecondaryDbBundle(
        val payslips: List<PayslipRealm>,
        val arrears: List<ArrearsRealm>,
        val payQuestions: List<PayQuestionRealm>,
        val users: List<UserAccountRealm>,
        val auditEvents: List<AuditEventRealm>
    )

    private data class TertiaryDbBundle(
        val notices: List<NoticeRealm>,
        val rules: ComplianceRuleRealm?,
        val preferences: AppPreferencesRealm?,
        val batches: List<ImportBatchRealm>,
        val activePeriodId: String,
        val currentUserId: String?
    )

    private data class QuaternaryDbBundle(
        val attendanceDays: List<AttendanceDayRealm>,
        val attendanceCorrections: List<AttendanceCorrectionRealm>,
        val employeeReviews: List<EmployeeReviewRealm>,
        val departmentMeta: List<DepartmentMetaRealm>,
        val exportHistory: List<ExportHistoryRealm>,
        val recognitions: List<RecognitionRealm>
    )
}
