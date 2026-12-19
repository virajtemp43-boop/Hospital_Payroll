package com.hospitalpayroll.paystrip.domain.engine

import com.hospitalpayroll.paystrip.domain.model.ArrearsAdjustment
import com.hospitalpayroll.paystrip.domain.model.CalculationLine
import com.hospitalpayroll.paystrip.domain.model.ComplianceRuleSet
import com.hospitalpayroll.paystrip.domain.model.ComponentType
import com.hospitalpayroll.paystrip.domain.model.Department
import com.hospitalpayroll.paystrip.domain.model.DepartmentTotal
import com.hospitalpayroll.paystrip.domain.model.EmployeeCalculationResult
import com.hospitalpayroll.paystrip.domain.model.EmployeePayrollProfile
import com.hospitalpayroll.paystrip.domain.model.EmployeeReadiness
import com.hospitalpayroll.paystrip.domain.model.PayPeriod
import com.hospitalpayroll.paystrip.domain.model.PayrollInput
import com.hospitalpayroll.paystrip.domain.model.PayrollRunCalculationSummary
import com.hospitalpayroll.paystrip.domain.model.PayrollRunRecord
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.math.BigDecimal

/**
 * Pure, deterministic payroll calculation engine.
 * Independent of Android UI, MongoDB Realm, and file parsers.
 */
object PayrollCalculationEngine {

    fun calculateRun(
        period: PayPeriod,
        run: PayrollRunRecord,
        employees: List<EmployeePayrollProfile>,
        inputsByEmployeeId: Map<String, PayrollInput>,
        approvedArrearsByEmployeeId: Map<String, List<ArrearsAdjustment>>,
        rules: ComplianceRuleSet
    ): PayrollRunCalculationSummary {
        val employeeResults = employees.filter { !it.archived }.map { emp ->
            calculateEmployee(
                period = period,
                employee = emp,
                input = inputsByEmployeeId[emp.employeeId],
                approvedArrears = approvedArrearsByEmployeeId[emp.employeeId].orEmpty(),
                rules = rules
            )
        }

        val included = employeeResults.filter { it.readiness == EmployeeReadiness.READY }
        val pendingCount = employeeResults.count { it.readiness == EmployeeReadiness.PENDING }
        val blockedCount = employeeResults.count { it.readiness == EmployeeReadiness.BLOCKED }

        val recTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.recurringGross) }
        val otTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.overtimeEarnings) }
        val arrTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.arrearsEarnings) }
        val grossTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.grossEarnings) }
        val pfTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.pfDeduction) }
        val ptTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.ptDeduction) }
        val leaveTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.unpaidLeaveDeduction) }
        val otherDedTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.otherDeduction) }
        val dedTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.totalDeductions) }
        val netTotal = included.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.netPayable) }

        val deptTotals = Department.entries.map { dept ->
            val deptMembers = included.filter { it.employee.department == dept }
            DepartmentTotal(
                department = dept,
                staffCount = deptMembers.size,
                netPayable = deptMembers.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.netPayable) }
            )
        }

        return PayrollRunCalculationSummary(
            period = period,
            runId = run.runId,
            state = run.state,
            preparedBy = run.preparedByName,
            approvedBy = run.approvedByName,
            auditRef = run.auditRef,
            totalStaffCount = employeeResults.size,
            includedCount = included.size,
            pendingCount = pendingCount,
            blockedCount = blockedCount,
            recurringPayTotal = recTotal,
            overtimeTotal = otTotal,
            arrearsTotal = arrTotal,
            grossEarningsTotal = grossTotal,
            pfTotal = pfTotal,
            ptTotal = ptTotal,
            unpaidLeaveTotal = leaveTotal,
            otherDeductionTotal = otherDedTotal,
            totalDeductions = dedTotal,
            netPayableTotal = netTotal,
            employeeResults = employeeResults,
            departmentTotals = deptTotals
        )
    }

    fun calculateEmployee(
        period: PayPeriod,
        employee: EmployeePayrollProfile,
        input: PayrollInput?,
        approvedArrears: List<ArrearsAdjustment>,
        rules: ComplianceRuleSet
    ): EmployeeCalculationResult {
        val (readiness, reason, resolverRole, exceptionSource) = evaluateReadiness(employee, input)

        val overtimeHours = input?.overtimeHours ?: 0
        val unpaidLeaveDays = input?.unpaidLeaveDays ?: 0
        val extraAllowance = input?.extraAllowance ?: MoneyFormatter.ZERO
        val extraDeduction = input?.extraDeduction ?: MoneyFormatter.ZERO

        val basic = MoneyFormatter.applyRounding(employee.basicSalary, rules.roundingMode)
        val allowances = MoneyFormatter.applyRounding(employee.allowances, rules.roundingMode)
        val recurringGross = basic.add(allowances)

        val overtimeRaw = rules.overtimeHourlyRate.multiply(BigDecimal.valueOf(overtimeHours.toLong()))
        val overtimeEarnings = MoneyFormatter.applyRounding(overtimeRaw, rules.roundingMode)

        val arrearsRaw = approvedArrears.fold(MoneyFormatter.ZERO) { acc, adj -> acc.add(adj.amount) }
        val extraAllowanceRounded = MoneyFormatter.applyRounding(extraAllowance, rules.roundingMode)
        val arrearsAndExtra = MoneyFormatter.applyRounding(arrearsRaw.add(extraAllowanceRounded), rules.roundingMode)

        val grossEarnings = recurringGross.add(overtimeEarnings).add(arrearsAndExtra)

        val pfDeduction = MoneyFormatter.applyRounding(rules.pfFlatAmount, rules.roundingMode)
        val ptDeduction = MoneyFormatter.applyRounding(rules.ptFlatAmount, rules.roundingMode)
        val leaveRaw = rules.unpaidLeaveDailyRate.multiply(BigDecimal.valueOf(unpaidLeaveDays.toLong()))
        val unpaidLeaveDeduction = MoneyFormatter.applyRounding(leaveRaw, rules.roundingMode)
        val otherDedRounded = MoneyFormatter.applyRounding(extraDeduction, rules.roundingMode)

        val totalDeductions = pfDeduction
            .add(ptDeduction)
            .add(unpaidLeaveDeduction)
            .add(otherDedRounded)

        val netPayable = MoneyFormatter.applyRounding(
            grossEarnings.subtract(totalDeductions).max(MoneyFormatter.ZERO),
            rules.roundingMode
        )

        val sourceRef = input?.sourceRef ?: "NO-INPUT"
        val lines = buildList {
            add(
                CalculationLine(
                    label = "Basic salary",
                    componentType = ComponentType.FIXED_EARNING,
                    amount = basic,
                    formulaDescription = "Fixed monthly basic (${employee.category.displayName})",
                    rate = basic,
                    quantity = BigDecimal.ONE,
                    policyVersion = rules.version,
                    sourceReference = "EMP-${employee.employeeId}"
                )
            )
            add(
                CalculationLine(
                    label = "Allowances",
                    componentType = ComponentType.FIXED_EARNING,
                    amount = allowances,
                    formulaDescription = "Fixed monthly allowances",
                    rate = allowances,
                    quantity = BigDecimal.ONE,
                    policyVersion = rules.version,
                    sourceReference = "EMP-${employee.employeeId}"
                )
            )
            if (overtimeEarnings > BigDecimal.ZERO) {
                add(
                    CalculationLine(
                        label = "Overtime this month",
                        componentType = ComponentType.VARIABLE_EARNING,
                        amount = overtimeEarnings,
                        formulaDescription = "${overtimeHours} hrs × ${MoneyFormatter.formatInr(rules.overtimeHourlyRate)}/hr",
                        rate = rules.overtimeHourlyRate,
                        quantity = BigDecimal.valueOf(overtimeHours.toLong()),
                        policyVersion = rules.version,
                        sourceReference = sourceRef
                    )
                )
            }
            if (arrearsAndExtra > BigDecimal.ZERO) {
                add(
                    CalculationLine(
                        label = "Adjustments / arrears",
                        componentType = ComponentType.ONE_TIME_EARNING,
                        amount = arrearsAndExtra,
                        formulaDescription = "Approved arrears or manual allowance",
                        rate = arrearsAndExtra,
                        quantity = BigDecimal.ONE,
                        policyVersion = rules.version,
                        sourceReference = approvedArrears.firstOrNull()?.id ?: sourceRef
                    )
                )
            }
            add(
                CalculationLine(
                    label = "Provident fund (sample)",
                    componentType = ComponentType.STATUTORY_DEDUCTION,
                    amount = pfDeduction,
                    formulaDescription = "Sample policy rule (${rules.version})",
                    rate = pfDeduction,
                    quantity = BigDecimal.ONE,
                    policyVersion = rules.version,
                    sourceReference = rules.version
                )
            )
            add(
                CalculationLine(
                    label = "Professional tax (sample)",
                    componentType = ComponentType.STATUTORY_DEDUCTION,
                    amount = ptDeduction,
                    formulaDescription = "Sample policy rule (${rules.version})",
                    rate = ptDeduction,
                    quantity = BigDecimal.ONE,
                    policyVersion = rules.version,
                    sourceReference = rules.version
                )
            )
            if (unpaidLeaveDeduction > BigDecimal.ZERO) {
                add(
                    CalculationLine(
                        label = "Unpaid leave, $unpaidLeaveDays day${if (unpaidLeaveDays == 1) "" else "s"}",
                        componentType = ComponentType.LEAVE_DEDUCTION,
                        amount = unpaidLeaveDeduction,
                        formulaDescription = "$unpaidLeaveDays day(s) × ${MoneyFormatter.formatInr(rules.unpaidLeaveDailyRate)}/day",
                        rate = rules.unpaidLeaveDailyRate,
                        quantity = BigDecimal.valueOf(unpaidLeaveDays.toLong()),
                        policyVersion = rules.version,
                        sourceReference = sourceRef
                    )
                )
            }
            if (otherDedRounded > BigDecimal.ZERO) {
                add(
                    CalculationLine(
                        label = "Other deduction",
                        componentType = ComponentType.OTHER_DEDUCTION,
                        amount = otherDedRounded,
                        formulaDescription = input?.reasonNote?.ifBlank { "Manual deduction" } ?: "Manual deduction",
                        rate = otherDedRounded,
                        quantity = BigDecimal.ONE,
                        policyVersion = rules.version,
                        sourceReference = sourceRef
                    )
                )
            }
        }

        val flags = buildList {
            if (overtimeHours >= 12) {
                add("Overtime ${MoneyFormatter.formatInr(overtimeEarnings)}, above usual")
            }
            if (!employee.bankChangedNotice.isNullOrBlank()) {
                add(employee.bankChangedNotice)
            }
            if (unpaidLeaveDays > 0 && readiness == EmployeeReadiness.READY) {
                add("Unpaid leave deducted")
            }
        }

        return EmployeeCalculationResult(
            employee = employee,
            input = input,
            readiness = readiness,
            readinessReason = reason,
            exceptionResolverRole = resolverRole,
            exceptionSource = exceptionSource,
            recurringGross = recurringGross,
            overtimeEarnings = overtimeEarnings,
            arrearsEarnings = arrearsAndExtra,
            grossEarnings = grossEarnings,
            pfDeduction = pfDeduction,
            ptDeduction = ptDeduction,
            unpaidLeaveDeduction = unpaidLeaveDeduction,
            otherDeduction = otherDedRounded,
            totalDeductions = totalDeductions,
            netPayable = netPayable,
            lines = lines,
            approvalFlags = flags
        )
    }

    private data class ReadinessAssessment(
        val readiness: EmployeeReadiness,
        val reason: String,
        val resolverRole: String?,
        val source: String?
    )

    private fun evaluateReadiness(
        employee: EmployeePayrollProfile,
        input: PayrollInput?
    ): ReadinessAssessment {
        if (employee.hasMissingEffectiveDateRevision) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.BLOCKED,
                reason = "Salary revision has no effective date",
                resolverRole = "Payroll operator",
                source = "Salary record"
            )
        }
        if (!employee.hasBankAccount) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.BLOCKED,
                reason = "Bank account number is missing",
                resolverRole = "Payroll operator",
                source = "Employee record"
            )
        }
        if (input == null || input.payableDays == null) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.PENDING,
                reason = "Attendance total not entered",
                resolverRole = "Payroll operator",
                source = "Attendance"
            )
        }
        if (input.overtimeRequiresApproval) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.PENDING,
                reason = "Overtime awaiting approval",
                resolverRole = "Approver",
                source = "Manual entry"
            )
        }
        if (input.unpaidLeaveRequiresApproval) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.PENDING,
                reason = "Unpaid leave awaiting approval",
                resolverRole = "Approver",
                source = "Manual entry"
            )
        }
        if (input.importHasWarning) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.PENDING,
                reason = "Imported row has a warning",
                resolverRole = "Payroll operator",
                source = "File import"
            )
        }
        return ReadinessAssessment(
            readiness = EmployeeReadiness.READY,
            reason = "Inputs complete",
            resolverRole = null,
            source = null
        )
    }
}
