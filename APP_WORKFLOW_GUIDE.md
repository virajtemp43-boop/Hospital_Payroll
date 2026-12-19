# The Pay Strip — Complete Application Workflow & Architecture Guide

**Package:** `com.hospitalpayroll.paystrip`  
**Organization Seeded:** City Care Hospital (48 staff across 6 departments: Nursing, Doctors, Laboratory, Pharmacy, Support, Administration)  
**Product Scope:** Hospital Employee Payroll Management System (strictly payroll — no clinical/patient data, rostering, GPS, or external payment-gateway disbursement).

---

## 1. How to Build, Test & Run

### Option A — Android Studio (Recommended for Interactive Use)
1. Open the root folder `e:\Projects\Hospital_Payroll` in **Android Studio**.
2. Wait for Gradle Sync to finish (uses Gradle 8.13, AGP 8.8.0, Kotlin 2.0.20, compileSdk 35, minSdk 26).
3. Connect a physical Android device via USB Debugging (Android 8.0 / API 26+) or create an Android Emulator (Pixel/Tablet API 34–35) in **Device Manager**.
4. Select the **`app`** run configuration and click **Run** (`Shift+F10`).

### Option B — Command Line (Windows PowerShell)
Gradle requires Java 17 (bundled inside Android Studio's JBR):

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Run all domain & Android JVM unit tests + Lint + Build Debug APK
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain
```

- **Generated Debug APK:** `app/build/outputs/apk/debug/app-debug.apk`
- **Unit Test Suites:**
  - `domain/src/test/kotlin/com/hospitalpayroll/paystrip/domain/DomainTests.kt` (7 tests)
  - `app/src/test/kotlin/com/hospitalpayroll/paystrip/CsvAndSeedTest.kt` (1 test)
  - `app/src/test/kotlin/com/hospitalpayroll/paystrip/SecurityAndBarcodeTest.kt` (3 tests)

---

## 2. Default Credentials & Authentication Modes

All accounts use real salted **PBKDF2-HMAC-SHA256** (10,000 iterations) verification stored in the encrypted MongoDB Realm database (`pay_strip_mongodb.realm`).

| Role | Staff ID | Name | Default Password | Staff Barcode Code | Primary Home Screen |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Operator** | `HSP-1001` | Asha Desai | `Pass@1234` | `CC-HSP-1001` | `PayrollRunHomeScreen` |
| **Approver** | `HSP-1004` | Kiran Mehta | `Pass@1234` | `CC-HSP-1004` | `ApprovePayrollScreen` |
| **Admin** | `HSP-1016` | Priya Nair | `Pass@1234` | `CC-HSP-1016` | `AdminHomeScreen` |
| **Employee** | `HSP-1014` | Meera Shah | `Pass@1234` | `CC-HSP-1014` | `MyPayslipsScreen` |

### Self-Activating Any Employee ID (`HSP-1001` .. `HSP-1048`)
1. On the Sign In screen (`LoginScreen`), switch to the **`Activate Staff ID`** tab.
2. Enter any valid un-registered staff ID from the 48-member directory (e.g., `HSP-1002`) and choose a password (at least 8 characters, containing at least one letter and one number).
3. The app creates an `Employee` account in MongoDB Realm with a fresh PBKDF2 salt & hash and signs you in immediately.

---

## 3. Core Technical & Security Architecture

- **Offline NoSQL Database (MongoDB Realm):**
  - Stored locally in `pay_strip_mongodb.realm` (schema v2) using `io.realm.kotlin:library-base:3.0.0` across 20 collections (`EmployeeRealm`, `SalaryRevisionRealm`, `PayPeriodRealm`, `PayrollRunRealm`, `PayrollInputRealm`, `ImportBatchRealm`, `PayslipRealm`, `ArrearsRealm`, `PayQuestionRealm`, `UserAccountRealm`, `AuditEventRealm`, `NoticeRealm`, `ComplianceRuleRealm`, `AppPreferencesRealm`, `AttendanceDayRealm`, `AttendanceCorrectionRealm`, `EmployeeReviewRealm`, `DepartmentMetaRealm`, `ExportHistoryRealm`, `RecognitionRealm`).
  - Encrypted at rest with a 64-byte key generated and sealed via **Android Keystore (`AES/GCM/NoPadding`, `paystrip_session_aes256`)** inside `KeystoreCryptoHelper`.
- **Financial Precision Engine (`:domain` module):**
  - Every rupee/paise calculation uses `BigDecimal` (`RoundingMode.HALF_UP`) supporting both `Nearest ₹1` and `Exact Paise (0.01)` rounding, Indian statutory PF/ESI/PT/TDS deductions, and Indian number grouping (`₹13,23,000`).
- **Biometric / Password App Lock Confirmation:**
  - Sensitive payroll actions (submitting for approval, rejecting with reason, locking & releasing payslips, adding/removing users) open `AppLockConfirmSheet`, which uses Android `BiometricPrompt` (`BIOMETRIC_STRONG`, `BIOMETRIC_WEAK`, or device PIN/pattern) with a real PBKDF2 password fallback if hardware biometrics are absent.
- **Real Scannable Staff Identity & Badges:**
  - Every staff member receives a deterministic hospital barcode (`CC-HSP-XXXX`, e.g., `CC-HSP-1001`) rendered with ZXing `Code128Writer` and a hospital verification QR code (`CITYCARE|<code>|<staffId>|<name>`) rendered with ZXing `QRCodeWriter`.
- **Visual Design, Fonts, Icons & Transitions:**
  - Bundled `AnekLatin`, `AnekGujarati`, and `JetBrainsMono` typefaces, Material Rounded icons (`material-icons-extended`), Light/Dark theme + English/Gujarati localization, and animated horizontal slide + fade transitions (honoring `Reduce motion`).

---

## 4. End-to-End Monthly Payroll Workflow

```mermaid
flowchart LR
    A["1. Open Pay Period<br/>NewPayrollRunScreen"] --> B["2. Collect Attendance & OT<br/>PayrollInputsScreen<br/>(CSV / Device / Manual)"]
    B --> C{"Validation &<br/>Exceptions Check<br/>ExceptionsScreen"}
    C -->|"Blocked / Missing<br/>(e.g. bank/PAN/days)"| D["Fix Employee Record<br/>or Correct Input"]
    D --> B
    C -->|"Ready"| E["3. Calculate & Preview<br/>CalculationPreviewScreen<br/>(BigDecimal Engine)"]
    E -->|"Send for approval<br/>(App Lock)"| F["4. Finance Review<br/>ApprovePayrollScreen"]
    F -->|"Return / Request edits"| B
    F -->|"Approve<br/>(App Lock)"| G["5. Lock & Release<br/>FinalizeAndLockScreen<br/>(Generates Payslips)"]
    G --> H["6. Bank Payout Batch & PDF/CSV<br/>PaymentsScreen / ReportsScreen"]
    G --> I["7. Staff View & Q&A<br/>MyPayslipsScreen / PayslipDetailScreen<br/>PayQuestionsScreen"]
```

### Separation of Duties Rule (Enforced by `PayrollLifecycleStateMachine`)
- Only **`OPERATOR`** (e.g., `HSP-1001`) creates runs, imports/enters attendance & overtime inputs, adjusts arrears/questions, previews totals, sends a run for approval, and records bank payment batches.
- Only **`APPROVER`** (e.g., `HSP-1004`) reviews exceptions and summary variance, returns a run with an explanation or approves it, and locks/releases official payslips (an Operator cannot approve their own run).
- Only **`ADMIN`** (e.g., `HSP-1016`) manages user accounts/roles, device session revocations, statutory compliance rules (`PF`, `ESI`, `TDS`, rounding), and full audit trail review.
- **`EMPLOYEE`** (e.g., `HSP-1014` or self-activated `HSP-XXXX`) views only their own released payslips, downloads/shares PDF payslips, edits their own contact & profile photo, and displays their scannable Hospital ID Badge.

---

## 5. Complete Guide to All 26 Screens

### Authentication, Account & System Health
1. **Screen 05 — Sign In & Activate Staff ID (`Routes.LOGIN` / `LoginScreen`):**
   - Sign in with Staff ID + Password, quick-fill any of the 4 seeded role accounts for testing, or activate a new employee password under `Activate Staff ID`. Failed attempts increment `failedAttempts` and log to the Audit Trail.
2. **Screen 06 — Account / Profile (`Routes.PROFILE` / `ProfileScreen`):**
   - Displays role badge, **Editable Identity** (`Edit my details`: Full Name, Email, Phone, plus **Profile Photo** picker using Android `PickVisualMedia` saved to `filesDir/profile_photos/`), expandable **Hospital ID Badge** with scannable **ZXing Code-128 barcode & QR pass**, **`Change password`** (verifies current password + strength check + updates PBKDF2 hash), Sync Diagnostics link, and Sign out.
3. **Screen 20 — Notices & Action Inbox (`Routes.NOTICES` / `NoticesScreen`):**
   - Lists actionable payroll notices (exceptions, pending approvals, released payslips). Clicking an unread or actionable notice marks it read and jumps directly to the relevant screen.
4. **Screen 23 — App Settings (`Routes.APP_SETTINGS` / `AppSettingsScreen`):**
   - Toggle Dark Theme, English / ગુજરાતી (Gujarati) language, Simulate Offline Mode (queues local changes in `WorkManager`), Retry Sync, Accessibility **Reduced Motion**, and shortcuts to Account / Audit / Payroll Rules.
5. **Screen 07 — Offline & Sync Diagnostics (`Routes.OFFLINE_ERRORS` / `OfflineAndErrorsScreen`):**
   - Inspects offline queue depth, sync worker state (`WorkManager`), device ID, and triggers manual sync reconciliation.

### Operator Payroll Execution Workflow
6. **Screen 01 — Payroll Home (`Routes.PAYROLL_RUN` / `PayrollRunHomeScreen`):**
   - Active run hub (`December 2026` draft / `November 2026` paid). Shows status pill (`DRAFT` → `IN_REVIEW` → `APPROVED` → `LOCKED_RELEASED`), ready/pending/blocked employee counts, draft net total, and direct launch cards for Inputs, Arrears, Exceptions, Preview, Payments, Pay Questions, and New Run.
7. **Screen 19 — New Payroll Run (`Routes.NEW_RUN` / `NewPayrollRunScreen`):**
   - Creates/opens a monthly pay period with working days, cutoff date, and draft initialization so inputs can be collected.
8. **Screen 02 — Add Payroll Inputs (`Routes.ADD_INPUTS` / `PayrollInputsScreen`):**
   - **File Import tab:** Import `.csv`/`.tsv`/`.txt` via SAF (`OpenDocument`) or load built-in sample sheet, interactively map columns (`Staff ID`, `Days Worked`, `OT Hours`, `Paid Leave`), inspect row-by-row `Accepted / Warning / Rejected` validation verdicts and SHA-256 duplicate batch detection, commit valid rows into MongoDB Realm, and view past **Import Batches**.
   - **Biometric Device tab:** Connects/imports attendance & overtime punches from the ward biometric terminal directly into canonical `PayrollInput`.
   - **Manual Entry tab:** Select any employee (auto-loads their existing period inputs), enter/validate `Days worked`, `Paid leave days`, `Overtime hours`, `Deductions/Advances`, and `Hold from this run` with inline boundary validation.
9. **Screen 22 — Exceptions Queue (`Routes.EXCEPTIONS` / `ExceptionsScreen`):**
   - Flags blocked or missing-data staff (e.g., missing PAN, missing Bank Last-4, overtime spikes, on-hold staff, days > calendar period). Tap any exception to open that employee's record and fix it directly.
10. **Screen 21 — Calculation Preview (`Routes.PREVIEW` / `CalculationPreviewScreen`):**
    - Shows department & category subtotals, total Gross / Deductions / Net Pay via `PayrollCalculationEngine`, exception readiness gate, and **`Send for approval`** (requires App Lock confirmation; blocked if critical exceptions remain unresolved or offline).
11. **Screen 24 — Arrears & Retroactive Pay (`Routes.ARREARS` / `ArrearsScreen`):**
    - Create new arrears entries (backdated increments/shift differentials), approve or hold pending arrears entries, and auto-fold approved arrears into the active draft run.
12. **Screen 25 — Payments & Bank Payout Batch (`Routes.PAYMENTS` / `PaymentsScreen`):**
    - View net payable breakdown after run approval/lock, enter bank UTR / transfer batch reference (`Batch Ref`), select transfer mode (`NEFT` / `RTGS` / `IMPS`), validate non-empty reference + released status, record batch settlement in MongoDB Realm, and export bank transfer CSV/summary.
13. **Screen 26 — Pay Questions (`Routes.PAY_QUESTIONS` / `PayQuestionsScreen`):**
    - Track employee queries on specific pay periods/deductions; Operators answer and resolve questions with persisted replies visible to staff.

### Approver Review & Release Workflow
14. **Screen 03 — Approve Payroll (`Routes.APPROVE` / `ApprovePayrollScreen`):**
    - Finance/Medical Director dashboard showing active run variance vs prior period, exception summary, **`Approve run`** (App Lock required; must be online), **`Send back for edits`** (requires written reason), and shortcut to Finalize & Lock.
15. **Screen 15 — Finalize & Lock (`Routes.FINALIZE_LOCK` / `FinalizeAndLockScreen`):**
    - Final pre-release checklist (inputs complete, exceptions cleared, approver sign-off), **`Lock run & release payslips`** (App Lock confirmation), transitions run state to `LOCKED_RELEASED`, materializes immutable per-employee `PayslipRealm` records, notifies staff, and links to Reports.

### Staff Directory & Compensation Master
16. **Screen 12 — Employees Directory (`Routes.EMPLOYEES` / `EmployeesDirectoryScreen`):**
    - Search/filter all 48+ City Care Hospital employees by department, payroll status, or staff ID/barcode code (`CC-HSP-XXXX`).
17. **Screen 18 — Add Employee (`Routes.ADD_EMPLOYEE` / `AddEmployeeScreen`):**
    - Full validated onboarding form: Full Name, Employee ID (`HSP-XXXX` auto-checked for uniqueness), Email, Phone, Department, Designation, Staff Category (`Fixed Monthly` / `Per Shift` / `Visiting`), Bank Account Last-4, PAN, Basic Salary, and Allowances. Automatically generates barcode `CC-<EmployeeID>` and initial salary revision history.
18. **Screen 13 — Employee Record (`Routes.EMPLOYEE_RECORD` / `EmployeeRecordScreen`):**
    - Displays staff avatar/photo, department, compliance IDs (PAN, Bank), scannable Code-128 ID card, inline **Edit Employee Details** sheet (updates profile fields, department, bank/PAN/email/phone in MongoDB Realm and unblocks missing-bank/PAN exceptions), salary structure link, and latest payslips.
19. **Screen 14 — Salary Structure (`Routes.SALARY_STRUCTURE` / `SalaryStructureScreen`):**
    - Edit Basic Pay, HRA/Allowances, and Special Pay with effective date & reason; creates a timestamped `SalaryRevisionRealm` entry and marks future draft payroll runs for recalculation.

### Reports & Employee Self-Service Payslips
20. **Screen 17 — Reports (`Routes.REPORTS` / `ReportsScreen`):**
    - Live payroll summaries by department and category, period-over-period comparisons, and real SAF/Share exports (Payslip Summary CSV / Bank Advice CSV / Statutory Summary).
21. **Screen 16 — My Payslips (`Routes.MY_PAYSLIPS` / `MyPayslipsScreen`):**
    - Employee home listing released monthly payslips with net pay amounts, download status, and quick filter across recent months.
22. **Screen 04 — Payslip Detail (`Routes.PAYSLIP_DETAIL` / `PayslipDetailScreen`):**
    - Itemized Earnings (Basic, Allowances, Overtime, Arrears) vs Statutory Deductions (PF, ESI, PT, TDS, Advances), rounded Net Pay, and real Android Canvas **PDF Payslip Generator & Share** (`PayslipPdfGenerator.exportAndSharePayslipPdf`).

### System Administration & Governance
23. **Screen 08 — Admin Home (`Routes.ADMIN_HOME` / `AdminHomeScreen`):**
    - Live KPI summary (`Active staff`, `Archived`, `Users`, `Alerts`), Employees by Department breakdown, active run status, and launchpad for Users & Roles, Departments, Payroll Settings, Calculation Audit, New Notice, Export Center, and Audit Log.
24. **Screen 09 — Users & Roles (`Routes.USERS_ROLES` / `UsersAndRolesScreen`):**
    - Two tabs: `People` (role management + session revoke/restore) and `Permission matrix` (clear table showing Employee, Operator, Approver, Admin capabilities and separation of duties).
25. **Screen 10 — Audit Log (`Routes.AUDIT_LOG` / `AuditLogScreen`):**
    - Immutable chronological log (persisted in `AuditEventRealm`) filtering authentication attempts, input imports, approvals, locks, profile updates, sensitive reveals, and compliance rule edits.
26. **Screen 11 — Payroll Settings (`Routes.PAYROLL_SETTINGS` / `PayrollSettingsScreen`):**
    - Configure cycle, statutory sample rates (`PF`, `PT`, overtime rate), rounding mode (`Nearest rupee` / `Exact paise`), and separation-of-duties settings persisted in `ComplianceRuleRealm`.

### Page 2 Upgrade Screens & Workflows
27. **Attendance Calendar (`Routes.ATTENDANCE_CALENDAR` / `AttendanceCalendarScreen`):**
    - 7-column monthly attendance calendar (`✓ Present`, `✕ Absent`, `PL Paid leave`, `UL Unpaid leave`, `WO Weekly off`, `PH Holiday`, `? Not recorded` — explicitly separating missing data from absence). Staff inspect any day and submit correction requests; Operators/Approvers accept or reject requests in MongoDB Realm.
28. **Employee Review (`Routes.EMPLOYEE_REVIEW` / `EmployeeReviewScreen`) & Approver Run Gate (`ApprovePayrollScreen`):**
    - Per-employee read-only review inside an active run showing payable days, recurring vs variable earnings, deductions, comparison with November net, and **`Mark reviewed`** or **`Flag for correction`** actions updating the Approval Run Gate (`X of 41 reviewed`).
29. **Departments, Designations & Categories (`Routes.DEPARTMENTS` / `DepartmentsScreen`):**
    - Managed organization lists backed by `DepartmentMetaRealm` with immutable codes and active-employee archive protection.
30. **New Notice Composer (`Routes.NEW_NOTICE` / `NewNoticeScreen`):**
    - Compose and preview targeted payroll announcements (`Normal / Important / Urgent`, target screen, acknowledgement toggle) saved directly to `NoticeRealm` and `AuditEventRealm`.
31. **Export Center, Fields & Preview & Export History (`Routes.EXPORT_CENTER` / `ExportCenterScreen`):**
    - 3-tab export workspace (`Configure`, `Preview`, `History`): select report type, department, CSV/PDF format, masked PAN/bank protection toggle, interactive column field selection, 5-row tabular preview, native `FileProvider` share, and persisted export history log.
32. **Calculation Self-Audit (`Routes.CALCULATION_AUDIT` / `CalculationAuditScreen`):**
    - Executes live domain verification checks across `PayrollCalculationEngine` & `ComplianceRuleSet` and exports a Calculation Audit CSV report.
33. **Recognition (`Routes.RECOGNITION` / `RecognitionScreen`):**
    - Appreciation notes explicitly decoupled from pay, rankings, attendance, leave, and overtime, with dispute/review submission.
34. **About the Developer (`Routes.ABOUT_DEVELOPER` / `AboutDeveloperScreen`):**
    - Displays developer & academic project credits (**Viraj Garach**, Atmiya University, B. Tech IT, Enrollment No. `240004022`), stack overview, and installed app version.
