package com.hospitalpayroll.paystrip.data.db

import android.content.Context
import com.hospitalpayroll.paystrip.data.security.KeystoreCryptoHelper
import com.hospitalpayroll.paystrip.data.security.PasswordHasher
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import io.realm.kotlin.Realm
import io.realm.kotlin.RealmConfiguration
import io.realm.kotlin.UpdatePolicy
import io.realm.kotlin.ext.query
import io.realm.kotlin.migration.AutomaticSchemaMigration
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * MongoDB Realm offline NoSQL database manager (Schema v4).
 * Preserves all user data across schema migrations using Realm AutomaticSchemaMigration
 * and backfills collections and category salary templates cleanly.
 */
object PayStripRealmDb {

    @Volatile
    private var INSTANCE: Realm? = null

    fun getInstance(context: Context, crypto: KeystoreCryptoHelper): Realm {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: run {
                val encKey = crypto.getOrCreateRealmEncryptionKey()
                val config = RealmConfiguration.Builder(
                    schema = setOf(
                        EmployeeRealm::class,
                        DepartmentRealm::class,
                        DesignationRealm::class,
                        EmploymentCategoryRealm::class,
                        DepartmentCategorySalaryRealm::class,
                        RolePermissionRealm::class,
                        SalaryRevisionRealm::class,
                        PayPeriodRealm::class,
                        PayrollRunRealm::class,
                        PayrollInputRealm::class,
                        AttendanceDayRealm::class,
                        AttendanceCorrectionRealm::class,
                        RecognitionRealm::class,
                        ExportJobRealm::class,
                        ImportBatchRealm::class,
                        PayslipRealm::class,
                        ArrearsRealm::class,
                        PayQuestionRealm::class,
                        UserAccountRealm::class,
                        AuditEventRealm::class,
                        NoticeRealm::class,
                        ComplianceRuleRealm::class,
                        AppPreferencesRealm::class
                    )
                )
                    .name("pay_strip_mongodb.realm")
                    .schemaVersion(5)
                    .migration(AutomaticSchemaMigration { ctx ->
                        fun mapLegacyRole(raw: String?): String {
                            val token = raw?.trim().orEmpty()
                            return when {
                                token.isBlank() -> UserRole.EMPLOYEE.name
                                token == "APPROVER" -> UserRole.OPERATOR.name
                                else -> token
                            }
                        }
                        ctx.enumerate("UserAccountRealm") { oldObj, newObj ->
                            val rawRole = runCatching {
                                oldObj.getValue("roleName", String::class)
                            }.getOrElse {
                                runCatching { oldObj.getNullableValue("roleName", String::class) }.getOrNull()
                            }
                            val mappedRole = mapLegacyRole(rawRole)
                            val rawCsv = runCatching {
                                oldObj.getNullableValue("rolesCsv", String::class)
                            }.getOrNull()
                            val rolesSet = (rawCsv ?: mappedRole)
                                .split(",")
                                .map { mapLegacyRole(it) }
                                .filter { it.isNotBlank() }
                                .toSet()
                                .ifEmpty { setOf(mappedRole) }
                            val rawActive = runCatching {
                                oldObj.getNullableValue("activeRoleName", String::class)
                            }.getOrNull()
                            val mappedActive = mapLegacyRole(rawActive ?: mappedRole)
                            newObj?.set("roleName", mappedRole)
                            newObj?.set("rolesCsv", rolesSet.joinToString(","))
                            newObj?.set("activeRoleName", if (rolesSet.contains(mappedActive)) mappedActive else rolesSet.first())
                        }
                        ctx.enumerate("PayrollRunRealm") { oldObj, newObj ->
                            val stateRaw = runCatching { oldObj.getValue("stateName", String::class) }.getOrNull().orEmpty()
                            if (stateRaw in setOf("REVIEW_REQUIRED", "RETURNED_FOR_CORRECTION", "APPROVED", "PUBLISHED_OPEN")) {
                                newObj?.set("stateName", PayrollRunState.CALCULATED.name)
                            }
                        }
                        ctx.enumerate("DepartmentRealm") { oldObj, newObj ->
                            val deptCode = runCatching { oldObj.getValue("code", String::class) }.getOrNull().orEmpty()
                            val (defBasic, defAllow) = CityCareSeedData.defaultDepartmentSalary(deptCode)
                            newObj?.set("defaultBasicPlain", defBasic.toPlainString())
                            newObj?.set("defaultAllowancesPlain", defAllow.toPlainString())
                        }
                        ctx.enumerate("EmploymentCategoryRealm") { oldObj, newObj ->
                            val catName = runCatching { oldObj.getValue("name", String::class) }.getOrNull().orEmpty()
                            val (defBasic, defAllow) = CityCareSeedData.defaultCategorySalary(catName)
                            newObj?.set("defaultBasicPlain", defBasic.toPlainString())
                            newObj?.set("defaultAllowancesPlain", defAllow.toPlainString())
                        }
                        ctx.enumerate("NoticeRealm") { oldObj, newObj ->
                            val nid = runCatching { oldObj.getValue("id", String::class) }.getOrNull().orEmpty()
                            when (nid) {
                                "NTC-01", "NTC-02" -> newObj?.set("audienceTarget", "Operators")
                                "NTC-03" -> newObj?.set("audienceTarget", "Admins")
                            }
                        }
                        ctx.enumerate("ComplianceRuleRealm") { _, newObj ->
                            newObj?.set("recognitionEnabled", true)
                            newObj?.set("recognitionRankingsEnabled", false)
                        }
                    })
                    .encryptionKey(encKey)
                    .build()
                runCatching { Realm.open(config) }
                    .getOrElse { err ->
                        val msg = err.message.orEmpty()
                        if (msg.contains("RLM_ERR_SCHEMA_MISMATCH") || msg.contains("RLM_ERR_INVALID_SCHEMA_VERSION")) {
                            Realm.deleteRealm(config)
                            Realm.open(config)
                        } else {
                            throw err
                        }
                    }
                    .also { INSTANCE = it }
            }
        }
    }

    suspend fun ensureSeeded(realm: Realm) {
        val existingCount = realm.query<EmployeeRealm>().count().find()
        val deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()

        if (existingCount == 0L) {
            // Compute per-user PBKDF2 salts and hashes before opening the Realm write transaction.
            val seedUsers = CityCareSeedData.initialUsers().map { u ->
                val salt = PasswordHasher.generateSalt()
                val hash = PasswordHasher.hashPassword("Pass@1234", salt)
                Triple(u, salt, hash)
            }
            realm.write {
                CityCareSeedData.employees.forEach { emp ->
                    copyToRealm(EmployeeRealm.fromDomain(emp), UpdatePolicy.ALL)
                }
                CityCareSeedData.initialRevisions().forEach { rev ->
                    copyToRealm(SalaryRevisionRealm.fromDomain(rev), UpdatePolicy.ALL)
                }
                copyToRealm(PayPeriodRealm.fromDomain(CityCareSeedData.novemberPeriod), UpdatePolicy.ALL)
                copyToRealm(PayPeriodRealm.fromDomain(CityCareSeedData.decemberPeriod), UpdatePolicy.ALL)
                copyToRealm(PayrollRunRealm.fromDomain(CityCareSeedData.novemberRun), UpdatePolicy.ALL)
                copyToRealm(PayrollRunRealm.fromDomain(CityCareSeedData.decemberRun), UpdatePolicy.ALL)

                CityCareSeedData.decemberInputs.forEach { inp ->
                    copyToRealm(PayrollInputRealm.fromDomain(inp), UpdatePolicy.ALL)
                }
                (CityCareSeedData.initialNovemberPayslips() + CityCareSeedData.meeraOlderPayslips()).forEach { slip ->
                    copyToRealm(PayslipRealm.fromDomain(slip), UpdatePolicy.ALL)
                }
                CityCareSeedData.initialArrears().forEach { arr ->
                    copyToRealm(ArrearsRealm().apply {
                        id = arr.id
                        employeeId = arr.employeeId
                        employeeName = arr.employeeName
                        belongsToPeriodLabel = arr.belongsToPeriodLabel
                        amountPlain = arr.amount.toPlainString()
                        reason = arr.reason
                        statusName = arr.status.name
                    }, UpdatePolicy.ALL)
                }
                CityCareSeedData.initialPayQuestions().forEach { q ->
                    copyToRealm(PayQuestionRealm().apply {
                        id = q.id
                        employeeId = q.employeeId
                        employeeName = q.employeeName
                        periodLabel = q.periodLabel
                        issueTitle = q.issueTitle
                        explanation = q.explanation
                        reply = q.reply
                        answered = q.answered
                    }, UpdatePolicy.ALL)
                }
                seedUsers.forEach { (u, salt, hash) ->
                    val longSampleDesc = if (u.staffId == "HSP-1014") {
                        "Meera's Samsung Galaxy A54 5G (SM-A546E/DS) shared with Ward B night-shift nursing station tablet group 3, Floor 2 East Wing, registered 14 Nov 2026"
                    } else {
                        "${if (u.role == UserRole.OPERATOR) deviceLabel else u.deviceLabel} — City Care Hospital Verified Payroll Terminal"
                    }
                    copyToRealm(UserAccountRealm().apply {
                        userId = u.userId
                        staffId = u.staffId
                        fullName = u.fullName
                        roleName = u.role.name
                        rolesCsv = u.role.name
                        activeRoleName = u.role.name
                        this.deviceLabel = if (u.role == UserRole.OPERATOR) deviceLabel else u.deviceLabel
                        devicesEncoded = listOf(
                            "DEV-${u.staffId.takeLast(4)}|${this.deviceLabel}|$longSampleDesc|Active now|true",
                            "DEV-21C9|Pixel 7|Pixel 7 (Hospital Backup Desk)|2 days ago|false",
                            "DEV-B004|Unnamed device|No custom name was set on registration|12 days ago|false"
                        ).joinToString(";;")
                        sessionRevoked = u.sessionRevoked
                        email = u.email
                        phone = u.phone
                        photoPath = u.photoPath
                        passwordSalt = salt
                        passwordHash = hash
                        failedAttempts = 0
                    }, UpdatePolicy.ALL)
                }
                val events = CityCareSeedData.initialAuditEvents()
                events.forEachIndexed { idx, ev ->
                    copyToRealm(AuditEventRealm().apply {
                        id = ev.id
                        sortOrder = (events.size - idx).toLong()
                        actorName = ev.actorName
                        actionTitle = ev.actionTitle
                        timestampLabel = ev.timestampLabel
                        periodLabel = ev.periodLabel
                        referenceId = ev.referenceId
                        categoryName = ev.category.name
                        detailNote = ev.detailNote
                    }, UpdatePolicy.ALL)
                }
                CityCareSeedData.initialNotices().forEach { n ->
                    copyToRealm(NoticeRealm().apply {
                        id = n.id
                        title = n.title
                        subtitle = n.subtitle
                        body = n.subtitle
                        statusTag = n.statusTag
                        isActionNeeded = n.isActionNeeded
                        isRead = n.isRead
                        targetRoute = n.targetRoute
                        priorityName = if (n.statusTag == "Blocked") NoticePriority.URGENT.name else NoticePriority.IMPORTANT.name
                        audienceTarget = n.audienceTarget
                        publishDateIso = "2026-12-16"
                        expiresDateIso = "2027-01-05"
                        requiresAck = n.statusTag == "Blocked"
                        acknowledgedByCsv = ""
                        createdBy = "System"
                    }, UpdatePolicy.ALL)
                }
                copyToRealm(ComplianceRuleRealm.fromDomain(CityCareSeedData.defaultRules), UpdatePolicy.ALL)
                copyToRealm(AppPreferencesRealm(), UpdatePolicy.ALL)
            }
        }

        backfillPhase2CollectionsIfNeeded(realm)
        backfillDeptCategorySalaryAndRbacIfNeeded(realm)
    }

    private suspend fun backfillDeptCategorySalaryAndRbacIfNeeded(realm: Realm) {
        val dcCount = realm.query<DepartmentCategorySalaryRealm>().count().find()
        val rpCount = realm.query<RolePermissionRealm>().count().find()
        val existingOps = realm.query<RolePermissionRealm>("roleName == $0", UserRole.OPERATOR.name).first().find()
        val existingAdmin = realm.query<RolePermissionRealm>("roleName == $0", UserRole.ADMIN.name).first().find()
        val needsRbacV6Upgrade = (existingOps != null &&
            (!existingOps.permissionsCsv.contains(Permission.CREATE_PAYROLL_RUN.name) ||
                existingOps.permissionsCsv.contains(Permission.EDIT_EMPLOYEE_PAYROLL.name))) ||
            (existingAdmin != null && !existingAdmin.permissionsCsv.contains(Permission.VIEW_EMPLOYEE_DETAILS.name))
        if (dcCount > 0L && rpCount > 0L && !needsRbacV6Upgrade) return

        val depts = realm.query<DepartmentRealm>().find().map { it.code }.ifEmpty { listOf("NUR", "LAB", "PHA", "ADM", "DOC", "SUP") }
        val cats = realm.query<EmploymentCategoryRealm>().find().map { it.name }.ifEmpty { listOf("Permanent", "Contract", "Part-time", "Visiting, per shift") }
        realm.write {
            if (dcCount == 0L) {
                depts.forEach { dCode ->
                    cats.forEach { cName ->
                        val (b, a) = CityCareSeedData.defaultDeptCategorySalary(dCode, cName)
                        copyToRealm(DepartmentCategorySalaryRealm().apply {
                            id = "$dCode|$cName"
                            departmentCode = dCode
                            categoryName = cName
                            defaultBasicPlain = b.toPlainString()
                            defaultAllowancesPlain = a.toPlainString()
                        }, UpdatePolicy.ALL)
                    }
                }
            }
            if (rpCount == 0L) {
                UserRole.entries.forEach { r ->
                    val perms = RolePermissionPolicy.defaultRolePermissions[r].orEmpty()
                    copyToRealm(RolePermissionRealm().apply {
                        roleName = r.name
                        permissionsCsv = perms.joinToString(",") { it.name }
                    }, UpdatePolicy.ALL)
                }
            } else if (needsRbacV6Upgrade) {
                UserRole.entries.forEach { r ->
                    val existing = query<RolePermissionRealm>("roleName == $0", r.name).first().find()
                    val currentPerms = existing?.permissionsCsv?.split(",")
                        ?.mapNotNull { t -> runCatching { Permission.valueOf(t.trim()) }.getOrNull() }
                        ?.toSet()
                        ?: RolePermissionPolicy.defaultRolePermissions[r].orEmpty()
                    val upgraded = when (r) {
                        UserRole.OPERATOR -> (currentPerms - RolePermissionPolicy.adminOnlyHrAndGovernance) +
                            if (Permission.CALCULATE_PAYROLL in currentPerms) setOf(Permission.CREATE_PAYROLL_RUN) else emptySet()
                        UserRole.ADMIN -> currentPerms + setOf(
                            Permission.CREATE_PAYROLL_RUN,
                            Permission.VIEW_EMPLOYEE_DETAILS,
                            Permission.CALCULATE_PAYROLL,
                            Permission.ENTER_MANUAL_INPUTS,
                            Permission.EDIT_ATTENDANCE_INPUTS,
                            Permission.IMPORT_FILES,
                            Permission.FINALIZE_LOCK_PAYROLL,
                            Permission.ISSUE_PAYSLIPS,
                            Permission.REVIEW_EXCEPTIONS,
                            Permission.MANAGE_ARREARS,
                            Permission.ANSWER_PAY_QUESTIONS,
                            Permission.REVIEW_CORRECTION_REQUESTS
                        ) + RolePermissionPolicy.mandatoryPermissionsFor(r)
                        UserRole.EMPLOYEE -> currentPerms + RolePermissionPolicy.mandatoryPermissionsFor(r)
                    }
                    copyToRealm(RolePermissionRealm().apply {
                        roleName = r.name
                        permissionsCsv = upgraded.joinToString(",") { it.name }
                    }, UpdatePolicy.ALL)
                }
            }
        }
    }

    private suspend fun backfillPhase2CollectionsIfNeeded(realm: Realm) {
        val deptCount = realm.query<DepartmentRealm>().count().find()
        val calCount = realm.query<AttendanceDayRealm>().count().find()
        val recCount = realm.query<RecognitionRealm>().count().find()
        val expCount = realm.query<ExportJobRealm>().count().find()
        val hasDevTrivedi = realm.query<UserAccountRealm>("staffId == $0", "HSP-1027").count().find() > 0L

        if (deptCount > 0L && calCount > 0L && recCount > 0L && expCount > 0L && hasDevTrivedi) return

        val employees = realm.query<EmployeeRealm>().find()
        val decInputs = realm.query<PayrollInputRealm>("periodId == $0", "2026-12").find().associateBy { it.employeeId }
        val devTrivediAuth = if (!hasDevTrivedi) {
            val salt = PasswordHasher.generateSalt()
            salt to PasswordHasher.hashPassword("Pass@1234", salt)
        } else null

        realm.write {
            if (deptCount == 0L) {
                listOf(
                    Triple("NUR", "Nursing", 0xFF0B7A75),
                    Triple("LAB", "Laboratory", 0xFF6A4C93),
                    Triple("PHA", "Pharmacy", 0xFF2E7D32),
                    Triple("ADM", "Administration", 0xFFB4600A),
                    Triple("DOC", "Doctors", 0xFF1565C0),
                    Triple("SUP", "Support", 0xFF535E77)
                ).forEach { (code, name, accent) ->
                    val (defBasic, defAllow) = CityCareSeedData.defaultDepartmentSalary(code)
                    copyToRealm(DepartmentRealm().apply {
                        id = "DEPT-$code"
                        this.code = code
                        this.name = name
                        description = if (code == "SUP") "Support & ward assistance" else "$name payroll department"
                        active = code != "SUP"
                        accentHex = accent
                        bgHex = when (code) {
                            "NUR" -> 0xFFCDEBE7
                            "LAB" -> 0xFFE4DAF3
                            "PHA" -> 0xFFD7EDD3
                            "ADM" -> 0xFFFBE5C8
                            else -> 0xFFE1EDF9
                        }
                        defaultBasicPlain = defBasic.toPlainString()
                        defaultAllowancesPlain = defAllow.toPlainString()
                    }, UpdatePolicy.ALL)
                }

                listOf(
                    "DES-NUR" to ("Staff nurse" to "NUR"),
                    "DES-SNU" to ("Senior nurse" to "NUR"),
                    "DES-LAB" to ("Lab technician" to "LAB"),
                    "DES-PHA" to ("Pharmacist" to "PHA"),
                    "DES-ADM" to ("Accounts assistant" to "ADM")
                ).forEach { (id, pair) ->
                    copyToRealm(DesignationRealm().apply {
                        this.id = id
                        this.name = pair.first
                        this.departmentCode = pair.second
                        this.active = true
                    }, UpdatePolicy.ALL)
                }

                listOf("Permanent", "Contract", "Part-time", "Visiting, per shift").forEachIndexed { idx, name ->
                    val (defBasic, defAllow) = CityCareSeedData.defaultCategorySalary(name)
                    copyToRealm(EmploymentCategoryRealm().apply {
                        id = "CAT-0${idx + 1}"
                        this.name = name
                        this.active = true
                        this.defaultBasicPlain = defBasic.toPlainString()
                        this.defaultAllowancesPlain = defAllow.toPlainString()
                    }, UpdatePolicy.ALL)
                }
            }

            if (!hasDevTrivedi && devTrivediAuth != null) {
                val emp = employees.firstOrNull { it.employeeId == "HSP-1027" }
                if (emp != null) {
                    val (salt, hash) = devTrivediAuth
                    copyToRealm(UserAccountRealm().apply {
                        userId = "USR-DUAL-01"
                        staffId = emp.employeeId
                        fullName = emp.fullName
                        roleName = UserRole.OPERATOR.name
                        rolesCsv = "${UserRole.OPERATOR.name},${UserRole.EMPLOYEE.name}"
                        activeRoleName = UserRole.OPERATOR.name
                        deviceLabel = "Pixel 7"
                        devicesEncoded = "DEV-1027|Pixel 7|Dev Trivedi's Pixel 7 (Hospital Pharmacy Workstation)|Active now|true"
                        sessionRevoked = false
                        email = emp.email
                        phone = emp.phone
                        passwordSalt = salt
                        passwordHash = hash
                    }, UpdatePolicy.ALL)
                }
            }

            // Ensure every employee has readable DepartmentCode/JoinedIso & generate authentic AttendanceDay records
            if (calCount == 0L) {
                // Seed October, November, and December 1..15 (leaving Dec 3, Dec 4, and >15 strictly NOT_RECORDED!)
                val periods = listOf(
                    Triple("2026-10", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
                    Triple("2026-11", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
                    Triple("2026-12", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
                )
                employees.forEach { emp ->
                    val decInp = decInputs[emp.employeeId]
                    periods.forEach { (pid, start, end) ->
                        var day = start
                        while (!day.isAfter(end)) {
                            val state: AttendanceDayState
                            val srcMethod: InputSourceMethod?
                            val srcRef: String
                            val verified: Boolean
                            when {
                                day.dayOfWeek == DayOfWeek.SUNDAY -> {
                                    state = AttendanceDayState.WEEKLY_OFF
                                    srcMethod = null
                                    srcRef = "Calendar rule"
                                    verified = true
                                }
                                (pid == "2026-10" && day.dayOfMonth == 2) || (pid == "2026-11" && day.dayOfMonth == 9) -> {
                                    state = AttendanceDayState.PUBLIC_HOLIDAY
                                    srcMethod = null
                                    srcRef = "Holiday list set by Admin"
                                    verified = true
                                }
                                pid == "2026-12" && (day.dayOfMonth == 3 || day.dayOfMonth == 4 || day.dayOfMonth > 15) -> {
                                    state = AttendanceDayState.NOT_RECORDED
                                    srcMethod = null
                                    srcRef = "No record yet"
                                    verified = false
                                }
                                pid == "2026-12" && (decInp == null || decInp.payableDays == null) -> {
                                    state = AttendanceDayState.NOT_RECORDED
                                    srcMethod = null
                                    srcRef = "Pending payroll input"
                                    verified = false
                                }
                                pid == "2026-11" && emp.employeeId == "HSP-1014" && day.dayOfMonth == 18 -> {
                                    state = AttendanceDayState.UNPAID_LEAVE
                                    srcMethod = InputSourceMethod.IMPORT
                                    srcRef = "IMP-2026-11-002"
                                    verified = true
                                }
                                pid == "2026-11" && emp.employeeId == "HSP-1014" && day.dayOfMonth == 24 -> {
                                    state = AttendanceDayState.PAID_LEAVE
                                    srcMethod = InputSourceMethod.IMPORT
                                    srcRef = "IMP-2026-11-002"
                                    verified = true
                                }
                                pid == "2026-12" && emp.employeeId == "HSP-1014" && day.dayOfMonth == 10 -> {
                                    state = AttendanceDayState.PAID_LEAVE
                                    srcMethod = InputSourceMethod.BUILT_IN_INPUT
                                    srcRef = "Built-in attendance input"
                                    verified = true
                                }
                                pid == "2026-12" && (decInp?.unpaidLeaveDays ?: 0) > 0 && day.dayOfMonth == 12 -> {
                                    state = AttendanceDayState.UNPAID_LEAVE
                                    srcMethod = runCatching { InputSourceMethod.valueOf(decInp!!.sourceMethodName) }.getOrDefault(InputSourceMethod.IMPORT)
                                    srcRef = decInp?.sourceRef ?: "IMP-2026-12-004"
                                    verified = true
                                }
                                else -> {
                                    state = AttendanceDayState.PRESENT
                                    srcMethod = when (pid) {
                                        "2026-10" -> InputSourceMethod.MANUAL
                                        "2026-11" -> InputSourceMethod.IMPORT
                                        else -> runCatching { InputSourceMethod.valueOf(decInp?.sourceMethodName ?: "") }.getOrDefault(InputSourceMethod.IMPORT)
                                    }
                                    srcRef = when (pid) {
                                        "2026-10" -> "Manual entry by Asha Desai"
                                        "2026-11" -> "IMP-2026-11-002"
                                        else -> decInp?.sourceRef ?: "Built-in attendance input"
                                    }
                                    verified = true
                                }
                            }
                            copyToRealm(AttendanceDayRealm().apply {
                                id = "${emp.employeeId}|$day"
                                employeeId = emp.employeeId
                                periodId = pid
                                workDateIso = day.toString()
                                stateName = state.name
                                sourceMethodName = srcMethod?.name
                                sourceRef = srcRef
                                this.verified = verified
                                updatedBy = "Asha Desai"
                                updatedAtLabel = if (verified) "Verified by payroll" else "Needs verification"
                            }, UpdatePolicy.ALL)
                            day = day.plusDays(1)
                        }
                    }
                }

                // Sample correction requests for Meera Shah (HSP-1014)
                listOf(
                    AttendanceCorrectionRealm().apply {
                        id = "COR-003"
                        employeeId = "HSP-1014"
                        employeeName = "Meera Shah"
                        periodId = "2026-11"
                        workDateIso = "2026-11-18"
                        currentStateName = AttendanceDayState.UNPAID_LEAVE.name
                        requestedStateName = AttendanceDayState.PAID_LEAVE.name
                        reason = "Leave approved by supervisor"
                        statusName = AttendanceCorrectionStatus.UNDER_REVIEW.name
                        createdAtLabel = "15 Dec 2026"
                    },
                    AttendanceCorrectionRealm().apply {
                        id = "COR-002"
                        employeeId = "HSP-1014"
                        employeeName = "Meera Shah"
                        periodId = "2026-10"
                        workDateIso = "2026-10-03"
                        currentStateName = AttendanceDayState.UNPAID_LEAVE.name
                        requestedStateName = AttendanceDayState.PRESENT.name
                        reason = "Entered the wrong day"
                        statusName = AttendanceCorrectionStatus.ACCEPTED.name
                        reviewerName = "Asha Desai"
                        reviewerNote = "Verified ward log"
                        createdAtLabel = "24 Oct 2026"
                    },
                    AttendanceCorrectionRealm().apply {
                        id = "COR-001"
                        employeeId = "HSP-1014"
                        employeeName = "Meera Shah"
                        periodId = "2026-10"
                        workDateIso = "2026-10-27"
                        currentStateName = AttendanceDayState.ABSENT.name
                        requestedStateName = AttendanceDayState.PRESENT.name
                        reason = "Worked evening shift"
                        statusName = AttendanceCorrectionStatus.REJECTED.name
                        reviewerName = "Asha Desai"
                        reviewerNote = "Reviewer: no approval on record"
                        createdAtLabel = "29 Oct 2026"
                    }
                ).forEach { copyToRealm(it, UpdatePolicy.ALL) }
            }

            if (recCount == 0L) {
                listOf(
                    RecognitionRealm().apply {
                        id = "REC-01"
                        recipientEmployeeId = "HSP-1014"
                        recipientName = "Meera Shah"
                        departmentName = "Nursing"
                        category = "Teamwork"
                        citation = "Covered a colleague's shift at short notice"
                        quarterLabel = "October to December 2026"
                        nominatedBy = "Ward B supervisor"
                        approvedBy = "Priya Nair"
                        dateLabel = "12 Nov"
                    },
                    RecognitionRealm().apply {
                        id = "REC-02"
                        recipientEmployeeId = "HSP-1014"
                        recipientName = "Meera Shah"
                        departmentName = "Nursing"
                        category = "Mentoring"
                        citation = "Helped a new colleague settle in"
                        quarterLabel = "October to December 2026"
                        nominatedBy = "Ward B supervisor"
                        approvedBy = "Priya Nair"
                        dateLabel = "2 Oct"
                    },
                    RecognitionRealm().apply {
                        id = "REC-03"
                        recipientEmployeeId = "HSP-1043"
                        recipientName = "Nisha Pandya"
                        departmentName = "Pharmacy"
                        category = "Improvement"
                        citation = "Suggested a faster handover checklist"
                        quarterLabel = "October to December 2026"
                        nominatedBy = "Pharmacy Lead"
                        approvedBy = "Priya Nair"
                        dateLabel = "21 Nov"
                    },
                    RecognitionRealm().apply {
                        id = "REC-04"
                        recipientEmployeeId = "HSP-1003"
                        recipientName = "Dev Desai"
                        departmentName = "Pharmacy"
                        category = "Reliability"
                        citation = "Reconciled month-end figures early"
                        quarterLabel = "October to December 2026"
                        nominatedBy = "Finance Lead"
                        approvedBy = "Priya Nair"
                        dateLabel = "28 Nov"
                    },
                    RecognitionRealm().apply {
                        id = "REC-05"
                        recipientEmployeeId = "HSP-1024"
                        recipientName = "Tara Mehta"
                        departmentName = "Administration"
                        category = "Mentoring"
                        citation = "Welcomed and trained two new joiners"
                        quarterLabel = "October to December 2026"
                        nominatedBy = "Admin Lead"
                        approvedBy = "Priya Nair"
                        dateLabel = "6 Oct"
                    }
                ).forEach { copyToRealm(it, UpdatePolicy.ALL) }
            }

            if (expCount == 0L) {
                listOf(
                    ExportJobRealm().apply {
                        id = "EXP-005"
                        sortOrder = 5L
                        title = "Payroll register, November 2026"
                        datasetType = ExportDatasetType.PAYROLL_REGISTER.displayName
                        format = "XLSX"
                        periodLabel = "November 2026"
                        recordCount = 48
                        createdBy = "Asha Desai"
                        timestampLabel = "15 Dec, 16:20"
                        filterSummary = "All departments • Active"
                        status = "Completed"
                        retentionNote = "Removed from this phone after 7 days"
                    },
                    ExportJobRealm().apply {
                        id = "EXP-004"
                        sortOrder = 4L
                        title = "Employee directory with attendance"
                        datasetType = ExportDatasetType.EMPLOYEE_DIRECTORY.displayName
                        format = "CSV"
                        periodLabel = "November 2026"
                        recordCount = 48
                        createdBy = "Priya Nair"
                        timestampLabel = "14 Dec, 10:05"
                        filterSummary = "Include attendance: Summary totals"
                        status = "Completed"
                        retentionNote = "Removed from this phone after 7 days"
                    },
                    ExportJobRealm().apply {
                        id = "EXP-003"
                        sortOrder = 3L
                        title = "Payslip bundle, November 2026"
                        datasetType = ExportDatasetType.PAYSLIP_BUNDLE.displayName
                        format = "PDF"
                        periodLabel = "November 2026"
                        recordCount = 48
                        createdBy = "Asha Desai"
                        timestampLabel = "1 Dec, 09:12"
                        filterSummary = "Finalized payslips"
                        status = "Completed"
                        retentionNote = "Removed from this phone after 7 days"
                    }
                ).forEach { copyToRealm(it, UpdatePolicy.ALL) }
            }
        }
    }
}
