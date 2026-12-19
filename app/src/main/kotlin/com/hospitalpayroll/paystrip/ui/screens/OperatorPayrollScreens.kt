package com.hospitalpayroll.paystrip.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.importexport.ParsedSpreadsheet
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography

/**
 * Screen 01: Payroll run (Operator home) with Period Switcher & Live Realm Totals
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PayrollRunHomeScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNewRun: () -> Unit,
    onOpenInputs: () -> Unit,
    onOpenArrears: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenQuestions: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenExceptions: () -> Unit,
    onOpenEmployeeRecord: (String) -> Unit,
    onOpenCalendar: () -> Unit = {},
    onOpenExportCenter: () -> Unit = {},
    onOpenCalculationAudit: () -> Unit = {}
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var filterTab by remember { mutableIntStateOf(0) }
    var selectedEmp by remember { mutableStateOf<EmployeeCalculationResult?>(null) }
    var periodMenuOpen by remember { mutableStateOf(false) }

    val filteredStaff = remember(summary, filterTab) {
        when (filterTab) {
            1 -> summary.employeeResults.filter { it.readiness == EmployeeReadiness.READY }
            2 -> summary.employeeResults.filter { it.readiness == EmployeeReadiness.PENDING }
            3 -> summary.employeeResults.filter { it.readiness == EmployeeReadiness.BLOCKED }
            else -> summary.employeeResults
        }
    }

    val statusTone = when (summary.state) {
        PayrollRunState.APPROVED, PayrollRunState.FINALIZED_LOCKED -> TagTone.READY
        PayrollRunState.RETURNED_FOR_CORRECTION -> TagTone.BLOCKED
        else -> TagTone.PENDING
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = summary.period.label,
            unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
                        onDismissRequest = { periodMenuOpen = false },
                        modifier = Modifier.background(colors.card)
                    ) {
                        snapshot.periods.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.label, color = colors.ink, fontWeight = if (p.periodId == summary.period.periodId) FontWeight.Bold else FontWeight.Normal) },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ClipboardChartCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Payroll chart", style = PayStripTypography.BodyBold, color = colors.ink)
                    HospitalTag(summary.state.displayName, statusTone)
                }
                Text(
                    text = MoneyFormatter.formatInr(summary.netPayableTotal, includePaise),
                    style = PayStripTypography.AmountHero,
                    color = colors.ink
                )
                Text(
                    text = "Net payable for ${summary.includedCount} of ${summary.totalStaffCount} staff",
                    style = PayStripTypography.Body,
                    color = colors.muted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickActionTile("New run", Icons.Rounded.AddCircleOutline, Modifier.weight(1f), onOpenNewRun)
                QuickActionTile("Inputs", Icons.Rounded.EditNote, Modifier.weight(1f), onOpenInputs)
                QuickActionTile("Arrears", Icons.Rounded.Update, Modifier.weight(1f), onOpenArrears)
                QuickActionTile("Payments", Icons.Rounded.Payments, Modifier.weight(1f), onOpenPayments)
                QuickActionTile("Questions", Icons.Rounded.Forum, Modifier.weight(1f), onOpenQuestions)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickActionTile("Calendar", Icons.Rounded.CalendarMonth, Modifier.weight(1f), onOpenCalendar)
                QuickActionTile("Exceptions", Icons.Rounded.ReportProblem, Modifier.weight(1f), onOpenExceptions)
                QuickActionTile("Exports", Icons.Rounded.TableChart, Modifier.weight(1f), onOpenExportCenter)
                QuickActionTile("Rule audit", Icons.Rounded.FactCheck, Modifier.weight(1f), onOpenCalculationAudit)
            }

            FilterTabRow(
                titles = listOf(
                    "All ${summary.totalStaffCount}",
                    "Ready ${summary.includedCount}",
                    "Pending ${summary.pendingCount}",
                    "Blocked ${summary.blockedCount}"
                ),
                selectedIndex = filterTab,
                onSelect = { filterTab = it }
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.line)
            ) {
                FlowRow(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    maxItemsInEachRow = 5
                ) {
                    filteredStaff.forEach { res ->
                        Column(
                            modifier = Modifier
                                .width(62.dp)
                                .clickable(role = Role.Button) { selectedEmp = res }
                                .semantics {
                                    contentDescription = "${res.employee.fullName}, ${res.readiness.displayName}"
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StaffAvatarCanvas(
                                avatar = res.employee.avatar,
                                size = 52.dp,
                                photoPath = res.employee.photoPath,
                                readinessBorder = res.readiness,
                                showCornerBadge = true
                            )
                            Text(
                                text = res.employee.firstName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            TactileButton(
                text = "Review calculation",
                leadingIcon = Icons.Rounded.Calculate,
                onClick = onOpenPreview
            )
        }
    }

    if (selectedEmp != null) {
        val sel = selectedEmp!!
        val tagTone = when (sel.readiness) {
            EmployeeReadiness.READY -> TagTone.READY
            EmployeeReadiness.PENDING -> TagTone.PENDING
            EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
        }
        ModalBottomSheet(
            onDismissRequest = { selectedEmp = null },
            containerColor = colors.card
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StaffAvatarCanvas(avatar = sel.employee.avatar, size = 80.dp, photoPath = sel.employee.photoPath)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(sel.employee.fullName, style = PayStripTypography.PageTitle, color = colors.ink)
                        Text("${sel.employee.designation}, ${sel.employee.employeeId}", style = PayStripTypography.Body, color = colors.muted)
                        HospitalTag(sel.readiness.displayName, tagTone)
                    }
                }

                StatusNoteBanner(sel.readinessReason, tagTone)

                CrossSectionHeader("${summary.period.label} work")
                SectionBox {
                    KeyValueRow("Department", sel.employee.department.displayName, showTopDivider = false)
                    KeyValueRow("Staff code", sel.employee.barcodeCode, useMonospaceValue = true)
                    KeyValueRow("Payable days", sel.input?.payableDays?.toString() ?: "Not entered")
                    KeyValueRow("Unpaid leave days", (sel.input?.unpaidLeaveDays ?: 0).toString())
                    KeyValueRow("Overtime hours", (sel.input?.overtimeHours ?: 0).toString())
                }

                CrossSectionHeader("Pay")
                SectionBox {
                    KeyValueRow("Gross", MoneyFormatter.formatInr(sel.grossEarnings, includePaise), showTopDivider = false)
                    KeyValueRow("Deductions", MoneyFormatter.formatInr(sel.totalDeductions, includePaise))
                    KeyValueRow("Net", MoneyFormatter.formatInr(sel.netPayable, includePaise))
                }

                if (sel.readiness != EmployeeReadiness.READY) {
                    TactileButton("Resolve this", onClick = {
                        selectedEmp = null
                        onOpenExceptions()
                    })
                }
                TactileButton("Open staff record", style = TactileButtonStyle.SECONDARY, onClick = {
                    val eid = sel.employee.employeeId
                    selectedEmp = null
                    onOpenEmployeeRecord(eid)
                })
                TactileButton("Edit payroll inputs", style = TactileButtonStyle.SECONDARY, onClick = {
                    selectedEmp = null
                    onOpenInputs()
                })
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedEmp = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Screen 02: Add inputs (Manual / File import / Built-in attendance)
 * - Auto-populates existing input values when selecting an employee
 * - Includes Paid Leave, Allowance, Deduction, and Reason fields on Manual
 * - Clamps File Import column indices safely and shows previous Import Batches
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollInputsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPreview: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    val employeeOptions = remember(snapshot.employees) { snapshot.employees.filter { !it.archived } }
    var selectedEmpIdx by remember { mutableIntStateOf(0) }
    val safeEmpIdx = selectedEmpIdx.coerceIn(0, (employeeOptions.size - 1).coerceAtLeast(0))
    val selectedEmp = employeeOptions.getOrNull(safeEmpIdx)

    val existingCalc = remember(snapshot.activeSummary, selectedEmp?.employeeId) {
        snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == selectedEmp?.employeeId }
    }

    var payableDays by remember { mutableStateOf("31") }
    var paidLeave by remember { mutableStateOf("0") }
    var unpaidLeave by remember { mutableStateOf("0") }
    var otHours by remember { mutableStateOf("0") }
    var extraAllowance by remember { mutableStateOf("") }
    var extraDeduction by remember { mutableStateOf("") }
    var reasonNote by remember { mutableStateOf("") }

    // Pre-fill existing values whenever employee or active period changes
    LaunchedEffect(selectedEmp?.employeeId, snapshot.activePeriod.periodId) {
        val inp = existingCalc?.input
        payableDays = inp?.payableDays?.toString() ?: snapshot.activePeriod.totalDays.toString()
        paidLeave = (inp?.paidLeaveDays ?: 0).toString()
        unpaidLeave = (inp?.unpaidLeaveDays ?: 0).toString()
        otHours = (inp?.overtimeHours ?: 0).toString()
        extraAllowance = inp?.extraAllowance?.takeIf { it > java.math.BigDecimal.ZERO }?.toPlainString().orEmpty()
        extraDeduction = inp?.extraDeduction?.takeIf { it > java.math.BigDecimal.ZERO }?.toPlainString().orEmpty()
        reasonNote = inp?.reasonNote.orEmpty()
    }

    var feedbackBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    var showReviewSheet by remember { mutableStateOf(false) }

    // Import 4-step state
    var importStep by remember { mutableIntStateOf(0) }
    var spreadsheet by remember { mutableStateOf<ParsedSpreadsheet?>(null) }
    var empColIdx by remember { mutableIntStateOf(0) }
    var daysColIdx by remember { mutableIntStateOf(0) }
    var otColIdx by remember { mutableIntStateOf(0) }
    var leaveColIdx by remember { mutableIntStateOf(-1) }
    var importPreview by remember { mutableStateOf<ImportBatchPreview?>(null) }
    var showErrorSheet by remember { mutableStateOf(false) }
    var errorSheetText by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.parseImportUri(context, uri) { result ->
                result.onSuccess { parsed ->
                    val lastCol = (parsed.headers.size - 1).coerceAtLeast(0)
                    spreadsheet = parsed
                    empColIdx = parsed.headers.indexOfFirst { it.contains("id", true) }.coerceIn(0, lastCol)
                    daysColIdx = parsed.headers.indexOfFirst { it.contains("day", true) }.let { if (it >= 0) it else 1.coerceAtMost(lastCol) }
                    otColIdx = parsed.headers.indexOfFirst { it.contains("ot", true) || it.contains("over", true) }.let { if (it >= 0) it else 2.coerceAtMost(lastCol) }
                    leaveColIdx = parsed.headers.indexOfFirst { it.contains("leave", true) }
                    importStep = 1
                    feedbackBanner = null
                }.onFailure {
                    feedbackBanner = (it.message ?: "Import rejected. Choose a CSV or XLSX file.") to TagTone.BLOCKED
                }
            }
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.payroll_inputs),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton("Calculation preview", leadingIcon = Icons.Rounded.Calculate, onClick = onOpenPreview)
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
            StatusNoteBanner("Active pay period: ${snapshot.activePeriod.label} (${snapshot.activePeriod.totalDays} days)", TagTone.READY)

            FilterTabRow(
                titles = listOf("Manual", "File import", "Attendance"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it; feedbackBanner = null }
            )

            when (activeTab) {
                0 -> {
                    Text("Type values for one employee, then review and save them.", style = PayStripTypography.Body, color = colors.ink)
                    if (employeeOptions.isNotEmpty()) {
                        PayStripDropdownField(
                            label = "Employee",
                            selectedText = selectedEmp?.let { "${it.fullName}, ${it.employeeId}" } ?: "",
                            options = employeeOptions.map { "${it.fullName}, ${it.employeeId}" },
                            onSelect = { selectedEmpIdx = it; feedbackBanner = null }
                        )
                    }
                    PayStripTextField("Payable days *", payableDays, { payableDays = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Paid leave days", paidLeave, { paidLeave = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Unpaid leave days", unpaidLeave, { unpaidLeave = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Overtime hours", otHours, { otHours = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Allowance, ₹ (optional)", extraAllowance, { extraAllowance = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Deduction, ₹ (optional)", extraDeduction, { extraDeduction = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Reason / notes", reasonNote, { reasonNote = it }, placeholder = "Reason for adjustment or note")

                    TactileButton("Review entry", leadingIcon = Icons.Rounded.FactCheck, onClick = {
                        val d = payableDays.trim().toIntOrNull()
                        val pl = paidLeave.trim().toIntOrNull() ?: 0
                        val ul = unpaidLeave.trim().toIntOrNull() ?: 0
                        val ot = otHours.trim().toIntOrNull() ?: 0
                        if (d == null || d < 0 || pl < 0 || ul < 0 || (d + pl + ul) > snapshot.activePeriod.totalDays || ot < 0) {
                            feedbackBanner = "Enter valid payable days. Payable + paid leave + unpaid leave cannot exceed ${snapshot.activePeriod.totalDays}." to TagTone.BLOCKED
                        } else {
                            feedbackBanner = null
                            showReviewSheet = true
                        }
                    })
                }

                1 -> {
                    when (importStep) {
                        0 -> {
                            Text("Step 1 of 4. Choose a CSV or XLSX file for ${snapshot.activePeriod.label}.", style = PayStripTypography.BodyBold, color = colors.ink)
                            TactileButton("Choose file from device (CSV / XLSX)", leadingIcon = Icons.Rounded.UploadFile, onClick = {
                                filePicker.launch(arrayOf("*/*"))
                            })
                            TactileButton("Load sample december_overtime.csv", style = TactileButtonStyle.SECONDARY, onClick = {
                                val parsed = viewModel.loadSampleImport()
                                spreadsheet = parsed
                                empColIdx = 0; daysColIdx = 2; otColIdx = 3; leaveColIdx = 4
                                importStep = 1
                                feedbackBanner = null
                            })
                        }
                        1 -> {
                            val sheet = spreadsheet
                            if (sheet == null || sheet.headers.isEmpty()) {
                                importStep = 0
                            } else {
                                Text("Step 2 of 4. Match your columns (${sheet.fileName}).", style = PayStripTypography.BodyBold, color = colors.ink)
                                val colNames = sheet.headers.mapIndexed { idx, h -> "Column ${'A' + idx}: $h" }
                                val safeEmpCol = empColIdx.coerceIn(0, colNames.lastIndex)
                                val safeDaysCol = daysColIdx.coerceIn(0, colNames.lastIndex)
                                val safeOtCol = otColIdx.coerceIn(0, colNames.lastIndex)
                                PayStripDropdownField("Employee ID", colNames[safeEmpCol], colNames) { empColIdx = it }
                                PayStripDropdownField("Payable days", colNames[safeDaysCol], colNames) { daysColIdx = it }
                                PayStripDropdownField("Overtime hours", colNames[safeOtCol], colNames) { otColIdx = it }
                                TactileButton("Validate ${sheet.rows.size} rows", leadingIcon = Icons.Rounded.Rule, onClick = {
                                    importPreview = viewModel.buildImportPreview(
                                        sheet, safeEmpCol, safeDaysCol, safeOtCol,
                                        if (leaveColIdx in sheet.headers.indices) leaveColIdx else null
                                    )
                                    importStep = 2
                                })
                                TactileButton("Choose another file", style = TactileButtonStyle.SECONDARY, onClick = { importStep = 0 })
                            }
                        }
                        2 -> {
                            val prev = importPreview
                            if (prev == null) {
                                importStep = 0
                            } else {
                                Text("Step 3 of 4. Check before importing.", style = PayStripTypography.BodyBold, color = colors.ink)
                                if (prev.duplicateBatchDetected) {
                                    StatusNoteBanner("This exact file was already imported. Re-importing is blocked.", TagTone.BLOCKED)
                                }
                                SectionBox {
                                    KeyValueRow("Accepted", prev.acceptedCount.toString(), showTopDivider = false)
                                    KeyValueRow("Accepted with warnings", prev.warningCount.toString())
                                    KeyValueRow("Rejected", prev.rejectedCount.toString())
                                }
                                SectionBox {
                                    prev.rows.forEachIndexed { idx, row ->
                                        if (idx > 0) HorizontalDivider(color = colors.line)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Row ${row.rowNumber}: ${row.employeeId}", style = PayStripTypography.BodyBold, color = colors.ink)
                                                Text(row.message, style = PayStripTypography.Caption, color = colors.muted)
                                            }
                                            val tone = when (row.verdict) {
                                                ImportRowVerdict.ACCEPTED -> TagTone.READY
                                                ImportRowVerdict.WARNING -> TagTone.PENDING
                                                ImportRowVerdict.REJECTED -> TagTone.BLOCKED
                                            }
                                            HospitalTag(row.verdict.displayName, tone)
                                        }
                                    }
                                }
                                TactileButton("Download error report", style = TactileButtonStyle.SECONDARY, onClick = {
                                    viewModel.exportImportErrors(context, prev) { msg ->
                                        errorSheetText = msg
                                        showErrorSheet = true
                                    }
                                })
                                val importCount = prev.acceptedCount + prev.warningCount
                                TactileButton(
                                    text = "Import $importCount rows",
                                    enabled = importCount > 0 && !prev.duplicateBatchDetected,
                                    onClick = {
                                        viewModel.commitImportBatch(prev) { res ->
                                            when (res) {
                                                is ActionResult.Success -> {
                                                    feedbackBanner = "Step 4 of 4. ${res.message}" to TagTone.READY
                                                    importStep = 3
                                                }
                                                is ActionResult.Failure -> {
                                                    feedbackBanner = res.message to TagTone.BLOCKED
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        3 -> {
                            TactileButton("Import another file", style = TactileButtonStyle.SECONDARY, onClick = {
                                importStep = 0
                                feedbackBanner = null
                            })
                        }
                    }

                    if (snapshot.importBatches.isNotEmpty()) {
                        CrossSectionHeader("Recent import batches")
                        SectionBox {
                            snapshot.importBatches.forEachIndexed { idx, b ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                    Text("${b.batchId} • ${b.fileName}", style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text(
                                        "${b.acceptedCount} accepted, ${b.warningCount} warning, ${b.rejectedCount} rejected • ${b.uploadedBy} (${b.uploadedAtLabel})",
                                        style = PayStripTypography.Caption,
                                        color = colors.muted
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Text("Only what payroll needs. This does not manage shifts.", style = PayStripTypography.Body, color = colors.ink)
                    if (employeeOptions.isNotEmpty()) {
                        PayStripDropdownField(
                            label = "Employee",
                            selectedText = selectedEmp?.let { "${it.fullName}, ${it.employeeId}" } ?: "",
                            options = employeeOptions.map { "${it.fullName}, ${it.employeeId}" },
                            onSelect = { selectedEmpIdx = it; feedbackBanner = null }
                        )
                    }
                    PayStripTextField("Payable days *", payableDays, { payableDays = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Paid leave days", paidLeave, { paidLeave = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Unpaid leave days", unpaidLeave, { unpaidLeave = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Overtime hours", otHours, { otHours = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

                    val accounted = (payableDays.toIntOrNull() ?: 0) + (paidLeave.toIntOrNull() ?: 0) + (unpaidLeave.toIntOrNull() ?: 0)
                    SectionBox {
                        KeyValueRow("Days accounted for", "$accounted of ${snapshot.activePeriod.totalDays}", showTopDivider = false)
                    }

                    TactileButton("Review entry", leadingIcon = Icons.Rounded.EventAvailable, onClick = {
                        val d = payableDays.trim().toIntOrNull()
                        if (d == null || d < 0 || accounted > snapshot.activePeriod.totalDays) {
                            feedbackBanner = "Enter payable days. Total accounted days cannot exceed ${snapshot.activePeriod.totalDays}." to TagTone.BLOCKED
                        } else {
                            feedbackBanner = null
                            showReviewSheet = true
                        }
                    })
                }
            }

            if (feedbackBanner != null) {
                StatusNoteBanner(feedbackBanner!!.first, feedbackBanner!!.second)
            }
        }
    }

    if (showReviewSheet && selectedEmp != null) {
        ModalBottomSheet(onDismissRequest = { showReviewSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Check this entry", style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Employee", "${selectedEmp.fullName} (${selectedEmp.employeeId})", showTopDivider = false)
                    KeyValueRow("Payable days", payableDays)
                    KeyValueRow("Paid leave", paidLeave.ifBlank { "0" })
                    KeyValueRow("Unpaid leave", unpaidLeave.ifBlank { "0" })
                    KeyValueRow("Overtime hours", otHours.ifBlank { "0" })
                    if (extraAllowance.isNotBlank()) KeyValueRow("Allowance", "₹$extraAllowance")
                    if (extraDeduction.isNotBlank()) KeyValueRow("Deduction", "₹$extraDeduction")
                }
                TactileButton("Confirm and save", leadingIcon = Icons.Rounded.Check, onClick = {
                    val src = if (activeTab == 2) InputSourceMethod.BUILT_IN_INPUT else InputSourceMethod.MANUAL
                    viewModel.saveInput(
                        employeeId = selectedEmp.employeeId,
                        payableDays = payableDays,
                        paidLeaveDays = paidLeave,
                        unpaidLeaveDays = unpaidLeave,
                        overtimeHours = otHours,
                        extraAllowance = extraAllowance,
                        extraDeduction = extraDeduction,
                        reasonNote = reasonNote,
                        sourceMethod = src
                    ) { res ->
                        showReviewSheet = false
                        feedbackBanner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Edit", style = TactileButtonStyle.SECONDARY, onClick = { showReviewSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showErrorSheet) {
        ModalBottomSheet(onDismissRequest = { showErrorSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Error report", style = PayStripTypography.PageTitle, color = colors.ink)
                Text(errorSheetText, style = PayStripTypography.Body, color = colors.ink)
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { showErrorSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 19: New payroll run
 */
@Composable
fun NewPayrollRunScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInputs: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val options = listOf("January 2027" to "2027-01", "December 2026" to "dup")
    var selectedIdx by remember { mutableIntStateOf(0) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    var created by remember { mutableStateOf(false) }

    val selectedKey = options[selectedIdx].second
    val from = if (selectedKey == "dup") "1 Dec 2026" else "1 Jan 2027"
    val to = if (selectedKey == "dup") "31 Dec 2026" else "31 Jan 2027"

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.new_payroll_run),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (!created) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton("Create draft", leadingIcon = Icons.Rounded.Add, onClick = {
                        viewModel.createNewRun(selectedKey) { res ->
                            when (res) {
                                is ActionResult.Success -> {
                                    created = true
                                    banner = res.message to TagTone.READY
                                }
                                is ActionResult.Failure -> banner = res.message to TagTone.BLOCKED
                            }
                        }
                    })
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
            PayStripDropdownField(
                label = "Pay period",
                selectedText = options[selectedIdx].first,
                options = options.map { it.first },
                onSelect = { selectedIdx = it; banner = null; created = false }
            )
            SectionBox {
                KeyValueRow("Period starts", from, showTopDivider = false)
                KeyValueRow("Period ends", to)
                KeyValueRow("Employees on record", snapshot.employees.size.toString())
                KeyValueRow("Run type", "Regular monthly")
            }
            Text("Creating a draft calculates nothing final and pays nobody.", style = PayStripTypography.Body, color = colors.ink)
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
            if (created) TactileButton("Add inputs", onClick = onOpenInputs)
            HospitalSceneBanner()
        }
    }
}

/**
 * Screen 21: Calculation preview
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculationPreviewScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExceptions: () -> Unit,
    onOpenInputs: () -> Unit,
    onSentToApproval: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var activeTab by remember { mutableIntStateOf(0) }
    var selectedEmp by remember { mutableStateOf<EmployeeCalculationResult?>(null) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    val included = remember(summary) { summary.employeeResults.filter { it.readiness == EmployeeReadiness.READY } }
    val maxDept = remember(summary) { summary.departmentTotals.maxOfOrNull { it.netPayable.toFloat() }?.coerceAtLeast(1f) ?: 1f }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.calculation_preview),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TactileButton("Edit inputs", style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = onOpenInputs)
                TactileButton("Send to approval", modifier = Modifier.weight(1f), onClick = {
                    viewModel.submitForApproval { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                banner = res.message to TagTone.READY
                                onSentToApproval()
                            }
                            is ActionResult.Failure -> banner = res.message to TagTone.BLOCKED
                        }
                    }
                })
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
            FilterTabRow(
                titles = listOf("Summary", "${summary.includedCount} employees"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it }
            )

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (activeTab == 0) {
                ClipboardChartCard {
                    Text("Net payable, ${summary.period.label}", style = PayStripTypography.BodyBold, color = colors.ink)
                    Text(MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), style = PayStripTypography.AmountHero, color = colors.ink)
                    Text(
                        "${summary.totalStaffCount} on record, ${summary.includedCount} included, ${summary.pendingCount} pending, ${summary.blockedCount} blocked.",
                        style = PayStripTypography.Body,
                        color = colors.muted
                    )
                }

                SectionBox {
                    KeyValueRow("Recurring pay", MoneyFormatter.formatInr(summary.recurringPayTotal, includePaise), showTopDivider = false)
                    KeyValueRow("Overtime this period", MoneyFormatter.formatInr(summary.overtimeTotal, includePaise))
                    KeyValueRow("Gross earnings", MoneyFormatter.formatInr(summary.grossEarningsTotal, includePaise))
                    KeyValueRow("Provident fund (sample)", MoneyFormatter.formatInr(summary.pfTotal, includePaise))
                    KeyValueRow("Professional tax (sample)", MoneyFormatter.formatInr(summary.ptTotal, includePaise))
                    KeyValueRow("Unpaid leave", MoneyFormatter.formatInr(summary.unpaidLeaveTotal, includePaise))
                    KeyValueRow("Total deductions", MoneyFormatter.formatInr(summary.totalDeductions, includePaise))
                    KeyValueRow("Net payable", MoneyFormatter.formatInr(summary.netPayableTotal, includePaise))
                }

                val excluded = summary.pendingCount + summary.blockedCount
                if (excluded > 0) {
                    StatusNoteBanner("$excluded employees are not in these totals.", TagTone.PENDING)
                    TactileButton("Resolve exceptions", style = TactileButtonStyle.SECONDARY, onClick = onOpenExceptions)
                }

                CrossSectionHeader("Net by department")
                SectionBox {
                    summary.departmentTotals.forEachIndexed { idx, dept ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(dept.department.displayName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(MoneyFormatter.formatInr(dept.netPayable, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                            }
                            val frac = (dept.netPayable.toFloat() / maxDept).coerceIn(0.04f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(10.dp)
                                    .background(Color(dept.department.accentHex), RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            } else {
                SectionBox {
                    included.forEachIndexed { idx, res ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { selectedEmp = res }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(res.employee.avatar, size = 44.dp, photoPath = res.employee.photoPath)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.employee.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text("${res.employee.employeeId}, ${res.employee.department.displayName}", style = PayStripTypography.Caption, color = colors.muted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(MoneyFormatter.formatInr(res.netPayable, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                                HospitalTag("Ready", TagTone.READY)
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedEmp != null) {
        val sel = selectedEmp!!
        ModalBottomSheet(onDismissRequest = { selectedEmp = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(sel.employee.fullName, style = PayStripTypography.PageTitle, color = colors.ink)
                Text("${sel.employee.designation}, ${sel.employee.employeeId}", style = PayStripTypography.Body, color = colors.muted)
                SectionBox {
                    KeyValueRow("Recurring gross", MoneyFormatter.formatInr(sel.recurringGross, includePaise), showTopDivider = false)
                    KeyValueRow("Overtime", MoneyFormatter.formatInr(sel.overtimeEarnings, includePaise))
                    KeyValueRow("Gross this period", MoneyFormatter.formatInr(sel.grossEarnings, includePaise))
                    KeyValueRow("Deductions", MoneyFormatter.formatInr(sel.totalDeductions, includePaise))
                    KeyValueRow("Net", MoneyFormatter.formatInr(sel.netPayable, includePaise))
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedEmp = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 22: Exceptions
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExceptionsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEmployeeRecord: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val flagged = remember(snapshot.activeSummary) {
        snapshot.activeSummary.employeeResults.filter { it.readiness != EmployeeReadiness.READY }
    }
    var selected by remember { mutableStateOf<EmployeeCalculationResult?>(null) }
    var proposedCorrection by remember { mutableStateOf("") }
    var sheetNote by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.exceptions),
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
            Text("${snapshot.activePeriod.label}. Opening an item changes nothing.", style = PayStripTypography.Body, color = colors.ink)
            if (flagged.isEmpty()) {
                StatusNoteBanner("All employees are ready for ${snapshot.activePeriod.label}.", TagTone.READY)
            } else {
                SectionBox {
                    flagged.forEachIndexed { idx, res ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    selected = res
                                    proposedCorrection = ""
                                    sheetNote = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(res.employee.avatar, size = 44.dp, photoPath = res.employee.photoPath)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.employee.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(res.readinessReason, style = PayStripTypography.Caption, color = colors.muted)
                            }
                            HospitalTag(
                                res.readiness.displayName,
                                if (res.readiness == EmployeeReadiness.BLOCKED) TagTone.BLOCKED else TagTone.PENDING
                            )
                        }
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
                Text(sel.employee.fullName, style = PayStripTypography.PageTitle, color = colors.ink)
                Text("${sel.employee.employeeId}, ${snapshot.activePeriod.label}", style = PayStripTypography.Body, color = colors.muted)
                SectionBox {
                    KeyValueRow("Reason", sel.readinessReason, showTopDivider = false)
                    KeyValueRow("Source", sel.exceptionSource ?: "Payroll input")
                    KeyValueRow("Current value", "Missing or unapproved")
                    KeyValueRow("Who can resolve", sel.exceptionResolverRole ?: "Payroll operator")
                    KeyValueRow("Audit reference", "EX-2612", useMonospaceValue = true)
                }
                if (sel.readiness == EmployeeReadiness.BLOCKED) {
                    TactileButton("Open staff record to fix", onClick = {
                        val eid = sel.employee.employeeId
                        selected = null
                        onOpenEmployeeRecord(eid)
                    })
                } else {
                    PayStripTextField("Proposed correction", proposedCorrection, { proposedCorrection = it })
                    if (sheetNote != null) StatusNoteBanner(sheetNote!!.first, sheetNote!!.second)
                    TactileButton("Submit & resolve", onClick = {
                        viewModel.resolvePendingException(sel.employee.employeeId, proposedCorrection) { res ->
                            when (res) {
                                is ActionResult.Success -> selected = null
                                is ActionResult.Failure -> sheetNote = res.message to TagTone.BLOCKED
                            }
                        }
                    })
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selected = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
