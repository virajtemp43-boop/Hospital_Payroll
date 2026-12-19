package com.hospitalpayroll.paystrip.domain

import com.hospitalpayroll.paystrip.domain.engine.InputValidationEngine
import com.hospitalpayroll.paystrip.domain.engine.PayrollCalculationEngine
import com.hospitalpayroll.paystrip.domain.engine.PayrollLifecycleStateMachine
import com.hospitalpayroll.paystrip.domain.engine.TabularRowInput
import com.hospitalpayroll.paystrip.domain.engine.TransitionOutcome
import com.hospitalpayroll.paystrip.domain.engine.ValidationResult
import com.hospitalpayroll.paystrip.domain.model.EmployeeReadiness
import com.hospitalpayroll.paystrip.domain.model.ImportRowVerdict
import com.hospitalpayroll.paystrip.domain.model.PayrollRunState
import com.hospitalpayroll.paystrip.domain.model.Permission
import com.hospitalpayroll.paystrip.domain.model.RoundingModeSetting
import com.hospitalpayroll.paystrip.domain.model.UserRole
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class DomainTests {

    @Test
    fun `indian rupee formatter handles lakh and crore grouping`() {
        assertEquals("₹0", MoneyFormatter.formatInr(MoneyFormatter.ZERO))
        assertEquals("₹950", MoneyFormatter.formatInr(MoneyFormatter.ofRupees(950)))
        assertEquals("₹40,450", MoneyFormatter.formatInr(MoneyFormatter.ofRupees(40450)))
        assertEquals("₹13,23,000", MoneyFormatter.formatInr(MoneyFormatter.ofRupees(1323000)))
        assertEquals("₹1,55,83,500", MoneyFormatter.formatInr(MoneyFormatter.ofRupees(15583500)))
        assertEquals("₹40,450.50", MoneyFormatter.formatInr(BigDecimal("40450.50"), includePaise = true))
        assertEquals("-₹1,450", MoneyFormatter.formatInr(MoneyFormatter.ofRupees(-1450)))
    }

    @Test
    fun `december seed calculation reconciles to exact design totals`() {
        val inputs = CityCareSeedData.decemberInputs.associateBy { it.employeeId }
        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = CityCareSeedData.employees,
            inputsByEmployeeId = inputs,
            approvedArrearsByEmployeeId = emptyMap(),
            rules = CityCareSeedData.defaultRules
        )

        assertEquals(48, summary.totalStaffCount)
        assertEquals(41, summary.includedCount)
        assertEquals(5, summary.pendingCount)
        assertEquals(2, summary.blockedCount)
        assertEquals(MoneyFormatter.ofRupees(1391000), summary.recurringPayTotal)
        assertEquals(MoneyFormatter.ofRupees(19800), summary.overtimeTotal)
        assertEquals(MoneyFormatter.ofRupees(1410800), summary.grossEarningsTotal)
        assertEquals(MoneyFormatter.ofRupees(73800), summary.pfTotal)
        assertEquals(MoneyFormatter.ofRupees(8200), summary.ptTotal)
        assertEquals(MoneyFormatter.ofRupees(5800), summary.unpaidLeaveTotal)
        assertEquals(MoneyFormatter.ofRupees(87800), summary.totalDeductions)
        assertEquals(MoneyFormatter.ofRupees(1323000), summary.netPayableTotal)

        val deptMap = summary.departmentTotals.associate { it.department.displayName to it.netPayable }
        assertEquals(MoneyFormatter.ofRupees(411950), deptMap["Nursing"])
        assertEquals(MoneyFormatter.ofRupees(301750), deptMap["Laboratory"])
        assertEquals(MoneyFormatter.ofRupees(324350), deptMap["Pharmacy"])
        assertEquals(MoneyFormatter.ofRupees(284950), deptMap["Administration"])
    }

    @Test
    fun `november paid payslips total reconciles to 1558350`() {
        val payslips = CityCareSeedData.initialNovemberPayslips()
        assertEquals(48, payslips.size)
        val total = payslips.fold(MoneyFormatter.ZERO) { acc, p -> acc.add(p.netPayable) }
        assertEquals(MoneyFormatter.ofRupees(1558350), total)
    }

    @Test
    fun `lifecycle state machine enforces separation of duties and online approval`() {
        val users = CityCareSeedData.initialUsers().associateBy { it.role }
        val operator = users.getValue(UserRole.OPERATOR)
        val approver = users.getValue(UserRole.APPROVER)
        val employee = users.getValue(UserRole.EMPLOYEE)
        val summary = PayrollCalculationEngine.calculateRun(
            period = CityCareSeedData.decemberPeriod,
            run = CityCareSeedData.decemberRun,
            employees = CityCareSeedData.employees,
            inputsByEmployeeId = CityCareSeedData.decemberInputs.associateBy { it.employeeId },
            approvedArrearsByEmployeeId = emptyMap(),
            rules = CityCareSeedData.defaultRules
        )

        // Employee cannot submit
        val empSubmit = PayrollLifecycleStateMachine.submitForApproval(CityCareSeedData.decemberRun, summary, employee)
        assertTrue(empSubmit is TransitionOutcome.Rejected)

        // Operator submits -> REVIEW_REQUIRED
        val opSubmit = PayrollLifecycleStateMachine.submitForApproval(CityCareSeedData.decemberRun, summary, operator)
        assertTrue(opSubmit is TransitionOutcome.Success)
        val reviewRun = (opSubmit as TransitionOutcome.Success).updatedRun
        assertEquals(PayrollRunState.REVIEW_REQUIRED, reviewRun.state)

        // Offline approval blocked
        val offlineApprove = PayrollLifecycleStateMachine.approveRun(
            run = reviewRun,
            summary = summary,
            actor = approver,
            rules = CityCareSeedData.defaultRules,
            isOnline = false
        )
        assertTrue(offlineApprove is TransitionOutcome.Rejected)

        // Separation of duties: same preparer as operator cannot approve even if role had permission
        val selfApprove = PayrollLifecycleStateMachine.approveRun(
            run = reviewRun,
            summary = summary,
            actor = operator.copy(role = UserRole.APPROVER),
            rules = CityCareSeedData.defaultRules,
            isOnline = true
        )
        assertTrue(selfApprove is TransitionOutcome.Rejected)

        // Approver approves online
        val validApprove = PayrollLifecycleStateMachine.approveRun(
            run = reviewRun,
            summary = summary,
            actor = approver,
            rules = CityCareSeedData.defaultRules,
            isOnline = true
        )
        assertTrue(validApprove is TransitionOutcome.Success)
        val approvedRun = (validApprove as TransitionOutcome.Success).updatedRun

        // Finalize requires confirmation checkbox
        val unconfirmedLock = PayrollLifecycleStateMachine.finalizeAndLock(
            run = approvedRun,
            summary = summary,
            actor = approver,
            confirmedTotals = false,
            isOnline = true
        )
        assertTrue(unconfirmedLock is TransitionOutcome.Rejected)

        // Finalize succeeds when confirmed & online, then becomes immutable
        val lockedOutcome = PayrollLifecycleStateMachine.finalizeAndLock(
            run = approvedRun,
            summary = summary,
            actor = approver,
            confirmedTotals = true,
            isOnline = true
        )
        assertTrue(lockedOutcome is TransitionOutcome.Success)
        val lockedRun = (lockedOutcome as TransitionOutcome.Success).updatedRun
        assertEquals(PayrollRunState.FINALIZED_LOCKED, lockedRun.state)
        assertTrue(PayrollLifecycleStateMachine.ensureEditable(lockedRun) != null)
    }

    @Test
    fun `input validation rejects days exceeding period and detects import row verdicts`() {
        val badDays = InputValidationEngine.validateManualOrAttendanceInput(
            payableDaysRaw = "30",
            paidLeaveDaysRaw = "0",
            unpaidLeaveDaysRaw = "2",
            overtimeHoursRaw = "0",
            extraAllowanceRaw = "",
            extraDeductionRaw = "",
            period = CityCareSeedData.decemberPeriod
        )
        assertTrue(badDays is ValidationResult.Invalid)

        val goodDays = InputValidationEngine.validateManualOrAttendanceInput(
            payableDaysRaw = "30",
            paidLeaveDaysRaw = "0",
            unpaidLeaveDaysRaw = "1",
            overtimeHoursRaw = "4",
            extraAllowanceRaw = "500",
            extraDeductionRaw = "",
            period = CityCareSeedData.decemberPeriod
        )
        assertTrue(goodDays is ValidationResult.Valid)

        val empMap = CityCareSeedData.employees.associateBy { it.employeeId }
        val batch = InputValidationEngine.validateImportBatch(
            batchId = "IMP-TEST",
            fileName = "test.csv",
            contentHash = "hash-1",
            headers = listOf("Emp_ID", "Days", "OT_Hrs"),
            rawRows = listOf(
                TabularRowInput(2, "HSP-1002", "28", "4", "0"),
                TabularRowInput(3, "HSP-10X9", "30", "0", "0"),
                TabularRowInput(4, "HSP-1031", "31", "44", "0"),
                TabularRowInput(5, "HSP-1002", "30", "0", "0")
            ),
            employeesById = empMap,
            period = CityCareSeedData.decemberPeriod,
            committedHashes = emptySet()
        )
        assertEquals(1, batch.acceptedCount)
        assertEquals(1, batch.warningCount)
        assertEquals(2, batch.rejectedCount)
        assertEquals(ImportRowVerdict.ACCEPTED, batch.rows[0].verdict)
        assertEquals(ImportRowVerdict.REJECTED, batch.rows[1].verdict)
        assertEquals(ImportRowVerdict.WARNING, batch.rows[2].verdict)
        assertEquals(ImportRowVerdict.REJECTED, batch.rows[3].verdict)
    }

    @Test
    fun `rbac policy restricts employee from operator and admin permissions`() {
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.EMPLOYEE, Permission.VIEW_OWN_PAYSLIP))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.EMPLOYEE, Permission.VIEW_EMPLOYEE_PAYROLL))
        assertFalse(RolePermissionPolicy.hasPermission(UserRole.OPERATOR, Permission.APPROVE_PAYROLL))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.APPROVER, Permission.APPROVE_PAYROLL))
        assertTrue(RolePermissionPolicy.hasPermission(UserRole.ADMIN, Permission.VIEW_AUDIT_LOG))
    }

    @Test
    fun `rounding mode supports both nearest rupee and exact paise`() {
        val sample = BigDecimal("1234.56")
        assertEquals(BigDecimal("1235.00"), MoneyFormatter.applyRounding(sample, RoundingModeSetting.NEAREST_RUPEE))
        assertEquals(BigDecimal("1234.56"), MoneyFormatter.applyRounding(sample, RoundingModeSetting.EXACT_PAISE))
    }

    @Test
    fun `payroll settings validation enforces cutoff range and non-negative rates`() {
        val valid = InputValidationEngine.validatePayrollSettings(
            cutoffDayRaw = "26",
            pfFlatRaw = "2000",
            ptFlatRaw = "250",
            overtimeRateRaw = "350",
            unpaidLeaveRateRaw = "1500"
        )
        assertTrue(valid is InputValidationEngine.PayrollSettingsValidation.Valid)
        val parsed = (valid as InputValidationEngine.PayrollSettingsValidation.Valid).values
        assertEquals(26, parsed.cutoffDay)
        assertEquals(MoneyFormatter.ofRupees(2000), parsed.pfFlatAmount)
        assertEquals(MoneyFormatter.ofRupees(350), parsed.overtimeHourlyRate)

        val badCutoffZero = InputValidationEngine.validatePayrollSettings("0", "1800", "200", "300", "1450")
        val badCutoffFeb = InputValidationEngine.validatePayrollSettings("29", "1800", "200", "300", "1450")
        val negativePf = InputValidationEngine.validatePayrollSettings("25", "-100", "200", "300", "1450")
        assertTrue(badCutoffZero is InputValidationEngine.PayrollSettingsValidation.Invalid)
        assertTrue(badCutoffFeb is InputValidationEngine.PayrollSettingsValidation.Invalid)
        assertTrue(negativePf is InputValidationEngine.PayrollSettingsValidation.Invalid)
    }

    @Test
    fun `dynamic period creation handles 28 29 30 31 days and prevents duplicates`() {
        val existing = listOf(CityCareSeedData.novemberPeriod, CityCareSeedData.decemberPeriod)
        assertEquals(YearMonth.of(2027, 1), InputValidationEngine.suggestNextPeriodYearMonth(existing))

        val feb2027 = InputValidationEngine.buildDynamicPayPeriod(2027, 2, 25)
        assertEquals("2027-02", feb2027.periodId)
        assertEquals("February 2027", feb2027.label)
        assertEquals(28, feb2027.totalDays)
        assertEquals(LocalDate.of(2027, 2, 28), feb2027.endDate)

        val feb2028Leap = InputValidationEngine.buildDynamicPayPeriod(2028, 2, 25)
        assertEquals(29, feb2028Leap.totalDays)
        assertEquals(LocalDate.of(2028, 2, 29), feb2028Leap.endDate)

        val apr2027 = InputValidationEngine.buildDynamicPayPeriod(2027, 4, 25)
        assertEquals(30, apr2027.totalDays)

        val mar2027 = InputValidationEngine.buildDynamicPayPeriod(2027, 3, 25)
        assertEquals(31, mar2027.totalDays)

        val dupCheck = InputValidationEngine.validateNewPayPeriod(2026, 12, existing)
        assertTrue(dupCheck is ValidationResult.Invalid)
        val okCheck = InputValidationEngine.validateNewPayPeriod(2027, 2, existing)
        assertTrue(okCheck is ValidationResult.Valid)
    }
}
