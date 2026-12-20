package com.hospitalpayroll.paystrip.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.hospitalpayroll.paystrip.domain.engine.InputValidationEngine
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalLanguageCode
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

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
    onOpenInputs: (String?) -> Unit,
    onOpenArrears: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenQuestions: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenFinalize: () -> Unit,
    onOpenExceptions: () -> Unit,
    onOpenEmployeeRecord: (String) -> Unit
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
        PayrollRunState.FINALIZED_LOCKED -> TagTone.READY
        PayrollRunState.CALCULATED -> TagTone.READY
        else -> TagTone.PENDING
    }
    val activeRolePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
    val canCreateRun = Permission.CREATE_PAYROLL_RUN in activeRolePerms
    val canInput = Permission.ENTER_MANUAL_INPUTS in activeRolePerms ||
        Permission.IMPORT_FILES in activeRolePerms ||
        Permission.EDIT_ATTENDANCE_INPUTS in activeRolePerms
    val canCalc = Permission.CALCULATE_PAYROLL in activeRolePerms
    val canFinalize = Permission.FINALIZE_LOCK_PAYROLL in activeRolePerms
    val canPayments = Permission.RECORD_PAYMENTS in activeRolePerms
    val canArrears = Permission.MANAGE_ARREARS in activeRolePerms
    val canQuestions = Permission.ANSWER_PAY_QUESTIONS in activeRolePerms
    val canExceptions = Permission.REVIEW_EXCEPTIONS in activeRolePerms ||
        Permission.REVIEW_CORRECTION_REQUESTS in activeRolePerms
    val canViewEmployeeFile = Permission.VIEW_EMPLOYEE_PAYROLL in activeRolePerms ||
        Permission.VIEW_EMPLOYEE_DETAILS in activeRolePerms

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = summary.period.label,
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
                    Text(localizedText("Payroll chart", "પેરોલ ચાર્ટ"), style = PayStripTypography.BodyBold, color = colors.ink)
                    HospitalTag(summary.state.localizedLabel(), statusTone)
                }
                Text(
                    text = MoneyFormatter.formatInr(summary.netPayableTotal, includePaise).locDigits(),
                    style = PayStripTypography.AmountHero,
                    color = colors.ink
                )
                Text(
                    text = localizedText(
                        "Net payable for ${summary.includedCount} of ${summary.totalStaffCount} staff",
                        "${summary.totalStaffCount} માંથી ${summary.includedCount} સ્ટાફનો ચોખ્ખો પગાર"
                    ).locDigits(),
                    style = PayStripTypography.Body,
                    color = colors.muted
                )
            }

            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canCreateRun) QuickActionTile(localizedText("New run", "નવો રન"), Icons.Rounded.AddCircleOutline, Modifier.weight(1f).demoTarget("demo_new_run"), onOpenNewRun)
                    if (canInput) QuickActionTile(localizedText("Inputs", "ઇનપુટ્સ"), Icons.Rounded.EditNote, Modifier.weight(1f)) { onOpenInputs(null) }
                    if (canArrears) QuickActionTile(appStr(R.string.arrears), Icons.Rounded.Update, Modifier.weight(1f), onOpenArrears)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canPayments) QuickActionTile(appStr(R.string.payments), Icons.Rounded.Payments, Modifier.weight(1f), onOpenPayments)
                    if (canFinalize) {
                        QuickActionTile(
                            label = if (summary.state == PayrollRunState.FINALIZED_LOCKED) localizedText("Locked", "લોક થયેલ") else localizedText("Approve & Lock", "મંજૂર અને લોક"),
                            icon = Icons.Rounded.Lock,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenFinalize
                        )
                    }
                    if (canQuestions) {
                        val openQuestions = snapshot.payQuestions.count { !it.answered }
                        QuickActionTile(
                            if (openQuestions > 0) localizedText("Queries ($openQuestions)", "પ્રશ્નો ($openQuestions)") else localizedText("Questions", "પ્રશ્નો"),
                            Icons.Rounded.Forum,
                            Modifier.weight(1f),
                            onOpenQuestions
                        )
                    }
                }
            }

            val pendingCorrections = remember(snapshot.attendanceCorrections) {
                snapshot.attendanceCorrections.count { it.status == AttendanceCorrectionStatus.SUBMITTED }
            }
            if (pendingCorrections > 0 || summary.pendingCount + summary.blockedCount > 0) {
                StatusNoteBanner(
                    text = buildString {
                        if (pendingCorrections > 0) append(
                            localizedText("$pendingCorrections staff attendance correction(s) waiting. ", "$pendingCorrections સ્ટાફ હાજરી સુધારા બાકી છે. ")
                        )
                        val exCount = summary.pendingCount + summary.blockedCount
                        if (exCount > 0) append(
                            localizedText("$exCount run exception(s) need attention.", "$exCount રન અપવાદો પર ધ્યાન આપવું જરૂરી છે.")
                        )
                    }.trim(),
                    tone = TagTone.PENDING
                )
                if (canExceptions) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TactileButton(
                            text = localizedText("Exceptions & Requests", "અપવાદો અને વિનંતીઓ"),
                            style = TactileButtonStyle.SECONDARY,
                            leadingIcon = Icons.Rounded.Checklist,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenExceptions
                        )
                    }
                }
            }

            FilterTabRow(
                titles = listOf(
                    "${appStr(R.string.all)} ${summary.totalStaffCount}",
                    "${appStr(R.string.status_ready)} ${summary.includedCount}",
                    "${appStr(R.string.status_pending)} ${summary.pendingCount}",
                    "${appStr(R.string.status_blocked)} ${summary.blockedCount}"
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

        if (canCalc || canFinalize || Permission.VIEW_EMPLOYEE_PAYROLL in activeRolePerms) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canCalc || Permission.VIEW_EMPLOYEE_PAYROLL in activeRolePerms) {
                    TactileButton(
                        text = localizedText("Preview", "પૂર્વાવલોકન"),
                        style = TactileButtonStyle.SECONDARY,
                        leadingIcon = Icons.Rounded.Calculate,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenPreview
                    )
                }
                if (canFinalize) {
                    TactileButton(
                        text = if (summary.state == PayrollRunState.FINALIZED_LOCKED) localizedText("Locked Summary", "લોક સારાંશ") else localizedText("Approve & Lock", "મંજૂર અને લોક"),
                        style = if (summary.state == PayrollRunState.FINALIZED_LOCKED) TactileButtonStyle.SECONDARY else TactileButtonStyle.PRIMARY,
                        leadingIcon = Icons.Rounded.Lock,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenFinalize
                    )
                }
            }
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
                        HospitalTag(sel.readiness.localizedLabel(), tagTone)
                    }
                }

                StatusNoteBanner(sel.readinessReason, tagTone)

                CrossSectionHeader(summary.period.label)
                SectionBox {
                    KeyValueRow(localizedText("Department", "વિભાગ"), sel.employee.department.localizedLabel(), showTopDivider = false)
                    KeyValueRow(appStr(R.string.staff_code), sel.employee.barcodeCode, useMonospaceValue = true)
                    KeyValueRow(appStr(R.string.payable_days), sel.input?.payableDays?.toString() ?: localizedText("Not entered", "દાખલ નથી"))
                    KeyValueRow(appStr(R.string.unpaid_leave_days), (sel.input?.unpaidLeaveDays ?: 0).toString())
                    KeyValueRow(appStr(R.string.overtime_hours), (sel.input?.overtimeHours ?: 0).toString())
                }

                CrossSectionHeader(localizedText("Pay", "પગાર"))
                SectionBox {
                    KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(sel.grossEarnings, includePaise), showTopDivider = false)
                    KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(sel.totalDeductions, includePaise))
                    KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(sel.netPayable, includePaise))
                }

                if (sel.readiness != EmployeeReadiness.READY && canExceptions) {
                    TactileButton(localizedText("Resolve this", "આ ઉકેલો"), onClick = {
                        selectedEmp = null
                        onOpenExceptions()
                    })
                }
                if (canViewEmployeeFile) {
                    TactileButton(appStr(R.string.open_employee_file), style = TactileButtonStyle.SECONDARY, onClick = {
                        val eid = sel.employee.employeeId
                        selectedEmp = null
                        onOpenEmployeeRecord(eid)
                    })
                }
                if (canInput) {
                    TactileButton(appStr(R.string.edit_payroll_inputs), style = TactileButtonStyle.SECONDARY, onClick = {
                        val eid = sel.employee.employeeId
                        selectedEmp = null
                        onOpenInputs(eid)
                    })
                }
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { selectedEmp = null })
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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PayrollInputsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    initialEmployeeId: String? = null,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPreview: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 Manual & Attendance, 1 File import
    val employeeOptions = snapshot.employees
    val initialIdx = remember(initialEmployeeId, employeeOptions) {
        if (initialEmployeeId.isNullOrBlank()) 0
        else employeeOptions.indexOfFirst { it.employeeId == initialEmployeeId }.takeIf { it >= 0 } ?: 0
    }
    var selectedEmpIdx by remember(initialIdx) { mutableIntStateOf(initialIdx) }
    val safeEmpIdx = selectedEmpIdx.coerceIn(0, (employeeOptions.size - 1).coerceAtLeast(0))
    val selectedEmp = employeeOptions.getOrNull(safeEmpIdx)

    val existingCalc = remember(snapshot.activeSummary, selectedEmp?.employeeId) {
        snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == selectedEmp?.employeeId }
    }

    var payableDays by remember { mutableStateOf("31") }
    var paidLeave by remember { mutableStateOf("0") }
    var unpaidLeave by remember { mutableStateOf("0") }
    var manualUnpaidOverride by remember { mutableStateOf(false) }
    var otHours by remember { mutableStateOf("0") }
    var extraAllowance by remember { mutableStateOf("") }
    var extraDeduction by remember { mutableStateOf("") }
    var reasonNote by remember { mutableStateOf("") }

    fun recomputeUnpaidIfAuto(daysStr: String = payableDays, paidStr: String = paidLeave) {
        if (!manualUnpaidOverride) {
            val total = snapshot.activePeriod.totalDays
            val d = (daysStr.trim().toIntOrNull() ?: 0).coerceAtLeast(0)
            val pl = (paidStr.trim().toIntOrNull() ?: 0).coerceAtLeast(0)
            unpaidLeave = (total - d - pl).coerceAtLeast(0).toString()
        }
    }

    // Pre-fill existing values whenever employee or active period changes
    LaunchedEffect(selectedEmp?.employeeId, snapshot.activePeriod.periodId, existingCalc) {
        val inp = existingCalc?.input
        val total = snapshot.activePeriod.totalDays
        val pDays = inp?.payableDays ?: total
        val plDays = inp?.paidLeaveDays ?: 0
        val ulDays = inp?.unpaidLeaveDays ?: (total - pDays - plDays).coerceAtLeast(0)
        payableDays = pDays.toString()
        paidLeave = plDays.toString()
        unpaidLeave = ulDays.toString()
        manualUnpaidOverride = (pDays + plDays + ulDays) != total
        otHours = (inp?.overtimeHours ?: 0).toString()
        extraAllowance = inp?.extraAllowance?.takeIf { it > java.math.BigDecimal.ZERO }?.toPlainString().orEmpty()
        extraDeduction = inp?.extraDeduction?.takeIf { it > java.math.BigDecimal.ZERO }?.toPlainString().orEmpty()
        reasonNote = inp?.reasonNote.orEmpty()
    }

    var feedbackBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    var showReviewSheet by remember { mutableStateOf(false) }
    val activeRolePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
    val canManualInput = Permission.ENTER_MANUAL_INPUTS in activeRolePerms || Permission.EDIT_ATTENDANCE_INPUTS in activeRolePerms
    val canImportFiles = Permission.IMPORT_FILES in activeRolePerms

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
                title = appStr(R.string.payroll_inputs),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(appStr(R.string.calculation_preview), leadingIcon = Icons.Rounded.Calculate, onClick = onOpenPreview)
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
                StatusNoteBanner("${localizedText("Active pay period", "સક્રિય પગાર સમયગાળો")}: ${snapshot.activePeriod.label} (${appStr(R.string.days_fmt, snapshot.activePeriod.totalDays)})", TagTone.READY)

                FilterTabRow(
                    titles = listOf(
                        localizedText("Manual & Attendance", "મેન્યુઅલ અને હાજરી"),
                        localizedText("CSV / XLSX Import", "CSV / XLSX આયાત")
                    ),
                    selectedIndex = activeTab,
                    onSelect = { activeTab = it; feedbackBanner = null }
                )

                when (activeTab) {
                    0 -> {
                        if (!canManualInput) {
                            StatusNoteBanner(
                                localizedText(
                                    "Manual & calendar input editing is restricted for your active role in the Role Permission Matrix.",
                                    "તમારી સક્રિય ભૂમિકા માટે મેન્યુઅલ અને કેલેન્ડર ઇનપુટ સંપાદન અવરોધિત છે."
                                ),
                                TagTone.PENDING
                            )
                        }

                        // Unified Period Sync Action Banner
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(modifier = Modifier.size(38.dp), shape = CircleShape, color = colors.primary) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        localizedText("Auto-sync all 48 staff", "બધા સ્ટાફનું કેલેન્ડર સિંક"),
                                        style = PayStripTypography.BodyBold,
                                        color = colors.ink
                                    )
                                    Text(
                                        localizedText("Pull payable & leave days from attendance calendar", "હાજરી કેલેન્ડરમાંથી ચૂકવવાપાત્ર દિવસો ભરો"),
                                        style = PayStripTypography.Caption,
                                        color = colors.muted
                                    )
                                }
                                TextButton(
                                    modifier = Modifier.demoTarget("demo_calendar_sync"),
                                    enabled = canManualInput,
                                    onClick = {
                                        viewModel.syncAllInputsFromAttendanceCalendar { res ->
                                            feedbackBanner = when (res) {
                                                is ActionResult.Success -> res.message to TagTone.READY
                                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                            }
                                        }
                                    }
                                ) {
                                    Text(localizedText("Sync now", "સિંક કરો").locDigits(), fontWeight = FontWeight.Bold, color = colors.primary)
                                }
                            }
                        }

                        CrossSectionHeader(localizedText("1. Employee & calendar summary", "૧. કર્મચારી અને હાજરી સારાંશ"))
                        SectionBox {
                            Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (employeeOptions.isNotEmpty()) {
                                    PayStripDropdownField(
                                        label = appStr(R.string.role_employee),
                                        selectedText = selectedEmp?.let { "${it.fullName}, ${it.employeeId}" } ?: "",
                                        options = employeeOptions.map { "${it.fullName}, ${it.employeeId}" },
                                        onSelect = { selectedEmpIdx = it; feedbackBanner = null }
                                    )
                                }
                                if (selectedEmp != null) {
                                    val empCal = remember(snapshot.attendanceDays, selectedEmp.employeeId, snapshot.activePeriod.periodId) {
                                        snapshot.attendanceDays.filter { it.employeeId == selectedEmp.employeeId && it.periodId == snapshot.activePeriod.periodId }
                                    }
                                    val calP = empCal.count { it.state == AttendanceDayState.PRESENT }
                                    val calPl = empCal.count { it.state == AttendanceDayState.PAID_LEAVE }
                                    val calUl = empCal.count { it.state == AttendanceDayState.UNPAID_LEAVE }
                                    HorizontalDivider(color = colors.line)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        StaffAvatarCanvas(selectedEmp.avatar, size = 40.dp, photoPath = selectedEmp.photoPath)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(selectedEmp.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                                            Text("${selectedEmp.displayDepartmentName} • ${selectedEmp.designation}", style = PayStripTypography.Caption, color = colors.muted)
                                        }
                                        HospitalTag(
                                            text = (existingCalc?.readiness ?: EmployeeReadiness.PENDING).localizedLabel(),
                                            tone = when (existingCalc?.readiness) {
                                                EmployeeReadiness.READY -> TagTone.READY
                                                EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                                                else -> TagTone.PENDING
                                            }
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            Triple(localizedText("Present", "હાજર"), calP, colors.greenBg to colors.green),
                                            Triple(localizedText("Paid", "પગારી"), calPl, Color(0xFFE0F2FE) to Color(0xFF0369A1)),
                                            Triple(localizedText("Unpaid", "બિન-પગારી"), calUl, colors.redBg to colors.red)
                                        ).forEach { (lbl, cnt, palette) ->
                                            Surface(
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                color = palette.first
                                            ) {
                                                Text(
                                                    text = "$lbl: $cnt".locDigits(),
                                                    style = PayStripTypography.Caption,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.second,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        CrossSectionHeader(localizedText("2. Payable days & leave", "૨. ચૂકવવાપાત્ર દિવસો અને રજા"))
                        SectionBox {
                            Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        PayStripTextField(
                                            label = appStr(R.string.payable_days_req),
                                            value = payableDays,
                                            onValueChange = { next ->
                                                val clean = next.filter { ch -> ch.isDigit() }.take(2)
                                                payableDays = clean
                                                recomputeUnpaidIfAuto(daysStr = clean)
                                                feedbackBanner = null
                                            },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        PayStripTextField(
                                            label = appStr(R.string.paid_leave_days),
                                            value = paidLeave,
                                            onValueChange = { next ->
                                                val clean = next.filter { ch -> ch.isDigit() }.take(2)
                                                paidLeave = clean
                                                recomputeUnpaidIfAuto(paidStr = clean)
                                                feedbackBanner = null
                                            },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                        )
                                    }
                                }

                                val accounted = (payableDays.toIntOrNull() ?: 0) + (paidLeave.toIntOrNull() ?: 0) + (unpaidLeave.toIntOrNull() ?: 0)
                                val withinLimit = accounted <= snapshot.activePeriod.totalDays
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.background,
                                        border = BorderStroke(1.dp, colors.line)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text(appStr(R.string.unpaid_leave_days).locDigits(), style = PayStripTypography.Caption, color = colors.muted)
                                            Text(
                                                "${unpaidLeave.ifBlank { "0" }} (${if (manualUnpaidOverride) localizedText("Manual", "મેન્યુઅલ") else localizedText("Auto", "આપમેળે")})".locDigits(),
                                                style = PayStripTypography.BodyBold,
                                                color = colors.primary
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (withinLimit) colors.greenBg else colors.redBg,
                                        border = BorderStroke(1.dp, if (withinLimit) colors.readyBorder else colors.blockedBorder)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text(appStr(R.string.days_accounted_for).locDigits(), style = PayStripTypography.Caption, color = if (withinLimit) colors.green else colors.red)
                                            Text(
                                                "$accounted / ${snapshot.activePeriod.totalDays}".locDigits(),
                                                style = PayStripTypography.BodyBold,
                                                color = if (withinLimit) colors.green else colors.red
                                            )
                                        }
                                    }
                                }

                                if (manualUnpaidOverride) {
                                    PayStripTextField(
                                        label = appStr(R.string.unpaid_leave_days),
                                        value = unpaidLeave,
                                        onValueChange = { next ->
                                            unpaidLeave = next.filter { ch -> ch.isDigit() }.take(2)
                                            feedbackBanner = null
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        manualUnpaidOverride = !manualUnpaidOverride
                                        recomputeUnpaidIfAuto()
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = manualUnpaidOverride,
                                        onCheckedChange = {
                                            manualUnpaidOverride = it
                                            recomputeUnpaidIfAuto()
                                        }
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        localizedText("Override unpaid leave manually", "બિન-ચૂકવેલ રજા મેન્યુઅલી બદલો"),
                                        style = PayStripTypography.Caption,
                                        color = colors.muted
                                    )
                                }
                            }
                        }

                        CrossSectionHeader(localizedText("3. Overtime & adjustments", "૩. ઓવરટાઇમ અને વધારાની નોંધ"))
                        SectionBox {
                            Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PayStripTextField(appStr(R.string.overtime_hours), otHours, { otHours = it.filter { ch -> ch.isDigit() }.take(3); feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        PayStripTextField(appStr(R.string.allowance_opt), extraAllowance, { extraAllowance = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        PayStripTextField(appStr(R.string.deduction_opt), extraDeduction, { extraDeduction = it; feedbackBanner = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                    }
                                }
                                PayStripTextField(appStr(R.string.reason_notes), reasonNote, { reasonNote = it }, placeholder = localizedText("Reason for adjustment or note", "ફેરફારનું કારણ અથવા નોંધ"))
                            }
                        }

                        TactileButton(appStr(R.string.review_entry), leadingIcon = Icons.Rounded.FactCheck, enabled = canManualInput, onClick = {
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

                    else -> {
                    val stepTitles = listOf(
                        localizedText("1. File", "૧. ફાઇલ"),
                        localizedText("2. Columns", "૨. કૉલમ"),
                        localizedText("3. Review", "૩. તપાસ"),
                        localizedText("4. Done", "૪. પૂર્ણ")
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.line)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            stepTitles.forEachIndexed { idx, label ->
                                val isCurrent = idx == importStep
                                val isDone = idx < importStep
                                val bg = when {
                                    isCurrent -> colors.primary
                                    isDone -> colors.greenBg
                                    else -> colors.background
                                }
                                val fg = when {
                                    isCurrent -> colors.onPrimary
                                    isDone -> colors.green
                                    else -> colors.muted
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = bg,
                                    border = BorderStroke(1.dp, if (isCurrent) colors.primary else if (isDone) colors.readyBorder else colors.line)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isDone) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                        }
                                        Text(
                                            text = label.locDigits(),
                                            style = PayStripTypography.Caption,
                                            fontWeight = if (isCurrent || isDone) FontWeight.Bold else FontWeight.Medium,
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (importStep) {
                        0 -> {
                            if (!canImportFiles) {
                                StatusNoteBanner(
                                    localizedText(
                                        "CSV / XLSX import is disabled for your role by the Role Permission Matrix.",
                                        "તમારી ભૂમિકા માટે CSV / XLSX આયાત પરવાનગી બંધ છે."
                                    ),
                                    TagTone.PENDING
                                )
                            }

                            CrossSectionHeader(localizedText("Upload attendance sheet", "હાજરી શીટ અપલોડ કરો"))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = colors.card,
                                border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.28f))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(56.dp),
                                        shape = CircleShape,
                                        color = colors.primary.copy(alpha = 0.12f)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = colors.primary, modifier = Modifier.size(28.dp))
                                        }
                                    }
                                    Text(
                                        text = localizedText("Import ${snapshot.activePeriod.label} Attendance", "${snapshot.activePeriod.label} હાજરી આયાત કરો"),
                                        style = PayStripTypography.SectionTitle,
                                        color = colors.ink,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = localizedText(
                                            "Pick a .csv or .xlsx spreadsheet exported from biometric devices or HR registers.",
                                            "બાયોમેટ્રિક મશીન અથવા HR રજીસ્ટરમાંથી .csv અથવા .xlsx ફાઇલ પસંદ કરો."
                                        ),
                                        style = PayStripTypography.Caption,
                                        color = colors.muted,
                                        textAlign = TextAlign.Center
                                    )
                                    TactileButton(
                                        text = appStr(R.string.choose_csv_xlsx),
                                        leadingIcon = Icons.Rounded.UploadFile,
                                        enabled = canImportFiles,
                                        onClick = { filePicker.launch(arrayOf("*/*")) }
                                    )
                                }
                            }

                            CrossSectionHeader(localizedText("Professional CSV / XLSX table format", "પ્રોફેશનલ CSV / XLSX ટેબલ ફોર્મેટ"))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.card,
                                border = BorderStroke(1.dp, colors.line)
                            ) {
                                Column {
                                    // Table header bar
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.primary.copy(alpha = 0.12f))
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            "Emp_ID *" to 1.15f,
                                            "Name" to 1.35f,
                                            "Days *" to 0.7f,
                                            "OT" to 0.6f,
                                            "UL" to 0.55f
                                        ).forEach { (colTitle, w) ->
                                            Text(
                                                text = colTitle,
                                                style = PayStripTypography.Code.copy(fontSize = 11.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primary,
                                                modifier = Modifier.weight(w),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = colors.line)
                                    val sampleGrid = listOf(
                                        listOf("HSP-1002", "Kiran Desai", "28", "4", "0"),
                                        listOf("HSP-1005", "Rohan Mehta", "30", "2", "1"),
                                        listOf("HSP-1014", "Meera Shah", "31", "0", "0")
                                    )
                                    sampleGrid.forEachIndexed { rIdx, cells ->
                                        if (rIdx > 0) HorizontalDivider(color = colors.line.copy(alpha = 0.65f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(if (rIdx % 2 == 1) colors.background.copy(alpha = 0.5f) else colors.card)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val weights = listOf(1.15f, 1.35f, 0.7f, 0.6f, 0.55f)
                                            cells.forEachIndexed { cIdx, cellVal ->
                                                Text(
                                                    text = if (cIdx == 0) cellVal else cellVal.locDigits(),
                                                    style = if (cIdx == 0) PayStripTypography.Code.copy(fontSize = 11.sp) else PayStripTypography.Caption,
                                                    color = if (cIdx == 0) colors.primary else colors.ink,
                                                    fontWeight = if (cIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                                    modifier = Modifier.weight(weights[cIdx]),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = colors.line)
                                    Text(
                                        text = localizedText(
                                            "Supported: .csv & .xlsx • Template pre-fills all active staff rows cleanly.",
                                            "સપોર્ટેડ: .csv અને .xlsx • ટેમ્પલેટમાં બધા સક્રિય સ્ટાફ પહેલેથી ભરેલા હોય છે."
                                        ).locDigits(),
                                        style = PayStripTypography.Caption.copy(fontSize = 11.sp),
                                        color = colors.muted,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TactileButton(
                                    text = localizedText("CSV template", "CSV ટેમ્પલેટ"),
                                    style = TactileButtonStyle.SECONDARY,
                                    leadingIcon = Icons.Rounded.Download,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        viewModel.exportInputTemplateCsv(context) { msg ->
                                            feedbackBanner = msg to TagTone.READY
                                        }
                                    }
                                )
                                TactileButton(
                                    text = appStr(R.string.load_sample_csv),
                                    style = TactileButtonStyle.SECONDARY,
                                    leadingIcon = Icons.Rounded.AutoAwesome,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val parsed = viewModel.loadSampleImport()
                                        spreadsheet = parsed
                                        empColIdx = 0; daysColIdx = 2; otColIdx = 3; leaveColIdx = 4
                                        importStep = 1
                                        feedbackBanner = null
                                    }
                                )
                            }
                        }
                        1 -> {
                            val sheet = spreadsheet
                            if (sheet == null || sheet.headers.isEmpty()) {
                                importStep = 0
                            } else {
                                CrossSectionHeader(localizedText("Match spreadsheet columns", "સ્પ્રેડશીટ કૉલમ જોડો"))
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.card,
                                    border = BorderStroke(1.dp, colors.line)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(10.dp), color = colors.primary.copy(alpha = 0.12f)) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.TableView, contentDescription = null, tint = colors.primary)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sheet.fileName, style = PayStripTypography.BodyBold, color = colors.ink)
                                            Text(localizedText("${sheet.rows.size} rows detected • ${sheet.headers.size} columns", "${sheet.rows.size} હરોળ • ${sheet.headers.size} કૉલમ"), style = PayStripTypography.Caption, color = colors.muted)
                                        }
                                    }
                                }
                                val colNames = sheet.headers.mapIndexed { idx, h -> "Column ${'A' + idx}: $h" }
                                val safeEmpCol = empColIdx.coerceIn(0, colNames.lastIndex)
                                val safeDaysCol = daysColIdx.coerceIn(0, colNames.lastIndex)
                                val safeOtCol = otColIdx.coerceIn(0, colNames.lastIndex)
                                SectionBox {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                        PayStripDropdownField(appStr(R.string.employee_id), colNames[safeEmpCol], colNames) { empColIdx = it }
                                        PayStripDropdownField(appStr(R.string.payable_days), colNames[safeDaysCol], colNames) { daysColIdx = it }
                                        PayStripDropdownField(appStr(R.string.overtime_hours), colNames[safeOtCol], colNames) { otColIdx = it }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TactileButton(appStr(R.string.choose_another_file), style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = { importStep = 0 })
                                    TactileButton(appStr(R.string.validate_rows_fmt, sheet.rows.size), leadingIcon = Icons.Rounded.Rule, modifier = Modifier.weight(1.3f), onClick = {
                                        importPreview = viewModel.buildImportPreview(
                                            sheet, safeEmpCol, safeDaysCol, safeOtCol,
                                            if (leaveColIdx in sheet.headers.indices) leaveColIdx else null
                                        )
                                        importStep = 2
                                    })
                                }
                            }
                        }
                        2 -> {
                            val prev = importPreview
                            if (prev == null) {
                                importStep = 0
                            } else {
                                CrossSectionHeader(localizedText("Validation summary", "માન્યતા સારાંશ"))
                                if (prev.duplicateBatchDetected) {
                                    StatusNoteBanner(localizedText("This exact file was already imported. Re-importing is blocked.", "આ જ ફાઇલ પહેલેથી આયાત થઈ ચૂકી છે. ફરીથી આયાત અવરોધિત છે."), TagTone.BLOCKED)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.greenBg,
                                        border = BorderStroke(1.dp, colors.readyBorder)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("${prev.acceptedCount}".locDigits(), style = PayStripTypography.PageTitle, color = colors.green)
                                            Text(appStr(R.string.accepted), style = PayStripTypography.Caption, color = colors.green, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.amberBg,
                                        border = BorderStroke(1.dp, colors.pendingBorder)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("${prev.warningCount}".locDigits(), style = PayStripTypography.PageTitle, color = colors.amber)
                                            Text(localizedText("Warnings", "ચેતવણી"), style = PayStripTypography.Caption, color = colors.amber, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.redBg,
                                        border = BorderStroke(1.dp, colors.blockedBorder)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("${prev.rejectedCount}".locDigits(), style = PayStripTypography.PageTitle, color = colors.red)
                                            Text(appStr(R.string.rejected), style = PayStripTypography.Caption, color = colors.red, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                CrossSectionHeader(localizedText("Row checks (${prev.rows.size})", "હરોળ તપાસ (${prev.rows.size})"))
                                SectionBox {
                                    prev.rows.forEachIndexed { idx, row ->
                                        if (idx > 0) HorizontalDivider(color = colors.line)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Row ${row.rowNumber} • ${row.employeeId}", style = PayStripTypography.BodyBold, color = colors.ink)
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
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TactileButton(appStr(R.string.download_error_report), style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = {
                                        viewModel.exportImportErrors(context, prev) { msg ->
                                            errorSheetText = msg
                                            showErrorSheet = true
                                        }
                                    })
                                    val importCount = prev.acceptedCount + prev.warningCount
                                    TactileButton(
                                        text = localizedText("Import $importCount rows", "$importCount હરોળ આયાત કરો"),
                                        leadingIcon = Icons.Rounded.CheckCircle,
                                        enabled = importCount > 0 && !prev.duplicateBatchDetected,
                                        modifier = Modifier.weight(1.2f),
                                        onClick = {
                                            viewModel.commitImportBatch(prev) { res ->
                                                when (res) {
                                                    is ActionResult.Success -> {
                                                        feedbackBanner = res.message to TagTone.READY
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
                        }
                        3 -> {
                            ClipboardChartCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = colors.green, modifier = Modifier.size(28.dp))
                                    Column {
                                        Text(localizedText("Import applied to payroll", "આયાત પેરોલમાં લાગુ થઈ ગઈ"), style = PayStripTypography.SectionTitle, color = colors.ink)
                                        Text(localizedText("${snapshot.activePeriod.label} draft totals recalculated automatically.", "${snapshot.activePeriod.label} ડ્રાફ્ટ ગણતરી આપમેળે અપડેટ થઈ."), style = PayStripTypography.Caption, color = colors.muted)
                                    }
                                }
                            }
                            TactileButton(appStr(R.string.import_another_file), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.UploadFile, onClick = {
                                importStep = 0
                                feedbackBanner = null
                            })
                        }
                    }

                    if (snapshot.importBatches.isNotEmpty()) {
                        CrossSectionHeader(appStr(R.string.recent_import_batches))
                        SectionBox {
                            snapshot.importBatches.forEachIndexed { idx, b ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${b.batchId} • ${b.fileName}", style = PayStripTypography.BodyBold, color = colors.ink)
                                        Text(
                                            "${b.acceptedCount} accepted • ${b.warningCount} warn • ${b.rejectedCount} rejected • ${b.uploadedBy}",
                                            style = PayStripTypography.Caption,
                                            color = colors.muted
                                        )
                                    }
                                    HospitalTag(b.uploadedAtLabel, TagTone.READY)
                                }
                            }
                        }
                    }
                }
            }
            }
            FloatingFeedbackBanner(
                banner = feedbackBanner,
                onDismiss = { feedbackBanner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showReviewSheet && selectedEmp != null) {
        ModalBottomSheet(onDismissRequest = { showReviewSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Check this entry", "આ નોંધ તપાસો"), style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow(appStr(R.string.role_employee), "${selectedEmp.fullName} (${selectedEmp.employeeId})", showTopDivider = false)
                    KeyValueRow(appStr(R.string.payable_days), payableDays)
                    KeyValueRow(appStr(R.string.paid_leave_days), paidLeave.ifBlank { "0" })
                    KeyValueRow(appStr(R.string.unpaid_leave_days), unpaidLeave.ifBlank { "0" })
                    KeyValueRow(appStr(R.string.overtime_hours), otHours.ifBlank { "0" })
                    if (extraAllowance.isNotBlank()) KeyValueRow(appStr(R.string.allowances), "₹$extraAllowance")
                    if (extraDeduction.isNotBlank()) KeyValueRow(appStr(R.string.section_deductions), "₹$extraDeduction")
                }
                TactileButton(appStr(R.string.confirm_and_save), leadingIcon = Icons.Rounded.Check, onClick = {
                    viewModel.saveInput(
                        employeeId = selectedEmp.employeeId,
                        payableDays = payableDays,
                        paidLeaveDays = paidLeave,
                        unpaidLeaveDays = unpaidLeave,
                        overtimeHours = otHours,
                        extraAllowance = extraAllowance,
                        extraDeduction = extraDeduction,
                        reasonNote = reasonNote,
                        sourceMethod = InputSourceMethod.MANUAL
                    ) { res ->
                        showReviewSheet = false
                        feedbackBanner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton(appStr(R.string.edit), style = TactileButtonStyle.SECONDARY, onClick = { showReviewSheet = false })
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
                Text(localizedText("Error report", "ભૂલ રિપોર્ટ"), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(errorSheetText, style = PayStripTypography.Body, color = colors.ink)
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { showErrorSheet = false })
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
    val suggested = remember(snapshot.periods) {
        InputValidationEngine.suggestNextPeriodYearMonth(snapshot.periods)
    }
    var selectedYear by remember(suggested) { mutableIntStateOf(suggested.year) }
    var selectedMonth by remember(suggested) { mutableIntStateOf(suggested.monthValue) }
    var prefillAttendance by remember { mutableStateOf(true) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    var created by remember { mutableStateOf(false) }

    val years = remember(suggested) {
        val minY = minOf(2026, suggested.year)
        val maxY = maxOf(2030, suggested.year + 1)
        (minY..maxY).toList()
    }
    val months = remember { Month.entries }
    val langCode = LocalLanguageCode.current
    val locale = remember(langCode) { if (langCode == "gu") Locale("gu", "IN") else Locale.ENGLISH }
    val selectedYm = remember(selectedYear, selectedMonth) { YearMonth.of(selectedYear, selectedMonth) }
    val dateFmt = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }
    val periodId = remember(selectedYear, selectedMonth) { "%04d-%02d".format(selectedYear, selectedMonth) }
    val alreadyExists = remember(snapshot.periods, periodId) { snapshot.periods.any { it.periodId == periodId } }
    val activeStaffCount = remember(snapshot.employees) { snapshot.employees.count { !it.isArchived } }
    val monthDisplay = remember(selectedYm, locale) { selectedYm.month.getDisplayName(TextStyle.FULL, locale) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.new_payroll_run),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (!created) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton(
                        text = if (alreadyExists) appStr(R.string.period_already_exists) else appStr(R.string.create_draft),
                        leadingIcon = Icons.Rounded.Add,
                        enabled = !alreadyExists,
                        onClick = {
                            viewModel.createNewRun(selectedYear, selectedMonth, prefillAttendance) { res ->
                                when (res) {
                                    is ActionResult.Success -> {
                                        created = true
                                        banner = res.message to TagTone.READY
                                    }
                                    is ActionResult.Failure -> banner = res.message to TagTone.BLOCKED
                                }
                            }
                        }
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.weight(1.4f)) {
                    PayStripDropdownField(
                        label = appStr(R.string.month),
                        selectedText = monthDisplay,
                        options = months.map { it.getDisplayName(TextStyle.FULL, locale) },
                        onSelect = { idx ->
                            selectedMonth = months[idx].value
                            banner = null
                            created = false
                        }
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    PayStripDropdownField(
                        label = appStr(R.string.year),
                        selectedText = selectedYear.toString(),
                        options = years.map { it.toString() },
                        onSelect = { idx ->
                            selectedYear = years[idx]
                            banner = null
                            created = false
                        }
                    )
                }
            }

            if (alreadyExists && !created) {
                StatusNoteBanner(
                    appStr(R.string.period_exists_banner, monthDisplay, selectedYear),
                    TagTone.PENDING
                )
            }

            SectionBox {
                KeyValueRow(appStr(R.string.period_starts), selectedYm.atDay(1).format(dateFmt), showTopDivider = false)
                KeyValueRow(appStr(R.string.period_ends), selectedYm.atEndOfMonth().format(dateFmt))
                KeyValueRow(appStr(R.string.calendar_days), appStr(R.string.days_fmt, selectedYm.lengthOfMonth()))
                KeyValueRow(appStr(R.string.input_cutoff), "${snapshot.rules.cutoffDay.coerceIn(1, selectedYm.lengthOfMonth())}th")
                KeyValueRow(appStr(R.string.active_employees), activeStaffCount.toString())
                KeyValueRow(appStr(R.string.rule_policy), snapshot.rules.version)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.line)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(appStr(R.string.prefill_attendance_title), style = PayStripTypography.Body, fontWeight = FontWeight.SemiBold, color = colors.ink)
                        Text(
                            localizedText(
                                "Auto-syncs attendance calendar marks when available, else fills ${selectedYm.lengthOfMonth()} baseline days.",
                                "જો હાજરી કેલેન્ડર નોંધ ઉપલધ હોય તો આપમેળે સિંક થશે, નહીંતર ${selectedYm.lengthOfMonth()} બેઝલાઇન દિવસો ભરાશે."
                            ),
                            style = PayStripTypography.Caption,
                            color = colors.muted
                        )
                    }
                    Switch(checked = prefillAttendance, onCheckedChange = { prefillAttendance = it })
                }
            }

            Text(appStr(R.string.draft_disclaimer), style = PayStripTypography.Body, color = colors.ink)
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
            if (created) TactileButton(appStr(R.string.add_inputs), onClick = onOpenInputs)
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
    onOpenEmployeeDetail: (String) -> Unit,
    onOpenFinalize: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val summary = snapshot.activeSummary
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val activeRolePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.OPERATOR].orEmpty()
    val canInput = Permission.ENTER_MANUAL_INPUTS in activeRolePerms ||
        Permission.IMPORT_FILES in activeRolePerms ||
        Permission.EDIT_ATTENDANCE_INPUTS in activeRolePerms
    val canFinalize = Permission.FINALIZE_LOCK_PAYROLL in activeRolePerms
    var activeTab by remember { mutableIntStateOf(0) }
    val included = remember(summary) { summary.employeeResults.filter { it.readiness == EmployeeReadiness.READY } }
    val maxDept = remember(summary) { summary.departmentTotals.maxOfOrNull { it.netPayable.toFloat() }?.coerceAtLeast(1f) ?: 1f }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.calculation_preview),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (canInput || canFinalize) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canInput) {
                        TactileButton(appStr(R.string.edit_inputs), style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = onOpenInputs)
                    }
                    if (canFinalize) {
                        TactileButton(
                            text = localizedText("Approve & Lock", "મંજૂર અને લોક"),
                            style = if (summary.state == PayrollRunState.FINALIZED_LOCKED) TactileButtonStyle.SECONDARY else TactileButtonStyle.DANGER,
                            leadingIcon = Icons.Rounded.Lock,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenFinalize
                        )
                    }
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
            FilterTabRow(
                titles = listOf("Summary", "${summary.includedCount} employees"),
                selectedIndex = activeTab,
                onSelect = { activeTab = it }
            )

            if (activeTab == 0) {
                ClipboardChartCard(modifier = Modifier.demoTarget("demo_preview_calc")) {
                    Text("Net payable, ${summary.period.label}", style = PayStripTypography.BodyBold, color = colors.ink)
                    Text(MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), style = PayStripTypography.AmountHero, color = colors.ink)
                    Text(
                        "${summary.totalStaffCount} on record, ${summary.includedCount} included, ${summary.pendingCount} pending, ${summary.blockedCount} blocked.",
                        style = PayStripTypography.Body,
                        color = colors.muted
                    )
                }

                SectionBox {
                    KeyValueRow(localizedText("Recurring pay", "નિયમિત પગાર"), MoneyFormatter.formatInr(summary.recurringPayTotal, includePaise), showTopDivider = false)
                    KeyValueRow(localizedText("Overtime this period", "આ સમયગાળાનો ઓવરટાઇમ"), MoneyFormatter.formatInr(summary.overtimeTotal, includePaise))
                    KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(summary.grossEarningsTotal, includePaise))
                    KeyValueRow(appStr(R.string.pf_label), MoneyFormatter.formatInr(summary.pfTotal, includePaise))
                    KeyValueRow(appStr(R.string.pt_label), MoneyFormatter.formatInr(summary.ptTotal, includePaise))
                    KeyValueRow(appStr(R.string.unpaid_leave_days), MoneyFormatter.formatInr(summary.unpaidLeaveTotal, includePaise))
                    KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(summary.totalDeductions, includePaise))
                    KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(summary.netPayableTotal, includePaise))
                }

                val excluded = summary.pendingCount + summary.blockedCount
                if (excluded > 0) {
                    StatusNoteBanner(localizedText("$excluded employees are not in these totals.", "$excluded કર્મચારીઓ આ કુલ રકમમાં સામેલ નથી."), TagTone.PENDING)
                    TactileButton(appStr(R.string.resolve_exceptions), style = TactileButtonStyle.SECONDARY, onClick = onOpenExceptions)
                }

                CrossSectionHeader(appStr(R.string.net_by_department))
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
                                .clickable(role = Role.Button) { onOpenEmployeeDetail(res.employee.employeeId) }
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
    val pendingCorrections = remember(snapshot.attendanceCorrections) {
        snapshot.attendanceCorrections.filter { it.status == AttendanceCorrectionStatus.SUBMITTED }
    }
    var selected by remember { mutableStateOf<EmployeeCalculationResult?>(null) }
    var proposedCorrection by remember { mutableStateOf("") }
    var sheetNote by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    var actionBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.exceptions),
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
            Text("${snapshot.activePeriod.label}. Review flagged employees and incoming staff attendance corrections.", style = PayStripTypography.Body, color = colors.ink)
            if (actionBanner != null) StatusNoteBanner(actionBanner!!.first, actionBanner!!.second)

            if (pendingCorrections.isNotEmpty()) {
                CrossSectionHeader(appStr(R.string.staff_attendance_corrections_fmt, pendingCorrections.size))
                SectionBox {
                    pendingCorrections.forEachIndexed { idx, corr ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${corr.employeeName} (${corr.employeeId}) • ${corr.workDate}", style = PayStripTypography.BodyBold, color = colors.ink)
                            Text("${corr.currentState.localizedLabel()} → ${corr.requestedState.localizedLabel()}: ${corr.reason}", style = PayStripTypography.Caption, color = colors.muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TactileButton(appStr(R.string.accept), modifier = Modifier.weight(1f), onClick = {
                                    viewModel.reviewAttendanceCorrection(corr.id, true, "Verified by Payroll") { res ->
                                        actionBanner = when (res) {
                                            is ActionResult.Success -> res.message to TagTone.READY
                                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                        }
                                    }
                                })
                                TactileButton(appStr(R.string.reject), style = TactileButtonStyle.DANGER, modifier = Modifier.weight(1f), onClick = {
                                    viewModel.reviewAttendanceCorrection(corr.id, false, "Roster log mismatch") { res ->
                                        actionBanner = when (res) {
                                            is ActionResult.Success -> res.message to TagTone.PENDING
                                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                        }
                                    }
                                })
                            }
                        }
                    }
                }
            }

            CrossSectionHeader(appStr(R.string.run_blockers_warnings))
            if (flagged.isEmpty()) {
                StatusNoteBanner(localizedText("All employees are ready for ${snapshot.activePeriod.label}.", "${snapshot.activePeriod.label} માટે બધા કર્મચારીઓ તૈયાર છે."), TagTone.READY)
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
                                res.readiness.localizedLabel(),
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
                    KeyValueRow(appStr(R.string.reason_req).replace(" *", ""), sel.readinessReason, showTopDivider = false)
                    KeyValueRow(appStr(R.string.input_source), sel.exceptionSource ?: appStr(R.string.payroll_inputs))
                    KeyValueRow(localizedText("Current value", "વર્તમાન મૂલ્ય"), localizedText("Missing or unapproved", "ખૂટે છે અથવા અમંજૂર"))
                    KeyValueRow(localizedText("Who can resolve", "કોણ ઉકેલી શકે"), sel.exceptionResolverRole ?: appStr(R.string.role_operator))
                    KeyValueRow(appStr(R.string.audit_reference), "EX-2612", useMonospaceValue = true)
                }
                if (sel.readiness == EmployeeReadiness.BLOCKED) {
                    TactileButton(appStr(R.string.open_staff_record_fix), onClick = {
                        val eid = sel.employee.employeeId
                        selected = null
                        onOpenEmployeeRecord(eid)
                    })
                } else {
                    PayStripTextField(appStr(R.string.proposed_correction), proposedCorrection, { proposedCorrection = it })
                    if (sheetNote != null) StatusNoteBanner(sheetNote!!.first, sheetNote!!.second)
                    TactileButton(appStr(R.string.submit_and_resolve), onClick = {
                        viewModel.resolvePendingException(sel.employee.employeeId, proposedCorrection) { res ->
                            when (res) {
                                is ActionResult.Success -> selected = null
                                is ActionResult.Failure -> sheetNote = res.message to TagTone.BLOCKED
                            }
                        }
                    })
                }
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { selected = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
