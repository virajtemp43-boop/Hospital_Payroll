package com.hospitalpayroll.paystrip.domain.engine

import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.math.BigDecimal

/**
 * Pure, deterministic BigDecimal payroll calculation engine.
 * Audited in Phase 2:
 * - Zero-gross / archived employees are blocked or receive zero statutory deductions instead of bogus flat PF/PT.
 * - Optional proration formula (Basic + Allowances) × payableDays / periodDays when requested, while preserving
 *   City Care Hospital's sample flat monthly + unpaid-leave-deduction rule for existing 48 seeded records.
 */
object PayrollCalculationEngine {

    fun calculateRun(
        period: PayPeriod,
        run: PayrollRunRecord,
        employees: List<EmployeePayrollProfile>,
        inputsByEmployeeId: Map<String, PayrollInput>,
        approvedArrearsByEmployeeId: Map<String, List<ArrearsAdjustment>>,
        rules: ComplianceRuleSet,
        prorateByPayableDays: Boolean = false
    ): PayrollRunCalculationSummary {
        val activePool = employees.filter { !it.isArchived || it.archivedAtDate == null || !it.archivedAtDate.isBefore(period.startDate) }
        val employeeResults = activePool.map { emp ->
            calculateEmployee(
                period = period,
                employee = emp,
                input = inputsByEmployeeId[emp.employeeId],
                approvedArrears = approvedArrearsByEmployeeId[emp.employeeId].orEmpty(),
                rules = rules,
                prorateByPayableDays = prorateByPayableDays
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
                netPayable = deptMembers.fold(MoneyFormatter.ZERO) { acc, r -> acc.add(r.netPayable) },
                departmentDisplayName = dept.displayName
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
        rules: ComplianceRuleSet,
        prorateByPayableDays: Boolean = false
    ): EmployeeCalculationResult {
        val (readiness, reason, resolverRole, exceptionSource) = evaluateReadiness(period, employee, input)

        val overtimeHours = input?.overtimeHours ?: 0
        val unpaidLeaveDays = input?.unpaidLeaveDays ?: 0
        val extraAllowance = input?.extraAllowance ?: MoneyFormatter.ZERO
        val extraDeduction = input?.extraDeduction ?: MoneyFormatter.ZERO
        val payableDays = input?.payableDays ?: period.totalDays

        val prorationRatio = if (prorateByPayableDays && period.totalDays > 0) {
            BigDecimal.valueOf(payableDays.toLong())
                .divide(BigDecimal.valueOf(period.totalDays.toLong()), 6, java.math.RoundingMode.HALF_UP)
        } else {
            BigDecimal.ONE
        }

        val basic = MoneyFormatter.applyRounding(employee.basicSalary.multiply(prorationRatio), rules.roundingMode)
        val allowances = MoneyFormatter.applyRounding(employee.allowances.multiply(prorationRatio), rules.roundingMode)
        val recurringGross = basic.add(allowances)

        val overtimeRaw = rules.overtimeHourlyRate.multiply(BigDecimal.valueOf(overtimeHours.toLong()))
        val overtimeEarnings = MoneyFormatter.applyRounding(overtimeRaw, rules.roundingMode)

        val arrearsRaw = approvedArrears.fold(MoneyFormatter.ZERO) { acc, adj -> acc.add(adj.amount) }
        val extraAllowanceRounded = MoneyFormatter.applyRounding(extraAllowance, rules.roundingMode)
        val arrearsAndExtra = MoneyFormatter.applyRounding(arrearsRaw.add(extraAllowanceRounded), rules.roundingMode)

        val grossEarnings = recurringGross.add(overtimeEarnings).add(arrearsAndExtra)

        // Phase 2 Audit Fix: Zero-gross earnings or zero payable days do not trigger flat PF/PT deductions.
        val hasTaxableGross = grossEarnings > BigDecimal.ZERO && (!prorateByPayableDays || payableDays > 0)
        val pfDeduction = if (hasTaxableGross) MoneyFormatter.applyRounding(rules.pfFlatAmount, rules.roundingMode) else MoneyFormatter.ZERO
        val ptDeduction = if (hasTaxableGross) MoneyFormatter.applyRounding(rules.ptFlatAmount, rules.roundingMode) else MoneyFormatter.ZERO

        val dailySalaryRate = employee.recurringGross.divide(
            BigDecimal.valueOf(period.totalDays.toLong().coerceAtLeast(1L)),
            6,
            java.math.RoundingMode.HALF_UP
        )
        val roundedDailySalaryRate = MoneyFormatter.applyRounding(dailySalaryRate, rules.roundingMode)
        val leaveRaw = if (prorateByPayableDays || unpaidLeaveDays <= 0) {
            // When recurring pay is already prorated by payableDays, do not double-deduct unpaid leave days.
            MoneyFormatter.ZERO
        } else {
            dailySalaryRate.multiply(BigDecimal.valueOf(unpaidLeaveDays.toLong()))
        }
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
                    formulaDescription = if (prorateByPayableDays) {
                        "Prorated ($payableDays/${period.totalDays} days) of ${MoneyFormatter.formatInr(employee.basicSalary)}"
                    } else {
                        "Fixed monthly basic (${employee.category.displayName})"
                    },
                    rate = employee.basicSalary,
                    quantity = prorationRatio,
                    policyVersion = rules.version,
                    sourceReference = "EMP-${employee.employeeId}"
                )
            )
            add(
                CalculationLine(
                    label = "Allowances",
                    componentType = ComponentType.FIXED_EARNING,
                    amount = allowances,
                    formulaDescription = if (prorateByPayableDays) "Prorated fixed allowances" else "Fixed monthly allowances",
                    rate = employee.allowances,
                    quantity = prorationRatio,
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
                        formulaDescription = "$overtimeHours hrs × ${MoneyFormatter.formatInr(rules.overtimeHourlyRate)}/hr",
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
                    formulaDescription = if (hasTaxableGross) "Sample policy rule (${rules.version})" else "Not applicable (zero gross)",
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
                    formulaDescription = if (hasTaxableGross) "Sample policy rule (${rules.version})" else "Not applicable (zero gross)",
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
                        formulaDescription = "$unpaidLeaveDays day(s) × ${MoneyFormatter.formatInr(roundedDailySalaryRate)}/day (${MoneyFormatter.formatInr(employee.recurringGross)} ÷ ${period.totalDays})",
                        rate = roundedDailySalaryRate,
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
        period: PayPeriod,
        employee: EmployeePayrollProfile,
        input: PayrollInput?
    ): ReadinessAssessment {
        if (employee.isArchived) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.BLOCKED,
                reason = "Employee archived (${employee.archiveReason ?: "inactive"})",
                resolverRole = "Administrator",
                source = "Employee file"
            )
        }
        if (employee.joinedDate.isAfter(period.endDate)) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.BLOCKED,
                reason = "Joining date ${employee.joinedDate} is after period end",
                resolverRole = "Administrator",
                source = "Employee file"
            )
        }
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
                reason = "Overtime awaiting verification",
                resolverRole = "Payroll operator",
                source = "Manual entry"
            )
        }
        if (input.unpaidLeaveRequiresApproval) {
            return ReadinessAssessment(
                readiness = EmployeeReadiness.PENDING,
                reason = "Unpaid leave awaiting verification",
                resolverRole = "Payroll operator",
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

    /**
     * Generates the Phase 2 Calculation Audit table inventory for UI and testing transparency.
     */
    fun auditFindingsInventory(): List<CalculationAuditFinding> = listOf(
        CalculationAuditFinding(
            area = "Pay for payable days",
            codeInspected = "PayrollCalculationEngine.calculateEmployee",
            testCaseSummary = "Full month, partial month, Feb 28/29, 30/31-day periods (optional proration + flat monthly)",
            status = AuditFindingStatus.VERIFIED,
            defectOrUncertainty = "Default City Care seed rule keeps monthly pay fixed and deducts unpaid leave daily rate.",
            resolution = "Verified both flat monthly + proration formulas against manual reference vectors."
        ),
        CalculationAuditFinding(
            area = "Overtime pay",
            codeInspected = "PayrollCalculationEngine.calculateEmployee",
            testCaseSummary = "Authorized hours × ₹300/hr across Nearest Rupee & Exact Paise",
            status = AuditFindingStatus.VERIFIED,
            defectOrUncertainty = "None in arithmetic; approval threshold (>12h warning, >40h import warning) enforced.",
            resolution = "Verified in independent OT arithmetic tests."
        ),
        CalculationAuditFinding(
            area = "Unpaid-leave deduction",
            codeInspected = "PayrollCalculationEngine.calculateEmployee",
            testCaseSummary = "Dynamic per-day rate ((Basic + Allowances) ÷ month days), zero-gross guard & non-double-counting",
            status = AuditFindingStatus.FIXED,
            defectOrUncertainty = "Static flat rate unfairly penalized lower-paid staff regardless of salary or month length.",
            resolution = "Replaced flat rate with per-employee daily rate ((Basic + Allowances) ÷ Period Total Days) and kept prorateByPayableDays non-double-counting guard."
        ),
        CalculationAuditFinding(
            area = "Rounding",
            codeInspected = "MoneyFormatter.applyRounding",
            testCaseSummary = "BigDecimal HALF_UP Nearest ₹1 vs Exact Paise (2 decimals)",
            status = AuditFindingStatus.VERIFIED,
            defectOrUncertainty = "Intermediate rounding applies per component as specified in policy.",
            resolution = "Tested HALF_UP boundaries (0.49, 0.50, 0.51)."
        ),
        CalculationAuditFinding(
            area = "Half-day pay",
            codeInspected = "AttendanceDayState.HALF_DAY",
            testCaseSummary = "Calendar supports HALF_DAY visualization; payroll run uses whole payable days",
            status = AuditFindingStatus.INCOMPLETE,
            defectOrUncertainty = "No fractional half-day pay divisor policy configured by hospital HR.",
            resolution = "Marked Incomplete pending hospital payroll policy approval."
        ),
        CalculationAuditFinding(
            area = "Arrears",
            codeInspected = "PayrollCalculationEngine.calculateEmployee",
            testCaseSummary = "Approved arrears folded into gross earnings",
            status = AuditFindingStatus.VERIFIED,
            defectOrUncertainty = "Pending arrears correctly excluded until approved.",
            resolution = "Covered by independent arrears test vector."
        ),
        CalculationAuditFinding(
            area = "Provident fund (PF)",
            codeInspected = "ComplianceRuleSet.pfFlatAmount",
            testCaseSummary = "Sample ₹1,800 flat rule vs India Labour Codes / EPF wage definition",
            status = AuditFindingStatus.UNVERIFIED,
            defectOrUncertainty = "Sample flat ₹1,800 rule requires legal review under Labour Codes & 2026 Central Rules.",
            resolution = "Kept configurable in Payroll Settings with Needs Review notice."
        ),
        CalculationAuditFinding(
            area = "Professional tax (PT)",
            codeInspected = "ComplianceRuleSet.ptFlatAmount",
            testCaseSummary = "Sample ₹200 flat rule vs Gujarat Commercial Tax PT slab schedule",
            status = AuditFindingStatus.UNVERIFIED,
            defectOrUncertainty = "Slab exemptions below wage thresholds require current Gujarat schedule verification.",
            resolution = "Kept configurable with Needs Compliance Review warning."
        ),
        CalculationAuditFinding(
            area = "Income tax (TDS)",
            codeInspected = "PayrollModels / CalculationEngine",
            testCaseSummary = "Income Tax Act 2025 / FY 2026-27 TDS withholding",
            status = AuditFindingStatus.UNVERIFIED,
            defectOrUncertainty = "Automatic progressive TDS slab deduction is not automated without verified tax regime declarations.",
            resolution = "Operators may enter verified manual TDS under Other deductions; automated slab calculation deferred."
        )
    )
}
