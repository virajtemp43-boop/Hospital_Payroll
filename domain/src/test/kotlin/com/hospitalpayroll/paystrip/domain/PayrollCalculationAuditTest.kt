package com.hospitalpayroll.paystrip.domain

import com.hospitalpayroll.paystrip.domain.engine.*
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Independent Phase 2 Payroll Calculation Audit & Validation Suite.
 * Reference expected values below are derived from domain formulas manually,
 * not copied from PayrollCalculationEngine outputs.
 */
class PayrollCalculationAuditTest {

    private val baseRules = CityCareSeedData.defaultRules

    private fun testEmp(
        id: String = "HSP-1999",
        basic: String = "30000",
        allowances: String = "10000",
        joined: LocalDate = LocalDate.of(2025, 6, 1),
        archived: Boolean = false
    ) = EmployeePayrollProfile(
        employeeId = id,
        fullName = "Test Nurse",
        firstName = "Test",
        department = Department.NURSING,
        designation = "Staff nurse",
        category = EmploymentCategory.PERMANENT,
        email = "test@citycare.hospital",
        maskedBankAccount = "•••• 1234",
        hasBankAccount = true,
        bankChangedNotice = null,
        maskedPan = "ABCDE1234F",
        basicSalary = BigDecimal(basic),
        allowances = BigDecimal(allowances),
        effectiveFrom = LocalDate.of(2026, 4, 1),
        avatar = CityCareSeedData.employees.first().avatar,
        joinedDate = joined,
        isArchived = archived
    )

    private fun testInput(
        empId: String = "HSP-1999",
        periodId: String = "2026-12",
        payableDays: Int? = 31,
        paidLeave: Int = 0,
        unpaidLeave: Int = 0,
        otHours: Int = 0,
        extraAllow: String = "0",
        extraDed: String = "0"
    ) = PayrollInput(
        id = "INP-$empId-$periodId",
        employeeId = empId,
        periodId = periodId,
        payableDays = payableDays,
        paidLeaveDays = paidLeave,
        unpaidLeaveDays = unpaidLeave,
        overtimeHours = otHours,
        extraAllowance = BigDecimal(extraAllow),
        extraDeduction = BigDecimal(extraDed),
        sourceMethod = InputSourceMethod.MANUAL,
        sourceRef = "AUDIT-REF",
        reasonNote = "",
        createdBy = "Asha Desai",
        createdAt = LocalDateTime.of(2026, 12, 16, 10, 0),
        status = InputStatus.SUBMITTED
    )

    @Test
    fun `scenario 01 zero salary does not charge bogus statutory pf or pt`() {
        val emp = testEmp(basic = "0", allowances = "0")
        val inp = testInput(payableDays = 31)
        val res = PayrollCalculationEngine.calculateEmployee(CityCareSeedData.decemberPeriod, emp, inp, emptyList(), baseRules)
        assertEquals(MoneyFormatter.ZERO, res.grossEarnings)
        assertEquals(MoneyFormatter.ZERO, res.pfDeduction)
        assertEquals(MoneyFormatter.ZERO, res.ptDeduction)
        assertEquals(MoneyFormatter.ZERO, res.netPayable)
    }

    @Test
    fun `scenario 02 exact paise and rounding HALF_UP boundaries`() {
        val emp = testEmp(basic = "10000.50", allowances = "5000.49")
        val inp = testInput(extraAllow = "100.55", extraDed = "50.50")

        val exactRules = baseRules.copy(roundingMode = RoundingModeSetting.EXACT_PAISE)
        val exactRes = PayrollCalculationEngine.calculateEmployee(CityCareSeedData.decemberPeriod, emp, inp, emptyList(), exactRules)
        // Reference: 10000.50 + 5000.49 + 100.55 = 15101.54 gross; ded = 1800 + 200 + 50.50 = 2050.50; net = 13051.04
        assertEquals(BigDecimal("15101.54"), exactRes.grossEarnings)
        assertEquals(BigDecimal("2050.50"), exactRes.totalDeductions)
        assertEquals(BigDecimal("13051.04"), exactRes.netPayable)

        val roundRules = baseRules.copy(roundingMode = RoundingModeSetting.NEAREST_RUPEE)
        val roundRes = PayrollCalculationEngine.calculateEmployee(CityCareSeedData.decemberPeriod, emp, inp, emptyList(), roundRules)
        // Reference HALF_UP per component: basic 10001 + allow 5000 + extra 101 = 15102; ded = 1800 + 200 + 51 = 2051; net = 13051
        assertEquals(MoneyFormatter.ofRupees(15102), roundRes.grossEarnings)
        assertEquals(MoneyFormatter.ofRupees(2051), roundRes.totalDeductions)
        assertEquals(MoneyFormatter.ofRupees(13051), roundRes.netPayable)
    }

    @Test
    fun `scenario 03 february 28 and leap-year 29 day proration reconciles independently`() {
        val feb2026 = PayPeriod("2026-02", "February 2026", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28))
        val feb2024Leap = PayPeriod("2024-02", "February 2024", LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29))
        val emp = testEmp(basic = "28000", allowances = "14000")

        // 14 of 28 days -> exact 50%: basic 14000, allowances 7000, gross 21000, ded 2000 -> net 19000
        val resNonLeap = PayrollCalculationEngine.calculateEmployee(
            feb2026, emp, testInput(periodId = "2026-02", payableDays = 14), emptyList(), baseRules, prorateByPayableDays = true
        )
        assertEquals(MoneyFormatter.ofRupees(21000), resNonLeap.grossEarnings)
        assertEquals(MoneyFormatter.ofRupees(19000), resNonLeap.netPayable)

        // Full 29 of 29 days in leap year -> 100%: gross 42000, ded 2000 -> net 40000
        val resLeap = PayrollCalculationEngine.calculateEmployee(
            feb2024Leap, emp, testInput(periodId = "2024-02", payableDays = 29), emptyList(), baseRules, prorateByPayableDays = true
        )
        assertEquals(MoneyFormatter.ofRupees(42000), resLeap.grossEarnings)
        assertEquals(MoneyFormatter.ofRupees(40000), resLeap.netPayable)
    }

    @Test
    fun `scenario 04 overtime arrears unpaid leave and extra deductions reconcile`() {
        val emp = testEmp(basic = "32000", allowances = "9500")
        val inp = testInput(payableDays = 30, unpaidLeave = 1, otHours = 8, extraDed = "500")
        val arr = listOf(
            ArrearsAdjustment("ARR-1", emp.employeeId, emp.fullName, "Nov", MoneyFormatter.ofRupees(1200), "Diff", EmployeeReadiness.READY, emp.avatar),
            ArrearsAdjustment("ARR-2", emp.employeeId, emp.fullName, "Nov", MoneyFormatter.ofRupees(300), "Bonus", EmployeeReadiness.READY, emp.avatar)
        )
        val res = PayrollCalculationEngine.calculateEmployee(CityCareSeedData.decemberPeriod, emp, inp, arr, baseRules)
        // Manual reference: 32000 + 9500 + (8*300=2400) + (1200+300=1500) = 45400 gross
        // Unpaid leave per day = 41500 / 31 = 1338.7097 -> 1339 (HALF_UP)
        // Ded: 1800 PF + 200 PT + 1339 UL + 500 extra = 3839 -> Net = 41561
        assertEquals(MoneyFormatter.ofRupees(45400), res.grossEarnings)
        assertEquals(MoneyFormatter.ofRupees(3839), res.totalDeductions)
        assertEquals(MoneyFormatter.ofRupees(41561), res.netPayable)
    }

    @Test
    fun `scenario 05 archived and future-joined employees are blocked from payout`() {
        val archived = testEmp(id = "HSP-1901", archived = true)
        val resArchived = PayrollCalculationEngine.calculateEmployee(
            CityCareSeedData.decemberPeriod, archived, testInput(empId = "HSP-1901"), emptyList(), baseRules
        )
        assertEquals(EmployeeReadiness.BLOCKED, resArchived.readiness)

        val futureJoin = testEmp(id = "HSP-1902", joined = LocalDate.of(2027, 2, 1))
        val resFuture = PayrollCalculationEngine.calculateEmployee(
            CityCareSeedData.decemberPeriod, futureJoin, testInput(empId = "HSP-1902"), emptyList(), baseRules
        )
        assertEquals(EmployeeReadiness.BLOCKED, resFuture.readiness)
    }

    @Test
    fun `scenario 06 deductions larger than gross clamp net pay to zero never negative`() {
        val emp = testEmp(basic = "3000", allowances = "0")
        val inp = testInput(unpaidLeave = 5, extraDed = "2000") // ded = 2000 + 484 + 2000 = 4484 > 3000
        val res = PayrollCalculationEngine.calculateEmployee(CityCareSeedData.decemberPeriod, emp, inp, emptyList(), baseRules)
        assertEquals(MoneyFormatter.ZERO, res.netPayable)
    }

    @Test
    fun `scenario 07 3-role rbac permissions and operator direct finalization guards`() {
        val avatar = CityCareSeedData.employees.first().avatar
        val dualRoleActor = UserAccount(
            userId = "USR-DUAL",
            staffId = "HSP-1027",
            fullName = "Dev Trivedi",
            role = UserRole.OPERATOR,
            deviceLabel = "Pixel 7",
            avatar = avatar,
            roles = setOf(UserRole.OPERATOR, UserRole.EMPLOYEE),
            activeRole = UserRole.OPERATOR
        )
        val otherAdmin = UserAccount(
            userId = "USR-AD-01",
            staffId = "HSP-1016",
            fullName = "Priya Nair",
            role = UserRole.ADMIN,
            deviceLabel = "Tablet",
            avatar = avatar,
            roles = setOf(UserRole.ADMIN),
            activeRole = UserRole.ADMIN
        )

        assertFalse(RolePermissionPolicy.hasPermission(dualRoleActor, Permission.FINALIZE_LOCK_PAYROLL))
        assertTrue(RolePermissionPolicy.hasPermission(dualRoleActor, Permission.ENTER_MANUAL_INPUTS))
        assertFalse(RolePermissionPolicy.hasPermission(dualRoleActor, Permission.RECORD_PAYMENTS))
        assertTrue(RolePermissionPolicy.hasPermission(otherAdmin, Permission.FINALIZE_LOCK_PAYROLL))
        assertTrue(RolePermissionPolicy.hasPermission(otherAdmin, Permission.RECORD_PAYMENTS))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.EMPLOYEE, Permission.RECORD_PAYMENTS))

        // Admin cannot edit own roles
        assertNotNull(RolePermissionPolicy.validateRoleAssignment(otherAdmin, otherAdmin, setOf(UserRole.ADMIN, UserRole.OPERATOR)))
        assertNull(RolePermissionPolicy.validateRoleAssignment(otherAdmin, dualRoleActor, setOf(UserRole.OPERATOR, UserRole.EMPLOYEE)))

        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = CityCareSeedData.employees,
            inputsByEmployeeId = CityCareSeedData.decemberInputs.associateBy { it.employeeId },
            approvedArrearsByEmployeeId = emptyMap(),
            rules = baseRules
        )
        // Operator without FINALIZE_LOCK_PAYROLL cannot finalize; Admin unconfirmed is rejected; Admin confirmed succeeds
        val unauthorizedOperatorOutcome = PayrollLifecycleStateMachine.finalizeAndLock(
            run = CityCareSeedData.decemberRun,
            summary = summary,
            actor = dualRoleActor,
            confirmedTotals = true,
            isOnline = true
        )
        assertTrue(unauthorizedOperatorOutcome is TransitionOutcome.Rejected)

        val unconfirmedOutcome = PayrollLifecycleStateMachine.finalizeAndLock(
            run = CityCareSeedData.decemberRun,
            summary = summary,
            actor = otherAdmin,
            confirmedTotals = false,
            isOnline = true
        )
        assertTrue(unconfirmedOutcome is TransitionOutcome.Rejected)

        val validOutcome = PayrollLifecycleStateMachine.finalizeAndLock(
            run = CityCareSeedData.decemberRun,
            summary = summary,
            actor = otherAdmin,
            confirmedTotals = true,
            isOnline = true
        )
        assertTrue(validOutcome is TransitionOutcome.Success)
    }

    @Test
    fun `scenario 08 shared department notice and identity validators work consistently`() {
        val existingDepts = listOf(
            DepartmentMaster("DEPT-NUR", "NUR", "Nursing"),
            DepartmentMaster("DEPT-LAB", "LAB", "Laboratory")
        )
        assertTrue(InputValidationEngine.validateDepartment("Doctors", "DOC", existingDepts) is ValidationResult.Valid)
        assertTrue(InputValidationEngine.validateDepartment("Nursing", "NU", existingDepts) is ValidationResult.Invalid)
        assertTrue(InputValidationEngine.validateDepartment("Cardiac", "N12", existingDepts) is ValidationResult.Invalid)

        assertTrue(
            InputValidationEngine.validateNotice("Cut-off", "Submit inputs by 25 Dec.", LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 10))
                is ValidationResult.Invalid
        )
        assertTrue(
            InputValidationEngine.validateEmployeeIdentityFields("Meera Shah", "bad-email", "9825010014") is ValidationResult.Invalid
        )
        assertTrue(
            InputValidationEngine.validateEmployeeIdentityFields("Meera Shah", "meera@citycare.hospital", "9825010014", "7310", "ABCDE1234F")
                is ValidationResult.Valid
        )
    }
}
