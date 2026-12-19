# The Pay Strip — Hospital Employee Payroll Management System

<p>
  <strong>Offline-First Android Payroll Platform</strong> built with <strong>Kotlin</strong>, <strong>Jetpack Compose Material 3</strong>, <strong>MongoDB Realm Kotlin</strong>, and <strong>Android Keystore Cryptography</strong> for <strong>City Care Hospital</strong> (48 seeded staff across 6 departments).
</p>

> Strictly scoped to hospital payroll administration—staff master records, daily attendance, CSV/XLSX imports, exception resolution, rule-versioned gross-to-net calculation, Segregation of Duties (SoD) approval, immutable payslip finalization, visual financial analytics, multi-format exports, and runtime English / ગુજરાતી (Gujarati) localization.

---

## Download Application (Android APK)

- **Direct APK Download (`v2.0.0`):** [Download The-Pay-Strip-v2.0.0.apk](https://github.com/virajtemp43-boop/Hospital_Payroll/releases/download/v2.0.0/The-Pay-Strip-v2.0.0.apk) *(available once Release `v2.0.0` is published on GitHub)*
- **All Releases & Changelog:** [github.com/virajtemp43-boop/Hospital_Payroll/releases/latest](https://github.com/virajtemp43-boop/Hospital_Payroll/releases/latest)
- **Requirements:** Android `8.0+` (`minSdk = 26`, tested up to Android `15` / `targetSdk = 35`) · APK size `~53.7 MiB` (`versionName = 2.0.0`, `versionCode = 2`)

> **How to Install on Android:**
> 1. Download `The-Pay-Strip-v2.0.0.apk` from the direct link above.
> 2. Open the downloaded `.apk` file and allow **Install unknown apps** if prompted by Android.
> 3. Launch **The Pay Strip** and sign in with any demo account below (password: `Pass@1234`).

---

## Table of Contents

1. [Download Application (Android APK)](#download-application-android-apk)
2. [Architecture & Module Overview](#architecture--module-overview)
3. [Payroll Lifecycle & Segregation of Duties (SoD)](#payroll-lifecycle--segregation-of-duties-sod)
4. [Key Capabilities](#key-capabilities)
5. [Role Matrix & Demo Accounts](#role-matrix--demo-accounts)
6. [Security & Offline Cryptography](#security--offline-cryptography)
7. [Database & Schema Migration](#database--schema-migration)
8. [Tech Stack & Verified Versions](#tech-stack--verified-versions)
9. [Project Directory Structure](#project-directory-structure)
10. [Build, Test & Run](#build-test--run)
11. [Documentation](#documentation)
12. [Developer Attribution](#developer-attribution)

---

## Architecture & Module Overview

The codebase is split into two Gradle modules so pure payroll business logic, validation, and policy enforcement run deterministically on the JVM with zero Android framework dependencies.

```mermaid
flowchart TB
    subgraph UI["app — Jetpack Compose M3 & Navigation"]
        Shell["PayStripAppShell (NavHost, Rail/BottomBar, Localization, Notification Banner)"]
        Screens["25+ Role-Scoped Screens (Employee, Operator, Approver, Admin)"]
        VM["MainViewModel (StateFlow&lt;PayrollAppSnapshot?&gt;)"]
    end

    subgraph DATA["app/data — Offline Persistence, Security & I/O"]
        Repo["PayrollRepository (Async Init Gate, Reactive Flow Combine)"]
        Realm["PayStripRealmDb (Schema v2, 21 Collections, AES Encrypted)"]
        Crypto["KeystoreCryptoHelper & PasswordHasher (PBKDF2)"]
        Notify["PayStripNotificationHelper & SyncWorker"]
        IO["DelimitedFileParser, ExportCenterEngine & PayslipPdfGenerator"]
    end

    subgraph DOMAIN["domain — Pure Kotlin JVM Module"]
        Calc["PayrollCalculationEngine (BigDecimal HALF_UP)"]
        State["PayrollLifecycleStateMachine (7-State Transitions)"]
        Valid["InputValidationEngine (Inputs, Imports, Settings, Dynamic Periods)"]
        Policy["RolePermissionPolicy (24 Permissions + SoD Rules)"]
        Seed["CityCareSeedData (48 Staff, Oct/Nov/Dec 2026 Ledger)"]
    end

    Shell --> Screens --> VM --> Repo
    Repo --> Realm
    Repo --> Crypto
    Repo --> Notify
    Repo --> IO
    Repo --> DOMAIN
```

### Offline-First Cold Start Guarantee
`PayStripApp.onCreate()` instantiates `PayrollRepository` without touching disk or Android Keystore JNI on the main thread. `PayrollRepository.initialize()` opens `pay_strip_mongodb.realm` on `Dispatchers.IO`, pre-computes PBKDF2 seed password hashes outside Realm write locks, runs `PayStripRealmDb.ensureSeeded(...)` (including Phase 2 collection backfills), restores any active session, and only then releases `snapshotFlow` to the UI. This prevents main-thread launch freezes and partial-database UI races on first install.

---

## Payroll Lifecycle & Segregation of Duties (SoD)

```mermaid
stateDiagram-v2
    [*] --> DRAFT : Create dynamic period (YearMonth)
    DRAFT --> CALCULATED : Enter manual/attendance/CSV/XLSX inputs
    CALCULATED --> REVIEW_REQUIRED : Submit for approval
    REVIEW_REQUIRED --> RETURNED_FOR_CORRECTION : Approver sends back with reason
    RETURNED_FOR_CORRECTION --> CALCULATED : Operator updates inputs
    REVIEW_REQUIRED --> APPROVED : Independent Approver approves (SoD check)
    APPROVED --> FINALIZED_LOCKED : Biometric/PIN confirmed lock + release payslips
```

- **Segregation of Duties (`RolePermissionPolicy`):** By default (`preparerMayApprove = false`), an Operator who created or contributed to a run cannot approve that same run—even when assigned both `OPERATOR` and `APPROVER` roles (`Dev Trivedi`, `HSP-1027`).
- **Immutable Finalized Runs:** Once a run enters `FINALIZED_LOCKED`, edits and unlocks are rejected by `PayrollLifecycleStateMachine`, payslips are persisted with policy/audit snapshots (`PayslipRecord`), and subsequent changes to `PayrollSettingsScreen` create a new rule version (`RULE-2027-01`, `RULE-2027-02`, …) that affects only draft and future runs.
- **Retention-Protected Employee Lifecycle:** Staff with historical payslips, salary revisions, payroll inputs, attendance records, or audit events cannot be permanently deleted (`PayrollRepository.attemptDeleteEmployee`); administrators archive them instead while preserving full statutory traceability.

---

## Key Capabilities

### 1. Financial Precision & Rule Versioning
- Uses `BigDecimal` arithmetic (`RoundingMode.HALF_UP`) via `MoneyFormatter` (`Nearest ₹1` or `Exact paise`) with Indian rupee formatting (`₹13,23,000` Dec 2026 draft total, `₹15,58,350` Nov 2026 finalized payout).
- Zero-gross statutory guard skips PF/PT deductions when gross earnings equal `₹0`.
- **Editable Future Payroll Settings (`PayrollSettingsScreen`):** Authorized Admins can configure and validate `cutoffDay` (`1..28`), `pfFlatAmount`, `ptFlatAmount`, `overtimeHourlyRate`, `unpaidLeaveDailyRate`, `roundingMode`, and `preparerMayApprove`, persisted with incremented version IDs and `AuditEvent` trails.

### 2. Dynamic Month & Year Pay Period Engine
- `NewPayrollRunScreen` auto-suggests `latest existing YearMonth + 1` via `InputValidationEngine.suggestNextPeriodYearMonth(...)`.
- Supports any valid `YearMonth` (`2024..2040`), accurately computing 28-, 29- (leap year), 30-, and 31-day bounds, clamping cut-off days, preventing duplicate period runs, and optionally pre-filling baseline attendance for active non-archived staff.

### 3. Role-Scoped Workflows
- **Employee (`My Pay` · `Calendar` · `Payslips` · `Account`):**
  - Period switcher across active drafts and finalized payslips, gross/deduction breakdown, YTD earnings archive, biometric/PIN-gated printable PDF payslips, and private pay queries.
  - Daily attendance calendar (`✓`, `✕`, `½`, `PL`, `UL`, `WO`, `PH`, `?`) with missing-entry protection (`?` is never auto-marked Absent) and attendance correction requests.
  - **Appreciation & Recognition** wall (strictly non-monetary and non-ranking) displaying staff photos and avatars.
  - Self-service profile & photo editing (`PickVisualMedia` + `GetContent` fallback), personal Code-128 barcode & QR pass, and registered device management.
- **Operator (`Payroll` · `Employees` · `Reports` · `Account`):**
  - 4-step **CSV / XLSX File Import** wizard with dynamic column mapping, SHA-256 duplicate batch blocking, warning/error reports, and batch history.
  - Manual and built-in attendance entry synced to calendar records, exception & staff attendance correction resolution, arrears submission, payment batch recording, and pay query replies.
  - Employee file inspection and profile edits with mandatory change-reason logging and 30-second biometric-gated Bank/PAN unmasking.
- **Approver (`Review` · `Exports` · `Reports` · `Account`):**
  - Full run roster inspection with status/department/sort filters, month-over-month November variance comparisons, per-employee flagging (`ApproverEmployeeDetailScreen`), review tracking (`reviewedEmployeeIds`), arrears approvals, send-back workflow, and final biometric/PIN lock.
- **Admin (`Home` · `Staff` · `Setup` · `Exports`):**
  - Organization KPI dashboard (`AdminHomeScreen`), code-protected Departments / Designations / Employment Categories (`DepartmentsScreen`), multi-role assignment with live 24-permission matrix (`UsersAndRolesScreen`), device session revocation, targeted priority notices with optional acknowledgment (`NoticeComposerScreen`), calculation audit summary (`CalculationAuditScreen`), and full audit log.

### 4. Visual Analytics & Export Center
- **Reports (`ReportsScreen`):** Interactive Compose `Canvas` charts across 4 tabs:
  - *Trend:* Multi-series Gross / Net / Deductions area spline + grouped Gross vs. Net comparison bars.
  - *Department:* Department share donut ring + ranked horizontal gradient payout bars.
  - *Gross → Net:* Bridge-connected Waterfall chart + Take-Home Payout Efficiency gauge.
  - *Attendance:* Daily status distribution ring + capsule breakdown bar.
- **Export Center (`ExportCenterScreen`):** Exports 11 datasets with department/status/column presets to **formula-injection-sanitized CSV**, **multi-sheet OpenXML `.xlsx`**, **multi-page PDF**, and **Android System Print**.

### 5. Complete Runtime Gujarati (`ગુજરાતી`) Localization & Targeted Notifications
- **In-Place Language Switching:** Switching between **English** and **ગુજરાતી (Gujarati)** in Account or Settings updates `LocalAppResources` / `appStr(...)` live across navigation bars, top bars, role/status badges, forms, reports, and dialogs—while preserving the host `FragmentActivity` `LocalContext` for `BiometricPrompt`, gallery pickers, and printing.
- **Cross-Role Notification Routing:** Role- and user-targeted notices (`"All employees"`, `"Operators"`, `"Approvers"`, `"Admins"`, `"STAFF:<id>"`), persistent read/dismiss state in Realm & `SharedPreferences`, in-app banner popups, and Android `POST_NOTIFICATIONS` system notifications using monochrome vector `ic_stat_paystrip`.

---

## Role Matrix & Demo Accounts

Default password for all seeded accounts: **`Pass@1234`** (first-time staff activation is also available for `HSP-1001`..`HSP-1048` on the **Activate Staff ID** tab).

| Workspace Role | Staff ID | Name | Barcode Code | Primary Permissions |
| :--- | :--- | :--- | :--- | :--- |
| **Operator** | `HSP-1001` | Asha Desai | `CC-HSP-1001` | Edit staff files, import/enter inputs, resolve exceptions, calculate drafts, reply to queries |
| **Approver** | `HSP-1004` | Kiran Mehta | `CC-HSP-1004` | Review run employees (read-only), flag variances, approve arrears/runs, lock finalized runs |
| **Multi-Role (`Operator + Approver`)** | `HSP-1027` | Dev Trivedi | `CC-HSP-1027` | Switch workspaces in Account; SoD blocks approving runs he prepared or edited |
| **Admin** | `HSP-1016` | Priya Nair | `CC-HSP-1016` | Manage departments/users/roles, revoke devices, configure future payroll rules, publish notices |
| **Employee** | `HSP-1014` | Meera Shah | `CC-HSP-1014` | View own payslips & YTD archive, attendance calendar & corrections, pay queries, profile & ID pass |

---

## Security & Offline Cryptography

| Control | Implementation | Location |
| :--- | :--- | :--- |
| **Database Encryption** | 64-byte random Realm key sealed with **Android Keystore AES-256-GCM** | `KeystoreCryptoHelper.kt`, `PayStripRealmDb.kt` |
| **Password Hashing** | **PBKDF2-HMAC-SHA256** (`10,000` iterations, 16-byte salt, constant-time verify) + 5-attempt lockout | `KeystoreCryptoHelper.kt` (`PasswordHasher`), `PayrollRepository.kt` |
| **Session Persistence** | Keystore AES-256-GCM encrypted user/role blob with synchronous commit & remote revocation check | `KeystoreCryptoHelper.kt`, `PayrollRepository.kt` |
| **App Lock & Unmasking** | Android `BiometricPrompt` / device PIN before approvals, locks, PDF downloads, & 30s Bank/PAN reveal | `BiometricHelper.kt`, `PayStripComponents.kt` (`AppLockConfirmSheet`) |
| **Spreadsheet & Backup Hardening** | Formula-prefix escaping (`'`, `=`, `+`, `-`, `@`), `android:allowBackup="false"`, scoped `FileProvider` | `ExportCenterEngine.kt`, `AndroidManifest.xml`, `file_paths.xml` |

---

## Database & Schema Migration

- **Engine:** MongoDB Realm Kotlin `3.0.0` (`pay_strip_mongodb.realm`, Schema Version `2`).
- **21 Realm Object Collections:**
  `EmployeeRealm`, `DepartmentRealm`, `DesignationRealm`, `EmploymentCategoryRealm`, `SalaryRevisionRealm`, `PayPeriodRealm`, `PayrollRunRealm`, `PayrollInputRealm`, `AttendanceDayRealm`, `AttendanceCorrectionRealm`, `RecognitionRealm`, `ExportJobRealm`, `ImportBatchRealm`, `PayslipRealm`, `ArrearsRealm`, `PayQuestionRealm`, `UserAccountRealm`, `AuditEventRealm`, `NoticeRealm`, `ComplianceRuleRealm`, `AppPreferencesRealm`.
- **Non-Destructive Migration (`v1 -> v2`):** Preserves existing user accounts (`rolesCsv`, `activeRoleName`) and compliance rules (`recognitionEnabled`, `recognitionRankingsEnabled`) via `AutomaticSchemaMigration`, and runs idempotent Phase 2 collection backfills.

---

## Tech Stack & Verified Versions

From [gradle/libs.versions.toml](gradle/libs.versions.toml) and [app/build.gradle.kts](app/build.gradle.kts):

| Component | Version / Configuration |
| :--- | :--- |
| **Language & JVM** | Kotlin `2.0.20` · Java `17` |
| **Android SDK** | `compileSdk = 35` · `targetSdk = 35` · `minSdk = 26` · AGP `8.8.0` |
| **App Version** | `2.0.0` (`versionCode = 2`) |
| **UI & Navigation** | Compose UI `1.7.8` · Material 3 `1.3.1` · Navigation Compose `2.8.7` · Custom `AnekLatin`, `AnekGujarati`, `JetBrainsMono` |
| **Database & Async** | MongoDB Realm Kotlin `3.0.0` · Coroutines `1.9.0` · WorkManager `2.10.0` |
| **Security & Pickers** | `androidx.biometric:1.1.0` · `androidx.fragment:fragment-ktx:1.8.5` · Android Keystore AES-256-GCM |
| **Barcodes & Testing** | ZXing Core `3.5.4` (Code-128 & QR) · JUnit `4.13.2` |

---

## Project Directory Structure

```text
Hospital_Payroll/
├── domain/                                  # Pure Kotlin JVM module (no Android deps)
│   └── src/
│       ├── main/kotlin/.../domain/
│       │   ├── engine/                      # InputValidationEngine, PayrollCalculationEngine, PayrollLifecycleStateMachine
│       │   ├── model/                       # PayrollModels (24 permissions, domain entities & enums)
│       │   ├── money/                       # MoneyFormatter (BigDecimal HALF_UP & INR grouping)
│       │   ├── policy/                      # RolePermissionPolicy & SoD checks
│       │   └── seed/                        # CityCareSeedData (48 staff & sample ledger)
│       └── test/kotlin/.../domain/          # DomainTests, PayrollCalculationAuditTest
├── app/                                     # Android Compose application module
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── kotlin/com/hospitalpayroll/paystrip/
│       │   │   ├── data/
│       │   │   │   ├── db/                  # PayStripRealmDb, RealmModels (21 RealmObjects)
│       │   │   │   ├── importexport/        # DelimitedFileParser, ExportCenterEngine, PayslipPdfGenerator
│       │   │   │   ├── notify/              # PayStripNotificationHelper
│       │   │   │   ├── repository/          # PayrollRepository
│       │   │   │   ├── security/            # KeystoreCryptoHelper, PasswordHasher, BiometricHelper
│       │   │   │   └── sync/                # SyncWorker
│       │   │   ├── ui/
│       │   │   │   ├── components/          # PayStripComponents (tactile UI, charts, barcode/QR, biometric sheet)
│       │   │   │   ├── navigation/          # PayStripAppShell, Routes
│       │   │   │   ├── screens/             # LoginAndAccount, EmployeeAndRecords, EmployeePhase2,
│       │   │   │   │                        # OperatorPayroll, ApproverAndFinalization, AdminAndReports, Phase2AdminAndExport
│       │   │   │   ├── theme/               # Theme, PayStripTypography, LocalAppResources, appStr
│       │   │   │   └── MainViewModel.kt
│       │   │   ├── MainActivity.kt
│       │   │   └── PayStripApp.kt
│       │   └── res/
│       │       ├── drawable/                # atmiya_university_logo, ic_stat_paystrip, launcher drawables
│       │       ├── font/                    # anek_latin.ttf, anek_gujarati.ttf, jetbrains_mono.ttf
│       │       ├── values/strings.xml       # Complete English UI resource strings
│       │       └── values-gu/strings.xml    # Complete Gujarati UI translations
│       └── test/kotlin/.../                 # CsvAndSeedTest, Phase2ExportAndDeviceTest, SecurityAndBarcodeTest
├── gradle/libs.versions.toml
├── README.md
└── APP_WORKFLOW_GUIDE.md
```

---

## Build, Test & Run

### Prerequisites
- **Android Studio** with bundled **JDK 17**
- Android SDK Platform 35 & Build Tools (`minSdk = 26`, Android 8.0+)

### 1. Run Full Verification Suite (Windows PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Run domain tests, Android unit tests, Debug APK build, and Lint
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain
```

### 2. Install & Launch on Connected Device / Emulator
```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
& $adb shell am start -n "com.hospitalpayroll.paystrip/.MainActivity"
```

### Verified Automated Test Coverage (All 28 Tests Passing)
| Test Suite | Tests | Scope |
| :--- | :---: | :--- |
| `DomainTests` | 9 | Lifecycle transitions, SoD, input/import validation, RBAC, rounding, editable settings validation, dynamic 28/29/30/31-day periods |
| `PayrollCalculationAuditTest` | 8 | Zero-gross statutory guards, proration non-double-counting, OT arithmetic, negative-net floor, archived/future-joiner blocks |
| `CsvAndSeedTest` | 1 | CSV parser & seeded dataset integrity (`₹13,23,000` Dec / `₹15,58,350` Nov) |
| `Phase2ExportAndDeviceTest` | 7 | CSV formula-injection escaping, multi-sheet `.xlsx` generation, cross-role notice routing, rule revision ordering, **English ↔ Gujarati XML key & placeholder parity** |
| `SecurityAndBarcodeTest` | 3 | PBKDF2 hashing & salt uniqueness, deterministic staff barcodes, `DepartmentMaster` code validation |

---

## Documentation

- [APP_WORKFLOW_GUIDE.md](APP_WORKFLOW_GUIDE.md) — Step-by-step operational guides per role, workflows, and credentials

---

## Developer Attribution

- **Developer:** Viraj Garach
- **Institution:** Atmiya University
- **Programme:** B. Tech IT
- **Enrollment No.:** `240004022`

> Academic & educational project attribution only; this application is not an official institutional system of Atmiya University or an active clinical hospital system.
