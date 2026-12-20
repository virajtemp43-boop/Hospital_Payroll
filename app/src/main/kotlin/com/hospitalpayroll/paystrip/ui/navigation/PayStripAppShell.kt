package com.hospitalpayroll.paystrip.ui.navigation

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.notify.PayStripNotificationHelper
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.AppNoticeRecord
import com.hospitalpayroll.paystrip.domain.model.NoticePriority
import com.hospitalpayroll.paystrip.domain.model.Permission
import com.hospitalpayroll.paystrip.domain.model.SyncStatus
import com.hospitalpayroll.paystrip.domain.model.UserRole
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.DemoTargetRegistry
import com.hospitalpayroll.paystrip.ui.components.GuidedDemoOverlay
import com.hospitalpayroll.paystrip.ui.components.HospitalDemoTourSteps
import com.hospitalpayroll.paystrip.ui.components.LocalDemoTargetRegistry
import com.hospitalpayroll.paystrip.ui.components.SyncStatusBanner
import com.hospitalpayroll.paystrip.ui.screens.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.LocalReducedMotion
import com.hospitalpayroll.paystrip.ui.theme.PayStripTheme
import com.hospitalpayroll.paystrip.ui.theme.appStr
import java.util.Locale

private data class BottomNavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

@Composable
fun PayStripAppRoot(viewModel: MainViewModel) {
    val snapshotState by viewModel.snapshot.collectAsState()
    val snap = snapshotState

    if (snap == null) {
        PayStripTheme {
            Box(
                modifier = Modifier.fillMaxSize().background(LocalPayStripColors.current.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = LocalPayStripColors.current.primary)
            }
        }
        return
    }

    // Keep Activity LocalContext intact for BiometricPrompt, PickVisualMedia, ModalBottomSheet, and Share!
    // Apply locale to baseContext.resources cleanly for runtime English / Gujarati switching.
    val activityContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val langCode = snap.preferences.languageCode
    val localizedResContext = remember(activityContext, baseConfig, langCode) {
        val locale = Locale(langCode)
        Locale.setDefault(locale)
        val cfg = Configuration(baseConfig).apply { setLocale(locale) }
        activityContext.createConfigurationContext(cfg)
    }

    PayStripTheme(
        darkTheme = snap.preferences.darkThemeEnabled,
        reducedMotionOverride = snap.preferences.reducedMotionOverride,
        appResources = localizedResContext.resources,
        languageCode = langCode
    ) {
        PayStripShell(
            snap = snap,
            viewModel = viewModel,
            stringProvider = { resId -> localizedResContext.getString(resId) }
        )
    }
}

@Composable
private fun PayStripShell(
    snap: PayrollAppSnapshot,
    viewModel: MainViewModel,
    stringProvider: (Int) -> String
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val user = snap.currentUser

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && user != null) {
            PayStripNotificationHelper.postNoticePopupIfUnseen(
                context = context,
                staffId = user.staffId,
                notices = snap.noticesForCurrentUser()
            )
        }
    }

    var activePopupNotice by remember { mutableStateOf<AppNoticeRecord?>(null) }
    val dismissedPopupInSession = remember { mutableStateListOf<String>() }

    LaunchedEffect(user?.userId, user?.activeRole, snap.notices, snap.dismissedNoticeIds) {
        if (user != null) {
            val relevant = snap.noticesForCurrentUser()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !PayStripNotificationHelper.hasNotificationPermission(context)
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PayStripNotificationHelper.postNoticePopupIfUnseen(
                    context = context,
                    staffId = user.staffId,
                    notices = relevant
                )
            }
            val nextUnread = relevant.firstOrNull { !it.isRead && it.id !in dismissedPopupInSession }
            activePopupNotice = nextUnread
        } else {
            activePopupNotice = null
        }
    }

    val config = LocalConfiguration.current
    val isTablet = config.screenWidthDp >= 600

    val demoTargetRegistry = remember { DemoTargetRegistry() }
    var demoActive by remember { mutableStateOf(false) }
    var demoStepIdx by remember { mutableIntStateOf(0) }
    var demoStartedLoggedOut by remember { mutableStateOf(false) }
    val demoSteps = HospitalDemoTourSteps.steps

    val startDemoTour: () -> Unit = {
        demoStartedLoggedOut = snap.currentUser == null || currentRoute == Routes.LOGIN
        demoStepIdx = 0
        demoActive = true
    }
    val endDemoTour: () -> Unit = {
        demoActive = false
        viewModel.setDemoRoleOverride(null)
        val fallbackRole = snap.currentUser?.activeRole ?: UserRole.OPERATOR
        val dest = if (demoStartedLoggedOut) Routes.LOGIN else Routes.homeForRole(fallbackRole)
        navController.navigate(dest) {
            popUpTo(0) { inclusive = true }
        }
    }

    LaunchedEffect(demoActive, demoStepIdx) {
        if (demoActive && demoStepIdx in demoSteps.indices) {
            val step = demoSteps[demoStepIdx]
            viewModel.setDemoRoleOverride(step.roleToPreview)
            navController.navigate(step.route) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(user?.userId, demoActive) {
        if (!demoActive && user != null && currentRoute == Routes.LOGIN) {
            navController.navigate(Routes.homeForRole(user.activeRole)) {
                popUpTo(Routes.LOGIN) { inclusive = true }
            }
        }
    }

    val activeRolePerms = snap.rolePermissions[user?.activeRole].orEmpty()
    val navItems = remember(user?.activeRole, activeRolePerms) {
        when (user?.activeRole) {
            UserRole.OPERATOR -> buildList {
                add(BottomNavItem(Routes.PAYROLL_RUN, R.string.nav_payroll, Icons.Rounded.ReceiptLong))
                add(BottomNavItem(Routes.EMPLOYEES, R.string.nav_employees, Icons.Rounded.Groups))
                if (Permission.VIEW_REPORTS in activeRolePerms) {
                    add(BottomNavItem(Routes.REPORTS, R.string.nav_reports, Icons.Rounded.BarChart))
                }
                add(BottomNavItem(Routes.PROFILE, R.string.nav_account, Icons.Rounded.Badge))
            }
            UserRole.ADMIN -> listOf(
                BottomNavItem(Routes.ADMIN_HOME, R.string.nav_home, Icons.Rounded.LocalHospital),
                BottomNavItem(Routes.EMPLOYEES, R.string.nav_staff, Icons.Rounded.Groups),
                BottomNavItem(Routes.DEPARTMENTS, R.string.nav_setup, Icons.Rounded.AccountTree),
                BottomNavItem(Routes.EXPORT_CENTER, R.string.nav_exports, Icons.Rounded.TableView)
            )
            UserRole.EMPLOYEE -> listOf(
                BottomNavItem(Routes.MY_PAYSLIPS, R.string.nav_my_pay, Icons.Rounded.Payments),
                BottomNavItem(Routes.ATTENDANCE_CALENDAR, R.string.nav_calendar, Icons.Rounded.CalendarMonth),
                BottomNavItem(Routes.PAYSLIP_ARCHIVE, R.string.nav_payslips, Icons.Rounded.ReceiptLong),
                BottomNavItem(Routes.PROFILE, R.string.nav_account, Icons.Rounded.Badge)
            )
            null -> emptyList()
        }
    }

    val topLevelRoutes = remember(navItems) { navItems.map { it.route }.toSet() }
    val showTopLevelNav = user != null && currentRoute in topLevelRoutes

    val navigateTop: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(navController.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val syncStatus = runCatching { SyncStatus.valueOf(snap.preferences.syncStatusName) }.getOrDefault(SyncStatus.SYNCED)
    val transitionSpec = tween<androidx.compose.ui.unit.IntOffset>(260, easing = FastOutSlowInEasing)

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        CompositionLocalProvider(LocalDemoTargetRegistry provides demoTargetRegistry) {
        Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet && showTopLevelNav) {
                NavigationRail(containerColor = colors.card) {
                    Spacer(Modifier.height(12.dp))
                    navItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTop(item.route) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = if (selected) colors.primary else colors.muted
                                )
                            },
                            label = { Text(stringProvider(item.labelRes)) }
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (user != null && currentRoute != Routes.LOGIN) {
                    SyncStatusBanner(
                        offlineMode = snap.preferences.offlineModeSimulated,
                        syncStatus = syncStatus,
                        pendingCount = snap.preferences.pendingSyncCount,
                        onRetrySync = { viewModel.retrySync() }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.LOGIN,
                        enterTransition = {
                            if (reducedMotion) EnterTransition.None
                            else slideInHorizontally(transitionSpec) { it / 4 } + fadeIn(tween(220))
                        },
                        exitTransition = {
                            if (reducedMotion) ExitTransition.None
                            else slideOutHorizontally(transitionSpec) { -it / 6 } + fadeOut(tween(180))
                        },
                        popEnterTransition = {
                            if (reducedMotion) EnterTransition.None
                            else slideInHorizontally(transitionSpec) { -it / 5 } + fadeIn(tween(220))
                        },
                        popExitTransition = {
                            if (reducedMotion) ExitTransition.None
                            else slideOutHorizontally(transitionSpec) { it / 4 } + fadeOut(tween(180))
                        }
                    ) {
                        composable(Routes.LOGIN) {
                            LoginScreen(
                                viewModel = viewModel,
                                onSignedIn = { role ->
                                    navController.navigate(Routes.homeForRole(role)) {
                                        popUpTo(Routes.LOGIN) { inclusive = true }
                                    }
                                },
                                onStartDemo = startDemoTour,
                                onOpenAbout = { navController.navigate(Routes.ABOUT_DEVELOPER) }
                            )
                        }

                        // Screen 01: Operator Home
                        composable(Routes.PAYROLL_RUN) {
                            PayrollRunHomeScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenNewRun = { navController.navigate(Routes.NEW_RUN) },
                                onOpenInputs = { eid -> navController.navigate(Routes.addInputs(eid)) },
                                onOpenArrears = { navController.navigate(Routes.ARREARS) },
                                onOpenPayments = { navController.navigate(Routes.PAYMENTS) },
                                onOpenQuestions = { navController.navigate(Routes.PAY_QUESTIONS) },
                                onOpenPreview = { navController.navigate(Routes.PREVIEW) },
                                onOpenFinalize = { navController.navigate(Routes.FINALIZE_LOCK) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) },
                                onOpenEmployeeRecord = { eid -> navController.navigate(Routes.employeeRecord(eid)) }
                            )
                        }

                        // Screen 02: Add inputs
                        composable(
                            route = Routes.ADD_INPUTS,
                            arguments = listOf(
                                navArgument("empId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val empIdArg = entry.arguments?.getString("empId")
                            PayrollInputsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                initialEmployeeId = empIdArg,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenPreview = { navController.navigate(Routes.PREVIEW) }
                            )
                        }

                        // Screen 03: Operator Employee Calculation Detail & Variance
                        composable(
                            route = Routes.OPERATOR_PAYROLL_DETAIL,
                            arguments = listOf(navArgument("id") { type = NavType.StringType })
                        ) { entry ->
                            val eid = entry.arguments?.getString("id").orEmpty()
                            OperatorPayrollDetailScreen(
                                employeeId = eid,
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 04: Employee Payslip Detail
                        composable(
                            route = Routes.PAYSLIP_DETAIL,
                            arguments = listOf(navArgument("id") { type = NavType.StringType })
                        ) { entry ->
                            val id = entry.arguments?.getString("id").orEmpty()
                            PayslipDetailScreen(
                                payslipId = id,
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 06: Profile / Account
                        composable(Routes.PROFILE) {
                            ProfileScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        user?.let { navigateTop(Routes.homeForRole(it.activeRole)) }
                                    }
                                },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenStates = { navController.navigate(Routes.OFFLINE_ERRORS) },
                                onOpenMyPayslips = { navController.navigate(Routes.PAYSLIP_ARCHIVE) },
                                onStartDemo = startDemoTour,
                                onOpenAbout = { navController.navigate(Routes.ABOUT_DEVELOPER) },
                                onOpenRecognition = { navController.navigate(Routes.RECOGNITION) },
                                onRoleSwitched = { nextRole ->
                                    navController.navigate(Routes.homeForRole(nextRole)) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                },
                                onSignedOut = {
                                    navController.navigate(Routes.LOGIN) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            )
                        }

                        // Screen 07: Offline and errors
                        composable(Routes.OFFLINE_ERRORS) {
                            OfflineAndErrorsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 08: Admin Home
                        composable(Routes.ADMIN_HOME) {
                            AdminHomeScreen(
                                snapshot = snap,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenUsers = { navController.navigate(Routes.USERS_ROLES) },
                                onOpenPayrollSettings = { navController.navigate(Routes.PAYROLL_SETTINGS) },
                                onOpenAuditLog = { navController.navigate(Routes.AUDIT_LOG) },
                                onOpenDepartments = { navigateTop(Routes.DEPARTMENTS) },
                                onOpenNoticeComposer = { navController.navigate(Routes.NOTICE_COMPOSER) },
                                onOpenExportCenter = { navigateTop(Routes.EXPORT_CENTER) },
                                onOpenCalculationAudit = { navController.navigate(Routes.CALCULATION_AUDIT) },
                                onOpenPayments = { navController.navigate(Routes.PAYMENTS) },
                                onOpenNewRun = { navController.navigate(Routes.NEW_RUN) },
                                onOpenPayrollRun = { navController.navigate(Routes.PAYROLL_RUN) },
                                onOpenPayrollInputs = { navController.navigate(Routes.addInputs()) },
                                onOpenFinalizeLock = { navController.navigate(Routes.FINALIZE_LOCK) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) },
                                onOpenArrears = { navController.navigate(Routes.ARREARS) },
                                onOpenPayQuestions = { navController.navigate(Routes.PAY_QUESTIONS) },
                                onOpenReports = { navController.navigate(Routes.REPORTS) },
                                onOpenRecognition = { navController.navigate(Routes.RECOGNITION) },
                                onOpenAbout = { navController.navigate(Routes.ABOUT_DEVELOPER) }
                            )
                        }

                        // Screen 09: Users and roles
                        composable(Routes.USERS_ROLES) {
                            UsersAndRolesScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 10: Activity / Audit log
                        composable(Routes.AUDIT_LOG) {
                            AuditLogScreen(
                                snapshot = snap,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 11: Payroll settings
                        composable(Routes.PAYROLL_SETTINGS) {
                            PayrollSettingsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 12: Employees directory
                        composable(Routes.EMPLOYEES) {
                            EmployeesDirectoryScreen(
                                snapshot = snap,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenAddEmployee = { navController.navigate(Routes.ADD_EMPLOYEE) },
                                onOpenEmployeeRecord = { eid -> navController.navigate(Routes.employeeRecord(eid)) }
                            )
                        }

                        // Screen 13: Employee record
                        composable(
                            route = Routes.EMPLOYEE_RECORD,
                            arguments = listOf(navArgument("id") { type = NavType.StringType })
                        ) { entry ->
                            val eid = entry.arguments?.getString("id").orEmpty()
                            EmployeeRecordScreen(
                                employeeId = eid,
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenSalaryStructure = { navController.navigate(Routes.salaryStructure(it)) },
                                onOpenPayslip = { navController.navigate(Routes.payslip(it)) }
                            )
                        }

                        // Screen 14: Salary structure
                        composable(
                            route = Routes.SALARY_STRUCTURE,
                            arguments = listOf(navArgument("id") { type = NavType.StringType })
                        ) { entry ->
                            val eid = entry.arguments?.getString("id").orEmpty()
                            SalaryStructureScreen(
                                employeeId = eid,
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 15: Finalize and lock
                        composable(Routes.FINALIZE_LOCK) {
                            FinalizeAndLockScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) },
                                onOpenReports = { navController.navigate(Routes.REPORTS) }
                            )
                        }

                        // Screen 16: My Pay (Employee Home)
                        composable(Routes.MY_PAYSLIPS) {
                            MyPayHomeScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenPayslipDetail = { sid -> navController.navigate(Routes.payslip(sid)) },
                                onOpenCalendar = { navigateTop(Routes.ATTENDANCE_CALENDAR) },
                                onOpenPayslipArchive = { navigateTop(Routes.PAYSLIP_ARCHIVE) },
                                onOpenRecognition = { navController.navigate(Routes.RECOGNITION) },
                                onOpenAccount = { navigateTop(Routes.PROFILE) },
                                onOpenPayrollInputs = { navController.navigate(Routes.addInputs()) },
                                onOpenFinalizeLock = { navController.navigate(Routes.FINALIZE_LOCK) },
                                onOpenPayments = { navController.navigate(Routes.PAYMENTS) },
                                onOpenReports = { navController.navigate(Routes.REPORTS) },
                                onOpenExportCenter = { navController.navigate(Routes.EXPORT_CENTER) },
                                onOpenAuditLog = { navController.navigate(Routes.AUDIT_LOG) }
                            )
                        }

                        // Screen 17: Reports
                        composable(Routes.REPORTS) {
                            ReportsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenExportCenter = { navController.navigate(Routes.EXPORT_CENTER) }
                            )
                        }

                        // Phase 2 Screens
                        composable(Routes.ATTENDANCE_CALENDAR) {
                            AttendanceCalendarScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                showBack = Routes.ATTENDANCE_CALENDAR !in topLevelRoutes,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.PAYSLIP_ARCHIVE) {
                            PayslipHistoryScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                showBack = Routes.PAYSLIP_ARCHIVE !in topLevelRoutes,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenPayslipDetail = { sid -> navController.navigate(Routes.payslip(sid)) }
                            )
                        }

                        composable(Routes.RECOGNITION) {
                            RecognitionScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.DEPARTMENTS) {
                            DepartmentsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                showBack = Routes.DEPARTMENTS !in topLevelRoutes,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.NOTICE_COMPOSER) {
                            NoticeComposerScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.EXPORT_CENTER) {
                            ExportCenterScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                showBack = Routes.EXPORT_CENTER !in topLevelRoutes,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenPreview = { navController.navigate(Routes.EXPORT_PREVIEW) },
                                onOpenHistory = { navController.navigate(Routes.EXPORT_HISTORY) }
                            )
                        }

                        composable(Routes.EXPORT_PREVIEW) {
                            ExportPreviewScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenHistory = { navController.navigate(Routes.EXPORT_HISTORY) }
                            )
                        }

                        composable(Routes.EXPORT_HISTORY) {
                            ExportHistoryScreen(
                                snapshot = snap,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.CALCULATION_AUDIT) {
                            CalculationAuditScreen(
                                snapshot = snap,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.ABOUT_DEVELOPER) {
                            AboutDeveloperScreen(
                                snapshot = snap,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 18: Add employee
                        composable(Routes.ADD_EMPLOYEE) {
                            AddEmployeeScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 19: New payroll run
                        composable(Routes.NEW_RUN) {
                            NewPayrollRunScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenInputs = { navController.navigate(Routes.ADD_INPUTS) }
                            )
                        }

                        // Screen 20: Notices
                        composable(Routes.NOTICES) {
                            NoticesScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onNavigateTarget = { target ->
                                    when (target) {
                                        "exceptions" -> navController.navigate(Routes.EXCEPTIONS)
                                        "preview" -> navController.navigate(Routes.PREVIEW)
                                        "users" -> navController.navigate(Routes.USERS_ROLES)
                                        "my_payslips" -> navController.navigate(Routes.MY_PAYSLIPS)
                                        "approve", "finalize" -> navController.navigate(Routes.FINALIZE_LOCK)
                                        "payroll_run" -> navController.navigate(Routes.PAYROLL_RUN)
                                        "attendance_calendar" -> navController.navigate(Routes.ATTENDANCE_CALENDAR)
                                        "pay_questions" -> navController.navigate(Routes.PAY_QUESTIONS)
                                        "arrears" -> navController.navigate(Routes.ARREARS)
                                        "reports" -> navController.navigate(Routes.REPORTS)
                                        "recognition" -> navController.navigate(Routes.RECOGNITION)
                                        "export_center" -> navController.navigate(Routes.EXPORT_CENTER)
                                    }
                                }
                            )
                        }

                        // Screen 21: Calculation preview
                        composable(Routes.PREVIEW) {
                            CalculationPreviewScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) },
                                onOpenInputs = { navController.navigate(Routes.addInputs()) },
                                onOpenEmployeeDetail = { eid -> navController.navigate(Routes.operatorPayrollDetail(eid)) },
                                onOpenFinalize = { navController.navigate(Routes.FINALIZE_LOCK) }
                            )
                        }

                        // Screen 22: Exceptions
                        composable(Routes.EXCEPTIONS) {
                            ExceptionsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenEmployeeRecord = { eid -> navController.navigate(Routes.employeeRecord(eid)) }
                            )
                        }

                        // Screen 23: App Settings
                        composable(Routes.APP_SETTINGS) {
                            AppSettingsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenProfile = { navController.navigate(Routes.PROFILE) },
                                onOpenPayrollSettings = { navController.navigate(Routes.PAYROLL_SETTINGS) },
                                onOpenAuditLog = { navController.navigate(Routes.AUDIT_LOG) },
                                onOpenUsers = { navController.navigate(Routes.USERS_ROLES) },
                                onOpenStates = { navController.navigate(Routes.OFFLINE_ERRORS) },
                                onOpenMyPayslips = { navController.navigate(Routes.PAYSLIP_ARCHIVE) },
                                onStartDemo = startDemoTour,
                                onOpenAbout = { navController.navigate(Routes.ABOUT_DEVELOPER) },
                                onSignedOut = {
                                    navController.navigate(Routes.LOGIN) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            )
                        }

                        // Screen 24: Arrears
                        composable(Routes.ARREARS) {
                            ArrearsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 25: Payments
                        composable(Routes.PAYMENTS) {
                            PaymentsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        // Screen 26: Pay questions
                        composable(Routes.PAY_QUESTIONS) {
                            PayQuestionsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = activePopupNotice != null && currentRoute != Routes.LOGIN && currentRoute != Routes.NOTICES,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        val popNotice = activePopupNotice
                        if (popNotice != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        dismissedPopupInSession.add(popNotice.id)
                                        viewModel.markNoticeRead(popNotice.id)
                                        activePopupNotice = null
                                        val dest = when (popNotice.targetRoute) {
                                            "exceptions" -> Routes.EXCEPTIONS
                                            "preview" -> Routes.PREVIEW
                                            "users" -> Routes.USERS_ROLES
                                            "my_payslips" -> Routes.MY_PAYSLIPS
                                            "approve", "finalize" -> Routes.FINALIZE_LOCK
                                            "payroll_run" -> Routes.PAYROLL_RUN
                                            "attendance_calendar" -> Routes.ATTENDANCE_CALENDAR
                                            "pay_questions" -> Routes.PAY_QUESTIONS
                                            "arrears" -> Routes.ARREARS
                                            else -> Routes.NOTICES
                                        }
                                        navController.navigate(dest)
                                    },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                color = colors.card,
                                shadowElevation = 8.dp,
                                border = BorderStroke(
                                    1.5.dp,
                                    if (popNotice.priority == NoticePriority.URGENT) colors.red else colors.primary
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (popNotice.priority == NoticePriority.URGENT) colors.red else colors.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = popNotice.title,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = colors.ink,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = popNotice.subtitle,
                                            fontSize = 12.sp,
                                            color = colors.muted,
                                            maxLines = 2
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            dismissedPopupInSession.add(popNotice.id)
                                            viewModel.markNoticeRead(popNotice.id)
                                            activePopupNotice = null
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = appStr(R.string.dismiss_notification), tint = colors.muted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isTablet && showTopLevelNav) {
                    Surface(
                        color = colors.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            HorizontalDivider(color = colors.line)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .heightIn(min = 60.dp)
                            ) {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 60.dp)
                                            .clickable(role = Role.Tab) { navigateTop(item.route) },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(if (selected) colors.primary else Color.Transparent)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = if (selected) colors.primary else colors.muted,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = stringProvider(item.labelRes),
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = if (selected) colors.primary else colors.muted
                                        )
                                        Spacer(Modifier.height(4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        GuidedDemoOverlay(
            visible = demoActive,
            stepIndex = demoStepIdx,
            steps = demoSteps,
            registry = demoTargetRegistry,
            onPrevious = { if (demoStepIdx > 0) demoStepIdx-- },
            onNext = {
                if (demoStepIdx < demoSteps.lastIndex) {
                    demoStepIdx++
                } else {
                    endDemoTour()
                }
            },
            onClose = endDemoTour
        )
        }
        }
    }
}
