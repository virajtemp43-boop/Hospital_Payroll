package com.hospitalpayroll.paystrip.ui.screens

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import java.time.LocalDate

/**
 * Screen 12: Employees directory
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeesDirectoryScreen(
    snapshot: PayrollAppSnapshot,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAddEmployee: () -> Unit,
    onOpenEmployeeRecord: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var search by remember { mutableStateOf("") }
    var statusTab by remember { mutableIntStateOf(0) }
    var deptIdx by remember { mutableIntStateOf(0) }
    var sortByName by remember { mutableStateOf(false) }
    var selectedEmp by remember { mutableStateOf<EmployeeCalculationResult?>(null) }

    val deptOptions = listOf("All departments", "Nursing", "Laboratory", "Pharmacy", "Administration")
    val selectedDept = if (deptIdx == 0) null else deptOptions[deptIdx]

    val filtered = remember(snapshot.activeSummary, search, statusTab, selectedDept, sortByName) {
        snapshot.activeSummary.employeeResults
            .filter { res ->
                val matchesStatus = when (statusTab) {
                    1 -> res.readiness == EmployeeReadiness.READY
                    2 -> res.readiness == EmployeeReadiness.PENDING
                    3 -> res.readiness == EmployeeReadiness.BLOCKED
                    else -> true
                }
                val matchesDept = selectedDept == null || res.employee.department.displayName == selectedDept
                val q = search.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    res.employee.fullName.lowercase().contains(q) ||
                    res.employee.employeeId.lowercase().contains(q) ||
                    res.employee.barcodeCode.lowercase().contains(q)
                matchesStatus && matchesDept && matchesQuery
            }
            .let { list ->
                if (sortByName) list.sortedBy { it.employee.fullName } else list.sortedBy { it.employee.employeeId }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.nav_employees),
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PayStripTextField(
                label = "Search name or ID",
                value = search,
                onValueChange = { search = it },
                placeholder = "Search name, HSP-1014, or code",
                leadingIcon = Icons.Rounded.Search
            )

            FilterTabRow(
                titles = listOf("All ${snapshot.activeSummary.totalStaffCount}", "Ready", "Pending", "Blocked"),
                selectedIndex = statusTab,
                onSelect = { statusTab = it }
            )

            PayStripDropdownField(
                label = "Department",
                selectedText = deptOptions[deptIdx],
                options = deptOptions,
                onSelect = { deptIdx = it }
            )

            TactileButton(
                text = if (sortByName) "Sorted by name" else "Sorted by employee ID",
                style = TactileButtonStyle.SECONDARY,
                leadingIcon = Icons.Rounded.SwapVert,
                onClick = { sortByName = !sortByName }
            )

            if (filtered.isEmpty()) {
                StatusNoteBanner("No employees match. Clear the search or filters.", TagTone.PENDING)
            } else {
                SectionBox {
                    filtered.forEachIndexed { idx, res ->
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
                                Text(
                                    text = if (res.readiness == EmployeeReadiness.READY) MoneyFormatter.formatInr(res.netPayable, includePaise) else "Not included",
                                    style = PayStripTypography.BodyBold,
                                    color = colors.ink
                                )
                                val tone = when (res.readiness) {
                                    EmployeeReadiness.READY -> TagTone.READY
                                    EmployeeReadiness.PENDING -> TagTone.PENDING
                                    EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                                }
                                HospitalTag(res.readiness.displayName, tone)
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            TactileButton("Add employee", leadingIcon = Icons.Rounded.PersonAdd, onClick = onOpenAddEmployee)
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
                Text("${sel.employee.designation}, ${sel.employee.employeeId} • ${sel.employee.barcodeCode}", style = PayStripTypography.Body, color = colors.muted)
                SectionBox {
                    KeyValueRow("Recurring gross", MoneyFormatter.formatInr(sel.recurringGross, includePaise), showTopDivider = false)
                    KeyValueRow("Overtime", MoneyFormatter.formatInr(sel.overtimeEarnings, includePaise))
                    KeyValueRow("Gross this period", MoneyFormatter.formatInr(sel.grossEarnings, includePaise))
                    KeyValueRow("Deductions", MoneyFormatter.formatInr(sel.totalDeductions, includePaise))
                    KeyValueRow("Net", MoneyFormatter.formatInr(sel.netPayable, includePaise))
                }
                Text(sel.readinessReason, style = PayStripTypography.Body, color = colors.muted)
                TactileButton("Open payroll record", onClick = {
                    val eid = sel.employee.employeeId
                    selectedEmp = null
                    onOpenEmployeeRecord(eid)
                })
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedEmp = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 13: Employee record with Real Barcode/QR Pass & Editable Record
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeRecordScreen(
    employeeId: String,
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSalaryStructure: (String) -> Unit,
    onOpenPayslip: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val emp = snapshot.employees.firstOrNull { it.employeeId == employeeId } ?: snapshot.employees.first()
    val calc = snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == emp.employeeId }
    val empPayslips = remember(snapshot.allPayslips, emp.employeeId) {
        snapshot.allPayslips.filter { it.employeeId == emp.employeeId }
    }
    val empRevisions = remember(snapshot.revisions, emp.employeeId) {
        snapshot.revisions.filter { it.employeeId == emp.employeeId }
    }
    val empAudits = remember(snapshot.auditEvents, emp.employeeId, emp.fullName) {
        snapshot.auditEvents.filter { it.referenceId == emp.employeeId || it.detailNote.contains(emp.fullName) || it.actionTitle.contains(emp.fullName) }
    }

    var recordTab by remember { mutableIntStateOf(0) } // 0 = Details, 1 = Pay, 2 = History, 3 = Audit
    var revealSensitive by remember { mutableStateOf(false) }
    var showRevealSheet by remember { mutableStateOf(false) }
    var revealPassword by remember { mutableStateOf("") }
    var showArchiveSheet by remember { mutableStateOf(false) }
    var archiveReasonIdx by remember { mutableIntStateOf(0) }
    val archiveReasons = listOf("Resigned", "Retired", "Contract ended", "Other")
    var archivePassword by remember { mutableStateOf("") }

    var showBankSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showQrSheet by remember { mutableStateOf(false) }
    var last4 by remember { mutableStateOf("") }
    var bankError by remember { mutableStateOf<String?>(null) }

    var editName by remember(emp.employeeId) { mutableStateOf(emp.fullName) }
    var editEmail by remember(emp.employeeId) { mutableStateOf(emp.email) }
    var editPhone by remember(emp.employeeId) { mutableStateOf(emp.phone) }
    var editDesig by remember(emp.employeeId) { mutableStateOf(emp.designation) }
    var editDeptIdx by remember(emp.employeeId) { mutableIntStateOf(Department.entries.indexOf(emp.department).coerceAtLeast(0)) }
    var editCatIdx by remember(emp.employeeId) { mutableIntStateOf(EmploymentCategory.entries.indexOf(emp.category).coerceAtLeast(0)) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    LaunchedEffect(revealSensitive) {
        if (revealSensitive) {
            kotlinx.coroutines.delay(30_000)
            revealSensitive = false
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.staff_record),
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HospitalIdBadge(
                hospitalName = stringResource(R.string.hospital_name),
                fullName = emp.fullName,
                subtitle = "${emp.designation}, ${emp.department.displayName}\n${emp.employeeId}, ${emp.category.displayName.lowercase()}",
                staffCode = emp.barcodeCode,
                barcodePayload = emp.barcodeCode,
                avatar = emp.avatar,
                photoPath = emp.photoPath,
                onShowQrClick = { showQrSheet = true }
            )

            if (emp.archived) {
                StatusNoteBanner("Archived (${emp.archiveReason ?: "Inactive"}): excluded from future payroll runs. Past payslips and audit trail remain intact.", TagTone.PENDING)
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (!emp.archived && calc?.readiness == EmployeeReadiness.BLOCKED) {
                StatusNoteBanner("Blocked for ${snapshot.activePeriod.label}: ${calc.readinessReason.lowercase()}.", TagTone.BLOCKED)
                if (emp.hasMissingEffectiveDateRevision) {
                    TactileButton("Fix the effective date", onClick = { onOpenSalaryStructure(emp.employeeId) })
                } else if (!emp.hasBankAccount) {
                    TactileButton("Add bank account (last 4 digits)", onClick = { showBankSheet = true })
                }
            }

            FilterTabRow(listOf("Details", "Pay", "History", "Audit"), recordTab) { recordTab = it }

            when (recordTab) {
                0 -> {
                    val maskedPhone = if (revealSensitive) emp.phone else "•••• •• ${emp.phone.takeLast(4)}"
                    val maskedEmail = if (revealSensitive) emp.email else "${emp.email.take(1)}•••@${emp.email.substringAfter("@", "citycare.hospital")}"
                    SectionBox {
                        KeyValueRow("Employee ID (locked)", emp.employeeId, showTopDivider = false, useMonospaceValue = true)
                        KeyValueRow("Staff barcode", emp.barcodeCode, useMonospaceValue = true)
                        KeyValueRow("Department", emp.department.displayName)
                        KeyValueRow("Designation", emp.designation)
                        KeyValueRow("Category", emp.category.displayName)
                        KeyValueRow("Joined / Effective", emp.effectiveFrom.toString())
                        KeyValueRow("Phone", maskedPhone)
                        KeyValueRow("Email", maskedEmail)
                        KeyValueRow("PAN", if (revealSensitive) "${emp.maskedPan} (verified)" else emp.maskedPan)
                        KeyValueRow("Bank account", emp.maskedBankAccount)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TactileButton(
                            text = if (revealSensitive) "Hide details" else "Show hidden details",
                            style = TactileButtonStyle.SECONDARY,
                            leadingIcon = Icons.Rounded.Visibility,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (revealSensitive) revealSensitive = false
                                else {
                                    revealPassword = ""
                                    showRevealSheet = true
                                }
                            }
                        )
                        TactileButton(
                            text = "Edit record",
                            style = TactileButtonStyle.SECONDARY,
                            leadingIcon = Icons.Rounded.Edit,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                editName = emp.fullName
                                editEmail = emp.email
                                editPhone = emp.phone
                                editDesig = emp.designation
                                editDeptIdx = Department.entries.indexOf(emp.department).coerceAtLeast(0)
                                editCatIdx = EmploymentCategory.entries.indexOf(emp.category).coerceAtLeast(0)
                                showEditSheet = true
                            }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TactileButton("Update bank", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.AccountBalance, modifier = Modifier.weight(1f), onClick = {
                            last4 = ""
                            bankError = null
                            showBankSheet = true
                        })
                        TactileButton(
                            text = if (emp.archived) "Reactivate" else "Archive",
                            style = TactileButtonStyle.DANGER,
                            leadingIcon = Icons.Rounded.Archive,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                archivePassword = ""
                                showArchiveSheet = true
                            }
                        )
                    }
                }

                1 -> {
                    SectionBox {
                        KeyValueRow("Recurring gross", MoneyFormatter.formatInr(emp.recurringGross, includePaise), showTopDivider = false)
                        KeyValueRow("Basic salary", MoneyFormatter.formatInr(emp.basicSalary, includePaise))
                        KeyValueRow("Fixed allowances", MoneyFormatter.formatInr(emp.allowances, includePaise))
                        KeyValueRow("In effect from", emp.effectiveFrom.toString())
                        if (calc != null) {
                            KeyValueRow("${snapshot.activePeriod.label} overtime", MoneyFormatter.formatInr(calc.overtimeEarnings, includePaise))
                            KeyValueRow("Unpaid leave", "${calc.input?.unpaidLeaveDays ?: 0} day(s)")
                        }
                    }
                    TactileButton("Salary structure & revisions", style = TactileButtonStyle.SECONDARY, onClick = {
                        onOpenSalaryStructure(emp.employeeId)
                    })
                }

                2 -> {
                    SectionBox {
                        KeyValueRow("Payslips issued", empPayslips.size.toString(), showTopDivider = false)
                        KeyValueRow("Salary revisions", empRevisions.size.toString())
                        KeyValueRow("Pay questions", snapshot.payQuestions.count { it.employeeId == emp.employeeId }.toString())
                    }
                    if (empPayslips.isEmpty()) {
                        StatusNoteBanner("No finalized payslips issued yet.", TagTone.PENDING)
                    } else {
                        CrossSectionHeader("Payslips")
                        SectionBox {
                            empPayslips.forEachIndexed { idx, slip ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) { onOpenPayslip(slip.id) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(slip.periodLabel, style = PayStripTypography.BodyBold, color = colors.ink)
                                        Text("Finalized • ${slip.paymentStatus.displayName}", style = PayStripTypography.Caption, color = colors.muted)
                                    }
                                    Text(MoneyFormatter.formatInr(slip.netPayable, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (empAudits.isEmpty()) {
                        StatusNoteBanner("No audit events linked to ${emp.employeeId} yet.", TagTone.PENDING)
                    } else {
                        SectionBox {
                            empAudits.forEachIndexed { idx, ev ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(ev.actionTitle, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text("${ev.actorName} • ${ev.timestampLabel} • ${ev.id}", style = PayStripTypography.Caption, color = colors.muted)
                                    Text(ev.detailNote, style = PayStripTypography.Caption, color = colors.muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRevealSheet) {
        ModalBottomSheet(onDismissRequest = { showRevealSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Show hidden details", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("Enter your password. Viewing hidden financial details is recorded in the audit log for 30 seconds.", style = PayStripTypography.Body, color = colors.muted)
                PayStripTextField("Your password", revealPassword, { revealPassword = it }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                TactileButton("Show for 30 seconds", onClick = {
                    viewModel.logSensitiveReveal(emp.employeeId, revealPassword) { res ->
                        showRevealSheet = false
                        when (res) {
                            is ActionResult.Success -> {
                                revealSensitive = true
                                banner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> banner = res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showRevealSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showArchiveSheet) {
        ModalBottomSheet(onDismissRequest = { showArchiveSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (emp.archived) "Reactivate ${emp.fullName}" else "Archive ${emp.fullName}", style = PayStripTypography.PageTitle, color = colors.ink)
                if (!emp.archived) {
                    Text("Archiving removes staff from future draft runs while preserving past payslips, revisions, and audit records.", style = PayStripTypography.Body, color = colors.muted)
                    PayStripDropdownField("Reason", archiveReasons[archiveReasonIdx], archiveReasons) { archiveReasonIdx = it }
                }
                PayStripTextField("Your password", archivePassword, { archivePassword = it }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                TactileButton(
                    text = if (emp.archived) "Reactivate employee" else "Archive employee",
                    style = if (emp.archived) TactileButtonStyle.PRIMARY else TactileButtonStyle.DANGER,
                    onClick = {
                        viewModel.archiveOrReactivateEmployee(emp.employeeId, !emp.archived, archiveReasons[archiveReasonIdx], archivePassword) { res ->
                            showArchiveSheet = false
                            banner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    }
                )
                StatusNoteBanner(
                    "Permanent deletion blocked: ${empPayslips.size} payslip(s), ${empRevisions.size} salary revision(s), and ${empAudits.size} audit event(s) must be retained.",
                    TagTone.BLOCKED
                )
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showArchiveSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showQrSheet) {
        val qrPayload = "CITYCARE|${emp.employeeId}|${emp.department.name}|${emp.barcodeCode}"
        ModalBottomSheet(onDismissRequest = { showQrSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${emp.fullName} — Staff Pass", style = PayStripTypography.PageTitle, color = colors.ink)
                StaffQrCanvas(payload = qrPayload, size = 200.dp)
                Text(emp.barcodeCode, style = PayStripTypography.Code, color = colors.ink)
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { showQrSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showEditSheet) {
        ModalBottomSheet(onDismissRequest = { showEditSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Edit payroll record", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Full name *", editName, { editName = it })
                PayStripTextField("Email", editEmail, { editEmail = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                PayStripTextField("Phone", editPhone, { editPhone = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                PayStripDropdownField("Department", Department.entries[editDeptIdx].displayName, Department.entries.map { it.displayName }) { editDeptIdx = it }
                PayStripTextField("Designation", editDesig, { editDesig = it })
                PayStripDropdownField("Category", EmploymentCategory.entries[editCatIdx].displayName, EmploymentCategory.entries.map { it.displayName }) { editCatIdx = it }
                TactileButton("Save changes", onClick = {
                    viewModel.updateEmployeeProfile(
                        employeeId = emp.employeeId,
                        fullName = editName,
                        email = editEmail,
                        phone = editPhone,
                        department = Department.entries[editDeptIdx],
                        designation = editDesig,
                        category = EmploymentCategory.entries[editCatIdx]
                    ) { res ->
                        showEditSheet = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showEditSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showBankSheet) {
        ModalBottomSheet(onDismissRequest = { showBankSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Update bank account", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Last 4 digits", last4, { last4 = it.take(4); bankError = null }, placeholder = "7310", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (bankError != null) StatusNoteBanner(bankError!!, TagTone.BLOCKED)
                TactileButton("Save bank details", onClick = {
                    viewModel.fixBankAccount(emp.employeeId, last4) { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                showBankSheet = false
                                banner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> bankError = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showBankSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 14: Salary structure
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalaryStructureScreen(
    employeeId: String,
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val calc = snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == employeeId }
        ?: snapshot.activeSummary.employeeResults.first()
    val emp = calc.employee
    val revisions = snapshot.revisions.filter { it.employeeId == emp.employeeId }

    var activeTab by remember { mutableIntStateOf(0) }
    var sheetStep by remember { mutableIntStateOf(0) }
    var compIdx by remember { mutableIntStateOf(0) }
    var typeIdx by remember { mutableIntStateOf(0) }
    var basisIdx by remember { mutableIntStateOf(0) }
    var newAmt by remember { mutableStateOf("") }
    var effDateStr by remember { mutableStateOf("2026-12-01") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val compNames = listOf("Allowances", "Basic")
    val compTypes = listOf(ComponentType.FIXED_EARNING, ComponentType.VARIABLE_EARNING, ComponentType.STATUTORY_DEDUCTION)
    val bases = listOf(CalculationBasis.FLAT_MONTHLY, CalculationBasis.PER_DAY_RATE, CalculationBasis.PERCENT_OF_BASIC)

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.salary_structure),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton("Revise a component", leadingIcon = Icons.Rounded.Edit, onClick = { sheetStep = 1; banner = null })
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
            FilterTabRow(listOf("Current", "Revisions"), activeTab) { activeTab = it }

            if (activeTab == 0) {
                Text("${emp.fullName}. In effect from ${emp.effectiveFrom}.", style = PayStripTypography.Body, color = colors.ink)
                CrossSectionHeader("Recurring each month")
                SectionBox {
                    KeyValueRow("Basic (fixed)", MoneyFormatter.formatInr(emp.basicSalary, includePaise), showTopDivider = false)
                    KeyValueRow("Allowances (fixed)", MoneyFormatter.formatInr(emp.allowances, includePaise))
                    KeyValueRow("Recurring gross", MoneyFormatter.formatInr(emp.recurringGross, includePaise))
                }
                CrossSectionHeader("${snapshot.activePeriod.label} only")
                SectionBox {
                    KeyValueRow("Overtime (variable, approved hours)", MoneyFormatter.formatInr(calc.overtimeEarnings, includePaise), showTopDivider = false)
                }
                CrossSectionHeader("Deductions (sample rules)")
                SectionBox {
                    KeyValueRow("Provident fund", MoneyFormatter.formatInr(calc.pfDeduction, includePaise), showTopDivider = false)
                    KeyValueRow("Professional tax", MoneyFormatter.formatInr(calc.ptDeduction, includePaise))
                }
            } else {
                SectionBox {
                    if (emp.hasMissingEffectiveDateRevision) {
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Proposed revision", style = PayStripTypography.BodyBold, color = colors.ink)
                                Text("No effective date, not applied", style = PayStripTypography.Caption, color = colors.red)
                            }
                            Text(MoneyFormatter.formatInr(emp.proposedRevisionAmount ?: emp.recurringGross, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                        }
                    }
                    revisions.forEachIndexed { idx, rev ->
                        if (idx > 0 || emp.hasMissingEffectiveDateRevision) HorizontalDivider(color = colors.line)
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rev.effectiveFrom?.toString() ?: "No effective date", style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(rev.reason, style = PayStripTypography.Caption, color = colors.muted)
                            }
                            Text(MoneyFormatter.formatInr(rev.newAmount, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                        }
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    if (sheetStep > 0) {
        val parsedDate = runCatching { LocalDate.parse(effDateStr.trim()) }.getOrNull()
        val parsedAmt = MoneyFormatter.ofString(newAmt)
        ModalBottomSheet(onDismissRequest = { sheetStep = 0 }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (sheetStep == 1) {
                    Text("Revise component", style = PayStripTypography.PageTitle, color = colors.ink)
                    PayStripDropdownField("Component", compNames[compIdx], compNames) { compIdx = it }
                    PayStripDropdownField("Type", compTypes[typeIdx].displayName, compTypes.map { it.displayName }) { typeIdx = it }
                    PayStripDropdownField("Calculation", bases[basisIdx].displayName, bases.map { it.displayName }) { basisIdx = it }
                    PayStripTextField("New amount, ₹", newAmt, { newAmt = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    PayStripTextField("Effective from (YYYY-MM-DD, required)", effDateStr, { effDateStr = it }, placeholder = "2026-12-01")
                    Text("Past finalized payslips do not change.", style = PayStripTypography.Caption, color = colors.muted)
                    TactileButton(
                        text = "Review change",
                        enabled = (parsedAmt?.toDouble() ?: 0.0) > 0.0 && parsedDate != null,
                        onClick = { sheetStep = 2 }
                    )
                    TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { sheetStep = 0 })
                } else {
                    Text("Confirm change", style = PayStripTypography.PageTitle, color = colors.ink)
                    SectionBox {
                        KeyValueRow("Component", compNames[compIdx], showTopDivider = false)
                        KeyValueRow("New amount", "₹$newAmt")
                        KeyValueRow("Effective from", effDateStr)
                    }
                    TactileButton("Save for approval", onClick = {
                        viewModel.reviseSalary(
                            employeeId = emp.employeeId,
                            componentName = compNames[compIdx],
                            componentType = compTypes[typeIdx],
                            basis = bases[basisIdx],
                            amount = newAmt,
                            effectiveFrom = parsedDate
                        ) { res ->
                            sheetStep = 0
                            banner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                    TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { sheetStep = 0 })
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 18: Add employee (Complete fields + Unique Staff Code + Bank + PAN + Allowances)
 */
@Composable
fun AddEmployeeScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var fullName by remember { mutableStateOf("") }
    var empId by remember { mutableStateOf("HSP-${1049 + (snapshot.employees.size - 48).coerceAtLeast(0)}") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var deptIdx by remember { mutableIntStateOf(0) }
    var designation by remember { mutableStateOf("") }
    var catIdx by remember { mutableIntStateOf(0) }
    var bankLast4 by remember { mutableStateOf("") }
    var panRaw by remember { mutableStateOf("") }
    var basicPay by remember { mutableStateOf("") }
    var allowances by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val depts = Department.entries
    val cats = EmploymentCategory.entries
    val selectedDept = depts[deptIdx]
    val previewAvatar = remember(selectedDept, snapshot.employees) {
        snapshot.employees.firstOrNull { it.department == selectedDept }?.avatar ?: snapshot.employees.first().avatar
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.add_employee),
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
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = onBack)
                TactileButton("Save employee", leadingIcon = Icons.Rounded.Save, modifier = Modifier.weight(1f), onClick = {
                    viewModel.addEmployee(
                        fullName = fullName,
                        employeeId = empId,
                        email = email,
                        phone = phone,
                        department = selectedDept,
                        designation = designation,
                        category = cats[catIdx],
                        bankLast4 = bankLast4,
                        panRaw = panRaw,
                        basicSalary = basicPay,
                        allowances = allowances
                    ) { res ->
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                StaffAvatarCanvas(previewAvatar, size = 72.dp)
                Column {
                    Text("Code: CC-${empId.trim().uppercase()}", style = PayStripTypography.Code, color = colors.primary)
                    Text("Avatar & badge update with department. * Required", style = PayStripTypography.Caption, color = colors.muted)
                }
            }

            CrossSectionHeader("Identity")
            PayStripTextField("Full name *", fullName, { fullName = it; banner = null })
            PayStripTextField("Employee ID *", empId, { empId = it; banner = null }, placeholder = "HSP-1049")
            PayStripTextField("Email", email, { email = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            PayStripTextField("Phone", phone, { phone = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))

            CrossSectionHeader("Job")
            PayStripDropdownField("Department", selectedDept.displayName, depts.map { it.displayName }) { deptIdx = it }
            PayStripTextField("Designation", designation, { designation = it }, placeholder = "Staff nurse")
            PayStripDropdownField("Category", cats[catIdx].displayName, cats.map { it.displayName }) { catIdx = it }

            CrossSectionHeader("Bank & Pay")
            PayStripTextField("Bank account last 4 digits", bankLast4, { bankLast4 = it.take(4) }, placeholder = "7310", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            PayStripTextField("PAN (masked on record)", panRaw, { panRaw = it.take(10) }, placeholder = "ABCDE1234K")
            PayStripTextField("Basic salary per month, ₹ *", basicPay, { basicPay = it; banner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            PayStripTextField("Monthly allowances, ₹ (optional)", allowances, { allowances = it; banner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }
}

/**
 * Screen 16 + Page 2 Screen 00: My Pay / Payslips (Overview, Breakdown, History + Calendar + Pay Questions + Recognition)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPayslipsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayslipDetail: (String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenRecognition: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val emp = snapshot.employees.firstOrNull { it.employeeId == user.staffId }
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var mainTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = Breakdown, 2 = History
    var yearTab by remember { mutableIntStateOf(0) }
    var sheetSlip by remember { mutableStateOf<PayslipRecord?>(null) }
    var showAskQuestion by remember { mutableStateOf(false) }
    val topics = listOf("Overtime", "Provident fund", "Professional tax", "Unpaid leave", "Attendance", "Other")
    var topicIdx by remember { mutableIntStateOf(0) }
    var questionText by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val myPayslips = remember(snapshot.allPayslips, user.staffId) {
        snapshot.allPayslips.filter { it.employeeId == user.staffId }
    }
    val latestSlip = myPayslips.firstOrNull()
    val myNovDays = remember(snapshot.attendanceDays, user.staffId) {
        snapshot.attendanceDays.filter { it.employeeId == user.staffId && it.periodId == "2026-11" }
    }
    val presentDays = myNovDays.count { it.state == AttendanceDayState.PRESENT }
    val leaveDays = myNovDays.count { it.state == AttendanceDayState.PAID_LEAVE || it.state == AttendanceDayState.UNPAID_LEAVE }
    val offDays = myNovDays.count { it.state == AttendanceDayState.WEEKLY_OFF || it.state == AttendanceDayState.PUBLIC_HOLIDAY }
    val myQuestions = remember(snapshot.payQuestions, user.staffId) {
        snapshot.payQuestions.filter { it.employeeId == user.staffId }
    }
    val myRevisions = remember(snapshot.revisions, user.staffId) {
        snapshot.revisions.filter { it.employeeId == user.staffId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.my_payslips),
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StaffAvatarCanvas(user.avatar, size = 48.dp, photoPath = user.photoPath)
                Column {
                    Text("Hello, ${user.fullName.substringBefore(" ")}", style = PayStripTypography.PageTitle, color = colors.ink)
                    Text("${emp?.designation ?: user.role.label}, ${emp?.department?.displayName ?: "City Care"} • ${user.staffId}", style = PayStripTypography.Caption, color = colors.muted)
                }
            }

            FilterTabRow(listOf("Overview", "Breakdown", "History"), mainTab) { mainTab = it }

            when (mainTab) {
                0 -> {
                    if (latestSlip != null) {
                        ClipboardChartCard {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Latest released pay", style = PayStripTypography.Caption, color = colors.muted)
                                HospitalTag(latestSlip.paymentStatus.displayName, TagTone.READY)
                            }
                            Text(MoneyFormatter.formatInr(latestSlip.netPayable, includePaise), style = PayStripTypography.AmountHero, color = colors.ink)
                            Text("${latestSlip.periodLabel} • ${latestSlip.paidDateLabel?.let { "Paid $it" } ?: "Released"}", style = PayStripTypography.Caption, color = colors.muted)
                            TactileButton("View payslip (${latestSlip.periodLabel})", onClick = { onOpenPayslipDetail(latestSlip.id) })
                        }
                    }

                    StatusNoteBanner(
                        "${snapshot.activePeriod.label}: no estimate yet. Your draft inputs are not finalized until payroll approval and lock.",
                        TagTone.PENDING
                    )

                    CrossSectionHeader("Your attendance (November)")
                    SectionBox {
                        KeyValueRow("Present", "$presentDays days", showTopDivider = false)
                        KeyValueRow("Leave (paid + unpaid)", "$leaveDays days")
                        KeyValueRow("Weekly off & holidays", "$offDays days")
                    }
                    TactileButton("Open attendance calendar", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.CalendarMonth, onClick = onOpenCalendar)

                    CrossSectionHeader("Pay questions")
                    SectionBox {
                        if (myQuestions.isEmpty()) {
                            Text("No open payroll questions.", style = PayStripTypography.Body, color = colors.muted, modifier = Modifier.padding(vertical = 12.dp))
                        } else {
                            myQuestions.forEachIndexed { idx, q ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${q.issueTitle} (${q.periodLabel})", style = PayStripTypography.BodyBold, color = colors.ink)
                                        Text(q.reply ?: q.explanation, style = PayStripTypography.Caption, color = colors.muted)
                                    }
                                    HospitalTag(if (q.answered) "Answered" else "In review", if (q.answered) TagTone.READY else TagTone.PENDING)
                                }
                            }
                        }
                    }
                    TactileButton("Ask a pay question", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.HelpCenter, onClick = {
                        questionText = ""
                        showAskQuestion = true
                    })

                    TactileButton("Recognition & appreciation", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.WorkspacePremium, onClick = onOpenRecognition)
                }

                1 -> {
                    val slip = latestSlip
                    if (slip == null) {
                        StatusNoteBanner("No finalized payslip breakdown available yet.", TagTone.PENDING)
                    } else {
                        CrossSectionHeader("Recurring & period earnings (${slip.periodLabel})")
                        SectionBox {
                            KeyValueRow("Basic salary (recurring)", MoneyFormatter.formatInr(slip.basicSalary, includePaise), showTopDivider = false)
                            KeyValueRow("Fixed allowances", MoneyFormatter.formatInr(slip.allowances, includePaise))
                            KeyValueRow("Overtime (this period only)", MoneyFormatter.formatInr(slip.overtimeEarnings, includePaise))
                            KeyValueRow("Gross earnings", MoneyFormatter.formatInr(slip.grossEarnings, includePaise))
                        }
                        CrossSectionHeader("Deductions & Net")
                        SectionBox {
                            KeyValueRow("Provident fund", MoneyFormatter.formatInr(slip.pfDeduction, includePaise), showTopDivider = false)
                            KeyValueRow("Professional tax", MoneyFormatter.formatInr(slip.ptDeduction, includePaise))
                            KeyValueRow("Unpaid leave (${slip.unpaidLeaveDays}d)", MoneyFormatter.formatInr(slip.unpaidLeaveDeduction, includePaise))
                            KeyValueRow("Net pay", MoneyFormatter.formatInr(slip.netPayable, includePaise), valueColor = colors.primary)
                        }
                        val ytdGross = myPayslips.fold(java.math.BigDecimal.ZERO) { a, s -> a.add(s.grossEarnings) }
                        val ytdDed = myPayslips.fold(java.math.BigDecimal.ZERO) { a, s -> a.add(s.totalDeductions) }
                        val ytdNet = myPayslips.fold(java.math.BigDecimal.ZERO) { a, s -> a.add(s.netPayable) }
                        CrossSectionHeader("Year to date (finalized runs only)")
                        SectionBox {
                            KeyValueRow("Gross YTD", MoneyFormatter.formatInr(ytdGross, includePaise), showTopDivider = false)
                            KeyValueRow("Deductions YTD", MoneyFormatter.formatInr(ytdDed, includePaise))
                            KeyValueRow("Net pay YTD", MoneyFormatter.formatInr(ytdNet, includePaise), valueColor = colors.primary)
                        }
                        Text("Bank account ${slip.maskedBankAccount}. Full bank and PAN details stay masked.", style = PayStripTypography.Caption, color = colors.muted)

                        if (myRevisions.isNotEmpty()) {
                            CrossSectionHeader("Salary history")
                            SectionBox {
                                myRevisions.forEachIndexed { idx, rev ->
                                    if (idx > 0) HorizontalDivider(color = colors.line)
                                    KeyValueRow(
                                        label = "${rev.componentName} (${rev.effectiveFrom ?: "Pending date"})",
                                        value = MoneyFormatter.formatInr(rev.newAmount, includePaise),
                                        showTopDivider = false
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    FilterTabRow(listOf("2026", "2025"), yearTab) { yearTab = it }
                    if (yearTab == 0) {
                        if (myPayslips.isEmpty()) {
                            StatusNoteBanner("No payslips issued yet for ${user.fullName}.", TagTone.PENDING)
                        } else {
                            SectionBox {
                                myPayslips.forEachIndexed { idx, slip ->
                                    if (idx > 0) HorizontalDivider(color = colors.line)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) {
                                                if (slip.periodId == "2026-11" || slip.periodId == "2026-12") {
                                                    onOpenPayslipDetail(slip.id)
                                                } else {
                                                    sheetSlip = slip
                                                }
                                            }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(slip.periodLabel, style = PayStripTypography.BodyBold, color = colors.ink)
                                            Text(
                                                slip.paidDateLabel?.let { "Paid $it" } ?: slip.paymentStatus.displayName,
                                                style = PayStripTypography.Caption,
                                                color = colors.muted
                                            )
                                        }
                                        Text(MoneyFormatter.formatInr(slip.netPayable, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                                    }
                                }
                            }
                        }
                    } else {
                        StatusNoteBanner("No finalized payslips for 2025 in this sample. Choose 2026.", TagTone.PENDING)
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    if (showAskQuestion) {
        ModalBottomSheet(onDismissRequest = { showAskQuestion = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Ask a pay question", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripDropdownField("About", topics[topicIdx], topics) { topicIdx = it }
                PayStripTextField("Your question *", questionText, { questionText = it }, singleLine = false, placeholder = "Explain what looks missing or incorrect")
                TactileButton("Send question", onClick = {
                    viewModel.submitMyPayQuestion(latestSlip?.periodLabel ?: snapshot.activePeriod.label, topics[topicIdx], questionText) { res ->
                        showAskQuestion = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showAskQuestion = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (sheetSlip != null) {
        val slip = sheetSlip!!
        ModalBottomSheet(onDismissRequest = { sheetSlip = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(slip.periodLabel, style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Net paid", MoneyFormatter.formatInr(slip.netPayable, includePaise), showTopDivider = false)
                    KeyValueRow("Status", slip.paymentStatus.displayName)
                }
                TactileButton("Open full payslip", onClick = {
                    val sid = slip.id
                    sheetSlip = null
                    onOpenPayslipDetail(sid)
                })
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { sheetSlip = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 04: Employee payslip with Hardware Biometric / Password Gate for PDF Export
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayslipDetailScreen(
    payslipId: String,
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val slip = snapshot.allPayslips.firstOrNull { it.id == payslipId }
        ?: snapshot.allPayslips.firstOrNull()
        ?: return

    var activeSheet by remember { mutableStateOf<String?>(null) }
    val issueOptions = listOf("Missing overtime", "Incorrect deduction", "Other payroll issue")
    var issueIdx by remember { mutableIntStateOf(0) }
    var queryExplain by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.payslip),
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
                TactileButton("Share", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.Share, modifier = Modifier.weight(1f), onClick = { activeSheet = "share" })
                TactileButton("Download PDF", leadingIcon = Icons.Rounded.PictureAsPdf, modifier = Modifier.weight(1f), onClick = { activeSheet = "download" })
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
            PerforatedPayslipCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    HospitalCrossBadge(size = 34.dp, bgColor = Color.White, crossColor = Color(0xFF0A6E69), borderColor = Color(0xFF0A6E69))
                    Column {
                        Text("City Care Hospital (sample)", style = PayStripTypography.BodyBold, color = colors.ink)
                        Text("Payslip for ${slip.periodLabel}", style = PayStripTypography.Caption, color = colors.muted)
                    }
                }

                Column {
                    Text("${slip.employeeName}, ${slip.employeeId}", style = PayStripTypography.BodyBold, color = colors.ink)
                    Text("${slip.designation}, ${slip.department.displayName}. Bank ${slip.maskedBankAccount}", style = PayStripTypography.Caption, color = colors.muted)
                }

                val netWeight = slip.netPayable.toFloat().coerceAtLeast(1f)
                val dedWeight = slip.totalDeductions.toFloat().coerceAtLeast(0.1f)
                Row(
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(Modifier.weight(netWeight).fillMaxHeight().background(colors.primary))
                    Box(Modifier.weight(dedWeight).fillMaxHeight().background(colors.amber))
                }

                Column {
                    Text("Net payable", style = PayStripTypography.Body, color = colors.ink)
                    Text(MoneyFormatter.formatInr(slip.netPayable, includePaise), style = PayStripTypography.AmountHero, color = colors.ink)
                    Text(
                        if (slip.paidDateLabel != null) "Paid ${slip.paidDateLabel}, ref ${slip.paymentReference}"
                        else "Audit ref ${slip.auditRef} • ${slip.paymentStatus.displayName}",
                        style = PayStripTypography.Caption,
                        color = colors.muted
                    )
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    RubberStampBadge(if (slip.paymentStatus == PayslipPaymentStatus.PAID) "PAID" else "LOCKED")
                }
            }

            CrossSectionHeader("Earnings")
            SectionBox {
                KeyValueRow("Basic salary", MoneyFormatter.formatInr(slip.basicSalary, includePaise), showTopDivider = false)
                KeyValueRow("Allowances", MoneyFormatter.formatInr(slip.allowances, includePaise))
                if (slip.overtimeEarnings > java.math.BigDecimal.ZERO) {
                    KeyValueRow("Overtime this month", MoneyFormatter.formatInr(slip.overtimeEarnings, includePaise))
                }
                if (slip.arrearsEarnings > java.math.BigDecimal.ZERO) {
                    KeyValueRow("Arrears / adjustments", MoneyFormatter.formatInr(slip.arrearsEarnings, includePaise))
                }
                KeyValueRow("Gross earnings", MoneyFormatter.formatInr(slip.grossEarnings, includePaise))
            }

            CrossSectionHeader("Deductions")
            SectionBox {
                KeyValueRow("Provident fund (sample)", MoneyFormatter.formatInr(slip.pfDeduction, includePaise), showTopDivider = false)
                KeyValueRow("Professional tax (sample)", MoneyFormatter.formatInr(slip.ptDeduction, includePaise))
                if (slip.unpaidLeaveDeduction > java.math.BigDecimal.ZERO) {
                    KeyValueRow("Unpaid leave, ${slip.unpaidLeaveDays} day", MoneyFormatter.formatInr(slip.unpaidLeaveDeduction, includePaise))
                }
                KeyValueRow("Total deductions", MoneyFormatter.formatInr(slip.totalDeductions, includePaise))
            }

            Text(
                "Traceability: Policy ${slip.policyVersion} • Audit ref ${slip.auditRef}",
                style = PayStripTypography.Code,
                color = colors.muted
            )

            TactileButton("Ask about this payslip", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.HelpOutline, onClick = { activeSheet = "query" })

            if (statusBanner != null) StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
        }
    }

    when (activeSheet) {
        "share" -> ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Share payslip", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("This has private salary details. Share only with someone you trust.", style = PayStripTypography.Body, color = colors.muted)
                TactileButton("Share PDF", leadingIcon = Icons.Rounded.Share, onClick = {
                    activeSheet = null
                    viewModel.exportPayslipPdf(context, slip, share = true) { msg ->
                        statusBanner = msg to TagTone.READY
                    }
                })
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                Spacer(Modifier.height(8.dp))
            }
        }
        "download" -> AppLockConfirmSheet(
            title = "Download payslip PDF",
            subtitle = "Confirm your identity before generating a private PDF copy for ${slip.periodLabel}.",
            confirmButtonText = "Confirm and export PDF",
            appLockEnabled = snapshot.preferences.appLockEnabled,
            onVerifyPassword = { pw, cb -> viewModel.verifyPasswordForAppLock(pw, cb) },
            onConfirm = {
                activeSheet = null
                viewModel.exportPayslipPdf(context, slip, share = false) { msg ->
                    statusBanner = msg to TagTone.READY
                }
            },
            onDismiss = { activeSheet = null }
        )
        "query" -> ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Payroll query", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripDropdownField("Issue", issueOptions[issueIdx], issueOptions) { issueIdx = it }
                PayStripTextField("Explain", queryExplain, { queryExplain = it })
                TactileButton("Send query", enabled = queryExplain.isNotBlank(), onClick = {
                    viewModel.submitPayQuestion(slip.periodLabel, issueOptions[issueIdx], queryExplain) { res ->
                        activeSheet = null
                        queryExplain = ""
                        statusBanner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.PENDING
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
