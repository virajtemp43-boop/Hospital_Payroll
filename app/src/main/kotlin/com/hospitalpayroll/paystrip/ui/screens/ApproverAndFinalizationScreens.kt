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
import java.math.BigDecimal

/**
 * Screen 03 (Phase 2 Upgraded): Approve payroll — All 48+ run employees with
 * tabs, search, department filters, sort, reviewed tracking, and SoD gate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovePayrollScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExceptions: () -> Unit,
    onOpenFinalize: () -> Unit,
    onOpenEmployeeDetail: (String) -> Unit,
    onOpenArrears: () -> Unit = {}
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val run = snapshot.activeRun
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val currentUser = snapshot.currentUser

    var statusTab by remember { mutableIntStateOf(0) } // 0 All, 1 To review, 2 Reviewed, 3 Pending, 4 Blocked
    var searchQuery by remember { mutableStateOf("") }
    var deptFilter by remember { mutableStateOf<String?>(null) }
    var sortIdx by remember { mutableIntStateOf(0) } // 0 Flagged first, 1 Name, 2 Net desc
    var periodMenuOpen by remember { mutableStateOf(false) }

    var showApproveConfirm by remember { mutableStateOf(false) }
    var showSendBackSheet by remember { mutableStateOf(false) }
    var sendBackReason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val reviewedIds = run.reviewedEmployeeIds
    val customFlags = run.flaggedEmployees

    val isContributorSodConflict = remember(run, currentUser, snapshot.rules) {
        currentUser != null && !snapshot.rules.preparerMayApprove &&
            (currentUser.userId == run.preparedById || currentUser.userId in run.contributorIds)
    }

    val excludedCount = summary.pendingCount + summary.blockedCount
    val statusTone = when (run.state) {
        PayrollRunState.APPROVED, PayrollRunState.FINALIZED_LOCKED -> TagTone.READY
        PayrollRunState.RETURNED_FOR_CORRECTION -> TagTone.BLOCKED
        else -> TagTone.PENDING
    }

    val deptNames = remember(summary) {
        listOf("All") + summary.employeeResults.map { it.employee.displayDepartmentName }.distinct().sorted()
    }

    val filteredEmployees = remember(summary, statusTab, searchQuery, deptFilter, sortIdx, reviewedIds, customFlags) {
        val q = searchQuery.trim().lowercase()
        val list = summary.employeeResults.filter { res ->
            val emp = res.employee
            val isReviewed = emp.employeeId in reviewedIds
            val tabMatch = when (statusTab) {
                1 -> res.readiness == EmployeeReadiness.READY && !isReviewed
                2 -> isReviewed
                3 -> res.readiness == EmployeeReadiness.PENDING
                4 -> res.readiness == EmployeeReadiness.BLOCKED
                else -> true
            }
            val deptMatch = deptFilter == null || emp.displayDepartmentName.equals(deptFilter, ignoreCase = true)
            val searchMatch = q.isEmpty() ||
                emp.fullName.lowercase().contains(q) ||
                emp.employeeId.lowercase().contains(q) ||
                emp.displayDepartmentName.lowercase().contains(q)
            tabMatch && deptMatch && searchMatch
        }
        when (sortIdx) {
            1 -> list.sortedBy { it.employee.fullName }
            2 -> list.sortedByDescending { it.netPayable }
            else -> list.sortedWith(
                compareByDescending<EmployeeCalculationResult> {
                    it.approvalFlags.isNotEmpty() || it.employee.employeeId in customFlags
                }.thenByDescending { it.readiness != EmployeeReadiness.READY }
                    .thenBy { it.employee.employeeId }
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.review_run),
            unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
            showBack = false,
            onNoticesClick = onOpenNotices,
            onSettingsClick = onOpenSettings,
            trailingAction = {
                Box {
                    IconButton(onClick = { periodMenuOpen = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = "Switch pay period", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = periodMenuOpen,
                        onDismissRequest = { periodMenuOpen = false }
                    ) {
                        snapshot.periods.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.label) },
                                onClick = {
                                    periodMenuOpen = false
                                    viewModel.selectPeriod(p.periodId)
                                }
                            )
                        }
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ClipboardChartCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(summary.period.label, style = PayStripTypography.Caption, color = colors.muted)
                    HospitalTag(run.state.localizedLabel(), statusTone)
                }
                Text(MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), style = PayStripTypography.AmountHero, color = colors.ink)
                Text(
                    "${summary.includedCount} ${localizedText("included", "સામેલ")} • ${summary.pendingCount} ${appStr(R.string.status_pending)} • ${summary.blockedCount} ${appStr(R.string.status_blocked)} • ${reviewedIds.size}/${summary.totalStaffCount} ${localizedText("reviewed", "સમીક્ષિત")}",
                    style = PayStripTypography.Caption,
                    color = colors.muted
                )
            }

            if (isContributorSodConflict && run.state == PayrollRunState.REVIEW_REQUIRED) {
                StatusNoteBanner(
                    localizedText(
                        "Separation of duties: you prepared or edited this run (${run.preparedByName}), so another independent approver must approve it.",
                        "જવાબદારીઓનું વિભાજન: તમે આ રન તૈયાર/સંપાદિત કર્યો છે (${run.preparedByName}), તેથી અન્ય સ્વતંત્ર મંજૂરકર્તાએ મંજૂર કરવું આવશ્યક છે."
                    ),
                    TagTone.BLOCKED
                )
            }

            SectionBox {
                KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(summary.grossEarningsTotal, includePaise), showTopDivider = false)
                KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(summary.totalDeductions, includePaise))
                KeyValueRow(appStr(R.string.prepared_by), summary.preparedBy)
            }

            CrossSectionHeader(appStr(R.string.all_run_employees_fmt, summary.totalStaffCount))

            PayStripTextField(
                label = "Search staff",
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Name, ID (HSP-1002), or department",
                leadingIcon = Icons.Rounded.Search
            )

            FilterTabRow(
                titles = listOf(
                    "All (${summary.totalStaffCount})",
                    "To review",
                    "Reviewed (${reviewedIds.size})",
                    "Pending (${summary.pendingCount})",
                    "Blocked (${summary.blockedCount})"
                ),
                selectedIndex = statusTab,
                onSelect = { statusTab = it }
            )

            // Department & Sort filter chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                deptNames.forEach { dName ->
                    val selected = (deptFilter == null && dName == "All") || deptFilter == dName
                    FilterChip(
                        selected = selected,
                        onClick = { deptFilter = if (dName == "All") null else dName },
                        label = { Text(dName) }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Flagged first", "Name A-Z", "Net ↓").forEachIndexed { idx, s ->
                    FilterChip(
                        selected = sortIdx == idx,
                        onClick = { sortIdx = idx },
                        label = { Text(s) }
                    )
                }
            }

            if (filteredEmployees.isEmpty()) {
                StatusNoteBanner("No employees match the selected review filters.", TagTone.PENDING)
            } else {
                SectionBox {
                    filteredEmployees.forEachIndexed { idx, res ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        val emp = res.employee
                        val isReviewed = emp.employeeId in reviewedIds
                        val flagNote = customFlags[emp.employeeId] ?: res.approvalFlags.firstOrNull()
                        val tone = when (res.readiness) {
                            EmployeeReadiness.READY -> TagTone.READY
                            EmployeeReadiness.PENDING -> TagTone.PENDING
                            EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onOpenEmployeeDetail(emp.employeeId) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(
                                avatar = emp.avatar,
                                size = 44.dp,
                                readinessBorder = res.readiness,
                                photoPath = emp.photoPath
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        emp.fullName,
                                        style = PayStripTypography.BodyBold,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isReviewed) {
                                        Icon(Icons.Rounded.Verified, contentDescription = "Reviewed", tint = colors.green, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(
                                    "${emp.employeeId} • ${emp.displayDepartmentName}",
                                    style = PayStripTypography.Caption,
                                    color = colors.muted
                                )
                                if (!flagNote.isNullOrBlank()) {
                                    Text(
                                        "Flag: $flagNote",
                                        style = PayStripTypography.Caption,
                                        color = if (emp.employeeId in customFlags) colors.red else colors.amber,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(MoneyFormatter.formatInr(res.netPayable, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                                HospitalTag(res.readiness.displayName, tone)
                            }
                        }
                    }
                }
            }

            val pendingArrearsCount = remember(snapshot.arrears) {
                snapshot.arrears.count { it.status == EmployeeReadiness.PENDING }
            }
            if (pendingArrearsCount > 0) {
                TactileButton(
                    text = "Approve $pendingArrearsCount pending arrears adjustment(s)",
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.Update,
                    onClick = onOpenArrears
                )
            }

            if (excludedCount > 0) {
                TactileButton("Review $excludedCount unresolved exceptions", style = TactileButtonStyle.SECONDARY, onClick = onOpenExceptions)
            }

            if (errorMsg != null) {
                StatusNoteBanner(errorMsg!!, TagTone.BLOCKED)
            }

            if (run.state == PayrollRunState.APPROVED || run.state == PayrollRunState.FINALIZED_LOCKED) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RubberStampBadge(if (run.state == PayrollRunState.FINALIZED_LOCKED) appStr(R.string.run_locked) else appStr(R.string.run_approved))
                    Text("${appStr(R.string.approved_by)}: ${run.approvedByName ?: appStr(R.string.role_approver)}.", style = PayStripTypography.Body, color = colors.ink)
                    TactileButton(appStr(R.string.go_to_finalization), leadingIcon = Icons.Rounded.Lock, onClick = onOpenFinalize)
                }
            } else if (run.state == PayrollRunState.RETURNED_FOR_CORRECTION) {
                StatusNoteBanner("${localizedText("Sent back to", "પરત મોકલેલ")} ${run.preparedByName}: ${run.returnReason.orEmpty()}", TagTone.PENDING)
            }
        }

        if (run.state != PayrollRunState.APPROVED && run.state != PayrollRunState.FINALIZED_LOCKED) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TactileButton(appStr(R.string.send_back), style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = {
                    errorMsg = null
                    showSendBackSheet = true
                })
                TactileButton(
                    text = appStr(R.string.approve_payroll),
                    leadingIcon = Icons.Rounded.VerifiedUser,
                    enabled = !isContributorSodConflict,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        errorMsg = null
                        showApproveConfirm = true
                    }
                )
            }
        }
    }

    if (showApproveConfirm) {
        AppLockConfirmSheet(
            title = appStr(R.string.confirm_payroll_approval),
            subtitle = "Approve ${MoneyFormatter.formatInr(summary.netPayableTotal, includePaise)} for ${summary.includedCount} staff (${reviewedIds.size}/${summary.totalStaffCount} reviewed)?",
            confirmButtonText = appStr(R.string.approve_payroll),
            appLockEnabled = snapshot.preferences.appLockEnabled,
            onVerifyPassword = { pw, cb -> viewModel.verifyPasswordForAppLock(pw, cb) },
            onConfirm = {
                showApproveConfirm = false
                viewModel.approveRun { res ->
                    if (res is ActionResult.Failure) errorMsg = res.message
                }
            },
            onDismiss = { showApproveConfirm = false }
        )
    }

    if (showSendBackSheet) {
        var sheetError by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showSendBackSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(appStr(R.string.send_back), style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField(appStr(R.string.reason_required), sendBackReason, { sendBackReason = it; sheetError = null }, singleLine = false)
                if (sheetError != null) StatusNoteBanner(sheetError!!, TagTone.BLOCKED)
                TactileButton(appStr(R.string.send_back_to_operator), onClick = {
                    viewModel.sendBackRun(sendBackReason) { res ->
                        when (res) {
                            is ActionResult.Success -> showSendBackSheet = false
                            is ActionResult.Failure -> sheetError = res.message
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showSendBackSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Phase 2 Approver Per-Employee Detail Screen (Read-Only breakdown, comparison vs prev month, Flag & Mark Reviewed)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApproverEmployeeDetailScreen(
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
    val isReviewed = emp.employeeId in run.reviewedEmployeeIds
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
                title = appStr(R.string.employee_review),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TactileButton(
                    text = if (existingFlag != null) "Edit / clear flag" else "Flag",
                    style = TactileButtonStyle.DANGER,
                    leadingIcon = Icons.Rounded.Flag,
                    modifier = Modifier.weight(1f),
                    onClick = { showFlagSheet = true }
                )
                TactileButton(
                    text = if (isReviewed) "Reviewed ✓" else "Mark reviewed",
                    style = if (isReviewed) TactileButtonStyle.SECONDARY else TactileButtonStyle.PRIMARY,
                    leadingIcon = Icons.Rounded.Verified,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        viewModel.markEmployeeReviewed(emp.employeeId, !isReviewed) { res ->
                            banner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HospitalTag(
                                calc.readiness.displayName,
                                when (calc.readiness) {
                                    EmployeeReadiness.READY -> TagTone.READY
                                    EmployeeReadiness.PENDING -> TagTone.PENDING
                                    EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                                }
                            )
                            if (isReviewed) HospitalTag("Reviewed", TagTone.READY)
                        }
                    }
                }
            }

            StatusNoteBanner(
                "Read-only approver view: Approvers review, flag, or approve figures. Edits require Operator permission.",
                TagTone.PENDING
            )

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (existingFlag != null) {
                StatusNoteBanner("Approver flag: $existingFlag", TagTone.BLOCKED)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionBox {
                KeyValueRow(appStr(R.string.audit_period), summary.period.label, showTopDivider = false)
                KeyValueRow(appStr(R.string.employees_included), "${summary.includedCount} / ${summary.totalStaffCount}")
                KeyValueRow(appStr(R.string.approved_by), run.approvedByName ?: appStr(R.string.status_pending))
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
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
                            Text("${adj.reason}, ${MoneyFormatter.formatInr(adj.amount, includePaise)}", style = PayStripTypography.Caption, color = colors.muted)
                        }
                        HospitalTag(
                            adj.status.displayName,
                            if (adj.status == EmployeeReadiness.READY) TagTone.READY else TagTone.PENDING
                        )
                    }
                }
            }
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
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
    var activeTab by remember { mutableIntStateOf(0) }
    var selectedSlip by remember { mutableStateOf<PayslipRecord?>(null) }
    var showMarkPaidSheet by remember { mutableStateOf(false) }
    var batchRef by remember { mutableStateOf("NEFT-2026-1231") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val novTotal = remember(snapshot.novemberPayslips) {
        snapshot.novemberPayslips.fold(MoneyFormatter.ZERO) { acc, p -> acc.add(p.netPayable) }
    }
    val decLockedSlips = remember(snapshot.allPayslips) {
        snapshot.allPayslips.filter { it.periodId == "2026-12" }
    }
    val decNotPaidYet = decLockedSlips.any { it.paymentStatus != PayslipPaymentStatus.PAID }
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
            if (activeTab == 1 && decLockedSlips.isNotEmpty() && decNotPaidYet) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton(appStr(R.string.record_payment_batch), leadingIcon = Icons.Rounded.Payments, onClick = { showMarkPaidSheet = true })
                }
            }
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
            FilterTabRow(listOf("November", "December"), activeTab) { activeTab = it }

            if (activeTab == 0) {
                Text(
                    "${MoneyFormatter.formatInr(novTotal, includePaise)} to ${snapshot.novemberPayslips.size} staff, marked paid on 30 November.",
                    style = PayStripTypography.Body,
                    color = colors.ink
                )
            } else {
                if (decLockedSlips.isEmpty()) {
                    StatusNoteBanner("December is not finalized, so nothing is due yet.", TagTone.PENDING)
                } else if (decNotPaidYet) {
                    StatusNoteBanner("December is finalized (${decLockedSlips.size} staff). Recorded status: Not paid.", TagTone.PENDING)
                } else {
                    StatusNoteBanner("December (${decLockedSlips.size} staff) recorded as Paid.", TagTone.READY)
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            Text("This records payment status. It does not move money.", style = PayStripTypography.Caption, color = colors.muted)

            val listToShow = if (activeTab == 0) snapshot.novemberPayslips else decLockedSlips
            if (listToShow.isNotEmpty()) {
                SectionBox {
                    listToShow.forEachIndexed { idx, slip ->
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
                                Text(MoneyFormatter.formatInr(slip.netPayable, includePaise), style = PayStripTypography.Caption, color = colors.muted)
                            }
                            HospitalTag(
                                slip.paymentStatus.displayName,
                                if (slip.paymentStatus == PayslipPaymentStatus.PAID) TagTone.READY else TagTone.PENDING
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMarkPaidSheet) {
        ModalBottomSheet(onDismissRequest = { showMarkPaidSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Record payment batch", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("Enter the bank transfer reference for December 2026 (${decLockedSlips.size} staff).", style = PayStripTypography.Body, color = colors.muted)
                PayStripTextField("Payment batch reference *", batchRef, { batchRef = it })
                TactileButton("Mark ${decLockedSlips.size} payslips as Paid", enabled = batchRef.isNotBlank(), onClick = {
                    viewModel.markPeriodPaid("2026-12", batchRef) { res ->
                        showMarkPaidSheet = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showMarkPaidSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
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
                    KeyValueRow("Reference", slip.paymentReference ?: slip.auditRef, useMonospaceValue = true)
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
