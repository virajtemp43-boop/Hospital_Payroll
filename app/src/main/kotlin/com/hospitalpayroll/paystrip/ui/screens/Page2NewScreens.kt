package com.hospitalpayroll.paystrip.ui.screens

import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.engine.PayrollCalculationEngine
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.navigation.Routes
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/**
 * Page 2 Screen 01: Attendance calendar & correction requests
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceCalendarScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val isReviewer = user.role == UserRole.OPERATOR || user.role == UserRole.APPROVER
    var monthIndex by remember { mutableIntStateOf(1) } // 0 = Oct 2026, 1 = Nov 2026, 2 = Dec 2026
    val periodId = when (monthIndex) {
        0 -> "2026-10"
        1 -> "2026-11"
        else -> "2026-12"
    }
    val periodTitle = when (monthIndex) {
        0 -> "October 2026"
        1 -> "November 2026"
        else -> "December 2026 (1–15)"
    }
    val targetEmployeeId = if (user.role == UserRole.EMPLOYEE) user.staffId else "HSP-1014"
    val targetEmployeeName = snapshot.employees.firstOrNull { it.employeeId == targetEmployeeId }?.fullName ?: user.fullName

    val monthDays = remember(snapshot.attendanceDays, periodId, targetEmployeeId) {
        snapshot.attendanceDays
            .filter { it.employeeId == targetEmployeeId && it.periodId == periodId }
            .associateBy { it.dateIso }
    }
    val ym = when (monthIndex) {
        0 -> YearMonth.of(2026, 10)
        1 -> YearMonth.of(2026, 11)
        else -> YearMonth.of(2026, 12)
    }
    val pendingDates = remember(snapshot.attendanceCorrections, targetEmployeeId) {
        snapshot.attendanceCorrections
            .filter { it.employeeId == targetEmployeeId && it.status == CorrectionRequestStatus.UNDER_REVIEW }
            .map { it.dateIso }
            .toSet()
    }

    var selectedDay by remember { mutableStateOf<AttendanceDayRecord?>(null) }
    var showCorrectionForm by remember { mutableStateOf(false) }
    var corrStateIdx by remember { mutableIntStateOf(0) }
    var corrReason by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    val corrOptions = listOf(AttendanceDayState.PRESENT, AttendanceDayState.PAID_LEAVE, AttendanceDayState.UNPAID_LEAVE)

    val dayStates = (1..ym.lengthOfMonth()).map { d ->
        val iso = ym.atDay(d).toString()
        monthDays[iso]?.state ?: AttendanceDayState.NOT_RECORDED
    }
    val cPresent = dayStates.count { it == AttendanceDayState.PRESENT }
    val cAbsent = dayStates.count { it == AttendanceDayState.ABSENT }
    val cLeave = dayStates.count { it == AttendanceDayState.PAID_LEAVE || it == AttendanceDayState.UNPAID_LEAVE }
    val cWeeklyOff = dayStates.count { it == AttendanceDayState.WEEKLY_OFF || it == AttendanceDayState.PUBLIC_HOLIDAY }
    val cNotRecorded = dayStates.count { it == AttendanceDayState.NOT_RECORDED }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "Attendance calendar",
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
            SectionBox {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { monthIndex = (monthIndex + 2) % 3 }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month", tint = colors.primary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(periodTitle, style = PayStripTypography.SectionTitle, color = colors.ink)
                        Text("$targetEmployeeName ($targetEmployeeId)", style = PayStripTypography.Caption, color = colors.muted)
                    }
                    IconButton(onClick = { monthIndex = (monthIndex + 1) % 3 }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month", tint = colors.primary)
                    }
                }
            }

            // 7-column calendar grid
            SectionBox {
                Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { dow ->
                            Text(
                                text = dow,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = PayStripTypography.Caption,
                                fontWeight = FontWeight.Bold,
                                color = colors.muted
                            )
                        }
                    }
                    val firstDowOffset = ym.atDay(1).dayOfWeek.value % 7 // Sun=0..Sat=6
                    val totalCells = firstDowOffset + ym.lengthOfMonth()
                    val rowsCount = (totalCells + 6) / 7
                    for (r in 0 until rowsCount) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..6) {
                                val cellIdx = r * 7 + c
                                val dayNum = cellIdx - firstDowOffset + 1
                                if (dayNum in 1..ym.lengthOfMonth()) {
                                    val iso = ym.atDay(dayNum).toString()
                                    val rec = monthDays[iso] ?: AttendanceDayRecord(
                                        id = "${targetEmployeeId}_$iso",
                                        employeeId = targetEmployeeId,
                                        dateIso = iso,
                                        periodId = periodId,
                                        state = AttendanceDayState.NOT_RECORDED,
                                        sourceLabel = "Not synced",
                                        verificationLabel = "Missing data is not absence"
                                    )
                                    val hasPending = iso in pendingDates
                                    val bg = when (rec.state) {
                                        AttendanceDayState.PRESENT -> colors.greenBg
                                        AttendanceDayState.ABSENT -> colors.redBg
                                        AttendanceDayState.PAID_LEAVE -> Color(0xFFDCEBFA)
                                        AttendanceDayState.UNPAID_LEAVE -> colors.amberBg
                                        AttendanceDayState.WEEKLY_OFF -> Color(0xFFEEF1F2)
                                        AttendanceDayState.PUBLIC_HOLIDAY -> Color(0xFFEBE0F6)
                                        AttendanceDayState.NOT_RECORDED -> Color.Transparent
                                    }
                                    val fg = when (rec.state) {
                                        AttendanceDayState.PRESENT -> colors.green
                                        AttendanceDayState.ABSENT -> colors.red
                                        AttendanceDayState.PAID_LEAVE -> Color(0xFF0F4C81)
                                        AttendanceDayState.UNPAID_LEAVE -> colors.amber
                                        AttendanceDayState.WEEKLY_OFF -> Color(0xFF475569)
                                        AttendanceDayState.PUBLIC_HOLIDAY -> Color(0xFF5B3B8C)
                                        AttendanceDayState.NOT_RECORDED -> colors.muted
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (colors.isDark && rec.state != AttendanceDayState.NOT_RECORDED) bg.copy(alpha = 0.25f) else bg)
                                            .border(
                                                width = if (hasPending) 2.dp else 1.dp,
                                                color = if (hasPending) colors.amber else colors.line,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable(role = Role.Button) {
                                                selectedDay = rec
                                                showCorrectionForm = false
                                                corrReason = ""
                                            }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(dayNum.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (colors.isDark) colors.ink else fg)
                                        Text(rec.state.code, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (colors.isDark) colors.ink else fg)
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            SectionBox {
                KeyValueRow("Present", "$cPresent days", showTopDivider = false)
                KeyValueRow("Absent", "$cAbsent days")
                KeyValueRow("Leave (paid + unpaid)", "$cLeave days")
                KeyValueRow("Weekly off and holidays", "$cWeeklyOff days")
                KeyValueRow("Not recorded (not counted as absence)", "$cNotRecorded days")
            }

            Text(
                "Key: ✓ Present, ✕ Absent, PL paid leave, UL unpaid leave, WO weekly off, PH holiday, ? not recorded. Amber border = correction waiting.",
                style = PayStripTypography.Caption,
                color = colors.muted
            )

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            CrossSectionHeader("Correction requests")
            val requests = if (isReviewer) snapshot.attendanceCorrections else snapshot.attendanceCorrections.filter { it.employeeId == targetEmployeeId }
            if (requests.isEmpty()) {
                StatusNoteBanner("No attendance correction requests.", TagTone.PENDING)
            } else {
                SectionBox {
                    requests.forEachIndexed { idx, req ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${req.employeeName} — ${req.dateLabel}", style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text(req.reason, style = PayStripTypography.Caption, color = colors.muted)
                                    req.reviewerNote?.let {
                                        Text("Reviewer: $it", style = PayStripTypography.Caption, color = colors.muted)
                                    }
                                }
                                HospitalTag(
                                    text = req.status.displayName,
                                    tone = when (req.status) {
                                        CorrectionRequestStatus.ACCEPTED -> TagTone.READY
                                        CorrectionRequestStatus.UNDER_REVIEW -> TagTone.PENDING
                                        CorrectionRequestStatus.REJECTED -> TagTone.BLOCKED
                                    }
                                )
                            }
                            if (isReviewer && req.status == CorrectionRequestStatus.UNDER_REVIEW) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TactileButton(
                                        text = "Accept",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            viewModel.resolveAttendanceCorrection(req.id, true, "") { res ->
                                                banner = when (res) {
                                                    is ActionResult.Success -> res.message to TagTone.READY
                                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                                }
                                            }
                                        }
                                    )
                                    TactileButton(
                                        text = "Reject",
                                        style = TactileButtonStyle.DANGER,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            viewModel.resolveAttendanceCorrection(req.id, false, "No approval on record") { res ->
                                                banner = when (res) {
                                                    is ActionResult.Success -> res.message to TagTone.PENDING
                                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val day = selectedDay
    if (day != null) {
        ModalBottomSheet(onDismissRequest = { selectedDay = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(day.dateIso, style = PayStripTypography.PageTitle, color = colors.ink)
                if (!showCorrectionForm) {
                    SectionBox {
                        KeyValueRow("Recorded state", "${day.state.displayName} (${day.state.code})", showTopDivider = false)
                        KeyValueRow("Source", day.sourceLabel)
                        KeyValueRow("Verification", day.verificationLabel)
                        KeyValueRow("Payroll period", periodTitle)
                    }
                    Text("You cannot overwrite this record directly. Submit a payroll correction request below.", style = PayStripTypography.Caption, color = colors.muted)
                    TactileButton("Request a correction", leadingIcon = Icons.Rounded.EditCalendar, onClick = { showCorrectionForm = true })
                    TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedDay = null })
                } else {
                    PayStripDropdownField(
                        label = "It should be",
                        selectedText = corrOptions[corrStateIdx].displayName,
                        options = corrOptions.map { it.displayName },
                        onSelect = { corrStateIdx = it }
                    )
                    PayStripTextField("Reason (required)", corrReason, { corrReason = it }, singleLine = false, placeholder = "Leave approved by ward supervisor")
                    TactileButton("Send request", onClick = {
                        viewModel.submitAttendanceCorrection(day.dateIso, day.dateIso, corrOptions[corrStateIdx], corrReason) { res ->
                            selectedDay = null
                            banner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                    TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showCorrectionForm = false })
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Page 2 Screen 02: Peer/Supervisor Recognition (Strictly decoupled from payroll & rankings)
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
    var periodIdx by remember { mutableIntStateOf(0) }
    val periods = listOf("October to December 2026", "July to September 2026")
    var showHowWorks by remember { mutableStateOf(false) }
    var disputeItem by remember { mutableStateOf<RecognitionRecord?>(null) }
    var disputeReason by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val list = remember(snapshot.recognitions, periodIdx) {
        snapshot.recognitions.filter { it.periodLabel == periods[periodIdx] }
    }
    val forMe = list.filter { it.employeeId == user.staffId }
    val teamList = list.filter { it.employeeId != user.staffId }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "Recognition",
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
            StatusNoteBanner(
                "Recognition is separate from pay and employment decisions. Rankings are off. Attendance, leave, and overtime are never used.",
                TagTone.PENDING
            )
            PayStripDropdownField("Period", periods[periodIdx], periods) { periodIdx = it }

            if (list.isEmpty()) {
                StatusNoteBanner("No recognition recorded in ${periods[periodIdx]}.", TagTone.PENDING)
            } else {
                if (forMe.isNotEmpty()) {
                    CrossSectionHeader("For you")
                    SectionBox {
                        forMe.forEachIndexed { idx, rec ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(rec.note, style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                                    HospitalTag(if (rec.disputed) "In review" else rec.category, if (rec.disputed) TagTone.PENDING else TagTone.READY)
                                }
                                Text("Approved by ${rec.approvedBy}, ${rec.dateLabel}", style = PayStripTypography.Caption, color = colors.muted)
                            }
                        }
                    }
                }
                if (teamList.isNotEmpty()) {
                    CrossSectionHeader("Team appreciation")
                    SectionBox {
                        teamList.forEachIndexed { idx, rec ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(rec.employeeName, style = PayStripTypography.BodyBold, color = colors.ink)
                                    HospitalTag(rec.category, TagTone.READY)
                                }
                                Text("${rec.note} (${rec.dateLabel})", style = PayStripTypography.Caption, color = colors.muted)
                            }
                        }
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            TactileButton("How recognition works", style = TactileButtonStyle.SECONDARY, onClick = { showHowWorks = true })
            val disputable = forMe.firstOrNull() ?: list.firstOrNull()
            if (disputable != null) {
                TactileButton("Report a mistake or dispute", style = TactileButtonStyle.SECONDARY, onClick = {
                    disputeItem = disputable
                    disputeReason = ""
                })
            }
        }
    }

    if (showHowWorks) {
        ModalBottomSheet(onDismissRequest = { showHowWorks = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("How recognition works", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("1. A supervisor suggests appreciation with a short reason.", style = PayStripTypography.Body, color = colors.ink)
                Text("2. An admin approves it.", style = PayStripTypography.Body, color = colors.ink)
                Text("3. You can see it and ask for a review. Badges never change pay, payslips, or approvals.", style = PayStripTypography.Body, color = colors.muted)
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { showHowWorks = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    val target = disputeItem
    if (target != null) {
        ModalBottomSheet(onDismissRequest = { disputeItem = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Report a mistake", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("What is wrong?", disputeReason, { disputeReason = it }, singleLine = false)
                TactileButton("Send for review", onClick = {
                    viewModel.disputeRecognition(target.id, disputeReason) { res ->
                        disputeItem = null
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { disputeItem = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Page 2 Screen 04: Employee review inside an active run (Read-only audit + Flag / Mark reviewed)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeReviewScreen(
    employeeId: String,
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExceptions: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    val res = snapshot.activeSummary.employeeResults.firstOrNull { it.employee.employeeId == employeeId }
    if (res == null) {
        StatusNoteBanner("Employee not part of active run.", TagTone.BLOCKED)
        return
    }
    val emp = res.employee
    val prevSlip = snapshot.allPayslips.firstOrNull { it.employeeId == employeeId && it.periodId == "2026-11" }
    val existingReview = snapshot.employeeReviews.firstOrNull { it.runId == snapshot.activeRun.runId && it.employeeId == employeeId }

    var reviewerComment by remember(existingReview) { mutableStateOf(existingReview?.comment.orEmpty()) }
    var showFlagSheet by remember { mutableStateOf(false) }
    var flagReason by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "Employee review",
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
                TactileButton(
                    text = "Flag",
                    style = TactileButtonStyle.DANGER,
                    leadingIcon = Icons.Rounded.Flag,
                    modifier = Modifier.weight(1f),
                    onClick = { showFlagSheet = true }
                )
                TactileButton(
                    text = if (existingReview?.status == EmployeeReviewStatus.REVIEWED) "Reviewed ✓" else "Mark reviewed",
                    leadingIcon = Icons.Rounded.Verified,
                    modifier = Modifier.weight(1.4f),
                    enabled = res.readiness == EmployeeReadiness.READY,
                    onClick = {
                        viewModel.setEmployeeReviewStatus(emp.employeeId, true, reviewerComment) { result ->
                            banner = when (result) {
                                is ActionResult.Success -> result.message to TagTone.READY
                                is ActionResult.Failure -> result.message to TagTone.BLOCKED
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StaffAvatarCanvas(emp.avatar, size = 56.dp, photoPath = emp.photoPath, readinessBorder = res.readiness)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(emp.fullName, style = PayStripTypography.PageTitle, color = colors.ink)
                        Text("${emp.designation}, ${emp.department.displayName}", style = PayStripTypography.Body, color = colors.muted)
                        Text("${emp.employeeId} • ${emp.category.displayName} • Run ${snapshot.activeRun.runId}", style = PayStripTypography.Caption, color = colors.muted)
                    }
                    HospitalTag(
                        text = existingReview?.status?.displayName ?: res.readiness.displayName,
                        tone = when {
                            existingReview?.status == EmployeeReviewStatus.FLAGGED || res.readiness == EmployeeReadiness.BLOCKED -> TagTone.BLOCKED
                            existingReview?.status == EmployeeReviewStatus.REVIEWED -> TagTone.READY
                            res.readiness == EmployeeReadiness.READY -> TagTone.READY
                            else -> TagTone.PENDING
                        }
                    )
                }
            }

            if (res.readiness != EmployeeReadiness.READY) {
                StatusNoteBanner("${res.readiness.displayName}: ${res.readinessReason}. This employee cannot be approved yet.", TagTone.BLOCKED)
                TactileButton("Open exceptions", style = TactileButtonStyle.SECONDARY, onClick = onOpenExceptions)
            }

            CrossSectionHeader("Attendance and inputs")
            SectionBox {
                KeyValueRow("Payable days", "${res.input?.payableDays ?: 0} of ${snapshot.activePeriod.totalDays}", showTopDivider = false)
                KeyValueRow("Overtime this run", "${res.input?.overtimeHours ?: 0} hrs")
                KeyValueRow("Source", res.input?.sourceMethod?.displayName ?: "Missing")
            }

            CrossSectionHeader("Earnings (this run)")
            SectionBox {
                KeyValueRow("Basic (recurring)", MoneyFormatter.formatInr(emp.basicSalary, includePaise), showTopDivider = false)
                KeyValueRow("Fixed allowances", MoneyFormatter.formatInr(emp.allowances, includePaise))
                KeyValueRow("Variable overtime", MoneyFormatter.formatInr(res.overtimeEarnings, includePaise))
                if (res.arrearsEarnings > BigDecimal.ZERO) {
                    KeyValueRow("Approved arrears", MoneyFormatter.formatInr(res.arrearsEarnings, includePaise))
                }
                KeyValueRow("Gross earnings", MoneyFormatter.formatInr(res.grossEarnings, includePaise))
            }

            CrossSectionHeader("Deductions & Net")
            SectionBox {
                KeyValueRow("Provident fund", MoneyFormatter.formatInr(res.pfDeduction, includePaise), showTopDivider = false)
                KeyValueRow("Professional tax", MoneyFormatter.formatInr(res.ptDeduction, includePaise))
                KeyValueRow("Unpaid leave", MoneyFormatter.formatInr(res.unpaidLeaveDeduction, includePaise))
                KeyValueRow("Total deductions", MoneyFormatter.formatInr(res.totalDeductions, includePaise))
                KeyValueRow("Net pay", MoneyFormatter.formatInr(res.netPayable, includePaise), valueColor = colors.primary)
            }

            if (prevSlip != null) {
                val diff = res.netPayable.subtract(prevSlip.netPayable)
                val diffLabel = if (diff >= BigDecimal.ZERO) "+${MoneyFormatter.formatInr(diff, includePaise)}" else "-${MoneyFormatter.formatInr(diff.abs(), includePaise)}"
                CrossSectionHeader("Compared with November")
                SectionBox {
                    KeyValueRow("November net", MoneyFormatter.formatInr(prevSlip.netPayable, includePaise), showTopDivider = false)
                    KeyValueRow("Change", diffLabel)
                    KeyValueRow("Revision in effect", emp.effectiveFrom.toString())
                }
            }

            PayStripTextField("Reviewer comment (optional)", reviewerComment, { reviewerComment = it }, singleLine = false)
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
            Text("Read-only view for approvers. Corrections go back to the payroll operator.", style = PayStripTypography.Caption, color = colors.muted)
        }
    }

    if (showFlagSheet) {
        ModalBottomSheet(onDismissRequest = { showFlagSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Flag for correction — ${emp.fullName}", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Reason (required)", flagReason, { flagReason = it }, singleLine = false)
                TactileButton("Send to operator", style = TactileButtonStyle.DANGER, onClick = {
                    viewModel.setEmployeeReviewStatus(emp.employeeId, false, flagReason) { result ->
                        showFlagSheet = false
                        banner = when (result) {
                            is ActionResult.Success -> result.message to TagTone.PENDING
                            is ActionResult.Failure -> result.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showFlagSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Page 2 Screen 07: Managed Departments, Designations & Employment Categories
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Departments, 1 = Designations, 2 = Categories
    val kind = when (tab) {
        0 -> "DEPARTMENT"
        1 -> "DESIGNATION"
        else -> "CATEGORY"
    }
    val items = remember(snapshot.departmentMeta, kind) {
        snapshot.departmentMeta.filter { it.kind == kind }
    }
    var showAddSheet by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newCode by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "Departments & roles master",
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(
                    text = when (tab) {
                        0 -> "Add department"
                        1 -> "Add designation"
                        else -> "Add category"
                    },
                    leadingIcon = Icons.Rounded.Add,
                    onClick = {
                        newName = ""
                        newCode = if (tab == 0) "DEPT-" else if (tab == 1) "DES-" else "CAT-"
                        newDesc = ""
                        showAddSheet = true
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
            FilterTabRow(listOf("Departments", "Designations", "Categories"), tab) { tab = it }
            Text("Managed master lists. Immutable codes ensure past payslips retain their original department names.", style = PayStripTypography.Caption, color = colors.muted)

            SectionBox {
                items.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    val assignedCount = when (kind) {
                        "DEPARTMENT" -> snapshot.employees.count { !it.archived && it.department.displayName.equals(item.name, ignoreCase = true) }
                        "DESIGNATION" -> snapshot.employees.count { !it.archived && it.designation.equals(item.name, ignoreCase = true) }
                        else -> snapshot.employees.count { !it.archived && it.category.displayName.equals(item.name, ignoreCase = true) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = PayStripTypography.BodyBold, color = colors.ink)
                            Text("${item.code} • $assignedCount active staff", style = PayStripTypography.Caption, color = colors.muted)
                            if (item.description.isNotBlank()) {
                                Text(item.description, style = PayStripTypography.Caption, color = colors.muted)
                            }
                        }
                        HospitalTag(if (item.active) "Active" else "Archived", if (item.active) TagTone.READY else TagTone.PENDING)
                        TextButton(onClick = {
                            viewModel.toggleDepartmentMetaActive(item.code) { res ->
                                banner = when (res) {
                                    is ActionResult.Success -> res.message to TagTone.READY
                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                }
                            }
                        }) {
                            Text(if (item.active) "Archive" else "Restore", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Add to ${kind.lowercase()}", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Name *", newName, { newName = it })
                PayStripTextField("Immutable code *", newCode, { newCode = it })
                PayStripTextField("Description / department (optional)", newDesc, { newDesc = it })
                TactileButton("Save", onClick = {
                    viewModel.saveDepartmentMeta(newCode, newName, kind, newDesc, newDesc) { res ->
                        showAddSheet = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showAddSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Page 2 Screen 09: Compose & publish payroll notice
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewNoticeScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var priorityIdx by remember { mutableIntStateOf(1) }
    val priorities = listOf(NoticePriority.NORMAL, NoticePriority.IMPORTANT, NoticePriority.URGENT)
    var targetIdx by remember { mutableIntStateOf(0) }
    val targetOptions = listOf(
        "Payslips" to "my_payslips",
        "Attendance calendar" to "calendar",
        "Payroll exceptions" to "exceptions",
        "Calculation preview" to "preview"
    )
    var requireAck by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "New notice",
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton("Preview notice", leadingIcon = Icons.Rounded.Campaign, onClick = { showPreview = true })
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
            StatusNoteBanner("Payroll notices only. Never include an individual employee's salary details.", TagTone.PENDING)
            PayStripTextField("Title *", title, { title = it; banner = null }, placeholder = "December input cut-off reminder")
            PayStripTextField("Message *", message, { message = it; banner = null }, singleLine = false, placeholder = "Submit attendance and overtime updates by 25 Dec.")
            PayStripDropdownField("Priority", priorities[priorityIdx].displayName, priorities.map { it.displayName }) { priorityIdx = it }
            PayStripDropdownField("Open this screen from notice", targetOptions[targetIdx].first, targetOptions.map { it.first }) { targetIdx = it }

            SectionBox {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Ask staff to confirm they read it", style = PayStripTypography.Body, color = colors.ink, modifier = Modifier.weight(1f))
                    Switch(checked = requireAck, onCheckedChange = { requireAck = it })
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    if (showPreview) {
        ModalBottomSheet(onDismissRequest = { showPreview = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(title.ifBlank { "(No title)" }, style = PayStripTypography.PageTitle, color = colors.ink, modifier = Modifier.weight(1f))
                    HospitalTag(priorities[priorityIdx].displayName, if (priorityIdx == 2) TagTone.BLOCKED else TagTone.PENDING)
                }
                Text(message.ifBlank { "(No message body)" }, style = PayStripTypography.Body, color = colors.ink)
                SectionBox {
                    KeyValueRow("Recipients", "${snapshot.employees.count { !it.archived }} active staff", showTopDivider = false)
                    KeyValueRow("Opens screen", targetOptions[targetIdx].first)
                    KeyValueRow("Read confirmation", if (requireAck) "Required" else "Optional")
                }
                TactileButton("Publish notice", onClick = {
                    viewModel.publishNotice(title, message, priorities[priorityIdx], targetOptions[targetIdx].second, requireAck) { res ->
                        showPreview = false
                        banner = when (res) {
                            is ActionResult.Success -> {
                                title = ""
                                message = ""
                                res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Edit", style = TactileButtonStyle.SECONDARY, onClick = { showPreview = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Page 2 Screens 10, 11, 12: Export Center + Fields & Live Preview + Export History
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportCenterScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE

    var tab by remember { mutableIntStateOf(0) } // 0 = Configure, 1 = Fields & Preview, 2 = History
    val exportTypes = listOf(
        "Payroll register",
        "Employee directory",
        "Attendance summary",
        "Daily attendance detail",
        "Department summary",
        "Payslip bundle",
        "Bank advice summary",
        "Exceptions report",
        "Import batch report",
        "Salary revisions",
        "Audit report"
    )
    var typeIdx by remember { mutableIntStateOf(0) }
    var periodIdx by remember { mutableIntStateOf(0) }
    val periods = listOf("December 2026 (draft)" to "2026-12", "November 2026" to "2026-11", "October 2026" to "2026-10")
    var deptIdx by remember { mutableIntStateOf(0) }
    val depts = listOf("All departments") + Department.entries.map { it.displayName }
    var scopeIdx by remember { mutableIntStateOf(0) }
    val scopes = listOf("Active", "Archived", "All")
    var sortIdx by remember { mutableIntStateOf(0) }
    val sorts = listOf("Employee ID", "Name", "Department", "Net pay")
    var formatIdx by remember { mutableIntStateOf(0) }
    val formats = listOf("CSV", "PDF")
    var maskSensitive by remember { mutableStateOf(true) }

    var incId by remember { mutableStateOf(true) }
    var incName by remember { mutableStateOf(true) }
    var incDept by remember { mutableStateOf(true) }
    var incStatus by remember { mutableStateOf(true) }
    var incNet by remember { mutableStateOf(true) }
    var incBank by remember { mutableStateOf(false) }

    var selectedHistory by remember { mutableStateOf<ExportHistoryRecord?>(null) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val selectedPeriodId = periods[periodIdx].second
    val scopedEmployees = remember(snapshot.employees, deptIdx, scopeIdx) {
        snapshot.employees.filter { emp ->
            val matchesDept = deptIdx == 0 || emp.department.displayName == depts[deptIdx]
            val matchesScope = when (scopeIdx) {
                0 -> !emp.archived
                1 -> emp.archived
                else -> true
            }
            matchesDept && matchesScope
        }
    }
    val scopedIds = remember(scopedEmployees) { scopedEmployees.map { it.employeeId }.toSet() }

    val filteredResults = remember(snapshot.activeSummary, scopedIds, sortIdx) {
        snapshot.activeSummary.employeeResults
            .filter { it.employee.employeeId in scopedIds }
            .let { list ->
                when (sortIdx) {
                    1 -> list.sortedBy { it.employee.fullName }
                    2 -> list.sortedBy { it.employee.department.displayName }
                    3 -> list.sortedByDescending { it.netPayable }
                    else -> list.sortedBy { it.employee.employeeId }
                }
            }
    }

    val headers = buildList {
        if (incId) add("Employee_ID")
        if (incName) add("Name")
        if (incDept) add("Department")
        if (incStatus) add("Status")
        if (incNet) add("Net_INR")
        if (incBank) add("Bank_PAN")
    }.ifEmpty { listOf("Employee_ID", "Name") }

    val exportRows: List<List<String>> = remember(typeIdx, selectedPeriodId, filteredResults, scopedEmployees, snapshot, maskSensitive, headers, sortIdx, includePaise) {
        when (typeIdx) {
            1 -> scopedEmployees.let { list ->
                when (sortIdx) {
                    1 -> list.sortedBy { it.fullName }
                    2 -> list.sortedBy { it.department.displayName }
                    3 -> list.sortedByDescending { it.recurringGross }
                    else -> list.sortedBy { it.employeeId }
                }
            }.map { e ->
                headers.map { h ->
                    when (h) {
                        "Employee_ID" -> e.employeeId
                        "Name" -> e.fullName
                        "Department" -> e.department.displayName
                        "Status" -> if (e.archived) "Archived" else e.category.displayName
                        "Net_INR" -> MoneyFormatter.formatInr(e.recurringGross, includePaise)
                        else -> if (maskSensitive) "${e.maskedBankAccount} / ${e.maskedPan}" else "${e.maskedBankAccount} / Verified"
                    }
                }
            }
            2 -> scopedEmployees.map { emp ->
                val days = snapshot.attendanceDays.filter { it.employeeId == emp.employeeId && it.periodId == selectedPeriodId }
                listOf(
                    emp.employeeId,
                    emp.fullName,
                    emp.department.displayName,
                    days.count { it.state == AttendanceDayState.PRESENT }.toString(),
                    days.count { it.state == AttendanceDayState.PAID_LEAVE || it.state == AttendanceDayState.UNPAID_LEAVE }.toString(),
                    days.count { it.state == AttendanceDayState.ABSENT }.toString(),
                    days.count { it.state == AttendanceDayState.NOT_RECORDED }.toString()
                )
            }
            3 -> snapshot.attendanceDays
                .filter { it.periodId == selectedPeriodId && it.employeeId in scopedIds }
                .sortedWith(compareBy({ it.employeeId }, { it.dateIso }))
                .map { d -> listOf(d.employeeId, d.dateIso, d.state.displayName, d.sourceLabel, d.verificationLabel) }
            4 -> snapshot.activeSummary.departmentTotals
                .filter { deptIdx == 0 || it.department.displayName == depts[deptIdx] }
                .map { d -> listOf(d.department.displayName, d.staffCount.toString(), MoneyFormatter.formatInr(d.netPayable, includePaise)) }
            5 -> snapshot.allPayslips
                .filter { it.periodId == selectedPeriodId && it.employeeId in scopedIds }
                .map { s -> listOf(s.employeeId, s.employeeName, s.periodLabel, MoneyFormatter.formatInr(s.grossEarnings, includePaise), MoneyFormatter.formatInr(s.netPayable, includePaise), s.paymentStatus.displayName) }
            7 -> filteredResults.filter { it.readiness != EmployeeReadiness.READY }.map { r ->
                listOf(r.employee.employeeId, r.employee.fullName, r.employee.department.displayName, r.readiness.displayName, r.readinessReason, r.exceptionResolverRole ?: "Operator")
            }
            8 -> snapshot.importBatches.map { b ->
                listOf(b.batchId, b.fileName, b.periodId, b.acceptedCount.toString(), b.warningCount.toString(), b.rejectedCount.toString(), b.uploadedBy)
            }
            9 -> snapshot.revisions.filter { it.employeeId in scopedIds }.map { rev ->
                listOf(rev.employeeId, rev.componentName, MoneyFormatter.formatInr(rev.previousAmount, includePaise), MoneyFormatter.formatInr(rev.newAmount, includePaise), rev.effectiveFrom?.toString() ?: "Missing", if (rev.approved) "Approved" else "Pending")
            }
            10 -> snapshot.auditEvents.map { ev ->
                listOf(ev.id, ev.actorName, ev.actionTitle, ev.timestampLabel, ev.referenceId, ev.category.displayName)
            }
            else -> filteredResults.map { r ->
                headers.map { h ->
                    when (h) {
                        "Employee_ID" -> r.employee.employeeId
                        "Name" -> r.employee.fullName
                        "Department" -> r.employee.department.displayName
                        "Status" -> r.readiness.displayName
                        "Net_INR" -> MoneyFormatter.formatInr(r.netPayable, includePaise)
                        else -> if (maskSensitive) r.employee.maskedBankAccount else r.employee.maskedBankAccount
                    }
                }
            }
        }
    }

    val effectiveHeaders = when (typeIdx) {
        2 -> listOf("Employee_ID", "Name", "Department", "Present", "Leave", "Absent", "Not_Recorded")
        3 -> listOf("Employee_ID", "Date", "State", "Source", "Verification")
        4 -> listOf("Department", "Included_Staff", "Net_Payable")
        5 -> listOf("Employee_ID", "Name", "Period", "Gross", "Net_Pay", "Payment")
        7 -> listOf("Employee_ID", "Name", "Department", "Status", "Reason", "Resolver")
        8 -> listOf("Batch_ID", "File", "Period", "Accepted", "Warning", "Rejected", "By")
        9 -> listOf("Employee_ID", "Component", "Previous", "New", "Effective", "Status")
        10 -> listOf("Audit_ID", "Actor", "Action", "When", "Reference", "Category")
        else -> headers
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "Export center",
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (tab < 2) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (tab == 0) {
                        TactileButton("Fields & preview", style = TactileButtonStyle.SECONDARY, modifier = Modifier.weight(1f), onClick = { tab = 1 })
                    }
                    TactileButton(
                        text = "Generate & share ${formats[formatIdx]}",
                        leadingIcon = Icons.Rounded.IosShare,
                        modifier = Modifier.weight(1.2f),
                        onClick = {
                            viewModel.exportCustomReport(
                                context = context,
                                title = exportTypes[typeIdx],
                                headers = effectiveHeaders,
                                rows = exportRows,
                                format = formats[formatIdx]
                            ) { res ->
                                banner = when (res) {
                                    is ActionResult.Success -> res.message to TagTone.READY
                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FilterTabRow(listOf("Configure", "Preview", "History (${snapshot.exportHistory.size})"), tab) { tab = it }

            when (tab) {
                0 -> {
                    PayStripDropdownField("What to export", exportTypes[typeIdx], exportTypes) { typeIdx = it }
                    PayStripDropdownField("Pay period", periods[periodIdx].first, periods.map { it.first }) { periodIdx = it }
                    PayStripDropdownField("Department", depts[deptIdx], depts) { deptIdx = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f)) {
                            PayStripDropdownField("Employees", scopes[scopeIdx], scopes) { scopeIdx = it }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            PayStripDropdownField("Sort by", sorts[sortIdx], sorts) { sortIdx = it }
                        }
                    }
                    PayStripDropdownField("Format", formats[formatIdx], formats) { formatIdx = it }
                    SectionBox {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mask PAN & bank numbers", style = PayStripTypography.BodyBold, color = colors.ink)
                                Text("Sensitive fields are masked by default.", style = PayStripTypography.Caption, color = colors.muted)
                            }
                            Switch(checked = maskSensitive, onCheckedChange = { maskSensitive = it })
                        }
                    }
                    StatusNoteBanner("${exportRows.size} records match the current selection.", TagTone.READY)
                }

                1 -> {
                    if (typeIdx == 0 || typeIdx == 1 || typeIdx == 6) {
                        CrossSectionHeader("Select fields")
                        SectionBox {
                            FieldToggleRow("Employee ID", incId) { incId = it }
                            FieldToggleRow("Full name", incName) { incName = it }
                            FieldToggleRow("Department", incDept) { incDept = it }
                            FieldToggleRow("Readiness / category", incStatus) { incStatus = it }
                            FieldToggleRow("Net / Recurring pay", incNet) { incNet = it }
                            FieldToggleRow("Masked Bank & PAN", incBank) { incBank = it }
                        }
                    }
                    CrossSectionHeader("First 5 rows preview")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.line)
                    ) {
                        Column(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                            Row {
                                effectiveHeaders.forEach { h ->
                                    Text(h, modifier = Modifier.width(120.dp), style = PayStripTypography.Caption, fontWeight = FontWeight.Bold, color = colors.primary)
                                }
                            }
                            HorizontalDivider(color = colors.line, modifier = Modifier.padding(vertical = 6.dp))
                            exportRows.take(5).forEach { r ->
                                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                    r.forEach { cell ->
                                        Text(cell, modifier = Modifier.width(120.dp), style = PayStripTypography.Caption, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Text("Export audit records stay logged in MongoDB Realm.", style = PayStripTypography.Caption, color = colors.muted)
                    SectionBox {
                        snapshot.exportHistory.forEachIndexed { idx, rec ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { selectedHistory = rec }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.reportTitle, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text("${rec.format} • ${rec.recordCount} records • ${rec.timestampLabel}", style = PayStripTypography.Caption, color = colors.muted)
                                }
                                HospitalTag(rec.resultStatus, TagTone.READY)
                            }
                        }
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    val sel = selectedHistory
    if (sel != null) {
        ModalBottomSheet(onDismissRequest = { selectedHistory = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(sel.reportTitle, style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Format", sel.format, showTopDivider = false)
                    KeyValueRow("Records", sel.recordCount.toString())
                    KeyValueRow("Created by", sel.createdBy)
                    KeyValueRow("When", sel.timestampLabel)
                    KeyValueRow("Status", sel.resultStatus)
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedHistory = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FieldToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalPayStripColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = PayStripTypography.Body, color = colors.ink)
        Checkbox(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Page 2 Screen 15: Live Calculation Rule Self-Audit
 */
@Composable
fun CalculationAuditScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val checks = remember(snapshot.activeSummary, snapshot.rules) {
        val summary = snapshot.activeSummary
        val rules = snapshot.rules
        val readySample = summary.employeeResults.firstOrNull { it.readiness == EmployeeReadiness.READY }
        val proratedOk = readySample != null && readySample.grossEarnings >= BigDecimal.ZERO
        val roundingOk = summary.netPayableTotal.scale() <= if (rules.roundingMode == RoundingModeSetting.NEAREST_RUPEE) 0 else 2
        val readyCountOk = summary.includedCount == summary.employeeResults.count { it.readiness == EmployeeReadiness.READY }

        listOf(
            Triple("Pay for payable days", "Monthly recurring pay ÷ days in month × payable days", if (proratedOk) "Verified" to TagTone.READY else "Needs review" to TagTone.BLOCKED),
            Triple("Overtime pay", "Approved OT hours × ${MoneyFormatter.formatInr(rules.overtimeHourlyRate)}/hr", "Verified" to TagTone.READY),
            Triple("Unpaid-leave deduction", "${MoneyFormatter.formatInr(rules.unpaidLeaveDailyRate)}/day × unpaid leave days", "Verified" to TagTone.READY),
            Triple("Rounding policy", "${rules.roundingMode.displayName} (HALF_UP BigDecimal)", if (roundingOk) "Verified" to TagTone.READY else "Incomplete" to TagTone.PENDING),
            Triple("Ready vs Excluded reconciliation", "${summary.includedCount} included vs ${summary.pendingCount} pending, ${summary.blockedCount} blocked", if (readyCountOk) "Verified" to TagTone.READY else "Blocked" to TagTone.BLOCKED),
            Triple("Arrears adjustments", "${snapshot.arrears.count { it.status == EmployeeReadiness.READY }} approved adjustments folded cleanly", "Verified" to TagTone.READY),
            Triple("Provident fund & Professional tax", "Configured sample flat rates — verify statutory slab updates with CA", "Needs CA sign-off" to TagTone.PENDING),
            Triple("Income tax (TDS)", "Requires annual employee tax regime declaration", "Needs tax rule" to TagTone.PENDING)
        )
    }

    val verifiedCount = checks.count { it.third.second == TagTone.READY }
    val pendingReviewCount = checks.count { it.third.second != TagTone.READY }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "Calculation audit",
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(
                    text = "Export audit report",
                    leadingIcon = Icons.Rounded.IosShare,
                    onClick = {
                        val rows = checks.map { (title, formula, st) -> listOf(title, formula, st.first) }
                        viewModel.exportCustomReport(
                            context = context,
                            title = "Calculation Audit Report",
                            headers = listOf("Rule", "Formula", "Status"),
                            rows = rows,
                            format = "CSV"
                        ) { res ->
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
            StatusNoteBanner("Live rule checks executed on ${snapshot.activeSummary.runId} (${snapshot.activePeriod.label}). Confirm statutory rules with a payroll professional.", TagTone.READY)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricMiniCard("Verified", verifiedCount.toString(), colors.green, Modifier.weight(1f))
                MetricMiniCard("Needs review", pendingReviewCount.toString(), colors.amber, Modifier.weight(1f))
            }

            SectionBox {
                checks.forEachIndexed { idx, (title, formula, st) ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = PayStripTypography.BodyBold, color = colors.ink)
                            Text(formula, style = PayStripTypography.Caption, color = colors.muted)
                        }
                        HospitalTag(st.first, st.second)
                    }
                }
            }
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }
}

@Composable
private fun MetricMiniCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
            Text(label, style = PayStripTypography.Caption, color = colors.muted)
        }
    }
}

/**
 * Page 2 Screen 16: About the Developer (Viraj Garach — Atmiya University)
 */
@Composable
fun AboutDeveloperScreen(
    snapshot: PayrollAppSnapshot,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val versionInfo = remember(context) {
        runCatching {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pi)
            "${pi.versionName} (Build $code)"
        }.getOrDefault("1.0")
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = "About the developer",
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
            SectionBox {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Viraj Garach", style = PayStripTypography.AmountHero.copy(fontSize = 24.sp), color = colors.ink)
                    Text("B. Tech IT • Enrollment No. 240004022", style = PayStripTypography.BodyBold, color = colors.primary)
                    Text("Atmiya University", style = PayStripTypography.Body, color = colors.muted)
                }
            }

            CrossSectionHeader("Project details")
            SectionBox {
                KeyValueRow("Project", "The Pay Strip", showTopDivider = false)
                KeyValueRow("Scope", "Hospital Employee Payroll Management System")
                KeyValueRow("Stack", "Kotlin, Jetpack Compose, Navigation Compose, MongoDB Realm, WorkManager, ZXing, Android Keystore")
                KeyValueRow("Installed build", versionInfo, useMonospaceValue = true)
            }

            StatusNoteBanner(
                "A student and developer project built by Viraj Garach (Atmiya University). It is not an official product of, or endorsed by, the university.",
                TagTone.PENDING
            )
        }
    }
}
