package com.hospitalpayroll.paystrip.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.engine.InputValidationEngine
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalLanguageCode
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.LocalizationDigits
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
import java.math.BigDecimal

/**
 * Screen 08 (Phase 2 Upgraded): Admin home overview with KPI cards, governance alerts, and full tools.
 */
@Composable
fun AdminHomeScreen(
    snapshot: PayrollAppSnapshot,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenPayrollSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenDepartments: () -> Unit = {},
    onOpenNoticeComposer: () -> Unit = {},
    onOpenExportCenter: () -> Unit = {},
    onOpenCalculationAudit: () -> Unit = {},
    onOpenPayments: () -> Unit = {},
    onOpenNewRun: () -> Unit = {},
    onOpenPayrollRun: () -> Unit = {},
    onOpenPayrollInputs: () -> Unit = {},
    onOpenFinalizeLock: () -> Unit = {},
    onOpenExceptions: () -> Unit = {},
    onOpenArrears: () -> Unit = {},
    onOpenPayQuestions: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenRecognition: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val colors = LocalPayStripColors.current
    val activeCount = snapshot.employees.count { !it.isArchived }
    val archivedCount = snapshot.employees.count { it.isArchived }
    val multiRoleCount = snapshot.users.count { it.effectiveRoles.size > 1 }
    val pendingCorrections = snapshot.attendanceCorrections.count { it.status == AttendanceCorrectionStatus.SUBMITTED }
    val revokedCount = snapshot.users.count { it.sessionRevoked }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.admin_overview),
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard(
                    label = appStr(R.string.active_employees),
                    value = "$activeCount",
                    subtitle = "$archivedCount ${appStr(R.string.archived).lowercase()}",
                    icon = Icons.Rounded.Groups,
                    accent = colors.primary,
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    label = appStr(R.string.users_and_roles),
                    value = "${snapshot.users.size}",
                    subtitle = localizedText("$multiRoleCount multi-role • $revokedCount revoked", "$multiRoleCount મલ્ટી-રોલ • $revokedCount રદ"),
                    icon = Icons.Rounded.VerifiedUser,
                    accent = colors.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard(
                    label = appStr(R.string.departments),
                    value = "${snapshot.departments.count { it.active }}",
                    subtitle = "${snapshot.designations.size} ${appStr(R.string.designations).lowercase()}",
                    icon = Icons.Rounded.AccountTree,
                    accent = colors.green,
                    modifier = Modifier.weight(1f)
                )
                val openQueueCount = pendingCorrections + snapshot.noticesForCurrentUser().count { !it.isRead }
                AdminKpiCard(
                    label = localizedText("Open alerts", "ખુલ્લી ચેતવણીઓ"),
                    value = "$openQueueCount",
                    subtitle = localizedText("$pendingCorrections attendance reqs", "$pendingCorrections હાજરી વિનંતી"),
                    icon = Icons.Rounded.NotificationsActive,
                    accent = if (openQueueCount > 0) colors.amber else colors.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (revokedCount > 0 || pendingCorrections > 0) {
                StatusNoteBanner(
                    localizedText(
                        "Governance queue: $pendingCorrections pending attendance correction(s) and $revokedCount revoked device session(s) need attention.",
                        "ગવર્નન્સ કતાર: $pendingCorrections બાકી હાજરી સુધારા અને $revokedCount રદ કરેલ ઉપકરણ સત્ર પર ધ્યાન આપવું જરૂરી છે."
                    ),
                    TagTone.PENDING
                )
            } else {
                StatusNoteBanner(
                    localizedText(
                        "CityCare admin setup & controls: ${snapshot.departments.size} departments active • ${snapshot.activePeriod.label} (${snapshot.activeRun.state.localizedLabel()}).",
                        "સિટી કેર એડમિન નિયંત્રણો: ${snapshot.departments.size} વિભાગો સક્રિય • ${snapshot.activePeriod.label}."
                    ),
                    TagTone.READY
                )
            }

            val activeRolePerms = snapshot.rolePermissions[snapshot.currentUser?.activeRole ?: UserRole.ADMIN].orEmpty()

            val hasPayrollOps = Permission.CREATE_PAYROLL_RUN in activeRolePerms ||
                Permission.CALCULATE_PAYROLL in activeRolePerms ||
                Permission.VIEW_EMPLOYEE_PAYROLL in activeRolePerms ||
                Permission.ENTER_MANUAL_INPUTS in activeRolePerms ||
                Permission.IMPORT_FILES in activeRolePerms ||
                Permission.EDIT_ATTENDANCE_INPUTS in activeRolePerms ||
                Permission.FINALIZE_LOCK_PAYROLL in activeRolePerms ||
                Permission.RECORD_PAYMENTS in activeRolePerms ||
                Permission.REVIEW_EXCEPTIONS in activeRolePerms ||
                Permission.MANAGE_ARREARS in activeRolePerms ||
                Permission.ANSWER_PAY_QUESTIONS in activeRolePerms

            if (hasPayrollOps) {
                CrossSectionHeader(localizedText("Payroll operations", "પેરોલ કામગીરી"))
                SectionBox {
                    var opFirst = true
                    if (Permission.CREATE_PAYROLL_RUN in activeRolePerms) {
                        AdminMenuRow(
                            title = appStr(R.string.new_payroll_run),
                            subtitle = localizedText("Open a new monthly payroll run (28–31 days)", "નવો માસિક પેરોલ રન શરૂ કરો"),
                            onClick = onOpenNewRun,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.AddCircleOutline
                        )
                        opFirst = false
                    }
                    if (Permission.ENTER_MANUAL_INPUTS in activeRolePerms ||
                        Permission.IMPORT_FILES in activeRolePerms ||
                        Permission.EDIT_ATTENDANCE_INPUTS in activeRolePerms
                    ) {
                        AdminMenuRow(
                            title = appStr(R.string.payroll_inputs),
                            subtitle = localizedText("Manual days, calendar sync & CSV/XLSX import", "દિવસો, કેલેન્ડર સિંક અને CSV/XLSX આયાત"),
                            onClick = onOpenPayrollInputs,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.EditNote
                        )
                        opFirst = false
                    }
                    if (Permission.CALCULATE_PAYROLL in activeRolePerms || Permission.VIEW_EMPLOYEE_PAYROLL in activeRolePerms) {
                        AdminMenuRow(
                            title = localizedText("Payroll run & calculation", "પેરોલ રન અને ગણતરી"),
                            subtitle = "${snapshot.activePeriod.label} • ${MoneyFormatter.formatInr(snapshot.activeSummary.netPayableTotal)}",
                            onClick = onOpenPayrollRun,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.Calculate
                        )
                        opFirst = false
                    }
                    if (Permission.FINALIZE_LOCK_PAYROLL in activeRolePerms) {
                        AdminMenuRow(
                            title = localizedText("Approve & lock payroll", "પેરોલ મંજૂર અને લોક કરો"),
                            subtitle = localizedText("${snapshot.activePeriod.label} • Status: ${snapshot.activeRun.state.localizedLabel()}", "${snapshot.activePeriod.label} • સ્થિતિ: ${snapshot.activeRun.state.localizedLabel()}"),
                            onClick = onOpenFinalizeLock,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.Lock,
                            iconBg = if (snapshot.activeRun.state == PayrollRunState.FINALIZED_LOCKED) colors.green.copy(alpha = 0.14f) else colors.amber.copy(alpha = 0.14f),
                            iconTint = if (snapshot.activeRun.state == PayrollRunState.FINALIZED_LOCKED) colors.green else colors.amber
                        )
                        opFirst = false
                    }
                    if (Permission.RECORD_PAYMENTS in activeRolePerms) {
                        AdminMenuRow(
                            title = appStr(R.string.payments),
                            subtitle = localizedText("Record & lock salary payment batches", "પગાર ચુકવણી બેચ નોંધો અને PAID લોક કરો"),
                            onClick = onOpenPayments,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.Payments,
                            iconBg = colors.green.copy(alpha = 0.14f),
                            iconTint = colors.green
                        )
                        opFirst = false
                    }
                    if (Permission.REVIEW_EXCEPTIONS in activeRolePerms || Permission.REVIEW_CORRECTION_REQUESTS in activeRolePerms) {
                        val exCount = snapshot.activeSummary.pendingCount + snapshot.activeSummary.blockedCount
                        AdminMenuRow(
                            title = localizedText("Exceptions & attendance requests", "અપવાદો અને હાજરી વિનંતીઓ"),
                            subtitle = localizedText("$exCount run exception(s) • $pendingCorrections correction(s)", "$exCount અપવાદો • $pendingCorrections સુધારા"),
                            onClick = onOpenExceptions,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.Checklist
                        )
                        opFirst = false
                    }
                    if (Permission.MANAGE_ARREARS in activeRolePerms) {
                        AdminMenuRow(
                            title = appStr(R.string.arrears),
                            subtitle = localizedText("${snapshot.arrears.size} adjustment(s) on record", "${snapshot.arrears.size} એરિયર્સ નોંધાયેલ"),
                            onClick = onOpenArrears,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.Update
                        )
                        opFirst = false
                    }
                    if (Permission.ANSWER_PAY_QUESTIONS in activeRolePerms) {
                        val openQueries = snapshot.payQuestions.count { !it.answered }
                        AdminMenuRow(
                            title = appStr(R.string.pay_questions),
                            subtitle = localizedText("$openQueries open employee query(s)", "$openQueries ખુલ્લા પ્રશ્નો"),
                            onClick = onOpenPayQuestions,
                            showDivider = !opFirst,
                            icon = Icons.Rounded.Forum
                        )
                    }
                }
            }

            CrossSectionHeader(appStr(R.string.org_and_setup))
            SectionBox {
                var orgFirst = true
                if (Permission.MANAGE_DEPARTMENTS in activeRolePerms) {
                    AdminMenuRow(
                        localizedText("Departments, designations & pay rules", "વિભાગો, હોદ્દાઓ અને પગાર નિયમો"),
                        localizedText("${snapshot.departments.size} depts • Dept × Category salary matrix", "${snapshot.departments.size} વિભાગો • વિભાગ × શ્રેણી પગાર"),
                        onOpenDepartments, showDivider = !orgFirst, icon = Icons.Rounded.AccountTree
                    )
                    orgFirst = false
                }
                if (Permission.MANAGE_USERS_ROLES in activeRolePerms) {
                    AdminMenuRow(
                        localizedText("Users, multi-role & permission matrix", "વપરાશકર્તાઓ, ભૂમિકાઓ અને પરવાનગી મેટ્રિક્સ"),
                        localizedText("Assign roles, edit permissions & device sessions", "ભૂમિકાઓ, પરવાનગીઓ અને સત્રો"),
                        onOpenUsers, showDivider = !orgFirst, icon = Icons.Rounded.AdminPanelSettings
                    )
                    orgFirst = false
                }
                if (Permission.MANAGE_NOTICES in activeRolePerms) {
                    AdminMenuRow(
                        localizedText("Compose hospital notice", "હોસ્પિટલ સૂચના લખો"),
                        localizedText("Audience, priority, expiry & acknowledgement", "શ્રોતા, પ્રાથમિકતા, અવધિ અને સ્વીકૃતિ"),
                        onOpenNoticeComposer, showDivider = !orgFirst, icon = Icons.Rounded.Campaign
                    )
                    orgFirst = false
                }
                AdminMenuRow(
                    appStr(R.string.notices),
                    localizedText("Review active notices (${snapshot.noticesForCurrentUser().count { !it.isRead }} unread)", "સક્રિય સૂચનાઓ જુઓ (${snapshot.noticesForCurrentUser().count { !it.isRead }} ન વાંચેલ)"),
                    onOpenNotices, showDivider = !orgFirst, icon = Icons.Rounded.Notifications
                )
            }

            CrossSectionHeader(appStr(R.string.payroll_controls_exports_audit))
            SectionBox {
                var ctrlFirst = true
                if (Permission.EXPORT_RECORDS in activeRolePerms) {
                    AdminMenuRow(
                        appStr(R.string.export_center),
                        localizedText("CSV, Excel (.xlsx), PDF, Print & 11 datasets", "CSV, Excel (.xlsx), PDF, પ્રિન્ટ અને 11 ડેટાસેટ"),
                        onOpenExportCenter, showDivider = !ctrlFirst, icon = Icons.Rounded.TableView
                    )
                    ctrlFirst = false
                }
                if (Permission.MANAGE_PAYROLL_SETTINGS in activeRolePerms) {
                    AdminMenuRow(
                        appStr(R.string.payroll_settings),
                        "${appStr(R.string.payroll_settings_sub)} (${snapshot.rules.roundingMode.localizedLabel()})",
                        onOpenPayrollSettings, showDivider = !ctrlFirst, icon = Icons.Rounded.Tune
                    )
                    ctrlFirst = false
                }
                AdminMenuRow(
                    appStr(R.string.calculation_audit),
                    localizedText("Verified rules & formula checks (${snapshot.calculationAuditFindings.size} items)", "ચકાસાયેલ નિયમો અને સૂત્ર તપાસ (${snapshot.calculationAuditFindings.size})"),
                    onOpenCalculationAudit, showDivider = !ctrlFirst, icon = Icons.Rounded.FactCheck
                )
                ctrlFirst = false
                if (Permission.VIEW_AUDIT_LOG in activeRolePerms) {
                    AdminMenuRow(appStr(R.string.audit_log), appStr(R.string.audit_log_sub), onOpenAuditLog, icon = Icons.Rounded.History)
                }
                if (Permission.VIEW_REPORTS in activeRolePerms) {
                    AdminMenuRow(
                        appStr(R.string.nav_reports),
                        localizedText("Trend, department bars, waterfall & attendance mix", "વલણ, વિભાગ બાર, વોટરફોલ અને હાજરી"),
                        onOpenReports, icon = Icons.Rounded.BarChart
                    )
                }
                if (Permission.MANAGE_RECOGNITION in activeRolePerms) {
                    AdminMenuRow(
                        appStr(R.string.appreciation_recognition),
                        localizedText("Manage hospital non-pay awards", "હોસ્પિટલ પ્રશંસા પુરસ્કારો સંચાલિત કરો"),
                        onOpenRecognition, icon = Icons.Rounded.WorkspacePremium
                    )
                }
                AdminMenuRow(appStr(R.string.about_developer), "Viraj Garach • Atmiya University", onOpenAbout, icon = Icons.Rounded.Info)
            }

            Spacer(Modifier.height(4.dp))
            HospitalSceneBanner()
        }
    }
}

@Composable
private fun AdminKpiCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Analytics,
    accent: Color = LocalPayStripColors.current.primary
) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = PayStripTypography.Caption, color = colors.muted, maxLines = 1, modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.padding(5.dp).size(16.dp)
                    )
                }
            }
            Text(value.locDigits(), style = PayStripTypography.AmountLarge, color = colors.ink)
            Text(subtitle.locDigits(), style = PayStripTypography.Caption, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AdminMenuRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    icon: ImageVector = Icons.Rounded.ChevronRight,
    iconBg: Color? = null,
    iconTint: Color? = null
) {
    val colors = LocalPayStripColors.current
    if (showDivider) HorizontalDivider(color = colors.line)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = iconBg ?: colors.primary.copy(alpha = 0.12f),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint ?: colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title.locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
            Text(subtitle.locDigits(), style = PayStripTypography.Caption, color = colors.muted)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
    }
}

/**
 * Screen 09 (Phase 2 Upgraded): Users and Multi-Role Access Management + Permission Matrix + SoD checks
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
    val currentUser = snapshot.currentUser
    var activeSheet by remember { mutableStateOf<String?>(null) }
    var editingUser by remember { mutableStateOf<UserAccount?>(null) }
    var draftRoles by remember { mutableStateOf<Set<UserRole>>(emptySet()) }
    var inviteId by remember { mutableStateOf("") }
    var invitePassword by remember { mutableStateOf("") }
    var inviteRoleIdx by remember { mutableIntStateOf(0) }
    var revokeTargetIdx by remember { mutableIntStateOf(0) }
    var showMatrix by remember { mutableStateOf(false) }
    var draftMatrix by remember(snapshot.rolePermissions) { mutableStateOf(snapshot.rolePermissions) }
    var showMatrixConfirm by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    val roles = listOf(UserRole.EMPLOYEE, UserRole.OPERATOR, UserRole.ADMIN)

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.users_multi_role),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(appStr(R.string.invite_user), leadingIcon = Icons.Rounded.PersonAdd, onClick = { activeSheet = "invite" })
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
                SectionBox {
                snapshot.users.forEachIndexed { idx, u ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    val isSelf = currentUser?.userId == u.userId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingUser = u
                                draftRoles = u.effectiveRoles
                                activeSheet = "edit_roles"
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StaffAvatarCanvas(u.avatar, size = 44.dp, photoPath = u.photoPath)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSelf) "${u.fullName} (You)" else u.fullName,
                                style = PayStripTypography.BodyBold,
                                color = colors.ink
                            )
                            Text(
                                text = "${u.staffId} • ${u.rolesSummary}",
                                style = PayStripTypography.Caption,
                                color = colors.primary
                            )
                            Text(
                                text = if (u.sessionRevoked) "Session revoked" else "${u.registeredDevices.size} device(s) • ${u.deviceLabel}",
                                style = PayStripTypography.Caption,
                                color = if (u.sessionRevoked) colors.red else colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                                Text("Restore", color = colors.primary, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(onClick = {
                                editingUser = u
                                draftRoles = u.effectiveRoles
                                activeSheet = "edit_roles"
                            }) {
                                Text(if (u.effectiveRoles.size > 1) "${u.effectiveRoles.size} roles" else u.activeRole.label, color = colors.ink)
                            }
                        }
                    }
                }
            }

            TactileButton(
                text = if (showMatrix) "Hide permission matrix" else "Show role permission matrix",
                modifier = Modifier.demoTarget("demo_permission_matrix"),
                style = TactileButtonStyle.SECONDARY,
                leadingIcon = Icons.Rounded.GridView,
                onClick = { showMatrix = !showMatrix }
            )

            if (showMatrix) {
                CrossSectionHeader("Role Permission Matrix (Admin-Editable)")
                StatusNoteBanner(
                    localizedText(
                        "Operator toggles cover Payroll & Attendance only. Adding/editing employee HR profiles and governance stay Admin-only.",
                        "ઓપરેટર મેટ્રિક્સ ફક્ત પેરોલ અને હાજરી માટે છે. કર્મચારી HR ફેરફારો અને એડમિન નિયમો ફક્ત એડમિન માટે લોક રહે છે."
                    ),
                    TagTone.PENDING
                )
                SectionBox {
                    data class CapabilityRow(val title: String, val subtitle: String, val perms: Set<Permission>)
                    val capabilityGroups = listOf(
                        CapabilityRow(
                            "Own payslips & calendar",
                            "View own My Pay slips & personal attendance",
                            setOf(Permission.VIEW_OWN_PAYSLIP)
                        ),
                        CapabilityRow(
                            "View employee personal details",
                            "See email, phone, bank, PAN & IDs in Employee File",
                            setOf(Permission.VIEW_EMPLOYEE_DETAILS)
                        ),
                        CapabilityRow(
                            "View staff payroll & past payslips",
                            "See directory salary figures & all past payslips",
                            setOf(Permission.VIEW_EMPLOYEE_PAYROLL)
                        ),
                        CapabilityRow(
                            "Create new payroll runs",
                            "Open new monthly payroll periods",
                            setOf(Permission.CREATE_PAYROLL_RUN)
                        ),
                        CapabilityRow(
                            "Payroll inputs & attendance sync",
                            "Manual days, calendar sync & OT entries",
                            setOf(Permission.ENTER_MANUAL_INPUTS, Permission.EDIT_ATTENDANCE_INPUTS, Permission.EDIT_SALARY_STRUCTURES)
                        ),
                        CapabilityRow(
                            "CSV / XLSX spreadsheet import",
                            "Upload & validate bulk attendance spreadsheets",
                            setOf(Permission.IMPORT_FILES)
                        ),
                        CapabilityRow(
                            "Calculation preview & exceptions",
                            "Run salary calculation & resolve blockers",
                            setOf(Permission.CALCULATE_PAYROLL, Permission.REVIEW_EXCEPTIONS)
                        ),
                        CapabilityRow(
                            "Approve & lock payroll run",
                            "Finalize period & release payslips to staff",
                            setOf(Permission.FINALIZE_LOCK_PAYROLL, Permission.ISSUE_PAYSLIPS)
                        ),
                        CapabilityRow(
                            "Record & lock PAID batches",
                            "Record salary payments with biometric lock",
                            setOf(Permission.RECORD_PAYMENTS)
                        ),
                        CapabilityRow(
                            "Arrears, queries & requests",
                            "Manage adjustments, queries & corrections",
                            setOf(Permission.MANAGE_ARREARS, Permission.ANSWER_PAY_QUESTIONS, Permission.REVIEW_CORRECTION_REQUESTS)
                        ),
                        CapabilityRow(
                            "Reports & data exports",
                            "Analytics charts & CSV / XLSX / PDF exports",
                            setOf(Permission.VIEW_REPORTS, Permission.EXPORT_RECORDS)
                        ),
                        CapabilityRow(
                            "Add & edit employees (HR)",
                            "Admin HR: add staff, edit profile, bank & archive",
                            setOf(Permission.EDIT_EMPLOYEE_PAYROLL, Permission.ARCHIVE_DELETE_EMPLOYEE)
                        ),
                        CapabilityRow(
                            "Admin governance & audit",
                            "Depts, salary rules, users, settings, notices & audit",
                            setOf(Permission.MANAGE_DEPARTMENTS, Permission.MANAGE_USERS_ROLES, Permission.MANAGE_PAYROLL_SETTINGS, Permission.MANAGE_NOTICES, Permission.MANAGE_RECOGNITION, Permission.VIEW_AUDIT_LOG)
                        )
                    )
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Capability", style = PayStripTypography.Caption, fontWeight = FontWeight.Bold, color = colors.ink, modifier = Modifier.weight(1.7f))
                        listOf("EMP", "OPR", "ADM").forEach { col ->
                            Box(modifier = Modifier.weight(0.6f), contentAlignment = Alignment.Center) {
                                Text(col, style = PayStripTypography.Caption, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                        }
                    }
                    capabilityGroups.forEach { group ->
                        HorizontalDivider(color = colors.line)
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1.7f).padding(end = 6.dp)) {
                                Text(group.title, style = PayStripTypography.Caption, fontWeight = FontWeight.SemiBold, color = colors.ink)
                                Text(group.subtitle, style = PayStripTypography.Caption.copy(fontSize = 11.sp), color = colors.muted)
                            }
                            roles.forEach { r ->
                                val eligible = group.perms.all { RolePermissionPolicy.isRoleEligibleForPermission(r, it) }
                                if (!eligible) {
                                    Box(modifier = Modifier.weight(0.6f), contentAlignment = Alignment.Center) {
                                        Text("—", style = PayStripTypography.BodyBold, color = colors.muted)
                                    }
                                } else {
                                    val currentSet = draftMatrix[r].orEmpty()
                                    val checked = group.perms.all { it in currentSet }
                                    val hasMandatory = group.perms.any { RolePermissionPolicy.isMandatoryPermission(r, it) }
                                    Box(modifier = Modifier.weight(0.6f), contentAlignment = Alignment.Center) {
                                        Checkbox(
                                            checked = checked,
                                            enabled = !hasMandatory,
                                            onCheckedChange = { enable ->
                                                val nextForRole = if (enable) {
                                                    currentSet + group.perms
                                                } else {
                                                    (currentSet - group.perms) + RolePermissionPolicy.mandatoryPermissionsFor(r)
                                                }
                                                draftMatrix = draftMatrix + (r to nextForRole)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TactileButton(
                        text = localizedText("Reset defaults", "ડિફૉલ્ટ રીસેટ"),
                        style = TactileButtonStyle.SECONDARY,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            viewModel.resetRolePermissionMatrix { res ->
                                banner = when (res) {
                                    is ActionResult.Success -> res.message to TagTone.READY
                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                }
                            }
                        }
                    )
                    TactileButton(
                        text = localizedText("Save matrix", "મેટ્રિક્સ સાચવો"),
                        modifier = Modifier.weight(1f),
                        onClick = { showMatrixConfirm = true }
                    )
                }
            }

            TactileButton("Revoke a lost phone", style = TactileButtonStyle.DANGER, leadingIcon = Icons.Rounded.PhonelinkErase, onClick = { activeSheet = "revoke" })
            Spacer(Modifier.height(24.dp))
            }
            FloatingFeedbackBanner(
                banner = banner,
                onDismiss = { banner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showMatrixConfirm) {
        AppLockConfirmSheet(
            title = localizedText("Save Role Permission Matrix?", "ભૂમિકા પરવાનગી મેટ્રિક્સ સાચવવું?"),
            subtitle = localizedText(
                "Applies updated Employee, Operator & Admin permissions immediately across UI & repository guards.",
                "કર્મચારી, ઓપરેટર અને એડમિન પરવાનગીઓ તરત જ લાગુ થશે."
            ),
            confirmButtonText = localizedText("Confirm & Save", "પુષ્ટિ કરો અને સાચવો"),
            appLockEnabled = snapshot.preferences.appLockEnabled,
            onVerifyPassword = { pw, cb -> viewModel.verifyPasswordForAppLock(pw, cb) },
            onConfirm = {
                showMatrixConfirm = false
                viewModel.saveRolePermissionMatrix(draftMatrix) { res ->
                    banner = when (res) {
                        is ActionResult.Success -> res.message to TagTone.READY
                        is ActionResult.Failure -> res.message to TagTone.BLOCKED
                    }
                }
            },
            onDismiss = { showMatrixConfirm = false }
        )
    }

    when (activeSheet) {
        "edit_roles" -> editingUser?.let { target ->
            val isSelf = currentUser?.userId == target.userId
            ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Roles for ${target.fullName}", style = PayStripTypography.PageTitle, color = colors.ink)
                    if (isSelf) {
                        StatusNoteBanner("Admins cannot modify their own roles. Ask another Admin.", TagTone.BLOCKED)
                    }
                    roles.forEach { r ->
                        val checked = r in draftRoles
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isSelf) {
                                    draftRoles = if (checked) (draftRoles - r) else (draftRoles + r)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                enabled = !isSelf,
                                onCheckedChange = { on -> draftRoles = if (on) (draftRoles + r) else (draftRoles - r) }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.label, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(r.summary, style = PayStripTypography.Caption, color = colors.muted)
                            }
                        }
                    }
                    TactileButton("Save role set", enabled = !isSelf && draftRoles.isNotEmpty(), onClick = {
                        viewModel.updateUserRoles(target.userId, draftRoles) { res ->
                            activeSheet = null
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
        }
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
            title = appStr(R.string.audit_log),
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
            FilterTabRow(
                listOf(
                    appStr(R.string.all),
                    appStr(R.string.nav_payroll),
                    localizedText("Access", "ઍક્સેસ"),
                    appStr(R.string.nav_exports)
                ),
                filterTab
            ) { filterTab = it }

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
                    KeyValueRow(appStr(R.string.audit_who), ev.actorName, showTopDivider = false)
                    KeyValueRow(appStr(R.string.audit_when), ev.timestampLabel)
                    KeyValueRow(appStr(R.string.audit_period), ev.periodLabel)
                    KeyValueRow(appStr(R.string.audit_reference), ev.referenceId, useMonospaceValue = true)
                    KeyValueRow(appStr(R.string.audit_details), ev.detailNote)
                }
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { selectedEvent = null })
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
    var cutoffDayText by remember(rules) { mutableStateOf(rules.cutoffDay.toString()) }
    var pfFlatText by remember(rules) { mutableStateOf(rules.pfFlatAmount.stripTrailingZeros().toPlainString()) }
    var ptFlatText by remember(rules) { mutableStateOf(rules.ptFlatAmount.stripTrailingZeros().toPlainString()) }
    var otRateText by remember(rules) { mutableStateOf(rules.overtimeHourlyRate.stripTrailingZeros().toPlainString()) }
    val roundingModes = listOf(RoundingModeSetting.NEAREST_RUPEE, RoundingModeSetting.EXACT_PAISE)
    var roundingIdx by remember(rules) { mutableIntStateOf(roundingModes.indexOf(rules.roundingMode).coerceAtLeast(0)) }
    var showConfirmSheet by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.payroll_settings),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(appStr(R.string.save_changes), leadingIcon = Icons.Rounded.Save, onClick = {
                    when (
                        val check = InputValidationEngine.validatePayrollSettings(
                            cutoffDayRaw = cutoffDayText,
                            pfFlatRaw = pfFlatText,
                            ptFlatRaw = ptFlatText,
                            overtimeRateRaw = otRateText
                        )
                    ) {
                        is InputValidationEngine.PayrollSettingsValidation.Invalid -> {
                            banner = check.message to TagTone.BLOCKED
                        }
                        is InputValidationEngine.PayrollSettingsValidation.Valid -> {
                            banner = null
                            showConfirmSheet = true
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StatusNoteBanner(
                    appStr(R.string.settings_policy_banner_fmt, rules.version),
                    TagTone.PENDING
                )

            CrossSectionHeader(appStr(R.string.section_periods))
            SectionBox {
                KeyValueRow(appStr(R.string.cycle), rules.cycleLabel, showTopDivider = false)
            }
            PayStripTextField(
                label = appStr(R.string.cutoff_day_label),
                value = cutoffDayText,
                onValueChange = { cutoffDayText = it.filter { ch -> ch.isDigit() }.take(2); banner = null },
                placeholder = "25",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                leadingIcon = Icons.Rounded.Event
            )

            CrossSectionHeader(appStr(R.string.section_components_rules))
            PayStripTextField(
                label = appStr(R.string.pf_flat_label),
                value = pfFlatText,
                onValueChange = { pfFlatText = it; banner = null },
                placeholder = "1800",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                leadingIcon = Icons.Rounded.Savings
            )
            PayStripTextField(
                label = appStr(R.string.pt_flat_label),
                value = ptFlatText,
                onValueChange = { ptFlatText = it; banner = null },
                placeholder = "200",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                leadingIcon = Icons.Rounded.ReceiptLong
            )
            PayStripTextField(
                label = appStr(R.string.ot_rate_label),
                value = otRateText,
                onValueChange = { otRateText = it; banner = null },
                placeholder = "300",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                leadingIcon = Icons.Rounded.Schedule
            )

            PayStripDropdownField(
                label = appStr(R.string.net_pay_rounding),
                selectedText = roundingModes[roundingIdx].localizedLabel(),
                options = listOf(RoundingModeSetting.NEAREST_RUPEE.localizedLabel(), RoundingModeSetting.EXACT_PAISE.localizedLabel()),
                onSelect = { roundingIdx = it }
            )

            CrossSectionHeader(localizedText("Leave formula & imports", "રજા સૂત્ર અને આયાત"))
            SectionBox {
                KeyValueRow(
                    localizedText("Unpaid leave deduction", "બિન-ચૂકવેલ રજા કપાત"),
                    localizedText("(Basic + Allowances) ÷ Month days", "(બેઝિક + ભથ્થા) ÷ મહિનાના દિવસો"),
                    showTopDivider = false
                )
                KeyValueRow(appStr(R.string.import_types), rules.supportedImportTypes)
            }

            Text(appStr(R.string.settings_footer_note), style = PayStripTypography.Caption, color = colors.muted)
            Spacer(Modifier.height(24.dp))
            }
            FloatingFeedbackBanner(
                banner = banner,
                onDismiss = { banner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showConfirmSheet) {
        ModalBottomSheet(onDismissRequest = { showConfirmSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(appStr(R.string.save_rule_version_q), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(
                    appStr(R.string.save_rule_version_desc),
                    style = PayStripTypography.Body,
                    color = colors.muted
                )
                SectionBox {
                    KeyValueRow(appStr(R.string.input_cutoff), "${cutoffDayText}th", showTopDivider = false)
                    KeyValueRow("PF / PT", "₹$pfFlatText / ₹$ptFlatText")
                    KeyValueRow("OT rate", "₹$otRateText/hr")
                    KeyValueRow(appStr(R.string.net_pay_rounding), roundingModes[roundingIdx].localizedLabel())
                }
                TactileButton(appStr(R.string.confirm), onClick = {
                    viewModel.savePayrollSettings(
                        cutoffDayRaw = cutoffDayText,
                        pfFlatRaw = pfFlatText,
                        ptFlatRaw = ptFlatText,
                        overtimeRateRaw = otRateText,
                        roundingMode = roundingModes[roundingIdx]
                    ) { res ->
                        showConfirmSheet = false
                        banner = when (res) {
                            is ActionResult.Success -> res.message to TagTone.READY
                            is ActionResult.Failure -> res.message to TagTone.BLOCKED
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showConfirmSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 17 (Phase 2 Upgraded): Reports with 4 genuine Compose Canvas visual charts + tables + Export Center CTA
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExportCenter: () -> Unit = {}
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val textMeasurer = rememberTextMeasurer()
    val summary = snapshot.activeSummary
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var activeTab by remember { mutableIntStateOf(0) } // 0 Trend, 1 Department, 2 Gross->Net, 3 Attendance
    var showExportSheet by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val sortedDepts = remember(summary) {
        summary.departmentTotals.sortedByDescending { it.netPayable }
    }
    val novGross = remember(snapshot.novemberPayslips) {
        snapshot.novemberPayslips.fold(BigDecimal.ZERO) { a, p -> a.add(p.grossEarnings) }
    }
    val novDed = remember(snapshot.novemberPayslips) {
        snapshot.novemberPayslips.fold(BigDecimal.ZERO) { a, p -> a.add(p.totalDeductions) }
    }
    val novNet = remember(snapshot.novemberPayslips) {
        snapshot.novemberPayslips.fold(BigDecimal.ZERO) { a, p -> a.add(p.netPayable) }
    }
    val octGross = MoneyFormatter.ofRupees(1660000)
    val octDed = MoneyFormatter.ofRupees(126250)
    val octNet = MoneyFormatter.ofRupees(1533750)

    val langCode = LocalLanguageCode.current
    fun formatLakhs(amount: BigDecimal): String {
        val l = amount.toDouble() / 100000.0
        return LocalizationDigits.localizeDisplayNumbers(String.format(java.util.Locale.US, "₹%.1fL", l), langCode)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.nav_reports),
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
            Box(modifier = Modifier.demoTarget("demo_reports_chart")) {
                FilterTabRow(
                    listOf(
                        appStr(R.string.report_tab_trend),
                        appStr(R.string.report_tab_department),
                        appStr(R.string.report_tab_gross_net),
                        appStr(R.string.report_tab_attendance)
                    ),
                    activeTab
                ) { activeTab = it }
            }

            when (activeTab) {
                0 -> {
                    val momDelta = summary.netPayableTotal.subtract(novNet)
                    val momPct = if (novNet > BigDecimal.ZERO) {
                        (momDelta.toDouble() / novNet.toDouble() * 100.0)
                    } else 0.0
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminKpiCard("Oct 2026 Net", formatLakhs(octNet), "48 finalized", Modifier.weight(1f))
                        AdminKpiCard("Nov 2026 Net", formatLakhs(novNet), "48 paid", Modifier.weight(1f))
                        AdminKpiCard(
                            "${summary.period.label.take(3)} Draft",
                            formatLakhs(summary.netPayableTotal),
                            String.format(java.util.Locale.US, "%+.1f%% vs Nov", momPct),
                            Modifier.weight(1f)
                        )
                    }

                    CrossSectionHeader("1. Monthly trend & area curve")
                    SectionBox {
                        val months = listOf("Oct 26", "Nov 26", "${summary.period.label.take(3)} 26")
                        val grossSeries = listOf(octGross.toFloat(), novGross.toFloat(), summary.grossEarningsTotal.toFloat())
                        val netSeries = listOf(octNet.toFloat(), novNet.toFloat(), summary.netPayableTotal.toFloat())
                        val dedSeries = listOf(octDed.toFloat(), novDed.toFloat(), summary.totalDeductions.toFloat())
                        val maxVal = (grossSeries.maxOrNull() ?: 1f).coerceAtLeast(1f) * 1.15f
                        val gridColor = colors.line
                        val labelColor = colors.muted

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(225.dp)
                                .padding(top = 12.dp, bottom = 4.dp)
                        ) {
                            val leftPad = 46.dp.toPx()
                            val rightPad = 24.dp.toPx()
                            val topPad = 22.dp.toPx()
                            val bottomPad = 28.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                            for (step in 0..3) {
                                val frac = step / 3f
                                val y = topPad + plotH * (1f - frac)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(leftPad, y),
                                    end = Offset(leftPad + plotW, y),
                                    strokeWidth = 1.2f,
                                    pathEffect = if (step == 0) null else dashEffect
                                )
                                val tickText = formatLakhs(BigDecimal((maxVal * frac).toDouble()))
                                val measured = textMeasurer.measure(
                                    tickText,
                                    TextStyle(fontSize = 10.sp, color = labelColor)
                                )
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(0f, y - measured.size.height / 2f)
                                )
                            }

                            months.forEachIndexed { idx, lbl ->
                                val x = leftPad + plotW * (idx / (months.size - 1).toFloat())
                                val m = textMeasurer.measure(
                                    LocalizationDigits.localizeDisplayNumbers(lbl, langCode),
                                    TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
                                )
                                drawText(m, topLeft = Offset(x - m.size.width / 2f, topPad + plotH + 8.dp.toPx()))
                            }

                            fun coords(vals: List<Float>): List<Offset> = vals.mapIndexed { idx, v ->
                                val x = leftPad + plotW * (idx / (vals.size - 1).toFloat())
                                val y = topPad + plotH * (1f - (v / maxVal).coerceIn(0f, 1f))
                                Offset(x, y)
                            }

                            val netPts = coords(netSeries)
                            val areaPath = Path().apply {
                                moveTo(netPts.first().x, topPad + plotH)
                                netPts.forEach { lineTo(it.x, it.y) }
                                lineTo(netPts.last().x, topPad + plotH)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFF0B6E69).copy(alpha = 0.24f), Color.Transparent),
                                    startY = topPad,
                                    endY = topPad + plotH
                                )
                            )

                            fun drawCurve(pts: List<Offset>, color: Color, rawValues: List<Float>, showTags: Boolean) {
                                val linePath = Path().apply {
                                    pts.forEachIndexed { i, p ->
                                        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                                    }
                                }
                                drawPath(linePath, color = color, style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                pts.forEachIndexed { i, p ->
                                    drawCircle(Color.White, radius = 5.5.dp.toPx(), center = p)
                                    drawCircle(color, radius = 3.8.dp.toPx(), center = p)
                                    if (showTags) {
                                        val tag = formatLakhs(BigDecimal(rawValues[i].toDouble()))
                                        val m = textMeasurer.measure(tag, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color))
                                        drawText(
                                            m,
                                            topLeft = Offset(
                                                (p.x - m.size.width / 2f).coerceIn(leftPad, leftPad + plotW - m.size.width),
                                                (p.y - m.size.height - 6.dp.toPx()).coerceAtLeast(0f)
                                            )
                                        )
                                    }
                                }
                            }

                            drawCurve(coords(grossSeries), Color(0xFF0B6E69), grossSeries, showTags = true)
                            drawCurve(netPts, Color(0xFF2E7D32), netSeries, showTags = false)
                            drawCurve(coords(dedSeries), Color(0xFFD97706), dedSeries, showTags = false)
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            LegendDot(localizedText("Gross", "ગ્રોસ"), Color(0xFF0B6E69))
                            LegendDot(appStr(R.string.net_payable), Color(0xFF2E7D32))
                            LegendDot(appStr(R.string.section_deductions), Color(0xFFD97706))
                        }
                    }

                    CrossSectionHeader(appStr(R.string.chart_gross_vs_net))
                    SectionBox {
                        val pairs = listOf(
                            Triple("Oct 26", octGross.toFloat(), octNet.toFloat()),
                            Triple("Nov 26", novGross.toFloat(), novNet.toFloat()),
                            Triple("${summary.period.label.take(3)} 26", summary.grossEarningsTotal.toFloat(), summary.netPayableTotal.toFloat())
                        )
                        val maxBar = pairs.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1f) * 1.15f
                        val labelColor = colors.muted
                        val gridColor = colors.line
                        Canvas(modifier = Modifier.fillMaxWidth().height(175.dp).padding(vertical = 10.dp)) {
                            val leftPad = 14.dp.toPx()
                            val rightPad = 14.dp.toPx()
                            val bottomPad = 24.dp.toPx()
                            val topPad = 18.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                            drawLine(gridColor, Offset(leftPad, topPad + plotH), Offset(leftPad + plotW, topPad + plotH), strokeWidth = 1.5f)
                            val groupW = plotW / pairs.size
                            val barW = (groupW * 0.28f).coerceAtMost(28.dp.toPx())
                            val gap = 6.dp.toPx()
                            pairs.forEachIndexed { idx, (lbl, g, n) ->
                                val cx = leftPad + groupW * idx + groupW / 2f
                                val gH = (g / maxBar).coerceIn(0.05f, 1f) * plotH
                                val nH = (n / maxBar).coerceIn(0.05f, 1f) * plotH
                                drawRoundRect(
                                    color = Color(0xFF0A5C5A),
                                    topLeft = Offset(cx - barW - gap / 2f, topPad + plotH - gH),
                                    size = Size(barW, gH),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = Color(0xFF2BB3A3),
                                    topLeft = Offset(cx + gap / 2f, topPad + plotH - nH),
                                    size = Size(barW, nH),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                val mLbl = textMeasurer.measure(
                                    LocalizationDigits.localizeDisplayNumbers(lbl, langCode),
                                    TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
                                )
                                drawText(mLbl, topLeft = Offset(cx - mLbl.size.width / 2f, topPad + plotH + 5.dp.toPx()))
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            LegendDot(appStr(R.string.gross_earnings), Color(0xFF0A5C5A))
                            LegendDot(appStr(R.string.net_payable), Color(0xFF2BB3A3))
                        }
                    }

                    SectionBox {
                        KeyValueRow(localizedText("October 2026 (48 staff)", "ઓક્ટોબર 2026 (48 સ્ટાફ)"), MoneyFormatter.formatInr(octNet, includePaise), showTopDivider = false)
                        KeyValueRow(localizedText("November 2026 (48 paid)", "નવેમ્બર 2026 (48 ચૂકવાયેલ)"), MoneyFormatter.formatInr(novNet, includePaise))
                        KeyValueRow("${summary.period.label} (${summary.includedCount} ${appStr(R.string.status_ready)})", MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), valueColor = colors.primary)
                    }
                }

                1 -> {
                    val totalDeptNet = sortedDepts.fold(BigDecimal.ZERO) { a, d -> a.add(d.netPayable) }.coerceAtLeast(BigDecimal.ONE)

                    CrossSectionHeader(appStr(R.string.chart_dept_ring))
                    SectionBox {
                        val inkColor = colors.ink
                        val mutedColor = colors.muted
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Canvas(modifier = Modifier.size(146.dp)) {
                                val strokeW = 24.dp.toPx()
                                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                                val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                                var startAngle = -90f
                                sortedDepts.forEach { dept ->
                                    val sweep = (dept.netPayable.toFloat() / totalDeptNet.toFloat()) * 360f
                                    if (sweep > 0.5f) {
                                        drawArc(
                                            color = Color(dept.department.accentHex),
                                            startAngle = startAngle,
                                            sweepAngle = (sweep - 2.5f).coerceAtLeast(1f),
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                        )
                                    }
                                    startAngle += sweep
                                }
                                val centerAmt = textMeasurer.measure(
                                    formatLakhs(summary.netPayableTotal),
                                    TextStyle(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = inkColor)
                                )
                                val centerSub = textMeasurer.measure(
                                    LocalizationDigits.localizeDisplayNumbers("${summary.includedCount} Ready", langCode),
                                    TextStyle(fontSize = 10.sp, color = mutedColor)
                                )
                                drawText(
                                    centerAmt,
                                    topLeft = Offset((size.width - centerAmt.size.width) / 2f, size.height / 2f - centerAmt.size.height + 2.dp.toPx())
                                )
                                drawText(
                                    centerSub,
                                    topLeft = Offset((size.width - centerSub.size.width) / 2f, size.height / 2f + 2.dp.toPx())
                                )
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                sortedDepts.forEach { dept ->
                                    val sharePct = (dept.netPayable.toDouble() / totalDeptNet.toDouble()) * 100.0
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(10.dp).background(Color(dept.department.accentHex), RoundedCornerShape(3.dp)))
                                        Text(
                                            text = "${dept.departmentDisplayName} (${String.format(java.util.Locale.US, "%.0f%%", sharePct)})".locDigits(),
                                            style = PayStripTypography.Caption,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    CrossSectionHeader(appStr(R.string.chart_dept_ranked))
                    val maxDept = (sortedDepts.maxOfOrNull { it.netPayable.toFloat() } ?: 1f).coerceAtLeast(1f)
                    SectionBox {
                        Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            sortedDepts.forEach { dept ->
                                val pct = (dept.netPayable.toDouble() / totalDeptNet.toDouble()) * 100.0
                                val frac = (dept.netPayable.toFloat() / maxDept).coerceIn(0.06f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${dept.departmentDisplayName} • ${dept.staffCount} staff".locDigits(), style = PayStripTypography.BodyBold, color = colors.ink)
                                        Text(
                                            "${MoneyFormatter.formatInr(dept.netPayable, includePaise)} (${String.format(java.util.Locale.US, "%.1f%%", pct)})".locDigits(),
                                            style = PayStripTypography.Caption,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(dept.department.accentHex)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .background(Color(dept.department.bgHex).copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac)
                                                .fillMaxHeight()
                                                .background(
                                                    brush = Brush.horizontalGradient(
                                                        listOf(Color(dept.department.accentHex), Color(dept.department.accentHex).copy(alpha = 0.78f))
                                                    ),
                                                    shape = RoundedCornerShape(7.dp)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val grossF = summary.grossEarningsTotal.toFloat().coerceAtLeast(1f)
                    val pfPtF = summary.pfTotal.add(summary.ptTotal).toFloat()
                    val leaveOtherF = summary.unpaidLeaveTotal.add(summary.otherDeductionTotal).toFloat()
                    val netF = summary.netPayableTotal.toFloat()
                    val takeHomePct = ((netF / grossF) * 100f).coerceIn(0f, 100f)

                    CrossSectionHeader(appStr(R.string.chart_waterfall))
                    val steps = listOf(
                        Triple("Gross", 0f to grossF, Color(0xFF0A6E69)),
                        Triple("-PF/PT", (grossF - pfPtF) to grossF, Color(0xFFD97706)),
                        Triple("-Leave", netF to (grossF - pfPtF), Color(0xFFC0362C)),
                        Triple("Net Pay", 0f to netF, Color(0xFF2E7D32))
                    )
                    val labelColor = colors.muted
                    val gridColor = colors.line
                    SectionBox {
                        Canvas(modifier = Modifier.fillMaxWidth().height(205.dp).padding(vertical = 12.dp)) {
                            val leftPad = 12.dp.toPx()
                            val rightPad = 12.dp.toPx()
                            val topPad = 22.dp.toPx()
                            val bottomPad = 26.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                            val colW = (plotW / (steps.size * 1.65f)).coerceAtMost(48.dp.toPx())
                            val gap = (plotW - colW * steps.size) / (steps.size + 1)
                            val bridgeDash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)

                            drawLine(gridColor, Offset(leftPad, topPad + plotH), Offset(leftPad + plotW, topPad + plotH), strokeWidth = 1.5f)

                            val rects = steps.mapIndexed { idx, (lbl, range, barColor) ->
                                val x = leftPad + gap + idx * (colW + gap)
                                val topY = topPad + plotH * (1f - (range.second / grossF).coerceIn(0f, 1f))
                                val botY = topPad + plotH * (1f - (range.first / grossF).coerceIn(0f, 1f))
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, topY),
                                    size = Size(colW, (botY - topY).coerceAtLeast(8f)),
                                    cornerRadius = CornerRadius(8f, 8f)
                                )
                                val deltaVal = (range.second - range.first).coerceAtLeast(0f)
                                val valTag = (if (lbl.startsWith("-")) "-" else "") + formatLakhs(BigDecimal(deltaVal.toDouble()))
                                val mVal = textMeasurer.measure(valTag, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = barColor))
                                drawText(mVal, topLeft = Offset(x + colW / 2f - mVal.size.width / 2f, (topY - mVal.size.height - 4.dp.toPx()).coerceAtLeast(0f)))
                                val mLbl = textMeasurer.measure(lbl, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelColor))
                                drawText(mLbl, topLeft = Offset(x + colW / 2f - mLbl.size.width / 2f, topPad + plotH + 6.dp.toPx()))
                                Triple(x, topY, botY)
                            }
                            for (i in 0 until rects.lastIndex) {
                                val connectY = if (i == 0) rects[i].second else rects[i].third
                                drawLine(
                                    color = labelColor.copy(alpha = 0.6f),
                                    start = Offset(rects[i].first + colW, connectY),
                                    end = Offset(rects[i + 1].first, connectY),
                                    strokeWidth = 1.5f,
                                    pathEffect = bridgeDash
                                )
                            }
                        }
                    }

                    CrossSectionHeader(appStr(R.string.chart_efficiency))
                    SectionBox {
                        val inkColor = colors.ink
                        val mutedColor = colors.muted
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Canvas(modifier = Modifier.width(138.dp).height(84.dp)) {
                                val stroke = 14.dp.toPx()
                                val arcSize = Size(size.width - stroke, (size.width - stroke))
                                drawArc(
                                    color = gridColor,
                                    startAngle = 180f,
                                    sweepAngle = 180f,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2f, stroke / 2f),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = Color(0xFF0B6E69),
                                    startAngle = 180f,
                                    sweepAngle = 180f * (takeHomePct / 100f),
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2f, stroke / 2f),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                                val pctTxt = textMeasurer.measure(
                                    LocalizationDigits.localizeDisplayNumbers(String.format(java.util.Locale.US, "%.1f%%", takeHomePct), langCode),
                                    TextStyle(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = inkColor)
                                )
                                drawText(pctTxt, topLeft = Offset((size.width - pctTxt.size.width) / 2f, size.height - pctTxt.size.height - 6.dp.toPx()))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(localizedText("Net-to-Gross Ratio", "ચોખ્ખો અને ગ્રોસ ગુણોત્તર"), style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(
                                    "Staff retain ${String.format(java.util.Locale.US, "%.1f%%", takeHomePct)} of Gross pay; ${String.format(java.util.Locale.US, "%.1f%%", 100f - takeHomePct)} goes to statutory PF/PT & leave deductions.".locDigits(),
                                    style = PayStripTypography.Caption,
                                    color = mutedColor
                                )
                            }
                        }
                    }

                    SectionBox {
                        KeyValueRow("Recurring pay", MoneyFormatter.formatInr(summary.recurringPayTotal, includePaise), showTopDivider = false)
                        KeyValueRow("Overtime earnings", MoneyFormatter.formatInr(summary.overtimeTotal, includePaise))
                        KeyValueRow("Approved arrears", MoneyFormatter.formatInr(summary.arrearsTotal, includePaise))
                        KeyValueRow("Gross earnings", MoneyFormatter.formatInr(summary.grossEarningsTotal, includePaise), valueColor = colors.primary)
                        KeyValueRow("PF + PT statutory", MoneyFormatter.formatInr(summary.pfTotal.add(summary.ptTotal), includePaise))
                        KeyValueRow("Unpaid leave + other", MoneyFormatter.formatInr(summary.unpaidLeaveTotal.add(summary.otherDeductionTotal), includePaise))
                        KeyValueRow("Net payable", MoneyFormatter.formatInr(summary.netPayableTotal, includePaise), valueColor = colors.green)
                    }
                }

                3 -> {
                    CrossSectionHeader("1. Attendance distribution ring (${summary.period.label})")
                    val periodDays = snapshot.attendanceDays.filter { it.periodId == summary.period.periodId }
                    val pCount = periodDays.count { it.state == AttendanceDayState.PRESENT }
                    val plCount = periodDays.count { it.state == AttendanceDayState.PAID_LEAVE }
                    val ulCount = periodDays.count { it.state == AttendanceDayState.UNPAID_LEAVE }
                    val nrCount = periodDays.count { it.state == AttendanceDayState.NOT_RECORDED }
                    val totalMarks = (pCount + plCount + ulCount + nrCount).coerceAtLeast(1)
                    val segments = listOf(
                        Triple("Present", pCount, Color(0xFF2E7D32)),
                        Triple("Paid leave", plCount, Color(0xFF0369A1)),
                        Triple("Unpaid", ulCount, Color(0xFFC0362C)),
                        Triple("Not recorded (?)", nrCount, Color(0xFFD97706))
                    )
                    val inkColor = colors.ink
                    val mutedColor = colors.muted

                    SectionBox {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Canvas(modifier = Modifier.size(136.dp)) {
                                val strokeW = 22.dp.toPx()
                                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                                val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                                var angle = -90f
                                segments.forEach { (_, cnt, segColor) ->
                                    val sweep = (cnt.toFloat() / totalMarks.toFloat()) * 360f
                                    if (sweep > 0.5f) {
                                        drawArc(
                                            color = segColor,
                                            startAngle = angle,
                                            sweepAngle = (sweep - 2.5f).coerceAtLeast(1f),
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeW)
                                        )
                                    }
                                    angle += sweep
                                }
                                val mTot = textMeasurer.measure(LocalizationDigits.localizeDisplayNumbers("$totalMarks", langCode), TextStyle(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = inkColor))
                                val mSub = textMeasurer.measure("Day marks", TextStyle(fontSize = 10.sp, color = mutedColor))
                                drawText(mTot, topLeft = Offset((size.width - mTot.size.width) / 2f, size.height / 2f - mTot.size.height + 2.dp.toPx()))
                                drawText(mSub, topLeft = Offset((size.width - mSub.size.width) / 2f, size.height / 2f + 2.dp.toPx()))
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                segments.forEach { (lbl, cnt, segColor) ->
                                    val pct = (cnt.toDouble() / totalMarks.toDouble()) * 100.0
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(10.dp).background(segColor, RoundedCornerShape(3.dp)))
                                        Text(
                                            text = "$lbl: $cnt (${String.format(java.util.Locale.US, "%.0f%%", pct)})".locDigits(),
                                            style = PayStripTypography.Caption,
                                            fontWeight = FontWeight.SemiBold,
                                            color = inkColor
                                        )
                                    }
                                }
                            }
                        }

                        Canvas(modifier = Modifier.fillMaxWidth().height(26.dp).padding(bottom = 12.dp)) {
                            var curX = 0f
                            segments.forEach { (_, cnt, segColor) ->
                                val w = size.width * (cnt.toFloat() / totalMarks.toFloat())
                                if (w > 0f) {
                                    drawRect(segColor, Offset(curX, 0f), Size(w, size.height))
                                    curX += w
                                }
                            }
                        }
                    }

                    SectionBox {
                        KeyValueRow("Present marks", "$pCount", showTopDivider = false)
                        KeyValueRow("Paid leave marks", "$plCount")
                        KeyValueRow("Unpaid leave marks", "$ulCount")
                        KeyValueRow("Not recorded marks (?)", "$nrCount")
                        KeyValueRow("Pending / Blocked staff in run", "${summary.pendingCount + summary.blockedCount}")
                    }
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TactileButton(appStr(R.string.quick_csv), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.FileDownload, modifier = Modifier.weight(1f), onClick = { showExportSheet = true })
            TactileButton(appStr(R.string.export_center_btn), leadingIcon = Icons.Rounded.TableView, modifier = Modifier.weight(1f), onClick = onOpenExportCenter)
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Export report", "રિપોર્ટ એક્સપોર્ટ કરો"), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(localizedText("The file contains salary details. Share it only with authorised staff.", "આ ફાઇલમાં પગારની વિગતો છે. માત્ર અધિકૃત સ્ટાફ સાથે શેર કરો."), style = PayStripTypography.Body, color = colors.muted)
                TactileButton(localizedText("Export CSV", "CSV એક્સપોર્ટ કરો"), onClick = {
                    showExportSheet = false
                    viewModel.exportPayrollReportCsv(context) { msg ->
                        banner = msg to TagTone.READY
                    }
                })
                TactileButton(localizedText("Open full Export Center (XLSX / PDF / Print)", "સંપૂર્ણ એક્સપોર્ટ સેન્ટર ખોલો (XLSX / PDF / પ્રિન્ટ)"), style = TactileButtonStyle.SECONDARY, onClick = {
                    showExportSheet = false
                    onOpenExportCenter()
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showExportSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val colors = LocalPayStripColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Text(label, style = PayStripTypography.Caption, color = colors.ink)
    }
}
