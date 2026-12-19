package com.hospitalpayroll.paystrip.data.db

import android.content.Context
import com.hospitalpayroll.paystrip.data.security.KeystoreCryptoHelper
import com.hospitalpayroll.paystrip.data.security.PasswordHasher
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import io.realm.kotlin.Realm
import io.realm.kotlin.RealmConfiguration
import io.realm.kotlin.UpdatePolicy
import io.realm.kotlin.ext.query

/**
 * MongoDB Realm offline NoSQL database manager.
 * Stores all payroll collections in an AES-encrypted local Realm file
 * whose 64-byte key is protected by Android Keystore.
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
                        SalaryRevisionRealm::class,
                        PayPeriodRealm::class,
                        PayrollRunRealm::class,
                        PayrollInputRealm::class,
                        ImportBatchRealm::class,
                        PayslipRealm::class,
                        ArrearsRealm::class,
                        PayQuestionRealm::class,
                        UserAccountRealm::class,
                        AuditEventRealm::class,
                        NoticeRealm::class,
                        ComplianceRuleRealm::class,
                        AppPreferencesRealm::class,
                        AttendanceDayRealm::class,
                        AttendanceCorrectionRealm::class,
                        EmployeeReviewRealm::class,
                        DepartmentMetaRealm::class,
                        ExportHistoryRealm::class,
                        RecognitionRealm::class
                    )
                )
                    .name("pay_strip_mongodb.realm")
                    .schemaVersion(2)
                    .deleteRealmIfMigrationNeeded()
                    .encryptionKey(encKey)
                    .build()
                Realm.open(config).also { INSTANCE = it }
            }
        }
    }

    suspend fun ensureSeeded(realm: Realm) {
        val existingCount = realm.query<EmployeeRealm>().count().find()
        val deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()

        if (existingCount == 0L) {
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
                CityCareSeedData.initialUsers().forEach { u ->
                    val salt = PasswordHasher.generateSalt()
                    // Real PBKDF2-HMAC-SHA256 password hash (default seeded password: "Pass@1234")
                    val hash = PasswordHasher.hashPassword("Pass@1234", salt)
                    copyToRealm(UserAccountRealm().apply {
                        userId = u.userId
                        staffId = u.staffId
                        fullName = u.fullName
                        roleName = u.role.name
                        this.deviceLabel = if (u.role == com.hospitalpayroll.paystrip.domain.model.UserRole.OPERATOR) deviceLabel else u.deviceLabel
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
                        statusTag = n.statusTag
                        isActionNeeded = n.isActionNeeded
                        isRead = n.isRead
                        targetRoute = n.targetRoute
                        priorityName = n.priority.name
                        requiresAck = n.requiresAck
                        acknowledged = n.acknowledged
                    }, UpdatePolicy.ALL)
                }
                copyToRealm(ComplianceRuleRealm.fromDomain(CityCareSeedData.defaultRules), UpdatePolicy.ALL)
                copyToRealm(AppPreferencesRealm(), UpdatePolicy.ALL)
            }
        }

        // Seed Page 2 collections idempotently
        if (realm.query<DepartmentMetaRealm>().count().find() == 0L) {
            seedPage2Collections(realm)
        }
        if (realm.query<AttendanceDayRealm>("periodId == $0", "2026-10").count().find() == 0L) {
            seedOctoberAttendance(realm)
        }
        if (realm.query<EmployeeReviewRealm>("runId == $0", CityCareSeedData.decemberRun.runId).count().find() == 0L) {
            seedDecemberReviews(realm)
        }
    }

    private suspend fun seedOctoberAttendance(realm: Realm) {
        realm.write {
            CityCareSeedData.employees.take(12).forEach { emp ->
                for (day in 1..31) {
                    val date = java.time.LocalDate.of(2026, 10, day)
                    val dow = date.dayOfWeek.value
                    val state = when {
                        dow == 7 -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.WEEKLY_OFF
                        day == 2 -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PUBLIC_HOLIDAY
                        day == 14 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PAID_LEAVE
                        day == 27 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.ABSENT
                        else -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PRESENT
                    }
                    copyToRealm(AttendanceDayRealm().apply {
                        id = "${emp.employeeId}_2026-10-${day.toString().padStart(2, '0')}"
                        employeeId = emp.employeeId
                        dateIso = date.toString()
                        periodId = "2026-10"
                        stateName = state.name
                        sourceLabel = if (state == com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.WEEKLY_OFF || state == com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PUBLIC_HOLIDAY) "Roster rule" else "Payroll import"
                        verificationLabel = "Verified for October run"
                    }, UpdatePolicy.ALL)
                }
            }
        }
    }

    private suspend fun seedDecemberReviews(realm: Realm) {
        realm.write {
            val readyEmps = CityCareSeedData.employees.filter { emp ->
                val inp = CityCareSeedData.decemberInputs.firstOrNull { it.employeeId == emp.employeeId }
                emp.hasBankAccount && !emp.hasMissingEffectiveDateRevision && inp != null && (inp.payableDays ?: 0) <= 31
            }
            readyEmps.take(12).forEach { emp ->
                copyToRealm(EmployeeReviewRealm().apply {
                    id = "${CityCareSeedData.decemberRun.runId}_${emp.employeeId}"
                    runId = CityCareSeedData.decemberRun.runId
                    employeeId = emp.employeeId
                    statusName = com.hospitalpayroll.paystrip.domain.model.EmployeeReviewStatus.REVIEWED.name
                    reviewerName = "Kiran Mehta"
                    comment = "Inputs reconciled with December draft"
                    updatedAtLabel = "16 Dec, 15:20"
                }, UpdatePolicy.ALL)
            }
        }
    }

    private suspend fun seedPage2Collections(realm: Realm) {
        realm.write {
            val deptSeeds = listOf(
                Triple("NURS", "Nursing", "Inpatient wards, ICU, and OT nursing care"),
                Triple("LAB", "Laboratory", "Clinical pathology and diagnostic lab staff"),
                Triple("PHARM", "Pharmacy", "Hospital dispensary and clinical pharmacy"),
                Triple("ADMIN", "Administration", "Payroll, finance, and hospital operations"),
                Triple("DOC", "Doctors", "Medical officers added for future periods")
            )
            deptSeeds.forEach { (c, n, d) ->
                copyToRealm(DepartmentMetaRealm().apply {
                    code = "DEPT-$c"
                    name = n
                    kind = "DEPARTMENT"
                    description = d
                    active = true
                }, UpdatePolicy.ALL)
            }
            val desigSeeds = listOf(
                Triple("DES-NUR", "Staff nurse", "Nursing"),
                Triple("DES-LAB", "Lab technician", "Laboratory"),
                Triple("DES-PHM", "Pharmacist", "Pharmacy"),
                Triple("DES-ACC", "Accounts assistant", "Administration")
            )
            desigSeeds.forEach { (c, n, p) ->
                copyToRealm(DepartmentMetaRealm().apply {
                    code = c
                    name = n
                    kind = "DESIGNATION"
                    parentDepartment = p
                    active = true
                }, UpdatePolicy.ALL)
            }
            val catSeeds = listOf("Permanent", "Contract", "Part-time", "Daily-wage")
            catSeeds.forEachIndexed { i, n ->
                copyToRealm(DepartmentMetaRealm().apply {
                    code = "CAT-${i + 1}"
                    name = n
                    kind = "CATEGORY"
                    active = true
                }, UpdatePolicy.ALL)
            }

            // Seed November 2026 & December 1-15 attendance calendar days for employees (Meera + others)
            CityCareSeedData.employees.take(12).forEach { emp ->
                for (day in 1..30) {
                    val date = java.time.LocalDate.of(2026, 11, day)
                    val dow = date.dayOfWeek.value // 1..7
                    val state = when {
                        dow == 7 -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.WEEKLY_OFF
                        day == 1 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PUBLIC_HOLIDAY
                        day == 18 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PAID_LEAVE
                        day == 24 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.UNPAID_LEAVE
                        day == 27 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.ABSENT
                        else -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PRESENT
                    }
                    copyToRealm(AttendanceDayRealm().apply {
                        id = "${emp.employeeId}_2026-11-${day.toString().padStart(2, '0')}"
                        employeeId = emp.employeeId
                        dateIso = date.toString()
                        periodId = "2026-11"
                        stateName = state.name
                        sourceLabel = if (state == com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.WEEKLY_OFF || state == com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PUBLIC_HOLIDAY) "Roster rule" else "Payroll import"
                        verificationLabel = "Verified for November run"
                    }, UpdatePolicy.ALL)
                }
                for (day in 1..15) {
                    val date = java.time.LocalDate.of(2026, 12, day)
                    val dow = date.dayOfWeek.value
                    val state = when {
                        dow == 7 -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.WEEKLY_OFF
                        day >= 14 -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.NOT_RECORDED
                        day == 10 && emp.employeeId == "HSP-1014" -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PAID_LEAVE
                        else -> com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PRESENT
                    }
                    copyToRealm(AttendanceDayRealm().apply {
                        id = "${emp.employeeId}_2026-12-${day.toString().padStart(2, '0')}"
                        employeeId = emp.employeeId
                        dateIso = date.toString()
                        periodId = "2026-12"
                        stateName = state.name
                        sourceLabel = if (state == com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.NOT_RECORDED) "Awaiting ward sheet" else "December draft sheet"
                        verificationLabel = if (state == com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.NOT_RECORDED) "Not yet recorded" else "Draft input"
                    }, UpdatePolicy.ALL)
                }
            }

            // Seed Meera's attendance correction requests from Page 2
            listOf(
                Triple("COR-1", "2026-11-18" to "18 Nov: to Paid leave", "Leave approved by supervisor" to com.hospitalpayroll.paystrip.domain.model.CorrectionRequestStatus.UNDER_REVIEW),
                Triple("COR-2", "2026-10-03" to "3 Oct: to Present", "Entered the wrong day" to com.hospitalpayroll.paystrip.domain.model.CorrectionRequestStatus.ACCEPTED),
                Triple("COR-3", "2026-10-27" to "27 Oct: to Present", "Reviewer: no approval on record" to com.hospitalpayroll.paystrip.domain.model.CorrectionRequestStatus.REJECTED)
            ).forEach { (idVal, datePair, meta) ->
                copyToRealm(AttendanceCorrectionRealm().apply {
                    id = idVal
                    employeeId = "HSP-1014"
                    employeeName = "Meera Shah"
                    dateIso = datePair.first
                    dateLabel = datePair.second
                    requestedStateName = if (idVal == "COR-1") com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PAID_LEAVE.name else com.hospitalpayroll.paystrip.domain.model.AttendanceDayState.PRESENT.name
                    reason = meta.first
                    statusName = meta.second.name
                    reviewerNote = if (meta.second == com.hospitalpayroll.paystrip.domain.model.CorrectionRequestStatus.REJECTED) "No supervisor approval on record" else null
                }, UpdatePolicy.ALL)
            }

            // Approver review rows are seeded via seedDecemberReviews(realm) using CityCareSeedData.decemberRun.runId

            // Seed Export history from Page 2
            listOf(
                Triple("EXP-001", "December draft payroll register", "CSV" to 41),
                Triple("EXP-002", "November bank advice summary", "PDF" to 48),
                Triple("EXP-003", "Employee directory (masked)", "CSV" to 48)
            ).forEachIndexed { idx, (idVal, title, fmtCnt) ->
                copyToRealm(ExportHistoryRealm().apply {
                    id = idVal
                    reportTitle = title
                    format = fmtCnt.first
                    recordCount = fmtCnt.second
                    createdBy = if (idx == 1) "Kiran Mehta" else "Asha Desai"
                    timestampLabel = if (idx == 0) "16 Dec, 16:05" else if (idx == 1) "30 Nov, 14:10" else "15 Dec, 11:30"
                    resultStatus = "Shared"
                }, UpdatePolicy.ALL)
            }

            // Seed Recognition notes (strictly decoupled from pay)
            listOf(
                Triple("REC-1", "HSP-1014" to "Meera Shah", "Teamwork" to "Covered a colleague’s shift at short notice"),
                Triple("REC-2", "HSP-1014" to "Meera Shah", "Mentoring" to "Helped a new colleague settle in"),
                Triple("REC-3", "HSP-1002" to "Neha Pandya", "Improvement" to "Suggested a faster handover checklist"),
                Triple("REC-4", "HSP-1008" to "Dev Desai", "Reliability" to "Reconciled month-end figures early")
            ).forEachIndexed { idx, (idVal, empPair, catNote) ->
                copyToRealm(RecognitionRealm().apply {
                    id = idVal
                    employeeId = empPair.first
                    employeeName = empPair.second
                    category = catNote.first
                    note = catNote.second
                    approvedBy = if (idx < 2) "Ward B supervisor" else "Admin approved"
                    dateLabel = if (idx == 0) "12 Nov" else if (idx == 1) "2 Oct" else if (idx == 2) "21 Nov" else "28 Nov"
                    periodLabel = "October to December 2026"
                }, UpdatePolicy.ALL)
            }
        }
    }
}
