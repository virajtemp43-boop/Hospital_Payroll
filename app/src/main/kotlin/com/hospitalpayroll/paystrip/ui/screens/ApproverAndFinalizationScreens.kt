package com.hospitalpayroll.paystrip.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
import java.math.BigDecimal

/**
 * Operator Per-Employee Payroll Detail Screen (breakdown, variance vs previous month, and flagging)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperatorPayrollDetailScreen(
    employeeId: String,
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val run = snapshot.activeRun
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE

    val calc = summary.employeeResults.firstOrNull { it.employee.employeeId == employeeId }
        ?: summary.employeeResults.firstOrNull()
        ?: return
    val emp = calc.employee
    val novSlip = snapshot.novemberPayslips.firstOrNull { it.employeeId == emp.employeeId }
    val netDelta = novSlip?.let { calc.netPayable.subtract(it.netPayable) }
    val existingFlag = run.flaggedEmployees[emp.employeeId]

    val attDays = snapshot.attendanceDays.filter { it.employeeId == emp.employeeId && it.periodId == snapshot.activePeriod.periodId }
    val presentDays = attDays.count { it.state == AttendanceDayState.PRESENT }
    val notRecordedDays = attDays.count { it.state == AttendanceDayState.NOT_RECORDED }

    var showFlagSheet by remember { mutableStateOf(false) }
    var flagNote by remember(existingFlag) { mutableStateOf(existingFlag.orEmpty()) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = localizedText("Employee pay breakdown", "કર્મચારી પગાર વિગત"),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .navigationBarsPadding()
            ) {
                TactileButton(
                    text = if (existingFlag != null) "Edit / clear flag" else "Flag for follow-up",
                    style = if (existingFlag != null) TactileButtonStyle.SECONDARY else TactileButtonStyle.DANGER,
                    leadingIcon = Icons.Rounded.Flag,
                    onClick = { showFlagSheet = true }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionBox {
                Row(modifier = Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    StaffAvatarCanvas(emp.avatar, size = 56.dp, readinessBorder = calc.readiness, photoPath = emp.photoPath)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(emp.fullName, style = PayStripTypography.PageTitle, color = colors.ink)
                        Text("${emp.employeeId} • ${emp.designation} • ${emp.displayDepartmentName}", style = PayStripTypography.Caption, color = colors.muted)
                        Spacer(Modifier.height(4.dp))
                        HospitalTag(
                            calc.readiness.displayName,
                            when (calc.readiness) {
                                EmployeeReadiness.READY -> TagTone.READY
                                EmployeeReadiness.PENDING -> TagTone.PENDING
                                EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                            }
                        )
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (existingFlag != null) {
                StatusNoteBanner("Payroll flag: $existingFlag", TagTone.BLOCKED)
            }
            if (calc.approvalFlags.isNotEmpty()) {
                StatusNoteBanner("System flags: ${calc.approvalFlags.joinToString("; ")}", TagTone.PENDING)
            }

            CrossSectionHeader("${localizedText("Pay breakdown", "પગાર વિગત")} (${summary.period.label})")
            SectionBox {
                KeyValueRow(appStr(R.string.basic_salary), MoneyFormatter.formatInr(emp.basicSalary, includePaise), showTopDivider = false)
                KeyValueRow(appStr(R.string.allowances), MoneyFormatter.formatInr(emp.allowances, includePaise))
                KeyValueRow(appStr(R.string.overtime_pay_fmt, calc.input?.overtimeHours ?: 0), MoneyFormatter.formatInr(calc.overtimeEarnings, includePaise))
                KeyValueRow(appStr(R.string.approved_arrears), MoneyFormatter.formatInr(calc.arrearsEarnings, includePaise))
                KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(calc.grossEarnings, includePaise), valueColor = colors.primary)
                KeyValueRow("PF + PT", MoneyFormatter.formatInr(calc.pfDeduction.add(calc.ptDeduction), includePaise))
                KeyValueRow(appStr(R.string.unpaid_leave_fmt, calc.input?.unpaidLeaveDays ?: 0), MoneyFormatter.formatInr(calc.unpaidLeaveDeduction, includePaise))
                KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(calc.totalDeductions, includePaise), valueColor = colors.red)
                KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(calc.netPayable, includePaise), valueColor = colors.primary)
            }

            CrossSectionHeader(localizedText("Variance vs November 2026", "નવેમ્બર 2026 સાથે સરખામણી"))
            SectionBox {
                if (novSlip == null) {
                    KeyValueRow(localizedText("Prior payslip", "પાછલી પેસ્લિપ"), localizedText("Not issued", "જારી નથી"), showTopDivider = false)
                } else {
                    val deltaSign = if ((netDelta ?: BigDecimal.ZERO) >= BigDecimal.ZERO) "+" else "-"
                    val deltaAbs = (netDelta ?: BigDecimal.ZERO).abs()
                    KeyValueRow(localizedText("November net", "નવેમ્બર ચોખ્ખો પગાર"), MoneyFormatter.formatInr(novSlip.netPayable, includePaise), showTopDivider = false)
                    KeyValueRow(localizedText("Current period net", "ચાલુ સમયગાળો ચોખ્ખો પગાર"), MoneyFormatter.formatInr(calc.netPayable, includePaise))
                    KeyValueRow(
                        localizedText("Net change", "ચોખ્ખો ફેરફાર"),
                        "$deltaSign${MoneyFormatter.formatInr(deltaAbs, includePaise)}",
                        valueColor = if ((netDelta ?: BigDecimal.ZERO).abs() > BigDecimal("2500")) colors.amber else colors.primary
                    )
                }
            }

            CrossSectionHeader(localizedText("Attendance & source metadata", "હાજરી અને સ્ત્રોત માહિતી"))
            SectionBox {
                KeyValueRow(appStr(R.string.payable_days), "${calc.input?.payableDays ?: 0} / ${summary.period.totalDays}", showTopDivider = false)
                KeyValueRow(localizedText("Calendar marks", "કેલેન્ડર નોંધ"), "$presentDays ${appStr(R.string.att_present)}, $notRecordedDays ${appStr(R.string.att_not_recorded)}")
                KeyValueRow(appStr(R.string.input_source), calc.input?.sourceMethod?.displayName ?: appStr(R.string.missing))
                KeyValueRow(localizedText("Bank account", "બેંક ખાતું"), emp.maskedBankAccount)
            }
        }
    }

    if (showFlagSheet) {
        ModalBottomSheet(onDismissRequest = { showFlagSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${localizedText("Flag", "ફ્લેગ કરો")} ${emp.fullName}", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField(localizedText("Flag reason (clear text to remove flag)", "ફ્લેગનું કારણ (દૂર કરવા માટે ખાલી રાખો)"), flagNote, { flagNote = it }, singleLine = false, placeholder = "e.g. Verify overtime sheets with Nursing Lead")
                TactileButton(if (flagNote.isBlank()) appStr(R.string.clear_flag) else appStr(R.string.save_flag), style = if (flagNote.isBlank()) TactileButtonStyle.SECONDARY else TactileButtonStyle.DANGER, onClick = {
                    viewModel.flagEmployeeInRun(emp.employeeId, flagNote) { res ->
                        showFlagSheet = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showFlagSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 15: Finalize and lock
 */
@Composable
fun FinalizeAndLockScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExceptions: () -> Unit,
    onOpenReports: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val run = snapshot.activeRun
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var confirmedCheck by remember { mutableStateOf(false) }
    var showLockSheet by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val isLocked = run.state == PayrollRunState.FINALIZED_LOCKED

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.finalize_payroll),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (!isLocked) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton(
                        text = appStr(R.string.finalize_payroll),
                        style = TactileButtonStyle.DANGER,
                        leadingIcon = Icons.Rounded.Lock,
                        enabled = confirmedCheck,
                        onClick = { errorMsg = null; showLockSheet = true }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            SectionBox(modifier = Modifier.demoTarget("demo_approve_lock")) {
                KeyValueRow(appStr(R.string.audit_period), summary.period.label, showTopDivider = false)
                KeyValueRow(appStr(R.string.employees_included), "${summary.includedCount} / ${summary.totalStaffCount}")
                KeyValueRow(localizedText("Prepared / locked by", "તૈયાર / લોક કરનાર"), run.finalizedByName ?: run.preparedByName)
                KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(summary.netPayableTotal, includePaise))
                KeyValueRow(appStr(R.string.unresolved), "${summary.pendingCount} ${appStr(R.string.status_pending)}, ${summary.blockedCount} ${appStr(R.string.status_blocked)}")
            }

            if (!isLocked) {
                val excluded = summary.pendingCount + summary.blockedCount
                StatusNoteBanner(
                    "Finalizing locks this run. Later changes need a separate adjustment. The $excluded unresolved employees are left out. It does not pay anyone.",
                    TagTone.BLOCKED
                )
                TactileButton("View the $excluded unresolved", style = TactileButtonStyle.SECONDARY, onClick = onOpenExceptions)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { confirmedCheck = !confirmedCheck }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = confirmedCheck, onCheckedChange = { confirmedCheck = it })
                    Spacer(Modifier.width(8.dp))
                    Text("I have checked the totals and exclusions.", style = PayStripTypography.Body, color = colors.ink)
                }
                if (errorMsg != null) StatusNoteBanner(errorMsg!!, TagTone.BLOCKED)
            } else {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RubberStampBadge("LOCKED", colors.green)
                    StatusNoteBanner(
                        "Locked. Audit ref ${run.auditRef ?: "PS-FIN-01"}. Payment status: not paid.",
                        TagTone.READY
                    )
                    TactileButton(appStr(R.string.view_reports), style = TactileButtonStyle.SECONDARY, onClick = onOpenReports)
                }
            }
            }
            FloatingFeedbackBanner(
                banner = errorMsg?.let { it to TagTone.BLOCKED },
                onDismiss = { errorMsg = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showLockSheet) {
        AppLockConfirmSheet(
            title = "Lock ${summary.period.label}?",
            subtitle = "${MoneyFormatter.formatInr(summary.netPayableTotal, includePaise)} for ${summary.includedCount} employees. This cannot be undone.",
            confirmButtonText = "Yes, lock this payroll",
            appLockEnabled = snapshot.preferences.appLockEnabled,
            isDanger = true,
            onVerifyPassword = { pw, cb -> viewModel.verifyPasswordForAppLock(pw, cb) },
            onConfirm = {
                showLockSheet = false
                viewModel.finalizeAndLock(confirmedCheck) { res ->
                    if (res is ActionResult.Failure) errorMsg = res.message
                }
            },
            onDismiss = { showLockSheet = false }
        )
    }
}

/**
 * Screen 24: Arrears (Create + Approve Pending Adjustments)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrearsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var showNewSheet by remember { mutableStateOf(false) }
    var selectedArrears by remember { mutableStateOf<ArrearsAdjustment?>(null) }
    var selectedEmpIdx by remember { mutableIntStateOf(0) }
    var selectedPeriodIdx by remember { mutableIntStateOf(0) }
    val periods = listOf("November 2026", "October 2026")
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.arrears),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(appStr(R.string.new_adjustment), leadingIcon = Icons.Rounded.Add, onClick = { showNewSheet = true })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            Text("Corrections are added to a later run. Finalized payslips are never rewritten.", style = PayStripTypography.Body, color = colors.ink)
            SectionBox {
                snapshot.arrears.forEachIndexed { idx, adj ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { selectedArrears = adj }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StaffAvatarCanvas(adj.avatar, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(adj.employeeName, style = PayStripTypography.BodyBold, color = colors.ink)
                            Text("${adj.reason}, ${MoneyFormatter.formatInr(adj.amount, includePaise)}".locDigits(), style = PayStripTypography.Caption, color = colors.muted)
                        }
                        HospitalTag(
                            adj.status.displayName,
                            if (adj.status == EmployeeReadiness.READY) TagTone.READY else TagTone.PENDING
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            }
            FloatingFeedbackBanner(
                banner = banner,
                onDismiss = { banner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (selectedArrears != null) {
        val adj = selectedArrears!!
        ModalBottomSheet(onDismissRequest = { selectedArrears = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${adj.employeeName} — Arrears", style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Belongs to period", adj.belongsToPeriodLabel, showTopDivider = false)
                    KeyValueRow("Amount", MoneyFormatter.formatInr(adj.amount, includePaise))
                    KeyValueRow("Reason", adj.reason)
                    KeyValueRow("Status", adj.status.displayName)
                }
                if (adj.status == EmployeeReadiness.PENDING) {
                    TactileButton("Approve adjustment", onClick = {
                        viewModel.approveArrears(adj.id) { res ->
                            selectedArrears = null
                            banner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedArrears = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showNewSheet) {
        val emp = snapshot.employees.getOrNull(selectedEmpIdx)
        ModalBottomSheet(onDismissRequest = { showNewSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New adjustment", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripDropdownField(
                    label = "Employee",
                    selectedText = emp?.let { "${it.fullName}, ${it.employeeId}" } ?: "",
                    options = snapshot.employees.map { "${it.fullName}, ${it.employeeId}" },
                    onSelect = { selectedEmpIdx = it }
                )
                PayStripDropdownField(
                    label = "Pay period it belongs to",
                    selectedText = periods[selectedPeriodIdx],
                    options = periods,
                    onSelect = { selectedPeriodIdx = it }
                )
                PayStripTextField("Amount, ₹", amount, { amount = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                PayStripTextField("Reason", reason, { reason = it })
                TactileButton(
                    text = "Send for approval",
                    enabled = (MoneyFormatter.ofString(amount)?.toDouble() ?: 0.0) > 0.0 && reason.isNotBlank(),
                    onClick = {
                        if (emp != null) {
                            viewModel.addArrears(emp.employeeId, periods[selectedPeriodIdx], amount, reason) { res ->
                                showNewSheet = false
                                amount = ""; reason = ""
                                banner = when (res) {
                                    is ActionResult.Success -> res.message to TagTone.READY
                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                }
                            }
                        }
                    }
                )
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showNewSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 25: Payments (Includes Recording Paid Status with Bank Reference for Finalized Runs)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val availablePeriods = remember(snapshot.periods, snapshot.allPayslips) {
        snapshot.periods.sortedByDescending { it.periodId }
    }
    var selectedPeriodId by remember(snapshot.activePeriod.periodId) {
        mutableStateOf(
            snapshot.allPayslips.firstOrNull { it.periodId == snapshot.activePeriod.periodId }?.periodId
                ?: availablePeriods.firstOrNull()?.periodId
                ?: "2026-12"
        )
    }
    val selectedPeriod = availablePeriods.firstOrNull { it.periodId == selectedPeriodId } ?: snapshot.activePeriod
    var selectedSlip by remember { mutableStateOf<PayslipRecord?>(null) }
    var showBatchRefSheet by remember { mutableStateOf(false) }
    var showSecurityLockSheet by remember { mutableStateOf(false) }
    var batchRef by remember(selectedPeriodId) {
        mutableStateOf("NEFT-${selectedPeriodId.replace("-", "")}")
    }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val periodSlips = remember(snapshot.allPayslips, selectedPeriodId) {
        snapshot.allPayslips.filter { it.periodId == selectedPeriodId }
    }
    val periodTotal = remember(periodSlips) {
        periodSlips.fold(MoneyFormatter.ZERO) { acc, p -> acc.add(p.netPayable) }
    }
    val unpaidSlips = remember(periodSlips) {
        periodSlips.filter { it.paymentStatus != PayslipPaymentStatus.PAID }
    }
    val hasPendingPayments = unpaidSlips.isNotEmpty()
    val canRecordPayments = snapshot.currentUser?.let {
        com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy.hasPermission(it, Permission.RECORD_PAYMENTS)
    } == true
    val avatarById = remember(snapshot.employees) { snapshot.employees.associateBy { it.employeeId } }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.payments),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (canRecordPayments && periodSlips.isNotEmpty() && hasPendingPayments) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton(
                        text = "${appStr(R.string.record_payment_batch)} (${unpaidSlips.size})",
                        leadingIcon = Icons.Rounded.Payments,
                        onClick = { showBatchRefSheet = true }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            if (availablePeriods.isNotEmpty()) {
                PayStripDropdownField(
                    label = localizedText("Pay period", "પગાર સમયગાળો"),
                    selectedText = selectedPeriod.label,
                    options = availablePeriods.map { it.label },
                    onSelect = { idx ->
                        selectedPeriodId = availablePeriods[idx].periodId
                        banner = null
                    }
                )
            }

            if (periodSlips.isEmpty()) {
                StatusNoteBanner(
                    text = localizedText(
                        "${selectedPeriod.label} is not finalized & locked yet, so no payslips are due.",
                        "${selectedPeriod.label} હજી ફાઇનલ અને લોક થયેલ નથી."
                    ),
                    tone = TagTone.PENDING,
                    modifier = Modifier.demoTarget("demo_record_paid")
                )
            } else if (hasPendingPayments) {
                StatusNoteBanner(
                    text = localizedText(
                        "${selectedPeriod.label} finalized (${MoneyFormatter.formatInr(periodTotal, includePaise)} across ${periodSlips.size} staff). ${unpaidSlips.size} Not paid yet.",
                        "${selectedPeriod.label} ફાઇનલ (${MoneyFormatter.formatInr(periodTotal, includePaise)}). ${unpaidSlips.size} ચૂકવવાના બાકી."
                    ),
                    tone = TagTone.PENDING,
                    modifier = Modifier.demoTarget("demo_record_paid")
                )
            } else {
                StatusNoteBanner(
                    text = localizedText(
                        "${selectedPeriod.label} (${MoneyFormatter.formatInr(periodTotal, includePaise)} to ${periodSlips.size} staff) is PAID and permanently locked.",
                        "${selectedPeriod.label} (${MoneyFormatter.formatInr(periodTotal, includePaise)}) ચૂકવેલ અને કાયમી લોક છે."
                    ),
                    tone = TagTone.READY,
                    modifier = Modifier.demoTarget("demo_record_paid")
                )
            }

            Text(
                localizedText(
                    "Admin & Operator authorized • Once marked Paid with security confirmation, payment status cannot be reverted or edited.",
                    "એડમિન અને ઓપરેટર અધિકૃત • સુરક્ષા પુષ્ટિ પછી 'ચૂકવેલ' સ્થિતિ બદલી શકાતી નથી."
                ),
                style = PayStripTypography.Caption,
                color = colors.muted
            )

            if (periodSlips.isNotEmpty()) {
                SectionBox {
                    periodSlips.forEachIndexed { idx, slip ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        val emp = avatarById[slip.employeeId]
                        val av = emp?.avatar ?: snapshot.employees.firstOrNull()?.avatar ?: com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData.employees.first().avatar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { selectedSlip = slip }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(av, size = 44.dp, photoPath = emp?.photoPath)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(slip.employeeName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(MoneyFormatter.formatInr(slip.netPayable, includePaise).locDigits(), style = PayStripTypography.Caption, color = colors.muted)
                            }
                            HospitalTag(
                                slip.paymentStatus.displayName,
                                if (slip.paymentStatus == PayslipPaymentStatus.PAID) TagTone.READY else TagTone.PENDING
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            }
            FloatingFeedbackBanner(
                banner = banner,
                onDismiss = { banner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showBatchRefSheet) {
        ModalBottomSheet(onDismissRequest = { showBatchRefSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Record payment batch", "ચુકવણી બેચ નોંધો"), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(
                    localizedText(
                        "Enter the bank transfer / UTR reference for ${selectedPeriod.label} (${unpaidSlips.size} staff). Security confirmation required.",
                        "${selectedPeriod.label} (${unpaidSlips.size} સ્ટાફ) માટે બેંક સંદર્ભ દાખલ કરો. સુરક્ષા પુષ્ટિ જરૂરી છે."
                    ),
                    style = PayStripTypography.Body,
                    color = colors.muted
                )
                PayStripTextField("Payment batch reference *", batchRef, { batchRef = it })
                TactileButton(
                    text = localizedText("Continue to security lock (${unpaidSlips.size})", "સુરક્ષા લોક માટે આગળ વધો (${unpaidSlips.size})"),
                    enabled = batchRef.isNotBlank(),
                    leadingIcon = Icons.Rounded.VerifiedUser,
                    onClick = {
                        showBatchRefSheet = false
                        showSecurityLockSheet = true
                    }
                )
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showBatchRefSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showSecurityLockSheet) {
        AppLockConfirmSheet(
            title = localizedText("Lock payments as Paid?", "ચુકવણી 'ચૂકવેલ' તરીકે લોક કરવી?"),
            subtitle = localizedText(
                "Marks ${unpaidSlips.size} payslips in ${selectedPeriod.label} as PAID ($batchRef). This action is permanent and cannot be reverted.",
                "${selectedPeriod.label} ની ${unpaidSlips.size} પેસ્લિપ કાયમી PAID તરીકે લોક થશે ($batchRef)."
            ),
            confirmButtonText = localizedText("Confirm & Lock Paid", "પુષ્ટિ કરો અને PAID લોક કરો"),
            appLockEnabled = snapshot.preferences.appLockEnabled,
            isDanger = false,
            onVerifyPassword = { pw, cb -> viewModel.verifyPasswordForAppLock(pw, cb) },
            onConfirm = {
                showSecurityLockSheet = false
                viewModel.markPeriodPaid(selectedPeriodId, batchRef) { res ->
                    banner = when (res) {
                        is ActionResult.Success -> res.message to TagTone.READY
                        is ActionResult.Failure -> res.message to TagTone.BLOCKED
                    }
                }
            },
            onDismiss = { showSecurityLockSheet = false }
        )
    }

    if (selectedSlip != null) {
        val slip = selectedSlip!!
        ModalBottomSheet(onDismissRequest = { selectedSlip = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(slip.employeeName, style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Period", slip.periodLabel, showTopDivider = false)
                    KeyValueRow("Net payable", MoneyFormatter.formatInr(slip.netPayable, includePaise))
                    KeyValueRow("Status", slip.paymentStatus.displayName)
                    if (slip.paidDateLabel != null) KeyValueRow("Paid date", slip.paidDateLabel!!)
                    KeyValueRow("Reference", slip.paymentReference ?: slip.auditRef, useMonospaceValue = true)
                }
                if (slip.paymentStatus == PayslipPaymentStatus.PAID) {
                    StatusNoteBanner(
                        localizedText("Locked as PAID — read-only financial record.", "PAID તરીકે લોક છે — ફેરફાર શક્ય નથી."),
                        TagTone.READY
                    )
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedSlip = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 26: Pay questions
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayQuestionsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var selected by remember { mutableStateOf<PayrollQueryRecord?>(null) }
    var replyText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.pay_questions),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Questions staff send about their pay.", style = PayStripTypography.Body, color = colors.ink)
            SectionBox {
                snapshot.payQuestions.forEachIndexed { idx, q ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { selected = q; replyText = q.reply.orEmpty() }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StaffAvatarCanvas(q.avatar, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(q.employeeName, style = PayStripTypography.BodyBold, color = colors.ink)
                            Text(q.issueTitle, style = PayStripTypography.Caption, color = colors.muted)
                        }
                        HospitalTag(
                            if (q.answered) "Answered" else "Open",
                            if (q.answered) TagTone.READY else TagTone.PENDING
                        )
                    }
                }
            }
        }
    }

    if (selected != null) {
        val sel = selected!!
        ModalBottomSheet(onDismissRequest = { selected = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(sel.issueTitle, style = PayStripTypography.PageTitle, color = colors.ink)
                Text("${sel.employeeName}, ${sel.periodLabel}", style = PayStripTypography.Body, color = colors.muted)
                StatusNoteBanner(sel.explanation, TagTone.PENDING)
                PayStripTextField("Your reply", replyText, { replyText = it })
                TactileButton(
                    text = "Send reply",
                    enabled = replyText.isNotBlank(),
                    onClick = {
                        viewModel.replyToPayQuestion(sel.id, replyText) {
                            selected = null
                        }
                    }
                )
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selected = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
