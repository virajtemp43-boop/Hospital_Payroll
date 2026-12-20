package com.hospitalpayroll.paystrip.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalLanguageCode
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Phase 2 Upgraded Employee Home: My Pay (Overview / Breakdown / History)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPayHomeScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayslipDetail: (String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenPayslipArchive: () -> Unit,
    onOpenRecognition: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenPayrollInputs: () -> Unit = {},
    onOpenFinalizeLock: () -> Unit = {},
    onOpenPayments: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenExportCenter: () -> Unit = {},
    onOpenAuditLog: () -> Unit = {}
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE

    val emp = snapshot.employees.firstOrNull { it.employeeId == user.staffId }
    val myPayslips = remember(snapshot.allPayslips, user.staffId) {
        snapshot.allPayslips.filter { it.employeeId == user.staffId }
    }
    val myDraftResult = remember(snapshot.activeSummary, user.staffId) {
        snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == user.staffId }
    }
    val latestSlip = myPayslips.firstOrNull()

    var subTab by remember { mutableIntStateOf(0) }
    var selectedPeriodId by remember(myPayslips, snapshot.activePeriod.periodId) {
        mutableStateOf(latestSlip?.periodId ?: snapshot.activePeriod.periodId)
    }

    val selectedSlip = myPayslips.firstOrNull { it.periodId == selectedPeriodId }
    val isShowingPaidSlip = selectedSlip != null
    val periodLabel = selectedSlip?.periodLabel ?: snapshot.activePeriod.label
    val grossAmt = selectedSlip?.grossEarnings ?: myDraftResult?.grossEarnings ?: BigDecimal.ZERO
    val dedAmt = selectedSlip?.totalDeductions ?: myDraftResult?.totalDeductions ?: BigDecimal.ZERO
    val netAmt = selectedSlip?.netPayable ?: myDraftResult?.netPayable ?: BigDecimal.ZERO
    val payableDays = if (selectedSlip != null) {
        val period = snapshot.periods.firstOrNull { it.periodId == selectedSlip.periodId }
        (period?.totalDays ?: 30) - selectedSlip.unpaidLeaveDays
    } else {
        myDraftResult?.input?.payableDays ?: 0
    }
    val otHours = if (selectedSlip != null) {
        (selectedSlip.overtimeEarnings / BigDecimal("300")).toInt()
    } else {
        myDraftResult?.input?.overtimeHours ?: 0
    }
    val paidLeaveDays = myDraftResult?.input?.paidLeaveDays ?: 0
    val unpaidLeaveDays = selectedSlip?.unpaidLeaveDays ?: myDraftResult?.input?.unpaidLeaveDays ?: 0

    var showQuerySheet by remember { mutableStateOf(false) }
    var queryIssueIdx by remember { mutableIntStateOf(0) }
    var queryNote by remember { mutableStateOf("") }
    var queryBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val unreadNotices = remember(snapshot, user.staffId) {
        snapshot.noticesForCurrentUser().filter { !it.isRead }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.nav_my_pay),
            unreadNoticeCount = unreadNotices.size,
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
            // Period switcher strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val draftSuffix = appStr(R.string.run_draft)
                val periodChoices = buildList {
                    if (myDraftResult != null && myPayslips.none { it.periodId == snapshot.activePeriod.periodId }) {
                        add(snapshot.activePeriod.periodId to "${snapshot.activePeriod.label} ($draftSuffix)")
                    }
                    myPayslips.forEach { add(it.periodId to it.periodLabel) }
                }
                periodChoices.forEach { (pid, label) ->
                    FilterChip(
                        selected = selectedPeriodId == pid,
                        onClick = { selectedPeriodId = pid },
                        label = { Text(label.locDigits(), maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary
                        )
                    )
                }
            }

            if (queryBanner != null) {
                StatusNoteBanner(queryBanner!!.first, queryBanner!!.second)
            }

            ClipboardChartCard(modifier = Modifier.demoTarget("demo_employee_pay")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$periodLabel • ${emp?.department?.localizedLabel() ?: emp?.displayDepartmentName ?: localizedText("Hospital Staff", "હોસ્પિટલ સ્ટાફ")}",
                        style = PayStripTypography.Caption,
                        color = colors.muted
                    )
                    HospitalTag(
                        text = selectedSlip?.paymentStatus?.localizedLabel() ?: myDraftResult?.readiness?.localizedLabel() ?: appStr(R.string.run_draft),
                        tone = when (selectedSlip?.paymentStatus) {
                            PayslipPaymentStatus.PAID -> TagTone.READY
                            PayslipPaymentStatus.NOT_PAID -> TagTone.PENDING
                            null -> when (myDraftResult?.readiness) {
                                EmployeeReadiness.READY -> TagTone.READY
                                EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                                else -> TagTone.PENDING
                            }
                            else -> TagTone.PENDING
                        }
                    )
                }
                Text(
                    text = MoneyFormatter.formatInr(netAmt, includePaise).locDigits(),
                    style = PayStripTypography.AmountHero,
                    color = colors.ink
                )
                Text(
                    text = if (isShowingPaidSlip) {
                        localizedText(
                            "Net paid to ${emp?.maskedBankAccount ?: "bank account"} • ${selectedSlip?.paidDateLabel ?: "Finalized"}",
                            "${emp?.maskedBankAccount ?: "બેંક ખાતા"} માં ચૂકવાયેલ ચોખ્ખો પગાર • ${selectedSlip?.paidDateLabel ?: "ફાઇનલ"}"
                        )
                    } else {
                        localizedText(
                            "Draft take-home estimate • ${emp?.maskedBankAccount ?: "Bank on file"}",
                            "ડ્રાફ્ટ અંદાજિત પગાર • ${emp?.maskedBankAccount ?: "રેકોર્ડ પર બેંક"}"
                        )
                    },
                    style = PayStripTypography.Caption,
                    color = colors.muted
                )
            }

            FilterTabRow(
                titles = listOf(
                    localizedText("Overview", "ઝાંખી"),
                    localizedText("Breakdown", "વિગતવાર"),
                    localizedText("History", "ઇતિહાસ")
                ),
                selectedIndex = subTab,
                onSelect = { subTab = it }
            )

            when (subTab) {
                0 -> {
                    CrossSectionHeader(appStr(R.string.period_at_glance))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MyPayStatTile(appStr(R.string.payable_days), "$payableDays d", "${snapshot.periods.firstOrNull { it.periodId == selectedPeriodId }?.totalDays ?: 30} ${appStr(R.string.calendar_days).lowercase()}", Modifier.weight(1f))
                        MyPayStatTile(localizedText("Overtime", "ઓવરટાઇમ"), "$otHours hrs", MoneyFormatter.formatInr(selectedSlip?.overtimeEarnings ?: myDraftResult?.overtimeEarnings ?: BigDecimal.ZERO, includePaise), Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MyPayStatTile(localizedText("Paid / Unpaid leave", "પગારી / બિન-પગારી રજા"), "$paidLeaveDays / $unpaidLeaveDays d", localizedText("Recorded attendance", "નોંધાયેલ હાજરી"), Modifier.weight(1f))
                        MyPayStatTile(appStr(R.string.total_deductions), MoneyFormatter.formatInr(dedAmt, includePaise), "${appStr(R.string.gross_earnings)} ${MoneyFormatter.formatInr(grossAmt, includePaise)}", Modifier.weight(1f))
                    }

                    CrossSectionHeader(appStr(R.string.quick_tools))
                    SectionBox {
                        QuickActionNavRow(Icons.Rounded.CalendarMonth, appStr(R.string.attendance_calendar), localizedText("View daily marks & submit correction", "દૈનિક હાજરી જુઓ અને સુધારો મોકલો"), onClick = onOpenCalendar)
                        HorizontalDivider(color = colors.line)
                        QuickActionNavRow(Icons.Rounded.ReceiptLong, appStr(R.string.open_printable_payslip), localizedText("View receipt breakdown & export PDF", "રસીદ વિગત જુઓ અને PDF બનાવો"), onClick = {
                            if (selectedSlip != null) onOpenPayslipDetail(selectedSlip.id) else onOpenPayslipArchive()
                        })
                        HorizontalDivider(color = colors.line)
                        QuickActionNavRow(Icons.Rounded.HelpOutline, localizedText("Raise a pay query", "પગાર પ્રશ્ન પૂછો"), localizedText("Ask payroll about OT, leave, or deductions", "ઓવરટાઇમ, રજા કે કપાત વિશે પૂછો"), onClick = { showQuerySheet = true })
                        HorizontalDivider(color = colors.line)
                        QuickActionNavRow(Icons.Rounded.WorkspacePremium, appStr(R.string.appreciation_recognition), localizedText("Non-monetary hospital awards (separate from pay)", "બિન-નાણાકીય હોસ્પિટલ સન્માન"), onClick = onOpenRecognition)
                        HorizontalDivider(color = colors.line)
                        QuickActionNavRow(Icons.Rounded.Badge, localizedText("Staff ID badge & QR", "સ્ટાફ ID બેજ અને QR"), "${user.barcodeCode} • ${appStr(R.string.edit_photo)}", onClick = onOpenAccount)
                    }

                    val myRecentQueries = snapshot.payQuestions.filter { it.employeeId == user.staffId }
                    if (myRecentQueries.isNotEmpty()) {
                        CrossSectionHeader(appStr(R.string.my_payroll_queries))
                        SectionBox {
                            myRecentQueries.take(3).forEachIndexed { i, q ->
                                if (i > 0) HorizontalDivider(color = colors.line)
                                Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${q.issueTitle} (${q.periodLabel})", style = PayStripTypography.BodyBold, color = colors.ink)
                                        HospitalTag(if (q.answered) localizedText("Answered", "જવાબ અપાયો") else localizedText("Open", "ખુલ્લું"), if (q.answered) TagTone.READY else TagTone.PENDING)
                                    }
                                    Text(q.explanation, style = PayStripTypography.Caption, color = colors.muted)
                                    if (!q.reply.isNullOrBlank()) {
                                        Text("${localizedText("Payroll reply", "પેરોલ જવાબ")}: ${q.reply}", style = PayStripTypography.Caption, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    if (unreadNotices.isNotEmpty()) {
                        val topNotice = unreadNotices.first()
                        StatusNoteBanner(
                            text = "${appStr(R.string.notices)}: ${topNotice.title} — ${topNotice.subtitle}",
                            tone = if (topNotice.priority == NoticePriority.URGENT) TagTone.BLOCKED else TagTone.PENDING
                        )
                    }

                    val activePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.EMPLOYEE].orEmpty()
                    val hasGrantedExtraTools = Permission.ENTER_MANUAL_INPUTS in activePerms ||
                        Permission.IMPORT_FILES in activePerms ||
                        Permission.FINALIZE_LOCK_PAYROLL in activePerms ||
                        Permission.RECORD_PAYMENTS in activePerms ||
                        Permission.VIEW_REPORTS in activePerms ||
                        Permission.EXPORT_RECORDS in activePerms ||
                        Permission.VIEW_AUDIT_LOG in activePerms
                    if (hasGrantedExtraTools) {
                        CrossSectionHeader(localizedText("Granted role access", "આપેલ વધારાની પરવાનગીઓ"))
                        SectionBox {
                            var extraFirst = true
                            if (Permission.ENTER_MANUAL_INPUTS in activePerms || Permission.IMPORT_FILES in activePerms) {
                                QuickActionNavRow(Icons.Rounded.EditNote, appStr(R.string.payroll_inputs), localizedText("Edit days & CSV import", "દિવસો અને CSV આયાત"), onClick = onOpenPayrollInputs)
                                extraFirst = false
                            }
                            if (Permission.FINALIZE_LOCK_PAYROLL in activePerms) {
                                if (!extraFirst) HorizontalDivider(color = colors.line)
                                QuickActionNavRow(Icons.Rounded.Lock, localizedText("Approve & lock payroll", "પેરોલ મંજૂર અને લોક કરો"), snapshot.activePeriod.label, onClick = onOpenFinalizeLock)
                                extraFirst = false
                            }
                            if (Permission.RECORD_PAYMENTS in activePerms) {
                                if (!extraFirst) HorizontalDivider(color = colors.line)
                                QuickActionNavRow(Icons.Rounded.Payments, appStr(R.string.payments), localizedText("Record & lock PAID batches", "ચુકવણી બેચ નોંધો"), onClick = onOpenPayments)
                                extraFirst = false
                            }
                            if (Permission.VIEW_REPORTS in activePerms) {
                                if (!extraFirst) HorizontalDivider(color = colors.line)
                                QuickActionNavRow(Icons.Rounded.BarChart, appStr(R.string.nav_reports), localizedText("View payroll charts", "પેરોલ ચાર્ટ જુઓ"), onClick = onOpenReports)
                                extraFirst = false
                            }
                            if (Permission.EXPORT_RECORDS in activePerms) {
                                if (!extraFirst) HorizontalDivider(color = colors.line)
                                QuickActionNavRow(Icons.Rounded.TableView, appStr(R.string.export_center), localizedText("CSV, XLSX & PDF exports", "CSV, XLSX અને PDF નિકાસ"), onClick = onOpenExportCenter)
                                extraFirst = false
                            }
                            if (Permission.VIEW_AUDIT_LOG in activePerms) {
                                if (!extraFirst) HorizontalDivider(color = colors.line)
                                QuickActionNavRow(Icons.Rounded.History, appStr(R.string.audit_log), localizedText("View audit trail", "ઓડિટ લોગ જુઓ"), onClick = onOpenAuditLog)
                            }
                        }
                    }
                }

                1 -> {
                    CrossSectionHeader(appStr(R.string.section_earnings))
                    SectionBox {
                        val basic = selectedSlip?.basicSalary ?: emp?.basicSalary ?: BigDecimal.ZERO
                        val allow = selectedSlip?.allowances ?: emp?.allowances ?: BigDecimal.ZERO
                        val otPay = selectedSlip?.overtimeEarnings ?: myDraftResult?.overtimeEarnings ?: BigDecimal.ZERO
                        val arrearsPay = selectedSlip?.arrearsEarnings ?: myDraftResult?.arrearsEarnings ?: BigDecimal.ZERO
                        KeyValueRow(appStr(R.string.basic_salary), MoneyFormatter.formatInr(basic, includePaise), showTopDivider = false)
                        KeyValueRow(appStr(R.string.hospital_allowances), MoneyFormatter.formatInr(allow, includePaise))
                        KeyValueRow(appStr(R.string.overtime_pay_fmt, otHours), MoneyFormatter.formatInr(otPay, includePaise))
                        KeyValueRow(appStr(R.string.approved_arrears), MoneyFormatter.formatInr(arrearsPay, includePaise))
                        KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(grossAmt, includePaise), valueColor = colors.primary)
                    }

                    CrossSectionHeader(appStr(R.string.section_deductions))
                    SectionBox {
                        val pf = selectedSlip?.pfDeduction ?: myDraftResult?.pfDeduction ?: BigDecimal.ZERO
                        val pt = selectedSlip?.ptDeduction ?: myDraftResult?.ptDeduction ?: BigDecimal.ZERO
                        val ulDed = selectedSlip?.unpaidLeaveDeduction ?: myDraftResult?.unpaidLeaveDeduction ?: BigDecimal.ZERO
                        val other = selectedSlip?.otherDeduction ?: myDraftResult?.otherDeduction ?: BigDecimal.ZERO
                        KeyValueRow(appStr(R.string.pf_label), MoneyFormatter.formatInr(pf, includePaise), showTopDivider = false)
                        KeyValueRow(appStr(R.string.pt_label), MoneyFormatter.formatInr(pt, includePaise))
                        KeyValueRow(appStr(R.string.unpaid_leave_fmt, unpaidLeaveDays), MoneyFormatter.formatInr(ulDed, includePaise))
                        KeyValueRow(appStr(R.string.other_deductions), MoneyFormatter.formatInr(other, includePaise))
                        KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(dedAmt, includePaise), valueColor = colors.red)
                    }

                    SectionBox {
                        KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(netAmt, includePaise), showTopDivider = false, valueColor = colors.primary)
                        KeyValueRow(appStr(R.string.policy_version), selectedSlip?.policyVersion ?: snapshot.rules.version)
                        KeyValueRow(appStr(R.string.audit_bank_ref), selectedSlip?.paymentReference ?: selectedSlip?.auditRef ?: snapshot.activeRun.runId)
                    }

                    if (selectedSlip != null) {
                        TactileButton(appStr(R.string.open_printable_payslip), leadingIcon = Icons.Rounded.PictureAsPdf, onClick = {
                            onOpenPayslipDetail(selectedSlip.id)
                        })
                    }
                }

                2 -> {
                    val hasActiveIssued = myPayslips.any { it.periodId == snapshot.activePeriod.periodId }
                    if (myDraftResult != null && !hasActiveIssued) {
                        CrossSectionHeader(localizedText("Current period paystrip", "ચાલુ મહિનાની પેસ્લિપ"))
                        SectionBox {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) {
                                        selectedPeriodId = snapshot.activePeriod.periodId
                                        subTab = 1
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snapshot.activePeriod.label, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text(
                                        "${snapshot.activeRun.state.localizedLabel()} • ${myDraftResult.readiness.localizedLabel()}",
                                        style = PayStripTypography.Caption,
                                        color = colors.muted
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(MoneyFormatter.formatInr(myDraftResult.netPayable, includePaise).locDigits(), style = PayStripTypography.BodyBold, color = colors.primary)
                                    HospitalTag(snapshot.activeRun.state.localizedLabel(), if (snapshot.activeRun.state == PayrollRunState.CALCULATED) TagTone.READY else TagTone.PENDING)
                                }
                            }
                        }
                    }

                    CrossSectionHeader(appStr(R.string.issued_payslips))
                    if (myPayslips.isEmpty()) {
                        StatusNoteBanner(localizedText("No finalized payslips issued yet for ${user.fullName}.", "${user.fullName} માટે હજુ કોઈ ફાઇનલ પેસ્લિપ જારી થઈ નથી."), TagTone.PENDING)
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
                                        Text(slip.paidDateLabel?.let { "${localizedText("Paid", "ચૂકવાયેલ")} $it" } ?: slip.paymentStatus.localizedLabel(), style = PayStripTypography.Caption, color = colors.muted)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(MoneyFormatter.formatInr(slip.netPayable, includePaise).locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
                                        HospitalTag(slip.paymentStatus.localizedLabel(), if (slip.paymentStatus == PayslipPaymentStatus.PAID) TagTone.READY else TagTone.PENDING)
                                    }
                                }
                            }
                        }
                        TactileButton(appStr(R.string.view_payslip_archive_ytd), style = TactileButtonStyle.SECONDARY, onClick = onOpenPayslipArchive)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            HospitalSceneBanner()
        }
    }

    if (showQuerySheet) {
        val issues = listOf("Missing overtime", "Incorrect unpaid leave", "Tax / deduction question", "Other payroll issue")
        var sheetError by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showQuerySheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Raise a pay query", "પગાર પ્રશ્ન મોકલો"), style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripDropdownField(appStr(R.string.issue_category), issues[queryIssueIdx], issues) { queryIssueIdx = it }
                PayStripTextField(appStr(R.string.describe_issue_req), queryNote, { queryNote = it; sheetError = null }, singleLine = false, placeholder = "e.g. 6 hrs overtime on 12 Dec ward shift missing")
                if (sheetError != null) StatusNoteBanner(sheetError!!, TagTone.BLOCKED)
                TactileButton(appStr(R.string.send_to_payroll), leadingIcon = Icons.Rounded.Send, onClick = {
                    viewModel.submitPayQuestion(periodLabel, issues[queryIssueIdx], queryNote) { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                showQuerySheet = false
                                queryNote = ""
                                queryBanner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> sheetError = res.message
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showQuerySheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun MyPayStatTile(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title.locDigits(), style = PayStripTypography.Caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value.locDigits(), style = PayStripTypography.AmountLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle.locDigits(), style = PayStripTypography.Caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickActionNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = LocalPayStripColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = PayStripTypography.BodyBold, color = colors.ink)
            Text(subtitle, style = PayStripTypography.Caption, color = colors.muted)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
    }
}

/**
 * Phase 2 Attendance Calendar Screen with daily states, "Not recorded" integrity,
 * and correction request submission / payroll verification.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceCalendarScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val canReviewCorrections = RolePermissionPolicy.hasPermission(user, Permission.REVIEW_CORRECTION_REQUESTS)

    val monthChoices = remember(snapshot.periods) {
        listOf(
            "2026-10" to "October 2026",
            "2026-11" to "November 2026",
            "2026-12" to "December 2026"
        )
    }
    var selectedPeriodId by remember { mutableStateOf("2026-12") }
    val monthStart = remember(selectedPeriodId) {
        when (selectedPeriodId) {
            "2026-10" -> LocalDate.of(2026, 10, 1)
            "2026-11" -> LocalDate.of(2026, 11, 1)
            else -> LocalDate.of(2026, 12, 1)
        }
    }
    val daysInMonth = monthStart.lengthOfMonth()

    val myDaysByDate = remember(snapshot.attendanceDays, user.staffId, selectedPeriodId) {
        snapshot.attendanceDays
            .filter { it.employeeId == user.staffId && it.periodId == selectedPeriodId }
            .associateBy { it.workDate }
    }

    var selectedDate by remember(selectedPeriodId) { mutableStateOf(monthStart.withDayOfMonth(1)) }
    val selectedDayRecord = myDaysByDate[selectedDate]
    val selectedState = selectedDayRecord?.state ?: AttendanceDayState.NOT_RECORDED

    var showCorrectionSheet by remember { mutableStateOf(false) }
    val reqStates = listOf(AttendanceDayState.PRESENT, AttendanceDayState.PAID_LEAVE, AttendanceDayState.HALF_DAY, AttendanceDayState.PUBLIC_HOLIDAY)
    var reqStateIdx by remember { mutableIntStateOf(0) }
    var reqReason by remember { mutableStateOf("") }
    var feedbackBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    // Count stats directly from stored day records (missing days stay NOT_RECORDED, never ABSENT)
    val allMonthDates = remember(monthStart, daysInMonth) {
        (1..daysInMonth).map { monthStart.withDayOfMonth(it) }
    }
    val presentCount = allMonthDates.count { myDaysByDate[it]?.state == AttendanceDayState.PRESENT }
    val paidLeaveCount = allMonthDates.count { myDaysByDate[it]?.state == AttendanceDayState.PAID_LEAVE }
    val unpaidLeaveCount = allMonthDates.count { myDaysByDate[it]?.state == AttendanceDayState.UNPAID_LEAVE }
    val notRecordedCount = allMonthDates.count { (myDaysByDate[it]?.state ?: AttendanceDayState.NOT_RECORDED) == AttendanceDayState.NOT_RECORDED }

    val myCorrections = remember(snapshot.attendanceCorrections, user.staffId) {
        snapshot.attendanceCorrections.filter { it.employeeId == user.staffId }
    }
    val teamPendingCorrections = remember(snapshot.attendanceCorrections, canReviewCorrections) {
        if (canReviewCorrections) snapshot.attendanceCorrections.filter { it.status == AttendanceCorrectionStatus.SUBMITTED }
        else emptyList()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.attendance_calendar),
            unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
            showBack = showBack,
            onBack = onBack,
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                monthChoices.forEach { (pid, label) ->
                    FilterChip(
                        selected = selectedPeriodId == pid,
                        onClick = { selectedPeriodId = pid },
                        label = { Text(label.substringBefore(" "), maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary
                        )
                    )
                }
            }

            if (feedbackBanner != null) {
                StatusNoteBanner(feedbackBanner!!.first, feedbackBanner!!.second)
            }

            // Summary counters
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CalendarStatPill("Present", presentCount.toString(), colors.greenBg, colors.green, Modifier.weight(1f))
                CalendarStatPill("Paid leave", paidLeaveCount.toString(), Color(0xFFE0F2FE), Color(0xFF0369A1), Modifier.weight(1f))
                CalendarStatPill("Unpaid", unpaidLeaveCount.toString(), colors.redBg, colors.red, Modifier.weight(1f))
                CalendarStatPill("Unrec ?", notRecordedCount.toString(), colors.amberBg, colors.amber, Modifier.weight(1f))
            }

            // Calendar Grid Card (Mon - Sun)
            SectionBox {
                Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                            Text(
                                text = d,
                                style = PayStripTypography.Caption,
                                fontWeight = FontWeight.Bold,
                                color = colors.muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val leadingEmpty = (monthStart.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
                    val totalCells = leadingEmpty + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0 until 7) {
                                val cellIdx = r * 7 + c
                                val dayNum = cellIdx - leadingEmpty + 1
                                if (dayNum < 1 || dayNum > daysInMonth) {
                                    Spacer(Modifier.weight(1f).height(46.dp))
                                } else {
                                    val date = monthStart.withDayOfMonth(dayNum)
                                    val st = myDaysByDate[date]?.state ?: AttendanceDayState.NOT_RECORDED
                                    val isSelected = selectedDate == date
                                    val (cellBg, cellFg) = dayCellStyle(st, colors)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { selectedDate = date }
                                            .semantics {
                                                contentDescription = "${date.dayOfMonth} ${monthStart.month.name}, ${st.displayName}"
                                            },
                                        shape = RoundedCornerShape(8.dp),
                                        color = cellBg,
                                        border = if (isSelected) BorderStroke(2.dp, colors.primary) else BorderStroke(0.5.dp, colors.line)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = dayNum.toString().locDigits(),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.ink
                                            )
                                            Text(
                                                text = st.shortMark,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = cellFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected Day Inspector
            CrossSectionHeader(appStr(R.string.selected_day_fmt, selectedDate.format(DateTimeFormatter.ofPattern("d MMM yyyy"))))
            SectionBox {
                KeyValueRow(appStr(R.string.attendance_status), "${selectedState.localizedLabel()} (${selectedState.shortMark})", showTopDivider = false)
                KeyValueRow(appStr(R.string.input_source), selectedDayRecord?.sourceMethod?.displayName ?: localizedText("Not synced yet", "હજુ સિંક થયું નથી"))
                KeyValueRow(
                    localizedText("Verification", "ચકાસણી"),
                    when {
                        selectedState == AttendanceDayState.NOT_RECORDED -> localizedText("Pending attendance entry", "હાજરી નોંધ બાકી")
                        selectedDayRecord?.verified == true -> localizedText("Verified (${selectedDayRecord.updatedBy})", "ચકાસાયેલ (${selectedDayRecord.updatedBy})")
                        else -> localizedText("Updated by ${selectedDayRecord?.updatedBy ?: "Payroll"}", "${selectedDayRecord?.updatedBy ?: "પેરોલ"} દ્વારા અપડેટ")
                    }
                )
            }

            TactileButton(
                text = localizedText(
                    "Request attendance correction for ${selectedDate.dayOfMonth} ${selectedDate.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}",
                    "${selectedDate.dayOfMonth} તારીખ માટે હાજરી સુધારાની વિનંતી કરો"
                ),
                leadingIcon = Icons.Rounded.EditCalendar,
                style = TactileButtonStyle.SECONDARY,
                onClick = { showCorrectionSheet = true }
            )

            // Legend
            SectionBox {
                Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(localizedText("Legend & data rule", "સંકેત સૂચિ અને નિયમ"), style = PayStripTypography.BodyBold, color = colors.ink)
                    Text(
                        localizedText(
                            "✓ Present • PL Paid leave • UL Unpaid leave • WO Weekly off • PH Public holiday • ? Not recorded (never treated as Absent automatically).",
                            "✓ હાજર • PL પગારી રજા • UL બિન-પગારી રજા • WO સાપ્તાહિક રજા • PH જાહેર રજા • ? નોંધાયેલ નથી."
                        ),
                        style = PayStripTypography.Caption,
                        color = colors.muted
                    )
                }
            }

            if (myCorrections.isNotEmpty()) {
                CrossSectionHeader(appStr(R.string.my_correction_requests))
                SectionBox {
                    myCorrections.forEachIndexed { idx, corr ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${corr.workDate} -> ${corr.requestedState.localizedLabel()}", style = PayStripTypography.BodyBold, color = colors.ink)
                                val tone = when (corr.status) {
                                    AttendanceCorrectionStatus.ACCEPTED -> TagTone.READY
                                    AttendanceCorrectionStatus.REJECTED -> TagTone.BLOCKED
                                    else -> TagTone.PENDING
                                }
                                HospitalTag(corr.status.displayName, tone)
                            }
                            Text(corr.reason, style = PayStripTypography.Caption, color = colors.muted)
                            if (!corr.reviewerNote.isNullOrBlank()) {
                                Text("${localizedText("Reviewer", "સમીક્ષક")} (${corr.reviewerName ?: "Payroll"}): ${corr.reviewerNote}", style = PayStripTypography.Caption, color = colors.primary)
                            }
                        }
                    }
                }
            }

            if (teamPendingCorrections.isNotEmpty()) {
                CrossSectionHeader(appStr(R.string.team_corrections_review))
                SectionBox {
                    teamPendingCorrections.forEachIndexed { idx, corr ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${corr.employeeName} (${corr.employeeId}) • ${corr.workDate}", style = PayStripTypography.BodyBold, color = colors.ink)
                            Text("${corr.currentState.localizedLabel()} -> ${corr.requestedState.localizedLabel()}: ${corr.reason}", style = PayStripTypography.Caption, color = colors.muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TactileButton(appStr(R.string.accept), modifier = Modifier.weight(1f), onClick = {
                                    viewModel.reviewAttendanceCorrection(corr.id, true, "Verified by ${user.fullName}") { res ->
                                        feedbackBanner = (if (res is ActionResult.Success) res.message else (res as ActionResult.Failure).message) to
                                            (if (res is ActionResult.Success) TagTone.READY else TagTone.BLOCKED)
                                    }
                                })
                                TactileButton(appStr(R.string.reject), style = TactileButtonStyle.DANGER, modifier = Modifier.weight(1f), onClick = {
                                    viewModel.reviewAttendanceCorrection(corr.id, false, "Roster check required") { res ->
                                        feedbackBanner = (if (res is ActionResult.Success) res.message else (res as ActionResult.Failure).message) to TagTone.PENDING
                                    }
                                })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCorrectionSheet) {
        var sheetErr by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showCorrectionSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${localizedText("Correction for", "સુધારો")} $selectedDate", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("${localizedText("Current state", "વર્તમાન સ્થિતિ")}: ${selectedState.localizedLabel()}", style = PayStripTypography.Body, color = colors.muted)
                PayStripDropdownField(appStr(R.string.requested_status), reqStates[reqStateIdx].localizedLabel(), reqStates.map { it.localizedLabel() }) { reqStateIdx = it }
                PayStripTextField(appStr(R.string.reason_req), reqReason, { reqReason = it; sheetErr = null }, singleLine = false, placeholder = "e.g. Attended shift, biometric sync pending")
                if (sheetErr != null) StatusNoteBanner(sheetErr!!, TagTone.BLOCKED)
                TactileButton(appStr(R.string.submit_correction), onClick = {
                    viewModel.submitAttendanceCorrection(selectedDate, reqStates[reqStateIdx], reqReason) { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                showCorrectionSheet = false
                                reqReason = ""
                                feedbackBanner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> sheetErr = res.message
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showCorrectionSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun CalendarStatPill(label: String, count: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = bg) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(count.locDigits(), style = PayStripTypography.BodyBold, color = fg)
            Text(label.locDigits(), fontSize = 11.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun dayCellStyle(
    state: AttendanceDayState,
    colors: com.hospitalpayroll.paystrip.ui.theme.PayStripColors
): Pair<Color, Color> = when (state) {
    AttendanceDayState.PRESENT -> colors.greenBg to colors.green
    AttendanceDayState.ABSENT, AttendanceDayState.UNPAID_LEAVE -> colors.redBg to colors.red
    AttendanceDayState.PAID_LEAVE -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
    AttendanceDayState.HALF_DAY, AttendanceDayState.PUBLIC_HOLIDAY -> Color(0xFFEDE9FE) to Color(0xFF5B21B6)
    AttendanceDayState.WEEKLY_OFF -> colors.background to colors.muted
    AttendanceDayState.NOT_RECORDED -> colors.amberBg to colors.amber
}

/**
 * Phase 2 Dedicated Payslip Archive Screen (with Year filter + YTD totals + Share/PDF launch)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayslipHistoryScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayslipDetail: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val user = snapshot.currentUser ?: return
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var yearTab by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var showDraftSheet by remember { mutableStateOf(false) }

    val availableYears = remember(snapshot.allPayslips, snapshot.periods, user.staffId) {
        (snapshot.allPayslips.filter { it.employeeId == user.staffId }.map { it.periodId.take(4) } +
            snapshot.periods.map { it.periodId.take(4) })
            .filter { it.length == 4 }
            .distinct()
            .sortedDescending()
    }
    val langCode = LocalLanguageCode.current
    val yearTabLabels = remember(availableYears, langCode) {
        listOf(if (langCode == "gu") "બધા" else "All") + availableYears
    }
    val selectedYear = if (yearTab == 0 || yearTab > availableYears.size) null else availableYears[yearTab - 1]

    val mySlips = remember(snapshot.allPayslips, user.staffId, selectedYear) {
        snapshot.allPayslips
            .filter { it.employeeId == user.staffId && (selectedYear == null || it.periodId.startsWith(selectedYear)) }
            .sortedByDescending { it.periodId }
    }
    val myActiveDraft = remember(snapshot.activeSummary, mySlips, user.staffId, selectedYear, snapshot.activePeriod) {
        val matchesYear = selectedYear == null || snapshot.activePeriod.periodId.startsWith(selectedYear)
        val alreadyIssued = mySlips.any { it.periodId == snapshot.activePeriod.periodId }
        if (matchesYear && !alreadyIssued) {
            snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == user.staffId }
        } else null
    }
    val ytdGross = mySlips.fold(BigDecimal.ZERO) { a, b -> a.add(b.grossEarnings) }
    val ytdNet = mySlips.fold(BigDecimal.ZERO) { a, b -> a.add(b.netPayable) }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.payslip_history),
            unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
            showBack = showBack,
            onBack = onBack,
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
            FilterTabRow(yearTabLabels, yearTab.coerceIn(0, yearTabLabels.lastIndex)) { yearTab = it }

            SectionBox {
                val periodTag = selectedYear ?: localizedText("All Years", "બધા વર્ષ")
                KeyValueRow(appStr(R.string.ytd_gross_fmt, periodTag), MoneyFormatter.formatInr(ytdGross, includePaise), showTopDivider = false)
                KeyValueRow(appStr(R.string.ytd_net_received), MoneyFormatter.formatInr(ytdNet, includePaise), valueColor = colors.primary)
                KeyValueRow(appStr(R.string.issued_payslips), "${mySlips.size}")
            }

            if (feedback != null) StatusNoteBanner(feedback!!, TagTone.READY)

            if (myActiveDraft != null) {
                CrossSectionHeader(localizedText("Current period paystrip (Draft)", "ચાલુ મહિનાની પેસ્લિપ (ડ્રાફ્ટ)"))
                SectionBox {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { showDraftSheet = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(snapshot.activePeriod.label, style = PayStripTypography.BodyBold, color = colors.ink)
                            Text(
                                "${snapshot.activeRun.state.localizedLabel()} • ${myActiveDraft.readiness.localizedLabel()} (${myActiveDraft.input?.payableDays ?: 0}/${snapshot.activePeriod.totalDays} ${localizedText("days", "દિવસ")})",
                                style = PayStripTypography.Caption,
                                color = colors.muted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(MoneyFormatter.formatInr(myActiveDraft.netPayable, includePaise).locDigits(), style = PayStripTypography.BodyBold, color = colors.primary)
                            HospitalTag(
                                snapshot.activeRun.state.localizedLabel(),
                                if (snapshot.activeRun.state == PayrollRunState.CALCULATED) TagTone.READY else TagTone.PENDING
                            )
                        }
                    }
                }
            }

            CrossSectionHeader(appStr(R.string.issued_payslips))
            if (mySlips.isEmpty()) {
                StatusNoteBanner(
                    localizedText(
                        "No finalized payslips issued in ${selectedYear ?: "recorded periods"} for ${user.fullName}.",
                        "${user.fullName} માટે ${selectedYear ?: "પસંદ કરેલ અવધિ"} માં હજુ કોઈ ફાઇનલ પેસ્લિપ નથી."
                    ),
                    TagTone.PENDING
                )
            } else {
                SectionBox {
                    mySlips.forEachIndexed { idx, slip ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onOpenPayslipDetail(slip.id) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(slip.periodLabel.locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(
                                    (slip.paidDateLabel?.let { "${localizedText("Paid", "ચૂકવાયેલ")} $it • ${localizedText("Ref", "સંદર્ભ")} ${slip.paymentReference ?: "-"}" }
                                        ?: slip.paymentStatus.localizedLabel()).locDigits(),
                                    style = PayStripTypography.Caption,
                                    color = colors.muted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(MoneyFormatter.formatInr(slip.netPayable, includePaise).locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HospitalTag(
                                        slip.paymentStatus.localizedLabel(),
                                        if (slip.paymentStatus == PayslipPaymentStatus.PAID) TagTone.READY else TagTone.PENDING
                                    )
                                    TextButton(onClick = {
                                        viewModel.exportPayslipPdf(context, slip, share = false) { feedback = it }
                                    }) {
                                        Text("PDF", fontWeight = FontWeight.Bold, color = colors.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDraftSheet && myActiveDraft != null) {
        ModalBottomSheet(onDismissRequest = { showDraftSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${snapshot.activePeriod.label} (${snapshot.activeRun.state.localizedLabel()})", style = PayStripTypography.PageTitle, color = colors.ink)
                StatusNoteBanner(myActiveDraft.readinessReason, if (myActiveDraft.readiness == EmployeeReadiness.READY) TagTone.READY else TagTone.PENDING)
                SectionBox {
                    KeyValueRow(appStr(R.string.gross_earnings), MoneyFormatter.formatInr(myActiveDraft.grossEarnings, includePaise), showTopDivider = false)
                    KeyValueRow(appStr(R.string.total_deductions), MoneyFormatter.formatInr(myActiveDraft.totalDeductions, includePaise), valueColor = colors.red)
                    KeyValueRow(appStr(R.string.net_payable), MoneyFormatter.formatInr(myActiveDraft.netPayable, includePaise), valueColor = colors.primary)
                }
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { showDraftSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Phase 2 Recognition & Appreciation Screen (Strictly non-pay, non-ranking)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecognitionScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val canNominate = RolePermissionPolicy.hasPermission(user, Permission.MANAGE_RECOGNITION)

    var filterTab by remember { mutableIntStateOf(0) } // 0 = Hospital Wall, 1 = My Awards
    var deptFilter by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var disputeTarget by remember { mutableStateOf<RecognitionRecord?>(null) }
    var disputeReason by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val empById = remember(snapshot.employees) { snapshot.employees.associateBy { it.employeeId } }
    val activeEmployees = remember(snapshot.employees) { snapshot.employees.filter { !it.isArchived } }
    var recipIdx by remember { mutableIntStateOf(0) }
    var recCategory by remember { mutableStateOf("Patient care") }
    var recCitation by remember { mutableStateOf("") }

    val deptOptions = remember(snapshot.recognitions) {
        listOf("All") + snapshot.recognitions.map { it.departmentName }.distinct().sorted()
    }

    val visibleRecords = remember(snapshot.recognitions, filterTab, deptFilter, user.staffId) {
        snapshot.recognitions.filter { rec ->
            val tabMatch = if (filterTab == 1) rec.recipientEmployeeId == user.staffId else true
            val dMatch = deptFilter == null || rec.departmentName.equals(deptFilter, ignoreCase = true)
            tabMatch && dMatch
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.appreciation_recognition),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        floatingActionButton = {
            if (canNominate) {
                ExtendedFloatingActionButton(
                    onClick = { showAddSheet = true },
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    icon = { Icon(Icons.Rounded.WorkspacePremium, null) },
                    text = { Text(localizedText("Recognize staff", "સ્ટાફની પ્રશંસા")) }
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
            FilterTabRow(listOf(appStr(R.string.hospital_wall), appStr(R.string.my_awards)), filterTab) { filterTab = it }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                deptOptions.forEach { dName ->
                    val selected = (deptFilter == null && dName == "All") || deptFilter == dName
                    FilterChip(
                        selected = selected,
                        onClick = { deptFilter = if (dName == "All") null else dName },
                        label = { Text(dName) }
                    )
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (visibleRecords.isEmpty()) {
                StatusNoteBanner("No recognition entries in this view yet.", TagTone.PENDING)
            } else {
                CrossSectionHeader("Oct – Dec 2026 (${visibleRecords.size})")
                visibleRecords.forEach { rec ->
                    val recipientEmp = empById[rec.recipientEmployeeId]
                    val deptAccent = recipientEmp?.department?.accentHex ?: 0xFF0B6E69
                    val deptBg = recipientEmp?.department?.bgHex ?: 0xFFCDEBE7
                    var menuOpen by remember(rec.id) { mutableStateOf(false) }

                    SectionBox {
                        Column(
                            modifier = Modifier.padding(vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StaffAvatarCanvas(
                                    avatar = recipientEmp?.avatar ?: snapshot.employees.firstOrNull()?.avatar ?: com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData.employees.first().avatar,
                                    size = 54.dp,
                                    photoPath = recipientEmp?.photoPath
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.recipientName, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text(
                                        text = "${recipientEmp?.designation ?: "Hospital Staff"} • ${rec.departmentName}",
                                        style = PayStripTypography.Caption,
                                        color = colors.muted
                                    )
                                }
                                Surface(
                                    color = Color(deptBg),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (rec.status == RecognitionStatus.DISPUTED) "Under review" else rec.category,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (rec.status == RecognitionStatus.DISPUTED) colors.amber else Color(deptAccent),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .heightIn(min = 24.dp)
                                        .background(Color(deptAccent), RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "“${rec.citation}”",
                                    style = PayStripTypography.Body,
                                    color = colors.ink,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "By ${rec.nominatedBy} • ${rec.dateLabel}",
                                    style = PayStripTypography.Caption,
                                    color = colors.muted
                                )
                                Box {
                                    IconButton(
                                        onClick = { menuOpen = true },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = colors.muted, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Flag concern") },
                                            onClick = {
                                                menuOpen = false
                                                disputeTarget = rec
                                                disputeReason = ""
                                            }
                                        )
                                    }
                                }
                            }

                            if (!rec.disputeNote.isNullOrBlank()) {
                                Text("Note: ${rec.disputeNote}", style = PayStripTypography.Caption, color = colors.amber)
                            }
                        }
                    }
                }
            }

            Text(
                text = "Appreciation records are non-monetary and separate from salary, leave, overtime, or payroll totals.",
                style = PayStripTypography.Caption,
                color = colors.muted
            )
            Spacer(Modifier.height(52.dp))
        }
    }

    if (showAddSheet && activeEmployees.isNotEmpty()) {
        var sheetErr by remember { mutableStateOf<String?>(null) }
        val cats = listOf("Patient care", "Team support", "Reliability", "Mentoring", "Night shift excellence")
        var catIdx by remember { mutableIntStateOf(0) }
        val pickedEmp = activeEmployees[recipIdx.coerceIn(0, activeEmployees.lastIndex)]
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StaffAvatarCanvas(pickedEmp.avatar, size = 48.dp, photoPath = pickedEmp.photoPath)
                    Column {
                        Text("Add appreciation record", style = PayStripTypography.PageTitle, color = colors.ink)
                        Text("${pickedEmp.fullName} • ${pickedEmp.displayDepartmentName}", style = PayStripTypography.Caption, color = colors.muted)
                    }
                }
                PayStripDropdownField(appStr(R.string.staff_member), "${pickedEmp.fullName} (${pickedEmp.employeeId})", activeEmployees.map { "${it.fullName} (${it.employeeId})" }) { recipIdx = it }
                PayStripDropdownField(appStr(R.string.category), cats[catIdx], cats) { catIdx = it; recCategory = cats[it] }
                PayStripTextField(appStr(R.string.citation_req), recCitation, { recCitation = it; sheetErr = null }, singleLine = false, placeholder = "e.g. Supported ICU handover calmly")
                if (sheetErr != null) StatusNoteBanner(sheetErr!!, TagTone.BLOCKED)
                TactileButton(appStr(R.string.post_recognition), onClick = {
                    viewModel.addRecognition(pickedEmp.employeeId, recCategory, recCitation, "October to December 2026") { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                showAddSheet = false
                                recCitation = ""
                                banner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> sheetErr = res.message
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showAddSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (disputeTarget != null) {
        val target = disputeTarget!!
        ModalBottomSheet(onDismissRequest = { disputeTarget = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Flag recognition for review", "સમીક્ષા માટે ચિહ્નિત કરો"), style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField(appStr(R.string.concern_detail_req), disputeReason, { disputeReason = it }, singleLine = false)
                TactileButton(appStr(R.string.submit_concern), style = TactileButtonStyle.DANGER, onClick = {
                    viewModel.disputeRecognition(target.id, disputeReason) { res ->
                        disputeTarget = null
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.PENDING
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { disputeTarget = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
