package com.hospitalpayroll.paystrip.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
 * Screen 08: Admin home
 */
@Composable
fun AdminHomeScreen(
    snapshot: PayrollAppSnapshot,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenPayrollSettings: () -> Unit,
    onOpenAuditLog: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = stringResource(R.string.administration),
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
            StatusNoteBanner("A sign-in from a new phone needs review: Ravi Patel, 16 Dec, 09:14.", TagTone.PENDING)

            SectionBox {
                AdminMenuRow("Users and roles", "Who can see and do what", onOpenUsers, showDivider = false)
                AdminMenuRow("Payroll settings", "Periods, components, approval", onOpenPayrollSettings)
                AdminMenuRow("Audit log", "Changes and access", onOpenAuditLog)
                AdminMenuRow("Notices", "System and payroll notifications", onOpenNotices)
            }

            Spacer(Modifier.weight(1f, fill = false))
            HospitalSceneBanner()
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
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton("Invite user", leadingIcon = Icons.Rounded.PersonAdd, onClick = { activeSheet = "invite" })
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

            CrossSectionHeader("What each role can do")
            SectionBox {
                listOf(UserRole.OPERATOR, UserRole.APPROVER, UserRole.ADMIN, UserRole.EMPLOYEE).forEachIndexed { idx, r ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(r.label, style = PayStripTypography.BodyBold, color = colors.ink)
                        Text(r.summary, style = PayStripTypography.Caption, color = colors.muted)
                    }
                }
            }

            TactileButton("Revoke a lost phone", style = TactileButtonStyle.DANGER, leadingIcon = Icons.Rounded.PhonelinkErase, onClick = { activeSheet = "revoke" })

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
 * Screen 17: Reports
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val summary = snapshot.activeSummary
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var activeTab by remember { mutableIntStateOf(0) }
    var showExportSheet by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val maxDept = remember(summary) { summary.departmentTotals.maxOfOrNull { it.netPayable.toFloat() }?.coerceAtLeast(1f) ?: 1f }
    val novTotal = remember(snapshot.novemberPayslips) {
        snapshot.novemberPayslips.fold(MoneyFormatter.ZERO) { acc, p -> acc.add(p.netPayable) }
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FilterTabRow(listOf("Department", "Monthly", "Components"), activeTab) { activeTab = it }

            when (activeTab) {
                0 -> {
                    Text(
                        "Net payable by department, ${summary.period.label} (${summary.state.displayName.lowercase()}), ${summary.includedCount} employees, ₹.",
                        style = PayStripTypography.Body,
                        color = colors.ink
                    )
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
                }
                1 -> {
                    Text("Net payroll by month, ₹. ${summary.period.label} has ${summary.includedCount} of ${summary.totalStaffCount}.", style = PayStripTypography.Body, color = colors.ink)
                    val octTotal = MoneyFormatter.ofRupees(1533750)
                    val months = listOf(
                        "October, 48" to octTotal,
                        "November, 48" to novTotal,
                        "${summary.period.label} (${summary.state.displayName.lowercase()}), ${summary.includedCount}" to summary.netPayableTotal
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
                                        .background(Color(0xFF0A6E69), RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
                2 -> {
                    Text("${summary.period.label}, ${summary.includedCount} employees.", style = PayStripTypography.Body, color = colors.ink)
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
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            TactileButton("Export", style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.FileDownload, onClick = { showExportSheet = true })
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
