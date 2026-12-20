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
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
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
    var lifecycleTab by remember { mutableIntStateOf(0) } // 0 = Active, 1 = Archived
    var statusTab by remember { mutableIntStateOf(0) }
    var deptIdx by remember { mutableIntStateOf(0) }
    var sortByName by remember { mutableStateOf(false) }
    var selectedEmp by remember { mutableStateOf<EmployeePayrollProfile?>(null) }
    var selectedCalc by remember { mutableStateOf<EmployeeCalculationResult?>(null) }

    val deptOptions = remember(snapshot.departments) {
        listOf("All departments") + snapshot.departments.map { it.name }.ifEmpty {
            listOf("Nursing", "Laboratory", "Pharmacy", "Administration")
        }
    }
    val selectedDept = if (deptIdx == 0) null else deptOptions[deptIdx]
    val calcByEmpId = remember(snapshot.activeSummary) {
        snapshot.activeSummary.employeeResults.associateBy { it.employee.employeeId }
    }
    val activeEmployees = remember(snapshot.employees) { snapshot.employees.filter { !it.isArchived } }
    val archivedEmployees = remember(snapshot.employees) { snapshot.employees.filter { it.isArchived } }

    val filteredEmployees = remember(snapshot.employees, calcByEmpId, search, lifecycleTab, statusTab, selectedDept, sortByName) {
        val pool = if (lifecycleTab == 1) archivedEmployees else activeEmployees
        pool.filter { emp ->
            val calc = calcByEmpId[emp.employeeId]
            val matchesStatus = if (lifecycleTab == 1) true else when (statusTab) {
                1 -> calc?.readiness == EmployeeReadiness.READY
                2 -> calc?.readiness == EmployeeReadiness.PENDING
                3 -> calc?.readiness == EmployeeReadiness.BLOCKED
                else -> true
            }
            val matchesDept = selectedDept == null || emp.displayDepartmentName.equals(selectedDept, ignoreCase = true)
            val q = search.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                emp.fullName.lowercase().contains(q) ||
                emp.employeeId.lowercase().contains(q) ||
                emp.barcodeCode.lowercase().contains(q)
            matchesStatus && matchesDept && matchesQuery
        }.let { list ->
            if (sortByName) list.sortedBy { it.fullName } else list.sortedBy { it.employeeId }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.nav_employees),
            unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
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
            PayStripTextField(
                label = localizedText("Search name, staff ID or barcode", "નામ, સ્ટાફ ID અથવા બારકોડ શોધો"),
                value = search,
                onValueChange = { search = it },
                placeholder = "Search name, HSP-1014, or code",
                leadingIcon = Icons.Rounded.Search
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = lifecycleTab == 0,
                    onClick = { lifecycleTab = 0 },
                    label = { Text("${appStr(R.string.active)} (${activeEmployees.size})") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                )
                FilterChip(
                    selected = lifecycleTab == 1,
                    onClick = { lifecycleTab = 1 },
                    label = { Text("${appStr(R.string.archived)} (${archivedEmployees.size})") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                )
            }

            if (lifecycleTab == 0) {
                FilterTabRow(
                    titles = listOf(
                        "${appStr(R.string.all)} ${activeEmployees.size}",
                        appStr(R.string.status_ready),
                        appStr(R.string.status_pending),
                        appStr(R.string.status_blocked)
                    ),
                    selectedIndex = statusTab,
                    onSelect = { statusTab = it }
                )
            }

            PayStripDropdownField(
                label = localizedText("Department", "વિભાગ"),
                selectedText = deptOptions[deptIdx.coerceIn(0, deptOptions.lastIndex)],
                options = deptOptions,
                onSelect = { deptIdx = it }
            )

            TactileButton(
                text = if (sortByName) localizedText("Sorted by name", "નામ મુજબ ક્રમમાં") else localizedText("Sorted by employee ID", "કર્મચારી ID મુજબ ક્રમમાં"),
                style = TactileButtonStyle.SECONDARY,
                leadingIcon = Icons.Rounded.SwapVert,
                onClick = { sortByName = !sortByName }
            )

            if (filteredEmployees.isEmpty()) {
                StatusNoteBanner(
                    if (lifecycleTab == 1) "No archived employees match your filter."
                    else "No active employees match. Clear the search or filters.",
                    TagTone.PENDING
                )
            } else {
                SectionBox {
                    filteredEmployees.forEachIndexed { idx, emp ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        val calc = calcByEmpId[emp.employeeId]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    selectedEmp = emp
                                    selectedCalc = calc
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(emp.avatar, size = 44.dp, photoPath = emp.photoPath)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(emp.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text("${emp.employeeId} • ${emp.displayDepartmentName}", style = PayStripTypography.Caption, color = colors.muted)
                                if (emp.isArchived && emp.archiveReason != null) {
                                    Text("Archived ${emp.archivedAtDate ?: ""} • ${emp.archiveReason}", style = PayStripTypography.Caption, color = colors.amber)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val canSeeStaffPay = Permission.VIEW_EMPLOYEE_PAYROLL in snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
                                Text(
                                    text = when {
                                        emp.isArchived -> localizedText("Inactive", "નિષ્ક્રિય")
                                        !canSeeStaffPay -> localizedText("Protected", "સુરક્ષિત")
                                        calc?.readiness == EmployeeReadiness.READY -> MoneyFormatter.formatInr(calc.netPayable, includePaise).locDigits()
                                        else -> localizedText("Not included", "શામેલ નથી")
                                    },
                                    style = PayStripTypography.BodyBold,
                                    color = colors.ink
                                )
                                val (tagText, tone) = when {
                                    emp.isArchived -> appStr(R.string.archived) to TagTone.PENDING
                                    calc?.readiness == EmployeeReadiness.READY -> EmployeeReadiness.READY.localizedLabel() to TagTone.READY
                                    calc?.readiness == EmployeeReadiness.PENDING -> EmployeeReadiness.PENDING.localizedLabel() to TagTone.PENDING
                                    else -> EmployeeReadiness.BLOCKED.localizedLabel() to TagTone.BLOCKED
                                }
                                HospitalTag(tagText, tone)
                            }
                        }
                    }
                }
            }
        }

        val activePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
        if (Permission.EDIT_EMPLOYEE_PAYROLL in activePerms) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                TactileButton(
                    text = appStr(R.string.add_employee),
                    modifier = Modifier.demoTarget("demo_add_employee"),
                    leadingIcon = Icons.Rounded.PersonAdd,
                    onClick = onOpenAddEmployee
                )
            }
        }
    }

    if (selectedEmp != null) {
        val emp = selectedEmp!!
        val calc = selectedCalc
        ModalBottomSheet(onDismissRequest = { selectedEmp = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(emp.fullName, style = PayStripTypography.PageTitle, color = colors.ink)
                Text("${emp.designation}, ${emp.employeeId} • ${emp.barcodeCode}", style = PayStripTypography.Body, color = colors.muted)
                SectionBox {
                    val canSeeStaffPay = Permission.VIEW_EMPLOYEE_PAYROLL in snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
                    KeyValueRow(localizedText("Lifecycle", "સ્થિતિ ચક્ર"), if (emp.isArchived) "${appStr(R.string.archived)} (${emp.archivedAtDate ?: ""})" else appStr(R.string.active), showTopDivider = false)
                    if (canSeeStaffPay) {
                        KeyValueRow(localizedText("Recurring gross", "નિયમિત ગ્રોસ"), MoneyFormatter.formatInr(emp.recurringGross, includePaise))
                        if (calc != null && !emp.isArchived) {
                            KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(calc.grossEarnings, includePaise))
                            KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(calc.totalDeductions, includePaise))
                            KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(calc.netPayable, includePaise))
                        }
                    } else {
                        KeyValueRow(localizedText("Salary figures", "પગાર વિગતો"), localizedText("Restricted by permission matrix", "પરવાનગી મેટ્રિક્સ દ્વારા સુરક્ષિત"))
                    }
                }
                if (calc != null) Text(calc.readinessReason, style = PayStripTypography.Body, color = colors.muted)
                if (Permission.VIEW_EMPLOYEE_DETAILS in snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty() ||
                    Permission.VIEW_EMPLOYEE_PAYROLL in snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
                ) {
                    TactileButton(appStr(R.string.open_employee_file), onClick = {
                        val eid = emp.employeeId
                        selectedEmp = null
                        onOpenEmployeeRecord(eid)
                    })
                }
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { selectedEmp = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 13 (Phase 2 Upgraded): 4-Tab Employee File (Overview / Payroll / Attendance / Lifecycle),
 * 30s password-gated reveal, audit-logged edits with reason, Archive & Retention-blocked Deletion.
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
    val emp = snapshot.employees.firstOrNull { it.employeeId == employeeId }
        ?: snapshot.employees.firstOrNull()
        ?: return
    val calc = snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == emp.employeeId }
    val activePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
    val canViewPersonalDetails = Permission.VIEW_EMPLOYEE_DETAILS in activePerms
    val canViewPayroll = Permission.VIEW_EMPLOYEE_PAYROLL in activePerms
    val canEditHrProfile = Permission.EDIT_EMPLOYEE_PAYROLL in activePerms
    val canArchiveHr = Permission.ARCHIVE_DELETE_EMPLOYEE in activePerms
    val canEditSalary = Permission.EDIT_SALARY_STRUCTURES in activePerms
    val employeePayslips = remember(snapshot.allPayslips, emp.employeeId) {
        snapshot.allPayslips.filter { it.employeeId == emp.employeeId }.sortedByDescending { it.periodId }
    }
    val myAttendance = snapshot.attendanceDays.filter { it.employeeId == emp.employeeId && it.periodId == snapshot.activePeriod.periodId }

    var fileTab by remember(emp.employeeId, canViewPersonalDetails) { mutableIntStateOf(if (canViewPersonalDetails) 0 else 1) } // 0 Overview, 1 Payroll, 2 Attendance, 3 Lifecycle
    var showBankSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showQrSheet by remember { mutableStateOf(false) }
    var showRevealAuthSheet by remember { mutableStateOf(false) }
    var showArchiveSheet by remember { mutableStateOf(false) }
    var showDeleteSheet by remember { mutableStateOf(false) }
    var sensitiveRevealed by remember { mutableStateOf(false) }

    var last4 by remember { mutableStateOf("") }
    var bankError by remember { mutableStateOf<String?>(null) }

    val deptList = remember(snapshot.departments) {
        snapshot.departments.ifEmpty {
            Department.entries.map { DepartmentMaster("DEPT-${it.defaultCode}", it.defaultCode, it.displayName) }
        }
    }

    var editName by remember(emp.employeeId) { mutableStateOf(emp.fullName) }
    var editEmail by remember(emp.employeeId) { mutableStateOf(emp.email) }
    var editPhone by remember(emp.employeeId) { mutableStateOf(emp.phone) }
    var editDesig by remember(emp.employeeId) { mutableStateOf(emp.designation) }
    var editDeptIdx by remember(emp.employeeId) {
        mutableIntStateOf(deptList.indexOfFirst { it.name.equals(emp.displayDepartmentName, true) }.coerceAtLeast(0))
    }
    var editCatIdx by remember(emp.employeeId) { mutableIntStateOf(EmploymentCategory.entries.indexOf(emp.category).coerceAtLeast(0)) }
    var editReason by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    LaunchedEffect(sensitiveRevealed) {
        if (sensitiveRevealed) {
            kotlinx.coroutines.delay(30_000L)
            sensitiveRevealed = false
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.employee_file),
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HospitalIdBadge(
                hospitalName = appStr(R.string.hospital_name),
                fullName = emp.fullName,
                subtitle = "${emp.designation}, ${emp.department.localizedLabel()}\n${emp.employeeId}, ${emp.category.displayName.lowercase()}",
                staffCode = emp.barcodeCode,
                barcodePayload = emp.barcodeCode,
                avatar = emp.avatar,
                photoPath = emp.photoPath,
                onShowQrClick = { showQrSheet = true }
            )

            if (emp.isArchived) {
                StatusNoteBanner(
                    "Archived on ${emp.archivedAtDate ?: ""} (${emp.archiveReason ?: "Inactive"}). Excluded from future payroll runs.",
                    TagTone.PENDING
                )
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (canEditHrProfile && !emp.isArchived && calc?.readiness == EmployeeReadiness.BLOCKED) {
                if (emp.hasMissingEffectiveDateRevision) {
                    TactileButton("Fix the effective date", onClick = { onOpenSalaryStructure(emp.employeeId) })
                } else if (!emp.hasBankAccount) {
                    TactileButton("Add bank account (last 4 digits)", onClick = { showBankSheet = true })
                }
            }
            if (!emp.isArchived && calc?.readiness == EmployeeReadiness.BLOCKED) {
                StatusNoteBanner("Blocked for ${snapshot.activePeriod.label}: ${calc.readinessReason.lowercase()}.", TagTone.BLOCKED)
            }

            Box(modifier = Modifier.demoTarget("demo_emp_payroll")) {
                FilterTabRow(
                    listOf(
                        localizedText("Overview", "ઝાંખી"),
                        appStr(R.string.nav_payroll),
                        appStr(R.string.report_tab_attendance),
                        localizedText("Lifecycle", "સ્થિતિ ચક્ર")
                    ),
                    fileTab
                ) { fileTab = it }
            }

            when (fileTab) {
                0 -> {
                    if (!canViewPersonalDetails) {
                        StatusNoteBanner(
                            localizedText(
                                "Personal employee details (email, phone, joined date, bank & PAN) are restricted for your role. Admin can enable 'View employee personal details' in the Role Permission Matrix.",
                                "કર્મચારીની અંગત વિગતો (ઈમેઈલ, ફોન, બેંક, PAN) તમારી ભૂમિકા માટે બંધ છે. એડમિન પરવાનગી મેટ્રિક્સમાંથી ચાલુ કરી શકે છે."
                            ),
                            TagTone.PENDING
                        )
                        SectionBox {
                            KeyValueRow(appStr(R.string.staff_code), emp.barcodeCode, showTopDivider = false, useMonospaceValue = true)
                            KeyValueRow(localizedText("Department", "વિભાગ"), "${emp.department.localizedLabel()} (${emp.departmentCode})")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (canEditHrProfile) {
                                TactileButton(appStr(R.string.edit_file), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.Edit, modifier = Modifier.weight(1f), onClick = {
                                    editName = emp.fullName
                                    editEmail = emp.email
                                    editPhone = emp.phone
                                    editDesig = emp.designation
                                    editDeptIdx = deptList.indexOfFirst { it.name.equals(emp.displayDepartmentName, true) }.coerceAtLeast(0)
                                    editCatIdx = EmploymentCategory.entries.indexOf(emp.category).coerceAtLeast(0)
                                    editReason = ""
                                    showEditSheet = true
                                })
                            }
                            TactileButton(
                                text = if (sensitiveRevealed) localizedText("Hide IDs", "ID છુપાવો") else localizedText("Reveal IDs", "ID બતાવો"),
                                style = TactileButtonStyle.SECONDARY,
                                leadingIcon = if (sensitiveRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (sensitiveRevealed) sensitiveRevealed = false else showRevealAuthSheet = true
                                }
                            )
                        }

                        SectionBox {
                            KeyValueRow(appStr(R.string.staff_code), emp.barcodeCode, showTopDivider = false, useMonospaceValue = true)
                            KeyValueRow(localizedText("Department", "વિભાગ"), "${emp.department.localizedLabel()} (${emp.departmentCode})")
                            KeyValueRow(appStr(R.string.email), emp.email)
                            KeyValueRow(appStr(R.string.phone), emp.phone)
                            KeyValueRow(localizedText("Joined date", "જોડાયા તારીખ"), emp.joinedDate.toString())
                            KeyValueRow(
                                localizedText("Bank account", "બેંક ખાતું"),
                                if (sensitiveRevealed && emp.hasBankAccount) "HDFC ••01${emp.maskedBankAccount.takeLast(4)} (Verified)" else emp.maskedBankAccount,
                                useMonospaceValue = true
                            )
                            KeyValueRow(
                                "PAN",
                                if (sensitiveRevealed) "ABCDE${emp.maskedPan.takeLast(4)} (Verified)" else emp.maskedPan,
                                useMonospaceValue = true
                            )
                        }
                        if (sensitiveRevealed) {
                            StatusNoteBanner("Unmasked sensitive view active — auto-hides in 30 seconds.", TagTone.PENDING)
                        }
                    }
                }

                1 -> {
                    if (!canViewPayroll) {
                        StatusNoteBanner(
                            localizedText(
                                "Staff payroll viewing is restricted for your role by the Permission Matrix.",
                                "તમારી ભૂમિકા માટે સ્ટાફ પગાર વિગતો પરવાનગી મેટ્રિક્સ દ્વારા બંધ છે."
                            ),
                            TagTone.PENDING
                        )
                    } else {
                        SectionBox {
                            KeyValueRow(appStr(R.string.basic_salary), MoneyFormatter.formatInr(emp.basicSalary, includePaise), showTopDivider = false)
                            KeyValueRow(appStr(R.string.allowances), MoneyFormatter.formatInr(emp.allowances, includePaise))
                            KeyValueRow(localizedText("Recurring gross", "નિયમિત ગ્રોસ"), MoneyFormatter.formatInr(emp.recurringGross, includePaise), valueColor = colors.primary)
                            if (calc != null) {
                                KeyValueRow(localizedText("Draft overtime (${snapshot.activePeriod.label})", "ડ્રાફ્ટ ઓવરટાઇમ (${snapshot.activePeriod.label})"), MoneyFormatter.formatInr(calc.overtimeEarnings, includePaise))
                                KeyValueRow(localizedText("Draft net payable (${snapshot.activePeriod.label})", "ડ્રાફ્ટ ચોખ્ખો પગાર (${snapshot.activePeriod.label})"), MoneyFormatter.formatInr(calc.netPayable, includePaise), valueColor = colors.primary)
                            }
                        }
                        if (canEditHrProfile || canEditSalary) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canEditHrProfile) {
                                    TactileButton(localizedText("Update bank", "બેંક અપડેટ"), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.AccountBalance, modifier = Modifier.weight(1f), onClick = {
                                        last4 = ""; bankError = null; showBankSheet = true
                                    })
                                }
                                if (canEditSalary) {
                                    TactileButton(localizedText("Salary revisions", "પગાર સુધારા"), style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = {
                                        onOpenSalaryStructure(emp.employeeId)
                                    })
                                }
                            }
                        }
                        CrossSectionHeader(localizedText("All issued payslips — Current & Past (${employeePayslips.size})", "જારી થયેલ બધી પેસ્લિપ (${employeePayslips.size})"))
                        if (employeePayslips.isEmpty()) {
                            StatusNoteBanner(localizedText("No finalized payslips issued yet for ${emp.fullName}.", "${emp.fullName} માટે હજુ કોઈ ફાઇનલ પેસ્લિપ નથી."), TagTone.PENDING)
                        } else {
                            SectionBox {
                                employeePayslips.forEachIndexed { idx, slip ->
                                    if (idx > 0) HorizontalDivider(color = colors.line)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) { onOpenPayslip(slip.id) }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(slip.periodLabel.locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
                                            Text(
                                                (slip.paidDateLabel?.let { "${localizedText("Paid", "ચૂકવાયેલ")} $it • ${localizedText("Ref", "સંદર્ભ")} ${slip.paymentReference ?: "-"}" }
                                                    ?: "${localizedText("Finalized", "ફાઇનલ")} • ${slip.paymentStatus.localizedLabel()}").locDigits(),
                                                style = PayStripTypography.Caption,
                                                color = colors.muted
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(MoneyFormatter.formatInr(slip.netPayable, includePaise).locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
                                            HospitalTag(slip.paymentStatus.localizedLabel(), if (slip.paymentStatus == PayslipPaymentStatus.PAID) TagTone.READY else TagTone.PENDING)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val present = myAttendance.count { it.state == AttendanceDayState.PRESENT }
                    val paidL = myAttendance.count { it.state == AttendanceDayState.PAID_LEAVE }
                    val unpaidL = myAttendance.count { it.state == AttendanceDayState.UNPAID_LEAVE }
                    val notRec = myAttendance.count { it.state == AttendanceDayState.NOT_RECORDED }
                    SectionBox {
                        KeyValueRow("Period", snapshot.activePeriod.label, showTopDivider = false)
                        KeyValueRow("Payable days in draft", "${calc?.input?.payableDays ?: 0}")
                        KeyValueRow("Present days recorded", "$present")
                        KeyValueRow("Paid leave", "$paidL day(s)")
                        KeyValueRow("Unpaid leave", "$unpaidL day(s)")
                        KeyValueRow("Not recorded (?)", "$notRec day(s)")
                        KeyValueRow("Overtime hours", "${calc?.input?.overtimeHours ?: 0} hrs")
                    }
                }

                3 -> {
                    StatusNoteBanner(
                        "Statutory & audit retention rule: employees with issued payslips, salary revisions, attendance logs, or audit entries cannot be permanently deleted. Use Archive instead.",
                        TagTone.PENDING
                    )
                    SectionBox {
                        KeyValueRow("Current status", if (emp.isArchived) "Archived / Inactive" else "Active on payroll", showTopDivider = false)
                        if (emp.isArchived) {
                            KeyValueRow("Archived on", emp.archivedAtDate?.toString() ?: "-")
                            KeyValueRow("Archived by", emp.archivedBy ?: "-")
                            KeyValueRow("Reason", emp.archiveReason ?: "-")
                        }
                    }
                    if (canArchiveHr) {
                        if (!emp.isArchived) {
                            TactileButton(
                                text = "Archive / Deactivate employee",
                                style = TactileButtonStyle.SECONDARY,
                                leadingIcon = Icons.Rounded.Archive,
                                onClick = { showArchiveSheet = true }
                            )
                        } else {
                            TactileButton(
                                text = "Reactivate employee",
                                leadingIcon = Icons.Rounded.Restore,
                                onClick = {
                                    viewModel.reactivateEmployee(emp.employeeId, "Restored to active hospital payroll") { res ->
                                        banner = when (res) {
                                            is ActionResult.Success -> res.message to TagTone.READY
                                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                        }
                                    }
                                }
                            )
                        }
                        TactileButton(
                            text = "Attempt permanent deletion",
                            style = TactileButtonStyle.DANGER,
                            leadingIcon = Icons.Rounded.DeleteForever,
                            onClick = { showDeleteSheet = true }
                        )
                    } else {
                        StatusNoteBanner(
                            localizedText("Archive and deletion actions are restricted to Admin HR governance.", "આર્કાઇવ અને કાઢી નાખવાની ક્રિયા ફક્ત એડમિન HR માટે છે."),
                            TagTone.PENDING
                        )
                    }
                }
            }
        }
    }

    if (showRevealAuthSheet) {
        AppLockConfirmSheet(
            title = "Confirm identity to reveal IDs",
            subtitle = "Verify your identity to unmask Bank & PAN for 30 seconds.",
            confirmButtonText = "Reveal for 30s",
            appLockEnabled = true,
            onVerifyPassword = { pw, cb -> viewModel.verifyPasswordForAppLock(pw, cb) },
            onConfirm = {
                showRevealAuthSheet = false
                sensitiveRevealed = true
            },
            onDismiss = { showRevealAuthSheet = false }
        )
    }

    if (showArchiveSheet) {
        val reasons = listOf("Resignation / Separation", "Long sabbatical leave", "Contract completed", "Retirement")
        var reasonIdx by remember { mutableIntStateOf(0) }
        var customReason by remember { mutableStateOf(reasons[0]) }
        var passwordConfirm by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showArchiveSheet = false }, containerColor = colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Archive ${emp.fullName}", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripDropdownField("Reason", reasons[reasonIdx], reasons) { reasonIdx = it; customReason = reasons[it] }
                PayStripTextField("Note *", customReason, { customReason = it; err = null })
                PayStripTextField("Confirm your password *", passwordConfirm, { passwordConfirm = it; err = null }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                if (err != null) StatusNoteBanner(err!!, TagTone.BLOCKED)
                TactileButton("Confirm archive", style = TactileButtonStyle.DANGER, onClick = {
                    viewModel.archiveEmployee(emp.employeeId, customReason, LocalDate.now(), passwordConfirm) { res ->
                        when (res) {
                            is ActionResult.Success -> { showArchiveSheet = false; banner = res.message to TagTone.READY }
                            is ActionResult.Failure -> err = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showArchiveSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showDeleteSheet) {
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showDeleteSheet = false }, containerColor = colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Permanent deletion check", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("Deletion only proceeds if the employee has zero payslips, payroll inputs, attendance days, salary revisions, or audit entries.", style = PayStripTypography.Body, color = colors.muted)
                PayStripTextField("Confirm your password *", pw, { pw = it; err = null }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                if (err != null) StatusNoteBanner(err!!, TagTone.BLOCKED)
                TactileButton("Check & delete permanently", style = TactileButtonStyle.DANGER, onClick = {
                    viewModel.attemptDeleteEmployee(emp.employeeId, pw) { res ->
                        when (res) {
                            is ActionResult.Success -> { showDeleteSheet = false; onBack() }
                            is ActionResult.Failure -> err = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showDeleteSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showQrSheet) {
        val qrPayload = "CITYCARE|${emp.employeeId}|${emp.displayDepartmentName}|${emp.barcodeCode}"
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
        var sheetErr by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showEditSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Edit employee file", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Full name *", editName, { editName = it; sheetErr = null })
                PayStripTextField("Email *", editEmail, { editEmail = it; sheetErr = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                PayStripTextField("Phone *", editPhone, { editPhone = it; sheetErr = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                PayStripDropdownField("Department", deptList[editDeptIdx].name, deptList.map { "${it.name} (${it.code})" }) { editDeptIdx = it }
                PayStripTextField("Designation", editDesig, { editDesig = it; sheetErr = null })
                PayStripDropdownField("Category", EmploymentCategory.entries[editCatIdx].displayName, EmploymentCategory.entries.map { it.displayName }) { editCatIdx = it }
                PayStripTextField("Reason for change *", editReason, { editReason = it; sheetErr = null }, placeholder = "e.g. Ward transfer approved")
                if (sheetErr != null) StatusNoteBanner(sheetErr!!, TagTone.BLOCKED)
                TactileButton("Save & log change", onClick = {
                    val selDept = deptList[editDeptIdx]
                    viewModel.updateEmployeeWithReason(
                        employeeId = emp.employeeId,
                        fullName = editName,
                        email = editEmail,
                        phone = editPhone,
                        department = Department.fromName(selDept.name),
                        departmentNameOverride = selDept.name,
                        departmentCode = selDept.code,
                        designation = editDesig,
                        category = EmploymentCategory.entries[editCatIdx],
                        changeReason = editReason
                    ) { res ->
                        when (res) {
                            is ActionResult.Success -> { showEditSheet = false; banner = res.message to TagTone.READY }
                            is ActionResult.Failure -> sheetErr = res.message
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
        ?: snapshot.activeSummary.employeeResults.firstOrNull()
        ?: return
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
                title = appStr(R.string.salary_structure),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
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
    val selectedCat = cats[catIdx]

    fun templateForDeptCategory(dept: Department, cat: EmploymentCategory): Pair<String, String> {
        val dcRule = snapshot.deptCategorySalaries.firstOrNull {
            it.departmentCode.equals(dept.defaultCode, ignoreCase = true) &&
                (it.categoryName.equals(cat.displayName, ignoreCase = true) ||
                    it.categoryName.contains(cat.displayName, ignoreCase = true))
        }
        val deptMaster = snapshot.departments.firstOrNull {
            it.code.equals(dept.defaultCode, ignoreCase = true) ||
                it.name.equals(dept.displayName, ignoreCase = true)
        }
        val catMaster = snapshot.categories.firstOrNull {
            it.name.equals(cat.displayName, ignoreCase = true) ||
                it.name.contains(cat.displayName, ignoreCase = true)
        }
        val pair = when {
            dcRule != null -> dcRule.defaultBasicSalary to dcRule.defaultAllowances
            deptMaster != null && deptMaster.defaultBasicSalary > java.math.BigDecimal.ZERO ->
                deptMaster.defaultBasicSalary to deptMaster.defaultAllowances
            catMaster != null && catMaster.defaultBasicSalary > java.math.BigDecimal.ZERO ->
                catMaster.defaultBasicSalary to catMaster.defaultAllowances
            else -> com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData.defaultDeptCategorySalary(
                dept.defaultCode,
                cat.displayName
            )
        }
        return pair.first.stripTrailingZeros().toPlainString() to pair.second.stripTrailingZeros().toPlainString()
    }

    var lastAutoBasic by remember { mutableStateOf("") }
    var lastAutoAllowances by remember { mutableStateOf("") }

    LaunchedEffect(deptIdx, catIdx, snapshot.departments, snapshot.categories, snapshot.deptCategorySalaries) {
        val (defBasic, defAllow) = templateForDeptCategory(selectedDept, selectedCat)
        if (basicPay.isBlank() || basicPay == lastAutoBasic) {
            basicPay = defBasic
        }
        if (allowances.isBlank() || allowances == lastAutoAllowances) {
            allowances = defAllow
        }
        lastAutoBasic = defBasic
        lastAutoAllowances = defAllow
    }
    val previewAvatar = remember(selectedDept, snapshot.employees) {
        snapshot.employees.firstOrNull { it.department == selectedDept }?.avatar
            ?: snapshot.employees.firstOrNull()?.avatar
            ?: com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData.employees.first().avatar
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.add_employee),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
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
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = onBack)
                TactileButton(appStr(R.string.save_employee), leadingIcon = Icons.Rounded.Save, modifier = Modifier.weight(1f), onClick = {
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
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                Text(
                    localizedText(
                        "Auto-filled from ${selectedDept.displayName} • ${selectedCat.displayName} rule (editable anytime).",
                        "${selectedDept.displayName} • ${selectedCat.displayName} નિયમ મુજબ પગાર આપમેળે ભરાયો છે (જરૂર હોય તો બદલો)."
                    ),
                    style = PayStripTypography.Caption,
                    color = colors.primary
                )
                PayStripTextField("Basic salary per month, ₹ *", basicPay, { basicPay = it; banner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                PayStripTextField("Monthly allowances, ₹ (optional)", allowances, { allowances = it; banner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Spacer(Modifier.height(24.dp))
            }
            FloatingFeedbackBanner(
                banner = banner,
                onDismiss = { banner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

/**
 * Screen 16: My payslips (Employee home)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPayslipsScreen(
    snapshot: PayrollAppSnapshot,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayslipDetail: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var yearTab by remember { mutableIntStateOf(0) }
    var sheetSlip by remember { mutableStateOf<PayslipRecord?>(null) }

    val availableYears = remember(snapshot.allPayslips, snapshot.periods, user.staffId) {
        (snapshot.allPayslips.filter { it.employeeId == user.staffId }.map { it.periodId.take(4) } +
            snapshot.periods.map { it.periodId.take(4) })
            .filter { it.length == 4 }
            .distinct()
            .sortedDescending()
    }
    val yearTabLabels = remember(availableYears) { listOf("All") + availableYears }
    val selectedYear = if (yearTab == 0 || yearTab > availableYears.size) null else availableYears[yearTab - 1]
    val myPayslips = remember(snapshot.allPayslips, user.staffId, selectedYear) {
        snapshot.allPayslips
            .filter { it.employeeId == user.staffId && (selectedYear == null || it.periodId.startsWith(selectedYear)) }
            .sortedByDescending { it.periodId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.my_payslips),
            unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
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
            FilterTabRow(yearTabLabels, yearTab.coerceIn(0, yearTabLabels.lastIndex)) { yearTab = it }

            if (myPayslips.isEmpty()) {
                StatusNoteBanner("No payslips issued yet for ${user.fullName}.", TagTone.PENDING)
            } else {
                SectionBox {
                    myPayslips.forEachIndexed { idx, slip ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onOpenPayslipDetail(slip.id) }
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

            Spacer(Modifier.weight(1f, fill = false))
            HospitalSceneBanner()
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
                title = appStr(R.string.payslip),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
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
                TactileButton(appStr(R.string.share), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.Share, modifier = Modifier.weight(1f), onClick = { activeSheet = "share" })
                TactileButton(appStr(R.string.download_pdf), leadingIcon = Icons.Rounded.PictureAsPdf, modifier = Modifier.weight(1f), onClick = { activeSheet = "download" })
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
                    Text(MoneyFormatter.formatInr(slip.netPayable, includePaise).locDigits(), style = PayStripTypography.AmountHero, color = colors.ink)
                    Text(
                        (if (slip.paidDateLabel != null) "Paid ${slip.paidDateLabel}, ref ${slip.paymentReference}"
                        else "Audit ref ${slip.auditRef} • ${slip.paymentStatus.displayName}").locDigits(),
                        style = PayStripTypography.Caption,
                        color = colors.muted
                    )
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    RubberStampBadge(if (slip.paymentStatus == PayslipPaymentStatus.PAID) "PAID" else "LOCKED")
                }
            }

            CrossSectionHeader(appStr(R.string.section_earnings))
            SectionBox {
                KeyValueRow(appStr(R.string.basic_salary), MoneyFormatter.formatInr(slip.basicSalary, includePaise), showTopDivider = false)
                KeyValueRow(appStr(R.string.allowances), MoneyFormatter.formatInr(slip.allowances, includePaise))
                if (slip.overtimeEarnings > java.math.BigDecimal.ZERO) {
                    KeyValueRow(localizedText("Overtime this month", "આ મહિનાનો ઓવરટાઇમ"), MoneyFormatter.formatInr(slip.overtimeEarnings, includePaise))
                }
                if (slip.arrearsEarnings > java.math.BigDecimal.ZERO) {
                    KeyValueRow(appStr(R.string.approved_arrears), MoneyFormatter.formatInr(slip.arrearsEarnings, includePaise))
                }
                KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(slip.grossEarnings, includePaise))
            }

            CrossSectionHeader(appStr(R.string.section_deductions))
            SectionBox {
                KeyValueRow(appStr(R.string.pf_label), MoneyFormatter.formatInr(slip.pfDeduction, includePaise), showTopDivider = false)
                KeyValueRow(appStr(R.string.pt_label), MoneyFormatter.formatInr(slip.ptDeduction, includePaise))
                if (slip.unpaidLeaveDeduction > java.math.BigDecimal.ZERO) {
                    KeyValueRow(appStr(R.string.unpaid_leave_fmt, slip.unpaidLeaveDays), MoneyFormatter.formatInr(slip.unpaidLeaveDeduction, includePaise))
                }
                KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(slip.totalDeductions, includePaise))
            }

            Text(
                "Traceability: Policy ${slip.policyVersion} • Audit ref ${slip.auditRef}",
                style = PayStripTypography.Code,
                color = colors.muted
            )

            TactileButton(localizedText("Ask about this payslip", "આ પેસ્લિપ વિશે પૂછો"), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.HelpOutline, onClick = { activeSheet = "query" })

            if (statusBanner != null) StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
        }
    }

    when (activeSheet) {
        "share" -> ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Share payslip", "પેસ્લિપ શેર કરો"), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(localizedText("This has private salary details. Share only with someone you trust.", "આમાં ખાનગી પગાર વિગતો છે. ફક્ત વિશ્વસનીય વ્યક્તિ સાથે શેર કરો."), style = PayStripTypography.Body, color = colors.muted)
                TactileButton(appStr(R.string.share_pdf), leadingIcon = Icons.Rounded.Share, onClick = {
                    activeSheet = null
                    viewModel.exportPayslipPdf(context, slip, share = true) { msg ->
                        statusBanner = msg to TagTone.READY
                    }
                })
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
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
