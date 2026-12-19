package com.hospitalpayroll.paystrip.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography

/**
 * Screen 03: Approve payroll (Approver home)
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
    onOpenEmployeeReview: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val run = snapshot.activeRun
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE

    val reviewMap = remember(snapshot.employeeReviews, run.runId) {
        snapshot.employeeReviews.filter { it.runId == run.runId }.associateBy { it.employeeId }
    }
    val readyResults = remember(summary) { summary.employeeResults.filter { it.readiness == EmployeeReadiness.READY } }
    val reviewedCount = remember(readyResults, reviewMap) {
        readyResults.count { reviewMap[it.employee.employeeId]?.status == EmployeeReviewStatus.REVIEWED }
    }
    val remainingReview = (readyResults.size - reviewedCount).coerceAtLeast(0)

    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=To review, 2=Reviewed, 3=Pending, 4=Blocked
    var deptIdx by remember { mutableIntStateOf(0) }
    val deptOptions = listOf("All departments") + Department.entries.map { it.displayName }
    var sortIdx by remember { mutableIntStateOf(0) }
    val sortOptions = listOf("Name", "Employee ID", "Net high to low", "Net low to high")
    var search by remember { mutableStateOf("") }

    val filteredEmployees = remember(summary, reviewMap, filterTab, deptIdx, sortIdx, search) {
        summary.employeeResults
            .filter { res ->
                val revStatus = reviewMap[res.employee.employeeId]?.status ?: EmployeeReviewStatus.TO_REVIEW
                val matchesTab = when (filterTab) {
                    1 -> res.readiness == EmployeeReadiness.READY && revStatus != EmployeeReviewStatus.REVIEWED
                    2 -> revStatus == EmployeeReviewStatus.REVIEWED
                    3 -> res.readiness == EmployeeReadiness.PENDING
                    4 -> res.readiness == EmployeeReadiness.BLOCKED
                    else -> true
                }
                val matchesDept = deptIdx == 0 || res.employee.department.displayName == deptOptions[deptIdx]
                val q = search.trim().lowercase()
                val matchesSearch = q.isEmpty() || res.employee.fullName.lowercase().contains(q) || res.employee.employeeId.lowercase().contains(q)
                matchesTab && matchesDept && matchesSearch
            }
            .let { list ->
                when (sortIdx) {
                    1 -> list.sortedBy { it.employee.employeeId }
                    2 -> list.sortedByDescending { it.netPayable }
                    3 -> list.sortedBy { it.netPayable }
                    else -> list.sortedBy { it.employee.fullName }
                }
            }
    }

    var showApproveConfirm by remember { mutableStateOf(false) }
    var showSendBackSheet by remember { mutableStateOf(false) }
    var sendBackReason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    val excludedCount = summary.pendingCount + summary.blockedCount
    val statusTone = when (run.state) {
        PayrollRunState.APPROVED, PayrollRunState.FINALIZED_LOCKED -> TagTone.READY
        PayrollRunState.RETURNED_FOR_CORRECTION -> TagTone.BLOCKED
        else -> TagTone.PENDING
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.approve_payroll),
            unreadNoticeCount = snapshot.notices.count { !it.isRead },
            showBack = false,
            onNoticesClick = onOpenNotices,
            onSettingsClick = onOpenSettings
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ClipboardChartCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(run.runId, style = PayStripTypography.Code, color = colors.muted)
                    HospitalTag(run.state.displayName, statusTone)
                }
                Text(MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), style = PayStripTypography.AmountHero, color = colors.ink)
                Text("${summary.period.label}, ${summary.includedCount} included (${MoneyFormatter.formatInr(summary.grossEarningsTotal, includePaise)} gross, ${MoneyFormatter.formatInr(summary.totalDeductions, includePaise)} ded.), $excludedCount excluded", style = PayStripTypography.Caption, color = colors.muted)
            }

            StatusNoteBanner(
                text = "Run gate: $reviewedCount of ${readyResults.size} ready employees reviewed. ${if (remainingReview > 0) "$remainingReview left to review." else "All ready staff verified."}",
                tone = if (remainingReview == 0) TagTone.READY else TagTone.PENDING
            )

            if (remainingReview > 0 && run.state != PayrollRunState.FINALIZED_LOCKED) {
                TactileButton(
                    text = "Mark all $remainingReview remaining as reviewed",
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.DoneAll,
                    onClick = {
                        viewModel.markAllReadyReviewed { res ->
                            when (res) {
                                is ActionResult.Success -> infoMsg = res.message
                                is ActionResult.Failure -> errorMsg = res.message
                            }
                        }
                    }
                )
            }

            FilterTabRow(
                titles = listOf("All ${summary.totalStaffCount}", "To review $remainingReview", "Reviewed $reviewedCount", "Blocked $excludedCount"),
                selectedIndex = when (filterTab) {
                    3, 4 -> 3
                    else -> filterTab
                },
                onSelect = { idx -> filterTab = if (idx == 3) 4 else idx }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    PayStripDropdownField("Department", deptOptions[deptIdx], deptOptions) { deptIdx = it }
                }
                Box(modifier = Modifier.weight(1f)) {
                    PayStripDropdownField("Sort by", sortOptions[sortIdx], sortOptions) { sortIdx = it }
                }
            }

            PayStripTextField("Search employee", search, { search = it }, placeholder = "Name or HSP-1001", leadingIcon = Icons.Rounded.Search)

            CrossSectionHeader("Employees (${filteredEmployees.size} shown)")
            if (filteredEmployees.isEmpty()) {
                StatusNoteBanner("No employees match the selected filters.", TagTone.PENDING)
            } else {
                SectionBox {
                    filteredEmployees.forEachIndexed { idx, res ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        val rev = reviewMap[res.employee.employeeId]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onOpenEmployeeReview(res.employee.employeeId) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(res.employee.avatar, size = 42.dp, photoPath = res.employee.photoPath)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.employee.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text("${res.employee.employeeId} • ${res.employee.department.displayName}", style = PayStripTypography.Caption, color = colors.muted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (res.readiness == EmployeeReadiness.READY) MoneyFormatter.formatInr(res.netPayable, includePaise) else "Excluded",
                                    style = PayStripTypography.BodyBold,
                                    color = colors.ink
                                )
                                val chipLabel = when {
                                    res.readiness != EmployeeReadiness.READY -> res.readiness.displayName
                                    rev?.status == EmployeeReviewStatus.REVIEWED -> "Reviewed"
                                    rev?.status == EmployeeReviewStatus.FLAGGED -> "Flagged"
                                    else -> "To review"
                                }
                                val chipTone = when {
                                    res.readiness == EmployeeReadiness.BLOCKED || rev?.status == EmployeeReviewStatus.FLAGGED -> TagTone.BLOCKED
                                    rev?.status == EmployeeReviewStatus.REVIEWED -> TagTone.READY
                                    else -> TagTone.PENDING
                                }
                                HospitalTag(chipLabel, chipTone)
                            }
                        }
                    }
                }
            }

            TactileButton("See $excludedCount excluded employees", style = TactileButtonStyle.SECONDARY, onClick = onOpenExceptions)

            Text("Approval confirms you verified these figures. It does not finalize or release payslips.", style = PayStripTypography.Caption, color = colors.muted)

            if (infoMsg != null) StatusNoteBanner(infoMsg!!, TagTone.READY)
            if (errorMsg != null) StatusNoteBanner(errorMsg!!, TagTone.BLOCKED)

            if (run.state == PayrollRunState.APPROVED || run.state == PayrollRunState.FINALIZED_LOCKED) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RubberStampBadge(if (run.state == PayrollRunState.FINALIZED_LOCKED) "LOCKED" else "APPROVED")
                    Text("Approved by ${run.approvedByName ?: "Approver"}. Ready to finalize.", style = PayStripTypography.Body, color = colors.ink)
                    TactileButton("Go to finalization", leadingIcon = Icons.Rounded.Lock, onClick = onOpenFinalize)
                }
            } else if (run.state == PayrollRunState.RETURNED_FOR_CORRECTION) {
                StatusNoteBanner("Sent back to ${run.preparedByName}: ${run.returnReason.orEmpty()}", TagTone.PENDING)
            }
        }

        if (run.state != PayrollRunState.APPROVED && run.state != PayrollRunState.FINALIZED_LOCKED) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TactileButton("Send back", style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = {
                    errorMsg = null
                    showSendBackSheet = true
                })
                TactileButton(
                    text = if (remainingReview > 0) "Approve ($remainingReview left)" else "Approve run",
                    leadingIcon = Icons.Rounded.VerifiedUser,
                    modifier = Modifier.weight(1.2f),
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
            title = "Confirm approval",
            subtitle = "Approve ${MoneyFormatter.formatInr(summary.netPayableTotal, includePaise)} for ${summary.includedCount} employees?",
            confirmButtonText = if (snapshot.preferences.appLockEnabled) "Confirm identity and approve" else "Approve payroll",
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
                Text("Send back", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Reason (required)", sendBackReason, { sendBackReason = it; sheetError = null })
                if (sheetError != null) StatusNoteBanner(sheetError!!, TagTone.BLOCKED)
                TactileButton("Send back", onClick = {
                    viewModel.sendBackRun(sendBackReason) { res ->
                        when (res) {
                            is ActionResult.Success -> showSendBackSheet = false
                            is ActionResult.Failure -> sheetError = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showSendBackSheet = false })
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
                title = stringResource(R.string.finalize_payroll),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
                        text = "Finalize and lock",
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
                KeyValueRow("Period", summary.period.label, showTopDivider = false)
                KeyValueRow("Employees included", "${summary.includedCount} of ${summary.totalStaffCount}")
                KeyValueRow("Approved by", run.approvedByName ?: "Pending approval")
                KeyValueRow("Net payable", MoneyFormatter.formatInr(summary.netPayableTotal, includePaise))
                KeyValueRow("Unresolved", "${summary.pendingCount} pending, ${summary.blockedCount} blocked")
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
                    TactileButton("View reports", style = TactileButtonStyle.SECONDARY, onClick = onOpenReports)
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
                title = stringResource(R.string.arrears),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton("New adjustment", leadingIcon = Icons.Rounded.Add, onClick = { showNewSheet = true })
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
        val activeEmployees = snapshot.employees.filter { !it.archived }
        val safeIdx = selectedEmpIdx.coerceIn(0, (activeEmployees.size - 1).coerceAtLeast(0))
        val emp = activeEmployees.getOrNull(safeIdx)
        ModalBottomSheet(onDismissRequest = { showNewSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New adjustment", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripDropdownField(
                    label = "Employee",
                    selectedText = emp?.let { "${it.fullName}, ${it.employeeId}" } ?: "",
                    options = activeEmployees.map { "${it.fullName}, ${it.employeeId}" },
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
                title = stringResource(R.string.payments),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (activeTab == 1 && decLockedSlips.isNotEmpty() && decNotPaidYet) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton("Record payment batch", leadingIcon = Icons.Rounded.Payments, onClick = { showMarkPaidSheet = true })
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
                        val av = emp?.avatar ?: snapshot.employees.first().avatar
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
                title = stringResource(R.string.pay_questions),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
