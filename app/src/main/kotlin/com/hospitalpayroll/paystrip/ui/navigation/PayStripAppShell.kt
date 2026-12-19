package com.hospitalpayroll.paystrip.ui.navigation

import android.content.res.Configuration
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.SyncStatus
import com.hospitalpayroll.paystrip.domain.model.UserRole
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.SyncStatusBanner
import com.hospitalpayroll.paystrip.ui.screens.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.LocalReducedMotion
import com.hospitalpayroll.paystrip.ui.theme.PayStripTheme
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

    PayStripTheme(darkTheme = snap.preferences.darkThemeEnabled) {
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
    val reducedMotion = LocalReducedMotion.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val user = snap.currentUser

    val config = LocalConfiguration.current
    val isTablet = config.screenWidthDp >= 600

    // Keep startDestination stable on LOGIN; redirect once if session was restored from Keystore.
    LaunchedEffect(user?.userId) {
        if (user != null && currentRoute == Routes.LOGIN) {
            navController.navigate(Routes.homeForRole(user.role)) {
                popUpTo(Routes.LOGIN) { inclusive = true }
            }
        }
    }

    val navItems = remember(user?.role) {
        when (user?.role) {
            UserRole.OPERATOR -> listOf(
                BottomNavItem(Routes.PAYROLL_RUN, R.string.nav_payroll, Icons.Rounded.ReceiptLong),
                BottomNavItem(Routes.EMPLOYEES, R.string.nav_employees, Icons.Rounded.Groups),
                BottomNavItem(Routes.REPORTS, R.string.nav_reports, Icons.Rounded.BarChart),
                BottomNavItem(Routes.PROFILE, R.string.nav_account, Icons.Rounded.Badge)
            )
            UserRole.APPROVER -> listOf(
                BottomNavItem(Routes.APPROVE, R.string.nav_approval, Icons.Rounded.VerifiedUser),
                BottomNavItem(Routes.EXPORT_CENTER, R.string.nav_exports, Icons.Rounded.TableChart),
                BottomNavItem(Routes.PROFILE, R.string.nav_account, Icons.Rounded.Badge)
            )
            UserRole.ADMIN -> listOf(
                BottomNavItem(Routes.ADMIN_HOME, R.string.nav_home, Icons.Rounded.LocalHospital),
                BottomNavItem(Routes.USERS_ROLES, R.string.nav_users, Icons.Rounded.ManageAccounts),
                BottomNavItem(Routes.AUDIT_LOG, R.string.nav_audit, Icons.Rounded.HistoryEdu),
                BottomNavItem(Routes.PROFILE, R.string.nav_account, Icons.Rounded.Badge)
            )
            UserRole.EMPLOYEE -> listOf(
                BottomNavItem(Routes.MY_PAYSLIPS, R.string.nav_payslips, Icons.Rounded.Description),
                BottomNavItem(Routes.ATTENDANCE_CALENDAR, R.string.nav_calendar, Icons.Rounded.CalendarMonth),
                BottomNavItem(Routes.PROFILE, R.string.nav_account, Icons.Rounded.Badge)
            )
            null -> emptyList()
        }
    }

    val topLevelRoutes = remember(navItems) { navItems.map { it.route }.toSet() }
    val showTopLevelNav = user != null && currentRoute in topLevelRoutes && currentRoute != Routes.PROFILE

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
                                }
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
                                onOpenInputs = { navController.navigate(Routes.ADD_INPUTS) },
                                onOpenArrears = { navController.navigate(Routes.ARREARS) },
                                onOpenPayments = { navController.navigate(Routes.PAYMENTS) },
                                onOpenQuestions = { navController.navigate(Routes.PAY_QUESTIONS) },
                                onOpenPreview = { navController.navigate(Routes.PREVIEW) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) },
                                onOpenEmployeeRecord = { eid -> navController.navigate(Routes.employeeRecord(eid)) },
                                onOpenCalendar = { navController.navigate(Routes.ATTENDANCE_CALENDAR) },
                                onOpenExportCenter = { navController.navigate(Routes.EXPORT_CENTER) },
                                onOpenCalculationAudit = { navController.navigate(Routes.CALCULATION_AUDIT) }
                            )
                        }

                        // Screen 02: Add inputs
                        composable(Routes.ADD_INPUTS) {
                            PayrollInputsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenPreview = { navController.navigate(Routes.PREVIEW) }
                            )
                        }

                        // Screen 03: Approver Home
                        composable(Routes.APPROVE) {
                            ApprovePayrollScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) },
                                onOpenFinalize = { navController.navigate(Routes.FINALIZE_LOCK) },
                                onOpenEmployeeReview = { eid -> navController.navigate(Routes.employeeReview(eid)) }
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
                                        user?.let { navigateTop(Routes.homeForRole(it.role)) }
                                    }
                                },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenStates = { navController.navigate(Routes.OFFLINE_ERRORS) },
                                onOpenAboutDeveloper = { navController.navigate(Routes.ABOUT_DEVELOPER) },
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
                                onOpenUsers = { navigateTop(Routes.USERS_ROLES) },
                                onOpenPayrollSettings = { navController.navigate(Routes.PAYROLL_SETTINGS) },
                                onOpenAuditLog = { navigateTop(Routes.AUDIT_LOG) },
                                onOpenDepartments = { navController.navigate(Routes.DEPARTMENTS) },
                                onOpenNewNotice = { navController.navigate(Routes.NEW_NOTICE) },
                                onOpenExportCenter = { navController.navigate(Routes.EXPORT_CENTER) },
                                onOpenCalculationAudit = { navController.navigate(Routes.CALCULATION_AUDIT) },
                                onOpenAboutDeveloper = { navController.navigate(Routes.ABOUT_DEVELOPER) }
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

                        // Screen 16: My payslips (Employee Home)
                        composable(Routes.MY_PAYSLIPS) {
                            MyPayslipsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenPayslipDetail = { sid -> navController.navigate(Routes.payslip(sid)) },
                                onOpenCalendar = { navController.navigate(Routes.ATTENDANCE_CALENDAR) },
                                onOpenRecognition = { navController.navigate(Routes.RECOGNITION) }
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
                                        "calendar" -> navController.navigate(Routes.ATTENDANCE_CALENDAR)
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
                                onOpenInputs = { navController.navigate(Routes.ADD_INPUTS) },
                                onSentToApproval = { /* Feedback banner shown in screen */ }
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
                                onOpenAboutDeveloper = { navController.navigate(Routes.ABOUT_DEVELOPER) },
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

                        // Page 2 New Screens
                        composable(Routes.ATTENDANCE_CALENDAR) {
                            AttendanceCalendarScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        user?.let { navigateTop(Routes.homeForRole(it.role)) }
                                    }
                                },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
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

                        composable(
                            route = Routes.EMPLOYEE_REVIEW,
                            arguments = listOf(navArgument("id") { type = NavType.StringType })
                        ) { entry ->
                            val eid = entry.arguments?.getString("id").orEmpty()
                            EmployeeReviewScreen(
                                employeeId = eid,
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) },
                                onOpenExceptions = { navController.navigate(Routes.EXCEPTIONS) }
                            )
                        }

                        composable(Routes.DEPARTMENTS) {
                            DepartmentsScreen(
                                snapshot = snap,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.NEW_NOTICE) {
                            NewNoticeScreen(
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
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        user?.let { navigateTop(Routes.homeForRole(it.role)) }
                                    }
                                },
                                onOpenNotices = { navController.navigate(Routes.NOTICES) },
                                onOpenSettings = { navController.navigate(Routes.APP_SETTINGS) }
                            )
                        }

                        composable(Routes.CALCULATION_AUDIT) {
                            CalculationAuditScreen(
                                snapshot = snap,
                                viewModel = viewModel,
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
    }
}
