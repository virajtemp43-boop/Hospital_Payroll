# The Pay Strip — Screen Inventory (Phase 1 + Phase 2)

Complete inventory of routes in `Routes.kt` and composable destinations wired in `PayStripAppShell.kt`:

| # | Route Constant | Screen / Composable | Source File | Primary Roles | Key Capabilities |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 01 | `payroll_run` | `PayrollRunHomeScreen` | `OperatorPayrollScreens.kt` | Operator | Period switcher, live run net/gross, All/Ready/Pending/Blocked tabs, shortcuts |
| 02 | `add_inputs` | `PayrollInputsScreen` | `OperatorPayrollScreens.kt` | Operator | CSV/XLSX import + mapping, biometric import, manual input + calendar sync |
| 03 | `approve` | `ApprovePayrollScreen` | `ApproverAndFinalizationScreens.kt` | Approver | All 48+ employees review list, search/filter/sort, SoD gate, approve/return |
| 03b | `review_detail/{id}` | `ApproverEmployeeDetailScreen` | `ApproverAndFinalizationScreens.kt` | Approver | Read-only pay breakdown, Nov vs Dec variance, flag note, Mark reviewed |
| 04 | `payslip/{id}` | `PayslipDetailScreen` | `EmployeeAndRecordsScreens.kt` | Employee, Operator | Itemized earnings/deductions, PDF export & share, pay query sheet |
| 05 | `login` | `LoginScreen` | `LoginAndAccountScreens.kt` | All | PBKDF2 sign-in, Staff ID self-activation, demo role chips, About link |
| 06 | `profile` | `ProfileScreen` | `LoginAndAccountScreens.kt` | All | Barcode/QR pass, multi-role workspace switcher, photo preview, device drawer |
| 07 | `states` | `OfflineAndErrorsScreen` | `LoginAndAccountScreens.kt` | All | Offline mode test switch, sync queue diagnostics, state recovery guide |
| 08 | `admin_home` | `AdminHomeScreen` | `AdminAndReportsScreens.kt` | Admin | KPI cards, governance alerts, links to Setup/Users/Notices/Exports/Audit |
| 09 | `users` | `UsersAndRolesScreen` | `AdminAndReportsScreens.kt` | Admin | Multi-role assignment, self-edit block, SoD alerts, permission matrix, revoke |
| 10 | `audit` | `AuditLogScreen` | `AdminAndReportsScreens.kt` | Admin, Approver | Immutable chronological audit log filtered by Payroll/Access/Exports |
| 11 | `payroll_settings` | `PayrollSettingsScreen` | `AdminAndReportsScreens.kt` | Admin, Operator | Future period policy rates, rounding mode, SoD configuration |
| 12 | `employees` | `EmployeesDirectoryScreen` | `EmployeeAndRecordsScreens.kt` | Operator, Admin | Search, Active/Archived filter, Department/Readiness filters, sort |
| 13 | `employee/{id}` | `EmployeeRecordScreen` | `EmployeeAndRecordsScreens.kt` | Operator, Admin | 4-tab File (Overview/Payroll/Attendance/Lifecycle), 30s ID reveal, Archive |
| 14 | `salary/{id}` | `SalaryStructureScreen` | `EmployeeAndRecordsScreens.kt` | Operator | Component breakdown & effective-dated salary revisions |
| 15 | `finalize` | `FinalizeAndLockScreen` | `ApproverAndFinalizationScreens.kt` | Approver | Pre-lock checklist, App Lock confirmation, immutable payslip release |
| 16 | `my_payslips` | `MyPayHomeScreen` | `EmployeePhase2Screens.kt` | Employee | Period switcher, Hero Net card, Overview/Breakdown/History, quick tools |
| 16b | `attendance_calendar` | `AttendanceCalendarScreen` | `EmployeePhase2Screens.kt` | Employee, Operator | 7-col calendar (`✓/✕/½/PL/UL/WO/PH/?`), day detail, correction workflow |
| 16c | `payslip_archive` | `PayslipHistoryScreen` | `EmployeePhase2Screens.kt` | Employee | Yearly filter, YTD Gross & Net summary, payslip PDF actions |
| 16d | `recognition` | `RecognitionScreen` | `EmployeePhase2Screens.kt` | All | Non-monetary hospital appreciation wall, Admin nomination, dispute flag |
| 17 | `reports` | `ReportsScreen` | `AdminAndReportsScreens.kt` | Operator, Approver, Admin | 4 Canvas charts (Trend/Department/Gross→Net/Attendance) & CSV/Export Center |
| 18 | `add_employee` | `AddEmployeeScreen` | `EmployeeAndRecordsScreens.kt` | Operator, Admin | Validated employee creation with auto-generated barcode `CC-HSP-XXXX` |
| 19 | `new_run` | `NewPayrollRunScreen` | `OperatorPayrollScreens.kt` | Operator | Create/open pay period draft |
| 20 | `notices` | `NoticesScreen` | `LoginAndAccountScreens.kt` | All | Priority/expiry inbox, notice acknowledgement (`Acknowledge`), mark read |
| 21 | `preview` | `CalculationPreviewScreen` | `OperatorPayrollScreens.kt` | Operator | Live totals & submit run for approval (`AppLockConfirmSheet`) |
| 22 | `exceptions` | `ExceptionsScreen` | `OperatorPayrollScreens.kt` | Operator, Approver | Resolve missing bank/effective-date/OT blockers & pending inputs |
| 23 | `app_settings` | `AppSettingsScreen` | `LoginAndAccountScreens.kt` | All | Dark Theme, English/Gujarati, Reduced Motion, App Lock, Offline mode, About |
| 24 | `arrears` | `ArrearsScreen` | `OperatorPayrollScreens.kt` | Operator, Approver | Create/approve retroactive arrears adjustments |
| 25 | `payments` | `PaymentsScreen` | `OperatorPayrollScreens.kt` | Operator | Record payout batch reference & bank advice status |
| 26 | `pay_questions` | `PayQuestionsScreen` | `OperatorPayrollScreens.kt` | Operator, Employee | Answer staff pay queries |
| 27 | `departments` | `DepartmentsScreen` | `Phase2AdminAndExportScreens.kt` | Admin | CRUD for Departments, Designations & Employment Categories |
| 28 | `notice_composer` | `NoticeComposerScreen` | `Phase2AdminAndExportScreens.kt` | Admin | Compose targeted notice with priority, expiry, ack toggle & preview |
| 29 | `export_center` | `ExportCenterScreen` | `Phase2AdminAndExportScreens.kt` | Operator, Approver, Admin | 11 datasets, CSV/XLSX/PDF/Print format, filters, sort, field presets |
| 30 | `export_preview` | `ExportPreviewScreen` | `Phase2AdminAndExportScreens.kt` | Operator, Approver, Admin | Totals, unmatched ID warnings, 5-row preview table, Export & Print PDF |
| 31 | `export_history` | `ExportHistoryScreen` | `Phase2AdminAndExportScreens.kt` | Operator, Approver, Admin | Persisted MongoDB Realm export jobs + re-share |
| 32 | `calculation_audit` | `CalculationAuditScreen` | `Phase2AdminAndExportScreens.kt` | Admin, Operator | Calculation audit findings (`Verified`/`Fixed`) & formula spec |
| 33 | `about_developer` | `AboutDeveloperScreen` | `Phase2AdminAndExportScreens.kt` | All | Viraj Garach / Atmiya University / B. Tech IT / `240004022`, official emblem |
