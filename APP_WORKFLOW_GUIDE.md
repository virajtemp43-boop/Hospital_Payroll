# The Pay Strip — Complete Application Workflow & Architecture Guide (Phase 2)

**Package:** `com.hospitalpayroll.paystrip`  
**Organization Seeded:** CityCare General Hospital (48 staff across 6 departments: Nursing, Doctors, Laboratory, Pharmacy, Support, Administration)  
**Version:** `v2.0` (`BuildConfig.VERSION_NAME`)  
**Product Scope:** Hospital Employee Payroll Management System (strictly payroll — no clinical/patient data, rostering, GPS, or external payment-gateway disbursement).

---

## 1. How to Build, Test & Run

### Option A — Android Studio
1. Open `e:\Projects\Hospital_Payroll` in **Android Studio**.
2. Wait for Gradle Sync (`compileSdk = 35`, `minSdk = 26`, Kotlin `2.0.20`).
3. Run the **`app`** configuration on an Android emulator or physical USB device (API 26+).

### Option B — Command Line (Windows PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Run all domain & app unit tests + Assemble Debug APK + Android Lint
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain
```

- **Generated Debug APK:** `app/build/outputs/apk/debug/app-debug.apk`
- **Unit Test Suites:**
  - `domain/src/test/kotlin/com/hospitalpayroll/paystrip/domain/DomainTests.kt` (7 tests)
  - `domain/src/test/kotlin/com/hospitalpayroll/paystrip/domain/PayrollCalculationAuditTest.kt` (8 tests)
  - `app/src/test/kotlin/com/hospitalpayroll/paystrip/CsvAndSeedTest.kt` (1 test)
  - `app/src/test/kotlin/com/hospitalpayroll/paystrip/SecurityAndBarcodeTest.kt` (3 tests)
  - `app/src/test/kotlin/com/hospitalpayroll/paystrip/Phase2ExportAndDeviceTest.kt` (5 tests)

---

## 2. Default Credentials, Multi-Role Access & Self-Activation

All accounts use salted **PBKDF2-HMAC-SHA256** (10,000 iterations) stored inside the AES-256-GCM Keystore-encrypted MongoDB Realm database (`pay_strip_mongodb.realm`, Schema v2).

| Roles | Staff ID | Name | Default Password | Staff Code | Home Screen |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Operator** | `HSP-1001` | Asha Desai | `Pass@1234` | `CC-HSP-1001` | `PayrollRunHomeScreen` |
| **Approver** | `HSP-1004` | Kiran Mehta | `Pass@1234` | `CC-HSP-1004` | `ApprovePayrollScreen` |
| **Operator + Approver (Multi-role)** | `HSP-1027` | Dev Trivedi | `Pass@1234` | `CC-HSP-1027` | `PayrollRunHomeScreen` (switchable in `ProfileScreen`) |
| **Admin** | `HSP-1016` | Priya Nair | `Pass@1234` | `CC-HSP-1016` | `AdminHomeScreen` |
| **Employee** | `HSP-1014` | Meera Shah | `Pass@1234` | `CC-HSP-1014` | `MyPayHomeScreen` |

### Self-Activating Any Staff ID (`HSP-1001` .. `HSP-1048`)
1. On `LoginScreen`, select the **`Activate Staff ID`** tab.
2. Enter an unregistered Employee ID (e.g. `HSP-1002`) and a strong password (8+ chars, letters + digits).
3. Creates a salted PBKDF2 `UserAccountRealm` entry and signs in immediately.

---

## 3. Role-Based Navigation & Key Workflows

- **Employee (`My Pay / Calendar / Payslips / Account`):**
  1. Switch pay periods (`December 2026 Draft`, `November 2026`, `October 2026`) in `MyPayHomeScreen` and inspect `Overview`, `Breakdown`, or `History`.
  2. Open **`Calendar`** (`AttendanceCalendarScreen`) to inspect daily status marks (`✓`, `PL`, `UL`, `WO`, `? Not recorded`) and submit an **Attendance Correction Request** for payroll review.
  3. Open **`Payslips`** (`PayslipHistoryScreen` / `PayslipDetailScreen`) to view YTD earnings, itemized payslips, or export/share PDFs.
  4. Visit **`Account`** (`ProfileScreen`) to edit identity contact details, preview/save or remove profile photos, inspect registered devices & copy Device IDs, view scannable Code-128 & QR staff pass, switch active workspace roles (if multi-role), or open **Appreciation & Recognition** / **About Developer**.

- **Operator (`Payroll / Employees / Reports / Account`):**
  1. Collect attendance/overtime via CSV/XLSX import, biometric batch, or manual entry (`PayrollInputsScreen`), which also syncs calendar marks cleanly.
  2. Resolve blockers (`ExceptionsScreen`), manage staff files/archival (`EmployeesDirectoryScreen` / `EmployeeRecordScreen`), and inspect `CalculationPreviewScreen` before submitting for approval.
  3. Launch `ExportCenterScreen` from Reports or Settings to generate CSV / OpenXML `.xlsx` / multi-page PDF / System Print exports.

- **Approver (`Review / Exports / Reports / Account`):**
  1. Review **all 48+ employees** in `ApprovePayrollScreen` (`All / To review / Reviewed / Pending / Blocked` + search/dept/sort filters).
  2. Open `ApproverEmployeeDetailScreen` to inspect November vs December variance, add/clear follow-up flags, and mark individual employees reviewed.
  3. Approve or send back the run (`AppLockConfirmSheet`); multi-role `OPERATOR + APPROVER` users cannot approve any run they prepared or contributed edits to.
  4. Finalize & lock (`FinalizeAndLockScreen`) to issue immutable `PayslipRealm` records.

- **Admin (`Home / Staff / Setup / Exports`):**
  1. Monitor active/archived headcount, multi-role access, and governance alerts on `AdminHomeScreen`.
  2. Configure `Departments`, `Designations`, and `Categories` on `DepartmentsScreen` (immutable codes, active-staff deactivation protection).
  3. Assign `Set<UserRole>` on `UsersAndRolesScreen` with permission matrix, self-edit block, SoD alerts, and lost-device session revocation.
  4. Publish targeted priority/expiry/ack notices on `NoticeComposerScreen`, verify rules on `CalculationAuditScreen`, manage exports on `ExportCenterScreen`, and open `AboutDeveloperScreen`.

---

## 4. Technical & Security Architecture (MongoDB Realm Schema v2)

- **Database Collections (21 Realm Objects in `pay_strip_mongodb.realm`):**
  - Core Payroll: `EmployeeRealm`, `DepartmentRealm`, `DesignationRealm`, `EmploymentCategoryRealm`, `SalaryRevisionRealm`, `PayPeriodRealm`, `PayrollRunRealm`, `PayrollInputRealm`, `ImportBatchRealm`, `PayslipRealm`, `ArrearsRealm`, `PayQuestionRealm`.
  - Attendance & Governance: `AttendanceDayRealm`, `AttendanceCorrectionRealm`, `RecognitionRealm`, `ExportJobRealm`, `UserAccountRealm`, `AuditEventRealm`, `NoticeRealm`, `ComplianceRuleRealm`, `AppPreferencesRealm`.
- **Automatic Non-Destructive Migration:** `AutomaticSchemaMigration` migrates v1 user accounts (`roleName` -> `rolesCsv` & `activeRoleName`) and `backfillPhase2CollectionsIfNeeded` populates October/November payslips, calendar days, recognition records, departments, and sample export history without erasing existing records.
- **Export & Print Pipeline (`ExportCenterEngine.kt`):** Formula-injection-safe CSV, 2-sheet OpenXML `.xlsx` via `ZipOutputStream`, multi-page Android `PdfDocument` (`DRAFT`/`FINAL`), and `PrintManager` integration.
