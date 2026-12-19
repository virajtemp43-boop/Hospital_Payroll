package com.hospitalpayroll.paystrip.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

/**
 * Screen 08 + Page 2 Screen 05: Admin Overview
 */
@Composable
fun AdminHomeScreen(
    snapshot: PayrollAppSnapshot,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenPayrollSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenDepartments: () -> Unit,
    onOpenNewNotice: () -> Unit,
    onOpenExportCenter: () -> Unit,
    onOpenCalculationAudit: () -> Unit,
    onOpenAboutDeveloper: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val activeEmployees = snapshot.employees.filter { !it.archived }
    val archivedCount = snapshot.employees.count { it.archived }
    val alertsCount = snapshot.notices.count { !it.isRead }
    val summary = snapshot.activeSummary
    val excludedCount = summary.pendingCount + summary.blockedCount

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.administration),
            unreadNoticeCount = alertsCount,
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminKpiTile("Active staff", activeEmployees.size.toString(), colors.primary, Modifier.weight(1f))
                AdminKpiTile("Archived", archivedCount.toString(), colors.muted, Modifier.weight(1f))
                AdminKpiTile("Users", snapshot.users.size.toString(), colors.ink, Modifier.weight(1f))
                AdminKpiTile("Alerts", alertsCount.toString(), colors.amber, Modifier.weight(1f))
            }

            CrossSectionHeader("Employees by department")
            SectionBox {
                Department.entries.forEachIndexed { idx, dept ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    val cnt = activeEmployees.count { it.department == dept }
                    KeyValueRow(dept.displayName, "$cnt employees", showTopDivider = false)
                }
            }

            ClipboardChartCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(summary.period.label, style = PayStripTypography.BodyBold, color = colors.ink)
                    HospitalTag(summary.state.displayName, TagTone.PENDING)
                }
                Text(
                    "${summary.includedCount} included, $excludedCount not included • Last import batches: ${snapshot.importBatches.size}",
                    style = PayStripTypography.Caption,
                    color = colors.muted
                )
            }

            StatusNoteBanner("Sign-in from a new phone needs review: Ravi Patel, 16 Dec, 09:14.", TagTone.PENDING)

            CrossSectionHeader("Administration & governance")
            SectionBox {
                AdminMenuRow("Users and roles", "Roles, permissions matrix, device sessions", onOpenUsers, showDivider = false)
                AdminMenuRow("Departments, designations & categories", "Managed hospital organization lists", onOpenDepartments)
                AdminMenuRow("Payroll settings", "Periods, components, rounding, approval", onOpenPayrollSettings)
                AdminMenuRow("Calculation audit", "Verify payroll engine formulas & compliance", onOpenCalculationAudit)
                AdminMenuRow("New notice", "Publish targeted staff payroll announcements", onOpenNewNotice)
                AdminMenuRow("Export center", "Configurable CSV/PDF exports & history", onOpenExportCenter)
                AdminMenuRow("Audit log", "Full chronological change & access log", onOpenAuditLog)
                AdminMenuRow("Notices", "System and payroll notifications", onOpenNotices)
                AdminMenuRow("About developer", "Viraj Garach — Atmiya University (B. Tech IT)", onOpenAboutDeveloper)
            }

            HospitalSceneBanner()
        }
    }
}

@Composable
private fun AdminKpiTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
            Text(label, fontSize = 11.sp, color = colors.muted, maxLines = 1)
        }
    }
}

@Composable
private fun AdminMenuRow(title: String, subtitle: String, onClick: () -> Unit, showDivider: Boolean = true) {
    val colors = LocalPayStripColors.current
    if (showDivider) HorizontalDivider(color = colors.line)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = PayStripTypography.BodyBold, color = colors.ink)
            Text(subtitle, style = PayStripTypography.Caption, color = colors.muted)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
    }
}

/**
 * Screen 09: Users and roles (with PBKDF2 invite password + session revoke/restore)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersAndRolesScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var rolesTab by remember { mutableIntStateOf(0) } // 0 = People, 1 = Permission matrix
    var activeSheet by remember { mutableStateOf<String?>(null) }
    var inviteId by remember { mutableStateOf("") }
    var invitePassword by remember { mutableStateOf("") }
    var inviteRoleIdx by remember { mutableIntStateOf(0) }
    var revokeTargetIdx by remember { mutableIntStateOf(0) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    val roles = listOf(UserRole.EMPLOYEE, UserRole.OPERATOR, UserRole.APPROVER, UserRole.ADMIN)

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.users_and_roles),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            if (rolesTab == 0) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                    TactileButton("Invite user", leadingIcon = Icons.Rounded.PersonAdd, onClick = { activeSheet = "invite" })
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
            FilterTabRow(listOf("People (${snapshot.users.size})", "Permission matrix"), rolesTab) { rolesTab = it }

            if (rolesTab == 0) {
                SectionBox {
                    snapshot.users.forEachIndexed { idx, u ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        var menuExpanded by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(u.avatar, size = 44.dp, photoPath = u.photoPath)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(
                                    if (u.sessionRevoked) "${u.staffId} • Session revoked" else "${u.staffId} • ${u.deviceLabel}",
                                    style = PayStripTypography.Caption,
                                    color = if (u.sessionRevoked) colors.red else colors.muted
                                )
                            }
                            if (u.sessionRevoked) {
                                TextButton(onClick = {
                                    viewModel.restoreDevice(u.userId) { res ->
                                        banner = when (res) {
                                            is ActionResult.Success -> res.message to TagTone.READY
                                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                        }
                                    }
                                }) {
                                    Text("Restore", color = colors.primary)
                                }
                            }
                            Box {
                                OutlinedButton(onClick = { menuExpanded = true }) {
                                    Text(u.role.label, color = colors.ink)
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    modifier = Modifier.background(colors.card)
                                ) {
                                    roles.forEach { role ->
                                        DropdownMenuItem(
                                            text = { Text(role.label, color = colors.ink) },
                                            onClick = {
                                                menuExpanded = false
                                                viewModel.updateUserRole(u.userId, role) { res ->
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
                        }
                    }
                }

                TactileButton("Revoke a lost phone", style = TactileButtonStyle.DANGER, leadingIcon = Icons.Rounded.PhonelinkErase, onClick = { activeSheet = "revoke" })
            } else {
                val matrixRows = listOf(
                    listOf("See own payslip", "Yes", "Yes", "Yes", "Yes"),
                    listOf("Enter payroll inputs", "–", "Yes", "–", "–"),
                    listOf("Edit employee records", "–", "Yes", "–", "Yes"),
                    listOf("Review every employee", "–", "–", "Yes", "–"),
                    listOf("Approve a run*", "–", "–", "Yes*", "–"),
                    listOf("Manage users & roles", "–", "–", "–", "Yes"),
                    listOf("Archive employees", "–", "–", "–", "Yes"),
                    listOf("Export payroll data", "–", "Yes", "Yes", "Yes"),
                    listOf("Read audit log", "–", "–", "Yes", "Yes")
                )
                Surface(shape = RoundedCornerShape(12.dp), color = colors.card, border = BorderStroke(1.dp, colors.line)) {
                    Column(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                        Row(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text("Can do", modifier = Modifier.width(155.dp), style = PayStripTypography.Caption, fontWeight = FontWeight.Bold, color = colors.primary)
                            listOf("Employee", "Operator", "Approver", "Admin").forEach { col ->
                                Text(col, modifier = Modifier.width(74.dp), style = PayStripTypography.Caption, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                        }
                        matrixRows.forEach { row ->
                            HorizontalDivider(color = colors.line)
                            Row(modifier = Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(row[0], modifier = Modifier.width(155.dp), style = PayStripTypography.Caption, color = colors.ink)
                                row.drop(1).forEach { cell ->
                                    Text(
                                        cell,
                                        modifier = Modifier.width(74.dp),
                                        style = PayStripTypography.Caption,
                                        fontWeight = if (cell.startsWith("Yes")) FontWeight.Bold else FontWeight.Normal,
                                        color = if (cell.startsWith("Yes")) colors.green else colors.muted
                                    )
                                }
                            }
                        }
                    }
                }
                Text("* Separation of duties: you can never approve a run you prepared, imported, or modified.", style = PayStripTypography.Caption, color = colors.muted)
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    when (activeSheet) {
        "invite" -> ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Invite user", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Staff ID", inviteId, { inviteId = it }, placeholder = "HSP-1009")
                PayStripDropdownField("Role", roles[inviteRoleIdx].label, roles.map { it.label }) { inviteRoleIdx = it }
                PayStripTextField(
                    "Temporary password (8+ chars, letter + digit)",
                    invitePassword,
                    { invitePassword = it },
                    visualTransformation = PasswordVisualTransformation()
                )
                TactileButton("Send invite", enabled = inviteId.isNotBlank() && invitePassword.length >= 8, onClick = {
                    viewModel.inviteUser(inviteId, roles[inviteRoleIdx], invitePassword) { res ->
                        activeSheet = null
                        inviteId = ""; invitePassword = ""
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                Spacer(Modifier.height(8.dp))
            }
        }
        "revoke" -> {
            val usersList = snapshot.users
            val safeIdx = revokeTargetIdx.coerceIn(0, (usersList.size - 1).coerceAtLeast(0))
            val target = usersList.getOrNull(safeIdx)
            ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Revoke a phone session?", style = PayStripTypography.PageTitle, color = colors.ink)
                    if (usersList.isNotEmpty()) {
                        PayStripDropdownField(
                            label = "User",
                            selectedText = target?.let { "${it.fullName} (${it.deviceLabel})" } ?: "",
                            options = usersList.map { "${it.fullName} (${it.deviceLabel})" },
                            onSelect = { revokeTargetIdx = it }
                        )
                    }
                    Text("The selected user will be blocked until an administrator restores their device.", style = PayStripTypography.Body, color = colors.muted)
                    TactileButton("Revoke", style = TactileButtonStyle.DANGER, onClick = {
                        if (target != null) {
                            viewModel.revokeDevice(target.userId) { res ->
                                activeSheet = null
                                banner = when (res) {
                                    is ActionResult.Success -> res.message to TagTone.READY
                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                }
                            }
                        }
                    })
                    TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

/**
 * Screen 10: Activity log (Audit log)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditLogScreen(
    snapshot: PayrollAppSnapshot,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var filterTab by remember { mutableIntStateOf(0) }
    var selectedEvent by remember { mutableStateOf<AuditEventRecord?>(null) }

    val filtered = remember(snapshot.auditEvents, filterTab) {
        when (filterTab) {
            1 -> snapshot.auditEvents.filter { it.category == AuditCategory.PAYROLL }
            2 -> snapshot.auditEvents.filter { it.category == AuditCategory.ACCESS }
            3 -> snapshot.auditEvents.filter { it.category == AuditCategory.EXPORTS }
            else -> snapshot.auditEvents
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.audit_log),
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
            FilterTabRow(listOf("All", "Payroll", "Access", "Exports"), filterTab) { filterTab = it }

            if (filtered.isEmpty()) {
                StatusNoteBanner("No entries in this filter.", TagTone.PENDING)
            } else {
                SectionBox {
                    filtered.forEachIndexed { idx, ev ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { selectedEvent = ev }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatarCanvas(ev.avatar, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.actionTitle, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text("${ev.actorName}, ${ev.timestampLabel}", style = PayStripTypography.Caption, color = colors.muted)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                        }
                    }
                }
            }
        }
    }

    if (selectedEvent != null) {
        val ev = selectedEvent!!
        ModalBottomSheet(onDismissRequest = { selectedEvent = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(ev.actionTitle, style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Who", ev.actorName, showTopDivider = false)
                    KeyValueRow("When", ev.timestampLabel)
                    KeyValueRow("Period", ev.periodLabel)
                    KeyValueRow("Reference", ev.referenceId, useMonospaceValue = true)
                    KeyValueRow("Details", ev.detailNote)
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedEvent = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 11: Payroll settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollSettingsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val rules = snapshot.rules
    val roundingModes = listOf(RoundingModeSetting.NEAREST_RUPEE, RoundingModeSetting.EXACT_PAISE)
    var roundingIdx by remember(rules) { mutableIntStateOf(roundingModes.indexOf(rules.roundingMode).coerceAtLeast(0)) }
    val sepOptions = listOf("No" to false, "Yes" to true)
    var sepIdx by remember(rules) { mutableIntStateOf(if (rules.preparerMayApprove) 1 else 0) }
    var showConfirmSheet by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.payroll_settings),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton("Save changes", leadingIcon = Icons.Rounded.Save, onClick = { showConfirmSheet = true })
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
            Text("Changes apply from January 2027. Finalized runs never change.", style = PayStripTypography.Body, color = colors.ink)

            CrossSectionHeader("Periods")
            SectionBox {
                KeyValueRow("Cycle", rules.cycleLabel, showTopDivider = false)
                KeyValueRow("Input cut-off", "${rules.cutoffDay}th")
            }

            CrossSectionHeader("Components and rules")
            SectionBox {
                KeyValueRow("Provident fund, sample", "${MoneyFormatter.formatInr(rules.pfFlatAmount)} flat", showTopDivider = false)
                KeyValueRow("Professional tax, sample", "${MoneyFormatter.formatInr(rules.ptFlatAmount)} flat")
                KeyValueRow("Overtime hourly rate", "${MoneyFormatter.formatInr(rules.overtimeHourlyRate)}/hr")
            }

            PayStripDropdownField(
                label = "Net pay rounding",
                selectedText = roundingModes[roundingIdx].displayName,
                options = roundingModes.map { it.displayName },
                onSelect = { roundingIdx = it }
            )

            CrossSectionHeader("Approval and import")
            PayStripDropdownField(
                label = "Preparer may approve",
                selectedText = sepOptions[sepIdx].first,
                options = sepOptions.map { it.first },
                onSelect = { sepIdx = it }
            )
            SectionBox {
                KeyValueRow("Import types", rules.supportedImportTypes, showTopDivider = false)
            }

            Text("Sample rules. Confirm statutory values with a payroll professional.", style = PayStripTypography.Caption, color = colors.muted)

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }

    if (showConfirmSheet) {
        ModalBottomSheet(onDismissRequest = { showConfirmSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Apply from January 2027?", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("The December 2026 run is not affected.", style = PayStripTypography.Body, color = colors.muted)
                TactileButton("Confirm", onClick = {
                    viewModel.savePayrollSettings(roundingModes[roundingIdx], sepOptions[sepIdx].second) { res ->
                        showConfirmSheet = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showConfirmSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 17 + Page 2 Screen 14: Reports (Trend, Department, Gross to net, Attendance + Export Center)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExportCenter: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val summary = snapshot.activeSummary
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var activeTab by remember { mutableIntStateOf(0) } // 0=Trend, 1=Department, 2=Gross to net, 3=Attendance
    var showExportSheet by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val maxDept = remember(summary) { summary.departmentTotals.maxOfOrNull { it.netPayable.toFloat() }?.coerceAtLeast(1f) ?: 1f }
    val novTotal = remember(snapshot.novemberPayslips) {
        snapshot.novemberPayslips.fold(MoneyFormatter.ZERO) { acc, p -> acc.add(p.netPayable) }
    }
    val decAttendance = remember(snapshot.attendanceDays) {
        snapshot.attendanceDays.filter { it.periodId == "2026-12" }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.nav_reports),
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
            FilterTabRow(listOf("Trend", "Department", "Gross to net", "Attendance"), activeTab) { activeTab = it }

            when (activeTab) {
                0 -> {
                    Text("Payroll net by month, ₹. October and November cover 48 finalized staff. ${summary.period.label} is ${summary.state.displayName.lowercase()} with ${summary.includedCount}.", style = PayStripTypography.Body, color = colors.ink)
                    val octTotal = MoneyFormatter.ofRupees(1533750)
                    val months = listOf(
                        "October 2026 (48 paid)" to octTotal,
                        "November 2026 (48 paid)" to novTotal,
                        "${summary.period.label} (${summary.state.displayName.lowercase()}, ${summary.includedCount})" to summary.netPayableTotal
                    )
                    val maxMonth = months.maxOf { it.second.toFloat() }.coerceAtLeast(1f)
                    SectionBox {
                        months.forEachIndexed { idx, (label, amt) ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text(MoneyFormatter.formatInr(amt, includePaise), style = PayStripTypography.BodyBold, color = colors.ink)
                                }
                                val frac = (amt.toFloat() / maxMonth).coerceIn(0.04f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(10.dp)
                                        .background(if (idx == 2) colors.amber else colors.primary, RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
                1 -> {
                    Text(
                        "Net payable by department, ${summary.period.label} (${summary.includedCount} included), ₹.",
                        style = PayStripTypography.Body,
                        color = colors.ink
                    )
                    SectionBox {
                        summary.departmentTotals.sortedByDescending { it.netPayable }.forEachIndexed { idx, dept ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${dept.department.displayName} (${dept.staffCount})", style = PayStripTypography.BodyBold, color = colors.ink)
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
                }
                2 -> {
                    Text("How ${summary.period.label} gross pay becomes net pay (${summary.includedCount} employees), ₹.", style = PayStripTypography.Body, color = colors.ink)
                    SectionBox {
                        KeyValueRow("Recurring pay", MoneyFormatter.formatInr(summary.recurringPayTotal, includePaise), showTopDivider = false)
                        KeyValueRow("Overtime this period", MoneyFormatter.formatInr(summary.overtimeTotal, includePaise))
                        KeyValueRow("Gross earnings", MoneyFormatter.formatInr(summary.grossEarningsTotal, includePaise))
                        KeyValueRow("Provident fund (sample)", "−${MoneyFormatter.formatInr(summary.pfTotal, includePaise)}", valueColor = colors.red)
                        KeyValueRow("Professional tax (sample)", "−${MoneyFormatter.formatInr(summary.ptTotal, includePaise)}", valueColor = colors.red)
                        KeyValueRow("Unpaid leave", "−${MoneyFormatter.formatInr(summary.unpaidLeaveTotal, includePaise)}", valueColor = colors.red)
                        KeyValueRow("Net payable", MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), valueColor = colors.primary)
                    }
                }
                else -> {
                    Text("Recorded staff-days (1–15 December 2026 sample). Missing data stays 'Not recorded' and is not counted as absence.", style = PayStripTypography.Body, color = colors.ink)
                    SectionBox {
                        KeyValueRow("Present", decAttendance.count { it.state == AttendanceDayState.PRESENT }.toString(), showTopDivider = false)
                        KeyValueRow("Weekly off", decAttendance.count { it.state == AttendanceDayState.WEEKLY_OFF }.toString())
                        KeyValueRow("Paid leave", decAttendance.count { it.state == AttendanceDayState.PAID_LEAVE }.toString())
                        KeyValueRow("Unpaid leave", decAttendance.count { it.state == AttendanceDayState.UNPAID_LEAVE }.toString())
                        KeyValueRow("Absent", decAttendance.count { it.state == AttendanceDayState.ABSENT }.toString())
                        KeyValueRow("Not recorded (not absence)", decAttendance.count { it.state == AttendanceDayState.NOT_RECORDED }.toString())
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TactileButton("Quick CSV", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.FileDownload, modifier = Modifier.weight(1f), onClick = { showExportSheet = true })
            TactileButton("Export center", leadingIcon = Icons.Rounded.TableChart, modifier = Modifier.weight(1.2f), onClick = onOpenExportCenter)
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Export report", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("The file contains salary details. Share it only with authorised staff.", style = PayStripTypography.Body, color = colors.muted)
                TactileButton("Export CSV", onClick = {
                    showExportSheet = false
                    viewModel.exportPayrollReportCsv(context) { msg ->
                        banner = msg to TagTone.READY
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showExportSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
