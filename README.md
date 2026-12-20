<div align="center">

# 🏥 The Pay Strip — Hospital Employee Payroll Management System

**Offline-first Android Hospital Payroll & HR Platform built with Jetpack Compose, Material 3, Pure Kotlin Domain Engine, and MongoDB Realm**

[![Android Min SDK](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-35-0D5E4F?style=for-the-badge)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![MongoDB Realm](https://img.shields.io/badge/MongoDB%20Realm-Schema%20v5%20(23%20Collections)-00ED64?style=for-the-badge&logo=mongodb&logoColor=001E2B)](https://www.mongodb.com/docs/realm/sdk/kotlin/)
[![Version](https://img.shields.io/badge/Release-v2.0.0%20(Build%202)-0A5C4E?style=for-the-badge)](#-download--install-android-apk)

<br/>

### 📦 [⬇️ Download Latest Android App (`The-Pay-Strip-v2.0.0.zip`)](https://github.com/virajtemp43-boop/Hospital_Payroll/raw/main/application/latest/The-Pay-Strip-v2.0.0.zip)

*Prebuilt APK archive (`v2.0.0`, `versionCode 2` · `~33.0 MiB` ZIP / `~53.7 MiB` APK) for Android 8.0+ (API 26+)*

</div>

---

## 📋 Table of Contents

- [📦 Download & Install Android APK](#-download--install-android-apk)
- [📱 Application Screenshots](#-application-screenshots)
- [✨ Core Capabilities & Smart Payroll Engine](#-core-capabilities--smart-payroll-engine)
- [🏗️ Architecture & 2-Module Design](#-architecture--2-module-design)
- [🔄 Streamlined 3-Role Payroll Workflow](#-streamlined-3-role-payroll-workflow)
- [👥 Demo Accounts & Role Matrix](#-demo-accounts--role-matrix)
- [🗄️ Offline MongoDB Realm Schema (v5 — 23 Collections)](#-offline-mongodb-realm-schema-v5--23-collections)
- [🛠️ Tech Stack & Dependencies](#-tech-stack--dependencies)
- [🧪 Build & Automated Test Verification](#-build--automated-test-verification)
- [🎓 Developer Attribution](#-developer-attribution)

---

## 📦 Download & Install Android APK

You can install **The Pay Strip** directly on any physical Android device or emulator running **Android 8.0 (Oreo / API 26)** or higher without building from source:

| Artifact | Link | Format | Size |
| :--- | :--- | :---: | :---: |
| **Direct Download (Latest)** | **[The-Pay-Strip-v2.0.0.zip](https://github.com/virajtemp43-boop/Hospital_Payroll/raw/main/application/latest/The-Pay-Strip-v2.0.0.zip)** | `.zip` (contains `app-debug.apk`) | `33.0 MiB` compressed (`53.7 MiB` APK) |
| **Repository Archive** | [`application/latest/The-Pay-Strip-v2.0.0.zip`](application/latest/The-Pay-Strip-v2.0.0.zip) | GitHub Blob | Package ID: `com.hospitalpayroll.paystrip` |

### Quick Device Installation Steps
1. Download [`The-Pay-Strip-v2.0.0.zip`](https://github.com/virajtemp43-boop/Hospital_Payroll/raw/main/application/latest/The-Pay-Strip-v2.0.0.zip) and extract `app-debug.apk`.
2. On Android, open `app-debug.apk` and allow **Install unknown apps** if prompted — **or** install via ADB:
   ```powershell
   adb install -r app-debug.apk
   adb shell am start -n "com.hospitalpayroll.paystrip/.MainActivity"
   ```
3. On the Sign In screen, use any **1-tap Demo Quick-Fill chip** (`Operator`, `Multi-role`, `Admin`, or `Employee`) to explore every workflow offline.

---

## 📱 Application Screenshots

All screenshots below were captured directly from the live `v2.0.0` Android build running offline with seeded hospital data (`48` staff members, `6` clinical & support departments, and multi-period payroll records):

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/login.png" width="220" alt="Sign In & Role Quick-Fill" /><br/>
      <b>1. Sign In &amp; Demo Chips</b><br/>
      <sub>3-role switcher + multi-role access (<code>HSP-1001</code>..<code>HSP-1027</code>)</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/operator_home.png" width="220" alt="Operator Payroll Workspace" /><br/>
      <b>2. Operator Payroll Hub</b><br/>
      <sub>Live net payable, exceptions, status filters &amp; floating notification banner</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/payroll_inputs.png" width="220" alt="Smart Attendance & Inputs" /><br/>
      <b>3. Smart Attendance Inputs</b><br/>
      <sub>1-tap Attendance Calendar Sync, auto unpaid leave &amp; CSV/XLSX import</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/employee_home.png" width="220" alt="Employee My Pay" /><br/>
      <b>4. Employee "My Pay" Hub</b><br/>
      <sub>Paid strip summary, attendance totals, barcode ID &amp; quick tools</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/admin_home.png" width="220" alt="Admin Governance Console" /><br/>
      <b>5. Admin Governance Hub</b><br/>
      <sub>Full payroll operations + audit, salary rules &amp; role governance</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/dept_salary_setup.png" width="220" alt="Department Salary Setup" /><br/>
      <b>6. Dept &amp; Category Salary</b><br/>
      <sub>Department defaults (<code>ADM</code>–<code>SUP</code>) &amp; category pay overrides</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/permission_matrix.png" width="220" alt="Admin-Editable Permission Matrix" /><br/>
      <b>7. Live Permission Matrix</b><br/>
      <sub>Admin-editable capabilities enforced across UI &amp; domain checks</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/reports_charts.png" width="220" alt="Payroll Analytics & Charts" /><br/>
      <b>8. Visual Analytics &amp; Exports</b><br/>
      <sub>Multi-series curves, Gross vs. Net comparison &amp; CSV/XLSX engine</sub>
    </td>
  </tr>
</table>

---

## ✨ Core Capabilities & Smart Payroll Engine

### 🧠 Intelligent Attendance & Proration Math
- **Attendance Calendar Auto-Sync:** Instead of re-typing monthly totals for all 48 staff, **Sync all from attendance calendar** derives payable days, overtime hours, and leave days directly from each employee's logged attendance sheet.
- **Auto Unpaid Leave Calculation:** As soon as payable days or paid leave change, `Unpaid leave days` calculates automatically against exact month length (`28 / 29 / 30 / 31` days — e.g., `31 - payableDays - paidLeaveDays`), with an explicit manual override checkbox when an HR adjustment is needed.
- **True Per-Day Prorated Unpaid Leave Deduction:** Unpaid leave deducts the employee's real daily earnings rate:
  $$\text{Daily Rate} = \frac{\text{Basic} + \text{Fixed Allowances}}{\text{Pay Period Days}}, \quad \text{Leave Deduction} = \text{Daily Rate} \times \text{Unpaid Leave Days}$$
- **Zero Double-Counting & Zero-Gross Guards:** Statutory PF (`12%` of Basic) and Professional Tax skip cleanly when net/gross pay is zero or prorated below thresholds, and Net Pay is floored safely against negative payouts.

### 🏥 Department & Department × Category Salary Defaults
- **Structured Pay Defaults:** Admins configure base compensation templates per **Department** (`ADM`, `DOC`, `LAB`, `NUR`, `PHA`, `SUP`) and granular **Department × Employment Category** overrides (such as Full-Time vs. Contract vs. Trainee).
- **Flexible Staff Overrides:** Adding or editing an employee inherits department/category salary structures automatically while allowing per-employee manual compensation adjustments.

### 🔐 Live Admin-Editable Role Permission Matrix & Payment Locks
- **3 Clear Roles — Zero Redundant Bureaucracy:** Streamlined into **Employee**, **Operator**, and **Admin** (plus **Multi-Role** support where staff hold both operational and personal employee access).
- **Admin-Editable Permissions:** Admins toggle live capability permissions across `Employee`, `Operator`, and `Admin` directly from **Users & Multi-Role**, enforced in real time by both the Compose navigation/UI layer and `:domain` security checks. Core `Admin` governance and personal `Employee` view-own-payslip access remain safeguarded.
- **Full Admin + Operator Execution:** Both **Operator** and authorized **Admin** roles can enter inputs, import CSV/XLSX sheets, calculate runs, **Approve & Lock** payroll periods, and settle batches.
- **Tamper-Proof `PAID` Immutability:** Marking a payslip or batch as **PAID** transitions it into an immutable state requiring Biometric / PIN verification (`BiometricPrompt` / device credentials), preventing silent post-payout alterations from `PAID` back to `Unpaid`.

### 📊 CSV/XLSX Export, Analytics & Multi-Language UX
- **Template Export & Safe Import:** Generates ready-to-fill CSV templates and exports formula-injection-safe `.csv` and multi-sheet `.xlsx` workbooks (`Payroll Summary`, `Employee Breakdown`, `Department Totals`, `Statutory Register`).
- **Floating Feedback Banner & Role-Scoped Notices:** Non-blocking top-floating notification cards (`FloatingFeedbackBanner`) surface alerts immediately without hiding behind scroll views, while internal operational alerts (e.g., blocked employees) stay scoped to Operator/Admin roles rather than leaking to general Employee feeds.
- **Bilingual UI (English + ગુજરાતી):** Instant in-app language switching backed by parity-verified `values/strings.xml` and `values-gu/strings.xml`.
- **Digital Hospital ID Card:** Each staff member receives a deterministic Code-128 scannable staff barcode (ZXing), editable profile metadata, and gallery photo customization.

---

## 🏗️ Architecture & 2-Module Design

The codebase cleanly isolates pure deterministic payroll mathematics and domain validation (`:domain`) from Android UI, Realm persistence, Biometrics, and WorkManager (`:app`):

```mermaid
flowchart TB
    subgraph APP[":app Module (Android / Compose / Realm)"]
        UI["Jetpack Compose UI (Material 3)<br/>Employee • Operator • Admin • Reports • Account"]
        VM["AppViewModel / Role-Scoped State<br/>FloatingFeedbackBanner • Navigation • Localization (EN / GU)"]
        SEC["Android Security & Device Services<br/>BiometricPrompt • Keystore AES • ZXing Barcode • WorkManager"]
        DB["MongoDB Realm Local Store (pay_strip_mongodb.realm)<br/>Schema v5 • 23 Typed RealmObject Collections"]
        IO["File Engine<br/>CSV Parser & Template Generator • Multi-sheet XLSX Builder"]
    end

    subgraph DOMAIN[":domain Module (Pure Kotlin / JVM)"]
        ENG["Payroll Calculation & Proration Engine<br/>Daily Rate Proration • Overtime • PF / PT / TDS Guards"]
        WF["4-State Run State Machine<br/>DRAFT → INPUT_VALIDATION → CALCULATED → FINALIZED_LOCKED"]
        RBAC["Role & Capability Guard<br/>Employee • Operator • Admin • Live Permission Matrix"]
        VAL["Domain Validators & Department / Category Rules"]
    end

    UI --> VM
    VM --> ENG
    VM --> WF
    VM --> RBAC
    VM --> VAL
    VM --> DB
    VM --> SEC
    VM --> IO
```

---

## 🔄 Streamlined 3-Role Payroll Workflow

Every monthly hospital payroll cycle flows cleanly through four domain-validated run states (`PayrollRunState`):

```mermaid
flowchart LR
    A["1. Employee & Dept Setup<br/>Admin / Operator<br/>Dept & Category Salary Rules"] --> B["2. DRAFT Run Opened<br/>Operator / Admin<br/>28 / 29 / 30 / 31-Day Period"]
    B --> C["3. INPUT_VALIDATION<br/>Calendar Auto-Sync or CSV/XLSX<br/>Auto Unpaid Leave & Exceptions"]
    C --> D["4. CALCULATED Preview<br/>Prorated Daily Deductions<br/>Gross, PF, PT & Net Payable"]
    D --> E["5. FINALIZED_LOCKED<br/>Approve & Lock Period<br/>Payslips Issued to Employees"]
    E --> F["6. Biometric / PIN Payment<br/>Record Batch PAID (Immutable)<br/>Export CSV / XLSX Registers"]
```

---

## 👥 Demo Accounts & Role Matrix

All demo accounts authenticate offline on first launch (`Pass@1234` for quick manual entry, or tap a quick-fill chip on Sign In):

| Staff Code | Name | Role(s) | Password | Key Capabilities |
| :--- | :--- | :--- | :--- | :--- |
| `HSP-1001` | **Asha Desai** | **Operator** | `Pass@1234` | New runs, Attendance Auto-Sync, CSV/XLSX import, Calculation preview, Approve & Lock, Payments, Pay queries |
| `HSP-1004` | **Kiran Mehta** | **Operator** | `Pass@1234` | Full payroll operations, exception resolution, payslip issuance & disbursement tracking |
| `HSP-1016` | **Priya Nair** | **Admin** | `Pass@1234` | Everything Operator can execute (configurable) + Department & Category salaries, Role Permission Matrix, Notices, Archive & Audit |
| `HSP-1014` | **Meera Shah** | **Employee** | `Pass@1234` | Personal **My Pay** slips, attendance calendar marking, leave & correction requests, pay questions, staff barcode ID |
| `HSP-1027` | **Dev Trivedi** | **Multi-role** (`Operator` + `Employee`) | `Pass@1234` | Instant header workspace toggle between Operator Payroll Hub and personal Employee **My Pay** |

---

## 🗄️ Offline MongoDB Realm Schema (v5 — 23 Collections)

All application state persists locally inside `pay_strip_mongodb.realm` (`PayStripRealmDb.kt`, Schema **`v5`**) across **23 strongly typed `RealmObject` collections**:

| Category | Collections |
| :--- | :--- |
| **Organization & Rules** | `DepartmentRealm`, `DesignationRealm`, `EmploymentCategoryRealm`, `DepartmentCategorySalaryRealm`, `SalaryRevisionRealm`, `ComplianceRuleRealm` |
| **Staff & Security** | `EmployeeRealm`, `UserAccountRealm`, `RolePermissionRealm`, `AppPreferencesRealm`, `AuditEventRealm` |
| **Attendance & Recognition** | `AttendanceDayRealm`, `AttendanceCorrectionRealm`, `RecognitionRealm` |
| **Payroll Engine & Ledgers** | `PayPeriodRealm`, `PayrollRunRealm`, `PayrollInputRealm`, `PayslipRealm`, `ArrearsRealm` |
| **Operations, IO & Notices** | `PayQuestionRealm`, `NoticeRealm`, `ExportJobRealm`, `ImportBatchRealm` |

---

## 🛠️ Tech Stack & Dependencies

| Layer | Technology / Library | Version |
| :--- | :--- | :--- |
| **Language & JVM** | Kotlin / Java Toolchain | `2.0.20` / Java `17` |
| **Android Build** | Android Gradle Plugin (`compileSdk 35`, `targetSdk 35`, `minSdk 26`) | `8.8.0` |
| **UI Toolkit** | Jetpack Compose + Material 3 + Navigation Compose | `1.7.8` / `1.3.1` / `2.8.7` |
| **Offline Database** | MongoDB Realm Kotlin SDK | `3.0.0` |
| **Concurrency & Background** | Kotlinx Coroutines + AndroidX WorkManager | `1.9.0` / `2.10.0` |
| **Security & Biometrics** | AndroidX Biometric + Fragment-KTX | `1.1.0` / `1.8.5` |
| **Barcodes & Testing** | ZXing Core + JUnit | `3.5.4` / `4.13.2` |

---

## 🧪 Build & Automated Test Verification

Run the full pure-Kotlin domain suite, Android unit tests, Debug APK assembly, and Android Lint locally:

```powershell
# Run Domain + App unit tests, build Debug APK, and run Lint
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain
```

### Automated Test Suites (`28` Total Tests)
| Module | Test Suite | Tests | Verified Scope |
| :--- | :--- | :---: | :--- |
| `:domain` | `DomainTests` | `9` | 4-state run lifecycle (`DRAFT` → `FINALIZED_LOCKED`), input/import validation, RBAC permission checks, rounding, editable settings validation, dynamic 28/29/30/31-day periods |
| `:domain` | `PayrollCalculationAuditTest` | `8` | True daily-rate leave proration, zero-gross statutory guards, overtime math, negative-net floor, archived/future-joiner blocks |
| `:app` | `CsvAndSeedTest` | `1` | CSV parser & seeded dataset integrity |
| `:app` | `Phase2ExportAndDeviceTest` | `7` | CSV formula-injection escaping, multi-sheet `.xlsx` generation, role-scoped notices, rule revision ordering, English ↔ Gujarati string parity |
| `:app` | `SecurityAndBarcodeTest` | `3` | Salted password hashing uniqueness, deterministic Code-128 staff barcodes, department code validation |

---

## 🎓 Developer Attribution

- **Developer:** Viraj Garach
- **Institution:** Atmiya University
- **Programme:** B. Tech IT
- **Enrollment No.:** `240004022`

> *Academic & educational project attribution only; this application is not an official institutional system of Atmiya University or an active clinical hospital payroll deployment.*
