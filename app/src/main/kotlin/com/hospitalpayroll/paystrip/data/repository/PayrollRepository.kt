package com.hospitalpayroll.paystrip.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.hospitalpayroll.paystrip.data.db.*
import com.hospitalpayroll.paystrip.data.importexport.DelimitedFileParser
import com.hospitalpayroll.paystrip.data.importexport.ExportCenterEngine
import com.hospitalpayroll.paystrip.data.importexport.ExportPreviewPayload
import com.hospitalpayroll.paystrip.data.importexport.ExportSpec
import com.hospitalpayroll.paystrip.data.importexport.ParsedSpreadsheet
import com.hospitalpayroll.paystrip.data.importexport.PayslipPdfGenerator
import com.hospitalpayroll.paystrip.data.notify.PayStripNotificationHelper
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
import java.io.FileOutputStream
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
    val syncStatusName: String = SyncStatus.SYNCED.name,
    val reducedMotionOverride: Boolean = false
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
    val departments: List<DepartmentMaster> = emptyList(),
    val designations: List<DesignationMaster> = emptyList(),
    val categories: List<CategoryMaster> = emptyList(),
    val deptCategorySalaries: List<DepartmentCategorySalaryMaster> = emptyList(),
    val rolePermissions: Map<UserRole, Set<Permission>> = RolePermissionPolicy.defaultRolePermissions,
    val attendanceDays: List<AttendanceDayRecord> = emptyList(),
    val attendanceCorrections: List<AttendanceCorrectionRequest> = emptyList(),
    val recognitions: List<RecognitionRecord> = emptyList(),
    val exportHistory: List<ExportJobRecord> = emptyList(),
    val calculationAuditFindings: List<CalculationAuditFinding> = emptyList(),
    val dismissedNoticeIds: Set<String> = emptySet()
) {
    fun noticesForCurrentUser(): List<AppNoticeRecord> {
        val user = currentUser ?: return notices
        val empDept = employees.firstOrNull { it.employeeId == user.staffId }?.displayDepartmentName
        val activeRole = user.activeRole
        val today = LocalDate.now().toString()
        return notices.filter { n ->
            if (n.id in dismissedNoticeIds) return@filter false
            val exp = n.expiresDateIso
            val notExpired = exp.isNullOrBlank() || exp >= today
            if (!notExpired) return@filter false
            val aud = n.audienceTarget.trim()
            when {
                aud.equals("All employees", ignoreCase = true) || aud.isBlank() -> true
                aud.startsWith("STAFF:", ignoreCase = true) ->
                    aud.removePrefix("STAFF:").equals(user.staffId, ignoreCase = true)
                aud.equals("Admins", ignoreCase = true) || aud.equals("Admin", ignoreCase = true) ->
                    activeRole == UserRole.ADMIN
                aud.equals("Operators", ignoreCase = true) ||
                    aud.equals("Operators & Approvers", ignoreCase = true) ||
                    aud.equals("Approvers", ignoreCase = true) ->
                    activeRole == UserRole.OPERATOR
                else ->
                    empDept.equals(aud, ignoreCase = true) || activeRole == UserRole.OPERATOR || activeRole == UserRole.ADMIN
            }
        }
    }
}

sealed interface ActionResult {
    data class Success(val message: String) : ActionResult
    data class Failure(val message: String) : ActionResult
}

class PayrollRepository(
    private val context: Context,
    private val crypto: KeystoreCryptoHelper
) {
    private val initializedFlow = MutableStateFlow(false)
    @Volatile
    private var _realm: Realm? = null
    private val realm: Realm
        get() = checkNotNull(_realm) { "Realm accessed before PayrollRepository.initialize() completed." }

    private val activePeriodIdFlow = MutableStateFlow("2026-12")
    private val currentUserIdFlow = MutableStateFlow<String?>(null)
    private val demoRoleOverrideFlow = MutableStateFlow<UserRole?>(null)
    private val noticeRefreshFlow = MutableStateFlow(0L)

    fun setDemoRoleOverride(role: UserRole?) {
        demoRoleOverrideFlow.value = role
    }
    private val timeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")
    @Volatile
    private var deviceId: String = "DEV-LOCAL"

    suspend fun initialize() = withContext(Dispatchers.IO) {
        if (initializedFlow.value) return@withContext
        deviceId = crypto.getOrCreateDeviceId()
        val opened = PayStripRealmDb.getInstance(context, crypto)
        PayStripRealmDb.ensureSeeded(opened)
        _realm = opened
        val restored = crypto.restoreSession()
        if (restored != null) {
            currentUserIdFlow.value = restored.first
        }
        initializedFlow.value = true
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val snapshotFlow: Flow<PayrollAppSnapshot> = initializedFlow
        .filter { it }
        .take(1)
        .flatMapLatest { buildSnapshotFlow() }

    private fun buildSnapshotFlow(): Flow<PayrollAppSnapshot> = combine(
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
                realm.query<NoticeRealm>().asFlow().map { it.list },
                realm.query<ComplianceRuleRealm>().asFlow().map { it.list },
                realm.query<AppPreferencesRealm>("id == 1").asFlow().map { it.list.firstOrNull() },
                realm.query<ImportBatchRealm>().sort("uploadedAtIso", Sort.DESCENDING).asFlow().map { it.list },
                combine(activePeriodIdFlow, currentUserIdFlow, noticeRefreshFlow, demoRoleOverrideFlow) { pid, uid, _, demoRole ->
                    Triple(pid, uid, demoRole)
                }
            ) { notices, rulesList, prefs, batches, ids ->
                TertiaryDbBundle(notices, rulesList, prefs, batches, ids.first, ids.second, ids.third)
            }
        ) { pair, tert -> Triple(pair.first, pair.second, tert) }
        .combine(
            combine(
                combine(
                    realm.query<DepartmentRealm>().sort("code", Sort.ASCENDING).asFlow().map { it.list },
                    realm.query<DesignationRealm>().sort("name", Sort.ASCENDING).asFlow().map { it.list },
                    realm.query<EmploymentCategoryRealm>().sort("name", Sort.ASCENDING).asFlow().map { it.list }
                ) { depts, desigs, cats -> Triple(depts, desigs, cats) },
                combine(
                    realm.query<DepartmentCategorySalaryRealm>().sort("id", Sort.ASCENDING).asFlow().map { it.list },
                    realm.query<RolePermissionRealm>().asFlow().map { it.list }
                ) { dcSal, rolePerms -> dcSal to rolePerms },
                combine(
                    realm.query<AttendanceDayRealm>().sort("workDateIso", Sort.ASCENDING).asFlow().map { it.list },
                    realm.query<AttendanceCorrectionRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list }
                ) { cal, corr -> cal to corr },
                combine(
                    realm.query<RecognitionRealm>().sort("id", Sort.DESCENDING).asFlow().map { it.list },
                    realm.query<ExportJobRealm>().sort("sortOrder", Sort.DESCENDING).asFlow().map { it.list }
                ) { rec, exp -> rec to exp }
            ) { orgTriple, extraCfg, attPair, miscPair ->
                Phase2DbBundle(
                    departments = orgTriple.first,
                    designations = orgTriple.second,
                    categories = orgTriple.third,
                    deptCatSalaries = extraCfg.first,
                    rolePerms = extraCfg.second,
                    attendanceDays = attPair.first,
                    corrections = attPair.second,
                    recognitions = miscPair.first,
                    exports = miscPair.second
                )
            }
        ) { (core, sec, tert), p2 ->
            val employees = core.employees.map { it.toDomain() }
            val empById = employees.associateBy { it.employeeId }
            val defaultAvatar = employees.firstOrNull()?.avatar ?: CityCareSeedData.employees.first().avatar

            val users = sec.users.map { u ->
                val emp = empById[u.staffId]
                val avatar = emp?.avatar ?: defaultAvatar
                val primaryRole = runCatching { UserRole.valueOf(u.roleName) }.getOrDefault(UserRole.EMPLOYEE)
                val parsedRoles = u.rolesCsv.split(",")
                    .mapNotNull { token -> runCatching { UserRole.valueOf(token.trim()) }.getOrNull() }
                    .toSet()
                    .ifEmpty { setOf(primaryRole) }
                val activeRole = runCatching { UserRole.valueOf(u.activeRoleName) }
                    .getOrNull()
                    ?.takeIf { it in parsedRoles }
                    ?: primaryRole
                val devices = decodeDevices(u.devicesEncoded, u.deviceLabel, deviceId)
                UserAccount(
                    userId = u.userId,
                    staffId = u.staffId,
                    fullName = u.fullName,
                    role = primaryRole,
                    deviceLabel = u.deviceLabel,
                    sessionRevoked = u.sessionRevoked,
                    avatar = avatar,
                    email = u.email.ifBlank { emp?.email ?: "${u.staffId.lowercase()}@citycare.hospital" },
                    phone = u.phone.ifBlank { emp?.phone ?: "" },
                    photoPath = u.photoPath ?: emp?.photoPath,
                    barcodeCode = emp?.barcodeCode ?: "CC-${u.staffId}",
                    roles = parsedRoles,
                    activeRole = activeRole,
                    registeredDevices = devices
                )
            }

            val currentUser = if (tert.demoRoleOverride != null) {
                val r = tert.demoRoleOverride
                (users.firstOrNull { !it.sessionRevoked && it.role == r }
                    ?: users.firstOrNull { !it.sessionRevoked && r in it.roles }
                    ?: users.firstOrNull { !it.sessionRevoked })?.copy(activeRole = r)
            } else {
                tert.currentUserId?.let { uid ->
                    users.firstOrNull { it.userId == uid && !it.sessionRevoked }
                }
            }

            val periods = core.periods.map { it.toDomain() }
            val activePeriod = periods.firstOrNull { it.periodId == tert.activePeriodId }
                ?: periods.firstOrNull()
                ?: CityCareSeedData.decemberPeriod

            val runs = core.runs.map { it.toDomain() }
            val activeRun = runs.firstOrNull { it.periodId == activePeriod.periodId }
                ?: CityCareSeedData.decemberRun

            val allRules = tert.rulesList
                .map { it.toDomain() }
                .sortedWith(
                    compareBy<ComplianceRuleSet>(
                        { it.effectiveFrom },
                        { parseRuleRevisionOrder(it.version) },
                        { it.version }
                    )
                )
            val rules = allRules.lastOrNull() ?: CityCareSeedData.defaultRules
            val runRules = if (activeRun.state == PayrollRunState.FINALIZED_LOCKED) {
                allRules.firstOrNull { it.version == activeRun.ruleVersion } ?: rules
            } else {
                rules
            }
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
                employees = employees,
                inputsByEmployeeId = periodInputs,
                approvedArrearsByEmployeeId = readyArrearsByEmp,
                rules = runRules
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
                    targetRoute = n.targetRoute,
                    body = n.body.ifBlank { n.subtitle },
                    priority = runCatching { NoticePriority.valueOf(n.priorityName) }.getOrDefault(NoticePriority.NORMAL),
                    audienceTarget = n.audienceTarget.ifBlank { "All employees" },
                    publishDateIso = n.publishDateIso.ifBlank { "2026-12-16" },
                    expiresDateIso = n.expiresDateIso,
                    requiresAck = n.requiresAck,
                    acknowledgedByStaffIds = n.acknowledgedByCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
                    createdBy = n.createdBy.ifBlank { "System" }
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
                    syncStatusName = prefEntity.syncStatusName,
                    reducedMotionOverride = prefEntity.reducedMotionOverride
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

            val parsedRolePerms = p2.rolePerms
                .mapNotNull { rp ->
                    val r = runCatching { UserRole.valueOf(rp.roleName) }.getOrNull() ?: return@mapNotNull null
                    val perms = rp.permissionsCsv.split(",")
                        .mapNotNull { token -> runCatching { Permission.valueOf(token.trim()) }.getOrNull() }
                        .toSet()
                    r to perms
                }
                .toMap()
            val resolvedRolePerms = RolePermissionPolicy.resolveWithGuardrails(parsedRolePerms)
            RolePermissionPolicy.setConfiguredPermissions(resolvedRolePerms)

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
                notices = notices,
                rules = rules,
                preferences = prefState,
                committedImportHashes = tert.batches.map { it.contentHash }.toSet(),
                importBatches = batches,
                departments = p2.departments.map { it.toDomain() },
                designations = p2.designations.map { it.toDomain() },
                categories = p2.categories.map { it.toDomain() },
                deptCategorySalaries = p2.deptCatSalaries.map { it.toDomain() },
                rolePermissions = resolvedRolePerms,
                attendanceDays = p2.attendanceDays.map { it.toDomain() },
                attendanceCorrections = p2.corrections.map { it.toDomain() },
                recognitions = p2.recognitions.map { it.toDomain() },
                exportHistory = p2.exports.map { it.toDomain() },
                calculationAuditFindings = PayrollCalculationEngine.auditFindingsInventory(),
                dismissedNoticeIds = currentUser?.let {
                    PayStripNotificationHelper.getDismissedNoticeIds(context, it.staffId)
                } ?: emptySet()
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

        val primaryRole = UserRole.valueOf(user.roleName)
        val parsedRoles = user.rolesCsv.split(",")
            .mapNotNull { runCatching { UserRole.valueOf(it.trim()) }.getOrNull() }
            .toSet()
            .ifEmpty { setOf(primaryRole) }
        val activeRole = runCatching { UserRole.valueOf(user.activeRoleName) }
            .getOrNull()
            ?.takeIf { it in parsedRoles }
            ?: primaryRole
        val buildDeviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
        realm.write {
            findLatest(user)?.apply {
                failedAttempts = 0
                deviceLabel = buildDeviceLabel
                if (activeRoleName.isBlank()) activeRoleName = activeRole.name
                if (rolesCsv.isBlank()) rolesCsv = parsedRoles.joinToString(",") { it.name }
                if (devicesEncoded.isBlank()) {
                    devicesEncoded = "DEV-${user.staffId.takeLast(4)}|$buildDeviceLabel|$buildDeviceLabel — CityCare Terminal|Active now|true"
                }
            }
        }
        crypto.saveSession(user.userId, activeRole)
        currentUserIdFlow.value = user.userId
        recordAudit(
            actorName = user.fullName,
            actionTitle = "Signed in (${activeRole.label})",
            periodLabel = "System",
            referenceId = user.staffId,
            category = AuditCategory.ACCESS,
            detailNote = "Signed in on device $deviceId"
        )
        return ActionResult.Success(activeRole.name)
    }

    suspend fun switchActiveRole(snapshot: PayrollAppSnapshot, targetRole: UserRole): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        if (targetRole !in actor.effectiveRoles) {
            return ActionResult.Failure("You are not assigned the ${targetRole.label} role.")
        }
        val user = realm.query<UserAccountRealm>("userId == $0", actor.userId).first().find()
            ?: return ActionResult.Failure("Account not found.")
        realm.write {
            findLatest(user)?.activeRoleName = targetRole.name
        }
        crypto.saveSession(actor.userId, targetRole)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Switched workspace role to ${targetRole.label}",
            periodLabel = "Account",
            referenceId = actor.staffId,
            category = AuditCategory.ACCESS,
            detailNote = "Assigned roles: ${actor.rolesSummary}"
        )
        return ActionResult.Success("Viewing app as ${targetRole.label}.")
    }

    suspend fun signOutSpecificDevice(snapshot: PayrollAppSnapshot, targetDeviceId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val targetDevice = actor.registeredDevices.firstOrNull { it.deviceId == targetDeviceId }
            ?: return ActionResult.Failure("Device not found.")
        if (targetDevice.isCurrentDevice) {
            signOut()
            return ActionResult.Success("Signed out of current device.")
        }
        val remaining = actor.registeredDevices.filterNot { it.deviceId == targetDeviceId }
        val user = realm.query<UserAccountRealm>("userId == $0", actor.userId).first().find()
            ?: return ActionResult.Failure("User not found.")
        realm.write {
            findLatest(user)?.devicesEncoded = encodeDevices(remaining)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Signed out device ${targetDevice.shortLabel}",
            periodLabel = "Security",
            referenceId = targetDevice.deviceId,
            category = AuditCategory.ACCESS,
            detailNote = targetDevice.fullDescription
        )
        return ActionResult.Success("Signed out ${targetDevice.shortLabel}.")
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
                rolesCsv = UserRole.EMPLOYEE.name
                activeRoleName = UserRole.EMPLOYEE.name
                deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                devicesEncoded = "$deviceId|$deviceLabel|$deviceLabel (Activated on phone)|Active now|true"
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
        val trimmedPhone = InputValidationEngine.normalizePhone(phone)
        val identityRes = InputValidationEngine.validateEmployeeIdentityFields(
            fullName = trimmedName,
            email = trimmedEmail,
            phone = trimmedPhone
        )
        if (identityRes is ValidationResult.Invalid) return ActionResult.Failure(identityRes.message)

        var savedPhotoPath: String? = if (clearPhoto) null else actor.photoPath
        if (pickedImageUri != null) {
            savedPhotoPath = withContext(Dispatchers.IO) {
                decodeAndSaveAvatar(context, actor.staffId, pickedImageUri)
            } ?: return ActionResult.Failure("Unsupported or unreadable image file. Choose a valid JPG or PNG photo.")
        }

        if ((clearPhoto || pickedImageUri != null) && !actor.photoPath.isNullOrBlank() && actor.photoPath != savedPhotoPath) {
            runCatching { File(actor.photoPath!!).delete() }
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
        runCatching { RolePermissionPolicy.requirePermission(actor, perm, "save payroll input") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        PayrollLifecycleStateMachine.ensureEditable(snapshot.activeRun)?.let {
            return ActionResult.Failure(it)
        }

        val emp = snapshot.employees.firstOrNull { it.employeeId == employeeId }
        if (emp?.isArchived == true) {
            return ActionResult.Failure("${emp.fullName} is archived. Reactivate before saving payroll inputs.")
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
        syncAttendanceDaysFromInput(input, snapshot.activePeriod, actor.fullName)
        markRunContributor(snapshot.activeRun.runId, actor.userId)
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.IMPORT_FILES, "import file") }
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
        inputs.forEach { syncAttendanceDaysFromInput(it, snapshot.activePeriod, actor.fullName) }
        markRunContributor(snapshot.activeRun.runId, actor.userId)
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EDIT_EMPLOYEE_PAYROLL, "add employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val check = InputValidationEngine.validateNewEmployee(
            fullName = fullName,
            employeeId = employeeId,
            basicSalaryRaw = basicSalaryRaw,
            existingEmployeeIds = snapshot.employees.map { it.employeeId }.toSet(),
            email = email,
            phone = phone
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

        val deptMaster = snapshot.departments.firstOrNull {
            it.name.equals(department.displayName, ignoreCase = true)
        }
        val newEmp = EmployeePayrollProfile(
            employeeId = normId,
            fullName = fullName.trim(),
            firstName = fullName.trim().split(" ").first(),
            department = department,
            designation = designation.ifBlank { "Staff" },
            category = category,
            email = email.ifBlank { "${normId.lowercase()}@citycare.hospital" },
            phone = InputValidationEngine.normalizePhone(phone).ifBlank { "+91 98250 10${normId.takeLast(2)}" },
            barcodeCode = "CC-$normId",
            maskedBankAccount = maskedBank,
            hasBankAccount = hasBank,
            bankChangedNotice = null,
            maskedPan = maskedPan,
            basicSalary = basic,
            allowances = allow,
            effectiveFrom = LocalDate.now(),
            avatar = templateAvatar,
            departmentNameOverride = deptMaster?.name ?: department.displayName,
            departmentCode = deptMaster?.code ?: department.defaultCode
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EDIT_EMPLOYEE_PAYROLL, "edit employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val checkRes = InputValidationEngine.validateEmployeeIdentityFields(fullName, email, phone)
        if (checkRes is ValidationResult.Invalid) return ActionResult.Failure(checkRes.message)

        val emp = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")

        realm.write {
            findLatest(emp)?.apply {
                this.fullName = fullName.trim()
                this.firstName = fullName.trim().split(" ").first()
                this.email = email.trim()
                this.phone = InputValidationEngine.normalizePhone(phone)
                this.departmentName = department.displayName
                this.departmentCode = department.defaultCode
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EDIT_EMPLOYEE_PAYROLL, "update bank") }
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EDIT_SALARY_STRUCTURES, "revise salary") }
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.REVIEW_EXCEPTIONS, "resolve exception") }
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
        markRunContributor(snapshot.activeRun.runId, actor.userId)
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

    suspend fun createNewPayrollRun(
        snapshot: PayrollAppSnapshot,
        year: Int,
        month: Int,
        prefillBaselineAttendance: Boolean = true
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.CREATE_PAYROLL_RUN, "create payroll run") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val check = InputValidationEngine.validateNewPayPeriod(year, month, snapshot.periods)
        if (check is ValidationResult.Invalid) {
            return ActionResult.Failure(check.message)
        }

        val period = InputValidationEngine.buildDynamicPayPeriod(year, month, snapshot.rules.cutoffDay)
        val runId = "RUN-${period.periodId}"
        val nowTs = LocalDateTime.now()
        val activeStaff = snapshot.employees.filter { !it.isArchived && !it.joinedDate.isAfter(period.endDate) }
        val calByEmp = realm.query<AttendanceDayRealm>("periodId == $0", period.periodId)
            .find()
            .map { it.toDomain() }
            .groupBy { it.employeeId }

        val baselineInputs = if (prefillBaselineAttendance) {
            activeStaff.map { emp ->
                val empCal = calByEmp[emp.employeeId].orEmpty()
                val derived = deriveAttendanceSummary(empCal, period)
                if (derived != null) {
                    PayrollInput(
                        id = "INP-${period.periodId}-${emp.employeeId}",
                        employeeId = emp.employeeId,
                        periodId = period.periodId,
                        payableDays = derived.payableDays,
                        paidLeaveDays = derived.paidLeaveDays,
                        unpaidLeaveDays = derived.unpaidLeaveDays,
                        overtimeHours = 0,
                        extraAllowance = BigDecimal.ZERO,
                        extraDeduction = BigDecimal.ZERO,
                        sourceMethod = InputSourceMethod.BUILT_IN_INPUT,
                        sourceRef = "Calendar auto-sync",
                        reasonNote = "Auto-synced from attendance calendar (${derived.payableDays}/${period.totalDays} days)",
                        createdBy = actor.fullName,
                        createdAt = nowTs,
                        status = InputStatus.APPROVED
                    )
                } else {
                    PayrollInput(
                        id = "INP-${period.periodId}-${emp.employeeId}",
                        employeeId = emp.employeeId,
                        periodId = period.periodId,
                        payableDays = period.totalDays,
                        paidLeaveDays = 0,
                        unpaidLeaveDays = 0,
                        overtimeHours = 0,
                        extraAllowance = BigDecimal.ZERO,
                        extraDeduction = BigDecimal.ZERO,
                        sourceMethod = InputSourceMethod.MANUAL,
                        sourceRef = "Period initialization",
                        reasonNote = "Baseline monthly attendance (${period.totalDays} days)",
                        createdBy = actor.fullName,
                        createdAt = nowTs,
                        status = InputStatus.APPROVED
                    )
                }
            }
        } else {
            emptyList()
        }

        realm.write {
            copyToRealm(PayPeriodRealm.fromDomain(period), UpdatePolicy.ALL)
            copyToRealm(
                PayrollRunRealm.fromDomain(
                    PayrollRunRecord(
                        runId = runId,
                        periodId = period.periodId,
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
            baselineInputs.forEach { copyToRealm(PayrollInputRealm.fromDomain(it), UpdatePolicy.ALL) }
        }
        activePeriodIdFlow.value = period.periodId
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Created draft run for ${period.label}",
            periodLabel = period.label,
            referenceId = runId,
            category = AuditCategory.PAYROLL,
            detailNote = "${period.totalDays} days; cutoff ${period.cutoffDay}th; baseline=${baselineInputs.size} staff"
        )
        return ActionResult.Success("Draft created for ${period.label} (${period.totalDays} days).")
    }

    fun selectActivePeriod(periodId: String) {
        activePeriodIdFlow.value = periodId
    }

    /**
     * Syncs payable days, paid leave, and unpaid leave for every active employee in the
     * active period directly from AttendanceDayRealm calendar marks.
     */
    suspend fun syncAllInputsFromAttendanceCalendar(snapshot: PayrollAppSnapshot): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EDIT_ATTENDANCE_INPUTS, "sync calendar attendance") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        PayrollLifecycleStateMachine.ensureEditable(snapshot.activeRun)?.let { return ActionResult.Failure(it) }

        val period = snapshot.activePeriod
        val calByEmp = realm.query<AttendanceDayRealm>("periodId == $0", period.periodId)
            .find()
            .map { it.toDomain() }
            .groupBy { it.employeeId }

        val activeStaff = snapshot.employees.filter { !it.isArchived && !it.joinedDate.isAfter(period.endDate) }
        val existingByEmp = realm.query<PayrollInputRealm>("periodId == $0", period.periodId)
            .find()
            .map { it.toDomain() }
            .associateBy { it.employeeId }

        val nowTs = LocalDateTime.now()
        val synced = mutableListOf<PayrollInput>()
        activeStaff.forEach { emp ->
            val derived = deriveAttendanceSummary(calByEmp[emp.employeeId].orEmpty(), period) ?: return@forEach
            val prev = existingByEmp[emp.employeeId]
            synced += (prev ?: PayrollInput(
                id = "INP-${period.periodId}-${emp.employeeId}",
                employeeId = emp.employeeId,
                periodId = period.periodId,
                payableDays = derived.payableDays,
                paidLeaveDays = derived.paidLeaveDays,
                unpaidLeaveDays = derived.unpaidLeaveDays,
                overtimeHours = 0,
                extraAllowance = BigDecimal.ZERO,
                extraDeduction = BigDecimal.ZERO,
                sourceMethod = InputSourceMethod.BUILT_IN_INPUT,
                sourceRef = "CAL-SYNC-${period.periodId}",
                reasonNote = "Auto-synced from attendance calendar",
                createdBy = actor.fullName,
                createdAt = nowTs,
                status = InputStatus.APPROVED
            )).copy(
                payableDays = derived.payableDays,
                paidLeaveDays = derived.paidLeaveDays,
                unpaidLeaveDays = derived.unpaidLeaveDays,
                overtimeRequiresApproval = false,
                unpaidLeaveRequiresApproval = false,
                sourceMethod = InputSourceMethod.BUILT_IN_INPUT,
                sourceRef = "CAL-SYNC-${period.periodId}",
                reasonNote = "Auto-synced from attendance calendar (${derived.payableDays}/${period.totalDays} days)",
                createdBy = actor.fullName,
                createdAt = nowTs,
                status = InputStatus.APPROVED
            )
        }
        if (synced.isEmpty()) {
            return ActionResult.Failure("No staff calendar records found for ${period.label} yet.")
        }
        realm.write {
            synced.forEach { copyToRealm(PayrollInputRealm.fromDomain(it), UpdatePolicy.ALL) }
        }
        markRunContributor(snapshot.activeRun.runId, actor.userId)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Synced attendance calendar into ${period.label} payroll",
            periodLabel = period.label,
            referenceId = "CAL-SYNC-${period.periodId}",
            category = AuditCategory.PAYROLL,
            detailNote = "${synced.size} employee input rows updated from staff calendar"
        )
        return ActionResult.Success("Synced ${synced.size} employees from attendance calendar.")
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
                val lockedRun = out.updatedRun.copy(ruleVersion = snapshot.rules.version)
                realm.write {
                    copyToRealm(PayrollRunRealm.fromDomain(lockedRun), UpdatePolicy.ALL)
                    lockedSlips.forEach { copyToRealm(PayslipRealm.fromDomain(it), UpdatePolicy.ALL) }
                }
                emitSystemNotice(
                    title = "${snapshot.activePeriod.label} payslips released",
                    subtitle = "${lockedSlips.size} finalized payslips are now ready under My Pay.",
                    audienceTarget = "All employees",
                    targetRoute = "my_payslips",
                    priority = NoticePriority.IMPORTANT,
                    statusTag = "Released",
                    createdBy = actor.fullName
                )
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.RECORD_PAYMENTS, "record payment") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanRef = batchRef.trim()
        if (cleanRef.isEmpty()) return ActionResult.Failure("Enter a bank payment batch reference.")

        val run = realm.query<PayrollRunRealm>("periodId == $0", periodId).first().find()
        if (run != null && run.stateName != PayrollRunState.FINALIZED_LOCKED.name) {
            return ActionResult.Failure("Finalize and lock $periodId before recording payments.")
        }

        val slips = realm.query<PayslipRealm>("periodId == $0", periodId).find()
        if (slips.isEmpty()) return ActionResult.Failure("No finalized payslips for this period yet.")

        // One-way PAID lock: never modify or revert already-PAID slips.
        val pendingSlips = slips.filter { it.paymentStatusName != PayslipPaymentStatus.PAID.name }
        if (pendingSlips.isEmpty()) {
            return ActionResult.Failure("All payslips for $periodId are already marked PAID and permanently locked.")
        }

        val dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
        realm.write {
            pendingSlips.forEach { s ->
                findLatest(s)?.apply {
                    if (paymentStatusName != PayslipPaymentStatus.PAID.name) {
                        paymentStatusName = PayslipPaymentStatus.PAID.name
                        paidDateLabel = dateLabel
                        paymentReference = "$cleanRef-${s.employeeId}"
                    }
                }
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Recorded payment status for $periodId",
            periodLabel = periodId,
            referenceId = cleanRef,
            category = AuditCategory.PAYROLL,
            detailNote = "${pendingSlips.size} payslips locked as Paid ($cleanRef) by ${actor.activeRole.label}"
        )
        return ActionResult.Success("Locked ${pendingSlips.size} payslips as Paid ($cleanRef).")
    }

    suspend fun addArrearsAdjustment(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        periodLabel: String,
        amountRaw: String,
        reason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_ARREARS, "add arrears") }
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
        markRunContributor(snapshot.activeRun.runId, actor.userId)
        emitSystemNotice(
            title = "Arrears adjustment pending verification",
            subtitle = "${emp.fullName} (${MoneyFormatter.formatInr(amt)}): ${reason.trim()}",
            audienceTarget = "Operators",
            targetRoute = "arrears",
            priority = NoticePriority.IMPORTANT,
            statusTag = "Pending",
            createdBy = actor.fullName
        )
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Created arrears adjustment for ${emp.fullName}",
            periodLabel = periodLabel,
            referenceId = id,
            category = AuditCategory.PAYROLL,
            detailNote = reason.trim()
        )
        return ActionResult.Success("Adjustment recorded and awaiting verification.")
    }

    suspend fun approveArrearsAdjustment(snapshot: PayrollAppSnapshot, arrearsId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_ARREARS, "verify adjustment") }
            .onFailure { return ActionResult.Failure(it.message ?: "Only a payroll operator can include arrears adjustments.") }
        val item = realm.query<ArrearsRealm>("id == $0", arrearsId).first().find()
            ?: return ActionResult.Failure("Adjustment not found.")
        realm.write {
            findLatest(item)?.statusName = EmployeeReadiness.READY.name
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Included arrears adjustment ${item.id}",
            periodLabel = item.belongsToPeriodLabel,
            referenceId = item.id,
            category = AuditCategory.PAYROLL,
            detailNote = "${item.employeeName}: ${item.reason}"
        )
        return ActionResult.Success("Arrears verified and included in draft.")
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
        emitSystemNotice(
            title = "New pay query from ${actor.fullName}",
            subtitle = "$issueTitle ($periodLabel): ${explanation.trim().take(90)}",
            audienceTarget = "Operators",
            targetRoute = "pay_questions",
            priority = NoticePriority.IMPORTANT,
            statusTag = "Pending",
            createdBy = actor.fullName
        )
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Submitted pay query ($issueTitle)",
            periodLabel = periodLabel,
            referenceId = id,
            category = AuditCategory.PAYROLL,
            detailNote = explanation.trim()
        )
        return ActionResult.Success("Query $id for $periodLabel: open with payroll.")
    }

    suspend fun replyToPayQuestion(snapshot: PayrollAppSnapshot, queryId: String, reply: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.ANSWER_PAY_QUESTIONS, "reply to pay question") }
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
        emitSystemNotice(
            title = "Payroll replied to your query",
            subtitle = "${q.issueTitle} (${q.periodLabel}): ${reply.trim().take(100)}",
            audienceTarget = "STAFF:${q.employeeId}",
            targetRoute = "my_payslips",
            priority = NoticePriority.IMPORTANT,
            statusTag = "Answered",
            createdBy = actor.fullName
        )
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_USERS_ROLES, "change role") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val targetAccount = snapshot.users.firstOrNull { it.userId == userId }
            ?: return ActionResult.Failure("User not found.")
        return updateUserRoles(snapshot, targetAccount.userId, setOf(newRole))
    }

    suspend fun updateUserRoles(
        snapshot: PayrollAppSnapshot,
        targetUserId: String,
        newRoles: Set<UserRole>
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val targetAccount = snapshot.users.firstOrNull { it.userId == targetUserId }
            ?: return ActionResult.Failure("User not found.")
        RolePermissionPolicy.validateRoleAssignment(actor, targetAccount, newRoles)?.let {
            return ActionResult.Failure(it)
        }
        val target = realm.query<UserAccountRealm>("userId == $0", targetUserId).first().find()
            ?: return ActionResult.Failure("User not found.")
        val orderedRoles = newRoles.sortedBy { it.ordinal }
        val primaryRole = orderedRoles.firstOrNull { it != UserRole.EMPLOYEE } ?: orderedRoles.first()
        val nextActive = if (targetAccount.activeRole in newRoles) targetAccount.activeRole else primaryRole
        val beforeSummary = targetAccount.rolesSummary
        realm.write {
            findLatest(target)?.apply {
                roleName = primaryRole.name
                rolesCsv = orderedRoles.joinToString(",") { it.name }
                activeRoleName = nextActive.name
            }
        }
        val afterSummary = orderedRoles.joinToString(" + ") { it.label }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Roles changed: ${target.fullName}",
            periodLabel = "System",
            referenceId = target.userId,
            category = AuditCategory.ACCESS,
            detailNote = "Before: $beforeSummary -> After: $afterSummary"
        )
        return ActionResult.Success("Updated roles for ${target.fullName} ($afterSummary) and recorded in audit log.")
    }

    suspend fun inviteUser(snapshot: PayrollAppSnapshot, staffId: String, role: UserRole, tempPassword: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_USERS_ROLES, "invite user") }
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
                rolesCsv = role.name
                activeRoleName = role.name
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_USERS_ROLES, "revoke device") }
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
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_USERS_ROLES, "restore device") }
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
        cutoffDayRaw: String,
        pfFlatRaw: String,
        ptFlatRaw: String,
        overtimeRateRaw: String,
        roundingMode: RoundingModeSetting
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_PAYROLL_SETTINGS, "update settings") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val parsed = when (
            val check = InputValidationEngine.validatePayrollSettings(
                cutoffDayRaw = cutoffDayRaw,
                pfFlatRaw = pfFlatRaw,
                ptFlatRaw = ptFlatRaw,
                overtimeRateRaw = overtimeRateRaw
            )
        ) {
            is InputValidationEngine.PayrollSettingsValidation.Invalid -> return ActionResult.Failure(check.message)
            is InputValidationEngine.PayrollSettingsValidation.Valid -> check.values
        }

        val existingVersions = realm.query<ComplianceRuleRealm>().find().map { it.version }
        val nextRev = existingVersions.maxOfOrNull { parseRuleRevisionOrder(it) }?.plus(1)?.coerceAtLeast(1) ?: 1
        val nextVersion = "RULE-2027-${nextRev.toString().padStart(2, '0')}"
        val today = LocalDate.now()
        val effectiveDate = if (today.isAfter(snapshot.rules.effectiveFrom)) today else snapshot.rules.effectiveFrom.plusDays(1)

        val updated = snapshot.rules.copy(
            version = nextVersion,
            effectiveFrom = effectiveDate,
            cutoffDay = parsed.cutoffDay,
            pfFlatAmount = parsed.pfFlatAmount,
            ptFlatAmount = parsed.ptFlatAmount,
            overtimeHourlyRate = parsed.overtimeHourlyRate,
            roundingMode = roundingMode
        )
        realm.write {
            copyToRealm(ComplianceRuleRealm.fromDomain(updated), UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Updated payroll settings ($nextVersion)",
            periodLabel = "Future & draft runs",
            referenceId = updated.version,
            category = AuditCategory.PAYROLL,
            detailNote = "Cutoff=${parsed.cutoffDay}th; PF=${MoneyFormatter.formatInr(parsed.pfFlatAmount)}; " +
                "PT=${MoneyFormatter.formatInr(parsed.ptFlatAmount)}; OT=${MoneyFormatter.formatInr(parsed.overtimeHourlyRate)}/hr; " +
                "Leave=Per-day prorated; Rounding=${roundingMode.displayName}"
        )
        return ActionResult.Success("Saved settings ($nextVersion). Applies to draft and future runs.")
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
                syncStatusName = current.syncStatusName,
                reducedMotionOverride = current.reducedMotionOverride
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
                reducedMotionOverride = next.reducedMotionOverride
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

    suspend fun markNoticeRead(noticeId: String) {
        val target = realm.query<NoticeRealm>("id == $0", noticeId).first().find() ?: return
        if (!target.isRead) {
            realm.write {
                findLatest(target)?.isRead = true
            }
        }
    }

    fun clearReadNotices(snapshot: PayrollAppSnapshot) {
        val staffId = snapshot.currentUser?.staffId ?: return
        val readIds = snapshot.noticesForCurrentUser().filter { it.isRead }.map { it.id }
        if (readIds.isNotEmpty()) {
            PayStripNotificationHelper.dismissNoticeIds(context, staffId, readIds)
            noticeRefreshFlow.value += 1L
        }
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

    // ==================== Run Flagging & Verification ====================

    suspend fun flagEmployeeInRun(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        reason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.REVIEW_EXCEPTIONS, "flag employee record") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val clean = reason.trim()
        val runRealm = realm.query<PayrollRunRealm>("runId == $0", snapshot.activeRun.runId).first().find()
            ?: return ActionResult.Failure("Payroll run not found.")
        val nextFlags = snapshot.activeRun.flaggedEmployees.toMutableMap()
        if (clean.isEmpty()) {
            nextFlags.remove(employeeId)
        } else {
            nextFlags[employeeId] = clean
        }
        realm.write {
            findLatest(runRealm)?.flaggedNotesEncoded = PayrollRunRealm.encodeFlags(nextFlags)
        }
        if (clean.isNotEmpty()) {
            emitSystemNotice(
                title = "Payroll flag on $employeeId",
                subtitle = "${snapshot.activePeriod.label}: $clean",
                audienceTarget = "Operators",
                targetRoute = "payroll_run",
                priority = NoticePriority.IMPORTANT,
                statusTag = "Flagged",
                createdBy = actor.fullName
            )
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = if (clean.isEmpty()) "Cleared flag for $employeeId" else "Flagged $employeeId for follow-up",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.PAYROLL,
            detailNote = clean.ifEmpty { "Flag cleared" }
        )
        return ActionResult.Success(if (clean.isEmpty()) "Flag cleared." else "Flagged $employeeId: $clean")
    }

    // ==================== Phase 2: Attendance Calendar & Corrections ====================

    suspend fun submitAttendanceCorrection(
        snapshot: PayrollAppSnapshot,
        workDate: LocalDate,
        requestedState: AttendanceDayState,
        reason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val period = snapshot.periods.firstOrNull {
            !workDate.isBefore(it.startDate) && !workDate.isAfter(it.endDate)
        } ?: snapshot.activePeriod
        val currentDay = snapshot.attendanceDays.firstOrNull {
            it.employeeId == actor.staffId && it.workDate == workDate
        }
        val currentState = currentDay?.state ?: AttendanceDayState.NOT_RECORDED
        val corrRes = InputValidationEngine.validateCorrectionRequest(currentState, requestedState, reason)
        if (corrRes is ValidationResult.Invalid) return ActionResult.Failure(corrRes.message)
        val reqId = "COR-${workDate.monthValue}${workDate.dayOfMonth}-${(100..999).random()}"
        val nowLabel = LocalDateTime.now().format(timeFormatter)
        realm.write {
            copyToRealm(AttendanceCorrectionRealm().apply {
                id = reqId
                employeeId = actor.staffId
                employeeName = actor.fullName
                periodId = period.periodId
                workDateIso = workDate.toString()
                currentStateName = (currentDay?.state ?: AttendanceDayState.NOT_RECORDED).name
                requestedStateName = requestedState.name
                this.reason = reason.trim()
                statusName = AttendanceCorrectionStatus.SUBMITTED.name
                createdAtLabel = nowLabel
            }, UpdatePolicy.ALL)
        }
        emitSystemNotice(
            title = "Attendance correction from ${actor.fullName}",
            subtitle = "$workDate -> ${requestedState.displayName}: ${reason.trim().take(90)}",
            audienceTarget = "Operators",
            targetRoute = "exceptions",
            priority = NoticePriority.IMPORTANT,
            statusTag = "Pending",
            createdBy = actor.fullName
        )
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Requested attendance correction for $workDate",
            periodLabel = period.label,
            referenceId = reqId,
            category = AuditCategory.PAYROLL,
            detailNote = "Requested: ${requestedState.displayName} — ${reason.trim()}"
        )
        return ActionResult.Success("Correction request $reqId submitted for payroll verification.")
    }

    suspend fun reviewAttendanceCorrection(
        snapshot: PayrollAppSnapshot,
        requestId: String,
        accept: Boolean,
        note: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching {
            RolePermissionPolicy.requirePermission(actor, Permission.REVIEW_CORRECTION_REQUESTS, "review attendance correction")
        }.onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val req = realm.query<AttendanceCorrectionRealm>("id == $0", requestId).first().find()
            ?: return ActionResult.Failure("Correction request not found.")
        val targetPeriod = snapshot.periods.firstOrNull { it.periodId == req.periodId } ?: snapshot.activePeriod
        val nextStatus = if (accept) AttendanceCorrectionStatus.ACCEPTED else AttendanceCorrectionStatus.REJECTED

        realm.write {
            findLatest(req)?.apply {
                statusName = nextStatus.name
                reviewerName = actor.fullName
                reviewerNote = note.trim().ifBlank { nextStatus.displayName }
            }
            if (accept) {
                val dayId = "${req.employeeId}|${req.workDateIso}"
                copyToRealm(AttendanceDayRealm().apply {
                    id = dayId
                    employeeId = req.employeeId
                    periodId = req.periodId
                    workDateIso = req.workDateIso
                    stateName = req.requestedStateName
                    sourceMethodName = InputSourceMethod.BUILT_IN_INPUT.name
                    sourceRef = req.id
                    verified = true
                    updatedBy = actor.fullName
                    updatedAtLabel = LocalDateTime.now().format(timeFormatter)
                }, UpdatePolicy.ALL)
            }
        }
        if (accept) {
            recomputePeriodInputFromAttendance(req.employeeId, targetPeriod, actor.fullName, req.id)
            markRunContributor(snapshot.activeRun.runId, actor.userId)
        }
        emitSystemNotice(
            title = "Attendance correction ${nextStatus.displayName.lowercase()}",
            subtitle = "${req.workDateIso}: ${note.trim().ifBlank { nextStatus.displayName }}",
            audienceTarget = "STAFF:${req.employeeId}",
            targetRoute = "attendance_calendar",
            priority = NoticePriority.IMPORTANT,
            statusTag = nextStatus.displayName,
            createdBy = actor.fullName
        )
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "${nextStatus.displayName} attendance correction ${req.id}",
            periodLabel = targetPeriod.label,
            referenceId = req.id,
            category = AuditCategory.PAYROLL,
            detailNote = "${req.employeeName} (${req.workDateIso}): ${note.trim().ifBlank { nextStatus.displayName }}"
        )
        return ActionResult.Success("Correction request ${nextStatus.displayName.lowercase()}.")
    }

    private suspend fun syncAttendanceDaysFromInput(
        input: PayrollInput,
        period: PayPeriod,
        actorName: String
    ) {
        val cutoffDay = if (period.periodId == "2026-12") 15 else period.totalDays
        val paidLeave = input.paidLeaveDays.coerceAtLeast(0)
        val unpaidLeave = input.unpaidLeaveDays.coerceAtLeast(0)
        val nowLabel = LocalDateTime.now().format(timeFormatter)

        realm.write {
            var remainingPaid = paidLeave
            var remainingUnpaid = unpaidLeave
            for (d in 1..cutoffDay) {
                val date = period.startDate.withDayOfMonth(d)
                val dow = date.dayOfWeek
                val state = when {
                    dow == java.time.DayOfWeek.SUNDAY -> AttendanceDayState.WEEKLY_OFF
                    remainingUnpaid > 0 -> {
                        remainingUnpaid--
                        AttendanceDayState.UNPAID_LEAVE
                    }
                    remainingPaid > 0 -> {
                        remainingPaid--
                        AttendanceDayState.PAID_LEAVE
                    }
                    input.payableDays == null -> AttendanceDayState.NOT_RECORDED
                    d <= (input.payableDays ?: cutoffDay) -> AttendanceDayState.PRESENT
                    else -> AttendanceDayState.ABSENT
                }
                copyToRealm(AttendanceDayRealm().apply {
                    id = "${input.employeeId}|$date"
                    employeeId = input.employeeId
                    periodId = period.periodId
                    workDateIso = date.toString()
                    stateName = state.name
                    sourceMethodName = input.sourceMethod.name
                    sourceRef = input.sourceRef
                    verified = input.status == InputStatus.APPROVED || !input.overtimeRequiresApproval
                    updatedBy = actorName
                    updatedAtLabel = nowLabel
                }, UpdatePolicy.ALL)
            }
        }
    }

    private data class DerivedAttendanceCounts(
        val payableDays: Int,
        val paidLeaveDays: Int,
        val unpaidLeaveDays: Int
    )

    private fun deriveAttendanceSummary(
        days: List<AttendanceDayRecord>,
        period: PayPeriod
    ): DerivedAttendanceCounts? {
        if (days.isEmpty()) return null
        val meaningfulMarks = days.any { it.state != AttendanceDayState.NOT_RECORDED }
        if (!meaningfulMarks) return null
        val unpaidCount = days.count {
            it.state == AttendanceDayState.UNPAID_LEAVE || it.state == AttendanceDayState.ABSENT
        }
        val paidCount = days.count { it.state == AttendanceDayState.PAID_LEAVE }
        val halfDays = days.count { it.state == AttendanceDayState.HALF_DAY }
        val payable = (period.totalDays - unpaidCount - (halfDays / 2)).coerceIn(0, period.totalDays)
        return DerivedAttendanceCounts(
            payableDays = payable,
            paidLeaveDays = paidCount,
            unpaidLeaveDays = unpaidCount
        )
    }

    private suspend fun recomputePeriodInputFromAttendance(
        employeeId: String,
        period: PayPeriod,
        actorName: String,
        refId: String
    ) {
        val days = realm.query<AttendanceDayRealm>(
            "employeeId == $0 AND periodId == $1",
            employeeId,
            period.periodId
        ).find().map { it.toDomain() }
        val derived = deriveAttendanceSummary(days, period) ?: return
        val existing = realm.query<PayrollInputRealm>(
            "periodId == $0 AND employeeId == $1",
            period.periodId,
            employeeId
        ).first().find()?.toDomain()

        val next = (existing ?: PayrollInput(
            id = "INP-${period.periodId}-$employeeId",
            employeeId = employeeId,
            periodId = period.periodId,
            payableDays = derived.payableDays,
            paidLeaveDays = derived.paidLeaveDays,
            unpaidLeaveDays = derived.unpaidLeaveDays,
            overtimeHours = 0,
            extraAllowance = BigDecimal.ZERO,
            extraDeduction = BigDecimal.ZERO,
            sourceMethod = InputSourceMethod.BUILT_IN_INPUT,
            sourceRef = refId,
            reasonNote = "Updated from attendance correction",
            createdBy = actorName,
            createdAt = LocalDateTime.now(),
            status = InputStatus.SUBMITTED
        )).copy(
            payableDays = derived.payableDays,
            paidLeaveDays = derived.paidLeaveDays,
            unpaidLeaveDays = derived.unpaidLeaveDays,
            sourceRef = refId,
            reasonNote = "Updated from attendance correction ($refId)",
            createdBy = actorName,
            createdAt = LocalDateTime.now()
        )
        realm.write {
            copyToRealm(PayrollInputRealm.fromDomain(next), UpdatePolicy.ALL)
        }
    }

    // ==================== Phase 2: Employee Lifecycle Governance ====================

    suspend fun updateEmployeeProfileWithReason(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        fullName: String,
        email: String,
        phone: String,
        department: Department,
        departmentNameOverride: String,
        departmentCode: String,
        designation: String,
        category: EmploymentCategory,
        changeReason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EDIT_EMPLOYEE_PAYROLL, "edit employee record") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val checkRes = InputValidationEngine.validateEmployeeIdentityFields(fullName, email, phone)
        if (checkRes is ValidationResult.Invalid) return ActionResult.Failure(checkRes.message)
        if (changeReason.trim().isEmpty()) return ActionResult.Failure("Enter a brief reason for this employee record change.")

        val empRealm = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")
        val beforeDept = empRealm.departmentName
        val cleanPhone = InputValidationEngine.normalizePhone(phone)
        val cleanDeptName = departmentNameOverride.ifBlank { department.displayName }
        val cleanDeptCode = departmentCode.ifBlank { department.defaultCode }

        realm.write {
            findLatest(empRealm)?.apply {
                this.fullName = fullName.trim()
                this.firstName = fullName.trim().split(" ").first()
                this.email = email.trim()
                this.phone = cleanPhone
                this.departmentName = cleanDeptName
                this.departmentCode = cleanDeptCode
                this.designation = designation.trim().ifEmpty { "Staff" }
                this.categoryName = category.name
            }
        }
        markSyncQueuedIfOffline(snapshot.preferences)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Edited employee file $employeeId",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.PAYROLL,
            detailNote = "Dept: $beforeDept -> $cleanDeptName | Reason: ${changeReason.trim()}"
        )
        return ActionResult.Success("Employee file updated and logged.")
    }

    suspend fun archiveEmployee(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        reason: String,
        effectiveDate: LocalDate,
        passwordConfirm: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.ARCHIVE_DELETE_EMPLOYEE, "archive employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (actor.staffId == employeeId) {
            return ActionResult.Failure("You cannot archive your own active administrator account.")
        }
        if (reason.trim().isEmpty()) return ActionResult.Failure("Select or enter a reason for archiving.")
        if (!verifyCurrentUserPassword(passwordConfirm)) {
            return ActionResult.Failure("Password confirmation failed.")
        }

        val empRealm = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")
        realm.write {
            findLatest(empRealm)?.apply {
                isArchived = true
                archiveReason = reason.trim()
                archivedAtIso = effectiveDate.toString()
                archivedBy = actor.fullName
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Archived employee $employeeId (${empRealm.fullName})",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.ACCESS,
            detailNote = "Effective $effectiveDate • Reason: ${reason.trim()}"
        )
        return ActionResult.Success("${empRealm.fullName} archived. Historical payslips and logs remain preserved.")
    }

    suspend fun reactivateEmployee(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        reason: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.ARCHIVE_DELETE_EMPLOYEE, "reactivate employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (reason.trim().isEmpty()) return ActionResult.Failure("Enter a reactivation note.")

        val empRealm = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")
        realm.write {
            findLatest(empRealm)?.apply {
                isArchived = false
                archiveReason = null
                archivedAtIso = null
                archivedBy = null
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Reactivated employee $employeeId (${empRealm.fullName})",
            periodLabel = snapshot.activePeriod.label,
            referenceId = employeeId,
            category = AuditCategory.ACCESS,
            detailNote = reason.trim()
        )
        return ActionResult.Success("${empRealm.fullName} restored to active payroll register.")
    }

    suspend fun attemptDeleteEmployee(
        snapshot: PayrollAppSnapshot,
        employeeId: String,
        passwordConfirm: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.ARCHIVE_DELETE_EMPLOYEE, "delete employee") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        if (!verifyCurrentUserPassword(passwordConfirm)) {
            return ActionResult.Failure("Password confirmation failed.")
        }

        val slipCount = realm.query<PayslipRealm>("employeeId == $0", employeeId).count().find()
        val revCount = realm.query<SalaryRevisionRealm>("employeeId == $0", employeeId).count().find()
        val inputCount = realm.query<PayrollInputRealm>("employeeId == $0", employeeId).count().find()
        val attCount = realm.query<AttendanceDayRealm>("employeeId == $0", employeeId).count().find()
        val auditCount = realm.query<AuditEventRealm>("referenceId == $0", employeeId).count().find()

        if (slipCount > 0 || revCount > 0 || inputCount > 0 || attCount > 0 || auditCount > 0) {
            return ActionResult.Failure(
                "Permanent deletion blocked: statutory retention records exist ($slipCount payslip(s), $inputCount payroll input(s), $attCount attendance day(s)). Use Archive instead."
            )
        }

        val empRealm = realm.query<EmployeeRealm>("employeeId == $0", employeeId).first().find()
            ?: return ActionResult.Failure("Employee not found.")
        val deletedName = empRealm.fullName
        realm.write {
            findLatest(empRealm)?.let { delete(it) }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Permanently deleted unused record $employeeId",
            periodLabel = "System",
            referenceId = employeeId,
            category = AuditCategory.ACCESS,
            detailNote = "Record had zero payslip, attendance, or audit retention dependencies ($deletedName)"
        )
        return ActionResult.Success("Unused draft employee $employeeId deleted.")
    }

    // ==================== Phase 2: Admin Governance (Departments, Notices, Recognition) ====================

    suspend fun saveDepartment(
        snapshot: PayrollAppSnapshot,
        existingId: String?,
        code: String,
        name: String,
        description: String,
        active: Boolean,
        defaultBasicRaw: String = "",
        defaultAllowancesRaw: String = ""
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_DEPARTMENTS, "manage departments") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        val cleanCode = code.trim().uppercase()
        val cleanName = name.trim()
        val deptRes = InputValidationEngine.validateDepartment(
            name = cleanName,
            code = cleanCode,
            existingDepartments = snapshot.departments,
            editingId = existingId
        )
        if (deptRes is ValidationResult.Invalid) return ActionResult.Failure(deptRes.message)

        val assignedActiveCount = snapshot.employees.count {
            !it.isArchived && (it.departmentCode.equals(cleanCode, true) || it.displayDepartmentName.equals(cleanName, true))
        }
        if (!active && assignedActiveCount > 0) {
            return ActionResult.Failure("Cannot deactivate $cleanName while $assignedActiveCount active staff belong to it.")
        }

        val (fallbackBasic, fallbackAllow) = CityCareSeedData.defaultDepartmentSalary(cleanCode)
        val basicVal = if (defaultBasicRaw.isBlank()) {
            fallbackBasic
        } else {
            MoneyFormatter.ofString(defaultBasicRaw)
                ?: return ActionResult.Failure("Enter a valid department basic salary in ₹.")
        }
        val allowVal = if (defaultAllowancesRaw.isBlank()) {
            fallbackAllow
        } else {
            MoneyFormatter.ofString(defaultAllowancesRaw)
                ?: return ActionResult.Failure("Enter valid department allowances in ₹.")
        }
        if (basicVal < BigDecimal.ZERO || allowVal < BigDecimal.ZERO) {
            return ActionResult.Failure("Default salary values cannot be negative.")
        }

        val idToUse = existingId ?: "DEPT-$cleanCode"
        val finalCode = existingId?.let { snapshot.departments.firstOrNull { d -> d.id == existingId }?.code } ?: cleanCode
        realm.write {
            copyToRealm(DepartmentRealm().apply {
                id = idToUse
                this.code = finalCode
                this.name = cleanName
                this.description = description.trim()
                this.active = active
                this.defaultBasicPlain = basicVal.toPlainString()
                this.defaultAllowancesPlain = allowVal.toPlainString()
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = if (existingId == null) "Created department $cleanName ($finalCode)" else "Updated department $cleanName",
            periodLabel = "Setup",
            referenceId = finalCode,
            category = AuditCategory.ACCESS,
            detailNote = "Active: $active • Base ${MoneyFormatter.formatInr(basicVal)} + ${MoneyFormatter.formatInr(allowVal)}"
        )
        return ActionResult.Success("Department $cleanName saved (${MoneyFormatter.formatInr(basicVal)} + ${MoneyFormatter.formatInr(allowVal)}).")
    }

    suspend fun saveDepartmentCategorySalary(
        snapshot: PayrollAppSnapshot,
        departmentCode: String,
        categoryName: String,
        basicRaw: String,
        allowancesRaw: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_DEPARTMENTS, "configure salary templates") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanCode = departmentCode.trim().uppercase()
        val cleanCat = categoryName.trim()
        if (cleanCode.isEmpty() || cleanCat.isEmpty()) {
            return ActionResult.Failure("Select both a department and an employment category.")
        }
        val basicVal = MoneyFormatter.ofString(basicRaw)
            ?: return ActionResult.Failure("Enter a valid basic salary in ₹.")
        val allowVal = MoneyFormatter.ofString(allowancesRaw)
            ?: return ActionResult.Failure("Enter valid allowances in ₹.")
        if (basicVal < BigDecimal.ZERO || allowVal < BigDecimal.ZERO) {
            return ActionResult.Failure("Salary components cannot be negative.")
        }
        val ruleId = "$cleanCode|$cleanCat"
        realm.write {
            copyToRealm(DepartmentCategorySalaryRealm().apply {
                id = ruleId
                this.departmentCode = cleanCode
                this.categoryName = cleanCat
                this.defaultBasicPlain = basicVal.toPlainString()
                this.defaultAllowancesPlain = allowVal.toPlainString()
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Updated $cleanCode × $cleanCat salary template",
            periodLabel = "Setup",
            referenceId = ruleId,
            category = AuditCategory.PAYROLL,
            detailNote = "Basic=${MoneyFormatter.formatInr(basicVal)}, Allowances=${MoneyFormatter.formatInr(allowVal)}"
        )
        return ActionResult.Success("Saved $cleanCode • $cleanCat (${MoneyFormatter.formatInr(basicVal)} + ${MoneyFormatter.formatInr(allowVal)}).")
    }

    suspend fun saveRolePermissionMatrix(
        snapshot: PayrollAppSnapshot,
        updatedMatrix: Map<UserRole, Set<Permission>>
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_USERS_ROLES, "update permission matrix") }
            .onFailure { return ActionResult.Failure(it.message ?: "Only administrators can modify the permission matrix.") }

        val resolved = RolePermissionPolicy.resolveWithGuardrails(updatedMatrix)
        realm.write {
            UserRole.entries.forEach { r ->
                val perms = resolved[r].orEmpty()
                copyToRealm(RolePermissionRealm().apply {
                    roleName = r.name
                    permissionsCsv = perms.joinToString(",") { it.name }
                }, UpdatePolicy.ALL)
            }
        }
        RolePermissionPolicy.setConfiguredPermissions(resolved)
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Updated Role Permission Matrix",
            periodLabel = "Security",
            referenceId = "RBAC-MATRIX",
            category = AuditCategory.ACCESS,
            detailNote = UserRole.entries.joinToString(" | ") { r -> "${r.name}:${resolved[r]?.size ?: 0}" }
        )
        return ActionResult.Success("Role permission matrix saved and enforced live.")
    }

    suspend fun resetRolePermissionMatrix(snapshot: PayrollAppSnapshot): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_USERS_ROLES, "reset permission matrix") }
            .onFailure { return ActionResult.Failure(it.message ?: "Only administrators can reset the permission matrix.") }

        val defaults = RolePermissionPolicy.defaultRolePermissions
        realm.write {
            UserRole.entries.forEach { r ->
                val perms = defaults[r].orEmpty()
                copyToRealm(RolePermissionRealm().apply {
                    roleName = r.name
                    permissionsCsv = perms.joinToString(",") { it.name }
                }, UpdatePolicy.ALL)
            }
        }
        RolePermissionPolicy.resetToDefaults()
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Reset Role Permission Matrix to defaults",
            periodLabel = "Security",
            referenceId = "RBAC-DEFAULT",
            category = AuditCategory.ACCESS,
            detailNote = "Restored baseline domain role matrix"
        )
        return ActionResult.Success("Restored default role permissions.")
    }

    suspend fun saveDesignation(
        snapshot: PayrollAppSnapshot,
        existingId: String?,
        name: String,
        departmentCode: String,
        active: Boolean
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_DEPARTMENTS, "manage designations") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return ActionResult.Failure("Designation name is required.")
        val idToUse = existingId ?: "DES-${(100..999).random()}"
        realm.write {
            copyToRealm(DesignationRealm().apply {
                id = idToUse
                this.name = cleanName
                this.departmentCode = departmentCode
                this.active = active
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = if (existingId == null) "Added designation $cleanName" else "Updated designation $cleanName",
            periodLabel = "Setup",
            referenceId = idToUse,
            category = AuditCategory.ACCESS,
            detailNote = "Department code: $departmentCode"
        )
        return ActionResult.Success("Designation $cleanName saved.")
    }

    suspend fun saveCategory(
        snapshot: PayrollAppSnapshot,
        existingId: String?,
        name: String,
        active: Boolean,
        defaultBasicRaw: String = "",
        defaultAllowancesRaw: String = ""
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_DEPARTMENTS, "manage employment categories") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return ActionResult.Failure("Category name is required.")
        val (fallbackBasic, fallbackAllow) = CityCareSeedData.defaultCategorySalary(cleanName)
        val basicVal = if (defaultBasicRaw.isBlank()) {
            fallbackBasic
        } else {
            MoneyFormatter.ofString(defaultBasicRaw)
                ?: return ActionResult.Failure("Enter a valid default basic salary in ₹.")
        }
        val allowVal = if (defaultAllowancesRaw.isBlank()) {
            fallbackAllow
        } else {
            MoneyFormatter.ofString(defaultAllowancesRaw)
                ?: return ActionResult.Failure("Enter valid default allowances in ₹.")
        }
        if (basicVal < BigDecimal.ZERO || allowVal < BigDecimal.ZERO) {
            return ActionResult.Failure("Default salary values cannot be negative.")
        }
        val idToUse = existingId ?: "CAT-${(100..999).random()}"
        realm.write {
            copyToRealm(EmploymentCategoryRealm().apply {
                id = idToUse
                this.name = cleanName
                this.active = active
                this.defaultBasicPlain = basicVal.toPlainString()
                this.defaultAllowancesPlain = allowVal.toPlainString()
            }, UpdatePolicy.ALL)
        }
        return ActionResult.Success("Category $cleanName saved (${MoneyFormatter.formatInr(basicVal)} + ${MoneyFormatter.formatInr(allowVal)}).")
    }

    suspend fun createAdminNotice(
        snapshot: PayrollAppSnapshot,
        title: String,
        body: String,
        audienceTarget: String,
        priority: NoticePriority,
        expiresDate: LocalDate?,
        requiresAck: Boolean
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_NOTICES, "publish notice") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val today = LocalDate.now()
        val noticeRes = InputValidationEngine.validateNotice(title, body, today, expiresDate)
        if (noticeRes is ValidationResult.Invalid) return ActionResult.Failure(noticeRes.message)

        val noticeId = "NOT-${(100..999).random()}"
        realm.write {
            copyToRealm(NoticeRealm().apply {
                id = noticeId
                this.title = title.trim()
                this.subtitle = body.trim().take(120)
                this.body = body.trim()
                this.statusTag = when (priority) {
                    NoticePriority.URGENT -> "Urgent"
                    NoticePriority.IMPORTANT -> "Important"
                    NoticePriority.NORMAL -> "Notice"
                }
                this.isActionNeeded = requiresAck || priority != NoticePriority.NORMAL
                this.isRead = false
                this.targetRoute = "notices"
                this.priorityName = priority.name
                this.audienceTarget = audienceTarget.ifBlank { "All employees" }
                this.publishDateIso = today.toString()
                this.expiresDateIso = expiresDate?.toString()
                this.requiresAck = requiresAck
                this.acknowledgedByCsv = ""
                this.createdBy = actor.fullName
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Published ${priority.displayName.lowercase()} notice: ${title.trim()}",
            periodLabel = "Notices",
            referenceId = noticeId,
            category = AuditCategory.ACCESS,
            detailNote = "Audience: $audienceTarget"
        )
        return ActionResult.Success("Notice published to $audienceTarget.")
    }

    suspend fun acknowledgeNotice(snapshot: PayrollAppSnapshot, noticeId: String): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        val notice = realm.query<NoticeRealm>("id == $0", noticeId).first().find()
            ?: return ActionResult.Failure("Notice not found.")
        val ackSet = notice.acknowledgedByCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        ackSet += actor.staffId
        realm.write {
            findLatest(notice)?.apply {
                acknowledgedByCsv = ackSet.joinToString(",")
                isRead = true
            }
        }
        return ActionResult.Success("Notice acknowledged.")
    }

    suspend fun addRecognition(
        snapshot: PayrollAppSnapshot,
        recipientEmployeeId: String,
        category: String,
        citation: String,
        quarterLabel: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.MANAGE_RECOGNITION, "add recognition") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }
        val emp = snapshot.employees.firstOrNull { it.employeeId == recipientEmployeeId }
            ?: return ActionResult.Failure("Select a valid staff member.")
        if (citation.trim().isEmpty()) return ActionResult.Failure("Enter a brief recognition citation.")

        val id = "REC-${(10..999).random()}"
        realm.write {
            copyToRealm(RecognitionRealm().apply {
                this.id = id
                this.recipientEmployeeId = emp.employeeId
                recipientName = emp.fullName
                departmentName = emp.displayDepartmentName
                this.category = category.ifBlank { "Patient care" }
                this.citation = citation.trim()
                this.quarterLabel = quarterLabel.ifBlank { "October to December 2026" }
                nominatedBy = actor.fullName
                approvedBy = actor.fullName
                dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM"))
                statusName = RecognitionStatus.APPROVED.name
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Added staff recognition for ${emp.fullName}",
            periodLabel = quarterLabel,
            referenceId = id,
            category = AuditCategory.ACCESS,
            detailNote = "$category — Non-pay recognition record"
        )
        return ActionResult.Success("Recognition posted for ${emp.fullName}.")
    }

    suspend fun disputeRecognition(
        snapshot: PayrollAppSnapshot,
        recognitionId: String,
        note: String
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        if (note.trim().isEmpty()) return ActionResult.Failure("Provide a reason for raising a concern.")
        val rec = realm.query<RecognitionRealm>("id == $0", recognitionId).first().find()
            ?: return ActionResult.Failure("Recognition record not found.")
        realm.write {
            findLatest(rec)?.apply {
                statusName = RecognitionStatus.DISPUTED.name
                disputeNote = "${actor.fullName}: ${note.trim()}"
            }
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Flagged recognition ${rec.id} for review",
            periodLabel = rec.quarterLabel,
            referenceId = rec.id,
            category = AuditCategory.ACCESS,
            detailNote = note.trim()
        )
        return ActionResult.Success("Recognition flagged for administrator review.")
    }

    // ==================== Phase 2: Export Center ====================

    fun buildExportPreview(snapshot: PayrollAppSnapshot, spec: ExportSpec): ExportPreviewPayload {
        val actor = snapshot.currentUser
        val canViewAudit = actor != null && RolePermissionPolicy.hasPermission(actor, Permission.VIEW_AUDIT_LOG)
        val periodInputs = realm.query<PayrollInputRealm>("periodId == $0", spec.periodId)
            .find().map { it.toDomain() }.associateBy { it.employeeId }
        val period = snapshot.periods.firstOrNull { it.periodId == spec.periodId } ?: snapshot.activePeriod
        val run = realm.query<PayrollRunRealm>("periodId == $0", spec.periodId).first().find()?.toDomain()
            ?: snapshot.activeRun
        val summaryForPeriod = if (period.periodId == snapshot.activePeriod.periodId) {
            snapshot.activeSummary
        } else {
            val readyArrears = snapshot.arrears.filter { it.status == EmployeeReadiness.READY }.groupBy { it.employeeId }
            PayrollCalculationEngine.calculateRun(
                period = period,
                run = run,
                employees = snapshot.employees,
                inputsByEmployeeId = periodInputs,
                approvedArrearsByEmployeeId = readyArrears,
                rules = snapshot.rules
            )
        }
        return ExportCenterEngine.buildPreview(
            spec = spec.copy(periodLabel = period.label),
            employees = snapshot.employees,
            summary = summaryForPeriod,
            allPayslips = snapshot.allPayslips,
            attendanceDays = snapshot.attendanceDays,
            revisions = snapshot.revisions,
            auditEvents = snapshot.auditEvents,
            importBatches = snapshot.importBatches,
            includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE,
            canViewAudit = canViewAudit
        )
    }

    suspend fun runExportAndSaveHistory(
        snapshot: PayrollAppSnapshot,
        spec: ExportSpec,
        launchPrint: Boolean = false
    ): ActionResult {
        val actor = snapshot.currentUser ?: return ActionResult.Failure("Session expired.")
        runCatching { RolePermissionPolicy.requirePermission(actor, Permission.EXPORT_RECORDS, "export records") }
            .onFailure { return ActionResult.Failure(it.message ?: "Permission denied.") }

        if (spec.dataset.requiresAdminOrAudit) {
            runCatching { RolePermissionPolicy.requirePermission(actor, Permission.VIEW_AUDIT_LOG, "export audit report") }
                .onFailure { return ActionResult.Failure(it.message ?: "Audit report requires Admin permission.") }
        }

        val preview = buildExportPreview(snapshot, spec)
        val run = realm.query<PayrollRunRealm>("periodId == $0", spec.periodId).first().find()?.toDomain()
            ?: snapshot.activeRun
        val fileRes = withContext(Dispatchers.IO) {
            ExportCenterEngine.exportFile(context, preview, run.state, actor.fullName)
        }
        val file = fileRes.getOrElse {
            return ActionResult.Failure(it.message ?: "Export generation failed.")
        }

        val maxSort = realm.query<ExportJobRealm>().sort("sortOrder", Sort.DESCENDING).first().find()?.sortOrder ?: 0L
        val jobId = "EXP-${(maxSort + 1).toString().padStart(3, '0')}"
        val formatLabel = if (launchPrint || spec.format == ExportFormat.PRINT) "Print / PDF" else spec.format.name
        realm.write {
            copyToRealm(ExportJobRealm().apply {
                id = jobId
                sortOrder = maxSort + 1L
                title = preview.title
                datasetType = spec.dataset.displayName
                format = formatLabel
                periodLabel = preview.spec.periodLabel
                recordCount = preview.totalRecordCount
                createdBy = actor.fullName
                timestampLabel = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
                filterSummary = preview.filterSummary
                status = "Completed"
                retentionNote = "Removed from this phone after 7 days"
                filePath = file.absolutePath
            }, UpdatePolicy.ALL)
        }
        recordAudit(
            actorName = actor.fullName,
            actionTitle = "Exported ${spec.dataset.displayName} ($formatLabel)",
            periodLabel = preview.spec.periodLabel,
            referenceId = jobId,
            category = AuditCategory.EXPORTS,
            detailNote = "${preview.totalRecordCount} records • ${preview.filterSummary}"
        )

        if (launchPrint || spec.format == ExportFormat.PRINT) {
            ExportCenterEngine.printExportPdf(context, file, preview.title)
                .onFailure { return ActionResult.Failure(it.message ?: "Print dialog failed.") }
            return ActionResult.Success("Print preview opened (${file.name}).")
        }

        PayslipPdfGenerator.shareFile(context, file, spec.format.mimeType, preview.title)
        return ActionResult.Success("Exported ${file.name} (${preview.totalRecordCount} records).")
    }

    private suspend fun emitSystemNotice(
        title: String,
        subtitle: String,
        audienceTarget: String,
        targetRoute: String,
        priority: NoticePriority,
        statusTag: String,
        createdBy: String,
        requiresAck: Boolean = false
    ) {
        val nid = "NTF-${System.currentTimeMillis() % 100000}-${(10..99).random()}"
        realm.write {
            copyToRealm(NoticeRealm().apply {
                id = nid
                this.title = title
                this.subtitle = subtitle
                this.body = subtitle
                this.statusTag = statusTag
                this.isActionNeeded = true
                this.isRead = false
                this.targetRoute = targetRoute
                this.priorityName = priority.name
                this.audienceTarget = audienceTarget
                this.publishDateIso = LocalDate.now().toString()
                this.expiresDateIso = LocalDate.now().plusDays(14).toString()
                this.requiresAck = requiresAck
                this.acknowledgedByCsv = ""
                this.createdBy = createdBy
            }, UpdatePolicy.ALL)
        }
    }

    private suspend fun markRunContributor(runId: String, contributorUserId: String) {
        val run = realm.query<PayrollRunRealm>("runId == $0", runId).first().find() ?: return
        val existing = run.contributorIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        if (contributorUserId in existing) return
        existing += contributorUserId
        realm.write {
            findLatest(run)?.contributorIdsCsv = existing.joinToString(",")
        }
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
        val rulesList: List<ComplianceRuleRealm>,
        val preferences: AppPreferencesRealm?,
        val batches: List<ImportBatchRealm>,
        val activePeriodId: String,
        val currentUserId: String?,
        val demoRoleOverride: UserRole? = null
    )

    private data class Phase2DbBundle(
        val departments: List<DepartmentRealm>,
        val designations: List<DesignationRealm>,
        val categories: List<EmploymentCategoryRealm>,
        val deptCatSalaries: List<DepartmentCategorySalaryRealm>,
        val rolePerms: List<RolePermissionRealm>,
        val attendanceDays: List<AttendanceDayRealm>,
        val corrections: List<AttendanceCorrectionRealm>,
        val recognitions: List<RecognitionRealm>,
        val exports: List<ExportJobRealm>
    )

    companion object {
        private val customRuleSeqRegex = Regex("^RULE-2027-(\\d+)$")

        fun parseRuleRevisionOrder(version: String): Int =
            customRuleSeqRegex.matchEntire(version.trim())?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        fun decodeDevices(encoded: String, fallbackLabel: String, currentDeviceId: String): List<RegisteredDeviceInfo> {
            val parsed = encoded.split(";;").mapNotNull { entry ->
                val p = entry.split("|")
                if (p.size >= 5) {
                    RegisteredDeviceInfo(
                        deviceId = p[0],
                        shortLabel = p[1],
                        fullDescription = p[2],
                        lastActiveLabel = p[3],
                        isCurrentDevice = p[4].toBoolean()
                    )
                } else null
            }
            return parsed.ifEmpty {
                listOf(
                    RegisteredDeviceInfo(
                        deviceId = currentDeviceId,
                        shortLabel = fallbackLabel.ifBlank { "This phone" },
                        fullDescription = fallbackLabel.ifBlank { "This registered Android device" },
                        lastActiveLabel = "Active now",
                        isCurrentDevice = true
                    )
                )
            }
        }

        fun encodeDevices(devices: List<RegisteredDeviceInfo>): String =
            devices.joinToString(";;") { d ->
                "${d.deviceId}|${d.shortLabel.replace("|", " ")}|${d.fullDescription.replace("|", " ")}|${d.lastActiveLabel}|${d.isCurrentDevice}"
            }

        fun decodeAndSaveAvatar(context: Context, staffId: String, uri: Uri): String? = runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sample = 1
            val maxDim = 512
            while (boundsOpts.outWidth / sample > maxDim * 2 || boundsOpts.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
            val finalBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }

            val dir = File(context.filesDir, "avatars").apply { mkdirs() }
            val dest = File(dir, "${staffId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(dest).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            finalBitmap.recycle()
            dest.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.getOrNull()
    }
}
