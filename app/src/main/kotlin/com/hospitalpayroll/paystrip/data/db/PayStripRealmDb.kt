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
                        AppPreferencesRealm::class
                    )
                )
                    .name("pay_strip_mongodb.realm")
                    .schemaVersion(1)
                    .encryptionKey(encKey)
                    .build()
                Realm.open(config).also { INSTANCE = it }
            }
        }
    }

    suspend fun ensureSeeded(realm: Realm) {
        val existingCount = realm.query<EmployeeRealm>().count().find()
        if (existingCount > 0L) return

        val deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()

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
                }, UpdatePolicy.ALL)
            }
            copyToRealm(ComplianceRuleRealm.fromDomain(CityCareSeedData.defaultRules), UpdatePolicy.ALL)
            copyToRealm(AppPreferencesRealm(), UpdatePolicy.ALL)
        }
    }
}
